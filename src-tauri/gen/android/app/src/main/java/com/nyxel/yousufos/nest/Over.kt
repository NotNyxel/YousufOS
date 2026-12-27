package com.nyxel.yousufos.nest

import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.Date

/** A window over the page, with a title. */
fun El.window(width: String, title: String, hint: String = "", f: El.() -> Unit) = box("fixed inset-0 z-[70] flex items-center justify-center bg-black/65") { modal = true
  box("glass-strong flex max-h-[88vh] w-[$width] flex-col rounded-[1.8rem] p-[1.6rem] shadow-2xl") { if (title.isNotEmpty()) text(title, "px-[0.6rem] text-[1.7rem] font-bold"); if (hint.isNotEmpty()) text(hint, "px-[0.6rem] pt-[0.2rem] text-[1.05rem] text-ink-dim"); f() }
}

/** When the TV should go to sleep, and what that means. */
class SleepMenu : Sheet() {
  override fun build(e: El, a: App) = with(e) { val t = a.t; val s = a.state; val end = s.optBoolean("sleepEnd"); val until = s.optLong("sleepUntil"); val now = if (end) "end" else if (until > 0) "" else "off"; val then = a.o.str("sleepAction").ifEmpty { "screen" }
    box("fixed inset-0 z-[70] flex items-center justify-center bg-black/60") { modal = true
      box("glass-strong w-[44rem] rounded-[1.8rem] p-[1.8rem] shadow-2xl") {
        box("flex items-center gap-[0.8rem] text-[1.6rem] font-bold") { icon("i:moon", "h-[1.6rem] w-[1.6rem] text-accent"); text(t("Sleep timer")) }
        box("mt-[1.2rem] grid grid-cols-3 gap-[0.7rem]") {
          val l = listOf<Pair<Any, String>>("off" to t("Off")) + listOf(15, 30, 45, 60, 90, 120).map { it to t("In {n} min", "n" to it) } + if (s.optBoolean("canEnd") || a.recite.active) listOf("end" to t("At the end of what's playing")) else emptyList()
          for ((i, x) in l.withIndex()) button("sleep:${x.first}", "focus-row flex items-center justify-center rounded-[1rem] px-[1rem] py-[0.9rem] text-[1.1rem] font-semibold ${if (x.first == now) "bg-accent text-on-accent" else "bg-current/10"} ${if (x.first == "end") "col-span-2" else ""}", { a.close(); a.web("sleep", x.first) {} }) { first = if (now.isEmpty()) i == 2 else x.first == now; text(x.second) }
        }
        text(t("Then"), "mt-[1.4rem] text-[0.95rem] font-semibold uppercase tracking-[0.16em] text-ink-faint")
        box("mt-[0.5rem] flex flex-col gap-[0.4rem]") { for ((id, l) in listOf("screen" to "Stop and turn off the screen", "stop" to "Just stop playing")) button("then:$id", "focus-row flex items-center justify-between rounded-[1rem] px-[1.2rem] py-[0.75rem] text-start text-[1.1rem] font-semibold", { a.o.set("sleepAction", id) }) { text(t(l)); if (then == id) icon("i:check", "h-[1.3rem] w-[1.3rem] text-accent") } }
      }
    }
  }.let {}
}

/** The last minute before it sleeps. */
class SleepSoon(val until: Long) : Sheet() {
  override fun back(a: App): Boolean { a.web("sleep", "off") {}; return false }
  override fun build(e: El, a: App) = with(e) { val t = a.t; val n = maxOf(0, Math.round((until - System.currentTimeMillis()) / 1000.0)).toInt()
    box("fixed inset-x-0 bottom-[3rem] z-[75] flex justify-center") { modal = true
      box("glass-strong flex items-center gap-[1.4rem] rounded-[1.6rem] px-[2rem] py-[1.2rem] shadow-2xl") {
        icon("i:moon", "h-[1.8rem] w-[1.8rem] text-accent"); text(t("Going to sleep in {n} s", "n" to n), "text-[1.3rem] font-semibold")
        button("soon:more", "focus-row rounded-full bg-accent px-[1.4rem] py-[0.7rem] text-[1.1rem] font-semibold text-on-accent", { a.close(); a.web("sleep", 15) {} }) { first = true; text(t("15 more minutes")) }
        button("soon:off", "focus-row rounded-full bg-current/10 px-[1.4rem] py-[0.7rem] text-[1.1rem] font-semibold", { a.close(); a.web("sleep", "off") {} }) { text(t("Cancel")) }
      }
    }
    a.later("soon", 1000) { a.again() }
  }.let {}
}

/** The family board: notes, the shopping, birthdays and matches. Written on the phones; here things are ticked off and taken down. */
class Board : Sheet() {
  private fun change(a: App, k: String, l: List<JSONObject>) { val b = JSONObject(a.o.obj("board").toString()); b.put(k, JSONArray(l)); a.o.set("board", b) }
  companion object {
  class Day(val name: String, val at: Calendar, val left: Int)
  /** Soonest first. 29 February is kept on 28 February in ordinary years. */
  fun days(l: List<JSONObject>, now: Long): List<Day> { val mid = Calendar.getInstance().apply { timeInMillis = now; for (f in listOf(Calendar.HOUR_OF_DAY, Calendar.MINUTE, Calendar.SECOND, Calendar.MILLISECOND)) set(f, 0) }
    fun on(b: JSONObject, y: Int) = Calendar.getInstance().apply { clear(); val m = b.optInt("month"); var d = b.optInt("day"); if (m == 2 && d == 29 && !java.util.GregorianCalendar().isLeapYear(y)) d = 28; set(y, m - 1, d) }
    return l.map { b -> var c = on(b, mid.get(Calendar.YEAR)); if (c.before(mid)) c = on(b, mid.get(Calendar.YEAR) + 1); Day(b.optString("name"), c, Math.round((c.timeInMillis - mid.timeInMillis) / 86400e3).toInt()) }.sortedBy { it.left } }
  }
  override fun build(e: El, a: App) = with(e) { val t = a.t; val b = a.o.obj("board"); fun list(k: String) = b.optJSONArray(k)?.objects() ?: emptyList()
    val notes = list("notes"); val buy = list("shopping"); val born = days(list("birthdays"), a.clock).take(5); val matches = a.state.optJSONArray("matches")?.objects() ?: emptyList()
    val row = "focus-row flex w-full min-w-0 items-center gap-[1rem] rounded-[1rem] px-[0.8rem] py-[0.65rem] text-start"
    fun El.head(icon: String, l: String) = box("mb-[0.6rem] flex items-center gap-[0.8rem] px-[0.8rem]") { icon(icon, "h-[1.7rem] w-[1.7rem] text-accent").share = 1.8f; text(t(l), "text-[1.5rem] font-bold") }
    fun El.none(l: String) = text(t(l), "px-[0.8rem] text-[1.15rem] text-ink-dim")
    window("112rem", t("Family board"), t("Anyone can add to it from their phone: the Family tab of the phone panel")) {
      box("mt-[1rem] min-h-0 flex-1 overflow-y-auto px-[0.2rem] py-[0.2rem]") { key = "board"
        box("grid grid-cols-2 gap-x-[3rem] gap-y-[2rem] pb-[0.6rem]") {
          box("flex min-w-0 flex-col") { head("i:sticky-note", "Notes"); if (notes.isEmpty()) none("No notes")
            for (n in notes.reversed().take(6)) { val id = n.optString("id"); button("note:$id", row, { change(a, "notes", notes.filter { it.optString("id") != id }) }) { box("min-w-0 flex-1") { text(n.optString("text"), "line-clamp-2 text-[1.35rem] font-semibold", auto = true); if (n.optString("by").isNotEmpty()) text(n.optString("by"), "text-[1rem] opacity-65", auto = true) }; box { showsFor = "note:$id"; icon("i:trash-2", "h-[1.4rem] w-[1.4rem] opacity-70") } } } }
          box("flex min-w-0 flex-col") { head("i:shopping-cart", "Shopping list"); if (buy.isEmpty()) none("Nothing to buy")
            box("grid grid-cols-2 gap-x-[0.8rem]") { for (x in buy.take(16)) { val id = x.optString("id"); val done = x.optBoolean("done"); button("buy:$id", row, { change(a, "shopping", buy.map { if (it.optString("id") == id) JSONObject(it.toString()).put("done", !done) else it }) }) { icon(if (done) "i:check" else "i:circle", "h-[1.5rem] w-[1.5rem] shrink-0 ${if (done) "text-accent" else "opacity-50"}").share = if (done) 3f else 2f; text(x.optString("text"), "min-w-0 truncate text-[1.3rem] font-semibold ${if (done) "opacity-50" else ""}", auto = true) } } } }
          box("flex min-w-0 flex-col") { head("i:cake", "Birthdays"); if (born.isEmpty()) none("No birthdays yet")
            for (d in born) box("flex items-baseline justify-between gap-[1rem] px-[0.8rem] py-[0.45rem]") { text(d.name, "truncate text-[1.35rem] font-semibold", auto = true); text(if (d.left == 0) t("Today") else if (d.left == 1) t("Tomorrow") else t.date(Date(d.at.timeInMillis), if (d.left < 7) "EEEE" else "dMMMM"), "shrink-0 text-[1.15rem] ${if (d.left < 8) "font-bold text-accent" else "text-ink-dim"}") } }
          box("flex min-w-0 flex-col") { head("i:trophy", "Matches"); if (matches.isEmpty()) none(if (a.o.arr("matches.teams").length() > 0) "No matches soon" else "Choose your teams on the phone panel")
            for (m in matches) { val own = m.optJSONObject("own"); fun El.inside() { box("min-w-0 flex-1") { text(m.optString("title"), "truncate text-[1.35rem] font-semibold", auto = true); text(m.optString("sub"), "truncate text-[1rem] opacity-65", auto = true) }; text(m.optString("when"), "shrink-0 text-[1.15rem] font-bold text-accent") }
              if (own != null) button("match:${m.optString("id")}", row, { a.close(); a.channel(own) }) { inside() } else box(row.replace("focus-row ", "")) { inside() } } }
        }
        box("flex") { button("board:close", "focus-row mt-[1.2rem] rounded-full bg-ink/10 px-[2rem] py-[0.8rem] text-[1.25rem] font-semibold", { a.close() }) { first = true; text(t("Close")) } }
      }
    }
  }.let {}
}

/** What an app opens under, and how loud the TV is. */
object Over {
  fun build(e: El, a: App) = with(Shell) { with(e) {
    a.splash?.let { p -> box("fixed inset-0 z-[80] flex flex-col items-center justify-center") { key = "fade:splash"; gone = 1f; back = GuideHome.paintOf(p.bg)
      box("flex h-[11rem] w-[34rem] items-center justify-center overflow-hidden") { if (p.logo.isEmpty() && p.pkg.isEmpty()) text(p.name, "text-[5rem] font-extrabold text-white") else picture(p.logo.ifEmpty { "app:${p.pkg}" }, if (p.wide) "max-h-[8rem] max-w-[34rem]" else "h-[11rem]") }
      text(a.t("Opening {name}…", "name" to p.name), "mt-[2.4rem] text-[1.1rem] text-white/60")
    } }
    if (a.loud >= 0) box("fixed end-[3rem] top-[2.5rem] z-[95] flex items-center gap-[1rem] rounded-full glass-strong px-[1.5rem] py-[0.9rem] shadow-2xl") { ltr = true
      icon(if (a.loud == 0) "i:volume-x" else if (a.loud < 50) "i:volume-1" else "i:volume-2", "h-[1.7rem] w-[1.7rem] text-accent"); box("h-[0.5rem] w-[12rem] overflow-hidden rounded-full bg-ink/15") { box("h-full w-[${a.loud}%] rounded-full bg-accent") }; text("${a.loud}%", "tabular w-[3rem] text-end text-[1.15rem] font-semibold") }
  } }.let {}
}
