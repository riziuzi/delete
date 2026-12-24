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
            ACTION -> SleepService.wake(context)
            RingWatch.ACTION -> if (SleepEngine.state(context)?.ringing == true) SleepService.wake(context) else RingWatch.cancel(context, false)
            RingWatch.ACTION_TEST -> TestAlarm.restart(context)
        }
    }

    companion object {
        const val ACTION = "com.riziuzi.bamboo.WAKE"
    }
}

/** After the phone restarts, Android forgets alarms: set the wake-up alarm and the focus check again. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                SleepEngine.recover(context)
                FocusEngine.recover(context)
                com.riziuzi.bamboo.plan.DayPlan.reschedule(context)
                com.riziuzi.bamboo.focus.Attendance.schedule(context)
                com.riziuzi.bamboo.notify.Notes.daily(context)
                com.riziuzi.bamboo.rest.RestWidget.refresh(context)
            } finally {
                pending.finish()
            }
        }
    }
}
