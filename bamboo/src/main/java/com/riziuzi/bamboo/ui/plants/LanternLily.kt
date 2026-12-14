package com.riziuzi.bamboo.ui.plants

import androidx.compose.animation.core.spring
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Lantern Lily: broad strap leaves fan out first, then tall stems rise and bow over like shepherd's crooks. Green
 * buds pop out along the bowed tips, swell, and one by one light up as warm glowing lanterns, each with a flash.
 * The lanterns hang and swing like little pendulums behind the stems' sway; grown, fireflies drift around them.
 */
object LanternLily : Species() {
    override val key = "lantern-lily"
    override val name = "Lantern Lily"
    override val drop = Color(0xFFFFB877)

    // angle from upright, length, width, unlock. Back to front.
    private val leafSpecs = listOf(
        floatArrayOf(-30f, 150f, 15f, 6f), floatArrayOf(32f, 146f, 15f, 10f),
        floatArrayOf(-58f, 122f, 17f, -1f), floatArrayOf(56f, 116f, 17f, -1f),
        floatArrayOf(-80f, 96f, 14f, 16f), floatArrayOf(82f, 92f, 14f, 20f),
    )
    // foot x, lean, height, bow side, unlock
    private val stemSpecs = listOf(floatArrayOf(-4f, -10f, 262f, -1f, 26f), floatArrayOf(6f, 12f, 236f, 1f, 34f), floatArrayOf(0f, -2f, 306f, 1f, 42f))
    private val budAt = floatArrayOf(0.74f, 0.86f, 0.97f)

    private val p = Parts()
    private val leaves = IntArray(leafSpecs.size) { i -> p.add(Grow(unlock = leafSpecs[i][3], from = 0.5f, span = 24f, pop = Pop.BRANCH, delayMs = if (i == 3) 140L else 0L, jiggle = 1.5f)) }
    private val stems = IntArray(stemSpecs.size) { i ->
        val u = stemSpecs[i][4]
        p.add(Grow(curve = { if (it < u) 0f else mix(0.15f, 1f, clamp01((it - u) / 16f)) }, pop = Pop.SMALL, smooth = spring(0.7f, 60f), jiggle = 0f))
    }
    private val buds = Array(stemSpecs.size) { s -> IntArray(budAt.size) { j -> p.add(Grow(unlock = stemSpecs[s][4] + 10f + j * 3f, from = 0.5f, span = 14f, pop = Pop.PUFF, jiggle = 2.2f)) } }
    private val lights = Array(stemSpecs.size) { s -> IntArray(budAt.size) { j -> p.add(Grow(unlock = 58f + (s * 3 + j) * 3.2f, from = 1f, span = 0.001f, pop = Pop.FADE, burst = true, jiggle = 0f)) } }
    private val flies = p.many(8) { Grow(unlock = 82f + it * 2f, from = 1f, span = 0.001f, pop = Pop.SMALL, jiggle = 0f) }
    override val parts get() = p.list

    private object K {
        val leafDark = Color(0xFF225E3B); val leaf = Color(0xFF2F8550); val leafLight = Color(0xFF7CCB8C)
        val stem = Color(0xFF3E7A47); val calyx = Color(0xFF2E6A3C)
        val bud = Color(0xFF7DBF5C); val budLight = Color(0xFFB8E68C)
        val shell = Color(0xFFFF8E4F); val shellLight = Color(0xFFFFC27A); val heart = Color(0xFFFFF1B0)
        val halo = Color(0xFFFFC56E)
        val soil = Color(0xFF3A3426); val soilTop = Color(0xFF55503A)
        val fly = Color(0xFFFFF4A6)
    }

    /** A bell lantern hanging from its top at the origin, 1 tall (down is +y), with a scalloped rim. */
    private val bell = Path().apply {
        moveTo(-0.1f, 0f)
        cubicTo(-0.52f, 0.08f, -0.6f, 0.66f, -0.42f, 0.92f)
        lineTo(-0.5f, 1.04f); lineTo(-0.26f, 0.98f); lineTo(-0.13f, 1.08f); lineTo(0f, 0.99f)
        lineTo(0.13f, 1.08f); lineTo(0.26f, 0.98f); lineTo(0.5f, 1.04f); lineTo(0.42f, 0.92f)
        cubicTo(0.6f, 0.66f, 0.52f, 0.08f, 0.1f, 0f)
        close()
    }
    private val budShape = Path().apply {
        moveTo(0f, 0f)
        cubicTo(-0.5f, 0.15f, -0.45f, 0.85f, 0f, 1f)
        cubicTo(0.45f, 0.85f, 0.5f, 0.15f, 0f, 0f)
        close()
    }

    override fun DrawScope.draw(g: Growth) {
        val t = g.t
        val shake = g.shake
        drawOval(Color.Black.copy(alpha = 0.18f), topLeft = Offset(-110f, -6f), size = Size(220f, 14f))
        drawOval(K.soil, topLeft = Offset(-56f, -11f), size = Size(112f, 20f))
        drawOval(K.soilTop, topLeft = Offset(-48f, -11f), size = Size(96f, 11f))

        // Strap leaves arching out.
        leafSpecs.forEachIndexed { i, s ->
            val v = g.v(leaves[i])
            if (v <= 0.01f) return@forEachIndexed
            val side = if (s[0] < 0f) -1f else 1f
            val sway = g.wind(0.2f + 0.05f * i) * 5f + shake * 14f + g.vel(leaves[i]).coerceIn(-5f, 5f) * 2f
            val len = s[1] * v
            val foot = Offset(side * 3f, -3f)
            val a0 = -90f + s[0] + sway * 0.4f
            val pts = ArrayList<Offset>()
            var pt = foot
            var a = a0
            for (k in 0..14) {
                pts += pt
                a += side * (2.6f + 0.25f * k) + sway * 0.06f
                pt += dirOf(a) * (len / 14f)
            }
            val ribbonPath = ribbon(pts) { _, u -> s[2] * v * 0.5f * sin((PI * mix(0.12f, 1f, u)).toFloat()).coerceAtLeast(0.05f) }
            drawPath(ribbonPath, Brush.linearGradient(listOf(K.leafDark, K.leaf, K.leafLight), start = foot, end = pts.last()))
            val rib = pts.map { it }
            drawPath(ribbon(rib) { _, u -> 0.9f * (1f - u) + 0.2f }, K.leafLight.copy(alpha = 0.5f))
            g.foliage(pts[10])
        }

        // Stems bowing over, with buds and lanterns hanging from the bowed part.
        stemSpecs.forEachIndexed { si, s ->
            val hv = g.v(stems[si])
            if (hv <= 0.01f) return@forEachIndexed
            val bow = s[3]
            val h = s[2]
            val sway = g.wind(0.1f + 0.1f * si) * 9f + shake * 30f
            val p0 = Offset(s[0], -4f)
            val p1 = Offset(s[0] + s[1] * 0.5f, -h * 0.62f)
            val p2 = Offset(s[0] + s[1] + bow * h * 0.34f + sway * 0.6f, -h * 1.04f)
            val p3 = Offset(s[0] + s[1] + bow * h * 0.44f + sway, -h * 0.8f)
            val reach = hv.coerceAtMost(1f)
            val pts = (0..20).map { cubic(p0, p1, p2, p3, it / 20f * reach) }
            drawPath(ribbon(pts) { _, u -> mix(3.2f, 1.4f, u) }, K.stem)
            budAt.forEachIndexed { j, at ->
                val bv = g.v(buds[si][j])
                if (bv <= 0.01f || reach < at) return@forEachIndexed
                val top = cubic(p0, p1, p2, p3, at)
                val swing = sin(t * 1.6f + j * 1.3f + si) * 5f + g.wind(0.6f + 0.1f * j) * 8f + shake * 22f + g.vel(buds[si][j]).coerceIn(-5f, 5f) * 4f
                val lit = g.v(lights[si][j])
                val size = mix(15f, 26f, lit) * bv
                // A little drooping stalk, then the bud or lantern hanging from it.
                val hang = top + rotate(Offset(0f, 7f * bv), swing)
                drawLine(K.stem, top, hang, strokeWidth = 1.6f)
                if (lit > 0.01f) {
                    val pulse = 0.85f + 0.15f * sin(t * 2.1f + si * 2f + j)
                    val glowC = hang + rotate(Offset(0f, size * 0.55f), swing)
                    val gr = size * 2.2f * lit * pulse
                    drawCircle(Brush.radialGradient(listOf(K.halo.copy(alpha = 0.5f * lit), K.halo.copy(alpha = 0.12f * lit), Color.Transparent), center = glowC, radius = gr), radius = gr, center = glowC)
                }
                withTransform({
                    translate(hang.x, hang.y)
                    rotate(swing, pivot = Offset.Zero)
                    scale(size, size, pivot = Offset.Zero)
                }) {
                    if (lit < 0.99f) drawPath(budShape, Brush.verticalGradient(listOf(K.budLight, K.bud), startY = 0f, endY = 1f), alpha = 1f - lit)
                    if (lit > 0.01f) {
                        drawPath(bell, Brush.radialGradient(listOf(K.heart, K.shellLight, K.shell), center = Offset(0f, 0.62f), radius = 0.75f), alpha = lit)
                        withTransform({ translate(-0.14f, 0.12f); scale(0.32f, 0.7f, pivot = Offset.Zero) }) { drawPath(bell, Color.White.copy(alpha = 0.25f * lit)) }
                    }
                    drawOval(K.calyx, topLeft = Offset(-0.2f, -0.06f), size = Size(0.4f, 0.16f))
                }
                if (lit > 0.01f) {
                    val c = hang + rotate(Offset(0f, size * 0.55f), swing)
                    g.foliage(c)
                    val age = g.burstAge(lights[si][j])
                    if (age in 0f..0.7f) {
                        val f = 1f - age / 0.7f
                        drawCircle(K.heart.copy(alpha = 0.6f * f), radius = size * (0.6f + age * 3f), center = c, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 3f * f))
                    }
                }
            }
        }

        // Fireflies wandering around the lanterns.
        flies.forEachIndexed { i, idx ->
            val v = g.v(idx)
            if (v <= 0.01f) return@forEachIndexed
            val x = cos(t * (0.4f + i * 0.05f) + i * 2.1f) * (70f + i * 9f)
            val y = -150f - i * 14f + sin(t * (0.7f + i * 0.08f) + i) * 40f
            val blink = (0.5f + 0.5f * sin(t * (2.6f + i * 0.3f) + i * 1.9f)).let { it * it }
            val c = Offset(x, y)
            drawCircle(Brush.radialGradient(listOf(K.fly.copy(alpha = 0.6f * blink * v), Color.Transparent), center = c, radius = 10f), radius = 10f, center = c)
            drawCircle(K.fly.copy(alpha = blink * v), radius = 1.8f, center = c)
        }
    }
}
