package com.riziuzi.bamboo.ui.checkin

import android.graphics.Bitmap
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.riziuzi.bamboo.focus.DayProgress
import com.riziuzi.bamboo.ui.BambooTheme
import com.riziuzi.bamboo.ui.Motion
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.abs
import kotlin.math.sin

/**
 * Your orders for the check-in: very minimal, today's subjects, this session, the voice and the ten seconds as one moving
 * picture, the question and the words; a tap on the circle counts, and two words below cancel the check-in or stop the block. With CHECK_FRAMES it saves pictures and a film of the real page.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h1000dp-xhdpi")
class CheckInPageTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private data class S(
        val name: String, val w: Int = 390, val h: Int = 844, val stage: CheckInStage = CheckInStage.LISTENING, val words: String = "", val note: String? = null, val open: Boolean = true,
        val level: Float = 0f, val sec: Int = 10, val doneAt: Long = 0L, val typed: String = "", val p: DayProgress = DayProgress.EXAMPLE, val fs: Float = 1f,
    )

    private val said = "I read the fundamental rights and solved twenty questions"
    private val long = "$said, then I revised the writs, made notes on the directive principles and compared both with the constitution of Ireland, and at the end I repeated the last chapter without the book"
    private val many = DayProgress(
        listOf(DayProgress.Row("Current affairs", 30, 30), DayProgress.Row("Science & Tech", 90, 120), DayProgress.Row("Economy", 0, 90), DayProgress.Row("Essay", 0, 60), DayProgress.Row("Geography", 0, 60), DayProgress.Row("Polity", 60, 90, true), DayProgress.Row("Ethics", 0, 45)),
        DayProgress.Part("Evening study", 150, 210, listOf(120, 90)), 30,
    )
    private val steps = listOf(
        S("1-start", open = false),
        S("2-listening", sec = 8),
        S("3-receiving", words = said, level = 0.45f, sec = 5),
        S("4-hurry", sec = 3),
        S("5-finish", words = long, level = 0.7f, sec = 0),
        S("6-saved", stage = CheckInStage.RESULT, words = said),
        S("7-cancelled", stage = CheckInStage.CANCELLED),
        S("8-noanswer", stage = CheckInStage.STOPPED, note = "Block stopped"),
        S("9-typing", h = 520, stage = CheckInStage.TYPING, typed = "Fundamental rights"),
        S("a-small", w = 320, h = 568, words = said, level = 0.45f, sec = 5),
        S("b-many", w = 360, h = 760, words = said, level = 0.45f, sec = 5, p = many),
        S("c-small-typing", w = 320, h = 300, stage = CheckInStage.TYPING, typed = long),
        S("d-session-only", w = 360, h = 700, sec = 9, p = DayProgress(emptyList(), DayProgress.Part("Maths", 60, 0), 30)),
        S("e-large-text", w = 360, h = 800, words = said, level = 0.45f, sec = 5, fs = 1.4f),
        S("g-stopped", stage = CheckInStage.ENDED),
        S("f-problem", h = 520, stage = CheckInStage.TYPING, note = "Voice input is not available. Please type."),
    )

    private var s by mutableStateOf(steps[0])
    private var film = false
    private val taps = mutableListOf<String>()

    @After fun back() { Motion.forced = null }

    private fun show() = rule.setContent {
        BambooTheme {
            key(if (film) 0 else s) {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, s.fs)) { Box(Modifier.size(s.w.dp, s.h.dp)) {
                    CheckInPage(s.stage, s.p, s.words, s.note, s.open, s.level, s.sec, s.doneAt, s.typed, {}, { taps += "type" }, { taps += "speak" }, { taps += "count" }, { taps += "cancel" }, { taps += "stop" }, { taps += "close" })
                } }
            }
        }
    }

    private fun shot(f: File) {
        val view = rule.activity.findViewById<View>(android.R.id.content)
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(android.graphics.Canvas(bmp))
        Bitmap.createBitmap(bmp, 0, 0, minOf(s.w * 2, view.width), minOf(s.h * 2, view.height)).let { c -> f.outputStream().use { c.compress(Bitmap.CompressFormat.PNG, 100, it) } }
    }

    @Test fun everyStepAtEverySize() {
        show()
        val out = System.getenv("CHECK_FRAMES")?.let(::File)?.also { it.mkdirs() }
        steps.forEach { step ->
            s = step
            rule.mainClock.advanceTimeBy(1500)
            rule.waitForIdle()
            out?.let { shot(File(it, "${step.name}.png")) }
            val typing = step.stage == CheckInStage.TYPING
            if (step.h > 400) rule.onNodeWithTag("checkin-voice").getBoundsInRoot().let { v -> assertTrue("${step.name}: $v", v.bottom - v.top >= if (typing) 150.dp else 240.dp) }
            // The words never lie on the picture or on the symbol, and have room for a line at least.
            val tag = if (typing) "checkin-type" else if (step.stage == CheckInStage.RESULT) "checkin-text" else "checkin-live"
            if (step.words.isNotBlank() || typing) rule.onNodeWithTag(tag).getBoundsInRoot().let { w ->
                assertTrue("${step.name}: $w", w.bottom - w.top >= 28.dp && w.bottom.value <= step.h - (if (typing) 56 else 70))
                if (step.h > 400) assertTrue("${step.name}: $w", w.top >= rule.onNodeWithTag("checkin-voice").getBoundsInRoot().bottom)
            }
        }
    }

    @Test fun theQuestionTheWordsAndTwoWaysOut() {
        s = steps[2]; show()
        listOf("What did you study?", said, "Cancel the check-in", "Stop the block").forEach { rule.onNodeWithText(it).assertIsDisplayed() }
        // Today, the session and the seconds are drawn; a screen reader still gets them.
        rule.onNodeWithContentDescription("Today 40 percent completed, this session 67 percent completed, 5 seconds to answer").assertIsDisplayed()
        assertEquals(4, rule.onAllNodes(hasText("", substring = true)).fetchSemanticsNodes().size)
        // Once it is decided, only the words stay.
        for ((step, texts) in listOf("6-saved" to 1, "7-cancelled" to 0, "g-stopped" to 0)) { s = steps.first { it.name == step }; rule.waitForIdle(); assertEquals(step, texts, rule.onAllNodes(hasText("", substring = true)).fetchSemanticsNodes().size) }
    }

    @Test fun eachTapDoesWhatItShows() {
        fun step(n: String) { s = steps.first { it.name == n }; rule.waitForIdle() }
        s = steps[1]; show()
        rule.onNodeWithTag("checkin-voice").performClick(); rule.onNodeWithContentDescription("Type").performClick(); rule.onNodeWithText("Cancel the check-in").performClick(); rule.onNodeWithText("Stop the block").performClick()
        step("3-receiving"); rule.onNodeWithTag("checkin-voice").performClick(); rule.onNodeWithContentDescription("Edit").performClick()
        step("f-problem"); rule.onNodeWithContentDescription("Speak").performClick()
        step("9-typing"); rule.onNodeWithContentDescription("Save").performClick()
        // After the decision the circle does nothing more.
        step("7-cancelled"); rule.onNodeWithTag("checkin-voice").performClick()
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        assertEquals(listOf("count", "type", "cancel", "stop", "count", "type", "speak", "count", "close"), taps)
    }

    /** The real page from its opening to the dark, 30 pictures a second, with a made-up voice. */
    @Test fun film() {
        val out = System.getenv("CHECK_FRAMES")?.let { File(it, "film") }
        assumeTrue(out != null)
        out!!.mkdirs()
        Motion.forced = false
        film = true
        rule.mainClock.autoAdvance = false
        s = S("film", open = false)
        show()
        val spoken = said.split(' ')
        val from = 2.9f; val per = 0.36f
        val end = from + spoken.size * per
        val saveAt = end + 2.5f
        for (i in 0 until ((saveAt + 4.3f) * 30).toInt()) {
            val t = i / 30f
            val talks = t in from - 0.25f..end
            val loud = if (!talks) 0f else (0.18f + 0.5f * abs(sin(t * 8.3f)) * (0.55f + 0.45f * sin(t * 3.1f + 1f)) + 0.12f * abs(sin(t * 23f))).coerceIn(0f, 1f)
            val n = if (t < from) 0 else (((t - from) / per).toInt() + 1).coerceAtMost(spoken.size)
            s = if (t < saveAt) s.copy(open = t > 0.5f, sec = (10 - (t - 0.5f).coerceAtLeast(0f)).let { kotlin.math.ceil(it).toInt() }.coerceIn(0, 10), level = loud, words = spoken.take(n).joinToString(" "))
            else s.copy(stage = CheckInStage.RESULT, words = said, level = 0f, doneAt = if (s.doneAt > 0) s.doneAt else System.currentTimeMillis())
            rule.mainClock.advanceTimeBy(if (i % 3 == 0) 34 else 33, ignoreFrameDuration = true)
            shot(File(out, "%04d.png".format(i)))
        }
    }
}
