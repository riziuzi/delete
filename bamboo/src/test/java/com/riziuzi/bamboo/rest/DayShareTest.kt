package com.riziuzi.bamboo.rest

import org.junit.Assert.assertEquals
import org.junit.Test

class DayShareTest {
    @Test
    fun nothingPlannedIsZero() = assertEquals(0, DayShare.percent(0, 0, 90, 1))

    @Test
    fun studyAndSleepCountTogether() {
        // 4 hours and a night's sleep planned; 2 hours and the sleep done. A sleep weighs as much as 30 minutes.
        assertEquals(55, DayShare.percent(240, 1, 120, 1))
    }

    @Test
    fun extraStudyDoesNotPassItsShare() {
        // 6 hours against 2 planned, no sleep yet: 80, not 100.
        assertEquals(80, DayShare.percent(120, 1, 360, 0))
    }

    @Test
    fun allDoneIsHundred() = assertEquals(100, DayShare.percent(180, 2, 180, 2))
}
