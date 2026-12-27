package com.nyxel.yousufos.nest

import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URL
import java.net.URLDecoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/** One request of a phone's browser. */
class Ask0(val method: String, url: String, val headers: Map<String, String>, private val input: InputStream, val from: InetAddress?) {
  val path = url.substringBefore('?'); private val q = url.substringAfter('?', "").split('&').filter { '=' in it }.associate { it.substringBefore('=') to try { URLDecoder.decode(it.substringAfter('='), "UTF-8") } catch (_: Exception) { "" } }
  fun query(k: String) = q[k] ?: ""
  var left = headers["content-length"]?.toLongOrNull() ?: 0L; private set
  /** The body, up to [most] bytes. */
  fun body(most: Int): ByteArray { if (left > most) throw TooBig(); val b = ByteArray(left.toInt()); var n = 0; while (n < b.size) { val k = input.read(b, n, b.size - n); if (k < 0) throw java.io.EOFException(); n += k; left -= k }; return b }
  /** The body straight into a file. */
  fun save(f: File, most: Long) { if (left > most) throw TooBig(); val b = ByteArray(65536); f.outputStream().use { o -> while (left > 0) { val k = input.read(b, 0, minOf(left, b.size.toLong()).toInt()); if (k < 0) throw java.io.EOFException(); o.write(b, 0, k); left -= k } } }
  class TooBig : Exception()
}
/** An answer: bytes, a stream of a known length, or something that goes on writing. */
class Reply(val code: Int, val type: String, val bytes: ByteArray? = null, val length: Long = -1, val stream: ((OutputStream) -> Unit)? = null, val more: List<Pair<String, String>> = emptyList()) {
  companion object {
    fun json(o: JSONObject, code: Int = if (o.has("error")) 400 else 200) = Reply(code, "application/json", o.toString().toByteArray())
    fun text(s: String, type: String, code: Int = 200) = Reply(code, type, s.toByteArray())
    fun none(code: Int) = Reply(code, "text/plain", ByteArray(0))
  }
}

/** A small web server for the phones at home. */
class Serve(val port: Int, most: Int = 160, private val lasting: (String) -> Boolean = { it.startsWith("/share/") || it.startsWith("/live/") }, private val answer: (Ask0) -> Reply) {
  private var socket: ServerSocket? = null
  private val pool = ThreadPoolExecutor(0, most, 20, TimeUnit.SECONDS, SynchronousQueue()) { r -> Thread(null, r, "serve", 384L shl 10).apply { isDaemon = true; priority = Thread.NORM_PRIORITY - 1 } }
  private val open = java.util.Collections.newSetFromMap(ConcurrentHashMap<Socket, Boolean>())
  val on get() = socket != null
  fun start(): Boolean { if (socket != null) return true
    val s = try { ServerSocket().apply { reuseAddress = true; bind(InetSocketAddress("0.0.0.0", port), 64) } } catch (_: Exception) { return false }; socket = s
    Thread({ while (socket === s) try { val c = s.accept(); try { pool.execute { serve(c) } } catch (_: Exception) { c.close() } } catch (_: Exception) { if (socket === s) Thread.sleep(200) } }, "serve").apply { isDaemon = true; start() }; return true }
  fun stop() { val s = socket; socket = null; try { s?.close() } catch (_: Exception) {}; open.forEach { try { it.close() } catch (_: Exception) {} } }
  private fun line(i: InputStream): String? { val b = StringBuilder(); while (true) { val c = i.read(); if (c < 0) return if (b.isEmpty()) null else b.toString(); if (c == 10) return b.toString().trimEnd('\r'); if (b.length > 16000) throw java.io.IOException("long"); b.append(c.toChar()) } }
  private fun serve(c: Socket) { open.add(c); try { c.use {
    c.tcpNoDelay = true; val i = BufferedInputStream(c.getInputStream(), 65536); val o = c.getOutputStream()
    while (socket != null) {
      c.soTimeout = 90000; val first = line(i)?.split(' ') ?: return; if (first.size < 2) return; val h = HashMap<String, String>(); while (true) { val l = line(i) ?: return; if (l.isEmpty()) break; if (h.size < 100) h[l.substringBefore(':').trim().lowercase()] = l.substringAfter(':', "").trim() }
      c.soTimeout = 60000; if (h["expect"]?.lowercase() == "100-continue") o.write("HTTP/1.1 100 Continue\r\n\r\n".toByteArray())
      val q = Ask0(first[0].uppercase(), first[1], h, i, c.inetAddress); var keep = h["connection"]?.lowercase() != "close" && first.getOrNull(2) != "HTTP/1.0" && lasting(q.path) // (iPads send on a connection that was closed while someone typed their name, and give up: a new one each time.)
      val r = try { answer(q) } catch (_: Ask0.TooBig) { Reply.json(JSONObject().put("error", "Too big."), 413) } catch (e: java.io.IOException) { return } catch (e: Exception) { Reply.json(JSONObject().put("error", e.message ?: "$e"), 500) }
      // (What wasn't read of a body: gone with the connection.)
      if (q.left > 0) { if (q.left > 1 shl 20) keep = false else try { q.body(1 shl 20) } catch (_: Exception) { keep = false } }
      val n = r.bytes?.size?.toLong() ?: r.length; if (n < 0) keep = false
      val head = StringBuilder("HTTP/1.1 ${r.code} ${NAMES[r.code] ?: "OK"}\r\nContent-Type: ${r.type}\r\nCache-Control: no-store\r\nX-Content-Type-Options: nosniff\r\nReferrer-Policy: no-referrer\r\nX-Frame-Options: DENY\r\n"); if (n >= 0) head.append("Content-Length: $n\r\n"); for ((k, v) in r.more) head.append("$k: $v\r\n"); head.append(if (keep) "Connection: keep-alive\r\n\r\n" else "Connection: close\r\n\r\n")
      if (r.bytes != null && r.bytes.size < 32768) o.write(head.toString().toByteArray() + (if (q.method == "HEAD") ByteArray(0) else r.bytes)) else { o.write(head.toString().toByteArray()); if (q.method != "HEAD") { if (r.bytes != null) o.write(r.bytes) else { if (n < 0) c.soTimeout = 0; r.stream?.invoke(o) } } }
      o.flush(); if (!keep) return
    }
  } } catch (_: Exception) {} finally { open.remove(c) } }
  companion object {
    private val NAMES = mapOf(200 to "OK", 206 to "Partial Content", 304 to "Not Modified", 400 to "Bad Request", 401 to "Unauthorized", 403 to "Forbidden", 404 to "Not Found", 413 to "Payload Too Large", 416 to "Range Not Satisfiable", 429 to "Too Many Requests", 500 to "Internal Server Error", 502 to "Bad Gateway")
    /** Every address this TV has at home, the best first: never the one of a VPN or of a direct link to another device. */
    fun addresses(): List<String> = try {
      val way = try { java.net.DatagramSocket().use { it.connect(InetSocketAddress("8.8.8.8", 80)); it.localAddress.hostAddress } } catch (_: Exception) { null }
      java.net.NetworkInterface.getNetworkInterfaces().asSequence().filter { try { it.isUp && !it.isLoopback && !it.isPointToPoint } catch (_: Exception) { false } && NOT.none { n -> it.name.startsWith(n) } }
        .flatMap { i -> i.inetAddresses.asSequence().filter { it is java.net.Inet4Address && !it.isLoopbackAddress && !it.isLinkLocalAddress }.map { i.name to it.hostAddress!! } }
        .sortedBy { (n, a) -> if (a == way) 0 else if (n.startsWith("eth")) 1 else if (n.startsWith("wlan")) 2 else 3 }.map { it.second }.distinct().toList()
    } catch (_: Exception) { emptyList() }
    private val NOT = listOf("tun", "tap", "ppp", "wg", "p2p", "rmnet", "dummy", "docker", "ipsec")
    /** This TV's address at home. */
    fun address(): String? = addresses().firstOrNull() ?: try { java.net.DatagramSocket().use { it.connect(InetSocketAddress("8.8.8.8", 80)); it.localAddress.hostAddress?.takeIf { a -> a != "0.0.0.0" && ':' !in a } } } catch (_: Exception) { null } ?: try { java.net.NetworkInterface.getNetworkInterfaces().asSequence().flatMap { it.inetAddresses.asSequence() }.firstOrNull { it.isSiteLocalAddress }?.hostAddress } catch (_: Exception) { null }
  }
}

/** Files from a phone, which play while they're still on their way; and Live TV passed on to a phone. */
class Share(private val dir: File, private val port: Int) {
  private val lock = Object()
  class File0(val id: String, val f: File, val name: String, val size: Long, val batch: String) { val have = BooleanArray(((size + CHUNK - 1) / CHUNK).toInt()); val given = LongArray(have.size); var left = have.size; var want = 0; var gone = false; var seen = System.currentTimeMillis()
    /** The next piece the phone should send: from where the player reads, then the rest. */
    fun next(): Int { val now = System.currentTimeMillis(); for (k in have.indices) { val i = (want + k) % have.size; if (!have[i] && now - given[i] > 20000) { given[i] = now; return i } }; return -1 } }
  private val all = HashMap<String, File0>()
  var arrived: (String) -> Unit = {}
  init { dir.deleteRecursively() }
  private fun err(s: String) = JSONObject().put("error", s); private fun n(i: Int): Any = if (i < 0) JSONObject.NULL else i
  fun start(name: String, size: Long, batch: String): JSONObject = synchronized(lock) {
    if (size <= 0) return err("That file is empty."); if (size > 200L shl 30) return err("That file is too big."); dir.mkdirs(); all.values.filter { it.batch != batch }.forEach { drop(it) }
    val free = dir.usableSpace; if (free < size + minOf(400L shl 20, free / 2)) return err("The TV doesn't have room: it's ${size shr 20} MB and ${free shr 20} MB are free.")
    val id = Web.hex(16); val safe = name.substringAfterLast('/').substringAfterLast('\\').replace(Regex("[^\\p{L}\\p{N}._ -]"), "_").trim().takeLast(100).ifEmpty { "file" }; val f = File(dir, "${id.take(8)}-$safe"); try { RandomAccessFile(f, "rw").use { it.setLength(size) } } catch (e: Exception) { return err("The TV couldn't save it: ${e.message}") }
    val x = File0(id, f, safe, size, batch); all[id] = x; JSONObject().put("id", id).put("chunk", CHUNK).put("next", n(x.next())) }
  fun next(id: String): JSONObject = synchronized(lock) { val x = all[id] ?: return err("stopped"); x.seen = System.currentTimeMillis(); JSONObject().put("next", n(x.next())).put("left", x.left) }
  fun piece(id: String, i: Int, b: ByteArray): JSONObject { val x = synchronized(lock) { all[id] } ?: return err("stopped"); if (i !in x.have.indices || b.size.toLong() != minOf(CHUNK.toLong(), x.size - i.toLong() * CHUNK)) return err("wrong piece")
    try { RandomAccessFile(x.f, "rw").use { it.seek(i.toLong() * CHUNK); it.write(b) } } catch (e: Exception) { return err("The TV couldn't save it: ${e.message}") }
    val last: Boolean; val r = synchronized(lock) { last = !x.have[i] && x.left == 1; if (!x.have[i]) { x.have[i] = true; x.left-- }; x.seen = System.currentTimeMillis(); lock.notifyAll(); JSONObject().put("next", n(x.next())).put("left", x.left).put("last", last) }; if (last) arrived(id); return r }
  private fun drop(x: File0) { all.remove(x.id); x.gone = true; x.f.delete(); lock.notifyAll() }
  fun stop(id: String) = synchronized(lock) { all[id]?.let { drop(it) }; Unit }
  fun get(id: String): File0? = synchronized(lock) { all[id] }
  fun url(x: File0) = "http://127.0.0.1:$port/share/${x.id}/${Web.code(x.name)}"
  /** Only the TV's own player gets it. */
  fun serve(q: Ask0, id: String): Reply { val x = get(id); if (x == null || q.from?.isLoopbackAddress != true) return Reply.none(404); val r = q.headers["range"]?.removePrefix("bytes=")?.substringBefore(',')
    var from = 0L; var to = x.size; if (r != null) { val s = r.substringBefore('-').trim().toLongOrNull(); val e = r.substringAfter('-', "").trim().toLongOrNull(); if (s != null) { from = s; if (e != null) to = minOf(e + 1, x.size) } else if (e != null) from = maxOf(0, x.size - e) else return Reply.none(416); if (from >= to) return Reply.none(416) }
    return Reply(if (r != null) 206 else 200, mime(x.name), length = to - from, stream = { o -> pass(x, from, to, o) }, more = listOf("Accept-Ranges" to "bytes") + if (r != null) listOf("Content-Range" to "bytes $from-${to - 1}/${x.size}") else emptyList()) }
  private fun pass(x: File0, from: Long, to: Long, o: OutputStream) { RandomAccessFile(x.f, "r").use { f -> var at = from; val b = ByteArray(65536); while (at < to) { val i = (at / CHUNK).toInt()
    synchronized(lock) { if (!x.have[i]) x.want = i; while (!x.have[i]) { if (x.gone || System.currentTimeMillis() - x.seen > 45000) throw java.io.IOException("the phone stopped sending"); lock.wait(5000) } }
    f.seek(at); val k = f.read(b, 0, minOf(b.size.toLong(), to - at, (i + 1L) * CHUNK - at).toInt()); if (k <= 0) return; o.write(b, 0, k); at += k } } }
  private fun mime(n: String) = when (n.substringAfterLast('.').lowercase()) { "mp4", "m4v" -> "video/mp4"; "mov" -> "video/quicktime"; "mkv" -> "video/x-matroska"; "webm" -> "video/webm"; "mp3" -> "audio/mpeg"; "m4a" -> "audio/mp4"; else -> "application/octet-stream" }

  // ------------------------------------------------------------- Live TV on a phone: it only gets links made here for it
  private class Live0(val who: String, val name: String, val headers: List<Pair<String, String>>) { val links = LinkedHashMap<Long, String>(); val ids = HashMap<String, Long>(); var last = 0L; var used = System.currentTimeMillis()
    fun link(u: String): Long = ids[u] ?: run { last++; ids[u] = last; links[last] = u; if (links.size > 6000) { val old = last - 3000; links.keys.removeAll { it in 100..old }; ids.values.removeAll { it in 100..old } }; last } }
  private val lives = HashMap<String, Live0>()
  fun live(who: String, name: String, url: String, headers: List<Pair<String, String>>): JSONObject = synchronized(lives) { if (!url.startsWith("http://") && !url.startsWith("https://")) return err("This channel can't be played on a phone."); lives.values.removeAll { System.currentTimeMillis() - it.used > 60000 || it.who == who }; if (lives.size >= 8) return err("Eight phones are watching already."); val k = Web.hex(16); lives[k] = Live0(who, name, headers).apply { links[0] = url; ids[url] = 0 }; JSONObject().put("link", "/live/$k/0/live.m3u8") }
  fun liveStop(who: String) = synchronized(lives) { lives.values.removeAll { it.who == who }; Unit }
  /** Who is watching what on their phone. */
  fun watching() = org.json.JSONArray(synchronized(lives) { lives.values.filter { System.currentTimeMillis() - it.used < 60000 }.map { JSONObject().put("id", it.who).put("name", it.name) } })
  fun liveServe(q: Ask0): Reply { val p = q.path.removePrefix("/live/").split('/'); val key = p[0]; val n = p.getOrNull(1)?.toLongOrNull(); val (url, x) = synchronized(lives) { val x = lives[key]; x?.used = System.currentTimeMillis(); (x?.links?.get(n ?: -1)) to x }; if (url == null || x == null) return Reply.none(404)
    var u = URL(url); for (hop in 0..5) { val c = u.openConnection() as java.net.HttpURLConnection; try { c.connectTimeout = 10000; c.readTimeout = 20000; c.instanceFollowRedirects = false; c.setRequestProperty("User-Agent", "Mozilla/5.0"); for ((k, v) in x.headers) c.setRequestProperty(k, v); q.headers["range"]?.let { c.setRequestProperty("Range", it) }
      val s = c.responseCode; if (s in 300..399 && c.getHeaderField("Location") != null) { u = URL(u, c.getHeaderField("Location")); continue }
      val o = java.io.ByteArrayOutputStream(); (if (s < 400) c.inputStream else c.errorStream)?.use { i -> val b = ByteArray(65536); while (true) { val k = i.read(b); if (k < 0) break; o.write(b, 0, k); if (o.size() > 48 shl 20) return Reply.none(502) } }; val b = o.toByteArray(); val head = String(b, 0, minOf(b.size, 10), Charsets.UTF_8).trimStart('\uFEFF')
      if (head.startsWith("#EXTM3U")) return Reply.text(synchronized(lives) { rewrite(b.decodeToString().trimStart('\uFEFF'), u) { l, list -> "/live/$key/${x.link(l)}/x.${if (list) "m3u8" else ext(l)}" } }, "application/vnd.apple.mpegurl", s)
      return Reply(s, c.contentType ?: "application/octet-stream", b, more = c.getHeaderField("Content-Range")?.let { listOf("Content-Range" to it) } ?: emptyList()) } catch (_: Exception) { return Reply.none(502) } finally { c.disconnect() } }
    return Reply.none(502) }
  private fun ext(u: String) = u.substringBefore('?').substringBefore('#').substringAfterLast('/').substringAfterLast('.', "").lowercase().let { if (it.length in 2..4 && it.all { c -> c in 'a'..'z' || c in '0'..'9' }) it else "ts" }
  companion object {
    const val CHUNK = 1024 * 1024
    /** A playlist with every link replaced by one of ours. */
    fun rewrite(text: String, base: URL, link: (String, Boolean) -> String): String { val out = StringBuilder(); var next = false; fun abs(u: String) = try { URL(base, u.trim()).toString() } catch (_: Exception) { "" }
      for (raw in text.lines()) { val l = raw.trim(); if (l.isEmpty()) continue; if (l[0] == '#') { next = l.startsWith("#EXT-X-STREAM-INF"); val list = l.startsWith("#EXT-X-MEDIA:") || l.startsWith("#EXT-X-I-FRAME"); val a = l.indexOf("URI=\""); val e = if (a < 0) -1 else l.indexOf('"', a + 5); val u = if (e > 0) l.substring(a + 5, e) else ""; out.append(if (u.isEmpty() || u.startsWith("data:") || u.startsWith("skd:")) l else l.substring(0, a + 5) + link(abs(u), list) + l.substring(e)) } else { out.append(link(abs(l), next)); next = false }; out.append('\n') }; return out.toString() }
  }
}
