package com.nyxel.yousufos.nest

import android.graphics.Canvas
import android.graphics.RenderNode
import android.os.Build
import android.os.SystemClock
import kotlin.math.max

/**
 * The news along the bottom of the home screen: all headlines in one line without
 * end. It's painted once and then only moved, inside a frame of its own, so that
 * each step draws nothing anew but the strip itself.
 */
class Roll {
  private var all: List<Pair<String, String>> = emptyList()
  private var w = 0f; private var h = 0f; private var wide = 0f; private var since = 0L; private var look = -1
  private var stale = true
  private fun part(n: String, clip: Boolean): Any? = if (Build.VERSION.SDK_INT >= 29) RenderNode(n).apply { clipToBounds = clip } else null
  /** The frame, and the line that goes by in it. */
  val node = part("news", true); private val line = part("headlines", false)
  fun say(l: List<Pair<String, String>>) { if (l != all) { all = l; stale = true; since = 0 } }
  fun at(w: Float, h: Float) { if (w != this.w || h != this.h || look != Look.turn) { this.w = w; this.h = h; look = Look.turn; stale = true } }

  private fun pen(k: Int) = when (k) { 0 -> Pens.get("ui", 600, 1.15f * Look.rem, 0f, false); 1 -> Pens.get("ui", 400, 1.2f * Look.rem, 0f, false); else -> Pens.get("ui", 500, 1.2f * Look.rem, 0f, false) }
  /** One headline, its right side at [x]; how wide it is. Arabic goes from the right, so the source stands there. */
  private fun words(c: Canvas, n: Pair<String, String>, x: Float): Float {
    val a = pen(0); val b = pen(1); val t = pen(2); val y = h / 2 - (t.ascent() + t.descent()) / 2; val gap = 0.8f * Look.rem
    var at = x - a.measureText(n.first)
    fun put(s: String, p: android.text.TextPaint, col: Int) { p.color = col; p.isUnderlineText = false; p.clearShadowLayer(); c.drawText(s, at, y, p) }
    put(n.first, a, Look.accent); at -= gap + b.measureText("|"); put("|", b, Look.faint); at -= gap + t.measureText(n.second); put(n.second, t, Look.ink)
    return x - at
  }
  /** All of them, and once more behind (as often as it takes to fill the strip): when the first have gone by, it starts again without anyone seeing it. */
  private fun paint(c: Canvas) {
    val gap = 2.2f * Look.rem; val dot = 0.45f * Look.rem; var x = w - 1.6f * Look.rem; val x0 = x; val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = Look.fade(Look.accent, 0.7f) }
    var k = 0
    while (k == 0 || x > -wide) { for (n in all) { x -= words(c, n, x) + gap + dot; c.save(); c.rotate(45f, x + dot / 2, h / 2); c.drawRect(x, h / 2 - dot / 2, x + dot, h / 2 + dot / 2, p); c.restore(); x -= gap }; if (k++ == 0) wide = max(1f, x0 - x) }
  }
  private fun far(now: Long): Float { if (since == 0L) since = now; return (max(0L, now - since) / 1000f * wide / max(MIN, all.sumOf { it.second.length } * PER)) % max(1f, wide) }
  /** Where it can't be moved by itself (or for a picture of the page): as it is. */
  fun still(c: Canvas) { if (all.isEmpty()) return; c.save(); c.clipRect(0f, 0f, w, h); if (wide > 0 && since > 0) c.translate(far(SystemClock.uptimeMillis()), 0f); paint(c); c.restore() }
  /** To where it is at [now]. */
  fun step(now: Long) {
    if (Build.VERSION.SDK_INT < 29 || all.isEmpty() || w <= 0) return
    val n = node as RenderNode; val l = line as RenderNode
    if (stale || !n.hasDisplayList() || !l.hasDisplayList()) {
      stale = false; for (x in listOf(l, n)) x.setPosition(0, 0, max(1, w.toInt()), max(1, h.toInt()))
      var c = l.beginRecording(); try { paint(c) } finally { l.endRecording() }
      c = n.beginRecording(); try { c.drawRenderNode(l) } finally { n.endRecording() }
    }
    l.setTranslationX(far(now))
  }
  private companion object { /** Seconds for all of them at least, and for each letter: as in the web version. */ const val MIN = 60f; const val PER = 0.16f }
}
