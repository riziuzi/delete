package com.riziuzi.bamboo.sleep

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.app.NotificationCompat
import com.riziuzi.bamboo.R
import com.riziuzi.bamboo.ui.PushupGateActivity

/**
 * Round 15 (your note: clearing Bamboo still stopped the alarm). Stock Android keeps a ringing service going when
 * the app is swiped out of the recent apps, but some phones (OnePlus, Xiaomi, Oppo, Vivo…) kill the whole app, its
 * service and sound too. So while an alarm rings, an alarm-clock alarm waits [AHEAD_MS] ahead and is pushed back every
 * [EVERY_MS]. Alive, it never goes off. Killed, it goes off: the alarm starts ringing again by itself and its note
 * opens the push-up screen. (A phone set to force-stop apps on a swipe also drops their alarms. There only locking
 * Bamboo in the recent apps helps.)
 */
internal class RingWatch(private val ctx: Context, private val test: Boolean) {
    private val main = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() {
            arm(ctx, test)
            main.postDelayed(this, EVERY_MS)
        }
    }

    fun start() {
        main.removeCallbacks(tick)
        tick.run()
    }

    fun stop() {
        main.removeCallbacks(tick)
        cancel(ctx, test)
    }

    /**
     * Round 15 (your note: clear it and a note should say at once when it comes back): Bamboo was just cleared, and
     * some phones kill it now. The watch's alarm is brought forward to [BACK_MS] from now, and that time is given for
     * the note. Still alive, the watch pushes it back again before then.
     */
    fun soon(): Long {
        main.removeCallbacks(tick)
        val at = System.currentTimeMillis() + BACK_MS
        arm(ctx, test, at)
        main.postDelayed(tick, EVERY_MS)
        return at
    }

    companion object {
        const val AHEAD_MS = 25_000L
        const val EVERY_MS = 10_000L
        /** How soon it comes back after Bamboo is cleared (and killed). */
        const val BACK_MS = 15_000L
        const val ACTION = "com.riziuzi.bamboo.RING_WATCH"
        const val ACTION_TEST = "com.riziuzi.bamboo.TEST_RING_WATCH"
        private const val CODE = 4140

        private fun pending(ctx: Context, test: Boolean): PendingIntent = PendingIntent.getBroadcast(
            ctx, CODE + if (test) 1 else 0,
            Intent(ctx, WakeReceiver::class.java).setAction(if (test) ACTION_TEST else ACTION),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        fun arm(ctx: Context, test: Boolean, at: Long = System.currentTimeMillis() + AHEAD_MS) {
            runCatching {
                val am = ctx.getSystemService(AlarmManager::class.java)
                if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) {
                    val show = PendingIntent.getActivity(
                        ctx, CODE + 2, gate(ctx, test), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                    )
                    am.setAlarmClock(AlarmManager.AlarmClockInfo(at, show), pending(ctx, test))
                } else {
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending(ctx, test))
                }
            }
        }

        fun cancel(ctx: Context, test: Boolean) {
            runCatching { ctx.getSystemService(AlarmManager::class.java).cancel(pending(ctx, test)) }
        }

        internal fun gate(ctx: Context, test: Boolean): Intent = if (test) PushupGateActivity.test(ctx) else PushupGateActivity.intent(ctx)
    }
}

/**
 * Round 15 (your note: no note came up when the alarm screen was left). The note that pops up when you leave the
 * push-up screen while it rings (home, Back, another app, or Bamboo cleared). It used to be the service's own note
 * made silent, and Android never pops up a silent note. Now it is a note of its own on the alarm channel. It makes no
 * sound (the bamboo is already ringing), but it pops up, stays until the alarm ends, opens the push-up screen when
 * tapped, and opens it by itself when the screen is off. Posted fresh each time, so it pops up every time you leave.
 */
internal object AwayNote {
    const val ID = 4131

    /** What stops it, for the note: the push-ups, or (none set) your face and a tap, or just a tap. */
    fun stopLine(ctx: Context, test: Boolean): String {
        val n = if (test) TestAlarm.pushups(ctx) else SleepEngine.pushups(ctx)
        return when {
            n > 0 -> "Do $n push-ups to stop it"
            MorningPhoto.on(ctx) -> "Show your face, then turn it off"
            else -> "Open it to turn it off"
        }
    }

    /**
     * [backAt]: Bamboo was just cleared, and it comes back by itself at that time if the phone kills it; the note
     * counts down to it. [pop]: pop up again (a fresh note), or quietly change the one showing.
     */
    fun show(ctx: Context, test: Boolean, backAt: Long? = null, pop: Boolean = true) {
        runCatching {
            SleepService.ensureChannel(ctx)
            val gate = PendingIntent.getActivity(
                ctx, ID + if (test) 2 else 1, RingWatch.gate(ctx, test),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val secs = backAt?.let { ((it - System.currentTimeMillis() + 999) / 1000).coerceAtLeast(1) }
            val title = when {
                secs != null -> (if (test) "Test alarm · " else "") + "back in $secs s"
                test -> "Test alarm · still ringing"
                else -> "Still ringing"
            }
            val note = NotificationCompat.Builder(ctx, "wake")
                .setSmallIcon(R.drawable.ic_stat_bamboo)
                .setContentTitle(title)
                .setContentText(stopLine(ctx, test))
                .let { b -> com.riziuzi.bamboo.notify.Notes.face(ctx, if (backAt != null) com.riziuzi.bamboo.ui.Pal.TOKI_STRICT else com.riziuzi.bamboo.ui.Pal.TOKI_WHISTLE)?.let(b::setLargeIcon) ?: b }
                .setOnlyAlertOnce(!pop)
                .apply {
                    // The countdown to its return, ticking in the note's corner.
                    if (backAt != null) setWhen(backAt).setShowWhen(true).setUsesChronometer(true).setChronometerCountDown(true)
                }
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setOngoing(true)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setContentIntent(gate)
                .apply {
                    // Counting down, it comes back by itself at the end; opening at once over the lock screen would
                    // not wait for it.
                    if (backAt == null) setFullScreenIntent(gate, true)
                }
                .build()
            val nm = ctx.getSystemService(NotificationManager::class.java)
            if (pop) nm.cancel(ID)
            nm.notify(ID, note)
        }
    }

    fun hide(ctx: Context) {
        runCatching { ctx.getSystemService(NotificationManager::class.java).cancel(ID) }
    }
}

/**
 * Round 15 (your note: after the kill it should come back with the full sun and push-ups, not just a note). Opens the
 * push-up screen from the background. Android only lets an app do that while one of its windows shows over other
 * apps (with "Display over other apps" allowed), so a one-pixel window goes up first, the screen opens, and the
 * window goes. Without that permission the alarm's full-screen note opens it over the lock screen, and while the
 * phone is in use it pops up as a banner to tap.
 */
internal object ScreenPop {
    fun open(ctx: Context, intent: Intent) {
        val i = intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        wake(ctx)
        val main = Handler(Looper.getMainLooper())
        if (Build.VERSION.SDK_INT >= 23 && !android.provider.Settings.canDrawOverlays(ctx)) {
            runCatching { ctx.startActivity(i) }
            return
        }
        val app = ctx.applicationContext
        val wm = app.getSystemService(android.view.WindowManager::class.java)
        val dot = android.view.View(app)
        val lp = android.view.WindowManager.LayoutParams(
            1, 1,
            if (Build.VERSION.SDK_INT >= 26) android.view.WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else @Suppress("DEPRECATION") android.view.WindowManager.LayoutParams.TYPE_PHONE,
            android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or android.view.WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
            android.graphics.PixelFormat.TRANSLUCENT,
        ).apply { gravity = android.view.Gravity.TOP or android.view.Gravity.START }
        val shown = runCatching { wm.addView(dot, lp) }.isSuccess
        // Let the window be drawn (and so count as showing) before the screen opens.
        main.postDelayed({
            runCatching { app.startActivity(i) }
            main.postDelayed({ if (shown) runCatching { wm.removeView(dot) } }, 2_500L)
        }, if (shown) 250L else 0L)
    }

    /** Lights the screen for a few seconds, so the push-up screen opens over the lock screen, not a dark one. */
    @Suppress("DEPRECATION")
    private fun wake(ctx: Context) {
        runCatching {
            ctx.getSystemService(android.os.PowerManager::class.java)
                .newWakeLock(android.os.PowerManager.SCREEN_BRIGHT_WAKE_LOCK or android.os.PowerManager.ACQUIRE_CAUSES_WAKEUP, "bamboo:alarm")
                .apply { setReferenceCounted(false); acquire(10_000) }
        }
    }
}
