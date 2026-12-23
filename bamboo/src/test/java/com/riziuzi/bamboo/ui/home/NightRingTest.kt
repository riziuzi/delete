package com.riziuzi.bamboo.ui.home

import androidx.activity.ComponentActivity
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Round 16's night ring, built for APK 72: holding the middle for 1.2 s ends the sleep; a tap, or the slide that
 * shortens the time (a drag around the ring), never does. Boots Robolectric, so it runs on the PC.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xhdpi")
class NightRingTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private var ended = 0
    private var dragged = 0f

    private fun open() {
        rule.setContent {
            // The sleep screen puts the ring inside a sideways drag (the slide that shortens the time).
            Box(Modifier.pointerInput(Unit) { detectHorizontalDragGestures { change, d -> change.consume(); dragged += d } }) {
                NightRing(0.45f, 4 * 3_600_000L, "6:30 am", onEnd = { ended++ })
            }
        }
        rule.waitForIdle()
    }

    @Test
    fun holdingTheMiddleEndsTheSleep() {
        open()
        rule.onNodeWithTag("hold-end").performTouchInput { down(center); advanceEventTime(1_300); up() }
        rule.waitForIdle()
        assertEquals(1, ended)
    }

    @Test
    fun aTapDoesNothing() {
        open()
        rule.onNodeWithTag("hold-end").performTouchInput { click(center) }
        rule.waitForIdle()
        assertEquals(0, ended)
    }

    @Test
    fun aSlideShortensButNeverEnds() {
        open()
        rule.onNodeWithTag("hold-end").performTouchInput { swipeLeft(durationMillis = 1_600) }
        rule.waitForIdle()
        assertEquals(0, ended)
        assert(dragged < 0f) { "the drag around the ring got the slide" }
    }

    @Test
    fun theTimeLeftReadsAsHoursAndMinutesThenSeconds() {
        assertEquals("4:20", ringLeft((4 * 60 + 20) * 60_000L))
        assertEquals("0:30", ringLeft(30 * 60_000L))
        assertEquals("1:00", ringLeft(59 * 60_000L + 30_000L))
        assertEquals("45 s", ringLeft(45_000L))
        assertEquals(0.5f, ringPassed(0L, 8 * 3_600_000L, 4 * 3_600_000L), 1e-4f)
        assertEquals(1f, ringPassed(0L, 1000L, -5L), 0f)
    }
}
