package com.riziuzi.bamboo.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.riziuzi.bamboo.core.Rules
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** "1 h 30 min" style length. */
fun lengthLabel(minutes: Int): String {
    val h = minutes / 60
    val m = minutes % 60
    return when {
        h == 0 -> "$m min"
        m == 0 -> "$h h"
        else -> "$h h $m min"
    }
}

fun sessionsLabel(minutes: Int): String {
    val n = Rules.sessionsFor(minutes)
    return if (n == 1) "1 session · one voice check at the end" else "$n sessions · a voice check every 30 min"
}

/** Bottom sheet to choose the focus length on a ruler (30-minute steps). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimerSheet(
    initial: Int,
    onDismiss: () -> Unit,
    onStart: (Int) -> Unit,
    desk: Boolean = false,
    onDesk: (Boolean) -> Unit = {},
) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var minutes by remember { mutableIntStateOf(initial) }
    var started by remember { mutableStateOf(false) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = state,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = Bamboo.Card,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp).navigationBarsPadding().testTag("timer-sheet"),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Round 3: no lines of text. Two modes with tiny labels, the same fixed-needle dial as the home, and the
            // checks as round icons (hold one for a one-line hint).
            androidx.compose.foundation.layout.Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(18.dp)) {
                ModeTile("Stopwatch", minutes <= 0, "mode-stopwatch", { minutes = 0 }) { on -> StopwatchIcon(on) }
                ModeTile("Timer", minutes > 0, "mode-timer", { if (minutes <= 0) minutes = 25 }) { on -> HourglassIcon(on) }
            }
            Spacer(Modifier.height(6.dp))
            com.riziuzi.bamboo.ui.home.TapeDial(
                count = com.riziuzi.bamboo.ui.home.DialSteps.size,
                index = com.riziuzi.bamboo.ui.home.dialIndex(minutes),
                onIndex = { minutes = com.riziuzi.bamboo.ui.home.DialSteps[it] },
                text = { com.riziuzi.bamboo.ui.home.timerText(com.riziuzi.bamboo.ui.home.DialSteps[it]) },
                tall = { com.riziuzi.bamboo.ui.home.DialSteps[it] % 30 == 0 },
                icon = { if (it == 0) com.riziuzi.bamboo.ui.home.DialIcon.STOPWATCH else null },
                ink = Bamboo.Ink, marks = androidx.compose.ui.graphics.Color(0xFF788882), needle = Bamboo.Emerald,
                alwaysRuler = true, digitSize = 52.sp, stepDp = 17.dp,
                digitsTag = "timer-readout",
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            var tip by remember { mutableStateOf<String?>(null) }
            androidx.compose.foundation.layout.Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(20.dp)) {
                CheckIcon(on = true, tag = "check-voice", onTap = null, onHold = { tip = "A voice check every 30 min · always on" }) { MicGlyph() }
                CheckIcon(on = desk, tag = "desk-toggle", onTap = { onDesk(!desk) }, onHold = { tip = "Desk camera · a rarer plant" }, spark = desk) { FaceFrameGlyph(desk) }
            }
            LaunchedEffect(tip) { if (tip != null) { kotlinx.coroutines.delay(1800); tip = null } }
            androidx.compose.animation.AnimatedContent(tip, label = "tip") { t ->
                Text(t ?: "", fontSize = 13.sp, color = Bamboo.InkSoft, modifier = Modifier.height(30.dp).padding(top = 7.dp).testTag("sheet-tip"))
            }
            Button(
                onClick = {
                    // Once only (no double start, Ch 18.3 step 31). The block starts now while the sheet slides
                    // away, so the grove turns forest-teal behind it (steps 4, 13, 21).
                    if (started) return@Button
                    started = true
                    onStart(minutes)
                    scope.launch { state.hide() }.invokeOnCompletion { onDismiss() }
                },
                modifier = Modifier.fillMaxWidth(0.7f).height(52.dp).testTag("sheet-start"),
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(containerColor = Bamboo.Emerald, contentColor = androidx.compose.ui.graphics.Color.White),
            ) {
                Text(if (minutes <= 0) "Start stopwatch" else "Start focus", style = androidx.compose.material3.MaterialTheme.typography.labelLarge)
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

private val SheetGreen = androidx.compose.ui.graphics.Color(0xFF2F9E73)
private val SheetGrey = androidx.compose.ui.graphics.Color(0xFF7D8C86)

/** A mode: a rounded tile with its symbol, and a tiny word under it. */
@Composable
private fun ModeTile(label: String, on: Boolean, tag: String, onClick: () -> Unit, icon: @Composable (Boolean) -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clip(RoundedCornerShape(22.dp)).clickable(onClick = onClick).testTag(tag)) {
        Box(
            Modifier.size(96.dp, 72.dp).clip(RoundedCornerShape(22.dp))
                .background(if (on) androidx.compose.ui.graphics.Color(0xFFEEF8F3) else androidx.compose.ui.graphics.Color.Transparent)
                .border(2.dp, if (on) SheetGreen else androidx.compose.ui.graphics.Color(0xFFE3E8E5), RoundedCornerShape(22.dp)),
            contentAlignment = Alignment.Center,
        ) { icon(on) }
        Text(label, fontSize = 12.sp, letterSpacing = 0.2.sp, color = if (on) SheetGreen else androidx.compose.ui.graphics.Color(0xFF8A9792), modifier = Modifier.padding(top = 4.dp))
    }
}

/** A stopwatch whose hand goes round. */
@Composable
private fun StopwatchIcon(on: Boolean) {
    val turn = if (Motion.calm) 0f else androidx.compose.animation.core.rememberInfiniteTransition(label = "hand").animateFloat(
        0f, 360f, androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(6000, easing = androidx.compose.animation.core.LinearEasing)), label = "a",
    ).value
    val c = if (on) SheetGreen else SheetGrey
    Canvas(Modifier.size(45.dp, 48.dp)) {
        val u = size.width / 36f
        val ctr = Offset(18 * u, 22 * u)
        drawCircle(c, 12 * u, ctr, style = androidx.compose.ui.graphics.drawscope.Stroke(2 * u))
        drawLine(c, Offset(18 * u, 6 * u), Offset(18 * u, 10 * u), 2 * u, cap = androidx.compose.ui.graphics.StrokeCap.Round)
        drawLine(c, Offset(15 * u, 6 * u), Offset(21 * u, 6 * u), 2 * u, cap = androidx.compose.ui.graphics.StrokeCap.Round)
        val a = Math.toRadians(turn.toDouble() - 90)
        drawLine(c, ctr, Offset(ctr.x + (8 * u * kotlin.math.cos(a)).toFloat(), ctr.y + (8 * u * kotlin.math.sin(a)).toFloat()), 2 * u, cap = androidx.compose.ui.graphics.StrokeCap.Round)
    }
}

/** An hourglass with a thread of sand falling. */
@Composable
private fun HourglassIcon(on: Boolean) {
    val flow = if (Motion.calm) 0f else androidx.compose.animation.core.rememberInfiniteTransition(label = "sand").animateFloat(
        8f, 0f, androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(2400, easing = androidx.compose.animation.core.LinearEasing)), label = "s",
    ).value
    val c = if (on) SheetGreen else SheetGrey
    val sand = androidx.compose.ui.graphics.Color(0xFFC9A35C)
    Canvas(Modifier.size(37.dp, 48.dp)) {
        val u = size.width / 30f
        val st = androidx.compose.ui.graphics.drawscope.Stroke(2 * u, cap = androidx.compose.ui.graphics.StrokeCap.Round)
        drawLine(c, Offset(6 * u, 4 * u), Offset(24 * u, 4 * u), 2 * u, cap = androidx.compose.ui.graphics.StrokeCap.Round)
        drawLine(c, Offset(6 * u, 36 * u), Offset(24 * u, 36 * u), 2 * u, cap = androidx.compose.ui.graphics.StrokeCap.Round)
        val glass = androidx.compose.ui.graphics.Path().apply {
            moveTo(8 * u, 4 * u); cubicTo(8 * u, 14 * u, 22 * u, 14 * u, 22 * u, 20 * u); cubicTo(22 * u, 26 * u, 8 * u, 26 * u, 8 * u, 36 * u)
            moveTo(22 * u, 4 * u); cubicTo(22 * u, 14 * u, 8 * u, 14 * u, 8 * u, 20 * u); cubicTo(8 * u, 26 * u, 22 * u, 26 * u, 22 * u, 36 * u)
        }
        drawPath(glass, c, style = st)
        drawLine(
            sand, Offset(15 * u, 18 * u), Offset(15 * u, 30 * u), 2 * u,
            pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(2 * u, 2 * u), flow * u),
        )
        drawLine(sand, Offset(10 * u, 34 * u), Offset(20 * u, 34 * u), 2.5f * u, cap = androidx.compose.ui.graphics.StrokeCap.Round)
    }
}

/** A round check icon: a soft disc, a green ring when on; hold it for its hint. [spark] adds the gold star. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun CheckIcon(on: Boolean, tag: String, onTap: (() -> Unit)?, onHold: () -> Unit, spark: Boolean = false, glyph: @Composable () -> Unit) {
    val haptic = LocalHapticFeedback.current
    val sparkK by androidx.compose.animation.core.animateFloatAsState(if (spark) 1f else 0f, Motion.noBounce(), label = "spark")
    Box(Modifier.size(70.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier.size(66.dp).clip(androidx.compose.foundation.shape.CircleShape)
                .background(if (on) androidx.compose.ui.graphics.Color(0xFFE4F5EC) else androidx.compose.ui.graphics.Color(0xFFF2F5F4))
                .border(2.dp, if (on) SheetGreen else androidx.compose.ui.graphics.Color.Transparent, androidx.compose.foundation.shape.CircleShape)
                .combinedClickable(onClick = { onTap?.invoke() }, onLongClick = { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); onHold() })
                .testTag(tag),
            contentAlignment = Alignment.Center,
        ) { glyph() }
        if (sparkK > 0.01f) {
            Canvas(Modifier.align(Alignment.TopEnd).size(24.dp).graphicsLayer { scaleX = 0.5f + 0.5f * sparkK; scaleY = scaleX; alpha = sparkK; rotationZ = -30f * (1f - sparkK) }) {
                drawCircle(androidx.compose.ui.graphics.Color.White, size.minDimension / 2f)
                val u = size.width / 18f
                val star = androidx.compose.ui.graphics.Path().apply {
                    moveTo(9 * u, 3 * u); lineTo(10.4f * u, 7.1f * u); lineTo(14.5f * u, 9 * u); lineTo(10.4f * u, 10.4f * u)
                    lineTo(9 * u, 14.5f * u); lineTo(7.6f * u, 10.4f * u); lineTo(3.5f * u, 9 * u); lineTo(7.6f * u, 7.1f * u); close()
                }
                drawPath(star, androidx.compose.ui.graphics.Color(0xFFC9A35C))
            }
        }
    }
}

@Composable
private fun MicGlyph() {
    Canvas(Modifier.size(29.dp)) {
        val u = size.width / 14f
        drawRoundRect(SheetGreen, Offset(4.5f * u, 1 * u), androidx.compose.ui.geometry.Size(5 * u, 8 * u), androidx.compose.ui.geometry.CornerRadius(2.5f * u))
        drawArc(SheetGreen, 0f, 180f, false, Offset(2.5f * u, 2.5f * u), androidx.compose.ui.geometry.Size(9 * u, 9 * u), style = androidx.compose.ui.graphics.drawscope.Stroke(1.3f * u, cap = androidx.compose.ui.graphics.StrokeCap.Round))
        drawLine(SheetGreen, Offset(7 * u, 11.5f * u), Offset(7 * u, 13 * u), 1.3f * u, cap = androidx.compose.ui.graphics.StrokeCap.Round)
    }
}

/** A face in a camera frame; while on, a green scan line moves over it. */
@Composable
private fun FaceFrameGlyph(on: Boolean) {
    val scan = if (Motion.calm || !on) 0f else androidx.compose.animation.core.rememberInfiniteTransition(label = "scan").animateFloat(
        -5f, 5f, androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(1200, easing = androidx.compose.animation.core.FastOutSlowInEasing), androidx.compose.animation.core.RepeatMode.Reverse), label = "y",
    ).value
    val ink = androidx.compose.ui.graphics.Color(0xFF4B5A54)
    Canvas(Modifier.size(35.dp)) {
        val u = size.width / 26f
        val st = androidx.compose.ui.graphics.drawscope.Stroke(1.6f * u, cap = androidx.compose.ui.graphics.StrokeCap.Round)
        val corners = androidx.compose.ui.graphics.Path().apply {
            moveTo(3 * u, 8 * u); lineTo(3 * u, 4 * u); lineTo(7 * u, 4 * u)
            moveTo(19 * u, 4 * u); lineTo(23 * u, 4 * u); lineTo(23 * u, 8 * u)
            moveTo(23 * u, 18 * u); lineTo(23 * u, 22 * u); lineTo(19 * u, 22 * u)
            moveTo(7 * u, 22 * u); lineTo(3 * u, 22 * u); lineTo(3 * u, 18 * u)
        }
        drawPath(corners, ink, style = st)
        drawCircle(ink, 3.4f * u, Offset(13 * u, 11 * u))
        val body = androidx.compose.ui.graphics.Path().apply {
            moveTo(7.5f * u, 19 * u); cubicTo(8.3f * u, 16 * u, 10.5f * u, 14.6f * u, 13 * u, 14.6f * u)
            cubicTo(15.5f * u, 14.6f * u, 17.7f * u, 16 * u, 18.5f * u, 19 * u); close()
        }
        drawPath(body, ink)
        if (on) drawLine(SheetGreen, Offset(5 * u, (13 + scan) * u), Offset(21 * u, (13 + scan) * u), 1.3f * u)
    }
}

@androidx.compose.ui.tooling.preview.Preview(widthDp = 300, heightDp = 110)
@Composable
private fun ModeTilesPreview() {
    androidx.compose.foundation.layout.Row(Modifier.background(Bamboo.Card).padding(12.dp), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(18.dp)) {
        ModeTile("Stopwatch", true, "a", {}) { StopwatchIcon(it) }
        ModeTile("Timer", false, "b", {}) { HourglassIcon(it) }
    }
}

@androidx.compose.ui.tooling.preview.Preview(widthDp = 200, heightDp = 90)
@Composable
private fun CheckIconsPreview() {
    androidx.compose.foundation.layout.Row(Modifier.background(Bamboo.Card).padding(8.dp)) {
        CheckIcon(true, "v", null, {}) { MicGlyph() }
        CheckIcon(true, "c", {}, {}, spark = true) { FaceFrameGlyph(true) }
    }
}

/** "25m", "1h 30m"; the stopwatch is "⏱". */
private fun rulerLabel(m: Int): String = if (m <= 0) "⏱" else lengthLabel(m).replace(" min", "m").replace(" h", "h")

/** A horizontal ruler over the focus lengths (5 minutes to 4 hours); drag or tap to pick, a light haptic at each step. */
@Composable
fun LengthRuler(value: Int, onChange: (Int) -> Unit) {
    StepRuler(Rules.FOCUS_STEPS, Rules.snapMinutes(value), ::rulerLabel, onChange, minorTicks = 0)
}

@androidx.compose.ui.tooling.preview.Preview(widthDp = 400, heightDp = 90)
@Composable
private fun LengthRulerPreview() {
    Box(Modifier.background(Bamboo.Card)) { LengthRuler(45) {} }
}

/** A horizontal ruler over [steps]; the value under the centre line is chosen. Drag or tap, with a haptic tick. */
@Composable
fun StepRuler(steps: List<Int>, value: Int, label: (Int) -> String, onChange: (Int) -> Unit, minorTicks: Int = 2) {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val stepPx = with(density) { 64.dp.toPx() }
    val indexOf = { m: Int -> steps.indexOf(m).let { if (it >= 0) it else steps.indexOfFirst { s -> s >= m }.coerceAtLeast(0) } }
    val offset = remember(steps.first(), steps.size) { Animatable(indexOf(value) * stepPx) }
    LaunchedEffect(value, steps.first()) {
        val target = indexOf(value) * stepPx
        if (!offset.isRunning && kotlin.math.abs(offset.value - target) > 1f) offset.snapTo(target)
    }
    fun pick(i: Int) {
        val clamped = i.coerceIn(0, steps.lastIndex)
        if (steps[clamped] != value) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onChange(steps[clamped])
    }
    Box(Modifier.fillMaxWidth().height(72.dp).testTag("length-ruler"), contentAlignment = Alignment.Center) {
        Canvas(
            Modifier.fillMaxWidth().height(72.dp)
                .pointerInput(steps.first(), steps.size) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            val i = (offset.value / stepPx).roundToInt()
                            scope.launch { offset.animateTo(i.coerceIn(0, steps.lastIndex) * stepPx, Motion.noBounce()) }
                            pick(i)
                        },
                    ) { change, dx ->
                        change.consume()
                        scope.launch {
                            val v = (offset.value - dx).coerceIn(0f, steps.lastIndex * stepPx)
                            offset.snapTo(v)
                            pick((v / stepPx).roundToInt())
                        }
                    }
                }
                .pointerInput(steps.first(), steps.size) {
                    detectTapGestures { pos ->
                        val i = ((offset.value + pos.x - size.width / 2f) / stepPx).roundToInt().coerceIn(0, steps.lastIndex)
                        scope.launch { offset.animateTo(i * stepPx, Motion.noBounce()) }
                        pick(i)
                    }
                },
        ) {
            val mid = size.width / 2f
            val paint = android.graphics.Paint().apply {
                isAntiAlias = true
                textAlign = android.graphics.Paint.Align.CENTER
                textSize = 12.sp.toPx()
                typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
            }
            steps.forEachIndexed { i, m ->
                val x = mid + i * stepPx - offset.value
                if (x < -stepPx || x > size.width + stepPx) return@forEachIndexed
                val near = kotlin.math.abs(x - mid) < stepPx / 2
                drawLine(
                    color = if (near) Bamboo.Emerald else Bamboo.Track,
                    start = Offset(x, size.height * 0.18f),
                    end = Offset(x, size.height * 0.52f),
                    strokeWidth = (if (near) 3.dp else 2.dp).toPx(),
                )
                if (i < steps.lastIndex) for (k in 1..minorTicks) {
                    val xm = x + stepPx * k / (minorTicks + 1f)
                    drawLine(Bamboo.Track, Offset(xm, size.height * 0.26f), Offset(xm, size.height * 0.44f), strokeWidth = 1.dp.toPx())
                }
                paint.color = if (near) android.graphics.Color.parseColor("#1E2B26") else android.graphics.Color.parseColor("#8A9690")
                drawIntoCanvas { it.nativeCanvas.drawText(label(m), x, size.height * 0.86f, paint) }
            }
            drawLine(Bamboo.Emerald.copy(alpha = 0.35f), Offset(mid, 0f), Offset(mid, size.height * 0.6f), strokeWidth = 1.dp.toPx())
        }
    }
}
