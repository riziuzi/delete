package com.riziuzi.bamboo.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LateRuleTest {
    private val day = 20_000L * 86_400_000L
    private fun at(h: Int, m: Int = 0) = day + (h * 60 + m) * 60_000L

    @Test fun `asks only when little of the night is left`() {
        val wake = at(6, 30)
        assertFalse(LateRule.due(at(0, 0), wake, 450, slept = false, asked = false))
        assertTrue(LateRule.due(at(0, 30), wake, 450, slept = false, asked = false))
        assertTrue(LateRule.due(at(3, 0), wake, 450, slept = false, asked = false))
        // Ten minutes before the alarm nobody has to choose any more.
        assertFalse(LateRule.due(at(6, 20), wake, 450, slept = false, asked = false))
        assertEquals(at(0, 30), LateRule.askAt(wake, 450))
    }

    @Test fun `somebody who plans short nights is asked later`() {
        assertEquals(210, LateRule.line(300))
        assertFalse(LateRule.due(at(2, 0), at(6, 30), 300, slept = false, asked = false))
        assertTrue(LateRule.due(at(3, 10), at(6, 30), 300, slept = false, asked = false))
    }

    @Test fun `asks once, and never somebody who has slept`() {
        assertFalse(LateRule.due(at(3), at(6, 30), 450, slept = true, asked = false))
        assertFalse(LateRule.due(at(3), at(6, 30), 450, slept = false, asked = true))
    }

    @Test fun `offers whole hours of sleep, on the quarter hour`() {
        val l = LateRule.offers(at(1, 34), at(6, 30))
        assertEquals(listOf(5 to at(6, 45), 6 to at(7, 45), 7 to at(8, 45), 8 to at(9, 45)), l.map { it.hours to it.at })
        assertEquals(at(7, 45), LateRule.first(at(1, 34), at(6, 30)))
        // At four in the morning only what is at most six hours later than the alarm.
        assertEquals(listOf(5, 6, 7, 8), LateRule.offers(at(4), at(6, 30)).map { it.hours })
        assertEquals(listOf(5, 6), LateRule.offers(at(6), at(6, 30)).map { it.hours })
    }

    @Test fun `a step is a quarter of an hour and never goes before the alarm`() {
        assertEquals(at(8), LateRule.step(at(7, 45), 1, at(6, 30)))
        assertEquals(at(6, 30), LateRule.step(at(6, 30), -1, at(6, 30)))
        assertEquals(at(12, 30), LateRule.step(at(12, 30), 1, at(6, 30)))
        assertEquals("5 h 5 min", LateRule.span(305))
        assertEquals("6 h", LateRule.span(360))
        assertEquals("45 min", LateRule.span(45))
    }
}
