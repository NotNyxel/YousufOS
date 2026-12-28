package com.nyxel.yousufos

import android.content.Intent
import android.graphics.Color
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
 * Opened by the Live TV page it starts as a list (Browse) with this same picture
 * shown small at the bottom. The picture is always laid out at the size of the
 * screen and only drawn smaller, so opening the channel is just that drawing
 * growing: the tuner isn't told anything and keeps playing. Internet channels
 * play here too (ExoPlayer) when they come from that list.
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
    /** Set just before starting: open as the Live TV page (see Browse). */
    @Volatile var browseWith: JSONObject? = null
    @Volatile var browseAll: JSONArray? = null // `all`, read already
    private const val IDLE = 10 * 60_000L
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
  private lateinit var root: FrameLayout
  private lateinit var stage: FrameLayout // the picture, on the whole screen or drawn small
  private lateinit var cover: View // black over the picture until there is one
  private var hush: View? = null // the page itself, over the small picture until there's something to see
  private var corners: View? = null // the page around the small picture's round corners
  private var settling = false // the TV is still making the picture small
  private lateinit var slotNote: TextView // what's wrong, in the small picture
  private var browse: Browse? = null
  private var browsing = false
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

    val fill = { FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT) }
    root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK); layoutDirection = View.LAYOUT_DIRECTION_LTR } // Browse has its own
    tv = TvView(this)
    stage = FrameLayout(this).apply { pivotX = 0f; pivotY = 0f }
    stage.addView(tv, fill())
    cover = View(this).apply { setBackgroundColor(Color.BLACK) }
    stage.addView(cover, fill())
    root.addView(stage, fill())
    slotNote = TextView(this).apply { setTextColor(0xD9FFFFFF.toInt()); gravity = Gravity.CENTER; visibility = View.GONE }
    root.addView(slotNote, FrameLayout.LayoutParams(1, 1, Gravity.TOP or Gravity.LEFT))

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
      typeface = Fonts.get(this@TunerActivity, true)[2]
      setPadding(0, 0, dp(18f).toInt(), 0)
    }
    bannerName = TextView(this).apply {
      setTextColor(Color.WHITE)
      setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f)
      typeface = Fonts.get(this@TunerActivity, true)[2]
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
      if (c.key != current()?.let { Browse.key(it) }) {
        previous = current()
        list = JSONArray(g.items.map { it.json })
        this@TunerActivity.words = null
        if (listLabel != g.label) panelReady = false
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
        if (net) return
        if (!checking) Trail.step("showing")
        rightVolume() // again: a TV can forget it while tuning
        picture(true)
        hideStatus()
        plays()
      }

      override fun onVideoUnavailable(inputId: String?, reason: Int) {
        if (net) return // let go of for an internet channel
        // A short break in the signal keeps the last picture, as on any TV.
        if (reason != BUFFERING) picture(false)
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
    Bridge.backUntil = 0
    val b = browseWith
    browseWith = null
    if (b != null) startBrowsing(b) else load(intent)
  }

  // ------------------------------------------------------------- the Live TV page
  private var words: List<JSONObject>? = null // the list `list` was made from
  private var tuned = "" // the channel the tuner or the player is on
  private var shows = false // it has a picture
  private var covered = false // the highlight is on another channel
  private var sound = false // the small picture has sound
  private var pageTo = "gone"
  private val idle = Runnable { leave("idle") }

  private fun startBrowsing(o: JSONObject) {
    Trail.step("native Live TV: opening")
    labels = o.optJSONObject("labels") ?: JSONObject()
    sound = o.optString("preview") == "sound"
    proxy = o.optString("proxy")
    val every = browseAll ?: JSONArray()
    browseAll = null
    val b = Browse(this, object : Browse.Host {
      override fun preview(list: List<JSONObject>, label: String, index: Int) {
        if (!browsing) return
        take(list, label, index)
        if (tuned != Browse.key(list[index])) tune()
        covered = false
        volume(if (sound) 1f else 0f)
        dress()
      }

      override fun cover(key: String) {
        val c = key.isEmpty() || key != tuned
        if (!browsing || c == covered) return
        covered = c
        if (c) calm()
        if (sound) volume(if (c) 0f else 1f)
        dress()
      }

      override fun watch(list: List<JSONObject>, label: String, index: Int) = open(list, label, index)

      override fun number(n: String) {
        val before = tuned
        jumpTo(n)
        if (tuned != before || current()?.optString("number") == n) grow() else browse?.notice(label("no_number").replace("{n}", n))
      }

      override fun close(to: String) = leave(to)
    }, o, every)
    b.favs = keys(o.optJSONArray("favs"))
    browse = b
    browsing = true
    covered = true
    root.addView(b, 0, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
    window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(b.ground))
    if (o.optString("preview") == "off") stage.visibility = View.INVISIBLE
    val s = b.slot
    // A little larger than the picture, so none of it shows around the edges.
    val m = 4
    hush = Backdrop.Piece(this, s.left.toInt() - m, s.top.toInt() - m).also {
      root.addView(it, root.indexOfChild(slotNote), FrameLayout.LayoutParams(s.width().toInt() + 2 * m, s.height().toInt() + 2 * m, Gravity.TOP or Gravity.LEFT).apply { leftMargin = s.left.toInt() - m; topMargin = s.top.toInt() - m })
    }
    corners = Backdrop.Piece(this, s.left.toInt() - m, s.top.toInt() - m).also {
      val k = s.width() * 0.045f
      it.around = android.graphics.Path().apply {
        fillType = android.graphics.Path.FillType.EVEN_ODD
        addRect(0f, 0f, s.width() + 2 * m, s.height() + 2 * m, android.graphics.Path.Direction.CW)
        addRoundRect(m.toFloat(), m.toFloat(), m + s.width(), m + s.height(), k, k, android.graphics.Path.Direction.CW)
      }
      root.addView(it, root.indexOfChild(hush), FrameLayout.LayoutParams(s.width().toInt() + 2 * m, s.height().toInt() + 2 * m, Gravity.TOP or Gravity.LEFT).apply { leftMargin = s.left.toInt() - m; topMargin = s.top.toInt() - m })
    }
    slotNote.typeface = Fonts.get(this, true)[0]
    slotNote.layoutParams = FrameLayout.LayoutParams(s.width().toInt(), s.height().toInt(), Gravity.TOP or Gravity.LEFT).apply { leftMargin = s.left.toInt(); topMargin = s.top.toInt() }
    slotNote.setTextSize(TypedValue.COMPLEX_UNIT_PX, s.height() * 0.075f)
    slotNote.setPadding((s.width() / 12).toInt(), 0, (s.width() / 12).toInt(), 0)
    small()
    banner.alpha = 0f
    dress()
    stillHere()
    Trail.step("native Live TV: made")
    root.viewTreeObserver.addOnPreDrawListener(object : android.view.ViewTreeObserver.OnPreDrawListener {
      private var n = 0
      override fun onPreDraw(): Boolean {
        if (++n == 3) {
          root.viewTreeObserver.removeOnPreDrawListener(this)
          Trail.step("native Live TV: drawn")
        }
        return true
      }
    })
  }

  /** The list and the place in it, without touching what's playing. */
  private fun take(l: List<JSONObject>, label: String, at: Int) {
    if (words !== l || list.length() != l.size) {
      list = JSONArray(l)
      words = l
      panelReady = false
    }
    listLabel = label
    index = at
    direction = 0
    skipped = 0
  }

  private fun open(l: List<JSONObject>, label: String, at: Int) {
    take(l, label, at)
    if (tuned != Browse.key(l[at])) tune()
    grow()
  }

  /** The same picture, from its corner to the whole screen. */
  private fun grow() {
    if (!browsing) return
    browsing = false
    covered = false
    settling = false
    handler.removeCallbacks(settled)
    browse?.pause()
    handler.removeCallbacks(idle)
    stage.visibility = View.VISIBLE
    slotNote.visibility = View.GONE
    volume(1f)
    dress()
    stage.animate().scaleX(1f).scaleY(1f).translationX(0f).translationY(0f).setDuration(260)
      .setInterpolator(android.view.animation.DecelerateInterpolator(1.6f)).withEndAction {
        if (browsing) return@withEndAction
        browse?.visibility = View.INVISIBLE // nothing under the picture to draw
        fit.small(false)
        netQuality(true)
        rightVolume()
      }.start()
    showBanner()
    announce()
    // Known to work already: watched, from now on.
    if (shows && !net) Bridge.emit("tuner-status", JSONObject().put("id", current()?.optLong("id")).put("ok", true).toString())
  }

  /** Back to the list; the channel stays on in the corner. */
  private fun shrink() {
    val b = browse ?: return
    browsing = true
    fit.small(true)
    direction = 0
    closePanel()
    status.visibility = View.GONE
    banner.animate().cancel()
    banner.alpha = 0f
    b.visibility = View.VISIBLE
    b.favs = panel.favourites
    // The TV needs about half a second to make a picture smaller (making it
    // larger is quick), so that isn't shown: the list comes up out of black,
    // and the picture joins it once it fits.
    settling = true
    covered = false
    small()
    dress()
    val dark = View(this).apply { setBackgroundColor(Color.BLACK) }
    root.addView(dark, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
    dark.animate().alpha(0f).setDuration(200).withEndAction { root.removeView(dark) }.start()
    handler.removeCallbacks(settled)
    handler.postDelayed(settled, 700)
    if (sound) volume(1f) else volume(0f)
    netQuality(false)
    b.follow(tuned)
    stillHere()
  }
  private val settled = Runnable { settling = false; dress() }

  private fun small() {
    val s = browse?.slot ?: return
    val d = resources.displayMetrics
    stage.animate().cancel()
    stage.scaleX = s.width() / d.widthPixels
    stage.scaleY = s.height() / d.heightPixels
    stage.translationX = s.left
    stage.translationY = s.top
  }

  /** Black and words, or the picture. */
  private fun dress() {
    val black = !shows
    if ((cover.visibility == View.VISIBLE) != black) cover.visibility = if (black) View.VISIBLE else View.GONE
    hush?.let { h ->
      val hide = browsing && (!shows || covered || settling)
      if (hide || !browsing) {
        h.animate().cancel()
        h.alpha = 1f
        val v = if (hide) View.VISIBLE else View.GONE
        if (h.visibility != v) h.visibility = v
      } else if (h.visibility == View.VISIBLE && h.alpha == 1f) {
        h.animate().alpha(0f).setDuration(180).withEndAction { if (h.alpha == 0f) h.visibility = View.GONE }.start()
      }
    }
    corners?.let { val v = if (browsing && stage.visibility == View.VISIBLE) View.VISIBLE else View.GONE; if (it.visibility != v) it.visibility = v }
    val say = if (browsing && !covered && stage.visibility == View.VISIBLE) said else ""
    if (slotNote.text.toString() != say) slotNote.text = say
    val v = if (say.isEmpty()) View.GONE else View.VISIBLE
    if (slotNote.visibility != v) slotNote.visibility = v
  }

  private fun picture(on: Boolean) {
    shows = on
    dress()
  }

  /** Never left silent: some TVs keep its volume for whatever opens the tuner next. */
  private fun letGoOfTuner() {
    try {
      Trail.step("letting go of the tuner")
      tv.setStreamVolume(1f)
      tv.reset()
      Trail.step("let go")
    } catch (_: Exception) {
    }
  }

  /** What it should be right now. */
  private fun rightVolume() = volume(if (browsing && (!sound || covered)) 0f else 1f)

  private fun volume(v: Float) {
    try { tv.setStreamVolume(v) } catch (_: Exception) {}
    exo?.volume = v
  }

  /** Nobody there for a while: back to the interface, whose screensaver takes over. */
  private fun stillHere() {
    handler.removeCallbacks(idle)
    if (browsing) handler.postDelayed(idle, IDLE)
  }

  /** The Live TV page is told straight away, so it knows before it's in front again. */
  override fun finish() {
    if (browse != null && Bridge.tuner === this) {
      handler.removeCallbacksAndMessages(null)
      letGo()
      gone()
    }
    super.finish()
    @Suppress("DEPRECATION")
    if (browse != null) overridePendingTransition(0, 0)
  }

  private fun gone() {
    if (Bridge.tuner !== this) return
    Bridge.tuner = null
    if (browse != null) Trail.step("native Live TV: closed ($pageTo)")
    Watch.where = ""
    val held = heldForAdhan && Bridge.adhanHold
    if (browse != null) Bridge.emit("browse-closed", JSONObject().put("to", if (held) "held" else pageTo).toString())
    val said = JSONObject().put("error", false).put("index", index).put("tuner", true).toString()
    // Only until the Adhan is over: then the channel carries on (Bridge.adhanDone).
    if (held) Bridge.left = "player-closed" to said else Bridge.emit("player-closed", said)
  }

  private fun leave(to: String) {
    pageTo = to
    finish()
  }

  /** From the interface: a category's channels (already read, off the UI thread). */
  fun browsePut(id: String, channels: List<JSONObject>?, text: String, action: String) = browse?.put(id, channels, text, action)
  fun browseSources(ss: JSONArray, every: JSONArray) = browse?.setSources(ss, every)
  fun browseClose() {
    if (browse != null) leave("page")
  }

  private fun keys(a: JSONArray?): MutableSet<String> = HashSet<String>().apply { for (i in 0 until (a?.length() ?: 0)) add(a!!.getString(i)) }

  // ------------------------------------------------------------- internet channels
  private var exo: androidx.media3.exoplayer.ExoPlayer? = null
  private var exoView: android.view.SurfaceView? = null
  private var exoWords: androidx.media3.ui.SubtitleView? = null
  private var exoKey: String? = null // the user agent the player was made for
  private var proxy = ""
  private var net = false // an internet channel is on

  private fun playNet(ch: JSONObject) {
    net = true
    letGoOfTuner()
    val ua = ch.optString("ua")
    if (exo == null || exoKey != ua) {
      dropNet()
      exoKey = ua
      val view = exoView ?: android.view.SurfaceView(this).also {
        exoView = it
        stage.addView(it, 1, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT, Gravity.CENTER))
        exoWords = androidx.media3.ui.SubtitleView(this).also { v -> stage.addView(v, 2, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)) }
      }
      // FFmpeg's sound decoders first, as in PlayerActivity.
      val renderers = androidx.media3.exoplayer.DefaultRenderersFactory(this).setEnableDecoderFallback(true)
        .setExtensionRendererMode(androidx.media3.exoplayer.DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER)
      val p = androidx.media3.exoplayer.ExoPlayer.Builder(this, renderers).setMediaSourceFactory(Media.sourceFactory(this, emptyMap(), ua, proxy)).build()
      p.setVideoSurfaceView(view)
      p.addListener(object : androidx.media3.common.Player.Listener {
        override fun onRenderedFirstFrame() {
          if (!net) return
          picture(true)
          hideStatus()
          calm()
          skipped = 0
        }
        override fun onPlaybackStateChanged(state: Int) {
          // Only sound (internet radio): there won't be a picture.
          if (!net || state != androidx.media3.common.Player.STATE_READY) return
          val gs = p.currentTracks.groups
          if (gs.isNotEmpty() && gs.none { it.type == androidx.media3.common.C.TRACK_TYPE_VIDEO }) showStatus("📻  " + current()?.optString("name").orEmpty())
        }
        override fun onCues(cues: androidx.media3.common.text.CueGroup) {
          exoWords?.setCues(cues.cues)
        }
        override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
          if (!net) return
          // Fell behind the live edge: on from now.
          if (error.errorCode == androidx.media3.common.PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) {
            p.seekToDefaultPosition(); p.prepare(); return
          }
          calm()
          picture(false)
          showStatus(label("net_unavailable"))
        }
        override fun onVideoSizeChanged(v: androidx.media3.common.VideoSize) {
          if (v.width == 0 || v.height == 0 || stage.width == 0) return
          if (net) view.post { fit.size(v.width, v.height, v.pixelWidthHeightRatio) }
          val k = minOf(stage.width.toFloat() / v.width, stage.height.toFloat() / v.height)
          val w = (v.width * k * v.pixelWidthHeightRatio).toInt().coerceAtMost(stage.width)
          val h = (v.height * k).toInt()
          val lp = view.layoutParams as FrameLayout.LayoutParams
          if (lp.width == w && lp.height == h) return
          view.layoutParams = FrameLayout.LayoutParams(w, h, Gravity.CENTER)
        }
      })
      exo = p
    }
    exoView?.visibility = View.VISIBLE
    exoView?.let { fit.small(browsing); fit.channel(Browse.key(ch), it, it) }
    tv.visibility = View.INVISIBLE
    netQuality(!browsing)
    exo?.apply {
      volume = if (browsing && !sound) 0f else 1f
      setMediaItem(androidx.media3.common.MediaItem.fromUri(ch.optString("url").trim()))
      prepare()
      playWhenReady = true
    }
  }

  /** Small, a small stream will do: light on the TV and on the internet. */
  private fun netQuality(full: Boolean) {
    val p = exo ?: return
    if (!net) return
    val b = p.trackSelectionParameters.buildUpon()
    if (full) b.clearVideoSizeConstraints() else b.setMaxVideoSize(960, 540)
    p.trackSelectionParameters = b.build()
  }

  private fun stopNet() {
    if (!net) return
    net = false
    exo?.stop()
    exo?.clearMediaItems()
    exoWords?.setCues(emptyList())
    exoView?.visibility = View.INVISIBLE
    tv.visibility = View.VISIBLE
  }
  private fun dropNet() {
    exo?.release()
    exo = null
  }

  private fun nextNetTrack(type: Int) {
    val p = exo ?: return
    val text = type == androidx.media3.common.C.TRACK_TYPE_TEXT
    val gs = p.currentTracks.groups.filter { it.type == type && it.isSupported }
    if (gs.isEmpty() || (!text && gs.size < 2)) return message(if (text) "CC  —" else "♪  —")
    val on = gs.indexOfFirst { it.isSelected }
    val next = if (text && on == gs.size - 1) -1 else (on + 1) % gs.size
    val b = p.trackSelectionParameters.buildUpon().clearOverridesOfType(type).setTrackTypeDisabled(type, next < 0)
    if (next >= 0) b.setOverrideForType(androidx.media3.common.TrackSelectionOverride(gs[next].mediaTrackGroup, 0))
    p.trackSelectionParameters = b.build()
    val f = if (next >= 0) gs[next].getTrackFormat(0) else null
    message((if (text) "CC  " else "♪  ") + (f?.let { it.label ?: it.language?.let { l -> java.util.Locale.forLanguageTag(l).displayLanguage } ?: "${next + 1}" } ?: "OFF"))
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
    if (labels.has("proxy")) proxy = labels.optString("proxy")
    checking = labels.optBoolean("check")
    direction = 0
    words = null
    panelReady = false
    panel.favourites = HashSet<String>().apply { labels.optJSONArray("favs")?.let { a -> for (k in 0 until a.length()) add("tv:${a.getLong(k)}") } }
    tune()
  }

  // ------------------------------------------------------------- the channel menu
  private fun item(c: JSONObject) = ChannelPanel.Item(Browse.key(c), c.optLong("id"), c.optString("number"), c.optString("name"), c)

  // Made when it's first opened, not while a channel is starting.
  private var panelReady = false
  private fun buildPanel() {
    panelReady = true
    // Simple mode keeps it to one list, except in "All channels".
    val simple = labels.optBoolean("big") && !labels.optBoolean("full")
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
    panel.arabic = labels.optString("lang") == "ar"
    panel.build(gs, textScale, listOf(
      0xFFE05252.toInt() to label("fav"), 0xFF4CB86A.toInt() to label("search"), 0xFFE8C23A.toInt() to label("sound"),
    ) + if (simple) emptyList() else listOf(0xFF4A90E2.toInt() to label("hide")))
    // Search looks through the dish, and an internet list being watched.
    val mine = byId.values.mapTo(HashSet()) { it.key }
    panel.searchIn(ChannelPanel.Group(labels.optString("allLabel"), (0 until every.length()).mapNotNull { byId[every.getJSONObject(it).optLong("id")] } + here.filter { it.key !in mine }), label("search"), label("none"))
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
    val id = current()?.optLong("id")?.takeIf { it > 0 } ?: return
    if (checking) {
      checkedOk.add(id)
      handler.postDelayed({ checkNext() }, 250)
    } else Bridge.emit("tuner-status", JSONObject().put("id", id).put("ok", true).put("preview", browsing).toString())
  }

  /** Doesn't play (yet): some channels need a moment, so it counts after a few seconds. */
  private fun fails(why: String, now: Boolean = false) {
    if (failing.isNotEmpty() && !now) {
      failing = why; return
    }
    if (net || current()?.optBoolean("radio") == true) return // nothing to see: can't tell
    failing = why
    handler.removeCallbacks(giveUp)
    handler.postDelayed(giveUp, if (now) 0 else 3500)
  }

  private fun gaveUp() {
    handler.removeCallbacks(tooLong)
    val id = current()?.optLong("id")?.takeIf { it > 0 } ?: return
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
    if (browse != null) Bridge.emit("browse-hide", JSONObject().put("url", c.key).toString())
    else Bridge.emit("tuner-hide", JSONObject().put("id", c.id).put("name", c.name).toString())
    val watching = current()?.let { Browse.key(it) } == c.key
    browse?.remove(c.key)
    panel.remove(c.key)
    val rest = JSONArray()
    var at = 0
    for (i in 0 until list.length()) list.getJSONObject(i).let {
      if (Browse.key(it) != c.key) rest.put(it) else at = i
    }
    if (rest.length() == 0) {
      finish(); return
    }
    list = rest
    words = null
    if (watching) {
      index = at % list.length()
      tune()
    } else index = (0 until list.length()).firstOrNull { Browse.key(list.getJSONObject(it)) == tuned } ?: 0
    message(label("hidden") + "  " + c.name)
  }
  private var hideAsked = ""
  private var playingId = 0L

  /** Black bars at the sides: held OK goes through the ways to fill them. */
  private val fit by lazy { Fit(this, { message(it) }, { label(it) }) }
  private var okHeld = false

  private var labels = JSONObject()
  private val defaults = mapOf(
    "tuning" to "Tuning…",
    "no_signal" to "No signal. Check the dish cable, or scan again in the TV's settings.",
    "no_cable" to "The dish cable isn't connected to the TV.",
    "encrypted" to "This channel is encrypted (it needs an active card).",
    "unavailable" to "This channel isn't available right now.",
    "net_unavailable" to "This channel isn't working right now. Try another.",
    "no_number" to "There's no channel {n}",
    "blocked" to "Blocked by the TV's parental controls.",
    "failed" to "Couldn't open the TV's tuner.",
    "search" to "Search", "none" to "No channels found.", "fav" to "Favourite", "subs" to "Subtitles", "sound" to "Sound", "hide" to "Hide",
    "hide_again" to "Press blue again to hide", "hidden" to "Hidden:", "checking" to "Checking channels", "next" to "Next",
    "fit_fill" to "Fills the screen", "fit_stretch" to "Wider, nothing cut off", "fit_zoom" to "Zoomed in", "fit_plain" to "As it's sent", "fit_hint" to "Hold OK: picture size",
  )
  private fun label(key: String): String = labels.optString(key).ifEmpty { defaults[key] ?: key }

  private fun current(): JSONObject? = list.optJSONObject(index)

  private fun tune() {
    val ch = current() ?: return
    playingId = ch.optLong("id")
    tuned = Browse.key(ch)
    picture(false)
    failing = ""
    handler.removeCallbacks(giveUp)
    handler.removeCallbacks(tooLong)
    // Only on TVs that do say when a channel has started.
    if (checking) handler.postDelayed(tooLong, 7000) else if (everPlayed) handler.postDelayed(tooLong, 10000)
    showStatus(label("tuning"))
    try {
      if (ch.has("input")) {
        stopNet()
        if (!checking) { fit.small(browsing); fit.channel(Browse.key(ch), tv, null) }
        if (!checking) Trail.step("asking the tuner for channel ${ch.getLong("id")} on ${ch.getString("input")}${if (browsing) " (small)" else ""}")
        rightVolume()
        tv.tune(ch.getString("input"), TvContract.buildChannelUri(ch.getLong("id")))
        if (!checking) Trail.step("the tuner took it")
      } else playNet(ch)
    } catch (e: Exception) {
      showStatus(label("failed"))
    }
    if (checking) {
      message("${label("checking")}  ${index + 1} / ${list.length()}   ·   ✓ ${checkedOk.size}   ✕ ${checkedBad.length()}")
      handler.removeCallbacks(hideBanner)
      return
    }
    if (browsing) return // only a look at it
    showBanner()
    announce()
  }

  private fun announce() {
    val ch = current() ?: return
    if (ch.has("input")) Bridge.emit("tuner-channel", JSONObject().put("index", index).put("id", ch.optLong("id")).put("name", ch.optString("name")).toString())
    else Bridge.emit("player-channel", JSONObject().put("url", ch.optString("url")).put("name", ch.optString("name")).toString())
  }

  private fun openPanel() {
    if (checking) return
    if (!panelReady) buildPanel()
    panel.show(listLabel, tuned)
    restartPanelTimer()
  }
  private fun closePanel() = panel.hide()
  private val hidePanel = Runnable { closePanel() }
  private fun restartPanelTimer() {
    handler.removeCallbacks(hidePanel)
    handler.postDelayed(hidePanel, if (panel.searching) 90000 else 20000)
  }

  // ------------------------------------------------------------- subtitles, sound
  private fun nextTrack(type: Int) {
    if (net) return nextNetTrack(if (type == android.media.tv.TvTrackInfo.TYPE_SUBTITLE) androidx.media3.common.C.TRACK_TYPE_TEXT else androidx.media3.common.C.TRACK_TYPE_AUDIO)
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
    if (browsing) {
      browse?.notice(text)
      return
    }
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
    // Internet channels have no numbers of their own: their place in the list.
    val place = (number.toIntOrNull() ?: 0) - 1
    if (!browsing && current()?.has("input") == false && place in 0 until list.length()) {
      previous = current()
      direction = 0
      index = place; tune(); return
    }
    // A number outside this list (watching "Sports", typing 5): carry on in the full list.
    val every = try { JSONArray(all) } catch (_: Exception) { JSONArray() }
    for (i in 0 until every.length()) {
      if (every.getJSONObject(i).optString("number") == number) {
        previous = current()
        list = every
        words = null
        panelReady = false
        listLabel = labels.optString("allLabel")
        direction = 0
        index = i; tune(); return
      }
    }
    if (browsing) return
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

  private var toldFor = -1L
  private fun showNow(id: Long) {
    val e = Epg.get(id)
    val time = android.text.format.DateFormat.getTimeFormat(this)
    val lines = ArrayList<String>()
    if (e != null && e.now.isNotEmpty()) lines.add(e.now + "   " + time.format(java.util.Date(e.start)) + " – " + time.format(java.util.Date(e.end)))
    if (e != null && e.next.isNotEmpty()) lines.add(label("next") + ": " + e.next + "   " + time.format(java.util.Date(e.nextAt)))
    // Said the first few times only.
    val told = getSharedPreferences("fit", 0)
    if (!labels.optBoolean("big") && !browsing && told.getInt("told", 0) < 8) { lines.add(label("fit_hint")); if (toldFor != id) { toldFor = id; told.edit().putInt("told", told.getInt("told", 0) + 1).apply() } }
    bannerNow.text = lines.joinToString("\n")
    bannerNow.visibility = if (lines.isEmpty()) View.GONE else View.VISIBLE
  }

  private var said = ""
  private fun showStatus(text: String) {
    said = text
    status.text = text
    status.visibility = if (browsing) View.GONE else View.VISIBLE
    dress()
  }

  private fun hideStatus() {
    said = ""
    status.visibility = View.GONE
    dress()
  }

  /** The coloured buttons: on the highlighted channel in the menu, or the one being watched. */
  private fun colour(code: Int) {
    if (code == KeyEvent.KEYCODE_PROG_GREEN && panel.open) {
      panel.search()
      return restartPanelTimer()
    }
    if (panel.searching && panel.selected == null) return
    val c = (if (panel.open) panel.selected else null) ?: current()?.let { item(it) } ?: return
    when (code) {
      KeyEvent.KEYCODE_PROG_RED -> {
        if (!panel.favourites.remove(c.key)) panel.favourites.add(c.key)
        if (panel.open) panel.refresh()
        if (c.id > 0) Bridge.emit("tuner-fav", JSONObject().put("id", c.id).toString())
        else Bridge.emit("player-fav", JSONObject().put("url", c.key).toString())
      }
      KeyEvent.KEYCODE_PROG_GREEN -> nextTrack(android.media.tv.TvTrackInfo.TYPE_SUBTITLE)
      KeyEvent.KEYCODE_PROG_YELLOW -> nextTrack(android.media.tv.TvTrackInfo.TYPE_AUDIO)
      // Not in Simple mode: a channel gone by accident is hard to explain.
      KeyEvent.KEYCODE_PROG_BLUE -> if (c.id <= 0 && !labels.optBoolean("big") && labels.optString("record").isNotEmpty()) Bridge.emit("record-key", JSONObject().put("url", c.key).toString()) else if (!labels.optBoolean("big") || labels.optBoolean("full")) hideChannel(c)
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
    stillHere()
    // OK held while watching (not in Simple mode, where it would only puzzle someone).
    if (!browsing && !panel.open && !labels.optBoolean("big") && (Keys.isOk(code) || code == KeyEvent.KEYCODE_ENTER)) {
      if (first) okHeld = false
      else if (event.action == KeyEvent.ACTION_DOWN) { if (!okHeld && event.eventTime - event.downTime >= 600) { okHeld = true; fit.next() }; return true }
      else if (okHeld) { okHeld = false; return true }
    }
    if (code == KeyEvent.KEYCODE_TV_ZOOM_MODE) { if (first && !browsing) fit.next(); return true }
    if (Keys.held(event, { if (!browsing) nextTrack(android.media.tv.TvTrackInfo.TYPE_SUBTITLE) }) { finish(); Bridge.emit("remote-action", "\"simple\"") }) return true
    if (code in COLOURS && Keys.custom[Keys.id(event)].let { it == null || it == "default" }) {
      if (first) if (browsing) browse?.colour(code) else colour(code)
      return true
    }
    if (panel.open) {
      restartPanelTimer()
      if (panel.key(event)) return true
    }
    // The TV and guide buttons open the list here; Apps, Kids... leave the channel and go there.
    val action = Keys.action(event)
    if (action == "livetv" && code != KeyEvent.KEYCODE_LAST_CHANNEL) {
      if (first && !browsing) if (panel.open) closePanel() else openPanel()
      return true
    }
    if (action != null && action != "livetv") {
      if (first) {
        finish()
        Bridge.emit("remote-action", JSONObject.quote(action))
      }
      return true
    }
    if (browsing && browse?.key(event) == true) return true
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
        val c = current()
        if (c != null && !c.has("input") && labels.optString("record").isNotEmpty()) { if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) Bridge.emit("record-key", JSONObject().put("url", Browse.key(c)).toString()) } else colour(KeyEvent.KEYCODE_PROG_RED)
        return true
      }
      KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_CHANNEL_UP, KeyEvent.KEYCODE_PAGE_UP -> { step(1); return true }
      KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_CHANNEL_DOWN, KeyEvent.KEYCODE_PAGE_DOWN -> { step(-1); return true }
      KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> {
        // Opened on release, or the same press would pick a channel in the list.
        event.startTracking(); return true
      }
      KeyEvent.KEYCODE_INFO, KeyEvent.KEYCODE_MENU -> { showBanner(); return true }
      KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ESCAPE -> {
        if (browse == null) finish()
        else if (event.repeatCount == 0) {
          backDown = true
        }
        return true
      }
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

  // Back to the list on release, or the same press would go on to leave the list.
  private var backDown = false

  override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
    if (backDown && (keyCode == KeyEvent.KEYCODE_BACK || keyCode == KeyEvent.KEYCODE_ESCAPE)) {
      backDown = false
      shrink()
      return true
    }
    if (event.isTracking && keyCode in listOf(KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT)) {
      openPanel()
      return true
    }
    return super.onKeyUp(keyCode, event)
  }

  // ------------------------------------------------------------- the Adhan
  /** The Adhan is starting: stop the picture and wait behind YousufOS. */
  /** To open the same channel again; null: only its list was open, or the channels were being checked. */
  fun again(): Intent? {
    if (browsing || checking || current() == null) return null
    return Intent(this, TunerActivity::class.java).putExtra(EXTRA_LIST, list.toString()).putExtra(EXTRA_INDEX, index)
      .putExtra(EXTRA_LABELS, JSONObject(labels.toString()).put("list", listLabel).put("proxy", proxy).toString())
  }
  fun holdForAdhan() {
    heldForAdhan = true
    calm()
    letGo()
  }

  private fun letGo() {
    browse?.pause()
    stopNet()
    letGoOfTuner()
    tuned = ""
    picture(false)
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    if (intent.getBooleanExtra(EXTRA_RESUME, false)) {
      // After the Adhan: the same channel again.
      if (heldForAdhan) {
        heldForAdhan = false
        if (browsing) browse?.again() else tune()
      }
      return
    }
    load(intent)
  }

  override fun onStop() {
    super.onStop()
    if (!isFinishing && (heldForAdhan || Bridge.adhanHold)) {
      heldForAdhan = true
      letGo()
      return
    }
    if (!isFinishing) finish()
  }

  override fun onDestroy() {
    fit.stop()
    handler.removeCallbacksAndMessages(null)
    letGoOfTuner()
    dropNet()
    if (checking) Bridge.emit("tuner-check", JSONObject().put("ok", JSONArray(checkedOk)).put("bad", checkedBad).put("total", list.length()).toString())
    gone()
    super.onDestroy()
  }
}
