package com.riziuzi.bamboo.rest

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.widget.RemoteViews
import com.riziuzi.bamboo.R
import com.riziuzi.bamboo.core.BlockStatus
import com.riziuzi.bamboo.core.BlockType
import com.riziuzi.bamboo.core.Rules
import com.riziuzi.bamboo.core.Worked
import com.riziuzi.bamboo.data.BambooDb
import com.riziuzi.bamboo.focus.CheckIns
import com.riziuzi.bamboo.focus.FocusEngine
import com.riziuzi.bamboo.focus.FocusService
import com.riziuzi.bamboo.focus.GoOn
import com.riziuzi.bamboo.core.EndReason
import com.riziuzi.bamboo.plan.DayPlan
import com.riziuzi.bamboo.sleep.SleepEngine
import com.riziuzi.bamboo.voice.VoiceLog
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId

/**
 * Rest: the home-screen widget's Off, for an hour, until tomorrow, or until On. A running focus block ends (with its
 * desk camera and check-in), and no planned block starts or reminds. The night and its alarm stay, so nobody
 * oversleeps because of it; only with Settings › "Off stops the alarm too" they end as well.
 * On ends the rest at once and the plan carries on.
 */
object Rest {
    const val MORNING_MINUTE = 6 * 60

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("rest", Context.MODE_PRIVATE)

    /** Resting until this time (0 when not resting). */
    fun until(ctx: Context): Long = prefs(ctx).getLong("until", 0L)

    fun resting(ctx: Context, now: Long = System.currentTimeMillis()) = until(ctx) > now

    /** Only writes it down, at once; [off] and [on] do the rest. */
    fun mark(ctx: Context, until: Long) = prefs(ctx).edit().putLong("until", until).apply()

    /** Off leaves the night and its alarm alone, unless the student chose otherwise. */
    fun alarmStays(ctx: Context) = !com.riziuzi.bamboo.web.Choices.on(ctx, "offalarm")

    /** Whether the plan's [item] stays quiet now. */
    fun holds(ctx: Context, item: com.riziuzi.bamboo.data.PlanItem, now: Long = System.currentTimeMillis()) =
        resting(ctx, now) && !(item.blockType != BlockType.FOCUS.name && !item.nap && alarmStays(ctx))

    /**
     * With "Off stops the alarm too", an Off "until tomorrow" also takes the night that began at [start]. Off ends by itself
     * in the morning, and then that night is not made up with its last minutes. After an Off of an hour, or after On, it is.
     */
    fun tookNight(ctx: Context, start: Long, now: Long): Boolean {
        if (alarmStays(ctx)) return false
        val end = maxOf(prefs(ctx).getLong("until", 0L), prefs(ctx).getLong("over", 0L))
        return end in (start + 1)..now && (prefs(ctx).getLong("morning", 0L) == end || nextMorning(end - 1) == end)
    }

    /** The next 6 am after [now]. */
    fun nextMorning(now: Long, zone: ZoneId = ZoneId.systemDefault()): Long {
        var day = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        while (true) {
            val t = day.atStartOfDay(zone).plusMinutes(MORNING_MINUTE.toLong()).toInstant().toEpochMilli()
            if (t > now) return t
            day = day.plusDays(1)
        }
    }

    /** Off until tomorrow: until the morning alarm of the coming night, so that a block right after it begins. Without a planned night until 6 am. */
    suspend fun morning(ctx: Context, now: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault()): Long {
        val at = SleepEngine.state(ctx)?.takeIf { !it.nap && it.wakeAtUtc > now }?.wakeAtUtc ?: run {
            val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
            val nights = BambooDb.get(ctx).dao().plan().filter { it.blockType == BlockType.SLEEP_WAKE.name && !it.nap }
            // A night that was ended already is over, although its time still runs: then the next one counts.
            val over = DayPlan.nightOverAt(ctx)
            (-1L..2L).flatMap { d ->
                val day = today.plusDays(d)
                nights.filter { DayPlan.runsOn(it, day) }.map { n -> day.atStartOfDay(zone).plusMinutes(n.startMinute.toLong()).toInstant().toEpochMilli().let { s -> s to s + n.minutes * 60_000L } }
            }.filter { (s, e) -> e > now && !(over in s..e) && e - now < 36 * 3_600_000L }.minOfOrNull { it.second }
        } ?: nextMorning(now, zone)
        prefs(ctx).edit().putLong("morning", at).apply()
        return at
    }

    /** The alarm rings: an Off until tomorrow is over, whatever time the alarm had in the end. */
    suspend fun rang(ctx: Context, now: Long = System.currentTimeMillis()) { if (resting(ctx, now) && prefs(ctx).getLong("morning", 0L) == until(ctx)) { mark(ctx, now); on(ctx) } }

    /** After a restart of the phone: Off still ends by itself. */
    suspend fun recover(ctx: Context, now: Long = System.currentTimeMillis()) { val u = until(ctx); if (u > now) wakeAt(ctx, u) else if (u > 0L) on(ctx) }

    /** Off: rest until [until], or until On. */
    suspend fun off(ctx: Context, until: Long = UNTIL_ON) {
        mark(ctx, until)
        VoiceLog.add("rest:off")
        CheckIns.cancel(ctx)
        val dao = BambooDb.get(ctx).dao()
        val running = dao.runningBlockOf("FOCUS")
        // A check-in waits: Off is no way around it. It counts as not answered.
        if (running != null && dao.active()?.let { it.blockId == running.clientEventId && it.awaitingVoiceReply } == true) FocusEngine.end(ctx, running.clientEventId, EndReason.NO_VOICE_REPLY)
        if (running != null) {
            // The service ends it and shows the result; if Android won't start it now, end the block here.
            runCatching { FocusService.stop(ctx) }.onFailure {
                FocusEngine.end(ctx, running.clientEventId, EndReason.STOPPED_BY_STUDENT)
            }
        }
        // A sleep that is running (or ringing) ends too, and its alarm with it.
        if (!alarmStays(ctx) && SleepEngine.state(ctx) != null) {
            com.riziuzi.bamboo.sleep.SleepService.stop(ctx)
            // If the service could not take it, end it here; ending twice is harmless.
            if (dao.runningBlockOf(BlockType.SLEEP_WAKE.name) != null) SleepEngine.end(ctx, EndReason.STOPPED_BY_STUDENT)
        }
        DayPlan.reschedule(ctx)
        wakeAt(ctx, until)
        RestWidget.refresh(ctx)
    }

    /** A rest with an end: the plan carries on by itself then. */
    private fun wakeAt(ctx: Context, until: Long) {
        val am = ctx.getSystemService(android.app.AlarmManager::class.java) ?: return
        val p = RestWidget.tap(ctx, RestWidget.ACTION_ON, 4604)
        am.cancel(p)
        if (until != UNTIL_ON) runCatching { am.setAndAllowWhileIdle(android.app.AlarmManager.RTC_WAKEUP, until + 500L, p) }
    }

    /** Rest has no end time: it lasts until On. */
    const val UNTIL_ON = Long.MAX_VALUE

    /** On: back to the plan. */
    suspend fun on(ctx: Context) {
        val until = until(ctx)
        // Ended by itself, or by the student.
        val over = until <= System.currentTimeMillis()
        prefs(ctx).edit().putLong("over", if (over) until else 0L).apply()
        mark(ctx, 0L)
        VoiceLog.add("rest:on")
        wakeAt(ctx, UNTIL_ON)
        // On by hand also turns on a night that was ended by hand.
        if (!over) { DayPlan.nightAgain(ctx); GoOn.turnedOn(ctx) }
        DayPlan.reschedule(ctx)
        RestWidget.refresh(ctx)
    }
}

/**
 * How much of today is done, 0..100: the counted minutes of today out of those the plan holds for today. A sleep weighs
 * like 30 minutes. With no plan, today's started blocks stand in for it. Extra minutes never push it past 100.
 */
object DayShare {
    private const val SLEEP = 30

    fun percent(plannedMinutes: Int, plannedSleeps: Int, doneMinutes: Int, doneSleeps: Int): Int {
        val planned = plannedMinutes + plannedSleeps * SLEEP
        if (planned <= 0) return 0
        val done = minOf(doneMinutes, plannedMinutes) + minOf(doneSleeps, plannedSleeps) * SLEEP
        return (done * 100 / planned).coerceIn(0, 100)
    }

    suspend fun today(ctx: Context, now: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault()): Int {
        val dao = BambooDb.get(ctx).dao()
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val start = today.atStartOfDay(zone).toInstant().toEpochMilli()
        val blocks = dao.blocksSince(today.minusDays(1).toString()).first()
        val by = blocks.associateBy { it.clientEventId }
        val minutes = dao.sessionsSince(today.minusDays(1).toString()).first().filter { it.completedAtUtc >= start }.sumOf { Worked.minutes(by[it.blockId], it) }
        val sleeps = blocks.count { it.blockType == BlockType.SLEEP_WAKE.name && it.status == BlockStatus.COMPLETED.name && (it.endedAtUtc ?: 0L) >= start }
        val plan = dao.plan().filter { it.runsOn(today) }
        var planned = plan.filter { it.blockType == BlockType.FOCUS.name }.sumOf { it.minutes }
        var plannedSleeps = plan.count { it.blockType != BlockType.FOCUS.name }
        if (planned + plannedSleeps == 0) {
            planned = blocks.filter { it.blockType == BlockType.FOCUS.name && it.startedAtUtc >= start }.sumOf { Worked.plannedMinutes(it) }
            plannedSleeps = sleeps
        }
        return percent(planned, plannedSleeps, minutes, sleeps)
    }
}

/** The 1 × 1 rest widget (round 4, B with the ring): one button that flips On / Off, today's % in a pinhole. */
class RestWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val pending = goAsync()
        CheckIns.scope.launch {
            try {
                val v = views(context, runCatching { DayShare.today(context) }.getOrDefault(0))
                ids.forEach { manager.updateAppWidget(it, v) }
            } finally {
                pending.finish()
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_ON, ACTION_OFF, ACTION_FLIP -> {
                val pending = goAsync()
                val app = context.applicationContext
                CheckIns.scope.launch {
                    try {
                        val off = when (intent.action) {
                            ACTION_OFF -> true
                            ACTION_ON -> false
                            else -> !Rest.resting(app)
                        }
                        if (off) Rest.off(app, Rest.morning(app)) else Rest.on(app)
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
        const val ACTION_FLIP = "com.riziuzi.bamboo.REST_FLIP"

        internal fun tap(ctx: Context, action: String, code: Int) = PendingIntent.getBroadcast(
            ctx, code, Intent(ctx, RestWidget::class.java).setAction(action),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        fun views(ctx: Context, pct: Int): RemoteViews {
            val resting = Rest.resting(ctx)
            return RemoteViews(ctx.packageName, R.layout.widget_rest).apply {
                setInt(R.id.rest_btn, "setBackgroundResource", if (resting) R.drawable.widget_rest_lit_off else R.drawable.widget_rest_lit_on)
                setTextViewText(R.id.rest_label, if (resting) "Off" else "On")
                setTextColor(R.id.rest_label, if (resting) 0xD9FFFFFF.toInt() else 0xFF0B1A12.toInt())
                setImageViewBitmap(R.id.rest_hole, pinhole(ctx, pct, dim = resting))
                setContentDescription(R.id.rest_btn, (if (resting) "Off" else "On") + ", $pct% of today")
                setOnClickPendingIntent(R.id.rest_btn, tap(ctx, ACTION_FLIP, 4603))
            }
        }

        /** The pinhole: a tiny dark circle with today's %, and a hairline ring that fills with it. */
        fun pinhole(ctx: Context, pct: Int, dim: Boolean): Bitmap {
            val d = ctx.resources.displayMetrics.density
            val px = (18 * d).toInt().coerceAtLeast(18)
            val bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            val k = px / 17f
            val alpha = if (dim) 128 else 255
            val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF0C1411.toInt(); this.alpha = alpha }
            c.drawCircle(px / 2f, px / 2f, px / 2f, fill)
            val r = 7.6f * k
            val oval = RectF(px / 2f - r, px / 2f - r, px / 2f + r, px / 2f + r)
            val track = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1f * k; color = 0x24FFFFFF }
            c.drawArc(oval, 0f, 360f, false, track)
            if (pct > 0) {
                val arc = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE; strokeWidth = 1.1f * k; strokeCap = Paint.Cap.ROUND
                    color = 0xFF9BE8A8.toInt(); this.alpha = alpha
                }
                c.drawArc(oval, -90f, 360f * pct.coerceIn(0, 100) / 100f, false, arc)
            }
            val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xEBFFFFFF.toInt(); this.alpha = if (dim) 128 else 235
                textAlign = Paint.Align.CENTER
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                textSize = (if (pct >= 100) 6.4f else 7.5f) * k
            }
            val y = px / 2f - (text.descent() + text.ascent()) / 2f
            c.drawText(pct.toString(), px / 2f, y, text)
            return bmp
        }

        /** Redraws every placed widget (after On / Off, a check-in, a sleep, a reboot, or the morning). */
        fun refresh(ctx: Context) {
            val app = ctx.applicationContext
            NextWidget.refresh(app)
            val m = AppWidgetManager.getInstance(app) ?: return
            val ids = runCatching { m.getAppWidgetIds(ComponentName(app, RestWidget::class.java)) }.getOrNull() ?: return
            if (ids.isEmpty()) return
            CheckIns.scope.launch {
                val pct = runCatching { DayShare.today(app) }.getOrDefault(0)
                runCatching { m.updateAppWidget(ids, views(app, pct)) }
            }
        }
    }
}
