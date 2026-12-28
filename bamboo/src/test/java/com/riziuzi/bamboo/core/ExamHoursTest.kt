package com.riziuzi.bamboo.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The hours per subject come from study plans, and whatever the student changes wins. */
class ExamHoursTest {
    @Test fun gateKnowsTheShortNamesOfStudents() {
        val n = ExamHours.need("GATE CSE 2027", listOf("DSA", "OS", "DBMS", "Discrete Maths", "Guitar"), 200)
        assertEquals(mapOf("DSA" to 140, "OS" to 90, "DBMS" to 40, "Discrete Maths" to 135), n)
    }

    @Test fun twoSubjectsOfOnePartShareItsHours() {
        val n = ExamHours.need("NEET", listOf("Botany", "Zoology", "Physics"), 100)
        assertEquals(mapOf("Botany" to 138, "Zoology" to 138, "Physics" to 250), n)
    }

    @Test fun otherGatePapersAndUnknownExamsStayEmpty() {
        assertTrue(ExamHours.need("GATE ME", listOf("Maths"), 100).isEmpty())
        assertTrue(ExamHours.need("Bank PO", listOf("Maths"), 100).isEmpty())
        assertEquals(mapOf("Maths" to 80), ExamHours.need("Bank PO", listOf("Maths", "English"), 100, mapOf("Maths" to 80)))
    }

    @Test fun whatTheStudentTypedWins() {
        assertEquals(50, ExamHours.need("UPSC Prelims", listOf("Polity"), 100, ExamHours.read("Polity=50"))["Polity"])
        assertEquals("A B=5;Maths=90", ExamHours.write(mapOf("A=B" to 5, "Maths" to 90)))
        assertEquals(mapOf("Maths" to 90), ExamHours.read("Maths=90;=3;x=y"))
    }

    @Test fun theWayToTheExam() {
        val w = ExamHours.way(mapOf("Polity" to 120, "Ethics" to 70), mapOf("Polity" to 74f, "Ethics" to 22f), mapOf("Polity" to 6f, "Ethics" to 2f), 84)
        assertEquals(listOf("Ethics", "Polity"), w.map { it.subject })
        assertEquals(46f, w[0].reach, .01f); assertEquals(24f, w[0].short, .01f)
        // More than needed is not counted.
        assertEquals(120f, w[1].reach, .01f)
        assertEquals(30, ExamHours.more(24f, 84))
    }
}
