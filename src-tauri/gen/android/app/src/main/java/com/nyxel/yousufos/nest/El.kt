package com.nyxel.yousufos.nest

import android.text.TextPaint
import com.nyxel.yousufos.Faces
import java.text.BreakIterator
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** One piece of a page: a box with things in it, words, a line icon or a picture. */
class El(val kind: Int, val names: String) {
  val kids = ArrayList<El>()
  var words = ""; var auto = false; var src = ""
  /** A button: its name (the highlight finds it again by it when the page is made anew) and what it does. */
  var key = ""; var act: (() -> Unit)? = null; var hold: (() -> Unit)? = null; var onFocus: (() -> Unit)? = null; var onKey: ((Int) -> Boolean)? = null
  var first = false; /** One of a row of tabs; true: the chosen one. Coming from elsewhere starts at that. */ var among: Boolean? = null; var trap = ""; var line = ""; var enter = ""; var top = false; var bar = false; var row = false; var snap = false
  /** What the names can't say. */
  var paint: ((android.graphics.Canvas, Float, Float) -> Unit)? = null
  var back: Any? = null; var share = -1f; var glow: Shade? = null; var ltr = false; var gone = 1f; var wish = 0
  /** Only there while this button has the highlight. */
  var showsFor = ""
  /** While it's there, only its own buttons can have the highlight. */
  var modal = false
  /** Looks as if it were in this button ("group-focus:"). */
  var litBy = ""
  /** Where it grows from: 0 its left side, 0.5 the middle. */
  var pivot = 0.5f
  /** Its place in a grid: first row, first column, and those after its last ones. */
  var area: IntArray? = null
  /** These letters in the accent colour. */
  var mark: IntRange? = null; var bold = false
  /** How it comes in, or keeps moving (Move); slides to its new place in what it's in, known by this name. */
  var anim: Move? = null; var slide = ""
  var over: El? = null
  /** A whole page: it stays as it was worked out (and painted) while only the menu or something over it changes. */
  var keeps = false; var dressed = false; var node0: Any? = null; var drawnAt = 0; var scrolls0: List<El>? = null; var spots0 = FloatArray(0); var counted = false; var tint0 = 0; var plain0 = 0; var slip0: Any? = null
  /** Words that move along by themselves. */
  var roll: Roll? = null
  // Worked out:
  lateinit var st: Style
  var x = 0f; var y = 0f; var w = 0f; var h = 0f
  var lines: List<Line>? = null; var full = Float.NaN; var least = Float.NaN
  var forW = Float.NaN; var forH = Float.NaN; var set = false
  var inW = 0f; var inH = 0f; var fixX = 0f; var fixY = 0f; var across = 1; var down = 1
  val nav get() = act != null
  // Words take their looks from what they're in.
  var size = 0f; var weight = 400; var lead = 1.5f; var leadPx = 0f; var track = 0f; var align = 0; var upper = false; var tab = false; var face = "ui"; var rtl = false

  companion object { /** The room a menu at the side needs, where there is none (Layouts). */ var bar = "side"; fun fit(names: String) = if (bar == "side") names else Layouts.fit(names, bar)
    const val BOX = 0; const val WORDS = 1; const val ICON = 2; const val PICTURE = 3 }

  inline fun box(names: String = "", f: El.() -> Unit = {}): El = add(El(BOX, fit(names))).also(f)
  fun text(words: String, names: String = "", auto: Boolean = false): El = add(El(WORDS, names)).also { it.words = words; it.auto = auto }
  fun icon(name: String, names: String = "") = add(El(ICON, names)).also { it.src = name }
  fun picture(src: String, names: String = "") = add(El(PICTURE, names)).also { it.src = src }
  inline fun button(key: String, names: String, noinline act: () -> Unit, f: El.() -> Unit): El = add(El(BOX, fit(names))).also { it.key = key; it.act = act; it.f() }
  fun add(e: El): El { kids.add(e); e.over = this; return e }

  class Line(val s: String, val w: Float, val from: Int = 0)

  /** Reads its names, and hands down what words inherit. */
  fun dress(on: String?, near: Boolean) {
    if (dressed && on == null && !near) return
    val lit = nav && key == on
    st = Style.of(names, lit, near || (litBy.isNotEmpty() && litBy == on))
    val o = over
    if (o != null) { size = o.size; weight = o.weight; lead = o.lead; leadPx = o.leadPx; track = o.track; align = o.align; upper = o.upper; tab = o.tab; face = o.face; rtl = o.rtl }
    else { size = Look.rem; rtl = Look.rtl }
    if (st.size > 0) size = st.size
    if (st.weight > 0) weight = st.weight
    if (st.lead > 0) { lead = st.lead; leadPx = 0f }
    if (st.leadPx > 0) leadPx = st.leadPx
    if (!st.track.isNaN()) track = st.track
    if (st.align >= 0) align = st.align
    if (st.upper >= 0) upper = st.upper == 1
    if (st.tab) tab = true
    if (st.face.isNotEmpty()) face = when (st.face) { "quran", "mushaf" -> Look.quran; else -> "ui" }
    if (wish > 0) weight = wish
    if (auto && kind == WORDS) rtl = first(words) else if (ltr) rtl = false else if (names.startsWith("arabic") || names.contains(" arabic") || st.face == "quran" || st.face == "mushaf") rtl = true
    for (k in kids) k.dress(on, near || lit)
    if (keeps) dressed = true
  }

  /** Whether the first letter that says so is Arabic. */
  private fun first(s: String): Boolean { for (c in s) { val d = Character.getDirectionality(c); if (d == Character.DIRECTIONALITY_RIGHT_TO_LEFT || d == Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC) return true; if (d == Character.DIRECTIONALITY_LEFT_TO_RIGHT) return false }; return false }
  val pen: TextPaint get() = Pens.get(face, weight, size, track, tab)
  val lineH: Float get() = if (leadPx > 0) leadPx else {
    // Arabic hangs lower: tight lines of it get more room when there are several.
    val l = if (st.clamp > 0 && lead < 1.45f && Pens.arabic(words)) 1.45f else lead
    size * l
  }
  fun shown() = (if (upper) words.uppercase() else words)

  /** The lines of its words in a width. */
  fun wrap(width: Float): List<Line> = lay(width).let { l -> if (mark != null || auto) l else l.map { x -> val s = turned(x.s, rtl); if (s === x.s) x else Line(s, x.w, x.from) } }
  /** Both kinds of letters in one line: it runs the page's way, whichever comes first. */
  private fun turned(s: String, rtl: Boolean): String { var ar = false; var la = false; for (c in s) { if (c in '\u0590'..'\u08ff') ar = true else if (c.isLetter()) la = true }; return if (ar && la && first(s) != rtl) (if (rtl) "\u200f" else "\u200e") + s else s }
  private fun lay(width: Float): List<Line> {
    if (words.length < 40) return lay0(width)
    val k = Laid(shown(), pen, width, st.clamp, st.oneLine, st.trunc)
    return Laid.kept[k] ?: lay0(width).also { Laid.kept.put(k, it) }
  }
  /** Long words in lines, as they were worked out before. */
  data class Laid(val s: String, val pen: TextPaint, val w: Float, val clamp: Int, val one: Boolean, val cut: Boolean) {
    override fun hashCode() = s.hashCode() * 31 + w.hashCode()
    override fun equals(other: Any?) = other is Laid && other.s == s && other.pen === pen && other.w == w && other.clamp == clamp && other.one == one && other.cut == cut
    companion object { val kept = android.util.LruCache<Laid, List<Line>>(2600) }
  }
  private fun lay0(width: Float): List<Line> {
    val p = pen
    val t = shown()
    val out = ArrayList<Line>()
    var base = 0
    var past = 0
    for (part in t.split('\n')) {
      base = past; past += part.length + 1
      val all = Pens.wide(p, part)
      if (st.oneLine || all <= width + 0.5f) {
        if (st.trunc && all > width + 0.5f) { val s = short(part, p, width); out.add(Line(s, Pens.wide(p, s), base)) } else out.add(Line(part, all, base))
        continue
      }
      val b = Pens.breaks; b.setText(part)
      var from = 0; var last = 0; var at = b.first(); var run = 0f; val gap = p.measureText(" ")
      while (true) {
        at = b.next()
        if (at == BreakIterator.DONE) break
        // One word after the other: measuring them once each is much quicker than the line again and again.
        val e0 = trimmed(part, last, at); val word = Pens.wide(p, part.substring(last, e0))
        if (run + word > width + 0.5f && last > from) {
          if (st.clamp > 0 && out.size == st.clamp - 1) {
            val s = short(part.substring(from), p, width); out.add(Line(s, Pens.wide(p, s), base + from)); return out
          }
          val e = trimmed(part, from, last); out.add(Line(part.substring(from, e), Pens.wide(p, part.substring(from, e)), base + from)); from = last; run = 0f
        }
        run += word + (at - e0) * gap; last = at
      }
      if (from < part.length) { val e = trimmed(part, from, part.length); out.add(Line(part.substring(from, e), Pens.wide(p, part.substring(from, e)), base + from)) }
      if (st.clamp > 0 && out.size >= st.clamp) return out.subList(0, st.clamp)
    }
    return out
  }
  /** Cut off with "…"; Arabic after a whole word, because its letters change shape at the end. */
  private fun short(t: String, p: TextPaint, width: Float): String {
    val s = android.text.TextUtils.ellipsize(t, p, width, android.text.TextUtils.TruncateAt.END).toString()
    val n = s.length - 1
    if (!s.endsWith("…") || n < 1 || n >= t.length || t[n] == ' ' || !Pens.arabic(t.substring(n - 1, n + 1))) return s
    val i = s.lastIndexOf(' ')
    return if (i > n / 2) s.substring(0, i) + "…" else s
  }
  private fun trimmed(s: String, from: Int, to: Int): Int { var e = to; while (e > from && s[e - 1] == ' ') e--; return e }
}

/** A way of coming in or moving, by its name; [id] is known as long as it's there, so it happens once; [wait] ms later. */
class Move(val kind: String, val id: String, val wait: Int = 0)

object Pens {
  lateinit var ctx: android.content.Context
  private val made = HashMap<String, TextPaint>()
  val breaks: BreakIterator = BreakIterator.getLineInstance()
  private val AR = Regex("[\u0600-\u06ff]")
  fun arabic(s: String) = AR.containsMatchIn(s)
  fun get(face: String, weight: Int, size: Float, track: Float, tab: Boolean): TextPaint = made.getOrPut("$face$weight/$size/$track/$tab") {
    TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.SUBPIXEL_TEXT_FLAG).apply {
      typeface = Faces.get(ctx, face, weight); textSize = size; letterSpacing = track; if (tab) fontFeatureSettings = "'tnum'"; hinting = android.graphics.Paint.HINTING_OFF
    }
  }
  fun forget() = made.clear()
  /** The end of a verse: its number stands inside the sign, which Android's own letters don't do. */
  val VERSE = Regex("\u06dd[\u0660-\u0669]+")
  /** The sign at the end of a verse, with its number in it. */
  fun sign(c: android.graphics.Canvas, s: String, x: Float, y: Float, u: TextPaint) {
    val ring = "\u06dd"; val num = s.substring(1); val box = android.graphics.Rect().also { u.getTextBounds(ring, 0, 1, it) }
    small.set(u); small.textSize = u.textSize * if (num.length > 2) 0.42f else 0.52f; small.textAlign = android.graphics.Paint.Align.CENTER
    val own = android.graphics.Rect().also { small.getTextBounds(num, 0, num.length, it) }
    c.drawText(ring, x, y, u); c.drawText(num, x + box.exactCenterX(), y + box.exactCenterY() - own.exactCenterY(), small)
  }
  private val small = TextPaint()
  fun wide(p: TextPaint, s: String): Float = if (s.indexOf('\u06dd') < 0) p.measureText(s) else p.measureText(VERSE.replace(s, "\u06dd"))
}

/** Where everything goes: rows, columns, grids and things laid on top, by the web's rules (the part of them that's used here). */
object Flow {
  fun page(e: El, w: Float, h: Float) { put(e, w, h); e.x = 0f; e.y = 0f; pin(e, 0f, 0f) }
  /** What stands by the screen's edges, now that it's known where the rest is. */
  private fun pin(e: El, x: Float, y: Float) { for (k in e.kids) { if (k.st.pos == 3) { k.x = k.fixX - x; k.y = k.fixY - y }; pin(k, x + k.x, y + k.y) } }

  private fun padX(s: Style) = s.p[0] + s.p[2] + s.bw[0] + s.bw[2]
  private fun padY(s: Style) = s.p[1] + s.p[3] + s.bw[1] + s.bw[3]
  private fun mx(s: Style) = (if (s.auto and 1 == 0) s.m[0] else 0f) + (if (s.auto and 4 == 0) s.m[2] else 0f)
  private fun my(s: Style) = (if (s.auto and 2 == 0) s.m[1] else 0f) + (if (s.auto and 8 == 0) s.m[3] else 0f)
  private fun inFlow(e: El) = e.st.disp != Style.GONE && e.st.pos < 2
  private fun limW(e: El, w: Float, inside: Float): Float { var v = w; e.st.maxW?.of(inside)?.let { if (!it.isNaN()) v = min(v, it) }; e.st.minW?.of(inside)?.let { if (!it.isNaN()) v = max(v, it) }; return max(v, 0f) }
  private fun limH(e: El, h: Float, inside: Float): Float { var v = h; e.st.maxH?.of(inside)?.let { if (!it.isNaN()) v = min(v, it) }; e.st.minH?.of(inside)?.let { if (!it.isNaN()) v = max(v, it) }; return max(v, 0f) }

  /** As wide as it would like to be. */
  fun wide(e: El): Float {
    if (!e.full.isNaN()) return e.full
    val s = e.st
    val own = s.w?.of(Float.NaN) ?: Float.NaN
    var v = if (!own.isNaN()) own else if (s.aspect > 0 && s.h != null && !s.h!!.of(Float.NaN).isNaN()) s.h!!.of(Float.NaN) * s.aspect else when (e.kind) {
      El.WORDS -> e.shown().split('\n').maxOf { Pens.wide(e.pen, it) } + padX(s)
      El.ICON -> 1.5f * Look.rem
      El.PICTURE -> { val b = Pics.size(e.src); val h = s.h?.of(Float.NaN) ?: s.maxH?.of(Float.NaN) ?: Float.NaN; if (b == null) 0f else if (!h.isNaN()) h * b.first / b.second else b.first * Look.px }
      else -> {
        val k = e.kids.filter { inFlow(it) }
        padX(s) + when {
          k.isEmpty() -> 0f
          s.disp == Style.FLEX && !s.col -> k.sumOf { (wide(it) + mx(it.st)).toDouble() }.toFloat() + s.gapX * (k.size - 1)
          s.disp == Style.GRID -> { val n = s.cols?.size ?: if (s.colFlow) k.size else 1; val c = s.cols; if (c != null && c.any { it.v > 0 && !it.fr }) c.mapIndexed { i, t -> if (t.v > 0 && !t.fr) t.v else k.filterIndexed { j, _ -> j % n == i }.maxOfOrNull { wide(it) } ?: 0f }.sum() + s.gapX * (n - 1) else k.maxOf { wide(it) / it.st.spanX } * n + s.gapX * (n - 1) }
          else -> k.maxOf { wide(it) + mx(it.st) }
        }
      }
    }
    v = limW(e, v, Float.NaN)
    e.full = v
    return v
  }
  /** As narrow as it can be without cutting anything. */
  private fun thin(e: El): Float {
    if (!e.least.isNaN()) return e.least
    val s = e.st
    val own = s.w?.of(Float.NaN) ?: Float.NaN
    val v = if (!own.isNaN()) own else when (e.kind) {
      El.WORDS -> if (s.oneLine) wide(e) else e.shown().split(' ', '\n').maxOf { Pens.wide(e.pen, it) } + padX(s)
      El.ICON, El.PICTURE -> wide(e)
      else -> {
        val k = e.kids.filter { inFlow(it) }
        padX(s) + when {
          k.isEmpty() || s.clip -> 0f
          s.disp == Style.FLEX && !s.col && !s.wrap -> k.sumOf { (floor(it) + mx(it.st)).toDouble() }.toFloat() + s.gapX * (k.size - 1)
          s.disp == Style.GRID -> wide(e) - padX(s)
          else -> k.maxOf { thin(it) + mx(it.st) }
        }
      }
    }
    e.least = limW(e, v, Float.NaN)
    return e.least
  }
  /** What a part of a row won't get smaller than. */
  private fun floor(e: El): Float { val s = e.st; return s.minW?.of(Float.NaN)?.takeIf { !it.isNaN() } ?: if (s.clip) 0f else min(thin(e), s.w?.of(Float.NaN)?.takeIf { !it.isNaN() } ?: Float.MAX_VALUE) }
  private fun heightOf(e: El, w: Float, inside: Float): Float {
    val s = e.st
    val h = s.h?.of(inside) ?: Float.NaN
    return if (!h.isNaN()) limH(e, h, inside) else if (s.aspect > 0 && !w.isNaN()) limH(e, w / s.aspect, inside) else Float.NaN
  }

  /** Gives it a width, a height when that's known, and places what's in it. */
  fun put(e: El, w: Float, h: Float) {
    if (e.set && e.forW == w && (e.forH == h || (e.forH.isNaN() && h.isNaN()))) return
    e.forW = w; e.forH = h; e.set = true
    val s = e.st
    val iw = max(0f, w - padX(s))
    val ih = if (h.isNaN()) Float.NaN else max(0f, h - padY(s))
    var need = when (e.kind) {
      El.WORDS -> { val l = e.wrap(iw); e.lines = l; l.size * e.lineH }
      El.ICON -> if (ih.isNaN()) iw else ih
      El.PICTURE -> if (ih.isNaN()) Pics.size(e.src)?.let { iw * it.second / max(1f, it.first) } ?: 0f else ih
      else -> kids(e, iw, ih)
    } + padY(s)
    e.inH = need
    if (h.isNaN()) {
      val lim = limH(e, need, Float.NaN)
      if (abs(lim - need) > 0.01f && e.kind == El.BOX) { kids(e, iw, lim - padY(s)); need = lim } else need = lim
    }
    e.w = w; e.h = if (h.isNaN()) need else h
    for (k in e.kids) if (k.st.disp != Style.GONE && k.st.pos >= 2) laid(e, k)
  }

  /** On top of what it's in, by its distances from the edges. */
  private fun laid(e: El, k: El) {
    var on = e
    if (k.st.pos == 3) while (on.over != null) on = on.over!!
    val s = e.st
    val fixed = k.st.pos == 3
    val bx = if (fixed) 0f else s.bw[0]; val by = if (fixed) 0f else s.bw[1]
    val aw = if (fixed) Look.wide else e.w - s.bw[0] - s.bw[2]; val ah = if (fixed) Look.high else e.h - s.bw[1] - s.bw[3]
    val q = k.st
    val l = q.ins[0]?.of(aw); val t = q.ins[1]?.of(ah); val r = q.ins[2]?.of(aw); val b = q.ins[3]?.of(ah)
    var w = q.w?.of(aw) ?: Float.NaN
    if (w.isNaN()) w = if (l != null && r != null && q.w == null) aw - l - r - mx(q) else { val hh = heightOf(k, Float.NaN, ah); if (q.aspect > 0 && !hh.isNaN()) hh * q.aspect else min(wide(k), aw - (l ?: 0f) - (r ?: 0f)) }
    w = limW(k, w, aw)
    var h = heightOf(k, w, ah)
    if (h.isNaN() && t != null && b != null && q.h == null) h = ah - t - b - my(q)
    put(k, w, h)
    k.x = bx + if (l != null && (r == null || q.auto and 1 == 0)) l + q.m[0] else if (l != null && r != null) (aw - w) / 2 else if (r != null) aw - r - w - q.m[2] else if (e.rtl) aw - s.p[2] - w else s.p[0] + q.m[0]
    k.y = by + if (t != null) t + q.m[1] else if (b != null) ah - b - k.h - q.m[3] else s.p[1] + q.m[1]
    if (fixed) { k.fixX = k.x; k.fixY = k.y }
  }

  private fun kids(e: El, iw: Float, ih: Float): Float {
    val s = e.st
    val k = e.kids.filter { inFlow(it) }
    if (k.isEmpty()) return 0f
    val need = when { s.disp == Style.FLEX && !s.col -> row(e, k, iw, ih); s.disp == Style.FLEX -> column(e, k, iw, ih); s.disp == Style.GRID -> grid(e, k, iw, ih); else -> block(e, k, iw, ih) }
    val l = s.p[0] + s.bw[0]; val t = s.p[1] + s.bw[1]
    for (c in k) { if (e.rtl) c.x = iw - c.x - c.w; c.x += l; c.y += t }
    return need
  }

  private fun block(e: El, k: List<El>, iw: Float, ih: Float): Float {
    var y = 0f; var under = 0f
    for ((i, c) in k.withIndex()) {
      val q = c.st
      val a = q.w?.of(iw) ?: Float.NaN
      val fit = q.fits || c.kind >= El.ICON || (q.w?.fit == true)
      val w = limW(c, if (!a.isNaN()) a else if (q.aspect > 0 && q.h != null) q.h!!.of(ih) * q.aspect else if (fit) min(wide(c), iw) else iw - mx(q), iw)
      put(c, w, heightOf(c, w, ih))
      val over = q.m[1] + if (i > 0) e.st.spaceY else 0f
      y += if (i == 0) over else max(under, over).let { if (over < 0) under + over else it }
      c.y = y
      c.x = if (q.auto and 5 == 5) (iw - c.w) / 2 else if (q.auto and (if (e.rtl) 4 else 1) != 0) iw - c.w - q.m[2] else if (fit) at(e, iw, c.w) else if (e.rtl) q.m[2] else q.m[0]
      y += c.h; under = q.m[3]
    }
    return y + under
  }
  /** Where something as wide as its words goes in a line. (Before turning round for right to left.) */
  private fun at(e: El, iw: Float, w: Float) = when (e.align) { 1 -> (iw - w) / 2; 2 -> iw - w; 3 -> if (e.rtl) iw - w else 0f; 4 -> if (e.rtl) 0f else iw - w; else -> 0f }

  private fun row(e: El, all: List<El>, iw: Float, ih: Float): Float {
    val s = e.st
    val want = all.map { c -> val q = c.st; val b = (q.basis ?: q.w)?.of(iw) ?: Float.NaN; val hh = heightOf(c, Float.NaN, ih); limW(c, if (!b.isNaN()) max(b, padX(q)) else if (q.aspect > 0 && !hh.isNaN()) hh * q.aspect else if (q.aspect > 0 && q.h?.pct == true) 0f else wide(c), iw).let { v -> if (q.basis != null && !b.isNaN()) max(b, padX(q)) else v } }
    var top = 0f; var i = 0; var n = 0
    while (i < all.size) {
      var j = i; var sum = 0f
      while (j < all.size) { val v = max(want[j], if (s.wrap) 0f else 0f) + mx(all[j].st); if (s.wrap && j > i && sum + v + s.gapX > iw + 0.5f) break; sum += v + if (j > i) s.gapX else 0f; j++ }
      if (n++ > 0) top += s.gapY
      top += line(e, all.subList(i, j), want.subList(i, j), iw, if (s.wrap) Float.NaN else ih, top)
      i = j
    }
    return top
  }
  private fun line(e: El, k: List<El>, want: List<Float>, iw: Float, ih: Float, top: Float): Float {
    val s = e.st
    val w = share(k, want, iw - s.gapX * (k.size - 1) - k.sumOf { mx(it.st).toDouble() }.toFloat()) { c -> val f = floor(c); f to (c.st.maxW?.of(iw)?.takeIf { !it.isNaN() } ?: Float.MAX_VALUE) }
    var high = 0f; var up = 0f; var down = 0f
    for ((i, c) in k.withIndex()) {
      val a = if (c.st.self >= 0) c.st.self else s.items
      var h = heightOf(c, w[i], ih)
      if (h.isNaN() && a == 0 && !ih.isNaN() && c.st.auto and 10 == 0 && c.kind < El.ICON) h = limH(c, ih - my(c.st), ih)
      put(c, w[i], h)
      if (a == 4) { val b = line1(c) + c.st.m[1]; up = max(up, b); down = max(down, c.h + my(c.st) - b) }
      high = max(high, c.h + my(c.st))
    }
    high = max(high, up + down)
    val cross = if (ih.isNaN()) high else ih
    var free = iw - w.sum() - s.gapX * (k.size - 1) - k.sumOf { mx(it.st).toDouble() }.toFloat()
    val autos = k.sumOf { Integer.bitCount(it.st.auto and 5) }
    val per = if (autos > 0) max(0f, free) / autos else 0f
    if (autos > 0) free = 0f
    var x = when { s.justify == 1 -> free / 2; s.justify == 2 -> free; else -> 0f }
    val between = if (s.justify == 3 && k.size > 1) max(0f, free) / (k.size - 1) else 0f
    for ((i, c) in k.withIndex()) {
      val q = c.st
      val a = if (q.self >= 0) q.self else s.items
      if (a == 0 && ih.isNaN() && q.auto and 10 == 0 && heightOf(c, w[i], ih).isNaN() && c.kind < El.ICON) put(c, w[i], limH(c, cross - my(q), ih))
      val (before, after) = if (e.rtl) 2 to 0 else 0 to 2
      x += if (q.auto and (1 shl before) != 0) per else q.m[before]
      c.x = x
      x += c.w + (if (q.auto and (1 shl after) != 0) per else q.m[after]) + s.gapX + between
      c.y = top + when { q.auto and 10 == 10 -> (cross - c.h) / 2; q.auto and 2 != 0 -> cross - c.h - q.m[3]; a == 2 -> (cross - c.h - my(q)) / 2 + q.m[1]; a == 3 -> cross - c.h - q.m[3]; a == 4 -> up - line1(c); else -> q.m[1] }
    }
    return high
  }
  /** Shares out what's left (or what's missing), nobody below or above their limits. */
  private inline fun share(k: List<El>, want: List<Float>, room: Float, lim: (El) -> Pair<Float, Float>): FloatArray {
    val v = FloatArray(k.size) { want[it] }
    val l = k.map(lim)
    val done = BooleanArray(k.size)
    val more = want.sum() < room
    for (turn in k.indices) {
      var free = room; var parts = 0f
      for (i in k.indices) if (done[i]) free -= v[i] else { free -= want[i]; parts += if (more) k[i].st.grow else k[i].st.shrink * want[i] }
      if (parts <= 0f) { for (i in k.indices) if (!done[i]) v[i] = min(max(want[i], l[i].first), l[i].second); break }
      var off = 0f
      for (i in k.indices) if (!done[i]) { val g = if (more) k[i].st.grow else k[i].st.shrink * want[i]; val t = want[i] + free * g / parts; v[i] = min(max(t, l[i].first), max(l[i].first, l[i].second)); off += v[i] - t }
      if (abs(off) < 0.01f) break
      for (i in k.indices) if (!done[i]) { val g = if (more) k[i].st.grow else k[i].st.shrink * want[i]; val t = want[i] + free * g / parts; if ((off > 0 && v[i] > t) || (off < 0 && v[i] < t)) done[i] = true }
    }
    return v
  }
  /** Down to where its first words stand. */
  private fun line1(e: El): Float {
    if (e.kind == El.WORDS) return e.st.p[1] + e.st.bw[1] + stand(e)
    for (k in e.kids) if (inFlow(k)) return k.y + line1(k)
    return e.h
  }
  fun stand(e: El): Float { val m = e.pen.fontMetrics; val a = Math.round(-m.ascent / Look.px) * Look.px; val d = Math.round(m.descent / Look.px) * Look.px; return (e.lineH - a - d) / 2 + a }

  private fun column(e: El, k: List<El>, iw: Float, ih: Float): Float {
    val s = e.st
    val w = FloatArray(k.size)
    for ((i, c) in k.withIndex()) {
      val q = c.st; val a = if (q.self >= 0) q.self else s.items
      val v = q.w?.of(iw) ?: Float.NaN
      w[i] = limW(c, if (!v.isNaN()) v else if (q.aspect > 0 && q.h != null && !q.h!!.of(ih).isNaN()) q.h!!.of(ih) * q.aspect else if (a == 0 && q.auto and 5 == 0 && c.kind < El.ICON && !q.fits && q.w == null) iw - mx(q) else min(wide(c), iw - mx(q)), iw)
    }
    val gaps = s.gapY * (k.size - 1) + k.sumOf { my(it.st).toDouble() }.toFloat() + s.spaceY * (k.size - 1)
    val natural = FloatArray(k.size) { i -> val c = k[i]; val h = heightOf(c, w[i], ih); put(c, w[i], h); c.h }
    val high = if (ih.isNaN()) natural else share(k, k.indices.map { i -> if (k[i].st.basis != null) k[i].st.basis!!.of(ih).let { b -> if (b.isNaN()) natural[i] else max(b, padY(k[i].st)) } else natural[i] }, ih - gaps) { c -> val q = c.st; val i = k.indexOf(c); (q.minH?.of(ih)?.takeIf { !it.isNaN() } ?: if (q.clip) 0f else if (q.basis != null || q.h == null) natural[i] else min(natural[i], natural[i])) to (q.maxH?.of(ih)?.takeIf { !it.isNaN() } ?: Float.MAX_VALUE) }
    val sum = high.sum() + gaps
    var free = if (ih.isNaN()) 0f else ih - sum
    val autos = k.sumOf { Integer.bitCount(it.st.auto and 10) }
    val per = if (autos > 0) max(0f, free) / autos else 0f
    if (autos > 0) free = 0f
    var y = when { s.justify == 1 -> free / 2; s.justify == 2 -> free; else -> 0f }
    val between = if (s.justify == 3 && k.size > 1) max(0f, free) / (k.size - 1) else 0f
    for ((i, c) in k.withIndex()) {
      val q = c.st; val a = if (q.self >= 0) q.self else s.items
      if (abs(high[i] - natural[i]) > 0.01f || !ih.isNaN()) put(c, w[i], high[i])
      y += (if (q.auto and 2 != 0) per else q.m[1]) + if (i > 0) s.spaceY else 0f
      c.y = y
      y += c.h + (if (q.auto and 8 != 0) per else q.m[3]) + s.gapY + between
      c.x = when { q.auto and 5 == 5 -> (iw - c.w) / 2; q.auto and 1 != 0 && !e.rtl || q.auto and 4 != 0 && e.rtl -> iw - c.w; a == 2 -> (iw - c.w - mx(q)) / 2 + q.m[0]; a == 3 -> iw - c.w - q.m[2]; else -> if (e.rtl) q.m[2] else q.m[0] }
    }
    return sum
  }

  private fun grid(e: El, k: List<El>, iw: Float, ih: Float): Float {
    val s = e.st
    val cols = s.cols ?: if (s.colFlow) List(k.size) { Track(1f, fr = true) } else listOf(Track(1f, fr = true))
    val n = cols.size
    // Where each goes: the next free place.
    val taken = HashSet<Int>(); val atX = IntArray(k.size); val atY = IntArray(k.size); var cell = 0; var rows = 0
    for ((i, c) in k.withIndex()) {
      c.area?.let { (r0, c0, r1, c1) -> atX[i] = c0 - 1; atY[i] = r0 - 1; c.across = c1 - c0; c.down = r1 - r0; rows = max(rows, r1 - 1) }
      if (c.area != null) continue
      c.across = c.st.spanX; c.down = c.st.spanY
      while (true) { val x = cell % n; val y = cell / n; if (x + c.across <= n && (0 until c.down).all { b -> (0 until c.across).all { a -> (y + b) * n + x + a !in taken } }) break; cell++ }
      atX[i] = cell % n; atY[i] = cell / n
      for (b in 0 until c.down) for (a in 0 until c.across) taken.add((atY[i] + b) * n + atX[i] + a)
      rows = max(rows, atY[i] + c.down)
    }
    val wide = FloatArray(n) { x -> val t = cols[x]; if (t.auto) k.indices.filter { atX[it] == x && k[it].across == 1 }.maxOfOrNull { wide(k[it]) } ?: 0f else if (t.fr) 0f else t.v }
    val frs = cols.filter { it.fr }.sumOf { it.v.toDouble() }.toFloat()
    val left = iw - wide.sum() - s.gapX * (n - 1)
    for (x in 0 until n) if (cols[x].fr) wide[x] = max(0f, left) * cols[x].v / frs
    val x0 = FloatArray(n + 1); for (x in 0 until n) x0[x + 1] = x0[x] + wide[x] + s.gapX
    fun span(i: Int) = x0[atX[i] + k[i].across] - s.gapX - x0[atX[i]]
    val given = s.rows
    val high = FloatArray(rows)
    val full = given != null && !ih.isNaN() && given.all { it.fr }
    if (full) { val per = (ih - s.gapY * (given!!.size - 1)) / given.sumOf { it.v.toDouble() }.toFloat(); for (y in 0 until rows) high[y] = per * (given.getOrNull(y)?.v ?: 0f) }
    else {
      for ((i, c) in k.withIndex()) { put(c, itemW(c, span(i), s), heightOf(c, itemW(c, span(i), s), Float.NaN)); if (c.down == 1) high[atY[i]] = max(high[atY[i]], c.h + my(c.st)) }
      if (s.autoRowsFr || given?.all { it.fr } == true) high.fill(high.maxOrNull() ?: 0f)
      val rest = if (ih.isNaN()) 0f else ih - high.sum() - s.gapY * (rows - 1)
      if (rest > 0) for (y in 0 until rows) high[y] += rest / rows
      else if (rest < 0) {
        // Rows of things that may be smaller than what's in them ("min-h-0") give way.
        val soft = (0 until rows).filter { y -> k.indices.all { atY[it] != y || k[it].st.clip || k[it].st.minH?.of(ih) == 0f } }
        val sum = soft.sumOf { high[it].toDouble() }.toFloat()
        if (sum > 0) for (y in soft) high[y] = max(0f, high[y] + rest * high[y] / sum)
      }
    }
    val y0 = FloatArray(rows + 1); for (y in 0 until rows) y0[y + 1] = y0[y] + high[y] + s.gapY
    for ((i, c) in k.withIndex()) {
      val q = c.st; val a = if (q.self >= 0) q.self else s.items
      val w = itemW(c, span(i), s); val hh = y0[atY[i] + c.down] - s.gapY - y0[atY[i]]
      val own = heightOf(c, w, hh)
      put(c, w, if (!own.isNaN()) own else if (a == 0) limH(c, hh - my(q), hh) else Float.NaN)
      c.x = x0[atX[i]] + q.m[0]; c.y = y0[atY[i]] + when (a) { 2 -> (hh - c.h) / 2; 3 -> hh - c.h; else -> q.m[1] }
      if (q.auto and 5 == 5) c.x = x0[atX[i]] + (span(i) - c.w) / 2
    }
    return y0[rows] - s.gapY
  }
  private fun itemW(c: El, room: Float, s: Style): Float { val v = c.st.w?.of(room) ?: Float.NaN; return limW(c, if (!v.isNaN()) v else if (c.kind >= El.ICON || c.st.fits || c.st.w?.fit == true) min(wide(c), room) else room - mx(c.st), room) }
}
