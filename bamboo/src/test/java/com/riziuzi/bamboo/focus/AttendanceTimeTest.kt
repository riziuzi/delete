package com.riziuzi.bamboo.focus

import com.riziuzi.bamboo.rest.Rest
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

/** When the night question comes, and when a rest (the widget's Off) ends. */
class AttendanceTimeTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private fun at(h: Int, m: Int, day: Int = 15) = LocalDateTime.of(2026, 12, day, h, m).atZone(zone).toInstant().toEpochMilli()

    @Test fun missIsAskedHalfAnHourAfterTheLastBlock() {
        assertEquals(at(21, 0), Attendance.askAt(at(15, 30), lastEndMs = at(20, 30)))
    }

    @Test fun missAfterTheLastBlockIsAskedHalfAnHourAfterIt() {
        assertEquals(at(22, 30), Attendance.askAt(at(22, 0), lastEndMs = at(20, 30)))
    }

    @Test fun restAtNightEndsNextMorning() {
        assertEquals(at(6, 0, day = 16), Rest.nextMorning(at(20, 0), zone))
    }

    @Test fun restBeforeDawnEndsThatMorning() {
        assertEquals(at(6, 0), Rest.nextMorning(at(2, 0), zone))
    }
}
