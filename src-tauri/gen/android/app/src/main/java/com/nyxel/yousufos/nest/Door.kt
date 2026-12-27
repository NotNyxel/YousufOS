package com.nyxel.yousufos.nest

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.OutputStream

/** Someone in the games: on a phone, or one of the TV's own ([bot]). */
data class Who(val id: String, val name: String, val face: String, val color: Int, val watch: Boolean = false, val here: Boolean = true, val looks: Boolean = false, val bot: Boolean = false, val team: Int = -1, val tint: Int = 0, val points: Int = 0)

/**
 * The door the phones come in through while the games are open: a small web server
 * of its own (port 8687) that knows nothing but the game, so visitors can play
 * without being paired with the TV. A phone joins with the four numbers on the TV
 * (they're in the square code) and gets a key. It passes on what the TV wants on
 * each phone and what the players press; [heard] is told on the drawing thread.
 */
class Door(private val ctx: Context, private val heard: (String, String, Any?) -> Unit) {
  private class Phone(var id: String, val key: String, var name: String, var face: String, var color: Int, val device: String, var watch: Boolean) {
    var seen = now(); var looks = 0L; var last = 0L; var waiting = 0; var left = 40f; var filled = now() }
  private val lock = Object(); private val phones = ArrayList<Phone>(); private var version = 1L; private var shared = "{\"view\":\"lobby\"}"; private var each: Map<String, String> = emptyMap(); private var wrong = ArrayList<Long>(); private var away = ArrayList<Pair<String, Long>>()
  private var picture: ByteArray? = null; private var pictures = 0L
  // What moves right now: the newest frame, and everything drawn since the round began.
  private val live = Object(); private var round = 0L; private var frame = ""; private var frames = 0L; private val log = ArrayList<String>(); private var open = 0
  private val ui = android.os.Handler(android.os.Looper.getMainLooper()); private var server: Serve? = null; @Volatile private var ends = false
  var code = ""; private set
  /** A phone has got as far as asking for the page. */
  @Volatile var knocked = false; private set

  /** On a thread of its own: the old one can still be on its way out. */
  fun open(): Boolean { code = numbers(); ends = false; val s = Serve(PORT, 420, { it == "/game/state" || it == "/game/input" || it == "/game/screen" }, ::answer); for (i in 0..15) { if (s.start()) { if (ends) { s.stop(); return false }; server = s; return true }; Thread.sleep(150) }; return false }
  fun close() { ends = true; val s = server; server = null; push("{\"view\":\"closed\"}", emptyMap()); synchronized(live) { live.notifyAll() }
    // A moment for the phones to hear that it's over.
    Thread { Thread.sleep(700); s?.stop(); synchronized(lock) { phones.clear() } }.start() }
  fun push(s: String, e: Map<String, String>) = synchronized(lock) { shared = s; each = e; version++; lock.notifyAll() }
  fun players(): List<Who> = synchronized(lock) { val t = now(); phones.map { Who(it.id, it.name, it.face, it.color, it.watch, it.waiting > 0 || t - it.seen < 5000, it.looks > 0 && t - it.looks < 24000) } }
  private fun with(f: () -> Unit) = synchronized(lock) { f(); version++; lock.notifyAll() }
  fun role(id: String, watch: Boolean) = with { phones.firstOrNull { it.id == id }?.watch = watch }
  /** Someone looking on takes a player's place: the seat, colour and points stay, the person changes. */
  fun swap(player: String, watcher: String) = with { val a = phones.indexOfFirst { it.id == player && !it.watch }; val b = phones.indexOfFirst { it.id == watcher && it.watch }
    if (a >= 0 && b >= 0) { val p = phones[a]; val q = phones[b]; val id = p.id; val c = p.color; p.id = q.id; p.color = q.color; q.id = id; q.color = c; p.watch = true; q.watch = false; phones[a] = q; phones[b] = p } }
  fun remove(id: String) = with { val i = phones.indexOfFirst { it.id == id }; if (i >= 0) away.add(phones.removeAt(i).device to now()) }
  /** What the TV shows, for those looking on. */
  fun screen(jpeg: ByteArray) = synchronized(lock) { if (!jpeg.contentEquals(picture)) { picture = jpeg; pictures++; lock.notifyAll() } }
  fun noScreen() = synchronized(lock) { picture = null; pictures++ }
  fun frame(s: String) = synchronized(live) { frame = s; frames++; live.notifyAll() }
  fun log(s: String) = synchronized(live) { if (log.size < 20000) log.add(s); live.notifyAll() }
  fun reset() = synchronized(live) { round++; log.clear(); frame = ""; frames++; live.notifyAll() }

  private fun tell(id: String, type: String, data: Any?) { ui.post { if (!ends) heard(id, type, data) } }
  private fun json(vararg kv: Pair<String, Any?>, code: Int = 200) = Reply.json(JSONObject().also { for ((k, v) in kv) it.put(k, v ?: JSONObject.NULL) }, code)
  private fun bad(code: Int, why: String) = json("error" to why, code = code)
  private fun tidy(s: String, most: Int): String { val q = s.filter { !it.isISOControl() }.split(Regex("\\s+")).filter { it.isNotEmpty() }.joinToString(" "); val n = q.codePointCount(0, q.length); return if (n <= most) q else q.substring(0, q.offsetByCodePoints(0, most)) }
  private val files = HashMap<String, Reply>()
  private fun file(path: String): Reply? = synchronized(files) { files[path] ?: run {
    fun read(vararg l: String) = l.map { n -> ctx.assets.open(n).use { it.readBytes() } }.reduce { a, b -> a + "\n".toByteArray() + b }
    when (path) { "/" -> Reply(200, "text/html; charset=utf-8", read("play/index.html")); "/play.js" -> Reply(200, "text/javascript; charset=utf-8", read("play/ink.js", "play/live.js", "play/screen.js", "play/play.js")); "/play.css" -> Reply(200, "text/css; charset=utf-8", read("play/dice.css", "play/play.css"))
      "/latin.ttf" -> Reply(200, "font/ttf", read("fonts/manrope.ttf")); "/arabic.ttf" -> Reply(200, "font/ttf", read("fonts/kufi.ttf")); "/icon.png" -> Reply(200, "image/png", read("phone/icon.png")); else -> null }?.also { files[path] = it } } }

  private fun answer(q: Ask0): Reply {
    file(q.path)?.let { if (q.from?.isLoopbackAddress != true) knocked = true; return it }
    // A header other websites can't send: only our own page gets further.
    val key = q.headers["x-key"] ?: return Reply.none(404); val post = q.method == "POST"
    val args = try { JSONObject(q.body(32 * 1024).decodeToString()) } catch (e: Ask0.TooBig) { throw e } catch (_: Exception) { JSONObject() }
    fun mine() = phones.firstOrNull { it.key == key }
    when (q.path) {
      "/game/time" -> return json("now" to System.currentTimeMillis())
      "/game/join" -> if (post) return join(args)
      "/game/live" -> { synchronized(lock) { mine() } ?: return bad(401, "gone"); return Reply(200, "application/x-ndjson", stream = { stream(it, key) }) }
      "/game/screen" -> { val from = q.query("v").toLongOrNull() ?: 0; synchronized(lock) { val until = now() + 20000
        while (true) { val p = mine() ?: return bad(401, "gone"); p.looks = now(); p.seen = now(); val left = until - now(); if ((picture != null && pictures != from) || left <= 0) break; lock.wait(left) }
        val b = picture ?: return json("v" to 0, "html" to ""); return Reply(200, "image/jpeg", b, more = listOf("X-V" to "$pictures")) } }
      // Waits up to 20 seconds for something newer than what the phone shows.
      "/game/state" -> { val from = q.query("v").toLongOrNull() ?: 0; synchronized(lock) { val p = mine() ?: return bad(401, "gone"); if (p.waiting > 3) return bad(429, "wait"); p.waiting++; val until = now() + 20000
        try { while (version == from) { val left = until - now(); if (left <= 0) break; lock.wait(left) } } finally { p.waiting--; p.seen = now() }
        // Who this phone is can change: it may have taken someone's place.
        val b = StringBuilder("{\"v\":$version,\"now\":${System.currentTimeMillis()},\"s\":").append(shared); if (p in phones) b.append(",\"last\":${p.last},\"you\":{\"id\":\"${p.id}\",\"color\":${p.color},\"watch\":${p.watch}},\"me\":").append(each[p.id] ?: "null"); return Reply(200, "application/json", b.append('}').toString().toByteArray()) } }
      // Presses in a numbered row: {n: number of the first, list: [{type, data}]}. The phone sends them again until they're
      // confirmed, so none is lost on the way, and the numbers make sure none counts twice.
      "/game/input" -> if (post) synchronized(lock) { val p = mine() ?: return bad(401, "gone"); val t = now(); p.seen = t; p.left = minOf(40f, p.left + (t - p.filled) / 1000f * 25); p.filled = t; val first = args.optLong("n"); val l = args.optJSONArray("list") ?: JSONArray(); var gone = false
        for (k in 0 until minOf(l.length(), 60)) { val n = first + k; if (n <= p.last) continue; if (p.left < 1) break; p.left -= 1; p.last = n; val e = l.optJSONObject(k) ?: continue; val type = tidy(e.optString("type"), 12); if (type == "leave") gone = true
          // Those looking on can't play: only raise a hand or send a little picture.
          if (p.watch && type != "leave" && type != "hand" && type != "wow") continue
          if (type.isNotEmpty() && type != "join" && type != "back") tell(p.id, type, e.opt("data").takeIf { it != JSONObject.NULL }) }
        if (gone) phones.remove(p); return json("last" to p.last, "now" to System.currentTimeMillis()) }
    }
    return Reply.none(404)
  }
  private fun join(x: JSONObject): Reply {
    synchronized(lock) { val t = now(); wrong.removeAll { t - it > 60000 }; if (wrong.size >= 12) return bad(429, "wait"); if (x.optString("code").trim() != code) wrong.add(t) else {
      val name = tidy(x.optString("name"), 14); val face = tidy(x.optString("face"), 4); if (name.isEmpty()) return bad(400, "name"); val device = tidy(x.optString("device"), 40); val watch = x.optBoolean("watch")
      away.removeAll { t - it.second > 180000 }; if (device.isNotEmpty() && away.any { it.first == device }) return bad(403, "away")
      // The same phone again (Join tapped twice, the answer lost on the way): the same player. Not by name: two guests can both be called Mohammed.
      phones.firstOrNull { device.isNotEmpty() && it.device == device }?.let { p -> p.name = name; p.face = face; p.seen = t; tell(p.id, "back", null); return json("id" to p.id, "key" to p.key, "color" to p.color, "watch" to p.watch, "last" to p.last, "now" to System.currentTimeMillis()) }
      // Full: someone who left makes room.
      if (phones.size >= MOST) { val i = phones.indexOfFirst { it.waiting == 0 && t - it.seen > 20000 }; if (i < 0) return bad(409, "full"); phones.removeAt(i) }
      val color = (0 until COLORS).firstOrNull { c -> phones.none { it.color == c } } ?: (phones.size % COLORS); val p = Phone(Web.hex(4), Web.hex(16), name, face, color, device, watch); phones.add(p); tell(p.id, "join", null)
      return json("id" to p.id, "key" to p.key, "color" to color, "watch" to watch, "last" to 0, "now" to System.currentTimeMillis()) } }
    Thread.sleep(500); return bad(403, "code")
  }
  /** Keeps writing to one phone until it's gone. */
  private fun stream(o: OutputStream, key: String) {
    synchronized(live) { if (open >= MOST + 20) return; open++ }
    try {
      // (Some browsers hold back the first bit of an answer: something to fill it.)
      var out = StringBuilder(" ".repeat(2048)).append('\n'); var r = -1L; var f = 0L; var at = 0
      while (true) { o.write(out.toString().toByteArray()); o.flush(); out = StringBuilder()
        synchronized(live) { if (round == r && frames == f && log.size == at) live.wait(4000)
          if (round != r) { r = round; at = 0; out.append("N\n") }; while (at < log.size) out.append('L').append(log[at++]).append('\n'); if (frames != f) { f = frames; if (frame.isNotEmpty()) out.append('F').append(frame).append('\n') } }
        if (out.isEmpty()) out.append('\n')
        // Is it still one of ours?
        if (ends || synchronized(lock) { phones.none { it.key == key } }) return }
    } catch (_: java.io.IOException) {} finally { synchronized(live) { open-- } }
  }
  companion object {
    const val PORT = 8687; const val MOST = 120; const val COLORS = 16
    private fun now() = android.os.SystemClock.elapsedRealtime()
    // The same numbers all evening: closing the games and opening them again doesn't send everyone back to the code.
    private var kept = ""; private var keptAt = 0L
    private fun numbers(): String { val t = now(); if (kept.isEmpty() || t - keptAt > 4 * 3600000L) kept = "${1000 + java.security.SecureRandom().nextInt(9000)}"; keptAt = t; return kept }
  }
}
