package com.riziuzi.bamboo.ui

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.riziuzi.bamboo.world.DayClimate
import com.riziuzi.bamboo.world.Plot
import com.riziuzi.bamboo.world.PlotSpot
import com.riziuzi.bamboo.world.Weather
import com.riziuzi.bamboo.world.WorldRules
import kotlin.math.abs
import kotlin.math.PI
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

    // Weather (handbook Ch 5): fair sun, rain clouds and a cool moon; frost, dry turf and heat haze when habits slip.
    private val SunCore = Color(0xFFFFD54F)
    private val SunGlow = Color(0xFFFFF0B0)
    private val CloudWhite = Color(0xFFFDFEFE)
    private val CloudGrey = Color(0xFFCAD4DC)
    private val RainBlue = Color(0xFF6FA8DC)
    private val FrostSky = Color(0xFFD6E8F5)
    private val Snow = Color(0xFFF8FBFF)
    private val DryTurf = Color(0xFFC9A04E)
    private val Heat = Color(0xFFFFB36B)
    private val Shimmer = Color(0xFFFF9A4D)
    private val MoonCool = Color(0xFFFFFFFF)
    private val MoonWarm = Color(0xFFFFE0A3)

    /**
     * Draws the mountain with [plots] reached so far on [spots] (one per plot on the mountain). [today] gets a soft
     * glow and [selected] a ring; plots still to come are faint dots along the path.
     */
    fun DrawScope.mountain(
        g: MountainGeometry,
        spots: List<PlotSpot>,
        plots: List<Plot>,
        today: Int,
        selected: Int,
        weather: DayClimate? = null,
        seed: Long = 0L,
    ) {
        weather?.let { skyBehind(g, it) }
        // Soft shadow under the mountain.
        drawOval(
            Brush.radialGradient(listOf(Color.Black.copy(alpha = 0.16f), Color.Transparent), Offset(g.cx, g.baseY + g.step * 0.2f), g.baseR * 1.1f),
            topLeft = Offset(g.cx - g.baseR * 1.1f, g.baseY - g.baseR * g.flat * 0.6f),
            size = Size(g.baseR * 2.2f, g.baseR * g.flat * 2.2f),
        )
        for (level in 0 until WorldRules.LEVELS) terrace(g, level, weather)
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
        weather?.let { skyInFront(g, it, seed) }
    }

    /** One step of the mountain: its earth wall, then its grassy top with the path ring. */
    private fun DrawScope.terrace(g: MountainGeometry, level: Int, weather: DayClimate?) {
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
        if (weather != null) {
            // Drought dries the grass a little more for each missed day; frost lies on the back of every terrace.
            if (weather.rain.disaster) {
                drawOval(DryTurf.copy(alpha = 0.16f + 0.09f * (weather.stress.dry - 1)), topLeft = Offset(g.cx - r, top - ry), size = Size(r * 2, ry * 2))
            }
            if (weather.sun.disaster) {
                val a = 0.42f + 0.16f * (weather.stress.cold - 1)
                drawOval(Snow.copy(alpha = a), topLeft = Offset(g.cx - r * 0.96f, top - ry), size = Size(r * 1.92f, ry * 1.55f))
            }
        }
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

    /** The sky behind the mountain: heat haze, a frosty sky, the sun (or grey cloud), the moon and the rain cloud. */
    private fun DrawScope.skyBehind(g: MountainGeometry, c: DayClimate) {
        val w = g.width
        val h = g.height
        if (c.cool.disaster) {
            val a = 0.30f + 0.10f * (c.stress.heat - 1)
            drawRect(Brush.radialGradient(listOf(Heat.copy(alpha = a), Color.Transparent), Offset(w * 0.5f, 0f), w * 0.9f))
        }
        if (c.sun.disaster) {
            val a = 0.55f + 0.10f * (c.stress.cold - 1)
            drawRect(Brush.verticalGradient(listOf(FrostSky.copy(alpha = a), Color.Transparent), startY = 0f, endY = h * 0.6f))
        }
        val sun = Offset(w * 0.84f, h * 0.15f)
        val sr = w * 0.05f
        when {
            c.sun == Weather.SUNNY || c.sun == Weather.CLOUDY -> {
                drawCircle(Brush.radialGradient(listOf(SunGlow.copy(alpha = 0.75f), Color.Transparent), sun, w * 0.30f), w * 0.30f, sun)
                drawCircle(SunCore, sr, sun)
                if (c.sun == Weather.SUNNY) {
                    for (k in 0 until 8) {
                        val a = (k * PI / 4 + PI / 8).toFloat()
                        drawLine(
                            SunCore.copy(alpha = 0.85f),
                            Offset(sun.x + cos(a) * sr * 1.35f, sun.y + sin(a) * sr * 1.35f),
                            Offset(sun.x + cos(a) * sr * 1.85f, sun.y + sin(a) * sr * 1.85f),
                            strokeWidth = w * 0.008f, cap = StrokeCap.Round,
                        )
                    }
                } else {
                    cloud(Offset(sun.x - w * 0.03f, sun.y + w * 0.012f), w * 0.055f, CloudWhite)
                }
            }
            c.sun.disaster -> cloud(sun, w * 0.06f, CloudGrey)
        }
        when (c.cool) {
            Weather.COOL_NIGHT -> moon(Offset(w * 0.08f, h * 0.11f), w * 0.03f, MoonCool)
            Weather.WARM_NIGHT -> moon(Offset(w * 0.08f, h * 0.11f), w * 0.03f, MoonWarm)
            else -> Unit
        }
        when (c.rain) {
            Weather.RAIN -> cloud(Offset(w * 0.25f, h * 0.12f), w * 0.07f, CloudWhite)
            Weather.DRIZZLE -> cloud(Offset(w * 0.25f, h * 0.11f), w * 0.055f, CloudWhite)
            else -> Unit
        }
    }

    /** In front of the mountain: rain falling from its cloud, snowflakes, and heat shimmer. Same places every time for a world. */
    private fun DrawScope.skyInFront(g: MountainGeometry, c: DayClimate, seed: Long) {
        val w = g.width
        val h = g.height
        val rnd = kotlin.random.Random(seed xor 0x5EEDL)
        if (c.rain == Weather.RAIN || c.rain == Weather.DRIZZLE) {
            val heavy = c.rain == Weather.RAIN
            val s = if (heavy) w * 0.07f else w * 0.055f
            val len = w * (if (heavy) 0.045f else 0.03f)
            val cx = w * 0.25f
            val top = h * 0.12f + 0.6f * s
            repeat(if (heavy) 18 else 7) {
                val x = cx + (rnd.nextFloat() * 1.8f - 0.9f) * s
                val y = top + rnd.nextFloat() * (h * 0.44f - top)
                drawLine(
                    RainBlue.copy(alpha = if (heavy) 0.6f else 0.45f), Offset(x, y), Offset(x - len * 0.25f, y + len),
                    strokeWidth = w * 0.005f, cap = StrokeCap.Round,
                )
            }
        }
        if (c.sun.disaster) {
            repeat(8 + 8 * c.stress.cold.coerceIn(1, 3)) {
                val x = rnd.nextFloat() * w
                val y = rnd.nextFloat() * h * 0.85f
                drawCircle(Color.White.copy(alpha = 0.88f), w * (0.004f + 0.004f * rnd.nextFloat()), Offset(x, y))
            }
        }
        if (c.cool.disaster) {
            val lines = c.stress.heat.coerceIn(1, 3)
            for ((hx, hy) in listOf(0.17f to 0.40f, 0.83f to 0.42f, 0.5f to 0.05f)) {
                for (j in 0 until lines) {
                    val p = Path()
                    for (t in 0..20) {
                        val x = w * hx - w * 0.05f + t * w * 0.1f / 20f
                        val y = h * hy + j * w * 0.014f + sin(t / 20f * 2f * PI.toFloat() * 1.5f) * w * 0.006f
                        if (t == 0) p.moveTo(x, y) else p.lineTo(x, y)
                    }
                    drawPath(p, Shimmer.copy(alpha = 0.5f), style = Stroke(width = w * 0.005f, cap = StrokeCap.Round))
                }
            }
        }
    }

    /** A soft round cloud centred on [c], [s] wide on each side. */
    private fun DrawScope.cloud(c: Offset, s: Float, color: Color) {
        drawCircle(color, s * 0.45f, Offset(c.x - s * 0.6f, c.y + s * 0.1f))
        drawCircle(color, s * 0.6f, Offset(c.x, c.y - s * 0.15f))
        drawCircle(color, s * 0.42f, Offset(c.x + s * 0.6f, c.y + s * 0.1f))
        drawRoundRect(color, topLeft = Offset(c.x - s, c.y), size = Size(2 * s, 0.5f * s), cornerRadius = CornerRadius(0.25f * s))
    }

    /** A crescent moon: a circle with a bite taken out of its right side. */
    private fun DrawScope.moon(c: Offset, r: Float, color: Color) {
        val outer = Path().apply { addOval(Rect(c, r)) }
        val bite = Path().apply { addOval(Rect(Offset(c.x + r * 0.55f, c.y - r * 0.2f), r)) }
        drawPath(Path().apply { op(outer, bite, PathOperation.Difference) }, color)
    }

    private fun lerp(a: Color, b: Color, t: Float): Color = androidx.compose.ui.graphics.lerp(a, b, t.coerceIn(0f, 1f))

    /** The plot nearest to a tap, among plots reached so far and not hidden; null if none is close enough. */
    fun nearest(g: MountainGeometry, spots: List<PlotSpot>, reached: Int, tap: Offset, maxDistance: Float): Int? =
        spots.indices.filter { it <= reached && !g.hidden(spots[it]) }
            .minByOrNull { (g.point(spots[it]) - tap).getDistance() }
            ?.takeIf { (g.point(spots[it]) - tap).getDistance() <= maxDistance }
}

/** Small weather icons for the cards: one look per weather, drawn to fit a square. */
object WeatherGlyph {
    private val Sun = Color(0xFFF2B83A)
    private val CloudLine = Color(0xFFB7C3CC)
    private val Rain = Color(0xFF4A90D9)
    private val Drizzle = Color(0xFF9CC3EA)
    private val NightCool = Color(0xFF5A7FB0)
    private val NightWarm = Color(0xFFE0A84B)
    private val Calm = Color(0xFFC8CFCB)
    private val Frost = listOf(Color(0xFF8DB7D9), Color(0xFF5E93C2), Color(0xFF2F6CA8))
    private val Dry = listOf(Color(0xFFC9A04E), Color(0xFFA8772F), Color(0xFF7E5622))
    private val Hot = listOf(Color(0xFFF2A541), Color(0xFFE8743B), Color(0xFFD2453C))

    fun DrawScope.glyph(w: Weather) {
        val s = size.minDimension
        val c = center
        when (w) {
            Weather.SUNNY -> sun(c, s, Sun)
            Weather.CLOUDY -> {
                drawCircle(Sun, s * 0.17f, Offset(c.x + s * 0.12f, c.y - s * 0.1f))
                puff(Offset(c.x - s * 0.04f, c.y + s * 0.1f), s * 0.26f, CloudLine)
            }
            Weather.FROST, Weather.HARD_FROST, Weather.DEEP_FREEZE -> {
                val col = Frost[w.ordinal - Weather.FROST.ordinal]
                for (k in 0 until 3) {
                    val a = (k * PI / 3 + PI / 2).toFloat()
                    val d = Offset(cos(a) * s * 0.36f, sin(a) * s * 0.36f)
                    drawLine(col, c - d, c + d, strokeWidth = s * 0.09f, cap = StrokeCap.Round)
                }
            }
            Weather.RAIN -> drop(c, s, Rain, filled = true)
            Weather.DRIZZLE -> drop(c, s * 0.8f, Drizzle, filled = true)
            Weather.DROUGHT, Weather.FAMINE, Weather.DISEASE -> {
                val col = Dry[w.ordinal - Weather.DROUGHT.ordinal]
                drop(c, s, col, filled = false)
                drawLine(col, Offset(c.x - s * 0.08f, c.y - s * 0.02f), Offset(c.x + s * 0.06f, c.y + s * 0.14f), strokeWidth = s * 0.07f, cap = StrokeCap.Round)
            }
            Weather.COOL_NIGHT -> crescent(c, s * 0.34f, NightCool)
            Weather.WARM_NIGHT -> crescent(c, s * 0.34f, NightWarm)
            Weather.ENDLESS_SUN, Weather.HEATWAVE, Weather.SEVERE_HEAT -> sun(c, s, Hot[w.ordinal - Weather.ENDLESS_SUN.ordinal])
            Weather.CALM -> drawCircle(Calm, s * 0.16f, c, style = Stroke(width = s * 0.08f))
        }
    }

    private fun DrawScope.sun(c: Offset, s: Float, col: Color) {
        val r = s * 0.2f
        drawCircle(col, r, c)
        for (k in 0 until 8) {
            val a = (k * PI / 4).toFloat()
            drawLine(col, Offset(c.x + cos(a) * r * 1.45f, c.y + sin(a) * r * 1.45f), Offset(c.x + cos(a) * r * 2.1f, c.y + sin(a) * r * 2.1f), strokeWidth = s * 0.07f, cap = StrokeCap.Round)
        }
    }

    private fun DrawScope.puff(c: Offset, s: Float, col: Color) {
        drawCircle(col, s * 0.42f, Offset(c.x - s * 0.5f, c.y + s * 0.12f))
        drawCircle(col, s * 0.58f, Offset(c.x + s * 0.05f, c.y - s * 0.1f))
        drawCircle(col, s * 0.4f, Offset(c.x + s * 0.6f, c.y + s * 0.14f))
        drawRoundRect(col, topLeft = Offset(c.x - s * 0.9f, c.y + s * 0.05f), size = Size(s * 1.9f, s * 0.48f), cornerRadius = CornerRadius(s * 0.24f))
    }

    private fun DrawScope.drop(c: Offset, s: Float, col: Color, filled: Boolean) {
        val tip = Offset(c.x, c.y - s * 0.38f)
        val r = s * 0.22f
        val b = Offset(c.x, c.y + s * 0.12f)
        val p = Path().apply {
            moveTo(tip.x, tip.y)
            cubicTo(c.x + s * 0.05f, tip.y + s * 0.16f, b.x + r, b.y - r * 0.9f, b.x + r, b.y)
            arcTo(Rect(b, r), 0f, 180f, false)
            cubicTo(b.x - r, b.y - r * 0.9f, c.x - s * 0.05f, tip.y + s * 0.16f, tip.x, tip.y)
            close()
        }
        if (filled) drawPath(p, col) else drawPath(p, col, style = Stroke(width = s * 0.08f))
    }

    private fun DrawScope.crescent(c: Offset, r: Float, col: Color) {
        val outer = Path().apply { addOval(Rect(c, r)) }
        val bite = Path().apply { addOval(Rect(Offset(c.x + r * 0.6f, c.y - r * 0.25f), r * 0.95f)) }
        drawPath(Path().apply { op(outer, bite, PathOperation.Difference) }, col)
    }
}
