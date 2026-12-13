package com.riziuzi.bamboo.ui

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import kotlin.math.max
import kotlin.math.min

/**
 * The grove drawings: a floating island with the Mother Bamboo (session 1) and baby shoots (each later
 * session), soft light beams and the ground spotlight used during focus. Drawn in code, so they stay sharp on
 * every screen and cost almost nothing to draw.
 */
object GroveArt {

    /** Diagonal light beams at 34 degrees (Ch 17 step 6). [alpha] breathes slowly. */
    fun DrawScope.beams(alpha: Float) {
        val w = size.width
        val h = size.height
        rotate(34f, pivot = Offset(w * 0.2f, 0f)) {
            listOf(0.05f to 0.10f, 0.32f to 0.06f, 0.58f to 0.12f).forEachIndexed { i, (x, width) ->
                drawRect(
                    brush = Brush.verticalGradient(
                        listOf(Bamboo.BeamLight.copy(alpha = alpha * (0.6f + 0.2f * i)), Color.Transparent),
                    ),
                    topLeft = Offset(w * x, -h * 0.3f),
                    size = Size(w * width, h * 1.6f),
                )
            }
        }
    }

    /** A soft crescent moon for sleep blocks (a circle with a smaller circle cut away). */
    fun DrawScope.moon(center: Offset, r: Float, alpha: Float) {
        if (alpha <= 0.01f) return
        drawCircle(
            brush = Brush.radialGradient(listOf(Bamboo.Moon.copy(alpha = 0.16f * alpha), Bamboo.Moon.copy(alpha = 0f)), center, r * 2.4f),
            radius = r * 2.4f, center = center,
        )
        val disc = Path().apply { addOval(androidx.compose.ui.geometry.Rect(center, r)) }
        val bite = Path().apply { addOval(androidx.compose.ui.geometry.Rect(Offset(center.x + r * 0.45f, center.y - r * 0.28f), r * 0.86f)) }
        val crescent = Path().apply { op(disc, bite, androidx.compose.ui.graphics.PathOperation.Difference) }
        drawPath(crescent, Bamboo.Moon.copy(alpha = alpha))
    }

    /** The soft glow on the ground under the sprout while focusing. */
    fun DrawScope.spotlight(center: Offset, radius: Float, alpha: Float) {
        drawOval(
            brush = Brush.radialGradient(
                listOf(Bamboo.Spot.copy(alpha = alpha), Bamboo.Spot.copy(alpha = 0f)),
                center = center,
                radius = radius,
            ),
            topLeft = Offset(center.x - radius, center.y - radius * 0.38f),
            size = Size(radius * 2, radius * 0.76f),
        )
    }

    /** The bubble that holds the island while idle: a thin bright rim with a highlight at the upper left. */
    fun DrawScope.bubble(center: Offset, r: Float, alpha: Float) {
        if (alpha <= 0.01f) return
        drawCircle(Color.White.copy(alpha = 0.07f * alpha), r, center)
        drawCircle(Bamboo.Rim.copy(alpha = 0.65f * alpha), r, center, style = Stroke(width = r * 0.018f))
        drawArc(
            color = Color.White.copy(alpha = 0.55f * alpha),
            startAngle = 200f, sweepAngle = 50f, useCenter = false,
            topLeft = Offset(center.x - r * 0.82f, center.y - r * 0.82f),
            size = Size(r * 1.64f, r * 1.64f),
            style = Stroke(width = r * 0.035f, cap = StrokeCap.Round),
        )
    }

    /** Floating island: warm soil below, sunlit turf on top. Returns the point where plants stand. */
    fun DrawScope.island(center: Offset, r: Float): Offset {
        val w = r * 1.25f
        val top = center.y + r * 0.18f
        val soil = Path().apply {
            moveTo(center.x - w / 2, top)
            cubicTo(center.x - w * 0.45f, top + r * 0.42f, center.x - w * 0.08f, top + r * 0.62f, center.x, top + r * 0.66f)
            cubicTo(center.x + w * 0.08f, top + r * 0.62f, center.x + w * 0.45f, top + r * 0.42f, center.x + w / 2, top)
            close()
        }
        drawPath(soil, Brush.verticalGradient(listOf(Bamboo.Soil, Bamboo.SoilDark), startY = top, endY = top + r * 0.66f))
        drawOval(
            brush = Brush.verticalGradient(listOf(Bamboo.Turf, Bamboo.TurfDark), startY = top - r * 0.1f, endY = top + r * 0.12f),
            topLeft = Offset(center.x - w / 2, top - r * 0.1f),
            size = Size(w, r * 0.22f),
        )
        return Offset(center.x, top)
    }

    /**
     * The Mother Bamboo grows taller with each session, and each further session adds a baby shoot beside it
     * (Ch 4: 1 session = 1 plant). [sway] is the gentle angle in degrees.
     */
    fun DrawScope.grove(base: Offset, r: Float, sessions: Int, sway: Float) {
        val grown = max(1, sessions)
        val motherHeight = r * (0.42f + 0.09f * min(grown, 5))
        culm(base, motherHeight, r * 0.065f, sway, leaves = 2 + min(grown, 4))
        val spots = listOf(-0.34f, 0.32f, -0.18f, 0.2f, -0.44f, 0.42f, 0f)
        for (i in 1 until min(grown, spots.size + 1)) {
            val dx = spots[i - 1] * r
            val h = r * (0.18f + 0.04f * ((i * 7) % 3))
            culm(Offset(base.x + dx, base.y + r * 0.02f), h, r * 0.04f, sway * 1.4f, leaves = 1 + i % 2)
        }
    }

    private fun DrawScope.culm(
        base: Offset,
        height: Float,
        width: Float,
        sway: Float,
        leaves: Int,
        tone: PlantTone = PlantTone.of(com.riziuzi.bamboo.world.WorldRules.EMERALD),
    ) {
        rotate(sway, pivot = base) {
            val left = base.x - width / 2
            drawRoundRect(
                brush = Brush.horizontalGradient(listOf(tone.culm, tone.shade, tone.culm), startX = left, endX = left + width),
                topLeft = Offset(left, base.y - height),
                size = Size(width, height),
                cornerRadius = CornerRadius(width / 2, width / 2),
            )
            val nodes = max(2, (height / (width * 4.2f)).toInt())
            for (n in 1 until nodes) {
                val y = base.y - height * n / nodes
                drawLine(tone.node, Offset(left, y), Offset(left + width, y), strokeWidth = width * 0.16f)
            }
            for (l in 0 until leaves) {
                val y = base.y - height * (0.55f + 0.4f * l / max(1, leaves))
                val dir = if (l % 2 == 0) 1f else -1f
                val stem = Offset(base.x + dir * width * 0.4f, y)
                val tip = Offset(stem.x + dir * width * 4.2f, y - width * 1.6f)
                val leaf = Path().apply {
                    moveTo(stem.x, stem.y)
                    quadraticTo((stem.x + tip.x) / 2, stem.y - width * 2.0f, tip.x, tip.y)
                    quadraticTo((stem.x + tip.x) / 2, stem.y + width * 0.3f, stem.x, stem.y)
                    close()
                }
                drawPath(leaf, tone.leaf)
            }
        }
    }

    /**
     * One day's terraced plot, close up (Terraced Mountain): the Mother Bamboo in the middle and the day's baby
     * shoots around it, each in its own variety's colours. An empty plot is bare soil.
     */
    fun DrawScope.plot(center: Offset, w: Float, plants: List<com.riziuzi.bamboo.world.Plant>) {
        val h = w * 0.28f
        drawRoundRect(Bamboo.SoilDark, Offset(center.x - w / 2, center.y), Size(w, h * 0.55f), CornerRadius(h * 0.2f))
        drawRoundRect(Bamboo.Soil, Offset(center.x - w / 2, center.y - h * 0.08f), Size(w, h * 0.45f), CornerRadius(h * 0.2f))
        drawRoundRect(if (plants.isEmpty()) Bamboo.Soil else Bamboo.Turf, Offset(center.x - w / 2, center.y - h * 0.18f), Size(w, h * 0.22f), CornerRadius(h * 0.12f))
        if (plants.isEmpty()) return
        val shown = plants.take(12)
        // Everything scales down together if the box is too short for a full-height Mother Bamboo.
        val k = min(1f, center.y * 0.78f / (w * 0.46f))
        val mother = shown.firstOrNull { it.mother }
        val shoots = shown.filter { !it.mother }
        // Shoots stand left and right of the mother, alternating outwards.
        shoots.forEachIndexed { i, p ->
            val side = if (i % 2 == 0) -1f else 1f
            val step = (i / 2 + 1)
            val x = center.x + side * w * (0.06f + 0.07f * step).coerceAtMost(0.44f)
            val tall = w * (0.16f + 0.04f * (i % 3)) * k
            culm(Offset(x, center.y - h * 0.1f), tall, w * 0.03f * k, 0f, leaves = 1 + i % 2, tone = PlantTone.of(p.variety))
        }
        if (mother != null) culm(Offset(center.x, center.y - h * 0.1f), w * 0.46f * k, w * 0.045f * k, 0f, leaves = 3, tone = PlantTone.of(mother.variety))
    }
}

/** The colours of a bamboo variety (WorldRules: emerald, moso, jade, golden). */
data class PlantTone(val culm: Color, val shade: Color, val node: Color, val leaf: Color) {
    companion object {
        private val tones = listOf(
            PlantTone(Bamboo.Culm, Bamboo.TurfDark, Bamboo.CulmNode, Bamboo.Leaf),
            PlantTone(Color(0xFF93B04C), Color(0xFF7C9A3C), Color(0xFF5F7A2A), Color(0xFFC6DD7E)),
            PlantTone(Color(0xFF3F9A7E), Color(0xFF2F8068), Color(0xFF22604E), Color(0xFF7FCDB0)),
            PlantTone(Color(0xFFD9AC3E), Color(0xFFC0912C), Color(0xFF94691C), Color(0xFFF2D277)),
        )

        fun of(variety: Int): PlantTone = tones[variety.coerceIn(0, tones.lastIndex)]
    }
}
