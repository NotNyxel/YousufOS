package com.nyxel.yousufos

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.os.Handler
import android.os.Looper
import android.view.Choreographer
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.PathInterpolator
import android.webkit.WebView
import android.widget.FrameLayout
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.exp

/**
 * Falcon Mode: everything on the screen drawn by the TV itself. The page stays
 * behind it as the one that knows things, but none of it is ever painted
 * (lib/falcon.js describes it, Scene.kt draws it). The arrows move the
 * highlight and scroll here, on the next frame; the page hears of it a moment
 * later, and of an OK at once.
 */
@SuppressLint("ViewConstructor")
class Falcon(private val act: Activity, private val web: () -> WebView?) : FrameLayout(act) {
  companion object {
    @SuppressLint("StaticFieldLeak")
    var view: Falcon? = null
    private val SNAP = PathInterpolator(0.16f, 0.9f, 0.3f, 1f)
    private const val TELL = 140L // ms the highlight rests before the page hears of it
  }

  private val main = Handler(Looper.getMainLooper())
  // Reading a description takes a moment: not on the thread that draws. One at
  // a time, so nothing overtakes anything.
  private val work = Executors.newSingleThreadExecutor { r -> Thread(r, "falcon") }
  private fun then(read: () -> (() -> Unit)?) {
    work.execute {
      val f = try { read() } catch (e: Exception) { android.util.Log.w("Falcon", e); null }
      if (f != null) main.post { try { f() } catch (e: Exception) { android.util.Log.w("Falcon", e) } }
    }
  }

  private val ground = Ground(act)
  private val menu = MenuView(act)
  private val top = Sheet(act)
  private val under = Paint()
  private var on = false
  private var where = "web"
  /** The button the highlight is on ("": none that's here). */
  private var cursor = ""
  private var k = 2f // the TV's pixels to one of the page's
  private var u = 16f // 1 rem
  private var raw = false // every key is the page's
  private var hasMenu = false

  init {
    clipChildren = false
    visibility = INVISIBLE
    setWillNotDraw(false)
    addView(top, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    isFocusable = false
    Pictures.dir = File(act.cacheDir, "pictures")
    Pictures.came = { id -> main.post { came(id) } }
    Pictures.ask = { id -> Bridge.emit("falcon-want", JSONObject.quote(id)) }
  }
  override fun onDraw(c: Canvas) {
    c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), under)
  }

  // ------------------------------------------------------------- from the interface
  fun ground(key: String, data: String) = then {
    val b = android.util.Base64.decode(data.substring(data.indexOf(',') + 1), android.util.Base64.DEFAULT)
    // (A photo from a camera is far bigger than the screen.)
    val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(b, 0, b.size, size)
    val screen = resources.displayMetrics
    var less = 1
    while (size.outWidth / (less * 2) >= screen.widthPixels && size.outHeight / (less * 2) >= screen.heightPixels) less *= 2
    val o = BitmapFactory.Options().apply { inSampleSize = less; if (android.os.Build.VERSION.SDK_INT >= 26 && !soft) inPreferredConfig = Bitmap.Config.HARDWARE }
    val p = BitmapFactory.decodeByteArray(b, 0, b.size, o) ?: return@then null;
    { ground.put(key, p) }
  }
  /** Tests paint in memory. */
  var soft = false
    set(v) { field = v; Pictures.soft = v }

  fun menu(json: String) = then {
    val s = menu.read(JSONObject(json));
    { menu.show(s) }
  }

  fun show(v: Boolean) = then {
    {
      if (v != on) {
        on = v
        visibility = if (v) VISIBLE else INVISIBLE
        if (v) com.nyxel.yousufos.nest.Host.view?.uncover()
        if (!v) { where = "web"; waiting = false; main.removeCallbacks(tell) }
      }
    }
  }

  // What's known, on the reading thread: a description only holds what's new.
  private sealed class Thing
  private class Chunk(val ops: List<Op>) : Thing() { val r = Scene.bounds(ops) }
  class Node(
    val r: RectF, val ops: List<Op>, val lit: List<Op>, val cap: List<Op>, val grow: Float, val pivot: Int, val dx: Float, val dy: Float,
    val trap: String, val line: String, val enter: String, val first: Boolean, val bar: Int, val adj: Boolean, val keys: String, val off: Boolean, val top: Boolean, val rowY: Float, val rowH: Float, val dim: Float,
  )
  private class Button(val n: Node, val o: JSONObject) : Thing()
  private class Layer(val head: JSONObject) : Thing() {
    val clip = head.optJSONArray("b")?.let { Scene.rect(it) }
    /** Its corners: two numbers for each, or none when they're square. */
    val round = head.optJSONArray("b")?.let { b -> FloatArray(8) { i -> (b.optJSONArray(4)?.optDouble(i / 2, 0.0) ?: b.optDouble(4, 0.0)).toFloat() } }?.takeIf { it.max() > 1f }
    val sc = head.optJSONArray("sc")?.let { floatArrayOf(it.optDouble(0).toFloat(), it.optDouble(1).toFloat()) }
    val max = head.optJSONArray("max")?.let { floatArrayOf(it.optDouble(0).toFloat(), it.optDouble(1).toFloat()) } ?: floatArrayOf(0f, 0f)
    val high = head.optInt("hi"); val rtl = head.has("rtl"); val snap = head.has("snap"); val own = head.has("own")
    val tx = head.optJSONArray("tx")?.let { a -> FloatArray(7) { i -> a.optDouble(i, 0.0).toFloat() } }
    val pv = head.optJSONArray("pv")?.let { floatArrayOf(it.optDouble(0).toFloat(), it.optDouble(1).toFloat()) }
    val alpha = head.optDouble("a", 1.0).toFloat()
    val play = head.optJSONObject("an")?.let { Play(it) }
  }
  private class Cube(val r: RectF, val n: Int, val roll: Int, val idle: Boolean) : Thing()
  private object Wall : Thing()
  private object Side : Thing()
  /** A thing in its place. */
  private class Spot(val id: String, val t: Thing, val kids: List<Spot>?)

  private val known = HashMap<String, Thing>()
  private fun node(n: JSONObject, ops: List<Op>? = null): Node {
    val l = n.optJSONObject("lit")
    val d = l?.optJSONArray("d")
    val rw = n.optJSONArray("rw")
    return Node(
      Scene.rect(n.getJSONArray("r")), ops ?: Scene.read(act, n.optJSONArray("o")), if (l != null) Scene.read(act, l.optJSONArray("o")) else Scene.read(act, n.optJSONArray("o")) + frame(n.getJSONArray("r")), Scene.read(act, l?.optJSONArray("cap")),
      l?.optDouble("g", 1.0)?.toFloat() ?: 1f, l?.optInt("px", -1) ?: -1, d?.optDouble(0)?.toFloat() ?: 0f, d?.optDouble(1)?.toFloat() ?: 0f,
      n.optString("tr"), n.optString("ln"), n.optString("en"), n.has("first"), n.optInt("bar"), n.has("adj"), n.optString("keys"), n.has("off"), n.has("top"),
      rw?.optDouble(0)?.toFloat() ?: 0f, rw?.optDouble(1)?.toFloat() ?: -1f, n.optDouble("a", 1.0).toFloat(),
    )
  }
  /** Until its own highlighted look has come: a line round it. */
  private fun frame(r: JSONArray): List<Op> {
    val q = Scene.rect(r).apply { inset(-2f, -2f) }
    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = u * 0.2f; color = Color.WHITE }
    return listOf(Op(false, q) { c -> c.drawRoundRect(q, u, u, p) })
  }
  private fun tree(a: JSONArray, seen: HashSet<String>): List<Spot> = (0 until a.length()).mapNotNull { i ->
    val x = a.get(i)
    val id = if (x is String) x else (x as JSONObject).getString("i")
    seen.add(id)
    if (id == "ground") return@mapNotNull Spot(id, Wall, null)
    if (id == "menu") return@mapNotNull Spot(id, Side, null)
    if (x is JSONObject) {
      x.optJSONArray("o")?.let { known[id] = Chunk(Scene.read(act, it)) }
      x.optJSONObject("n")?.let { known[id] = Button(node(it), it) }
      x.optJSONObject("d")?.let { known[id] = Cube(Scene.rect(it.getJSONArray("r")), it.optInt("n", 1), it.optInt("roll"), it.optInt("idle") == 1) }
      // Only how it looks highlighted is new.
      x.optJSONObject("q")?.let { q -> (known[id] as? Button)?.let { b -> known[id] = Button(node(b.o.put("lit", q), b.n.ops), b.o) } }
      x.optJSONObject("l")?.let { known[id] = Layer(it) }
    }
    val t = known[id] ?: return@mapNotNull null
    Spot(id, t, if (t is Layer) tree((x as JSONObject).getJSONArray("k"), seen) else null)
  }

  /** {k: the tree, at: the button the page is on, seq: the last press it knows of, scope: the buttons that count (a window is open), raw, u, px, canvas} */
  fun page(json: String) = then {
    val o = JSONObject(json)
    val seen = HashSet<String>()
    val all = tree(o.getJSONArray("k"), seen)
    known.keys.retainAll(seen)
    val scope = o.optJSONArray("scope")?.let { a -> (0 until a.length()).mapTo(HashSet()) { a.getString(it) } }
    val name = o.optString("name");
    {
      k = o.optDouble("px", 2.0).toFloat()
      u = o.optDouble("u", 16.0).toFloat()
      raw = o.has("raw")
      under.color = Scene.color(o.optString("canvas"), Color.BLACK)
      if (name != named) { named = name; Trail.step("Falcon: $name") }
      val before = views.size
      nodes.clear()
      hasMenu = false
      top.put(all)
      views.keys.retainAll(nodes.keys)
      scoped = scope
      if (before == 0 && views.isNotEmpty()) for (s in sheets.values) s.still()
      sheets.keys.retainAll(seen)
      settle(o.optString("at"), o.optLong("seq"))
    }
  }
  private var named = ""
  private var scoped: Set<String>? = null
  private val nodes = LinkedHashMap<String, Place>() // every button there is now, and where it's in
  private class Place(val n: Node, val sheet: Falcon.Sheet)
  private val views = HashMap<String, NodeView>()
  private val sheets = HashMap<String, Sheet>()

  /** The page has put the highlight somewhere (it knew of everything up to press number s). */
  fun at(id: String, s: Long) = then { { settle(id, s) } }
  private fun settle(id: String, s: Long) {
    if (s < seq && nodes.containsKey(cursor) && where == "page") return paint(false) // it hasn't heard yet
    if (s < seq && where == "menu") return paint(false)
    if (id.isEmpty()) {
      if (!nodes.containsKey(cursor) && where == "page") { cursor = ""; where = "web" }
      return paint(false)
    }
    val m = menu.find(id)
    if (m >= 0) {
      where = "menu"
      menu.moveTo(m)
    } else if (nodes.containsKey(id)) {
      where = "page"
      cursor = id
    } else where = "web"
    paint(false)
  }
  /** Presses up to this one have been dealt with. */
  fun done(s: Long) = main.post { heard = maxOf(heard, s) }

  /** Something slides, turns or grows: [[name, where to], ...] */
  fun moves(json: String) = then {
    val a = JSONArray(json)
    val l = (0 until a.length()).map { i -> val x = a.getJSONArray(i); val m = x.getJSONArray(1); x.getString(0) to FloatArray(7) { m.optDouble(it, 0.0).toFloat() } };
    { for ((id, m) in l) sheets[id]?.slide(m) }
  }

  private fun came(id: String) {
    menu.invalidate()
    fun has(l: List<Op>) = l.any { it.pic == id }
    fun look(g: ViewGroup) {
      for (i in 0 until g.childCount) when (val v = g.getChildAt(i)) {
        is ChunkView -> if (has(v.ops)) v.invalidate()
        is NodeView -> if (has(v.node.ops) || has(v.node.lit)) v.invalidate()
        is ViewGroup -> look(v)
      }
    }
    look(top)
  }

  /** The highlight as it should be. */
  private var litId = ""
  private fun paint(atOnce: Boolean) {
    menu.open(where == "menu")
    val now = if (where == "page" && !raw && scoped?.contains(cursor) != false) cursor else ""
    if (now != litId) {
      views[litId]?.lit(false, atOnce)
      litId = now
    }
    val p = nodes[now]
    views[now]?.lit(true, atOnce)
    caption(p)
  }
  private var captioned: Sheet? = null
  private fun caption(p: Place?) {
    val s = p?.sheet
    if (captioned !== s) captioned?.caption(null)
    captioned = s
    s?.caption(p.n.cap)
  }

  // ------------------------------------------------------------- to the interface
  private var seq = 0L // presses so far
  private var heard = 0L // ...that the page has dealt with
  private var askedAt = 0L
  private var waiting = false
  private val tell = Runnable {
    waiting = false
    say("falcon-at")
  }
  private fun say(what: String, more: JSONObject = JSONObject()) {
    val at = JSONArray()
    if (where == "page") {
      var s: Sheet? = nodes[cursor]?.sheet
      while (s != null) {
        if (s.scrolls) at.put(JSONArray().put(s.name).put(s.toX.toDouble()).put(s.toY.toDouble()))
        s = s.over
      }
    }
    Bridge.emit(what, more.put("i", if (where == "menu") menu.id() else cursor).put("seq", seq).put("sc", at).toString())
  }
  private var toldAt = 0L
  private fun rest() {
    seq++
    val now = android.os.SystemClock.uptimeMillis()
    if (!waiting) toldAt = now
    waiting = true
    main.removeCallbacks(tell)
    // Held down: the page hears of it on the way too, it has to bring what's next.
    main.postDelayed(tell, if (now - toldAt > 280) 0 else TELL)
  }
  private fun flush() {
    if (!waiting) return
    main.removeCallbacks(tell)
    tell.run()
  }

  // ------------------------------------------------------------- the remote
  private var okDown = false
  private var okLong = false
  /** True: the button was for something drawn here. */
  fun key(e: KeyEvent): Boolean {
    if (!on || raw || where == "web") return false
    val code = e.keyCode
    val down = e.action == KeyEvent.ACTION_DOWN
    if (Keys.isOk(code) || code == KeyEvent.KEYCODE_ENTER) {
      if (down && e.repeatCount == 0) {
        okDown = true
        okLong = false
        if (where == "page") views[cursor]?.press(true)
      } else if (down && okDown && !okLong && e.eventTime - e.downTime >= 550) {
        okLong = true
        views[cursor]?.press(false)
        ok(true)
      } else if (!down) {
        views[cursor]?.press(false)
        if (okDown && !okLong) ok(false)
        okDown = false
      }
      return true
    }
    val way = when (code) {
      KeyEvent.KEYCODE_DPAD_LEFT -> 0
      KeyEvent.KEYCODE_DPAD_RIGHT -> 1
      KeyEvent.KEYCODE_DPAD_UP -> 2
      KeyEvent.KEYCODE_DPAD_DOWN -> 3
      else -> {
        // Anything else is the page's business; it should know where we are.
        if (down) flush()
        return false
      }
    }
    if (down) go(way, e.repeatCount > 0)
    return true
  }
  private fun ok(long: Boolean) {
    main.removeCallbacks(tell)
    waiting = false
    seq++
    say("falcon-ok", JSONObject().put("long", long))
  }
  /** An arrow that's the page's: a slider, the end of what's known here. */
  private fun pass(way: Int, again: Boolean) {
    val now = android.os.SystemClock.uptimeMillis()
    if (again && (now - askedAt < 90 || heard < seq && now - askedAt < 700)) return
    askedAt = now
    main.removeCallbacks(tell)
    waiting = false
    seq++
    say("falcon-key", JSONObject().put("key", arrayOf("ArrowLeft", "ArrowRight", "ArrowUp", "ArrowDown")[way]))
  }

  private fun go(way: Int, again: Boolean) {
    if (where == "page") {
      val n = nodes[cursor]?.n
      if (n == null || way < 2 && (n.adj || 'x' in n.keys) || way >= 2 && 'y' in n.keys || n.bar > 0 && way >= 2) return pass(way, again)
      if (way >= 2 && within(way)) return rest()
      val to = lead(way)
      if (to == "menu") {
        if (again) return // holding Left stops at the page's edge
        where = "menu"
        menu.here()
        paint(false)
        rest()
      } else if (to != null) {
        cursor = to
        reveal(to)
        paint(false)
        rest()
      } else if (!again) pass(way, false)
      return
    }
    if (way >= 2) {
      if (menu.step(if (way == 3) 1 else -1)) rest()
    } else if ((way == 1) != menu.rtl) {
      main.removeCallbacks(tell)
      waiting = false
      seq++
      say("falcon-in")
    }
  }

  /** Where a button is on the screen, once what's scrolling has arrived. */
  private fun seen(p: Place, r: RectF = p.n.r): RectF {
    val o = RectF(r)
    var s: Sheet? = p.sheet
    while (s != null) {
      if (s.scrolls) o.offset(-s.toX, -s.toY)
      s.offsetBy(o)
      s = s.over
    }
    return o
  }
  private fun gap(a1: Float, a2: Float, b1: Float, b2: Float) = if (a2 < b1) b1 - a2 else if (b2 < a1) a1 - b2 else 0f
  /** The same rules as lib/nav.js (lead): the nearest one that way. "menu": the side menu; null: nothing that's here. */
  private fun lead(way: Int): String? {
    val cur = nodes[cursor] ?: return null
    val r = seen(cur)
    val cx = r.centerX(); val cy = r.centerY()
    val px = k // a pixel of the page's
    fun score(o: RectF): Float {
      if (o.width() <= 0 && o.height() <= 0) return -1f
      val ox = o.centerX(); val oy = o.centerY()
      val first: Float; val side: Float; val mid: Float
      when (way) {
        1 -> { if (ox <= cx + px || o.left < r.left + 2 * px) return -1f; first = maxOf(0f, o.left - r.right); side = gap(r.top, r.bottom, o.top, o.bottom); mid = abs(oy - cy) }
        0 -> { if (ox >= cx - px || o.right > r.right - 2 * px) return -1f; first = maxOf(0f, r.left - o.right); side = gap(r.top, r.bottom, o.top, o.bottom); mid = abs(oy - cy) }
        3 -> { if (oy <= cy + px || o.top < r.top + 2 * px) return -1f; first = maxOf(0f, o.top - r.bottom); side = gap(r.left, r.right, o.left, o.right); mid = abs(ox - cx) }
        else -> { if (oy >= cy - px || o.bottom > r.bottom - 2 * px) return -1f; first = maxOf(0f, r.top - o.bottom); side = gap(r.left, r.right, o.left, o.right); mid = abs(ox - cx) }
      }
      return first + side * 4 + mid * 0.15f
    }
    var best: String? = null
    var low = Float.MAX_VALUE
    for ((id, p) in nodes) {
      val n = p.n
      if (id == cursor || n.off || scoped?.contains(id) == false) continue
      if ((n.bar > 0) != (cur.n.bar > 0)) continue
      if (way >= 2 && cur.n.trap.isNotEmpty() && n.trap != cur.n.trap) continue
      if (way < 2 && cur.n.line.isNotEmpty() && n.line != cur.n.line) continue
      val s = score(seen(p))
      if (s in 0f..low && s < low) { low = s; best = id }
    }
    if (way < 2 && hasMenu && scoped == null && cur.n.line.isEmpty()) for (m in menu.places()) { val s = score(m); if (s >= 0 && s < low) { low = s; best = "menu" } }
    // Into a part that has a first button of its own: there.
    val e = nodes[best]?.n?.enter ?: ""
    if (e.isNotEmpty() && e != cur.n.enter) nodes.entries.firstOrNull { it.value.n.enter == e && it.value.n.first && !it.value.n.off }?.let { return it.key }
    return best
  }
  /** Taller than what it scrolls in (the longest verse): first through the rest of it (nav.js: within). */
  private fun within(way: Int): Boolean {
    val p = nodes[cursor] ?: return false
    var s: Sheet? = p.sheet
    while (s != null) {
      val b = s.clip
      if (s.scrolls && !s.own && b != null && s.maxY > 1) {
        val r = seen(p)
        val pr = RectF(b).also { q -> var o = s!!.over; while (o != null) { if (o.scrolls) q.offset(-o.toX, -o.toY); o = o.over } }
        if (r.height() <= pr.height() * 0.8f) return false
        val pad = minOf(pr.height() * 0.12f, 120 * k)
        val left = if (way == 3) minOf(r.bottom - pr.bottom + pad, s.maxY - s.toY) else minOf(pr.top + pad - r.top, s.toY)
        if (left < 8 * k) return false
        s.scroll(s.toX, s.toY + minOf(left, pr.height() * 0.6f) * (if (way == 3) 1 else -1), true)
        return true
      }
      s = s.over
    }
    return false
  }
  /** Scrolls whatever it's in until it shows with some room around it (nav.js: reveal). */
  private fun reveal(id: String) {
    val p = nodes[id] ?: return
    val n = p.n
    var s: Sheet? = p.sheet
    while (s != null) {
      val b = s.clip
      if (s.scrolls && !s.own && b != null) {
        val r = seen(p)
        val row = if (n.rowH >= 0) seen(p, RectF(n.r.left, n.rowY, n.r.right, n.rowY + n.rowH)) else r
        val pr = RectF(b).also { q -> var o = s!!.over; while (o != null) { if (o.scrolls) q.offset(-o.toX, -o.toY); o = o.over } }
        var dx = 0f; var dy = 0f
        if (s.maxY > 1) {
          val pad = minOf(pr.height() * 0.12f, 120 * k)
          dy = when {
            s.snap -> row.top - pr.top
            n.top -> -s.toY
            row.top < pr.top + pad -> row.top - pr.top - pad
            row.bottom > pr.bottom - pad -> minOf(row.bottom - pr.bottom + pad, row.top - pr.top - pad)
            else -> 0f
          }
        }
        if (s.maxX > 1) {
          val pad = minOf(pr.width() * 0.06f, 120 * k)
          if (r.left < pr.left + pad) dx = r.left - pr.left - pad else if (r.right > pr.right - pad) dx = r.right - pr.right + pad
        }
        if (dx != 0f || dy != 0f) s.scroll(s.toX + dx, s.toY + dy, true)
      }
      s = s.over
    }
  }

  // ------------------------------------------------------------- what's on the screen
  /** The wallpaper; a new one fades in. */
  private class Ground(ctx: Context) : View(ctx) {
    private val p = Paint(Paint.FILTER_BITMAP_FLAG)
    private val whole = RectF()
    private var old: Bitmap? = null
    private var now: Bitmap? = null
    private var from = 0L
    fun put(key: String, b: Bitmap) {
      old = if (isShown) now else null
      now = b
      from = if (old == null) 0L else System.nanoTime()
      tag = key
      invalidate()
    }
    /** The middle of it, in the shape of the screen. */
    private fun part(b: Bitmap): android.graphics.Rect {
      val z = maxOf(width / b.width.toFloat(), height / b.height.toFloat())
      val w = (width / z).toInt().coerceIn(1, b.width); val h = (height / z).toInt().coerceIn(1, b.height)
      return android.graphics.Rect((b.width - w) / 2, (b.height - h) / 2, (b.width + w) / 2, (b.height + h) / 2)
    }
    override fun onDraw(c: Canvas) {
      whole.set(0f, 0f, width.toFloat(), height.toFloat())
      val k = if (from == 0L) 1f else ((System.nanoTime() - from) / 9e8f).coerceIn(0f, 1f)
      if (k < 1f) old?.let { p.alpha = 255; c.drawBitmap(it, part(it), whole, p) } else old = null
      now?.let { p.alpha = (k * 255).toInt(); c.drawBitmap(it, part(it), whole, p) }
      if (k < 1f) postInvalidateOnAnimation()
    }
  }
  /** What doesn't move by itself. */
  private class ChunkView(ctx: Context) : View(ctx) {
    var ops: List<Op> = emptyList()
    var r = RectF()
    override fun onDraw(c: Canvas) {
      c.translate(-left.toFloat(), -top.toFloat())
      for (o in ops) o.draw(c)
    }
    override fun hasOverlappingRendering() = false
  }
  /** One button. It only ever grows and shrinks, which the graphics chip does alone. */
  private class NodeView(ctx: Context) : View(ctx) {
    lateinit var node: Node
    var lit = false
      private set
    fun put(n: Node) {
      if (this::node.isInitialized && node === n) return
      node = n
      if (lit) { scaleX = n.grow; scaleY = n.grow; translationX = n.dx; translationY = n.dy }
      invalidate()
    }
    override fun onDraw(c: Canvas) {
      c.translate(-left.toFloat(), -top.toFloat())
      // Half there: all of it faded together, as one picture.
      val faded = !lit && node.dim < 1f
      if (faded) c.saveLayerAlpha(Scene.bounds(node.ops), (node.dim * 255).toInt())
      for (o in if (lit) node.lit else node.ops) o.draw(c)
      if (faded) c.restore()
    }
    override fun hasOverlappingRendering() = false
    fun lit(v: Boolean, atOnce: Boolean) {
      if (lit == v) return
      lit = v
      translationZ = if (v) 1f else 0f
      pivotX = when (node.pivot) { 0 -> 0f; 1 -> width.toFloat(); else -> width / 2f }
      pivotY = height / 2f
      invalidate()
      grow(if (v) node.grow else 1f, if (atOnce) 0 else 170, if (v) node.dx else 0f, if (v) node.dy else 0f)
    }
    private fun grow(to: Float, ms: Long, dx: Float, dy: Float) {
      animate().cancel()
      if (ms == 0L) { scaleX = to; scaleY = to; translationX = dx; translationY = dy }
      else if (scaleX != to || translationX != dx || translationY != dy) animate().scaleX(to).scaleY(to).translationX(dx).translationY(dy).setDuration(ms).setInterpolator(SNAP).start()
    }
    fun press(v: Boolean) {
      val g = if (lit) node.grow else 1f
      grow(if (v) 1 + (g - 1) * 0.2f - minOf(0.02f, 12f / maxOf(1, width)) else g, if (v) 70 else 160, translationX, translationY)
    }
  }

  /** Keyframes, as the page had them. */
  class Play(o: JSONObject) {
    class Frame(val at: Float, val m: FloatArray, val a: Float, val ease: PathInterpolator?)
    val frames = o.getJSONArray("k").let { l -> (0 until l.length()).map { i ->
      val f = l.getJSONArray(i); val m = f.getJSONArray(1); val e = f.optJSONArray(3)
      val c = e?.let { FloatArray(4) { q -> it.optDouble(q, 0.0).toFloat() } }
      Frame(f.optDouble(0).toFloat(), FloatArray(7) { m.optDouble(it, 0.0).toFloat() }, f.optDouble(2, -1.0).toFloat(), if (c == null || c[0] == c[1] && c[2] == c[3]) null else PathInterpolator(c[0].coerceIn(0f, 1f), c[1], c[2].coerceIn(0f, 1f), c[3]))
    } }
    val long = o.optDouble("d", 1000.0); val wait = o.optDouble("w"); val times = o.optInt("n", 1); val back = o.optInt("alt") == 1; val stay = o.optInt("fill") == 1
    val from = o.optDouble("at"); val id = o.optLong("id")
    val out = FloatArray(8)
    /** Where it is now; false once it's over. */
    fun step(rest: FloatArray, alpha: Float): Boolean {
      val t = System.currentTimeMillis() - from - wait
      var n = Math.floor(t / long)
      var p = ((t - n * long) / long).toFloat()
      var over = false
      if (t < 0) { n = 0.0; p = 0f }
      if (times >= 0 && n >= times) { over = true; n = times - 1.0; p = 1f; if (!stay) { rest.copyInto(out); out[7] = alpha; return false } }
      if (back && n.toLong() % 2 == 1L) p = 1 - p
      var i = 0
      while (i < frames.size - 2 && p >= frames[i + 1].at) i++
      val a = frames[i]; val b = frames.getOrElse(i + 1) { a }
      val q = if (b.at > a.at) ((p - a.at) / (b.at - a.at)).coerceIn(0f, 1f) else 1f
      val e = a.ease?.getInterpolation(q) ?: q
      for (j in 0..6) out[j] = a.m[j] + (b.m[j] - a.m[j]) * e
      val a0 = if (a.a < 0) alpha else a.a; val b0 = if (b.a < 0) alpha else b.a
      out[7] = (a0 + (b0 - a0) * q).coerceIn(0f, 1f)
      return !over
    }
  }
  private val playing = LinkedHashSet<Sheet>()
  private val beat = object : Choreographer.FrameCallback {
    override fun doFrame(t: Long) {
      ticking = false
      if (!on || !isShown || windowVisibility != VISIBLE) return // (another app is in front)
      val it = playing.iterator()
      while (it.hasNext()) if (!it.next().step()) it.remove()
      tick()
    }
  }
  private var ticking = false
  private fun tick() {
    if (ticking || playing.isEmpty()) return
    if (soft) { for (s in playing.toList()) if (!s.step()) playing.remove(s); return }
    ticking = true
    Choreographer.getInstance().postFrameCallback(beat)
  }
  override fun onWindowVisibilityChanged(s: Int) { super.onWindowVisibilityChanged(s); if (s == VISIBLE) tick() }
  override fun onVisibilityChanged(v: View, s: Int) { super.onVisibilityChanged(v, s); if (s == VISIBLE) tick() }

  /** A part of the screen: things in order, some of which are parts themselves. It can scroll, or move as one. */
  @SuppressLint("ViewConstructor")
  private inner class Sheet(ctx: Context) : ViewGroup(ctx) {
    var name = ""
    var over: Sheet? = null
    private var layer: Layer? = null
    private val inside: Holder = Holder(ctx)
    private val byId = HashMap<String, View>()
    private var note: ChunkView? = null
    val clip get() = layer?.clip
    val own get() = layer?.own == true
    val snap get() = layer?.snap == true
    val scrolls get() = layer?.sc != null
    val maxX get() = layer?.max?.get(0) ?: 0f
    val maxY get() = layer?.max?.get(1) ?: 0f
    var toX = 0f
      private set
    var toY = 0f
      private set
    private var cut: Path? = null

    init {
      clipChildren = false
      clipToPadding = false
      addView(inside)
    }
    override fun hasOverlappingRendering() = (layer?.alpha ?: 1f) < 1f || layer?.play != null
    override fun onMeasure(w: Int, h: Int) {
      setMeasuredDimension(MeasureSpec.getSize(w), MeasureSpec.getSize(h))
      inside.measure(w, h)
    }
    override fun onLayout(c: Boolean, l: Int, t: Int, r: Int, b: Int) = inside.layout(0, 0, r - l, b - t)
    override fun dispatchDraw(c: Canvas) {
      val p = cut
      if (p == null) return super.dispatchDraw(c)
      c.save()
      c.clipPath(p)
      super.dispatchDraw(c)
      c.restore()
    }

    /** Its place moved by whoever moves it. */
    fun offsetBy(r: RectF) { layer?.tx?.let { r.offset(it[0], it[1]) } }

    fun put(l: Layer) {
      val was = layer
      layer = l
      if (was !== l) {
        translationZ = if (l.high > 0) 1f + l.high else 0f
        val b = l.clip
        clipBounds = b?.let { android.graphics.Rect(Math.floor(it.left.toDouble()).toInt(), Math.floor(it.top.toDouble()).toInt(), Math.ceil(it.right.toDouble()).toInt(), Math.ceil(it.bottom.toDouble()).toInt()) }
        cut = if (b != null && l.round != null) Path().apply { addRoundRect(b, l.round, Path.Direction.CW) } else null
        l.pv?.let { pivotX = it[0]; pivotY = it[1] }
        if (l.play != null) {
          if (was?.play?.id != l.play.id) l.play.step(l.tx ?: STILL, l.alpha).also { apply(l.play.out) }
          playing.add(this)
          tick()
        } else if (l.tx != null) {
          playing.remove(this)
          if (was?.tx == null) { slideTo = null; apply(l.tx, l.alpha) } else slide(l.tx)
        }
        if (l.sc != null) {
          if (was?.sc == null) { toX = l.sc[0]; toY = l.sc[1]; inside.translationX = -toX; inside.translationY = -toY }
          else if (heardAll()) { if (l.sc[0] != toX || l.sc[1] != toY) scroll(l.sc[0], l.sc[1], true) }
          else scroll(toX, toY, false)
        }
      }
    }
    private fun heardAll() = !waiting && heard >= seq
    fun scroll(x: Float, y: Float, smooth: Boolean) {
      val m = layer?.max ?: return
      val nx = if (layer!!.rtl) x.coerceIn(-m[0], 0f) else x.coerceIn(0f, m[0])
      val ny = y.coerceIn(0f, m[1])
      if (nx == toX && ny == toY) return
      toX = nx; toY = ny
      inside.animate().cancel()
      if (smooth) inside.animate().translationX(-nx).translationY(-ny).setDuration(230).setInterpolator(GLIDE).start()
      else { inside.translationX = -nx; inside.translationY = -ny }
    }
    fun still() { inside.animate().cancel(); inside.translationX = -toX; inside.translationY = -toY }

    private fun apply(m: FloatArray, a: Float = m.getOrElse(7) { 1f }) {
      translationX = m[0]; translationY = m[1]; rotation = m[2]; rotationX = m[3]; rotationY = m[4]; scaleX = m[5]; scaleY = m[6]; alpha = a
    }
    // Moved by the page, some times a second: in between it glides, at the speed the moves come.
    private var slideFrom = FloatArray(7)
    private var slideTo: FloatArray? = null
    private var slideAt = 0L
    private var slideFor = 50f
    private val now = FloatArray(7)
    fun slide(m: FloatArray) {
      if (soft) return apply(m, layer?.alpha ?: 1f)
      val t = android.os.SystemClock.uptimeMillis()
      if (slideTo != null) slideFor = (slideFor * 0.7f + (t - slideAt).toFloat().coerceIn(16f, 120f) * 0.3f)
      slideFrom = floatArrayOf(translationX, translationY, rotation, rotationX, rotationY, scaleX, scaleY)
      slideTo = m
      slideAt = t
      playing.add(this)
      tick()
    }
    fun step(): Boolean {
      if (!isAttachedToWindow) return false
      val l = layer ?: return false
      l.play?.let { p -> val more = p.step(l.tx ?: STILL, l.alpha); apply(p.out); return more }
      val to = slideTo ?: return false
      val q = ((android.os.SystemClock.uptimeMillis() - slideAt) / slideFor).coerceIn(0f, 1f)
      for (j in 0..6) now[j] = slideFrom[j] + (to[j] - slideFrom[j]) * q
      apply(now, l.alpha)
      return q < 1f
    }

    fun put(all: List<Spot>) {
      val seen = HashSet<String>()
      var i = 0
      for (s in all) {
        if (!seen.add(s.id)) continue
        val v: View = when (val t = s.t) {
          is Wall -> ground
          is Side -> menu.also { hasMenu = true }
          is Chunk -> (byId[s.id] as? ChunkView ?: ChunkView(context)).also { c -> if (c.ops !== t.ops) { c.ops = t.ops; c.r = t.r; c.invalidate(); inside.fit(c) } }
          is Cube -> (byId[s.id] as? DieView ?: DieView(context)).also { d -> d.r.set(t.r); inside.fit(d); d.put(t.n, t.roll, t.idle) }
          is Button -> (byId[s.id] as? NodeView ?: NodeView(context)).also { n -> n.put(t.n); inside.fit(n); views[s.id] = n; nodes[s.id] = Place(t.n, this) }
          is Layer -> (byId[s.id] as? Sheet ?: Sheet(context)).also { q -> q.name = s.id; q.over = this; sheets[s.id] = q; q.put(t); q.put(s.kids!!) }
        }
        byId[s.id] = v
        if (inside.getChildAt(i) !== v) {
          if (v.parent === inside) inside.lift(v)
          else (v.parent as? ViewGroup)?.removeView(v)
          inside.set(v, i)
        }
        i++
      }
      note?.let { if (it.parent !== inside) { inside.set(it, i) } else if (inside.getChildAt(i) !== it) { inside.lift(it); inside.set(it, i) }; i++ }
      while (inside.childCount > i) inside.removeViewAt(inside.childCount - 1)
      byId.keys.retainAll(seen)
    }
    /** The words that come with the highlight. */
    fun caption(l: List<Op>?) {
      if (l.isNullOrEmpty()) { note?.let { inside.removeView(it) }; note = null; return }
      val n = note ?: ChunkView(context).also { note = it; it.translationZ = 0.5f }
      if (n.ops === l) return
      n.ops = l
      n.r = Scene.bounds(l)
      if (n.parent == null) inside.set(n, inside.childCount)
      inside.fit(n)
      n.invalidate()
      n.alpha = 0f
      n.animate().alpha(1f).setDuration(160).start()
    }
  }
  private val STILL = floatArrayOf(0f, 0f, 0f, 0f, 0f, 1f, 1f)
  private val GLIDE = PathInterpolator(0.2f, 0.7f, 0.25f, 1f)

  /** Puts every child where it says it belongs. */
  private class Holder(ctx: Context) : ViewGroup(ctx) {
    init { clipChildren = false; clipToPadding = false }
    override fun hasOverlappingRendering() = false
    override fun onMeasure(w: Int, h: Int) = setMeasuredDimension(MeasureSpec.getSize(w), MeasureSpec.getSize(h))
    override fun onLayout(c: Boolean, l: Int, t: Int, r: Int, b: Int) { for (i in 0 until childCount) fit(getChildAt(i)) }
    fun fit(v: View) {
      val r = when (v) { is ChunkView -> v.r; is NodeView -> v.node.r; is DieView -> v.r; else -> null }
      val (l, t, w, h) = if (r == null) intArrayOf(0, 0, width, height).toList() else {
        val x = Math.floor(r.left.toDouble()).toInt(); val y = Math.floor(r.top.toDouble()).toInt()
        listOf(x, y, Math.ceil(r.right.toDouble()).toInt() - x, Math.ceil(r.bottom.toDouble()).toInt() - y)
      }
      if (v.left == l && v.top == t && v.width == w && v.height == h && !v.isLayoutRequested) return
      v.measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY))
      v.layout(l, t, l + w, t + h)
    }
    // Without asking the whole window to be laid out again each time.
    fun set(v: View, i: Int) { addViewInLayout(v, i, v.layoutParams ?: LayoutParams(-1, -1), true); fit(v); invalidate() }
    fun lift(v: View) = removeViewInLayout(v)
  }

  // ------------------------------------------------------------- the menu
  class Item(val id: String, val r: RectF, val on: Boolean, val ops: List<Op>, val lit: List<Op>)
  class Menu(val base: List<Op>, val items: List<Item>, val panel: RectF?, val ink: Int, val canvas: Int, val accent: Int, val u: Float, val rtl: Boolean)

  private inner class MenuView(ctx: Context) : View(ctx) {
    private var m: Menu? = null
    var cursor = 0
      private set
    val rtl get() = m?.rtl ?: false
    private var opened = false
    private var open = 0f // how far it is
    private var y = -1f // where the highlight is
    private var last = 0L
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rail = Paint()
    private val pill = RectF()

    fun read(o: JSONObject): Menu {
      val ink = Scene.color(o.optString("ink"), Color.WHITE)
      val canvas = Scene.color(o.optString("canvas"), Color.BLACK)
      val accent = Scene.color(o.optString("accent"), Color.YELLOW)
      val dye = Scene.litDye(ink, canvas, accent)
      // Whatever the page's own colour for it is, under the highlight it's dark.
      val dark = { c: Int -> if (Scene.near(c, accent)) (canvas or 0xFF000000.toInt()) else dye(c) }
      val a = o.getJSONArray("nodes")
      val items = (0 until a.length()).map { i ->
        val n = a.getJSONObject(i)
        // The page's own box behind the current entry is drawn here instead.
        val ops = JSONArray()
        n.optJSONArray("ops")?.let { l -> for (k in 0 until l.length()) if (!l.getJSONObject(k).has("box")) ops.put(l.getJSONObject(k)) }
        Item(n.optString("i"), Scene.rect(n.getJSONArray("r")), n.optInt("on") == 1, Scene.read(act, ops), Scene.read(act, ops, dark))
      }
      val u = o.optDouble("u", 16.0).toFloat()
      val rtl = o.optBoolean("rtl")
      val b = o.optJSONArray("panel")
      val w = resources.displayMetrics.widthPixels.toFloat()
      val panel = b?.let { val s = it.optDouble(0).toFloat(); val h = it.optDouble(1).toFloat(); val wide = it.optDouble(2).toFloat(); if (rtl) RectF(w - s - wide, s, w - s, s + h) else RectF(s, s, s + wide, s + h) }
      return Menu(Scene.read(act, o.optJSONArray("ops")), items, panel, ink, canvas, accent, u, rtl)
    }
    fun show(s: Menu) {
      val id = m?.items?.getOrNull(cursor)?.id
      m = s
      cursor = s.items.indexOfFirst { it.id == id }.let { if (it >= 0) it else s.items.indexOfFirst { i -> i.on }.coerceAtLeast(0) }
      val w = resources.displayMetrics.widthPixels.toFloat()
      rail.shader = LinearGradient(if (s.rtl) w else 0f, 0f, if (s.rtl) w - 9 * s.u else 9 * s.u, 0f, if (Color.red(s.canvas) + Color.green(s.canvas) + Color.blue(s.canvas) > 384) 0 else 0x59000000 /* (not on a light theme) */, 0, Shader.TileMode.CLAMP)
      invalidate()
    }
    fun open(v: Boolean) {
      if (opened == v) return
      opened = v
      invalidate()
    }
    fun move(i: Int) {
      if (i in (m?.items?.indices ?: return)) cursor = i
      invalidate()
    }
    fun moveTo(i: Int) { if (i != cursor) move(i) }
    fun find(id: String) = m?.items?.indexOfFirst { it.id == id } ?: -1
    fun id() = m?.items?.getOrNull(cursor)?.id ?: ""
    /** The icons, as something beside the page. */
    fun places(): List<RectF> = m?.let { s -> s.items.map { i -> if (s.rtl) RectF(i.r.right - 4.3f * s.u, i.r.top, i.r.right, i.r.bottom) else RectF(i.r.left, i.r.top, i.r.left + 4.3f * s.u, i.r.bottom) } } ?: emptyList()
    /** On the page that's shown. */
    fun here() {
      m?.items?.indexOfFirst { it.on }?.let { if (it >= 0) cursor = it }
      y = -1f
      invalidate()
    }
    fun isHere() = m?.items?.getOrNull(cursor)?.on == true
    fun step(by: Int): Boolean {
      val n = m?.items?.size ?: return false
      val to = (cursor + by).coerceIn(0, n - 1)
      if (to == cursor) return false
      cursor = to
      invalidate()
      return true
    }

    private fun ease(v: Float, to: Float, dt: Float, tau: Float, near: Float): Float {
      val n = v + (to - v) * (1 - exp(-dt / tau))
      return if (abs(to - n) < near) to else n
    }
    private fun fade(c: Int, a: Float) = (c and 0xFFFFFF) or ((Color.alpha(c) * a).toInt() shl 24)
    private fun shape(i: Item, s: Menu) {
      val w = 4.3f * s.u + (i.r.width() - 4.3f * s.u) * open
      if (s.rtl) pill.set(i.r.right - w, i.r.top, i.r.right, i.r.bottom) else pill.set(i.r.left, i.r.top, i.r.left + w, i.r.bottom)
    }

    override fun onDraw(c: Canvas) {
      val s = m ?: return
      val now = System.nanoTime()
      val dt = if (last == 0L) 16f else ((now - last) / 1e6f).coerceIn(1f, 40f)
      open = ease(open, if (opened) 1f else 0f, dt, 45f, 0.01f)
      val goal = s.items.getOrNull(cursor)?.r?.top ?: 0f
      y = if (y < 0f || !opened && open == 0f) goal else ease(y, goal, dt, 38f, 0.5f)
      val W = width.toFloat()
      val H = height.toFloat()
      if (s.rtl) c.drawRect(W - 9 * s.u, 0f, W, H, rail) else c.drawRect(0f, 0f, 9 * s.u, H, rail)
      if (open > 0f) {
        c.drawColor(Color.argb((115 * open).toInt(), 0, 0, 0))
        s.panel?.let {
          val k = 1.8f * s.u
          p.style = Paint.Style.FILL
          p.color = fade(s.canvas or 0xFF000000.toInt(), 0.94f * open)
          c.drawRoundRect(it, k, k, p)
          p.style = Paint.Style.STROKE
          p.strokeWidth = maxOf(1f, s.u * 0.07f)
          p.color = fade(Color.WHITE, 0.12f * open)
          c.drawRoundRect(it, k, k, p)
          p.style = Paint.Style.FILL
        }
      }
      // The words come in with the panel, the icons are always there.
      val words = open > 0.02f
      val soft = words && open < 1f
      fun two(ops: List<Op>) {
        for (o in ops) if (!o.words) o.draw(c)
        if (!words) return
        if (soft) c.saveLayerAlpha(0f, 0f, s.panel?.right?.takeIf { !s.rtl } ?: W, H, (255 * open).toInt())
        for (o in ops) if (o.words) o.draw(c)
        if (soft) c.restore()
      }
      two(s.base)
      s.items.firstOrNull { it.on }?.let {
        shape(it, s)
        p.color = fade(s.accent or 0xFF000000.toInt(), 0.2f)
        c.drawRoundRect(pill, pill.height() / 2, pill.height() / 2, p)
      }
      two(s.items.flatMap { it.ops })
      if (opened) s.items.getOrNull(cursor)?.let { i ->
        shape(i, s)
        pill.offset(0f, y - i.r.top)
        p.color = s.ink or 0xFF000000.toInt()
        c.drawRoundRect(pill, pill.height() / 2, pill.height() / 2, p)
        c.save()
        c.clipRect(pill)
        for (k in s.items) if (k.r.bottom > pill.top && k.r.top < pill.bottom) for (o in k.lit) if (!o.words || words) o.draw(c)
        c.restore()
      }
      if (open != (if (opened) 1f else 0f) || y != goal) {
        last = now
        postInvalidateOnAnimation()
      } else last = 0L
    }
  }
}
