package com.nyxel.yousufos

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import org.json.JSONObject

/**
 * Makes the buttons set up in Settings -> Remote buttons work everywhere: over
 * YouTube or Netflix, and buttons the TV would otherwise keep (the Assistant
 * button, for example). Only set-up buttons are taken; every other button
 * passes through untouched. It can't read the screen (see key_service.xml).
 */
class KeyService : AccessibilityService() {
  private var swallowUp: String? = null

  override fun onServiceConnected() {
    super.onServiceConnected()
    Keys.load(this)
    running = true
  }

  override fun onDestroy() {
    running = false
    super.onDestroy()
  }

  override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
  override fun onInterrupt() {}

  override fun onKeyEvent(event: KeyEvent): Boolean {
    val id = Keys.id(event)
    Keys.noteDigit(event)
    Keys.seen(event, "service")
    if (Keys.testing) return false // only looking
    if (event.action == KeyEvent.ACTION_UP) {
      if (swallowUp != id) return false
      swallowUp = null
      return true
    }
    if (swallowUp == id) return true // held down
    if (Keys.learning) {
      if (Keys.fixed(event)) return false
      Keys.learning = false
      swallowUp = id
      Bridge.emit("remote-learn", JSONObject().put("id", id).put("name", Keys.label(event)).toString())
      return true
    }
    if (Keys.fixed(event)) return false
    val action = Keys.everywhere(event) ?: return false
    swallowUp = id
    Bridge.player?.finishQuietly()
    Bridge.tuner?.finish()
    Bridge.toFront(this)
    Bridge.remoteAction(action)
    return true
  }

  companion object {
    @Volatile var running = false

    /**
     * Switches the service on. Android normally wants that done by hand in its
     * settings; with "pm grant ... WRITE_SECURE_SETTINGS" YousufOS can do it.
     */
    fun enable(ctx: Context): Boolean = try {
      val me = ComponentName(ctx, KeyService::class.java).flattenToString()
      val cr = ctx.contentResolver
      val on = Settings.Secure.getString(cr, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty().split(':').filter { it.isNotEmpty() }
      if (me !in on) Settings.Secure.putString(cr, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, (on + me).joinToString(":"))
      Settings.Secure.putInt(cr, Settings.Secure.ACCESSIBILITY_ENABLED, 1)
      true
    } catch (_: SecurityException) {
      false
    }
  }
}
