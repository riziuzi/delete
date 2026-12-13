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
    /** Version of the rules below; stored on every session and coin entry. */
    const val VERSION = 1

    /** Version of the record layout; stored on every block and session. */
    const val SCHEMA_VERSION = 1

    const val SESSION_MINUTES = 30
    const val MIN_FOCUS_MINUTES = 30
    const val MAX_FOCUS_MINUTES = 240

    /** Coins for one completed 30-minute session (rule version 1). */
    const val COINS_PER_SESSION = 10

    /** Sleep-wake: quiet time before the face-down lock starts (Ch 2). */
    const val WIND_DOWN_MINUTES = 5

    /** Push-ups that stop the wake-up alarm (Ch 2). */
    const val WAKE_PUSHUPS = 10

    /** Safety stop: an alarm nobody answers stops ringing after this long. */
    const val RING_LIMIT_MINUTES = 20

    /** How long the app listens for the spoken subject after asking. */
    const val LISTEN_MS = 25_000L

    /**
     * Cancel grace (handbook Ch 18.3 step 23): a focus block cancelled in its first 9 seconds is removed as if it
     * never started; nothing is counted against the student.
     */
    const val CANCEL_GRACE_MS = 9_000L

    /** A 2-hour block has 4 sessions. Lengths are whole multiples of 30 minutes. */
    fun sessionsFor(minutes: Int): Int = (minutes.coerceIn(MIN_FOCUS_MINUTES, MAX_FOCUS_MINUTES) / SESSION_MINUTES)

    /** Rounds any length to the allowed 30-minute steps. */
    fun snapMinutes(minutes: Int): Int {
        val steps = Math.round(minutes / SESSION_MINUTES.toFloat()).coerceAtLeast(1)
        return (steps * SESSION_MINUTES).coerceIn(MIN_FOCUS_MINUTES, MAX_FOCUS_MINUTES)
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

    /** Coins for one session. The slot multiplier (1.0 to 1.35, Ch 7.2) arrives with the world engine. */
    fun coinsForSession(multiplier: Double = 1.0): Int =
        Math.round(COINS_PER_SESSION * multiplier.coerceIn(1.0, 1.35)).toInt()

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
