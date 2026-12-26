package com.nyxel.yousufos

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.graphics.Typeface
import android.os.Build
import android.text.TextPaint
import android.text.TextUtils
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import kotlin.math.abs

/** Letters of any thickness, as the interface has them. */
object Faces {
  private val made = HashMap<String, Typeface>()
  /** What each is made of: the first file that has a letter draws it. "+" in front: thickness can be anything. */
  private val files = mapOf(
    "ui" to listOf("+manrope", "+kufi", "+manrope-ext"), "kufi" to listOf("+kufi", "+manrope"), "amiri" to listOf("amiri"), "mushaf" to listOf("mushaf", "amiri"),
    "inter" to listOf("+inter", "+kufi", "+inter-ext"), "outfit" to listOf("+outfit", "+kufi", "+manrope-ext"), "cairo" to listOf("+cairo", "+cairo-ar"), "readex" to listOf("+readex", "+readex-ar"),
    "tajawal" to listOf("tajawal", "tajawal-ar"), "plex" to listOf("plex", "plex-ar"), "scheherazade" to listOf("scheherazade"), "naskh" to listOf("+naskh"),
  )
  /** Drawn ones that come in a few thicknesses instead. */
  private val steps = mapOf("tajawal" to intArrayOf(400, 500, 700), "plex" to intArrayOf(300, 400, 600, 700), "scheherazade" to intArrayOf(400, 700))

  @Synchronized fun get(ctx: Context, family: String, weight: Int): Typeface {
    // A document from a phone names fonts that aren't here: Android's own then, as in the page.
    if (family == "sans" || family == "serif") return made.getOrPut("$family${weight >= 600}") { Typeface.create(if (family == "sans") Typeface.SANS_SERIF else Typeface.SERIF, if (weight >= 600) Typeface.BOLD else Typeface.NORMAL) }
    val list = files[family] ?: files["ui"]!!
    val step = steps[family]
    val w = if (step != null) step.minByOrNull { abs(it - weight) }!! else if (list[0][0] == '+') weight.coerceIn(200, 900) else 400
    return made.getOrPut("$family$w") {
      try {
        if (Build.VERSION.SDK_INT < 29) throw IllegalStateException()
        val f = { name: String ->
          val v = name[0] == '+'
          val b = android.graphics.fonts.Font.Builder(ctx.assets, "fonts/${name.removePrefix("+")}${if (step != null) "-$w" else ""}.ttf").setWeight(400)
          if (v) b.setFontVariationSettings("'wght' $w")
          android.graphics.fonts.FontFamily.Builder(b.build()).build()
        }
        val b = Typeface.CustomFallbackBuilder(f(list[0]))
        for (x in list.drop(1)) b.addCustomFallback(f(x))
        b.setSystemFallback(if (list[0][0] == '+') "sans-serif" else "serif").build()
      } catch (_: Exception) {
        if (family != "ui") get(ctx, "ui", weight) else if (w >= 650) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
      }
    }
  }
}

/**
 * Pictures: fetched here, away from the page, kept on the disk for next time
 * and in memory while there's room. What only the page can get (something
 * inside the app, a drawing) it's asked for.
 */
object Pictures {
  private class Want(val src: String, val w: Int, val h: Int) { @Volatile var busy = false; @Volatile var lost = false }
  private val wants = ConcurrentHashMap<String, Want>()
  private val work = Executors.newFixedThreadPool(3) { r -> Thread(r, "pictures").apply { priority = Thread.MIN_PRIORITY + 1; isDaemon = true } }
  // About a screen and a half of cards; the least used go first.
  private val room = object : android.util.LruCache<String, Bitmap>(56 * 1024 * 1024) {
    override fun sizeOf(k: String, b: Bitmap) = maxOf(1, b.width * b.height * 4)
  }
  var dir: File? = null
  /** Told when a picture has come, and when the page has to send one. */
  var came: (String) -> Unit = {}
  var ask: (String) -> Unit = {}
  /** Tests paint in memory. */
  var soft = false

  fun get(id: String): Bitmap? = room.get(id) ?: run { fetch(id); null }

  fun want(id: String, src: String, w: Int, h: Int) {
    wants[id] = Want(src, w, h)
    fetch(id)
  }
  private fun name(src: String) = File(dir, java.security.MessageDigest.getInstance("MD5").digest(src.toByteArray()).joinToString("") { "%02x".format(it) })
  private fun fetch(id: String) {
    val q = wants[id] ?: return
    if (q.busy || q.lost) return
    q.busy = true
    work.execute {
      try {
        val f = if (dir != null) name(q.src) else null
        val b = when {
          q.src.startsWith("data:") && !q.src.startsWith("data:image/svg") -> decode(bytes(q.src), q)
          f?.exists() == true -> decode(f.readBytes(), q).also { f.setLastModified(System.currentTimeMillis()) }
          // A file on the TV (one of the family's photos).
          q.src.startsWith("http://asset.localhost/") -> decode(File(android.net.Uri.decode(q.src.removePrefix("http://asset.localhost/"))).readBytes(), q)
          // (The app's own files have an address too, one that only the page can open.)
          Regex("^https?://(?!([\\w-]+\\.)?localhost)").containsMatchIn(real(q.src)) && !Regex("\\.svg(\\?|$)").containsMatchIn(q.src) -> load(real(q.src))?.let { d -> decode(d, q)?.also { keep(f, d) } }
          else -> null
        }
        if (b != null) {
          room.put(id, b)
          came(id)
        } else {
          q.lost = true
          ask(id)
        }
      } catch (_: Throwable) {
        q.lost = true
        ask(id)
      } finally {
        q.busy = false
      }
    }
  }
  /** Posters reach the page through the app's relay ("/-/http/server/…"); from here the server itself can be asked. */
  private fun real(src: String) = Regex("^http://iptv\\.localhost/-/(https?)/(.+)$").find(src)?.let { "${it.groupValues[1]}://${it.groupValues[2]}" } ?: src
  private fun bytes(data: String) = android.util.Base64.decode(data.substring(data.indexOf(',') + 1), android.util.Base64.DEFAULT)
  /** From the page. */
  fun put(id: String, data: String) = work.execute {
    try {
      val d = bytes(data)
      val q = wants[id]
      val b = decode(d, q ?: Want("", 0, 0)) ?: return@execute
      room.put(id, b)
      if (q != null && dir != null) { keep(name(q.src), d); q.lost = false } else held[id] = b
      came(id)
    } catch (_: Throwable) {
    }
  }
  private val held = ConcurrentHashMap<String, Bitmap>() // drawings that nobody can fetch again
  fun find(id: String): Bitmap? = held[id] ?: get(id)

  private fun keep(f: File?, d: ByteArray) {
    if (f == null || d.size > 3_000_000) return
    f.parentFile?.mkdirs()
    val t = File(f.path + ".new")
    t.writeBytes(d)
    t.renameTo(f)
    if (++saved % 40 == 0) tidy()
  }
  private var saved = 0
  /** No more than about 60 MB of them; the oldest go. */
  fun tidy() {
    val all = dir?.listFiles()?.sortedBy { it.lastModified() } ?: return
    var sum = all.sumOf { it.length() }
    for (x in all) { if (sum < 60_000_000) break; sum -= x.length(); x.delete() }
  }
  private fun load(src: String): ByteArray? {
    val c = URL(src).openConnection() as HttpURLConnection
    c.connectTimeout = 9000
    c.readTimeout = 12000
    c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android TV) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130 Safari/537.36")
    c.setRequestProperty("Accept", "image/webp,image/*,*/*")
    try {
      if (c.responseCode !in 200..299 || c.contentLength > 12_000_000) return null
      return c.inputStream.use { it.readBytes() }
    } finally {
      c.disconnect()
    }
  }
  private fun decode(d: ByteArray, q: Want): Bitmap? {
    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(d, 0, d.size, o)
    if (o.outWidth <= 0) return null
    var n = 1
    if (q.w > 0 && q.h > 0) while (o.outWidth / (n * 2) >= q.w && o.outHeight / (n * 2) >= q.h) n *= 2
    // Kept where the graphics chip is: painting it again costs next to nothing.
    return BitmapFactory.decodeByteArray(d, 0, d.size, BitmapFactory.Options().apply { inSampleSize = n; if (Build.VERSION.SDK_INT >= 26 && !soft) inPreferredConfig = Bitmap.Config.HARDWARE })
  }
}

/**
 * Things to draw, read from what the interface describes (lib/falcon-scene.js).
 * They're made ready once, off the UI thread; drawing them makes nothing new.
 *   {box: [x, y, w, h, radius or four], c | g: gradient | s: edge, w | blur, hole}
 *   {t: words, x, y (the letters' feet), w, z: size, wt, c, ...}      {ring: [x, y, w, h], w, cs}
 *   {img: name, b: [x, y, w, h], fit, pos}      {at: [x, y, w, h], view, shapes}      clip: [x, y, w, h, radius]
 */
class Op(val words: Boolean, val r: RectF, val pic: String? = null, val draw: (Canvas) -> Unit)

object Scene {
  private val VERSE = Regex("\\u06DD[\\u0660-\\u0669]+")
  fun color(s: String, d: Int = 0) = try { Color.parseColor(s) } catch (_: Exception) { d }
  private fun f(a: JSONArray, i: Int) = a.optDouble(i, 0.0).toFloat()
  fun rect(a: JSONArray) = RectF(f(a, 0), f(a, 1), f(a, 0) + f(a, 2), f(a, 1) + f(a, 3))

  fun read(ctx: Context, a: JSONArray?, dye: (Int) -> Int = { it }): List<Op> =
    (0 until (a?.length() ?: 0)).mapNotNull { i -> try { op(ctx, a!!.getJSONObject(i), dye) } catch (_: Exception) { null } }
  fun bounds(l: List<Op>) = RectF().also { r -> for (o in l) r.union(o.r) }

  /** A rectangle with its corners: how round, and as a path when they aren't all the same. */
  private class Round(val r: RectF, a: JSONArray, at: Int) {
    val each = a.optJSONArray(at)?.let { q -> FloatArray(8) { f(q, it / 2) } }
    val k = if (each == null) f(a, at) else 0f
    fun path() = Path().apply { if (each != null) addRoundRect(r, each, Path.Direction.CW) else addRoundRect(r, k, k, Path.Direction.CW) }
    val shape = if (each != null) path() else null
    fun draw(c: Canvas, p: Paint) = if (shape != null) c.drawPath(shape, p) else if (k > 0) c.drawRoundRect(r, k, k, p) else c.drawRect(r, p)
  }

  private fun clipped(o: JSONObject, r: RectF, draw: (Canvas) -> Unit): (Canvas) -> Unit {
    val a = o.optJSONArray("clip") ?: return draw
    val q = rect(a)
    val s = Round(q, a, 4)
    // Entirely inside, away from the corners: there's nothing to cut.
    val m = if (s.each != null) s.each.max() else s.k
    if (q.contains(r) && (m == 0f || RectF(q).apply { inset(m * 0.3f, m * 0.3f) }.contains(r))) return draw
    val path = if (m > 0) s.path() else null
    r.intersect(q)
    return { c ->
      c.save()
      if (path != null) c.clipPath(path) else c.clipRect(q)
      draw(c)
      c.restore()
    }
  }

  private fun shader(g: JSONObject, dye: (Int) -> Int): Shader {
    val s = g.getJSONArray("stops")
    val at = FloatArray(s.length()) { f(s.getJSONArray(it), 0) }
    val colors = IntArray(s.length()) { dye(color(s.getJSONArray(it).getString(1))) }
    val tile = if (g.has("rep")) Shader.TileMode.REPEAT else Shader.TileMode.CLAMP
    g.optJSONArray("radial")?.let { a ->
      return RadialGradient(0f, 0f, 1f, colors, at, tile).apply { setLocalMatrix(Matrix().apply { setScale(maxOf(1f, f(a, 2)), maxOf(1f, f(a, 3))); postTranslate(f(a, 0), f(a, 1)) }) }
    }
    g.optJSONArray("conic")?.let { a ->
      return SweepGradient(f(a, 0), f(a, 1), colors, at).apply { setLocalMatrix(Matrix().apply { setRotate(f(a, 2) - 90f, f(a, 0), f(a, 1)) }) }
    }
    val l = g.getJSONArray("line")
    return LinearGradient(f(l, 0), f(l, 1), f(l, 2), f(l, 3), colors, at, tile)
  }

  private fun op(ctx: Context, o: JSONObject, dye: (Int) -> Int): Op {
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    o.optJSONArray("box")?.let { b ->
      val r = rect(b)
      val g = o.optJSONObject("g")
      val all = RectF(r)
      if (o.has("s")) {
        // The edge is inside the box.
        val w = o.optDouble("w", 1.0).toFloat()
        p.style = Paint.Style.STROKE
        p.strokeWidth = w
        p.color = dye(color(o.getString("s")))
        if (o.has("dash")) p.pathEffect = DashPathEffect(floatArrayOf(w * 3, w * 3), 0f)
        val q = Round(RectF(r).apply { inset(w / 2, w / 2) }, JSONArray().put(b.optJSONArray(4)?.let { a -> JSONArray(List(4) { maxOf(0f, f(a, it) - w / 2).toDouble() }) } ?: maxOf(0f, f(b, 4) - w / 2).toDouble()), 0)
        return Op(o.has("lb"), all, null, clipped(o, all) { c -> q.draw(c, p) })
      }
      if (g != null) p.shader = shader(g, dye) else p.color = dye(color(o.getString("c")))
      val q = Round(r, b, 4)
      val hole = o.optJSONArray("hole")?.let { h -> Round(rect(h), h, 4) }
      if (hole != null) {
        val blur = o.optDouble("blur", 0.0).toFloat()
        if (blur > 0) {
          p.maskFilter = BlurMaskFilter(maxOf(0.6f, (blur / 2 - 0.5f) / 0.57735f), BlurMaskFilter.Blur.NORMAL)
          all.inset(-blur, -blur)
          val cut = hole.path()
          return Op(false, all, null, clipped(o, all) { c ->
            c.save()
            if (Build.VERSION.SDK_INT >= 26) c.clipOutPath(cut)
            q.draw(c, p)
            c.restore()
          })
        }
        // A line round something: the space between two shapes, a hair under the edge so no gap shows.
        val path = q.path().apply { val inner = RectF(hole.r).apply { inset(0.4f, 0.4f) }; if (hole.each != null) addRoundRect(inner, hole.each, Path.Direction.CCW) else addRoundRect(inner, hole.k, hole.k, Path.Direction.CCW); fillType = Path.FillType.EVEN_ODD }
        return Op(false, all, null, clipped(o, all) { c -> c.drawPath(path, p) })
      }
      return Op(o.has("lb"), all, null, clipped(o, all) { c -> q.draw(c, p) })
    }
    o.optJSONArray("ring")?.let { b ->
      val w = o.optDouble("w", 1.0).toFloat()
      val r = rect(b).apply { inset(w / 2, w / 2) }
      val cs = o.getJSONArray("cs")
      val each = (0 until 4).map { i -> Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = w; color = dye(color(cs.optString(i))) } }
      val all = rect(b)
      return Op(false, all, null, clipped(o, all) { c -> for (i in 0..3) c.drawArc(r, -135f + i * 90f, 90f, false, each[i]) })
    }
    if (o.has("t")) {
      val t = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)
      t.typeface = Faces.get(ctx, o.optString("f", "ui"), o.optInt("wt", 400))
      t.textSize = o.getDouble("z").toFloat()
      t.color = dye(color(o.getString("c")))
      t.letterSpacing = o.optDouble("ls", 0.0).toFloat()
      if (o.has("tn")) t.fontFeatureSettings = "tnum"
      if (o.has("it")) t.textSkewX = -0.2f
      if (o.has("ul")) t.isUnderlineText = true
      o.optJSONArray("sh")?.let { s -> t.setShadowLayer(maxOf(0.5f, f(s, 2) * 0.5f), 0f, f(s, 1), color(s.getString(0))) }
      val w = o.getDouble("w").toFloat()
      var s = o.getString("t")
      if (VERSE.matches(s)) return verse(o, s, t)
      val is0 = t.measureText(s)
      // The same letters, laid out by another engine: exactly as wide as there.
      if (o.has("cut")) { if (is0 > w) s = TextUtils.ellipsize(s.removeSuffix("…") + if (s.endsWith("…")) "…" else "", t, w, TextUtils.TruncateAt.END).toString() }
      else {
        // (The page leaves room after the last letter as well.)
        val k = if (is0 > 0) w / is0 else 1f
        if (k in 0.8f..1.2f) t.textScaleX = k
      }
      val rtl = o.has("r")
      if (rtl) t.textAlign = Paint.Align.RIGHT
      val left = o.getDouble("x").toFloat()
      // Room between letters goes half before and half after each one here, all of it after on the page.
      val lead = t.letterSpacing * t.textSize * t.textScaleX / 2
      val x = if (rtl) left + w + lead else left - lead
      val y = o.getDouble("y").toFloat()
      val all = RectF(left - t.textSize * 0.2f, y - t.textSize * 1.4f, left + w + t.textSize * 0.2f, y + t.textSize * 0.8f)
      return Op(true, all, null, clipped(o, all) { c -> c.drawText(s, x, y, t) })
    }
    if (o.has("img")) return image(o, p)
    val at = rect(o.getJSONArray("at"))
    val v = o.getJSONArray("view")
    val shapes = o.getJSONArray("shapes")
    var sx = at.width() / f(v, 2)
    var sy = at.height() / f(v, 3)
    when (o.optInt("slice")) { 0 -> { sx = minOf(sx, sy); sy = sx } 1 -> { sx = maxOf(sx, sy); sy = sx } }
    val fit = Matrix().apply {
      setTranslate(-f(v, 0) - f(v, 2) / 2, -f(v, 1) - f(v, 3) / 2)
      postScale(if (o.has("flip")) -sx else sx, sy)
      if (o.has("rot")) postRotate(o.getDouble("rot").toFloat())
      postTranslate(at.centerX(), at.centerY())
    }
    val parts = (0 until shapes.length()).flatMap { i ->
      val s = shapes.getJSONObject(i)
      val path = try { Path(androidx.core.graphics.PathParser.createPathFromPathData(s.getString("d"))) } catch (_: Exception) { return@flatMap emptyList() }
      val m = Matrix()
      s.optJSONArray("m")?.let { a -> m.setValues(floatArrayOf(f(a, 0), f(a, 2), f(a, 4), f(a, 1), f(a, 3), f(a, 5), 0f, 0f, 1f)) }
      val k = m.mapRadius(1f)
      m.postConcat(fit)
      if (s.has("eo")) path.fillType = Path.FillType.EVEN_ODD
      val own = RectF().also { path.computeBounds(it, true) }
      path.transform(m)
      val fill = s.optJSONObject("fill")
      listOfNotNull(
        if (fill != null) path to Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = svgFill(fill, own, m) }
        else s.optString("fill").ifEmpty { null }?.let { path to Paint(Paint.ANTI_ALIAS_FLAG).apply { color = dye(color(it)) } },
        s.optString("stroke").ifEmpty { null }?.let {
          path to Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = dye(color(it)); style = Paint.Style.STROKE; strokeWidth = s.optDouble("width", 2.0).toFloat() * sx * k; strokeJoin = Paint.Join.ROUND
            strokeCap = if (s.has("butt")) Paint.Cap.BUTT else Paint.Cap.ROUND
            s.optJSONArray("dash")?.let { d -> val n = (d.length() - 1) / 2 * 2; if (n >= 2) pathEffect = DashPathEffect(FloatArray(n) { maxOf(0.01f, f(d, it) * sx * k) }, f(d, d.length() - 1) * sx * k) }
          }
        },
      )
    }
    return Op(false, at, null, clipped(o, at) { c -> for ((path, paint) in parts) c.drawPath(path, paint) })
  }

  /** The end of a verse: its number in the middle of the ornament. (Android's own letters put it beside.) */
  private fun verse(o: JSONObject, s: String, t: TextPaint): Op {
    val left = o.getDouble("x").toFloat(); val y = o.getDouble("y").toFloat(); val w = o.getDouble("w").toFloat()
    val ring = s.take(1)
    val n = s.drop(1)
    val box = android.graphics.Rect().also { t.getTextBounds(ring, 0, 1, it) }
    val small = TextPaint(t).apply { textSize = t.textSize * if (n.length > 2) 0.42f else 0.52f; textAlign = Paint.Align.CENTER }
    val own = android.graphics.Rect().also { small.getTextBounds(n, 0, n.length, it) }
    val x = left + (w - t.measureText(ring)) / 2
    val cx = x + box.exactCenterX()
    val cy = y + box.exactCenterY() - own.exactCenterY()
    val all = RectF(left - 4, y + box.top - 4, left + w + 4, y + box.bottom + 4)
    return Op(true, all, null, clipped(o, all) { c -> c.drawText(ring, x, y, t); c.drawText(n, cx, cy, small) })
  }

  private fun svgFill(g: JSONObject, own: RectF, m: Matrix): Shader {
    val s = g.getJSONArray("stops")
    val at = FloatArray(s.length()) { f(s.getJSONArray(it), 0) }
    val cs = IntArray(s.length()) { color(s.getJSONArray(it).getString(1)) }
    val a = g.optJSONArray("lin")
    val r = g.optJSONArray("rad")
    val sh: Shader = if (a != null) LinearGradient(f(a, 0), f(a, 1), f(a, 2), f(a, 3), cs, at, Shader.TileMode.CLAMP) else RadialGradient(f(r!!, 0), f(r, 1), maxOf(0.001f, f(r, 2)), cs, at, Shader.TileMode.CLAMP)
    sh.setLocalMatrix(Matrix().apply {
      if (!g.optBoolean("user")) { setScale(maxOf(0.01f, own.width()), maxOf(0.01f, own.height())); postTranslate(own.left, own.top) }
      postConcat(m)
    })
    return sh
  }

  /** The shape of a picture that's shown at [at], blurred by [blur] (small: a blur has no detail). Where it goes: [to]. */
  private fun shadow(m: Bitmap, at: RectF, blur: Float, to: RectF): Bitmap? = try {
    val z = minOf(1f, 48f / maxOf(at.width(), at.height()))
    val edge = Math.ceil(blur * z * 1.5).toInt() + 1
    val w = Math.ceil((at.width() * z).toDouble()).toInt(); val h = Math.ceil((at.height() * z).toDouble()).toInt()
    val flat = Bitmap.createBitmap(w + 2 * edge, h + 2 * edge, Bitmap.Config.ARGB_8888)
    Canvas(flat).drawBitmap(m, null, RectF(edge.toFloat(), edge.toFloat(), (edge + w).toFloat(), (edge + h).toFloat()), Paint(Paint.FILTER_BITMAP_FLAG))
    val a = IntArray(flat.width * flat.height).also { flat.getPixels(it, 0, flat.width, 0, 0, flat.width, flat.height) }
    val soft = soften(FloatArray(a.size) { (a[it] ushr 24).toFloat() }, flat.width, flat.height, blur * z)
    to.set(at.left - edge / z, at.top - edge / z, at.left - edge / z + flat.width / z, at.top - edge / z + flat.height / z)
    // (All shadows here are black; how strong is the paint's business.)
    flat.setPixels(IntArray(a.size) { soft[it].toInt().coerceIn(0, 255) shl 24 }, 0, flat.width, 0, 0, flat.width, flat.height)
    flat
  } catch (_: Throwable) { null }
  /** Gauss, one way and then the other. */
  private fun soften(a: FloatArray, w: Int, h: Int, s: Float): FloatArray {
    val n = Math.ceil(s * 2.5).toInt().coerceAtLeast(1)
    val g = FloatArray(2 * n + 1) { Math.exp(-((it - n) * (it - n)) / (2.0 * maxOf(0.3f, s) * maxOf(0.3f, s))).toFloat() }
    val sum = g.sum()
    fun pass(from: FloatArray, dx: Int, dy: Int) = FloatArray(from.size) { i ->
      val x = i % w; val y = i / w
      var v = 0f
      for (j in -n..n) { val u = x + j * dx; val t = y + j * dy; if (u in 0 until w && t in 0 until h) v += from[t * w + u] * g[j + n] }
      v / sum
    }
    return pass(pass(a, 1, 0), 0, 1)
  }

  private fun image(o: JSONObject, p: Paint): Op {
    val b = rect(o.getJSONArray("b"))
    val fit = o.optString("fit")
    val name = o.getString("img")
    val pos = o.optJSONArray("pos")
    val (px, py) = if (pos != null) f(pos, 0) to f(pos, 1) else 0.5f to 0.5f
    val clip = o.optJSONArray("clip")
    p.isFilterBitmap = true
    p.alpha = (o.optDouble("a", 1.0) * 255).toInt()
    if (o.has("dim")) { val d = o.getDouble("dim").toFloat(); p.colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setScale(d, d, d, 1f) }) }
    val at = RectF()
    val whole = clip?.let { rect(it) } ?: RectF(b)
    val round = clip?.let { Round(whole, it, 4) }
    val all = RectF(whole)
    val some = RectF()
    var last: Bitmap? = null
    // The shadow a logo throws: its own shape, blurred.
    val ds = o.optJSONArray("ds")
    var shade: Bitmap? = null
    val under = RectF()
    val dark = ds?.let { Paint(Paint.FILTER_BITMAP_FLAG).apply { color = color(it.optString(3)); alpha = alpha * p.alpha / 255 } }
    ds?.let { all.union(all.left + f(it, 0) - f(it, 2) * 2, all.top + f(it, 1) - f(it, 2) * 2, all.right + f(it, 0) + f(it, 2) * 2, all.bottom + f(it, 1) + f(it, 2) * 2) }
    return Op(false, all, name) { c ->
      val m = Pictures.find(name) ?: return@Op
      if (m !== last) {
        last = m
        val z = when (fit) {
          "cover" -> maxOf(b.width() / m.width, b.height() / m.height)
          "contain" -> minOf(b.width() / m.width, b.height() / m.height)
          "scale-down" -> minOf(1f, b.width() / m.width, b.height() / m.height)
          else -> 0f
        }
        if (z == 0f) at.set(b) else { val l = b.left + (b.width() - m.width * z) * px; val t = b.top + (b.height() - m.height * z) * py; at.set(l, t, l + m.width * z, t + m.height * z) }
        some.set(at)
        some.intersect(b)
        p.shader = BitmapShader(m, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { setLocalMatrix(Matrix().apply { setScale(at.width() / m.width, at.height() / m.height); postTranslate(at.left, at.top) }) }
      }
      if (ds != null && dark != null) {
        if (shade == null) shade = shadow(m, at, f(ds, 2), under)
        shade?.let { q -> c.drawBitmap(q, null, RectF(under).apply { offset(f(ds, 0), f(ds, 1)) }, dark) }
      }
      // Drawn as the shape itself, so round corners stay smooth.
      if (round == null) c.drawRect(some, p)
      else if (some.contains(whole)) round.draw(c, p)
      else { c.save(); if (round.k > 0 || round.each != null) c.clipPath(round.path()) else c.clipRect(whole); c.drawRect(some, p); c.restore() }
    }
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
  fun near(a: Int, b: Int) = maxOf(abs(Color.red(a) - Color.red(b)), abs(Color.green(a) - Color.green(b)), abs(Color.blue(a) - Color.blue(b))) <= 14
  private fun mix(a: Int, b: Int, at: Int) = (((a shr at) and 255) * 0.6f + ((b shr at) and 255) * 0.4f).toInt()
}
