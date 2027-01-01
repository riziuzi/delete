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
import com.riziuzi.bamboo.focus.Gap
import com.riziuzi.bamboo.focus.BeginSound
import com.riziuzi.bamboo.focus.GoOn
import com.riziuzi.bamboo.sleep.LockedWake
import com.riziuzi.bamboo.sleep.NightAlarm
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

    /**
     * The first day's plan, so that Home never opens without lanterns. Build 85 left it empty on new phones: such a
     * phone gets its lanterns now, once, unless somebody has already taken a block off there.
     */
    suspend fun seedIfNew(ctx: Context) {
        val p = prefs(ctx)
        if (p.getBoolean("lanterns", false)) return
        val dao = BambooDb.get(ctx).dao()
        if (dao.plan().isEmpty() && !p.contains("goneDay")) {
            val now = System.currentTimeMillis()
            STARTER.forEach { dao.putPlanItem(it.copy(createdAtUtc = now)) }
            p.edit().putBoolean("example", true).apply()
        }
        p.edit().putBoolean("seeded", true).putBoolean("lanterns", true).apply()
    }

    // ---------------- times ----------------

    fun label(minuteOfDay: Int): String = LocalTime.of((minuteOfDay / 60) % 24, minuteOfDay % 60).format(timeFmt).lowercase()

    fun endMinute(item: PlanItem): Int = (item.startMinute + item.minutes) % (24 * 60)

    /** Whether [item] runs on [day] of the week ([PlanItem.days]). */
    fun runsOn(item: PlanItem, day: LocalDate): Boolean = item.runsOn(day)

    /** The blocks of [items] that run on [day]. */
    fun on(items: List<PlanItem>, day: LocalDate = LocalDate.now()): List<PlanItem> = items.filter { runsOn(it, day) }

    /** The plan of a new phone, as nobody has touched it yet. It says nothing about what the student wants. */
    fun untouched(item: PlanItem): Boolean = STARTER.any { it.id == item.id && it.startMinute == item.startMinute && it.minutes == item.minutes && it.subject == item.subject }

    /**
     * The part of [items] that begins by itself. On a new phone the first plan is only an example: nobody set that alarm
     * or that block, so neither starts, rings or reminds. It is the student's own plan once anything in it was changed,
     * and one of its blocks is once it was used. Phones from before build 89 have no example.
     */
    fun real(ctx: Context, items: List<PlanItem>): List<PlanItem> {
        val p = prefs(ctx)
        if (!p.getBoolean("example", false) || items.size != STARTER.size || !items.all { untouched(it) && it.days and 127 == 127 }) return items
        return items.filter { p.getBoolean("own:${it.id}", false) }
    }

    /**
     * [was] is moved to the time of [to]. Each day's copy of a block begins once. If today's copy had its turn already (it
     * ran, was cancelled or was missed) and the new time is still ahead today, the block goes on as a new one, so that it
     * begins at that time like a block that was just added. A block that was finished today goes on as a new one also when its new
     * time runs already: then the student is asked ([GoOn]). What is left out today stays left out.
     */
    suspend fun anew(ctx: Context, was: PlanItem, to: PlanItem, now: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault()): PlanItem {
        if (was.startMinute == to.startMinute || kindOfNight(to)) return to
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val start = today.atStartOfDay(zone).plusMinutes(to.startMinute.toLong()).toInstant().toEpochMilli()
        if (!runsOn(to, today) || start + to.minutes * 60_000L <= now) return to
        val ref = ref(was.id, today)
        val p = prefs(ctx)
        val dao = BambooDb.get(ctx).dao()
        val run = dao.runForPlan(ref)
        if (p.getBoolean("skip:$ref", false) || run?.status == BlockStatus.IN_PROGRESS.name) return to
        if (start <= now && dao.runsForPlan(ref).none { it.endReason == EndReason.ALL_SESSIONS_DONE.name }) return to
        return if (run != null || p.getBoolean("taken:$ref", false) || dao.planned(ref) != null) to.copy(id = Ids.new(), createdAtUtc = now) else to
    }

    private fun kindOfNight(i: PlanItem) = i.blockType != BlockType.FOCUS.name && !i.nap

    /** The next time [item] starts after [now] (today if still ahead, else on its next day). Never, if it has no day. */
    fun nextStart(item: PlanItem, now: Long, zone: ZoneId = ZoneId.systemDefault()): Long {
        if (item.days and 127 == 0) return Long.MAX_VALUE
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        var day = today
        while (true) {
            val start = day.atStartOfDay(zone).plusMinutes(item.startMinute.toLong()).toInstant().toEpochMilli()
            if (start > now && runsOn(item, day)) return start
            day = day.plusDays(1)
        }
    }

    data class Next(val item: PlanItem, val startUtc: Long)

    fun next(items: List<PlanItem>, now: Long, zone: ZoneId = ZoneId.systemDefault()): Next? =
        items.map { Next(it, nextStart(it, now, zone)) }.filter { it.startUtc < Long.MAX_VALUE }.minByOrNull { it.startUtc }

    /**
     * The next block that will really start: today's copy of a block skipped on the arc, or already started by hand,
     * is passed over (it is back tomorrow). The side panel, Schedule and the plan's alarms all use this one.
     */
    fun upcoming(ctx: Context, items: List<PlanItem>, now: Long, zone: ZoneId = ZoneId.systemDefault()): Next? = upcoming(ctx, items, now, zone, all = true)

    /** The same for everything that announces a block: one that waits for a tap after a stop ([GoOn.holds]) does not begin by itself. */
    fun announced(ctx: Context, items: List<PlanItem>, now: Long, zone: ZoneId = ZoneId.systemDefault()): Next? = upcoming(ctx, items, now, zone, all = false)

    private fun upcoming(ctx: Context, items: List<PlanItem>, now: Long, zone: ZoneId, all: Boolean): Next? {
        val p = prefs(ctx)
        fun start(item: PlanItem, from: Long): Long {
            val start = nextStart(item, from, zone)
            if (start == Long.MAX_VALUE) return start
            val day = Instant.ofEpochMilli(start).atZone(zone).toLocalDate()
            return if (p.getBoolean("skip:${item.id}@$day", false) || p.getBoolean("taken:${item.id}@$day", false) || (!all && GoOn.holds(ctx, item, ref(item.id, day)))) nextStart(item, start, zone) else start
        }
        // Today may be different from the other days (OneDay): from four in the morning the usual plan counts again.
        val k = OneDay.kept(ctx, now)
        val l = if (k == null) items.map { Next(it, start(it, now)) } else OneDay.starts(items, OneDay.later(k, items), now, OneDay.turnAt(k.day, zone), ::start)
        return l.filter { it.startUtc < Long.MAX_VALUE }.minByOrNull { it.startUtc }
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
        prefs(ctx).edit().putBoolean("taken:${item.id}@$day", true).putBoolean("own:${item.id}", true).apply()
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
    fun skipToday(ctx: Context, item: PlanItem, zone: ZoneId = ZoneId.systemDefault()) = skipOn(ctx, item, java.time.LocalDate.now(zone))

    /** The same for another day: the student gets up later on it ([com.riziuzi.bamboo.sleep.SleepEngine.later]). */
    fun skipOn(ctx: Context, item: PlanItem, day: java.time.LocalDate) {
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
        p.edit().remove("skip:${item.id}@$day").remove("taken:${item.id}@$day").remove("hold:${item.id}@$day").apply()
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
        val line = OneDay.write(listOf(item))
        p.edit().putString("goneDay", day).putStringSet("gone", kept.filterNot { l -> OneDay.read(l).any { it.id == item.id } }.toSet() + line).apply()
        record(ctx, item.id, java.time.LocalDate.parse(day), DayChange.KEEP, true)
    }

    /** The plan items removed today (see [keepGoneToday]); empty on any other day. */
    fun goneToday(ctx: Context, zone: ZoneId = ZoneId.systemDefault()): List<PlanItem> {
        val p = prefs(ctx)
        if (p.getString("goneDay", null) != java.time.LocalDate.now(zone).toString()) return emptyList()
        return p.getStringSet("gone", emptySet()).orEmpty().flatMap { OneDay.read(it) }.map { it.copy(createdAtUtc = 0L) }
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

    /** Sets the reminder and start alarms for the next planned block (and clears the old ones), and looks whether a block is missed now. */
    suspend fun reschedule(ctx: Context) {
        alarms(ctx)
        if (!alarmsOff && !com.riziuzi.bamboo.sandbox.Sandbox.isOn(ctx)) runCatching { GoOn.watch(ctx); com.riziuzi.bamboo.focus.Attendance.planned(ctx) }
        if (!com.riziuzi.bamboo.sandbox.Sandbox.isOn(ctx)) com.riziuzi.bamboo.phone.KuroWatch.ensure(ctx)
    }

    /** When the last night ended. */
    internal fun nightOverAt(ctx: Context): Long = prefs(ctx).getLong("nightover", 0L)

    private suspend fun alarms(ctx: Context) {
        val dao = BambooDb.get(ctx).dao()
        val am = ctx.getSystemService(AlarmManager::class.java)
        OneDay.turn(ctx)
        OneDay.alarm(ctx)
        am.cancel(pending(ctx, REMIND_CODE, PlanReceiver.ACTION_REMIND, null, 0))
        am.cancel(pending(ctx, START_CODE, PlanReceiver.ACTION_START, null, 0))
        dao.dropAlarm(REMIND_CODE)
        dao.dropAlarm(START_CODE)
        // Test mode (a practice copy) never starts real blocks by itself.
        nightAlarm(ctx)
        if (alarmsOff || com.riziuzi.bamboo.sandbox.Sandbox.isOn(ctx)) return
        val now = System.currentTimeMillis()
        prefs(ctx).edit().putLong("seen", now).apply()
        runCatching { com.riziuzi.bamboo.rest.NextWidget.refresh(ctx) }
        // Resting (the widget's Off): nothing starts or reminds until On. Only the night keeps its alarm (see Rest).
        val resting = com.riziuzi.bamboo.rest.Rest.resting(ctx, now)
        // Today's skipped or already-started blocks are passed over, so the alarm is for the block that will start.
        val items = real(ctx, dao.plan()).filter { !com.riziuzi.bamboo.rest.Rest.holds(ctx, it, now) }
        // The night of the plan runs already, and its sleep did not begin: it begins in a minute, so that there is an alarm.
        openNight(ctx, items, now)?.let { o ->
            // Turned on again from outside the app: nobody waits a minute for it.
            val at = now + if (again(ctx, ref(o.item.id, Instant.ofEpochMilli(o.startUtc).atZone(ZoneId.systemDefault()).toLocalDate())) && !com.riziuzi.bamboo.ui.shown) 2_000L else 60_000L
            setAt(ctx, at, pending(ctx, START_CODE, PlanReceiver.ACTION_START, o.item, o.startUtc))
            dao.putAlarm(AlarmRow(START_CODE, null, null, at, "plan-start"))
            return
        }
        val n = upcoming(ctx, items, now) ?: return
        setAt(ctx, n.startUtc, pending(ctx, START_CODE, PlanReceiver.ACTION_START, n.item, n.startUtc))
        dao.putAlarm(AlarmRow(START_CODE, null, null, n.startUtc, "plan-start"))
        val remindAt = n.startUtc - REMIND_MINUTES * 60_000L
        if (remindAt > now + 5_000 && !resting) {
            setAt(ctx, remindAt, pending(ctx, REMIND_CODE, PlanReceiver.ACTION_REMIND, n.item, n.startUtc))
            dao.putAlarm(AlarmRow(REMIND_CODE, null, null, remindAt, "plan-remind"))
        }
    }

    /**
     * A night is over (slept, or ended by hand). Until its next evening the app does not begin it again by itself. [byHand]:
     * the student ended it before its alarm, and may turn the sleep on again ([nightAgain]).
     */
    fun nightOver(ctx: Context, now: Long = System.currentTimeMillis(), byHand: Boolean = false) =
        prefs(ctx).edit().putLong("nightover", now).putBoolean("nightbyhand", byHand).remove("again").apply()

    /**
     * The student ended the night by hand and now turns the sleep on again: with On, by taking back "not today", or with a
     * new time for it. Then the night counts as open once more. It begins now, if its time runs ([openNight]), or at its
     * new time, and its alarm rings. A night that was slept to its alarm is over, whatever is changed afterwards.
     */
    suspend fun nightAgain(ctx: Context, now: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault()) {
        val p = prefs(ctx)
        if (!p.getBoolean("nightbyhand", false) || now - p.getLong("nightover", 0L) > NIGHT_REST_MS || SleepEngine.state(ctx) != null) return
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val refs = BambooDb.get(ctx).dao().plan().filter { it.blockType == BlockType.SLEEP_WAKE.name && !it.nap }.flatMap { listOf(ref(it.id, today), ref(it.id, today.minusDays(1))) }
        val e = p.edit().remove("nightover").remove("nightbyhand").putStringSet("again", refs.toSet())
        refs.forEach { if (!p.getBoolean("skip:$it", false)) e.remove("taken:$it") }
        e.apply()
        VoiceLog.add("plan:night-again")
    }

    /** This day's copy of a planned block has had its turn, and it is not a night that was turned on again. */
    private suspend fun had(ctx: Context, ref: String): Boolean = BambooDb.get(ctx).dao().planned(ref) != null && !again(ctx, ref)
    private fun again(ctx: Context, ref: String) = ref in prefs(ctx).getStringSet("again", emptySet()).orEmpty()

    /**
     * The night of the plan that should be running at [now] and is not: the phone was off at its beginning, a study block
     * lasted longer, or the night was planned only after it had begun. Without this there was no alarm in the morning.
     */
    internal suspend fun openNight(ctx: Context, items: List<PlanItem>, now: Long, zone: ZoneId = ZoneId.systemDefault()): Next? =
        if (BambooDb.get(ctx).dao().runningBlock() != null) null else notBegun(ctx, items, now, zone) { _, end -> now <= end - NIGHT_LEFT_MS }

    /**
     * Bedtime has passed and the night has not begun, because a study block or a nap still runs or Bamboo is in use: its alarm
     * is set all the same, and the block goes on. Once set it stays, also when too little of the night is left to begin it.
     * It goes when the night begins, is left out, or has no alarm on this day.
     */
    suspend fun nightAlarm(ctx: Context, now: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault()) {
        if (alarmsOff || com.riziuzi.bamboo.sandbox.Sandbox.isOn(ctx)) { NightAlarm.clear(ctx); return }
        val was = NightAlarm.ref(ctx)
        val at = NightAlarm.at(ctx)
        // The night runs: it has its own alarm.
        if (SleepEngine.state(ctx).let { it != null && !it.nap }) { NightAlarm.clear(ctx); return }
        if (was != null && now > at + LockedWake.LATE_MS) NightAlarm.missed(ctx)
        val items = real(ctx, BambooDb.get(ctx).dao().plan()).filter { !com.riziuzi.bamboo.rest.Rest.holds(ctx, it, now) }
        val n = notBegun(ctx, items, now, zone) { ref, end ->
            now <= end - NIGHT_LEFT_MS || (ref == was && (now < end || (end == at && now <= end + LockedWake.LATE_MS)))
        }
        val end = n?.let { it.startUtc + it.item.minutes * 60_000L } ?: 0L
        if (n == null || runCatching { com.riziuzi.bamboo.morning.Morning.night(ctx, now, end, false).off }.getOrDefault(false)) NightAlarm.clear(ctx)
        else NightAlarm.set(ctx, ref(n.item.id, Instant.ofEpochMilli(n.startUtc).atZone(zone).toLocalDate()), end)
    }

    /** The night of the plan whose bedtime has passed and that was neither slept nor left out. [inTime] says whether its end is still far enough away. */
    private suspend fun notBegun(ctx: Context, items: List<PlanItem>, now: Long, zone: ZoneId, inTime: (ref: String, end: Long) -> Boolean): Next? {
        val p = prefs(ctx)
        if (now - p.getLong("nightover", 0L) < NIGHT_REST_MS) return null
        val dao = BambooDb.get(ctx).dao()
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        for (item in items) {
            // The plan of a new phone, which is only an example, is not in [items] ([real]). A night that somebody sleeps at exactly its times is.
            if (item.blockType == BlockType.FOCUS.name || item.nap) continue
            for (day in listOf(today, today.minusDays(1))) {
                val start = day.atStartOfDay(zone).plusMinutes(item.startMinute.toLong()).toInstant().toEpochMilli()
                val ref = ref(item.id, day)
                if (!runsOn(item, day) || now < start || !inTime(ref, start + item.minutes * 60_000L)) continue
                if (com.riziuzi.bamboo.rest.Rest.tookNight(ctx, start, now)) continue
                if (p.getBoolean("skip:$ref", false) || p.getBoolean("taken:$ref", false) || had(ctx, ref) || dao.runForPlan(ref) != null) continue
                return Next(item, start)
            }
        }
        return null
    }

    /**
     * The phone is on again since [bootUtc]. If it was off from before bedtime until after the alarm, no night was begun, and
     * nothing else knows of it: it is said, as for a night in which the phone went off.
     */
    internal suspend fun sayLostNight(ctx: Context, bootUtc: Long, zone: ZoneId = ZoneId.systemDefault()) {
        val p = prefs(ctx)
        val dao = BambooDb.get(ctx).dao()
        val today = Instant.ofEpochMilli(bootUtc).atZone(zone).toLocalDate()
        for (item in real(ctx, dao.plan())) {
            if (item.blockType == BlockType.FOCUS.name || item.nap) continue
            for (day in listOf(today, today.minusDays(1))) {
                val start = day.atStartOfDay(zone).plusMinutes(item.startMinute.toLong()).toInstant().toEpochMilli()
                val end = start + item.minutes * 60_000L
                // Bamboo was there after bedtime: then the phone was not off.
                if (!runsOn(item, day) || end > bootUtc || bootUtc - end > LOST_MS || item.createdAtUtc > start || maxOf(p.getLong("nightover", 0L), p.getLong("seen", 0L)) >= start) continue
                val ref = ref(item.id, day)
                if (p.getBoolean("skip:$ref", false) || p.getBoolean("taken:$ref", false) || dao.planned(ref) != null || dao.runForPlan(ref) != null) continue
                if (com.riziuzi.bamboo.rest.Rest.tookNight(ctx, start, bootUtc) || (!com.riziuzi.bamboo.rest.Rest.alarmStays(ctx) && com.riziuzi.bamboo.rest.Rest.resting(ctx, end))) continue
                // Nothing would have rung on this morning (the alarm days, or away).
                if (runCatching { com.riziuzi.bamboo.morning.Morning.night(ctx, start, end, false).off }.getOrDefault(false)) continue
                com.riziuzi.bamboo.notify.Notes.phoneOff(ctx, end)
                return
            }
        }
    }

    /** A night that was lost longer ago than this is no news any more. */
    private const val LOST_MS = 12 * 3_600_000L

    /** A night is begun late only while this much of it is left, and not again so soon after one has ended. */
    private const val NIGHT_LEFT_MS = 20 * 60_000L
    private const val NIGHT_REST_MS = 8 * 3_600_000L

    // ---------------- when the alarms fire ----------------

    suspend fun onRemind(ctx: Context, itemId: String?, startUtc: Long) {
        OneDay.turn(ctx)
        val item = itemId?.let { BambooDb.get(ctx).dao().planItem(it) } ?: return
        // It waits for the student, because the block before it was stopped: then it does not begin in five minutes.
        if (GoOn.holds(ctx, item, ref(item.id, Instant.ofEpochMilli(startUtc).atZone(ZoneId.systemDefault()).toLocalDate()))) return
        com.riziuzi.bamboo.notify.Notes.soon(ctx, title(item), item.blockType != BlockType.FOCUS.name, startUtc, night = item.blockType != BlockType.FOCUS.name && !item.nap)
    }

    /**
     * A planned block's time has come: start it by itself. If another block is still running, the planned one is
     * skipped and recorded as missed. Each day's copy is handled once (its id is "plan item @ day").
     */
    suspend fun onStart(ctx: Context, itemId: String?, startUtc: Long) {
        val dao = BambooDb.get(ctx).dao()
        OneDay.turn(ctx)
        try {
            val item = itemId?.let { dao.planItem(it) } ?: return
            val now = System.currentTimeMillis()
            val night = item.blockType != BlockType.FOCUS.name && !item.nap
            if (startUtc - now > 60_000L || now - startUtc > if (night) item.minutes * 60_000L - NIGHT_LEFT_MS else LATE_LIMIT_MS) return
            // A night that begins late waits while somebody uses the app: it would cover the page in the middle of a word.
            // So does one whose bedtime was moved to a time that has just passed, while the pencil is still in the hand.
            if (night && com.riziuzi.bamboo.ui.shown && (now - startUtc > LATE_LIMIT_MS || (OneDay.editing(ctx) && now - startUtc > 90_000L))) return
            val zone = ZoneId.systemDefault()
            val day = Instant.ofEpochMilli(startUtc).atZone(zone).toLocalDate()
            val queueId = "${item.id}@$day"
            if (had(ctx, queueId)) return
            // Started early by hand from the tag sheet's Today's slots: today's copy is done already.
            if (prefs(ctx).getBoolean("taken:$queueId", false)) return
            // Round 14: or the run says so itself (pulled off the arc early, on another phone's copy of the data...).
            if (dao.runForPlan(queueId) != null) return
            val focus = item.blockType == BlockType.FOCUS.name
            if (com.riziuzi.bamboo.rest.Rest.holds(ctx, item, now)) {
                VoiceLog.add("plan:skip-resting")
                return
            }
            // The block before it in its session was stopped by hand: this one waits for the student too.
            if (focus && GoOn.holds(ctx, item, queueId)) {
                VoiceLog.add("plan:hold:${item.id}")
                GoOn.ask(ctx)
                return
            }
            // The block before it still has its last check-in open, or is a little late: this one begins right after it.
            val before = dao.runningBlock()
            if ((focus || item.nap) && before != null && follows(ctx, before, item, now)) {
                prefs(ctx).edit().putString("waiting", "${item.id}|$startUtc").apply()
                VoiceLog.add("plan:wait:${item.id}")
                return
            }
            // The alarm of this moment, or its push-ups, still run: the study block begins right after them.
            val s = SleepEngine.state(ctx)
            if (focus && before != null && before.clientEventId == s?.blockId && s.wakeAtUtc <= startUtc + 60_000L) {
                prefs(ctx).edit().putString("waiting", "${item.id}|$startUtc").apply()
                VoiceLog.add("plan:wait-alarm:${item.id}")
                return
            }
            // Bedtime, and a study block or a nap still runs: the night begins when that is over ([openNight]). Its alarm is set now ([nightAlarm]).
            if (night && before != null && (before.blockType == BlockType.FOCUS.name || s?.nap == true)) {
                VoiceLog.add("plan:night-waits")
                return
            }
            begin(ctx, item, queueId, startUtc, now)
        } finally {
            reschedule(ctx)
        }
    }

    private fun itemOf(b: BlockRow) = (b.planRef ?: b.queueId)?.substringBefore("@")

    /** [item] waits for the end of [running]: they are one session, or the last check-in of [running] is due now. */
    private suspend fun follows(ctx: Context, running: BlockRow, item: PlanItem, now: Long): Boolean {
        if (running.blockType != BlockType.FOCUS.name) return false
        val dao = BambooDb.get(ctx).dao()
        if (Sessions.with(dao.plan(), item.id).any { it.id == itemOf(running) }) return true
        val a = dao.active()?.takeIf { it.blockId == running.clientEventId } ?: return false
        return running.plannedMinutes > 0 && a.sessionIndex >= running.targetSessions - 1 && (a.awaitingVoiceReply || a.sessionEndsAtUtc <= now + 90_000L)
    }

    /** [ended] is over. Starts the block that waited for it, if there is one; true if it did. */
    suspend fun goWaiting(ctx: Context, ended: BlockRow?): Boolean {
        val f = prefs(ctx).getString("waiting", null)?.split("|") ?: return false
        prefs(ctx).edit().remove("waiting").apply()
        val now = System.currentTimeMillis()
        val startUtc = f.getOrNull(1)?.toLongOrNull() ?: return false
        val dao = BambooDb.get(ctx).dao()
        val item = dao.planItem(f[0]) ?: return false
        val queueId = "${item.id}@${Instant.ofEpochMilli(startUtc).atZone(ZoneId.systemDefault()).toLocalDate()}"
        // The night before it ended without anybody getting up: the block was missed, and the calendar says so.
        if (ended?.blockType == BlockType.SLEEP_WAKE.name && ended.endReason != EndReason.PUSHUPS_DONE.name && ended.endReason != EndReason.ALL_SESSIONS_DONE.name) {
            if (dao.planned(queueId) == null) begin(ctx, item, queueId, startUtc, now, missed = true)
            return false
        }
        // Stopped by hand at its last check-in: the rest of the session waits for the student ([GoOn]).
        if (ended != null && GoOn.holds(ctx, item, queueId)) { GoOn.ask(ctx); return false }
        if (ended == null || ended.endReason == EndReason.ALARM_TIMEOUT.name || now - startUtc > 3_600_000L || prefs(ctx).getBoolean("taken:$queueId", false) || dao.planned(queueId) != null || dao.runningBlock() != null) return false
        // It waited for the block before it, or for the push-ups: it still ends at its planned end, so the blocks after it keep their own times.
        val left = Math.round((startUtc + item.minutes * 60_000L - now) / 60_000.0).toInt()
        val late = now - startUtc > LATE_MS
        begin(ctx, item, queueId, startUtc, now, missed = late && left < 1, minutes = if (late) left else item.minutes)
        return true
    }

    /** A block that begins later than this keeps its planned end and is shorter; before that it has its full length. */
    private const val LATE_MS = 90_000L

    /** One day's copy of a block, as it was planned. */
    internal fun planned(ctx: Context, item: PlanItem, ref: String, startUtc: Long, now: Long, zone: ZoneId = ZoneId.systemDefault()) = PlannedBlock(
        id = ref,
        blockType = item.blockType,
        habitDay = Rules.habitDay(startUtc, zone).toString(),
        slotBucket = Rules.slotAt(startUtc, zone).name,
        plannedStartUtc = startUtc,
        plannedEndUtc = startUtc + item.minutes * 60_000L,
        targetSessions = if (item.blockType == BlockType.FOCUS.name) Rules.sessionsFor(item.minutes, Gap.of(ctx, item)) else 1,
        timezone = zone.id,
        createdAtUtc = now,
    )

    private suspend fun begin(ctx: Context, item: PlanItem, queueId: String, startUtc: Long, now: Long, missed: Boolean = false, minutes: Int = item.minutes) {
        val dao = BambooDb.get(ctx).dao()
        val zone = ZoneId.systemDefault()
        val focus = item.blockType == BlockType.FOCUS.name
        val endUtc = startUtc + item.minutes * 60_000L
        dao.putPlanned(planned(ctx, item, queueId, startUtc, now))
        val running = dao.runningBlock()
        if (running != null || missed) {
            recordSkipped(ctx, item, queueId, startUtc, now)
            com.riziuzi.bamboo.notify.Notes.skipped(ctx, title(item))
            return
        }
        VoiceLog.add("plan:start:${item.blockType}")
        val again = !focus && again(ctx, queueId)
        if (!focus) prefs(ctx).edit().remove("again").apply()
        if (focus) {
            // The block grows its own plant, and its subject is the check-in's first guess.
            item.subject?.let { com.riziuzi.bamboo.text.Subjects.choose(ctx, it) }
            BeginSound.play(ctx, now)
            FocusEngine.start(ctx, minutes, queueId, plant = item.plant, title = null, subject = item.subject, gap = Gap.of(ctx, item))
            com.riziuzi.bamboo.ui.plants.PlantShop.markUsed(ctx, item.plant)
            FocusService.start(ctx)
        } else {
            SleepEngine.start(ctx, maxOf(endUtc, now + minOf(item.minutes, 10) * 60_000L), item.nap, queueId)
            // Bedtime is said once. Somebody who has just turned the sleep on again knows it.
            if (!item.nap && !again) { SleepEngine.markBed(ctx, true); com.riziuzi.bamboo.notify.Notes.bed(ctx) }
            SleepService.start(ctx)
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
            targetSessions = if (focus) Rules.sessionsFor(item.minutes, Gap.of(ctx, item)) else 1,
            completedSessions = 0,
            status = BlockStatus.MISSED.name,
            endReason = EndReason.BLOCK_RUNNING.name,
            startedAtUtc = startUtc,
            endedAtUtc = now,
            timezone = zone.id,
            sessionMs = if (focus) FocusTiming.sessionMs(ctx) else item.minutes * 60_000L,
            schemaVersion = Rules.SCHEMA_VERSION,
            ruleVersion = Rules.VERSION,
            gap = if (focus) Gap.of(ctx, item) else 0,
            kept = if (focus) 0 else -1,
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
        if (action != ACTION_REMIND && action != ACTION_START && action != ACTION_TURN) return
        val item = intent.getStringExtra(EXTRA_ITEM)
        val start = intent.getLongExtra(EXTRA_START, 0)
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                when (action) {
                    ACTION_REMIND -> DayPlan.onRemind(context, item, start)
                    ACTION_TURN -> DayPlan.reschedule(context)
                    else -> DayPlan.onStart(context, item, start)
                }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_REMIND = "com.riziuzi.bamboo.PLAN_REMIND"
        const val ACTION_START = "com.riziuzi.bamboo.PLAN_START"
        const val ACTION_TURN = "com.riziuzi.bamboo.PLAN_TURN"
        const val EXTRA_ITEM = "item"
        const val EXTRA_START = "start"
    }
}
