package com.nyxel.yousufos.nest

import android.graphics.Paint
import org.json.JSONObject
import java.util.Calendar
import java.util.Date
import kotlin.math.PI
import kotlin.math.sin

/** Slowly larger and smaller, like breathing. */
private fun El.breathe(a: App, size: String, back: String, inside: El.() -> Unit) = box("relative flex $size items-center justify-center") {
  val col = Look.accent; box("absolute inset-0") { paint = { c, w, h -> val k = 0.5f + 0.5f * sin(System.currentTimeMillis() % 4200 / 4200.0 * 2 * PI).toFloat(); val p = Paint(Paint.ANTI_ALIAS_FLAG); p.color = Look.fade(col, 0.10f + 0.10f * k); c.drawCircle(w / 2, h / 2, w / 2 * (0.94f + 0.08f * k), p); a.spin() } }
  box("absolute inset-0 rounded-full $back"); inside()
}

/** The time for a prayer: over everything, with the Adhan and the dua after it. */
class AdhanScreen(private val a: App, private val i: Int, private val at: Long, private val iftar: Boolean) : Sheet() {
  override val z = 9
  private val o = a.o; private var clip: Clip? = null; private var playing = false; private var dua = false; private var over = false
  private val src = ArrayDeque<String>()
  override fun shown() {
    a.tv.adhanBegin(); a.recite.pause()
    val v = o.str("adhan.voice").let { if (it in OWN) it else "makkah" }; val music = java.io.File(android.os.Environment.getExternalStorageDirectory(), "Music/Adhan")
    fun file(p: java.io.File) { if (p.canRead()) src.add(p.path) }
    if (v == "custom" && o.str("adhan.customPath").isNotEmpty()) file(java.io.File(o.str("adhan.customPath").replace("~", android.os.Environment.getExternalStorageDirectory().path)))
    if (i == 0 && o.on("adhan.useFajrFile", true)) { file(java.io.File(music, "fajr.mp3")); src.add("asset:///adhan/fajr.mp3") }
    file(java.io.File(music, "$v.mp3")); src.add("asset:///adhan/${OWN[v]}.mp3"); next()
  }
  private val loud get() = o.num("adhan.volume", 0.8).toFloat()
  private fun next() { if (over) return; val s = src.removeFirstOrNull() ?: return a.later("adhan", 60000) { say() }; clip = Clip(a.tv.ctx(), loud) { ok -> playing = false; if (ok) { src.clear(); a.again(); a.later("adhan", if (o.on("adhan.dua", true)) 1500 else 4000) { say() } } else next() }.also { it.began = { playing = true; a.again() }; it.play(s) } }
  private fun say() {
    if (over) return; if (!o.on("adhan.dua", true)) return a.shut(this)
    playing = false; dua = true; a.again(); val v = o.str("adhan.duaVoice").ifEmpty { "kareem" }
    // How long it stays (Settings); 0: until OK. Without a voice there's time to read it first.
    val stay = o.num("adhan.duaStay", 5.0).toLong() * 1000; fun leave(more: Long) { if (!over && stay > 0) a.later("adhan", stay + more) { a.shut(this) } }
    if (v == "off") leave(20000) else a.brain.dua(v) { leave(0) }
  }
  override fun gone() { over = true; a.later("adhan", 0) {}; clip?.stop(); a.brain.hushDua(); a.tv.adhanDone(o.on("adhan.resumeMedia", true)); a.brain.prayed() }
  override fun build(e: El, a: App) = with(e) { val t = a.t; val night = i == 0 || i >= 4; val w = a.o.list("walls").objects(); val z = w.filter { Regex("sheikh zayed", RegexOption.IGNORE_CASE).containsMatchIn(it.optString("title")) }; val bg = z.firstOrNull { it.optBoolean("night") == night } ?: z.firstOrNull() ?: w.first { it.optString("category") == "mosques" }
    box("fixed inset-0 z-[85] overflow-hidden bg-black text-white") { modal = true
      box("absolute inset-0 opacity-75") { picture(bg.getString("src"), "h-full w-full object-cover") }
      box("absolute inset-0 bg-gradient-to-b from-black/50 via-black/40 to-black/90")
      box("relative flex h-full flex-col items-center justify-center text-center") {
        breathe(a, "h-[7rem] w-[7rem]", "ring-1 ring-accent/50") { icon("i:mosque", "h-[3.6rem] w-[3.6rem] text-accent").share = 1.5f }
        if (dua) { text(t(Times.EN[i]), "mt-[2rem] text-[3.2rem] font-bold leading-none tracking-tight")
          box("mt-[2.2rem] flex w-[78rem] flex-col items-center rounded-[1.8rem] bg-black/40 px-[3rem] py-[2rem] text-center ring-1 ring-accent/40") { text(t("Dua after the Adhan"), "text-[1rem] font-bold uppercase tracking-[0.2em] text-accent"); text(Brain.DUA, "quran mt-[0.8rem] w-full text-center text-[3rem] leading-[1.8]") } }
        else { text(t(Times.EN[i]), "mt-[2rem] text-[6.5rem] font-bold leading-none tracking-tight"); text("حان الآن موعد أذان ${Times.AR[i]}", "arabic mt-[1rem] text-center text-[3rem] font-semibold text-accent")
          text("${t("The Adhan has begun")} · ${a.time(at)}", "mt-[1.2rem] text-[1.8rem] text-white/75"); text(a.o.str("location.label"), "mt-[0.4rem] text-[1.2rem] text-white/50") }
        if (iftar) box("mt-[2rem] flex max-w-[60rem] flex-col items-center rounded-[1.6rem] bg-black/35 px-[2.4rem] py-[1.2rem] text-center ring-1 ring-accent/40") { text("${t("Iftar time")} · ${t("Dua for breaking the fast")}", "text-[1rem] font-bold uppercase tracking-[0.2em] text-accent"); text(a.o.data("ramadan").getJSONObject("iftar").getString("ar"), "quran mt-[0.4rem] text-center text-[2.4rem] leading-[1.7]") }
        if (playing) box("mt-[2.5rem] h-[2.2rem] w-[5.6rem]") { val col = Look.accent; paint = { c, _, h -> val p = Paint(Paint.ANTI_ALIAS_FLAG); p.color = col; val r = Look.rem; for (k in 0..8) { val s = 0.45f + 0.55f * (0.5f + 0.5f * sin(System.currentTimeMillis() % 100000 / 1000.0 * 2 * PI / (1.2 + k % 4 * 0.35) + k).toFloat()); c.drawRoundRect(k * 0.65f * r, h * (1 - s), k * 0.65f * r + 0.35f * r, h, r * 0.17f, r * 0.17f, p) }; a.spin() } }
        button("adhan:close", "focus-row mt-[3rem] rounded-full border border-white/25 bg-white/10 px-[2.4rem] py-[1rem] text-[1.25rem] font-semibold", { a.close() }) { first = true; text(t(if (dua) "Close" else if (playing) "Stop Adhan" else "Dismiss")) }
      }
    }
  }.let {}
  private companion object { val OWN = mapOf("makkah" to "makkah", "madinah" to "madinah", "mishary" to "mishary", "dubai" to "dubai", "sheikhzayed" to "dubai", "custom" to "makkah") }
}

/** A reminder over everything: what's playing pauses, it rings, and it stays until OK. */
class NoteScreen(private val a: App, private val n: JSONObject, private val at: Long) : Sheet() {
  override val z = 8; private var over = false
  private fun ring() { if (over) return; if (a.sheets.lastOrNull() === this) { val v = maxOf(0.6, a.o.num("adhan.volume", 0.8)); for (k in 0..2) a.later("ring$k", k * 900L) { if (!over) Tones.chime(v) } }; a.later("ring", 60000) { ring() } }
  override fun shown() { a.tv.adhanBegin(); a.recite.pause(); if (n.opt("sound") != false) ring(); a.later("note:${hashCode()}", 30 * 60000L) { a.shut(this) } }
  override fun gone() { over = true; a.later("ring", 0) {}; a.tv.adhanDone(true); a.brain.touched() }
  override fun back(a: App) = true
  override fun build(e: El, a: App) = with(e) {
    box("fixed inset-0 z-[84] flex flex-col items-center justify-center px-[6rem] text-center text-white") { modal = true; back = Grad(0f, intArrayOf(0xff243b4a.toInt(), 0xff0b1216.toInt()), floatArrayOf(0f, 0.7f), oval = true)
      breathe(a, "h-[9rem] w-[9rem]", "ring-1 ring-accent/60") { icon("i:bell-ring", "h-[4.8rem] w-[4.8rem] text-accent").share = 1.6f }
      text(a.time(at), "mt-[1.6rem] text-[2.6rem] font-semibold text-white/70"); text(a.t(n.optString("text")), "mt-[0.6rem] max-w-[92rem] text-center text-[6.4rem] font-bold leading-[1.2]", auto = true)
      button("note:ok", "mt-[4rem] rounded-full bg-white/15 px-[5rem] py-[1.4rem] text-[2.8rem] font-bold focus:bg-white focus:text-black", { a.close() }) { first = true; text(a.t("OK, done")) }
    }
  }.let {}
}

/** Nothing pressed for a while: photos, a clock or the next prayer. Any key ends it. */
class Saver(private val a: App, private val mode: String) : Sheet() {
  override val z = 5; override val any = true
  private var x = 0f; private var y = 0f; private var n = 0
  override fun shown() { a.saver = mode; move() }
  override fun gone() { a.saver = ""; a.brain.touched() }
  private fun move() { val r = if (mode == "photos") 1.5f else 5f; x = (Math.random().toFloat() * 2 - 1) * r; y = (Math.random().toFloat() * 2 - 1) * r; a.again(); if (a.saver.isNotEmpty()) a.later("drift", 60000) { move() } }
  override fun build(e: El, a: App) = with(e) { val t = a.t; val o = a.o; val c = a.cal; val h = c.get(Calendar.HOUR_OF_DAY); val time = "${if (o.on("clock24")) "%02d".format(java.util.Locale.US, h) else "${if (h % 12 == 0) 12 else h % 12}"}:${"%02d".format(java.util.Locale.US, c.get(Calendar.MINUTE))}"
    val vw = Look.wide / Look.rem / 100; val dx = x * vw; val dy = y * vw * 0.56f; val way = (if (dx < 0) "me-[${-dx * 2}rem]" else "ms-[${dx * 2}rem]") + " " + (if (dy < 0) "mb-[${-dy * 2}rem]" else "mt-[${dy * 2}rem]")
    box("fixed inset-0 z-[80] overflow-hidden text-white ${if (mode == "photos") "" else "bg-black"}") { modal = true
      when (mode) {
        "photos" -> { box("absolute inset-0 bg-gradient-to-t from-black/70 via-transparent to-black/20")
          box("absolute bottom-[4rem] start-[4.5rem] end-[4.5rem] flex items-end justify-between") { box { text(t("United Arab Emirates"), "text-[1rem] font-semibold uppercase tracking-[0.2em] text-white/60"); text(a.photo?.first ?: "", "mt-[0.4rem] text-[2.6rem] font-semibold tracking-tight") }
            box("flex flex-col items-end") { text(time, "tabular text-[5rem] leading-none").wish = 200; text(Bits.hijri(a), "mt-[0.5rem] text-[1.2rem] text-white/70") } } }
        "prayer" -> box("flex h-full flex-col items-center justify-center") { box("flex flex-col items-center $way") { val q = a.times
          box("flex items-center gap-[0.8rem] text-[1.3rem] font-semibold uppercase tracking-[0.25em] text-white/55") { icon("i:mosque", "h-[1.8rem] w-[1.8rem]"); text(t("Next prayer")) }
          text(t(Times.EN[q.next]), "mt-[1.2rem] text-[7rem] font-bold leading-none tracking-tight text-accent"); text(Times.AR[q.next], "arabic mt-[0.8rem] text-center text-[2.4rem] text-white/70")
          val s = maxOf(0L, q.nextAt - System.currentTimeMillis()) / 1000; text("%d:%02d:%02d".format(java.util.Locale.US, s / 3600, s / 60 % 60, s % 60), "tabular mt-[2rem] text-[5.5rem] leading-none text-white/90").wish = 200
          text("${t("Remaining")} · ${a.time(q.nextAt)} · $time", "mt-[0.8rem] text-[1.4rem] text-white/50") }; a.later("saver", 1000 - System.currentTimeMillis() % 1000) { if (a.saver == "prayer") a.again() } }
        else -> box("flex h-full flex-col items-center justify-center") { box("flex flex-col items-center $way") { text(time, "tabular text-[13rem] leading-none tracking-[-0.04em] text-white/90").wish = 200
          box("mt-[1.5rem] flex items-center gap-[0.5rem] text-[1.6rem] text-white/60") { icon("i:map-pin", "h-[1.4rem] w-[1.4rem]"); text(t(o.str("location.label").substringBefore(','))) }; text(Bits.hijri(a).replace(" AH", ""), "mt-[0.6rem] text-[1.6rem] font-medium text-accent opacity-80") } }
      }
    }
  }.let {}
}

/** Pure black, until any key. */
class Dark(private val a: App) : Sheet() {
  override val z = 6; override val any = true
  override fun gone() { a.tv.keepScreenOn(true); a.brain.touched() }
  override fun build(e: El, a: App) { e.box("fixed inset-0 z-[82] bg-black") { modal = true } }
}

/** Once a day: the date, the weather, the prayer times and a hadith. */
class Morning(private val a: App) : Sheet() {
  override val z = 4; override val any = true
  override fun shown() { a.later("morning", maxOf(1, a.o.int("morning.minutes", 10)) * 60000L) { a.shut(this) } }
  override fun gone() = a.brain.touched()
  override fun build(e: El, a: App) = with(GuideHome) { with(e) { val t = a.t; val c = a.cal; val h = c.get(Calendar.HOUR_OF_DAY); val l = a.o.list("hadith"); val x = l.getJSONObject(ClassicHome.day(a) % l.length()); val card = "rounded-[1.6rem] bg-white/[0.06] ring-1 ring-white/10"
    box("fixed inset-0 z-[78] flex flex-col px-[6rem] py-[4.5rem] text-white") { modal = true; back = Grad(180f, intArrayOf(0xff2a2416.toInt(), 0xff07080b.toInt()), floatArrayOf(0f, 0.7f))
      box("flex items-center gap-[1rem] text-accent") { icon("i:sunrise", "h-[2.6rem] w-[2.6rem]"); text(t(if (h < 12) "Good morning" else if (h < 17) "Good afternoon" else "Good evening"), "text-[1.5rem] font-semibold") }
      text(a.time(a.clock), "tabular mt-[1rem] text-[7rem] leading-none").wish = 200; text(t.date(Date(a.clock), "EEEEdMMMMyyyy"), "mt-[1rem] text-[2rem] font-semibold"); text(Bits.hijri(a), "text-[1.5rem] text-accent")
      box("mt-[2.4rem] flex min-h-0 flex-1 gap-[2.4rem]") {
        box("flex w-[44rem] flex-col gap-[1.4rem]") {
          if (a.o.on("showWeather", true)) a.weather?.let { w -> box("$card p-[1.6rem]") { weather(a, w) } }
          box("$card p-[1.6rem]") { text(t("Prayer times today"), "mb-[0.8rem] text-[1rem] font-bold uppercase tracking-[0.18em] text-white/50")
            box("grid grid-cols-3 gap-[0.8rem]") { for (i in 0..5) box("rounded-[1rem] px-[1rem] py-[0.7rem] ${if (a.times.next == i && !a.times.isTomorrow) "bg-accent text-on-accent" else "bg-white/[0.06]"}") { text(t(Times.EN[i]), "text-[1rem] font-semibold opacity-80"); text(a.time(a.times.today[i]), "tabular text-[1.6rem] font-bold") } } }
        }
        box("$card flex min-w-0 flex-1 flex-col justify-center p-[2.4rem]") { text(t("Today's hadith"), "text-[1rem] font-bold uppercase tracking-[0.18em] text-white/50"); text(x.getString("ar"), "arabic mt-[1.2rem] text-[2.4rem] leading-[1.7]"); if (t.lang != "ar") text(x.getString("en"), "mt-[1rem] text-[1.35rem] leading-relaxed text-white/75"); text("— ${x.getString("ref")}", "mt-[1rem] text-[1.05rem] text-white/45") }
      }
      text(t("Any button closes this"), "mt-[1.6rem] text-center text-[1.05rem] text-white/40")
    }
  } }.let {}
}

/** The Kids profile's time is up, or it's bedtime. */
class KidsLock(private val why: String) : Sheet() {
  override val z = 7; override fun back(a: App) = true
  override fun build(e: El, a: App) = with(e) { val t = a.t; val bed = why == "bedtime"
    fun ask(more: Boolean) = a.ask(PinPad(t("Parent PIN"), t(if (more) "Adds 30 minutes" else "Back to the full YousufOS")) { p -> (p == a.o.str("kids.pin")).also { if (it) { a.close(); if (more) a.o.set("kids.unlockUntil", System.currentTimeMillis() + 30 * 60000L) else { a.o.set("kids.active", false); a.say(t("Kids profile is off")) }; a.brain.soon() } } })
    box("fixed inset-0 z-[70] flex flex-col items-center justify-center text-center text-white") { modal = true; back = Grad(0f, intArrayOf(0xff283a6b.toInt(), 0xff0b0f1d.toInt()), floatArrayOf(0f, 1f), oval = true)
      box("flex h-[8rem] w-[8rem] items-center justify-center rounded-full bg-white/10 ring-1 ring-white/25") { icon(if (bed) "i:moon" else "i:timer", "h-[4rem] w-[4rem] text-amber-200") }
      text(t(if (bed) "Bedtime!" else "Time's up for today!"), "mt-[2rem] text-[4.5rem] font-bold leading-none"); text(t(if (bed) "Sleep well. See you tomorrow, insha'Allah." else "Great watching! Time to play, read or help at home."), "mt-[1rem] max-w-[50rem] text-center text-[1.6rem] text-white/75")
      box("mt-[3rem] flex gap-[1.2rem]") { val k = "focus-row rounded-full bg-white/15 px-[2rem] py-[1rem] text-[1.2rem] font-semibold"; button("kids:more", k, { ask(true) }) { first = true; text(t("Parent: 30 more minutes")) }; button("kids:exit", k, { ask(false) }) { text(t("Parent: leave the Kids profile")) } }
    }
  }.let {}
}

/** "Your team plays in 15 minutes", with a way to the channel. It leaves by itself. */
class MatchSoon(private val m: JSONObject) : Sheet() {
  private lateinit var a: App
  override fun build(e: El, a: App) = with(e) { val t = a.t; this@MatchSoon.a = a; val own = a.o.obj("matches.channels").optJSONObject(m.optString("league")); val usual = Football.usual(m.optString("league")); val left = maxOf(0, Math.ceil((m.optLong("at") - System.currentTimeMillis()) / 60000.0).toInt())
    fun El.logo(k: String) { val s = m.optJSONObject(k)?.optString("logo") ?: ""; if (s.isNotEmpty()) picture(s, "h-[8rem] w-[8rem] object-contain") }
    box("fixed inset-0 z-[70] flex items-center justify-center bg-black/65") { modal = true; box("glass-strong flex w-[70rem] flex-col items-center rounded-[1.8rem] px-[3.6rem] py-[3.2rem] text-center shadow-2xl") {
      box("flex items-center gap-[4rem]") { ltr = true; logo("home"); text(a.time(m.optLong("at")), "tabular text-[2.4rem] font-bold text-accent"); logo("away") }
      text(Football.name(m, t.lang), "mt-[1.4rem] text-center text-[3rem] font-bold leading-tight", auto = true); text("${if (left > 0) t("Starts in {n} min", "n" to left) else t("Starting now")} · ${t(m.optString("league"))}", "mt-[0.6rem] text-center text-[1.7rem] text-ink-dim")
      if (own == null && usual.isNotEmpty()) text(t("Usually on {name}", "name" to usual), "mt-[0.3rem] text-center text-[1.4rem] text-ink-dim")
      box("mt-[2rem] flex gap-[1.2rem]") { val k = "focus-row rounded-[1.6rem] px-[2.8rem] py-[1.1rem] text-[1.9rem] font-bold"; if (own != null) button("match:watch", "$k bg-accent text-on-accent", { a.close(); a.channel(own) }) { first = true; text(t("Watch on {name}", "name" to own.optString("name"))) }; button("match:ok", "$k bg-ink/10", { a.close() }) { first = own == null; text(t("OK")) } }
    } }
  }.let {}
}

/** There's a new version: now, later, or not this one. Nothing is installed without a yes. */
class UpdateAsk(private val a: App, private val version: String) : Sheet() {
  override fun build(e: El, a: App) = with(e) { val t = a.t
    box("fixed inset-0 z-[70] flex items-center justify-center bg-black/65") { modal = true; box("glass-strong flex w-[58rem] flex-col items-center rounded-[1.8rem] px-[3.6rem] py-[3rem] text-center shadow-2xl") {
      icon("i:download", "h-[3.6rem] w-[3.6rem] text-accent"); text(t("A new version is here"), "mt-[1.2rem] text-center text-[2.4rem] font-bold"); text("YousufOS $version", "tabular mt-[0.4rem] text-center text-[1.5rem] text-ink-dim")
      text(t("YousufOS closes for about a minute while it updates."), "mt-[0.8rem] text-center text-[1.3rem] text-ink-dim")
      val k = "focus-row rounded-[1.4rem] px-[2.2rem] py-[1rem] text-[1.5rem] font-bold"
      box("mt-[2rem] flex gap-[1.2rem]") { button("ask:later", "$k bg-ink/10", { a.close() }) { first = true; text(t("Later")) }; button("ask:now", "$k bg-accent text-on-accent", { a.close(); a.brain.update() }) { text(t("Update now")) }
        button("ask:skip", "$k bg-ink/10", { a.o.set("updates.skip", version); a.close() }) { text(t("Skip this version")) } }
    } }
  }.let {}
}

/** Updates, on the whole screen: how far it is, and what's new. */
class UpdateScreen(private val a: App) : Sheet() {
  private val u = a.updates
  override fun shown() { if (!u.busy) look() }
  private fun look() { a.o.set("updates.lastCheck", System.currentTimeMillis()); u.look() }
  override fun build(e: El, a: App) = with(e) { val t = a.t; val part = if (u.total > 0) minOf(1f, u.done.toFloat() / u.total) else 0f; val busy = u.phase == "download" || u.phase == "install"; val whole = if (u.phase == "install") 1f else part; val fresh = u.phase in setOf("available", "download", "install") || u.phase == "failed" && u.release != null && u.latest != a.version
    val things = u.news?.sumOf { v -> v.groups.sumOf { it.second.size } } ?: 0; val at = if (busy) minOf(things - 1, (whole * things).toInt()) else -1; val now = System.currentTimeMillis(); val left = if (u.phase == "download" && part > 0.04f) Math.round((now - u.began) / part * (1 - part) / 1000).toInt() else 0
    fun mb(n: Long) = "%.${if (n < 10485760) 1 else 0}f".format(java.util.Locale.US, n / 1048576.0)
    box("fixed inset-0 z-[72] flex gap-[5rem] overflow-hidden py-[4.5rem] pe-[4.5rem] ps-[5.5rem] text-ink") { modal = true; back = Grad(135f, intArrayOf(Look.mix(Look.canvas, Look.accent, 0.13f), Look.canvas), floatArrayOf(0f, 0.6f))
      box("flex w-[44rem] shrink-0 flex-col") {
        box("flex items-center gap-[1rem] text-accent") { icon("i:logo", "h-[2.6rem] w-[2.6rem]"); text(t("Updates"), "text-[1.7rem] font-bold tracking-tight text-ink") }
        text(if (fresh) u.latest else a.version, "tabular mt-[3.4rem] text-[9.5rem] leading-[0.95] tracking-[-0.045em]").wish = 200
        text(when (u.phase) { "checking" -> t("Looking for a new version…"); "none" -> t("Up to date"); "available" -> t("A new version is here"); "download" -> t("Downloading the update…"); "install" -> t("Installing. YousufOS closes and opens again by itself."); "failed" -> t(if (u.release != null) "The update didn't install" else "Couldn't look for updates"); else -> "" }, "mt-[1.4rem] text-[1.9rem] font-semibold")
        text(if (u.phase == "failed") u.error else if (fresh) t("This TV has {version}", "version" to a.version) else "", "mt-[0.4rem] min-h-[1.9rem] text-[1.25rem] text-ink-dim")
        if (fresh && u.phase != "failed") {
          box("mt-[2.4rem] h-[1.1rem] overflow-hidden rounded-full bg-ink/12") { box("h-full w-[${whole * 100}%] rounded-full bg-accent") }
          box("tabular mt-[0.9rem] flex justify-between text-[1.2rem]") { text("${(whole * 100).toInt()}%", "font-bold"); text((if (u.total > 0) t("{done} of {total} MB", "done" to mb(u.done), "total" to mb(u.total)) else "") + if (left > 2) " · ${if (left > 90) t("about {n} min left", "n" to Math.round(left / 60f)) else t("about {n} s left", "n" to left)}" else "", "text-ink-dim") }
          val where = if (u.phase == "install") 3 else if (u.phase == "download") (if (part >= 1) 2 else 1) else 1
          box("mt-[2.2rem] flex flex-col gap-[0.9rem]") { for ((i, s) in listOf("Look for a new version", "Download it", "Check that it's complete and genuine", "Install it and open YousufOS again").withIndex()) box("flex items-center gap-[1rem] text-[1.3rem] ${if (i < where) "text-ink-dim" else if (i == where && busy) "font-semibold" else "text-ink-faint"}") {
            box("flex h-[2rem] w-[2rem] shrink-0 items-center justify-center rounded-full ${if (i < where) "bg-accent text-on-accent" else "border border-ink/25"}") { if (i < where) icon("i:check", "h-[1.3rem] w-[1.3rem]").share = 3f else if (i == where && busy) icon("i:loader-circle", "h-[1.4rem] w-[1.4rem]") }; text(t(s)) } }
        }
        if (u.phase == "failed") icon("i:circle-alert", "mt-[2rem] h-[4rem] w-[4rem] text-red-400")
        box("mt-auto flex gap-[1rem]") { val k = "focus-row flex items-center gap-[0.7rem] rounded-full px-[1.8rem] py-[0.9rem] text-[1.25rem] font-semibold"
          if (u.phase == "available") button("up:get", "$k bg-accent text-on-accent", { u.start() }) { first = true; icon("i:download", "h-[1.5rem] w-[1.5rem]"); text(t("Install the update")) }
          if (u.phase in setOf("none", "failed", "")) button("up:look", "$k bg-ink/10", { look() }) { first = true; icon("i:refresh-cw", "h-[1.5rem] w-[1.5rem]"); text(t("Look again")) }
          button("up:close", "$k bg-ink/10", { a.close() }) { first = busy || u.phase == "checking"; text(t(if (busy) "Carry on in the background" else "Close")) }
        }
      }
      box("flex min-w-0 flex-1 flex-col") { text(t(if (fresh) "What's coming" else "What's new"), "text-[1.7rem] font-bold tracking-tight"); var n = -1
        box("-mx-[1.2rem] mt-[1.2rem] min-h-0 flex-1 overflow-y-auto px-[1.2rem] pb-[4rem]") { key = "news"; if (u.news == null) text(if (u.phase == "failed") "" else t("Loading…"), "px-[1.2rem] text-[1.25rem] text-ink-dim")
          for (v in u.news ?: emptyList()) box("mb-[2.6rem]") { box("flex items-baseline gap-[1rem] px-[1.2rem]") { text(v.version, "tabular text-[1.5rem] font-bold text-accent"); text(v.date, "text-[1.1rem] text-ink-faint") }
            for ((title, items) in v.groups) box("mt-[1rem]") { if (title.isNotEmpty()) text(title, "px-[1.2rem] text-[1.3rem] font-bold", auto = true)
              for (x in items) { n++; val i = n; val got = at >= 0 && i < at; button("thing:$i", "focus-row mt-[0.3rem] flex w-full items-start gap-[1rem] rounded-[1rem] px-[1.2rem] py-[0.7rem] text-start text-[1.22rem] leading-[1.5] ${if (at < 0) "text-ink-dim" else if (i == at) "bg-ink/10 font-semibold text-ink" else if (got) "text-ink-dim" else "text-ink-faint"}", {}) {
                box("mt-[0.3rem] flex h-[1.3rem] w-[1.3rem] shrink-0 items-center justify-center") { if (got) icon("i:check", "h-[1.3rem] w-[1.3rem] text-accent") else box("h-[0.5rem] w-[0.5rem] rounded-full ${if (i == at) "bg-accent" else "bg-current opacity-50"}") }; text(x, "min-w-0 flex-1", auto = true) } } } }
        }
      }
    }
  }.let {}
}

/** An update that can't install by itself: what to do. */
class UpdateHelp(private val why: String, private val error: String) : Sheet() {
  override val z = 3
  override fun build(e: El, a: App) = with(e) { val t = a.t; val s = try { JSONObject(a.tv.installStatus()) } catch (_: Throwable) { JSONObject() }; val may = why == "permission" || !s.optBoolean("allowed", true) && why != "failed"; val shut = s.optBoolean("restricted")
    val steps = if (!may) listOf("Press “Install another way”: Android's own install screen opens. Press “Update” (or “Install”) there.") else if (shut) listOf("Press “Open the setting” below (or open the TV's Settings).", "Go to Device Preferences → Security & restrictions → Unknown sources.", "Turn it on for YousufOS, then come back and press “Try again”.") else listOf("Press “Open the setting” below.", "Find YousufOS in the list and turn on “Allow from this source” (also called “Install unknown apps”).", "Come back and press “Try again”.")
    box("fixed inset-0 z-[76] flex items-center justify-center bg-black/70") { modal = true; box("glass-strong w-[56rem] rounded-[1.8rem] p-[2.4rem] shadow-2xl") {
      box("flex items-center gap-[1rem] text-[1.6rem] font-bold") { icon("i:shield-alert", "h-[2rem] w-[2rem] text-accent"); text(t(if (may) "YousufOS needs permission to update itself" else "The update didn't install")) }
      text(if (may) t("This TV doesn't accept updates from apps outside the Play Store until you allow it once. This is a one-time setting.") else t("Android said: {error}", "error" to error.ifEmpty { "—" }), "mt-[0.8rem] text-[1.15rem] text-ink-dim")
      box("mt-[1.2rem] flex flex-col gap-[0.5rem] text-[1.15rem]") { for ((i, x) in steps.withIndex()) box("flex gap-[0.8rem]") { text("${i + 1}.", "font-bold text-accent"); text(t(x), "min-w-0 flex-1") } }
      box("mt-[1.8rem] flex gap-[0.9rem]") { val k = "focus-row flex items-center gap-[0.6rem] rounded-full px-[1.6rem] py-[0.8rem] text-[1.1rem] font-semibold"
        if (may) { button("help:open", "$k bg-accent text-on-accent", { a.tv.openSettings(if (shut) "security" else "installs") }) { first = true; icon("i:settings", "h-[1.3rem] w-[1.3rem]"); text(t("Open the setting")) }
          button("help:again", "$k bg-ink/10", { if (JSONObject(a.tv.installStatus()).optBoolean("allowed")) { a.close(); a.o.set("updates.lastCheck", 0); a.brain.soon() } else a.again() }) { text(t("Try again")) } }
        else button("help:other", "$k bg-accent text-on-accent", { a.close(); if (a.updates.file.isNotEmpty() && a.tv.installApkScreen(a.updates.file) == "permission") a.updateHelp("permission", "") }) { first = true; icon("i:download", "h-[1.3rem] w-[1.3rem]"); text(t("Install another way")) }
        button("help:later", "$k bg-ink/10", { a.close() }) { text(t("Later")) } }
    } }
  }.let {}
}

/** The first start: language, looks, city, what the TV has to allow, the dish, and whom it's for. */
class Setup(private val a: App) : Sheet() {
  override val z = 2; private var at = 0; private var note = ""; private val o = a.o
  private val steps = listOf("language", "look", "city", "allow") + (if (a.tuner) listOf("dish") else emptyList()) + "who"
  override fun back(a: App): Boolean { if (at > 0) go(at - 1); return true }
  private fun go(n: Int) { at = n; a.again(); a.focusIn("setup") }
  private fun done() { a.close(); o.set("setup.done", true); a.go("home", "") }
  private fun El.choice(k: String, icon: String, title: String, hint: String = "", on: Boolean = false, done: Boolean = false, start: Boolean = false, act: () -> Unit) = button("setup:$k", "focus-row flex w-full items-center gap-[1.4rem] rounded-[1.3rem] px-[1.6rem] py-[1.1rem] text-start ${if (on) "bg-accent/20 ring-1 ring-accent/60" else "bg-ink/5"}", act) { first = start
    icon(icon, "h-[2.2rem] w-[2.2rem] shrink-0 text-accent"); box("min-w-0 flex-1") { text(title, "text-[1.45rem] font-bold"); if (hint.isNotEmpty()) text(hint, "text-[1.05rem] opacity-70") }; if (done || on) icon("i:check", "h-[1.9rem] w-[1.9rem] shrink-0 text-emerald-400").share = 3f }
  override fun build(e: El, a: App) = with(e) { val t = a.t; val s = steps[at]; val last = at == steps.size - 1; val simple = o.on("simple.active")
    val (title, hint) = when (s) { "language" -> "Welcome to YousufOS" to "Choose your language"; "look" -> "How should it look?" to "Pick one now; Settings → Appearance changes it at any time"; "city" -> "Where are you?" to "For the prayer times and the weather"; "allow" -> "Two things to allow" to "The TV opens a page for each: switch YousufOS on there, then press Back"; "dish" -> "Satellite channels" to "If the dish cable is connected to this TV, its channels play right inside YousufOS"; else -> "Who is this TV for?" to "You can change it at any time in Settings" }
    box("fixed inset-0 z-[74] flex items-center justify-center text-ink") { modal = true; back = Grad(135f, intArrayOf(0xff20313c.toInt(), 0xff0a0f13.toInt()), floatArrayOf(0f, 0.7f))
      box("flex max-h-[94vh] w-[68rem] flex-col") {
        box("mb-[1.6rem] flex items-center gap-[1.2rem]") { icon("i:mosque", "h-[3.4rem] w-[3.4rem] text-accent").share = 1.5f; box { text(t(title), "text-[2.6rem] font-bold leading-tight tracking-tight"); text(t(hint), "text-[1.25rem] text-ink-dim") } }
        box("flex min-h-0 flex-1 flex-col gap-[0.7rem] overflow-y-auto px-[0.6rem] py-[0.5rem]") { key = "setup$at"; enter = "setup"
          when (s) {
            "language" -> for (l in o.list("languages").objects()) { val c = l.getString("code"); choice(c, "i:languages", l.optString("name"), on = o.str("language") == c, start = o.str("language") == c) { if (o.str("language") == c) go(at + 1) else { o.set("language", c); a.again() } } }
            "look" -> with(SettingsPage) { layouts(a) { go(at + 1) } }
            "city" -> { val c = Countries.find(o, o.str("location.country")); val ar = t.lang == "ar"; val cities = c.getJSONArray("cities").objects()
              fun put(c: JSONObject, x: JSONObject) { o.set("location", JSONObject(o.obj("location").toString()).put("mode", "manual").put("country", c.getString("code")).put("city", x.getString("name")).put("lat", x.getDouble("lat")).put("lng", x.getDouble("lng")).put("label", "${x.getString("name")}, ${c.optString("short").ifEmpty { Countries.name(c, false) }}")); a.tick(); a.again() }
              choice("country", "i:globe", Countries.name(c, ar), t("Press to change the country")) { a.ask(Countries("", null, { listOf(c.getString("code")) }) { x -> put(x, x.getJSONArray("cities").getJSONObject(0)); o.set("prayer.method", x.optString("method")) }) }
              choice("find", "i:locate-fixed", t("Find it automatically"), note.ifEmpty { t("From the internet connection") }) { a.web("action:detectLocation", null) { note = "$it"; a.again() } }
              box("flex flex-wrap gap-[0.6rem] pt-[0.5rem]") { val now = o.str("location.city"); for ((i, x) in cities.withIndex()) { val on = now == x.getString("name"); button("city:${x.getString("name")}", "focus-row flex items-center gap-[0.5rem] rounded-full px-[1.4rem] py-[0.7rem] text-[1.2rem] font-semibold ${if (on) "bg-accent text-on-accent" else "bg-ink/10"}", { put(c, x) }) { first = on || i == 0 && cities.none { it.getString("name") == now }; if (on) icon("i:map-pin", "h-[1.2rem] w-[1.2rem]"); text((if (ar) x.optString("ar") else "").ifEmpty { x.getString("name") }) } } } }
            "allow" -> { val i = try { JSONObject(a.tv.info()) } catch (_: Throwable) { JSONObject() }; val x = i.optBoolean("overlay"); val y = i.optBoolean("installs")
              choice("overlay", "i:layers", t("Show over other apps"), t("So the Adhan and reminders can come up over YouTube and Netflix"), done = x, start = !x) { a.tv.openSettings("overlay") }; choice("installs", "i:download", t("Install updates"), t("So YousufOS keeps itself up to date"), done = y, start = x && !y) { a.tv.openSettings("installs") } }
            "dish" -> { val may = Tv.allowed(a.tv.ctx()); val n = a.dish
              if (!may) choice("may", "i:satellite-dish", t("Allow the channel list"), t("YousufOS needs it to show the TV's channels"), start = true) { a.tv.tvPermission() } else choice("found", "i:tv", if (n > 0) t("{n} channels found", "n" to n) else t("No channels yet"), t(if (n > 0) "They're in Live TV, sorted" else "Scan once and they appear in Live TV"), done = n > 0, start = n > 0) { go(at + 1) }
              choice("scan", "i:radar", t("Scan for channels"), t("Choose Satellite, then Nilesat or Arabsat. It takes a few minutes"), start = may && n == 0) { a.tv.tvSetup() } }
            else -> { choice("all", "i:layout-grid", t("Everyone"), t("The whole of YousufOS: apps, Live TV, games, the Qur'an"), on = !simple, start = !simple) { o.set("simple.active", false) }; choice("simple", "i:armchair", t("Someone who just wants to watch"), t("Simple mode: a few big buttons and nothing to get lost in"), on = simple, start = simple) { o.set("simple.active", true) }
              val tv = o.str("startup.open") == "last"; choice("straight", "i:tv", t("Go straight to TV when it turns on"), t("Opens the last channel, like an ordinary receiver"), on = tv) { o.set("startup.open", if (tv) "home" else "last") } }
          }
        }
        box("mt-[1.4rem] flex items-center gap-[1rem] px-[0.6rem]") { button("setup:next", "focus-row rounded-full bg-accent px-[3rem] py-[0.9rem] text-[1.4rem] font-bold text-on-accent", { if (last) done() else go(at + 1) }) { text(t(if (last) "Start" else "Next step")) }
          if (at > 0) button("setup:back", "focus-row rounded-full bg-ink/10 px-[2rem] py-[0.9rem] text-[1.3rem] font-semibold", { go(at - 1) }) { text(t("Back")) }
          box("flex-1"); box("flex gap-[0.5rem]") { for (i in steps.indices) box("h-[0.6rem] rounded-full ${if (i == at) "w-[2rem] bg-accent" else "w-[0.6rem] bg-ink/25"}") }
          if (!last) button("setup:skip", "focus-row rounded-full px-[1.6rem] py-[0.9rem] text-[1.15rem] text-ink-dim", { done() }) { text(t("Skip setup")) } }
      }
    }
  }.let {}
}

/** "Report a bug": what's wrong, with the last 30 seconds of the screen. */
class BugReport(private val a: App, private val where: String) : Sheet() {
  private val before = a.reports.freeze(); private var step = "what"; private var clip = true; private var problem = ""; private var said = ""
  override fun gone() = a.reports.drop()
  fun answered(s: String): Boolean { if (step != "sent") return false; said = s; step = "seen"; a.again(); return true }
  private val seconds get() = before.optInt("seconds")
  private fun send(p: String) { problem = p; step = "sending"; a.again(); a.brain.report(p, where, before, "", clip && seconds > 0) { r -> step = if (r.optBoolean("sent")) (if (r.has("dm") || r.optBoolean("ntfy")) "sent" else "told") else if (r.optBoolean("saved")) "kept" else "failed"; a.again(); a.focusIn("bug") } }
  override fun build(e: El, a: App) = with(e) { val t = a.t; val ready = a.o.on("help.call"); val asking = ready && step == "what"
    val (icon, title, hint) = if (!ready) Triple("i:triangle-alert", t("Bug reports aren't set up yet"), t("Settings → Phone & Remote → Bug reports")) else when (step) { "what" -> Triple("i:bug", t("What's wrong?"), ""); "sending" -> Triple("i:loader-circle", t("Sending…"), if (clip && seconds > 0) t("The clip takes a few seconds.") else ""); "sent" -> Triple("i:check", t("Report sent"), t("This will tell you when someone answers.")); "told" -> Triple("i:check", t("Report sent"), "")
      "kept" -> Triple("i:check", t("Report saved"), t("It couldn't be sent, but it's on the phone panel: More → Bug reports.")); "seen" -> Triple("i:check", if (said.isNotEmpty()) "“$said”" else t("They saw your report"), if (said.isNotEmpty()) t("They wrote back") else ""); else -> Triple("i:triangle-alert", t("It couldn't be sent"), t("Check the internet connection, then try again.")) }
    box("fixed inset-0 z-[70] flex items-center justify-center bg-black/65") { modal = true; box("glass-strong flex w-[76rem] flex-col items-center rounded-[1.8rem] px-[3.6rem] py-[2.6rem] text-center shadow-2xl") {
      icon(icon, "h-[5.6rem] w-[5.6rem] ${if (step == "failed" || !ready) "text-red-400" else if (step == "seen") "text-emerald-400" else "text-accent"}").share = 1.7f; text(title, "mt-[1.4rem] text-center text-[3.2rem] font-bold leading-tight", auto = true); if (hint.isNotEmpty()) text(hint, "mt-[0.8rem] text-center text-[1.8rem] text-ink-dim")
      box("mt-[2.2rem] gap-[1.2rem] ${if (asking) "grid w-full grid-cols-2" else "flex"}") { enter = "bug"
        fun El.big(l: String, main: Boolean = false, act: () -> Unit) = button("bug:$l", "focus-row rounded-[1.6rem] px-[2.8rem] py-[1.2rem] text-center text-[2.1rem] font-bold ${if (main) "bg-accent text-on-accent" else "bg-ink/10"}", act) { first = main; text(t(l), "text-center") }
        if (!ready) big("Close", true) { a.close() } else if (step == "what") { for ((i, p) in Brain.PROBLEMS.withIndex()) big(p, i == 0) { send(p) }; big("Write it") { a.ask(Typing(t("What happened?"), saveLabel = "Send", arabic = t.lang == "ar") { if (it.isNotBlank()) send(it.trim().take(300)) }) } }
        else if (step == "failed") { big("Try again", true) { send(problem) }; big("Close") { a.close() } } else if (step != "sending") big("Close", true) { a.close() } else big("Hide", true) { a.close() }
      }
      if (asking && seconds > 0) button("bug:clip", "focus-row mt-[1.6rem] flex items-center gap-[1.2rem] rounded-[1.4rem] px-[2rem] py-[1rem] text-[1.6rem] text-ink-dim", { clip = !clip; a.again() }) { icon(if (clip) "i:video" else "i:video-off", "h-[2.2rem] w-[2.2rem] shrink-0 ${if (clip) "text-accent" else ""}"); text(if (clip) t("Sends the last {n} seconds of the screen too. Press to leave them out", "n" to seconds) else t("Without the last seconds of the screen. Press to add them")) }
    } }
  }.let {}
}
