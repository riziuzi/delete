package com.riziuzi.bamboo.ui.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.riziuzi.bamboo.ui.TabularDigits
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin

/** Moonlight: the sleep screen's one colour. */
val NightMoonlight = Color(0xFFC8D2E6)
private val SleptDim = Color(0xFF4A5E96)
private val SleptBright = Color(0xFFB4C4F5)
private val MoonFace = Color(0xFFF3EFD8)
private val SunGold = Color(0xFFF2B84B)

/** "4:20" while an hour or more is left (hours:minutes), "0:30" for half an hour, "45 s" in the last minute. */
fun ringLeft(ms: Long): String {
    val s = (ms.coerceAtLeast(0) + 999) / 1000
    if (s < 60) return "$s s"
    val m = (s + 59) / 60
    return "%d:%02d".format(m / 60, m % 60)
}

/** How much of the sleep has gone, 0 at bed (the wind-down's end) to 1 at the alarm. */
fun ringPassed(bedUtc: Long, wakeUtc: Long, leftMs: Long): Float {
    val total = (wakeUtc - bedUtc).coerceAtLeast(1L)
    return (1f - leftMs.toFloat() / total).coerceIn(0f, 1f)
}

/**
 * The sleep screen's middle (round 16, "The night ring", picked, made brighter): the night as a ring from bed to the
 * alarm. The part slept glows, the moon rides its end, a small sun waits at the top where the alarm is. In the
 * middle, the time left and the wake-up time. Hold the middle to end the sleep: a ring fills in 1.2 s, then it ends;
 * letting go early lets it run back, and a slide (the drag that shortens the time) never ends it.
 */
@Composable
fun NightRing(passed: Float, leftMs: Long, wakeLabel: String, onEnd: () -> Unit, modifier: Modifier = Modifier, glow: Float = 1f) {
    val done by rememberUpdatedState(onEnd)
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val hold = remember { Animatable(0f) }
    Box(modifier.size(280.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val r = size.minDimension / 2f - 16.dp.toPx()
            val tl = Offset(center.x - r, center.y - r)
            val sz = Size(2 * r, 2 * r)
            val w = 10.dp.toPx()
            drawArc(NightMoonlight.copy(alpha = 0.22f), -90f, 360f, false, tl, sz, style = Stroke(w, cap = StrokeCap.Round))
            if (passed > 0f) {
                // A soft glow under the slept part, then the part itself.
                drawArc(SleptBright.copy(alpha = 0.16f * glow), -90f, 360f * passed, false, tl, sz, style = Stroke(w * 2.6f, cap = StrokeCap.Round))
                drawArc(
                    Brush.sweepGradient(listOf(SleptDim, SleptBright.copy(alpha = 0.85f + 0.15f * glow), SleptDim)),
                    -90f, 360f * passed, false, tl, sz, style = Stroke(w, cap = StrokeCap.Round),
                )
            }
            val a = Math.toRadians((-90f + 360f * passed).toDouble())
            val d = Offset(cos(a).toFloat(), sin(a).toFloat())
            drawCircle(MoonFace.copy(alpha = 0.22f * glow), 16.dp.toPx(), center + d * r)
            crescent(center + d * r, 9.5.dp.toPx(), MoonFace, Color.Black)
            risingSun(Offset(center.x, center.y - r - 1.dp.toPx()), 6.5.dp.toPx(), SunGold, 1.8.dp.toPx())
            // The hold: a disc in the middle, and the ring that fills while it is held.
            val ri = r * 0.62f
            drawCircle(NightMoonlight.copy(alpha = 0.10f), ri)
            drawCircle(NightMoonlight.copy(alpha = 0.30f), ri, style = Stroke(1.2.dp.toPx()))
            if (hold.value > 0f) {
                drawArc(Color.White, -90f, 360f * hold.value, false, Offset(center.x - ri, center.y - ri), Size(2 * ri, 2 * ri), style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
            }
        }
        Box(
            Modifier.size(150.dp).clip(CircleShape).pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val run = scope.launch {
                        hold.animateTo(1f, tween(((1f - hold.value) * HOLD_TO_END_MS).toInt().coerceAtLeast(1), easing = LinearEasing))
                        view.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
                        hold.snapTo(0f)
                        done()
                    }
                    while (true) {
                        // The final pass sees what the drag around it took: a slide is a drag, not a hold.
                        val e = awaitPointerEvent(PointerEventPass.Final)
                        val c = e.changes.firstOrNull { it.id == down.id } ?: break
                        if (!c.pressed || c.isConsumed || (c.position - down.position).getDistance() > viewConfiguration.touchSlop) break
                    }
                    if (run.isActive) {
                        run.cancel()
                        scope.launch { hold.animateTo(0f, tween((hold.value * 400).toInt().coerceAtLeast(1))) }
                    }
                }
            }.testTag("hold-end"),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(ringLeft(leftMs), style = TabularDigits.copy(fontSize = 50.sp, fontWeight = FontWeight.Light), color = Color.White.copy(alpha = 0.95f))
                Text("to $wakeLabel", fontSize = 14.sp, color = NightMoonlight.copy(alpha = 0.8f))
                Spacer(Modifier.height(10.dp))
                Text("hold to end", fontSize = 11.sp, color = NightMoonlight.copy(alpha = 0.65f))
            }
        }
    }
}

/** A thin crescent: a disc with a darker disc over it, offset up and to the left. */
private fun DrawScope.crescent(c: Offset, r: Float, color: Color, bg: Color) {
    drawCircle(color, r, c)
    drawCircle(bg, r * 0.86f, c + Offset(-r * 0.42f, -r * 0.18f))
}

/** The alarm: a half sun on a line, with five short rays. */
private fun DrawScope.risingSun(c: Offset, r: Float, color: Color, w: Float) {
    drawLine(color, Offset(c.x - r * 1.6f, c.y), Offset(c.x + r * 1.6f, c.y), w, cap = StrokeCap.Round)
    drawArc(color, 180f, 180f, false, Offset(c.x - r, c.y - r), Size(2 * r, 2 * r), style = Stroke(w, cap = StrokeCap.Round))
    for (k in 0..4) {
        val a = Math.toRadians(180.0 + 22.5 + k * 33.75).toFloat()
        val d = Offset(cos(a), sin(a))
        drawLine(color, c + d * (r * 1.35f), c + d * (r * 1.75f), w * 0.8f, cap = StrokeCap.Round)
    }
}

// ---------------------------------------------------------------- previews

@Preview(widthDp = 320, heightDp = 320)
@Composable
private fun NightRingPreview() {
    Box(Modifier.background(Color.Black), contentAlignment = Alignment.Center) {
        NightRing(passed = 0.45f, leftMs = 4 * 3_600_000L + 20 * 60_000L, wakeLabel = "6:30 am", onEnd = {})
    }
}
