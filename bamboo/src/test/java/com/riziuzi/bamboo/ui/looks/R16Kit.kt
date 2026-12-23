package com.riziuzi.bamboo.ui.looks

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.riziuzi.bamboo.ui.AppLook
import com.riziuzi.bamboo.ui.TabularDigits

/*
 * Round 16 design kit: small pieces shared by the night screen, app blocking, onboarding and Schedule looks.
 * Everything here is test-only: these screens are drawn to be filmed for the design pages, not shipped.
 */

internal val night get() = AppLook.night

/** One line of text, the app's font. */
@Composable
internal fun T(
    s: String, size: TextUnit, color: Color, weight: FontWeight = FontWeight.Normal, modifier: Modifier = Modifier,
    align: TextAlign? = null, italic: Boolean = false, serif: Boolean = false, digits: Boolean = false, line: TextUnit = TextUnit.Unspecified,
) = Text(
    s, modifier, color = color, fontSize = size, fontWeight = weight, textAlign = align, lineHeight = line,
    fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal,
    fontFamily = if (serif) FontFamily.Serif else null,
    style = if (digits) TabularDigits else androidx.compose.material3.LocalTextStyle.current,
)

/** The status bar's place and a phone-sized page. */
@Composable
internal fun Page(bg: Modifier, content: @Composable BoxScope.() -> Unit) =
    Box(Modifier.fillMaxSize().then(bg)) { Box(Modifier.fillMaxSize().padding(top = 28.dp)) { content() } }

/** A sun half risen over a line: "end the night" (in place of the ✕ that read as nothing). */
internal fun DrawScope.sunUp(c: Offset, r: Float, color: Color, w: Float) {
    drawLine(color, Offset(c.x - r * 1.6f, c.y), Offset(c.x + r * 1.6f, c.y), w, cap = StrokeCap.Round)
    drawArc(color, 180f, 180f, false, Offset(c.x - r, c.y - r), androidx.compose.ui.geometry.Size(2 * r, 2 * r), style = Stroke(w, cap = StrokeCap.Round))
    for (k in 0..4) {
        val a = Math.toRadians(180.0 + 22.5 + k * 33.75).toFloat()
        val d = Offset(kotlin.math.cos(a), kotlin.math.sin(a))
        drawLine(color, c + d * (r * 1.35f), c + d * (r * 1.75f), w * 0.8f, cap = StrokeCap.Round)
    }
}

/** The hold control: a ring (part filled while held) around the rising sun, with "hold" under it. */
@Composable
internal fun HoldSun(color: Color, modifier: Modifier = Modifier, label: String = "hold to end", fill: Float = 0f, size: Dp = 58.dp) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(Modifier.size(size)) {
            val r = this.size.minDimension / 2f - 2.dp.toPx()
            drawCircle(color.copy(alpha = 0.10f), r)
            drawCircle(color.copy(alpha = 0.35f), r, style = Stroke(1.4.dp.toPx()))
            if (fill > 0f) drawArc(color, -90f, 360f * fill, false, Offset(center.x - r, center.y - r), androidx.compose.ui.geometry.Size(2 * r, 2 * r), style = Stroke(2.6.dp.toPx(), cap = StrokeCap.Round))
            sunUp(center + Offset(0f, r * 0.22f), r * 0.34f, color.copy(alpha = 0.9f), 1.8.dp.toPx())
        }
        Spacer(Modifier.height(6.dp))
        T(label, 11.sp, color.copy(alpha = 0.6f))
    }
}

/** A phone glyph with ×n: how often it was picked up tonight. */
@Composable
internal fun PickUpsChip(n: Int, color: Color, modifier: Modifier = Modifier) {
    Row(modifier.clip(RoundedCornerShape(50)).background(color.copy(alpha = 0.10f)).padding(horizontal = 11.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(9.dp, 14.dp)) {
            drawRoundRect(color.copy(alpha = 0.8f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(2.dp.toPx()), style = Stroke(1.3.dp.toPx()))
        }
        Spacer(Modifier.width(5.dp))
        T("×$n", 12.sp, color.copy(alpha = 0.8f))
    }
}

/** A letter app icon (no real logos): a rounded square in [color] with the first letter. */
@Composable
internal fun AppIcon(letter: String, color: Color, size: Dp = 56.dp, grey: Boolean = false, modifier: Modifier = Modifier) {
    val c = if (grey) Color(0xFF9AA09C) else color
    Box(
        modifier.size(size).clip(RoundedCornerShape(size * 0.27f))
            .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(c, androidx.compose.ui.graphics.lerp(c, Color.Black, 0.28f)))),
        contentAlignment = Alignment.Center,
    ) { T(letter, (size.value * 0.42f).sp, Color.White, FontWeight.Medium) }
}

/** A rounded button: filled ([solid]) or an outline. */
@Composable
internal fun Btn(s: String, color: Color, ink: Color, modifier: Modifier = Modifier, solid: Boolean = true) {
    Box(
        modifier.height(50.dp).clip(RoundedCornerShape(25.dp))
            .let { if (solid) it.background(color) else it.border(1.4.dp, color, RoundedCornerShape(25.dp)) }
            .padding(horizontal = 22.dp),
        contentAlignment = Alignment.Center,
    ) { T(s, 15.sp, ink, FontWeight.Medium) }
}

/** Progress dots: [n] of them, the [at]th long. */
@Composable
internal fun Dots(n: Int, at: Int, on: Color, off: Color, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        repeat(n) { k ->
            Box(Modifier.padding(horizontal = 3.dp).height(7.dp).width(if (k == at) 22.dp else 7.dp).clip(CircleShape).background(if (k <= at) on else off))
        }
    }
}

/** A small seeded random, so every frame draws the same stars. */
internal class Seed(seed: Long) {
    private val r = java.util.Random(seed)
    fun f() = r.nextFloat()
}

/** A crescent moon, lit from the right. */
internal fun DrawScope.moon(c: Offset, r: Float, color: Color, bg: Color) {
    drawCircle(color, r, c)
    drawCircle(bg, r * 0.86f, c + Offset(-r * 0.42f, -r * 0.18f))
}

/** A bamboo culm in silhouette: segments with nodes, and a few leaves near the top. */
internal fun DrawScope.culm(x: Float, top: Float, bottom: Float, w: Float, color: Color, lean: Float = 0f, leaves: Int = 5) {
    val segs = 7
    val h = (bottom - top) / segs
    for (k in 0 until segs) {
        val y0 = bottom - k * h
        val y1 = y0 - h + w * 0.3f
        val x0 = x + lean * (bottom - y0) / (bottom - top)
        val x1 = x + lean * (bottom - y1) / (bottom - top)
        drawLine(color, Offset(x0, y0), Offset(x1, y1), w * (1f - k * 0.06f), cap = StrokeCap.Butt)
        drawLine(color, Offset(x1 - w * 0.75f, y1), Offset(x1 + w * 0.75f, y1), w * 0.28f, cap = StrokeCap.Round)
    }
    val s = Seed(x.toLong())
    repeat(leaves) { k ->
        val y = top + h * (0.4f + k * 0.55f)
        val xx = x + lean * (bottom - y) / (bottom - top)
        val dir = if (k % 2 == 0) 1f else -1f
        val len = w * (7f + s.f() * 3f)
        val p = Path().apply {
            moveTo(xx, y)
            quadraticTo(xx + dir * len * 0.5f, y - len * 0.18f, xx + dir * len, y + len * 0.22f)
            quadraticTo(xx + dir * len * 0.5f, y + len * 0.08f, xx, y)
        }
        drawPath(p, color)
    }
}
