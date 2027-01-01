package com.riziuzi.bamboo.ui

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.assertIsDisplayed
import com.riziuzi.bamboo.desk.DeskPhotos
import com.riziuzi.bamboo.focus.Attendance
import com.riziuzi.bamboo.focus.Evening
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Today (round 15, your close: the calendar day, settled in a sheet): the sheet holds the first half hour to settle,
 * ✓ or ✕ sends it on and the next comes in, a striped half hour on the day brings its own up, and once all are
 * settled the sheet goes. Boots Robolectric, so it runs on the PC, not on CI.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xhdpi")
class TodayTouchTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val answers = ArrayList<Pair<String, Boolean>>()

    private fun show() {
        rule.setContent {
            CompositionLocalProvider(LocalSamplePhotos provides true) {
                TodayContent(sampleToday(), onAnswer = { k, y -> answers += k to y }, menu = {})
            }
        }
        rule.waitForIdle()
    }

    @Test
    fun theSheetSettlesOneThenTheNext() {
        show()
        rule.onNodeWithTag("today-sheet-count").assertTextEquals("1 of 2 to settle")
        rule.onNodeWithTag("today-yes").performClick()
        rule.waitForIdle()
        assertEquals(listOf("p#2" to true), answers)
        rule.onNodeWithTag("today-sheet-count").assertTextEquals("1 of 1 to settle")
        rule.onNodeWithTag("today-no").performClick()
        rule.waitForIdle()
        assertEquals(listOf("p#2" to true, "m#1" to false), answers)
        rule.mainClock.advanceTimeBy(600L)
        rule.onNodeWithTag("today-sheet").assertDoesNotExist()
        rule.onNodeWithTag("today-gaps").assertDoesNotExist()
    }

    /** C-18: the five kinds of evening question one after the other, answered with the finger, with and without a photo beside them. */
    @Test
    fun theFiveKindsAreAnsweredByTouch() {
        val date = java.time.LocalDate.of(2026, 12, 28); val zone = java.time.ZoneId.of("Asia/Kolkata")
        fun ms(t: String) = date.atTime(java.time.LocalTime.parse(t)).atZone(zone).toInstant().toEpochMilli()
        fun miss(id: String, a: String, b: String, kind: String, name: String) = Attendance.Miss(id, 0, ms(a), ms(b), null, asked = true, kind = kind, name = name)
        val misses = listOf(miss("bio", "07:00", "07:20", Evening.LATE, "Bio"), miss("maths", "09:00", "09:30", Evening.CHECK, "Maths"), miss("polity", "11:30", "11:50", Evening.STOP, "Polity"), miss("essay", "13:00", "13:30", Evening.OFF, "Essay"), miss("art", "15:00", "15:30", Evening.GONE, "Art"))
        val photos = listOf("maths", "essay").map { DeskPhotos.Photo(misses.first { m -> m.blockId == it }.toMs, "yes", it, null, null, index = 0) }
        val asks = listOf("Bio began at 7:20 am. Did you study before that?", "Maths, 9:00 to 9:30 am. Did you study?", "You stopped at 11:50 am. Did the last 20 minutes count?", "Bamboo was off at 1:30 pm. Did you study?", "Art at 3:00 pm did not run. Did you study without Bamboo?")
        val round = androidx.compose.runtime.mutableStateOf(0)
        val got = ArrayList<String>()
        rule.setContent {
            CompositionLocalProvider(LocalSamplePhotos provides true) {
                androidx.compose.runtime.key(round.value) {
                    TodayContent(buildToday(date, zone, ms("21:50"), emptyList(), emptyList(), misses, if (round.value % 2 == 1) photos else emptyList(), emptyList(), emptyMap()), onAnswer = { k, y -> got += "$k ${if (y) "yes" else "no"}" }, menu = {}, onPart = { got += "$it part" })
                }
            }
        }
        for ((n, answer) in listOf("yes", "yes", "part", "part", "no", "no").withIndex()) {
            got.clear(); round.value = n; rule.waitForIdle()
            val want = misses.mapIndexed { i, m ->
                rule.onNodeWithTag("today-sheet-count").assertTextEquals("1 of ${5 - i} to settle")
                rule.onNodeWithTag("today-question").assertTextEquals(asks[i]).assertIsDisplayed()
                val part = m.kind == Evening.CHECK || m.kind == Evening.OFF
                if (part) rule.onNodeWithTag("today-part").assertIsDisplayed() else rule.onNodeWithTag("today-part").assertDoesNotExist()
                if (n % 2 == 1 && part) rule.onNodeWithTag("today-sheet-photo").assertIsDisplayed() else rule.onNodeWithTag("today-sheet-photo").assertDoesNotExist()
                val a = if (answer == "part" && !part) "yes" else answer
                rule.onNodeWithTag("today-$a").performClick(); rule.waitForIdle(); rule.mainClock.advanceTimeBy(600L); rule.waitForIdle()
                "${m.key} $a"
            }
            assertEquals(want, got); rule.onNodeWithTag("today-sheet").assertDoesNotExist(); rule.onNodeWithTag("today-gaps").assertDoesNotExist()
        }
    }

    /** C-18: a block of 43 minutes with a check-in at its 31st minute and a question about the 10 minutes after it: one line under the other, and with its subject. */
    @Test
    fun noLineLiesOnAnother() {
        val date = java.time.LocalDate.of(2026, 12, 28); val zone = java.time.ZoneId.of("Asia/Kolkata")
        fun ms(t: String) = date.atTime(java.time.LocalTime.parse(t)).atZone(zone).toInstant().toEpochMilli()
        val block = com.riziuzi.bamboo.data.BlockRow("b", null, "FOCUS", "$date", "MORNING", 43, 2, 1, "PARTIAL", "STOPPED_BY_STUDENT", ms("09:32"), ms("10:12"), "Asia/Kolkata", 1_800_000L, schemaVersion = 1, ruleVersion = 1, subject = "SAT")
        fun half(i: Int, words: String, at: String) = com.riziuzi.bamboo.data.SessionRow("b", i, null, words, responseLatencyMs = null, coinsAwarded = 10, completedAtUtc = ms(at), schemaVersion = 1, ruleVersion = 1)
        fun ask(answer: String?) = Attendance.Miss("b", 1, ms("10:02"), ms("10:12"), answer, asked = true, kind = Evening.STOP)
        fun day(sessions: List<com.riziuzi.bamboo.data.SessionRow>, answer: String?) = buildToday(date, zone, ms("21:50"), listOf(block), sessions, listOf(ask(answer)), emptyList(), emptyList(), emptyMap())
        assertEquals("SAT", day(listOf(half(0, "", "10:02")), null).gaps.single().name)
        // Answered with Yes at 9:50 pm: it stands at 10:12 am, where the time was.
        assertEquals(listOf(602, 612), day(listOf(half(0, "", "10:02"), half(1, "✓ at night", "21:50")), "yes").blocks.single().halves.map { it.at })
        rule.setContent { TodayContent(day(listOf(half(0, "", "10:02")), "no"), onAnswer = { _, _ -> }, menu = {}) }
        rule.waitForIdle()
        rule.onNodeWithTag("today-half-b#1").performScrollTo()
        fun box(tag: String) = rule.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot
        val a = box("today-half-b#0"); val b = box("today-half-b#1"); val whole = box("today-block-b")
        org.junit.Assert.assertTrue("$a lies on $b", a.bottom <= b.top + 1f)
        org.junit.Assert.assertTrue("$b is cut by $whole", b.bottom <= whole.bottom + 1f && b.height > 12 * rule.density.density)
    }

    @Test
    fun aStripedHalfHourOnTheDayBringsItsOwnUp() {
        show()
        rule.onNodeWithTag("today-half-m#1").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("today-sheet-count").assertTextEquals("2 of 2 to settle")
        rule.onNodeWithTag("today-yes").performClick()
        rule.waitForIdle()
        assertEquals(listOf("m#1" to true), answers)
        rule.onNodeWithTag("today-sheet-count").assertTextEquals("1 of 1 to settle")
    }
}
