package com.riziuzi.bamboo.plan

import com.riziuzi.bamboo.data.PlanItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class DayPlanTest {
    private fun item(id: String, type: String, start: Int, minutes: Int, nap: Boolean = false) =
        PlanItem(id, type, start, minutes, nap, 0)

    private val focus = item("f", "FOCUS", 9 * 60, 120)
    private val night = item("s", "SLEEP_WAKE", 23 * 60, 450)

    @Test
    fun overlapsAreFoundAlsoAcrossMidnight() {
        val plan = listOf(focus, night)
        assertNull(DayPlan.overlap(plan, item("x", "FOCUS", 11 * 60, 60))) // starts right when focus ends
        assertEquals("f", DayPlan.overlap(plan, item("x", "FOCUS", 10 * 60, 60))?.id)
        assertEquals("s", DayPlan.overlap(plan, item("x", "FOCUS", 6 * 60, 60))?.id) // inside the night, after midnight
        assertEquals("s", DayPlan.overlap(plan, item("x", "SLEEP_WAKE", 22 * 60 + 30, 60, nap = true))?.id)
        assertNull(DayPlan.overlap(plan, item("x", "SLEEP_WAKE", 14 * 60, 30, nap = true)))
        assertNull(DayPlan.overlap(plan, focus)) // a block never clashes with itself
    }

    @Test
    fun nextStartIsTodayIfAheadElseTomorrow() {
        val zone = ZoneId.of("Asia/Kolkata")
        val at8 = ZonedDateTime.of(2026, 12, 11, 8, 0, 0, 0, zone).toInstant().toEpochMilli()
        val at10 = ZonedDateTime.of(2026, 12, 11, 10, 0, 0, 0, zone).toInstant().toEpochMilli()
        val today9 = ZonedDateTime.of(2026, 12, 11, 9, 0, 0, 0, zone).toInstant().toEpochMilli()
        val tomorrow9 = ZonedDateTime.of(2026, 12, 12, 9, 0, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals(today9, DayPlan.nextStart(focus, at8, zone))
        assertEquals(tomorrow9, DayPlan.nextStart(focus, at10, zone))
        assertEquals("f", DayPlan.next(listOf(focus, night), at8, zone)?.item?.id)
        assertEquals("s", DayPlan.next(listOf(focus, night), at10, zone)?.item?.id)
        assertEquals(6 * 60 + 30, DayPlan.endMinute(night))
    }
}
