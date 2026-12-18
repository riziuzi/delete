package com.riziuzi.bamboo.rest

import org.junit.Assert.assertEquals
import org.junit.Test

class DayShareTest {
    @Test
    fun nothingPlannedIsZero() = assertEquals(0, DayShare.percent(0, 0, 3, 1))

    @Test
    fun checkInsAndSleepCountTogether() {
        // 8 check-ins and a night's sleep planned; 4 check-ins and the sleep done: 5 of 9.
        assertEquals(55, DayShare.percent(8, 1, 4, 1))
    }

    @Test
    fun extraCheckInsDoNotPassTheirShare() {
        // 12 check-ins against 4 planned, no sleep yet: 4 of 5, not 100.
        assertEquals(80, DayShare.percent(4, 1, 12, 0))
    }

    @Test
    fun allDoneIsHundred() = assertEquals(100, DayShare.percent(6, 2, 6, 2))
}
