package com.riziuzi.bamboo.ui

import android.graphics.Bitmap
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Not a check: renders Test home on a phone-sized screen (idle, a practice block running, grown, the garden) to
 * PNGs. Runs only when PLANT_FRAMES names an output folder (see PlantFrames).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xhdpi")
class TestHomeFrames {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun shot(file: File) {
        val view = rule.activity.findViewById<View>(android.R.id.content)
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(android.graphics.Canvas(bmp))
        file.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** Taps the middle of a tagged node by hand (the plants' wind means the screen is never idle). */
    private fun tap(tag: String) {
        val b = rule.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val view = rule.activity.findViewById<View>(android.R.id.content)
        val x = b.center.x
        val y = b.center.y
        val t0 = SystemClock.uptimeMillis()
        view.dispatchTouchEvent(MotionEvent.obtain(t0, t0, MotionEvent.ACTION_DOWN, x, y, 0))
        rule.mainClock.advanceTimeBy(40L)
        view.dispatchTouchEvent(MotionEvent.obtain(t0, t0 + 40, MotionEvent.ACTION_UP, x, y, 0))
        rule.mainClock.advanceTimeBy(400L)
    }

    @Test
    fun renderTestHome() {
        val root = System.getenv("PLANT_FRAMES")?.let { File(it, "test-home").apply { mkdirs() } }
        assumeTrue(root != null)
        rule.mainClock.autoAdvance = false
        rule.setContent { TestHomeScreen(clock = { rule.mainClock.currentTime }) }
        rule.mainClock.advanceTimeBy(1500L)
        shot(File(root, "1-idle.png"))

        tap("test-length-15")
        tap("test-start")
        rule.mainClock.advanceTimeBy(6000L)
        shot(File(root, "2-running-40.png"))
        rule.mainClock.advanceTimeBy(5000L)
        shot(File(root, "3-running-75.png"))
        rule.mainClock.advanceTimeBy(7000L)
        shot(File(root, "4-grown.png"))

        tap("test-again")
        tap("test-species-all")
        rule.mainClock.advanceTimeBy(1500L)
        shot(File(root, "5-garden-idle.png"))
        tap("test-start")
        rule.mainClock.advanceTimeBy(8000L)
        shot(File(root, "6-garden-running.png"))
        rule.mainClock.advanceTimeBy(12000L)
        shot(File(root, "7-garden-grown.png"))
    }
}
