package com.riziuzi.bamboo.ui.home

import org.junit.Assert.assertEquals
import org.junit.Test

/** The night ring's words and its slept part (plain JUnit, so it runs on CI too). */
class NightRingTest {
    @Test
    fun theTimeLeftReadsAsHoursAndMinutesThenSeconds() {
        assertEquals("4:20", ringLeft((4 * 60 + 20) * 60_000L))
        assertEquals("0:30", ringLeft(30 * 60_000L))
        assertEquals("1:00", ringLeft(59 * 60_000L + 30_000L))
        assertEquals("45 s", ringLeft(45_000L))
    }

    @Test
    fun theSleptPartRunsFromBedToTheAlarm() {
        assertEquals(0.5f, ringPassed(0L, 8 * 3_600_000L, 4 * 3_600_000L), 1e-4f)
        assertEquals(1f, ringPassed(0L, 1000L, -5L), 0f)
        assertEquals(0f, ringPassed(0L, 1000L, 5000L), 0f)
    }
}
