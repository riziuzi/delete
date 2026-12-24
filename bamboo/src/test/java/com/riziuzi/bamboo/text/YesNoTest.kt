package com.riziuzi.bamboo.text

import com.riziuzi.bamboo.text.YesNo.Said
import org.junit.Assert.assertEquals
import org.junit.Test

/** "Did you do your Polity?": a plain yes, an honest no, and everything that is an answer of its own. */
class YesNoTest {
    private fun all(want: Said?, vararg said: String) = said.forEach { assertEquals(it, want, YesNo.of(it)) }

    @Test fun plainYes() = all(Said.YES, "Yes", "yeah", "Yes I did.", "haan", "Haan ji", "ho gaya", "haan ho gaya", "kar liya", "yes done", "हाँ")

    @Test fun honestNo() = all(
        Said.NO, "No", "nope", "nahi", "Nahi yaar", "No I was on my phone", "I didn't do it", "I did not study", "nothing", "kuch nahi kiya", "nahi padha", "so gaya tha",
        "not really", "I got distracted", "no no", "नहीं", "nahi ho paya",
    )

    @Test fun workIsAnAnswer() = all(
        null, "I read chapter four of polity", "polity", "no I did chemistry instead", "nahi maths kiya", "I solved twenty questions", "federalism padha",
        "not finished yet", "I didn't finish but I read half of it", "pura nahi hua", "yes I read the preamble", "newton's laws and notes", "",
    )
}
