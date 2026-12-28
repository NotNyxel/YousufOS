package com.nyxel.yousufos

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Prayer time: brings YousufOS to the front (over Netflix, YouTube...) for the Adhan. */
class AlarmReceiver : BroadcastReceiver() {
  companion object {
    const val EXTRA_KIND = "yousufos.alarm"
    const val SLOTS = 24

    fun pending(ctx: Context, slot: Int, kind: String?, flags: Int): PendingIntent? {
      val i = Intent(ctx, AlarmReceiver::class.java).setAction("yousufos.ALARM.$slot")
      if (kind != null) i.putExtra(EXTRA_KIND, kind)
      return PendingIntent.getBroadcast(ctx, slot, i, flags or PendingIntent.FLAG_IMMUTABLE)
    }
  }

  override fun onReceive(ctx: Context, intent: Intent) {
    val kind = intent.getStringExtra(EXTRA_KIND) ?: "adhan"
    Pip.stop()
    // Pause what's playing (it carries on after the Adhan); other alarms close the player.
    if (kind == "adhan" || kind == "note") Bridge.holdForAdhan(ctx) else {
      Bridge.player?.finishQuietly()
      Bridge.tuner?.finish()
    }
    val i = Intent(ctx, MainActivity::class.java)
      .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
      .putExtra(EXTRA_KIND, kind)
    try {
      ctx.startActivity(i)
    } catch (_: Exception) {
    }
  }
}

/** YousufOS just updated itself: open it again. */
class UpdatedReceiver : BroadcastReceiver() {
  override fun onReceive(ctx: Context, intent: Intent) {
    if (intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
    Bridge.toFront(ctx)
    // Android may still be showing what was used before it by then: once more, unless it's there.
    val wait = goAsync()
    val ui = android.os.Handler(android.os.Looper.getMainLooper())
    ui.postDelayed({ if (!Bridge.mainResumed) Bridge.toFront(ctx) }, 2500)
    ui.postDelayed({ if (!Bridge.mainResumed) Bridge.toFront(ctx); wait.finish() }, 7000)
  }
}
