package com.riziuzi.bamboo.phone

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/** The counter of the phone only counts up; the days are made here. */
class StepsTest {
    private val zone = ZoneId.of("UTC")
    private val d = LocalDate.of(2026, 12, 27)
    private fun at(day: LocalDate, h: Int) = day.atStartOfDay(zone).toInstant().toEpochMilli() + h * 3_600_000L

    @Test fun theDifferenceGoesToTheDay() {
        assertEquals(emptyMap<LocalDate, Int>(), Steps.add(emptyMap(), null, Steps.Seen(5000, at(d, 9)), zone))
        assertEquals(mapOf(d to 700), Steps.add(mapOf(d to 200), Steps.Seen(5000, at(d, 9)), Steps.Seen(5500, at(d, 10)), zone))
    }

    @Test fun afterARestartTheCounterBeginsAtZero() = assertEquals(mapOf(d to 40), Steps.add(emptyMap(), Steps.Seen(9000, at(d, 9)), Steps.Seen(40, at(d, 10)), zone))

    @Test fun midnightLiesBetween() = assertEquals(mapOf(d.minusDays(1) to 50, d to 150), Steps.add(emptyMap(), Steps.Seen(0, at(d.minusDays(1), 22)), Steps.Seen(200, at(d, 6)), zone))

    @Test fun kept() {
        val m = (0L..20L).associate { d.minusDays(it) to 10 }
        assertEquals(14, Steps.read(Steps.write(m)).size)
        assertEquals(10, Steps.read(Steps.write(m))[d])
        assertEquals(emptyMap<LocalDate, Int>(), Steps.read("x=;=3"))
    }
}
