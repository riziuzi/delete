package com.riziuzi.bamboo.ui.home

import com.riziuzi.bamboo.ui.lanterns.LanternDay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Round 19 (your note: the lantern arc didn't turn fully): the arc turned round the whole clock. It used to stop at
 * 6 am and at midnight; turned now, the day has no ends: tomorrow's blocks come round past midnight, last night's back
 * past 6 am, and the hours go on (3 am included). Plain JVM, so CI runs it.
 */
class TurnedDayTest {
    private val day = LanternDay.sample

    @Test
    fun unturnedTheArcStillRunsSixToMidnight() {
        val geo = ArcGeo(400f, 860f)
        assertEquals(geo.s(360f), geo.s(100f), 0f)
        assertEquals(geo.s(1440f), geo.s(1700f), 0f)
        val (same, moved) = turnedDay(day, 0f)
        assertEquals(day, same)
        assertTrue(moved.isEmpty())
    }

    @Test
    fun turnedPastMidnightTheArcGoesOnIntoTomorrow() {
        // 8 pm turned on 9 hours: 5 am tomorrow under the sun.
        val geo = ArcGeo(400f, 860f, shift = 540f)
        assertTrue("past midnight is further along, not stuck at the end", geo.s(1700f) > geo.s(1440f))
        val (shown, moved) = turnedDay(day, 540f + 360f)
        // Tomorrow's morning blocks come round; tonight's Maths and sleep stay today's.
        assertEquals(setOf("s-maths-am", "s-polity", "s-nap", "s-revision"), moved)
        assertEquals(420 + 1440, shown.first { it.id == "s-maths-am" }.start)
        assertEquals(1200, shown.first { it.id == "s-maths-pm" }.start)
    }

    @Test
    fun turnedBackPastSixLastNightComesRound() {
        val (shown, moved) = turnedDay(day, -600f)
        assertEquals(setOf("s-maths-pm", "s-sleep"), moved)
        assertEquals(1380 - 1440, shown.first { it.id == "s-sleep" }.start)
        assertEquals(1830 - 1440, shown.first { it.id == "s-sleep" }.end)
    }

    @Test
    fun aTurnOfAWholeDayLooksLikeNoTurn() {
        val geo0 = ArcGeo(400f, 860f, shift = 1f)
        val geo1 = ArcGeo(400f, 860f, shift = 1441f)
        day.forEach { b ->
            val a = turnedDay(day, 1f).first.first { it.id == b.id }
            val c = turnedDay(day, 1441f).first.first { it.id == b.id }
            assertEquals(b.id, geo0.s(a.start.toFloat()), geo1.s(c.start.toFloat()), 1e-4f)
        }
    }

    @Test
    fun theHoursGoOnRoundTheClock() {
        // 12 am, 3 am, then 6 am … 9 pm, as ArcLabelHours names them.
        assertEquals(1440, ArcLabelHours[turnedHourLabel(0)])
        assertEquals(180, ArcLabelHours[turnedHourLabel(180)])
        assertEquals(360, ArcLabelHours[turnedHourLabel(360 + 1440)])
        assertEquals(1260, ArcLabelHours[turnedHourLabel(1260 - 1440)])
        assertEquals(LanternDay.label(1620), LanternDay.label(ArcLabelHours[turnedHourLabel(1620)]))
    }

    @Test
    fun aFlickOfTheArcCarriesOnThenComesBack() {
        val t = ArcTouch()
        t.turnByArc = true
        t.coastFrom = 700f
        t.backFrom = 1000f
        t.coastDur = 0.8f
        t.backHold = 1.6f
        t.backDur = 1.2f
        t.backAt = 10f
        assertEquals(700f, t.draggedMinute(600f, 10f)!!, 0.01f)
        val mid = t.draggedMinute(600f, 10.4f)!!
        assertTrue("carrying on: $mid", mid > 800f && mid < 1000f)
        assertEquals("rests where it carried to", 1000f, t.draggedMinute(600f, 11.5f)!!, 0.01f)
        assertTrue(t.turnShown(11.5f))
        assertEquals("then back to now", null, t.draggedMinute(600f, 10f + 0.8f + 1.6f + 1.2f + 0.01f))
    }
}
