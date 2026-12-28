package com.riziuzi.bamboo.ui.home

import org.junit.Assert.assertEquals
import org.junit.Test

class DialTest {
    @Test
    fun theDialRunsFromTheStopwatchThroughOneMinuteToTwelveHours() {
        assertEquals(0, DialSteps.first())
        assertEquals(1, DialSteps[1])
        assertEquals(10, DialSteps[DialSteps.indexOf(5) + 1])
        assertEquals(120, DialSteps[DialSteps.indexOf(115) + 1])
        assertEquals(135, DialSteps[DialSteps.indexOf(120) + 1])
        assertEquals(720, DialSteps.last())
        assertEquals(DialSteps.sorted(), DialSteps)
    }

    @Test
    fun aLengthSitsOnItsStep() {
        assertEquals(0, dialIndex(0))
        assertEquals(1, dialIndex(1))
        assertEquals(DialSteps.indexOf(5), dialIndex(5))
        assertEquals(DialSteps.indexOf(25), dialIndex(25))
        assertEquals(DialSteps.indexOf(50), dialIndex(52))
        assertEquals(DialSteps.indexOf(600), dialIndex(604))
        assertEquals(DialSteps.lastIndex, dialIndex(5000))
    }

    @Test
    fun fingerLeftIsShorterAndPastFiveMinutesIsTheStopwatch() {
        val at25 = dialIndex(25)
        assertEquals(30, DialSteps[dialStep(at25, 13f, 13f)])
        assertEquals(20, DialSteps[dialStep(at25, -13f, 13f)])
        assertEquals(0, DialSteps[dialStep(at25, -13f * 40, 13f)])
        assertEquals(720, DialSteps[dialStep(at25, 13f * 400, 13f)])
        // Less than half a step does not move it.
        assertEquals(25, DialSteps[dialStep(at25, 6f, 13f)])
    }

    @Test
    fun theTimerReads() {
        assertEquals("00:00", timerText(0))
        assertEquals("25:00", timerText(25))
        assertEquals("1:30:00", timerText(90))
    }
}
