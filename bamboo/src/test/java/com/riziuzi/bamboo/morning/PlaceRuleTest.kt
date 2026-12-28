package com.riziuzi.bamboo.morning

import com.riziuzi.bamboo.core.BlockType
import com.riziuzi.bamboo.data.PlannedBlock
import com.riziuzi.bamboo.world.ClimateMarks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/** The usual bedroom, other bedrooms, and the days without an alarm that nobody may count as missed. */
class PlaceRuleTest {
    private val home = Spot(28.61, 77.21)
    private val near = Spot(28.62, 77.22)
    private val parents = Spot(26.85, 80.95)
    private val d = LocalDate.of(2026, 12, 27)

    @Test fun threeNightsMakeAPlaceUsual() {
        assertNull(PlaceRule.usual(listOf(home, near)))
        assertTrue(home.km(PlaceRule.usual(listOf(home, near, home, parents))!!) < 3)
        assertNull("nothing is said before a place is known", PlaceRule.say(parents, null, emptyList()))
    }

    @Test fun itIsAskedOnceInEachPlace() {
        assertEquals("home", PlaceRule.say(near, home, emptyList()))
        assertEquals("ask", PlaceRule.say(parents, home, emptyList()))
        assertEquals("quiet", PlaceRule.say(parents, home, listOf(parents to true)))
        assertEquals("ring", PlaceRule.say(parents, home, listOf(parents to true, parents to false)))
        assertEquals(home, Spot.decode(home.encode()))
    }

    @Test fun daysOfAPauseAreKept() {
        assertEquals(setOf(d.minusDays(3), d, d.plusDays(1)), Mornings.away("${d.minusDays(3)}", "$d,${d.plusDays(1)}", "", d))
        assertEquals(setOf(d.minusDays(1), d, d.plusDays(1)), Mornings.away("", "open,", "${d.minusDays(1)}", d))
        assertEquals(emptySet<LocalDate>(), Mornings.away("", "", "", d))
    }

    @Test fun aNightWithoutAnAlarmIsNotMissed() {
        val end = d.atTime(6, 30).atZone(ZoneId.of("UTC")).toInstant().toEpochMilli()
        val p = PlannedBlock("p", BlockType.SLEEP_WAKE.name, d.minusDays(1).toString(), "NIGHT", end - 27_000_000L, end, 1, "UTC", 0L)
        assertEquals(2, ClimateMarks.of(emptyList(), listOf(p)).size)
        assertEquals(0, ClimateMarks.of(emptyList(), listOf(p), setOf(d.toString())).size)
    }
}
