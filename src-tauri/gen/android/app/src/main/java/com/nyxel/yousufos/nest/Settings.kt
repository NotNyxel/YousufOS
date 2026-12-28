package com.nyxel.yousufos.nest

import com.nyxel.yousufos.*
import org.json.JSONArray
import org.json.JSONObject
import java.util.Date

/** The settings: the sections at the side, what's in one beside them. Each line writes its setting at once. */
object SettingsPage {
  class Item(val id: String, val label: String, val icon: String)
  val GROUPS = listOf(
    "Look" to listOf(Item("appearance", "Appearance", "i:palette"), Item("home", "Home Screen", "i:house"), Item("backgrounds", "Backgrounds", "i:image"), Item("screensaver", "Screensaver", "i:monitor-play"), Item("language", "Language", "i:languages"), Item("fun", "Fun", "i:party-popper")),
    "TV and apps" to listOf(Item("livetv", "Live TV", "i:tv"), Item("simple", "Simple mode", "i:accessibility"), Item("apps", "Apps", "i:app-window"), Item("tv", "TV", "i:monitor-cog")),
    "Prayer and reminders" to listOf(Item("prayer", "Prayer & Adhan", "i:mosque"), Item("reminders", "Reminders", "i:bell-ring"), Item("location", "Location", "i:map-pin")),
    "Sound and news" to listOf(Item("sound", "Ambient Sound", "i:music"), Item("news", "News", "i:newspaper")),
    "Family" to listOf(Item("phone", "Phone & Remote", "i:smartphone"), Item("kids", "Kids profile", "i:baby"), Item("cameras", "Cameras", "i:cctv")),
    "This device" to listOf(Item("updates", "Updates", "i:download"), Item("system", "System", "i:cpu"), Item("experimental", "Experimental", "i:flask-conical")),
  )
  private const val SIDE = "focus-row flex w-full items-center gap-[1rem] rounded-[1rem] px-[1.2rem] py-[0.62rem] text-start text-[1.15rem] font-semibold"

  fun build(e: El, a: App) = with(RowLook) { with(e) {
    val t = a.t; val q = a.find
    box("flex h-full gap-[2.5rem] pb-[3rem] ps-[9rem] pe-[4rem] pt-[4rem]") {
      box("flex w-[20rem] shrink-0 flex-col") { trap = "sections"
        box("mb-[1.2rem] flex items-center justify-between gap-[0.8rem]") {
          text(t("Settings"), "text-[2.6rem] font-bold tracking-tight")
          button("tvsettings", "focus-row flex shrink-0 items-center gap-[0.5rem] rounded-full bg-ink/10 px-[1rem] py-[0.6rem] text-[1rem] font-semibold", { a.tv.openSettings("") }) { icon("i:monitor-cog", "h-[1.3rem] w-[1.3rem]"); text(t("TV settings"), "whitespace-nowrap") }
        }
        box("-mx-[0.6rem] min-h-0 flex-1 space-y-[0.2rem] overflow-y-auto px-[0.6rem] pb-[0.6rem]") { key = "sections"
          button("sec:find", "$SIDE ${if (q.isNotEmpty()) "bg-ink/10 text-ink" else "text-ink-dim"}", { a.ask(Typing(t("Find a setting"), t("Part of its name is enough, e.g. adhan, clock, wallpaper"), q, saveLabel = "Search", arabic = t.lang == "ar") { v -> a.find = v.trim(); a.again(); if (a.find.isNotEmpty()) a.focus("found:0") }) }) { icon("i:search", "h-[1.5rem] w-[1.5rem]").share = 1.8f; text(if (q.isNotEmpty()) "“$q”" else t("Find a setting"), "truncate") }
          for ((g, items) in GROUPS) box {
            text(t(g), "px-[1.2rem] pb-[0.2rem] pt-[0.8rem] text-[0.85rem] font-bold uppercase tracking-[0.14em] text-ink-faint")
            for (s in items) button("sec:${s.id}", "$SIDE ${if (a.section == s.id && q.isEmpty()) "bg-ink/10 text-ink" else "text-ink-dim"}", { a.focusIn("panel") }) {
              first = s.id == a.section; onFocus = { a.later("section", 160) { if (a.section != s.id || a.find.isNotEmpty()) { a.section = s.id; a.find = ""; a.again() } } }
              icon(s.icon, "h-[1.5rem] w-[1.5rem] shrink-0").share = 1.8f; text(t(s.label), "truncate"); if (s.id == "updates" && a.fresh) box("ms-auto h-[0.8rem] w-[0.8rem] shrink-0 rounded-full bg-accent")
            }
          }
        }
      }
      box("glass min-w-0 flex-1 overflow-y-auto rounded-[1.8rem] p-[1.2rem]") { enter = "panel"; key = "panel:${if (q.isEmpty()) a.section else "?$q"}"
        if (q.isEmpty()) rows(a, lines(a, a.section), "set") else found(a, q)
      }
    }
  } }
  /** The settings have a PIN. */
  fun locked(e: El, a: App) = with(e) { val t = a.t
    fun ask() = a.ask(PinPad(t("Settings PIN")) { p -> if (p != a.o.str("lock.pin")) false else { a.openSettings = true; a.close(); a.again(); a.focus("sec:${a.section}"); true } })
    box("flex h-full flex-col items-center justify-center gap-[1.4rem] text-center") {
      icon("i:lock", "h-[5rem] w-[5rem] text-accent").share = 1.6f; text(t("The settings are locked"), "text-[2.4rem] font-bold")
      button("unlock", "focus-row rounded-full bg-accent px-[2.6rem] py-[0.9rem] text-[1.4rem] font-bold text-on-accent", { ask() }) { first = true; text(t("Enter the PIN")) }
    }
  }
  /** From a line back to its section. */
  fun back(a: App, at: String?): String? = if (at == null || at.startsWith("sec:") || at == "tvsettings") null else if (a.find.isNotEmpty()) "sec:find" else "sec:${a.section}"

  private class Hit(val section: String, val title: String, val row: Row, val s: Int)
  private fun El.found(a: App, q: String) {
    val words = Catalog.plain(q).split(' ').filter { it.isNotEmpty() }; val hits = ArrayList<Hit>()
    for ((_, l) in GROUPS) for (s in l) { val title = a.t(s.label); for (r in lines(a, s.id)) { if (r.kind < Row.OPTION || r.label.isEmpty()) continue
      val n = Catalog.plain(r.label); val all = "$n ${Catalog.plain(r.hint)} ${Catalog.plain(title)}"
      if (words.isNotEmpty() && words.all { it in all }) hits.add(Hit(s.id, title, r, if (words.all { it in n }) (if (n.startsWith(words[0])) 3 else 2) else 1)) } }
    text(a.t(if (hits.isEmpty()) "No setting matches “{q}”." else "Settings matching “{q}”", "q" to q), "px-[1.5rem] pb-[0.6rem] text-[1.1rem] text-ink-dim")
    for ((i, h) in hits.sortedByDescending { it.s }.take(30).withIndex()) button("found:$i", "focus-row flex min-h-[4.4rem] w-full items-center justify-between gap-[2rem] rounded-[1.1rem] px-[1.5rem] py-[0.8rem] text-start", { a.section = h.section; a.find = ""; a.again(); a.focus("set:${h.row.label}") }) { first = i == 0
      box("min-w-0") { text(h.row.label, "text-[1.25rem] font-semibold"); if (h.row.hint.isNotEmpty()) text(h.row.hint, "dim-on-focus truncate text-[0.95rem] text-ink-faint") }
      text(h.title, "accent-on-focus shrink-0 text-[1.05rem] font-semibold text-accent")
    }
  }

  fun lines(a: App, id: String): List<Row> = Rows(a).apply { when (id) {
    "appearance" -> appearance(); "home" -> home(); "backgrounds" -> backgrounds(); "screensaver" -> screensaver(); "language" -> language(); "fun" -> fun_()
    "livetv" -> livetv(); "simple" -> simple(); "apps" -> apps(); "tv" -> tv(); "prayer" -> prayer(); "reminders" -> reminders(); "location" -> location()
    "sound" -> sound(); "news" -> news(); "phone" -> phone(); "kids" -> kids(); "cameras" -> cameras(); "updates" -> updates(); "system" -> system(); "experimental" -> experimental()
  } }.list

  private fun pairs(o: Store, name: String): List<Pair<Any, String>> = o.list(name).let { l -> List(l.length()) { l.getJSONArray(it).let { p -> p.getString(0) to p.getString(1) } } }
  private fun Rows.minutes(l: List<Int>): List<Pair<Any, String>> = l.map { it to t("{n} min", "n" to it) }
  private fun Rows.typed(title: String, hint: String, value: String, web: Boolean = false, port: String = "", secret: Boolean = false, save: (String) -> Unit) = a.ask(Typing(title, hint, value, web, port, secret, arabic = !web && !secret && t.lang == "ar", save = save))
  private fun Rows.place(code: String) = Countries.name(Countries.find(o, code), t.lang == "ar")

  // ------------------------------------------------------------------- the look
  private fun Rows.appearance() {
    title("Layout"); drawn { layouts(it) }
    title("Theme")
    option("Theme", "", o.str("theme").let { if (it == "amoled") "onyx" else it }, o.data("themes").let { d -> d.keys().asSequence().map { it to d.getJSONObject(it).getString("label") }.toList() }) { o.set("theme", it) }
    pick("Accent colour", "", "accent", listOf<Pair<Any, String>>("theme" to "Match theme") + o.data("accents").keys().asSequence().filter { it != "theme" }.map { it to it.replaceFirstChar { c -> c.uppercase() } } + listOf("custom" to "Custom"))
    title("Cards & background")
    percent("Card opacity", "Lower = more see-through glass", "panelOpacity", 5, 100, 5)
    slider("Card blur", "Blur behind cards (off in Performance mode)", o.num("blur"), 0, 48, 4, { if (it > 0) "${it}px" else "Off" }) { o.set("blur", it) }
    percent("Wallpaper dimming", "", "wallDim", 0, 70, 5)
    pick("Visual effects", when (o.str("effects")) { "full" -> "Moving wallpapers and blurred pages (needs a good GPU)"; "performance" -> "No blur at all: smoothest on slower laptops"; else -> "Recommended for most TVs" }, "effects", listOf("full" to "Full", "balanced" to "Balanced", "performance" to "Performance"))
    title("Text & clock")
    pick("Interface font", "", "uiFont", pairs(o, "uiFonts")); pick("Qur'an & hadith font", "", "arabicFont", pairs(o, "arabicFonts"))
    percent("Interface size", "Scales everything, like zoom", "uiScale", 80, 130, 5)
    pick("Clock style", "", "clockWeight", listOf(200 to "Light", 400 to "Regular", 700 to "Bold")); pick("Clock format", "", "clock24", listOf(false to "12-hour", true to "24-hour"))
    if (o.str("accent") == "custom") {
      val c = Look.css(o.str("customAccent")) ?: 0xffc79bff.toInt(); val h = FloatArray(3).also { androidx.core.graphics.ColorUtils.colorToHSL(c, it) }
      fun put(v: Int) = o.set("customAccent", "#%06x".format(v and 0xffffff))
      fun hsl(i: Int, v: Float) = put(androidx.core.graphics.ColorUtils.HSLToColor(h.clone().also { it[i] = v }))
      val rgb = intArrayOf(c shr 16 and 255, c shr 8 and 255, c and 255); fun with(i: Int, v: Int) = rgb.clone().also { it[i] = v }.let { (0xff shl 24) or (it[0] shl 16) or (it[1] shl 8) or it[2] }
      val rainbow = Grad(90f, intArrayOf(0xffff0000.toInt(), 0xffffff00.toInt(), 0xff00ff00.toInt(), 0xff00ffff.toInt(), 0xff0000ff.toInt(), 0xffff00ff.toInt(), 0xffff0000.toInt()), FloatArray(7) { it / 6f })
      title("Custom colour"); drawn { wheel(it, c, h) }
      slider("Hue", "", h[0].toDouble(), 0, 359, 5, { "$it°" }, rainbow) { hsl(0, it.toFloat()) }
      slider("Saturation", "", h[1] * 100.0, 0, 100, 5, { "$it%" }) { hsl(1, it / 100f) }; slider("Brightness", "", h[2] * 100.0, 10, 90, 5, { "$it%" }) { hsl(2, it / 100f) }
      for ((i, n) in listOf("Red", "Green", "Blue").withIndex()) slider(n, "", rgb[i].toDouble(), 0, 255, 5, { "$it" }, Grad(90f, intArrayOf(with(i, 0), with(i, 255)), floatArrayOf(0f, 1f))) { put(with(i, it)) }
    }
  }
  /** The six looks, drawn small. OK wears one straight away. */
  fun El.layouts(a: App, picked: () -> Unit = {}) = box("grid grid-cols-3 gap-[1.2rem] px-[0.8rem] py-[0.6rem]") {
    val l = a.o.list("layouts").objects(); val now = a.o.str("layout").ifEmpty { "classic" }
    for (x in l) { val id = x.getString("id"); val on = id == now
      button("set:${a.t(x.getString("label"))}", "rounded-[1.2rem] text-start focus:z-10 focus:scale-[1.04]", { a.o.set("layout", id); picked() }) { first = on
        box("relative aspect-video overflow-hidden rounded-[1rem] group-focus:ring-[0.25rem] group-focus:ring-ink ${if (on) "ring-[0.18rem] ring-accent" else "ring-1 ring-line"}") { ltr = true
          back = Grad(170f, intArrayOf(Look.mix(Look.canvas, 0xff3b6ea5.toInt(), 0.3f), Look.canvas), floatArrayOf(0f, 0.75f))
          val d = x.getJSONArray("draw")
          for (i in 0 until d.length()) { val b = d.getJSONArray(i); val c = b.getString(4); val r = b.getDouble(5)
            box("absolute left-[${b.get(0)}%] top-[${b.get(1)}%] w-[${b.get(2)}%] h-[${b.get(3)}%] ${if (r == 9.0) "rounded-full" else "rounded-[${r / 12}rem]"} ${if (c.startsWith("#")) "" else "bg-$c"}") { if (c.startsWith("#")) back = Look.css(c) } }
          if (on) box("absolute end-[0.6rem] top-[0.6rem] flex h-[1.9rem] w-[1.9rem] items-center justify-center rounded-full bg-accent text-on-accent") { icon("i:check", "h-[1.2rem] w-[1.2rem]").share = 3f }
        }
        text(a.t(x.getString("label")), "mt-[0.6rem] px-[0.3rem] text-[1.2rem] font-bold")
        text(a.t(x.getString("hint")), "min-h-[2.6rem] px-[0.3rem] text-[0.95rem] leading-snug text-ink-dim")
      }
    }
  }
  private fun El.wheel(a: App, c: Int, h: FloatArray) = box("flex items-center gap-[2rem] px-[1.5rem] py-[1rem]") {
    box("h-[11rem] w-[11rem] shrink-0") { paint = { cv, w, _ -> val p = android.graphics.Paint(1); val m = w / 2
      p.shader = android.graphics.SweepGradient(m, m, intArrayOf(0xffff0000.toInt(), 0xffffff00.toInt(), 0xff00ff00.toInt(), 0xff00ffff.toInt(), 0xff0000ff.toInt(), 0xffff00ff.toInt(), 0xffff0000.toInt()), null).apply { setLocalMatrix(android.graphics.Matrix().apply { setRotate(-90f, m, m) }) }; cv.drawCircle(m, m, m, p)
      p.shader = android.graphics.RadialGradient(m, m, m, intArrayOf(-1, 0xffffff), floatArrayOf(0f, 0.7f), android.graphics.Shader.TileMode.CLAMP); cv.drawCircle(m, m, m, p); p.shader = null
      val r = h[1] * 0.46f * w; val g = Math.toRadians(h[0] - 90.0); val x = m + r * Math.cos(g).toFloat(); val y = m + r * Math.sin(g).toFloat(); p.color = -1; cv.drawCircle(x, y, w * 0.073f, p); p.color = c; cv.drawCircle(x, y, w * 0.05f, p) } }
    box { box("h-[4rem] w-[9rem] rounded-[1rem] shadow-lg") { back = c }; text("#%06x".format(c and 0xffffff), "tabular mt-[0.6rem] text-[1.2rem] font-semibold uppercase"); text(a.t("Use the sliders below"), "text-[0.95rem] text-ink-faint") }
  }
  private fun Rows.home() {
    val showQuran = o.on("showQuran", o.str("homeLayout") != "row"); val showApps = o.on("showApps", o.str("homeLayout") != "quran"); val how: List<Pair<Any, String>> = listOf("both" to "Arabic and English", "ar" to "Arabic only", "en" to "English only")
    title("Home screen")
    toggle("Show app cards", if (showQuran && showApps) "One large app card (← → to switch) next to the Ayah of the day" else "Your pinned apps", showApps) { o.set("showApps", it) }.first = true
    toggle("Show the Ayah of the day", "Qur'an verse with translation and tafsir", showQuran) { o.set("showQuran", it) }
    if (showQuran) pick("Ayah of the day: text", "", "quranCardText", how, "both")
    flip("Show today's hadith", "A short authentic hadith that changes daily", "showHadith")
    if (o.on("showHadith", true)) pick("Today's hadith: text", "", "hadithCardText", how, "both")
    flip("Show news ticker", "", "news.enabled"); flip("Show weather", "Today's temperature for your location, under the clock", "showWeather")
  }
  private fun Rows.worldHint(): String { val c = place(o.str("location.country")); return t("Photos of {place} and the rest of {country} from Wikimedia Commons, changing through the day (needs internet)", "place" to o.str("location.city").ifEmpty { c }, "country" to c) }
  private fun Rows.from() = o.str("backgrounds.source").ifEmpty { if (o.str("backgrounds.collection") == "custom") "custom" else if (o.on("backgrounds.local")) "local" else "builtin" }
  private fun Rows.from(v: String) { o.set("backgrounds.source", v); o.set("backgrounds.local", v == "local") }
  private fun Rows.backgrounds() {
    val f = from(); val photos = o.list("photoCountries").strings().toSet(); val many = o.arr("backgrounds.countries").strings()
    title("Wallpapers")
    option("Wallpapers from", when (f) { "local" -> worldHint(); "builtin" -> "The built-in 4K photos of the UAE (no internet needed)"; "world" -> "Photos from around the world, a new mix every day (needs internet)"; "country" -> "Photos of the country you choose (needs internet)"; "countries" -> "Photos of the countries you choose, mixed (needs internet)"; else -> "Your own photos, from the folder below" }, f,
      listOf("local" to "Your country", "builtin" to "UAE collection", "world" to "Around the world", "country" to "A country", "countries" to "Several countries", "custom" to "Your own images")) { from(it) }.first = true
    if (f == "local") note(t("Your country comes from Settings → Location ({how}). Change it there to see another one.", "how" to t(if (o.str("location.mode") == "auto") "detected automatically" else "chosen by you")))
    if (f == "country") { val c = o.str("backgrounds.country").ifEmpty { o.str("location.country") }; action("Country", place(c), "i:globe") { a.ask(Countries(t("Choose a country for the wallpapers"), photos, { listOf(o.str("backgrounds.country").ifEmpty { o.str("location.country") }) }) { o.set("backgrounds.country", it.getString("code")) }) } }
    if (f == "countries") action("Countries", if (many.isEmpty()) "None chosen yet: photos from around the world" else many.joinToString(" · ") { place(it) }, "i:globe") { a.ask(Countries(t("Choose countries for the wallpapers"), photos, { o.arr("backgrounds.countries").strings() }, true) { x -> flipIn("backgrounds.countries", x.getString("code")) }) }
    if (f == "builtin" || f == "local") option("Collection", if (f == "local") "Used when your country's photos can't be loaded" else "", o.str("backgrounds.collection").let { if (it == "custom") "all" else it }, pairs(o, "collections").filter { it.first != "custom" }.map { it.first as String to it.second }) { o.set("backgrounds.collection", it) }
    pick("Change every", "", "backgrounds.interval", listOf(30, 60, 120, 300, 600).map { it to if (it < 60) t("{n} sec", "n" to it) else t("{n} min", "n" to it / 60) })
    if (f == "custom" || f == "builtin") action("Custom images folder", "${o.str("backgrounds.customDir").ifEmpty { "~/Pictures/YousufOS" }}", "i:refresh-cw") { a.web("action:rescanImages", null) { n -> a.say(t("Found {n} custom images", "n" to n)) } }
    note(t("Night photos (file names containing “night”) are shown after Maghrib, daytime photos after sunrise."))
  }
  private fun Rows.flipIn(path: String, v: String, or: List<String> = emptyList()) { val l = (o.get(path) as? JSONArray)?.strings() ?: or; o.set(path, JSONArray(if (v in l) l - v else l + v)) }
  private fun Rows.screensaver() {
    title("Screensaver")
    pick("Start after", "", "screensaver.timeout", listOf(1, 2, 5, 10, 15, 30).map { it to t("{n} min", "n" to it) } + listOf<Pair<Any, String>>(60 to "1 hour", 0 to "Never")).first = true
    pick("Style", "", "screensaver.mode", listOf("clock" to "Clock", "prayer" to "Prayer Focus", "photos" to "UAE Photography"))
    action("Preview", "Press any key to exit", "i:play") { a.web("action:previewScreensaver", null) {} }
    note(t("OLED protection is always on: the screensaver content drifts slightly every minute."))
    title("Morning screen"); flip("Morning screen", "Once a day: the date, weather, today's prayer times and a hadith", "morning.enabled", false)
    if (o.on("morning.enabled")) {
      pick("Time", "", "morning.time", (8..23).map { val x = "%02d:%02d".format(java.util.Locale.US, it / 2, it % 2 * 30); x to x }, "07:00")
      option("Days", "", o.arr("morning.days").join(",").let { if (it == "1,2,3,4,5") "week" else if (it == "0,1,2,3,4") "uae" else "all" }, listOf("all" to "Every day", "uae" to "Sunday – Thursday", "week" to "Monday – Friday")) { o.set("morning.days", JSONArray(when (it) { "week" -> (1..5); "uae" -> (0..4); else -> (0..6) }.toList())) }
      pick("Stays for", "", "morning.minutes", minutes(listOf(5, 10, 20, 30, 60)), 10); flip("Gentle chime", "", "morning.chime"); action("Show it now", "", "i:sunrise") { a.web("action:previewMorning", null) {} }
    }
  }
  private fun Rows.language() {
    title("Language"); pick("Language", "Interface language · لغة الواجهة", "language", o.list("languages").objects().map { it.getString("code") to it.getString("name") }).first = true
    note(t("Arabic, Urdu and Persian switch the whole screen to right-to-left. Qur'an and hadith always show in Arabic with an English translation."))
  }
  private fun Rows.fun_() {
    val pet = o.str("fun.pet").ifEmpty { "off" }
    title("The home screen"); flip("A living sky", "A drawn wallpaper that follows the sun, the moon and the weather", "fun.sky", false).first = true
    pick("A little friend on the home screen", "It sleeps at night and wears a hat on birthdays. OK pokes it", "fun.pet", listOf("off" to "Nobody", "falcon" to "A falcon", "oryx" to "An oryx"), "off")
    if (pet != "off") action("Its name", o.str("fun.petName").ifEmpty { if (pet == "oryx") "Reem" else "Saqr" }, "i:pencil") { typed(t("Its name"), "", o.str("fun.petName")) { o.set("fun.petName", it.trim().take(20)) } }
    title("When the TV turns on"); flip("A welcome when the TV turns on", "A short animation with a tune, different on Eid, National Day and birthdays. Silent at night", "fun.intro", false); action("Show it now", "", "i:play") { a.web("event:yos-intro", null) {} }
    title("Together"); flip("Reactions from phones", "Emoji from the phone panel float up over what you're watching", "fun.reactions"); flip("Badges", "Silly things to earn. What's counted stays on this TV", "fun.badges")
    action("See the badges", "", "i:award") { a.web("event:yos-fun", "badges") {} }; action("Your family's year", "The year so far, as a short story", "i:calendar-heart") { a.web("event:yos-fun", "story") {} }
    note(t("Psst: some four-digit numbers do something on the home screen."))
  }

  // --------------------------------------------------------------- TV and apps
  private val hasTuner = true
  private fun Rows.livetv() {
    val hold = o.str("iptv.holdOk").ifEmpty { "fav" }; val show = o.str("iptv.show").ifEmpty { "both" }; val order = o.str("iptv.satOrder").ifEmpty { "smart" }; val by = o.str("iptv.groupBy").ifEmpty { "type" }; val tuner = a.tuner
    title("Live TV")
    pick("Holding OK on a channel", if (hold == "menu") "A quick menu: play, favourite or small window" else "Adds it to Favourites (or removes it)", "iptv.holdOk", listOf("fav" to "Favourite", "menu" to "Quick menu"), "fav").first = true
    if (tuner) {
      pick("Channels in Live TV", when (show) { "sat" -> "Only the channels from the satellite dish"; "net" -> "Only the internet (IP-TV) lists"; else -> "The satellite dish and the internet (IP-TV) lists" }, "iptv.show", listOf("both" to "Both", "sat" to "Satellite", "net" to "Internet"), "both")
      pick("Satellite channel order", if (order == "smart") "Qur'an, kids, Egypt, series, films, sports, news, then by country" else "The numbers the TV gave them when it scanned", "iptv.satOrder", listOf("smart" to "Sorted", "tv" to "The TV's own"), "smart")
    }
    pick("Live preview in Live TV", "A small live picture of the highlighted channel, next to the list", "iptv.preview", listOf("picture" to "Picture only", "sound" to "With sound", "off" to "Off"), "picture")
    pick("Sort the channel lists by", when (by) { "country" -> "Country"; "language" -> "Language"; else -> "Kind of channel: News, Religious, Kids, Movies, Music…" }, "iptv.groupBy", listOf("type" to "Type", "country" to "Country", "language" to "Language"), "type")
    // Recording.
    title("Recordings"); pick("Quality of recordings", t("Higher takes more of the TV's storage.") + " " + a.recRoom(), "iptv.recordQuality", listOf("480" to "Small", "720" to "Normal", "1080" to "Best"), "720")
    note(t("Live TV: yellow on an internet channel, then Record. While watching one, the blue button records it for two hours.") + (if (tuner) " " + t(if (a.dishRecords()) "This TV's own tuner says it can record the dish, too: YousufOS can't use that yet." else "This TV doesn't let apps record channels from the dish.") else ""))
    // Tidying up.
    title("Tidy up the channels"); flip("Remove test channels", "Anything called TEST, Test 1, تجريبي and the like", "iptv.noTest")
    if (tuner) {
      flip("Show each channel once", "When the satellite carries the same channel twice, keep the copy that works (HD first)", "iptv.merge"); flip("Skip channels that don't play", "Up and Down go past them, and after a few tries they're hidden", "iptv.skipDead")
      action("Check every channel now", "Tries them one by one, a few seconds each (it can take over an hour). Back stops it and keeps the results", "i:radar", confirm = true) { a.web("check", null) { if (it != true) a.say(t("No satellite channels yet.")) } }
    }
    fun dead() = o.obj("iptv.dead").let { d -> d.keys().asSequence().filter { Tv.dead(it, d) }.map { it to d.getJSONObject(it) }.toList() }
    fun gone() = o.arr("iptv.hiddenChannels").objects().size + if (tuner) dead().size else 0
    action("Hidden channels", if (gone() > 0) t("{n} channels: press to bring them back", "n" to gone()) else "None", "i:eye-off") { a.ask(RowSheet(t("Hidden channels"), t("OK on a channel brings it back"), done = "Close", quiet = true) {
      val mine = o.arr("iptv.hiddenChannels").objects(); val d = if (tuner) dead() else emptyList()
      if (mine.isEmpty() && d.isEmpty()) note(t("No hidden channels."))
      if (mine.size + d.size > 1) action("Bring all of them back", "", "i:rotate-ccw", confirm = true) { o.set("iptv.hiddenChannels", JSONArray()); o.set("iptv.dead", JSONObject()) }.first = true
      for (h in mine) action(h.optString("name"), "Hidden by you", "i:rotate-ccw") { o.set("iptv.hiddenChannels", JSONArray(mine.filter { it !== h })) }
      for ((k, h) in d) action(h.optString("name"), when (h.optString("why")) { "encrypted" -> "Encrypted"; "signal" -> "No signal"; else -> "Doesn't play" }, "i:rotate-ccw") { o.set("iptv.dead", JSONObject(o.obj("iptv.dead").toString()).apply { remove(k) }) }
    }) }
    // One's own categories.
    title("My categories"); val mine = o.arr("iptv.custom").objects()
    for (c in mine) action(c.optString("name"), about(c), "i:pencil") { category(c.optString("id")) }
    action("New category", "For example “Grandma”: Egypt + series, or channels you pick one by one", "i:folder-plus") { typed(t("Name of the category"), "", "") { v -> if (v.isNotBlank()) { val id = System.currentTimeMillis().toString(36); o.set("iptv.custom", JSONArray(o.arr("iptv.custom").objects() + JSONObject().put("id", id).put("name", v.trim()).put("types", JSONArray()).put("countries", JSONArray()).put("channels", JSONArray()))); category(id) } } }
    title("Categories in Live TV"); note(t("Turn off what you don't want to see. In Live TV, {key} on a category hides it too.", "key" to t("Hold OK")))
    val hidden = o.arr("iptv.hidden").strings(); val kinds = LinkedHashMap<String, String>()
    if (tuner) for (l in cats().map { it.second } + "Radio") kinds[l.lowercase()] = l
    for (l in o.list("typeOrder").strings()) kinds[l.lowercase()] = l
    for (k in hidden) if (k !in kinds) kinds[k] = if (Regex("[a-z]{2}").matches(k)) Catalog.country(k, t) else k.replaceFirstChar { it.uppercase() }
    for ((k, l) in kinds) toggle(l, "", k !in hidden) { flipIn("iptv.hidden", k) }
    title("Regions in your channel lists"); val some = o.list("someRegions").strings(); val on = (o.get("iptv.regions") as? JSONArray)?.strings() ?: some
    val lands = o.data("regionOf").let { d -> d.keys().asSequence().groupBy { d.getString(it) } }
    for (r in o.list("regions").objects()) { val id = r.getString("id"); val l = REGION_SAMPLE[id] ?: lands[id] ?: emptyList()
      toggle(r.getString("label"), when (id) { "intl" -> t("Channels made for the whole world"); "other" -> t("Everywhere else"); else -> l.take(5).joinToString(", ") { Catalog.country(it, t) } + if (l.size > 5 || id == "africa") "…" else "" }, id in on) { flipIn("iptv.regions", id, some) } }
    note(t("“Official channels” are the broadcasters' own live streams. Other lists are free streams collected by iptv-org; some are blocked outside their home country."))
    note(t("Add your own playlists in config.json under iptv.playlists, e.g. [{ \"label\": \"My list\", \"url\": \"https://…/list.m3u\" }]."))
    // Through a computer in another country.
    val url = o.str("iptv.proxy.url"); val whenOn = o.str("iptv.proxy.when").ifEmpty { "off" }; val lands2 = o.arr("iptv.proxy.countries").strings().ifEmpty { listOf("AE") }
    title("Through another country (Tailscale)")
    pick("Use it", if (url.isEmpty()) "Not set up yet: add the address of the computer first (see docs/live-tv-proxy.md)" else if (a.proxy.isNotEmpty()) t("On now: Live TV goes through {url}", "url" to a.proxy) else "Off", "iptv.proxy.when", listOf("off" to "Off", "auto" to "Automatic", "always" to "Always"), "off")
    action("Computer's address", url.ifEmpty { "Its Tailscale address and port, e.g. 100.101.102.103:8888" }, "i:pencil") { typed(t("Computer's address"), t("Its Tailscale address and port, e.g. 100.101.102.103:8888"), url) { o.set("iptv.proxy.url", it.trim()) } }
    if (whenOn == "auto") action("Only in", lands2.joinToString(" · ") { place(it) }, "i:globe") { a.ask(Countries(t("Use it while the TV is in"), null, { o.arr("iptv.proxy.countries").strings().ifEmpty { listOf("AE") } }, true) { flipIn("iptv.proxy.countries", it.getString("code"), listOf("AE")) }) }
    note(t("For channels that only play in another country: Live TV (and its small window and recordings) goes through a computer there, over Tailscale. Everything else stays direct. Check the local rules before using it."))
    title("Small window (picture-in-picture)"); note(t("{key} on a channel keeps it playing in a small window while you use the rest of YousufOS or another app. {key} on any channel again closes it.", "key" to t("Play/Pause")))
    pick("Corner", "", "pip.corner", listOf("br" to "Bottom right", "bl" to "Bottom left", "tr" to "Top right", "tl" to "Top left"), "br"); pick("Size", "", "pip.size", listOf(400 to "Small", 480 to "Medium", 640 to "Large"), 480); flip("Start it muted", "", "pip.muted", false)
  }
  private val REGION_SAMPLE = mapOf("gulf" to listOf("ae", "sa", "kw", "qa", "bh", "om"), "levant" to listOf("jo", "lb", "sy", "iq", "ps", "ye"), "nafrica" to listOf("eg", "ly", "tn", "dz", "ma", "sd"), "uk_us" to listOf("uk", "us", "ca", "ie"), "europe" to listOf("fr", "de", "it", "es", "pt", "nl"), "sasia" to listOf("in", "pk", "bd", "lk", "np", "af"), "asia" to listOf("cn", "jp", "kr", "kp", "tw", "hk"), "africa" to listOf("ng", "ke", "za"), "latam" to listOf("mx", "br", "ar", "cl", "co", "pe"), "oceania" to listOf("au", "nz", "fj", "pg", "ws", "to"))
  private fun Rows.cats() = o.list("satCategories").let { l -> List(l.length()) { l.getJSONArray(it).getString(0) to l.getJSONArray(it).getString(1) } }
  private fun Rows.about(c: JSONObject) = ((c.optJSONArray("types")?.strings() ?: emptyList()).map { t(it) } + (c.optJSONArray("countries")?.strings() ?: emptyList()).map { Catalog.country(it, t) } + listOfNotNull((c.optJSONArray("channels")?.length() ?: 0).takeIf { it > 0 }?.let { t("{n} channels", "n" to it) })).joinToString(" · ").ifEmpty { "Empty: press to choose what goes in it" }
  private fun Rows.category(id: String) {
    fun change(f: JSONObject.() -> Unit) = o.set("iptv.custom", JSONArray(o.arr("iptv.custom").objects().map { if (it.optString("id") == id) JSONObject(it.toString()).apply(f) else it }))
    fun my() = o.arr("iptv.custom").objects().firstOrNull { it.optString("id") == id } ?: JSONObject()
    fun of(k: String) = my().optJSONArray(k)?.strings() ?: emptyList()
    fun turn(k: String, v: String) = change { put(k, JSONArray(of(k).let { if (v in it) it - v else it + v })) }
    a.ask(RowSheet(my().optString("name"), t("Channels that are any of these kinds, from any of these countries")) {
      action("Name", my().optString("name"), "i:pencil") { typed(t("Name of the category"), "", my().optString("name")) { v -> if (v.isNotBlank()) change { put("name", v.trim()) } } }.first = true
      action("Countries", of("countries").joinToString(", ") { Catalog.country(it, t) }.ifEmpty { "Any country" }, "i:globe") { a.ask(Countries(t("Countries"), null, { of("countries").map { it.uppercase() } }, true) { turn("countries", it.getString("code").lowercase()) }) }
      title("Kinds of channel"); for (k in (cats().map { it.second } + o.list("typeOrder").strings()).distinct()) if (k != "Other" && k != "General") toggle(k, "", k in of("types")) { turn("types", k) }
      title("Chosen channels"); for (c in my().optJSONArray("channels")?.objects() ?: emptyList()) action(c.optJSONObject("ch")?.optString("name") ?: c.optString("key"), "Press to take it out", "i:x") { change { put("channels", JSONArray((my().optJSONArray("channels")?.objects() ?: emptyList()).filter { it.optString("key") != c.optString("key") })) } }
      note(t("To add a channel: in Live TV, open its options (yellow button, or hold OK with the quick menu on) → Add to one of my categories."))
      action("Delete this category", "", "i:trash-2", confirm = true, danger = true) { a.close(); o.set("iptv.custom", JSONArray(o.arr("iptv.custom").objects().filter { it.optString("id") != id })) }
    })
  }
  /** What a big button can be, in this language. */
  fun tiles(a: App, t: Words): List<Pair<String, String>> { val r = Rows(a, t); return with(r) { tiles() } }
  /** What the TV can open with when it turns on. */
  fun starts(a: App, t: Words): List<Pair<Any, String>> = listOf("home" to t("Home screen"), "last" to t("The last channel"), "fav" to t("My channels")) + a.o.arr("iptv.custom").objects().map { "my:${it.optString("id")}" to it.optString("name") } + Rows(a, t).cats().filter { it.first != "other" }.map { it.first to t(it.second) }
  private fun Rows.tiles(): List<Pair<String, String>> = listOf("" to "Nothing") + (listOf("all" to "All channels", "fav" to "My channels") + cats().filter { it.first != "other" }.map { (k, l) -> k to if (k == "quran") "Qur'an channels" else l }).map { (k, l) -> "tv:$k" to "${t("TV")}: ${t(l)}" } +
    o.arr("iptv.custom").objects().map { "tv:my:${it.optString("id")}" to "${t("TV")}: ${it.optString("name")}" } + listOf("help:call" to "Report a bug", "page:quran" to "Read the Qur'an", "page:prayer" to "Prayer times") + a.apps.map { "app:${it.id}" to "${t("App")}: ${it.name}" }
  private fun Rows.simple() {
    val now = (o.get("simple.tiles") as? JSONArray)?.strings() ?: listOf("tv:news", "app:youtube", "tv:quran"); val all = tiles(); val start = o.str("simple.start").ifEmpty { "first" }
    title("Simple mode"); flip("Simple mode", "A home screen with a few big buttons, and nothing else", "simple.active", false).first = true
    title("The big buttons")
    for (i in 0..5) option(t("Button {n}", "n" to i + 1), "", now.getOrElse(i) { "" }.let { v -> if (all.any { it.first == v }) v else "" }, all) { v -> o.set("simple.tiles", JSONArray(List(6) { if (it == i) v else now.getOrElse(it) { "" } })) }
    pick("TV buttons start with", if (start == "first") "Always the first channel in the list" else "The channel that was on last time", "simple.start", listOf("first" to "First channel", "last" to "Last channel"), "first")
    remote("simple")
    note(t("To leave Simple mode, press that button again, or hold OK on “Full menu” at the bottom of the screen. “My channels” are your Live TV favourites."))
  }
  private fun Rows.apps() {
    fun url(id: String) = o.obj("appUrls").optString(id).ifEmpty { o.list("apps").objects().firstOrNull { it.optString("id") == id }?.optString("url") ?: "" }
    fun edit(id: String, port: Int, title: String, hint: String) = typed(t(title), t(hint), url(id), web = true, port = "$port") { raw ->
      var v = raw.trim().trimEnd('/'); if (v.isNotEmpty() && !Regex("^https?://", RegexOption.IGNORE_CASE).containsMatchIn(v)) v = "http://$v"
      if (v.isNotEmpty() && !Regex("^https?://[^/]+:\\d+", RegexOption.IGNORE_CASE).containsMatchIn(v)) v = Regex("^(https?://[^/]+)", RegexOption.IGNORE_CASE).replace(v, "$1:$port")
      o.set("appUrls", JSONObject(o.obj("appUrls").toString()).apply { if (v.isEmpty()) remove(id) else put(id, v) }); a.say(if (v.isEmpty()) t("Back to the default address") else t("Saved: {url}", "url" to v)) }
    title("Servers on your network")
    action("Jellyfin server", url("jellyfin"), "i:pencil") { edit("jellyfin", 8096, "Jellyfin server", "The address of the PC running Jellyfin, e.g. 192.168.1.20 (Jellyfin on that PC: Dashboard → Networking)") }.first = true
    flip("YousufOS Jellyfin app", "Jellyfin in the YousufOS style, made for the remote.", "jellyfin.native")
    o.obj("jellyfin").optJSONObject("auth")?.let { action("Sign out of Jellyfin", t("Signed in as {name}", "name" to it.optString("userName").ifEmpty { "?" }), "i:log-out") { o.set("jellyfin.auth", null) } }
    action("Home Assistant address", url("homeassistant"), "i:pencil") { edit("homeassistant", 8123, "Home Assistant address", "e.g. homeassistant.local or 192.168.1.30") }
    if (o.str("appView.mode") != "chrome") { title("Per app"); val chrome = o.arr("appView.chromeApps").strings()
      for (p in (o.get("apps") as? JSONArray ?: o.list("apps")).objects()) if (!p.optBoolean("drm") && !p.optBoolean("chrome")) { val id = p.optString("id"); toggle(p.optString("name"), if (id in chrome) "Opens in Chrome" else "Opens inside YousufOS", id !in chrome) { flipIn("appView.chromeApps", id) } } }
  }
  private val TV = listOf(Item("network", "Wi-Fi and network", "i:wifi"), Item("picture", "Picture and display", "i:monitor-cog"), Item("sound", "Sound", "i:volume-2"), Item("bluetooth", "Remotes and Bluetooth", "i:bluetooth"), Item("accounts", "Accounts", "i:user-round"), Item("applist", "Apps on this TV", "i:app-window"), Item("storage", "Storage", "i:hard-drive"), Item("date", "Date and time", "i:calendar-clock"), Item("language", "TV language", "i:languages"), Item("keyboard", "Keyboard", "i:keyboard"), Item("accessibility", "Accessibility", "i:accessibility"), Item("security", "Security", "i:shield-check"), Item("dream", "Screen off and energy", "i:clock"), Item("about", "About this TV", "i:info"))
  private fun Rows.tv() {
    val have = try { JSONArray(a.tv.settingsPages()).strings() } catch (_: Exception) { emptyList() }; val now = t("Now {n}%", "n" to a.tv.volume(0))
    title("TV"); action("Volume up", now, "i:volume-2") { a.tv.volume(1); a.again() }.first = true; action("Volume down", now, "i:volume-1") { a.tv.volume(-1); a.again() }
    if (a.tuner) action("Scan for channels", "The TV's own satellite scan", "i:radar") { a.tv.tvSetup() }
    for (p in TV) if (p.id in have) action(p.label, "", p.icon) { a.tv.openSettings(p.id) }
    action("All TV settings", "Everything else, in the TV's own menu", "i:tv") { a.tv.openSettings("") }
    note(t("These open the TV's own pages. Press Back to return here."))
  }

  // ------------------------------------------------------ prayer and reminders
  private val VOICES = mapOf("makkah" to "Masjid al-Haram, Makkah", "madinah" to "Masjid an-Nabawi, Madinah", "mishary" to "Sheikh Mishary Rashid Alafasy", "dubai" to "Sheikh Abdulrahman Al Hindi", "sheikhzayed" to "Plays ~/Music/Adhan/sheikhzayed.mp3. Until you add it, the Dubai adhan plays")
  private fun Rows.prayer() {
    title("Calculation"); pick("Calculation method", "", "prayer.method", pairs(o, "methods")).first = true
    pick("Asr time", "", "prayer.madhab", listOf("shafi" to "Standard", "hanafi" to "Hanafi"))
    pick("Hijri date adjustment", "Match local moon sighting", "prayer.hijriOffset", (-2..2).map { it to if (it == 0) t("None") else t("{n} day", "n" to if (it > 0) "+$it" else "$it") })
    title("Adhan"); flip("Play Adhan at prayer times", "", "adhan.enabled")
    pick("Adhan voice", VOICES[o.str("adhan.voice")] ?: o.str("adhan.customPath").ifEmpty { "Set adhan.customPath in config.json" }, "adhan.voice", listOf("makkah" to "Makkah", "madinah" to "Madinah", "sheikhzayed" to "Sheikh Zayed Mosque", "dubai" to "Dubai", "mishary" to "Mishary Alafasy", "custom" to "Custom"))
    slider("Volume", "", o.num("adhan.volume", 0.8) * 100, 0, 100, 5, { "$it%" }) { o.set("adhan.volume", it / 100.0) }
    flip("Pause other media during Adhan", "Pauses YouTube, Netflix etc. and brings YousufOS to the front", "adhan.muteMedia"); flip("Carry on watching after the Adhan", "The same video continues from where it paused", "adhan.resumeMedia")
    flip("Dua after the Adhan", "اللهم رب هذه الدعوة التامة… shown and read aloud when the Adhan ends", "adhan.dua")
    if (o.on("adhan.dua", true)) {
      val v = o.str("adhan.duaVoice").ifEmpty { "kareem" }; val own = pairs(o, "duaVoices").map { it.first as String to it.second }; val all = own + a.voices + ("off" to "Text only (no voice)")
      option("Dua voice", if (a.voices.isNotEmpty()) "Built-in voices, or this device's own Arabic voices" else "Built-in voices (this device has no Arabic voice of its own)", v, if (all.any { it.first == v }) all else own + (v to "Device voice (not found)") + all.drop(own.size)) { o.set("adhan.duaVoice", it) }
      pick("How long the dua stays", "After the voice has finished", "adhan.duaStay", listOf(5 to "5 seconds", 10 to "10 seconds", 20 to "20 seconds", 30 to "30 seconds", 60 to "1 minute", 120 to "2 minutes", 300 to "5 minutes", 0 to "Until someone presses OK"), 5)
      action("Hear the dua", "Plays it now with this voice", "i:play") { a.web("dua", if (v == "off") "kareem" else v) {} }
    }
    flip("Special Fajr Adhan", "Mishary Alafasy, maqam Hijaz, with “prayer is better than sleep”", "adhan.useFajrFile"); action("Test Adhan", "Shows the fullscreen notification now", "i:play") { a.web("action:testAdhan", null) {} }
    val mode = o.str("ramadan.mode").ifEmpty { "auto" }
    title("Ramadan · رمضان"); pick("Ramadan mode", when (mode) { "on" -> "On now, even outside Ramadan (to try it)"; "off" -> "Off"; else -> "Turns on by itself when Ramadan begins" }, "ramadan.mode", listOf("auto" to "Automatic", "on" to "On", "off" to "Off"), "auto")
    flip("Suhoor alarm", "A chime and a message on the TV (and your phones) before Fajr", "ramadan.suhoorAlarm"); if (o.on("ramadan.suhoorAlarm", true)) pick("Before Fajr", "", "ramadan.suhoorMinutes", minutes(listOf(15, 20, 30, 45, 60, 90)), 30)
    flip("Dua for breaking the fast at Maghrib", "", "ramadan.iftarDua"); flip("Laylat al-Qadr reminders", "On the odd nights of the last ten, after Isha", "ramadan.qadr"); flip("Suhoor and iftar on my phones", "Needs phone notifications (Settings → Phone & Remote)", "ramadan.notify")
    action("Preview the suhoor alarm", "", "i:bell-ring") { a.web("action:previewSuhoor", null) {} }; action("Preview the iftar screen", "", "i:moon") { a.web("action:previewIftar", null) {} }
    note(t("Ramadan mode adds suhoor and iftar times to Home, and Taraweeh and Qur'an khatm trackers to the Prayer page."))
  }
  private fun Rows.every(l: List<Int>): List<Pair<Any, String>> = l.map { it to if (it < 60) t("Every {n} min", "n" to it) else t("Every {n} hr", "n" to if (it % 60 == 0) "${it / 60}" else "${it / 60.0}") }
  private val DAYS = (0..6).toList()
  private fun Rows.day(d: Int, parts: String) = t.date(java.util.Calendar.getInstance().apply { clear(); set(2026, 0, 4 + d, 12, 0) }.time, parts)
  private fun Rows.clock(x: String): String { val (h, m) = x.split(":").map { it.toIntOrNull() ?: 0 }; return a.time(java.util.Calendar.getInstance().apply { clear(); set(2026, 0, 1, h, m) }.timeInMillis) }
  private fun Rows.reminders() {
    title("Reminders at a set time")
    for (n in o.arr("notes.list").objects()) { val d = n.optJSONArray("days")?.let { l -> List(l.length()) { l.getInt(it) } } ?: DAYS
      val days = if (n.optString("date").isNotEmpty()) t.date(java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).parse(n.optString("date"))!!, "EEEEdMMMM") else if (d.size == 7) t("Every day") else d.joinToString(", ") { day(it, "EEE") }.ifEmpty { t("No days") }
      action("${clock(n.optString("time"))} · ${t(n.optString("text"))}", if (n.opt("on") == false) "Off" else days, "i:pencil") { reminder(n.optString("id")) } }
    action("New reminder", "A big message with a sound, for medicine or anything else. The channel pauses until someone presses OK", "i:bell-plus") { val id = System.currentTimeMillis().toString(36); o.set("notes.list", JSONArray(o.arr("notes.list").objects() + JSONObject().put("id", id).put("text", o.list("noteTexts").getString(0)).put("time", "08:00").put("days", JSONArray(DAYS)).put("sound", true).put("on", true))); reminder(id) }.first = true
    title("Istighfar · أستغفر الله"); flip("Istighfar reminders", "A gentle reminder now and then to say Astaghfirullah", "reminders.istighfar", false); pick("How often", "", "reminders.istighfarEvery", every(listOf(5, 10, 15, 20, 30, 45, 60, 90, 120, 180)))
    flip("Quiet at night", "None from an hour after Isha until Fajr", "reminders.quietAtNight"); flip("Soft chime", "", "reminders.chime", false); action("Preview reminder", "", "i:play") { a.web("action:previewIstighfar", null) {} }
    title("Eid takbir · تكبيرات العيد"); flip("Eid takbir", "Eve of Eid al-Fitr until Dhuhr · Day of Arafah until Asr on 13 Dhul-Hijjah", "reminders.takbir", false); pick("How often", "", "reminders.takbirEvery", every(listOf(5, 10, 15, 20, 30, 45, 60, 120)))
    flip("Play takbir audio", "Sheikh Ali Mullah, Masjid al-Haram", "reminders.takbirSound"); action("Preview takbir", "", "i:play") { a.web("action:previewTakbir", null) {} }
    note(t("Istighfar and takbir reminders never interrupt an open app or the Adhan."))
  }
  private fun Rows.reminder(id: String) {
    fun me() = o.arr("notes.list").objects().firstOrNull { it.optString("id") == id } ?: JSONObject()
    fun change(f: JSONObject.() -> Unit) = o.set("notes.list", JSONArray(o.arr("notes.list").objects().map { if (it.optString("id") == id) JSONObject(it.toString()).apply(f) else it }))
    val two = { n: Int -> "%02d".format(java.util.Locale.US, n) }
    a.ask(RowSheet(t("Reminder")) {
      val n = me(); val texts = o.list("noteTexts").strings(); val own = n.optString("text").let { if (it in texts) "" else it }; val (h, m) = n.optString("time", "08:00").split(":").map { it.toIntOrNull() ?: 0 }
      option("Message", "", n.optString("text"), (texts + if (own.isEmpty()) emptyList() else listOf(own)).map { it to it }) { v -> change { put("text", v) } }.first = true
      action("Write your own message", own.ifEmpty { "In English or Arabic; you can also type it on the phone remote" }, "i:pencil") { typed(t("Message"), "", own) { v -> if (v.isNotBlank()) change { put("text", v.trim()) } } }
      option("Hour", "", h, (0..23).map { it to clock("$it:$m") }) { v -> change { put("time", "${two(v)}:${two(m)}") } }; option("Minutes", "", m, (0..11).map { it * 5 to two(it * 5) }) { v -> change { put("time", "${two(h)}:${two(v)}") } }
      toggle("Sound", "Rings again every minute until OK is pressed", n.opt("sound") != false) { v -> change { put("sound", v) } }; toggle("On", "", n.opt("on") != false) { v -> change { put("on", v) } }
      action("Show it now", "", "i:play") { a.close(); a.web("action:previewNote", n) {} }
      if (n.optString("date").isEmpty()) { title("Days"); val d = n.optJSONArray("days")?.let { l -> List(l.length()) { l.getInt(it) } } ?: DAYS; for (x in DAYS) toggle(day(x, "EEEE"), "", x in d) { v -> change { put("days", JSONArray((if (v) d + x else d - x).sorted())) } } }
      action("Delete this reminder", "", "i:trash-2", confirm = true, danger = true) { a.close(); o.set("notes.list", JSONArray(o.arr("notes.list").objects().filter { it.optString("id") != id })) }
    })
  }
  private fun Rows.location() {
    val c = Countries.find(o, o.str("location.country")); val ar = t.lang == "ar"; val cities = c.getJSONArray("cities").objects()
    fun go(x: JSONObject) { o.set("location", JSONObject(o.obj("location").toString()).put("city", x.getString("name")).put("lat", x.getDouble("lat")).put("lng", x.getDouble("lng")).put("label", "${x.getString("name")}, ${o.obj("location").optString("short").ifEmpty { Countries.name(Countries.find(o, o.str("location.country")), false) }}").apply { remove("short") }) }
    fun find() = a.web("action:detectLocation", null) { if (it is String) a.say(it) }
    title("Location")
    option("Mode", if (o.str("location.mode") == "auto") "Detected from your internet connection" else "Pick a country and city below", o.str("location.mode"), listOf("auto" to "Auto Detect", "manual" to "Manual")) { if (it == "auto") find() else o.set("location.mode", "manual") }.first = true
    if (o.str("location.mode") == "manual") {
      action("Country", Countries.name(c, ar), "i:globe") { a.ask(Countries("", null, { listOf(c.getString("code")) }) { x -> val f = x.getJSONArray("cities").getJSONObject(0); o.set("location.country", x.getString("code")); go(f); o.set("prayer.method", x.optString("method")); a.say(t("Location set to {place}. Prayer times use the {method} method.", "place" to "${f.getString("name")}, ${Countries.name(x, ar)}", "method" to t(pairs(o, "methods").firstOrNull { it.first == x.optString("method") }?.second ?: x.optString("method")))) }) }
      option("City", "", o.str("location.city"), cities.map { it.getString("name") to (if (ar) it.optString("ar") else "").ifEmpty { it.getString("name") } }) { v -> go(cities.first { it.getString("name") == v }) }
    } else action("Detect again", "Currently ${o.str("location.label")}", "i:locate-fixed") { find() }
    title("Wallpapers"); toggle("Wallpapers from your location", worldHint(), from() == "local") { from(if (it) "local" else "builtin") }
    note("${t("Coordinates")} %.4f, %.4f".format(java.util.Locale.US, o.num("location.lat"), o.num("location.lng")))
  }

  // -------------------------------------------------------------- sound and news
  private fun Rows.sound() {
    title("Ambient sound"); pick("Sound", if (o.str("ambient.sound").startsWith("quran")) "Streams from quranicaudio.com" else "Created live on the device, never repeats", "ambient.sound", pairs(o, "ambient")).first = true
    percent("Volume", "", "ambient.volume", 5, 100, 5); pick("Play on", "", "ambient.onlyHome", listOf(true to "Home & screensaver", false to "All YousufOS screens"))
    note(t("Ambient sound pauses for the Adhan, takbir, Live TV and apps."))
  }
  private fun Rows.news() {
    title("News ticker"); flip("Show news ticker on Home", "", "news.enabled").first = true
    for (f in o.arr("news.feeds").objects()) drawn { box("flex items-center justify-between px-[1.5rem] py-[0.8rem]") { text(f.optString("label"), "text-[1.15rem] font-semibold"); text(f.optString("name"), "arabic text-[1.15rem] text-ink-dim") } }
    note(t("Feeds can be changed in config.json under news.feeds."))
  }

  // --------------------------------------------------------------------- family
  private const val CARD = "mx-[1.5rem] my-[0.6rem] flex items-center gap-[2rem] rounded-[1.2rem] bg-white/5 p-[1.4rem]"
  private fun El.qr(text: String, size: Int) = box("h-[${size}rem] w-[${size}rem] shrink-0 rounded-[0.8rem] bg-white") { paint = { c, w, _ -> Qr.draw(c, text, w * 0.05f, w * 0.05f, w * 0.9f) } }
  private fun topic() = "yousufos-" + ByteArray(9).also { java.security.SecureRandom().nextBytes(it) }.joinToString("") { (it.toInt() and 255).toString(36).padStart(2, '0') }.take(14)
  private fun pin() = "%06d".format(java.util.Locale.US, java.security.SecureRandom().nextInt(1000000))
  private fun Rows.phone() {
    val on = o.on("admin.enabled"); val devices = o.arr("admin.devices").objects(); val info = a.panel; val address = info?.optJSONArray("addresses")?.optString(0)?.takeIf { it.isNotEmpty() }?.let { "http://$it:${info.optInt("port")}" }
    title("Admin panel"); toggle("Control YousufOS from your phone", "A remote, keyboard, apps, Live TV, recordings, settings and more, on any phone, tablet or computer on your Wi-Fi", on) { if (it && o.str("admin.pin").isEmpty()) o.set("admin.pin", pin()); o.set("admin.enabled", it); a.askPanel() }.first = true
    if (on) {
      drawn { box(CARD) { if (address != null) qr(address, 11)
        box("min-w-0") { text(t("On your phone, scan the code or open"), "text-[1rem] text-ink-faint"); text(address ?: t("(connecting to the network…)"), "tabular text-[1.6rem] font-bold", auto = true); text(t("PIN"), "mt-[0.8rem] text-[1rem] text-ink-faint"); box("flex") { text(o.str("admin.pin"), "tabular text-[2.4rem] font-bold tracking-[0.3em] text-accent").ltr = true }; text(t("Then Share → Add to Home Screen, and it opens like an app."), "mt-[0.4rem] text-[0.95rem] text-ink-faint") } } }
      action("New PIN", "Phones already paired stay paired", "i:key-round") { o.set("admin.pin", pin()) }
      if (devices.size > 1) for (d in devices) toggle(t("{name}: full control", "name" to d.optString("name")), "Off: this phone can watch, send files and use the remote, but not change the TV", d.optString("role") != "basic") { v -> o.set("admin.devices", JSONArray(devices.map { if (it === d) JSONObject(it.toString()).put("role", if (v) "full" else "basic") else it })) }
      for (d in devices) action(d.optString("name"), t("Paired {date} · OK to remove", "date" to t.date(Date(d.optLong("added")), "yMd")), "i:trash-2", confirm = true, danger = true) { o.set("admin.devices", JSONArray(devices.filter { it !== d })) }
    }
    val ntfy = "${o.str("notify.server").ifEmpty { "https://ntfy.sh" }.trimEnd('/')}/${o.str("notify.topic")}"; val call = o.on("help.call")
    title("Bug reports"); toggle("Report a bug", "A button anyone can press when something goes wrong: your phone gets the details", call) { if (it && o.str("notify.topic").isEmpty()) o.set("notify.topic", topic()); o.set("help.call", it) }
    if (call) {
      flip("Send the last 30 seconds of the screen", "Kept in memory and thrown away unless someone sends a report. Never other apps, and nothing while a PIN or password is typed", "help.clips")
      action("This TV's name", o.str("help.name").ifEmpty { "For example Living room: shown in the report" }, "i:pencil") { typed(t("This TV's name"), "", o.str("help.name")) { o.set("help.name", it.trim().take(40)) } }
      drawn { box(CARD) { if (o.str("notify.topic").isNotEmpty()) qr(ntfy, 9); box("min-w-0 text-[1.05rem] leading-relaxed text-ink-dim") { text(t("With ntfy (it can answer “seen”): install it on your phone, tap + and subscribe to")); text(o.str("notify.topic"), "my-[0.3rem] text-[1.5rem] font-bold text-accent", auto = true); text(t("Keep it private: anyone who knows it gets the messages. Tapping the notification tells the TV you saw it.")) } } }
      val bot = o.obj("help").optJSONObject("bot"); val hook = o.str("help.discord")
      action("Discord messages to you", if (bot?.optString("token").isNullOrEmpty()) "A message from your own bot, and your reply shows on the TV. Set it up from the phone panel, on its Settings tab" else t("On: {name} messages {who}. Press to turn it off", "name" to bot!!.optString("name"), "who" to bot.optString("userName").ifEmpty { "Discord" }), "i:message-circle", confirm = bot != null) { if (bot != null) o.set("help.bot", null) }
      action("Discord webhook", if (hook.isNotEmpty()) "On: reports also go to your Discord server. Press to turn it off" else "Easiest from your phone: turn on the admin panel above, then paste it on its Settings tab", "i:globe", confirm = hook.isNotEmpty()) { if (hook.isNotEmpty()) o.set("help.discord", "") }
      action("Report a bug now", "", "i:bug") { a.web("event:yos-report", null) {} }
      note(t("Put it on the home screen in Settings → Simple mode → The big buttons, or on a remote button in Settings → System → Remote buttons."))
    }
    title("Phone notifications"); toggle("Send notifications to phones", "The adhan and finished recordings, through the free ntfy app (iPhone and Android)", o.on("notify.enabled")) { if (it && o.str("notify.topic").isEmpty()) o.set("notify.topic", topic()); o.set("notify.enabled", it) }
    if (o.on("notify.enabled") && o.str("notify.topic").isNotEmpty()) {
      drawn { box(CARD) { qr(ntfy, 9); box("min-w-0 text-[1.05rem] leading-relaxed text-ink-dim") { text(t("1. Install “ntfy” from the App Store or Google Play.")); text(t("2. Tap + and subscribe to this topic:")); text(o.str("notify.topic"), "my-[0.3rem] text-[1.5rem] font-bold text-accent", auto = true); text(t("Or scan the code. Keep the topic private: anyone who knows it gets the notifications.")) } } }
      flip("When the adhan starts", "", "notify.adhan"); flip("When a recording finishes", "", "notify.recordings"); action("Send a test notification", "", "i:send") { a.web("ntfy", t("Test notification from your TV")) { a.say(t("Sent. It should arrive in a few seconds.")) } }
      action("New topic", "Phones will need to subscribe again", "i:refresh-cw", confirm = true) { o.set("notify.topic", topic()) }
    }
  }
  private fun Rows.kids() {
    val pin = o.str("kids.pin"); val accounts = o.arr("jellyfin.accounts").objects(); val allowed = o.arr("kids.apps").strings(); val limit = o.int("kids.limit", 120)
    val used = o.obj("kids.usage").let { if (it.optString("date") == java.text.SimpleDateFormat("EEE MMM dd yyyy", java.util.Locale.US).format(Date(a.clock))) it.optInt("minutes") else 0 }
    title("Kids profile"); note(t("A simpler YousufOS for children: only the apps and channels you allow, a daily time limit and a bedtime. Leaving it needs your PIN."))
    if (pin.isNotEmpty()) action("Switch to the Kids profile now", "Leave it from the sidebar with your PIN", "i:baby") { a.web("action:setKids", true) {} }.first = true
    action(if (pin.isEmpty()) "Set a parent PIN" else "Change the parent PIN", if (pin.isEmpty()) "Needed before the Kids profile can be used" else "", "i:key-round") { twice("New parent PIN", "4 digits") { o.set("kids.pin", it); a.say(t("Parent PIN saved")) } }.first = pin.isEmpty()
    title("What the kids can use"); flip("Live TV", "Kids channels and the Makkah and Madinah channels only", "kids.tv"); flip("Games", "", "kids.games"); flip("Qur'an", "", "kids.quran")
    pick("Jellyfin", if (accounts.isEmpty()) "Sign in to Jellyfin on this TV first" else "Sign in a child's Jellyfin account on this TV to choose it here", "kids.jellyfin", listOf<Pair<Any, String>>("" to "Not in the Kids profile") + accounts.map { it.optString("userId") to it.optString("userName") }, "")
    for (p in a.apps) if (!p.hidden && p.id != "jellyfin") toggle(p.name, "", p.id in allowed) { flipIn("kids.apps", p.id) }
    fun times(from: Int, to: Int) = (from..to step 30).map { "%02d:%02d".format(java.util.Locale.US, it / 60, it % 60) }.map { it to it }
    title("Time"); pick("Each day", if (limit > 0) t("{used} of {limit} minutes used today", "used" to used, "limit" to limit) else "", "kids.limit", listOf(0, 30, 45, 60, 90, 120, 180, 240).map { it to if (it > 0) t("{n} min", "n" to it) else "No limit" }, 120)
    pick("Bedtime", "", "kids.bedtime", listOf<Pair<Any, String>>("" to "None") + times(18 * 60, 23 * 60), "20:30"); if (o.str("kids.bedtime").isNotEmpty()) pick("Morning", "When bedtime ends", "kids.wake", times(5 * 60, 9 * 60), "06:30")
  }
  /** A new PIN, typed twice. */
  private fun Rows.twice(title: String, hint: String, ok: (String) -> Unit) { a.ask(PinPad(t(title), t(hint)) { x -> a.close(); a.ask(PinPad(t("Type it again"), t(hint)) { y -> if (x != y) false else { a.close(); ok(x); true } }); true }) }
  private fun Rows.cameras() {
    val list = o.arr("cameras.list").objects(); val base = o.obj("appUrls").optString("homeassistant").ifEmpty { o.list("apps").objects().firstOrNull { it.optString("id") == "homeassistant" }?.optString("url") ?: "" }; val key = o.str("cameras.doorbell.key")
    fun add(ha: Boolean) = typed(t("Camera name"), t("e.g. Front door"), "") { name -> a.ask(Typing(t(if (ha) "Home Assistant camera" else "Camera address"), t(if (ha) "The entity, e.g. camera.front_door" else "rtsp://user:password@192.168.1.40:554/stream1, or an http(s) address"), if (ha) "camera." else "rtsp://") { x -> if (x.isNotBlank()) { val id = java.util.UUID.randomUUID().toString().take(8); o.set("cameras.list", JSONArray(o.arr("cameras.list").objects() + JSONObject().put("id", id).put("name", name.trim().ifEmpty { t("Camera") }).put(if (ha) "entity" else "url", x.trim()))); if (o.str("cameras.doorbell.camera").isEmpty()) o.set("cameras.doorbell.camera", id) } }) }
    title("Cameras"); note(t("Cameras show on the Cameras page and pop up when the doorbell rings. Any camera with a stream address works (RTSP, HLS, MJPEG), and so does any camera in Home Assistant."))
    for (c in list) action(c.optString("name"), "${c.optString("entity").ifEmpty { c.optString("url") }} · ${t("OK to remove")}", "i:trash-2", confirm = true, danger = true) { o.set("cameras.list", JSONArray(list.filter { it !== c })) }
    action("Add a camera", "With its stream address", "i:plus") { add(false) }.first = true; action("Add a Home Assistant camera", t("From {address}", "address" to base), "i:plus") { add(true) }
    action("Home Assistant access token", if (o.str("cameras.haToken").isEmpty()) "Home Assistant → your profile → Security → Long-lived access tokens" else "Saved. OK to replace it.", "i:key-round") { typed(t("Home Assistant access token"), "", "", secret = true) { o.set("cameras.haToken", it.trim()) } }
    title("Doorbell"); flip("Show the doorbell camera when it rings", "A small window with the camera, a chime and a message on your phones", "cameras.doorbell.enabled")
    pick("Doorbell camera", "", "cameras.doorbell.camera", listOf<Pair<Any, String>>("" to "None") + list.map { it.optString("id") to it.optString("name") }, ""); pick("Window stays for", "", "cameras.doorbell.seconds", listOf(20, 30, 45, 60, 90, 120).map { it to t("{n} sec", "n" to it) }, 45); flip("Doorbell chime on the TV", "", "cameras.doorbell.chime")
    val ent = o.str("cameras.doorbell.entity"); action("Ring from Home Assistant", if (ent.isEmpty()) "The doorbell's button or ring entity, e.g. binary_sensor.doorbell_ring" else t("Watching {entity}", "entity" to ent), "i:bell-ring") { typed(t("Doorbell ring entity"), "binary_sensor.… or event.…", ent) { o.set("cameras.doorbell.entity", it.trim()) } }
    if (key.isNotEmpty()) note(if (o.on("admin.enabled")) t("Or ring it from anything on your network (a Home Assistant automation, a script): {address}", "address" to (a.panel?.optJSONArray("addresses")?.optString(0)?.let { "http://$it:${a.panel!!.optInt("port")}/api/doorbell?key=$key" } ?: "…")) else t("To ring it from other devices too, turn on the admin panel (Settings → Phone & Remote)."))
    action("Test the doorbell", "", "i:bell-ring") { a.web("action:ringDoorbell", null) {} }
  }

  // ---------------------------------------------------------------- this device
  private fun Rows.updates() {
    val can = try { JSONObject(a.tv.installStatus()) } catch (_: Exception) { JSONObject() }; val token = o.str("updates.token")
    drawn(t("Updates")) { ap -> button("set:${t("Updates")}", "focus-row mb-[0.8rem] flex w-full items-center gap-[1.6rem] rounded-[1.4rem] bg-ink/8 px-[1.8rem] py-[1.5rem] text-start", { ap.web("event:yos-updates", null) {} }) { first = true
      box("flex h-[4.4rem] w-[4.4rem] shrink-0 items-center justify-center rounded-full bg-accent text-on-accent") { icon(if (ap.fresh) "i:download" else "i:refresh-cw", "h-[2.2rem] w-[2.2rem]") }
      box("min-w-0 flex-1") { text(t(if (ap.fresh) "A new version is here" else "Updates and what's new"), "text-[1.6rem] font-bold"); text(t("This TV has {version}", "version" to ap.version), "dim-on-focus mt-[0.2rem] text-[1.1rem] text-ink-dim") }
      icon(if (Look.rtl) "i:chevron-left" else "i:chevron-right", "h-[1.8rem] w-[1.8rem] shrink-0 opacity-60")
    } }
    flip("Check every day", "", "updates.auto"); flip("Install updates automatically", "Off: it asks first. On: new versions install by themselves when nobody has used the TV for ten minutes", "updates.byItself", false)
    action("Can this TV update YousufOS?", if (!can.optBoolean("allowed")) "No: “Install unknown apps” is off for YousufOS. Press to fix it" else if (can.optBoolean("silent")) "Yes, by itself" else "Yes, after you press “Update” on Android's screen (this Android version always asks)", "i:shield-check") { if (!can.optBoolean("allowed")) a.web("updatehelp", "permission") {} }
    action("GitHub repository", o.str("updates.repo").ifEmpty { "NotNyxel/YousufOS" }, "i:pencil") { typed(t("GitHub repository"), t("For example: yousuf/yousufos"), o.str("updates.repo")) { v -> o.set("updates.repo", Regex("^([\\w.-]+/[\\w.-]+)").find(v.trim().replace(Regex("^(https?://)?(www\\.)?github\\.com/", RegexOption.IGNORE_CASE), "").removeSuffix(".git"))?.value ?: "") } }
    action("GitHub token", if (token.isEmpty()) "Not needed for a public repository. For a private one: a fine-grained token with read access to its contents" else t("Saved ({tail})", "tail" to "…${token.takeLast(4)}"), "i:key-round") { typed(t("GitHub token"), t("Typing is easier from the phone remote (Admin panel → Remote → Keyboard)."), "", secret = true) { o.set("updates.token", it.replace(Regex("[\\s\"'`]"), "")) } }
  }
  private val ACTIONS = listOf("default" to "Its usual function", "simple" to "Simple mode on / off", "subs-simple" to "Subtitles, hold for Simple mode", "board" to "Family board", "call" to "Report a bug", "livetv" to "Live TV", "layout" to "Next layout", "apps" to "Apps", "home" to "Home", "search" to "Search", "prayer" to "Prayer", "quran" to "Qur'an", "news" to "News", "games" to "Games", "cameras" to "Cameras", "kids" to "Kids profile", "sleep" to "Sleep timer", "settings" to "YousufOS settings", "tvsettings" to "TV settings", "remove" to "Forget this button")
  private var learning = "idle"
  private fun Rows.remote(action: String = "default") {
    val keys = o.obj("remote.keys"); val everywhere = a.tv.keyServiceOn()
    fun put(id: String, f: JSONObject.() -> Unit) { val all = JSONObject(o.obj("remote.keys").toString()); all.put(id, (all.optJSONObject(id) ?: JSONObject()).apply(f)); o.set("remote.keys", all) }
    title("Remote buttons")
    action("Set up a button", when (learning) { "waiting" -> "Press the button on the remote now…"; "fixed" -> "The arrows, OK, numbers and volume always keep their job. Press another button now…"; "none" -> "Nothing arrived: the TV keeps that button for itself, so YousufOS can't change it."; else -> "Press this, then the button on the remote, then choose what it opens" }, "i:keyboard") {
      learning = "waiting"; a.hears["remote-learn"] = { b -> learning = "idle"; a.hears.remove("remote-learn"); a.hears.remove("remote-learn-fixed"); a.later("learn", 0) {}; val had = keys.optJSONObject(b.optString("id"))?.optString("action"); put(b.optString("id")) { put("name", b.optString("name")); put("action", if (action != "default") action else had ?: "default") } }
      a.hears["remote-learn-fixed"] = { learning = "fixed"; a.again() }; a.tv.learnKey(true); a.again(); a.later("learn", 10000) { a.tv.learnKey(false); a.hears.remove("remote-learn"); a.hears.remove("remote-learn-fixed"); learning = "none"; a.again() }
    }
    action("Work in every app", if (everywhere) "On: your buttons also work inside YouTube, Netflix and other apps. Press to turn it off" else "Off: press to turn it on. Needed for the Google Assistant button", "i:shield-check") { if (everywhere) a.tv.keyServiceDisable() else if (!a.tv.keyServiceEnable()) { a.say(t("Turn on “YousufOS remote buttons” in the list that opened, then come back")); a.tv.openSettings("accessibility") }; a.later("keys", 3000) { a.again() } }
    for (id in keys.keys()) { val k = keys.optJSONObject(id) ?: continue; val now = k.optString("action"); if (action == "default" || now == action || now == "remove") option(t("Button: {name}", "name" to k.optString("name")), if (now == "remove") "Forgotten when you leave Settings" else "", now, ACTIONS) { v -> put(id) { put("action", v) } } }
    action("Button tester", "See what each button on the remote sends", "i:radar") { a.ask(Tester(a)) }
    action("Reset all buttons", "Every button back to normal. From anywhere in YousufOS: hold Back for 8 seconds", "i:rotate-ccw", confirm = true) { o.set("remote.keys", JSONObject()) }
  }
  /** Shows what arrives for every button pressed. */
  private class Tester(a: App) : Sheet() {
    private val seen = ArrayList<JSONObject>()
    init { a.tv.testKeys(true); a.hears["remote-seen"] = { seen.add(0, it); if (seen.size > 7) seen.removeAt(7); a.again() } }
    private fun stop(a: App) { a.tv.testKeys(false); a.hears.remove("remote-seen") }
    override fun back(a: App): Boolean { stop(a); return false }
    override fun build(e: El, a: App) = with(e) { val t = a.t
      box("fixed inset-0 z-[70] flex items-center justify-center bg-black/65") { modal = true
        box("glass-strong w-[56rem] rounded-[1.8rem] p-[1.6rem] shadow-2xl") {
          text(t("Button tester"), "px-[0.6rem] text-[1.7rem] font-bold"); text(t("Press any button on the remote: it shows here. Back closes this."), "px-[0.6rem] pt-[0.2rem] text-[1.05rem] text-ink-dim")
          box("mt-[1rem] min-h-[24rem]") {
            if (seen.isEmpty()) text(t("Nothing yet. If a button never shows here, the TV keeps it for itself."), "px-[0.6rem] pt-[1rem] text-[1.3rem] text-ink-dim")
            for ((i, k) in seen.withIndex()) box("flex items-baseline gap-[1.2rem] rounded-[1rem] px-[1rem] py-[0.6rem] ${if (i == 0) "bg-accent/20" else "opacity-70"}") { text(k.optString("name"), "min-w-0 flex-1 truncate text-[1.5rem] font-bold", auto = true); text("code ${k.optInt("code")} · scan ${k.optInt("scan")} · ${k.optString("via")} · ${k.optString("device").ifEmpty { "no device" }}", "tabular shrink-0 text-[1.1rem] text-ink-dim").ltr = true }
          }
          box("flex pt-[0.8rem]") { button("tester:close", "focus-row rounded-full bg-ink/10 px-[1.6rem] py-[0.7rem] text-[1.15rem] font-semibold", { stop(a); a.close() }) { text(t("Close")) } }
        }
      }
    }.let {}
  }
  private fun Rows.system() {
    val i = try { JSONObject(a.tv.info()) } catch (_: Exception) { JSONObject() }; val r = try { JSONObject(a.tv.remote()) } catch (_: Exception) { JSONObject() }; val open = o.str("startup.open").ifEmpty { "home" }
    title("Startup"); pick("When the TV turns on, open", if (open == "home") "YousufOS as usual" else "Straight to TV, like an ordinary receiver", "startup.open", listOf<Pair<Any, String>>("home" to "Home screen", "last" to "The last channel", "fav" to "My channels") + o.arr("iptv.custom").objects().map { "my:${it.optString("id")}" to it.optString("name") } + cats().filter { it.first != "other" }, "home").first = true
    title("Android TV"); val soon = { a.later("info", 1500) { a.again() } }
    action("Display over other apps", if (i.optBoolean("overlay")) "On: YousufOS comes to the front for the Adhan, and cameras can show over other apps" else "Off: turn it on so the Adhan can interrupt Netflix, YouTube and other apps", "i:layers") { a.tv.openSettings("overlay"); soon() }
    action("Install updates", if (i.optBoolean("installs")) "Allowed: YousufOS can install its own updates" else "Not allowed yet: needed to install YousufOS updates", "i:download") { a.tv.openSettings("installs"); soon() }
    action("TV settings", "Network, picture, sound, inputs and the rest of the TV's own settings", "i:monitor-cog") { a.tv.openSettings("") }; action("YousufOS app info", "Storage, permissions and notifications for YousufOS", "i:app-window") { a.tv.openSettings("apps") }
    drawn { box("flex items-start gap-[1.2rem] px-[1.5rem] py-[0.6rem] text-[1.05rem] leading-relaxed text-ink-dim") { icon("i:tv", "mt-[0.2rem] h-[1.8rem] w-[1.8rem] shrink-0 text-accent"); box("min-w-0 flex-1") {
      text(listOfNotNull(t("OK select · Back back · Home: back to YousufOS"), t("Hold OK: favourite / more options"), if (r.optBoolean("channel")) t("P▲ P▼: next page, or a screenful of channels in Live TV") else null, if (r.optBoolean("numbers")) t("Number keys: straight to a channel") else null, if (r.optBoolean("menu") || r.optBoolean("info")) t("Menu or Info: sidebar") else null, if (r.optBoolean("media")) t("Play/Pause: small window on a channel") else null).joinToString(" · "))
      if (r.optBoolean("color")) text(t("Coloured buttons: red Live TV · green Qur'an · yellow Prayer · blue Apps")); text(t("In the video player: ◀ ▶ −10 s / +10 s · OK pause · ▲ ▼ change channel (Live TV) · Back close")); if (r.optString("name").isNotEmpty()) text(t("Remote: {name}", "name" to r.optString("name")), "text-ink-faint")
    } }; text(listOf(i.optString("model"), if (i.optString("release").isEmpty()) "" else "Android ${i.optString("release")}").filter { it.isNotEmpty() }.joinToString(" · "), "px-[1.5rem] text-[0.95rem] text-ink-faint") }
    remote()
    title("Backup"); action("Save a backup", "To a USB drive if one is plugged in, otherwise your home folder (YousufOS-Backups)", "i:save") { a.web("backup", null) { a.say(it.toString()) } }
    action("Restore a backup", if (a.backups == null) "Shows backups on this TV and USB drives" else t("{n} found. Choose one below.", "n" to a.backups!!.length()), "i:upload") { a.web("invoke:backup_list", null) { a.backups = it as? JSONArray ?: JSONArray(); a.again() } }
    for (b in a.backups?.objects() ?: emptyList()) action(b.optString("name"), t("{where} · {date} · OK twice to restore", "where" to b.optString("where"), "date" to t.date(Date(b.optLong("modified") * 1000), "yMMMd")), "i:upload", confirm = true) { a.web("restore", b.optString("path")) { a.say(it.toString()) } }
    note(t("Backups can also be downloaded to a phone and restored from it: admin panel → Settings."))
    title("Settings lock"); toggle("Lock the settings", "Optional: asks for a PIN, so nobody changes things by accident", o.on("lock.on")) { if (it) twice("Choose a PIN", "4 numbers") { p -> o.set("lock.pin", p); o.set("lock.on", true) } else o.set("lock.on", false) }
    if (o.on("lock.on")) { flip("Also to leave Simple mode", "", "lock.simple", false); action("Change the PIN", "", "i:key-round") { twice("Choose a PIN", "4 numbers") { o.set("lock.pin", it) } } }
    note(t("Forgot it? A paired phone shows the PIN on its Settings tab."))
    title("Speed"); action("Speed test", "Takes half a minute: the TV walks through its pages by itself. The results go along with bug reports", "i:gauge") { a.web("event:yos-speed", null) {} }
    title("Setup"); action("Run the setup again", "Language, city, permissions, channels and Simple mode, step by step", "i:rotate-ccw") { o.set("setup.done", false) }
    title("Power"); action("Reload YousufOS", "", "i:rotate-ccw") { a.web("reload", null) {} }
    note("YousufOS ${a.version} · ${t("Android TV")}")
  }
  private fun Rows.experimental() {
    note(t("New things that are still being tried out. They come in the small updates (3.7.1, 3.7.2…); if one misbehaves, switch it off here."))
    toggle("Falcon Mode", "The TV draws every screen itself, in Kotlin (Android's own language), instead of the web engine: much quicker with the remote.", o.obj("experimental").opt("falcon") == true || o.obj("experimental").opt("nest") == true) { o.set("experimental.nest", null); o.set("iptv.native", null); o.set("experimental.falcon", it) }.first = true
    note("${t("Nothing in it needs the web engine any more.")} ${t("YousufOS starts again when you switch it.")}")
    note(t("Everything looks the same. If something doesn't, switch it off to compare, and tell us with a bug report."))
  }
}
