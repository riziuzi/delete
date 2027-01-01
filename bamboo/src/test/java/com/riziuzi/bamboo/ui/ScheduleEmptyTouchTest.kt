package com.riziuzi.bamboo.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Round 15 (your close of Schedule look 1): with nothing planned the Schedule shows three windows into the day, and a
 * tap on one adds a block at its hour. Boots Robolectric, so it runs on the PC, not on CI.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xhdpi")
class ScheduleEmptyTouchTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    /** Nothing of a database that an earlier test left behind. */
    @org.junit.Before fun fresh() = com.riziuzi.bamboo.data.BambooDb.forgetAll(close = false)

    private fun open() {
        rule.setContent { BambooTheme { ScheduleScreen() } }
        rule.waitUntil(5_000) { rule.onAllNodes(hasTestTag("schedule-window-0")).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun nothingPlannedShowsThreeWindows() {
        open()
        rule.onNodeWithTag("schedule-empty").assertExists()
        (0..2).forEach { rule.onNodeWithTag("schedule-window-$it").assertExists() }
    }

    @Test
    fun aTapOnTheNightWindowAddsABlockAtTenThirty() {
        open()
        rule.onNodeWithTag("schedule-window-2").performClick()
        rule.waitUntil(5_000) { rule.onAllNodes(hasTestTag("plan-sheet")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("plan-start").assertTextContains("10:30", substring = true)
    }

    @Test
    fun aTapOnTheMorningWindowAddsABlockAtSeven() {
        open()
        rule.onNodeWithTag("schedule-window-0").performClick()
        rule.waitUntil(5_000) { rule.onAllNodes(hasTestTag("plan-sheet")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("plan-start").assertTextContains("7:00", substring = true)
    }
}
