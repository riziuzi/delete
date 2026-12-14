package com.riziuzi.bamboo.ui.plants

import androidx.compose.animation.core.spring
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin

/**
 * Fiddlehead Fern: fronds rise as tight green spirals and unroll, with a little whip at the end, into long arching
 * fronds lined with leaflets. Each frond rises in turn from a mossy mound; young fronds are bright lime and darken
 * to forest green. In the wind the fronds bend most at their tips.
 */
object FiddleheadFern : Species() {
    override val key = "fiddlehead-fern"
    override val name = "Fiddlehead Fern"
    override val drop = Color(0xFF6CC25A)

    // angle from upright, length, unlock. Back to front.
    private val fronds = listOf(
        floatArrayOf(-4f, 215f, -1f),
        floatArrayOf(-20f, 172f, 38f),
        floatArrayOf(20f, 168f, 48f),
        floatArrayOf(-40f, 182f, 6f),
        floatArrayOf(36f, 186f, 12f),
        floatArrayOf(-64f, 150f, 20f),
        floatArrayOf(62f, 156f, 28f),
    )
    private val babies = listOf(floatArrayOf(-30f, 60f), floatArrayOf(26f, 70f), floatArrayOf(4f, 82f))
    private const val SEG = 26

    private val p = Parts()
    private val rise = IntArray(fronds.size) { i -> p.add(Grow(unlock = fronds[i][2], from = 0.35f, span = 26f, pop = Pop.SMALL, jiggle = 1.6f)) }
    private val unfurl = IntArray(fronds.size) { i ->
        val u = fronds[i][2]
        p.add(Grow(curve = { if (it < u + 3f) 0f else smooth01((it - u - 3f) / 24f) }, smooth = spring(0.5f, 28f), jiggle = 0f))
    }
    private val ripe = IntArray(fronds.size) { i -> p.add(Grow.step(fronds[i][2] + 26f)) }
    private val babyParts = IntArray(babies.size) { i -> p.add(Grow(unlock = babies[i][1], from = 1f, span = 0.001f, pop = Pop.SMALL, burst = true, jiggle = 2f)) }
    private val dew = p.many(9) { Grow(unlock = 70f + it * 3f, from = 1f, span = 0.001f, pop = Pop.SMALL, jiggle = 0f) }
    override val parts get() = p.list

    private object K {
        val young = Color(0xFFA6E35C); val youngDark = Color(0xFF79BF3E)
        val leaf = Color(0xFF3E9F4B); val leafDark = Color(0xFF2A7A3A); val leafLight = Color(0xFF7FCB62)
        val stem = Color(0xFF4F7A33); val coil = Color(0xFF9ACB4E); val fuzz = Color(0xFF9C7A45)
        val moss = Color(0xFF2F5E33); val mossTop = Color(0xFF4C8A43); val mossDot = Color(0xFF6FB257)
        val dew = Color(0xFFF2FFF0)
    }

    private class Frond(val pts: List<Offset>, val ang: FloatArray, val curl: FloatArray)

    /** The frond's spine: a gentle arch that rolls into a spiral past the unrolled share [open]. */
    private fun spine(foot: Offset, angle: Float, length: Float, open: Float, sway: Float): Frond {
        val side = if (angle >= 0f) 1f else -1f
        val segLen = length / SEG
        val pts = ArrayList<Offset>(SEG + 1)
        val ang = FloatArray(SEG + 1)
        val curl = FloatArray(SEG + 1)
        var a = (-90f + angle) * (PI / 180f).toFloat()
        var pt = foot
        pts += pt
        for (i in 0 until SEG) {
            val s = i / SEG.toFloat()
            val w = smooth01((s - open + 0.08f) / 0.16f)
            curl[i] = w
            val arch = side * 0.032f * (0.35f + 1.4f * s)
            val coil = side * (0.22f + 1.15f * s) * w
            a += arch + coil + sway * 0.012f * s
            ang[i] = a
            pt += Offset(kotlin.math.cos(a), sin(a)) * segLen
            pts += pt
        }
        ang[SEG] = a
        curl[SEG] = curl[SEG - 1]
        return Frond(pts, ang, curl)
    }

    override fun DrawScope.draw(g: Growth) {
        val t = g.t
        drawOval(Color.Black.copy(alpha = 0.16f), topLeft = Offset(-120f, -6f), size = Size(240f, 14f))
        drawOval(K.moss, topLeft = Offset(-62f, -14f), size = Size(124f, 26f))
        drawOval(K.mossTop, topLeft = Offset(-54f, -14f), size = Size(104f, 14f))
        val r = java.util.Random(5)
        repeat(18) { drawCircle(K.mossDot.copy(alpha = 0.6f), radius = 1.5f + r.nextFloat() * 2f, center = Offset(-50f + r.nextFloat() * 100f, -10f + r.nextFloat() * 10f)) }

        fronds.forEachIndexed { i, f ->
            val rv = g.v(rise[i])
            if (rv <= 0.01f) return@forEachIndexed
            val open = g.v(unfurl[i])
            val ripeness = g.v(ripe[i])
            val sway = g.wind(0.15f * i) * 7f + g.shake * 30f
            val fr = spine(Offset(f[0] * 0.25f, -4f), f[0], f[1] * rv, open, sway)
            val leaf = lerpC(K.young, K.leaf, ripeness)
            val leafDark = lerpC(K.youngDark, K.leafDark, ripeness)

            // Leaflets on the unrolled part, longest in the middle of the frond.
            for (k in 2 until SEG) {
                val s = k / SEG.toFloat()
                val unrolled = 1f - fr.curl[k]
                if (unrolled <= 0.02f) continue
                val ll = 0.24f * f[1] * rv * sin((PI * (s * 0.95f + 0.04f)).toFloat()).pow(0.7f) * unrolled
                if (ll < 1.5f) continue
                val pt = fr.pts[k]
                val deg = Math.toDegrees(fr.ang[k].toDouble()).toFloat()
                val flutter = sin(t * 3.2f + k * 0.5f + i) * 3f
                val tilt = 64f - 24f * s
                blade(LANCE, pt, deg - tilt + flutter, ll, ll * 0.3f, color = leafDark)
                blade(LANCE, pt, deg + tilt + flutter, ll, ll * 0.3f, color = leaf)
            }
            // The spine, and the still-rolled coil with its brown fuzz.
            drawPath(ribbon(fr.pts) { idx, s -> mix(3.4f, 1.1f, s) + 2.4f * fr.curl[minOf(idx, SEG)] }, lerpC(K.coil, K.stem, ripeness))
            for (k in 0..SEG) {
                val c = fr.curl[minOf(k, SEG)]
                if (c > 0.5f && k % 2 == 0) drawCircle(K.fuzz.copy(alpha = 0.55f * c), radius = 1.3f, center = fr.pts[k] + Offset(1.5f, -1.5f))
            }
            if (open < 0.6f) drawCircle(K.coil, radius = 4f * rv * (1f - open), center = fr.pts[SEG])
            g.foliage(fr.pts[SEG * 2 / 3])
        }

        // Baby fiddleheads popping up at the foot.
        babies.forEachIndexed { i, b ->
            val v = g.v(babyParts[i])
            if (v <= 0.01f) return@forEachIndexed
            val fr = spine(Offset(b[0], -6f), b[0] * 0.4f, 46f * v, 0f, g.wind() * 3f + g.shake * 10f)
            drawPath(ribbon(fr.pts) { _, s -> mix(2.6f, 3.6f, s) }, K.coil)
            for (k in 0..SEG step 3) drawCircle(K.fuzz.copy(alpha = 0.5f), radius = 1.1f, center = fr.pts[k] + Offset(1.2f, -1.2f))
            seedBurst(g, babyParts[i], fr.pts[SEG], 12f, K.dew)
        }

        // Dew on the frond tips.
        dew.forEachIndexed { i, idx ->
            val v = g.v(idx)
            if (v <= 0.01f) return@forEachIndexed
            val f = fronds[(i + 1) % fronds.size]
            val fr = spine(Offset(f[0] * 0.25f, -4f), f[0], f[1] * g.v(rise[(i + 1) % fronds.size]), g.v(unfurl[(i + 1) % fronds.size]), g.wind(0.15f * ((i + 1) % fronds.size)) * 7f + g.shake * 30f)
            val c = fr.pts[(10 + i * 5) % SEG]
            val tw = 0.55f + 0.45f * sin(t * (2f + i * 0.4f) + i)
            drawCircle(Brush.radialGradient(listOf(K.dew.copy(alpha = 0.55f * tw), Color.Transparent), center = c, radius = 7f * v), radius = 7f * v, center = c)
            drawCircle(K.dew.copy(alpha = 0.95f * tw), radius = 1.8f * v, center = c)
        }
    }
}
