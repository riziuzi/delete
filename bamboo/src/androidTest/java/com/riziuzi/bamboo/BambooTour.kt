package com.riziuzi.bamboo

import android.Manifest
import android.graphics.Bitmap
import android.os.Build
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.riziuzi.bamboo.core.BlockStatus
import com.riziuzi.bamboo.core.EndReason
import com.riziuzi.bamboo.data.BambooDb
import com.riziuzi.bamboo.data.BlockRow
import com.riziuzi.bamboo.data.Letters
import com.riziuzi.bamboo.focus.FocusEngine
import com.riziuzi.bamboo.focus.FocusTiming
import com.riziuzi.bamboo.focus.Heard
import com.riziuzi.bamboo.ui.MainActivity
import com.riziuzi.bamboo.voice.FakeVoice
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream

/**
 * Walks the app on the CI emulator and saves a screenshot of every screen (pushed to the ci-output-bamboo
 * branch), and checks the focus block rules end to end through the real database and service.
 */
@RunWith(AndroidJUnit4::class)
class BambooTour {

    @get:Rule
    val permissions: GrantPermissionRule = if (Build.VERSION.SDK_INT >= 33) {
        GrantPermissionRule.grant(Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS)
    } else {
        GrantPermissionRule.grant(Manifest.permission.RECORD_AUDIO)
    }

    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private val instr get() = InstrumentationRegistry.getInstrumentation()
    private val ctx get() = instr.targetContext
    private val dao get() = BambooDb.get(ctx).dao()

    private fun shot(name: String, waitMs: Long = 800) {
        rule.waitForIdle()
        Thread.sleep(waitMs)
        val bmp: Bitmap = instr.uiAutomation.takeScreenshot() ?: return
        val dir = File(ctx.getExternalFilesDir(null), "screens").apply { mkdirs() }
        FileOutputStream(File(dir, "$name.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun tag(t: String) = rule.onNodeWithTag(t, useUnmergedTree = true)

    private fun waitFor(what: String, timeoutMs: Long = 40_000, check: suspend () -> Boolean) {
        val end = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < end) {
            if (runBlocking { check() }) return
            Thread.sleep(300)
        }
        throw AssertionError("Timed out waiting for: $what")
    }

    private fun latest(): BlockRow? = runBlocking { dao.latestBlock().first() }

    @After
    fun cleanUp() {
        FakeVoice.script = null
        FocusTiming.sessionMsOverride = null
        FocusTiming.listenMsOverride = null
        runBlocking { dao.runningBlock()?.let { FocusEngine.end(ctx, it.clientEventId, EndReason.APP_STOPPED) } }
    }

    @Test
    fun tour() {
        FocusTiming.sessionMsOverride = 15_000
        FocusTiming.listenMsOverride = 5_000
        FakeVoice.script = listOf(1_200L to "modern history")
        val coinsBefore = runBlocking { dao.coinBalance().first() }

        // Another test may have left a finished block's result card open: close it first.
        if (rule.onAllNodesWithTag("result-done", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()) {
            tag("result-done").performClick()
        }
        shot("01-grove")
        tag("length-pill").performClick()
        shot("02-length-sheet")
        tag("sheet-start").performClick()

        waitFor("the block to start") { dao.active() != null }
        shot("03-focus-running")

        waitFor("the first voice check to be answered") { (latest()?.completedSessions ?: 0) >= 1 }
        val afterFirst = latest()!!
        assertEquals(BlockStatus.IN_PROGRESS.name, afterFirst.status)
        val s = runBlocking { dao.sessionsOf(afterFirst.clientEventId) }
        assertEquals(1, s.size)
        assertEquals("Modern history", s[0].subjectTag)
        shot("04-after-first-check")

        // The student ends the block during session 2: session 1 counts, the block is PARTIAL.
        FakeVoice.script = null
        tag("end-block").performClick()
        shot("05-end-confirm")
        tag("confirm-end").performClick()
        waitFor("the block to end") { latest()?.status != BlockStatus.IN_PROGRESS.name }
        val ended = latest()!!
        assertEquals(BlockStatus.PARTIAL.name, ended.status)
        assertEquals(EndReason.STOPPED_BY_STUDENT.name, ended.endReason)
        assertEquals(1, ended.completedSessions)
        assertEquals(coinsBefore + 10, runBlocking { dao.coinBalance().first() })
        val kinds = runBlocking { dao.outbox() }.filter { it.clientEventId.startsWith(ended.clientEventId) }.map { it.kind }
        assertEquals(listOf(Letters.BLOCK_STARTED, Letters.SESSION_COMPLETED, Letters.BLOCK_ENDED), kinds)
        shot("06-result", 1200)

        tag("result-done").performClick()
        shot("07-grove-after")
        tag("tab-stats").performClick()
        shot("08-stats")
        tag("tab-mountain").performClick()
        shot("09-mountain")
        tag("tab-world").performClick()
        shot("10-world")
    }

    @Test
    fun silenceStopsTheBlockAndRepeatsDoNotCountTwice() = runBlocking {
        FocusTiming.sessionMsOverride = 600_000 // long, so the real alarm doesn't fire during this test
        val id = FocusEngine.start(ctx, 120)
        val first = FocusEngine.onCheckIn(ctx, id, 0, Heard.Words("polity", 900))
        assertNotNull(first)
        // The same answer arriving again (a retry) changes nothing.
        assertNull(FocusEngine.onCheckIn(ctx, id, 0, Heard.Words("polity", 900)))
        assertEquals(1, dao.block(id)!!.completedSessions)
        // A phone problem is not the student's fault: the session counts, without a subject.
        FocusEngine.onCheckIn(ctx, id, 1, Heard.Failed("NO_MIC"))
        assertEquals(2, dao.block(id)!!.completedSessions)
        // Silence at the third check stops the block at 2 of 4.
        FocusEngine.onCheckIn(ctx, id, 2, Heard.Silence)
        val b = dao.block(id)!!
        assertEquals(BlockStatus.PARTIAL.name, b.status)
        assertEquals(EndReason.NO_VOICE_REPLY.name, b.endReason)
        assertEquals(2, b.completedSessions)
        assertNull(dao.active())
        assertTrue(dao.sessionsOf(id).map { it.sessionIndex } == listOf(0, 1))
    }
}
