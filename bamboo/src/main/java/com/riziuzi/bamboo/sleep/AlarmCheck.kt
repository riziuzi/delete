package com.riziuzi.bamboo.sleep

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.provider.Settings

/**
 * What on this phone would keep the alarm from waking somebody. It is said in the evening, on the page of the sleep and in
 * its notification, while there is still time to change it: nobody can change it while asleep.
 */
object AlarmCheck {
    enum class Stop(val title: String, val text: String, val button: String?) {
        NOTIFICATIONS("Notifications are off", "The alarm page cannot open.", "Allow"),
        LOCK_SCREEN("Lock screen access is off", "The alarm page cannot open.", "Allow"),
        ALARMS("Alarms are not allowed", "The alarm may ring late.", "Allow"),
        SILENT("Do Not Disturb is on", "The alarm makes no sound.", "Change"),
        /** Not in the way of an alarm: without the camera, push-ups are counted by touch. */
        CAMERA("Camera access is off", "Push-ups are counted by touch.", "Allow"),
        BATTERY("Battery is low", "Connect the charger.", null),
    }

    /** The most important thing in the way, or null. [wakeAtUtc]: when the alarm rings. */
    fun first(ctx: Context, wakeAtUtc: Long): Stop? = runCatching {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        val am = ctx.getSystemService(AlarmManager::class.java)
        val a = ctx.getSystemService(AudioManager::class.java)
        when {
            !nm.areNotificationsEnabled() -> Stop.NOTIFICATIONS
            Build.VERSION.SDK_INT >= 34 && !nm.canUseFullScreenIntent() -> Stop.LOCK_SCREEN
            Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms() -> Stop.ALARMS
            nm.currentInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_NONE -> Stop.SILENT
            // "Do Not Disturb" with alarms switched off in it: Android mutes the alarm volume.
            nm.currentInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_PRIORITY && a.isStreamMute(AudioManager.STREAM_ALARM) -> Stop.SILENT
            low(ctx, wakeAtUtc - System.currentTimeMillis()) -> Stop.BATTERY
            else -> null
        }
    }.getOrNull()

    /** Not enough for the rest of the night: a phone beside the bed uses about two in a hundred each hour. */
    private fun low(ctx: Context, leftMs: Long): Boolean {
        val i = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return false
        val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        if (level < 0 || i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0) return false
        return low(level * 100 / scale, leftMs)
    }

    internal fun low(percent: Int, leftMs: Long): Boolean = percent < 5 + 2 * (leftMs.coerceAtLeast(0) / 3_600_000.0)

    /** The place in the phone's settings where [stop] is changed. */
    fun open(ctx: Context, stop: Stop) {
        val app = Uri.fromParts("package", ctx.packageName, null)
        val i = when (stop) {
            Stop.NOTIFICATIONS -> Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
            Stop.LOCK_SCREEN -> if (Build.VERSION.SDK_INT >= 34) Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, app) else null
            Stop.ALARMS -> if (Build.VERSION.SDK_INT >= 31) Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, app) else null
            Stop.SILENT -> Intent("android.settings.ZEN_MODE_SETTINGS")
            Stop.CAMERA -> Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, app)
            Stop.BATTERY -> null
        } ?: return
        runCatching { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            .onFailure { runCatching { ctx.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
    }
}
