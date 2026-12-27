package com.nyxel.yousufos.nest

import org.json.JSONArray
import org.json.JSONObject

/** One place for everything: a question for the TV, or an app, a channel, a film, YouTube. */
class Seek(private val a: App) {
  var text = ""; private set; var arabic = a.t.lang == "ar"
  /** What the TV answered to [text], or would say or do (looked up while typing). */
  var said: JSONObject? = null; private set; var seen: JSONObject? = null; private set
  var channels: List<JSONObject> = emptyList(); private set; var films: List<JSONObject> = emptyList(); private set
  /** The channels were looked through. */
  var done = false; private set
  val q get() = text.trim(); private var busy = false
  fun set(s: String) { text = s; said = null; seen = null; done = false; look(); a.again() }
  fun type(s: String) { if (s != " " || text.isNotEmpty()) set(text + s) }
  fun erase() = set(text.dropLast(1))
  fun close() { text = ""; said = null; seen = null; channels = emptyList(); films = emptyList(); done = false }
  private fun look() {
    val w = q
    if (w.length < 2) { channels = emptyList(); films = emptyList() }
    a.later("seek", 250) { if (w == q && w.length >= 2) {
      a.hits(w, 24) { l -> if (w == q) { channels = l; done = true; a.again() } }
      a.jelly?.let { j -> a.work { val l = try { j.search(w) } catch (_: Exception) { emptyList() }; { if (w == q) { films = l; a.again() } } } }
    } }
    a.later("ask", 350) { if (w == q && w.length >= 3) a.web("ask:look", w) { r -> if (w == q) { seen = r as? JSONObject; a.again() } } }
  }
  /** The internet's lists have come. */
  fun more() { val w = q; if (w.length >= 2) a.hits(w, 24) { l -> if (w == q && l.size > channels.size) { channels = l; a.again() } } }
  fun ask(words: String) {
    if (busy) return
    busy = true; a.later("asked", 20000) { busy = false }; val w = q
    a.web("ask:run", words) { r -> busy = false; if (w == q && r is JSONObject && r.optString("say").isNotEmpty()) { said = r; a.again(); a.focusIn("ask") } }
  }
}

object SearchPage {
  private val EN = listOf("abcdefg", "hijklmn", "opqrstu", "vwxyz12", "3456789"); private val AR = listOf("ابتثجحخ", "دذرزسشص", "ضطظعغفق", "كلمنهوي", "ءآأإةى0")
  private val TRY = listOf("When is Maghrib?", "What's the weather tomorrow?", "Remind me in 20 minutes to check the oven", "Add milk and bread to the shopping list", "Turn off the TV in 30 minutes", "What's on the shopping list?")
  private const val KEY = "flex h-[3.2rem] items-center justify-center rounded-[0.8rem] bg-white/[0.08] text-[1.25rem] font-semibold focus:scale-[1.1] focus:bg-ink focus:text-canvas"
  private const val ROW = "focus-row flex w-full items-center gap-[1.2rem] rounded-[1.1rem] bg-white/[0.07] px-[1.4rem] py-[1rem] text-start"
  fun build(e: El, a: App) = with(e) { val t = a.t; val s = a.seek; val q = s.q; val low = q.lowercase()
    val apps = if (q.isEmpty()) emptyList() else a.apps.filter { !it.hidden && (it.name.lowercase().contains(low) || t(it.name).contains(q)) }.take(6)
    val chans = if (q.length >= 2) s.channels else emptyList(); val films = if (q.length >= 2) s.films else emptyList(); val tube = a.apps.firstOrNull { it.id == "youtube" }
    box("flex h-full gap-[3rem] ps-[9rem] pe-[3rem] pt-[3rem]") {
      box("w-[27rem] shrink-0") { if (s.arabic != Look.rtl) { if (!s.arabic) ltr = true }
        text(t("Ask or search"), "mb-[1.2rem] text-[2.4rem] font-bold")
        box("flex h-[3.8rem] items-center gap-[0.8rem] rounded-[1rem] bg-black/35 px-[1.2rem] text-[1.4rem] ring-1 ring-white/10") {
          icon("i:search", "h-[1.4rem] w-[1.4rem] shrink-0 text-ink-faint")
          text(s.text.ifEmpty { t("A question, a channel, an app…") }, "min-w-0 flex-1 truncate ${if (s.text.isEmpty()) "text-ink-faint" else ""}", auto = true)
          box("h-[1.6rem] w-[0.12rem] shrink-0 bg-accent")
        }
        // (Its Arabic letters run from the right, whatever the TV speaks.)
        box("mt-[1rem] grid grid-cols-7 gap-[0.45rem]") { enter = "keys"
          for ((r, row) in (if (s.arabic) AR else EN).withIndex()) { val l = if (s.arabic && !Look.rtl) row.reversed() else row; for (c in l) button("k:$c", KEY, { s.type("$c") }) { first = r == 0 && c == (if (s.arabic) AR else EN)[0][0]; text("$c") } }
          button("k:space", "$KEY col-span-3 text-[1rem]", { s.type(" ") }) { text(t("Space")) }
          button("k:erase", "$KEY col-span-2", { s.erase() }) { icon("i:delete", "h-[1.4rem] w-[1.4rem]") }
          button("k:abc", "$KEY text-[0.95rem]", { s.arabic = !s.arabic; a.again() }) { text(if (s.arabic) "EN" else "ع") }
          button("k:clear", "$KEY text-[0.95rem]", { s.set("") }) { text(t("Clear")) }
        }
        if (a.canSpeak) button("speak", "$KEY mt-[0.6rem] w-full gap-[0.8rem] bg-accent/25", { a.tv.speak(if (s.arabic) "ar-AE" else "en-US") }) { icon("i:mic", "h-[1.4rem] w-[1.4rem]"); text(t("Speak")) }
        text(t("You can also type on a keyboard, or on your phone (Settings → Phone & Remote)."), "mt-[1rem] text-[0.95rem] text-ink-faint")
      }
      box("min-w-0 flex-1 overflow-y-auto pb-[5rem] pt-[4.2rem] px-[1rem]") { key = "found"
        ask(a, s, q)
        if (q.length == 1 && apps.isEmpty()) text(t("Type at least two letters."), "text-[1.2rem] text-ink-faint")
        if (apps.isNotEmpty()) part(t("Apps")) { box("flex gap-[1.2rem] pb-[1rem]") { for (p in apps) with(AppsPage) { tile(a, p, "w-[13.5rem] shrink-0", false, false) } } }
        if (q.length >= 2 && tube != null) part("YouTube") { hit("yt", "i:play", "", false, t("Search YouTube for “{q}”", "q" to q), t("Opens YouTube with the results")) { a.web("app", JSONObject().put("id", "youtube").put("url", "https://www.youtube.com/tv#/search?q=${java.net.URLEncoder.encode(q, "UTF-8")}")) {} } }
        if (films.isNotEmpty()) part("Jellyfin") { box("flex gap-[1.1rem] overflow-x-auto py-[0.5rem]") { key = "films"; row = true; for (x in films) with(JellyPages) { poster(a, x, "w-[11rem]") { a.film(x) } } } }
        if (chans.isNotEmpty()) part(t("Live TV")) { box("grid grid-cols-2 gap-[0.7rem]") { for (c in chans) hit("c:${c.optString("url")}", "i:tv", c.optString("logo"), c.optBoolean("light"), c.optString("name"), c.optString("group").let { if (it.isEmpty()) "" else t(it) }) { a.watch(chans, c) } } }
        if (q.length >= 2 && apps.isEmpty() && films.isEmpty() && chans.isEmpty() && s.done) box("mt-[1rem] flex items-center gap-[0.8rem] text-[1.1rem] text-ink-faint") { icon("i:film", "h-[1.3rem] w-[1.3rem]"); text(t("Nothing in your apps, channels or Jellyfin. Try YouTube above.")) }
      }
    }
  }.let {}
  private fun El.ask(a: App, s: Seek, q: String) { val t = a.t; val said = s.said; val now = s.seen; val does = now?.optJSONObject("do")
    if (said == null && now == null && q.isNotEmpty()) return
    fun El.says(w: String) = box("flex items-start gap-[1.2rem] rounded-[1.3rem] bg-accent/20 px-[1.6rem] py-[1.3rem]") { icon("i:sparkles", "mt-[0.3rem] h-[1.9rem] w-[1.9rem] shrink-0 text-accent"); box("min-w-0 flex-1") { for (l in w.split('\n')) text(l, "text-[1.6rem] font-semibold leading-snug", auto = true) } }
    box("mb-[2rem]") { enter = "ask"
      if (said != null) { says(said.optString("say")); box("mt-[0.7rem] flex flex-col gap-[0.5rem]") { for ((i, c) in (said.optJSONArray("choices")?.objects() ?: emptyList()).withIndex()) button("say:$i", "$ROW text-[1.25rem] font-semibold", { s.ask(c.optString("text")) }) { first = i == 0; text(c.optString("label"), auto = true) } } }
      else if (now != null && now.optString("say").isNotEmpty()) says(now.optString("say"))
      else if (does != null) button("ask:do", ROW, { if (!does.optBoolean("wait")) s.ask(q) }) { first = true; icon("i:sparkles", "h-[2rem] w-[2rem] shrink-0 text-accent"); box("min-w-0 flex-1") { text(does.optString("title"), "text-[1.4rem] font-bold"); text(does.optString("text"), "text-[1.15rem] opacity-75", auto = true) } }
      else if (q.isEmpty()) { text(t("Ask the TV"), "mb-[0.9rem] text-[1.35rem] font-bold"); box("flex flex-col gap-[0.5rem]") { for ((i, x) in TRY.withIndex()) button("try:$i", "$ROW text-[1.2rem]", { s.set(t(x)) }) { first = i == 0; icon("i:message-circle-question", "h-[1.5rem] w-[1.5rem] shrink-0 text-accent"); text(t(x), auto = true) } } }
    }
  }
  private inline fun El.part(title: String, f: El.() -> Unit) = box("mb-[1.8rem]") { text(title, "mb-[0.6rem] text-[1.05rem] font-bold uppercase tracking-[0.16em] text-ink-faint"); f() }
  private fun El.hit(k: String, icon: String, logo: String, light: Boolean, title: String, sub: String, act: () -> Unit) = button("hit:$k", "focus-row glass flex w-full min-w-0 items-center gap-[1rem] rounded-[1rem] px-[1rem] py-[0.8rem] text-start", act) {
    box("flex h-[2.8rem] w-[2.8rem] shrink-0 items-center justify-center overflow-hidden rounded-[0.7rem] ${if (light) "bg-white/85" else "bg-black/25"}") { if (logo.isNotEmpty() && Pics.size(logo) != null) picture(logo, "max-h-[2.2rem] max-w-[2.4rem]") else icon(icon, "h-[1.4rem] w-[1.4rem]") }
    box("min-w-0 flex-1") { text(title, "truncate text-[1.1rem] font-semibold", auto = true); if (sub.isNotEmpty()) text(sub, "truncate text-[0.9rem] opacity-65") }
  }
}
