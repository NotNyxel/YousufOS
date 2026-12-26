package com.nyxel.yousufos

import android.app.Activity
import android.graphics.Color
import android.media.tv.TvContract
import android.media.tv.TvView
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.SurfaceView
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import org.json.JSONObject

/**
 * The small live picture on the Live TV page. A web page can't show the dish
 * (Android keeps the tuner's picture to itself), so this is a real TvView, or
 * ExoPlayer for internet channels, laid over the page where the page left
 * room for it. There is one tuner: this lets go of it before a channel opens
 * on the whole screen, and whenever YousufOS isn't in front.
 */
object Preview {
  private var box: FrameLayout? = null
  private var words: TextView? = null
  private var tv: TvView? = null
  private var player: ExoPlayer? = null
  private var key = ""
  private var wanted: JSONObject? = null
  private val main = Handler(Looper.getMainLooper())

  /** o: {key, x, y, w, h (pixels), sound, words: {...}, id + input (dish) or url, ua, proxy}. */
  fun show(a: Activity, o: JSONObject) {
    wanted = o
    if (!Bridge.mainResumed) return
    if (Bridge.player != null || Bridge.tuner != null) {
      // The channel that was on the whole screen is still closing: in a moment.
      main.postDelayed({ if (wanted === o) show(a, o) }, 400)
      return
    }
    val lp = FrameLayout.LayoutParams(o.optInt("w").coerceAtLeast(16), o.optInt("h").coerceAtLeast(9)).apply {
      gravity = Gravity.TOP or Gravity.LEFT
      leftMargin = o.optInt("x")
      topMargin = o.optInt("y")
    }
    if (key == o.optString("key") && box != null) {
      box?.layoutParams = lp
      return
    }
    hide()
    wanted = o
    key = o.optString("key")
    val root = a.window.decorView as? ViewGroup ?: return
    val b = FrameLayout(a).apply {
      setBackgroundColor(Color.BLACK)
      isFocusable = false
      descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
      importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    }
    val t = TextView(a).apply {
      setTextColor(0xD9FFFFFF.toInt())
      setTextSize(TypedValue.COMPLEX_UNIT_PX, lp.height * 0.085f)
      gravity = Gravity.CENTER
      setPadding(lp.width / 14, 0, lp.width / 14, 0)
    }
    val say = o.optJSONObject("words") ?: JSONObject()
    fun tell(word: String) {
      t.text = say.optString(word)
      t.setBackgroundColor(if (word.isEmpty()) Color.TRANSPARENT else Color.BLACK)
    }
    val full = { FrameLayout.LayoutParams(-1, -1) }
    val sound = if (o.optBoolean("sound")) 1f else 0f
    try {
      if (o.has("id")) {
        val v = TvView(a)
        b.addView(v, full())
        v.setCallback(object : TvView.TvInputCallback() {
          override fun onVideoAvailable(inputId: String?) { Trail.step("small picture: showing"); tell("") }
          override fun onVideoUnavailable(inputId: String?, reason: Int) = tell(when (reason) {
            1, 3 -> "tuning"
            2 -> "no_signal"
            4 -> "radio"
            5 -> "no_cable"
            in 7..18 -> "encrypted"
            else -> "unavailable"
          })
          override fun onContentBlocked(inputId: String?, rating: android.media.tv.TvContentRating?) = tell("blocked")
          override fun onConnectionFailed(inputId: String?) = tell("unavailable")
          override fun onDisconnected(inputId: String?) = tell("unavailable")
        })
        Trail.step("small picture: asking the tuner for channel ${o.getLong("id")} on ${o.getString("input")}")
        v.setStreamVolume(sound)
        v.tune(o.getString("input"), TvContract.buildChannelUri(o.getLong("id")))
        Trail.step("small picture: the tuner took it")
        tv = v
      } else {
        Trail.step("small picture: internet channel")
        val v = SurfaceView(a)
        b.addView(v, FrameLayout.LayoutParams(-1, -1, Gravity.CENTER))
        val p = ExoPlayer.Builder(a).setMediaSourceFactory(Media.sourceFactory(a, emptyMap(), o.optString("ua"), o.optString("proxy"))).build()
        // Small, so the smallest stream there is: light on the TV and on the internet.
        p.trackSelectionParameters = p.trackSelectionParameters.buildUpon().setMaxVideoSize(960, 540).setForceLowestBitrate(true)
          .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, sound == 0f).build()
        p.volume = sound
        p.setVideoSurfaceView(v)
        p.addListener(object : Player.Listener {
          override fun onRenderedFirstFrame() = tell("")
          override fun onPlayerError(error: PlaybackException) = tell("unavailable")
          override fun onVideoSizeChanged(s: VideoSize) {
            if (s.width == 0 || s.height == 0) return
            val k = minOf(lp.width.toFloat() / s.width, lp.height.toFloat() / s.height)
            v.layoutParams = FrameLayout.LayoutParams((s.width * k).toInt(), (s.height * k).toInt(), Gravity.CENTER)
          }
        })
        p.setMediaItem(MediaItem.fromUri(o.getString("url")))
        p.prepare()
        p.playWhenReady = true
        player = p
      }
      tell("tuning")
    } catch (_: Exception) {
      tell("unavailable")
    }
    b.addView(t, full())
    root.addView(b, lp)
    box = b
    words = t
  }

  fun hide() {
    wanted = null
    key = ""
    tv?.let { v ->
      try {
        v.setCallback(null)
        // Some TVs keep a tuner's volume for whatever opens it next, so it's
        // never left silent (3.1.0 did, and channels had no sound).
        Trail.step("small picture: letting go of the tuner")
        v.setStreamVolume(1f)
        v.reset()
        Trail.step("small picture: let go")
      } catch (_: Exception) {
      }
    }
    tv = null
    player?.release()
    player = null
    box?.let { b -> (b.parent as? ViewGroup)?.removeView(b) }
    box = null
    words = null
  }

  /** Lets go first, then does it: the tuner is free a moment later. */
  fun then(run: () -> Unit) {
    val had = tv != null
    hide()
    if (had) main.postDelayed(run, 120) else run()
  }
}
