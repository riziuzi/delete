package com.riziuzi.bamboo.sandbox

import com.riziuzi.bamboo.core.BlockStatus
import com.riziuzi.bamboo.core.BlockType
import com.riziuzi.bamboo.core.EndReason
import com.riziuzi.bamboo.core.Rules
import com.riziuzi.bamboo.data.BlockRow
import com.riziuzi.bamboo.data.CoinRow
import com.riziuzi.bamboo.data.SessionRow
import java.time.LocalDate
import java.time.ZoneId
import kotlin.random.Random

/** How the days go that the Test screen makes up. Percentages are 0 to 100. */
data class Habits(
    /** Days the wake-up push-ups are done on time. */
    val wakeOnTime: Int = 85,
    /** Days every planned focus session is done. */
    val focusKept: Int = 80,
    /** Nights the phone stays face down until the alarm. */
    val nightKept: Int = 85,
    /** Sessions the desk camera confirms (they grow golden bamboo). */
    val cameraShare: Int = 30,
    /** Focus planned each day, in 30-minute sessions (1 to 8). */
    val focusSessions: Int = 4,
    val pattern: Pattern = Pattern.STEADY,
    /** The phone was off: nothing at all is recorded on these days. */
    val phoneOff: Boolean = false,
) {
    fun encode(): String = listOf(wakeOnTime, focusKept, nightKept, cameraShare, focusSessions, pattern.ordinal, if (phoneOff) 1 else 0).joinToString(",")

    companion object {
        fun decode(s: String?): Habits {
            val n = s?.split(',')?.mapNotNull { it.toIntOrNull() } ?: return Habits()
            if (n.size < 7) return Habits()
            return Habits(
                n[0].coerceIn(0, 100), n[1].coerceIn(0, 100), n[2].coerceIn(0, 100), n[3].coerceIn(0, 100),
                n[4].coerceIn(1, 8), Pattern.entries.getOrElse(n[5]) { Pattern.STEADY }, n[6] == 1,
            )
        }
    }
}

/** How the habits change across the days that are made up. */
enum class Pattern(val label: String) {
    STEADY("Same every day"),
    BETTER("Getting better"),
    WORSE("Getting worse"),
    BAD_WEEK("A bad week"),
}

/** Ready-made settings for the Test screen. */
enum class Preset(val label: String, val habits: Habits) {
    PERFECT("Perfect", Habits(100, 100, 100, 40, 4)),
    GOOD("Good", Habits(85, 80, 85, 30, 4)),
    UP_AND_DOWN("Up and down", Habits(60, 55, 60, 20, 4)),
    STRUGGLING("Struggling", Habits(30, 25, 35, 10, 4)),
}

/** The records made for some days. */
data class Made(val blocks: List<BlockRow>, val sessions: List<SessionRow>, val coins: List<CoinRow>) {
    operator fun plus(o: Made) = Made(blocks + o.blocks, sessions + o.sessions, coins + o.coins)

    companion object {
        val NONE = Made(emptyList(), emptyList(), emptyList())
    }
}

/**
 * Makes up days of habits for the Test screen, the same way the app records real ones: each day has the night
 * that ends with the 6:30 AM wake-up push-ups (sleep 11 PM to 6:30 AM) and the planned focus block at 9 AM.
 * The same settings and seed always make the same days.
 */
object Generator {
    private const val NIGHT_MS = 450 * 60_000L
    private const val SESSION_MS = Rules.SESSION_MINUTES * 60_000L

    /** The chance (0 to 1) that a habit is kept on day [i] of [n], for a slider set to [percent]. */
    fun chance(percent: Int, pattern: Pattern, i: Int, n: Int): Double {
        val p = percent / 100.0
        val t = if (n <= 1) 1.0 else i.toDouble() / (n - 1)
        return when (pattern) {
            Pattern.STEADY -> p
            Pattern.BETTER -> p * (0.25 + 0.75 * t)
            Pattern.WORSE -> p * (1.0 - 0.75 * t)
            Pattern.BAD_WEEK -> if (n >= 7 && i in (n / 2 - 3)..(n / 2 + 3)) 0.0 else p
        }
    }

    /** Days [from] to [to] (both included), made with [h]. */
    fun days(
        from: LocalDate, to: LocalDate, h: Habits, seed: Long, zone: ZoneId, subjects: List<String>,
        id: () -> String,
    ): Made {
        if (from > to || h.phoneOff) return Made.NONE
        val n = (to.toEpochDay() - from.toEpochDay() + 1).toInt()
        var out = Made.NONE
        for (i in 0 until n) {
            val date = from.plusDays(i.toLong())
            val rnd = Random(seed * 1_000_003L + date.toEpochDay())
            out += day(
                date, zone, rnd, subjects, id, h,
                wake = chance(h.wakeOnTime, h.pattern, i, n),
                focus = chance(h.focusKept, h.pattern, i, n),
                night = chance(h.nightKept, h.pattern, i, n),
            )
        }
        return out
    }

    private fun at(d: LocalDate, h: Int, m: Int, zone: ZoneId) = d.atTime(h, m).atZone(zone).toInstant().toEpochMilli()

    private fun day(
        date: LocalDate, zone: ZoneId, rnd: Random, subjects: List<String>, id: () -> String, h: Habits,
        wake: Double, focus: Double, night: Double,
    ): Made {
        // The night that ends this morning.
        val wakeAt = at(date, 6, 30, zone)
        val start = wakeAt - NIGHT_MS
        val onTime = rnd.nextDouble() < wake
        val late = !onTime && rnd.nextBoolean()
        val delay = when {
            onTime -> rnd.nextInt(0, 241)
            late -> rnd.nextInt(8 * 60, 19 * 60)
            else -> Rules.RING_LIMIT_MINUTES * 60
        }
        val pickUps = if (rnd.nextDouble() < night) 0 else rnd.nextInt(1, 5)
        val done = onTime || late
        val sleep = BlockRow(
            clientEventId = id(), queueId = null, blockType = BlockType.SLEEP_WAKE.name,
            habitDay = date.minusDays(1).toString(), slotBucket = "NIGHT", plannedMinutes = 450, targetSessions = 1,
            completedSessions = if (done) 1 else 0,
            status = if (done) BlockStatus.COMPLETED.name else BlockStatus.MISSED.name,
            endReason = if (done) EndReason.PUSHUPS_DONE.name else EndReason.ALARM_TIMEOUT.name,
            startedAtUtc = start, endedAtUtc = wakeAt + delay * 1000L, timezone = zone.id, sessionMs = NIGHT_MS,
            wakeDelaySeconds = delay, lockBreachCount = pickUps, schemaVersion = Rules.SCHEMA_VERSION, ruleVersion = Rules.VERSION,
        )

        // The planned focus block at 9 AM.
        val target = h.focusSessions.coerceIn(1, 8)
        val kept = rnd.nextDouble() < focus
        val count = if (kept) target else rnd.nextInt(0, target)
        val fStart = at(date, 9, 0, zone)
        val blockId = id()
        val sessions = ArrayList<SessionRow>()
        val coins = ArrayList<CoinRow>()
        for (k in 0 until count) {
            val tag = if (subjects.isEmpty()) null else subjects[rnd.nextInt(subjects.size)]
            val doneAt = fStart + (k + 1) * SESSION_MS
            sessions += SessionRow(
                blockId = blockId, sessionIndex = k, subjectTag = tag, heardText = tag?.lowercase(),
                cameraVerified = rnd.nextInt(100) < h.cameraShare, responseLatencyMs = 1_200, mood = null,
                subjectConfirmed = false, coinsAwarded = Rules.COINS_PER_SESSION, completedAtUtc = doneAt,
                schemaVersion = Rules.SCHEMA_VERSION, ruleVersion = Rules.VERSION,
            )
            coins += CoinRow(
                id = id(), amount = Rules.COINS_PER_SESSION, reason = "Focus session ${k + 1}" + (tag?.let { " · $it" } ?: ""),
                refId = "$blockId#$k", habitDay = date.toString(), createdAtUtc = doneAt, ruleVersion = Rules.VERSION,
            )
        }
        val status = Rules.finalStatus(count, target)
        val focusBlock = BlockRow(
            clientEventId = blockId, queueId = null, blockType = BlockType.FOCUS.name, habitDay = date.toString(),
            slotBucket = "MORNING", plannedMinutes = target * Rules.SESSION_MINUTES, targetSessions = target,
            completedSessions = count, status = status.name,
            endReason = if (count == target) EndReason.ALL_SESSIONS_DONE.name else EndReason.NO_VOICE_REPLY.name,
            startedAtUtc = fStart, endedAtUtc = fStart + (count + if (count < target) 1 else 0) * SESSION_MS,
            timezone = zone.id, sessionMs = SESSION_MS, schemaVersion = Rules.SCHEMA_VERSION, ruleVersion = Rules.VERSION,
        )
        return Made(listOf(sleep, focusBlock), sessions, coins)
    }
}
