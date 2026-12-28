package com.nyxel.yousufos.nest

import java.util.Calendar
import java.util.Date
import java.util.Locale

/** What every page can ask: the settings, the words, the time, and going somewhere. */
class App(val o: Store) {
  val t get() = o.words
  var page = "home"
  /** The side menu is open while the highlight is in it. */
  var menu = false
  var again: () -> Unit = {}
  /** Another page, or (for what isn't here yet) back to the other version: true when it's dealt with there. */
  var go: (String, String) -> Unit = { p, _ -> page = p; again() }
  var play: (Channel) -> Unit = {}
  var launch: (AppInfo) -> Unit = {}
  var weather: Weather.Today? = null
  var apps: List<AppInfo> = emptyList()
  var more: List<AppInfo> = emptyList()
  var news: Map<String, List<NewsPage.Item>> = emptyMap(); var newsLoading = false
  var open: (String) -> Unit = {}
  /** The wallpaper that shows: its name and who took it. */
  var photo: Pair<String, String>? = null
  /** The news strip, which moves on without the page being made anew. */
  var strip: Roll? = null
  /** Which app the large card shows, and which headline the strip. */
  var one = 0; var line = 0
  /** Cinema: the slide at the top, how many there are and when it came; Discover: what the highlight rests on. */
  var slide = 0; var slides = 1; var slideAt = 0L; var about = ""
  /** How far a page is scrolled. */
  var slid: (String) -> Float = { 0f }
  /** Where the highlight is in the menu ("": it's on the page). */
  var menuAt = ""
  /** What the family board says now, the feast it is, and Ramadan. */
  /** Over the page: typing, a menu… The last one has the remote. */
  val sheets = ArrayList<Sheet>()
  var ask: (Sheet) -> Unit = {}; var close: () -> Unit = {}
  /** An action that asks twice was pressed once: its name. */
  var armed = ""
  fun arm(k: String) { armed = k; again(); later("armed", 3500) { armed = ""; again() } }
  /** Does something in a moment; asked again with the same name, only the last counts. */
  var later: (String, Long, () -> Unit) -> Unit = { _, _, _ -> }
  /** Moves the highlight. */
  var focus: (String) -> Unit = {}
  /** Something done elsewhere, by its name ("action:testAdhan"); its answer, if it has one. */
  var web: (String, Any?, (Any?) -> Unit) -> Unit = { _, _, _ -> }
  /** Who wants to know when something happens ("remote-learn"). */
  val hears = HashMap<String, (org.json.JSONObject) -> Unit>()
  /** What Android can do for it. */
  lateinit var tv: com.nyxel.yousufos.JsApi
  /** This TV has a tuner of its own; the way around it that Live TV takes ("": none). */
  var tuner = false; var proxy = ""
  /** Reads the Qur'an from a verse on, aloud if wished. */
  var read: (Int, Boolean) -> Unit = { _, _ -> }
  val cams = Cams(this); val seek by lazy { Seek(this) }; var canSpeak = false
  /** Jellyfin, when it's signed in to. */
  val jelly get() = Jelly.of(o, version)
  /** Channels with these words in their names; watches one, the others with Up and Down; opens a film. */
  var hits: (String, Int, (List<org.json.JSONObject>) -> Unit) -> Unit = { _, _, _ -> }; var watch: (List<org.json.JSONObject>, org.json.JSONObject) -> Unit = { _, _ -> }; var film: (org.json.JSONObject) -> Unit = {}
  /** Opens one of Simple mode's buttons (told what's wrong); a channel by its number. */
  var category: (String, (String) -> Unit) -> Unit = { _, _ -> }; var number: (String) -> Boolean = { false }
  /** The sleep timer, the family's matches. */
  var state = org.json.JSONObject(); var splash: AppInfo? = null; var loud = -1; var channel: (org.json.JSONObject) -> Unit = {}
  lateinit var recite: Recite; lateinit var kept: Kept
  /** What runs by itself; what's been counted; Jellyfin; the phones; "Ask the TV". */
  lateinit var brain: Brain; lateinit var fun_: Fun_; lateinit var party: Party; lateinit var cinema: Cinema; lateinit var jam: Jam; lateinit var panel_: Panel; lateinit var asker: Asker
  val reports by lazy { Reports(this) }; val updates by lazy { Updates(this) }
  /** Closes this one, wherever it lies; another picture as soon as the screen can. */
  var shut: (Sheet) -> Unit = { close() }; var spin: () -> Unit = {}
  /** Which screensaver is on; a line at the top; a game is being played. */
  var saver = ""; var banner: Brain.Banner? = null; var busy = false
  /** An update didn't get through: why, and other ways. */
  var updateHelp: (String, String) -> Unit = { _, _ -> }
  /** The highlight on the page's first button; what has it; is that one there; hold what has it. */
  var restart: () -> Unit = {}; var at: () -> String? = { null }; var there: (String) -> Boolean = { false }; var held: () -> Unit = {}
  /** A list back to its start. */
  var top: (String) -> Unit = {}
  /** Called when the next picture is on the screen. */
  var measure: (() -> Unit) -> Unit = { it() }
  /** How many pictures the screen has had; copies it, smaller. */
  var drawn: () -> Long = { 0 }; var copy: (android.graphics.Bitmap, (Boolean) -> Unit) -> Unit = { _, f -> f(false) }
  private val main = android.os.Handler(android.os.Looper.getMainLooper())
  /** On the drawing thread, in a moment; or now, waiting for its answer. */
  fun post(f: () -> Unit) { main.post(f) }
  fun <T> sync(f: () -> T): T { if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) return f(); val x = java.util.concurrent.FutureTask(f); main.post(x); return try { x.get(15, java.util.concurrent.TimeUnit.SECONDS) } catch (e: java.util.concurrent.ExecutionException) { throw e.cause ?: e } }
  /** The pages as they were worked out last, how things looked then, and what had changed by then ([fresh]). */
  class Part(val e: El, val look: Int, val at: Int)
  val parts = HashMap<String, Part>(); var fresh_: () -> Int = { 0 }
  /** The menu goes over the pages and hasn't stopped on this one: as it was the last time will do for now. */
  var passing = false
  /** How much more can be recorded; whether the TV's own tuner could record the dish. */
  var recRoom: () -> String = { "" }; var dishRecords: () -> Boolean = { false }
  /** Something changed by itself. */
  var soon: () -> Unit = {}
  /** Does something that takes a while elsewhere, then what that gives back here. */
  var work: (() -> (() -> Unit)) -> Unit = {}
  /** Its version, and whether a newer one is out. */
  var version = ""; var fresh = false
  /** The address of the phone panel; the backups found; the device's Arabic voices. */
  var panel: org.json.JSONObject? = null; var backups: org.json.JSONArray? = null; var voices: List<Pair<String, String>> = emptyList()
  fun askPanel() = later("panel", 600) { web("invoke:admin_info", null) { panel = it as? org.json.JSONObject; again() } }
  /** To the first button of a part of the page. */
  var focusIn: (String) -> Unit = {}
  /** The settings page: where it is and what's being looked for. */
  var section = "appearance"; var find = ""
  /** The settings ask for a PIN first; not again until they're left. */
  val locked get() = o.on("lock.on") && o.str("lock.pin").isNotEmpty() && !openSettings
  var openSettings = false
  /** A few words at the bottom, for a moment. */
  var toast = ""; var say: (String) -> Unit = {}
  var family: List<Family> = emptyList(); var eid = ""; var ramadan: Ramadan? = null
  fun stories(): List<Pair<String, NewsPage.Item>> = (0 until 6).flatMap { i -> news.entries.mapNotNull { (k, l) -> l.getOrNull(i)?.let { k to it } } }
  /** The newest of each source in turn: (source, headline). */
  fun headlines(): List<Pair<String, String>> = (0 until 6).flatMap { i -> news.entries.mapNotNull { (k, l) -> l.getOrNull(i)?.let { k to it.title } } }
  var channels: List<Channel> = emptyList(); var dish = 0
  var programs: Map<Int, Program> = emptyMap()
  var clock = System.currentTimeMillis()
  var times = Times.now(o)
  var sleep = ""
  fun tick(at: Long = System.currentTimeMillis()) { clock = at; times = Times.now(o, at); eid = Ramadan.eid(this); ramadan = Ramadan.now(this) }
  fun time(at: Long) = t.time(Date(at), o.on("clock24"))
  val cal: Calendar get() = Calendar.getInstance().apply { timeInMillis = clock }
}
class Channel(val url: String, val name: String, val number: String, val logo: String, val tuner: Int, val radio: Boolean = false, val raw: org.json.JSONObject? = null, val light: Boolean = false)
/** A line of the family board: a match, a birthday, a note, the shopping. */
class Family(val id: String, val kind: String, val title: String, val sub: String)
class Program(val now: String, val start: Long, val end: Long, val next: String, val nextAt: Long) { val share: Float get() = if (end > start) ((System.currentTimeMillis() - start).toFloat() / (end - start)).coerceIn(0.03f, 1f) else 0f }
class AppInfo(val id: String, val name: String, val pkg: String, val bg: String, val logo: String, val wide: Boolean, val pinned: Boolean, val hidden: Boolean, val cat: String = "", val desc: String = "", val store: String = "", val url: String = "")

object Shell {
  private val MAIN = listOf("search" to ("Ask & search" to "i:search"), "home" to ("Home" to "i:house"), "livetv" to ("Live TV" to "i:tv"), "apps" to ("Apps" to "i:layout-grid"), "games" to ("Games" to "i:gamepad-2"), "prayer" to ("Prayer" to "i:mosque"), "quran" to ("Qur'an" to "i:book-open-text"), "cameras" to ("Cameras" to "i:cctv"), "news" to ("News" to "i:newspaper"))

  fun build(a: App): El = El(El.BOX, "relative h-full w-full overflow-hidden text-ink").apply {
    val bar = Layouts.bar(a.o); El.bar = bar
    // (Nothing under what covers the whole screen.)
    val top = a.sheets.indexOfLast { it.whole }; if (top >= 0) { for (s in a.sheets.drop(top)) s.build(this, a); a.brain.drawBanner(this); a.fun_.over(this); toast(a); return@apply }
    if (a.page != "home" && a.page != "livetv" && a.page != "jellyfin") box("absolute inset-0") { back = Look.fade(Look.canvas, if (Look.light) 0.72f else 0.62f) }
    room(a, bar)
    if (a.page == "home" && !SimpleHome.on(a.o)) { val l = a.o.str("layout").ifEmpty { "classic" }; a.fun_.pet(this, l); if (a.o.on("fun.sky") && a.o.str("effects") != "performance") Sky.falls(a).let { k -> if (k > 0) box("absolute inset-0 -z-10") { paint = { c, w, h -> if (k == 2) Fun_.snow(c, w, h) else Fun_.rain(c, w, h); a.spin() } } } }
    El.bar = "side"
    if (a.page == "jellyfin") a.cinema.build(this) else if (bar == "side") side(a) else if (bar == "top") TopNav.build(this, a)
    if (a.page != "quran" && a.page != "jellyfin") QuranPage.chip(this, a)
    for (s in a.sheets) s.build(this, a)
    Over.build(this, a); a.brain.drawBanner(this); a.fun_.over(this); toast(a)
  }
  /** Where the page goes, and the page: the one from before as long as nothing on it changed, or while the menu only passes by. */
  private fun El.room(a: App, bar: String) = box("absolute inset-0 ${if (bar == "top") "pt-[6.4rem]" else ""}") {
    val p = a.parts[a.page]
    if (p != null && p.look == Look.turn && (p.at == a.fresh_() || a.passing)) { add(p.e); return@box }
    val e = El(El.BOX, "h-full"); e.keeps = true; add(e); val at = a.fresh_(); page(e, a); a.parts[a.page] = App.Part(e, Look.turn, at)
  }
  private fun page(e: El, a: App) = with(e) {
      when (a.page) { "prayer" -> PrayerPage.build(this, a); "apps" -> AppsPage.build(this, a); "news" -> NewsPage.build(this, a); "livetv", "jellyfin" -> {}; "quran" -> QuranPage.build(this, a); "cameras" -> CamerasPage.build(this, a); "games" -> if (!a.party.full) { a.party.stage.page(this); a.party.over(this) }; "search" -> SearchPage.build(this, a); "settings" -> if (a.locked) SettingsPage.locked(this, a) else SettingsPage.build(this, a); else -> if (SimpleHome.on(a.o)) SimpleHome.build(this, a) else when (a.o.str("layout").let { if (it == "calm" && Kids.on(a.o)) "classic" else it }) { "guide" -> GuideHome.build(this, a); "cinema" -> CinemaHome.build(this, a); "discover" -> DiscoverHome.build(this, a); "mosaic" -> MosaicHome.build(this, a); "calm" -> CalmHome.build(this, a); else -> ClassicHome.build(this, a) } }
  }
  /** A page nobody looks at yet, so that it's there at once when the menu comes to it. */
  fun ahead(a: App, id: String): Pair<El, El> { val was = a.page; a.page = id; try { val bar = Layouts.bar(a.o); El.bar = bar; a.parts.remove(id); val r = El(El.BOX, "relative h-full w-full overflow-hidden text-ink"); r.room(a, bar); El.bar = "side"; return r to a.parts[id]!!.e } finally { a.page = was } }
  private fun El.toast(a: App) {
    if (a.toast.isNotEmpty()) box("fixed inset-x-0 bottom-[5rem] z-[90] flex justify-center") { key = "fade:toast"; text(a.toast, if (SimpleHome.on(a.o)) "rounded-[1.4rem] bg-black/85 px-[2.4rem] py-[1.2rem] text-[1.8rem] font-semibold text-white" else "glass-strong rounded-full px-[1.8rem] py-[0.9rem] text-[1.1rem] shadow-2xl", auto = true) }
  }

  /** The news run along the bottom. */
  fun strip(a: App) = a.page == "home" && a.o.on("news.enabled", true) && a.o.str("layout").let { it.isEmpty() || it == "classic" }
  private fun El.side(a: App) = box("fixed start-0 top-0 z-30 flex h-full w-[19.5rem] flex-col px-[1.05rem] py-[2.2rem]") {
    val open = a.menu
    if (!Look.light) box("absolute top-0 ${if (strip(a)) "bottom-[3.6rem]" else "bottom-0"} start-0 -z-20 w-[9rem]") { back = Grad(if (Look.rtl) 270f else 90f, intArrayOf(0x59000000, 0), floatArrayOf(0f, 1f)) }
    box("fixed inset-0 -z-10 bg-black/45") { key = "fade:dim"; gone = if (open) 1f else 0.001f }
    box("absolute inset-y-[0.9rem] start-[0.9rem] end-[0.35rem] -z-10 rounded-[1.8rem] border border-line shadow-2xl") { key = "fade:panel"; gone = if (open) 1f else 0.001f; back = Look.fade(Look.canvas, 0.93f) }
    box("relative flex h-[3rem] items-center gap-[0.9rem] ps-[1.05rem] text-accent") {
      icon("i:logo", "h-[2.4rem] w-[2.4rem] shrink-0")
      box { key = "fade:brand"; gone = if (open) 1f else 0.001f
        box("flex w-fit text-[1.4rem] font-bold leading-tight tracking-tight text-ink") { ltr = true; text("Yousuf"); text("OS", "font-light text-ink-dim") }
        text(a.time(a.clock), "tabular whitespace-nowrap text-[0.95rem] text-ink-faint")
      }
    }
    box("relative my-auto flex flex-col gap-[0.45rem]") { val may = Kids.pages(a.o); for ((id, q) in MAIN) if (may == null || id in may) item(a, id, a.t(q.first), q.second, here(a, id), open) }
    box("relative flex flex-col gap-[0.6rem]") {
      box("mx-[0.9rem] h-px bg-line") { key = "fade:line"; gone = if (open) 1f else 0.001f }
      item(a, "sleep", if (a.sleep.isEmpty()) a.t("Sleep timer") else "${a.t("Sleep timer")} · ${a.sleep}", "i:moon-star", a.sleep.isNotEmpty(), open)
      if (Kids.on(a.o)) item(a, "exitkids", a.t("Leave Kids profile"), "i:lock", false, open) else item(a, "settings", a.t("Settings"), "i:settings", here(a, "settings"), open)
      if (a.o.num("uiScale", 100.0) <= 115) box("ps-[1.1rem] pt-[0.4rem]") { key = "fade:next"; gone = if (open) 1f else 0.001f
        text(a.t("Next prayer"), "whitespace-nowrap text-[0.85rem] font-semibold uppercase tracking-[0.14em] text-ink-faint")
        box("flex gap-[0.3rem] text-[1.1rem] font-semibold text-ink") { text(a.t(Times.EN[a.times.next])); text("· ${a.t("in {time}", "time" to Times.left(a.times.nextAt - a.clock, a.t))}", "text-accent") }
      }
    }
  }
  /** The page that shows; in the open menu that's always the one the highlight is on, even a moment before it's there. */
  fun here(a: App, id: String) = if (a.menu && a.menuAt in Host.PAGES) a.menuAt == id else a.page == id
  private fun El.item(a: App, id: String, label: String, icon: String, active: Boolean, open: Boolean) = button("menu:$id", "focus-row relative flex h-[3.5rem] ${if (open) "w-full" else "w-[4.3rem]"} items-center gap-[1.1rem] overflow-hidden rounded-full ps-[1.35rem] pe-[1.4rem] text-start ${if (active) "bg-accent/20 text-accent" else "text-ink-dim"}", { a.go(id, "") }) {
    bar = true; first = active
    icon(icon, "h-[1.6rem] w-[1.6rem] shrink-0").share = 1.9f
    text(label, "whitespace-nowrap text-[1.2rem] font-semibold").apply { key = "fade:l$id"; gone = if (open) 1f else 0.001f }
  }
  /** Bars, logos and other small things the pages share. */
  fun El.bar(p: Program?, names: String = "") { val k = p?.share ?: return; if (k > 0) box("h-[0.25rem] overflow-hidden rounded-full bg-current/20 $names") { box("h-full w-[${k * 100}%] bg-accent") } }
  fun El.face(p: AppInfo) {
    if (p.logo.isEmpty() && p.pkg.isEmpty()) text(p.name, "px-[0.8rem] text-center text-[1.4rem] font-extrabold tracking-tight text-white")
    else picture(p.logo.ifEmpty { "app:${p.pkg}" }, if (p.logo.isEmpty()) (if (Pics.size("app:${p.pkg}")?.let { it.first < it.second * 1.4f } == true) "h-[62%] rounded-[0.8rem]" /* only a square icon, no banner */ else "h-full w-full object-cover") else if (p.id == "shahid") "h-[38%]" else if (p.wide) "max-h-[42%] max-w-[66%]" else "h-[56%]")
  }
}

/** A big clock, the next prayer, and the apps or a verse of the Qur'an. */
object ClassicHome {
  /** Days since 1970: goes on over New Year (the day of the year plus the year said the last four again). */
  fun day(a: App): Int { val c = a.cal; return ((c.timeInMillis + c.get(Calendar.ZONE_OFFSET) + c.get(Calendar.DST_OFFSET)) / 86400000L).toInt() }
  fun build(e: El, a: App) = with(Shell) { with(GuideHome) { with(e) {
    val o = a.o; val t = a.t; val old = o.str("homeLayout")
    val showApps = o.on("showApps", old != "quran"); val showQuran = o.on("showQuran", old != "row"); val hadith = o.on("showHadith", true); val ticker = o.on("news.enabled", true)
    box("flex h-full flex-col") {
      box("relative flex min-h-0 flex-1 flex-col") {
        if (Look.light) wash()
        box("flex items-start justify-between ps-[9rem] pe-[3.5rem] pt-[2.6rem]") {
          box("pt-[0.6rem]") {
            if (a.eid.isNotEmpty()) box("mb-[1rem] flex w-fit items-center gap-[0.8rem] rounded-full bg-accent px-[1.3rem] py-[0.5rem] text-on-accent shadow-xl") { text("عيد مبارك", "arabic text-[1.3rem] font-bold"); text(t("${a.eid} Mubarak"), "text-[1rem] font-semibold") }
            a.photo?.let { w -> box {
            text(t("Now showing"), "text-[0.85rem] font-semibold uppercase tracking-[0.22em] text-ink-faint")
            text(w.first, "mt-[0.2rem] max-w-[34rem] truncate text-[1.15rem] font-medium text-ink-dim")
            if (w.second.isNotEmpty()) text(t("Photo: {credit}", "credit" to w.second), "mt-[0.15rem] max-w-[34rem] truncate text-[0.8rem] text-ink-faint")
            } }
            with(Bits) { family(a, "mt-[1.4rem]", "w-[24rem]") }
          }
          box("relative") { next(a, "w-[23rem]"); if (a.ramadan != null) box("absolute end-0 top-full z-10") { with(Bits) { ramadan(a, "mt-[1rem] w-[23rem]") } } }
        }
        val films = a.cinema.homeRow().isNotEmpty()
        box("flex min-h-0 flex-1 flex-col items-center justify-center ps-[6.5rem] ${if (films) "gap-[0.5rem] pb-0" else "gap-[0.9rem] pb-[2rem]"}") {
          clock(a, films)
          if (o.on("showWeather", true)) a.weather?.let { weather(a, it) }
        }
        if (films) with(Cinema) { continueRow(a) }
        when {
          !showApps && !showQuran -> box("flex justify-end pb-[4.2rem] ps-[9rem] pe-[3.5rem]") { if (hadith) hadith(a) }
          !showApps -> box("flex items-stretch gap-[1.6rem] pb-[4.2rem] ps-[9rem] pe-[3.5rem]") { ayah(a, true, "flex-1"); if (hadith) hadith(a) }
          showQuran -> box("flex items-end gap-[1.6rem] pb-[1.6rem] ps-[8.5rem] pe-[3.5rem]") {
            box("mb-[0.2rem] shrink-0") { one(a) }
            ayah(a, false, "mb-[2.6rem] flex-1")
            if (hadith) box("mb-[2.6rem] shrink-0") { hadith(a) }
          }
          else -> box("flex items-end justify-between gap-[2rem] pb-[1.6rem] ps-[9rem] pe-[3.5rem]") {
            box {
              text(t("Your apps"), "mb-[1rem] text-[1.1rem] font-semibold text-ink-dim")
              box("flex gap-[1.5rem]") { for ((i, p) in a.apps.filter { it.pinned }.take(6).withIndex()) with(AppsPage) { tile(a, p, "w-[16.5rem] shrink-0", i == 0, false) } }
            }
            if (hadith) box("mb-[2.6rem]") { hadith(a) }
          }
        }
      }
      if (ticker) headline(a)
    }
  } } }
  private fun El.clock(a: App, less: Boolean = false) = box("relative flex flex-col items-center text-center") {
    val o = a.o; val t = a.t; val h24 = o.on("clock24"); val c = a.cal; val h = c.get(Calendar.HOUR_OF_DAY)
    val g = Shade(0f, 0.15f * Look.rem, 1.2f * Look.rem, 0f, Look.heroShade)
    box("absolute -inset-x-[14rem] -inset-y-[6rem] -z-10") { back = Grad(0f, intArrayOf(Look.glow, Look.fade(Look.glow, 0f)), floatArrayOf(0f, 1f), oval = true) }
    box("flex items-start") {
      text("${if (h24) "%02d".format(Locale.US, h) else "${if (h % 12 == 0) 12 else h % 12}"}:${"%02d".format(Locale.US, c.get(Calendar.MINUTE))}", "tabular leading-[0.9] tracking-[-0.04em] text-ink ${if (less) "text-[8.6rem]" else "text-[11.5rem]"}").also { it.glow = g; it.wish = o.int("clockWeight", 200) }
      if (!h24) text(t(if (h >= 12) "PM" else "AM"), "ms-[0.8rem] font-medium tracking-wide text-ink-dim ${if (less) "mt-[1.2rem] text-[1.6rem]" else "mt-[1.6rem] text-[2rem]"}").glow = g
    }
    text(t.date(Date(a.clock), "EEEEdMMMMyyyy"), "mt-[1.4rem] font-medium text-ink text-[1.85rem]").glow = g
    text(Hijri.of(c, o.int("prayer.hijriOffset")).name(t.lang in setOf("ar", "ur", "fa")), "mt-[0.55rem] font-semibold text-accent text-[1.5rem]").glow = g
    box("mt-[0.6rem] flex items-center gap-[0.4rem] text-ink-dim text-[1.15rem]") { icon("i:map-pin", "h-[1.265rem] w-[1.265rem]").share = 2f; text(o.str("location.label").split(", ").joinToString(if (t.rtl) "، " else ", ") { t(it) }).glow = g }
  }
  private fun El.hadith(a: App) {
    val l = a.o.list("hadith"); val h = l.getJSONObject(day(a) % l.length()); val how = a.o.str("hadithCardText"); val ar = how != "en"
    box("glass rounded-[1.5rem] shadow-2xl w-[27rem] px-[1.6rem] py-[1.25rem]") {
      box("flex items-center justify-between text-[0.85rem] font-semibold uppercase tracking-[0.16em] text-accent") { text(a.t("Today's Hadith")); if (a.t.lang != "ar") text("حديث اليوم", "arabic text-[0.95rem] tracking-normal") }
      if (ar) text(h.getString("ar"), "quran mt-[0.6rem] leading-[1.7] text-ink text-[1.7rem]")
      if (how != "ar") text(h.getString("en"), "leading-snug ${if (ar) "mt-[0.4rem] text-ink-dim line-clamp-2 text-[1rem]" else "mt-[0.6rem] text-ink line-clamp-4 text-[1.3rem]"}").ltr = true
      text("— ${h.getString("ref")}", "mt-[0.45rem] text-ink-faint text-[0.85rem]").ltr = true
    }
  }
  private fun El.ayah(a: App, wide: Boolean, names: String) {
    val l = a.o.list("ayat"); val q = l.getJSONObject(day(a) * 7 % l.length()); val how = a.o.str("quranCardText"); val ar = how != "en"; val arabic = a.t.lang == "ar"; val n = q.getInt("ayah")
    box("glass flex min-w-0 flex-col rounded-[1.5rem] px-[1.8rem] py-[1.3rem] shadow-2xl $names") {
      box("flex items-center justify-between text-[0.85rem] font-semibold uppercase tracking-[0.16em] text-accent") {
        text("${a.t("Ayah of the day")} · ${if (arabic) q.getString("ref") else "${q.getString("surah")} ${q.getString("ref")}"}")
        text(if (arabic) q.getString("surahAr") else "آية اليوم · ${q.getString("surahAr")}", "arabic text-[0.95rem] tracking-normal")
      }
      if (ar) { val s = q.getString("ar"); text("$s \u06dd${"$n".map { '\u0660' + (it - '0') }.joinToString("")}", "mushaf mt-[0.5rem] leading-[1.75] text-ink ${if (wide) "text-[2.3rem]" else "text-[1.85rem]"}").mark = s.length + 1..999 }
      if (how != "ar") { val s = q.getString("en"); text("$s ($n)", "leading-snug ${if (ar) "mt-[0.3rem] text-ink-dim" else "mt-[0.6rem] text-ink"} ${if (wide) (if (ar) "text-[1.2rem]" else "text-[1.7rem]") else if (ar) "line-clamp-2 text-[1rem]" else "line-clamp-4 text-[1.4rem]"}").also { it.ltr = true; it.mark = s.length + 1..999 } }
      if (ar) box("mt-[0.6rem] border-t border-line pt-[0.55rem]") { val s = "التفسير الميسر: "; text(s + q.getString("tafsir"), "arabic leading-[1.7] text-ink-dim ${if (wide) "line-clamp-3 text-[1.1rem]" else "line-clamp-2 text-[0.98rem]"}").also { it.mark = 0 until s.length; it.bold = true } }
    }
  }
  /** One large app at a time; left and right go through them. */
  private fun El.one(a: App) = with(Shell) { box("flex flex-col items-center") { ltr = true
    val l = a.apps; if (l.isEmpty()) return@box
    a.one = a.one.coerceIn(0, l.size - 1); val i = a.one; val p = l[i]
    fun El.arrow(name: String, off: Boolean) = box("glass flex h-[3.6rem] w-[3.6rem] shrink-0 items-center justify-center rounded-full text-ink ${if (off) "opacity-25" else "opacity-90"}") { icon(name, "h-[1.8rem] w-[1.8rem]").share = 2.2f }
    box("flex items-center gap-[1rem]") {
      arrow("i:chevron-left", i == 0)
      button("one", "relative flex aspect-video w-[23rem] items-center justify-center overflow-hidden rounded-[1.3rem] shadow-[0_1rem_2.5rem_rgb(0_0_0/0.4)] ring-1 ring-white/10 focus:scale-[1.05] focus:shadow-[0_1.5rem_3.5rem_rgb(0_0_0/0.55)] focus:ring-[0.24rem] focus:ring-white", { a.launch(p) }) {
        first = true; back = GuideHome.paintOf(p.bg); face(p)
        onKey = { way -> val n = i + if (way == 0) -1 else if (way == 2) 1 else 0; if (n != i && n in l.indices) { a.one = n; a.again(); true } else false }
        box("absolute inset-0 bg-gradient-to-b from-white/10 to-transparent opacity-60")
      }
      arrow("i:chevron-right", i == l.size - 1)
    }
    box("mt-[0.9rem] flex items-center gap-[0.8rem]") {
      text(p.name, "text-[1.1rem] font-semibold text-ink")
      if (l.size <= 10) box("flex gap-[0.35rem]") { for (k in l.indices) box("h-[0.45rem] rounded-full ${if (k == i) "w-[1.3rem] bg-accent" else "w-[0.45rem] bg-ink/30"}") }
      else text("${i + 1} / ${l.size}", "tabular text-[1rem] text-ink-faint")
    }
  } }
  /** The news along the bottom, going by. */
  private fun El.headline(a: App) {
    val all = a.headlines()
    box("glass-strong relative flex h-[3.6rem] items-center overflow-hidden border-x-0 border-b-0") {
      box("relative z-10 flex h-full shrink-0 items-center gap-[0.7rem] bg-accent ps-[2rem] pe-[1.4rem] text-on-accent") {
        box("h-[0.55rem] w-[0.55rem] rounded-full bg-on-accent"); text("عاجل", "arabic text-[1.15rem] font-bold"); text(a.t("News"), "text-[0.9rem] font-bold uppercase tracking-[0.18em] opacity-80")
      }
      box("relative h-full flex-1 overflow-hidden") {
        val r = a.strip ?: Roll().also { a.strip = it }
        r.say(all.ifEmpty { listOf("YousufOS" to if (a.newsLoading) "جارٍ تحميل الأخبار…" else "الأخبار غير متاحة حالياً — تحقق من الاتصال بالإنترنت") })
        box("h-full w-full") { roll = r }
        box("absolute inset-y-0 left-0 w-[4rem]") { back = Grad(90f, intArrayOf(Look.strong, Look.fade(Look.strong, 0f)), floatArrayOf(0f, 1f)) }
        box("absolute inset-y-0 right-0 w-[4rem]") { back = Grad(270f, intArrayOf(Look.strong, Look.fade(Look.strong, 0f)), floatArrayOf(0f, 1f)) }
      }
    }
  }
}

object GuideHome {
  private const val CARD = "glass-strong ring-out relative flex min-w-0 flex-col rounded-[1.4rem] p-[1.3rem] text-start text-ink focus:z-10 focus:scale-[1.04]"
  fun build(e: El, a: App) = with(Shell) { with(e) {
    val o = a.o; val t = a.t; val list = a.channels; val favs = o.arr("iptv.favorites").objects().map { it.optString("url") }.toSet()
    box("flex h-full gap-[2.4rem] pb-[2.6rem] ps-[9rem] pe-[3.5rem] pt-[2.6rem]") {
      if (Look.light) wash()
      box("flex min-w-0 flex-1 flex-col gap-[1.4rem]") {
        val c = list.firstOrNull(); val p = c?.let { a.programs[it.tuner] }
        button("ch0", "glass-strong ring-out relative flex min-h-0 flex-[1.15] items-stretch gap-[2rem] rounded-[1.8rem] p-[2.4rem] text-start text-ink focus:z-10 focus:scale-[1.015]", { if (c != null) a.play(c) else a.go("livetv", "") }) {
          first = true
          box("flex min-w-0 flex-1 flex-col") {
            text(t(if (c != null && o.arr("iptv.recent").objects().any { it.optString("url") == c.url }) "Keep watching" else "Live TV"), "text-[1.25rem] font-bold text-accent")
            box("mt-auto flex items-center gap-[1.2rem]") {
              if (!c?.number.isNullOrEmpty()) text(c!!.number, "tabular text-[2.2rem] font-bold text-ink-faint")
              text(c?.name ?: t("Live TV"), "min-w-0 truncate text-[3.6rem] font-extrabold leading-[1.2]")
            }
            if (p != null && p.now.isNotEmpty()) {
              box("mt-[0.9rem] flex items-baseline justify-between gap-[2rem]") { text(p.now, "truncate text-[1.7rem] font-semibold"); text(a.time(p.end), "tabular shrink-0 text-[1.25rem] text-ink-dim") }
              bar(p, "mt-[0.9rem]")
              if (p.next.isNotEmpty()) text("${t("Next")}: ${p.next}", "mt-[0.8rem] truncate text-[1.25rem] text-ink-dim")
            } else text(t(if (c != null) "Watch" else "All channels"), "mt-[0.9rem] text-[1.5rem] text-ink-dim")
          }
          box("flex w-[13rem] shrink-0 flex-col items-center justify-center gap-[1.6rem]") {
            if (!c?.logo.isNullOrEmpty()) picture(c!!.logo, "max-h-[6rem] max-w-[12rem]")
            box("flex h-[6.4rem] w-[6.4rem] items-center justify-center rounded-full bg-accent text-on-accent") { icon("i:play", "h-[2.8rem] w-[2.8rem] fill-current") }
          }
        }
        box("grid min-h-0 flex-[1.6] grid-cols-3 grid-rows-3 gap-[1.2rem]") {
          for ((i, ch) in list.drop(1).take(8).withIndex()) button("ch${i + 1}", CARD, { a.play(ch) }) {
            val q = a.programs[ch.tuner]
            box("flex w-full items-center gap-[0.8rem]") {
              if (ch.logo.isNotEmpty()) picture(ch.logo, "max-h-[2.4rem] max-w-[4.6rem] shrink-0") else if (ch.number.isNotEmpty()) text(ch.number, "tabular text-[1.25rem] font-bold text-accent")
              text(ch.name, "min-w-0 flex-1 truncate text-[1.45rem] font-bold")
              if (ch.url in favs) icon("i:heart", "h-[1.2rem] w-[1.2rem] shrink-0 fill-red-400 text-red-400")
            }
            if (q != null && q.now.isNotEmpty()) box("mt-auto w-full") { text(q.now, "truncate text-[1.15rem] text-ink-dim"); bar(q, "mt-[0.7rem]") }
          }
          button("all", "$CARD justify-between", { a.go("livetv", "") }) {
            if (o.num("uiScale", 100.0) <= 115) icon("i:layout-grid", "h-[2rem] w-[2rem] shrink-0 text-accent")
            box { text(t("All channels"), "text-[1.45rem] font-bold"); if (a.dish > 0) text("${a.dish}", "tabular text-[1.15rem] text-ink-dim") }
          }
        }
      }
      box("flex w-[25rem] shrink-0 flex-col gap-[1.6rem]") {
        box("text-end") {
          with(Bits) { mubarak(a, "mb-[0.6rem] px-[1.1rem] py-[0.35rem]") }
          val g = Shade(0f, 0.15f * Look.rem, 1.2f * Look.rem, 0f, Look.heroShade)
          text(a.time(a.clock), "tabular text-[5.6rem] leading-none tracking-[-0.03em]").also { it.glow = g; val w = o.int("clockWeight", 200); weightOf(it, w) }
          text(t.date(Date(a.clock), "EEEEMMMMd"), "mt-[0.8rem] text-[1.3rem] font-semibold").glow = g
          text(Hijri.of(a.cal, o.int("prayer.hijriOffset")).name(t.lang in setOf("ar", "ur", "fa")), "mb-[0.5rem] text-[1.15rem] font-semibold text-accent").glow = g
          if (o.on("showWeather", true)) a.weather?.let { w -> box("flex justify-end") { weather(a, w) } }
        }
        next(a, "w-full")
        with(Bits) { ramadan(a, "w-full"); family(a, "", "w-full", if (a.ramadan != null) 1 else 2) }
        box("mt-auto grid grid-cols-2 gap-[1.1rem]") {
          val use = a.apps.filter { !it.hidden }
          for (p in (use.filter { it.pinned } + use.filter { !it.pinned }).take((if (a.ramadan != null) 4 else 6) - if (a.family.isNotEmpty()) 2 else 0)) button("app:${p.id}", "ring-out relative flex aspect-video items-center justify-center overflow-hidden rounded-[1rem] focus:z-10 focus:scale-[1.05]", { a.launch(p) }) { back = paintOf(p.bg); face(p) }
        }
      }
    }
  } }
  private fun weightOf(e: El, w: Int) { if (w != 400) e.wish = w }
  fun El.wash() { box("fixed inset-0 -z-10") { back = Grad(if (Look.rtl) 270f else 90f, intArrayOf(Look.fade(Look.canvas, 0.84f), Look.fade(Look.canvas, 0.6f), Look.fade(Look.canvas, 0.45f)), floatArrayOf(0f, 0.34f, 1f)); box("absolute inset-0") { back = Grad(180f, intArrayOf(Look.fade(Look.canvas, 0.88f), Look.fade(Look.canvas, 0.55f), Look.fade(Look.canvas, 0f)), floatArrayOf(0f, 0.16f, 0.32f)) } } }
  fun paintOf(bg: String): Any = if (bg.contains("gradient")) Look.gradient(bg) ?: 0xff1b1d24.toInt() else Look.css(bg) ?: 0xff1b1d24.toInt()
  fun El.weather(a: App, w: Weather.Today) = box("flex items-center justify-center gap-[0.7rem] text-[1.15rem] text-ink-dim") {
    icon(Weather.icon(w), "h-[1.5rem] w-[1.5rem] text-accent").share = 1.8f
    text("${w.temp}°", "tabular font-semibold text-ink"); text(a.t(Weather.LABELS[w.code] ?: "Cloudy")); text("↑${w.hi}° ↓${w.lo}°", "tabular text-ink-faint").ltr = true
  }
  /** The next prayer, with how far along the time to it is. */
  fun El.next(a: App, names: String) = button("prayer", "glass relative overflow-hidden rounded-[1.75rem] p-[1.5rem] text-start shadow-2xl focus:scale-[1.04] focus:ring-[0.2rem] focus:ring-ink $names", { a.go("prayer", "") }) {
    val n = a.times; val t = a.t; val left = n.nextAt - a.clock
    box("flex items-center justify-between") {
      box("flex items-center gap-[0.55rem] text-[0.95rem] font-semibold uppercase tracking-[0.14em] text-accent") { icon("i:mosque", "h-[1.35rem] w-[1.35rem]").share = 2f; text(t("Next prayer")) }
      text(Times.AR[n.next], "arabic text-[1.15rem] text-ink-dim")
    }
    box("mt-[0.7rem] flex items-baseline justify-between") { text(t(Times.EN[n.next]), "text-[2.6rem] font-bold leading-none tracking-tight text-ink"); text(a.time(n.nextAt), "tabular text-[1.6rem] font-semibold text-ink") }
    box("mt-[1.1rem] h-[0.3rem] overflow-hidden rounded-full bg-ink/15") { box("h-full rounded-full bg-accent w-[${n.progress * 100}%]") }
    text(t("{time} remaining", "time" to Times.left(left, t)) + if (n.isTomorrow) " · ${t("tomorrow")}" else "", "mt-[0.6rem] text-[1.05rem] font-medium ${if (left < 900000) "text-accent" else "text-ink-dim"}")
  }
}

object PrayerPage {
  private val ICONS = arrayOf("i:moon-star", "i:sunrise", "i:sun", "i:cloud-sun", "i:sunset", "i:moon")
  private val METHODS = mapOf("uae" to "UAE (Awqaf)", "ummalqura" to "Umm Al-Qura", "mwl" to "Muslim World League", "egypt" to "Egyptian Authority", "karachi" to "Karachi", "isna" to "ISNA (North America)", "qatar" to "Qatar", "kuwait" to "Kuwait", "singapore" to "Singapore / Malaysia / Indonesia", "turkey" to "Turkey (Diyanet)", "tehran" to "Tehran", "moonsighting" to "Moonsighting Committee")
  fun build(e: El, a: App) = with(e) {
    val o = a.o; val t = a.t; val n = a.times; val plus = o.int("prayer.hijriOffset"); val h = Hijri.of(a.cal, plus); val ar = t.lang in setOf("ar", "ur", "fa")
    box("h-full overflow-y-auto pb-[4rem] ps-[9rem] pe-[4rem] pt-[4rem]") {
      box("flex items-end justify-between") {
        box {
          text(t("Prayer times"), "text-[1rem] font-semibold uppercase tracking-[0.2em] text-accent")
          text(h.name(ar), "mt-[0.4rem] text-[2.8rem] font-bold tracking-tight")
          box("mt-[0.3rem] flex items-center gap-[1.4rem] text-[1.2rem] text-ink-dim") { text(t.date(Date(a.clock), "EEEEdMMMMyyyy")); text(h.name(true), "arabic") }
        }
        box("flex gap-[1rem]") {
          button("place", "focus-row glass flex items-center gap-[0.6rem] rounded-full px-[1.4rem] py-[0.8rem] text-[1.05rem] font-semibold", { a.go("settings", "location") }) { icon("i:map-pin", "h-[1.2rem] w-[1.2rem]"); text(o.str("location.label").split(", ").joinToString(if (t.rtl) "، " else ", ") { t(it) }) }
          button("method", "focus-row glass flex items-center gap-[0.6rem] rounded-full px-[1.4rem] py-[0.8rem] text-[1.05rem] font-semibold", { a.go("settings", "prayer") }) { icon("i:calculator", "h-[1.2rem] w-[1.2rem]"); text(t(METHODS[o.str("prayer.method")] ?: "")) }
        }
      }
      box("mt-[2.5rem] grid grid-cols-6 gap-[1.2rem]") {
        for (i in 0..5) {
          val now = i == n.current; val next = i == n.next && !n.isTomorrow; val passed = n.today[i] < a.clock && !now
          button("p$i", "relative flex flex-col rounded-[1.6rem] p-[1.6rem] focus:scale-[1.05] focus:ring-[0.2rem] focus:ring-ink ${if (now) "bg-accent text-on-accent shadow-[0_1.5rem_3rem_rgb(0_0_0/0.4)]" else "glass"} ${if (passed) "opacity-60" else ""}", {}) {
            first = next
            box("flex items-center justify-between") {
              icon(ICONS[i], "h-[2rem] w-[2rem]").share = 1.6f
              if (now) text(t("Now"), "rounded-full bg-on-accent/15 px-[0.7rem] py-[0.2rem] text-[0.8rem] font-bold uppercase tracking-widest")
              if (next) text(t("Next"), "rounded-full bg-accent/20 px-[0.7rem] py-[0.2rem] text-[0.8rem] font-bold uppercase tracking-widest text-accent")
            }
            text(t(Times.EN[i]), "mt-[2.4rem] text-[1.6rem] font-bold")
            text(Times.AR[i], "arabic text-[1.2rem] ${if (now) "opacity-75" else "text-ink-dim"}")
            text(a.time(n.today[i]), "tabular mt-[1rem] text-[2.4rem] font-semibold leading-none tracking-tight")
            text(if (next) t("in {time}", "time" to Times.left(n.today[i] - a.clock, t)) else "", "mt-[0.6rem] h-[1.4rem] text-[0.95rem] ${if (now) "opacity-75" else "text-ink-dim"}")
          }
        }
      }
      box("mt-[3rem] flex items-center gap-[0.6rem] text-[1.1rem] font-semibold text-ink-dim") { icon("i:calendar-days", "h-[1.3rem] w-[1.3rem]"); text(t("Upcoming Islamic dates")) }
      box("mt-[1rem] grid grid-cols-4 gap-[1.2rem]") {
        for (v in Hijri.coming(plus).take(4)) button("ev:${v.e.key}", "glass rounded-[1.4rem] p-[1.4rem] focus:scale-[1.04] focus:ring-[0.2rem] focus:ring-ink", {}) {
          box("flex items-baseline justify-between") { text(t(v.e.en), "text-[1.3rem] font-bold"); text(v.e.ar, "arabic text-[1.05rem] text-ink-dim") }
          box("mt-[0.9rem] flex items-baseline gap-[0.5rem]") { text("${v.days}", "tabular text-[2.6rem] font-semibold leading-none text-accent"); text(t(if (v.days == 1) "day" else "days"), "text-[1.1rem] text-ink-dim") }
          text("${t.date(v.date, "EEEdMMMyyyy")} · ${v.h.name(ar)}", "mt-[0.5rem] text-[0.95rem] text-ink-faint")
        }
      }
      text(t("Dates follow the Umm al-Qura calendar and may shift by a day with local moon sighting. Adjust in Settings → Prayer."), "mt-[1.2rem] text-[0.95rem] text-ink-faint")
      a.ramadan?.let { ramadan(a, it) }
    }
  }
  /** Ramadan: the nights of taraweeh, and the Qur'an read through once, a juz a day. */
  private fun El.ramadan(a: App, r: Ramadan) = box("mt-[3rem]") { val t = a.t; val o = a.o; val year = "${r.year}"
    fun done(k: String) = ((o.get("ramadan.$k") as? org.json.JSONObject)?.optJSONArray(year))?.let { l -> List(l.length()) { l.getInt(it) } } ?: emptyList()
    fun flip(k: String, n: Int) { val l = done(k); o.set("ramadan.$k", org.json.JSONObject((o.get("ramadan.$k") as? org.json.JSONObject)?.toString() ?: "{}").put(year, org.json.JSONArray(if (n in l) l - n else l + n))) }
    fun El.track(k: String, title: String, sub: String, today: Int, odd: Boolean) = box("glass rounded-[1.4rem] p-[1.3rem]") { val l = done(k)
      box("flex items-baseline justify-between") { text(t(title), "text-[1.3rem] font-bold"); text(t(sub, "n" to l.size), "text-[1rem] text-ink-dim") }
      box("mt-[0.9rem] grid grid-cols-10 gap-[0.5rem]") { for (n in 1..30) { val on = n in l
        button("$k:$n", "relative flex aspect-square items-center justify-center rounded-[0.7rem] text-[1rem] font-bold focus:scale-[1.15] focus:ring-[0.18rem] focus:ring-ink ${if (on) "bg-accent text-on-accent" else if (n == today) "bg-accent/20 text-accent ring-[0.12rem] ring-accent/60" else "bg-current/8 text-ink-dim"}", { flip(k, n) }) {
          if (on) icon("i:check", "h-[1.1rem] w-[1.1rem]") else text("$n", "tabular"); if (odd && n >= 21 && n % 2 == 1 && !on) box("absolute end-[0.25rem] top-[0.2rem] h-[0.35rem] w-[0.35rem] rounded-full bg-accent") } } } }
    fun El.dua(k: String, title: String) { val d = o.data("ramadan").getJSONObject(k); button("dua:$k", "glass rounded-[1.4rem] p-[1.3rem] text-start focus:scale-[1.02] focus:ring-[0.2rem] focus:ring-ink", {}) { text(t(title), "text-[0.9rem] font-semibold uppercase tracking-[0.15em] text-accent"); text(d.getString("ar"), "quran mt-[0.4rem] text-[1.7rem] leading-[1.7]"); text(t(d.getString("en")), "text-[1rem] text-ink-dim"); text("— ${t(d.getString("source"))}", "mt-[0.2rem] text-[0.85rem] text-ink-faint") } }
    box("flex items-center gap-[0.6rem] text-[1.1rem] font-semibold text-ink-dim") { icon("i:moon", "h-[1.3rem] w-[1.3rem] text-accent"); text("${t("Ramadan {year}", "year" to r.year)} · ${t("day {n}", "n" to r.day)}"); if (r.preview) text("· ${t("preview")}", "text-[0.95rem] font-normal text-ink-faint") }
    box("mt-[1rem] grid grid-cols-2 gap-[1.2rem]") {
      track("taraweeh", "Taraweeh", "{n} of 30 nights", if (r.night > 0) r.night else r.day, true)
      box { track("khatm", "Qur'an khatm", "{n} of 30 juz", minOf(30, r.day), false); val next = (1..30).firstOrNull { it !in done("khatm") } ?: 30
        button("juz", "focus-row mt-[0.8rem] flex w-fit items-center gap-[0.6rem] rounded-full bg-accent px-[1.4rem] py-[0.75rem] text-[1.05rem] font-semibold text-on-accent", { a.work { val b = Book.load(a.tv.ctx()); { a.go("quran", ""); a.read(b.juzStart[next - 1], false) } } }) { icon("i:book-open-text", "h-[1.2rem] w-[1.2rem]"); text(t("Read juz {n}", "n" to next)) } }
    }
    box("mt-[1.2rem] grid grid-cols-2 gap-[1.2rem]") { dua("iftar", "Dua for breaking the fast"); dua("qadr", "Dua for Laylat al-Qadr") }
  }
}
object AppsPage {
  /** An app, its name under it while it has the highlight. */
  fun El.tile(a: App, p: AppInfo, names: String, start: Boolean, faint: Boolean) = with(Shell) { box(names) {
    button("app:${p.id}", "relative flex aspect-video w-full items-center justify-center overflow-hidden rounded-[1.1rem] shadow-[0_0.75rem_2rem_rgb(0_0_0/0.35)] ring-1 ring-white/10 focus:z-10 focus:scale-[1.09] focus:shadow-[0_1.5rem_3.5rem_rgb(0_0_0/0.55)] focus:ring-[0.22rem] focus:ring-white ${if (faint) "opacity-55 focus:opacity-100" else ""}", { a.launch(p) }) {
      first = start; back = GuideHome.paintOf(p.bg); face(p)
      box("absolute inset-0 bg-gradient-to-b from-white/10 to-transparent opacity-60")
    }
    box("mt-[0.9rem] text-center text-[1.05rem] font-semibold text-ink") { showsFor = "app:${p.id}"
      text(p.name, "text-center")
      if (p.desc.isNotEmpty()) text(a.t(p.desc), "mt-[0.15rem] line-clamp-2 text-center text-[0.85rem] font-medium text-ink-faint")
    }
  } }
  fun build(e: El, a: App) = with(Shell) { with(e) {
    val t = a.t; val more = a.more
    val groups = (a.o.list("categories").objects().map { it.getString("id") to it.getString("label") } + ("android" to "More on this TV")).map { (id, l) -> l to a.apps.filter { it.cat.ifEmpty { "streaming" } == id } }.filter { it.second.isNotEmpty() } + if (more.isEmpty()) emptyList() else listOf("Get from Google Play" to more)
    box("h-full overflow-y-auto pb-[4rem] ps-[9rem] pe-[4rem] pt-[3.5rem]") {
      text(t("Apps"), "text-[2.6rem] font-bold tracking-tight")
      text(t("The apps on this TV. Apps under Get from Google Play open their page in the Play Store."), "mt-[0.3rem] text-[1.15rem] text-ink-dim")
      for ((i, g) in groups.withIndex()) box("mt-[2.2rem]") {
        text(t(g.first), "mb-[1rem] text-[1.15rem] font-semibold uppercase tracking-[0.14em] text-accent")
        box("grid grid-cols-5 gap-x-[1.6rem] gap-y-[1.4rem]") {
          for ((j, p) in g.second.withIndex()) tile(a, p, "relative", i == 0 && j == 0, g.second === more)
        }
      }
    }
  } }
}

object NewsPage {
  class Item(val title: String, val link: String, val at: Long)
  private fun ago(at: Long): String { val m = Math.round((System.currentTimeMillis() - at) / 60000.0); return if (m < 0) "" else if (m < 60) "${m}m" else if (m < 1440) "${Math.round(m / 60.0)}h" else "${Math.round(m / 1440.0)}d" }
  fun build(e: El, a: App) = with(e) {
    val t = a.t
    box("h-full overflow-hidden pb-[2rem] ps-[9rem] pe-[4rem] pt-[4rem]") {
      box("flex items-end justify-between") {
        box { text(t("News"), "text-[2.6rem] font-bold tracking-tight"); text(t("Breaking, regional and UAE headlines. Refreshes every 10 minutes."), "mt-[0.3rem] text-[1.15rem] text-ink-dim") }
        if (a.newsLoading) text(t("Loading"), "text-ink-dim")
      }
      box("mt-[2rem] grid h-[calc(100%-7rem)] grid-cols-3 gap-[1.5rem]") {
        for ((k, f) in a.o.arr("news.feeds").objects().take(3).withIndex()) box("glass flex min-h-0 flex-col rounded-[1.6rem] p-[1.2rem]") {
          val items = a.news[f.optString("name")] ?: emptyList()
          box("flex items-center justify-between px-[0.6rem] pb-[0.8rem]") { text(t(f.optString("label")), "text-[0.9rem] font-bold uppercase tracking-[0.18em] text-accent"); text(f.optString("name"), "arabic text-[1.3rem] font-bold") }
          box("min-h-0 flex-1 space-y-[0.4rem] overflow-y-auto") { key = "news$k"
            if (items.isEmpty()) text(if (a.newsLoading) "جارٍ التحميل…" else "لا توجد أخبار متاحة", "arabic px-[0.6rem] py-[1rem] text-[1.1rem] text-ink-faint")
            for ((i, n) in items.withIndex()) button("n$k.$i", "focus-row arabic w-full rounded-[1rem] px-[1rem] py-[0.8rem] text-right", { a.open(n.link) }) {
              text(n.title, "text-[1.2rem] font-semibold leading-snug text-right"); text(ago(n.at), "dim-on-focus mt-[0.25rem] text-[0.9rem] text-ink-faint text-right")
            }
          }
        }
      }
    }
  }
}
