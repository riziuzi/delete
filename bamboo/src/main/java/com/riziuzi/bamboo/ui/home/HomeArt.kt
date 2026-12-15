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
    /** The focus forest by day: a deep, calm green that is still Bamboo's teal. */
    val ForestTop = Color(0xFF1E5A4B)
    val ForestBottom = Color(0xFF113A31)
    /** And by night. */
    val NightForestTop = Color(0xFF173E47)
    val NightForestBottom = Color(0xFF0C262D)
    val Land = Color(0xFF8ACB69)
    val LandLight = Color(0xFFC9EDA4)
    val LandEdge = Color(0xFF5E9E47)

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
        // The light pooled on the ground (grows with the dive).
        if (z > 0.01f) {
            val gr = w * 0.75f
            drawOval(
                Brush.radialGradient(listOf(HomeArt.LandLight.copy(alpha = 0.32f * z * glowLevel), Color.Transparent), turf, gr),
                topLeft = Offset(turf.x - gr, turf.y - gr * 0.35f), size = Size(gr * 2f, gr * 0.7f),
            )
        }
        val top = turf.y - hTurf * 0.45f
        val turfTop = lerp(Bamboo.Turf, Land, z)
        val turfBottom = lerp(Bamboo.TurfDark, LandEdge, z)
        val dusk = 0.35f * night
        drawOval(
            Brush.verticalGradient(listOf(lerp(turfTop, Bamboo.NightBottom, dusk), lerp(turfBottom, Bamboo.NightBottom, dusk)), startY = top, endY = top + hTurf),
            topLeft = Offset(turf.x - w / 2f, top), size = Size(w, hTurf),
        )
        if (z > 0.01f) {
            // Lit from above: a bright centre and a soft rim.
            drawOval(
                Brush.radialGradient(listOf(LandLight.copy(alpha = 0.55f * z * glowLevel), Color.Transparent), Offset(turf.x, top + hTurf * 0.45f), w * 0.42f),
                topLeft = Offset(turf.x - w / 2f, top), size = Size(w, hTurf),
            )
            drawOval(
                Color.White.copy(alpha = 0.18f * z), topLeft = Offset(turf.x - w / 2f, top), size = Size(w, hTurf),
                style = Stroke(max(1f, hTurf * 0.02f)),
            )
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
