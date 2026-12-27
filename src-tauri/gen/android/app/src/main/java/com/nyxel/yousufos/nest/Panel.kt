package com.nyxel.yousufos.nest

import android.graphics.Bitmap
import com.nyxel.yousufos.Bridge
import com.nyxel.yousufos.Pip
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Calendar
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * The phone panel: a web page a phone at home opens to use the remote, change
 * channels, send files, keep the family board and change settings. Off until
 * it's switched on; a phone pairs once with the PIN on the TV.
 */
class Panel(private val a: App, private val host: Host) {
  private val o get() = a.o; private val ctx = a.tv.ctx(); val share = Share(File(ctx.cacheDir, "shared"), PORT); private val server = Serve(PORT, answer = ::serve); private val tries = ArrayList<Long>()
  /** On or off, as the settings say. */
  fun set() { if (o.on("admin.enabled") && o.str("admin.pin").isNotEmpty()) { if (!server.on) Thread { server.start() }.start() } else if (server.on) server.stop() }
  fun close() = server.stop()
  fun info(): JSONObject = JSONObject().put("running", server.on).put("port", PORT).put("addresses", JSONArray(Serve.addresses()))
  private val devices get() = o.arr("admin.devices").objects()
  private fun person(who: String): JSONObject? = devices.firstOrNull { it.optString("token").take(10) == who }
  fun name(who: String) = person(who)?.optString("name") ?: ""
  private fun basic(who: String) = person(who).let { it == null || it.optString("role") == "basic" }
  private fun change(who: String, f: JSONObject.() -> Unit) = o.set("admin.devices", JSONArray(devices.map { if (it.optString("token").take(10) == who) JSONObject(it.toString()).apply(f) else it }))
  private fun file(n: String) = try { ctx.assets.open("phone/$n").use { it.readBytes() } } catch (_: Exception) { ByteArray(0) }
  private fun err(s: String) = JSONObject().put("error", s); private val fine get() = JSONObject().put("ok", true)

  // ------------------------------------------------------------- requests
  private fun serve(q: Ask0): Reply {
    when (q.path) {
      "/", "/index.html" -> return Reply(200, "text/html; charset=utf-8", file("index.html")); "/hls.js" -> return Reply(200, "text/javascript; charset=utf-8", file("hls.js")); "/ar.js" -> return Reply.text("window.YOS_AR=${file("ar.json").decodeToString()};", "text/javascript; charset=utf-8")
      "/app.js" -> return Reply(200, "text/javascript; charset=utf-8", file("app.js")); "/style.css" -> return Reply(200, "text/css; charset=utf-8", file("style.css")); "/manifest.json" -> return Reply(200, "application/manifest+json", file("manifest.json")); "/icon.png" -> return Reply(200, "image/png", file("icon.png")) }
    if (q.path.startsWith("/share/")) return share.serve(q, q.path.split('/').getOrElse(2) { "" }); if (q.path.startsWith("/live/")) return share.liveServe(q); if (!q.path.startsWith("/api/")) return Reply.text("Not found", "text/plain", 404)
    val token = q.headers["x-token"] ?: ""; val dev = if (token.isEmpty()) null else devices.firstOrNull { java.security.MessageDigest.isEqual(it.optString("token").toByteArray(), token.toByteArray()) }; val who = token.take(10)
    if (q.path == "/api/upload" && dev != null && dev.optString("role") != "basic") return upload(q)
    val body = q.body(if (dev != null) 4 shl 20 else 65536); val x = try { JSONObject(body.decodeToString()) } catch (_: Exception) { JSONObject() }
    if (q.path == "/api/pair" && q.method == "POST") return pair(x)
    // A ring from Home Assistant, a script or any device on the network: it has the key.
    if (q.path == "/api/doorbell") { val key = q.query("key").ifEmpty { x.optString("key") }; if (key.isNotEmpty() && key == o.str("cameras.doorbell.key")) { val cam = q.query("camera").ifEmpty { x.optString("camera") }; a.sync { a.brain.ring(cam.ifEmpty { null }) } }; return Reply.json(fine) }
    if (dev == null) return Reply.json(err("Not paired."), 401)
    if (dev.optString("role") == "basic" && q.path !in setOf("/api/call", "/api/key", "/api/text", "/api/here", "/api/people") && !q.path.startsWith("/api/share/")) return Reply.json(err(NO), 403)
    return when ("${q.method} ${q.path}") {
      "GET /api/status" -> Reply.json(status())
      "POST /api/key" -> Reply.json(if (key(x.optString("key"))) fine else err("unknown key ${x.optString("key")}"))
      "POST /api/text" -> { Bridge.emit("remote-text", JSONObject.quote(x.optString("text"))); Reply.json(fine) }
      "POST /api/power" -> { if (x.optString("action") == "restart-app") a.sync { a.web("reload", null) {} }; Reply.json(fine) }
      "GET /api/files" -> Reply.json(JSONObject().put("files", JSONArray(if (q.query("kind") != "recordings") emptyList() else Recs.list(ctx).filter { !Recs.running(it.id) }.map { JSONObject().put("name", "${it.name}.ts").put("rel", "${it.name} · ${it.seconds / 60} min").put("path", it.id).put("size", it.bytes).put("modified", it.started / 1000) }))); "POST /api/files/delete" -> { Recs.delete(ctx, x.optString("path")); Reply.json(fine) }; "GET /api/monitor" -> Reply.json(JSONObject()); "GET /api/log" -> Reply.json(JSONObject().put("lines", a.reports.freeze().optJSONArray("steps") ?: JSONArray()))
      "POST /api/share/start" -> Reply.json(share.start(x.optString("name").ifEmpty { "file" }, x.optLong("size"), x.optString("batch"))); "POST /api/share/next" -> Reply.json(share.next(x.optString("id"))); "POST /api/share/piece" -> Reply.json(share.piece(q.query("id"), q.query("i").toIntOrNull() ?: -1, body)); "POST /api/share/stop" -> { share.stop(x.optString("id")); Reply.json(fine) }
      "POST /api/here" -> { val r = act("panel.here", x, who); val u = r.optString("url"); if (u.isEmpty()) Reply.json(r) else { val h = r.optJSONObject("headers") ?: JSONObject(); val l = share.live(who, r.optString("name"), u, h.keys().asSequence().map { it to h.optString(it) }.toList()); if (l.has("error")) Reply.json(l) else Reply.json(l.put("name", r.optString("name")).put("id", r.optString("id")).put("swapped", r.optBoolean("swapped"))) } }
      "DELETE /api/here" -> { share.liveStop(who); Reply.json(fine) }
      "GET /api/reports" -> Reply.json(JSONObject().put("reports", JSONArray(a.reports.list()))); "GET /api/reports/clip" -> a.reports.clip(q.query("id"))?.let { Reply(200, "video/mp4", it.readBytes()) } ?: Reply.none(404); "POST /api/reports/delete" -> { a.reports.delete(x.optString("id")); Reply.json(fine) }
      "GET /api/people" -> Reply.json(act("people.list", JSONObject(), who).put("watching", share.watching()))
      "GET /api/snapshot" -> snaps[q.query("id")]?.let { b -> java.io.ByteArrayOutputStream().also { s -> b.compress(Bitmap.CompressFormat.JPEG, 80, s) }.toByteArray().let { Reply(200, "image/jpeg", it) } } ?: Reply.none(404)
      "POST /api/call" -> { val r = act(x.optString("action"), x.optJSONObject("args") ?: JSONObject(), who); Reply.json(r) }
      else -> Reply.json(err("unknown request"))
    }
  }
  private val snaps = java.util.concurrent.ConcurrentHashMap<String, Bitmap>()
  private fun pair(x: JSONObject): Reply {
    synchronized(tries) { val now = System.currentTimeMillis(); tries.removeAll { now - it > 60000 }; if (tries.size >= 6) return Reply.json(err("Too many tries. Wait a minute."), 429); if (o.str("admin.pin").isEmpty() || x.optString("pin").trim() != o.str("admin.pin")) { tries.add(now); null } else Unit } ?: run { Thread.sleep(800); return Reply.json(err("Wrong PIN."), 403) }
    val token = Web.hex(24); val name = x.optString("name").ifEmpty { "Phone" }.take(40)
    // The first phone can do everything; the others until one that can allows them more.
    a.sync { val l = devices; o.set("admin.devices", JSONArray(l + JSONObject().put("token", token).put("name", name).put("added", System.currentTimeMillis()).put("role", if (l.isEmpty()) "full" else "basic").put("favs", JSONArray(o.arr("iptv.favorites").objects().filter { !it.optBoolean("web") })))); a.say(a.t("{name} is now paired", "name" to name)) }
    return Reply.json(JSONObject().put("token", token)) }
  private fun upload(q: Ask0): Reply { val kind = q.query("kind"); val f = File(File(ctx.cacheDir, "updates").apply { mkdirs() }, if (kind == "update") "phone.apk" else "upload.bin"); q.save(f, 400L shl 20)
    when (kind) { "update" -> { a.sync { a.say(a.t("Installing the update…")) }; Thread { val r = a.tv.installApk(f.path); if (r.isNotEmpty()) a.sync { a.updateHelp(if (r == "permission") "permission" else "failed", r) } }.start() }; "backup" -> { val s = Backups.read(f.readText()); f.delete(); a.sync { host.restore(s); a.say(a.t("Settings restored from the backup")) } } }; return Reply.json(fine) }
  private fun key(k: String): Boolean { if (k !in KEYS && !(k.length == 1 && k[0].isDigit())) return false; when (k) { "volup" -> a.tv.volume(1); "voldown" -> a.tv.volume(-1); "mute" -> a.tv.mute(true); "home" -> a.sync { a.tv.toFront(); host.home() }; else -> a.tv.key(k) }; return true }
  private fun status(): JSONObject { val mem = try { File("/proc/meminfo").readLines().associate { it.substringBefore(':') to (it.substringAfter(':').trim().substringBefore(' ').toLongOrNull() ?: 0) * 1024 } } catch (_: Exception) { emptyMap() }
    return JSONObject().put("version", a.version).put("host", android.os.Build.MODEL).put("platform", "android").put("addresses", JSONArray(Serve.addresses())).put("cpu", JSONObject.NULL).put("memory", JSONObject().put("total", mem["MemTotal"] ?: 0).put("available", mem["MemAvailable"] ?: 0)).put("uptime", android.os.SystemClock.elapsedRealtime() / 1000).put("disk", JSONObject().put("total", ctx.filesDir.totalSpace).put("free", ctx.filesDir.usableSpace)).put("screen", a.tv.front()).put("volume", a.tv.volume(0)).put("launcher", act("status", JSONObject(), "")) }

  // ------------------------------------------------------------- what's on now
  /** The film that's playing: where it is, as the player told last. */
  private var film: JSONObject? = null; private var filmAt = 0L
  fun heard(name: String, json: String) { when (name) { "media-progress" -> { film = JSONObject(json); filmAt = System.currentTimeMillis() }; "media-closed", "player-closed" -> { film = null; sent.forEach { share.stop(it) }; sent = emptyList() } } }
  private var sent = emptyList<String>()
  private fun media(): JSONObject? = film?.takeIf { it.optDouble("duration", 0.0) > 0 && Bridge.player != null }?.let { JSONObject().put("pos", it.optDouble("pos") + if (it.optBoolean("paused")) 0.0 else (System.currentTimeMillis() - filmAt) / 1000.0).put("duration", it.optDouble("duration")).put("paused", it.optBoolean("paused")) }
  fun programmes(ids: List<Long>): Map<Long, com.nyxel.yousufos.Epg.Info> { if (ids.isEmpty()) return emptyMap(); val l = CountDownLatch(1); com.nyxel.yousufos.Epg.load(ctx, ids) { l.countDown() }; l.await(1500, TimeUnit.MILLISECONDS); return ids.mapNotNull { i -> com.nyxel.yousufos.Epg.get(i)?.let { i to it } }.toMap() }

  // ------------------------------------------------------------- what a phone may ask for
  private fun words(v: Any?, most: Int = 200) = (if (v == null || v == JSONObject.NULL) "" else "$v").trim().take(most)
  private fun lang(code: String): Words = if (code == "ar" || code == "en") (if (code == a.t.lang) a.t else other.getOrPut(code) { Words(ctx, code, o.list("languages")) }) else a.t
  private val other = java.util.concurrent.ConcurrentHashMap<String, Words>()
  private fun <T> now(f: () -> T): T = a.sync(f)
  private fun front(f: () -> Unit) = now { a.tv.toFront(); f() }
  /** Called from the server's threads, or while asking the TV. */
  fun act(name: String, x: JSONObject, who: String): JSONObject = try { if (who.isNotEmpty() && name !in EVERYONE && basic(who)) err(NO) else does(name, x, who) ?: fine } catch (e: Exception) { err(e.message ?: "$e") }
  private fun me(who: String) = JSONObject().put("id", who).put("name", name(who)).put("color", person(who)?.optString("color") ?: "").put("basic", basic(who))
  private fun list(k: String) = o.obj("board").optJSONArray(k)?.objects() ?: emptyList()
  private fun put(k: String, l: List<JSONObject>) = now { o.set("board.$k", JSONArray(l)) }
  private fun id() = System.currentTimeMillis().toString(36) + (0..1295).random().toString(36)
  private fun mine(who: String): List<JSONObject> = person(who)?.optJSONArray("favs")?.objects() ?: o.arr("iptv.favorites").objects().filter { !it.optBoolean("web") }
  private fun find(id: String): JSONObject? = host.live.findUrl(id) ?: (devices.flatMap { it.optJSONArray("favs")?.objects() ?: emptyList() } + o.arr("iptv.favorites").objects()).firstOrNull { it.optString("url") == id }
  private fun kept(c: JSONObject) = JSONObject().put("name", c.optString("name")).put("url", c.optString("url")).apply { for (k in listOf("ua", "ref", "number")) if (c.optString(k).isNotEmpty()) put(k, c.optString(k)); c.optJSONObject("tuner")?.let { put("tuner", it) } }
  private fun watch(c: JSONObject) = now { host.lose { true }; Bridge.tuner?.takeIf { !c.optString("url").startsWith("tv:") }?.finish(); a.channel(c) }

  private fun does(name: String, x: JSONObject, who: String): JSONObject? {
    val t = a.t
    when (name) {
      "status" -> return now { a.brain.where().put("pip", Pip.running).put("share", a.sheets.firstNotNullOfOrNull { (it as? Shared)?.state() } ?: JSONObject.NULL).put("media", media() ?: JSONObject.NULL).put("channel", if (Bridge.tuner != null || Bridge.player != null) o.str("iptv.lastWatched.url") else JSONObject.NULL).put("kids", Kids.on(o)).put("kidsLocked", a.brain.lock.ifEmpty { null } ?: JSONObject.NULL).put("sleep", a.brain.sleepSays ?: JSONObject.NULL) }
      "apps" -> return JSONObject().put("apps", JSONArray(a.apps.filter { !it.hidden }.map { p -> JSONObject().put("id", p.id).put("name", p.name).put("bg", p.bg.ifEmpty { "#2b2b2f" }) }))
      "openApp" -> { val p = a.apps.firstOrNull { it.id == x.optString("id") } ?: return err("No such app"); now { a.tv.toFront(); a.brain.launch(p) } }
      "cast" -> return cast(x.optString("url").trim())
      "channels" -> return JSONObject().put("channels", JSONArray((if (x.optString("q").isEmpty()) o.arr("iptv.favorites").objects() else host.live.look(x.optString("q"), 60)).take(60).map { JSONObject().put("id", it.optString("url")).put("name", it.optString("name")).put("group", it.optString("group")) }))
      "playChannel", "panel.watch" -> watch(find(x.optString("id")) ?: return err("Channel not found"))
      "pip" -> { val c = find(x.optString("id")) ?: return err("Channel not found"); val r = a.tv.pipStart(JSONObject().put("url", c.optString("url")).put("title", c.optString("name")).put("corner", o.str("pip.corner").ifEmpty { "br" }).put("size", o.int("pip.size", 480)).put("muted", o.on("pip.muted")).put("userAgent", c.optString("ua")).put("headers", JSONObject()).put("proxy", "").toString()); if (r == "overlay") return err("Allow YousufOS to display over other apps, then try again.") }
      "pipStop" -> a.tv.pipStop(); "schedule" -> return JSONObject().put("items", JSONArray(Recs.plan(ctx).map { JSONObject().put("id", it.optString("id")).put("name", it.optString("name")).put("at", it.optLong("at")).put("minutes", it.optInt("minutes")) }))
      "jobs" -> return JSONObject().put("jobs", JSONArray(Recs.now().map { JSONObject().put("id", it.id).put("kind", "record").put("name", it.name).put("started", it.started / 1000).put("done", it.bytes).put("total", 0).put("state", "running") }))
      "record" -> { val at = Regex("(\\d{1,2}):(\\d{2})").find(x.optString("at"))?.let { m -> Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, m.groupValues[1].toInt()); set(Calendar.MINUTE, m.groupValues[2].toInt()); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0); if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_MONTH, 1) }.timeInMillis } ?: 0L
        val c = find(x.optString("id")) ?: return err("Channel not found"); val bad = now { host.live.record(c.optString("url"), x.optInt("minutes", 60).coerceIn(1, Recs.LONGEST), at) }; if (bad.isNotEmpty()) return err(bad) }
      "unschedule" -> Recs.cancel(ctx, x.optString("id")); "jobStop" -> Recs.stop(x.optString("id")); "playFile" -> { val ok = now { a.tv.toFront(); host.lose { true }; host.live.play(x.optString("path")) }; if (!ok) return err("Not possible") }
      "settings.get" -> { val l = lang(x.optString("lang")); return JSONObject().put("groups", JSONArray(now { schema(a, l) })) }
      "settings.set" -> return setting(x.optString("key"), x.opt("value"))
      "backup.export" -> return JSONObject().put("backup", Backups.make(o, a.version)).put("name", Backups.name()); "backup.save" -> return JSONObject().put("where", Backups.save(ctx, o, a.version))
      "update.check", "update.install" -> { val l = CountDownLatch(1); now { a.updates.look { l.countDown() } }; l.await(18, TimeUnit.SECONDS); val u = a.updates; if (name == "update.check") return JSONObject().put("current", a.version).put("latest", u.latest).put("available", u.phase == "available").put("notes", u.release?.notes ?: "").put("problem", u.error.ifEmpty { null } ?: JSONObject.NULL); if (u.phase != "available") return err(u.error.ifEmpty { "No update available." }); now { a.say(t("Downloading the update…")); u.start() } }
      "admin.devices" -> return JSONObject().put("devices", JSONArray(devices.map { JSONObject().put("id", it.optString("token").take(10)).put("name", it.optString("name")).put("added", it.optLong("added")).put("current", it.optString("token").take(10) == who) }))
      "admin.forget" -> now { o.set("admin.devices", JSONArray(devices.filter { it.optString("token").take(10) != x.optString("id") })) }
      "jellyfin.wake" -> { val mac = o.str("jellyfin.wol.mac"); if (mac.isEmpty()) return err("The Jellyfin PC's address isn't known yet. Open Jellyfin once while the PC is on."); Wake.send(mac); return JSONObject().put("ok", true).put("message", "Wake-up sent. The PC usually takes 10–30 seconds.") }
      "notify.test" -> { if (!o.on("notify.enabled") || o.str("notify.topic").isEmpty()) return err("Turn on phone notifications first (Settings tab)."); Ntfy.post(o, "YousufOS", t("Test notification from your TV"), "white_check_mark") }
      "cameras.list" -> return JSONObject().put("cameras", JSONArray(a.cams.list.map { JSONObject().put("id", it.optString("id")).put("name", it.optString("name")) })).put("doorbell", o.str("cameras.doorbell.camera"))
      "camera.snapshot" -> { val c = a.cams.list.firstOrNull { it.optString("id") == x.optString("id") } ?: return err("No such camera"); snaps[x.optString("id")] = a.cams.shot(c); return JSONObject().put("ok", true).put("at", System.currentTimeMillis()) }
      "camera.show" -> { val c = a.cams.list.firstOrNull { it.optString("id") == x.optString("id") } ?: return err("No such camera"); now { a.cams.watch(c) } }
      "doorbell.test" -> now { a.brain.ring(null, true) }
      "sleep.set" -> now { val m = x.opt("minutes"); a.brain.sleepSet(if (m == "end" || m == "off") m else ("$m".toDoubleOrNull()?.toInt() ?: 30).coerceIn(1, 600)) }
      "kids.set" -> { if (x.optBoolean("on") && o.str("kids.pin").isEmpty()) return err("Set a parent PIN on the TV first (Settings → Kids profile)."); now { a.web("action:setKids", x.optBoolean("on")) {} } }
      "kids.more" -> now { o.set("kids.unlockUntil", System.currentTimeMillis() + x.optInt("minutes", 30).coerceIn(1, 240) * 60000L) }
    }
    if (name.startsWith("board.")) return board(name, x, who); if (name.startsWith("match.")) return match(name, x); if (name.startsWith("discord.")) return discord(name, x)
    return if (name.startsWith("panel.") || name.startsWith("people.")) panel(name, x, who) else if (name in DONE) null else err("Unknown action $name")
  }

  private fun panel(name: String, x: JSONObject, who: String): JSONObject? { val t = a.t
    when (name) {
      "panel.home" -> return home(who, lang(x.optString("lang")))
      "panel.react" -> { if (!o.on("fun.reactions", true)) return err("Reactions are off. They're in Settings, Fun."); val e = x.optString("emoji"); if (e !in REACTIONS) return err("Not possible"); val by = name(who); val f = a.tv.front(); if (f == "other") return err("Reactions show over YousufOS and what it plays, not over other apps."); if (f != "main") a.tv.react(e, by); now { if (f == "main") a.fun_.react(e, by); a.fun_.did("react", by) } }
      "panel.ask" -> return a.asker.run(words(x.opt("text"), 300), who, x.optString("lang"), basic(who))
      "panel.fun" -> { val w = x.optString("what"); if (w != "badges" && w != "story") return err("No such page"); front { host.lose { it is Saver }; a.fun_.show(w) } }
      "panel.go" -> { if (x.optString("page") !in PAGES) return err("No such page"); front { host.lose { true }; a.go(x.optString("page"), "") } }
      "panel.screen" -> { val r = JSONObject(a.tv.screenshot()); if (r.has("image")) now { a.say(t("Your phone is looking at the TV's screen")) }; return r }
      "panel.message" -> { val m = words(x.opt("text")); if (m.isEmpty()) return err("Write a message first."); front { a.brain.note(JSONObject().put("text", m).put("sound", true)) } }
      "panel.reportTest" -> front { a.web("report", null) {} }
      "panel.report" -> { val m = words(x.opt("text"), 300); if (m.isEmpty()) return err("Write what happened first."); if (!o.on("help.call")) return err("Bug reports are off. Someone with full control can turn them on: Settings, Bug reports."); val b = a.reports.freeze(); val s = b.optInt("seconds"); val film = x.opt("clip") != false && o.on("help.clips", true) && s > 0; now { a.brain.report(m, a.brain.where().optString("title"), b, name(who), film) { r -> if (!r.optBoolean("sent") && !r.optBoolean("saved")) a.say(t("It couldn't be sent")) } }; return JSONObject().put("ok", true).put("seconds", s) }
      "panel.simple" -> now { a.brain.simple(x.optBoolean("on")) }
      "panel.tile" -> { val i = x.optInt("i", -1); val v = x.optString("value"); if (i !in 0..5 || SettingsPage.tiles(a, t).none { it.first == v }) return err("Not possible"); now { val l = (o.get("simple.tiles") as? JSONArray)?.strings() ?: SimpleHome.TILES; o.set("simple.tiles", JSONArray(List(6) { if (it == i) v else l.getOrElse(it) { "" } })) } }
      "panel.noteSave" -> { val m = words(x.opt("text")); val time = x.optString("time"); if (m.isEmpty() || !Regex("([01]\\d|2[0-3]):[0-5]\\d").matches(time)) return err("A reminder needs a message and a time."); val d = x.optJSONArray("days")?.let { l -> (0..6).filter { k -> (0 until l.length()).any { l.optInt(it, -1) == k } } } ?: (0..6).toList(); if (d.isEmpty()) return err("Choose at least one day."); val id = x.optString("id")
        now { val l = o.arr("notes.list").objects(); fun n(w: JSONObject) = w.put("time", time).put("days", JSONArray(d))
    o.set("notes.list", JSONArray(if (l.any { it.optString("id") == id }) l.map { if (it.optString("id") != id) it else n(JSONObject(it.toString()).apply { if (m != optString("text") && m != t(optString("text")) && m != lang("ar")(optString("text"))) put("text", m); remove("date") }) } else l + n(JSONObject().put("id", id()).put("text", m).put("sound", true).put("on", true)))) } }
      "panel.noteOn" -> now { o.set("notes.list", JSONArray(o.arr("notes.list").objects().map { if (it.optString("id") == x.optString("id")) JSONObject(it.toString()).put("on", x.optBoolean("on")) else it })) }
      "panel.noteDelete" -> now { o.set("notes.list", JSONArray(o.arr("notes.list").objects().filter { it.optString("id") != x.optString("id") })) }
      "panel.lock" -> { val l = JSONObject(o.obj("lock").toString()); if (x.has("pin")) { if (!Regex("\\d{4}").matches(x.optString("pin"))) return err("The PIN is 4 numbers."); l.put("pin", x.optString("pin")) }; if (x.has("on")) l.put("on", x.optBoolean("on")); if (x.has("simple")) l.put("simple", x.optBoolean("simple")); if (l.optBoolean("on") && l.optString("pin").isEmpty()) return err("Choose a PIN first."); now { o.set("lock", l) } }
      "panel.channels" -> return channels(x, who)
      "panel.fav" -> { val c = find(x.optString("id")) ?: return err("Channel not found"); val u = c.optString("url"); val l = mine(who); now { change(who) { put("favs", JSONArray(if (l.any { it.optString("url") == u }) l.filter { it.optString("url") != u } else l + kept(c))) } } }
      "panel.tvFav" -> { val c = find(x.optString("id")) ?: return err("Channel not found"); val u = c.optString("url"); now { val l = o.arr("iptv.favorites").objects(); o.set("iptv.favorites", JSONArray(if (l.any { it.optString("url") == u }) l.filter { it.optString("url") != u } else l + c)) } }
      "panel.here" -> { var c = find(x.optString("id")) ?: return err("Channel not found"); val sat = c.optString("url").startsWith("tv:"); if (sat) c = host.live.twin(c) ?: return err("${c.optString("name")} only comes from the dish, and that can't be sent to a phone."); return JSONObject().put("id", x.optString("id")).put("name", c.optString("name")).put("url", c.optString("url")).put("swapped", sat).put("headers", JSONObject().apply { if (c.optString("ua").isNotEmpty()) put("User-Agent", c.optString("ua")); if (c.optString("ref").isNotEmpty()) put("Referer", c.optString("ref")) }) }
      "panel.share" -> return files(x, who)
      "panel.shareDo" -> { val v = now { a.sheets.firstNotNullOfOrNull { it as? Shared }?.act(x.optString("act"), x.optInt("i")) ?: false }; if (!v) return err("Nothing from a phone is showing.") }
      "panel.media" -> { if (media() == null) return err("Nothing is playing."); val c = when (x.optString("act")) { "seek" -> listOf("seek", "${maxOf(0.0, x.optDouble("to", 0.0))}", "absolute"); "pause" -> listOf("cycle", "pause"); "stop" -> listOf("quit"); else -> return null }; a.tv.playerCommand(JSONArray(c).toString()) }
      "people.list" -> return JSONObject().put("me", me(who)).put("people", JSONArray(devices.map { JSONObject().put("id", it.optString("token").take(10)).put("name", it.optString("name")).put("color", it.optString("color")).put("basic", it.optString("role") == "basic").put("added", it.optLong("added")) }))
      "people.me" -> { val n = words(x.opt("name"), 40); if (x.has("name") && n.isEmpty()) return err("Write a name first."); val c = x.optString("color"); if (x.has("color") && !Regex("#[0-9a-fA-F]{6}").matches(c)) return err("Not a colour"); now { change(who) { if (n.isNotEmpty()) put("name", n); if (c.isNotEmpty()) put("color", c) } } }
      "people.role" -> { val id = x.optString("id"); val b = x.optBoolean("basic"); if (b && devices.none { it.optString("role") != "basic" && it.optString("token").take(10) != id }) return err("One phone has to keep full control."); if (b && id == who) return err("Ask someone else with full control to change yours."); now { change(id) { put("role", if (b) "basic" else "full") } } }
      "panel.hide" -> { val c = find(x.optString("id")) ?: return err("Channel not found"); now { host.live.hide(c) } }
      "panel.unhide" -> now { val k = x.optString("key"); o.set("iptv.hiddenChannels", JSONArray(o.arr("iptv.hiddenChannels").objects().filter { it.optString("key") != k })); if (o.obj("iptv.dead").has(k)) o.set("iptv.dead", JSONObject(o.obj("iptv.dead").toString()).apply { remove(k) }) }
      else -> return err("Unknown action $name")
    }
    return null
  }

  private fun home(who: String, pt: Words): JSONObject { val accent = "#%06x".format(Look.accent and 0xffffff); val canvas = if (Look.light) "#14161b" else "#%06x".format(Look.canvas and 0xffffff); val sat = a.dish > 0
    val r = JSONObject().put("accent", accent).put("canvas", canvas).put("android", true).put("records", !Kids.on(o)).put("satellite", sat).put("me", me(who)); if (basic(who)) return r.put("basic", true)
    val tiles = (o.get("simple.tiles") as? JSONArray)?.strings() ?: SimpleHome.TILES; val th = o.data("themes"); val h = o.obj("help"); val dead = o.obj("iptv.dead")
    return r.put("canSee", true).put("layout", o.str("layout").ifEmpty { "classic" }).put("layouts", JSONArray(o.list("layouts").objects().map { l -> JSONObject().put("id", l.optString("id")).put("name", pt(l.optString("label"))).put("hint", pt(l.optString("hint"))).put("draw", JSONArray(l.getJSONArray("draw").let { d -> List(d.length()) { i -> val s = d.getJSONArray(i); JSONArray(List(s.length()) { k -> if (k == 4) s.getString(4).let { c -> if (c == "accent") "var(--accent)" else if (c.startsWith("ink/")) "rgb(var(--ink-rgb) / ${c.substring(4).toInt() / 100.0})" else c } else s.get(k) }) } })) }))
      .put("theme", o.str("theme")).put("themes", JSONArray(th.keys().asSequence().map { k -> th.getJSONObject(k).let { JSONObject().put("id", k).put("name", pt(it.optString("label"))).put("canvas", it.optString("canvas")).put("accent", it.optString("accent")) } }.toList()))
      .put("simple", JSONObject().put("on", o.on("simple.active")).put("tiles", JSONArray(List(6) { tiles.getOrElse(it) { "" } })).put("choices", JSONArray(SettingsPage.tiles(a, pt).map { JSONArray(listOf(it.first, it.second)) })))
      .put("notes", JSONArray(o.arr("notes.list").objects().map { n -> JSONObject().put("id", n.optString("id")).put("text", pt(n.optString("text"))).put("time", n.optString("time")).put("days", n.optJSONArray("days") ?: JSONArray((0..6).toList())).put("date", n.optString("date")).put("on", n.opt("on") != false) }))
      .put("hidden", JSONArray(o.arr("iptv.hiddenChannels").objects().map { JSONObject().put("key", it.optString("key")).put("name", it.optString("name")) } + dead.keys().asSequence().filter { Tv.dead(it, dead) }.map { JSONObject().put("key", it).put("name", dead.getJSONObject(it).optString("name")).put("dead", true) }.toList()))
      .put("lock", JSONObject().put("on", o.on("lock.on")).put("pin", o.str("lock.pin")).put("simple", o.on("lock.simple"))).put("call", JSONObject().put("on", h.optBoolean("call")).put("clips", h.opt("clips") != false).put("name", h.optString("name")).put("webhook", Discord.hook(h.optString("discord")).isNotEmpty()).put("topic", o.str("notify.topic"))) }

  private fun channels(x: JSONObject, who: String): JSONObject { val own = mine(who); val urls = own.map { it.optString("url") }.toSet(); val fav = o.arr("iptv.favorites").objects().map { it.optString("url") }.toSet(); val want = words(x.opt("q"), 60); val from = x.optString("from")
    val sat = host.live.every(); val by = sat.associateBy { it.optString("url") }; val l: List<JSONObject>; val total: Int
    if (from == "sat") { total = sat.size; l = if (want.isEmpty()) sat else sat.filter { it.optString("number") == want } + Catalog.find(sat, want, 40) { Triple(it.optString("name"), it.optString("alt"), "") } }
    else if (from == "net") { l = if (want.isEmpty()) host.live.first() else host.live.look(want, 40).filter { !it.optString("url").startsWith("tv:") }; total = l.size }
    else { val m = own.map { by[it.optString("url")] ?: it }; total = m.size; l = if (want.isEmpty()) m else Catalog.find(m, want, 40) { Triple(it.optString("name"), "", "") } }
    val shown = l.distinctBy { it.optString("url") }.take(40); fun tid(c: JSONObject) = c.optString("url").removePrefix("tv:").toLongOrNull().takeIf { c.optString("url").startsWith("tv:") }
    val on = programmes(shown.filter { !it.optBoolean("radio") }.mapNotNull { tid(it) }); val now = System.currentTimeMillis()
    return JSONObject().put("total", total).put("channels", JSONArray(shown.map { c -> val i = tid(c); val p = i?.let { on[it] }; val u = c.optString("url"); JSONObject().put("id", u).put("name", c.optString("name")).put("number", if (i != null) c.optString("number") else "").put("group", c.optString("group")).put("dish", i != null).put("fav", u in urls).put("tvFav", u in fav).put("now", p?.now ?: "").put("next", p?.next ?: "").put("part", if (p != null && p.end > p.start) (100 * (now - p.start) / (p.end - p.start)).coerceIn(0, 100) else JSONObject.NULL) })) }

  private fun files(x: JSONObject, who: String): JSONObject? { val l = (x.optJSONArray("items")?.objects() ?: emptyList()).take(200).map { it.optString("id") to words(it.opt("name"), 120) }.filter { Regex("[0-9a-f]{32}").matches(it.first) }; if (l.isEmpty()) return err("Nothing was sent."); val by = name(who); val kind = x.optString("kind")
    if (kind == "video" || kind == "audio") { val f = l.mapNotNull { (id, n) -> share.get(id)?.let { JSONObject().put("url", share.url(it)).put("title", n).put("start", 0).put("sub_files", JSONArray()) } }; if (f.isEmpty()) return err("Nothing was sent."); front { host.lose { true }; a.recite.pause(); a.jam.stop(); a.tv.play(JSONObject().put("kind", "media").put("entries", JSONArray(f)).put("headers", JSONObject()).put("audioOnly", kind == "audio").toString()); a.later("sent", 1500) { sent = l.map { it.first } } } }
    else { val k = if (kind == "photos") kind else Docs.kind(l[0].second); if (k.isEmpty()) return err("The TV can't open this kind of file. Try a PDF."); front { host.lose { true }; if (Bridge.player != null) Bridge.player?.finishQuietly(); host.sheet(Shared(a, this, k, if (k == "photos") l else l.take(1), by)) } }
    now { a.fun_.did("file", by, l.size) }; return null }

  private fun cast(raw: String): JSONObject { val url = if (Regex("^https?://", RegexOption.IGNORE_CASE).containsMatchIn(raw)) raw else "https://$raw"; val u = try { java.net.URL(url).also { if (it.host.isEmpty() || '.' !in it.host && it.host != "localhost") throw Exception() } } catch (_: Exception) { return err("That isn't a link.") }
    val q = (u.query ?: "").split('&').firstOrNull { it.startsWith("v=") }?.substring(2) ?: ""; val yt = if (Regex("(^|\\.)youtu\\.be$").containsMatchIn(u.host)) u.path.trim('/').substringBefore('/') else if (Regex("(^|\\.)youtube\\.com$").containsMatchIn(u.host)) q.ifEmpty { Regex("/(shorts|live|embed)/([^/?]+)").find(u.path)?.groupValues?.get(2) ?: "" } else ""
    if (yt.isNotEmpty()) { a.apps.firstOrNull { it.id == "youtube" }?.let { p -> front { host.lose { true }; a.brain.launch(p, "https://www.youtube.com/watch?v=${Web.code(yt)}") } }; return JSONObject().put("ok", true).put("opened", "youtube") }
    if (Regex("\\.(m3u8|mp4|mkv|webm|mov|mp3|m4a|ts|mpd)$", RegexOption.IGNORE_CASE).containsMatchIn(u.path)) { front { host.lose { true }; a.channel(JSONObject().put("name", u.host).put("url", url)) }; return JSONObject().put("ok", true).put("opened", "player") }
    val ok = now { a.tv.toFront(); a.tv.openUrl(url) }; return if (ok) JSONObject().put("ok", true).put("opened", "web") else err("The TV has no browser for this page.") }

  private fun board(name: String, x: JSONObject, who: String): JSONObject? { val by = name(who); val i = x.optString("id")
    when (name) {
      "board.get" -> return JSONObject().put("notes", JSONArray(list("notes").reversed())).put("shopping", JSONArray(list("shopping"))).put("birthdays", JSONArray(list("birthdays").let { l -> Board.days(l, System.currentTimeMillis()).map { d -> val b = l.first { it.optString("name") == d.name }; JSONObject().put("id", b.optString("id")).put("name", d.name).put("day", b.optInt("day")).put("month", b.optInt("month")).put("in", d.left) } }))
      "board.note" -> { val m = words(x.opt("text")); if (m.isEmpty()) return err("Write a message first."); put("notes", (list("notes") + JSONObject().put("id", id()).put("text", m).put("by", by).put("color", person(who)?.optString("color") ?: "").put("at", System.currentTimeMillis())).takeLast(30)); now { if (who.isNotEmpty()) a.say("${if (by.isEmpty()) "" else "$by: "}$m"); a.fun_.did("note", by) } }
      "board.noteDelete" -> put("notes", list("notes").filter { it.optString("id") != i })
      "board.item" -> { val l = x.optString("text").split(Regex("[\\n,،]+")).map { words(it, 60) }.filter { it.isNotEmpty() }.take(20); if (l.isEmpty()) return err("Write what to buy first."); val had = list("shopping"); put("shopping", (had + l.filter { n -> had.none { !it.optBoolean("done") && it.optString("text").equals(n, true) } }.map { JSONObject().put("id", id()).put("text", it).put("by", by).put("done", false) }).takeLast(100)); now { a.fun_.did("item", by, l.size) } }
      "board.itemDone" -> put("shopping", list("shopping").map { if (it.optString("id") == i) JSONObject(it.toString()).put("done", x.optBoolean("done")) else it }); "board.clear" -> put("shopping", list("shopping").filter { !it.optBoolean("done") })
      "board.birthday" -> { val n = words(x.opt("name"), 40); if (n.isEmpty()) return err("Write a name first."); val d = x.optInt("day"); val m = x.optInt("month"); if (m !in 1..12 || d < 1 || d > Calendar.getInstance().apply { clear(); set(2024, m - 1, 1) }.getActualMaximum(Calendar.DATE)) return err("That day doesn't exist."); put("birthdays", (list("birthdays") + JSONObject().put("id", id()).put("name", n).put("day", d).put("month", m)).takeLast(60)) }
      "board.birthdayDelete" -> put("birthdays", list("birthdays").filter { it.optString("id") != i }); else -> return err("Unknown action $name") }
    return null }

  private fun match(name: String, x: JSONObject): JSONObject? { val teams = o.arr("matches.teams").objects(); val code = x.optString("lang").ifEmpty { a.t.lang }
    when (name) {
      "match.get" -> { val pt = lang(x.optString("lang")); val next = now { a.brain.coming }; val ch = o.obj("matches.channels"); val names = (next.map { it.optString("league") } + ch.keys().asSequence()).filter { it.isNotEmpty() }.distinct(); return JSONObject().put("teams", JSONArray(teams.map { JSONObject(it.toString()).put("name", Football.team(it.optString("name"), code)) })).put("leagues", JSONArray(Football.LEAGUES.map { JSONObject().put("id", it.first).put("name", pt(it.second)) })).put("before", o.int("matches.before", 15)).put("phones", o.on("matches.phones")).put("ntfy", o.on("notify.enabled"))
        .put("next", JSONArray(next.take(12).map { JSONObject().put("id", it.optString("id")).put("name", Football.name(it, code)).put("at", it.optLong("at")).put("noTime", it.optBoolean("noTime")).put("league", pt(it.optString("league"))) })).put("channels", JSONArray(names.map { JSONObject().put("league", it).put("name", pt(it)).put("channel", ch.optJSONObject(it)?.optString("name") ?: "").put("usual", Football.usual(it)) })) }
      "match.teams" -> return JSONObject().put("teams", JSONArray(Football.teams(x.optString("league")).map { q -> JSONObject(q.toString()).put("label", Football.team(q.optString("name"), code)).put("on", teams.any { it.optString("id") == q.optString("id") }) }))
      "match.follow" -> { val q = x.optJSONObject("team") ?: JSONObject(); val id = q.optString("id"); val n = words(q.opt("name"), 60); val on = x.optBoolean("on"); if (!Regex("[et]\\d+").matches(id) || n.isEmpty()) return err("Not possible"); if (on && teams.size >= 12) return err("Twelve teams is the most."); val logo = q.optString("logo").let { if (Regex("^https://(a\\.espncdn\\.com|r2\\.thesportsdb\\.com)/").containsMatchIn(it)) it.take(200) else "" }; now { o.set("matches.teams", JSONArray(teams.filter { it.optString("id") != id } + if (on) listOf(JSONObject().put("id", id).put("name", n).put("logo", logo)) else emptyList())) } }
      "match.set" -> now { if (x.opt("before") in listOf(0, 5, 15, 30, 60)) o.set("matches.before", x.optInt("before")); if (x.opt("phones") is Boolean) o.set("matches.phones", x.optBoolean("phones")) }
      "match.channel" -> { val l = words(x.opt("league"), 80); val c = if (x.optString("id").isEmpty() || x.isNull("id")) null else find(x.optString("id")) ?: return err("Channel not found"); if (l.isEmpty()) return err("Channel not found"); now { o.set("matches.channels", JSONObject(o.obj("matches.channels").toString()).apply { if (c == null) remove(l) else put(l, kept(c)) }) } }
      else -> return err("Unknown action $name") }
    return null }

  private fun discord(name: String, x: JSONObject): JSONObject? { val b = o.obj("help").optJSONObject("bot")
    when (name) {
      "discord.get" -> return if (b == null || b.optString("token").isEmpty()) JSONObject().put("on", false) else JSONObject().put("on", true).put("name", b.optString("name")).put("to", b.optString("userName")).put("invite", Discord.invite(b)).put("works", b.optBoolean("works"))
      "discord.set" -> { val r = Discord.read(x.optString("token")); if (r.has("error")) return r; val n = r.optJSONObject("bot") ?: r; now { a.reports.enable(true); o.set("help.bot", n) }; return JSONObject().put("ok", true).put("name", n.optString("name")).put("to", n.optString("userName")).put("invite", Discord.invite(n)) }
      "discord.test" -> { if (b == null) return err("Add the bot first."); val r = Discord.dm(b, JSONObject().put("content", "✅ ${a.t("Your TV can message you here now.")}")); now { o.set("help.bot.works", r.optBoolean("ok")) }; return r }
      "discord.off" -> now { o.set("help.bot", null) }; else -> return err("Unknown action $name") }
    return null }

  private fun setting(k: String, v: Any?): JSONObject? {
    if (now { schema(a, a.t) }.none { g -> g.getJSONArray("items").objects().any { it.optString("key") == k } }) return err("Not allowed"); val s = if (v == null || v == JSONObject.NULL) "" else "$v"
    when (k) { "updates.token" -> { if (s.isNotEmpty()) now { o.set(k, s) } }; "help.discord" -> { if (s.isEmpty()) return null; val u = Discord.hook(s); if (u.isEmpty()) return err("That isn't a Discord webhook link."); now { o.set(k, u); a.reports.enable(true) } }; "fun.petName" -> now { o.set(k, s.trim().take(20)) }; "help.call" -> now { a.reports.enable(v == true) }; else -> now { o.set(k, v) } }; return null }

  companion object {
    const val PORT = 8686; private const val NO = "This phone can't do that. A phone with full control can allow it: More, People."; private val DONE = setOf("openApp", "playChannel", "pip", "pipStop", "admin.forget", "notify.test", "camera.show", "doorbell.test", "sleep.set", "kids.set", "kids.more")
    private val KEYS = setOf("up", "down", "left", "right", "ok", "back", "playpause", "menu", "y", "prev", "next", "red", "green", "yellow", "blue", "volup", "voldown", "mute", "home"); private val REACTIONS = listOf("😂", "❤️", "👏", "😮", "🔥", "⚽", "🤲", "😴"); private val PAGES = listOf("home", "livetv", "apps", "prayer", "quran", "news", "search", "settings")
    /** Everything a phone without full control may ask for. */
    private val EVERYONE = setOf("status", "apps", "openApp", "cast", "channels", "playChannel", "pip", "pipStop", "sleep.set", "panel.home", "panel.go", "panel.channels", "panel.watch", "panel.here", "panel.fav", "panel.share", "panel.shareDo", "panel.media", "panel.message", "people.list", "people.me", "panel.report", "panel.react", "panel.fun", "panel.ask", "board.get", "board.note", "board.noteDelete", "board.item", "board.itemDone", "board.clear", "board.birthday", "board.birthdayDelete", "match.get", "match.teams", "match.follow", "match.set", "match.channel")
    /** What a phone may change, grouped as on its Settings tab. */
    fun schema(a: App, t: Words): List<JSONObject> { val o = a.o; val out = ArrayList<JSONObject>()
      fun item(k: String, l: String, type: String, v: Any?, hint: String = "") = JSONObject().put("key", k).put("label", t(l)).put("type", type).put("value", v).apply { if (hint.isNotEmpty()) put("hint", hint) }
      fun flip(k: String, l: String, or: Boolean = true, hint: String = "") = item(k, l, "toggle", o.on(k, or), if (hint.isEmpty()) "" else t(hint))
    fun one(k: String, l: String, v: Any?, x: List<Pair<Any, String>>) = item(k, l, "select", v).put("options", JSONArray(x.map { JSONArray(listOf(it.first, t(it.second))) }))
      fun text(k: String, l: String, v: String, hint: String = "") = item(k, l, "text", v, hint)
    fun num(k: String, l: String, or: Int) = item(k, l, "number", o.int(k, or))
    fun clock(k: String, l: String, or: String) = item(k, l, "time", o.str(k).ifEmpty { or })
    fun g(title: String, id: String, vararg i: JSONObject) = out.add(JSONObject().put("title", t(title)).put("items", JSONArray(i.toList())).apply { if (id.isNotEmpty()) put("id", id) })
      val th = o.data("themes"); val vol = o.num("adhan.volume", 0.8)
      g("Home screen", "", one("layout", "Layout", o.str("layout").ifEmpty { "classic" }, o.list("layouts").objects().map { it.optString("id") to it.optString("label") }), one("theme", "Theme", o.str("theme"), th.keys().asSequence().map { it to th.getJSONObject(it).optString("label") }.toList()), one("iptv.preview", "Live preview in Live TV", o.str("iptv.preview").ifEmpty { "picture" }, listOf("picture" to "Picture only", "sound" to "With sound", "off" to "Off")), flip("jellyfin.homeRow", "Jellyfin “Continue watching” on Home"), flip("news.enabled", "News ticker"), flip("showWeather", "Weather"), flip("backgrounds.local", "Wallpapers from your location", false))
      g("Fun", "", flip("fun.sky", "A living sky", false, "A drawn wallpaper that follows the sun, the moon and the weather"), one("fun.pet", "A little friend on the home screen", o.str("fun.pet").ifEmpty { "off" }, listOf("off" to "Nobody", "falcon" to "A falcon", "oryx" to "An oryx")), text("fun.petName", "Its name", o.str("fun.petName")), flip("fun.intro", "A welcome when the TV turns on", false), flip("fun.reactions", "Reactions from phones"), flip("fun.badges", "Badges"))
      g("TV", "", one("startup.open", "When the TV turns on, open", o.str("startup.open").ifEmpty { "home" }, SettingsPage.starts(a, t)), one("iptv.show", "Channels in Live TV", o.str("iptv.show").ifEmpty { "both" }, listOf("both" to "Both", "sat" to "Satellite", "net" to "Internet")), flip("iptv.noTest", "Remove test channels"), flip("iptv.skipDead", "Skip channels that don't play"))
      g("Prayer", "", flip("adhan.enabled", "Adhan at prayer times"), one("adhan.volume", "Adhan volume", vol, ((1..10).map { it / 10.0 } + vol).distinct().sorted().map { it to "${Math.round(it * 100)}%" }))
      g("Ramadan", "", one("ramadan.mode", "Ramadan mode", o.str("ramadan.mode").ifEmpty { "auto" }, listOf("auto" to "Automatic", "on" to "On", "off" to "Off")), flip("ramadan.suhoorAlarm", "Suhoor alarm"), num("ramadan.suhoorMinutes", "Minutes before Fajr", 30), flip("ramadan.qadr", "Laylat al-Qadr reminders"))
      g("Kids profile", "", num("kids.limit", "Minutes a day (0 = no limit)", 120), clock("kids.bedtime", "Bedtime", "20:30"), clock("kids.wake", "Morning", "06:30"), flip("kids.tv", "Live TV"), flip("kids.games", "Games"))
      g("Doorbell", "", flip("cameras.doorbell.enabled", "Show the doorbell camera when it rings"), flip("cameras.doorbell.chime", "Doorbell chime on the TV"), flip("cameras.doorbell.notify", "Tell my phones"))
      g("Morning screen", "", flip("morning.enabled", "Show the morning screen", false, "Weather, prayer times and a hadith at the time you choose"), clock("morning.time", "Time", "07:00"), num("morning.minutes", "Stays for (minutes)", 10))
      g("Phone notifications", "", item("notify.enabled", "Send notifications to phones", "toggle", o.on("notify.enabled"), t("Subscribe to the topic in the ntfy app: {topic}", "topic" to o.str("notify.topic").ifEmpty { "–" })), flip("notify.adhan", "When the adhan starts"))
      g("Bug reports", "call", flip("help.call", "Report a bug", false), flip("help.clips", "Send the last 30 seconds of the screen"), text("help.name", "This TV's name", o.str("help.name")), text("help.discord", "Discord webhook", "", t(if (o.str("help.discord").isNotEmpty()) "Saved. Paste a new one to replace it." else "Discord → your server → Edit Channel → Integrations → Webhooks → Copy URL")))
      g("Watching", "", one("pip.corner", "Small Live TV window", o.str("pip.corner").ifEmpty { "br" }, listOf("br" to "Bottom right", "bl" to "Bottom left", "tr" to "Top right", "tl" to "Top left")), one("pip.size", "Its size", o.int("pip.size", 480), listOf(400 to "Small", 480 to "Medium", 640 to "Large")), flip("pip.muted", "Start it muted", false), flip("jellyfin.wol.enabled", "Wake the Jellyfin PC when it's asleep"))
      g("Updates", "", flip("updates.auto", "Check for updates every day"), text("updates.repo", "GitHub repository", o.str("updates.repo"), "owner/name (empty: NotNyxel/YousufOS)"), text("updates.token", "GitHub token (read-only)", "", t(if (o.str("updates.token").isNotEmpty()) "Saved. Type a new one to replace it." else "Needed for a private repository")))
      return out }
  }
}

/** Wakes a sleeping computer at home. */
object Wake {
  fun send(mac: String) { val m = mac.split(':', '-').mapNotNull { it.toIntOrNull(16)?.toByte() }; if (m.size != 6) return; val b = ByteArray(6) { -1 } + ByteArray(96) { m[it % 6] }
    try { java.net.DatagramSocket().use { s -> s.broadcast = true; val to = arrayListOf("255.255.255.255"); Serve.address()?.let { to.add(it.substringBeforeLast('.') + ".255") }; for (h in to) for (p in intArrayOf(9, 7)) s.send(java.net.DatagramPacket(b, b.size, java.net.InetAddress.getByName(h), p)) } } catch (_: Exception) {} }
}
