package com.riziuzi.utho.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeskRulesTest {
    private val min = 60_000L
    private val t0 = 1_000_000_000L
    private val gap = 15 * min

    @Test fun seenCarriesOn() {
        val d = DeskRules.after(DeskRules.State(), true, t0, gap)
        assertEquals(DeskRules.Act.CARRY_ON, d.act)
        assertEquals(t0 + gap, d.nextMs)
    }

    @Test fun nobodyOnceLooksAgainIn5Minutes() {
        val d = DeskRules.after(DeskRules.State(), false, t0, gap)
        assertEquals(DeskRules.Act.LOOK_AGAIN, d.act)
        assertEquals(t0 + 5 * min, d.nextMs)
        assertEquals(1, d.state.misses)
        assertEquals(t0, d.state.firstMissMs)
    }

    @Test fun nobodyTwiceStopsAtTheFirstMiss() {
        val once = DeskRules.after(DeskRules.State(), false, t0, gap)
        val twice = DeskRules.after(once.state, false, t0 + 5 * min, gap)
        assertEquals(DeskRules.Act.STOP_TIMER, twice.act)
        assertEquals(t0, twice.stopAtMs)
        assertTrue(twice.state.away)
        assertEquals(t0, twice.state.awaySince)
    }

    @Test fun seenOnceInBetweenResetsTheCount() {
        val once = DeskRules.after(DeskRules.State(), false, t0, gap)
        val back = DeskRules.after(once.state, true, t0 + 5 * min, gap)
        assertEquals(DeskRules.Act.CARRY_ON, back.act)
        assertEquals(0, back.state.misses)
    }

    @Test fun backAtTheDeskResumes() {
        val away = DeskRules.State(2, t0, t0)
        val d = DeskRules.after(away, true, t0 + 13 * min, gap)
        assertEquals(DeskRules.Act.RESUME, d.act)
        assertFalse(d.state.away)
    }

    @Test fun awayForAnHourGivesUp() {
        val away = DeskRules.State(2, t0, t0)
        assertEquals(DeskRules.Act.STILL_AWAY, DeskRules.after(away, false, t0 + 30 * min, gap).act)
        val d = DeskRules.after(away, false, t0 + 61 * min, gap)
        assertEquals(DeskRules.Act.GIVE_UP, d.act)
        assertNull(d.nextMs)
    }

    @Test fun tooDarkChangesNothing() {
        val once = DeskRules.after(DeskRules.State(), false, t0, gap)
        val dark = DeskRules.after(once.state, null, t0 + 5 * min, gap)
        assertEquals(DeskRules.Act.NO_CHANGE, dark.act)
        assertEquals(1, dark.state.misses)
    }

    @Test fun gapsAre3To4AnHour() {
        assertEquals(12 * min, DeskRules.gapMs(0.0))
        assertEquals(20 * min, DeskRules.gapMs(1.0))
    }

    @Test fun personNeedsHeadAndShoulders() {
        assertTrue(DeskRules.isPerson(mapOf(Joint.NOSE to 0.9f, Joint.L_SHOULDER to 0.8f)))
        assertTrue(DeskRules.isPerson(mapOf(Joint.L_SHOULDER to 0.9f, Joint.R_SHOULDER to 0.7f)))
        assertFalse(DeskRules.isPerson(mapOf(Joint.NOSE to 0.9f, Joint.L_SHOULDER to 0.3f)))
        assertFalse(DeskRules.isPerson(emptyMap()))
    }

    @Test fun motionStillFaceDown() {
        val flat = List(20) { floatArrayOf(0.02f * (it % 3), -0.03f, -9.78f) }
        val r = MotionRules.evaluate(flat)
        assertTrue(r.still)
        assertTrue(r.faceDown)
    }

    @Test fun motionWalkingIsNotStill() {
        val walk = List(20) { i -> floatArrayOf(if (i % 2 == 0) 2.5f else -2.0f, 9.0f + (i % 4), 1.5f) }
        assertFalse(MotionRules.evaluate(walk).still)
    }

    @Test fun motionOnAStand() {
        val stand = List(20) { floatArrayOf(0.1f, 8.6f, 4.6f) }
        val r = MotionRules.evaluate(stand)
        assertTrue(r.still)
        assertFalse(r.faceDown)
        assertFalse(r.faceUp)
    }
}
