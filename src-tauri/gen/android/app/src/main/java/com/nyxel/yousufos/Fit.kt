package com.nyxel.yousufos

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.SurfaceView
import android.view.View

/**
 * Black bars at the sides: an old, narrow picture on a wide TV. Internet
 * channels are looked at (the bars can be part of the picture itself) and
 * widened by themselves; for the dish, whose picture no app may see, it's a
 * choice for each channel. Either way the choice stays with the channel.
 */
class Fit(private val ctx: Context, private val say: (String) -> Unit, private val word: (String) -> String) {
  companion object {
    const val AUTO = 0; const val FILL = 1; const val STRETCH = 2; const val ZOOM = 3; const val PLAIN = 4
    private const val WIDE = 16f / 9f
    /** How much of the height may go so that faces don't get too wide. */
    private const val TRIM = 1.1f

    /** Bars at the left and right of a picture, as a part of its width each; 0 when there are none (or it's too dark to tell). */
    fun bars(b: Bitmap): Float {
      val w = b.width; val h = b.height
      val px = IntArray(w * h)
      b.getPixels(px, 0, w, 0, 0, w, h)
      fun light(i: Int): Int { val c = px[i]; return (Color.red(c) * 3 + Color.green(c) * 6 + Color.blue(c)) / 10 }
      fun dark(x: Int): Boolean { var n = 0; for (y in 0 until h) if (light(y * w + x) > 22) { if (++n > h / 45) return false }; return true }
      var l = 0
      while (l < w / 3 && dark(l)) l++
      var r = 0
      while (r < w / 3 && dark(w - 1 - r)) r++
      if (l == 0 || r == 0 || kotlin.math.abs(l - r) > maxOf(2, w / 50)) return 0f
      // A dark scene isn't bars: right beside them there has to be a picture.
      var sum = 0L
      for (y in 0 until h) for (x in l + 1 until w - r - 1) sum += light(y * w + x)
      if (sum / maxOf(1, h * (w - l - r - 2)) < 26) return 0f
      val part = minOf(l, r).toFloat() / w
      return if (part in 0.05f..0.24f) part else 0f
    }
  }

  private val kept = ctx.getSharedPreferences("fit", 0)
  private val main = Handler(Looper.getMainLooper())
  private var key = ""
  private var dish = false
  private var view: View? = null
  private var looks: SurfaceView? = null
  private var shape = 0f // how wide the picture is for its height (0: not said)
  private var side = 0f // bars inside it
  private var small = true
  private val seen = ArrayList<Float>()

  private var mode: Int
    get() = kept.getInt(key, AUTO)
    set(v) { if (v == AUTO) kept.edit().remove(key).apply() else kept.edit().putInt(key, v).apply() }

  /** Another channel. looks: where its picture can be read from (null: the dish). */
  fun channel(key: String, view: View, looks: SurfaceView?) {
    this.view?.let { if (it !== view) { it.scaleX = 1f; it.scaleY = 1f } }
    this.key = key; this.view = view; this.looks = looks; dish = looks == null
    shape = 0f; side = 0f
    seen.clear()
    main.removeCallbacks(check)
    if (looks != null) main.postDelayed(check, 2500)
    dress()
  }
  fun size(w: Int, h: Int, pixel: Float) { if (w > 0 && h > 0) { shape = w * (if (pixel > 0) pixel else 1f) / h; dress() } }
  /** In its corner the picture stays as it is. */
  fun small(v: Boolean) { small = v; dress() }
  fun stop() = main.removeCallbacks(check)

  private val check = object : Runnable {
    override fun run() {
      val s = looks ?: return
      if (Build.VERSION.SDK_INT < 24 || !s.holder.surface.isValid || small || mode == PLAIN) { main.postDelayed(this, 4000); return }
      val b = Bitmap.createBitmap(192, 108, Bitmap.Config.ARGB_8888)
      try {
        PixelCopy.request(s, b, { r -> if (r == PixelCopy.SUCCESS) heard(bars(b)); b.recycle() }, main)
      } catch (_: Exception) {
      }
      // Quickly at first, then now and then: the next programme can be a wide one.
      main.postDelayed(this, if (seen.size < 3) 1800 else 15000)
    }
  }
  private fun heard(v: Float) {
    seen.add(v)
    if (seen.size > 3) seen.removeAt(0)
    // Three times the same: that's how it is, not a scene.
    if (seen.size < 3 || seen.max() - seen.min() > 0.02f) return
    if (kotlin.math.abs(seen[1] - side) > 0.01f) { side = seen[1]; dress() }
  }

  private fun dress() {
    val v = view ?: return
    var m = mode
    if (m == AUTO) m = if (dish) PLAIN else FILL
    var x = 1f; var y = 1f
    if (!small && m != PLAIN) {
      // How much of the screen the picture really covers.
      var wide = (if (shape > 0) minOf(1f, shape / WIDE) else 1f) * (1 - 2 * side)
      val high = if (shape > WIDE) WIDE / shape else 1f
      // Nothing known, but asked for: as the old channels are.
      if (wide > 0.95f && high > 0.95f && mode != AUTO) wide = 0.75f
      if (wide <= 0.95f) {
        x = 1 / wide
        y = when (m) { ZOOM -> x; FILL -> minOf(x, TRIM); else -> 1f }
      } else if (high <= 0.95f && mode == ZOOM) { y = 1 / high; x = y }
    }
    if (v.scaleX == x && v.scaleY == y) return
    v.pivotX = v.width / 2f; v.pivotY = v.height / 2f
    v.scaleX = x; v.scaleY = y
  }

  /** The next way, for this channel. */
  fun next() {
    if (key.isEmpty() || small) return
    val ways = if (dish) listOf(PLAIN, FILL, STRETCH, ZOOM) else listOf(AUTO, STRETCH, ZOOM, PLAIN)
    val now = if (mode == AUTO && dish) PLAIN else if (mode == FILL && !dish) AUTO else mode
    val to = ways[(ways.indexOf(now) + 1) % ways.size]
    mode = if (dish && to == PLAIN) AUTO else to
    dress()
    say("▭  " + word(when (to) { AUTO, FILL -> "fit_fill"; STRETCH -> "fit_stretch"; ZOOM -> "fit_zoom"; else -> "fit_plain" }))
  }
}
