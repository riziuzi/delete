package com.riziuzi.bamboo

import android.Manifest
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.os.PowerManager
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.riziuzi.bamboo.focus.FocusEngine
import com.riziuzi.bamboo.morning.Trial
import com.riziuzi.bamboo.phone.AppGuard
import com.riziuzi.bamboo.phone.Quiet
import com.riziuzi.bamboo.ui.BackToDark
import com.riziuzi.bamboo.ui.GatePurpose
import com.riziuzi.bamboo.ui.PermissionGate
import com.riziuzi.bamboo.web.Choices
import com.riziuzi.bamboo.web.WebState
import org.junit.Assert.assertEquals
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
import org.robolectric.shadows.ShadowSettings

/** Your notes of 28 December: the permission page, Kuro's part of a study block, and the dark end of a check-in. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xhdpi")
class Build90Test {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val ctx: Context get() = ApplicationProvider.getApplicationContext()
    private val nm get() = ctx.getSystemService(NotificationManager::class.java)

    @Before fun fresh() { com.riziuzi.bamboo.data.BambooDb.forgetAll(); listOf("appguard", "quiet", "gate").forEach { ctx.getSharedPreferences(it, Context.MODE_PRIVATE).edit().clear().commit() } }
    @org.junit.After fun tidy() = com.riziuzi.bamboo.data.BambooDb.forgetAll()

    /** Everything on, except the battery. */
    private fun allButBattery() {
        shadowOf(rule.activity.application).grantPermissions(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA, Manifest.permission.POST_NOTIFICATIONS)
        ShadowSettings.setCanDrawOverlays(true)
        shadowOf(nm).setNotificationPolicyAccessGranted(true)
        val ops = ctx.getSystemService(android.app.AppOpsManager::class.java)
        shadowOf(ops).setMode(android.app.AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), ctx.packageName, android.app.AppOpsManager.MODE_ALLOWED)
        shadowOf(ctx.getSystemService(PowerManager::class.java)).setIgnoringBatteryOptimizations(ctx.packageName, false)
    }

    @Test fun thePermissionPageOpensForEveryPurposeWithEveryItem() {
        var now by mutableStateOf(GatePurpose.REVIEW)
        rule.setContent { key(now) { PermissionGate(now, {}, {}) } }
        GatePurpose.entries.forEach { now = it; rule.waitForIdle(); rule.onNodeWithTag("gate").assertExists() }
    }

    /** Light signs over the green picture, dark ones once the light page is under the clock. */
    @Config(qualifiers = "w360dp-h560dp-xhdpi")
    @Test fun theClockCanBeReadAboveThePermissions() {
        rule.setContent { PermissionGate(GatePurpose.REVIEW, {}, {}) }
        rule.waitForIdle()
        assertTrue("the green picture", com.riziuzi.bamboo.ui.GateBar.green)
        rule.onNodeWithTag("need-battery").performScrollTo()
        rule.waitForIdle()
        assertFalse("the light page", com.riziuzi.bamboo.ui.GateBar.green)
    }

    /** The page is in front for a moment while the phone's settings open: the small helper window stays. */
    @Test fun theHelperOutlivesTheWayToTheSettings() {
        ShadowSettings.setCanDrawOverlays(false)
        val helper = org.robolectric.Robolectric.buildActivity(com.riziuzi.bamboo.ui.FloatHelper::class.java, Intent().putExtra("trip", "POP_UP")).create().start()
        rule.setContent { PermissionGate(GatePurpose.REVIEW, {}, {}) }
        rule.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.STARTED)
        rule.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
        rule.waitForIdle()
        assertFalse(helper.get().isFinishing)
        helper.stop().destroy()
    }

    @Config(sdk = [33]) // From 34 on the full-screen permission is one more item, which this test phone cannot give.
    @Test fun thePermissionPageWaitsForTheBattery() {
        allButBattery()
        var ready = 0
        rule.setContent { PermissionGate(GatePurpose.FOCUS, { ready++ }, {}) }
        rule.mainClock.advanceTimeBy(5_000)
        rule.waitForIdle()
        assertEquals("the page went away before the battery item was looked at", 0, ready)
        rule.onNodeWithTag("need-battery").performScrollTo().assertExists()
        rule.onNodeWithTag("gate-go").performScrollTo().performClick()
        rule.waitForIdle()
        assertEquals(1, ready)
    }

    private fun install(pkg: String, icon: Boolean = true) {
        val pm = shadowOf(ctx.packageManager)
        pm.installPackage(PackageInfo().apply { packageName = pkg; applicationInfo = ApplicationInfo().apply { packageName = pkg; name = pkg; flags = ApplicationInfo.FLAG_INSTALLED } })
        if (icon) {
            val c = ComponentName(pkg, "$pkg.Main")
            pm.addActivityIfNotPresent(c)
            pm.addIntentFilterForActivity(c, IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) })
        }
    }

    @Test fun everyAppIsBlockedExceptTheChosenOnes() {
        install("com.instagram.android"); install("com.some.game"); install("com.some.dictionary"); install("com.some.service", icon = false)
        assertTrue(AppGuard.blocked(ctx, "com.instagram.android"))
        assertTrue(AppGuard.blocked(ctx, "com.some.game"))
        assertFalse("a part of the phone without an icon", AppGuard.blocked(ctx, "com.some.service"))
        assertFalse("Bamboo itself", AppGuard.blocked(ctx, ctx.packageName))
        assertEquals("All apps", AppGuard.label(ctx))
        AppGuard.setFree(ctx, setOf("com.some.dictionary"))
        assertFalse(AppGuard.blocked(ctx, "com.some.dictionary"))
        assertEquals("All apps except 1", AppGuard.label(ctx))
        AppGuard.setEvery(ctx, false)
        assertTrue(AppGuard.blocked(ctx, "com.instagram.android"))
        assertFalse(AppGuard.blocked(ctx, "com.some.game"))
        AppGuard.setEvery(ctx, true)
    }

    /** Below Android 10 there is one switch for the whole phone. */
    @Test @Config(sdk = [28]) fun doNotDisturbIsOnDuringTheBlockAndOffAfterIt() {
        shadowOf(nm).setNotificationPolicyAccessGranted(true)
        nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
        Quiet.start(ctx)
        assertEquals(NotificationManager.INTERRUPTION_FILTER_PRIORITY, nm.currentInterruptionFilter)
        assertFalse("Bamboo's own sounds stay on", Quiet.silent(ctx))
        Quiet.stop(ctx)
        assertEquals(NotificationManager.INTERRUPTION_FILTER_ALL, nm.currentInterruptionFilter)
    }

    @Test @Config(sdk = [28]) fun aDoNotDisturbOfYourOwnStays() {
        shadowOf(nm).setNotificationPolicyAccessGranted(true)
        nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_NONE)
        Quiet.start(ctx); Quiet.stop(ctx)
        assertEquals(NotificationManager.INTERRUPTION_FILTER_NONE, nm.currentInterruptionFilter)
    }

    @Test @Config(sdk = [28]) fun switchedOffInSettingsNothingChanges() {
        shadowOf(nm).setNotificationPolicyAccessGranted(true)
        nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
        Choices.set(ctx, "dnd", false)
        Quiet.start(ctx)
        assertEquals(NotificationManager.INTERRUPTION_FILTER_ALL, nm.currentInterruptionFilter)
        Choices.set(ctx, "dnd", true)
    }

    /** Bamboo was force-stopped in the middle of a block: the next opening ends what the block had switched on. */
    @Test @Config(sdk = [28]) fun aLeftOverDoNotDisturbEndsAtTheNextOpening() {
        shadowOf(nm).setNotificationPolicyAccessGranted(true)
        nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
        Quiet.start(ctx)
        assertTrue(Quiet.on(ctx))
        kotlinx.coroutines.runBlocking { FocusEngine.recover(ctx) }
        assertEquals(NotificationManager.INTERRUPTION_FILTER_ALL, nm.currentInterruptionFilter)
    }

    /** The phone switched off in the middle of a test: it must never count as a real block afterwards. */
    @Test fun aTestNeverBecomesARealBlock() = kotlinx.coroutines.runBlocking {
        val dao = com.riziuzi.bamboo.data.BambooDb.get(ctx).dao()
        val id = FocusEngine.startTest(ctx, 0, 15_000L)!!
        val b = dao.block(id)!!
        assertEquals("15-second test", b.title)
        assertEquals("the page counts the true length", .25, WebState.run(b, emptyList(), null, b.title!!, "jade" to "#34B082", dao.active(), null, b.startedAtUtc, 0L, false, null)["min"])
        dao.clearActive()
        dao.updateBlock(b.copy(status = "COMPLETED", completedSessions = 1, endedAtUtc = b.startedAtUtc + 15_000L))
        // What said that this block was a test is lost.
        ctx.getSharedPreferences("focus", Context.MODE_PRIVATE).edit().clear().commit()
        assertTrue(FocusEngine.isTest(ctx, id))
        FocusEngine.recover(ctx)
        assertEquals(null, dao.block(id))
        // One of an older version, without the mark. A real block of half an hour stays.
        dao.insertBlock(b.copy(clientEventId = "old", title = "1-minute test", sessionMs = 60_000L, status = "COMPLETED"))
        dao.insertBlock(b.copy(clientEventId = "real", title = "1-minute test", sessionMs = 1_800_000L, status = "COMPLETED"))
        FocusEngine.recover(ctx)
        assertEquals(null, dao.block("old"))
        assertTrue(dao.block("real") != null)
        dao.deleteBlock("real")
    }

    /** A test that waits for its answer never stands in the way of the next one. A real block does. */
    @Test fun aNewTestReplacesTheOldOne() = kotlinx.coroutines.runBlocking {
        val dao = com.riziuzi.bamboo.data.BambooDb.get(ctx).dao()
        val first = FocusEngine.startTest(ctx, 0, 15_000L)!!
        val second = FocusEngine.startTest(ctx, 0, 60_000L)!!
        assertEquals(null, dao.block(first))
        assertEquals(second, FocusEngine.running(ctx))
        FocusEngine.end(ctx, second, com.riziuzi.bamboo.core.EndReason.STOPPED_BY_STUDENT)
        FocusEngine.discardTest(ctx)
        val real = FocusEngine.start(ctx, 30)
        assertEquals(null, FocusEngine.startTest(ctx, 0, 15_000L))
        assertEquals(real, FocusEngine.running(ctx))
        FocusEngine.end(ctx, real, com.riziuzi.bamboo.core.EndReason.STOPPED_BY_STUDENT)
        dao.deleteBlock(real)
    }

    /** An alarm closes Bamboo's other pages, so a test remembers where it was started. */
    @Test fun aTestGoesBackToThePageWhereItWasStarted() {
        Trial.setBack(ctx, "tests/coach-toki"); assertEquals("tests/coach-toki", Trial.back(ctx))
        Trial.setBack(ctx, "mornings"); assertEquals("mornings", Trial.back(ctx))
        listOf("home", "", "x');alert(1)//").forEach { Trial.setBack(ctx, it); assertEquals(null, Trial.back(ctx)) }
    }

    @Test fun theLockScreenNeverLightsUpAfterACheckIn() {
        val a = rule.activity
        val k = shadowOf(a.getSystemService(android.app.KeyguardManager::class.java))
        BackToDark.wasOff = false
        k.setKeyguardLocked(false)
        assertFalse("the phone is in use: the page just closes", BackToDark.due(a))
        k.setKeyguardLocked(true)
        assertTrue(BackToDark.due(a))
        rule.runOnUiThread { BackToDark.begin(a) }
        assertFalse("it stays while the screen is on", a.isFinishing)
        assertEquals(0f, a.window.attributes.screenBrightness)
        a.sendBroadcast(Intent(Intent.ACTION_SCREEN_OFF))
        shadowOf(android.os.Looper.getMainLooper()).idle()
        assertTrue("it closes with the screen", a.isFinishing)
    }
}
