package com.riziuzi.bamboo.text

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [34])
class SameNameTest {
    @Test fun `alike from 90 of 100, without capitals, and never across different numbers`() {
        for ((a, b) in listOf("Maths" to "maths", "Maths" to "Math", "Geography" to "Geograpy", "Current affairs" to " current  affair")) assertTrue("$a, $b", SameName.same(a, b))
        for ((a, b) in listOf("Mathematics 1" to "Mathematics 2", "Essay" to "Essay 2", "History" to "Geography", "Biology" to "Geology", "Polity" to "Policy")) assertFalse("$a, $b", SameName.same(a, b))
        assertEquals(92, SameName.like("Mathematics 1", "Mathematics 2"))
    }

    @Test fun `the name with the most minutes stands for the group, and the hand is stronger than the rule`() {
        val m = mapOf("Math" to 30, "Maths" to 90, "maths" to 60, "Essay" to 40)
        val g = SameName.groups(m, SameName.Own())
        assertEquals(listOf("Maths" to 180, "Essay" to 40), g.map { it.name to it.all.sumOf { a -> a.second } })
        val alone = SameName.apart(g, SameName.Own(), "Math")
        assertEquals(listOf("Maths", "Essay", "Math"), SameName.groups(m, alone).map { it.name })
        val two = SameName.join(SameName.groups(m, alone), alone, "Essay", "Math")
        assertEquals(listOf("Maths", "Essay"), SameName.groups(m, two).map { it.name })
        // Written down and read again it is the same; joined again, nothing of the separation is left.
        assertEquals(two, SameName.Own.of(two.text()))
        val back = SameName.join(SameName.groups(m, two), two, "Maths", "Math")
        assertEquals(listOf("Maths"), SameName.groups(m, back).map { it.name })
        assertEquals(SameName.Own(), SameName.Own.of("nothing"))
    }
}
