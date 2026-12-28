package com.riziuzi.bamboo.morning

import com.riziuzi.bamboo.focus.HelpRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class MorningTextTest {
    private val monday = LocalDateTime.of(2026, 12, 28, 6, 31)
    private val found = listOf(
        HelpRule.Found("late", 9, 12, 25, "Maths"), HelpRule.Found("early", 6, 12, 18), HelpRule.Found("avoid", 1, 6, subject = "Polity"), HelpRule.Found("phone", 4, 12, 90),
        HelpRule.Found("night", 4, 5, usual = 6f), HelpRule.Found("much", 7, 12, 6), HelpRule.Found("back", 4, 4, 4), HelpRule.Found("unseen", 2, 9),
    )

    @Test
    fun ownDayUsesRealFacts() {
        val l = MorningText.of(DayFacts(monday, monday.minusDays(1).withHour(22).withMinute(40), 5, "Polity", 540)).lines
        assertEquals("It is 6:31 on a Monday, and I am up.", l[0])
        assertEquals("Last night I put the phone away at 10:40.", l[1])
        assertEquals("Yesterday I finished five blocks, and I can do that again.", l[2])
        assertEquals("Today I start with Polity at 9:00.", l[l.size - 2])
        assertEquals("I am ready. I begin now.", l.last())
    }

    /** The lines follow from what the student did: each kind of trouble has its own ones, with the student's own numbers. */
    @Test
    fun linesFollowFromTheLastTwoWeeks() {
        val all = found.associate { it.k to MorningText.of(DayFacts(monday, found = it)).lines }
        assertTrue("I often start about 25 minutes late. Today I start on time." in all.getValue("late"))
        assertTrue("I often stop after about 18 minutes. Today I stay until the end." in all.getValue("early"))
        assertTrue("I have put off Polity for two weeks. Today I open it." in all.getValue("avoid"))
        assertTrue("On four of the last days, videos took the time I had planned for work." in all.getValue("phone"))
        assertTrue("I was away for four days, and today I am back." in all.getValue("back"))
        assertEquals(found.size, all.values.toSet().size)
    }

    @Test
    fun goodDaysAreNamedAndGoOn() {
        assertTrue("I have studied on five days in a row. Today is the sixth." in MorningText.of(DayFacts(monday, blocks = 2, row = 5)).lines)
        assertTrue("I have studied on 14 days in a row, and today I go on." in MorningText.of(DayFacts(monday, row = 14)).lines)
        val d = LocalDate.of(2026, 12, 28)
        fun day(back: Long, got: Int) = HelpRule.Day(d.minusDays(back), 7f, listOf(HelpRule.Block("Maths", 540, 2, got, 0)))
        assertEquals(2, MorningText.row(listOf(day(4, 2), day(3, 0), day(2, 1), day(1, 2)), d))
        assertEquals("a day without a plan does not break it", 3, MorningText.row(listOf(day(5, 1), day(3, 1), day(1, 2)), d))
        assertEquals(0, MorningText.row(listOf(day(1, 0)), d))
    }

    @Test
    fun theExamIsNamedWhenItIsNear() {
        assertTrue("GATE is in 43 days, and I use this one." in MorningText.of(DayFacts(monday, exam = 43, examName = "GATE")).lines)
        assertTrue("My exam is tomorrow, and I use this one." in MorningText.of(DayFacts(monday, exam = 1)).lines)
        assertTrue(MorningText.of(DayFacts(monday, exam = 400, examName = "GATE")).lines.none { "GATE" in it })
        assertTrue(MorningText.of(DayFacts(monday, exam = -3, examName = "GATE")).lines.none { "GATE" in it })
    }

    /** What the phone does not know is left out, and an empty day before is never held against anybody. */
    @Test
    fun missingFactsAreLeftOut() {
        val l = MorningText.of(DayFacts(monday)).lines
        assertTrue(l.none { "Last night" in it || "start with" in it || "no block" in it || "null" in it })
        assertTrue("Yesterday is over, and today is a new day." in l)
        assertTrue("Yesterday I finished one block, and I can do that again." in MorningText.of(DayFacts(monday, blocks = 1)).lines)
    }

    @Test
    fun shortNightHasFourLines() {
        (found + null).forEach { assertEquals(4, MorningText.of(DayFacts(monday, monday.minusHours(4), 2, "Polity", 540, it), short = true).lines.toSet().size) }
        assertEquals(4, MorningText.of(DayFacts(monday), short = true).lines.toSet().size)
    }

    /** Two mornings after each other never sound the same, and no line comes twice in one text. */
    @Test
    fun everyMorningIsDifferent() = (found + null).forEach { k ->
        val days = (0L..6L).map { MorningText.of(DayFacts(monday.plusDays(it), found = k)).lines }
        days.zipWithNext { a, b -> assertNotEquals(a.drop(1), b.drop(1)) }
        days.forEach { assertEquals(it.size, it.toSet().size) }
    }

    /** The design page shows exactly the lines of the app: with PLANT_FRAMES set, they are written there for four mornings each. */
    @Test
    fun linesForTheDesignPage() {
        val dir = System.getenv("PLANT_FRAMES") ?: return
        fun q(s: String) = "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
        fun of(k: HelpRule.Found?, row: Int) = (0L..3L).joinToString(",", "[", "]") { d ->
            MorningText.of(DayFacts(monday.plusDays(d), monday.plusDays(d - 1).withHour(22).withMinute(40), 3, "Polity", 540, k, row, 43, "GATE")).lines.joinToString(",", "[", "]", transform = ::q)
        }
        val all = listOf("good" to of(null, 5)) + found.map { it.k to of(it, 0) }
        java.io.File(dir, "lines.json").writeText(all.joinToString(",", "{", "}") { (k, v) -> q(k) + ":" + v })
    }

    /** Nobody is asked anything, nobody has to believe in anything, and no text is longer than a minute and a half. */
    @Test
    fun noQuestionsAndNotTooLong() = (found + null).forEach { k ->
        for (d in 0L..7L) {
            val r = MorningText.of(DayFacts(monday.plusDays(d), monday.minusHours(8), 12, "Modern Indian History", 540, k, 0, 43, "UPSC Prelims"))
            assertFalse(r.lines.any { '?' in it })
            assertFalse(r.lines.any { l -> listOf("god", "gita", "lord", "pray", "soul", "bless").any { it in l.lowercase().split(' ', '.', ',') } })
            val ms = r.lines.sumOf { l -> wordsOf(l).sumOf(::wordMs) + 660 }
            assertTrue("${k?.k} takes $ms", ms in 15_000..90_000)
        }
    }
}
