package com.riziuzi.bamboo.sleep

import android.app.AlarmManager
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.riziuzi.bamboo.ui.PushupGateActivity
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager

/**
 * Round 15 (your note: clearing Bamboo still turned the alarm off, and leaving it brought no note). Plays out what a
 * phone that kills the whole app on a swipe does to a ringing test alarm: the ring watch's alarm is set while it rings,
 * the app dies (its memory gone, no goodbye), the watch's alarm goes off, and the alarm rings again with its note and
 * the push-up screen. Boots Robolectric, so it runs on the PC, not on CI.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AlarmKillTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val am get() = app.getSystemService(AlarmManager::class.java)
    private val nm get() = app.getSystemService(NotificationManager::class.java)

    @Before fun setUp() {
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        TestAlarm.flow.value = null
    }

    @After fun tearDown() {
        TestAlarm.flow.value = null
    }

    private fun start(action: String?) =
        Robolectric.buildService(TestAlarmService::class.java, action?.let { Intent(app, TestAlarmService::class.java).setAction(it) })
            .create().startCommand(0, 1)

    /** The ring watch's alarm, if one is set. */
    private fun watch() = shadowOf(am).scheduledAlarms.firstOrNull {
        shadowOf(it.operation).savedIntent.action == RingWatch.ACTION_TEST
    }

    @Test
    fun killedWhileRingingItRingsAgainWithItsNoteAndTheScreen() {
        val before = System.currentTimeMillis()
        start(TestAlarmService.ACTION_START)
        assertNotNull("it rings", TestAlarm.state.value)
        val w = watch()
        assertNotNull("while it rings, the watch's alarm is set", w)
        assertTrue("about 25 s ahead", w!!.triggerAtTime - before in 20_000L..30_000L)
        assertNotNull("as an alarm clock, which no battery saver holds back", w.alarmClockInfo)

        // The phone kills Bamboo: everything in memory is gone, and nothing gets to say goodbye.
        TestAlarm.flow.value = null
        shadowOf(app).clearStartedServices()

        // The watch's alarm goes off.
        WakeReceiver().onReceive(app, shadowOf(w.operation).savedIntent)
        val again = shadowOf(app).nextStartedService
        assertNotNull("it starts the alarm again", again)
        assertEquals(TestAlarmService.ACTION_RESTART, again.action)
        start(again.action)
        assertNotNull("it rings again", TestAlarm.state.value)

        val note = shadowOf(nm).getNotification(AwayNote.ID)
        assertNotNull("the note is back", note)
        assertNotNull("it opens the push-up screen by itself when the screen is off", note.fullScreenIntent)
        assertEquals(Notification.CATEGORY_ALARM, note.category)
        assertEquals("wake", note.channelId)
        val opened = shadowOf(app).nextStartedActivity
        assertEquals(PushupGateActivity::class.java.name, opened?.component?.className)
        assertNotNull("and the watch is set again", watch())
    }

    @Test
    fun clearedItSaysAtOnceWhenItComesBack() {
        val svc = start(TestAlarmService.ACTION_START)
        val before = System.currentTimeMillis()
        svc.get().onTaskRemoved(null)
        val note = shadowOf(nm).getNotification(AwayNote.ID)
        assertNotNull("a note the moment it is cleared", note)
        val title = note.extras.getCharSequence(Notification.EXTRA_TITLE).toString()
        assertTrue(title, title.contains("back in 15 s"))
        assertTrue("it counts down", note.extras.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN))
        val w = watch()
        assertNotNull(w)
        assertTrue("and it is set to come back then", w!!.triggerAtTime - before in 13_000L..17_000L)
    }

    @Test
    fun theNoteOnLeavingPopsUp() {
        SleepService.ensureChannel(app)
        AwayNote.show(app, test = true)
        val note = shadowOf(nm).getNotification(AwayNote.ID)
        assertNotNull(note)
        // A silent note never pops up; this one is on the alarm's own channel, which pops up (it makes no sound).
        assertEquals(NotificationManager.IMPORTANCE_HIGH, nm.getNotificationChannel("wake").importance)
        assertTrue("it stays until the alarm ends", note.flags and Notification.FLAG_ONGOING_EVENT != 0)
        assertNotNull(note.fullScreenIntent)
        assertNotNull(note.contentIntent)
    }

    @Test
    fun turnedOffTheWatchGoesAndSoDoesTheNote() {
        start(TestAlarmService.ACTION_START)
        AwayNote.show(app, test = true)
        assertNotNull(watch())
        start(TestAlarmService.ACTION_STOP)
        assertNull("no watch left to ring it again", watch())
        assertNull(shadowOf(nm).getNotification(AwayNote.ID))
        assertNull(TestAlarm.state.value)
    }
}
