package com.riziuzi.bamboo.notify

import com.riziuzi.bamboo.world.IslandState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What the notifications say, and when the village stays quiet. */
class NotesTest {
    private fun on(stage: Int, day: Int = 9, why: String = "study") = IslandState(day = day, stage = stage, why = why)

    @Test fun theVillageNeverNags() {
        assertEquals(Notes.Village.PRAY, Notes.village(listOf(on(1), on(2)), false)?.first)
        assertEquals(Notes.Village.STORM, Notes.village(listOf(on(3), on(4)), false)?.first)
        assertNull(Notes.village(listOf(on(3), on(3)), false))
        assertNull(Notes.village(listOf(on(4), on(3)), true))
        assertEquals(Notes.Village.RAIN, Notes.village(listOf(on(2), on(1)), true)?.first)
        assertEquals(Notes.Village.GROW, Notes.village(listOf(on(1), on(1, day = 12)), true)?.first)
        assertNull(Notes.village(emptyList(), true))
        // The title is the state of the world, with the reason under it.
        val storm = Notes.village(listOf(on(3), on(4)), false)!!
        assertEquals("Famine", storm.second); assertTrue(storm.third, storm.third.startsWith("Cause: missed study."))
    }

    @Test fun howABlockEnded() {
        assertEquals("Polity completed" to "Time: 2 h 30 min. Coins: 50. Phone not used.", Notes.endWords("ALL_SESSIONS_DONE", true, "Polity", 150, 50, 0))
        assertTrue(Notes.endWords("NO_VOICE_REPLY", false, "Maths", 60, 0, 0)!!.second.contains("No answer"))
        // Stopped by hand: the student knows, nobody writes to them about it.
        assertNull(Notes.endWords("STOPPED_BY_STUDENT", false, "Maths", 60, 0, 0))
    }
}
