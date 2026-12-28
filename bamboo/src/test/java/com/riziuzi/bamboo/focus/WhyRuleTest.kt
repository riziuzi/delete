package com.riziuzi.bamboo.focus

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Kon says why blocks break off only when the same thing was seen four times. */
class WhyRuleTest {
    private fun door(m: Int = 20) = Broke("Work", m, listOf("chrome", "youtube"))
    private val other = Broke("Maths", 50, listOf("notes"))

    @Test fun threeTimesIsNotEnough() {
        assertNull(WhyRule.of(emptyList()))
        assertNull(WhyRule.of(List(3) { door(it * 11 + 5) } + other))
        assertNull(WhyRule.of(List(3) { Broke("History", 2) }))
    }

    @Test fun theDoorBetweenTwoApps() {
        val w = WhyRule.of(List(4) { door(it * 11 + 5) } + other)!!
        assertEquals(listOf("door", 4, "chrome", "youtube"), listOf(w.k, w.n, w.a, w.b))
        // The app is closed in a block anyway: nothing is left to change.
        assertNull(WhyRule.of(List(4) { door(it * 11 + 5) }, setOf("youtube")))
    }

    @Test fun aMessage() = assertEquals("msg", WhyRule.of(List(4) { Broke("Work", it * 13, pulled = true) })!!.k)

    @Test fun aHardBeginningNamesTheSubject() {
        val w = WhyRule.of(List(4) { Broke("History", it) } + List(3) { Broke("Maths", 1) })!!
        assertEquals("begin" to "History", w.k to w.a)
        assertEquals(10, w.length)
        assertNull("four different subjects are not one subject", WhyRule.of(listOf("a", "b", "c", "d").map { Broke(it, 2) }))
    }

    @Test fun theStrengthEnds() {
        val w = WhyRule.of(listOf(36, 38, 40, 37, 39).map { Broke("s$it", it) } + Broke("x", 70))!!
        assertEquals(listOf("tired", 5, 36, 40), listOf(w.k, w.n, w.m, w.to))
        assertEquals(35, w.length)
        assertNull("spread over an hour", WhyRule.of(listOf(20, 31, 42, 53, 64).map { Broke("s", it) }))
        assertNull("nobody knows when", WhyRule.of(List(6) { Broke("s", -1) }))
    }

    @Test fun somebodyInTheRoom() {
        assertEquals("room", WhyRule.of(List(4) { Broke("Work", it * 9, touched = false, empty = true) })!!.k)
        assertNull("the phone was in the hand", WhyRule.of(List(4) { Broke("Work", it * 9, touched = true, empty = true) }))
    }

    @Test fun oldBlocksAreForgotten() = assertNull(WhyRule.of(List(4) { door(it * 11) } + List(8) { Broke("Maths", it * 7 + 20, listOf("notes")) }))

    @Test fun itLastsAWeek() {
        val d = LocalDate.of(2026, 12, 27)
        val w = Why("door", 4, "chrome", "youtube", from = d)
        assertEquals(w, Why.decode(w.encode()))
        assertEquals(w.copy(seen = true), Why.decode(w.copy(seen = true).encode()))
        assertTrue(w.active(d) && w.active(d.plusDays(6)))
        assertFalse(w.active(d.plusDays(7)) || Why("msg", 4).active(d))
        assertNull(Why.decode(""))
    }
}
