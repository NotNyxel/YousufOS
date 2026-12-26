package com.nyxel.yousufos

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.view.View
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.floor

/**
 * A list that paints itself. There are no row views to make, fill and lay out:
 * a button press only changes where the highlight and the scrolling are headed,
 * and every frame moves them part of the way. Pressing faster changes the
 * destination in mid-movement, so nothing restarts and nothing piles up.
 */
@SuppressLint("ViewConstructor")
class FastList(ctx: Context, private val row: Float, private val radius: Float) : View(ctx) {
  /** Paints row i at y (its top); lit: the part under the highlight. */
  var paintRow: (c: Canvas, i: Int, y: Float, lit: Boolean) -> Unit = { _, _, _, _ -> }
  var count = 0
    private set
  var cursor = 0
    private set
  /** The remote is on this list: the highlight is solid. */
  var active = false
    set(v) { if (field != v) { field = v; invalidate() } }
  val litPaint = Paint(Paint.ANTI_ALIAS_FLAG)
  val restPaint = Paint(Paint.ANTI_ALIAS_FLAG)

  private var scroll = 0f
  private var goal = 0f
  private var box = 0f
  private var last = 0L
  private val gap = row * 0.07f

  fun put(count: Int, cursor: Int) {
    this.count = count
    this.cursor = cursor.coerceIn(0, maxOf(0, count - 1))
    jump()
  }

  private fun max() = maxOf(0f, count * row - height)

  /** Straight there, with the highlight in the middle. */
  private fun jump() {
    goal = (floor((cursor * row + row / 2 - height / 2f) / row) * row).coerceIn(0f, max())
    scroll = goal
    box = cursor * row
    invalidate()
  }

  fun moveTo(i: Int) {
    if (count == 0) return
    cursor = i.coerceIn(0, count - 1)
    val y = cursor * row
    // Far away (round the end, a page): no long ride.
    if (abs(y - box) > height * 1.5f) return jump()
    // The highlight stays between a quarter and three quarters of the height.
    val lo = y - height * 0.25f
    val hi = y + row - height * 0.75f
    // Whole rows, so none is cut in half at rest.
    if (goal > lo) goal = floor(lo / row) * row else if (goal < hi) goal = ceil(hi / row) * row
    goal = goal.coerceIn(0f, max())
    invalidate()
  }

  val first: Int get() = (scroll / row).toInt().coerceAtLeast(0)
  val lastRow: Int get() = ((scroll + height) / row).toInt().coerceAtMost(count - 1)
  val moving: Boolean get() = scroll != goal || box != cursor * row

  override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) = jump()

  private fun ease(v: Float, to: Float, dt: Float, tau: Float): Float {
    val n = v + (to - v) * (1 - exp(-dt / tau))
    return if (abs(to - n) < 0.5f) to else n
  }

  override fun onDraw(c: Canvas) {
    if (count == 0) return
    val now = System.nanoTime()
    val dt = if (last == 0L) 16f else ((now - last) / 1e6f).coerceIn(1f, 40f)
    scroll = ease(scroll, goal, dt, 62f)
    box = ease(box, cursor * row, dt, 38f)
    c.save()
    c.clipRect(0, 0, width, height)
    for (i in first..lastRow) paintRow(c, i, i * row - scroll, false)
    // The highlight is a window onto the same rows in its own colours, so the
    // words under it are readable wherever it is on its way.
    val y = box - scroll
    val w = width.toFloat()
    if (active) {
      c.clipRect(0f, y, w, y + row - gap)
      c.drawRoundRect(0f, y, w, y + row - gap, radius, radius, litPaint)
      val a = (box / row).toInt()
      for (i in a..(a + 1).coerceAtMost(count - 1)) paintRow(c, i, i * row - scroll, true)
    } else c.drawRoundRect(0f, y, w, y + row - gap, radius, radius, restPaint)
    c.restore()
    if (moving) {
      last = now
      postInvalidateOnAnimation()
    } else last = 0L
  }
}
