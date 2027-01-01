package com.riziuzi.bamboo.ui

import android.Manifest
import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.view.View
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.performClick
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

    /** D-10 on the real page: the camera was allowed earlier for the push-ups. That alone is no yes to the photo. */
    @Test fun theCameraOfThePushUpsIsNoYesToThePhoto() {
        shadowOf(app).grantPermissions(Manifest.permission.CAMERA)
        assertFalse(CheckPhoto.on(app))
        open(What.PHOTO).use { rule.onNode(hasTestTag("ask-yes")).performClick() }
        assertTrue(CheckPhoto.on(app))
    }
}
