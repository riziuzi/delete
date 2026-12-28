package com.riziuzi.bamboo.world

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** What the phone takes as a new book of thoughts, and how often it asks for one. */
class BookRulesTest {
    private val body = (1..25).joinToString("\n") { "# old | rest\nLine $it" }

    @Test fun `the book in the repository is one the phone accepts`() {
        val f = listOf(File("../book/thoughts.txt"), File("book/thoughts.txt")).first { it.exists() }
        assertTrue(BookRules.number(f.readText()) >= 1)
        assertTrue("it stays small", f.length() < BookRules.MOST)
    }

    @Test fun `an error page, a cut-off file and a huge file are refused`() {
        assertEquals(7, BookRules.number("// Bamboo, the book of thoughts. Number 7\n$body"))
        assertEquals(0, BookRules.number("<html>404: Not Found</html>"))
        assertEquals(0, BookRules.number(""))
        assertEquals(0, BookRules.number("// Bamboo, the book of thoughts. Number 7\n# old\nOne line"))
        assertEquals(0, BookRules.number("// Bamboo, the book of thoughts. Number 7\n$body" + "x".repeat(BookRules.MOST)))
    }

    @Test fun `it is asked for once a day`() {
        val h = 3_600_000L; val now = 1_000 * h
        assertTrue(BookRules.due(0, now))
        assertFalse(BookRules.due(now - 19 * h, now))
        assertTrue(BookRules.due(now - 21 * h, now))
        assertTrue("a clock that was set back does not stop it", BookRules.due(now + h, now))
    }
}
