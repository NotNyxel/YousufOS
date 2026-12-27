package com.nyxel.yousufos.nest

import android.graphics.Canvas
import android.graphics.RenderNode
import android.os.Build
import android.os.SystemClock
import android.view.animation.PathInterpolator
import kotlin.math.max
import kotlin.math.min

/**
 * The news along the bottom of the home screen. It's painted once per headline (or
 * once for all of them) and then only moved, so that nothing else has to be drawn
 * again for it: one after the other where the graphics are weak, a long one gliding
 * along until its end was seen; else all of them in a line without end.
 */
class Roll {
  private var all: List<Pair<String, String>> = emptyList(); private var endless = false; private var i = 0
  private var w = 0f; private var h = 0f; private var wide = 0f; private var since = 0L; private var look = -1
  private var stale = true
  val node: Any? = if (Build.VERSION.SDK_INT >= 29) RenderNode("news").apply { clipToBounds = false } else null
  private val ease = PathInterpolator(0.2f, 0.8f, 0.2f, 1f)
  fun say(l: List<Pair<String, String>>, on: Boolean) { if (l == all && on == endless) return; val same = !on && !endless && all.getOrNull(i % max(1, all.size)) == l.getOrNull(i % max(1, l.size)); all = l; endless = on; if (!same) { stale = true; since = 0 } }
  fun at(w: Float, h: Float) { if (w != this.w || h != this.h || look != Look.turn) { this.w = w; this.h = h; look = Look.turn; stale = true } }
  fun next() { if (endless || all.size < 2) return; i = (i + 1) % all.size; stale = true; since = 0 }
  /** How long this one stays: long enough to read it, and to get to its end. */
  fun lasts(): Long = if (endless || all.isEmpty()) 5000 else (min(12000, 5000 + all[i % all.size].second.length * 70) + if (far > 0) (far / speed).toLong() * 1000 + 1500 else 0).toLong()
  private val pad get() = 1.6f * Look.rem
  private val speed get() = 90f * Look.px
  private val far get() = if (endless || w <= 0) 0f else max(0f, wide + 2 * pad - w)

  private fun pen(k: Int) = when (k) { 0 -> Pens.get("ui", 600, 1.15f * Look.rem, 0f, false); 1 -> Pens.get("ui", 400, 1.2f * Look.rem, 0f, false); else -> Pens.get("ui", 500, 1.2f * Look.rem, 0f, false) }
  /** One headline, its right side at [x]; how wide it is. Arabic goes from the right, so the source stands there. */
  private fun words(c: Canvas?, n: Pair<String, String>, x: Float): Float {
    val a = pen(0); val b = pen(1); val t = pen(2); val y = h / 2 - (t.ascent() + t.descent()) / 2; val gap = 0.8f * Look.rem
    val wa = a.measureText(n.first); var at = x - wa
    fun put(s: String, p: android.text.TextPaint, col: Int) { p.color = col; p.isUnderlineText = false; p.clearShadowLayer(); c?.drawText(s, at, y, p) }
    put(n.first, a, Look.accent); at -= gap + b.measureText("|"); put("|", b, Look.faint); at -= gap + t.measureText(n.second); put(n.second, t, Look.ink)
    return x - at
  }
  private fun paint(c: Canvas) {
    if (!endless) { wide = words(c, all[i % all.size], w - pad); return }
    // All of them, and once more behind: when the first has gone by, it starts again without anyone seeing it.
    val gap = 2.2f * Look.rem; val dot = 0.45f * Look.rem; var x = w; val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = Look.fade(Look.accent, 0.7f) }
    for (k in 0..1) { for (n in all) { x -= words(c, n, x) + gap + dot; c.save(); c.rotate(45f, x + dot / 2, h / 2); c.drawRect(x, h / 2 - dot / 2, x + dot, h / 2 + dot / 2, p); c.restore(); x -= gap }; if (k == 0) wide = w - x }
  }
  /** Where nothing can glide (or for a picture of the page): as it is. */
  fun still(c: Canvas) { if (all.isEmpty()) return; c.save(); c.clipRect(0f, 0f, w, h); paint(c); c.restore() }
  /** To where it is at [now]: how many ms until it has to move again (0: with the next picture, -1: not before the next headline). */
  fun step(now: Long): Long {
    if (Build.VERSION.SDK_INT < 29 || all.isEmpty() || w <= 0) return -1
    val n = node as RenderNode
    if (stale || !n.hasDisplayList()) { stale = false; n.setPosition(0, 0, max(1, w.toInt()), max(1, h.toInt())); val c = n.beginRecording(); try { paint(c) } finally { n.endRecording() } }
    if (since == 0L) since = now
    val t = max(0L, now - since)
    if (endless) { n.setAlpha(1f); n.setTranslationY(0f); val v = wide / max(60f, all.sumOf { it.second.length } * 0.16f); n.setTranslationX((t / 1000f * v) % max(1f, wide)); return 0 }
    val k = ease.getInterpolation(min(1f, t / 380f)); n.setAlpha(k); n.setTranslationY((1 - k) * h * 0.35f)
    val on = t - WAIT; n.setTranslationX(if (on <= 0) 0f else min(far, on / 1000f * speed))
    return if (t < 380) 0 else if (far <= 0) -1 else if (on < 0) -on else if (on / 1000f * speed < far) 0 else -1
  }
  private companion object { const val WAIT = 2600L }
}
