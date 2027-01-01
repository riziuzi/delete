package com.riziuzi.bamboo.sleep

import android.app.AlarmManager
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Intent
import android.media.AudioManager
import androidx.test.core.app.ApplicationProvider
import com.riziuzi.bamboo.core.EndReason
import com.riziuzi.bamboo.data.BambooDb
import com.riziuzi.bamboo.data.PlanItem
import com.riziuzi.bamboo.focus.FocusEngine
import com.riziuzi.bamboo.plan.DayPlan
import com.riziuzi.bamboo.plan.PlanReceiver
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
import java.time.LocalDate
import java.time.ZoneId

/** The ways in which an alarm used to stay silent, each played out once (28 Dec 2026, "check every possibility"). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AlarmCasesTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val am get() = app.getSystemService(AlarmManager::class.java)
    private val nm get() = app.getSystemService(NotificationManager::class.java)
    private val audio get() = app.getSystemService(AudioManager::class.java)
    private val dao get() = BambooDb.get(app).dao()
    private val zone = ZoneId.systemDefault()
    private val now get() = System.currentTimeMillis()

    @Before fun setUp() {
        BambooDb.forgetAll()
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        DayPlan.alarmsOff = false
        com.riziuzi.bamboo.ui.shown = false
    }

    @After fun tearDown() {
        DayPlan.alarmsOff = false
        ShadowLooper.idleMainLooper()
        BambooDb.forgetAll()
    }

    private fun prefs(name: String) = app.getSharedPreferences(name, 0)
    private fun set(action: String) = shadowOf(am).scheduledAlarms.firstOrNull { shadowOf(it.operation).savedIntent.action == action }
    private fun titles() = shadowOf(nm).allNotifications.map { it.extras.getCharSequence(Notification.EXTRA_TITLE).toString() }

    /** A night of the plan that began [ago] minutes before now and is [minutes] long. */
    private fun night(ago: Int, minutes: Int = 450): Pair<PlanItem, LocalDate> {
        val at = Instant.ofEpochMilli(now - ago * 60_000L).atZone(zone)
        return PlanItem("n", "SLEEP_WAKE", at.hour * 60 + at.minute, minutes, false, 0) to at.toLocalDate()
    }

    private fun study(inMinutes: Int = 0): PlanItem {
        val at = Instant.ofEpochMilli(now + inMinutes * 60_000L).atZone(zone)
        return PlanItem("s", "FOCUS", at.hour * 60 + at.minute, 60, false, 0, subject = "Maths")
    }

    // ------------------------------------------------ what makes it silent

    /** While "Do Not Disturb" silences everything the phone says 0. That was taken for the chosen volume and set after the alarm. */
    @Test fun totalSilenceIsNotTheChosenVolume() {
        val nm = app.getSystemService(android.app.NotificationManager::class.java)
        org.robolectric.Shadows.shadowOf(nm).setNotificationPolicyAccessGranted(true)
        nm.setInterruptionFilter(android.app.NotificationManager.INTERRUPTION_FILTER_NONE)
        audio.setStreamVolume(AudioManager.STREAM_ALARM, 0, 0)
        val l = AlarmLoud(app) {}
        l.start(firm = true)
        nm.setInterruptionFilter(android.app.NotificationManager.INTERRUPTION_FILTER_ALL)
        audio.setStreamVolume(AudioManager.STREAM_ALARM, 2, 0)
        ShadowLooper.idleMainLooper(1_100, java.util.concurrent.TimeUnit.MILLISECONDS)
        assertEquals("loud as soon as the silence ends", AlarmLoud.floor(audio.getStreamMaxVolume(AudioManager.STREAM_ALARM)), audio.getStreamVolume(AudioManager.STREAM_ALARM))
        l.stop()
        assertEquals("the chosen volume, not 0", 2, audio.getStreamVolume(AudioManager.STREAM_ALARM))
    }

    @Test fun aLowAlarmVolumeIsRaisedAndGivenBack() {
        audio.setStreamVolume(AudioManager.STREAM_ALARM, 1, 0)
        val l = AlarmLoud(app) {}
        l.start(firm = true)
        val low = AlarmLoud.floor(audio.getStreamMaxVolume(AudioManager.STREAM_ALARM))
        assertEquals(low, audio.getStreamVolume(AudioManager.STREAM_ALARM))
        audio.setStreamVolume(AudioManager.STREAM_ALARM, 1, 0)
        ShadowLooper.idleMainLooper(1_100, java.util.concurrent.TimeUnit.MILLISECONDS)
        assertEquals("the keys do not end an alarm", low, audio.getStreamVolume(AudioManager.STREAM_ALARM))
        l.stop()
        assertEquals("as it was before", 1, audio.getStreamVolume(AudioManager.STREAM_ALARM))
        assertEquals(5, AlarmLoud.floor(7)); assertEquals(11, AlarmLoud.floor(15)); assertEquals(1, AlarmLoud.floor(1))
    }

    @Test fun aCallIsNoticedAndItsEndToo() {
        val heard = mutableListOf<Boolean>()
        val l = AlarmLoud(app) { heard += it }
        l.start(firm = true)
        audio.mode = AudioManager.MODE_IN_CALL
        ShadowLooper.idleMainLooper(1_100, java.util.concurrent.TimeUnit.MILLISECONDS)
        audio.mode = AudioManager.MODE_NORMAL
        ShadowLooper.idleMainLooper(1_100, java.util.concurrent.TimeUnit.MILLISECONDS)
        l.stop()
        assertEquals(listOf(true, false), heard)
    }

    @Config(sdk = [33])
    @Test fun theEveningSaysWhatIsInTheWay() {
        shadowOf(app).grantPermissions(android.Manifest.permission.CAMERA)
        val at = now + 7 * 3_600_000L
        assertNull(AlarmCheck.first(app, at))
        shadowOf(app).denyPermissions(android.Manifest.permission.CAMERA)
        assertNull("without the camera the push-ups are counted by touch", AlarmCheck.first(app, at))
        shadowOf(nm).setNotificationPolicyAccessGranted(true)
        nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_NONE)
        assertEquals(AlarmCheck.Stop.SILENT, AlarmCheck.first(app, at))
        shadowOf(nm).setNotificationsEnabled(false)
        assertEquals(AlarmCheck.Stop.NOTIFICATIONS, AlarmCheck.first(app, at))
        assertTrue(AlarmCheck.low(12, 7 * 3_600_000L)); assertFalse(AlarmCheck.low(30, 7 * 3_600_000L)); assertFalse(AlarmCheck.low(12, 1_800_000L))
    }

    // ------------------------------------------------ the phone starts again

    @Test fun afterARestartTheLockedPhoneStillKnowsTheAlarm() = runBlocking {
        val at = now + 3_600_000L
        SleepEngine.start(app, at, nap = false)
        assertEquals(at, LockedWake.at(app))
        LockedWake.schedule(app)
        assertEquals(at, set(LockedWakeReceiver.ACTION_RING)!!.triggerAtTime)
        LockedWake.handOver(app)
        assertNull("the app's own alarm takes over", set(LockedWakeReceiver.ACTION_RING))
        SleepEngine.end(app, EndReason.STOPPED_BY_STUDENT)
        assertEquals("ended: nothing rings", 0L, LockedWake.at(app))
        assertNull(LockedWake.due(0L, 100L))
        assertEquals("just missed: at once", 1_000_000L + 3_000L, LockedWake.due(900_000L, 1_000_000L))
        assertNull("hours ago: not any more", LockedWake.due(1L, 1L + LockedWake.LATE_MS + 1))
    }

    @Test fun switchedOffWhileItRangItRingsAgain() = runBlocking {
        SleepEngine.start(app, now + 1_000L, nap = false)
        SleepEngine.markRinging(app)
        shadowOf(app).clearStartedServices()
        BootReceiver().onReceive(app, Intent(Intent.ACTION_BOOT_COMPLETED))
        var i: Intent? = null
        for (k in 0 until 60) { i = shadowOf(app).nextStartedService; if (i != null) break; Thread.sleep(50) }
        assertEquals("the service starts, and rings because the state says so", SleepService::class.java.name, i?.component?.className)
        assertTrue(SleepEngine.state(app)!!.ringing)
    }

    @Test fun switchedOnAtNoonItDoesNotRing() = runBlocking {
        SleepEngine.start(app, now + 60_000L, nap = false)
        val id = SleepEngine.state(app)!!.blockId
        prefs("sleep").edit().putLong("startedAt", now - 12 * 3_600_000L).putLong("wakeAt", now - 5 * 3_600_000L).commit()
        dao.updateBlock(dao.block(id)!!.copy(startedAtUtc = now - 12 * 3_600_000L, sessionMs = 7 * 3_600_000L))
        assertNull(SleepEngine.recover(app))
        assertNull(SleepEngine.state(app))
        assertEquals("the person slept, it was the phone that was off", "COMPLETED", dao.block(id)!!.status)
        assertTrue(titles().contains("The alarm did not ring"))
    }

    // ------------------------------------------------ the night never began

    @Test fun aNightThatNeverBeganBeginsLate() = runBlocking {
        val (n, day) = night(ago = 90)
        dao.putPlanItem(n)
        DayPlan.reschedule(app)
        val a = set(PlanReceiver.ACTION_START)
        assertNotNull(a)
        assertTrue("in a minute", a!!.triggerAtTime - now in 40_000L..61_000L)
        val start = day.atStartOfDay(zone).plusMinutes(n.startMinute.toLong()).toInstant().toEpochMilli()
        DayPlan.onStart(app, "n", start)
        val s = SleepEngine.state(app)
        assertNotNull("it runs", s)
        assertEquals("and rings at the time of the plan", start + n.minutes * 60_000L, s!!.wakeAtUtc)
        // Ended by hand: nothing begins it again in the same night.
        SleepEngine.end(app, EndReason.STOPPED_BY_STUDENT)
        assertNull(DayPlan.openNight(app, dao.plan(), now))
    }

    @Test fun notForANewPhoneAndNotNearItsEnd() = runBlocking {
        val (n, _) = night(ago = 440)
        assertNull("ten minutes are left", DayPlan.openNight(app, listOf(n), now))
        val (m, day) = night(ago = 60)
        assertNotNull(DayPlan.openNight(app, listOf(m), now))
        prefs("plan").edit().putBoolean("skip:n@$day", true).commit()
        assertNull("left out tonight", DayPlan.openNight(app, listOf(m), now))
    }

    @Test fun studyingPastBedtimeKeepsTheAlarm() = runBlocking {
        val (n, day) = night(ago = 0)
        dao.putPlanItem(n)
        val f = FocusEngine.start(app, 60, null)
        val start = day.atStartOfDay(zone).plusMinutes(n.startMinute.toLong()).toInstant().toEpochMilli()
        DayPlan.onStart(app, "n", start)
        assertNull("the study block goes on", SleepEngine.state(app))
        assertNull("and the night is not counted as missed", dao.planned("n@$day"))
        val off = DayPlan.alarmsOff
        DayPlan.alarmsOff = false
        try {
            DayPlan.nightAlarm(app, now)
            assertEquals("its alarm is set all the same", start + n.minutes * 60_000L, NightAlarm.at(app))
            prefs("plan").edit().putBoolean("skip:n@$day", true).commit()
            DayPlan.nightAlarm(app, now)
            assertNull("left out tonight: no alarm", NightAlarm.ref(app))
            prefs("plan").edit().remove("skip:n@$day").commit()
        } finally { DayPlan.alarmsOff = off }
        val running = dao.runningBlock()!!
        FocusEngine.end(app, running.clientEventId, EndReason.STOPPED_BY_STUDENT)
        assertEquals("then the night begins", "n", DayPlan.openNight(app, dao.plan(), now)?.item?.id)
    }

    // ------------------------------------------------ around the alarm

    @Test fun aBlockAtTheTimeOfTheAlarmWaitsForThePushups() = runBlocking {
        val s = study()
        dao.putPlanItem(s)
        val start = Instant.ofEpochMilli(now).atZone(zone).toLocalDate().atStartOfDay(zone).plusMinutes(s.startMinute.toLong()).toInstant().toEpochMilli()
        SleepEngine.start(app, now + 1_000L, nap = false)
        prefs("sleep").edit().putLong("wakeAt", start).commit()
        SleepEngine.markRinging(app)
        DayPlan.onStart(app, "s", start)
        assertNull("nothing was missed", dao.planned("s@${LocalDate.now(zone)}"))
        val b = SleepEngine.complete(app)
        assertTrue(DayPlan.goWaiting(app, b))
        assertEquals("FOCUS", dao.runningBlock()!!.blockType)
    }

    @Test fun nobodyGotUpTheBlockWasMissed() = runBlocking {
        val s = study()
        dao.putPlanItem(s)
        val day = LocalDate.now(zone)
        val start = day.atStartOfDay(zone).plusMinutes(s.startMinute.toLong()).toInstant().toEpochMilli()
        SleepEngine.start(app, now + 1_000L, nap = false)
        prefs("sleep").edit().putLong("wakeAt", start).commit()
        SleepEngine.markRinging(app)
        DayPlan.onStart(app, "s", start)
        assertFalse(DayPlan.goWaiting(app, SleepEngine.end(app, EndReason.ALARM_TIMEOUT)))
        assertNull(dao.runningBlock())
        assertNotNull(dao.planned("s@$day"))
    }

    @Test fun anEarlyEndSaysThatTheAlarmIsOffAndGivesItBack() = runBlocking {
        val at = now + 4 * 3_600_000L
        com.riziuzi.bamboo.notify.Notes.noAlarm(app, at)
        val n = shadowOf(nm).allNotifications.single()
        assertTrue(n.extras.getCharSequence(Notification.EXTRA_TITLE).toString().startsWith("No alarm at "))
        assertEquals("Set the alarm again", n.actions.single().title.toString())
        WakeReceiver().onReceive(app, shadowOf(n.actions.single().actionIntent).savedIntent)
        for (k in 0 until 60) { if (SleepEngine.state(app) != null) break; Thread.sleep(50) }
        assertEquals(at, SleepEngine.state(app)!!.wakeAtUtc)
    }

    @Test fun pushUpsByTouchTakeTheirTime() {
        val c = NoseCounter(2)
        assertEquals(3, c.touch(1_000)); assertEquals("too quick for a push-up", 3, c.touch(1_400)); assertEquals(4, c.touch(2_200))
    }
}
