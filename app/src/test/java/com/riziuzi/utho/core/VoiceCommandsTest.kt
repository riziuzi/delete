package com.riziuzi.utho.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VoiceCommandsTest {
    private val subjects = listOf("Polity", "History", "Economy", "Environment")
    private fun p(t: String) = VoiceCommands.parse(t, subjects)

    @Test fun breaks() {
        assertEquals(VoiceCommands.Break(10), p("break 10 minute"))
        assertEquals(VoiceCommands.Break(15), p("pandrah minute ka break"))
        assertEquals(VoiceCommands.Break(10), p("das minute ka break lena hai"))
        assertEquals(VoiceCommands.Break(30), p("aadha ghanta break"))
        assertEquals(VoiceCommands.Break(10), p("chai break"))
        assertEquals(VoiceCommands.Break(45), p("forty five minutes break"))
        assertEquals(VoiceCommands.Break(20), p("Polity padha, ab 20 min ka break"))
    }

    @Test fun breakEvenIsStudyNotABreak() {
        assertNull(p("economy mein break even analysis padha"))
    }

    @Test fun stopForToday() {
        assertEquals(VoiceCommands.StopForToday, p("aaj ke liye bas"))
        assertEquals(VoiceCommands.StopForToday, p("Ethics padha, aaj ke liye bas"))
        assertEquals(VoiceCommands.StopForToday, p("that's it for today"))
    }

    @Test fun switchSubject() {
        assertEquals(VoiceCommands.Switch("History"), p("subject badlo History"))
        assertEquals(VoiceCommands.Switch("Economy"), p("Polity ho gaya, switch to Economy"))
        assertEquals(VoiceCommands.Switch("Environment"), p("ab environment padhunga"))
        assertNull(p("subject badlo")) // no subject named
    }

    @Test fun back() {
        assertEquals(VoiceCommands.Back, p("wapas aa gaya"))
        assertEquals(VoiceCommands.Back, p("I'm back"))
    }

    @Test fun plainNotesAreNotCommands() {
        assertNull(p("fundamental rights aur DPSP padha"))
        assertNull(p("history mein mughal empire"))
    }
}
