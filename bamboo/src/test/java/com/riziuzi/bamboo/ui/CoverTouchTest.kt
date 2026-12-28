package com.riziuzi.bamboo.ui

import android.view.MotionEvent
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The nap screen lies over Home, which stays alive behind it. A tap on a free spot of the nap screen used to press
 * whatever Home had there (27 Dec: the test list opened during a nap). Boots Robolectric, so it runs on the PC, not on CI.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xhdpi")
class CoverTouchTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private var behind = 0
    private var onTop = 0

    private fun open(cover: Modifier) {
        rule.setContent {
            Box(Modifier.fillMaxSize().testTag("all")) {
                AndroidView(factory = { c -> View(c).apply { setOnTouchListener { _, e -> if (e.action == MotionEvent.ACTION_DOWN) behind++; true } } }, modifier = Modifier.fillMaxSize())
                Box(Modifier.fillMaxSize().then(cover).background(Color.Black)) { Box(Modifier.size(80.dp).testTag("button").clickable { onTop++ }) }
            }
        }
        rule.waitForIdle()
    }

    @Test
    fun withoutItTheFingerGoesThrough() {
        open(Modifier)
        rule.onNodeWithTag("all").performTouchInput { click(center) }
        rule.waitForIdle()
        assertTrue(behind > 0)
    }

    @Test
    fun aFreeSpotOfTheCoverKeepsTheFinger() {
        open(Modifier.keepsTouches())
        rule.onNodeWithTag("all").performTouchInput { click(center) }
        rule.waitForIdle()
        assertEquals(0, behind)
    }

    @Test
    fun theCoversOwnButtonsStillWork() {
        open(Modifier.keepsTouches())
        rule.onNodeWithTag("button").performTouchInput { click(center) }
        rule.waitForIdle()
        assertEquals(1, onTop)
        assertEquals(0, behind)
    }
}
