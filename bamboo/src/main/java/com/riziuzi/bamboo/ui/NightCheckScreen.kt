package com.riziuzi.bamboo.ui

import android.graphics.BitmapFactory
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.riziuzi.bamboo.data.BambooDb
import com.riziuzi.bamboo.desk.DeskPhotos
import com.riziuzi.bamboo.focus.Attendance
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private object N {
    val Back get() = dayNight(Color(0xFF0E1714), Color(0xFF000000))
    val Sheet get() = dayNight(Color.White, Color(0xFF0B1311))
    val Card get() = dayNight(Color.White, Color(0xFF111C19))
    val Handle get() = dayNight(Color(0xFFD5DBD8), Color(0xFF2A3833))
    val Glyph get() = dayNight(Color(0xFF2F3B36), Color(0xFFDCE6E1))
    val Ink get() = dayNight(Color(0xFF1D2A24), Color(0xFFE3ECE7))
    val Soft get() = dayNight(Color(0xFF8A9792), Color(0xFF7F918A))
    val Edge get() = dayNight(Color(0xFFEDF0EE), Color(0xFF1C2925))
    val Red = Color(0xFFFF7468)
    val RedDeep get() = dayNight(Color(0xFFD95B50), Color(0xFFFF8A7E))
    val RedPale get() = dayNight(Color(0xFFFDECEB), Color(0xFF3A1714))
    val RedCard get() = dayNight(Color(0xFFFFF3F2), Color(0xFF1E0F0D))
    val RedEdge get() = dayNight(Color(0xFFF6D3CF), Color(0xFF4A211D))
    val Green get() = dayNight(Color(0xFF2F9E73), Color(0xFF5FD1A0))
    val GreenPale get() = dayNight(Color(0xFFE4F5EC), Color(0xFF0F2C21))
    val GreenCard get() = dayNight(Color(0xFFEEF8F3), Color(0xFF0B1F18))
    val GreenEdge get() = dayNight(Color(0xFFCFE9DC), Color(0xFF1E4A38))
    val Grey get() = dayNight(Color(0xFFC9CFCC), Color(0xFF3A4743))
    val Gold = Color(0xFFC9952E)
}

/** One unanswered half hour, ready to show: its time, the block's name and up to two desk photos. */
data class NightItem(val key: String, val time: String, val name: String, val photos: List<File>)

private val hm = DateTimeFormatter.ofPattern("h:mm", Locale.ENGLISH)

/**
 * The Night check (round 3): the half hours whose check-in went unanswered, each with its desk photos. ✓ counts it
 * after all for half its coins (it wasn't checked live); ✕ leaves it red. Opened from ☰ or the night notification.
 */
@Composable
fun NightCheckScreen(onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val items by produceState<List<NightItem>?>(null) {
        value = withContext(Dispatchers.IO) {
            val dao = BambooDb.get(ctx).dao()
            val photos = DeskPhotos.all(ctx)
            Attendance.open(ctx).sortedBy { it.fromMs }.map { m ->
                NightItem(
                    key = m.key,
                    time = Instant.ofEpochMilli(m.fromMs).atZone(ZoneId.systemDefault()).format(hm),
                    name = dao.block(m.blockId)?.title?.takeIf { it.isNotBlank() } ?: "",
                    photos = photos.filter { it.blockId == m.blockId && it.timeMs in m.fromMs..(m.toMs + 60_000L) }.mapNotNull { it.file }.take(2),
                )
            }
        }
    }
    val answers = remember { mutableStateMapOf<String, Int>() } // key → coins (>0 ✓) or -1 (✕)
    val list = items
    LaunchedEffect(list?.size, answers.size) {
        if (list != null && list.isNotEmpty() && answers.size == list.size) {
            delay(2_200)
            onClose()
        }
    }
    NightCheckContent(
        items = list,
        answers = answers,
        onAnswer = { key, yes ->
            if (key !in answers) {
                answers[key] = if (yes) 0 else -1
                scope.launch {
                    val coins = withContext(Dispatchers.IO) { Attendance.answer(ctx, key, yes) }
                    if (yes) answers[key] = coins.coerceAtLeast(1)
                }
            }
        },
        menu = { MenuButton(tint = Color(0xFFDDE5E1)) },
    )
}

@Composable
private fun NightCheckContent(
    items: List<NightItem>?,
    answers: Map<String, Int>,
    onAnswer: (String, Boolean) -> Unit,
    menu: @Composable () -> Unit,
) {
    Box(Modifier.fillMaxSize().background(N.Back).testTag("night-check")) {
        Box(Modifier.statusBarsPadding().padding(4.dp)) { menu() }
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).background(N.Sheet)
                .navigationBarsPadding().padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 18.dp),
        ) {
            Box(Modifier.align(Alignment.CenterHorizontally).size(34.dp, 4.dp).clip(CircleShape).background(N.Handle))
            Spacer(Modifier.height(12.dp))
            Row(Modifier.padding(horizontal = 4.dp).padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                MoonCheckGlyph(N.Glyph, fill = true, modifier = Modifier.size(22.dp))
                Spacer(Modifier.weight(1f))
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    items?.forEach { it ->
                        val a = answers[it.key]
                        val c by animateColorAsState(when { a == null -> N.Red; a >= 0 -> N.Green; else -> N.Grey }, tween(400), label = "dot")
                        Box(Modifier.size(7.dp).clip(CircleShape).background(c))
                    }
                }
            }
            val all = items != null && answers.size >= items.size
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
                items?.forEach { NightCard(it, answers[it.key], onAnswer) }
            }
            AnimatedVisibility(all, enter = fadeIn(tween(300)) + scaleIn(spring(0.5f, Spring.StiffnessLow), initialScale = 0.5f)) {
                Text("✓", fontSize = 28.sp, color = N.Green, modifier = Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 6.dp).testTag("night-done"), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
        }
    }
}

@Composable
private fun NightCard(item: NightItem, answer: Int?, onAnswer: (String, Boolean) -> Unit) {
    val bg by animateColorAsState(when { answer == null -> N.Card; answer >= 0 -> N.GreenCard; else -> N.RedCard }, tween(400), label = "bg")
    val edge by animateColorAsState(when { answer == null -> N.Edge; answer >= 0 -> N.GreenEdge; else -> N.RedEdge }, tween(400), label = "edge")
    Row(
        Modifier.padding(bottom = 8.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(bg).border(1.dp, edge, RoundedCornerShape(18.dp))
            .padding(10.dp).testTag("night-card"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            if (item.photos.isEmpty()) EmptyPhoto() else item.photos.forEach { DeskThumb(it) }
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(item.time, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = N.Ink)
            if (item.name.isNotEmpty()) Text(item.name, fontSize = 12.sp, color = N.Soft, modifier = Modifier.padding(top = 2.dp))
        }
        Box(contentAlignment = Alignment.CenterEnd) {
            val gone by animateFloatAsState(if (answer == null) 1f else 0f, tween(300), label = "yn")
            Row(Modifier.graphicsLayer { alpha = gone }, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Round("✓", N.GreenPale, N.Green, Modifier.testTag("night-yes")) { if (answer == null) onAnswer(item.key, true) }
                Round("✕", N.RedPale, N.RedDeep, Modifier.testTag("night-no")) { if (answer == null) onAnswer(item.key, false) }
            }
            if (answer != null) Mark(answer)
        }
    }
}

/** The answer's mark: a coin and +N rising, or ✕. */
@Composable
private fun Mark(answer: Int) {
    val pop = remember { Animatable(0.4f) }
    LaunchedEffect(Unit) { pop.animateTo(1f, spring(0.45f, Spring.StiffnessMedium)) }
    Box(Modifier.padding(end = 6.dp).graphicsLayer { scaleX = pop.value; scaleY = pop.value }) {
        if (answer < 0) {
            Text("✕", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = N.RedDeep)
        } else if (answer > 0) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Canvas(Modifier.size(13.dp)) { coin() }
                Spacer(Modifier.width(4.dp))
                Text("+$answer", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = N.Green)
            }
            val fly = remember { Animatable(0f) }
            LaunchedEffect(Unit) { fly.animateTo(1f, tween(1200)) }
            Text(
                "+$answer", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = N.Gold,
                modifier = Modifier.offset(x = 10.dp, y = (-46 * fly.value).dp).graphicsLayer { alpha = 1f - fly.value },
            )
        }
    }
}

private fun DrawScope.coin() {
    val r = size.minDimension / 2
    drawCircle(Color(0xFFF2C46B), r)
    drawCircle(Color(0xFFB98A2E), r * 0.64f, style = androidx.compose.ui.graphics.drawscope.Stroke(r * 0.18f))
}

@Composable
private fun Round(t: String, bg: Color, fg: Color, modifier: Modifier, onClick: () -> Unit) {
    Box(modifier.size(38.dp).clip(CircleShape).background(bg).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Text(t, fontSize = 15.sp, color = fg)
    }
}

/** A desk photo, decoded small off the main thread. */
@Composable
private fun DeskThumb(f: File) {
    val img by produceState<ImageBitmap?>(null, f) {
        value = withContext(Dispatchers.IO) {
            runCatching { BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = 4 })?.asImageBitmap() }.getOrNull()
        }
    }
    val m = Modifier.size(40.dp, 52.dp).clip(RoundedCornerShape(9.dp))
    img?.let { Image(it, null, m, contentScale = ContentScale.Crop) } ?: EmptyPhoto()
}

/** No photo for that half hour: a dim desk under a lamp. */
@Composable
private fun EmptyPhoto() {
    Canvas(Modifier.size(40.dp, 52.dp).clip(RoundedCornerShape(9.dp))) {
        drawRect(Brush.verticalGradient(listOf(Color(0xFF4A3F36), Color(0xFF221C18))))
        drawCircle(Brush.radialGradient(listOf(Color(0x66FFD696), Color(0x00FFD696)), Offset(size.width * 0.3f, size.height * 0.15f), size.width * 0.9f))
        drawRect(Color(0xF24E4238), Offset(0f, size.height * 0.85f))
    }
}

/** A crescent with a tick in it: the Night check. [fill] draws the crescent solid. */
@Composable
fun MoonCheckGlyph(tint: Color, fill: Boolean = false, modifier: Modifier = Modifier.size(20.dp)) {
    Canvas(modifier) {
        val u = size.width / 20f
        val moon = Path().apply {
            moveTo(13.5f * u, 3.5f * u)
            cubicTo(9.6f * u, 1.9f * u, 4.9f * u, 3.6f * u, 3.5f * u, 7.6f * u)
            cubicTo(2.0f * u, 11.7f * u, 4.2f * u, 16.2f * u, 8.3f * u, 17.4f * u)
            cubicTo(11.7f * u, 18.4f * u, 15.0f * u, 16.4f * u, 16.5f * u, 13.1f * u)
            cubicTo(13.4f * u, 13.6f * u, 10.6f * u, 11.3f * u, 10.4f * u, 8.2f * u)
            cubicTo(10.3f * u, 6.3f * u, 11.5f * u, 4.5f * u, 13.5f * u, 3.5f * u)
            close()
        }
        if (fill) drawPath(moon, tint)
        else {
            val st = androidx.compose.ui.graphics.drawscope.Stroke(1.6f * u, join = androidx.compose.ui.graphics.StrokeJoin.Round, cap = androidx.compose.ui.graphics.StrokeCap.Round)
            drawPath(moon, tint, style = st)
            drawPath(Path().apply { moveTo(7f * u, 10.2f * u); lineTo(8.8f * u, 12f * u); lineTo(12f * u, 8.6f * u) }, tint, style = st)
        }
    }
}

@Preview(widthDp = 380, heightDp = 760)
@Composable
private fun NightCheckContentPreview() {
    NightCheckContent(
        items = listOf(NightItem("a#0", "10:30", "Maths", emptyList()), NightItem("b#1", "3:00", "Polity", emptyList()), NightItem("c#2", "5:00", "", emptyList())),
        answers = mapOf("b#1" to 5),
        onAnswer = { _, _ -> },
        menu = {},
    )
}

@Preview
@Composable
private fun NightCardPreview() {
    Column(Modifier.background(Color.White).padding(12.dp)) {
        NightCard(NightItem("a", "10:30", "Maths", emptyList()), null) { _, _ -> }
        NightCard(NightItem("b", "3:00", "Polity", emptyList()), -1) { _, _ -> }
    }
}

@Preview
@Composable
private fun MoonCheckGlyphPreview() {
    Row(Modifier.background(Color.White).padding(10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        MoonCheckGlyph(Color(0xFF687871))
        MoonCheckGlyph(Color(0xFF2F3B36), fill = true)
    }
}
