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
import org.robolectric.shadows.ShadowLooper
import org.robolectric.annotation.GraphicsMode
import java.time.Duration

/**
 * Round 15 (your note: clearing Bamboo still turned the alarm off, and leaving it brought no note). Plays out what a
 * phone that kills the whole app on a swipe does to a ringing test alarm: the ring watch's alarm is set while it rings,
 * the app dies (its memory gone, no goodbye), the watch's alarm goes off, and the alarm rings again with its note and
 * the push-up screen. Boots Robolectric, so it runs on the PC, not on CI.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class AlarmKillTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val am get() = app.getSystemService(AlarmManager::class.java)
    private val nm get() = app.getSystemService(NotificationManager::class.java)

    @Before fun setUp() {
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        TestAlarm.flow.value = null
        com.riziuzi.bamboo.data.BambooDb.forgetAll()
    }

    /** Every screen and service a test opens, destroyed after it: one left running keeps later tests from settling. */
    private val opened = mutableListOf<() -> Unit>()

    @After fun tearDown() {
        TestAlarm.flow.value = null
        opened.asReversed().forEach { runCatching { it() } }
        opened.clear()
        ShadowLooper.idleMainLooper()
        AlarmGuard.gateShown = false
        com.riziuzi.bamboo.data.BambooDb.forgetAll()
    }

    private fun start(action: String?) =
        Robolectric.buildService(TestAlarmService::class.java, action?.let { Intent(app, TestAlarmService::class.java).setAction(it) })
            .create().startCommand(0, 1).also { c -> opened += { c.destroy() } }

    private fun gate() = Robolectric.buildActivity(PushupGateActivity::class.java, PushupGateActivity.test(app)).setup()
        .also { c -> opened += { c.destroy() } }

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
        assertTrue("about 25 s ahead", w!!.triggerAtTime in before + 20_000L..System.currentTimeMillis() + 30_000L)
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
        assertTrue("and it is set to come back then", w!!.triggerAtTime in before + 13_000L..System.currentTimeMillis() + 17_000L)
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

    // ---------------------------------------------------------------- round 16

    private fun title(n: Notification) = n.extras.getCharSequence(Notification.EXTRA_TITLE).toString()

    /**
     * Your note: leave it and a note should say at once when it comes back; then it comes back with the sun and the
     * push-ups. Left: "back in 15 s", counting down, and not opening at once; 15 s later the push-up screen opens again.
     */
    @Test
    fun leftItSaysBackIn15sThenTheScreenOpensAgain() {
        val svc = start(TestAlarmService.ACTION_START)
        shadowOf(app).clearNextStartedActivities()
        svc.get().onStartCommand(Intent(app, TestAlarmService::class.java).setAction(TestAlarmService.ACTION_AWAY), 0, 3)
        val note = shadowOf(nm).getNotification(AwayNote.ID)
        assertTrue(title(note), title(note).contains("back in 15 s"))
        assertTrue("it counts down", note.extras.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN))
        assertNull("it waits the 15 s instead of opening at once", note.fullScreenIntent)
        assertNull(shadowOf(app).nextStartedActivity)

        ShadowLooper.idleMainLooper(14, java.util.concurrent.TimeUnit.SECONDS)
        assertNull("not before the 15 s", shadowOf(app).nextStartedActivity)
        ShadowLooper.idleMainLooper(2, java.util.concurrent.TimeUnit.SECONDS)
        val opened = shadowOf(app).nextStartedActivity
        assertEquals(PushupGateActivity::class.java.name, opened?.component?.className)
        assertTrue("the test one", opened!!.getBooleanExtra(PushupGateActivity.EXTRA_TEST, false))
        assertNotNull("and the note can open it over the lock screen now", shadowOf(nm).getNotification(AwayNote.ID).fullScreenIntent)
    }

    @Test
    fun backOnTheScreenBeforeThenItDoesNotOpenAgain() {
        val svc = start(TestAlarmService.ACTION_START)
        shadowOf(app).clearNextStartedActivities()
        svc.get().onStartCommand(Intent(app, TestAlarmService::class.java).setAction(TestAlarmService.ACTION_AWAY), 0, 3)
        AlarmGuard.gateShown = true
        ShadowLooper.idleMainLooper(20, java.util.concurrent.TimeUnit.SECONDS)
        assertNull(shadowOf(app).nextStartedActivity)
    }

    /**
     * Your OnePlus force-stops an app cleared from the recent apps, which nothing comes back from. So the push-up
     * screen, left while it rings, leaves the recent apps itself (and tells the alarm, which counts down to its return).
     */
    @Test
    fun thePushUpScreenLeftWhileItRingsLeavesTheRecentApps() {
        TestAlarm.flow.value = TestAlarm.State()
        val gate = gate()
        assertTrue(AlarmGuard.gateShown)
        shadowOf(app).clearStartedServices()
        gate.pause().stop()
        assertTrue("it left the recent apps", gate.get().isFinishing)
        assertTrue(!AlarmGuard.gateShown)
        val told = generateSequence { shadowOf(app).nextStartedService }.toList()
        assertTrue("the alarm was told: ${told.map { it.action }}", told.any { it.action == TestAlarmService.ACTION_AWAY })
    }

    @Test
    fun notRingingTheScreenStaysWhereItIs() {
        TestAlarm.flow.value = TestAlarm.State()
        val gate = gate()
        TestAlarm.flow.value = null
        gate.pause().stop()
        assertTrue(!gate.get().isFinishing)
    }

    /** Push-ups done before the screen was left still count when it opens again. */
    @Test
    fun pushUpsDoneSoFarAreKept() {
        TestAlarm.flow.value = TestAlarm.State()
        TestAlarm.setReps(2)
        assertEquals(2, TestAlarm.state.value!!.reps)
        assertEquals(2, com.riziuzi.bamboo.pose.PushUpCounter(startAt = 2).count)
    }

    /**
     * Your note: a weird sound in the night when the phone was picked up. It was a sharp bamboo snap at alarm loudness,
     * with a buzz, for every pick-up. Now a pick-up is only counted: no sound, no buzz.
     */
    @Test
    fun aPickUpInTheNightIsCountedInSilence() {
        val id = kotlinx.coroutines.runBlocking { SleepEngine.start(app, System.currentTimeMillis() + 3_600_000L, nap = false) }
        // The wind-down is over; the screen is on and unlocked (the phone is in use).
        app.getSharedPreferences("sleep", android.content.Context.MODE_PRIVATE).edit().putLong("windDownEnds", System.currentTimeMillis() - 1_000L).commit()
        val svc = Robolectric.buildService(SleepService::class.java, Intent(app, SleepService::class.java).setAction(SleepService.ACTION_START)).create().startCommand(0, 1)
            .also { c -> opened += { c.destroy() } }
        val dao = com.riziuzi.bamboo.data.BambooDb.get(app).dao()
        var n = 0
        val until = System.currentTimeMillis() + 5_000L
        while (n == 0 && System.currentTimeMillis() < until) {
            ShadowLooper.idleMainLooper()
            Thread.sleep(50)
            n = kotlinx.coroutines.runBlocking { dao.block(id)?.lockBreachCount ?: 0 }
        }
        assertEquals("the pick-up is counted", 1, n)
        val vib = shadowOf(app.getSystemService(android.os.Vibrator::class.java))
        assertTrue("no buzz", !vib.isVibrating)
        svc.get().onStartCommand(Intent(app, SleepService::class.java).setAction(SleepService.ACTION_STOP), 0, 2)
        ShadowLooper.idleMainLooper()
        Thread.sleep(200)
        ShadowLooper.idleMainLooper()
    }

    /** The real alarm's screen, opened when nothing rings (the note opened it once more after the push-ups): it closes. */
    @Test
    fun theAlarmScreenClosesWhenNothingRings() {
        val sleep = app.getSharedPreferences("sleep", android.content.Context.MODE_PRIVATE)
        sleep.edit().clear().commit()
        assertTrue("nothing rings", Robolectric.buildActivity(PushupGateActivity::class.java, PushupGateActivity.intent(app)).create().get().isFinishing)
        val now = System.currentTimeMillis()
        sleep.edit().putString("blockId", "a").putLong("startedAt", now - 8 * 3_600_000L).putLong("windDownEnds", now - 7 * 3_600_000L)
            .putLong("wakeAt", now - 1_000L).putLong("ringingSince", now - 1_000L).putInt("push", 10).commit()
        assertEquals("it rings: the screen stays", false, Robolectric.buildActivity(PushupGateActivity::class.java, PushupGateActivity.intent(app)).create().get().isFinishing)
        sleep.edit().clear().commit()
    }

    /** The phone went off in the moment a night ended: its row still ran, and the app stood on a page without a way out. */
    @Test
    fun aHalfEndedNightIsClosedAtTheNextStart() = kotlinx.coroutines.runBlocking {
        val dao = com.riziuzi.bamboo.data.BambooDb.get(app).dao()
        val sleep = app.getSharedPreferences("sleep", android.content.Context.MODE_PRIVATE)
        val hour = 3_600_000L
        suspend fun lost(startedAgo: Long): String {
            val id = SleepEngine.start(app, System.currentTimeMillis() + 8 * hour, nap = false)
            dao.updateBlock(dao.block(id)!!.copy(startedAtUtc = System.currentTimeMillis() - startedAgo, sessionMs = 8 * hour))
            sleep.edit().clear().commit()
            return id
        }
        val over = lost(9 * hour)
        assertNull(SleepEngine.recover(app))
        assertEquals("the night was over: it counts", "COMPLETED", dao.block(over)!!.status)
        val early = lost(hour)
        assertNull(SleepEngine.recover(app))
        assertEquals("ended in the middle of the night", "MISSED", dao.block(early)!!.status)
        assertNull("nothing runs any more", dao.runningBlock())
        val fresh = lost(1_000L)
        assertNull(SleepEngine.recover(app))
        assertEquals("one that is just starting is left alone", "IN_PROGRESS", dao.block(fresh)!!.status)
        dao.updateBlock(dao.block(fresh)!!.copy(status = "MISSED"))
    }
}
