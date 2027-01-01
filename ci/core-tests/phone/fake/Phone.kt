@file:Suppress("unused", "MemberVisibilityCanBePrivate")
package fake

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.usage.UsageEvents
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import java.util.concurrent.ConcurrentHashMap

/** A pretended phone: its switches, its screen, its alarms and notes, and what was done to it. */
object Phone {
    // ------------------------------------------------ how the phone is set
    var on = true
    /** When the phone was last switched on. */
    var bootAt = BOOT
    private const val BOOT = 1_000_000_000_000L
    var screenOn = false
    var locked = true
    var secure = true
    var unlockedOnce = true
    var overlay = true
    var usageAccess = true
    var exactAlarms = true
    var notesAllowed = true
    var fullScreen = true
    var batteryFree = true
    var powerSave = false
    var battery = 90
    var charging = false
    var proximity = true
    var widget = false
    var dndByHand = NotificationManager.INTERRUPTION_FILTER_ALL
    val denied = HashSet<String>()
    val apps = linkedMapOf("com.instagram.android" to "Instagram", "com.google.android.youtube" to "YouTube", "com.whatsapp" to "WhatsApp", "com.android.chrome" to "Chrome", "com.riziuzi.bamboo" to "Bamboo", "com.android.vending" to "Play Store")

    // ------------------------------------------------ what is there
    var app = android.app.Application()
        private set
    val prefs = ConcurrentHashMap<String, SharedPreferences>()
    var alarms = AlarmManager()
    var notes = NotificationManager()
    var audio = android.media.AudioManager()
    val usage = ArrayList<UsageEvents.Event>()
    val sensors = ArrayList<SensorEventListener>()
    private val receivers = ArrayList<Pair<BroadcastReceiver, IntentFilter>>()
    val services = LinkedHashMap<Class<*>, Service>()

    /** Everything that happened, each with its time: notes, pages that opened, sounds. */
    data class Event(val at: Long, val what: String) { override fun toString() = "${java.time.Instant.ofEpochMilli(at).atZone(java.time.ZoneId.systemDefault()).toLocalDateTime().toString().replace('T', ' ')}  $what" }
    val diary = ArrayList<Event>()
    fun log(s: String) { diary += Event(Clock.ms, s) }
    fun said(part: String, since: Long = 0L) = diary.filter { it.at >= since && part in it.what }
    var trace = false

    /** Every note that was shown, also those that are gone again. */
    data class Shown(val at: Long, val id: Int, val n: Notification, val heard: Boolean = false)
    val shown = ArrayList<Shown>()
    fun note(id: Int, n: Notification) {
        if (!notesAllowed) return
        // The same note once more is heard once more, unless it was told not to.
        val new = notes.showing[id]?.let { it.title != n.title || it.text != n.text || (!n.onlyOnce && noticed(n)) } ?: true
        notes.showing[id] = n
        if (new) { shown += Shown(Clock.ms, id, n, heard(n)); log("note:${n.title}|${n.text}|${n.channel}${if (n.silent) "|silent" else ""}") }
        // Behind a dark or locked screen a full-screen note opens its page.
        n.fullScreen?.let { if (new && fullScreen && (!screenOn || locked)) { screenOn = true; fire(it) } }
    }

    /** Does this note make itself heard or felt? A silent one, or one on a channel without sound and buzz, does not. */
    fun noticed(n: Notification): Boolean { val c = notes.channels[n.channel] ?: return false; return !n.silent && c.importance >= NotificationManager.IMPORTANCE_DEFAULT && (c.sound != null || c.vibration) }

    /** Is it really heard or felt now? Do Not Disturb keeps every note silent, except alarms and channels that may pass it. */
    fun heard(n: Notification) = noticed(n) && (notes.currentInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_ALL || n.category == "alarm" || notes.channels[n.channel]?.bypass == true)

    /** The pages that were opened, by their name. */
    val pages = ArrayList<Pair<Long, Intent>>()
    fun opened(i: Intent) { pages += Clock.ms to i; log("page:${i.target?.simpleName ?: i.action}") ; onPage?.invoke(i) }
    var onPage: ((Intent) -> Unit)? = null

    fun service(c: Class<*>): Any? = when (c) {
        AlarmManager::class.java -> alarms
        NotificationManager::class.java -> notes
        android.media.AudioManager::class.java -> audio
        android.app.KeyguardManager::class.java -> keyguard
        android.os.Vibrator::class.java -> android.os.Vibrator()
        android.os.PowerManager::class.java -> power
        android.os.UserManager::class.java -> users
        android.os.BatteryManager::class.java -> android.os.BatteryManager()
        android.app.AppOpsManager::class.java -> android.app.AppOpsManager()
        android.app.usage.UsageStatsManager::class.java -> android.app.usage.UsageStatsManager()
        android.hardware.SensorManager::class.java -> android.hardware.SensorManager()
        android.app.ActivityManager::class.java -> android.app.ActivityManager()
        android.telephony.TelephonyManager::class.java -> android.telephony.TelephonyManager()
        else -> null
    }
    private val keyguard = android.app.KeyguardManager()
    private val power = android.os.PowerManager()
    private val users = android.os.UserManager()

    // ------------------------------------------------ services and alarms
    private val stopping = HashSet<Class<*>>()
    fun startService(i: Intent, fore: Boolean) {
        val k = i.target ?: return
        Queue.soon {
            stopping -= k
            val s = services[k] ?: (k.getDeclaredConstructor().newInstance() as Service).also { services[k] = it; it.onCreate() }
            s.onStartCommand(i, 0, 1)
        }
    }
    fun stopSelf(s: Service) { val k = s.javaClass; stopping += k; Queue.soon { if (k in stopping && services[k] === s) { services.remove(k); stopping -= k; s.onDestroy() } } }
    fun stopService(k: Class<*>): Boolean { val s = services[k] ?: return false; stopSelf(s); return true }
    private val foreground = HashMap<Class<*>, Int>()
    /** As in Android: a service that takes another note lets go of the old one, and a note that two services share stays until both let go. */
    fun foreground(s: Service, id: Int, n: Notification) { if (foreground[s.javaClass]?.let { it != id } == true) stopForeground(s); foreground[s.javaClass] = id; note(id, n) }
    fun stopForeground(s: Service) { foreground.remove(s.javaClass)?.let { if (it !in foreground.values) notes.cancel(it) } }

    fun fire(p: PendingIntent) {
        when (p.kind) {
            "activity" -> opened(p.intent)
            "service" -> startService(p.intent, true)
            else -> broadcast(p.intent)
        }
    }
    fun broadcast(i: Intent) {
        val t = i.target
        if (t != null) (t.getDeclaredConstructor().newInstance() as BroadcastReceiver).onReceive(app, i)
        else receivers.toList().filter { i.action in it.second.actions }.forEach { it.first.onReceive(app, i) }
    }
    fun register(r: BroadcastReceiver?, f: IntentFilter): Intent? {
        if (r != null) receivers += r to f
        if (Intent.ACTION_BATTERY_CHANGED in f.actions) return Intent(Intent.ACTION_BATTERY_CHANGED).putExtra("level", battery).putExtra("scale", 100).putExtra("plugged", if (charging) 1 else 0).putExtra("status", if (charging) 2 else 3)
        return null
    }
    fun unregister(r: BroadcastReceiver) { receivers.removeAll { it.first === r } }

    // ------------------------------------------------ what a person does with it
    fun unlock() { screenOn = true; if (locked) { locked = false; broadcast(Intent(Intent.ACTION_SCREEN_ON)); broadcast(Intent(Intent.ACTION_USER_PRESENT)) }; Queue.idle() }
    fun lock() { screenOn = false; locked = secure; broadcast(Intent(Intent.ACTION_SCREEN_OFF)); Queue.idle() }
    /** The screen lights up, still locked (a note, or a look at the time). */
    fun glance() { screenOn = true; broadcast(Intent(Intent.ACTION_SCREEN_ON)); Queue.idle() }
    fun faceDown() { sensors.toList().forEach { it.onSensorChanged(SensorEvent(floatArrayOf(0f), Sensor(Sensor.TYPE_PROXIMITY))) } }
    fun lift() { sensors.toList().forEach { it.onSensorChanged(SensorEvent(floatArrayOf(5f), Sensor(Sensor.TYPE_PROXIMITY))) }; Queue.idle() }
    /** Another app (or Bamboo) comes to the front. */
    fun use(pkg: String) { usage += UsageEvents.Event().apply { eventType = 1; packageName = pkg; timeStamp = Clock.ms } }

    /** The app is closed by the phone: its services and its memory are gone, its alarms and its data stay. */
    fun kill(forced: Boolean = false) {
        services.clear(); receivers.clear(); sensors.clear(); foreground.clear(); stopping.clear()
        val keep = alarms.set.values.toList()
        Queue.clear()
        alarms = AlarmManager()
        if (!forced) keep.forEach { a -> if (a.clock) alarms.setAlarmClock(AlarmManager.AlarmClockInfo(a.at, null), a.what) else if (a.exact) alarms.setExact(0, a.at, a.what) else alarms.set(0, a.at, a.what) }
        notes.showing.clear()
        log(if (forced) "phone:force-stop" else "phone:killed")
        onKill?.invoke()
    }
    var onKill: (() -> Unit)? = null

    /** A new phone at the given time. */
    fun fresh(at: Long) {
        Queue.clear(); Clock.ms = at
        app = android.app.Application()
        prefs.clear(); alarms = AlarmManager(); notes = NotificationManager(); audio = android.media.AudioManager()
        usage.clear(); sensors.clear(); receivers.clear(); services.clear(); diary.clear(); shown.clear(); pages.clear(); foreground.clear(); stopping.clear(); denied.clear()
        on = true; bootAt = BOOT; screenOn = false; locked = true; secure = true; unlockedOnce = true; overlay = true; usageAccess = true; exactAlarms = true; notesAllowed = true; fullScreen = true
        batteryFree = true; powerSave = false; battery = 90; charging = false; proximity = true; widget = false; dndByHand = NotificationManager.INTERRUPTION_FILTER_ALL
        onPage = null
        MemDb.fresh()
        onKill?.invoke()
    }
}
