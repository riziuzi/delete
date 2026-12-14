package com.riziuzi.bamboo.ui.lanterns

import android.graphics.Bitmap
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue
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
 * Not a check: films Lantern sky on a phone-sized screen to PNGs (stills through the day, a lantern lighting, a
 * lantern untying and rising, and the whole day played in a minute). Runs only when PLANT_FRAMES names a folder.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xhdpi")
class LanternFrames {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private var base by mutableLongStateOf(0L)
    private var mark = 0L
    private var scene by mutableIntStateOf(0)

    private fun shot(file: File) {
        val view = rule.activity.findViewById<View>(android.R.id.content)
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(android.graphics.Canvas(bmp))
        file.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun tap(tag: String) {
        val b = rule.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val view = rule.activity.findViewById<View>(android.R.id.content)
        val t0 = SystemClock.uptimeMillis()
        view.dispatchTouchEvent(MotionEvent.obtain(t0, t0, MotionEvent.ACTION_DOWN, b.center.x, b.center.y, 0))
        rule.mainClock.advanceTimeBy(40L)
        view.dispatchTouchEvent(MotionEvent.obtain(t0, t0 + 40, MotionEvent.ACTION_UP, b.center.x, b.center.y, 0))
        rule.mainClock.advanceTimeBy(60L)
    }

    /** A fresh scene (nothing remembered, so nothing is mid-release) with the clock at [minute] (fractional). */
    private fun at(minute: Double) {
        base = todayAt(0) + (minute * 60_000).toLong()
        mark = rule.mainClock.currentTime
        scene++
    }

    @Test
    fun renderLanterns() {
        val root = System.getenv("PLANT_FRAMES")?.let { File(it, "lanterns").apply { mkdirs() } }
        assumeTrue(root != null)
        rule.mainClock.autoAdvance = false
        at(390.0)
        rule.setContent {
            key(scene) { LanternSky(LanternDay.sample, clock = { base + rule.mainClock.currentTime - mark }) }
        }

        for ((name, minute) in listOf(
            "1-dawn" to 390.0, "2-morning" to 520.0, "3-late-morning" to 680.0, "4-after-polity" to 770.0,
            "5-afternoon" to 935.0, "6-golden" to 1090.0, "7-dusk" to 1215.0, "8-night" to 1360.0,
        )) {
            at(minute)
            rule.mainClock.advanceTimeBy(2500L)
            shot(File(root, "still-$name.png"))
        }

        // Polity ends at 12:30: it flares, unties and rises into the sky.
        val rel = File(root, "release").apply { mkdirs() }
        at(749.0 + 52.0 / 60.0)
        rule.mainClock.advanceTimeBy(7000L)
        for (i in 0 until 110) {
            rule.mainClock.advanceTimeBy(100L)
            shot(File(rel, "r%03d.png".format(i)))
        }

        // The nap's lotus lantern lights at 2 pm.
        val lig = File(root, "ignite").apply { mkdirs() }
        at(839.0 + 57.0 / 60.0)
        rule.mainClock.advanceTimeBy(2600L)
        for (i in 0 until 30) {
            rule.mainClock.advanceTimeBy(80L)
            shot(File(lig, "i%03d.png".format(i)))
        }

        // The whole day, 6 am to midnight, in a minute.
        val day = File(root, "day").apply { mkdirs() }
        at(360.0)
        rule.mainClock.advanceTimeBy(1200L)
        tap("lantern-play")
        for (i in 0 until 124) {
            rule.mainClock.advanceTimeBy(500L)
            shot(File(day, "d%03d.png".format(i)))
        }
    }
}
