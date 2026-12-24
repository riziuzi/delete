package com.riziuzi.bamboo.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import com.riziuzi.bamboo.data.PlanItem
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt

/** Another block's card while one is being moved: its time, and where its card is (px, down the list). */
internal data class DragCard(val id: String, val start: Int, val end: Int, val top: Float, val bottom: Float)

/** The day laid out for a move: the other blocks' cards with their free time between them, and where the list ends. */
internal data class DragLayout(val cards: List<DragCard>, val bottom: Float, val gaps: List<Triple<Float, Float, Int>>)

/** The free time before tomorrow's day starts: the part of a block (the night's sleep) that runs past midnight. */
internal fun spillOf(items: List<PlanItem>): Int = items.maxOfOrNull { (it.startMinute + it.minutes - 1440).coerceAtLeast(0) } ?: 0

/**
 * The other blocks laid out for a move (round 19): cards [cardH] tall in time order, the free time between them
 * [gapOf] tall (a little to scale, and always room for the card being moved). [gaps] are each gap's top, bottom and
 * free minutes, for the "free" words.
 */
internal fun dragLayout(others: List<PlanItem>, cardH: Float, gapOf: (Int) -> Float): DragLayout {
    var y = 0f
    var prevEnd = spillOf(others)
    val gaps = ArrayList<Triple<Float, Float, Int>>()
    val cards = others.sortedBy { it.startMinute }.map { o ->
        val free = (o.startMinute - prevEnd).coerceAtLeast(0)
        val g = gapOf(free)
        gaps += Triple(y, y + g, free)
        y += g
        val c = DragCard(o.id, o.startMinute, o.startMinute + o.minutes, y, y + cardH)
        y += cardH
        prevEnd = o.startMinute + o.minutes
        c
    }
    val free = ((cards.firstOrNull()?.start ?: 0) + 1440 - prevEnd).coerceIn(0, 1440)
    val g = gapOf(free)
    gaps += Triple(y, y + g, free)
    return DragLayout(cards, y + g, gaps)
}

/**
 * Round 19 (your note): a block held in Schedule and moved to a new time. Through free time it follows the finger, and
 * where it sits between two blocks is its time (from the end of the one above to the start of the one below, in steps
 * of 5 minutes). Pushed against another block it gives only a little, like rubber; pushed past half of it, it crosses
 * over to its other side at once (the screen plays that as a quick, springy jump). [start] and [len] are its time.
 */
internal class ScheduleDrag(
    private val start: Int,
    private val len: Int,
    val layout: DragLayout,
    private val cardH: Float,
    private val pad: Float,
    private val spill: Int,
) {
    private val cards = layout.cards
    private val firstAfter = cards.count { it.start < start }
    /** How many of the other blocks are above it now. */
    var after = firstAfter
        private set
    /** Where its card's top is drawn (px, down the list). */
    var top = 0f
        private set
    var minute = start
        private set
    /** It fits where it is (false: no room between those two blocks). */
    var fits = true
        private set
    /** The block it is pushed against, and how hard (px of give: + it is above that block, - below). */
    var pressing: String? = null
        private set
    var press = 0f
        private set
    /** Every crossing counts up; the last block crossed, and whether it was crossed going down. */
    var crossings = 0
        private set
    var crossed: String? = null
        private set
    var crossedDown = false
        private set
    /** Where the finger holds the card (its top less the finger's), and how far a crossing has put it ahead. */
    private var hold = 0f
    private var lead = 0f
    private val give = 0.25f * cardH

    private fun lo() = (cards.getOrNull(after - 1)?.bottom ?: 0f) + pad
    private fun hi() = (cards.getOrNull(after)?.top ?: layout.bottom) - pad - cardH
    private fun tLo() = cards.getOrNull(after - 1)?.end ?: spill
    private fun tHi() = (cards.getOrNull(after)?.start ?: minOf(1435 + len, (cards.firstOrNull()?.start ?: 1440) + 1440)) - len
    private fun rubber(x: Float) = give * (1f - exp(-x / give))
    private fun crossAt(c: DragCard) = 0.5f * (c.bottom - c.top) + 0.3f * cardH

    init {
        top = placeOf(start)
    }

    /** Where a card starting at [m] sits in the gap it is in now. */
    fun placeOf(m: Int): Float {
        val lo = lo()
        val hi = hi()
        val a = tLo()
        val b = tHi()
        val f = if (b > a) ((m - a).toFloat() / (b - a)).coerceIn(0f, 1f) else 0.5f
        return if (hi > lo) lo + f * (hi - lo) else (lo + hi) / 2f
    }

    /** The finger takes hold: [fingerTop] is where the finger would put the card's top. */
    fun grab(fingerTop: Float) {
        hold = top - fingerTop
        lead = 0f
    }

    /** The finger moved: [fingerTop] is where it would put the card's top. */
    fun move(fingerTop: Float) {
        var want = fingerTop + hold + lead
        pressing = null
        press = 0f
        for (guard in 0 until 16) {
            val lo = lo()
            val hi = hi()
            val above = cards.getOrNull(after - 1)
            val below = cards.getOrNull(after)
            if (below != null && want > hi) {
                val ex = want - hi
                if (ex > crossAt(below)) {
                    // Pushed past half of it: over it, landing just below it.
                    after++
                    crossings++
                    crossed = below.id
                    crossedDown = true
                    val land = below.bottom + pad
                    lead += land - want
                    want = land
                    continue
                }
                pressing = below.id
                press = rubber(ex)
                top = hi + press
                break
            }
            if (above != null && want < lo) {
                val ex = lo - want
                if (ex > crossAt(above)) {
                    after--
                    crossings++
                    crossed = above.id
                    crossedDown = false
                    val land = above.top - pad - cardH
                    lead += land - want
                    want = land
                    continue
                }
                pressing = above.id
                press = -rubber(ex)
                top = lo + press
                break
            }
            top = when {
                want < lo -> lo - rubber(lo - want)
                want > hi -> hi + rubber(want - hi)
                else -> want
            }
            // In free time, the card slides back under the finger (never into a neighbour) after a crossing put it ahead.
            if (lead != 0f && want in lo..hi) {
                val w = (fingerTop + hold + lead * 0.85f).coerceIn(lo, hi)
                lead = w - fingerTop - hold
                if (abs(lead) < 0.5f) lead = 0f
                top = w
            }
            break
        }
        val lo = lo()
        val hi = hi()
        val a = tLo()
        val b = tHi()
        fits = b >= a
        val f = if (hi > lo) ((top - lo) / (hi - lo)).coerceIn(0f, 1f) else 0.5f
        val raw = a + f * (b - a)
        minute = when {
            !fits -> start
            after == firstAfter && abs(raw - start) < 2.5f -> start
            else -> ((raw / 5f).roundToInt() * 5).coerceIn(a, b)
        }
    }
}

/**
 * Round 19: hold a block in the list (still for a moment), then drag. Before the hold a slide is a scroll and a quick
 * lift is a tap, left to the list; once held, every touch is the move's (read first, so the list doesn't scroll).
 * [hit] names the block under a point (px, down the list); [onDrag] gets the finger (px, down the screen) on every move
 * and about every frame while held still, so the list can scroll at its edges.
 */
internal fun Modifier.holdToMove(
    hit: (Float) -> String?,
    onLift: (id: String, y: Float, height: Float) -> Unit,
    onDrag: (y: Float, height: Float) -> Unit,
    onDrop: () -> Unit,
): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        val id = hit(down.position.y) ?: return@awaitEachGesture
        val slop = viewConfiguration.touchSlop
        val ended = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis.coerceAtMost(420L)) {
            while (true) {
                val e = awaitPointerEvent(PointerEventPass.Initial)
                val c = e.changes.firstOrNull { it.id == down.id } ?: break
                if (!c.pressed || e.changes.count { it.pressed } > 1) break
                if ((c.position - down.position).getDistance() > slop) break
            }
            true
        }
        if (ended != null) return@awaitEachGesture
        onLift(id, down.position.y, size.height.toFloat())
        var y = down.position.y
        try {
            while (true) {
                val e = withTimeoutOrNull(16L) { awaitPointerEvent(PointerEventPass.Initial) }
                if (e != null) {
                    val c = e.changes.firstOrNull { it.id == down.id } ?: break
                    e.changes.forEach { it.consume() }
                    if (!c.pressed) break
                    y = c.position.y
                }
                onDrag(y, size.height.toFloat())
            }
        } finally {
            onDrop()
        }
    }
}
