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

    companion object {
        const val AHEAD_MS = 25_000L
        const val EVERY_MS = 10_000L
        const val ACTION = "com.riziuzi.bamboo.RING_WATCH"
        const val ACTION_TEST = "com.riziuzi.bamboo.TEST_RING_WATCH"
        private const val CODE = 4140

        private fun pending(ctx: Context, test: Boolean): PendingIntent = PendingIntent.getBroadcast(
            ctx, CODE + if (test) 1 else 0,
            Intent(ctx, WakeReceiver::class.java).setAction(if (test) ACTION_TEST else ACTION),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        fun arm(ctx: Context, test: Boolean) {
            runCatching {
                val am = ctx.getSystemService(AlarmManager::class.java)
                val at = System.currentTimeMillis() + AHEAD_MS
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
        val n = if (test) TestAlarm.pushups(ctx) else WakePushups.now(ctx)
        return when {
            n > 0 -> "Do $n push-ups to stop it"
            MorningPhoto.on(ctx) -> "Show your face, then turn it off"
            else -> "Open it to turn it off"
        }
    }

    fun show(ctx: Context, test: Boolean) {
        runCatching {
            SleepService.ensureChannel(ctx)
            val gate = PendingIntent.getActivity(
                ctx, ID + if (test) 2 else 1, RingWatch.gate(ctx, test),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val note = NotificationCompat.Builder(ctx, "wake")
                .setSmallIcon(R.drawable.ic_stat_bamboo)
                .setContentTitle(if (test) "Test alarm · still ringing" else "Still ringing")
                .setContentText(stopLine(ctx, test))
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setOngoing(true)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setContentIntent(gate)
                .setFullScreenIntent(gate, true)
                .build()
            val nm = ctx.getSystemService(NotificationManager::class.java)
            nm.cancel(ID)
            nm.notify(ID, note)
        }
    }

    fun hide(ctx: Context) {
        runCatching { ctx.getSystemService(NotificationManager::class.java).cancel(ID) }
    }
}
