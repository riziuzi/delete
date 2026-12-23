package com.riziuzi.bamboo.ui.analytics

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import com.riziuzi.bamboo.ui.LocalSamplePhotos
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The photo calendar (round 15): the camera on The month shows the photos, a day opens its photos on the half hours,
 * a photo comes up big and swipes to the next, and ✕ only closes. Boots Robolectric, so it runs on the PC, not on CI.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xhdpi")
class PhotoCalendarTouchTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val input = sampleAnalytics()
    private val photos = samplePhotos(input)

    private fun show(startPhotos: Boolean = false) {
        rule.setContent {
            CompositionLocalProvider(LocalSamplePhotos provides true) {
                AnalyticsContent(input, sampleColors, menu = {}, startTab = 2, photos = photos, startPhotos = startPhotos)
            }
        }
        rule.waitForIdle()
    }

    @Test
    fun theCameraShowsTheMonthsPhotos() {
        show()
        val count = photos.filterKeys { it.monthValue == 12 && it.year == 2026 }.values.sumOf { it.size }
        rule.onNodeWithText("$count photos this month").assertDoesNotExist()
        rule.onNodeWithTag("month-photos").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("$count photos this month").assertExists()
    }

    @Test
    fun aDayOpensItsPhotosThenOneComesUpBigAndSwipes() {
        show(startPhotos = true)
        val day = java.time.LocalDate.of(2026, 12, 21)
        val n = photos.getValue(day).size
        rule.onNodeWithTag("cal-21").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("$n photos on the half hours").assertIsDisplayed()
        assertEquals(n, rule.onAllNodesWithTag("day-photo").fetchSemanticsNodes().size)
        rule.onAllNodesWithTag("day-photo")[0].performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("photo-viewer-count").assertTextEquals("1 / $n")
        rule.onNodeWithTag("photo-viewer").performTouchInput { swipeLeft() }
        rule.waitForIdle()
        rule.onNodeWithTag("photo-viewer-count").assertTextEquals("2 / $n")
        rule.onNodeWithTag("photo-viewer-close").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("photo-viewer").assertDoesNotExist()
        // Still on the day's photos; nothing was deleted.
        assertEquals(n, rule.onAllNodesWithTag("day-photo").fetchSemanticsNodes().size)
    }

    @Test
    fun photosOffADayStillGoesToTheDayTab() {
        show()
        rule.onNodeWithTag("cal-21").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("stats-strip").assertExists()
        rule.onNodeWithTag("day-photos").assertDoesNotExist()
    }
}
