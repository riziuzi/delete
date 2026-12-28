package com.riziuzi.bamboo.sleep

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The page of a running sleep: everything the old one could do is still there. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xhdpi")
class AsleepScreenTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private var ended = 0
    private var later = 0
    private var gate = 0
    private var short = 0L

    private fun open(n: Night) {
        rule.setContent { AsleepScreen(n, { ended++ }, { later++ }, { gate++ }, { short = it }) }
        rule.waitForIdle()
    }

    private val night = Night(NightPart.ASLEEP, false, 307 * 60_000L, .16f, "5 am", 10, 3, true)

    @Test fun itShowsTheTimeTheAlarmThePushupsAndThePickups() {
        open(night)
        listOf("5 h 7 min", "Alarm", "5 am", "Push-ups", "10", "Phone pick-ups", "3", "Later alarm", "Hold to end").forEach { rule.onNodeWithText(it).assertIsDisplayed() }
        rule.onNodeWithTag("wake-later").performClick()
        assertEquals(1, later)
    }

    @Test fun onlyHoldingEndsTheSleep() {
        open(night)
        rule.onNodeWithTag("hold-end").performTouchInput { click(center) }
        rule.waitForIdle()
        assertEquals(0, ended)
        rule.onNodeWithTag("hold-end").performTouchInput { down(center); advanceEventTime(1_300); up() }
        rule.waitForIdle()
        assertEquals(1, ended)
    }

    @Test fun aSlideOnTheNumberMakesTheTimeShorter() {
        open(night)
        rule.onNodeWithTag("sleep-wake-at").performTouchInput { swipeLeft(durationMillis = 600) }
        rule.waitForIdle()
        assertTrue("$short", short in 1 until night.leftMs)
        assertEquals(0, ended)
    }

    @Test fun theAlarmLeadsToThePushups() {
        open(night.copy(part = NightPart.RINGS, passed = 1f, later = false))
        rule.onNodeWithTag("open-gate").performClick()
        assertEquals(1, gate)
        rule.onNodeWithTag("hold-end").assertDoesNotExist()
    }

    @Test fun theTimeIsWrittenOut() {
        fun said(ms: Long, s: Boolean = false) = parts(ms, s).joinToString(" ") { "${it.first} ${it.second}" }
        assertEquals("5 h 7 min", said(307 * 60_000L)); assertEquals("5 h", said(300 * 60_000L)); assertEquals("42 min", said(42 * 60_000L))
        assertEquals("35 s", said(35_000L)); assertEquals("4 min 12 s", said(252_000L, true)); assertEquals("5 min", said(300_000L, true))
    }
}
