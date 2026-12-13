package com.riziuzi.bamboo.focus

import com.riziuzi.bamboo.core.Rules
import org.junit.Assert.assertEquals
import org.junit.Test

/** "Cancel (9)" counts down the free-cancel seconds of a block that just started (handbook Ch 18.3 step 23). */
class GraceTest {
    private val start = 1_000_000L
    private val grace = Rules.CANCEL_GRACE_MS

    @Test
    fun showsNineRightAfterTheStart() {
        assertEquals(9, FocusEngine.graceLeftSeconds(start, start + 400, grace))
        assertEquals(9, FocusEngine.graceLeftSeconds(start, start, grace))
    }

    @Test
    fun countsDownAndNeverShowsZeroWhileStillFree() {
        assertEquals(8, FocusEngine.graceLeftSeconds(start, start + 1_000, grace))
        assertEquals(1, FocusEngine.graceLeftSeconds(start, start + 8_999, grace))
    }

    @Test
    fun overAfterNineSeconds() {
        assertEquals(0, FocusEngine.graceLeftSeconds(start, start + 9_000, grace))
        assertEquals(0, FocusEngine.graceLeftSeconds(start, start + 60_000, grace))
    }
}
