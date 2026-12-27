package com.nyxel.yousufos.nest

/** Something over the page that has the remote until it's closed. */
abstract class Sheet {
  /** The button the highlight goes back to. */
  var from: String? = null
  abstract fun build(e: El, a: App)
  /** Back was pressed. True: dealt with, and it stays. */
  open fun back(a: App) = false
  /** A real keyboard, or the phone. */
  open fun typed(a: App, s: String) = false
  open fun erase(a: App) = false
  open fun enter(a: App) = false
  /** Which lies over which: the Adhan over everything. */
  open val z = 0
  /** Any button closes it. */
  open val any = false
  /** Nothing under it can be seen. */
  open val whole = false
  /** It wants the remote's buttons itself (as those that are [whole] do). */
  open val keys = false
  /** A button of the remote, before the highlight has it. True: dealt with. */
  open fun key(a: App, k: Int) = false
  /** It's there; it has gone. */
  open fun shown() {}
  open fun gone() {}
}

/** Told while something private is on the screen. */
var hide: ((Boolean) -> Unit)? = null

/** Typing with the remote: names, searches, passwords ("text"), or an address ("web"). */
class Typing(private val title: String, private val hint: String = "", value: String = "", private val web: Boolean = false, private val port: String = "", private val secret: Boolean = false, private val saveLabel: String = "Save", arabic: Boolean = false, private val save: (String) -> Unit) : Sheet() {
  // What was there starts selected, like in a text box: the first key replaces it.
  private var s = value; private var all = value.isNotEmpty(); private var shift = false; private var signs = false; private var letters = arabic; private var seen = false; private var real = false
  private fun put(a: App, x: String) { s = (if (all) "" else s) + x; all = false; a.again() }
  // (Nothing private in the last 30 seconds that go with a bug report.)
  override fun shown() { if (secret) hide?.invoke(true) }
  override fun gone() { if (secret) hide?.invoke(false) }
  override fun typed(a: App, s: String): Boolean { if (s == " " && !real) return false; real = true; put(a, s); return true }
  override fun erase(a: App): Boolean { s = if (all) "" else s.dropLast(1); all = false; a.again(); return true }
  override fun enter(a: App): Boolean { if (!real) return false; done(a); return true }
  private fun done(a: App) { a.close(); save(s) }

  override fun build(e: El, a: App) = with(e) {
    val t = a.t
    box("fixed inset-0 z-[70] flex items-center justify-center bg-black/70") { modal = true
      box("glass-strong w-[64rem] rounded-[2rem] p-[2rem] shadow-2xl") { ltr = true
        text(title, "text-[1.6rem] font-bold", auto = true)
        if (hint.isNotEmpty()) text(hint, "mt-[0.3rem] text-[1.05rem] text-ink-dim", auto = true)
        box("mt-[1.2rem] flex h-[3.8rem] items-center rounded-[1rem] bg-black/35 px-[1.3rem] text-[1.5rem]") {
          if (s.isNotEmpty()) text(if (secret && !seen) "•".repeat(s.length) else s, "tabular truncate ${if (all) "rounded-[0.3rem] bg-accent/35" else ""}")
          box("ms-[0.1rem] h-[1.8rem] w-[0.15rem] shrink-0 bg-accent")
        }
        fun El.key(id: String, label: String, names: String = "", icon: String = "", act: () -> Unit) = button("key:$id", "focus-row flex h-[3.6rem] items-center justify-center rounded-[0.9rem] ${if ("text-[" in names) "" else "text-[1.35rem]"} font-semibold ${if ("bg-" in names) "" else "bg-ink/10"} $names", act) { if (icon.isEmpty()) text(label, "whitespace-nowrap") else icon(icon, "h-[1.5rem] w-[1.5rem]") }
        val rows = if (web) WEB else if (signs) SIGNS else if (letters) ARABIC else TEXT
        box("mt-[1.2rem] space-y-[0.6rem]") {
          for ((i, r) in rows.withIndex()) box("grid grid-cols-10 gap-[0.6rem]") { for ((j, c) in r.withIndex()) { val x = if (shift && !signs) c.uppercase() else "$c"; key("$i.$j", x) { if (shift) shift = false; put(a, x) }.first = i == 0 && j == 0 } }
          box("grid grid-cols-10 gap-[0.6rem]") {
            if (!web) {
              key("shift", "⇧", if (shift) "bg-accent text-on-accent" else "") { shift = !shift; a.again() }
              key("signs", if (signs) "abc" else "#+=", "text-[1.05rem]") { signs = !signs; a.again() }
              key("space", t("Space"), "col-span-2 text-[1.05rem]") { put(a, " ") }
              key("letters", if (letters) "ABC" else "ع", "text-[1.15rem]") { letters = !letters; signs = false; a.again() }
              if (secret) key("show", t(if (seen) "Hide" else "Show"), "text-[1rem]") { seen = !seen; a.again() } else key("at", "@") { put(a, "@") }
              key("back", "", "", "i:delete") { erase(a) }
              key("clear", t("Clear"), "text-[1rem]") { s = ""; all = false; a.again() }
              key("save", t(saveLabel), "col-span-2 bg-accent text-on-accent text-[1.05rem]") { done(a) }
            } else {
              key("http", "http://", "col-span-2 text-[1.05rem]") { s = (if (all) "" else s).let { if (it.startsWith("http")) it else "http://$it" }; all = false; a.again() }
              if (port.isNotEmpty()) key("port", ":$port", "col-span-2 text-[1.05rem]") { put(a, ":$port") } else key("https", "https://", "col-span-2 text-[1.05rem]") { s = (if (all) "" else s).let { if (it.startsWith("http")) it else "https://$it" }; all = false; a.again() }
              key("back", "", "col-span-2", "i:delete") { erase(a) }
              key("clear", t("Clear"), "col-span-2 text-[1.05rem]") { s = ""; all = false; a.again() }
              key("save", t(saveLabel), "col-span-2 bg-accent text-on-accent text-[1.05rem]") { done(a) }
            }
          }
        }
      }
    }
  }.let {}
  private companion object {
    val WEB = listOf("1234567890", "qwertyuiop", "asdfghjkl:", "zxcvbnm./-"); val TEXT = listOf("1234567890", "qwertyuiop", "asdfghjkl'", "zxcvbnm,.-")
    val SIGNS = listOf("!@#$%^&*()", "-_+=?/\\|~`", "[]{}<>;:\"'", "€£¥¢§°•…¿¡"); val ARABIC = listOf("1234567890", "ضصثقفغعهخح", "جدشسيبلاتن", "مكطئءؤرىةو", "زظذأإآ،؟.-")
  }
}

/** A short list of things to do. */
class Menu(private val title: String, private val width: String = "34rem", private val items: () -> List<Item>) : Sheet() {
  class Item(val icon: String, val label: String, val act: () -> Unit)
  override fun build(e: El, a: App) = with(e) {
    box("fixed inset-0 z-[70] flex items-center justify-center bg-black/55") { modal = true
      box("glass-strong flex max-h-[80vh] w-[$width] flex-col rounded-[1.6rem] p-[1.6rem] shadow-2xl") {
        if (title.isNotEmpty()) text(title, "mb-[1rem] px-[0.4rem] text-[1.3rem] font-bold")
        box("min-h-0 flex-1 overflow-y-auto") { key = "menu"; for ((i, x) in items().withIndex()) button("item:$i", "focus-row mb-[0.4rem] flex w-full items-center gap-[1rem] rounded-[1rem] px-[1.2rem] py-[0.85rem] text-start text-[1.15rem] font-semibold", x.act) { first = i == 0; if (x.icon.isNotEmpty()) icon(x.icon, "h-[1.3rem] w-[1.3rem] shrink-0 text-accent"); text(x.label) } }
      }
    }
  }.let {}
}

/** One of a list: (name, words, a line under them). */
class Choose(private val title: String, private val items: List<Triple<String, String, String>>, private val now: String, private val pick: (String) -> Unit) : Sheet() {
  override fun build(e: El, a: App) = with(e) {
    box("fixed inset-0 z-[70] flex items-center justify-center bg-black/55") { modal = true
      box("glass-strong flex max-h-[80vh] w-[34rem] flex-col rounded-[1.6rem] p-[1.6rem] shadow-2xl") {
        text(title, "mb-[1rem] px-[0.4rem] text-[1.3rem] font-bold")
        box("min-h-0 flex-1 overflow-y-auto") { key = "choose"; for ((id, label, hint) in items) button("one:$id", "focus-row mb-[0.35rem] flex w-full items-center justify-between gap-[1rem] rounded-[1rem] px-[1.2rem] py-[0.8rem] text-start text-[1.1rem] font-semibold", { a.close(); pick(id) }) { first = id == now
          box("min-w-0") { text(label, "truncate"); if (hint.isNotEmpty()) text(hint, "truncate text-[0.9rem] font-normal text-ink-faint") }; if (id == now) box("h-[0.7rem] w-[0.7rem] shrink-0 rounded-full bg-accent") } }
      }
    }
  }.let {}
}
