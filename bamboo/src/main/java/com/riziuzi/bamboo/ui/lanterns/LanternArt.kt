package com.riziuzi.bamboo.ui.lanterns

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The lantern, drawn from six lantern traditions (see creativity/schedule-on-home/round-3):
 *  - Gifu chōchin: thin washi on horizontal bamboo ribs, a painted mark and a painted sprig, lacquered caps;
 *  - Noguchi's Akari: the paper glowing from inside, warm in the middle;
 *  - Hội An silk lanterns: tinted silk with a sheen, curved panel seams, swinging tassels;
 *  - fanous / pierced-metal lanterns: a crown of star cut-outs that throws little stars of light around it;
 *  - Korean lotus lanterns (Yeondeunghoe): the nap's lotus lantern and the paper wish tag under each lantern;
 *  - sky lanterns (Yi Peng, Pingxi): the lantern a finished block becomes, rising on its flame.
 * All sizes are in design units [u] (the screen is 400 units wide).
 */
object LanternArt {
    val Lacquer = Color(0xFF2E2420)
    val Ink = Color(0xFF173A30)
    val Warm = Color(0xFFFFE3A6)
    val WarmCore = Color(0xFFFFF6DC)
    val Ember = Color(0xFFFF9C45)
    private val Paper = Color(0xFFFFFBF1)
    private val SkyPaper = Color(0xFFFFE6BE)

    fun smooth(e0: Float, e1: Float, x: Float): Float {
        val t = ((x - e0) / (e1 - e0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    private fun bump(s: Float, a: Float, b: Float): Float = if (s <= a || s >= b) 0f else sin(PI.toFloat() * (s - a) / (b - a))

    /** Half-width of the chōchin body at height v (0 top, 1 bottom): an ellipsoid flattened by its caps. */
    private fun hwChochin(v: Float, w: Float) = w / 2f * sqrt(max(0f, 1f - (2f * v - 1f) * (2f * v - 1f) * 0.93f))

    /** Half-width of a sky lantern: a rounded crown, then sides that taper to the open mouth. */
    private fun hwSky(v: Float, w: Float): Float {
        val k = if (v < 0.14f) 0.9f * sqrt(max(0f, 1f - ((0.14f - v) / 0.14f).let { it * it })) else 0.9f - 0.22f * (v - 0.14f) / 0.86f
        return w / 2f * k
    }

    private fun hw(v: Float, w: Float, m: Float, inflate: Float) =
        (hwChochin(v, w) * (1f - m) + hwSky(v, w) * m) * (1f + 0.06f * inflate)

    private fun body(w: Float, hb: Float, m: Float, inflate: Float): Path = Path().apply {
        val n = 30
        moveTo(-hw(0f, w, m, inflate), 0f)
        for (i in 1..n) {
            val v = i / n.toFloat()
            lineTo(-hw(v, w, m, inflate), v * hb)
        }
        for (i in n downTo 0) {
            val v = i / n.toFloat()
            lineTo(hw(v, w, m, inflate), v * hb)
        }
        close()
    }

    private fun Color.mix(o: Color, f: Float) = lerp(this, o, f)
    private fun Color.a(alpha: Float) = copy(alpha = (this.alpha * alpha).coerceIn(0f, 1f))

    /** A four-point star of light, as thrown by a pierced lantern. */
    fun DrawScope.sparkle(c: Offset, r: Float, color: Color) {
        val p = Path().apply {
            moveTo(c.x, c.y - r); quadraticTo(c.x, c.y, c.x + r, c.y); quadraticTo(c.x, c.y, c.x, c.y + r)
            quadraticTo(c.x, c.y, c.x - r, c.y); quadraticTo(c.x, c.y, c.x, c.y - r); close()
        }
        drawPath(p, color)
    }

    fun DrawScope.glow(c: Offset, r: Float, color: Color) {
        if (r <= 0f || color.alpha <= 0.003f) return
        drawCircle(Brush.radialGradient(listOf(color, color.copy(alpha = 0f)), c, r), r, c)
    }

    private fun DrawScope.leaf(at: Offset, angle: Float, len: Float, width: Float, color: Color) {
        val a = angle * PI.toFloat() / 180f
        val dx = cos(a); val dy = sin(a)
        val px = -dy; val py = dx
        val tip = Offset(at.x + dx * len, at.y + dy * len)
        val p = Path().apply {
            moveTo(at.x, at.y)
            quadraticTo(at.x + dx * len * 0.35f + px * width, at.y + dy * len * 0.35f + py * width, tip.x, tip.y)
            quadraticTo(at.x + dx * len * 0.35f - px * width, at.y + dy * len * 0.35f - py * width, at.x, at.y)
            close()
        }
        drawPath(p, color)
    }

    /**
     * A paper lantern hanging from its top at (0, 0), body down to its height. [lit] = sessions glowing (0..n),
     * [glow] = how lit it is (0..1.3), [m] = 0 hanging chōchin .. 1 sky lantern, [fade] = the hanging-only
     * parts (tassel, tag) fading away on release, [t] = seconds for flicker and ribbons.
     */
    fun DrawScope.paperLantern(
        b: LanternBlock, w: Float, h: Float, n: Int, lit: Float, glow: Float, m: Float, inflate: Float,
        fade: Float, t: Float, u: Float, night: Float, mark: TextLayoutResult?, tag: TextLayoutResult?, swing: Float,
    ) {
        val hb = h * (1f + 0.18f * m)
        val path = body(w, hb, m, inflate)
        val flick = 0.93f + 0.05f * sin(t * 13f) + 0.03f * sin(t * 29f + 1.3f)
        val g = glow * flick

        // Halo first, so the paper sits in its own light.
        if (g > 0.02f) {
            glow(Offset(0f, hb * 0.55f), hb * (1.7f + 0.4f * m), Warm.a(0.42f * min(g, 1.2f)))
            glow(Offset(0f, hb * 0.55f), hb * 0.8f, WarmCore.a(0.35f * min(g, 1.2f)))
        }

        // Silk / washi: tinted at the edges, pale in the middle, a sheen left of centre (Hội An silk).
        val base = lerp(b.tone.mix(Paper, 0.42f), SkyPaper.mix(b.tone, 0.22f), m)
        val dim = 1f - 0.35f * night * (1f - min(g, 1f))
        val edge = base.mix(Ink, 0.22f).a(0.95f)
        val brush = Brush.horizontalGradient(
            0f to edge, 0.28f to base, 0.42f to base.mix(Color.White, 0.5f), 0.6f to base, 1f to edge,
            startX = -w / 2f, endX = w / 2f,
        )
        drawPath(path, brush, alpha = 0.97f * dim)

        // Lit from inside (Akari): a warm core, and the finished sessions' bands glowing from the bottom up.
        clipPath(path) {
            if (g > 0.02f) {
                drawRect(
                    Brush.radialGradient(listOf(WarmCore.a(0.95f * min(g, 1f)), Warm.a(0.55f * min(g, 1f)), b.tone.a(0f)), Offset(0f, hb * 0.58f), hb * 0.75f),
                    topLeft = Offset(-w, -hb), size = Size(w * 2, hb * 3),
                )
            }
            if (lit > 0f && m < 1f) {
                val frac = (lit / n).coerceIn(0f, 1f)
                val top = hb * (1f - frac)
                val wave = Path().apply {
                    moveTo(-w, hb + 2)
                    lineTo(-w, top)
                    var x = -w
                    while (x <= w) {
                        lineTo(x, top + sin(x / (5f * u) + t * 2.4f) * 1.1f * u)
                        x += 2f * u
                    }
                    lineTo(w, hb + 2)
                    close()
                }
                drawPath(wave, Brush.verticalGradient(listOf(WarmCore.a(0.75f * (1f - m)), Warm.a(0.6f * (1f - m))), startY = top, endY = hb))
                drawLine(WarmCore.a(0.9f * (1f - m) * flick), Offset(-w, top), Offset(w, top), strokeWidth = 0.9f * u)
            }
            // Panel seams (silk panels, and the sky lantern's paper panels).
            for (k in listOf(-0.62f, -0.22f, 0.22f, 0.62f)) {
                val seam = Path().apply {
                    moveTo(k * hw(0f, w, m, inflate), 0f)
                    for (i in 1..16) {
                        val v = i / 16f
                        lineTo(k * hw(v, w, m, inflate), v * hb)
                    }
                }
                drawPath(seam, Ink.a(0.07f + 0.1f * m), style = Stroke(0.6f * u))
            }
        }

        // Ribs: strong ones part the sessions, fine ones are the washi's bamboo (Gifu chōchin).
        val ribAlpha = 1f - m * 0.75f
        for (i in 1 until n * 3) {
            val v = i / (n * 3f)
            val y = v * hb
            val r = hw(v, w, m, inflate)
            val strong = i % 3 == 0
            val rib = Path().apply { moveTo(-r, y); quadraticTo(0f, y + 2.4f * u * (1f - m), r, y) }
            drawPath(
                rib, (if (g > 0.3f && v > 1f - lit / n) Lacquer.mix(Ember, 0.4f) else Ink).a((if (strong) 0.42f else 0.13f) * ribAlpha),
                style = Stroke(if (strong) 1.05f * u else 0.55f * u),
            )
        }

        // Painted sprig (Gifu) and the painted mark (the chōchin's crest).
        val paint = 1f - m
        if (paint > 0.01f) {
            val sprigAt = Offset(w * 0.16f, hb * 0.7f)
            for ((ang, k) in listOf(-120f to 1f, -80f to 0.8f, -150f to 0.7f)) {
                leaf(sprigAt, ang, w * 0.3f * k, w * 0.06f, Ink.a(0.16f * paint))
            }
            drawLine(Ink.a(0.16f * paint), sprigAt, Offset(sprigAt.x + w * 0.08f, sprigAt.y + hb * 0.12f), 0.6f * u)
            if (mark != null) {
                drawText(
                    mark, color = (if (g > 0.3f) Color(0xFF7A3B12) else Ink).a((if (g > 0.3f) 0.8f else 0.55f) * paint),
                    topLeft = Offset(-mark.size.width / 2f, hb * 0.42f - mark.size.height / 2f),
                )
            }
            // Crown of star cut-outs (fanous): dark when unlit, little stars of light when lit.
            val crownY = hb * 0.11f
            val cr = hw(0.11f, w, m, inflate)
            for (i in -2..2) {
                val x = i * cr * 0.36f
                sparkle(Offset(x, crownY), 1.7f * u, if (g > 0.3f) WarmCore.a(min(g, 1f) * paint) else Ink.a(0.3f * paint))
            }
        }

        // Lacquered caps; on a sky lantern the top cap is gone and the bottom is an open ring with a flame.
        val capW = w * 0.36f
        drawRoundRect(Lacquer.a(0.9f * (1f - m)), Offset(-capW / 2f, -2.6f * u), Size(capW, 4.6f * u), androidx.compose.ui.geometry.CornerRadius(1.6f * u))
        drawLine(Color.White.a(0.25f * (1f - m)), Offset(-capW / 2f + u, -1.8f * u), Offset(capW / 2f - u, -1.8f * u), 0.6f * u)
        val bw = capW * (1f - m) + hw(1f, w, m, inflate) * 2f * m
        drawRoundRect(Lacquer.a(0.9f * (1f - m) + 0.55f * m), Offset(-bw / 2f, hb - 2f * u), Size(bw, (4.6f - 2.6f * m) * u), androidx.compose.ui.geometry.CornerRadius(1.6f * u))
        if (m > 0.05f) {
            val fy = hb - 3f * u
            glow(Offset(0f, fy), 11f * u, Ember.a(0.55f * m * flick))
            val flame = Path().apply {
                moveTo(0f, fy - 7f * u * flick); quadraticTo(3.2f * u, fy - 1f * u, 0f, fy + 1.4f * u); quadraticTo(-3.2f * u, fy - 1f * u, 0f, fy - 7f * u * flick); close()
            }
            drawPath(flame, Brush.verticalGradient(listOf(WarmCore, Color(0xFFFFC25A), Ember), startY = fy - 7f * u, endY = fy + 1.4f * u), alpha = m)
        }

        // Tassel with ribbons (Hội An tassels, the streamers of an akash kandil).
        if (fade > 0.01f) {
            val cordTop = hb + 2.6f * u
            drawLine(b.tone.mix(Ink, 0.35f).a(fade), Offset(0f, cordTop), Offset(0f, cordTop + 5f * u), 1.1f * u)
            drawCircle(b.tone.mix(Ink, 0.25f).a(fade), 2.2f * u, Offset(0f, cordTop + 6.5f * u))
            for (j in 0 until 3) {
                val ribbon = Path()
                val len = (16f + j * 3f) * u
                var first = true
                var s = 0f
                while (s <= len) {
                    val x = (j - 1) * 1.6f * u + sin(s / (6f * u) + t * 2.2f + j * 1.3f) * 1.7f * u * (s / len) - swing * 0.35f * s / len * 6f * u
                    val y = cordTop + 8f * u + s
                    if (first) { ribbon.moveTo(x, y); first = false } else ribbon.lineTo(x, y)
                    s += 2f * u
                }
                drawPath(ribbon, b.tone.mix(Ink, 0.15f).a(0.9f * fade), style = Stroke(1.5f * u, cap = StrokeCap.Round))
            }
            // The paper wish tag (Yeondeunghoe): when this block is, on its own little string.
            if (tag != null) {
                val ax = w * 0.2f
                rotate(6f - swing * 1.6f, pivot = Offset(ax, hb + 1f * u)) {
                    drawLine(Ink.a(0.4f * fade), Offset(ax, hb + 1f * u), Offset(ax, hb + 9f * u), 0.6f * u)
                    val tw = tag.size.width + 8f * u
                    val th = tag.size.height + 3f * u
                    val tl = Offset(ax - tw * 0.25f, hb + 9f * u)
                    drawRoundRect(Paper.a(0.94f * fade), tl, Size(tw, th), androidx.compose.ui.geometry.CornerRadius(1.5f * u))
                    drawCircle(Ink.a(0.35f * fade), 0.9f * u, Offset(ax, tl.y + 2f * u))
                    drawText(tag, color = Ink.a(0.85f * fade), topLeft = Offset(tl.x + 4f * u, tl.y + 1.8f * u))
                }
            }
        }
    }

    /** The nap's lotus lantern (Yeondeunghoe): three rows of petals around a glowing heart, hanging from (0, 0). */
    fun DrawScope.lotusLantern(b: LanternBlock, s: Float, glow: Float, t: Float, u: Float, alpha: Float) {
        val flick = 0.93f + 0.05f * sin(t * 13f) + 0.03f * sin(t * 29f)
        drawLine(Ink.a(0.5f * alpha), Offset(0f, 0f), Offset(0f, s * 0.25f), 0.8f * u)
        val base = Offset(0f, s * 1.05f)
        if (glow > 0.02f) glow(Offset(0f, s * 0.75f), s * 1.6f, Warm.a(0.45f * glow * flick * alpha))
        val rows = listOf(Triple(5, 0.62f, LanternDay.Rose.mix(Paper, 0.25f)), Triple(4, 0.5f, LanternDay.Rose.mix(Paper, 0.45f)), Triple(3, 0.4f, Paper.mix(LanternDay.Rose, 0.15f)))
        for ((r, row) in rows.withIndex()) {
            val (count, len, col) = row
            for (k in 0 until count) {
                val spread = (k - (count - 1) / 2f) / max(1f, (count - 1) / 2f)
                val ang = -90f + spread * (52f - r * 10f)
                val a = ang * PI.toFloat() / 180f
                val tip = Offset(base.x + cos(a) * s * len, base.y + sin(a) * s * len)
                val px = -sin(a) * s * 0.16f
                val py = cos(a) * s * 0.16f
                val p = Path().apply {
                    moveTo(base.x, base.y)
                    quadraticTo((base.x + tip.x) / 2 + px, (base.y + tip.y) / 2 + py, tip.x, tip.y)
                    quadraticTo((base.x + tip.x) / 2 - px, (base.y + tip.y) / 2 - py, base.x, base.y)
                    close()
                }
                drawPath(p, col.a(alpha * 0.95f))
                drawPath(p, LanternDay.Rose.mix(Ink, 0.35f).a(0.35f * alpha), style = Stroke(0.6f * u))
                if (glow > 0.02f) drawPath(p, WarmCore.a(0.35f * glow * flick * alpha))
            }
        }
        drawOval(Color(0xFF7FBF8A).a(alpha), Offset(-s * 0.38f, base.y - s * 0.06f), Size(s * 0.76f, s * 0.14f))
    }

    /** The sleep lantern: a round moon lantern with a painted crescent, ribbed like a paper globe. */
    fun DrawScope.moonLantern(b: LanternBlock, s: Float, glow: Float, t: Float, u: Float, alpha: Float, night: Float) {
        val c = Offset(0f, s / 2f + 2f * u)
        val flick = 0.93f + 0.05f * sin(t * 11f) + 0.03f * sin(t * 23f)
        if (glow > 0.02f) glow(c, s * 1.5f, b.tone.mix(Color.White, 0.4f).a(0.45f * glow * flick * alpha))
        drawRoundRect(Lacquer.a(0.9f * alpha), Offset(-s * 0.16f, -0.6f * u), Size(s * 0.32f, 3.6f * u), androidx.compose.ui.geometry.CornerRadius(1.2f * u))
        val paper = b.tone.mix(Paper, 0.55f)
        drawCircle(
            Brush.horizontalGradient(listOf(paper.mix(Ink, 0.2f), paper.mix(Color.White, 0.5f), paper, paper.mix(Ink, 0.22f)), startX = -s / 2, endX = s / 2),
            s / 2f, c, alpha = alpha * (1f - 0.25f * night * (1f - glow)),
        )
        if (glow > 0.02f) glow(c, s * 0.5f, Color.White.a(0.5f * glow * alpha))
        for (i in 1..4) {
            val y = c.y - s / 2f + s * i / 5f
            val r = sqrt(max(0f, (s / 2f) * (s / 2f) - (y - c.y) * (y - c.y)))
            drawLine(Ink.a(0.18f * alpha), Offset(-r, y), Offset(r, y), 0.6f * u)
        }
        val disc = Path().apply { addOval(Rect(Offset(c.x - s * 0.05f, c.y), s * 0.24f)) }
        val bite = Path().apply { addOval(Rect(Offset(c.x + s * 0.06f, c.y - s * 0.07f), s * 0.21f)) }
        drawPath(Path().apply { op(disc, bite, PathOperation.Difference) }, Color(0xFF3E4C8C).a(0.5f * alpha))
        drawRoundRect(Lacquer.a(0.9f * alpha), Offset(-s * 0.13f, s + 0.8f * u), Size(s * 0.26f, 3f * u), androidx.compose.ui.geometry.CornerRadius(1.2f * u))
        drawLine(b.tone.mix(Ink, 0.3f).a(alpha), Offset(0f, s + 3.8f * u), Offset(0f, s + 14f * u), 1.4f * u)
    }

    /**
     * The bamboo branch the lanterns hang from: a bowed culm with nodes, a few leaves at its ends, the
     * quadratic curve p0-p1-p2. [day] fades it at night.
     */
    fun DrawScope.branch(p0: Offset, p1: Offset, p2: Offset, u: Float, t: Float, night: Float) {
        val path = Path().apply { moveTo(p0.x, p0.y); quadraticTo(p1.x, p1.y, p2.x, p2.y) }
        val shade = Color(0xFF0C3A2D)
        translate(0f, 2.2f * u) { drawPath(path, shade.a(0.16f), style = Stroke(6f * u, cap = StrokeCap.Round)) }
        val culm = lerp(Color(0xFFEFFFF4), Color(0xFFCFE9DD), night)
        drawPath(path, culm.a(0.78f - 0.25f * night), style = Stroke(4.4f * u, cap = StrokeCap.Round))
        drawPath(path, Color.White.a(0.35f), style = Stroke(1.1f * u, cap = StrokeCap.Round), )
        // nodes every two hours
        for (h in 6..24 step 2) {
            val (pt, tan) = curve(p0, p1, p2, LanternDay.branchU(h * 60))
            val nx = -tan.y; val ny = tan.x
            drawLine(culm.a(0.95f - 0.3f * night), Offset(pt.x - nx * 3.4f * u, pt.y - ny * 3.4f * u), Offset(pt.x + nx * 3.4f * u, pt.y + ny * 3.4f * u), 1.6f * u, cap = StrokeCap.Round)
        }
        val leafC = lerp(Color(0xFFDDF5E7), Color(0xFF9CC7B5), night).a(0.6f)
        val sway = sin(t * 0.9f) * 6f
        for ((at, ang, len) in listOf(
            Triple(0.02f, 168f, 30f), Triple(0.03f, 200f, 24f), Triple(0.05f, 222f, 20f),
            Triple(0.98f, 12f, 30f), Triple(0.97f, -20f, 24f), Triple(0.95f, -42f, 20f),
            Triple(0.55f, -74f, 18f), Triple(0.56f, -44f, 15f),
        )) {
            val (pt, _) = curve(p0, p1, p2, at)
            leaf(pt, ang + sway * (if (at > 0.5f) -1 else 1), len * u, 4f * u, leafC)
        }
    }

    /** Point and unit tangent on the quadratic curve at u. */
    fun curve(p0: Offset, p1: Offset, p2: Offset, s: Float): Pair<Offset, Offset> {
        val a = 1f - s
        val pt = Offset(a * a * p0.x + 2 * a * s * p1.x + s * s * p2.x, a * a * p0.y + 2 * a * s * p1.y + s * s * p2.y)
        val d = Offset(2 * a * (p1.x - p0.x) + 2 * s * (p2.x - p1.x), 2 * a * (p1.y - p0.y) + 2 * s * (p2.y - p1.y))
        val len = sqrt(d.x * d.x + d.y * d.y).coerceAtLeast(0.001f)
        return pt to Offset(d.x / len, d.y / len)
    }

    /** The warm cone a lit lantern throws down toward the island. */
    fun DrawScope.lightCone(top: Offset, w: Float, groundY: Float, alpha: Float) {
        if (alpha <= 0.01f || groundY <= top.y) return
        val p = Path().apply {
            moveTo(top.x - w * 0.22f, top.y); lineTo(top.x - w * 1.5f, groundY); lineTo(top.x + w * 1.5f, groundY); lineTo(top.x + w * 0.22f, top.y); close()
        }
        drawPath(p, Brush.verticalGradient(listOf(Warm.a(0.26f * alpha), Warm.a(0f)), startY = top.y, endY = groundY))
    }

    /** Stars of light from the lit lantern's pierced crown, scattered on the air around it and on the turf below. */
    fun DrawScope.thrownStars(c: Offset, w: Float, h: Float, groundY: Float, island: Pair<Float, Float>?, t: Float, u: Float, alpha: Float) {
        if (alpha <= 0.01f) return
        for (i in 0 until 9) {
            val a = i * 2f * PI.toFloat() / 9f + t * 0.12f
            val r = 1f + 0.12f * sin(t * 0.8f + i)
            val p = Offset(c.x + cos(a) * w * 1.75f * r, c.y + sin(a) * h * 0.95f * r)
            val tw = 0.55f + 0.45f * sin(t * 2.3f + i * 1.7f)
            sparkle(p, 2.1f * u, WarmCore.a(0.5f * alpha * tw))
        }
        if (island != null && abs(c.x - island.first) < island.second) {
            for (i in -2..2) {
                val x = c.x + i * 7f * u + sin(t * 0.5f + i) * 1.5f * u
                if (abs(x - island.first) > island.second * 0.95f) continue
                drawOval(WarmCore.a(0.32f * alpha * (1f - abs(i) * 0.15f)), Offset(x - 2.6f * u, groundY - 1.2f * u + abs(i) * 0.6f * u), Size(5.2f * u, 2f * u))
            }
        }
    }

    /** A ring of light that opens when a lantern is lit. */
    fun DrawScope.ignite(c: Offset, h: Float, s: Float, u: Float) {
        if (s < 0f || s > 1.6f) return
        val k = s / 1.6f
        drawCircle(WarmCore.a(0.6f * (1f - k)), h * (0.5f + 1.6f * k), c, style = Stroke((2.4f - 1.6f * k) * u))
        glow(c, h * (1.2f + 1.2f * k), Warm.a(0.5f * bump(s, 0f, 1.6f)))
    }
}
