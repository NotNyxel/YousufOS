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
 * jump to a channel number, OK opens the channel menu (ChannelPanel), INFO
 * shows what's on, Back returns. Red: favourite, green: subtitles, yellow:
 * sound, blue: hide the channel. Channels that don't play are skipped over
 * while zapping and reported (tuner-status), so YousufOS can hide them.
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
    /** The categories for the channel menu: [{label, ids: [...]}]. */
    @Volatile var groups = "[]"
    /** This TV has reported a picture at least once. */
    @Volatile private var everPlayed = false

    // TvInputManager.VIDEO_UNAVAILABLE_REASON_* (numbers: some exist only on newer Android).
    private const val TUNING = 1
    private const val WEAK_SIGNAL = 2
    private const val BUFFERING = 3
    private const val AUDIO_ONLY = 4
    private const val NOT_CONNECTED = 5
    private const val CAS_FIRST = 7 // 7..18: conditional access (encrypted channel / card)
    private const val CAS_LAST = 18
    private val COLOURS = setOf(KeyEvent.KEYCODE_PROG_RED, KeyEvent.KEYCODE_PROG_GREEN, KeyEvent.KEYCODE_PROG_YELLOW, KeyEvent.KEYCODE_PROG_BLUE)
  }

  private lateinit var tv: TvView
  private lateinit var banner: LinearLayout
  private lateinit var panel: ChannelPanel
  private lateinit var bannerNow: TextView
  private var listLabel = ""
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
    bannerNow = TextView(this).apply {
      setTextColor(0xD9FFFFFF.toInt())
      setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
      maxLines = 2
      visibility = View.GONE
    }
    val words = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    words.addView(bannerName)
    words.addView(bannerNow)
    banner.addView(bannerNumber)
    banner.addView(words)
    root.addView(banner, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.START).apply {
      setMargins(dp(40f).toInt(), 0, 0, dp(40f).toInt())
    })
    panel = ChannelPanel(this, epg = true)
    panel.onPick = { g, c ->
      if (c.id != current()?.optLong("id")) {
        previous = current()
        list = JSONArray(g.items.map { it.json })
        listLabel = g.label
        index = g.items.indexOf(c).coerceAtLeast(0)
        direction = 0
        tune()
      }
    }
    root.addView(panel, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
    setContentView(root)

    tv.setCallback(object : TvView.TvInputCallback() {
      override fun onVideoAvailable(inputId: String?) {
        hideStatus()
        plays()
      }

      override fun onVideoUnavailable(inputId: String?, reason: Int) {
        when (reason) {
          TUNING, BUFFERING -> showStatus(label("tuning"))
          WEAK_SIGNAL -> { showStatus(label("no_signal")); fails("signal") }
          AUDIO_ONLY -> { showStatus("📻  " + current()?.optString("name").orEmpty()); plays() }
          NOT_CONNECTED -> { showStatus(label("no_cable")); calm(); if (checking) finish() }
          in CAS_FIRST..CAS_LAST -> { showStatus(label("encrypted")); fails("encrypted") }
          else -> { showStatus(label("unavailable")); fails("unavailable") }
        }
      }

      override fun onContentBlocked(inputId: String?, rating: android.media.tv.TvContentRating?) {
        showStatus(label("blocked"))
        calm()
        if (checking) handler.postDelayed({ checkNext() }, 250)
      }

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
    list = try {
      JSONArray(i.getStringExtra(EXTRA_LIST) ?: "[]")
    } catch (_: Exception) {
      JSONArray()
    }
    if (list.length() == 0) {
      finish(); return
    }
    index = i.getIntExtra(EXTRA_INDEX, 0).coerceIn(0, list.length() - 1)
    listLabel = labels.optString("list")
    checking = labels.optBoolean("check")
    direction = 0
    buildPanel()
    tune()
  }

  // ------------------------------------------------------------- the channel menu
  private fun item(c: JSONObject) = ChannelPanel.Item(c.optLong("id").toString(), c.optLong("id"), c.optString("number"), c.optString("name"), c)

  private fun buildPanel() {
    val simple = labels.optBoolean("big")
    val every = try { JSONArray(all) } catch (_: Exception) { JSONArray() }
    val byId = HashMap<Long, ChannelPanel.Item>()
    for (k in 0 until every.length()) every.getJSONObject(k).let { byId[it.optLong("id")] = item(it) }
    val gs = ArrayList<ChannelPanel.Group>()
    val here = (0 until list.length()).map { item(list.getJSONObject(it)) }
    if (!simple) {
      val arr = try { JSONArray(groups) } catch (_: Exception) { JSONArray() }
      for (k in 0 until arr.length()) {
        val g = arr.getJSONObject(k)
        val ids = g.getJSONArray("ids")
        gs.add(ChannelPanel.Group(g.optString("label"), (0 until ids.length()).mapNotNull { byId[ids.getLong(it)] }))
      }
    }
    // The list being watched, if it isn't one of the categories (search, favourites...).
    if (gs.none { it.label == listLabel }) gs.add(0, ChannelPanel.Group(listLabel, here))
    val favs = labels.optJSONArray("favs") ?: JSONArray()
    panel.favourites = (0 until favs.length()).map { favs.getLong(it).toString() }.toMutableSet()
    panel.build(gs, textScale, if (simple) emptyList() else listOf(
      0xFFE05252.toInt() to label("fav"), 0xFF4CB86A.toInt() to label("subs"), 0xFFE8C23A.toInt() to label("sound"), 0xFF4A90E2.toInt() to label("hide"),
    ))
  }

  // ------------------------------------------------------------- channels that don't play
  private var direction = 0 // the way we were zapping (0: chosen directly)
  private var skipped = 0
  private var checking = false // trying every channel (Settings)
  private val checkedOk = ArrayList<Long>()
  private val checkedBad = JSONObject()
  private var failing = ""
  private val tooLong = Runnable { fails("unavailable", now = true) }
  private val giveUp = Runnable { gaveUp() }

  /** No more deciding whether this channel plays. */
  private fun calm() {
    handler.removeCallbacks(tooLong)
    handler.removeCallbacks(giveUp)
  }

  private fun plays() {
    calm()
    everPlayed = true
    skipped = 0
    direction = 0
    val id = current()?.optLong("id") ?: return
    if (checking) {
      checkedOk.add(id)
      handler.postDelayed({ checkNext() }, 250)
    } else Bridge.emit("tuner-status", JSONObject().put("id", id).put("ok", true).toString())
  }

  /** Doesn't play (yet): some channels need a moment, so it counts after a few seconds. */
  private fun fails(why: String, now: Boolean = false) {
    if (failing.isNotEmpty() && !now) {
      failing = why; return
    }
    if (current()?.optBoolean("radio") == true) return // nothing to see: can't tell
    failing = why
    handler.removeCallbacks(giveUp)
    handler.postDelayed(giveUp, if (now) 0 else 3500)
  }

  private fun gaveUp() {
    handler.removeCallbacks(tooLong)
    val id = current()?.optLong("id") ?: return
    if (checking) {
      checkedBad.put(id.toString(), failing)
      checkNext()
      return
    }
    Bridge.emit("tuner-status", JSONObject().put("id", id).put("ok", false).put("why", failing).toString())
    // Zapping: carry on to the next one that works (not for ever: the dish may be out).
    if (direction != 0 && labels.optBoolean("skip", true) && skipped < 12 && !panel.open) {
      skipped++
      step(direction)
    }
  }

  private fun checkNext() {
    if (!checking) return
    if (index + 1 >= list.length()) {
      finish(); return
    }
    index++
    tune()
  }

  private fun hideChannel(c: ChannelPanel.Item) {
    if (hideAsked != c.key) {
      hideAsked = c.key
      message(label("hide_again") + "  " + c.name)
      handler.postDelayed({ hideAsked = "" }, 4000)
      return
    }
    hideAsked = ""
    Bridge.emit("tuner-hide", JSONObject().put("id", c.id).put("name", c.name).toString())
    val watching = current()?.optLong("id") == c.id
    panel.remove(c.key)
    val rest = JSONArray()
    var at = 0
    for (i in 0 until list.length()) list.getJSONObject(i).let {
      if (it.optLong("id") != c.id) rest.put(it) else at = i
    }
    if (rest.length() == 0) {
      finish(); return
    }
    list = rest
    if (watching) {
      index = at % list.length()
      tune()
    } else index = (0 until list.length()).firstOrNull { list.getJSONObject(it).optLong("id") == playingId } ?: 0
    message(label("hidden") + "  " + c.name)
  }
  private var hideAsked = ""
  private var playingId = 0L

  private var labels = JSONObject()
  private val defaults = mapOf(
    "tuning" to "Tuning…",
    "no_signal" to "No signal. Check the dish cable, or scan again in the TV's settings.",
    "no_cable" to "The dish cable isn't connected to the TV.",
    "encrypted" to "This channel is encrypted (it needs an active card).",
    "unavailable" to "This channel isn't available right now.",
    "blocked" to "Blocked by the TV's parental controls.",
    "failed" to "Couldn't open the TV's tuner.",
    "fav" to "Favourite", "subs" to "Subtitles", "sound" to "Sound", "hide" to "Hide",
    "hide_again" to "Press blue again to hide", "hidden" to "Hidden:", "checking" to "Checking channels", "next" to "Next",
  )
  private fun label(key: String): String = labels.optString(key).ifEmpty { defaults[key] ?: key }

  private fun current(): JSONObject? = list.optJSONObject(index)

  private fun tune() {
    val ch = current() ?: return
    playingId = ch.optLong("id")
    failing = ""
    handler.removeCallbacks(giveUp)
    handler.removeCallbacks(tooLong)
    // Only on TVs that do say when a channel has started.
    if (checking) handler.postDelayed(tooLong, 7000) else if (everPlayed) handler.postDelayed(tooLong, 10000)
    showStatus(label("tuning"))
    try {
      tv.tune(ch.getString("input"), TvContract.buildChannelUri(ch.getLong("id")))
    } catch (e: Exception) {
      showStatus(label("failed"))
    }
    if (checking) {
      message("${label("checking")}  ${index + 1} / ${list.length()}   ·   ✓ ${checkedOk.size}   ✕ ${checkedBad.length()}")
      handler.removeCallbacks(hideBanner)
      return
    }
    showBanner()
    Bridge.emit("tuner-channel", JSONObject().put("index", index).put("id", ch.optLong("id")).put("name", ch.optString("name")).toString())
  }

  private fun openPanel() {
    if (checking) return
    panel.show(listLabel, playingId.toString())
    restartPanelTimer()
  }
  private fun closePanel() = panel.hide()
  private val hidePanel = Runnable { closePanel() }
  private fun restartPanelTimer() {
    handler.removeCallbacks(hidePanel)
    handler.postDelayed(hidePanel, 20000)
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
    bannerNow.visibility = View.GONE
    banner.animate().cancel()
    banner.alpha = 1f
    handler.removeCallbacks(hideBanner)
    handler.postDelayed(hideBanner, maxOf(2500L, text.length * 130L)) // long enough to read
  }

  private fun step(by: Int) {
    if (list.length() == 0) return
    if (skipped == 0) previous = current()
    direction = by
    index = ((index + by) % list.length() + list.length()) % list.length()
    tune()
  }

  private fun jumpTo(number: String) {
    if (number.isEmpty()) return
    for (i in 0 until list.length()) {
      if (list.getJSONObject(i).optString("number") == number) {
        previous = current()
        direction = 0
        index = i; tune(); return
      }
    }
    // A number outside this list (watching "Sports", typing 5): carry on in the full list.
    val every = try { JSONArray(all) } catch (_: Exception) { JSONArray() }
    for (i in 0 until every.length()) {
      if (every.getJSONObject(i).optString("number") == number) {
        previous = current()
        list = every
        listLabel = labels.optString("allLabel")
        direction = 0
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
    showNow(ch.optLong("id"))
    Epg.load(this, listOf(ch.optLong("id"))) { runOnUiThread { if (!isFinishing && playingId == ch.optLong("id")) showNow(playingId) } }
    banner.animate().cancel()
    banner.alpha = 1f
    handler.removeCallbacks(hideBanner)
    handler.postDelayed(hideBanner, 5000)
  }

  private fun showNow(id: Long) {
    val e = Epg.get(id)
    val time = android.text.format.DateFormat.getTimeFormat(this)
    val lines = ArrayList<String>()
    if (e != null && e.now.isNotEmpty()) lines.add(e.now + "   " + time.format(java.util.Date(e.start)) + " – " + time.format(java.util.Date(e.end)))
    if (e != null && e.next.isNotEmpty()) lines.add(label("next") + ": " + e.next + "   " + time.format(java.util.Date(e.nextAt)))
    bannerNow.text = lines.joinToString("\n")
    bannerNow.visibility = if (lines.isEmpty()) View.GONE else View.VISIBLE
  }

  private fun showStatus(text: String) {
    status.text = text
    status.visibility = View.VISIBLE
  }

  private fun hideStatus() {
    status.visibility = View.GONE
  }

  /** The coloured buttons: on the highlighted channel in the menu, or the one being watched. */
  private fun colour(code: Int) {
    val c = (if (panel.open) panel.selected else null) ?: current()?.let { item(it) } ?: return
    when (code) {
      KeyEvent.KEYCODE_PROG_RED -> {
        if (!panel.favourites.remove(c.key)) panel.favourites.add(c.key)
        if (panel.open) panel.refresh()
        Bridge.emit("tuner-fav", JSONObject().put("id", c.id).toString())
      }
      KeyEvent.KEYCODE_PROG_GREEN -> nextTrack(android.media.tv.TvTrackInfo.TYPE_SUBTITLE)
      KeyEvent.KEYCODE_PROG_YELLOW -> nextTrack(android.media.tv.TvTrackInfo.TYPE_AUDIO)
      // Not in Simple mode: a channel gone by accident is hard to explain.
      KeyEvent.KEYCODE_PROG_BLUE -> if (!labels.optBoolean("big")) hideChannel(c)
    }
  }

  override fun dispatchKeyEvent(event: KeyEvent): Boolean {
    Recorder.key(event)
    Keys.noteDigit(event)
    val code = event.keyCode
    val first = event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0
    // Checking every channel: Back stops it, nothing else interferes.
    if (checking) {
      if (code == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) finish()
      return true
    }
    if (Keys.held(event, { nextTrack(android.media.tv.TvTrackInfo.TYPE_SUBTITLE) }) { finish(); Bridge.emit("remote-action", "\"simple\"") }) return true
    if (code in COLOURS && Keys.custom[Keys.id(event)].let { it == null || it == "default" }) {
      if (first) colour(code)
      return true
    }
    if (panel.open) {
      restartPanelTimer()
      if (panel.key(event)) return true
    }
    // The TV and guide buttons open the list here; Apps, Kids... leave the channel and go there.
    val action = Keys.action(event)
    if (action == "livetv" && code != KeyEvent.KEYCODE_LAST_CHANNEL) {
      if (first) if (panel.open) closePanel() else openPanel()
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
        colour(KeyEvent.KEYCODE_PROG_RED)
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
    calm()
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
    if (checking) Bridge.emit("tuner-check", JSONObject().put("ok", JSONArray(checkedOk)).put("bad", checkedBad).put("total", list.length()).toString())
    if (Bridge.tuner === this) {
      Bridge.tuner = null
      Bridge.emit("player-closed", JSONObject().put("error", false).put("index", index).put("tuner", true).toString())
    }
    super.onDestroy()
  }
}
