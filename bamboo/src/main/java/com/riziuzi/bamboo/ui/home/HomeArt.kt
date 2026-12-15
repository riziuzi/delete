package com.riziuzi.bamboo.ui.home

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import com.riziuzi.bamboo.ui.Bamboo
import com.riziuzi.bamboo.ui.lanterns.LanternArt.glow
import kotlin.math.max
import kotlin.math.sin

/**
 * The home's own drawings (final home): the forest the view dives into, drifting clouds, the light that falls on
 * the ground, and the island whose turf becomes a glowing disc of land. Bamboo's colours, drawn in code.
 */
internal object HomeArt {
    /**
     * The focus forest by day: a clear jade, lighter at the top where the canopy lets light in, deep at the bottom
     * (measured from the reference: about #2DA973 → #13815D → #025F4A; ours sits a little deeper and bluer).
     */
    val ForestTop = Color(0xFF26996C)
    val ForestMid = Color(0xFF137A58)
    val ForestBottom = Color(0xFF07503E)
    /** And by night: the same forest under the moon, deep enough for an AMOLED screen. */
    val NightForestTop = Color(0xFF123C43)
    val NightForestMid = Color(0xFF0B2B32)
    val NightForestBottom = Color(0xFF04171C)
    val Land = Color(0xFF8ACB69)
    val LandLight = Color(0xFFC9EDA4)
    val LandEdge = Color(0xFF5E9E47)
    /** The clearing the plant grows in: a pool of light on the forest floor, no edge. */
    val Clearing = Color(0xFF84C473)
    val ClearingCore = Color(0xFFA2D788)
    val NightClearing = Color(0xFF4F8C70)
    /** Cloud shadows: a deep green, never black. */
    val Shade = Color(0xFF033B2B)

    /**
     * A soft ellipse with no edge: a radial gradient squashed to [rx]×[ry], fading to nothing at its rim. [stops] are
     * (position 0..1, alpha) pairs of [color].
     */
    fun DrawScope.softOval(c: Offset, rx: Float, ry: Float, color: Color, stops: List<Pair<Float, Float>>, alpha: Float = 1f) {
        if (alpha <= 0.003f || rx <= 0.5f || ry <= 0.5f) return
        val brush = Brush.radialGradient(
            *stops.map { (p, a) -> p to color.copy(alpha = (color.alpha * a * alpha).coerceIn(0f, 1f)) }.toTypedArray(),
            center = c, radius = rx,
        )
        withTransform({ scale(1f, ry / rx, pivot = c) }) { drawCircle(brush, rx, c) }
    }

    /**
     * The forest the focus screen sits in (F4), drawn the way the reference reads: a jade gradient, two broad and
     * edgeless shafts of light that slowly breathe, and a few large cloud shadows drifting across the floor so slowly
     * you only notice them later. Everything is soft: no shape has an edge, and no shadow is more than about a sixth
     * darker than the light around it. [a] fades it in with the dive; [night] turns it to moonlight.
     */
    fun DrawScope.forestFloor(t: Float, a: Float, night: Float, ground: Offset) {
        if (a <= 0.005f) return
        val w = size.width
        val h = size.height
        val top = lerp(ForestTop, NightForestTop, night)
        val mid = lerp(ForestMid, NightForestMid, night)
        val bottom = lerp(ForestBottom, NightForestBottom, night)
        drawRect(Brush.verticalGradient(0f to top, 0.48f to mid, 1f to bottom), alpha = a)

        // Where the canopy opens: a wide, faint brightness upper right, a smaller one at the left.
        val lit = lerp(Color(0xFFB8E8A0), Color(0xFF9CC3CF), night)
        val dayK = 1f - 0.6f * night
        softOval(Offset(w * 0.86f, h * 0.2f), w * 0.62f, h * 0.2f, lit, listOf(0f to 0.22f, 0.6f to 0.1f, 1f to 0f), a * dayK)
        softOval(Offset(w * 0.08f, h * 0.44f), w * 0.42f, h * 0.12f, lit, listOf(0f to 0.10f, 1f to 0f), a * dayK)

        // Cloud shadows: long, soft, drifting right at a crawl (a screen width in 3 to 6 minutes), each breathing a
        // little in size. One passes under the clearing now and then.
        val u = w / 400f
        val shadows = listOf(
            floatArrayOf(0.25f, 0.17f, 0.46f, 0.055f, 1.9f, 0.17f),
            floatArrayOf(0.78f, 0.31f, 0.40f, 0.045f, 1.3f, 0.13f),
            floatArrayOf(0.05f, 0.52f, 0.36f, 0.040f, 1.6f, 0.10f),
            floatArrayOf(0.55f, 0.78f, 0.58f, 0.060f, 1.1f, 0.12f),
        )
        shadows.forEachIndexed { i, s ->
            val span = w * 1.9f
            val x = ((s[0] * span + t * s[4] * u) % span) - w * 0.45f
            val breath = 1f + 0.06f * sin(t * 0.045f + i * 1.7f)
            softOval(
                Offset(x, h * s[1] + sin(t * 0.03f + i) * 4f * u), w * s[2] * breath, h * s[3] * breath, Shade,
                listOf(0f to s[5], 0.55f to s[5] * 0.7f, 1f to 0f), a * (1f - 0.4f * night),
            )
        }

        // Two shafts of light from the upper left onto the ground, edgeless, breathing out of step (11 s and 7.5 s).
        val warm = lerp(Color(0xFFF4FFD0), Color(0xFFD5E6F2), night)
        val b1 = 0.55f + 0.45f * sin(t * (6.2832f / 11f))
        val b2 = 0.55f + 0.45f * sin(t * (6.2832f / 7.5f) + 2.1f)
        band(Offset(w * 0.18f, -h * 0.04f), Offset(ground.x + w * 0.02f, ground.y), w * 0.26f, warm, 0.11f * b1 * a * (1f - 0.55f * night))
        band(Offset(w * 0.47f, -h * 0.04f), Offset(ground.x + w * 0.3f, ground.y - h * 0.02f), w * 0.12f, warm, 0.08f * b2 * a * (1f - 0.55f * night))
    }

    /**
     * A soft band of light from [from] to [to], [width] wide: brightest along its middle and fading to nothing at
     * both sides, faint where it starts and strongest just above the ground. One piece, faded along its length by a
     * mask, so it has no edge and no seams.
     */
    private fun DrawScope.band(from: Offset, to: Offset, width: Float, color: Color, alpha: Float) {
        if (alpha <= 0.003f) return
        val dx = to.x - from.x
        val dy = to.y - from.y
        val len = kotlin.math.sqrt(dx * dx + dy * dy)
        val deg = Math.toDegrees(kotlin.math.atan2(dy.toDouble(), dx.toDouble())).toFloat() - 90f
        val across = Brush.horizontalGradient(
            0f to color.copy(alpha = 0f), 0.3f to color.copy(alpha = 0.55f), 0.5f to color, 0.7f to color.copy(alpha = 0.55f), 1f to color.copy(alpha = 0f),
            startX = from.x - width / 2f, endX = from.x + width / 2f,
        )
        // Along its length: fades in over the first quarter, full through the middle, eases a little at the ground.
        val along = Brush.verticalGradient(
            0f to Color.Black.copy(alpha = 0f), 0.28f to Color.Black, 0.75f to Color.Black, 1f to Color.Black.copy(alpha = 0.65f),
            startY = from.y, endY = from.y + len,
        )
        val rect = Rect(Offset(from.x - width / 2f, from.y), Size(width, len))
        withTransform({ rotate(deg, pivot = from) }) {
            drawIntoCanvas { c ->
                c.saveLayer(rect, Paint().apply { this.alpha = alpha.coerceIn(0f, 1f) })
                drawRect(across, rect.topLeft, rect.size)
                drawRect(along, rect.topLeft, rect.size, blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
                c.restore()
            }
        }
    }

    private fun smoothstep(a: Float, b: Float, x: Float): Float {
        val t = ((x - a) / (b - a)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    /**
     * Motes in the light by day, fireflies by night: a few tiny points rising slowly around the plant, each living
     * about seven seconds (it fades in, drifts up and sideways, fades out).
     */
    fun DrawScope.motes(t: Float, a: Float, night: Float, ground: Offset) {
        if (a <= 0.005f) return
        val w = size.width
        val u = w / 400f
        val dayC = Color(0xFFF6FFE0)
        val fly = Color(0xFFE8FF8A)
        for (i in 0 until 7) {
            val life = 7f + (i % 3)
            val phase = ((t + i * 2.3f) % life) / life
            val seed = (((t + i * 2.3f) / life).toInt() * 7 + i) * 0.618034f % 1f
            val x = ground.x + (seed - 0.5f) * w * 0.7f + sin(t * 0.6f + i) * 6f * u
            val y = ground.y - 10f * u - phase * 120f * u
            val fade = sin(phase * Math.PI.toFloat())
            val blink = if (night > 0.5f) 0.5f + 0.5f * sin(t * (2.2f + i * 0.3f) + i) else 1f
            val c = lerp(dayC, fly, night)
            glow(Offset(x, y), 9f * u, c.copy(alpha = 0.22f * fade * blink * a))
            drawCircle(c.copy(alpha = 0.75f * fade * blink * a), 1.3f * u, Offset(x, y))
        }
    }

    /** Soft clouds drifting slowly to the right, wrapping round. Kept off the top corners. */
    fun DrawScope.clouds(t: Float, alpha: Float, top: Float, bottom: Float) {
        if (alpha <= 0.005f) return
        val w = size.width
        val u = w / 400f
        val specs = listOf(
            floatArrayOf(0.12f, 0.15f, 1.0f, 0.0090f),
            floatArrayOf(0.64f, 0.55f, 0.75f, 0.0062f),
            floatArrayOf(0.38f, 0.95f, 0.6f, 0.0075f),
            floatArrayOf(0.88f, 0.30f, 0.5f, 0.0052f),
        )
        specs.forEachIndexed { i, s ->
            val span = w + 240f * u
            val x = ((s[0] * span + t * s[3] * w) % span) - 120f * u
            val y = top + (bottom - top) * s[1] + sin(t * 0.07f + i) * 3f * u
            cloud(Offset(x, y), 46f * u * s[2], Color.White.copy(alpha = alpha * (0.55f + 0.45f * s[2])))
        }
    }

    private fun DrawScope.cloud(c: Offset, r: Float, color: Color) {
        val lobes = listOf(
            Triple(-1.1f, 0.18f, 0.62f), Triple(-0.45f, -0.22f, 0.86f), Triple(0.35f, -0.3f, 0.96f),
            Triple(1.05f, 0.05f, 0.7f), Triple(0f, 0.28f, 0.8f),
        )
        // A wide soft skirt first, then the body: no hard outline.
        val skirt = Path()
        val body = Path()
        lobes.forEach { (dx, dy, k) ->
            skirt.addOval(Rect(Offset(c.x + dx * r, c.y + dy * r), r * k * 1.18f))
            body.addOval(Rect(Offset(c.x + dx * r, c.y + dy * r), r * k))
        }
        drawPath(skirt, color.copy(alpha = color.alpha * 0.35f))
        drawPath(body, Brush.verticalGradient(listOf(color, color.copy(alpha = color.alpha * 0.55f)), startY = c.y - r, endY = c.y + r))
    }

    /** Slow light falling from the upper left onto [target] (the ground): three soft shafts that breathe. */
    fun DrawScope.shafts(target: Offset, alpha: Float, t: Float, warm: Boolean) {
        if (alpha <= 0.005f) return
        val light = if (warm) Bamboo.BeamLight else Color(0xFFCFE3F2)
        listOf(-0.55f to 0.9f, 0f to 1f, 0.5f to 0.75f).forEachIndexed { i, (dx, k) ->
            val breath = 0.75f + 0.25f * sin(t * (0.21f + i * 0.07f) + i * 1.9f)
            val top = Offset(target.x - size.width * (0.55f - dx * 0.35f), -size.height * 0.05f)
            val bottomHalf = size.width * 0.16f * k
            val topHalf = size.width * 0.05f * k
            val p = Path().apply {
                moveTo(top.x - topHalf, top.y)
                lineTo(top.x + topHalf, top.y)
                lineTo(target.x + dx * size.width * 0.18f + bottomHalf, target.y)
                lineTo(target.x + dx * size.width * 0.18f - bottomHalf, target.y)
                close()
            }
            drawPath(
                p,
                Brush.verticalGradient(
                    listOf(light.copy(alpha = 0f), light.copy(alpha = 0.10f * alpha * breath * k), light.copy(alpha = 0.16f * alpha * breath * k)),
                    startY = top.y, endY = target.y,
                ),
            )
        }
    }

    /** Big, very soft circles at the edges: the forest around the land, out of focus. */
    fun DrawScope.bokeh(t: Float, alpha: Float, night: Float) {
        if (alpha <= 0.005f) return
        val w = size.width
        val h = size.height
        val tone = lerp(Color(0xFF9FDB8A), Color(0xFF7FB7C4), night)
        val spots = listOf(
            floatArrayOf(0.02f, 0.30f, 0.20f), floatArrayOf(0.96f, 0.22f, 0.24f), floatArrayOf(0.08f, 0.62f, 0.16f),
            floatArrayOf(0.95f, 0.58f, 0.18f), floatArrayOf(0.22f, 0.14f, 0.10f), floatArrayOf(0.80f, 0.42f, 0.09f),
        )
        spots.forEachIndexed { i, s ->
            val c = Offset(w * s[0] + sin(t * 0.05f + i) * 6f, h * s[1] + sin(t * 0.04f + i * 2f) * 5f)
            glow(c, w * s[2], tone.copy(alpha = 0.10f * alpha))
        }
    }

    /**
     * The island, or the land it becomes. [z] 0 = the floating island (soil under turf), 1 = a wide disc of glowing
     * ground. [turf] is where the plant stands, [r] the island's size, [landW] the disc's width when dived.
     */
    fun DrawScope.islandToLand(turf: Offset, r: Float, landW: Float, z: Float, glowLevel: Float, night: Float) {
        val islandW = r * 1.25f
        val w = islandW + (landW - islandW) * z
        val hTurf = r * 0.22f * (1f - z) + landW * 0.19f * z
        // The soil fades as the view dives into the island.
        val soilA = (1f - z * 1.6f).coerceIn(0f, 1f)
        if (soilA > 0.01f) {
            val top = turf.y
            val soil = Path().apply {
                moveTo(turf.x - islandW / 2, top)
                cubicTo(turf.x - islandW * 0.45f, top + r * 0.42f, turf.x - islandW * 0.08f, top + r * 0.62f, turf.x, top + r * 0.66f)
                cubicTo(turf.x + islandW * 0.08f, top + r * 0.62f, turf.x + islandW * 0.45f, top + r * 0.42f, turf.x + islandW / 2, top)
                close()
            }
            drawPath(soil, Brush.verticalGradient(listOf(Bamboo.Soil, Bamboo.SoilDark), startY = top, endY = top + r * 0.66f), alpha = soilA)
        }
        // The island's turf: a firm oval while it floats, melting into the clearing as the view dives in.
        val top = turf.y - hTurf * 0.45f
        val dusk = 0.35f * night
        val turfA = 1f - smoothstep(0.3f, 0.85f, z)
        if (turfA > 0.005f) {
            drawOval(
                Brush.verticalGradient(listOf(lerp(Bamboo.Turf, Bamboo.NightBottom, dusk), lerp(Bamboo.TurfDark, Bamboo.NightBottom, dusk)), startY = top, endY = top + hTurf),
                topLeft = Offset(turf.x - w / 2f, top), size = Size(w, hTurf), alpha = turfA,
            )
        }
        if (z > 0.005f) {
            // The clearing: a pool of light on the forest floor. No rim, no halo ring: bright in the middle, the
            // middle wide and even, then a long soft fall-off (about a tenth of the screen) into the forest.
            val cA = smoothstep(0.15f, 0.8f, z)
            val rx = w * 0.5f
            val ry = rx * 0.3f
            val core = lerp(ClearingCore, NightClearing, night)
            val body = lerp(Clearing, NightClearing, night)
            val warmth = (glowLevel - 1f).coerceAtLeast(0f)
            softOval(Offset(turf.x, turf.y + ry * 0.1f), rx * 1.5f, ry * 1.5f, body, listOf(0f to 0.16f, 0.7f to 0.06f, 1f to 0f), cA)
            softOval(Offset(turf.x, turf.y + ry * 0.1f), rx, ry, body, listOf(0f to 0.95f, 0.55f to 0.9f, 0.78f to 0.5f, 0.92f to 0.15f, 1f to 0f), cA)
            softOval(Offset(turf.x, turf.y), rx * 0.55f, ry * 0.5f, core, listOf(0f to 0.6f + warmth, 1f to 0f), cA)
            // The plant's own small shadow, where it meets the ground.
            softOval(Offset(turf.x, turf.y + ry * 0.04f), w * 0.085f, w * 0.02f, Color(0xFF0B3A22), listOf(0f to 0.45f, 0.6f to 0.3f, 1f to 0f), cA)
            // Grass at the clearing's edge, faint.
            val grass = lerp(Color(0xFF3E8A55), Color(0xFF2A5E4C), night)
            val u = w / 400f
            listOf(-0.82f to 0.15f, -0.62f to -0.45f, -0.3f to 0.75f, 0.25f to -0.8f, 0.55f to 0.6f, 0.8f to -0.2f).forEach { (ax, ay) ->
                val base = Offset(turf.x + ax * rx * 0.92f, turf.y + ay * ry * 0.75f)
                for (k in -1..1) {
                    val tip = Offset(base.x + k * 3f * u, base.y - (7f + (k + 1) * 2f) * u)
                    drawLine(grass.copy(alpha = 0.35f * cA), base, tip, 1.2f * u, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                }
            }
        }
    }
}

/** Dries a plant to a withered brown-grey (a colour matrix over its layer). */
internal fun Modifier.withered(on: Boolean): Modifier = if (!on) this else drawWithContent {
    val m = ColorMatrix().apply { setToSaturation(0.15f) }
    // Then a warm brown cast: lift red, lower blue.
    val brown = ColorMatrix(
        floatArrayOf(
            0.95f, 0.12f, 0.02f, 0f, 18f,
            0.08f, 0.78f, 0.02f, 0f, 6f,
            0.04f, 0.08f, 0.55f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f,
        ),
    )
    m.timesAssign(brown)
    val paint = Paint().apply { colorFilter = ColorFilter.colorMatrix(m) }
    drawIntoCanvas { c ->
        c.saveLayer(Rect(Offset.Zero, size), paint)
        drawContent()
        c.restore()
    }
}
