package com.nyxel.yousufos

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/** Channel logos for the native screens: small copies, kept in memory while there's room. */
object Logos {
  private val kept = object : LruCache<String, Bitmap>(6 * 1024 * 1024) {
    override fun sizeOf(k: String, v: Bitmap) = v.byteCount
  }
  // Being fetched, or doesn't work: not asked for again.
  private val asked: MutableSet<String> = ConcurrentHashMap.newKeySet()
  private val pool = Executors.newFixedThreadPool(2) { r -> Thread(r, "logos").apply { isDaemon = true; priority = Thread.MIN_PRIORITY } }
  private val main = Handler(Looper.getMainLooper())

  fun get(url: String): Bitmap? = if (url.isEmpty()) null else kept.get(url)

  /** Fetches those that aren't here; done runs (UI thread) after each one that worked. */
  fun load(urls: List<String>, w: Int, h: Int, done: () -> Unit) {
    for (u in urls) {
      if (!u.startsWith("http") && !u.startsWith("pics/") || kept.get(u) != null || !asked.add(u)) continue
      pool.execute {
        val b = try { fetch(u, w, h) } catch (_: Throwable) { null } ?: return@execute
        kept.put(u, b)
        asked.remove(u) // may be asked for again once it's been dropped
        main.post(done)
      }
    }
  }

  private fun fetch(u: String, w: Int, h: Int): Bitmap? {
    if (u.startsWith("pics/")) return com.nyxel.yousufos.nest.Pics.read(u, w, h)?.let { b -> val k = minOf(w.toFloat() / b.width, h.toFloat() / b.height); if (k >= 1f) b else Bitmap.createScaledBitmap(b, maxOf(1, (b.width * k).toInt()), maxOf(1, (b.height * k).toInt()), true) }
    val c = URL(u).openConnection() as HttpURLConnection
    c.connectTimeout = 8000
    c.readTimeout = 8000
    c.setRequestProperty("User-Agent", Media.UA)
    val bytes = try {
      if (c.responseCode != 200) return null
      c.inputStream.use { s ->
        val out = ByteArrayOutputStream()
        val buf = ByteArray(16384)
        while (true) {
          val n = s.read(buf)
          if (n < 0) break
          out.write(buf, 0, n)
          if (out.size() > 3_000_000) return null
        }
        out.toByteArray()
      }
    } finally {
      c.disconnect()
    }
    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
    if (o.outWidth <= 0 || o.outHeight <= 0) return null
    var s = 1
    while (o.outWidth / (s * 2) >= w && o.outHeight / (s * 2) >= h) s *= 2
    val b = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = s }) ?: return null
    val k = minOf(w.toFloat() / b.width, h.toFloat() / b.height)
    return if (k >= 1f) b else Bitmap.createScaledBitmap(b, maxOf(1, (b.width * k).toInt()), maxOf(1, (b.height * k).toInt()), true)
  }
}
