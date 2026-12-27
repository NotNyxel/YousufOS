package com.nyxel.yousufos.nest

import android.content.Context
import com.nyxel.yousufos.Bridge
import com.nyxel.yousufos.JsApi
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.Date

/** One request; the answer whatever it is: (status, text). Status 0: nothing could be reached. */
object Web {
  fun ask(method: String, url: String, headers: List<Pair<String, String>> = emptyList(), body: ByteArray? = null, wait: Int = 20000): Pair<Int, String> = try {
    val c = URL(url).openConnection() as HttpURLConnection; c.requestMethod = method; c.connectTimeout = minOf(wait, 10000); c.readTimeout = wait
    for ((k, v) in headers) c.setRequestProperty(k, v)
    if (body != null) { c.doOutput = true; c.setFixedLengthStreamingMode(body.size); c.outputStream.use { it.write(body) } }
    val s = c.responseCode; val t = (if (s >= 400) c.errorStream else c.inputStream)?.use { it.readBytes().decodeToString() } ?: ""; c.disconnect(); s to t
  } catch (e: Exception) { 0 to (e.message ?: "$e") }
  fun hex(n: Int): String { val b = ByteArray(n); java.security.SecureRandom().nextBytes(b); return b.joinToString("") { "%02x".format(it) } }
  fun code(s: String): String = URLEncoder.encode(s, "UTF-8").replace("+", "%20")
}

/** Notifications on phones, through ntfy. */
object Ntfy {
  private fun base(o: Store) = o.str("notify.server").ifEmpty { "https://ntfy.sh" }.trimEnd('/')
  fun topic(): String = "yousufos-" + Web.hex(9).take(14)
  /** Not on the drawing thread. */
  fun post(o: Store, title: String, text: String, tags: String = "", urgent: Boolean = false, click: String = ""): Boolean {
    val topic = o.str("notify.topic"); if (topic.isEmpty()) return false
    val plain = title.all { it in ' '..'~' }; val h = arrayListOf("Priority" to if (urgent) "urgent" else "high"); if (plain && title.isNotEmpty()) h.add("Title" to title); if (tags.isNotEmpty()) h.add("Tags" to tags); if (click.isNotEmpty()) h.add("Click" to click)
    return Web.ask("POST", "${base(o)}/${Web.code(topic)}", h, (if (plain) text else "$title\n$text").toByteArray(), 10000).first in 200..299
  }
  fun seenUrl(o: Store) = "${base(o)}/${Web.code("${o.str("notify.topic")}-seen")}"
}

/** Direct messages through the family's own Discord bot; its token stays on the TV. */
object Discord {
  private const val API = "https://discord.com/api/v10"; private const val AGENT = "DiscordBot (https://github.com/NotNyxel/YousufOS, 4.5)"
  class Answer(val status: Int, val data: Any?) { val ok get() = status in 200..299; val obj get() = data as? JSONObject ?: JSONObject() }
  fun token(v: String): String { val s = v.trim().replace(Regex("^Bot\\s+", RegexOption.IGNORE_CASE), ""); return if (Regex("[\\w-]{20,40}\\.[\\w-]{4,10}\\.[\\w-]{25,60}").matches(s)) s else "" }
  /** A webhook's address, or "" when it isn't one: nothing else is ever posted to. */
  fun hook(v: String): String { val s = v.trim(); return if (Regex("https://(?:(?:ptb|canary)\\.)?discord(?:app)?\\.com/api/webhooks/\\d+/[\\w-]+").matches(s)) s else "" }
  private fun api(token: String, method: String, path: String, body: JSONObject? = null): Answer { val (s, t) = Web.ask(method, API + path, listOf("Authorization" to "Bot $token", "User-Agent" to AGENT, "Content-Type" to "application/json"), body?.toString()?.toByteArray()); return Answer(s, try { org.json.JSONTokener(t).nextValue() } catch (_: Exception) { null }) }
  private fun why(r: Answer): String = when { r.status == 401 -> "Discord doesn't know this token. Copy it again: Bot → Reset Token."; r.obj.optInt("code") == 50007 || r.obj.optInt("code") == 50278 -> "Discord won't let the bot message you yet. Add it to a server you're in, and allow direct messages from that server."
    r.status == 429 -> "Discord says that was too many messages. Try again in a minute."; r.status == 0 -> "The TV couldn't reach Discord. Check its internet connection."; else -> "Discord refused (${r.status}${r.obj.optString("message").let { if (it.isEmpty()) "" else ": ${it.take(80)}" }})." }
  /** Whose bot is it? {bot: {token, app, name, user, userName}} or {error}. */
  fun read(raw: String): JSONObject {
    val k = token(raw); if (k.isEmpty()) return JSONObject().put("error", "That isn't a bot token. It's the long text under Bot → Reset Token.")
    val r = api(k, "GET", "/oauth2/applications/@me"); if (!r.ok) return JSONObject().put("error", why(r))
    val team = r.obj.optJSONObject("team"); val owner = r.obj.optJSONObject("owner"); val user = team?.optString("owner_user_id")?.ifEmpty { null } ?: owner?.optString("id") ?: ""; val id = r.obj.optString("id")
    if (id.toLongOrNull() == null || user.toLongOrNull() == null) return JSONObject().put("error", "Discord didn't say whose bot this is.")
    val who = if (team != null) team.optJSONArray("members")?.objects()?.mapNotNull { it.optJSONObject("user") }?.firstOrNull { it.optString("id") == user } else owner
    return JSONObject().put("bot", JSONObject().put("token", k).put("app", id).put("name", r.obj.optString("name").take(60)).put("user", user).put("userName", (who?.optString("global_name")?.takeIf { it.isNotEmpty() && it != "null" } ?: who?.optString("username") ?: "").take(60)))
  }
  fun invite(bot: JSONObject) = "https://discord.com/oauth2/authorize?client_id=${bot.optString("app")}&scope=bot&permissions=0"
  /** {ok, channel, message} or {error}; with a film when there is one. */
  fun dm(bot: JSONObject, body: JSONObject, clip: File? = null): JSONObject {
    val k = bot.optString("token"); val ch = api(k, "POST", "/users/@me/channels", JSONObject().put("recipient_id", bot.optString("user"))); if (!ch.ok) return JSONObject().put("error", why(ch))
    val c = ch.obj.optString("id"); val m = body.put("allowed_mentions", JSONObject().put("parse", JSONArray()))
    if (clip != null) film("$API/channels/$c/messages", listOf("Authorization" to "Bot $k", "User-Agent" to AGENT), m, clip).let { if (it.first in 200..299) return JSONObject().put("ok", true).put("channel", c).put("message", JSONObject(it.second).optString("id")) }
    val r = api(k, "POST", "/channels/$c/messages", m); return if (r.ok) JSONObject().put("ok", true).put("channel", c).put("message", r.obj.optString("id")) else JSONObject().put("error", why(r))
  }
  fun film(url: String, headers: List<Pair<String, String>>, message: JSONObject, clip: File): Pair<Int, String> {
    val e = "yousufos${Web.hex(12)}"; val b = java.io.ByteArrayOutputStream()
    b.write("--$e\r\nContent-Disposition: form-data; name=\"payload_json\"\r\nContent-Type: application/json\r\n\r\n$message\r\n--$e\r\nContent-Disposition: form-data; name=\"files[0]\"; filename=\"bug.mp4\"\r\nContent-Type: video/mp4\r\n\r\n".toByteArray()); b.write(clip.readBytes()); b.write("\r\n--$e--\r\n".toByteArray())
    return Web.ask("POST", url, headers + ("Content-Type" to "multipart/form-data; boundary=$e"), b.toByteArray(), 90000)
  }
  /** Did they write back or react? null, or their words ("" for a reaction). */
  fun answer(bot: JSONObject, channel: String, message: String): String? {
    val r = api(bot.optString("token"), "GET", "/channels/$channel/messages?limit=20&after=${message.toLong() - 1}"); val l = (r.data as? JSONArray)?.objects() ?: return null
    l.filter { it.optJSONObject("author")?.optString("id") == bot.optString("user") }.maxByOrNull { it.optString("id").toLongOrNull() ?: 0 }?.let { return it.optString("content").trim().take(200) }
    return if ((l.firstOrNull { it.optString("id") == message }?.optJSONArray("reactions")?.length() ?: 0) > 0) "" else null
  }
}

/** "Report a bug": what's wrong, the last 30 seconds of the screen and the details needed to fix it. */
class Reports(private val a: App) {
  private val o get() = a.o; private val dir = File(a.tv.ctx().cacheDir, "reports")
  private val steps = ArrayDeque<Pair<Long, String>>()
  private fun clean(s: String) = s.replace(Regex("\\b(https?|wss?|rtsp)://\\S+", RegexOption.IGNORE_CASE), "[link]").replace(Regex("\\b\\d{1,3}(\\.\\d{1,3}){3}\\b"), "[address]").take(160)
  fun step(s: String) { val x = clean(s); if (x.isEmpty() || steps.lastOrNull()?.second == x) return; steps.addLast(System.currentTimeMillis() to x); if (steps.size > 30) steps.removeFirst() }
  /** Someone starts a report: what came before it is set aside. */
  fun freeze(): JSONObject { val c = try { JSONObject(a.tv.clipFreeze().ifEmpty { "{}" }) } catch (_: Throwable) { JSONObject() }; val f = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US); return c.put("steps", JSONArray(steps.toList().takeLast(12).map { "${f.format(Date(it.first))} ${it.second}" })) }
  fun drop() = try { a.tv.clipDrop() } catch (_: Throwable) {}

  fun list(): List<JSONObject> = dir.listFiles { f -> f.name.endsWith(".json") }?.mapNotNull { try { JSONObject(it.readText()) } catch (_: Exception) { null } }?.sortedByDescending { it.optLong("at") } ?: emptyList()
  private fun good(id: String) = Regex("[0-9a-f]{16}").matches(id)
  fun clip(id: String): File? = if (good(id)) File(dir, "$id.mp4").takeIf { it.exists() } else null
  fun delete(id: String) { if (good(id)) { File(dir, "$id.json").delete(); File(dir, "$id.mp4").delete() } }
  private fun add(r: JSONObject, clip: File?): String { dir.mkdirs(); val id = Web.hex(8); val m = clip != null && clip.renameTo(File(dir, "$id.mp4")); File(dir, "$id.json").writeText(r.put("id", id).put("clip", m).toString()); list().drop(10).forEach { delete(it.optString("id")) }; return id }

  private fun details(where: String, before: JSONObject): List<Pair<String, String>> {
    val tv = try { JSONObject(a.tv.info()) } catch (_: Throwable) { JSONObject() }; val hang = try { JSONObject(a.tv.lastHang()) } catch (_: Throwable) { null }; val trail = o.obj("trail"); val speed = o.obj("speed").optJSONObject(a.version); val now = System.currentTimeMillis()
    return listOf("YousufOS" to a.version, "Device" to listOf(tv.optString("model"), "Android ${tv.optString("release")}").joinToString(" · "), "Screen" to where + if (o.on("simple.active")) " (Simple mode)" else "", "Layout" to o.str("layout").ifEmpty { "classic" }, "Falcon Mode" to "Kotlin",
      "Last channel" to o.str("iptv.lastWatched.name"), "Stopped responding" to if (hang != null && now - hang.optLong("at") < 3 * 86400000L) "${Date(hang.optLong("at"))} · ${hang.optString("what")} ${hang.optString("where")}\n${hang.optString("text").take(1500)}" else "",
      "Last steps before it stopped" to if (now - trail.optLong("at") < 7 * 86400000L) trail.optString("text").takeLast(900) else "", "Speed test" to (speed?.let { "${it.optInt("fps")} fps, longest pause ${it.optInt("slow")} ms, press ${it.optInt("step")} ms, worst ${it.optInt("worst")} ms" } ?: ""),
      "Free memory" to try { "${a.tv.freeMemory()} MB" } catch (_: Throwable) { "" }, "Buttons pressed" to (before.optJSONArray("keys")?.strings()?.takeLast(15)?.joinToString("\n") ?: ""), "What happened before" to (before.optJSONArray("steps")?.strings()?.joinToString("\n") ?: "")).filter { it.second.isNotBlank() }
  }
  /** Sends it everywhere that's set up, and keeps it on the TV. Not on the drawing thread. film: waits for the clip's file. */
  fun send(problem: String, where: String, before: JSONObject, by: String, film: () -> File?): JSONObject {
    val t = o.words; val who = by.ifEmpty { o.str("help.name").trim() }; val text = if (who.isEmpty()) t(problem) else "$who: ${t(problem)}"; val info = details(where, before); val since = System.currentTimeMillis() / 1000 - 2
    val f = try { film() } catch (_: Throwable) { null }
    val id = try { add(JSONObject().put("at", System.currentTimeMillis()).put("problem", t(problem)).put("by", who).put("info", JSONArray(info.map { JSONArray(listOf(it.first, it.second)) })), f) } catch (_: Exception) { "" }; val clip = if (id.isEmpty()) null else clip(id)
    val long = setOf("Speed test", "Buttons pressed", "What happened before"); val embed = JSONObject().put("color", 0xe8a33a).put("timestamp", java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", java.util.Locale.US).apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }.format(Date())).put("fields", JSONArray(info.map { (n, v) -> JSONObject().put("name", n).put("value", v.takeLast(1000)).put("inline", n !in long) }))
    val out = JSONObject().put("since", since).put("saved", id.isNotEmpty()).put("clip", clip != null)
    val bot = o.get("help.bot") as? JSONObject; if (bot != null && bot.optString("token").isNotEmpty()) { val r = Discord.dm(bot, JSONObject().put("content", "🐞 **${text.replace(Regex("[*_~`|\\\\]"), "")}**\n${t("Write back here and it shows on the TV.")}").put("embeds", JSONArray().put(embed)), clip); if (r.optBoolean("ok")) out.put("dm", r).put("sent", true) else out.put("error", r.optString("error")) }
    val hook = Discord.hook(o.str("help.discord")); if (hook.isNotEmpty()) { val m = JSONObject().put("username", "YousufOS").put("content", "@everyone 🐞").put("embeds", JSONArray().put(JSONObject(embed.toString()).put("title", text.take(250)))).put("allowed_mentions", JSONObject().put("parse", JSONArray(listOf("everyone"))))
      val ok = clip != null && Discord.film(hook, emptyList(), m, clip).first in 200..299 || Web.ask("POST", hook, listOf("Content-Type" to "application/json"), m.toString().toByteArray()).first in 200..299; if (ok) out.put("sent", true) }
    if (o.str("notify.topic").isNotEmpty() && Ntfy.post(o, "", "$text\n${t("Tap to show them that you saw this.")}", "lady_beetle", true, "${Ntfy.seenUrl(o)}/trigger?message=seen")) out.put("ntfy", true).put("sent", true)
    return out
  }
  /** Has anyone seen it? null, or what they wrote back ("" when they only tapped or reacted). */
  fun answer(sent: JSONObject): String? {
    val bot = o.get("help.bot") as? JSONObject; val dm = sent.optJSONObject("dm")
    if (bot != null && dm != null) try { Discord.answer(bot, dm.optString("channel"), dm.optString("message"))?.let { return it } } catch (_: Exception) {}
    if (sent.optBoolean("ntfy")) { val (s, t) = Web.ask("GET", "${Ntfy.seenUrl(o)}/json?poll=1&since=${sent.optLong("since")}"); if (s in 200..299 && "\"event\":\"message\"" in t) return "" }
    return null
  }
  /** On, with ntfy ready to use, whether or not other notifications are on. */
  fun enable(on: Boolean) { if (on && o.str("notify.topic").isEmpty()) o.set("notify.topic", Ntfy.topic()); o.set("help.call", on) }
}

/** New versions from GitHub, and what's in them. */
class Updates(private val a: App) {
  class Release(val version: String, val notes: String, val url: String, val name: String, val sums: String)
  class Version(val version: String, val date: String, val groups: List<Pair<String, List<String>>>)
  /** "" | checking | none | available | download | install | failed */
  var phase = ""; private set; var latest = ""; private set; var release: Release? = null; private set; var news: List<Version>? = null; private set
  var done = 0L; private set; var total = 0L; private set; var began = 0L; private set; var error = ""; private set; var code = ""; private set
  /** The last one downloaded, for "Install another way". */
  var file = ""; private set
  var changed: () -> Unit = {}
  private val ui = android.os.Handler(android.os.Looper.getMainLooper()); private val o get() = a.o
  private fun say(f: () -> Unit) { ui.post { f(); changed() } }
  private val repo get() = Regex("^([\\w.-]+)/([\\w.-]+)").find(o.str("updates.repo").trim().replace(Regex("^(https?://)?(www\\.)?github\\.com/", RegexOption.IGNORE_CASE), "").removeSuffix(".git"))?.value ?: "NotNyxel/YousufOS"
  private val token get() = o.str("updates.token").replace(Regex("[\\s\"'`]"), "")
  private fun gh(accept: String) = listOf("Accept" to accept, "User-Agent" to "YousufOS") + if (token.isEmpty()) emptyList() else listOf("Authorization" to "Bearer $token")
  val busy get() = phase == "checking" || phase == "download" || phase == "install"
  fun failed(error: String, code: String) { phase = "failed"; this.error = error; this.code = code; changed() }

  private fun find(): Release {
    val r = repo; val (s, t) = Web.ask("GET", "https://api.github.com/repos/$r/releases/latest", gh("application/vnd.github+json"))
    when (s) { in 200..299 -> {}; 0 -> throw Exception("Couldn't reach GitHub. Check the internet connection."); 401 -> throw Exception("GitHub says the token is wrong or expired. Make a new one and save it again."); 403 -> throw Exception("GitHub refused the token for $r. It needs Contents: Read-only on that repository.")
      404 -> throw Exception(if (token.isEmpty()) "$r is private: save a GitHub token to check for updates." else "The token can't see $r. When making it, choose that repository under Repository access and give it Contents: Read-only."); else -> throw Exception("GitHub answered $s") }
    val j = JSONObject(t); val l = j.optJSONArray("assets")?.objects() ?: emptyList(); val apk = l.firstOrNull { it.optString("name").lowercase().endsWith(".apk") }
    return Release(j.optString("tag_name").trimStart('v'), j.optString("body"), apk?.optString("url") ?: "", apk?.optString("name") ?: "", l.firstOrNull { it.optString("name").equals("SHA256SUMS", true) || it.optString("name").endsWith(".sha256") }?.optString("url") ?: "")
  }
  fun look(then: (Release?) -> Unit = {}) {
    if (busy) return
    phase = "checking"; error = ""; code = ""; changed()
    a.work { val r = try { Result.success(find()) } catch (e: Exception) { Result.failure(e) }; val q = r.getOrNull(); val fresh = q != null && newer(q.version, a.version) && q.url.isNotEmpty(); loadNews(if (fresh) q!!.version else a.version, if (fresh) q!!.notes else "");
      { done = 0; total = 0; if (q == null) { phase = "failed"; error = r.exceptionOrNull()?.message ?: "" } else { phase = if (fresh) "available" else "none"; latest = q.version; release = q }; changed(); then(if (fresh) q else null) } }
  }
  private fun loadNews(latest: String, notes: String) {
    var all = try { news(Net.get("https://raw.githubusercontent.com/$repo/main/CHANGELOG.md")) } catch (_: Exception) { emptyList() }
    if (all.isEmpty() && notes.isNotEmpty()) all = news("## $latest\n$notes")
    val fresh = all.filter { newer(it.version, a.version) && !newer(it.version, latest) }; say { news = fresh.ifEmpty { all.filter { !newer(it.version, a.version) }.take(3) } }
  }
  /** Downloads and installs; free(): waits until nothing is playing. */
  fun start(r: Release = release!!, free: () -> Unit = {}) {
    if (phase == "download" || phase == "install") return
    phase = "download"; release = r; latest = r.version; done = 0; total = 0; began = System.currentTimeMillis(); error = ""; code = ""; changed()
    Thread({ try { val p = fetch(r); file = p.path; free(); say { phase = "install" }; Thread.sleep(300); val x = a.tv.installApk(p.path); if (x.isNotEmpty()) say { failed(x, if (x == "permission") "permission" else "failed"); a.updateHelp(if (x == "permission") "permission" else "failed", x) } } catch (e: Exception) { say { failed(e.message ?: "$e", "failed"); a.updateHelp("failed", e.message ?: "$e") } } }, "update").start()
  }
  private fun fetch(r: Release): File {
    val dir = File(a.tv.ctx().cacheDir, "updates").apply { mkdirs() }; val name = r.name.replace(Regex("[^\\w.-]"), "_"); val out = File(dir, name); val part = File(dir, "$name.part"); dir.listFiles()?.forEach { if (it != part) it.delete() }
    val want = if (r.sums.isEmpty()) "" else { val (s, t) = text(r.sums); if (s !in 200..299) throw Exception("The release has no checksum for this file."); t.lines().firstOrNull { it.trimEnd().endsWith(r.name) }?.trim()?.split(Regex("\\s+"))?.firstOrNull()?.lowercase() ?: throw Exception("The release has no checksum for this file.") }
    var fails = 0; var why = ""; var told = 0L
    // However long it takes: only silence ends it, and it carries on from where it stopped.
    while (true) {
      if (fails >= 8) throw Exception(why.ifEmpty { "The download stopped." }); if (fails > 0) Thread.sleep(minOf(15, 2 * fails) * 1000L)
      val have = part.length()
      try {
        val c = open(r.url, have); val s = c.responseCode
        if (s == 416) { if (c.getHeaderField("Content-Range")?.substringAfterLast('/')?.toLongOrNull() == have) break; part.delete(); fails++; continue }
        if (s !in 200..299) throw Exception("GitHub answered $s")
        val more = s == 206; val all = c.contentLengthLong + if (more) have else 0; var n = if (more) have else 0L; say { done = n; total = all }
        c.inputStream.use { i -> java.io.FileOutputStream(part, more).use { f -> val b = ByteArray(65536); while (true) { val k = i.read(b); if (k < 0) break; f.write(b, 0, k); n += k; fails = 0; val at = System.currentTimeMillis(); if (at - told > 250) { told = at; say { done = n } } } } }
        if (all <= 0 || n >= all) { say { done = n; total = maxOf(all, n) }; break }; fails++
      } catch (e: java.io.IOException) { why = e.message ?: "$e"; fails++ }
    }
    if (want.isNotEmpty()) { val d = MessageDigest.getInstance("SHA-256"); part.inputStream().use { i -> val b = ByteArray(65536); while (true) { val k = i.read(b); if (k < 0) break; d.update(b, 0, k) } }; if (d.digest().joinToString("") { "%02x".format(it) } != want) { part.delete(); throw Exception("The download is damaged (checksum doesn't match). Nothing was installed.") } }
    if (!part.renameTo(out)) throw Exception("rename"); return out
  }
  /** GitHub sends a file from elsewhere: there without the token. */
  private fun open(url: String, from: Long): HttpURLConnection {
    var u = URL(url); for (i in 0..5) { val c = u.openConnection() as HttpURLConnection; c.connectTimeout = 20000; c.readTimeout = 30000; c.instanceFollowRedirects = false; for ((k, v) in gh("application/octet-stream")) if (k != "Authorization" || u.host == "api.github.com") c.setRequestProperty(k, v); c.setRequestProperty("Accept-Encoding", "identity"); if (from > 0) c.setRequestProperty("Range", "bytes=$from-"); if (c.responseCode in 300..399) { u = URL(u, c.getHeaderField("Location")); c.disconnect(); continue }; return c }
    throw java.io.IOException("redirect")
  }
  private fun text(url: String): Pair<Int, String> { val c = open(url, 0); return c.responseCode to c.inputStream.use { it.readBytes().decodeToString() } }

  companion object {
    fun newer(a: String, b: String): Boolean { val x = a.split('.', '-').map { it.toIntOrNull() ?: 0 }; val y = b.split('.', '-').map { it.toIntOrNull() ?: 0 }; for (i in 0..2) { val p = x.getOrElse(i) { 0 }; val q = y.getOrElse(i) { 0 }; if (p != q) return p > q }; return false }
    private fun plain(s: String) = s.replace(Regex("\\*\\*(.+?)\\*\\*"), "$1").replace(Regex("\\*(.+?)\\*"), "$1").replace(Regex("`(.+?)`"), "$1").replace(Regex("\\[(.+?)]\\(.+?\\)"), "$1").trim()
    fun news(text: String): List<Version> {
      class G(val title: String, val items: ArrayList<String> = ArrayList()); class V(val v: String, val d: String, val g: ArrayList<G> = ArrayList())
      val out = ArrayList<V>(); var g: G? = null
      for (l in text.lines()) { val h = Regex("^## \\[?v?(\\d+\\.\\d+\\.\\d+)]?(?:\\s*[·-]\\s*(.+))?").find(l)
        if (h != null) { out.add(V(h.groupValues[1], h.groupValues[2])); g = null } else if (out.isEmpty() || l.startsWith("---")) g = null
        else if (Regex("^\\*\\*[^*]+\\*\\*\\s*$").matches(l)) g = G(plain(l)).also { out.last().g.add(it) }
        else if (l.startsWith("- ") || l.startsWith("* ")) { if (g == null) g = G("").also { out.last().g.add(it) }; g.items.add(plain(l.substring(2))) }
        else if (Regex("^\\s{2,}\\S").containsMatchIn(l) && g != null && g.items.isNotEmpty()) g.items[g.items.size - 1] += " ${plain(l)}" }
      return out.map { v -> Version(v.v, v.d, v.g.map { it.title to it.items }) }
    }
  }
}
