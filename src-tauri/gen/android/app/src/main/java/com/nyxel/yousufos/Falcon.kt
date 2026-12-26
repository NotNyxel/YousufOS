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
import android.graphics.RectF
import android.graphics.Shader
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.View
import android.view.animation.PathInterpolator
import android.webkit.WebView
import android.widget.FrameLayout
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.exp

/**
 * Falcon Mode: the menu and pages drawn by the TV itself, over the web page,
 * which goes on knowing everything but isn't painted (lib/falcon.js describes
 * it, Scene.kt draws it). The arrows move the highlight here, on the next
 * frame; the page hears of it a moment later, and of an OK at once.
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
  private val work = Executors.newSingleThreadExecutor()
  private fun then(read: () -> (() -> Unit)?) {
    work.execute {
      val f = try { read() } catch (e: Exception) { null }
      if (f != null) main.post(f)
    }
  }

  private val page = PageView(act)
  private val menu = MenuView(act)
  private var pageOn = false
  private var menuOn = false
  private var where = "web"

  init {
    clipChildren = false
    page.visibility = INVISIBLE
    menu.visibility = INVISIBLE
    addView(page, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    addView(menu, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    isFocusable = false
  }

  // ------------------------------------------------------------- from the interface
  fun picture(id: String, data: String) = then {
    val b = bitmap(data) ?: return@then null
    Scene.pictures[id] = b;
    { page.pictures(); menu.invalidate() }
  }
  fun ground(key: String, data: String) = then {
    val b = bitmap(data) ?: return@then null;
    { page.ground.put(key, b) }
  }
  private fun bitmap(data: String): Bitmap? {
    val b = android.util.Base64.decode(data.substring(data.indexOf(',') + 1), android.util.Base64.DEFAULT)
    // Kept where the graphics chip is: painting it again costs next to nothing.
    val o = BitmapFactory.Options().apply { if (android.os.Build.VERSION.SDK_INT >= 26 && !soft) inPreferredConfig = Bitmap.Config.HARDWARE }
    return BitmapFactory.decodeByteArray(b, 0, b.size, o)
  }
  /** Tests paint in memory. */
  var soft = false

  fun page(json: String) = then {
    val s = page.read(JSONObject(json));
    { page.show(s) }
  }
  fun menu(json: String) = then {
    val s = menu.read(JSONObject(json));
    { menu.show(s) }
  }

  fun show(p: Boolean, m: Boolean) = then {
    {
      if (m != menuOn) {
        menuOn = m
        menu.visibility = if (m) VISIBLE else INVISIBLE
      }
      if (p != pageOn) {
        pageOn = p
        if (p) {
          Trail.step("Falcon: home screen")
          page.visibility = VISIBLE
          // Once this is on the screen there's no need to paint the page under it.
          page.postOnAnimation { page.postOnAnimation { if (pageOn) web()?.alpha = 0f } }
        } else uncover()
      }
      if (!p && !m) where = "web"
    }
  }
  /** The page first, then this away: nothing shows in between. */
  private fun uncover() {
    val w = web()
    val away = Runnable { if (!pageOn) page.visibility = INVISIBLE }
    if (w == null) return away.run()
    w.alpha = 1f
    try {
      w.postVisualStateCallback(System.nanoTime(), object : WebView.VisualStateCallback() {
        override fun onComplete(id: Long) { main.postDelayed(away, 34) }
      })
    } catch (_: Exception) {
    }
    main.postDelayed(away, 300)
  }

  /** The page has put the highlight somewhere. */
  fun at(place: String, i: Int) = then {
    {
      if (!waiting) {
        where = place
        if (place == "page") page.move(i)
        if (place == "menu") menu.move(i)
        dress()
      }
    }
  }
  private fun dress() {
    page.lit(where == "page")
    menu.open(where == "menu")
  }

  // ------------------------------------------------------------- to the interface
  private var waiting = false
  private val tell = Runnable {
    waiting = false
    say("falcon-at")
  }
  private fun say(what: String, more: JSONObject = JSONObject()) =
    Bridge.emit(what, more.put("where", where).put("i", if (where == "menu") menu.cursor else page.cursor).toString())
  private fun rest() {
    waiting = true
    main.removeCallbacks(tell)
    main.postDelayed(tell, TELL)
  }
  private fun flush() {
    if (!waiting) return
    main.removeCallbacks(tell)
    tell.run()
  }

  // ------------------------------------------------------------- the remote
  private var okDown = false
  private var okLong = false
  /** True: the button was for the menu or a page drawn here. */
  fun key(e: KeyEvent): Boolean {
    val mine = (where == "menu" && menuOn) || (where == "page" && pageOn)
    if (!mine) return false
    val code = e.keyCode
    val down = e.action == KeyEvent.ACTION_DOWN
    if (Keys.isOk(code) || code == KeyEvent.KEYCODE_ENTER) {
      if (down && e.repeatCount == 0) {
        okDown = true
        okLong = false
        if (where == "page") page.press(true)
      } else if (down && okDown && !okLong && e.eventTime - e.downTime >= 550) {
        okLong = true
        page.press(false)
        ok(true)
      } else if (!down) {
        page.press(false)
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
    if (down) go(way)
    return true
  }
  private fun ok(long: Boolean) {
    main.removeCallbacks(tell)
    waiting = false
    say("falcon-ok", JSONObject().put("long", long))
  }

  private fun go(way: Int) {
    if (where == "page") {
      val to = page.way(way)
      if (to >= 0) {
        page.move(to)
        rest()
      } else if (to == -2 && menuOn) {
        where = "menu"
        menu.here()
        dress()
        rest()
      }
      return
    }
    if (way >= 2) {
      if (menu.step(if (way == 3) 1 else -1)) rest()
    } else if ((way == 1) != menu.rtl) {
      // Into the page. Already there and drawn here: at once.
      if (pageOn && menu.isHere()) {
        where = "page"
        dress()
        rest()
      } else {
        main.removeCallbacks(tell)
        waiting = false
        say("falcon-in")
      }
    }
  }

  // ------------------------------------------------------------- a page
  class Node(val r: RectF, val radius: Float, val row: Boolean, val grow: Float, val plain: Boolean, val word: Int, val ops: List<Op>, val litOps: List<Op>, val caption: List<Op>, val go: IntArray)
  class Read(val base: List<Op>, val nodes: List<Node>, val ink: Int, val u: Float, val ground: String)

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
    override fun onDraw(c: Canvas) {
      whole.set(0f, 0f, width.toFloat(), height.toFloat())
      val k = if (from == 0L) 1f else ((System.nanoTime() - from) / 9e8f).coerceIn(0f, 1f)
      if (k < 1f) old?.let { p.alpha = 255; c.drawBitmap(it, null, whole, p) } else old = null
      now?.let { p.alpha = (k * 255).toInt(); c.drawBitmap(it, null, whole, p) }
      if (k < 1f) postInvalidateOnAnimation()
    }
  }
  /** What doesn't move. */
  private class Plain(ctx: Context) : View(ctx) {
    var ops: List<Op> = emptyList()
    override fun onDraw(c: Canvas) { for (o in ops) o.draw(c) }
    override fun hasOverlappingRendering() = false
  }
  /** One button. It only ever grows and shrinks, which the graphics chip does alone. */
  private class NodeView(ctx: Context) : View(ctx) {
    lateinit var node: Node
    var lit = false
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private var u = 16f
    fun put(n: Node, ink: Int, u: Float) {
      node = n
      this.u = u
      ring.color = ink
      ring.strokeWidth = u * 0.24f
      fill.color = ink
      invalidate()
    }
    override fun onDraw(c: Canvas) {
      c.translate(-node.r.left, -node.r.top)
      if (lit && node.row) {
        c.drawRoundRect(node.r, node.radius, node.radius, fill)
        for (o in node.litOps) o.draw(c)
        return
      }
      for (o in if (lit && node.word > 0) node.litOps else node.ops) o.draw(c)
      if (lit && !node.plain && node.word == 0) {
        val g = u * 0.12f
        c.drawRoundRect(node.r.left - g, node.r.top - g, node.r.right + g, node.r.bottom + g, node.radius + g, node.radius + g, ring)
      }
    }
  }

  private inner class PageView(ctx: Context) : FrameLayout(ctx) {
    val ground = Ground(ctx)
    private val plain = Plain(ctx)
    private val box = FrameLayout(ctx).apply { clipChildren = false; clipToPadding = false }
    private val caption = Plain(ctx)
    private var views: List<NodeView> = emptyList()
    private var nodes: List<Node> = emptyList()
    var cursor = 0
      private set
    private var on = false

    init {
      clipChildren = false
      val m = LayoutParams.MATCH_PARENT
      addView(ground, LayoutParams(m, m))
      addView(plain, LayoutParams(m, m))
      addView(box, LayoutParams(m, m))
      addView(caption, LayoutParams(m, m))
    }

    fun read(o: JSONObject): Read {
      val ink = Scene.color(o.optString("ink"), Color.WHITE)
      val dye = Scene.litDye(ink, Scene.color(o.optString("canvas"), Color.BLACK), Scene.color(o.optString("accent"), Color.YELLOW))
      val a = o.getJSONArray("nodes")
      val nodes = (0 until a.length()).map { i ->
        val n = a.getJSONObject(i)
        val row = n.optBoolean("row")
        val g = n.optJSONArray("go") ?: JSONArray()
        Node(Scene.rect(n.getJSONArray("r")), n.optDouble("rad", 0.0).toFloat(), row, n.optDouble("grow", 1.04).toFloat(), n.has("plain"), n.optInt("word"),
          Scene.read(act, n.optJSONArray("ops")), if (row) Scene.read(act, n.optJSONArray("ops"), dye) else Scene.read(act, n.optJSONArray("on")), Scene.read(act, n.optJSONArray("lit")), IntArray(4) { g.optInt(it, -1) })
      }
      return Read(Scene.read(act, o.optJSONArray("ops")), nodes, ink, o.optDouble("u", 16.0).toFloat(), o.optString("ground"))
    }

    fun show(s: Read) {
      plain.ops = s.base
      plain.invalidate()
      val same = nodes.size == s.nodes.size && nodes.indices.all { nodes[it].r == s.nodes[it].r }
      nodes = s.nodes
      if (!same) {
        box.removeAllViews()
        views = nodes.map { n ->
          NodeView(context).also { v ->
            box.addView(v, LayoutParams(n.r.width().toInt(), n.r.height().toInt()).apply { leftMargin = 0; topMargin = 0 })
            v.x = n.r.left
            v.y = n.r.top
            v.pivotX = when (n.word) { 1 -> 0f; 2 -> n.r.width(); else -> n.r.width() / 2 }
            v.pivotY = n.r.height() / 2
          }
        }
      }
      views.forEachIndexed { i, v -> v.put(nodes[i], s.ink, s.u) }
      cursor = cursor.coerceIn(0, maxOf(0, nodes.size - 1))
      if (!same) paint(true) else caption.let { it.ops = if (on) nodes.getOrNull(cursor)?.caption ?: emptyList() else emptyList(); it.invalidate() }
    }
    fun pictures() {
      plain.invalidate()
      views.forEach { it.invalidate() }
    }
    fun way(d: Int) = nodes.getOrNull(cursor)?.go?.get(d) ?: -1
    fun move(i: Int) {
      if (i == cursor || i !in nodes.indices) return
      cursor = i
      paint(false)
    }
    fun lit(v: Boolean) {
      if (on == v) return
      on = v
      paint(false)
    }
    fun press(v: Boolean) {
      val n = nodes.getOrNull(cursor) ?: return
      val k = if (v) 1 + (n.grow - 1) * 0.2f - 0.02f else if (on) n.grow else 1f
      views[cursor].animate().scaleX(k).scaleY(k).setDuration(if (v) 70 else 160).setInterpolator(SNAP).start()
    }
    private fun paint(atOnce: Boolean) {
      views.forEachIndexed { i, v ->
        val l = on && i == cursor
        if (v.lit == l && !atOnce) return@forEachIndexed
        v.lit = l
        v.translationZ = if (l) 1f else 0f
        v.invalidate()
        val k = if (l) nodes[i].grow else 1f
        v.animate().cancel()
        if (atOnce) { v.scaleX = k; v.scaleY = k } else v.animate().scaleX(k).scaleY(k).setDuration(170).setInterpolator(SNAP).start()
      }
      caption.ops = if (on) nodes.getOrNull(cursor)?.caption ?: emptyList() else emptyList()
      caption.invalidate()
      caption.animate().cancel()
      caption.alpha = if (atOnce) 1f else 0f
      if (!atOnce) caption.animate().alpha(1f).setDuration(180).start()
    }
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
        Item(n.optString("id"), Scene.rect(n.getJSONArray("r")), n.optInt("on") == 1, Scene.read(act, ops), Scene.read(act, ops, dark))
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
      rail.shader = LinearGradient(if (s.rtl) w else 0f, 0f, if (s.rtl) w - 9 * s.u else 9 * s.u, 0f, 0x59000000, 0, Shader.TileMode.CLAMP)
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
