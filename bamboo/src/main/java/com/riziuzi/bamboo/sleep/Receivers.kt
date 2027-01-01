package com.riziuzi.bamboo.sleep

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.riziuzi.bamboo.focus.FocusEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * The wake-up time arrived: the sleep service starts ringing and opens the push-up screen. Round 15: also the
 * [RingWatch] going off, which means Bamboo was killed while an alarm rang: it rings again.
 */
class WakeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            // Without a night it can only be the alarm that waited for one (it also rang before the first PIN).
            ACTION -> if (SleepEngine.state(context) == null && NightAlarm.ref(context) != null) waits(context) else SleepService.wake(context)
            ACTION_WAITS -> waits(context)
            ACTION_SOFT -> if (SleepEngine.state(context)?.ringing == false) SleepService.soft(context)
            RingWatch.ACTION -> if (SleepEngine.state(context)?.ringing == true) SleepService.wake(context) else RingWatch.cancel(context, false)
            RingWatch.ACTION_TEST -> TestAlarm.restart(context)
            // "Set the alarm again" on the note after a night that was ended early.
            ACTION_AGAIN -> {
                val at = intent.getLongExtra(EXTRA_AT, 0L)
                com.riziuzi.bamboo.notify.Notes.hideNoAlarm(context)
                if (at < System.currentTimeMillis() + 60_000L || SleepEngine.state(context) != null) return
                val pending = goAsync()
                CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
                    try { SleepEngine.start(context, at, nap = false); SleepService.start(context) } finally { pending.finish() }
                }
            }
        }
    }

    private fun waits(context: Context) {
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch { try { NightAlarm.ring(context) } finally { pending.finish() } }
    }

    companion object {
        const val ACTION = "com.riziuzi.bamboo.WAKE"

        /** The alarm of a night that could not begin yet ([NightAlarm]). */
        const val ACTION_WAITS = "com.riziuzi.bamboo.WAKE_WAITS"

        /** The night begins again, with the alarm where it was. */
        const val ACTION_AGAIN = "com.riziuzi.bamboo.SLEEP_AGAIN"
        const val EXTRA_AT = "at"

        /** The soft music before the alarm begins. */
        const val ACTION_SOFT = "com.riziuzi.bamboo.WAKE_SOFT"
    }
}

/**
 * After the phone restarts, Android forgets alarms: set the wake-up alarm and the focus check again. An alarm that rang
 * when the phone was switched off rings again. The same after an update of the app, and when the clock or the time zone
 * changes, because the plan is written in the time of the day.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val started = intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_MY_PACKAGE_REPLACED
        if (!started && intent.action !in CLOCK) return
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                val none = SleepEngine.state(context) == null
                val s = SleepEngine.recover(context)
                if (started) {
                    LockedWake.handOver(context)
                    // The phone is watched again, and an alarm that was ringing rings.
                    if (s != null) SleepService.start(context)
                    // No night ran before the phone went off: was it off over a whole planned night?
                    else if (none && intent.action == Intent.ACTION_BOOT_COMPLETED) runCatching { com.riziuzi.bamboo.plan.DayPlan.sayLostNight(context, System.currentTimeMillis() - android.os.SystemClock.elapsedRealtime()) }
                }
                // A study block that still runs gets its service back: the notification, the check-ins and the blocked apps.
                if (FocusEngine.recover(context) != null && started) runCatching { com.riziuzi.bamboo.focus.FocusService.start(context) }
                com.riziuzi.bamboo.rest.Rest.recover(context)
                com.riziuzi.bamboo.plan.DayPlan.reschedule(context)
                com.riziuzi.bamboo.focus.Attendance.schedule(context)
                com.riziuzi.bamboo.notify.Notes.daily(context)
                com.riziuzi.bamboo.focus.Back.daily(context)
                com.riziuzi.bamboo.focus.Loop.recover(context)
                com.riziuzi.bamboo.phone.Steps.hourly(context)
                com.riziuzi.bamboo.phone.KuroWatch.ensure(context)
                com.riziuzi.bamboo.rest.RestWidget.refresh(context)
                com.riziuzi.bamboo.pay.Pro.remind(context)
            } finally {
                pending.finish()
            }
        }
    }

    private companion object {
        val CLOCK = setOf(Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED, "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED")
    }
}
