package com.riziuzi.bamboo.focus

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.riziuzi.bamboo.data.AlarmRow
import com.riziuzi.bamboo.data.BambooDb
import com.riziuzi.bamboo.ui.MainActivity

/**
 * Wakes the app exactly at each 30-minute mark, even when the phone is idle (Doze). Uses an alarm clock, which
 * Android always delivers on time and which may start the focus service from the background.
 */
object Alarms {
    private const val BOUNDARY_CODE = 4100

    private fun boundaryIntent(ctx: Context, blockId: String?, index: Int): PendingIntent {
        val i = Intent(ctx, BoundaryReceiver::class.java)
            .setAction(BoundaryReceiver.ACTION)
            .putExtra(FocusService.EXTRA_BLOCK, blockId)
            .putExtra(FocusService.EXTRA_INDEX, index)
        return PendingIntent.getBroadcast(ctx, BOUNDARY_CODE, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    suspend fun scheduleBoundary(ctx: Context, atUtc: Long, blockId: String, index: Int) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        val pi = boundaryIntent(ctx, blockId, index)
        val exact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
        if (exact) {
            val show = PendingIntent.getActivity(
                ctx, BOUNDARY_CODE + 1, Intent(ctx, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            am.setAlarmClock(AlarmManager.AlarmClockInfo(atUtc, show), pi)
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atUtc, pi)
        }
        BambooDb.get(ctx).dao().putAlarm(AlarmRow(BOUNDARY_CODE, blockId, null, atUtc, "check-in"))
    }

    suspend fun cancelBoundary(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        am.cancel(boundaryIntent(ctx, null, 0))
        BambooDb.get(ctx).dao().dropAlarm(BOUNDARY_CODE)
    }
}
