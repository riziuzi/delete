package com.riziuzi.bamboo.sleep

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.riziuzi.bamboo.focus.FocusEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** The wake-up time arrived: the sleep service starts ringing and opens the push-up screen. */
class WakeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION) return
        SleepService.wake(context)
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
                com.riziuzi.bamboo.rest.RestWidget.refresh(context)
            } finally {
                pending.finish()
            }
        }
    }
}
