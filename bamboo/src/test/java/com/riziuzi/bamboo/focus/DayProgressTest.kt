package com.riziuzi.bamboo.focus

import com.riziuzi.bamboo.core.BlockType
import com.riziuzi.bamboo.core.Rules
import com.riziuzi.bamboo.data.BlockRow
import com.riziuzi.bamboo.data.PlanItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The numbers of the check-in: today, each subject, and the running session. */
class DayProgressTest {
    private fun item(id: String, start: Int, min: Int, subject: String?, brk: Int = 0) = PlanItem(id, BlockType.FOCUS.name, start, min, false, 0L, subject = subject, brk = brk)

    private fun ran(id: String, item: String?, min: Int, kept: Int, status: String = "COMPLETED", reason: String? = "ALL_SESSIONS_DONE", at: Long = 0L, subject: String? = null) = BlockRow(
        clientEventId = id, queueId = null, blockType = BlockType.FOCUS.name, habitDay = "2026-12-28", slotBucket = "MORNING", plannedMinutes = min,
        targetSessions = if (min <= 0) Rules.stopwatchSessions(0) else Rules.sessionsFor(min, 0), completedSessions = kept, status = status, endReason = reason, startedAtUtc = at,
        endedAtUtc = if (status == "IN_PROGRESS") null else at + min * 60_000L, timezone = "Asia/Kolkata", sessionMs = 1_800_000L, schemaVersion = 1, ruleVersion = 3,
        planRef = item?.let { "$it@2026-12-28" }, subject = subject,
    )

    private val plan = listOf(item("p", 540, 90, "Polity"), item("h", 700, 60, "History"), item("e", 900, 90, "Economy"), item("p2", 1100, 30, "Polity"))

    @Test fun eachSubjectAndTheWholeDay() {
        val run = ran("b", "p", 90, 1, "IN_PROGRESS", null, at = 5L)
        val d = DayProgress.of(plan, listOf(ran("a", "h", 60, 2), run), run, 1, false, "work")
        assertEquals(listOf("Polity", "History", "Economy"), d.rows.map { it.name })
        assertEquals(DayProgress.Row("Polity", 60, 120, true), d.rows[0])
        assertEquals(DayProgress.Row("History", 60, 60, false), d.rows[1])
        assertEquals(120, d.done); assertEquals(270, d.planned)
        assertEquals(DayProgress.Part("Polity", 60, 90, listOf(30, 30, 30)), d.session)
        assertEquals(30, d.pending)
    }

    @Test fun anHonestNoBeforeIsNotCounted() {
        // The first half hour was a no: the second one has just ended, and only this one counts.
        val run = ran("b", "p", 90, 0, "IN_PROGRESS", null)
        assertEquals(30, DayProgress.of(plan, listOf(run), run, 1, false, "work").session!!.done)
    }

    @Test fun blocksOfOneSessionCountTogether() {
        val l = listOf(item("a", 540, 60, "Polity"), item("b", 610, 60, "History", brk = 10))
        val run = ran("r2", "b", 60, 0, "IN_PROGRESS", null, at = 9L)
        val s = DayProgress.of(l, listOf(ran("r1", "a", 60, 2), run), run, 0, false, "work").session!!
        assertEquals(90, s.done); assertEquals(120, s.planned); assertEquals(listOf(60, 60), s.pieces)
    }

    @Test fun aBlockOutsideThePlan() {
        val run = ran("f", null, 60, 0, "IN_PROGRESS", null, subject = "Essay")
        val d = DayProgress.of(plan, listOf(run), run, 0, false, "work")
        assertEquals(DayProgress.Row("Essay", 30, 60, true), d.rows.last())
        assertEquals(30, d.done); assertEquals(330, d.planned)
        // Ended before its time: what was done stays, and no unfinished rest is held against the day.
        val e = DayProgress.of(plan, listOf(ran("f", null, 60, 1, "PARTIAL", "NO_VOICE_REPLY", subject = "Essay")), null, 0, false, "work")
        assertEquals(DayProgress.Row("Essay", 30, 30, false), e.rows.last()); assertNull(e.session)
    }

    @Test fun oneMinuteAndTheStopwatch() {
        val one = ran("o", null, 1, 0, "IN_PROGRESS", null)
        assertEquals(DayProgress.Part("work", 1, 1, listOf(1)), DayProgress.of(emptyList(), emptyList(), one, 0, true, "work").session)
        val watch = ran("w", null, 0, 1, "IN_PROGRESS", null, subject = "Maths")
        assertEquals(DayProgress.Part("Maths", 60, 0), DayProgress.of(emptyList(), listOf(watch), watch, 1, false, "work").session)
    }

    @Test fun aTestStaysOutOfToday() {
        val t = ran("t", "p", 60, 0, "IN_PROGRESS", null)
        val d = DayProgress.of(plan, emptyList(), t, 0, true, "work")
        assertEquals(0, d.done); assertEquals(false, d.rows.any { it.now }); assertEquals(30, d.session!!.done)
    }

    @Test fun moreThanPlannedIsNotMoreThanDone() {
        val run = ran("x", "h", 120, 4)
        assertEquals(DayProgress.Row("History", 60, 60, false), DayProgress.of(plan, listOf(run), null, 0, false, "work").rows[1])
        assertEquals(100, DayProgress.percent(70, 60)); assertEquals(0, DayProgress.percent(0, 0)); assertEquals(67, DayProgress.percent(60, 90)); assertEquals(99, DayProgress.percent(599, 600))
    }
}
