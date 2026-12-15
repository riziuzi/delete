package com.riziuzi.bamboo.ui.home

import androidx.compose.ui.geometry.Offset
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
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** The hours written on the arc (6 am to midnight) and on the ring (four of them). */
internal val ArcHours = listOf(360, 540, 720, 900, 1080, 1260, 1440)
internal val RingHours = listOf(360, 720, 1080, 1440)

/** Lanterns on the home arc are this share of the Lantern sky's (round 3) size. */
private const val HANG_K = 0.58f
private const val REST_K = 0.46f
private const val RISE_S = 6f

/** Where a lantern is drawn this frame (its top centre) and how big: for the focus lantern's glide down. */
internal class LanternSpot(val top: Offset, val k: Float)

/**
 * The day as a gentle arc across the sky (final home, A1–A10): 6 am at the left, midnight at the right. Lanterns hang
 * under it at their start time (lowering as they come near), light softly when their block starts, and when it ends
 * they untie and rise to rest just above the arc. The hours are written on the arc; a bulb marks now.
 */
internal class ArcGeo(val w: Float, val h: Float) {
    val u = w / 400f
    val p0 = Offset(-0.02f * w, 0.31f * h)
    val p1 = Offset(0.5f * w, 0.13f * h)
    val p2 = Offset(1.02f * w, 0.31f * h)

    fun s(minute: Float): Float = 0.04f + (minute.coerceIn(360f, 1440f) - 360f) / 1080f * 0.92f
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
): LanternSpot? {
    if (alpha <= 0.005f) return null
    val u = geo.u
    val calm = if (Motion.calm) 0f else 1f
    val now = geo.at(minute)

    // The line: the part of the day already lived is warmer.
    val n = 140
    var prev = geo.atS(0f)
    val nowS = geo.s(minute)
    for (i in 1..n) {
        val s = i / n.toFloat()
        val p = geo.atS(s)
        val done = s <= nowS && minute >= 360f
        val color = if (done) lerp(Color.White, LanternArt.Warm, 0.55f) else Color.White
        drawLine(Color(0xFF0C3A2D).copy(alpha = 0.10f * alpha), prev + Offset(0f, 1.4f * u), p + Offset(0f, 1.4f * u), 2.6f * u, cap = StrokeCap.Round)
        drawLine(color.copy(alpha = (if (done) 0.75f else 0.42f) * alpha), prev, p, (if (done) 1.7f else 1.3f) * u, cap = StrokeCap.Round)
        prev = p
    }
    // The hours, written on the arc (sitting on the line, so the threads below never cross them); a label makes
    // room for the bulb as now passes it.
    ArcHours.forEachIndexed { i, m ->
        val l = labels.getOrNull(i) ?: return@forEachIndexed
        val half = l.size.width / 2f
        val x = geo.at(m.toFloat()).x.coerceIn(half + 4f * u, size.width - half - 4f * u)
        val y = geo.yAtX(x)
        val near = if (minute >= 360f) smooth(5f * u, 20f * u, abs(now.x - x)) else 1f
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

        // Resting above the arc, clear of the hour written on it.
        val restTop = Offset(x, pivot.y - 17f * u - fh * 1.18f * REST_K)
        val sRel = if (phase == LanternPhase.DONE) releasedAt[b.id]?.let { (t - it).coerceAtMost(1000f) } ?: 1000f else -1f

        if (b.id == skip) {
            skipSpot = LanternSpot(hangTop, HANG_K)
            return@forEachIndexed
        }
        val swing = (1.6f * sin(t * 1.9f + i * 1.7f) + 0.8f * sin(t * 0.43f + i)) * calm

        if (phase == LanternPhase.DONE && sRel >= 0.9f) {
            // Risen: resting above the arc at its hour, a small sky lantern.
            val k = smooth(0.9f, RISE_S, sRel)
            val a = 1f - k
            val ctrl = Offset(x + 18f * u, (hangTop.y + restTop.y) / 2f)
            val pos = Offset(
                a * a * hangTop.x + 2 * a * k * ctrl.x + k * k * restTop.x,
                a * a * hangTop.y + 2 * a * k * ctrl.y + k * k * restTop.y + sin(t * 0.8f + i) * 1.2f * u * calm,
            )
            val sc = HANG_K + (REST_K - HANG_K) * k
            val restGlow = 0.5f + 0.25f * night
            val glowLevel = restGlow + (1.1f - restGlow) * (1f - smooth(1.2f, RISE_S, sRel))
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
            return@forEachIndexed
        }

        // Hanging (later, next, now, or untying in its first moment after the block ended).
        val litS = litAt[b.id]?.let { t - it } ?: 99f
        val isNow = phase == LanternPhase.NOW || phase == LanternPhase.DONE
        val level = when {
            sRel >= 0f -> 1f
            isNow -> smooth(0f, 0.6f, litS)
            phase == LanternPhase.NEXT -> 0.10f + 0.12f * night
            else -> 0.03f * night
        }
        val angle = swing + if (sRel >= 0f) 3f * sin(sRel * 9f) * (1f - sRel / 0.9f) else 0f
        rotate(angle, pivot = pivot) {
            drawLine(Color.White.copy(alpha = (0.5f + 0.2f * night) * alpha), pivot, hangTop - Offset(0f, 1.5f * u), 0.8f * u)
            drawCircle(LanternArt.Lacquer.copy(alpha = 0.6f * alpha), 1.3f * u, pivot)
            // The soft, round light of a lit lantern (radial, not a cone).
            if (isNow && level > 0.02f) {
                glow(Offset(x, hangTop.y + hb * 0.55f), 70f * u, LanternArt.Warm.copy(alpha = 0.20f * level * alpha))
                glow(Offset(x, hangTop.y + hb * 0.55f), 34f * u, LanternArt.WarmCore.copy(alpha = 0.16f * level * alpha))
            }
            translate(hangTop.x, hangTop.y) {
                scale(HANG_K, pivot = Offset.Zero) {
                    when (b.kind) {
                        LanternKind.FOCUS -> paperLantern(
                            b, fw, fh, LanternDay.sessions(b), if (isNow) LanternDay.lit(b, minute) else 0f, min(level, 0.75f) * alpha,
                            smooth(0.5f, 2.4f, sRel), 0f, alpha, t, u, night, marks[b.id], null, angle,
                        )
                        LanternKind.NAP -> lotusLantern(b, fw, min(level, 0.8f), t, u, alpha)
                        LanternKind.SLEEP -> moonLantern(b, fw, min(level, 0.8f), t, u, alpha, night)
                    }
                }
            }
        }
        if (isNow && sRel < 0f) ignite(Offset(x, hangTop.y + hb / 2f), hb, litS, u * HANG_K)
    }

    // The bulb at now: a small round light on the arc.
    if (minute >= 360f) {
        val pulse = 0.85f + 0.15f * sin(t * 2.2f) * calm
        glow(now, 16f * u, LanternArt.Warm.copy(alpha = 0.55f * pulse * alpha))
        drawCircle(LanternArt.WarmCore.copy(alpha = alpha), 3.1f * u, now)
        drawCircle(Color.White.copy(alpha = 0.7f * alpha), 4.4f * u, now, style = androidx.compose.ui.graphics.drawscope.Stroke(0.8f * u))
    }
    return skipSpot
}

/**
 * The Saturn ring (B1–B2): the whole day as a tilted ring around the island. 6 am at the left, noon at the back,
 * 6 pm at the right, midnight at the front. Drawn in two passes: [front] false behind the island, true in front.
 */
internal class RingGeo(val c: Offset, val r: Float, val u: Float) {
    val rx = r * 1.45f
    val ry = r * 0.38f
    private val tilt = -8f * PI.toFloat() / 180f

    fun theta(minute: Float) = PI.toFloat() + (minute - 360f) / 1440f * 2f * PI.toFloat()
    fun at(minute: Float): Offset {
        val th = theta(minute)
        val x = rx * cos(th)
        val y = ry * sin(th)
        return Offset(c.x + x * cos(tilt) - y * sin(tilt), c.y + x * sin(tilt) + y * cos(tilt))
    }
    /** -1 at the back of the ring, 1 at the front. */
    fun depth(minute: Float) = sin(theta(minute))
}

internal fun DrawScope.saturnRing(
    geo: RingGeo, blocks: List<LanternBlock>, minute: Float, t: Float, alpha: Float, front: Boolean, labels: List<TextLayoutResult>,
) {
    if (alpha <= 0.005f) return
    val u = geo.u
    val calm = if (Motion.calm) 0f else 1f
    val nowM = ((minute % 1440f) + 1440f) % 1440f
    fun inHalf(m: Float) = (geo.depth(m) >= 0f) == front
    // Base ring, sampled every 4 minutes.
    var m = 0f
    while (m < 1440f) {
        val m2 = m + 4f
        val mid = m + 2f
        if (inHalf(mid)) {
            val d = (geo.depth(mid) + 1f) / 2f
            drawLine(Color.White.copy(alpha = (0.22f + 0.36f * d) * alpha), geo.at(m), geo.at(m2), (1.0f + 1.3f * d) * u, cap = StrokeCap.Round)
        }
        m = m2
    }
    // The day's blocks as coloured segments: done ones warm and bright, the one under way glowing.
    blocks.forEach { b ->
        val done = nowM >= b.end || minute >= b.end
        val isNow = !done && minute >= b.start
        var a = b.start.toFloat()
        while (a < b.end) {
            val a2 = min(a + 4f, b.end.toFloat())
            val mid = ((a + a2) / 2f) % 1440f
            if (inHalf(mid)) {
                val d = (geo.depth(mid) + 1f) / 2f
                val tone = if (done) lerp(b.tone, LanternArt.Warm, 0.35f) else b.tone
                val ta = if (done || isNow) 0.95f else 0.55f
                drawLine(tone.copy(alpha = ta * (0.6f + 0.4f * d) * alpha), geo.at(a % 1440f), geo.at(a2 % 1440f), (2.6f + 2.2f * d) * u, cap = StrokeCap.Round)
            }
            a = a2
        }
        if (isNow && inHalf(nowM)) glow(geo.at(nowM), 26f * u, LanternArt.Warm.copy(alpha = 0.25f * alpha))
    }
    // Hours.
    RingHours.forEachIndexed { i, hm ->
        val mm = (hm % 1440).toFloat()
        if (!inHalf(mm + 0.01f)) return@forEachIndexed
        // The far side runs behind the plant: a label there would sit on it.
        if (geo.depth(mm) < -0.6f) return@forEachIndexed
        val l = labels.getOrNull(i) ?: return@forEachIndexed
        val p = geo.at(mm)
        val out = (p - geo.c).let { v -> val len = v.getDistance().coerceAtLeast(1f); Offset(v.x / len, v.y / len) }
        val c = p + Offset(out.x * (l.size.width / 2f + 7f * u), out.y * (l.size.height / 2f + 5f * u))
        drawText(l, color = Color.White.copy(alpha = 0.78f * alpha), topLeft = Offset(c.x - l.size.width / 2f, c.y - l.size.height / 2f))
    }
    // The bulb at now.
    if (inHalf(nowM)) {
        val p = geo.at(nowM)
        val d = (geo.depth(nowM) + 1f) / 2f
        val pulse = 0.85f + 0.15f * sin(t * 2.2f) * calm
        glow(p, 16f * u, LanternArt.Warm.copy(alpha = 0.55f * pulse * alpha))
        drawCircle(LanternArt.WarmCore.copy(alpha = alpha), (2.4f + 1.2f * d) * u, p)
        drawCircle(Color.White.copy(alpha = 0.7f * alpha), (3.6f + 1.4f * d) * u, p, style = androidx.compose.ui.graphics.drawscope.Stroke(0.8f * u))
    }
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

/** The same red on the Saturn ring, in its back or front half. */
internal fun DrawScope.missedOnRing(geo: RingGeo, missed: List<Pair<Float, Float>>, alpha: Float, front: Boolean) {
    if (alpha <= 0.005f) return
    val u = geo.u
    fun inHalf(m: Float) = (geo.depth(m) >= 0f) == front
    missed.forEach { (from, to) ->
        var m = from
        while (m < to) {
            val m2 = min(m + 3f, to)
            val mid = (m + m2) / 2f
            if (inHalf(mid)) {
                val d = (geo.depth(mid) + 1f) / 2f
                drawLine(MissedRed.copy(alpha = 0.9f * (0.6f + 0.4f * d) * alpha), geo.at(m), geo.at(m2), (3.0f + 2.4f * d) * u, cap = StrokeCap.Round)
            }
            m = m2
        }
        if (inHalf(to)) {
            glow(geo.at(to), 10f * u, MissedRed.copy(alpha = 0.35f * alpha))
            drawCircle(MissedRed.copy(alpha = alpha), 3f * u, geo.at(to))
        }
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
