@file:Suppress("UNUSED_PARAMETER", "unused", "MemberVisibilityCanBePrivate")
package android.app

import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import fake.Clock
import fake.Phone

open class Application : ContextWrapper(null) {
    open fun onCreate() {}
    interface ActivityLifecycleCallbacks {
        fun onActivityCreated(a: Activity, b: android.os.Bundle?); fun onActivityStarted(a: Activity); fun onActivityResumed(a: Activity); fun onActivityPaused(a: Activity)
        fun onActivityStopped(a: Activity); fun onActivitySaveInstanceState(a: Activity, b: android.os.Bundle); fun onActivityDestroyed(a: Activity)
    }
    fun registerActivityLifecycleCallbacks(c: ActivityLifecycleCallbacks) {}
    companion object { @JvmStatic fun getProcessName() = "com.riziuzi.bamboo" }
}

open class Activity : ContextWrapper(null) {
    var intent = Intent()
    var isFinishing = false
    var isChangingConfigurations = false
    val taskId = 1
    val isTaskRoot = true
    fun finish() { isFinishing = true }
    fun finishAndRemoveTask() { isFinishing = true }
    fun moveTaskToBack(b: Boolean) = true
    fun requestPermissions(p: Array<String>, c: Int) {}
    fun shouldShowRequestPermissionRationale(p: String) = false
    open fun onStart() {}
    open fun onStop() {}
}

abstract class Service : ContextWrapper(null) {
    open fun onCreate() {}
    open fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY
    open fun onDestroy() {}
    open fun onTaskRemoved(rootIntent: Intent?) {}
    abstract fun onBind(intent: Intent?): android.os.IBinder?
    fun stopSelf() { Phone.stopSelf(this) }
    fun startForeground(id: Int, n: Notification) { Phone.foreground(this, id, n) }
    fun startForeground(id: Int, n: Notification, t: Int) { Phone.foreground(this, id, n) }
    companion object { const val START_STICKY = 1; const val START_NOT_STICKY = 2; const val STOP_FOREGROUND_REMOVE = 1 }
}

class PendingIntent private constructor(val kind: String, val code: Int, val intent: Intent) {
    fun send() { Phone.fire(this) }
    fun cancel() {}
    override fun equals(other: Any?) = other is PendingIntent && kind == other.kind && code == other.code && intent.same(other.intent)
    override fun hashCode() = kind.hashCode() * 31 + code
    override fun toString() = "$kind $code $intent"
    companion object {
        const val FLAG_UPDATE_CURRENT = 1; const val FLAG_IMMUTABLE = 2; const val FLAG_MUTABLE = 4; const val FLAG_NO_CREATE = 8; const val FLAG_CANCEL_CURRENT = 16; const val FLAG_ONE_SHOT = 32
        @JvmStatic fun getBroadcast(c: Context, code: Int, i: Intent, f: Int) = PendingIntent("broadcast", code, i)
        @JvmStatic fun getActivity(c: Context, code: Int, i: Intent, f: Int) = PendingIntent("activity", code, i)
        @JvmStatic fun getActivity(c: Context, code: Int, i: Intent, f: Int, b: android.os.Bundle?) = PendingIntent("activity", code, i)
        @JvmStatic fun getService(c: Context, code: Int, i: Intent, f: Int) = PendingIntent("service", code, i)
        @JvmStatic fun getForegroundService(c: Context, code: Int, i: Intent, f: Int) = PendingIntent("service", code, i)
    }
}

class AlarmManager {
    class AlarmClockInfo(val triggerTime: Long, val showIntent: PendingIntent?)
    class Set(val at: Long, val what: PendingIntent, val clock: Boolean, val exact: Boolean, val job: fake.Queue.Job)
    val set = LinkedHashMap<PendingIntent, Set>()
    fun canScheduleExactAlarms() = Phone.exactAlarms
    private fun put(at: Long, p: PendingIntent, clock: Boolean, exact: Boolean) {
        if (exact && !Phone.exactAlarms) throw SecurityException("exact alarms are not allowed")
        cancel(p)
        set[p] = Set(at, p, clock, exact, fake.Queue.post(at) { if (Phone.on) { set.remove(p); Phone.fire(p) } })
    }
    fun setAlarmClock(i: AlarmClockInfo, p: PendingIntent) = put(i.triggerTime, p, true, true)
    fun setExactAndAllowWhileIdle(t: Int, at: Long, p: PendingIntent) = put(at, p, false, true)
    fun setExact(t: Int, at: Long, p: PendingIntent) = put(at, p, false, true)
    fun setAndAllowWhileIdle(t: Int, at: Long, p: PendingIntent) = put(at, p, false, false)
    fun set(t: Int, at: Long, p: PendingIntent) = put(at, p, false, false)
    fun setWindow(t: Int, at: Long, w: Long, p: PendingIntent) = put(at, p, false, false)
    fun cancel(p: PendingIntent) { set.remove(p)?.job?.off = true }
    val nextAlarmClock: AlarmClockInfo? get() = set.values.filter { it.clock }.minByOrNull { it.at }?.let { AlarmClockInfo(it.at, null) }
    companion object { const val RTC_WAKEUP = 0; const val RTC = 1; const val ELAPSED_REALTIME_WAKEUP = 2 }
}

class NotificationChannel(val id: String, val name: CharSequence, val importance: Int) {
    var description: String? = null; var lockscreenVisibility = 0; var sound: Any? = "default"; var vibration = false; var vibrationPattern: LongArray? = null; var group: String? = null
    fun setSound(u: Any?, a: Any?) { sound = u }
    fun enableVibration(b: Boolean) { vibration = b }
    fun enableLights(b: Boolean) {}
    fun setShowBadge(b: Boolean) {}
    var bypass = false; fun setBypassDnd(b: Boolean) { bypass = b }; fun canBypassDnd() = bypass
}

open class Notification {
    var title = ""; var text = ""; var channel = ""; var silent = false; var ongoing = false; var fullScreen: PendingIntent? = null; var content: PendingIntent? = null
    var actions = ArrayList<Pair<String, PendingIntent?>>(); var priority = 0; var onlyOnce = false; var whenMs = 0L; var category: String? = null; var chronometer = false; var visibility = 0
    val extras = android.os.Bundle()
    override fun toString() = "[$channel${if (silent) ", silent" else ""}] $title / $text"
    companion object { const val EXTRA_TITLE = "t"; const val EXTRA_TEXT = "x"; const val VISIBILITY_PUBLIC = 1; const val VISIBILITY_PRIVATE = 0; const val VISIBILITY_SECRET = -1 }
}

class NotificationManager {
    class Policy
    val channels = LinkedHashMap<String, NotificationChannel>()
    val showing = LinkedHashMap<Int, Notification>()
    /** What Bamboo switched on, and what the person has set by hand: the stricter one counts. */
    private val byApp: Int get() = if (active.isEmpty()) INTERRUPTION_FILTER_ALL else INTERRUPTION_FILTER_PRIORITY
    private val active = HashSet<String>()
    val currentInterruptionFilter: Int get() { val strict = listOf(INTERRUPTION_FILTER_ALL, INTERRUPTION_FILTER_PRIORITY, 4, INTERRUPTION_FILTER_NONE); return maxOf(byApp, Phone.dndByHand, compareBy { strict.indexOf(it) }) }
    var isNotificationPolicyAccessGranted = true
    private val rules = LinkedHashMap<String, AutomaticZenRule>()
    fun createNotificationChannel(c: NotificationChannel) { channels.putIfAbsent(c.id, c) }
    fun createNotificationChannels(l: List<NotificationChannel>) = l.forEach(::createNotificationChannel)
    fun deleteNotificationChannel(id: String) { channels.remove(id) }
    fun getNotificationChannel(id: String): NotificationChannel? = channels[id]
    fun areNotificationsEnabled() = Phone.notesAllowed
    fun canUseFullScreenIntent() = Phone.fullScreen
    fun notify(id: Int, n: Notification) { Phone.note(id, n) }
    fun cancel(id: Int) { showing.remove(id) }
    fun cancelAll() { showing.clear() }
    fun setInterruptionFilter(f: Int) { check(isNotificationPolicyAccessGranted); active.clear(); Phone.dndByHand = f; Phone.log("dnd:$f") }
    fun getAutomaticZenRule(id: String): AutomaticZenRule? = rules[id]
    fun addAutomaticZenRule(r: AutomaticZenRule): String { check(isNotificationPolicyAccessGranted); val id = "rule${rules.size + 1}"; rules[id] = r; return id }
    fun setAutomaticZenRuleState(id: String, c: android.service.notification.Condition) {
        check(isNotificationPolicyAccessGranted); if (rules[id] == null) return
        val on = c.state == android.service.notification.Condition.STATE_TRUE
        if (on) active += id else active -= id
        Phone.log("dnd:${if (on) "on" else "off"}:${rules[id]!!.name}")
    }
    val activeNotifications: Array<android.service.notification.StatusBarNotification> get() = showing.map { android.service.notification.StatusBarNotification(it.key, it.value) }.toTypedArray()
    companion object {
        const val IMPORTANCE_NONE = 0; const val IMPORTANCE_MIN = 1; const val IMPORTANCE_LOW = 2; const val IMPORTANCE_DEFAULT = 3; const val IMPORTANCE_HIGH = 4
        const val INTERRUPTION_FILTER_UNKNOWN = 0; const val INTERRUPTION_FILTER_ALL = 1; const val INTERRUPTION_FILTER_PRIORITY = 2; const val INTERRUPTION_FILTER_NONE = 3; const val INTERRUPTION_FILTER_ALARMS = 4
    }
}

class AutomaticZenRule(val name: String, o: Any?, c: Any?, u: Uri, p: Any?, f: Int, var isEnabled: Boolean)
class KeyguardManager { val isKeyguardLocked get() = Phone.locked; val isKeyguardSecure get() = Phone.secure; fun requestDismissKeyguard(a: Activity, c: Any?) {} }
class ApplicationExitInfo { val timestamp = 0L; val reason = 0; val description: String? = null; companion object { const val REASON_USER_REQUESTED = 10 } }
class ActivityManager { fun getHistoricalProcessExitReasons(p: String, a: Int, b: Int): List<ApplicationExitInfo> = emptyList() }
class AppOpsManager {
    fun unsafeCheckOpNoThrow(o: String, u: Int, p: String) = if (Phone.usageAccess) 0 else 1
    fun checkOpNoThrow(o: String, u: Int, p: String) = if (Phone.usageAccess) 0 else 1
    companion object { const val OPSTR_GET_USAGE_STATS = "usage"; const val MODE_ALLOWED = 0 }
}
