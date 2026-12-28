package com.riziuzi.bamboo.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** A friend moves once and then stands still; before, the film ran there and back all the time and looked like shaking. */
class PalTest {
    @Test fun `a friend never jumps from one picture to a far one`() = Pal.entries.forEach { p ->
        var last = p.frameAt(0)
        for (ms in 0L..30_000L step 16) { val f = p.frameAt(ms); assertTrue("$p at $ms: $last to $f", abs(f - last) < 1.01f); last = f }
    }

    /** Those who sleep breathe slowly without a stop, and push-ups go on; everybody else rests two seconds and more. */
    @Test fun `a friend stands still between two moves`() = (Pal.entries - setOf(Pal.FUKU_SLEEP, Pal.TOKI_SLEEP, Pal.KURO_LIE, Pal.TOKI_PUSH)).forEach { p ->
        var still = 0L; var most = 0L
        for (ms in 0L..60_000L step 16) { still = if (p.frameAt(ms) == p.frameAt(ms + 16)) still + 16 else 0; most = maxOf(most, still) }
        assertTrue("$p stands still for $most ms", most >= 2_000)
    }

    @Test fun `it begins with the first picture`() = Pal.entries.forEach { assertEquals(it.name, 0f, it.frameAt(0), .01f) }
}
