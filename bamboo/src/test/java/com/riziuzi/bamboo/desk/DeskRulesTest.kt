package com.riziuzi.bamboo.desk

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeskRulesTest {
    private val gap = 15 * 60_000L

    @Test
    fun oneMissLooksAgainTwoMissesMeanAway() {
        val first = DeskRules.after(DeskRules.State(), seen = false, now = 1_000, gapMs = gap)
        assertEquals(DeskRules.Act.LOOK_AGAIN, first.act)
        assertEquals(1_000 + DeskRules.RECHECK_MIN * 60_000L, first.nextMs)
        val second = DeskRules.after(first.state, seen = false, now = 2_000, gapMs = gap)
        assertEquals(DeskRules.Act.AWAY, second.act)
        assertTrue(second.state.away)
        val back = DeskRules.after(second.state, seen = true, now = 3_000, gapMs = gap)
        assertEquals(DeskRules.Act.RESUME, back.act)
        assertEquals(DeskRules.State(), back.state)
    }

    @Test
    fun darkChangesNothingAndAnHourAwayGivesUp() {
        val s = DeskRules.State(misses = 2, firstMissMs = 0, awaySince = 0)
        assertEquals(DeskRules.Act.NO_CHANGE, DeskRules.after(s, null, 1_000, gap).act)
        val late = DeskRules.after(s, false, DeskRules.AWAY_GIVE_UP_MIN * 60_000L, gap)
        assertEquals(DeskRules.Act.GIVE_UP, late.act)
        assertNull(late.nextMs)
    }

    @Test
    fun seenCarriesOnWithTheNormalGap() {
        val d = DeskRules.after(DeskRules.State(), true, 0, gap)
        assertEquals(DeskRules.Act.CARRY_ON, d.act)
        assertEquals(gap, d.nextMs)
        assertTrue(DeskRules.gapMs(0.0) == 12 * 60_000L && DeskRules.gapMs(1.0) == 20 * 60_000L)
    }
}
