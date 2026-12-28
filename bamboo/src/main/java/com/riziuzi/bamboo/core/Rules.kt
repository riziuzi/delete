package com.riziuzi.bamboo.core

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

/** The two kinds of block in a student's day (handbook Ch 2). */
enum class BlockType { FOCUS, SLEEP_WAKE }

/** Where a block stands. PARTIAL = stopped early with some sessions done; MISSED = stopped with none. */
enum class BlockStatus { IN_PROGRESS, COMPLETED, PARTIAL, MISSED }

/** Time-of-day group, used later for the weakest-slot reward weighting. */
enum class SlotBucket { MORNING, AFTERNOON, EVENING, NIGHT }

/** Why a block ended. */
enum class EndReason { ALL_SESSIONS_DONE, NO_VOICE_REPLY, STOPPED_BY_STUDENT, APP_STOPPED, PUSHUPS_DONE, ALARM_TIMEOUT, BLOCK_RUNNING }

/**
 * Every game rule in one place, so the cloud can later run exactly the same rules (one judge).
 * Change a number here only together with [VERSION], so old records keep the meaning they were made with.
 */
object Rules {
    /**
     * Version of the rules below; stored on every session and coin entry. Version 2 (final home): focus lengths from
     * 5 minutes in 5-minute steps, a shorter last session, coins by the minute, and the stopwatch. Version 3: focus
     * lengths from 1 minute; a session of 1 minute earns no coins.
     */
    const val VERSION = 3

    /** Version of the record layout; stored on every block and session. */
    const val SCHEMA_VERSION = 1

    const val SESSION_MINUTES = 30
    const val MIN_FOCUS_MINUTES = 1
    const val MAX_FOCUS_MINUTES = 720

    /** A stopwatch block (planned length 0) counts up; its plant is fully grown after this long. */
    const val STOPWATCH_GROW_MINUTES = 30

    /** A stopwatch block runs at most this many 30-minute sessions (the longest block). */
    const val STOPWATCH_SESSIONS = MAX_FOCUS_MINUTES / SESSION_MINUTES

    /** The lengths the timer offers: every minute up to 5, 5-minute steps up to 2 hours, 15-minute steps up to 4 hours, then half hours up to 12 hours. */
    val FOCUS_STEPS: List<Int> = (1..4).toList() + (5..120 step 5).toList() + (135..240 step 15).toList() + (270..MAX_FOCUS_MINUTES step 30).toList()

    /** Coins for one completed 30-minute session (rule version 1). */
    const val COINS_PER_SESSION = 10

    /** Sleep-wake: quiet time before the face-down lock starts (Ch 2). */
    const val WIND_DOWN_MINUTES = 5

    /** Push-ups that stop the wake-up alarm (Ch 2). */
    const val WAKE_PUSHUPS = 10

    /** Safety stop: an alarm nobody answers stops ringing after this long. */
    const val RING_LIMIT_MINUTES = 20

    /** How long the app listens for the spoken subject after asking. */
    const val LISTEN_MS = 10_000L

    /**
     * Cancel grace (handbook Ch 18.3 step 23): a focus block cancelled in its first 9 seconds is removed as if it
     * never started; nothing is counted against the student.
     */
    const val CANCEL_GRACE_MS = 9_000L

    /** A 2-hour block has 4 sessions; 45 minutes has 2 (30 + 15); anything up to 30 minutes has 1. */
    fun sessionsFor(minutes: Int): Int {
        val m = minutes.coerceIn(MIN_FOCUS_MINUTES, MAX_FOCUS_MINUTES)
        return (m + SESSION_MINUTES - 1) / SESSION_MINUTES
    }

    /** Rounds any length to the nearest step the timer offers ([FOCUS_STEPS]). */
    fun snapMinutes(minutes: Int): Int = FOCUS_STEPS.minBy { kotlin.math.abs(it - minutes) }

    /**
     * How long session [index] of a block lasts. Every session is [sessionMs] (30 minutes) except the last, which is
     * only the minutes left (a 45-minute block: 30 + 15). A stopwatch block ([plannedMinutes] 0) has whole sessions.
     * Debug builds shrink [sessionMs]; the last session shrinks with it, in proportion.
     */
    fun sessionLengthMs(plannedMinutes: Int, index: Int, sessionMs: Long): Long {
        if (plannedMinutes <= 0) return sessionMs
        val target = sessionsFor(plannedMinutes)
        if (index < target - 1) return sessionMs
        val lastMinutes = plannedMinutes.coerceIn(MIN_FOCUS_MINUTES, MAX_FOCUS_MINUTES) - (target - 1) * SESSION_MINUTES
        return sessionMs * lastMinutes / SESSION_MINUTES
    }

    /** The whole block's length (0 for a stopwatch, which has no end). */
    fun plannedMs(plannedMinutes: Int, sessionMs: Long): Long =
        if (plannedMinutes <= 0) 0L else (0 until sessionsFor(plannedMinutes)).sumOf { sessionLengthMs(plannedMinutes, it, sessionMs) }

    /** Time from the block's start to the end of session [index] (pauses not counted). */
    fun focusedUntil(plannedMinutes: Int, index: Int, sessionMs: Long): Long =
        (0..index).sumOf { sessionLengthMs(plannedMinutes, it, sessionMs) }

    /**
     * How grown a block's plant is, 0..100, after [focusedMs] of focus: over the whole block, or over
     * [STOPWATCH_GROW_MINUTES] for a stopwatch.
     */
    fun growth(plannedMinutes: Int, focusedMs: Long, sessionMs: Long): Float {
        val full = if (plannedMinutes <= 0) sessionMs * STOPWATCH_GROW_MINUTES / SESSION_MINUTES else plannedMs(plannedMinutes, sessionMs)
        if (full <= 0L) return 0f
        return (focusedMs.toFloat() / full * 100f).coerceIn(0f, 100f)
    }

    fun slotFor(hourOfDay: Int): SlotBucket = when (hourOfDay) {
        in 5..11 -> SlotBucket.MORNING
        in 12..16 -> SlotBucket.AFTERNOON
        in 17..20 -> SlotBucket.EVENING
        else -> SlotBucket.NIGHT
    }

    /** The habit day a block belongs to = the local date on which it started (Ch 11, trap 4). */
    fun habitDay(startUtcMs: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(startUtcMs).atZone(zone).toLocalDate()

    fun slotAt(startUtcMs: Long, zone: ZoneId): SlotBucket = slotFor(Instant.ofEpochMilli(startUtcMs).atZone(zone).hour)

    /** Status once a block ends with [done] of [target] sessions answered. */
    fun finalStatus(done: Int, target: Int): BlockStatus = when {
        done >= target -> BlockStatus.COMPLETED
        done > 0 -> BlockStatus.PARTIAL
        else -> BlockStatus.MISSED
    }

    /**
     * Coins for one session: 10 for 30 minutes, by the minute for a shorter one (none for 1 minute), so short sessions
     * can't be repeated for coins. The slot multiplier (1.0 to 1.35, Ch 7.2) arrives with the world engine.
     */
    fun coinsForSession(multiplier: Double = 1.0, minutes: Int = SESSION_MINUTES): Int =
        Math.round(COINS_PER_SESSION * multiplier.coerceIn(1.0, 1.35) * minutes.coerceIn(0, SESSION_MINUTES) / SESSION_MINUTES)
            .toInt()

    /** When session [index] (0-based) of a block that started at [startUtcMs] ends. */
    fun boundaryAt(startUtcMs: Long, index: Int, sessionMs: Long): Long = startUtcMs + (index + 1) * sessionMs

    /** Turns what the student said into a tidy subject name ("  maths  " -> "Maths"). Blank -> null. */
    fun cleanSubject(heard: String?): String? {
        val t = heard?.trim()?.trimEnd('.', '!', '?', ',')?.replace(Regex("\\s+"), " ") ?: return null
        if (t.isEmpty()) return null
        return t.take(60).replaceFirstChar { it.uppercase() }
    }
}

/** Ids made on the phone. A random UUID has 122 random bits, so two phones never make the same one in practice. */
object Ids {
    fun new(): String = UUID.randomUUID().toString()
}
