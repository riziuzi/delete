package com.riziuzi.bamboo.ui.analytics

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.riziuzi.bamboo.core.Analytics
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDateTime

/**
 * Round 15 (your note: every story behind one button at the top): the button opens the four stories; one that has
 * come plays; one still to come says when. Boots Robolectric, so it runs on the PC, not on CI.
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
        rule.onNodeWithTag("stats-stories").performClick()
        rule.waitUntil(5_000) { rule.onAllNodes(hasTestTag("stories-sheet")).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun theButtonOpensTheStoriesAndTheWeekPlays() {
        open(sampleAnalytics(tue, days = 60))
        rule.onNodeWithTag("story-week").assertTextContains("14 – 20 Dec", substring = true)
        rule.onNodeWithTag("story-day").assertExists()
        rule.onNodeWithTag("story-month").assertExists()
        // 2025 had nothing: the year's says when it comes.
        rule.onNodeWithTag("story-year-later").assertTextContains("1 Jan · in 10 days", substring = true)
        // The story would play through to its end while the tests' clock runs free: stop the clock first.
        rule.mainClock.autoAdvance = false
        rule.onNodeWithTag("story-week").performClick()
        rule.mainClock.advanceTimeBy(400L)
        rule.onNodeWithTag("stats-story").assertExists()
        rule.onNodeWithTag("story-span").assertTextContains("Your week · 14 – 20 Dec")
    }

    @Test
    fun withNothingYetEachSaysWhenItComes() {
        val fresh = sampleAnalytics(tue, days = 0)
        open(Analytics.Input(emptyList(), emptyList(), emptyList(), fresh.plan, fresh.zone, fresh.now))
        rule.onNodeWithTag("story-day-later").assertTextContains("tonight", substring = true)
        rule.onNodeWithTag("story-week-later").assertTextContains("Sun 6 pm · in 5 days", substring = true)
        rule.onNodeWithTag("story-month-later").assertTextContains("1 Jan · in 10 days", substring = true)
        rule.onNodeWithTag("story-year-later").assertExists()
    }
}
