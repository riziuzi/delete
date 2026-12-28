package com.riziuzi.bamboo.morning

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.riziuzi.bamboo.ui.AppFont
import com.riziuzi.bamboo.ui.Motion
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Pure: where the knob rests and how far it has to be pulled. */
object NotYetPull {
    /** Released before this part of the way: nothing happens. */
    const val LEAST = .16f

    /** The knob rests further to the right the more was used: 0 is the left end of the track, 1 its right end. */
    fun rest(used: Double) = (.0 + .72 * (used / NotYet.ROOM).coerceIn(0.0, 1.0)).toFloat()

    /** How fast the knob follows the finger, in parts of the way per second: slower with every round. */
    fun speed(used: Double) = 2.6f / (1f + .5f * (used / 3.2).toFloat())
}

/**
 * "Not yet": a white knob that is pulled to the right for more time. At the alarm ([soft] false) it follows the finger
 * slowly, a bit slower each round, and gives a bit less time each round; it stays where the last one left it. While the
 * soft music plays ([soft] true) one touch makes the music softer, and the alarm stays where it is.
 */
@Composable
fun NotYetBar(
    used: Double, last: Double, soft: Boolean, onSofter: () -> Unit, onTime: (Double) -> Unit, modifier: Modifier = Modifier,
    /** The minutes that the finger holds right now (null: the knob is at rest), for the big line of the page. */
    onPull: (Double?) -> Unit = {}, still: Float = 0f,
) {
    val touch = LocalHapticFeedback.current
    val measurer = rememberTextMeasurer()
    var q by remember { mutableFloatStateOf(still) }
    var goal by remember { mutableFloatStateOf(0f) }
    var held by remember { mutableStateOf(still > 0f) }
    var t by remember { mutableFloatStateOf(0f) }
    val usedNow by rememberUpdatedState(used)
    val lastNow by rememberUpdatedState(last)
    val softNow by rememberUpdatedState(soft)
    val pullNow by rememberUpdatedState(onPull)
    val softerNow by rememberUpdatedState(onSofter)
    val timeNow by rememberUpdatedState(onTime)
    fun minutes() = NotYet.taken(usedNow, lastNow, q.toDouble())
    LaunchedEffect(Unit) {
        if (Motion.calm) return@LaunchedEffect
        var before = 0L
        var step = 0
        while (true) withFrameNanos { n ->
            val dt = if (before == 0L) 0f else ((n - before) / 1e9f).coerceIn(0f, .05f)
            before = n
            t += dt
            if (still > 0f) return@withFrameNanos
            q += (goal - q).coerceIn(-dt * 5f, dt * NotYetPull.speed(usedNow))
            if (held && !softNow) {
                val s = floor(q * 8).toInt()
                if (s != step) { step = s; touch.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                pullNow(if (q > .12f) minutes() else null)
            }
        }
    }
    Box(
        modifier.height(118.dp).testTag("not-yet").semantics {
            contentDescription = if (softNow) "Not yet. Makes the music softer." else "Not yet. Gives ${NotYet.say(NotYet.next(usedNow, lastNow))}."
            onClick { if (softNow) softerNow() else timeNow(NotYet.next(usedNow, lastNow)); true }
        }.pointerInput(Unit) {
            awaitEachGesture {
                val d = awaitFirstDown()
                d.consume()
                held = true
                touch.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                val way = max(56.dp.toPx(), size.width * (1f - NotYetPull.rest(usedNow)) - 68.dp.toPx())
                var dx = 0f
                while (true) {
                    val e = awaitPointerEvent()
                    val c = e.changes.firstOrNull { it.id == d.id } ?: break
                    dx += c.positionChange().x
                    goal = (dx / way).coerceIn(0f, if (softNow) .25f else 1f)
                    c.consume()
                    if (!c.pressed) break
                }
                val took = q
                held = false
                goal = 0f
                pullNow(null)
                if (softNow) softerNow()
                else if (took >= NotYetPull.LEAST) { val m = NotYet.taken(usedNow, lastNow, took.toDouble()); if (m > 0) { touch.performHapticFeedback(HapticFeedbackType.LongPress); timeNow(m) } }
            }
        },
    ) {
        Canvas(Modifier.fillMaxWidth().height(118.dp)) {
            val r = 32.dp.toPx()
            val y = 40.dp.toPx()
            val w = size.width
            val from = r + (w - 2 * r) * NotYetPull.rest(used)
            val room = max(0f, w - r - from)
            val x = from + q * room
            val h = 34.dp.toPx()
            // The way that is left: from nothing to red.
            drawRoundRect(
                Brush.horizontalGradient(listOf(Color(233, 85, 75, 60), Color(214, 40, 40, 242)), startX = from, endX = w), Offset(from - h / 2, y - h / 2), Size(w - from + h / 2, h), CornerRadius(h / 2),
            )
            val shake = if (held && q > .3f && !soft) sin(t * 44f) * q * min(3f, .6f + (used / 8).toFloat()) * 1.dp.toPx() else 0f
            // A hand's worth of help at first: the knob nods to the right while nobody touches it.
            val nod = if (!held && !soft && q < .02f) { val c = (t % 4f - 1.6f) / 1.1f; if (c in 0f..1f) sin(c * Math.PI.toFloat()) * 12.dp.toPx() else 0f } else 0f
            val at = Offset(x + shake + nod, y)
            drawCircle(Color.Black.copy(alpha = .25f), r, at + Offset(0f, 5.dp.toPx()))
            drawCircle(lerp(Color.White, Color(0xFFFFE1DB), (q * 6f).coerceIn(0f, 1f)), r, at)
            val ink = if (q > .1f) Color(0xFFD93A32) else Color(0xFF23423C)
            val a = 5.dp.toPx()
            drawLine(ink, at + Offset(-a, -a * 1.8f), at + Offset(a, 0f), a, StrokeCap.Round)
            drawLine(ink, at + Offset(a, 0f), at + Offset(-a, a * 1.8f), a, StrokeCap.Round)
            val word = measurer.measure("Not yet", TextStyle(fontFamily = AppFont, fontWeight = FontWeight.ExtraBold, fontSize = 21.dp.toSp(), color = Color(0xFFFFE3DD)))
            drawText(word, topLeft = Offset((from - r).coerceAtMost(w - word.size.width), y + r + 10.dp.toPx()))
        }
    }
}

@Preview(widthDp = 270)
@Composable
private fun NotYetBarPreview() {
    Column(Modifier.background(Color(0xFF26364F))) {
        NotYetBar(0.0, 5.0, false, {}, {}, Modifier.fillMaxWidth())
        NotYetBar(16.0, 2.0, false, {}, {}, Modifier.fillMaxWidth(), still = .7f)
    }
}
