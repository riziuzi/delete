package com.riziuzi.bamboo.core

import com.riziuzi.bamboo.core.Stories.Cadence
import com.riziuzi.bamboo.core.Stories.Card
import com.riziuzi.bamboo.ui.analytics.sampleAnalytics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth

/** Round 15 (your picks): which cards each story plays, and when each story comes. */
class StoriesTest {
    private val tue = LocalDateTime.of(2026, 12, 22, 19, 0)
    private val i = sampleAnalytics(tue, days = 400, grow = true)
    private val photos = Stories.Photos(
        deskDays = (0..60L).map { LocalDate.of(2026, 12, 22).minusDays(it) }.toSet(),
        mornings = mapOf(LocalDate.of(2026, 11, 3) to 6 * 60 + 31, LocalDate.of(2026, 11, 4) to 6 * 60 + 40),
    )

    @Test fun theWeekPlaysAllSevenCards() {
        val w = Stories.week(i, LocalDate.of(2026, 12, 14), photos)
        assertEquals(
            listOf(Card.WeekTotal::class, Card.Best::class, Card.Words::class, Card.Change::class, Card.Came::class, Card.Subjects::class, Card.Photos::class),
            w.cards.map { it::class },
        )
        val came = w.cards.filterIsInstance<Card.Came>().single()
        assertEquals(7, came.on.size)
        assertEquals(6, came.on.count { it })
    }

    @Test fun theMonthHasItsCalendarBestWeekBambooMorningsAndPhotos() {
        val m = Stories.month(i, YearMonth.of(2026, 11), photos)
        val kinds = m.cards.map { it::class }
        assertEquals(Card.MonthTotal::class, kinds.first())
        listOf(Card.BestWeek::class, Card.Subjects::class, Card.Grew::class, Card.Mornings::class, Card.Photos::class).forEach { assertTrue("$it in $kinds", it in kinds) }
        assertEquals(30, (m.cards.first() as Card.MonthTotal).minutes.size)
        assertEquals(listOf(6 * 60 + 31, 6 * 60 + 40), m.cards.filterIsInstance<Card.Mornings>().single().minutes)
    }

    @Test fun noMorningPhotosNoMorningsCard() {
        val m = Stories.month(i, YearMonth.of(2026, 10), photos)
        assertTrue(m.cards.none { it is Card.Mornings })
    }

    @Test fun theYearHasItsMonthsEveryDayBestRunAndThenAndNow() {
        val y = Stories.year(i, 2026, photos)
        val kinds = y.cards.map { it::class }
        listOf(Card.YearTotal::class, Card.EveryDay::class, Card.BestMonth::class, Card.Subjects::class, Card.Photos::class, Card.ThenNow::class)
            .forEach { assertTrue("$it in $kinds", it in kinds) }
        assertEquals(365, y.cards.filterIsInstance<Card.EveryDay>().single().minutes.size)
        val tn = y.cards.filterIsInstance<Card.ThenNow>().single()
        assertTrue(tn.now > tn.then)
    }

    @Test fun theDayIsOneCardTonight() {
        val d = Stories.day(i, LocalDate.of(2026, 12, 21))
        assertEquals(1, d.cards.size)
        val t = d.cards.single() as Card.Tonight
        assertEquals(36, t.strip.size)
        assertTrue(t.minutes > 0)
    }

    @Test fun eachStoryComesAtItsTime() {
        // Tuesday 7 pm: today's day story tonight, last week's has come, this week's on Sunday 6 pm.
        val day = Stories.shelf(i, Cadence.DAY)
        assertEquals(LocalDate.of(2026, 12, 21), day.ready!!.from)
        assertEquals(LocalDate.of(2026, 12, 22), day.next.from)
        assertTrue(day.next.readyAt > i.now)
        val week = Stories.shelf(i, Cadence.WEEK)
        assertEquals(LocalDate.of(2026, 12, 14), week.ready!!.from)
        assertEquals(Analytics.weekStoryAt(LocalDate.of(2026, 12, 21), i.zone), week.next.readyAt)
        val month = Stories.shelf(i, Cadence.MONTH)
        assertEquals(LocalDate.of(2026, 11, 1), month.ready!!.from)
        assertEquals(LocalDate.of(2026, 12, 1), month.next.from)
        val year = Stories.shelf(i, Cadence.YEAR)
        assertEquals(2025, year.ready!!.from.year)
        assertEquals(LocalDate.of(2027, 1, 1).atStartOfDay(i.zone).toInstant().toEpochMilli(), year.next.readyAt)
    }

    @Test fun aNewUserHasNothingYetAndIsToldWhen() {
        val fresh = sampleAnalytics(tue, days = 0)
        val noFocus = Analytics.Input(emptyList(), emptyList(), emptyList(), fresh.plan, fresh.zone, fresh.now)
        Cadence.entries.forEach { c ->
            val sh = Stories.shelf(noFocus, c)
            assertNull("$c", sh.ready)
            assertTrue(sh.next.readyAt > noFocus.now)
        }
    }

    @Test fun whatPlaysByItself() {
        assertNull(Stories.due(i))
        val sunday = sampleAnalytics(LocalDateTime.of(2026, 12, 27, 19, 0), days = 400, grow = true)
        assertEquals(Cadence.WEEK, Stories.due(sunday)!!.cadence)
        val first = sampleAnalytics(LocalDateTime.of(2026, 12, 1, 9, 0), days = 400, grow = true)
        assertEquals(Cadence.MONTH, Stories.due(first)!!.cadence)
        val newYear = sampleAnalytics(LocalDateTime.of(2027, 1, 1, 9, 0), days = 400, grow = true)
        val y = Stories.due(newYear)
        assertNotNull(y)
        assertEquals(Cadence.YEAR, y!!.cadence)
        assertEquals(2026, y.from.year)
    }

    // ---------------------------------------------------------------- round 16: one reel

    @Test fun withNothingDoneTheReelStartsOnTheDaysCardThenTheWeeks() {
        val fresh = sampleAnalytics(tue, days = 0)
        val noFocus = Analytics.Input(emptyList(), emptyList(), emptyList(), fresh.plan, fresh.zone, fresh.now)
        val reel = Stories.reel(noFocus)
        // Month and year are 10 days off: not yet ("not until they are very close").
        assertEquals(listOf(Cadence.DAY, Cadence.WEEK), reel.map { it.cadence })
        assertTrue(reel.all { it.cards.single() is Card.Coming })
        assertEquals(Analytics.weekStoryAt(LocalDate.of(2026, 12, 21), noFocus.zone), reel[1].readyAt)
    }

    // ---------------------------------------------------------------- round 17: the first day's welcome

    @Test fun onTheFirstDayTheReelStartsWithTheWelcomeThenTheDaysCardAndTheWeeks() {
        val fresh = sampleAnalytics(tue, days = 0)
        val noFocus = Analytics.Input(emptyList(), emptyList(), emptyList(), fresh.plan, fresh.zone, fresh.now)
        val reel = Stories.reel(noFocus, firstDay = tue.toLocalDate())
        assertEquals(listOf(Card.Welcome, Card.Coming(Cadence.DAY), Card.Coming(Cadence.WEEK)), reel.flatMap { it.cards })
        assertEquals(Stories.WELCOME_KEY, reel.first().key)
    }

    @Test fun theWelcomeIsOnlyForTheFirstDay() {
        val fresh = sampleAnalytics(tue, days = 0)
        val noFocus = Analytics.Input(emptyList(), emptyList(), emptyList(), fresh.plan, fresh.zone, fresh.now)
        assertTrue(Stories.reel(noFocus, firstDay = tue.toLocalDate().minusDays(1)).none { s -> s.cards.any { it == Card.Welcome } })
        assertTrue(Stories.reel(i).none { s -> s.cards.any { it == Card.Welcome } })
    }

    @Test fun storiesJustComePlayFirstTheBiggestFirst() {
        val newYear = sampleAnalytics(LocalDateTime.of(2027, 1, 1, 10, 0), days = 400, grow = true)
        val reel = Stories.reel(newYear)
        val done = reel.filter { s -> s.cards.none { it is Card.Coming } }.map { it.cadence }
        assertEquals(listOf(Cadence.YEAR, Cadence.MONTH, Cadence.WEEK), done.take(3))
        assertTrue("the done ones come before any still to come", reel.indexOfFirst { s -> s.cards.any { it is Card.Coming } }.let { it == -1 || it >= done.size })
    }

    @Test fun onATuesdayTheWeekAndTheDayPlayAndNothingOld() {
        val reel = Stories.reel(i)
        assertEquals(Cadence.WEEK, reel.first().cadence)
        assertEquals(LocalDate.of(2026, 12, 14), reel.first().from)
        // Last year's story and November's are too old to lead; January's is still 10 days off.
        assertTrue(reel.none { it.cadence == Cadence.YEAR || it.cadence == Cadence.MONTH })
    }

    @Test fun theMonthAndTheYearStillToComeShowWhenClose() {
        val tue29 = sampleAnalytics(LocalDateTime.of(2026, 12, 29, 19, 0), days = 60)
        val coming = Stories.reel(tue29).filter { s -> s.cards.any { it is Card.Coming } }.map { it.cadence }
        assertTrue("$coming", Cadence.MONTH in coming && Cadence.YEAR in coming)
    }
}
