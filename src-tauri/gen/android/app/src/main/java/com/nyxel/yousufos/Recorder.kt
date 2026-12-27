package com.nyxel.yousufos

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.view.KeyEvent
import android.view.PixelCopy
import android.view.SurfaceView
import android.view.View
import android.view.ViewGroup
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The last half minute of YousufOS, for a bug report: a small picture after
 * each step and the buttons pressed, kept in memory only and thrown away unless
 * someone sends a report. Only YousufOS's own screens: never another app,
 * and nothing while a PIN, a password or an address is being typed.
 */
object Recorder {
  private const val W = 640
  private const val H = 352 // a multiple of 16: every TV's encoder takes it
  // Reading the screen back holds the graphics chip up, so it's never done while
  // something is moving: a picture when the screen has settled after a press,
  // and one now and then when nothing happens.
  private const val EVERY = 150L
  private const val SETTLED = 1100L // after the last press
  private const val BUSY = 6000L // someone who keeps pressing: at least this often
  private const val REST = 5000L
  @Volatile private var pressAt = 0L
  private var shotAt = 0L
  private const val KEEP = 30_000L

  private class Frame(val at: Long, val jpeg: ByteArray)
  private class Press(val at: Long, val wall: Long, val name: String)

  private val frames = ArrayDeque<Frame>()
  private val presses = ArrayDeque<Press>()
  private var heldFrames: List<Frame> = emptyList()
  private var heldPresses: List<Press> = emptyList()
  private var heldAt = 0L

  @Volatile private var on = false
  @Volatile var hidden = false
  private var thread: HandlerThread? = null
  private var handler: Handler? = null
  private var busy = false
  private var screen: Bitmap? = null
  private var video: Bitmap? = null

  fun set(want: Boolean) {
    if (want == on || Build.VERSION.SDK_INT < 26) return
    on = want
    if (want) {
      val t = HandlerThread("recorder", android.os.Process.THREAD_PRIORITY_BACKGROUND).apply { start() }
      thread = t
      handler = Handler(t.looper).apply { postDelayed(::tick, 3000) }
    } else {
      handler?.removeCallbacksAndMessages(null)
      thread?.quitSafely()
      thread = null
      handler = null
      busy = false
      synchronized(this) { frames.clear(); presses.clear() }
    }
  }

  fun key(e: KeyEvent) {
    if (!on || e.action != KeyEvent.ACTION_DOWN) return
    val now = SystemClock.elapsedRealtime()
    pressAt = now
    if (hidden || e.repeatCount > 0) return
    val name = Keys.label(e)
    synchronized(this) {
      // The button service and the screen both see the same press.
      if (presses.lastOrNull()?.let { it.name == name && now - it.at < 60 } == true) return
      presses.addLast(Press(now, System.currentTimeMillis(), name))
      while (presses.size > 60) presses.removeFirst()
    }
  }

  private fun top(): Activity? = Bridge.player ?: Bridge.tuner ?: if (Bridge.mainResumed) Bridge.main else null

  private fun surface(v: View?): SurfaceView? {
    if (v is SurfaceView) return v
    if (v is ViewGroup) for (i in 0 until v.childCount) surface(v.getChildAt(i))?.let { return it }
    return null
  }

  private fun tick() {
    val h = handler ?: return
    h.postDelayed(::tick, EVERY)
    if (busy || hidden || Build.VERSION.SDK_INT < 26) return
    val now = SystemClock.elapsedRealtime()
    val since = now - shotAt
    val due = if (pressAt > shotAt) (now - pressAt >= SETTLED || since >= BUSY) else since >= REST
    if (!due) return
    shotAt = now
    val a = top() ?: return
    val w = a.window ?: return
    val v = w.peekDecorView() ?: return
    if (v.width == 0 || !v.isAttachedToWindow) return
    val pic = screen ?: Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888).also { screen = it }
    val s = if (a === Bridge.main) null else surface(v)
    busy = true
    try {
      // What plays is on a surface of its own, under a hole in the window.
      if (s != null && s.holder.surface?.isValid == true) {
        val film = video ?: Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888).also { video = it }
        film.eraseColor(Color.BLACK)
        PixelCopy.request(s, film, { window(w, pic, film, h) }, h)
      } else window(w, pic, null, h)
    } catch (_: Exception) {
      busy = false
    }
  }

  private fun window(w: android.view.Window, pic: Bitmap, film: Bitmap?, h: Handler) {
    try {
      pic.eraseColor(Color.TRANSPARENT)
      PixelCopy.request(w, pic, { r ->
        try {
          if (r == PixelCopy.SUCCESS && !hidden) keep(if (film == null) pic else film.also { Canvas(it).drawBitmap(pic, 0f, 0f, null) })
        } finally {
          busy = false
        }
      }, h)
    } catch (_: Exception) {
      busy = false
    }
  }

  private fun keep(b: Bitmap) {
    val out = ByteArrayOutputStream(24_000)
    b.compress(Bitmap.CompressFormat.JPEG, 60, out)
    val now = SystemClock.elapsedRealtime()
    synchronized(this) {
      frames.addLast(Frame(now, out.toByteArray()))
      while (frames.isNotEmpty() && now - frames.first().at > KEEP) frames.removeFirst()
      while (presses.isNotEmpty() && now - presses.first().at > KEEP) presses.removeFirst()
    }
  }

  /** A report is being written: what came before it is set aside. Returns {seconds, keys: ["12:04:31 DPAD DOWN"]}. */
  fun freeze(): JSONObject {
    val now = SystemClock.elapsedRealtime()
    synchronized(this) {
      heldFrames = frames.filter { now - it.at <= KEEP }
      heldPresses = presses.filter { now - it.at <= KEEP }
      heldAt = now
    }
    val time = SimpleDateFormat("HH:mm:ss", Locale.US)
    val first = heldFrames.firstOrNull()
    return JSONObject().put("seconds", if (heldFrames.size < 2 || first == null) 0 else (heldFrames.last().at - first.at) / 1000)
      .put("keys", JSONArray(heldPresses.map { "${time.format(Date(it.wall))} ${it.name}" }))
  }

  fun drop() = synchronized(this) { heldFrames = emptyList(); heldPresses = emptyList() }

  /** Writes the clip (H.264 in MP4, plays anywhere): the "clip-ready" event says {path} or {error}. */
  fun save(dir: File) {
    val shots = synchronized(this) { heldFrames }
    val keys = synchronized(this) { heldPresses }
    Thread {
      val answer = JSONObject()
      try {
        if (shots.size < 2) throw IllegalStateException("nothing recorded")
        dir.mkdirs()
        val f = File(dir, "clip-new.mp4")
        encode(shots, keys, f)
        answer.put("path", f.absolutePath)
      } catch (e: Exception) {
        answer.put("error", e.message ?: e.javaClass.simpleName)
      }
      Bridge.emit("clip-ready", answer.toString())
    }.start()
  }

  private fun encode(shots: List<Frame>, keys: List<Press>, file: File) {
    val fmt = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, W, H).apply {
      setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
      setInteger(MediaFormat.KEY_BIT_RATE, 700_000)
      setInteger(MediaFormat.KEY_FRAME_RATE, 2)
      setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 5)
    }
    val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
    val muxer = MediaMuxer(file.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
    var started = false
    try {
      codec.configure(fmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
      codec.start()
      val info = MediaCodec.BufferInfo()
      val pic = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
      val c = Canvas(pic)
      val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 20f; isFakeBoldText = true }
      val back = Paint().apply { color = 0xCC000000.toInt() }
      val px = IntArray(W * H)
      val t0 = shots.first().at
      var track = -1
      var next = 0
      var ended = false
      val giveUp = SystemClock.elapsedRealtime() + 40_000
      while (true) {
        if (SystemClock.elapsedRealtime() > giveUp) throw IllegalStateException("the TV's encoder is stuck")
        if (!ended) {
          val i = codec.dequeueInputBuffer(20_000)
          if (i >= 0) {
            // One picture more at the end, so the last one stays up for a moment.
            if (next <= shots.size) {
              val s = shots[minOf(next, shots.size - 1)]
              c.drawColor(Color.BLACK)
              BitmapFactory.decodeByteArray(s.jpeg, 0, s.jpeg.size)?.let { c.drawBitmap(it, 0f, 0f, null); it.recycle() }
              val pressed = keys.filter { s.at - it.at in 0..1100 }.joinToString("  ") { it.name }
              if (pressed.isNotEmpty()) {
                val w = text.measureText(pressed)
                c.drawRoundRect(12f, H - 46f, 12f + w + 24f, H - 12f, 8f, 8f, back)
                c.drawText(pressed, 24f, H - 22f, text)
              }
              pic.getPixels(px, 0, W, 0, 0, W, H)
              yuv(px, codec.getInputImage(i) ?: throw IllegalStateException("no image"))
              val at = (s.at - t0 + if (next == shots.size) 900 else 0) * 1000
              codec.queueInputBuffer(i, 0, W * H * 3 / 2, at, 0)
              next++
            } else {
              codec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
              ended = true
            }
          }
        }
        val o = codec.dequeueOutputBuffer(info, 10_000)
        if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
          track = muxer.addTrack(codec.outputFormat)
          muxer.start()
          started = true
        } else if (o >= 0) {
          val buf = codec.getOutputBuffer(o)
          if (buf != null && info.size > 0 && started && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
            buf.position(info.offset)
            buf.limit(info.offset + info.size)
            muxer.writeSampleData(track, buf, info)
          }
          codec.releaseOutputBuffer(o, false)
          if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
        }
      }
    } finally {
      try { codec.stop() } catch (_: Exception) {}
      codec.release()
      try { if (started) muxer.stop() } catch (_: Exception) {}
      muxer.release()
    }
  }

  /** RGB to the encoder's planes, whatever their layout. */
  private fun yuv(px: IntArray, img: android.media.Image) {
    val (yp, up, vp) = img.planes
    val y = yp.buffer; val u = up.buffer; val v = vp.buffer
    for (j in 0 until H) for (i in 0 until W) {
      val p = px[j * W + i]
      val r = p shr 16 and 255; val g = p shr 8 and 255; val b = p and 255
      y.put(j * yp.rowStride + i * yp.pixelStride, (((66 * r + 129 * g + 25 * b + 128) shr 8) + 16).toByte())
      if (j and 1 == 0 && i and 1 == 0) {
        val at = j / 2
        u.put(at * up.rowStride + i / 2 * up.pixelStride, (((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128).toByte())
        v.put(at * vp.rowStride + i / 2 * vp.pixelStride, (((112 * r - 94 * g - 18 * b + 128) shr 8) + 128).toByte())
      }
    }
  }
}
