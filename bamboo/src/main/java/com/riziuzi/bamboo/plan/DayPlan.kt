package com.riziuzi.bamboo.plan

import com.riziuzi.bamboo.data.DayChange
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.riziuzi.bamboo.R
import com.riziuzi.bamboo.core.BlockStatus
import com.riziuzi.bamboo.core.BlockType
import com.riziuzi.bamboo.core.EndReason
import com.riziuzi.bamboo.core.Ids
import com.riziuzi.bamboo.core.Rules
import com.riziuzi.bamboo.data.AlarmRow
import com.riziuzi.bamboo.data.BambooDb
import com.riziuzi.bamboo.data.BlockRow
import com.riziuzi.bamboo.data.Letters
import com.riziuzi.bamboo.data.PlanItem
import com.riziuzi.bamboo.data.PlannedBlock
import com.riziuzi.bamboo.focus.FocusEngine
import com.riziuzi.bamboo.focus.FocusService
import com.riziuzi.bamboo.focus.FocusTiming
import com.riziuzi.bamboo.sleep.SleepEngine
import com.riziuzi.bamboo.sleep.SleepService
import com.riziuzi.bamboo.ui.MainActivity
import com.riziuzi.bamboo.voice.VoiceLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * The student's daily plan (handbook Ch 1 and 2): focus blocks and sleep or nap blocks placed anywhere in the
 * day, in any order. The plan repeats every day. Five minutes before a planned block a quiet reminder comes; at
 * its time the block starts by itself, even with Bamboo closed. Only the next block's alarms are set at any time.
 */
object DayPlan {
    const val REMIND_MINUTES = 5
    private const val REMIND_CODE = 4300
    private const val START_CODE = 4301
    private const val NOTE_ID = 61
    private const val CHANNEL = "plan"

    /** A planned start is kept only if its alarm fires within this long (not hours late after the phone was off). */
    private const val LATE_LIMIT_MS = 10 * 60_000L

    private val timeFmt = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)

    /** Day 1 (Ch 1): night sleep that ends with the morning wake-up and push-ups, and one focus block. */
    private val STARTER = listOf(
        PlanItem("starter-focus", BlockType.FOCUS.name, startMinute = 9 * 60, minutes = 120, nap = false, createdAtUtc = 0),
        PlanItem("starter-sleep", BlockType.SLEEP_WAKE.name, startMinute = 23 * 60, minutes = 7 * 60 + 30, nap = false, createdAtUtc = 0),
    )

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("plan", Context.MODE_PRIVATE)

    /** On the first day the plan is filled with the starter plan; after that it is the student's to change. */
    suspend fun seedIfNew(ctx: Context) {
        val p = prefs(ctx)
        if (p.getBoolean("seeded", false)) return
        val dao = BambooDb.get(ctx).dao()
        if (dao.plan().isEmpty()) {
            val now = System.currentTimeMillis()
            STARTER.forEach { dao.putPlanItem(it.copy(createdAtUtc = now)) }
        }
        p.edit().putBoolean("seeded", true).apply()
    }

    // ---------------- times ----------------

    fun label(minuteOfDay: Int): String = LocalTime.of((minuteOfDay / 60) % 24, minuteOfDay % 60).format(timeFmt)

    fun endMinute(item: PlanItem): Int = (item.startMinute + item.minutes) % (24 * 60)

    /** The next time [item] starts after [now] (today if still ahead, else tomorrow). */
    fun nextStart(item: PlanItem, now: Long, zone: ZoneId = ZoneId.systemDefault()): Long {
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        var day = today
        while (true) {
            val start = day.atStartOfDay(zone).plusMinutes(item.startMinute.toLong()).toInstant().toEpochMilli()
            if (start > now) return start
            day = day.plusDays(1)
        }
    }

    data class Next(val item: PlanItem, val startUtc: Long)

    fun next(items: List<PlanItem>, now: Long, zone: ZoneId = ZoneId.systemDefault()): Next? =
        items.map { Next(it, nextStart(it, now, zone)) }.minByOrNull { it.startUtc }

    /**
     * The next block that will really start: today's copy of a block skipped on the arc, or already started by hand,
     * is passed over (it is back tomorrow). The side panel, Schedule and the plan's alarms all use this one.
     */
    fun upcoming(ctx: Context, items: List<PlanItem>, now: Long, zone: ZoneId = ZoneId.systemDefault()): Next? {
        val p = prefs(ctx)
        return items.map { item ->
            var start = nextStart(item, now, zone)
            val day = Instant.ofEpochMilli(start).atZone(zone).toLocalDate()
            if (p.getBoolean("skip:${item.id}@$day", false) || p.getBoolean("taken:${item.id}@$day", false)) start = nextStart(item, start, zone)
            Next(item, start)
        }.minByOrNull { it.startUtc }
    }

    /** The block in [items] (other than [candidate] itself) that [candidate] would overlap, if any. */
    fun overlap(items: List<PlanItem>, candidate: PlanItem): PlanItem? {
        val day = 24 * 60
        fun spans(i: PlanItem) = listOf(-day, 0, day).map { shift -> (i.startMinute + shift) until (i.startMinute + shift + i.minutes) }
        val mine = spans(candidate)
        return items.filter { it.id != candidate.id }.firstOrNull { other ->
            spans(other).any { o -> mine.any { m -> m.first < o.last + 1 && o.first < m.last + 1 } }
        }
    }

    /** Today's copy of [item] was started by hand (from Today's slots), so it won't start again by itself today. */
    fun takeByHand(ctx: Context, item: PlanItem, zone: ZoneId = ZoneId.systemDefault()) {
        val day = java.time.LocalDate.now(zone)
        prefs(ctx).edit().putBoolean("taken:${item.id}@$day", true).apply()
        record(ctx, item.id, day, DayChange.TAKEN, true)
    }

    /**
     * Round 14 (plan A), once: runs started by hand before build 67 kept their planned block in the app's notes
     * ("slot:<run>" in [ui]); the run itself now says it ([BlockRow.planRef]), on the day it started.
     */
    suspend fun linkOldRuns(ctx: Context, ui: android.content.SharedPreferences) {
        val p = prefs(ctx)
        if (p.getBoolean("linkedOldRuns", false)) return
        runCatching {
            val dao = BambooDb.get(ctx).dao()
            ui.all.forEach { (k, v) ->
                if (!k.startsWith("slot:") || v !is String) return@forEach
                val b = dao.block(k.removePrefix("slot:")) ?: return@forEach
                val day = Instant.ofEpochMilli(b.startedAtUtc).atZone(ZoneId.of(b.timezone)).toLocalDate()
                dao.linkPlan(b.clientEventId, ref(v, day))
            }
            p.edit().putBoolean("linkedOldRuns", true).apply()
        }
    }

    /** "plan item @ day": the day's copy of a planned block, as runs ([BlockRow.planRef]) and [PlannedBlock] name it. */
    fun ref(itemId: String, day: java.time.LocalDate = java.time.LocalDate.now()): String = "$itemId@$day"

    /**
     * Round 14 (plan A): one day's change to the plan is kept in the database too ([DayChange]), next to the quick
     * copy here that the arc reads while it draws.
     */
    private fun record(ctx: Context, itemId: String, day: java.time.LocalDate, kind: String, on: Boolean) {
        val app = ctx.applicationContext
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
            runCatching {
                val dao = BambooDb.get(app).dao()
                val r = ref(itemId, day)
                if (on) dao.putDayChange(DayChange(r, kind, itemId, day.toString(), System.currentTimeMillis()))
                else dao.dropDayChange(r, kind)
            }
        }
    }

    /**
     * Round 10, the lantern arc: [item] is skipped today (swiped off the arc). It won't start by itself today, and its
     * string hangs empty with the dashed lantern that undoes it ([unskip]). Tomorrow it is back.
     */
    fun skipToday(ctx: Context, item: PlanItem, zone: ZoneId = ZoneId.systemDefault()) {
        val day = java.time.LocalDate.now(zone)
        prefs(ctx).edit().putBoolean("skip:${item.id}@$day", true).putBoolean("taken:${item.id}@$day", true).apply()
        record(ctx, item.id, day, DayChange.SKIP, true)
    }

    /** A block started early by hand was cancelled in its first seconds: today's copy is given back (unless skipped). */
    fun untake(ctx: Context, itemId: String, zone: ZoneId = ZoneId.systemDefault()) {
        val day = java.time.LocalDate.now(zone)
        val p = prefs(ctx)
        if (p.getBoolean("skip:$itemId@$day", false)) return
        p.edit().remove("taken:$itemId@$day").apply()
        record(ctx, itemId, day, DayChange.TAKEN, false)
    }

    fun unskip(ctx: Context, item: PlanItem, zone: ZoneId = ZoneId.systemDefault()) {
        val day = java.time.LocalDate.now(zone)
        val p = prefs(ctx)
        if (!p.getBoolean("skip:${item.id}@$day", false)) return
        p.edit().remove("skip:${item.id}@$day").remove("taken:${item.id}@$day").apply()
        record(ctx, item.id, day, DayChange.SKIP, false)
    }

    /** The plan items skipped today. */
    fun skippedToday(ctx: Context, items: List<PlanItem>, zone: ZoneId = ZoneId.systemDefault()): Set<String> {
        val day = java.time.LocalDate.now(zone)
        val p = prefs(ctx)
        return items.filter { p.getBoolean("skip:${it.id}@$day", false) }.map { it.id }.toSet()
    }

    /**
     * Round 12: [item] is being removed from the plan. Today's copy is kept (for today only), so a lantern already done
     * today stays in today's sky; what was done is never lost either way (the block and its check-ins are kept).
     */
    fun keepGoneToday(ctx: Context, item: PlanItem, zone: ZoneId = ZoneId.systemDefault()) {
        val day = java.time.LocalDate.now(zone).toString()
        val p = prefs(ctx)
        val kept = if (p.getString("goneDay", null) == day) p.getStringSet("gone", emptySet()).orEmpty() else emptySet()
        val line = listOf(item.id, item.blockType, item.startMinute, item.minutes, item.nap, item.plant, item.subject.orEmpty()).joinToString("|")
        p.edit().putString("goneDay", day).putStringSet("gone", kept.filterNot { it.startsWith(item.id + "|") }.toSet() + line).apply()
        record(ctx, item.id, java.time.LocalDate.parse(day), DayChange.KEEP, true)
    }

    /** The plan items removed today (see [keepGoneToday]); empty on any other day. */
    fun goneToday(ctx: Context, zone: ZoneId = ZoneId.systemDefault()): List<PlanItem> {
        val p = prefs(ctx)
        if (p.getString("goneDay", null) != java.time.LocalDate.now(zone).toString()) return emptyList()
        return p.getStringSet("gone", emptySet()).orEmpty().mapNotNull { line ->
            val f = line.split("|", limit = 7)
            if (f.size < 7) return@mapNotNull null
            runCatching {
                PlanItem(f[0], f[1], f[2].toInt(), f[3].toInt(), f[4].toBoolean(), 0L, f[6].ifEmpty { null }, f[5].toInt())
            }.getOrNull()
        }
    }

    fun title(item: PlanItem): String = when {
        item.blockType == BlockType.FOCUS.name -> item.subject?.trim()?.takeIf { it.isNotEmpty() } ?: "Focus"
        item.nap -> "Nap"
        else -> "Night sleep"
    }

    // ---------------- alarms ----------------

    private fun pending(ctx: Context, code: Int, action: String, item: PlanItem?, startUtc: Long): PendingIntent {
        val i = Intent(ctx, PlanReceiver::class.java).setAction(action)
            .putExtra(PlanReceiver.EXTRA_ITEM, item?.id)
            .putExtra(PlanReceiver.EXTRA_START, startUtc)
        return PendingIntent.getBroadcast(ctx, code, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun setAt(ctx: Context, atUtc: Long, pi: PendingIntent) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) {
            val show = PendingIntent.getActivity(
                ctx, START_CODE + 10, Intent(ctx, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            am.setAlarmClock(AlarmManager.AlarmClockInfo(atUtc, show), pi)
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atUtc, pi)
        }
    }

    /** Tests: keep the plan's alarms off so a planned block never starts in the middle of a test. */
    @Volatile var alarmsOff = false

    /** Sets the reminder and start alarms for the next planned block (and clears the old ones). */
    suspend fun reschedule(ctx: Context) {
        val dao = BambooDb.get(ctx).dao()
        val am = ctx.getSystemService(AlarmManager::class.java)
        am.cancel(pending(ctx, REMIND_CODE, PlanReceiver.ACTION_REMIND, null, 0))
        am.cancel(pending(ctx, START_CODE, PlanReceiver.ACTION_START, null, 0))
        dao.dropAlarm(REMIND_CODE)
        dao.dropAlarm(START_CODE)
        // Test mode (a practice copy) never starts real blocks by itself.
        if (alarmsOff || com.riziuzi.bamboo.sandbox.Sandbox.isOn(ctx)) return
        val now = System.currentTimeMillis()
        // Resting (the widget's Off): nothing starts or reminds, sleep included, until On.
        if (com.riziuzi.bamboo.rest.Rest.resting(ctx, now)) return
        // Today's skipped or already-started blocks are passed over, so the alarm is for the block that will start.
        val n = upcoming(ctx, dao.plan(), now) ?: return
        setAt(ctx, n.startUtc, pending(ctx, START_CODE, PlanReceiver.ACTION_START, n.item, n.startUtc))
        dao.putAlarm(AlarmRow(START_CODE, null, null, n.startUtc, "plan-start"))
        val remindAt = n.startUtc - REMIND_MINUTES * 60_000L
        if (remindAt > now + 5_000) {
            setAt(ctx, remindAt, pending(ctx, REMIND_CODE, PlanReceiver.ACTION_REMIND, n.item, n.startUtc))
            dao.putAlarm(AlarmRow(REMIND_CODE, null, null, remindAt, "plan-remind"))
        }
    }

    // ---------------- when the alarms fire ----------------

    private fun ensureChannel(ctx: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        ctx.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "Planned blocks", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "A quiet note five minutes before a planned block starts by itself."
                setSound(null, null)
                enableVibration(true)
            },
        )
    }

    private fun note(ctx: Context, title: String, text: String) {
        // Round 3: planned-block notes are gone; the lanterns on the arc show what was planned, skipped or done.
        if (!NOTES) return
        ensureChannel(ctx)
        val open = PendingIntent.getActivity(
            ctx, NOTE_ID, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_bamboo)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .build()
        runCatching { ctx.getSystemService(NotificationManager::class.java).notify(NOTE_ID, n) }
    }

    private const val NOTES = false

    suspend fun onRemind(ctx: Context, itemId: String?, startUtc: Long) {
        val item = itemId?.let { BambooDb.get(ctx).dao().planItem(it) } ?: return
        val at = label(item.startMinute)
        val text = if (item.blockType == BlockType.FOCUS.name) {
            "Starts by itself in $REMIND_MINUTES minutes · ${lengthText(item.minutes)}, a check-in every 30 minutes."
        } else {
            "The wind-down starts by itself in $REMIND_MINUTES minutes · wake at ${label(endMinute(item))} with ${com.riziuzi.bamboo.sleep.pushupsLabel(com.riziuzi.bamboo.sleep.WakePushups.now(ctx))}."
        }
        note(ctx, "${title(item)} at $at", text)
    }

    /**
     * A planned block's time has come: start it by itself. If another block is still running, the planned one is
     * skipped and recorded as missed. Each day's copy is handled once (its id is "plan item @ day").
     */
    suspend fun onStart(ctx: Context, itemId: String?, startUtc: Long) {
        val dao = BambooDb.get(ctx).dao()
        try {
            val item = itemId?.let { dao.planItem(it) } ?: return
            val now = System.currentTimeMillis()
            if (now - startUtc > LATE_LIMIT_MS || startUtc - now > 60_000L) return
            val zone = ZoneId.systemDefault()
            val day = Instant.ofEpochMilli(startUtc).atZone(zone).toLocalDate()
            val queueId = "${item.id}@$day"
            if (dao.planned(queueId) != null) return
            // Started early by hand from the tag sheet's Today's slots: today's copy is done already.
            if (prefs(ctx).getBoolean("taken:$queueId", false)) return
            // Round 14: or the run says so itself (pulled off the arc early, on another phone's copy of the data...).
            if (dao.runForPlan(queueId) != null) return
            val focus = item.blockType == BlockType.FOCUS.name
            if (com.riziuzi.bamboo.rest.Rest.resting(ctx, now)) {
                VoiceLog.add("plan:skip-resting")
                return
            }
            val endUtc = startUtc + item.minutes * 60_000L
            dao.putPlanned(
                PlannedBlock(
                    id = queueId,
                    blockType = item.blockType,
                    habitDay = Rules.habitDay(startUtc, zone).toString(),
                    slotBucket = Rules.slotAt(startUtc, zone).name,
                    plannedStartUtc = startUtc,
                    plannedEndUtc = endUtc,
                    targetSessions = if (focus) Rules.sessionsFor(item.minutes) else 1,
                    timezone = zone.id,
                    createdAtUtc = now,
                ),
            )
            val running = dao.runningBlock()
            if (running != null) {
                recordSkipped(ctx, item, queueId, startUtc, now)
                note(ctx, "Planned ${title(item).lowercase()} skipped", "${title(item)} at ${label(item.startMinute)} didn't start: another block was still running.")
                return
            }
            VoiceLog.add("plan:start:${item.blockType}")
            if (focus) {
                // The block grows its own plant, and its subject is the check-in's first guess.
                item.subject?.let { com.riziuzi.bamboo.text.Subjects.choose(ctx, it) }
                FocusEngine.start(ctx, item.minutes, queueId, plant = item.plant, title = null)
                com.riziuzi.bamboo.ui.plants.PlantShop.markUsed(ctx, item.plant)
                FocusService.start(ctx)
            } else {
                SleepEngine.start(ctx, maxOf(endUtc, now + 10 * 60_000L), item.nap, queueId)
                SleepService.start(ctx)
            }
        } finally {
            reschedule(ctx)
        }
    }

    private suspend fun recordSkipped(ctx: Context, item: PlanItem, queueId: String, startUtc: Long, now: Long) {
        val dao = BambooDb.get(ctx).dao()
        val zone = ZoneId.systemDefault()
        val focus = item.blockType == BlockType.FOCUS.name
        val block = BlockRow(
            clientEventId = Ids.new(),
            queueId = queueId,
            blockType = item.blockType,
            habitDay = Rules.habitDay(startUtc, zone).toString(),
            slotBucket = Rules.slotAt(startUtc, zone).name,
            plannedMinutes = item.minutes,
            targetSessions = if (focus) Rules.sessionsFor(item.minutes) else 1,
            completedSessions = 0,
            status = BlockStatus.MISSED.name,
            endReason = EndReason.BLOCK_RUNNING.name,
            startedAtUtc = startUtc,
            endedAtUtc = now,
            timezone = zone.id,
            sessionMs = if (focus) FocusTiming.sessionMs(ctx) else item.minutes * 60_000L,
            schemaVersion = Rules.SCHEMA_VERSION,
            ruleVersion = Rules.VERSION,
        )
        dao.insertBlock(block)
        dao.enqueue(Letters.blockStarted(block, now))
        dao.enqueue(Letters.blockEnded(block, now))
    }

    fun lengthText(minutes: Int): String {
        val h = minutes / 60
        val m = minutes % 60
        return when {
            h == 0 -> "$m min"
            m == 0 -> "$h h"
            else -> "$h h $m min"
        }
    }

    /** "today", "tomorrow" or the weekday, for the next-block line. */
    fun dayWord(startUtc: Long, now: Long, zone: ZoneId = ZoneId.systemDefault()): String {
        val d = Instant.ofEpochMilli(startUtc).atZone(zone).toLocalDate()
        val today = LocalDate.now(zone)
        return when (d) {
            today -> "today"
            today.plusDays(1) -> "tomorrow"
            else -> d.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, Locale.ENGLISH)
        }
    }
}

/** The reminder and start alarms of the daily plan. */
class PlanReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != ACTION_REMIND && action != ACTION_START) return
        val item = intent.getStringExtra(EXTRA_ITEM)
        val start = intent.getLongExtra(EXTRA_START, 0)
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                if (action == ACTION_REMIND) DayPlan.onRemind(context, item, start) else DayPlan.onStart(context, item, start)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_REMIND = "com.riziuzi.bamboo.PLAN_REMIND"
        const val ACTION_START = "com.riziuzi.bamboo.PLAN_START"
        const val EXTRA_ITEM = "item"
        const val EXTRA_START = "start"
    }
}
