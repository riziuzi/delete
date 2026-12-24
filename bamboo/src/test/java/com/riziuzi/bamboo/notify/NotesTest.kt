package com.riziuzi.bamboo.notify

import com.riziuzi.bamboo.world.DayClimate
import com.riziuzi.bamboo.world.DayScores
import com.riziuzi.bamboo.world.Stress
import com.riziuzi.bamboo.world.Weather
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What the notifications say, and when the village stays quiet. */
class NotesTest {
    private fun day(dry: Int) = DayClimate("2026-12-24", DayScores(), Stress(0, dry, 0), Weather.FROST, Weather.FROST, Weather.FROST)

    @Test fun theVillageNeverNags() {
        assertEquals(Notes.Village.PRAY, Notes.village(listOf(day(0), day(1)), 9, false)?.first)
        assertEquals(Notes.Village.STORM, Notes.village(listOf(day(1), day(2)), 9, false)?.first)
        assertNull(Notes.village(listOf(day(2), day(2)), 9, false))
        assertNull(Notes.village(listOf(day(2), day(1)), 9, true))
        assertEquals(Notes.Village.RAIN, Notes.village(listOf(day(1), day(0)), 9, true)?.first)
        assertEquals(Notes.Village.GROW, Notes.village(listOf(day(0), day(0)), 12, true)?.first)
        assertNull(Notes.village(emptyList(), 9, true))
    }

    @Test fun howABlockEnded() {
        assertEquals("Polity, 2 h 30" to "You never touched the phone. 50 coins.", Notes.endWords("ALL_SESSIONS_DONE", true, "Polity", 150, 50, 0))
        assertTrue(Notes.endWords("NO_VOICE_REPLY", false, "Maths", 60, 0, 0)!!.second.contains("tonight"))
        // Stopped by hand: the student knows, nobody writes to them about it.
        assertNull(Notes.endWords("STOPPED_BY_STUDENT", false, "Maths", 60, 0, 0))
    }
}
