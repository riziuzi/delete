package com.riziuzi.bamboo.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class RulesTest {

    @Test fun aBlockAsksAtTheChosenDistanceAndAtItsEnd() {
        for ((min, times) in listOf(1 to listOf(1), 10 to listOf(10), 30 to listOf(30), 31 to listOf(31), 40 to listOf(40), 41 to listOf(30, 11), 45 to listOf(30, 15), 60 to listOf(30, 30), 65 to listOf(30, 30, 5)))
            assertEquals("$min minutes", times, Rules.pieces(min, 30))
        assertEquals(listOf(20, 20, 20, 20, 10), Rules.pieces(90, 20))
        assertEquals("the single check-in up to 40 minutes is only for 30 minutes", listOf(20, 15), Rules.pieces(35, 20))
        assertEquals(listOf(45, 45, 30), Rules.pieces(120, 45))
        // The longest block is 12 hours. A block from before version 4 keeps the pieces it had.
        assertEquals(24, Rules.sessionsFor(900, 30))
        assertEquals(listOf(30, 5), Rules.pieces(35, 0))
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
        assertEquals(half, Rules.sessionLengthMs(45, 0, half, 30))
        assertEquals(15 * 60_000L, Rules.sessionLengthMs(45, 1, half, 30))
        assertEquals(5 * 60_000L, Rules.sessionLengthMs(5, 0, half, 30))
        assertEquals(60_000L, Rules.sessionLengthMs(1, 0, half, 30))
        assertEquals(60_000L, Rules.sessionLengthMs(61, 2, half, 30))
        assertEquals(half, Rules.sessionLengthMs(60, 1, half, 30))
        assertEquals(45 * 60_000L, Rules.plannedMs(45, half))
        assertEquals(240 * 60_000L, Rules.plannedMs(240, half))
        assertEquals(720 * 60_000L, Rules.plannedMs(720, half))
        // Debug builds shrink sessions: the last one shrinks in proportion.
        assertEquals(5_000L, Rules.sessionLengthMs(15, 0, 10_000L, 30))
        // A stopwatch has whole sessions and no planned end.
        assertEquals(half, Rules.sessionLengthMs(0, 3, half, 30))
        assertEquals(0L, Rules.plannedMs(0, half))
    }

    @Test fun thePlantGrowsOverTheBlockOrHalfAnHourOfStopwatch() {
        val half = 30 * 60_000L
        assertEquals(50f, Rules.growth(60, half, half), 0.01f)
        assertEquals(100f, Rules.growth(60, 3 * half, half), 0.01f)
        assertEquals(50f, Rules.growth(0, half / 2, half), 0.01f)
        assertEquals(100f, Rules.growth(0, 5 * half, half), 0.01f)
        assertEquals(30 * 60_000L + 15 * 60_000L, Rules.focusedUntil(45, 1, half, 30))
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

    @Test fun coinsFollowTheCountedMinutesOfTheWholeBlock() {
        for ((min, coins) in listOf(0 to 0, 1 to 0, 15 to 5, 30 to 10, 35 to 12, 50 to 17, 55 to 18, 75 to 25, 720 to 240)) assertEquals("$min minutes", coins, Rules.coinsFor(min))
        // Minutes that count half: nobody was asked, or the answer came late.
        assertEquals(5, Rules.coinsForBlock(0, 30))
        assertEquals(15, Rules.coinsForBlock(30, 30))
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
