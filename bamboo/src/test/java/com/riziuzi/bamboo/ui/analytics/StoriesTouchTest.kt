package com.riziuzi.bamboo.ui.analytics

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.geometry.Offset
import com.riziuzi.bamboo.core.Analytics
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDateTime

/**
 * Round 16 (your note: tap Stories and the cards should open at once, no list in between): the button plays the reel;
 * with nothing done yet it starts on the day's story still to come, then the week's. Boots Robolectric, so it runs on
 * the PC, not on CI.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xhdpi")
class StoriesTouchTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val tue = LocalDateTime.of(2026, 12, 22, 19, 0)

    private fun open(input: Analytics.Input) {
        rule.setContent { AnalyticsContent(input, emptyMap(), menu = {}) }
        rule.waitForIdle()
        // The cards would play through while the tests' clock runs free: stop the clock first.
        rule.mainClock.autoAdvance = false
        rule.onNodeWithTag("stats-stories").performClick()
        rule.mainClock.advanceTimeBy(400L)
    }

    /** A tap before the stories are worked out in the background still plays them (the full test run lost it). */
    @Test
    fun theButtonPlaysTheCardsAtOnceTheWeekFirst() {
        open(sampleAnalytics(tue, days = 60))
        rule.onNodeWithTag("stats-story").assertExists()
        rule.onNodeWithTag("story-span").assertTextContains("Week, 14 – 20 Dec")
    }

    @Test
    fun withNothingYetOnePageSaysWhatToDo() {
        val fresh = sampleAnalytics(tue, days = 0)
        open(Analytics.Input(emptyList(), emptyList(), emptyList(), fresh.plan, fresh.zone, fresh.now))
        rule.onNodeWithText("No study recorded yet").assertExists()
        rule.onNodeWithTag("story-plan").assertExists()
        rule.onAllNodesWithTag("story-bar", useUnmergedTree = true).assertCountEquals(1)
    }

    /** Round 17 (your note): one line of bars for every card of every story, not one story's cards. */
    @Test
    fun theBarsAreEveryCardOfTheReel() {
        val input = sampleAnalytics(tue, days = 60)
        open(input)
        val reel = com.riziuzi.bamboo.core.Stories.reel(input)
        val total = reel.sumOf { it.cards.size }
        assertTrue("several stories, so the line is longer than the week's own cards", reel.size > 1 && total > reel.first().cards.size)
        rule.onAllNodesWithTag("story-bar", useUnmergedTree = true).assertCountEquals(total)
    }
}
