package com.riziuzi.bamboo.ui.plants

import androidx.compose.animation.core.tween
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import kotlin.math.PI
import kotlin.math.sin

/**
 * Moonpetal, a night succulent: a bouquet of fat, rounded paddle leaves that glow blue, with pink fern-like sprigs
 * between them, standing in a pool of soft light. Paddles pop up in pairs and ripen from mint to moonlit blue;
 * each one sways slowly on its own beat, so the plant seems to breathe. Grown, it wears a halo and lets tiny
 * motes of light drift up.
 */
object Moonpetal : Species() {
    override val key = "moonpetal"
    override val name = "Moonpetal"
    override val drop = Color(0xFFF2A9CC)

    // angle from upright, length, width, unlock, foot x. Back to front.
    private class Paddle(val angle: Float, val length: Float, val width: Float, val unlock: Float, val x: Float, val delayMs: Long = 0L)

    private val paddles = listOf(
        Paddle(2f, 178f, 62f, 44f, 0f),
        Paddle(-54f, 92f, 46f, 26f, -14f),
        Paddle(58f, 88f, 44f, 34f, 16f),
        Paddle(-32f, 120f, 54f, 10f, -10f),
        Paddle(36f, 108f, 50f, 18f, 12f),
        Paddle(20f, 134f, 58f, -1f, 6f, 160L),
        Paddle(-10f, 152f, 62f, -1f, -4f),
    )
    private val backCount = 3 // the sprigs grow between the back paddles and the front ones

    // angle, length, unlock
    private val sprigSpecs = listOf(floatArrayOf(-22f, 124f, 50f), floatArrayOf(27f, 112f, 56f), floatArrayOf(-46f, 92f, 62f), floatArrayOf(49f, 96f, 68f), floatArrayOf(8f, 140f, 74f))

    private val p = Parts()
    private val sizes = IntArray(paddles.size) { i -> p.add(Grow(unlock = paddles[i].unlock, from = 0.45f, span = 40f, pop = Pop.PUFF, burst = true, delayMs = paddles[i].delayMs, jiggle = 1.6f)) }
    private val ripe = IntArray(paddles.size) { i -> p.add(Grow.step(30f + i * 4f)) }
    private val sprigs = IntArray(sprigSpecs.size) { i -> p.add(Grow(unlock = sprigSpecs[i][2], from = 0.5f, span = 20f, pop = Pop.BRANCH, jiggle = 2f)) }
    private val aura = p.add(Grow(curve = { clamp01((it - 35f) / 50f) }, smooth = tween(1500), jiggle = 0f))
    private val motes = p.many(14) { Grow(unlock = 60f + it * 2.2f, from = 1f, span = 0.001f, pop = Pop.SMALL, jiggle = 0f) }
    override val parts get() = p.list

    private object K {
        val baseYoung = Color(0xFF2C6E78); val midYoung = Color(0xFF4FB5AE); val tipYoung = Color(0xFFBDF3E0)
        val base = Color(0xFF1A2370); val mid = Color(0xFF3B5FD8); val tip = Color(0xFFA9C1FF)
        val glow = Color(0xFF6F86FF)
        val sprig = Color(0xFFE38DB8); val sprigLight = Color(0xFFFFD0E6)
        val pool = Color(0xFFF2B6E6)
        val mote = Color(0xFFDCE6FF)
        val soil = Color(0xFF2A2440)
    }

    /** A paddle leaf standing on its foot at the origin, 1 tall (up is -y) and 1 wide. */
    private val paddle = Path().apply {
        moveTo(-0.08f, 0f)
        cubicTo(-0.3f, -0.22f, -0.56f, -0.56f, -0.44f, -0.84f)
        cubicTo(-0.33f, -1.04f, 0.33f, -1.04f, 0.44f, -0.84f)
        cubicTo(0.56f, -0.56f, 0.3f, -0.22f, 0.08f, 0f)
        close()
    }

    /** Speckles inside a paddle, for a grainy, velvety surface. */
    private val grain: List<Offset> = run {
        val r = java.util.Random(77)
        List(60) {
            val y = -0.08f - r.nextFloat() * 0.86f
            val half = 0.36f * sin((PI * (-y)).toFloat()).coerceAtLeast(0.15f)
            Offset((r.nextFloat() * 2f - 1f) * half, y)
        }
    }

    override fun DrawScope.draw(g: Growth) {
        val t = g.t
        val shake = g.shake
        val a = g.v(aura)

        // The halo behind, breathing.
        if (a > 0.01f) {
            val pulse = 0.9f + 0.1f * sin(t * 1.3f)
            val c = Offset(0f, -110f)
            val r = 200f * a * pulse
            drawCircle(Brush.radialGradient(listOf(K.glow.copy(alpha = 0.32f * a), Color(0xFF3A2E9E).copy(alpha = 0.14f * a), Color.Transparent), center = c, radius = r), radius = r, center = c)
        }
        // The pool of light it stands in.
        withTransform({ scale(1f, 0.2f, pivot = Offset.Zero) }) {
            val r = 150f
            drawCircle(Brush.radialGradient(listOf(K.pool.copy(alpha = 0.35f + 0.4f * a), K.pool.copy(alpha = 0.12f), Color.Transparent), center = Offset.Zero, radius = r), radius = r, center = Offset.Zero)
        }
        drawOval(K.soil, topLeft = Offset(-46f, -8f), size = Size(92f, 15f))

        paddles.forEachIndexed { i, s ->
            if (i == backCount) sprigsLayer(g)
            val v = g.v(sizes[i])
            if (v <= 0.01f) return@forEachIndexed
            val ripeness = g.v(ripe[i])
            // Each paddle sways on its own slow beat.
            val sway = sin(t * 0.9f + i * 0.8f) * 3f + g.wind(0.2f * i) * 2.5f + shake * 9f * (s.length / 150f)
            val vel = g.vel(sizes[i]).coerceIn(-5f, 5f)
            val len = s.length * v * (1f + 0.06f * vel)
            val wid = s.width * v * (1f - 0.04f * vel)
            val foot = Offset(s.x, 2f)
            withTransform({
                translate(foot.x, foot.y)
                rotate(s.angle + sway, pivot = Offset.Zero)
                scale(wid, len, pivot = Offset.Zero)
            }) {
                withTransform({ scale(1.07f, 1.04f, pivot = Offset.Zero) }) { drawPath(paddle, K.glow.copy(alpha = 0.22f * (0.3f + ripeness))) }
                drawPath(
                    paddle,
                    Brush.verticalGradient(
                        0f to lerpC(K.tipYoung, K.tip, ripeness), 0.45f to lerpC(K.midYoung, K.mid, ripeness), 1f to lerpC(K.baseYoung, K.base, ripeness),
                        startY = -1f, endY = 0f,
                    ),
                )
                withTransform({ translate(-0.11f, -0.04f); scale(0.5f, 0.86f, pivot = Offset.Zero) }) { drawPath(paddle, Color.White.copy(alpha = 0.13f)) }
                for ((k, gp) in grain.withIndex()) {
                    drawOval(
                        (if (k % 3 == 0) Color(0xFF0E1446) else Color.White).copy(alpha = if (k % 3 == 0) 0.18f else 0.12f),
                        topLeft = gp - Offset(0.012f, 0.004f), size = Size(0.024f, 0.008f),
                    )
                }
            }
            val tipPt = foot + rotate(Offset(0f, -len * 0.8f), s.angle + sway)
            g.foliage(tipPt)
            seedBurst(g, sizes[i], tipPt, 24f * v, K.mote)
        }

        // Motes of light drifting up.
        motes.forEachIndexed { i, idx ->
            val v = g.v(idx)
            if (v <= 0.01f) return@forEachIndexed
            val speed = 0.07f + (i % 5) * 0.018f
            val cyc = (t * speed + i * 0.137f) % 1f
            val x = ((i * 53) % 220 - 110).toFloat() + sin(t * 0.8f + i) * 12f
            val y = -20f - cyc * 300f
            val alpha = sin(cyc * PI.toFloat()) * v
            val r = 1.6f + (i % 3) * 0.7f
            drawCircle(Brush.radialGradient(listOf(K.mote.copy(alpha = 0.6f * alpha), Color.Transparent), center = Offset(x, y), radius = r * 4f), radius = r * 4f, center = Offset(x, y))
            drawCircle(K.mote.copy(alpha = alpha), radius = r, center = Offset(x, y))
        }
    }

    /** The pink sprigs: a curved stem lined with little paired leaflets. */
    private fun DrawScope.sprigsLayer(g: Growth) {
        val t = g.t
        sprigSpecs.forEachIndexed { i, s ->
            val v = g.v(sprigs[i])
            if (v <= 0.01f) return@forEachIndexed
            val sway = sin(t * 1.1f + i * 1.7f) * 4f + g.wind(0.3f + 0.1f * i) * 4f + g.shake * 12f
            val ang = -90f + s[0] + sway
            val len = s[1] * v
            val foot = Offset(s[0] * 0.15f, 0f)
            val tip = foot + dirOf(ang) * len
            val ctl = foot + dirOf(ang - 10f * (if (s[0] < 0) -1f else 1f)) * (len * 0.55f)
            val pts = (0..12).map { quad(foot, ctl, tip, it / 12f) }
            drawPath(ribbon(pts) { _, u -> mix(2.2f, 0.7f, u) }, K.sprig)
            val pairs = 8
            for (k in 1..pairs) {
                val u = k / (pairs + 0.6f)
                val pt = quad(foot, ctl, tip, u)
                val d = (quad(foot, ctl, tip, minOf(1f, u + 0.03f)) - pt)
                val da = Math.toDegrees(kotlin.math.atan2(d.y, d.x).toDouble()).toFloat()
                val ll = mix(17f, 8f, u) * v
                val flutter = sin(t * 3f + k + i) * 4f
                for (side in listOf(-1f, 1f)) {
                    withTransform({
                        translate(pt.x, pt.y)
                        rotate(da + side * 52f + flutter, pivot = Offset.Zero)
                        scale(ll, ll * 0.9f, pivot = Offset.Zero)
                    }) { drawPath(LEAF, Brush.linearGradient(listOf(K.sprig, K.sprigLight), start = Offset(0f, 0f), end = Offset(1f, 0f))) }
                }
            }
            withTransform({
                translate(tip.x, tip.y)
                rotate(ang, pivot = Offset.Zero)
                scale(12f * v, 10f * v, pivot = Offset.Zero)
            }) { drawPath(LEAF, K.sprigLight) }
            g.foliage(tip)
        }
    }
}
