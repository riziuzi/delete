package com.riziuzi.bamboo.ui.home

import androidx.compose.ui.geometry.Offset
import androidx.activity.ComponentActivity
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

/** Round 13: the earth turns like a dial under the finger, any way it is turned, and the day turns with it. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xhdpi")
class EarthDialTouchTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val touch = ArcTouch()
    private var taps = 0
    private val skipped = ArrayList<String>()
    private val pulled = ArrayList<String>()

    private fun show(minute: Float = 600f) {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            HomeStage(
                minute, LanternDay.sample, false, 0f, 0f, PlantSpecies.of(0), 100f, onPlantTap = { taps++ },
                actions = ArcActions(
                    info = { null }, onMove = { _, _ -> null }, onPull = { pulled += it }, onSkip = { skipped += it }, onUndo = {}, onAdd = {}, onRed = { _, _ -> },
                ),
                touch = touch,
            )
        }
        rule.mainClock.advanceTimeBy(100L)
        // Robolectric lays out but doesn't draw on its own; the arc finds its lanterns while it draws.
        rule.runOnIdle {
            val view = rule.activity.findViewById<android.view.View>(android.R.id.content)
            val bmp = android.graphics.Bitmap.createBitmap(view.width, view.height, android.graphics.Bitmap.Config.ARGB_8888)
            view.draw(android.graphics.Canvas(bmp))
        }
    }

    @Test
    fun turningItClockwiseFromTheTopMovesTheDayOnAndTheEarthTurnsWithTheFinger() {
        show()
        rule.onNodeWithTag("plant-tap").performTouchInput {
            down(Offset(width * 0.5f, height * 0.05f))
            repeat(12) { moveBy(Offset(width * 0.03f, height * 0.004f)) }
        }
        rule.mainClock.advanceTimeBy(50L)
        val m = touch.scrub
        assertNotNull("the earth takes the drag", m)
        assertTrue("clockwise is later: $m", m!! > 600f + 30f)
        assertTrue(touch.dialing)
        // The earth turns as far as the day does: a whole turn is a whole day.
        assertEquals((m - 600f) / 1440f * 360f, touch.earthTurn(600f, 0f), 0.01f)
        rule.onNodeWithTag("plant-tap").performTouchInput { up() }
        rule.mainClock.advanceTimeBy(50L)
        assertNull(touch.scrub)
        assertEquals(m, touch.backFrom, 0.01f)
    }

    @Test
    fun straightDownOnItsRightSideTurnsItToo() {
        show()
        rule.onNodeWithTag("plant-tap").performTouchInput {
            down(Offset(width * 0.95f, height * 0.5f))
            repeat(10) { moveBy(Offset(0f, height * 0.03f)) }
        }
        rule.mainClock.advanceTimeBy(50L)
        assertTrue("down on the right is clockwise: ${touch.scrub}", (touch.scrub ?: 0f) > 630f)
        rule.onNodeWithTag("plant-tap").performTouchInput { up() }
    }

    @Test
    fun anticlockwiseTurnsTheDayBack() {
        show()
        rule.onNodeWithTag("plant-tap").performTouchInput {
            down(Offset(width * 0.5f, height * 0.05f))
            repeat(12) { moveBy(Offset(-width * 0.03f, height * 0.004f)) }
        }
        rule.mainClock.advanceTimeBy(50L)
        assertTrue("anticlockwise is earlier: ${touch.scrub}", (touch.scrub ?: 9999f) < 570f)
        rule.onNodeWithTag("plant-tap").performTouchInput { up() }
    }

    @Test
    fun aTapIsStillATap() {
        show()
        rule.onNodeWithTag("plant-tap").performTouchInput {
            down(center)
            up()
        }
        rule.mainClock.advanceTimeBy(50L)
        assertEquals(1, taps)
        assertNull(touch.scrub)
        assertEquals(0f, touch.earthTurn(600f, 0f), 0f)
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
}
