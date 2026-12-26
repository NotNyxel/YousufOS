package com.nyxel.yousufos

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.webkit.WebView
import android.webkit.WebViewRenderProcess
import android.webkit.WebViewRenderProcessClient
import org.json.JSONObject
import java.io.File

/**
 * YousufOS is the TV's home screen: if it stops responding, there's no other
 * button to get out with. So it's watched from the side. Twenty-five seconds without
 * an answer, and what it was doing is written down (for a bug report) and it's
 * started again.
 */
object Watch {
  private const val LIMIT = 25
  /** What's open that could be at fault ("livetv"), for the next start. */
  @Volatile var where = ""
  @Volatile private var running = false

  fun start(ctx: Context) {
    if (running) return
    running = true
    val app = ctx.applicationContext
    val main = Handler(Looper.getMainLooper())
    Thread({
      var answered = true
      var silent = 0
      while (true) {
        // Counted in this thread's own steps, so a TV that was asleep doesn't look stuck.
        try { Thread.sleep(1000) } catch (_: InterruptedException) { return@Thread }
        if (answered) {
          answered = false
          silent = 0
          main.post { answered = true }
        } else if (++silent >= LIMIT && !android.os.Debug.isDebuggerConnected()) {
          restart(app, "the TV screen", threads())
        }
      }
    }, "watch").apply { isDaemon = true }.start()
  }

  /** The page (its own process) can get stuck as well; Android says when it doesn't take a press. */
  fun web(v: WebView) {
    if (Build.VERSION.SDK_INT < 29) return
    v.webViewRenderProcessClient = object : WebViewRenderProcessClient() {
      private var since = 0L
      override fun onRenderProcessUnresponsive(view: WebView, renderer: WebViewRenderProcess?) {
        val now = SystemClock.uptimeMillis()
        if (since == 0L) since = now
        if (now - since >= LIMIT * 1000L) restart(view.context.applicationContext, "the page", threads())
      }
      override fun onRenderProcessResponsive(view: WebView, renderer: WebViewRenderProcess?) { since = 0L }
    }
  }

  private fun threads(): String {
    val main = Looper.getMainLooper().thread
    val all = Thread.getAllStackTraces()
    return (listOf(main) + all.keys.filter { it !== main && all[it]?.any { f -> f.className.startsWith("com.nyxel") } == true && it.name != "watch" })
      .joinToString("\n") { t -> "[${t.name}] ${t.state}\n" + (all[t] ?: t.stackTrace).take(28).joinToString("\n") { "  $it" } }
  }

  private fun file(ctx: Context) = File(ctx.filesDir, "last-hang.json")

  fun restart(ctx: Context, what: String, text: String) {
    try {
      file(ctx).writeText(JSONObject().put("at", System.currentTimeMillis()).put("what", what).put("where", where).put("text", text.take(6000)).toString())
      val i = Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      (ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager).set(AlarmManager.ELAPSED_REALTIME, SystemClock.elapsedRealtime() + 700,
        PendingIntent.getActivity(ctx, 77, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
    } catch (_: Throwable) {
    }
    android.os.Process.killProcess(android.os.Process.myPid())
  }

  fun last(ctx: Context): String = try { file(ctx).readText() } catch (_: Exception) { "" }
}
