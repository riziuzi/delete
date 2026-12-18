package com.riziuzi.bamboo.ui.checkin

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.tooling.preview.Preview
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/*
 * The check-in's sky (round 3, "Starry swirl"): a night painted in brush strokes that crawl along a swirling flow,
 * a crescent moon and stars ringed with dabs of gold and pale blue, a painted cypress, hills and a small village.
 * Ported line for line from creativity/round-3/checkin.html, in that page's units: the phone is 300 wide.
 */

private const val TAU = (2 * PI).toFloat()

/** The page's random numbers (a 32-bit LCG), so the same seed paints the same sky. */
private class Lcg(seed: Long) {
    private var s = (seed and 0xFFFFFFFFL).let { if (it == 0L) 1L else it }
    operator fun invoke(): Float {
        s = (s * 1664525L + 1013904223L) and 0xFFFFFFFFL
        return (s.toDouble() / 4294967296.0).toFloat()
    }
}

private fun hash(n: Float): Float { val s = sin(n * 127.1 + 311.7) * 43758.5453; return (s - floor(s)).toFloat() }
private fun noise(x: Float): Float {
    val i = floor(x); val f = x - i; val u = f * f * (3 - 2 * f)
    return hash(i) * (1 - u) + hash(i + 1) * u
}
private fun clamp01(v: Float) = v.coerceIn(0f, 1f)
private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t
private fun easeOut(t: Float) = 1 - (1 - t).pow(3)
private fun rgb(r: Int, g: Int, b: Int) = Color(r / 255f, g / 255f, b / 255f)

private val PAL = listOf(rgb(26, 44, 107), rgb(19, 50, 90), rgb(43, 79, 158), rgb(31, 91, 102), rgb(70, 104, 176), rgb(111, 143, 207), rgb(36, 62, 130))
private val Gold = rgb(242, 215, 125)
private val Pale = rgb(143, 176, 216)

/** A voice ring sent out from the swirl. */
class SkyRing(val t0: Float, val a: Float, val rot: Float, val seed: Long)

/** A star being born (the check-in), at page point ([x], [y]), [k] its size. */
class BornStar(val x: Float, val y: Float, var k: Float)

/** What changes from frame to frame: the flow's travel, the voice level, the done moment, rings, the new star. */
class SkyState {
    var t = 0f
    var flow = 0f
    var lv = 0f
    var done = 0f
    val rings = ArrayList<SkyRing>()
    var born: BornStar? = null

    /** Moves the sky on by [dt] seconds: the strokes crawl faster while you speak and slow down when it is done. */
    fun step(dt: Float) {
        t += dt
        flow += dt * (0.55f + 2.2f * lv) * (1 - 0.8f * done)
        rings.removeAll { t - it.t0 > 2f }
    }
}

class StarrySky(private val seed: Int = 1, jitter: Float = 0f, private val strokes: Int = 300) {
    private class Vortex(val x: Float, val y: Float, val s: Float, val r: Float)
    private class Line(val pts: FloatArray, val n: Int, val c: Color, val a: Float, val w: Float, val l: Int, val o: Float, val sp: Float)
    private class Flame(val x: Float, val y: Float, val len: Float, val lean: Float, val wd: Float, val c: Color, val a: Float)
    private class House(val x: Float, val w: Float, val h: Float, val roof: Float)
    private class Win(val x: Float, val y: Float, val f: Float)

    private val vortices: List<Vortex>
    private val stars = listOf(
        floatArrayOf(40f, 70f, 1f), floatArrayOf(92f, 40f, .7f), floatArrayOf(150f, 92f, .8f), floatArrayOf(190f, 48f, .6f), floatArrayOf(58f, 172f, .7f),
        floatArrayOf(276f, 216f, .9f), floatArrayOf(120f, 300f, .6f), floatArrayOf(252f, 330f, .7f), floatArrayOf(28f, 360f, .5f),
    )

    init {
        val r = Lcg(seed * 97L + 13)
        val j = { (r() - 0.5f) * jitter }
        vortices = listOf(
            Vortex(112 + j(), 222 + j(), 1f, 58 + j() * 0.5f), Vortex(196 + j(), 208 + j(), -1f, 54 + j() * 0.5f),
            Vortex(236f, 110f, 0.9f, 42f), Vortex(62f, 110f, -0.6f, 38f), Vortex(150f, 330f, 0.45f, 72f),
        )
    }

    private var builtFor = -1f
    private var lines: List<Line> = emptyList()
    private var flames: List<Flame> = emptyList()
    private var houses: List<House> = emptyList()
    private var wins: List<Win> = emptyList()
    private var hills: List<FloatArray> = emptyList()

    private fun field(x: Float, y: Float, out: FloatArray) {
        var vx = 1f
        var vy = 0.18f * sin(x * 0.02f + y * 0.013f)
        for (v in vortices) {
            val dx = x - v.x
            val dy = y - v.y
            val d = hypot(dx, dy) + 0.001f
            val q = d / v.r
            val mag = v.s * 2.3f * q * exp(-q * q * 0.8f + 0.8f)
            vx += -dy / d * mag
            vy += dx / d * mag
        }
        val l = hypot(vx, vy)
        out[0] = vx / l; out[1] = vy / l
    }

    private fun cypHalf(y: Float): Float {
        val s = clamp01((y - 112) / 520)
        return 25 * sin(min(1f, s * 1.25f) * PI.toFloat() / 2).pow(0.9f) * (1 - 0.25f * s)
    }

    /** The strokes and the village for a phone [w] px wide (page units times u). */
    private fun build(w: Float) {
        builtFor = w
        val u = w / 300f
        val r = Lcg(seed * 31L + 7)
        val f = FloatArray(2)
        val out = ArrayList<Line>()
        repeat(strokes) {
            var x = r() * 300
            var y = 10 + r() * 460
            val pts = FloatArray(46 * 2)
            var n = 0
            for (k in 0 until 46) {
                pts[n * 2] = x * u; pts[n * 2 + 1] = y * u; n++
                field(x, y, f)
                x += f[0] * 3.3f; y += f[1] * 3.3f
                if (y > 475 || y < 0 || x < -10 || x > 310) break
            }
            if (n < 14) return@repeat
            val near = vortices.take(2).minOf { hypot(pts[0] / u - it.x, pts[1] / u - it.y) }
            val bright = if (near < 70) 0.25f else 0f
            val c = PAL[(r() * PAL.size).toInt().coerceAtMost(PAL.size - 1)]
            val a = 0.13f + r() * 0.22f + bright * r()
            val wd = (1.5f + r() * 1.9f) * u
            val l = 7 + (r() * 6).toInt()
            out += Line(pts, n, c, a, wd, l, r() * 40, 0.6f + r() * 0.8f)
        }
        lines = out
        flames = List(150) {
            val y = 120 + r().pow(0.75f) * 525
            val half = cypHalf(y)
            val side = r() * 2 - 1
            val x = 60 + side * half * 0.88f
            val lit = side > 0.3f && r() < 0.45f
            val len = 16 + r() * 30
            val lean = side * (5 + r() * 9)
            val wd = 1.5f + r() * 2.2f
            val c = if (lit) rgb(28, 52, 36) else if (r() < 0.5f) rgb(10, 24, 15) else rgb(5, 14, 9)
            Flame(x, y, len, lean, wd, c, if (lit) 0.8f else 0.95f)
        }
        val hs = ArrayList<House>()
        var hx = 96f
        while (hx < 296) {
            val wd = 11 + r() * 12
            hs += House(hx, wd, 9 + r() * 9, 4 + r() * 5)
            hx += wd + 1 + r() * 4
        }
        houses = hs
        wins = List(10) {
            val h = hs[(r() * hs.size).toInt().coerceAtMost(hs.size - 1)]
            Win(h.x + 2 + r() * (h.w - 5), 538 - h.h * 0.6f, r() * TAU)
        }
        val hr = Lcg(5)
        hills = List(60) {
            val x = hr() * 300
            val y0 = hill(x) + 3 + hr() * 30
            floatArrayOf(x, y0, 0.35f + hr() * 0.3f, 1.6f + hr() * 1.4f, 16 + hr() * 10)
        }
    }

    private fun hill(x: Float) = 486 - noise(x * 0.012f + 2) * 26 - noise(x * 0.05f) * 6

    // ------------------------------------------------------------ drawing

    private val path = Path()
    private val ridge = Path()
    private var lx = FloatArray(64)
    private var ly = FloatArray(64)
    private var rx = FloatArray(64)
    private var ry = FloatArray(64)

    /**
     * A brush stroke along points ([xs], [ys], [count] of them): tapered at both ends, with a lighter ridge of paint
     * a little to its upper side.
     */
    private fun DrawScope.ribbon(xs: FloatArray, ys: FloatArray, count: Int, w: Float, c: Color, a: Float, ridgeK: Float = 1f, blend: BlendMode = BlendMode.SrcOver) {
        val n = count - 1
        if (n < 2 || a <= 0.003f) return
        if (lx.size < count) { lx = FloatArray(count * 2); ly = FloatArray(count * 2); rx = FloatArray(count * 2); ry = FloatArray(count * 2) }
        for (i in 0..n) {
            val q = min(n, i + 1)
            val o = max(0, i - 1)
            var tx = xs[q] - xs[o]
            var ty = ys[q] - ys[o]
            val l = hypot(tx, ty).let { if (it == 0f) 1f else it }
            tx /= l; ty /= l
            val wd = w * sin(PI.toFloat() * i / n).pow(0.55f)
            lx[i] = xs[i] - ty * wd; ly[i] = ys[i] + tx * wd
            rx[i] = xs[i] + ty * wd; ry[i] = ys[i] - tx * wd
        }
        path.reset()
        path.moveTo(lx[0], ly[0])
        for (i in 0..n) path.lineTo(lx[i], ly[i])
        for (i in n downTo 0) path.lineTo(rx[i], ry[i])
        path.close()
        drawPath(path, c.copy(alpha = a.coerceAtMost(1f)), blendMode = blend)
        if (ridgeK > 0f) {
            ridge.reset()
            for (i in 1 until n) {
                val x = lerp(xs[i], lx[i], 0.45f)
                val y = lerp(ys[i], ly[i], 0.45f)
                if (i > 1) ridge.lineTo(x, y) else ridge.moveTo(x, y)
            }
            val rc = Color(min(1f, c.red + 70f / 255 * ridgeK), min(1f, c.green + 70f / 255 * ridgeK), min(1f, c.blue + 60f / 255 * ridgeK))
            drawPath(ridge, rc.copy(alpha = (a * 0.55f * ridgeK).coerceAtMost(1f)), style = Stroke(w * 0.32f), blendMode = blend)
        }
    }

    private val px = FloatArray(16)
    private val py = FloatArray(16)

    /** A ring of brush dabs (tapered, uneven), not a dashed line. */
    private fun DrawScope.dabs(x: Float, y: Float, r: Float, n: Int, c: Color, a: Float, w: Float, rot: Float, seed: Long, sy: Float = 1f, blend: BlendMode = BlendMode.Plus) {
        val q = Lcg(seed)
        for (j in 0 until n) {
            val a0 = j.toFloat() / n * TAU + rot + q() * 0.2f
            val len = 0.16f + q() * 0.22f
            val rr = r * (0.97f + q() * 0.06f)
            for (k in 0..5) {
                val aa = a0 + len * k / 5
                px[k] = x + cos(aa) * rr; py[k] = y + sin(aa) * rr * sy
            }
            ribbon(px, py, 6, w * (0.7f + q() * 0.6f), c, a * (0.6f + q() * 0.4f), blend = blend)
        }
    }

    private var crescent: Path? = null
    private var crescentFor = -1f
    private val bx = FloatArray(64)
    private val by = FloatArray(64)

    /** Paints the sky for one frame; [st] carries what changes (see [SkyState.step]). */
    fun draw(scope: DrawScope, st: SkyState) = with(scope) {
        val w = size.width
        val h = size.height
        if (builtFor != w) build(w)
        val u = w / 300f
        val t = st.t
        val lv = st.lv
        drawRect(Brush.verticalGradient(0f to rgb(3, 7, 22), 0.5f to rgb(2, 4, 13), 0.8f to rgb(1, 2, 8), 1f to Color.Black))

        // The strokes, crawling along the flow (thinner behind the words).
        fun band(y: Float): Float { val yy = y / u; return 1 - 0.78f * clamp01(1 - abs(yy - 418) / 55) }
        for (ln in lines) {
            val span = ln.n - 1 - ln.l
            if (span <= 0) continue
            val k = (((ln.o + st.flow * ln.sp * 3) % span) + span) % span
            val i0 = floor(k).toInt()
            val f = k - i0
            for (i in 0..ln.l) {
                val a = i0 + i
                val b = min(ln.n - 1, a + 1)
                bx[i] = lerp(ln.pts[a * 2], ln.pts[b * 2], f)
                by[i] = lerp(ln.pts[a * 2 + 1], ln.pts[b * 2 + 1], f)
            }
            val fade = sin(PI.toFloat() * k / span)
            ribbon(bx, by, ln.l + 1, ln.w, ln.c, ln.a * fade * band(by[0]) * (0.85f + 0.45f * lv))
        }
        // The two bright arms of the S-swirl: long painted ribbons on a spiral.
        for ((vi, dir) in listOf(0 to 1f, 1 to -1f)) {
            val v = vortices[vi]
            val spin = dir * (t * 0.07f + st.flow * 0.05f)
            for (arm in 0 until 3) {
                for (k in 0..10) {
                    val th = 0.6f + k * 0.33f + arm * TAU / 3
                    val rr = (10 + th * 7.5f) * u
                    val a0 = dir * th + spin
                    bx[k] = v.x * u + cos(a0) * rr; by[k] = v.y * u + sin(a0) * rr * 0.8f
                }
                ribbon(bx, by, 11, (2.6f - arm * 0.3f) * u, if (arm > 0) rgb(150, 178, 226) else rgb(196, 214, 242), (0.2f + 0.12f * lv) * (if (arm > 0) 0.8f else 1f))
            }
        }
        // Voice rings out of the swirl.
        for (rp in st.rings) {
            val age = t - rp.t0
            if (age > 1.8f || age < 0f) continue
            val rr = (14 + age * 74) * u
            val al = (1 - age / 1.8f).pow(1.5f) * 0.3f * rp.a
            dabs(154 * u, 215 * u, rr, 18, Gold, al, 1.3f * u, rp.rot, rp.seed, 0.8f)
        }
        // The moon with its rings.
        val mx = 236 * u
        val my = 110 * u
        val mr = (64 + 30 * lv) * u
        drawCircle(Brush.radialGradient(0f to Gold.copy(alpha = 0.22f), 6 * u / mr to Gold.copy(alpha = 0.22f), 1f to Gold.copy(alpha = 0f), center = Offset(mx, my), radius = mr), mr, Offset(mx, my), blendMode = BlendMode.Plus)
        for (i in 0 until 4) {
            val rr = (20 + i * 8.5f) * u * (1 + 0.12f * lv)
            val gold = i % 2 == 0
            val rot = t * 0.05f * (if (i % 2 == 1) 1 else -1) + i
            dabs(mx, my, rr, 22 + i * 7, if (gold) Gold else Pale, if (gold) 0.5f - i * 0.1f else 0.34f - i * 0.07f, (1.4f - i * 0.18f) * u, rot, 50L + i)
        }
        if (crescentFor != u) {
            crescentFor = u
            val outer = Path().apply { addOval(Rect(Offset(0f, 0f), 13 * u)) }
            val cut = Path().apply { addOval(Rect(Offset(-5.5f * u, -3.5f * u), 11.5f * u)) }
            crescent = Path.combine(PathOperation.Difference, outer, cut)
        }
        crescent?.let { c ->
            c.translate(Offset(mx, my))
            drawPath(c, Brush.radialGradient(listOf(rgb(251, 231, 162), rgb(226, 173, 69)), center = Offset(mx - 3 * u, my - 3 * u), radius = 14 * u))
            c.translate(Offset(-mx, -my))
        }
        // Stars, each with its own small halo, twinkling at its own pace; and the new one, if it is being born.
        val all = st.born?.let { stars + listOf(floatArrayOf(it.x, it.y, it.k)) } ?: stars
        all.forEachIndexed { i, s ->
            val k = s[2]
            if (k <= 0.01f) return@forEachIndexed
            val x = s[0] * u
            val y = s[1] * u
            val tw = 0.75f + 0.25f * sin(t * (0.6f + i * 0.13f) + i * 2)
            val gr = (14 * k + 6 * lv) * u
            drawCircle(
                Brush.radialGradient(0f to rgb(255, 244, 205).copy(alpha = 0.75f * tw), 0.25f to Gold.copy(alpha = 0.22f * tw), 1f to Gold.copy(alpha = 0f), center = Offset(x, y), radius = gr),
                gr, Offset(x, y), blendMode = BlendMode.Plus,
            )
            for (ri in 0 until 2) {
                val rr = (5 + ri * 4) * k * u * (1 + 0.15f * lv)
                dabs(x, y, rr, 10 + ri * 5, if (ri > 0) Pale else Gold, (if (ri > 0) 0.22f else 0.42f) * tw, 0.8f * u, t * 0.1f * (if (ri > 0) -1 else 1) + i, 90L + i * 7 + ri)
            }
            drawCircle(rgb(255, 250, 230).copy(alpha = 0.9f * tw), 1.4f * k * u, Offset(x, y), blendMode = BlendMode.Plus)
        }
        // Far hills in horizontal strokes.
        path.reset()
        path.moveTo(0f, h)
        var x = 0f
        while (x <= 300f) { path.lineTo(x * u, hill(x) * u); x += 3f }
        path.lineTo(w, h); path.close()
        drawPath(path, rgb(5, 11, 31))
        for (s in hills) {
            path.reset()
            path.moveTo(s[0] * u, s[1] * u)
            path.quadraticTo((s[0] + 8) * u, (s[1] - 2) * u, (s[0] + s[4]) * u, (s[1] + 1) * u)
            drawPath(path, rgb(24, 44, 88).copy(alpha = s[2]), style = Stroke(s[3] * u, cap = StrokeCap.Round))
        }
        // The village, with a spire and warm windows.
        drawRect(rgb(2, 4, 10), Offset(0f, 538 * u), Size(w, h - 538 * u))
        val wall = rgb(3, 6, 13)
        for (hs in houses) {
            drawRect(wall, Offset(hs.x * u, (538 - hs.h) * u), Size(hs.w * u, hs.h * u))
            path.reset()
            path.moveTo((hs.x - 1) * u, (538 - hs.h) * u)
            path.lineTo((hs.x + hs.w / 2) * u, (538 - hs.h - hs.roof) * u)
            path.lineTo((hs.x + hs.w + 1) * u, (538 - hs.h) * u)
            drawPath(path, wall)
            drawPath(path, rgb(40, 60, 110).copy(alpha = 0.55f), style = Stroke(0.8f * u))
        }
        drawRect(wall, Offset(196 * u, 512 * u), Size(14 * u, 26 * u))
        path.reset()
        path.moveTo(198 * u, 513 * u); path.lineTo(203 * u, 472 * u); path.lineTo(208 * u, 513 * u); path.close()
        drawPath(path, wall)
        drawLine(rgb(60, 84, 140).copy(alpha = 0.6f), Offset(203 * u, 472 * u), Offset(208 * u, 513 * u), 0.8f * u)
        for (wn in wins) {
            val a = 0.55f + 0.35f * sin(t * 0.7f + wn.f).pow(2)
            val c = Offset(wn.x * u, wn.y * u)
            drawCircle(Brush.radialGradient(listOf(rgb(242, 196, 107).copy(alpha = 0.35f * a), rgb(242, 196, 107).copy(alpha = 0f)), center = c, radius = 5 * u), 5 * u, c)
            drawRect(rgb(255, 214, 130).copy(alpha = a), c, Size(1.7f * u, 2.1f * u))
        }
        // The cypress: a dark body, then flame-shaped strokes that rise and curl outward; the tip sways most.
        fun sway(y: Float) = sin(t * 0.55f + y * 0.012f) * 1.6f * (1 - clamp01((y - 112) / 520)) * (1 + lv)
        path.reset()
        path.moveTo(60 * u, h)
        var y = 645f
        while (y >= 112f) { path.lineTo((60 - cypHalf(y) + sway(y)) * u, y * u); y -= 6f }
        y = 112f
        while (y <= 645f) { path.lineTo((60 + cypHalf(y) + sway(y)) * u, y * u); y += 6f }
        path.close()
        drawPath(path, rgb(2, 6, 4))
        for (s in flames) {
            val top = max(112f, s.y - s.len)
            for (k in 0..6) {
                val q = k / 6f
                val yy = lerp(s.y, top, q)
                val xx = s.x + s.lean * sin(q * PI.toFloat() * 0.8f) * (1 - 0.3f * q)
                bx[k] = (xx + sway(yy)) * u; by[k] = yy * u
            }
            ribbon(bx, by, 7, s.wd * u * (0.55f + 0.45f * clamp01((s.y - 112) / 300)), s.c, s.a, 0.3f)
        }
        // The birth ring of the new star.
        st.born?.let { b ->
            if (b.k < 1.1f) drawCircle(rgb(255, 240, 200).copy(alpha = 0.5f * (1 - b.k / 1.15f)), (4 + b.k * 30) * u, Offset(b.x * u, b.y * u), style = Stroke(1.2f * u))
        }
    }

    companion object {
        /** Where a check-in's own star is born on the main sky (page units). */
        const val BORN_X = 166f
        const val BORN_Y = 268f
        fun easeOutK(v: Float) = easeOut(clamp01(v))
    }
}

/** A still sky (for previews and the week of skies): [sky] painted at time [t] with [state]. */
@Composable
fun StillSky(sky: StarrySky, state: SkyState, modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxSize()) { sky.draw(this, state) }
}

@Preview(widthDp = 300, heightDp = 645)
@Composable
private fun StarrySkyPreview() {
    StillSky(StarrySky(1), SkyState().apply { t = 4f; flow = 2f; born = BornStar(StarrySky.BORN_X, StarrySky.BORN_Y, 1.1f) })
}
