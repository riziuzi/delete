package com.riziuzi.bamboo.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CheckInCommandsTest {
    @Test fun startOver() = assertEquals(CheckInCommands.Cmd.START_OVER, CheckInCommands.of(listOf("Start over.")))
    @Test fun cancel() = assertEquals(CheckInCommands.Cmd.CANCEL, CheckInCommands.of(listOf("cancel")))
    @Test fun answerIsNotACommand() = assertNull(CheckInCommands.of(listOf("polity chapter on the preamble")))
    @Test fun closingDoneIsDropped() {
        assertEquals(CheckInCommands.Cmd.DONE, CheckInCommands.of(listOf("polity preamble", "done")))
        assertEquals(listOf("polity preamble"), CheckInCommands.withoutDone(listOf("polity preamble", "done")))
        assertEquals(listOf("maths integration"), CheckInCommands.withoutDone(listOf("maths integration done.")))
    }
}
