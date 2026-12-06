package com.riziuzi.utho.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QuestionsTest {
    private fun q(id: String) = Question(id, "subject", id, "", 0)

    @Test
    fun atMostThreeNewADay() {
        val s = QuestionRules.merge(QState(), listOf(q("a"), q("b"), q("c"), q("d")), 100)
        assertEquals(listOf("a", "b", "c"), s.open.map { it.id })
        // Next day the fourth one comes.
        val s2 = QuestionRules.merge(s, listOf(q("a"), q("d")), 101)
        assertEquals(listOf("a", "b", "c", "d"), s2.open.map { it.id })
    }

    @Test
    fun unansweredExpiresAfterSevenDaysAndStaysAwayAMonth() {
        val s = QuestionRules.merge(QState(), listOf(q("a")), 100)
        val later = QuestionRules.merge(s, listOf(q("a")), 107)
        assertTrue(later.open.isEmpty())
        assertTrue(QuestionRules.merge(later, listOf(q("a")), 120).open.isEmpty())
        assertEquals(listOf("a"), QuestionRules.merge(later, listOf(q("a")), 137).open.map { it.id })
    }

    @Test
    fun noMeansNeverAgain() {
        val s = QuestionRules.answer(QuestionRules.merge(QState(), listOf(q("a")), 100), "a", yes = false)
        assertTrue(QuestionRules.merge(s, listOf(q("a")), 200).open.isEmpty())
        assertTrue("a" in s.never)
    }

    @Test
    fun yesIsNotAskedAgainThatWeek() {
        val s = QuestionRules.answer(QuestionRules.merge(QState(), listOf(q("a")), 100), "a", yes = true)
        assertTrue(QuestionRules.merge(s, listOf(q("a")), 102).open.isEmpty())
    }

    @Test
    fun newSubjectNeedsTwoDays() {
        val known = listOf("Sociology", "Polity")
        val oneDay = listOf(1L to "aaj sociology padhi", 1L to "sociology ke notes")
        assertTrue(QuestionRules.newSubjects(oneDay, listOf("Polity"), known).isEmpty())
        val twoDays = oneDay + (2L to "Sociology revision")
        assertEquals(listOf("Sociology"), QuestionRules.newSubjects(twoDays, listOf("Polity"), known))
        assertTrue(QuestionRules.newSubjects(twoDays, listOf("Polity", "sociology"), known).isEmpty())
    }

    @Test
    fun reminderMovesCloserToTheUsualStart() {
        assertEquals(600, QuestionRules.betterReminder(listOf(600, 630, 615, 620), 540))
        assertNull(QuestionRules.betterReminder(listOf(600, 630, 615), 540))
        assertNull(QuestionRules.betterReminder(listOf(560, 570, 580, 590), 540))
    }

    @Test
    fun lessOftenOnlyWhenNearlyAllAnswered() {
        assertEquals(2700, QuestionRules.lessOften(12, 11, 1800))
        assertNull(QuestionRules.lessOften(12, 10, 1800))
        assertNull(QuestionRules.lessOften(12, 12, 2700))
        assertNull(QuestionRules.lessOften(8, 8, 1800))
    }
}
