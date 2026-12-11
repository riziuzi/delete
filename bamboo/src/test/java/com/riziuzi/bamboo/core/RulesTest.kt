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
        // Lengths outside 30..240 are held to the limits.
        assertEquals(1, Rules.sessionsFor(10))
        assertEquals(8, Rules.sessionsFor(600))
    }

    @Test fun lengthsSnapToThirtyMinuteSteps() {
        assertEquals(30, Rules.snapMinutes(20))
        assertEquals(60, Rules.snapMinutes(50))
        assertEquals(90, Rules.snapMinutes(95))
        assertEquals(240, Rules.snapMinutes(400))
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
