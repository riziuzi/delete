package com.riziuzi.bamboo.sleep

import android.app.Activity
import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import com.riziuzi.bamboo.voice.VoiceLog

/**
 * Round 16 (your note: cleared from the recent apps, the alarm went quiet, no note, and it never came back).
 *
 * The simple cause: your phone (a OnePlus) does not just close an app that is cleared from the recent apps, it
 * force-stops it. A force-stop takes the app's notes away and cancels its alarms, so nothing of Bamboo is left to
 * come back. No app can undo a force-stop.
 *
 * So Bamboo now gives the recent apps nothing to clear while an alarm rings or a sleep runs: the push-up screen
 * leaves the recent apps the moment you leave it ([leave]), and so does the app's own screen. Left, a note says at
 * once "back in 15 s" and counts down; at 0 the push-up screen opens again by itself, with the sun. If the phone kills
 * Bamboo anyway (without a force-stop), the [RingWatch] alarm brings it back at the same time.
 */
object AlarmGuard {
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("alarmguard", Context.MODE_PRIVATE)

    /** The push-up screen is showing (main thread). When it is, nothing needs to pop it back. */
    @Volatile var gateShown = false

    /** The page of the soft music is on the screen. */
    @Volatile var softShown = false

    /** The push-up screen itself sent somebody to the phone's settings: it stays away a little longer than usual. */
    @Volatile var errandUntil = 0L
        private set
    fun errand() { errandUntil = System.currentTimeMillis() + 60_000L }

    /** The pages of Bamboo that are on the screen (main thread). */
    private val open = java.util.Collections.newSetFromMap(java.util.WeakHashMap<Activity, Boolean>())

    /** Called once by the app: keeps count of its own pages, so that a page over another one is not taken for leaving. */
    fun watch(app: android.app.Application) = app.registerActivityLifecycleCallbacks(object : android.app.Application.ActivityLifecycleCallbacks {
        override fun onActivityStarted(a: Activity) { open.add(a) }
        override fun onActivityStopped(a: Activity) { open.remove(a) }
        override fun onActivityDestroyed(a: Activity) { open.remove(a) }
        override fun onActivityCreated(a: Activity, b: android.os.Bundle?) {}
        override fun onActivityResumed(a: Activity) {}
        override fun onActivityPaused(a: Activity) {}
        override fun onActivitySaveInstanceState(a: Activity, b: android.os.Bundle) {}
    })

    /** Another page of Bamboo lies over [activity], in the same window or ([anywhere]) in any. A page starts before the one below it stops. */
    fun covered(activity: Activity, anywhere: Boolean = false): Boolean = open.any { it !== activity && !it.isFinishing && (anywhere || it.taskId == activity.taskId) }

    /** An alarm (real or a test) rings now, or a sleep block runs: the time Bamboo must not be cleared. */
    fun guarding(ctx: Context): Boolean = TestAlarm.state.value != null || SleepEngine.state(ctx) != null

    /**
     * An activity of Bamboo's was left (Home, the recent apps, another app). While [guarding], its task leaves the
     * recent apps, so the phone has nothing to force-stop. Not when the screen just went off: then it stays over the
     * lock screen. Returns whether it left.
     */
    fun leave(activity: Activity): Boolean {
        if (activity.isFinishing || activity.isChangingConfigurations || !guarding(activity) || onEmulatorTour) return false
        // Only a page of Bamboo's own opened on top: nobody left, and closing the window would close that page too.
        if (covered(activity)) return false
        val awake = runCatching { activity.getSystemService(PowerManager::class.java).isInteractive }.getOrDefault(true)
        if (!awake) return false
        VoiceLog.add("guard:left-recents:${activity.javaClass.simpleName}")
        activity.finishAndRemoveTask()
        return true
    }

    /** The emulator tour drives the app's screen through a whole night; there it must stay put. */
    private val onEmulatorTour: Boolean by lazy {
        Build.FINGERPRINT != "robolectric" && runCatching { Class.forName("androidx.test.platform.app.InstrumentationRegistry") }.isSuccess
    }

    /** Marks that an alarm rings ([on]) or ended, so a force-stop during it can be told apart on the next start. */
    fun ringing(ctx: Context, on: Boolean) {
        runCatching {
            if (on) prefs(ctx).edit().putLong("ringingSince", System.currentTimeMillis()).apply()
            else prefs(ctx).edit().remove("ringingSince").apply()
        }
    }

    /**
     * On each start of the app: was Bamboo force-stopped while an alarm rang? (Android keeps why the app last ended.)
     * Then Settings › Morning says so and shows the one fix, locking Bamboo in the recent apps.
     */
    fun checkLastExit(ctx: Context) {
        val since = prefs(ctx).getLong("ringingSince", 0L)
        if (since == 0L || Build.VERSION.SDK_INT < 30) return
        runCatching {
            val am = ctx.getSystemService(ActivityManager::class.java)
            val last = am.getHistoricalProcessExitReasons(ctx.packageName, 0, 1).firstOrNull() ?: return
            if (last.timestamp < since) return
            VoiceLog.add("guard:exit:${last.reason}:${last.description}")
            if (last.reason == ApplicationExitInfo.REASON_USER_REQUESTED) {
                prefs(ctx).edit().putLong("forceStoppedAt", last.timestamp).remove("ringingSince").apply()
            }
        }
    }

    /** When the phone last force-stopped Bamboo while an alarm rang (0: never), until the fix is seen. */
    fun forceStoppedAt(ctx: Context): Long = runCatching { prefs(ctx).getLong("forceStoppedAt", 0L) }.getOrDefault(0L)

    fun seen(ctx: Context) = runCatching { prefs(ctx).edit().remove("forceStoppedAt").apply() }

    /** Battery: Bamboo may run in the background without limits. */
    fun batteryFree(ctx: Context): Boolean =
        runCatching { ctx.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(ctx.packageName) }.getOrDefault(true)

    /** Asked directly, or, in the build for the Play Store, on the app's page in the settings (Battery, Unrestricted). */
    fun askBattery(ctx: Context) = if (com.riziuzi.bamboo.web.Choices.store(ctx)) openAppInfo(ctx) else open(ctx, Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.fromParts("package", ctx.packageName, null)))

    /** The app's own page in the phone's settings, where OnePlus keeps "Auto launch" and "Background activity". */
    fun openAppInfo(ctx: Context) = open(ctx, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", ctx.packageName, null)))

    private fun open(ctx: Context, i: Intent) {
        runCatching { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            .onFailure { runCatching { ctx.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
    }
}
