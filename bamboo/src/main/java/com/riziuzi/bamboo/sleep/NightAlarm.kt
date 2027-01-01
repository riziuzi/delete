package com.riziuzi.bamboo.sleep

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.riziuzi.bamboo.notify.Notes
import com.riziuzi.bamboo.ui.PushupGateActivity
import com.riziuzi.bamboo.voice.VoiceLog

/**
 * The alarm of a night that has not begun yet, because a study block or a nap still runs at bedtime. The block goes on, and
 * the alarm is set all the same ([com.riziuzi.bamboo.plan.DayPlan.nightAlarm] decides when). As soon as the night itself
 * begins, its own alarm takes over ([SleepEngine.start]).
 */
object NightAlarm {
    private const val CODE = 4240
    private const val REF = "ref"
    private const val AT = "at"

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("nightalarm", Context.MODE_PRIVATE)

    /** The night that it belongs to ("plan item @ day"), or null when none is set. */
    fun ref(ctx: Context): String? = prefs(ctx).getString(REF, null)
    fun at(ctx: Context): Long = prefs(ctx).getLong(AT, 0L)

    private fun intent(ctx: Context): PendingIntent = PendingIntent.getBroadcast(
        ctx, CODE, Intent(ctx, WakeReceiver::class.java).setAction(WakeReceiver.ACTION_WAITS),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** Rings at [atUtc], or at once if the phone was off at that time. */
    fun set(ctx: Context, ref: String, atUtc: Long) {
        if (this.ref(ctx) != ref || at(ctx) != atUtc) {
            prefs(ctx).edit().putString(REF, ref).putLong(AT, atUtc).apply()
            VoiceLog.add("nightalarm:set")
        }
        val now = System.currentTimeMillis()
        // Also for a restart before the first PIN. While a nap runs, that place belongs to the alarm of the nap.
        if (atUtc > now && SleepEngine.state(ctx) == null && LockedWake.at(ctx) != atUtc) LockedWake.keep(ctx, atUtc)
        val am = ctx.getSystemService(AlarmManager::class.java)
        val at = maxOf(atUtc, now + 2_000L)
        if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) {
            val show = PendingIntent.getActivity(ctx, CODE + 1, Intent(ctx, PushupGateActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            am.setAlarmClock(AlarmManager.AlarmClockInfo(at, show), intent(ctx))
        } else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent(ctx))
    }

    /** The night has begun, or nothing shall ring for it any more. */
    fun clear(ctx: Context) {
        val at = at(ctx)
        if (ref(ctx) == null) return
        forget(ctx)
        if (SleepEngine.state(ctx) == null && LockedWake.at(ctx) == at) LockedWake.clear(ctx)
    }

    /** The phone was off at its time, and for so long after it that it does not ring any more: that is said. */
    fun missed(ctx: Context) {
        val at = at(ctx)
        val rang = LockedWake.rang(ctx)
        clear(ctx)
        if (!rang) Notes.phoneOff(ctx, at)
    }

    private fun forget(ctx: Context) {
        ctx.getSystemService(AlarmManager::class.java).cancel(intent(ctx))
        prefs(ctx).edit().clear().apply()
    }

    /** Its time has come: it rings like the alarm of every night, with the push-ups. A study block that still runs goes on. */
    suspend fun ring(ctx: Context) {
        val ref = ref(ctx) ?: return
        val at = at(ctx)
        forget(ctx)
        val s = SleepEngine.state(ctx)
        // The night runs after all, with an alarm of its own.
        if (s != null && !s.nap) return
        VoiceLog.add("nightalarm:ring")
        if (s == null) {
            SleepEngine.recover(ctx) // closes a night that only half ended, which would stand in the way
            SleepEngine.start(ctx, at, nap = false, queueId = ref)
        }
        SleepService.wake(ctx)
    }
}
