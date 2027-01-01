package com.riziuzi.bamboo.world

import com.riziuzi.bamboo.core.BlockStatus
import com.riziuzi.bamboo.core.BlockType
import com.riziuzi.bamboo.core.EndReason
import com.riziuzi.bamboo.core.Rules
import com.riziuzi.bamboo.core.Worked
import com.riziuzi.bamboo.data.BlockRow
import com.riziuzi.bamboo.data.PlannedBlock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** The three habits that make the weather (handbook Ch 5). */
enum class Habit { SUN, RAIN, COOL }

/** How a habit went on a day: kept, half kept, missed, or nothing planned. */
enum class Band { GOOD, MID, BAD, NONE }

/** The weather one habit brings on one day. Disasters come in three growing steps. */
enum class Weather(val label: String, val habit: Habit?, val disaster: Boolean = false) {
    SUNNY("Sunny", Habit.SUN), CLOUDY("Cloudy", Habit.SUN),
    FROST("Frost", Habit.SUN, true), HARD_FROST("Hard frost", Habit.SUN, true), DEEP_FREEZE("Deep freeze", Habit.SUN, true),
    RAIN("Gentle rain", Habit.RAIN), DRIZZLE("Drizzle", Habit.RAIN),
    DROUGHT("Drought", Habit.RAIN, true), FAMINE("Famine", Habit.RAIN, true), DISEASE("Disease", Habit.RAIN, true),
    COOL_NIGHT("Cool night", Habit.COOL), WARM_NIGHT("Warm night", Habit.COOL),
    ENDLESS_SUN("Endless sun", Habit.COOL, true), HEATWAVE("Heatwave", Habit.COOL, true), SEVERE_HEAT("Severe heatwave", Habit.COOL, true),
    CALM("Calm", null),
}

/** What a day's scores were worked out from; used for the plain-words notes under the weather. */
data class Facts(
    val wakes: Int = 0,
    val onTime: Int = 0,
    /** The latest wake-up that was done late, in minutes after the alarm (0 if none). */
    val lateMinutes: Int = 0,
    val sessionsDone: Int = 0,
    val sessionsTarget: Int = 0,
    val nights: Int = 0,
    val pickUps: Int = 0,
    val endedEarly: Int = 0,
    /** Planned sleeps that never started. */
    val sleepsSkipped: Int = 0,
) {
    operator fun plus(o: Facts) = Facts(
        wakes + o.wakes, onTime + o.onTime, maxOf(lateMinutes, o.lateMinutes), sessionsDone + o.sessionsDone,
        sessionsTarget + o.sessionsTarget, nights + o.nights, pickUps + o.pickUps, endedEarly + o.endedEarly,
        sleepsSkipped + o.sleepsSkipped,
    )

    fun encode(): String =
        listOf(wakes, onTime, lateMinutes, sessionsDone, sessionsTarget, nights, pickUps, endedEarly, sleepsSkipped).joinToString(",")

    companion object {
        fun decode(s: String): Facts {
            val n = s.split(',').map { it.toIntOrNull() ?: 0 } + List(9) { 0 }
            return Facts(n[0], n[1], n[2], n[3], n[4], n[5], n[6], n[7], n[8])
        }
    }
}

/** One record's part in a day's weather: its [score] for one habit and how much it counts ([weight]). */
data class Mark(val day: String, val habit: Habit, val score: Double, val weight: Int = 1, val facts: Facts = Facts())

/** A day's three scores from 0 to 1; null when that habit had nothing planned (or nothing finished yet). */
data class DayScores(val sun: Double? = null, val rain: Double? = null, val cool: Double? = null, val facts: Facts = Facts())

/** How far each disaster has grown (0 = none, up to 3). */
data class Stress(val cold: Int = 0, val dry: Int = 0, val heat: Int = 0) {
    fun encode() = "$cold,$dry,$heat"

    companion object {
        fun decode(s: String): Stress {
            val n = s.split(',').map { it.toIntOrNull() ?: 0 } + List(3) { 0 }
            return Stress(n[0].coerceIn(0, ClimateRules.MAX_STRESS), n[1].coerceIn(0, ClimateRules.MAX_STRESS), n[2].coerceIn(0, ClimateRules.MAX_STRESS))
        }
    }
}

/** One day's weather: its scores, the disaster levels after it, and the weather for each habit. */
data class DayClimate(
    val day: String,
    val scores: DayScores,
    val stress: Stress,
    val sun: Weather,
    val rain: Weather,
    val cool: Weather,
) {
    val all: List<Weather> get() = listOf(sun, rain, cool)
    val disasters: List<Weather> get() = all.filter { it.disaster }
    fun outcome(): String = "${sun.name},${rain.name},${cool.name}"
}

/**
 * Habit-to-climate rules (handbook Ch 5), pure so the cloud can later run exactly the same ones. Each day gets
 * three scores from 0 to 1:
 *  - sun: that morning's wake-up push-ups, done on time;
 *  - rain: the focus sessions finished that day (each one ends with its voice check-in);
 *  - cool: the face-down phone lock through the night (or nap) that ended that day.
 * A habit kept (0.85 or more) brings fair weather, half kept brings mild weather, and missed (below 0.4) brings
 * a disaster that grows one step for each missed day (Frost → Hard frost → Deep freeze, Drought → Famine →
 * Disease, Endless sun → Heatwave → Severe heatwave) and eases one step on every day that is not missed.
 * Days are always worked out one after another from the first day, so the same records always give the same
 * weather, however long the app was closed (the catch-up after time away, Ch 10).
 */
object ClimateRules {
    const val VERSION = 2

    /** A habit kept: fair weather. */
    const val GOOD_AT = 0.85

    /** Below this a habit counts as missed: a disaster step. */
    const val BAD_BELOW = 0.4

    const val MAX_STRESS = 3

    /** Push-ups within this long after the alarm are on time (full sun). */
    const val ON_TIME_SECONDS = 5 * 60

    /** Push-ups done late give at most this much sun (cloudy: only on-time push-ups bring full sun)... */
    const val LATE_TOP = 0.8

    /** ...and at least this much (still cloudy, never a disaster). */
    const val LATE_FLOOR = 0.45

    /** Each pick-up of the phone during the sleep lock takes this much off that night's cool. */
    const val BREACH_COST = 0.25

    private const val LATE_LIMIT_SECONDS = Rules.RING_LIMIT_MINUTES * 60

    fun band(v: Double?): Band = when {
        v == null -> Band.NONE
        v >= GOOD_AT -> Band.GOOD
        v < BAD_BELOW -> Band.BAD
        else -> Band.MID
    }

    /** One wake-up's sun: push-ups within 5 minutes of the alarm = 1; later = 0.8 down to 0.45 (cloudy); none = 0. */
    fun wakeScore(pushupsDone: Boolean, delaySeconds: Int?): Double {
        if (!pushupsDone) return 0.0
        val d = (delaySeconds ?: 0).coerceAtLeast(0)
        if (d <= ON_TIME_SECONDS) return 1.0
        val t = ((d - ON_TIME_SECONDS).toDouble() / (LATE_LIMIT_SECONDS - ON_TIME_SECONDS)).coerceIn(0.0, 1.0)
        return LATE_TOP - (LATE_TOP - LATE_FLOOR) * t
    }

    /** One night's cool: the share of the night kept until the alarm, less 0.25 for each pick-up of the phone. */
    fun restScore(keptShare: Double, pickUps: Int): Double =
        (keptShare.coerceIn(0.0, 1.0) - BREACH_COST * pickUps.coerceAtLeast(0)).coerceIn(0.0, 1.0)

    /** Adds up the marks of each day: sun and cool are the average of the day's wake-ups and nights; rain is sessions done out of sessions planned. */
    fun days(marks: List<Mark>): Map<String, DayScores> = marks.groupBy { it.day }.mapValues { (_, list) ->
        fun avg(h: Habit): Double? {
            val m = list.filter { it.habit == h && it.weight > 0 }
            if (m.isEmpty()) return null
            return m.sumOf { it.score * it.weight } / m.sumOf { it.weight }
        }
        DayScores(avg(Habit.SUN), avg(Habit.RAIN), avg(Habit.COOL), list.fold(Facts()) { a, m -> a + m.facts })
    }

    private fun next(level: Int, b: Band): Int = if (b == Band.BAD) minOf(MAX_STRESS, level + 1) else maxOf(0, level - 1)

    fun weather(h: Habit, b: Band, level: Int): Weather = when (b) {
        Band.NONE -> Weather.CALM
        Band.GOOD -> when (h) { Habit.SUN -> Weather.SUNNY; Habit.RAIN -> Weather.RAIN; Habit.COOL -> Weather.COOL_NIGHT }
        Band.MID -> when (h) { Habit.SUN -> Weather.CLOUDY; Habit.RAIN -> Weather.DRIZZLE; Habit.COOL -> Weather.WARM_NIGHT }
        Band.BAD -> {
            val steps = when (h) {
                Habit.SUN -> listOf(Weather.FROST, Weather.HARD_FROST, Weather.DEEP_FREEZE)
                Habit.RAIN -> listOf(Weather.DROUGHT, Weather.FAMINE, Weather.DISEASE)
                Habit.COOL -> listOf(Weather.ENDLESS_SUN, Weather.HEATWAVE, Weather.SEVERE_HEAT)
            }
            steps[(level - 1).coerceIn(0, steps.lastIndex)]
        }
    }

    /** One day after [prev]: its weather, and how far each disaster has grown after it. */
    fun step(prev: Stress, day: String, s: DayScores): DayClimate {
        val sb = band(s.sun)
        val rb = band(s.rain)
        val cb = band(s.cool)
        val st = Stress(next(prev.cold, sb), next(prev.dry, rb), next(prev.heat, cb))
        return DayClimate(day, s, st, weather(Habit.SUN, sb, st.cold), weather(Habit.RAIN, rb, st.dry), weather(Habit.COOL, cb, st.heat))
    }

    /** Every day from [from] to [to], one after another, starting from [start]. A day with no marks is calm. */
    fun run(from: LocalDate, to: LocalDate, start: Stress, scores: Map<String, DayScores>): List<DayClimate> {
        val out = ArrayList<DayClimate>()
        var s = start
        var d = from
        while (d <= to) {
            val key = d.toString()
            val c = step(s, key, scores[key] ?: DayScores())
            out += c
            s = c.stress
            d = d.plusDays(1)
        }
        return out
    }
}

/** Turns the phone's records (finished blocks and the plan's expected blocks) into weather marks. */
object ClimateMarks {
    private fun zone(id: String): ZoneId = try { ZoneId.of(id) } catch (e: Exception) { ZoneId.systemDefault() }

    private fun dayOf(utc: Long, tz: String): String = Instant.ofEpochMilli(utc).atZone(zone(tz)).toLocalDate().toString()

    /**
     * Marks from [blocks] and [planned]. Blocks still running count for nothing yet. A planned block that never
     * started counts as missed. A focus block counts on the day it started; a sleep counts on the day of its
     * wake-up alarm (the night that ended that morning). [away]: the mornings without an alarm. A night that was missed
     * then was not missed at all.
     */
    fun of(blocks: List<BlockRow>, planned: List<PlannedBlock>, away: Set<String> = emptySet()): List<Mark> {
        val out = ArrayList<Mark>()
        val started = blocks.flatMap { listOfNotNull(it.queueId, it.planRef) }.toHashSet()
        // Round 14 (plan A): a planned copy marked missed at its time but done later (a grey lantern pulled down)
        // counts as done: the late run is its mark, and the missed note gives way to it.
        val doneLater = blocks.filter { it.status != BlockStatus.MISSED.name }.mapNotNull { it.planRef }.toHashSet()
        // A continued block has more than one run: together they are one mark, by their minutes, on the day it was planned.
        val more = blocks.filter { it.blockType == BlockType.FOCUS.name && it.gap > 0 && it.planRef != null && it.status != BlockStatus.IN_PROGRESS.name }.groupBy { it.planRef!! }
        val length = planned.associate { it.id to ((it.plannedEndUtc - it.plannedStartUtc) / 60_000L).toInt() }
        val seen = HashSet<String>()
        for (b in blocks) {
            if (b.status == BlockStatus.IN_PROGRESS.name) continue
            val runs = b.planRef?.let(more::get)
            if (b.gap > 0 && b.blockType == BlockType.FOCUS.name) {
                if (runs != null && !seen.add(b.planRef)) continue
                val all = runs ?: listOf(b)
                val want = maxOf(length[b.planRef] ?: 0, all.maxOf { Worked.plannedMinutes(it) }, 1)
                val kept = all.sumOf { Worked.keptMinutes(it) }.coerceAtMost(want)
                out += Mark(b.habitDay, Habit.RAIN, kept.toDouble() / want, Worked.halves(want), Facts(sessionsDone = Worked.halves(kept), sessionsTarget = Worked.halves(want)))
                continue
            }
            if (b.status == BlockStatus.MISSED.name && b.queueId != null && b.queueId in doneLater) continue
            when (b.blockType) {
                BlockType.FOCUS.name -> {
                    val target = b.targetSessions.coerceAtLeast(1)
                    val done = b.completedSessions.coerceIn(0, target)
                    out += Mark(b.habitDay, Habit.RAIN, done.toDouble() / target, target, Facts(sessionsDone = done, sessionsTarget = target))
                }
                BlockType.SLEEP_WAKE.name -> {
                    val day = dayOf(b.startedAtUtc + b.sessionMs, b.timezone)
                    val done = b.status == BlockStatus.COMPLETED.name
                    if (!done && day in away) continue
                    val delay = b.wakeDelaySeconds ?: 0
                    val onTime = done && delay <= ClimateRules.ON_TIME_SECONDS
                    out += Mark(
                        day, Habit.SUN, ClimateRules.wakeScore(done, b.wakeDelaySeconds),
                        facts = Facts(wakes = 1, onTime = if (onTime) 1 else 0, lateMinutes = if (done && !onTime) (delay + 59) / 60 else 0),
                    )
                    val toAlarm = done || b.endReason == EndReason.ALARM_TIMEOUT.name
                    val kept = if (toAlarm || b.sessionMs <= 0) 1.0 else ((b.endedAtUtc ?: b.startedAtUtc) - b.startedAtUtc).toDouble() / b.sessionMs
                    out += Mark(
                        day, Habit.COOL, ClimateRules.restScore(kept, b.lockBreachCount),
                        facts = Facts(nights = 1, pickUps = b.lockBreachCount, endedEarly = if (kept < 1.0) 1 else 0),
                    )
                }
            }
        }
        for (p in planned) {
            if (p.id in started) continue
            when (p.blockType) {
                BlockType.FOCUS.name -> {
                    val target = p.targetSessions.coerceAtLeast(1)
                    out += Mark(p.habitDay, Habit.RAIN, 0.0, target, Facts(sessionsTarget = target))
                }
                BlockType.SLEEP_WAKE.name -> {
                    val day = dayOf(p.plannedEndUtc, p.timezone)
                    if (day in away) continue
                    out += Mark(day, Habit.SUN, 0.0, facts = Facts(wakes = 1))
                    out += Mark(day, Habit.COOL, 0.0, facts = Facts(nights = 1, sleepsSkipped = 1))
                }
            }
        }
        return out
    }
}
