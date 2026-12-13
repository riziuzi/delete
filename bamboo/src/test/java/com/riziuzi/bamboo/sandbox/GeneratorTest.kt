package com.riziuzi.bamboo.sandbox

import com.riziuzi.bamboo.world.ClimateMarks
import com.riziuzi.bamboo.world.ClimateRules
import com.riziuzi.bamboo.world.Stress
import com.riziuzi.bamboo.world.Weather
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

/** The Test screen's made-up days: the same settings make the same days, and the habits show in the weather. */
class GeneratorTest {
    private val from = LocalDate.of(2026, 11, 1)
    private val to = LocalDate.of(2026, 11, 30)
    private val subjects = listOf("Polity", "History", "Economy")

    private fun make(h: Habits, seed: Long = 42L): Made {
        var n = 0
        return Generator.days(from, to, h, seed, ZoneOffset.UTC, subjects) { "id-${n++}" }
    }

    private fun weather(m: Made) =
        ClimateRules.run(from, to, Stress(), ClimateRules.days(ClimateMarks.of(m.blocks, emptyList())))

    @Test
    fun sameSettingsMakeTheSameDays() {
        val h = Habits(70, 60, 80, 30, 4, Pattern.WORSE)
        assertEquals(make(h), make(h))
        assertTrue(make(h) != make(h, seed = 43L))
        assertEquals(h, Habits.decode(h.encode()))
    }

    @Test
    fun perfectHabitsBringFairWeatherEveryDay() {
        val m = make(Preset.PERFECT.habits)
        assertEquals(60, m.blocks.size) // a night and a focus block for each of the 30 days
        assertEquals(30 * 4, m.sessions.size)
        assertEquals(m.sessions.size * 10, m.coins.sumOf { it.amount })
        assertTrue(weather(m).all { it.all == listOf(Weather.SUNNY, Weather.RAIN, Weather.COOL_NIGHT) })
    }

    @Test
    fun noHabitsBringNoFairWeather() {
        val w = weather(make(Habits(0, 0, 0, 0, 4)))
        assertTrue(w.none { it.sun == Weather.SUNNY || it.rain == Weather.RAIN || it.cool == Weather.COOL_NIGHT })
        assertTrue(w.any { it.disasters.isNotEmpty() })
    }

    @Test
    fun phoneOffRecordsNothing() {
        assertEquals(Made.NONE, make(Habits(phoneOff = true)))
        assertTrue(weather(Made.NONE).all { it.all.all { w -> w == Weather.CALM } })
    }

    @Test
    fun patternsShapeTheChances() {
        assertEquals(1.0, Generator.chance(100, Pattern.STEADY, 15, 30), 1e-9)
        assertTrue(Generator.chance(100, Pattern.BETTER, 0, 30) < Generator.chance(100, Pattern.BETTER, 29, 30))
        assertTrue(Generator.chance(100, Pattern.WORSE, 0, 30) > Generator.chance(100, Pattern.WORSE, 29, 30))
        assertEquals(0.0, Generator.chance(100, Pattern.BAD_WEEK, 15, 30), 1e-9)
        assertEquals(1.0, Generator.chance(100, Pattern.BAD_WEEK, 0, 30), 1e-9)
        // A bad week in a perfect month: the middle week is all misses.
        val w = weather(make(Habits(100, 100, 100, 0, 4, Pattern.BAD_WEEK)))
        assertTrue(w.subList(12, 19).none { it.sun == Weather.SUNNY })
        assertTrue(w.take(10).all { it.sun == Weather.SUNNY })
    }
}
