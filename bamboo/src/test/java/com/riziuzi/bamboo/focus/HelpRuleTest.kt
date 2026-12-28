package com.riziuzi.bamboo.focus

import com.riziuzi.bamboo.focus.HelpRule.Act
import com.riziuzi.bamboo.focus.HelpRule.Block
import com.riziuzi.bamboo.focus.HelpRule.Day
import com.riziuzi.bamboo.focus.HelpRule.Now
import com.riziuzi.bamboo.focus.HelpRule.Open
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class HelpRuleTest {
    private val today = LocalDate.of(2026, 12, 27)
    private fun days(n: Int, night: (Int) -> Float? = { 7f }, b: (Int) -> List<Block>) = (0 until n).map { Day(today.minusDays((n - it).toLong()), night(it), b(it)) }
    private fun ok(s: String, at: Int, n: Int = 2) = Block(s, at, n, n, 2, n * 30)
    private val plan = listOf(Open("m", "Maths", 540, 90), Open("p", "Polity", 660, 60), Open("h", "History", 930, 60))
    private val now = Now(580, plan, ever = 43, easy = "Polity")

    private val late = days(14) { d -> listOf(if (d % 2 == 0) Block("Maths", 540, 3, 1, 34, 40) else ok("Maths", 540, 3), ok("Polity", 660)) }
    private val early = days(14) { d -> listOf(if (d % 2 == 0) Block("Maths", 540, 2, 0, 3, 17) else ok("Maths", 540), ok("Polity", 660)) }

    @Test fun `blocks that begin late give a start now, and the time at which it ends`() {
        val f = HelpRule.read(late, today)!!
        assertEquals("late", f.k); assertEquals(7, f.times); assertEquals(35, f.number); assertEquals("Maths", f.subject)
        val m = HelpRule.message(f, now)!!
        assertEquals("Start Maths now", m.title); assertEquals(Act.START, m.act); assertEquals("m", m.id)
        // The next block begins at 11: only one hour is left of the hour and a half.
        assertEquals(60, m.minutes)
        assertTrue(m.what.contains("9 am") && m.what.contains("10:40 am")); assertEquals("You still complete 1 h of 1 h 30 min.", m.get)
    }

    @Test fun `with nothing to start now it offers to move the block, if there is room`() {
        val f = HelpRule.read(late, today)
        val before = now.copy(minute = 500)
        assertEquals("Move Maths to 9:30 am", HelpRule.message(f, before)!!.title)
        assertNull(HelpRule.message(f, before.copy(room = { _, _ -> false })))
    }

    @Test fun `blocks that stop early become short ones`() {
        val m = HelpRule.message(HelpRule.read(early, today), now)!!
        assertEquals("early", m.k); assertEquals(15, m.minutes); assertTrue(m.why.contains("17 minutes"))
    }

    @Test fun `too much planned keeps the first blocks of today and takes the others out`() {
        val d = days(10) { listOf(ok("Maths", 540), ok("Polity", 660, 1), Block("History", 800, 2, 0, null), Block("Essay", 900, 2, 0, null)) }
        val f = HelpRule.read(d, today)!!
        assertEquals("much", f.k); assertEquals(3, f.number)
        val m = HelpRule.message(f, now.copy(minute = 400, open = listOf(Open("a", "Maths", 540, 60), Open("b", "Polity", 660, 60), Open("c", "History", 800, 60), Open("d", "Essay", 900, 60))))!!
        assertEquals(listOf("c", "d"), m.ids); assertEquals("Do only Maths and Polity today", m.title)
        assertNull(HelpRule.message(f, now.copy(minute = 400, open = listOf(Open("a", "Maths", 540, 60)))))
    }

    @Test fun `one subject that is never begun is named`() {
        val d = days(8) { listOf(ok("Maths", 540), Block("Essay", 800, 2, 0, null)) }
        val m = HelpRule.message(HelpRule.read(d, today), now)!!
        assertEquals("10 minutes of Essay", m.title); assertEquals("Essay was planned 8 times and started 0 times in the last 2 weeks.", m.why)
    }

    @Test fun `videos at the time of a block are the reason before anything else`() {
        val d = days(8) { i -> listOf(if (i % 2 == 0) Block("Maths", 540, 2, 0, 30, 5, 25) else ok("Maths", 540), ok("Polity", 660)) }
        val m = HelpRule.message(HelpRule.read(d, today), now.copy(closed = "Instagram"))!!
        assertEquals("phone", m.k); assertTrue(m.what.contains("Instagram stay blocked"))
        assertTrue(HelpRule.message(HelpRule.read(d, today), now)!!.what.contains("face down"))
    }

    @Test fun `a short night counts only on the morning after it`() {
        val d = days(10, { if (it % 3 == 0) 4.7f else 7.3f }) { i -> listOf(if (i % 3 == 0) Block("Maths", 540, 2, 0, null) else ok("Maths", 540), ok("Polity", 660)) }
        val f = HelpRule.read(d, today)!!
        assertEquals("night", f.k)
        assertEquals(Act.NAP, HelpRule.message(f, now.copy(night = 4.7f))!!.act)
        assertNull(HelpRule.message(f, now.copy(night = 7f))); assertNull(HelpRule.message(f, now.copy(night = 4.7f, minute = 1000)))
    }

    @Test fun `after days away nothing has to be made up for`() {
        val d = days(9) { i -> listOf(if (i < 5) ok("Maths", 540) else Block("Maths", 540, 2, 0, null)) }
        val m = HelpRule.message(HelpRule.read(d, today), now)!!
        assertEquals("No study recorded for 4 days.", m.why); assertEquals("Your 43 min of study so far still count.", m.get)
    }

    @Test fun `without a reason there is one question, and each answer has its own task`() {
        val d = days(4) { i -> listOf(Block("Maths", 540, 2, if (i == 0) 2 else 0, if (i == 0) 0 else null), Block("Polity", 660, 2, 0, null)) }
        val f = HelpRule.read(d.drop(1).let { l -> listOf(d[0]) + l.map { it.copy(blocks = it.blocks.mapIndexed { x, b -> if (x == 0) b.copy(got = 1, delay = 0) else b }) } }, today)!!
        assertEquals("unseen", f.k)
        val m = HelpRule.message(f, now)!!
        assertEquals(Act.ASK, m.act); assertEquals("What stopped you?", m.title)
        val by = HelpRule.ANSWERS.associate { (k, _) -> k to HelpRule.message(f, now.copy(answer = k))!! }
        assertEquals(listOf(Act.NAP, Act.TEN, Act.LESS, Act.TEN), listOf("tired", "begin", "other", "phone").map { by.getValue(it).act })
        assertEquals(Act.FREE, HelpRule.message(f, now.copy(answer = "tired", minute = 1100))!!.act)
    }

    @Test fun `somebody new or somebody who does well hears nothing`() {
        assertNull(HelpRule.read(emptyList(), today))
        assertNull(HelpRule.read(days(3) { listOf(ok("Maths", 540)) }, today))
        assertNull(HelpRule.read(days(14) { i -> listOf(if (i == 5) Block("Maths", 540, 2, 0, null) else ok("Maths", 540)) }, today))
        assertNull(HelpRule.message(HelpRule.read(late, today), now.copy(busy = true)))
        assertNull(HelpRule.message(HelpRule.read(late, today), now.copy(minute = 1370)))
    }

    @Test fun `every message says why, what to do and what one gets, without an invented word`() {
        val bad = Regex("joint|\\brow\\b|\\blid\\b|grove|\\blit\\b|trust|streak|DSA|\\bhang", RegexOption.IGNORE_CASE)
        val l = Help.KINDS.map { it to Help.sample(it)?.m } + HelpRule.ANSWERS.map { it.first to Help.sample("unseen", it.first)?.m } +
            Back.Step.entries.flatMap { s -> listOf(Back.Offer(s, "Maths", 43, "yesterday at 4 pm", "Polity"), Back.Offer(s, "Maths", 0, null, "Polity")) }.map { it.step.name to HelpRule.of(it, 680) }
        l.forEach { (k, m) ->
            assertTrue(k, m != null)
            listOf(m!!.why, m.what, m.get).forEach { s -> assertTrue("$k: $s", s.length in 20..110 && s.endsWith(".") && s[0].isUpperCase()); assertFalse("$k: $s", bad.containsMatchIn(s)) }
            assertTrue(k, m.title.isNotBlank() && m.button.isNotBlank() && m.short.length <= 11)
        }
    }
}
