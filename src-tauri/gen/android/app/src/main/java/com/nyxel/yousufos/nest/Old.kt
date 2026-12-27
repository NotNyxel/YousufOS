package com.nyxel.yousufos.nest

import android.content.Context
import android.webkit.WebView
import android.webkit.WebViewClient
import org.json.JSONObject
import java.io.File

/**
 * What versions before 4.5 kept inside the web engine: the family's year, its badges
 * and this TV's name at Jellyfin. Fetched once, a while after the first start, by a web
 * view nobody sees, which is gone again right after. A TV that never had them never makes one.
 */
object Old {
  fun bring(ctx: Context, a: App) {
    val notes = ctx.getSharedPreferences("nest", 0); if (notes.getBoolean("old", false)) return
    // (Noted before, not after: if it goes wrong, it doesn't go wrong every time.)
    notes.edit().putBoolean("old", true).commit()
    if (!File(ctx.applicationInfo.dataDir, "app_webview/Default/Local Storage").exists()) return
    try {
      val v = WebView(ctx); @Suppress("SetJavaScriptEnabled") v.settings.javaScriptEnabled = true; v.settings.domStorageEnabled = true
      fun over() { try { v.destroy() } catch (_: Throwable) {} }
      v.webViewClient = object : WebViewClient() { private var once = false
        override fun onPageFinished(w: WebView, url: String?) { if (once) return; once = true
          w.evaluateJavascript("(function(){var g=function(k){return localStorage.getItem('yousufos.'+k)||''};return {stats:g('stats'),device:g('jellyfin.device')}})()") { s -> try { took(JSONObject(s), a) } catch (_: Exception) {}; over() } } }
      v.loadDataWithBaseURL("http://tauri.localhost/", "<!doctype html><title>.</title>", "text/html", "utf-8", null)
      a.later("old", 20000) { over() }
    } catch (_: Throwable) {}
  }
  fun took(x: JSONObject, a: App) {
    android.util.Log.i("YousufOS", "from before: ${x.optString("stats").length} letters of statistics, a name ${x.optString("device").isNotEmpty()}")
    x.optString("stats").let { if (it.isNotEmpty()) a.fun_.take(JSONObject(it)) }
    x.optString("device").let { if (it.isNotEmpty() && a.o.str("jellyfin.device").isEmpty()) a.o.set("jellyfin.device", it) }
  }
}
