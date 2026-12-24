package com.riziuzi.bamboo.ui.home

import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import com.riziuzi.bamboo.ui.lanterns.LanternDay
import com.riziuzi.bamboo.ui.plants.PlantSpecies
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The home's touches (round 14): the arc held and turned (the day under a still sun; the earth never turns), the arc
 * slid close from the bubble or the empty space with a fling that carries on, and lanterns pulled, flicked off, or
 * (grey, never done) pulled down to do late. Boots Robolectric, so it runs on the PC and not on CI (see build.gradle).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xhdpi")
class ArcTouchTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val touch = ArcTouch()
    private var taps = 0
    private val skipped = ArrayList<String>()
    private val pulled = ArrayList<String>()

    private fun show(minute: Float = 600f, notDone: Set<String> = emptySet(), skippedNow: Set<String> = emptySet()) {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            HomeStage(
                minute, LanternDay.sample, false, 0f, 0f, PlantSpecies.of(0), 100f, onPlantTap = { taps++ },
                actions = ArcActions(
                    info = { null }, onMove = { _, _ -> null }, onPull = { pulled += it }, onSkip = { skipped += it }, onUndo = {}, onAdd = {}, onRed = { _, _ -> },
                ),
                touch = touch, notDone = notDone, skipped = skippedNow,
            )
        }
        rule.mainClock.advanceTimeBy(100L)
        draw()
    }

    /** Lets the UI thread run what the gesture changed, then moves the clock on [ms]. */
    private fun settle(ms: Long) {
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(ms)
    }

    /** Robolectric lays out but doesn't draw on its own; the arc finds its lanterns while it draws. */
    private fun draw() = rule.runOnIdle {
        val view = rule.activity.findViewById<android.view.View>(android.R.id.content)
        val bmp = android.graphics.Bitmap.createBitmap(view.width, view.height, android.graphics.Bitmap.Config.ARGB_8888)
        view.draw(android.graphics.Canvas(bmp))
    }

    /** A point on the arc's touch area with no lantern, ghost or sun under it. */
    private fun emptySky(w: Float, h: Float): Offset {
        val hits = touch.hits
        for (fy in listOf(0.55f, 0.5f, 0.6f, 0.45f)) for (fx in listOf(0.72f, 0.78f, 0.66f, 0.85f, 0.6f)) {
            val p = Offset(w * fx, h * fy)
            val busy = (hits.hanging + hits.risen + hits.ghosts).any { it.second.inflate(30f).contains(p) } ||
                (hits.bulb != Offset.Unspecified && (p - hits.bulb).getDistance() < 80f)
            if (!busy) return p
        }
        error("no empty sky")
    }

    @Test
    fun holdingTheArcAndSlidingLeftTurnsTheDayOnUnderTheSun() {
        show()
        rule.onNodeWithTag("arc-touch").performTouchInput {
            val p = emptySky(width.toFloat(), height.toFloat())
            down(p)
            repeat(10) { moveBy(Offset(-12f, 0f)) }
        }
        rule.mainClock.advanceTimeBy(50L)
        val m = touch.scrub
        assertNotNull("the arc takes the drag", m)
        assertTrue("sliding left is later: $m", m!! > 630f)
        assertTrue(touch.turnByArc && touch.turning)
        assertEquals(m - 600f, touch.arcShift(600f, 0f), 0.01f)
        rule.onNodeWithTag("arc-touch").performTouchInput { up() }
        rule.mainClock.advanceTimeBy(50L)
        assertNull(touch.scrub)
        assertEquals(m, touch.coastFrom, 0.01f)
        assertTrue("it rests where it was let go, or further on", touch.backFrom >= m - 0.01f)
    }

    /** Round 19 (your note: it didn't turn fully): slid a long way, it turns on past midnight, as far as it's turned. */
    @Test
    fun itTurnsOnPastMidnightIntoTomorrow() {
        show(minute = 1200f)
        rule.onNodeWithTag("arc-touch").performTouchInput {
            down(emptySky(width.toFloat(), height.toFloat()))
            repeat(40) { moveBy(Offset(-18f, 0f), delayMillis = 40L) }
        }
        rule.mainClock.advanceTimeBy(50L)
        val m = touch.scrub ?: error("not turning")
        assertTrue("past midnight: $m", m > 1500f)
        // Tomorrow's lanterns are on the arc, and it still draws.
        draw()
        assertTrue(touch.hits.hanging.any { it.first == "s-maths-am" })
        rule.onNodeWithTag("arc-touch").performTouchInput { up() }
    }

    @Test
    fun andBackPastSixIntoLastNight() {
        show(minute = 420f)
        rule.onNodeWithTag("arc-touch").performTouchInput {
            down(emptySky(width.toFloat(), height.toFloat()))
            repeat(30) { moveBy(Offset(18f, 0f), delayMillis = 40L) }
        }
        rule.mainClock.advanceTimeBy(50L)
        assertTrue("before 6 am: ${touch.scrub}", (touch.scrub ?: 9999f) < 300f)
        draw()
        rule.onNodeWithTag("arc-touch").performTouchInput { up() }
    }

    /** Round 19 (your note: "I am not able to drag"): a slide that starts on a lit lantern turns the arc (it did nothing). */
    @Test
    fun aSlideFromALitLanternTurnsTheArc() {
        // 10:40, Polity (10:00 – 12:30) is lit.
        show(minute = 640f)
        val r = touch.hits.hanging.first { it.first == "s-polity" }.second
        rule.onNodeWithTag("arc-touch").performTouchInput {
            down(r.center)
            repeat(10) { moveBy(Offset(-14f, 0f)) }
        }
        rule.mainClock.advanceTimeBy(50L)
        assertTrue("turning", touch.turning && (touch.scrub ?: 0f) > 660f)
        rule.onNodeWithTag("arc-touch").performTouchInput { up() }
        assertTrue(pulled.isEmpty() && skipped.isEmpty())
    }

    @Test
    fun aSlideFromAFinishedLanternInTheSkyTurnsTheArc() {
        // 4 pm: the morning's lanterns have risen into the sky.
        show(minute = 960f)
        rule.mainClock.advanceTimeBy(8000L)
        draw()
        val r = touch.hits.risen.firstOrNull()?.second ?: error("no risen lantern: ${touch.hits.risen}")
        rule.onNodeWithTag("arc-touch").performTouchInput {
            down(r.center)
            repeat(10) { moveBy(Offset(14f, 0f)) }
        }
        rule.mainClock.advanceTimeBy(50L)
        assertTrue("turning", touch.turning && (touch.scrub ?: 9999f) < 940f)
        rule.onNodeWithTag("arc-touch").performTouchInput { up() }
    }

    @Test
    fun aSidewaysSlideOnALaterLanternTurnsTheArcInsteadOfTuggingIt() {
        show()
        val r = touch.hits.hanging.first { it.first == "s-revision" }.second
        rule.onNodeWithTag("arc-touch").performTouchInput {
            down(r.center)
            repeat(10) { moveBy(Offset(-14f, 1f)) }
        }
        rule.mainClock.advanceTimeBy(50L)
        assertTrue(touch.turning)
        assertNull("not pulled", touch.pulled)
        rule.onNodeWithTag("arc-touch").performTouchInput { up() }
    }

    @Test
    fun aFlickCarriesTheArcOn() {
        show()
        rule.onNodeWithTag("arc-touch").performTouchInput {
            down(emptySky(width.toFloat(), height.toFloat()))
            moveBy(Offset(-40f, 0f), delayMillis = 16L)
            moveBy(Offset(-40f, 0f), delayMillis = 16L)
            moveBy(Offset(-40f, 0f), delayMillis = 16L)
            up()
        }
        rule.mainClock.advanceTimeBy(30L)
        assertTrue("it carries on: ${touch.coastFrom} → ${touch.backFrom}", touch.coastDur > 0f && touch.backFrom > touch.coastFrom + 60f)
    }

    @Test
    fun slidingRightTurnsItBack() {
        show()
        rule.onNodeWithTag("arc-touch").performTouchInput {
            down(emptySky(width.toFloat(), height.toFloat()))
            repeat(10) { moveBy(Offset(12f, 0f)) }
        }
        rule.mainClock.advanceTimeBy(50L)
        assertTrue("earlier: ${touch.scrub}", (touch.scrub ?: 9999f) < 570f)
        rule.onNodeWithTag("arc-touch").performTouchInput { up() }
    }

    @Test
    fun theBubbleTakesATapAndASlideButNeverTurns() {
        show()
        rule.onNodeWithTag("plant-tap").performTouchInput { down(center); up() }
        rule.mainClock.advanceTimeBy(50L)
        assertEquals(1, taps)
        // Sideways on the bubble does nothing now.
        rule.onNodeWithTag("plant-tap").performTouchInput { down(center); repeat(8) { moveBy(Offset(14f, 0f)) }; up() }
        rule.mainClock.advanceTimeBy(50L)
        assertNull(touch.scrub)
        assertEquals(0f, touch.arcShift(600f, 0f), 0f)
        // Down brings the arc close.
        rule.onNodeWithTag("plant-tap").performTouchInput { down(center); repeat(8) { moveBy(Offset(0f, 30f)) }; up() }
        settle(1500L)
        assertEquals(1f, touch.zoom, 0.01f)
    }

    @Test
    fun aQuickFlickOnTheEmptySpaceGoesAllTheWay() {
        show()
        rule.onNodeWithTag("home-slide").performTouchInput {
            down(Offset(width * 0.08f, height * 0.8f))
            moveBy(Offset(0f, 30f), delayMillis = 16L)
            moveBy(Offset(0f, 30f), delayMillis = 16L)
            up()
        }
        settle(30L)
        assertEquals(1f, touch.zoomGoal ?: touch.zoom, 0f)
        settle(1500L)
        assertEquals(1f, touch.zoom, 0.01f)
    }

    @Test
    fun aSlowShortSlideGoesBack() {
        show()
        rule.onNodeWithTag("home-slide").performTouchInput {
            down(Offset(width * 0.08f, height * 0.8f))
            repeat(6) { moveBy(Offset(0f, 8f), delayMillis = 120L) }
            repeat(4) { moveBy(Offset(0f, 0f), delayMillis = 120L) }
            up()
        }
        settle(300L)
        settle(1500L)
        assertEquals(0f, touch.zoom, 0.01f)
    }

    @Test
    fun pulledALittleThenFlickedUpItFliesOff() {
        show()
        val (id, r) = touch.hits.hanging.firstOrNull { it.first == "s-revision" } ?: error("hits: ${touch.hits.hanging.map { it.first }}")
        rule.onNodeWithTag("arc-touch").performTouchInput {
            down(r.center)
            repeat(3) { moveBy(Offset(0f, 12f)) }
            repeat(3) { moveBy(Offset(0f, -90f)) }
            up()
        }
        rule.mainClock.advanceTimeBy(50L)
        assertEquals(listOf(id), skipped)
        assertTrue(pulled.isEmpty())
        assertNotNull(touch.flownAt[id])
    }

    @Test
    fun pulledALittleAndLetGoItSwingsBackAndStays() {
        show()
        val (id, r) = touch.hits.hanging.firstOrNull { it.first == "s-revision" } ?: error("hits: ${touch.hits.hanging.map { it.first }}")
        rule.onNodeWithTag("arc-touch").performTouchInput {
            down(r.center)
            repeat(4) { moveBy(Offset(4f, 12f), delayMillis = 60L) }
            repeat(4) { moveBy(Offset(0f, 0f), delayMillis = 60L) }
            up()
        }
        rule.mainClock.advanceTimeBy(50L)
        assertTrue(skipped.isEmpty())
        assertTrue(pulled.isEmpty())
        assertEquals(id, touch.pullBack)
    }

    @Test
    fun aGreyLanternCanStillBePulledDownToDoItLate() {
        // 10:40, Polity (10:00 – 12:30) never started: grey. Pull it down far enough and it starts.
        show(minute = 640f, notDone = setOf("s-polity"))
        assertTrue(touch.hits.grey.contains("s-polity"))
        val r = touch.hits.hanging.first { it.first == "s-polity" }.second
        rule.onNodeWithTag("arc-touch").performTouchInput {
            down(r.center)
            repeat(12) { moveBy(Offset(0f, 30f), delayMillis = 40L) }
            repeat(3) { moveBy(Offset(0f, 0f), delayMillis = 60L) }
            up()
        }
        rule.mainClock.advanceTimeBy(50L)
        assertEquals(listOf("s-polity"), pulled)
    }

    @Test
    fun theSunCantBeDraggedHoldingItTurnsTheArc() {
        // 1:20 pm, the sun between the lanterns.
        show(minute = 800f)
        val sun = touch.hits.bulb
        assertTrue(sun != Offset.Unspecified)
        // The top of the sun: the nap lantern hangs just under it.
        val top = sun + Offset(0f, -14f)
        assertTrue((touch.hits.hanging + touch.hits.risen).none { it.second.inflate(24f).contains(top) })
        rule.onNodeWithTag("arc-touch").performTouchInput {
            down(top)
            repeat(10) { moveBy(Offset(-12f, 0f)) }
        }
        rule.mainClock.advanceTimeBy(50L)
        assertTrue("the arc turns, not the sun", touch.turnByArc && touch.turning)
        rule.onNodeWithTag("arc-touch").performTouchInput { up() }
    }

    @Test
    fun aGreyLanternLetGoWithAFlickGoesBackUpAndIsNotSkipped() {
        show(minute = 640f, notDone = setOf("s-polity"))
        val r = touch.hits.hanging.first { it.first == "s-polity" }.second
        rule.onNodeWithTag("arc-touch").performTouchInput {
            down(r.center)
            repeat(3) { moveBy(Offset(0f, 12f)) }
            repeat(3) { moveBy(Offset(0f, -90f)) }
            up()
        }
        rule.mainClock.advanceTimeBy(50L)
        assertTrue(skipped.isEmpty())
        assertEquals("s-polity", touch.pullBack)
        // Still grey and still there to pull once it has swung back (the tests' clock stands still: move the let-go back).
        touch.pullBackAt = -10f
        draw()
        assertTrue(touch.hits.grey.contains("s-polity"))
    }

    @Test
    fun aGreyLanternSwingingBackCanBeCaughtAndPulledAgain() {
        show(minute = 640f, notDone = setOf("s-polity"))
        var r = touch.hits.hanging.first { it.first == "s-polity" }.second
        // A short pull, let go: it swings back up its string.
        rule.onNodeWithTag("arc-touch").performTouchInput {
            down(r.center)
            repeat(4) { moveBy(Offset(0f, 14f), delayMillis = 40L) }
            up()
        }
        rule.mainClock.advanceTimeBy(50L)
        assertEquals("s-polity", touch.pullBack)
        assertTrue(pulled.isEmpty())
        // Mid-swing (the tests' clock stands still, so it is caught the moment it was let go).
        draw()
        assertTrue("still catchable while it swings", touch.hits.grey.contains("s-polity"))
        r = touch.hits.hanging.first { it.first == "s-polity" }.second
        rule.onNodeWithTag("arc-touch").performTouchInput {
            down(r.center)
            repeat(12) { moveBy(Offset(0f, 30f), delayMillis = 40L) }
            repeat(3) { moveBy(Offset(0f, 0f), delayMillis = 60L) }
            up()
        }
        rule.mainClock.advanceTimeBy(50L)
        assertEquals(listOf("s-polity"), pulled)
    }

    @Test
    fun aSkippedLanternWhoseTimePassedCanBePulledDownToo() {
        show(minute = 640f, skippedNow = setOf("s-polity"))
        assertTrue(touch.hits.grey.contains("s-polity"))
        val r = touch.hits.hanging.first { it.first == "s-polity" }.second
        rule.onNodeWithTag("arc-touch").performTouchInput {
            down(r.center)
            repeat(12) { moveBy(Offset(0f, 30f), delayMillis = 40L) }
            repeat(3) { moveBy(Offset(0f, 0f), delayMillis = 60L) }
            up()
        }
        rule.mainClock.advanceTimeBy(50L)
        assertEquals(listOf("s-polity"), pulled)
    }
}
