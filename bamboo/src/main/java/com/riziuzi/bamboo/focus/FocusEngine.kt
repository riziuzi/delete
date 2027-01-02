package com.riziuzi.bamboo.focus

import android.content.Context
import android.content.pm.ApplicationInfo
import com.riziuzi.bamboo.core.BlockStatus
import com.riziuzi.bamboo.core.BlockType
import com.riziuzi.bamboo.core.EndReason
import com.riziuzi.bamboo.core.Ids
import com.riziuzi.bamboo.core.Rules
import com.riziuzi.bamboo.core.Worked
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

    fun listenMs(ctx: Context): Long = listenMsOverride?.takeIf { debuggable(ctx) } ?: (com.riziuzi.bamboo.voice.VoiceSettings.now(ctx).listenSec * 1000L)
}

/** What a check-in produced. */
sealed interface Heard {
    /**
     * The student answered: spoken, typed, or with a tap on the circle, and then [text] can be empty. Any words count.
     * [subject] is the tag it was filed under (null when none matched and none was picked), [mood] what was heard about
     * the mood, [confirmed] whether the student tapped or fixed the subject.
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
    /** "Cancel the check-in": only the minutes of this one do not count, and the block goes on. */
    data object Cancelled : Heard
    /** Nobody was asked: the voice check-in is switched off. The camera may have seen the student. */
    data object Unasked : Heard
    /** The phone could not listen (no microphone access, no speech engine). Not the student's fault. */
    data class Failed(val why: String) : Heard
}

/**
 * The focus block rules, applied to the phone database. The UI and the service only call these functions;
 * all coin and status decisions are made here using [Rules].
 */
object FocusEngine {

    /** A paused block: how long its current session still had to run, and when it was paused. */
    data class Pause(val blockId: String, val leftMs: Long, val pausedAtUtc: Long) {
        fun overdue(now: Long) = now - pausedAtUtc >= PAUSE_LIMIT_MS
    }

    /** A pause ends by itself after this long, so a pause can't hide a stopped session. */
    const val PAUSE_LIMIT_MS = 10 * 60_000L

    private fun focusPrefs(ctx: Context) = ctx.getSharedPreferences("focus", Context.MODE_PRIVATE)

    private val pauseFlow = kotlinx.coroutines.flow.MutableStateFlow<Pause?>(null)
    @Volatile private var pauseLoaded = false

    /** The pause of the running block, if it is paused (the screen watches this). */
    fun pauseState(ctx: Context): kotlinx.coroutines.flow.StateFlow<Pause?> {
        if (!pauseLoaded) {
            val p = focusPrefs(ctx)
            val id = p.getString("pauseBlock", null)
            pauseFlow.value = id?.let { Pause(it, p.getLong("pauseLeft", 0L), p.getLong("pauseAt", 0L)) }
            pauseLoaded = true
        }
        return pauseFlow
    }

    private fun setPause(ctx: Context, pause: Pause?) {
        val e = focusPrefs(ctx).edit()
        if (pause == null) e.remove("pauseBlock").remove("pauseLeft").remove("pauseAt")
        else e.putString("pauseBlock", pause.blockId).putLong("pauseLeft", pause.leftMs).putLong("pauseAt", pause.pausedAtUtc)
        e.apply()
        pauseFlow.value = pause
        pauseLoaded = true
    }

    /**
     * Pauses the running block: the countdown, the plant and the next check-in all wait. Not while a check-in is
     * listening. Returns false if there is nothing to pause.
     */
    suspend fun pause(ctx: Context): Boolean {
        val dao = BambooDb.get(ctx).dao()
        val a = dao.active() ?: return false
        val block = dao.block(a.blockId) ?: return false
        if (block.status != BlockStatus.IN_PROGRESS.name || a.awaitingVoiceReply) return false
        if (pauseState(ctx).value?.blockId == a.blockId) return true
        val now = System.currentTimeMillis()
        Alarms.cancelBoundary(ctx)
        setPause(ctx, Pause(a.blockId, (a.sessionEndsAtUtc - now).coerceAtLeast(1_000L), now))
        return true
    }

    /** The pause that runs begins to count anew: somebody is still away from the desk. */
    fun keepPause(ctx: Context) { pauseState(ctx).value?.let { setPause(ctx, it.copy(pausedAtUtc = System.currentTimeMillis())) } }

    /** Carries on after a pause: the session's end moves later by the time spent paused. */
    suspend fun resume(ctx: Context): Boolean {
        val p = pauseState(ctx).value ?: return false
        setPause(ctx, null)
        val dao = BambooDb.get(ctx).dao()
        val a = dao.active() ?: return false
        if (a.blockId != p.blockId) return false
        val end = System.currentTimeMillis() + p.leftMs
        dao.setActive(a.copy(sessionEndsAtUtc = end))
        Alarms.scheduleBoundary(ctx, end, a.blockId, a.sessionIndex)
        return true
    }

    /** What the block's whole countdown shows: time left in the block (or, for a stopwatch, time focused). */
    fun shownMs(block: BlockRow, active: ActiveRow?, pause: Pause?, now: Long): Long {
        val focused = focusedMs(block, active, pause, now)
        return if (block.plannedMinutes <= 0) focused else (Rules.plannedMs(block.plannedMinutes, block.sessionMs) - focused).coerceAtLeast(0L)
    }

    /** Time focused so far in [block] (pauses and check-in pauses not counted). */
    fun focusedMs(block: BlockRow, active: ActiveRow?, pause: Pause?, now: Long): Long {
        val index = active?.sessionIndex ?: block.completedSessions
        val before = Worked.untilMs(block, index - 1)
        val length = Worked.pieceMs(block, index)
        val left = when {
            pause != null && pause.blockId == block.clientEventId -> pause.leftMs
            active == null -> length
            active.awaitingVoiceReply -> 0L
            else -> (active.sessionEndsAtUtc - now)
        }.coerceIn(0L, length)
        return before + (length - left)
    }

    /** How grown the block's plant is now (0..100). */
    fun growth(block: BlockRow, active: ActiveRow?, pause: Pause?, now: Long): Float =
        Rules.growth(block.plannedMinutes, focusedMs(block, active, pause, now), block.sessionMs)

    /**
     * Starts a focus block of [minutes] now (0 = a stopwatch, which counts up until the student stops it), growing
     * [plant] and titled [title], with a check-in every [gap] minutes. Returns the block id (or the one already running).
     */
    suspend fun start(
        ctx: Context, minutes: Int, queueId: String? = null, plant: Int = 0, title: String? = null,
        sessionMs: Long = FocusTiming.sessionMs(ctx), test: Boolean = false, planRef: String? = queueId, subject: String? = null,
        gap: Int = Gap.now(ctx),
    ): String {
        val dao = BambooDb.get(ctx).dao()
        dao.runningBlockOf(BlockType.FOCUS.name)?.let { return it.clientEventId }
        // A finished test block still waiting for its result to be closed goes now, so it never counts.
        if (!test) discardTest(ctx)
        setPause(ctx, null)
        val now = System.currentTimeMillis()
        val zone = ZoneId.systemDefault()
        val stopwatch = minutes <= 0
        val planned = if (stopwatch) 0 else minutes.coerceIn(Rules.MIN_FOCUS_MINUTES, Rules.MAX_FOCUS_MINUTES)
        // It counts on the day it was planned for, also when it is continued after midnight.
        val day = planRef?.substringAfter("@", "")?.let { runCatching { java.time.LocalDate.parse(it) }.getOrNull() } ?: Rules.habitDay(now, zone)
        val target = if (stopwatch) Rules.stopwatchSessions(gap) else Rules.sessionsFor(planned, gap)
        val block = BlockRow(
            clientEventId = if (test) TEST_ID + Ids.new() else Ids.new(),
            queueId = queueId,
            blockType = BlockType.FOCUS.name,
            habitDay = day.toString(),
            slotBucket = Rules.slotAt(now, zone).name,
            plannedMinutes = planned,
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
            planRef = planRef,
            plant = plant,
            title = title?.trim()?.takeIf { it.isNotEmpty() }?.take(60),
            subject = subject?.trim()?.takeIf { it.isNotEmpty() },
            gap = gap,
            kept = 0,
        )
        if (test) focusPrefs(ctx).edit().putString(TEST_BLOCK, block.clientEventId).apply()
        dao.insertBlock(block)
        if (!test) dao.enqueue(Letters.blockStarted(block, now))
        val firstEnd = now + Worked.pieceMs(block, 0)
        dao.setActive(ActiveRow(blockId = block.clientEventId, sessionIndex = 0, sessionEndsAtUtc = firstEnd, awaitingVoiceReply = false))
        com.riziuzi.bamboo.rest.NextWidget.refresh(ctx)
        Alarms.scheduleBoundary(ctx, firstEnd, block.clientEventId, 0)
        return block.clientEventId
    }

    /**
     * Test (side panel): a real focus block that lasts one minute, from the dive to the check-in and the result.
     * It earns no coins, sends nothing, and is removed when its result is closed, so it never shows in the grove,
     * Analytics or the Mountain. A test that still runs, or waits for its answer, is replaced. Null when a real block is running.
     */
    suspend fun startTest(ctx: Context, plant: Int, sessionMs: Long = TEST_SESSION_MS): String? {
        val dao = BambooDb.get(ctx).dao()
        dao.runningBlockOf(BlockType.FOCUS.name)?.let {
            if (!isTest(ctx, it.clientEventId)) return null
            CheckIns.cancel(ctx)
            end(ctx, it.clientEventId, EndReason.STOPPED_BY_STUDENT)
        }
        discardTest(ctx)
        return start(ctx, Rules.SESSION_MINUTES, plant = plant, title = testName(sessionMs), sessionMs = sessionMs, test = true, gap = Rules.GAP)
    }

    internal fun testName(ms: Long): String = if (ms < 60_000L) "${ms / 1000}-second test" else "${ms / 60_000L}-minute test"

    /** The focus block that runs now. */
    suspend fun running(ctx: Context): String? = BambooDb.get(ctx).dao().runningBlockOf(BlockType.FOCUS.name)?.clientEventId

    /** The one-minute test block, while it is running or its result is up. */
    fun testBlock(ctx: Context): String? = focusPrefs(ctx).getString(TEST_BLOCK, null)

    fun isTest(ctx: Context, blockId: String?): Boolean = blockId != null && (isTest(blockId) || blockId == testBlock(ctx))

    /** A test carries its mark in its own id, so it stays a test whatever happens to the phone. */
    fun isTest(blockId: String): Boolean = blockId.startsWith(TEST_ID)

    /** Finished tests that nobody closed (the phone switched off, or closed Bamboo) go. The one whose result is still up stays. */
    private suspend fun sweepTests(ctx: Context) {
        val dao = BambooDb.get(ctx).dao()
        dao.finishedTests().filter { it != testBlock(ctx) }.forEach { dao.dropTestBlock(it); com.riziuzi.bamboo.desk.DeskPhotos.drop(ctx, it) }
    }

    /** Removes the finished test block with its check-in and its (zero) coins; a running one is left alone. */
    suspend fun discardTest(ctx: Context) {
        val dao = BambooDb.get(ctx).dao()
        val id = testBlock(ctx) ?: return sweepTests(ctx)
        val block = dao.block(id)
        if (block != null && block.status == BlockStatus.IN_PROGRESS.name) return
        dao.dropTestBlock(id)
        com.riziuzi.bamboo.desk.DeskPhotos.drop(ctx, id)
        focusPrefs(ctx).edit().remove(TEST_BLOCK).apply()
        sweepTests(ctx)
    }

    private const val TEST_BLOCK = "testBlock"
    private const val TEST_ID = "tried-"
    private const val TEST_SESSION_MS = 60_000L

    /** The question is being asked for session [index]. */
    suspend fun markAsked(ctx: Context, blockId: String, index: Int) {
        val dao = BambooDb.get(ctx).dao()
        val a = dao.active() ?: return
        if (a.blockId != blockId || a.sessionIndex != index) return
        dao.setActive(a.copy(awaitingVoiceReply = true, askedAtUtc = System.currentTimeMillis()))
        com.riziuzi.bamboo.rest.NextWidget.refresh(ctx)
    }

    /** Result of a check-in, for the notification and the screen. */
    data class Outcome(val block: BlockRow, val subject: String?, val coins: Int)

    /**
     * Session [index] of [blockId] is over and its check-in returned [heard]. Words, a tap or a phone problem count its
     * minutes; a cancelled one does not count; silence ends this block, and only this one.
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
        if (heard is Heard.Cancelled) return onCancelled(ctx, block, active, now)
        val answer = heard as? Heard.Words
        val words = answer?.text?.ifBlank { null }
        // The block's own subject, whatever was said. Only a free block that has none takes the one that is chosen on Home.
        val subject = Rules.cleanSubject(block.subject ?: if (block.planRef != null) null else answer?.subject ?: com.riziuzi.bamboo.text.Subjects.chosen(ctx))
        val done = block.completedSessions + 1
        // The last session is over: with a cancelled check-in before it, the block ends here too, just not in full.
        val complete = done >= block.targetSessions || index + 1 >= block.targetSessions
        val test = isTest(ctx, blockId)
        val planned = Rules.pieceMinutes(block.plannedMinutes, index, block.gap)
        // A stopwatch that was stopped: its last piece is as long as it ran.
        val minutes = if (test || Worked.pieceMs(block, index) != Rules.sessionLengthMs(block.plannedMinutes, index, block.sessionMs, block.gap)) Worked.pieceMinutes(block, index) else planned
        val seen = com.riziuzi.bamboo.desk.CheckPhoto.seen(ctx, blockId, index)
        // Not asked: the minutes count, for half the coins (like those confirmed in the evening).
        val half = heard is Heard.Unasked
        val before = dao.sessionsOf(blockId)
        val full0 = before.filter { !it.half }.sumOf { it.minutes }
        val half0 = before.filter { it.half }.sumOf { it.minutes }
        val coins = when {
            test -> 0
            // A block that began before the coins followed the whole block.
            block.gap <= 0 -> if (half) Attendance.halfCoins(minutes) else Rules.coinsFor(minutes)
            else -> Rules.coinsForBlock(full0 + if (half) 0 else minutes, half0 + if (half) minutes else 0) - Rules.coinsForBlock(full0, half0)
        }
        val updated = block.copy(
            completedSessions = done,
            status = if (complete) Rules.finalStatus(done, block.targetSessions).name else BlockStatus.IN_PROGRESS.name,
            endReason = if (complete) EndReason.ALL_SESSIONS_DONE.name else null,
            endedAtUtc = if (complete) now else null,
            kept = if (block.kept >= 0) block.kept + minutes else block.kept,
        )
        val session = SessionRow(
            blockId = blockId,
            sessionIndex = index,
            subjectTag = subject,
            heardText = words,
            responseLatencyMs = answer?.latencyMs,
            cameraVerified = seen,
            mood = answer?.mood,
            subjectConfirmed = answer?.confirmed == true,
            coinsAwarded = coins,
            completedAtUtc = now,
            schemaVersion = Rules.SCHEMA_VERSION,
            ruleVersion = Rules.VERSION,
            minutes = minutes,
            half = half,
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
        val letters = if (test) emptyList() else buildList {
            add(Letters.sessionCompleted(session, now))
            if (complete) add(Letters.blockEnded(updated, now))
        }
        if (!dao.recordSession(session, coin, updated, letters)) return null
        // The photo was examined while this was written down.
        if (!seen && com.riziuzi.bamboo.desk.CheckPhoto.seen(ctx, blockId, index)) dao.markSeen(blockId, index)
        if (complete) {
            dao.clearActive()
            Alarms.cancelBoundary(ctx)
            Attendance.blockEnded(ctx, now)
        } else {
            // The next session follows on from this one's planned end (so a pause moves everything after it).
            val nextEnd = active.sessionEndsAtUtc + Worked.pieceMs(block, index + 1)
            dao.setActive(ActiveRow(blockId = blockId, sessionIndex = index + 1, sessionEndsAtUtc = nextEnd, awaitingVoiceReply = false))
            Alarms.scheduleBoundary(ctx, nextEnd, blockId, index + 1)
        }
        // The widgets show how much of today is done, and only now no longer "Answer".
        runCatching { com.riziuzi.bamboo.rest.RestWidget.refresh(ctx) }
        return Outcome(updated, subject, coins)
    }

    /** Cancelled: these minutes get their red mark at once (nobody asks about them in the evening), and the next ones begin. */
    private suspend fun onCancelled(ctx: Context, block: BlockRow, active: ActiveRow, now: Long): Outcome? {
        val dao = BambooDb.get(ctx).dao()
        val index = active.sessionIndex
        val len = Worked.pieceMs(block, index)
        com.riziuzi.bamboo.desk.CheckPhoto.cancelled(ctx, block.clientEventId, index)
        if (!isTest(ctx, block.clientEventId)) Attendance.cancelled(ctx, block.clientEventId, index, active.sessionEndsAtUtc - len, active.sessionEndsAtUtc)
        if (index + 1 >= block.targetSessions) return Outcome(end(ctx, block.clientEventId, EndReason.ALL_SESSIONS_DONE) ?: return null, null, 0)
        val nextEnd = active.sessionEndsAtUtc + Worked.pieceMs(block, index + 1)
        dao.setActive(ActiveRow(blockId = block.clientEventId, sessionIndex = index + 1, sessionEndsAtUtc = nextEnd, awaitingVoiceReply = false))
        Alarms.scheduleBoundary(ctx, maxOf(nextEnd, now + 1_000L), block.clientEventId, index + 1)
        runCatching { com.riziuzi.bamboo.rest.NextWidget.refresh(ctx) }
        return Outcome(block, null, 0)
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
        dao.discardBlock(blockId, now)
        Alarms.cancelBoundary(ctx)
        setPause(ctx, null)
        return true
    }

    /**
     * A stopwatch has no planned end: its last check-in comes when it is stopped, for the minutes since the one before.
     * Returns the number of that check-in; null if there is nothing to ask about, and the block just ends.
     */
    suspend fun closing(ctx: Context, blockId: String): Int? {
        val dao = BambooDb.get(ctx).dao()
        val block = dao.block(blockId)?.takeIf { it.status == BlockStatus.IN_PROGRESS.name && it.plannedMinutes <= 0 && it.gap > 0 } ?: return null
        val a = dao.active()?.takeIf { it.blockId == blockId && !it.awaitingVoiceReply } ?: return null
        val now = System.currentTimeMillis()
        val part = focusedMs(block, a, pauseState(ctx).value, now) - Worked.untilMs(block, a.sessionIndex - 1)
        if (part < 60_000L) return null
        setPause(ctx, null)
        Alarms.cancelBoundary(ctx)
        dao.updateBlock(block.copy(targetSessions = a.sessionIndex + 1, partMs = part))
        dao.setActive(a.copy(sessionEndsAtUtc = now))
        return a.sessionIndex
    }

    /**
     * Ends the block now; the check-ins already answered are its score, and the minutes after the last one do not count.
     * Returns the ended block. Stopping a stopwatch after at least one check-in completes it (its plant is grown).
     */
    suspend fun end(ctx: Context, blockId: String, reason: EndReason): BlockRow? {
        val dao = BambooDb.get(ctx).dao()
        val pause = pauseState(ctx).value?.takeIf { it.blockId == blockId }
        if (pause != null) setPause(ctx, null)
        val block = dao.block(blockId) ?: return null
        if (block.status != BlockStatus.IN_PROGRESS.name) return null
        val now = System.currentTimeMillis()
        // Stopped by hand: the minutes since the last check-in are kept with the block. They count only after a question about them.
        val active = dao.active()?.takeIf { it.blockId == blockId }
        val before = active?.let { Worked.untilMs(block, it.sessionIndex - 1) } ?: 0L
        val part = if (reason == EndReason.STOPPED_BY_STUDENT && active != null && !active.awaitingVoiceReply) (focusedMs(block, active, pause, now) - before).coerceAtLeast(0L) else 0L
        val stopwatch = block.plannedMinutes <= 0
        val target = if (stopwatch) block.completedSessions.coerceAtLeast(1) else block.targetSessions
        val ended = block.copy(
            targetSessions = target,
            status = Rules.finalStatus(block.completedSessions, target).name,
            endReason = reason.name,
            endedAtUtc = now,
            partMs = if (stopwatch && block.gap > 0) block.partMs else part,
        )
        val test = isTest(ctx, blockId)
        dao.updateBlock(ended)
        if (!test) dao.enqueue(Letters.blockEnded(ended, now))
        // An unanswered check-in: a red mark on the day, and one question about it in the evening (not for a test).
        if (reason == EndReason.NO_VOICE_REPLY && !test) {
            dao.active()?.takeIf { it.blockId == blockId }?.let { a ->
                val len = Worked.pieceMs(block, a.sessionIndex)
                Attendance.miss(ctx, blockId, a.sessionIndex, a.sessionEndsAtUtc - len, a.sessionEndsAtUtc)
            }
        }
        if (Evening.on && !test) {
            // Android closed Bamboo over a check-in: asked about like one without an answer.
            if (reason == EndReason.APP_STOPPED) active?.takeIf { it.sessionEndsAtUtc <= now }?.let { a ->
                Attendance.unclear(ctx, blockId, a.sessionIndex, a.sessionEndsAtUtc - Worked.pieceMs(block, a.sessionIndex), a.sessionEndsAtUtc, Evening.OFF)
            }
            // Stopped by hand: the minutes since the last check-in.
            if (reason == EndReason.STOPPED_BY_STUDENT && active != null && !stopwatch && part >= Evening.STOP_MS) Attendance.unclear(ctx, blockId, active.sessionIndex, now - part, now, Evening.STOP)
        }
        dao.clearActive()
        Alarms.cancelBoundary(ctx)
        Attendance.blockEnded(ctx, now)
        if (!test && ended.status != BlockStatus.COMPLETED.name && !Worked.whole(ended)) Back.broke(ctx, now)
        // Stopped by hand: its session waits with it, and a notification asks whether to continue.
        if (!test && reason == EndReason.STOPPED_BY_STUDENT) runCatching { GoOn.stopped(ctx, ended) }
        runCatching { com.riziuzi.bamboo.rest.NextWidget.refresh(ctx) }
        return ended
    }

    /**
     * Called when the app or the service starts: puts a running block back on track after the phone killed
     * the app, or ends it if its check-in time passed while nothing was running.
     * Returns the block id if it is still running.
     */
    suspend fun recover(ctx: Context): String? = stillRuns(ctx).also {
        // The app was stopped in the middle of a block, so nothing could end Do Not Disturb: it ends now, with the block.
        if (it == null) com.riziuzi.bamboo.phone.Quiet.stop(ctx)
        sweepTests(ctx)
    }

    private suspend fun stillRuns(ctx: Context): String? {
        val dao = BambooDb.get(ctx).dao()
        val block = dao.runningBlockOf(BlockType.FOCUS.name) ?: return null
        val active = dao.active()
        val now = System.currentTimeMillis()
        val listen = FocusTiming.listenMs(ctx)
        if (active == null || active.blockId != block.clientEventId) {
            end(ctx, block.clientEventId, EndReason.APP_STOPPED); return null
        }
        // A paused block waits (no alarm is set); a pause past its limit carries on by itself.
        val pause = pauseState(ctx).value
        if (pause != null && pause.blockId == block.clientEventId) {
            if (pause.overdue(now)) resume(ctx)
            return block.clientEventId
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
