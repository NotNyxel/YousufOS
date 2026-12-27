package com.nyxel.yousufos.nest

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.os.SystemClock
import org.json.JSONObject
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Someone on the field. */
class Body(val id: String, val bot: Boolean, val team: Int, var x: Float, var y: Float, val r: Float) {
  var vx = 0f; var vy = 0f; var jx = 0f; var jy = 0f; var fast = 1f; var out = false; var fixed = false; var next = 0f; var since = 0f; var safe = 0f; var turn = 0f; var gx = 0f; var gy = 0f; var goneAt = 0L
  fun far(o: Body) = hypot(o.x - x, o.y - y)
  fun aim(tx: Float, ty: Float, k: Float = 1f) { val d = hypot(tx - x, ty - y).let { if (it == 0f) 1f else it }; jx = (tx - x) / d * k; jy = (ty - y) / d * k }
  fun rest() { jx = 0f; jy = 0f }
  fun walls() { if (x < r) { x = r; vx = abs(vx) * 0.5f }; if (x > Arena.W - r) { x = Arena.W - r; vx = -abs(vx) * 0.5f }; if (y < r) { y = r; vy = abs(vy) * 0.5f }; if (y > Arena.H - r) { y = Arena.H - r; vy = -abs(vy) * 0.5f } }
}

/** Games where everyone runs about on the TV at once, with the phone as a joystick: the field, how bodies move and bump, and the drawing. Each game adds its own rules. */
abstract class Arena(p: Party, private val kind: String, private val speed: Float, private val grip: Float, private val bounce: Float = 0.5f) : Stage(p) {
  lateinit var seats: List<Who>; val bodies = LinkedHashMap<String, Body>(); var r = 2f; var time = 0f
  /** Who's in it. Someone alone gets three of the TV's own to play with. */
  fun sit(big: Float = 1f, most: Float = 99f, more: (List<Who>) -> List<Who> = { it }) { val l = ArrayList(here); val bots = if (l.size == 1) 3 else 0; val free = (0..15).filter { c -> l.none { it.color == c } }; for (i in 0 until bots) l.add(Who("bot$i", NAMES[i].let { if (ar) it.ar else it.en }, "🤖", free[i], bot = true)); seats = more(l); r = min(most, sizeFor(seats.size)) * big; seats.forEachIndexed { i, w -> val (x, y) = place(w, i, seats.size); bodies[w.id] = Body(w.id, w.bot, w.team, x, y, r) } }
  /** The seat stays; whoever sits in it now is shown. */
  val now get() = seats.map { m -> p.players.firstOrNull { it.id == m.id }?.copy(team = m.team, tint = m.tint) ?: m }
  val bots get() = seats.filter { it.bot }
  abstract val on: Boolean
  abstract fun place(w: Who, i: Int, n: Int): Pair<Float, Float>
  fun ring(rx: Float, ry: Float, i: Int, n: Int) = (i.toFloat() / n * 2 * PI.toFloat() - PI.toFloat() / 2).let { W / 2 + cos(it) * rx to H / 2 + sin(it) * ry }
  open fun act(b: Body) {}
  open fun think(b: Body, dt: Float) {}
  open fun touch(a: Body, b: Body) {}
  open fun tick(dt: Float) {}
  /** What else the phones have to know right now: ",\"ball\":[…]" */
  open fun extra(b: StringBuilder) {}
  open fun went(id: String) {}
  override fun begin() { p.reset() }
  override val moving = true
  override fun input(id: String, type: String, data: Any?) { val b = bodies[id] ?: return
    when (type) { "joy" -> { val d = data as? JSONObject ?: return; val x = d.optDouble("x", 0.0).toFloat().let { if (it.isNaN()) 0f else it }; val y = d.optDouble("y", 0.0).toFloat().let { if (it.isNaN()) 0f else it }; val k = max(1f, hypot(x, y)); b.jx = x / k; b.jy = y / k }; "act" -> if (on) act(b); "leave" -> { b.rest(); went(id) } } }
  private var sent = 0L
  override fun frame(at: Long, dt: Float) { var d = dt; while (d > 0) { step(min(d, 1f / 60)); if (p.stage !== this) return; d -= 1f / 60 }
    if (at - sent >= 40) { sent = at; val s = StringBuilder("{\"t\":${System.currentTimeMillis()},\"on\":${if (on) 1 else 0},\"b\":["); for ((i, w) in seats.withIndex()) { val b = bodies[w.id]!!; if (i > 0) s.append(','); s.append('[').append(b.x.r2()).append(',').append(b.y.r2()).append(',').append(b.vx.r2()).append(',').append(b.vy.r2()).append(',').append((if (b.out) 1 else 0) + if (b.fixed) 2 else 0).append(',').append(b.fast.r2()).append(']') }; s.append(']'); extra(s); p.frame(s.append('}').toString()) } }
  private fun step(dt: Float) { val l = bodies.values.filter { !it.out }; time += dt; val k0 = min(1f, dt * grip)
    for (b in l) { if (b.bot && on) think(b, dt); val v = speed * b.fast; b.vx += ((if (on) b.jx * v else 0f) - b.vx) * k0; b.vy += ((if (on) b.jy * v else 0f) - b.vy) * k0; b.x += b.vx * dt; b.y += b.vy * dt }
    for (i in l.indices) for (q in i + 1 until l.size) { val a = l[i]; val b = l[q]; val dx = b.x - a.x; val dy = b.y - a.y; val far = hypot(dx, dy).let { if (it == 0f) 0.01f else it }; val over = a.r + b.r - far; if (over <= 0) continue; val nx = dx / far; val ny = dy / far; val ma = if (a.fixed) 0f else if (b.fixed) 1f else 0.5f; val mb = if (b.fixed) 0f else if (a.fixed) 1f else 0.5f
      a.x -= nx * over * ma; a.y -= ny * over * ma; b.x += nx * over * mb; b.y += ny * over * mb; val hit = (a.vx - b.vx) * nx + (a.vy - b.vy) * ny; if (hit > 0) { val push = hit * (1 + bounce); a.vx -= nx * push * ma; a.vy -= ny * push * ma; b.vx += nx * push * mb; b.vy += ny * push * mb }; touch(a, b) }
    tick(dt) }
  /** What a phone needs to know to draw the field itself; where everyone is comes live. */
  fun field(l: List<Who> = now, vararg more: Pair<String, Any?>) = j("kind" to kind, "w" to W.toInt(), "h" to H.toInt(), "r" to r, "speed" to speed, "grip" to grip, *more, "who" to l.map { j("id" to it.id, "name" to it.name, "face" to it.face, "color" to Party.hex(Party.colorOf(it))) })

  // ------------------------------------------------------------ on the TV
  fun El.field(names: String = "", draw: (Canvas, Float) -> Unit) = box("relative shrink-0 h-[${H}rem] w-[${W}rem] $names") { ltr = true; paint = { c, w, _ -> draw(c, w / W) } }
  /** Someone on the field, with their name; [gone]: how they go. */
  fun puck(c: Canvas, u: Float, w: Who, ring: Int = 0, gone: Char = '0', more: (Canvas) -> Unit = {}) { val b = bodies[w.id] ?: return; val t = SystemClock.uptimeMillis(); if (b.out) { if (b.goneAt == 0L) b.goneAt = t } else b.goneAt = 0; val k = if (b.goneAt == 0L) 0f else min(1f, (t - b.goneAt) / 500f).let { it * it }; if (k >= 1) return; val q = Party.brush; val al = 1 - k
    c.save(); c.translate(b.x * u, b.y * u + if (gone == 'f') 9 * u * k else 0f); val s = when (gone) { '3' -> 1 + 2 * k; 'f' -> 1 - 0.8f * k; else -> 1 - k }; if (s != 1f) c.scale(s, s); q.style = Paint.Style.FILL
    q.color = if (ring != 0) ring else Color.WHITE; q.alpha = (255 * al).toInt(); c.drawCircle(0f, 0f, (b.r + if (ring != 0) 0.5f else 0.22f) * u, q); q.color = Party.colorOf(w); q.alpha = (255 * al).toInt(); c.drawCircle(0f, 0f, b.r * u, q); q.alpha = 255
    Party.emoji(c, w.face, 0f, 0f, b.r * 1.12f * u, al); if (k == 0f) Party.label(c, w.name, 0f, (b.r + 1.05f) * u, 1.15f * u, shadow = 0.4f * u); more(c); c.restore() }

  companion object { const val W = 110f; const val H = 53f; private val NAMES = listOf(Two("Barq", "برق"), Two("Reem", "ريم"), Two("Saqr", "صقر"))
    /** The more there are, the smaller. */
    fun sizeFor(n: Int) = max(1.5f, min(3f, 3.4f - n * 0.075f)) }
}

/** Two teams, one ball, everyone on the pitch. */
class Football0(p: Party) : Arena(p, "football", 20f, 7f, 0.3f) {
  private var step = "go"; private val goals = intArrayOf(0, 0); private var n = 0; private var half = 1; private var last = 0; private var bx = W / 2; private var by = H / 2; private var bvx = 0f; private var bvy = 0f; private var turn = 0f
  init { sit(most = 2.5f) { l -> val x = l.shuffled().mapIndexed { i, w -> w.copy(team = i % 2) }; (if (x.size % 2 == 1) x + Who("bot9", if (ar) "برق" else "Barq", "🤖", 7, bot = true, team = 1) else x).map { it.copy(tint = TINT[it.team]) } } }
  override val on get() = step == "go"
  override fun place(w: Who, i: Int, n: Int): Pair<Float, Float> { val row = i / 2; val rows = max(1, (n + 1) / 2); val x = 14f + row % 3 * 11; return (if (w.team == 1) W - x else x) to H * (row + 1) / (rows + 1) }
  override fun begin() { super.begin(); Tunes.play("go") }
  override fun act(b: Body) { val d = hypot(bx - b.x, by - b.y); if (d > b.r + BALL + 1.8f || time < b.next) return; b.next = time + 0.35f
    // Where the stick points, and a little where the ball already is.
    val s = hypot(b.jx, b.jy); val q = max(d, 0.01f); val dx = (bx - b.x) / q + if (s > 0) b.jx / s * 1.4f else 0f; val dy = (by - b.y) / q + if (s > 0) b.jy / s * 1.4f else 0f; val k = hypot(dx, dy).let { if (it == 0f) 1f else it }; bvx = dx / k * 52; bvy = dy / k * 52; Tunes.play("tick") }
  override fun think(b: Body, dt: Float) { val to = if (b.team == 1) 0f else W; val first = bodies.values.filter { it.team == b.team }.minByOrNull { hypot(it.x - bx, it.y - by) } === b; if (!first) return b.aim((bx + if (b.team == 1) W else 0f) / 2, (by + H / 2) / 2, 0.7f)
    // Get behind the ball, then through it towards the goal.
    val a = atan2(H / 2 - by, to - bx); val x = bx - cos(a) * (b.r + BALL); val y = by - sin(a) * (b.r + BALL); if (hypot(x - b.x, y - b.y) > 1.6f) return b.aim(x, y, 0.8f); b.aim(to, H / 2, 0.8f); if (abs(bx - to) < 45 && Math.random() < 0.06) act(b) }
  override fun tick(dt: Float) { bvx *= 1 - 0.75f * dt; bvy *= 1 - 0.75f * dt; bx += bvx * dt; by += bvy * dt; turn += bvx * dt * 26; val mouth = abs(by - H / 2) < GOAL / 2 - BALL * 0.4f
    if (by < BALL) { by = BALL; bvy = abs(bvy) * 0.8f }; if (by > H - BALL) { by = H - BALL; bvy = -abs(bvy) * 0.8f }; if (!mouth && bx < BALL) { bx = BALL; bvx = abs(bvx) * 0.8f }; if (!mouth && bx > W - BALL) { bx = W - BALL; bvx = -abs(bvx) * 0.8f }
    if (step == "go" && (bx < -BALL || bx > W + BALL)) { last = if (bx < 0) 1 else 0; goals[last]++; step = "goal"; Tunes.play("win"); p.soon() }; if (bx < -3 || bx > W + 3) { bvx = 0f; bvy = 0f }
    for (b in bodies.values) { b.walls(); val dx = bx - b.x; val dy = by - b.y; val d = hypot(dx, dy).let { if (it == 0f) 0.01f else it }; if (d >= b.r + BALL) continue; val nx = dx / d; val ny = dy / d; bx = b.x + nx * (b.r + BALL); by = b.y + ny * (b.r + BALL); val hit = (b.vx - bvx) * nx + (b.vy - bvy) * ny; if (hit > 0) { bvx += nx * hit * 1.25f; bvy += ny * hit * 1.25f } } }
  override fun extra(b: StringBuilder) { b.append(",\"ball\":[${bx.r2()},${by.r2()},${bvx.r2()},${bvy.r2()}]") }
  private fun finish() { val (a, b) = goals.toList(); if (a == b) return p.over(seats.associate { it.id to 1 }, bots, Two("It's a draw!", "تعادل!")); val k = if (a > b) 0 else 1; p.over(seats.associate { it.id to if (it.team == k) 2 else 1 }, bots, Two("${TEAMS[k].en} team won ${max(a, b)}–${min(a, b)}!", "فاز الفريق ${TEAMS[k].ar} ${max(a, b)}–${min(a, b)}!")) }
  // (The clock runs on while a goal is celebrated.)
  override fun clocks() { clock("main", "half$half", if (half == 1) 120.0 else 45.0) { if (goals[0] != goals[1] || half > 1) finish() else { Tunes.play("ready"); half = 2 } }
    clock("goal", "goal$n$step", if (step == "goal") 2.4 else 0.0) { if (half > 1) finish() else { bx = W / 2; by = H / 2; bvx = 0f; bvy = 0f; seats.forEachIndexed { i, w -> val b = bodies[w.id]!!; val (x, y) = place(w, i, seats.size); b.x = x; b.y = y; b.vx = 0f; b.vy = 0f }; step = "go"; n++ } } }
  override fun push() = p.push(j("view" to "wait", "key" to "football", "field" to field(now, "goal" to 17, "ball" to 1.5, "goals" to goals.toList(), "teams" to TEAMS.map { it.hex }), "seconds" to if (half == 1) 120 else 45, "en" to "A match is on. You're in the next one.", "ar" to "المباراة جارية. ستشارك في القادمة."),
    seats.filter { !it.bot }.associate { w -> val m = TEAMS[w.team]; val r = w.team == 1; w.id to j("view" to "joy", "key" to "f", "color" to m.hex, "act" to Two("Kick!", "سدّد!"), "wait" to 0.35, "en" to if (step == "goal") (if (last == w.team) "GOAL!" else "They scored") else "${m.en} team: score ${if (r) "on the left" else "on the right"}", "ar" to if (step == "goal") (if (last == w.team) "هدف!" else "سجّلوا هدفاً") else "الفريق ${m.ar}: سجّل ${if (r) "في اليسار" else "في اليمين"}") })
  override fun page(e: El) = with(e) { box("flex h-full flex-col items-center justify-center") { ltr = true; val s = if (half > 1) 0 else secs("main")
    box("mb-[0.6rem] flex items-center gap-[2.4rem] text-[3rem] font-black") { box("flex gap-[0.8rem] text-[${TEAMS[0].hex}]") { text(if (ar) TEAMS[0].ar else TEAMS[0].en); text("${goals[0]}", "tabular") }; text(if (half > 1) t("Golden goal") else "${s / 60}:${"%02d".format(java.util.Locale.US, s % 60)}", "tabular w-[14rem] rounded-full bg-white/12 text-center text-[2rem] leading-[3.4rem]"); box("flex gap-[0.8rem] text-[${TEAMS[1].hex}]") { text("${goals[1]}", "tabular"); text(if (ar) TEAMS[1].ar else TEAMS[1].en) } }
    box("relative") { val l = now; field { c, u0 -> val u = u0; c.save(); c.scale(0.955f, 0.955f, W * u / 2, 0f); pitch(c, u); for (w in l) puck(c, u, w); c.save(); c.translate(bx * u, by * u); c.rotate(turn); Party.emoji(c, "⚽", 0f, 0f, BALL * 1.75f * u); c.restore(); c.restore() }
      if (step == "goal") box("absolute inset-x-0 top-[34%] text-center") { text(t("GOAL!"), "text-[11rem] font-black leading-none text-[${TEAMS[last].hex}]").also { it.anim = Move("pop", "goal$n"); it.glow = Shade(0f, 0.6f * Look.rem, 2 * Look.rem, 0f, Color.BLACK) } } } } }.let {}
  private fun pitch(c: Canvas, u: Float) { val q = Party.brush; q.style = Paint.Style.FILL; c.save(); clip.rewind(); clip.addRoundRect(0f, 0f, W * u, H * u, u, u, android.graphics.Path.Direction.CW); c.clipPath(clip); for (i in 0..9) { q.color = if (i % 2 == 0) 0xff2e8b4f.toInt() else 0xff287e47.toInt(); c.drawRect(i * 11 * u, 0f, (i + 1) * 11 * u, H * u, q) }; c.restore()
    q.style = Paint.Style.STROKE; q.strokeWidth = 0.25f * u; q.color = 0x80ffffff.toInt(); c.drawRoundRect(0f, 0f, W * u, H * u, u, u, q); c.drawLine(W / 2 * u, 0f, W / 2 * u, H * u, q); c.drawCircle(W / 2 * u, H / 2 * u, 8 * u, q); for (k in 0..1) { val x = if (k == 0) 0f else (W - 13) * u; c.drawRect(x, (H - 28) / 2 * u, x + 13 * u, (H + 28) / 2 * u, q) }
    for (k in 0..1) { val x0 = if (k == 0) -2.6f * u else (W - 0.2f) * u; val x1 = x0 + 2.8f * u; val y0 = (H - GOAL) / 2 * u; val y1 = (H + GOAL) / 2 * u; q.style = Paint.Style.STROKE; q.strokeWidth = 0.2f * u; q.color = 0x2effffff; c.save(); c.clipRect(x0, y0, x1, y1); var y = y0 - 3 * u; while (y < y1) { c.drawLine(x0, y + 3 * u, x1, y, q); y += 0.8f * u }; c.restore()
      q.strokeWidth = 0.5f * u; q.color = TINT[k]; val i = 0.25f * u; if (k == 0) { c.drawLine(x1, y0 + i, x0 + i, y0 + i, q); c.drawLine(x0 + i, y0, x0 + i, y1, q); c.drawLine(x0 + i, y1 - i, x1, y1 - i, q) } else { c.drawLine(x0, y0 + i, x1 - i, y0 + i, q); c.drawLine(x1 - i, y0, x1 - i, y1, q); c.drawLine(x1 - i, y1 - i, x0, y1 - i, q) } }; q.style = Paint.Style.FILL }
  private val clip = android.graphics.Path()
  private class Team(val en: String, val ar: String, val hex: String)
  private companion object { const val GOAL = 17f; const val BALL = 1.5f; val TEAMS = listOf(Team("Red", "الأحمر", "#ff5a63"), Team("Blue", "الأزرق", "#4a9bff")); val TINT = TEAMS.map { Color.parseColor(it.hex) } }
}

/** A round platform that keeps getting smaller. Charge into the others; the last one on it wins. */
class Bumpers(p: Party) : Arena(p, "bumpers", 19f, 2.6f, 1.1f) {
  private var i = 0; private var step = "go"; private val out = ArrayList<String>(); private val points = HashMap<String, Int>(); private var last = ""; private var wide = BIG
  init { sit() }
  override val on get() = step == "go"
  override fun place(w: Who, i: Int, n: Int) = ring(15f, 15f, i, n)
  override fun begin() { super.begin(); Tunes.play("go") }
  private fun fall(id: String) { if (step != "go" || id in out) return; Tunes.play("no"); out.add(id); p.soon(); if (seats.size - out.size > 1) return
    // The later you fall, the more you get.
    val order = out + seats.map { it.id }.filter { it !in out }; order.forEachIndexed { n, x -> points[x] = (points[x] ?: 0) + Math.round(100f * n / max(1, order.size - 1)) }; Tunes.play("win"); step = "won"; last = order.last() }
  override fun act(b: Body) { if (b.out || time < b.next) return; val d = hypot(b.jx, b.jy); if (d < 0.2f) return; b.next = time + 1.6f; b.vx += b.jx / d * 34; b.vy += b.jy / d * 34 }
  override fun think(b: Body, dt: Float) { if (hypot(b.x - W / 2, b.y - H / 2) > wide - 5) return b.aim(W / 2, H / 2); val o = bodies.values.filter { it !== b && !it.out }.minByOrNull { it.far(b) } ?: return; b.aim(o.x, o.y, 0.8f); if (o.far(b) < 9 && Math.random() < 0.015 && time > b.next) { b.next = time + 2; b.vx += b.jx * 30; b.vy += b.jy * 30 } }
  override fun tick(dt: Float) { if (step != "go") return; wide = max(SMALL, wide - (BIG - SMALL) / SHRINK * dt); for (b in bodies.values) if (!b.out && hypot(b.x - W / 2, b.y - H / 2) > wide + b.r * 0.35f) { b.out = true; fall(b.id) } }
  override fun extra(b: StringBuilder) { b.append(",\"floor\":${wide.r2()}") }
  override fun went(id: String) { val b = bodies[id] ?: return; if (!b.out) { b.out = true; fall(id) } }
  override fun clocks() { clock("won", "$i$step", if (step == "won") 3.5 else 0.0) { if (i + 1 >= ROUNDS) p.over(points, bots) else { wide = BIG; seats.forEachIndexed { k, w -> val b = bodies[w.id]!!; val (x, y) = place(w, k, seats.size); b.x = x; b.y = y; b.vx = 0f; b.vy = 0f; b.out = false; b.next = 0f }; Tunes.play("go"); i++; step = "go"; out.clear(); last = "" } }
    // Nobody dares: the platform ends up tiny, and after a while the round just ends.
    clock("long", "long$i$step", if (step == "go") SHRINK + 30.0 else 0.0) { for (w in seats.filter { it.id !in out }.drop(1)) { bodies[w.id]?.out = true; fall(w.id) } } }
  override fun push() = p.push(j("view" to "wait", "key" to "bumpers", "field" to field(), "en" to "They're pushing each other off! You're in the next game.", "ar" to "يدفعون بعضهم! ستشارك في اللعبة القادمة."),
    seats.filter { !it.bot }.associate { w -> val o = w.id in out; w.id to j("view" to "joy", "key" to "p$i", "act" to Two("Charge!", "اندفع!"), "wait" to 1.6, "out" to (o || step == "won"), "en" to if (last == w.id) "You won the round!" else if (o) "You're off! Next round soon." else "Push the others off", "ar" to if (last == w.id) "فزت بالجولة!" else if (o) "سقطت! الجولة التالية قريباً." else "ادفع الآخرين خارج الحلبة") })
  private val sand = Paint(Paint.ANTI_ALIAS_FLAG)
  override fun page(e: El) = with(e) { val l = now; box("flex h-full items-center gap-[2rem]") {
    box("relative h-[53rem] min-w-0 flex-1") {
      // (The field is wider than its room; nothing happens at its sides.)
      box("absolute inset-0") { paint = { c, w, h -> val u = h / H; c.save(); c.translate(w / 2 - W / 2 * u, 0f); val q = Party.brush; q.style = Paint.Style.FILL; val x = W / 2 * u; val y = H / 2 * u; val k = wide * u; q.color = 0xff5e3a19.toInt(); c.drawCircle(x, y + 1.6f * u, k + u, q); q.color = 0xff8d5a2b.toInt(); c.drawCircle(x, y, k + u, q)
        sand.shader = RadialGradient(x, y, k, 0xfff0cd92.toInt(), 0xffd59f58.toInt(), Shader.TileMode.CLAMP); c.drawCircle(x, y, k, sand); for (w0 in l) puck(c, u, w0, gone = 'f'); c.restore() } }
      text(t("{n} of {all}", "n" to i + 1, "all" to ROUNDS), "absolute start-0 top-0 text-[1.6rem] font-semibold text-white/75")
      if (step == "won") box("absolute inset-x-0 top-[38%] text-center") { text("${l.firstOrNull { it.id == last }?.name} 🏆", "text-[5rem] font-black").also { it.anim = Move("pop", "won$i"); it.glow = Shade(0f, 0.4f * Look.rem, 2 * Look.rem, 0f, Color.BLACK) } } }
    scores(ranked(l, points), out.associateWith { "💥" }) } }.let {}
  private companion object { const val ROUNDS = 3; const val BIG = 25.5f; const val SMALL = 8f; const val SHRINK = 45f }
}

/** Touch someone to give the bomb away before it goes off. */
class BombGame(p: Party) : Arena(p, "bomb", 21f, 8f) {
  private var i = 0; private var step = "go"; private val out = ArrayList<String>(); private var bombs: List<String> = emptyList(); private var long = 10.0; private var hit: List<String> = emptyList(); private var boomAt = 0L
  init { sit(); bombs = arm(seats.map { it.id }); long = fuse(seats.size) }
  private fun fuse(n: Int) = 9 + Math.random() * 9 + min(4.0, n * 0.4)
  // A big party has more than one.
  private fun arm(l: List<String>) = l.shuffled().take(max(1, l.size / 6))
  override val on get() = step == "go"
  override fun place(w: Who, i: Int, n: Int) = ring(34f, 18f, i, n)
  override fun think(b: Body, dt: Float) { val has = b.id in bombs; val o = bodies.values.filter { it !== b && !it.out && (it.id in bombs) != has }.minByOrNull { it.far(b) } ?: return b.rest(); if (has) return b.aim(o.x, o.y, 0.9f); if (o.far(b) > 24) return b.rest()
    // Away from it, but not into a corner.
    b.aim(2 * b.x - o.x + (W / 2 - b.x) * 0.7f, 2 * b.y - o.y + (H / 2 - b.y) * 0.9f, 0.85f) }
  private var beat = 0f
  override fun tick(dt: Float) { for (b in bodies.values) { b.walls(); b.fast = if (b.id in bombs) 1.16f else 1f }
    // It ticks faster and faster, but nobody sees how long is left.
    if (step == "go") { beat += dt; if (beat > floatArrayOf(0.8f, 0.42f, 0.2f)[quick]) { beat = 0f; Tunes.play("tick") } } }
  private val quick get() = if (step != "go") 0 else left("main").let { if (it < 4) 2 else if (it < 8) 1 else 0 }
  override fun touch(a: Body, b: Body) { if (step != "go") return; val x = a.id in bombs; if (x == (b.id in bombs)) return; val from = if (x) a else b; val to = if (x) b else a; if (time < from.since + 0.7f || time < to.safe) return; to.since = time; from.safe = time + 1.2f /* not straight back */; Tunes.play("hit"); bombs = bombs.map { if (it == from.id) to.id else it }; p.soon() }
  override fun extra(b: StringBuilder) { b.append(",\"bombs\":[${if (step == "go") seats.indices.filter { seats[it].id in bombs }.joinToString(",") else ""}]") }
  override fun clocks() { clock("main", "$i$step", if (step == "go") long else 2.6) { if (step == "go") { hit = bombs; for (id in bombs) { if (id !in out) out.add(id); bodies[id]?.out = true }; Tunes.play("no"); step = "boom"; boomAt = SystemClock.uptimeMillis() } else { val rest = seats.map { it.id }.filter { it !in out }; val people = here.count { it.id in rest }
    if (rest.size <= 1 || people == 0) p.over((out + rest).withIndex().associate { it.value to it.index + 1 }, bots) else { for (id in rest) bodies[id]?.since = 0f; Tunes.play("go"); i++; step = "go"; bombs = arm(rest); long = fuse(rest.size); hit = emptyList() } } } }
  override fun went(id: String) { if (id in out) return; bodies[id]?.out = true; out.add(id); val rest = seats.map { it.id }.filter { it !in out && it !in bombs }; bombs = bombs.map { if (it == id) rest.firstOrNull() ?: it else it } }
  override fun push() = p.push(j("view" to "wait", "key" to "bomb", "field" to field(), "en" to "The bomb is going round! You're in the next game.", "ar" to "القنبلة تدور! ستشارك في اللعبة القادمة."),
    seats.filter { !it.bot }.associate { w -> val has = w.id in bombs && step == "go"; val o = w.id in out; w.id to j("view" to "joy", "key" to "b", "out" to o, "alarm" to has, "en" to if (o) "Boom! You're out." else if (has) "You have the bomb! Touch someone!" else "Run from the bomb!", "ar" to if (o) "بوم! خرجت من اللعبة." else if (has) "القنبلة معك! المس أحداً!" else "اهرب من القنبلة!") })
  override fun page(e: El) = with(e) { val l = now; box("flex h-full flex-col items-center justify-center") { text(if (step == "boom") "💥" else t("{n} left", "n" to seats.size - out.size), "mb-[0.8rem] text-[2rem] font-bold")
    field("rounded-[2.4rem] border-[0.5rem] border-white/15") { c, u -> for (w in l) { val has = w.id in bombs && step == "go"; puck(c, u, w, if (has) 0xffff5a3c.toInt() else 0, '3') { q -> if (has) { val g = Moves.swing((SystemClock.uptimeMillis() % 1000000).toFloat(), floatArrayOf(800f, 420f, 180f)[quick]); q.save(); q.translate(0f, -r * 1.05f * u); q.scale(1 + 0.3f * g, 1 + 0.3f * g); q.rotate(12 * g); Party.emoji(q, "💣", 0f, 0f, r * 1.5f * u); q.restore() } } }
      if (step == "boom") for (id in hit) { val b = bodies[id] ?: continue; c.save(); c.translate((b.x - 7) * u, (b.y - 7) * u); val al = abs(Moves.go("boom", c, (SystemClock.uptimeMillis() - boomAt).toFloat(), 14 * u, 14 * u)); if (al > 0.01f) Party.emoji(c, "💥", 7 * u, 7 * u, 14 * u, al); c.restore() } }.back = FLOOR } }.let {}
  private companion object { val FLOOR = Grad(0f, intArrayOf(0xff5b3a63.toInt(), 0xff33203f.toInt()), floatArrayOf(0f, 1f), radial = true) }
}

/** Walk while the music plays; when it stops, find a chair. */
class Chairs(p: Party) : Arena(p, "chairs", 23f, 9f) {
  private var i = 0; private var step = "music"; private val out = ArrayList<String>(); private var chairs: List<Pair<Float, Float>>; private val taken = LinkedHashMap<String, Int>(); private var long = 5 + Math.random() * 7; private var stop: (() -> Unit)? = null
  init { sit(big = 0.9f); chairs = around(less(seats.size)) }
  private fun less(n: Int) = if (n > 8) ceil(n * 0.7).toInt() else n - 1 // a big party goes faster
  /** Chairs in a ring, back to back. */
  private fun around(n: Int) = List(n) { i -> val a = i.toFloat() / n * 2 * PI.toFloat(); val k = if (n < 3) 3f else min(16f, 4 + n * 0.75f); W / 2 + cos(a) * k * 1.35f to H / 2 + sin(a) * k * 0.95f }
  override val on get() = step != "sat"
  override fun place(w: Who, i: Int, n: Int) = ring(46f, 21f, i, n)
  private fun music(on: Boolean) { stop?.invoke(); stop = if (on) Tunes.music() else null }
  override fun begin() { super.begin(); music(true) }
  override fun end() = music(false)
  override fun held(on: Boolean) = music(!on && step == "music")
  override fun think(b: Body, dt: Float) { if (b.fixed) return; val a = atan2((b.y - H / 2) * 2, b.x - W / 2); if (step == "music") { b.since = 0f; return b.aim(W / 2 + cos(a + 0.35f) * 42, H / 2 + sin(a + 0.35f) * 20, 0.55f) }
    if (b.since == 0f) b.since = time + 0.25f + Math.random().toFloat() * 0.6f; if (time < b.since) return // they need a moment too
    val free = chairs.indices.filter { it !in taken.values }.minByOrNull { hypot(chairs[it].first - b.x, chairs[it].second - b.y) }; if (free != null) b.aim(chairs[free].first, chairs[free].second, 0.9f) else b.rest() }
  override fun tick(dt: Float) { for (b in bodies.values) { if (b.out) continue; b.walls()
    // While it plays, nobody gets near the chairs.
    if (step == "music") { val dx = (b.x - W / 2) / 34; val dy = (b.y - H / 2) / 19; val d = hypot(dx, dy).let { if (it == 0f) 0.01f else it }; if (d < 1) { b.x = W / 2 + dx / d * 34; b.y = H / 2 + dy / d * 19 } }
    else if (step == "stop" && !b.fixed) { val n = chairs.indices.firstOrNull { it !in taken.values && hypot(chairs[it].first - b.x, chairs[it].second - b.y) < b.r + 1.1f }; if (n != null) { b.x = chairs[n].first; b.y = chairs[n].second - 0.6f; b.vx = 0f; b.vy = 0f; b.rest(); b.fixed = true; Tunes.play("tick"); taken[b.id] = n; p.soon(); if (taken.size >= chairs.size) return sat() } }
    if (b.fixed) { b.vx = 0f; b.vy = 0f } } }
  private fun sat() { if (step != "stop") return; val lost = seats.map { it.id }.filter { it !in out && it !in taken }; Tunes.play("no"); step = "sat"; out.addAll(lost); for (id in lost) bodies[id]?.out = true; p.soon() }
  override fun clocks() = clock("main", "$i$step", when (step) { "music" -> long; "stop" -> 9.0; else -> 2.8 }) { when (step) { "music" -> { music(false); Tunes.play("ready"); step = "stop" }; "stop" -> sat(); else -> { val rest = seats.map { it.id }.filter { it !in out }; val people = here.count { it.id in rest }
    if (rest.size <= 1 || people == 0) p.over((out + rest).withIndex().associate { it.value to it.index + 1 }, bots) else { rest.forEachIndexed { k, id -> val b = bodies[id]!!; val (x, y) = ring(46f, 21f, k, rest.size); b.fixed = false; b.since = 0f; b.x = x; b.y = y }; i++; step = "music"; chairs = around(less(rest.size)); taken.clear(); long = 4 + Math.random() * 8; music(true) } } } }
  override fun went(id: String) { if (id in out) return; bodies[id]?.out = true; out.add(id) }
  override fun push() = p.push(j("view" to "wait", "key" to "chairs", "field" to field(now, "chairs" to chairs.map { listOf(it.first.r1(), it.second.r1()) }, "taken" to taken.values.toList(), "inside" to (step != "music")), "en" to "Musical chairs! You're in the next game.", "ar" to "لعبة الكراسي! ستشارك في اللعبة القادمة."),
    seats.filter { !it.bot }.associate { w -> val o = w.id in out; val s = w.id in taken; w.id to j("view" to "joy", "key" to "c", "out" to (o || s), "alarm" to (step == "stop" && !s && !o), "en" to if (o) "No chair! You're out." else if (s) "You have a chair!" else if (step == "stop") "FIND A CHAIR!" else "Walk around… 🎵", "ar" to if (o) "بلا كرسي! خرجت." else if (s) "لديك كرسي!" else if (step == "stop") "ابحث عن كرسي!" else "امشِ حول الكراسي… 🎵") })
  private val dash = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = 0x38ffffff }
  override fun page(e: El) = with(e) { val l = now; box("flex h-full flex-col items-center justify-center") { text(when (step) { "music" -> "🎵 🎶 🎵"; "stop" -> t("Find a chair!"); else -> t("{n} left", "n" to seats.size - out.size) }, "mb-[0.8rem] text-[2.6rem] font-black").anim = Move("pop", "c$i$step")
    field("rounded-[2.4rem] border-[0.5rem] border-[#d9b45a66]") { c, u -> dash.strokeWidth = 0.3f * u; if (dash.pathEffect == null) dash.pathEffect = android.graphics.DashPathEffect(floatArrayOf(u, u), 0f); c.drawOval((W / 2 - 32) * u, (H / 2 - 17) * u, (W / 2 + 32) * u, (H / 2 + 17) * u, dash)
      for ((n, x) in chairs.withIndex()) Party.emoji(c, "🪑", x.first * u, x.second * u, 4.8f * u, if (n in taken.values) 0.75f else 1f); for (w in l) puck(c, u, w, if (w.id in taken) 0xff4ee08a.toInt() else 0) }.back = FLOOR } }.let {}
  private companion object { val FLOOR = Grad(0f, intArrayOf(0xff8c2f45.toInt(), 0xff4e1a2b.toInt()), floatArrayOf(0f, 1f), radial = true) }
}

/** Everything you walk over takes your colour. Most floor wins. */
class PaintFloor(p: Party) : Arena(p, "paint", 25f, 8f) {
  private class Group(val name: Two, val color: Int, val ids: List<String>)
  private val teams = here.size > 8; private val groups: List<Group>; private val of = HashMap<String, Int>()
  init { sit(big = 0.9f) { l -> if (teams) l.mapIndexed { i, w -> w.copy(team = i % 4, tint = Color.parseColor(TEAMS[i % 4].second)) } else l }
    // Up to eight, each for themselves; more than that are four teams.
    groups = if (teams) TEAMS.mapIndexed { i, (n, c) -> Group(n, Color.parseColor(c), seats.filter { it.team == i }.map { it.id }) } else seats.map { Group(Two(it.name, it.name), Party.colorOf(it), listOf(it.id)) }; groups.forEachIndexed { i, g -> g.ids.forEach { of[it] = i } } }
  private val own = ByteArray(CW * CH); private val inks = IntArray(CW * CH) { BARE }; private val n = IntArray(groups.size); private val floor = Bitmap.createBitmap(CW, CH, Bitmap.Config.ARGB_8888).also { it.eraseColor(BARE) }; private var part = FloatArray(groups.size); private val drawn = FloatArray(groups.size); private var fresh = false; private var said = 9
  override val on = true
  override fun place(w: Who, i: Int, n: Int) = ring(42f, 19f, i, n)
  override fun begin() { super.begin(); Tunes.play("go") }
  private fun splash(b: Body, size: Float) { val g = of[b.id] ?: return; val col = groups[g].color; val cx = b.x * K; val cy = b.y * K; val q = size * K; var y = max(0, ceil(cy - q).toInt()); while (y < CH && y < cy + q) { val w = sqrt(max(0f, q * q - (y - cy) * (y - cy))); val from = max(0, Math.round(cx - w)); val to = min(CW, Math.round(cx + w)); for (k in y * CW + from until y * CW + max(from, to)) { val o = own[k].toInt(); if (o != g + 1) { if (o > 0) n[o - 1]--; own[k] = (g + 1).toByte(); n[g]++; inks[k] = col; fresh = true } }; y++ } }
  override fun act(b: Body) { if (time < b.next) return; b.next = time + 6; Tunes.play("hit"); splash(b, 7.5f); p.log("{\"i\":${seats.indexOfFirst { it.id == b.id }},\"x\":${b.x.r1()},\"y\":${b.y.r1()},\"r\":7.5}") }
  override fun think(b: Body, dt: Float) { if (time > b.turn) { b.turn = time + 0.8f + Math.random().toFloat(); val g = (of[b.id] ?: 0) + 1
    // Somewhere that isn't theirs yet.
    b.gx = W / 2; b.gy = H / 2; for (k in 0..5) { val x = 4 + Math.random().toFloat() * (W - 8); val y = 4 + Math.random().toFloat() * (H - 8); if (own[(y * K).toInt() * CW + (x * K).toInt()].toInt() != g) { b.gx = x; b.gy = y; break } } }; b.aim(b.gx, b.gy, 0.8f) }
  private var shareAt = 0f; private var mapAt = 5f
  override fun tick(dt: Float) { for (b in bodies.values) { b.walls(); splash(b, b.r + 0.5f) }
    if (time > shareAt) { shareAt = time + 0.4f; part = FloatArray(groups.size) { n[it] * 100f / (CW * CH) }; a.again() }
    // The whole floor now and then, for a phone that came late or missed a bit.
    if (time > mapAt) { mapAt = time + 5; val px = inks.clone(); Thread { val b = Bitmap.createBitmap(px, CW, CH, Bitmap.Config.ARGB_8888); val o = java.io.ByteArrayOutputStream(); b.compress(Bitmap.CompressFormat.PNG, 100, o); p.log("{\"map\":\"data:image/png;base64,${android.util.Base64.encodeToString(o.toByteArray(), android.util.Base64.NO_WRAP)}\"}") }.start() } }
  override fun clocks() { clock("main", "paint", LONG) { val k = n.indices.maxByOrNull { n[it] } ?: 0; p.over(groups.flatMapIndexed { i, g -> g.ids.map { it to n[i] } }.toMap(), bots, if (teams) Two("${TEAMS[k].first.en} team won!", "فاز الفريق ${TEAMS[k].first.ar}!") else null) }; val s = ceil(left("main")).toInt(); if (s in 1..5 && s < said) { said = s; Tunes.play("tick") } }
  override fun push() = p.push(j("view" to "wait", "key" to "paint", "seconds" to LONG, "field" to field(), "en" to "They're painting the floor. You're in the next game.", "ar" to "يلوّنون الأرض. ستشارك في اللعبة القادمة."),
    seats.filter { !it.bot }.associate { w -> val g = if (teams) TEAMS[w.team] else null; w.id to j("view" to "joy", "key" to "p", "color" to g?.second, "act" to Two("Splash!", "رشّة!"), "wait" to 6, "en" to if (g != null) "${g.first.en} team: paint everything!" else "Paint everything your colour!", "ar" to if (g != null) "الفريق ${g.first.ar}: لوّنوا كل شيء!" else "لوّن كل شيء بلونك!") })
  private val smooth = Paint(Paint.FILTER_BITMAP_FLAG); private val at = RectF()
  override fun page(e: El) = with(e) { val l = now; val s = secs("main"); val top = part.indices.maxByOrNull { part[it] } ?: 0; box("flex h-full flex-col items-center justify-center") {
    box("mb-[1rem] flex w-[110rem] items-center gap-[1.6rem]") {
      box("h-[3.4rem] flex-1 overflow-hidden rounded-full bg-white/12") { ltr = true; paint = { c, w, h -> var x = 0f; val q = Party.brush; q.style = Paint.Style.FILL; for (i in groups.indices) { drawn[i] += (part[i] - drawn[i]) * 0.12f; val k = w * drawn[i] / 100; q.color = groups[i].color; c.drawRect(x, 0f, x + k + 1, h, q); if (part[i] > 6) Party.label(c, "${Math.round(part[i])}%", x + k / 2, h / 2, 1.4f * Look.rem, 800); x += k } }; box() }
      box("flex w-[16rem] items-center gap-[0.5rem] text-[1.7rem] font-bold") { if (part[top] > 0) { text("👑"); text(say(groups[top].name), "min-w-0 flex-1 truncate") } }
      text("$s", "tabular w-[6rem] text-end text-[2.8rem] font-black ${if (s <= 5) "text-accent" else ""}") }
    field("overflow-hidden rounded-[1.6rem] bg-[#e9e4d8]") { c, u -> if (fresh) { fresh = false; floor.setPixels(inks, 0, CW, 0, 0, CW, CH) }; at.set(0f, 0f, W * u, H * u); clip.rewind(); clip.addRoundRect(at, 1.6f * u, 1.6f * u, android.graphics.Path.Direction.CW); c.save(); c.clipPath(clip); c.drawBitmap(floor, null, at, smooth); for (w in l) puck(c, u, w); c.restore() } } }.let {}
  private val clip = android.graphics.Path()
  private companion object { const val LONG = 70.0; const val K = 3; const val CW = 330; const val CH = 159; const val BARE = 0xffe9e4d8.toInt(); val TEAMS = listOf(Two("Red", "الأحمر") to "#e5484d", Two("Blue", "الأزرق") to "#2f7de1", Two("Green", "الأخضر") to "#2f9e6e", Two("Yellow", "الأصفر") to "#e3a51c") }
}
