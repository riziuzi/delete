package com.riziuzi.bamboo.ui.checkin

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.riziuzi.bamboo.focus.DayProgress
import com.riziuzi.bamboo.ui.AppFont
import com.riziuzi.bamboo.ui.BambooTheme
import com.riziuzi.bamboo.ui.Motion
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** The steps. CANCELLED: only this check-in is left out. ENDED: the student stopped the block. STOPPED: nobody answered. */
internal enum class CheckInStage { CHECKING, LISTENING, TYPING, RESULT, COUNTED, CANCELLED, ENDED, STOPPED }

/** After an answer the page stays for 2 s, then it fades to black in 0.9 s. */
internal const val DONE_MS = 2000L
internal const val FADE_MS = 900L

private val White = Color(0xFFF3F7F5)
private val Soft = Color(0xFF8FA099)
private val Track = Color(0xFF1D2623)
private val Green = Color(0xFF3FBF8F)
private val Amber = Color(0xFFF2B54A)

/** How far the voice travels around the circle, one place for each bar of a half. */
internal const val VOICE = 36

/**
 * The picture of the check-in at one moment. Everything it says is drawn, nothing in it is written except the seconds:
 * the outer ring is today, with one piece for each subject; the inner ring is this session; the wave is the voice.
 *
 * [grow]: how far the rings have opened (0..1). [counted]: how much of the time that has just ended is counted (0: it
 * waits and breathes, 1: it is filled). [lost]: it is not counted, and its piece of the rings empties (0..1). [voice]: what the microphone heard, the
 * newest first. [center]: the seconds, or null. [done]: how far the check mark is drawn. [lamp]: a lantern in the middle that
 * goes dark (0: none yet, 1: it is out). [time]: seconds since it opened.
 */
internal class CheckInMoment(
    val grow: Float = 1f, val counted: Float = 0f, val lost: Float = 0f, val voice: FloatArray = FloatArray(VOICE), val open: Boolean = false,
    val center: String? = null, val hurry: Boolean = false, val done: Float = 0f, val time: Float = 0f, val quiet: Float = 0f, val lamp: Float = 0f,
)

internal fun DrawScope.checkIn(p: DayProgress?, m: CheckInMoment, measurer: TextMeasurer) {
    val u = size.minDimension / 300f
    val c = Offset(size.width / 2, size.height / 2)
    // The time that waits for the answer breathes, and it is filled when the answer is saved.
    val breath = 0.28f + 0.22f * (0.5f + 0.5f * sin(m.time * 2.6f))
    val wait = breath + (1f - breath) * m.counted
    val dim = 1f - 0.55f * m.lamp

    /** One ring from the top, clockwise: [parts] are its pieces (length, done, of which waiting, wide). */
    fun ring(r: Float, thick: Float, color: Color, parts: List<Piece>, open: Float) {
        val all = parts.sumOf { it.length }.toFloat()
        if (all <= 0f) return
        val cap = Math.toDegrees((thick * u / 2) / (r * u).toDouble()).toFloat()
        val gap = if (parts.size > 1) cap * 2 + 3.2f else 0f
        var at = -90f + gap / 2
        val room = 360f - gap * parts.size
        fun arc(from: Float, sweep: Float, w: Float, col: Color) {
            if (sweep <= 0.05f || col.alpha <= 0.003f) return
            drawArc(col, from, sweep, false, Offset(c.x - r * u, c.y - r * u), Size(2 * r * u, 2 * r * u), style = Stroke(w * u, cap = StrokeCap.Round))
        }
        parts.forEach { x ->
            val sweep = room * x.length / all
            val w = if (x.now) thick * 1.45f else thick
            arc(at, sweep, w, Track.copy(alpha = open.coerceIn(0f, 1f)))
            val sure = sweep * ((x.done - x.waits).coerceAtLeast(0) / x.length.toFloat()).coerceIn(0f, 1f) * open
            val full = sweep * (x.done / x.length.toFloat()).coerceIn(0f, 1f) * open
            // A cancelled piece runs empty, back to where the counted time ends.
            if (x.waits > 0 && m.lost < 1f) arc(at, sure + (full - sure) * (1f - m.lost), w, color.copy(alpha = wait * dim))
            arc(at, sure, w, color.copy(alpha = dim))
            at += sweep + gap
        }
    }
    val today = p?.rows.orEmpty().map { Piece(it.planned, it.done, if (it.now) p!!.pending else 0, it.now) }
    ring(142f, 9f, Green, today, ease(m.grow * 1.3f))
    p?.session?.let { s ->
        val parts = if (s.planned <= 0) listOf(Piece(maxOf(1, s.done), s.done, p.pending)) else {
            var left = s.done
            val lengths = s.pieces.takeIf { it.size in 1..16 && it.sum() == s.planned } ?: listOf(s.planned)
            lengths.map { l -> val d = minOf(l, left); left -= d; Piece(l, d, 0) }.let { l ->
                // The waiting part is always the last one that is filled.
                val i = l.indexOfLast { it.done > 0 }
                l.mapIndexed { k, x -> if (k == i) x.copy(waits = minOf(p.pending, x.done)) else x }
            }
        }
        ring(119f, 9f, White, parts, ease(m.grow * 1.3f - 0.3f))
    }

    // The voice: it rises at the top and runs down both sides. Flat while it is silent, gone while nothing listens.
    val show = (if (m.open) 1f else 0f) * (1f - m.quiet)
    val base = 72f
    if (show > 0f) for (i in 0 until VOICE) {
        val loud = kotlin.math.sqrt(m.voice[i].coerceIn(0f, 1f)) * (1f - i / VOICE.toFloat() * 0.45f)
        val h = 2.5f + loud * 36f * (0.72f + 0.28f * sin(i * 1.9f + m.time * 9f))
        for (side in intArrayOf(-1, 1)) {
            val a = (-PI / 2 + side * (i + 0.5f) * PI / VOICE).toFloat()
            val d = Offset(cos(a), sin(a))
            drawLine(Green.copy(alpha = show * (0.45f + 0.9f * loud).coerceAtMost(1f)), c + d * (base * u), c + d * ((base + h) * u), 3.4f * u, StrokeCap.Round)
        }
    }
    if (m.lamp > 0f) lantern(c, u, m.lamp)
    if (m.done > 0f) {
        // A check mark, drawn like with a pen.
        val a = c + Offset(-24f * u, 2f * u); val b = c + Offset(-7f * u, 19f * u); val e = c + Offset(27f * u, -18f * u)
        val k = ease(m.done)
        val first = (k / 0.35f).coerceIn(0f, 1f); val second = ((k - 0.35f) / 0.65f).coerceIn(0f, 1f)
        drawLine(White, a, a + (b - a) * first, 8f * u, StrokeCap.Round)
        if (second > 0f) drawLine(White, b, b + (e - b) * second, 8f * u, StrokeCap.Round)
    } else if (m.center != null) {
        val t = measurer.measure(m.center, TextStyle(fontFamily = AppFont, fontWeight = FontWeight.Bold, fontSize = (62f * u).toSp(), color = if (m.hurry) Amber else if (m.open) White else Soft))
        drawText(t, topLeft = Offset(c.x - t.size.width / 2f, c.y - t.size.height / 2f))
    }
}

/** The lantern of the block: it glows when it comes, and then its light goes out. */
private fun DrawScope.lantern(c: Offset, u: Float, k: Float) {
    val come = ease(k / 0.3f)
    val light = 1f - ease((k - 0.35f) / 0.65f)
    val paper = androidx.compose.ui.graphics.lerp(Color(0xFF26312D), Amber, light).copy(alpha = come)
    val wood = Color(0xFF52605A).copy(alpha = come)
    val w = 62f * u; val h = 74f * u
    if (light > 0f) drawCircle(Brush.radialGradient(listOf(Amber.copy(alpha = 0.38f * light * come), Color.Transparent), c, 66f * u), 66f * u, c)
    drawLine(wood, c - Offset(0f, h / 2 + 17f * u), c - Offset(0f, h / 2), 2.5f * u, StrokeCap.Round)
    drawRoundRect(paper, c - Offset(w / 2, h / 2), Size(w, h), androidx.compose.ui.geometry.CornerRadius(26f * u))
    for (i in 1..3) { val y = c.y - h / 2 + h * i / 4; drawLine(Color.Black.copy(alpha = 0.22f * come), Offset(c.x - w / 2 + 3f * u, y), Offset(c.x + w / 2 - 3f * u, y), 2f * u) }
    for (s in intArrayOf(-1, 1)) drawLine(wood, c + Offset(-15f * u, s * h / 2), c + Offset(15f * u, s * h / 2), 6f * u, StrokeCap.Round)
}

private data class Piece(val length: Int, val done: Int, val waits: Int, val now: Boolean = false)

private fun ease(x: Float): Float { val k = 1f - x.coerceIn(0f, 1f); return 1f - k * k * k }

/**
 * The check-in: the question, one moving picture on black, and the words that were understood. [seconds]: the time that is
 * left to answer. [open]: the microphone is really open. [doneAt]: when it was decided. [onCount]: a tap on the circle, which
 * counts with and without words. [onCancel]: only this check-in does not count. [onStop]: the block ends.
 */
@Composable
internal fun CheckInPage(
    stage: CheckInStage, progress: DayProgress?, words: String, note: String?, open: Boolean, level: Float, seconds: Int, doneAt: Long,
    typed: String, onTyped: (String) -> Unit, onType: () -> Unit, onSpeak: () -> Unit, onCount: () -> Unit, onCancel: () -> Unit, onStop: () -> Unit, onClose: () -> Unit,
    photo: Boolean = false,
) {
    BackHandler(onBack = onClose)
    val fade = remember { Animatable(0f) }
    LaunchedEffect(doneAt) {
        if (doneAt <= 0L) return@LaunchedEffect
        kotlinx.coroutines.delay((doneAt + DONE_MS - System.currentTimeMillis()).coerceAtLeast(0L))
        fade.animateTo(1f, tween(FADE_MS.toInt()))
    }
    val typing = stage == CheckInStage.TYPING
    val asks = typing || stage == CheckInStage.LISTENING
    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black).imePadding().testTag("checkin")) {
        if (stage != CheckInStage.CHECKING) {
            val side = if (typing) minOf(maxWidth - 72.dp, maxHeight - 280.dp, 220.dp) else minOf(maxWidth - 72.dp, maxHeight * 0.46f, 320.dp)
            // The picture stays in its place, and the words come below it.
            val above = if (typing) 24.dp else (maxHeight * 0.44f - side / 2).coerceAtLeast(72.dp)
            Column(Modifier.fillMaxSize().displayCutoutPadding().navigationBarsPadding().padding(horizontal = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (typing) { Spacer(Modifier.height(above)); Question() }
                else Box(Modifier.fillMaxWidth().height(above), contentAlignment = Alignment.BottomCenter) { if (asks) Box(Modifier.padding(bottom = 22.dp)) { Question() } }
                if (side >= 90.dp) {
                    if (typing) Spacer(Modifier.height(18.dp))
                    Picture(stage, progress, open, level, seconds, words.isNotBlank(), side, onCount)
                }
                Spacer(Modifier.height(if (typing) 18.dp else 30.dp))
                if (typing) {
                    val focus = remember { FocusRequester() }
                    // The cursor begins after the words that were already understood.
                    var field by remember { mutableStateOf(TextFieldValue(typed, TextRange(typed.length))) }
                    BasicTextField(
                        value = field, onValueChange = { field = it; onTyped(it.text) }, textStyle = Words.copy(color = White), cursorBrush = SolidColor(Green),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { if (typed.isNotBlank()) onCount() }),
                        modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth().weight(1f, fill = false).focusRequester(focus).testTag("checkin-type"),
                    )
                    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
                } else if (words.isNotBlank()) {
                    // The newest words stay in view, and older ones fade out at the upper edge.
                    val scroll = rememberScrollState()
                    LaunchedEffect(words, scroll.maxValue) { scroll.scrollTo(scroll.maxValue) }
                    Text(
                        words, style = Words, color = White,
                        modifier = Modifier.widthIn(max = 480.dp).weight(1f, fill = false).drawWithContent {
                            drawContent()
                            if (scroll.value > 0) drawRect(Brush.verticalGradient(listOf(Color.Black, Color.Transparent), 0f, 28.dp.toPx()), size = Size(size.width, 28.dp.toPx()))
                        }.verticalScroll(scroll).testTag(if (stage == CheckInStage.RESULT) "checkin-text" else "checkin-live"),
                    )
                }
                // Only when something is not as usual.
                if (note != null) { Spacer(Modifier.height(12.dp)); Text(note, style = Words.copy(fontSize = 16.sp, lineHeight = 21.sp), color = Soft, modifier = Modifier.testTag("checkin-note")) }
                Spacer(Modifier.height(if (typing) 72.dp else 96.dp))
            }
            // What ends it without counting, and between the two one quiet symbol: the keyboard, or the microphone or the check mark while somebody types.
            if (asks) Row(
                Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(horizontal = 12.dp).padding(bottom = if (typing) 6.dp else 26.dp).widthIn(max = 480.dp).fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Leave("Cancel the check-in", "checkin-cancel", Modifier.weight(1f), onCancel)
                when {
                    !typing -> Symbol(Icons.Rounded.Keyboard, if (words.isBlank()) "Type" else "Edit", Soft, "checkin-type-instead", onType)
                    typed.isBlank() -> Symbol(Icons.Rounded.Mic, "Speak", Soft, "checkin-speak", onSpeak)
                    else -> Symbol(Icons.Rounded.Check, "Save", Green, "checkin-next", onCount)
                }
                Leave("Stop the block", "checkin-stop", Modifier.weight(1f), onStop)
            }
        }
        if (photo) CameraSign(Modifier.align(Alignment.TopEnd).displayCutoutPadding().padding(top = 44.dp, end = 24.dp))
        // Back to the dark: the lock screen behind it stays dark as well.
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = fade.value }.background(Color.Black))
    }
}

private val Words = TextStyle(fontFamily = AppFont, fontWeight = FontWeight.SemiBold, fontSize = 23.sp, lineHeight = 31.sp, textAlign = TextAlign.Center)

@Composable
private fun Question() = Text(com.riziuzi.bamboo.voice.Asker.SHOWN, style = Words.copy(fontSize = 20.sp, lineHeight = 26.sp), color = White, modifier = Modifier.testTag("checkin-question"))

/** Stands on the page while its one photo is taken. */
@Composable
private fun CameraSign(modifier: Modifier = Modifier) =
    Icon(Icons.Rounded.PhotoCamera, contentDescription = "Photo taken", tint = Soft, modifier = modifier.size(22.dp).semantics { liveRegion = LiveRegionMode.Polite }.testTag("checkin-photo"))

@Composable
private fun Leave(text: String, tag: String, modifier: Modifier, onClick: () -> Unit) =
    Box(modifier.heightIn(min = 48.dp).clip(CircleShape).clickable(onClick = onClick).testTag(tag), contentAlignment = Alignment.Center) {
        Text(text, style = Words.copy(fontSize = 15.sp, lineHeight = 19.sp), color = Soft, modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp))
    }

@Composable
private fun Symbol(icon: ImageVector, name: String, color: Color, tag: String, onClick: () -> Unit) =
    Box(Modifier.size(56.dp).clip(CircleShape).clickable(onClick = onClick).testTag(tag), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = name, tint = color, modifier = Modifier.size(26.dp))
    }

/** Moves the picture: the rings open, the voice runs, and the time that has just ended is filled, or runs empty, when it is decided. */
@Composable
private fun Picture(stage: CheckInStage, p: DayProgress?, open: Boolean, level: Float, seconds: Int, heard: Boolean, side: Dp, onTap: () -> Unit) {
    val listening = stage == CheckInStage.LISTENING
    val saved = stage == CheckInStage.RESULT || stage == CheckInStage.COUNTED
    val grow = remember { Animatable(if (Motion.calm) 1f else 0f) }
    LaunchedEffect(Unit) { grow.animateTo(1f, tween(1300, easing = FastOutSlowInEasing)) }
    val counted = remember { Animatable(0f) }
    val lost = remember { Animatable(0f) }
    val done = remember { Animatable(0f) }
    val lamp = remember { Animatable(0f) }
    val off = stage == CheckInStage.ENDED || stage == CheckInStage.STOPPED
    LaunchedEffect(stage) {
        val ms = if (Motion.calm) 0 else 650
        if (saved) counted.animateTo(1f, tween(ms))
        if (stage == CheckInStage.CANCELLED) lost.animateTo(1f, tween(if (Motion.calm) 0 else 900, easing = FastOutSlowInEasing))
    }
    LaunchedEffect(off) { if (off) launch { lost.animateTo(1f, tween(if (Motion.calm) 0 else 900)) }; if (off) lamp.animateTo(1f, tween(if (Motion.calm) 0 else 1300)) else lamp.snapTo(0f) }
    LaunchedEffect(saved) { if (saved) done.animateTo(1f, tween(if (Motion.calm) 0 else 550)) else done.snapTo(0f) }
    val quiet = remember { Animatable(0f) }
    LaunchedEffect(listening) { quiet.animateTo(if (listening) 0f else 1f, tween(if (Motion.calm) 0 else 300)) }
    val now by rememberUpdatedState(if (listening && open) level.coerceIn(0f, 1f) else 0f)
    val voice = remember { FloatArray(VOICE) }
    var time by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        if (Motion.calm) return@LaunchedEffect
        var first = 0L; var last = 0L; var soft = 0f
        while (true) withFrameNanos { n ->
            if (first == 0L) first = n
            soft += (now - soft) * if (now > soft) 0.55f else 0.16f
            voice[0] = maxOf(voice[0], soft)
            if (n - last > 34_000_000L) { last = n; for (i in VOICE - 1 downTo 1) voice[i] = voice[i - 1]; voice[0] = soft }
            time = n - first
        }
    }
    val measurer = rememberTextMeasurer()
    val say = listOfNotNull(
        p?.takeIf { it.planned > 0 }?.let { "Today ${DayProgress.percent(it.done, it.planned)} percent completed" },
        p?.session?.takeIf { it.planned > 0 }?.let { "this session ${DayProgress.percent(it.done, it.planned)} percent completed" },
        when { listening -> "$seconds seconds to answer"; saved -> "answer saved"; stage == CheckInStage.CANCELLED -> "check-in cancelled"; stage == CheckInStage.ENDED -> "block stopped"; stage == CheckInStage.STOPPED -> "no answer"; else -> null },
    ).joinToString(", ")
    Canvas(Modifier.size(side).clip(CircleShape).clickable(enabled = listening || stage == CheckInStage.TYPING, onClickLabel = "Count this check-in", onClick = onTap).testTag("checkin-voice").semantics { contentDescription = say }) {
        checkIn(p, CheckInMoment(
            grow.value, counted.value, lost.value, voice, listening && open, if (listening && seconds > 0) "$seconds" else null,
            listening && !heard && seconds <= 3, done.value, time / 1e9f, quiet.value, lamp.value,
        ), measurer)
    }
}

// ----- previews -----

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun CheckInPagePreview() = BambooTheme {
    CheckInPage(CheckInStage.LISTENING, DayProgress.EXAMPLE, "I read the fundamental rights and solved twenty questions", null, true, 0.5f, 6, 0L, "", {}, {}, {}, {}, {}, {}, {})
}

@Preview(widthDp = 390, heightDp = 500)
@Composable
private fun CheckInTypingPreview() = BambooTheme {
    CheckInPage(CheckInStage.TYPING, DayProgress.EXAMPLE, "", null, false, 0f, 0, 0L, "Fundamental rights", {}, {}, {}, {}, {}, {}, {})
}

@Preview(widthDp = 390)
@Composable
private fun PicturePreview() = BambooTheme { Box(Modifier.background(Color.Black).padding(20.dp)) { Picture(CheckInStage.LISTENING, DayProgress.EXAMPLE, true, 0.6f, 7, true, 300.dp) {} } }

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun CheckInStoppedPreview() = BambooTheme { CheckInPage(CheckInStage.ENDED, DayProgress.EXAMPLE, "", null, false, 0f, 0, 0L, "", {}, {}, {}, {}, {}, {}, {}) }

@Preview
@Composable
private fun QuestionPreview() = BambooTheme { Box(Modifier.background(Color.Black).padding(20.dp)) { Question() } }

@Preview
@Composable
private fun CameraSignPreview() = BambooTheme { Box(Modifier.background(Color.Black).padding(20.dp)) { CameraSign() } }

@Preview
@Composable
private fun LeavePreview() = BambooTheme { Box(Modifier.background(Color.Black).padding(20.dp)) { Leave("Stop the block", "x", Modifier) {} } }

@Preview
@Composable
private fun SymbolPreview() = BambooTheme { Box(Modifier.background(Color.Black)) { Symbol(Icons.Rounded.Keyboard, "Type", Soft, "x") {} } }
