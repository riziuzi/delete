package com.riziuzi.bamboo.core

import com.riziuzi.bamboo.data.BlockRow
import com.riziuzi.bamboo.data.PlanItem
import com.riziuzi.bamboo.data.SessionRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

class AnalyticsTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private fun at(d: LocalDate, h: Int, m: Int = 0) = d.atTime(h, m).atZone(zone).toInstant().toEpochMilli()

    // Tue 22 Dec 2026.
    private val tue = LocalDate.of(2026, 12, 22)

    private fun focus(id: String, start: Long, sessions: Int, sessionMin: Int = 30) = BlockRow(
        clientEventId = id, queueId = null, blockType = BlockType.FOCUS.name, habitDay = Rules.habitDay(start, zone).toString(),
        slotBucket = "MORNING", plannedMinutes = sessions * sessionMin, targetSessions = sessions, completedSessions = sessions,
        status = BlockStatus.COMPLETED.name, endReason = null, startedAtUtc = start, endedAtUtc = start + sessions * sessionMin * 60_000L,
        timezone = zone.id, sessionMs = sessionMin * 60_000L, schemaVersion = 1, ruleVersion = 1,
    )

    private fun sleep(id: String, bed: Long, up: Long, delaySec: Int?) = BlockRow(
        clientEventId = id, queueId = null, blockType = BlockType.SLEEP_WAKE.name, habitDay = Rules.habitDay(bed, zone).toString(),
        slotBucket = "NIGHT", plannedMinutes = 480, targetSessions = 1, completedSessions = 1, status = BlockStatus.COMPLETED.name,
        endReason = "PUSHUPS_DONE", startedAtUtc = bed, endedAtUtc = up, timezone = zone.id, sessionMs = up - bed,
        wakeDelaySeconds = delaySec, schemaVersion = 1, ruleVersion = 1,
    )

    private fun sessions(b: BlockRow, vararg subjects: String?, heard: String? = null, camera: Boolean = true) =
        subjects.mapIndexed { k, t ->
            SessionRow(b.clientEventId, k, t, heard ?: t?.lowercase(), camera, null, coinsAwarded = 10,
                completedAtUtc = b.startedAtUtc + (k + 1) * b.sessionMs, schemaVersion = 1, ruleVersion = 1)
        }

    private fun plan(start: Int, min: Int, subject: String? = null) =
        PlanItem("p$start", BlockType.FOCUS.name, start, min, nap = false, createdAtUtc = 0, subject = subject)

    private fun input(blocks: List<BlockRow>, sessions: List<SessionRow>, now: Long, misses: List<Analytics.Miss> = emptyList(), plan: List<PlanItem> = emptyList()) =
        Analytics.Input(blocks, sessions, misses, plan, zone, now)

    @Test fun anEmptyDayIsEmptyNotBroken() {
        val d = Analytics.day(input(emptyList(), emptyList(), at(tue, 12)), tue)
        assertTrue(d.empty)
        assertEquals(0, d.focusMinutes)
        assertNull(d.deskShare)
        assertEquals(36, d.strip.size)
        assertTrue(d.strip.all { it == Analytics.Cell.EMPTY })
        assertEquals(0, d.answers.total)
        assertNull(d.lastNight)
    }

    @Test fun aDayCountsMinutesSubjectsAndTheStrip() {
        val b = focus("a", at(tue, 9), 3)
        val ss = sessions(b, "Polity", "Polity", null, heard = null).let { it.take(2) + it[2].copy(heardText = "umm") }
        val d = Analytics.day(input(listOf(b), ss, at(tue, 18)), tue)
        assertEquals(90, d.focusMinutes)
        assertEquals(listOf("Polity" to 60), d.subjects)
        assertEquals(1f, d.deskShare!!, 0.001f)
        // 9:00 is the 7th half hour after 6:00; 9:00, 9:30 and 10:00 are studied.
        assertEquals(Analytics.Cell.STUDIED, d.strip[6])
        assertEquals(Analytics.Cell.STUDIED, d.strip[8])
        assertEquals(Analytics.Cell.EMPTY, d.strip[9])
        assertEquals(Analytics.Answers(2, 1, 0), d.answers)
    }

    @Test fun missesShowRedAndPlannedTimeLaterShowsAsPlanned() {
        val b = focus("a", at(tue, 9), 1)
        val miss = Analytics.Miss(at(tue, 9, 30), at(tue, 10), yes = false)
        val d = Analytics.day(input(listOf(b), sessions(b, "Maths"), at(tue, 12), listOf(miss), listOf(plan(15 * 60, 60))), tue)
        assertEquals(Analytics.Cell.NO_ANSWER, d.strip[7])
        assertEquals(Analytics.Cell.PLANNED, d.strip[18])
        assertEquals(Analytics.Cell.PLANNED, d.strip[19])
        assertEquals(1, d.answers.missed)
    }

    @Test fun plannedTimeThatPassedUnstudiedIsGrey() {
        val d = Analytics.day(input(emptyList(), emptyList(), at(tue, 20), plan = listOf(plan(15 * 60, 30))), tue)
        assertEquals(Analytics.Cell.NOT, d.strip[18])
    }

    @Test fun aSessionEndingAtMidnightBelongsToTheDayItRanIn() {
        val b = focus("late", at(tue, 23, 30), 1)
        val i = input(listOf(b), sessions(b, "History"), at(tue.plusDays(1), 9))
        assertEquals(30, Analytics.day(i, tue).focusMinutes)
        assertEquals(0, Analytics.day(i, tue.plusDays(1)).focusMinutes)
    }

    @Test fun lastNightIsTheSleepThatEndedThatMorning() {
        val s = sleep("n", at(tue.minusDays(1), 23, 12), at(tue, 6, 34), 240)
        val n = Analytics.day(input(listOf(s), emptyList(), at(tue, 12)), tue).lastNight!!
        assertEquals(23.2f, n.bed, 0.01f)
        assertEquals(30.5667f, n.up, 0.01f)
        assertEquals(4, n.wakeMinutes)
    }

    @Test fun anAfternoonNapDoesNotHideTheNight() {
        val night = sleep("n", at(tue.minusDays(1), 23), at(tue, 6, 30), 60)
        val nap = sleep("p", at(tue, 14), at(tue, 14, 30), null)
        assertEquals(23f, Analytics.nightBefore(input(listOf(night, nap), emptyList(), at(tue, 18)), tue)!!.bed, 0.01f)
    }

    @Test fun theWeekRunsMondayToSundayAndComparesWithTheWeekBefore() {
        val mon = LocalDate.of(2026, 12, 21)
        val sun = LocalDate.of(2026, 12, 27)
        val a = focus("a", at(mon, 9), 2)
        val b = focus("b", at(sun, 9), 1)
        val c = focus("c", at(mon.minusDays(1), 9), 4) // the Sunday before: last week
        val i = input(listOf(a, b, c), sessions(a, "Polity", "Polity") + sessions(b, "Maths") + sessions(c, "Maths", "Maths", "Maths", "Maths"), at(sun, 20))
        val w = Analytics.week(i, tue)
        assertEquals(mon, w.start)
        assertEquals(listOf(60, 0, 0, 0, 0, 0, 30), w.minutes)
        assertEquals(listOf(0, 0, 0, 0, 0, 0, 120), w.lastMinutes)
        assertEquals(90, w.total)
        assertEquals(120, w.lastTotal)
        // Monday 9 to 10 holds 60 minutes; the first column is 6 am.
        assertEquals(60, w.hours[0][3])
        assertEquals(9, w.best)
    }

    @Test fun theWeakestHourIsAPlannedOneThatIsNotTheBest() {
        val a = focus("a", at(tue, 9), 4)
        val i = input(listOf(a), sessions(a, "Polity", "Polity", "Polity", "Polity"), at(tue, 20), plan = listOf(plan(9 * 60, 120), plan(14 * 60, 60, "Maths")))
        val w = Analytics.week(i, tue)
        assertEquals(9, w.best)
        assertEquals(14, w.weakest)
    }

    @Test fun wordsLeaveOutCommonOnesAndRememberTheirSubject() {
        val b = focus("a", at(tue, 9), 3)
        val ss = listOf(
            SessionRow("a", 0, "History", "I was reading the Mughals and Akbar", true, null, coinsAwarded = 10, completedAtUtc = at(tue, 9, 30), schemaVersion = 1, ruleVersion = 1),
            SessionRow("a", 1, "History", "akbar again, mughals", true, null, coinsAwarded = 10, completedAtUtc = at(tue, 10), schemaVersion = 1, ruleVersion = 1),
            SessionRow("a", 2, null, "✓ at night", false, null, coinsAwarded = 5, completedAtUtc = at(tue, 10, 30), schemaVersion = 1, ruleVersion = 1),
        )
        val w = Analytics.words(ss)
        assertEquals(listOf("akbar", "mughals", "again"), w.map { it.word })
        assertEquals(2, w[0].count)
        assertEquals("History", w[0].subject)
        assertFalse(w.any { it.word == "the" || it.word == "reading" })
        // A night ✓ counts as answered.
        assertEquals(Analytics.Answers(3, 0, 0), Analytics.answers(ss, emptyList()))
    }

    @Test fun theMonthMarksDaysToComeAndCountsWeeks() {
        val dec = YearMonth.of(2026, 12)
        val a = focus("a", at(tue, 9), 2)
        val s = sleep("n", at(tue.minusDays(1), 23), at(tue, 6, 30), 300)
        val m = Analytics.month(input(listOf(a, s), sessions(a, "Polity", "Maths"), at(tue, 20)), dec)
        assertEquals(31, m.days.size)
        assertEquals(60, m.days[21])
        assertEquals(-1, m.days[22])
        assertEquals(0, m.days[0])
        assertEquals(4, m.weeks.size) // Mondays 30 Nov, 7, 14, 21 Dec; the week of the 28th has not begun
        assertEquals(52, m.weeks[3].first)
        // Round 15: a day's average over the week's days so far (Mon 21 and Tue 22): 1 h over 2 days.
        assertEquals(0.5f, m.weeks[3].second, 0.001f)
        assertEquals(LocalDate.of(2026, 12, 21) to LocalDate.of(2026, 12, 22), m.weekSpans[3])
        // The first week starts on the 1st (Tue), not on Monday 30 Nov.
        assertEquals(LocalDate.of(2026, 12, 1), m.weekSpans[0].first)
        assertEquals(mapOf("Polity" to 15, "Maths" to 15), m.subjectsByWeek[3])
        assertEquals(listOf(5), m.mornings)
        assertNotNull(m.bedByWeek[3])
    }

    @Test fun highlightsComeOnSundayEveningAndOnTheFirst() {
        val sun = LocalDate.of(2026, 12, 27)
        assertTrue(Analytics.highlightsDue(at(sun, 18), zone))
        assertFalse(Analytics.highlightsDue(at(sun, 17), zone))
        assertFalse(Analytics.highlightsDue(at(tue, 20), zone))
        assertTrue(Analytics.highlightsDue(at(LocalDate.of(2027, 1, 1), 8), zone))
        assertEquals("2026-12-21", Analytics.highlightsKey(at(sun, 19), zone))
        assertEquals("m2027-01", Analytics.highlightsKey(at(LocalDate.of(2027, 1, 1), 8), zone))
    }

    @Test fun highlightsCoverTheWeekOrTheMonthGone() {
        val sun = LocalDate.of(2026, 12, 27)
        val a = focus("a", at(tue, 9), 2)
        val i = input(listOf(a), sessions(a, "Polity", "Polity"), at(sun, 19), plan = listOf(plan(9 * 60, 60), plan(14 * 60, 30, "Maths")))
        val h = Analytics.highlights(i)!!
        assertFalse(h.month)
        assertEquals(7, h.days.size)
        assertEquals(60, h.total)
        assertEquals("Maths", h.suggestSubject)
        val jan1 = Analytics.highlights(i, at(LocalDate.of(2027, 1, 1), 8))!!
        assertTrue(jan1.month)
        assertEquals(31, jan1.days.size)
        assertEquals(60, jan1.total)
        assertNull(Analytics.highlights(input(emptyList(), emptyList(), at(sun, 19))))
    }
}
