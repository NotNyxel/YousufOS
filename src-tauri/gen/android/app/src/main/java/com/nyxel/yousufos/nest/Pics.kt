package com.nyxel.yousufos.nest

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Path
import android.util.LruCache
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import kotlin.math.max

/** Pictures by address: "pics/x.jpg" comes with the app, "/…" is a file on the TV, "http…" is kept for next time. "app:name" is another app's own picture. */
object Pics {
  lateinit var ctx: Context
  /** Told when one has come. */
  var came: (Boolean) -> Unit = {}
  /** Something was laid out without knowing how large this one is. */
  private val asked = ConcurrentHashMap<String, Boolean>()
  /** Tests load them at once, and paint in memory. */
  var now = false
  private val work = Executors.newFixedThreadPool(3) { r -> Thread(r, "pics").apply { priority = Thread.MIN_PRIORITY + 1; isDaemon = true } }
  private val busy = ConcurrentHashMap<String, Boolean>()
  private val lost = ConcurrentHashMap<String, Long>()
  private val sizes = ConcurrentHashMap<String, Pair<Float, Float>>()
  private val room = object : LruCache<String, Bitmap>(48 * 1024 * 1024) { override fun sizeOf(k: String, b: Bitmap) = max(1, b.width * b.height * 4) }

  fun size(src: String): Pair<Float, Float>? { sizes[src]?.let { return it }; asked[src] = true; get(src, 0, 0); return sizes[src] }
  /** The picture, not much larger than it's shown; null while it's on its way. */
  fun get(src: String, w: Int, h: Int): Bitmap? {
    if (src.isEmpty()) return null
    room.get(src)?.let { return it }
    if (System.currentTimeMillis() - (lost[src] ?: 0) < 60000) return null
    if (now) { load(src, w, h); return room.get(src) }
    if (busy.putIfAbsent(src, true) == null) work.execute { load(src, w, h); busy.remove(src); came(asked.remove(src) != null) }
    return null
  }
  /** Read now, on this thread, and not kept. */
  fun read(src: String, w: Int, h: Int): Bitmap? { room.remove(src); load(src, w, h); return room.remove(src) }
  private fun load(src: String, w: Int, h: Int) = try {
    val b = if (src.startsWith("app:")) appPicture(src.substring(4)) else {
      val d = when {
        src.startsWith("http") -> net(src)
        src.startsWith("/") -> File(src).readBytes()
        else -> ctx.assets.open(src).use { it.readBytes() }
      }
      val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
      BitmapFactory.decodeByteArray(d, 0, d.size, o)
      var less = 1
      val mw = if (w > 0) w else 900; val mh = if (h > 0) h else 900
      while (o.outWidth / (less * 2) >= mw && o.outHeight / (less * 2) >= mh) less *= 2
      BitmapFactory.decodeByteArray(d, 0, d.size, BitmapFactory.Options().apply { inSampleSize = less })?.also { sizes[src] = o.outWidth.toFloat() to o.outHeight.toFloat() }
    }
    if (b == null) lost[src] = System.currentTimeMillis() else { if (sizes[src] == null) sizes[src] = b.width.toFloat() to b.height.toFloat(); if (!now) b.prepareToDraw() /* to the graphics chip already, not in the middle of a movement */; room.put(src, b) }
  } catch (_: Throwable) { lost[src] = System.currentTimeMillis() }
  private fun net(src: String): ByteArray {
    val f = File(File(ctx.cacheDir, "nest").apply { mkdirs() }, java.security.MessageDigest.getInstance("MD5").digest(src.toByteArray()).joinToString("") { "%02x".format(it) })
    if (f.exists()) { f.setLastModified(System.currentTimeMillis()); return f.readBytes() }
    val c = URL(src).openConnection() as HttpURLConnection
    c.connectTimeout = 8000; c.readTimeout = 15000; c.setRequestProperty("User-Agent", "YousufOS (home TV)")
    return c.inputStream.use { it.readBytes() }.also { b -> f.writeBytes(b); f.parentFile?.listFiles()?.let { l -> if (l.size > 90) l.sortedBy { it.lastModified() }.take(30).forEach { it.delete() } } }
  }
  private fun appPicture(name: String): Bitmap? {
    val pm = ctx.packageManager
    val d = try { pm.getApplicationBanner(name) ?: pm.getApplicationIcon(name) } catch (_: Exception) { return null }
    val wide = d.intrinsicWidth.coerceIn(1, 640); val high = d.intrinsicHeight.coerceIn(1, 640)
    return Bitmap.createBitmap(wide, high, Bitmap.Config.ARGB_8888).also { d.setBounds(0, 0, wide, high); d.draw(android.graphics.Canvas(it)) }
  }
}

/** The line icons ("i:play"): drawn from their shapes, sharp at any size. */
object Icons {
  class Part(val path: Path, val fill: Boolean, val line: Boolean)
  class Shape(val w: Float, val h: Float, val sw: Float, val parts: List<Part>)
  private val all = HashMap<String, Shape?>()
  private var data: JSONObject? = null
  fun get(ctx: Context, name: String): Shape? = all.getOrPut(name) {
    val j = (data ?: JSONObject(ctx.assets.open("icons.json").use { it.readBytes().decodeToString() }).also { data = it }).optJSONObject(name.removePrefix("i:")) ?: return@getOrPut null
    val p = j.getJSONArray("parts")
    val solid = j.optInt("solid") == 1; val line = j.optBoolean("line")
    Shape(j.getDouble("w").toFloat(), j.getDouble("h").toFloat(), j.optDouble("sw", 2.0).toFloat(), List(p.length()) { i -> val q = p.getJSONObject(i); Part(androidx.core.graphics.PathParser.createPathFromPathData(q.getString("d")), solid || q.optInt("f") == 1, line && q.optInt("s", 1) == 1) })
  }
}
