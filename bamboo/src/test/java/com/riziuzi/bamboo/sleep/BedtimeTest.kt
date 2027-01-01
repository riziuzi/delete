package com.riziuzi.bamboo.sleep

import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import androidx.test.core.app.ApplicationProvider
import com.riziuzi.bamboo.data.BambooDb
import com.riziuzi.bamboo.data.PlanItem
import com.riziuzi.bamboo.notify.Notes
import com.riziuzi.bamboo.phone.Quiet
import com.riziuzi.bamboo.plan.DayPlan
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager
import org.robolectric.shadows.ShadowLooper
import java.time.Instant
import java.time.ZoneId

/** Bedtime is said with one soft sound, in the drawer only, and Do Not Disturb is on in the night (T7 of the problem list). */
@RunWith(RobolectricTestRunner::class)
class BedtimeTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val nm get() = app.getSystemService(NotificationManager::class.java)
    private val dao get() = BambooDb.get(app).dao()

    @Before fun setUp() { BambooDb.forgetAll(); ShadowAlarmManager.setCanScheduleExactAlarms(true); DayPlan.alarmsOff = false; com.riziuzi.bamboo.ui.shown = false; nm.cancelAll() }
    @After fun tearDown() { ShadowLooper.idleMainLooper(); BambooDb.forgetAll() }

    private fun soft(n: Notification) {
        val c = nm.getNotificationChannel(n.channelId)
        assertEquals("no banner", NotificationManager.IMPORTANCE_DEFAULT, c.importance)
        assertFalse("no buzz", c.shouldVibrate())
        assertEquals("android.resource://${app.packageName}/raw/snd_bowl_close", c.sound.toString())
        assertTrue("the sound is there", app.resources.getIdentifier("snd_bowl_close", "raw", app.packageName) != 0)
        assertEquals("never on the lock screen", Notification.VISIBILITY_SECRET, n.visibility)
    }

    @Test @Config(sdk = [34]) fun fiveMinutesBeforeAndAtBedtime() = runBlocking {
        com.riziuzi.bamboo.ui.shown = true
        Notes.soon(app, "Sleep", true, System.currentTimeMillis() + 300_000L, night = true)
        soft(shadowOf(nm).allNotifications.single())
        com.riziuzi.bamboo.ui.shown = false
        nm.cancelAll()
        val at = Instant.ofEpochMilli(System.currentTimeMillis()).atZone(ZoneId.systemDefault())
        val n = PlanItem("n", "SLEEP_WAKE", at.hour * 60 + at.minute, 450, false, 0)
        dao.putPlanItem(n)
        DayPlan.onStart(app, "n", at.toLocalDate().atStartOfDay(ZoneId.systemDefault()).plusMinutes(n.startMinute.toLong()).toInstant().toEpochMilli())
        val b = shadowOf(nm).allNotifications.firstOrNull { it.extras.getCharSequence(Notification.EXTRA_TITLE).toString() == "Bedtime" }
        assertNotNull("${shadowOf(nm).allNotifications}", b)
        soft(b!!)
        SleepEngine.end(app, com.riziuzi.bamboo.core.EndReason.STOPPED_BY_STUDENT)
        assertTrue("it goes away with the night", shadowOf(nm).allNotifications.none { it.extras.getCharSequence(Notification.EXTRA_TITLE).toString() == "Bedtime" })
    }

    /** Below Android 10 there is one switch for the whole phone: a study block and the night must not switch each other off. */
    @Test @Config(sdk = [28]) fun theNightAndAStudyBlockKeepTheirOwnDoNotDisturb() {
        shadowOf(nm).setNotificationPolicyAccessGranted(true)
        nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
        Quiet.start(app, night = true)
        Quiet.start(app)
        Quiet.stop(app)
        assertEquals(NotificationManager.INTERRUPTION_FILTER_PRIORITY, nm.currentInterruptionFilter)
        assertFalse("bedtime itself may be heard", Quiet.silent(app))
        Quiet.stop(app, night = true)
        assertEquals(NotificationManager.INTERRUPTION_FILTER_ALL, nm.currentInterruptionFilter)
    }
}
