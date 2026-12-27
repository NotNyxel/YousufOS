package com.nyxel.yousufos.nest

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/** One sound from a file, a link or what comes with YousufOS ("asset:///…"). */
class Clip(private val ctx: Context, private val volume: Float, private val done: (Boolean) -> Unit) {
  private var p: ExoPlayer? = null; private var over = false
  var began: () -> Unit = {}
  fun play(src: String): Clip = try {
    p = ExoPlayer.Builder(ctx).build().also { x -> x.volume = volume
      x.addListener(object : Player.Listener {
        override fun onIsPlayingChanged(on: Boolean) { if (on) began() }
        override fun onPlaybackStateChanged(s: Int) { if (s == Player.STATE_ENDED) end(true) }
        override fun onPlayerError(e: PlaybackException) = end(false)
      })
      x.setMediaItem(MediaItem.fromUri(if (src.startsWith("/")) Uri.fromFile(java.io.File(src)) else Uri.parse(src))); x.prepare(); x.play() }
    this
  } catch (_: Throwable) { android.os.Handler(android.os.Looper.getMainLooper()).post { end(false) }; this }
  private fun end(ok: Boolean) { if (over) return; stop(); done(ok) }
  fun stop() { over = true; p?.release(); p = null }
}

/** Sounds made here, without a file: the soft two-note chime, a die, a whistle, and what the games need. */
object Tones {
  private const val RATE = 32000
  private fun play(d: ShortArray) { try {
    val t = AudioTrack.Builder().setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).setAudioFormat(AudioFormat.Builder().setSampleRate(RATE).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()).setBufferSizeInBytes(d.size * 2).setTransferMode(AudioTrack.MODE_STATIC).build()
    t.write(d, 0, d.size); t.notificationMarkerPosition = d.size - 1; t.setPlaybackPositionUpdateListener(object : AudioTrack.OnPlaybackPositionUpdateListener { override fun onMarkerReached(x: AudioTrack) = x.release(); override fun onPeriodicNotification(x: AudioTrack) {} }); t.play()
  } catch (_: Throwable) {} }
  /** The same notes round and round, [secs] each time, until what it answers with is called. */
  fun loop(secs: Double, l: List<Note>): () -> Unit { var t: AudioTrack? = null; var over = false
    Thread { try { val d = mixed(l.toTypedArray(), (secs * RATE).toInt()); val x = AudioTrack.Builder().setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()).setAudioFormat(AudioFormat.Builder().setSampleRate(RATE).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()).setBufferSizeInBytes(d.size * 2).setTransferMode(AudioTrack.MODE_STATIC).build()
      x.write(d, 0, d.size); x.setLoopPoints(0, d.size, -1); synchronized(l) { if (over) x.release() else { t = x; x.play() } } } catch (_: Throwable) {} }.start()
    return { synchronized(l) { over = true; try { t?.stop(); t?.release() } catch (_: Throwable) {}; t = null } } }
  /** (when it starts, how high, how high at the end, how long, how loud, "sine|square|saw|noise") */
  class Note(val at: Double, val from: Double, val to: Double, val long: Double, val loud: Double, val shape: String = "sine", val soft: Double = 0.012)
  fun notes(vararg l: Note) = play(mixed(l, ((l.maxOf { it.at + it.long } + 0.03) * RATE).toInt()))
  private fun mixed(l: Array<out Note>, size: Int): ShortArray {
    val d = FloatArray(size); val r = java.util.Random()
    for (n in l) { var ph = 0.0; val a = (n.at * RATE).toInt(); val c = (n.long * RATE).toInt()
      for (i in 0 until min(c, size - a)) { val k = i.toDouble() / c; ph += n.from * (n.to / n.from).pow(k) / RATE; val x = ph % 1.0
        val v = when (n.shape) { "square" -> if (x < 0.5) 0.7 else -0.7; "saw" -> x * 2 - 1; "tri" -> 4 * kotlin.math.abs(x - 0.5) - 1; "noise" -> r.nextDouble() * 2 - 1; else -> sin(2 * PI * x) }
        d[a + i] += (v * n.loud * min(1.0, i / (n.soft * RATE)) * exp(-k * 6.5)).toFloat() } }
    return ShortArray(d.size) { (d[it].coerceIn(-1f, 1f) * 32000).toInt().toShort() }
  }
  fun chime(volume: Double) = notes(Note(0.0, 880.0, 880.0, 1.8, 0.32 * volume), Note(0.28, 1318.5, 1318.5, 1.8, 0.32 * volume))
}

/** Sound for the living room: rain, the sea, wind, a desert night, slow music, all made as they're heard; or the Qur'an. */
class Ambient(private val ctx: Context) {
  private var now = "off"; @Volatile private var loud = 0f; @Volatile private var run: Thread? = null; private var quran: ExoPlayer? = null
  private fun gain(v: Float) = v * v * 0.9f
  fun set(id: String, volume: Float) {
    loud = volume; quran?.volume = min(1f, volume * 1.1f)
    if (id == now) return
    now = id; run = null; quran?.release(); quran = null
    if (id == "off" || id.isEmpty()) return
    if (id.startsWith("quran")) return recite(if (id == "quran") "mishaari_raashid_al_3afaasee" else "abdurrahmaan_as-sudays")
    val s: Scene = when (id) { "rain" -> Rain(); "ocean" -> Ocean(); "wind" -> Wind(); "night" -> Night(); "calm" -> Calm(); else -> return }
    run = Thread({ play(s) }, "ambient").apply { isDaemon = true; start() }
  }
  private fun recite(who: String) { try {
    val l = listOf(1, 36, 55, 56, 67, 18, 19, 12, 25, 31, 50, 78, 87, 93, 94).shuffled()
    quran = ExoPlayer.Builder(ctx).build().also { x -> x.volume = min(1f, loud * 1.1f); x.setMediaItems(l.map { MediaItem.fromUri("https://download.quranicaudio.com/quran/$who/${"%03d".format(java.util.Locale.US, it)}.mp3") }); x.repeatMode = Player.REPEAT_MODE_ALL
      x.addListener(object : Player.Listener { override fun onPlayerError(e: PlaybackException) { android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ if (quran === x) { x.seekToNext(); x.prepare(); x.play() } }, 5000) } }); x.prepare(); x.play() }
  } catch (_: Throwable) {} }
  private fun play(s: Scene) {
    val me = Thread.currentThread(); val n = 1024; val l = FloatArray(n); val r = FloatArray(n); val out = ShortArray(n * 2); var g = 0f
    try {
      val t = AudioTrack.Builder().setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()).setAudioFormat(AudioFormat.Builder().setSampleRate(RATE).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build()).setBufferSizeInBytes(maxOf(n * 16, AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT))).build()
      t.play()
      while (true) {
        val on = run === me; val to = if (on) gain(loud) else 0f; if (!on && g < 0.002f) break
        l.fill(0f); r.fill(0f); s.mix(l, r, n)
        val step = if (on) 1f / (RATE * 0.9f) else 1f / (RATE * 0.35f)
        for (i in 0 until n) { g += (to - g) * step; out[i * 2] = (l[i] * g * 32000).toInt().coerceIn(-32767, 32767).toShort(); out[i * 2 + 1] = (r[i] * g * 32000).toInt().coerceIn(-32767, 32767).toShort() }
        if (t.write(out, 0, out.size) < 0) break
      }
      t.stop(); t.release()
    } catch (_: Throwable) {}
  }
  fun close() { set("off", 0f) }

  private abstract class Scene { val rnd = Rnd(); var at = 0L; abstract fun mix(l: FloatArray, r: FloatArray, n: Int); fun wave(hz: Double) = sin(2 * PI * hz * at / RATE).toFloat() }
  private class Rnd { private var s = System.nanoTime().toInt() or 1; fun next(): Float { s = s xor (s shl 13); s = s xor (s ushr 17); s = s xor (s shl 5); return s / 2147483648f }; fun pick() = next() * 0.5f + 0.5f }
  /** The noises, and a filter for them. */
  private class Brown(val r: Rnd) { var v = 0f; fun next(): Float { v = (v + 0.02f * r.next()) / 1.02f; return v * 3.5f } }
  private class Pink(val r: Rnd) { var a = 0f; var b = 0f; var c = 0f; fun next(): Float { val w = r.next(); a = 0.99765f * a + w * 0.099f; b = 0.963f * b + w * 0.2965f; c = 0.57f * c + w * 1.0526f; return (a + b + c + w * 0.1848f) * 0.12f } }
  private class Band(val kind: Char) { var b0 = 0f; var b1 = 0f; var b2 = 0f; var a1 = 0f; var a2 = 0f; var x1 = 0f; var x2 = 0f; var y1 = 0f; var y2 = 0f
    fun tune(hz: Float, q: Float = 0.7f): Band { val w = 2 * PI * hz.coerceIn(20f, RATE * 0.45f) / RATE; val al = sin(w) / (2 * q); val c = cos(w); val a0 = 1 + al
      when (kind) { 'l' -> { b0 = ((1 - c) / 2 / a0).toFloat(); b1 = b0 * 2; b2 = b0 }; 'h' -> { b0 = ((1 + c) / 2 / a0).toFloat(); b1 = -b0 * 2; b2 = b0 }; else -> { b0 = (al / a0).toFloat(); b1 = 0f; b2 = -b0 } }
      a1 = (-2 * c / a0).toFloat(); a2 = ((1 - al) / a0).toFloat(); return this }
    fun run(x: Float): Float { val y = b0 * x + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2; x2 = x1; x1 = x; y2 = y1; y1 = if (y.isNaN()) 0f else y; return y1 } }

  private class Rain : Scene() {
    private val bl = Brown(rnd); private val br = Brown(rnd); private val ll = Band('l').tune(900f); private val lr = Band('l').tune(900f); private val hl = Band('b').tune(3200f, 0.6f); private val hr = Band('b').tune(3200f, 0.6f)
    private class Drop(val f: Band, val pan: Float, val loud: Float, var left: Int); private val drops = ArrayList<Drop>(); private var wait = 0
    override fun mix(l: FloatArray, r: FloatArray, n: Int) { for (i in 0 until n) { l[i] = ll.run(bl.next()) * 0.55f + hl.run(rnd.next() * 0.5f) * 0.18f; r[i] = lr.run(br.next()) * 0.55f + hr.run(rnd.next() * 0.5f) * 0.18f
      if (wait-- <= 0) { wait = ((0.025f + rnd.pick() * 0.115f) * RATE).toInt(); drops.add(Drop(Band('b').tune(1800 + rnd.pick() * 4000, 3f), rnd.pick(), 0.05f + rnd.pick() * 0.12f, (RATE * 0.05f).toInt())) }
      var k = 0; while (k < drops.size) { val d = drops[k]; val v = d.f.run(rnd.next() * 0.5f) * d.loud * (d.left / (RATE * 0.05f)).let { it * it } * 1.6f; l[i] += v * (1 - d.pan); r[i] += v * d.pan; if (--d.left <= 0) drops.removeAt(k) else k++ } }; at += n }
  }
  private class Ocean : Scene() {
    private val a = Brown(rnd); private val b = Brown(rnd); private val fa = Band('l'); private val fb = Band('l'); private val ha = Band('h').tune(2500f); private val hb = Band('h').tune(2500f)
    override fun mix(l: FloatArray, r: FloatArray, n: Int) { val w = wave(0.085); fa.tune(850 + 650 * w); fb.tune(850 + 650 * w); val g = 0.6f + 0.38f * w; val f = 0.055f + 0.05f * w; for (i in 0 until n) { l[i] = fa.run(a.next()) * g + ha.run(rnd.next() * 0.5f) * f; r[i] = fb.run(b.next()) * g + hb.run(rnd.next() * 0.5f) * f }; at += n }
  }
  private class Wind : Scene() {
    private val a = Pink(rnd); private val b = Pink(rnd); private val fa = Band('b'); private val fb = Band('b'); private val ha = Band('b')
    override fun mix(l: FloatArray, r: FloatArray, n: Int) { val hz = 560 + 260 * wave(0.05) + 120 * wave(0.13); fa.tune(hz, 0.9f); fb.tune(hz, 0.9f); ha.tune(1400 + 400 * wave(0.03), 6f); val g = 0.65f + 0.35f * wave(0.07); for (i in 0 until n) { val h = ha.run(rnd.next() * 0.5f) * 0.02f; l[i] = fa.run(a.next()) * g * 1.6f + h; r[i] = fb.run(b.next()) * g * 1.6f + h }; at += n }
  }
  private class Night : Scene() {
    private val a = Brown(rnd); private val b = Brown(rnd); private val fa = Band('l').tune(380f); private val fb = Band('l').tune(380f)
    private class Cricket(val hz: Double, val pan: Float, val a: Float, val b: Float) { var wait = 0; var t = -1; var f = hz }
    private val all = listOf(Cricket(4300.0, 0.2f, 0.7f, 1.4f), Cricket(4650.0, 0.75f, 0.9f, 1.8f), Cricket(3900.0, 0.55f, 1.5f, 3.2f))
    override fun mix(l: FloatArray, r: FloatArray, n: Int) { for (i in 0 until n) { l[i] = fa.run(a.next()) * 0.22f; r[i] = fb.run(b.next()) * 0.22f
      for (c in all) { if (c.t < 0) { if (c.wait-- <= 0) { c.wait = ((c.a + rnd.pick() * (c.b - c.a)) * RATE).toInt(); c.t = 0; c.f = c.hz + rnd.pick() * 60 } } else { val s = c.t.toFloat() / RATE; val k = s % 0.07f; if (s > 0.21f) c.t = -1 else { val g = if (k < 0.012f) k / 0.012f else if (k < 0.045f) (0.045f - k) / 0.033f else 0f; val v = sin(2 * PI * c.f * c.t / RATE).toFloat() * g * 0.025f; l[i] += v * (1 - c.pan) * 1.4f; r[i] += v * c.pan * 1.4f; c.t++ } } } }; at += n }
  }
  /** Four slow warm chords, now and then a bell, in a large room. */
  private class Calm : Scene() {
    private class Voice(val hz: Double, val loud: Float, val bell: Boolean, val low: Boolean) { var t = 0; val life = ((if (bell) 4.2f else 14.2f) * RATE).toInt() }
    private val chords = arrayOf(intArrayOf(50, 57, 62, 66, 69, 76), intArrayOf(47, 54, 62, 66, 69, 73), intArrayOf(43, 50, 59, 62, 66, 71), intArrayOf(45, 52, 57, 59, 64, 71)); private val on = ArrayList<Voice>(); private var chord = 0; private var step = 0; private var ring = RATE * 4
    private val lp = Band('l').tune(1400f); private fun hz(m: Int) = 440.0 * 2.0.pow((m - 69) / 12.0)
    private val combs = intArrayOf(1687, 1601, 2053, 2251, 1777, 1999, 2203, 1867).map { FloatArray(it * 3 / 2) }; private val pos = IntArray(8); private val damp = FloatArray(8)
    override fun mix(l: FloatArray, r: FloatArray, n: Int) { for (i in 0 until n) {
      if (chord-- <= 0) { chord = RATE * 10; for (m in chords[step++ % 4]) for (d in intArrayOf(-5, 5)) on.add(Voice(hz(m) * 2.0.pow(d / 1200.0), if (m < 55) 0.05f else 0.022f, false, m < 55)) }
      if (ring-- <= 0) { ring = ((3.5f + rnd.pick() * 5.5f) * RATE).toInt(); val m = hz(intArrayOf(74, 76, 78, 81, 83, 86)[(rnd.pick() * 5.99f).toInt()]); on.add(Voice(m, 0.035f, true, false)); on.add(Voice(m * 2.76, 0.008f, true, false)) }
      var pad = 0f; var bell = 0f; var k = 0
      while (k < on.size) { val v = on[k]; val s = v.t.toFloat() / RATE; val ph = v.hz * v.t / RATE; val w = if (v.bell || v.low) sin(2 * PI * ph).toFloat() else (4 * kotlin.math.abs((ph % 1.0) - 0.5) - 1).toFloat()
        val g = if (v.bell) min(1f, s / 0.02f) * exp(-s * 1.45f) else if (s < 3.5f) s / 3.5f else if (s < 9) 1f else maxOf(0f, (14 - s) / 5)
        if (v.bell) bell += w * g * v.loud else pad += w * g * v.loud; if (++v.t >= v.life) on.removeAt(k) else k++ }
      val x = lp.run(pad) + bell; var wl = 0f; var wr = 0f
      for (c in 0..7) { val b = combs[c]; val y = b[pos[c]]; damp[c] = y * 0.7f + damp[c] * 0.3f; b[pos[c]] = x * 0.25f + damp[c] * 0.86f; if (++pos[c] >= b.size) pos[c] = 0; if (c % 2 == 0) wl += y else wr += y }
      l[i] = x * 0.45f + wl * 0.4f; r[i] = x * 0.45f + wr * 0.4f }; at += n }
  }
  private companion object { const val RATE = 32000 }
}
