package com.riziuzi.utho

import android.Manifest
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.riziuzi.utho.camera.DeskCheck
import com.riziuzi.utho.camera.DeskCheckService
import com.riziuzi.utho.data.Prefs
import com.riziuzi.utho.data.Store
import com.riziuzi.utho.ui.MainActivity
import com.riziuzi.utho.ui.endStudy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream

/**
 * Desk check on the emulator: start studying "on a stand" from the app, then run checks with the screen off
 * (as the alarm would) and see that the camera answers each time. Two "nobody" results in a row stop the timer;
 * "Resume now" brings it back with the time away not counted.
 */
@RunWith(AndroidJUnit4::class)
class DeskCheckTest {
    @get:Rule
    val permissions: GrantPermissionRule = if (Build.VERSION.SDK_INT >= 33) {
        GrantPermissionRule.grant(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS)
    } else {
        GrantPermissionRule.grant(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
    }

    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private val instr get() = InstrumentationRegistry.getInstrumentation()
    private val ctx get() = instr.targetContext
    private val store get() = Store.get(ctx)

    private fun tag(t: String) = rule.onNodeWithTag(t, useUnmergedTree = true)
    private fun shell(cmd: String) = instr.uiAutomation.executeShellCommand(cmd).close()

    private fun shot(name: String, waitMs: Long = 800) {
        rule.waitForIdle()
        Thread.sleep(waitMs)
        val bmp: Bitmap = instr.uiAutomation.takeScreenshot() ?: return
        val dir = File(ctx.getExternalFilesDir(null), "screens").apply { mkdirs() }
        FileOutputStream(File(dir, "$name.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Before fun setUp() {
        endStudy(ctx)
        store.clearAll()
        Prefs(ctx).apply {
            name = "Rishi"
            subjects = listOf("Polity", "Economy", "History")
            checkInOn = false
            deskCheckOn = true
            deskLogJson = "[]"
            setupDone = true
        }
        rule.activityRule.scenario.recreate()
        rule.waitForIdle()
    }

    @After fun tearDown() {
        endStudy(ctx)
        DeskCheck.stop(ctx)
        store.clearAll()
        Prefs(ctx).clearAll()
    }

    /** Runs one check the way the alarm does, with the screen off, and waits for its result. */
    private fun checkWithScreenOff(): DeskCheck.Entry? {
        val before = DeskCheck.log(ctx).size
        shell("input keyevent KEYCODE_SLEEP")
        Thread.sleep(800)
        ctx.startService(Intent(ctx, DeskCheckService::class.java).setAction(DeskCheck.ACTION_CHECK))
        val end = System.currentTimeMillis() + 30_000
        var e: DeskCheck.Entry? = null
        while (System.currentTimeMillis() < end) {
            Thread.sleep(500)
            val log = DeskCheck.log(ctx)
            if (log.size > before) {
                e = log.last()
                break
            }
        }
        shell("input keyevent KEYCODE_WAKEUP")
        Thread.sleep(600)
        shell("wm dismiss-keyguard")
        Thread.sleep(1200)
        return e
    }

    @Test
    fun standModeChecksWithTheScreenOff() {
        // You > Auto tracking with the desk check on
        tag("tab-you").performClick()
        tag("openTracking").performScrollTo().performClick()
        shot("desk-0-tracking")
        tag("track-desk").performScrollTo()
        shot("desk-0b-tracking-desk")
        instr.uiAutomation.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK)
        Thread.sleep(600)
        tag("tab-today").performClick()

        // Start: face down or on a stand
        tag("startStudy").performClick()
        shot("desk-1-start-place")
        tag("placeStand").performClick()
        tag("placeStart").performScrollTo().performClick()
        // First time: what the desk check does, before anything starts.
        shot("desk-1b-consent")
        tag("deskConsent-agree").performClick()
        assertTrue("agreed", Prefs(ctx).deskConsent)
        shot("desk-2-aim", 2500)
        tag("deskStart").performScrollTo().performClick()
        rule.waitForIdle()
        Thread.sleep(1500)
        // The test runs the checks itself; the service's own first check (in a minute) would get in the way.
        com.riziuzi.utho.alarm.AlarmScheduler.scheduleDesk(ctx, null)
        val s = store.activeSession()
        assertNotNull("study started", s)
        assertEquals("stand", s!!.source)
        assertEquals(s.id, Prefs(ctx).deskSessionId)
        shot("desk-3-study", 1500)

        // Two checks with the screen off. The emulator's camera shows no person, so both should say "nobody"
        // (or "too dark"); what matters most is that the camera answered.
        val first = checkWithScreenOff()
        val second = checkWithScreenOff()
        val dir = File(ctx.getExternalFilesDir(null), "screens").apply { mkdirs() }
        File(dir, "desk-check-results.txt").writeText(
            "first=$first\nsecond=$second\nsession=${store.sessions.firstOrNull { it.id == s.id }}\nprefs: away=${Prefs(ctx).deskAwaySince} misses=${Prefs(ctx).deskMisses}\n",
        )
        assertNotNull("the first check gave a result", first)
        assertTrue("the camera answered with the screen off: $first", first!!.result in setOf("yes", "no", "dark"))
        assertNotNull("the second check gave a result", second)
        assertTrue("the camera answered again: $second", second!!.result in setOf("yes", "no", "dark"))

        if (first.result == "no" && second.result == "no") {
            // Nobody twice: the timer stopped at the first miss.
            val ended = store.sessions.single { it.id == s.id }
            assertTrue("timer stopped", !ended.active)
            assertEquals(first.timeMs, ended.endMs)
            assertTrue("away", Prefs(ctx).deskAwaySince > 0)
            shot("desk-4-left-desk-notification", 300)
            // Resume now: the timer goes on; the time away isn't counted.
            ctx.startService(Intent(ctx, DeskCheckService::class.java).setAction(DeskCheck.ACTION_RESUME))
            Thread.sleep(1500)
            val back = store.sessions.single { it.id == s.id }
            assertTrue("timer on again", back.active)
            assertTrue("time away is a gap", back.gaps.any { it.reason == "away" })
        }

        tag("deskCard").performScrollTo()
        shot("desk-5-study-after-checks", 800)
        rule.onNodeWithText("Desk checks today", useUnmergedTree = true).performClick()
        shot("desk-6-log", 800)
    }
}
