package com.riziuzi.bamboo.ui

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Today (round 15, your close: the calendar day, settled in a sheet): the sheet holds the first half hour to settle,
 * ✓ or ✕ sends it on and the next comes in, a striped half hour on the day brings its own up, and once all are
 * settled the sheet goes. Boots Robolectric, so it runs on the PC, not on CI.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xhdpi")
class TodayTouchTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val answers = ArrayList<Pair<String, Boolean>>()

    private fun show() {
        rule.setContent {
            CompositionLocalProvider(LocalSamplePhotos provides true) {
                TodayContent(sampleToday(), onAnswer = { k, y -> answers += k to y }, menu = {})
            }
        }
        rule.waitForIdle()
    }

    @Test
    fun theSheetSettlesOneThenTheNext() {
        show()
        rule.onNodeWithTag("today-sheet-count").assertTextEquals("1 of 2 to settle")
        rule.onNodeWithTag("today-yes").performClick()
        rule.waitForIdle()
        assertEquals(listOf("p#2" to true), answers)
        rule.onNodeWithTag("today-sheet-count").assertTextEquals("1 of 1 to settle")
        rule.onNodeWithTag("today-no").performClick()
        rule.waitForIdle()
        assertEquals(listOf("p#2" to true, "m#1" to false), answers)
        rule.mainClock.advanceTimeBy(600L)
        rule.onNodeWithTag("today-sheet").assertDoesNotExist()
        rule.onNodeWithTag("today-gaps").assertDoesNotExist()
    }

    @Test
    fun aStripedHalfHourOnTheDayBringsItsOwnUp() {
        show()
        rule.onNodeWithTag("today-half-m#1").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("today-sheet-count").assertTextEquals("2 of 2 to settle")
        rule.onNodeWithTag("today-yes").performClick()
        rule.waitForIdle()
        assertEquals(listOf("m#1" to true), answers)
        rule.onNodeWithTag("today-sheet-count").assertTextEquals("1 of 1 to settle")
    }
}
