package com.riziuzi.bamboo.focus

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** How long the next round of the loop may be when a planned block is coming. */
class LoopTest {
    private fun min(m: Int) = m * 60_000L

    @Test fun `without a planned block the round keeps its length`() = assertEquals(60, Loop.room(min(600), 60, null))

    @Test fun `a round that fits before the planned block keeps its length`() = assertEquals(60, Loop.room(min(600), 60, min(661)))

    @Test fun `a round is shortened to end one minute before the planned block`() = assertEquals(44, Loop.room(min(600), 60, min(645)))

    @Test fun `less than a quarter of an hour is left free`() {
        assertEquals(15, Loop.room(min(600), 60, min(616)))
        assertNull(Loop.room(min(600), 60, min(615)))
        assertNull(Loop.room(min(600), 60, min(590)))
    }

    @Test fun `the break is five minutes unless somebody chooses another, and none is possible`() {
        assertEquals(5, Loop.BREAK)
        assertTrue(0 in Loop.BREAKS && Loop.BREAK in Loop.BREAKS)
    }
}
