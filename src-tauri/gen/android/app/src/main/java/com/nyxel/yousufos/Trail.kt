package com.nyxel.yousufos

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import java.io.File
import java.io.FileOutputStream

/**
 * The steps of opening Live TV, each on the disk before it's taken. If the TV
 * locks up so badly that only the plug helps, the last line says where. When
 * both the app and its page still answer a while later, it's thrown away.
 */
object Trail {
  private const val CALM = 12_000L
  private val main = Handler(Looper.getMainLooper())
  private var out: FileOutputStream? = null
  private var began = 0L
  private var app: Context? = null
  /** Left behind by the last run ("" : it ended well). */
  @Volatile var previous = ""
    private set

  private fun file(c: Context) = File(c.filesDir, "trail.txt")

  fun start(c: Context) {
    if (app != null) return
    app = c.applicationContext
    try {
      val f = file(c)
      if (f.exists()) previous = f.readText().take(3000)
      f.delete()
    } catch (_: Exception) {
    }
  }

  private val calm = Runnable {
    // The page is another process: it has to answer too.
    val w = Bridge.main?.web
    if (w == null) end() else w.evaluateJavascript("1") { end() }
  }

  @Synchronized private fun end() {
    try { out?.close() } catch (_: Exception) {}
    out = null
    app?.let { file(it).delete() }
  }

  @Synchronized fun step(what: String) {
    val c = app ?: return
    val now = SystemClock.uptimeMillis()
    try {
      val o = out ?: FileOutputStream(file(c)).also { out = it; began = now }
      o.write("${now - began} ms: $what\n".toByteArray())
      o.fd.sync()
    } catch (_: Exception) {
    }
    main.removeCallbacks(calm)
    main.postDelayed(calm, CALM)
  }
}
