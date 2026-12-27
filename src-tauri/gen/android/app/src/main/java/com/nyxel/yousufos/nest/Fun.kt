package com.nyxel.yousufos.nest

import android.graphics.*
import android.os.SystemClock
import android.view.KeyEvent
import androidx.core.graphics.PathParser
import com.nyxel.yousufos.Bridge
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Calendar
import java.util.Date
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** What the family did with the TV this year, its badges, and the silly things. It all stays on this TV. */
class Fun_(private val a: App) {
  private val file = File(a.tv.ctx().filesDir, "stats.json"); private val o get() = a.o
  var s: JSONObject = try { JSONObject(file.readText()) } catch (_: Exception) { fresh(null) }; private set
  private fun key(d: Date = Date()) = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(d)
  private fun fresh(old: JSONObject?) = JSONObject().put("year", Calendar.getInstance().get(Calendar.YEAR)).put("since", key()).put("got", old?.optJSONObject("got") ?: JSONObject())
  /** What the web version had counted. */
  fun take(old: JSONObject) { if (s.optInt("minutes") < old.optInt("minutes")) { s = old; save() } }
  private var saved = 0L
  private fun save(now: Boolean = true) { val at = System.currentTimeMillis(); if (!now && at - saved < 300000) return; saved = at; try { val f = File(file.path + ".new"); f.writeText(s.toString()); f.renameTo(file) } catch (_: Exception) {} }
  private fun sub(k: String) = s.optJSONObject(k) ?: JSONObject().also { s.put(k, it) }
  private fun bump(q: JSONObject, name: String, by: Int = 1) { q.put(name, q.optInt(name) + by); if (q.length() > 200) { val l = top(q).drop(150).map { it.first }; l.forEach { q.remove(it) } } }
  fun top(q: JSONObject?): List<Pair<String, Int>> = q?.keys()?.asSequence()?.map { it to q.optInt(it) }?.sortedByDescending { it.second }?.toList() ?: emptyList()
  /** One more minute with someone there. */
  fun count(now: Long) {
    if (a.saver.isNotEmpty() || !a.tv.screenOn() || a.sheets.any { it is Dark || it is KidsLock }) return
    val f = a.tv.front(); val app = if (f == "other") a.brain.lastApp else if (a.cinema.on || a.page == "jellyfin") "Jellyfin" else ""; val ch = if (app.isNotEmpty()) "" else if (f == "tuner" || f == "player") o.str("iptv.lastWatched.name") else ""
    val c = Calendar.getInstance(); if (s.optInt("year") != c.get(Calendar.YEAR)) s = fresh(s); val day = key(); s.put("minutes", s.optInt("minutes") + 1); if (s.optString("last") != day) s.put("days", s.optInt("days") + 1).put("last", day)
    if (ch.isNotEmpty() || app.isNotEmpty()) { val h = s.optJSONArray("hours") ?: JSONArray(List(24) { 0 }).also { s.put("hours", it) }; val i = c.get(Calendar.HOUR_OF_DAY); h.put(i, h.optInt(i) + 1); val m = i * 60 + c.get(Calendar.MINUTE); if (m < 300 && m > (s.optJSONObject("late")?.optInt("m") ?: -1)) s.put("late", JSONObject().put("m", m).put("day", day)) }
    if (ch.isNotEmpty()) bump(sub("channels"), ch); if (app.isNotEmpty()) bump(sub("apps"), app)
    if (ch.isEmpty()) s.put("run", JSONObject.NULL) else { val r = s.optJSONObject("run"); val n = JSONObject().put("name", ch).put("m", if (r?.optString("name") == ch) r.optInt("m") + 1 else 1); s.put("run", n); if (n.optInt("m") > (s.optJSONObject("longest")?.optInt("m") ?: 0)) s.put("longest", JSONObject(n.toString())) }
    save(false); earned()
  }
  /** Something someone did: "note", "item", "file", "react", "message", "game", "win". */
  fun did(kind: String, who: String = "", by: Int = 1) { bump(sub("done"), kind, by); if (who.isNotEmpty()) { val p = sub("people"); bump(p.optJSONObject(who) ?: JSONObject().also { p.put(who, it) }, kind, by) }; save(false); earned() }
  fun zapped() { s.put("zaps", s.optInt("zaps") + 1) }
  private fun codes() = s.optJSONArray("codes")?.strings() ?: emptyList()

  class Badge(val id: String, val icon: String, val title: String, val hint: String, val test: (JSONObject) -> Boolean)
  private fun done(k: String, n: Int) = { x: JSONObject -> (x.optJSONObject("done")?.optInt(k) ?: 0) >= n }
  val badges = listOf(
    Badge("hello", "👋", "Hello, TV", "Watch something for the first time") { (it.optJSONObject("channels")?.length() ?: 0) + (it.optJSONObject("apps")?.length() ?: 0) > 0 }, Badge("owl", "🦉", "Night owl", "Still watching after 2 in the morning") { (it.optJSONObject("late")?.optInt("m") ?: 0) >= 120 },
    Badge("sofa", "🛋️", "Part of the sofa", "5 hours of the same channel") { (it.optJSONObject("longest")?.optInt("m") ?: 0) >= 300 }, Badge("zap", "⚡", "Remote thief", "Change the channel 500 times") { it.optInt("zaps") >= 500 }, Badge("tour", "🧭", "World tour", "Watch 30 different channels") { (it.optJSONObject("channels")?.length() ?: 0) >= 30 },
    Badge("loyal", "💛", "True love", "50 hours of one channel") { (top(it.optJSONObject("channels")).firstOrNull()?.second ?: 0) >= 3000 }, Badge("week", "📅", "Regular guest", "Use the TV on 7 days") { it.optInt("days") >= 7 }, Badge("hundred", "💯", "Hundred club", "100 days with the TV on") { it.optInt("days") >= 100 },
    Badge("shop", "🛒", "Shopping boss", "50 things on the shopping list", done("item", 50)), Badge("post", "📝", "Note taker", "10 notes on the family board", done("note", 10)), Badge("cinema", "🎬", "Projectionist", "Show 10 files from a phone", done("file", 10)), Badge("loud", "🎉", "Loud crowd", "Send 100 reactions", done("react", 100)),
    Badge("team", "🕹️", "Game night", "Finish a phone game together", done("game", 1)), Badge("champ", "🏆", "Champion family", "Finish 10 phone games", done("game", 10)), Badge("poke", "🫵", "Leave me alone!", "Poke the little friend 25 times") { it.optInt("pokes") >= 25 },
    Badge("secret", "🗝️", "Secret agent", "Find a secret code") { (it.optJSONArray("codes")?.length() ?: 0) >= 1 }, Badge("master", "🧠", "Code breaker", "Find every secret code") { (it.optJSONArray("codes")?.length() ?: 0) >= 6 }, Badge("early", "🌅", "Early bird", "An hour of TV between 5 and 7 in the morning") { (it.optJSONArray("hours")?.optInt(5) ?: 0) + (it.optJSONArray("hours")?.optInt(6) ?: 0) >= 60 })
  fun got(id: String) = s.optJSONObject("got")?.optString(id) ?: ""
  private var won: Badge? = null
  /** A new badge: shown for a few seconds, one at a time, never over the Adhan. */
  private fun earned() { if (won != null || !o.on("fun.badges", true) || a.sheets.any { it is AdhanScreen || it is NoteScreen } || !Bridge.mainResumed) return; val b = badges.firstOrNull { got(it.id).isEmpty() && it.test(s) } ?: return; won = b; sub("got").put(b.id, key()); save(); a.again(); a.later("badge", 6500) { won = null; a.again(); earned() } }

  // ------------------------------------------------------------- over the page
  private var trick = ""; private var since = 0L; private var typed = ""; private var typedAt = 0L
  private class Emoji(val e: String, val by: String, val x: Float, val at: Long); private val flying = ArrayList<Emoji>()
  fun react(e: String, by: String) { flying.add(Emoji(e, by, (0.66 + Math.random() * 0.28).toFloat(), SystemClock.uptimeMillis())); if (flying.size > 14) flying.removeAt(0); a.again() }
  /** Four numbers on the home screen, and something happens. */
  fun digit(c: Char) { val now = SystemClock.uptimeMillis(); if (now - typedAt > 3000) typed = ""; typedAt = now; typed = (typed + c).takeLast(4); val x = CODES[typed] ?: return; if (typed !in codes()) { s.put("codes", JSONArray(codes() + typed)); save(); earned() }; typed = ""; if (x == "falcon") a.ask(FalconFlight(a)) else { trick = x; since = now; a.again(); a.later("trick", if (x == "snow" || x == "old") 60000 else if (x == "disco") 12000 else 7000) { trick = ""; a.again() } } }
  fun over(e: El) = with(e) { val t = a.t
    if (trick.isNotEmpty()) box("fixed inset-0 z-[96]") { val x = trick; val from = since; paint = { c, w, h -> val at = (SystemClock.uptimeMillis() - from) / 1000f; when (x) { "flag" -> confetti(c, w, h, at, 70, FLAG); "party" -> confetti(c, w, h, at, 90, ALL); "snow" -> snow(c, w, h); "disco" -> disco(c, w, h, at); "old" -> old(c, w, h) }; a.spin() }
      if (x == "flag") box("absolute inset-x-0 top-[34%] flex justify-center") { text(t("Long live the Emirates"), "text-center text-[7rem] font-extrabold text-white").glow = Shade(0f, 0.4f * Look.rem, 2f * Look.rem, 0f, 0xff000000.toInt()) } }
    if (flying.isNotEmpty()) box("fixed inset-0 z-[96]") { val l = flying.toList(); paint = { c, w, h -> val now = SystemClock.uptimeMillis(); val p = Paint(Paint.ANTI_ALIAS_FLAG); p.textAlign = Paint.Align.CENTER; p.color = Color.WHITE
      for (f in l) { val k = (now - f.at) / 3300f; if (k >= 1) continue; p.alpha = (255 * min(1f, min(k * 8, (1 - k) * 2.5f))).toInt(); p.textSize = 4 * Look.rem; val y = h * (0.92f - 0.6f * k); c.drawText(f.e, w * f.x + sin(k * 9) * Look.rem, y, p); if (f.by.isNotEmpty()) { p.textSize = 1.2f * Look.rem; p.setShadowLayer(6f, 0f, 2f, Color.BLACK); c.drawText(f.by, w * f.x + sin(k * 9) * Look.rem, y + 1.6f * Look.rem, p); p.clearShadowLayer() } }; if (l.any { now - it.at < 3300 }) a.spin() else flying.clear() } }
    won?.let { b -> box("fixed inset-x-0 top-[2.2rem] z-[87] flex justify-center") { box("glass-strong flex items-center gap-[1.4rem] rounded-[1.6rem] px-[2rem] py-[1rem] shadow-2xl") { text(b.icon, "text-[3.4rem] leading-none"); box { text(t("New badge"), "text-[1.05rem] font-semibold text-accent"); text(t(b.title), "text-[1.6rem] font-bold leading-tight") } } } }
  }.let {}
  fun show(what: String) { when (what) { "badges" -> a.ask(BadgeWall(this)); "story" -> a.ask(YearStory(a, this)); "falcon" -> a.ask(FalconFlight(a)) } }
  fun intro() { val c = Calendar.getInstance(); val born = Board.days(o.obj("board").optJSONArray("birthdays")?.objects() ?: emptyList(), System.currentTimeMillis()).filter { it.left == 0 }; val flag = c.get(Calendar.MONTH) == 11 && c.get(Calendar.DATE) in 2..3; val t = a.t
    val (kind, words) = if (a.eid.isNotEmpty()) "eid" to t("${a.eid} Mubarak") else if (born.isNotEmpty()) "birthday" to t("Happy birthday, {name}!", "name" to born[0].name) else if (flag) "flag" to t("Happy National Day") else "plain" to ""; if (a.sheets.isEmpty()) a.ask(Intro(a, kind, words)) }

  // ------------------------------------------------------------- the little friend
  private var pokes = 0; private var away = false; private var says = ""; private var move = ""; private var moved = 0L
  private val SPOT = mapOf("classic" to "bottom-[15.5rem] start-[78rem]", "cinema" to "top-[31.4rem] start-[64rem]", "discover" to "top-[21rem] start-[74rem]", "guide" to "bottom-[23.4rem] end-[11.6rem]", "mosaic" to "bottom-[0.4rem] start-[60rem]", "calm" to "bottom-[8rem] start-[56rem]")
  private val asleep get() = a.cal.get(Calendar.HOUR_OF_DAY).let { it >= 23 || it < 6 }
  private fun stir(m: String) { move = m; moved = SystemClock.uptimeMillis(); a.again() }
  fun pet(e: El, layout: String) = with(e) { val kind = o.str("fun.pet"); if (kind.isEmpty() || kind == "off" || SimpleHome.on(o)) return@with; val t = a.t; val name = o.str("fun.petName").ifEmpty { t(if (kind == "oryx") "Reem" else "Saqr") }; if (layout != "guide" && a.slid(layout) > 60 * Look.px) return@with
    val born = a.family.firstOrNull { it.kind == "birthday" && it.sub.isEmpty() }; val m = a.brain.coming.firstOrNull()?.takeIf { it.optLong("at") - a.clock < 3 * 3600000L }; val live = m != null && m.optLong("at") <= a.clock
    button("pet", "absolute z-[12] h-[9.5rem] w-[8.4rem] ${SPOT[layout] ?: SPOT["classic"]}", { poke(name, born?.title ?: "", m != null, live) }) {
      if (says.isNotEmpty()) box("absolute bottom-[128%] start-[-6.8rem] flex w-[22rem] justify-center") { text(says, "rounded-[1.1rem] bg-white px-[1.2rem] py-[0.6rem] text-[1.2rem] font-semibold text-[#1b1410] shadow-xl", auto = true) }
      box("absolute inset-x-0 bottom-0 h-[12rem]") { val mv = move; val at = moved; val gone = away; val z = asleep; paint = { c, w, h -> friend(c, w, h, kind, z, born != null, m != null, mv, (SystemClock.uptimeMillis() - at) / 1000f, gone); if (mv.isNotEmpty() && SystemClock.uptimeMillis() - at < 1500) a.spin() } }
      box("absolute inset-x-[10%] bottom-[-0.3rem] h-[0.7rem] rounded-full bg-black/30 group-focus:bg-accent").litBy = "pet"
    }
    if (!z0 && !asleep) { z0 = true; a.later("pet", if (live) 9000 else 38000) { z0 = false; if (a.page == "home" && !away) stir(listOf("hop", "look", "flap").random()) } }
  }.let {}
  private var z0 = false
  private fun poke(name: String, born: String, match: Boolean, live: Boolean) { if (away) return; val t = a.t; pokes++; s.put("pokes", s.optInt("pokes") + 1); earned()
    says = if (asleep) (if (pokes % 3 != 0) "Zzz…" else t("Five more minutes…")) else if (born.isNotEmpty() && pokes % 2 == 1) born else if (match && pokes % 2 == 1) t(if (live) "Shh! The match is on!" else "Is it kick-off yet?") else if (pokes % 3 == 0) { away = true; a.later("away", 15000) { away = false; a.again() }; "" } else { stir("hop"); listOf(t("Hey, that tickles!"), t("Hello! I'm {name}", "name" to name), t("What are we watching?"), t("Did someone say dates?"))[pokes % 4] }
    a.again(); a.later("says", 4500) { says = ""; a.again() } }

  companion object {
    private val CODES = mapOf("1971" to "flag", "1980" to "old", "1111" to "snow", "5555" to "disco", "3252" to "falcon", "9999" to "party")
    val ALL = intArrayOf(0xffe4572e.toInt(), 0xffffd166.toInt(), 0xff3fae8f.toInt(), 0xff4a90d9.toInt(), 0xffc9558f.toInt(), 0xfff4f4f4.toInt()); val FLAG = intArrayOf(0xffd8202b.toInt(), 0xff0b8f3f.toInt(), Color.WHITE, 0xff111111.toInt()); val GOLD = intArrayOf(0xffffd166.toInt(), 0xfffff3c4.toInt(), 0xffe9b44c.toInt())
    private val p = Paint(Paint.ANTI_ALIAS_FLAG); private val paths = HashMap<String, Path>(); fun path(d: String): Path = paths.getOrPut(d) { PathParser.createPathFromPathData(d) ?: Path() }
    /** Paper falling for a few seconds. */
    fun confetti(c: Canvas, w: Float, h: Float, at: Float, n: Int, colors: IntArray) { val r = Look.rem; p.style = Paint.Style.FILL; for (i in 0 until n) { val k = (at - i * 0.137f % 1.6f) / (2.6f + i * 0.37f % 1.6f); if (k !in 0f..1f) continue; p.color = colors[i % colors.size]; p.alpha = (255 * min(1f, (1 - k) * 4)).toInt(); c.save(); c.translate(i * 61.8f % 100 / 100 * w + sin(k * 7 + i) * r * 2, (k * 1.15f - 0.1f) * h); c.rotate(k * 720 + i * 40); c.scale(1f, cos(k * 14 + i)); val a = (0.7f + i % 3 * 0.25f) * r; val b = (1.1f + i % 4 * 0.2f) * r; c.drawRect(-a / 2, -b / 2, a / 2, b / 2, p); c.restore() } }
    fun snow(c: Canvas, w: Float, h: Float) { val t = SystemClock.uptimeMillis() / 1000f; p.style = Paint.Style.FILL; p.color = Color.WHITE; for (i in 0 until 90) { val s = 0.5f + i % 5 * 0.18f; p.alpha = (110 + i % 4 * 35); c.drawCircle((i * 73.1f % 100 / 100 * w + sin(t * 0.7f + i) * 26 * s + w) % w, (i * 37.7f % 100 / 100 * h + t * 70 * s) % (h + 20) - 10, 4.2f * s * Look.px * 1.6f, p) } }
    fun rain(c: Canvas, w: Float, h: Float) { val t = SystemClock.uptimeMillis() / 1000f; p.style = Paint.Style.STROKE; p.strokeWidth = 1.6f * Look.px; p.color = 0x55cfe0ff; for (i in 0 until 90) { val x = i * 73.1f % 100 / 100 * w * 1.1f; val y = (i * 37.7f % 100 / 100 * h + t * (900 + i % 5 * 120)) % (h + 80) - 40; c.drawLine(x - y * 0.08f, y, x - y * 0.08f - 3, y + 34, p) }; p.style = Paint.Style.FILL }
    private fun disco(c: Canvas, w: Float, h: Float, at: Float) { for (i in 0..5) { val x = w * (0.5f + 0.45f * sin(at * (0.9f + i * 0.13f) + i)); val y = h * (0.5f + 0.4f * cos(at * (1.1f + i * 0.17f) + i * 2)); p.shader = RadialGradient(x, y, h * 0.42f, Look.fade(Color.HSVToColor(floatArrayOf((at * 70 + i * 60) % 360, 0.9f, 1f)), 0.42f), 0, Shader.TileMode.CLAMP); c.drawRect(0f, 0f, w, h, p) }; p.shader = null }
    private fun old(c: Canvas, w: Float, h: Float) { p.color = 0x38c08a3a; c.drawRect(0f, 0f, w, h, p); p.color = 0x40000000; var y = 0f; while (y < h) { c.drawRect(0f, y, w, y + 2 * Look.px, p); y += 5 * Look.px }; val k = SystemClock.uptimeMillis() % 6000 / 6000f; p.color = 0x18ffffff; c.drawRect(0f, k * h * 1.3f - h * 0.2f, w, k * h * 1.3f, p); p.shader = RadialGradient(w / 2, h / 2, w * 0.62f, intArrayOf(0, 0, 0xcc000000.toInt()), floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP); c.drawRect(0f, 0f, w, h, p); p.shader = null }

    private fun fill(c: Canvas, d: String, col: Long) { p.style = Paint.Style.FILL; p.color = col.toInt(); c.drawPath(path(d), p) }
    private fun line(c: Canvas, d: String, col: Long, w: Float) { p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND; p.strokeWidth = w; p.color = col.toInt(); c.drawPath(path(d), p); p.style = Paint.Style.FILL }
    private fun oval(c: Canvas, x: Float, y: Float, a: Float, b: Float, col: Long) { p.color = col.toInt(); p.style = Paint.Style.FILL; c.drawOval(x - a, y - b, x + a, y + b, p) }
    private fun eye(c: Canvas, x: Float, y: Float, shut: Boolean) { if (shut) return line(c, "M${x - 5} ${y}q5 5 10 0", 0xff1b1410, 2.6f); val wink = SystemClock.uptimeMillis() % 5200 < 0; if (!wink) { oval(c, x, y, 5f, 5f, 0xff1b1410); oval(c, x + 1.75f, y - 2, 1.6f, 1.6f, 0xffffffff) } }
    private fun hat(c: Canvas, x: Float, y: Float) { c.save(); c.translate(x, y); fill(c, "M-13 0L0-34 13 0z", 0xffe4572e); line(c, "M-9-10L6-18M-6-20L3-25", 0xffffd166, 4f); oval(c, 0f, -35f, 5f, 5f, 0xffffd166); c.restore() }
    fun friend(c: Canvas, w: Float, h: Float, kind: String, shut: Boolean, born: Boolean, fan: Boolean, move: String, at: Float, away: Boolean) {
      c.save(); c.clipRect(-w * 0.3f, 0f, w * 1.3f, h); val k = min(w / 124, h / 172); c.translate((w - 124 * k) / 2, h - 172 * k + 28 * k); c.scale(k, k); if (away) c.translate(0f, 144 * 0.88f)
      val m = if (at < 1.5f) at / 1.5f else 0f; val hop = if (move == "hop") -abs(sin(m * PI.toFloat() * 2)) * 22 else 0f; val look = if (move == "look") sin(m * PI.toFloat() * 2) * 9 else 0f; c.translate(0f, hop); c.rotate(look, 62f, 144f); val flap = if (move == "flap") abs(sin(m * PI.toFloat() * 4)) * 34 else 0f
      if (kind == "oryx") {
        line(c, "M52 26C46 12 44-4 46-20M72 26C78 12 80-4 78-20", 0xff4a3b30, 5f); line(c, "M98 92q14 4 12 22", 0xff4a3b30, 5f); for (x in intArrayOf(40, 54, 74, 88)) line(c, "M$x 104v26", if (x == 54 || x == 74) 0xffe6dccb else 0xff5b493b, 9f)
        oval(c, 64f, 92f, 36f, 24f, 0xfff7f1e6); fill(c, "M44 34L28 28q2 14 18 16zM80 34l16-6q-2 14-18 16z", 0xffe6dccb); fill(c, "M44 40c0-14 8-20 18-20s18 6 18 20c0 8-4 14-5 24-1 9-6 14-13 14s-12-5-13-14c-1-10-5-16-5-24z", 0xfff7f1e6); fill(c, "M56 24h12l-2 16h-8zM55 54h14l-2 14H57z", 0xff4a3b30); line(c, "M50 46l2 14M74 46l-2 14", 0xff4a3b30, 3.6f)
        eye(c, 52f, 42f, shut); eye(c, 72f, 42f, shut); line(c, "M58 70h8", 0xff1b1410, 3f); if (fan) line(c, "M44 78q18 12 36 0M76 82l6 16", 0xffd9b45a, 9f); if (born) hat(c, 62f, 22f)
      } else {
        fill(c, "M46 116l-10 24 14-6 8 8 6-26z", 0xff5a4030); oval(c, 62f, 82f, 33f, 42f, 0xff8a6446); fill(c, "M62 48c18 0 25 18 23 38-2 20-12 34-23 34s-21-14-23-34c-2-20 5-38 23-38z", 0xfff2e3cb); for ((i, y) in intArrayOf(70, 82, 94, 106).withIndex()) line(c, "M${50 + i % 2 * 3} ${y}q5 5 10 0M${64 + i % 2 * 3} ${y}q5 5 10 0", 0xff8a6446, 2.4f)
        c.save(); c.rotate(flap, 36f, 64f); fill(c, "M32 62c-12 14-12 40 2 58 8-16 9-36 6-56z", 0xff5a4030); c.restore(); c.save(); c.rotate(-flap, 88f, 64f); fill(c, "M92 62c12 14 12 40-2 58-8-16-9-36-6-56z", 0xff5a4030); c.restore()
        oval(c, 62f, 38f, 25f, 25f, 0xff8a6446); fill(c, "M44 42c0-10 8-14 18-14s18 4 18 14c0 12-8 19-18 19s-18-7-18-19z", 0xfff6ead6); line(c, "M48 44v12M76 44v12", 0xff5a4030, 4.5f); eye(c, 52f, 38f, shut); eye(c, 72f, 38f, shut); fill(c, "M56 45h12l-3 9c-1 4-5 4-6 0z", 0xffe9a93a); fill(c, "M59 51h6l-3 7z", 0xff3a2c22); line(c, "M52 122v10m-5 0h10M72 122v10m-5 0h10", 0xffe9a93a, 4f)
        if (fan) line(c, "M42 63q20 12 40 0M78 66l6 18", 0xffd9b45a, 9f); if (born) hat(c, 62f, 16f)
      }
      c.restore()
    }
  }
}

/** The badges, earned and not yet. */
class BadgeWall(private val f: Fun_) : Sheet() {
  override fun build(e: El, a: App) = with(e) { val t = a.t; val n = f.badges.count { f.got(it.id).isNotEmpty() }
    window("104rem", t("Badges"), t("{n} of {all} earned", "n" to n, "all" to f.badges.size)) { box("mt-[1rem] grid grid-cols-6 gap-[1.1rem] p-[0.6rem]") { for ((i, b) in f.badges.withIndex()) { val at = f.got(b.id); val on = at.isNotEmpty()
      button("badge:${b.id}", "flex h-[14.4rem] flex-col items-center gap-[0.4rem] rounded-[1.3rem] p-[1rem] text-center focus:ring-[0.22rem] focus:ring-ink ${if (on) "bg-accent/20" else "bg-ink/5"}", {}) { first = i == 0
        box("flex h-[4.6rem] items-center") { if (on) text(b.icon, "text-[3.6rem] leading-none") else icon("i:lock", "h-[2.6rem] w-[2.6rem] opacity-25") }; text(t(b.title), "text-center text-[1.25rem] font-bold leading-tight ${if (on) "" else "opacity-60"}")
        text(if (on) t.date(java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).parse(at)!!, "dMMMM") else t(b.hint), "text-center text-[1rem] leading-snug opacity-65") } } } }
  }.let {}
}

/** The year so far as a short story, one big fact at a time. */
class YearStory(private val a: App, private val f: Fun_) : Sheet() {
  override val whole = true
  private class Slide(val small: String, val big: String, val under: String, val list: List<String> = emptyList(), val party: Boolean = false)
  private val t = a.t; private var i = 0; private var since = SystemClock.uptimeMillis()
  private val l: List<Slide> = ArrayList<Slide>().also { out -> val s = f.s; fun day(x: String, p: String) = try { t.date(java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).parse(x)!!, p) } catch (_: Exception) { x }
    fun hours(m: Int) = if (m >= 90) t("{n} hours", "n" to Math.round(m / 60f)) else t("{n} minutes", "n" to m)
    val ch = f.top(s.optJSONObject("channels")); val ap = f.top(s.optJSONObject("apps")); val all = ch.sumOf { it.second } + ap.sumOf { it.second }
    out.add(Slide(t("Your family's year on YousufOS"), "${s.optInt("year")}", t("since {date}", "date" to day(s.optString("since"), "dMMMM")))); if (all > 0) out.add(Slide(t("You watched"), hours(all), t("over {n} days", "n" to s.optInt("days"))))
    if (ch.isNotEmpty()) out.add(Slide(t("The channel of the year"), ch[0].first, hours(ch[0].second), ch.drop(1).take(4).map { it.first })); if (ap.isNotEmpty()) out.add(Slide(t("The favourite app"), ap[0].first, hours(ap[0].second)))
    s.optJSONObject("late")?.let { out.add(Slide(t("The latest night"), a.time(Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, it.optInt("m") / 60); set(Calendar.MINUTE, it.optInt("m") % 60) }.timeInMillis), day(it.optString("day"), "EEEEdMMMM"))) }
    s.optJSONObject("longest")?.let { if (it.optInt("m") >= 60) out.add(Slide(t("The longest sitting"), hours(it.optInt("m")), it.optString("name"))) }
    val p = s.optJSONObject("people"); for ((k, small, unit) in listOf(Triple("item", "The shopping list champion", "{n} things added"), Triple("react", "The loudest fan", "{n} reactions sent"), Triple("win", "The player of the year", "{n} games won"))) p?.keys()?.asSequence()?.map { it to (p.optJSONObject(it)?.optInt(k) ?: 0) }?.maxByOrNull { it.second }?.let { if (it.second > 0) out.add(Slide(t(small), it.first, t(unit, "n" to it.second))) }
    val got = f.badges.filter { f.got(it.id).isNotEmpty() }; if (got.isNotEmpty()) out.add(Slide(t("Badges earned"), "${got.size} / ${f.badges.size}", got.joinToString(" ") { it.icon })); out.add(Slide(t("Thank you for watching together"), "❤️", "YousufOS", party = true)) }
  override fun shown() = go(0)
  private fun go(n: Int) { if (n >= l.size) return a.shut(this); i = maxOf(0, n); since = SystemClock.uptimeMillis(); a.again(); a.later("story", 7000) { if (a.sheets.contains(this)) go(i + 1) } }
  override fun key(a: App, k: Int): Boolean { when (k) { KeyEvent.KEYCODE_DPAD_LEFT -> go(if (Look.rtl) i + 1 else i - 1); KeyEvent.KEYCODE_DPAD_RIGHT -> go(if (Look.rtl) i - 1 else i + 1); KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ESCAPE -> a.shut(this); else -> go(i + 1) }; return true }
  override fun build(e: El, a: App) = with(e) { val s = l[i]; val w = WASH[i % WASH.size]; val from = since
    box("fixed inset-0 z-[89] flex flex-col items-center justify-center px-[8rem] text-center text-white") { modal = true; back = Grad(135f, intArrayOf(w.first.toInt(), w.second.toInt()), floatArrayOf(0f, 1f)); if (s.party) box("absolute inset-0") { paint = { c, x, y -> Fun_.confetti(c, x, y, (SystemClock.uptimeMillis() - from) / 1000f, 60, Fun_.ALL); a.spin() } }
      box("absolute inset-x-[4rem] top-[2.6rem] flex gap-[0.5rem]") { for (k in l.indices) box("h-[0.35rem] flex-1 overflow-hidden rounded-full bg-white/25") { if (k < i) box("h-full w-full bg-white") else if (k == i) box("h-full w-full") { paint = { c, x, y -> val p = Paint(); p.color = Color.WHITE; c.drawRect(0f, 0f, x * min(1f, (SystemClock.uptimeMillis() - from) / 7000f), y, p); a.spin() } } } }
      text(s.small, "text-center text-[2.2rem] font-semibold text-white/80", auto = true); text(s.big, "mt-[1.6rem] text-center font-extrabold leading-[1.1] ${if (s.big.length > 16) "text-[7rem]" else "text-[10rem]"}", auto = true); text(s.under, "mt-[1.6rem] text-center text-[2.4rem] font-semibold", auto = true)
      if (s.list.isNotEmpty()) box("mt-[2.4rem] flex flex-wrap justify-center gap-[1rem]") { for (x in s.list) text(x, "rounded-full bg-white/15 px-[1.6rem] py-[0.6rem] text-[1.5rem] font-semibold", auto = true) }
    }
  }.let {}
  private companion object { val WASH = listOf(0xff1c2f6b to 0xff7a2f7d, 0xff0f5a4d to 0xff123a63, 0xffa23a2b to 0xffd98a2b, 0xff2b1b52 to 0xff0c1330, 0xff145c86 to 0xff3aa08d, 0xff8a2f5b to 0xffc96b3b, 0xff6b5317 to 0xffc79a35) }
}

/** Hidden behind a secret code: a falcon between the towers. OK flaps. */
class FalconFlight(private val a: App) : Sheet() {
  override val whole = true
  private class Tower(var x: Float, val gap: Float, var passed: Boolean = false)
  private var y = 270f; private var v = 0f; private var score = 0; private var on = false; private var over = 0L; private var last = 0L; private var towers = ArrayList<Tower>(); private var top = a.o.int("games.best.falcon")
  init { start() }
  private fun start() { y = 270f; v = 0f; score = 0; on = false; over = 0; towers = ArrayList((0..4).map { Tower(700f + it * 300, 110 + Math.random().toFloat() * 200) }) }
  private fun end() { over = SystemClock.uptimeMillis(); if (score > top) { top = score; a.o.set("games.best.falcon", top) } }
  override fun key(a: App, k: Int): Boolean { if (k == KeyEvent.KEYCODE_BACK || k == KeyEvent.KEYCODE_ESCAPE) a.shut(this) else if (over > 0) { if (SystemClock.uptimeMillis() - over > 600) start() } else { on = true; v = -330f }; return true }
  private fun move() { val now = SystemClock.uptimeMillis(); val dt = min(0.04f, (now - (if (last == 0L) now else last)) / 1000f); last = now; if (!on || over > 0) return; val sp = 210 + min(130, score * 5); v += 980 * dt; y += v * dt
    for (w in towers) { w.x -= sp * dt; if (!w.passed && w.x + 84 < 180) { w.passed = true; score++ }; if (over == 0L && w.x < 204 && w.x + 84 > 156 && (y - 15 < w.gap || y + 15 > w.gap + 178)) end() }
    if (towers[0].x < -84) { towers.removeAt(0); towers.add(Tower(towers.last().x + 300, 60 + Math.random().toFloat() * 250)) }; if (over == 0L && (y > 506 || y < -30)) end() }
  override fun build(e: El, a: App) { val t = a.t; val over = { this.over }; val high = { y }; val best = { top }; e.box("fixed inset-0 z-[89] bg-black") { modal = true; paint = { c, w, h -> move(); val k = min(w / 960, h / 540); c.save(); c.translate((w - 960 * k) / 2, (h - 540 * k) / 2); c.scale(k, k); val p = Paint(Paint.ANTI_ALIAS_FLAG)
    p.shader = LinearGradient(0f, 0f, 0f, 540f, intArrayOf(0xff2c4a7c.toInt(), 0xffe39a63.toInt(), 0xffffd9a0.toInt()), floatArrayOf(0f, 0.7f, 1f), Shader.TileMode.CLAMP); c.drawRect(0f, 0f, 960f, 540f, p); p.shader = null
    for (x in towers) for (up in listOf(true, false)) { val y0 = if (up) 0f else x.gap + 178; val y1 = if (up) x.gap else 540f; p.color = 0xff8a5a3a.toInt(); c.drawRect(x.x, y0, x.x + 84, y1, p); p.color = 0xff6e452b.toInt(); if (up) c.drawRect(x.x - 6, y1 - 20, x.x + 90, y1, p) else c.drawRect(x.x - 6, y0, x.x + 90, y0 + 20, p); for (i in 0..2) { val q = if (up) y1 - 78 else y0 + 32; c.drawRect(x.x + 15 + i * 22, q, x.x + 25 + i * 22, q + 42, p) } }
    p.color = 0xffc98f55.toInt(); c.drawRect(0f, 518f, 960f, 540f, p); c.save(); c.translate(180f, high()); c.rotate((v / 700).coerceIn(-0.5f, 0.9f) * 57.3f); p.color = 0xff5a4030.toInt(); c.drawOval(-31f, -13f, 23f, 13f, p); c.drawPath(Fun_.path("M-24 0L-46-9L-42 9z"), p); p.color = 0xfff2e3cb.toInt(); c.drawCircle(20f, -5f, 11f, p); p.color = 0xff1b1410.toInt(); c.drawCircle(23f, -7f, 2.4f, p); p.color = 0xffe9a93a.toInt(); c.drawPath(Fun_.path("M29-6L40-1L29 1z"), p)
    p.color = 0xff8a6446.toInt(); val wing = Path(); wing.moveTo(-14f, -3f); wing.lineTo(8f, -3f); wing.lineTo(-10f, if (v < -60) -26f else if (v < 80) -4f else 20f); c.drawPath(wing, p); c.restore()
    p.color = Color.WHITE; p.textAlign = Paint.Align.CENTER; p.isFakeBoldText = true; p.textSize = 56f; c.drawText("$score", 480f, 76f, p); if (!on || over() > 0) { p.textSize = 30f; c.drawText(t("Press OK to fly"), 480f, 276f, p); p.textSize = 20f; c.drawText("${t("Best")}: ${best()}", 480f, 312f, p) }; c.restore(); a.spin() } } }
}

/** The TV has just come on. Any button skips it. */
class Intro(private val a: App, private val kind: String, private val words: String) : Sheet() {
  override val whole = true; override val any = true; override val z = 1; private val since = SystemClock.uptimeMillis()
  override fun shown() { a.later("intro", 3700) { a.shut(this) }; val s = a.times.today; val now = System.currentTimeMillis(); if (now >= s[5] + 3600000L || now < s[0]) return
    val l = when (kind) { "eid" -> doubleArrayOf(392.0, 440.0, 523.25, 587.33, 783.99); "flag" -> doubleArrayOf(523.25, 523.25, 659.25, 783.99, 1046.5); "birthday" -> doubleArrayOf(523.25, 659.25, 783.99, 659.25, 1046.5); else -> doubleArrayOf(392.0, 523.25, 659.25, 783.99) }
    Tones.notes(*(l.flatMapIndexed { i, f -> listOf(Tones.Note(0.35 + i * 0.17, f, f, 1.4, 0.11), Tones.Note(0.35 + i * 0.17, f / 2, f / 2, 1.0, 0.1, "tri")) } + l.takeLast(3).map { Tones.Note(0.4 + l.size * 0.17, it, it, 2.4, 0.11) }).toTypedArray()) }
  override fun build(e: El, a: App) { val t0 = since; val what = this.kind; e.box("fixed inset-0 z-[78] flex flex-col items-center justify-center overflow-hidden text-white") { modal = true; ltr = true; back = 0xff070b14.toInt(); val gold = 0xffe8c26a.toInt()
    fun at() = (SystemClock.uptimeMillis() - t0) / 1000f
    fun ease(x: Float) = x.coerceIn(0f, 1f).let { 1 - (1 - it) * (1 - it) * (1 - it) }
    box("absolute inset-0") { paint = { c, w, h -> val s = at(); if (what == "flag") { val p = Paint(); for ((i, col) in Fun_.FLAG.withIndex()) { p.color = col; p.alpha = 150; val k = ease((s - i * 0.12f) / 0.9f); if (i == 0) c.drawRect(0f, h - h * k, w * 0.25f, h, p) else { val y = h * (i - 1) / 3; c.drawRect(w * 0.25f, y, w * 0.25f + w * 0.75f * k, y + h / 3, p) } } }; if (what == "birthday") Fun_.confetti(c, w, h, s, 46, Fun_.ALL); if (what == "eid") Fun_.confetti(c, w, h, s, 46, Fun_.GOLD); a.spin() } }
    box("relative h-[17rem] w-[17rem]") { paint = { c, w, _ -> val s = at(); val p = Paint(Paint.ANTI_ALIAS_FLAG); c.save(); c.translate(w / 2, w / 2); c.scale(w / 120, w / 120); val moon = Fun_.path("M22 -36A42 42 0 1 0 36 22A34 34 0 1 1 22 -36Z"); val m = PathMeasure(moon, false); val part = Path(); m.getSegment(0f, m.length * ease(s / 1.1f), part, true); p.style = Paint.Style.STROKE; p.strokeWidth = 3f; p.color = gold; c.drawPath(part, p); p.style = Paint.Style.FILL; p.alpha = (255 * ease((s - 0.9f) / 0.6f)).toInt(); c.drawPath(moon, p)
      val k = ease((s - 0.6f) / 0.5f); if (k > 0) { p.color = Color.WHITE; c.translate(28f, -4f); c.rotate((1 - k) * 90); c.scale(k, k); c.translate(-28f, 4f); c.drawPath(Fun_.path("M28-16l4 9 10 1-8 6 3 10-9-6-9 6 3-10-8-6 10-1z"), p) }; c.restore() } }
    box("relative mt-[1.6rem] h-[8rem] w-[40rem]") { paint = { c, w, h -> val s = at(); val p = Paint(Pens.get("ui", 700, 6 * Look.rem, 0f, false)); p.color = Color.WHITE; var x = (w - p.measureText("YousufOS")) / 2; for ((i, ch) in "YousufOS".withIndex()) { val k = ease((s - 0.75f - i * 0.07f) / 0.5f); p.alpha = (255 * k).toInt(); c.drawText("$ch", x, h * 0.72f + (1 - k) * 2 * Look.rem, p); x += p.measureText("$ch") } } }
    if (words.isNotEmpty()) text(words, "relative mt-[0.6rem] text-center text-[2.4rem] font-semibold text-[#ffe3a0]", auto = true)
  } }
}

/** A drawn wallpaper that lives through the day: that day's own sunrise and prayer times, the moon as it is, the weather outside. */
object Sky {
  private fun x(s: String) = Color.parseColor(s); private class Tone(val top: Int, val mid: Int, val low: Int, val light: Float)
  private val NIGHT = Tone(x("#050b1c"), x("#0b1836"), x("#1a2a4d"), 0.08f); private val FAJR = Tone(x("#0c1a3c"), x("#2a3a68"), x("#6d5a7c"), 0.16f); private val RISE = Tone(x("#3d6aa3"), x("#e29a6b"), x("#ffd29a"), 0.55f); private val DAY = Tone(x("#2f78bd"), x("#74b2df"), x("#cfe6f1"), 1f); private val LATE = Tone(x("#3f7cb5"), x("#a9c4d3"), x("#f3dcae"), 0.88f); private val SET = Tone(x("#35407a"), x("#d0663f"), x("#ffb35c"), 0.42f); private val DUSK = Tone(x("#101a42"), x("#4a3a6e"), x("#a2587a"), 0.18f)
  private const val H = 3600000L
  /** Everything that stands still, for this minute. */
  fun paint(a: App, w: Int, h: Int): Bitmap {
    val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); val c = Canvas(b); val p = Paint(Paint.ANTI_ALIAS_FLAG); val now = System.currentTimeMillis(); val s = a.times.today; val code = a.weather?.code ?: 0
    val stops = listOf(s[0] - H * 7 / 10 to NIGHT, s[0] to FAJR, s[1] to RISE, s[1] + H * 13 / 10 to DAY, s[3] to DAY, s[4] - H * 12 / 10 to LATE, s[4] to SET, s[4] + H / 2 to DUSK, s[5] + H * 3 / 10 to NIGHT); var q = NIGHT
    for (i in 1 until stops.size) { val (t0, x0) = stops[i - 1]; val (t1, x1) = stops[i]; if (now in t0 until t1) { val k = (now - t0).toFloat() / (t1 - t0); q = Tone(Look.mix(x0.top, x1.top, k), Look.mix(x0.mid, x1.mid, k), Look.mix(x0.low, x1.low, k), x0.light + (x1.light - x0.light) * k) } }
    val clouds = if (code == 2) 2 else if (code >= 3) 4 else 0; val fog = code == 45 || code == 48; val wet = code in 51..67 || code in 80..82 || code >= 95; val grey = if (clouds > 2 || fog || wet) 0.45f else 0f; val dark = ((0.3f - q.light) / 0.22f).coerceIn(0f, 1f)
    fun g(v: Int) = Look.mix(v, if (q.light > 0.3f) x("#9aa7b3") else x("#151c28"), grey)
    fun sand(d: String, n: String) = Look.mix(x(n), x(d), q.light)
    c.scale(w / 1920f, h / 1080f); p.shader = LinearGradient(0f, 0f, 0f, 842f, intArrayOf(g(q.top), g(q.mid), g(q.low)), floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP); c.drawRect(0f, 0f, 1920f, 1080f, p); p.shader = null
    if (dark > 0) for (i in 0 until 110) { fun r(n: Int) = ((sin(i * 127.1 + n * 311.7) * 43758.5453) % 1 + 1) % 1
    p.color = Color.WHITE; p.alpha = (255 * (0.35 + r(4) * 0.65) * dark * (1 - grey)).toInt(); c.drawCircle((r(1) * 1920).toFloat(), (r(2) * 640).toFloat(), (0.7 + r(3) * 1.5).toFloat(), p) }
    fun across(t0: Long, t1: Long): Pair<Float, Float>? { val k = (now - t0).toFloat() / (t1 - t0); return if (k in -0.02f..1.02f) (8 + 84 * k) * 19.2f to (66 - 52 * sin(PI.toFloat() * k.coerceIn(0f, 1f))) * 10.8f else null }
    across(s[1], s[4])?.let { (sx, sy) -> p.shader = RadialGradient(sx, sy, 330f, intArrayOf(Look.fade(x("#fff3cf"), 0.95f * (1 - grey)), Look.fade(x("#ffe3a0"), 0.6f * (1 - grey)), 0x00ffd08a), floatArrayOf(0f, 0.12f, 1f), Shader.TileMode.CLAMP); c.drawCircle(sx, sy, 330f, p); p.shader = null; p.color = Look.fade(x("#fff6dc"), 1 - grey); c.drawCircle(sx, sy, 42f, p) }
    val ph = (((now - 947182440000L) / (29.530588853 * 24 * H)) % 1 + 1) % 1; val lit = (1 - cos(2 * PI * ph)) / 2; (if (now > s[5] - H) across(s[5] - H, s[0] + 24 * H) else across(s[5] - 25 * H, s[0]))?.let { (mx, my) -> if (lit > 0.02 && dark > 0) { c.save(); c.translate(mx, my); p.color = Look.fade(Color.WHITE, 0.05f * dark); c.drawCircle(0f, 0f, 46f, p); c.rotate(-28f); val k = cos(2 * PI * ph); val out = if (ph < 0.5) 1 else 0; val rx = abs(k) * 40; p.color = Look.fade(x("#f6f0dc"), dark); c.drawPath(PathParser.createPathFromPathData("M0 -40A40 40 0 0 $out 0 40A${"%.2f".format(java.util.Locale.US, max(0.01, rx))} 40 0 0 ${if (k > 0) 1 - out else out} 0 -40Z")!!, p); c.restore() } }
    val cl = Look.fade(Look.mix(x("#1f2a40"), Color.WHITE, 0.12f + q.light * 0.8f), 0.8f); for (v in listOf(floatArrayOf(260f, 210f, 1f), floatArrayOf(1180f, 150f, 1.25f), floatArrayOf(720f, 320f, 0.8f), floatArrayOf(1600f, 290f, 1.05f)).take(clouds)) { c.save(); c.translate(v[0] + sin(now / 6e5 + v[0]).toFloat() * 60, v[1]); c.scale(v[2], v[2]); val u = Path(); u.addOval(-150f, -34f, 150f, 34f, Path.Direction.CW); for (o in listOf(floatArrayOf(-50f, -26f, 66f, 44f), floatArrayOf(38f, -38f, 84f, 56f))) u.op(Path().apply { addOval(o[0] - o[2], o[1] - o[3], o[0] + o[2], o[1] + o[3], Path.Direction.CW) }, Path.Op.UNION); p.color = cl; c.drawPath(u, p); c.restore() }
    p.color = Look.mix(g(q.low), if (q.light > 0.3f) x("#8a6a55") else x("#0a1022"), 0.55f); c.save(); c.translate(0f, 6f); for (d in listOf("M1180 742v-40h26v-52h34v52h40v-24h52v64z", "M1224 648v-8h8v-10h6v10h6v8z", "M1370 742v-46h22c4-30 26-42 38-54 12 12 34 24 38 54h22v46z", "M1427 642v-16h6v16z", "M1506 742v-128l7-20 7 20v128z", "M1545 742v-30h58v-20h30v50z", "M1700 742v-34h40v-46h30v46h46v34z") + listOf(1130, 1664, 1850, 1086).map { "M$it 742q4-40 0-74q-26-6-34 14q6-26 34-20q-14-18-34-10q20-20 38 4q14-26 40-10q-22 0-36 12q28-8 36 16q-16-14-38-6q4 38 0 74z" }) c.drawPath(Fun_.path(d), p); c.restore()
    p.shader = LinearGradient(0f, 700f, 0f, 1080f, sand("#e3b883", "#1b2238"), sand("#c48f56", "#121829"), Shader.TileMode.CLAMP); c.drawPath(Fun_.path("M0 756C260 690 430 716 660 742S1130 770 1380 736 1770 716 1920 742V1080H0z"), p); p.shader = null; p.color = sand("#cf9558", "#121829"); c.drawPath(Fun_.path("M0 850C300 770 520 806 820 850S1390 878 1920 800V1080H0z"), p); p.color = Look.fade(sand("#e8bd87", "#1c2540"), 0.8f); c.drawPath(Fun_.path("M0 850C300 770 520 806 820 850C560 846 320 830 0 916z"), p)
    p.shader = LinearGradient(0f, 900f, 1920f, 1080f, sand("#d89f62", "#151c30"), sand("#94602f", "#080c18"), Shader.TileMode.CLAMP); c.drawPath(Fun_.path("M0 1010C420 900 760 960 1100 984S1680 934 1920 900V1080H0z"), p); p.shader = null; if (fog) { p.color = Look.fade(Look.mix(x("#2a3240"), x("#e4e7ea"), q.light), 0.45f); c.drawRect(0f, 0f, 1920f, 1080f, p) }
    return b
  }
  fun falls(a: App): Int { val c = a.weather?.code ?: 0; return if (c in 71..77) 2 else if (c in 51..67 || c in 80..82 || c >= 95) 1 else 0 }
}

/** How fast this TV is: it walks through its own pages and measures. */
class SpeedTest(private val a: App) : Sheet() {
  override val any = false; private var step = 0; private val times = ArrayList<Long>(); private var last = 0L; private var said = ""; private val pages = listOf("home", "apps", "prayer", "news", "settings", "home")
  private var worst = 0L; private var press = ArrayList<Long>()
  override fun shown() { a.later("speed", 600) { next() } }
  private fun next() { if (!a.sheets.contains(this)) return; if (step >= pages.size * 4) return done(); val p = pages[step / 4]; val t0 = SystemClock.uptimeMillis(); if (step % 4 == 0) a.go(p, ""); a.measure { val d = SystemClock.uptimeMillis() - t0; press.add(d); worst = max(worst, d) }; step++; a.later("speed", 450) { next() } }
  private fun done() { val l = times.sorted(); val fps = if (l.isEmpty()) 0 else (1000 / max(1L, l[l.size / 2])).toInt(); val slow = (l.lastOrNull() ?: 0).toInt(); val mid = press.sorted().let { if (it.isEmpty()) 0 else it[it.size / 2].toInt() }
    a.o.set("speed", JSONObject(a.o.obj("speed").toString()).put(a.version, JSONObject().put("fps", fps).put("slow", slow).put("step", mid).put("worst", worst.toInt()))); said = "$fps fps · ${a.t("longest pause {n} ms", "n" to slow)} · ${a.t("a press takes {n} ms", "n" to mid)}"; a.go("settings", ""); a.again() }
  override fun build(e: El, a: App) = with(e) { box("fixed inset-x-0 bottom-[3rem] z-[88] flex justify-center") { modal = true; box("glass-strong flex items-center gap-[1.4rem] rounded-[1.6rem] px-[2rem] py-[1.2rem] shadow-2xl") { icon("i:gauge", "h-[1.8rem] w-[1.8rem] text-accent"); text(said.ifEmpty { a.t("Measuring… {n}%", "n" to step * 100 / (pages.size * 4)) }, "text-[1.3rem] font-semibold"); button("speed:ok", "focus-row rounded-full bg-accent px-[1.4rem] py-[0.7rem] text-[1.1rem] font-semibold text-on-accent", { a.close() }) { first = true; text(a.t(if (said.isEmpty()) "Cancel" else "OK")) }
    if (said.isEmpty()) box("h-[1px] w-[1px]") { paint = { _, _, _ -> val n = SystemClock.uptimeMillis(); if (last > 0) times.add(n - last); last = n; a.spin() } } } } }.let {}
}
