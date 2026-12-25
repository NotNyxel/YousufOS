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
import android.widget.ListView
import android.widget.TextView
import androidx.activity.ComponentActivity
import org.json.JSONArray
import org.json.JSONObject

/**
 * The TV's own tuner (satellite dish, cable, aerial) inside YousufOS: a
 * full-screen TvView showing one of the channels the TV scanned, in the
 * order YousufOS sorted them. Up/Down or CH+/CH- change channel, number keys
 * jump to a channel number, OK opens the channel list, INFO shows the name,
 * SUBT / audio change track, the red dot marks a favourite, Back returns.
 * Emits player-closed when it closes, tuner-channel when the channel changes.
 */
class TunerActivity : ComponentActivity() {
  companion object {
    const val EXTRA_LIST = "yousufos.list" // [{id, input, number, name, radio}]
    const val EXTRA_INDEX = "yousufos.index"
    const val EXTRA_RESUME = "yousufos.resume"
    const val EXTRA_LABELS = "yousufos.labels" // the messages, in the interface's language

    /** Every satellite channel (JSON), for numbers outside the list being watched. */
    @Volatile var all = "[]"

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
  private lateinit var panel: ListView
  private var previous: JSONObject? = null
  private lateinit var bannerNumber: TextView
  private lateinit var bannerName: TextView
  private lateinit var status: TextView
  private var list = JSONArray()
  private var index = 0
  private var heldForAdhan = false
  private var textScale = 1f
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
    panel = ListView(this).apply {
      background = GradientDrawable().apply { cornerRadius = dp(20f); setColor(0xE8101418.toInt()) }
      setPadding(dp(10f).toInt(), dp(10f).toInt(), dp(10f).toInt(), dp(10f).toInt())
      divider = null
      isVerticalScrollBarEnabled = false
      selector = GradientDrawable().apply { cornerRadius = dp(12f); setColor(0xFFE8C26A.toInt()) }
      visibility = View.GONE
      setOnItemClickListener { _, _, i, _ ->
        closePanel()
        if (i != index) {
          previous = current()
          index = i
          tune()
        }
      }
    }
    root.addView(panel, FrameLayout.LayoutParams(dp(360f).toInt(), FrameLayout.LayoutParams.MATCH_PARENT, Gravity.START).apply {
      setMargins(dp(28f).toInt(), dp(28f).toInt(), 0, dp(28f).toInt())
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
    // Simple mode: bigger words.
    val big = if (labels.optBoolean("big")) 1.5f else 1f
    textScale = big
    bannerNumber.setTextSize(TypedValue.COMPLEX_UNIT_SP, 30f * big)
    bannerName.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f * big)
    status.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f * big)
    panel.layoutParams = panel.layoutParams.apply { width = dp(if (big > 1f) 480f else 360f).toInt() }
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

  // ------------------------------------------------------------- channel list
  private fun openPanel() {
    val names = (0 until list.length()).map { i ->
      val c = list.getJSONObject(i)
      (if (c.optString("number").isEmpty()) "" else c.optString("number") + "   ") + c.optString("name")
    }
    panel.adapter = object : android.widget.ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, names) {
      override fun getView(position: Int, convertView: View?, parent: android.view.ViewGroup): View =
        (super.getView(position, convertView, parent) as TextView).apply {
          setTextColor(Color.WHITE)
          setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f * textScale)
          setSingleLine()
        }
    }
    panel.visibility = View.VISIBLE
    panel.requestFocus()
    panel.setSelection(index)
    handler.removeCallbacks(hidePanel)
    handler.postDelayed(hidePanel, 12000)
  }
  private val hidePanel = Runnable { closePanel() }
  private fun closePanel() {
    handler.removeCallbacks(hidePanel)
    panel.visibility = View.GONE
  }

  // ------------------------------------------------------------- subtitles, sound
  private fun nextTrack(type: Int) {
    val text = type == android.media.tv.TvTrackInfo.TYPE_SUBTITLE
    val tracks = tv.getTracks(type).orEmpty()
    if (tracks.isEmpty() || (!text && tracks.size < 2)) {
      message(if (text) "CC  —" else "♪  —"); return
    }
    val on = tracks.indexOfFirst { it.id == tv.getSelectedTrack(type) }
    val next = if (text && on == tracks.size - 1) -1 else (on + 1) % tracks.size
    if (text) tv.setCaptionEnabled(next >= 0)
    tv.selectTrack(type, if (next >= 0) tracks[next].id else null)
    val lang = if (next >= 0) tracks[next].language?.let { java.util.Locale.forLanguageTag(it).displayLanguage }?.ifEmpty { null } ?: "${next + 1}" else "OFF"
    message((if (text) "CC  " else "♪  ") + lang)
  }

  /** A few words in the channel banner. */
  fun message(text: String) {
    bannerNumber.visibility = View.GONE
    bannerName.text = text
    banner.animate().cancel()
    banner.alpha = 1f
    handler.removeCallbacks(hideBanner)
    handler.postDelayed(hideBanner, 2500)
  }

  private fun step(by: Int) {
    if (list.length() == 0) return
    previous = current()
    index = ((index + by) % list.length() + list.length()) % list.length()
    tune()
  }

  private fun jumpTo(number: String) {
    if (number.isEmpty()) return
    for (i in 0 until list.length()) {
      if (list.getJSONObject(i).optString("number") == number) {
        previous = current()
        index = i; tune(); return
      }
    }
    // A number outside this list (watching "Sports", typing 5): carry on in the full list.
    val every = try { JSONArray(all) } catch (_: Exception) { JSONArray() }
    for (i in 0 until every.length()) {
      if (every.getJSONObject(i).optString("number") == number) {
        previous = current()
        list = every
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

  override fun dispatchKeyEvent(event: KeyEvent): Boolean {
    val code = event.keyCode
    val first = event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0
    if (panel.visibility == View.VISIBLE) {
      handler.removeCallbacks(hidePanel)
      handler.postDelayed(hidePanel, 12000)
      when (code) {
        KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ESCAPE, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> {
          if (event.action == KeyEvent.ACTION_UP) closePanel()
          return true
        }
        KeyEvent.KEYCODE_CHANNEL_UP, KeyEvent.KEYCODE_CHANNEL_DOWN -> {
          // A page at a time.
          if (event.action == KeyEvent.ACTION_DOWN)
            panel.setSelection((panel.selectedItemPosition + if (code == KeyEvent.KEYCODE_CHANNEL_UP) -10 else 10).coerceIn(0, list.length() - 1))
          return true
        }
        KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
          panel.dispatchKeyEvent(event)
          return true
        }
      }
    }
    // The TV and guide buttons open the list here; Apps, Kids... leave the channel and go there.
    val action = Keys.action(event)
    if (action == "livetv" && code != KeyEvent.KEYCODE_LAST_CHANNEL) {
      if (first) if (panel.visibility == View.VISIBLE) closePanel() else openPanel()
      return true
    }
    if (action != null && action != "livetv") {
      if (first) {
        finish()
        Bridge.emit("remote-action", JSONObject.quote(action))
      }
      return true
    }
    return super.dispatchKeyEvent(event)
  }

  override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
    when (keyCode) {
      KeyEvent.KEYCODE_LAST_CHANNEL -> {
        previous?.optString("number")?.let { jumpTo(it) }
        return true
      }
      KeyEvent.KEYCODE_CAPTIONS -> { nextTrack(android.media.tv.TvTrackInfo.TYPE_SUBTITLE); return true }
      KeyEvent.KEYCODE_MEDIA_AUDIO_TRACK, KeyEvent.KEYCODE_LANGUAGE_SWITCH -> { nextTrack(android.media.tv.TvTrackInfo.TYPE_AUDIO); return true }
      KeyEvent.KEYCODE_MEDIA_RECORD -> {
        current()?.let { Bridge.emit("tuner-fav", JSONObject().put("id", it.optLong("id")).toString()) }
        return true
      }
      KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_CHANNEL_UP, KeyEvent.KEYCODE_PAGE_UP -> { step(1); return true }
      KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_CHANNEL_DOWN, KeyEvent.KEYCODE_PAGE_DOWN -> { step(-1); return true }
      KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> {
        // Opened on release, or the same press would pick a channel in the list.
        event.startTracking(); return true
      }
      KeyEvent.KEYCODE_INFO, KeyEvent.KEYCODE_MENU -> { showBanner(); return true }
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

  override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
    if (event.isTracking && keyCode in listOf(KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT)) {
      openPanel()
      return true
    }
    return super.onKeyUp(keyCode, event)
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
