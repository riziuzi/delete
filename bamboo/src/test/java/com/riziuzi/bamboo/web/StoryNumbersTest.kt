package com.riziuzi.bamboo.web

import com.riziuzi.bamboo.core.Analytics
import com.riziuzi.bamboo.data.BlockRow
import com.riziuzi.bamboo.data.PlanItem
import com.riziuzi.bamboo.data.SessionRow
import com.riziuzi.bamboo.phone.Touches
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/** The stories tell only what was measured. */
class StoryNumbersTest {
    private val zone: ZoneId = ZoneId.of("UTC")
    private val today: LocalDate = LocalDate.of(2026, 12, 24)
    private fun at(d: LocalDate, minute: Int) = d.atStartOfDay(zone).toInstant().toEpochMilli() + minute * 60_000L
    private fun ago(n: Int) = today.minusDays(n.toLong())

    private var n = 0
    private fun block(d: LocalDate, a: Int, ran: Int, plan: Int = ran, end: String = "ALL_SESSIONS_DONE", type: String = "FOCUS", late: Int? = null, picks: Int = 0) = BlockRow(
        clientEventId = "b${n++}", queueId = null, blockType = type, habitDay = d.toString(), slotBucket = "MORNING", plannedMinutes = plan, targetSessions = (plan + 29) / 30,
        completedSessions = if (type == "FOCUS") ran / 30 else 0, status = if (end == "ALL_SESSIONS_DONE" || end == "PUSHUPS_DONE") "COMPLETED" else "BROKEN", endReason = end, startedAtUtc = at(d, a), endedAtUtc = at(d, a + ran),
        timezone = "UTC", sessionMs = 1_800_000L, wakeDelaySeconds = late, lockBreachCount = picks, schemaVersion = 1, ruleVersion = 2,
    )

    private fun night(d: LocalDate, bed: Int, up: Int, late: Int) = block(d.minusDays(1), bed, 1440 - bed + up, end = "PUSHUPS_DONE", type = "SLEEP_WAKE", late = late)

    private fun input(blocks: List<BlockRow>, tag: (BlockRow) -> String = { "Polity" }, plan: List<PlanItem> = emptyList(), now: Int = 1300) = Analytics.Input(
        blocks, blocks.filter { it.blockType == "FOCUS" }.flatMap { b ->
            (0 until b.completedSessions).map {
                SessionRow(blockId = b.clientEventId, sessionIndex = it, subjectTag = tag(b), heardText = "x", responseLatencyMs = 1, coinsAwarded = 10, completedAtUtc = b.startedAtUtc + (it + 1) * 1_800_000L, schemaVersion = 1, ruleVersion = 2)
            }
        }, emptyList(), plan, zone, at(today, now),
    )

    private fun story(i: Analytics.Input, x: StoryNumbers.Extra = StoryNumbers.Extra()) = StoryNumbers.story(i, x, { "jade" }, { "Polity" })

    @Test fun nothingMeasuredMeansNothingToTell() {
        val s = story(input(emptyList()))
        assertEquals(emptyList<Any>(), s["day"])
        listOf("stairs", "last", "hard", "best", "up", "forget", "exam", "door").forEach { assertFalse(it, s.containsKey(it)) }
        assertEquals(listOf(0, 0, 0, 0, 0, 0, 0), s["before"])
        assertTrue(StoryNumbers.kpi(input(emptyList()), StoryNumbers.Extra()).isEmpty())
    }

    @Test fun theHoursUntilTheExam() {
        // 28 days with one hour of Polity each day; Ethics never.
        val i = input((0 until 28).map { block(ago(it), 540, 60) })
        val x = StoryNumbers.Extra(examName = "UPSC Prelims", exam = today.plusDays(84), examFrom = ago(28), need = mapOf("Polity" to 100, "Ethics" to 60), ever = mapOf("Polity" to 28f))
        val c = StoryNumbers.kpi(i, x)["kon-exam"]!!
        assertEquals("100 of 160 h", c["n"])
        assertTrue(c["h"].toString(), c["h"].toString().startsWith("Ethics: 60 h short. Add 75 min on 4 days a week."))
        assertEquals(listOf(63, 76, 18), (story(i, x)["exam"] as Map<*, *>)["reach"])
        // In the first week nobody knows how it goes on: then only the days are counted.
        assertEquals("84 days", StoryNumbers.kpi(input(listOf(block(today, 540, 60))), x)["kon-exam"]!!["n"])
    }

    @Test fun theDayAndTheBreakThatHelped() {
        val i = input(listOf(block(today, 540, 60), block(today, 620, 22, 60, "STOPPED_BY_STUDENT"), block(today, 660, 90)))
        assertEquals(listOf(60, 22, 90), (story(i)["day"] as List<*>).map { (it as Map<*, *>)["m"] })
        val s = StoryNumbers.stairs(i, today)!!
        assertEquals(listOf(60, 22), s.before); assertEquals(90, s.after); assertEquals(18, s.rest)
        assertEquals("1 h 30 min", StoryNumbers.kpi(i, StoryNumbers.Extra())["kon-stop"]!!["n"])
        // The block after the break was shorter: then nobody says that the break helped.
        assertNull(StoryNumbers.stairs(input(listOf(block(today, 540, 60), block(today, 620, 30))), today))
    }

    @Test fun silenceAtACheckInCountsOnlyWhatWasKept() {
        assertEquals(30, StoryNumbers.worked(block(today, 540, 58, 120, "NO_VOICE_REPLY")))
        assertEquals(28, StoryNumbers.worked(block(today, 540, 28, 60, "STOPPED_BY_STUDENT")))
        assertEquals(0, StoryNumbers.worked(block(today, 540, 20, 60, "APP_STOPPED")))
    }

    @Test fun theHardMinuteNeedsFourBlocksThatAgree() {
        val b = listOf(22, 28, 24, 26).mapIndexed { k, m -> block(ago(k + 1), 540, m, 60, "STOPPED_BY_STUDENT") }
        val h = StoryNumbers.hard(input(b + block(ago(6), 540, 41, 60, "STOPPED_BY_STUDENT")), today)!!
        assertEquals(20, h.from); assertEquals(30, h.to); assertEquals(26, h.at); assertEquals(4, h.count)
        assertEquals(41, h.shown.first()); assertEquals(5, h.shown.size)
        assertNull(StoryNumbers.hard(input(b.take(3)), today))
        // Spread over the whole hour, there is no hard minute.
        assertNull(StoryNumbers.hard(input(b + listOf(5, 6, 45, 50, 55, 70, 75).mapIndexed { k, m -> block(ago(k + 8), 540, m, 90, "STOPPED_BY_STUDENT") }), today))
    }

    @Test fun whatAndroidStoppedIsNotABreak() {
        val last = story(input(listOf(block(today, 540, 40, 60, "APP_STOPPED"))))["last"] as Map<*, *>
        assertEquals(false, last["broke"])
        assertEquals(true, (story(input(listOf(block(today, 540, 28, 60, "STOPPED_BY_STUDENT"))))["last"] as Map<*, *>)["broke"])
    }

    @Test fun anEmptyDayAndTheWaysBack() {
        val days = listOf(30, 29, 26, 25, 20, 3, 2)
        val s = story(input(days.map { block(ago(it), 540, 30) }))
        assertEquals(listOf(0, 0, 0, 0, 1, 1, 0), s["before"])
        assertEquals(listOf("28 Nov", "4 Dec", "21 Dec"), (s["came"] as List<*>).map { (it as List<*>)[0] })
        val k = StoryNumbers.kpi(input(days.map { block(ago(it), 540, 30) }), StoryNumbers.Extra())["pan-again"]!!
        assertEquals("16 days", k["n"])
    }

    @Test fun sleepIsOnlyComparedWithTwoNightsOfEach() {
        val blocks = (1..4).flatMap { d -> listOf(night(ago(d), if (d < 3) 1380 else 1439, if (d < 3) 400 else 300, 60), block(ago(d), 540, if (d < 3) 180 else 60)) }
        assertEquals(listOf("7 h +" to 180, "under 6" to 60), StoryNumbers.afterSleep(input(blocks), today))
        assertTrue(StoryNumbers.afterSleep(input(blocks.take(2)), today).isEmpty())
    }

    @Test fun gettingUpAtOnceIsOnlyPraisedWhenItHelped() {
        fun days(good: Int, late: Int) = (1..3).flatMap { listOf(night(ago(it), 1380, 390, 60)) + (0 until good).map { k -> block(ago(it), 500 + k * 60, 30) } } +
            (4..6).flatMap { listOf(night(ago(it), 1380, 390, 900)) + (0 until late).map { k -> block(ago(it), 500 + k * 60, 30) } }
        assertEquals(2, story(input(days(4, 2)))["up"])
        assertFalse(story(input(days(2, 4))).containsKey("up"))
    }

    @Test fun theSubjectLeftAlone() {
        val tags = listOf("History", "History", "Polity", "Old")
        val b = listOf(14, 10, 1, 20).map { block(ago(it), 540, 30) }
        val i = input(b, { tags[b.indexOf(it)] })
        val f = StoryNumbers.forget(i, today, setOf("History", "Polity"))!!
        assertEquals("History", f.name); assertEquals(10, f.days); assertEquals(listOf("10 Dec", "14 Dec"), f.labels); assertEquals(0f, f.at[0], .001f)
        assertNull(StoryNumbers.forget(i, today, setOf("Polity")))
    }

    @Test fun theExam() {
        val x = StoryNumbers.Extra(exam = today.plusDays(84), examFrom = ago(16), examName = "Prelims")
        assertEquals(84, StoryNumbers.exam(x, today)!!.first); assertEquals(.16f, StoryNumbers.exam(x, today)!!.second, .001f)
        assertNull(StoryNumbers.exam(StoryNumbers.Extra(exam = ago(1)), today))
        assertEquals("Time until Prelims", StoryNumbers.kpi(input(emptyList()), x)["kon-exam"]!!["q"])
    }

    @Test fun thePlanIsSplitBySubject() {
        fun item(id: String, subject: String?, minutes: Int) = PlanItem(id, "FOCUS", 540, minutes, false, at(ago(20), 0), subject)
        val plan = listOf(item("a", "Polity", 60), item("b", "History", 90), item("c", null, 30))
        val b = listOf(block(ago(1), 540, 60), block(ago(2), 540, 90))
        val k = StoryNumbers.kpi(input(b, { if (it == b[0]) "polity" else "History" }, plan), StoryNumbers.Extra())["kon-honest"]!!
        assertEquals("3 of 21 h", k["n"])
        assertEquals(listOf(listOf("All", 2.5f, 21f), listOf("History", 1.5f, 10.5f), listOf("Polity", 1f, 7f)), (k["p"] as Map<*, *>)["v"])
    }

    @Test fun closeToTheExamTheGoalIsThreeHours() {
        val b = (1..6).map { block(ago(it), 540, 40) }
        fun last(x: StoryNumbers.Extra) = (StoryNumbers.kpi(input(b), x)["kon-last"]!!["p"] as Map<*, *>)["k"]
        assertEquals("bars", last(StoryNumbers.Extra()))
        assertEquals("bars", last(StoryNumbers.Extra(exam = today.plusDays(200), examFrom = ago(5))))
        assertEquals("goal", last(StoryNumbers.Extra(exam = today.plusDays(30), examFrom = ago(5))))
    }

    @Test fun pickUpsAreOnlyKnownWhenTheyWereCounted() {
        val b = listOf(block(today, 540, 60), block(ago(1), 540, 60))
        val t = listOf(Touches.Touch(at(today, 550), at(today, 551)), Touches.Touch(at(today, 700), 0L))
        assertNull(StoryNumbers.picks(input(b), StoryNumbers.Extra(t, 0L), today))
        assertEquals(1, StoryNumbers.picks(input(b), StoryNumbers.Extra(t, at(today, 500)), today))
        assertNull(StoryNumbers.picks(input(b), StoryNumbers.Extra(t, at(today, 500)), ago(1)))
    }

    @Test fun theBestTwoHours() {
        assertNull(StoryNumbers.bestHours(input(listOf(block(today, 540, 60))), today))
        assertEquals(9, StoryNumbers.bestHours(input((1..4).map { block(ago(it), 540, 120) } + block(ago(1), 1000, 30)), today))
    }
}
