package com.riziuzi.bamboo.ui.plants

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/** A canopy tree's colours: young (the [young]* set) and grown (the [grown]* set) foliage, bark, grass, sparkles. */
class CanopyPalette(
    val youngRim: Color, val youngTop: Color, val youngMid: Color, val youngEdge: Color, val youngCore: Color,
    val grownRim: Color, val grownTop: Color, val grownMid: Color, val grownEdge: Color, val grownCore: Color, val grownCoreLight: Color,
    val under: Color, val spark: Color,
    val trunk: Color, val trunkRim: Color, val trunkLight: Color, val band: Color, val bandEnd: Color,
    val leaf: Color, val leafVein: Color,
    val grassDull: Color, val grassBright: Color, val grassBackDull: Color, val grassBackBright: Color,
    val drop: Color,
) {
    companion object {
        /** Emerald: fresh mint when young, deep green with lime light when grown, fireflies. */
        val EMERALD = CanopyPalette(
            youngRim = Color(0xFF4F7F5A), youngTop = Color(0xFFB4E2A6), youngMid = Color(0xFF86C383), youngEdge = Color(0xFF5E9A66), youngCore = Color(0xFFC6EBB8),
            grownRim = Color(0xFF14462A), grownTop = Color(0xFF6AD35F), grownMid = Color(0xFF2C9A47), grownEdge = Color(0xFF1B6E37), grownCore = Color(0xFF4CC255), grownCoreLight = Color(0xFFA6EA74),
            under = Color(0xFF16301C), spark = Color(0xFFFFF4B8),
            trunk = Color(0xFF4A3024), trunkRim = Color(0xFF8A5A36), trunkLight = Color(0xFF6B4A36), band = Color(0xFF9C7A5C), bandEnd = Color(0xFFC79A55),
            leaf = Color(0xFFCDEFB6), leafVein = Color(0xFF9CCB86),
            grassDull = Color(0xFF4F8A55), grassBright = Color(0xFF63D36A), grassBackDull = Color(0xFF3B6B42), grassBackBright = Color(0xFF3FAE55),
            drop = Color(0xFF5DBE5A),
        )

        /** Blossom: the first tree's dusty pink to hot magenta (kept for the cherry-blossom species). */
        val BLOSSOM = CanopyPalette(
            youngRim = Color(0xFF8E3F69), youngTop = Color(0xFFDC9CBA), youngMid = Color(0xFFC06A92), youngEdge = Color(0xFFA24D79), youngCore = Color(0xFFE4AAC6),
            grownRim = Color(0xFF6E0A45), grownTop = Color(0xFFF0207E), grownMid = Color(0xFFD5006A), grownEdge = Color(0xFF9E0058), grownCore = Color(0xFFFF1478), grownCoreLight = Color(0xFFFF4D98),
            under = Color(0xFF3A1236), spark = Color(0xFFFFE6F2),
            trunk = Color(0xFF3B1F3D), trunkRim = Color(0xFF8A4A2A), trunkLight = Color(0xFF5A3358), band = Color(0xFFC09092), bandEnd = Color(0xFFD6973F),
            leaf = Color(0xFFF1E6F2), leafVein = Color(0xFFCBB4CF),
            grassDull = Color(0xFF3D7F86), grassBright = Color(0xFF2FE0D6), grassBackDull = Color(0xFF2E6469), grassBackBright = Color(0xFF1FA7A8),
            drop = Color(0xFFF0207E),
        )
    }
}

/**
 * A sprout that grows into a fluffy canopy tree: a curved trunk, branches fixed at points on it, foliage puffs fixed
 * on the branch tips. Puffs pop out with a seed burst, overshoot, wobble and settle, and turn from young to grown
 * colour one by one.
 */
class CanopyTree(override val key: String, override val name: String, private val c: CanopyPalette) : Species() {
    private class BranchSpec(val at: Float, val angle: Float, val length: Float, val width: Float, val bend: Float, val unlock: Float)
    private class PuffSpec(val branch: Int, val dx: Float, val dy: Float, val radius: Float, val unlock: Float, val grownAt: Float, val lobes: Int, val seed: Int)

    private val branchSpecs = listOf(
        BranchSpec(0.70f, 58f, 92f, 9f, -0.22f, 11f),
        BranchSpec(0.84f, -52f, 74f, 8f, 0.22f, 17f),
        BranchSpec(0.97f, 8f, 46f, 7f, 0f, 26f),
        BranchSpec(0.66f, -62f, 50f, 5.5f, 0.25f, 36f),
    )
    private val puffSpecs = listOf(
        PuffSpec(2, 0f, -30f, 78f, 28f, 47f, 15, 101),
        PuffSpec(-1, 4f, -20f, 56f, 34f, 49f, 12, 505),
        PuffSpec(3, -8f, -6f, 36f, 38f, 51f, 10, 606),
        PuffSpec(1, -6f, -14f, 60f, 19f, 45f, 12, 202),
        PuffSpec(0, 14f, -12f, 66f, 13f, 43f, 13, 303),
    )
    private val sparkSpecs = listOf(
        floatArrayOf(3f, -0.2f, -0.1f, 5.5f), floatArrayOf(3f, 0.25f, 0.3f, 3f), floatArrayOf(0f, -0.3f, -0.4f, 3.5f),
        floatArrayOf(0f, 0.2f, 0.1f, 4f), floatArrayOf(4f, 0.25f, 0.35f, 6f), floatArrayOf(4f, -0.3f, -0.1f, 3.5f),
        floatArrayOf(1f, 0.1f, -0.2f, 4f), floatArrayOf(4f, 0.4f, -0.3f, 3f), floatArrayOf(0f, 0.45f, -0.2f, 2.5f),
        floatArrayOf(3f, -0.45f, 0.35f, 2.5f), floatArrayOf(1f, -0.3f, 0.3f, 3f), floatArrayOf(2f, 0f, -0.2f, 2.5f),
    )
    private val bandsAt = floatArrayOf(0.07f, 0.30f, 0.36f, 0.62f, 0.70f)
    private val blades = grassBlades(11, 14, 37f)

    private val p = Parts()
    private val trunkH = p.add(Grow(curve = ::trunkHeight, smooth = androidx.compose.animation.core.spring(0.62f, 70f), jiggle = 0f))
    private val thick = p.add(Grow(curve = { mix(0.18f, 1f, clamp01(it / 70f)) }, smooth = androidx.compose.animation.core.spring(0.8f, 70f), jiggle = 0f))
    private val leaves = p.many(2) { Grow(until = 21f, from = 1f, pop = Pop.SMALL, delayMs = 120L * it, jiggle = 3f) }
    private val grassParts = p.many(blades.size) { Grow(from = 1f, pop = Pop.SMALL, delayMs = 30L * it, jiggle = 0f) }
    private val bright = p.add(Grow(curve = { clamp01((it - 20f) / 35f) }, smooth = androidx.compose.animation.core.tween(500), jiggle = 0f))
    private val branches = p.many(branchSpecs.size) { Grow(unlock = branchSpecs[it].unlock, from = 0.55f, span = 30f, pop = Pop.BRANCH, jiggle = 0.6f) }
    private val puffs = p.many(puffSpecs.size) { Grow(unlock = puffSpecs[it].unlock, from = 0.42f, span = 32f, pop = Pop.PUFF, burst = true, jiggle = 1.4f + 0.25f * it) }
    private val grown = p.many(puffSpecs.size) { Grow.step(puffSpecs[it].grownAt) }
    private val sparks = p.many(sparkSpecs.size) { Grow(unlock = 56f + it * 2.5f, from = 1f, span = 0.001f, pop = Pop.SMALL, jiggle = 0f) }
    private val bands = p.many(bandsAt.size) { Grow.step(60f + it * 7f, Pop.STEP) }
    override val parts get() = p.list
    override val drop get() = c.drop

    private val bodies = puffSpecs.map { fluffy(it.lobes * 2 + 4, 0.1f, it.seed, clusters = 5, lumps = 0.1f) }
    private val cores = puffSpecs.map { fluffy(it.lobes * 2, 0.11f, it.seed + 7, radius = 0.6f, cx = -0.12f, cy = -0.14f, clusters = 4, lumps = 0.12f) }
    private val shades = puffSpecs.map { fluffy(16, 0.12f, it.seed + 11, radius = 0.46f, cx = 0.32f, cy = 0.4f, clusters = 3, lumps = 0.12f) }
    private val lights = puffSpecs.map { fluffy(12, 0.12f, it.seed + 13, radius = 0.3f, cx = -0.4f, cy = -0.44f, clusters = 3, lumps = 0.12f) }
    private val under = fluffy(20, 0.12f, 404, squash = 0.55f, clusters = 4)

    private fun trunkHeight(p: Float) = when {
        p < 8f -> 0.12f
        p < 60f -> mix(0.12f, 0.8f, (p - 8f) / 52f)
        else -> mix(0.8f, 1f, clamp01((p - 60f) / 40f))
    }

    /** The trunk as a cubic curve that bends with the wind. */
    private class Trunk(height: Float, val thick: Float, sway: Float) {
        private val k = height / 250f
        private val p0 = Offset(0f, 0f)
        private val p1 = Offset(-8f * k + sway * 0.12f, -0.35f * height)
        private val p2 = Offset(10f * k + sway * 0.45f, -0.7f * height)
        private val p3 = Offset(2f * k + sway, -height)
        fun at(u: Float) = cubic(p0, p1, p2, p3, u)
        fun dir(u: Float): Offset {
            val v = 1 - u
            val d = (p1 - p0) * (3 * v * v) + (p2 - p1) * (6 * v * u) + (p3 - p2) * (3 * u * u)
            return d / d.getDistance().coerceAtLeast(1e-3f)
        }
        fun halfWidth(u: Float) = ((mix(30f, 11f, u.pow(0.8f)) + 14f * (1f - u).pow(8)) * thick) / 2f
        fun outline(scale: Float = 1f, extra: Float = 0f, shift: Float = 0f): Path {
            val n = 20
            val pts = (0..n).map { i ->
                val u = i / n.toFloat()
                val d = dir(u)
                at(u) + Offset(-d.y, d.x) * (halfWidth(u) * shift)
            }
            return ribbon(pts) { i, _ -> halfWidth(i / n.toFloat()) * scale + extra }
        }
    }

    override fun DrawScope.draw(g: Growth) {
        val t = g.t
        val hT = g.v(trunkH).coerceAtLeast(0.02f)
        val size = 0.4f + 0.6f * hT
        val shake = g.shake
        val w = g.wind()
        val trunk = Trunk(250f * hT, g.v(thick).coerceAtLeast(0.05f), (w * 3.5f + shake * 16f) * hT)
        val canopy = (g.v(puffs[0]) + g.v(puffs[1]) + g.v(puffs[3]) + g.v(puffs[4])) / 4f

        val shadowW = 70f + 170f * canopy.coerceIn(0f, 1.2f)
        drawOval(Color.Black.copy(alpha = 0.16f), topLeft = Offset(-shadowW / 2f, -6f), size = Size(shadowW, 14f))

        drawPath(trunk.outline(extra = 1.4f * trunk.thick), c.trunkRim)
        drawPath(trunk.outline(), c.trunk)
        drawPath(trunk.outline(scale = 0.28f, shift = -0.42f), c.trunkLight.copy(alpha = 0.7f))
        bandsAt.forEachIndexed { i, u ->
            val a = g.v(bands[i])
            if (a <= 0.01f) return@forEachIndexed
            val ctr = trunk.at(u)
            val d = trunk.dir(u)
            val nrm = Offset(-d.y, d.x)
            val hw = trunk.halfWidth(u)
            val tilt = d * (if (i % 2 == 0) 1.5f else -1.5f)
            val r = ctr + nrm * hw - tilt
            drawLine(c.band.copy(alpha = a), ctr - nrm * hw + tilt, r, strokeWidth = 3.4f, cap = StrokeCap.Butt)
            drawLine(c.bandEnd.copy(alpha = a), r - nrm * 3f, r, strokeWidth = 3.4f, cap = StrokeCap.Butt)
        }

        // Branches, each a tapered arc riding on the trunk.
        class Arc(val base: Offset, val ctrl: Offset, val tip: Offset)
        val arcs = branchSpecs.mapIndexed { i, s ->
            val gb = g.v(branches[i]).coerceAtLeast(0f)
            val sway = (g.wind(0.15f) * 1.5f + shake * 5f) * (if (s.angle > 0) 1f else -0.6f)
            val base = trunk.at(s.at)
            val d = rotate(trunk.dir(s.at), s.angle + sway)
            val len = s.length * gb * size
            val tip = base + d * len
            Arc(base, (base + tip) / 2f + Offset(-d.y, d.x) * (s.bend * len), tip)
        }
        branchSpecs.forEachIndexed { i, s ->
            val gb = g.v(branches[i])
            if (gb <= 0.01f) return@forEachIndexed
            val a = arcs[i]
            val pts = (0..10).map { quad(a.base, a.ctrl, a.tip, it / 10f) }
            drawPath(ribbon(pts) { _, u -> s.width * g.v(thick) * mix(1f, 0.32f, u) / 2f * min(1f, 0.5f + gb) }, c.trunk)
        }

        // Sprout leaves at the trunk top, until the crown takes over.
        val top = trunk.at(1f)
        leaves.forEachIndexed { i, idx ->
            val s = g.v(idx)
            if (s <= 0.01f) return@forEachIndexed
            val jig = g.vel(idx).coerceIn(-6f, 6f) * 5f
            val rot = (if (i == 0) -150f else -28f) + jig * (if (i == 0) -1f else 1f) + w * 4f
            val len = (if (i == 0) 17f else 19f) * s
            withTransform({
                translate(top.x, top.y + 1f)
                rotate(rot, pivot = Offset.Zero)
                scale(len, len, pivot = Offset.Zero)
            }) {
                drawPath(LEAF, c.leaf)
                drawLine(c.leafVein, Offset(0.06f, 0f), Offset(0.8f, 0f), strokeWidth = 0.05f)
            }
        }

        if (canopy > 0.02f) {
            val ctr = top + Offset(4f, -10f)
            withTransform({
                translate(ctr.x, ctr.y)
                scale(48f * canopy * size, 48f * canopy * size, pivot = Offset.Zero)
            }) { drawPath(under, c.under) }
        }

        // Puffs, back to front, each on its branch tip.
        val lagW = g.wind(0.4f) - w
        val centers = Array(puffSpecs.size) { Offset.Zero }
        puffSpecs.forEachIndexed { i, s ->
            val ps = g.v(puffs[i])
            val anchor = if (s.branch < 0) top else arcs[s.branch].tip
            val ctr = anchor + Offset(s.dx, s.dy) * (ps.coerceAtLeast(0f) * size) + Offset(lagW * 2.4f + shake * 3f, 0f)
            centers[i] = ctr
            if (ps <= 0.01f) return@forEachIndexed
            g.foliage(ctr)
            val vel = g.vel(puffs[i]).coerceIn(-5f, 5f)
            val r = s.radius * size
            val heat = g.v(grown[i])
            withTransform({
                translate(ctr.x, ctr.y)
                scale(r * ps * (1f - 0.05f * vel), r * ps * (1f + 0.07f * vel), pivot = Offset.Zero)
            }) {
                val rim = lerpC(c.youngRim, c.grownRim, heat)
                translate(0.05f, 0.1f) { drawPath(bodies[i], rim) }
                drawPath(
                    bodies[i],
                    Brush.radialGradient(
                        0f to lerpC(c.youngTop, c.grownTop, heat), 0.45f to lerpC(c.youngMid, c.grownMid, heat), 1f to lerpC(c.youngEdge, c.grownEdge, heat),
                        center = Offset(-0.35f, -0.4f), radius = 1.55f,
                    ),
                )
                drawPath(bodies[i], Brush.linearGradient(0.35f to Color.Transparent, 1f to rim.copy(alpha = 0.6f), start = Offset(-0.5f, -0.6f), end = Offset(0.6f, 0.9f)))
                drawPath(shades[i], rim.copy(alpha = 0.4f))
                drawPath(
                    cores[i],
                    Brush.radialGradient(
                        0f to lerpC(c.youngCore, c.grownCoreLight, heat), 1f to lerpC(c.youngMid, c.grownCore, heat),
                        center = Offset(-0.3f, -0.36f), radius = 0.85f,
                    ),
                )
                drawPath(lights[i], Color.White.copy(alpha = 0.16f))
            }
            seedBurst(g, puffs[i], ctr, r * ps, c.spark)
        }

        sparkSpecs.forEachIndexed { i, sp ->
            val pi = sp[0].toInt()
            val pop = g.v(sparks[i])
            val ps = g.v(puffs[pi])
            if (pop <= 0.01f || ps <= 0.05f) return@forEachIndexed
            val r = puffSpecs[pi].radius * size * ps
            val ctr = centers[pi] + Offset(sp[1] * r, sp[2] * r)
            val tw = 0.6f + 0.4f * sin(t * (2f + i * 0.37f) + i)
            val rad = sp[3] * pop * (0.85f + 0.15f * tw)
            drawCircle(Brush.radialGradient(listOf(c.spark.copy(alpha = 0.55f * tw), Color.Transparent), center = ctr, radius = rad * 3f), radius = rad * 3f, center = ctr)
            drawCircle(c.spark.copy(alpha = 0.9f * max(0.5f, tw)), radius = rad, center = ctr)
        }

        val gb = g.v(bright)
        grass(blades, { g.v(grassParts[it]) * (0.75f + 0.25f * gb) }, lerpC(c.grassDull, c.grassBright, gb), lerpC(c.grassBackDull, c.grassBackBright, gb), t)
    }
}
