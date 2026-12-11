package com.riziuzi.bamboo.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.riziuzi.bamboo.world.Plot
import com.riziuzi.bamboo.world.PlotSpot
import com.riziuzi.bamboo.world.WorldRules
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The Terraced Mountain in 2D (handbook Ch 4 and 6): a stepped, cone-shaped mountain seen a little from above, the
 * days' plots on a spiral path around its terraces, and the summit temple. Phase 3 draws the same world in 3D.
 * Light comes from the top right, as everywhere in Bamboo.
 */
class MountainGeometry(val width: Float, val height: Float) {
    val cx = width / 2f
    val baseR = width * 0.45f
    /** How flat the terrace ovals look (we see the mountain a little from above). */
    val flat = 0.40f
    val step = width * 0.052f
    /** Centre of the lowest terrace's wall foot. */
    val baseY = height * 0.74f

    /** Centre of terrace [level]'s flat top. */
    fun topY(level: Int): Float = baseY - step * (level + 1)

    fun radius(level: Int): Float = baseR * WorldRules.levelRadius(level)

    fun point(s: PlotSpot): Offset {
        val r = s.ring * baseR
        return Offset(cx + r * cos(s.angle), topY(s.level) + r * flat * sin(s.angle))
    }

    /** Plot size on terrace [level]: smaller higher up, where terraces are shorter. */
    fun unit(level: Int): Float = baseR * (0.055f - 0.004f * level)

    /** True when the terrace above hides this point (the back of a terrace, behind the next step up). */
    fun hidden(s: PlotSpot): Boolean {
        val above = s.level + 1
        if (above > WorldRules.LEVELS - 1) return false
        val p = point(s)
        val r = radius(above)
        val dx = p.x - cx
        if (abs(dx) >= r) return false
        val k = r * flat * sqrt(1f - (dx / r) * (dx / r))
        return p.y > topY(above) - k && p.y < topY(s.level) + k
    }
}

object MountainArt {
    private val WallDark = Color(0xFF5E4534)
    private val WallLight = Color(0xFF8A6A4F)
    private val TopDark = Color(0xFF6FB255)
    private val TopLight = Color(0xFF9BD677)
    private val Lip = Color(0xFFB7E394)
    private val StoneTop = Color(0xFFE6DDC8)
    private val StoneWall = Color(0xFFB3A588)
    private val TempleBody = Color(0xFFF6EEDC)
    private val TempleRoof = Color(0xFF9C4A3A)
    private val TempleRoofLight = Color(0xFFB85E4A)

    /**
     * Draws the mountain with [plots] reached so far on [spots] (one per plot on the mountain). [today] gets a soft
     * glow and [selected] a ring; plots still to come are faint dots along the path.
     */
    fun DrawScope.mountain(g: MountainGeometry, spots: List<PlotSpot>, plots: List<Plot>, today: Int, selected: Int) {
        // Soft shadow under the mountain.
        drawOval(
            Brush.radialGradient(listOf(Color.Black.copy(alpha = 0.16f), Color.Transparent), Offset(g.cx, g.baseY + g.step * 0.2f), g.baseR * 1.1f),
            topLeft = Offset(g.cx - g.baseR * 1.1f, g.baseY - g.baseR * g.flat * 0.6f),
            size = Size(g.baseR * 2.2f, g.baseR * g.flat * 2.2f),
        )
        for (level in 0 until WorldRules.LEVELS) terrace(g, level)
        summit(g)

        // Plots, back to front so nearer plants stand in front of farther ones.
        val order = spots.indices.filter { !g.hidden(spots[it]) }.sortedBy { g.point(spots[it]).y }
        for (i in order) {
            val s = spots[i]
            val p = g.point(s)
            val u = g.unit(s.level)
            val plot = plots.getOrNull(i)
            when {
                plot == null -> drawCircle(Color.White.copy(alpha = 0.24f), u * 0.16f, p)
                else -> {
                    if (i == today) {
                        drawOval(
                            Brush.radialGradient(listOf(Color(0xFFFFF4C2).copy(alpha = 0.85f), Color.Transparent), p, u * 1.6f),
                            topLeft = Offset(p.x - u * 1.6f, p.y - u * 1.6f * 0.6f), size = Size(u * 3.2f, u * 3.2f * 0.6f),
                        )
                    }
                    drawOval(if (plot.plants.isEmpty()) Bamboo.SoilDark.copy(alpha = 0.55f) else Bamboo.Soil, topLeft = Offset(p.x - u * 0.62f, p.y - u * 0.62f * g.flat * 1.4f), size = Size(u * 1.24f, u * 1.24f * g.flat * 1.4f))
                    plants(p, u, plot)
                }
            }
            if (i == selected) {
                drawOval(
                    Color.White, topLeft = Offset(p.x - u * 0.95f, p.y - u * 0.95f * 0.5f), size = Size(u * 1.9f, u * 0.95f),
                    style = Stroke(width = u * 0.16f),
                )
            }
        }
    }

    /** One step of the mountain: its earth wall, then its grassy top with the path ring. */
    private fun DrawScope.terrace(g: MountainGeometry, level: Int) {
        val r = g.radius(level)
        val top = g.topY(level)
        val foot = top + g.step
        val ry = r * g.flat
        val wall = Path().apply {
            moveTo(g.cx - r, top)
            lineTo(g.cx - r, foot)
            arcTo(androidx.compose.ui.geometry.Rect(g.cx - r, foot - ry, g.cx + r, foot + ry), 180f, -180f, false)
            lineTo(g.cx + r, top)
            close()
        }
        drawPath(wall, Brush.horizontalGradient(listOf(WallDark, WallLight, WallLight.copy(alpha = 0.95f)), startX = g.cx - r, endX = g.cx + r))
        val shade = 0.04f * level // higher terraces catch a little more sun
        drawOval(
            Brush.horizontalGradient(listOf(lerp(TopDark, TopLight, shade), lerp(TopLight, Lip, shade)), startX = g.cx - r, endX = g.cx + r),
            topLeft = Offset(g.cx - r, top - ry), size = Size(r * 2, ry * 2),
        )
        drawOval(Lip.copy(alpha = 0.55f), topLeft = Offset(g.cx - r, top - ry), size = Size(r * 2, ry * 2), style = Stroke(width = g.width * 0.004f))
        // The path ring where this terrace's plots sit.
        val ring = g.baseR * WorldRules.ringRadius(level)
        drawOval(
            Color.White.copy(alpha = 0.22f), topLeft = Offset(g.cx - ring, top - ring * g.flat), size = Size(ring * 2, ring * g.flat * 2),
            style = Stroke(width = g.width * 0.004f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(g.width * 0.012f, g.width * 0.012f))),
        )
    }

    /** The summit: a small stone plinth and the temple that will carry the student's likeness (Ch 5). */
    private fun DrawScope.summit(g: MountainGeometry) {
        val r = g.baseR * WorldRules.levelRadius(WorldRules.LEVELS)
        val top = g.topY(WorldRules.LEVELS - 1) - g.step * 0.55f
        val foot = top + g.step * 0.55f
        val ry = r * g.flat
        val plinth = Path().apply {
            moveTo(g.cx - r, top)
            lineTo(g.cx - r, foot)
            arcTo(androidx.compose.ui.geometry.Rect(g.cx - r, foot - ry, g.cx + r, foot + ry), 180f, -180f, false)
            lineTo(g.cx + r, top)
            close()
        }
        drawPath(plinth, Brush.horizontalGradient(listOf(StoneWall, StoneTop), startX = g.cx - r, endX = g.cx + r))
        drawOval(StoneTop, topLeft = Offset(g.cx - r, top - ry), size = Size(r * 2, ry * 2))

        val w = r * 1.05f
        val base = top
        val bodyH = w * 0.42f
        drawRect(Brush.horizontalGradient(listOf(Color(0xFFE3D7BE), TempleBody), startX = g.cx - w * 0.36f, endX = g.cx + w * 0.36f),
            topLeft = Offset(g.cx - w * 0.36f, base - bodyH), size = Size(w * 0.72f, bodyH))
        drawRect(Color(0xFF6B4A35), topLeft = Offset(g.cx - w * 0.08f, base - bodyH * 0.62f), size = Size(w * 0.16f, bodyH * 0.62f))
        roof(g.cx, base - bodyH, w * 1.0f, w * 0.2f)
        val upperH = w * 0.26f
        drawRect(TempleBody, topLeft = Offset(g.cx - w * 0.22f, base - bodyH - w * 0.2f - upperH), size = Size(w * 0.44f, upperH))
        roof(g.cx, base - bodyH - w * 0.2f - upperH, w * 0.68f, w * 0.16f)
        drawCircle(Bamboo.Gold, w * 0.045f, Offset(g.cx, base - bodyH - w * 0.36f - upperH - w * 0.05f))
    }

    /** A pagoda roof whose eaves turn up at the ends. */
    private fun DrawScope.roof(cx: Float, bottom: Float, w: Float, h: Float) {
        val p = Path().apply {
            moveTo(cx - w / 2, bottom - h * 0.15f)
            quadraticTo(cx - w * 0.3f, bottom, cx - w * 0.22f, bottom)
            lineTo(cx + w * 0.22f, bottom)
            quadraticTo(cx + w * 0.3f, bottom, cx + w / 2, bottom - h * 0.15f)
            lineTo(cx + w * 0.16f, bottom - h)
            lineTo(cx - w * 0.16f, bottom - h)
            close()
        }
        drawPath(p, Brush.horizontalGradient(listOf(TempleRoof, TempleRoofLight), startX = cx - w / 2, endX = cx + w / 2))
    }

    /** A plot's plants, tiny: the Mother Bamboo tall in the middle, baby shoots around it. */
    private fun DrawScope.plants(p: Offset, u: Float, plot: Plot) {
        val shown = plot.plants.take(7)
        shown.filter { !it.mother }.forEachIndexed { i, plant ->
            val side = if (i % 2 == 0) -1f else 1f
            val x = p.x + side * u * (0.28f + 0.18f * (i / 2))
            stalk(Offset(x, p.y + u * 0.05f), u * (1.05f + 0.12f * (i % 3)), u * 0.16f, PlantTone.of(plant.variety), leaves = 1)
        }
        shown.firstOrNull { it.mother }?.let { stalk(Offset(p.x, p.y), u * 2.1f, u * 0.22f, PlantTone.of(it.variety), leaves = 2) }
    }

    private fun DrawScope.stalk(base: Offset, h: Float, w: Float, tone: PlantTone, leaves: Int) {
        drawLine(tone.culm, base, Offset(base.x, base.y - h), strokeWidth = w, cap = StrokeCap.Round)
        for (l in 0 until leaves) {
            val y = base.y - h * (0.62f + 0.25f * l)
            val dir = if (l % 2 == 0) 1f else -1f
            val leaf = Path().apply {
                moveTo(base.x, y)
                quadraticTo(base.x + dir * w * 2.2f, y - w * 1.8f, base.x + dir * w * 3.6f, y - w * 1.2f)
                quadraticTo(base.x + dir * w * 1.8f, y - w * 0.2f, base.x, y)
                close()
            }
            drawPath(leaf, tone.leaf)
        }
    }

    private fun lerp(a: Color, b: Color, t: Float): Color = androidx.compose.ui.graphics.lerp(a, b, t.coerceIn(0f, 1f))

    /** The plot nearest to a tap, among plots reached so far and not hidden; null if none is close enough. */
    fun nearest(g: MountainGeometry, spots: List<PlotSpot>, reached: Int, tap: Offset, maxDistance: Float): Int? =
        spots.indices.filter { it <= reached && !g.hidden(spots[it]) }
            .minByOrNull { (g.point(spots[it]) - tap).getDistance() }
            ?.takeIf { (g.point(spots[it]) - tap).getDistance() <= maxDistance }
}
