@file:Suppress("UNUSED_PARAMETER", "unused")
package android.service.notification

class StatusBarNotification(val id: Int, val notification: android.app.Notification)
class Condition(val id: android.net.Uri, val summary: String, val state: Int) { companion object { const val SCHEME = "condition"; const val STATE_TRUE = 1; const val STATE_FALSE = 0 } }
class ZenPolicy { class Builder { fun allowAlarms(b: Boolean) = this; fun allowMedia(b: Boolean) = this; fun allowSystem(b: Boolean) = this; fun allowReminders(b: Boolean) = this; fun allowEvents(b: Boolean) = this
    fun showPeeking(b: Boolean) = this; fun showFullScreenIntent(b: Boolean) = this; fun showLights(b: Boolean) = this; fun showInAmbientDisplay(b: Boolean) = this; fun build() = ZenPolicy() } }
