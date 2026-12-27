package com.nyxel.yousufos

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.view.View
import org.json.JSONArray
import org.json.JSONObject

/**
 * What a native screen stands on: the wallpaper out of focus and the side menu,
 * drawn here from what the interface sends (lib/native-ground.js), so it looks
 * like the page it takes the place of. 3.3.0 photographed the page instead and
 * kept the photo on the graphics chip, and a TV stopped responding when it did.
 *
 * o: {key, picture? (data: link, left out when it's here already), canvas,
 *     rail: width of the shade behind the menu (0: none), items: [...]}
 * An item: {box: [x, y, w, h, radius], color} | {text, x, y (middle), size, weight, color, align}
 *        | {at: [x, y, w, h], view: [x, y, w, h], shapes: [{d, fill?, stroke?, width?}]}
 */
object Backdrop {
  @Volatile var key = ""
    private set
  @Volatile private var picture: Bitmap? = null
  @Volatile private var ops: List<(Canvas) -> Unit> = emptyList()
  @Volatile private var plain = Color.BLACK

  private fun color(s: String, d: Int) = try { Color.parseColor(s) } catch (_: Exception) { d }

  /** Reads all of it; called off the UI thread. */
  fun set(ctx: android.content.Context, o: JSONObject) {
    plain = color(o.optString("canvas"), 0xFF07080B.toInt())
    val k = o.optString("key")
    val data = o.optString("picture")
    if (k != key || k.isEmpty()) {
      picture = if (!data.startsWith("data:")) null else try {
        val b = android.util.Base64.decode(data.substring(data.indexOf(',') + 1), android.util.Base64.DEFAULT)
        BitmapFactory.decodeByteArray(b, 0, b.size)
      } catch (_: Exception) {
        null
      }
      key = if (picture == null) "" else k
    }
    val W = ctx.resources.displayMetrics.widthPixels.toFloat()
    val H = ctx.resources.displayMetrics.heightPixels.toFloat()
    val list = ArrayList<(Canvas) -> Unit>()
    val rail = o.optDouble("rail", 0.0).toFloat()
    if (rail > 0) {
      val rtl = o.optBoolean("rtl")
      val p = Paint().apply { shader = LinearGradient(if (rtl) W else 0f, 0f, if (rtl) W - rail else rail, 0f, 0x59000000, 0, Shader.TileMode.CLAMP) }
      list.add { c -> if (rtl) c.drawRect(W - rail, 0f, W, H, p) else c.drawRect(0f, 0f, rail, H, p) }
    }
    val items = o.optJSONArray("items") ?: JSONArray()
    for (i in 0 until items.length()) try { list.add(item(ctx, items.getJSONObject(i))) } catch (_: Exception) {}
    ops = list
  }

  /** What the native pages drew themselves: painted again wherever a part of it is needed. */
  fun set(drawn: android.graphics.Picture) { key = ""; picture = null; plain = Color.BLACK; ops = listOf { c -> c.drawPicture(drawn) } }

  private fun f(a: JSONArray, i: Int) = a.getDouble(i).toFloat()
  private fun item(ctx: android.content.Context, o: JSONObject): (Canvas) -> Unit {
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    o.optJSONArray("box")?.let { b ->
      p.color = color(o.getString("color"), 0)
      val r = RectF(f(b, 0), f(b, 1), f(b, 0) + f(b, 2), f(b, 1) + f(b, 3))
      val k = minOf(f(b, 4), r.width() / 2, r.height() / 2)
      return { c -> c.drawRoundRect(r, k, k, p) }
    }
    if (o.has("text")) {
      p.color = color(o.getString("color"), 0)
      p.textSize = o.getDouble("size").toFloat()
      p.typeface = Fonts.get(ctx, true)[if (o.optInt("weight") >= 700) 2 else if (o.optInt("weight") >= 550) 1 else 0]
      p.textAlign = Paint.Align.CENTER
      val s = o.getString("text"); val x = o.getDouble("x").toFloat(); val y = o.getDouble("y").toFloat() - (p.ascent() + p.descent()) / 2
      return { c -> c.drawText(s, x, y, p) }
    }
    val at = o.getJSONArray("at"); val v = o.getJSONArray("view"); val shapes = o.getJSONArray("shapes")
    val m = android.graphics.Matrix().apply {
      setTranslate(-f(v, 0), -f(v, 1))
      postScale(f(at, 2) / f(v, 2), f(at, 3) / f(v, 3))
      postTranslate(f(at, 0), f(at, 1))
    }
    val k = f(at, 2) / f(v, 2)
    val parts = (0 until shapes.length()).flatMap { i ->
      val s = shapes.getJSONObject(i)
      val path = try { Path(androidx.core.graphics.PathParser.createPathFromPathData(s.getString("d"))).apply { transform(m) } } catch (e: Exception) { return@flatMap emptyList() }
      listOfNotNull(
        s.optString("fill").ifEmpty { null }?.let { path to Paint(Paint.ANTI_ALIAS_FLAG).apply { color = color(it, 0) } },
        s.optString("stroke").ifEmpty { null }?.let { path to Paint(Paint.ANTI_ALIAS_FLAG).apply { color = color(it, 0); style = Paint.Style.STROKE; strokeWidth = s.optDouble("width", 2.0).toFloat() * k; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND } },
      )
    }
    return { c -> for ((path, paint) in parts) c.drawPath(path, paint) }
  }

  /** The part of it under this view, wherever the view is on the screen. */
  class Piece(ctx: android.content.Context, private val x: Int, private val y: Int) : View(ctx) {
    /** Only what's outside this: round corners for a picture that can't have its own (a tuner's). */
    var around: Path? = null
    private val p = Paint(Paint.FILTER_BITMAP_FLAG)
    private val whole = RectF(0f, 0f, resources.displayMetrics.widthPixels.toFloat(), resources.displayMetrics.heightPixels.toFloat())
    override fun onDraw(c: Canvas) {
      c.save()
      c.clipRect(0, 0, width, height)
      around?.let { c.clipPath(it) }
      c.translate(-x.toFloat(), -y.toFloat())
      c.drawColor(plain)
      picture?.let { c.drawBitmap(it, null, whole, p) }
      for (d in ops) d(c)
      c.restore()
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
