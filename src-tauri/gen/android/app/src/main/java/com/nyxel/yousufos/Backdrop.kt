package com.nyxel.yousufos

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.View

/**
 * The interface's own page with the words taken off (wallpaper, side menu),
 * photographed for the native Live TV screen to stand on, so going from one to
 * the other doesn't show. Kept until something about it changes (key).
 */
object Backdrop {
  @Volatile var key = ""
    private set
  @Volatile var picture: Bitmap? = null
    private set

  fun take(a: MainActivity, k: String, done: () -> Unit) {
    if (k == key && picture != null) return done()
    val v = a.window.peekDecorView()
    if (Build.VERSION.SDK_INT < 26 || v == null || v.width == 0) return done()
    val web = a.web ?: return done()
    var asked = false
    val shoot = { if (!asked) { asked = true; shoot(a, v, k, done) } }
    // Once the page without its words is really on the screen, not just asked for.
    web.postVisualStateCallback(android.os.SystemClock.uptimeMillis(), object : android.webkit.WebView.VisualStateCallback() {
      override fun onComplete(id: Long) { web.postDelayed(shoot, 50) }
    })
    web.postDelayed(shoot, 400)
  }

  private fun shoot(a: MainActivity, v: View, k: String, done: () -> Unit) {
    if (Build.VERSION.SDK_INT < 26) return done()
    val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
    try {
      PixelCopy.request(a.window, b, { r ->
        if (r == PixelCopy.SUCCESS) {
          // On the graphics side: drawing it costs next to nothing.
          picture = b.copy(Bitmap.Config.HARDWARE, false)?.also { b.recycle() } ?: b
          key = k
        }
        done()
      }, Handler(Looper.getMainLooper()))
    } catch (_: Exception) {
      done()
    }
  }

  fun set(b: Bitmap?, k: String) { picture = b; key = k }

  /** The piece of it under this view, wherever the view is on the screen. */
  class Piece(ctx: android.content.Context, private val x: Int, private val y: Int, private val plain: Int) : View(ctx) {
    private val p = Paint(Paint.FILTER_BITMAP_FLAG)
    private val from = Rect()
    private val to = RectF()
    override fun onDraw(c: Canvas) {
      val b = picture ?: return c.drawColor(plain)
      val d = resources.displayMetrics
      val kx = b.width.toFloat() / d.widthPixels
      val ky = b.height.toFloat() / d.heightPixels
      from.set((x * kx).toInt(), (y * ky).toInt(), ((x + width) * kx).toInt(), ((y + height) * ky).toInt())
      to.set(0f, 0f, width.toFloat(), height.toFloat())
      c.drawBitmap(b, from, to, p)
    }
  }
}

/** The page's icons (Lucide), as paths on a 24 x 24 grid. */
object Icons {
  private const val C = "a%1\$s %1\$s 0 1 0 %2\$s 0a%1\$s %1\$s 0 1 0 -%2\$s 0"
  private fun circle(x: Float, y: Float, r: Float) = "M${x - r} ${y}" + C.format(java.util.Locale.ROOT, "$r", "${r * 2}")
  private val data = mapOf(
    "search" to "m21 21-4.34-4.34" + circle(11f, 11f, 8f),
    "fav" to "M2 9.5a5.5 5.5 0 0 1 9.591-3.676.56.56 0 0 0 .818 0A5.49 5.49 0 0 1 22 9.5c0 2.29-1.5 4-3 5.5l-5.492 5.313a2 2 0 0 1-3 .019L5 15c-1.5-1.5-3-3.2-3-5.5",
    "recent" to "M3 12a9 9 0 1 0 9-9 9.75 9.75 0 0 0-6.74 2.74L3 8M3 3v5h5M12 7v5l4 2",
    "official" to "M16.247 7.761a6 6 0 0 1 0 8.478M19.075 4.933a10 10 0 0 1 0 14.134M4.925 19.067a10 10 0 0 1 0-14.134M7.753 16.239a6 6 0 0 1 0-8.478" + circle(12f, 12f, 2f),
    "mine" to "M10.638 20H4a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h3.9a2 2 0 0 1 1.69.9l.81 1.2a2 2 0 0 0 1.67.9H20a2 2 0 0 1 2 2v3.417M14.62 18.8A2.25 2.25 0 1 1 18 15.836a2.25 2.25 0 1 1 3.38 2.966l-2.626 2.856a.998.998 0 0 1-1.507 0z",
  )
  private val made = HashMap<String, android.graphics.Path?>()
  fun get(name: String): android.graphics.Path? = made.getOrPut(name) {
    data[name]?.let { try { androidx.core.graphics.PathParser.createPathFromPathData(it) } catch (_: Exception) { null } }
  }
}
