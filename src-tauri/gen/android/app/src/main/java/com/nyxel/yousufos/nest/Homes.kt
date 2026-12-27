package com.nyxel.yousufos.nest

import java.util.Calendar
import java.util.Date

/** The layouts: which menu each has, and whether its pages need room for one at the side. */
object Layouts {
  fun bar(o: Store) = if (SimpleHome.on(o)) "none" else if (Kids.on(o) && o.str("layout") == "calm") "side" else when (o.str("layout")) { "cinema", "discover" -> "top"; "calm" -> "none"; else -> "side" }
  /** Pages are written for the rail at the side: with a menu on top, or none, the room it needed goes back to them. */
  fun fit(names: String, bar: String) = if (bar == "side") names else names.replace("ps-[9rem]", "ps-[5rem]").let { if (bar == "top") it.replace("pt-[3.5rem]", "pt-[1.2rem]").replace("pt-[4rem]", "pt-[1.2rem]") else it }
}

/** The menu along the top (Cinema, Discover). Passing over a page shows it; Down or OK goes into it. */
object TopNav {
  private val MAIN = listOf("home" to "Home", "livetv" to "Live TV", "apps" to "Apps", "games" to "Games", "prayer" to "Prayer", "quran" to "Qur'an", "cameras" to "Cameras", "news" to "News")
  fun build(e: El, a: App) = with(e) {
    val tabs = a.o.str("layout") == "discover"; val t = a.t
    box("fixed inset-x-0 top-0 z-30 flex h-[6.4rem] items-center ${if (tabs) "justify-start gap-[1.6rem]" else "justify-between"} ps-[5rem] pe-[4rem]") {
      box("flex ${if (tabs) "" else "w-[14rem]"} items-center gap-[0.8rem] text-accent") {
        icon("i:logo", "h-[2.2rem] w-[2.2rem]")
        if (a.sleep.isNotEmpty()) text(a.sleep, "truncate text-[1rem] text-ink-dim")
      }
      box("flex items-center gap-[0.2rem] ${if (tabs) "" else "glass rounded-full p-[0.35rem]"}") {
        val may = Kids.pages(a.o); if (may == null) item(a, "search", "", "i:search", tabs)
        for ((id, label) in MAIN) if (may == null || id in may) item(a, id, t(label), "", tabs)
        item(a, "sleep", "", "i:moon-star", tabs); if (may != null) item(a, "exitkids", "", "i:lock", tabs) else item(a, "settings", "", "i:settings", tabs)
      }
      text(a.time(a.clock), "tabular w-[14rem] text-end text-[1.6rem] font-semibold text-ink ${if (tabs) "ms-auto" else ""}")
    }
  }
  private fun El.item(a: App, id: String, label: String, icon: String, tabs: Boolean) {
    val here = Shell.here(a, id)
    button("menu:$id", "focus-row relative flex h-[3rem] shrink-0 items-center justify-center whitespace-nowrap rounded-full text-[1.25rem] font-semibold ${if (icon.isEmpty()) "px-[1.4rem]" else "w-[3rem]"} ${if (here && tabs) "text-ink" else if (here) "bg-ink/18 text-ink" else "text-ink-dim"}", { a.go(id, "") }) {
      bar = true; first = here
      if (here && tabs && a.menuAt != id) box("absolute inset-x-0 bottom-0 h-[0.18rem] bg-accent")
      if (icon.isEmpty()) text(label) else icon(icon, "h-[1.4rem] w-[1.4rem]")
    }
  }
}

/** Pieces the home screens share. */
object Bits {
  fun apps(a: App) = a.apps.filter { !it.hidden }.let { l -> l.filter { it.pinned } + l.filter { !it.pinned } }
  fun day(a: App) = a.t.date(Date(a.clock), "EEEEMMMMd")
  fun hijri(a: App) = Hijri.of(a.cal, a.o.int("prayer.hijriOffset")).name(a.t.lang in setOf("ar", "ur", "fa"))
  fun ayah(a: App): org.json.JSONObject { val l = a.o.list("ayat"); val c = a.cal; return l.getJSONObject((c.get(Calendar.DAY_OF_YEAR) * 7 + c.get(Calendar.YEAR)) % l.length()) }
  /** An app in a layout's own shape. */
  fun El.app(a: App, p: AppInfo, names: String, start: Boolean = false, f: El.() -> Unit = {}) = with(Shell) { button("app:${p.id}", names, { a.launch(p) }) { first = start; back = GuideHome.paintOf(p.bg); face(p); f() } }
  /** A channel's logo, or its name: that does it better than an icon. */
  fun El.logo(c: Channel, names: String) { if (c.logo.isNotEmpty()) picture(c.logo, names) else text(c.name, "line-clamp-2 px-[1.2rem] text-center text-[1.6rem] font-extrabold leading-tight opacity-85") }
  /** A titled row that scrolls sideways; the page scrolls to show all of it. */
  fun El.row(a: App, title: String, id: String, f: El.() -> Unit) = box {
    row = true; line = id
    text(a.t(title), "mb-[0.5rem] text-[1.45rem] font-bold text-ink")
    box("-mx-[1.2rem] flex gap-[1.3rem] overflow-x-auto px-[1.2rem] py-[1.1rem]") { key = "row:$id"; f() }
  }
  /** What the family should know now; OK opens the board. */
  fun El.family(a: App, names: String, card: String, most: Int = 3) {
    if (a.family.isEmpty()) return
    box("flex flex-col gap-[0.7rem] $names") { row = true; line = "family"
      for (x in a.family.take(most)) button("family:${x.id}", "glass-strong ring-out flex items-center gap-[1rem] rounded-[1.2rem] px-[1.2rem] py-[0.8rem] text-start text-ink focus:z-10 focus:scale-[1.04] $card", { a.go("board", "") }) {
        icon(when (x.kind) { "match" -> "i:trophy"; "birthday" -> "i:cake"; "shopping" -> "i:shopping-cart"; else -> "i:sticky-note" }, "h-[1.8rem] w-[1.8rem] shrink-0 text-accent").share = 1.8f
        box("min-w-0 flex-1") { text(x.title, "truncate text-[1.25rem] font-bold leading-snug"); if (x.sub.isNotEmpty()) text(x.sub, "truncate text-[1.02rem] text-ink-dim") }
      }
    }
  }
  fun El.mubarak(a: App, names: String) { if (a.eid.isNotEmpty()) box("flex") { if (align == 2) box("flex-1"); text(a.t("${a.eid} Mubarak"), "w-fit rounded-full bg-accent font-bold text-on-accent $names") } }
  /** The next of suhoor and iftar, with how long until then. */
  fun El.ramadan(a: App, names: String) {
    val r = a.ramadan ?: return; val t = a.t
    button("ramadan", "glass rounded-[1.5rem] px-[1.6rem] py-[1.1rem] text-start shadow-2xl focus:scale-[1.03] focus:ring-[0.2rem] focus:ring-ink $names", { a.go("prayer", "") }) {
      box("flex items-center justify-between text-[0.85rem] font-semibold uppercase tracking-[0.16em] text-accent") {
        box("flex items-center gap-[0.5rem]") { icon("i:moon", "h-[1rem] w-[1rem]"); text(t("Ramadan · day {n}", "n" to r.day)) }
        text("رمضان كريم", "arabic text-[1rem] tracking-normal")
      }
      text(t(if (r.fasting) "Iftar in" else "Suhoor ends in"), "mt-[0.5rem] text-[1.05rem] text-ink-dim")
      text(Times.left((if (r.fasting) r.iftar else r.suhoor) - a.clock, t), "tabular text-[2.2rem] font-semibold leading-tight")
      box("mt-[0.5rem] flex gap-[1.4rem] text-[1rem] text-ink-dim") {
        for ((i, l, at) in listOf(Triple("i:sunrise", "Suhoor", r.suhoor), Triple("i:sunset", "Iftar", r.iftar))) box("flex items-center gap-[0.4rem]") { icon(i, "h-[1.05rem] w-[1.05rem]"); text("${t(l)} ${a.time(at)}") }
      }
      if (r.odd) text(t("Tonight may be Laylat al-Qadr (night {n})", "n" to r.night), "mt-[0.5rem] text-[0.95rem] font-semibold text-accent")
      if (r.preview) text(t("Preview: Ramadan mode is switched on in Settings"), "mt-[0.4rem] text-[0.85rem] text-ink-faint")
    }
  }
}

/** Everything the screens need about Ramadan right now; null outside it. */
class Ramadan(val preview: Boolean, val year: Int, val day: Int, val fasting: Boolean, val iftar: Long, val suhoor: Long, val night: Int) {
  val odd get() = night >= 21 && night % 2 == 1
  companion object {
    fun now(a: App): Ramadan? {
      val mode = a.o.str("ramadan.mode"); if (mode == "off") return null
      val h = Hijri.of(a.cal, a.o.int("prayer.hijriOffset")); val real = h.month == 9
      if (!real && mode != "on") return null
      val day = if (real) h.day else 1; val n = a.times; val early = a.clock < n.today[0]; val late = a.clock >= n.today[4]
      return Ramadan(!real, if (!real && h.month > 9) h.year + 1 else h.year, day, !early && !late, n.today[4], if (early) n.today[0] else n.tomorrow[0], if (late) day + 1 else if (early) day else 0)
    }
    fun eid(a: App): String { val h = Hijri.of(a.cal, a.o.int("prayer.hijriOffset")); return if (h.month == 10 && h.day <= 3) "Eid al-Fitr" else if (h.month == 12 && h.day in 10..13) "Eid al-Adha" else "" }
  }
}

/** One picture, few words: a slide at the top, the apps in a dock, and rows below. */
object CinemaHome {
  private class Slide(val id: String, val kicker: String, val title: String, val text: String, val button: String, val act: () -> Unit, val long: Boolean = false, val quran: Boolean = false, val play: Boolean = false, val p: Program? = null)
  private fun slides(a: App): List<Slide> {
    val t = a.t; val out = ArrayList<Slide>()
    a.channels.firstOrNull()?.let { c -> val p = a.programs[c.tuner]?.takeIf { it.now.isNotEmpty() }; out.add(Slide("tv", t("Keep watching"), p?.now ?: c.name, if (p != null) c.name else "", "Watch", { a.play(c) }, play = true, p = p)) }
    val n = a.times
    out.add(Slide("prayer", t(if (a.ramadan != null) "Ramadan" else "Next prayer"), "${t(Times.EN[n.next])} · ${a.time(n.nextAt)}", t("{time} remaining", "time" to Times.left(n.nextAt - a.clock, t)), "Prayer times", { a.go("prayer", "") }))
    val q = Bits.ayah(a); val ar = t.lang == "ar"
    out.add(Slide("ayah", "${t("Ayah of the day")} · ${q.getString(if (ar) "surahAr" else "surah")}", q.getString("ar"), if (ar) "" else q.getString("en"), "Read the Qur'an", { a.go("quran", "") }, long = true, quran = true))
    if (a.o.on("news.enabled", true)) a.headlines().firstOrNull()?.let { (from, title) -> out.add(Slide("news", "${t("News")} · $from", title, "", "All the news", { a.go("news", "") }, long = true)) }
    return out
  }
  fun build(e: El, a: App) = with(Shell) { with(GuideHome) { with(Bits) { with(e) {
    val o = a.o; val t = a.t; val all = apps(a); val dock = all.take(7); val rest = all.drop(7); val rem = Look.rem
    if (Look.light) wash()
    box("fixed inset-0 -z-10") { key = "fade:shade"; gone = if (a.slid("cinema") > 60 * Look.px) 1f else 0.001f; back = Look.fade(Look.canvas, 0.78f) }
    box("h-full overflow-y-auto ps-[5rem] pe-[4rem]") { key = "cinema"
      box("flex h-[${minOf(35f, Look.high / rem - 21.5f)}rem] items-end gap-[3rem] pt-[1rem]") { top = true; line = "top"
        val l = slides(a); a.slides = l.size; val i = Math.floorMod(a.slide, l.size); val s = l[i]
        box("flex min-w-0 flex-1 flex-col items-start justify-end") {
          box("max-w-[62rem]") { key = "fade:slide-${s.id}"
            text(s.kicker, "text-[1.15rem] font-bold uppercase tracking-[0.16em] text-accent")
            text(s.title, "line-clamp-2 text-ink ${if (s.quran) "mushaf mt-[-0.44rem] pt-[2.08rem] leading-[1.7]" else "mt-[0.6rem] font-bold leading-[1.15] tracking-tight"} ${if (s.long) "text-[2.6rem]" else "text-[4.4rem]"}").glow = Shade(0f, 0.2f * rem, 1.6f * rem, 0f, Look.heroShade)
            if (s.text.isNotEmpty()) text(s.text, "mt-[0.6rem] line-clamp-2 text-[1.45rem] text-ink-dim")
            if (s.p != null) bar(s.p, "mt-[1rem] w-[24rem]")
          }
          box("mt-[1.5rem] flex items-center gap-[1.6rem]") {
            button("slide", "focus-row flex items-center gap-[0.7rem] rounded-full bg-ink/20 px-[2rem] py-[0.8rem] text-[1.35rem] font-bold", s.act) {
              onKey = { way -> if (way % 2 == 0) { a.slide += (if (way == 2) 1 else -1) * if (Look.rtl) -1 else 1; a.slideAt = System.currentTimeMillis(); a.again(); true } else false }
              if (s.play) icon("i:play", "h-[1.3rem] w-[1.3rem] fill-current")
              text(t(s.button))
            }
            box("flex gap-[0.45rem]") { for (k in l.indices) box("h-[0.5rem] rounded-full ${if (k == i) "w-[1.7rem] bg-ink" else "w-[0.5rem] bg-ink/35"}") }
          }
        }
        box("shrink-0 pb-[0.4rem] text-end") {
          val g = Shade(0f, 0.15f * rem, 1.2f * rem, 0f, Look.heroShade)
          mubarak(a, "mb-[0.8rem] px-[1.2rem] py-[0.4rem] text-[1.05rem]")
          text(day(a), "text-[1.45rem] font-semibold text-ink").glow = g
          text(hijri(a), "mb-[0.3rem] mt-[0.1rem] text-[1.2rem] font-semibold text-accent").glow = g
          if (o.on("showWeather", true)) a.weather?.let { w -> box("flex justify-end") { weather(a, w) } }
          family(a, "mt-[1.4rem] items-end", "w-[24rem]")
        }
      }
      // (With only a few apps the tiles keep their size, or one alone would fill the screen.)
      box("glass mt-[2.4rem] grid grid-flow-col gap-[1.2rem] rounded-[2rem] p-[1.4rem] ${if (dock.size < 5) "w-[${dock.size * 20}%]" else ""}") { top = true; line = "dock"
        for ((i, p) in dock.withIndex()) app(a, p, "relative flex aspect-video items-center justify-center overflow-hidden rounded-[1.25rem] shadow-lg focus:z-10 focus:scale-[1.12] focus:shadow-[0_1.6rem_3rem_rgb(0_0_0/0.55)] focus:ring-[0.2rem] focus:ring-white", i == 0)
      }
      box("space-y-[1.4rem] pb-[6rem] pt-[2.2rem]") {
        if (a.channels.isNotEmpty()) row(a, "My channels", "tv") { for ((i, c) in a.channels.withIndex()) {
          val p = a.programs[c.tuner]
          button("ch$i", "w-[19rem] shrink-0 text-start focus:z-10 focus:scale-[1.07]", { a.play(c) }) {
            box("flex h-[10.7rem] items-center justify-center rounded-[1.25rem] group-focus:ring-[0.2rem] group-focus:ring-white ${if (c.light) "bg-white/90 text-black" else ""}") { if (!c.light) back = Look.fade(Look.mix(Look.canvas, Look.ink, 10f / 82), 0.82f); logo(c, "max-h-[6rem] max-w-[70%]") }
            text(c.name, "mt-[0.7rem] truncate text-[1.2rem] font-semibold")
            text(p?.now ?: "", "h-[1.4rem] truncate text-[1rem] text-ink-dim")
            bar(p, "mt-[0.35rem]")
          }
        } }
        with(Cinema) { continueRow(a, true) }
        if (rest.isNotEmpty()) row(a, "More apps", "more") { for (p in rest) box("w-[14.5rem] shrink-0") {
          app(a, p, "relative flex aspect-video w-full items-center justify-center overflow-hidden rounded-[1.1rem] focus:z-10 focus:scale-[1.1] focus:ring-[0.2rem] focus:ring-white")
          text(p.name, "mt-[0.8rem] truncate text-center text-[1.05rem] font-semibold text-ink-dim group-focus:text-ink").litBy = "app:${p.id}"
        } }
      }
    }
  } } } }
}

/** Rows of things to watch; the top of the screen tells about whatever has the highlight. */
object DiscoverHome {
  private const val CARD = "relative flex shrink-0 items-center justify-center overflow-hidden rounded-[1rem] ring-out focus:z-10 focus:scale-[1.05]"
  private class About(val kicker: String, val title: String, val text: String, val p: Program? = null, val long: Boolean = false)
  private fun about(a: App): About {
    val t = a.t; val at = a.about; val n = a.times
    if (at.startsWith("app:")) a.apps.firstOrNull { "app:${it.id}" == at }?.let { return About(t("App"), it.name, if (it.desc.isNotEmpty()) t(it.desc) else t("Press OK to open it")) }
    if (at.startsWith("ch")) a.channels.getOrNull(at.drop(2).toIntOrNull() ?: -1)?.let { c ->
      val p = a.programs[c.tuner]?.takeIf { it.now.isNotEmpty() } ?: return About(t(if (c.tuner > 0) "Satellite" else "Live TV"), c.name, t("Press OK to watch"))
      return About("${t("On now")} · ${if (c.number.isNotEmpty()) "${c.number} " else ""}${c.name}", p.now, "${a.time(p.start)} – ${a.time(p.end)}${if (p.next.isNotEmpty()) " · ${t("Next")}: ${p.next}" else ""}", p)
    }
    if (at.startsWith("pr")) at.drop(2).toIntOrNull()?.let { i -> val x = if (i == n.next) n.nextAt else n.today[i]; return About(t(if (a.ramadan != null) "Ramadan" else "Prayer times"), "${t(Times.EN[i])} · ${a.time(x)}", if (x > a.clock) t("{time} remaining", "time" to Times.left(x - a.clock, t)) else t("Earlier today")) }
    if (at.startsWith("story")) a.stories().getOrNull(at.drop(5).toIntOrNull() ?: -1)?.let { (from, s) -> return About("${t("News")} · $from", s.title, a.time(s.at), long = true) }
    return About(if (a.eid.isNotEmpty()) t("${a.eid} Mubarak") else t("Next prayer"), "${t(Times.EN[n.next])} · ${a.time(n.nextAt)}", t("{time} remaining", "time" to Times.left(n.nextAt - a.clock, t)))
  }
  fun build(e: El, a: App) = with(Shell) { with(GuideHome) { with(Bits) { with(e) {
    val o = a.o; val t = a.t; val c = Look.canvas; val d = about(a)
    box("flex h-full flex-col") {
      if (Look.light) wash()
      box("fixed inset-0 -z-10") {
        back = Grad(0f, intArrayOf(c, c, Look.fade(c, 0.7f), Look.fade(c, 0f)), floatArrayOf(0f, 0.34f, 0.54f, 0.78f))
        box("absolute inset-0") { back = Grad(if (Look.rtl) 270f else 90f, intArrayOf(Look.fade(c, 0.88f), Look.fade(c, 0.45f), Look.fade(c, 0f)), floatArrayOf(0f, 0.36f, 0.62f)) }
      }
      box("flex h-[21rem] shrink-0 items-end justify-between gap-[3rem] ps-[5rem] pe-[4rem] pb-[1.6rem]") {
        box("min-w-0 max-w-[66rem]") {
          text(d.kicker, "truncate text-[1.2rem] font-semibold text-accent")
          text(d.title, "mt-[0.5rem] line-clamp-2 font-bold leading-[1.15] tracking-tight ${if (d.long) "text-[2.5rem]" else "text-[3.9rem]"}")
          text(d.text, "mt-[0.7rem] line-clamp-2 min-h-[1.9rem] text-[1.35rem] text-ink-dim")
          bar(d.p, "mt-[0.9rem] w-[26rem]")
        }
        box("shrink-0 self-start pt-[1.4rem] text-end") {
          text(day(a), "text-[1.35rem] font-semibold"); text(hijri(a), "mb-[0.3rem] text-[1.15rem] font-semibold text-accent")
          if (o.on("showWeather", true)) a.weather?.let { w -> box("flex justify-end") { weather(a, w) } }
        }
      }
      box("min-h-0 flex-1 space-y-[0.9rem] overflow-y-auto ps-[5rem] pe-[4rem] pb-[32rem]") { key = "discover"; snap = true
        row(a, "Your apps", "apps") { for ((i, p) in apps(a).withIndex()) app(a, p, "$CARD h-[7.6rem] w-[13.5rem]", i == 0) }
        if (a.family.isNotEmpty()) box("flex gap-[1.3rem] py-[0.6rem]") { row = true; line = "family"; for (x in a.family.take(3)) button("family:${x.id}", "glass-strong ring-out flex w-[27rem] items-center gap-[1rem] rounded-[1.2rem] px-[1.2rem] py-[0.8rem] text-start text-ink focus:z-10 focus:scale-[1.04]", { a.go("board", "") }) { box("min-w-0 flex-1") { text(x.title, "truncate text-[1.25rem] font-bold leading-snug"); if (x.sub.isNotEmpty()) text(x.sub, "truncate text-[1.02rem] text-ink-dim") } } }
        if (a.channels.isNotEmpty()) row(a, "On now", "tv") { for ((i, ch) in a.channels.withIndex()) {
          val p = a.programs[ch.tuner]; val now = p?.now ?: ""
          button("ch$i", "$CARD h-[11.2rem] w-[19.8rem] flex-col ${if (ch.light) "bg-white/90 text-black" else ""}", { a.play(ch) }) {
            if (!ch.light) back = Look.mix(Look.canvas, Look.ink, 0.16f)
            box("flex min-h-0 w-full flex-1 items-center justify-center") { logo(ch, "max-h-[5rem] max-w-[60%]") }
            if (now.isNotEmpty() || ch.logo.isNotEmpty()) box("w-full bg-black/45 px-[0.9rem] py-[0.5rem] text-start text-white") { text(now.ifEmpty { ch.name }, "truncate text-[1.05rem] font-semibold"); bar(p, "mt-[0.35rem]") }
          }
        } }
        with(Cinema) { continueRow(a, true) }
        row(a, "Prayer times", "prayer") { for (i in listOf(0, 2, 3, 4, 5)) {
          val n = a.times; val next = i == n.next; val at = if (next) n.nextAt else n.today[i]
          button("pr$i", "$CARD h-[8.4rem] flex-1 flex-col gap-[0.3rem] ${if (next) "bg-accent text-on-accent" else "glass"}", { a.go("prayer", "") }) {
            text(t(Times.EN[i]), "text-[1.3rem] font-semibold"); text(a.time(at), "tabular text-[1.9rem] font-bold ${if (at < a.clock && !next) "opacity-50" else ""}")
          }
        } }
        val stories = if (o.on("news.enabled", true)) a.stories().take(10) else emptyList()
        if (stories.isNotEmpty()) row(a, "News", "news") { for ((i, s) in stories.withIndex()) button("story$i", "$CARD glass h-[11.2rem] w-[23rem] flex-col items-start justify-between p-[1.2rem] text-start", { a.go("news", "") }) {
          text(s.second.title, "line-clamp-3 w-full text-[1.2rem] font-semibold leading-snug"); text(s.first, "text-[1rem] text-accent")
        } }
      }
    }
  } } } }
}

/** Everything at once, on tiles that keep themselves up to date. */
object MosaicHome {
  private fun El.tile(id: String, at: IntArray, icon: String, label: String, names: String, act: () -> Unit, start: Boolean = false, paint: Any? = null, f: El.() -> Unit) =
    button(id, "ring-out relative flex min-w-0 flex-col overflow-hidden rounded-[1.4rem] p-[1.5rem] text-start focus:z-10 focus:scale-[1.025] $names", act) {
      area = at; first = start; back = paint
      box("flex items-center gap-[0.6rem] text-[1.05rem] font-bold uppercase tracking-[0.12em] opacity-85") { icon(icon, "h-[1.4rem] w-[1.4rem]").share = 2f; text(label) }
      f()
    }
  fun build(e: El, a: App) = with(Shell) { with(GuideHome) { with(Bits) { with(e) {
    val o = a.o; val t = a.t; val c = a.channels.firstOrNull(); val p = c?.let { a.programs[it.tuner] }?.takeIf { it.now.isNotEmpty() }; val n = a.times; val q = ayah(a); val ar = t.lang == "ar"
    box("h-full pb-[2.6rem] ps-[9rem] pe-[3.5rem] pt-[2.6rem]") {
      if (Look.light) wash()
      box("grid h-full grid-cols-12 grid-rows-7 gap-[1.2rem]") {
        tile("ch0", intArrayOf(1, 1, 4, 6), "i:tv", t(if (c != null) "Keep watching" else "Live TV"), "text-white", { if (c != null) a.play(c) else a.go("livetv", "") }, true, Grad(140f, intArrayOf(0xff1f4e8c.toInt(), 0xff142c54.toInt()), floatArrayOf(0f, 1f))) {
          box("mt-auto w-full") {
            text(p?.now ?: c?.name ?: t("Live TV"), "line-clamp-2 text-[2.7rem] font-bold leading-[1.2]")
            box("mt-[0.4rem] flex items-center gap-[0.7rem] text-[1.3rem] opacity-80") { icon("i:play", "h-[1.2rem] w-[1.2rem] fill-current"); text(if (p != null) c.name else t("Watch")) }
            bar(p, "mt-[1rem]")
          }
        }
        box("glass-strong flex flex-col justify-center rounded-[1.4rem] px-[1.8rem]") { area = intArrayOf(1, 6, 3, 10)
          text(a.time(a.clock), "tabular text-[5rem] leading-none tracking-[-0.03em]").wish = o.int("clockWeight", 200)
          box("mt-[0.7rem] flex items-end justify-between gap-[1rem]") {
            box("min-w-0") { text(day(a), "truncate text-[1.25rem] font-semibold"); text(if (a.eid.isNotEmpty()) t("${a.eid} Mubarak") else hijri(a), "truncate text-[1.1rem] font-semibold text-accent") }
            if (o.on("showWeather", true)) a.weather?.let { weather(a, it) }
          }
        }
        tile("prayer", intArrayOf(1, 10, 3, 13), "i:mosque", t(if (a.ramadan != null) "Ramadan" else "Next prayer"), "bg-accent text-on-accent", { a.go("prayer", "") }) {
          box("mt-auto w-full") {
            box("flex items-baseline justify-between text-[2.2rem] font-bold leading-tight") { text(t(Times.EN[n.next])); text(a.time(n.nextAt), "tabular text-[1.7rem]") }
            box("mt-[0.6rem] h-[0.3rem] overflow-hidden rounded-full bg-current/25") { box("h-full bg-current w-[${n.progress * 100}%]") }
            text(t("{time} remaining", "time" to Times.left(n.nextAt - a.clock, t)), "mt-[0.5rem] text-[1.1rem] font-medium opacity-80")
          }
        }
        tile("ayah", intArrayOf(3, 6, 6, 13), "i:book-open-text", "${t("Ayah of the day")} · ${q.getString(if (ar) "surahAr" else "surah")} ${q.getString("ref")}", "text-white", { a.go("quran", "") }, paint = Grad(140f, intArrayOf(0xff1d6b4f.toInt(), 0xff0f3a2c.toInt()), floatArrayOf(0f, 1f))) {
          box("flex min-h-0 w-full flex-1 flex-col justify-center") {
            text(q.getString("ar"), "mushaf -mt-[1.89rem] line-clamp-3 pt-[1.89rem] text-start text-[2.1rem] leading-[1.85]")
            if (!ar) text(q.getString("en"), "mt-[0.5rem] line-clamp-2 text-[1.15rem] opacity-80").ltr = true
          }
        }
        if (a.family.isNotEmpty()) tile("family", intArrayOf(4, 1, 6, 6), "i:users", t("Family board"), "glass-strong text-ink", { a.go("board", "") }) {
          box("mt-auto w-full space-y-[0.3rem]") { for ((i, x) in a.family.take(3).withIndex()) text(x.title + if (x.sub.isNotEmpty() && x.kind != "shopping") " · ${x.sub}" else "", "truncate font-semibold ${if (i > 0) "text-[1.2rem] text-ink-dim" else "text-[1.7rem]"}") }
        } else {
          val l = if (o.on("news.enabled", true)) a.headlines() else emptyList(); val s = if (l.isEmpty()) null else l[(a.clock / 60000 % l.size).toInt()]
          tile("news", intArrayOf(4, 1, 6, 6), "i:newspaper", if (s != null) "${t("News")} · ${s.first}" else t("News"), "glass-strong text-ink", { a.go("news", "") }) { text(s?.second ?: t("All the news"), "mt-auto line-clamp-2 w-full text-[1.7rem] font-semibold leading-snug") }
        }
        for ((i, x) in apps(a).take(6).withIndex()) box("min-w-0") { area = intArrayOf(6, 1 + i * 2, 8, 3 + i * 2); app(a, x, "ring-out relative flex h-full w-full items-center justify-center overflow-hidden rounded-[1.4rem] focus:z-10 focus:scale-[1.04]") }
      }
    }
  } } } }
}

/** The picture, the time, and a short list of words. No menu: this is it. */
object CalmHome {
  fun build(e: El, a: App) = with(Shell) { with(GuideHome) { with(Bits) { with(e) {
    val o = a.o; val t = a.t; val c = a.channels.firstOrNull(); val g = Shade(0f, 0.1f * Look.rem, 1.4f * Look.rem, 0f, Look.heroShade)
    box("flex h-full items-end justify-between px-[6rem] pb-[5rem] pt-[4rem]") {
      box("fixed inset-0 -z-10") { back = if (Look.light) Look.fade(Look.canvas, 0.72f) else Grad(0f, intArrayOf(Look.fade(Look.canvas, 0.74f), Look.fade(Look.canvas, 0.18f)), floatArrayOf(0f, 0.7f)) }
      box("flex flex-col items-start") {
        fun El.word(id: String, label: String, act: () -> Unit, sub: String = "", start: Boolean = false) = button(id, "flex w-[46rem] items-baseline gap-[1rem] py-[0.35rem] text-start text-[2.1rem] font-medium text-ink/55 focus:font-bold focus:text-ink focus:scale-[1.12]", act) {
          first = start; pivot = if (Look.rtl) 1f else 0f
          text(label, "truncate").glow = g; if (sub.isNotEmpty()) text(sub, "truncate text-[1.2rem] font-medium text-accent").glow = g
        }
        box("flex flex-col items-start") { line = "words"
          if (c != null) word("ch0", c.name, { a.play(c) }, a.programs[c.tuner]?.now?.ifEmpty { null } ?: t("Keep watching"), true)
          word("livetv", t("Live TV"), { a.go("livetv", "") }, start = c == null)
          for (p in apps(a).take(5)) word("app:${p.id}", p.name, { a.launch(p) })
          if (a.family.isNotEmpty()) word("family", t("Family board"), { a.go("board", "") }, a.family[0].title)
          word("quran", t("Qur'an"), { a.go("quran", "") }); word("prayer", t("Prayer"), { a.go("prayer", "") })
        }
        box("mt-[1.6rem] flex gap-[2.2rem]") { line = "more"
          for ((id, l) in listOf("search" to "Search", "apps" to "Apps", "games" to "Games", "news" to "News", "cameras" to "Cameras", "settings" to "Settings", "sleep" to "Sleep timer")) button("go:$id", "text-[1.35rem] font-medium text-ink/60 focus:font-bold focus:text-ink focus:scale-[1.12]", { a.go(id, "") }) { pivot = if (Look.rtl) 1f else 0f; text(t(l), "whitespace-nowrap").glow = g }
        }
      }
      box("shrink-0 text-end") {
        if (a.eid.isNotEmpty()) text(t("${a.eid} Mubarak"), "mb-[1rem] text-[1.6rem] font-bold text-accent").glow = g
        text(a.time(a.clock).replace(Regex("\\s?(AM|PM|ص|م)$", RegexOption.IGNORE_CASE), ""), "tabular text-[12rem] leading-[0.95] tracking-[-0.04em]").also { it.glow = g; it.wish = o.int("clockWeight", 200) }
        text(day(a), "mt-[1rem] text-[1.6rem] font-medium").glow = g
        text(hijri(a), "mt-[0.2rem] text-[1.3rem] font-semibold text-accent").glow = g
        box("mb-[0.6rem] mt-[1rem] flex justify-end gap-[0.4rem] text-[1.4rem] font-medium") { val n = a.times; text("${t(Times.EN[n.next])} ${a.time(n.nextAt)}").glow = g; text("· ${t("in {time}", "time" to Times.left(n.nextAt - a.clock, t))}", "text-ink-dim").glow = g }
        if (o.on("showWeather", true)) a.weather?.let { w -> box("flex justify-end") { weather(a, w) } }
      }
    }
  } } } }
}
