package com.nyxel.yousufos

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.text.TextPaint
import android.text.TextUtils
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

/** Letters of any thickness, as the interface has them. */
object Faces {
  private val made = HashMap<String, Typeface>()
  @Synchronized fun get(ctx: Context, family: String, weight: Int): Typeface {
    val w = if (family == "ui") weight.coerceIn(200, 800) else 400
    return made.getOrPut("$family$w") {
      try {
        if (Build.VERSION.SDK_INT < 29) throw IllegalStateException()
        val f = { file: String, v: Boolean ->
          val b = android.graphics.fonts.Font.Builder(ctx.assets, "fonts/$file.ttf").setWeight(400)
          if (v) b.setFontVariationSettings("'wght' $w")
          android.graphics.fonts.FontFamily.Builder(b.build()).build()
        }
        if (family == "ui") Typeface.CustomFallbackBuilder(f("manrope", true)).addCustomFallback(f("kufi", true)).setSystemFallback("sans-serif").build()
        else Typeface.CustomFallbackBuilder(f(family, false)).setSystemFallback("serif").build()
      } catch (_: Exception) {
        if (w >= 650) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
      }
    }
  }
}

/**
 * Things to draw, read from what the interface describes (lib/falcon-scene.js).
 * They're made ready once, off the UI thread; drawing them makes nothing new.
 *   {box: [x, y, w, h, radius], c | g: gradient | s: edge, w}   {t: words, x, y (the letters' feet), w, z: size, wt, c, ...}
 *   {img: name, b: [x, y, w, h], fit}                            {at: [x, y, w, h], view, shapes}      clip: [x, y, w, h, radius]
 */
class Op(val words: Boolean, val draw: (Canvas) -> Unit)

object Scene {
  val pictures = ConcurrentHashMap<String, Bitmap>()

  fun color(s: String, d: Int = 0) = try { Color.parseColor(s) } catch (_: Exception) { d }
  private fun f(a: JSONArray, i: Int) = a.optDouble(i, 0.0).toFloat()
  fun rect(a: JSONArray) = RectF(f(a, 0), f(a, 1), f(a, 0) + f(a, 2), f(a, 1) + f(a, 3))

  fun read(ctx: Context, a: JSONArray?, dye: (Int) -> Int = { it }): List<Op> =
    (0 until (a?.length() ?: 0)).mapNotNull { i -> try { op(ctx, a!!.getJSONObject(i), dye) } catch (_: Exception) { null } }

  private fun clipped(o: JSONObject, draw: (Canvas) -> Unit): (Canvas) -> Unit {
    val a = o.optJSONArray("clip") ?: return draw
    val r = rect(a)
    val k = f(a, 4)
    val path = if (k > 0) Path().apply { addRoundRect(r, k, k, Path.Direction.CW) } else null
    return { c ->
      c.save()
      if (path != null) c.clipPath(path) else c.clipRect(r)
      draw(c)
      c.restore()
    }
  }

  private fun shader(g: JSONObject, dye: (Int) -> Int): Shader {
    val s = g.getJSONArray("stops")
    val at = FloatArray(s.length()) { f(s.getJSONArray(it), 0) }
    val colors = IntArray(s.length()) { dye(color(s.getJSONArray(it).getString(1))) }
    g.optJSONArray("radial")?.let { a ->
      // Out to the corners, as the web draws it, and as wide as the box is.
      val rx = maxOf(1f, f(a, 2) * 1.4142f); val ry = maxOf(1f, f(a, 3) * 1.4142f)
      return RadialGradient(0f, 0f, 1f, colors, at, Shader.TileMode.CLAMP).apply { setLocalMatrix(Matrix().apply { setScale(rx, ry); postTranslate(f(a, 0), f(a, 1)) }) }
    }
    val l = g.getJSONArray("line")
    return LinearGradient(f(l, 0), f(l, 1), f(l, 2), f(l, 3), colors, at, Shader.TileMode.CLAMP)
  }

  private fun op(ctx: Context, o: JSONObject, dye: (Int) -> Int): Op {
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    o.optJSONArray("box")?.let { b ->
      val r = rect(b)
      var k = f(b, 4)
      val g = o.optJSONObject("g")
      if (g != null) p.shader = shader(g, dye)
      else if (o.has("s")) {
        // The edge is inside the box.
        val w = f(JSONArray().put(o.optDouble("w", 1.0)), 0)
        p.style = Paint.Style.STROKE
        p.strokeWidth = w
        p.color = dye(color(o.getString("s")))
        r.inset(w / 2, w / 2)
        k = maxOf(0f, k - w / 2)
      } else p.color = dye(color(o.getString("c")))
      return Op(o.has("lb"), clipped(o) { c -> if (k > 0) c.drawRoundRect(r, k, k, p) else c.drawRect(r, p) })
    }
    if (o.has("t")) {
      val t = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)
      t.typeface = Faces.get(ctx, o.optString("f", "ui"), o.optInt("wt", 400))
      t.textSize = o.getDouble("z").toFloat()
      t.color = dye(color(o.getString("c")))
      t.letterSpacing = o.optDouble("ls", 0.0).toFloat()
      if (o.has("tn")) t.fontFeatureSettings = "tnum"
      o.optJSONArray("sh")?.let { s -> t.setShadowLayer(maxOf(0.5f, f(s, 2) * 0.5f), 0f, f(s, 1), color(s.getString(0))) }
      val w = o.getDouble("w").toFloat()
      var s = o.getString("t")
      if (o.has("cut")) s = TextUtils.ellipsize(s, t, w, TextUtils.TruncateAt.END).toString()
      else {
        // The same letters, laid out by another engine: exactly as wide as there.
        val is0 = t.measureText(s)
        val k = if (is0 > 0) w / is0 else 1f
        if (k in 0.86f..1.14f) t.textScaleX = k
      }
      val rtl = o.has("r")
      if (rtl) t.textAlign = Paint.Align.RIGHT
      val x = o.getDouble("x").toFloat() + if (rtl) w else 0f
      val y = o.getDouble("y").toFloat()
      return Op(true, clipped(o) { c -> c.drawText(s, x, y, t) })
    }
    if (o.has("img")) {
      val b = rect(o.getJSONArray("b"))
      val fit = o.optString("fit")
      val name = o.getString("img")
      val clip = o.optJSONArray("clip")
      p.isFilterBitmap = true
      p.alpha = (o.optDouble("a", 1.0) * 255).toInt()
      val at = RectF()
      val whole = clip?.let { rect(it) }
      val k = clip?.let { f(it, 4) } ?: 0f
      var last: Bitmap? = null
      return Op(false) { c ->
        val m = pictures[name] ?: return@Op
        if (m !== last) {
          last = m
          val z = when (fit) {
            "cover" -> maxOf(b.width() / m.width, b.height() / m.height)
            "contain", "scale-down" -> minOf(b.width() / m.width, b.height() / m.height)
            else -> 0f
          }
          if (z == 0f) at.set(b) else at.set(b.centerX() - m.width * z / 2, b.centerY() - m.height * z / 2, b.centerX() + m.width * z / 2, b.centerY() + m.height * z / 2)
          p.shader = if (whole == null) null else BitmapShader(m, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
            setLocalMatrix(Matrix().apply { setScale(at.width() / m.width, at.height() / m.height); postTranslate(at.left, at.top) })
          }
          if (whole != null && !at.contains(whole)) whole.intersect(at)
        }
        // Drawn as the shape itself, so round corners stay smooth.
        if (whole == null) c.drawBitmap(m, null, at, p) else if (at.contains(rect(clip))) c.drawRoundRect(whole, k, k, p) else c.drawRect(whole, p)
      }
    }
    val at = o.getJSONArray("at"); val v = o.getJSONArray("view"); val shapes = o.getJSONArray("shapes")
    // Fitted into its box, in the middle, as an <svg> is.
    val k = minOf(f(at, 2) / f(v, 2), f(at, 3) / f(v, 3))
    val m = Matrix().apply {
      setTranslate(-f(v, 0), -f(v, 1))
      postScale(k, k)
      postTranslate(f(at, 0) + (f(at, 2) - f(v, 2) * k) / 2, f(at, 1) + (f(at, 3) - f(v, 3) * k) / 2)
    }
    val parts = (0 until shapes.length()).flatMap { i ->
      val s = shapes.getJSONObject(i)
      val path = try { Path(androidx.core.graphics.PathParser.createPathFromPathData(s.getString("d"))) } catch (_: Exception) { return@flatMap emptyList() }
      s.optJSONArray("m")?.let { a -> path.transform(Matrix().apply { setValues(floatArrayOf(f(a, 0), f(a, 2), f(a, 4), f(a, 1), f(a, 3), f(a, 5), 0f, 0f, 1f)) }) }
      path.transform(m)
      listOfNotNull(
        s.optString("fill").ifEmpty { null }?.let { path to Paint(Paint.ANTI_ALIAS_FLAG).apply { color = dye(color(it)) } },
        s.optString("stroke").ifEmpty { null }?.let { path to Paint(Paint.ANTI_ALIAS_FLAG).apply { color = dye(color(it)); style = Paint.Style.STROKE; strokeWidth = s.optDouble("width", 2.0).toFloat() * k; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND } },
      )
    }
    return Op(false) { c -> for ((path, paint) in parts) c.drawPath(path, paint) }
  }

  /** Colours of something the highlight is on: light becomes dark, the accent a deeper one. */
  fun litDye(ink: Int, canvas: Int, accent: Int): (Int) -> Int = { c ->
    val a = Color.alpha(c)
    when {
      near(c, ink) -> (canvas and 0xFFFFFF) or ((if (a > 240) 255 else maxOf(a, 178)) shl 24)
      near(c, accent) -> Color.argb(a, mix(accent, canvas, 16), mix(accent, canvas, 8), mix(accent, canvas, 0))
      else -> c
    }
  }
  /** The same colour, give or take the web's rounding of see-through ones. */
  fun near(a: Int, b: Int) = maxOf(kotlin.math.abs(Color.red(a) - Color.red(b)), kotlin.math.abs(Color.green(a) - Color.green(b)), kotlin.math.abs(Color.blue(a) - Color.blue(b))) <= 14
  private fun mix(a: Int, b: Int, at: Int) = (((a shr at) and 255) * 0.6f + ((b shr at) and 255) * 0.4f).toInt()
}
