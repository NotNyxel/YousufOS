package com.nyxel.yousufos.nest

import android.graphics.Color
import kotlin.math.max
import kotlin.math.min

/** Colours along a line: [angle] as in CSS (180: downwards). */
class Grad(val angle: Float, val colors: IntArray, val at: FloatArray, val radial: Boolean = false, val oval: Boolean = false)

/** The theme and the size of the screen: what the names in Style mean right now. */
object Look {
  var wide = 1920f; var high = 1080f
  /** 1rem, and one of the page's own pixels. */
  var rem = 16f; var px = 2f
  var rtl = false; var light = false
  /** "Performance" in Settings: rows don't grow, and have no shadow. */
  var calm = false
  private var last = ""; private var had = ""
  /** Changes with everything that decides how things look: what was worked out before no longer holds then. */
  var turn = 0; private set
  /** The games have to fit on one screen: a very big interface is held back a little there. */
  var most = 1000.0
  var canvas = 0; var ink = 0; var dim = 0; var faint = 0; var accent = 0; var onAccent = 0; var panel = 0; var strong = 0; var line = 0
  var glow = 0; var heroShade = 0; var wallDim = 0f; var wallTint: Grad? = null; var scrimTop = 0; var scrimBottom = 0
  var ui = "ui"; var quran = "amiri"

  private val LOOKS = listOf("effects", "uiScale", "theme", "panelOpacity", "wallDim", "accent", "customAccent", "uiFont", "arabicFont")
  fun fade(c: Int, a: Float) = (c and 0xffffff) or (((c ushr 24) * a).toInt().coerceIn(0, 255) shl 24)
  private fun rgb(t: String, a: Float = 1f) = t.trim().split(' ').map { it.toInt() }.let { Color.argb((a * 255 + 0.5f).toInt(), it[0], it[1], it[2]) }

  fun set(o: Store, w: Float, h: Float, dpr: Float) {
    val now = "${System.identityHashCode(o)} ${o.version} $w $h $dpr $most"; if (now == last) return
    last = now
    // (The settings change with every channel watched, too: that's no reason to read all the names anew.)
    val how = "${System.identityHashCode(o)} $w $h $dpr ${min(most, o.num("uiScale", 100.0))} ${o.words.lang} ${LOOKS.joinToString { o.str(it) + o.num(it, -1.0) }}"; if (how == had) return
    had = how; turn++
    wide = w; high = h; px = dpr
    calm = o.str("effects") == "performance"
    rem = w / 120 * min(most, o.num("uiScale", 100.0)).toFloat() / 100
    rtl = o.words.rtl
    val t = o.data("themes").let { it.optJSONObject(if (o.str("theme") == "amoled") "onyx" else o.str("theme")) ?: it.getJSONObject("dark") }
    light = t.getString("scheme") == "light"
    canvas = css(t.getString("canvas"))!!
    val i = t.getString("ink"); val p = t.getString("panel")
    ink = rgb(i); dim = rgb(i, 0.72f); faint = rgb(i, 0.45f)
    val a = (o.num("panelOpacity", 46.0).toFloat() / 100).coerceIn(0.05f, 1f)
    // (Without blur behind them they're less see-through.)
    panel = rgb(p, if (calm) min(1f, a + 0.3f) else a); strong = rgb(p, min(1f, a + if (calm) 0.45f else 0.32f))
    line = if (light) 0x1a000000 else 0x1fffffff
    glow = if (light) 0x8cffffff.toInt() else 0x61000000
    heroShade = if (light) 0x80ffffff.toInt() else 0x73000000
    scrimTop = if (light) 0x26ffffff else 0x59000000
    scrimBottom = if (light) 0xc7ffffff.toInt() else 0xd1000000.toInt()
    wallDim = min(0.9f, o.num("wallDim", 0.0).toFloat() / 100 + t.optDouble("dim", 0.0).toFloat())
    wallTint = t.optString("tint").takeIf { it.isNotEmpty() }?.let { gradient(it) }
    accent = css(when (val q = o.str("accent")) { "theme" -> t.getString("accent"); "custom" -> o.str("customAccent"); else -> o.data("accents").optString(q).ifEmpty { "#d9b45a" } }) ?: 0xffd9b45a.toInt()
    onAccent = if ((0.2126 * Color.red(accent) + 0.7152 * Color.green(accent) + 0.0722 * Color.blue(accent)) / 255 > 0.55) 0xff14110a.toInt() else Color.WHITE
    ui = o.str("uiFont").let { if (it == "manrope" || it.isEmpty()) "ui" else it }
    quran = o.str("arabicFont").ifEmpty { "amiri" }
    Style.forget()
  }

  /** "#fff", "rgb(0 0 0 / 0.5)", "rgba(0,0,0,.5)" */
  fun css(t0: String): Int? {
    val t = t0.trim()
    if (t.startsWith("#")) {
      val h = t.substring(1)
      return try { when (h.length) { 3 -> Color.rgb(h[0].digitToInt(16) * 17, h[1].digitToInt(16) * 17, h[2].digitToInt(16) * 17); 6 -> 0xff000000.toInt() or h.toInt(16); 8 -> (h.substring(6).toInt(16) shl 24) or h.substring(0, 6).toInt(16); else -> null } } catch (_: Exception) { null }
    }
    when (t) { "white" -> return Color.WHITE; "black" -> return Color.BLACK; "transparent" -> return 0 }
    if (t.startsWith("var(--")) return when (t.substring(6, t.length - 1)) { "canvas" -> canvas; "ink" -> ink; "ink-dim" -> dim; "ink-faint" -> faint; "accent" -> accent; "panel" -> panel; "panel-strong" -> strong; "line" -> line; "hero-glow" -> glow; "hero-shadow" -> heroShade; else -> null }
    if (!t.startsWith("rgb")) return null
    val n = t.substring(t.indexOf('(') + 1, t.lastIndexOf(')')).split(' ', ',', '/', '_').filter { it.isNotBlank() }.map { if (it.endsWith("%")) it.dropLast(1).toFloat() / 100 else it.toFloat() }
    return Color.argb(((n.getOrElse(3) { 1f }) * 255 + 0.5f).toInt(), n[0].toInt(), n[1].toInt(), n[2].toInt())
  }
  /** "linear-gradient(160deg, #123 0%, rgb(…) 60%)" */
  fun gradient(t: String): Grad? {
    val radial = t.startsWith("radial")
    val inside = t.substring(t.indexOf('(') + 1, t.lastIndexOf(')'))
    val parts = ArrayList<String>(); var deep = 0; var from = 0
    for ((i, c) in inside.withIndex()) { if (c == '(') deep++; if (c == ')') deep--; if (c == ',' && deep == 0) { parts.add(inside.substring(from, i).trim()); from = i + 1 } }
    parts.add(inside.substring(from).trim())
    var angle = 180f
    val f = parts[0]
    if (f.endsWith("deg")) angle = f.dropLast(3).toFloat() else if (f.startsWith("to ")) angle = when (f.substring(3)) { "top" -> 0f; "right" -> 90f; "bottom" -> 180f; "left" -> 270f; "bottom right" -> 135f; else -> 225f }
    val list = if (f.endsWith("deg") || f.startsWith("to ") || (radial && css(f.substringBeforeLast(' ')) == null && css(f) == null)) parts.drop(1) else parts
    val c = IntArray(list.size); val at = FloatArray(list.size)
    for ((i, x) in list.withIndex()) {
      val e = if (x.endsWith("%")) x.lastIndexOf(' ') else -1
      c[i] = css(if (e > 0) x.substring(0, e) else x) ?: return null
      at[i] = if (e > 0) x.substring(e + 1).dropLast(1).toFloat() / 100 else if (list.size == 1) 0f else i / (list.size - 1f)
    }
    return if (c.size < 2) null else Grad(angle, c, at, radial)
  }
  fun mix(a: Int, b: Int, k: Float): Int {
    fun q(x: Int, y: Int) = (x + (y - x) * k + 0.5f).toInt()
    return Color.argb(q(a ushr 24, b ushr 24), q(Color.red(a), Color.red(b)), q(Color.green(a), Color.green(b)), q(Color.blue(a), Color.blue(b)))
  }
  fun clamp(v: Float, lo: Float, hi: Float) = max(lo, min(v, hi))
}
