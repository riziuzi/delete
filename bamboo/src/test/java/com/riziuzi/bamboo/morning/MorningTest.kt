package com.riziuzi.bamboo.morning

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class MorningTest {
    private val mon = LocalDate.of(2026, 12, 28)
    private fun past(d: Int, up: Double = 14.0, loud: Int = 4, heard: Boolean = true, sleep: Double = 7.0) = Past(mon.plusDays(d.toLong()), up, loud, heard, 0.0, sleep)

    @Test fun `mornings and what they taught are kept as text`() {
        val l = listOf(past(0), past(1, 6.5, 2, false, 5.25))
        assertEquals(l, Mornings.decode(Mornings.encode(l)))
        assertEquals(emptyList<Past>(), Mornings.decode("nonsense\n"))
        val k = Learning(3, mon, List(7) { MornEq.X(12.0, 4.5, 2.5) }, Ears(2, 4))
        assertEquals(k, Mornings.learning(Mornings.encode(k)))
        assertEquals(Learning(), Mornings.learning(""))
        assertEquals(Learning(), Mornings.learning(Mornings.encode(Learning())))
    }

    @Test fun `one week at a time`() {
        var l = Learning()
        val all = mutableListOf<Past>()
        val weeks = mutableListOf<Int>()
        for (d in 0 until 28) {
            val p = past(d, if (d % 7 < 5) 18.0 else 8.0)
            all += p
            l = Mornings.after(l, all, p, 540)
            weeks += l.week
        }
        assertEquals("the first week ends on its seventh morning", listOf(0, 1), listOf(weeks[5], weeks[6]))
        assertEquals(4, l.week)
        assertTrue(l.x[0].music > 14.0)
        assertTrue(l.x[6].music < 10.0)
        assertTrue(l.ears.heard <= 4)
    }

    @Test fun `a holiday does not count as a week`() {
        val a = past(0)
        var l = Mornings.after(Learning(), listOf(a), a, 540)
        val b = past(30)
        l = Mornings.after(l.copy(since = mon.plusDays(10)), listOf(a, b), b, 540)
        assertEquals(0, l.week)
    }

    @Test fun `the pause knows when it ends`() {
        val o = NightsOff(setOf(mon, mon.plusDays(1), mon.plusDays(2)))
        assertTrue(o.silent(mon)); assertFalse(o.silent(mon.plusDays(3)))
        assertEquals(mon.plusDays(3), o.back(mon))
        assertEquals("two holes: the first one ends it", mon.plusDays(1), NightsOff(setOf(mon, mon.plusDays(4))).back(mon))
        assertNull(NightsOff(open = true).back(mon)); assertTrue(NightsOff(open = true).silent(mon.plusDays(300)))
        assertNull(NightsOff().back(mon))
        assertEquals(o, NightsOff.decode(o.encode(), mon))
        assertEquals("yesterday is forgotten", setOf(mon.plusDays(2)), NightsOff.decode(o.encode(), mon.plusDays(2)).days)
        assertTrue(NightsOff.decode(NightsOff(open = true).encode(), mon).open)
    }

    @Test fun `a weekday can be free every week`() {
        val sun = mon.plusDays(6)
        val o = NightsOff(week = setOf(DayOfWeek.SUNDAY, DayOfWeek.MONDAY), ring = setOf(mon.plusDays(7)))
        assertTrue(o.silent(sun)); assertTrue(o.silent(sun.plusDays(70))); assertFalse(o.silent(mon.plusDays(1)))
        assertFalse("one Monday rings", o.silent(mon.plusDays(7))); assertTrue(o.silent(mon.plusDays(14)))
        assertEquals("Monday is free, Tuesday rings", mon.plusDays(1), o.back(mon))
        assertEquals("Sunday is free, and this Monday rings", mon.plusDays(7), o.back(mon.plusDays(1)))
        assertEquals(o, NightsOff.decode(o.encode(), mon))
        assertTrue("the Monday that passed is forgotten", NightsOff.decode(o.encode(), mon.plusDays(8)).ring.isEmpty())
        assertNull("no morning at all", NightsOff(week = DayOfWeek.entries.toSet()).back(mon))
        assertTrue(NightsOff(week = setOf(DayOfWeek.SUNDAY)).any(mon)); assertFalse(NightsOff().any(mon))
    }

    @Test fun `free weekdays are not counted as missed`() {
        val o = NightsOff(week = setOf(DayOfWeek.SUNDAY), ring = setOf(mon.plusDays(13)))
        val away = Mornings.away("", o.encode(), "", mon.plusDays(20), mon.toString())
        assertEquals(setOf(mon.plusDays(6), mon.plusDays(20)), away)
        assertEquals("nothing before it was chosen", emptySet<LocalDate>(), Mornings.away("", o.encode(), "", mon.plusDays(9), mon.plusDays(8).toString()))
    }

    @Test fun `the music is only asked about while the answer changes something`() {
        val p = past(0, loud = 4)
        assertTrue(Mornings.asks(Ears(), p, touched = false))
        assertFalse("the phone was in the hand", Mornings.asks(Ears(), p, touched = true))
        assertFalse("no music played", Mornings.asks(Ears(), p.copy(loud = 0), touched = false))
        assertFalse("the loudness is found", Mornings.asks(Ears(3, 4), p, touched = false))
        assertFalse("this step is known already", Mornings.asks(Ears(4, 8), p, touched = false))
        // Three answers at most.
        var e = Ears(); var n = 0
        while (!e.done) { e = e.learn(e.at, wasHeard = n % 2 == 0); n++ }
        assertTrue("$n", n <= 3)
    }

    @Test fun `the usual night needs three nights`() {
        assertNull(Mornings.usual(listOf(past(0), past(1))))
        assertEquals(7.0, Mornings.usual(listOf(past(0), past(1), past(2)))!!, .001)
    }

    @Test fun `the music grows and its parts take over from each other`() {
        SoftSet.entries.forEach { s ->
            for (i in 1..99) assertTrue("${s.name} is silent at $i", s.lay.sumOf { SoftLevel.part(it, i / 100.0) } > 0)
            assertTrue(SoftLevel.all(s.lay, 1.0, 4, 0) > SoftLevel.all(s.lay, .1, 4, 0) * 5)
            assertTrue(SoftLevel.all(s.lay, 1.0, 8, 0) <= 1.0)
        }
        assertTrue(SoftLevel.all(SoftSet.OCEAN.lay, .5, 5, 0) > SoftLevel.all(SoftSet.OCEAN.lay, .5, 4, 0))
        assertTrue(SoftLevel.all(SoftSet.OCEAN.lay, .5, 5, 1) < SoftLevel.all(SoftSet.OCEAN.lay, .5, 5, 0))
    }
}
