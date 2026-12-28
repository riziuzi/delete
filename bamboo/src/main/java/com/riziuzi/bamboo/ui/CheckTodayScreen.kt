package com.riziuzi.bamboo.ui

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.riziuzi.bamboo.R
import com.riziuzi.bamboo.data.BambooDb
import com.riziuzi.bamboo.focus.Attendance
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private object C {
    val Bg get() = Bamboo.Paper
    val Card get() = Bamboo.Card
    val Ink get() = Bamboo.Ink
    val Said get() = dayNight(Color(0xFF23302B), Color(0xFFDCE6E1))
    val Soft get() = Bamboo.InkSoft
    val None get() = dayNight(Color(0xFF9AA6A1), Color(0xFF5F6F69))
    val Track get() = dayNight(Color(0xFFE3E8E5), Color(0xFF1F2B27))
    val Future get() = dayNight(Color(0xFFE9EDEA), Color(0xFF141F1C))
    val Now = Color(0xFFFF7468)
}

/** How a check-in is marked on Check today. */
enum class TodayMark(val icon: String, private val bgDay: Color, private val bgNight: Color, private val fgDay: Color, private val fgNight: Color, val dot: Color) {
    OK("✓", Color(0xFFE4F5EC), Color(0xFF0F2C21), Color(0xFF2F9E73), Color(0xFF5FD1A0), Color(0xFF3FB98A)),
    UNSURE("?", Color(0xFFFFF2CC), Color(0xFF2E2610), Color(0xFFA77A14), Color(0xFFE9B949), Color(0xFFE9B949)),
    OFF("–", Color(0xFFECEEED), Color(0xFF1A2421), Color(0xFF8A9792), Color(0xFF8A9792), Color(0xFFC4CCC8)),
    ;
    val bg: Color get() = dayNight(bgDay, bgNight)
    val fg: Color get() = dayNight(fgDay, fgNight)
}

/** One check-in of today: its time, what it heard ("" for no answer), its mark, and its minute of the day. */
data class TodayItem(val key: String, val time: String, val said: String, val mark: TodayMark, val minute: Int = 0)

/** One block of today, shown like a chat: its subject, colour, hours and its check-ins in order. */
data class TodayBlock(val id: String, val name: String, val color: Color, val time: String, val items: List<TodayItem>) {
    val done get() = items.count { it.mark == TodayMark.OK }
}

/** The next planned block, shown as a chat that is still typing. */
data class TodayNext(val name: String, val color: Color, val time: String)

/** The marks the student set on Check today, kept on the phone. */
object TodayMarkStore {
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("check_today", Context.MODE_PRIVATE)
    fun get(ctx: Context, key: String): TodayMark? = prefs(ctx).getString(key, null)?.let { n -> TodayMark.entries.firstOrNull { it.name == n } }
    fun set(ctx: Context, key: String, m: TodayMark) = prefs(ctx).edit().putString(key, m.name).apply()
}

/** The heard words: Roboto Flex cut at slant -8, width 104, optical size 14, weight 340. */
private val SaidFont = FontFamily(Font(R.font.roboto_flex_slant, FontWeight.Normal))

private val hm = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)
private val dayFmt = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)
private fun minuteText(m: Int) = LocalTime.of((m / 60) % 24, m % 60).format(hm).lowercase(Locale.ENGLISH)

/**
 * Check today (round 8, design 2 "Each block is a chat"): today's blocks as a list of chats. A ring shows how
 * much of each block counted, the last words you said are the preview and a dot per check-in runs beside them.
 * Tap a block to open its thread. Above both sits the day's banner: one ring for the day and its half hours,
 * coloured by how each went.
 */
@Composable
fun CheckTodayScreen() {
    val ctx = LocalContext.current
    val goTo = LocalGoTo.current
    val zone = ZoneId.systemDefault()
    val today = remember { LocalDate.now(zone) }
    val dao = remember { BambooDb.get(ctx).dao() }
    val sessions by remember { dao.sessionsSince(today.toString()) }.collectAsState(emptyList())
    val blockRows by remember { dao.blocksOn(today.toString()) }.collectAsState(emptyList())
    val tags by remember { dao.tagsFlow() }.collectAsState(emptyList())
    val plan by remember { dao.planFlow() }.collectAsState(emptyList())
    val set = remember { mutableStateMapOf<String, TodayMark>() }
    val nowMinute = remember { LocalTime.now(zone).let { it.hour * 60 + it.minute } }
    val blocks = remember(sessions, blockRows, tags, set.toMap()) {
        val start = today.atStartOfDay(zone).toInstant().toEpochMilli()
        val colors = tags.associate { it.name to tagColor(it.color) }
        fun minuteOf(ms: Long) = Instant.ofEpochMilli(ms).atZone(zone).toLocalTime().let { it.hour * 60 + it.minute }
        val heard = sessions.filter { it.completedAtUtc >= start }.map { s ->
            val key = "${s.blockId}#${s.sessionIndex}"
            val said = s.heardText.orEmpty()
            val auto = when {
                said.isBlank() -> TodayMark.OFF
                s.subjectTag != null -> TodayMark.OK
                else -> TodayMark.UNSURE
            }
            Triple(s.blockId, s.completedAtUtc, TodayItem(key, Instant.ofEpochMilli(s.completedAtUtc).atZone(zone).format(hm).lowercase(Locale.ENGLISH), said, set[key] ?: TodayMarkStore.get(ctx, key) ?: auto, minuteOf(s.completedAtUtc)))
        }
        val heardKeys = heard.map { it.third.key }.toSet()
        val missed = Attendance.all(ctx).filter { it.answer != "yes" && it.toMs >= start && it.key !in heardKeys }.map { m ->
            Triple(m.blockId, m.toMs, TodayItem(m.key, Instant.ofEpochMilli(m.toMs).atZone(zone).format(hm).lowercase(Locale.ENGLISH), "", set[m.key] ?: TodayMarkStore.get(ctx, m.key) ?: TodayMark.OFF, minuteOf(m.fromMs)))
        }
        val rows = blockRows.associateBy { it.clientEventId }
        val subjectOf = sessions.groupBy { it.blockId }.mapValues { (_, ss) -> ss.mapNotNull { it.subjectTag }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key }
        (heard + missed).groupBy { it.first }.map { (id, list) ->
            val b = rows[id]
            val name = subjectOf[id] ?: b?.title ?: "Focus"
            val sorted = list.sortedBy { it.second }
            val from = b?.startedAtUtc ?: sorted.first().second
            val to = b?.endedAtUtc
            TodayBlock(
                id = id, name = name, color = colors[name] ?: Bamboo.Emerald,
                time = Instant.ofEpochMilli(from).atZone(zone).format(hm).lowercase(Locale.ENGLISH) + " – " + (to?.let { Instant.ofEpochMilli(it).atZone(zone).format(hm).lowercase(Locale.ENGLISH) } ?: ""),
                items = sorted.map { it.third },
            ) to from
        }.sortedBy { it.second }.map { it.first }
    }
    val next = remember(plan, tags) {
        val colors = tags.associate { it.name to tagColor(it.color) }
        plan.firstOrNull { it.blockType == "FOCUS" && !it.nap && it.startMinute > nowMinute }?.let { p ->
            val name = p.subject ?: "Focus"
            TodayNext(name, colors[name] ?: Bamboo.Emerald, minuteText(p.startMinute))
        }
    }
    CheckTodayContent(
        day = today.format(dayFmt),
        blocks = blocks,
        next = next,
        nowMinute = nowMinute,
        onMark = { key, m -> TodayMarkStore.set(ctx, key, m); set[key] = m },
        menu = { MenuButton(tint = Bamboo.Ink) },
        onSkies = { goTo(Tab.SKIES) },
    )
}

@Composable
private fun CheckTodayContent(
    day: String,
    blocks: List<TodayBlock>,
    next: TodayNext?,
    nowMinute: Int,
    onMark: (String, TodayMark) -> Unit,
    menu: @Composable () -> Unit,
    onSkies: () -> Unit = {},
    startOpen: String? = null,
) {
    var open by rememberSaveable { mutableStateOf(startOpen) }
    val opened = blocks.firstOrNull { it.id == open }
    if (opened != null) BackHandler { open = null }
    Column(Modifier.fillMaxSize().background(C.Bg).statusBarsPadding().navigationBarsPadding().testTag("check-today")) {
        Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            menu()
            Spacer(Modifier.width(4.dp))
            Text("Check today", style = MaterialTheme.typography.titleLarge, color = C.Ink, modifier = Modifier.weight(1f))
            // The week of skies.
            Box(Modifier.size(48.dp).clip(CircleShape).clickable(onClick = onSkies).testTag("today-skies"), contentAlignment = Alignment.Center) {
                Text("✦", fontSize = 18.sp, color = dayNight(Color(0xFF2B4F9E), Color(0xFF8FA8E8)))
            }
        }
        Text(day, fontSize = 12.sp, color = C.Soft, modifier = Modifier.padding(start = 18.dp, bottom = 6.dp))
        TodayBanner(blocks, nowMinute, highlight = opened?.items?.map { it.minute }.orEmpty(), modifier = Modifier.padding(horizontal = 12.dp))
        AnimatedContent(
            targetState = opened?.id,
            transitionSpec = {
                if (targetState != null) (slideInHorizontally(tween(260)) { it / 3 } + fadeIn(tween(220))) togetherWith fadeOut(tween(140))
                else (slideInHorizontally(tween(260)) { -it / 3 } + fadeIn(tween(220))) togetherWith fadeOut(tween(140))
            },
            label = "thread",
            modifier = Modifier.weight(1f),
        ) { id ->
            val b = blocks.firstOrNull { it.id == id }
            if (b == null) {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 6.dp, bottom = 24.dp)) {
                    if (blocks.isEmpty()) EmptyToday(next)
                    blocks.forEach { BlockChatRow(it) { open = it.id } }
                    if (next != null && blocks.isNotEmpty()) NextChatRow(next)
                }
            } else BlockThread(b, onBack = { open = null }, onMark = onMark)
        }
    }
}

/** The day at a glance: one ring for how much counted, and every half hour from 7 am to 11 pm, coloured by how it went. */
@Composable
private fun TodayBanner(blocks: List<TodayBlock>, nowMinute: Int, highlight: List<Int> = emptyList(), modifier: Modifier = Modifier) {
    val all = blocks.flatMap { it.items }
    val pct = if (all.isEmpty()) 0f else all.count { it.mark == TodayMark.OK } / all.size.toFloat()
    val byCell = all.groupBy { it.minute / 30 }.mapValues { (_, v) -> v.last().mark }
    val hiCells = highlight.map { it / 30 }.toSet()
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(C.Card).padding(horizontal = 12.dp, vertical = 10.dp).testTag("today-banner"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PctRing(pct, Bamboo.Emerald, 40.dp, 4.5.dp) { Text("${(pct * 100).toInt()}", fontSize = 11.sp, fontWeight = FontWeight.Medium, color = C.Ink) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Canvas(Modifier.fillMaxWidth().height(20.dp)) {
                val first = 14; val n = 32; val gap = 1.5.dp.toPx(); val w = (size.width - gap * (n - 1)) / n
                for (i in 0 until n) {
                    val cell = first + i
                    val mark = byCell[cell]
                    val future = cell * 30 > nowMinute
                    val c = mark?.dot ?: if (future) C.Future else C.Track.copy(alpha = 0.6f)
                    val x = i * (w + gap)
                    drawRoundRect(c, Offset(x, 2.dp.toPx()), Size(w, size.height - 4.dp.toPx()), CornerRadius(2.5.dp.toPx()))
                    if (cell in hiCells) drawRoundRect(C.Ink, Offset(x - 1f, 1f), Size(w + 2f, size.height - 2f), CornerRadius(3.dp.toPx()), style = Stroke(1.2.dp.toPx()))
                    if (nowMinute / 30 == cell) drawRoundRect(C.Now, Offset(x - 2f, 0f), Size(w + 4f, size.height), CornerRadius(3.dp.toPx()), style = Stroke(1.4.dp.toPx()))
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                listOf("7", "11", "3", "7", "11").forEach { Text(it, fontSize = 9.sp, color = C.None) }
            }
        }
    }
}

/** A ring that fills with [progress], with something small in the middle. */
@Composable
private fun PctRing(progress: Float, color: Color, size: Dp, stroke: Dp, content: @Composable () -> Unit) {
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val s = stroke.toPx(); val inset = s / 2
            drawArc(C.Track, 0f, 360f, false, Offset(inset, inset), Size(this.size.width - s, this.size.height - s), style = Stroke(s))
            if (progress > 0f) drawArc(color, -90f, 360f * progress.coerceIn(0f, 1f), false, Offset(inset, inset), Size(this.size.width - s, this.size.height - s), style = Stroke(s, cap = StrokeCap.Round))
        }
        content()
    }
}

@Composable
private fun MarkDot(mark: TodayMark, size: Dp = 6.dp) {
    Box(Modifier.size(size).clip(CircleShape).background(mark.dot))
}

/** One block in the list, like a chat: its ring and initial, the name, the last time, the last words and a dot per check-in. */
@Composable
private fun BlockChatRow(b: TodayBlock, onClick: () -> Unit) {
    val lastSaid = b.items.lastOrNull { it.said.isNotBlank() }?.said
    Row(
        Modifier.padding(horizontal = 12.dp, vertical = 4.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(C.Card)
            .clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 10.dp).testTag("today-block"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PctRing(if (b.items.isEmpty()) 0f else b.done / b.items.size.toFloat(), b.color, 44.dp, 4.dp) {
            Text(b.name.take(1).uppercase(), fontSize = 15.sp, fontWeight = FontWeight.Medium, color = b.color)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(b.name, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = C.Ink, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(b.items.lastOrNull()?.time.orEmpty(), fontSize = 11.sp, color = C.None)
            }
            Row(Modifier.padding(top = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    lastSaid ?: "···", fontSize = 13.sp, fontFamily = if (lastSaid != null) SaidFont else null, color = if (lastSaid != null) C.Soft else C.None,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) { b.items.forEach { MarkDot(it.mark) } }
            }
        }
    }
}

/** The next planned block: an empty ring and three dots, like a chat that is typing. */
@Composable
private fun NextChatRow(n: TodayNext) {
    Row(
        Modifier.padding(horizontal = 12.dp, vertical = 4.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(C.Card.copy(alpha = 0.6f))
            .padding(horizontal = 12.dp, vertical = 10.dp).testTag("today-next"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PctRing(0f, n.color, 44.dp, 4.dp) { Text(n.name.take(1).uppercase(), fontSize = 15.sp, color = n.color.copy(alpha = 0.6f)) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(n.name, fontSize = 15.sp, color = C.Soft)
            TypingDots(C.None, Modifier.padding(top = 6.dp))
        }
        Text(n.time, fontSize = 11.sp, color = C.None)
    }
}

@Composable
private fun TypingDots(color: Color, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        listOf(0.35f, 0.6f, 0.85f).forEach { a -> Box(Modifier.size(5.dp).clip(CircleShape).background(color.copy(alpha = a))) }
    }
}

/** Nothing yet today: the next block's time over a typing bubble, never a blank page. */
@Composable
private fun EmptyToday(next: TodayNext?) {
    Column(Modifier.fillMaxWidth().padding(top = 56.dp).testTag("today-empty"), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(next?.time ?: "–", fontSize = 12.sp, color = C.None)
        Spacer(Modifier.height(10.dp))
        Box(Modifier.clip(RoundedCornerShape(16.dp, 16.dp, 4.dp, 16.dp)).background(TodayMark.OK.bg).padding(horizontal = 16.dp, vertical = 12.dp)) {
            TypingDots(next?.color ?: Bamboo.Emerald)
        }
    }
}

/** One block opened: its name and hours, then each check-in as a chat bubble with its mark on the corner. */
@Composable
private fun BlockThread(b: TodayBlock, onBack: () -> Unit, onMark: (String, TodayMark) -> Unit) {
    Column(Modifier.fillMaxSize().padding(top = 8.dp).testTag("today-thread")) {
        Row(
            Modifier.padding(horizontal = 12.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(C.Card).padding(end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(44.dp).clip(CircleShape).clickable(onClick = onBack).testTag("today-back"), contentAlignment = Alignment.Center) {
                Text("‹", fontSize = 24.sp, color = C.Ink)
            }
            Box(Modifier.size(10.dp).clip(CircleShape).background(b.color))
            Spacer(Modifier.width(8.dp))
            Text(b.name, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = C.Ink, modifier = Modifier.weight(1f))
            Text(b.time, fontSize = 12.sp, color = C.Soft)
            Spacer(Modifier.width(8.dp))
            Text("${b.done}/${b.items.size}", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = b.color)
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 10.dp, bottom = 24.dp)) {
            b.items.forEach { SaidBubble(it, onMark) }
        }
    }
}

/** Your answer as a chat bubble: the words, the time inside, how it went as a reaction on the corner (tap it to change). */
@Composable
private fun SaidBubble(item: TodayItem, onMark: (String, TodayMark) -> Unit) {
    val empty = item.said.isBlank()
    val bg by animateColorAsState(if (empty) Color.Transparent else item.mark.bg, tween(300), label = "bubble")
    Box(Modifier.fillMaxWidth().padding(start = 56.dp, end = 14.dp, top = 6.dp, bottom = 8.dp), contentAlignment = Alignment.CenterEnd) {
        Box {
            Row(
                Modifier.widthIn(max = 280.dp).clip(RoundedCornerShape(16.dp, 16.dp, 4.dp, 16.dp)).background(bg)
                    .then(if (empty) Modifier.drawBehind {
                        drawRoundRect(C.None, cornerRadius = CornerRadius(16.dp.toPx()), style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 5f))))
                    } else Modifier)
                    .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 7.dp).testTag("today-row"),
                verticalAlignment = Alignment.Bottom,
            ) {
                if (empty) Text("···", fontSize = 14.sp, color = C.None)
                // Round 4: Roboto Flex, a little wider and slanted: the app's own letters, with a voice of their own.
                else Text(item.said, fontSize = 15.sp, fontFamily = SaidFont, lineHeight = 20.sp, color = C.Said, modifier = Modifier.weight(1f, fill = false))
                Spacer(Modifier.width(8.dp))
                Text(item.time, fontSize = 10.sp, color = C.Soft)
            }
            val dot by animateColorAsState(item.mark.dot, tween(300), label = "mark")
            Box(
                Modifier.align(Alignment.BottomEnd).offset(x = 8.dp, y = 10.dp).size(22.dp).clip(CircleShape).background(C.Bg).padding(2.dp).clip(CircleShape).background(dot)
                    .clickable { onMark(item.key, TodayMark.entries[(item.mark.ordinal + 1) % TodayMark.entries.size]) }.testTag("today-mark"),
                contentAlignment = Alignment.Center,
            ) {
                AnimatedContent(item.mark, transitionSpec = { (fadeIn(tween(200)) + scaleIn(initialScale = 0.6f)) togetherWith fadeOut(tween(120)) }, label = "icon") { m ->
                    Text(m.icon, fontSize = 10.sp, fontWeight = FontWeight.Medium, color = Color.White, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

private val SampleBlocks = listOf(
    TodayBlock("p", "Polity", Color(0xFF5B8FB9), "9:00 – 10:30", listOf(
        TodayItem("p0", "9:30", "Reading polity, the fundamental rights.", TodayMark.OK, 570),
        TodayItem("p1", "10:00", "Notes on article 21.", TodayMark.OK, 600),
        TodayItem("p2", "10:30", "", TodayMark.OFF, 630),
    )),
    TodayBlock("m", "Maths", Color(0xFFE29578), "10:30 – 12:00", listOf(
        TodayItem("m0", "11:00", "Permutations, a bit stuck.", TodayMark.UNSURE, 660),
        TodayItem("m1", "11:30", "Solved the hard one!", TodayMark.OK, 690),
    )),
    TodayBlock("h", "History", Color(0xFF8E7DBE), "2:00 – 3:30", listOf(
        TodayItem("h0", "2:30", "The mughals, akbar.", TodayMark.OK, 870),
        TodayItem("h1", "3:00", "Revising the dates.", TodayMark.OK, 900),
    )),
)

@Preview(widthDp = 380, heightDp = 680)
@Composable
private fun CheckTodayContentPreview() {
    CheckTodayContent("Tue 22 Dec", SampleBlocks, TodayNext("DSA", Color(0xFF4EA87A), "6:00"), nowMinute = 940, onMark = { _, _ -> }, menu = {})
}

@Preview(widthDp = 380, heightDp = 680)
@Composable
private fun CheckTodayThreadPreview() {
    CheckTodayContent("Tue 22 Dec", SampleBlocks, null, nowMinute = 940, onMark = { _, _ -> }, menu = {}, startOpen = "p")
}

@Preview(widthDp = 380, heightDp = 400)
@Composable
private fun CheckTodayEmptyPreview() {
    CheckTodayContent("Tue 22 Dec", emptyList(), TodayNext("Polity", Color(0xFF5B8FB9), "9:00"), nowMinute = 480, onMark = { _, _ -> }, menu = {})
}

@Preview
@Composable
private fun TodayBannerPreview() {
    Box(Modifier.background(C.Bg).padding(12.dp)) { TodayBanner(SampleBlocks, nowMinute = 940) }
}

@Preview
@Composable
private fun BlockChatRowPreview() {
    Box(Modifier.background(C.Bg).padding(vertical = 8.dp)) { BlockChatRow(SampleBlocks[1]) {} }
}

@Preview
@Composable
private fun NextChatRowPreview() {
    Box(Modifier.background(C.Bg).padding(vertical = 8.dp)) { NextChatRow(TodayNext("DSA", Color(0xFF4EA87A), "6:00")) }
}

@Preview
@Composable
private fun EmptyTodayPreview() {
    Box(Modifier.background(C.Bg).padding(vertical = 8.dp)) { EmptyToday(TodayNext("Polity", Color(0xFF5B8FB9), "9:00")) }
}

@Preview
@Composable
private fun SaidBubblePreview() {
    Column(Modifier.background(C.Bg).padding(vertical = 8.dp)) {
        SaidBubble(TodayItem("a", "2:30", "History notes on the Mauryan empire.", TodayMark.OK)) { _, _ -> }
        SaidBubble(TodayItem("b", "3:00", "", TodayMark.OFF)) { _, _ -> }
    }
}

@Preview
@Composable
private fun PctRingPreview() {
    Box(Modifier.background(C.Card).padding(8.dp)) { PctRing(0.66f, Bamboo.Emerald, 44.dp, 4.dp) { Text("P", color = Bamboo.Emerald) } }
}
