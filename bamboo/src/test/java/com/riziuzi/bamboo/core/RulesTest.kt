package com.riziuzi.bamboo.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class RulesTest {

    @Test fun blocksSplitIntoThirtyMinuteSessions() {
        assertEquals(1, Rules.sessionsFor(30))
        assertEquals(2, Rules.sessionsFor(60))
        assertEquals(4, Rules.sessionsFor(120))
        assertEquals(8, Rules.sessionsFor(240))
        assertEquals(24, Rules.sessionsFor(900))
        // Short blocks are one session; a part-filled last half hour is a session of its own.
        assertEquals(1, Rules.sessionsFor(1))
        assertEquals(1, Rules.sessionsFor(5))
        assertEquals(1, Rules.sessionsFor(10))
        assertEquals(2, Rules.sessionsFor(45))
        assertEquals(8, Rules.sessionsFor(240))
        assertEquals(24, Rules.sessionsFor(900))
    }

    @Test fun lengthsSnapToTheTimersSteps() {
        assertEquals(1, Rules.snapMinutes(1))
        assertEquals(1, Rules.snapMinutes(0))
        assertEquals(5, Rules.snapMinutes(6))
        assertEquals(20, Rules.snapMinutes(20))
        assertEquals(50, Rules.snapMinutes(52))
        assertEquals(95, Rules.snapMinutes(95))
        assertEquals(135, Rules.snapMinutes(131))
        assertEquals(390, Rules.snapMinutes(400))
        assertEquals(720, Rules.snapMinutes(2000))
        assertEquals(1, Rules.FOCUS_STEPS.first())
        assertEquals(720, Rules.FOCUS_STEPS.last())
        // 5-minute steps to 2 hours, quarter hours to 4, then half hours.
        assertTrue(Rules.FOCUS_STEPS.zipWithNext().all { (a, b) -> b - a == if (a < 5) 1 else if (a < 120) 5 else if (a < 240) 15 else 30 })
    }

    @Test fun theLastSessionIsOnlyTheMinutesLeft() {
        val half = 30 * 60_000L
        assertEquals(half, Rules.sessionLengthMs(45, 0, half))
        assertEquals(15 * 60_000L, Rules.sessionLengthMs(45, 1, half))
        assertEquals(5 * 60_000L, Rules.sessionLengthMs(5, 0, half))
        assertEquals(60_000L, Rules.sessionLengthMs(1, 0, half))
        assertEquals(60_000L, Rules.sessionLengthMs(31, 1, half))
        assertEquals(half, Rules.sessionLengthMs(60, 1, half))
        assertEquals(45 * 60_000L, Rules.plannedMs(45, half))
        assertEquals(240 * 60_000L, Rules.plannedMs(240, half))
        assertEquals(720 * 60_000L, Rules.plannedMs(720, half))
        // Debug builds shrink sessions: the last one shrinks in proportion.
        assertEquals(5_000L, Rules.sessionLengthMs(15, 0, 10_000L))
        // A stopwatch has whole sessions and no planned end.
        assertEquals(half, Rules.sessionLengthMs(0, 3, half))
        assertEquals(0L, Rules.plannedMs(0, half))
    }

    @Test fun thePlantGrowsOverTheBlockOrHalfAnHourOfStopwatch() {
        val half = 30 * 60_000L
        assertEquals(50f, Rules.growth(60, half, half), 0.01f)
        assertEquals(100f, Rules.growth(60, 3 * half, half), 0.01f)
        assertEquals(50f, Rules.growth(0, half / 2, half), 0.01f)
        assertEquals(100f, Rules.growth(0, 5 * half, half), 0.01f)
        assertEquals(30 * 60_000L + 15 * 60_000L, Rules.focusedUntil(45, 1, half))
    }

    @Test fun finalStatusFollowsSessionsDone() {
        assertEquals(BlockStatus.COMPLETED, Rules.finalStatus(4, 4))
        assertEquals(BlockStatus.PARTIAL, Rules.finalStatus(2, 4))
        assertEquals(BlockStatus.MISSED, Rules.finalStatus(0, 4))
    }

    @Test fun slotBuckets() {
        assertEquals(SlotBucket.MORNING, Rules.slotFor(5))
        assertEquals(SlotBucket.MORNING, Rules.slotFor(11))
        assertEquals(SlotBucket.AFTERNOON, Rules.slotFor(12))
        assertEquals(SlotBucket.EVENING, Rules.slotFor(20))
        assertEquals(SlotBucket.NIGHT, Rules.slotFor(21))
        assertEquals(SlotBucket.NIGHT, Rules.slotFor(2))
    }

    @Test fun habitDayIsTheLocalDateWhenTheBlockStarted() {
        val ist = ZoneId.of("Asia/Kolkata")
        // 11:50 pm in India on 10 Dec is 18:20 UTC; the block belongs to 10 Dec even if it ends after midnight.
        val start = ZonedDateTime.of(2026, 12, 10, 23, 50, 0, 0, ist).toInstant().toEpochMilli()
        assertEquals(LocalDate.of(2026, 12, 10), Rules.habitDay(start, ist))
        assertEquals(SlotBucket.NIGHT, Rules.slotAt(start, ist))
    }

    @Test fun boundariesAreAnchoredToTheBlockStart() {
        val start = 1_000_000L
        val ms = 30 * 60_000L
        assertEquals(start + ms, Rules.boundaryAt(start, 0, ms))
        assertEquals(start + 4 * ms, Rules.boundaryAt(start, 3, ms))
    }

    @Test fun coinsStayWithinTheHandbookMultiplier() {
        assertEquals(10, Rules.coinsForSession())
        assertEquals(10, Rules.coinsForSession(0.5)) // never below 1.0x
        assertEquals(14, Rules.coinsForSession(1.35))
        assertEquals(14, Rules.coinsForSession(3.0)) // never above 1.35x
        // By the minute for a short session.
        assertEquals(5, Rules.coinsForSession(minutes = 15))
        assertEquals(2, Rules.coinsForSession(minutes = 5))
        assertEquals(1, Rules.coinsForSession(minutes = 3))
        assertEquals("a minute repeated again and again earns nothing", 0, Rules.coinsForSession(minutes = 1))
    }

    @Test fun spokenSubjectsAreTidied() {
        assertEquals("Maths", Rules.cleanSubject("  maths. "))
        assertEquals("Modern history", Rules.cleanSubject("modern   history"))
        assertNull(Rules.cleanSubject("   "))
        assertNull(Rules.cleanSubject(null))
    }

    @Test fun idsAreUniqueAndUuidShaped() {
        val ids = (1..10_000).map { Ids.new() }.toSet()
        assertEquals(10_000, ids.size)
        assertTrue(ids.first().matches(Regex("[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}")))
    }
}
