package com.riziuzi.bamboo.focus

import android.content.Context
import android.content.pm.ApplicationInfo
import com.riziuzi.bamboo.core.BlockStatus
import com.riziuzi.bamboo.core.BlockType
import com.riziuzi.bamboo.core.EndReason
import com.riziuzi.bamboo.core.Ids
import com.riziuzi.bamboo.core.Rules
import com.riziuzi.bamboo.data.ActiveRow
import com.riziuzi.bamboo.data.BambooDb
import com.riziuzi.bamboo.data.BlockRow
import com.riziuzi.bamboo.data.CoinRow
import com.riziuzi.bamboo.data.Letters
import com.riziuzi.bamboo.data.SessionRow
import java.time.ZoneId

/** Test hooks (debug builds only): shorter sessions and listening so the emulator tour runs in seconds. */
object FocusTiming {
    @Volatile var sessionMsOverride: Long? = null
    @Volatile var listenMsOverride: Long? = null
    @Volatile var graceMsOverride: Long? = null

    private fun debuggable(ctx: Context) = (ctx.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0

    fun graceMs(ctx: Context): Long = graceMsOverride?.takeIf { debuggable(ctx) } ?: Rules.CANCEL_GRACE_MS

    fun sessionMs(ctx: Context): Long =
        sessionMsOverride?.takeIf { debuggable(ctx) } ?: (Rules.SESSION_MINUTES * 60_000L)

    fun listenMs(ctx: Context): Long = listenMsOverride?.takeIf { debuggable(ctx) } ?: Rules.LISTEN_MS
}

/** What a check-in produced. */
sealed interface Heard {
    /**
     * The student answered (spoken, or typed in the check-in). [subject] is the tag it was filed under (null when
     * none matched and none was picked), [mood] what was heard about the mood, [confirmed] whether the student
     * tapped or fixed the subject.
     */
    data class Words(
        val text: String,
        val latencyMs: Int,
        val subject: String? = null,
        val mood: Int? = null,
        val confirmed: Boolean = false,
    ) : Heard
    /** Nothing was said before the listening window closed. */
    data object Silence : Heard
    /** The phone could not listen (no microphone access, no speech engine). Not the student's fault. */
    data class Failed(val why: String) : Heard
}

/**
 * The focus block rules, applied to the phone database. The UI and the service only call these functions;
 * all coin and status decisions are made here using [Rules].
 */
object FocusEngine {

    /** Starts a focus block of [minutes] now. Returns the block id (or the one already running). */
    suspend fun start(ctx: Context, minutes: Int, queueId: String? = null): String {
        val dao = BambooDb.get(ctx).dao()
        dao.runningBlockOf(BlockType.FOCUS.name)?.let { return it.clientEventId }
        val now = System.currentTimeMillis()
        val zone = ZoneId.systemDefault()
        val sessionMs = FocusTiming.sessionMs(ctx)
        val target = Rules.sessionsFor(minutes)
        val block = BlockRow(
            clientEventId = Ids.new(),
            queueId = queueId,
            blockType = BlockType.FOCUS.name,
            habitDay = Rules.habitDay(now, zone).toString(),
            slotBucket = Rules.slotAt(now, zone).name,
            plannedMinutes = target * Rules.SESSION_MINUTES,
            targetSessions = target,
            completedSessions = 0,
            status = BlockStatus.IN_PROGRESS.name,
            endReason = null,
            startedAtUtc = now,
            endedAtUtc = null,
            timezone = zone.id,
            sessionMs = sessionMs,
            schemaVersion = Rules.SCHEMA_VERSION,
            ruleVersion = Rules.VERSION,
        )
        dao.insertBlock(block)
        dao.enqueue(Letters.blockStarted(block, now))
        val firstEnd = Rules.boundaryAt(now, 0, sessionMs)
        dao.setActive(ActiveRow(blockId = block.clientEventId, sessionIndex = 0, sessionEndsAtUtc = firstEnd, awaitingVoiceReply = false))
        Alarms.scheduleBoundary(ctx, firstEnd, block.clientEventId, 0)
        return block.clientEventId
    }

    /** The question is being asked for session [index]. */
    suspend fun markAsked(ctx: Context, blockId: String, index: Int) {
        val dao = BambooDb.get(ctx).dao()
        val a = dao.active() ?: return
        if (a.blockId != blockId || a.sessionIndex != index) return
        dao.setActive(a.copy(awaitingVoiceReply = true, askedAtUtc = System.currentTimeMillis()))
    }

    /** Result of a check-in, for the notification and the screen. */
    data class Outcome(val block: BlockRow, val subject: String?, val coins: Int)

    /**
     * Session [index] of [blockId] reached its 30-minute mark and the check-in returned [heard].
     * Words or a phone problem count the session; silence stops the block (handbook Ch 2).
     */
    suspend fun onCheckIn(ctx: Context, blockId: String, index: Int, heard: Heard): Outcome? {
        val dao = BambooDb.get(ctx).dao()
        val block = dao.block(blockId) ?: return null
        if (block.status != BlockStatus.IN_PROGRESS.name) return null
        val active = dao.active()
        if (active == null || active.blockId != blockId || active.sessionIndex != index) return null

        if (heard is Heard.Silence) {
            return Outcome(end(ctx, blockId, EndReason.NO_VOICE_REPLY) ?: return null, null, 0)
        }

        val now = System.currentTimeMillis()
        val answer = heard as? Heard.Words
        val words = answer?.text
        val subject = Rules.cleanSubject(answer?.subject)
        val done = block.completedSessions + 1
        val complete = done >= block.targetSessions
        val coins = Rules.coinsForSession()
        val updated = block.copy(
            completedSessions = done,
            status = if (complete) BlockStatus.COMPLETED.name else BlockStatus.IN_PROGRESS.name,
            endReason = if (complete) EndReason.ALL_SESSIONS_DONE.name else null,
            endedAtUtc = if (complete) now else null,
        )
        val session = SessionRow(
            blockId = blockId,
            sessionIndex = index,
            subjectTag = subject,
            heardText = words,
            responseLatencyMs = answer?.latencyMs,
            cameraVerified = com.riziuzi.bamboo.desk.DeskCheck.sessionVerdict(ctx, blockId),
            mood = answer?.mood,
            subjectConfirmed = answer?.confirmed == true,
            coinsAwarded = coins,
            completedAtUtc = now,
            schemaVersion = Rules.SCHEMA_VERSION,
            ruleVersion = Rules.VERSION,
        )
        val coin = CoinRow(
            id = Ids.new(),
            amount = coins,
            reason = "Focus session ${index + 1}" + (subject?.let { " · $it" } ?: ""),
            refId = "$blockId#$index",
            habitDay = block.habitDay,
            createdAtUtc = now,
            ruleVersion = Rules.VERSION,
        )
        val letters = buildList {
            add(Letters.sessionCompleted(session, now))
            if (complete) add(Letters.blockEnded(updated, now))
        }
        if (!dao.recordSession(session, coin, updated, letters)) return null

        if (complete) {
            com.riziuzi.bamboo.desk.DeskCheck.stopFor(ctx, blockId)
            dao.clearActive()
            Alarms.cancelBoundary(ctx)
        } else {
            val nextEnd = Rules.boundaryAt(block.startedAtUtc, index + 1, block.sessionMs)
            dao.setActive(ActiveRow(blockId = blockId, sessionIndex = index + 1, sessionEndsAtUtc = nextEnd, awaitingVoiceReply = false))
            Alarms.scheduleBoundary(ctx, nextEnd, blockId, index + 1)
        }
        return Outcome(updated, subject, coins)
    }

    /**
     * Seconds left to cancel a block that started at [startedAtUtc] for free ("Cancel (9)", handbook Ch 18.3);
     * 0 once the grace is over. Rounded up, so the readout never shows 0 while cancelling is still free.
     */
    fun graceLeftSeconds(startedAtUtc: Long, now: Long, graceMs: Long): Int {
        val left = startedAtUtc + graceMs - now
        return if (left <= 0) 0 else ((left + 999) / 1000).toInt()
    }

    /**
     * Cancels a block in its first seconds (handbook Ch 18.3): the block is removed as if it never started, so no
     * "stopped early" record and no withered plant. Only blocks started by a tap (not planned ones). Returns
     * false when the grace is over; the caller then ends the block the normal way.
     */
    suspend fun cancel(ctx: Context, blockId: String): Boolean {
        val dao = BambooDb.get(ctx).dao()
        val block = dao.block(blockId) ?: return false
        if (block.status != BlockStatus.IN_PROGRESS.name || block.queueId != null) return false
        val now = System.currentTimeMillis()
        // Two seconds of slack for the tap travelling to the service.
        if (now - block.startedAtUtc > FocusTiming.graceMs(ctx) + 2_000L) return false
        com.riziuzi.bamboo.desk.DeskCheck.stopFor(ctx, blockId)
        dao.discardBlock(blockId, now)
        Alarms.cancelBoundary(ctx)
        return true
    }

    /** Ends the block now; sessions already answered are its score. Returns the ended block. */
    suspend fun end(ctx: Context, blockId: String, reason: EndReason): BlockRow? {
        val dao = BambooDb.get(ctx).dao()
        com.riziuzi.bamboo.desk.DeskCheck.stopFor(ctx, blockId)
        val block = dao.block(blockId) ?: return null
        if (block.status != BlockStatus.IN_PROGRESS.name) return null
        val now = System.currentTimeMillis()
        val ended = block.copy(
            status = Rules.finalStatus(block.completedSessions, block.targetSessions).name,
            endReason = reason.name,
            endedAtUtc = now,
        )
        dao.updateBlock(ended)
        dao.enqueue(Letters.blockEnded(ended, now))
        dao.clearActive()
        Alarms.cancelBoundary(ctx)
        return ended
    }

    /**
     * Called when the app or the service starts: puts a running block back on track after the phone killed
     * the app, or ends it if its check-in time passed while nothing was running.
     * Returns the block id if it is still running.
     */
    suspend fun recover(ctx: Context): String? {
        val dao = BambooDb.get(ctx).dao()
        val block = dao.runningBlockOf(BlockType.FOCUS.name) ?: return null
        val active = dao.active()
        val now = System.currentTimeMillis()
        val listen = FocusTiming.listenMs(ctx)
        if (active == null || active.blockId != block.clientEventId) {
            end(ctx, block.clientEventId, EndReason.APP_STOPPED); return null
        }
        // The check-in pop-up gets the listening time, time to open, and time to type an answer.
        if (active.awaitingVoiceReply && now > (active.askedAtUtc ?: active.sessionEndsAtUtc) + listen + 5 * 60_000L) {
            end(ctx, block.clientEventId, EndReason.NO_VOICE_REPLY); return null
        }
        if (!active.awaitingVoiceReply && now > active.sessionEndsAtUtc + 120_000L) {
            end(ctx, block.clientEventId, EndReason.APP_STOPPED); return null
        }
        if (!active.awaitingVoiceReply) Alarms.scheduleBoundary(ctx, active.sessionEndsAtUtc, block.clientEventId, active.sessionIndex)
        return block.clientEventId
    }
}
