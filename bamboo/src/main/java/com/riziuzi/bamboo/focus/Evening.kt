package com.riziuzi.bamboo.focus

import android.content.Context
import com.riziuzi.bamboo.core.BlockStatus
import com.riziuzi.bamboo.core.BlockType
import com.riziuzi.bamboo.core.EndReason
import com.riziuzi.bamboo.core.Ids
import com.riziuzi.bamboo.core.Rules
import com.riziuzi.bamboo.data.BambooDb
import com.riziuzi.bamboo.data.BlockRow
import com.riziuzi.bamboo.data.Letters
import com.riziuzi.bamboo.plan.DayPlan
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * The evening questions: every time that Bamboo cannot judge is asked about once, in the evening, all on the page Today.
 * A cancelled check-in is never asked about. A Yes gives half the coins, like every answer given later.
 */
object Evening {
    /** The owner approved the list of questions on 1 January 2027. Off: only check-ins without an answer are asked about, as before. */
    @Volatile var on = true

    /** What was unclear. [CHECK] is a check-in nobody answered, the only one that existed before. */
    const val CHECK = ""
    const val OFF = "off"
    const val STOP = "stop"
    const val GONE = "gone"
    const val LATE = "late"

    /** Shorter stretches are not worth a question. */
    const val STOP_MS = 5 * 60_000L
    const val LATE_MS = 10 * 60_000L

    /** A check-in was due: these count as unanswered in Habit Analytics. The others never had one. */
    fun checkIn(kind: String) = kind == CHECK || kind == OFF

    /** "Part of it" is an answer for a whole piece only. */
    fun part(kind: String) = checkIn(kind)

    private val hm = DateTimeFormatter.ofPattern("h:mm", Locale.ENGLISH)
    private val hma = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)

    fun question(m: Attendance.Miss, name: String, zone: ZoneId = ZoneId.systemDefault()): String {
        fun at(ms: Long) = Instant.ofEpochMilli(ms).atZone(zone).format(hma).lowercase(Locale.ENGLISH)
        val from = Instant.ofEpochMilli(m.fromMs).atZone(zone)
        val to = Instant.ofEpochMilli(m.toMs).atZone(zone)
        return when (m.kind) {
            OFF -> "Bamboo was off at ${at(m.toMs)}. Did you study?"
            STOP -> "You stopped at ${at(m.toMs)}. Did the last ${Math.round((m.toMs - m.fromMs) / 60_000.0)} minutes count?"
            GONE -> "$name at ${at(m.fromMs)} did not run. Did you study without Bamboo?"
            LATE -> "$name began at ${at(m.toMs)}. Did you study before that?"
            else -> "$name, ${if (from.hour < 12 == to.hour < 12) from.format(hm) else at(m.fromMs)} to ${at(m.toMs)}. Did you study?"
        }
    }

    /** "Off until I am back": the student is away, and nobody is asked about these days. */
    fun away(ctx: Context): Boolean = com.riziuzi.bamboo.morning.Morning.off(ctx).open

    /** When the last study block of [day] in the plan ends; null without one. */
    suspend fun lastEnd(ctx: Context, day: LocalDate, zone: ZoneId = ZoneId.systemDefault()): Long? =
        studies(ctx, day).maxOfOrNull { end(it, day, zone) }

    private suspend fun studies(ctx: Context, day: LocalDate) =
        DayPlan.on(DayPlan.real(ctx, BambooDb.get(ctx).dao().plan()), day).filter { it.blockType == BlockType.FOCUS.name && !it.nap }

    private fun start(i: com.riziuzi.bamboo.data.PlanItem, day: LocalDate, zone: ZoneId) = day.atStartOfDay(zone).plusMinutes(i.startMinute.toLong()).toInstant().toEpochMilli()
    private fun end(i: com.riziuzi.bamboo.data.PlanItem, day: LocalDate, zone: ZoneId) = start(i, day, zone) + i.minutes * 60_000L

    /** Planned study blocks that never began, or began much too late. Time in which something else ran is not asked about. */
    suspend fun gather(ctx: Context, now: Long, zone: ZoneId = ZoneId.systemDefault()) {
        if (!on || away(ctx)) return
        // A last block that ends just before midnight is asked about after midnight: it still belongs to the day before.
        val day = Instant.ofEpochMilli(now - Attendance.AFTER_LAST_MS - 60_000L).atZone(zone).toLocalDate()
        gather(ctx, day, now, zone) { true }
        // And so does a block that went on over midnight.
        val midnight = day.atStartOfDay(zone).toInstant().toEpochMilli()
        gather(ctx, day.minusDays(1), now, zone) { end(it, day.minusDays(1), zone) > midnight }
    }

    private suspend fun gather(ctx: Context, day: LocalDate, now: Long, zone: ZoneId, which: (com.riziuzi.bamboo.data.PlanItem) -> Boolean) {
        val items = studies(ctx, day).filter(which)
        if (items.isEmpty()) return
        val dao = BambooDb.get(ctx).dao()
        val skipped = dao.dayChanges(day.toString()).filter { it.kind == com.riziuzi.bamboo.data.DayChange.SKIP }.map { it.itemId }.toSet()
        val ran = dao.blocksBetween(day.minusDays(1).toString(), day.plusDays(1).toString()).filter { it.endReason != EndReason.BLOCK_RUNNING.name }
        for (i in items) {
            if (i.id in skipped) continue
            val ref = DayPlan.ref(i.id, day)
            val from = start(i, day, zone)
            val to = end(i, day, zone)
            if (to > now) continue
            val first = dao.runsForPlan(ref).filter { it.endReason != EndReason.BLOCK_RUNNING.name }.minOfOrNull { it.startedAtUtc }
            val until = first ?: to
            if (first != null && first - from < LATE_MS) continue
            if (ran.any { it.startedAtUtc < until && (it.endedAtUtc ?: now) > from }) continue
            Attendance.unclear(ctx, ref, if (first == null) 0 else 1, from, until, if (first == null) GONE else LATE, DayPlan.title(i))
        }
    }

    /** A Yes for time in which no block ran: the block is written now, with its planned time. */
    suspend fun write(ctx: Context, m: Attendance.Miss): BlockRow {
        val dao = BambooDb.get(ctx).dao()
        val zone = ZoneId.systemDefault()
        val minutes = Math.round((m.toMs - m.fromMs) / 60_000.0).toInt().coerceAtLeast(1)
        val item = dao.plan().firstOrNull { it.id == m.blockId.substringBefore("@") }
        val row = BlockRow(
            clientEventId = Ids.new(), queueId = null, blockType = BlockType.FOCUS.name,
            habitDay = Rules.habitDay(m.fromMs, zone).toString(), slotBucket = Rules.slotAt(m.fromMs, zone).name,
            plannedMinutes = minutes, targetSessions = 1, completedSessions = 0, status = BlockStatus.MISSED.name,
            endReason = EndReason.ALL_SESSIONS_DONE.name, startedAtUtc = m.fromMs, endedAtUtc = m.toMs, timezone = zone.id,
            sessionMs = FocusTiming.sessionMs(ctx), schemaVersion = Rules.SCHEMA_VERSION, ruleVersion = Rules.VERSION,
            plant = item?.plant ?: 0, planRef = m.blockId, subject = item?.subject ?: m.name.ifBlank { null }, gap = minutes, kept = 0,
        )
        dao.insertBlock(row)
        dao.enqueue(Letters.blockStarted(row, System.currentTimeMillis()))
        return row
    }
}
