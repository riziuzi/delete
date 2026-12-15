package com.riziuzi.bamboo.ui.home

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.riziuzi.bamboo.core.Rules
import com.riziuzi.bamboo.ui.Bamboo
import com.riziuzi.bamboo.ui.TabularDigits
import com.riziuzi.bamboo.ui.clock
import com.riziuzi.bamboo.ui.pressScale
import kotlin.math.abs
import kotlin.math.roundToInt

// ---------------------------------------------------------------- the dial's steps (pure)

/** The timer's steps: 0 is the stopwatch, then 5 minutes to 4 hours (D7, D8). */
internal val DialSteps: List<Int> = listOf(0) + Rules.FOCUS_STEPS

/** The step a length sits on (an off-step length snaps to the nearest step). */
internal fun dialIndex(minutes: Int): Int =
    if (minutes <= 0) 0 else DialSteps.indexOf(Rules.snapMinutes(minutes)).coerceAtLeast(1)

/** Finger left = shorter, right = longer: the step after a drag of [dxPx] from [start], [stepPx] per step. */
internal fun dialStep(start: Int, dxPx: Float, stepPx: Float): Int =
    (start + (dxPx / stepPx).roundToInt()).coerceIn(0, DialSteps.lastIndex)

/** "25:00", "1:30:00"; the stopwatch reads "00:00". */
internal fun timerText(minutes: Int): String = if (minutes <= 0) "00:00" else clock(minutes * 60_000L)

private val Shade = Shadow(Color.Black.copy(alpha = 0.18f), Offset(0f, 2f), 8f)

// ---------------------------------------------------------------- coins

/** A gold coin: a warm rim, a soft dome, an embossed bamboo leaf and a little shine. */
@Composable
internal fun CoinGlyph(size: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        val r = this.size.minDimension / 2f
        val c = center
        drawCircle(Color(0xFF8E5E17), r, c + Offset(0f, r * 0.08f))
        drawCircle(Brush.radialGradient(listOf(Color(0xFFFFF2B8), Color(0xFFF6C65A), Color(0xFFD6952A)), c + Offset(-r * 0.32f, -r * 0.38f), r * 1.5f), r * 0.93f, c)
        drawCircle(Color(0xFFB27820).copy(alpha = 0.55f), r * 0.68f, c, style = Stroke(r * 0.08f))
        // The leaf, pressed into the coin.
        val leaf = Path().apply {
            moveTo(c.x - r * 0.34f, c.y + r * 0.30f)
            cubicTo(c.x - r * 0.30f, c.y - r * 0.18f, c.x + r * 0.10f, c.y - r * 0.38f, c.x + r * 0.36f, c.y - r * 0.34f)
            cubicTo(c.x + r * 0.30f, c.y + r * 0.02f, c.x - r * 0.02f, c.y + r * 0.30f, c.x - r * 0.34f, c.y + r * 0.30f)
            close()
        }
        drawPath(leaf, Color(0xFFB27820).copy(alpha = 0.75f))
        drawLine(Color(0xFFFFE9A6).copy(alpha = 0.8f), Offset(c.x - r * 0.3f, c.y + r * 0.26f), Offset(c.x + r * 0.28f, c.y - r * 0.28f), r * 0.06f, cap = StrokeCap.Round)
        drawArc(
            Color.White.copy(alpha = 0.7f), 200f, 55f, false,
            topLeft = Offset(c.x - r * 0.78f, c.y - r * 0.78f), size = Size(r * 1.56f, r * 1.56f),
            style = Stroke(r * 0.1f, cap = StrokeCap.Round),
        )
    }
}

/** The coin balance at the top right: a glass pill with the gold coin and the count rolling to its new value (D1). */
@Composable
internal fun CoinChip(coins: Int?, modifier: Modifier = Modifier) {
    val shown by animateIntAsState(coins ?: 0, tween(700, easing = FastOutSlowInEasing), label = "coins")
    Row(
        modifier.clip(RoundedCornerShape(50))
            .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.24f), Color.White.copy(alpha = 0.10f))))
            .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.45f), Color.White.copy(alpha = 0.12f))), RoundedCornerShape(50))
            .padding(start = 5.dp, end = 12.dp, top = 4.dp, bottom = 4.dp)
            .testTag("coins"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CoinGlyph(22.dp)
        Spacer(Modifier.width(7.dp))
        Text(
            if (coins == null) "" else "$shown",
            style = TabularDigits.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, shadow = Shade),
            color = Color.White,
        )
    }
}

// ---------------------------------------------------------------- tag and title

/** "● Maths ›": the session's tag; tap to open the tag sheet (null [onClick] = shown only). */
@Composable
internal fun TagLine(name: String?, color: Color?, onClick: (() -> Unit)?, modifier: Modifier = Modifier) {
    Row(
        modifier.clip(RoundedCornerShape(50))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick).testTag("tag-pill") else Modifier.testTag("focus-tag"))
            .padding(horizontal = 6.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(color ?: Color.White.copy(alpha = 0.5f)))
        Spacer(Modifier.width(6.dp))
        Text(name ?: "Choose a tag", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color.White, style = TextStyle(shadow = Shade))
        if (onClick != null) Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = Color.White.copy(alpha = 0.8f), modifier = Modifier.size(16.dp))
    }
}

/** "Add session title…": a one-line field under the tag (D2). */
@Composable
internal fun TitleField(title: String, onTitle: (String) -> Unit, modifier: Modifier = Modifier) {
    BasicTextField(
        value = title,
        onValueChange = { onTitle(it.replace('\n', ' ').take(60)) },
        singleLine = true,
        textStyle = TextStyle(fontSize = 13.sp, color = Color.White.copy(alpha = 0.85f), shadow = Shade),
        cursorBrush = SolidColor(Color.White),
        modifier = modifier.padding(horizontal = 6.dp, vertical = 2.dp).widthIn(min = 140.dp).testTag("title-field"),
        decorationBox = { inner ->
            Box {
                if (title.isEmpty()) Text("Add session title…", fontSize = 13.sp, color = Color.White.copy(alpha = 0.55f))
                inner()
            }
        },
    )
}

// ---------------------------------------------------------------- the timer

/** Space between two ticks of the ruler; the marker moves this far per step, so it stays under the finger. */
internal val DialStepDp = 9.dp

/**
 * The big timer on the home (D5–D9). Under it, a still ruler (the stopwatch at its left end, 4 hours at its right)
 * with a marker at the chosen length. Press and slide: the marker follows the finger step by step with a haptic tick
 * (left = shorter, all the way left = the stopwatch). Tap: the timer sheet.
 */
@Composable
internal fun TimerDial(minutes: Int, onChange: (Int) -> Unit, onTap: () -> Unit, modifier: Modifier = Modifier) {
    val view = LocalView.current
    val density = LocalDensity.current
    val stepPx = with(density) { DialStepDp.toPx() }
    val latest by rememberUpdatedState(minutes)
    val change by rememberUpdatedState(onChange)
    var dragging by remember { mutableStateOf(false) }
    var startIdx by remember { mutableIntStateOf(0) }
    var acc by remember { mutableFloatStateOf(0f) }
    val ruler by animateFloatAsState(if (dragging) 1f else 0.55f, tween(if (dragging) 140 else 480), label = "ruler")
    val lift by animateFloatAsState(if (dragging) 1.06f else 1f, tween(160), label = "lift")

    Column(
        modifier.pointerInput(stepPx) {
            detectHorizontalDragGestures(
                onDragStart = {
                    dragging = true
                    startIdx = dialIndex(latest)
                    acc = 0f
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                },
                onDragEnd = { dragging = false },
                onDragCancel = { dragging = false },
            ) { c, dx ->
                c.consume()
                acc += dx
                val i = dialStep(startIdx, acc, stepPx)
                if (DialSteps[i] != latest) {
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    change(DialSteps[i])
                }
            }
        }.testTag("timer-dial"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.clip(RoundedCornerShape(20.dp))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onTap)
                .padding(horizontal = 18.dp)
                .testTag("length-pill"),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                timerText(minutes),
                style = TabularDigits.copy(fontSize = (58 * lift).sp, fontWeight = FontWeight.Light, shadow = Shade),
                color = Color.White,
                modifier = Modifier.testTag("planned-length"),
            )
        }
        Box(Modifier.fillMaxWidth().height(30.dp), contentAlignment = Alignment.Center) {
            // The marker sits on the step the finger has reached (it snaps, so it never sits between two ticks).
            val pos = if (dragging) dialStep(startIdx, acc, stepPx).toFloat() else dialIndex(minutes).toFloat()
            DialRuler(pos, Modifier.width(DialStepDp * DialSteps.lastIndex + 24.dp).height(26.dp).alpha(ruler))
        }
    }
}

/**
 * The still ruler under the timer: the stopwatch at the left end, then a tick per step (tall every 30 minutes) up
 * to 4 hours at the right; the marker stands at [pos] (a step index). Like a slider: the marker moves, not the ticks.
 */
@Composable
internal fun DialRuler(pos: Float, modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    val stepPx = with(density) { DialStepDp.toPx() }
    Canvas(modifier) {
        val x0 = (size.width - stepPx * DialSteps.lastIndex) / 2f
        val base = size.height * 0.8f
        val markX = x0 + pos * stepPx
        for (i in DialSteps.indices) {
            val x = x0 + i * stepPx
            val m = DialSteps[i]
            // Ticks near the marker are a little brighter.
            val a = 0.35f + 0.5f * (1f - (abs(x - markX) / (stepPx * 6f)).coerceIn(0f, 1f))
            if (m == 0) {
                // A small stopwatch.
                val c = Offset(x, base - 7.dp.toPx())
                val r = 4.5.dp.toPx()
                drawCircle(Color.White.copy(alpha = a), r, c, style = Stroke(1.3.dp.toPx()))
                drawLine(Color.White.copy(alpha = a), Offset(c.x, c.y - r - 2.dp.toPx()), Offset(c.x, c.y - r), 1.5.dp.toPx())
                drawLine(Color.White.copy(alpha = a), c, Offset(c.x + r * 0.5f, c.y - r * 0.5f), 1.1.dp.toPx(), cap = StrokeCap.Round)
                continue
            }
            val tall = m % 60 == 0
            val len = (if (tall) 12 else 6).dp.toPx()
            drawLine(Color.White.copy(alpha = a * (if (tall) 1f else 0.7f)), Offset(x, base - len), Offset(x, base), (if (tall) 1.5f else 1.1f).dp.toPx(), cap = StrokeCap.Round)
        }
        if (pos > 0.5f) drawLine(Color.White, Offset(markX, base - 18.dp.toPx()), Offset(markX, base + 3.dp.toPx()), 2.2.dp.toPx(), cap = StrokeCap.Round)
        else drawCircle(Color.White.copy(alpha = 0.22f), 9.dp.toPx(), Offset(markX, base - 7.dp.toPx()))
    }
}

/** The white Start pill: soft shadow, gives a little under the thumb. */
@Composable
internal fun StartPill(text: String, textColor: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    Box(
        modifier.width(210.dp).height(52.dp).pressScale(src)
            .shadow(6.dp, RoundedCornerShape(50), ambientColor = Color.Black.copy(alpha = 0.14f), spotColor = Color.Black.copy(alpha = 0.14f))
            .clip(RoundedCornerShape(50)).background(Color.White)
            .clickable(interactionSource = src, indication = LocalIndication.current, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = textColor, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
    }
}

// ---------------------------------------------------------------- focus

/** Tap to play or mute the focus sound; long-press to change it (F5). The home's calm pill says what is playing. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SoundButton(on: Boolean, onToggle: () -> Unit, onChange: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier.size(40.dp).clip(CircleShape).background(Color.White.copy(alpha = if (on) 0.2f else 0.12f))
            .combinedClickable(onClick = onToggle, onLongClick = onChange).testTag("sound"),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            if (on) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
            contentDescription = if (on) "Mute the focus sound" else "Play the focus sound",
            tint = Color.White.copy(alpha = if (on) 1f else 0.8f), modifier = Modifier.size(20.dp),
        )
    }
}

/** The running time (F12): big and light; while paused it dims and breathes. */
@Composable
internal fun FocusClock(time: String, paused: Boolean, modifier: Modifier = Modifier) {
    val dim by animateFloatAsState(if (paused) 0.55f else 1f, tween(400), label = "dim")
    Text(
        time,
        style = TabularDigits.copy(fontSize = 56.sp, fontWeight = FontWeight.Light, shadow = Shade),
        color = Color.White.copy(alpha = dim),
        textAlign = TextAlign.Center,
        modifier = modifier.testTag("countdown"),
    )
}

/** What the desk camera last saw: waiting for its first photo, a face, or nobody. */
internal enum class CamMark { WAITING, SEEN, MISSED }

/**
 * The checks that are on, as small bubbles under the time, no words: the voice check (its ring fills as the next one
 * nears; [voiceDue] 0..1) and, only when the desk camera is on, the camera (a dot: green = seen, red = missed). While
 * paused, a pause mark with the minutes left before it carries on by itself.
 */
@Composable
internal fun CheckBubbles(voiceDue: Float, cam: CamMark?, pausedLeft: String?, modifier: Modifier = Modifier, onCamera: (() -> Unit)? = null) {
    Row(modifier.testTag("check-bubbles"), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        if (pausedLeft != null) {
            Row(
                Modifier.height(28.dp).clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.14f)).padding(horizontal = 10.dp)
                    .testTag("paused-mark"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Pause, contentDescription = "Paused", tint = Color.White.copy(alpha = 0.9f), modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text(pausedLeft, style = TabularDigits.copy(fontSize = 12.sp), color = Color.White.copy(alpha = 0.85f))
            }
            return@Row
        }
        Bubble(Icons.Rounded.Mic, "Voice check-in on", ring = voiceDue, dot = null, tag = "bubble-voice")
        if (cam != null) {
            val dot = when (cam) {
                CamMark.WAITING -> null
                CamMark.SEEN -> Color(0xFF9BE8A8)
                CamMark.MISSED -> MissedRed
            }
            Bubble(Icons.Rounded.PhotoCamera, "Desk camera on", ring = null, dot = dot, tag = "bubble-camera", onClick = onCamera)
        }
    }
}

/** The red of a check that went unanswered (on the lanterns, the ring and the camera bubble). */
internal val MissedRed = Color(0xFFFF7468)

@Composable
private fun Bubble(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, ring: Float?, dot: Color?, tag: String, onClick: (() -> Unit)? = null) {
    // A 28 dp bubble inside a 44 dp touch area when it opens something (the camera opens the desk photos).
    val tap = if (onClick != null) Modifier.size(44.dp).clip(CircleShape).clickable(onClick = onClick) else Modifier
    Box(tap.testTag(tag), contentAlignment = Alignment.Center) { Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(Color.White.copy(alpha = 0.13f))
            if (ring != null) {
                val sw = 1.6.dp.toPx()
                drawArc(
                    Color.White.copy(alpha = 0.7f), -90f, 360f * ring.coerceIn(0f, 1f), false,
                    topLeft = Offset(sw / 2, sw / 2), size = Size(size.width - sw, size.height - sw), style = Stroke(sw, cap = StrokeCap.Round),
                )
            }
            if (dot != null) {
                val c = Offset(size.width * 0.84f, size.height * 0.16f)
                drawCircle(Color.Black.copy(alpha = 0.25f), 4.2.dp.toPx(), c)
                drawCircle(dot, 3.2.dp.toPx(), c)
            }
        }
        Icon(icon, contentDescription = label, tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(14.dp))
    } }
}

/** The block's sessions as small dots by the tag (filled = done, ringed = now); a stopwatch shows its icon. */
@Composable
internal fun SessionDots(total: Int, done: Int, stopwatch: Boolean, modifier: Modifier = Modifier) {
    if (stopwatch) {
        Icon(Icons.Rounded.Timer, contentDescription = "Stopwatch", tint = Color.White.copy(alpha = 0.6f), modifier = modifier.size(14.dp).testTag("session-dots"))
        return
    }
    if (total <= 1) return
    Row(modifier.testTag("session-dots"), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(total) { i ->
            Box(
                Modifier.size(6.dp).clip(CircleShape)
                    .background(if (i < done) Color.White.copy(alpha = 0.85f) else Color.Transparent)
                    .border(1.dp, Color.White.copy(alpha = if (i == done) 0.85f else 0.35f), CircleShape),
            )
        }
    }
}

/** "Cancel (9)" in the first seconds (F6): soft white, digits of equal width. */
@Composable
internal fun GraceCancel(left: Int, onCancel: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    Box(
        Modifier.height(48.dp).clip(RoundedCornerShape(50))
            .background(Color.White.copy(alpha = if (pressed) 0.2f else 0.12f))
            .border(1.dp, Color.White.copy(alpha = 0.3f), RoundedCornerShape(50))
            .clickable(interactionSource = src, indication = null, onClick = onCancel)
            .padding(horizontal = 26.dp).testTag("cancel-grace"),
        contentAlignment = Alignment.Center,
    ) {
        Text("Cancel ($left)", style = TabularDigits.copy(fontSize = 15.sp, fontWeight = FontWeight.Medium), color = Color.White)
    }
}

/** A round glass button with an icon and a small word under it (Stop, Pause, Resume). */
@Composable
internal fun RoundButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, tag: String, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(54.dp).pressScale(src).clip(CircleShape)
                .background(Color.White.copy(alpha = 0.16f)).border(1.dp, Color.White.copy(alpha = 0.32f), CircleShape)
                .clickable(interactionSource = src, indication = LocalIndication.current, onClick = onClick).testTag(tag),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(26.dp))
        }
        Spacer(Modifier.height(5.dp))
        Text(label, fontSize = 12.sp, color = Color.White.copy(alpha = 0.8f))
    }
}

/** Stop and Pause (or Resume) after the first seconds (F7, F8). */
@Composable
internal fun StopPause(paused: Boolean, onStop: () -> Unit, onPause: () -> Unit, onResume: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(44.dp), verticalAlignment = Alignment.Top) {
        RoundButton(Icons.Rounded.Stop, "Stop", "end-block", onStop)
        if (paused) RoundButton(Icons.Rounded.PlayArrow, "Resume", "resume", onResume)
        else RoundButton(Icons.Rounded.Pause, "Pause", "pause", onPause)
    }
}

/**
 * "Give up this session?" (F9): a small card in the middle over a soft shade. No is the strong choice; giving up
 * is the quieter one. A tap on the shade (or Back) is No.
 */
@Composable
internal fun BoxScope.GiveUpDialog(
    visible: Boolean, title: String, body: String, keep: String, end: String, onKeep: () -> Unit, onEnd: () -> Unit,
) {
    AnimatedVisibility(visible, enter = fadeIn(tween(180)), exit = fadeOut(tween(180))) {
        Box(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.4f))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onKeep)
                .testTag("end-scrim"),
        )
    }
    AnimatedVisibility(
        visible, modifier = Modifier.align(Alignment.Center),
        enter = fadeIn(tween(200)) + scaleIn(tween(220, easing = FastOutSlowInEasing), initialScale = 0.92f),
        exit = fadeOut(tween(160)) + scaleOut(tween(160), targetScale = 0.96f),
    ) {
        Column(
            Modifier.padding(horizontal = 36.dp).fillMaxWidth()
                .shadow(16.dp, RoundedCornerShape(26.dp), ambientColor = Color.Black.copy(alpha = 0.2f), spotColor = Color.Black.copy(alpha = 0.2f))
                .clip(RoundedCornerShape(26.dp)).background(Color(0xFFF7FAF8))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                .padding(start = 22.dp, end = 22.dp, top = 24.dp, bottom = 18.dp)
                .testTag("end-sheet"),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(title, fontSize = 19.sp, fontWeight = FontWeight.SemiBold, color = Bamboo.Ink, textAlign = TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            Text(body, fontSize = 14.sp, color = Bamboo.InkSoft, textAlign = TextAlign.Center)
            Spacer(Modifier.height(20.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                val keepSrc = remember { MutableInteractionSource() }
                Box(
                    Modifier.weight(1f).height(48.dp).pressScale(keepSrc).clip(RoundedCornerShape(50)).background(Bamboo.Emerald)
                        .clickable(interactionSource = keepSrc, indication = LocalIndication.current, onClick = onKeep).testTag("keep-going"),
                    contentAlignment = Alignment.Center,
                ) { Text(keep, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
                val endSrc = remember { MutableInteractionSource() }
                Box(
                    Modifier.weight(1f).height(48.dp).pressScale(endSrc).clip(RoundedCornerShape(50))
                        .border(1.dp, Bamboo.Terracotta.copy(alpha = 0.45f), RoundedCornerShape(50))
                        .clickable(interactionSource = endSrc, indication = LocalIndication.current, onClick = onEnd).testTag("confirm-end"),
                    contentAlignment = Alignment.Center,
                ) { Text(end, color = Bamboo.Terracotta, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
            }
        }
    }
}

/**
 * The end of a focus block over the land (F10, F11): words at the top, the plant (grown or withered) stays on the
 * ground in the middle, and the focus time, coins and Continue at the bottom.
 */
@Composable
internal fun ResultView(
    grown: Boolean, plantName: String, focused: String, coins: Int, achievement: String?, onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier.fillMaxSize()
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
            .testTag("result"),
    ) {
        Column(Modifier.align(Alignment.TopCenter).padding(top = 96.dp, start = 32.dp, end = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                if (grown) "Well done!" else "It's okay.",
                fontSize = 28.sp, fontWeight = FontWeight.SemiBold, color = Color.White, style = TextStyle(shadow = Shade),
            )
            Spacer(Modifier.height(6.dp))
            Text(
                if (grown) "You grew a $plantName." else "Try again next time.",
                fontSize = 15.sp, color = Color.White.copy(alpha = 0.85f), textAlign = TextAlign.Center,
            )
            if (achievement != null) {
                Spacer(Modifier.height(14.dp))
                Row(
                    Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.18f))
                        .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(50))
                        .padding(horizontal = 14.dp, vertical = 7.dp).testTag("achievement"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("✦", color = Color(0xFFFFE08A), fontSize = 13.sp)
                    Spacer(Modifier.width(6.dp))
                    Text(achievement, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
        Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 64.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(focused, style = TabularDigits.copy(fontSize = 22.sp, fontWeight = FontWeight.Medium, shadow = Shade), color = Color.White)
                if (coins > 0) {
                    Spacer(Modifier.width(18.dp))
                    CoinGlyph(20.dp)
                    Spacer(Modifier.width(5.dp))
                    Text("+$coins", style = TabularDigits.copy(fontSize = 20.sp, fontWeight = FontWeight.Medium, shadow = Shade), color = Color.White)
                }
            }
            Text("focused", fontSize = 12.sp, color = Color.White.copy(alpha = 0.7f))
            Spacer(Modifier.height(22.dp))
            StartPill("Continue", Bamboo.ActiveBottom, Modifier.testTag("result-done"), onDone)
        }
    }
}

// ---------------------------------------------------------------- previews

@Preview(widthDp = 160, heightDp = 60)
@Composable
private fun CoinChipPreview() {
    Box(Modifier.background(Bamboo.IdleTop).padding(12.dp)) { CoinChip(1240) }
}

@Preview(widthDp = 64, heightDp = 64)
@Composable
private fun CoinGlyphPreview() {
    Box(Modifier.background(Bamboo.IdleTop).padding(8.dp)) { CoinGlyph(48.dp) }
}

@Preview(widthDp = 260, heightDp = 80)
@Composable
private fun TagLinePreview() {
    Column(Modifier.background(Bamboo.IdleTop).padding(8.dp)) {
        TagLine("Maths", Color(0xFF5B8FB9), onClick = {})
        TitleField("", {})
    }
}

@Preview(widthDp = 400, heightDp = 140)
@Composable
private fun TimerDialPreview() {
    Box(Modifier.background(Bamboo.IdleBottom)) { TimerDial(25, {}, {}, Modifier.fillMaxWidth()) }
}

@Preview(widthDp = 400, heightDp = 40)
@Composable
private fun DialRulerPreview() {
    Box(Modifier.background(Bamboo.IdleBottom)) { DialRuler(3f, Modifier.fillMaxWidth().height(26.dp)) }
}

@Preview(widthDp = 300, heightDp = 80)
@Composable
private fun StartPillPreview() {
    Box(Modifier.background(Bamboo.IdleBottom).padding(12.dp)) { StartPill("Start focus", Bamboo.IdleBottom) {} }
}

@Preview(widthDp = 80, heightDp = 80)
@Composable
private fun SoundButtonPreview() {
    Box(Modifier.background(HomeArt.ForestTop).padding(16.dp)) { SoundButton(true, {}, {}) }
}

@Preview(widthDp = 400, heightDp = 120)
@Composable
private fun FocusClockPreview() {
    Box(Modifier.background(HomeArt.ForestBottom)) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            FocusClock("24:13", paused = false, Modifier.fillMaxWidth())
            CheckBubbles(voiceDue = 0.6f, cam = CamMark.SEEN, pausedLeft = null)
        }
    }
}

@Preview(widthDp = 240, heightDp = 60)
@Composable
private fun CheckBubblesPreview() {
    Box(Modifier.background(HomeArt.ForestBottom).padding(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            CheckBubbles(voiceDue = 0.3f, cam = CamMark.MISSED, pausedLeft = null)
            CheckBubbles(voiceDue = 0f, cam = null, pausedLeft = "09:12")
        }
    }
}

@Preview(widthDp = 160, heightDp = 40)
@Composable
private fun SessionDotsPreview() {
    Box(Modifier.background(HomeArt.ForestBottom).padding(12.dp)) { SessionDots(total = 4, done = 2, stopwatch = false) }
}

@Preview(widthDp = 200, heightDp = 80)
@Composable
private fun GraceCancelPreview() {
    Box(Modifier.background(HomeArt.ForestBottom).padding(12.dp)) { GraceCancel(7) {} }
}

@Preview(widthDp = 120, heightDp = 100)
@Composable
private fun RoundButtonPreview() {
    Box(Modifier.background(HomeArt.ForestBottom).padding(12.dp)) { RoundButton(Icons.Rounded.Pause, "Pause", "pause") {} }
}

@Preview(widthDp = 300, heightDp = 110)
@Composable
private fun StopPausePreview() {
    Box(Modifier.background(HomeArt.ForestBottom).padding(12.dp)) { StopPause(false, {}, {}, {}) }
}

@Preview(widthDp = 400, heightDp = 500)
@Composable
private fun GiveUpDialogPreview() {
    Box(Modifier.fillMaxSize().background(HomeArt.ForestBottom)) {
        GiveUpDialog(true, "Give up this session?", "There will be 1 withered plant in your grove.", "No", "Give up", {}, {})
    }
}

@Preview(widthDp = 400, heightDp = 800)
@Composable
private fun ResultViewPreview() {
    Box(Modifier.fillMaxSize().background(HomeArt.ForestBottom)) {
        ResultView(true, "Jade Bamboo", "45:00", 15, "New plant · Fiddlehead Fern", {})
    }
}
