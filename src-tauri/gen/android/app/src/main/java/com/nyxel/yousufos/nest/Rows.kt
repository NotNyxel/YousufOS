package com.nyxel.yousufos.nest

import com.nyxel.yousufos.Bridge
import org.json.JSONObject

/** One line of the settings: what it says and what the remote does to it. The search reads the same lines. */
class Row(val kind: Int, val label: String, val hint: String = "") {
  var icon = ""; var confirm = false; var danger = false; var first = false
  var said = ""; var dots = 0; var dot = 0; var on = false; var part = 0f; var track: Grad? = null
  /** Left (-1) and right (1); OK. */
  var step: ((Int) -> Unit)? = null; var act: (() -> Unit)? = null
  var draw: (El.(App) -> Unit)? = null
  companion object { const val TITLE = 0; const val NOTE = 1; const val OPTION = 2; const val TOGGLE = 3; const val SLIDER = 4; const val ACTION = 5; const val DRAWN = 6 }
}

/** Writes lines down, one after the other. Labels and hints are English and are translated here. */
class Rows(val a: App, private val words: Words? = null) {
  val list = ArrayList<Row>(); val o get() = a.o; val t get() = words ?: a.t
  fun title(s: String) { list.add(Row(Row.TITLE, t(s))) }
  fun note(s: String) { list.add(Row(Row.NOTE, s)) }
  private fun add(r: Row): Row { list.add(r); return r }
  /** One of several: [now] is the value it has. */
  fun <T> option(label: String, hint: String, now: T, choices: List<Pair<T, String>>, set: (T) -> Unit): Row {
    val i = choices.indexOfFirst { it.first == now }.coerceAtLeast(0); val n = choices.size
    return add(Row(Row.OPTION, t(label), t(hint))).apply { said = t(choices.getOrNull(i)?.second ?: ""); dots = n; dot = i; step = { d -> if (n > 0) set(choices[Math.floorMod(i + d, n)].first) }; act = { if (n > 0) set(choices[(i + 1) % n].first) } }
  }
  fun toggle(label: String, hint: String, now: Boolean, set: (Boolean) -> Unit): Row = add(Row(Row.TOGGLE, t(label), t(hint))).apply { on = now; step = { set(!now) }; act = { set(!now) } }
  fun slider(label: String, hint: String, now: Double, min: Int, max: Int, by: Int, say: (Int) -> String, track: Grad? = null, set: (Int) -> Unit): Row =
    add(Row(Row.SLIDER, t(label), t(hint))).apply { said = say(Math.round(now).toInt()); part = ((now - min) / (max - min)).toFloat().coerceIn(0f, 1f); this.track = track; step = { d -> set((Math.round(now).toInt() + d * by).coerceIn(min, max)) } }
  fun action(label: String, hint: String, icon: String, confirm: Boolean = false, danger: Boolean = false, run: () -> Unit): Row = add(Row(Row.ACTION, t(label), t(hint))).apply { this.icon = icon; this.confirm = confirm; this.danger = danger; act = run }
  fun drawn(label: String = "", f: El.(App) -> Unit): Row = add(Row(Row.DRAWN, label)).apply { draw = f }
  // What most lines do: one setting, by its path.
  fun pick(label: String, hint: String, path: String, choices: List<Pair<Any, String>>, or: Any? = null) = option(label, hint, (o.get(path) ?: or).let { if (it is Number) it.toDouble() else it }, choices.map { (v, l) -> (if (v is Number) v.toDouble() else v) as Any? to l }) { v -> o.set(path, choices.first { (it.first as? Number)?.toDouble() == v || it.first == v }.first) }
  fun flip(label: String, hint: String, path: String, or: Boolean = true) = toggle(label, hint, o.on(path, or)) { o.set(path, it) }
  fun percent(label: String, hint: String, path: String, min: Int, max: Int, by: Int) = slider(label, hint, o.num(path), min, max, by, { "$it%" }) { o.set(path, it) }
}

/** How the lines look. */
object RowLook {
  private const val ROW = "focus-row flex min-h-[4.6rem] items-center justify-between gap-[2rem] rounded-[1.1rem] px-[1.5rem] py-[0.9rem] text-start"
  /** [id]: what the lines' names start with, so the highlight finds the same one again. */
  fun El.rows(a: App, l: List<Row>, id: String) {
    val seen = HashMap<String, Int>()
    for ((i, r) in l.withIndex()) {
      val k = if (r.kind < Row.OPTION || r.kind == Row.DRAWN) "" else "$id:${r.label}".let { b -> val n = seen.merge(b, 1, Int::plus)!!; if (n > 1) "$b#$n" else b }
      when (r.kind) {
        Row.TITLE -> text(r.label, "px-[1.5rem] pb-[0.4rem] ${if (i > 0) "pt-[1.6rem]" else ""} text-[0.9rem] font-bold uppercase tracking-[0.18em] text-ink-faint")
        Row.NOTE -> text(r.label, "px-[1.5rem] pb-[0.4rem] pt-[0.6rem] text-[1rem] leading-relaxed text-ink-faint")
        Row.DRAWN -> box { r.draw!!(this, a) }
        else -> button(k, ROW, { r.act?.let { f -> if (r.confirm && a.armed != k) a.arm(k) else { a.armed = ""; f() } } }) {
          first = r.first
          r.step?.let { f -> onKey = { way -> if (way % 2 == 0) { f(if (way == 0) -1 else 1); true } else false } }
          box("min-w-0") {
            text(r.label, "text-[1.25rem] font-semibold", auto = false)
            val h = if (a.armed == k) a.t("Press OK again to confirm") else r.hint
            if (h.isNotEmpty()) text(h, "dim-on-focus mt-[0.15rem] text-[0.95rem] text-ink-faint")
          }
          box("flex shrink-0 items-center gap-[0.6rem]") {
            when (r.kind) {
              Row.OPTION -> {
                icon("i:chevron-left", "h-[1.3rem] w-[1.3rem] opacity-0 group-focus:opacity-60")
                text(r.said, "accent-on-focus min-w-[9rem] text-center text-[1.2rem] font-semibold text-accent")
                icon("i:chevron-right", "h-[1.3rem] w-[1.3rem] opacity-0 group-focus:opacity-60")
                if (r.dots <= 7) box("ms-[0.4rem] flex gap-[0.3rem]") { for (j in 0 until r.dots) box("h-[0.4rem] w-[0.4rem] rounded-full bg-current ${if (j == r.dot) "" else "opacity-25"}") }
              }
              Row.TOGGLE -> box("relative h-[2rem] w-[3.6rem]") { box("absolute inset-0 rounded-full ${if (r.on) "bg-accent" else "bg-current opacity-30"}"); box("absolute top-[0.25rem] h-[1.5rem] w-[1.5rem] rounded-full bg-white ${if (r.on) "left-[1.85rem]" else "left-[0.25rem]"}") }
              Row.SLIDER -> {
                box("relative h-[0.5rem] w-[16rem] rounded-full bg-current/20") { ltr = true; if (r.track != null) back = r.track else box("absolute inset-y-0 left-0 rounded-full bg-accent w-[${r.part * 100}%]")
                  box("absolute top-[-0.4rem] h-[1.3rem] w-[1.3rem] rounded-full border-[0.2rem] border-white bg-accent left-[calc(${r.part * 100}%-0.65rem)]") }
                text(r.said, "tabular w-[4.5rem] text-right text-[1.15rem] font-semibold")
              }
              Row.ACTION -> if (r.icon.isNotEmpty()) icon(r.icon, "h-[1.6rem] w-[1.6rem] ${if (r.danger) "text-red-400" else "accent-on-focus text-accent"}")
            }
          }
        }
      }
    }
  }
}

/** A window with lines over the page. */
class RowSheet(private val title: String, private val hint: String = "", private val width: String = "56rem", private val done: String = "Done", private val quiet: Boolean = false, private val fill: Rows.() -> Unit) : Sheet() {
  private val id = "sheet${n++}"
  override fun build(e: El, a: App) = with(RowLook) { with(e) {
    box("fixed inset-0 z-[70] flex items-center justify-center bg-black/65") { modal = true
      box("glass-strong flex max-h-[88vh] w-[$width] flex-col rounded-[1.8rem] p-[1.6rem] shadow-2xl") {
        if (title.isNotEmpty()) text(title, "px-[0.6rem] text-[1.7rem] font-bold", auto = false)
        if (hint.isNotEmpty()) text(hint, "px-[0.6rem] pt-[0.2rem] text-[1.05rem] text-ink-dim")
        box("mt-[1rem] min-h-0 flex-1 overflow-y-auto px-[0.2rem] py-[0.2rem]") { key = id
          rows(a, Rows(a).apply(fill).list, id)
          if (done.isNotEmpty()) box("flex pt-[0.8rem] pb-[0.2rem]") { button("$id:done", "focus-row rounded-full ${if (quiet) "bg-ink/10 font-semibold" else "bg-accent font-bold text-on-accent"} px-[1.6rem] py-[0.7rem] text-[1.15rem]", { a.close() }) { text(a.t(done)) } }
        }
      }
    }
  } }.let {}
  private companion object { var n = 0 }
}

/** Four numbers. [check] says whether they're right; it closes by itself what it has to. */
class PinPad(private val title: String, private val hint: String = "", private val cancel: Boolean = true, private val check: (String) -> Boolean) : Sheet() {
  private var pin = ""; private var wrong = false
  override fun shown() { hide?.invoke(true) }
  override fun gone() { hide?.invoke(false) }
  private fun press(a: App, k: String) {
    if (k == "back") pin = pin.dropLast(1) else if (pin.length < 4) pin += k
    a.again()
    if (pin.length == 4) a.later("pin", 150) { if (pin.length == 4) { val p = pin; if (!check(p)) { wrong = true; pin = ""; a.again(); a.later("pin", 900) { wrong = false; a.again() } } } }
  }
  override fun typed(a: App, s: String): Boolean { if (s.length != 1 || s[0] !in '0'..'9') return false; press(a, s); return true }
  override fun erase(a: App): Boolean { press(a, "back"); return true }
  override fun back(a: App) = !cancel
  override fun build(e: El, a: App) = with(e) {
    box("fixed inset-0 z-[70] flex items-center justify-center bg-black/70") { modal = true
      box("glass-strong flex w-[30rem] flex-col items-center rounded-[2rem] p-[2.2rem] text-center shadow-2xl") {
        icon("i:lock", "h-[2.2rem] w-[2.2rem] text-accent")
        text(title, "mt-[0.8rem] text-[1.6rem] font-bold")
        if (hint.isNotEmpty()) text(hint, "mt-[0.3rem] text-[1rem] text-ink-dim")
        box("mt-[1.4rem] flex justify-center gap-[0.9rem]") { ltr = true; for (i in 0..3) box("h-[1.1rem] w-[1.1rem] rounded-full ${if (wrong) "bg-red-500" else if (i < pin.length) "bg-accent" else "bg-current/25"}") }
        text(if (wrong) a.t("Wrong PIN") else "", "h-[1.6rem] pt-[0.4rem] text-[0.95rem] text-red-400")
        box("mt-[0.6rem] grid w-full grid-cols-3 gap-[0.8rem]") { ltr = true
          for (k in listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "back", "0", "ok")) button("pin:$k", "focus-row flex h-[4rem] items-center justify-center rounded-[1.1rem] text-[1.6rem] font-semibold ${if (k == "ok") "bg-accent text-on-accent" else "bg-current/10"}", { if (k != "ok") press(a, k) }) { first = k == "1"; if (k == "back") icon("i:delete", "h-[1.5rem] w-[1.5rem]") else text(if (k == "ok") a.t("OK") else k) }
        }
        if (cancel) button("pin:cancel", "focus-row mt-[1rem] rounded-full px-[1.4rem] py-[0.6rem] text-[1.05rem] text-ink-dim", { a.close() }) { text(a.t("Cancel")) }
      }
    }
  }.let {}
}

/** Every country and territory; the letters on top jump through them. */
class Countries(private val title: String, private val only: Set<String>? = null, private val chosen: () -> List<String>, private val many: Boolean = false, private val pick: (JSONObject) -> Unit) : Sheet() {
  private var list: List<Pair<JSONObject, String>>? = null; private val start = chosen().firstOrNull()
  override fun build(e: El, a: App) = with(e) {
    val ar = a.t.lang == "ar"; val now = chosen().toSet(); val abc = java.text.Collator.getInstance(java.util.Locale(if (ar) "ar" else "en"))
    val l = list ?: a.o.list("countries").objects().filter { only == null || it.getString("code") in only }.map { it to name(it, ar) }.sortedWith { x, y -> abc.compare(x.second, y.second) }.also { list = it }
    val firsts = LinkedHashMap<String, String>(); for ((c, n) in l) firsts.getOrPut(n.take(1).uppercase()) { c.getString("code") }
    box("fixed inset-0 z-[70] flex items-center justify-center bg-black/70") { modal = true
      box("glass-strong flex h-[88vh] w-[84rem] flex-col rounded-[2rem] p-[1.8rem] shadow-2xl") {
        box("flex items-center justify-between") {
          text(title.ifEmpty { a.t("Choose your country") }, "text-[1.7rem] font-bold")
          if (many) button("country:done", "focus-row rounded-full bg-accent px-[1.6rem] py-[0.6rem] text-[1.15rem] font-bold text-on-accent", { a.close() }) { text(a.t("Done ({n})", "n" to now.size)) }
        }
        box("mt-[1rem] flex flex-wrap gap-[0.4rem]") { for ((x, c) in firsts) button("letter:$x", "focus-row flex h-[2.6rem] min-w-[2.6rem] items-center justify-center rounded-[0.7rem] bg-ink/10 px-[0.6rem] text-[1.1rem] font-bold", { a.focus("country:$c") }) { text(x) } }
        box("mt-[1.2rem] min-h-0 flex-1 overflow-y-auto px-[0.4rem] pb-[0.6rem] pt-[0.2rem]") { key = "countries"
          box("grid grid-cols-4 gap-[0.6rem]") { for ((c, n) in l) { val code = c.getString("code"); val on = code in now
            button("country:$code", "focus-row flex items-center justify-between gap-[0.6rem] rounded-[0.9rem] px-[1.1rem] py-[0.8rem] text-start text-[1.1rem] font-semibold ${if (on) "bg-accent/20 text-accent" else "bg-ink/5"}", { if (!many) a.close(); pick(c); a.again() }) { first = code == start
              text(n, "truncate"); if (on) icon("i:check", "h-[1.2rem] w-[1.2rem] shrink-0") }
          } }
        }
      }
    }
  }.let {}
  companion object {
    fun name(c: JSONObject, ar: Boolean) = (if (ar) c.optString("ar") else "").ifEmpty { c.optString("short").ifEmpty { c.optString("name") } }
    fun find(o: Store, code: String): JSONObject = o.list("countries").objects().let { l -> l.firstOrNull { it.getString("code") == code } ?: l[0] }
  }
}
