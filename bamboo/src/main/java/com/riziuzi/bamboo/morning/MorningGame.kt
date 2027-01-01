package com.riziuzi.bamboo.morning

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.riziuzi.bamboo.ui.AppFont
import com.riziuzi.bamboo.ui.Friend
import com.riziuzi.bamboo.ui.Motion
import com.riziuzi.bamboo.ui.Pal
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/** Pure: four bubbles at once. One that is touched bursts and comes up again somewhere else, and the alarm gets quieter with each. */
class BubbleField(private val rnd: Random = Random.Default) {
    class Bubble(val x: Float, val y: Float, val r: Float, var born: Float)

    var count = 0
        private set
    val bubbles = ArrayList<Bubble>()

    init { repeat(FOUR) { bubbles += place(-1, 0f) } }

    /** A free place in the middle of the page (400 wide, 860 high), away from the other bubbles. */
    private fun place(i: Int, t: Float): Bubble {
        var l = Bubble(0f, 0f, 0f, t)
        for (k in 0 until 40) {
            l = Bubble(58 + rnd.nextFloat() * 284, 250 + rnd.nextFloat() * 350, 32 + rnd.nextFloat() * 11, t)
            if (bubbles.withIndex().all { (j, q) -> j == i || hypot(q.x - l.x, q.y - l.y) > 96 }) break
        }
        return l
    }

    /** The bubble under the finger (generous), or null. */
    fun touch(x: Float, y: Float, t: Float): Bubble? {
        if (count >= TO_SILENCE) return null
        val i = bubbles.indices.filter { hypot(bubbles[it].x - x, bubbles[it].y - y) < bubbles[it].r + 24 }.minByOrNull { hypot(bubbles[it].x - x, bubbles[it].y - y) } ?: return null
        val was = bubbles[i]
        count++
        bubbles[i] = place(i, t)
        return was
    }

    companion object {
        const val FOUR = 4

        /** So many bubbles until the alarm is silent. */
        const val TO_SILENCE = 15

        /** The alarm stays silent for this long. No push-up in this time: it starts again, and so does the game. */
        const val SILENT_MS = 60_000L

        /** How loud the alarm still is after [n] bubbles, 1 to 0. Already the first one is heard. */
        fun level(n: Int): Float = (1f - n / TO_SILENCE.toFloat()).coerceIn(0f, 1f)
    }
}

private class Spark(val x: Float, val y: Float, val at: Float)

/**
 * The game at the alarm, only for people who switched it on. The alarm rings, and every bubble that is touched makes it
 * quieter, until it is silent. Then the button for the push-ups is there ([next]). [left]: the seconds until the alarm
 * starts again (null: it is not silent yet). [again]: it is not the first round. [onLight]: whether its sky is light. [still] holds a picture for previews.
 */
@Composable
fun BubbleGame(onPop: (Float) -> Unit, onNext: () -> Unit, next: String, left: Int?, again: Boolean = false, onLight: (Boolean) -> Unit = {}, still: Float = -1f, popped: Int = 0) {
    val field = remember { BubbleField(if (still >= 0) Random(4) else Random.Default).also { f -> repeat(popped) { val b = f.bubbles[0]; f.touch(b.x, b.y, 0f) } } }
    var t by remember { mutableFloatStateOf(if (still >= 0) still else 0f) }
    var hits by remember { mutableIntStateOf(popped) }
    var sky by remember { mutableFloatStateOf(1f - BubbleField.level(popped)) }
    val sparks = remember { ArrayList<Spark>() }
    val touch = LocalHapticFeedback.current
    val measurer = rememberTextMeasurer()
    val pop by rememberUpdatedState(onPop)
    LaunchedEffect(Unit) {
        if (still >= 0 || Motion.calm) return@LaunchedEffect
        val t0 = withFrameNanos { it }
        var last = t0
        while (true) withFrameNanos { n ->
            val dt = (n - last) / 1e9f
            last = n
            t = (n - t0) / 1e9f
            sky += (1f - BubbleField.level(hits) - sky) * (dt * 2.4f).coerceAtMost(1f)
        }
    }
    val silent = hits >= BubbleField.TO_SILENCE
    val light = sky > .6f
    LaunchedEffect(light) { onLight(light) }
    val under = WindowInsets.navigationBars.getBottom(LocalDensity.current)
    Box(Modifier.fillMaxSize().testTag("bubble-game")) {
        Canvas(
            Modifier.fillMaxSize().pointerInput(Unit) {
                detectTapGestures(onPress = { p ->
                    field.touch(p.x / size.width * 400, p.y / size.height * 860, t)?.let {
                        sparks += Spark(it.x, it.y, t); hits = field.count
                        touch.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        pop(BubbleField.level(hits))
                    }
                })
            },
        ) {
            val u = size.width / 400f
            val v = size.height / 860f
            drawContext.canvas.save(); drawContext.transform.scale(u, v, Offset.Zero); dawn(.12f + sky * .88f, t); drawContext.canvas.restore()
            fun words(s: String, y: Float, px: Float, c: Color = Color.White) {
                val m = measurer.measure(s, TextStyle(fontFamily = AppFont, fontWeight = FontWeight.ExtraBold, fontSize = (px * u).toSp(), color = c))
                drawText(m, topLeft = Offset((size.width - m.size.width) / 2, y * v - m.size.height / 2))
            }
            // The loudspeaker: its waves disappear one after the other.
            val c = Offset(200 * u, 124 * v)
            val lv = BubbleField.level(hits)
            val shake = if (silent) 0f else sin(t * 40) * 2.2f * lv * u
            val p = androidx.compose.ui.graphics.Path().apply { moveTo(c.x - 40 * u + shake, c.y - 12 * u); lineTo(c.x - 22 * u + shake, c.y - 12 * u); lineTo(c.x - 2 * u + shake, c.y - 30 * u); lineTo(c.x - 2 * u + shake, c.y + 30 * u); lineTo(c.x - 22 * u + shake, c.y + 12 * u); lineTo(c.x - 40 * u + shake, c.y + 12 * u); close() }
            drawPath(p, Color.White); drawPath(p, Color.White, style = Stroke(6 * u, join = androidx.compose.ui.graphics.StrokeJoin.Round))
            for (i in 0 until 3) {
                val a = ((lv - i / 3f) * 3f).coerceIn(0f, 1f)
                val r = (16 + i * 15) * u
                drawArc(Color(0xFFFFE08A).copy(alpha = a), -48f, 96f, false, Offset(c.x + 2 * u - r + shake, c.y - r), Size(2 * r, 2 * r), style = Stroke(7 * u, cap = StrokeCap.Round))
            }
            if (silent) drawLine(Color(0xFFFFE08A), Offset(c.x - 46 * u, c.y + 40 * u), Offset(c.x + 30 * u, c.y - 40 * u), 7 * u, StrokeCap.Round)
            if (!silent) {
                words(if (hits == 0) (if (again) "The alarm is back" else "Good morning") else "${BubbleField.TO_SILENCE - hits}", 198f, if (hits == 0) 27f else 34f)
                field.bubbles.forEach { l ->
                    val k = ((t - l.born) / .3f).coerceIn(0f, 1f).let { q -> 1 + 2.7f * (q - 1) * (q - 1) * (q - 1) + 1.7f * (q - 1) * (q - 1) }
                    val rr = l.r * k * u
                    val o = Offset(l.x * u, l.y * v + sin(t * 1.1f + l.x) * 7 * u)
                    val ring = (t * 1.2f + l.x) % 1f
                    drawCircle(Color.White.copy(alpha = (1 - ring) * .4f), rr + ring * 22 * u, o, style = Stroke(3 * u))
                    if (rr > 0) {
                        // A soap bubble: clear in the middle, bright at its edge, with one white shine.
                        drawCircle(Brush.radialGradient(0f to Color(0x33FFFFFF), .72f to Color(0x55BFE9FF), .93f to Color(0xCCF6D9FF), 1f to Color(0xEEFFFFFF), center = o, radius = rr), rr, o)
                        drawOval(Color.White.copy(alpha = .9f), Offset(o.x - rr * .58f, o.y - rr * .62f), Size(rr * .46f, rr * .32f))
                        drawCircle(Color.White.copy(alpha = .6f), rr * .09f, Offset(o.x + rr * .42f, o.y + rr * .46f))
                    }
                }
                if (hits == 0) {
                    // Above the handle "Not yet", on a short phone too.
                    val low = minOf(722f, (size.height - under - 156.dp.toPx()) / v - 14f)
                    words("Touch the bubbles.", low - 34f * u / v, 25f); words("Each one makes the alarm quieter.", low, 19f, Color(0xFFE5EDF8))
                }
            }
            sparks.removeAll { t - it.at > .5f }
            sparks.forEach { s ->
                val q = t - s.at
                for (i in 0 until 8) {
                    val a = i / 8f * (PI * 2).toFloat()
                    val r0 = (18 + q * 120) * u
                    val d = Offset(cos(a), sin(a))
                    drawLine(Color.White.copy(alpha = (1 - q * 2).coerceIn(0f, 1f)), Offset(s.x * u, s.y * v) + d * r0, Offset(s.x * u, s.y * v) + d * (r0 + 12 * u), 5 * u, StrokeCap.Round)
                }
            }
        }
        if (silent) Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp).padding(bottom = 26.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Friend(Pal.TOKI_JOYFUL, Modifier.size(190.dp))
            Say("The alarm is silent.", 28)
            if (left != null) Say("Start now. Without a push-up it rings again in $left s.", 17, Color(0xFF3B3A2A))
            Box(Modifier.padding(top = 16.dp).fillMaxWidth().height(68.dp).clip(RoundedCornerShape(24.dp)).background(Color(0xFF23956C)).clickable(onClick = onNext).testTag("bubble-next"), contentAlignment = Alignment.Center) { Say(next, 23) }
        } else Friend(Pal.TOKI_WHISTLE, Modifier.align(Alignment.BottomStart).navigationBarsPadding().padding(start = 14.dp, bottom = 10.dp).size(104.dp))
    }
}

@Composable
private fun Say(s: String, size: Int, color: Color = Color.White) = Text(s, color = color, fontSize = size.sp, lineHeight = (size * 1.25f).sp, fontFamily = AppFont, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun BubbleGamePreview() {
    BubbleGame({}, {}, "Start the push-ups", null, still = 6f)
}

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun BubbleGameHalfPreview() {
    BubbleGame({}, {}, "Start the push-ups", null, still = 6f, popped = 8)
}

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun BubbleGameEndPreview() {
    BubbleGame({}, {}, "Start the push-ups", 52, still = 16f, popped = BubbleField.TO_SILENCE)
}

@Preview
@Composable
private fun SayPreview() {
    Box(Modifier.background(Color(0xFF23956C)).padding(16.dp)) { Say("Start the push-ups", 23) }
}
