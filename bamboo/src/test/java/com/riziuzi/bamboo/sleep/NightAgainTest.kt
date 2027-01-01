package com.riziuzi.bamboo.sleep

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.riziuzi.bamboo.core.EndReason
import com.riziuzi.bamboo.data.BambooDb
import com.riziuzi.bamboo.data.PlanItem
import com.riziuzi.bamboo.plan.DayPlan
import com.riziuzi.bamboo.rest.Rest
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager
import org.robolectric.shadows.ShadowLooper
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** A night that was ended by hand and turned on again (T12 of the problem list): it has to run, and its alarm has to ring. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NightAgainTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val dao get() = BambooDb.get(app).dao()
    private val zone = ZoneId.systemDefault()
    private val now get() = System.currentTimeMillis()

    @Before fun setUp() { BambooDb.forgetAll(); ShadowAlarmManager.setCanScheduleExactAlarms(true); DayPlan.alarmsOff = false; com.riziuzi.bamboo.ui.shown = false }
    @After fun tearDown() { ShadowLooper.idleMainLooper(); BambooDb.forgetAll() }

    /** A night that began an hour ago and lasts seven and a half hours, and when it began. */
    private fun night(): Pair<PlanItem, Long> {
        val at = Instant.ofEpochMilli(now - 3_600_000L).atZone(zone)
        val n = PlanItem("n", "SLEEP_WAKE", at.hour * 60 + at.minute, 450, false, 0)
        val day: LocalDate = at.toLocalDate()
        return n to day.atStartOfDay(zone).plusMinutes(n.startMinute.toLong()).toInstant().toEpochMilli()
    }

    @Test fun endedByHandAndTurnedOnAgainItRuns() = runBlocking {
        val (n, start) = night()
        dao.putPlanItem(n)
        DayPlan.onStart(app, "n", start)
        assertNotNull(SleepEngine.state(app))
        SleepEngine.end(app, EndReason.STOPPED_BY_STUDENT)
        assertNull("the app does not begin it again by itself", DayPlan.openNight(app, dao.plan(), now))
        Rest.off(app)
        Rest.on(app)
        assertEquals("On brings it back", "n", DayPlan.openNight(app, dao.plan(), now)?.item?.id)
        DayPlan.onStart(app, "n", start)
        assertEquals("with the alarm of the plan", start + n.minutes * 60_000L, SleepEngine.state(app)!!.wakeAtUtc)
        SleepEngine.end(app, EndReason.STOPPED_BY_STUDENT)
        assertNull("ended once more, it stays ended", DayPlan.openNight(app, dao.plan(), now))
    }

    @Test fun afterThePushUpsItIsOver() = runBlocking {
        val (n, start) = night()
        dao.putPlanItem(n)
        DayPlan.onStart(app, "n", start)
        SleepEngine.complete(app)
        DayPlan.nightAgain(app)
        assertNull(DayPlan.openNight(app, dao.plan(), now))
    }

    /** T22: somebody whose sleep has exactly the times of the example plan of a new phone. */
    @Test fun theTimesOfTheExampleAreARealNightToo() = runBlocking {
        val n = PlanItem("starter-sleep", "SLEEP_WAKE", 23 * 60, 450, false, 0)
        val at = LocalDate.of(2026, 12, 29).atTime(23, 40).atZone(zone).toInstant().toEpochMilli()
        assertNotNull(DayPlan.openNight(app, listOf(n), at))
    }
}
