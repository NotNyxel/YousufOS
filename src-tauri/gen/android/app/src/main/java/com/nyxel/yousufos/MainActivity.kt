package com.nyxel.yousufos

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.webkit.WebView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

// The YousufOS home screen on Android TV. The interface is the same web app as
// on the laptop; this activity adds what only Android can do (see Bridge.kt):
// the TV remote's extra buttons, installed apps, the video player, updates
// and bringing YousufOS to the front at prayer time.
class MainActivity : TauriActivity() {
  // Back is handled by the interface (it knows which screen is open).
  override val handleBackNavigation: Boolean = false

  var web: WebView? = null
    private set

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    Bridge.main = this
    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    // A remote or controller connected / disconnected: the interface updates its button hints.
    (getSystemService(INPUT_SERVICE) as android.hardware.input.InputManager).registerInputDeviceListener(object : android.hardware.input.InputManager.InputDeviceListener {
      override fun onInputDeviceAdded(id: Int) = Bridge.emit("remote-changed", "{}")
      override fun onInputDeviceRemoved(id: Int) = Bridge.emit("remote-changed", "{}")
      override fun onInputDeviceChanged(id: Int) {}
    }, null)
    fullScreen()
    handleIntent(intent, starting = true)
  }

  override fun onWebViewCreate(webView: WebView) {
    web = webView
    webView.addJavascriptInterface(JsApi(this), "YousufAndroid")
    webView.settings.mediaPlaybackRequiresUserGesture = false
    webView.isFocusable = true
    webView.isFocusableInTouchMode = true
    webView.requestFocus()
  }

  override fun onWindowFocusChanged(hasFocus: Boolean) {
    super.onWindowFocusChanged(hasFocus)
    if (hasFocus) {
      fullScreen()
      web?.requestFocus()
    }
  }

  override fun onResume() {
    super.onResume()
    Bridge.main = this
    Bridge.mainResumed = true
    Bridge.emit("android-resume", "{}")
  }

  @Deprecated("Android's old callback, still the simplest here")
  override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
    @Suppress("DEPRECATION")
    super.onRequestPermissionsResult(requestCode, permissions, grantResults)
    if (requestCode == 7301) {
      val ok = grantResults.isNotEmpty() && grantResults[0] == android.content.pm.PackageManager.PERMISSION_GRANTED
      Bridge.emit("tv-permission", org.json.JSONObject().put("granted", ok).toString())
    }
  }

  override fun onPause() {
    super.onPause()
    Bridge.mainResumed = false
    Bridge.emit("android-pause", "{}")
  }

  override fun onDestroy() {
    if (Bridge.main === this) Bridge.main = null
    super.onDestroy()
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    handleIntent(intent, starting = false)
  }

  private fun handleIntent(intent: Intent?, starting: Boolean) {
    if (intent == null) return
    val alarm = intent.getStringExtra(AlarmReceiver.EXTRA_KIND)
    when {
      alarm != null -> Bridge.emit("android-alarm", "{\"kind\":${org.json.JSONObject.quote(alarm)}}")
      // The remote's Home button while YousufOS is already open: go to the home page.
      !starting && intent.hasCategory(Intent.CATEGORY_HOME) -> Bridge.emit("go-home", "{}")
    }
  }

  private fun fullScreen() {
    WindowCompat.setDecorFitsSystemWindows(window, false)
    WindowInsetsControllerCompat(window, window.decorView).apply {
      hide(WindowInsetsCompat.Type.systemBars())
      systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    }
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
      @Suppress("DEPRECATION")
      window.decorView.systemUiVisibility = (View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY)
    }
  }

  // Remote buttons the web view doesn't pass to the page become the keys the
  // interface already understands (the same ones a game controller sends).
  // OK: a short press is sent when it's released; held for over half a
  // second it's "LongEnter" (favourite a channel, quick menu, Y on a controller).
  private var okDown = false
  private var okLong = false

  override fun dispatchKeyEvent(event: KeyEvent): Boolean {
    val first = event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0
    if (Keys.learning) {
      // Back leaves; anything else is the button being set up.
      if (event.keyCode == KeyEvent.KEYCODE_BACK) Keys.learning = false
      else if (event.keyCode in Keys.FIXED) return super.dispatchKeyEvent(event)
      else {
        if (first) {
          Keys.learning = false
          Keys.learned = Keys.id(event)
          Bridge.emit("remote-learn", org.json.JSONObject().put("id", Keys.id(event)).put("name", Keys.label(event)).toString())
        }
        return true
      }
    }
    // The release of the button that was just set up.
    if (Keys.learned != null && event.action == KeyEvent.ACTION_UP && Keys.learned == Keys.id(event)) {
      Keys.learned = null
      return true
    }
    val action = Keys.action(event)
    if (action != null) {
      if (first) Bridge.emit("remote-action", org.json.JSONObject.quote(action))
      return true
    }
    if (Keys.isOk(event.keyCode)) {
      when (event.action) {
        KeyEvent.ACTION_DOWN -> {
          if (event.repeatCount == 0) {
            okDown = true
            okLong = false
          } else if (okDown && !okLong && event.eventTime - event.downTime >= 550) {
            okLong = true
            Bridge.emit("gamepad-key", org.json.JSONObject.quote("LongEnter"))
          }
        }
        KeyEvent.ACTION_UP -> {
          if (okDown && !okLong) Bridge.emit("gamepad-key", org.json.JSONObject.quote("Enter"))
          okDown = false
        }
      }
      return true
    }
    val key = Keys.forLauncher(event.keyCode)
    if (key != null) {
      if (event.action == KeyEvent.ACTION_DOWN) Bridge.emit("gamepad-key", org.json.JSONObject.quote(key))
      return true
    }
    return super.dispatchKeyEvent(event)
  }
}

object Keys {
  /** Button id -> function chosen in Settings (see JsApi.setRemoteKeys). */
  @Volatile var custom: Map<String, String> = emptyMap()

  fun set(ctx: android.content.Context, json: String) {
    ctx.getSharedPreferences("remote", 0).edit().putString("keys", json).apply()
    parse(json)
  }
  /** Before the interface is up (KeyService can start first). */
  fun load(ctx: android.content.Context) = parse(ctx.getSharedPreferences("remote", 0).getString("keys", "{}") ?: "{}")
  private fun parse(json: String) {
    val o = try {
      org.json.JSONObject(json)
    } catch (_: Exception) {
      org.json.JSONObject()
    }
    custom = o.keys().asSequence().associateWith { o.optString(it) }
  }

  /** Buttons that always keep their job. */
  val FIXED = setOf(
    KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_HOME, KeyEvent.KEYCODE_POWER, KeyEvent.KEYCODE_TV_POWER, KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN,
    KeyEvent.KEYCODE_VOLUME_MUTE, KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER,
  )
  @Volatile var learning = false
  @Volatile var learned: String? = null

  /** Android's key code, or the remote's own code for buttons Android has no name for. */
  fun id(e: KeyEvent) = if (e.keyCode != KeyEvent.KEYCODE_UNKNOWN) "k${e.keyCode}" else "s${e.scanCode}"
  fun label(e: KeyEvent) = if (e.keyCode != KeyEvent.KEYCODE_UNKNOWN) KeyEvent.keyCodeToString(e.keyCode).removePrefix("KEYCODE_").replace('_', ' ') else "Button ${e.scanCode}"

  /** A button that opens something in YousufOS, wherever it's pressed (null: an ordinary button). */
  fun action(e: KeyEvent): String? {
    custom[id(e)]?.let { return if (it == "default") builtin(e.keyCode) else it }
    return builtin(e.keyCode)
  }

  private fun builtin(code: Int): String? = when (code) {
    KeyEvent.KEYCODE_TV, KeyEvent.KEYCODE_GUIDE, KeyEvent.KEYCODE_TV_SATELLITE, KeyEvent.KEYCODE_TV_SATELLITE_SERVICE,
    KeyEvent.KEYCODE_TV_TERRESTRIAL_DIGITAL, KeyEvent.KEYCODE_LAST_CHANNEL -> "livetv"
    KeyEvent.KEYCODE_ALL_APPS -> "apps"
    KeyEvent.KEYCODE_PROFILE_SWITCH -> "kids"
    KeyEvent.KEYCODE_SETTINGS -> "tvsettings"
    KeyEvent.KEYCODE_SEARCH -> "search"
    else -> null
  }

  fun isOk(code: Int) = code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_BUTTON_A || code == KeyEvent.KEYCODE_NUMPAD_ENTER

  /** Remote button -> key name for the interface (null: let the web view have it). */
  fun forLauncher(code: Int): String? = when (code) {
    KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_BUTTON_B -> "GoBack"
    KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_MEDIA_PLAY, KeyEvent.KEYCODE_MEDIA_PAUSE, KeyEvent.KEYCODE_BUTTON_X -> "x"
    // The red dot (record) has nothing to record to on a TV: it marks a favourite.
    KeyEvent.KEYCODE_BUTTON_Y, KeyEvent.KEYCODE_MEDIA_RECORD -> "y"
    KeyEvent.KEYCODE_CHANNEL_UP, KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_MEDIA_PREVIOUS -> "PageUp"
    KeyEvent.KEYCODE_CHANNEL_DOWN, KeyEvent.KEYCODE_BUTTON_R1, KeyEvent.KEYCODE_MEDIA_NEXT -> "PageDown"
    KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_INFO, KeyEvent.KEYCODE_BUTTON_START -> "ContextMenu"
    KeyEvent.KEYCODE_PROG_RED -> "ColorRed"
    KeyEvent.KEYCODE_PROG_GREEN -> "ColorGreen"
    KeyEvent.KEYCODE_PROG_YELLOW -> "ColorYellow"
    KeyEvent.KEYCODE_PROG_BLUE -> "ColorBlue"
    else -> null
  }

  /** Phone remote button name -> Android key code. */
  fun fromRemote(name: String): Int? = when (name) {
    "up" -> KeyEvent.KEYCODE_DPAD_UP
    "down" -> KeyEvent.KEYCODE_DPAD_DOWN
    "left" -> KeyEvent.KEYCODE_DPAD_LEFT
    "right" -> KeyEvent.KEYCODE_DPAD_RIGHT
    "ok" -> KeyEvent.KEYCODE_DPAD_CENTER
    "back" -> KeyEvent.KEYCODE_BACK
    "playpause" -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
    "menu" -> KeyEvent.KEYCODE_MENU
    "y" -> KeyEvent.KEYCODE_BUTTON_Y
    "prev" -> KeyEvent.KEYCODE_CHANNEL_UP
    "next" -> KeyEvent.KEYCODE_CHANNEL_DOWN
    else -> null
  }
}
