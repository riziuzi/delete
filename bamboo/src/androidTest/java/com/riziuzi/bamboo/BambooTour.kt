package com.riziuzi.bamboo

import android.Manifest
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.view.KeyEvent
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.riziuzi.bamboo.core.BlockStatus
import com.riziuzi.bamboo.core.BlockType
import com.riziuzi.bamboo.data.PlanItem
import com.riziuzi.bamboo.plan.DayPlan
import com.riziuzi.bamboo.desk.DeskCheck
import com.riziuzi.bamboo.desk.DeskTiming
import java.time.ZoneId
import java.time.ZonedDateTime
import com.riziuzi.bamboo.core.EndReason
import com.riziuzi.bamboo.data.BambooDb
import com.riziuzi.bamboo.data.BlockRow
import com.riziuzi.bamboo.data.Letters
import com.riziuzi.bamboo.focus.FocusEngine
import com.riziuzi.bamboo.focus.FocusService
import com.riziuzi.bamboo.focus.FocusTiming
import com.riziuzi.bamboo.focus.Heard
import com.riziuzi.bamboo.sleep.SleepEngine
import com.riziuzi.bamboo.sleep.SleepService
import com.riziuzi.bamboo.sleep.SleepTiming
import com.riziuzi.bamboo.data.SessionRow
import com.riziuzi.bamboo.data.WorldRow
import com.riziuzi.bamboo.ui.MainActivity
import com.riziuzi.bamboo.ui.OldHome
import com.riziuzi.bamboo.island.IslandDecor
import com.riziuzi.bamboo.island.IslandFrame
import com.riziuzi.bamboo.island.IslandGen
import com.riziuzi.bamboo.ui.IslandIntro
import com.riziuzi.bamboo.ui.IslandScene
import com.riziuzi.bamboo.ui.IslandScenes
import androidx.compose.ui.geometry.Offset
import com.riziuzi.bamboo.data.PlannedBlock
import com.riziuzi.bamboo.world.Checkpoint
import com.riziuzi.bamboo.world.ClimateEngine
import com.riziuzi.bamboo.world.ClimateSeen
import com.riziuzi.bamboo.sandbox.Sandbox
import com.riziuzi.bamboo.world.Weather
import com.riziuzi.bamboo.world.WorldEngine
import com.riziuzi.bamboo.world.WorldRules
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.withTimeout
import com.riziuzi.bamboo.voice.FakeVoice
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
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

    /** The tour walks the phone's own screens (the ones from before stay under Test › More tools); [FrontTour] walks the new ones. */
    @get:Rule(order = -1)
    val screens = object : org.junit.rules.ExternalResource() {
        override fun before() { OldHome.only = true }
        override fun after() { OldHome.only = false }
    }

    @get:Rule
    val permissions: GrantPermissionRule = if (Build.VERSION.SDK_INT >= 33) {
        GrantPermissionRule.grant(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA, Manifest.permission.POST_NOTIFICATIONS)
    } else {
        GrantPermissionRule.grant(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA)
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

    /**
     * Lets the app run for [ms] in step with real time. The check-in pop-up and the push-up screen are separate
     * screens with their own timers; the test clock only moves while the test advances it, so it is moved here
     * frame by frame (waiting for "idle" instead would spin a pop-up's timer to its end).
     */
    private fun pump(ms: Long) {
        val end = System.currentTimeMillis() + ms
        rule.waitUntil(ms + 10_000) { System.currentTimeMillis() >= end }
    }

    private fun pumpUntil(what: String, timeoutMs: Long = 40_000, check: suspend () -> Boolean) {
        try {
            rule.waitUntil(timeoutMs) { runBlocking { check() } }
        } catch (e: Throwable) {
            throw AssertionError("Timed out waiting for: $what", e)
        }
    }

    /** Pumps until the check-in pop-up shows its result (what was heard, subject and mood), if it gets there. */
    private fun pumpToCheckInResult() {
        runCatching {
            rule.waitUntil(15_000) {
                runCatching { rule.onAllNodesWithTag("checkin-text", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }.getOrDefault(false)
            }
        }
        pump(300)
    }

    /** A screenshot as it is right now, without waiting for the app to settle. */
    private fun rawShot(name: String) {
        val bmp: Bitmap = instr.uiAutomation.takeScreenshot() ?: return
        val dir = File(ctx.getExternalFilesDir(null), "screens").apply { mkdirs() }
        FileOutputStream(File(dir, "$name.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun waitFor(what: String, timeoutMs: Long = 40_000, check: suspend () -> Boolean) {
        val end = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < end) {
            if (runBlocking { check() }) return
            Thread.sleep(300)
        }
        throw AssertionError("Timed out waiting for: $what")
    }

    private fun latest(): BlockRow? = runBlocking { dao.latestBlock().first() }

    private fun has(t: String): Boolean =
        runCatching { rule.onAllNodesWithTag(t, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }.getOrDefault(false)

    /** The phone's Back button (works for sheets in their own window too). */
    private fun back() {
        instr.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        rule.waitForIdle()
    }

    /** Test blocks can become the grove's "last block": wait a moment for its result card, then close it. */
    private fun closeResultIfItComes(ms: Long = 2_000) {
        runCatching { rule.waitUntil(ms) { has("result-done") } }
        closeResultIfOpen()
    }

    private fun closeResultIfOpen() {
        rule.waitForIdle()
        if (has("result-done")) tag("result-done").performClick()
        if (has("seg-focus")) tag("seg-focus").performClick()
        rule.waitForIdle()
    }

    /** Two background pixels of the grove (top-left and bottom-right corners). */
    private fun groveColors(): List<Int> {
        val bmp = rule.onNodeWithTag("grove").captureToImage().asAndroidBitmap()
        return listOf(bmp.getPixel(2, 2), bmp.getPixel(bmp.width - 3, bmp.height - 3))
    }

    private fun assertSameColors(what: String, a: List<Int>, b: List<Int>) {
        a.zip(b).forEach { (x, y) ->
            val close = listOf(16, 8, 0).all { sh -> kotlin.math.abs(((x shr sh) and 0xFF) - ((y shr sh) and 0xFF)) <= 6 }
            assertTrue("$what: colour %08x became %08x".format(x, y), close)
        }
    }

    /**
     * Closes and reopens the screen the way Android does when it rebuilds the app's window. The test clock is held
     * still, so what is checked next is the very first frame after reopening (no time to fill in or flicker).
     */
    private fun reopen() {
        rule.mainClock.autoAdvance = false
        rule.activityRule.scenario.recreate()
    }

    private fun settle() {
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
    }

    @Before
    fun quietPlan() {
        // The day plan's alarms stay off in tests (a planned block must not start mid-test); the starter plan is
        // put back so the Schedule screenshots show Day 1.
        DayPlan.alarmsOff = true
        // "Open by itself" (display over other apps) is a special permission the gate needs before focus: grant it
        // the way a tester would in Settings, so starting a block doesn't stop at the gate.
        instr.uiAutomation.executeShellCommand("appops set ${ctx.packageName} SYSTEM_ALERT_WINDOW allow").close()
        IslandIntro.enabled = false
        IslandScenes.current = null
        runBlocking {
            dao.plan().forEach { dao.dropPlanItem(it.id) }
            ctx.getSharedPreferences("plan", android.content.Context.MODE_PRIVATE).edit().remove("lanterns").remove("goneDay").commit()
            DayPlan.seedIfNew(ctx)
            DayPlan.reschedule(ctx)
        }
    }

    /** The test rule's own view of Bamboo's screen: resumed, or not (it throws while it has lost track). */
    private fun ruleSeesResumed(): Boolean =
        runCatching { rule.activityRule.scenario.state == androidx.lifecycle.Lifecycle.State.RESUMED }.getOrDefault(false)

    /**
     * The push-up screen opens Bamboo again when it finishes, and Bamboo keeps that intent (setIntent). The test
     * rule only follows the screen while its intent is the one the rule launched it with, so it loses track and
     * still thinks the screen is half way back (started), and cannot close it. Delivering the rule's own launch
     * intent again (the same main/launcher intent) gives it back; then wait until the rule sees it resumed.
     */
    private fun bringMainToFront() {
        if (ruleSeesResumed()) return
        val main = Intent.makeMainActivity(android.content.ComponentName(ctx, MainActivity::class.java))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(main)
        runCatching { waitFor("Bamboo to be in front again", 10_000) { ruleSeesResumed() } }
    }

    @After
    fun cleanUp() {
        runCatching { bringMainToFront() }
        if (Sandbox.isOn(ctx)) Sandbox.forceOff(ctx)
        IslandScenes.current = null
        com.riziuzi.bamboo.text.Subjects.choose(ctx, null)
        DeskCheck.setWanted(ctx, false)
        DeskCheck.stop(ctx)
        DeskTiming.firstCheckMsOverride = null
        DeskTiming.gapMsOverride = null
        DeskTiming.noticeMsOverride = null
        DeskTiming.fakeSeen = null
        FakeVoice.script = null
        FocusTiming.sessionMsOverride = null
        FocusTiming.listenMsOverride = null
        FocusTiming.graceMsOverride = null
        SleepTiming.windDownMsOverride = null
        rule.mainClock.autoAdvance = true
        runBlocking {
            for (d in 0..6) {
                dao.deleteSessions("test-week-$d")
                dao.deleteBlock("test-week-$d")
            }
            listOf("f0", "f1", "f7", "f8").forEach { dao.deleteSessions("test-wx-$it") }
            dao.deleteBlocksLike("test-wx-")
            dao.deletePlannedLike("test-wx-")
            dao.clearClimate("test-world")
            ClimateSeen.setSeenThrough(ctx, LocalDate.now().minusDays(1).toString())
            if (dao.activeWorld()?.worldId == "test-world") dao.retireWorlds()
            dao.runningBlockOf("FOCUS")?.let { FocusEngine.end(ctx, it.clientEventId, EndReason.APP_STOPPED) }
            SleepEngine.end(ctx, EndReason.STOPPED_BY_STUDENT)
        }
    }

    @Test
    fun tour() {
        // 25-second sessions: long enough that the second check-in can't pop up while the tour ends the block.
        FocusTiming.sessionMsOverride = 25_000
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

        // At the 30-minute mark (25 s here) Utho's check-in pop-up opens and listens; the fake voice answers.
        pumpUntil("the check-in to open") { dao.active()?.awaitingVoiceReply == true }
        pump(2_000)
        rawShot("04-checkin-listening")
        pumpToCheckInResult()
        rawShot("05-checkin-result")
        pumpUntil("the first voice check to be answered") { (latest()?.completedSessions ?: 0) >= 1 }
        pump(1_500)
        val afterFirst = latest()!!
        assertEquals(BlockStatus.IN_PROGRESS.name, afterFirst.status)
        val s = runBlocking { dao.sessionsOf(afterFirst.clientEventId) }
        assertEquals(1, s.size)
        assertEquals("History", s[0].subjectTag)
        assertTrue(s[0].heardText.orEmpty().lowercase().contains("history"))
        shot("06-after-first-check", 1_500)

        // The student ends the block during session 2: session 1 counts, the block is PARTIAL.
        FakeVoice.script = null
        tag("end-block").performClick()
        shot("07-end-confirm")
        tag("confirm-end").performClick()
        waitFor("the block to end") { latest()?.status != BlockStatus.IN_PROGRESS.name }
        val ended = latest()!!
        assertEquals(BlockStatus.PARTIAL.name, ended.status)
        assertEquals(EndReason.STOPPED_BY_STUDENT.name, ended.endReason)
        assertEquals(1, ended.completedSessions)
        assertEquals(coinsBefore + 10, runBlocking { dao.coinBalance().first() })
        // The block is saved as ended a moment before its letter is written.
        fun kinds() = runBlocking { dao.outbox() }.filter { it.clientEventId.startsWith(ended.clientEventId) }.map { it.kind }
        waitFor("the letter about the end") { Letters.BLOCK_ENDED in kinds() }
        assertEquals(listOf(Letters.BLOCK_STARTED, Letters.SESSION_COMPLETED, Letters.BLOCK_ENDED), kinds())
        shot("08-result", 1200)

        // No bottom menu: everything else is in the side panel behind the top-left button.
        tag("result-done").performClick()
        shot("09-grove-after")
        tag("menu").performClick()
        shot("10-side-panel")
        tag("nav-stats").performScrollTo().performClick()
        shot("11-stats")
        tag("menu").performClick()
        tag("nav-mountain").performScrollTo().performClick()
        pumpUntil("the island", 30_000) { has("island-ready") }
        shot("12-mountain")
        tag("menu").performClick()
        tag("nav-world").performScrollTo().performClick()
        shot("13-world")

        // The day planner: Day 1 starts with the starter plan (night sleep with the wake-up, and one focus block).
        tag("menu").performClick()
        tag("nav-schedule").performScrollTo().performClick()
        shot("13a-schedule")
        assertEquals(2, runBlocking { dao.plan().size })
        tag("plan-add").performClick()
        shot("13b-schedule-add")
        tag("plan-save").performClick()
        shot("13c-schedule-after-add")

        // The permission gate, opened from the side panel to look at what Bamboo can use.
        tag("menu").performClick()
        tag("nav-permissions").performScrollTo().performClick()
        shot("13d-permissions")
        // Done is at the end of the page, under the navigation bar on a small screen: scroll to it first.
        tag("gate-done").performScrollTo().performClick()
        pumpUntil("the permissions page to close", 5_000) { !has("gate") }

        // Tags: add "Maths" with a colour and choose it from the grove's tag pill.
        tag("menu").performClick()
        tag("nav-grove").performScrollTo().performClick()
        tag("tag-pill").performClick()
        shot("13e-tags")
        tag("tag-new").performClick()
        tag("tag-name").performTextInput("Maths")
        shot("13f-new-tag")
        tag("tag-save").performClick()
        waitFor("the new tag to be saved", 5_000) { dao.activeTags().any { it.name == "Maths" } }
        rule.waitForIdle()
        tag("tags-list").performScrollToNode(hasTestTag("tag-Maths"))
        tag("tag-Maths").performClick()
        shot("13g-tag-chosen")
        assertEquals("Maths", com.riziuzi.bamboo.text.Subjects.chosen(ctx))

        // Try the check-in from the side panel: same pop-up, nothing saved.
        FakeVoice.script = listOf(1_200L to "polity padhi fundamental rights, mood accha hai")
        val sessionsBefore = runBlocking { dao.sessionsSince("2000-01-01").first().size }
        tag("menu").performClick()
        tag("nav-try-checkin").performScrollTo().performClick()
        pump(2_200)
        rawShot("14-try-checkin-listening")
        pumpToCheckInResult()
        rawShot("15-try-checkin-result")
        pump(4_000)
        assertEquals(sessionsBefore, runBlocking { dao.sessionsSince("2000-01-01").first().size })
        FakeVoice.script = null

        // Sleep: choose a night, then drag the running wind-down timer down to 5 seconds.
        SleepTiming.windDownMsOverride = 60_000
        tag("menu").performClick()
        tag("nav-grove").performScrollTo().performClick()
        tag("seg-sleep").performClick()
        shot("16-sleep-idle")
        // Since round 3 there is no sleep sheet: night or nap, the wake time on the tape, and Start sleep under it.
        tag("seg-night-sleep").performClick()
        shot("17-sleep-night")
        tag("start-sleep").performClick()
        waitFor("the sleep block to start") { SleepEngine.state(ctx) != null }
        shot("18-sleep-wind-down")
        tag("wind-down").performTouchInput { swipeLeft(durationMillis = 600) }
        waitFor("the wind-down to be shortened", 5_000) {
            SleepEngine.state(ctx)!!.windDownEndsAtUtc - System.currentTimeMillis() <= SleepEngine.MIN_LEFT_MS + 1_000
        }
        // The emulator screen stays on and unlocked: still using the phone after the wind-down is a pick-up (snap).
        val sleepId = SleepEngine.state(ctx)!!.blockId
        waitFor("the pick-up to be noticed", 20_000) { (dao.block(sleepId)?.lockBreachCount ?: 0) >= 1 }
        shot("19-sleep-in-use-noticed")

        // Drag the wake-up time down to 5 seconds: the real alarm rings and opens the push-up screen.
        tag("sleep-wake-at").performTouchInput { swipeLeft(durationMillis = 600) }
        pumpUntil("the alarm to ring", 40_000) { SleepEngine.state(ctx)?.ringing == true }
        pump(2_500)
        rawShot("20-pushup-gate")

        // "I'm waking up": one silent quiet minute, then it would ring again, bigger.
        SleepService.quiet(ctx)
        pumpUntil("the quiet minute to start", 5_000) { SleepEngine.state(ctx)?.quiet(System.currentTimeMillis()) == true }
        pump(2_000)
        rawShot("21-quiet-minute")
        SleepService.firstRep(ctx)
        pumpUntil("the first push-up to end the quiet minute", 5_000) { SleepEngine.state(ctx)?.quietUntilUtc == null }
        SleepService.done(ctx)
        pumpUntil("the sleep block to end") { latest()?.let { it.blockType == "SLEEP_WAKE" && it.status != BlockStatus.IN_PROGRESS.name } == true }
        val slept = latest()!!
        assertEquals(BlockStatus.COMPLETED.name, slept.status)
        assertEquals(EndReason.PUSHUPS_DONE.name, slept.endReason)
        assertTrue(slept.lockBreachCount >= 1)
        shot("22-sleep-result", 2_500)
    }

    /** Build 13 (handbook Ch 18.3): Start, Cancel (n) in the first seconds, then the calm end sheet. */
    @Test
    fun quickFocusLoopCancelsCleanlyAndEndsWithTheCalmSheet() {
        FocusTiming.sessionMsOverride = 600_000 // no check-in during this test
        FocusTiming.graceMsOverride = 60_000 // a slow emulator still has time to tap Cancel
        closeResultIfOpen()
        tag("length-pill").performClick()
        tag("sheet-start").performClick()
        waitFor("the block to start") { dao.active() != null }
        val id = runBlocking { dao.active()!!.blockId }
        pumpUntil("the Cancel button", 10_000) { has("cancel-grace") }
        shot("q1-focus-cancel-grace")

        // Cancel in the grace seconds: the block is gone as if it never started, nothing counted or waiting to send.
        tag("cancel-grace").performClick()
        waitFor("the block to be removed", 10_000) { dao.block(id) == null && dao.active() == null }
        assertTrue(runBlocking { dao.outbox() }.none { it.clientEventId.startsWith(id) })
        pumpUntil("the idle grove", 10_000) { has("start") && !has("countdown") }
        rawShot("q2-cancelled")
        assertTrue("no result card after a cancel", !has("result"))

        // After the grace: End block opens the calm sheet. Back and Keep going both keep the block running.
        FocusTiming.graceMsOverride = 0
        tag("start").performClick()
        waitFor("the second block to start") { dao.active() != null }
        pumpUntil("End block", 10_000) { has("end-block") }
        tag("end-block").performClick()
        pumpUntil("the end sheet", 5_000) { has("end-sheet") }
        shot("q3-end-sheet")
        back()
        pumpUntil("Back to close the end sheet", 5_000) { !has("end-sheet") }
        assertEquals(BlockStatus.IN_PROGRESS.name, latest()!!.status)
        tag("end-block").performClick()
        tag("keep-going").performClick()
        pumpUntil("Keep going to close the end sheet", 5_000) { !has("end-sheet") }
        assertEquals(BlockStatus.IN_PROGRESS.name, latest()!!.status)

        // End block: the result, then Back (= Done) brings the grove back, ready to start again.
        tag("end-block").performClick()
        tag("confirm-end").performClick()
        waitFor("the block to end") { latest()?.status != BlockStatus.IN_PROGRESS.name }
        assertEquals(EndReason.STOPPED_BY_STUDENT.name, latest()!!.endReason)
        pumpUntil("the result card", 10_000) { has("result") }
        shot("q4-result")
        back()
        pumpUntil("Back to close the result", 5_000) { !has("result") }
        tag("start").assertExists()
        shot("q5-ready-again")
    }

    /** Build 13 (handbook Ch 18.5): Back closes the top layer only — panel, editor, sheet, screen — then the grove. */
    @Test
    fun backStepsOneLayerAtATime() {
        closeResultIfOpen()
        // The side panel: Back closes it and the grove stays.
        tag("menu").performClick()
        pumpUntil("the side panel", 5_000) { has("menu-panel") }
        back()
        pumpUntil("Back to close the side panel", 5_000) { !has("menu-panel") }
        tag("grove").assertExists()

        // A screen from the panel with a sheet on it: Back closes the sheet, then goes back to the grove.
        tag("menu").performClick()
        tag("nav-schedule").performScrollTo().performClick()
        tag("plan-add").performClick()
        pumpUntil("the plan sheet", 5_000) { has("plan-sheet") }
        shot("b1-plan-sheet")
        back()
        pumpUntil("Back to close the plan sheet", 5_000) { !has("plan-sheet") }
        tag("schedule").assertExists()
        back()
        pumpUntil("Back to go to the grove", 5_000) { !has("schedule") && has("grove") }

        // Tags with the new-tag editor open: Back closes the editor and the sheet stays; the next Back closes the
        // sheet. The keyboard is put away first (Android gives the keyboard the first Back, and on a slow
        // emulator it can still be leaving when the next Back comes).
        tag("tag-pill").performClick()
        tag("tag-new").performClick()
        pumpUntil("the tag editor", 5_000) { has("tag-name") }
        shot("b2-tag-editor")
        rule.activityRule.scenario.onActivity { a ->
            androidx.core.view.WindowCompat.getInsetsController(a.window, a.window.decorView)
                .hide(androidx.core.view.WindowInsetsCompat.Type.ime())
        }
        pump(1_200)
        back()
        pumpUntil("Back to close the editor", 5_000) { !has("tag-name") }
        assertTrue("the tags sheet should still be open", has("tags-sheet"))
        back()
        pumpUntil("Back to close the tags sheet", 5_000) { !has("tags-sheet") }

        // The permissions page from the panel: Back closes it.
        tag("menu").performClick()
        tag("nav-permissions").performScrollTo().performClick()
        pumpUntil("the permissions page", 5_000) { has("gate") }
        back()
        pumpUntil("Back to close the permissions page", 5_000) { !has("gate") }
        tag("grove").assertExists()
        shot("b3-back-at-the-grove")
    }

    /** Build 13 (handbook Ch 18.8): reopening shows the same screen and colours from its first frame. */
    @Test
    fun reopeningKeepsTheScreenAndItsColours() {
        closeResultIfOpen()
        val idle = groveColors()
        reopen()
        tag("start").assertExists()
        rawShot("r1-reopened-idle-first-frame")
        settle()
        assertSameColors("idle grove after reopening", idle, groveColors())

        // The side panel stays open across a reopen.
        tag("menu").performClick()
        pumpUntil("the side panel", 5_000) { has("menu-panel") }
        reopen()
        tag("menu-panel").assertExists()
        settle()
        back()
        pumpUntil("Back to close the side panel", 5_000) { !has("menu-panel") }

        // A running block: the timer is there from the first frame, never the idle Start button.
        FocusTiming.sessionMsOverride = 600_000
        FocusTiming.graceMsOverride = 0
        runBlocking { FocusEngine.start(ctx, 60) }
        FocusService.start(ctx)
        pumpUntil("the running timer", 10_000) { has("countdown") }
        rule.waitForIdle()
        val focus = groveColors()
        reopen()
        tag("countdown").assertExists()
        tag("start").assertDoesNotExist()
        rawShot("r2-reopened-running-first-frame")
        settle()
        assertSameColors("running grove after reopening", focus, groveColors())
        tag("countdown").assertExists()
    }

    /**
     * Build 17 (handbook Ch 4 and 8): a test week fills seven plots on a mountain made from a fixed seed; the save
     * point gives the same mountain as reading every session again; tapping a plot opens its day; and the
     * mountain opens again at once.
     */
    @Test
    fun mountainComesFromTheSeedAndItsSavePoint() {
        closeResultIfOpen()
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val seed = 1234567L
        // Sessions per day for the last seven days; the fourth day is skipped (a bare plot).
        val perDay = listOf(1, 2, 3, 0, 2, 3, 1)
        runBlocking {
            perDay.forEachIndexed { d, n ->
                if (n == 0) return@forEachIndexed
                val day = today.minusDays(6L - d)
                val start = day.atTime(9, 0).atZone(zone).toInstant().toEpochMilli()
                val id = "test-week-$d"
                dao.insertBlock(
                    BlockRow(
                        clientEventId = id, queueId = null, blockType = "FOCUS", habitDay = day.toString(), slotBucket = "MORNING",
                        plannedMinutes = n * 30, targetSessions = n, completedSessions = n, status = BlockStatus.COMPLETED.name,
                        endReason = EndReason.ALL_SESSIONS_DONE.name, startedAtUtc = start, endedAtUtc = start + n * 1_800_000L,
                        timezone = zone.id, sessionMs = 1_800_000L, schemaVersion = 1, ruleVersion = 1,
                    ),
                )
                for (k in 0 until n) {
                    dao.insertSession(
                        SessionRow(
                            blockId = id, sessionIndex = k, subjectTag = null, heardText = null, cameraVerified = d == 5 && k == 0,
                            responseLatencyMs = null, coinsAwarded = 0, completedAtUtc = start + (k + 1) * 1_800_000L,
                            schemaVersion = 1, ruleVersion = 1,
                        ),
                    )
                }
            }
            // The world goes in last, so the whole week is there when it is first read.
            dao.replaceWorld(
                WorldRow(
                    worldId = "test-world", worldSeed = seed, status = "ACTIVE", firstDay = today.minusDays(6).toString(),
                    islandTier = 1, speciesTier = 1, checkpoint = Checkpoint.encode(Checkpoint.EMPTY),
                    checkpointAtUtc = 0L, createdAtUtc = System.currentTimeMillis(),
                ),
            )
        }
        // Today's test block can be the grove's newest "last block" (its end time is later today): close its result card.
        closeResultIfItComes()
        val world = runBlocking { withTimeout(20_000) { WorldEngine.flow(ctx).first { it.worldId == "test-world" && it.plots.size == 7 } } }
        assertEquals(perDay, world.plots.map { it.plants.size })
        assertEquals(6, world.today)
        assertTrue(world.plots.all { it.plants.isEmpty() || (it.plants.first().mother && it.plants.drop(1).none { p -> p.mother }) })
        assertEquals(WorldRules.GOLDEN, world.plots[5].plants.first().variety) // camera-verified grows golden

        // Settled days (up to two days ago) are in the save point now.
        val row = runBlocking { dao.activeWorld()!! }
        val saved = Checkpoint.decode(row.checkpoint)
        assertEquals(today.minusDays(2).toString(), saved.throughDay)
        assertEquals(setOf(0, 1, 2, 4), saved.plots.keys)
        assertEquals(8, saved.sessions) // 1 + 2 + 3 + 0 + 2: the save point knows what it holds
        // The save point gives the same mountain as reading every session again; the same seed, the same mountain.
        val fromLog = runBlocking { WorldEngine.build(row, Checkpoint.EMPTY, dao.daySessions(row.firstDay, today.toString()), today) }
        assertEquals(world, fromLog)
        assertEquals(world, runBlocking { withTimeout(20_000) { WorldEngine.flow(ctx).first { it.worldId == "test-world" } } })

        // The island, full screen: tap a planted plot from earlier this week and a label names its day; the Details
        // sheet then shows that plot.
        tag("menu").performClick()
        tag("nav-mountain").performScrollTo().performClick()
        pumpUntil("the side panel to close", 10_000) { !has("menu-panel") }
        pumpUntil("the island", 30_000) { has("island-ready") }
        shot("m0-island")
        val node = rule.onNodeWithTag("mountain-canvas").fetchSemanticsNode()
        val vw = node.size.width.toFloat()
        val vh = node.size.height.toFloat()
        val island = IslandGen.get(seed, world.capacity)
        val win = IslandFrame.fit(vw, vh)
        val k = IslandDecor.K * vw / win.w
        fun at(i: Int) = Offset(IslandFrame.sx(island.plots[i].x, win, vw), IslandFrame.sy(island, island.plots[i], win, vw) - 8f * k)
        // A planted plot well inside the screen (clear of the buttons at the top and the bottom).
        val pick = listOf(2, 1, 5, 4, 0).first { val p = at(it); p.x in 60f..(vw - 60f) && p.y in 260f..(vh - 320f) }
        rule.onNodeWithTag("mountain-canvas").performTouchInput { click(at(pick)) }
        val day = LocalDate.parse(world.plots[pick].day).format(DateTimeFormatter.ofPattern("EEE, d MMM", Locale.ENGLISH))
        pumpUntil("plot ${pick + 1}'s label ($day)", 5_000) {
            runCatching { tag("plot-bubble").assertTextContains(day, substring = true) }.isSuccess
        }
        shot("m1-island-plot-${pick + 1}", 300)
        // Pinch to zoom in (the sharp picture is painted when the island is still), drag around, double-tap back
        // out, tap again: the island stays open throughout.
        rule.onNodeWithTag("mountain-canvas").performTouchInput {
            pinch(center - Offset(60f, 0f), center - Offset(320f, 0f), center + Offset(60f, 0f), center + Offset(320f, 0f), 400)
        }
        pump(1_500)
        shot("m1b-zoomed-in", 300)
        rule.onNodeWithTag("mountain-canvas").performTouchInput { swipe(center, center + Offset(-220f, 260f), 300) }
        pump(1_200)
        rule.onNodeWithTag("mountain-canvas").performTouchInput {
            pinch(center - Offset(40f, 0f), center - Offset(260f, 0f), center + Offset(40f, 0f), center + Offset(260f, 0f), 300)
        }
        rule.onNodeWithTag("mountain-canvas").performTouchInput { swipe(center, center + Offset(150f, -120f), 200) }
        pump(2_000)
        rule.onNodeWithTag("mountain-canvas").performTouchInput { doubleClick(center) }
        pump(1_000)
        rule.onNodeWithTag("mountain-canvas").performTouchInput { click(center) }
        pump(800)
        assertTrue("the island is still open", has("mountain-canvas"))
        shot("m1c-back-out", 300)
        tag("details-handle").performClick()
        pumpUntil("the details", 5_000) { has("plot-detail") }
        pumpUntil("plot ${pick + 1} in the details", 5_000) {
            rule.onAllNodesWithText(day.uppercase(Locale.ENGLISH), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
        shot("m2-details")
        back()
        pumpUntil("the details to close", 5_000) { !has("details") }
        tag("menu").performClick()
        pumpUntil("the mountain line in the side panel", 5_000) { has("nav-mountain-sub") }
        shot("m3-side-panel")

        // Back to the grove, then the mountain again: it is there from the first frames (no waiting).
        tag("nav-grove").performScrollTo().performClick()
        rule.waitForIdle()
        tag("menu").performClick()
        rule.waitForIdle()
        rule.mainClock.autoAdvance = false
        tag("nav-mountain").performScrollTo().performClick()
        rule.mainClock.advanceTimeByFrame()
        rule.mainClock.advanceTimeByFrame()
        assertTrue("the mountain should be there at once", has("mountain-canvas"))
        settle()
    }

    @Test
    fun weatherFollowsTheHabitsAndCatchesUpTheSameWay() {
        closeResultIfOpen()
        // The weather table the app makes is the same as the one the update from build 20 makes.
        fun columns(c: android.database.Cursor) = c.use {
            buildList { while (it.moveToNext()) add("${it.getString(1)} ${it.getString(2)} ${it.getInt(3)} ${it.getInt(5)}") }.sorted()
        }
        val real = columns(BambooDb.get(ctx).openHelper.readableDatabase.query("PRAGMA table_info(`daily_climate_log`)"))
        val scratch = android.database.sqlite.SQLiteDatabase.create(null).let { db ->
            db.execSQL(BambooDb.CLIMATE_TABLE_SQL)
            columns(db.rawQuery("PRAGMA table_info(`daily_climate_log`)", null)).also { db.close() }
        }
        assertEquals(real, scratch)

        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val first = today.minusDays(8)
        fun day(i: Int) = first.plusDays(i.toLong())
        fun at(d: LocalDate, h: Int, m: Int = 0) = d.atTime(h, m).atZone(zone).toInstant().toEpochMilli()
        fun dayOf(utc: Long) = java.time.Instant.ofEpochMilli(utc).atZone(zone).toLocalDate().toString()
        val night = 450 * 60_000L
        fun sleep(
            id: String, wakeAt: Long, status: BlockStatus, reason: EndReason, delay: Int? = null,
            pickUps: Int = 0, kept: Double = 1.0, queueId: String? = null,
        ): BlockRow {
            val start = wakeAt - night
            val end = if (kept < 1.0) start + (night * kept).toLong() else wakeAt + (delay ?: 0) * 1000L
            return BlockRow(
                clientEventId = "test-wx-$id", queueId = queueId, blockType = "SLEEP_WAKE", habitDay = dayOf(start), slotBucket = "NIGHT",
                plannedMinutes = 450, targetSessions = 1, completedSessions = if (status == BlockStatus.COMPLETED) 1 else 0,
                status = status.name, endReason = reason.name, startedAtUtc = start, endedAtUtc = end, timezone = zone.id,
                sessionMs = night, wakeDelaySeconds = delay, lockBreachCount = pickUps, schemaVersion = 1, ruleVersion = 1,
            )
        }
        fun focus(id: String, d: LocalDate, done: Int, target: Int, status: BlockStatus) = BlockRow(
            clientEventId = "test-wx-$id", queueId = null, blockType = "FOCUS", habitDay = d.toString(), slotBucket = "MORNING",
            plannedMinutes = target * 30, targetSessions = target, completedSessions = done, status = status.name,
            endReason = EndReason.ALL_SESSIONS_DONE.name, startedAtUtc = at(d, 9), endedAtUtc = at(d, 9) + target * 1_800_000L,
            timezone = zone.id, sessionMs = 1_800_000L, schemaVersion = 1, ruleVersion = 1,
        )
        fun planned(id: String, type: String, startUtc: Long, minutes: Int, target: Int) = PlannedBlock(
            id = id, blockType = type, habitDay = dayOf(startUtc), slotBucket = "MORNING", plannedStartUtc = startUtc,
            plannedEndUtc = startUtc + minutes * 60_000L, targetSessions = target, timezone = zone.id, createdAtUtc = startUtc,
        )
        // This morning's wake-up: halfway between midnight and now, so it is always today and already past.
        val todayWake = at(today, 0) + (System.currentTimeMillis() - at(today, 0)) / 2
        val week = listOf(
            sleep("s0", at(day(0), 6, 30), BlockStatus.COMPLETED, EndReason.PUSHUPS_DONE, delay = 60),
            focus("f0", day(0), 4, 4, BlockStatus.COMPLETED),
            sleep("s1", at(day(1), 6, 30), BlockStatus.COMPLETED, EndReason.PUSHUPS_DONE, delay = 720, pickUps = 1),
            focus("f1", day(1), 2, 4, BlockStatus.PARTIAL),
            sleep("s2", at(day(2), 6, 30), BlockStatus.MISSED, EndReason.ALARM_TIMEOUT, delay = 1200),
            focus("f2", day(2), 0, 4, BlockStatus.MISSED),
            sleep("s5", at(day(5), 6, 30), BlockStatus.MISSED, EndReason.STOPPED_BY_STUDENT, kept = 0.5),
            focus("f5", day(5), 0, 2, BlockStatus.MISSED),
            sleep("s6", at(day(6), 6, 30), BlockStatus.MISSED, EndReason.ALARM_TIMEOUT, delay = 1200, pickUps = 4),
            focus("f6", day(6), 0, 2, BlockStatus.MISSED),
            sleep("s7", at(day(7), 6, 30), BlockStatus.COMPLETED, EndReason.PUSHUPS_DONE, delay = 30, queueId = "test-wx-plan-sleep@${day(6)}"),
            focus("f7", day(7), 4, 4, BlockStatus.COMPLETED),
            // Today: the alarm was not answered (frost), both focus sessions done (rain), a still night (cool).
            sleep("s8", todayWake, BlockStatus.MISSED, EndReason.ALARM_TIMEOUT, delay = 1200),
            focus("f8", today, 2, 2, BlockStatus.COMPLETED),
        )
        runBlocking {
            // Only this test's records on these days (other tests leave finished blocks behind today).
            dao.deleteFinishedBlocksFrom(day(0).minusDays(1).toString())
            dao.deletePlannedFrom(day(0).minusDays(1).toString())
            dao.clearClimate("test-world")
            week.forEach { dao.insertBlock(it) }
            // Plants on the plots for the sessions done, so the mountain looks lived in.
            week.filter { it.blockType == "FOCUS" }.forEach { b ->
                for (k in 0 until b.completedSessions) {
                    dao.insertSession(
                        SessionRow(
                            blockId = b.clientEventId, sessionIndex = k, subjectTag = null, heardText = null, responseLatencyMs = null,
                            coinsAwarded = 0, completedAtUtc = b.startedAtUtc + (k + 1) * 1_800_000L, schemaVersion = 1, ruleVersion = 1,
                        ),
                    )
                }
            }
            dao.putPlanned(planned("test-wx-plan-sleep@${day(2)}", "SLEEP_WAKE", at(day(2), 23), 450, 1))
            dao.putPlanned(planned("test-wx-plan-focus@${day(3)}", "FOCUS", at(day(3), 9), 120, 4))
            dao.putPlanned(planned("test-wx-plan-sleep@${day(6)}", "SLEEP_WAKE", at(day(6), 23), 450, 1))
        }
        // Today's blocks are new "last blocks": close the grove's result card if it comes up for them.
        closeResultIfItComes()
        val expected = listOf(
            listOf(Weather.SUNNY, Weather.RAIN, Weather.COOL_NIGHT),
            listOf(Weather.CLOUDY, Weather.DRIZZLE, Weather.WARM_NIGHT),
            listOf(Weather.FROST, Weather.DROUGHT, Weather.COOL_NIGHT),
            listOf(Weather.HARD_FROST, Weather.FAMINE, Weather.ENDLESS_SUN),
            listOf(Weather.CALM, Weather.CALM, Weather.CALM),
            listOf(Weather.HARD_FROST, Weather.FAMINE, Weather.WARM_NIGHT),
            listOf(Weather.DEEP_FREEZE, Weather.DISEASE, Weather.ENDLESS_SUN),
            listOf(Weather.SUNNY, Weather.RAIN, Weather.COOL_NIGHT),
            listOf(Weather.DEEP_FREEZE, Weather.RAIN, Weather.COOL_NIGHT),
        )

        // A week away: opening the app on day 3, day 6 and today steps through the days in order, and gives exactly
        // what working out every day from scratch gives; so does opening it only today.
        runBlocking {
            val full = ClimateEngine.compute(ctx, first.toString(), today.minusDays(2))
            assertEquals(expected.take(7), full.map { it.all })
            assertEquals(2, ClimateEngine.settle(ctx, "test-world", first.toString(), day(3)).size)
            assertEquals(5, ClimateEngine.settle(ctx, "test-world", first.toString(), day(6)).size)
            val stepped = ClimateEngine.settle(ctx, "test-world", first.toString(), today)
            assertEquals(full, stepped)
            dao.clearClimate("test-world")
            assertEquals(full, ClimateEngine.settle(ctx, "test-world", first.toString(), today))
            val rows = dao.climateDays("test-world")
            assertEquals((0..6).map { day(it).toString() }, rows.map { it.habitDay })
            assertEquals("DEEP_FREEZE,DISEASE,ENDLESS_SUN", rows.last().outcome)
            assertEquals("3,3,1", rows.last().stress)
            // The weather log checks itself: a changed record behind a saved day is worked out again, and back.
            val f2 = dao.block("test-wx-f2")!!
            dao.updateBlock(f2.copy(completedSessions = 4, status = BlockStatus.COMPLETED.name))
            assertEquals(Weather.RAIN, ClimateEngine.settle(ctx, "test-world", first.toString(), today)[2].rain)
            dao.updateBlock(f2)
            assertEquals(full, ClimateEngine.settle(ctx, "test-world", first.toString(), today))

            // Last seen the day before the week began: the mountain will show the eight days missed.
            ClimateSeen.setSeenThrough(ctx, first.minusDays(1).toString())
            dao.replaceWorld(
                WorldRow(
                    worldId = "test-world", worldSeed = 1234567L, status = "ACTIVE", firstDay = first.toString(),
                    islandTier = 1, speciesTier = 1, checkpoint = Checkpoint.encode(Checkpoint.EMPTY),
                    checkpointAtUtc = 0L, createdAtUtc = System.currentTimeMillis(),
                ),
            )
        }
        // The live weather (saved days plus the last two worked out live) is the same as from scratch.
        val live = runBlocking { withTimeout(20_000) { ClimateEngine.flow(ctx).first { it.worldId == "test-world" && it.days.size == 9 } } }
        assertEquals(expected, live.days.map { it.all })
        assertEquals(runBlocking { ClimateEngine.compute(ctx, first.toString(), today) }, live.days)

        tag("menu").performClick()
        tag("nav-mountain").performScrollTo().performClick()
        pumpUntil("the side panel to close", 10_000) { !has("menu-panel") }
        pumpUntil("the welcome-back line", 10_000) {
            runCatching { tag("island-line").assertTextContains("You were away", substring = true) }.isSuccess
        }
        pumpUntil("the frosty island", 30_000) { has("island-ready") }
        shot("w0-island-frost")
        tag("island-line").performClick()
        pumpUntil("the catch-up card", 10_000) { has("catch-up") }
        rule.onNodeWithTag("catch-up-title", useUnmergedTree = true).assertTextEquals("8 days went by")
        shot("w1-catch-up")
        tag("mountain-list").performScrollToNode(hasTestTag("catch-up-done"))
        tag("catch-up-done").performClick()
        pumpUntil("the catch-up card to go", 5_000) { !has("catch-up") }
        assertEquals(today.minusDays(1).toString(), ClimateSeen.seenThrough(ctx))
        tag("mountain-list").performScrollToNode(hasTestTag("weather"))
        rule.onNodeWithTag("weather-headline", useUnmergedTree = true).assertTextEquals("Deep freeze on your mountain")
        shot("w2-weather-card")

        // Later today the student wakes on time but keeps picking the phone up, and skips focus: sun, drought, heat.
        runBlocking {
            dao.updateBlock(sleep("s8", todayWake, BlockStatus.COMPLETED, EndReason.PUSHUPS_DONE, delay = 40, pickUps = 4))
            dao.updateBlock(focus("f8", today, 0, 2, BlockStatus.MISSED))
        }
        pumpUntil("the weather to change", 10_000) {
            runCatching {
                rule.onNodeWithTag("weather-headline", useUnmergedTree = true).assertTextEquals("Disease and endless sun on your mountain")
            }.isSuccess
        }
        shot("w3-weather-card-dry")
        back()
        pumpUntil("the details to close", 5_000) { !has("details") }
        pumpUntil("the dry island", 30_000) { has("island-ready") }
        shot("w4-island-drought")
    }

    /** Waits for the Test screen to show Test mode [on]; if it does not, says why (the screen's message, a running block). */
    private fun waitForTestMode(on: Boolean) {
        val want = if (on) "Test mode is on" else "Test mode is off"
        try {
            rule.waitUntil(20_000) { runCatching { rule.onNodeWithTag("test-mode-title", useUnmergedTree = true).assertTextEquals(want) }.isSuccess }
        } catch (e: Throwable) {
            val problem = runCatching {
                rule.onNodeWithTag("test-problem", useUnmergedTree = true).fetchSemanticsNode()
                    .config[androidx.compose.ui.semantics.SemanticsProperties.Text].joinToString()
            }.getOrNull()
            val running = runBlocking { BambooDb.realDb(ctx).dao().runningBlock() }
            throw AssertionError(
                "Test mode did not become ${if (on) "on" else "off"} (isOn=${Sandbox.isOn(ctx)}); message: $problem; " +
                    "running real block: ${running?.blockType} ${running?.endReason} ${running?.clientEventId}",
                e,
            )
        }
    }

    @Test
    fun testModeUsesAPracticeCopyAndMovesTime() {
        closeResultIfOpen()
        // Nothing may run while switching: end what an earlier test may have left running.
        runBlocking {
            dao.runningBlockOf("FOCUS")?.let { FocusEngine.end(ctx, it.clientEventId, EndReason.APP_STOPPED) }
            SleepEngine.end(ctx, EndReason.STOPPED_BY_STUDENT)
        }
        val realBefore = runBlocking { BambooDb.realDb(ctx).dao().let { it.blocksBetween("0000-01-01", "9999-12-31").size to it.coinBalance().first() } }
        tag("menu").performClick()
        tag("nav-test").performScrollTo().performClick()
        pumpUntil("the side panel to close", 10_000) { !has("menu-panel") }
        rule.onNodeWithTag("test-mode-title", useUnmergedTree = true).assertTextEquals("Test mode is off")
        shot("t0-test-off")

        // A new empty practice copy: the screen is rebuilt on the copy, with the TEST tag at the top.
        tag("test-new-empty").performClick()
        waitForTestMode(true)
        assertTrue(Sandbox.isOn(ctx))
        assertTrue(has("test-badge"))
        pumpUntil("day 1 of the practice copy", 10_000) {
            runCatching { rule.onNodeWithTag("test-day", useUnmergedTree = true).assertTextEquals("Day 1 of 105") }.isSuccess
        }

        // A month of good habits.
        tag("test-list").performScrollToNode(hasTestTag("preset-good"))
        tag("preset-good").performClick()
        tag("test-list").performScrollToNode(hasTestTag("make-history"))
        tag("history-30").performClick()
        tag("make-history").performClick()
        tag("test-list").performScrollToNode(hasTestTag("test-day"))
        pumpUntil("day 30 of the practice copy", 20_000) {
            runCatching { rule.onNodeWithTag("test-day", useUnmergedTree = true).assertTextEquals("Day 30 of 105") }.isSuccess
        }
        // A night and a focus block for each of the 29 days before today (written just after the new world, so wait).
        pumpUntil("the made-up days", 20_000) { dao.blocksBetween("0000-01-01", "9999-12-31").size == 58 }
        val made = runBlocking { dao.blocksBetween("0000-01-01", "9999-12-31") }
        assertEquals(58, made.size)
        // Every day with a finished session has its plot planted, even though the mountain was already open.
        val planted = made.filter { it.blockType == "FOCUS" && it.completedSessions > 0 }.map { it.habitDay }.distinct().size
        pumpUntil("$planted plots planted", 20_000) {
            runCatching { rule.onNodeWithTag("test-totals", useUnmergedTree = true).assertTextContains("$planted plots planted", substring = true) }.isSuccess
        }
        shot("t1-test-month-made")

        // Last night and two sessions today, by hand.
        tag("test-list").performScrollToNode(hasTestTag("add-night"))
        tag("pickups-2").performClick()
        tag("add-night").performClick()
        pumpUntil("last night to be added", 10_000) { dao.blocksBetween("0000-01-01", "9999-12-31").size == 59 }
        tag("add-session").performClick()
        pumpUntil("a session to be added", 10_000) { dao.blocksBetween("0000-01-01", "9999-12-31").size == 60 }
        tag("add-camera-session").performClick()
        pumpUntil("today's records", 10_000) { dao.blocksBetween("0000-01-01", "9999-12-31").size == 61 }
        shot("t2-test-today-added")
        tag("test-list").performScrollToNode(hasTestTag("look-mountain"))
        tag("look-mountain").performClick()
        pumpUntil("the mountain", 10_000) { has("mountain-canvas") }
        assertTrue(has("test-badge"))
        pumpUntil("the island", 30_000) { has("island-ready") }
        shot("t3-test-mountain")
        tag("details-handle").performClick()
        pumpUntil("the details", 5_000) { has("mountain-list") }
        tag("mountain-list").performScrollToNode(hasTestTag("weather"))
        shot("t4-test-weather")
        back()
        pumpUntil("the details to close", 5_000) { !has("details") }

        // A week goes by with poor habits: the mountain moves on 7 days and shows the week it missed.
        tag("test-badge").performClick()
        pumpUntil("the Test screen", 10_000) { has("test-time") || has("test-mode") }
        tag("test-list").performScrollToNode(hasTestTag("preset-struggling"))
        tag("preset-struggling").performClick()
        tag("test-list").performScrollToNode(hasTestTag("move-7"))
        tag("move-7").performClick()
        tag("test-list").performScrollToNode(hasTestTag("test-day"))
        pumpUntil("day 37 of the practice copy", 20_000) {
            runCatching { rule.onNodeWithTag("test-day", useUnmergedTree = true).assertTextEquals("Day 37 of 105") }.isSuccess
        }
        tag("look-mountain").performClick()
        pumpUntil("the welcome-back line", 10_000) { has("island-line") }
        tag("island-line").performClick()
        pumpUntil("the catch-up card", 10_000) { has("catch-up") }
        rule.onNodeWithTag("catch-up-title", useUnmergedTree = true).assertTextEquals("7 days went by")
        // Each day's weather in the card is what working the days out from scratch gives (not days read before they were made).
        val copyWorld = runBlocking { dao.activeWorld()!! }
        val fromScratch = runBlocking { ClimateEngine.compute(ctx, copyWorld.firstDay, LocalDate.now()) }
        for (k in 1..7) {
            val d = fromScratch.first { it.day == LocalDate.now().minusDays(k.toLong()).toString() }
            pumpUntil("the weather of ${d.day} in the catch-up card", 10_000) {
                runCatching { rule.onNodeWithTag("catch-up-${d.day}", useUnmergedTree = true).assertTextEquals(com.riziuzi.bamboo.ui.summary(d)) }.isSuccess
            }
        }
        shot("t5-test-week-later")
        back()
        pumpUntil("the details to close", 5_000) { !has("details") }
        tag("menu").performClick()
        tag("nav-stats").performScrollTo().performClick()
        pumpUntil("the side panel to close", 10_000) { !has("menu-panel") }
        shot("t6-test-analytics")
        tag("menu").performClick()
        pumpUntil("the Test line in the side panel", 5_000) { has("nav-test-sub") }
        shot("t7-test-side-panel")

        // Scenes: the island in each weather and time of day, one tap each; the real weather comes back after.
        tag("nav-test").performScrollTo().performClick()
        pumpUntil("the side panel to close", 10_000) { !has("menu-panel") }
        for (s in IslandScene.entries) {
            tag("test-list").performScrollToNode(hasTestTag(s.tag))
            tag(s.tag).performClick()
            pumpUntil("the ${s.label} scene", 30_000) { has("scene-chip") && has("island-ready") }
            assertEquals(s, IslandScenes.current)
            shot("s-${s.ordinal}-${s.name.lowercase()}", 1_500)
            tag("menu").performClick()
            tag("nav-test").performScrollTo().performClick()
            pumpUntil("the side panel to close", 10_000) { !has("menu-panel") }
        }
        tag("test-list").performScrollToNode(hasTestTag("scene-live"))
        tag("scene-live").performClick()
        pumpUntil("the real weather", 30_000) { !has("scene-chip") && has("island-ready") }
        assertEquals(null, IslandScenes.current)
        tag("menu").performClick()

        // Back to the real data: nothing in it changed.
        tag("nav-test").performScrollTo().performClick()
        pumpUntil("the side panel to close", 10_000) { !has("menu-panel") }
        tag("test-list").performScrollToNode(hasTestTag("test-leave"))
        tag("test-leave").performClick()
        waitForTestMode(false)
        assertTrue(!Sandbox.isOn(ctx))
        assertTrue(!has("test-badge"))
        val realAfter = runBlocking { dao.let { it.blocksBetween("0000-01-01", "9999-12-31").size to it.coinBalance().first() } }
        assertEquals(realBefore, realAfter)
        assertTrue(has("test-resume")) // the practice copy is kept for next time
        shot("t8-test-back-to-real")
    }

    @Test
    fun deskCheckMarksSessionsCameraVerified() = runBlocking {
        FocusTiming.sessionMsOverride = 25_000
        FocusTiming.listenMsOverride = 5_000
        FakeVoice.script = listOf(1_200L to "polity")
        DeskTiming.firstCheckMsOverride = 2_000
        DeskTiming.noticeMsOverride = 500
        DeskTiming.gapMsOverride = 4_000
        // The CI emulator has no camera (its emulated one crashed the emulator), so the first check is "not seen".
        DeskTiming.fakeSeen = false
        // Started while Bamboo is on screen, as the Start button does (Android's rule for the camera).
        val id = FocusEngine.start(ctx, 60) // two sessions, so the block is still running after the first
        FocusService.start(ctx)
        assertTrue(DeskCheck.start(ctx, id))
        pumpUntil("the first desk check to finish", 30_000) { DeskCheck.log(ctx).isNotEmpty() }
        val first = DeskCheck.log(ctx).first().result
        assertTrue("first check result was $first", first in listOf("yes", "no", "dark", "error"))
        // From now on the student is "seen", so this session counts as camera-verified.
        DeskTiming.fakeSeen = true
        pumpUntil("a desk check that sees the student", 20_000) { DeskCheck.log(ctx).any { it.result == "yes" } }
        rawShot("desk-01-running")
        pumpUntil("the first session to be answered", 60_000) { (dao.block(id)?.completedSessions ?: 0) >= 1 }
        val s = dao.sessionsOf(id)
        assertEquals(1, s.size)
        assertTrue("session should be camera-verified", s[0].cameraVerified)
        assertEquals(id, DeskCheck.blockId(ctx))
        FocusEngine.end(ctx, id, EndReason.STOPPED_BY_STUDENT)
        assertNull(DeskCheck.blockId(ctx))
    }

    @Test
    fun plannedBlockStartsByItself() = runBlocking {
        FocusTiming.sessionMsOverride = 600_000 // long, so no check-in comes during this test
        dao.plan().forEach { dao.dropPlanItem(it.id) }
        // A 30-minute focus block at the next whole minute at least 20 seconds away.
        val at = ZonedDateTime.now(ZoneId.systemDefault()).plusSeconds(20).withSecond(0).withNano(0).plusMinutes(1)
        dao.putPlanItem(PlanItem("test-plan", BlockType.FOCUS.name, at.hour * 60 + at.minute, 30, false, System.currentTimeMillis()))
        DayPlan.alarmsOff = false
        DayPlan.reschedule(ctx)
        waitFor("the planned block to start by itself", 150_000) {
            dao.runningBlockOf("FOCUS")?.queueId?.startsWith("test-plan@") == true
        }
        val b = dao.runningBlockOf("FOCUS")!!
        assertEquals(1, b.targetSessions)
        assertNotNull(dao.planned(b.queueId!!))
        DayPlan.alarmsOff = true
        dao.dropPlanItem("test-plan")
    }

    @Test
    fun sleepCountsPickUpsOnlyAfterWindDownAndBeforeTheAlarm() = runBlocking {
        SleepTiming.windDownMsOverride = 60_000
        SleepEngine.start(ctx, System.currentTimeMillis() + 3_600_000, nap = false)
        assertNull(SleepEngine.breach(ctx)) // still winding down
        SleepEngine.end(ctx, EndReason.STOPPED_BY_STUDENT)

        SleepTiming.windDownMsOverride = 0
        val id = SleepEngine.start(ctx, System.currentTimeMillis() + 3_600_000, nap = true)
        assertEquals(1, SleepEngine.breach(ctx))
        SleepEngine.markRinging(ctx)
        assertNull(SleepEngine.breach(ctx)) // not while the alarm rings
        val done = SleepEngine.complete(ctx)!!
        assertEquals(id, done.clientEventId)
        assertEquals(BlockStatus.COMPLETED.name, done.status)
        assertEquals(1, done.lockBreachCount)
        assertNull(SleepEngine.state(ctx))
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
