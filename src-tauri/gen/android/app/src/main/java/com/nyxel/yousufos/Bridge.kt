package com.nyxel.yousufos

import android.app.Activity
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.media.AudioManager
import android.media.tv.TvContract.Channels as TvCh
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Base64
import android.view.KeyEvent
import android.webkit.JavascriptInterface
import androidx.core.content.FileProvider
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File

/** Talks to the interface: events go in as window.__yaEmit(name, payload). */
object Bridge {
  @Volatile var main: MainActivity? = null
  @Volatile var player: PlayerActivity? = null
  /** The TV's own tuner (satellite) playing inside YousufOS. */
  @Volatile var tuner: TunerActivity? = null

  /** The TV's own screen for finding channels. */
  fun scan(act: Activity): Boolean {
    val tim = act.getSystemService(Context.TV_INPUT_SERVICE) as android.media.tv.TvInputManager
    val inputs = tim.tvInputList.filter { it.type == android.media.tv.TvInputInfo.TYPE_TUNER }
    val candidates = (inputs.sortedBy { if (it.id.contains("Satellite", true)) 0 else 1 }.mapNotNull { it.createSetupIntent() } +
      listOfNotNull(
        act.packageManager.getLeanbackLaunchIntentForPackage("com.mediatek.wwtv.tvcenter"),
        act.packageManager.getLaunchIntentForPackage("com.mediatek.wwtv.tvcenter"),
      ))
    for (i in candidates) {
      try {
        act.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return true
      } catch (_: Exception) {
      }
    }
    return false
  }

  fun emit(name: String, payloadJson: String) {
    val a = main ?: return
    a.runOnUiThread {
      // (Falcon Mode: there's nothing else.)
      if (com.nyxel.yousufos.nest.Host.view?.heard(name, payloadJson) == true) return@runOnUiThread
      a.web?.evaluateJavascript("window.__yaEmit&&window.__yaEmit(${JSONObject.quote(name)},$payloadJson)", null)
    }
  }

  // An arrow held down repeats 20 times a second. A page that needs longer than
  // that to draw a step would get further and further behind and keep moving
  // after the button is let go, so a repeat waits until the last step is on the screen.
  private var stepAt = 0L
  private var drawing = false
  fun arrow(key: String, repeat: Boolean) {
    val w = main?.web ?: return
    val now = android.os.SystemClock.uptimeMillis()
    if (repeat && (now - stepAt < 90 || (drawing && now - stepAt < 600))) return
    stepAt = now
    drawing = true
    val mine = now
    w.evaluateJavascript("window.__yaEmit&&window.__yaEmit('gamepad-key',${JSONObject.quote(key)})") {
      w.postVisualStateCallback(mine, object : android.webkit.WebView.VisualStateCallback() {
        override fun onComplete(id: Long) { if (id == stepAt) drawing = false }
      })
    }
  }

  /** A set-up remote button; kept if the interface isn't up yet. */
  @Volatile var pending = ""
  fun remoteAction(action: String) {
    if (main?.web == null && com.nyxel.yousufos.nest.Host.view == null) pending = action else emit("remote-action", JSONObject.quote(action))
  }

  // ---------------------------------------------------------- the Adhan
  // When the Adhan starts, whatever is playing is paused (the YousufOS player
  // stays open, paused; another app gets the remote's Pause key). When it
  // ends, the same video carries on: the player comes back, or the app that
  // was open is opened again and gets Play.
  @Volatile var mainResumed = false
  /** The last app YousufOS opened (YouTube, Netflix, Shahid...). */
  @Volatile var lastApp: String? = null
  /** True between the Adhan starting and finishing: the player pauses instead of closing. */
  @Volatile var adhanHold = false
  @Volatile private var heldAt = 0L
  @Volatile private var interruptedApp: String? = null
  /**
   * The channel or film that was on, to open again. Bringing YousufOS to the front
   * closes its own player (Android: a "singleTask" closes what lies on top of it),
   * so there's mostly nothing left to go back to.
   */
  private var again: Intent? = null
  /** What the player would have said when it closed: said once it really is over. */
  var left: Pair<String, String>? = null
  /** The player is on its way back: nothing else opens until then. */
  @Volatile var backUntil = 0L
  val comingBack get() = android.os.SystemClock.uptimeMillis() < backUntil
  private val main0 = android.os.Handler(android.os.Looper.getMainLooper())
  private fun itsOver() { val l = left; again = null; left = null; if (l != null) emit(l.first, l.second) }

  fun holdForAdhan(ctx: Context) {
    val now = System.currentTimeMillis()
    if (adhanHold && now - heldAt < 20 * 60_000) return
    adhanHold = true
    heldAt = now
    // Safety: if the Adhan screen never reports back, the player goes back to normal after 20 minutes.
    android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ if (adhanHold && heldAt == now) { adhanHold = false; itsOver() } }, 20 * 60_000L)
    val p = player
    val tu = tuner
    left = null
    again = p?.again() ?: tu?.again()
    if (p != null) {
      interruptedApp = null
      p.holdForAdhan()
    } else if (tu != null) {
      interruptedApp = null
      tu.holdForAdhan()
    } else if (!mainResumed) {
      // Another app is on screen: pause it.
      interruptedApp = lastApp
      mediaKey(ctx, KeyEvent.KEYCODE_MEDIA_PAUSE)
    } else {
      interruptedApp = null
    }
  }

  fun adhanDone(ctx: Context, resume: Boolean) {
    if (!adhanHold) return
    adhanHold = false
    val p = player
    val app = interruptedApp
    interruptedApp = null
    val tu = tuner
    val what = again
    if (p == null && tu == null && (what != null || left != null)) {
      // It was closed meanwhile: the same channel, or the film from where it was, opens anew.
      if (!resume || what == null) return itsOver()
      again = null; left = null
      backUntil = android.os.SystemClock.uptimeMillis() + 5000
      try {
        ctx.startActivity(what.addFlags(if (ctx is android.app.Activity) 0 else Intent.FLAG_ACTIVITY_NEW_TASK))
      } catch (_: Exception) {
        backUntil = 0
      }
      return
    }
    again = null
    if (tu != null) {
      if (!resume) {
        tu.finish(); return
      }
      try {
        ctx.startActivity((what ?: Intent(ctx, TunerActivity::class.java))
          .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
          .putExtra(TunerActivity.EXTRA_RESUME, true))
      } catch (_: Exception) {
      }
      return
    }
    if (p != null) {
      if (!resume) {
        p.finishQuietly(); return
      }
      try {
        ctx.startActivity((what ?: Intent(ctx, PlayerActivity::class.java))
          .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
          .putExtra(PlayerActivity.EXTRA_RESUME, true))
      } catch (_: Exception) {
      }
      return
    }
    if (!resume || app == null) return
    val pm = ctx.packageManager
    val i = pm.getLeanbackLaunchIntentForPackage(app) ?: pm.getLaunchIntentForPackage(app) ?: return
    try {
      ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: Exception) {
      return
    }
    // Give the app a moment to come back, then press Play for it.
    android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ mediaKey(ctx, KeyEvent.KEYCODE_MEDIA_PLAY) }, 2200)
  }

  private fun mediaKey(ctx: Context, code: Int) {
    try {
      val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
      am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
      am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
    } catch (_: Exception) {
    }
  }

  // ---------------------------------------------------------- updates
  /**
   * Android wants the person to confirm an update. Started from YousufOS's own
   * screen (Android blocks screens opened from the background, which is why
   * updates seemed to do nothing on some boxes), and the interface explains it.
   */
  fun confirmInstall(ctx: Context, confirm: Intent) {
    confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    Bridge.emit("update-confirm", "{}")
    val a = main
    if (a != null) {
      a.runOnUiThread {
        try {
          a.startActivity(confirm)
        } catch (e: Exception) {
          emit("update-failed", JSONObject().put("error", e.message ?: "confirm").put("code", "confirm").toString())
        }
      }
      return
    }
    try {
      ctx.startActivity(confirm)
    } catch (_: Exception) {
    }
  }

  /**
   * The TV's full settings. Asked for by name first: with the TV's own home
   * screen switched off, the general "open settings" request can go nowhere.
   */
  fun tvSettings(ctx: Context): Boolean {
    val pm = ctx.packageManager
    val tries = listOfNotNull(
      Intent().setClassName("com.android.tv.settings", "com.android.tv.settings.MainSettings"),
      Intent(Settings.ACTION_SETTINGS),
      pm.getLeanbackLaunchIntentForPackage("com.android.tv.settings"),
      pm.getLaunchIntentForPackage("com.android.tv.settings"),
      pm.getLaunchIntentForPackage("com.android.settings"),
    )
    for (i in tries) {
      try {
        ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return true
      } catch (_: Exception) {
      }
    }
    return false
  }

  /** YousufOS (or its player) in front of whatever else is on screen. */
  fun toFront(ctx: Context) {
    val i = Intent(ctx, MainActivity::class.java)
      .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
    try {
      ctx.startActivity(i)
    } catch (_: Exception) {
    }
  }
}

/** window.YousufAndroid in the interface. Every method returns quickly; results are strings. */
class JsApi(private val act: MainActivity) {
  fun ctx(): Context = act
  private val pm: PackageManager get() = act.packageManager
  private val icons = HashMap<String, String>()

  private fun ui(f: () -> Unit) = act.runOnUiThread(f)

  @JavascriptInterface
  fun info(): String {
    val pi = pm.getPackageInfo(act.packageName, 0)
    return JSONObject()
      .put("sdk", Build.VERSION.SDK_INT)
      .put("release", Build.VERSION.RELEASE)
      .put("model", "${Build.MANUFACTURER} ${Build.MODEL}".trim())
      .put("version", pi.versionName ?: "")
      .put("overlay", canDrawOverlays())
      .put("installs", if (Build.VERSION.SDK_INT >= 26) pm.canRequestPackageInstalls() else true)
      .toString()
  }

  private fun canDrawOverlays() = Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(act)

  // ------------------------------------------------------------- remote
  /**
   * Which buttons the TV's remotes (and any controller) have, so the interface
   * only mentions buttons that exist: {name, color, channel, menu, info, media, numbers, gamepad}.
   */
  @JavascriptInterface
  fun remote(): String {
    var color = false; var channel = false; var menu = false; var info = false
    var media = false; var numbers = false; var gamepad = false
    val names = ArrayList<String>()
    for (id in android.view.InputDevice.getDeviceIds()) {
      val d = android.view.InputDevice.getDevice(id) ?: continue
      if (d.isVirtual) continue
      val src = d.sources
      val pad = (src and android.view.InputDevice.SOURCE_GAMEPAD) == android.view.InputDevice.SOURCE_GAMEPAD ||
        (src and android.view.InputDevice.SOURCE_JOYSTICK) == android.view.InputDevice.SOURCE_JOYSTICK
      val keys = (src and android.view.InputDevice.SOURCE_KEYBOARD) == android.view.InputDevice.SOURCE_KEYBOARD ||
        (src and android.view.InputDevice.SOURCE_DPAD) == android.view.InputDevice.SOURCE_DPAD
      if (!keys && !pad) continue
      if (pad) gamepad = true
      val has = d.hasKeys(KeyEvent.KEYCODE_PROG_RED, KeyEvent.KEYCODE_CHANNEL_UP, KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_INFO,
        KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_5, KeyEvent.KEYCODE_DPAD_CENTER)
      // Only devices that look like a remote (they have OK / centre).
      if (!has[6] && !pad) continue
      if (has[0]) color = true
      if (has[1]) channel = true
      if (has[2]) menu = true
      if (has[3]) info = true
      if (has[4]) media = true
      if (has[5]) numbers = true
      names.add(d.name)
    }
    return JSONObject().put("name", names.joinToString(", ")).put("color", color).put("channel", channel).put("menu", menu)
      .put("info", info).put("media", media).put("numbers", numbers).put("gamepad", gamepad).toString()
  }

  // ------------------------------------------------------------- apps
  private fun launchables(): List<ResolveInfo> {
    val seen = HashSet<String>()
    val out = ArrayList<ResolveInfo>()
    for (cat in listOf(Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER)) {
      val q = Intent(Intent.ACTION_MAIN).addCategory(cat)
      @Suppress("DEPRECATION")
      for (ri in pm.queryIntentActivities(q, 0)) {
        val p = ri.activityInfo.packageName
        if (p == act.packageName || !seen.add(p)) continue
        out.add(ri)
      }
    }
    return out
  }

  /** Installed apps: [{pkg, label, tv}] (tv: made for the TV remote). */
  @JavascriptInterface
  fun apps(): String {
    val tvPkgs = HashSet<String>()
    @Suppress("DEPRECATION")
    pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER), 0)
      .forEach { tvPkgs.add(it.activityInfo.packageName) }
    val arr = JSONArray()
    for (ri in launchables()) {
      val p = ri.activityInfo.packageName
      arr.put(JSONObject().put("pkg", p).put("label", ri.loadLabel(pm).toString()).put("tv", tvPkgs.contains(p)))
    }
    return arr.toString()
  }

  /** The app's TV banner (or icon) as a data: URL; "" if there is none. */
  @JavascriptInterface
  fun appImage(pkg: String): String {
    icons[pkg]?.let { return it }
    val out = try {
      val ai = pm.getApplicationInfo(pkg, 0)
      val banner: Drawable? = pm.getApplicationBanner(ai)
        ?: pm.getLeanbackLaunchIntentForPackage(pkg)?.let { i -> pm.getActivityBanner(i) }
      val d = banner ?: pm.getApplicationIcon(ai)
      val (w, h) = if (banner != null) 320 to 180 else 192 to 192
      "data:image/png;base64," + Base64.encodeToString(png(d, w, h), Base64.NO_WRAP) + "#" + (if (banner != null) "banner" else "icon")
    } catch (_: Exception) {
      ""
    }
    icons[pkg] = out
    return out
  }

  private fun png(d: Drawable, w: Int, h: Int): ByteArray {
    val bmp = if (d is BitmapDrawable && d.bitmap != null) Bitmap.createScaledBitmap(d.bitmap, w, h, true) else {
      val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
      val c = Canvas(b)
      d.setBounds(0, 0, w, h)
      d.draw(c)
      b
    }
    val bos = ByteArrayOutputStream()
    bmp.compress(Bitmap.CompressFormat.PNG, 100, bos)
    return bos.toByteArray()
  }

  @JavascriptInterface
  fun launch(pkg: String): Boolean {
    val i = pm.getLeanbackLaunchIntentForPackage(pkg) ?: pm.getLaunchIntentForPackage(pkg) ?: return false
    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    return try {
      act.startActivity(i)
      Bridge.lastApp = pkg
      true
    } catch (_: Exception) {
      false
    }
  }

  @JavascriptInterface
  fun installed(pkg: String): Boolean = try {
    pm.getApplicationInfo(pkg, 0); true
  } catch (_: Exception) {
    false
  }

  /** Google Play: an app's page (pkg) or a search. */
  @JavascriptInterface
  fun store(pkg: String, query: String): Boolean {
    val market = if (pkg.isNotEmpty()) "market://details?id=$pkg" else "market://search?q=${Uri.encode(query)}&c=apps"
    val web = if (pkg.isNotEmpty()) "https://play.google.com/store/apps/details?id=$pkg" else "https://play.google.com/store/search?q=${Uri.encode(query)}&c=apps"
    for (u in listOf(market, web)) {
      try {
        act.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return true
      } catch (_: Exception) {
      }
    }
    return false
  }

  @JavascriptInterface
  fun openUrl(url: String): Boolean = try {
    act.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true
  } catch (_: Exception) {
    false
  }

  private val pages = mapOf(
    "network" to listOf(Settings.ACTION_WIFI_SETTINGS, Settings.ACTION_WIRELESS_SETTINGS),
    "picture" to listOf(Settings.ACTION_DISPLAY_SETTINGS),
    "sound" to listOf(Settings.ACTION_SOUND_SETTINGS),
    "bluetooth" to listOf(Settings.ACTION_BLUETOOTH_SETTINGS),
    "accounts" to listOf(Settings.ACTION_SYNC_SETTINGS),
    "applist" to listOf(Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS, Settings.ACTION_APPLICATION_SETTINGS),
    "storage" to listOf(Settings.ACTION_INTERNAL_STORAGE_SETTINGS),
    "date" to listOf(Settings.ACTION_DATE_SETTINGS),
    "language" to listOf(Settings.ACTION_LOCALE_SETTINGS),
    "keyboard" to listOf(Settings.ACTION_INPUT_METHOD_SETTINGS),
    "accessibility" to listOf(Settings.ACTION_ACCESSIBILITY_SETTINGS),
    "security" to listOf(Settings.ACTION_SECURITY_SETTINGS, Settings.ACTION_PRIVACY_SETTINGS),
    "dream" to listOf(Settings.ACTION_DREAM_SETTINGS, Settings.ACTION_BATTERY_SAVER_SETTINGS),
    "about" to listOf(Settings.ACTION_DEVICE_INFO_SETTINGS),
  )

  /** The settings pages this TV really has, for Settings -> TV: ["network", ...]. */
  @JavascriptInterface
  fun settingsPages(): String = JSONArray(pages.filterValues { l ->
    l.any { a ->
      // Android TV answers some with an empty stand-in ("frameworkpackagestubs"): not a real page.
      pm.resolveActivity(Intent(a), 0)?.activityInfo?.packageName?.let { !it.contains("stub", true) } == true
    }
  }.keys).toString()

  /** The TV's own settings ("" = main page, "overlay", "installs", "apps", or one of `pages`). */
  @JavascriptInterface
  fun openSettings(which: String): Boolean {
    if (which.isEmpty()) return Bridge.tvSettings(act)
    val pkgUri = Uri.parse("package:${act.packageName}")
    val page = pages[which]
    val intents = if (page != null) page.filter { pm.resolveActivity(Intent(it), 0)?.activityInfo?.packageName?.contains("stub", true) == false }.map { Intent(it) } else when (which) {
      "overlay" -> listOf(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, pkgUri), Intent(Settings.ACTION_SETTINGS))
      "installs" -> if (Build.VERSION.SDK_INT >= 26) listOf(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, pkgUri), Intent(Settings.ACTION_SECURITY_SETTINGS)) else listOf(Intent(Settings.ACTION_SECURITY_SETTINGS))
      "apps" -> listOf(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkgUri))
      else -> listOf(Intent(Settings.ACTION_SETTINGS))
    }
    for (i in intents) {
      try {
        act.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return true
      } catch (_: Exception) {
      }
    }
    return which != "apps" && Bridge.tvSettings(act)
  }

  // ------------------------------------------------------------- player
  /** Plays in the YousufOS player. Returns its id. */
  @JavascriptInterface
  fun play(json: String): Int {
    val id = (System.currentTimeMillis() % 1_000_000_000).toInt()
    val req = JSONObject(json).put("pid", id)
    ui {
      Bridge.player?.finishQuietly()
      Preview.hide()
      act.startActivity(Intent(act, PlayerActivity::class.java).putExtra("req", req.toString()))
    }
    return id
  }

  /** mpv-style commands: quit · seek <s> absolute · set pause yes|no · cycle pause · show-text <msg> <ms> */
  @JavascriptInterface
  fun playerCommand(json: String) {
    val args = JSONArray(json)
    ui { Bridge.player?.command(args) }
  }

  @JavascriptInterface
  fun playerOpen(): Boolean = Bridge.player != null || Bridge.tuner != null

  // ------------------------------------------------------------- the TV's own tuner (satellite dish)
  private val tvListings = "android.permission.READ_TV_LISTINGS"

  private fun tvAllowed() = Build.VERSION.SDK_INT < 23 || act.checkSelfPermission(tvListings) == android.content.pm.PackageManager.PERMISSION_GRANTED

  /**
   * The channels the TV scanned with its own tuner:
   * [{id, input, kind: satellite|cable|antenna|tuner, number, name, radio, type}],
   * or {"error": "permission" | "none" | message}.
   */
  @JavascriptInterface
  fun tvChannels(): String {
    if (!act.packageManager.hasSystemFeature("android.software.live_tv")) return JSONObject().put("error", "none").toString()
    if (!tvAllowed()) return JSONObject().put("error", "permission").toString()
    return try {
      val tim = act.getSystemService(Context.TV_INPUT_SERVICE) as android.media.tv.TvInputManager
      val tuners = tim.tvInputList.filter { it.type == android.media.tv.TvInputInfo.TYPE_TUNER }.map { it.id }.toSet()
      val arr = JSONArray()
      act.contentResolver.query(
        TvCh.CONTENT_URI,
        arrayOf(TvCh._ID, TvCh.COLUMN_INPUT_ID, TvCh.COLUMN_DISPLAY_NUMBER, TvCh.COLUMN_DISPLAY_NAME, TvCh.COLUMN_SERVICE_TYPE, TvCh.COLUMN_TYPE,
          TvCh.COLUMN_SERVICE_ID, TvCh.COLUMN_TRANSPORT_STREAM_ID, TvCh.COLUMN_ORIGINAL_NETWORK_ID),
        null, null, null,
      )?.use { c ->
        while (c.moveToNext()) {
          val input = c.getString(1) ?: continue
          // Only the tuner's channels (not channels apps like YouTube add to the TV's guide).
          if (tuners.isNotEmpty() && input !in tuners && !input.startsWith("com.mediatek.tvinput/.tuner")) continue
          val type = c.getString(5) ?: ""
          if (type == "TYPE_PREVIEW") continue // rows of suggestions for the TV's own home screen
          val kind = when {
            input.contains("Satellite", true) || type.contains("_S") -> "satellite"
            input.contains("Cable", true) || type.contains("_C") -> "cable"
            input.contains("Analog", true) || type.contains("_T") || type.contains("ATSC") || type == TvCh.TYPE_PAL || type == TvCh.TYPE_SECAM -> "antenna"
            else -> "tuner"
          }
          arr.put(JSONObject()
            .put("id", c.getLong(0))
            .put("input", input)
            .put("kind", kind)
            .put("number", c.getString(2) ?: "")
            .put("name", (c.getString(3) ?: "").trim())
            .put("radio", c.getString(4) == TvCh.SERVICE_TYPE_AUDIO)
            .put("data", c.getString(4) == TvCh.SERVICE_TYPE_OTHER)
            .put("type", type)
            .put("sid", c.getInt(6)).put("ts", c.getInt(7)).put("on", c.getInt(8)))
        }
      }
      arr.toString()
    } catch (e: SecurityException) {
      JSONObject().put("error", "permission").toString()
    } catch (e: Exception) {
      JSONObject().put("error", e.message ?: "error").toString()
    }
  }

  /** Asks to read the TV's channel list (Android's own Allow/Deny box). Answer: the "tv-permission" event. */
  @JavascriptInterface
  fun tvPermission() = ui {
    if (tvAllowed()) Bridge.emit("tv-permission", JSONObject().put("granted", true).toString())
    else if (Build.VERSION.SDK_INT >= 23) act.requestPermissions(arrayOf(tvListings), 7301)
  }

  /** What's on now and next: ids [1, 2...]; the answer is the "tv-programs" event {id: {now, start, end, next, nextAt}}. */
  @JavascriptInterface
  fun tvPrograms(json: String) {
    val a = JSONArray(json)
    val ids = (0 until a.length()).map { a.getLong(it) }
    Epg.load(act, ids) {
      val out = JSONObject()
      for (id in ids) Epg.get(id)?.let { out.put(id.toString(), JSONObject().put("now", it.now).put("start", it.start).put("end", it.end).put("next", it.next).put("nextAt", it.nextAt)) }
      Bridge.emit("tv-programs", out.toString())
    }
  }

  /** Memory the TV has left, in MB (the speed test). */
  @JavascriptInterface
  fun freeMemory(): Int {
    val m = android.app.ActivityManager.MemoryInfo()
    (act.getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager).getMemoryInfo(m)
    return (m.availMem / 1_048_576).toInt()
  }

  /** Milliseconds since the TV started (a restart, or just YousufOS opening again?). */
  @JavascriptInterface
  fun upTime(): Double = android.os.SystemClock.elapsedRealtime().toDouble()

  /** Settings: every button is reported ("remote-seen") as it's pressed, with its codes. */
  @JavascriptInterface
  fun testKeys(on: Boolean) {
    Keys.testing = on
  }

  /**
   * The Live TV page as a native screen (TunerActivity + Browse). o: see Browse, and
   * {all, groups} as in tunerPlay. Its answers: browse-source, browse-category,
   * browse-hide, tuner-fav, player-fav, and browse-closed {to} at the end.
   */
  @JavascriptInterface
  fun tvBrowse(json: String) {
    val o = JSONObject(json)
    val every = o.optJSONArray("all") ?: JSONArray()
    val all = every.toString()
    val groups = o.optJSONArray("groups")?.toString() ?: "[]"
    o.remove("all"); o.remove("groups")
    o.optJSONObject("ground")?.let { Backdrop.set(act, it) }
    Watch.where = "livetv"
    ui {
      if (!Bridge.mainResumed || Bridge.tuner != null || Bridge.player != null || Bridge.comingBack) {
        Bridge.emit("browse-closed", JSONObject().put("to", "gone").toString())
        return@ui
      }
      TunerActivity.all = all
      TunerActivity.groups = groups
      TunerActivity.browseAll = every
      TunerActivity.browseWith = o
      Preview.then {
        act.startActivity(Intent(act, TunerActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION))
        @Suppress("DEPRECATION")
        act.overridePendingTransition(0, 0)
      }
    }
  }

  /** The wallpaper behind native screens is here already. */
  @JavascriptInterface
  fun hasGround(key: String): Boolean = key.isNotEmpty() && Backdrop.key == key

  /** A step of opening Live TV, kept on the disk until it has gone well (Trail.kt). */
  @JavascriptInterface
  fun trail(what: String) = Trail.step(what)

  /** The steps the last run never got past; "" if it ended well. */
  @JavascriptInterface
  fun lastTrail(): String = Trail.previous

  /** What YousufOS was doing when it last stopped responding (Watch.kt): {at, where, text} or "". */
  @JavascriptInterface
  fun lastHang(): String = Watch.last(act)

  /** One category's channels for it: {id, channels: [...] | null (still loading), text, action}. */
  @JavascriptInterface
  fun tvBrowseList(json: String) {
    val o = JSONObject(json)
    val a = o.optJSONArray("channels")
    val l = a?.let { x -> (0 until x.length()).map { x.getJSONObject(it) } }
    ui { Bridge.tuner?.browsePut(o.optString("id"), l, o.optString("text"), o.optString("action")) }
  }

  /** More categories, or logos, than when it was opened: {sources, all}. */
  @JavascriptInterface
  fun tvBrowseSources(json: String) {
    val o = JSONObject(json)
    val all = o.optJSONArray("all") ?: JSONArray()
    TunerActivity.all = all.toString()
    ui { Bridge.tuner?.browseSources(o.optJSONArray("sources") ?: JSONArray(), all) }
  }

  // ---- Falcon Mode (nest/Host.kt): then there's no web version, and this one only knows how to get there
  /** YousufOS starts again, as the settings say now. */
  @JavascriptInterface fun restart() = ui { com.nyxel.yousufos.nest.Host.rested(act); com.nyxel.yousufos.nest.Host.restart(act) }
  /** False: it stopped YousufOS twice, so it isn't used until it's switched on again. */
  @JavascriptInterface fun nestOk(): Boolean = !com.nyxel.yousufos.nest.Host.tired(act)

  /** The interface went to another page. */
  @JavascriptInterface
  fun tvBrowseClose() = ui { Bridge.tuner?.browseClose() }

  /** A short message over the satellite channel ("added to favourites"). */
  @JavascriptInterface
  fun tunerMessage(text: String) = ui { Bridge.tuner?.message(text) }

  /** The person's own button functions (Settings, Phone & Remote): {"k183": "livetv", "s455": "apps"}. */
  @JavascriptInterface
  fun setRemoteKeys(json: String) = Keys.set(act.applicationContext, json)

  /** Do set-up buttons work over other apps too? (KeyService) */
  @JavascriptInterface
  fun keyServiceOn(): Boolean = KeyService.running

  /** Switches that on; false: Android wants it done in its Accessibility settings (or adb). */
  @JavascriptInterface
  fun keyServiceEnable(): Boolean {
    act.getSharedPreferences("remote", 0).edit().putBoolean("keysOff", false).apply()
    return KeyService.enable(act)
  }

  /** Off, and it stays off (see MainActivity.keepKeys). */
  @JavascriptInterface
  fun keyServiceDisable() {
    act.getSharedPreferences("remote", 0).edit().putBoolean("keysOff", true).apply()
    KeyService.disable()
  }

  /** A button pressed while YousufOS was starting. */
  @JavascriptInterface
  fun pendingAction(): String {
    val a = Bridge.pending
    Bridge.pending = ""
    return a
  }

  /** Waits for the next button and reports it ("remote-learn") instead of using it. */
  @JavascriptInterface
  fun learnKey(on: Boolean) {
    Keys.learning = on
  }

  /** Opens the TV's channel scan for the satellite tuner (or its TV app). */
  @JavascriptInterface
  fun tvSetup(): Boolean = Bridge.scan(act)

  /** Plays the TV's own channels full screen: list [{id, input, number, name}], starting at index. */
  @JavascriptInterface
  fun tunerPlay(listJson: String, index: Int, labelsJson: String, allJson: String, groupsJson: String) = ui {
    TunerActivity.all = allJson
    TunerActivity.groups = groupsJson
    Bridge.player?.finishQuietly()
    Preview.then {
      act.startActivity(Intent(act, TunerActivity::class.java)
        .putExtra(TunerActivity.EXTRA_LIST, listJson)
        .putExtra(TunerActivity.EXTRA_INDEX, index)
        .putExtra(TunerActivity.EXTRA_LABELS, labelsJson))
    }
  }

  /** The small live picture on the Live TV page (Preview.kt). */
  @JavascriptInterface
  fun previewShow(json: String) = ui { Preview.show(act, JSONObject(json)) }
  @JavascriptInterface
  fun previewHide() = ui { Preview.hide() }

  @JavascriptInterface
  fun pipStart(json: String): String {
    if (!canDrawOverlays()) return "overlay"
    ui { Pip.start(act.applicationContext, JSONObject(json)) }
    return ""
  }

  @JavascriptInterface
  fun pipStop() = ui { Pip.stop() }

  @JavascriptInterface
  fun pipRunning(): Boolean = Pip.running

  // ------------------------------------------------------------- remote, volume, front
  /** A phone-remote button: pressed in YousufOS or its player. */
  @JavascriptInterface
  fun key(name: String) {
    if (name == "volup" || name == "voldown") {
      volume(if (name == "volup") 1 else -1); return
    }
    if (name == "home") {
      Bridge.toFront(act); Bridge.emit("go-home", "{}"); return
    }
    if (name == "mute") {
      val am = act.getSystemService(Context.AUDIO_SERVICE) as AudioManager
      if (Build.VERSION.SDK_INT >= 23) am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_TOGGLE_MUTE, AudioManager.FLAG_SHOW_UI)
      return
    }
    val code = Keys.fromRemote(name) ?: return
    // Another app is open (YouTube, Netflix...): YousufOS can only press the main buttons there.
    if (front() == "other") {
      if (code == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) {
        val am = act.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
      } else ui { KeyService.press(name) }
      return
    }
    ui {
      val target: Activity = Bridge.player ?: Bridge.tuner ?: act
      target.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
      target.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
    }
  }

  /** What's in front: "main" (YousufOS), "player", "tuner" or "other" (another app). */
  @JavascriptInterface
  fun front(): String = when {
    Bridge.player != null -> "player"
    Bridge.tuner != null -> "tuner"
    Bridge.mainResumed -> "main"
    else -> "other"
  }

  /** Can the phone's arrows and OK be used in other apps? (Android 13, with the button service on.) */
  @JavascriptInterface
  fun pressesElsewhere(): Boolean = Build.VERSION.SDK_INT >= 33 && KeyService.running

  /**
   * A small picture of what YousufOS shows, for a paired phone:
   * {image} or {error}. The video itself comes out black, and other apps can't be seen.
   */
  @JavascriptInterface
  fun screenshot(): String {
    val fail = { why: String -> JSONObject().put("error", why).toString() }
    if (Build.VERSION.SDK_INT < 26) return fail("This TV's Android is too old for this.")
    val top: android.app.Activity = Bridge.player ?: Bridge.tuner ?: if (Bridge.mainResumed) act else return fail("Another app is open on the TV, so its screen can't be shown.")
    val w = top.window
    val v = w.peekDecorView()
    if (v == null || v.width == 0) return fail("Nothing to show yet.")
    val bmp = android.graphics.Bitmap.createBitmap(960, maxOf(1, 960 * v.height / v.width), android.graphics.Bitmap.Config.ARGB_8888)
    val done = java.util.concurrent.CountDownLatch(1)
    var ok = false
    try {
      android.view.PixelCopy.request(w, bmp, { r -> ok = r == android.view.PixelCopy.SUCCESS; done.countDown() }, android.os.Handler(android.os.Looper.getMainLooper()))
      done.await(4, java.util.concurrent.TimeUnit.SECONDS)
    } catch (_: Exception) {
    }
    if (!ok) return fail("The picture couldn't be taken. Try again.")
    val out = java.io.ByteArrayOutputStream()
    bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 72, out)
    return JSONObject().put("image", android.util.Base64.encodeToString(out.toByteArray(), android.util.Base64.NO_WRAP)).toString()
  }

  // ------------------------------------------------------------- the last 30 seconds, for a bug report
  @JavascriptInterface
  fun clipOn(on: Boolean) = ui { Recorder.set(on) }

  /** Something private is on screen (a PIN, a password): nothing is kept meanwhile. */
  @JavascriptInterface
  fun clipHide(on: Boolean) { Recorder.hidden = on }

  @JavascriptInterface
  fun clipFreeze(): String = Recorder.freeze().toString()

  @JavascriptInterface
  fun clipSave() = Recorder.save(java.io.File(act.cacheDir, "reports"))

  @JavascriptInterface
  fun clipDrop() = Recorder.drop()

  private fun speech(lang: String) = Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
    .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
    .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, lang)
  /** Does this TV have a window that listens (Google's, with the remote's microphone)? */
  @JavascriptInterface
  fun canSpeak(): Boolean = speech("en-US").resolveActivity(act.packageManager) != null
  /** Opens it; the "spoken" event has what was heard. */
  @JavascriptInterface
  fun speak(lang: String) = ui {
    try {
      @Suppress("DEPRECATION")
      act.startActivityForResult(speech(lang), 7302)
    } catch (_: Exception) {
      Bridge.emit("spoken", "{}")
    }
  }

  /** Is the TV's screen on? (YousufOS keeps running in standby.) */
  @JavascriptInterface
  fun screenOn(): Boolean = (act.getSystemService(Context.POWER_SERVICE) as android.os.PowerManager).isInteractive

  /** An emoji from a phone, floating up over the channel or film that's on. */
  @JavascriptInterface
  fun react(emoji: String, name: String) = ui {
    val a: Activity = Bridge.player ?: Bridge.tuner ?: return@ui
    val root = a.window.decorView as? android.view.ViewGroup ?: return@ui
    if (root.findViewsWithText("react").size > 14) return@ui
    val d = a.resources.displayMetrics
    val v = android.widget.TextView(a).apply {
      tag = "react"
      text = if (name.isEmpty()) emoji else "$emoji\n$name"
      gravity = android.view.Gravity.CENTER
      setTextColor(android.graphics.Color.WHITE)
      setShadowLayer(8f, 0f, 2f, android.graphics.Color.BLACK)
      val s = android.text.SpannableString(text)
      s.setSpan(android.text.style.RelativeSizeSpan(3.2f), 0, emoji.length, 0)
      text = s
      textSize = 15f
      alpha = 0f
    }
    val lp = android.widget.FrameLayout.LayoutParams(-2, -2, android.view.Gravity.BOTTOM or android.view.Gravity.END)
    lp.marginEnd = (d.widthPixels * (0.05 + Math.random() * 0.24)).toInt()
    lp.bottomMargin = d.heightPixels / 14
    root.addView(v, lp)
    v.animate().alpha(1f).translationY(-d.heightPixels * 0.18f).setDuration(700).withEndAction {
      v.animate().alpha(0f).translationY(-d.heightPixels * 0.62f).setDuration(2600).withEndAction { root.removeView(v) }.start()
    }.start()
  }
  private fun android.view.ViewGroup.findViewsWithText(t: String) = (0 until childCount).map { getChildAt(it) }.filter { it.tag == t }

  /** Volume up/down (shows the TV's own volume bar). Returns the level 0-100. */
  @JavascriptInterface
  fun volume(step: Int): Int {
    val am = act.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    if (step != 0) am.adjustStreamVolume(AudioManager.STREAM_MUSIC, if (step > 0) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
    val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
    return am.getStreamVolume(AudioManager.STREAM_MUSIC) * 100 / max
  }

  @JavascriptInterface
  fun mute(on: Boolean) {
    val am = act.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    if (Build.VERSION.SDK_INT >= 23) am.adjustStreamVolume(AudioManager.STREAM_MUSIC, if (on) AudioManager.ADJUST_MUTE else AudioManager.ADJUST_UNMUTE, 0)
  }

  @JavascriptInterface
  fun toFront() {
    Pip.stop()
    Bridge.toFront(act)
  }

  @JavascriptInterface
  fun keepScreenOn(on: Boolean) = ui {
    if (on) act.window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    else act.window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
  }

  // ------------------------------------------------------------- the Adhan
  /** The Adhan is starting: pause what's playing (see Bridge.holdForAdhan). */
  @JavascriptInterface
  fun adhanBegin() = ui {
    Pip.stop()
    Bridge.holdForAdhan(act.applicationContext)
    Bridge.toFront(act)
  }

  /** The Adhan (and dua) finished: carry on with what was playing, or close it. */
  @JavascriptInterface
  fun adhanDone(resume: Boolean) = ui { Bridge.adhanDone(act, resume) }

  // ------------------------------------------------------------- speech (dua voices)
  private var tts: android.speech.tts.TextToSpeech? = null
  private var ttsReady = false

  private fun withTts(then: () -> Unit) {
    val t = tts
    if (t != null) {
      if (ttsReady) then()
      return
    }
    tts = android.speech.tts.TextToSpeech(act.applicationContext) { status ->
      ttsReady = status == android.speech.tts.TextToSpeech.SUCCESS
      tts?.setOnUtteranceProgressListener(object : android.speech.tts.UtteranceProgressListener() {
        override fun onStart(id: String?) {}
        override fun onDone(id: String?) = Bridge.emit("tts-done", JSONObject().put("id", id ?: "").toString())
        @Deprecated("old API")
        override fun onError(id: String?) = Bridge.emit("tts-done", JSONObject().put("id", id ?: "").put("error", true).toString())
      })
      if (ttsReady) then()
      else Bridge.emit("tts-voices", "[]")
    }
  }

  /** Arabic voices the TV can speak with; the answer arrives as the "tts-voices" event: [{id, name}]. */
  @JavascriptInterface
  fun ttsVoices() = ui {
    withTts {
      val arr = JSONArray()
      try {
        tts?.voices?.filter { it.locale.language == "ar" || it.locale.language == "ara" }?.sortedBy { it.name }?.forEach { v ->
          val net = v.isNetworkConnectionRequired
          arr.put(JSONObject().put("id", v.name).put("name", v.locale.displayCountry.ifEmpty { v.locale.displayLanguage } + " · " + v.name + (if (net) " (online)" else "")))
        }
      } catch (_: Exception) {
      }
      Bridge.emit("tts-voices", arr.toString())
    }
  }

  /** Reads text aloud with one of those voices ("" = the TV's default Arabic voice). */
  @JavascriptInterface
  fun ttsSpeak(text: String, voice: String, rate: Float, id: String) = ui {
    withTts {
      val t = tts ?: return@withTts
      t.language = java.util.Locale.forLanguageTag("ar")
      if (voice.isNotEmpty()) t.voices?.firstOrNull { it.name == voice }?.let { t.voice = it }
      t.setSpeechRate(if (rate > 0f) rate else 0.85f)
      t.speak(text, android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, id)
    }
  }

  @JavascriptInterface
  fun ttsStop() = ui { tts?.stop() }

  // ------------------------------------------------------------- prayer-time alarms
  /** [{at: epoch ms, kind}] - YousufOS comes to the front at these times. */
  @JavascriptInterface
  fun setAlarms(json: String) {
    val am = act.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    val list = JSONArray(json)
    for (i in 0 until AlarmReceiver.SLOTS) {
      val pi = AlarmReceiver.pending(act, i, null, PendingIntent.FLAG_NO_CREATE)
      if (pi != null) am.cancel(pi)
    }
    for (i in 0 until minOf(list.length(), AlarmReceiver.SLOTS)) {
      val o = list.getJSONObject(i)
      val at = o.getLong("at")
      if (at < System.currentTimeMillis()) continue
      val pi = AlarmReceiver.pending(act, i, o.optString("kind", "adhan"), PendingIntent.FLAG_UPDATE_CURRENT)!!
      try {
        if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        else am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
      } catch (_: SecurityException) {
        am.set(AlarmManager.RTC_WAKEUP, at, pi)
      }
    }
  }

  // ------------------------------------------------------------- updates
  /**
   * Installs a downloaded YousufOS .apk with Android's package installer.
   * On Android 12+ (once YousufOS is its own installer, which the install
   * script sets up) it updates without asking; otherwise Android shows its
   * "Update this app?" screen.
   */
  /**
   * Can YousufOS update itself? {allowed, restricted, silent, sdk}
   * allowed: "Install unknown apps" is on for YousufOS; restricted: the TV
   * blocks unknown apps for everyone (its own security setting); silent:
   * updates install without a confirmation screen (Android 12+).
   */
  @JavascriptInterface
  fun installStatus(): String {
    val um = act.getSystemService(Context.USER_SERVICE) as android.os.UserManager
    val restricted = um.hasUserRestriction(android.os.UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES) ||
      (Build.VERSION.SDK_INT >= 29 && um.hasUserRestriction(android.os.UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES_GLOBALLY))
    val allowed = if (Build.VERSION.SDK_INT >= 26) pm.canRequestPackageInstalls() else {
      @Suppress("DEPRECATION")
      Settings.Secure.getInt(act.contentResolver, Settings.Secure.INSTALL_NON_MARKET_APPS, 0) == 1
    }
    val installer = try {
      if (Build.VERSION.SDK_INT >= 30) pm.getInstallSourceInfo(act.packageName).installingPackageName else {
        @Suppress("DEPRECATION")
        pm.getInstallerPackageName(act.packageName)
      }
    } catch (_: Exception) {
      null
    }
    return JSONObject().put("allowed", allowed && !restricted).put("restricted", restricted).put("sdk", Build.VERSION.SDK_INT)
      .put("silent", Build.VERSION.SDK_INT >= 31 && installer == act.packageName).put("installer", installer ?: "").toString()
  }

  /**
   * The other way to install an update: Android's classic "Install" screen
   * (works on boxes whose installer ignores the normal way, e.g. some Xiaomi).
   */
  @JavascriptInterface
  fun installApkScreen(path: String): String = screen(path)

  /**
   * YousufOS closes while it's replaced, and Android then shows whatever was used before it
   * (Shahid opened "on its own" once). The TV's home screen goes in between first.
   */
  private fun behind() {
    val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    val who = pm.resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName ?: return
    if (who == act.packageName || who == "android" || !Bridge.mainResumed) return
    try {
      act.startActivity(home)
      Thread.sleep(500)
      Bridge.toFront(act)
      Thread.sleep(700)
    } catch (_: Exception) {
    }
  }
  private fun screen(path: String): String {
    if (Build.VERSION.SDK_INT >= 26 && !pm.canRequestPackageInstalls()) {
      openSettings("installs")
      return "permission"
    }
    return try {
      val dir = File(act.cacheDir, "updates").apply { mkdirs() }
      val copy = File(dir, "YousufOS.apk")
      File(path).copyTo(copy, overwrite = true)
      val uri = FileProvider.getUriForFile(act, "${act.packageName}.fileprovider", copy)
      @Suppress("DEPRECATION")
      val i = Intent(Intent.ACTION_INSTALL_PACKAGE).setDataAndType(uri, "application/vnd.android.package-archive")
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        .putExtra(Intent.EXTRA_NOT_UNKNOWN_SOURCE, true)
        .putExtra(Intent.EXTRA_INSTALLER_PACKAGE_NAME, act.packageName)
      ui {
        try {
          act.startActivity(i)
        } catch (e: Exception) {
          Bridge.emit("update-failed", JSONObject().put("error", e.message ?: "install screen").toString())
        }
      }
      ""
    } catch (e: Exception) {
      e.message ?: "install failed"
    }
  }

  @JavascriptInterface
  fun installApk(path: String): String {
    if (Build.VERSION.SDK_INT >= 26 && !pm.canRequestPackageInstalls()) {
      // Not opened here: an update found in the background mustn't throw the
      // TV's settings over a film. The interface shows how to allow it.
      return "permission"
    }
    behind()
    return try {
      val installer = pm.packageInstaller
      val params = android.content.pm.PackageInstaller.SessionParams(android.content.pm.PackageInstaller.SessionParams.MODE_FULL_INSTALL)
      params.setAppPackageName(act.packageName)
      if (Build.VERSION.SDK_INT >= 31) params.setRequireUserAction(android.content.pm.PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
      val id = installer.createSession(params)
      installer.openSession(id).use { session ->
        File(path).inputStream().use { input ->
          session.openWrite("YousufOS.apk", 0, File(path).length()).use { out ->
            input.copyTo(out)
            session.fsync(out)
          }
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
        val pi = PendingIntent.getBroadcast(act, id, Intent(act, InstallReceiver::class.java), flags)
        session.commit(pi.intentSender)
      }
      ""
    } catch (e: Exception) {
      e.message ?: "install failed"
    }
  }
}

/** Android's answer to an update: asks for confirmation when needed, reports failures. */
class InstallReceiver : android.content.BroadcastReceiver() {
  override fun onReceive(ctx: Context, intent: Intent) {
    val status = intent.getIntExtra(android.content.pm.PackageInstaller.EXTRA_STATUS, -999)
    when (status) {
      android.content.pm.PackageInstaller.STATUS_PENDING_USER_ACTION -> {
        @Suppress("DEPRECATION")
        val confirm = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT) ?: return
        Bridge.confirmInstall(ctx, confirm)
      }
      android.content.pm.PackageInstaller.STATUS_SUCCESS -> {}
      else -> {
        val msg = intent.getStringExtra(android.content.pm.PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "status $status"
        // blocked / aborted: the interface offers the classic install screen next.
        val code = when (status) {
          android.content.pm.PackageInstaller.STATUS_FAILURE_BLOCKED -> "blocked"
          android.content.pm.PackageInstaller.STATUS_FAILURE_ABORTED -> "aborted"
          android.content.pm.PackageInstaller.STATUS_FAILURE_CONFLICT -> "conflict"
          android.content.pm.PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> "incompatible"
          android.content.pm.PackageInstaller.STATUS_FAILURE_STORAGE -> "storage"
          else -> "failed"
        }
        Bridge.emit("update-failed", JSONObject().put("error", msg).put("code", code).toString())
      }
    }
  }
}
