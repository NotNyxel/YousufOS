package com.nyxel.yousufos.nest

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.nyxel.yousufos.Bridge
import com.nyxel.yousufos.Keys
import com.nyxel.yousufos.Pip
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Calendar
import java.util.Date

/**
 * What YousufOS does by itself: the Adhan and the reminders at their time, the
 * screensaver, the sleep timer, the Kids profile's minutes, matches, updates, the
 * doorbell, the channel the TV starts with; and what the remote's own buttons and
 * the settings ask for.
 */
class Brain(private val host: Host, private val a: App, private val act: com.nyxel.yousufos.MainActivity) {
  private val o = a.o; private val t get() = a.t; private val ui = Handler(Looper.getMainLooper()); private val dir = act.filesDir
  val sound = Ambient(act); private val fired = HashSet<String>(); private var closed = false
  private var last = SystemClock.uptimeMillis()
  /** Someone's there. */
  fun touched() { last = SystemClock.uptimeMillis() }
  private var prayer = 0L
  /** The Adhan's screen closed: nothing else comes up for a while. */
  fun prayed() { prayer = SystemClock.uptimeMillis(); touched() }
  /** Nobody is in the middle of something: the home screen, untouched for [minutes], and not just after the Adhan. */
  private fun calm(minutes: Int): Boolean { val n = SystemClock.uptimeMillis(); return !playing && !away && !Bridge.comingBack && !Bridge.adhanHold && (minutes >= 10 || a.page == "home") && a.sheets.all { it is Saver } && n - last > minutes * 60000L && (prayer == 0L || n - prayer > 15 * 60000L) }
  private var newer: Updates.Release? = null
  /** Someone said yes. */
  fun update() { val r = newer ?: return; host.sheet(UpdateScreen(a)); a.updates.start(r) }
  private inline fun <reified T : Sheet> open() = a.sheets.any { it is T }
  private val front get() = a.tv.front()
  /** A channel, a film or another app is on. */
  private val playing get() = Bridge.player != null || Bridge.tuner != null
  private val away get() = !Bridge.mainResumed && !playing

  private val tock = object : Runnable { override fun run() { if (closed) return; try { tick() } catch (e: Exception) { android.util.Log.w("YousufOS", "tick", e) }; ui.postDelayed(this, 5000) } }
  fun start() { ui.postDelayed(tock, 1500); begin() }
  fun soon() { ui.post { if (!closed) tick() } }
  fun close() { closed = true; ui.removeCallbacksAndMessages(null); sound.close(); clip?.stop(); poll = null }
  private fun bg(f: () -> Unit) { Thread { try { f() } catch (e: Exception) { android.util.Log.w("YousufOS", "brain", e) } }.apply { isDaemon = true; start() } }
  private fun phones(title: String, text: String, tags: String) { if (o.on("notify.enabled")) bg { Ntfy.post(o, title, text, tags) } }
  private fun loud() = o.num("adhan.volume", 0.8)

  // ------------------------------------------------------------- every five seconds
  private var minute = 0L; private var istighfar = 0L; private var takbir = 0L; private var lastDay = ""
  private fun tick() {
    val now = System.currentTimeMillis(); a.tick(now); val s = a.times
    if (o.on("adhan.enabled", true) && !open<AdhanScreen>()) for (i in PRAYERS) { val d = now - s.today[i]; if (d in 0..90000 && fired.add("${s.today[i]}")) {
      wake(); val iftar = a.ramadan != null && i == 4; host.sheet(AdhanScreen(a, i, s.today[i], iftar && o.on("ramadan.iftarDua", true)))
      if (iftar && o.on("ramadan.notify", true)) dua("iftar").let { phones(t("Iftar time"), "${it.getString("ar")}\n${t(it.getString("en"))}", "crescent_moon") } else if (o.on("notify.adhan", true)) phones(t("Adhan · {prayer}", "prayer" to t(Times.EN[i])), t("It's time for {prayer}.", "prayer" to t(Times.EN[i])), "mosque") } }
    notes(now); reminders(now); ramadan(now); saver(); ambient(); soonest()
    val m = now / 60000; if (m != minute) { minute = m; everyMinute(now) }
  }
  private fun dua(k: String) = o.data("ramadan").getJSONObject(k)
  /** The screen on, with nothing asleep over it. */
  private fun wake() { host.lose { it is Saver || it is Dark }; touched() }

  private fun everyMinute(now: Long) {
    kids(now); matches(now); morning(now); updates(now); a.fun_.count(now)
    val day = "${a.cal.get(Calendar.DAY_OF_YEAR)}"; if (day != lastDay) { lastDay = day; alarms(); fetchMatches() }
    if (now - fetched > 3 * 3600000L) fetchMatches()
    host.nightly()
  }

  // ------------------------------------------------------------- reminders at a set time
  private fun at(day: Calendar, time: String): Long { val (h, m) = time.ifEmpty { "08:00" }.split(":").map { it.toIntOrNull() ?: 0 }; return (day.clone() as Calendar).apply { set(Calendar.HOUR_OF_DAY, h); set(Calendar.MINUTE, m); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis }
  private fun once(n: JSONObject): Long { val d = n.optString("date").split("-").mapNotNull { it.toIntOrNull() }; if (d.size < 3) return 0; return at(Calendar.getInstance().apply { clear(); set(d[0], d[1] - 1, d[2]) }, n.optString("time")) }
  private fun isOn(n: JSONObject, at: Long): Boolean = n.opt("on") != false && (n.optString("date").isNotEmpty() || (n.optJSONArray("days")?.let { l -> (0 until l.length()).any { l.getInt(it) == Calendar.getInstance().apply { timeInMillis = at }.get(Calendar.DAY_OF_WEEK) - 1 } } ?: true))
  private fun notes(now: Long) {
    val l = o.arr("notes.list").objects(); if (l.isEmpty()) return; val today = Calendar.getInstance(); val gone = HashSet<String>()
    for (n in l) { val dated = n.optString("date").isNotEmpty(); val w = if (dated) once(n) else at(today, n.optString("time")); val d = now - w
      if (dated && d > LATE) { gone.add(n.optString("id")); continue }
      if (d >= 0 && d < (if (dated) LATE else 90000L) && isOn(n, w) && fired.add("note-${n.optString("id")}-$w")) { if (dated) gone.add(n.optString("id")); note(n, w) } }
    if (gone.isNotEmpty()) o.set("notes.list", JSONArray(l.filter { it.optString("id") !in gone }))
  }
  fun note(n: JSONObject, at: Long = System.currentTimeMillis()) { wake(); host.sheet(NoteScreen(a, n, at)) }
  /** Android wakes YousufOS for these even while another app is in front. */
  fun alarms() {
    val now = System.currentTimeMillis(); val out = ArrayList<Pair<Long, String>>()
    if (o.on("adhan.enabled", true)) for (i in PRAYERS) for (x in listOf(a.times.today[i], a.times.tomorrow[i])) if (x > now) out.add(x + 1000 to "adhan")
    for (k in 0..2) { val d = Calendar.getInstance().apply { add(Calendar.DATE, k) }; for (n in o.arr("notes.list").objects()) { val x = if (n.optString("date").isNotEmpty()) (if (k == 0) once(n) else 0) else at(d, n.optString("time")); if (x > now && isOn(n, x)) out.add(x + 1000 to "note") } }
    try { a.tv.setAlarms(JSONArray(out.distinct().sortedBy { it.first }.take(24).map { JSONObject().put("at", it.first).put("kind", it.second) }).toString()) } catch (_: Exception) {}
  }

  // ------------------------------------------------------------- istighfar, takbir, Ramadan
  class Banner(val title: String, val ar: String, val takbir: Boolean = false, val door: String? = null)
  private var clip: Clip? = null; private val unsay = Runnable { a.banner = null; clip?.stop(); clip = null; a.again() }
  private fun banner(b: Banner, ms: Long, audio: Boolean = false) {
    a.banner = b; a.again(); ui.removeCallbacks(unsay); ui.postDelayed(unsay, ms); clip?.stop(); clip = null
    if (audio) clip = Clip(act, loud().toFloat()) { ok -> if (ok) { ui.removeCallbacks(unsay); ui.postDelayed(unsay, 2500) } }.also { it.began = { ui.removeCallbacks(unsay); ui.postDelayed(unsay, 180000) }; it.play("asset:///adhan/takbir.mp3") }
  }
  private fun quiet(now: Long) = now >= a.times.today[5] + 3600000L || now < a.times.today[0]
  private fun eidNow(now: Long): String { val plus = o.int("prayer.hijriOffset"); val c = Calendar.getInstance().apply { timeInMillis = now }; val h = Hijri.of(c, plus); val q = Hijri.of((c.clone() as Calendar).apply { add(Calendar.DATE, 1) }, plus); val s = a.times.today
    if (q.month == 10 && q.day == 1 && now >= s[4] || h.month == 10 && h.day == 1 && now < s[2]) return "Eid al-Fitr"; if (h.month == 12 && h.day in 9..13 && !(h.day == 9 && now < s[0]) && !(h.day == 13 && now >= s[3])) return "Eid al-Adha"; return "" }
  /** The next one, also after YousufOS was started again (it would be the first one every time). */
  private fun istighfarNow() { val kept = act.getSharedPreferences("nest", 0); val line = kept.getInt("istighfar", 0); kept.edit().putInt("istighfar", (line + 1) % ISTIGHFAR.size).apply(); val p = ISTIGHFAR[line % ISTIGHFAR.size]; if (o.on("reminders.chime")) Tones.chime(loud()); banner(Banner("", p), 11000) }
  private fun takbirNow(eid: String) = banner(Banner("${t("Takbir")} · ${t(eid)}", TAKBIR, true), 20000, o.on("reminders.takbirSound", true))
  private fun reminders(now: Long) {
    if (a.banner != null || open<AdhanScreen>() || a.splash != null) return; if (istighfar == 0L) istighfar = now; if (takbir == 0L) takbir = now - 600000
    val busy = playing || away; val eid = if (o.on("reminders.takbir", true)) eidNow(now) else ""
    if (eid.isNotEmpty() && !busy && now - takbir >= o.int("reminders.takbirEvery", 10) * 60000L) { takbir = now; return takbirNow(eid) }
    if (o.on("reminders.istighfar") && now - istighfar >= o.int("reminders.istighfarEvery", 30) * 60000L) { istighfar = now; if (!busy && !(o.on("reminders.quietAtNight", true) && quiet(now))) istighfarNow() }
  }
  private fun ramadan(now: Long) { val r = a.ramadan ?: return; val before = o.int("ramadan.suhoorMinutes", 30); fun within(x: Long) = now - x in 0..89999
    val alarm = r.suhoor - before * 60000L; val nt = o.on("ramadan.notify", true)
    if (o.on("ramadan.suhoorAlarm", true) && within(alarm) && fired.add("suhoor-$alarm")) { wake(); suhoor(before, 60000); if (nt) dua("suhoor").let { phones(t("Suhoor ends in {m} min", "m" to before), "${it.getString("ar")}\n${t(it.getString("en"))}", "crescent_moon") } }
    if (!o.on("adhan.enabled", true) && within(a.times.today[4]) && fired.add("iftar-${a.times.today[4]}")) { Tones.chime(loud()); banner(Banner(t("Iftar time"), dua("iftar").getString("ar")), 45000); if (nt) phones(t("Iftar time"), dua("iftar").getString("ar"), "crescent_moon") }
    val q = a.times.today[5] + 30 * 60000L; if (o.on("ramadan.qadr", true) && r.odd && within(q) && fired.add("qadr-$q")) banner(Banner(t("Tonight may be Laylat al-Qadr (night {n})", "n" to r.night), dua("qadr").getString("ar")), 30000) }
  private fun suhoor(m: Int, ms: Long) { Tones.chime(loud()); banner(Banner(t("Suhoor ends in {m} min", "m" to m), dua("suhoor").getString("ar")), ms) }
  fun drawBanner(e: El) = with(e) { a.banner?.let { b -> box("fixed inset-x-0 top-[2.2rem] z-[79] flex justify-center") {
    if (b.door != null) box("glass-strong flex items-center gap-[1.2rem] rounded-[1.6rem] px-[2rem] py-[1.1rem] shadow-2xl") { box("flex h-[3rem] w-[3rem] items-center justify-center rounded-full bg-amber-400/25") { icon("i:bell-ring", "h-[1.6rem] w-[1.6rem] text-amber-300") }; box { text(t("Someone's at the door"), "text-[1.5rem] font-bold"); if (b.door.isNotEmpty()) text(b.door, "text-[1rem] text-ink-dim") } }
    else box("glass-strong flex max-w-[64rem] flex-col items-center rounded-[1.6rem] px-[2.6rem] py-[1.2rem] text-center shadow-2xl") { if (b.title.isNotEmpty()) box("mb-[0.5rem] flex items-center justify-center gap-[0.7rem] text-[0.85rem] font-bold uppercase tracking-[0.18em] text-accent") { box("h-[0.6rem] w-[0.6rem] rounded-full bg-accent"); text(b.title) }; text(b.ar, "quran text-center leading-[1.6] text-ink ${if (b.takbir) "text-[2.2rem]" else "text-[2.4rem]"}") }
  } } }.let {}
  /** The dua after the Adhan, with this voice; then(). */
  private var duaClip: Clip? = null; private var duaDone: (() -> Unit)? = null
  fun dua(voice: String, then: () -> Unit) {
    hushDua(); if (voice.startsWith("device:")) { val id = "dua-${System.currentTimeMillis()}"; duaDone = then; ui.postDelayed({ if (duaDone === then) { duaDone = null; then() } }, 45000); a.tv.ttsSpeak(DUA, voice.substring(7), 0.85f, id); return }
    duaClip = Clip(act, loud().toFloat()) { then() }.play("asset:///dua/after-adhan-${if (voice == "kareem-slow") "kareem-slow" else "kareem"}.mp3")
  }
  fun hushDua() { duaClip?.stop(); duaClip = null; if (duaDone != null) { duaDone = null; a.tv.ttsStop() } }

  // ------------------------------------------------------------- the screen
  private fun saver() { val m = o.num("screensaver.timeout", 0.0); if (m <= 0 || a.sheets.isNotEmpty() || a.splash != null || !Bridge.mainResumed || a.busy) return; if (SystemClock.uptimeMillis() - last > m * 60000) host.sheet(Saver(a, o.str("screensaver.mode").ifEmpty { "clock" })) }
  private fun ambient() { val s = o.str("ambient.sound"); val on = s.isNotEmpty() && s != "off" && Bridge.mainResumed && !playing && !open<AdhanScreen>() && !open<NoteScreen>() && !open<Dark>() && a.page != "jellyfin" && !a.recite.playing && !(a.banner?.takbir == true) && !a.busy && (!o.on("ambient.onlyHome", true) || a.page == "home" || a.saver.isNotEmpty()); sound.set(if (on) s else "off", (o.num("ambient.volume", 35.0) / 100).toFloat()) }
  private var morningOn = ""
  private fun morning(now: Long) { if (!o.on("morning.enabled")) return; val c = a.cal; val day = "${c.get(Calendar.DAY_OF_YEAR)}"; val hm = "%02d:%02d".format(java.util.Locale.US, c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE)); val days = o.get("morning.days") as? JSONArray
    if (hm == o.str("morning.time") && morningOn != day && (days == null || (0 until days.length()).any { days.getInt(it) == c.get(Calendar.DAY_OF_WEEK) - 1 }) && !playing && !open<AdhanScreen>()) { morningOn = day; wake(); host.sheet(Morning(a)); if (o.on("morning.chime", true)) Tones.chime(loud()) } }

  // ------------------------------------------------------------- the sleep timer
  private var sleepAt = 0L; private var sleepEnd = false; private var item = -1
  private val sleepNow = Runnable { sleep() }
  fun sleepSet(x: Any?) {
    ui.removeCallbacks(sleepNow); sleepAt = 0; sleepEnd = false; item = -1
    when (x) { "off", null -> a.say(t("Sleep timer off")); "end" -> { sleepEnd = true; a.say(t("Sleep timer: at the end of what's playing")) }; else -> { val m = (x as Number).toInt(); sleepAt = System.currentTimeMillis() + m * 60000L; ui.postDelayed(sleepNow, m * 60000L); a.say(t("Sleep timer: {n} min", "n" to m)) } }
    state()
  }
  val sleepSays: Any? get() = if (sleepEnd) "end" else if (sleepAt > 0) Math.round((sleepAt - System.currentTimeMillis()) / 60000.0) else null
  private var said = ""
  private fun soonest() { if (sleepAt > 0 || said.isNotEmpty()) state() }
  private fun state() { said = if (sleepEnd) t("At the end") else if (sleepAt > 0) Times.left(maxOf(60000, sleepAt - System.currentTimeMillis()), t) else ""; host.state(JSONObject().put("sleep", said).put("sleepEnd", sleepEnd).put("sleepUntil", sleepAt).put("canEnd", playing || a.recite.active).put("matches", shown()).toString()) }
  /** What's playing ended. */
  fun ended() { if (sleepEnd) sleep() }
  fun stopAll() { Bridge.player?.finishQuietly(); Bridge.tuner?.finish(); Pip.stop(); a.recite.stop(); a.jam.stop(); host.lose { it !is AdhanScreen && it !is NoteScreen && it !is KidsLock } }
  private fun sleep() { ui.removeCallbacks(sleepNow); sleepAt = 0; sleepEnd = false; stopAll(); state(); if (o.str("sleepAction").ifEmpty { "screen" } != "stop") { a.tv.toFront(); host.sheet(Dark(a)); a.tv.keepScreenOn(false) }; host.home() }

  // ------------------------------------------------------------- the Kids profile
  private var counted = 0L
  private fun minutes(s: String): Int? { val x = s.split(":").mapNotNull { it.toIntOrNull() }; return if (x.isEmpty()) null else x[0] * 60 + (x.getOrNull(1) ?: 0) }
  val lock: String get() { if (!Kids.on(o)) return ""; val now = System.currentTimeMillis(); if (now < o.num("kids.unlockUntil")) return ""; val c = Calendar.getInstance(); val m = c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE); val from = minutes(o.str("kids.bedtime")); val to = minutes(o.str("kids.wake").ifEmpty { "06:30" }) ?: 390
    if (from != null && (if (from <= to) m in from until to else m >= from || m < to)) return "bedtime"; val limit = o.int("kids.limit"); return if (limit > 0 && used() >= limit) "time" else "" }
  private fun today() = java.text.SimpleDateFormat("EEE MMM dd yyyy", java.util.Locale.US).format(Date())
  private fun used() = if (o.str("kids.usage.date") == today()) o.int("kids.usage.minutes") else 0
  private fun kids(now: Long) {
    val why = lock; if (why.isEmpty()) host.lose { it is KidsLock } else if (!open<KidsLock>()) { stopAll(); if (playing || away) a.tv.toFront(); host.sheet(KidsLock(why)) }
    if (!Kids.on(o) || why.isNotEmpty() || a.saver.isNotEmpty()) return; if (counted == 0L) { counted = minute; return }; if (counted == minute) return; counted = minute; o.set("kids.usage", JSONObject().put("date", today()).put("minutes", used() + 1))
  }

  // ------------------------------------------------------------- football and the family board
  private var all: List<JSONObject> = emptyList(); private var fetched = 0L; private val told = HashSet<String>()
  private val teams get() = o.arr("matches.teams").objects().map { it.optString("id") }
  val coming: List<JSONObject> get() { val ids = teams.toSet(); val now = System.currentTimeMillis(); return all.filter { it.optString("team") in ids && it.optLong("at") + 2 * 3600000L > now } }
  fun fetchMatches() { fetched = System.currentTimeMillis(); val l = teams; if (l.isEmpty()) { all = emptyList(); return family() }; all = Football.kept(dir); family(); bg { val x = Football.gather(dir, l); ui.post { all = x; family() } } }
  fun whenWords(at: Long, noTime: Boolean, lang: Words = t): String { fun day(x: Long) = Calendar.getInstance().apply { timeInMillis = x; set(Calendar.HOUR_OF_DAY, 12); set(Calendar.MINUTE, 0) }.timeInMillis / 86400000
    val d = (day(at) - day(System.currentTimeMillis())).toInt(); val s = if (d == 0) lang("Today") else if (d == 1) lang("Tomorrow") else lang.date(Date(at), if (d < 7) "EEEE" else "EEEdMMM"); return if (noTime) s else "$s ${lang.time(Date(at), o.on("clock24"))}" }
  private fun shown(): JSONArray = if (Kids.on(o)) JSONArray() else JSONArray(coming.take(5).map { m -> val own = o.obj("matches.channels").optJSONObject(m.optString("league")); val usual = Football.usual(m.optString("league")); JSONObject().put("id", m.optString("id")).put("title", Football.name(m, t.lang)).put("sub", listOf(t(m.optString("league")), own?.optString("name") ?: if (usual.isEmpty()) "" else t("Usually on {name}", "name" to usual)).filter { it.isNotEmpty() }.joinToString(" · ")).put("when", if (m.optLong("at") <= System.currentTimeMillis()) t("Playing now") else whenWords(m.optLong("at"), m.optBoolean("noTime"))).put("own", own) })
  /** What the home screen shows of the board: the most pressing first. */
  fun family() {
    val now = System.currentTimeMillis(); val out = ArrayList<Family>(); val b = o.obj("board"); val m = coming.firstOrNull()
    if (m != null && m.optLong("at") - now < 36 * 3600000L) out.add(Family(m.optString("id"), "match", Football.name(m, t.lang), if (m.optLong("at") <= now) t("Playing now") else whenWords(m.optLong("at"), m.optBoolean("noTime"))))
    Board.days(b.optJSONArray("birthdays")?.objects() ?: emptyList(), now).firstOrNull()?.let { d -> if (d.left <= 7) out.add(Family("born", "birthday", t(if (d.left == 0) "Happy birthday, {name}!" else "{name}'s birthday", "name" to d.name), if (d.left == 0) "" else if (d.left == 1) t("Tomorrow") else t.date(Date(d.at.timeInMillis), "EEEE"))) }
    b.optJSONArray("notes")?.objects()?.lastOrNull { now - it.optLong("at") < 14 * 86400000L }?.let { out.add(Family(it.optString("id"), "note", it.optString("text"), it.optString("by"))) }
    val buy = b.optJSONArray("shopping")?.objects()?.filter { !it.optBoolean("done") } ?: emptyList(); if (buy.isNotEmpty()) out.add(Family("shopping", "shopping", buy.joinToString(if (t.lang == "ar") "، " else ", ") { it.optString("text") }, t("Shopping list: {n}", "n" to buy.size)))
    a.family = if (Kids.on(o)) emptyList() else out; state()
  }
  private fun matches(now: Long) {
    family(); val before = o.int("matches.before", 15); if (before <= 0) return; val due = coming.filter { !it.optBoolean("noTime") && it.optString("id") !in told && it.optLong("at") - now <= before * 60000L && it.optLong("at") - now > -300000 }; if (due.isEmpty()) return
    due.forEach { told.add(it.optString("id")) }; val m = due[0]; val left = maxOf(0, Math.round((m.optLong("at") - now) / 60000.0).toInt()); val text = "⚽ ${Football.name(m, t.lang)} · ${if (left > 0) t("Starts in {n} min", "n" to left) else t("Starting now")}"
    if (o.on("matches.phones")) phones("YousufOS", text, "soccer")
    when (front) { "tuner" -> a.tv.tunerMessage(text); "player" -> a.tv.playerCommand(JSONArray(listOf("show-text", text, "8000")).toString()); "main" -> { host.lose { it is Saver }; host.sheet(MatchSoon(m)) } }
  }

  // ------------------------------------------------------------- updates
  private val byItself get() = o.on("updates.byItself")
  private val day0 get() = "${a.cal.get(Calendar.YEAR)}-${a.cal.get(Calendar.DAY_OF_YEAR)}"
  private fun updates(now: Long) {
    // (Once a day, and only on a quiet home screen.)
    newer?.let { r -> if (!byItself && o.on("updates.auto", true) && r.version != o.str("updates.skip") && o.str("updates.asked") != "$day0:${r.version}" && calm(1) && a.sheets.isEmpty()) { o.set("updates.asked", "$day0:${r.version}"); host.sheet(UpdateAsk(a, r.version)) } }
    if (!o.on("updates.auto", true) || now - o.num("updates.lastCheck") < 6 * 3600000L || a.updates.busy) return
    o.set("updates.lastCheck", now)
    a.updates.look { r -> if (r == null || r.version == o.str("updates.skip")) return@look
      newer = r; if (!byItself) return@look
      // The download can take a while: the install waits until nobody has done anything for ten minutes.
      a.updates.start(r) { while (!calm(10)) Thread.sleep(20000); ui.post { host.lose { it is Saver }; if (!open<UpdateScreen>()) host.sheet(UpdateScreen(a)) }; Thread.sleep(1200) } }
  }

  // ------------------------------------------------------------- the doorbell
  private var rang = 0L; @Volatile private var poll: Thread? = null; private var watching = ""
  fun ring(camera: String?, test: Boolean = false) {
    val d = o.obj("cameras.doorbell"); val now = System.currentTimeMillis(); if (!test && (d.opt("enabled") == false || now - rang < 15000)) return
    rang = now; val cam = a.cams.list.firstOrNull { it.optString("id") == (camera ?: "").ifEmpty { d.optString("camera") } }; val s = d.optInt("seconds", 45); wake(); a.tv.keepScreenOn(true)
    if (d.opt("chime") != false) { Tones.chime(maxOf(0.5, loud())); ui.postDelayed({ Tones.chime(maxOf(0.5, loud())) }, 700) }
    banner(Banner("", "", door = cam?.optString("name") ?: ""), s * 1000L)
    if (cam != null) { val q = a.cams.source(cam); if (a.tv.pipStart(JSONObject().put("url", q.stream).put("title", cam.optString("name")).put("corner", "tr").put("size", 640).put("muted", false).put("userAgent", "").put("headers", q.headers).put("proxy", "").toString()) == "overlay") a.say(t("Allow YousufOS to display over other apps, then try again.")); ui.postDelayed({ Pip.stop() }, s * 1000L) }
    if (d.opt("notify") != false) phones(t("Doorbell"), t("Someone's at the door"), "bell")
  }
  /** Home Assistant's own button or ring, looked at every two seconds. */
  private fun watchDoor() {
    val e = o.str("cameras.doorbell.entity"); val k = o.str("cameras.haToken"); val base = a.cams.home(); val want = if (e.isEmpty() || k.isEmpty() || !o.on("cameras.doorbell.enabled", true)) "" else "$base|$e|$k"
    if (want == watching) return; watching = want; poll = null; if (want.isEmpty()) return
    poll = Thread { var was: String? = null; val me = Thread.currentThread(); while (poll === me) { try { val (s, x) = Web.ask("GET", "$base/api/states/$e", listOf("Authorization" to "Bearer $k"), wait = 4000); if (s == 200) { val j = JSONObject(x); val now = if (e.startsWith("event.")) j.optString("state") else if (j.optString("state") == "on") "on" else "off:${j.optString("last_changed")}"; if (was != null && now != was && (now == "on" || e.startsWith("event."))) ui.post { ring(null) }; was = now } } catch (_: Exception) {}; Thread.sleep(2000) } }.apply { isDaemon = true; priority = Thread.MIN_PRIORITY; start() }
  }

  // ------------------------------------------------------------- the start
  private fun begin() {
    Football.load(o); Keys.set(act.applicationContext, keysJson())
    if (o.str("cameras.doorbell.key").isEmpty()) o.set("cameras.doorbell.key", Web.hex(5))
    // (The subtitle button, set up as Simple mode before 2.8.2: held for that from now on.)
    if (!o.on("remote.held")) { val k = o.obj("remote.keys"); for (id in k.keys()) { val x = k.optJSONObject(id) ?: continue; if (x.optString("action") == "simple" && (id == "k175" || Regex("caption|subt", RegexOption.IGNORE_CASE).containsMatchIn(x.optString("name")))) x.put("action", "subs-simple") }; o.set("remote.held", true) }
    changed("cameras"); changed("help"); fetchMatches(); alarms()
    if (o.obj("setup").opt("done") == false && !Kids.on(o)) host.sheet(Setup(a))
    else { val was = o.str("updates.seen"); if (was != a.version) { o.set("updates.seen", a.version); if (was.isNotEmpty()) ui.postDelayed({ a.say(t("YousufOS is now {version}. What's new: Settings → Updates", "version" to a.version)) }, 6000) } }
    if (o.str("location.mode") == "auto") locate {}
    trouble()
    if (a.tv.upTime() < 4 * 60000) { ui.postDelayed({ straight() }, 2500); if (o.on("fun.intro")) a.fun_.intro() }
    if (a.tv.pendingAction() == "simple") ui.postDelayed({ simple(true) }, 300)
  }
  /** When the TV turns on: straight to a channel. */
  private fun straight() { val w = o.str("startup.open").ifEmpty { "home" }; if (w == "home" || Kids.on(o) || a.sheets.isNotEmpty() || playing || !Bridge.mainResumed) return
    if (w == "last") { val u = o.str("iptv.lastWatched.url"); if (u.isEmpty()) a.category("all") {} else host.kept(o.obj("iptv.lastWatched")) } else a.category(w) {} }
  /** It stopped, or was stopped, in the middle of something: say so, and leave out what did it. */
  private fun trouble() {
    val h = try { JSONObject(a.tv.lastHang()) } catch (_: Throwable) { null }; val trail = try { a.tv.lastTrail() } catch (_: Throwable) { "" }; val hung = h != null && h.optLong("at") > o.num("hangSeen"); val live = trail.contains("Live TV", true) || h?.optString("where") == "livetv"; if (!hung && !(live && trail.isNotEmpty())) return
    if (h != null) o.set("hangSeen", h.optLong("at")); if (trail.isNotEmpty()) o.set("trail", JSONObject().put("at", System.currentTimeMillis()).put("text", trail)); if (live) o.set("iptv.preview", "off")
    ui.postDelayed({ a.say(t(if (live) "The TV stopped while opening Live TV. The live preview is off now." else "YousufOS stopped responding and was started again.")) }, 2500)
  }
  private fun keysJson() = JSONObject().apply { val k = o.obj("remote.keys"); for (id in k.keys()) k.optJSONObject(id)?.optString("action")?.let { if (it.isNotEmpty() && it != "remove") put(id, it) } }.toString()
  /** A setting changed: what goes with it. */
  fun changed(path: String) {
    if (path.startsWith("remote")) Keys.set(act.applicationContext, keysJson())
    if (path.startsWith("cameras") || path.startsWith("appUrls")) watchDoor()
    if (path.startsWith("help")) try { a.tv.clipOn(o.on("help.call") && o.on("help.clips", true)) } catch (_: Throwable) {}
    if (path.startsWith("notes") || path.startsWith("adhan") || path.startsWith("prayer") || path.startsWith("location")) { a.tick(); alarms() }
    if (path.startsWith("matches.teams")) fetchMatches() else if (path.startsWith("board") || path.startsWith("matches") || path == "language" || path == "clock24") family()
    if (path.startsWith("ambient")) ambient(); if (path.startsWith("kids")) soon(); if (path.startsWith("setup") && o.obj("setup").opt("done") == false && !open<Setup>()) host.sheet(Setup(a))
    if (path.startsWith("admin") || path.isEmpty()) a.panel_.set()
  }

  // ------------------------------------------------------------- places
  private fun locate(then: (String) -> Unit) = bg {
    val said = try {
      val j = JSONObject(Net.get("https://ipwho.is/")); if (j.has("success") && !j.optBoolean("success")) throw Exception(j.optString("message")); val lat = j.getDouble("latitude"); val lng = j.getDouble("longitude"); fun far(x: Double, y: Double): Double { val r = Math.PI / 180; val h = Math.sin((x - lat) * r / 2).let { it * it } + Math.cos(lat * r) * Math.cos(x * r) * Math.sin((y - lng) * r / 2).let { it * it }; return 12742 * Math.asin(Math.sqrt(h)) }
      var best: Triple<Double, JSONObject, JSONObject>? = null; for (c in o.list("countries").objects()) for (x in c.optJSONArray("cities")?.objects() ?: emptyList()) { val d = far(x.optDouble("lat"), x.optDouble("lng")); if (best == null || d < best.first) best = Triple(d, c, x) }
      val near = best?.takeIf { it.first < 40 }; val c = near?.second ?: Countries.find(o, j.optString("country_code")); val city = near?.third?.optString("name") ?: j.optString("city"); val label = "$city, ${c.optString("short").ifEmpty { Countries.name(c, false) }}"
      val loc = JSONObject(o.obj("location").toString()).put("mode", "auto").put("country", c.optString("code")).put("city", city).put("lat", lat).put("lng", lng).put("label", label); ui.post { o.set("location", loc) }; "Location set to $label"
    } catch (e: Exception) { "Could not detect location (${e.message}). Using ${o.str("location.label")}." }
    ui.post { then(said) }
  }

  // ------------------------------------------------------------- what's asked for
  fun simple(on: Boolean) { o.set("simple.active", on); a.say(t(if (on) "Simple mode is on" else "Simple mode is off")); host.home() }
  private val locked get() = o.on("lock.on") && o.str("lock.pin").isNotEmpty()
  fun leaveSimple() { if (locked && o.on("lock.simple")) a.ask(PinPad(t("Settings PIN"), t("To leave Simple mode")) { p -> (p == o.str("lock.pin")).also { if (it) { a.close(); simple(false) } } }) else simple(false) }
  private fun bug() { if (!open<BugReport>()) host.sheet(BugReport(a, where().optString("title"))) }
  /** A button of the remote's own, or one set up in the settings. */
  private fun action(x: String) {
    val simple = SimpleHome.on(o); if (a.sheets.isNotEmpty()) { if (x == "simple" && a.sheets.last().let { it is Typing || it is PinPad }) a.sheets.last().typed(a, "0") else if (x == "home") host.home(); return }
    when { x == "board" -> host.sheet(Board()); x == "call" -> bug(); x == "simple" -> if (!Kids.on(o)) { if (simple) leaveSimple() else simple(true) }; simple -> if (x == "sleep") host.sheet(SleepMenu()) else host.home()
      x == "kids" -> if (Kids.on(o)) Kids.leave(a) else if (o.str("kids.pin").isNotEmpty()) kidsOn() else a.go("settings", "kids"); x == "sleep" -> host.sheet(SleepMenu())
      x == "layout" -> if (!Kids.on(o)) { val l = o.list("layouts").objects(); val n = l[(l.indexOfFirst { it.optString("id") == o.str("layout").ifEmpty { "classic" } } + 1) % l.size]; o.set("layout", n.optString("id")); a.say(t("Layout: {name}", "name" to t(n.optString("label")))); host.home() }
      x == "tvsettings" -> if (!Kids.on(o)) { if (locked) a.go("settings", "") else a.tv.openSettings("") }; else -> a.go(x, "") }
  }
  private fun kidsOn() { o.set("kids.active", true); a.say(t("Kids profile is on")); host.home() }
  fun kidsSet(on: Boolean) { if (on) kidsOn() else { o.set("kids.active", false); a.say(t("Kids profile is off")) } }

  // ------------------------------------------------------------- what the TV and the players tell
  /** The film or video that's on: {pos, duration, paused, at}. */
  var media: JSONObject? = null; private set
  var channel = ""; private set; private var waiting: ((JSONObject) -> Unit)? = null; private var voices: ((List<Pair<String, String>>) -> Unit)? = null
  fun heard(name: String, json: String) {
    fun obj() = try { JSONObject(json) } catch (_: Exception) { JSONObject() }
    val word = json.trim('"')
    when (name) {
      "android-alarm" -> { wake(); soon() }; "go-home" -> { host.lose { it is Saver || it is Dark }; host.home() }; "remote-action" -> { host.lose { it is Saver || it is Dark }; action(word) }
      "tv-on" -> if ((word.toLongOrNull() ?: 0) > 300) { touched(); ui.postDelayed({ straight() }, 2000); if (o.on("fun.intro") && Bridge.mainResumed) a.fun_.intro() }
      "subs-hint" -> a.say(t("Subtitles work while something plays. Hold for Simple mode")); "remote-reset-in" -> { val n = word.toIntOrNull() ?: 0; if (n > 0) a.say(t("Keep holding Back to reset the remote's buttons: {n}", "n" to n)) else a.say("") }
      "remote-reset" -> { o.set("remote.keys", JSONObject()); a.say(t("The remote's buttons are back to normal")) }
      "update-confirm" -> a.say(t("Press “Update” (or “Install”) on the next screen to finish updating YousufOS")); "update-failed" -> { val x = obj(); a.updates.failed(x.optString("error"), x.optString("code")); a.updateHelp("failed", x.optString("error")) }
      "media-progress" -> { val x = obj(); media = JSONObject().put("pos", x.optDouble("pos", 0.0)).put("duration", x.optDouble("duration", 0.0)).put("paused", x.optBoolean("paused")).put("at", System.currentTimeMillis()); val i = x.optInt("index"); if (item >= 0 && i != item) ended(); item = i; a.cinema.progress(x) }
      "media-closed", "player-closed" -> { media = null; channel = ""; a.cinema.over(obj()); ended(); if (SimpleHome.on(o) && obj().optString("error").isNotEmpty()) a.say(t("This channel isn't working right now. Try another.")) }
      "player-channel" -> channel = obj().optString("url"); "clip-ready" -> { waiting?.invoke(obj()); waiting = null }
      "tts-done" -> duaDone?.let { duaDone = null; it() }; "tts-voices" -> { val l = try { JSONArray(json).objects() } catch (_: Exception) { emptyList() }; voices?.invoke(l.map { "device:${it.optString("id")}" to it.optString("name") }); voices = null }
      "android-resume" -> { touched(); a.again() }; "volume" -> word.toIntOrNull()?.let { host.loud(it) }; "react" -> {}
      else -> a.cinema.heard(name, json)
    }
  }
  /** What's on the TV now, for the phones' first line. */
  fun where(): JSONObject = when (front) { "tuner" -> JSONObject().put("title", o.str("iptv.lastWatched.name").ifEmpty { t("Live TV") }).put("detail", t("Satellite")).put("front", "tuner"); "player" -> if (a.cinema.on) JSONObject().put("title", a.cinema.title.ifEmpty { "Jellyfin" }).put("detail", t("Playing")).put("front", "player") else JSONObject().put("title", t("Live TV or a video")).put("detail", t("Playing")).put("front", "player")
    "other" -> JSONObject().put("title", lastApp.ifEmpty { t("Another app") }).put("front", "other").put("pressable", a.tv.pressesElsewhere()); else -> JSONObject().put("title", if (a.page == "jellyfin") "Jellyfin" else t(NAMES[a.page] ?: "Home")) }
  var lastApp = ""; private set
  fun launch(p: AppInfo, link: String = "") {
    if (Kids.on(o) && a.apps.none { it.id == p.id }) return a.say(t("Ask a parent to allow {name}", "name" to p.name))
    if (p.id == "jellyfin" && o.on("jellyfin.native", true)) return a.go("jellyfin", "")
    a.recite.pause(); lastApp = p.name; a.reports.step("App: ${p.name}"); if (link.isNotEmpty() && p.pkg.isNotEmpty()) try { act.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(link)).setPackage(p.pkg).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)); Bridge.lastApp = p.pkg; return } catch (_: Exception) {}
    if (p.pkg.isNotEmpty() && a.tv.launch(p.pkg)) { a.splash = p; a.again(); a.later("splash", 4000) { a.splash = null; a.again() }; return }
    if (a.tv.store(p.store, p.name) || p.url.startsWith("http") && a.tv.openUrl(p.url)) return
    a.say(t("Couldn't open {name}: {error}", "name" to p.name, "error" to "It isn't installed on this TV, and Google Play didn't open."))
  }
  fun report(problem: String, where: String, before: JSONObject, by: String, clip: Boolean, then: (JSONObject) -> Unit) = bg {
    val r = a.reports.send(problem, where, before, by) { if (!clip) null else { val l = java.util.concurrent.CountDownLatch(1); var f: File? = null; ui.post { waiting = { x -> f = x.optString("path").takeIf { it.isNotEmpty() }?.let { File(it) }; l.countDown() }; a.tv.clipSave() }; l.await(45, java.util.concurrent.TimeUnit.SECONDS); f } }
    ui.post { then(r) }
    if (r.has("dm") || r.optBoolean("ntfy")) for (i in 0..149) { Thread.sleep(8000); if (closed) break; val x = a.reports.answer(r) ?: continue; ui.post { if (a.sheets.filterIsInstance<BugReport>().firstOrNull()?.answered(x) != true) { if (x.isNotEmpty()) note(JSONObject().put("text", x)) else a.say(t("They saw your report")) } }; break }
  }

  /** What the settings and the pages ask for by name. */
  fun does(what: String, args: Any?, then: (Any?) -> Unit) {
    val kind = what.substringBefore(':'); val name = what.substringAfter(':', "")
    when (kind) {
      "action" -> when (name) {
        "testAdhan" -> host.sheet(AdhanScreen(a, a.times.next.let { if (it == 1) 2 else it }, System.currentTimeMillis(), false)); "previewIftar" -> host.sheet(AdhanScreen(a, 4, System.currentTimeMillis(), true)); "previewIstighfar" -> istighfarNow(); "previewTakbir" -> takbirNow("Eid al-Adha")
        "previewNote" -> note(args as? JSONObject ?: JSONObject()); "previewScreensaver" -> ui.postDelayed({ host.sheet(Saver(a, o.str("screensaver.mode").ifEmpty { "clock" })) }, 300); "previewMorning" -> ui.postDelayed({ host.sheet(Morning(a)) }, 200); "previewSuhoor" -> suhoor(o.int("ramadan.suhoorMinutes", 30), 20000)
        "detectLocation" -> return locate(then); "rescanImages" -> return bg { val n = Walls.own(o).size; ui.post { host.walls(); then(n) } }; "setKids" -> kidsSet(args == true); "ringDoorbell" -> ring(null, true) }
      "event" -> when (name) { "yos-report" -> bug(); "yos-updates" -> host.sheet(UpdateScreen(a)); "yos-intro" -> a.fun_.intro(); "yos-speed" -> host.sheet(SpeedTest(a)); "yos-fun" -> a.fun_.show("$args") }
      "report" -> bug(); "sleep" -> sleepSet(args); "app" -> { val x = args as JSONObject; a.apps.firstOrNull { it.id == x.optString("id") }?.let { launch(it, x.optString("url")) } }
      "ask" -> return if (name == "look") bg { val r = a.asker.look("$args"); ui.post { then(r) } } else a.asker.run("$args", then)
      "voices" -> { voices = { l -> then(JSONArray(l.map { JSONObject().put("id", it.first).put("label", it.second) })) }; a.tv.ttsVoices(); return }
      "dua" -> dua("$args") {}; "ntfy" -> bg { Ntfy.post(o, "YousufOS", "$args", "white_check_mark") }
      "backup" -> return bg { val r = try { t("Backup saved: {path}", "path" to Backups.save(act, o, a.version)) } catch (e: Exception) { e.message ?: "$e" }; ui.post { then(r) } }
      "restore" -> return then(try { host.restore(Backups.read(File("$args").readText())); t("Settings restored from the backup") } catch (e: Exception) { e.message ?: "$e" })
      "invoke" -> return when (name) { "admin_info" -> then(a.panel_.info()); "backup_list" -> bg { val l = Backups.list(act); ui.post { then(l) } }; else -> then(null) }
      "check" -> return then(host.checkAll()); "updatehelp" -> host.sheet(UpdateHelp(args?.toString()?.ifEmpty { "permission" } ?: "permission", "")); "reload" -> act.recreate(); "simple" -> return host.net(name, then)
    }
    then(null)
  }

  companion object {
    private const val LATE = 12 * 3600000L
    val PRAYERS = intArrayOf(0, 2, 3, 4, 5); val PROBLEMS = listOf("No picture", "No sound", "A channel is missing", "It's slow or stuck", "The remote isn't working")
    val NAMES = mapOf("home" to "Home", "livetv" to "Live TV", "apps" to "Apps", "games" to "Games", "prayer" to "Prayer", "quran" to "Qur'an", "cameras" to "Cameras", "news" to "News", "settings" to "Settings", "search" to "Search")
    /** Sahih al-Bukhari 614. */
    const val DUA = "اللَّهُمَّ رَبَّ هَذِهِ الدَّعْوَةِ التَّامَّةِ، وَالصَّلَاةِ الْقَائِمَةِ، آتِ مُحَمَّدًا الْوَسِيلَةَ وَالْفَضِيلَةَ، وَابْعَثْهُ مَقَامًا مَحْمُودًا الَّذِي وَعَدْتَهُ"
    private val ISTIGHFAR = listOf("أستغفر الله", "أستغفر الله وأتوب إليه", "ربِّ اغفر لي وتُب عليَّ إنك أنت التوّاب الرحيم", "أستغفر الله العظيم الذي لا إله إلا هو الحيَّ القيومَ وأتوب إليه")
    private const val TAKBIR = "الله أكبر الله أكبر، لا إله إلا الله، والله أكبر الله أكبر، ولله الحمد"
  }
}

/** All the settings in one file. */
object Backups {
  fun make(o: Store, version: String): JSONObject = JSONObject().put("app", "YousufOS").put("version", version).put("created", java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", java.util.Locale.US).apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }.format(Date())).put("settings", JSONObject(o.all.toString()))
  fun name() = "yousufos-backup-${java.text.SimpleDateFormat("yyyy-MM-dd-HHmm", java.util.Locale.US).format(Date())}.json"
  fun read(s: String): JSONObject { val j = JSONObject(s); if (j.optString("app") != "YousufOS") throw Exception("This isn't a YousufOS backup."); return j.optJSONObject("settings") ?: throw Exception("This isn't a YousufOS backup.") }
  /** Where they can be kept: a USB drive's folder for YousufOS first, then the TV's own. */
  private fun places(c: android.content.Context): List<Pair<File, String>> { val l = c.getExternalFilesDirs(null).filterNotNull(); return (l.drop(1).map { it to "USB" } + listOf((l.firstOrNull() ?: c.filesDir) to "TV")).map { File(it.first, "YousufOS-Backups") to it.second } }
  fun save(c: android.content.Context, o: Store, v: String): String { val d = places(c)[0].first.apply { mkdirs() }; val f = File(d, name()); f.writeText(make(o, v).toString(2)); return f.path }
  fun list(c: android.content.Context) = JSONArray(places(c).flatMap { (d, w) -> d.listFiles { f -> f.name.endsWith(".json") }?.map { JSONObject().put("name", it.name).put("path", it.path).put("where", w).put("modified", it.lastModified() / 1000) } ?: emptyList() }.sortedByDescending { it.getLong("modified") })
}
