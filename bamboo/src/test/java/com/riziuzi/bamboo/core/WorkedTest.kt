package com.riziuzi.bamboo.core

import com.riziuzi.bamboo.data.BlockRow
import com.riziuzi.bamboo.data.SessionRow
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/** The minutes that were really studied, and the longest time without a gap. */
class WorkedTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private val day = LocalDate.of(2026, 12, 27)
    private fun at(minute: Int, sec: Int = 0) = day.atStartOfDay(zone).toInstant().toEpochMilli() + minute * 60_000L + sec * 1000L

    private fun block(id: String, from: Long, to: Long, planned: Int, kept: Int, end: EndReason, part: Long = 0L, subject: String? = null) = BlockRow(
        id, null, BlockType.FOCUS.name, day.toString(), "EVENING", planned, Rules.sessionsFor(planned, 0), kept,
        if (kept >= Rules.sessionsFor(planned, 0)) BlockStatus.COMPLETED.name else if (kept > 0) BlockStatus.PARTIAL.name else BlockStatus.MISSED.name,
        end.name, from, to, zone.id, 1_800_000L, schemaVersion = 1, ruleVersion = 2, partMs = part, subject = subject,
    )
    private fun session(b: BlockRow, index: Int, at: Long, tag: String? = "Polity") = SessionRow(b.clientEventId, index, tag, "polity", false, 900, null, false, 10, at, 1, 2)
    private fun input(blocks: List<BlockRow>, sessions: List<SessionRow>) = Analytics.Input(blocks, sessions, emptyList(), emptyList(), zone, at(1300))

    @Test fun tenAndNineMinutesAreNineteen() {
        // The day of the screenshot: a block of 10 minutes, then another one that was stopped after 9.
        val a = block("a", at(1206), at(1216), 10, 1, EndReason.ALL_SESSIONS_DONE)
        val b = block("b", at(1216, 40), at(1225, 45), 30, 0, EndReason.STOPPED_BY_STUDENT, part = 9 * 60_000L + 5_000L, subject = "Polity")
        assertEquals(10, Worked.minutes(a))
        assertEquals(9, Worked.minutes(b))
        assertEquals("one sitting: there was no gap", 19, Worked.longest(listOf(a, b)))
        val i = input(listOf(a, b), listOf(session(a, 0, at(1216))))
        assertEquals(19, i.minutesOn(day))
        assertEquals(19, Analytics.day(i, day).focusMinutes)
        assertEquals(listOf("Polity" to 19), Analytics.day(i, day).subjects)
    }

    @Test fun aGapEndsTheSitting() {
        val a = block("a", at(600), at(660), 60, 2, EndReason.ALL_SESSIONS_DONE)
        val b = block("b", at(660, 45), at(720, 45), 60, 2, EndReason.ALL_SESSIONS_DONE)
        val c = block("c", at(731), at(761), 30, 1, EndReason.ALL_SESSIONS_DONE)
        assertEquals(listOf(120, 30), Worked.sittings(listOf(c, a, b)).map { it.minutes })
        // Stopped or silent in between: the next one is a new sitting, however soon it began.
        val quiet = block("q", at(600), at(645), 90, 1, EndReason.NO_VOICE_REPLY)
        assertEquals("only the kept check-in", 30, Worked.minutes(quiet))
        assertEquals(60, Worked.longest(listOf(quiet, block("n", at(646), at(706), 60, 2, EndReason.ALL_SESSIONS_DONE))))
    }

    @Test fun theLastCheckInCanBeShorter() {
        assertEquals(45, Worked.minutes(block("a", at(600), at(645), 45, 2, EndReason.ALL_SESSIONS_DONE)))
        assertEquals(30, Worked.minutes(block("a", at(600), at(645), 45, 1, EndReason.NO_VOICE_REPLY)))
    }

    @Test fun olderBlocksAreReadFromTheClock() {
        val old = block("o", at(600), at(600 + 47), 90, 1, EndReason.STOPPED_BY_STUDENT, part = -1L)
        assertEquals(47, Worked.minutes(old))
        // A long pause never counts as work.
        assertEquals(60, Worked.minutes(block("o", at(600), at(600 + 95), 90, 1, EndReason.STOPPED_BY_STUDENT, part = -1L)))
        assertEquals(0, Worked.minutes(block("x", at(600), at(620), 30, 0, EndReason.APP_STOPPED)))
    }

    @Test fun numbersAndFillersAreNoTopic() {
        val a = block("a", at(600), at(660), 60, 2, EndReason.ALL_SESSIONS_DONE)
        val said = listOf(session(a, 0, at(630)).copy(heardText = "ten minutes of polity"), session(a, 1, at(660)).copy(heardText = "I read about federalism in polity"))
        assertEquals(listOf("federalism"), Analytics.words(said).map { it.word })
    }

    /** What the student saw on 1 January 2027: chosen, commitment, couldn't, hard, make, match, that's, time, tried. */
    @Test fun everydayWordsAreNoTopic() {
        java.io.File("src/main/assets/meaning/words.txt").useLines { com.riziuzi.bamboo.text.Topics.use(it) }
        val a = block("a", at(600), at(660), 60, 2, EndReason.ALL_SESSIONS_DONE)
        val said = listOf("I tried hard but couldn't make time, that’s my chosen commitment to match", "I solved exercises about force, and the river Ganga", "Mughals, photosynthesis and the supreme court")
        assertEquals(setOf("force", "river", "ganga", "mughals", "photosynthesis", "court"), Analytics.words(said.mapIndexed { i, w -> session(a, i, at(630 + i)).copy(heardText = w) }, 20).map { it.word }.toSet() - "supreme")
    }

    /** K-03: 20 topics each from UPSC, NEET and JEE stay; 60 everyday words are left out. */
    @Test fun topicsStayAndEverydayWordsAreLeftOut() {
        java.io.File("src/main/assets/meaning/words.txt").useLines { com.riziuzi.bamboo.text.Topics.use(it) }
        val a = block("a", at(600), at(660), 60, 2, EndReason.ALL_SESSIONS_DONE)
        fun left(l: List<String>) = l.filter { w -> Analytics.words(listOf(session(a, 0, at(630)).copy(heardText = "I read about $w", subjectTag = null)), 20).any { it.word == w } }
        val topics = mapOf(
            "UPSC" to "polity federalism preamble ordinance judiciary parliament constitution governance secularism lokpal panchayat mughals ashoka buddhism harappa monsoon biodiversity inflation diplomacy ethics",
            "NEET" to "photosynthesis mitosis meiosis genetics enzyme neuron nephron hormone chromosome ribosome respiration digestion ecology taxonomy anatomy botany zoology angiosperm mitochondria evolution",
            "JEE" to "calculus integration differentiation trigonometry matrices vectors probability thermodynamics electrostatics kinematics optics magnetism stoichiometry thermochemistry electrochemistry equilibrium polymers algebra permutation parabola",
        ).mapValues { it.value.split(" ") }
        topics.forEach { (k, l) -> assertEquals(k, 20, l.toSet().size); assertEquals("$k: left out", emptyList<String>(), l - left(l).toSet()) }
        val every = ("today yesterday tomorrow morning evening night little people really something nothing everything about because before after again always never often " +
            "thing things better good great hard easy long short quick first second third last next many much more most some " +
            "start started finish finished read reading write writing think thought know learn learned understand remember question answer chapter example practice").split(" ").distinct()
        assertEquals(60, every.size); assertEquals("taken for topics", emptyList<String>(), left(every))
    }

    @Test fun aHalfHourNobodyAskedAboutIsNoAnswer() {
        val a = block("a", at(600), at(630), 30, 1, EndReason.ALL_SESSIONS_DONE)
        assertEquals(0, Analytics.answers(listOf(session(a, 0, at(630)).copy(heardText = null, responseLatencyMs = null)), emptyList()).total)
        assertEquals(1, Analytics.answers(listOf(session(a, 0, at(630))), emptyList()).yes)
    }
}
