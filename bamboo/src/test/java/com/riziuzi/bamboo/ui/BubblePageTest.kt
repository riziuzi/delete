package com.riziuzi.bamboo.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.performTouchInput
import androidx.core.view.WindowCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.riziuzi.bamboo.data.BambooDb
import com.riziuzi.bamboo.web.Choices
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** A-65 on the real page of the alarm, with the bubble game on. With ASK_FRAMES it saves pictures. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi")
class BubblePageTest {
    @get:Rule val rule = createEmptyComposeRule()
    private val app = ApplicationProvider.getApplicationContext<Application>()

    @Before fun game() { BambooDb.forgetAll(close = false); Motion.forced = false; app.getSharedPreferences("ui", 0).edit().putString("look", "DAY").apply(); Choices.set(app, "game", true); rule.mainClock.autoAdvance = false }
    @After fun usual() { Motion.forced = null; app.getSharedPreferences("ui", 0).edit().remove("look").apply(); Choices.set(app, "game", false); shadowOf(Looper.getMainLooper()).idle()
        // The page reads the real database in the background. Left open, those reads end in the middle of the next test.
        Thread.sleep(400); shadowOf(Looper.getMainLooper()).idle(); BambooDb.forgetAll()
    }

    private fun has(tag: String) = rule.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty()
    private fun go(ms: Long) { rule.mainClock.advanceTimeBy(ms); shadowOf(Looper.getMainLooper()).idle() }

    private fun shot(s: ActivityScenario<PushupGateActivity>, name: String) {
        val dir = System.getenv("ASK_FRAMES")?.let(::File)?.also { it.mkdirs() } ?: return
        s.onActivity { a -> val v = a.window.decorView; val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); v.draw(Canvas(b)); File(dir, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
    }

    /** O-26: the clock can be read on every page of the alarm, by day and by night. */
    @Test fun theSignsFitEveryPage() {
        fun row(night: Boolean) = listOf(
            darkSigns(night, asks = true, bubbles = false, bubblesLight = false, told = false, camera = true),
            darkSigns(night, asks = false, bubbles = true, bubblesLight = false, told = false, camera = false),
            darkSigns(night, asks = false, bubbles = true, bubblesLight = true, told = false, camera = false),
            darkSigns(night, asks = false, bubbles = false, bubblesLight = false, told = true, camera = true),
            darkSigns(night, asks = false, bubbles = false, bubblesLight = false, told = false, camera = true),
            darkSigns(night, asks = false, bubbles = false, bubblesLight = false, told = false, camera = false),
        )
        // An explanation, the bubbles before and after, what was read, the camera, the morning sky.
        org.junit.Assert.assertEquals(listOf(true, false, true, true, false, true), row(night = false))
        org.junit.Assert.assertEquals(listOf(false, false, true, false, false, false), row(night = true))
    }

    /** Silent after the bubbles, and nobody goes on to the push-ups: the alarm rings again, so the page shows the bubbles again, never "The alarm is silent." */
    @Test fun whenItRingsAgainTheBubblesAreBack() {
        ActivityScenario.launch<PushupGateActivity>(PushupGateActivity.test(app)).use { s ->
            val dark = { var d = false; s.onActivity { a -> d = WindowCompat.getInsetsController(a.window, a.window.decorView).isAppearanceLightStatusBars }; d }
            repeat(40) { if (!has("bubble-game")) go(50) }
            go(1_000)
            shot(s, "bubbles")
            assertFalse("dark signs over the dark sky", dark())
            // Every bubble, wherever it is: the finger goes over the whole middle of the page.
            for (round in 0 until 15) for (y in 25..62 step 4) for (x in 10..90 step 10) if (!has("bubble-next")) {
                rule.onNode(hasTestTag("bubble-game")).performTouchInput { click(Offset(width * x / 100f, height * y / 86f)) }
                go(20)
            }
            assertTrue("not silent", has("bubble-next"))
            go(1_500)
            shot(s, "silent")
            assertTrue("light signs over the light sky", dark())
            Thread.sleep(2_200)
            go(1_200)
            assertFalse("still says that the alarm is silent", has("bubble-next"))
            assertTrue(has("bubble-game"))
            shot(s, "again")
            assertFalse("dark signs over the dark sky", dark())
        }
    }
}
