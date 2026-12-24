package com.riziuzi.bamboo.ui

import com.riziuzi.bamboo.core.BlockType
import com.riziuzi.bamboo.data.PlanItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Round 19 (your note): a block held in Schedule and moved. Through free time it follows the finger and its place in
 * the gap is its time; pushed against another block it only gives a little; pushed past half of it, it crosses over,
 * and coming back takes the same push again. Plain JVM, so CI runs it. Sizes are in px with 1 px = 1 dp.
 */
class ScheduleDragTest {
    private fun focus(id: String, start: Int, len: Int) = PlanItem(id, BlockType.FOCUS.name, start, len, false, 0L)
    private val polity = focus("polity", 540, 120)
    private val maths = focus("maths", 690, 90)
    private val history = focus("history", 900, 90)
    private val dsa = focus("dsa", 1080, 60)
    private val sleep = PlanItem("sleep", BlockType.SLEEP_WAKE.name, 1380, 450, false, 0L)
    private val day = listOf(polity, maths, history, dsa, sleep)

    private val cardH = 56f
    private val pad = 6f

    private fun drag(item: PlanItem): ScheduleDrag {
        val others = day.filter { it.id != item.id }
        val layout = dragLayout(others, cardH) { free -> (free * 0.5f).coerceIn(cardH + 2 * pad + 20f, 230f) }
        return ScheduleDrag(item.startMinute, item.minutes, layout, cardH, pad, spillOf(others)).also { it.grab(it.top) }
    }

    private fun card(d: ScheduleDrag, id: String) = d.layout.cards.first { it.id == id }

    @Test
    fun itStartsAtItsOwnTimeInItsOwnGap() {
        val d = drag(maths)
        d.move(d.top)
        assertEquals(690, d.minute)
        assertEquals("Polity is above it", 1, d.after)
        assertTrue(d.fits)
    }

    @Test
    fun throughFreeTimeItFollowsAndItsPlaceIsItsTime() {
        val d = drag(maths)
        val t0 = d.top
        d.move(t0 + 20f)
        assertEquals(t0 + 20f, d.top, 0.01f)
        assertTrue("later: ${d.minute}", d.minute > 690)
        assertEquals("in steps of 5", 0, d.minute % 5)
        assertNull(d.pressing)
    }

    @Test
    fun pushedAgainstABlockItOnlyGivesALittle() {
        val d = drag(maths)
        val history = card(d, "history")
        // The finger 30 px into History: not half way, so the card stops at it with a little give.
        val hi = history.top - pad - cardH
        d.move(hi + 30f)
        assertEquals("history", d.pressing)
        assertTrue("gives, but less than a quarter card: ${d.press}", d.press > 0f && d.press < 0.25f * cardH)
        assertEquals(1, d.after)
        assertEquals("the last moment before History", 900 - 90, d.minute)
    }

    @Test
    fun pushedPastHalfItCrossesOverAndLandsJustAfter() {
        val d = drag(maths)
        val history = card(d, "history")
        var y = d.top
        while (d.crossings == 0 && y < history.bottom + 200f) {
            y += 6f
            d.move(y)
        }
        assertEquals(1, d.crossings)
        assertEquals("history", d.crossed)
        assertTrue(d.crossedDown)
        assertEquals("History is above it now", 2, d.after)
        assertEquals("just after History", 990, d.minute)
        assertTrue("it landed below History", d.top >= history.bottom + pad - 0.01f)
    }

    @Test
    fun comingBackTakesTheSamePushAgain() {
        val d = drag(maths)
        val history = card(d, "history")
        var y = d.top
        while (d.crossings == 0) { y += 6f; d.move(y) }
        // Back up a little: it presses on History from below, and stays after it.
        d.move(y - 20f)
        assertEquals(1, d.crossings)
        assertEquals(2, d.after)
        // Back up all the way past it: it crosses back.
        var k = y
        while (d.crossings == 1 && k > history.top - 300f) { k -= 6f; d.move(k) }
        assertEquals(2, d.crossings)
        assertFalse(d.crossedDown)
        assertEquals(1, d.after)
    }

    @Test
    fun heldFarFromWhereItIsDrawnItStillCrosses() {
        // The bug you hit: the finger was measured on the list and the card on the spread-out day, and every frame
        // the card was pulled back to the finger's list place, so it pressed on History and never got over it.
        val others = day.filter { it.id != "maths" }
        val layout = dragLayout(others, cardH) { free -> (free * 0.5f).coerceIn(cardH + 2 * pad + 20f, 230f) }
        val d = ScheduleDrag(690, 90, layout, cardH, pad, spillOf(others))
        val history = card(d, "history")
        var y = 66f // where Maths sits on the list
        d.grab(y)
        repeat(25) { y += 6f; d.move(y); d.move(y) } // a move, then a frame held still
        assertEquals(1, d.crossings)
        assertEquals(2, d.after)
        assertTrue("past History: ${d.top}", d.top >= history.bottom + pad - 0.01f)
    }

    @Test
    fun aBlockTooLongForAGapSaysNoRoom() {
        // Polity (2 h) between History (ends 4:30 pm) and DSA (6 pm): 1 h 30 of free time.
        val d = drag(polity)
        var y = d.top
        while (d.after < 2 && y < 2000f) { y += 6f; d.move(y) }
        assertEquals("History and Maths above it", 2, d.after)
        assertFalse(d.fits)
        assertEquals("it would go back", 540, d.minute)
    }

    @Test
    fun theNightSleepsEndKeepsTheMorningClear() {
        // Moved above Polity, Maths can't start before 6:30 am, when the night's sleep ends.
        val d = drag(maths)
        var y = d.top
        while (d.after > 0 && y > -1000f) { y -= 6f; d.move(y) }
        d.move(y - 400f)
        assertEquals(0, d.after)
        assertEquals(390, d.minute)
    }
}
