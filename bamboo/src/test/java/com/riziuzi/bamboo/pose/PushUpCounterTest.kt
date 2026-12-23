package com.riziuzi.bamboo.pose

import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

/**
 * Round 15 (your note: two or three quick push-ups didn't count; you had to stop at a point). The counter reads the
 * elbow angle from the skeleton. These play bodies frame by frame: quick reps that never lock out still count, a
 * wobble or a half dip never does, and standing never does.
 */
class PushUpCounterTest {
    /** Both arms at elbow angle [deg] (the shoulder above the elbow, the forearm opened by [deg] from the upper arm). */
    private fun body(deg: Float, standing: Boolean = false): Body {
        val r = Math.toRadians(deg.toDouble())
        fun side(x0: Float) = listOf(
            Pt(x0, 0f), Pt(x0, 100f), Pt(x0 + (100 * sin(r)).toFloat(), (100 - 100 * cos(r)).toFloat()),
        )
        val (ls, le, lw) = side(0f)
        val (rs, re, rw) = side(300f)
        val pts = mutableMapOf(
            Joint.L_SHOULDER to ls, Joint.L_ELBOW to le, Joint.L_WRIST to lw,
            Joint.R_SHOULDER to rs, Joint.R_ELBOW to re, Joint.R_WRIST to rw,
        )
        if (standing) { pts[Joint.L_HIP] = Pt(0f, 400f); pts[Joint.R_HIP] = Pt(300f, 400f) }
        return Body(pts)
    }

    /** Runs the angles through a fresh counter, 30 frames a second, and gives the count. */
    private fun count(angles: List<Float>, standing: Boolean = false): Int {
        val c = PushUpCounter()
        angles.forEachIndexed { i, a -> c.update(body(a, standing), i * 33L) }
        return c.count
    }

    /** [n] reps from [top] down to [bottom] and back, [frames] frames each, with a little shake. */
    private fun reps(n: Int, top: Float, bottom: Float, frames: Int, shake: Float = 0f): List<Float> {
        val out = ArrayList<Float>()
        repeat(6) { out += top }
        var k = 0
        repeat(n) {
            for (f in 0 until frames) {
                val ph = f / frames.toFloat() * 2 * Math.PI
                val a = top - (top - bottom) * (0.5 - 0.5 * cos(ph)).toFloat()
                out += a + shake * sin(k++ * 2.7f)
            }
        }
        repeat(6) { out += top }
        return out
    }

    @Test fun slowFullPushUpsCount() = assertEquals(5, count(reps(5, 175f, 80f, 45)))

    @Test fun quickPushUpsThatNeverLockOutStillCount() = assertEquals(5, count(reps(5, 155f, 122f, 9, shake = 3f)))

    @Test fun veryQuickOnesAtFifteenFramesASecondCount() = assertEquals(3, count(reps(3, 165f, 105f, 5)))

    @Test fun aRepCountsAsSoonAsItIsBackUpNotAtFullLockOut() =
        assertEquals(1, count(listOf(170f, 170f, 150f, 120f, 95f, 90f, 100f, 120f, 140f, 141f, 141f)))

    @Test fun aWobbleNeverCounts() = assertEquals(0, count(List(300) { 165f + 6f * sin(it * 1.3f) }))

    @Test fun aHalfDipIsNotAPushUp() = assertEquals(0, count(reps(5, 172f, 150f, 20)))

    @Test fun standingNeverCounts() = assertEquals(0, count(reps(4, 175f, 80f, 30), standing = true))
}
