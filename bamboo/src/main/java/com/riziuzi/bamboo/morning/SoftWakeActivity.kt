package com.riziuzi.bamboo.morning

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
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
import com.riziuzi.bamboo.sleep.SleepEngine
import com.riziuzi.bamboo.sleep.SleepService
import com.riziuzi.bamboo.sleep.TestAlarm
import com.riziuzi.bamboo.ui.AppFont
import com.riziuzi.bamboo.ui.AppLook
import com.riziuzi.bamboo.ui.BambooTheme
import com.riziuzi.bamboo.ui.Friend
import com.riziuzi.bamboo.ui.Motion
import com.riziuzi.bamboo.ui.Pal
import com.riziuzi.bamboo.ui.TabularDigits
import com.riziuzi.bamboo.ui.bigTime
import com.riziuzi.bamboo.ui.clockText
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/**
 * The page behind the soft music, for whoever takes the phone before the alarm. It has only two things to touch, and they
 * stay where they are: the sun for "I am up", and the knob for "Not yet". It never lights the screen by itself, and it
 * closes when the alarm begins, because then the push-up screen is there.
 */
class SoftWakeActivity : ComponentActivity() {
    override fun onStart() {
        super.onStart()
        com.riziuzi.bamboo.sleep.AlarmGuard.softShown = true
        SleepService.pageOpen(this)
    }

    override fun onStop() {
        super.onStop()
        com.riziuzi.bamboo.sleep.AlarmGuard.softShown = false
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val none = android.graphics.Color.TRANSPARENT
        enableEdgeToEdge(SystemBarStyle.dark(none), SystemBarStyle.dark(none))
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        AppLook.start(this)
        val test = intent.getBooleanExtra(TEST, false)
        setContent {
            BambooTheme {
                val ctx = LocalContext.current
                var now by remember { mutableStateOf(read(test)) }
                // The time is a state of its own: the music says nothing new for minutes, the clock and the sky still go on.
                var time by remember { mutableStateOf(System.currentTimeMillis()) }
                LaunchedEffect(Unit) {
                    while (true) {
                        time = System.currentTimeMillis()
                        now = read(test)
                        if (now == null) { kotlinx.coroutines.delay(400); if (read(test) == null) { finishAndRemoveTask(); break } }
                        kotlinx.coroutines.delay(200)
                    }
                }
                var up by remember { mutableStateOf(false) }
                val s = now ?: remember { SoftNow(0, 1, 0) }
                SoftWakeScreen(
                    clockText(time), if (now == null) 1f else s.part(time), s.calmer, up,
                    onUp = { if (!up) { up = true; if (test) TestAlarm.up(ctx) else SleepService.up(ctx) } },
                    onSofter = { if (test) TestAlarm.softer(ctx) else SleepService.softer(ctx) },
                )
            }
        }
    }

    /** The music as it plays now, or null when it is over. */
    private data class SoftNow(val from: Long, val until: Long, val calmer: Int) {
        fun part(at: Long) = ((at - from).toFloat() / (until - from).coerceAtLeast(1)).coerceIn(0f, 1f)
    }

    private fun read(test: Boolean): SoftNow? =
        if (test) TestAlarm.state.value?.takeIf { it.soft }?.let { SoftNow(it.softFrom, it.alarmAt, it.calmer) }
        else SleepEngine.state(this)?.takeIf { it.soft }?.let { SoftNow(it.softSinceUtc!!, it.wakeAtUtc, it.calmer) }

    companion object {
        private const val TEST = "test"

        /** Is this the music page's own entry in the recent apps? */
        fun root(i: Intent?): Boolean = i?.component?.className == SoftWakeActivity::class.java.name

        fun intent(ctx: Context, test: Boolean = false): Intent = Intent(ctx, SoftWakeActivity::class.java).putExtra(TEST, test)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NO_USER_ACTION)
    }
}

private const val TAU = (PI * 2).toFloat()
private fun mixF(a: Float, b: Float, k: Float) = a + (b - a) * k

/** The sky from deep night ([v] 0) to a bright morning (1), with its stars, its sun and two hills. 400 wide, 860 high. */
internal fun DrawScope.dawn(v: Float, t: Float) {
    val a = (v * 2).coerceIn(0f, 1f)
    val b = (v * 2 - 1).coerceIn(0f, 1f)
    fun q(n: Long, d: Long, m: Long) = lerp(lerp(Color(n), Color(d), a), Color(m), b)
    drawRect(Brush.verticalGradient(0f to q(0xFF02050A, 0xFF2B4374, 0xFF79C0E6), .55f to q(0xFF060B14, 0xFFC77B73, 0xFFBFE3EE), 1f to q(0xFF0A1018, 0xFFF5B177, 0xFFFFE9BE), startY = 0f, endY = 860f), size = Size(400f, 860f))
    if (v < .7f) for (i in 0 until 34) {
        val x = ((sin(i * 127.1f) * 43758.547f) % 1f + 1f) % 1f
        val y = ((sin((i + 40) * 127.1f) * 43758.547f) % 1f + 1f) % 1f
        drawCircle(Color(0xFFDCE7FF).copy(alpha = ((1 - v / .7f) * (.28f + .28f * sin(t * .8f + i * 2))).coerceIn(0f, 1f)), 1.3f, Offset(x * 400, y * 420))
    }
    if (v > .3f) {
        val y = mixF(700f, 300f, ((v - .3f) / .7f).coerceIn(0f, 1f))
        drawCircle(Brush.radialGradient(listOf(Color(0xFFFFE3A0).copy(alpha = v * .8f), Color(0x00FFE3A0)), Offset(200f, y), 250f), 250f, Offset(200f, y))
        drawCircle(lerp(Color(0xFFFF9A62), Color(0xFFFFD65A), b), 62f, Offset(200f, y))
    }
    fun hill(c: Color, y: Float, h: Float, f: Float, p: Float) = drawPath(
        Path().apply { moveTo(0f, 870f); var x = 0f; while (x <= 400f) { lineTo(x, y + sin(x * f + p) * h); x += 10f }; lineTo(400f, 870f) }, c,
    )
    hill(q(0xFF0A1418, 0xFF6E5E86, 0xFF7CC9A4), 560f, 50f, .012f, 0f)
    hill(q(0xFF070F12, 0xFF4B4A6B, 0xFF54B07C), 620f, 34f, .017f, 2f)
}

private fun shade(c: Long, v: Float) = lerp(Color(c), Color(0xFF05080D), (1 - v) * .55f)
private fun DrawScope.box(x: Float, y: Float, w: Float, h: Float, r: Float, c: Color) = drawRoundRect(c, Offset(x, y), Size(w, h), CornerRadius(r))

/** Toki's bed without its blanket. */
private fun DrawScope.bed(v: Float) {
    box(34f, 716f, 332f, 190f, 34f, shade(0xFF8A5B3C, v)); box(40f, 640f, 320f, 260f, 40f, shade(0xFFA9734C, v))
    box(56f, 662f, 288f, 240f, 32f, shade(0xFFF4EBDD, v)); box(104f, 656f, 192f, 84f, 36f, shade(0xFFFFFFFF, v))
}

/** The blanket, with its white edge. [up]: thrown back, because he is up. */
private fun DrawScope.blanket(v: Float, up: Float) {
    val y = mixF(704f, 806f, up)
    fun edge(d: Float) = Path().apply {
        moveTo(44f, 900f); lineTo(44f, y + 14 + d); quadraticTo(122f, y - 14 + d, 200f, y + 5 + d); quadraticTo(278f, y + 20 + d, 356f, y - 2 + d); lineTo(356f, 900f)
    }
    drawPath(edge(0f), shade(0xFFF4EBDD, v)); drawPath(edge(24f), shade(0xFF3E8FB0, v))
}

/**
 * [part]: how far the music is (0 to 1). [calmer]: how often it was made softer. [up]: the sun was touched. [still] holds
 * the picture for previews and tests.
 */
@Composable
internal fun SoftWakeScreen(clock: String, part: Float, calmer: Int, up: Boolean, onUp: () -> Unit, onSofter: () -> Unit, still: Float = 0f) {
    var t by remember { mutableFloatStateOf(still) }
    LaunchedEffect(Unit) {
        if (Motion.calm) return@LaunchedEffect
        val t0 = withFrameNanos { it }
        while (true) withFrameNanos { t = still + (it - t0) / 1e9f }
    }
    val rise by animateFloatAsState(if (up) 1f else 0f, tween(700), label = "up")
    val light by animateFloatAsState(if (up) 1f else .06f + part * .32f, tween(900), label = "light")
    var note by remember { mutableStateOf(-9f) }
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(Modifier.fillMaxSize().testTag("soft-wake")) {
        val u = maxWidth / 400f
        val uy = maxHeight / 860f
        fun DrawScope.paint(draw: DrawScope.() -> Unit) {
            // Drawn 400 wide and 860 high, and stretched to the screen; what is round is drawn elsewhere.
            drawContext.canvas.save(); drawContext.transform.scale(size.width / 400f, size.height / 860f, Offset.Zero); draw(); drawContext.canvas.restore()
        }
        val ink = lerp(Color(0xFF9DB0CC), Color.White, (light * 1.7f).coerceIn(0f, 1f))
        val lamp = (light * 1.6f + .06f).coerceIn(0f, 1f)
        Canvas(Modifier.fillMaxSize()) {
            paint { dawn(light, t); bed(lamp) }
        }
        Friend(if (up) Pal.TOKI_JOYFUL else Pal.TOKI_SLEEP, Modifier.offset(u * 116f, uy * 762f - u * 168f + u * 10f * (1 - rise)).size(u * 168f))
        Canvas(Modifier.fillMaxSize()) {
            paint {
                blanket(lamp, rise)
                if (light < .6f) drawRect(Brush.verticalGradient(listOf(Color(0x0002050A), Color(0xFF02050A).copy(alpha = (1 - light / .6f) * .6f)), startY = 480f, endY = 640f), Offset(0f, 480f), Size(400f, 380f))
                // Three lines that swell with the music.
                if (!up) for (j in 0 until 3) {
                    val loud = (part.toDouble().pow(1.2).toFloat() * .8f + .2f) * (1 - calmer * .14f)
                    val p = Path()
                    var x = -10f
                    while (x <= 410f) {
                        val y = 262f + sin(x * .018f + t * (.5f + j * .22f) + j * 2) * (3f + loud * (8f + j * 5f)) * (.6f + .4f * sin(t * .4f + j))
                        if (x < 0) p.moveTo(x, y) else p.lineTo(x, y); x += 14f
                    }
                    drawPath(p, Color(0xFFA9D6E4).copy(alpha = .22f + .12f * j), style = Stroke(3f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
            }
            val w = size.width / 400f
            val h = size.height / 860f
            val big = measurer.measure(bigTime(clock), TabularDigits.copy(fontSize = (88 * w).toSp(), fontWeight = FontWeight.Bold, color = ink))
            drawText(big, topLeft = Offset((size.width - big.size.width) / 2, 134 * h - big.size.height / 2))
            val words = when { up -> "Good morning."; t - note < 1.8f -> if (calmer < 4) "Softer" else "Lowest volume"; else -> "Pre-alarm music" }
            val sub = measurer.measure(words, TextStyle(fontFamily = AppFont, fontWeight = FontWeight.Bold, fontSize = (22 * w).toSp(), color = ink))
            drawText(sub, topLeft = Offset((size.width - sub.size.width) / 2, 208 * h - sub.size.height / 2))
        }
        if (!up) {
            val top = uy * 512f - 40.dp
            // The sun: one touch.
            Canvas(
                Modifier.offset(u * 14f, top - 20.dp).size(u * 106f, 138.dp).testTag("soft-up").semantics { contentDescription = "I am up"; onClick { onUp(); true } }
                    .pointerInput(Unit) { detectTapGestures(onPress = { onUp() }) },
            ) {
                val c = Offset(size.width / 2, 60.dp.toPx())
                val r = 32.dp.toPx()
                val gold = Color(0xFFFFD65A)
                drawCircle(Brush.radialGradient(listOf(gold.copy(alpha = .5f), gold.copy(alpha = 0f)), c, r * 2), r * 2, c)
                drawCircle(gold, r, c)
                for (i in 0 until 8) { val b = i / 8f * TAU + t * .15f; drawLine(gold, c + Offset(cos(b), sin(b)) * (r * 1.24f), c + Offset(cos(b), sin(b)) * (r * 1.42f), r * .16f, StrokeCap.Round) }
                val word = measurer.measure("I am up", TextStyle(fontFamily = AppFont, fontWeight = FontWeight.ExtraBold, fontSize = 21.dp.toSp(), color = Color.White))
                drawText(word, topLeft = Offset(c.x - word.size.width / 2, c.y + r + 10.dp.toPx()))
            }
            NotYetBar(0.0, 5.0, soft = true, onSofter = { note = t; onSofter() }, onTime = {}, Modifier.offset(u * 142f, top).width(u * 238f))
        }
    }
}

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun SoftWakeScreenPreview() {
    Box(Modifier.fillMaxSize()) { SoftWakeScreen("6:24 am", .4f, 0, up = false, onUp = {}, onSofter = {}) }
}

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun SoftWakeScreenUpPreview() {
    Box(Modifier.fillMaxSize()) { SoftWakeScreen("6:27 am", .7f, 1, up = true, onUp = {}, onSofter = {}) }
}
