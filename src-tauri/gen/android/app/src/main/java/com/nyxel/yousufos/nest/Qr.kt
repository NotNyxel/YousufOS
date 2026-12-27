package com.nyxel.yousufos.nest

import android.graphics.Canvas
import android.graphics.Paint

/** Square codes for phones to scan: text up to about 200 letters, with the middle amount of repair. */
object Qr {
  // For versions 1 to 10: repair letters in each block, blocks of the first and the second length, letters in the first.
  private val PLAN = arrayOf(intArrayOf(10, 1, 0, 16), intArrayOf(16, 1, 0, 28), intArrayOf(26, 1, 0, 44), intArrayOf(18, 2, 0, 32), intArrayOf(24, 2, 0, 43), intArrayOf(16, 4, 0, 27), intArrayOf(18, 4, 0, 31), intArrayOf(22, 2, 2, 38), intArrayOf(22, 3, 2, 36), intArrayOf(26, 4, 1, 43))
  private val ALIGN = arrayOf(intArrayOf(), intArrayOf(6, 18), intArrayOf(6, 22), intArrayOf(6, 26), intArrayOf(6, 30), intArrayOf(6, 34), intArrayOf(6, 22, 38), intArrayOf(6, 24, 42), intArrayOf(6, 26, 46), intArrayOf(6, 28, 50))
  private val EXP = IntArray(512); private val LOG = IntArray(256)
  init { var x = 1; for (i in 0..254) { EXP[i] = x; LOG[x] = i; x = x shl 1; if (x > 255) x = x xor 0x11d }; for (i in 255..511) EXP[i] = EXP[i - 255] }
  private fun repair(d: IntArray, n: Int): IntArray {
    var g = intArrayOf(1); for (i in 0 until n) { val h = IntArray(g.size + 1); for (j in g.indices) { h[j] = h[j] xor g[j]; if (g[j] != 0) h[j + 1] = h[j + 1] xor EXP[LOG[g[j]] + i] }; g = h }
    val r = IntArray(d.size + n); d.copyInto(r); for (i in d.indices) { val c = r[i]; if (c != 0) for (j in g.indices) if (g[j] != 0) r[i + j] = r[i + j] xor EXP[LOG[g[j]] + LOG[c]] }
    return r.copyOfRange(d.size, r.size)
  }
  private val made = HashMap<String, Array<BooleanArray>>()
  fun of(text: String): Array<BooleanArray> = made.getOrPut(text) { make(text.toByteArray()) }
  private fun make(b: ByteArray): Array<BooleanArray> {
    val v = (1..10).first { val p = PLAN[it - 1]; val room = p[1] * p[3] + p[2] * (p[3] + 1); b.size + (if (it < 10) 2 else 3) <= room }
    val p = PLAN[v - 1]; val room = p[1] * p[3] + p[2] * (p[3] + 1); val bits = StringBuilder("0100")
    fun put(x: Int, n: Int) { for (i in n - 1 downTo 0) bits.append(if (x shr i and 1 == 1) '1' else '0') }
    put(b.size, if (v < 10) 8 else 16); for (x in b) put(x.toInt() and 255, 8); put(0, minOf(4, room * 8 - bits.length)); while (bits.length % 8 != 0) bits.append('0')
    val data = IntArray(room); for (i in 0 until bits.length / 8) data[i] = bits.substring(i * 8, i * 8 + 8).toInt(2); var k = 0; for (i in bits.length / 8 until room) data[i] = if (k++ % 2 == 0) 236 else 17
    val blocks = ArrayList<IntArray>(); var at = 0; for (i in 0 until p[1] + p[2]) { val n = p[3] + if (i >= p[1]) 1 else 0; blocks.add(data.copyOfRange(at, at + n)); at += n }
    val fix = blocks.map { repair(it, p[0]) }; val out = ArrayList<Int>(); for (i in 0..p[3]) for (x in blocks) if (i < x.size) out.add(x[i]); for (i in 0 until p[0]) for (x in fix) out.add(x[i])
    val n = 17 + 4 * v; val m = Array(n) { BooleanArray(n) }; val used = Array(n) { BooleanArray(n) }
    fun set(r: Int, c: Int, on: Boolean) { if (r in 0 until n && c in 0 until n) { m[r][c] = on; used[r][c] = true } }
    for ((r0, c0) in listOf(0 to 0, 0 to n - 7, n - 7 to 0)) for (r in -1..7) for (c in -1..7) set(r0 + r, c0 + c, r in 0..6 && c in 0..6 && (r == 0 || r == 6 || c == 0 || c == 6 || (r in 2..4 && c in 2..4)))
    for (i in 8 until n - 8) { set(6, i, i % 2 == 0); set(i, 6, i % 2 == 0) }
    for (r in ALIGN[v - 1]) for (c in ALIGN[v - 1]) if (!(r == 6 && (c == 6 || c == n - 7) || r == n - 7 && c == 6)) for (y in -2..2) for (x in -2..2) set(r + y, c + x, maxOf(Math.abs(x), Math.abs(y)) != 1)
    for (i in 0..8) { used[8][i] = true; used[i][8] = true; if (i < 8) { used[8][n - 1 - i] = true; used[n - 1 - i][8] = true } }
    if (v >= 7) { var r = v; for (i in 0..11) r = (r shl 1) xor (if (r shr 11 and 1 == 1) 0x1f25 else 0); val q = (v shl 12) or r; for (i in 0..17) { val on = q shr i and 1 == 1; set(i / 3, n - 11 + i % 3, on); set(n - 11 + i % 3, i / 3, on) } }
    var i = 0; var c = n - 1; var up = true
    while (c > 0) { if (c == 6) c--; for (s in 0 until n) { val r = if (up) n - 1 - s else s; for (x in intArrayOf(c, c - 1)) if (!used[r][x]) { m[r][x] = i < out.size * 8 && out[i / 8] shr (7 - i % 8) and 1 == 1; i++ } }; up = !up; c -= 2 }
    fun flip(k: Int, r: Int, c: Int) = when (k) { 0 -> (r + c) % 2; 1 -> r % 2; 2 -> c % 3; 3 -> (r + c) % 3; 4 -> (r / 2 + c / 3) % 2; 5 -> r * c % 2 + r * c % 3; 6 -> (r * c % 2 + r * c % 3) % 2; else -> ((r + c) % 2 + r * c % 3) % 2 } == 0
    fun with(k: Int): Array<BooleanArray> {
      val q = Array(n) { r -> BooleanArray(n) { x -> m[r][x] != (!used[r][x] && flip(k, r, x)) } }
      var f = k; for (j in 0..9) f = (f shl 1) xor (if (f shr 9 and 1 == 1) 0x537 else 0); val w = ((k shl 10) or f) xor 0x5412
      for (j in 0..14) { val on = w shr j and 1 == 1; if (j < 6) q[j][8] = on else if (j < 8) q[j + 1][8] = on else q[n - 15 + j][8] = on; if (j < 8) q[8][n - 1 - j] = on else if (j < 9) q[8][7] = on else q[8][14 - j] = on }
      q[n - 8][8] = true; return q
    }
    fun bad(q: Array<BooleanArray>): Int {
      var s = 0; var dark = 0
      for (r in 0 until n) for (t in 0..1) { var run = 0; var last = false; var h = 0; for (x in 0 until n) { val on = if (t == 0) q[r][x] else q[x][r]; if (x > 0 && on == last) { run++; if (run == 5) s += 3 else if (run > 5) s++ } else run = 1; last = on; h = ((h shl 1) and 0x7ff) or (if (on) 1 else 0); if (x >= 10 && (h == 0x5d0 || h == 0x05d)) s += 40 } }
      for (r in 0 until n) for (x in 0 until n) { if (q[r][x]) dark++; if (r < n - 1 && x < n - 1 && q[r][x] == q[r][x + 1] && q[r][x] == q[r + 1][x] && q[r][x] == q[r + 1][x + 1]) s += 3 }
      return s + Math.abs(Math.ceil(dark * 100.0 / (n * n) / 5).toInt() - 10) * 10
    }
    return (0..7).map { with(it) }.minByOrNull { bad(it) }!!
  }
  private val ink = Paint().apply { color = 0xff0b0c10.toInt() }
  fun draw(c: Canvas, text: String, x: Float, y: Float, size: Float) { val m = try { of(text) } catch (_: Exception) { return }; val s = size / m.size; for (r in m.indices) { var i = 0; while (i < m.size) { if (!m[r][i]) { i++; continue }; var j = i; while (j < m.size && m[r][j]) j++; c.drawRect(x + i * s, y + r * s, x + j * s, y + (r + 1) * s, ink); i = j } } }
}
