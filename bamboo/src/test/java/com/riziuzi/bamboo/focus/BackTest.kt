package com.riziuzi.bamboo.focus

import com.riziuzi.bamboo.focus.Back.Facts
import com.riziuzi.bamboo.focus.Back.Offer
import com.riziuzi.bamboo.focus.Back.Step
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** When somebody is brought back to work, and with what. */
class BackTest {
    private val afternoon = Facts(16 * 60 + 5)

    @Test fun `nobody is called while a day goes well`() {
        assertFalse(Back.needed(Facts(11 * 60)))                                       // the morning is still theirs
        assertFalse(Back.needed(afternoon.copy(done = 10 * 60)))                       // something is finished already
        assertFalse(Back.needed(afternoon.copy(busy = true)))                          // a block runs, or everything is off
        assertFalse(Back.needed(afternoon.copy(next = afternoon.minute + 20)))         // the next block begins soon anyway
        assertFalse(Back.needed(afternoon.copy(known = false)))                        // the first day with the app
        assertFalse(Back.needed(Facts(23 * 60)))                                       // it is nearly night
    }

    @Test fun `a day that has not begun by four is one to help with`() {
        assertFalse(Back.needed(Facts(15 * 60 + 59)))
        assertTrue(Back.needed(Facts(16 * 60)))
        assertTrue(Back.needed(afternoon.copy(next = afternoon.minute + 90)))
    }

    @Test fun `a broken block is left alone for twenty minutes, and forgotten once work goes on`() {
        val f = Facts(10 * 60 + 19, broke = 10 * 60)
        assertFalse(Back.needed(f))
        assertTrue(Back.needed(f.copy(minute = 10 * 60 + 20)))
        assertTrue(Back.needed(f.copy(minute = 11 * 60, done = 9 * 60 + 30)))
        assertFalse(Back.needed(f.copy(minute = 11 * 60, done = 10 * 60 + 40)))
    }

    @Test fun `three offers a day, an hour apart, and then it is quiet`() {
        val t = afternoon.minute
        assertEquals(Step.EASY, Back.step(afternoon))
        assertEquals(Step.EASY, Back.step(afternoon.copy(minute = t + 59, shown = listOf(t))))
        assertEquals(Step.OTHER, Back.step(afternoon.copy(minute = t + 60, shown = listOf(t))))
        assertEquals(Step.WORDS, Back.step(afternoon.copy(minute = t + 120, shown = listOf(t, t + 60))))
        assertNull(Back.step(afternoon.copy(minute = t + 180, shown = listOf(t, t + 60, t + 120))))
    }

    @Test fun `the easiest subject is the one that gets finished, from its second block on`() {
        val l = listOf(Triple("Physics", 1, 4), Triple("Physics", 2, 4), Triple("Maths", 4, 4), Triple("Maths", 3, 4), Triple("Art", 2, 2))
        assertEquals(listOf("Maths", "Physics"), Back.easiest(l))
        assertEquals(emptyList<String>(), Back.easiest(emptyList()))
    }

    @Test fun `the words say what a tap does, and the third time what was already done`() {
        assertEquals("10 minutes of Maths", Back.words(Offer(Step.EASY, "Maths", 3, null)).first)
        val w = Back.words(Offer(Step.WORDS, "Maths", 41, "yesterday at 9 pm"))
        assertEquals("10 minutes of any subject", w.first)
        assertTrue(w.second.startsWith("Study time so far: 41 min. Last block: yesterday at 9 pm."))
        assertTrue(Back.words(Offer(Step.WORDS, "Maths", 0, null)).second.startsWith("No study recorded today."))
    }
}
