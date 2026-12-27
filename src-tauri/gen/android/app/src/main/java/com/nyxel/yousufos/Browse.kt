package com.nyxel.yousufos

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.text.TextPaint
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject
import java.util.Date

/** The interface's own letters (Manrope, Noto Kufi for Arabic) on native screens. */
object Fonts {
  private var made: Array<Typeface>? = null
  fun get(ctx: Context, ours: Boolean): Array<Typeface> {
    if (!ours || Build.VERSION.SDK_INT < 29) return arrayOf(Typeface.create("sans-serif", Typeface.NORMAL), Typeface.create("sans-serif-medium", Typeface.NORMAL), Typeface.DEFAULT_BOLD)
    made?.let { return it }
    return try {
      arrayOf(450, 620, 760).map { w ->
        val f = { file: String ->
          android.graphics.fonts.FontFamily.Builder(android.graphics.fonts.Font.Builder(ctx.assets, "fonts/$file.ttf").setFontVariationSettings("'wght' $w").setWeight(400).build()).build()
        }
        Typeface.CustomFallbackBuilder(f("manrope")).addCustomFallback(f("kufi")).setSystemFallback("sans-serif").build()
      }.toTypedArray().also { made = it }
    } catch (_: Exception) {
      get(ctx, false)
    }
  }
}

/**
 * Live TV on the whole screen while choosing: categories, channels, and what's
 * on the highlighted one, with room at the bottom for its picture. The picture
 * itself belongs to TunerActivity (host), which grows it when a channel is opened.
 *
 * o: {u: pixels per rem, dir, colors {canvas, ink, accent, onAccent}, words, sources: [{id, label, ids?}],
 *     source, favs: [url], preview, hold: fav|menu, clock24, ourFont, cats: [{id, name}]}
 */
@SuppressLint("ViewConstructor")
class Browse(ctx: Context, private val host: Host, private val o: JSONObject, all: JSONArray) : FrameLayout(ctx) {
  interface Host {
    /** The highlight has rested on this channel: its picture, please. */
    fun preview(list: List<JSONObject>, label: String, index: Int)
    /** The highlight has moved on: no picture until it rests. */
    fun cover(key: String)
    fun watch(list: List<JSONObject>, label: String, index: Int)
    fun number(n: String)
    fun close(to: String)
  }

  private class Source(val id: String, val label: String, val icon: String, var list: List<JSONObject>?) {
    var note = ""
    var action = ""
  }

  companion object {
    private val TVS = setOf(KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.KEYCODE_VOLUME_MUTE, KeyEvent.KEYCODE_MUTE, KeyEvent.KEYCODE_POWER, KeyEvent.KEYCODE_TV_POWER, KeyEvent.KEYCODE_SLEEP)
    private const val STILL = 750L // ms on a channel before its picture starts
    fun key(c: JSONObject): String = c.optString("url").ifEmpty { "tv:${c.optLong("id")}" }
  }

  private val u = o.optDouble("u", 16.0).toFloat().coerceIn(6f, 60f)
  private fun r(v: Float) = v * u
  private fun ri(v: Float) = (v * u).toInt()
  private val rtl = o.optString("dir") == "rtl"
  private val words = o.optJSONObject("words") ?: JSONObject()
  private fun w(k: String) = words.optString(k)
  private val colors = o.optJSONObject("colors") ?: JSONObject()
  private fun color(k: String, d: Int) = try { Color.parseColor(colors.optString(k)) } catch (_: Exception) { d }
  private val canvasColor = color("canvas", 0xFF07080B.toInt())
  private val ink = color("ink", 0xFFF6F4EF.toInt())
  private val accent = color("accent", 0xFFD9B45A.toInt())
  private fun fade(c: Int, a: Float) = (c and 0xFFFFFF) or ((a * 255).toInt() shl 24)
  private fun mix(a: Int, b: Int, k: Float) = Color.rgb(
    (Color.red(a) * k + Color.red(b) * (1 - k)).toInt(), (Color.green(a) * k + Color.green(b) * (1 - k)).toInt(), (Color.blue(a) * k + Color.blue(b) * (1 - k)).toInt())
  private val fonts = Fonts.get(ctx, o.optBoolean("ourFont", true))
  private val previews = o.optString("preview", "picture") != "off"
  private val still = o.optBoolean("still")
  private val holdMenu = o.optString("hold") == "menu"
  private val handler = Handler(Looper.getMainLooper())
  private val clock = java.text.SimpleDateFormat(if (o.optBoolean("clock24")) "HH:mm" else "h:mm a", java.util.Locale.forLanguageTag(o.optString("locale", "en")))

  var favs: MutableSet<String> = HashSet()
    set(v) { field = v; list.invalidate() }

  private val byId = HashMap<Long, JSONObject>()
  private val sources = ArrayList<Source>()
  private var at = 0 // the source shown
  private var items: List<JSONObject> = emptyList()
  private val remembered = HashMap<String, String>() // source -> channel it was left on

  // ------------------------------------------------------------- the lists
  private val catRow = r(3.35f)
  private val row = r(4.1f)
  private val cats = FastList(ctx, catRow, r(0.9f))
  private val list = FastList(ctx, row, r(0.9f))
  private fun paint(size: Float, face: Int, c: Int, end: Boolean = false) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
    textSize = r(size); typeface = fonts[face]; color = c; textAlign = if (end) Paint.Align.RIGHT else Paint.Align.LEFT
  }
  private val catPaint = paint(1.25f, 1, fade(ink, 0.72f))
  private val catLit = paint(1.25f, 1, canvasColor)
  private val catHere = paint(1.25f, 1, accent)
  private val numPaint = paint(1.2f, 0, fade(ink, 0.55f), true)
  private val numLit = paint(1.2f, 0, fade(canvasColor, 0.6f), true)
  private val namePaint = paint(1.4f, 1, ink)
  private val nameLit = paint(1.4f, 1, canvasColor)
  private val nowPaint = paint(1.15f, 0, fade(ink, 0.6f), true)
  private val nowLit = paint(1.15f, 0, fade(canvasColor, 0.66f), true)
  private val heart = paint(1.1f, 0, 0xFFF08080.toInt())
  private val pic = Paint(Paint.FILTER_BITMAP_FLAG)
  private val plate = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xD9FFFFFF.toInt() }
  private val spot = RectF()

  /** Words cut to the room there is, measured once. */
  private class Cut(val name: String, val width: Float, val now: String, val epg: Epg.Info?)
  private val cuts = HashMap<Int, Cut>()
  private fun mid(y: Float, h: Float, p: Paint) = y + h / 2 - (p.ascent() + p.descent()) / 2

  /** Text whose left edge is x from the start side (mirrored in Arabic). */
  private fun put(c: Canvas, s: String, x: Float, y: Float, w: Float, p: TextPaint) {
    val end = p.textAlign == Paint.Align.RIGHT
    if (!rtl) return c.drawText(s, x, y, p)
    p.textAlign = if (end) Paint.Align.LEFT else Paint.Align.RIGHT
    c.drawText(s, w - x, y, p)
    p.textAlign = if (end) Paint.Align.RIGHT else Paint.Align.LEFT
  }

  private fun paintCat(c: Canvas, i: Int, y: Float, lit: Boolean) {
    val h = catRow * 0.93f
    val p = if (lit) catLit else if (i == at + 1 && !cats.active) catHere else catPaint
    val s = if (i == 0) w("search") else sources[i - 1].label
    val W = cats.width.toFloat()
    var x = r(1.1f)
    Icons.get(if (i == 0) "search" else sources[i - 1].icon)?.let { path ->
      val k = r(1.3f) / 24f
      line.color = p.color
      line.strokeWidth = 2f
      c.save()
      c.translate(if (rtl) W - x - r(1.3f) else x, y + (h - r(1.3f)) / 2)
      c.scale(k, k)
      c.drawPath(path, line)
      c.restore()
      x += r(2.1f)
    }
    put(c, catCuts.getOrPut(i) { TextUtils.ellipsize(s, p, W - x - r(1.1f), TextUtils.TruncateAt.END).toString() }, x, mid(y, h, p), W, p)
  }
  private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
  private val catCuts = HashMap<Int, String>()

  private fun paintChannel(c: Canvas, i: Int, y: Float, lit: Boolean) {
    val ch = items.getOrNull(i) ?: return
    val h = row * 0.93f
    val W = list.width.toFloat()
    val logo = ch.optString("logo")
    val fav = key(ch) in favs
    var x = r(6.0f)
    put(c, ch.optString("number").ifEmpty { "${i + 1}" }, r(4.7f), mid(y, h, numPaint), W, if (lit) numLit else numPaint)
    if (logo.isNotEmpty()) {
      val lw = r(3.8f); val lh = r(2.6f)
      val left = if (rtl) W - x - lw else x
      Logos.get(logo)?.let { b ->
        val top = y + (h - lh) / 2
        if (ch.optBoolean("light") || lit) {
          spot.set(left, top, left + lw, top + lh)
          if (ch.optBoolean("light")) c.drawRoundRect(spot, r(0.4f), r(0.4f), plate)
        }
        val k = minOf(lw / b.width, lh / b.height, 1f)
        spot.set(left + (lw - b.width * k) / 2, top + (lh - b.height * k) / 2, left + (lw + b.width * k) / 2, top + (lh + b.height * k) / 2)
        c.drawBitmap(b, null, spot, pic)
      }
      x += lw + r(1.2f)
    }
    val id = ch.optLong("id")
    val e = if (id > 0) Epg.get(id) else null
    var cut = cuts[i]
    if (cut == null || cut.epg !== e) {
      val room = W - x - r(1.3f)
      val say = e?.now?.ifEmpty { null } ?: if (ch.optBoolean("radio")) w("radio") else ""
      val name = TextUtils.ellipsize(ch.optString("name"), namePaint, if (say.isEmpty()) room - r(2f) else room * 0.62f, TextUtils.TruncateAt.END).toString()
      val wide = namePaint.measureText(name)
      cut = Cut(name, wide, if (say.isEmpty()) "" else TextUtils.ellipsize(say, nowPaint, room - wide - r(3.4f), TextUtils.TruncateAt.END).toString(), e)
      cuts[i] = cut
    }
    put(c, cut.name, x, mid(y, h, namePaint), W, if (lit) nameLit else namePaint)
    if (fav) put(c, "♥", x + cut.width + r(0.9f), mid(y, h, heart), W, heart)
    if (cut.now.isNotEmpty()) put(c, cut.now, W - r(1.3f), mid(y, h, nowPaint), W, if (lit) nowLit else nowPaint)
  }

  // ------------------------------------------------------------- the rest of the screen
  private fun text(size: Float, face: Int, c: Int, lines: Int = 1) = TextView(context).apply {
    setTextColor(c)
    setTextSize(TypedValue.COMPLEX_UNIT_PX, r(size))
    typeface = fonts[face]
    maxLines = lines
    ellipsize = TextUtils.TruncateAt.END
    includeFontPadding = false
    gravity = Gravity.START
    textDirection = if (rtl) View.TEXT_DIRECTION_RTL else View.TEXT_DIRECTION_LTR // sides follow the screen, not the channel's name
  }
  private val head = text(1.15f, 1, fade(ink, 0.7f))
  private val total = text(1.15f, 0, fade(ink, 0.7f))
  private val note = text(1.25f, 0, fade(ink, 0.72f), 6)
  private val number = text(1.4f, 1, accent)
  private val name = text(2.2f, 2, ink, 2)
  private val logo = ImageView(context).apply { scaleType = ImageView.ScaleType.FIT_CENTER }
  private val onNow = text(1.05f, 0, fade(ink, 0.7f))
  private val time = text(1.05f, 0, fade(ink, 0.7f))
  private val title = text(1.6f, 1, ink, 2)
  private val bar = object : View(context) {
    var part = 0f
    val back = Paint().apply { color = fade(ink, 0.15f) }
    val done = Paint().apply { color = accent }
    override fun onDraw(c: Canvas) {
      c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), back)
      if (rtl) c.drawRect(width * (1 - part), 0f, width.toFloat(), height.toFloat(), done) else c.drawRect(0f, 0f, width * part, height.toFloat(), done)
    }
  }
  private val next = text(1.15f, 0, fade(ink, 0.7f))
  private val digits = text(3f, 2, accent).apply { gravity = Gravity.CENTER; visibility = GONE }

  /** Where the small picture goes, in pixels. */
  val slot = RectF()
  val ground: Int get() = canvasColor


  // ------------------------------------------------------------- sources
  private fun read(ss: JSONArray, all: JSONArray) {
    for (i in 0 until all.length()) all.getJSONObject(i).let { byId[it.optLong("id")] = it }
    val had = sources.associateBy { it.id }
    sources.clear()
    for (i in 0 until ss.length()) {
      val s = ss.getJSONObject(i)
      val ids = s.optJSONArray("ids")
      val old = had[s.optString("id")]
      @Suppress("UNCHECKED_CAST") val rows = s.opt("rows") as? List<JSONObject>
      sources.add(Source(s.optString("id"), s.optString("label"), s.optString("icon"), rows ?: ids?.let { a -> (0 until a.length()).mapNotNull { k -> byId[a.getLong(k)] } } ?: old?.list).also {
        it.note = if (s.has("note")) s.optString("note") else old?.note ?: ""
        it.action = if (s.has("action")) s.optString("action") else old?.action ?: ""
      })
    }
  }

  /** The internet's lists have arrived: more categories, and logos for the dish's channels. */
  fun setSources(ss: JSONArray, all: JSONArray) {
    if (ss.length() == 0) return
    val here = source?.id
    val on = cats.cursor - 1
    val onId = sources.getOrNull(on)?.id
    read(ss, all)
    catCuts.clear()
    at = sources.indexOfFirst { it.id == here }.coerceAtLeast(0)
    cats.put(sources.size + 1, if (on < 0) 0 else sources.indexOfFirst { it.id == onId }.let { if (it < 0) at else it } + 1)
    val l = source?.list
    if (l != null) {
      val k = current?.let { key(it) }
      val i = list.cursor
      items = l
      cuts.clear()
      list.put(items.size, items.indexOfFirst { key(it) == k }.let { if (it < 0) i else it })
      say()
      handler.removeCallbacks(guide)
      handler.postDelayed(guide, 220)
      if (current?.let { key(it) } != k) moved()
    }
  }

  private val source: Source? get() = sources.getOrNull(at)

  private fun showSource() {
    val s = source ?: return
    cuts.clear()
    items = s.list ?: emptyList()
    val k = remembered[s.id]
    list.put(items.size, if (k == null) 0 else items.indexOfFirst { key(it) == k })
    say()
    if (items.isEmpty() && list.active && s.list != null && s.action.isEmpty()) onCats()
    moved()
  }

  private var spoken = ""
  private fun say() {
    val s = source ?: return
    head.text = spoken.ifEmpty { s.label }
    head.setTextColor(if (spoken.isEmpty()) fade(ink, 0.7f) else accent)
    total.text = if (items.isEmpty()) "" else "${items.size}"
    note.text = if (items.isNotEmpty()) "" else if (s.note.isEmpty() && s.list == null) w("loading") else s.note
    note.visibility = if (note.text.isEmpty()) GONE else VISIBLE
  }

  private val quiet = Runnable { spoken = ""; say() }
  /** A few words above the list. */
  fun notice(t: String) {
    spoken = t
    say()
    handler.removeCallbacks(quiet)
    handler.postDelayed(quiet, 6000)
  }

  /** The interface's answer for a source: {status, channels, text, action}. */
  fun put(id: String, channels: List<JSONObject>?, text: String, action: String) {
    val s = sources.firstOrNull { it.id == id } ?: return
    // The dish's rows are kept as they are, so what's painted is what's played.
    val old = s.list
    if (channels == null && old != null) return // known here already
    s.note = text
    s.action = action
    val same = old != null && channels != null && old.size == channels.size && old.indices.all { key(old[it]) == key(channels[it]) && old[it].optString("name") == channels[it].optString("name") && old[it].optString("logo") == channels[it].optString("logo") }
    if (!same) s.list = channels
    if (s !== source) return
    if (same) return say()
    val i = list.cursor
    val k = current?.let { key(it) }
    val hadNone = items.isEmpty()
    items = channels ?: emptyList()
    cuts.clear()
    val found = items.indexOfFirst { key(it) == (k ?: remembered[id]) }
    list.put(items.size, if (found >= 0) found else if (hadNone) 0 else i)
    say()
    if (items.isEmpty() && list.active && channels != null && action.isEmpty()) onCats()
    if (enterLater && channels != null) {
      enterLater = false
      onList()
    }
    moved()
  }

  /** Hidden: out of every list. */
  fun remove(k: String) {
    for (s in sources) s.list = s.list?.let { l -> com.nyxel.yousufos.nest.Later { l.filter { key(it) != k } } }
    val i = list.cursor
    items = source?.list ?: emptyList()
    cuts.clear()
    list.put(items.size, i)
    say()
    if (items.isEmpty()) onCats()
    moved()
  }

  /** Back from the whole screen: the highlight on the channel that was on last. */
  fun follow(k: String) {
    val i = items.indexOfFirst { key(it) == k }
    if (i >= 0 && i != list.cursor) list.put(items.size, i)
    moved()
  }

  val current: JSONObject? get() = items.getOrNull(list.cursor)

  // ------------------------------------------------------------- the highlighted channel
  private val tell = Runnable { describe() }
  private val guide = Runnable { loadAround() }
  private val rest = Runnable {
    val c = current
    if (previews && c != null && !c.optBoolean("radio") && !c.has("rec") && menu == null) host.preview(items, source?.label ?: "", list.cursor)
  }

  /** Moving costs a repaint of the list and nothing else; the rest waits for a pause. */
  private fun moved() {
    val c = current
    source?.let { s -> if (c != null) remembered[s.id] = key(c) }
    host.cover(if (c == null) "" else key(c))
    handler.removeCallbacks(tell)
    handler.removeCallbacks(guide)
    handler.removeCallbacks(rest)
    handler.postDelayed(tell, 130)
    handler.postDelayed(guide, 220)
    handler.postDelayed(rest, STILL)
  }

  /** Asks for the picture again (the Adhan is over, the TV is back). */
  fun again() = moved()
  fun pause() {
    handler.removeCallbacks(rest)
    handler.removeCallbacks(pick)
  }

  private fun describe() {
    val c = current
    number.text = if (c == null) "" else c.optString("number").ifEmpty { if (c.has("input")) "" else w("internet") }
    name.text = c?.optString("name") ?: ""
    val b = c?.let { Logos.get(it.optString("logo")) }
    logo.setImageBitmap(b)
    logo.visibility = if (b == null) GONE else VISIBLE
    logo.background = if (b != null && c.optBoolean("light")) GradientDrawable().apply { cornerRadius = r(0.8f); setColor(0xD9FFFFFF.toInt()) } else null
    val e = c?.optLong("id")?.takeIf { it > 0 }?.let { Epg.get(it) }
    val on = e != null && e.now.isNotEmpty()
    onNow.text = if (on) w("onNow") else if (c?.optBoolean("radio") == true) w("radio") else c?.optString("group") ?: ""
    time.text = if (on) clock.format(Date(e!!.start)) + " – " + clock.format(Date(e.end)) else ""
    title.text = if (on) e!!.now else ""
    title.visibility = if (on) VISIBLE else GONE
    bar.visibility = title.visibility
    if (on && e!!.end > e.start) bar.part = ((System.currentTimeMillis() - e.start).toFloat() / (e.end - e.start)).coerceIn(0f, 1f)
    bar.invalidate()
    next.text = if (e != null && e.next.isNotEmpty()) w("next") + ": " + e.next + "   " + clock.format(Date(e.nextAt)) else ""
  }

  /** The guide and the logos of the rows on screen and a few around them. */
  private fun loadAround() {
    if (list.moving) { handler.postDelayed(guide, 120); return }
    val near = items.subList((list.cursor - 12).coerceAtLeast(0), (list.cursor + 14).coerceAtMost(items.size))
    val ids = near.map { it.optLong("id") }.filter { it > 0 }
    if (ids.isNotEmpty()) Epg.load(context, ids) { post { refreshed() } }
    Logos.load(near.map { it.optString("logo") }, ri(6.6f), ri(4.6f)) { refreshed() }
  }
  private val refresh = Runnable { list.invalidate(); if (!list.moving) describe() }
  private fun refreshed() {
    // Several answers in a row are one repaint.
    handler.removeCallbacks(refresh)
    handler.postDelayed(refresh, 60)
  }

  // ------------------------------------------------------------- the channel's menu (hold OK, yellow)
  private var menu: FastList? = null
  private var menuBox: FrameLayout? = null
  private class Act(val label: String, val run: () -> Unit)
  private val inCats = o.optJSONArray("cats") ?: JSONArray()

  private fun openMenu() {
    val c = current ?: return
    val k = key(c)
    val acts = ArrayList<Act>()
    if (c.has("rec")) {
      // A recording: seen, stopped, deleted.
      acts.add(Act(w("watch")) { closeMenu(); ok() })
      if (c.optBoolean("on")) acts.add(Act(w("recStop")) { closeMenu(); Bridge.emit("browse-rec-stop", JSONObject().put("id", c.optString("rec")).toString()) })
      acts.add(Act(w("delete")) { show(w("sure").replace("{name}", c.optString("name")), listOf(Act(w("cancel")) { closeMenu() }, Act(w("delete")) { closeMenu(); Bridge.emit("browse-rec-delete", JSONObject().put("id", c.optString("rec")).toString()); remove(k) })) })
      return show(c.optString("name"), acts)
    }
    acts.add(Act(w("watch")) { closeMenu(); host.watch(items, source?.label ?: "", list.cursor) })
    acts.add(Act(if (k in favs) w("unfav") else w("addfav")) { closeMenu(); fav() })
    for (i in 0 until inCats.length()) {
      val cat = inCats.getJSONObject(i)
      val keys = cat.optJSONArray("urls") ?: JSONArray()
      val had = (0 until keys.length()).any { keys.optString(it) == k }
      acts.add(Act((if (had) "✓  " else "+  ") + cat.optString("name")) {
        closeMenu()
        val now = JSONArray()
        for (j in 0 until keys.length()) if (keys.optString(j) != k) now.put(keys.optString(j))
        if (!had) now.put(k)
        cat.put("urls", now)
        Bridge.emit("browse-category", JSONObject().put("url", k).put("cat", cat.optString("id")).put("on", !had).toString())
      })
    }
    val times = o.optJSONArray("records")
    if (times != null && !c.has("input") && !c.optBoolean("radio")) acts.add(1, Act("●  " + w("record")) {
      show(w("record") + ": " + c.optString("name"), (0 until times.length()).map { i -> val x = times.getJSONArray(i); Act(x.getString(1)) { closeMenu(); Bridge.emit("browse-record", JSONObject().put("url", k).put("minutes", x.getInt(0)).toString()) } }, w("recRoom"))
    })
    acts.add(Act(w("hide")) { closeMenu(); hide(c) })
    show(c.optString("name"), acts)
  }
  private fun show(title: String, acts: List<Act>, small: String = "") {
    menuBox?.let { removeView(it) }
    val high = catRow * minOf(acts.size, 9)
    val m = FastList(context, catRow, r(0.9f))
    m.litPaint.color = ink
    m.paintRow = { cv, i, y, lit ->
      val p = if (lit) catLit else menuPaint
      put(cv, TextUtils.ellipsize(acts[i].label, p, m.width - r(2.4f), TextUtils.TruncateAt.END).toString(), r(1.2f), mid(y, catRow * 0.93f, p), m.width.toFloat(), p)
    }
    m.active = true
    m.put(acts.size, 0)
    val card = LinearLayout(context).apply {
      orientation = LinearLayout.VERTICAL
      background = GradientDrawable().apply { cornerRadius = r(1.4f); setColor(mix(ink, canvasColor, 0.1f)); setStroke(maxOf(1, ri(0.08f)), fade(ink, 0.14f)) }
      setPadding(ri(1.2f), ri(1.5f), ri(1.2f), ri(1.2f))
      addView(text(1.55f, 2, ink).apply { text = title }, LinearLayout.LayoutParams(MATCH, WRAP).apply { setMargins(ri(1.2f), 0, ri(1.2f), ri(if (small.isEmpty()) 1.2f else 0.4f)) })
      if (small.isNotEmpty()) addView(text(1.1f, 0, fade(ink, 0.7f), 2).apply { text = small }, LinearLayout.LayoutParams(MATCH, WRAP).apply { setMargins(ri(1.2f), 0, ri(1.2f), ri(1.2f)) })
      addView(m, LinearLayout.LayoutParams(MATCH, high.toInt()))
    }
    menuActs = acts
    menu = m
    menuBox = FrameLayout(context).apply {
      setBackgroundColor(fade(canvasColor, 0.72f))
      addView(card, LayoutParams(ri(34f), WRAP, Gravity.CENTER))
    }.also { addView(it, LayoutParams(MATCH, MATCH)) }
  }
  private val menuPaint = paint(1.25f, 1, fade(ink, 0.85f))
  private var menuActs: List<Act> = emptyList()
  private fun closeMenu() {
    menuBox?.let { removeView(it) }
    menuBox = null
    menu = null
    moved()
  }

  private fun fav() {
    val c = current ?: return
    if (c.has("rec")) return openMenu()
    val k = key(c)
    if (!favs.remove(k)) favs.add(k)
    list.invalidate()
    if (c.has("input")) Bridge.emit("tuner-fav", JSONObject().put("id", c.optLong("id")).toString())
    else Bridge.emit("player-fav", JSONObject().put("url", k).toString())
  }

  private var asked = ""
  private fun hide(c: JSONObject, sure: Boolean = true) {
    val k = key(c)
    if (!sure && asked != k) {
      asked = k
      handler.postDelayed({ asked = "" }, 5000)
      return notice(w("hideAgain").replace("{name}", c.optString("name")))
    }
    asked = ""
    Bridge.emit("browse-hide", JSONObject().put("url", k).toString())
    remove(k)
    notice(w("hidden").replace("{name}", c.optString("name")))
  }

  // ------------------------------------------------------------- the remote
  private fun onCats() {
    list.active = false
    cats.active = true
  }
  private fun onList() {
    if (items.isEmpty()) return
    cats.active = false
    list.active = true
  }

  // Passing over the categories is smooth; the one it rests on is opened.
  private var enter = false
  private var enterLater = false
  private val pick = Runnable { choose() }
  private fun choose() {
    val i = cats.cursor - 1
    if (i < 0 || i == at) {
      if (enter && i >= 0) onList()
      enter = false
      return
    }
    at = i
    val s = sources[i]
    // Not here yet: on to its channels as soon as they are.
    enterLater = enter && s.list == null
    if (enter && s.list?.isNotEmpty() == true) {
      cats.active = false
      list.active = true
    }
    enter = false
    showSource()
    Bridge.emit("browse-source", JSONObject().put("id", s.id).toString())
  }

  private var typed = ""
  private val jump = Runnable {
    val n = typed
    typed = ""
    digits.visibility = GONE
    host.number(n)
  }

  /** The coloured buttons: favourite, search, menu, hide. */
  fun colour(code: Int) {
    if (menu != null) return
    if (code == KeyEvent.KEYCODE_PROG_GREEN) return host.close("search")
    if (!list.active) return
    when (code) {
      KeyEvent.KEYCODE_PROG_RED -> fav()
      KeyEvent.KEYCODE_PROG_YELLOW -> openMenu()
      KeyEvent.KEYCODE_PROG_BLUE -> current?.let { if (it.has("rec")) openMenu() else hide(it, sure = false) }
    }
  }

  private var okDown = false
  private var okLong = false

  fun key(e: KeyEvent): Boolean {
    val down = e.action == KeyEvent.ACTION_DOWN
    val first = down && e.repeatCount == 0
    val code = e.keyCode
    if (Keys.isOk(code) || code == KeyEvent.KEYCODE_ENTER) {
      if (first) {
        okDown = true
        okLong = false
      } else if (down && okDown && !okLong && e.eventTime - e.downTime >= 550) {
        okLong = true
        if (menu == null && list.active) if (holdMenu) openMenu() else fav()
      } else if (!down) {
        if (okDown && !okLong) ok()
        okDown = false
      }
      return true
    }
    val back = code == KeyEvent.KEYCODE_BACK || code == KeyEvent.KEYCODE_ESCAPE || code == KeyEvent.KEYCODE_BUTTON_B
    val l = menu ?: if (list.active) list else cats
    if (down) when (code) {
      KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN -> {
        val way = if (code == KeyEvent.KEYCODE_DPAD_DOWN) 1 else -1
        // Held for a while, a list of 700 goes by faster.
        val by = if (l !== list) 1 else if (e.repeatCount > 60) 3 else if (e.repeatCount > 25) 2 else 1
        var to = l.cursor + way * by
        // One press past the end goes round; holding stops there.
        if (to !in 0 until l.count) to = if (first && l.count > 1) (to + l.count) % l.count else to.coerceIn(0, maxOf(0, l.count - 1))
        if (to != l.cursor) step(l, to)
      }
      KeyEvent.KEYCODE_CHANNEL_UP, KeyEvent.KEYCODE_PAGE_UP, KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_MEDIA_PREVIOUS -> step(l, l.cursor - 9)
      KeyEvent.KEYCODE_CHANNEL_DOWN, KeyEvent.KEYCODE_PAGE_DOWN, KeyEvent.KEYCODE_BUTTON_R1, KeyEvent.KEYCODE_MEDIA_NEXT -> step(l, l.cursor + 9)
      KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> if (first && menu == null) {
        val towards = (code == KeyEvent.KEYCODE_DPAD_RIGHT) != rtl
        if (towards) { if (cats.active) enterNow() } else if (list.active) onCats() else host.close("menu")
      }
      KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_INFO, KeyEvent.KEYCODE_BUTTON_START -> if (first && menu == null && list.active) openMenu()
      KeyEvent.KEYCODE_MEDIA_RECORD -> if (first && menu == null && list.active) current?.let { if (it.has("input") || it.has("rec")) openMenu() else Bridge.emit("record-key", JSONObject().put("url", key(it)).toString()) }
      KeyEvent.KEYCODE_BUTTON_Y -> if (first && menu == null && list.active) if (holdMenu) openMenu() else fav()
      in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 -> if (first && menu == null) {
        typed = (typed + (code - KeyEvent.KEYCODE_0)).takeLast(4)
        digits.text = typed
        digits.visibility = VISIBLE
        handler.removeCallbacks(jump)
        handler.postDelayed(jump, 1500)
      }
    } else if (back) {
      if (menu != null) closeMenu() else if (list.active) onCats() else host.close("menu")
    }
    // The TV's own buttons stay the TV's; everything else belongs to the list.
    return code !in TVS
  }

  private fun step(l: FastList, to: Int) {
    l.moveTo(to)
    if (l === list) moved()
    else if (l === cats) {
      enterLater = false
      handler.removeCallbacks(pick)
      handler.postDelayed(pick, 250)
    }
  }

  private fun enterNow() {
    handler.removeCallbacks(pick)
    if (cats.cursor == 0) return
    enter = true
    choose()
  }

  private fun ok() {
    menu?.let { m -> menuActs.getOrNull(m.cursor)?.run?.invoke(); return }
    if (cats.active) {
      if (cats.cursor == 0) host.close("search")
      else if (sources.getOrNull(cats.cursor - 1)?.let { it.action.isNotEmpty() && it.list?.isEmpty() != false } == true) host.close(sources[cats.cursor - 1].action)
      else enterNow()
      return
    }
    if (current == null) {
      source?.action?.takeIf { it.isNotEmpty() }?.let { host.close(it) }
      return
    }
    val c = current
    if (c?.has("rec") == true) { Bridge.emit("browse-rec", JSONObject().put("id", c.optString("rec")).toString()); return }
    host.watch(items, source?.label ?: "", list.cursor)
  }

  // Last, once everything above it has been made.
  init {
    layoutDirection = if (rtl) LAYOUT_DIRECTION_RTL else LAYOUT_DIRECTION_LTR
    // (The one that only stands there lies on the page itself.)
    if (!still) addView(Backdrop.Piece(context, 0, 0), LayoutParams(MATCH, MATCH))
    read(o.optJSONArray("sources") ?: JSONArray(), all)
    at = sources.indexOfFirst { it.id == o.optString("source") }.coerceAtLeast(0)

    for (l in arrayOf(cats, list)) {
      l.litPaint.color = ink
      l.restPaint.color = fade(accent, 0.18f)
    }
    list.restPaint.color = fade(ink, 0.08f)
    cats.paintRow = ::paintCat
    list.paintRow = ::paintChannel

    val W = resources.displayMetrics.widthPixels.toFloat()
    val H = resources.displayMetrics.heightPixels.toFloat()
    // Measured from the start side; mirrored for Arabic by the layout direction.
    fun place(v: View, x: Float, y: Float, w: Int, h: Int) = addView(v, LayoutParams(w, h, Gravity.TOP or Gravity.START).apply { marginStart = kotlin.math.round(x).toInt(); topMargin = kotlin.math.round(y).toInt() })
    // Exactly where the page behind has them: {title, cats, list, info}: [x from the start side, y, width].
    val at0 = o.optJSONObject("at") ?: JSONObject()
    fun spot(k: String, i: Int, d: Float) = at0.optJSONArray(k)?.optDouble(i, d.toDouble())?.toFloat() ?: d
    val top = spot("title", 1, r(3.5f))
    val below = spot("cats", 1, r(7.5f))
    val catX = spot("cats", 0, r(9f))
    val catW = spot("cats", 2, r(18.5f))
    val listX = spot("list", 0, r(29.9f))
    val infoW = spot("info", 2, r(28.6f))
    val infoX = spot("info", 0, W - r(3.4f) - infoW)
    val listW = spot("list", 2, infoX - r(4.4f) - listX)
    val deep = H - below - r(1.6f)
    val whole = { h: Float -> (kotlin.math.floor(deep / h) * h).toInt() }
    place(text(2.4f, 2, ink).apply { text = w("title") }, catX + r(1.1f), top - r(0.09f), catW.toInt(), WRAP)
    place(cats, catX, below, catW.toInt(), whole(catRow))
    place(LinearLayout(context).apply {
      orientation = LinearLayout.HORIZONTAL
      gravity = Gravity.CENTER_VERTICAL
      addView(head, LinearLayout.LayoutParams(0, WRAP, 1f))
      addView(total, LinearLayout.LayoutParams(WRAP, WRAP).apply { marginStart = ri(1.4f) })
    }, listX + r(1.3f), top, (listW - r(2.6f)).toInt(), ri(3.4f))
    place(list, listX, below, listW.toInt(), whole(row))
    place(note.apply { setLineSpacing(r(0.4f), 1f) }, listX + r(1.3f), below + r(0.6f), (listW - r(2.6f)).toInt(), WRAP)

    val names = LinearLayout(context).apply {
      orientation = LinearLayout.VERTICAL
      addView(number)
      addView(name.apply { setLineSpacing(0f, 1.12f) }, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = -ri(0.1f) })
    }
    val info = LinearLayout(context).apply {
      orientation = LinearLayout.VERTICAL
      addView(LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        addView(names, LinearLayout.LayoutParams(0, WRAP, 1f))
        addView(logo, LinearLayout.LayoutParams(ri(7f), ri(5f)).apply { marginStart = ri(1.2f) })
      })
      addView(LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        addView(onNow, LinearLayout.LayoutParams(0, WRAP, 1f))
        addView(time)
      }, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = ri(1.8f) })
      addView(title, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = ri(0.5f) })
      addView(bar, LinearLayout.LayoutParams(MATCH, ri(0.35f)).apply { topMargin = ri(0.9f) })
      addView(next, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = ri(1f) })
    }
    place(info, infoX, top + r(0.4f), infoW.toInt(), WRAP)
    val ph = infoW * 9 / 16
    val py = H - r(2.4f) - r(2.5f) - ph
    // Whole pixels, or a line of the picture shows at its edges.
    val sx = kotlin.math.round(if (rtl) W - infoX - infoW else infoX)
    val sy = kotlin.math.round(py)
    slot.set(sx, sy, sx + kotlin.math.round(infoW), sy + kotlin.math.round(ph))
    place(LinearLayout(context).apply {
      orientation = LinearLayout.HORIZONTAL
      addView(text(1.05f, 0, fade(ink, 0.7f)).apply { text = w("ok") }, LinearLayout.LayoutParams(0, WRAP, 1f))
      addView(text(1.05f, 0, fade(ink, 0.7f)).apply { text = w("holdOk") })
    }, infoX, H - r(2.4f) - r(1.5f), infoW.toInt(), WRAP)
    digits.background = GradientDrawable().apply { cornerRadius = r(1.2f); setColor(mix(ink, canvasColor, 0.12f)) }
    digits.setPadding(ri(2f), ri(0.9f), ri(2f), ri(0.9f))
    addView(digits, LayoutParams(WRAP, WRAP, Gravity.TOP or Gravity.END).apply { marginEnd = ri(3f); topMargin = ri(3f) })

    cats.put(sources.size + 1, at + 1)
    list.active = !still
    showSource()
    describe()
  }

  override fun onDetachedFromWindow() {
    super.onDetachedFromWindow()
    handler.removeCallbacksAndMessages(null)
  }
}

private const val MATCH = FrameLayout.LayoutParams.MATCH_PARENT
private const val WRAP = FrameLayout.LayoutParams.WRAP_CONTENT
