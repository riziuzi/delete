package com.riziuzi.bamboo.focus

import android.app.Application
import android.content.Intent
import android.media.AudioManager
import androidx.test.core.app.ApplicationProvider
import com.riziuzi.bamboo.core.BlockStatus
import com.riziuzi.bamboo.data.BambooDb
import com.riziuzi.bamboo.phone.Touches
import com.riziuzi.bamboo.ui.CheckInActivity
import com.riziuzi.bamboo.web.Choices
import kotlinx.coroutines.runBlocking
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
import org.robolectric.android.controller.ServiceController
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.TimeUnit

/** A phone call or a restart in the middle of a check-in must not end the block (28 Dec 2026, "check every possibility"). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CheckInCallTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val audio get() = app.getSystemService(AudioManager::class.java)
    private val dao get() = BambooDb.get(app).dao()
    private var service: ServiceController<FocusService>? = null

    @Before fun setUp() {
        BambooDb.forgetAll()
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        Choices.set(app, "voicefree", true)
        CheckIns.shownKey = null; CheckIns.later = null; CheckIns.typed = null
    }

    @After fun tearDown() {
        audio.mode = AudioManager.MODE_NORMAL
        runCatching { service?.destroy() }
        ShadowLooper.idleMainLooper()
        BambooDb.forgetAll()
    }

    /** Lets the service work for [ms] of the phone's time; its database answers from another thread. */
    private fun pass(ms: Long) {
        var left = ms
        while (left > 0) {
            val step = minOf(left, 500L)
            ShadowLooper.idleMainLooper(step, TimeUnit.MILLISECONDS)
            Thread.sleep(12)
            left -= step
        }
        ShadowLooper.idleMainLooper()
    }

    /** Waits (in real time, for the database) until the page was opened. */
    private fun opened(): Intent? {
        repeat(150) { page()?.let { return it }; ShadowLooper.idleMainLooper(60, TimeUnit.MILLISECONDS); Thread.sleep(20) }
        return null
    }

    private fun page(): Intent? {
        var i = shadowOf(app).nextStartedActivity
        while (i != null) { if (i.component?.className == CheckInActivity::class.java.name) return i; i = shadowOf(app).nextStartedActivity }
        return null
    }

    private fun send(action: String, id: String?) {
        val i = Intent(app, FocusService::class.java).setAction(action).putExtra(FocusService.EXTRA_BLOCK, id).putExtra(FocusService.EXTRA_INDEX, 0)
        val s = service
        service = if (s == null) Robolectric.buildService(FocusService::class.java, i).create().startCommand(0, 1) else s.apply { get().onStartCommand(i, 0, 2) }
    }

    @Test fun theQuestionWaitsForTheEndOfACall() {
        val id = runBlocking { FocusEngine.start(app, 60) }
        audio.mode = AudioManager.MODE_IN_CALL
        send(FocusService.ACTION_BOUNDARY, id)
        pass(120_000)
        assertNull("nothing opens over a call", page())
        audio.mode = AudioManager.MODE_NORMAL
        pass(8_000)
        assertNotNull("it opens after the call", opened())
        assertEquals(BlockStatus.IN_PROGRESS.name, runBlocking { dao.block(id)!!.status })
    }

    @Test fun aCallThatInterruptsTheQuestionBringsItBack() {
        val id = runBlocking { FocusEngine.start(app, 60) }
        send(FocusService.ACTION_BOUNDARY, id)
        assertNotNull(opened())
        // The page is open, and then somebody calls: it makes room.
        CheckIns.shownKey = CheckIns.key(id, 0)
        audio.mode = AudioManager.MODE_RINGTONE
        CheckIns.later = CheckIns.key(id, 0)
        pass(30_000)
        assertNull(page())
        audio.mode = AudioManager.MODE_NORMAL
        pass(8_000)
        assertNotNull("asked again", opened())
        assertEquals(BlockStatus.IN_PROGRESS.name, runBlocking { dao.block(id)!!.status })
    }

    @Test fun anEndlessOnlineCallIsAnsweredByTypingAndNeverEndsTheBlock() {
        val id = runBlocking { FocusEngine.start(app, 60) }
        audio.mode = AudioManager.MODE_IN_COMMUNICATION
        send(FocusService.ACTION_BOUNDARY, id)
        pass(FocusService.ONLINE_MS + 3_000)
        assertNotNull("the page opens although the call goes on", opened())
        assertEquals(CheckIns.key(id, 0), CheckIns.typed)
        val b = runBlocking { dao.block(id)!! }
        assertEquals(BlockStatus.IN_PROGRESS.name, b.status)
        // Closed without a word: the call had the microphone, so the half hour counts.
        runBlocking { FocusEngine.onCheckIn(app, id, 0, Heard.Failed("CALL")) }
        assertEquals(1, runBlocking { dao.block(id)!!.completedSessions })
    }

    @Test fun aRestartInTheMiddleOfACheckInAsksAgain() {
        val id = runBlocking { FocusEngine.start(app, 60).also { FocusEngine.markAsked(app, it, 0) } }
        send(FocusService.ACTION_START, null)
        assertNotNull(opened())
        assertTrue(runBlocking { dao.active()!!.awaitingVoiceReply })
    }

    @Test fun answeringACallIsNoPickUp() {
        runBlocking { FocusEngine.start(app, 60) }
        send(FocusService.ACTION_START, null)
        pass(500)
        audio.mode = AudioManager.MODE_IN_CALL
        app.sendBroadcast(Intent(Intent.ACTION_USER_PRESENT))
        ShadowLooper.idleMainLooper()
        assertEquals(0, Touches.all(app).size)
        audio.mode = AudioManager.MODE_NORMAL
        app.sendBroadcast(Intent(Intent.ACTION_USER_PRESENT))
        ShadowLooper.idleMainLooper()
        assertEquals(1, Touches.all(app).size)
    }
}
