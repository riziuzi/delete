package com.riziuzi.bamboo.ui

import android.Manifest
import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.view.View
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.click
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.riziuzi.bamboo.desk.CheckPhoto
import com.riziuzi.bamboo.phone.AskFirst
import com.riziuzi.bamboo.phone.What
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** R-03 on the real page: what will be read stands on the screen, and only "Agree" leads to Android's question. With ASK_FRAMES it saves pictures. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class AskFirstTest {
    @get:Rule val rule = createEmptyComposeRule()
    private val app = ApplicationProvider.getApplicationContext<Application>()

    private fun open(what: What, then: (AskFirstActivity) -> Unit = {}): ActivityScenario<AskFirstActivity> {
        val s = ActivityScenario.launch<AskFirstActivity>(Intent(app, AskFirstActivity::class.java).putExtra(AskFirst.WHAT, what.name))
        s.onActivity(then)
        return s
    }

    private fun shot(a: AskFirstActivity, name: String) {
        val dir = System.getenv("ASK_FRAMES")?.let(::File)?.also { it.mkdirs() } ?: return
        val v = a.findViewById<View>(android.R.id.content)
        val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).also { v.draw(android.graphics.Canvas(it)) }
        File(dir, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** What Android was asked after "Agree": the question on the screen, null when there was none. */
    private fun asked(what: What): List<String>? {
        var q: List<String>? = null
        open(what).use { s ->
            s.onActivity { a -> assertNull("${what.name}: Android asked before the page", shadowOf(a).lastRequestedPermission); shot(a, what.name.lowercase()) }
            rule.onNode(hasText(what.title)).assertIsDisplayed()
            AskFirst.text(app, what).forEach { assertTrue("${what.name}: $it", rule.onAllNodes(hasText(it)).fetchSemanticsNodes().isNotEmpty()) }
            rule.onNode(hasTestTag("ask-yes")).assertIsDisplayed()
            rule.onNode(hasTestTag("ask-no")).assertIsDisplayed()
            rule.onNode(hasTestTag("ask-yes")).performClick()
            s.onActivity { a -> q = shadowOf(a).lastRequestedPermission?.requestedPermissions?.toList() }
        }
        return q
    }

    /** R-02: what is missing without the permission can be read on the page itself, also on a small phone with large text. */
    private fun missing() = What.entries.forEach { w ->
        open(w).use { s ->
            rule.onNode(hasText(w.later)).assertIsDisplayed(); val r = rule.onNode(hasText(w.later)).getUnclippedBoundsInRoot(); val all = rule.onRoot().getUnclippedBoundsInRoot()
            assertTrue("${w.name}: cut off: $r in $all", r.top >= all.top && r.bottom <= all.bottom && r.left >= all.left && r.right <= all.right && r.height >= 17.dp)
            assertTrue("${w.name}: it lies on a button", r.top >= rule.onNode(hasTestTag("ask-no")).getUnclippedBoundsInRoot().bottom || r.bottom <= rule.onNode(hasTestTag("ask-yes")).getUnclippedBoundsInRoot().top)
            s.onActivity { shot(it, "later-" + w.name.lowercase()) }
        }
    }
    @Test fun whatIsMissingCanBeRead() = missing()
    @Config(sdk = [34], qualifiers = "w320dp-h568dp-xhdpi", fontScale = 1.3f) @Test fun whatIsMissingCanBeReadOnASmallPhone() = missing()

    @Test fun theExplanationComesBeforeEveryQuestion() {
        assertEquals(listOf(Manifest.permission.RECORD_AUDIO), asked(What.MIC))
        assertEquals(listOf(Manifest.permission.CAMERA), asked(What.CAMERA))
        assertEquals(listOf(Manifest.permission.ACTIVITY_RECOGNITION), asked(What.STEPS))
        assertEquals(listOf(Manifest.permission.ACCESS_COARSE_LOCATION), asked(What.PLACE))
        assertEquals(listOf(Manifest.permission.POST_NOTIFICATIONS), asked(What.NOTIFICATIONS))
    }

    /** These lie in the phone's settings: Bamboo's page first, and the way there only after "Agree". */
    @Test fun theWayIntoThePhonesSettingsBeginsWithThePage() {
        for (w in listOf(What.USAGE, What.POP_UP, What.DND)) {
            open(w).use { s ->
                s.onActivity { shot(it, w.name.lowercase()) }
                rule.waitForIdle()
                // The page itself was opened by this test.
                generateSequence { shadowOf(app).nextStartedActivity }.forEach { assertEquals("${w.name}: opened at once", AskFirstActivity::class.java.name, it.component?.className) }
                rule.onNode(hasTestTag("ask-yes")).performClick()
            }
            assertTrue("${w.name}: Agree led nowhere", shadowOf(app).nextStartedActivity != null)
        }
    }

    @Test fun notNowAsksNothingAndSwitchesNothingOn() {
        open(What.PHOTO).use { s ->
            rule.onNode(hasTestTag("ask-no")).performClick()
            s.onActivity { a -> assertNull(shadowOf(a).lastRequestedPermission) }
        }
        assertFalse(AskFirst.agreed(app, What.PHOTO)); assertFalse(CheckPhoto.on(app)); assertEquals(What.PHOTO, AskFirst.refused)
    }

    /** O-13 on the real page: a no to the microphone in the first screens is kept, so a check-in with nothing typed is no answer and earns nothing. */
    @Test fun aNoToTheMicrophoneMeansTyping() {
        assertFalse(typesOnly(app))
        ActivityScenario.launch<CheckInActivity>(CheckInActivity.test(app).putExtra(CheckInActivity.EXTRA_FIRST, true)).use {
            rule.waitUntil(10_000) { rule.onAllNodes(hasTestTag("ask-MIC")).fetchSemanticsNodes().isNotEmpty() }
            assertFalse(typesOnly(app))
            rule.onNode(hasTestTag("ask-no")).performClick()
            rule.waitForIdle()
            assertTrue("the no is not kept", typesOnly(app))
        }
    }

    /** O-26: the alarm's page explains the camera on a light page, and the clock at the top is dark there. Before and after it the signs are light. */
    @Test fun theClockCanBeReadWhereTheAlarmExplainsTheCamera() {
        Motion.forced = false
        app.getSharedPreferences("ui", 0).edit().putString("look", "DAY").apply()
        rule.mainClock.autoAdvance = false
        try {
            ActivityScenario.launch<PushupGateActivity>(PushupGateActivity.test(app)).use { s ->
                val dark = { var d = false; s.onActivity { a -> d = androidx.core.view.WindowCompat.getInsetsController(a.window, a.window.decorView).isAppearanceLightStatusBars }; d }
                fun has(tag: String) = rule.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty()
                fun until(what: String, yes: () -> Boolean) { repeat(300) { if (yes()) return; rule.mainClock.advanceTimeBy(50L); shadowOf(android.os.Looper.getMainLooper()).idle() }; throw AssertionError("never: $what") }
                until("the sun") { has("alarm-sun") }
                // The sun hops: it is drawn once, so that it knows where it is, and then touched from the water upwards.
                fun draw() = s.onActivity { a -> val v = a.window.decorView; v.draw(android.graphics.Canvas(android.graphics.Bitmap.createBitmap(v.width, v.height, android.graphics.Bitmap.Config.ARGB_8888))) }
                for (y in 18 downTo 4) if (!has("ask-CAMERA")) { draw(); rule.onNode(hasTestTag("alarm-sun")).performTouchInput { click(androidx.compose.ui.geometry.Offset(centerX, height * y / 20f)) }; rule.mainClock.advanceTimeBy(50L) }
                until("the explanation") { has("ask-CAMERA") }
                // Behind the page the sun goes, and the camera's dark page takes its place.
                until("the sun gone") { !has("alarm-sun") }
                rule.mainClock.advanceTimeBy(500L)
                assertTrue("white signs on a light page", dark())
                rule.onNode(hasTestTag("ask-no")).performClick()
                rule.mainClock.advanceTimeBy(1_000L)
                assertFalse("dark signs on a dark page", dark())
            }
        } finally { Motion.forced = null; app.getSharedPreferences("ui", 0).edit().remove("look").apply(); shadowOf(android.os.Looper.getMainLooper()).idle() }
    }

    /** D-10 on the real page: the camera was allowed earlier for the push-ups. That alone is no yes to the photo. */
    @Test fun theCameraOfThePushUpsIsNoYesToThePhoto() {
        shadowOf(app).grantPermissions(Manifest.permission.CAMERA)
        assertFalse(CheckPhoto.on(app))
        open(What.PHOTO).use { rule.onNode(hasTestTag("ask-yes")).performClick() }
        assertTrue(CheckPhoto.on(app))
    }
}
