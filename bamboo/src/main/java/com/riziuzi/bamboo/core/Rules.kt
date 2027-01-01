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
     * lengths from 1 minute; a session of 1 minute earns no coins. Version 4: check-ins at a distance of the student's
     * choice, a block of up to 40 minutes has one check-in, and coins follow the counted minutes of the whole block.
     */
    const val VERSION = 4

    /** Version of the record layout; stored on every block and session. */
    const val SCHEMA_VERSION = 1

    const val SESSION_MINUTES = 30
    const val MIN_FOCUS_MINUTES = 1
    const val MAX_FOCUS_MINUTES = 720

    /** A stopwatch block (planned length 0) counts up; its plant is fully grown after this long. */
    const val STOPWATCH_GROW_MINUTES = 30

    /** The minutes between two check-ins that can be chosen. */
    val GAPS = listOf(15, 20, 25, 30, 45, 60)

    /** A new phone asks every 30 minutes. */
    const val GAP = 30

    /** With a check-in every 30 minutes, a block up to this long has only one, at its end. */
    const val ONE_CHECK_IN = 40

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

    /**
     * The pieces of a block of [minutes], each ending with a check-in: one every [gap] minutes, and always one at the end.
     * [gap] 0 is a block from before version 4: every 30 minutes, without the single check-in of a block up to 40 minutes.
     */
    fun pieces(minutes: Int, gap: Int): List<Int> {
        val m = minutes.coerceIn(MIN_FOCUS_MINUTES, MAX_FOCUS_MINUTES)
        val g = if (gap > 0) gap else SESSION_MINUTES
        if (m <= g || gap == GAP && m <= ONE_CHECK_IN) return listOf(m)
        return List(m / g) { g } + listOfNotNull((m % g).takeIf { it > 0 })
    }

    /** How many check-ins a block of [minutes] has: 2 hours have 4, 45 minutes have 2 (30 + 15), 35 minutes have 1. */
    fun sessionsFor(minutes: Int, gap: Int): Int = pieces(minutes, gap).size

    /** A stopwatch block has at most this many check-ins (the longest block). */
    fun stopwatchSessions(gap: Int): Int = MAX_FOCUS_MINUTES / (if (gap > 0) gap else SESSION_MINUTES)

    /** Rounds any length to the nearest step the timer offers ([FOCUS_STEPS]). */
    fun snapMinutes(minutes: Int): Int = FOCUS_STEPS.minBy { kotlin.math.abs(it - minutes) }

    /** How many minutes session [index] of a block lasts. A stopwatch ([plannedMinutes] 0) has whole pieces only. */
    fun pieceMinutes(plannedMinutes: Int, index: Int, gap: Int): Int =
        if (plannedMinutes <= 0) (if (gap > 0) gap else SESSION_MINUTES) else pieces(plannedMinutes, gap).let { it[index.coerceIn(0, it.size - 1)] }

    /** The same in real time. [sessionMs] is the length of 30 minutes: test blocks shrink it, and everything with it. */
    fun sessionLengthMs(plannedMinutes: Int, index: Int, sessionMs: Long, gap: Int): Long = sessionMs * pieceMinutes(plannedMinutes, index, gap) / SESSION_MINUTES

    /** The whole block's length (0 for a stopwatch, which has no end). */
    fun plannedMs(plannedMinutes: Int, sessionMs: Long): Long =
        if (plannedMinutes <= 0) 0L else sessionMs * plannedMinutes.coerceIn(MIN_FOCUS_MINUTES, MAX_FOCUS_MINUTES) / SESSION_MINUTES

    /** Time from the block's start to the end of session [index] (pauses not counted). */
    fun focusedUntil(plannedMinutes: Int, index: Int, sessionMs: Long, gap: Int): Long =
        sessionMs * (0..index).sumOf { pieceMinutes(plannedMinutes, it, gap) } / SESSION_MINUTES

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

    /** Coins for [minutes] at a stretch: 10 for 30 minutes, by the minute, none for 1 minute. */
    fun coinsFor(minutes: Int): Int = coinsForBlock(minutes, 0)

    /**
     * Coins of a whole block: its [full] counted minutes at 10 for 30 minutes, and [half] minutes (nobody was asked) at
     * half of that. It is rounded once, over the whole block, so a block earns the same at every distance of its check-ins.
     */
    fun coinsForBlock(full: Int, half: Int): Int = Math.round((2 * full.coerceAtLeast(0) + half.coerceAtLeast(0)) / 6.0).toInt()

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
