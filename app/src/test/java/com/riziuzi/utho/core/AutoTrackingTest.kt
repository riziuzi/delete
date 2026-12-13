package com.riziuzi.utho.core

import com.riziuzi.utho.data.Plan
import com.riziuzi.utho.data.PlanBlock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

private val IST: ZoneId = ZoneId.of("Asia/Kolkata")
private fun at(date: LocalDate, h: Int, m: Int): Long = date.atTime(h, m).atZone(IST).toInstant().toEpochMilli()
private const val MIN = 60_000L

/** Phone-use gaps, the night check, and the study plan. */
class AutoTrackingTest {
    private val day = LocalDate.of(2026, 12, 5)
    private val from = at(day, 0, 0)
    private val to = at(day.plusDays(1), 0, 0)
    private val night = at(day, 22, 0)

    @Test fun phoneGapIsNotCounted() {
        val s = StudySession(
            1, at(day, 9, 0), at(day, 10, 0), "Polity",
            gaps = listOf(Gap(at(day, 9, 20), at(day, 9, 30), "phone", "Instagram")),
        )
        assertEquals(50, Stats.minutesBetween(listOf(s), from, to, night))
        val r = Review.day(listOf(s), from, to, night)
        assertEquals(50 * MIN, r.sureMs)
        assertEquals(10 * MIN, r.notCountedMs)
        assertEquals("Instagram", r.rows.single { it.kind == Review.Kind.NOT_COUNTED }.gap?.label)
        // Two sure lines (before and after Instagram), one not-counted line between them, in time order.
        assertEquals(listOf(Review.Kind.SURE, Review.Kind.NOT_COUNTED, Review.Kind.SURE), r.rows.map { it.kind })
    }

    @Test fun gapSaidToBeStudyCountsAgain() {
        val s = StudySession(
            1, at(day, 9, 0), at(day, 10, 0), "Polity",
            gaps = listOf(Gap(at(day, 9, 20), at(day, 9, 30), "phone", "Chrome", counted = true)),
        )
        assertEquals(60, Stats.minutesBetween(listOf(s), from, to, night))
        val r = Review.day(listOf(s), from, to, night)
        assertEquals(0L, r.notCountedMs)
        assertEquals(1, r.rows.size) // one joined sure line
    }

    @Test fun overlappingGapsAreTakenOutOnce() {
        val segs = Stats.subtractGaps(
            listOf(Stats.Segment(at(day, 9, 0), at(day, 10, 0), "Polity")),
            listOf(Gap(at(day, 9, 10), at(day, 9, 30), "phone"), Gap(at(day, 9, 20), at(day, 9, 40), "away")),
        )
        assertEquals(listOf(at(day, 9, 0) to at(day, 9, 10), at(day, 9, 40) to at(day, 10, 0)), segs.map { it.startMs to it.endMs })
    }

    @Test fun stoppedByUnansweredCheckInIsNotSure() {
        // Answered at 9:30; the 10:15 check-in got no answer, so the session stopped at 9:30.
        val s = StudySession(
            1, at(day, 9, 0), at(day, 9, 30), "Polity",
            listOf(CheckIn(at(day, 9, 30), "fundamental rights", "Polity")),
            unansweredMs = at(day, 10, 15),
        )
        val r = Review.day(listOf(s), from, to, night)
        assertEquals(30 * MIN, r.sureMs)
        assertEquals(45 * MIN, r.unsureMs)
        val u = r.unsure.single()
        assertTrue(u.stopped)
        assertEquals("Polity", u.topic)
        assertEquals(at(day, 9, 30), u.startMs)
        assertEquals(at(day, 10, 15), u.endMs)
    }

    @Test fun confirmingTheUnansweredStretchCountsIt() {
        // What Store.confirmUnanswered does: end at the check-in, with an answer there.
        val s = StudySession(
            1, at(day, 9, 0), at(day, 10, 15), "Polity",
            listOf(CheckIn(at(day, 9, 30), "x", "Polity"), CheckIn(at(day, 10, 15), "Confirmed at night", null)),
        )
        val r = Review.day(listOf(s), from, to, night)
        assertEquals(75 * MIN, r.sureMs)
        assertEquals(0L, r.unsureMs)
        assertEquals(1, r.rows.size)
    }

    @Test fun waitingCheckInInsideARunningSessionIsNotSure() {
        val now = at(day, 10, 20)
        val s = StudySession(
            1, at(day, 9, 0), null, "Economy",
            listOf(CheckIn(at(day, 9, 45), "budget", "Economy"), CheckIn(at(day, 10, 15), "", null, CheckInKind.MISSED)),
        )
        val r = Review.day(listOf(s), from, to, now)
        assertEquals(30 * MIN, r.unsureMs)
        assertEquals(at(day, 10, 15), r.unsure.single().checkInMs)
        assertEquals(45 * MIN + 5 * MIN, r.sureMs) // 9:00-9:45 and 10:15-10:20
    }

    @Test fun saidNoIsListedAsNotCounted() {
        val s = StudySession(
            1, at(day, 9, 0), at(day, 9, 30), "Polity",
            gaps = listOf(Gap(at(day, 9, 30), at(day, 10, 15), "said-no")),
        )
        val r = Review.day(listOf(s), from, to, night)
        assertEquals(30 * MIN, r.sureMs)
        assertEquals(45 * MIN, r.notCountedMs)
    }

    @Test fun underAMinuteIsNotListed() {
        val now = at(day, 22, 0) + 20_000L
        val s = StudySession(2, at(day, 22, 0), null, "Polity")
        assertTrue(Review.day(listOf(s), from, to, now).rows.isEmpty())
    }

    @Test fun topicAtFollowsNotes() {
        val s = StudySession(
            1, at(day, 9, 0), at(day, 11, 0), "Polity",
            listOf(CheckIn(at(day, 9, 30), "gdp", "Economy"), CheckIn(at(day, 10, 0), "", "History", CheckInKind.SWITCH)),
        )
        assertEquals("Economy", Review.topicAt(s, at(day, 9, 10))) // the 9:30 answer names the time before it
        assertEquals("Economy", Review.topicAt(s, at(day, 9, 40)))
        assertEquals("History", Review.topicAt(s, at(day, 10, 30)))
    }

    private val blocks = listOf(PlanBlock(7 * 60, 8 * 60 + 30, "Economy"), PlanBlock(9 * 60, 11 * 60 + 30, "Polity"))

    @Test fun planFindsTheBlockNow() {
        assertEquals("Polity", Plan.blockAt(blocks, at(day, 9, 3), IST)?.subject)
        assertNull(Plan.blockAt(blocks, at(day, 8, 45), IST))
        assertNull(Plan.blockAt(blocks, at(day, 11, 30), IST)) // the end minute is outside
        assertEquals(at(day, 11, 30), Plan.blockEndMs(blocks[1], at(day, 9, 3), IST))
    }

    @Test fun planNextStartWrapsToTomorrow() {
        assertEquals(at(day, 9, 0), Plan.nextStartMs(blocks, at(day, 7, 10), IST))
        assertEquals(at(day.plusDays(1), 7, 0), Plan.nextStartMs(blocks, at(day, 12, 0), IST))
        assertNull(Plan.nextStartMs(emptyList(), at(day, 12, 0), IST))
        assertEquals(150, blocks[1].minutes)
    }
}
