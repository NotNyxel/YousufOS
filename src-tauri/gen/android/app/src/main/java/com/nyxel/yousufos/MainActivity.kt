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
    Trail.start(this)
    Watch.start(this)
    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    // A remote or controller connected / disconnected: the interface updates its button hints.
    (getSystemService(INPUT_SERVICE) as android.hardware.input.InputManager).registerInputDeviceListener(object : android.hardware.input.InputManager.InputDeviceListener {
      override fun onInputDeviceAdded(id: Int) = Bridge.emit("remote-changed", "{}")
      override fun onInputDeviceRemoved(id: Int) = Bridge.emit("remote-changed", "{}")
      override fun onInputDeviceChanged(id: Int) {}
    }, null)
    fullScreen()
    // The TV woke from standby: "When the TV turns on" (Settings) needs to know for how long it was off.
    registerReceiver(power, android.content.IntentFilter().apply { addAction(Intent.ACTION_SCREEN_ON); addAction(Intent.ACTION_SCREEN_OFF) })
    com.nyxel.yousufos.nest.Host.start(this)
    handleIntent(intent, starting = true)
  }

  /**
   * Set-up buttons work everywhere once that's allowed with adb (WRITE_SECURE_SETTINGS
   * is only ever given for this). Checked each time YousufOS is in front: Android
   * switches the service off whenever the TV force-stops the app. Whoever turns
   * it off in YousufOS (Work in every app) keeps it off.
   */
  private fun keepKeys() {
    if (KeyService.running || checkSelfPermission(android.Manifest.permission.WRITE_SECURE_SETTINGS) != android.content.pm.PackageManager.PERMISSION_GRANTED) return
    // After a start the TV may just not have got to it yet.
    window.decorView.postDelayed({
      if (!KeyService.running && !getSharedPreferences("remote", 0).getBoolean("keysOff", false)) KeyService.enable(this)
    }, 4000)
  }

  override fun onWebViewCreate(webView: WebView) {
    web = webView
    Watch.web(webView)
    webView.addJavascriptInterface(JsApi(this), "YousufAndroid")
    webView.settings.mediaPlaybackRequiresUserGesture = false
    webView.isFocusable = true
    webView.isFocusableInTouchMode = true
    webView.requestFocus()
    webView.post {
      if (Falcon.view == null || Falcon.view?.context !== this) Falcon.view = Falcon(this) { web }.also { addContentView(it, android.view.ViewGroup.LayoutParams(-1, -1)) }
    }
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
    keepKeys()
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

  @Deprecated("Android's old callback, still the simplest here")
  override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
    @Suppress("DEPRECATION")
    super.onActivityResult(requestCode, resultCode, data)
    if (requestCode == 7302) {
      val heard = data?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)?.firstOrNull() ?: ""
      Bridge.emit("spoken", org.json.JSONObject().put("text", heard).toString())
    }
  }

  override fun onPause() {
    super.onPause()
    stopBack()
    Bridge.mainResumed = false
    Preview.hide()
    Bridge.emit("android-pause", "{}")
  }

  private var offAt = 0L
  private val power = object : android.content.BroadcastReceiver() {
    override fun onReceive(c: android.content.Context?, i: Intent?) {
      if (i?.action == Intent.ACTION_SCREEN_OFF) offAt = android.os.SystemClock.elapsedRealtime()
      else if (offAt > 0) {
        Bridge.emit("tv-on", "${(android.os.SystemClock.elapsedRealtime() - offAt) / 1000}")
        offAt = 0
      }
    }
  }

  override fun onDestroy() {
    try {
      unregisterReceiver(power)
    } catch (_: Exception) {
    }
    com.nyxel.yousufos.nest.Host.drop(this)
    if (Bridge.main === this) Bridge.main = null
    if (Falcon.view?.context === this) Falcon.view = null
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
  // Back held for 8 seconds: every button back to normal. Works whatever was
  // set up, because Back itself can't be.
  private var backLeft = -1
  private val backHandler = android.os.Handler(android.os.Looper.getMainLooper())
  private val backTick = object : Runnable {
    override fun run() {
      backLeft--
      if (backLeft <= 0) {
        backLeft = -1
        Keys.set(applicationContext, "{}")
        Bridge.emit("remote-reset", "{}")
        return
      }
      if (backLeft <= 6) Bridge.emit("remote-reset-in", "$backLeft")
      backHandler.postDelayed(this, 1000)
    }
  }
  private fun holdBack() {
    if (backLeft >= 0) return
    backLeft = 8
    backHandler.postDelayed(backTick, 1000)
  }
  private fun stopBack() {
    if (backLeft in 0..6) Bridge.emit("remote-reset-in", "0")
    backLeft = -1
    backHandler.removeCallbacks(backTick)
  }

  private var okDown = false
  private var okLong = false

  override fun dispatchKeyEvent(event: KeyEvent): Boolean {
    val first = event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0
    Keys.noteDigit(event)
    Keys.seen(event, "app")
    Recorder.key(event)
    if (event.keyCode == KeyEvent.KEYCODE_BACK) {
      if (event.action == KeyEvent.ACTION_DOWN) holdBack() else stopBack()
      if (event.action == KeyEvent.ACTION_DOWN && !first) return true // held: one Back, not twenty
    }
    if (Keys.learning) {
      // Back leaves; anything else is the button being set up.
      if (event.keyCode == KeyEvent.KEYCODE_BACK) Keys.learning = false
      else if (Keys.fixed(event)) {
        // Not this one: say so, and keep waiting.
        if (first) Bridge.emit("remote-learn-fixed", "{}")
        return true
      }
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
    if (Keys.held(event, { Bridge.emit("subs-hint", "{}") }) { Bridge.emit("remote-action", "\"simple\"") }) return true
    val action = Keys.action(event)
    if (action != null) {
      if (first) Bridge.emit("remote-action", org.json.JSONObject.quote(action))
      return true
    }
    if (com.nyxel.yousufos.nest.Host.view?.key(event) == true) return true
    if (Falcon.view?.key(event) == true) return true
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
      if (event.action == KeyEvent.ACTION_DOWN) Bridge.arrow(key, !first)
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
    custom = o.keys().asSequence().filter { it !in FIXED_IDS }.associateWith { o.optString(it) }
  }

  /** Buttons that always keep their job, so no one can lock themselves out. */
  private val FIXED = setOf(
    KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_HOME, KeyEvent.KEYCODE_POWER, KeyEvent.KEYCODE_TV_POWER, KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN,
    KeyEvent.KEYCODE_VOLUME_MUTE, KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_CENTER,
    KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER,
  ) + (KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9)
  private val FIXED_IDS = FIXED.map { "k$it" }.toSet()
  fun fixed(e: KeyEvent) = id(e) in FIXED_IDS

  /** A button with two jobs: a quick press for subtitles, held for Simple mode. */
  private const val HOLD = "subs-simple"
  private val main = android.os.Handler(android.os.Looper.getMainLooper())
  private var waiting: Runnable? = null
  /** True when the press belongs to such a button. The longest quick press on an IR remote is about 0.3 s. */
  fun held(e: KeyEvent, quick: () -> Unit, long: () -> Unit): Boolean {
    if (custom[id(e)] != HOLD) return false
    if (e.action == KeyEvent.ACTION_DOWN && e.repeatCount == 0) {
      waiting?.let { main.removeCallbacks(it) }
      waiting = Runnable { waiting = null; long() }.also { main.postDelayed(it, 800) }
    } else if (e.action == KeyEvent.ACTION_UP) {
      // Nothing waiting: it was held, and that's done.
      waiting?.let { main.removeCallbacks(it); waiting = null; if (!e.isCanceled) quick() }
    }
    return true
  }

  /** What a button does over any app (KeyService): only set-up ones, and Simple mode's. */
  fun everywhere(e: KeyEvent): String? {
    val c = custom[id(e)]
    if (c == HOLD) return null // the screens handle it (held)
    if (c != null && c != "default") return c
    return if (simpleButton(e)) "simple" else null
  }

  /**
   * The keyboard button on MStar / MediaTek TV remotes (ClassPro and others): it
   * arrives as Linux KEY_NUMERIC_0 (512), apart from the real 0, and Android
   * has no use for it. It switches Simple mode.
   */
  private fun simpleButton(e: KeyEvent) =
    e.scanCode == 512 && e.device?.name?.contains("MStar", true) == true && (zeroIsOther || android.os.SystemClock.uptimeMillis() - lastDigit > 2500)

  // Some of these remotes send the same code for the real 0. Right after another
  // number ("1", "0") it's a 0; on its own no channel starts with it.
  @Volatile private var lastDigit = 0L
  /** The real 0 came with another code (ClassPro: 26), so 512 can only be the keyboard button. */
  @Volatile private var zeroIsOther = false
  fun noteDigit(e: KeyEvent) {
    if (e.action != KeyEvent.ACTION_DOWN) return
    if (e.keyCode == KeyEvent.KEYCODE_0 && e.scanCode !in intArrayOf(0, 512) && e.device?.name?.contains("MStar", true) == true) zeroIsOther = true
    val now = android.os.SystemClock.uptimeMillis()
    if (e.keyCode in KeyEvent.KEYCODE_1..KeyEvent.KEYCODE_9 || e.scanCode in 513..521 || (e.scanCode == 512 && now - lastDigit <= 2500)) lastDigit = now
  }
  @Volatile var learning = false
  @Volatile var testing = false
  /** The button tester: what arrived, and how (straight to YousufOS, or through KeyService). */
  fun seen(e: KeyEvent, via: String) {
    if (testing && e.action == KeyEvent.ACTION_DOWN && e.repeatCount == 0)
      Bridge.emit("remote-seen", org.json.JSONObject().put("name", label(e)).put("code", e.keyCode).put("scan", e.scanCode).put("device", e.device?.name ?: "").put("via", via).toString())
  }
  @Volatile var learned: String? = null

  /** Android's key code, or the remote's own code for buttons Android has no name for. */
  // (512 and up: a remote's second set of number codes, not the number keys themselves.)
  fun id(e: KeyEvent) = if (e.keyCode != KeyEvent.KEYCODE_UNKNOWN && e.scanCode !in 512..521) "k${e.keyCode}" else "s${e.scanCode}"
  fun label(e: KeyEvent) = if (id(e).startsWith("k")) KeyEvent.keyCodeToString(e.keyCode).removePrefix("KEYCODE_").replace('_', ' ') else "Button ${e.scanCode}"

  /** A button that opens something in YousufOS, wherever it's pressed (null: an ordinary button). */
  fun action(e: KeyEvent): String? {
    if (fixed(e)) return null
    return everywhere(e) ?: builtin(e.keyCode)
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
    "red" -> KeyEvent.KEYCODE_PROG_RED
    "green" -> KeyEvent.KEYCODE_PROG_GREEN
    "yellow" -> KeyEvent.KEYCODE_PROG_YELLOW
    "blue" -> KeyEvent.KEYCODE_PROG_BLUE
    else -> name.singleOrNull()?.takeIf { it in '0'..'9' }?.let { KeyEvent.KEYCODE_0 + (it - '0') }
  }
}
