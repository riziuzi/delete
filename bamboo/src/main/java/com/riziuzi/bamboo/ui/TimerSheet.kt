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
            Text("Timer", style = androidx.compose.material3.MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), color = Bamboo.Ink)
            Text(
                if (minutes <= 0) "Count up, and stop when you are done" else "Set a duration and count down",
                style = androidx.compose.material3.MaterialTheme.typography.bodySmall, color = Bamboo.InkSoft,
            )
            Spacer(Modifier.height(14.dp))
            Text(
                if (minutes <= 0) "Stopwatch" else lengthLabel(minutes),
                style = TabularDigits.copy(fontSize = 34.sp, fontWeight = FontWeight.Light),
                color = Bamboo.Ink,
                modifier = Modifier.testTag("timer-readout"),
            )
            Text(
                if (minutes <= 0) "The plant grows in ${Rules.STOPWATCH_GROW_MINUTES} min · a voice check every 30 min" else sessionsLabel(minutes),
                style = androidx.compose.material3.MaterialTheme.typography.bodyMedium, color = Bamboo.InkSoft,
            )
            Spacer(Modifier.height(18.dp))
            // The stopwatch sits at the left end of the ruler, as on the home's timer.
            StepRuler(listOf(0) + Rules.FOCUS_STEPS, if (minutes <= 0) 0 else Rules.snapMinutes(minutes), ::rulerLabel, { minutes = it })
            Spacer(Modifier.height(18.dp))
            // The optional desk-camera check (Ch 2 and 8, from Utho).
            androidx.compose.foundation.layout.Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Bamboo.Paper)
                    .clickable { onDesk(!desk) }.padding(horizontal = 16.dp, vertical = 12.dp).testTag("desk-toggle"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f).padding(end = 12.dp)) {
                    Text("Desk camera check", style = androidx.compose.material3.MaterialTheme.typography.titleSmall, color = Bamboo.Ink)
                    Text(
                        "Prop the phone facing you. A photo 3–4 times an hour checks you're at the desk; it is checked on the phone and deleted at once. Verified sessions grow rarer plants.",
                        style = androidx.compose.material3.MaterialTheme.typography.bodySmall, color = Bamboo.InkSoft,
                    )
                }
                androidx.compose.material3.Switch(
                    checked = desk, onCheckedChange = { onDesk(it) },
                    colors = androidx.compose.material3.SwitchDefaults.colors(
                        checkedTrackColor = Bamboo.Emerald, checkedThumbColor = androidx.compose.ui.graphics.Color.White,
                    ),
                )
            }
            Spacer(Modifier.height(18.dp))
            Button(
                onClick = {
                    // Once only (no double start, Ch 18.3 step 31). The block starts now while the sheet slides
                    // away, so the grove turns forest-teal behind it (steps 4, 13, 21).
                    if (started) return@Button
                    started = true
                    onStart(minutes)
                    scope.launch { state.hide() }.invokeOnCompletion { onDismiss() }
                },
                modifier = Modifier.fillMaxWidth(0.7f).height(50.dp).testTag("sheet-start"),
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(containerColor = Bamboo.Emerald, contentColor = androidx.compose.ui.graphics.Color.White),
            ) {
                Text("Start focus", style = androidx.compose.material3.MaterialTheme.typography.labelLarge)
            }
            Spacer(Modifier.height(20.dp))
        }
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
