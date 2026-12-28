package com.nyxel.yousufos.nest

import android.content.Context
import android.graphics.*
import android.os.Build
import android.os.SystemClock
import android.view.View
import android.view.animation.PathInterpolator
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * A page, drawn by the TV itself: [page] says what's on it, this puts it in its
 * place, paints it, moves the highlight and scrolls. When something changes
 * ([again]) the page is said anew and the highlight finds its button by name.
 */
class Nest(ctx: Context) : View(ctx) {
  var page: () -> El = { El(El.BOX, "") }
  var root: El? = null; private set
  /** The button with the highlight. */
  var at: String? = null; private set
  /** Asked before the highlight goes: (from, way) -> true: dealt with. Told where it went. */
  var leaving: (El, Int) -> Boolean = { _, _ -> false }
  var moved: (El) -> Unit = {}
  /** Told what was scrolled. */
  var scrolled: (String) -> Unit = {}
  var still = false // tests: everything where it's going to be, at once
  private class Live { var grow = 1f; var from = 1f; var to = 1f; var t = 0L; var sx = 0f; var sy = 0f; var fx = 0f; var fy = 0f; var tx = 0f; var ty = 0f; var st = 0L; var a = Float.NaN; var af = 0f; var at = 0f; var ast = 0L; var go = false }
  private val live = HashMap<String, Live>()
  private fun live(k: String) = live.getOrPut(k) { Live() }
  private val ease = PathInterpolator(0.2f, 0.8f, 0.2f, 1f)
  private var dirty = true; private var moving = false
  private val buttons = ArrayList<El>()

  init { Pens.ctx = ctx.applicationContext; Pics.ctx = ctx.applicationContext; Pics.came = { sized -> post { if (sized) soon() else invalidate() } } }

  /** Something on it changed. */
  fun again() { fresh++; dirty = true; invalidate() }
  /** Only the menu, or something over the page: the page itself stays as it is. */
  fun shell() { dirty = true; invalidate() }
  /** Counts what changed on the page. */
  var fresh = 0; private set
  /** Something changed by itself (the time, a picture, the weather): not while the highlight moves, and all at once. */
  fun soon() { if (waits) return; waits = true; asked = SystemClock.uptimeMillis(); postDelayed(calm, 80) }
  private var waits = false; private var asked = 0L; private var movedAt = 0L
  private val calm = object : Runnable { override fun run() { val t = SystemClock.uptimeMillis(); if ((t - movedAt < 450 || moving || movers.isNotEmpty()) && t - asked < 2500) { postDelayed(this, 60); return }; waits = false; again() } }
  /** Nothing has moved for this many ms. */
  fun rests(ms: Long) = !moving && movers.isEmpty() && !dirty && SystemClock.uptimeMillis() - movedAt > ms
  fun touched() { movedAt = SystemClock.uptimeMillis() }
  /** Something on the page moves by itself: another picture of it. */
  fun spin() { spun = true; if (!painting) alive = true; postInvalidateOnAnimation() }
  private var painting = false; private var alive = false
  private var spun = false
  /** A picture that was to be painted isn't there yet. */
  private var hole = false

  private fun make() {
    dirty = false
    if (width == 0) return
    light(at, null)
    val t0 = System.nanoTime(); val r = page()
    Look.wide = width.toFloat(); Look.high = height.toFloat()
    val t1 = System.nanoTime()
    r.dress(null, false)
    root = r
    list(r)
    if (buttons.none { it.key == at }) at = start()?.key
    if (at != null && !bare) light(at, at)
    val t2 = System.nanoTime()
    Flow.page(r, width.toFloat(), height.toFloat())
    val t3 = System.nanoTime(); costs[0] = (t1 - t0) / 1e6f; costs[1] = (t2 - t1) / 1e6f; costs[2] = (t3 - t2) / 1e6f
    count = 0; there.clear(); name(r); if (born.isNotEmpty()) born.keys.retainAll(there); if (ways.isNotEmpty()) ways.keys.retainAll(there)
    // Put back, or brought into view, where the list got shorter.
    (get(at))?.let { reveal(it, false) }
  }
  /** What the last one took, in ms: saying it, its looks, its places, painting it. */
  val costs = FloatArray(4)
  /** The button of that name, and what shines with it, as if [on] had the highlight. */
  private fun light(key: String?, on: String?) {
    if (key == null) return
    fun near(e: El) = on != null && up(e) { it.nav && it.key == on } != null
    for (e in named[key] ?: return) e.over?.let { near(it) }.let { n -> val d = e.dressed; e.dressed = false; e.dress(on, n == true); e.dressed = d; var o: El? = e; while (o != null) { o.drawnAt = 0; o = o.over } }
  }
  private val named = HashMap<String, ArrayList<El>>()
  private fun list(r: El) { named.clear(); fun names(e: El) { if (e.nav) named.getOrPut(e.key) { ArrayList(1) }.add(e); if (e.litBy.isNotEmpty()) named.getOrPut(e.litBy) { ArrayList(1) }.add(e); e.kids.forEach { names(it) } }; names(r); buttons.clear(); var top: El? = null; fun find(e: El) { if (e.modal) top = e; e.kids.forEach { find(it) } }; find(r); fun go(e: El) { if (e.st.disp == Style.GONE) return; if (e.nav) buttons.add(e); e.kids.forEach { go(it) } }; go(top ?: r) }
  private var count = 0
  private val born = HashMap<String, Long>(); private var there = HashSet<String>()
  private class Way(var x: Float, var y: Float) { var fx = 0f; var fy = 0f; var t = 0L }
  private val ways = HashMap<String, Way>()
  private fun name(e: El) { e.anim?.let { there.add(it.id) }; if (e.slide.isNotEmpty()) there.add(e.slide); if ((e.st.sx || e.st.sy) && (e.key.isEmpty() || e.counted)) { e.key = "scroll${count++}"; e.counted = true }; e.kids.forEach { name(it) } }
  private fun start() = buttons.firstOrNull { it.first && !it.bar } ?: buttons.firstOrNull { !it.bar } ?: buttons.firstOrNull()
  /** How far something is scrolled (or will be). */
  fun slid(key: String) = live[key]?.ty ?: 0f
  /** The first button of a part ("enter") of the page. */
  fun into(part: String): Boolean { ready(); val l = buttons.filter { b -> up(b) { it.enter == part } != null }; focus((l.firstOrNull { it.first } ?: l.firstOrNull() ?: return false).key); return true }
  /** It's on the page, but not on its first button. */
  fun away(): Boolean { ready(); val s = start() ?: return false; return !s.bar && s.key != at }
  /** To the page's own first button. */
  fun start0(): Boolean { ready(); val e = start()?.takeIf { !it.bar } ?: return false; at = null; focus(e.key, tell = false, glide = false); return true }
  fun get(key: String?): El? = if (key == null) null else buttons.firstOrNull { it.key == key }

  override fun onSizeChanged(w: Int, h: Int, a: Int, b: Int) = again()
  fun ready() { if (dirty) make() }

  // ------------------------------------------------------------ the highlight
  /** Where something is on the screen, as it will be when nothing moves any more. */
  fun seen(e: El): RectF {
    var x = 0f; var y = 0f; var o: El? = e
    while (o != null) { x += o.x; y += o.y; val p = o.over; if (p != null && (p.st.sx || p.st.sy) && o.st.pos != 3) { val l = live(p.key); x -= l.tx; y -= l.ty }; o = p }
    return RectF(x, y, x + e.w, y + e.h)
  }
  fun focus(key: String?, tell: Boolean = true, glide: Boolean = true) {
    ready()
    val e = get(key) ?: return
    touched()
    if (key != at) { val was = at; at = key; light(was, at); light(at, at); reveal(e, glide); e.onFocus?.invoke(); if (tell) moved(e) } else reveal(e, glide)
    invalidate()
  }

  /** An arrow: 0 left, 1 up, 2 right, 3 down. */
  fun go(way: Int): Boolean {
    ready()
    val cur = get(at) ?: return start()?.let { focus(it.key); true } ?: false
    if (cur.onKey?.invoke(way) == true || leaving(cur, way)) return true
    if (way % 2 == 1 && within(cur, way)) return true
    val to = lead(cur, way) ?: return false
    focus(to.key)
    return true
  }
  private fun lead(cur: El, way: Int): El? {
    val r = seen(cur); val px = Look.px
    fun gap(a0: Float, a1: Float, b0: Float, b1: Float) = max(0f, max(b0 - a1, a0 - b1))
    fun score(o: RectF): Float {
      if (o.width() <= 0 && o.height() <= 0) return -1f
      val cx = r.centerX(); val cy = r.centerY(); val ox = o.centerX(); val oy = o.centerY()
      val first: Float; val side: Float; val mid: Float
      when (way) {
        2 -> { if (ox <= cx + px || o.left < r.left + 2 * px) return -1f; first = max(0f, o.left - r.right); side = gap(r.top, r.bottom, o.top, o.bottom); mid = abs(oy - cy) }
        0 -> { if (ox >= cx - px || o.right > r.right - 2 * px) return -1f; first = max(0f, r.left - o.right); side = gap(r.top, r.bottom, o.top, o.bottom); mid = abs(oy - cy) }
        3 -> { if (oy <= cy + px || o.top < r.top + 2 * px) return -1f; first = max(0f, o.top - r.bottom); side = gap(r.left, r.right, o.left, o.right); mid = abs(ox - cx) }
        else -> { if (oy >= cy - px || o.bottom > r.bottom - 2 * px) return -1f; first = max(0f, r.top - o.bottom); side = gap(r.left, r.right, o.left, o.right); mid = abs(ox - cx) }
      }
      return first + side * 4 + mid * 0.15f
    }
    val trap = up(cur) { it.trap.isNotEmpty() }; val line = up(cur) { it.line.isNotEmpty() }; val enter = up(cur) { it.enter.isNotEmpty() }
    var best: El? = null; var low = Float.MAX_VALUE
    for (n in buttons) {
      if (n === cur || n.key == at || n.bar != cur.bar) continue
      if (way % 2 == 1 && trap != null && up(n) { it.trap.isNotEmpty() } !== trap) continue
      if (way % 2 == 0 && line != null && up(n) { it.line.isNotEmpty() } !== line) continue
      val s = score(seen(n))
      if (s >= 0 && s < low) { low = s; best = n }
    }
    // Into a part that has a first button of its own: there.
    val e = best?.let { b -> up(b) { it.enter.isNotEmpty() } }
    if (e != null && e !== enter) buttons.firstOrNull { it.first && up(it) { q -> q.enter.isNotEmpty() } === e }?.let { return it }
    // Into a row of tabs: the chosen one (the nearest would open another page).
    val row = best?.over
    if (best?.among != null && row !== cur.over) buttons.firstOrNull { it.among == true && it.over === row }?.let { return it }
    return best
  }
  private inline fun up(e: El, f: (El) -> Boolean): El? { var o: El? = e; while (o != null) { if (f(o)) return o; o = o.over }; return null }

  private fun box(p: El): RectF = seen(p)
  private fun room(p: El) = max(0f, p.inW - p.w) to max(0f, p.inH - p.h)
  /** Taller than what it scrolls in: first through the rest of it, then on to the next. */
  private fun within(cur: El, way: Int): Boolean {
    val p = up(cur.over ?: return false) { it.st.sy && room(it).second > 1 } ?: return false
    val r = seen(cur); val pr = box(p)
    if (r.height() <= pr.height() * 0.8f) return false
    val pad = min(pr.height() * 0.12f, 120 * Look.px)
    val l = live(p.key)
    val left = if (way == 3) min(r.bottom - pr.bottom + pad, room(p).second - l.ty) else min(pr.top + pad - r.top, l.ty)
    if (left < 8 * Look.px) return false
    scroll(p, l.tx, l.ty + min(left, pr.height() * 0.6f) * (if (way == 3) 1 else -1), true)
    return true
  }
  /** Scrolls whatever it's in until it shows with some room around it. */
  fun reveal(e: El, glide: Boolean) {
    var p = e.over
    while (p != null) {
      if (p.st.sx || p.st.sy) {
        wideAs(p)
        val (mx, my) = room(p)
        val r = seen(e); val line = up(e) { it.row }?.takeIf { q -> up(q) { it === p } != null }?.let { seen(it) } ?: r; val pr = box(p)
        var dx = 0f; var dy = 0f
        val l = live(p.key)
        if (p.st.sy && my > 1) {
          val pad = min(pr.height() * 0.12f, 120 * Look.px)
          dy = when {
            p.snap -> line.top - pr.top
            up(e) { it.top } != null -> -l.ty
            line.top < pr.top + pad -> line.top - pr.top - pad
            line.bottom > pr.bottom - pad -> min(line.bottom - pr.bottom + pad, line.top - pr.top - pad)
            else -> 0f
          }
        }
        if (p.st.sx && mx > 1) {
          val pad = min(pr.width() * 0.06f, 120 * Look.px)
          dx = if (r.left < pr.left + pad) r.left - pr.left - pad else if (r.right > pr.right - pad) r.right - pr.right + pad else 0f
        }
        if (dx != 0f || dy != 0f || l.tx > mx || l.ty > my || l.tx < -mx) scroll(p, l.tx + dx, l.ty + dy, glide)
      }
      p = p.over
    }
  }
  /** How far what's in it reaches. */
  private fun wideAs(p: El) { if (p.st.sx) p.inW = max(p.w, if (p.rtl) p.w - (p.kids.minOfOrNull { it.x } ?: 0f) + p.st.p[0] else (p.kids.maxOfOrNull { it.x + it.w } ?: 0f) + p.st.p[2]) }
  private fun scroll(p: El, x: Float, y: Float, glide: Boolean) {
    val (mx, my) = room(p)
    val l = live(p.key)
    val tx = if (p.rtl) x.coerceIn(-mx, 0f) else x.coerceIn(0f, mx); val ty = y.coerceIn(0f, my)
    if (tx == l.tx && ty == l.ty) return
    l.tx = tx; l.ty = ty
    scrolled(p.key)
    if (glide && !still) { l.fx = l.sx; l.fy = l.sy; l.go = true /* from when it's painted: the first step isn't skipped if that takes a while */ } else { l.sx = tx; l.sy = ty; l.st = 0 }
    invalidate()
  }
  fun top(key: String) { live[key]?.let { it.tx = 0f; it.ty = 0f; it.sx = 0f; it.sy = 0f; it.st = 0 } }

  private var bare = false
  /** Painted once elsewhere, as it is when nothing moves any more and the highlight is somewhere else. */
  fun picture(c: Canvas) { still = true; bare = true; dirty = true; try { onDraw(c) } finally { still = false; bare = false; dirty = true } }
  fun ok() { ready(); get(at)?.act?.invoke() }
  fun held(): Boolean = get(at)?.hold?.let { it(); true } ?: false

  // ------------------------------------------------------------------ paint
  private val p = Paint(Paint.ANTI_ALIAS_FLAG)
  private val r1 = RectF(); private val r2 = RectF()
  private val shape = Path()
  private var clock = 0L
  /** How many pictures it has drawn. */
  var drawn = 0L; private set

  override fun onDraw(c: Canvas) {
    if (dirty) make()
    val r = root ?: return
    clock = if (still) SystemClock.uptimeMillis() else android.view.animation.AnimationUtils.currentAnimationTimeMillis(); moving = false; drawn++; ax = 0f; ay = 0f; range = null
    val t0 = System.nanoTime(); painting = true; try { draw(c, r, Look.ink); if (Build.VERSION.SDK_INT >= 29 && c.isHardwareAccelerated) near(c, r) } finally { painting = false; alive = false }; costs[3] = (System.nanoTime() - t0) / 1e6f
    if (moving) postInvalidateOnAnimation()
    if (roll != null && !still) beat()
  }
  private fun step(from: Float, to: Float, t0: Long, ms: Float): Float { if (still || t0 == 0L) return to; val k = (clock - t0) / ms; if (k >= 1) return to; moving = true; return from + (to - from) * ease.getInterpolation(max(0f, k)) }

  // --- What glides (the highlight growing, lists) is painted once; after that only its place or size changes, which the graphics chip
  // does by itself, and only that part of the screen is drawn anew.
  private class Mover(val n: Any, val l: Live, val grows: Boolean)
  private val movers = ArrayList<Mover>(); private var beats = false
  /** Something tiny over the page whose drawing makes the TV take up the new places. */
  var kick: View? = null
  private fun hard(c: Canvas) = !still && Build.VERSION.SDK_INT >= 29 && c.isHardwareAccelerated && kick != null
  private fun move(n: Any, l: Live, grows: Boolean) { if (movers.none { it.n === n && it.grows == grows }) movers.add(Mover(n, l, grows)); beat() }
  private fun beat() { if (!beats && isAttachedToWindow) { beats = true; android.view.Choreographer.getInstance().postFrameCallback(tick) } }
  private val tick = android.view.Choreographer.FrameCallback { now -> beats = false; if (Build.VERSION.SDK_INT >= 29) glide(now / 1000000) }
  @androidx.annotation.RequiresApi(29) private fun glide(now: Long) {
    clock = now; val was = moving
    val i = movers.iterator()
    while (i.hasNext()) { val m = i.next(); moving = false; place(m.n as RenderNode, m.l, m.grows); if (!moving) i.remove() }
    moving = was
    val r = roll?.takeIf { rolls() }; r?.step(now)
    kick?.invalidate(); if (movers.isNotEmpty() || r != null) beat()
  }
  @androidx.annotation.RequiresApi(29) private fun place(n: RenderNode, l: Live, grows: Boolean) {
    if (grows) { l.grow = step(l.from, l.to, l.t, 170f); n.setScaleX(l.grow); n.setScaleY(l.grow) }
    else { if (l.st != 0L) { l.sx = step(l.fx, l.tx, l.st, 260f); l.sy = step(l.fy, l.ty, l.st, 260f) } else { l.sx = l.tx; l.sy = l.ty }; n.setTranslationX(-l.sx); n.setTranslationY(-l.sy) }
  }
  private var roll: Roll? = null; private var shows = true
  /** Whether the news strip can be seen: only then does it go on. */
  var strip: () -> Boolean = { true }
  private fun rolls() = shows && strip() && Build.VERSION.SDK_INT >= 29 && (roll?.node as? RenderNode)?.hasDisplayList() == true
  override fun onWindowVisibilityChanged(v: Int) { super.onWindowVisibilityChanged(v); shows = v == VISIBLE; if (shows && roll != null) beat() }
  /** Where what's being painted is in the list it's in, and which part of that list will come into sight. */
  private var ax = 0f; private var ay = 0f; private var range: RectF? = null

  private fun draw(c: Canvas, e: El, words: Int) {
    val s = e.st
    if (s.disp == Style.GONE) return
    val tint = s.color?.on(words) ?: words
    var alpha = s.opacity
    if (e.share == -1f && e.gone != 1f || live[e.key]?.a?.isNaN() == false && e.key.startsWith("fade:")) {
      val l = live(e.key)
      if (l.a.isNaN()) { l.a = if (still) e.gone else 1f - e.gone; l.af = l.a; l.at = e.gone; l.ast = if (still) 0 else clock }
      if (l.at != e.gone) { l.af = l.a; l.at = e.gone; l.ast = clock }
      l.a = step(l.af, l.at, l.ast, 200f)
      alpha *= l.a
    }
    if (e.showsFor.isNotEmpty()) { val l = live("for:${e.showsFor}"); val on = if (e.showsFor == at) 1f else 0f; if (l.a.isNaN()) { l.a = on; l.at = on }; if (l.at != on) { l.af = l.a; l.at = on; l.ast = clock }; l.a = step(l.af, l.at, l.ast, 200f); alpha *= l.a }
    if (alpha <= 0.004f) return
    val save = c.save()
    if (e.slide.isNotEmpty()) { val q = ways.getOrPut(e.slide) { Way(e.x, e.y) }; var k = if (still || q.t == 0L) 1f else min(1f, (clock - q.t) / 620f); if (q.x != e.x || q.y != e.y) { val g = Moves.slide.getInterpolation(k); q.fx = q.fx + (q.x - q.fx) * g; q.fy = q.fy + (q.y - q.fy) * g; if (q.t == 0L) { q.fx = q.x; q.fy = q.y }; q.x = e.x; q.y = e.y; q.t = clock; k = if (still) 1f else 0f }
      if (k < 1) { moving = true; val g = Moves.slide.getInterpolation(k) - 1; c.translate((e.x - q.fx) * g, (e.y - q.fy) * g) } }
    c.translate(e.x + (s.tx?.of(e.w) ?: 0f), e.y + (s.ty?.of(e.h) ?: 0f))
    if (e.keeps && !still && Build.VERSION.SDK_INT >= 29 && c.isHardwareAccelerated && whole(c, e, s, tint)) { c.restoreToCount(save); return }
    var rises: Live? = null
    e.anim?.let { m -> val t0 = born.getOrPut(m.id) { clock }; val t = if (still) 1e6f else (clock - t0 - m.wait).toFloat(); val a = Moves.go(m.kind, c, t, e.w, e.h); if (a < 0) moving = true; alpha *= abs(a); if (alpha <= 0.004f) { c.restoreToCount(save); return } }
    if (e.nav) {
      // Out of sight in a long list.
      val far = 90 * Look.px; val g = range; if (g != null) { if (ax + e.x > g.right + far || ax + e.x + e.w < g.left - far || ay + e.y > g.bottom + far || ay + e.y + e.h < g.top - far) { c.restoreToCount(save); return } } else @Suppress("DEPRECATION") if (!hard(c) && c.quickReject(-far, -far, e.w + far, e.h + far, Canvas.EdgeType.BW)) { c.restoreToCount(save); return }
      val l = live(e.key)
      if (l.to != s.scale) { l.from = l.grow; l.to = s.scale; l.t = clock }
      if (hard(c)) { rises = l } else l.grow = step(l.from, l.to, l.t, 170f)
      if (rises == null && l.grow != 1f) c.scale(l.grow, l.grow, e.w * e.pivot, e.h / 2)
    } else if (s.scale != 1f) c.scale(s.scale, s.scale, e.w / 2, e.h / 2)
    if (s.turn != 0f) c.rotate(s.turn, e.w / 2, e.h / 2)
    if (alpha < 0.996f) { val o = 60 * Look.px; c.saveLayerAlpha(-o, -o, e.w + o, e.h + o, (alpha * 255).toInt()) }
    val x0 = ax; val y0 = ay; ax += e.x; ay += e.y
    val up = rises
    if (up != null && Build.VERSION.SDK_INT >= 29) {
      if (!plain(e)) e.drawnAt = 0
      kept(c, e, s, tint) { n -> n.setPivotX(e.w * e.pivot); n.setPivotY(e.h / 2); val was = moving; moving = false; place(n, up, true); if (moving) move(n, up, true); moving = was }
    } else body(c, e, s, tint)
    ax = x0; ay = y0
    c.restoreToCount(save)
  }

  /** A page the highlight isn't on: painted once, and put there again as it is until something on it changes. */
  @androidx.annotation.RequiresApi(29) private fun whole(c: Canvas, e: El, s: Style, tint: Int): Boolean {
    if (get(at)?.let { b -> up(b) { it === e } } != null) return false
    val l = e.scrolls0 ?: ArrayList<El>().also { l -> fun go(k: El) { if (k.st.sx || k.st.sy) l.add(k); k.kids.forEach { go(it) } }; go(e); e.scrolls0 = l }
    val now = FloatArray(l.size * 2) { i -> live(l[i / 2].key).let { if (i % 2 == 0) it.tx else it.ty } }
    if (alive || !now.contentEquals(e.spots0)) { e.spots0 = now; e.drawnAt = 0 }
    kept(c, e, s, tint); return true
  }
  /** What it was painted as before, if nothing in it has changed since: then the graphics chip still knows it. */
  @androidx.annotation.RequiresApi(29) private inline fun kept(c: Canvas, e: El, s: Style, tint: Int, set: (RenderNode) -> Unit = {}) {
    var n = e.node0 as? RenderNode
    if (n == null || e.drawnAt == 0 || e.tint0 != tint || !n.hasDisplayList() /* it was off the screen: then it's forgotten */) {
      if (n == null) n = RenderNode("part").apply { clipToBounds = false }
      n.setPosition(0, 0, max(1, e.w.toInt()), max(1, e.h.toInt()))
      val was = moving; val spun0 = spun; val hole0 = hole; moving = false; spun = false; hole = false
      val rc = n.beginRecording(); try { body(rc, e, s, tint) } finally { n.endRecording() }
      e.node0 = n; e.tint0 = tint; e.drawnAt = if (moving || spun || hole) 0 else 1
      moving = moving || was; spun = spun || spun0; hole = hole || hole0
    }
    set(n)
    c.drawRenderNode(n)
  }
  /** While the menu is open: pages that were painted already stay known to the graphics chip, by being there without showing. */
  var beside: () -> Collection<El> = { emptyList() }
  @androidx.annotation.RequiresApi(29) private fun near(c: Canvas, r: El) {
    val l = beside(); if (l.isEmpty()) return
    c.save(); c.clipRect(0, 0, 0, 0)
    for (e in l) { if (up(e) { it === r } != null) continue; val n = e.node0 as? RenderNode ?: continue; if (n.hasDisplayList()) c.drawRenderNode(n) }
    c.restore()
  }
  /** A button with nothing in it that moves or shows by itself. */
  private fun plain(e: El): Boolean {
    fun ok(k: El): Boolean = !(k !== e && (k.nav || k.key.startsWith("fade:")) || k.paint != null || k.showsFor.isNotEmpty() || k.anim != null || k.slide.isNotEmpty() || k.st.sx || k.st.sy) && k.kids.all { ok(it) }
    if (e.plain0 == 0) e.plain0 = if (ok(e)) 1 else 2
    return e.plain0 == 1
  }
  /** Works out a page that isn't shown yet, and paints it. */
  fun ahead(r: El, e: El) {
    r.dress(null, false); Flow.page(r, width.toFloat(), height.toFloat()); count = 0
    fun go(k: El) { if ((k.st.sx || k.st.sy) && (k.key.isEmpty() || k.counted)) { k.key = "scroll${count++}"; k.counted = true }; k.kids.forEach { go(it) } }; go(e)
  }

  private fun rounds(e: El, s: Style): Float = if (s.pill) min(e.w, e.h) / 2 else min(s.round.max(), min(e.w, e.h) / 2)
  private fun trace(e: El, s: Style, rect: RectF, more: Float = 0f): Path {
    shape.rewind()
    val even = s.pill || (s.round[0] == s.round[1] && s.round[1] == s.round[2] && s.round[2] == s.round[3])
    if (even) { val q = rounds(e, s).let { if (it > 0) max(0f, it + more) else 0f }; shape.addRoundRect(rect, q, q, Path.Direction.CW) }
    else shape.addRoundRect(rect, FloatArray(8) { s.round[intArrayOf(0, 1, 3, 2)[it / 2].let { i -> if (i == 3) 3 else i }] }, Path.Direction.CW)
    return shape
  }

  private fun body(c: Canvas, e: El, s: Style, tint: Int) {
    val q = rounds(e, s)
    r1.set(0f, 0f, e.w, e.h)
    for (h in s.shades) if (!(Look.calm && e.nav && h.blur > 0)) shade(c, e, s, h, q)
    if (s.ring > 0) edge(c, q, s.ring, s.ringC?.on(tint) ?: tint, !s.ringIn)
    val back = s.bg?.on(tint) ?: 0
    p.reset(); p.isAntiAlias = true
    if (back ushr 24 != 0) { p.color = back; fill(c, e, s, q) }
    val g = s.grad ?: (e.back as? Grad)
    if (g != null) { p.color = Color.BLACK; p.shader = shader(g, e.w, e.h); fill(c, e, s, q); p.shader = null }
    if (s.toward > 0) {
      val a = s.stops[0]?.on(tint) ?: 0; val m = s.stops[1]?.on(tint); val b = s.stops[2]?.on(tint) ?: 0
      // (To nothing: the same colour thinning out, not through grey.)
      val a1 = if (a == 0) (m ?: b) and 0xffffff else a; val b1 = if (b == 0) (m ?: a) and 0xffffff else b
      val (x0, y0, x1, y1) = when (s.toward) { 1 -> arrayOf(0f, e.h, 0f, 0f); 2 -> arrayOf(0f, 0f, e.w, 0f); 3 -> arrayOf(0f, 0f, 0f, e.h); else -> arrayOf(e.w, 0f, 0f, 0f) }
      p.color = Color.BLACK; p.shader = LinearGradient(x0, y0, x1, y1, if (m != null) intArrayOf(a1, m, b1) else intArrayOf(a1, b1), null, Shader.TileMode.CLAMP); fill(c, e, s, q); p.shader = null
    }
    (e.back as? Int)?.let { p.color = it; fill(c, e, s, q) }
    if (s.bc != null && s.bw.any { it > 0 }) {
      val col = s.bc!!.on(tint)
      if (s.bw[0] == s.bw[1] && s.bw[1] == s.bw[2] && s.bw[2] == s.bw[3]) { p.color = col; p.style = Paint.Style.STROKE; p.strokeWidth = s.bw[0]; r2.set(r1); r2.inset(s.bw[0] / 2, s.bw[0] / 2); if (s.pill || s.round.all { it == s.round[0] }) { val k = max(0f, q - s.bw[0] / 2); c.drawRoundRect(r2, k, k, p) } else c.drawPath(trace(e, s, r2, -s.bw[0] / 2), p); p.style = Paint.Style.FILL }
      else { p.color = col; if (s.bw[1] > 0) c.drawRect(0f, 0f, e.w, s.bw[1], p); if (s.bw[3] > 0) c.drawRect(0f, e.h - s.bw[3], e.w, e.h, p); if (s.bw[0] > 0) c.drawRect(0f, 0f, s.bw[0], e.h, p); if (s.bw[2] > 0) c.drawRect(e.w - s.bw[2], 0f, e.w, e.h, p) }
    }
    e.paint?.invoke(c, e.w, e.h)
    e.roll?.let { r -> r.at(e.w, e.h); if (Build.VERSION.SDK_INT >= 29 && hard(c)) { roll = r; r.step(clock); c.save(); c.clipRect(0f, 0f, e.w, e.h); c.drawRenderNode(r.node as RenderNode); c.restore(); beat() } else { r.still(c); if (!still && Build.VERSION.SDK_INT < 29) moving = true } }
    when (e.kind) {
      El.WORDS -> letters(c, e, s, tint)
      El.ICON -> icon(c, e, tint, s.fill?.on(tint))
      El.PICTURE -> picture(c, e, s, q)
    }
    if (e.kids.isEmpty()) return
    val cut = s.clip
    if (cut) { c.save(); r2.set(s.bw[0], s.bw[1], e.w - s.bw[2], e.h - s.bw[3]); if (s.trunc) r2.inset(0f, -e.h) ; if (q > 0.5f) c.clipPath(trace(e, s, r2, -s.bw[0])) else c.clipRect(r2) }
    if (s.sx || s.sy) {
      val l = live(e.key)
      wideAs(e)
      val (mx, my) = room(e)
      if (l.ty > my) { l.ty = my; l.sy = my }
      if (l.go) { l.go = false; l.st = clock }
      if (Build.VERSION.SDK_INT >= 29 && hard(c)) {
        if (abs(l.tx) > mx) { l.tx = if (l.tx < 0) -mx else mx; l.sx = l.tx }
        slip(c, e, s, l, tint); if (cut) c.restore(); return
      }
      if (l.st != 0L) { l.sx = step(l.fx, l.tx, l.st, 260f); l.sy = step(l.fy, l.ty, l.st, 260f) } else { l.sx = l.tx; l.sy = l.ty }
      if (abs(l.tx) > mx) { l.tx = if (l.tx < 0) -mx else mx; l.sx = l.tx }
      c.translate(-l.sx, -l.sy)
    }
    kids(c, e, s, tint, if (s.sy) live(e.key).sy else 0f)
    if (cut) c.restore()
  }
  /** What's in a list: painted once, as far as it will come into sight, then moved. */
  @androidx.annotation.RequiresApi(29) private fun slip(c: Canvas, e: El, s: Style, l: Live, tint: Int) {
    val n = e.slip0 as? RenderNode ?: RenderNode("list").apply { clipToBounds = false; e.slip0 = this }
    n.setPosition(0, 0, max(1, e.w.toInt()), max(1, e.h.toInt()))
    val was = moving; moving = false; place(n, l, false); if (moving) move(n, l, false); moving = was
    val x0 = ax; val y0 = ay; val g0 = range; ax = 0f; ay = 0f
    range = RectF(min(l.sx, l.tx), min(l.sy, l.ty), max(l.sx, l.tx) + e.w, max(l.sy, l.ty) + e.h)
    val rc = n.beginRecording(); try { kids(rc, e, s, tint, 0f) } finally { n.endRecording(); ax = x0; ay = y0; range = g0 }
    c.drawRenderNode(n)
  }
  private fun kids(c: Canvas, e: El, s: Style, tint: Int, sy: Float) {
    // What's meant to lie under or over the rest: in that order.
    var order: List<El> = e.kids
    if (e.kids.any { it.st.z != 0 || it.key == at && it.nav || it.st.pos > 0 }) order = e.kids.sortedBy { k -> if (k.st.z != 0) k.st.z * 4 else if (k.nav && k.key == at) 3 else if (k.st.pos > 0) 1 else 0 }
    val g = range; val top = if (s.sy && g != null) g.top else sy; val low = if (s.sy && g != null) g.bottom else sy + e.h
    for (k in order) {
      // Far outside of what shows: nothing to draw.
      if (s.sy && k.st.pos != 3 && (k.y + k.h < top - 80 * Look.px || k.y > low + 80 * Look.px)) continue
      draw(c, k, tint)
    }
  }
  private fun fill(c: Canvas, e: El, s: Style, q: Float) { if (q <= 0.5f) c.drawRect(0f, 0f, e.w, e.h, p) else if (s.pill || s.round.all { it == s.round[0] }) { r1.set(0f, 0f, e.w, e.h); c.drawRoundRect(r1, q, q, p) } else { r1.set(0f, 0f, e.w, e.h); c.drawPath(trace(e, s, r1), p) } }
  /** A line around it: outside, or just within. */
  private fun edge(c: Canvas, q: Float, w: Float, col: Int, out: Boolean) {
    p.reset(); p.isAntiAlias = true; p.color = col
    val a = RectF(r1); val b = RectF(r1)
    if (out) a.inset(-w, -w) else b.inset(w, w)
    val qa = if (q > 0) (if (out) q + w else q) else 0f; val qb = if (q > 0) (if (out) q else max(0f, q - w)) else 0f
    c.drawDoubleRoundRect2(a, qa, b, qb, p)
  }
  private fun Canvas.drawDoubleRoundRect2(a: RectF, qa: Float, b: RectF, qb: Float, p: Paint) {
    if (Build.VERSION.SDK_INT >= 29) drawDoubleRoundRect(a, qa, qa, b, qb, qb, p) else drawPath(Path().apply { fillType = Path.FillType.EVEN_ODD; addRoundRect(a, qa, qa, Path.Direction.CW); addRoundRect(b, qb, qb, Path.Direction.CW) }, p)
  }
  private fun shade(c: Canvas, e: El, s: Style, h: Shade, q: Float) {
    if (h.blur <= 0f && h.x == 0f && h.y == 0f) { edge(c, q, h.spread, h.c, true); return }
    p.reset(); p.isAntiAlias = true; p.color = h.c
    if (h.blur > 0) p.maskFilter = blur(h.blur)
    c.save()
    // (Not under the box itself: it can be glass.)
    if (Build.VERSION.SDK_INT >= 26) c.clipOutPath(trace(e, s, r1)) else @Suppress("DEPRECATION") c.clipPath(trace(e, s, r1), Region.Op.DIFFERENCE)
    r2.set(r1); r2.inset(-h.spread, -h.spread); r2.offset(h.x, h.y)
    val k = if (q > 0) max(0f, q + h.spread) else 0f
    c.drawRoundRect(r2, k, k, p)
    c.restore()
    p.maskFilter = null
  }
  private val blurs = HashMap<Float, BlurMaskFilter>()
  private fun blur(b: Float) = blurs.getOrPut(b) { BlurMaskFilter(max(0.5f, (b / 2 - 0.5f) / 0.57735f), BlurMaskFilter.Blur.NORMAL) }

  private fun letters(c: Canvas, e: El, s: Style, tint: Int) {
    val pen = e.pen
    pen.color = tint
    pen.isUnderlineText = s.under
    val h = e.glow
    if (h != null) pen.setShadowLayer(max(0.5f, (h.blur / 2 - 0.5f) / 0.57735f), h.x, h.y, h.c) else pen.clearShadowLayer()
    val left = s.p[0] + s.bw[0]; val room = e.w - left - s.p[2] - s.bw[2]
    var y = s.p[1] + s.bw[1] + Flow.stand(e)
    for (l in e.lines ?: return) {
      val x = left + when (e.align) { 1 -> (room - l.w) / 2; 2 -> if (e.rtl) 0f else room - l.w; 3 -> 0f; 4 -> room - l.w; else -> if (e.rtl) room - l.w else 0f }
      val m = e.mark
      if (m == null || m.last < l.from || m.first >= l.from + l.s.length) c.drawText(l.s, x, y, pen)
      else {
        // Some of its words in the accent colour: piece by piece, from the side they start on.
        val a = (m.first - l.from).coerceIn(0, l.s.length); val b = (m.last + 1 - l.from).coerceIn(a, l.s.length)
        var at = if (e.rtl) x + l.w else x
        for ((i, q) in listOf(l.s.substring(0, a), l.s.substring(a, b), l.s.substring(b)).withIndex()) { if (q.isEmpty()) continue
          val u = if (i == 1 && e.bold) Pens.get(e.face, 600, e.size, e.track, e.tab) else pen
          val w = Pens.wide(u, q); u.color = if (i == 1) Look.accent else tint
          if (e.rtl) at -= w
          val n = Pens.VERSE.find(q)
          if (n == null) c.drawText(q, at, y, u) else {
            Pens.sign(c, q, at, y, u)
          }
          if (!e.rtl) at += w }
      }
      y += e.lineH
    }
  }
  private fun icon(c: Canvas, e: El, tint: Int, fill: Int?) {
    val i = Icons.get(context, e.src) ?: return
    val k = min(e.w / i.w, e.h / i.h)
    c.save(); c.translate((e.w - i.w * k) / 2, (e.h - i.h * k) / 2); c.scale(k, k)
    p.reset(); p.isAntiAlias = true; p.strokeCap = Paint.Cap.ROUND; p.strokeJoin = Paint.Join.ROUND; p.strokeWidth = if (e.share > 0) e.share else i.sw
    for (q in i.parts) {
      if (q.fill || fill != null) { p.style = Paint.Style.FILL; p.color = fill ?: tint; c.drawPath(q.path, p) }
      if (q.line) { p.style = Paint.Style.STROKE; p.color = tint; c.drawPath(q.path, p) }
    }
    c.restore()
  }
  private fun picture(c: Canvas, e: El, s: Style, q: Float) {
    val b = Pics.get(e.src, e.w.toInt(), e.h.toInt()) ?: run { hole = true; return }
    val m = Matrix()
    val k = if (s.cover) max(e.w / b.width, e.h / b.height) else min(e.w / b.width, e.h / b.height)
    m.setScale(k, k); m.postTranslate((e.w - b.width * k) / 2, (e.h - b.height * k) / 2)
    p.reset(); p.isAntiAlias = true; p.isFilterBitmap = true
    if (q > 0.5f || s.cover) { p.shader = BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { setLocalMatrix(m) }; r1.set(0f, 0f, e.w, e.h); if (!s.cover) r1.set((e.w - b.width * k) / 2, (e.h - b.height * k) / 2, (e.w + b.width * k) / 2, (e.h + b.height * k) / 2); c.drawRoundRect(r1, q, q, p); p.shader = null }
    else c.drawBitmap(b, m, p)
  }

  companion object {
    fun shader(g: Grad, w: Float, h: Float): Shader {
      if (g.oval) return RadialGradient(0f, 0f, 1f, g.colors, g.at, Shader.TileMode.CLAMP).apply { setLocalMatrix(Matrix().apply { setScale(max(1f, w / 2), max(1f, h / 2)); postTranslate(w / 2, h / 2) }) }
      if (g.radial) return RadialGradient(w / 2, h / 2, max(1f, kotlin.math.hypot(w, h) / 2), g.colors, g.at, Shader.TileMode.CLAMP)
      val a = Math.toRadians(g.angle.toDouble()); val dx = sin(a).toFloat(); val dy = -cos(a).toFloat()
      val l = (abs(w * dx) + abs(h * dy)) / 2
      return LinearGradient(w / 2 - dx * l, h / 2 - dy * l, w / 2 + dx * l, h / 2 + dy * l, g.colors, g.at, Shader.TileMode.CLAMP)
    }
  }
}

/** The ways things come in and move (as the games' styles have them on the web). */
object Moves {
  private fun ease(a: Float, b: Float, c: Float, d: Float) = PathInterpolator(a, b, c, d)
  val slide = ease(0.3f, 1.25f, 0.4f, 1f); private val inn = ease(0.2f, 1.2f, 0.35f, 1f); private val rise = ease(0.2f, 1.1f, 0.3f, 1f); private val pop = ease(0.3f, 1.9f, 0.5f, 1f); private val right = ease(0.3f, 1.6f, 0.5f, 1f)
  private val count = ease(0.2f, 1.4f, 0.4f, 1f); private val icon = ease(0.3f, 1.7f, 0.45f, 1f); private val boom = ease(0.1f, 0.9f, 0.3f, 1f); private val both = ease(0.42f, 0f, 0.58f, 1f)
  /** There and back again. */
  fun swing(t: Float, ms: Float): Float { val k = t.coerceAtLeast(0f) / ms; val n = k.toInt(); return both.getInterpolation(if (n % 2 == 0) k - n else 1 - (k - n)) }
  /** Puts [c] where it is after [t] ms. Its answer: how much of it shows; below zero (that much, too): it's still going. */
  fun go(kind: String, c: Canvas, t: Float, w: Float, h: Float): Float {
    val r = Look.rem; val x = w / 2; val y = h / 2
    fun k(ms: Float, e: PathInterpolator) = e.getInterpolation((t / ms).coerceIn(0f, 1f))
    fun out(a: Float, ms: Float) = a.coerceIn(0.001f, 1f).let { if (t < ms) -it else it }
    return when (kind) {
      "in" -> { val q = k(420f, inn); c.translate(0f, 2.5f * r * (1 - q)); val s = 0.94f + 0.06f * q; c.scale(s, s, x, y); out(q, 420f) }
      "rise" -> { val q = k(460f, rise); c.translate(0f, 3 * r * (1 - q)); out(q, 460f) }
      "pop" -> { val q = k(420f, pop); val s = 0.2f + 0.8f * q; c.scale(s, s, x, y); out(q, 420f) }
      "right" -> { val q = (t / 620f).coerceIn(0f, 1f); val s = if (q < 0.4f) 1 + 0.06f * right.getInterpolation(q / 0.4f) else 1.06f - 0.06f * right.getInterpolation((q - 0.4f) / 0.6f); c.scale(s, s, x, y); out(1f, 620f) }
      "count" -> { val q = (t / 900f).coerceIn(0f, 1f); val s: Float; var turn = 0f; val a: Float
        if (q < 0.35f) { val g = count.getInterpolation(q / 0.35f); s = 2.6f - 1.6f * g; turn = -8 * (1 - g); a = g } else if (q < 0.78f) { s = 1 - 0.06f * count.getInterpolation((q - 0.35f) / 0.43f); a = 1f } else { val g = count.getInterpolation((q - 0.78f) / 0.22f); s = 0.94f - 0.44f * g; a = 1 - g }
        c.rotate(turn, x, y); c.scale(s, s, x, y); out(a, 900f) }
      "icon" -> { val q = k(700f, icon); c.rotate(-140 * (1 - q), x, y); val s = 0.1f + 0.9f * q; c.scale(s, s, x, y); out(q, 700f) }
      "hop" -> { c.translate(0f, -1.1f * r * swing(t, 640f)); -1f }
      "nudge" -> { val q = (t / 560f).coerceIn(0f, 1f) * 5; val n = q.toInt().coerceAtMost(4); val g = both.getInterpolation(q - n); val at = floatArrayOf(0f, -2f, 2f, -2f, 2f, 0f); val big = floatArrayOf(1f, 1.07f, 1.07f, 1.07f, 1.07f, 1f); val s = big[n] + (big[n + 1] - big[n]) * g; c.rotate(at[n] + (at[n + 1] - at[n]) * g, x, y); c.scale(s, s, x, y); out(1f, 560f) }
      "boom" -> { val q = (t / 700f).coerceIn(0f, 1f); val s: Float; val a: Float; if (q < 0.4f) { s = 0.1f + 1.3f * boom.getInterpolation(q / 0.4f); a = 1f } else { val g = boom.getInterpolation((q - 0.4f) / 0.6f); s = 1.4f + 0.4f * g; a = 1 - g }; c.scale(s, s, x, y); out(a, 700f) }
      "run" -> { val g = swing(t, 320f); c.rotate(-3 + 6 * g, x, h * 0.9f); c.translate(0f, h * (0.02f - 0.07f * g)); -1f }
      else -> 1f
    }
  }
}
