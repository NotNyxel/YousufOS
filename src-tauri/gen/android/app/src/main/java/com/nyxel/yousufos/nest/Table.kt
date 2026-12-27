package com.nyxel.yousufos.nest

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.os.SystemClock
import android.view.animation.PathInterpolator
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Drawing, the same on the phone that draws (play/ink.js) and on the TV: both do the same steps on a page of the same size, so both show the same picture. */
class Ink {
  class Mark(val c: Int, val w: Int, val fill: Pair<Float, Float>? = null, val clear: Boolean = false) { var p = FloatArray(64); var n = 0; val line get() = fill == null && !clear
    fun add(x: Float, y: Float) { if (n * 2 + 2 > p.size) p = p.copyOf(p.size * 2); p[n * 2] = x; p[n * 2 + 1] = y; n++ } }
  val page: Bitmap = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888); private val c = Canvas(page); private val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }; private val path = Path()
  init { wipe() }
  fun wipe() = c.drawColor(Color.WHITE)
  /** A line from its point number [from] on, up to [n]: a curve through the middles, so it has no corners. */
  fun line(m: Mark, from: Int = 0, n: Int = m.n) { if (n == 0) return; val p = m.p; pen.color = COLORS[m.c]; pen.strokeWidth = SIZES[m.w]; path.rewind(); fun x(i: Int) = p[i * 2]
    fun y(i: Int) = p[i * 2 + 1]
    if (n == 1) { path.moveTo(x(0), y(0)); path.lineTo(x(0) + 0.1f, y(0)); c.drawPath(path, pen); return }
    var i = max(1, from - 1); if (i == 1) path.moveTo(x(0), y(0)) else { path.moveTo((x(i - 2) + x(i - 1)) / 2, (y(i - 2) + y(i - 1)) / 2); i-- }
    while (i < n - 1) { path.quadTo(x(i), y(i), (x(i) + x(i + 1)) / 2, (y(i) + y(i + 1)) / 2); i++ }; path.lineTo(x(n - 1), y(n - 1)); c.drawPath(path, pen) }
  /** Fills what's of one colour round a point. Soft edges are filled over too, so no white rim stays. */
  private fun fill(x0: Float, y0: Float, k: Int) { val x = Math.round(x0).coerceIn(0, W - 1); val y = Math.round(y0).coerceIn(0, H - 1); val d = IntArray(W * H); page.getPixels(d, 0, W, 0, 0, W, H); val ink = COLORS[k]; val want = d[y * W + x]; if (want == ink) return
    val r = want shr 16 and 255; val g = want shr 8 and 255; val b = want and 255; fun like(i: Int): Boolean { val v = d[i]; return v == want || abs((v shr 16 and 255) - r) + abs((v shr 8 and 255) - g) + abs((v and 255) - b) < 110 }
    val seen = ByteArray(W * H); var todo = IntArray(4096); var n = 0; fun push(i: Int) { if (n == todo.size) todo = todo.copyOf(n * 2); todo[n++] = i }; push(y * W + x)
    while (n > 0) { val at = todo[--n]; if (seen[at] != 0.toByte()) continue; val row = at - at % W; var a = at; var z = at; while (a > row && seen[a - 1] == 0.toByte() && like(a - 1)) a--; while (z < row + W - 1 && seen[z + 1] == 0.toByte() && like(z + 1)) z++; var up = false; var down = false
      for (i in a..z) { seen[i] = 1; d[i] = ink; if (i >= W) { val ok = seen[i - W] == 0.toByte() && like(i - W); if (ok && !up) push(i - W); up = ok }; if (i < W * (H - 1)) { val ok = seen[i + W] == 0.toByte() && like(i + W); if (ok && !down) push(i + W); down = ok } } }
    // One dot further all round: under the soft edge of the lines, so no rim shows.
    for (i in seen.indices) { if (seen[i] != 1.toByte()) continue; val col = i % W; if (col > 0 && seen[i - 1] == 0.toByte()) { seen[i - 1] = 2; d[i - 1] = ink }; if (col < W - 1 && seen[i + 1] == 0.toByte()) { seen[i + 1] = 2; d[i + 1] = ink }; if (i >= W && seen[i - W] == 0.toByte()) { seen[i - W] = 2; d[i - W] = ink }; if (i < W * (H - 1) && seen[i + W] == 0.toByte()) { seen[i + W] = 2; d[i + W] = ink } }
    page.setPixels(d, 0, W, 0, 0, W, H) }
  fun one(m: Mark) { if (m.clear) wipe() else if (m.fill != null) fill(m.fill.first, m.fill.second, m.c) else line(m) }
  /** Everything again, from the last time it was wiped. */
  fun all(l: List<Mark>) { wipe(); for (m in l.drop(max(0, l.indexOfLast { it.clear }))) one(m) }
  companion object { const val W = 1000; const val H = 750; private val SIZES = floatArrayOf(5f, 12f, 28f, 60f); val COLORS = listOf("#1b1b1f", "#7c7f87", "#ffffff", "#8a5a34", "#e0342f", "#ff8a1f", "#ffd21f", "#f3c9a5", "#2f9e4f", "#8fd14f", "#19b5b0", "#2f7de1", "#1d3f9a", "#8b4fd9", "#f062a6", "#6b1f2f").map { Color.parseColor(it) }.toIntArray() }
}

/** One draws on the phone, the others guess. At the end everyone picks the best picture. */
class Drawing(p: Party) : Stage(p) {
  private class Word(val w: Two, val all: List<String>); private class Pic(val by: String, val word: Word, val b: Bitmap); private class Said(val w: Who, val text: String, val got: Int, val close: Boolean, val id: Int)
  private val words = Party.data(a).getJSONArray("words").objects().map { Word(Party.two(it), it.getJSONArray("all").strings()) }
  private val order = here.map { it.id }.shuffled().let { if (it.size < 4) it + it else it.take(8) } // a big party: eight of them draw
  private var turn = 0; private var step = "pick"; private var options = three(); private var word: Word? = null; private var right = LinkedHashMap<String, Int>(); private var chat = ArrayList<Said>(); private val points = HashMap<String, Int>(); private val pics = ArrayList<Pic>(); private var votes = HashMap<String, Int>(); private var best: List<Int> = emptyList(); private var hearts: List<Int> = emptyList(); private var n = 0
  private fun three() = Party.fresh(a, "drawn", words, 3) { it.w.en }
  // What was drawn; what was taken back; how many points of the last line are already on the TV.
  private val ink = Ink(); private val list = ArrayList<Ink.Mark>(); private val gone = ArrayList<Ink.Mark>(); private var drawn = 0
  private val drawer get() = p.players.firstOrNull { it.id == order[turn] }; private val guessers get() = p.players.filter { it.id != order[turn] }
  /** What's still on its way to the TV's page, at once. */
  private fun flush() { val l = list.lastOrNull(); if (l != null && l.line && drawn < l.n) ink.line(l, drawn); drawn = if (l != null && l.line) l.n else 0 }
  private fun again() { ink.all(list); drawn = list.lastOrNull()?.takeIf { it.line }?.n ?: 0 }
  override val moving get() = step == "draw"; private var last = 0L
  /** The hand: a few points each time, more when it's behind. */
  override fun frame(at: Long, dt: Float) { if (at - last < 30) return; last = at; val l = list.lastOrNull()?.takeIf { it.line } ?: return; if (drawn >= l.n) return; val to = min(l.n, drawn + max(2, ceil((l.n - drawn) / 3.5f).toInt())); ink.line(l, drawn, to); drawn = to }
  private fun next() { val k = turn + 1; if (k >= order.size) { if (pics.size > 1) { step = "vote"; votes = HashMap() } else p.over(points) } else { turn = k; step = "pick"; options = three(); word = null; right = LinkedHashMap(); chat = ArrayList() } }
  private fun choose(k: Int) { if (step != "pick") return; Tunes.play("go"); word = options.getOrNull(k) ?: options[0]; step = "draw"; list.clear(); gone.clear(); drawn = 0; ink.wipe(); p.reset() }
  /** The turn is over: the picture is kept for the end. */
  private fun keep() { flush(); step = "show"; if (list.any { !it.clear }) pics.add(Pic(order[turn], word!!, Bitmap.createScaledBitmap(ink.page, 440, 330, true))) }
  private fun elect() { if (step != "vote") return; hearts = pics.indices.map { i -> votes.values.count { it == i } }; val most = hearts.max(); if (most == 0) return p.over(points); best = hearts.indices.filter { hearts[it] == most }; for (id in best.map { pics[it].by }.toSet()) points[id] = (points[id] ?: 0) + 150; Tunes.play("win"); step = "best" }
  private val long get() = when (step) { "pick" -> 15.0; "draw" -> DRAW; "show" -> 6.0; "vote" -> 22.0; else -> 7.0 }
  private val voters get() = here.filter { w -> pics.any { it.by != w.id } }
  private var open = 0
  override fun clocks() { clock("main", "$turn$step", long) { when (step) { "pick" -> choose(0); "draw" -> keep(); "vote" -> elect(); "best" -> p.over(points); else -> next() } }
    // The one who draws has gone: the next one's turn.
    val g = (step == "pick" || step == "draw") && drawer?.here != true; clock("gone", "gone$turn$g", if (g) 6.0 else 0.0) { next() }
    val v = step == "vote" && voters.isNotEmpty() && voters.all { it.id in votes }; clock("voted", "voted$v", if (v) 0.8 else 0.0) { elect() }
    // Letters appear at half time and near the end.
    val l = left("main"); val o = if (step != "draw") 0 else if (l < DRAW * 0.25) 2 else if (l < DRAW * 0.5) 1 else 0; if (o != open) { open = o; p.soon() } }
  private fun hint(w: String): String { val l = w.codePoints().toArray(); return l.withIndex().joinToString("") { (i, c) -> val s = String(Character.toChars(c)); if (s == " " || open > 0 && i == 0 || open > 1 && l.size > 3 && i == l.size - 1) s else "_" } }
  override fun input(id: String, type: String, data: Any?) { val d = data as? JSONObject
    if (type == "vote" && step == "vote") { val k = d?.optString("who")?.toIntOrNull() ?: return; if (k in pics.indices && pics[k].by != id && p.players.any { it.id == id }) votes[id] = k; return }
    if (id == order[turn]) { if (type == "pick") { if (d?.optInt("turn", -1) == turn) choose(d.optInt("n")); return }; if (step != "draw") return
      if (type in setOf("ink", "fill", "undo", "redo", "clear")) { val s = JSONArray().put(type).put(data ?: JSONObject.NULL).toString(); if (s.length < 9000) p.log(s) }; val color = (d?.optInt("c") ?: 0).coerceIn(0, 15)
      when (type) { "ink" -> { val q = d?.optJSONArray("p") ?: return; if (q.length() > 400 || list.size > 900) return; val l0 = list.lastOrNull(); val v = FloatArray(q.length()) { q.optDouble(it, Double.NaN).toFloat() }; if (v.any { it.isNaN() }) return
          val l = if (d.optInt("new") != 0 || d.optBoolean("new") || l0 == null || !l0.line) { flush(); drawn = 0; gone.clear(); Ink.Mark(color, d.optInt("w").coerceIn(0, 3)).also { list.add(it) } } else l0; if (l.n < 4000) for (i in 0 until v.size / 2) l.add(v[i * 2].coerceIn(0f, Ink.W.toFloat()), v[i * 2 + 1].coerceIn(0f, Ink.H.toFloat())) }
        "fill" -> { val q = d?.optJSONArray("at") ?: return; val x = q.optDouble(0, Double.NaN).toFloat(); val y = q.optDouble(1, Double.NaN).toFloat(); if (x.isNaN() || y.isNaN()) return; flush(); val m = Ink.Mark(color, 0, fill = x to y); list.add(m); gone.clear(); drawn = 0; ink.one(m) }
        "undo" -> { if (list.isNotEmpty()) gone.add(list.removeAt(list.size - 1)); again() }; "redo" -> { if (gone.isNotEmpty()) list.add(gone.removeAt(gone.size - 1)); again() }; "clear" -> { list.add(Ink.Mark(0, 0, clear = true)); gone.clear(); again() } }
      return }
    if (type != "guess" || step != "draw" || id in right || d == null || d.optInt("turn", -1) != turn) return /* (about the picture before this one) */; val w = p.players.firstOrNull { it.id == id } ?: return; val text = d.optString("text").trim().take(30); if (text.isEmpty()) return
    val how = Typed.judge(word!!.all, text); if (how > 0) { p.tell(id, j("said" to if (how == 1) "close" else "no", "n" to System.currentTimeMillis())); chat.add(Said(w, text, 0, how == 1, n++)) } else { Tunes.play("yes"); val got = 100 + Math.round(left("main") / DRAW * 10).toInt() * 10 + if (right.isEmpty()) 30 else 0; right[id] = got; points[id] = (points[id] ?: 0) + got; val by = order[turn]; points[by] = (points[by] ?: 0) + Math.round(150f / max(1, guessers.size)); chat.add(Said(w, "", got, false, n++)); if (guessers.filter { it.here }.all { it.id in right }) keep() }
    while (chat.size > 5) chat.removeAt(0) }
  private fun who(id: String) = p.players.firstOrNull { it.id == id }
  override fun push() { val d = drawer; val voting = step == "vote" || step == "best"; val name = Party.own(d?.name); val q = Two("Which picture is the best?", "ما أجمل رسمة؟"); val w = word?.w
    val s = j("view" to if (step == "draw") "guess" else "wait", "key" to if (voting) step else "d$turn$step", "seconds" to long, "turn" to turn, "by" to (d?.name ?: Party.NOT)); val m = when { step == "pick" -> Two("$name is choosing a word…", "$name يختار كلمة…"); step == "show" -> Two("It was: ${w?.en}", "الكلمة: ${w?.ar}"); voting -> q; else -> null }; if (m != null) s.put("en", m.en).put("ar", m.ar) else if (w != null) s.put("blanks", Two(hint(w.en), hint(w.ar)).json())
    val each = HashMap<String, JSONObject>(); if (step == "vote") for (v in voters) each[v.id] = j("view" to "vote", "i" to "best", "self" to true, "picked" to votes[v.id]?.toString(), "q" to q, "players" to pics.withIndex().filter { it.value.by != v.id }.map { (i, x) -> val by = who(x.by); j("id" to "$i", "name" to "${Party.own(by?.name)} · ${say(x.word.w)}", "face" to (by?.face ?: ""), "color" to (by?.color ?: 0), "by" to x.by) })
    else { if (step == "draw") for ((id, k) in right) each[id] = j("view" to "good", "points" to k); if (d != null && step == "pick") each[d.id] = j("view" to "pick", "turn" to turn, "words" to options.map { it.w }); if (d != null && step == "draw" && w != null) each[d.id] = j("view" to "draw", "word" to w, "got" to right.size, "of" to guessers.size) }; p.push(s, each) }
  private val smooth = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG); private val at = RectF(); private val clip = Path()
  private fun sheet(b: Bitmap, round: Float): (Canvas, Float, Float) -> Unit = { c, w, h -> at.set(0f, 0f, w, h); clip.rewind(); clip.addRoundRect(at, round * Look.rem, round * Look.rem, Path.Direction.CW); c.save(); c.clipPath(clip); c.drawBitmap(b, null, at, smooth); c.restore() }
  override fun page(e: El): Unit = with(e) {
    if (step == "vote" || step == "best") { val wide = if (pics.size > 6) 24.0 else if (pics.size > 4) 28.0 else 33.0
      box("flex h-full flex-col justify-center") { text(t(if (step == "vote") "Which picture is the best? Vote on your phone" else "The best picture"), "mb-[2rem] text-center text-[3.2rem] font-bold")
        box("flex flex-wrap items-start justify-center gap-[2rem]") { for ((i, x) in pics.withIndex()) { val won = step == "best" && i in best; box { anim = Move("rise", "pic$i", i * 90)
          box("rounded-[1.2rem] bg-white w-[${wide}rem] h-[${wide * 0.75}rem] ${if (step == "best" && !won) "opacity-[0.35]" else ""} ${if (won) "scale-[1.06] ring-[0.5rem] ring-[#ffc93c]" else ""}") { paint = sheet(x.b, 1.2f) }
          box("mt-[1rem] flex items-center justify-center gap-[0.8rem] text-[1.6rem] font-semibold w-[${wide}rem]") { who(x.by)?.let { face(it, 2.8); text(it.name, "", auto = true) }; text(say(x.word.w), "text-white/60"); if (step == "best" && hearts[i] > 0) text("❤️ ${hearts[i]}", "font-bold text-accent").anim = Move("pop", "heart$i") } } } } }; return@with }
    box("flex h-full items-stretch gap-[3rem]") { val d = drawer
      box("flex min-w-0 flex-1 flex-col") {
        box("mb-[1.2rem] flex items-center gap-[1.2rem] text-[1.8rem] font-semibold") { if (d != null) face(d, 3.8); text(if (step == "pick") t("{name} is choosing a word…", "name" to Party.own(d?.name)) else if (step == "draw") t("{name} is drawing", "name" to Party.own(d?.name)) else t("It was"))
          val w = word?.let { say(it.w) } ?: ""; if (step == "show") text(w, "mx-auto text-[3.2rem] font-bold") else blanks(hint(w)); text("${secs("main")}", "tabular w-[6rem] text-end text-[2.6rem] font-bold text-accent") }
        box("relative flex min-h-0 flex-1 justify-center") { box("h-full aspect-[4/3] rounded-[1.4rem] bg-white") { paint = sheet(ink.page, 1.4f) } } }
      box("flex flex-col justify-between") { scores(ranked(p.players, points), right.keys.associateWith { "✅" } + (order[turn] to "✏️"))
        box("flex flex-col gap-[0.6rem]") { for (m in chat) box("flex items-center gap-[0.8rem] text-[1.5rem]") { anim = Move("rise", "chat${m.id}"); face(m.w, 2.6); text(if (m.got > 0) t("Got it! +{n}", "n" to m.got) else m.text + if (m.close) " · ${t("so close!")}" else "", if (m.got > 0) "font-bold text-accent" else "text-white/85", auto = true) } } } } }
  /** The letters of the word, as lines or as they are (Arabic ones keep standing alone). */
  private fun El.blanks(s: String) = box("mx-auto flex items-end gap-[0.9rem] text-[3.2rem] font-bold leading-none") { ltr = s.none { it in '\u0600'..'\u06ff' } && !ar; for (c in s.codePoints().toArray()) { val x = String(Character.toChars(c)); if (x == " ") box("w-[1.4rem]") else if (x == "_") box("h-[0.35rem] w-[1.9rem] rounded-full bg-white") else text(x) } }
  private companion object { const val DRAW = 80.0 }
}

/** Two teams pull, however many come. */
class Tug(p: Party) : Stage(p) {
  private val power = 5 + Math.random() * 2
  // An odd one out, or alone: the TV pulls along on the smaller side.
  private val seats = here.shuffled().mapIndexed { i, w -> w.copy(team = i % 2) }.let { if (it.size % 2 == 1) it + Who("bot0", if (ar) "برق" else "Barq", "🤖", 7, bot = true, team = 1) else it }
  private val members get() = seats.map { m -> p.players.firstOrNull { it.id == m.id }?.copy(team = m.team) ?: m }
  private var i = 0; private var step = "ready"; private val won = intArrayOf(0, 0); private var last = 0; private val taps = HashMap<String, Double>(); private var start = 0L; private var pull = 0f; private var shown = 0f; private var said = 9
  private val count get() = ceil(left("ready")).toInt() - 1
  private fun lead(): Double { val (a, b) = listOf(0, 1).map { k -> val l = seats.filter { it.team == k }; l.sumOf { taps[it.id] ?: 0.0 } / max(1, l.size) }; return b - a }
  private fun finish(d: Double) { if (step != "go") return; last = if (d == 0.0) (Math.random() * 2).toInt() else if (d > 0) 1 else 0; Tunes.play("win"); pull = if (last == 1) 1f else -1f; won[last]++; step = "won"; p.soon() }
  override fun begin() = p.reset()
  override fun clocks() { clock("ready", "r$i$step", if (step == "ready") (if (i > 0) 4.0 else 1.0) else 0.0) { Tunes.play("go"); taps.clear(); start = SystemClock.uptimeMillis(); pull = 0f; p.frame("{\"p\":0}"); step = "go" }
    val c = if (step == "ready") count else 0; if (c > 0 && c != said) { said = c; Tunes.play("ready"); p.soon() } else if (step != "ready") said = 9
    clock("main", "g$i$step", if (step == "go") LONG else if (step == "won") 4.0 else 0.0) { if (step == "go") finish(lead()) else if (won.max() >= 2) { val k = if (won[0] > won[1]) 0 else 1; p.over(seats.associate { it.id to if (it.team == k) 2 else 1 }, seats.filter { it.bot }, Two("${TEAMS[k].en} team won!", "فاز الفريق ${TEAMS[k].ar}!")) } else { i++; step = "ready"; pull = 0f } } }
  // The total so far, so nothing hangs on one message; and no more than thumbs can do.
  override fun input(id: String, type: String, data: Any?) { val d = data as? JSONObject ?: return; if (type != "pull" || d.optInt("i", -1) != i || step != "go" || seats.none { it.id == id }) return; val most = ((SystemClock.uptimeMillis() - start) / 1000.0 + 0.6) * 14; taps[id] = max(taps[id] ?: 0.0, min(d.optDouble("n", 0.0).let { if (it.isNaN()) 0.0 else it }, most)) }
  override val moving = true; private var beat = 0f
  override fun frame(at: Long, dt: Float) { shown += (pull - shown) * min(1f, dt * 9); if (step != "go") return; beat += dt; if (beat < 0.12f) return; beat = 0f; for (w in seats) if (w.bot) taps[w.id] = (taps[w.id] ?: 0.0) + (power + Math.random() * 3 - 1.5) * 0.12; val d = lead(); if (abs(d) >= FAR) return finish(d); pull = (d / FAR).toFloat(); p.frame("{\"p\":${pull.r2()}}") }
  override fun push() = p.push(j("view" to "wait", "key" to "t$i", "rope" to j("won" to won.toList(), "sides" to listOf(0, 1).map { k -> members.filter { it.team == k }.take(5).map { j("face" to it.face, "color" to Party.hex(Party.colorOf(it))) } }), "en" to "They're pulling! You're in the next one.", "ar" to "المنافسة جارية! ستشارك في القادمة."),
    seats.filter { !it.bot }.associate { w -> val good = last == w.team; w.id to if (step == "won") j("view" to "note", "good" to good, "emoji" to if (good) "💪" else "😅", "en" to if (good) "Your team won the round!" else "They won this round", "ar" to if (good) "فاز فريقك بالجولة!" else "فازوا بهذه الجولة") else j("view" to "pull", "i" to i, "team" to TEAMS[w.team], "color" to HEX[w.team], "go" to (step == "go"), "count" to if (step == "ready") max(0, count) else 0) })
  private fun El.side(k: Int, l: List<Who>) = box("flex min-w-0 flex-1 flex-col gap-[1rem] ${if (k == 1) "items-end" else "items-start"}") { box("flex items-center gap-[1rem] text-[2.8rem] font-extrabold ${if (k == 1) "text-[#7db3ff]" else "text-[#ff8d95]"}") { text(say(TEAMS[k])); text("★".repeat(won[k]), "text-[2.2rem]") }
    box("flex flex-wrap gap-[0.9rem] ${if (k == 1) "justify-end" else ""}") { for (w in l.filter { it.team == k }) box("flex items-center gap-[0.7rem] rounded-full bg-white/10 py-[0.4rem] pe-[1.4rem] ps-[0.4rem] text-[1.5rem] font-semibold") { face(w, 3.2); text(w.name, "", auto = true) } } }
  private val rope = Paint(Paint.ANTI_ALIAS_FLAG); private val sand = Grad(180f, intArrayOf(0xffe9c48d.toInt(), 0xffcf9d5b.toInt()), floatArrayOf(0f, 1f)); private val flag = Path()
  override fun page(e: El) = with(e) { val l = members; box("relative flex h-full flex-col justify-between") { ltr = true
    box("flex gap-[4rem]") { side(0, l); text(if (step == "go") "${secs("main")}" else "", "tabular pt-[0.4rem] text-[3rem] font-bold text-accent"); side(1, l) }
    box("relative h-[24rem] overflow-hidden rounded-[2rem]") { back = sand; box("absolute inset-0") { paint = { c, w, h -> val u = Look.rem; val q = Party.brush; q.style = Paint.Style.FILL; q.color = 0xccffffff.toInt(); c.drawRect(w / 2 - 0.25f * u, 0f, w / 2 + 0.25f * u, h, q); q.color = 0x80ffffff.toInt(); for (x in floatArrayOf(0.18f, 0.82f)) c.drawRect(w * x, 2 * u, w * x + 0.35f * u, h - 2 * u, q)
      c.save(); c.translate(w / 2 + shown.coerceIn(-1f, 1f) * 0.32f * w, h / 2); if (rope.shader == null) rope.shader = LinearGradient(0f, 0f, 1.7f * u, 1f * u, intArrayOf(0xff8a5a2b.toInt(), 0xff8a5a2b.toInt(), 0xffa9743d.toInt(), 0xffa9743d.toInt()), floatArrayOf(0f, 0.5f, 0.5f, 1f), Shader.TileMode.REPEAT); c.drawRect(-w, -0.55f * u, w, 0.55f * u, rope)
      flag.rewind(); flag.moveTo(-1.7f * u, -1.2f * u); flag.lineTo(1.7f * u, -1.2f * u); flag.lineTo(1.7f * u, 5.8f * u); flag.lineTo(0f, 4.1f * u); flag.lineTo(-1.7f * u, 5.8f * u); flag.close(); q.color = 0xffd8434c.toInt(); c.drawPath(flag, q)
      val t = SystemClock.uptimeMillis() % 1000000; for (k in 0..1) for ((n, x) in l.filter { it.team == k }.take(4).withIndex()) { c.save(); val far = (0.18f * w + (3.2f + n * 7.4f) * u) * if (k == 0) -1 else 1; c.translate(far, 0f); if (step == "go" && !p.still) { val g = Moves.swing((t + n * 90).toFloat(), 320f); c.rotate(-3 + 6 * g, 0f, 2.5f * u); c.translate(0f, 6.4f * u * (0.02f - 0.07f * g)) }; q.color = 0xe6ffffff.toInt(); c.drawCircle(0f, 0f, 3.5f * u, q); q.color = Party.colorOf(x); c.drawCircle(0f, 0f, 3.2f * u, q); Party.emoji(c, x.face, 0f, 0f, 3.6f * u); c.restore() }; c.restore() } } }
    box("flex h-[7rem] justify-center") { text(if (step == "ready") (if (count > 0) "$count" else t("Go!")) else if (step == "won") t("{team} wins the round!", "team" to say(TEAMS[last])) else t("Tap as fast as you can"), "text-[3.4rem] font-extrabold", auto = true) } } }.let {}
  private companion object { val TEAMS = listOf(Two("Red", "الأحمر"), Two("Blue", "الأزرق")); val HEX = listOf("#d8434c", "#2f74d0"); const val LONG = 25.0; const val FAR = 26.0 }
}

/** The camels run by themselves; everyone jumps over what's in the way. A jump at just the right moment gives a sprint, a bush costs time. */
class Race(p: Party) : Stage(p) {
  private class Bush(val at: Float, val e: String); private class Camel(val bot: Double) { var t = 0f; var x = 0f; var up = -9f; var down = 0f; var fast = 0f; var next = 0; var plan = -1; var end = 0L; var at = 0f; var fell = 0 }
  private val grid = here.let { l -> if (l.size > 1) l else l + listOf(Who("bot0", if (ar) "برق" else "Barq", "🤖", 4, bot = true), Who("bot1", if (ar) "ريح" else "Reeh", "🤖", 5, bot = true)) }
  private val riders get() = grid.map { m -> p.players.firstOrNull { it.id == m.id } ?: m }
  private val run = LinkedHashMap<String, Camel>().also { m -> for (w in grid) m[w.id] = Camel(if (!w.bot) 0.0 else if (w.id == "bot0") 0.78 else 0.88) }
  // Closer together towards the end.
  private val bushes = ArrayList<Bush>().also { l -> var at = 34f; while (at < LONG - 22) { l.add(Bush(at, THINGS[(Math.random() * 4).toInt()])); at += 17 + Math.random().toFloat() * 14 - at / LONG * 5 } }
  private val places = ArrayList<String>(); private var sent = 0L
  override fun begin() { p.reset(); Tunes.play("go") }
  override val moving = true
  // When it was pressed, by the TV's clock: the way here doesn't count (up to a point).
  override fun input(id: String, type: String, data: Any?) { val c = run[id] ?: return; if (type != "jump") return; val ago = ((System.currentTimeMillis() - ((data as? JSONObject)?.optLong("at", 0L)?.takeIf { it > 0 } ?: System.currentTimeMillis())) / 1000f).coerceIn(0f, LATE); if (c.t - ago < c.up + AIR * 0.92f || c.t < c.down) return; c.up = c.t - ago }
  override fun frame(at: Long, dt: Float) { for ((id, c) in run) { c.t += dt; if (c.end > 0) continue; val v = SPEED * if (c.t < c.down) 0.3f else if (c.t < c.fast) 1.32f else 1f; c.x += v * dt
      // The time each bush was reached is noted; judged a moment later, when presses have come in.
      val b = bushes.getOrNull(c.next); if (b != null && c.x >= b.at && c.at == 0f) c.at = c.t; if (c.bot > 0 && b != null && c.plan != c.next && b.at - c.x < v * 0.36f) { c.plan = c.next; if (Math.random() < c.bot) c.up = c.t }
      if (c.at > 0 && c.t - c.at >= if (c.bot > 0) 0.05f else LATE * 0.7f) { val air = c.at - c.up; if (air in 0.02f..AIR * 0.94f) { if (abs(air - AIR / 2) < 0.12f) c.fast = c.t + 1.1f } else { c.down = c.t + 0.9f; c.fast = 0f; c.fell++; p.soon() }; c.at = 0f; c.next++ }
      if (c.x >= LONG) { c.x = LONG; c.end = at; places.add(id); if (places.size == 1) Tunes.play("win"); p.soon() } }
    if (at - sent >= 45) { sent = at; p.frame("{\"t\":${System.currentTimeMillis()},\"r\":[${run.values.joinToString(",") { c -> "[${c.x.r2()},${if (c.end > 0) 0.0 else (SPEED * if (c.t < c.down) 0.3f else if (c.t < c.fast) 1.32f else 1f).r2()},${if (c.t < c.down) 1 else if (c.t < c.fast) 2 else 0}]" }}]}") } }
  override fun clocks() { val done = places.size >= max(1, grid.size - 1); clock("main", "end${places.isNotEmpty()}$done", if (done) 2.5 else if (places.isNotEmpty()) 9.0 else 100.0) { val rest = grid.map { it.id }.filter { it !in places }.sortedByDescending { run[it]!!.x }; p.over((places + rest).withIndex().associate { it.value to grid.size - it.index }, grid.filter { it.bot }) } }
  override fun push() = p.push(j("view" to "wait", "key" to "race", "race" to j("long" to LONG.toInt(), "air" to 0.72, "bushes" to bushes.map { listOf(it.at.r1(), it.e) }, "who" to riders.map { j("id" to it.id, "face" to it.face, "color" to Party.hex(Party.colorOf(it))) }), "en" to "A race is on. You're in the next one.", "ar" to "السباق جارٍ. ستشارك في السباق القادم."), grid.filter { !it.bot }.associate { w -> w.id to j("view" to "jump", "key" to "race", "fell" to run[w.id]!!.fell, "place" to places.indexOf(w.id) + 1) })
  private val sand = Grad(180f, intArrayOf(0xffefcf98.toInt(), 0xffd3a263.toInt()), floatArrayOf(0f, 1f)); private val dash = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = 0x8cffffff.toInt() }
  override fun page(e: El) = with(e) { val l = riders; val tall = min(13.0, 54.0 / l.size); box("relative flex h-full flex-col justify-center") { ltr = true
    box("relative shrink-0 overflow-hidden rounded-[1.6rem] h-[${tall * l.size}rem]") { back = sand; box("absolute inset-0") { paint = { c, w, _ -> track(c, w, l, tall.toFloat()) } }
      for ((i, w) in l.withIndex()) { text(w.name, "absolute start-[1.2rem] top-[${(i + 0.08) * tall}rem] max-w-[16rem] truncate rounded-full bg-black/30 px-[0.9rem] font-extrabold text-[${max(1.0, min(1.5, tall * 0.18))}rem]", auto = true); val k = places.indexOf(w.id); if (k >= 0) box("absolute right-[1.4rem] top-[${i * tall}rem] flex h-[${tall}rem] items-center") { text(listOf("🥇", "🥈", "🥉").getOrElse(k) { "${k + 1}" }, "text-[3.4rem]").anim = Move("pop", "pl${w.id}") } } }
    box("mt-[1.6rem] flex justify-center") { text(t("Jump at the right moment. A perfect jump gives a sprint!"), "text-[1.6rem] text-white/75", auto = true) } } }.let {}
  private fun track(c: Canvas, w: Float, l: List<Who>, tall: Float) { val u = Look.rem; val q = Party.brush; q.style = Paint.Style.FILL; val first = run.values.maxOf { it.x }; dash.strokeWidth = 0.16f * u; if (dash.pathEffect == null) dash.pathEffect = android.graphics.DashPathEffect(floatArrayOf(0.8f * u, 0.6f * u), 0f)
    for ((i, m) in l.withIndex()) { val r = run[m.id] ?: continue; val y0 = i * tall * u; c.save(); c.clipRect(0f, y0, w, y0 + tall * u); c.translate(0f, y0); if (i > 0) c.drawLine(0f, 0f, w, 0f, dash)
      val x = max(9f, 58 - (first - r.x) * 0.8f); val road = x + tall * 0.36f - r.x; val base = tall * 0.92f; val s = tall * 0.34f
      for (b in bushes) { val bx = b.at + road; if (bx < -4 || bx * u > w + 4 * u) continue; Party.emoji(c, b.e, bx * u, (base - s * 0.5f) * u, s * u) }
      val fx = LONG + road; if (fx * u < w + 3 * u) for (a in 0..1) for (b in 0..(tall / 1.2f).toInt()) { q.color = if ((a + b) % 2 == 0) Color.WHITE else 0xff222222.toInt(); c.drawRect((fx + a * 1.2f) * u, b * 1.2f * u, (fx + a * 1.2f + 1.2f) * u, (b + 1) * 1.2f * u, q) }
      val k = (r.t - r.up) / AIR; val jump = if (k > 0 && k < 1) -4 * k * (1 - k) else 0f; val z = tall * 0.6f; val turn = if (r.t < r.down) 14f else if (jump != 0f) -8 * (1 - 2 * k) else 0f
      c.save(); c.translate((x + z * 0.6f) * u, (tall * 0.94f - z / 2 + jump * tall * 0.34f) * u); c.rotate(turn)
      if (r.t < r.fast) { q.color = 0x66ffffff; for (a in 0..2) c.drawRoundRect((-z * 0.9f - a * 0.5f) * u, (-z * 0.2f + a * z * 0.2f) * u, (-z * 0.55f) * u, (-z * 0.2f + a * z * 0.2f + 0.25f) * u, 0.2f * u, 0.2f * u, q) }
      c.save(); c.scale(-1f, 1f); Party.emoji(c, "🐪", 0f, 0f, z * u); c.restore(); val f = tall * 0.16f; val fy = -z * 0.5f + f - z * 0.14f; val dx = -z * 0.1f; q.color = Color.WHITE; c.drawCircle(dx * u, fy * u, (f + 0.2f) * u, q); q.color = Party.colorOf(m); c.drawCircle(dx * u, fy * u, f * u, q); Party.emoji(c, m.face, dx * u, fy * u, f * 1.12f * u); c.restore(); c.restore() } }
  private companion object { const val LONG = 560f; const val SPEED = 13.5f; const val AIR = 0.72f; const val LATE = 0.3f; val THINGS = listOf("🌵", "🪨", "🌿", "🌵") }
}

/** A real cube: it's thrown, turns over a few times and lands on its number. */
class Die {
  private var roll = -1; private var at = 0L; private val turn = PathInterpolator(0.16f, 0.66f, 0.3f, 1f); private val up = PathInterpolator(0.2f, 0.7f, 0.5f, 1f); private val fall = PathInterpolator(0.5f, 0f, 0.9f, 0.5f)
  private val m = Matrix(); private val q = Paint(Paint.ANTI_ALIAS_FLAG); private val src = FloatArray(8); private val dst = FloatArray(8)
  /** [n]: what it shows; [rolls]: a number that changes with each throw; [idle]: waiting to be thrown. True: it still moves. */
  fun draw(c: Canvas, s: Float, n: Int, rolls: Int, idle: Boolean): Boolean { val now = SystemClock.uptimeMillis(); if (rolls != roll) { roll = rolls; at = now }; val t = if (idle || rolls == 0) 1f else min(1f, (now - at) / 1150f)
    var ax = -20f; var ay = -24f; var tx = 0f; var ty = 0f; var z = 0.8f; var sx = 0f; var sw = 1f; var sa = 1f
    if (idle) { val g = Moves.swing((now % 1000000).toFloat(), 1700f); ty = 0.03f - 0.1f * g; ax = -20 - 6 * g; ay = -36 + 28 * g } else if (t < 1) { val k = KEYS.indexOfLast { it[0] <= t }.coerceIn(0, KEYS.size - 2); val a = KEYS[k]; val b = KEYS[k + 1]; var g = (t - a[0]) / (b[0] - a[0]); if (k == 0 || k == 2) g = up.getInterpolation(g) else if (k == 1 || k == 3) g = fall.getInterpolation(g); tx = a[1] + (b[1] - a[1]) * g; ty = a[2] + (b[2] - a[2]) * g; z = a[3] + (b[3] - a[3]) * g; val high = min(1f, max(0f, -ty) / 0.78f); sx = tx; sw = 1 - 0.5f * high; sa = 1 - 0.75f * high }
    // Its shadow.
    q.shader = null; q.style = Paint.Style.FILL; c.save(); c.translate(s / 2 + sx * s, s * 0.98f); c.scale(sw * 0.44f * s, sw * 0.1f * s); q.shader = RadialGradient(0f, 0f, 1f, 0x80000000.toInt(), 0, Shader.TileMode.CLAMP); q.alpha = (255 * sa).toInt(); c.drawCircle(0f, 0f, 1f, q); q.shader = null; q.alpha = 255; c.restore()
    val (rx, ry) = TO[n.coerceIn(1, 6) - 1]; val g = turn.getInterpolation(t); val cx = rx - 900f * (1 - g); val cy = ry + 720f * (1 - g); val h = s / 2; val d = s * 6
    fun put(x: Float, y: Float, w: Float, f: FloatArray, o: Int, out: FloatArray): Float { var p0 = x; var p1 = y; var p2 = w; fun ry(a: Float) { val r = a * RAD; val u = p0 * cos(r) + p2 * sin(r); p2 = -p0 * sin(r) + p2 * cos(r); p0 = u }; fun rx(a: Float) { val r = a * RAD; val u = p1 * cos(r) - p2 * sin(r); p2 = p1 * sin(r) + p2 * cos(r); p1 = u }
      ry(f[1]); rx(f[0]); ry(cy); rx(cx); p0 *= z; p1 *= z; p2 *= z; ry(ay); rx(ax); val k = d / (d - p2); out[o * 2] = h + (p0 + tx * s) * k; out[o * 2 + 1] = h + (p1 + ty * s) * k; return p2 }
    for (f in 1..6) { val e = FACES[f - 1]; put(-h, -h, h, e, 0, dst); put(h, -h, h, e, 1, dst); put(h, h, h, e, 2, dst); put(-h, h, h, e, 3, dst); if ((dst[2] - dst[0]) * (dst[5] - dst[1]) - (dst[3] - dst[1]) * (dst[4] - dst[0]) <= 0) continue
      src[2] = s; src[4] = s; src[5] = s; src[7] = s; m.setPolyToPoly(src, 0, dst, 0, 4); c.save(); c.concat(m); side(c, s, f); c.restore() }
    return idle || t < 1 }
  private fun side(c: Canvas, s: Float, f: Int) { q.color = 0xffddd3c1.toInt(); c.drawRect(0f, 0f, s, s, q); q.color = Color.BLACK; q.shader = RadialGradient(s * 0.34f, s * 0.28f, s * 0.95f, intArrayOf(Color.WHITE, Color.WHITE, 0xfff7f3ea.toInt(), 0xffe6dece.toInt()), floatArrayOf(0f, 0.2f, 0.62f, 1f), Shader.TileMode.CLAMP); val i = s * 0.025f; c.drawRoundRect(i, i, s - i, s - i, s * 0.18f, s * 0.18f, q); q.shader = null
    val cell = s * 0.74f / 3; for (k in PIPS[f - 1]) { val x = s * 0.13f + (k % 3 + 0.5f) * cell; val y = s * 0.13f + (k / 3 + 0.5f) * cell; val r = cell * 0.37f * if (f == 1) 1.35f else 1f; q.color = if (f == 1) 0xffc81e2b.toInt() else 0xff15151b.toInt(); c.drawCircle(x, y, r, q); q.color = if (f == 1) 0x66ff9a92 else 0x445a5a68; c.drawCircle(x - r * 0.25f, y - r * 0.3f, r * 0.45f, q) } }
  private companion object { const val RAD = (PI / 180).toFloat(); val PIPS = listOf(listOf(4), listOf(0, 8), listOf(0, 4, 8), listOf(0, 2, 6, 8), listOf(0, 2, 4, 6, 8), listOf(0, 2, 3, 5, 6, 8))
    // Where each side is on the cube, and how the cube is turned so that it faces us: [x, y] in degrees.
    val FACES = listOf(floatArrayOf(0f, 0f), floatArrayOf(90f, 0f), floatArrayOf(0f, 90f), floatArrayOf(0f, -90f), floatArrayOf(-90f, 0f), floatArrayOf(0f, 180f)); val TO = listOf(0f to 0f, -90f to 0f, 0f to -90f, 0f to 90f, 90f to 0f, 0f to 180f)
    val KEYS = listOf(floatArrayOf(0f, -0.9f, 0.3f, 0.62f), floatArrayOf(0.32f, -0.26f, -0.78f, 1.02f), floatArrayOf(0.58f, 0f, 0.04f, 0.8f), floatArrayOf(0.72f, 0.04f, -0.2f, 0.85f), floatArrayOf(0.86f, 0.01f, 0.02f, 0.8f), floatArrayOf(0.93f, 0f, -0.04f, 0.81f), floatArrayOf(1f, 0f, 0f, 0.8f)) }
}

/** Ludo's rules. A piece is -1 at home base, 0-50 on the way round (from its own start), 51-55 on its last stretch, 56 finished. */
object LudoRules {
  const val HOME = 56; val START = intArrayOf(0, 13, 26, 39); val SAFE = intArrayOf(0, 8, 13, 21, 26, 34, 39, 47)
  private fun line(a: Int, b: Int, f: (Int) -> Pair<Int, Int>) = (if (b >= a) a..b else a downTo b).map(f)
  /** The 52 squares as (column, row) on a 15 × 15 board, from the first seat's start. */
  val PATH: List<Pair<Int, Int>> = line(1, 5) { it to 6 } + line(5, 0) { 6 to it } + (7 to 0) + line(0, 5) { 8 to it } + line(9, 14) { it to 6 } + (14 to 7) + line(14, 9) { it to 8 } + line(9, 14) { 8 to it } + (7 to 14) + line(14, 9) { 6 to it } + line(5, 0) { it to 8 } + (0 to 7) + (0 to 6)
  private val BASE = listOf(1.5f to 2.5f, 10.5f to 2.5f, 10.5f to 11.5f, 1.5f to 11.5f); private val END = listOf(6.1f to 7f, 7f to 6.1f, 7.9f to 7f, 7f to 7.9f)
  fun square(seat: Int, at: Int) = if (at in 0..50) (START[seat] + at) % 52 else -1
  /** Where piece [n] of a seat stands. */
  fun place(seat: Int, at: Int, n: Int): Pair<Float, Float> = when { at < 0 -> BASE[seat].first + n % 2 * 2 to BASE[seat].second + n / 2 * 2; at <= 50 -> PATH[square(seat, at)].let { it.first.toFloat() to it.second.toFloat() }
    at < HOME -> { val i = at - 51; when (seat) { 0 -> 1f + i to 7f; 1 -> 7f to 1f + i; 2 -> 13f - i to 7f; else -> 7f to 13f - i } }; else -> { val o = (n - 1.5f) * 0.18f; END[seat].let { (x, y) -> if (seat % 2 == 0) x to y + o else x + o to y } } }
  /** Which of a seat's pieces can move with this die. */
  fun movable(l: List<Int>, die: Int) = l.indices.filter { val at = l[it]; at != HOME && if (at < 0) die == 6 else at + die <= HOME }
  class Moved(val pieces: Map<Int, List<Int>>, val hit: List<Pair<Int, Int>>, val again: Boolean)
  fun move(all: Map<Int, List<Int>>, seat: Int, n: Int, die: Int): Moved { val from = all[seat]!![n]; val to = if (from < 0) 0 else from + die; val next = LinkedHashMap(all); next[seat] = all[seat]!!.mapIndexed { i, at -> if (i == n) to else at }; val hit = ArrayList<Pair<Int, Int>>(); val sq = square(seat, to)
    if (sq >= 0 && sq !in SAFE) for ((s, l) in all) if (s != seat) next[s] = l.mapIndexed { i, at -> if (square(s, at) != sq) at else { hit.add(s to i); -1 } }; return Moved(next, hit, die == 6 || hit.isNotEmpty() || to == HOME) }
  /** What the TV plays for someone who isn't there. */
  fun choose(all: Map<Int, List<Int>>, seat: Int, options: List<Int>, die: Int): Int = options.maxByOrNull { n -> val at = all[seat]!![n]; val r = move(all, seat, n, die); val to = r.pieces[seat]!![n]; val sq = square(seat, to); r.hit.size * 60 + (if (to == HOME) 50 else 0) + (if (at < 0) 40 else 0) + (if (sq >= 0 && sq in SAFE) 15 else 0) + to / 10.0 } ?: 0
}

/** For up to four. The TV fills in when someone is alone. */
class Ludo(p: Party) : Stage(p) {
  private val R = LudoRules; private class Seat(val w: Who, val seat: Int)
  // Alone: two of the TV's own play along. Two people sit opposite each other.
  private val places: List<Seat>; init { val l = ArrayList(here.take(4)); val free = (0..15).filter { c -> l.none { it.color == c } }; if (l.size == 1) { l.add(Who("bot0", if (ar) "صقر" else "Saqr", "🤖", free[0], bot = true)); l.add(Who("bot1", if (ar) "ريم" else "Reem", "🤖", free[1], bot = true)) }; val at = if (l.size == 2) listOf(0, 2) else listOf(0, 1, 2, 3); places = l.mapIndexed { i, w -> Seat(w, at[i]) } }
  private val seats get() = places.map { m -> Seat(p.players.firstOrNull { it.id == m.w.id } ?: m.w, m.seat) }
  private var turn = 0; private var step = "roll"; private var die = 0; private var sixes = 0; private var n = 0; private var rolls = 0; private var note: Pair<String, String>? = null; private var pieces: Map<Int, List<Int>> = places.associate { it.seat to listOf(-1, -1) }; private var piece = 0; private var walk = -9
  private val who get() = places[turn]; private val robot get() = who.w.bot || p.players.firstOrNull { it.id == who.w.id }?.here != true
  // Two pieces on the same square are the same choice.
  private val options: List<Int> get() = if (step != "choose") emptyList() else { val l = pieces[who.seat]!!; R.movable(l, die).distinctBy { l[it] } }
  private fun pass(again: Boolean) { if (!again) { turn = (turn + 1) % places.size; sixes = 0 }; step = "roll"; n++ }
  private fun roll() { if (step != "roll") return; Tunes.play("roll"); die = 1 + java.security.SecureRandom().nextInt(6); step = "rolling"; rolls++; sixes = if (die == 6) sixes + 1 else 0; note = null; n++ }
  private fun play(k: Int) { if (step != "choose" || k !in R.movable(pieces[who.seat]!!, die)) return; step = "moving"; piece = k; walk = pieces[who.seat]!![k]; beat = 0f; n++ }
  private fun land() { val r = R.move(pieces, who.seat, piece, die); walk = -9; pieces = r.pieces; if (r.hit.isNotEmpty()) { Tunes.play("hit"); note = seats[turn].w.name to seats.first { it.seat == r.hit[0].first }.w.name }; if (r.pieces[who.seat]!!.all { it == R.HOME }) { step = "over"; n++ } else { if (r.pieces[who.seat]!![piece] == R.HOME) Tunes.play("yes"); pass(r.again) }; p.soon() }
  private val wait get() = when (step) { "roll" -> if (robot) 1.0 else 30.0; "rolling" -> 1.3; "choose" -> if (robot || options.size < 2) 0.45 else 25.0; "stuck" -> 1.1; "over" -> 1.5; else -> 0.0 }
  override fun clocks() = clock("main", "$n$step$robot", wait) { when (step) { "roll" -> roll(); "rolling" -> step = if (sixes == 3 || R.movable(pieces[who.seat]!!, die).isEmpty()) "stuck" else "choose"; "stuck" -> pass(die == 6 && sixes < 3); "choose" -> options.let { play(if (it.size < 2) it[0] else R.choose(pieces, who.seat, it, die)) }; else -> p.over(places.associate { m -> m.w.id to pieces[m.seat]!!.sumOf { it + 1 } }, places.filter { it.w.bot }.map { it.w }) } }
  override val moving get() = step == "moving" || gliding; private var beat = 0f; private var gliding = false
  override fun frame(at: Long, dt: Float) { if (step != "moving") return; beat += dt; if (beat < 0.17f) return; beat = 0f; val from = pieces[who.seat]!![piece]; val to = if (from < 0) 0 else from + die; if (walk == to) land() else walk++ }
  // (n: the moment it was asked, so a press that was held up can't act on a later turn.)
  override fun input(id: String, type: String, data: Any?) { val d = data as? JSONObject ?: return; if (id != who.w.id || d.optInt("n", -1) != n) return; if (type == "roll") roll() else if (type == "piece") play(d.optInt("piece", -1)) }
  override fun push() { val s = seats; val me = s[turn]; val o = options; val name = Party.own(me.w.name)
    p.push(j("view" to "wait", "board" to j("path" to R.PATH.map { listOf(it.first, it.second) }, "safe" to R.SAFE.toList(), "seats" to s.map { j("seat" to it.seat, "color" to Party.hex(Party.colorOf(it.w)), "face" to it.w.face) }, "pieces" to s.flatMap { q -> pieces[q.seat]!!.mapIndexed { k, at -> val (x, y) = R.place(q.seat, at, k); listOf(x.r2(), y.r2(), Party.hex(Party.colorOf(q.w)), k + 1, if (q === me && k in o) 1 else 0) } }), "rolls" to rolls, "idle" to (step == "roll"), "die" to if (die == 0) null else die, "key" to "l$turn", "en" to "$name's turn", "ar" to "دور $name"),
      if (me.w.bot) emptyMap() else mapOf(me.w.id to if (step == "roll") j("key" to "l$n", "n" to n, "view" to "roll") else if (step == "choose" && o.size > 1) j("key" to "l$n", "n" to n, "view" to "piece", "die" to die, "options" to o, "pieces" to pieces[me.seat]) else j("key" to "l$n", "n" to n, "view" to "die"))) }
  override fun page(e: El) = with(e) { val s = seats; val me = s[turn]; val o = options; box("flex h-full items-center justify-center gap-[5rem]") { ltr = true
    box("h-[52rem] w-[52rem] shrink-0 rounded-[1.4rem] bg-[#fbf6ea]") { paint = { c, w, _ -> board(c, w, s, o) } }
    box("flex w-[34rem] flex-col gap-[2rem]") {
      box("flex items-center gap-[3rem]") { box("h-[11rem] w-[11rem] shrink-0") { val v = die; val r = rolls; val idle = step == "roll"; paint = { c, w, _ -> if (cube.draw(c, w, v, r, idle)) a.spin() } }
        box("min-w-0 flex-1") { text(t("{name}'s turn", "name" to Party.own(me.w.name)), "text-[2.6rem] font-bold leading-tight"); val late = if (!robot && wait > 10 && left("main") < 10) " · ${secs("main")}" else { p.count(0); "" }
          text((if (sixes == 3) t("Three sixes: turn lost") else if (step == "roll") (if (robot) "" else t("Roll on your phone")) else if (step == "stuck") t("No move") else if (step == "choose" && o.size > 1) t("Choose a piece on your phone") else "") + late + " ", "mt-[0.4rem] text-[1.5rem] text-white/70") } }
      for ((i, q) in s.withIndex()) box("flex items-center gap-[1.2rem] rounded-full py-[0.6rem] pe-[2rem] ps-[0.7rem] ${if (i == turn) "bg-white/20 ring-[0.2rem] ring-white" else "bg-white/8"}") { face(q.w, 3.8); text(q.w.name, "min-w-0 flex-1 truncate text-start text-[1.7rem] font-semibold"); text(pieces[q.seat]!!.joinToString("") { if (it == R.HOME) "★" else "·" }, "text-[1.7rem] tracking-widest") }
      text(note?.let { (x, y) -> t("{name} sent {other} back!", "name" to Party.own(x), "other" to Party.own(y)) } ?: " ", "min-h-[2.4rem] text-[1.6rem] font-semibold text-accent") } } }.let {}
  private val cube = Die(); private class Way(var x: Float, var y: Float) { var fx = x; var fy = y; var t = 0L }; private val ways = HashMap<String, Way>(); private val tri = Path()
  private fun board(c: Canvas, w: Float, s: List<Seat>, o: List<Int>) { val q = Party.brush; q.style = Paint.Style.FILL; c.save(); val k = w / 15.2f; c.scale(k, k); c.translate(0.1f, 0.1f); fun box(x: Float, y: Float, z: Float, r: Float, col: Int) { q.color = col; c.drawRoundRect(x, y, x + z, y + z, r, r, q) }
    for (m in s) { val col = Party.colorOf(m.w); val (bx, by) = listOf(0f to 0f, 9f to 0f, 9f to 9f, 0f to 9f)[m.seat]; box(bx + 0.15f, by + 0.15f, 5.7f, 0.8f, col); box(bx + 0.95f, by + 0.95f, 4.1f, 0.6f, 0xebffffff.toInt()); for (i in 0..4) { val (x, y) = R.place(m.seat, 51 + i, 0); box(x + 0.04f, y + 0.04f, 0.92f, 0.12f, col) }; val (sx, sy) = R.PATH[R.START[m.seat]]; box(sx + 0.04f, sy + 0.04f, 0.92f, 0.12f, col)
      val t = TRI[m.seat]; tri.rewind(); tri.moveTo(t[0], t[1]); tri.lineTo(7.5f, 7.5f); tri.lineTo(t[2], t[3]); tri.close(); q.color = col; c.drawPath(tri, q); Party.emoji(c, m.w.face, bx + 3, by + 3, 1.7f, 0.35f) }
    q.style = Paint.Style.STROKE; q.strokeWidth = 0.05f; q.color = 0xffc9b48c.toInt(); for ((x, y) in R.PATH) c.drawRoundRect(x + 0.04f, y + 0.04f, x + 0.96f, y + 0.96f, 0.12f, 0.12f, q); q.style = Paint.Style.FILL
    for (i in R.SAFE) { val (x, y) = R.PATH[i]; c.save(); c.translate(x + 0.5f, y + 0.5f); c.scale(0.02f, 0.02f); q.color = if (s.any { R.START[it.seat] == i }) Color.WHITE else 0xffc9b48c.toInt(); c.drawPath(STAR, q); c.restore() }
    // Pieces on the same square stand a little apart.
    class Spot(val m: Seat, val n: Int, val x: Float, val y: Float); val me = places[turn].seat; val all = s.flatMap { m -> pieces[m.seat]!!.mapIndexed { n, at0 -> val at = if (step == "moving" && m.seat == me && n == piece && walk != -9) walk else at0; val (x, y) = R.place(m.seat, at, n); Spot(m, n, x, y) } }; val now = SystemClock.uptimeMillis(); var still = true; var glow = false
    for (z in all) { val same = all.filter { it.x == z.x && it.y == z.y }; val off = if (same.size > 1) (same.indexOf(z) - (same.size - 1) / 2f) * 0.3f else 0f; val tx = z.x + 0.5f + off; val ty = z.y + 0.5f; val v = ways.getOrPut("${z.m.seat}-${z.n}") { Way(tx, ty) }; fun g() = min(1f, (now - v.t) / 160f).let { 1 - (1 - it) * (1 - it) }
      if (v.x != tx || v.y != ty) { val e = g(); v.fx += (v.x - v.fx) * e; v.fy += (v.y - v.fy) * e; v.x = tx; v.y = ty; v.t = now }; val e = g(); if (e < 1) still = false; val x = v.fx + (v.x - v.fx) * e; val y = v.fy + (v.y - v.fy) * e; val can = z.m.seat == me && step == "choose" && z.n in o && o.size > 1; if (can) glow = true
      c.save(); c.translate(x, y); if (can) { val b = 1 + 0.28f * Moves.swing((now % 1000000).toFloat(), 700f); c.scale(b, b) }; q.color = 0x33000000; c.drawCircle(0f, 0.07f, 0.44f, q); q.color = Color.WHITE; c.drawCircle(0f, 0f, 0.465f, q); q.color = Party.colorOf(z.m.w); c.drawCircle(0f, 0f, 0.375f, q); c.scale(0.01f, 0.01f); Party.label(c, "${z.n + 1}", 0f, 0f, 50f, 800); c.restore() }
    c.restore(); gliding = !still; if (!still || glow) a.spin() }
  private companion object { val TRI = listOf(floatArrayOf(6f, 6f, 6f, 9f), floatArrayOf(6f, 6f, 9f, 6f), floatArrayOf(9f, 6f, 9f, 9f), floatArrayOf(6f, 9f, 9f, 9f)); val STAR = Path().apply { for (i in 0..9) { val a = -PI.toFloat() / 2 + i * PI.toFloat() / 5; val r = if (i % 2 == 0) 16f else 6.6f; if (i == 0) moveTo(cos(a) * r, sin(a) * r) else lineTo(cos(a) * r, sin(a) * r) }; close() } }
}
