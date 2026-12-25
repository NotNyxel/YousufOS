package com.nyxel.yousufos

import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.tv.TvContract
import android.media.tv.TvView
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import org.json.JSONArray
import org.json.JSONObject

/**
 * The TV's own tuner (satellite dish, cable, aerial) inside YousufOS: a
 * full-screen TvView showing one of the channels the TV scanned, in the
 * order YousufOS sorted them. Up/Down or CH+/CH- change channel, number keys
 * jump to a channel number, OK shows what's on, Back returns to YousufOS.
 * Emits player-closed when it closes, tuner-channel when the channel changes.
 */
class TunerActivity : ComponentActivity() {
  companion object {
    const val EXTRA_LIST = "yousufos.list" // [{id, input, number, name, radio}]
    const val EXTRA_INDEX = "yousufos.index"
    const val EXTRA_RESUME = "yousufos.resume"
    const val EXTRA_LABELS = "yousufos.labels" // the messages, in the interface's language

    // TvInputManager.VIDEO_UNAVAILABLE_REASON_* (numbers: some exist only on newer Android).
    private const val TUNING = 1
    private const val WEAK_SIGNAL = 2
    private const val BUFFERING = 3
    private const val AUDIO_ONLY = 4
    private const val NOT_CONNECTED = 5
    private const val CAS_FIRST = 7 // 7..18: conditional access (encrypted channel / card)
    private const val CAS_LAST = 18
  }

  private lateinit var tv: TvView
  private lateinit var banner: LinearLayout
  private lateinit var bannerNumber: TextView
  private lateinit var bannerName: TextView
  private lateinit var status: TextView
  private var list = JSONArray()
  private var index = 0
  private var heldForAdhan = false
  private var digits = ""
  private val handler = Handler(Looper.getMainLooper())
  private val hideBanner = Runnable { banner.animate().alpha(0f).setDuration(300).start() }
  private val jumpToDigits = Runnable { jumpTo(digits); digits = "" }

  private fun dp(v: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics)

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    @Suppress("DEPRECATION")
    window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY

    val root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
    tv = TvView(this)
    root.addView(tv, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))

    status = TextView(this).apply {
      setTextColor(Color.WHITE)
      setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
      gravity = Gravity.CENTER
      setPadding(dp(28f).toInt(), dp(16f).toInt(), dp(28f).toInt(), dp(16f).toInt())
      background = GradientDrawable().apply { cornerRadius = dp(18f); setColor(0xB0000000.toInt()) }
      visibility = View.GONE
    }
    root.addView(status, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER))

    banner = LinearLayout(this).apply {
      orientation = LinearLayout.HORIZONTAL
      gravity = Gravity.CENTER_VERTICAL
      setPadding(dp(22f).toInt(), dp(14f).toInt(), dp(28f).toInt(), dp(14f).toInt())
      background = GradientDrawable().apply { cornerRadius = dp(20f); setColor(0xC8101418.toInt()) }
    }
    bannerNumber = TextView(this).apply {
      setTextColor(0xFFE8C26A.toInt())
      setTextSize(TypedValue.COMPLEX_UNIT_SP, 30f)
      typeface = Typeface.DEFAULT_BOLD
      setPadding(0, 0, dp(18f).toInt(), 0)
    }
    bannerName = TextView(this).apply {
      setTextColor(Color.WHITE)
      setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f)
      typeface = Typeface.DEFAULT_BOLD
    }
    banner.addView(bannerNumber)
    banner.addView(bannerName)
    root.addView(banner, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.START).apply {
      setMargins(dp(40f).toInt(), 0, 0, dp(40f).toInt())
    })
    setContentView(root)

    tv.setCallback(object : TvView.TvInputCallback() {
      override fun onVideoAvailable(inputId: String?) = hideStatus()

      override fun onVideoUnavailable(inputId: String?, reason: Int) {
        when (reason) {
          TUNING, BUFFERING -> showStatus(label("tuning"))
          WEAK_SIGNAL -> showStatus(label("no_signal"))
          AUDIO_ONLY -> showStatus("📻  " + current()?.optString("name").orEmpty())
          NOT_CONNECTED -> showStatus(label("no_cable"))
          in CAS_FIRST..CAS_LAST -> showStatus(label("encrypted"))
          else -> showStatus(label("unavailable"))
        }
      }

      override fun onContentBlocked(inputId: String?, rating: android.media.tv.TvContentRating?) = showStatus(label("blocked"))

      override fun onConnectionFailed(inputId: String?) = showStatus(label("failed"))

      override fun onDisconnected(inputId: String?) = showStatus(label("failed"))
    })

    Bridge.tuner = this
    load(intent)
  }

  private fun load(i: Intent) {
    labels = try {
      JSONObject(i.getStringExtra(EXTRA_LABELS) ?: "{}")
    } catch (_: Exception) {
      JSONObject()
    }
    list = try {
      JSONArray(i.getStringExtra(EXTRA_LIST) ?: "[]")
    } catch (_: Exception) {
      JSONArray()
    }
    if (list.length() == 0) {
      finish(); return
    }
    index = i.getIntExtra(EXTRA_INDEX, 0).coerceIn(0, list.length() - 1)
    tune()
  }

  private var labels = JSONObject()
  private val defaults = mapOf(
    "tuning" to "Tuning…",
    "no_signal" to "No signal. Check the dish cable, or scan again in the TV's settings.",
    "no_cable" to "The dish cable isn't connected to the TV.",
    "encrypted" to "This channel is encrypted (it needs an active card).",
    "unavailable" to "This channel isn't available right now.",
    "blocked" to "Blocked by the TV's parental controls.",
    "failed" to "Couldn't open the TV's tuner.",
  )
  private fun label(key: String): String = labels.optString(key).ifEmpty { defaults[key] ?: key }

  private fun current(): JSONObject? = list.optJSONObject(index)

  private fun tune() {
    val ch = current() ?: return
    showStatus(label("tuning"))
    try {
      tv.tune(ch.getString("input"), TvContract.buildChannelUri(ch.getLong("id")))
    } catch (e: Exception) {
      showStatus(label("failed"))
    }
    showBanner()
    Bridge.emit("tuner-channel", JSONObject().put("index", index).put("id", ch.optLong("id")).put("name", ch.optString("name")).toString())
  }

  private fun step(by: Int) {
    if (list.length() == 0) return
    index = ((index + by) % list.length() + list.length()) % list.length()
    tune()
  }

  private fun jumpTo(number: String) {
    if (number.isEmpty()) return
    for (i in 0 until list.length()) {
      if (list.getJSONObject(i).optString("number") == number) {
        index = i; tune(); return
      }
    }
    // No channel with that number: say so briefly.
    bannerNumber.text = number
    bannerName.text = "—"
    banner.alpha = 1f
    handler.removeCallbacks(hideBanner)
    handler.postDelayed(hideBanner, 1500)
  }

  private fun showBanner() {
    val ch = current() ?: return
    bannerNumber.text = ch.optString("number")
    bannerNumber.visibility = if (ch.optString("number").isEmpty()) View.GONE else View.VISIBLE
    bannerName.text = ch.optString("name")
    banner.animate().cancel()
    banner.alpha = 1f
    handler.removeCallbacks(hideBanner)
    handler.postDelayed(hideBanner, 4000)
  }

  private fun showStatus(text: String) {
    status.text = text
    status.visibility = View.VISIBLE
  }

  private fun hideStatus() {
    status.visibility = View.GONE
  }

  override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
    when (keyCode) {
      KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_CHANNEL_UP, KeyEvent.KEYCODE_PAGE_UP -> { step(1); return true }
      KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_CHANNEL_DOWN, KeyEvent.KEYCODE_PAGE_DOWN -> { step(-1); return true }
      KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_INFO -> { showBanner(); return true }
      KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ESCAPE -> { finish(); return true }
    }
    if (keyCode in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9) {
      digits += (keyCode - KeyEvent.KEYCODE_0).toString()
      bannerNumber.visibility = View.VISIBLE
      bannerNumber.text = digits
      bannerName.text = ""
      banner.alpha = 1f
      handler.removeCallbacks(hideBanner)
      handler.removeCallbacks(jumpToDigits)
      handler.postDelayed(jumpToDigits, 1600)
      return true
    }
    return super.onKeyDown(keyCode, event)
  }

  // ------------------------------------------------------------- the Adhan
  /** The Adhan is starting: stop the picture and wait behind YousufOS. */
  fun holdForAdhan() {
    heldForAdhan = true
    tv.reset()
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    if (intent.getBooleanExtra(EXTRA_RESUME, false)) {
      // After the Adhan: the same channel again.
      if (heldForAdhan) {
        heldForAdhan = false
        tune()
      }
      return
    }
    load(intent)
  }

  override fun onStop() {
    super.onStop()
    if (!isFinishing && (heldForAdhan || Bridge.adhanHold)) {
      heldForAdhan = true
      tv.reset()
      return
    }
    if (!isFinishing) finish()
  }

  override fun onDestroy() {
    handler.removeCallbacksAndMessages(null)
    try {
      tv.reset()
    } catch (_: Exception) {
    }
    if (Bridge.tuner === this) {
      Bridge.tuner = null
      Bridge.emit("player-closed", JSONObject().put("error", false).put("index", index).put("tuner", true).toString())
    }
    super.onDestroy()
  }
}
