package com.riziuzi.bamboo.plan

import com.riziuzi.bamboo.core.BlockStatus
import com.riziuzi.bamboo.core.BlockType
import com.riziuzi.bamboo.core.Rules
import com.riziuzi.bamboo.data.BlockRow
import com.riziuzi.bamboo.data.PlanItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/** Blocks without a gap are a session; its breaks, its name, and how much of it is done. */
class SessionsTest {
    private fun b(id: String, a: Int, min: Int, subject: String? = id, brk: Int = 0, days: Int = 127, name: String? = null) =
        PlanItem(id, BlockType.FOCUS.name, a, min, false, 0L, subject, 0, days, brk, name)

    @Test fun neighboursAreOneSession() {
        val plan = listOf(b("Polity", 540, 90), b("Maths", 630, 60), b("History", 700, 60), PlanItem("n", BlockType.SLEEP_WAKE.name, 760, 30, true, 0L))
        val s = Sessions.of(plan)
        assertEquals(listOf(listOf("Polity", "Maths")), s.map { l -> l.map { it.id } })
        assertEquals("Polity", Sessions.name(s[0]))
        assertEquals("My morning", Sessions.name(listOf(plan[0].copy(sname = "My morning"), plan[1])))
        assertEquals(listOf("History"), Sessions.with(plan, "History").map { it.id })
    }

    @Test fun breaksKeepTheSessionTogether() {
        val plan = listOf(b("Polity", 540, 60), b("Maths", 610, 60, brk = 10), b("History", 680, 60, brk = 10))
        assertEquals(3, Sessions.of(plan).single().size)
        // Moved away: the break is forgotten, and the block is on its own.
        val moved = Sessions.tidy(plan.map { if (it.id == "History") it.copy(startMinute = 800) else it })
        assertEquals(0, moved.first { it.id == "History" }.brk)
        assertEquals(2, Sessions.of(moved).single().size)
    }

    @Test fun ungroupedStaysUngroupedUntilItMoves() {
        val plan = listOf(b("Polity", 540, 60), b("Maths", 600, 60, brk = Sessions.ALONE))
        assertTrue(Sessions.of(plan).isEmpty())
        assertEquals(Sessions.ALONE, Sessions.tidy(plan)[1].brk)
        assertEquals(0, Sessions.tidy(listOf(plan[0], plan[1].copy(startMinute = 700)))[1].brk)
    }

    @Test fun otherDaysAreNoSession() = assertTrue(Sessions.of(listOf(b("Polity", 540, 60), b("Maths", 600, 60, days = 31))).isEmpty())

    @Test fun threeOfSix() {
        val s = listOf(b("Polity", 540, 90), b("Maths", 630, 90))
        fun run(kept: Int) = BlockRow("r", null, BlockType.FOCUS.name, "2026-12-27", "MORNING", 90, 3, kept, BlockStatus.PARTIAL.name, "NO_VOICE_REPLY", 0L, 1L, "UTC", 1_800_000L, schemaVersion = 1, ruleVersion = 2)
        assertEquals(Sessions.Part("Polity", 3, 6), Sessions.part(s) { if (it == "Polity") run(3) else run(0) })
        assertEquals("a block that has not run counts with its length", Sessions.Part("Polity", 1, 6), Sessions.part(s) { if (it == "Polity") run(1) else null })
    }

    @Test fun weekdays() {
        val zone = ZoneId.of("Asia/Kolkata")
        val sun = LocalDate.of(2026, 12, 27)
        val item = b("Polity", 540, 60, days = 0b0011111)
        assertFalse(item.runsOn(sun)); assertTrue(item.runsOn(sun.plusDays(1)))
        val now = sun.atTime(6, 0).atZone(zone).toInstant().toEpochMilli()
        assertEquals(sun.plusDays(1).atTime(9, 0).atZone(zone).toInstant().toEpochMilli(), DayPlan.nextStart(item, now, zone))
        assertNull("no day at all: it never starts", DayPlan.next(listOf(item.copy(days = 0)), now, zone))
        assertEquals(sun.atTime(9, 0).atZone(zone).toInstant().toEpochMilli(), DayPlan.nextStart(item.copy(days = 127), now, zone))
    }

    @Test fun theKeptPlanRemembersEverything() {
        val l = listOf(b("Polity", 540, 60, "Art | Culture", 10, 31, "Morning"), b("x", 700, 45, null, Sessions.ALONE))
        assertEquals(l, OneDay.read(OneDay.write(l)))
        // Written by build 87 and before.
        assertEquals(PlanItem("p", "FOCUS", 540, 60, false, 5L, "A|B", 3), OneDay.read("p|FOCUS|540|60|false|5|3|A|B").single())
        assertEquals(Rules.sessionsFor(90), 3)
    }
}
