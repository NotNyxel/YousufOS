package com.nyxel.yousufos.nest

import org.json.JSONObject
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** The Kids profile: which pages and apps there are, and the parent's PIN to leave it. */
object Kids {
  fun on(o: Store) = o.on("kids.active")
  /** Its pages; null: all of them (it's off). */
  fun pages(o: Store): List<String>? = if (!on(o)) null else listOf("home", "livetv", "apps", "games", "prayer", "quran").filter { when (it) { "livetv" -> o.on("kids.tv", true); "games", "quran" -> o.on("kids.$it", true); else -> true } }
  fun apps(o: Store, l: List<AppInfo>): List<AppInfo> { if (!on(o)) return l; val may = o.arr("kids.apps").strings().toSet(); return l.filter { it.id in may || it.id == "jellyfin" && account(o) != null } }
  /** The Jellyfin profile that's theirs. */
  fun account(o: Store): JSONObject? { val id = o.str("kids.jellyfin"); return if (id.isEmpty()) null else o.arr("jellyfin.accounts").objects().firstOrNull { it.optString("userId") == id } }
  fun leave(a: App) = a.ask(PinPad(a.t("Parent PIN"), a.t("Back to the full YousufOS")) { pin -> (pin == a.o.str("kids.pin")).also { if (it) { a.close(); a.o.set("kids.active", false); a.o.set("simple.active", false); a.say(a.t("Kids profile is off")) } } })
}

/** Simple mode: the time, the next prayer and a few big buttons. Nothing to get lost in. */
object SimpleHome {
  fun on(o: Store) = o.on("simple.active") && !Kids.on(o)
  val TILES = listOf("tv:news", "app:youtube", "tv:quran")
  private val COLORS = mapOf("help" to 0xff1f7a3d, "news" to 0xff1f4e8c, "quran" to 0xff1d6b4f, "fav" to 0xff8c2f45, "all" to 0xff3b3f8f, "kids" to 0xffa15a17, "sports" to 0xff2c6e2f, "movies" to 0xff6b2a7a, "series" to 0xff7a3b2a, "egypt" to 0xff8a6a1c, "prayer" to 0xff1d6b4f)
  private class Tile(val id: String, val kind: String, val what: String, val label: String, val app: AppInfo? = null)
  private fun tile(a: App, id: String): Tile? {
    val kind = id.substringBefore(':'); val v = id.substringAfter(':', ""); val t = a.t
    return when (kind) {
      "tv" -> if (v.startsWith("my:")) a.o.arr("iptv.custom").objects().firstOrNull { it.optString("id") == v.substring(3) }?.let { Tile(id, kind, v, it.optString("name")) } else Tile(id, kind, v, t(label(a, v)))
      "help" -> Tile(id, kind, "help", t("Report a bug")); "page" -> Tile(id, kind, v, t(if (v == "quran") "Read the Qur'an" else "Prayer times"))
      "app" -> a.apps.firstOrNull { it.id == v }?.let { Tile(id, kind, "", t(it.name), it) }; else -> null
    }
  }
  fun label(a: App, cat: String): String = when (cat) { "news" -> "News"; "all" -> "All channels"; "fav" -> "My channels"; "quran" -> "Qur'an channels"; else -> a.o.list("satCategories").let { l -> (0 until l.length()).map { l.getJSONArray(it) }.firstOrNull { it.getString(0) == cat }?.getString(1) } ?: cat }
  fun label0(cat: String) = if (cat == "quran") "Qur'an channels" else cat
  /** What's typed on the remote's number keys, and the button that's being opened. */
  var digits = ""; var busy = ""
  private fun press(a: App, x: Tile) {
    if (busy.isNotEmpty()) return
    when (x.kind) {
      "app" -> a.launch(x.app!!); "page" -> a.go(x.what, ""); "help" -> a.web("report", null) {}
      else -> { busy = x.id; a.again(); a.later("simple", 15000) { busy = ""; a.again() }
        a.category(x.what) { bad -> busy = ""; a.again(); if (bad.isNotEmpty()) a.say(bad) } }
    }
  }
  fun digit(a: App, n: Char) { digits = (digits + n).takeLast(4); a.again(); a.later("digits", 1600) { val q = digits; digits = ""; a.again(); if (q.isNotEmpty() && !a.number(q)) a.say(a.t("There's no channel {n}", "n" to q)) } }
  private fun leave(a: App) {
    fun off() { a.o.set("simple.active", false); a.say(a.t("Simple mode is off")); a.go("home", "") }
    if (a.o.on("lock.on") && a.o.str("lock.pin").isNotEmpty() && a.o.on("lock.simple")) a.ask(PinPad(a.t("Settings PIN"), a.t("To leave Simple mode")) { p -> (p == a.o.str("lock.pin")).also { if (it) { a.close(); off() } } }) else off()
  }

  fun build(e: El, a: App) = with(Shell) { with(e) {
    val o = a.o; val t = a.t; val l = (o.get("simple.tiles") as? org.json.JSONArray)?.strings().let { it ?: listOf("tv:news", "app:youtube", "tv:quran") }.mapNotNull { tile(a, it) }
    val rows = l.size > 3; val across = if (l.size == 4) 2 else 3; val lines = (l.size + across - 1) / across; val wide = if (rows) 27f else 32f; val high = if (rows) 12f else 17f
    // Whatever the number of buttons and the size of things, all of it stays on the screen.
    val need = (if (rows) 6f + 2.2f * 2 else 19f + 3.2f * 2) + lines * (high + 6.2f) + (lines - 1).coerceAtLeast(0) * 1.6f + 2.8f
    val k = minOf(1f, Look.high / Look.rem * 0.95f / need, Look.wide / Look.rem * 0.97f / (minOf(across, l.size) * (wide + 2.4f))); fun r(x: Float) = "${x * k}rem"
    if (Look.light) with(GuideHome) { wash() }
    box("flex h-full flex-col items-center justify-center gap-[${r(if (rows) 2.2f else 3.2f)}]") {
      val c = a.cal; val h = c.get(Calendar.HOUR_OF_DAY); val h24 = o.on("clock24"); val g = Shade(0f, 0.15f * Look.rem, 1.2f * Look.rem, 0f, Look.heroShade)
      val clock = "${if (h24) "%02d".format(Locale.US, h) else "${if (h % 12 == 0) 12 else h % 12}"}:${"%02d".format(Locale.US, c.get(Calendar.MINUTE))}"; val half = t(if (h >= 12) "PM" else "AM"); val date = t.date(Date(a.clock), "EEEEdMMMMyyyy")
      fun El.next(m: String) = box("$m flex items-center gap-[${r(0.6f)}] rounded-full bg-black/45 px-[${r(1.8f)}] py-[${r(0.7f)}] text-[${r(1.7f)}] font-semibold text-white") { text(t(Times.EN[a.times.next])); text(a.time(a.times.nextAt), "text-accent") }
      if (rows) box("flex items-center gap-[${r(2.6f)}]") {
        box("flex items-center gap-[${r(2f)}]") {
          box("flex items-baseline") { text(clock, "tabular leading-none tracking-[-0.04em] text-ink text-[${r(5.6f)}]").also { it.glow = g; it.wish = o.int("clockWeight", 200) }; if (!h24) text(half, "ms-[${r(0.6f)}] font-medium tracking-wide text-ink-dim text-[${r(1.5f)}]").glow = g }
          box("flex flex-col gap-[${r(0.25f)}]") { text(date, "font-medium leading-tight text-ink text-[${r(1.6f)}]").glow = g; text(Bits.hijri(a), "font-semibold leading-tight text-accent text-[${r(1.3f)}]").glow = g }
        }
        next("")
      } else box("relative flex flex-col items-center text-center") {
        box("absolute -inset-x-[14rem] -inset-y-[6rem] -z-10") { back = Grad(0f, intArrayOf(Look.glow, Look.fade(Look.glow, 0f)), floatArrayOf(0f, 1f), oval = true) }
        box("flex items-start") { text(clock, "tabular leading-[0.9] tracking-[-0.04em] text-ink text-[${r(8f)}]").also { it.glow = g; it.wish = o.int("clockWeight", 200) }; if (!h24) text(half, "ms-[0.8rem] mt-[${r(1.1f)}] font-medium tracking-wide text-ink-dim text-[${r(1.5f)}]").glow = g }
        text(date, "mt-[${r(1.4f)}] font-medium text-ink text-[${r(1.5f)}]").glow = g
        text(Bits.hijri(a), "mt-[${r(0.55f)}] font-semibold text-accent text-[${r(1.25f)}]").glow = g
        box("mt-[${r(0.6f)}] flex items-center gap-[0.4rem] text-ink-dim text-[${r(1f)}]") { icon("i:map-pin", "h-[1.1rem] w-[1.1rem]").share = 2f; text(o.str("location.label").split(", ").joinToString(if (t.rtl) "، " else ", ") { t(it) }).glow = g }
        next("mt-[${r(1f)}]")
      }
      box("flex flex-col items-center gap-[${r(if (rows) 1.6f else 2.4f)}]") { for ((n, part) in l.chunked(across).withIndex()) box("flex justify-center gap-[${r(2.4f)}]") { for ((i, x) in part.withIndex()) { val key = "big:${n * across + i}"
        button(key, "flex w-[${r(wide)}] flex-col items-center gap-[${r(1.1f)}] rounded-[2.2rem] p-[0.7rem] text-white focus:z-10 focus:scale-[1.06]", { press(a, x) }) { first = n == 0 && i == 0
          box("flex h-[${r(high)}] w-full items-center justify-center overflow-hidden rounded-[1.8rem] shadow-2xl ring-1 ring-white/20 group-focus:ring-[0.45rem] group-focus:ring-white") { litBy = key
            back = if (x.app != null) GuideHome.paintOf(x.app.bg) else (COLORS[x.what] ?: 0xff2b4a63).toInt(); val size = "h-[${r(6.5f)}] w-[${r(6.5f)}]"
            if (busy == x.id) icon("i:loader-circle", size) else if (x.app != null) face(x.app)
            else icon(when (x.what) { "help" -> "i:bug"; "news" -> "i:newspaper"; "fav" -> "i:heart"; "prayer" -> "i:mosque"; "quran" -> if (x.kind == "page") "i:book-open-text" else "i:mosque"; else -> "i:tv" }, size).share = 1.6f
          }
          text(x.label, "max-w-full truncate rounded-full bg-black/50 px-[${r(1.8f)}] py-[${r(0.4f)}] text-[${r(2.3f)}] font-bold leading-tight group-focus:bg-white group-focus:text-black").litBy = key
        }
      } } }
      button("full", "focus-row rounded-full bg-black/35 px-[${r(1.4f)}] py-[${r(0.5f)}] text-[${r(1.05f)}] text-white/70", { a.say(t("Hold OK to open the full menu")) }) { hold = { leave(a) }; text(t("Full menu (hold OK)")) }
    }
    if (digits.isNotEmpty()) text(digits, "tabular fixed end-[3rem] top-[3rem] z-[70] rounded-[1.4rem] bg-black/80 px-[2.4rem] py-[1rem] text-[4.5rem] font-bold text-accent")
  } }.let {}
}
