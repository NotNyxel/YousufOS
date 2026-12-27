package com.nyxel.yousufos.nest

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.URL

/**
 * Recording internet channels onto the TV. A channel comes in pieces of a few
 * seconds (HLS); they're kept as they are, with a list of them that any player
 * reads, so nothing has to be converted and the picture is the channel's own.
 * Each recording is a folder: rec.json (what it is), v.m3u8 and its pieces, and
 * a.m3u8 with main.m3u8 where the sound comes separately.
 */
object Recs {
  /** Room that's always left free: a full TV gets slow and stops updating. */
  private const val KEEP = 700L shl 20
  const val LONGEST = 360
  class Rec(val id: String, val dir: File, val info: JSONObject) {
    val name get() = info.optString("name"); val logo get() = info.optString("logo"); val started get() = info.optLong("started"); val seconds get() = info.optDouble("seconds").toLong(); val bytes get() = info.optLong("bytes"); val problem get() = info.optString("problem"); val light get() = info.optBoolean("light")
    val file get() = File(dir, info.optString("file", "v.m3u8"))
  }
  private class Job(val rec: Rec, val until: Long, val ua: String, val ref: String, val proxy: Proxy, val high: Int) { @Volatile var stop = false; val files = HashMap<String, String>() }
  private val jobs = java.util.concurrent.ConcurrentHashMap<String, Job>()
  private val ui = Handler(Looper.getMainLooper())
  /** One began, ended or was deleted (on the drawing thread). Told of each that ended: its name, and what went wrong ("": nothing). */
  @Volatile var changed: () -> Unit = {}; @Volatile var ended: (Rec) -> Unit = {}

  fun dir(c: Context): File = File(c.getExternalFilesDir(null) ?: c.filesDir, "Recordings").apply { mkdirs() }
  fun running(id: String) = jobs.containsKey(id)
  fun now(): List<Rec> = jobs.values.map { it.rec }.sortedBy { it.started }
  /** When one that's running will stop. */
  fun until(id: String): Long = jobs[id]?.until ?: 0
  private val known = java.util.concurrent.ConcurrentHashMap<String, Rec>()
  /** The newest first. One that was cut off (no power) is closed properly. */
  fun list(c: Context): List<Rec> = (dir(c).listFiles() ?: emptyArray()).filter { it.isDirectory }.mapNotNull { d ->
    jobs[d.name]?.rec ?: known[d.name] ?: try { Rec(d.name, d, JSONObject(File(d, "rec.json").readText())).also { r -> if (!r.info.optBoolean("done")) { close(r); save(r) }; known[d.name] = r } } catch (_: Exception) { null } }.sortedByDescending { it.started }
  fun free(c: Context): Long = maxOf(0L, dir(c).usableSpace - KEEP)
  /** About how many hours fit. */
  fun hours(c: Context, high: Int): Double = free(c) / (if (high <= 480) 0.7e9 else if (high <= 720) 1.3e9 else 2.4e9)
  private fun save(r: Rec) = try { val f = File(r.dir, "rec.new"); f.writeText(r.info.toString()); f.renameTo(File(r.dir, "rec.json")) } catch (_: IOException) { false }
  private fun close(r: Rec) { for (n in listOf("v.m3u8", "a.m3u8")) { val f = File(r.dir, n); try { if (f.exists() && !f.readText().trimEnd().endsWith("#EXT-X-ENDLIST")) f.appendText("#EXT-X-ENDLIST\n") } catch (_: IOException) {} }; r.info.put("done", true) }

  /** Starts one. Its answer: what's in the way ("" when it's running). [row]: the channel as Live TV has it. */
  fun start(c: Context, row: JSONObject, minutes: Int, high: Int, proxy: String): String {
    val url = row.optString("url")
    if (!url.startsWith("http://") && !url.startsWith("https://")) return "Only internet channels can be recorded."
    if (jobs.values.any { it.rec.info.optString("url") == url }) return "This channel is being recorded already."
    if (jobs.size >= 2) return "Two channels are being recorded already."
    if (free(c) < 150L shl 20) return "The TV's storage is full. Delete a recording first."
    val now = System.currentTimeMillis(); val m = minutes.coerceIn(1, LONGEST); val id = "${now.toString(36)}${Web.hex(2)}"; val d = File(dir(c), id)
    if (!d.mkdirs()) return "The TV couldn't save it."
    val r = Rec(id, d, JSONObject().put("name", row.optString("name")).put("url", url).put("logo", row.optString("logo")).put("light", row.optBoolean("light")).put("started", now).put("minutes", m).put("file", "v.m3u8")); save(r)
    val p = try { if (proxy.isEmpty()) Proxy.NO_PROXY else URL(proxy).let { Proxy(Proxy.Type.HTTP, InetSocketAddress(it.host, if (it.port > 0) it.port else 8888)) } } catch (_: Exception) { Proxy.NO_PROXY }
    val j = Job(r, now + m * 60000L, row.optString("ua").ifEmpty { "Mozilla/5.0 (Linux; Android TV) YousufOS" }, row.optString("ref"), p, high); jobs[id] = j
    val app = c.applicationContext; RecService.wake(app)
    Thread({ var bad = ""; try { run(app, j) } catch (e: Stop) { bad = e.message ?: "" } catch (_: Exception) { bad = "The channel stopped answering." }
      close(r); if (bad.isNotEmpty()) r.info.put("problem", bad); jobs.remove(id)
      if (r.bytes == 0L) r.dir.deleteRecursively() else { save(r); known[id] = r }
      ui.post { changed(); ended(r); if (jobs.isEmpty()) RecService.rest(app) } }, "record").start()
    ui.post { changed() }
    return ""
  }
  fun stop(id: String) { jobs[id]?.stop = true }
  fun delete(c: Context, id: String) { stop(id); known.remove(id); Thread { val t = System.currentTimeMillis(); while (jobs.containsKey(id) && System.currentTimeMillis() - t < 20000) Thread.sleep(100); File(dir(c), id).takeIf { it.parentFile == dir(c) && id.isNotEmpty() && id.all { x -> x.isLetterOrDigit() } }?.deleteRecursively(); ui.post { changed() } }.start() }

  private class Stop(m: String) : Exception(m)
  // ------------------------------------------------------------- fetching
  private fun open(j: Job, url: String, range: String = ""): HttpURLConnection {
    var u = URL(url)
    for (hop in 0..6) {
      val c = u.openConnection(j.proxy) as HttpURLConnection
      c.connectTimeout = 10000; c.readTimeout = 20000; c.instanceFollowRedirects = false; c.setRequestProperty("User-Agent", j.ua); if (j.ref.isNotEmpty()) c.setRequestProperty("Referer", j.ref); if (range.isNotEmpty()) c.setRequestProperty("Range", range)
      val s = c.responseCode; val to = c.getHeaderField("Location")
      if (s in 300..399 && to != null) { u = URL(u, to); c.disconnect(); continue }
      if (s >= 400) { c.disconnect(); throw IOException("$s") }
      return c
    }
    throw IOException("too many turns")
  }
  private fun text(j: Job, url: String): Pair<String, URL> { val c = open(j, url); return try { c.inputStream.use { String(it.readBytes(), Charsets.UTF_8) } to c.url } finally { c.disconnect() } }
  /** Into a file of the recording; how large it is. A piece that arrived only half isn't kept. */
  private fun fetch(j: Job, url: String, name: String, range: String = ""): Long {
    for (k in 0..2) try { val f = File(j.rec.dir, "$name.part"); val c = open(j, url, range); try { val whole = c.contentLengthLong; c.inputStream.use { i -> FileOutputStream(f).use { o -> i.copyTo(o, 65536) } }; if (whole > 0 && f.length() < whole) throw IOException("short") } finally { c.disconnect() }
      if (!f.renameTo(File(j.rec.dir, name))) throw IOException("rename"); return File(j.rec.dir, name).length() } catch (e: IOException) { File(j.rec.dir, "$name.part").delete(); if (k == 2 || j.stop) throw e; Thread.sleep(600L * (k + 1)) }
    return 0
  }

  // ------------------------------------------------------------- the channel
  fun attrs(l: String): Map<String, String> = Regex("([A-Z0-9-]+)=(\"[^\"]*\"|[^,]*)").findAll(l.substringAfter(':')).associate { it.groupValues[1] to it.groupValues[2].trim('"') }
  /** Which of a channel's qualities: the best one that isn't higher than [high]. (its line, its address) */
  fun choose(text: String, high: Int): Pair<Map<String, String>, String>? {
    val l = text.lines().map { it.trim() }; val all = ArrayList<Pair<Map<String, String>, String>>()
    for ((i, x) in l.withIndex()) if (x.startsWith("#EXT-X-STREAM-INF")) { val u = l.drop(i + 1).firstOrNull { it.isNotEmpty() && it[0] != '#' } ?: continue; all.add(attrs(x) to u) }
    fun tall(a: Map<String, String>) = a["RESOLUTION"]?.substringAfter('x')?.toIntOrNull() ?: 0
    fun rate(a: Map<String, String>) = a["BANDWIDTH"]?.toLongOrNull() ?: 0L
    // (Some lists have the sound alone as one of them.)
    val seen = all.filter { (a, _) -> tall(a) > 0 || a["CODECS"]?.let { c -> c.contains("avc") || c.contains("hvc") || c.contains("hev") || c.contains("mp4v") } != false }.ifEmpty { all }
    return seen.filter { tall(it.first) in 0..high + 20 }.maxWithOrNull(compareBy({ tall(it.first) }, { rate(it.first) })) ?: seen.minByOrNull { tall(it.first) }
  }
  private fun run(c: Context, j: Job) {
    var url = j.rec.info.optString("url"); var t = text0(j, url)
    if (!t.first.trimStart('\uFEFF').startsWith("#EXTM3U")) return plain(c, j)
    var sound: String? = null
    if (t.first.contains("#EXT-X-STREAM-INF")) {
      val (a, u) = choose(t.first, j.high) ?: throw Stop("This channel can't be recorded."); val base = t.second
      val g = a["AUDIO"]; val voices = t.first.lines().filter { it.startsWith("#EXT-X-MEDIA:") }.map { attrs(it) }.filter { it["TYPE"] == "AUDIO" && it["GROUP-ID"] == g }
      // (Without an address of its own the sound is in the picture's pieces.)
      if (g != null && voices.isNotEmpty() && voices.all { it["URI"] != null }) sound = URL(base, (voices.firstOrNull { it["DEFAULT"] == "YES" } ?: voices[0])["URI"]!!).toString()
      url = URL(base, u).toString()
      if (sound != null) { j.rec.info.put("file", "main.m3u8"); File(j.rec.dir, "main.m3u8").writeText("#EXTM3U\n#EXT-X-VERSION:7\n#EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID=\"a\",NAME=\"a\",DEFAULT=YES,AUTOSELECT=YES,URI=\"a.m3u8\"\n#EXT-X-STREAM-INF:BANDWIDTH=${a["BANDWIDTH"] ?: "3000000"}${a["CODECS"]?.let { ",CODECS=\"$it\"" } ?: ""}${a["RESOLUTION"]?.let { ",RESOLUTION=$it" } ?: ""},AUDIO=\"a\"\nv.m3u8\n"); save(j.rec) }
    }
    var other: Throwable? = null
    val second = sound?.let { s -> Thread({ try { track(c, j, s, "a") } catch (e: Throwable) { other = e; j.stop = true } }, "record sound").apply { start() } }
    try { track(c, j, url, "v") } finally { if (second != null) { j.stop = true; second.join(25000) } }
    other?.let { if (j.rec.bytes == 0L) throw it }
  }
  /** The first look: a channel can take a moment to wake up. */
  private fun text0(j: Job, url: String): Pair<String, URL> { for (k in 0..3) try { val c = open(j, url); try { val i = c.inputStream; val b = java.io.ByteArrayOutputStream(); val x = ByteArray(8192); while (b.size() < 2_000_000) { val n = i.read(x); if (n < 0) break; b.write(x, 0, n); if (b.size() in 8..9000 && !b.toString("UTF-8").trimStart('\uFEFF').startsWith("#EXTM3U")) break }; return b.toString("UTF-8") to c.url } finally { c.disconnect() } } catch (e: IOException) { if (k == 3 || j.stop) throw Stop("This channel isn't working right now. Try another."); Thread.sleep(1500) }; throw Stop("") }
  private fun more(j: Job, n: Long, secs: Double) = synchronized(j) { j.rec.info.put("bytes", j.rec.bytes + n); if (secs > 0) j.rec.info.put("seconds", j.rec.info.optDouble("seconds", 0.0) + secs) }
  private fun over(j: Job) = j.stop || System.currentTimeMillis() >= j.until

  /** One list of pieces, for as long as it goes on. */
  private fun track(c: Context, j: Job, url: String, p: String) {
    val out = File(j.rec.dir, "$p.m3u8"); var head = false; var last = -1L; var n = 0; var quiet = System.currentTimeMillis(); var key = "#EXT-X-KEY:METHOD=NONE"; var map = ""; var saved = 0L
    while (!over(j)) {
      val t0 = System.currentTimeMillis(); val (t, base) = try { text(j, url) } catch (e: IOException) { if (System.currentTimeMillis() - quiet > 180000) throw e; Thread.sleep(2000); continue }
      var seq = 0L; var span = 6.0; var secs = 0.0; var gap = false; var nowKey = ""; var nowMap = ""; var range = ""; var next = 0L; var end = false; val new = ArrayList<() -> Unit>(); var fresh = 0
      val total = t.lines().count { it.isNotBlank() && it[0] != '#' }; var at = 0
      for (raw in t.lines()) { val l = raw.trim(); when {
        l.isEmpty() -> {}
        l.startsWith("#EXT-X-TARGETDURATION:") -> span = l.substringAfter(':').trim().toDoubleOrNull() ?: 6.0
        l.startsWith("#EXT-X-MEDIA-SEQUENCE:") -> seq = l.substringAfter(':').trim().toLongOrNull() ?: 0
        l.startsWith("#EXTINF:") -> secs = l.substringAfter(':').substringBefore(',').trim().toDoubleOrNull() ?: span
        l.startsWith("#EXT-X-DISCONTINUITY") && !l.startsWith("#EXT-X-DISCONTINUITY-SEQUENCE") -> gap = true
        l.startsWith("#EXT-X-KEY:") -> nowKey = l
        l.startsWith("#EXT-X-MAP:") -> nowMap = l
        l.startsWith("#EXT-X-BYTERANGE:") -> { val (k, o) = l.substringAfter(':').split('@').let { it[0].toLong() to it.getOrNull(1)?.toLongOrNull() }; val from = o ?: next; range = "bytes=$from-${from + k - 1}"; next = from + k }
        l.startsWith("#EXT-X-ENDLIST") -> end = true
        l[0] == '#' -> {}
        else -> {
          val s = seq + at; at++
          // The first time only what's on right now, not the hours some channels keep.
          if ((if (last < 0) total - at < 3 else s > last) || last > s + 1000 /* the channel counts from the beginning again */) {
            val u = URL(base, l).toString(); val k = nowKey; val m = nowMap; val r = range; val d = secs; val jump = gap || last >= 0 && fresh == 0 && s != last + 1; fresh++
            new.add {
              val add = StringBuilder()
              if (!head) { add.append("#EXTM3U\n#EXT-X-VERSION:7\n#EXT-X-PLAYLIST-TYPE:EVENT\n#EXT-X-TARGETDURATION:${Math.ceil(maxOf(span, d)).toInt() + 2}\n#EXT-X-MEDIA-SEQUENCE:0\n") }
              if (jump && head) add.append("#EXT-X-DISCONTINUITY\n")
              val a = if (k.isEmpty()) emptyMap() else attrs(k); val way = a["METHOD"] ?: "NONE"
              val line = when (way) { "NONE" -> "#EXT-X-KEY:METHOD=NONE"; "AES-128" -> { val f = small(j, URL(base, a["URI"] ?: throw Stop(LOCKED)).toString(), "", "key"); "#EXT-X-KEY:METHOD=AES-128,URI=\"$f\",IV=${a["IV"] ?: "0x%032x".format(s)}" }; else -> throw Stop(LOCKED) }
              if (line != key) { add.append(line).append('\n'); key = line }
              if (m.isNotEmpty()) { val x = attrs(m); val b = x["BYTERANGE"]?.split('@')?.let { val from = it.getOrNull(1)?.toLong() ?: 0; "bytes=$from-${from + it[0].toLong() - 1}" } ?: ""; val f = "#EXT-X-MAP:URI=\"${small(j, URL(base, x["URI"]).toString(), b, "map")}\""; if (f != map) { add.append(f).append('\n'); map = f } }
              val f = "$p$n.${if (map.isNotEmpty()) "m4s" else "ts"}"; val size = fetch(j, u, f, r); n++
              add.append("#EXTINF:${"%.3f".format(java.util.Locale.US, d)},\n$f\n"); out.appendText(add.toString()); head = true
              more(j, size, if (p == "v") d else 0.0); last = s; quiet = System.currentTimeMillis()
            }
          }
          gap = false; range = ""
        } } }
      for (f in new) { if (over(j)) return; if (dir(c).usableSpace < KEEP) throw Stop("The TV's storage is full."); try { f() } catch (e: IOException) { if (System.currentTimeMillis() - quiet > 180000) throw e } }
      if (System.currentTimeMillis() - saved > 15000 && p == "v") { saved = System.currentTimeMillis(); synchronized(j) { save(j.rec) } }
      if (end) return
      if (new.isEmpty() && System.currentTimeMillis() - quiet > 180000) throw IOException("quiet")
      val rest = (if (new.isEmpty()) span / 2 else span * 0.8) * 1000 - (System.currentTimeMillis() - t0); val until = System.currentTimeMillis() + rest.toLong().coerceIn(500, 10000); while (!over(j) && System.currentTimeMillis() < until) Thread.sleep(200)
    }
  }
  private const val LOCKED = "This channel is protected and can't be recorded."
  /** A key or the beginning of the film pieces: fetched once each. */
  private fun small(j: Job, url: String, range: String, kind: String): String = synchronized(j.files) { j.files.getOrPut("$url $range") { "$kind${j.files.size}.bin".also { fetch(j, url, it, range) } } }
  /** A channel that's one endless stream. */
  private fun plain(c: Context, j: Job) {
    j.rec.info.put("file", "main.ts"); save(j.rec); val f = File(j.rec.dir, "main.ts"); val t0 = System.currentTimeMillis(); var fails = 0
    FileOutputStream(f, true).use { o -> val b = ByteArray(65536)
      while (!over(j)) try { val x = open(j, j.rec.info.optString("url")); if (x.contentType?.startsWith("text/") == true) throw Stop("This channel can't be recorded.")
        try { x.inputStream.use { i -> var k = 0; while (!over(j)) { val n = i.read(b); if (n < 0) break; o.write(b, 0, n); fails = 0; synchronized(j) { j.rec.info.put("bytes", j.rec.bytes + n).put("seconds", (System.currentTimeMillis() - t0) / 1000.0) }; if (k++ % 400 == 0) { if (dir(c).usableSpace < KEEP) throw Stop("The TV's storage is full."); save(j.rec) } } } } finally { x.disconnect() } } catch (e: IOException) { if (++fails > 40) throw e; Thread.sleep(2000) } }
  }

  // ------------------------------------------------------------- at a time of its own
  private fun planFile(c: Context) = File(c.filesDir, "recordings-plan.json")
  fun plan(c: Context): List<JSONObject> = try { JSONArray(planFile(c).readText()).objects().sortedBy { it.optLong("at") } } catch (_: Exception) { emptyList() }
  private fun put(c: Context, l: List<JSONObject>) { planFile(c).writeText(JSONArray(l).toString()); arm(c) }
  fun later(c: Context, row: JSONObject, at: Long, minutes: Int, high: Int, proxy: String) = synchronized(this) { put(c, plan(c) + JSONObject().put("id", Web.hex(4)).put("name", row.optString("name")).put("row", row).put("at", at).put("minutes", minutes).put("high", high).put("proxy", proxy)) }
  fun cancel(c: Context, id: String) = synchronized(this) { put(c, plan(c).filter { it.optString("id") != id }) }
  /** The TV wakes for the next one. */
  fun arm(c: Context) { val m = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager; val i = PendingIntent.getBroadcast(c, 0, Intent(c, RecAlarm::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE); val next = plan(c).firstOrNull()
    if (next == null) m.cancel(i) else try { m.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.optLong("at"), i) } catch (_: SecurityException) { m.set(AlarmManager.RTC_WAKEUP, next.optLong("at"), i) } }
  /** Those whose time has come. One the TV slept through is only started if there's still something left of it. */
  fun due(c: Context) = synchronized(this) { val now = System.currentTimeMillis(); val l = plan(c); val (go, wait) = l.partition { it.optLong("at") <= now + 1500 }; if (go.isNotEmpty()) { put(c, wait); for (x in go) { val left = x.optInt("minutes") - ((now - x.optLong("at")) / 60000).toInt(); if (left > 0) start(c, x.optJSONObject("row") ?: continue, left, x.optInt("high", 720), x.optString("proxy")) } } else arm(c) }
}

class RecAlarm : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) = Recs.due(c.applicationContext) }

/** Keeps the TV from closing YousufOS, or going to sleep, while something is being recorded. */
class RecService : Service() {
  private var wake: PowerManager.WakeLock? = null; private var wifi: WifiManager.WifiLock? = null
  override fun onBind(i: Intent?): IBinder? = null
  override fun onStartCommand(i: Intent?, flags: Int, id: Int): Int {
    if (Build.VERSION.SDK_INT >= 26) (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(NotificationChannel("rec", "Recording", NotificationManager.IMPORTANCE_LOW))
    val n = (if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, "rec") else @Suppress("DEPRECATION") Notification.Builder(this)).setSmallIcon(applicationInfo.icon).setContentTitle("YousufOS").setContentText(Recs.now().joinToString { it.name }).setOngoing(true).build()
    try { if (Build.VERSION.SDK_INT >= 29) startForeground(71, n, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC) else startForeground(71, n) } catch (_: Exception) { stopSelf(); return START_NOT_STICKY }
    if (wake == null) { wake = (getSystemService(POWER_SERVICE) as PowerManager).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "yousufos:rec").apply { setReferenceCounted(false); acquire(Recs.LONGEST * 60000L + 600000) }
      @Suppress("DEPRECATION") try { wifi = (applicationContext.getSystemService(WIFI_SERVICE) as WifiManager).createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "yousufos:rec").apply { setReferenceCounted(false); acquire() } } catch (_: Exception) {} }
    return START_NOT_STICKY
  }
  override fun onDestroy() { try { wake?.release() } catch (_: Exception) {}; try { wifi?.release() } catch (_: Exception) {}; super.onDestroy() }
  companion object {
    fun wake(c: Context) { val i = Intent(c, RecService::class.java); try { if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i) else c.startService(i) } catch (_: Exception) { /* it records all the same, as long as YousufOS is open */ } }
    /** (A moment later: a service that's stopped before it has begun counts as a crash.) */
    fun rest(c: Context) { Handler(Looper.getMainLooper()).postDelayed({ if (Recs.now().isEmpty()) try { c.stopService(Intent(c, RecService::class.java)) } catch (_: Exception) {} }, 4000) }
  }
}
