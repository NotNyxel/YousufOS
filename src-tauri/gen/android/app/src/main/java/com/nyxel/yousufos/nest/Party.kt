package com.nyxel.yousufos.nest

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Choreographer
import android.view.KeyEvent
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/** The same words in English and Arabic. */
class Two(val en: String, val ar: String) { fun json() = j("en" to en, "ar" to ar) }
fun j(vararg kv: Pair<String, Any?>): JSONObject = JSONObject().also { for ((k, v) in kv) if (v !== Party.NOT) it.put(k, wrap(v)) }
private fun wrap(v: Any?): Any = when (v) { null -> JSONObject.NULL; is List<*> -> JSONArray().also { l -> v.forEach { l.put(wrap(it)) } }; is Map<*, *> -> JSONObject().also { o -> v.forEach { (k, x) -> o.put("$k", wrap(x)) } }; is Two -> v.json(); is Float -> v.toDouble(); else -> v }
fun Float.r1() = Math.round(this * 10) / 10.0; fun Float.r2() = Math.round(this * 100) / 100.0

/** One game of those that can be played. */
class Play(val id: String, val icon: String, val color: Int, val least: Int, val points: Boolean, val name: Two, val hint: String, val make: (Party) -> Stage)

/** What's on right now: the lobby, the countdown, a game, or who won. It says what's on the TV ([page]) and on the phones ([push]). */
abstract class Stage(val p: Party) {
  val a get() = p.a; val t get() = p.a.t; val ar get() = p.a.t.lang == "ar"
  class Clock { var id = ""; var ms = 0.0; var secs = 0.0; var over = false; var end: () -> Unit = {} }
  private val clocks = LinkedHashMap<String, Clock>()
  /** So many seconds of something: it stops while everything waits, and calls [end] once. Another [id]: from the start. */
  fun clock(slot: String, id: Any, secs: Double, end: () -> Unit) { val c = clocks.getOrPut(slot) { Clock() }; val k = id.toString(); if (c.id != k) { c.id = k; c.ms = 0.0; c.over = false }; c.secs = secs; c.end = end }
  /** Seconds left of it, right now. */
  fun left(slot: String): Double { val c = clocks[slot] ?: return 0.0; return max(0.0, c.secs - (c.ms + if (p.still || c.over || c.secs <= 0) 0L else SystemClock.uptimeMillis() - p.last) / 1000) }
  open fun clocks() {}
  fun run(ms: Double) { clocks(); for (c in clocks.values) if (c.secs > 0 && !c.over) c.ms += ms; var turns = 0
    while (turns++ < 8) { val c = clocks.values.firstOrNull { it.secs > 0 && !it.over && it.ms >= it.secs * 1000 } ?: return; c.over = true; c.end(); if (p.stage !== this) return; clocks(); p.soon() } }
  /** Ends what everyone is waiting for: the round, the question, the turn. */
  fun skip() { clocks.values.filter { it.secs > 0 && !it.over }.maxByOrNull { it.secs }?.let { it.ms = it.secs * 1000 } }
  open fun input(id: String, type: String, data: Any?) {}
  abstract fun push()
  abstract fun page(e: El)
  /** It moves all the time: called before every picture. */
  open val moving = false
  open fun frame(at: Long, dt: Float) {}
  open fun begin() {}
  open fun end() {}
  open fun held(on: Boolean) {}

  // ------------------------------------------------------------ what the games share
  val here get() = p.players.filter { it.here }
  fun say(x: Two) = if (ar) x.ar else x.en
  fun ranked(l: List<Who>, points: Map<String, Int>) = l.map { it.copy(points = points[it.id] ?: 0) }.sortedByDescending { it.points }
  fun place(l: List<Who>, id: String) = l.indexOfFirst { it.id == id } + 1
  /** Whole seconds, going up when one begins. */
  fun secs(slot: String, less: Double = 0.0): Int { val n = ceil(max(0.0, left(slot) - less)).toInt(); p.count(n); return n }

  /** Someone's picture in a circle of their colour. */
  fun El.face(w: Who, size: Double, names: String = "", f: El.() -> Unit = {}) = box("relative flex shrink-0 items-center justify-center rounded-full leading-none h-[${size}rem] w-[${size}rem] ${if (w.here) "" else "opacity-45"} $names") { back = Party.colorOf(w); text(w.face, "whitespace-nowrap leading-none text-[${size * 0.56}rem]"); f() }
  /** Everyone's points down the side. The rows slide past each other as places change. */
  fun El.scores(all: List<Who>, mark: Map<String, String> = emptyMap()) { val l = all.filter { it.here || it.points > 0 }; val tall = min(5.4, 60.0 / max(1, l.size)); val k = tall / 5.4
    box("relative w-[25rem] shrink-0 h-[${tall * l.size}rem]") { for ((i, w) in l.withIndex()) box("absolute inset-x-0 top-[${i * tall}rem] flex h-[${tall * 0.88}rem] items-center gap-[1rem] rounded-full bg-white/10 pe-[1.6rem] ps-[${0.6 * k}rem]") { slide = "s:${w.id}"; face(w, 3.7 * k)
      text(w.name, "min-w-0 flex-1 truncate text-start font-semibold text-[${max(1.1, 1.6 * k)}rem]")
      mark[w.id]?.takeIf { it.isNotEmpty() }?.let { m -> text(m, "text-[${max(1.0, 1.5 * k)}rem]").anim = Move("pop", "m:${w.id}:$m") }
      text("${w.points}", "tabular font-bold text-[${max(1.1, 1.7 * k)}rem]") } } }
  /** What's left of a stretch of time, as a line that gets shorter. */
  fun El.timeline(names: String, share: () -> Float) = box("h-[0.7rem] overflow-hidden rounded-full bg-white/15 $names") { val rtl = Look.rtl; paint = { c, w, h -> val k = share().coerceIn(0f, 1f); if (k > 0) { val q = Party.brush; q.color = Look.accent; val x = w * k; c.drawRoundRect(if (rtl) w - x else 0f, 0f, if (rtl) w else x, h, h / 2, h / 2, q); p.wake(50) } } }
}

/** The games, with phones as the controllers: the door they come in through, who's here, who leads, and which stage is on. */
class Party(val a: App) {
  private val ui = Handler(Looper.getMainLooper()); private var door: Door? = null
  /** (null: not open yet) */
  var ready: Boolean? = null; private set
  val code get() = door?.code ?: ""; val site: String? get() = if (ready == true) address else null; private var address: String? = null
  /** Another address of the TV, when it has two (a cable and Wi-Fi). */
  var other: String? = null; private set
  val knocked get() = door?.knocked == true
  private var everyone: List<Who> = emptyList(); val players get() = everyone.filter { !it.watch }; val watchers get() = everyone.filter { it.watch && it.here }
  /** The one the leader handed it to; those looking on who'd like to play. */
  private var chosen = ""; private val hands = HashSet<String>()
  class Fly(val face: String, val x: Float, val at: Long); private val flying = ArrayList<Fly>()
  var stage: Stage = Lobby(this); private set
  var game: Play? = null; private set; var step = "lobby"; private set
  /** The leader has stopped it for a moment; it's time for prayer. */
  var held = false; private set
  private val adhan get() = a.sheets.any { it is AdhanScreen }
  val still get() = held || adhan
  private var was = false; private var sure = false; private val screen = PartyScreen(this)
  val full get() = step != "lobby"
  val chief get() = players.firstOrNull { it.id == chosen && it.here } ?: players.firstOrNull { it.here }
  var last = 0L; private set

  // ------------------------------------------------------------ open and closed
  fun open() { close(); stage = Lobby(this); step = "lobby"; last = SystemClock.uptimeMillis()
    // Not while the menu only passes by.
    a.later("games", 500) { val d = Door(Pens.ctx, ::heard); door = d; ready = null; ui.postDelayed(tick, 100); Thread { val ok = d.open(); val at = if (ok) Serve.address() else null; val more = if (ok) Serve.addresses().firstOrNull { it != at } else null; ui.post { if (door === d) { other = more; ready = ok && at != null; address = at; if (Pens.ctx.applicationInfo.flags and 2 != 0 || android.util.Log.isLoggable("YousufOS", android.util.Log.DEBUG)) android.util.Log.i("YousufOS", "games ${d.code}"); soon() } } }.start() } }
  fun close() { a.later("games", 0) {}; ui.removeCallbacksAndMessages(null); Choreographer.getInstance().removeFrameCallback(frames); rolling = false; stage.end(); door?.close(); door = null; ready = null; everyone = emptyList(); hands.clear(); flying.clear(); chosen = ""; held = false; step = "lobby"; game = null; a.busy = false; pushed = ""; told.clear(); posted = false; if (screen in a.sheets) a.shut(screen) }
  private fun players(l: List<Who>?) { if (l != null && l != everyone) { everyone = l; soon() } }
  private fun look() = players(door?.players())

  // ------------------------------------------------------------ the beat
  private var n = 0; private var shown = 0
  private val tick = object : Runnable { override fun run() { val now = SystemClock.uptimeMillis(); val dt = now - last; last = now
    if (n++ % 10 == 0) { look(); val s = everyone.size to everyone.count { it.here }; if (s.first == 0) hands.clear() }
    val h = still; if (h != was) { was = h; wait(h); stage.held(h) }
    if (!h) stage.run(dt.toDouble().coerceAtMost(1500.0)); a.busy = full || players.isNotEmpty()
    val s = asked?.let { ceil(stage.left("main")).toInt() }; if (s != null && s != shown) { shown = s; a.again() }
    mirror(a.drawn(), a.copy); ui.postDelayed(this, 100) } }
  /** The seconds are on the screen: another picture when they change. */
  private var asked: Int? = null; fun count(n: Int) { asked = n }
  private var rolling = false
  private val frames = object : Choreographer.FrameCallback { var before = 0L; override fun doFrame(ns: Long) { val now = SystemClock.uptimeMillis(); val dt = min(0.1f, (now - before) / 1000f).let { if (before == 0L) 0f else it }; before = now
    if (!stage.moving) { rolling = false; before = 0; return }
    if (!still) stage.frame(now, dt); a.spin(); Choreographer.getInstance().postFrameCallback(this) } }
  private fun roll() { if (!rolling && stage.moving && door != null) { rolling = true; Choreographer.getInstance().postFrameCallback(frames) } }
  private var woken = false
  /** Another picture in so many ms. */
  fun wake(ms: Long) { if (woken) return; woken = true; ui.postDelayed({ woken = false; a.spin() }, ms) }
  private var posted = false
  /** Something changed: the phones and the TV are told, once, when everything that belongs to it has happened. */
  fun soon() { if (posted) return; posted = true; ui.post(settle) }
  private val settle = Runnable { posted = false; if (door != null) { stage.clocks(); lead(); stage.push(); roll() }; asked = null; a.again() }

  // ------------------------------------------------------------ to the phones
  private var shared = JSONObject().put("view", "lobby"); private var each: Map<String, JSONObject> = emptyMap(); private var pushed = ""; private val told = HashMap<String, JSONObject>()
  // When the countdown on the screen ends, by the TV's clock: the phones have the same clock, so theirs ends together with it.
  private var endsKey = ""; private var ends = 0L; private var rest: Long? = null
  fun push(s: JSONObject, e: Map<String, JSONObject> = emptyMap()) { if (shared.opt("key") != s.opt("key")) told.clear(); val key = "${s.opt("view")}|${s.opt("key")}"
    if (endsKey != key) { endsKey = key; val q = s.optDouble("seconds", 0.0); ends = if (q > 0) System.currentTimeMillis() + (q * 1000).toLong() else 0; rest = null }
    shared = s; each = e; send() }
  fun tell(id: String, msg: JSONObject) { told[id] = msg; send() }
  private var host: Pair<String, JSONObject>? = null
  private fun send() { val d = door ?: return; val h = host
    val (s, e) = if (still) (if (adhan) j("view" to "wait", "key" to "adhan", "en" to "It's time for prayer. The game waits.", "ar" to "حان وقت الصلاة. اللعبة تنتظركم.") else j("view" to "wait", "key" to "pause", "en" to "Paused", "ar" to "توقفت اللعبة مؤقتاً")) to (if (h != null) mapOf(h.first to j("people" to h.second)) else emptyMap()) else {
      val out = HashMap(each); fun more(id: String, k: String, v: JSONObject) { val o = JSONObject(); out[id]?.let { x -> for (q in x.keys()) o.put(q, x.get(q)) }; out[id] = o.put(k, v) }
      if (h != null) more(h.first, "people", h.second); for ((id, m) in told) more(id, "msg", m)
      (if (ends > 0) JSONObject().also { o -> for (k in shared.keys()) o.put(k, shared.get(k)); o.put("ends", ends) } else shared) to out }
    val a = s.toString(); val b = e.mapValues { it.value.toString() }; val all = "$a|$b"; if (all == pushed) return; pushed = all; d.push(a, b) }
  /** Everything stops, or goes on with what was left. */
  private fun wait(on: Boolean) { val now = System.currentTimeMillis(); if (on && ends > 0 && rest == null) rest = ends - now else if (!on) rest?.let { ends = now + it; rest = null }; send(); soon() }
  /** The leader's phone can say who plays, and what happens next. */
  private fun lead() { val c = chief; host = if (c == null) null else c.id to j("step" to step, "held" to held, "busy" to (step == "game"), "list" to (players + watchers).map { j("id" to it.id, "name" to it.name, "face" to it.face, "color" to it.color, "watch" to it.watch, "here" to it.here, "hand" to (it.id in hands)) }) }
  fun frame(s: String) { door?.frame(s) }; fun log(s: String) { door?.log(s) }; fun reset() { door?.reset() }

  // ------------------------------------------------------------ from the phones
  private fun heard(id: String, type: String, data: Any?) {
    when (type) {
      "hand" -> { if (data == true) hands.add(id) else hands.remove(id); return soon() }
      "wow" -> { val f = "${data ?: ""}"; if (flying.size > 14) flying.removeAt(0); flying.add(Fly(f.substring(0, min(4, f.length)), 6 + Math.random().toFloat() * 88, SystemClock.uptimeMillis())); return a.again() }
      "manage" -> { if (id == chief?.id && !adhan && full) when (data) { "end" -> lobby(); "again" -> game?.let { start(it) }; "pause" -> if (step == "game") { held = true; soon() }; "resume" -> { held = false; soon() }; "skip" -> if (!held && step == "game") stage.skip() }; return }
      "people" -> { val d = data as? JSONObject ?: return; val who = d.optString("id"); val x = door ?: return; if (id != chief?.id || who.isEmpty()) return
        when (d.optString("do")) { "lead" -> { chosen = who; return soon() }; "swap" -> x.swap(d.optString("with"), who); "remove" -> x.remove(who); else -> x.role(who, d.optString("do") == "watch") }
        hands.remove(who); hands.remove(d.optString("with")); return look() }
      "join" -> { Tunes.play("join"); look() }
      "leave", "back" -> look()
    }
    if (!still) { stage.input(id, type, data); soon() }
  }

  // ------------------------------------------------------------ what's on
  private fun to(s: Stage, step: String) { stage.end(); stage = s; this.step = step; held = false; sure = false; a.busy = full || players.isNotEmpty(); s.begin()
    if (full) { if (screen !in a.sheets) a.ask(screen) } else if (screen in a.sheets) a.shut(screen)
    a.again(); settle.run(); if (full) a.restart() }
  fun lobby() { val g = game; to(Lobby(this), "lobby"); if (g != null) a.focus("g:${g.id}") }
  fun start(g: Play) { game = g; to(Intro0(this, g), "intro") }
  fun begin() { val g = game ?: return; if (step == "intro") to(g.make(this), "game") }
  fun over(points: Map<String, Int>, bots: List<Who> = emptyList(), team: Two? = null) { val g = game ?: return; val l = (players.filter { it.id in points || g.points } + bots).map { it.copy(points = points[it.id] ?: 0) }.sortedByDescending { it.points }; if (l.isEmpty()) return lobby()
    a.fun_.did("game"); if (team == null && !l[0].bot && l.size > 1 && l[0].points > 0) a.fun_.did("win", l[0].name); to(Over0(this, g, l, team), "over") }
  /** Taken away from outside: home was pressed. */
  fun gone() { if (full) { stage.end(); stage = Lobby(this); step = "lobby"; held = false; soon() } }
  fun back(): Boolean { if (step == "game" && !sure && chief != null) { sure = true; a.later("sure", 3500) { sure = false; a.again() }; a.again() } else lobby(); return true }

  fun over(e: El) { val t = a.t
    if (flying.isNotEmpty()) e.box("absolute inset-0") { paint = { c, w, h -> val now = SystemClock.uptimeMillis(); flying.removeAll { now - it.at > 2600 }; for (f in flying) { val k = (now - f.at) / 2600f; val r = Look.rem; val s: Float; val y: Float; val al: Float
      if (k < 0.12f) { val q = k / 0.12f; s = 0.4f + 0.75f * q; y = -4 * r * q; al = q } else { val q = (k - 0.12f) / 0.88f; s = 1.15f - 0.15f * q; y = -4 * r - 30 * r * (1 - (1 - q) * (1 - q)); al = if (k < 0.8f) 1f else (1 - k) / 0.2f }
      emoji(c, f.face, f.x / 100 * w + 2.2f * r, h - 3.2f * r + y, 4.4f * r * s, al) }; if (flying.isNotEmpty()) a.spin() } }
    if (step == "game" && watchers.isNotEmpty()) e.box("absolute bottom-[0.7rem] start-[5rem] flex items-center gap-[0.6rem] text-[1.2rem] font-semibold text-white/55") { icon("i:eye", "h-[1.4rem] w-[1.4rem]"); text("${watchers.size}") }
    if (held && !adhan) e.box("absolute inset-0 flex flex-col items-center justify-center bg-black/65 text-center") { icon("i:pause", "h-[12rem] w-[12rem]").anim = Move("pop", "held"); text(t("Paused"), "mt-[1rem] text-[5rem] font-black"); text(t("{name} can go on from their phone", "name" to own(chief?.name)), "mt-[0.4rem] text-[1.8rem] text-white/75") }
    val empty = step == "game" && chief == null
    if (sure || empty) e.box("absolute inset-x-0 bottom-[3rem] flex justify-center") { text(t(if (empty) "Everyone has left. Back: another game" else "Press Back again to stop the game"), "glass-strong rounded-full px-[2.4rem] py-[1rem] text-[1.5rem] font-semibold") } }

  // ------------------------------------------------------------ the TV's picture, for those looking on
  private var seen = -1L; private var shooting = false; private var small: Bitmap? = null; private var shots: java.util.concurrent.ExecutorService? = null; private var shotAt = 0L
  /** Called by the host now and then: [drawn] pictures so far; [take] copies the screen into this one. */
  fun mirror(drawn: Long, take: (Bitmap, (Boolean) -> Unit) -> Unit) { val d = door ?: return; val now = SystemClock.uptimeMillis(); if (shooting && now - shotAt < 3000 || everyone.none { it.looks && it.here }) return
    // (Not what isn't the game's: a menu over it, someone at the door.)
    if (drawn == seen || a.banner != null || a.sheets.any { it !== screen }) return
    seen = drawn; shooting = true; shotAt = now; val b = small ?: Bitmap.createBitmap(854, 480, Bitmap.Config.ARGB_8888).also { small = it }
    take(b) { ok -> if (!ok) shooting = false else (shots ?: java.util.concurrent.Executors.newSingleThreadExecutor { r -> Thread(r, "mirror").apply { isDaemon = true; priority = Thread.NORM_PRIORITY - 2 } }.also { shots = it }).execute { val o = java.io.ByteArrayOutputStream(48000); b.compress(Bitmap.CompressFormat.JPEG, 72, o); d.screen(o.toByteArray()); ui.post { shooting = false } } } }

  companion object {
    /** Left out of what's sent. */
    val NOT = Any()
    val brush = Paint(Paint.ANTI_ALIAS_FLAG)
    val HEX = listOf("#e5484d", "#2f7de1", "#2f9e6e", "#dc9a1c", "#9b5de5", "#e8702a", "#12a5a5", "#d6457f", "#7a8b1f", "#5b6ee1", "#a0522d", "#3aa0d8", "#b0409c", "#5f7a8a", "#c23b22", "#1f8a4c")
    private val COLORS = HEX.map { Color.parseColor(it) }
    fun colorOf(w: Who) = if (w.tint != 0) w.tint else COLORS[w.color % 16]
    fun hex(c: Int) = "#%06x".format(java.util.Locale.US, c and 0xffffff)
    /** A name inside a sentence of the other language keeps its place. */
    fun own(s: String?) = "\u2068${s ?: ""}\u2069"
    private val pens = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { textAlign = Paint.Align.CENTER }
    /** A little picture, round a point. */
    fun emoji(c: Canvas, s: String, x: Float, y: Float, size: Float, alpha: Float = 1f) { pens.typeface = Pens.get("ui", 400, 16f, 0f, false).typeface; pens.color = Color.WHITE; pens.alpha = (255 * alpha.coerceIn(0f, 1f)).toInt(); pens.clearShadowLayer()
      // (Drawn at one size and stretched: the chip then keeps one picture of each.)
      val base = 96f; pens.textSize = base; val k = size / base; val m = pens.fontMetrics; c.save(); c.translate(x, y); c.scale(k, k); c.drawText(s, 0f, -(m.ascent + m.descent) / 2, pens); c.restore() }
    /** Words round a point, with a shadow. */
    fun label(c: Canvas, s: String, x: Float, y: Float, size: Float, weight: Int = 700, color: Int = Color.WHITE, shadow: Float = 0f) { val q = Pens.get("ui", weight, size, 0f, false); val was = q.textAlign; q.textAlign = Paint.Align.CENTER; q.color = color; if (shadow > 0) q.setShadowLayer(shadow, 0f, 0.1f * Look.rem, Color.BLACK) else q.clearShadowLayer(); val m = q.fontMetrics; c.drawText(s, x, y - (m.ascent + m.descent) / 2, q); q.textAlign = was; q.clearShadowLayer() }
    private var data: JSONObject? = null
    fun data(a: App): JSONObject = data ?: JSONObject(Pens.ctx.assets.open("play/games.json").use { it.readBytes().decodeToString() }).also { data = it }
    fun two(o: JSONObject) = Two(o.optString("en"), o.optString("ar")); fun two(o: Any?): Two = if (o is JSONArray) Two(o.getString(0), o.getString(1)) else if (o is JSONObject) two(o) else Two("$o", "$o")
    private val ICONS = mapOf("trivia" to "i:brain", "draw" to "i:pencil", "race" to "i:flag", "ludo" to "i:dices", "football" to "i:goal", "bumpers" to "i:car-front", "bomb" to "i:bomb", "chairs" to "i:armchair", "paint" to "i:brush", "recall" to "i:palette", "count" to "i:hash", "likely" to "i:crown", "spy" to "i:hat-glasses", "bluff" to "i:message-circle-question-mark", "tug" to "i:biceps-flexed", "tap" to "i:zap")
    private var plays: List<Play>? = null
    fun plays(a: App): List<Play> = plays ?: data(a).getJSONArray("games").objects().mapNotNull { g -> val id = g.getString("id"); MAKE[id]?.let { m -> Play(id, ICONS[id] ?: "i:gamepad-2", Color.parseColor(g.getString("color")), g.optInt("least", 1), g.optBoolean("points"), two(g), g.getString("hint"), m) } }.also { plays = it }
    private val MAKE: Map<String, (Party) -> Stage> = mapOf("trivia" to { p -> Trivia(p) }, "recall" to { p -> Recall(p) }, "tap" to { p -> Tap(p) }, "count" to { p -> CountThem(p) }, "likely" to { p -> Likely(p) }, "bluff" to { p -> Bluff(p) }, "spy" to { p -> Spy(p) }, "draw" to { p -> Drawing(p) }, "tug" to { p -> Tug(p) }, "race" to { p -> Race(p) }, "ludo" to { p -> Ludo(p) },
      "football" to { p -> Football0(p) }, "bumpers" to { p -> Bumpers(p) }, "bomb" to { p -> BombGame(p) }, "chairs" to { p -> Chairs(p) }, "paint" to { p -> PaintFloor(p) })
    /** What wasn't used lately, first. Remembered on this TV. */
    fun <T> fresh(a: App, key: String, l: List<T>, n: Int, id: (T) -> String): List<T> { val s = Pens.ctx.getSharedPreferences("play", 0); val old = try { JSONArray(s.getString(key, "[]")).strings() } catch (_: Exception) { emptyList() }; val at = old.withIndex().associate { it.value to it.index }
      // Never used at all, then the one used longest ago.
      val out = l.shuffled().sortedByDescending { at[id(it)] ?: Int.MAX_VALUE }.take(n); val now = out.map(id); s.edit().putString(key, JSONArray((now + old.filter { it !in now }).take(l.size)).toString()).apply(); return out }
  }
}

/** Small sounds for the games. */
object Tunes {
  private fun n(vararg v: Double) = Tones.Note(v[1], v[0], v[0], v[2], 0.2, "tri")
  private val ALL = mapOf("c0" to arrayOf(n(330.0, 0.0, 0.3)), "c1" to arrayOf(n(415.0, 0.0, 0.3)), "c2" to arrayOf(n(523.0, 0.0, 0.3)), "c3" to arrayOf(n(659.0, 0.0, 0.3)), "tick" to arrayOf(n(880.0, 0.0, 0.05)), "join" to arrayOf(n(523.0, 0.0, 0.09), n(784.0, 0.09, 0.14)), "yes" to arrayOf(n(659.0, 0.0, 0.1), n(988.0, 0.1, 0.2)), "no" to arrayOf(n(220.0, 0.0, 0.25)), "go" to arrayOf(n(784.0, 0.0, 0.35)), "ready" to arrayOf(n(392.0, 0.0, 0.16)),
    "roll" to arrayOf(n(300.0, 0.0, 0.04), n(360.0, 0.07, 0.04), n(320.0, 0.14, 0.04), n(410.0, 0.22, 0.06)), "hit" to arrayOf(n(330.0, 0.0, 0.1), n(220.0, 0.1, 0.22)), "win" to arrayOf(n(523.0, 0.0, 0.14), n(659.0, 0.14, 0.14), n(784.0, 0.28, 0.14), n(1047.0, 0.42, 0.45)))
  private val worker = java.util.concurrent.Executors.newSingleThreadExecutor { r -> Thread(r, "tunes").apply { isDaemon = true } }
  fun play(k: String) { val l = ALL[k] ?: return; worker.execute { Tones.notes(*l) } }
  /** A cheerful little tune that goes on until it's stopped (musical chairs). */
  fun music(): () -> Unit { val m = intArrayOf(392, 440, 494, 587, 494, 440, 392, 330, 392, 494, 587, 659, 587, 494, 440, 392); val from = (Math.random() * 4).toInt() * 4
    return Tones.loop(0.23 * 16, (0..15).flatMap { i -> val k = (from + i) % 16; listOf(Tones.Note(i * 0.23, m[k].toDouble(), m[k].toDouble(), 0.2, 0.14, "tri")) + if (k % 2 == 0) listOf(Tones.Note(i * 0.23, m[(k + 8) % 16] / 2.0, m[(k + 8) % 16] / 2.0, 0.22, 0.14, "tri")) else emptyList() }) }
}

/** A game takes the whole screen. */
class PartyScreen(private val p: Party) : Sheet() {
  override val whole = true
  override fun build(e: El, a: App) { val c = p.game?.color ?: 0; val top = Look.mix(0xff0d1020.toInt(), c or 0xff000000.toInt(), 0.42f)
    e.box("fixed inset-0 z-[72] overflow-hidden text-white") { modal = true
      paint = { cv, w, h -> val q = Party.brush; q.color = Color.BLACK; q.shader = (shade?.takeIf { shadeOf == "$top$w" } ?: android.graphics.RadialGradient(0f, 0f, 1f, top, 0xff0a0c16.toInt(), android.graphics.Shader.TileMode.CLAMP).also { it.setLocalMatrix(android.graphics.Matrix().apply { setScale(w * 1.2f, h * 0.9f); postTranslate(w / 2, 0f) }); shade = it; shadeOf = "$top$w" }); cv.drawRect(0f, 0f, w, h, q); q.shader = null }
      box("absolute inset-x-[5rem] bottom-[3.5rem] top-[3.5rem]") { anim = Move("in", "stage${System.identityHashCode(p.stage)}"); p.stage.page(this) }
      p.over(this) } }
  private var shade: android.graphics.Shader? = null; private var shadeOf = ""
  override fun key(a: App, k: Int): Boolean { if (k == KeyEvent.KEYCODE_BACK || k == KeyEvent.KEYCODE_ESCAPE) return p.back(); return false }
  override fun back(a: App) = p.back()
  override fun gone() = p.gone()
}

/** The Games page itself: the code, who's here, and the games. */
class Lobby(p: Party) : Stage(p) {
  private var nudge = 0; private var idle = false; private var same = ""; private val list = Party.plays(p.a)
  override fun clocks() { val k = "${here.size}${p.chief?.id}"; if (k != same) { same = k; idle = false }; clock("idle", k, 20.0) { idle = true; if (here.isEmpty()) a.again() }; if (p.knocked != knock) { knock = p.knocked; a.again() } }
  private var knock = false; private val slow get() = idle
  private fun go(id: String) { val g = list.firstOrNull { it.id == id }; if (g != null && here.size >= g.least) p.start(g) else { nudge++; a.again() } }
  // (When the leader isn't choosing, anyone can.)
  override fun input(id: String, type: String, data: Any?) { if (type == "start" && (idle || id == p.chief?.id) && here.any { it.id == id }) go("$data") }
  override fun push() = p.push(j("view" to "lobby", "key" to "lobby", "any" to idle, "players" to here.map { j("id" to it.id, "name" to it.name, "face" to it.face, "color" to it.color) }, "host" to (p.chief?.id ?: Party.NOT), "games" to list.map { j("id" to it.id, "en" to it.name.en, "ar" to it.name.ar, "least" to it.least) }))
  override fun page(e: El) = with(e) { val here = here; val n = here.size
    box("flex h-full flex-col pb-[3rem] pe-[4rem] ps-[9rem] pt-[3.2rem]") {
      box("flex items-center gap-[1.2rem]") { text(t("Games"), "me-auto text-[2.6rem] font-bold tracking-tight")
        for ((id, l, i) in listOf(Triple("badges", "Badges", "i:award"), Triple("story", "Your family's year", "i:calendar-heart"))) button("play:$id", "glass flex items-center gap-[0.8rem] rounded-full px-[1.6rem] py-[0.8rem] text-[1.2rem] font-semibold focus:ring-[0.22rem] focus:ring-ink", { a.ask(if (id == "badges") BadgeWall(a.fun_) else YearStory(a, a.fun_)) }) { icon(i, "h-[1.5rem] w-[1.5rem] text-accent"); text(t(l)) } }
      box("flex min-h-0 flex-1 items-center gap-[4rem]") { code(if (n > 0) 0 else nudge)
        box("flex min-w-0 flex-1 flex-col") {
          box("flex min-h-[5.2rem] flex-wrap items-center gap-y-[0.7rem] ${if (n > 14) "max-h-[11.5rem] gap-x-[1rem] overflow-hidden" else if (n > 7) "gap-x-[1.3rem]" else "gap-x-[1.8rem]"}") {
            if (n == 0) box("flex items-center gap-[1.1rem] text-[1.6rem] text-ink-dim") { icon("i:smartphone", "h-[2.2rem] w-[2.2rem]"); text(t(if (p.knocked) "A phone is here. Type your name on it and tap Join." else "Waiting for the first phone…")) }
            for (w in here.take(if (n > 14) 18 else 24)) box("flex items-center gap-[0.7rem] font-semibold ${if (n > 7) "text-[1.2rem]" else "text-[1.5rem]"}") { anim = Move("pop", "in:${w.id}"); face(w, if (n > 7) 3.1 else 4.0); text(w.name, "", auto = true); if (w.id == p.chief?.id) icon("i:crown", "h-[1.5rem] w-[1.5rem] text-accent") }
            if (p.watchers.isNotEmpty()) box("flex items-center gap-[0.7rem] rounded-full bg-ink/10 px-[1.3rem] py-[0.5rem] text-[1.2rem] font-semibold text-ink-dim") { icon("i:eye", "h-[1.5rem] w-[1.5rem]"); text(t("{n} watching", "n" to p.watchers.size)) } }
          box("mt-[1.4rem] grid grid-cols-4 gap-[1.1rem]") { for ((i, g) in list.withIndex()) { val few = n in 1 until g.least; val c = g.color
            button("g:${g.id}", "flex h-[10.2rem] flex-col justify-between rounded-[1.4rem] p-[1.2rem] text-start text-white focus:scale-[1.05] focus:ring-[0.25rem] focus:ring-ink ${if (few) "opacity-45" else ""}", { go(g.id) }) { first = i == 0; back = Grad(150f, intArrayOf(Look.mix(Color.WHITE, c, 0.88f), c, Look.mix(Color.BLACK, c, 0.72f)), floatArrayOf(0f, 0.45f, 1f))
              icon(g.icon, "h-[2.2rem] w-[2.2rem] shrink-0")
              box { text(say(g.name), "text-[1.5rem] font-bold leading-tight"); text(if (few) t("Needs {n} phones", "n" to g.least) else t(g.hint), "mt-[0.2rem] line-clamp-2 text-[1rem] leading-snug text-white/85") } } } }
        } }
      } }.let {}
  private fun El.code(nudge: Int) { val site = p.site
    if (p.ready == false) { text(t("Phones can't reach the TV. Check that the TV is on the home network, then open this again."), "w-[34rem] text-[1.7rem] leading-snug"); return }
    box("flex w-[29rem] shrink-0 flex-col items-center text-center") {
      box("h-[26rem] w-[26rem] rounded-[1.8rem] bg-white") { if (nudge > 0) anim = Move("nudge", "nudge$nudge"); if (site != null) paint = { c, w, _ -> Qr.draw(c, "http://$site:${Door.PORT}/?c=${p.code}", w * 0.07f, w * 0.07f, w * 0.86f) } }
      text(t(if (nudge > 0) "Scan this first" else "Scan with your phone's camera"), "mt-[1.4rem] text-[1.8rem] font-bold leading-tight"); text(t("Nothing to install. Be on the same Wi-Fi as the TV."), "mt-[0.4rem] text-[1.25rem] text-ink-dim")
      if (slow && here.isEmpty()) text(t("Doesn't open? Join the same Wi-Fi as the TV (not a guest one) and switch off any VPN on the phone and the TV."), "mt-[0.6rem] text-[1.15rem] leading-snug text-accent")
      box("mt-[1rem] flex items-center text-[1.3rem] text-ink-dim") { ltr = true; if (site != null) { text("$site:${Door.PORT}"); text("|", "mx-[1rem] opacity-40"); text(t("Code")); text(p.code, "tabular ms-[0.9rem] text-[1.8rem] font-bold tracking-[0.12em] text-accent") } else text(" ") }
      p.other?.let { o -> if (slow && here.isEmpty()) text(t("or {address}", "address" to "$o:${Door.PORT}"), "text-[1.15rem] text-ink-faint") } } }
}

/** Before each game: what it is, who's in it, and 3-2-1 together with the phones. */
class Intro0(p: Party, private val g: Play) : Stage(p) {
  private val long = 5.2; private var said = 9
  override fun clocks() { val n = ceil(left("main")).toInt(); if (n in 1..3 && n < said) { said = n; Tunes.play("ready") }; clock("main", "intro", long) { p.begin() } }
  override fun end() = Tunes.play("go")
  override fun push() = p.push(j("view" to "count", "key" to "intro", "seconds" to long, "game" to g.id, "name" to g.name))
  override fun page(e: El) = with(e) { val n = secs("main")
    box("flex h-full flex-col items-center justify-center text-center") {
      if (n > 3 || n == 0 && left("main") == 0.0 && said == 9) {
        box("flex h-[15rem] w-[15rem] items-center justify-center rounded-[4rem]") { anim = Move("icon", "icon"); back = g.color; icon(g.icon, "h-[8.4rem] w-[8.4rem]") }
        text(say(g.name), "mt-[2.4rem] text-[6.4rem] font-black leading-tight").anim = Move("rise", "name", 120); text(t(g.hint), "mt-[0.6rem] text-[2.2rem] text-white/80").anim = Move("rise", "hint", 220)
      } else box("flex h-[27rem] items-center") { text(if (n > 0) "$n" else t("Go!"), "text-[24rem] font-black leading-none").also { it.anim = Move("count", "n$n"); it.glow = Shade(0f, 0f, 6 * Look.rem, 0f, g.color) } }
      box("mt-[3.4rem] flex max-w-[96rem] flex-wrap justify-center gap-[1.4rem]") { for ((i, w) in here.take(24).withIndex()) box { anim = Move("pop", "p${w.id}", 260 + i * 60); box { anim = Move("hop", "h${w.id}", i % 5 * 110); face(w, 6.0, "ring-[0.3rem] ring-white/80") } } }
    } }.let {}
}

/** Who won. */
class Over0(p: Party, private val g: Play, private val l: List<Who>, private val team: Two?) : Stage(p) {
  private var idle = false; private val since = SystemClock.uptimeMillis()
  override fun begin() = Tunes.play("win")
  override fun clocks() = clock("idle", "over", 8.0) { idle = true }
  // (Nobody has to look for the remote.)
  override fun input(id: String, type: String, data: Any?) { if (idle || id == p.chief?.id) { if (type == "again") p.start(g) else if (type == "lobby") p.lobby() } }
  override fun push() = p.push(j("view" to "over", "key" to "over", "any" to idle, "host" to (p.chief?.id ?: Party.NOT), "list" to l.map { j("id" to it.id, "name" to it.name, "face" to it.face, "color" to it.color, "points" to it.points) }, "counts" to g.points, "team" to team))
  override fun page(e: El) = with(e) { box("flex h-full flex-col items-center justify-center") {
    box("absolute inset-0") { paint = { c, w, h -> val at = (SystemClock.uptimeMillis() - since) / 1000f; if (at < 5.8f) { Fun_.confetti(c, w, h, at, 46, PAPER); a.spin() } } }
    box("relative flex") { for (w in if (team != null) l.filter { it.points == l[0].points } else listOf(l[0])) face(w.copy(here = true), if (team != null) 8.0 else 11.0, if (team != null) "-mx-[0.6rem] ring-[0.3rem] ring-white" else "") }
    if (team == null) text(t("The winner"), "relative mt-[1.4rem] text-[1.8rem] text-white/75")
    text(if (team != null) say(team) else l[0].name, "relative mt-[0.4rem] text-center text-[5rem] font-extrabold leading-tight", auto = true)
    box("relative mt-[2rem] flex max-w-[110rem] flex-wrap justify-center gap-[1.2rem]") { if (team == null) for ((i, w) in l.drop(1).withIndex()) box("flex items-center gap-[1rem] rounded-full bg-white/10 py-[0.5rem] pe-[1.8rem] ps-[0.6rem] text-[1.6rem] font-semibold") { face(w.copy(here = true), 3.6); if (i < 2) text(listOf("🥈", "🥉")[i]); text(w.name, "", auto = true); if (g.points) text("${w.points}", "tabular text-white/70") } }
    box("relative mt-[3.4rem] flex gap-[1.4rem]") { for ((i, x) in listOf(Triple("Again", "i:rotate-ccw", { p.start(g) }), Triple("Another game", "i:play", { p.lobby() })).withIndex()) button("over:$i", "flex items-center gap-[1rem] rounded-full bg-white/15 px-[2.6rem] py-[1.2rem] text-[1.6rem] font-bold focus:bg-white focus:text-black", x.third) { first = i == 0; icon(x.second, "h-[1.8rem] w-[1.8rem]"); text(t(x.first)) } }
  } }.let {}
  private companion object { val PAPER = intArrayOf(0xffe4572e.toInt(), 0xffffd166.toInt(), 0xff3fae8f.toInt(), 0xff4a90d9.toInt(), 0xffc9558f.toInt(), 0xfff4f4f4.toInt()) }
}
