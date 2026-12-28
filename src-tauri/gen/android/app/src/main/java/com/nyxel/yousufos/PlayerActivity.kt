package com.nyxel.yousufos

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import org.json.JSONArray
import org.json.JSONObject

object Media {
  const val UA = "YousufOS (Android TV)"

  fun headers(o: JSONObject?): Map<String, String> {
    val m = HashMap<String, String>()
    o?.keys()?.forEach { k -> m[k] = o.optString(k) }
    return m
  }

  fun sourceFactory(ctx: Context, headers: Map<String, String>, userAgent: String?, proxy: String? = null): DefaultMediaSourceFactory {
    // Live TV through the proxy: "http://100.x.y.z:8888" (or socks5://...).
    val p = proxy?.trim().orEmpty()
    if (p.isNotEmpty()) {
      try {
        val u = Uri.parse(if (p.contains("://")) p else "http://$p")
        val type = if (u.scheme?.startsWith("socks") == true) java.net.Proxy.Type.SOCKS else java.net.Proxy.Type.HTTP
        val client = okhttp3.OkHttpClient.Builder()
          .proxy(java.net.Proxy(type, java.net.InetSocketAddress.createUnresolved(u.host ?: "", if (u.port > 0) u.port else 8888)))
          .connectTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
          .readTimeout(20, java.util.concurrent.TimeUnit.SECONDS)
          .followSslRedirects(true)
          .build()
        val ok = androidx.media3.datasource.okhttp.OkHttpDataSource.Factory(client)
          .setUserAgent(if (userAgent.isNullOrEmpty()) UA else userAgent)
          .setDefaultRequestProperties(headers)
        return DefaultMediaSourceFactory(DefaultDataSource.Factory(ctx, ok))
      } catch (_: Exception) {
        // A bad address: play directly.
      }
    }
    val http = DefaultHttpDataSource.Factory()
      .setUserAgent(if (userAgent.isNullOrEmpty()) UA else userAgent)
      .setAllowCrossProtocolRedirects(true)
      .setConnectTimeoutMs(15000)
      .setReadTimeoutMs(20000)
      .setDefaultRequestProperties(headers)
    return DefaultMediaSourceFactory(DefaultDataSource.Factory(ctx, http))
  }

  fun subtitleMime(url: String): String {
    val path = Uri.parse(url).path?.lowercase() ?: ""
    return when {
      path.endsWith(".srt") || path.endsWith(".subrip") -> MimeTypes.APPLICATION_SUBRIP
      path.endsWith(".ass") || path.endsWith(".ssa") -> MimeTypes.TEXT_SSA
      path.endsWith(".ttml") || path.endsWith(".xml") -> MimeTypes.APPLICATION_TTML
      else -> MimeTypes.TEXT_VTT
    }
  }
}

/**
 * The YousufOS video player: Jellyfin, Live TV, cameras and downloads. It
 * reports to the interface with the same events as the laptop's player
 * (media-progress, media-closed, player-closed, media-key).
 */
class PlayerActivity : ComponentActivity() {
  companion object {
    const val EXTRA_RESUME = "yousufos.resume"
  }

  private lateinit var req: JSONObject
  private lateinit var player: ExoPlayer
  private lateinit var view: PlayerView
  private lateinit var label: TextView
  private lateinit var toast: TextView
  private val handler = Handler(Looper.getMainLooper())
  private var pid = 0
  private var live = false
  private var okToApp = false
  private var channel = 0
  private var channels = JSONArray()
  private var entries = JSONArray()
  private var started = 0L
  private var failed = false
  private var reported = false
  private var tracksAppliedFor = -1
  private var lastEmit = 0L

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    req = JSONObject(intent.getStringExtra("req") ?: "{}")
    pid = req.optInt("pid")
    live = req.optString("kind") == "live"
    okToApp = req.optBoolean("okToApp", false)
    started = System.currentTimeMillis()
    Bridge.player = this
    Bridge.backUntil = 0
    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    WindowCompat.setDecorFitsSystemWindows(window, false)
    WindowInsetsControllerCompat(window, window.decorView).hide(WindowInsetsCompat.Type.systemBars())

    val headers = Media.headers(req.optJSONObject("headers"))
    // FFmpeg's audio decoders (AAC, AC-3, MP2, DTS...) as well as the TV's own:
    // some channels' sound is silent on a TV's built-in decoder. Live TV uses
    // FFmpeg first; films use the TV's decoder and FFmpeg when it can't.
    val renderers = androidx.media3.exoplayer.DefaultRenderersFactory(this)
      .setEnableDecoderFallback(true)
      .setExtensionRendererMode(
        if (live) androidx.media3.exoplayer.DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER
        else androidx.media3.exoplayer.DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON,
      )
    player = ExoPlayer.Builder(this, renderers).setMediaSourceFactory(Media.sourceFactory(this, headers, req.optString("userAgent"), if (live) req.optString("proxy") else null)).build()
    view = PlayerView(this).apply {
      player = this@PlayerActivity.player
      setShutterBackgroundColor(Color.BLACK)
      setBackgroundColor(Color.BLACK)
      controllerShowTimeoutMs = 4000
      setShowSubtitleButton(true)
      keepScreenOn = true
      if (live) {
        setShowFastForwardButton(false)
        setShowRewindButton(false)
      }
    }
    label = overlayText(26f, Gravity.TOP or Gravity.START)
    toast = overlayText(22f, Gravity.TOP or Gravity.CENTER_HORIZONTAL)
    val root = FrameLayout(this).apply {
      layoutDirection = android.view.View.LAYOUT_DIRECTION_LTR
      setBackgroundColor(Color.BLACK)
      addView(view, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
      addView(label, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.START).apply { setMargins(60, 50, 60, 0) })
      addView(toast, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply { setMargins(0, 50, 0, 0) })
    }
    if (live) {
      panel = ChannelPanel(this, epg = false)
      panel?.onPick = { _, c ->
        channel = c.id.toInt()
        playChannel()
      }
      root.addView(panel, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }
    setContentView(root)

    player.addListener(object : Player.Listener {
      override fun onVideoSizeChanged(v: androidx.media3.common.VideoSize) { if (live) fit.size(v.width, v.height, v.pixelWidthHeightRatio) }
      override fun onPlayerError(error: PlaybackException) {
        failed = true
        if (live) {
          showToast(getString2("This channel isn't working right now. Try another."), 5000)
        } else {
          showToast(getString2("Can't play this."), 3000)
          handler.postDelayed({ close() }, 2500)
        }
      }

      override fun onPlaybackStateChanged(state: Int) {
        if (state == Player.STATE_ENDED && !live) close()
        if (state == Player.STATE_READY) progress(force = true)
      }

      override fun onIsPlayingChanged(isPlaying: Boolean) = progress(force = true)

      override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        tracksAppliedFor = -1
        progress(force = true)
      }

      override fun onTracksChanged(tracks: Tracks) = applyTracks(tracks)
    })

    if (live) {
      channels = req.optJSONArray("entries") ?: JSONArray()
      channel = req.optInt("index", 0).coerceIn(0, (channels.length() - 1).coerceAtLeast(0))
      playChannel()
    } else {
      entries = req.optJSONArray("entries") ?: JSONArray()
      val items = (0 until entries.length()).map { i -> mediaItem(entries.getJSONObject(i)) }
      val at = req.optInt("first", 0).coerceIn(0, (items.size - 1).coerceAtLeast(0)) // (carried on after the Adhan)
      val first = entries.optJSONObject(at)
      val startMs = ((first?.optDouble("start", 0.0) ?: 0.0).coerceAtLeast(0.0) * 1000).toLong()
      player.setMediaItems(items, at, startMs)
      player.prepare()
      player.playWhenReady = first?.optBoolean("pause", false) != true
      if (req.optBoolean("audioOnly")) view.useArtwork = true
    }
    tick()
  }

  private fun getString2(s: String) = s

  private fun overlayText(size: Float, g: Int) = TextView(this).apply {
    setTextSize(TypedValue.COMPLEX_UNIT_SP, size)
    setTextColor(Color.WHITE)
    setShadowLayer(8f, 0f, 2f, Color.BLACK)
    setBackgroundColor(0xB3000000.toInt())
    setPadding(36, 18, 36, 18)
    gravity = g
    alpha = 0f
  }

  private fun mediaItem(e: JSONObject): MediaItem {
    val b = MediaItem.Builder().setUri(e.optString("url").trim())
      .setMediaMetadata(MediaMetadata.Builder().setTitle(e.optString("title")).build())
    val subs = e.optJSONArray("sub_files")
    if (subs != null && subs.length() > 0) {
      b.setSubtitleConfigurations((0 until subs.length()).map { i ->
        val u = subs.getString(i)
        MediaItem.SubtitleConfiguration.Builder(Uri.parse(u)).setMimeType(Media.subtitleMime(u)).setLanguage("und").build()
      })
    }
    return b.build()
  }

  /** Audio and subtitle choices from Jellyfin (mpv numbering: 1 = first track of that kind). */
  private fun applyTracks(tracks: Tracks) {
    if (live) return
    val idx = player.currentMediaItemIndex
    if (tracksAppliedFor == idx || tracks.groups.isEmpty()) return
    tracksAppliedFor = idx
    val e = entries.optJSONObject(idx) ?: return
    val params = player.trackSelectionParameters.buildUpon()
    val audio = tracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }
    val text = tracks.groups.filter { it.type == C.TRACK_TYPE_TEXT }
    if (!e.isNull("aid")) {
      val a = e.optInt("aid", 0) - 1
      if (a in audio.indices) params.setOverrideForType(TrackSelectionOverride(audio[a].mediaTrackGroup, 0))
    }
    if (!e.isNull("sid")) {
      val s = e.optInt("sid", 0)
      if (s <= 0) params.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
      else if (s - 1 in text.indices) {
        params.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
        params.setOverrideForType(TrackSelectionOverride(text[s - 1].mediaTrackGroup, 0))
      }
    }
    player.trackSelectionParameters = params.build()
  }

  // ------------------------------------------------------------- live TV
  private fun playChannel() {
    val c = channels.optJSONObject(channel) ?: return
    failed = false
    player.setMediaItem(MediaItem.Builder().setUri(c.optString("url").trim())
      .setMediaMetadata(MediaMetadata.Builder().setTitle(c.optString("name")).build()).build())
    player.prepare()
    player.playWhenReady = true
    showLabel("${channel + 1}  ${c.optString("name")}")
    (view.videoSurfaceView as? android.view.SurfaceView)?.let { fit.small(false); fit.channel(c.optString("url"), it, it) }
    Bridge.emit("player-channel", JSONObject().put("index", channel).put("name", c.optString("name")).toString())
  }

  // ------------------------------------------------------------- the channel menu (OK) and coloured buttons
  private var panel: ChannelPanel? = null
  private val favs = HashSet<String>()
  private val fit by lazy { Fit(this, { showToast(it, 2600) }, { k -> word(k, mapOf("fit_fill" to "Fills the screen", "fit_stretch" to "Wider, nothing cut off", "fit_zoom" to "Zoomed in", "fit_plain" to "As it's sent")[k] ?: k) }) }
  private var okHeld = false
  private fun word(k: String, d: String) = (req.optJSONObject("words")?.optString(k) ?: "").ifEmpty { d }

  private fun openPanel() {
    val p = panel ?: return
    if (favs.isEmpty()) req.optJSONArray("favs")?.let { a -> for (i in 0 until a.length()) favs.add(a.getString(i)) }
    val items = (0 until channels.length()).map { i ->
      val c = channels.getJSONObject(i)
      ChannelPanel.Item(c.optString("url"), i.toLong(), "${i + 1}", c.optString("name"), c)
    }
    p.favourites = favs
    val simple = req.optBoolean("big")
    val all = ChannelPanel.Group(word("list", word("channels", "Channels")), items)
    p.arabic = req.optJSONObject("words")?.optString("lang") == "ar"
    p.build(listOf(all), if (simple) 1.5f else 1f, listOf(
      0xFFE05252.toInt() to word("fav", "Favourite"), 0xFF4CB86A.toInt() to word("search", "Search"), 0xFFE8C23A.toInt() to word("sound", "Sound"),
    ) + if (word("record", "").isEmpty()) emptyList() else listOf(0xFF4C8AE8.toInt() to word("record", "Record")))
    p.searchIn(all, word("search", "Search"), word("none", "No channels found."))
    p.show("", channels.optJSONObject(channel)?.optString("url") ?: "")
  }

  private fun colour(code: Int): Boolean {
    if (code != KeyEvent.KEYCODE_PROG_GREEN && panel?.searching == true && panel?.selected == null) return true
    when (code) {
      KeyEvent.KEYCODE_PROG_RED -> {
        val url = (if (panel?.open == true) panel?.selected?.key else null) ?: channels.optJSONObject(channel)?.optString("url") ?: return true
        if (live) {
          if (!favs.remove(url)) favs.add(url)
          panel?.takeIf { it.open }?.refresh()
          Bridge.emit("player-fav", JSONObject().put("url", url).toString())
        }
      }
      KeyEvent.KEYCODE_PROG_GREEN -> if (panel?.open == true) panel?.search() else nextTrack(C.TRACK_TYPE_TEXT)
      KeyEvent.KEYCODE_PROG_YELLOW -> nextTrack(C.TRACK_TYPE_AUDIO)
      else -> return false
    }
    return true
  }

  private fun zap(step: Int) {
    if (channels.length() < 2) return
    channel = (channel + step + channels.length()) % channels.length()
    playChannel()
  }

  // Number keys: the channel's place in the list.
  private var digits = ""
  private val jump = Runnable {
    val n = digits.toIntOrNull() ?: 0
    digits = ""
    if (n in 1..channels.length()) {
      channel = n - 1
      playChannel()
    }
  }
  private fun digit(d: Int) {
    digits = (digits + d).takeLast(4)
    showLabel(digits)
    handler.removeCallbacks(jump)
    handler.postDelayed(jump, 1600)
  }

  /** SUBT / audio button: the next subtitle or sound track (subtitles also have "off"). */
  private fun nextTrack(type: Int) {
    val text = type == C.TRACK_TYPE_TEXT
    val groups = player.currentTracks.groups.filter { it.type == type && it.isSupported }
    if (groups.isEmpty() || (!text && groups.size < 2)) {
      showToast(if (text) "CC  —" else "♪  —", 1500); return
    }
    val on = groups.indexOfFirst { it.isSelected }
    val next = if (text && on == groups.size - 1) -1 else (on + 1) % groups.size
    val p = player.trackSelectionParameters.buildUpon().clearOverridesOfType(type).setTrackTypeDisabled(type, next < 0)
    if (next >= 0) p.setOverrideForType(androidx.media3.common.TrackSelectionOverride(groups[next].mediaTrackGroup, 0))
    player.trackSelectionParameters = p.build()
    val f = if (next >= 0) groups[next].getTrackFormat(0) else null
    val name = f?.let { it.label ?: it.language?.let { l -> java.util.Locale.forLanguageTag(l).displayLanguage } ?: "${next + 1}" } ?: "OFF"
    showToast((if (text) "CC  " else "♪  ") + name, 2000)
  }

  // ------------------------------------------------------------- overlays
  private fun showLabel(s: String) {
    label.text = s
    label.animate().cancel()
    label.alpha = 1f
    label.animate().alpha(0f).setStartDelay(3500).setDuration(600).start()
  }

  /** A few words over the picture. */
  fun say(s: String) = showToast(s, 4000)
  private fun showToast(s: String, ms: Long) {
    toast.text = s
    toast.animate().cancel()
    toast.alpha = 1f
    toast.animate().alpha(0f).setStartDelay(ms).setDuration(500).start()
  }

  // ------------------------------------------------------------- progress
  private val ticker = Runnable { tick() }
  private fun tick() {
    progress(force = false)
    handler.postDelayed(ticker, 1000)
  }

  private fun state(): JSONObject {
    val dur = player.duration
    return JSONObject()
      .put("pos", player.currentPosition.coerceAtLeast(0) / 1000.0)
      .put("duration", if (dur == C.TIME_UNSET) 0.0 else dur / 1000.0)
      .put("paused", !player.playWhenReady)
      .put("index", player.currentMediaItemIndex)
      .put("pid", pid)
  }

  private fun progress(force: Boolean) {
    if (live || !::player.isInitialized) return
    val now = System.currentTimeMillis()
    if (!force && now - lastEmit < 1000) return
    lastEmit = now
    Bridge.emit("media-progress", state().toString())
  }

  // ------------------------------------------------------------- commands from the interface
  fun command(args: JSONArray) {
    when (args.optString(0)) {
      "quit" -> close()
      "seek" -> player.seekTo((args.optString(1).toDoubleOrNull() ?: 0.0).times(1000).toLong())
      "set" -> if (args.optString(1) == "pause") player.playWhenReady = args.optString(2) != "yes"
      "cycle" -> if (args.optString(1) == "pause") player.playWhenReady = !player.playWhenReady
      "show-text" -> showToast(args.optString(1), args.optString(2).toLongOrNull() ?: 3000)
    }
    progress(force = true)
  }

  // ------------------------------------------------------------- remote
  override fun dispatchKeyEvent(event: KeyEvent): Boolean {
    Recorder.key(event)
    Keys.noteDigit(event)
    val code = event.keyCode
    val down = event.action == KeyEvent.ACTION_DOWN
    val controls = view.isControllerFullyVisible
    // Live TV, Apps, Kids...: leave the video and go there.
    if (Keys.held(event, { nextTrack(C.TRACK_TYPE_TEXT) }) { close(); Bridge.emit("remote-action", "\"simple\"") }) return true
    val action = Keys.action(event)
    if (action != null) {
      if (down && event.repeatCount == 0) {
        close()
        Bridge.emit("remote-action", JSONObject.quote(action))
      }
      return true
    }
    if (live && word("record", "").isNotEmpty() && (code == KeyEvent.KEYCODE_PROG_BLUE || code == KeyEvent.KEYCODE_MEDIA_RECORD)) {
      if (down && event.repeatCount == 0) channels.optJSONObject(channel)?.let { Bridge.emit("record-key", JSONObject().put("url", it.optString("url")).toString()) }
      return true
    }
    if (code == KeyEvent.KEYCODE_PROG_RED || code == KeyEvent.KEYCODE_PROG_GREEN || code == KeyEvent.KEYCODE_PROG_YELLOW) {
      if (down && event.repeatCount == 0) colour(code)
      return true
    }
    if (panel?.open == true && panel?.key(event) == true) return true
    if (live && code in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9) {
      if (down && event.repeatCount == 0) digit(code - KeyEvent.KEYCODE_0)
      return true
    }
    when (code) {
      KeyEvent.KEYCODE_CAPTIONS -> {
        if (down && event.repeatCount == 0) nextTrack(C.TRACK_TYPE_TEXT)
        return true
      }
      KeyEvent.KEYCODE_MEDIA_AUDIO_TRACK, KeyEvent.KEYCODE_LANGUAGE_SWITCH -> {
        if (down && event.repeatCount == 0) nextTrack(C.TRACK_TYPE_AUDIO)
        return true
      }
      KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ESCAPE, KeyEvent.KEYCODE_BUTTON_B -> {
        if (down) {
          if (controls) view.hideController() else close()
        }
        return true
      }
      KeyEvent.KEYCODE_CHANNEL_UP, KeyEvent.KEYCODE_PAGE_UP -> {
        if (down) if (live) zap(-1) else player.seekToPreviousMediaItem()
        return true
      }
      KeyEvent.KEYCODE_CHANNEL_DOWN, KeyEvent.KEYCODE_PAGE_DOWN -> {
        if (down) if (live) zap(1) else if (player.hasNextMediaItem()) player.seekToNextMediaItem()
        return true
      }
      KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_BUTTON_X -> {
        if (down) player.playWhenReady = !player.playWhenReady
        return true
      }
      KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
        if (down && !live) player.seekTo(player.currentPosition + 30_000)
        return true
      }
      KeyEvent.KEYCODE_MEDIA_REWIND -> {
        if (down && !live) player.seekTo((player.currentPosition - 10_000).coerceAtLeast(0))
        return true
      }
      KeyEvent.KEYCODE_INFO, KeyEvent.KEYCODE_MENU -> {
        if (down) {
          if (live) channels.optJSONObject(channel)?.let { showLabel("${channel + 1}  ${it.optString("name")}") }
          view.showController()
        }
        return true
      }
    }
    if (!controls) {
      when (code) {
        KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN -> {
          if (down) {
            if (live) zap(if (code == KeyEvent.KEYCODE_DPAD_UP) -1 else 1) else view.showController()
          }
          return true
        }
        KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> {
          if (down) {
            if (live) view.showController()
            else {
              val step = if (code == KeyEvent.KEYCODE_DPAD_RIGHT) 10_000 else -10_000
              player.seekTo((player.currentPosition + step).coerceAtLeast(0))
              showToast(fmt(player.currentPosition) + " / " + fmt(player.duration), 1200)
            }
          }
          return true
        }
        KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_BUTTON_A -> {
          // Live TV: the channel menu (on release, so the same press can't choose).
          if (live && down && event.repeatCount == 0) okHeld = false
          if (live && down && !okHeld && event.repeatCount > 0 && event.eventTime - event.downTime >= 600 && !req.optBoolean("big")) { okHeld = true; fit.next() }
          if (live && okHeld) return true
          if (live && channels.length() > 1) {
            if (!down) openPanel()
            return true
          }
          if (down && event.repeatCount == 0) {
            // Jellyfin decides (skip the intro, or pause).
            if (okToApp) Bridge.emit("media-key", JSONObject().put("key", "ok").put("pid", pid).toString())
            else {
              player.playWhenReady = !player.playWhenReady
              view.showController()
            }
          }
          return true
        }
      }
    }
    return super.dispatchKeyEvent(event)
  }

  private fun fmt(ms: Long): String {
    if (ms == C.TIME_UNSET || ms < 0) return "--:--"
    val s = ms / 1000
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
  }

  // ------------------------------------------------------------- closing
  private fun report() {
    if (reported) return
    reported = true
    val held = heldForAdhan && Bridge.adhanHold
    val error = failed && System.currentTimeMillis() - started < 20_000
    val said = if (live) "player-closed" to JSONObject().put("error", error && !held).put("index", channel).toString()
      else "media-closed" to JSONObject().put("error", error && !held).put("state", state()).toString()
    // Only until the Adhan is over: then it carries on (Bridge.adhanDone).
    if (held) Bridge.left = said else Bridge.emit(said.first, said.second)
  }

  private fun close() {
    if (isFinishing) return
    report()
    finish()
  }

  /** Replaced by another video. */
  fun finishQuietly() = close()

  // ------------------------------------------------------------- the Adhan
  private var heldForAdhan = false

  /** The Adhan is starting: pause and wait behind YousufOS (Bridge.adhanDone brings it back). */
  /** To open it again as it is now. */
  fun again(): Intent {
    val q = JSONObject(req.toString())
    if (live) q.put("index", channel)
    else if (::player.isInitialized) {
      val i = player.currentMediaItemIndex
      q.put("first", i)
      q.optJSONArray("entries")?.optJSONObject(i)?.put("start", player.currentPosition.coerceAtLeast(0) / 1000.0)?.put("pause", !player.playWhenReady)
    }
    return Intent(this, PlayerActivity::class.java).putExtra("req", q.toString())
  }
  fun holdForAdhan() {
    heldForAdhan = true
    if (::player.isInitialized) player.playWhenReady = false
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    if (intent.getBooleanExtra(EXTRA_RESUME, false) && heldForAdhan) {
      heldForAdhan = false
      if (!::player.isInitialized) return
      // A live channel continues from "now" (reloaded), a film from where it was paused.
      if (live) playChannel() else {
        if (player.playbackState == Player.STATE_IDLE) player.prepare()
        player.playWhenReady = true
      }
      progress(force = true)
    }
  }

  override fun onStop() {
    super.onStop()
    // Covered by the Adhan: stay paused. Home pressed, or another app opened over the player: stop playing.
    if (!isFinishing && (heldForAdhan || Bridge.adhanHold)) {
      heldForAdhan = true
      if (::player.isInitialized) player.playWhenReady = false
      return
    }
    if (!isFinishing) close()
  }

  override fun onDestroy() {
    fit.stop()
    handler.removeCallbacksAndMessages(null)
    report()
    if (Bridge.player === this) Bridge.player = null
    player.release()
    super.onDestroy()
  }
}
