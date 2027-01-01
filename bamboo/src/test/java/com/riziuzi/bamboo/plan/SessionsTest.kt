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

    @Test fun aSessionGoesOnAfterMidnight() {
        val late = b("Polity", 1380, 60); val early = b("Maths", 0, 60)
        assertEquals(listOf("Polity", "Maths"), Sessions.with(listOf(early, late), "Maths").map { it.id })
        assertEquals("the second one is on the next day", listOf("Polity" to 0, "Maths" to 1), Sessions.days(listOf(late, early), "Polity").map { it.first.id to it.second })
        assertEquals("seen from the second one, the first was yesterday", listOf("Polity" to -1, "Maths" to 0), Sessions.days(listOf(late, early), "Maths").map { it.first.id to it.second })
        // Monday's late block goes with Tuesday's early one, and not with Monday's.
        assertEquals(1, Sessions.of(listOf(early.copy(days = 2), late.copy(days = 1))).size)
        assertTrue(Sessions.of(listOf(early.copy(days = 1), late.copy(days = 1))).isEmpty())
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
        val l = listOf(b("Polity", 540, 60, "Art | Culture", 10, 31, "Morning"), b("x", 700, 45, null, Sessions.ALONE).copy(gap = 20))
        assertEquals(l, OneDay.read(OneDay.write(l)))
        // Written by build 87 and before.
        assertEquals(PlanItem("p", "FOCUS", 540, 60, false, 5L, "A|B", 3), OneDay.read("p|FOCUS|540|60|false|5|3|A|B").single())
    }
}
