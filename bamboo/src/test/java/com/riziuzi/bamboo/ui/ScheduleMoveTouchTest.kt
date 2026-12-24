package com.riziuzi.bamboo.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.toSize
import com.riziuzi.bamboo.core.BlockType
import com.riziuzi.bamboo.data.BambooDb
import com.riziuzi.bamboo.data.PlanItem
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Round 19 (your note: "I am not able to hold and drag the blocks in schedule"): hold a block, drag it down past the
 * next one, let go, and the plan has it at its new time; a quick slide still scrolls and a tap still opens. Boots
 * Robolectric, so it runs on the PC, not on CI.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xhdpi")
class ScheduleMoveTouchTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val dao by lazy { BambooDb.get(rule.activity).dao() }

    @Before fun fresh() {
        com.riziuzi.bamboo.ui.LocalFirst.forget()
        BambooDb.forgetAll(close = false)
    }

    /** Room finishes its own work from the move (it refreshes after writes) before Robolectric closes the database. */
    @After fun settle() {
        rule.waitForIdle()
        Thread.sleep(600)
        fresh()
    }

    private fun open() {
        runBlocking {
            listOf(
                PlanItem("polity", BlockType.FOCUS.name, 540, 120, false, 0L),
                PlanItem("maths", BlockType.FOCUS.name, 690, 90, false, 0L),
                PlanItem("history", BlockType.FOCUS.name, 900, 90, false, 0L),
            ).forEach { dao.putPlanItem(it) }
        }
        rule.setContent { BambooTheme { ScheduleScreen() } }
        rule.waitUntil(5_000) { rule.onAllNodes(hasTestTag("plan-maths")).fetchSemanticsNodes().isNotEmpty() }
    }

    /** Where Maths' card is, in the Schedule's own space. */
    private fun mathsAt(): Offset {
        val all = rule.onNodeWithTag("schedule").getBoundsInRoot()
        val b = rule.onNodeWithTag("plan-maths").getBoundsInRoot()
        return Offset((b.left + b.right).value / 2f - all.left.value, (b.top + b.bottom).value / 2f - all.top.value)
            .let { Offset(it.x * rule.density.density, it.y * rule.density.density) }
    }

    @Test
    fun heldAndDraggedPastHistoryItMovesAfterIt() {
        open()
        val p = mathsAt()
        rule.mainClock.autoAdvance = false
        rule.onNodeWithTag("schedule").performTouchInput { down(p) }
        rule.mainClock.advanceTimeBy(700L)
        rule.waitForIdle()
        assertTrue("lifted", rule.onAllNodes(hasTestTag("schedule-moving")).fetchSemanticsNodes().isNotEmpty())
        // The day spreads out, but the held card stays under the finger.
        val all = rule.onNodeWithTag("schedule").getBoundsInRoot()
        val card = rule.onNodeWithTag("schedule-moving-card").getBoundsInRoot()
        val fingerY = all.top.value + p.y / rule.density.density
        assertTrue("card ${card.top}..${card.bottom}, finger $fingerY", fingerY in card.top.value - 4f..card.bottom.value + 4f)
        repeat(40) {
            rule.onNodeWithTag("schedule").performTouchInput { moveBy(Offset(0f, 14f)) }
            rule.mainClock.advanceTimeBy(20L)
        }
        rule.onNodeWithTag("schedule").performTouchInput { up() }
        rule.mainClock.autoAdvance = true
        rule.waitUntil(5_000) { runBlocking { dao.plan() }.first { it.id == "maths" }.startMinute != 690 }
        val m = runBlocking { dao.plan() }.first { it.id == "maths" }.startMinute
        assertTrue("after History (ends 4:30 pm): $m", m >= 990)
    }

    @Test
    fun aQuickTapStillOpensItAndNothingMoves() {
        open()
        val p = mathsAt()
        rule.onNodeWithTag("schedule").performTouchInput { down(p); up() }
        rule.waitForIdle()
        assertEquals(0, rule.onAllNodes(hasTestTag("schedule-moving")).fetchSemanticsNodes().size)
        assertEquals(690, runBlocking { dao.plan() }.first { it.id == "maths" }.startMinute)
    }
}
