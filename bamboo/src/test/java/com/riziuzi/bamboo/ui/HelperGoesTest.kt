package com.riziuzi.bamboo.ui

import android.content.Intent
import android.os.Looper
import androidx.activity.ComponentActivity
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import java.time.Duration

/** O-25: the small window over the phone's settings goes with them. Left without the switch, it never lies over Bamboo or the home screen. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HelperGoesTest {
    private val page: ActivityController<ComponentActivity> = Robolectric.buildActivity(ComponentActivity::class.java).setup()
    private val helper = Robolectric.buildActivity(FloatHelper::class.java, Intent().putExtra("trip", "POP_UP"))

    /** Nothing of these windows may run on into the next test. */
    @org.junit.After fun gone() {
        runCatching { helper.pause().stop().destroy() }
        runCatching { page.pause().stop().destroy() }
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun pass(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

    /** The window is there, then the settings cover Bamboo's page. */
    private fun inTheSettings() {
        org.robolectric.shadows.ShadowSettings.setCanDrawOverlays(false)
        com.riziuzi.bamboo.sleep.AlarmGuard.watch(org.robolectric.RuntimeEnvironment.getApplication())
        page.pause().stop().restart().resume()
        helper.create().start()
        pass(700)
        assertFalse("still opening", helper.get().isFinishing)
        page.pause().stop()
        pass(2_000)
        assertFalse("over the settings", helper.get().isFinishing)
    }

    @Test fun backInBambooItGoes() {
        inTheSettings()
        page.restart().resume()
        pass(700)
        assertTrue(helper.get().isFinishing)
    }

    @Test fun withTheHomeButtonItGoes() {
        inTheSettings()
        val app = org.robolectric.RuntimeEnvironment.getApplication()
        @Suppress("DEPRECATION") val key = Intent(Intent.ACTION_CLOSE_SYSTEM_DIALOGS)
        app.sendBroadcast(Intent(key).putExtra("reason", "recentapps"))
        pass(100)
        assertFalse("the recent apps lead back to the settings", helper.get().isFinishing)
        app.sendBroadcast(Intent(key).putExtra("reason", "homekey"))
        pass(100)
        assertTrue(helper.get().isFinishing)
    }

    /** O-25: while the settings open, and as long as they are there, Bamboo's next explanation waits. */
    @Test fun theNextExplanationWaitsForTheSettings() {
        val app = org.robolectric.RuntimeEnvironment.getApplication()
        assertFalse("nobody left", FloatHelper.away())
        FloatHelper.go(app, Trip.POP_UP)
        assertTrue("the settings are still opening", FloatHelper.away())
        inTheSettings()
        pass(4_000)
        assertTrue("the settings are open", FloatHelper.away())
        page.restart().resume()
        pass(700)
        assertFalse("back in Bamboo", FloatHelper.away())
    }

    /** O-25: Back from the settings leads to Bamboo, not to the settings page of the switch before. */
    @Test fun theSettingsBeginAnew() {
        val app = org.robolectric.RuntimeEnvironment.getApplication()
        for (t in Trip.entries) assertTrue(t.name, FloatHelper.anew(t.page(app)).flags and Intent.FLAG_ACTIVITY_CLEAR_TASK != 0)
    }

    /** O-24: a new size of the window (split screen, turned) never builds Bamboo's page anew, or an open sheet and its text are gone. */
    @Test fun aNewSizeKeepsThePage() {
        val app = org.robolectric.RuntimeEnvironment.getApplication()
        val kept = app.packageManager.getActivityInfo(android.content.ComponentName(app, MainActivity::class.java), 0).configChanges
        val sizes = android.content.pm.ActivityInfo.CONFIG_ORIENTATION or android.content.pm.ActivityInfo.CONFIG_SCREEN_SIZE or
            android.content.pm.ActivityInfo.CONFIG_SMALLEST_SCREEN_SIZE or android.content.pm.ActivityInfo.CONFIG_SCREEN_LAYOUT
        org.junit.Assert.assertEquals(sizes, kept and sizes)
    }
}
