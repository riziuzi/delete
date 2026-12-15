package com.riziuzi.bamboo.rest

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.riziuzi.bamboo.R
import com.riziuzi.bamboo.data.BambooDb
import com.riziuzi.bamboo.focus.CheckIns
import com.riziuzi.bamboo.focus.FocusEngine
import com.riziuzi.bamboo.focus.FocusService
import com.riziuzi.bamboo.core.EndReason
import com.riziuzi.bamboo.plan.DayPlan
import com.riziuzi.bamboo.voice.VoiceLog
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId

/**
 * Rest: the home-screen widget's Off. It ends a running focus block (and its desk camera and check-in) and keeps
 * planned focus blocks and their reminders quiet until 6 am. Sleep blocks still start, so the morning alarm stays.
 * On ends the rest at once.
 */
object Rest {
    const val MORNING_MINUTE = 6 * 60

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("rest", Context.MODE_PRIVATE)

    /** Resting until this time (0 when not resting). */
    fun until(ctx: Context): Long = prefs(ctx).getLong("until", 0L)

    fun resting(ctx: Context, now: Long = System.currentTimeMillis()) = until(ctx) > now

    /** The next 6 am after [now]. */
    fun nextMorning(now: Long, zone: ZoneId = ZoneId.systemDefault()): Long {
        var day = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        while (true) {
            val t = day.atStartOfDay(zone).plusMinutes(MORNING_MINUTE.toLong()).toInstant().toEpochMilli()
            if (t > now) return t
            day = day.plusDays(1)
        }
    }

    /** Off: rest until morning. */
    suspend fun off(ctx: Context) {
        val now = System.currentTimeMillis()
        prefs(ctx).edit().putLong("until", nextMorning(now)).apply()
        VoiceLog.add("rest:off")
        CheckIns.cancel(ctx)
        val running = BambooDb.get(ctx).dao().runningBlockOf("FOCUS")
        if (running != null) {
            // The service ends it and shows the result; if Android won't start it now, end the block here.
            runCatching { FocusService.stop(ctx) }.onFailure {
                FocusEngine.end(ctx, running.clientEventId, EndReason.STOPPED_BY_STUDENT)
            }
        }
        DayPlan.reschedule(ctx)
        RestWidget.refresh(ctx)
    }

    /** On: back to the plan. */
    suspend fun on(ctx: Context) {
        prefs(ctx).edit().putLong("until", 0L).apply()
        VoiceLog.add("rest:on")
        DayPlan.reschedule(ctx)
        RestWidget.refresh(ctx)
    }
}

/** A small On / Off widget: the lit half is the state now. */
class RestWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { manager.updateAppWidget(it, views(context)) }
    }

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_ON, ACTION_OFF -> {
                val pending = goAsync()
                CheckIns.scope.launch {
                    try {
                        if (intent.action == ACTION_OFF) Rest.off(context.applicationContext) else Rest.on(context.applicationContext)
                    } finally {
                        pending.finish()
                    }
                }
            }
            else -> super.onReceive(context, intent)
        }
    }

    companion object {
        const val ACTION_ON = "com.riziuzi.bamboo.REST_ON"
        const val ACTION_OFF = "com.riziuzi.bamboo.REST_OFF"

        private fun tap(ctx: Context, action: String, code: Int) = PendingIntent.getBroadcast(
            ctx, code, Intent(ctx, RestWidget::class.java).setAction(action),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        fun views(ctx: Context): RemoteViews {
            val resting = Rest.resting(ctx)
            return RemoteViews(ctx.packageName, R.layout.widget_rest).apply {
                setInt(R.id.rest_on, "setBackgroundResource", if (resting) 0 else R.drawable.widget_rest_lit_on)
                setInt(R.id.rest_off, "setBackgroundResource", if (resting) R.drawable.widget_rest_lit_off else 0)
                setTextColor(R.id.rest_on, if (resting) 0x80FFFFFF.toInt() else 0xFF06140F.toInt())
                setTextColor(R.id.rest_off, if (resting) 0xFFFFFFFF.toInt() else 0x80FFFFFF.toInt())
                setOnClickPendingIntent(R.id.rest_on, tap(ctx, ACTION_ON, 4601))
                setOnClickPendingIntent(R.id.rest_off, tap(ctx, ACTION_OFF, 4602))
            }
        }

        /** Redraws every placed widget (after On / Off, a reboot, or the morning). */
        fun refresh(ctx: Context) {
            val m = AppWidgetManager.getInstance(ctx) ?: return
            val ids = runCatching { m.getAppWidgetIds(ComponentName(ctx, RestWidget::class.java)) }.getOrNull() ?: return
            if (ids.isNotEmpty()) m.updateAppWidget(ids, views(ctx))
        }
    }
}
