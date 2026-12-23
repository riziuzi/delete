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
 * shortens the time (a drag around the ring), never does. Boots Robolectric, so it runs on the PC, not on CI.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xhdpi")
class NightRingTouchTest {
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
}
