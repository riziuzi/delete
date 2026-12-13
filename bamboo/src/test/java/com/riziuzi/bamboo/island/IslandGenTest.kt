package com.riziuzi.bamboo.island

import com.riziuzi.bamboo.world.Plant
import com.riziuzi.bamboo.world.Plot
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

/** The living mountain (build 30): the island comes from the seed alone and is painted the same way every time. */
class IslandGenTest {
    private val seed = 1234567L

    @Test
    fun theSameSeedMakesTheSameIsland() {
        val a = IslandGen.make(seed, 105)
        val b = IslandGen.make(seed, 105)
        assertArrayEquals(a.ground.h, b.ground.h, 0f)
        assertEquals(a.plots, b.plots)
        assertEquals(a.trees, b.trees)
        assertEquals(a.river, b.river)
        assertEquals(a.village, b.village)
        assertEquals(a.summit, b.summit)
        // Another seed, another island.
        val c = IslandGen.make(42L, 105)
        assertFalse(a.ground.h.contentEquals(c.ground.h))
        assertFalse(a.plots == c.plots)
    }

    @Test
    fun theMountainHasAllItsTerracesAndTheTempleOnTop() {
        for (s in listOf(seed, 42L, -987654321L, 7L)) {
            val island = IslandGen.make(s, 105)
            assertEquals("seed $s: the summit is the top terrace", Island.LEVELS, island.summit.level)
            // Sea all round the edges.
            for (x in listOf(2f, 500f, 997f)) assertEquals(-1, island.ground.levelAt(x, 2f))
            assertEquals(-1, island.ground.levelAt(2f, 640f))
            assertEquals(-1, island.ground.levelAt(997f, 640f))
        }
    }

    @Test
    fun onePlotPerDayClimbingTheTerracesOnLand() {
        for (s in listOf(seed, 42L, -987654321L)) {
            for (cap in listOf(105, 210)) {
                val island = IslandGen.make(s, cap)
                val plots = island.plots
                assertEquals(cap, plots.size)
                // Every plot on a land terrace, and the days climb: a plot is never on a lower terrace than the day before.
                plots.forEach { assertTrue("seed $s: plot on land", it.level >= 1 && island.ground.levelAt(it.x, it.y) == it.level) }
                plots.zipWithNext().forEach { (p, q) -> assertTrue("seed $s cap $cap: plots climb", q.level >= p.level) }
                // Plots are spread out: no two share a place.
                for (i in plots.indices) for (j in i + 1 until plots.size) {
                    assertTrue("seed $s cap $cap: plots $i and $j apart", hypot(plots[i].x - plots[j].x, plots[i].y - plots[j].y) >= 1.5f)
                }
                // None in the river or on the village meadow.
                plots.forEach { assertFalse(island.isRiver(it.x, it.y)) }
            }
        }
    }

    @Test
    fun theRiverRunsFromHighUpToTheSea() {
        for (s in listOf(seed, 42L, -987654321L)) {
            val island = IslandGen.make(s, 105)
            val r = island.river
            assertTrue("seed $s: a long river", r.size > 100)
            assertTrue("seed $s: it starts high up", r.first().level >= Island.LEVELS - 4)
            assertTrue("seed $s: it reaches the sea", island.ground.heightAt(r.last().x, r.last().y) < Island.SEA || r.last().y >= Island.DEPTH - 3f)
            // Trees keep out of the water.
            island.trees.forEach { assertFalse(island.isRiver(it.spot.x, it.spot.y)) }
        }
    }

    @Test
    fun thePictureIsTheSameEveryTimeAndShowsSkySeaAndLand() {
        val island = IslandGen.make(seed, 105)
        val w = 108
        val h = 234
        val win = IslandFrame.fit(w.toFloat(), h.toFloat())
        val a = IslandPaint.paint(island, IslandLook.GOOD, win, w, h)
        val b = IslandPaint.paint(island, IslandLook.GOOD, win, w, h)
        assertArrayEquals(a, b)
        assertEquals(w * h, a.size)
        assertTrue("all pixels opaque", a.all { (it ushr 24) == 0xFF })
        // Sky at the top, sea in the bottom corners, green land in between.
        val top = a[0]
        assertTrue("blue sky at the top", (top and 0xFF) > ((top shr 16) and 0xFF))
        val corner = a[(h - 1) * w]
        assertTrue("sea at the bottom", (corner and 0xFF) > ((corner shr 16) and 0xFF) + 40)
        val green = a.count { ((it shr 8) and 0xFF) > ((it shr 16) and 0xFF) + 20 && ((it shr 8) and 0xFF) > (it and 0xFF) + 20 }
        assertTrue("plenty of green land ($green)", green > w * h / 8)
        // A frosty day paints the top of the mountain white and the land paler.
        val frost = IslandPaint.paint(island, IslandLook.FROST, win, w, h)
        val white = frost.count { ((it shr 16) and 0xFF) > 220 && ((it shr 8) and 0xFF) > 220 && (it and 0xFF) > 220 }
        val whiteGood = a.count { ((it shr 16) and 0xFF) > 220 && ((it shr 8) and 0xFF) > 220 && (it and 0xFF) > 220 }
        assertTrue("frost whitens the island ($white vs $whiteGood)", white > whiteGood * 2)
    }

    @Test
    fun theCameraNeverFailsOnAnyScreenSizeOrZoom() {
        // Build 34 closed on a 1216 x 2640 phone: at the full view, rounding made the allowed range empty.
        val sizes = listOf(1216 to 2640, 1080 to 2400, 1080 to 2412, 1440 to 3168, 1080 to 2340, 720 to 1600, 1440 to 3200, 1260 to 2800) +
            (0 until 300).map { 600 + it * 3 to 1300 + it * 7 }
        for ((w, h) in sizes) {
            val fit = IslandFrame.fit(w.toFloat(), h.toFloat())
            for (z in listOf(1f, 0.99999994f, 1.0000001f, 1.5f, 2.2f, 3f, 3.5f, Float.NaN)) {
                for ((x, y) in listOf(500f to 400f, -1e6f to 1e6f, 1e6f to -1e6f, Float.NaN to Float.NaN)) {
                    val (cz, cx, cy) = IslandFrame.clamp(fit, z, x, y, 3f)
                    assertTrue("$w x $h zoom $z", cz in 1f..3f && !cx.isNaN() && !cy.isNaN())
                    val win = IslandFrame.window(fit, cz, cx, cy)
                    // The view stays inside the frame (to within rounding).
                    assertTrue("$w x $h zoom $z inside", win.x0 >= fit.x0 - 0.01f && win.x0 + win.w <= fit.x0 + fit.w + 0.01f)
                    assertTrue("$w x $h zoom $z inside", win.y0 >= fit.y0 - 0.01f && win.y0 + win.h <= fit.y0 + fit.h + 0.01f)
                }
            }
        }
    }

    @Test
    fun plantedPlotsAreDrawnAndFuturePlotsAreNot() {
        val island = IslandGen.make(seed, 105)
        val drawn = ArrayList<Float>()
        val pen = object : Pen {
            override fun oval(cx: Float, cy: Float, rx: Float, ry: Float, argb: Int) {}
            override fun polygon(xs: FloatArray, ys: FloatArray, argb: Int) {}
            override fun line(x0: Float, y0: Float, x1: Float, y1: Float, width: Float, argb: Int) { drawn += x0 }
            override fun leaf(cx: Float, cy: Float, length: Float, width: Float, degrees: Float, argb: Int) {}
        }
        val tones: (Int) -> Tone = { Tone(-1, -1, -1, -1) }
        val win = IslandFrame.fit(1080f, 2340f)
        fun lines(plots: List<Plot>, today: Int): Int {
            drawn.clear()
            IslandDecor.draw(pen, island, IslandLook.GOOD, plots, today, win, 1080f, tones)
            return drawn.size
        }
        val bare = (0..5).map { Plot(it, "d$it", emptyList()) }
        val planted = (0..5).map { Plot(it, "d$it", listOf(Plant(true, 0), Plant(false, 1))) }
        assertTrue("bamboo draws stems", lines(planted, 5) > lines(bare, 5))
        // Today's plot with nothing yet draws nothing (it glows on screen instead); past bare plots show tilled earth.
        assertEquals(lines(bare.take(5), 5), lines(bare, 5))
    }
}
