package com.riziuzi.bamboo.ui.lanterns

import com.riziuzi.bamboo.data.PlanItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LanternDayTest {
    private val day = LanternDay.sample
    private fun block(id: String) = day.first { it.id == id }

    @Test
    fun phasesAtElevenTwenty() {
        val m = 680f
        assertEquals(LanternPhase.DONE, LanternDay.phase(block("s-maths-am"), m, day))
        assertEquals(LanternPhase.NOW, LanternDay.phase(block("s-polity"), m, day))
        assertEquals(LanternPhase.NEXT, LanternDay.phase(block("s-nap"), m, day))
        assertEquals(LanternPhase.LATER, LanternDay.phase(block("s-revision"), m, day))
    }

    @Test
    fun litCountsSessionsIncludingThePartOne() {
        // Polity 10:00-12:30 is five sessions; at 11:20, two and two thirds are done.
        assertEquals(2.667f, LanternDay.lit(block("s-polity"), 680f), 0.01f)
        assertEquals(0f, LanternDay.lit(block("s-polity"), 500f), 0f)
        assertEquals(5f, LanternDay.lit(block("s-polity"), 800f), 0f)
    }

    @Test
    fun nearerBlocksHangLower() {
        val nap = LanternDay.drop(block("s-nap"), 680f)
        val revision = LanternDay.drop(block("s-revision"), 680f)
        val evening = LanternDay.drop(block("s-maths-pm"), 680f)
        assertTrue(nap > revision && revision > evening)
        assertEquals(1f, LanternDay.drop(block("s-polity"), 680f), 0f)
    }

    @Test
    fun plantGrowsWithTheDay() {
        assertEquals(0f, LanternDay.grown(day, 360f), 0f)
        assertEquals(100f, LanternDay.grown(day, 1300f), 0.01f)
        val noon = LanternDay.grown(day, 720f)
        assertTrue(noon > 30f && noon < 70f)
    }

    @Test
    fun nightComesAtDusk() {
        assertEquals(0f, LanternDay.nightness(720f), 0f)
        assertEquals(1f, LanternDay.nightness(1360f), 0f)
        assertEquals(0.5f, LanternDay.nightness(1200f), 0.01f)
        assertTrue("dusk is slow: a quarter at 7:15 pm", LanternDay.nightness(1155f) < 0.3f)
        assertEquals(1f, LanternDay.nightness(120f), 0f)
    }

    @Test
    fun lineSaysTheBlockOrTheNext() {
        assertEquals("Polity · 3 of 5 · 1h 10m left", LanternDay.line(day, 680f))
        assertEquals("Nap at 2 pm · in 1h 20m", LanternDay.line(day, 760f))
        assertEquals("Sleep · 7h 30m left", LanternDay.line(day, 1380f))
    }

    @Test
    fun planBecomesLanterns() {
        val plan = listOf(
            PlanItem("b", "SLEEP_WAKE", 1380, 450, nap = false, createdAtUtc = 0L),
            PlanItem("a", "FOCUS", 540, 120, nap = false, createdAtUtc = 0L),
            PlanItem("c", "SLEEP_WAKE", 840, 20, nap = true, createdAtUtc = 0L),
        )
        val l = LanternDay.fromPlan(plan)
        assertEquals(listOf("a", "c", "b"), l.map { it.id })
        assertEquals(listOf(LanternKind.FOCUS, LanternKind.NAP, LanternKind.SLEEP), l.map { it.kind })
        assertEquals(4, LanternDay.sessions(l[0]))
        assertEquals(1830, l[2].end)
    }

    @Test
    fun labels() {
        assertEquals("10 am", LanternDay.label(600))
        assertEquals("12:30 pm", LanternDay.label(750))
        assertEquals("12 am", LanternDay.label(1440))
    }
}
