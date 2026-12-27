package com.nyxel.yousufos.nest

import android.graphics.Color

/** A length: a number of pixels, a share of what it's in, or the size of what's inside. */
class Len(val v: Float, val pct: Boolean = false, val fit: Boolean = false, val more: Float = 0f) {
  fun of(whole: Float) = if (fit || (pct && whole.isNaN())) Float.NaN else if (pct) v * whole + more else v
}
/** A colour, or the colour of the words around it. */
class Tint(val argb: Int, val same: Boolean = false, val a: Float = 1f) {
  fun on(words: Int) = if (same) (words and 0xffffff) or (((words ushr 24) * a).toInt() shl 24) else argb
}
class Shade(val x: Float, val y: Float, val blur: Float, val spread: Float, val c: Int)
/** One column or row: fixed, a share of what's left ("fr"), or as large as what's in it. */
class Track(val v: Float, val fr: Boolean = false, val auto: Boolean = false)

/** How something looks and where it goes: read from the same names the web version of a page used. */
class Style : Cloneable {
  var disp = BLOCK; var fits = false
  var col = false; var wrap = false; var justify = 0; var items = 0; var self = -1
  var gapX = 0f; var gapY = 0f; var grow = 0f; var shrink = 1f; var basis: Len? = null
  var p = FloatArray(4); var m = FloatArray(4); var auto = 0
  var spaceY = 0f
  var w: Len? = null; var h: Len? = null; var minW: Len? = null; var minH: Len? = null; var maxW: Len? = null; var maxH: Len? = null
  var aspect = 0f
  var pos = 0; var ins = arrayOfNulls<Len>(4)
  var cols: List<Track>? = null; var rows: List<Track>? = null; var colFlow = false; var spanX = 1; var spanY = 1; var autoRowsFr = false
  var bg: Tint? = null; var toward = 0; var stops = arrayOfNulls<Tint>(3); var grad: Grad? = null
  var color: Tint? = null; var size = 0f; var weight = 0; var lead = 0f; var leadPx = 0f; var track = Float.NaN; var align = -1
  var upper = -1; var tab = false; var trunc = false; var clamp = 0; var oneLine = false; var face = ""; var under = false
  var round = FloatArray(4); var pill = false; var bw = FloatArray(4); var bc: Tint? = null
  var ring = 0f; var ringC: Tint? = null; var ringIn = false; var shades: List<Shade> = emptyList()
  var opacity = 1f; var clip = false; var sx = false; var sy = false; var z = 0; var scale = 1f; var tx: Len? = null; var ty: Len? = null; var turn = 0f
  var cover = false; var glass = false; var fill: Tint? = null
  public override fun clone(): Style = (super.clone() as Style).also { it.p = p.clone(); it.m = m.clone(); it.ins = ins.clone(); it.stops = stops.clone(); it.round = round.clone(); it.bw = bw.clone() }

  companion object {
    const val BLOCK = 0; const val FLEX = 1; const val GRID = 2; const val GONE = 3
    private val known = HashMap<String, Style>()
    fun forget() = known.clear()
    /** [on]: it has the highlight. [near]: the button it's in has it. */
    fun of(names: String, on: Boolean, near: Boolean): Style = known.getOrPut(if (on) "1$names" else if (near) "2$names" else names) { read(names, on, near) }

    private fun read(names: String, on: Boolean, near: Boolean): Style {
      val s = Style()
      val late = ArrayList<String>()
      for (n in names.split(' ', '\n')) {
        if (n.isEmpty()) continue
        var x = n; var ok = true; var after = false
        while (true) {
          val i = x.indexOf(':'); val b = x.indexOf('[')
          if (i < 0 || (b in 0 until i)) break
          when (x.substring(0, i)) {
            "focus" -> { ok = ok && on; after = true }
            "group-focus" -> { ok = ok && (near || on); after = true }
            "rtl" -> { ok = ok && Look.rtl; after = true }
            else -> ok = false
          }
          x = x.substring(i + 1)
        }
        if (ok) if (after) late.add(x) else one(s, x)
      }
      if (on && names.contains("focus-row")) { s.bg = Tint(Look.ink); s.color = Tint(Look.canvas); if (!Look.calm) { s.scale = 1.015f; s.shades = listOf(Shade(0f, Look.rem, 2.5f * Look.rem, 0f, 0x59000000)) } }
      if (on && names.contains("ring-out")) s.shades = listOf(Shade(0f, 0f, 0f, 0.55f * Look.rem, Look.ink), Shade(0f, 0f, 0f, 0.3f * Look.rem, Look.canvas))
      if (near && names.contains("dim-on-focus")) s.color = Tint(Look.fade(Look.canvas, 0.7f))
      if (near && names.contains("accent-on-focus")) s.color = Tint(Look.mix(Look.canvas, Look.accent, 0.6f))
      for (x in late) one(s, x)
      return s
    }

    private val r get() = Look.rem
    private fun num(t: String): Float = when {
      t.endsWith("rem") -> t.dropLast(3).toFloat() * r
      t.endsWith("px") -> t.dropLast(2).toFloat() * Look.px
      t.endsWith("vh") -> t.dropLast(2).toFloat() / 100 * Look.high
      t.endsWith("vw") -> t.dropLast(2).toFloat() / 100 * Look.wide
      else -> t.toFloatOrNull()?.times(r / 4) ?: 0f
    }
    /** "[1.2rem]", "4", "1/2", "full", "px" … */
    private fun len(t: String): Len = when {
      t == "full" -> Len(1f, true)
      t == "fit" || t == "max" || t == "auto" || t == "min" -> Len(0f, fit = true)
      t == "px" -> Len(Look.px)
      t == "screen" -> Len(Look.high)
      t == "none" -> Len(1e7f)
      t.startsWith("[") -> t.substring(1, t.length - 1).let { if (it.startsWith("calc(")) calc(it.substring(5, it.length - 1)) else if (it.endsWith("%")) Len(it.dropLast(1).toFloat() / 100, true) else Len(num(it)) }
      t.contains('/') -> t.split('/').let { Len(it[0].toFloat() / it[1].toFloat(), true) }
      else -> Len(num(t))
    }
    /** "100%-7rem" */
    private fun calc(t: String): Len { val i = t.indexOfAny(charArrayOf('-', '+'), 1); val a = t.substring(0, i); val b = num(t.substring(i + 1).trim()) * if (t[i] == '-') -1 else 1; return if (a.endsWith("%")) Len(a.dropLast(1).toFloat() / 100, true, more = b) else Len(num(a) + b) }
    private fun px(t: String, minus: Boolean) = len(t).v * if (minus) -1 else 1
    fun tint(t: String): Tint? {
      val i = t.lastIndexOf('/').takeIf { it > 0 && !(t.startsWith("[") && t.endsWith("]")) } ?: t.length
      val a = if (i < t.length) t.substring(i + 1).let { if (it.startsWith("[")) it.substring(1, it.length - 1).toFloat() else it.toFloat() / 100 } else 1f
      val c = when (val n = t.substring(0, i)) {
        "white" -> Color.WHITE; "black" -> Color.BLACK; "transparent" -> 0; "ink" -> Look.ink; "ink-dim" -> Look.dim; "ink-faint" -> Look.faint; "accent" -> Look.accent; "on-accent" -> Look.onAccent
        "canvas" -> Look.canvas; "panel" -> Look.panel; "panel-strong" -> Look.strong; "line" -> Look.line; "current" -> return Tint(0, true, a)
        else -> if (n.startsWith("[")) Look.css(n.substring(1, n.length - 1)) ?: return null else PALETTE[n] ?: return null
      }
      return Tint(if (a == 1f) c else Look.fade(c, a))
    }
    private val PALETTE = mapOf("red-300" to 0xffffa2a2.toInt(), "red-400" to 0xffff6467.toInt(), "red-500" to 0xfffb2c36.toInt(), "red-600" to 0xffe7000b.toInt(), "amber-200" to 0xfffee685.toInt(), "amber-300" to 0xffffd230.toInt(), "amber-400" to 0xffffb900.toInt(), "amber-500" to 0xfffe9a00.toInt(),
      "emerald-300" to 0xff5ee9b5.toInt(), "emerald-400" to 0xff00d492.toInt(), "emerald-500" to 0xff00bc7d.toInt(), "green-400" to 0xff05df72.toInt(), "green-500" to 0xff00c950.toInt(), "sky-300" to 0xff74d4ff.toInt(), "sky-400" to 0xff00bcff.toInt(), "blue-400" to 0xff51a2ff.toInt(), "rose-400" to 0xffff637e.toInt(), "yellow-300" to 0xffffdf20.toInt(), "yellow-400" to 0xfffdc700.toInt())
    private fun tracks(t: String): List<Track> = if (t.startsWith("[")) t.substring(1, t.length - 1).split('_').map { x -> when { x.endsWith("fr") -> Track(x.dropLast(2).toFloat(), fr = true); x.startsWith("minmax") -> Track(1f, fr = true); x == "auto" || x.startsWith("max") -> Track(0f, auto = true); else -> Track(num(x)) } } else List(t.toInt()) { Track(1f, fr = true) }
    private fun shade(t: String) = t.substring(1, t.length - 1).split(Regex("_(?=[\\d-])|_(?=rgb|#)")).let { q -> Shade(num0(q[0]), num0(q[1]), num0(q.getOrElse(2) { "0" }), if (q.size > 4) num0(q[3]) else 0f, Look.css(q.last().replace('_', ' ')) ?: 0x66000000) }
    private fun num0(t: String) = if (t == "0") 0f else num(t)

    private fun one(s: Style, n0: String) {
      val minus = n0[0] == '-'
      val n = if (minus) n0.substring(1) else n0
      when (n) {
        "flex" -> { s.disp = FLEX; return }; "grid" -> { s.disp = GRID; return }; "hidden" -> { s.disp = GONE; return }; "block" -> { s.disp = BLOCK; s.fits = false; return }
        "inline-block", "inline" -> { s.fits = true; return }; "inline-flex" -> { s.disp = FLEX; s.fits = true; return }
        "flex-col" -> { s.col = true; return }; "flex-row" -> { s.col = false; return }; "flex-wrap" -> { s.wrap = true; return }
        "grow" -> { s.grow = 1f; return }; "shrink-0" -> { s.shrink = 0f; return }; "flex-1" -> { s.grow = 1f; s.shrink = 1f; s.basis = Len(0f); return }; "flex-none" -> { s.grow = 0f; s.shrink = 0f; return }
        "relative" -> { s.pos = 1; return }; "absolute" -> { s.pos = 2; return }; "fixed" -> { s.pos = 3; return }
        "truncate" -> { s.trunc = true; s.oneLine = true; if (s.minW == null) s.minW = Len(0f); return }; "whitespace-nowrap" -> { s.oneLine = true; return }
        "uppercase" -> { s.upper = 1; return }; "normal-case" -> { s.upper = 0; return }; "tabular" -> { s.tab = true; return }; "underline" -> { s.under = true; return }
        "overflow-hidden" -> { s.clip = true; return }; "overflow-y-auto" -> { s.clip = true; s.sy = true; return }; "overflow-x-auto" -> { s.clip = true; s.sx = true; return }
        "glass" -> { s.bg = Tint(Look.panel); s.bw.fill(Look.px); s.bc = Tint(Look.line); s.glass = true; return }; "glass-strong" -> { s.bg = Tint(Look.strong); s.bw.fill(Look.px); s.bc = Tint(Look.line); s.glass = true; return }
        "arabic" -> { s.face = "ui"; return }; "quran" -> { s.face = "quran"; return }; "mushaf" -> { s.face = "mushaf"; return }
        "aspect-video" -> { s.aspect = 16f / 9; return }; "aspect-square" -> { s.aspect = 1f; return }
        "object-cover" -> { s.cover = true; return }; "object-contain" -> { s.cover = false; return }
        "border" -> { s.bw.fill(Look.px); return }; "border-b" -> { s.bw[3] = Look.px; return }; "border-t" -> { s.bw[1] = Look.px; return }
        "border-x-0" -> { s.bw[0] = 0f; s.bw[2] = 0f; return }; "border-b-0" -> { s.bw[3] = 0f; return }
        "rounded-full" -> { s.pill = true; return }
        "grid-flow-col" -> { s.colFlow = true; return }; "auto-rows-fr" -> { s.autoRowsFr = true; return }
        "shadow-2xl" -> { s.shades = listOf(Shade(0f, 25 * Look.px, 50 * Look.px, -12 * Look.px, 0x40000000)); return }
        "shadow-xl" -> { s.shades = listOf(Shade(0f, 20 * Look.px, 25 * Look.px, -5 * Look.px, 0x1a000000), Shade(0f, 8 * Look.px, 10 * Look.px, -6 * Look.px, 0x1a000000)); return }
        "shadow-lg" -> { s.shades = listOf(Shade(0f, 10 * Look.px, 15 * Look.px, -3 * Look.px, 0x1a000000), Shade(0f, 4 * Look.px, 6 * Look.px, -4 * Look.px, 0x1a000000)); return }
        "ring-inset" -> { s.ringIn = true; return }
      }
      val i = n.indexOf('-')
      if (i < 0) return
      val k = n.substring(0, i); val v = n.substring(i + 1)
      when (k) {
        "p" -> s.p.fill(px(v, false)); "px" -> { s.p[0] = px(v, false); s.p[2] = s.p[0] }; "py" -> { s.p[1] = px(v, false); s.p[3] = s.p[1] }
        "pt" -> s.p[1] = px(v, false); "pb" -> s.p[3] = px(v, false); "ps" -> s.p[start] = px(v, false); "pe" -> s.p[end] = px(v, false); "pl" -> s.p[0] = px(v, false); "pr" -> s.p[2] = px(v, false)
        "m" -> s.m.fill(px(v, minus))
        "mx" -> if (v == "auto") s.auto = s.auto or 5 else { s.m[0] = px(v, minus); s.m[2] = s.m[0] }
        "my" -> if (v == "auto") s.auto = s.auto or 10 else { s.m[1] = px(v, minus); s.m[3] = s.m[1] }
        "mt" -> side(s, 1, v, minus); "mb" -> side(s, 3, v, minus); "ms" -> side(s, start, v, minus); "me" -> side(s, end, v, minus); "ml" -> side(s, 0, v, minus); "mr" -> side(s, 2, v, minus)
        "gap" -> when { v.startsWith("x-") -> s.gapX = px(v.substring(2), false); v.startsWith("y-") -> s.gapY = px(v.substring(2), false); else -> { s.gapX = px(v, false); s.gapY = s.gapX } }
        "space" -> if (v.startsWith("y-")) s.spaceY = px(v.substring(2), false)
        "w" -> s.w = len(v); "h" -> s.h = len(v)
        "min" -> if (v[0] == 'w') s.minW = len(v.substring(2)) else s.minH = len(v.substring(2))
        "max" -> if (v[0] == 'w') s.maxW = len(v.substring(2)) else s.maxH = len(v.substring(2))
        "aspect" -> s.aspect = v.trim('[', ']').split('/').let { it[0].toFloat() / it[1].toFloat() }
        "flex" -> { s.grow = v.trim('[', ']').toFloat(); s.shrink = 1f; s.basis = Len(0f) }
        "basis" -> s.basis = len(v)
        "items" -> s.items = when (v) { "start" -> 1; "center" -> 2; "end" -> 3; "baseline" -> 4; else -> 0 }
        "self" -> s.self = when (v) { "start" -> 1; "center" -> 2; "end" -> 3; else -> 0 }
        "justify" -> s.justify = when (v) { "center" -> 1; "end" -> 2; "between" -> 3; else -> 0 }
        "grid" -> if (v.startsWith("cols-")) s.cols = tracks(v.substring(5)) else if (v.startsWith("rows-")) s.rows = tracks(v.substring(5))
        "col" -> if (v.startsWith("span-")) s.spanX = v.substring(5).toInt()
        "row" -> if (v.startsWith("span-")) s.spanY = v.substring(5).toInt()
        "inset" -> { val l = len(v.removePrefix("x-").removePrefix("y-")).let { if (minus) Len(-it.v, it.pct) else it }; if (!v.startsWith("y-")) { s.ins[0] = l; s.ins[2] = l }; if (!v.startsWith("x-")) { s.ins[1] = l; s.ins[3] = l } }
        "left", "top", "right", "bottom", "start", "end" -> s.ins[when (k) { "left" -> 0; "top" -> 1; "right" -> 2; "bottom" -> 3; "start" -> start; else -> end }] = len(v).let { if (minus) Len(-it.v, it.pct) else it }
        "z" -> s.z = v.trim('[', ']').toInt() * if (minus) -1 else 1
        "bg" -> if (v.startsWith("gradient-to-")) s.toward = when (v.substring(12)) { "t" -> 1; "r" -> 2; "b" -> 3; else -> 4 } else if (v.startsWith("[linear") || v.startsWith("[radial")) s.grad = Look.gradient(v.substring(1, v.length - 1).replace('_', ' ')) else tint(v)?.let { s.bg = it }
        "from" -> s.stops[0] = tint(v); "via" -> s.stops[1] = tint(v); "to" -> s.stops[2] = tint(v)
        "text" -> when (v) {
          "start" -> s.align = 0; "center" -> s.align = 1; "end" -> s.align = 2; "left" -> s.align = 3; "right" -> s.align = 4
          else -> if (v.startsWith("[") && v[1].let { it.isDigit() || it == '.' }) s.size = num(v.substring(1, v.length - 1)) else tint(v)?.let { s.color = it }
        }
        "font" -> WEIGHTS[v]?.let { s.weight = it }
        "leading" -> when (v) { "none" -> s.lead = 1f; "tight" -> s.lead = 1.25f; "snug" -> s.lead = 1.375f; "normal" -> s.lead = 1.5f; "relaxed" -> s.lead = 1.625f; else -> v.trim('[', ']').let { if (it.endsWith("rem")) s.leadPx = num(it) else s.lead = it.toFloat() } }
        "tracking" -> s.track = when (v) { "tight" -> -0.025f; "tighter" -> -0.05f; "wide" -> 0.025f; "wider" -> 0.05f; "widest" -> 0.1f; "normal" -> 0f; else -> v.trim('[', ']').removeSuffix("em").toFloat() }
        "line" -> if (v.startsWith("clamp-")) { s.clamp = v.substring(6).toInt() }
        "rounded" -> { val (side, t) = if (v.length > 2 && v[1] == '-') v[0] to v.substring(2) else 'a' to v; val q = when (t) { "lg" -> 0.5f * r; "xl" -> 0.75f * r; "2xl" -> r; "none" -> 0f; else -> len(t).v }; when (side) { 't' -> { s.round[0] = q; s.round[1] = q }; 'b' -> { s.round[2] = q; s.round[3] = q }; else -> s.round.fill(q) } }
        "border" -> if (v.startsWith("[") || v[0].isDigit()) s.bw.fill(if (v[0].isDigit()) v.toFloat() * Look.px else len(v).v) else tint(v)?.let { s.bc = it }
        "ring" -> if (v.startsWith("[") && !v.startsWith("[#")) s.ring = len(v).v else if (v[0].isDigit()) s.ring = v.toFloat() * Look.px else tint(v)?.let { s.ringC = it }
        "shadow" -> if (v == "none") s.shades = emptyList() else if (v.startsWith("[")) s.shades = listOf(shade(v))
        "opacity" -> s.opacity = v.trim('[', ']').toFloat().let { if (v.startsWith("[")) it else it / 100 }
        "scale" -> s.scale = v.trim('[', ']').toFloat().let { if (v.startsWith("[")) it else it / 100 }
        "translate" -> len(v.substring(2)).let { val l = if (minus) Len(-it.v, it.pct) else it; if (v[0] == 'x') s.tx = l else s.ty = l }
        "rotate" -> s.turn = v.trim('[', ']').removeSuffix("deg").toFloat() * if (minus) -1 else 1
        "fill" -> s.fill = tint(v)
      }
    }
    private val start get() = if (Look.rtl) 2 else 0
    private val end get() = if (Look.rtl) 0 else 2
    private fun side(s: Style, i: Int, v: String, minus: Boolean) { if (v == "auto") s.auto = s.auto or (1 shl i) else s.m[i] = px(v, minus) }
    private val WEIGHTS = mapOf("thin" to 100, "extralight" to 200, "light" to 300, "normal" to 400, "medium" to 500, "semibold" to 600, "bold" to 700, "extrabold" to 800, "black" to 900)
  }
}
