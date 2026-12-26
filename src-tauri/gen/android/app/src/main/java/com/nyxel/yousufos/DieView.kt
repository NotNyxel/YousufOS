package com.nyxel.yousufos

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.view.View
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** A real cube: it's thrown, turns over a few times and lands on its number (the page's own is party/Dice.jsx). */
@SuppressLint("ViewConstructor")
class DieView(ctx: Context) : View(ctx) {
  val r = RectF()
  private var n = 1
  private var roll = -1
  private var idle = false
  private var from = 0L
  private companion object {
    const val LONG = 1150f
    val PIPS = arrayOf(intArrayOf(4), intArrayOf(0, 8), intArrayOf(0, 4, 8), intArrayOf(0, 2, 6, 8), intArrayOf(0, 2, 4, 6, 8), intArrayOf(0, 2, 3, 5, 6, 8))
    /** Turned so that the number faces us: round the lying axis, round the standing one. */
    val TO = arrayOf(0f to 0f, -90f to 0f, 0f to -90f, 0f to 90f, 90f to 0f, 0f to 180f)
    /** Where each side sits: turned like this, then half a cube outwards. */
    val SIDE = arrayOf(0f to 0f, 90f to 0f, 0f to 90f, 0f to -90f, -90f to 0f, 0f to 180f)
    // The way it flies: when, across, down (in cubes), size.
    val TOSS = arrayOf(floatArrayOf(0f, -0.9f, 0.3f, 0.62f), floatArrayOf(0.32f, -0.26f, -0.78f, 1.02f), floatArrayOf(0.58f, 0f, 0.04f, 0.8f), floatArrayOf(0.72f, 0.04f, -0.2f, 0.85f), floatArrayOf(0.86f, 0.01f, 0.02f, 0.8f), floatArrayOf(0.93f, 0f, -0.04f, 0.81f), floatArrayOf(1f, 0f, 0f, 0.8f))
  }

  fun put(n: Int, roll: Int, idle: Boolean) {
    this.n = n.coerceIn(1, 6)
    this.idle = idle
    if (roll != this.roll) { this.roll = roll; from = if (roll > 0 && !idle) System.nanoTime() else 0L }
    invalidate()
  }

  private val p = Paint(Paint.ANTI_ALIAS_FLAG)
  private val m = Matrix()
  private val path = Path()
  private val side = RectF()

  /** Round the lying axis by x, round the standing one by y: row by row. */
  private fun turn(x: Float, y: Float): FloatArray {
    val a = x * PI.toFloat() / 180; val b = y * PI.toFloat() / 180
    val ca = cos(a); val sa = sin(a); val cb = cos(b); val sb = sin(b)
    return floatArrayOf(cb, 0f, sb, sa * sb, ca, -sa * cb, -ca * sb, sa, ca * cb)
  }
  private fun times(a: FloatArray, b: FloatArray) = FloatArray(9) { i -> (0..2).map { k -> a[i / 3 * 3 + k] * b[k * 3 + i % 3] }.sum() }

  override fun onDraw(c: Canvas) {
    val s = width.toFloat()
    val t = if (from == 0L) 1f else ((System.nanoTime() - from) / 1e6f / LONG).coerceIn(0f, 1f)
    var dx = 0f; var dy = 0f; var z = 0.8f; var tilt = -20f; var spin = -24f
    if (idle) {
      val w = (sin(System.nanoTime() / 1e9 * PI / 1.7).toFloat() + 1) / 2
      dy = 0.03f - 0.10f * w; tilt = -20f - 6f * w; spin = -36f + 28f * w
    } else if (t < 1f) {
      val i = TOSS.indexOfLast { it[0] <= t }.coerceAtMost(TOSS.size - 2)
      val a = TOSS[i]; val b = TOSS[i + 1]
      val q = (t - a[0]) / (b[0] - a[0])
      // Up it slows down, falling it gets faster.
      val e = if (b[2] < a[2]) 1 - (1 - q) * (1 - q) else q * q
      dx = a[1] + (b[1] - a[1]) * q; dy = a[2] + (b[2] - a[2]) * e; z = a[3] + (b[3] - a[3]) * e
    }
    val left = 1 - (1 - (1 - t) * (1 - t) * (1 - t)).let { it }
    val (tx, ty) = TO[n - 1]
    val whole = times(turn(tilt, 0f), times(turn(0f, spin), times(turn(tx - 900f * left, 0f), turn(0f, ty + 720f * left))))

    // Its shadow stays on the table, smaller the higher it is.
    val high = (0.04f - dy).coerceIn(0f, 1f)
    p.shader = RadialGradient(0f, 0f, 1f, intArrayOf(((0x80 * (1 - high * 0.7f)).toInt() shl 24), 0), null, Shader.TileMode.CLAMP).apply { setLocalMatrix(Matrix().apply { setScale(s * 0.44f * (1 - high * 0.45f), s * 0.1f * (1 - high * 0.45f)); postTranslate(s / 2 + dx * s, s * 0.98f) }) }
    c.drawRect(-s, s * 0.85f, 2 * s, s * 1.12f, p)
    p.shader = null

    val half = s / 2
    val far = s * 6
    for (f in 0..5) {
      val (ax, ay) = SIDE[f]
      val w = times(whole, if (ay != 0f) turn(0f, ay) else turn(ax, 0f))
      if (w[8] <= 0.01f) continue // turned away from us
      fun at(x: Float, y: Float): FloatArray {
        val px = (w[0] * x + w[1] * y + w[2] * half) * z; val py = (w[3] * x + w[4] * y + w[5] * half) * z; val pz = (w[6] * x + w[7] * y + w[8] * half) * z
        val k = far / (far - pz)
        return floatArrayOf(half + dx * s + px * k, half + dy * s + py * k)
      }
      val to = at(-half, -half) + at(half, -half) + at(half, half) + at(-half, half)
      m.setPolyToPoly(floatArrayOf(0f, 0f, s, 0f, s, s, 0f, s), 0, to, 0, 4)
      c.save()
      c.concat(m)
      // The bevelled edge, then the side itself; less light the more it's turned.
      val dark = ((1 - w[8]) * 70).toInt()
      p.color = 0xFFDDD3C1.toInt()
      c.drawRect(-0.6f, -0.6f, s + 0.6f, s + 0.6f, p)
      side.set(s * 0.025f, s * 0.025f, s * 0.975f, s * 0.975f)
      p.shader = RadialGradient(s * 0.34f, s * 0.28f, s * 0.98f, intArrayOf(-1, 0xFFF7F3EA.toInt(), 0xFFE6DECE.toInt()), floatArrayOf(0.2f, 0.62f, 1f), Shader.TileMode.CLAMP)
      c.drawRoundRect(side, s * 0.18f, s * 0.18f, p)
      p.shader = null
      for (q in PIPS[f]) {
        val cell = s * 0.74f / 3
        val x = s * 0.13f + cell * (q % 3 + 0.5f); val y = s * 0.13f + cell * (q / 3 + 0.5f)
        val rad = cell * 0.37f * if (f == 0) 1.35f else 1f
        p.shader = RadialGradient(x - rad * 0.28f, y - rad * 0.4f, rad * 1.7f, if (f == 0) intArrayOf(0xFFFF7B72.toInt(), 0xFFC81E2B.toInt()) else intArrayOf(0xFF4A4A55.toInt(), 0xFF15151B.toInt()), floatArrayOf(0f, 0.65f), Shader.TileMode.CLAMP)
        c.drawCircle(x, y, rad, p)
        p.shader = null
      }
      if (dark > 0) { p.color = dark shl 24; c.drawRect(-0.6f, -0.6f, s + 0.6f, s + 0.6f, p) }
      c.restore()
    }
    if (idle || t < 1f) postInvalidateOnAnimation() else from = 0L
  }
}
