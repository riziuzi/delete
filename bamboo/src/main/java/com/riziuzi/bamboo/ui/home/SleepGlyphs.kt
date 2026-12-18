package com.riziuzi.bamboo.ui.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Text
import com.riziuzi.bamboo.ui.Bamboo
import com.riziuzi.bamboo.ui.Motion
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// The night's small symbols (round 3, "Nap and sleep"): drawn, not written.

private fun ease(t: Float): Float = if (t < 0.5f) 4 * t * t * t else 1 - Math.pow((-2.0 * t + 2), 3.0).toFloat() / 2
private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t
private fun clamp01(v: Float) = v.coerceIn(0f, 1f)

/** Seconds since the glyph appeared, looping every [period] s (still at [still] when motion is calm). */
@Composable
private fun loopSeconds(period: Float, still: Float = 0f): Float {
    if (Motion.calm) return still
    val t = rememberInfiniteTransition(label = "glyph")
    val v by t.animateFloat(0f, period, infiniteRepeatable(tween((period * 1000).toInt(), easing = LinearEasing), RepeatMode.Restart), label = "t")
    return v
}

/** A crescent moon: a disc with a smaller disc cut out of its upper right. */
fun DrawScope.crescent(c: Offset, r: Float, color: Color) {
    drawCircle(color, r, c)
    drawCircle(Color.Black, r * 0.82f, Offset(c.x + r * 0.5f, c.y - r * 0.35f), blendMode = BlendMode.DstOut)
}

@Composable
fun MoonGlyph(size: Dp, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size).graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
        crescent(center, this.size.minDimension * 0.42f, color)
    }
}

/** "zZ": a big z and a small one, raised. */
@Composable
fun ZzGlyph(size: Dp, color: Color, modifier: Modifier = Modifier) {
    Box(modifier.size(size)) {
        Text("z", color = color, fontSize = (size.value * 0.62f).sp, modifier = Modifier.align(Alignment.BottomStart).padding(start = (size.value * 0.12f).dp), style = TextStyle(lineHeight = (size.value * 0.62f).sp))
        Text("z", color = color, fontSize = (size.value * 0.44f).sp, modifier = Modifier.align(Alignment.TopEnd).padding(end = (size.value * 0.1f).dp), style = TextStyle(lineHeight = (size.value * 0.44f).sp))
    }
}

/** How far down a push-up is at [t] s: up, a smooth way down, a beat at the bottom, back up (1.6 s). */
fun pushDepth(t: Float): Float {
    val c = t % 1.6f
    return when {
        c < 0.25f -> 0f
        c < 0.75f -> ease((c - 0.25f) / 0.5f)
        c < 0.95f -> 1f
        else -> 1f - ease(clamp01((c - 0.95f) / 0.5f))
    }
}

/** A side-view push-up: a straight plank from the feet to the shoulders, the arm bending at [k] (0 up, 1 down). */
fun DrawScope.pushup(x: Float, y: Float, s: Float, k: Float, color: Color) {
    drawLine(color.copy(alpha = color.alpha * 0.4f), Offset(x - s * 0.8f, y), Offset(x + s * 0.8f, y), s * 0.04f, cap = StrokeCap.Round)
    val hand = Offset(x - s * 0.42f, y)
    val foot = Offset(x + s * 0.72f, y - s * 0.02f)
    val sh = Offset(x - s * 0.42f + k * s * 0.05f, y - lerp(0.44f, 0.15f, k) * s)
    val head = Offset(sh.x - s * 0.17f, sh.y - s * 0.05f)
    val elbow = Offset(lerp(hand.x, sh.x, 0.5f) + k * s * 0.17f, lerp(hand.y, sh.y, 0.5f) - k * s * 0.02f)
    val w = s * 0.085f
    drawLine(color, sh, foot, w, cap = StrokeCap.Round)
    val arm = Path().apply { moveTo(hand.x, hand.y); lineTo(elbow.x, elbow.y); lineTo(sh.x, sh.y) }
    drawPath(arm, color, style = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawCircle(color, s * 0.085f, head)
}

/** The push-up figure, moving up and down. [size] is its width. */
@Composable
fun PushupGlyph(size: Dp, color: Color = Color.White, modifier: Modifier = Modifier) {
    val t = loopSeconds(1.6f, still = 0.8f)
    Canvas(modifier.size(size, size * 0.55f).testTag("pushup-glyph")) {
        val s = this.size.width / 1.7f
        pushup(this.size.width / 2f, this.size.height * 0.92f, s, pushDepth(t), color)
    }
}

/**
 * The phone tips over onto its face (its lit screen goes out), with a curved arrow while it falls, then "z z".
 * A 3.2 s loop; the clearest way we found to say "put the phone face down" without words.
 */
@Composable
fun PhoneDownGlyph(size: Dp, modifier: Modifier = Modifier) {
    val t = loopSeconds(3.2f, still = 2f)
    Canvas(modifier.size(size * 1.7f, size * 1.15f).testTag("phone-down-glyph")) {
        val s = size.toPx()
        val x = this.size.width / 2f - s * 0.05f
        val y = this.size.height * 0.92f
        val c = t % 3.2f
        val k = when {
            c < 0.7f -> 0f
            c < 1.5f -> ease((c - 0.7f) / 0.8f)
            c < 2.8f -> 1f
            else -> 1f - ease((c - 2.8f) / 0.4f)
        }
        drawLine(Color.White.copy(alpha = 0.35f), Offset(x - s * 0.75f, y), Offset(x + s * 0.75f, y), s * 0.05f, cap = StrokeCap.Round)
        val px = x - s * 0.1f
        val py = y - s * 0.03f
        translate(px, py) {
            rotate(k * 90f, pivot = Offset.Zero) {
                val pw = s * lerp(0.42f, 0.13f, k)
                val ph = s * 0.8f
                val rr = CornerRadius(s * lerp(0.08f, 0.05f, k))
                drawRoundRect(Color(0xFF0E1618), Offset(-pw, -ph), Size(pw, ph), rr)
                drawRoundRect(Color.White, Offset(-pw, -ph), Size(pw, ph), rr, style = Stroke(s * 0.06f))
                val lit = 1f - clamp01(k * 1.6f)
                if (lit > 0f) {
                    drawRoundRect(
                        Color(0xFFBEE6FF).copy(alpha = 0.55f * lit), Offset(-pw + s * 0.07f, -ph + s * 0.1f),
                        Size(maxOf(1f, pw - s * 0.14f), ph - s * 0.2f), CornerRadius(s * 0.04f),
                    )
                }
            }
        }
        // The curved arrow while it tips.
        val ar = clamp01(if (c < 0.7f) c / 0.5f else if (c < 1.6f) 1f else 1f - (c - 1.6f) / 0.3f)
        if (ar > 0f) {
            val col = Color.White.copy(alpha = ar * 0.75f)
            val r = s * 0.95f
            val a0 = -PI * 0.47
            val a1 = -PI * 0.2
            drawArc(col, Math.toDegrees(a0).toFloat(), Math.toDegrees(a1 - a0).toFloat(), false, Offset(px - r, py - r), Size(2 * r, 2 * r), style = Stroke(s * 0.05f, cap = StrokeCap.Round))
            val ex = px + cos(a1).toFloat() * r
            val ey = py + sin(a1).toFloat() * r
            val tx = -sin(a1).toFloat()
            val ty = cos(a1).toFloat()
            val nx = cos(a1).toFloat()
            val ny = sin(a1).toFloat()
            val hl = s * 0.14f
            val head = Path().apply {
                moveTo(ex - tx * hl + nx * hl * 0.7f, ey - ty * hl + ny * hl * 0.7f)
                lineTo(ex, ey)
                lineTo(ex - tx * hl - nx * hl * 0.7f, ey - ty * hl - ny * hl * 0.7f)
            }
            drawPath(head, col, style = Stroke(s * 0.05f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        // z z once it is down.
        val z = clamp01((c - 1.6f) / 0.4f) * (if (c < 2.8f) 1f else 1f - (c - 2.8f) / 0.4f)
        if (z > 0f) {
            val col = Color.White.copy(alpha = z * 0.85f)
            zee(Offset(x + s * 0.52f, y - s * 0.5f - z * s * 0.05f), s * 0.2f, col)
            zee(Offset(x + s * 0.72f, y - s * 0.72f - z * s * 0.08f), s * 0.14f, col)
        }
    }
}

/** A drawn "z" (no font needed): top bar, diagonal, bottom bar. */
private fun DrawScope.zee(c: Offset, w: Float, color: Color) {
    val p = Path().apply {
        moveTo(c.x - w / 2, c.y - w / 2); lineTo(c.x + w / 2, c.y - w / 2)
        lineTo(c.x - w / 2, c.y + w / 2); lineTo(c.x + w / 2, c.y + w / 2)
    }
    drawPath(p, color, style = Stroke(w * 0.22f, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/** How long the ✕ must be held to end a sleep or nap. */
const val HOLD_TO_END_MS = 1200

/**
 * The ✕ that ends a sleep: press and hold; a ring fills around it in 1.2 s and then it ends. Letting go early
 * lets the ring run back. A tap does nothing, so it can't be ended by accident in the dark.
 */
@Composable
fun HoldToEnd(onDone: () -> Unit, modifier: Modifier = Modifier, alpha: Float = 0.9f) {
    val done by rememberUpdatedState(onDone)
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val p = remember { Animatable(0f) }
    Box(
        modifier.size(64.dp).pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown()
                val run = scope.launch {
                    p.animateTo(1f, tween(((1f - p.value) * HOLD_TO_END_MS).toInt().coerceAtLeast(1), easing = LinearEasing))
                    view.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
                    p.snapTo(0f)
                    done()
                }
                do {
                    val e = awaitPointerEvent()
                } while (e.changes.any { it.pressed })
                if (run.isActive) {
                    run.cancel()
                    scope.launch { p.animateTo(0f, tween((p.value * 400).toInt().coerceAtLeast(1))) }
                }
            }
        }.testTag("hold-end"),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(42.dp).graphicsLayer { this.alpha = alpha }) {
            val r = this.size.minDimension / 2f
            drawCircle(Color.White.copy(alpha = 0.08f), r)
            drawCircle(Color.White.copy(alpha = 0.22f), r, style = Stroke(1.6.dp.toPx()))
            if (p.value > 0f) {
                drawArc(Color.White, -90f, 360f * p.value, false, style = Stroke(2.9.dp.toPx(), cap = StrokeCap.Round))
            }
            val s = 7.3.dp.toPx() * (1f - p.value * 0.15f)
            val w = 2.1.dp.toPx()
            val c = center
            drawLine(Color.White.copy(alpha = 0.8f), Offset(c.x - s, c.y - s), Offset(c.x + s, c.y + s), w, cap = StrokeCap.Round)
            drawLine(Color.White.copy(alpha = 0.8f), Offset(c.x + s, c.y - s), Offset(c.x - s, c.y + s), w, cap = StrokeCap.Round)
        }
    }
}

/** "☾ 7 h 50 m · [push-up] ×10": the sleep's length and what wakes you, in symbols. */
@Composable
fun SleepSymbols(nap: Boolean, length: String, pushups: Int, modifier: Modifier = Modifier) {
    Row(modifier.testTag("sleep-symbols"), verticalAlignment = Alignment.CenterVertically) {
        if (nap) ZzGlyph(14.dp, Color.White.copy(alpha = 0.85f)) else MoonGlyph(14.dp, Color.White.copy(alpha = 0.85f))
        Spacer(Modifier.width(5.dp))
        Text(length, color = Color.White.copy(alpha = 0.85f), fontSize = 14.sp)
        Spacer(Modifier.width(12.dp))
        Box(Modifier.size(2.dp).background(Color.White.copy(alpha = 0.35f)))
        Spacer(Modifier.width(12.dp))
        PushupGlyph(36.dp, Color.White.copy(alpha = 0.9f))
        Spacer(Modifier.width(4.dp))
        Text("×$pushups", color = Color.White.copy(alpha = 0.85f), fontSize = 14.sp)
    }
}

// ---------------------------------------------------------------- previews

@Preview(widthDp = 260, heightDp = 60)
@Composable
private fun SleepSymbolsPreview() {
    Box(Modifier.background(Bamboo.NightBottom).padding(12.dp)) { SleepSymbols(false, "7 h 50 m", 10) }
}

@Preview(widthDp = 160, heightDp = 120)
@Composable
private fun PhoneDownGlyphPreview() {
    Box(Modifier.background(Bamboo.NightBottom).padding(12.dp)) { PhoneDownGlyph(48.dp) }
}

@Preview(widthDp = 120, heightDp = 90)
@Composable
private fun PushupGlyphPreview() {
    Box(Modifier.background(Bamboo.NightBottom).padding(12.dp)) { PushupGlyph(80.dp) }
}

@Preview(widthDp = 100, heightDp = 100)
@Composable
private fun HoldToEndPreview() {
    Box(Modifier.background(Bamboo.NightBottom).padding(12.dp)) { HoldToEnd({}) }
}

@Preview(widthDp = 100, heightDp = 50)
@Composable
private fun MoonAndZzPreview() {
    Row(Modifier.background(Bamboo.NightBottom).padding(8.dp)) {
        MoonGlyph(24.dp, Color.White)
        Spacer(Modifier.width(10.dp))
        ZzGlyph(24.dp, Color.White)
    }
}
