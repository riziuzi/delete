package com.riziuzi.bamboo.world

import com.riziuzi.bamboo.core.BlockStatus
import com.riziuzi.bamboo.core.EndReason
import com.riziuzi.bamboo.data.BlockRow
import com.riziuzi.bamboo.data.PlannedBlock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

/** Habit-to-climate rules (handbook Ch 5) and the catch-up after time away (Ch 10). */
class ClimateRulesTest {
    private val d0: LocalDate = LocalDate.of(2026, 12, 1)
    private fun day(i: Int) = d0.plusDays(i.toLong())
    private fun at(d: LocalDate, h: Int, m: Int = 0) = d.atTime(h, m).toInstant(ZoneOffset.UTC).toEpochMilli()
    private val night = 450 * 60_000L // 23:00 to 06:30

    /** A night's sleep that ends with the wake-up alarm on the morning of [wake]. */
    private fun sleep(
        id: String, wake: LocalDate, status: BlockStatus, reason: EndReason, delaySeconds: Int? = null,
        pickUps: Int = 0, keptShare: Double = 1.0, queueId: String? = null,
    ): BlockRow {
        val start = at(wake, 6, 30) - night
        val end = if (keptShare < 1.0) start + (night * keptShare).toLong() else at(wake, 6, 30) + (delaySeconds ?: 0) * 1000L
        return BlockRow(
            clientEventId = id, queueId = queueId, blockType = "SLEEP_WAKE", habitDay = wake.minusDays(1).toString(), slotBucket = "NIGHT",
            plannedMinutes = 450, targetSessions = 1, completedSessions = if (status == BlockStatus.COMPLETED) 1 else 0,
            status = status.name, endReason = reason.name, startedAtUtc = start, endedAtUtc = end, timezone = "UTC",
            sessionMs = night, wakeDelaySeconds = delaySeconds, lockBreachCount = pickUps, schemaVersion = 1, ruleVersion = 1,
        )
    }

    private fun focus(id: String, d: LocalDate, done: Int, target: Int, status: BlockStatus = BlockStatus.COMPLETED) = BlockRow(
        clientEventId = id, queueId = null, blockType = "FOCUS", habitDay = d.toString(), slotBucket = "MORNING",
        plannedMinutes = target * 30, targetSessions = target, completedSessions = done, status = status.name,
        endReason = if (status == BlockStatus.IN_PROGRESS) null else EndReason.ALL_SESSIONS_DONE.name, startedAtUtc = at(d, 9),
        endedAtUtc = at(d, 9) + target * 1_800_000L, timezone = "UTC", sessionMs = 1_800_000L, schemaVersion = 1, ruleVersion = 1,
    )

    private fun planned(id: String, type: String, startUtc: Long, minutes: Int, target: Int) = PlannedBlock(
        id = id, blockType = type, habitDay = java.time.Instant.ofEpochMilli(startUtc).atZone(ZoneOffset.UTC).toLocalDate().toString(),
        slotBucket = "MORNING", plannedStartUtc = startUtc, plannedEndUtc = startUtc + minutes * 60_000L, targetSessions = target,
        timezone = "UTC", createdAtUtc = startUtc,
    )

    /** The test week: a good day, a half day, then slipping, a quiet day, worse, worst, and a good day again. */
    private fun week(): Pair<List<BlockRow>, List<PlannedBlock>> {
        val blocks = listOf(
            sleep("s0", day(0), BlockStatus.COMPLETED, EndReason.PUSHUPS_DONE, delaySeconds = 60),
            focus("f0", day(0), 4, 4),
            sleep("s1", day(1), BlockStatus.COMPLETED, EndReason.PUSHUPS_DONE, delaySeconds = 720, pickUps = 1),
            focus("f1", day(1), 2, 4, BlockStatus.PARTIAL),
            sleep("s2", day(2), BlockStatus.MISSED, EndReason.ALARM_TIMEOUT, delaySeconds = 1200),
            focus("f2", day(2), 0, 4, BlockStatus.MISSED),
            // Day 3: the planned sleep and focus never started (below). Day 4: nothing at all.
            sleep("s5", day(5), BlockStatus.MISSED, EndReason.STOPPED_BY_STUDENT, keptShare = 0.5),
            focus("f5", day(5), 0, 2, BlockStatus.MISSED),
            sleep("s6", day(6), BlockStatus.MISSED, EndReason.ALARM_TIMEOUT, delaySeconds = 1200, pickUps = 4),
            focus("f6", day(6), 0, 2, BlockStatus.MISSED),
            sleep("s7", day(7), BlockStatus.COMPLETED, EndReason.PUSHUPS_DONE, delaySeconds = 30, queueId = "plan-sleep@${day(6)}"),
            focus("f7", day(7), 4, 4),
            focus("f7-running", day(7), 0, 4, BlockStatus.IN_PROGRESS), // still running: counts for nothing yet
        )
        val plan = listOf(
            planned("plan-sleep@${day(2)}", "SLEEP_WAKE", at(day(2), 23), 450, 1),
            planned("plan-focus@${day(3)}", "FOCUS", at(day(3), 9), 120, 4),
            planned("plan-sleep@${day(6)}", "SLEEP_WAKE", at(day(6), 23), 450, 1), // this one did start (s7)
        )
        return blocks to plan
    }

    private val expected = listOf(
        listOf(Weather.SUNNY, Weather.RAIN, Weather.COOL_NIGHT),
        listOf(Weather.CLOUDY, Weather.DRIZZLE, Weather.WARM_NIGHT),
        listOf(Weather.FROST, Weather.DROUGHT, Weather.COOL_NIGHT),
        listOf(Weather.HARD_FROST, Weather.FAMINE, Weather.ENDLESS_SUN),
        listOf(Weather.CALM, Weather.CALM, Weather.CALM),
        listOf(Weather.HARD_FROST, Weather.FAMINE, Weather.WARM_NIGHT),
        listOf(Weather.DEEP_FREEZE, Weather.DISEASE, Weather.ENDLESS_SUN),
        listOf(Weather.SUNNY, Weather.RAIN, Weather.COOL_NIGHT),
    )

    private fun weekClimate(): List<DayClimate> {
        val (blocks, plan) = week()
        return ClimateRules.run(day(0), day(7), Stress(), ClimateRules.days(ClimateMarks.of(blocks, plan)))
    }

    /** Round 14 (plan A): a planned block that wasn't done at its time but was done later the same day counts as done. */
    @Test
    fun aPlannedBlockDoneLateCountsAsDone() {
        val ref = "plan-focus@${day(3)}"
        val plan = listOf(planned(ref, "FOCUS", at(day(3), 9), 120, 4))
        val missedAtItsTime = focus("m3", day(3), 0, 4, BlockStatus.MISSED).copy(queueId = ref, planRef = ref)
        val late = focus("l3", day(3), 4, 4).copy(startedAtUtc = at(day(3), 15), endedAtUtc = at(day(3), 17), planRef = ref)
        fun rain(blocks: List<BlockRow>) = ClimateMarks.of(blocks, plan).filter { it.habit == Habit.RAIN }
        assertEquals(listOf(0.0), rain(emptyList()).map { it.score }) // never started: missed
        assertEquals(listOf(0.0), rain(listOf(missedAtItsTime)).map { it.score })
        assertEquals(listOf(1.0), rain(listOf(late)).map { it.score }) // pulled down late: done, and not missed too
        assertEquals(listOf(1.0), rain(listOf(missedAtItsTime, late)).map { it.score }) // the missed note gives way
    }

    @Test
    fun scoresForOneRecord() {
        assertEquals(1.0, ClimateRules.wakeScore(true, 0), 1e-9)
        assertEquals(1.0, ClimateRules.wakeScore(true, 300), 1e-9) // within 5 minutes: on time
        assertEquals(Band.MID, ClimateRules.band(ClimateRules.wakeScore(true, 301))) // any later: cloudy, not full sun
        assertEquals(ClimateRules.LATE_FLOOR, ClimateRules.wakeScore(true, 1200), 1e-9) // 20 minutes late: still cloudy, not frost
        assertEquals(0.0, ClimateRules.wakeScore(false, 60), 1e-9)
        assertEquals(1.0, ClimateRules.restScore(1.0, 0), 1e-9)
        assertEquals(0.75, ClimateRules.restScore(1.0, 1), 1e-9)
        assertEquals(0.0, ClimateRules.restScore(1.0, 4), 1e-9)
        assertEquals(0.5, ClimateRules.restScore(0.5, 0), 1e-9)
        assertEquals(Band.BAD, ClimateRules.band(0.39))
        assertEquals(Band.MID, ClimateRules.band(0.4))
        assertEquals(Band.GOOD, ClimateRules.band(0.85))
        assertEquals(Band.NONE, ClimateRules.band(null))
    }

    @Test
    fun habitsMakeTheWeekWeather() {
        val week = weekClimate()
        assertEquals((0..7).map { day(it).toString() }, week.map { it.day })
        assertEquals(expected, week.map { it.all })
        assertEquals(
            listOf(Stress(), Stress(), Stress(1, 1, 0), Stress(2, 2, 1), Stress(1, 1, 0), Stress(2, 2, 0), Stress(3, 3, 1), Stress(2, 2, 0)),
            week.map { it.stress },
        )
        // A night counts on the morning it ends; the running focus block is left out.
        assertEquals(4, week[7].scores.facts.sessionsTarget)
        assertEquals(1, week[3].scores.facts.sleepsSkipped)
        assertEquals(12, week[1].scores.facts.lateMinutes)
    }

    @Test
    fun catchUpIsTheSameHoweverOftenTheAppOpened() {
        val (blocks, plan) = week()
        val scores = ClimateRules.days(ClimateMarks.of(blocks, plan))
        val allAtOnce = ClimateRules.run(day(0), day(7), Stress(), scores)
        // Opened on day 2, day 5 and day 7: each opening steps on from where the last one stopped.
        val a = ClimateRules.run(day(0), day(2), Stress(), scores)
        val b = ClimateRules.run(day(3), day(5), a.last().stress, scores)
        val c = ClimateRules.run(day(6), day(7), b.last().stress, scores)
        assertEquals(allAtOnce, a + b + c)
        // A day saved and read back gives the same weather.
        val back = DayClimate(
            allAtOnce[6].day, DayScores(allAtOnce[6].scores.sun, allAtOnce[6].scores.rain, allAtOnce[6].scores.cool, Facts.decode(allAtOnce[6].scores.facts.encode())),
            Stress.decode(allAtOnce[6].stress.encode()), allAtOnce[6].sun, allAtOnce[6].rain, allAtOnce[6].cool,
        )
        assertEquals(allAtOnce[6], back)
    }

    @Test
    fun disastersGrowAndEaseOneStepADay() {
        val bad = DayScores(0.0, 0.0, 0.0)
        val good = DayScores(1.0, 1.0, 1.0)
        val days = (0 until 6).associate { day(it).toString() to if (it < 4) bad else good }
        val run = ClimateRules.run(day(0), day(5), Stress(), days)
        assertEquals(listOf(Weather.FROST, Weather.HARD_FROST, Weather.DEEP_FREEZE, Weather.DEEP_FREEZE), run.take(4).map { it.sun })
        assertEquals(listOf(1, 2, 3, 3, 2, 1), run.map { it.stress.dry })
        // After the habit is back, the next miss starts from where the disaster had eased to.
        val again = ClimateRules.step(run.last().stress, day(6).toString(), bad)
        assertEquals(Weather.FAMINE, again.rain)
        assertTrue(run.last().all.none { it.disaster })
    }
}
