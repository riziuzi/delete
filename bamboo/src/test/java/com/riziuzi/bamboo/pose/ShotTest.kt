package com.riziuzi.bamboo.pose

import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** Round 15: the morning photo keeps the best frame: centred, still, sharp and lit beats the first face seen. */
class ShotTest {
    private val w = 480f
    private val h = 640f

    @Test fun aCentredStillSharpFrameBeatsAMovingOffCentreBlurredOne() {
        val good = Shot.score(Pt(240f, 250f), Pt(150f, 400f), Pt(330f, 400f), 1f, w, h, sharp = 150f, light = 130)
        val first = Shot.score(Pt(90f, 420f), Pt(20f, 560f), Pt(170f, 590f), 30f, w, h, sharp = 25f, light = 130)
        assertTrue("$good > $first", good > first + 0.3f)
        assertTrue(good > 0.85f)
    }

    @Test fun tooDarkLosesToTheSameFrameLit() {
        val dark = Shot.score(Pt(240f, 250f), Pt(150f, 400f), Pt(330f, 400f), 1f, w, h, 150f, light = 20)
        val lit = Shot.score(Pt(240f, 250f), Pt(150f, 400f), Pt(330f, 400f), 1f, w, h, 150f, light = 120)
        assertTrue(lit > dark)
    }

    @Test fun edgesReadSharperThanAFlatBlur() {
        val n = 32
        val r = Random(3)
        val crisp = IntArray(n * n) { if ((it % n / 4 + it / n / 4) % 2 == 0) 230 else 20 }
        val flat = IntArray(n * n) { 120 + r.nextInt(3) }
        assertTrue(Shot.sharpness(crisp, n, n) > 50f * Shot.sharpness(flat, n, n).coerceAtLeast(1f))
        assertTrue(Shot.light(IntArray(4) { 100 }) == 100)
    }
}
