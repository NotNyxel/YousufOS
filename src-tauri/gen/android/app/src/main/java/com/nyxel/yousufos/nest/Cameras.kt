package com.nyxel.yousufos.nest

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Paint
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap

/** The cameras: a stream's address (RTSP, HLS, a picture) or one of Home Assistant's. */
class Cams(private val a: App) {
  class Source(val stream: String, val still: String, val headers: JSONObject)
  val shots = ConcurrentHashMap<String, Bitmap>(); val bad = ConcurrentHashMap<String, String>()
  private val ui = Handler(Looper.getMainLooper()); @Volatile private var run: Thread? = null
  val list get() = a.o.get("cameras.list").let { (it as? JSONArray)?.objects() ?: emptyList() }
  private fun home(): String {
    var v = a.o.str("appUrls.homeassistant").ifEmpty { "http://homeassistant.local:8123" }.trim().trimEnd('/')
    if (!Regex("^https?://", RegexOption.IGNORE_CASE).containsMatchIn(v)) v = "http://$v"
    if (!Regex(":\\d+$").containsMatchIn(v.replace(Regex("^https?://"), ""))) v += ":8123"
    return v
  }
  fun source(c: JSONObject): Source {
    val e = c.optString("entity"); if (e.isEmpty()) return Source(c.optString("url"), c.optString("snapshot").ifEmpty { c.optString("url") }, JSONObject())
    val b = home(); val key = a.o.str("cameras.haToken")
    return Source("$b/api/camera_proxy_stream/$e", "$b/api/camera_proxy/$e", JSONObject().apply { if (key.isNotEmpty()) put("Authorization", "Bearer $key") })
  }
  /** On the whole screen; Back closes it. */
  fun watch(c: JSONObject) { val s = source(c); a.recite.pause(); a.tv.play(JSONObject().put("kind", "media").put("entries", JSONArray().put(JSONObject().put("url", s.stream).put("title", c.optString("name")).put("start", 0))).put("headers", s.headers).put("audioOnly", false).toString()) }
  /** One picture of it, now; not on the drawing thread. */
  fun shot(c: JSONObject): Bitmap {
    val s = source(c); if (!s.still.startsWith("http", true)) throw java.io.IOException(s.still.substringBefore(':').uppercase())
    val k = URL(s.still).openConnection() as HttpURLConnection; k.connectTimeout = 8000; k.readTimeout = 12000; for (h in s.headers.keys()) k.setRequestProperty(h, s.headers.getString(h))
    try {
      if (k.responseCode != 200) throw java.io.IOException("HTTP ${k.responseCode}")
      if (!(k.contentType ?: "").lowercase().startsWith("image/")) throw java.io.IOException((k.contentType ?: "?").substringBefore(';'))
      val d = k.inputStream.use { it.readBytes() }; val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }; BitmapFactory.decodeByteArray(d, 0, d.size, o)
      var less = 1; while (o.outWidth / (less * 2) >= 640) less *= 2
      return BitmapFactory.decodeByteArray(d, 0, d.size, BitmapFactory.Options().apply { inSampleSize = less }) ?: throw java.io.IOException("?")
    } finally { k.disconnect() }
  }
  /** New pictures every few seconds while the page is there. */
  fun start() {
    if (run != null || list.isEmpty()) return
    run = Thread({ val me = Thread.currentThread(); try { while (run === me) { for (c in list) { if (run !== me) break; val id = c.optString("id"); try { shots[id] = shot(c); bad.remove(id) } catch (e: Exception) { bad[id] = e.message ?: "$e" }; ui.post { a.again() } }; Thread.sleep(6000) } } catch (_: InterruptedException) {} }, "cameras").apply { isDaemon = true; priority = Thread.MIN_PRIORITY; start() }
  }
  fun stop() { run?.interrupt(); run = null }
}

object CamerasPage {
  private val pen = Paint(Paint.FILTER_BITMAP_FLAG)
  fun build(e: El, a: App) = with(e) { val t = a.t; val l = a.cams.list; val ring = a.o.str("cameras.doorbell.camera")
    box("h-full overflow-y-auto pb-[4rem] ps-[9rem] pe-[4rem] pt-[3.5rem]") {
      box("flex items-end justify-between") {
        box { text(t("Cameras"), "text-[2.6rem] font-bold tracking-tight"); text(t("Pictures refresh every few seconds. Press OK to watch a camera full screen."), "mt-[0.3rem] text-[1.15rem] text-ink-dim") }
        button("cams:add", "focus-row glass flex items-center gap-[0.6rem] rounded-full px-[1.4rem] py-[0.8rem] text-[1.05rem] font-semibold", { a.go("settings", "cameras") }) { top = true; first = l.isEmpty(); icon("i:plus", "h-[1.2rem] w-[1.2rem]"); text(t("Add or change cameras")) }
      }
      if (l.isEmpty()) box("glass mt-[2rem] flex max-w-[60rem] items-start gap-[1.4rem] rounded-[1.6rem] p-[2rem]") {
        icon("i:cctv", "h-[2.6rem] w-[2.6rem] shrink-0 text-accent")
        box("min-w-0 flex-1 text-[1.15rem] leading-relaxed text-ink-dim") { text(t("No cameras yet"), "text-[1.4rem] font-bold text-ink"); text(t("Add a camera that has a stream address (RTSP, HLS or a picture link, usually found in its app under ONVIF / RTSP / NVR), or a camera from Home Assistant.")) }
      } else box("mt-[2rem] grid grid-cols-3 gap-[1.6rem]") { for ((i, c) in l.withIndex()) { val id = c.optString("id"); val b = a.cams.shots[id]
        button("cam:$id", "relative aspect-video overflow-hidden rounded-[1.4rem] bg-black/40 text-start shadow-xl ring-1 ring-white/10 focus:scale-[1.04] focus:ring-[0.22rem] focus:ring-white", { a.cams.watch(c) }) { first = i == 0
          if (b != null) box("absolute inset-0") { paint = { k, w, h -> val s = maxOf(w / b.width, h / b.height); val x = (w - b.width * s) / 2; val y = (h - b.height * s) / 2; k.drawBitmap(b, null, RectF(x, y, x + b.width * s, y + b.height * s), pen) } }
          else box("absolute inset-0 flex flex-col items-center justify-center gap-[0.6rem] p-[1rem] text-center text-[1rem] text-ink-faint") { icon(if (a.cams.bad[id] != null) "i:cctv" else "i:refresh-cw", "h-[2rem] w-[2rem]"); a.cams.bad[id]?.let { text(t("No picture: {error}", "error" to it)) } }
          box("absolute inset-x-0 bottom-0 flex items-center gap-[0.6rem] bg-gradient-to-t from-black/85 to-transparent px-[1.2rem] pb-[0.8rem] pt-[2rem] text-[1.15rem] font-bold text-white") { text(c.optString("name"), "truncate"); if (ring.isNotEmpty() && ring == id) icon("i:bell-ring", "h-[1.1rem] w-[1.1rem] text-amber-300") }
        } } }
    }
  }.let {}
}
