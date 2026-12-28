package com.riziuzi.bamboo.plan

import com.riziuzi.bamboo.data.PlanItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class OneDayTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private fun item(id: String, start: Int, minutes: Int, type: String = "FOCUS") = PlanItem(id, type, start, minutes, false, 0)
    private fun ms(day: Int, h: Int, m: Int = 0) = ZonedDateTime.of(2026, 12, day, h, m, 0, 0, zone).toInstant().toEpochMilli()

    private val maths = item("m", 540, 60)
    private val night = item("s", 1380, 450, "SLEEP_WAKE")
    private val usual = listOf(maths, night)

    @Test fun theDayEndsAtFourInTheMorning() {
        assertEquals(LocalDate.of(2026, 12, 27), OneDay.dayOf(ms(27, 4), zone))
        assertEquals(LocalDate.of(2026, 12, 27), OneDay.dayOf(ms(28, 3, 59), zone))
        assertEquals(ms(28, 4), OneDay.turnAt(LocalDate.of(2026, 12, 27), zone))
    }

    @Test fun tomorrowIsAnsweredFromTheKeptPlan() {
        // Only today: Maths moved from 9 am to 3 pm, and the night to 1 am.
        val today = listOf(maths.copy(startMinute = 900), night.copy(startMinute = 60))
        fun next(now: Long) = OneDay.starts(today, usual, now, ms(28, 4)) { i, from -> DayPlan.nextStart(i, from, zone) }.minBy { it.startUtc }
        assertEquals(ms(27, 15), next(ms(27, 10)).startUtc)
        assertEquals("s" to ms(28, 1), next(ms(27, 20)).let { it.item.id to it.startUtc })
        // After four in the morning everything is as on the other days again.
        assertEquals("m" to ms(28, 9), next(ms(28, 2)).let { it.item.id to it.startUtc })
    }

    @Test fun aChangeForEveryDayLeavesTodaysOwnChangeAlone() {
        val today = listOf(maths.copy(startMinute = 900), night)
        // While Maths is moved for today, Polity is added for every day.
        val polity = item("p", 1020, 60)
        assertEquals(setOf(maths, night, polity), OneDay.merge(usual, today, today + polity).toSet())
        // The night is moved for every day.
        val late = night.copy(startMinute = 1410)
        assertEquals(setOf(maths, late), OneDay.merge(usual, today, listOf(today[0], late)).toSet())
        // Maths is removed for every day.
        assertEquals(setOf(night), OneDay.merge(usual, today, listOf(night)).toSet())
    }

    @Test fun aNewBlockNeverLiesOnAKeptOne() {
        val today = listOf(maths.copy(startMinute = 900), night)
        val polity = item("p", 540, 60)
        val l = OneDay.merge(usual, today, today + polity)
        assertTrue(l.all { DayPlan.overlap(l, it) == null })
        assertEquals(900, l.first { it.id == "m" }.startMinute)
    }

    @Test fun onlyWhatACallerLooksAtComesBack() {
        val gone = item("g", 700, 30)
        val k = OneDay.Kept(LocalDate.of(2026, 12, 27), usual + gone, setOf("m", "s"))
        // Somebody who looks only at focus blocks does not get the night, but gets the block that is missing today.
        assertEquals(listOf("m", "g"), OneDay.later(k, listOf(maths)).map { it.id })
    }

    @Test fun thePlanIsKeptWordForWord() {
        val l = listOf(maths.copy(subject = "Polity | Laxmikanth", plant = 3), night.copy(nap = true))
        assertEquals(l, OneDay.read(OneDay.write(l)))
        assertEquals(emptyList<PlanItem>(), OneDay.read("nonsense"))
    }
}
