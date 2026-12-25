package com.riziuzi.bamboo.ui.plants

import androidx.compose.animation.core.spring
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/**
 * Jade Bamboo, the starter and the tallest: a clump of five jade stalks with ringed joints, far leafier than real
 * bamboo. A sheathed shoot pops out of the ground and shoots up; fans of long drooping leaves spring open at the
 * joints as the stalk passes them, and a crown of leaves bursts open at the top. Young stalks are lime and ripen
 * to jade. In the wind the tall stalks bend slowly and every leaf flutters.
 *
 * While it grows (25 Dec 2026) a stalk ends in a point and carries small leaves from the start, with few joints while it
 * is short; before, a half-grown stalk was a bare pole with a cut top. Grown, it is the same picture as ever.
 */
object JadeBamboo : Species() {
    override val key = "jade-bamboo"
    override val name = "Jade Bamboo"
    override val drop = Color(0xFF7CCB6A)

    private class Culm(val x: Float, val lean: Float, val height: Float, val width: Float, val unlock: Float, val nodes: Int, val sprays: IntArray)

    // Back to front.
    private val culms = listOf(
        Culm(x = -5f, lean = -22f, height = 250f, width = 8f, unlock = 38f, nodes = 7, sprays = intArrayOf(4, 5)),
        Culm(x = -16f, lean = -50f, height = 335f, width = 10f, unlock = 14f, nodes = 9, sprays = intArrayOf(4, 5, 6, 7)),
        Culm(x = 0f, lean = 16f, height = 425f, width = 12.5f, unlock = -1f, nodes = 11, sprays = intArrayOf(4, 5, 6, 7, 8, 9)),
        Culm(x = 15f, lean = 56f, height = 300f, width = 9.5f, unlock = 24f, nodes = 8, sprays = intArrayOf(3, 4, 5, 6)),
        Culm(x = 25f, lean = 26f, height = 150f, width = 7f, unlock = 54f, nodes = 5, sprays = intArrayOf(3)),
    )
    private val shootSpecs = listOf(floatArrayOf(-36f, 0f, 0.9f), floatArrayOf(36f, 30f, 1f), floatArrayOf(-50f, 62f, 0.75f))
    private val blades = grassBlades(23, 18, 56f)

    private fun heightAt(c: Culm, p: Float) = if (p < c.unlock) 0f else mix(0.12f, 1f, clamp01((p - c.unlock) / (85f - c.unlock)))
    private fun reach(c: Culm, f: Float) = c.unlock + (f - 0.12f) / 0.88f * (85f - c.unlock)

    private val p = Parts()
    private val heights = IntArray(culms.size) { k -> p.add(Grow(curve = { heightAt(culms[k], it) }, pop = Pop.SMALL, smooth = spring(0.72f, 45f), jiggle = 0f)) }
    private val ripe = IntArray(culms.size) { k -> p.add(Grow.step(culms[k].unlock + 34f)) }
    private val sprays: List<IntArray> = culms.map { c ->
        IntArray(c.sprays.size) { j -> 
            val full = max(c.unlock + 1f, reach(c, c.sprays[j] / c.nodes.toFloat()) + 2f) + 22f
            val first = c.unlock + 7f + j * 5.5f
            p.add(Grow(unlock = first, from = 0.3f, span = full - first, pop = Pop.BRANCH, jiggle = 2f))
         }
    }
    private val plumes = IntArray(culms.size) { k -> p.add(Grow(unlock = culms[k].unlock + 4f, from = 0.34f, span = reach(culms[k], 0.7f) + 14f - culms[k].unlock, pop = Pop.PUFF, burst = true, jiggle = 2.4f)) }
    private val shoots = IntArray(shootSpecs.size) { i -> p.add(Grow(unlock = shootSpecs[i][1], from = 1f, span = 0.001f, pop = Pop.SMALL, delayMs = if (i == 0) 350L else 0L, jiggle = 2f)) }
    private val grassParts = p.many(blades.size) { Grow(from = 1f, pop = Pop.SMALL, delayMs = 25L * it, jiggle = 0f) }
    private val dew = p.many(10) { Grow(unlock = 72f + it * 2.4f, from = 1f, span = 0.001f, pop = Pop.SMALL, jiggle = 0f) }
    override val parts get() = p.list

    private object K {
        val culmYoung = Color(0xFFA7DB6E); val culmYoungHi = Color(0xFFD9F5A8); val culmYoungShade = Color(0xFF7DB44C)
        val culm = Color(0xFF3FAE6A); val culmHi = Color(0xFF93E6AA); val culmShade = Color(0xFF27784A)
        val nodeDark = Color(0xFF1F5C3A); val nodeLight = Color(0xFFC9F3D2)
        val leafDark = Color(0xFF2A8443); val leafLight = Color(0xFF9EE27C)
        val leafYoungDark = Color(0xFF6DBA4E); val leafYoungLight = Color(0xFFD3F6A0)
        val rib = Color(0xFFE6FFD9)
        val sheath = Color(0xFFC4AE6C); val sheathDark = Color(0xFF8E7A44)
        val soil = Color(0xFF34402A); val soilTop = Color(0xFF4F6036); val pebble = Color(0xFF8C9086)
        val grass = Color(0xFF5CC867); val grassBack = Color(0xFF3E9E52)
        val dew = Color(0xFFF4FFE8)
    }

    private val shoot = Path().apply {
        moveTo(-5f, 0f)
        cubicTo(-5f, -9f, -2.5f, -17f, 0f, -24f)
        cubicTo(2.5f, -17f, 5f, -9f, 5f, 0f)
        close()
    }

    override fun DrawScope.draw(g: Growth) {
        val t = g.t
        val shake = g.shake

        drawOval(Color.Black.copy(alpha = 0.18f), topLeft = Offset(-115f, -7f), size = Size(230f, 16f))
        drawOval(K.soil, topLeft = Offset(-74f, -12f), size = Size(148f, 22f))
        drawOval(K.soilTop, topLeft = Offset(-66f, -12f), size = Size(126f, 12f))

        // Little shoots around the foot.
        shootSpecs.forEachIndexed { i, s ->
            val v = g.v(shoots[i])
            if (v <= 0.01f) return@forEachIndexed
            val k = s[2] * v
            withTransform({
                translate(s[0], -2f)
                rotate(g.wind(0.2f) * 3f + shake * 6f, pivot = Offset.Zero)
                scale(k, k, pivot = Offset.Zero)
            }) {
                drawPath(shoot, Brush.verticalGradient(listOf(Color(0xFF8FCB5C), K.sheath, K.sheathDark), startY = -24f, endY = 0f))
                drawLine(K.sheathDark, Offset(-3f, -4f), Offset(1f, -14f), strokeWidth = 0.8f)
                drawLine(K.sheathDark, Offset(3f, -6f), Offset(-0.5f, -17f), strokeWidth = 0.8f)
            }
        }

        val plumeCenters = ArrayList<Offset>()
        culms.forEachIndexed { k, c ->
            val hf = g.v(heights[k])
            if (hf <= 0.01f) return@forEachIndexed
            val mature = g.v(ripe[k])
            val len = c.height * hf
            val sway = (g.wind(0.12f * k) * 9f + shake * 28f) * hf * (c.height / 425f)
            val b = Offset(c.x, 0f)
            val tip = Offset(c.x + c.lean * hf + sway, -len)
            val ctl = Offset(c.x + c.lean * hf * 0.15f + sway * 0.35f, -len * 0.55f)
            fun at(u: Float) = quad(b, ctl, tip, u)
            fun dir(u: Float): Offset {
                val d = (ctl - b) * (2 * (1 - u)) + (tip - ctl) * (2 * u)
                return d / d.getDistance().coerceAtLeast(1e-3f)
            }
            val thin = min(1f, 0.45f + hf)
            // Young, it ends in a point like a shoot; grown, in the round end it always had.
            val soft = clamp01(1.15f - 1.25f * hf)
            fun hw(u: Float) = c.width / 2f * (1f - 0.3f * u) * thin * mix(1f, clamp01((1f - u) / 0.42f).pow(0.7f), soft)
            val n = 18
            val pts = (0..n).map { at(it / n.toFloat()) }
            val body = lerpC(K.culmYoung, K.culm, mature)
            drawPath(ribbon(pts) { _, u -> hw(u) }, body)
            val side = { shift: Float, w: Float -> (0..n).map { i -> val u = i / n.toFloat(); val d = dir(u); at(u) + Offset(-d.y, d.x) * (hw(u) * shift) } to w }
            side(-0.45f, 0.24f).let { (s, w) -> drawPath(ribbon(s) { _, u -> hw(u) * w }, lerpC(K.culmYoungHi, K.culmHi, mature).copy(alpha = 0.85f)) }
            side(0.55f, 0.28f).let { (s, w) -> drawPath(ribbon(s) { _, u -> hw(u) * w }, lerpC(K.culmYoungShade, K.culmShade, mature)) }
            drawCircle(body, radius = hw(1f), center = tip)

            // Joints.
            for (j in 1 until c.nodes) {
                val u = j / c.nodes.toFloat()
                if (len * u < 8f) continue
                // A short stalk shows few joints; the ones between come as it stretches.
                val gap = len / c.nodes
                val see = if (j % 4 == 2) 1f else if (j % 2 == 0) clamp01((gap - 6f) / 6f) else clamp01((gap - 13f) / 8f)
                if (see < 0.02f) continue
                val pt = at(u)
                val d = dir(u)
                val nrm = Offset(-d.y, d.x)
                val w = hw(u)
                drawLine(K.nodeDark.copy(alpha = mix(0.5f, 1f, mature) * see), pt - nrm * (w * 1.15f), pt + nrm * (w * 1.15f), strokeWidth = 2.6f * mix(1f, min(1f, 0.5f + w / 9f), soft), cap = StrokeCap.Round)
                drawLine(K.nodeLight.copy(alpha = 0.7f * see), pt - nrm * (w * 0.85f) - d * 2f, pt + nrm * (w * 0.85f) - d * 2f, strokeWidth = 1.3f, cap = StrokeCap.Round)
            }
            // The papery sheath at the foot of a young stalk.
            if (mature < 0.99f && len > 20f) {
                val u = 1f / c.nodes
                blade(LANCE, at(u), -112f, 18f * thin, 8f, color = K.sheath.copy(alpha = 1f - mature))
            }

            // Fans of leaves at the joints.
            c.sprays.forEachIndexed { j, node ->
                val sv = g.v(sprays[k][j])
                if (sv <= 0.01f) return@forEachIndexed
                val u = node / c.nodes.toFloat()
                val pt = at(u)
                val right = (node + k) % 2 == 0
                val base = if (right) -16f else 196f
                val twigEnd = pt + dirOf(base) * (10f * sv)
                drawLine(body, pt, twigEnd, strokeWidth = 2.2f, cap = StrokeCap.Round)
                val jig = g.vel(sprays[k][j]).coerceIn(-6f, 6f) * 3f
                for (l in 0 until 4) {
                    val fan = (if (right) 1f else -1f) * (-30f + l * 19f)
                    val flutter = g.wind(0.3f + 0.1f * l) * 7f + sin(t * 3.3f + l + node * 1.7f) * 2.5f + shake * 12f + jig
                    val ll = (42f + 9f * ((l * 7 + node) % 3)) * sv * (0.6f + 0.4f * hf)
                    leaf(twigEnd, base + fan + flutter, ll, 9.5f * sv, mature)
                }
                g.foliage(twigEnd)
            }

            // The crown of leaves at the top.
            val pv = g.v(plumes[k])
            if (pv > 0.01f) {
                val top = tip
                plumeCenters += top
                g.foliage(top)
                val jig = g.vel(plumes[k]).coerceIn(-6f, 6f) * 3f
                val open = 0.45f + 0.55f * smooth01((hf - 0.2f) / 0.6f)
                for (l in 0 until 7) {
                    val a = -92f + (-66f + l * 22f) * open + g.wind(0.25f + 0.05f * l) * 8f + sin(t * 2.9f + l * 1.3f + k) * 3f + shake * 14f + jig * (l - 3) / 3f
                    val ll = (50f + 12f * ((l * 5 + k) % 3)) * pv * (0.6f + 0.4f * hf)
                    leaf(top, a, ll, 10f * pv, mature)
                }
                // A new leaf still rolled up, pointing at the sky.
                blade(LANCE, top, -96f + g.wind(0.1f) * 4f, 26f * pv, 4.5f, color = lerpC(K.leafYoungLight, K.leafLight, mature))
                seedBurst(g, plumes[k], top, 30f * pv, K.dew)
            }
        }

        // Dew catching the light, once the clump is grown.
        dew.forEachIndexed { i, idx ->
            val v = g.v(idx)
            if (v <= 0.01f || plumeCenters.isEmpty()) return@forEachIndexed
            val c = plumeCenters[i % plumeCenters.size] + Offset(((i * 37) % 70 - 35).toFloat(), ((i * 23) % 40 - 8).toFloat())
            val tw = 0.55f + 0.45f * sin(t * (2.2f + i * 0.31f) + i)
            drawCircle(Brush.radialGradient(listOf(K.dew.copy(alpha = 0.5f * tw), Color.Transparent), center = c, radius = 9f * v), radius = 9f * v, center = c)
            drawCircle(K.dew.copy(alpha = 0.9f * tw), radius = 2.2f * v, center = c)
        }

        // Pebbles and grass in front.
        drawOval(K.pebble, topLeft = Offset(-58f, -5f), size = Size(11f, 7f))
        drawOval(K.pebble.copy(alpha = 0.8f), topLeft = Offset(48f, -4f), size = Size(8f, 5f))
        grass(blades, { g.v(grassParts[it]) }, K.grass, K.grassBack, t, base = null)
    }

    /** One bamboo leaf: dark at the stem, light at the tip, a pale midrib. */
    private fun DrawScope.leaf(at: Offset, deg: Float, len: Float, wid: Float, mature: Float) {
        if (len < 1f) return
        val dark = lerpC(K.leafYoungDark, K.leafDark, mature)
        val light = lerpC(K.leafYoungLight, K.leafLight, mature)
        blade(LANCE, at, deg, len, wid, draw = {
            drawPath(LANCE, Brush.linearGradient(listOf(dark, light), start = Offset(0f, 0f), end = Offset(1f, 0f)))
            withTransform({ scale(0.92f, 0.12f, pivot = Offset.Zero) }) { drawPath(LANCE, K.rib.copy(alpha = 0.55f)) }
        })
    }
}
