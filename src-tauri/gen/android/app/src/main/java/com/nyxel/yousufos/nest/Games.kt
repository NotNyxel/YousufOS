package com.nyxel.yousufos.nest

import android.graphics.Color
import android.os.SystemClock
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** For what was pressed in time but arrived late. */
private const val GRACE = 0.8
private fun num(d: Any?, k: String) = (d as? JSONObject)?.optInt(k, -1) ?: -1
private fun list(v: JSONArray): List<Any> = List(v.length()) { v.get(it) }

/** Ten questions; quick answers earn more. */
class Trivia(p: Party) : Stage(p) {
  private class Q(val i: Int, val kind: JSONArray, val q: Two, val options: List<Two>, val right: Int)
  private class Said(val n: Int, val left: Double)
  private val questions: List<Q>; private var i = 0; private var show = false; private var answers = HashMap<String, Said>(); private val points = HashMap<String, Int>()
  init { val d = Party.data(a); val quiz = d.getJSONArray("quiz"); val kinds = d.getJSONObject("kinds"); val s = Pens.ctx.getSharedPreferences("play", 0); val old = try { JSONArray(s.getString("quiz", "[]")).strings() } catch (_: Exception) { emptyList() }; val at = old.withIndex().associate { it.value.toInt() to it.index }
    // Never asked first, then those asked longest ago; every subject in turn.
    val by = (0 until quiz.length()).groupBy { quiz.getJSONArray(it).getString(0) }.values.shuffled().map { l -> l.shuffled().sortedByDescending { at[it] ?: Int.MAX_VALUE } }; val out = ArrayList<Int>(); var r = 0; while (out.size < MANY && r < 400) { for (l in by) if (r < l.size && out.size < MANY) out.add(l[r]); r++ }
    s.edit().putString("quiz", JSONArray((out.map { "$it" } + old.filter { it.toInt() !in out }).take(quiz.length())).toString()).apply()
    questions = out.shuffled().map { n -> val q = quiz.getJSONArray(n); val o = (2 until q.length()).map { it to Party.two(q.get(it)) }.shuffled(); Q(n, kinds.getJSONArray(q.getString(0)), Party.two(q.get(1)), o.map { it.second }, o.indexOfFirst { it.first == 2 }) } }
  private fun reveal() { if (show) return; var good = 0; for ((id, s) in answers) if (s.n == questions[i].right) { points[id] = (points[id] ?: 0) + 500 + Math.round(s.left / ASK * 50).toInt() * 10; good++ }; Tunes.play(if (good > 0) "yes" else "no"); show = true }
  private val time get() = max(0.0, left("main") - GRACE)
  override fun clocks() { clock("main", "$i$show", if (show) SHOW else ASK + GRACE) { if (!show) reveal() else if (i + 1 >= questions.size) p.over(points) else { i++; show = false; answers = HashMap() } }
    // Everyone has answered: no need to wait for the clock.
    val all = !show && here.isNotEmpty() && here.all { it.id in answers }; clock("all", "$i$all", if (all) 0.7 else 0.0) { reveal() } }
  override fun input(id: String, type: String, data: Any?) { val n = num(data, "n"); if (type != "answer" || show || num(data, "i") != i || id in answers || n !in 0..3) return
    // The phone knows when it was pressed; the way here takes a while (never more than it can have taken).
    val l = (data as JSONObject).optDouble("left", Double.NaN); val left = time; answers[id] = Said(n, if (l.isNaN()) left else max(left, minOf(l, left + 2.5, ASK))) }
  override fun push() { val q = questions[i]; val l = ranked(p.players, points)
    p.push(j("view" to if (show) "answer" else "choice", "key" to "q$i", "i" to i, "of" to questions.size, "q" to q.q, "options" to q.options, "colors" to SHAPES, "seconds" to ASK, "right" to if (show) q.right else Party.NOT),
      p.players.associate { w -> w.id to j("picked" to answers[w.id]?.n).also { if (show) it.put("points", points[w.id] ?: 0).put("place", place(l, w.id)) } }) }
  override fun page(e: El) = with(e) { val q = questions[i]; val l = ranked(p.players, points)
    box("flex h-full items-stretch gap-[4rem]") {
      box("flex min-w-0 flex-1 flex-col") {
        box("flex items-center gap-[1.2rem] text-[1.6rem] font-semibold text-white/75") { text(q.kind.getString(2), "text-[2.2rem]"); text(q.kind.getString(if (ar) 1 else 0)); text(t("{n} of {all}", "n" to i + 1, "all" to questions.size), "ms-auto tabular") }
        timeline("mt-[1rem]") { if (show) 0f else (time / ASK).toFloat() }
        box("flex flex-1 items-center") { anim = Move("rise", "q$i"); text(say(q.q), "text-[4.2rem] font-bold leading-[1.2]") }
        box("grid grid-cols-2 gap-[1.4rem]") { for ((n, o) in q.options.withIndex()) box("flex min-h-[9rem] items-center gap-[1.4rem] rounded-[1.4rem] px-[2rem] py-[1rem] text-[2.3rem] font-bold leading-tight ${if (show && n != q.right) "opacity-[0.28]" else ""}") {
          back = COLORS[n]; anim = if (!show) Move("rise", "o$i-$n", 120 + n * 90) else if (n == q.right) Move("right", "r$i") else null
          text(say(o), "min-w-0 flex-1", auto = true); if (show) box("flex") { for (w in p.players) if (answers[w.id]?.n == n) face(w, 3.4, "-ms-[0.8rem] ring-[0.2rem] ring-white") { anim = Move("pop", "a$i${w.id}") } } } } }
      scores(l, p.players.associate { w -> val s = answers[w.id]; w.id to if (show) (if (s == null) "" else if (s.n == q.right) "✅" else "❌") else if (s != null) "👍" else "" }) } }.let {}
  private companion object { const val MANY = 10; const val ASK = 18.0; const val SHOW = 6.0; val SHAPES = listOf("#d8434c", "#2f74d0", "#c98a12", "#23875d"); val COLORS = SHAPES.map { Color.parseColor(it) } }
}

/** Four colours light up one after another; everyone repeats them on their phone. */
class Recall(p: Party) : Stage(p) {
  private class Done(val ok: Boolean, val n: Int, val ms: Double)
  private var i = 0; private var step = "look"; private var pads = more(emptyList(), 3); private var done = HashMap<String, Done>(); private val points = HashMap<String, Int>(); private var gain: Map<String, Int> = emptyMap(); private var lit = -1
  private fun more(l: List<Int>, n: Int) = l + List(n - l.size) { (Math.random() * 4).toInt() }
  private val beat get() = max(0.42, 0.72 - i * 0.05); private val long get() = when (step) { "look" -> 1 + pads.size * beat + 0.4; "play" -> 5 + pads.size * 1.1; else -> SHOW }
  override val moving get() = step == "look"
  override fun frame(at: Long, dt: Float) { val s = long - left("main") - 1; val n = if (s < 0) -1 else (s / beat).toInt().let { k -> if (k < pads.size && s - k * beat < 0.72 * beat) k else -1 }; if (n == lit) return; lit = n; if (n >= 0) Tunes.play("c${pads[n]}"); p.frame("{\"lit\":${if (n >= 0) pads[n] else -1}}"); a.again() }
  private fun score() { if (step != "play") return; val right = done.filter { it.value.ok }.entries.sortedBy { it.value.ms }.map { it.key }; gain = done.mapValues { (id, d) -> if (d.ok) pads.size * 20 + max(0, 30 - right.indexOf(id) * 10) else d.n * 5 }; for ((id, g) in gain) points[id] = (points[id] ?: 0) + g; Tunes.play(if (right.isNotEmpty()) "yes" else "no"); step = "show" }
  override fun clocks() { clock("main", "$i$step", long + if (step == "play") GRACE else 0.0) { when (step) { "look" -> { Tunes.play("go"); step = "play"; lit = -1 }; "play" -> score(); else -> if (i + 1 >= ROUNDS) p.over(points) else { i++; step = "look"; pads = more(emptyList(), pads.size + 1); done = HashMap(); gain = emptyMap() } } }
    val all = step == "play" && here.isNotEmpty() && here.all { it.id in done }; clock("all", "$i$all", if (all) 0.6 else 0.0) { score() } }
  override fun input(id: String, type: String, data: Any?) { val r = (data as? JSONObject)?.optJSONArray("row") ?: return; if (type != "row" || step != "play" || num(data, "i") != i || id in done) return
    val l = List(r.length()) { r.optInt(it, -1) }; val n = l.indices.firstOrNull { l[it] != pads.getOrNull(it) } ?: -1; val ok = n < 0 && l.size == pads.size; done[id] = Done(ok, if (ok) pads.size else max(0, n), data.optDouble("ms", 1e6)) }
  override fun push() { val l = ranked(p.players, points)
    p.push(j("view" to if (step == "show") "note" else "pads", "key" to "r$i", "i" to i, "colors" to PADS, "row" to if (step == "look") null else pads, "many" to pads.size, "go" to (step == "play"), "en" to "", "ar" to ""), p.players.associate { w -> val d = done[w.id]; val ok = d?.ok == true; w.id to
      if (step != "show") j("done" to (d != null)) else j("good" to ok, "emoji" to if (ok) "🧠" else "🙈", "en" to if (ok) "Perfect!" else "${d?.n ?: 0} of ${pads.size} right", "ar" to if (ok) "ممتاز!" else "${d?.n ?: 0} من ${pads.size} صحيحة", "points" to (points[w.id] ?: 0), "place" to place(l, w.id)) }) }
  override fun page(e: El) = with(e) { box("flex h-full items-stretch gap-[4rem]") {
    box("flex min-w-0 flex-1 flex-col items-center justify-center") {
      text(when (step) { "look" -> t("Watch and remember"); "play" -> t("Now repeat it on your phone! {n}", "n" to secs("main", GRACE)); else -> t("It was") }, "mb-[1.6rem] text-[2.6rem] font-bold")
      if (step == "show") box("flex max-w-[70rem] flex-wrap justify-center gap-[1.2rem]") { for ((n, c) in pads.withIndex()) box("h-[7rem] w-[7rem] rounded-[1.6rem]") { back = COLORS[c]; anim = Move("pop", "w$i$n", n * 90) } }
      else box("grid grid-cols-2 gap-[1.6rem]") { ltr = true; for ((n, c) in COLORS.withIndex()) { val on = lit >= 0 && pads[lit] == n; box("h-[18rem] w-[26rem] rounded-[2.4rem] ${if (on) "scale-[1.05] ring-[0.6rem] ring-inset ring-white" else "opacity-[0.28]"}") { back = c } } }
      box("mt-[1.8rem] flex gap-[0.8rem]") { for (n in pads.indices) box("h-[1rem] w-[1rem] rounded-full ${if (step != "look" || n <= lit) "bg-white" else "bg-white/25"}") } }
    scores(ranked(p.players, points), p.players.associate { w -> w.id to if (step == "show") (gain[w.id]?.takeIf { it > 0 }?.let { "+$it" } ?: "") else if (w.id in done) "👍" else "" }) } }.let {}
  private companion object { const val ROUNDS = 6; const val SHOW = 4.5; val PADS = listOf("#e5484d", "#2f7de1", "#23a26a", "#e3a51c"); val COLORS = PADS.map { Color.parseColor(it) } }
}

/** Every phone changes colour at the same moment of the TV's clock, and each measures its own finger: the Wi-Fi plays no part in who wins. */
class Tap(p: Party) : Stage(p) {
  private fun pick() = System.currentTimeMillis() + (2200 + Math.random() * 3800).toLong()
  private var i = 0; private var at = pick(); private var show = false; private var hits = HashMap<String, Int>(); private val points = HashMap<String, Int>(); private var gain: Map<String, Int> = emptyMap(); private var lit = false
  override val moving get() = !show
  override fun frame(at: Long, dt: Float) { if (!show && !lit && System.currentTimeMillis() >= this.at) { lit = true; Tunes.play("go"); a.again() } }
  // It had to wait: this one again, from the start.
  override fun held(on: Boolean) { if (!on && !show) { i += 1000; at = pick(); hits = HashMap(); lit = false; p.soon() } }
  private fun score() { if (show) return; val good = hits.filter { it.value > 0 }.entries.sortedBy { it.value }; gain = good.withIndex().associate { (n, x) -> x.key to (PRIZE.getOrNull(n) ?: 20) } + hits.filter { it.value < 0 }.mapValues { -30 }; for ((id, n) in gain) points[id] = max(0, (points[id] ?: 0) + n); Tunes.play(if (good.isNotEmpty()) "yes" else "no"); show = true; lit = false }
  override fun clocks() { clock("main", "$i$show", if (show) 4.5 else 6 + LATE) { if (!show) score() else if (i % 1000 + 1 >= MANY) p.over(points) else { i = i % 1000 + 1; at = pick(); show = false; hits = HashMap(); gain = emptyMap(); lit = false } }
    val all = !show && here.isNotEmpty() && here.all { it.id in hits }; clock("all", "$i$show$all", if (all) 0.6 else 0.0) { score() } }
  override fun input(id: String, type: String, data: Any?) { if (type != "hit" || show || num(data, "i") != i || id in hits || p.players.none { it.id == id }) return; val ms = (data as JSONObject).optDouble("ms", -1.0)
    // Nobody reacts in under a tenth of a second: that was a guess.
    hits[id] = if (ms < 100) -1 else min(ms, LATE * 1000).toInt() }
  override fun push() { val l = ranked(p.players, points)
    p.push(j("view" to if (show) "note" else "tap", "key" to "z$i", "i" to i, "at" to at, "en" to "", "ar" to ""), p.players.associate { w -> val ms = hits[w.id]; w.id to if (!show) j("done" to (ms != null)) else j("good" to (ms != null && ms > 0), "emoji" to if (ms == null) "😴" else if (ms > 0) "⚡" else "🙈", "en" to if (ms == null) "Too slow" else if (ms > 0) "$ms ms" else "Too early!", "ar" to if (ms == null) "بطيء جداً" else if (ms > 0) "$ms ملّي ثانية" else "مبكر جداً!", "points" to (points[w.id] ?: 0), "place" to place(l, w.id)) }) }
  override fun page(e: El) = with(e) { val order = here.filter { it.id in hits }.sortedBy { hits[it.id]!!.let { v -> if (v < 0) Int.MAX_VALUE else v } }
    box("flex h-full items-stretch gap-[4rem]") {
      box("flex min-w-0 flex-1 flex-col") { text(t("{n} of {all}", "n" to i % 1000 + 1, "all" to MANY), "text-[1.6rem] font-semibold text-white/75")
        box("mt-[1.4rem] flex flex-1 flex-col items-center justify-center rounded-[2.4rem] text-center") { back = if (show) 0x14ffffff else if (lit) 0xff1fae5b.toInt() else 0xff8c2431.toInt()
          if (show) box("flex w-full max-w-[50rem] flex-col gap-[0.8rem]") { for ((n, w) in order.take(7).withIndex()) box("flex items-center gap-[1.4rem] text-[2.2rem] font-bold") { anim = Move("rise", "t$i${w.id}", n * 90); val ms = hits[w.id]!!; text(if (ms < 0) "🙈" else listOf("🥇", "🥈", "🥉").getOrElse(n) { "${n + 1}" }, "w-[4rem] text-end"); text(w.name, "min-w-0 flex-1 truncate text-start"); text(if (ms < 0) t("Too early!") else "$ms ms", "tabular text-accent").ltr = ms > 0 }; if (order.isEmpty()) text(t("Nobody tapped"), "text-[2.6rem] font-bold") }
          else text(if (lit) t("NOW!") else t("Wait for it…"), "text-[7rem] font-black").also { if (lit) it.anim = Move("pop", "now$i") } } }
      scores(ranked(p.players, points), p.players.associate { w -> val g = gain[w.id] ?: 0; w.id to if (show && g != 0) "${if (g > 0) "+" else ""}$g" else if (w.id in hits) "👍" else "" }) } }.let {}
  private companion object { const val MANY = 7; const val LATE = 3.2; val PRIZE = listOf(100, 80, 65, 55, 45, 35, 30, 25) }
}

/** Animals run across the TV for a few seconds; the closest guess wins. */
class CountThem(p: Party) : Stage(p) {
  private class One(val e: String, val x: Float, val y: Float, val dx: Float, val dy: Float, val s: Float)
  private var i = 0; private var step = "look"; private var what = KINDS[0]; private var n = 0; private var all: List<One> = emptyList(); private var said = HashMap<String, Int>(); private val points = HashMap<String, Int>(); private var gain: Map<String, Int> = emptyMap()
  init { make() }
  private fun make() { val (a, b, c) = KINDS.shuffled(); n = intArrayOf(7, 12, 16, 22, 30, 38)[i] + (Math.random() * 7).toInt() - 2; what = a
    // Later there are others in between, who don't count.
    val others = if (i < 2) 0 else if (i < 4) 8 else 14; fun r() = Math.random().toFloat()
    fun one(e: String) = One(e, 4 + r() * 88, 4 + r() * 84, (r() - 0.5f) * 26, (r() - 0.5f) * 18, 3.2f + r() * 1.4f)
    all = (List(n) { one(a.first) } + List(others) { one(if (it % 2 == 1) b.first else c.first) }).shuffled() }
  private fun score() { if (step != "guess") return; val near = said.mapValues { abs(it.value - n) }
    // As close as each other: the same prize.
    gain = near.mapValues { (_, d) -> (PRIZE.getOrNull(near.values.count { it < d }) ?: 10) + if (d == 0) 50 else 0 }; for ((id, g) in gain) points[id] = (points[id] ?: 0) + g; Tunes.play(if (near.values.any { it == 0 }) "win" else "yes"); step = "show" }
  override fun clocks() { clock("main", "$i$step", when (step) { "look" -> 6.0; "guess" -> 16 + GRACE; else -> 6.0 }) { when (step) { "look" -> { Tunes.play("go"); step = "guess" }; "guess" -> score(); else -> if (i + 1 >= 6) p.over(points) else { i++; step = "look"; make(); said = HashMap(); gain = emptyMap() } } }
    val done = step == "guess" && here.isNotEmpty() && here.all { it.id in said }; clock("all", "$i$done", if (done) 0.6 else 0.0) { score() } }
  override fun input(id: String, type: String, data: Any?) { val v = (data as? JSONObject)?.optDouble("v", Double.NaN) ?: return; if (type != "number" || step != "guess" || num(data, "i") != i || id in said || v.isNaN() || v < 0 || v >= 999.5) return; said[id] = Math.round(v).toInt() }
  override fun push() { val l = ranked(p.players, points)
    p.push(j("view" to when (step) { "look" -> "herd"; "guess" -> "number"; else -> "note" }, "key" to "n$i$step", "i" to i, "seconds" to when (step) { "look" -> 6; "guess" -> 16; else -> 0 }, "all" to if (step == "look") all.map { listOf(it.e, it.x.r1(), it.y.r1(), it.dx.r1(), it.dy.r1(), it.s.r1()) } else Party.NOT, "q" to Two("How many ${what.second.en}?", "كم ${what.second.ar}؟"), "en" to "Look at the TV! Count the ${what.first}", "ar" to "انظر إلى التلفاز! عُدّ ${what.first}"),
      p.players.associate { w -> val v = said[w.id]; val ok = v == n; w.id to if (step != "show") j("said" to v) else j("good" to ok, "emoji" to if (ok) "🎯" else if (v == null) "😴" else "🔢", "en" to if (ok) "Exactly right!" else "There were $n", "ar" to if (ok) "بالضبط!" else "كان العدد $n", "sub" to if (v == null) null else Two("You said $v", "قلت $v"), "points" to (points[w.id] ?: 0), "place" to place(l, w.id)) }) }
  override fun page(e: El) = with(e) { box("flex h-full items-stretch gap-[4rem]") {
    box("flex min-w-0 flex-1 flex-col") {
      box("flex items-center text-[2.4rem] font-bold") { text(t("How many {what}?", "what" to "${what.first} ${say(what.second)}")); text(t("{n} of {all}", "n" to i + 1, "all" to 6), "ms-auto tabular text-[1.6rem] font-semibold text-white/75") }
      box("relative mt-[1.4rem] flex flex-1 items-center justify-center overflow-hidden rounded-[2.4rem]") { back = SKY; val since = SystemClock.uptimeMillis(); val herd = all
        if (step == "look") box("absolute inset-0") { val k0 = k0At(since); paint = { c, w, h -> val r = Look.rem; val at = (SystemClock.uptimeMillis() - k0).toFloat(); for ((q, x) in herd.withIndex()) { val g = Moves.swing(at + q % 9 * 300, 1500f); Party.emoji(c, x.e, w * x.x / 100 + (x.dx * g + x.s * 0.6f) * r, h * x.y / 100 + (x.dy * g + x.s * 0.5f) * r, x.s * r) }; if (!p.still) a.spin() } }
        if (step == "guess") text("${secs("main", GRACE)}", "text-[16rem] font-black text-[#17324a]").anim = Move("pop", "g$i")
        if (step == "show") box("flex flex-col items-center text-[#17324a]") { text("$n", "text-[14rem] font-black leading-none").anim = Move("pop", "n$i")
          box("mt-[2rem] flex max-w-[66rem] flex-wrap justify-center gap-[1.2rem]") { for ((q, w) in here.filter { it.id in said }.sortedBy { abs(said[it.id]!! - n) }.take(12).withIndex()) box("flex items-center gap-[0.8rem] rounded-full bg-white/60 py-[0.5rem] pe-[1.6rem] ps-[0.5rem] text-[1.9rem] font-extrabold") { anim = Move("rise", "s$i${w.id}", 300 + q * 90); face(w, 3.4); text("${said[w.id]}") } } } } }
    scores(ranked(p.players, points), p.players.associate { w -> w.id to if (step == "show") (gain[w.id]?.let { "+$it" } ?: "") else if (w.id in said) "👍" else "" }) } }.let {}
  private var k0 = 0L; private var k0Of = -1; private fun k0At(now: Long): Long { if (k0Of != i) { k0Of = i; k0 = now }; return k0 }
  private companion object { val PRIZE = listOf(100, 70, 50, 35, 25); val SKY = Grad(180f, intArrayOf(0xff6fc3e8.toInt(), 0xffbfe3c2.toInt(), 0xffe9cf97.toInt()), floatArrayOf(0f, 0.62f, 1f))
    val KINDS = listOf("🐪" to Two("camels", "جملاً"), "🐠" to Two("fish", "سمكة"), "🐝" to Two("bees", "نحلة"), "🦜" to Two("parrots", "ببغاء"), "🐢" to Two("turtles", "سلحفاة"), "🦋" to Two("butterflies", "فراشة"), "🐐" to Two("goats", "ماعزاً"), "🐧" to Two("penguins", "بطريقاً"), "🐈" to Two("cats", "قطة"), "🐎" to Two("horses", "حصاناً")) }
}

/** Who's most likely…? Everyone points at someone; you score by thinking what the others think. */
class Likely(p: Party) : Stage(p) {
  private val asks = Party.fresh(a, "likely", Party.data(a).getJSONArray("likely").objects(), 8) { it.getString("en") }.map { Two("Who is most likely to ${it.getString("en")}?", "من الأكثر احتمالاً أن ${it.getString("ar")}؟") }
  private var i = 0; private var step = "vote"; private var votes = HashMap<String, String>(); private val points = HashMap<String, Int>(); private var tops: Set<String> = emptySet()
  private val count get() = votes.values.groupingBy { it }.eachCount()
  private fun score() { if (step != "vote") return; val n = count; val most = n.values.maxOrNull() ?: 0; tops = n.filter { it.value == most }.keys; if (most > 1) for ((id, w) in votes) if (w in tops) points[id] = (points[id] ?: 0) + 100; Tunes.play("win"); step = "show" }
  override fun clocks() { clock("main", "$i$step", if (step == "vote") 22 + GRACE else 7.0) { if (step == "vote") score() else if (i + 1 >= asks.size) p.over(points) else { i++; step = "vote"; votes = HashMap(); tops = emptySet() } }
    val all = step == "vote" && here.size > 1 && here.all { it.id in votes }; clock("all", "$i$all", if (all) 1.2 else 0.0) { score() } }
  override fun input(id: String, type: String, data: Any?) { val w = (data as? JSONObject)?.optString("who") ?: return; if (type == "vote" && step == "vote" && num(data, "i") == i && p.players.any { it.id == w } && p.players.any { it.id == id }) votes[id] = w }
  override fun push() { val l = ranked(p.players, points); val n = count; val first = here.filter { (n[it.id] ?: 0) > 0 }.sortedByDescending { n[it.id] }.take(4)
    p.push(j("view" to if (step == "vote") "vote" else "note", "key" to "m$i", "i" to i, "q" to asks[i], "seconds" to 22, "players" to here.map { j("id" to it.id, "name" to it.name, "face" to it.face, "color" to it.color) }, "self" to true, "en" to "", "ar" to "", "sub" to if (step == "show") Two(first.joinToString(", ") { "${Party.own(it.name)} ${n[it.id]}" }, first.joinToString("، ") { "${Party.own(it.name)} ${n[it.id]}" }) else Party.NOT),
      p.players.associate { w -> val me = w.id in tops; val v = votes[w.id]; val good = v != null && v in tops && (n[v] ?: 0) > 1; w.id to if (step == "vote") j("picked" to v) else j("good" to (good || me), "emoji" to if (me) "👑" else if (good) "✅" else "🤷", "en" to if (me) "They all mean you!" else if (good) "You all agree!" else "The others think otherwise", "ar" to if (me) "الجميع يقصدك!" else if (good) "كلكم متفقون!" else "للآخرين رأي آخر", "points" to (points[w.id] ?: 0), "place" to place(l, w.id)) }) }
  override fun page(e: El) = with(e) { val n = count; box("flex h-full items-stretch gap-[4rem]") {
    box("flex min-w-0 flex-1 flex-col") {
      box("flex text-[1.6rem] font-semibold text-white/75") { text(t("{n} of {all}", "n" to i + 1, "all" to asks.size)); text(if (step == "vote") "${secs("main", GRACE)}" else "", "ms-auto tabular text-[2.4rem] font-bold text-accent") }
      box("flex items-center ${if (step == "vote") "flex-1" else "min-h-[15rem]"}") { anim = Move("rise", "q$i"); text(say(asks[i]), "text-[4.4rem] font-bold leading-[1.2]") }
      if (step == "show") box("flex flex-1 flex-col gap-[1.1rem]") { val l = here.filter { (n[it.id] ?: 0) > 0 }.sortedByDescending { n[it.id] }.take(6); if (l.isEmpty()) text(t("Nobody voted"), "text-[2.2rem] text-white/75")
        for ((k, w) in l.withIndex()) box("relative flex h-[5.4rem] shrink-0 items-center gap-[1.4rem] overflow-hidden rounded-full bg-white/10 pe-[2rem] ps-[0.7rem] text-[2.1rem] font-bold") { anim = Move("rise", "v$i${w.id}", k * 160); box("absolute inset-y-0 start-0 rounded-full w-[${n[w.id]!! * 100f / votes.size}%]") { back = if (w.id in tops) 0xffd9862c.toInt() else 0x29ffffff }
          face(w, 4.0); text(w.name, "relative min-w-0 flex-1 truncate text-start"); text("${if (w.id in tops) "👑 " else ""}${n[w.id]}", "relative tabular") } } }
    scores(ranked(p.players, points), p.players.associate { w -> w.id to if (step == "vote" && w.id in votes) "👍" else "" }) } }.let {}
}

/** Judges what was typed: capitals, marks, "the" and ال don't count, and a small slip in a long word is still right. */
object Typed {
  fun plain(s0: String): String { val s = java.text.Normalizer.normalize(s0.lowercase(), java.text.Normalizer.Form.NFKD).replace(Regex("[\\p{M}\u0640]"), "").replace(Regex("[أإآٱ]"), "ا").replace('ى', 'ي').replace('ة', 'ه').replace(Regex("[^\\p{L}\\p{N} ]"), "").trim(); val l = s.split(Regex("\\s+")).map { if (it.length > 4) it.removePrefix("ال") else it }; return l.filter { l.size == 1 || it !in setOf("a", "an", "the") }.joinToString("") }
  private fun distance(a: String, b: String): Int { var row = IntArray(b.length + 1) { it }; for (i in 1..a.length) { val next = IntArray(b.length + 1); next[0] = i; for (k in 1..b.length) next[k] = minOf(row[k] + 1, next[k - 1] + 1, row[k - 1] + if (a[i - 1] != b[k - 1]) 1 else 0); row = next }; return row[b.length] }
  /** 0: right, 1: close, 2: no. */
  fun judge(words: List<String>, guess: String): Int { val g = plain(guess); if (g.isEmpty()) return 2
    val d = words.minOf { w -> val q = plain(w); if (q == g || q == "${g}s" || g == "${q}s") 0.0 else { val n = distance(q, g); if (q.length >= 6 && n == 1) 0.0 else n / (if (q.length >= 4) 1.0 else 2.0) + if (q.length < 3) 9 else 0 } }; return if (d == 0.0) 0 else if (d <= 1) 1 else 2 }
}

/** A strange but true fact with a gap. Everyone makes up an answer, then everyone looks for the true one among them. */
class Bluff(p: Party) : Stage(p) {
  private class Fact(val i: Int, val q: Two, val truth: Two, val lies: List<Two>); private class Opt(val text: Two, val truth: Boolean, val by: ArrayList<String> = ArrayList())
  private val facts = Party.fresh(a, "bluff", Party.data(a).getJSONArray("facts").objects(), 6) { "${it.getInt("i")}" }.map { f -> Fact(f.getInt("i"), Party.two(f.get("q")), Party.two(f.get("truth")), f.getJSONArray("lies").objects().map { Party.two(it) }) }
  private var i = 0; private var step = "write"; private var lies = HashMap<String, String>(); private var options: List<Opt> = emptyList(); private var picks = HashMap<String, Int>(); private val points = HashMap<String, Int>()
  private fun choose() { if (step != "write") return; val f = facts[i]
    // The same lie from two people is one answer that belongs to both.
    val by = LinkedHashMap<String, Opt>(); for ((id, s) in lies.entries.map { it.key to it.value }.shuffled()) by.getOrPut(Typed.plain(s)) { Opt(Two(s, s), false) }.by.add(id)
    val l = ArrayList(by.values.take(7)); for (x in f.lies.shuffled()) if (l.size < 3 && Typed.plain(x.en) !in by && Typed.plain(x.ar) !in by) l.add(Opt(x, false)); Tunes.play("go"); step = "pick"; options = (l + Opt(f.truth, true)).shuffled() }
  private fun reveal() { if (step != "pick") return; fun add(id: String, n: Int) { points[id] = (points[id] ?: 0) + n }; var good = 0; for ((id, n) in picks) if (options[n].truth) { add(id, 500); good++ } else options[n].by.forEach { add(it, 250) }; Tunes.play(if (good > 0) "yes" else "no"); step = "show" }
  private val long get() = when (step) { "write" -> 60.0; "pick" -> 30.0; else -> 9.0 }
  override fun clocks() { clock("main", "$i$step", if (step == "show") long else long + GRACE) { when (step) { "write" -> choose(); "pick" -> reveal(); else -> if (i + 1 >= facts.size) p.over(points) else { i++; step = "write"; lies = HashMap(); options = emptyList(); picks = HashMap() } } }
    val done = here.isNotEmpty() && here.all { if (step == "write") it.id in lies else it.id in picks }; clock("all", "$i$step$done", if (done && step != "show") 0.8 else 0.0) { if (step == "write") choose() else reveal() } }
  override fun input(id: String, type: String, data: Any?) { if (num(data, "i") != i || p.players.none { it.id == id }) return; val d = data as JSONObject
    if (type == "write" && step == "write") { val s = d.optString("text").replace(Regex("\\s+"), " ").trim().take(40); if (s.isEmpty()) return; val f = facts[i].truth; if (Typed.judge(listOf(f.en, f.ar), s) != 2) return p.tell(id, j("said" to "true", "n" to System.currentTimeMillis())); lies[id] = s }
    if (type == "answer" && step == "pick" && id !in picks) { val n = d.optInt("n", -1); if (n in options.indices && id !in options[n].by) picks[id] = n } }
  override fun push() { val l = ranked(p.players, points)
    p.push(j("view" to when (step) { "write" -> "write"; "pick" -> "choice"; else -> "note" }, "key" to "b$i", "i" to i, "q" to facts[i].q, "seconds" to long, "colors" to SHADES, "options" to emptyList<Any>(), "en" to "", "ar" to ""), p.players.associate { w -> w.id to when (step) { "write" -> j()
      "pick" -> { val mine = options.indices.filter { w.id !in options[it].by }; j("options" to mine.map { j("en" to options[it].text.en, "ar" to options[it].text.ar, "n" to it) }, "picked" to picks[w.id]?.let { mine.indexOf(it) }) }
      else -> { val right = picks[w.id]?.let { options[it].truth } == true; val n = picks.values.count { w.id in options[it].by }; j("good" to right, "emoji" to if (right) "✅" else if (n > 0) "🤥" else "❌", "en" to if (right) "You found the truth!" else "Fooled!", "ar" to if (right) "عرفت الحقيقة!" else "انطلت عليك الكذبة!", "sub" to if (n > 0) Two("You fooled $n!", "خدعت $n!") else null, "points" to (points[w.id] ?: 0), "place" to place(l, w.id)) } } }) }
  override fun page(e: El) = with(e) { val f = facts[i]; box("flex h-full items-stretch gap-[4rem]") {
    box("flex min-w-0 flex-1 flex-col") {
      box("flex text-[1.6rem] font-semibold text-white/75") { text(t(when (step) { "write" -> "Make up an answer on your phone"; "pick" -> "Which one is true?"; else -> "The truth" })); text(t("{n} of {all}", "n" to i + 1, "all" to facts.size), "ms-auto tabular") }
      timeline("mt-[1rem]") { if (step == "show") 0f else (max(0.0, left("main") - GRACE) / long).toFloat() }
      box("flex items-center ${if (step == "write") "flex-1" else "min-h-[15rem]"}") { anim = Move("rise", "q$i"); val s = say(f.q); val at = s.indexOf("___"); val gap = if (step == "show") say(f.truth) else "\u2002\uff3f\uff3f\uff3f\uff3f\u2002"; val all = if (at < 0) s else s.substring(0, at) + gap + s.substring(at + 3); text(all, "text-[3.9rem] font-bold leading-[1.3]").also { if (at >= 0) it.mark = at until at + gap.length } }
      if (step != "write") box("flex flex-1 flex-col justify-center") { box("grid grid-cols-2 gap-[1.2rem]") { for ((n, o) in options.withIndex()) { val shown = step == "show"; val who = if (shown) p.players.filter { picks[it.id] == n } else emptyList(); val by = if (shown) p.players.filter { it.id in o.by } else emptyList()
        box("flex min-h-[7rem] items-center gap-[1.2rem] rounded-[1.3rem] px-[1.8rem] py-[0.7rem] text-[2rem] font-bold leading-tight ${if (shown && !o.truth && who.isEmpty()) "opacity-[0.35]" else ""}") { back = if (shown && o.truth) 0xff1f9a55.toInt() else Color.parseColor(SHADES[n % 8]); anim = if (!shown) Move("rise", "o$i-$n", n * 80) else if (o.truth) Move("right", "r$i") else null
          box("min-w-0 flex-1") { text(say(o.text), "", auto = true); if (by.isNotEmpty()) text("🤥 ${by.joinToString(" + ") { it.name }}", "text-[1.2rem] font-semibold text-white/80") }
          if (who.isNotEmpty()) box("flex") { for (w in who) face(w, 3.2, "-ms-[0.8rem] ring-[0.2rem] ring-white") { anim = Move("pop", "a$i${w.id}") } } } } } } }
    scores(ranked(p.players, points), p.players.associate { w -> w.id to when (step) { "write" -> if (w.id in lies) "👍" else "✍️"; "pick" -> if (w.id in picks) "👍" else ""; else -> if (picks[w.id]?.let { options[it].truth } == true) "✅" else "" } }) } }.let {}
  private companion object { val SHADES = listOf("#b3363f", "#2f74d0", "#a9740f", "#23875d", "#7b4bc0", "#c2571d", "#0f8585", "#b03a68") }
}

/** Out of the loop (برا السالفة): everyone knows the word but one. They ask each other about it out loud, then vote; the one who's out tries to guess the word. */
class Spy(p: Party) : Stage(p) {
  private class Secret(val kind: Two, val word: Two, val all: List<Two>)
  private val secrets = Party.data(a).getJSONArray("secrets").objects().flatMap { s -> val l = s.getJSONArray("words").objects().map { Party.two(it) }; l.map { Secret(Party.two(s.get("kind")), it, l) } }
  private var i = 0; private var step = "look"; private var seats: List<String> = emptyList(); private lateinit var secret: Secret; private var options: List<Two> = emptyList(); private var spy = ""; private var ready = HashSet<String>(); private var votes = HashMap<String, String>(); private var guess = -1; private val points = HashMap<String, Int>(); private var caught = false; private var knew = false; private var deals = 0
  init { deal("") }
  private fun deal(out: String) { deals++; seats = here.map { it.id }.shuffled(); secret = Party.fresh(a, "secrets", secrets, 1) { it.word.en }[0]
    // Not the same one twice in a row.
    spy = seats.shuffled().let { l -> l.firstOrNull { it != out } ?: l.firstOrNull() ?: "" }; options = (secret.all.filter { it !== secret.word }.shuffled().take(5) + secret.word).shuffled(); step = "look"; ready = HashSet(); votes = HashMap(); guess = -1; caught = false; knew = false }
  private fun who(id: String?) = p.players.firstOrNull { it.id == id }
  private val seated get() = seats.filter { who(it)?.here == true }
  private val count get() = votes.values.groupingBy { it }.eachCount()
  private fun finish() { if (step != "guess") return; fun add(id: String, n: Int) { points[id] = (points[id] ?: 0) + n }; val v = count; val most = v.values.maxOrNull() ?: 0; caught = most > 0 && v[spy] == most && v.values.count { it == most } == 1; for ((id, w) in votes) if (w == spy && id != spy) add(id, 100); if (!caught) add(spy, 200); knew = guess >= 0 && options[guess] === secret.word; if (knew) add(spy, 100); Tunes.play(if (caught) "yes" else "win"); step = "show" }
  private fun vote() { Tunes.play("go"); step = "vote" }
  private val long get() = when (step) { "look" -> 14.0; "talk" -> TALK; "vote" -> 30.0; "guess" -> 20.0; else -> 9.0 }
  private val late get() = if (step == "vote" || step == "guess") GRACE else 0.0
  private val want get() = seated.size / 2 + 1
  // Who asks whom: round the circle, then two seats on.
  private val turn get() = if (step == "talk") ((TALK - left("main")) / 15).toInt() else 0
  private fun pair(): Pair<Who, Who>? { val l = seated; val n = max(1, l.size); val k = turn; val x = who(l.getOrNull(k % n)); val y = who(l.getOrNull((k + 1 + k / n % max(1, n - 1)) % n)); return if (step == "talk" && x != null && y != null) x to y else null }
  private var was = -1
  override fun clocks() {
    clock("main", "$i$step$deals", long + late) { when (step) { "look" -> step = "talk"; "talk" -> vote(); "vote" -> step = "guess"; "guess" -> finish(); else -> if (i + 1 >= 3 || here.size < 3) p.over(points) else { i++; deal(spy) } } }
    // The one who's out has left: a new word.
    val gone = who(spy)?.here != true; clock("gone", "gone$deals$gone", if (gone && step != "show") 12.0 else 0.0) { if (here.size < 3) p.over(points) else deal("") }
    val l = seated; val done = when (step) { "talk" -> l.count { it in ready } >= want; "vote" -> l.isNotEmpty() && l.all { it in votes }; "guess" -> guess >= 0; else -> false }; clock("all", "$i$step$done$deals", if (done) 1.0 else 0.0) { when (step) { "talk" -> vote(); "vote" -> step = "guess"; else -> finish() } }
    if (turn != was) { was = turn; p.soon() } }
  override fun input(id: String, type: String, data: Any?) { if (id !in seats) return
    if (type == "ready" && step == "talk" && (data as? Number)?.toInt() == i) ready.add(id)
    if (type == "vote" && step == "vote" && num(data, "i") == i) { val w = (data as JSONObject).optString("who"); if (w != id && w in seats) votes[id] = w }
    if (type == "answer" && step == "guess" && num(data, "i") == i && id == spy && guess < 0 && num(data, "n") in options.indices) guess = num(data, "n") }
  override fun push() { val l = ranked(p.players, points); val open = step == "look" || step == "talk"; val name = Party.own(who(spy)?.name); val ask = pair()?.let { (x, y) -> Two("${Party.own(x.name)} asks ${Party.own(y.name)} about the word", "${Party.own(x.name)} يسأل ${Party.own(y.name)} عن الكلمة") }; val people = seated.mapNotNull { who(it) }.map { j("id" to it.id, "name" to it.name, "face" to it.face, "color" to it.color) }
    p.push(j("view" to "wait", "key" to "s$deals${if (open) "word" else step}", "i" to i, "seconds" to if (open) 14 + TALK else long, "en" to "They're finding out who's out of the loop. You're in the next round.", "ar" to "يبحثون عمّن برا السالفة. ستشارك في الجولة القادمة."), seats.associateWith { id -> val out = id == spy
      if (open) j("view" to "secret", "spy" to out, "word" to if (out) Party.NOT else secret.word, "ask" to ask, "talk" to (step == "talk"), "done" to (id in ready), "ready" to seated.count { it in ready }, "of" to want)
      else if (step == "vote") j("view" to "vote", "players" to people, "picked" to votes[id], "q" to Two("Who is out of the loop?", "من برا السالفة؟"))
      else if (step == "guess") (if (out) j("view" to "choice", "q" to Two("What was the word?", "ما هي الكلمة؟"), "options" to options, "colors" to listOf("#b3363f", "#2f74d0", "#a9740f", "#23875d", "#7b4bc0", "#0f8585"), "picked" to guess.takeIf { it >= 0 }) else j("view" to "wait", "en" to "It was $name! Can they guess the word?", "ar" to "كان $name! هل سيعرف الكلمة؟"))
      else { val good = if (out) !caught || knew else votes[id] == spy; j("view" to "note", "good" to good, "emoji" to if (out) "🕵️" else if (good) "✅" else "❌", "en" to "The word was: ${secret.word.en}", "ar" to "الكلمة: ${secret.word.ar}", "points" to (points[id] ?: 0), "place" to place(l, id)) } }) }
  override fun page(e: El) = with(e) { val two = pair(); val open = step == "guess" || step == "show"; val v = count
    box("flex h-full items-stretch gap-[4rem]") {
      box("flex min-w-0 flex-1 flex-col items-center justify-center text-center") {
        box("flex items-center gap-[0.6rem] text-[1.6rem] font-semibold text-white/75") { text("${t("{n} of {all}", "n" to i + 1, "all" to 3)} · ${t("The word is about:")}"); text(say(secret.kind), "font-bold text-accent") }
        text(when (step) { "look" -> t("Look at your phone, and don't show it to anyone"); "talk" -> two?.let { (x, y) -> if (ar) "${Party.own(x.name)} يسأل ${Party.own(y.name)} عن الكلمة" else "${Party.own(x.name)} asks ${Party.own(y.name)} about the word" } ?: ""; "vote" -> t("Who is out of the loop?"); else -> t("{name} was out of the loop!", "name" to Party.own(who(spy)?.name)) }, "mt-[1.6rem] text-[4.4rem] font-extrabold leading-[1.25]").anim = Move("rise", "l$deals$step$turn")
        if (step == "guess") text(t("Can they guess the word?"), "mt-[1rem] text-[2rem] text-white/75")
        if (step == "show") box("mt-[1.4rem] flex items-center gap-[0.7rem] text-[2.6rem] font-bold") { text("${t("The word")}:"); text(say(secret.word), "text-accent"); if (guess >= 0) text(if (knew) t("They guessed it!") else t("They guessed: {word}", "word" to say(options[guess])), "ms-[1rem] text-[2rem] text-white/75") }
        box("mt-[3.4rem] flex max-w-[78rem] flex-wrap justify-center gap-[1.8rem]") { for (id in seated) { val w = who(id) ?: continue; val big = if (step == "talk") w.id == two?.first?.id || w.id == two?.second?.id else open && id == spy
          box("flex w-[9.6rem] flex-col items-center gap-[0.6rem] text-[1.4rem] font-semibold ${if (big || step == "look" || step == "vote") "" else "opacity-50"}") {
            box("relative") { face(w, if (big) 8.0 else 6.4, if (big) "ring-[0.35rem] ring-white" else ""); if (step == "vote" && id in votes) text("👍", "absolute -bottom-[0.4rem] -end-[0.4rem] text-[2rem]"); if (open && (v[id] ?: 0) > 0) box("absolute -end-[0.6rem] -top-[0.6rem] flex h-[2.8rem] min-w-[2.8rem] items-center justify-center rounded-full bg-white px-[0.6rem]") { text("${v[id]}", "tabular text-[1.5rem] font-extrabold text-black") } }
            text(w.name, "max-w-full truncate", auto = true) } } }
        box("mt-[3rem] flex items-center gap-[1.6rem] text-[1.7rem] text-white/75") { text(if (step == "show") " " else "${secs("main", late)}", "tabular text-[2.4rem] font-bold text-accent"); if (step == "talk") text(t("Ready to vote: {n} of {all}", "n" to seated.count { it in ready }, "all" to want)) } }
      if (i > 0 || step == "show") scores(ranked(p.players, points)) } }.let {}
  private companion object { const val TALK = 150.0 }
}
