package com.riziuzi.bamboo.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.riziuzi.bamboo.R
import com.riziuzi.bamboo.web.Choices
import kotlin.math.roundToInt
import kotlin.math.sin

/** Pure: which of Toki's pictures is right. The strip has eight in a row: normal, with sweat, one wing, waving, on his belly. */
object TokiMoves {
    const val COLUMNS = 8
    const val ROWS = 5
    /** You stopped for this long at the top: he waves at you. */
    const val WAVE_MS = 2_000L

    /** [part]: how much of the morning's push-ups is done. The one with one wing comes at seven of ten. */
    fun row(count: Int, target: Int, restMs: Long, done: Boolean): Int {
        val part = if (target <= 0) 0f else count / target.toFloat()
        return when {
            done -> 4
            restMs > WAVE_MS -> 3
            target >= 6 && count == (target * .6f).roundToInt() -> 2
            part >= .7f -> 1
            else -> 0
        }
    }
}

/**
 * The second, small picture: Toki does the push-ups with you. He goes down when you go down ([depth] 0..1) and comes up
 * when you come up, he shakes near the end, does one with only one wing, and falls on his belly when it is over. His room
 * gets brighter with every push-up.
 */
@Composable
fun TokiPush(count: Int, target: Int, depth: Float, done: Boolean, modifier: Modifier = Modifier, still: Boolean = false) {
    val ctx = LocalContext.current
    val drawnOnly = LocalInspectionMode.current || still
    if (!drawnOnly && !remember { Choices.friends(ctx) }) return
    val sheet = ImageBitmap.imageResource(R.drawable.toki_push)
    val deep by rememberUpdatedState(depth)
    val over by rememberUpdatedState(done)
    var ms by remember { mutableLongStateOf(0L) }
    // His own way down follows yours, a little behind and never with a jump.
    var q by remember { mutableFloatStateOf(depth) }
    var light by remember { mutableFloatStateOf(if (target > 0) count / target.toFloat() else 0f) }
    var moved by remember { mutableLongStateOf(0L) }
    var fell by remember { mutableLongStateOf(-1L) }
    val n by rememberUpdatedState(count)
    if (!drawnOnly && !Motion.calm) LaunchedEffect(Unit) {
        val t0 = withFrameNanos { it }
        var last = t0
        while (true) withFrameNanos { at ->
            val dt = ((at - last) / 1e9f).coerceIn(0f, .05f)
            last = at
            ms = (at - t0) / 1_000_000L
            if (deep > .12f || n == 0) moved = ms
            if (over && fell < 0) fell = ms
            q += (deep - q) * (dt * 14f).coerceAtMost(1f)
            light += ((if (target > 0) (n / target.toFloat()).coerceAtMost(1f) else 0f) - light) * (dt * 2f).coerceAtMost(1f)
        }
    }
    Canvas(modifier.testTag("toki-push")) {
        val k = light
        val s = size.width / 200f
        fun mix(a: Long, b: Long) = lerp(Color(a), Color(b), k)
        drawRect(mix(0xFF3F4768, 0xFFF7E3C0))
        // The window, with the sun that rises behind it.
        val wx = size.width - 78 * s
        drawRoundRect(mix(0xFF2C3352, 0xFFA97B50), Offset(wx, 14 * s), Size(62 * s, 58 * s), CornerRadius(8 * s))
        clipRect(wx + 5 * s, 19 * s, wx + 57 * s, 67 * s) {
            drawRect(Brush.verticalGradient(listOf(mix(0xFF31436F, 0xFF8FD3F0), mix(0xFFC9786C, 0xFFFFE9BE)), startY = 19 * s, endY = 67 * s))
            drawCircle(Color(0xFFFFD65A), 11 * s, Offset(wx + 31 * s, (74 - k * 34) * s))
        }
        val floor = size.height - 34 * s
        drawRect(mix(0xFF2A3150, 0xFFC99A68), Offset(0f, floor), Size(size.width, 40 * s))
        drawPath(Path().apply { moveTo(12 * s, floor + 10 * s); lineTo(size.width - 12 * s, floor + 10 * s); lineTo(size.width - 2 * s, floor + 27 * s); lineTo(2 * s, floor + 27 * s); close() }, mix(0xFF1F6F70, 0xFF34B0A0))
        val fallen = fell >= 0 && ms - fell > 1_300
        if (fallen) return@Canvas
        val row = TokiMoves.row(count, target, ms - moved, done)
        val col = when (row) {
            4 -> ((ms - fell.coerceAtLeast(0)) / 110L).toInt().coerceIn(0, TokiMoves.COLUMNS - 1)
            3 -> Math.floorMod((ms / 110L).toInt(), TokiMoves.COLUMNS)
            else -> (q * (TokiMoves.COLUMNS - 1)).roundToInt().coerceIn(0, TokiMoves.COLUMNS - 1)
        }
        val w = sheet.width / TokiMoves.COLUMNS
        val h = sheet.height / TokiMoves.ROWS
        val dw = (150 * s).toInt()
        val dh = dw * h / w
        val shake = if (row == 1) sin(ms / 1000f * 40f) * (.6f + q) * 1.1f * s else 0f
        drawImage(sheet, IntOffset(col * w, row * h), IntSize(w, h), IntOffset(((size.width - dw) / 2 + 6 * s + shake).toInt(), (floor + 27 * s - dh).toInt()), IntSize(dw, dh), filterQuality = FilterQuality.Medium)
    }
    // When it is over he lies there for a moment, and then he jumps for joy.
    if (fell >= 0 && ms - fell > 1_300) Box(modifier) { Friend(Pal.TOKI_JOYFUL, Modifier.align(Alignment.BottomCenter).fillMaxSize().padding(bottom = 6.dp)) }
}

/** One small round picture of you for each push-up, only while the push-ups last: they are never saved. */
@Composable
fun FacesRow(faces: List<ImageBitmap?>, target: Int, modifier: Modifier = Modifier) {
    val n = target.coerceIn(0, 10)
    if (n == 0) return
    Canvas(modifier.testTag("gate-faces")) {
        val r = (size.width / n / 2 * .82f).coerceAtMost(size.height / 2)
        val step = (2 * r / .82f)
        val x0 = center.x - step * (n - 1) / 2
        for (i in 0 until n) {
            val c = Offset(x0 + i * step, center.y)
            // More than ten push-ups: a circle stands for several of them.
            val j = if (target <= 10) i else ((i + 1) * target / n) - 1
            drawCircle(Color.White.copy(alpha = .2f), r, c)
            val f = faces.getOrNull(j)
            if (f != null) {
                val side = minOf(f.width, f.height)
                val clip = Path().apply { addOval(androidx.compose.ui.geometry.Rect(c, r)) }
                drawContext.canvas.save(); drawContext.canvas.clipPath(clip)
                drawImage(f, IntOffset((f.width - side) / 2, ((f.height - side) * .3f).toInt()), IntSize(side, side), IntOffset((c.x - r).toInt(), (c.y - r).toInt()), IntSize((2 * r).toInt() + 1, (2 * r).toInt() + 1), filterQuality = FilterQuality.Medium)
                drawContext.canvas.restore()
            } else if (j < faces.size) drawCircle(Color(0xFFFFC83D), r * .8f, c)
        }
    }
}

@Preview
@Composable
private fun TokiPushPreview() {
    Row(Modifier.background(Color.Black).padding(12.dp)) {
        listOf(Triple(0, 0f, false), Triple(6, .7f, false), Triple(8, 1f, false)).forEach { (n, d, o) ->
            TokiPush(n, 10, d, o, Modifier.size(150.dp, 107.dp).clip(RoundedCornerShape(18.dp)), still = true); Spacer(Modifier.width(8.dp))
        }
    }
}

@Preview
@Composable
private fun FacesRowPreview() {
    Box(Modifier.background(Color.Black)) { FacesRow(listOf(null, null, ImageBitmap(40, 40)), 10, Modifier.size(340.dp, 34.dp)) }
}
