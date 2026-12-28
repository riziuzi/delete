package com.riziuzi.bamboo.sleep

import android.app.Activity
import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.riziuzi.bamboo.ui.GatePurpose
import com.riziuzi.bamboo.ui.gateReady
import com.riziuzi.bamboo.web.Sfx
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

/**
 * Build 89, found on the test phone: pressing "Good night" late closed Bamboo, because its own question about a later
 * alarm was taken for leaving the app; the first start could crash while the sounds were loaded; and nobody could set an
 * alarm without allowing the camera.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OwnPagesTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()

    @Before fun night() = runBlocking {
        com.riziuzi.bamboo.data.BambooDb.forgetAll()
        SleepEngine.start(app, System.currentTimeMillis() + 4 * 3_600_000L, false)
        Unit
    }

    @After fun end() {
        runBlocking { SleepEngine.state(app)?.let { runCatching { app.getSharedPreferences("sleep", Context.MODE_PRIVATE).edit().clear().commit() } } }
        ShadowLooper.idleMainLooper()
        com.riziuzi.bamboo.data.BambooDb.forgetAll()
    }

    @Test fun aPageOfBambooOverAnotherIsNotLeaving() {
        assertTrue("a night runs", AlarmGuard.guarding(app))
        val home = Robolectric.buildActivity(Activity::class.java).setup()
        val question = Robolectric.buildActivity(Activity::class.java).create().start()
        assertTrue(AlarmGuard.covered(home.get(), anywhere = true))
        assertFalse("the question lies on top", AlarmGuard.leave(home.get()))
        assertFalse(home.get().isFinishing)
        question.resume().pause().stop()
        assertFalse(AlarmGuard.covered(home.get(), anywhere = true))
        assertTrue("now Bamboo is really left", AlarmGuard.leave(home.get()))
        question.destroy(); home.pause().stop().destroy()
    }

    @Test fun theSoundsAreLoadedAtTheFirstStart() {
        val all = List(40) { Sfx(app) }
        Thread.getAllStackTraces().keys.filter { it.name == "sfx" }.forEach { it.join(5_000) }
        val ids = Sfx::class.java.getDeclaredField("ids").apply { isAccessible = true }
        all.forEach { assertEquals("the list of sounds was not there yet", 16, (ids.get(it) as Map<*, *>).size) }
    }

    @Config(sdk = [33])
    @Test fun anAlarmNeedsNoCamera() {
        val gate = app.getSharedPreferences("gate", Context.MODE_PRIVATE)
        shadowOf(app.getSystemService(android.app.NotificationManager::class.java)).setNotificationsEnabled(true)
        shadowOf(app).denyPermissions(android.Manifest.permission.CAMERA, android.Manifest.permission.RECORD_AUDIO)
        assertFalse("asked for at first", gateReady(app, GatePurpose.SLEEP))
        gate.edit().putStringSet("without", setOf("CAMERA")).commit()
        assertTrue("after \"Start without camera\"", gateReady(app, GatePurpose.SLEEP))
        shadowOf(app.getSystemService(android.app.NotificationManager::class.java)).setNotificationsEnabled(false)
        assertFalse("without notifications the alarm page cannot open", gateReady(app, GatePurpose.SLEEP))
        gate.edit().clear().commit()
    }

    /** A free block that asks nothing never uses the microphone, so it must not ask for it. */
    @Config(sdk = [33])
    @Test fun aBlockWithoutCheckInsNeedsNoMicrophone() {
        shadowOf(app.getSystemService(android.app.NotificationManager::class.java)).setNotificationsEnabled(true)
        shadowOf(app).denyPermissions(android.Manifest.permission.CAMERA, android.Manifest.permission.RECORD_AUDIO)
        // Once it asks for what blocks the apps and silences the phone, and whoever says no is not asked again.
        val gate = app.getSharedPreferences("gate", Context.MODE_PRIVATE)
        assertFalse(gateReady(app, GatePurpose.QUIET))
        gate.edit().putStringSet("without", setOf("DND", "USAGE", "POP_UP")).commit()
        assertTrue(gateReady(app, GatePurpose.QUIET))
        assertFalse("with check-ins it is asked for", gateReady(app, GatePurpose.FOCUS))
        gate.edit().clear().commit()
    }

    /** "Instagram, Snapchat, YouTube" stood in Settings on a phone that has none of them. */
    @Test fun onlyAppsOfThisPhoneAreNamed() {
        val guard = com.riziuzi.bamboo.phone.AppGuard
        assertEquals("All apps", guard.label(app))
        com.riziuzi.bamboo.web.Choices.set(app, "blockall", false)
        guard.setApps(app, setOf("com.instagram.android", "com.google.android.youtube"))
        assertEquals("None", guard.label(app))
        shadowOf(app.packageManager).installPackage(android.content.pm.PackageInfo().apply { packageName = "com.google.android.youtube"; applicationInfo = android.content.pm.ApplicationInfo().apply { packageName = "com.google.android.youtube"; name = "YouTube"; nonLocalizedLabel = "YouTube" } })
        assertEquals("YouTube", guard.label(app))
    }
}
