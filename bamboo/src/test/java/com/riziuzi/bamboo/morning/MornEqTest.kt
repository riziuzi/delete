package com.riziuzi.bamboo.morning

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MornEqTest {
    private val college = listOf(18.0, 17.0, 17.0, 16.0, 16.0, 8.0, 7.0)
    private val same = List(7) { 14.0 }

    private fun run(week: List<Double>, weeks: Int, first: Int = 540): Pair<List<MornEq.X>, MornEq.Learned?> {
        val y = List(7) { mutableListOf<Double>() }
        var x = List(7) { MornEq.X() }
        var l: MornEq.Learned? = null
        for (w in 1..weeks) {
            week.forEachIndexed { d, v -> y[d] += v + if ((w + d) % 2 == 0) 1.0 else -1.0 }
            l = MornEq.learn(y)
            x = MornEq.step(x, l, w, first)
        }
        return x to l
    }

    @Test fun `the first week only watches`() {
        assertEquals(List(7) { MornEq.X() }, run(college, 1).first)
        assertEquals(null, MornEq.learn(List(7) { emptyList() }))
    }

    @Test fun `equal days share their numbers and different days get their own`() {
        val (_, alike) = run(same, 4)
        assertTrue(alike!!.trust.all { it == 0.0 })
        val (x, l) = run(college, 4)
        assertTrue(l!!.trust.all { it > .8 })
        assertTrue(l.day[0] > 16 && l.day[6] < 9)
        assertTrue(x[0].music > 14 && x[6].music < 10)
    }

    @Test fun `one step is never bigger than two minutes`() {
        val (x, _) = run(college, 2)
        assertEquals(12.0, x[0].music, .001)
        assertEquals(8.0, x[6].music, 1.0)
        assertTrue(x.all { it.pull in 4.5..5.5 && it.rise in 2.5..3.5 })
    }

    @Test fun `after the first month the music gets shorter, down to seven minutes`() {
        assertEquals(17.0, MornEq.goal(17.0, 540, 4).music, .001)
        assertEquals(15.0, MornEq.goal(17.0, 540, 8).music, .001)
        assertEquals(7.0, MornEq.goal(17.0, 540, 60).music, .001)
        assertEquals(6.0, MornEq.goal(6.0, 540, 60).music, .001)
    }

    @Test fun `the same numbers as the page`() {
        // js/morneq.js with the same mornings
        val y = college.map { listOf(it + 1, it - 1, it + 1) }
        val l = MornEq.learn(y)!!
        assertEquals(REF_ALL, l.all, 1e-6); assertEquals(REF_NOISE, l.noise, 1e-6); assertEquals(REF_DIF, l.dif, 1e-6)
        assertEquals(REF_TRUST, l.trust[0], 1e-6); assertEquals(REF_MON, l.day[0], 1e-6); assertEquals(REF_SUN, l.day[6], 1e-6)
    }

    @Test fun `a short night is louder and gentler, and never earlier`() {
        val x = MornEq.X()
        val good = MornEq.tonight(x, 7.0, 7.0, 3, 10)
        val bad = MornEq.tonight(x, 3.5, 7.0, 3, 10)
        assertEquals(good.music, bad.music)
        assertEquals(3, good.loud); assertEquals(5, bad.loud)
        assertEquals(10, good.push); assertEquals(6, bad.push)
        assertFalse(good.short); assertTrue(bad.short)
        assertTrue(bad.rise > good.rise)
        assertEquals("somebody who chose three keeps three", 3, MornEq.tonight(x, 3.0, 7.0, 3, 3).push)
        assertEquals(0, MornEq.tonight(x, 3.0, 7.0, 3, 0).push)
        assertEquals(8, MornEq.tonight(x, 1.0, 7.0, 8, 10).loud)
    }

    @Test fun `not yet gives less every time and ends`() {
        var used = 0.0
        var last = 5.0
        val given = mutableListOf<Double>()
        while (given.size < 200) {
            val m = NotYet.next(used, last)
            if (m <= 0) break
            given += m; used += m; last = m
        }
        assertEquals(5.0, given.first(), .001)
        assertTrue(given.zipWithNext().all { (a, b) -> b <= a + 1e-9 })
        assertTrue(given.size < 60)
        assertEquals(NotYet.ROOM, given.sum(), .001)
        assertEquals("5 more minutes", NotYet.say(5.0)); assertEquals("1 more minute", NotYet.say(1.0)); assertEquals("35 more seconds", NotYet.say(35 / 60.0))
        assertEquals(2.0, NotYet.taken(0.0, 5.0, .4), .001); assertEquals(1.0, NotYet.taken(0.0, 5.0, .05), .001)
    }

    @Test fun `the loudness is found in three mornings`() {
        for (needs in 1..8) {
            var e = Ears()
            var n = 0
            while (!e.done) { e = e.learn(e.at, e.at >= needs); n++ }
            assertTrue("$needs took $n", n <= 3)
            assertEquals(needs, e.at)
        }
        assertTrue(Ears.heard(true, 30.0)); assertTrue(Ears.heard(false, 1.5)); assertFalse(Ears.heard(false, 6.0))
        assertEquals("a night that was louder than the search says nothing", Ears(2, 4), Ears(2, 4).learn(6, true))
    }

    private companion object {
        const val REF_ALL = 14.476190476
        const val REF_NOISE = 1.581841402
        const val REF_DIF = 4.506526719
        const val REF_TRUST = 0.960550551
        const val REF_MON = 18.181171171
        const val REF_SUN = 7.615115115
    }
}
