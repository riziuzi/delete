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
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.launch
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
import com.riziuzi.bamboo.ui.dayNight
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

/** Space between two marks of the sliding ruler. */
internal val DialStepDp = 22.dp

/**
 * The big timer on the home (D5–D9, round 3). Press and slide sideways: a ruler appears under the time and slides
 * under a needle that stays still (finger left = longer, all the way right = the stopwatch). A flick glides on and
 * settles on a mark; every mark gives a light buzz and a very soft click, and the digits roll. The ruler fades out a
 * moment after the finger lifts. Tap the time: the timer sheet. [below] is drawn under the ruler and gets how much
 * the ruler shows (0..1), so the Start pill can step back while it does.
 */
@Composable
internal fun TimerDial(
    minutes: Int,
    onChange: (Int) -> Unit,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
    below: @Composable (show: Float) -> Unit = {},
) {
    TapeDial(
        count = DialSteps.size,
        index = dialIndex(minutes),
        onIndex = { onChange(DialSteps[it]) },
        text = { timerText(DialSteps[it]) },
        tall = { DialSteps[it] % 30 == 0 },
        icon = { if (it == 0) DialIcon.STOPWATCH else null },
        onTap = onTap,
        modifier = modifier.testTag("timer-dial"),
        digitsTag = "planned-length",
        below = below,
    )
}

/** A small symbol drawn on a mark of the ruler instead of a line. */
internal enum class DialIcon { STOPWATCH }

/**
 * A fixed-needle dial: the big digits for step [index] of [count], and under them a ruler that slides under a still
 * needle while dragged. [wrap] makes the ends meet (a clock). Drag left = the next steps come under the needle.
 */
@Composable
internal fun TapeDial(
    count: Int,
    index: Int,
    onIndex: (Int) -> Unit,
    text: (Int) -> String,
    tall: (Int) -> Boolean,
    modifier: Modifier = Modifier,
    icon: (Int) -> DialIcon? = { null },
    wrap: Boolean = false,
    onTap: (() -> Unit)? = null,
    digitsTag: String = "dial-digits",
    suffix: ((Int) -> String)? = null,
    rest: @Composable () -> Unit = {},
    ink: Color = Color.White,
    marks: Color = Color.White,
    needle: Color = Color.White,
    alwaysRuler: Boolean = false,
    digitSize: androidx.compose.ui.unit.TextUnit = 58.sp,
    stepDp: Dp = DialStepDp,
    below: @Composable (show: Float) -> Unit = {},
) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val view = LocalView.current
    val stepPx = with(LocalDensity.current) { stepDp.toPx() }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val latest by rememberUpdatedState(index)
    val pick by rememberUpdatedState(onIndex)
    // The ruler's offset in px: step i sits under the needle when off = i * stepPx.
    val off = remember { androidx.compose.animation.core.Animatable(index * stepPx) }
    var dragging by remember { mutableStateOf(false) }
    var lingering by remember { mutableStateOf(false) }
    var shown by remember { mutableIntStateOf(index) }
    val maxOff = (count - 1) * stepPx
    fun stepAt(o: Float): Int {
        val i = (o / stepPx).roundToInt()
        return if (wrap) Math.floorMod(i, count) else i.coerceIn(0, count - 1)
    }

    // Each mark that passes the needle (while dragged or gliding): a buzz, a soft click, and the new value.
    LaunchedEffect(Unit) {
        androidx.compose.runtime.snapshotFlow { stepAt(off.value) }.collect { i ->
            if (i != shown) {
                shown = i
                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                UiSoundsTick(ctx)
                if (i != latest) pick(i)
            }
        }
    }
    // A change from elsewhere (the sheet, a planned block) moves the ruler without sound.
    LaunchedEffect(index) {
        if (dragging || off.isRunning || stepAt(off.value) == index) return@LaunchedEffect
        val here = (off.value / stepPx).roundToInt()
        val target = if (wrap) here + (Math.floorMod(index - Math.floorMod(here, count) + count / 2, count) - count / 2) else index
        shown = index
        off.snapTo(target * stepPx)
    }
    LaunchedEffect(dragging, off.isRunning) {
        if (dragging || off.isRunning) lingering = true
        else { kotlinx.coroutines.delay(900); lingering = false }
    }
    val show by animateFloatAsState(
        if (dragging || lingering) 1f else 0f,
        if (dragging || lingering) tween(90) else tween(520, easing = FastOutSlowInEasing), label = "ruler",
    )

    Column(
        modifier.pointerInput(stepPx, count, wrap) {
            val tracker = androidx.compose.ui.input.pointer.util.VelocityTracker()
            var start = 0f
            var x = 0f
            detectHorizontalDragGestures(
                onDragStart = {
                    dragging = true
                    tracker.resetTracking()
                    scope.launch { off.stop() }
                    start = off.value
                    x = 0f
                },
                onDragEnd = {
                    dragging = false
                    // A flick carries on a little (at most about two marks), then settles on the nearest mark.
                    val v = -tracker.calculateVelocity().x
                    val glide = (v * 0.03f).coerceIn(-2.5f * stepPx, 2.5f * stepPx)
                    var target = ((off.value + glide) / stepPx).roundToInt() * stepPx
                    if (!wrap) target = target.coerceIn(0f, maxOff)
                    scope.launch {
                        off.animateTo(
                            target,
                            androidx.compose.animation.core.spring(dampingRatio = 0.92f, stiffness = 260f),
                            initialVelocity = if (target == off.value) 0f else v.coerceIn(-4000f, 4000f),
                        )
                    }
                },
                onDragCancel = {
                    dragging = false
                    val near = (off.value / stepPx).roundToInt() * stepPx
                    scope.launch { off.animateTo(if (wrap) near else near.coerceIn(0f, maxOff)) }
                },
            ) { c, dx ->
                c.consume()
                tracker.addPosition(c.uptimeMillis, c.position)
                x += dx
                var o = start - x
                // Past either end it gives like a rubber band.
                if (!wrap) { if (o < 0f) o *= 0.35f; if (o > maxOff) o = maxOff + (o - maxOff) * 0.35f }
                scope.launch { off.snapTo(o) }
            }
        },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.clip(RoundedCornerShape(20.dp))
                .then(if (onTap != null) Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onTap) else Modifier)
                .padding(horizontal = 18.dp)
                .testTag(if (onTap != null) "length-pill" else "dial-box"),
            contentAlignment = Alignment.Center,
        ) {
            // The digits roll: up to a larger value, down to a smaller one.
            androidx.compose.animation.AnimatedContent(
                targetState = shown,
                transitionSpec = {
                    val up = if (wrap) Math.floorMod(targetState - initialState, count) < count / 2 else targetState > initialState
                    val d = if (up) 1 else -1
                    (androidx.compose.animation.slideInVertically(tween(140)) { d * it * 2 / 5 } + fadeIn(tween(140))) togetherWith
                        (androidx.compose.animation.slideOutVertically(tween(140)) { -d * it * 2 / 5 } + fadeOut(tween(140)))
                },
                contentAlignment = Alignment.Center,
                label = "digits",
            ) { i ->
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text(i),
                        style = TabularDigits.copy(fontSize = digitSize, fontWeight = FontWeight.Light, shadow = if (ink == Color.White) Shade else null),
                        color = ink,
                        modifier = Modifier.testTag(digitsTag),
                    )
                    val s = suffix?.invoke(i)
                    if (!s.isNullOrEmpty()) {
                        Text(
                            s, fontSize = 19.sp, color = ink.copy(alpha = 0.8f), style = TextStyle(shadow = if (ink == Color.White) Shade else null),
                            modifier = Modifier.padding(start = 6.dp, bottom = 12.dp),
                        )
                    }
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(30.dp), contentAlignment = Alignment.Center) {
            // What sits here while still (the sleep's symbols) gives way to the ruler while it is dragged.
            val vis = if (alwaysRuler) 1f else show
            if (vis < 0.99f) Box(Modifier.alpha(1f - vis)) { rest() }
            if (vis > 0.01f) SlidingRuler(off.value / stepPx, count, wrap, tall, icon, Modifier.fillMaxSize().alpha(vis), marks, needle, stepDp)
        }
        below(show)
    }
}

/** Plays the dial's soft click (kept apart so previews and tests never reach the sound pool). */
private fun UiSoundsTick(ctx: android.content.Context) {
    if (com.riziuzi.bamboo.ui.Motion.calm) return
    runCatching { com.riziuzi.bamboo.ui.UiSounds.tick(ctx) }
}

/**
 * The ruler that slides under the still needle: a mark per step (taller every [tall] step), brightest by the needle
 * and fading towards both edges. [pos] is the step under the needle (fractional while it moves).
 */
@Composable
internal fun SlidingRuler(
    pos: Float,
    count: Int,
    wrap: Boolean,
    tall: (Int) -> Boolean,
    icon: (Int) -> DialIcon?,
    modifier: Modifier = Modifier,
    marks: Color = Color.White,
    needle: Color = Color.White,
    stepDp: Dp = DialStepDp,
) {
    val density = LocalDensity.current
    val stepPx = with(density) { stepDp.toPx() }
    Canvas(modifier) {
        val cx = size.width / 2f
        val base = size.height * 0.75f
        val fadeW = 92.dp.toPx()
        val nearW = 120.dp.toPx()
        val reach = (size.width / 2f / stepPx).toInt() + 2
        val p0 = kotlin.math.floor(pos).toInt()
        for (k in (p0 - reach)..(p0 + reach)) {
            if (!wrap && (k < 0 || k >= count)) continue
            val i = Math.floorMod(k, count)
            val x = cx + (k - pos) * stepPx
            if (x < -8f || x > size.width + 8f) continue
            val edge = (minOf(x, size.width - x) / fadeW).coerceIn(0f, 1f)
            val near = 1f - (abs(x - cx) / nearW).coerceIn(0f, 1f)
            val a = edge * (0.3f + 0.5f * near)
            val col = marks.copy(alpha = a)
            if (icon(i) == DialIcon.STOPWATCH) {
                val c = Offset(x, base - 6.dp.toPx())
                val r = 6.dp.toPx()
                drawCircle(col, r, c, style = Stroke(1.6.dp.toPx()))
                drawLine(col, Offset(c.x, c.y - r - 3.dp.toPx()), Offset(c.x, c.y - r), 1.6.dp.toPx())
                drawLine(col, c, Offset(c.x + r * 0.5f, c.y - r * 0.5f), 1.6.dp.toPx(), cap = StrokeCap.Round)
                continue
            }
            val t = tall(i)
            val len = (if (t) 14.5f else 8f).dp.toPx()
            drawLine(col, Offset(x, base - len), Offset(x, base), (if (t) 1.9f else 1.3f).dp.toPx(), cap = StrokeCap.Round)
        }
        drawLine(needle, Offset(cx, base - 22.dp.toPx()), Offset(cx, base + 4.dp.toPx()), 2.9.dp.toPx(), cap = StrokeCap.Round)
    }
}

/** The white Start pill: soft shadow, gives a little under the thumb. */
@Composable
internal fun StartPill(text: String, textColor: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    Box(
        modifier.width(210.dp).height(52.dp).pressScale(src)
            .shadow(6.dp, RoundedCornerShape(50), ambientColor = Color.Black.copy(alpha = 0.14f), spotColor = Color.Black.copy(alpha = 0.14f))
            .clip(RoundedCornerShape(50)).background(dayNight(Color.White, Color(0xFF13231F)))
            .clickable(interactionSource = src, indication = LocalIndication.current, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = dayNight(textColor, Color(0xFF9BE8A8)), fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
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
                .clip(RoundedCornerShape(26.dp)).background(dayNight(Color(0xFFF7FAF8), Color(0xFF0F1A18)))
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
private fun SlidingRulerPreview() {
    Box(Modifier.background(Bamboo.IdleBottom)) {
        SlidingRuler(4.4f, DialSteps.size, false, { DialSteps[it] % 30 == 0 }, { if (it == 0) DialIcon.STOPWATCH else null }, Modifier.fillMaxWidth().height(30.dp))
    }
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
