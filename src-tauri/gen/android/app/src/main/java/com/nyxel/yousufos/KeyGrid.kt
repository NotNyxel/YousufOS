package com.nyxel.yousufos

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.view.KeyEvent
import android.view.View

/** Letters to pick with the arrows: English or Arabic, numbers, and a bottom row (space, delete, the other language). */
@SuppressLint("ViewConstructor")
class KeyGrid(ctx: Context, private var arabic: Boolean) : View(ctx) {
  var onType: (String) -> Unit = {}
  var onDelete: () -> Unit = {}
  /** Left of the first column: over to the channels. */
  var onOut: () -> Unit = {}
  var active = true
    set(v) { field = v; invalidate() }

  private val cols = 6
  private val letters get() = (if (arabic) "ابتثجحخدذرزسشصضطظعغفقكلمنهوي" else "abcdefghijklmnopqrstuvwxyz").map { it.toString() }
  private val keys get() = letters + (0..9).map { "$it" }
  private val rows get() = (keys.size + cols - 1) / cols
  /** Arabic letters run from the right. (x: as seen on the screen.) */
  private fun side(col: Int) = if (arabic) cols - 1 - col else col
  private var x = if (arabic) cols - 1 else 0
  private var y = 0
  private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD }
  private val back = Paint(Paint.ANTI_ALIAS_FLAG)

  private fun bottom() = listOf("␣", "⌫", if (arabic) "ABC" else "أبج")

  override fun onDraw(c: Canvas) {
    val w = width / cols.toFloat()
    val h = height / (rows + 1f)
    val r = h * 0.22f
    fun key(s: String, l: Float, t: Float, r2: Float, lit: Boolean) {
      back.color = if (lit) 0xFFF4F1EA.toInt() else 0x14FFFFFF
      val g = h * 0.05f
      c.drawRoundRect(l + g, t + g, r2 - g, t + h - g, r, r, back)
      text.color = if (lit) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
      text.textSize = h * 0.44f
      c.drawText(s, (l + r2) / 2, t + h / 2 - (text.ascent() + text.descent()) / 2, text)
    }
    keys.forEachIndexed { i, s ->
      val cx = side(i % cols); val cy = i / cols
      key(s, cx * w, cy * h, (cx + 1) * w, active && y == cy && x == cx)
    }
    bottom().forEachIndexed { i, s -> key(s, i * 2 * w, rows * h, (i * 2 + 2) * w, active && y == rows && x / 2 == i) }
  }

  fun key(code: Int): Boolean {
    when (code) {
      KeyEvent.KEYCODE_DPAD_LEFT -> if (x == 0 || (y == rows && x < 2) || (y < rows && arabic && side(x) == keys.size - y * cols - 1)) onOut() else x = if (y == rows) (x / 2 - 1) * 2 else x - 1
      KeyEvent.KEYCODE_DPAD_RIGHT -> x = if (y == rows) minOf(4, (x / 2 + 1) * 2) else minOf(cols - 1, x + 1)
      KeyEvent.KEYCODE_DPAD_UP -> y = if (y == 0) rows else y - 1
      KeyEvent.KEYCODE_DPAD_DOWN -> y = if (y == rows) 0 else y + 1
      else -> return false
    }
    // The last row of letters can be shorter.
    if (y < rows) x = side(side(x).coerceAtMost(minOf(cols, keys.size - y * cols) - 1))
    invalidate()
    return true
  }

  fun press() {
    if (y < rows) keys.getOrNull(y * cols + side(x))?.let(onType)
    else when (x / 2) {
      0 -> onType(" ")
      1 -> onDelete()
      else -> { arabic = !arabic; y = rows; invalidate() }
    }
  }
}

/** Finding a channel by part of its name, the way people type it. */
object Find {
  private val marks = Regex("[\\u0300-\\u036f\\u064b-\\u065f\\u0670\\u0640]")
  private val other = Regex("[^\\p{L}\\p{N}]+")
  fun plain(s: String) = java.text.Normalizer.normalize(s.lowercase(), java.text.Normalizer.Form.NFKD).replace(marks, "")
    .replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا').replace('ٱ', 'ا').replace('ة', 'ه').replace('ى', 'ي').replace(other, " ").trim()

  /** 0: no. Its number, then names that start with it, words that do, and anywhere in the name. */
  fun score(q: String, name: String, number: String): Int {
    val squeezed = name.replace(" ", "")
    val qs = q.replace(" ", "")
    return when {
      qs.isEmpty() -> 0
      number == qs -> 5
      squeezed.startsWith(qs) -> 4
      name.contains(" $q") -> 3
      squeezed.contains(qs) -> 2
      q.contains(' ') && q.split(' ').all { it in name } -> 1
      else -> 0
    }
  }
}
