package com.riziuzi.bamboo.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.draw.DrawResult
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.riziuzi.bamboo.ui.lanterns.skyAt

/*
 * Round 15, Schedule look 1 (your close, "Windows into the day"): with nothing planned, the page is frosted rice paper
 * over the home's sky as it is now. Three windows are cut through it at a morning, an afternoon and a night hour, and
 * each shows the sky at its own hour, so you see the light of each part of the day before it is planned. A tap on a
 * window adds a block at its hour. With the Woven background the windows are cut into the weave instead.
 */

/** The three windows' hours: 7:00 am, 2:00 pm and 10:30 pm. */
internal val WINDOW_MIN = listOf(7 * 60, 14 * 60, 22 * 60 + 30)
private val WINDOW_H = listOf(96.dp, 60.dp, 60.dp)

/** The empty Schedule's page: frosted paper tinted by the sky at [minute], with grain and fibres (or the weave). */
internal fun Modifier.windowsPage(minute: Float): Modifier = composed {
    if (Backdrop.woven) return@composed backdrop()
    val night = AppLook.night
    val paper = if (night) Color.Black else Color(0xFFF4F7F2)
    val build: CacheDrawScope.() -> DrawResult = remember(minute.toInt() / 15, night) {
        {
            val bmp = ImageBitmap(size.width.toInt().coerceAtLeast(1), size.height.toInt().coerceAtLeast(1))
            CanvasDrawScope().draw(this, layoutDirection, androidx.compose.ui.graphics.Canvas(bmp), size) {
                val (t, b) = skyAt(minute)
                drawRect(Brush.verticalGradient(listOf(lerp(paper, t, 0.3f), lerp(paper, b, 0.3f))))
                grain(0.22f)
                fibres(if (night) Color.White else Color(0xFF6B5E4A), 340, 11)
            }
            onDrawBehind { drawImage(bmp) }
        }
    }
    background(paper).drawWithCache(build)
}

/** Where the rows sit: the first row's line [top], then every [gap]. */
private class WindowRows(val top: Dp, val gap: Dp) {
    fun y(i: Int) = top + gap * i

    /** Where minute [m] sits down the page, between the windows (so now stays true to them). */
    fun yOf(m: Float): Dp {
        val ys = listOf(top - 50.dp, y(0), y(1), y(2), y(2) + 70.dp)
        val ms = listOf(360f, WINDOW_MIN[0].toFloat(), WINDOW_MIN[1].toFloat(), WINDOW_MIN[2].toFloat(), 1440f)
        if (m < ms[0]) return ys[0]
        for (k in 0 until ms.size - 1) if (m <= ms[k + 1]) {
            val t = ((m - ms[k]) / (ms[k + 1] - ms[k])).coerceIn(0f, 1f)
            return ys[k] + (ys[k + 1] - ys[k]) * t
        }
        return ys.last()
    }
}

/**
 * The empty day: a faint rail with a dashed ring at each window's hour, the three windows, and now as a coral line.
 * [onAdd] gets the tapped window's hour (minutes from midnight).
 */
@Composable
internal fun WindowsDay(minute: Float, onAdd: (Int) -> Unit) {
    val night = AppLook.night
    val ink = Bamboo.Ink
    BoxWithConstraints(Modifier.fillMaxSize().testTag("schedule-empty")) {
        val gap = ((maxHeight - 80.dp - 36.dp - 110.dp) / 2).coerceIn(110.dp, 190.dp)
        val rows = WindowRows(80.dp, gap)
        // The rail.
        Box(Modifier.offset(x = 85.dp, y = rows.top - 40.dp).width(2.dp).height(gap * 2 + 140.dp).drawBehind {
            drawRect(Brush.verticalGradient(listOf(ink.copy(alpha = 0f), ink.copy(alpha = 0.2f), ink.copy(alpha = 0.2f), ink.copy(alpha = 0f))))
        })
        WINDOW_MIN.forEachIndexed { i, m ->
            val y = rows.y(i)
            Text(
                com.riziuzi.bamboo.plan.DayPlan.label(m), fontSize = 10.5.sp, color = ink.copy(alpha = if (night) 0.7f else 0.5f),
                modifier = Modifier.offset(x = 14.dp, y = y - 7.dp),
            )
            Canvas(Modifier.offset(x = 77.dp, y = y - 9.dp).size(18.dp)) {
                drawCircle(ink.copy(alpha = if (night) 0.55f else 0.3f), style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 5f))))
            }
            Window(
                i, night,
                Modifier.fillMaxWidth().padding(start = 106.dp, end = 24.dp).offset(y = y - 24.dp).height(WINDOW_H[i])
                    .clip(RoundedCornerShape(16.dp)).clickable { onAdd(m) }.testTag("schedule-window-$i"),
            )
        }
        // Now.
        val nowCol = if (night) Color(0xFFFF9A8E) else Color(0xFFE0675C)
        Row(Modifier.offset(x = 72.dp, y = rows.yOf(minute) - 4.dp).fillMaxWidth().padding(end = 24.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.offset(x = 10.dp).size(8.dp).clip(CircleShape).background(nowCol))
            Box(Modifier.offset(x = 10.dp).weight(1f).height(1.2.dp).background(nowCol.copy(alpha = 0.8f)))
        }
    }
}

/** One window: the home's sky at its hour (a low sun, a high sun, or stars), and a ghost of a block in it. */
@Composable
private fun Window(i: Int, night: Boolean, modifier: Modifier) {
    val (t, b) = skyAt(WINDOW_MIN[i].toFloat())
    val dark = lerp(t, b, 0.5f).luminance() < 0.4f
    val ink = if (dark) Color.White else Color(0xFF1E2B26)
    Box(modifier) {
        Canvas(Modifier.fillMaxSize()) {
            drawRect(Brush.verticalGradient(listOf(t, b)))
            when (i) {
                0 -> {
                    val c = Offset(size.width * 0.86f, size.height * 0.95f)
                    drawCircle(Brush.radialGradient(listOf(Color(0xFFFFF1C9), Color(0x00FFF1C9)), c, 48.dp.toPx()), 48.dp.toPx(), c)
                }
                1 -> drawCircle(Color(0xFFFFF6DA).copy(alpha = 0.9f), 9.dp.toPx(), Offset(size.width * 0.84f, size.height * 0.3f))
                else -> listOf(0.62f to 0.3f, 0.78f to 0.62f, 0.9f to 0.25f, 0.7f to 0.8f).forEach { (x, y) ->
                    drawCircle(Color.White.copy(alpha = 0.8f), 1.3.dp.toPx(), Offset(size.width * x, size.height * y))
                }
            }
            // At night the windows glow less, so they don't shout on the black page.
            if (night) drawRect(Color.Black.copy(alpha = 0.18f))
            drawRoundRect(Color.White.copy(alpha = 0.55f), cornerRadius = CornerRadius(16.dp.toPx()), style = Stroke(1.dp.toPx()))
        }
        WindowGlyph(i, ink.copy(alpha = if (dark) 0.75f else 0.45f), Modifier.offset(x = 14.dp, y = 16.dp))
        val bar = ink.copy(alpha = if (dark) 0.28f else 0.11f)
        Column(Modifier.offset(x = 40.dp, y = 18.dp)) {
            Box(Modifier.size(96.dp, 8.dp).clip(RoundedCornerShape(4.dp)).background(bar))
            Spacer(Modifier.height(8.dp))
            Box(Modifier.size(60.dp, 7.dp).clip(RoundedCornerShape(4.dp)).background(bar))
            if (i == 0) {
                Spacer(Modifier.height(16.dp)); Box(Modifier.size(150.dp, 7.dp).clip(RoundedCornerShape(4.dp)).background(bar))
                Spacer(Modifier.height(8.dp)); Box(Modifier.size(110.dp, 7.dp).clip(RoundedCornerShape(4.dp)).background(bar))
            }
        }
    }
}

/** A sprout for the morning, a crescent for the nap and the night. */
@Composable
private fun WindowGlyph(i: Int, ink: Color, modifier: Modifier) = Canvas(modifier.size(18.dp)) {
    val u = size.width / 18f
    if (i == 0) {
        drawLine(ink, Offset(9 * u, 17 * u), Offset(9 * u, 7 * u), 1.6f * u, StrokeCap.Round)
        drawPath(Path().apply { moveTo(9 * u, 10 * u); cubicTo(6 * u, 4 * u, 1 * u, 5 * u, 1 * u, 7 * u); cubicTo(4 * u, 11 * u, 7 * u, 11 * u, 9 * u, 10 * u) }, ink)
        drawPath(Path().apply { moveTo(9 * u, 7 * u); cubicTo(12 * u, 1 * u, 17 * u, 1 * u, 17 * u, 3 * u); cubicTo(14 * u, 7 * u, 11 * u, 8 * u, 9 * u, 7 * u) }, ink)
    } else {
        val r = if (i == 1) 5.5f * u else 7f * u
        val disc = Path().apply { addOval(Rect(Offset(9 * u, 9 * u), r)) }
        val bite = Path().apply { addOval(Rect(Offset(9 * u + r * 0.55f, 9 * u - r * 0.45f), r)) }
        drawPath(Path().apply { op(disc, bite, PathOperation.Difference) }, ink)
    }
}

@androidx.compose.ui.tooling.preview.Preview(widthDp = 400, heightDp = 780)
@Composable
private fun WindowsDayPreview() {
    Box(Modifier.fillMaxSize().windowsPage(750f)) { WindowsDay(750f) {} }
}

@androidx.compose.ui.tooling.preview.Preview(widthDp = 400, heightDp = 780)
@Composable
private fun WindowsDayDawnPreview() {
    Box(Modifier.fillMaxSize().windowsPage(380f)) { WindowsDay(380f) {} }
}
