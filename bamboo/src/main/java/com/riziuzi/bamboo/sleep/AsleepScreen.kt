package com.riziuzi.bamboo.sleep

import android.content.Intent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.riziuzi.bamboo.data.BlockRow
import com.riziuzi.bamboo.ui.AppFont
import com.riziuzi.bamboo.ui.BambooTheme
import com.riziuzi.bamboo.ui.DragToShorten
import com.riziuzi.bamboo.ui.Friend
import com.riziuzi.bamboo.ui.Motion
import com.riziuzi.bamboo.ui.Pal
import com.riziuzi.bamboo.ui.PushupGateActivity
import com.riziuzi.bamboo.ui.TabularDigits
import com.riziuzi.bamboo.ui.breathe
import com.riziuzi.bamboo.ui.clockTime
import com.riziuzi.bamboo.ui.home.HOLD_TO_END_MS
import com.riziuzi.bamboo.ui.home.ringPassed
import com.riziuzi.bamboo.ui.shortenSleep
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Where a sleep stands: the minutes before it counts, the sleep itself, or the alarm. */
internal enum class NightPart { SOON, ASLEEP, RINGS }

/** What the page shows. [leftMs]: until the sleep begins (SOON) or until the alarm. [later]: the alarm can still be moved. */
internal data class Night(
    val part: NightPart, val nap: Boolean, val leftMs: Long, val passed: Float, val alarm: String,
    val pushups: Int, val pickups: Int, val later: Boolean, val stop: AlarmCheck.Stop? = null,
)

/**
 * The page of a running sleep, over the whole app (28 Dec 2026: "Need to change this ui also"; it was the last piece of
 * the old home). Black, because the phone may lie beside a bed. The number slides to the left to make the time shorter,
 * for trying the alarm, and the button on the right ends the sleep when it is held.
 */
@Composable
fun AsleepPage(block: BlockRow) {
    val ctx = LocalContext.current
    val life = LocalLifecycleOwner.current
    val touch = LocalHapticFeedback.current
    var tick by remember { mutableLongStateOf(System.currentTimeMillis()) }
    if (!Motion.calm) LaunchedEffect(life) {
        life.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) { tick = System.currentTimeMillis(); delay(1_000 - tick % 1_000) }
        }
    }
    val now = if (Motion.calm) System.currentTimeMillis() else tick
    val s = SleepEngine.state(ctx) ?: return
    val part = if (s.ringing) NightPart.RINGS else if (s.windingDown(now)) NightPart.SOON else NightPart.ASLEEP
    val left = ((if (part == NightPart.SOON) s.windDownEndsAtUtc else s.wakeAtUtc) - now).coerceAtLeast(0L)
    AsleepScreen(
        Night(
            part, s.nap, left, if (part == NightPart.SOON) 0f else ringPassed(s.windDownEndsAtUtc, s.wakeAtUtc, left), clock(s.wakeAtUtc),
            wakePushups(), block.lockBreachCount, later = part != NightPart.RINGS && !s.nap && !s.soft,
            stop = if (part == NightPart.RINGS || s.off) null else remember(now / 3_000L) { AlarmCheck.first(ctx, s.wakeAtUtc) },
        ),
        onEnd = { touch.performHapticFeedback(HapticFeedbackType.LongPress); SleepService.stop(ctx) },
        onLater = { ctx.startActivity(LaterActivity.intent(ctx)) },
        onPushups = { ctx.startActivity(PushupGateActivity.intent(ctx).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) },
        onShorten = { shortenSleep(ctx, it) },
        onFix = { AlarmCheck.open(ctx, it) },
    )
}

/** "5 am", "6:30 am": as everywhere in the app. */
private fun clock(utc: Long) = clockTime(utc).replace(":00", "")

private val Moonlight = Color(0xFFC8D2E6)
private val Ink = Color(0xFFF2F4FA)
private val Gold = Color(0xFFFFD65A)
private val Slept = Color(0xFF8FA3E8)
private val Warn = Color(0xFFFFB06B)

@Composable
internal fun AsleepScreen(n: Night, onEnd: () -> Unit, onLater: () -> Unit, onPushups: () -> Unit, onShorten: (Long) -> Unit, onFix: (AlarmCheck.Stop) -> Unit = {}) {
    // Everything moves a few dp to and fro, so that no pixel stays lit for a whole night.
    val drift by breathe(-1f, 1f, 40_000, "night-drift")
    val glow by breathe(.6f, 1f, 7_800, "night-glow")
    val what = if (n.nap) "Nap" else "Sleep"
    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black).testTag("sleep-dark")) {
        val tall = maxHeight > 720.dp
        Canvas(Modifier.fillMaxSize()) { stars() }
        Column(
            Modifier.fillMaxSize().offset(x = (drift * 5).dp).statusBarsPadding().navigationBarsPadding().padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(if (tall) 18.dp else 8.dp))
            Words(what, 24, Ink, Modifier.fillMaxWidth())
            Spacer(Modifier.height(if (tall) 22.dp else 4.dp))
            Canvas(Modifier.fillMaxWidth().height(if (tall) 150.dp else 112.dp).testTag("night-arc")) { arc(n, glow) }
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.BottomCenter) {
                Canvas(Modifier.fillMaxSize()) {
                    val w = 210.dp.toPx(); val h = 40.dp.toPx(); val at = Offset(center.x, size.height - h * .55f)
                    drawOval(Color(0xFF2B3470).copy(alpha = .38f), Offset(at.x - w / 2, at.y - h / 2), Size(w, h))
                    drawOval(Color(0xFF3B478F).copy(alpha = .38f), Offset(at.x - w * .37f, at.y - h * .32f), Size(w * .74f, h * .64f))
                }
                Friend(
                    when (n.part) { NightPart.SOON -> Pal.FUKU_TEA; NightPart.ASLEEP -> Pal.FUKU_SLEEP; NightPart.RINGS -> Pal.TOKI_WHISTLE },
                    Modifier.padding(bottom = 14.dp).size(if (tall) 190.dp else 128.dp).alpha(if (n.part == NightPart.ASLEEP) .82f else 1f),
                )
            }
            Spacer(Modifier.height(if (tall) 20.dp else 8.dp))
            when (n.part) {
                NightPart.RINGS -> { Words("Alarm", 18, Moonlight, Modifier.fillMaxWidth(), FontWeight.Bold); Big(listOf(n.alarm.substringBefore(' ') to n.alarm.substringAfter(' ')), Modifier.fillMaxWidth()) }
                else -> DragToShorten(n.leftMs, if (n.part == NightPart.SOON) "wind-down" else "sleep-wake-at", onCommit = onShorten) { shown, _ ->
                    Words(if (n.part == NightPart.SOON) "$what starts in" else "Time until the alarm", 18, Moonlight, Modifier.fillMaxWidth(), FontWeight.Bold)
                    Big(parts(shown, n.part == NightPart.SOON), Modifier.fillMaxWidth())
                }
            }
            Spacer(Modifier.height(if (tall) 14.dp else 6.dp))
            n.stop?.let { InTheWay(it, tall) { onFix(it) }; Spacer(Modifier.height(10.dp)) }
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Color.White.copy(alpha = .07f)).padding(horizontal = 18.dp, vertical = 6.dp)) {
                val rows = listOfNotNull(
                    if (n.part == NightPart.RINGS) null else "Alarm" to n.alarm,
                    if (n.pushups > 0) "Push-ups" to "${n.pushups}" else null,
                    if (n.pickups > 0) "Phone pick-ups" to "${n.pickups}" else null,
                )
                rows.forEachIndexed { i, (a, b) ->
                    if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = .08f)))
                    Row(Modifier.fillMaxWidth().height(if (tall) 46.dp else 38.dp).then(if (a == "Phone pick-ups") Modifier.testTag("pickups") else Modifier), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                        Words(a, 18, Moonlight, weight = FontWeight.Bold)
                        Words(b, 19, Ink)
                    }
                }
            }
            Spacer(Modifier.height(if (tall) 16.dp else 10.dp))
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
                if (n.part == NightPart.RINGS) Box(
                    Modifier.weight(1f).height(62.dp).clip(RoundedCornerShape(22.dp)).background(Gold).clickable(onClick = onPushups).testTag("open-gate"),
                    contentAlignment = Alignment.Center,
                ) { Words(if (n.pushups > 0) "Start push-ups" else "Open the alarm", 20, Color(0xFF4A3204)) }
                else {
                    if (n.later) Box(
                        Modifier.weight(1f).height(62.dp).clip(RoundedCornerShape(22.dp)).background(Color.White.copy(alpha = .13f)).clickable(onClick = onLater).testTag("wake-later"),
                        contentAlignment = Alignment.Center,
                    ) { Words("Later alarm", 18, Ink) }
                    HoldBar("Hold to end", onEnd, Modifier.weight(1f))
                }
            }
            Spacer(Modifier.height(if (tall) 22.dp else 12.dp))
        }
    }
}

/** What would keep the alarm silent, and the button that leads to the place where it is changed. */
@Composable
private fun InTheWay(stop: AlarmCheck.Stop, tall: Boolean = true, onFix: () -> Unit) = Row(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Warn.copy(alpha = .16f)).padding(start = 18.dp, end = 10.dp, top = if (tall) 12.dp else 8.dp, bottom = if (tall) 12.dp else 8.dp).testTag("alarm-stop"),
    Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
) {
    Column(Modifier.weight(1f)) {
        Words(stop.title, 18, Warn)
        Text(stop.text, color = Moonlight, fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.Bold, fontFamily = AppFont)
    }
    stop.button?.let { Box(Modifier.height(44.dp).clip(RoundedCornerShape(16.dp)).background(Warn).clickable(onClick = onFix).padding(horizontal = 18.dp).testTag("alarm-fix"), contentAlignment = Alignment.Center) { Words(it, 17, Color(0xFF3A1E05)) } }
}

/** The numbers and their units: "5 h 7 min", "42 min", "35 s", and before the sleep "4 min 12 s". */
internal fun parts(ms: Long, seconds: Boolean): List<Pair<String, String>> {
    val s = (ms.coerceAtLeast(0) + 999) / 1_000
    if (s < 60) return listOf("$s" to "s")
    if (seconds) return listOfNotNull("${s / 60}" to "min", if (s % 60 > 0) "${s % 60}" to "s" else null)
    val m = (s + 59) / 60
    return listOfNotNull(if (m >= 60) "${m / 60}" to "h" else null, if (m % 60 > 0) "${m % 60}" to "min" else null)
}

@Composable
private fun Big(l: List<Pair<String, String>>, modifier: Modifier = Modifier) = Text(
    buildAnnotatedString {
        l.forEachIndexed { i, (a, b) ->
            if (i > 0) append(" ")
            append(a); withStyle(SpanStyle(fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Moonlight)) { append(" $b") }
        }
    },
    modifier, color = Ink, style = TabularDigits.copy(fontSize = 60.sp, lineHeight = 68.sp, fontWeight = FontWeight.ExtraBold, fontFamily = AppFont), maxLines = 1,
)

@Composable
private fun Words(s: String, size: Int, color: Color, modifier: Modifier = Modifier, weight: FontWeight = FontWeight.ExtraBold) =
    Text(s, modifier, color = color, fontSize = size.sp, lineHeight = (size * 1.25f).sp, fontWeight = weight, fontFamily = AppFont, maxLines = 1)

/** A button that fills while it is held, and only then does what it says. A tap, or a slide, does nothing. */
@Composable
private fun HoldBar(what: String, onDone: () -> Unit, modifier: Modifier = Modifier) {
    val done by rememberUpdatedState(onDone)
    val scope = rememberCoroutineScope()
    val hold = remember { Animatable(0f) }
    Box(
        modifier.height(62.dp).clip(RoundedCornerShape(22.dp)).background(Color.White.copy(alpha = .13f))
            .drawBehind { if (hold.value > 0f) drawRect(Slept.copy(alpha = .55f), size = Size(size.width * hold.value, size.height)) }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val run = scope.launch {
                        hold.animateTo(1f, tween(((1f - hold.value) * HOLD_TO_END_MS).toInt().coerceAtLeast(1), easing = LinearEasing))
                        hold.snapTo(0f)
                        done()
                    }
                    while (true) {
                        val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        if (!c.pressed || (c.position - down.position).getDistance() > viewConfiguration.touchSlop * 2) break
                    }
                    if (run.isActive) { run.cancel(); scope.launch { hold.animateTo(0f, tween((hold.value * 400).toInt().coerceAtLeast(1))) } }
                }
            }.testTag("hold-end"),
        contentAlignment = Alignment.Center,
    ) { Words(what, 18, Ink) }
}

private fun DrawScope.stars() {
    for (i in 0 until 40) {
        val x = ((kotlin.math.sin(i * 127.1f) * 43758.547f) % 1f + 1f) % 1f
        val y = ((kotlin.math.sin((i + 40) * 127.1f) * 43758.547f) % 1f + 1f) % 1f
        drawCircle(Moonlight.copy(alpha = .10f + .22f * ((i * 7) % 5) / 5f), (.9f + (i % 3) * .4f).dp.toPx(), Offset(x * size.width, y * size.height * .58f))
    }
}

/** The night as the arc of Home: the moon goes along it, and at its end hangs the lamp of the alarm. */
private fun DrawScope.arc(n: Night, glow: Float) {
    val x0 = 14.dp.toPx(); val x1 = size.width - 26.dp.toPx(); val low = size.height * .52f; val rise = size.height * .34f
    fun at(u: Float) = Offset(x0 + (x1 - x0) * u, low - rise * (1f - (2f * u - 1f) * (2f * u - 1f)))
    fun line(a: Float, b: Float) = Path().apply { val k = 48; for (i in 0..k) { val p = at(a + (b - a) * i / k); if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) } }
    val u = if (n.part == NightPart.RINGS) 1f else n.passed.coerceIn(0f, 1f)
    val w = 5.dp.toPx()
    drawPath(line(0f, 1f), Moonlight.copy(alpha = .20f), style = Stroke(w, cap = StrokeCap.Round))
    if (u > 0f) {
        drawPath(line(0f, u), Slept.copy(alpha = .16f * glow), style = Stroke(w * 3.2f, cap = StrokeCap.Round))
        drawPath(line(0f, u), Slept.copy(alpha = .9f), style = Stroke(w, cap = StrokeCap.Round))
    }
    // The lamp: dim through the night, and bright when the alarm rings.
    val e = at(1f); val lit = if (n.part == NightPart.RINGS) 1f else .45f + .4f * ((u - .85f) / .15f).coerceIn(0f, 1f)
    val top = e.y + 16.dp.toPx(); val lw = 30.dp.toPx(); val lh = 36.dp.toPx(); val c = Offset(e.x, top + lh / 2)
    drawLine(Moonlight.copy(alpha = .4f), e, Offset(e.x, top), 1.6.dp.toPx())
    drawCircle(Brush.radialGradient(listOf(Gold.copy(alpha = .42f * lit * (.75f + .25f * glow)), Color.Transparent), c, lw * 1.9f), lw * 1.9f, c)
    drawRoundRect(Color(0xFFF2B33D).copy(alpha = .35f + .65f * lit), Offset(e.x - lw / 2, top), Size(lw, lh), CornerRadius(lw * .42f))
    drawRoundRect(Gold.copy(alpha = lit), Offset(e.x - lw * .24f, top + 3.dp.toPx()), Size(lw * .48f, lh - 6.dp.toPx()), CornerRadius(lw * .24f))
    listOf(top - 2.dp.toPx(), top + lh - 3.dp.toPx()).forEach { y -> drawRoundRect(Color(0xFF7A4A22), Offset(e.x - lw * .27f, y), Size(lw * .54f, 5.dp.toPx()), CornerRadius(2.dp.toPx())) }
    if (n.part == NightPart.RINGS) return
    val m = at(u); val r = 13.dp.toPx()
    drawCircle(Color(0xFFF3EFD8).copy(alpha = .15f * glow), r * 1.9f, m)
    drawCircle(Color.Black, r * 1.25f, m)
    drawCircle(Color(0xFFF3EFD8), r, m)
    drawCircle(Color.Black, r * .86f, m + Offset(-r * .42f, -r * .18f))
}

// ---------------------------------------------------------------- previews

private val P_NIGHT = Night(NightPart.ASLEEP, false, 307 * 60_000L, .16f, "5 am", 10, 3, true)

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun AsleepScreenPreview() = BambooTheme { AsleepScreen(P_NIGHT, {}, {}, {}, {}) }

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun AsleepScreenSoonPreview() = BambooTheme { AsleepScreen(P_NIGHT.copy(part = NightPart.SOON, leftMs = 252_000L, passed = 0f, pickups = 0), {}, {}, {}, {}) }

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun AsleepScreenRingsPreview() = BambooTheme { AsleepScreen(P_NIGHT.copy(part = NightPart.RINGS, passed = 1f, pickups = 3, later = false), {}, {}, {}, {}) }

@Preview(widthDp = 360, heightDp = 640)
@Composable
private fun AsleepScreenNapPreview() = BambooTheme { AsleepScreen(P_NIGHT.copy(nap = true, leftMs = 22 * 60_000L, passed = .3f, alarm = "2:30 pm", pushups = 5, pickups = 0, later = false), {}, {}, {}, {}) }

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun AsleepScreenStopPreview() = BambooTheme { AsleepScreen(P_NIGHT.copy(stop = AlarmCheck.Stop.SILENT), {}, {}, {}, {}) }

@Preview
@Composable
private fun InTheWayPreview() = BambooTheme { InTheWay(AlarmCheck.Stop.CAMERA) {} }

@Preview
@Composable
private fun HoldBarPreview() = BambooTheme { HoldBar("Hold to end", {}, Modifier.fillMaxWidth()) }

@Preview
@Composable
private fun BigPreview() = BambooTheme { Big(parts(307 * 60_000L, false)) }

@Preview
@Composable
private fun WordsPreview() = BambooTheme { Words("Phone pick-ups", 18, Moonlight) }
