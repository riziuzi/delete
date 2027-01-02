package com.riziuzi.bamboo.ui

import android.graphics.Bitmap
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.riziuzi.bamboo.focus.DayProgress
import com.riziuzi.bamboo.morning.SoftWakeScreen
import com.riziuzi.bamboo.phone.HoldScreen
import com.riziuzi.bamboo.phone.HoldWhat
import com.riziuzi.bamboo.phone.What
import com.riziuzi.bamboo.sleep.AsleepScreen
import com.riziuzi.bamboo.sleep.LaterScreen
import com.riziuzi.bamboo.sleep.Night
import com.riziuzi.bamboo.sleep.NightPart
import com.riziuzi.bamboo.ui.checkin.CheckInPage
import com.riziuzi.bamboo.ui.checkin.CheckInStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * No text leaves the glass, and none is cut off without "…": the phone's own pages (check-in, alarm, sleep, blocked app, the page before a permission) with
 * short and very long names, on small and large phones, and with Android's larger letters. The pages of the web are
 * measured in ci/core-tests/web/edge.mjs. With EDGE_FRAMES it saves pictures.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h1000dp-xhdpi")
class EdgeTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private data class Glass(val w: Int, val h: Int, val fs: Float)
    private val sizes = listOf(Glass(320, 568, 1f), Glass(360, 760, 1f), Glass(412, 915, 1f), Glass(360, 760, 1.3f))
    private val names = listOf("Bio", "Environment and ecology revision, part 12", "Environmentandecologyrevisionwithoutspac")
    private var at by mutableIntStateOf(0)

    private fun day(n: String) = DayProgress(listOf(DayProgress.Row(n, 30, 60, true), DayProgress.Row("$n 2", 0, 60)), DayProgress.Part(n, 30, 60, listOf(60)), 30)

    /** Every line of every text that is on the page, in dp of the page. */
    private fun outside(g: Glass): List<String> {
        val d = rule.activity.resources.displayMetrics.density
        return rule.onAllNodes(hasText("", substring = true) and SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true).fetchSemanticsNodes().flatMap { n ->
            val l = mutableListOf<TextLayoutResult>().also { n.config[SemanticsActions.GetTextLayoutResult].action?.invoke(it) }.firstOrNull() ?: return@flatMap emptyList()
            val t = l.layoutInput.text.text
            val pushed = generateSequence(n.parent) { it.parent }.any { it.config.contains(SemanticsProperties.VerticalScrollAxisRange) }
            val low = when {
                t.isBlank() || pushed -> null
                l.multiParagraph.height - l.size.height > .4f * (l.getLineBottom(0) - l.getLineTop(0)) && !l.isLineEllipsized(l.lineCount - 1) -> "\"${t.take(50)}\" is cut off below"
                (n.positionInRoot.y + n.size.height) / d > g.h + 1f -> "\"${t.take(50)}\" lies below the page"
                else -> null
            }
            (0 until l.lineCount).mapNotNull { i ->
                val a = (n.positionInRoot.x + l.getLineLeft(i)) / d; val b = (n.positionInRoot.x + l.getLineRight(i)) / d
                when {
                    t.isBlank() -> null
                    a < -1f || b > g.w + 1f -> "\"${t.take(50)}\" from $a to $b of ${g.w}"
                    l.getLineRight(i) - l.getLineLeft(i) > l.size.width + 2f && !l.isLineEllipsized(i) -> "\"${t.take(50)}\" is cut off"
                    else -> null
                }
            } + listOfNotNull(low)
        }
    }

    private fun measure(vararg pages: Pair<String, @Composable () -> Unit>) {
        val all = sizes.flatMap { g -> pages.map { g to it } }
        rule.mainClock.autoAdvance = false
        rule.setContent {
            val (g, page) = all[at]
            key(at) { BambooTheme { CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, g.fs)) { Box(Modifier.size(g.w.dp, g.h.dp).background(Color(0xFF2F3236))) { page.second() } } } }
        }
        val out = System.getenv("EDGE_FRAMES")?.let(::File)?.also { it.mkdirs() }
        var seen = 0
        val bad = all.indices.flatMap { i ->
            rule.runOnUiThread { at = i; androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications() }; rule.mainClock.advanceTimeBy(1_600); rule.waitForIdle()
            val (g, page) = all[i]
            out?.let { dir ->
                val v = rule.activity.findViewById<View>(android.R.id.content)
                val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).also { v.draw(android.graphics.Canvas(it)) }
                Bitmap.createBitmap(b, 0, 0, minOf(g.w * 2, v.width), minOf(g.h * 2, v.height)).let { c -> File(dir, "${page.first}-${g.w}-${g.fs}.png").outputStream().use { c.compress(Bitmap.CompressFormat.PNG, 100, it) } }
            }
            seen += rule.onAllNodes(hasText("", substring = true), useUnmergedTree = true).fetchSemanticsNodes().size
            outside(g).map { "${page.first}, ${g.w} wide, letters ${g.fs}: $it" }
        }
        assertTrue("nothing was measured", seen > 0)
        assertEquals("", bad.joinToString("\n"))
    }

    @Test fun theCheckIn() = measure(*names.flatMapIndexed { i, n ->
        fun page(s: CheckInStage, words: String = "", note: String? = null, typed: String = ""): @Composable () -> Unit = { CheckInPage(s, day(n), words, note, true, .3f, 5, 0L, typed, {}, {}, {}, {}, {}, {}, {}) }
        listOf("check$i-listen" to page(CheckInStage.LISTENING, "$n $n $n"), "check$i-type" to page(CheckInStage.TYPING, typed = "$n $n", note = "Voice input is not available. Please type."), "check$i-saved" to page(CheckInStage.RESULT, n), "check$i-stopped" to page(CheckInStage.STOPPED, note = "Block stopped"))
    }.toTypedArray())

    @Test fun theAlarm() = measure(
        "alarm-camera" to { Box { GateOverlay(hasCamera = true, joints = emptyMap(), count = 0, target = 100, depth = 0f, upY = Float.NaN, downY = Float.NaN, done = false, onAskCamera = {}, needLight = true, waking = 0, onWaking = {}) } },
        "alarm-touch" to { Box { GateOverlay(hasCamera = false, joints = emptyMap(), count = 99, target = 100, depth = 0f, upY = Float.NaN, downY = Float.NaN, done = false, onAskCamera = {}, needLight = false, waking = 42, onWaking = {}) } },
        "alarm-done" to { Box { GateOverlay(hasCamera = true, joints = emptyMap(), count = 100, target = 100, depth = 0f, upY = Float.NaN, downY = Float.NaN, done = true, onAskCamera = {}, needLight = false, waking = null, onWaking = {}) } },
        "soft" to { SoftWakeScreen("10:54 am", .4f, 0, up = false, onUp = {}, onSofter = {}) },
        "soft-up" to { SoftWakeScreen("10:54 am", .7f, 1, up = true, onUp = {}, onSofter = {}) },
        "sleep" to { AsleepScreen(Night(NightPart.ASLEEP, false, 587 * 60_000L, .16f, "10:54 am", 100, 23, true), {}, {}, {}, {}) },
        "later" to { LaterScreen(1_798_747_200_000L, 1_798_747_200_000L + 296 * 60_000L, 1_798_747_200_000L + 371 * 60_000L, listOf(names[1], names[2]), {}, {}, {}) },
    )

    @Test fun theOtherPagesOfThePhone() = measure(*(names.flatMapIndexed { i, n ->
        listOf<Pair<String, @Composable () -> Unit>>("blocked$i" to { HoldScreen(HoldWhat(n, "1 h 25 min", "left", 0, 62f, true, 240, false), n, null, onBack = {}) {} }, "blocked$i-open" to { HoldScreen(HoldWhat(n, "1 h 25 min", "left", 0, 62f, false, 240, false), n, null, startDone = true, onBack = {}) {} }, "goon$i" to { GoOnScreen(n) {} })
    } + What.entries.map { w -> "ask-$w" to (@Composable { AskPage(w, w.text, friends = true, onYes = {}, onNo = {}) }) }).toTypedArray())
}
