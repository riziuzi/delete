@file:Suppress("UNUSED_PARAMETER", "unused")
package androidx.core.app

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import fake.Phone

class RemoteInput { class Builder(k: String) { fun setLabel(s: CharSequence) = this; fun build() = RemoteInput() }; companion object { @JvmStatic fun getResultsFromIntent(i: android.content.Intent): android.os.Bundle? = i.extras["remote"] as? android.os.Bundle } }

object NotificationCompat {
    const val PRIORITY_MAX = 2; const val PRIORITY_HIGH = 1; const val PRIORITY_DEFAULT = 0; const val PRIORITY_LOW = -1; const val PRIORITY_MIN = -2
    const val VISIBILITY_PUBLIC = 1; const val VISIBILITY_PRIVATE = 0; const val VISIBILITY_SECRET = -1
    const val CATEGORY_ALARM = "alarm"; const val CATEGORY_REMINDER = "reminder"; const val CATEGORY_STATUS = "status"; const val CATEGORY_CALL = "call"; const val CATEGORY_PROGRESS = "progress"; const val CATEGORY_SERVICE = "service"; const val CATEGORY_MESSAGE = "msg"; const val CATEGORY_STOPWATCH = "stopwatch"; const val CATEGORY_EVENT = "event"
    const val FOREGROUND_SERVICE_IMMEDIATE = 1; const val GROUP_ALERT_SUMMARY = 1; const val DEFAULT_VIBRATE = 2; const val DEFAULT_ALL = -1; const val DEFAULT_SOUND = 1; const val BADGE_ICON_NONE = 0
    open class Style
    class BigTextStyle : Style() { fun bigText(s: CharSequence?) = this; fun setBigContentTitle(s: CharSequence?) = this; fun setSummaryText(s: CharSequence?) = this }
    class BigPictureStyle : Style() { fun bigPicture(b: Any?) = this; fun bigLargeIcon(b: Any?) = this; fun setSummaryText(s: CharSequence?) = this; fun showBigPictureWhenCollapsed(b: Boolean) = this }
    class DecoratedCustomViewStyle : Style()
    class InboxStyle : Style() { fun addLine(s: CharSequence?) = this }
    class Action { class Builder(i: Int, val t: CharSequence, val p: PendingIntent?) { fun addRemoteInput(r: RemoteInput) = this; fun setAllowGeneratedReplies(b: Boolean) = this; fun setSemanticAction(i: Int) = this; fun build() = Action().also { it.t = "$t"; it.p = p } }; var t = ""; var p: PendingIntent? = null }
    class Builder(c: Context, ch: String) {
        private val n = Notification().apply { channel = ch }
        fun setSmallIcon(i: Int) = this; fun setLargeIcon(b: Any?) = this; fun setColor(i: Int) = this; fun setColorized(b: Boolean) = this; fun setStyle(s: Style?) = this
        fun setContentTitle(s: CharSequence?) = apply { n.title = "${s ?: ""}" }
        fun setContentText(s: CharSequence?) = apply { n.text = "${s ?: ""}" }
        fun setSubText(s: CharSequence?) = this; fun setTicker(s: CharSequence?) = this; fun setGroup(s: String?) = this; fun setGroupSummary(b: Boolean) = this; fun setSortKey(s: String?) = this
        fun setContentIntent(p: PendingIntent?) = apply { n.content = p }; fun setDeleteIntent(p: PendingIntent?) = this
        fun setFullScreenIntent(p: PendingIntent?, b: Boolean) = apply { n.fullScreen = p }
        fun addAction(i: Int, t: CharSequence, p: PendingIntent?) = apply { n.actions.add("$t" to p) }
        fun addAction(a: Action) = apply { n.actions.add(a.t to a.p) }
        fun setOngoing(b: Boolean) = apply { n.ongoing = b }; fun setSilent(b: Boolean) = apply { n.silent = b }; fun setOnlyAlertOnce(b: Boolean) = apply { n.onlyOnce = b }; fun setAutoCancel(b: Boolean) = this
        fun setPriority(i: Int) = apply { n.priority = i }; fun setCategory(s: String?) = apply { n.category = s }; fun setVisibility(i: Int) = apply { n.visibility = i }; fun setPublicVersion(x: Notification?) = this
        fun setWhen(t: Long) = apply { n.whenMs = t }; fun setShowWhen(b: Boolean) = this; fun setUsesChronometer(b: Boolean) = apply { n.chronometer = b }; fun setChronometerCountDown(b: Boolean) = this
        fun setTimeoutAfter(t: Long) = this; fun setProgress(a: Int, b: Int, c: Boolean) = this; fun setNumber(i: Int) = this; fun setLocalOnly(b: Boolean) = this; fun setDefaults(i: Int) = this; fun setVibrate(l: LongArray?) = this; fun setSound(u: Any?) = this
        fun setForegroundServiceBehavior(i: Int) = this; fun setCustomContentView(r: Any?) = this; fun setCustomBigContentView(r: Any?) = this; fun setCustomHeadsUpContentView(r: Any?) = this; fun setGroupAlertBehavior(i: Int) = this; fun setBadgeIconType(i: Int) = this; fun setRequestPromotedOngoing(b: Boolean) = this
        fun extend(x: Any?) = this
        fun build(): Notification = n
    }
}
object ServiceCompat { const val STOP_FOREGROUND_REMOVE = 1; const val START_STICKY = 1
    @JvmStatic fun startForeground(s: android.app.Service, id: Int, n: Notification, t: Int) { Phone.foreground(s, id, n) }
    @JvmStatic fun stopForeground(s: android.app.Service, f: Int) { Phone.stopForeground(s) } }
class NotificationManagerCompat { fun areNotificationsEnabled() = Phone.notesAllowed; fun notify(i: Int, n: Notification) { Phone.note(i, n) }; fun cancel(i: Int) { Phone.notes.cancel(i) }; companion object { @JvmStatic fun from(c: Context) = NotificationManagerCompat() } }
