package com.riziuzi.bamboo.morning

import android.media.MediaPlayer
import android.os.SystemClock
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.riziuzi.bamboo.ui.AppFont
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

private fun t(size: Int, w: FontWeight = FontWeight.Bold, c: Color = Color.White, h: Float = 1.3f) = TextStyle(fontFamily = AppFont, fontWeight = w, fontSize = size.sp, lineHeight = (size * h).sp, color = c)

/** The music of the reading. It fades in, and it fades away by itself when the page goes. */
private class Tune(private val m: MediaPlayer?) {
    private var v = 0f
    suspend fun to(goal: Float, ms: Int) {
        val n = (ms / 40).coerceAtLeast(1)
        val from = v
        for (i in 1..n) { v = from + (goal - from) * i / n; runCatching { m?.setVolume(v, v) }; delay(40) }
    }

    fun close() { runCatching { m?.stop() }; m?.release() }
}

/**
 * Reading aloud before the push-ups. It lies over the camera's picture: first you see only yourself, then the picture gets
 * darker, and one line at a time gets bright with your voice. A tap goes to the next line, and without a microphone the
 * words go on by themselves. [onLife]: somebody speaks or touches the screen. [onDone] gives what was heard (null: too
 * little to say anything about it).
 */
@Composable
fun ReadingPage(r: Reading, onLife: () -> Unit, onDone: (VoicePoints?) -> Unit) {
    val ctx = LocalContext.current
    val voice = remember { VoiceMeter() }
    var line by remember { mutableIntStateOf(-1) }
    var said by remember { mutableFloatStateOf(0f) }
    var level by remember { mutableFloatStateOf(0f) }
    var hold by remember { mutableStateOf(false) }
    var unheard by remember { mutableStateOf(false) }
    var skip by remember { mutableStateOf(false) }
    val life by rememberUpdatedState(onLife)
    val done by rememberUpdatedState(onDone)
    DisposableEffect(Unit) { onDispose { Thread { voice.stop() }.start() } }
    LaunchedEffect(r) {
        val tune = Tune(SoftMusic.tune(ctx, r.music))
        try {
            voice.start()
            // First only you, and the room is measured with the music in it.
            tune.to(.32f, 1300)
            delay(1500)
            val t0 = SystemClock.elapsedRealtime()
            voice.stats.counting = true
            var read = 0
            for (i in r.lines.indices) {
                line = i
                said = 0f
                skip = false
                val need = wordsOf(r.lines[i]).map(::wordMs)
                val all = need.sum().toFloat()
                var spoken = 0f
                var still = 0f
                val shown = SystemClock.elapsedRealtime()
                var last = shown
                var begun = false
                while (!skip) {
                    delay(16)
                    val n = SystemClock.elapsedRealtime()
                    val dt = (n - last).coerceAtMost(80).toFloat()
                    last = n
                    level = voice.level
                    if (voice.stats.speaking) { spoken += dt; still = 0f; begun = true; life() } else still += dt
                    if (voice.failed) { spoken += dt * .9f; still = 999f; begun = true }
                    var left = spoken
                    var k = 0
                    while (k < need.size && left >= need[k]) { left -= need[k]; k++ }
                    said = if (k >= need.size) need.size.toFloat() else k + left / need[k]
                    unheard = !begun && n - shown > 6000
                    if (!begun) continue
                    if (spoken >= all && (still > 320 || spoken > all + 1500)) break
                    // Somebody who reads fast is ready before the words are.
                    if (spoken > all * .5f && still > 900) break
                }
                // A line that was tapped away was not read.
                read += if (skip && said < need.size) said.toInt() else need.size
                unheard = false
                said = need.size.toFloat()
                voice.stats.endLine()
                delay(if (i == r.lines.lastIndex) 200 else 340)
                if (SystemClock.elapsedRealtime() - t0 > LIMIT_MS) break
            }
            voice.stats.counting = false
            // The mouth is closed now, and the face is calm: this is often the best moment for the photo.
            hold = true
            delay(2300)
            val p = if (voice.failed) null else voice.stats.points(read)
            tune.to(0f, 700)
            done(p)
        } finally {
            withContext(NonCancellable) { tune.close() }
        }
    }
    ReadingOver(r, line, said, level, hold, unheard) { skip = true; onLife() }
}

/** Nobody has to read for longer than this. */
private const val LIMIT_MS = 120_000L

/** What lies over the camera: the lines, how far you are, and how loud your voice is. */
@Composable
internal fun ReadingOver(r: Reading, line: Int, said: Float, level: Float, hold: Boolean, unheard: Boolean, onTap: () -> Unit) {
    val dark by animateFloatAsState(if (line < 0) 0f else if (hold) .15f else 1f, tween(if (hold) 700 else 1700, easing = FastOutSlowInEasing), label = "dark")
    Box(
        Modifier.fillMaxSize().testTag("reading")
            .background(Brush.verticalGradient(0f to Color.Black.copy(.5f * dark), .3f to Color.Black.copy(.5f * dark), .62f to Color.Black.copy(.76f * dark), 1f to Color.Black.copy(.9f * dark)))
            .clickable(remember { MutableInteractionSource() }, null, onClickLabel = "Next line", onClick = onTap),
    ) {
        Column(Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 70.dp).alpha(1 - dark), horizontalAlignment = Alignment.CenterHorizontally) {
            if (!hold) { Text("Manifest", style = t(38, FontWeight.ExtraBold)); Text(r.from, Modifier.padding(horizontal = 24.dp), style = t(18, FontWeight.Medium).copy(textAlign = TextAlign.Center)) }
        }
        Row(Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 20.dp, start = 24.dp, end = 24.dp).fillMaxWidth().alpha(dark), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            r.lines.indices.forEach { i ->
                val on by animateFloatAsState(if (i < line || hold) 1f else if (i == line) (said / wordsOf(r.lines[i]).size).coerceIn(0f, 1f) else 0f, tween(180, easing = LinearEasing), label = "bar")
                Box(Modifier.weight(1f).height(5.dp).clip(CircleShape).background(Color.White.copy(.28f))) { Box(Modifier.fillMaxWidth(on).height(5.dp).background(Color(0xFFFFE08A))) }
            }
        }
        AnimatedContent(
            if (hold) -2 else line, Modifier.align(Alignment.Center).padding(horizontal = 26.dp).fillMaxWidth(),
            transitionSpec = { (fadeIn(tween(420, 120)) + slideInVertically(tween(520, 80)) { it / 5 }) togetherWith (fadeOut(tween(260)) + slideOutVertically(tween(360)) { -it / 6 }) },
            contentAlignment = Alignment.Center, label = "line",
        ) { i ->
            when {
                i == -2 -> Text("Look into the camera and hold still.", Modifier.fillMaxWidth(), style = t(28, FontWeight.ExtraBold).copy(textAlign = TextAlign.Center))
                i in r.lines.indices -> SpokenLine(r.lines[i], if (i == line) said else 99f)
                else -> Spacer(Modifier.height(1.dp))
            }
        }
        if (line >= 0 && !hold) VoiceBars(level, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 96.dp))
        val tell by animateFloatAsState(if (unheard) 1f else 0f, tween(400), label = "tell")
        if (tell > 0f) Text(
            "No voice detected. Speak louder, or tap for the next line.",
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(start = 26.dp, end = 26.dp, bottom = 30.dp).fillMaxWidth().alpha(tell),
            style = t(17, FontWeight.Bold, Color.White.copy(.9f)).copy(textAlign = TextAlign.Center),
        )
    }
}

/** The words that are already said are bright, the others wait. */
@Composable
private fun SpokenLine(line: String, said: Float) {
    val w = wordsOf(line)
    Text(
        buildAnnotatedString {
            w.forEachIndexed { i, s ->
                withStyle(SpanStyle(Color.White.copy(.42f + .58f * (said - i).coerceIn(0f, 1f)))) { append(s) }
                if (i < w.lastIndex) append(" ")
            }
        },
        Modifier.fillMaxWidth(), style = t(if (line.length > 72) 30 else 35, FontWeight.ExtraBold, h = 1.28f).copy(textAlign = TextAlign.Center),
    )
}

/** Yellow bars that stand up when you speak, and turn green when your voice is strong. */
@Composable
private fun VoiceBars(level: Float, modifier: Modifier = Modifier) {
    val l by animateFloatAsState(level, tween(90, easing = LinearEasing), label = "voice")
    Canvas(modifier.size(280.dp, 60.dp)) {
        val at = SystemClock.uptimeMillis() / 1000f
        for (i in 0 until 25) {
            val h = (5 + l * 50 * abs(sin(i * .9f + at * 7)) * (1 - abs(i - 12) / 15f)).dp.toPx()
            drawRoundRect(if (l > .6f) Color(0xFF6FDBAB) else Color(0xFFFFE08A), Offset(center.x + (i - 12) * 11.dp.toPx() - 3.dp.toPx(), center.y - h / 2), Size(6.dp.toPx(), h), CornerRadius(3.dp.toPx()))
        }
    }
}

/** After the reading: the best photo so far, the number, one good thing and one tip. Then the push-ups. */
@Composable
internal fun ReadingResult(photo: ImageBitmap?, v: VoicePoints?, night: Boolean, onNext: () -> Unit, next: String = "Start push-ups") {
    val ink = if (night) Color(0xFFEAF2EE) else Color(0xFF1E2B26)
    val soft = if (night) Color(0xFFB8C7C0) else Color(0xFF4C5B54)
    val card = if (night) Color(0xFF1C2622) else Color.White
    var seen by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { seen = true }
    val pop by animateFloatAsState(if (seen) 1f else 0f, tween(800, easing = FastOutSlowInEasing), label = "pop")
    Column(
        Modifier.fillMaxSize().background(if (night) Color(0xFF0B100E) else Color(0xFFF6F1E6)).clickable(remember { MutableInteractionSource() }, null) {}
            .statusBarsPadding().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 18.dp).testTag("reading-result"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            if (photo != null) {
                Box(Modifier.rotate(-1.2f).scale(.9f + .1f * pop).alpha(pop).clip(RoundedCornerShape(30.dp)).background(card).padding(11.dp)) {
                    Image(photo, "Your best photo", Modifier.width(250.dp).aspectRatio(.8f).clip(RoundedCornerShape(22.dp)), contentScale = ContentScale.Crop)
                }
                Spacer(Modifier.height(24.dp))
            }
            if (v != null) {
                val n = (v.total * pop).roundToInt()
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("$n", Modifier.width(96.dp), style = t(60, FontWeight.ExtraBold, ink, 1f).copy(textAlign = TextAlign.Center))
                    Column(Modifier.weight(1f)) {
                        Text("Your voice", style = t(16, FontWeight.Bold, soft))
                        Spacer(Modifier.height(6.dp))
                        Box(Modifier.fillMaxWidth().height(18.dp).clip(CircleShape).background(if (night) Color(0xFF25302B) else Color(0xFFE3DCCB))) {
                            Box(Modifier.fillMaxWidth((n / 100f).coerceIn(.06f, 1f)).height(18.dp).clip(CircleShape).background(Color(0xFF34B082)))
                        }
                    }
                }
                Spacer(Modifier.height(22.dp))
                Text(VoiceTips.good(v), style = t(24, FontWeight.ExtraBold, ink, 1.2f).copy(textAlign = TextAlign.Center))
                Spacer(Modifier.height(8.dp))
                Text(VoiceTips.next(v), style = t(18, FontWeight.Medium, soft).copy(textAlign = TextAlign.Center))
            } else Text("Reading completed", style = t(26, FontWeight.ExtraBold, ink, 1.2f).copy(textAlign = TextAlign.Center))
        }
        Spacer(Modifier.height(14.dp))
        Box(Modifier.fillMaxWidth().height(70.dp).testTag("reading-next").clickable(role = Role.Button, onClick = onNext)) {
            Box(Modifier.fillMaxWidth().height(70.dp).clip(RoundedCornerShape(24.dp)).background(Color(0xFFD99A1E)))
            Box(Modifier.fillMaxWidth().height(64.dp).clip(RoundedCornerShape(24.dp)).background(Color(0xFFFFC83D)), contentAlignment = Alignment.Center) { Text(next, style = t(21, FontWeight.ExtraBold, Color(0xFF4A3205))) }
        }
    }
}

// ---------------------------------------------------------------- previews
private val sampleVoice = VoicePoints(.8f, .6f, .9f, .8f, .7f, 78f, 66f, 128)
private val sampleText = MorningText.of(DayFacts(java.time.LocalDateTime.of(2026, 12, 28, 6, 31), found = com.riziuzi.bamboo.focus.HelpRule.Found("late", 9, 12, 25, "Maths"), subject = "Maths", start = 540))

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun ReadingPagePreview() = Box(Modifier.fillMaxSize().background(Color(0xFF45605A))) { ReadingOver(sampleText, 1, 5.4f, .7f, hold = false, unheard = false) {} }

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun ReadingOverPreview() = Box(Modifier.fillMaxSize().background(Color(0xFF45605A))) { ReadingOver(sampleText, 2, 0f, 0f, hold = false, unheard = true) {} }

@Preview(widthDp = 390)
@Composable
private fun SpokenLinePreview() = Box(Modifier.background(Color.Black)) { SpokenLine("I am ready. I begin now.", 3.5f) }

@Preview
@Composable
private fun VoiceBarsPreview() = Box(Modifier.background(Color.Black)) { VoiceBars(.7f) }

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun ReadingResultPreview() = ReadingResult(ImageBitmap(80, 100), sampleVoice, night = false, onNext = {})
