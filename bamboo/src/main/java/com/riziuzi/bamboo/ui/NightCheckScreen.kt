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
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import kotlinx.coroutines.flow.first
import kotlin.math.sin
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

/** Round 8, design 1, in the app's own colours: paper and emerald by day; black, dark green cards and mint at night. */
private object N {
    val Back get() = dayNight(Color(0xFFF4F7F2), Color(0xFF000000))
    val Card get() = dayNight(Color.White, Color(0xFF0F1A18))
    val Line get() = dayNight(Color(0xFFE3E8E5), Color(0xFF1B2622))
    val Grey get() = dayNight(Color(0xFFD4DBD7), Color(0xFF24332F))
    val Ink get() = dayNight(Color(0xFF1E2B26), Color(0xFFE3ECE7))
    val Soft get() = dayNight(Color(0xFF5B6B64), Color(0xFF8FA39B))
    val Faint get() = dayNight(Color(0xFF9AA6A1), Color(0xFF5F6F69))
    val Green get() = dayNight(Color(0xFF34B082), Color(0xFF5FD1A0))
    val GreenPale get() = dayNight(Color(0xFFE6F4EC), Color(0xFF0E2A21))
    val Red get() = dayNight(Color(0xFFE0675C), Color(0xFFFF7468))
    val RedDeep get() = dayNight(Color(0xFFD95B50), Color(0xFFFF7468))
    val RedPale get() = dayNight(Color(0xFFFDECEB), Color(0xFF2A1513))
    val Moon = Color(0xFFF3EFD8)
}

/**
 * One unanswered half hour, ready to show: its time, the block's name and up to two desk photos. [minute] is where it
 * sits on the day line (minutes after midnight; -1 for another day), [range] its half hour ("10:30 – 11:00"), and
 * [answered] "yes" or "no" for one already answered that day (shown on the line, not as a card).
 */
data class NightItem(
    val key: String, val time: String, val name: String, val photos: List<File>,
    val minute: Int = -1, val range: String = time, val answered: String? = null,
)

/** The day the line shows: from [from] to [now] (minutes after midnight), with the stretches studied. */
data class NightDay(val from: Int, val now: Int, val studied: List<IntRange>)

/** What the Night check shows: the day and its half hours to answer. */
data class NightData(val day: NightDay, val items: List<NightItem>)

private val hm = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)

/**
 * The Night check (round 8, design 1: "the gap opens, the day steps back"). The day is a line of half hours, green
 * where you studied; a half hour whose check-in went unanswered is a red ring. Tap one: it opens into a card with
 * your desk photo, and the day steps back into a small map. Swipe right (or ✓) if you studied, left (or ✕) if not.
 * ✓ counts it after all for half its coins; ✕ turns it grey. When every one is answered the day comes back, and the
 * moon with a ✓ sits over it. Opened from ☰ or the night notification.
 */
@Composable
fun NightCheckScreen(onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val data by produceState<NightData?>(null) { value = withContext(Dispatchers.IO) { loadNight(ctx) } }
    val answers = remember { mutableStateMapOf<String, Int>() } // key → coins (>0 ✓) or -1 (✕)
    NightCheckContent(
        data = data,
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
        menu = { MenuButton(tint = N.Soft) },
    )
}

/** Reads the misses still open, and the day of the newest one: its studied stretches and its other answers. */
private suspend fun loadNight(ctx: android.content.Context): NightData {
    val dao = BambooDb.get(ctx).dao()
    val zone = ZoneId.systemDefault()
    val photos = DeskPhotos.all(ctx)
    val now = System.currentTimeMillis()
    val open = Attendance.open(ctx).sortedBy { it.fromMs }
    val day = Instant.ofEpochMilli(open.lastOrNull()?.fromMs ?: now).atZone(zone).toLocalDate()
    val start = day.atStartOfDay(zone).toInstant().toEpochMilli()
    val end = start + 86_400_000L
    fun minuteOf(ms: Long) = ((ms - start) / 60_000L).toInt()
    val blocks = dao.blocksOn(day.toString()).first()
    val studied = blocks.filter { it.blockType == com.riziuzi.bamboo.core.BlockType.FOCUS.name }.flatMap { b ->
        val len = (b.sessionMs / 60_000L).toInt().coerceAtLeast(1)
        dao.sessionsOf(b.clientEventId).map { s -> minuteOf(s.completedAtUtc).let { (it - len)..it } }
    }
    suspend fun item(m: Attendance.Miss, answered: String?): NightItem {
        val from = Instant.ofEpochMilli(m.fromMs).atZone(zone)
        val to = Instant.ofEpochMilli(m.toMs).atZone(zone)
        return NightItem(
            key = m.key,
            time = from.format(hm).lowercase(Locale.ENGLISH),
            name = dao.block(m.blockId)?.title?.takeIf { it.isNotBlank() } ?: "",
            photos = photos.filter { it.blockId == m.blockId && it.timeMs in m.fromMs..(m.toMs + 60_000L) }.mapNotNull { it.file }.take(2),
            minute = if (m.fromMs in start until end) minuteOf(m.fromMs) else -1,
            range = "${from.format(hm).lowercase(Locale.ENGLISH)} – ${to.format(hm).lowercase(Locale.ENGLISH)}",
            answered = answered,
        )
    }
    val doneThatDay = Attendance.all(ctx).filter { it.answer != null && it.fromMs in start until end }.map { item(it, it.answer) }
    val items = (open.map { item(it, null) } + doneThatDay).sortedBy { it.minute }
    val first = (listOfNotNull(blocks.minOfOrNull { minuteOf(it.startedAtUtc) }, items.filter { it.minute >= 0 }.minOfOrNull { it.minute }) + 7 * 60).min()
    val nowMin = if (now < end) minuteOf(now) else 24 * 60
    return NightData(NightDay((first / 60) * 60, nowMin.coerceAtLeast(first + 60), studied), items)
}

/**
 * The Night check's screen. [opened] starts with that half hour's card open (previews and frames); [mini] holds the
 * day line's step back still (tests).
 */
@Composable
private fun NightCheckContent(
    data: NightData?,
    answers: Map<String, Int>,
    onAnswer: (String, Boolean) -> Unit,
    menu: @Composable () -> Unit,
    opened: String? = null,
) {
    val night = AppLook.night
    var open by remember { mutableStateOf(opened) }
    val items = data?.items ?: emptyList()
    val waiting = items.filter { it.answered == null && it.key !in answers }
    // The cards: the one tapped first, then the rest in time order.
    val queue = open?.let { first -> waiting.sortedBy { if (it.key == first) -1 else it.minute } } ?: emptyList()
    LaunchedEffect(queue.isEmpty(), open) { if (open != null && queue.isEmpty()) { delay(350); open = null } }
    val mini by animateFloatAsState(if (open != null && queue.isNotEmpty()) 1f else 0f, tween(650), label = "mini")
    val coins = answers.values.filter { it > 0 }.sum()
    val allDone = data != null && waiting.isEmpty()

    Box(Modifier.fillMaxSize().background(N.Back).testTag("night-check")) {
        if (night) {
            Canvas(Modifier.fillMaxWidth().height(260.dp)) {
                drawRect(Brush.verticalGradient(listOf(Color(0xFF123C43), Color.Transparent)))
                for (s in 0 until 26) drawCircle(Color(1f, 1f, 0.94f, 0.25f + (s % 4) * 0.12f), 1.1.dp.toPx() / 2f, Offset((s * 71.3f) % size.width, (s * 29.7f) % (size.height * 0.6f)))
            }
        }
        // The top: ☰ and the moon with a tick.
        Box(Modifier.fillMaxWidth().statusBarsPadding().height(56.dp)) {
            Box(Modifier.padding(4.dp).align(Alignment.CenterStart)) { menu() }
            MoonCheckGlyph(N.Ink, fill = true, modifier = Modifier.align(Alignment.Center).size(22.dp))
        }
        if (data != null) {
            DayLine(
                data, answers, mini = mini, ring = queue.firstOrNull()?.key,
                onGap = { key -> if (waiting.any { it.key == key }) open = key },
                modifier = Modifier.fillMaxSize().statusBarsPadding().padding(top = 64.dp).navigationBarsPadding().padding(bottom = 24.dp),
            )
        }
        // The cards, while one is open.
        if (queue.isNotEmpty()) {
            CardStack(queue, onAnswer, Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 170.dp))
        }
        // Every one answered: the coins, then the moon with a ✓ over the day (never blank).
        val endK by animateFloatAsState(if (allDone && open == null) 1f else 0f, tween(700), label = "end")
        if (endK > 0f) {
            if (coins > 0) {
                Row(
                    Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 60.dp).graphicsLayer { alpha = endK }
                        .clip(RoundedCornerShape(50)).background(N.GreenPale).padding(horizontal = 14.dp, vertical = 5.dp).testTag("night-done"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("✓ +$coins", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = N.Green)
                    Spacer(Modifier.width(6.dp))
                    Canvas(Modifier.size(13.dp)) { coin() }
                }
            }
            Box(Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(top = 110.dp, end = 34.dp).graphicsLayer { alpha = endK }, contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(150.dp)) {
                    drawCircle(Brush.radialGradient(listOf((if (night) N.Moon.copy(alpha = 0.28f) else N.Green.copy(alpha = 0.16f)), Color.Transparent)))
                }
                MoonCheckGlyph(if (night) N.Moon else N.Green, modifier = Modifier.size(60.dp).testTag(if (coins == 0) "night-done" else "night-moon"))
            }
        }
    }
}

/**
 * The day as a line of half hours: green where you studied, grey where you didn't, a red ring (gently pulsing) at a
 * half hour with no answer; ✓ in green or a grey dot once answered. [mini] 0..1 steps it back into a small map at the
 * top right, with a ring round [ring], the half hour whose card is on top.
 */
@Composable
private fun DayLine(data: NightData, answers: Map<String, Int>, mini: Float, ring: String?, onGap: (String) -> Unit, modifier: Modifier) {
    val measurer = rememberTextMeasurer()
    val night = AppLook.night
    val t by produceState(0f) {
        if (Motion.calm) return@produceState
        val s = withFrameNanos { it }
        while (true) withFrameNanos { value = (it - s) / 1e9f }
    }
    val gaps = data.items.filter { it.minute >= 0 }
    val colors = listOf(N.Green, N.Grey, N.Line, N.Red, N.Back, N.Ink, N.Soft, N.Faint)
    val spots = remember { HashMap<String, Offset>() }
    Canvas(
        modifier.testTag("night-day").pointerInput(gaps) {
            detectTapGestures { p ->
                spots.entries.minByOrNull { (it.value - p).getDistance() }?.takeIf { (it.value - p).getDistance() < 34.dp.toPx() }?.let { onGap(it.key) }
            }
        },
    ) {
        val (green, grey, line, red, back, ink, soft, faint) = colors
        val d = data.day
        val hours = (d.now - d.from) / 60f
        val hourPx = minOf(56.dp.toPx(), (size.height - 30.dp.toPx()) / hours.coerceAtLeast(1f))
        val lx = size.width * 0.2f
        fun y(m: Float) = 12.dp.toPx() + (m - d.from) / 60f * hourPx
        // Stepped back, the whole day fits in a small map above the cards.
        val small = (92.dp.toPx() / (hours * hourPx + 24.dp.toPx())).coerceAtMost(0.36f)
        val sc = 1f - (1f - small) * mini
        val dx = size.width * 0.6f * mini
        val dy = -8.dp.toPx() * mini
        // Marks stay readable in the small map: half their size on screen, not a third.
        val k = 1f + (0.5f / sc - 1f) * mini
        spots.clear()
        withTransform({ translate(dx, dy); scale(sc, sc, pivot = Offset.Zero) }) {
            // The hours, every other one.
            var h = (d.from / 60)
            while (h * 60 <= d.now) {
                val l = measurer.measure(((h + 11) % 12 + 1).toString(), TextStyle(fontSize = 9.sp, color = faint))
                drawText(l, topLeft = Offset(lx - 34.dp.toPx() - l.size.width, y(h * 60f) - l.size.height / 2f))
                h += 2
            }
            // The half hours.
            var m = d.from
            while (m < d.now) {
                val studied = d.studied.any { r -> minOf(r.last, m + 30) - maxOf(r.first, m) >= 15 }
                drawLine(if (studied) green else grey, Offset(lx, y(m + 3f)), Offset(lx, y(m + 27f)), 5.dp.toPx() * k, StrokeCap.Round)
                m += 30
            }
            // The gaps, and what was answered.
            gaps.forEachIndexed { k, g ->
                val gy = y(g.minute + 15f)
                val a = answers[g.key]
                val state = g.answered ?: when { a == null -> null; a >= 0 -> "yes"; else -> "no" }
                val c = Offset(lx, gy)
                spots[g.key] = Offset(dx + c.x * sc, dy + c.y * sc)
                when (state) {
                    null -> {
                        val pulse = 0.5f + 0.5f * sin(t * 3f + k)
                        drawCircle(back, 7.dp.toPx() * k, c)
                        drawCircle(red, 7.dp.toPx() * k, c, style = Stroke(2.4.dp.toPx() * k))
                        drawCircle(red.copy(alpha = 0.25f + 0.25f * pulse), (11f + 2f * pulse).dp.toPx() * k, c, style = Stroke(2.4.dp.toPx() * k))
                    }
                    "yes" -> {
                        drawCircle(green, 6.dp.toPx() * k, c)
                        val tick = Path().apply {
                            moveTo(c.x - 2.6.dp.toPx(), c.y); lineTo(c.x - 0.6.dp.toPx(), c.y + 2.dp.toPx()); lineTo(c.x + 2.8.dp.toPx(), c.y - 2.2.dp.toPx())
                        }
                        drawPath(tick, back, style = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                    }
                    else -> drawCircle(grey, 6.dp.toPx() * k, c)
                }
                val label = measurer.measure(
                    listOf(g.time, g.name).filter { it.isNotEmpty() }.joinToString(" · "),
                    TextStyle(fontSize = 11.sp, color = if (state == null) ink else soft),
                )
                drawText(label, topLeft = Offset(lx + 18.dp.toPx(), gy - label.size.height / 2f), alpha = 1f - mini)
                if (g.key == ring && mini > 0.05f) drawCircle(green.copy(alpha = mini), 14.dp.toPx() * k, c, style = Stroke(2.4.dp.toPx() * k))
            }
            // Now.
            drawCircle(green, 4.dp.toPx() * k, Offset(lx, y(d.now.toFloat())))
            val nowL = measurer.measure("now", TextStyle(fontSize = 9.sp, color = green))
            drawText(nowL, topLeft = Offset(lx + 12.dp.toPx(), y(d.now.toFloat()) - nowL.size.height / 2f), alpha = 1f - mini)
        }
    }
}

private operator fun <T> List<T>.component6() = this[5]
private operator fun <T> List<T>.component7() = this[6]
private operator fun <T> List<T>.component8() = this[7]

/**
 * The open cards, the top one in front and up to two behind it. Swipe the top one right for ✓ (it tints green) or
 * left for ✕ (red), or tap ✓ / ✕; it flies off and the next comes forward.
 */
@Composable
private fun CardStack(queue: List<NightItem>, onAnswer: (String, Boolean) -> Unit, modifier: Modifier) {
    val scope = rememberCoroutineScope()
    Box(modifier.fillMaxWidth(0.74f).height(330.dp), contentAlignment = Alignment.TopCenter) {
        queue.take(3).withIndex().reversed().forEach { (j, item) ->
            key(item.key) {
                val x = remember { Animatable(0f) }
                val lift by animateFloatAsState(j.toFloat(), tween(400), label = "lift")
                var w by remember { mutableFloatStateOf(1f) }
                fun fling(yes: Boolean) = scope.launch {
                    x.animateTo(if (yes) w * 1.3f else -w * 1.3f, tween(320))
                    onAnswer(item.key, yes)
                }
                val drag = (x.value / (w * 0.5f)).coerceIn(-1f, 1f)
                NightCard(
                    item, tint = if (j == 0) drag else 0f, onYes = { if (j == 0) fling(true) }, onNo = { if (j == 0) fling(false) },
                    modifier = Modifier
                        .onSizeChanged { w = it.width.toFloat() }
                        .graphicsLayer {
                            translationX = x.value
                            translationY = -10.dp.toPx() * lift
                            rotationZ = drag * 17f
                            val s = 1f - 0.06f * lift
                            scaleX = s; scaleY = s
                        }
                        .then(
                            if (j == 0) Modifier.pointerInput(item.key) {
                                detectHorizontalDragGestures(
                                    onDragEnd = {
                                        when {
                                            x.value > w * 0.3f -> fling(true)
                                            x.value < -w * 0.3f -> fling(false)
                                            else -> scope.launch { x.animateTo(0f, spring(0.7f, Spring.StiffnessMediumLow)) }
                                        }
                                    },
                                ) { c, d -> c.consume(); scope.launch { x.snapTo(x.value + d) } }
                            } else Modifier,
                        ),
                    dim = 0.3f * lift,
                )
            }
        }
    }
}

/** One half hour's card: the desk photo, the time, the block, then ✕ and ✓. [tint] -1..1 while it is swiped. */
@Composable
private fun NightCard(item: NightItem, tint: Float, onYes: () -> Unit, onNo: () -> Unit, modifier: Modifier, dim: Float = 0f) {
    Box(modifier.fillMaxWidth().height(330.dp).clip(RoundedCornerShape(22.dp)).background(N.Card).border(1.dp, N.Line, RoundedCornerShape(22.dp)).testTag("night-card")) {
        Column(Modifier.fillMaxSize().padding(12.dp)) {
            Box(Modifier.fillMaxWidth().height(172.dp).clip(RoundedCornerShape(14.dp))) {
                if (item.photos.isEmpty()) DeskDrawing() else DeskPhoto(item.photos.first())
            }
            Spacer(Modifier.height(14.dp))
            Text(item.range, fontSize = 17.sp, fontWeight = FontWeight.Medium, color = N.Ink, modifier = Modifier.padding(start = 6.dp))
            if (item.name.isNotEmpty()) Text(item.name, fontSize = 12.sp, color = N.Soft, modifier = Modifier.padding(start = 6.dp, top = 3.dp))
            Spacer(Modifier.weight(1f))
            Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                Round("✕", N.RedPale, N.RedDeep, Modifier.testTag("night-no"), onNo)
                Round("✓", N.GreenPale, N.Green, Modifier.testTag("night-yes"), onYes)
            }
        }
        if (tint != 0f) {
            val a = (kotlin.math.abs(tint) * 2.2f).coerceAtMost(1f) * 0.9f
            Box(Modifier.fillMaxSize().background((if (tint > 0) N.Green else N.Red).copy(alpha = 0.16f * a)), contentAlignment = Alignment.TopCenter) {
                Text(if (tint > 0) "✓" else "✕", fontSize = 64.sp, fontWeight = FontWeight.Light, color = (if (tint > 0) N.Green else N.Red).copy(alpha = a), modifier = Modifier.padding(top = 60.dp))
            }
        }
        if (dim > 0f) Box(Modifier.fillMaxSize().background(N.Back.copy(alpha = dim.coerceAtMost(0.85f))))
    }
}

private fun DrawScope.coin() {
    val r = size.minDimension / 2
    drawCircle(Color(0xFFF2C46B), r)
    drawCircle(Color(0xFFB98A2E), r * 0.64f, style = Stroke(r * 0.18f))
}

@Composable
private fun Round(t: String, bg: Color, fg: Color, modifier: Modifier, onClick: () -> Unit) {
    Box(modifier.size(44.dp).clip(CircleShape).background(bg).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Text(t, fontSize = 17.sp, fontWeight = FontWeight.Medium, color = fg)
    }
}

/** A desk photo, decoded small off the main thread. */
@Composable
private fun DeskPhoto(f: File) {
    val img by produceState<ImageBitmap?>(null, f) {
        value = withContext(Dispatchers.IO) {
            runCatching { BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = 4 })?.asImageBitmap() }.getOrNull()
        }
    }
    img?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) } ?: DeskDrawing()
}

/** No photo for that half hour: the desk drawn quietly, a book and a mug, in the app's colours. */
@Composable
internal fun DeskDrawing() {
    val night = AppLook.night
    Canvas(Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        drawRect(Brush.verticalGradient(if (night) listOf(Color(0xFF1A2A25), Color(0xFF0C1613)) else listOf(Color(0xFFE6EEE9), Color(0xFFCFDCD5))))
        drawCircle(
            Brush.radialGradient(listOf(if (night) Color(0x389BE8A8) else Color(0xCCFFFFFF), Color.Transparent), Offset(w * 0.25f, h * 0.2f), w * 0.7f),
            w * 0.7f, Offset(w * 0.25f, h * 0.2f),
        )
        drawRect(if (night) Color(0xFF24332F) else Color(0xFFB9C9C0), Offset(0f, h * 0.72f), androidx.compose.ui.geometry.Size(w, h * 0.28f))
        rotate(-4.5f, pivot = Offset(w * 0.52f, h * 0.74f)) {
            drawRect(if (night) Color(0xFF33463F) else Color(0xFFF7FAF8), Offset(w * 0.32f, h * 0.62f), androidx.compose.ui.geometry.Size(w * 0.4f, h * 0.2f))
        }
        drawLine(if (night) Color(0xFF4A5F57) else Color(0xFF9FB2A8), Offset(w * 0.52f, h * 0.63f), Offset(w * 0.52f, h * 0.82f), 1.dp.toPx())
        drawRect((if (night) Color(0xFF5FD1A0) else Color(0xFF34B082)).copy(alpha = 0.7f), Offset(w * 0.14f, h * 0.62f), androidx.compose.ui.geometry.Size(w * 0.1f, h * 0.12f))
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

private val sampleNight = NightData(
    NightDay(7 * 60, 21 * 60 + 30, listOf(7 * 60..10 * 60 + 30, 11 * 60..12 * 60 + 30, 14 * 60..14 * 60 + 30, 15 * 60..16 * 60 + 30, 17 * 60..19 * 60, 20 * 60..21 * 60 + 30)),
    listOf(
        NightItem("a#0", "10:30", "Polity", emptyList(), 10 * 60 + 30, "10:30 – 11:00"),
        NightItem("b#1", "2:30", "Maths", emptyList(), 14 * 60 + 30, "2:30 – 3:00"),
        NightItem("c#2", "6:00", "DSA", emptyList(), 18 * 60, "6:00 – 6:30"),
    ),
)

@Preview(widthDp = 380, heightDp = 780)
@Composable
private fun NightCheckContentPreview() {
    NightCheckContent(data = sampleNight, answers = emptyMap(), onAnswer = { _, _ -> }, menu = {})
}

/** Round 14: a day with nothing studied and nothing to answer (what an empty Night check looks like now). */
@Preview(widthDp = 380, heightDp = 780)
@Composable
private fun NightCheckEmptyPreview() {
    NightCheckContent(data = NightData(NightDay(7 * 60, 21 * 60 + 30, emptyList()), emptyList()), answers = emptyMap(), onAnswer = { _, _ -> }, menu = {})
}

@Preview(widthDp = 380, heightDp = 780)
@Composable
private fun NightCheckOpenPreview() {
    NightCheckContent(data = sampleNight, answers = emptyMap(), onAnswer = { _, _ -> }, menu = {}, opened = "a#0")
}

@Preview(widthDp = 380, heightDp = 780)
@Composable
private fun NightCheckDonePreview() {
    NightCheckContent(data = sampleNight, answers = mapOf("a#0" to 2, "b#1" to -1, "c#2" to 2), onAnswer = { _, _ -> }, menu = {})
}

@Preview
@Composable
private fun NightCardPreview() {
    Box(Modifier.background(Color(0xFFF4F7F2)).padding(12.dp).width(260.dp)) {
        NightCard(sampleNight.items[0], tint = 0.4f, onYes = {}, onNo = {}, modifier = Modifier)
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
