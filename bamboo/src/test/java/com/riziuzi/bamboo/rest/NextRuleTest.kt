package com.riziuzi.bamboo.rest

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NextRuleTest {
    private val f = NextRule.Facts(700)

    @Test fun `the waiting question comes before everything`() =
        assertEquals(NextKind.ASK, NextRule.of(NextRule.Facts(1300, true, 5 to .5f, 1305, 3, true, true, true)).kind)

    @Test fun `a running block shows its minutes and a stopwatch does not`() {
        assertEquals("24 min", NextRule.of(f.copy(running = 24 to .6f, next = 705)).word)
        assertEquals("Running", NextRule.of(f.copy(running = 0 to 0f)).word)
    }

    @Test fun `start appears ten minutes before and the time before that`() {
        assertEquals(NextUp(NextKind.NEXT, "3 pm", route = "schedule"), NextRule.of(f.copy(next = 900)))
        assertEquals("begin:abc", NextRule.of(f.copy(next = 705, nextId = "abc")).route)
        assertEquals(NextKind.NEXT, NextRule.of(f.copy(next = 711)).kind)
        assertEquals(NextKind.SOON, NextRule.of(f.copy(next = 710)).kind)
        assertEquals(1f, NextRule.of(f.copy(next = 700)).share)
    }

    @Test fun `ten minutes are offered unless a block runs or begins now`() {
        val b = f.copy(back = "10 min" to "ten", badly = true, story = true)
        assertEquals(NextUp(NextKind.BACK, "10 min", route = "ten"), NextRule.of(b))
        assertEquals(NextKind.BACK, NextRule.of(b.copy(minute = 1210, open = 3)).kind)
        assertEquals(NextKind.RUN, NextRule.of(b.copy(running = 5 to .5f)).kind)
        assertEquals(NextKind.SOON, NextRule.of(b.copy(next = 705)).kind)
    }

    @Test fun `open half hours are red only in the evening`() {
        assertEquals(NextKind.PLAN, NextRule.of(f.copy(open = 2)).kind)
        assertEquals("Answer 2", NextRule.of(f.copy(minute = 1200, open = 2)).word)
    }

    @Test fun `badly, story, plan, in this order`() {
        val e = NextRule.Facts(1290, badly = true, story = true, empty = true)
        assertEquals("coach/kuro", NextRule.of(e).route)
        assertEquals("stories", NextRule.of(e.copy(badly = false)).route)
        assertEquals("schedule", NextRule.of(e.copy(badly = false, story = false)).route)
        assertEquals("Plan", NextRule.of(e.copy(minute = 1000, badly = false, story = false)).word)
    }

    @Test fun `half an hour before bedtime it leads to the night`() {
        val n = NextRule.Facts(1350, bed = 1380, story = true)
        assertEquals(NextUp(NextKind.SLEEP, "Sleep", route = "home/evening"), NextRule.of(n))
        assertEquals(NextKind.STORY, NextRule.of(n.copy(minute = 1349)).kind)
        assertEquals(NextKind.RED, NextRule.of(n.copy(open = 1)).kind)
        assertEquals(1350, NextRule.changesAt(NextRule.Facts(1300, bed = 1380)))
    }

    @Test fun `nothing ever leads only to Home, except what runs there`() {
        NextKind.entries.forEach { k -> val u = NextWidget.sample(k); assertEquals(k, u.kind); assertTrue("$k", u.route != "home" || k == NextKind.ASK || k == NextKind.RUN) }
    }

    @Test fun `it is drawn again when something changes by itself`() {
        assertEquals(890, NextRule.changesAt(f.copy(next = 900)))
        assertEquals(901, NextRule.changesAt(NextRule.Facts(895, next = 900)))
        assertEquals(1200, NextRule.changesAt(f))
        assertEquals(1440, NextRule.changesAt(NextRule.Facts(1300)))
    }

    @Test fun `times are short`() {
        assertEquals(listOf("12 am", "6:30 am", "12 pm", "9:05 pm"), listOf(0, 390, 720, 1265).map(NextRule::time))
        assertTrue(NextKind.entries.size == 10)
    }
}
