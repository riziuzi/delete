package com.riziuzi.bamboo.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StaminaTest {
    @Test fun a_clearly_shorter_block_ends_the_day() {
        assertEquals(156, Stamina.ofDay(listOf(40, 41, 39, 36, 22, 14, 9)))
        assertEquals(120, Stamina.ofDay(listOf(40, 40, 40)))
        // A quarter shorter is the border: 30 of 40 still counts.
        assertEquals(70, Stamina.ofDay(listOf(40, 30)))
        assertEquals(40, Stamina.ofDay(listOf(40, 29)))
        assertEquals(0, Stamina.ofDay(emptyList()))
    }

    @Test fun three_best_days_make_the_number() {
        assertNull(Stamina.now(listOf(listOf(60), listOf(60))))
        assertEquals(160, Stamina.now(listOf(listOf(150), listOf(160), listOf(170), listOf(30), emptyList())))
    }

    @Test fun the_goal_grows_slowly_and_ends_at_the_target() {
        // 2 h 40 now, 4 h on the exam day, twelve weeks left: 10 minutes more every week.
        assertEquals(10, Stamina.step(160, 240, 84))
        assertEquals(170, Stamina.goal(160, 240, 84))
        // Never more than half an hour more, also when the exam is close.
        assertEquals(30, Stamina.step(60, 360, 10))
        // Never past the target.
        assertEquals(240, Stamina.goal(238, 240, 7))
        assertEquals(250, Stamina.goal(250, 240, 84))
    }

    @Test fun the_target_comes_from_the_papers() {
        assertEquals(240, Stamina.papers("UPSC Prelims 2027")!!.day)
        assertEquals(360, Stamina.papers("upsc mains")!!.day)
        assertEquals(360, Stamina.papers("JEE Advanced")!!.day)
        assertEquals(180, Stamina.papers("GATE CS")!!.day)
        assertEquals(120, Stamina.papers("CAT")!!.one)
        assertNull(Stamina.papers("Category theory"))
        assertNull(Stamina.papers(""))
    }
}
