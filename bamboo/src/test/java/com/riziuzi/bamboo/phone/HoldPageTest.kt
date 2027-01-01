package com.riziuzi.bamboo.phone

import android.graphics.Bitmap
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import com.riziuzi.bamboo.ui.BambooTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** The page over a blocked app, with a real finger on its slider. With HOLD_FRAMES it saves pictures. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class HoldPageTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun shot(name: String) {
        val dir = System.getenv("HOLD_FRAMES")?.let(::File)?.also { it.mkdirs() } ?: return
        val v = rule.activity.findViewById<View>(android.R.id.content)
        val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).also { v.draw(android.graphics.Canvas(it)) }
        File(dir, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun show(w: HoldWhat): List<String> {
        val taps = mutableListOf<String>()
        rule.mainClock.autoAdvance = false
        rule.setContent { BambooTheme { HoldScreen(w, "Instagram", null, onBack = { taps += "back" }) { taps += "five" } } }
        rule.mainClock.advanceTimeBy(300)
        return taps
    }

    @org.junit.After fun day() { com.riziuzi.bamboo.ui.AppLook.night = false }

    private fun there(s: String) = rule.onAllNodes(hasText(s)).fetchSemanticsNodes().isNotEmpty()

    /** The finger goes too far to the right, comes back a little and stays: ten seconds later the choice is there. */
    @Test fun aFingerThatSlipsALittleKeepsItsTime() {
        show(HoldWhat("Maths", "25 min", "left", 0, 62f, true, 240, false))
        shot("day-1-rest")
        val k = rule.onNodeWithTag("hold-knob")
        k.performTouchInput { down(center); repeat(12) { moveBy(Offset(60f, 0f)) } }
        rule.mainClock.advanceTimeBy(5_000)
        shot("day-2-held")
        assertTrue(there("breathe in") || there("breathe out"))
        k.performTouchInput { repeat(3) { moveBy(Offset(-40f, 3f)) } }
        rule.mainClock.advanceTimeBy(2_000)
        assertTrue("the time began again", there("3") || there("4"))
        // The seconds stand over the plant, not under the thumb, and the knob is at the right edge.
        assertTrue(rule.onNodeWithTag("hold-left").getBoundsInRoot().bottom < k.getBoundsInRoot().top)
        rule.mainClock.advanceTimeBy(3_600)
        rule.onRoot().performTouchInput { up() }
        rule.mainClock.advanceTimeBy(1_600)
        rule.onNodeWithText("Open Instagram?").assertIsDisplayed()
        rule.onNodeWithText("All blocked apps open for 5 minutes.").assertIsDisplayed()
        shot("day-3-choice")
    }

    @Test fun whoLetsGoOrGoesFarBackBeginsAgain() {
        val r = HoldRule()
        r.drag(.9f); r.hold(3f); assertEquals("not at the edge yet", 0f, r.held)
        r.drag(.5f); r.hold(6f); r.drag(-.3f); assertEquals(1f, r.at); assertEquals(6f, r.held)
        r.drag(-.5f); assertEquals(0f, r.held); assertTrue(r.at < 1f)
        r.drag(.5f); r.hold(9.9f); assertFalse(r.done); assertEquals(1, r.left); r.letGo(); assertEquals(0f, r.at); assertEquals(10, r.left)
        r.drag(1f); r.hold(12f); assertTrue(r.done); r.letGo(); assertEquals("the choice stays", 1f, r.at)
        val near = HoldRule(); near.drag(1f); near.hold(6f); near.drag(-.2f); assertEquals("a small slip right at the edge", 6f, near.held); assertEquals(1f, near.at)
    }

    /** B-31: the finger holds, and something else happens. The app stays closed, and the 10 seconds begin again. */
    @Test fun whateverComesWhileTheButtonIsHeldItBeginsAgain() {
        val taps = show(HoldWhat("Maths", "25 min", "left", 0, 62f, true, 240, false))
        val k = rule.onNodeWithTag("hold-knob")
        fun gone(how: String) {
            rule.mainClock.advanceTimeBy(1_500); assertTrue("$how: it still counts", there("10")); assertFalse("$how: open", there("Open Instagram?"))
            // Held once more it takes the whole ten seconds.
            rule.onNodeWithTag("hold-knob").performTouchInput { down(center); repeat(12) { moveBy(Offset(60f, 0f)) } }; rule.mainClock.advanceTimeBy(8_500); assertFalse("$how: less than ten seconds", there("Open Instagram?")); rule.onRoot().performTouchInput { up() }; rule.mainClock.advanceTimeBy(1_500)
        }
        // Android takes the finger away: the quick panel, a call over the page, the gesture of Home or Back.
        k.performTouchInput { down(center); repeat(12) { moveBy(Offset(60f, 0f)) } }; rule.mainClock.advanceTimeBy(8_000); rule.onRoot().performTouchInput { cancel() }; gone("taken away")
        // A second finger comes, then the first one goes: nobody holds on with changing fingers.
        k.performTouchInput { down(1, center); repeat(12) { moveBy(1, Offset(60f, 0f)) } }; rule.mainClock.advanceTimeBy(8_000)
        rule.onRoot().performTouchInput { down(2, center) }; rule.mainClock.advanceTimeBy(100); rule.onRoot().performTouchInput { up(1) }; rule.mainClock.advanceTimeBy(4_000); assertFalse("with a second finger it opened", there("Open Instagram?")); rule.onRoot().performTouchInput { up(2) }; gone("a second finger")
        assertEquals(emptyList<String>(), taps)
    }

    /** B-31: the screen goes off, Home, or a call in front: the page is over, and the next look at the app begins anew. */
    @Test fun whenThePageIsLeftItIsOver() {
        val app = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>()
        for (how in listOf("left", "back")) androidx.test.core.app.ActivityScenario.launch<HoldActivity>(HoldActivity.test(app)).use { s ->
            var a: HoldActivity? = null; s.onActivity { a = it }
            if (how == "left") s.moveToState(androidx.lifecycle.Lifecycle.State.CREATED) else { rule.mainClock.advanceTimeBy(300); s.onActivity { it.onBackPressedDispatcher.onBackPressed() } }
            assertTrue("$how: the page waits behind", a!!.isFinishing); assertTrue(how, !HoldActivity.shown || how == "back")
        }
    }

    @Test fun theNight() {
        com.riziuzi.bamboo.ui.AppLook.night = true
        show(HoldWhat("sleep", "6:30 am", "Alarm", 2, 100f, false, 240, true))
        shot("night-1-rest")
        rule.onNodeWithTag("hold-knob").performTouchInput { down(center); repeat(12) { moveBy(Offset(60f, 0f)) } }
        rule.mainClock.advanceTimeBy(4_000); shot("night-2-held")
        assertTrue(there("Is it worth your morning?"))
        rule.mainClock.advanceTimeBy(8_000); shot("night-3-choice")
        rule.onNodeWithText("Back to sleep").assertExists()
    }
}
