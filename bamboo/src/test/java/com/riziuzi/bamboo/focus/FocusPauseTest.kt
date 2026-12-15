package com.riziuzi.bamboo.focus

import com.riziuzi.bamboo.data.ActiveRow
import com.riziuzi.bamboo.data.BlockRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The countdown, the plant and the pause (F8, F12): what the focus screen shows, from the block's own numbers. */
class FocusPauseTest {
    private val half = 1_800_000L
    private val t0 = 1_000_000_000L

    private fun block(minutes: Int) = BlockRow(
        clientEventId = "b", queueId = null, blockType = "FOCUS", habitDay = "2026-12-15", slotBucket = "MORNING",
        plannedMinutes = minutes, targetSessions = if (minutes <= 0) 1 else (minutes + 29) / 30, completedSessions = 0,
        status = "IN_PROGRESS", endReason = null, startedAtUtc = t0, endedAtUtc = null, timezone = "UTC", sessionMs = half,
        schemaVersion = 1, ruleVersion = 2,
    )

    private fun active(endsAt: Long, index: Int = 0) = ActiveRow(blockId = "b", sessionIndex = index, sessionEndsAtUtc = endsAt, awaitingVoiceReply = false)

    @Test fun theTimerCountsDownTheWholeBlock() {
        val b = block(60)
        val now = t0 + 10 * 60_000L
        // Ten minutes into a 60-minute block: 50 minutes left on the big timer.
        assertEquals(50 * 60_000L, FocusEngine.shownMs(b, active(t0 + half), null, now))
        // In the second session (30 done, 10 more): 20 left.
        assertEquals(20 * 60_000L, FocusEngine.shownMs(b, active(t0 + 2 * half + 0, index = 1), null, t0 + half + 10 * 60_000L))
    }

    @Test fun aStopwatchCountsUp() {
        val b = block(0)
        assertEquals(12 * 60_000L, FocusEngine.shownMs(b, active(t0 + half), null, t0 + 12 * 60_000L))
    }

    @Test fun aPauseFreezesTheTimerAndThePlant() {
        val b = block(60)
        val pausedAt = t0 + 10 * 60_000L
        val pause = FocusEngine.Pause("b", leftMs = 20 * 60_000L, pausedAtUtc = pausedAt)
        val a = active(t0 + half)
        val early = FocusEngine.shownMs(b, a, pause, pausedAt + 60_000L)
        val late = FocusEngine.shownMs(b, a, pause, pausedAt + 9 * 60_000L)
        assertEquals(50 * 60_000L, early)
        assertEquals(early, late)
        assertEquals(FocusEngine.growth(b, a, pause, pausedAt + 60_000L), FocusEngine.growth(b, a, pause, pausedAt + 9 * 60_000L), 0f)
    }

    @Test fun aPauseEndsByItselfAfterTenMinutes() {
        val pause = FocusEngine.Pause("b", leftMs = 60_000L, pausedAtUtc = t0)
        assertFalse(pause.overdue(t0 + 9 * 60_000L))
        assertTrue(pause.overdue(t0 + FocusEngine.PAUSE_LIMIT_MS))
    }
}
