package com.riziuzi.bamboo.ui.home

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import kotlin.math.pow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import com.riziuzi.bamboo.ui.Motion
import com.riziuzi.bamboo.ui.lanterns.LanternArt
import com.riziuzi.bamboo.ui.lanterns.LanternArt.glow
import com.riziuzi.bamboo.ui.lanterns.LanternArt.ignite
import com.riziuzi.bamboo.ui.lanterns.LanternArt.lotusLantern
import com.riziuzi.bamboo.ui.lanterns.LanternArt.moonLantern
import com.riziuzi.bamboo.ui.lanterns.LanternArt.paperLantern
import com.riziuzi.bamboo.ui.lanterns.LanternArt.smooth
import com.riziuzi.bamboo.ui.lanterns.LanternBlock
import com.riziuzi.bamboo.ui.lanterns.LanternDay
import com.riziuzi.bamboo.ui.lanterns.LanternKind
import com.riziuzi.bamboo.ui.lanterns.LanternPhase
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.exp
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Round 12: the paper of a lantern whose block was not done (grey, unlit). */
private val NotDoneGrey = Color(0xFFA9ADAB)

/** The hours written on the arc (6 am to midnight) and on the ring (four of them). */
internal val ArcHours = listOf(360, 540, 720, 900, 1080, 1260, 1440)
internal val RingHours = listOf(360, 720, 1080, 1440)
/** The arc's labels: [ArcHours], then 3 am, which only shows when the arc is turned past midnight. */
internal val ArcLabelHours = ArcHours + 180

/** Which of [ArcLabelHours] names the hour [m] (any day, a multiple of 3 hours). */
internal fun turnedHourLabel(m: Int): Int = when (val d = ((m % 1440) + 1440) % 1440 / 180) {
    0 -> 6
    1 -> 7
    else -> d - 2
}

/**
 * Round 19: the day as a turned arc shows it. Each block is drawn on the day nearest the middle of what the arc shows,
 * so turned past midnight tomorrow's blocks come round (not lit, not done), and turned back past 6 am last night's.
 * Returns the blocks and the ids drawn on another day than today.
 */
internal fun turnedDay(blocks: List<LanternBlock>, shift: Float): Pair<List<LanternBlock>, Set<String>> {
    if (shift == 0f) return blocks to emptySet()
    val middle = 900f + shift
    val moved = HashSet<String>()
    val out = blocks.map { b ->
        val k = kotlin.math.round((middle - b.start) / 1440f).toInt()
        if (k == 0) b else {
            moved += b.id
            b.copy(start = b.start + 1440 * k, end = b.end + 1440 * k)
        }
    }
    return out to moved
}

/** Lanterns on the home arc are this share of the Lantern sky's (round 3) size. */
private const val HANG_K = 0.58f
private const val RISE_S = 6f

/**
 * Round 10, rise 3: the three depths a finished lantern floats at. Near is big and bright, far small and dim; [lift]
 * is how far above the arc it rests.
 */
private class Depth(val scale: Float, val alpha: Float, val glow: Float, val lift: Float)

private val DEPTHS = listOf(Depth(0.6f, 1f, 1f, 30f), Depth(0.44f, 0.82f, 0.65f, 58f), Depth(0.31f, 0.58f, 0.4f, 82f))

/**
 * Where a lantern is drawn this frame (its top centre) and how big, and where its string is tied ([thread], a y):
 * for the focus lantern's glide down.
 */
internal class LanternSpot(val top: Offset, val k: Float, val thread: Float = top.y)

/**
 * The day as a gentle arc across the sky (final home, A1–A10): 6 am at the left, midnight at the right. Lanterns hang
 * under it at their start time (lowering as they come near), light softly when their block starts, and when it ends
 * they untie and rise to rest just above the arc. The hours are written on the arc; a bulb marks now.
 */
internal class ArcGeo(val w: Float, val h: Float, val zoom: Float = 0f, val shift: Float = 0f) {
    /** Round 10, step 9: slid down on the sky, the arc comes close (1.35 times, lower); everything on it grows too. */
    private val k = 1f + 0.35f * zoom
    val u = w / 400f * k
    private fun near(x: Float, y: Float) = Offset(0.5f * w + (x - 0.5f * w) * k, 0.05f * h + (y - 0.05f * h) * k + 0.05f * h * zoom)
    val p0 = near(-0.02f * w, 0.31f * h)
    val p1 = near(0.5f * w, 0.13f * h)
    val p2 = near(1.02f * w, 0.31f * h)

    /**
     * Round 14: [shift] minutes turned (the arc held and turned): everything is drawn that much earlier on it. Round 19
     * (your note: it didn't turn fully): turned, the day has no ends, so the arc turns on past midnight into tomorrow and
     * back past 6 am into last night; unturned it still runs 6 am to midnight.
     */
    fun s(minute: Float): Float = 0.04f + ((if (shift == 0f) minute.coerceIn(360f, 1440f) else minute) - shift - 360f) / 1080f * 0.92f
    /** The time (minutes from today's midnight, any day) at [s] along the arc. */
    fun minuteAtS(s: Float): Float = 360f + (s - 0.04f) / 0.92f * 1080f + shift
    fun at(minute: Float): Offset = LanternArt.curve(p0, p1, p2, s(minute)).first
    fun atS(s: Float): Offset = LanternArt.curve(p0, p1, p2, s).first
    /** The arc's height at screen x (for the done lanterns and labels). */
    fun yAtX(x: Float): Float {
        var lo = 0f
        var hi = 1f
        repeat(18) {
            val mid = (lo + hi) / 2f
            if (atS(mid).x < x) lo = mid else hi = mid
        }
        return atS((lo + hi) / 2f).y
    }
}

/** Size of a block's lantern at full size (before [HANG_K]): width and body height. */
private fun dims(b: LanternBlock, u: Float): Pair<Float, Float> = when (b.kind) {
    LanternKind.FOCUS -> 34f * u to (24f + 8f * LanternDay.sessions(b)) * u
    LanternKind.NAP -> 26f * u to 26f * u
    LanternKind.SLEEP -> 34f * u to 34f * u
}

/** Lantern x positions along the arc, nudged apart when blocks are close in time. */
internal fun hangXs(geo: ArcGeo, blocks: List<LanternBlock>): Map<String, Float> {
    val out = HashMap<String, Float>()
    var last = -1e9f
    blocks.sortedBy { it.start }.forEach { b ->
        val x = max(geo.at(b.start.toFloat()).x, last + 24f * geo.u)
        last = x
        out[b.id] = x
    }
    return out
}

/**
 * Draws the arc and its lanterns. [bubbleC]/[bubbleR] keep every hanging lantern clear of the island's bubble.
 * [skip] is the block whose lantern is drawn elsewhere (gliding down to the focus screen). Returns where the
 * [skip] lantern would be, so the glide starts from the arc.
 */
internal fun DrawScope.dayArc(
    geo: ArcGeo, blocks: List<LanternBlock>, minute: Float, t: Float, night: Float, alpha: Float,
    bubbleC: Offset, bubbleR: Float, labels: List<TextLayoutResult>, marks: Map<String, TextLayoutResult?>,
    releasedAt: Map<String, Float>, litAt: Map<String, Float>, skip: String?,
    touch: ArcTouch? = null, tilt: Float = 0f, skipped: Set<String> = emptySet(),
    /** Round 12: blocks whose time has passed without them being done: they stay on their string, grey and unlit. */
    notDone: Set<String> = emptySet(),
): LanternSpot? {
    touch?.hits?.clear()
    if (alpha <= 0.005f) return null
    val u = geo.u
    val calm = if (Motion.calm) 0f else 1f
    val now = geo.at(minute)
    // Round 10, rise 3: finished lanterns float at three depths; the one that ended last is the nearest.
    val doneOrder = blocks.filter { LanternDay.phase(it, minute, blocks) == LanternPhase.DONE }.sortedByDescending { it.end }.map { it.id }

    // The line: the part of the day already lived is warmer.
    val n = 140
    var prev = geo.atS(0f)
    val nowS = geo.s(minute)
    for (i in 1..n) {
        val s = i / n.toFloat()
        val p = geo.atS(s)
        // The part of today already lived (turned, last night and tomorrow are not).
        val done = minute >= 360f && if (geo.shift == 0f) s <= nowS else geo.minuteAtS(s).let { it in 0f..minute }
        val color = if (done) lerp(Color.White, LanternArt.Warm, 0.55f) else Color.White
        drawLine(Color(0xFF0C3A2D).copy(alpha = 0.10f * alpha), prev + Offset(0f, 1.4f * u), p + Offset(0f, 1.4f * u), 2.6f * u, cap = StrokeCap.Round)
        drawLine(color.copy(alpha = (if (done) 0.75f else 0.42f) * alpha), prev, p, (if (done) 1.7f else 1.3f) * u, cap = StrokeCap.Round)
        prev = p
    }
    // The hours, written on the arc (sitting on the line, so the threads below never cross them); a label makes
    // room for the bulb as now passes it.
    // Where the sun is (it stays still while the arc turns): the labels make room for it.
    val sunX = geo.at(touch?.draggedMinute(minute, t) ?: minute).x
    // Turned, the hours go on round the clock: every three hours across what the arc shows, any day.
    val hours: List<Pair<Int, Int>> = if (geo.shift == 0f) ArcHours.mapIndexed { i, m -> i to m } else {
        val from = kotlin.math.floor((geo.minuteAtS(0f) - 90f) / 180f).toInt() * 180
        val to = geo.minuteAtS(1f) + 90f
        generateSequence(from) { it + 180 }.takeWhile { it <= to }.map { turnedHourLabel(it) to it }.toList()
    }
    hours.forEach { (i, m) ->
        val l = labels.getOrNull(i) ?: return@forEach
        val half = l.size.width / 2f
        val trueX = geo.at(m.toFloat()).x
        if (trueX < -half || trueX > size.width + half) return@forEach
        // Unturned, the end hours stay on the screen; turned, they slide off it as the day goes round.
        val x = if (geo.shift == 0f) trueX.coerceIn(half + 4f * u, size.width - half - 4f * u) else trueX
        val y = geo.yAtX(x)
        val near = if (minute >= 360f) smooth(5f * u, 20f * u, abs(sunX - x)) else 1f
        drawText(l, color = Color.White.copy(alpha = 0.8f * alpha * (0.2f + 0.8f * near)), topLeft = Offset(x - half, y - l.size.height - 2.5f * u))
    }

    // Lanterns.
    val xs = hangXs(geo, blocks)
    var skipSpot: LanternSpot? = null
    blocks.forEachIndexed { i, b ->
        val x = xs[b.id] ?: return@forEachIndexed
        val pivot = Offset(x, geo.yAtX(x))
        val phase = LanternDay.phase(b, minute, blocks)
        val (fw, fh) = dims(b, u)
        val w = fw * HANG_K
        val hb = fh * HANG_K
        val tassel = if (b.kind == LanternKind.FOCUS) 30f * u * HANG_K else 6f * u
        // Thread: short and lowering as the block comes near; never into the bubble.
        val want = 8f * u + 26f * u * LanternDay.drop(b, minute)
        val dx = abs(x - bubbleC.x)
        val bubbleTop = if (dx < bubbleR) bubbleC.y - sqrt(bubbleR * bubbleR - dx * dx) else Float.MAX_VALUE
        val len = min(want, max(4f * u, bubbleTop - 6f * u - hb - tassel - pivot.y))
        val hangTop = Offset(x, pivot.y + len)
        touch?.hits?.anchors?.put(b.id, pivot to len)

        // Resting in the sky at its depth, out to the side so the middle of the arc stays clear.
        val depth = doneOrder.indexOf(b.id).coerceIn(0, 2)
        val dk = DEPTHS[depth]
        val side = if (x < size.width / 2f) -1f else 1f
        val restX = (if (abs(x - size.width / 2f) < 0.28f * size.width) size.width / 2f + side * 0.28f * size.width else x) +
            tilt * (3 - depth) * 6f * u + (doneOrder.indexOf(b.id) - depth).coerceAtLeast(0) * side * 16f * u
        val restTop = Offset(restX, maxOf(geo.yAtX(restX) - dk.lift * u - fh * dk.scale, 96f * u))
        // Round 12 / 13: its time came and went undone (never started, or skipped): grey and unlit on its string.
        val greyNow = (b.id in skipped && phase != LanternPhase.LATER && phase != LanternPhase.NEXT) ||
            (b.id in notDone && (phase == LanternPhase.DONE || phase == LanternPhase.NOW))
        // Round 14: pulled down (to do it late), a grey lantern hangs from the finger like any other, below. Round 15
        // (your note: it snapped back at once): let go too early, it goes back up its string with the same bounce.
        val reviving = greyNow && b.kind == LanternKind.FOCUS && (
            touch?.pulled == b.id || (touch?.launched == b.id && t - touch.launchAt < 2.9f) ||
                (touch?.pullBack == b.id && t - touch.pullBackAt < 4f)
            )
        val sRel = if (phase == LanternPhase.DONE && !reviving) releasedAt[b.id]?.let { (t - it).coerceAtMost(1000f) } ?: 1000f else -1f

        if (b.id == skip) {
            // Pulled down to start: the glide begins where the finger let it go, string and all.
            val held = if (touch?.launched == b.id && t - touch.launchAt < 3f) touch.launchOff else Offset.Zero
            skipSpot = LanternSpot(Offset(pivot.x + held.x, pivot.y + maxOf(len + held.y, 6f * u)), HANG_K, pivot.y)
            return@forEachIndexed
        }
        // Round 10: tapped, it swings; tilt the phone and they all lean.
        val tapS = touch?.tappedAt?.get(b.id)?.let { t - it } ?: 99f
        val tapSwing = if (tapS in 0f..6f) 11f * kotlin.math.exp(-tapS / 1.4f) * sin(tapS * 5f) else 0f
        // Tilt: the phone's lower side pulls the lanterns that way, like real ones (a positive angle swings left).
        val swing = (1.6f * sin(t * 1.9f + i * 1.7f) + 0.8f * sin(t * 0.43f + i)) * calm + tapSwing - tilt * 14f
        // How fast it swings (degrees a second): the string bows a little behind it, like a real one.
        val swingV = (1.6f * 1.9f * cos(t * 1.9f + i * 1.7f) + 0.8f * 0.43f * cos(t * 0.43f + i)) * calm

        // Round 12 (your notes): a block whose time came and went undone (skipped, or never started) never lights or
        // rises: it stays on its string until midnight, grey and unlit, the shape of the lantern it would have been.
        if (greyNow && !reviving) {
            val greyTop = hangTop
            touch?.hits?.let { hs ->
                val r = Rect(x - w / 2f, greyTop.y, x + w / 2f, greyTop.y + hb + tassel * 0.5f)
                hs.hanging += b.id to r
                hs.spots[b.id] = r
                // Round 15: a skipped one whose time has passed looks the same, so it can be pulled down too.
                if (b.kind == LanternKind.FOCUS) hs.grey += b.id
            }
            val gb = b.copy(tone = NotDoneGrey)
            rotate(swing * 0.6f, pivot = pivot) {
                drawLine(Color.White.copy(alpha = (0.32f + 0.12f * night) * alpha), pivot, greyTop - Offset(0f, 1.5f * u), 0.7f * u)
                drawCircle(LanternArt.Lacquer.copy(alpha = 0.5f * alpha), 1.3f * u, pivot)
                drawContext.canvas.saveLayer(Rect(0f, 0f, size.width, size.height), androidx.compose.ui.graphics.Paint().apply { this.alpha = (0.84f - 0.14f * night) * alpha })
                translate(greyTop.x, greyTop.y) {
                    scale(HANG_K, pivot = Offset.Zero) {
                        when (b.kind) {
                            LanternKind.FOCUS -> paperLantern(gb, fw, fh, LanternDay.sessions(b), 0f, 0f, 0f, 0f, 1f, t, u, night, marks[b.id], null, swing * 0.6f)
                            LanternKind.NAP -> lotusLantern(gb, fw, 0f, t, u, 1f)
                            LanternKind.SLEEP -> moonLantern(gb, fw, 0f, t, u, 1f, night)
                        }
                    }
                }
                drawContext.canvas.restore()
            }
            return@forEachIndexed
        }
        if (b.id in skipped) {
            val flown = touch?.flownAt?.get(b.id)?.let { t - it } ?: 99f
            if (flown < 0.55f) {
                // It carries on up from where the finger let it go, fast at first and slowing, fading as it goes.
                val from = touch?.flownFrom?.get(b.id) ?: 0f
                val k = smooth(0f, 0.55f, flown)
                val out = 1f - (1f - k) * (1f - k)
                val up = from + (230f * u) * out
                val fade = (1f - smooth(0f, 140f * u, from) * 0.7f) * (1f - smooth(0.05f, 0.55f, flown))
                val side = (touch?.flownX?.get(b.id) ?: 0f) * (1f - 0.4f * out)
                translate(side + sin(flown * 6f) * 4f * u, -up) {
                    scale(HANG_K * (1f - 0.25f * out), pivot = hangTop) {
                        translate(hangTop.x, hangTop.y) { paperLantern(b, fw, fh, LanternDay.sessions(b), 0f, 0.3f * fade, 0f, 0f, fade * alpha, t, u, night, marks[b.id], null, 0f) }
                    }
                }
            }
            rotate(swing * 0.6f, pivot = pivot) {
                val gc = Offset(x, pivot.y + len + 16f * u)
                drawLine(Color.White.copy(alpha = (0.5f + 0.2f * night) * alpha), pivot, gc - Offset(0f, 17f * u), 0.8f * u)
                drawCircle(LanternArt.Lacquer.copy(alpha = 0.6f * alpha), 1.3f * u, pivot)
                ghostLantern(gc, u, alpha * smooth(0.3f, 0.7f, flown))
                touch?.hits?.ghosts?.add(b.id to Rect(gc.x - 14f * u, gc.y - 20f * u, gc.x + 14f * u, gc.y + 20f * u))
            }
            return@forEachIndexed
        }

        if (phase == LanternPhase.DONE && sRel >= 0.9f && !reviving) {
            // Risen: resting in the sky at its depth (near, middle or far), drifting a little.
            val k = smooth(0.9f, RISE_S, sRel)
            val a = 1f - k
            val ctrl = Offset(x + 18f * u, (hangTop.y + restTop.y) / 2f)
            var pos = Offset(
                a * a * hangTop.x + 2 * a * k * ctrl.x + k * k * restTop.x,
                a * a * hangTop.y + 2 * a * k * ctrl.y + k * k * restTop.y + sin(t * 1.1f + i) * 2.5f * u * dk.scale * calm,
            )
            var sc = HANG_K + (dk.scale - HANG_K) * k
            // Tapped (round 10, step 14): it floats forward, big and close, then drifts back.
            val fk = if (touch?.forward == b.id) forwardK(t - touch.forwardAt) else 0f
            if (fk > 0f) {
                pos = Offset(pos.x + (size.width / 2f - pos.x) * fk, pos.y + (ForwardY * size.height - pos.y) * fk)
                sc += (1.1f - sc) * fk
            }
            val restGlow = (0.5f + 0.25f * night) * (dk.glow + (1f - dk.glow) * fk)
            val glowLevel = restGlow + (1.1f - restGlow) * (1f - smooth(1.2f, RISE_S, sRel))
            touch?.hits?.let { hs ->
                val r = Rect(pos.x - fw * sc / 2f, pos.y, pos.x + fw * sc / 2f, pos.y + fh * sc * 1.2f)
                hs.risen += b.id to r
                hs.spots[b.id] = r
            }
            val fade = dk.alpha + (1f - dk.alpha) * maxOf(fk, 1f - k)
            if (fade < 0.99f) drawContext.canvas.saveLayer(
                androidx.compose.ui.geometry.Rect(0f, 0f, size.width, size.height),
                androidx.compose.ui.graphics.Paint().apply { this.alpha = fade },
            )
            if (k < 0.9f) for (e in 0 until 5) {
                val age = ((sRel * 1.6f + e / 5f) % 1f)
                drawCircle(LanternArt.Ember.copy(alpha = 0.6f * (1f - age) * (1f - k) * alpha), (1.2f - age * 0.6f) * u, Offset(pos.x + sin(e * 2.3f + sRel * 3f) * 3f * u, pos.y + fh * sc * (1.1f + age * 0.8f)))
            }
            translate(pos.x, pos.y) {
                rotate(swing * 0.4f, pivot = Offset.Zero) {
                    scale(sc, pivot = Offset.Zero) {
                        if (b.kind == LanternKind.FOCUS) {
                            paperLantern(b, fw, fh, LanternDay.sessions(b), 0f, glowLevel * alpha, smooth(0.5f, 2.4f, sRel), 0f, 0f, t, u, night, marks[b.id], null, 0f)
                        } else {
                            paperLantern(b, 28f * u, 34f * u, 1, 0f, glowLevel * alpha, 1f, 0f, 0f, t, u, night, null, null, 0f)
                        }
                    }
                }
            }
            if (fade < 0.99f) drawContext.canvas.restore()
            return@forEachIndexed
        }

        // Hanging (later, next, now, or untying in its first moment after the block ended).
        val litS = litAt[b.id]?.let { t - it } ?: 99f
        val isNow = phase == LanternPhase.NOW || phase == LanternPhase.DONE
        val level = when {
            reviving -> 0f
            sRel >= 0f -> 1f
            isNow -> smooth(0f, 0.6f, litS)
            phase == LanternPhase.NEXT -> 0.10f + 0.12f * night
            else -> 0.03f * night
        }
        val angle = swing * (if (reviving) 0.6f else 1f) + if (sRel >= 0f) 3f * sin(sRel * 9f) * (1f - sRel / 0.9f) else 0f
        // Round 12: pulled any way, the string leans to the finger and stretches (it stays tied to the arc); let go
        // early and it goes back up with a little bounce, swinging like a real one. Swiped up, it lifts and fades.
        val launchS = if (touch?.launched == b.id) t - touch.launchAt else 99f
        val backS = if (touch?.pullBack == b.id) t - touch.pullBackAt else 99f
        val off = when {
            touch?.pulled == b.id -> touch.pullAt
            launchS < 2.5f -> touch!!.launchOff
            launchS < 2.9f -> touch!!.launchOff * (1f - smooth(2.5f, 2.9f, launchS))
            else -> Offset.Zero
        }
        val lift = if (touch?.lifted == b.id) touch.lift else 0f
        val liftA = 1f - smooth(0f, 140f * u, lift) * 0.7f
        val drawnAngle: Float
        val top: Offset
        var stretch = 0f
        if (off != Offset.Zero) {
            val v = Offset(off.x, maxOf(len + off.y, 6f * u))
            drawnAngle = -atan2(v.x, v.y) * 180f / PI.toFloat()
            val l = v.getDistance()
            stretch = l - len
            top = Offset(x, pivot.y + l)
        } else if (backS < 4f) {
            val from = touch!!.pullBackOff
            val v0 = Offset(from.x, maxOf(len + from.y, 6f * u))
            val a0 = -atan2(v0.x, v0.y) * 180f / PI.toFloat()
            stretch = (v0.getDistance() - len) * exp(-backS / 0.09f) * cos(backS * 16f)
            drawnAngle = angle + a0 * exp(-backS / 1.1f) * cos(backS * 4.6f)
            top = Offset(x, pivot.y + maxOf(len + stretch, 4f * u))
        } else {
            drawnAngle = if (lift > 0f) 0f else angle
            top = Offset(hangTop.x, hangTop.y - lift)
        }
        // Stretched far enough to start, the string lights up warm (and stays lit while it waits to glide down).
        val readyK = when {
            touch?.pulled == b.id && touch.ready -> smooth(0f, 0.25f, t - touch.readyAt)
            launchS < 2.5f -> 1f
            launchS < 2.9f -> 1f - smooth(2.5f, 2.9f, launchS)
            else -> 0f
        }
        val nearly = if (touch?.pulled == b.id && b.kind == LanternKind.FOCUS) 0.15f * smooth(0.6f * PULL_READY * u, PULL_READY * u, stretch) else 0f
        // A grey one going back up its string eases from solid back to the grey's soft paper and thin thread.
        val greyK = if (reviving && touch?.pulled != b.id && launchS >= 2.9f) smooth(0.2f, 1.4f, backS) else 0f
        val paperA = 1f - greyK * (0.16f + 0.14f * night)
        touch?.hits?.let { hs ->
            // Where the lantern really is: swung by the breeze and the tilt, so a finger finds it wherever it hangs.
            // The string below the arc counts too, so it can be pulled by the string or the lantern.
            val rad = drawnAngle * (PI.toFloat() / 180f)
            val dx = top.x - pivot.x
            val dy = top.y + hb / 2f - pivot.y
            val cx = pivot.x + dx * cos(rad) - dy * sin(rad)
            val cy = pivot.y + dx * sin(rad) + dy * cos(rad)
            val body = Rect(cx - w / 2f, cy - hb / 2f, cx + w / 2f, cy + hb / 2f + tassel * 0.5f)
            hs.hanging += b.id to Rect(minOf(body.left, x - w / 2f), minOf(body.top, pivot.y + 8f * u), maxOf(body.right, x + w / 2f), body.bottom)
            hs.spots[b.id] = body
            // Round 15 (your note: it couldn't be caught while it swung back): a grey one going back up its string is
            // still grey, so a finger can catch it mid-swing and pull it again.
            if (greyNow && b.kind == LanternKind.FOCUS) hs.grey += b.id
        }
        rotate(drawnAngle, pivot = pivot) {
            val end = top - Offset(0f, 1.5f * u)
            // Round 14 (your note: "too straight to be a string"): it bows. Slack, its middle sags the way gravity
            // pulls (most when pulled to the side and not yet tight); it lags a little behind its swing; and a breath
            // of breeze. Stretched tight to start, it goes straight.
            val sl = (end.y - pivot.y).coerceAtLeast(1f)
            val taut = if (touch?.pulled == b.id || launchS < 2.9f) smooth(0f, 0.75f * PULL_READY * u, stretch) else 0.35f
            val rad0 = drawnAngle * (PI.toFloat() / 180f)
            var bow = sin(rad0) * sl * 0.14f * (1f - 0.6f * taut) - swingV * 0.010f * sl + 0.7f * u * sin(t * 1.3f + i * 2.1f) * calm
            // Round 14 (your note: too straight to be a string): even pulled tight it keeps a little belly, sagging the
            // way it leans (a real cord never goes ruler-straight under a hand), and it trembles a hair while held.
            if (taut > 0.01f) {
                val side = if (rad0 < -0.02f) -1f else 1f
                bow += side * sl * 0.035f * taut + 0.5f * u * sin(t * 9f + i) * taut * calm
            }
            if (stretch < 0f) bow += -stretch * 0.45f
            val ctrl = Offset(pivot.x + 2f * bow, (pivot.y + end.y) / 2f)
            val string = Path().apply { moveTo(pivot.x, pivot.y); quadraticTo(ctrl.x, ctrl.y, end.x, end.y) }
            fun along(q: Float) = Offset(
                (1 - q) * (1 - q) * pivot.x + 2 * (1 - q) * q * ctrl.x + q * q * end.x,
                (1 - q) * (1 - q) * pivot.y + 2 * (1 - q) * q * ctrl.y + q * q * end.y,
            )
            if (readyK > 0.01f) {
                drawPath(string, LanternArt.Warm.copy(alpha = 0.35f * readyK * alpha), style = Stroke(5f * u, cap = StrokeCap.Round))
                drawPath(string, lerp(Color.White, LanternArt.WarmCore, readyK).copy(alpha = (0.6f + 0.4f * readyK) * alpha), style = Stroke((0.8f + 1.1f * readyK) * u, cap = StrokeCap.Round))
                for (k in 0 until 3) {
                    val q = (t * 0.9f + k / 3f) % 1f
                    drawCircle(Color(0xFFFFF4D2).copy(alpha = 0.9f * readyK * sin(q * PI.toFloat()) * alpha), 1.6f * u, along(q))
                }
                glow(pivot, 11f * u, LanternArt.WarmCore.copy(alpha = 0.6f * readyK * alpha))
            } else {
                drawPath(string, Color.White.copy(alpha = (0.5f + 0.2f * night - greyK * (0.18f + 0.08f * night)) * alpha * liftA), style = Stroke((0.8f - 0.3f * smooth(0f, 90f * u, stretch) - 0.1f * greyK) * u, cap = StrokeCap.Round))
            }
            drawCircle(LanternArt.Lacquer.copy(alpha = 0.6f * alpha), 1.3f * u, pivot)
            // The soft, round light of a lit lantern (radial, not a cone).
            if (isNow && level > 0.02f) {
                glow(Offset(x, hangTop.y + hb * 0.55f), 70f * u, LanternArt.Warm.copy(alpha = 0.20f * level * alpha))
                glow(Offset(x, hangTop.y + hb * 0.55f), 34f * u, LanternArt.WarmCore.copy(alpha = 0.16f * level * alpha))
            }
            translate(top.x, top.y) {
                scale(HANG_K, pivot = Offset.Zero) {
                    when (b.kind) {
                        LanternKind.FOCUS -> paperLantern(
                            if (reviving && readyK < 0.5f) b.copy(tone = NotDoneGrey) else b, fw, fh, LanternDay.sessions(b),
                            if (isNow && !reviving) LanternDay.lit(b, minute) else 0f, maxOf(min(level, 0.75f), 0.7f * readyK + nearly) * alpha,
                            smooth(0.5f, 2.4f, sRel), 0f, alpha * liftA * paperA, t, u, night, marks[b.id], null, angle,
                        )
                        LanternKind.NAP -> lotusLantern(b, fw, min(level, 0.8f), t, u, alpha * liftA)
                        LanternKind.SLEEP -> moonLantern(b, fw, min(level, 0.8f), t, u, alpha * liftA, night)
                    }
                }
            }
        }
        if (isNow && sRel < 0f) ignite(Offset(x, hangTop.y + hb / 2f), hb, litS, u * HANG_K)
    }

    // The bulb at now: a small round light on the arc. Round 10: drag it along the day; let go and it springs back.
    val shownMinute = touch?.draggedMinute(minute, t) ?: minute
    if (minute >= 360f) touch?.hits?.bulb = now
    if (shownMinute >= 360f || (geo.shift != 0f && minute >= 360f)) {
        val bulb = geo.at(shownMinute)
        val big = if (touch?.scrub != null) 1.35f else 1f
        val pulse = 0.85f + 0.15f * sin(t * 2.2f) * calm
        glow(bulb, 16f * u * big, LanternArt.Warm.copy(alpha = 0.55f * pulse * alpha))
        drawCircle(LanternArt.WarmCore.copy(alpha = alpha), 3.1f * u * big, bulb)
        drawCircle(Color.White.copy(alpha = 0.7f * alpha), 4.4f * u * big, bulb, style = androidx.compose.ui.graphics.drawscope.Stroke(0.8f * u))
    }
    return skipSpot
}

/**
 * Unanswered check-ins as red on the day: the stretch of the arc they cover in soft red, and a small red dot at its
 * end (where the question went unanswered). [missed] holds (from, to) minutes after midnight.
 */
internal fun DrawScope.missedOnArc(geo: ArcGeo, missed: List<Pair<Float, Float>>, alpha: Float) {
    if (alpha <= 0.005f) return
    val u = geo.u
    missed.forEach { (from, to) ->
        if (to < 360f) return@forEach
        var m = from.coerceAtLeast(360f)
        while (m < to) {
            val m2 = min(m + 3f, to)
            drawLine(MissedRed.copy(alpha = 0.85f * alpha), geo.at(m), geo.at(m2), 2.2f * u, cap = StrokeCap.Round)
            m = m2
        }
        val p = geo.at(to)
        glow(p, 9f * u, MissedRed.copy(alpha = 0.35f * alpha))
        drawCircle(MissedRed.copy(alpha = alpha), 2.8f * u, p)
    }
}

/**
 * The Saturn ring (B1–B2, round 3): the whole day as a tilted belt of small stones around the island. Now is always
 * at the front, where a small light sits; the day turns past it, so noon is at the back at midnight. The stones
 * drift slowly round; the day's blocks tint their stretch, an unanswered one red. Drawn in two passes: [front]
 * false behind the island (the plant covers it), true in front.
 */
internal class RingGeo(val c: Offset, val r: Float, val u: Float, val now: Float = 0f) {
    val rx = r * 1.45f
    val ry = r * 0.38f
    val tilt = -8f * PI.toFloat() / 180f
    private val ct = cos(tilt)
    private val st = sin(tilt)

    /** The angle of [minute] on the ring: now at the front (the bottom of the ellipse), the day running anticlockwise. */
    fun theta(minute: Float) = PI.toFloat() / 2f + (minute - now) / 1440f * 2f * PI.toFloat()
    fun at(minute: Float): Offset = point(theta(minute), 1f, 0f)
    /** A point at angle [a], [k] times the ring's size, lifted [z] (-1..1) off its plane. */
    fun point(a: Float, k: Float, z: Float): Offset {
        val x = rx * k * cos(a)
        val y = ry * k * sin(a) + z * 3f * (r / 89f)
        return Offset(c.x + x * ct - y * st, c.y + x * st + y * ct)
    }
    /** -1 at the back of the ring, 1 at the front. */
    fun depth(minute: Float) = sin(theta(minute))
}

/** One stone of the ring (fixed for the app's life; only its angle moves). */
private class Stone(
    val k: Float, val a0: Float, val z: Float, val r: Float, val big: Boolean, val mid: Boolean, val spin0: Float, val spin: Float,
    val tone: Float, val glint: Float, val sides: Int, val jag: FloatArray,
)

private val Stones: List<Stone> by lazy {
    val rnd = java.util.Random(17L)
    fun f() = rnd.nextFloat()
    List(650) {
        val k = 0.86f + f() * 0.24f
        val big = f() < 0.03f
        val mid = !big && f() < 0.22f
        Stone(
            k = k, a0 = f() * 2f * PI.toFloat(), z = (f() - 0.5f) * 2f,
            r = if (big) 1.4f + f() * 1.0f else if (mid) 0.85f + f() * 0.6f else 0.5f + f() * 0.55f,
            big = big, mid = mid, spin0 = f() * 2f * PI.toFloat(), spin = (f() - 0.5f) * 1.2f, tone = 0.75f + f() * 0.3f,
            glint = f() * 40f, sides = 5 + (f() * 3f).toInt(), jag = FloatArray(8) { 0.7f + f() * 0.45f },
        )
    }
}

/** Whether angle [a] falls inside minutes [from]..[to] of the day on [geo]. */
private fun inSpan(geo: RingGeo, a: Float, from: Float, to: Float): Boolean {
    val twoPi = 2f * PI.toFloat()
    val mid = geo.theta((from + to) / 2f)
    val d = (((a - mid) % twoPi) + twoPi) % twoPi
    val half = (to - from) / 2880f * twoPi
    return d < half || d > twoPi - half
}

internal fun DrawScope.saturnRing(
    geo: RingGeo, blocks: List<LanternBlock>, minute: Float, t: Float, alpha: Float, front: Boolean, labels: List<TextLayoutResult>,
    night: Float = 0f, missed: List<Pair<Float, Float>> = emptyList(),
) {
    if (alpha <= 0.005f) return
    val s = geo.r / 89f
    val twoPi = 2f * PI.toFloat()
    val calm = if (Motion.calm) 0f else 1f
    val light = lerp(Color(0xFFF6FAF4), Color(0xFFD6DEEC), night)
    val stoneBase = Color(light.red - 26f / 255f, light.green - 30f / 255f, light.blue - 44f / 255f)
    // A faint haze along the belt.
    withTransform({
        translate(geo.c.x, geo.c.y)
        rotate(geo.tilt * 180f / PI.toFloat(), pivot = Offset.Zero)
        scale(1f, geo.ry / geo.rx, pivot = Offset.Zero)
    }) {
        val rr = geo.rx * 0.975f
        drawArc(
            light.copy(alpha = (if (front) 0.05f else 0.03f) * (if (night > 0.5f) 1f else 1.5f) * alpha),
            if (front) 0f else 180f, 180f, false, Offset(-rr, -rr), Size(2 * rr, 2 * rr), style = Stroke(geo.rx * 0.25f),
        )
    }
    // The blocks (and unanswered ones in red) as soft bands under the stones.
    fun band(from: Float, to: Float, col: Color, a: Float) {
        var m = from
        while (m < to) {
            val m2 = min(m + 3f, to)
            val an = geo.theta((m + m2) / 2f)
            if ((sin(an) >= 0f) == front) drawLine(col.copy(alpha = a * alpha), geo.point(geo.theta(m), 0.98f, 0f), geo.point(geo.theta(m2), 0.98f, 0f), 9f * s, cap = StrokeCap.Round)
            m = m2
        }
    }
    blocks.forEach { b -> band(b.start.toFloat(), b.end.toFloat(), b.tone, if (front) 0.16f else 0.07f) }
    missed.forEach { (a, b) -> band(a, b, MissedRed, if (front) 0.28f else 0.12f) }
    // The stones.
    for (st in Stones) {
        val a = st.a0 + t * calm * 0.07f * st.k.pow(-1.5f)
        val depth = sin(a)
        if ((depth >= 0f) != front) continue
        val p = geo.point(a, st.k, st.z)
        val dk = (depth + 1f) / 2f
        val sz = st.r * s * (0.65f + 0.6f * dk)
        val tint = missed.firstOrNull { inSpan(geo, a, it.first, it.second) }?.let { MissedRed }
            ?: blocks.firstOrNull { inSpan(geo, a, it.start.toFloat(), it.end.toFloat()) }?.tone
        val base = tint ?: stoneBase
        val al = (0.4f + 0.6f * dk) * (if (tint != null) 1f else 0.95f - 0.15f * night) * alpha
        if (al < 0.02f) continue
        if (st.big) {
            val rot = st.spin0 + t * calm * st.spin
            val path = Path()
            for (i in 0 until st.sides) {
                val an = i.toFloat() / st.sides * twoPi + rot
                val rr = sz * st.jag[i]
                val q = Offset(p.x + cos(an) * rr, p.y + sin(an) * rr)
                if (i == 0) path.moveTo(q.x, q.y) else path.lineTo(q.x, q.y)
            }
            path.close()
            drawPath(path, Color(base.red * 0.32f, base.green * 0.34f, base.blue * 0.32f, al))
            clipPath(path) { drawCircle(Color(base.red * 0.82f, base.green * 0.82f, base.blue * 0.78f, al * 0.75f), sz * 0.75f, Offset(p.x - sz * 0.3f, p.y - sz * 0.35f)) }
        } else {
            drawRect(base.copy(alpha = al * st.tone), Offset(p.x - sz / 2f, p.y - sz / 2f), Size(sz, sz))
        }
        // Now and then a stone catches the light.
        if (front && st.r > 0.8f && calm > 0f) {
            val gl = max(0f, sin(t * 0.6f + st.glint)).pow(70f)
            if (gl > 0.02f) {
                val g = Color(1f, 1f, 0.94f, gl * 0.7f * alpha)
                drawRect(g, Offset(p.x - 0.4f * s, p.y - 2f * s), Size(0.8f * s, 4f * s))
                drawRect(g, Offset(p.x - 2f * s, p.y - 0.4f * s), Size(4f * s, 0.8f * s))
            }
        }
    }
    // The four hours; none right by the light (it already says now), none deep behind the plant.
    RingHours.forEachIndexed { i, hm ->
        val an = geo.theta((hm % 1440).toFloat())
        val d = sin(an)
        if ((d >= 0f) != front || d < -0.5f || d > 0.9f) return@forEachIndexed
        val l = labels.getOrNull(i) ?: return@forEachIndexed
        val p = geo.point(an, 1.1f, 0f)
        val x = p.x.coerceIn(18f * s + l.size.width / 2f, size.width - 18f * s - l.size.width / 2f)
        val y = p.y + (if (d > 0f) 15f else -6f) * s
        drawText(l, color = Color.White.copy(alpha = (0.35f + 0.45f * (d + 1f) / 2f) * alpha), topLeft = Offset(x - l.size.width / 2f, y - l.size.height * 0.8f))
    }
    // The light, fixed at the front: that is now.
    if (front) {
        val b = geo.point(PI.toFloat() / 2f, 0.98f, 0f)
        val pulse = 0.9f + 0.1f * sin(t * 2f) * calm
        glow(b, 24f * s, Color(0xFFFFD68C).copy(alpha = 0.5f * pulse * alpha))
        drawCircle(Color(0xFFFFF4D6).copy(alpha = alpha), 3.3f * s, b)
        drawCircle(Color.White.copy(alpha = 0.7f * alpha), 5f * s, b, style = Stroke(0.8f * s))
    }
}

/** A focus lantern drawn on its own (the one that glides down and hangs over the land during focus). */
internal fun DrawScope.focusLantern(
    b: LanternBlock, top: Offset, k: Float, lit: Float, glowLevel: Float, t: Float, u: Float, night: Float,
    mark: TextLayoutResult?, threadFrom: Float, litS: Float,
) {
    val (fw, fh) = dims(b, u)
    val hb = fh * k
    val calm = if (Motion.calm) 0f else 1f
    val swing = (1.4f * sin(t * 1.3f) + 0.6f * sin(t * 0.37f)) * calm
    val pivot = Offset(top.x, threadFrom)
    rotate(swing, pivot = pivot) {
        drawLine(Color.White.copy(alpha = 0.55f), pivot, top - Offset(0f, 1.5f * u), 0.9f * u)
        if (glowLevel > 0.02f) {
            glow(Offset(top.x, top.y + hb * 0.55f), 150f * u * k, LanternArt.Warm.copy(alpha = 0.16f * glowLevel))
            glow(Offset(top.x, top.y + hb * 0.55f), 60f * u * k, LanternArt.WarmCore.copy(alpha = 0.14f * glowLevel))
        }
        translate(top.x, top.y) {
            scale(k, pivot = Offset.Zero) {
                when (b.kind) {
                    LanternKind.FOCUS -> paperLantern(b, fw, fh, LanternDay.sessions(b), lit, min(glowLevel, 0.8f), 0f, 0f, 1f, t, u, night, mark, null, swing)
                    LanternKind.NAP -> lotusLantern(b, fw, min(glowLevel, 0.8f), t, u, 1f)
                    LanternKind.SLEEP -> moonLantern(b, fw, min(glowLevel, 0.8f), t, u, 1f, night)
                }
            }
        }
    }
    ignite(Offset(top.x, top.y + hb / 2f), hb, litS, u * k)
}

/**
 * How long ago (seconds) something happened, for the lighting and rising moments; far past when unknown, and
 * always in calm mode (tests hold time still, so a moment would never end).
 */
internal fun since(at: Float?, t: Float): Float = if (Motion.calm) 1000f else at?.let { (t - it).coerceAtMost(1000f) } ?: 1000f
