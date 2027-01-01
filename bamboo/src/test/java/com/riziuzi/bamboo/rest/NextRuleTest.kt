package com.riziuzi.bamboo.rest

import org.junit.Assert.assertEquals
import org.junit.Test

class NextRuleTest {
    private val f = NextRule.Facts(700)

    @Test fun `the waiting question comes before everything`() =
        assertEquals(NextKind.ASK, NextRule.of(NextRule.Facts(1300, true, 5 to .5f, 1305, 3, true, true, true, go = 20 to .5f)).kind)

    @Test fun `only the night and its alarm stand above it`() {
        assertEquals(NextUp(NextKind.WAKE, "Get up", route = "wake"), NextRule.of(f.copy(ringing = true, night = 360, asking = true)))
        assertEquals("6 am", NextRule.of(f.copy(night = 360, next = 705)).word)
    }

    @Test fun `study time that runs without the student comes third, and is done without a page`() {
        val g = f.copy(go = 35 to .6f, next = 705, letter = "M", back = "Just 10" to "ten", bed = 710)
        assertEquals(NextUp(NextKind.GO, "Continue", .6f, "do:go", "M"), NextRule.of(g))
        assertEquals(NextKind.RUN, NextRule.of(g.copy(running = 5 to .5f)).kind)
        assertEquals("do:resume", NextRule.of(g.copy(running = 5 to .5f, paused = true)).route)
        // Drawn again after five minutes, and in the minute in which it is no longer offered.
        assertEquals(listOf(705, 702), listOf(35, 11).map { m -> NextRule.changesAt(f.copy(go = m to .6f)) })
    }

    @Test fun `a running block shows its minutes and a stopwatch does not`() {
        assertEquals("24 min", NextRule.of(f.copy(running = 24 to .6f, next = 705)).word)
        assertEquals("Running", NextRule.of(f.copy(running = 0 to 0f)).word)
    }

    @Test fun `start appears ten minutes before and the time before that`() {
        assertEquals(NextUp(NextKind.NEXT, "3 pm", route = "home/next", letter = "M"), NextRule.of(f.copy(next = 900, nextLetter = "M")))
        assertEquals("begin:abc", NextRule.of(f.copy(next = 705, nextId = "abc")).route)
        assertEquals(NextKind.NEXT, NextRule.of(f.copy(next = 711)).kind)
        assertEquals(NextKind.SOON, NextRule.of(f.copy(next = 710)).kind)
        assertEquals(1f, NextRule.of(f.copy(next = 700)).share)
    }

    @Test fun `ten minutes are offered unless a block runs or begins now`() {
        val b = f.copy(back = "10 min" to "ten", badly = true, story = true)
        assertEquals(NextUp(NextKind.BACK, "10 min", route = "ten"), NextRule.of(b))
        assertEquals("the evening questions come before it", NextKind.RED, NextRule.of(b.copy(minute = 1210, open = 3)).kind)
        assertEquals(NextKind.RUN, NextRule.of(b.copy(running = 5 to .5f)).kind)
        assertEquals(NextKind.SOON, NextRule.of(b.copy(next = 705)).kind)
    }

    @Test fun `open half hours are red only in the evening`() {
        assertEquals(NextKind.FOCUS, NextRule.of(f.copy(open = 2)).kind)
        assertEquals("Answer 2", NextRule.of(f.copy(minute = 1200, open = 2)).word)
    }

    @Test fun `badly, story, plan, in this order`() {
        val e = NextRule.Facts(1290, badly = true, story = true, empty = true, known = false)
        assertEquals("coach/kuro", NextRule.of(e).route)
        assertEquals("stories", NextRule.of(e.copy(badly = false)).route)
        assertEquals("schedule", NextRule.of(e.copy(badly = false, story = false)).route)
        assertEquals("Plan", NextRule.of(e.copy(minute = 1000, badly = false, story = false)).word)
        // Schedule is only for somebody who has never planned anything.
        assertEquals(NextUp(NextKind.FOCUS, "Focus", route = "home"), NextRule.of(e.copy(badly = false, story = false, known = true)))
        assertEquals(NextUp(NextKind.DONE, "Done", route = "today"), NextRule.of(NextRule.Facts(1000, done = true)))
    }

    @Test fun `half an hour before bedtime it leads to the night`() {
        val n = NextRule.Facts(1350, bed = 1380, story = true)
        assertEquals(NextUp(NextKind.SLEEP, "Sleep", route = "home/evening"), NextRule.of(n))
        assertEquals(NextKind.STORY, NextRule.of(n.copy(minute = 1349)).kind)
        assertEquals(NextKind.SLEEP, NextRule.of(n.copy(open = 1)).kind)
        assertEquals(1350, NextRule.changesAt(NextRule.Facts(1300, bed = 1380)))
    }

    @Test fun `every state has an example for the Test page`() {
        NextKind.entries.forEach { k -> assertEquals(k, NextWidget.sample(k).kind) }
    }

    @Test fun `it is drawn again when something changes by itself`() {
        assertEquals(890, NextRule.changesAt(f.copy(next = 900)))
        assertEquals(901, NextRule.changesAt(NextRule.Facts(895, next = 900)))
        assertEquals(1200, NextRule.changesAt(f))
        assertEquals(1440, NextRule.changesAt(NextRule.Facts(1300)))
    }

    @Test fun `times are short`() {
        assertEquals(listOf("12 am", "6:30 am", "12 pm", "9:05 pm"), listOf(0, 390, 720, 1265).map(NextRule::time))
    }
}
