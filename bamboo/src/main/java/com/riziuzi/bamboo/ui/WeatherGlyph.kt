package com.riziuzi.bamboo.ui

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.riziuzi.bamboo.world.Weather
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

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
