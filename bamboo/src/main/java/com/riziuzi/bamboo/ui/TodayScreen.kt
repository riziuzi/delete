package com.riziuzi.bamboo.ui

import androidx.compose.ui.graphics.compositeOver
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.riziuzi.bamboo.R
import com.riziuzi.bamboo.core.BlockType
import com.riziuzi.bamboo.core.Rules
import com.riziuzi.bamboo.data.BambooDb
import com.riziuzi.bamboo.data.BlockRow
import com.riziuzi.bamboo.data.PlanItem
import com.riziuzi.bamboo.data.SessionRow
import com.riziuzi.bamboo.desk.DeskPhotos
import com.riziuzi.bamboo.focus.Attendance
import com.riziuzi.bamboo.focus.Evening
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

// ------------------------------------------------------------------ what the day is made of

/** How a half hour went: heard with a subject, heard without one, said nothing, unanswered, settled at night. */
enum class HalfKind { HEARD, UNSURE, OFF, GAP, NIGHT_YES, NIGHT_NO }

/** One half hour of a block: [at] is its check-in's minute of the day (its end). A gap carries its desk photo. */
data class DayHalf(
    val key: String, val at: Int, val said: String, val kind: HalfKind,
    val photo: DeskPhotos.Photo? = null,
)

/** One block of the day, from [from] to [to] (minutes after midnight). [planned] is still to come; [grey] came and went undone. */
data class DayBlock(
    val id: String, val name: String, val color: Color, val from: Int, val to: Int, val halves: List<DayHalf>,
    val planned: Boolean = false, val grey: Boolean = false,
)

/** One half hour waiting to be settled ✓ or ✕: its block, its half hour, its photo and the coins a ✓ gives. */
data class DayGap(
    val key: String, val name: String, val color: Color, val day: LocalDate, val from: Int, val to: Int,
    val photo: DeskPhotos.Photo?, val coins: Int,
    /** The evening question about it; null: only its time is shown, as before. [part]: "Part of it" is an answer too. */
    val question: String? = null, val part: Boolean = false,
) {
    /** Whether the desk photo saw someone: true, false, or null with no photo. */
    val seen: Boolean? get() = when (photo?.result) { null, "dark" -> null; else -> photo.result != "no" }
}

/** Today as the screen shows it: its blocks on the hours, where now is, and the half hours to settle (oldest first). */
data class TodayDay(val date: LocalDate, val now: Int, val blocks: List<DayBlock>, val gaps: List<DayGap>)

/** The words a ✓ given at night leaves on its session. */
private const val NIGHT_YES_WORDS = "✓ at night"

/**
 * Puts the day together from what the phone keeps: today's focus blocks and their check-ins, the half hours that went
 * unanswered (and how each was settled), the desk photos, and the plan's blocks still to come (or come and gone).
 */
internal fun buildToday(
    date: LocalDate, zone: ZoneId, nowMs: Long,
    blocks: List<BlockRow>, sessions: List<SessionRow>, misses: List<Attendance.Miss>, photos: List<DeskPhotos.Photo>,
    plan: List<PlanItem>, colors: Map<String, Color>,
): TodayDay {
    val start = date.atStartOfDay(zone).toInstant().toEpochMilli()
    val end = start + 86_400_000L
    fun minuteOf(ms: Long) = ((ms - start) / 60_000L).toInt()
    val now = minuteOf(nowMs).coerceIn(0, 24 * 60)
    val focus = blocks.filter { it.blockType == BlockType.FOCUS.name }
    val byBlock = sessions.filter { it.completedAtUtc in start until end }.groupBy { it.blockId }
    val missBy = misses.groupBy { it.blockId }
    fun photoFor(m: Attendance.Miss) = DeskPhotos.beside(photos, m.blockId, m.index, m.fromMs, m.toMs)
    fun nameOf(b: BlockRow?, ss: List<SessionRow>, fallback: String? = null) =
        ss.mapNotNull { it.subjectTag }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key
            ?: b?.title?.takeIf { it.isNotBlank() } ?: b?.subject?.takeIf { it.isNotBlank() } ?: fallback ?: "Focus"
    val done = focus.map { b ->
        val ss = byBlock[b.clientEventId].orEmpty()
        val heard = ss.map { s ->
            val said = s.heardText.orEmpty()
            val kind = when {
                said == NIGHT_YES_WORDS -> HalfKind.NIGHT_YES
                said.isBlank() -> HalfKind.OFF
                s.subjectTag != null -> HalfKind.HEARD
                else -> HalfKind.UNSURE
            }
            // Answered in the evening: it stands where the time was, not where the answer was given.
            val key = "${s.blockId}#${s.sessionIndex}"
            val at = if (kind == HalfKind.NIGHT_YES) missBy[b.clientEventId]?.firstOrNull { it.key == key }?.toMs ?: b.endedAtUtc ?: s.completedAtUtc else s.completedAtUtc
            DayHalf(key, minuteOf(at), if (kind == HalfKind.NIGHT_YES) "" else said, kind)
        }
        val keys = heard.map { it.key }.toSet()
        val gaps = missBy[b.clientEventId].orEmpty().filter { it.key !in keys && it.answer != "yes" }.map { m ->
            DayHalf(m.key, minuteOf(m.toMs), "", if (m.answer == "no") HalfKind.NIGHT_NO else HalfKind.GAP, photoFor(m))
        }
        val from = minuteOf(b.startedAtUtc).coerceAtLeast(0)
        val to = (b.endedAtUtc?.let { minuteOf(it) } ?: now).coerceAtLeast(from + 10)
        DayBlock(b.clientEventId, nameOf(b, ss), colors[nameOf(b, ss)] ?: Bamboo.Emerald, from, to, (heard + gaps).sortedBy { it.at })
    }
    // The plan's blocks with no run today: still to come (dashed), or come and gone undone (grey).
    val ran = focus.mapNotNull { (it.planRef ?: it.queueId)?.substringBefore("@") }.toSet()
    val planned = plan.filter { it.blockType == BlockType.FOCUS.name && !it.nap && it.id !in ran }.map { p ->
        val name = p.subject ?: "Focus"
        DayBlock(p.id, name, colors[name] ?: Bamboo.Emerald, p.startMinute, p.startMinute + p.minutes, emptyList(), planned = p.startMinute + p.minutes > now, grey = p.startMinute + p.minutes <= now)
    }.filter { pb -> done.none { d -> d.from < pb.to && d.to > pb.from } }
    val rows = focus.associateBy { it.clientEventId }
    val gaps = misses.filter { it.answer == null }.sortedBy { it.fromMs }.map { m ->
        val b = rows[m.blockId]
        val gapDay = Instant.ofEpochMilli(m.fromMs).atZone(zone).toLocalDate()
        val dayStart = gapDay.atStartOfDay(zone).toInstant().toEpochMilli()
        val name = nameOf(b, byBlock[m.blockId].orEmpty(), m.name.ifBlank { null })
        DayGap(
            m.key, name, colors[name] ?: Bamboo.Emerald, gapDay,
            ((m.fromMs - dayStart) / 60_000L).toInt(), ((m.toMs - dayStart) / 60_000L).toInt(),
            photoFor(m),
            Attendance.halfCoins(((m.toMs - m.fromMs) / 60_000L).toInt().coerceAtLeast(1)),
            question = if (Evening.on) Evening.question(m, name, zone) else null, part = Evening.on && Evening.part(m.kind),
        )
    }
    return TodayDay(date, now, (done + planned).sortedBy { it.from }, gaps)
}

/**
 * Where the lines of a block stand, in minutes of its height: the height of one line, and the top of each. [wish] is where
 * each would like to begin. No line lies on another; when a short block holds several, they share its height.
 */
internal fun halfRows(wish: List<Int>, tall: Float): Pair<Float, List<Float>> {
    if (wish.isEmpty()) return 30f to emptyList()
    val high = minOf(30f, tall / wish.size)
    val tops = FloatArray(wish.size)
    wish.forEachIndexed { i, w -> tops[i] = maxOf(w.toFloat(), if (i == 0) 0f else tops[i - 1] + high) }
    for (i in wish.indices.reversed()) tops[i] = minOf(tops[i], if (i == wish.lastIndex) tall - high else tops[i + 1] - high).coerceAtLeast(0f)
    return high to tops.toList()
}

// ------------------------------------------------------------------ the screen

private object TD {
    val Line get() = dayNight(Color(0xFFE3E8E5), Color(0xFF1B2622))
    val Faint get() = dayNight(Color(0xFF9AA6A1), Color(0xFF5F6F69))
    val Green get() = dayNight(Color(0xFF34B082), Color(0xFF5FD1A0))
    val GreenPale get() = dayNight(Color(0xFFE4F5EC), Color(0xFF0F2C21))
    val Amber get() = dayNight(Color(0xFFE2A43A), Color(0xFFE9C25E))
    val Red get() = dayNight(Color(0xFFE0675C), Color(0xFFFF7468))
    val RedPale get() = dayNight(Color(0xFFFDECEB), Color(0xFF2A1513))
    val Grey get() = dayNight(Color(0xFFB9C2BE), Color(0xFF3A4743))
}

/** The heard words, in the app's slanted Roboto Flex (as Check today wrote them). */
private val SaidFont = FontFamily(Font(R.font.roboto_flex_slant, FontWeight.Normal))
private val HOUR = 44.dp
private val dayFmt = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)

private fun clock(m: Int): String {
    val h = (m / 60) % 24
    return "${if (h % 12 == 0) 12 else h % 12}:${(m % 60).toString().padStart(2, '0')}"
}

private fun hourLabel(h: Int): String = (if (h % 12 == 0) 12 else h % 12).toString() + when (h) { 12 -> " pm"; 0, 24 -> " am"; else -> "" }

/**
 * Round 15 (your close, Today 2 "the calendar day, settled in a sheet"): Check today and Night check are one screen.
 * The day as a calendar: each block is a soft column in its colour on the hours, its half hours inside it (a ✓ and
 * your words, ? when no subject was heard, – when nothing was said); one that went unanswered is striped red with its
 * desk photo. The plan's blocks still to come wait dashed; one whose time passed undone is grey. Now is a red line.
 * The sheet at the bottom holds the first half hour to settle: its photo big, its time, and two plain answers. Settle
 * it and the next slides in; tap a striped one on the day to settle that one. Opened from ☰, the night note, or
 * Habit Analytics.
 */
@Composable
fun TodayScreen() {
    val ctx = LocalContext.current
    val goTo = LocalGoTo.current
    val scope = rememberCoroutineScope()
    val zone = remember { ZoneId.systemDefault() }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        if (Motion.calm) return@LaunchedEffect
        while (true) { delay(60_000L); nowMs = System.currentTimeMillis() }
    }
    val date = remember(nowMs / 3_600_000L) { Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate() }
    val dao = remember { BambooDb.get(ctx).dao() }
    val sessions by remember(date) { dao.sessionsSince(date.minusDays(7).toString()) }.collectAsState(emptyList())
    val blocks by remember(date) { dao.blocksOn(date.toString()) }.collectAsState(emptyList())
    val tags by remember { dao.tagsFlow() }.collectAsState(emptyList())
    val plan by remember { dao.planFlow() }.collectAsState(emptyList())
    var version by remember { mutableIntStateOf(0) }
    val misses = produceState(emptyList<Attendance.Miss>(), version, sessions) { value = withContext(Dispatchers.IO) { Attendance.all(ctx) } }.value
    val photoTurn by DeskPhotos.changed.collectAsState()
    val photos = produceState(emptyList<DeskPhotos.Photo>(), version, photoTurn) { value = withContext(Dispatchers.IO) { DeskPhotos.all(ctx) } }.value
    val day = remember(date, nowMs / 60_000L, blocks, sessions, misses, photos, plan, tags) {
        buildToday(date, zone, nowMs, blocks, sessions, misses.filter { it.toMs > nowMs - 7 * 86_400_000L }, photos, plan, tags.associate { it.name to tagColor(it.color) })
    }
    TodayContent(
        day,
        onAnswer = { key, yes ->
            scope.launch {
                withContext(Dispatchers.IO) { Attendance.answer(ctx, key, yes) }
                version++
            }
        },
        onPart = { key ->
            scope.launch {
                withContext(Dispatchers.IO) { Attendance.answer(ctx, key, yes = true, part = true) }
                version++
            }
        },
        menu = { MenuButton(tint = Bamboo.Ink) },
        onSkies = { goTo(Tab.SKIES) },
        onPlan = { goTo(Tab.SCHEDULE) },
    )
}

/** The screen itself. [settled] holds answers given here until the day catches up, so the sheet moves on at once. */
@Composable
internal fun TodayContent(
    day: TodayDay,
    onAnswer: (key: String, yes: Boolean) -> Unit,
    menu: @Composable () -> Unit,
    onSkies: () -> Unit = {},
    onPlan: () -> Unit = {},
    startViewer: Boolean = false,
    onPart: (key: String) -> Unit = {},
) {
    val settled = remember { mutableStateListOf<String>() }
    val gaps = day.gaps.filter { it.key !in settled }
    val gapsAtStart = settled.size
    var picked by remember { mutableStateOf<String?>(null) }
    val current = gaps.firstOrNull { it.key == picked } ?: gaps.firstOrNull()
    var lastYes by remember { mutableStateOf(true) }
    var viewer by remember { mutableStateOf(if (startViewer) current?.photo else null) }
    val scroll = rememberScrollState()
    val density = LocalDensity.current
    val fromH = (listOfNotNull(day.blocks.minOfOrNull { it.from / 60 }, day.now / 60 - 1).min()).coerceIn(0, 9)
    val toH = (listOfNotNull(day.blocks.maxOfOrNull { (it.to + 59) / 60 }, day.now / 60 + 2).max()).coerceIn(21, 24)
    // Open on the part of the day that matters: an hour before now (or before the half hour to settle, today).
    LaunchedEffect(Unit) {
        val focusAt = current?.takeIf { it.day == day.date }?.from ?: day.now
        val y = with(density) { (HOUR * ((focusAt - 60 - fromH * 60) / 60f)).toPx() }.toInt()
        scroll.scrollTo(y.coerceAtLeast(0))
    }
    Box(Modifier.fillMaxSize().backdrop().testTag("today")) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            TodayTop(day.date, gaps.size, menu, onSkies)
            Box(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll)) {
                Box(Modifier.fillMaxWidth().height(HOUR * (toH - fromH) + 24.dp + if (current != null) 250.dp else 40.dp).padding(start = 8.dp, end = 16.dp, top = 12.dp)) {
                    for (h in fromH..toH) {
                        Row(Modifier.offset(y = HOUR * (h - fromH)), verticalAlignment = Alignment.Top) {
                            Text(
                                hourLabel(h), fontSize = 10.5.sp, color = TD.Faint, textAlign = TextAlign.End,
                                modifier = Modifier.width(40.dp).offset(y = (-7).dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Box(Modifier.weight(1f).height(1.dp).background(TD.Line))
                        }
                    }
                    day.blocks.forEach { b ->
                        CalBlock(b, fromH, day.now, gaps.map { it.key }.toSet(), current?.key) { key -> picked = key }
                    }
                    if (day.blocks.none { !it.planned && !it.grey } && day.blocks.none { it.planned }) EmptyDay(fromH, day.now, onPlan)
                    // Now: a red dot and line.
                    Row(Modifier.offset(y = HOUR * ((day.now - fromH * 60) / 60f) - 5.dp), verticalAlignment = Alignment.CenterVertically) {
                        Spacer(Modifier.width(42.dp))
                        Box(Modifier.size(10.dp).clip(CircleShape).background(TD.Red))
                        Box(Modifier.weight(1f).height(2.dp).background(TD.Red))
                    }
                }
            }
        }
        // Nothing waits: Pan rests in the corner instead of an empty foot of the page.
        AnimatedVisibility(current == null, Modifier.align(Alignment.BottomStart).navigationBarsPadding().padding(bottom = 14.dp), enter = fadeIn(tween(500)), exit = fadeOut(tween(200))) {
            FriendSays(Pal.PAN_TEA, if (gapsAtStart > 0) "All settled. Thank you." else "Nothing to settle.")
        }
        // The sheet: the half hour to settle now. ✓ sends it right, ✕ left, and the next comes in.
        AnimatedVisibility(
            current != null, Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically(tween(320)) { it } + fadeIn(tween(200)),
            exit = slideOutVertically(tween(320)) { it } + fadeOut(tween(260)),
        ) {
            var shown by remember { mutableStateOf(current) }
            if (current != null) shown = current
            val g = shown ?: return@AnimatedVisibility
            SettleSheet(
                g, index = (gaps.indexOfFirst { it.key == g.key }).coerceAtLeast(0), count = gaps.size.coerceAtLeast(1), today = day.date,
                goingRight = lastYes,
                onPhoto = { viewer = g.photo },
                onPart = {
                    lastYes = true
                    settled += g.key
                    if (picked == g.key) picked = null
                    onPart(g.key)
                },
            ) { yes ->
                lastYes = yes
                settled += g.key
                if (picked == g.key) picked = null
                onAnswer(g.key, yes)
            }
        }
        val v = viewer
        AnimatedVisibility(v != null, enter = fadeIn(tween(220)), exit = fadeOut(tween(180))) {
            if (v != null) PhotoViewer(listOf(v), 0, ZoneId.systemDefault(), onClose = { viewer = null })
        }
        if (viewer != null) BackHandler { viewer = null }
    }
}

/** ☰, "Today" and the date, the week of skies, and a red ring with how many half hours wait to be settled. */
@Composable
private fun TodayTop(date: LocalDate, gaps: Int, menu: @Composable () -> Unit, onSkies: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(64.dp).padding(start = 4.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        menu()
        Spacer(Modifier.width(4.dp))
        Column(Modifier.weight(1f)) {
            Text("Today", fontSize = 22.sp, fontWeight = FontWeight.Medium, color = Bamboo.Ink)
            Text(date.format(dayFmt), fontSize = 12.5.sp, color = Bamboo.InkSoft)
        }
        Box(Modifier.size(44.dp).clip(CircleShape).clickable(onClick = onSkies).testTag("today-skies"), contentAlignment = Alignment.Center) {
            Text("✦", fontSize = 17.sp, color = dayNight(Color(0xFF2B4F9E), Color(0xFF8FA8E8)))
        }
        if (gaps > 0) Box(
            Modifier.padding(start = 4.dp).size(30.dp).border(2.dp, TD.Red, CircleShape).testTag("today-gaps"),
            contentAlignment = Alignment.Center,
        ) { Text("$gaps", fontSize = 13.sp, color = TD.Red, fontWeight = FontWeight.Medium) }
    }
}

/** A block on the hours: a soft column in its colour, a strip down its side, its half hours inside it. */
@Composable
private fun CalBlock(b: DayBlock, fromH: Int, now: Int, open: Set<String>, current: String?, onGap: (String) -> Unit) {
    val top = HOUR * ((b.from - fromH * 60) / 60f)
    val tall = (HOUR * ((b.to - b.from) / 60f)).coerceAtLeast(22.dp)
    val shape = RoundedCornerShape(10.dp)
    val tone = if (b.grey) TD.Grey else b.color
    Box(
        Modifier.padding(start = 52.dp).offset(y = top + 1.dp).fillMaxWidth().height(tall - 2.dp).clip(shape)
            // Round 16: on Woven every block sits on a card, and a done one is twice as strong.
            .background(if (b.planned || b.grey) restFill() else blockFill(tone, 0.16f))
            .let { if (Backdrop.woven && !b.planned && !b.grey) it.border(1.dp, tone.copy(alpha = 0.55f), shape) else it }
            .let {
                when {
                    b.planned -> it.border(1.2.dp, tone.copy(alpha = 0.7f), shape)
                    b.grey -> it.border(1.dp, tone, shape)
                    else -> it
                }
            }
            .testTag("today-block-${b.id}"),
    ) {
        if (!b.planned && !b.grey) Box(Modifier.width(4.dp).fillMaxHeight().background(tone))
        if (b.planned || b.grey) {
            Row(Modifier.fillMaxSize().padding(start = 10.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(b.name, fontSize = 12.sp, color = if (b.grey) TD.Faint else tone, fontWeight = FontWeight.Medium)
                val left = b.from - now
                Text(
                    when {
                        b.grey -> "  ·  not done"
                        left in 1..59 -> "  in $left min"
                        left >= 60 -> "  ${clock(b.from)}"
                        else -> ""
                    },
                    fontSize = 11.sp, color = TD.Faint,
                )
            }
            return@Box
        }
        val (high, tops) = halfRows(b.halves.map { it.at - 30 - b.from }, (tall - 2.dp) / HOUR * 60f)
        val line = HOUR * (high / 60f)
        val tight = high < 26f
        b.halves.forEachIndexed { i, h ->
            val y = HOUR * (tops[i] / 60f)
            Row(
                Modifier.offset(y = y).padding(start = 10.dp, end = 6.dp).height(line).fillMaxWidth()
                    .let { if (h.kind == HalfKind.GAP && h.key in open) it.clickable { onGap(h.key) } else it }
                    .testTag("today-half-${h.key}"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                when (h.kind) {
                    HalfKind.GAP -> {
                        Hatch(Modifier.weight(1f).height(line - 4.dp), h.key == current, tight)
                        if (h.photo != null) {
                            Spacer(Modifier.width(6.dp))
                            DeskPhotoImage(h.photo, Modifier.size(15.dp, 19.dp).clip(RoundedCornerShape(3.dp)), sample = 8)
                        }
                    }
                    else -> {
                        Node(h.kind, 11.dp)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            when (h.kind) {
                                HalfKind.NIGHT_YES -> "✓ at night"
                                HalfKind.NIGHT_NO -> "not studying"
                                HalfKind.OFF -> "—"
                                else -> h.said
                            },
                            fontSize = if (tight) 10.sp else 12.5.sp, lineHeight = if (tight) 11.sp else TextUnit.Unspecified, fontFamily = if (h.kind == HalfKind.HEARD || h.kind == HalfKind.UNSURE) SaidFont else null,
                            color = if (h.kind == HalfKind.HEARD || h.kind == HalfKind.UNSURE) Bamboo.Ink else TD.Faint,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                        )
                        Text(clock(h.at), fontSize = 10.sp, lineHeight = if (tight) 11.sp else TextUnit.Unspecified, color = TD.Faint)
                    }
                }
            }
        }
    }
}

/** A half hour of a block: ✓ green, ? amber, a red ring for no answer, grey for nothing said or a ✕ at night. */
@Composable
private fun Node(kind: HalfKind, size: Dp) {
    val green = TD.Green
    val amber = TD.Amber
    val red = TD.Red
    val grey = TD.Grey
    Canvas(Modifier.size(size)) {
        val r = this.size.minDimension / 2f
        when (kind) {
            HalfKind.HEARD, HalfKind.NIGHT_YES -> {
                drawCircle(green)
                val p = androidx.compose.ui.graphics.Path().apply { moveTo(r * 0.55f, r * 1.02f); lineTo(r * 0.88f, r * 1.34f); lineTo(r * 1.45f, r * 0.7f) }
                drawPath(p, Color.White, style = Stroke(r * 0.26f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            HalfKind.UNSURE -> {
                drawCircle(amber)
                drawCircle(Color.White, r * 0.18f, Offset(r, r * 1.45f))
                drawLine(Color.White, Offset(r, r * 0.55f), Offset(r, r * 1.05f), r * 0.24f, StrokeCap.Round)
            }
            HalfKind.GAP -> drawCircle(red, r - r * 0.16f, style = Stroke(r * 0.32f))
            HalfKind.OFF, HalfKind.NIGHT_NO -> drawCircle(grey)
        }
    }
}

/** An unanswered half hour inside a block: red stripes with "no answer" over them; brighter while its sheet is up. */
@Composable
private fun Hatch(modifier: Modifier, current: Boolean, tight: Boolean = false) {
    val red = TD.Red
    Box(modifier.clip(RoundedCornerShape(5.dp)).let { if (current) it.border(1.5.dp, red, RoundedCornerShape(5.dp)) else it }, contentAlignment = Alignment.CenterStart) {
        Canvas(Modifier.matchParentSize()) {
            drawRect(red.copy(alpha = if (current) 0.16f else 0.1f))
            var x = -size.height
            while (x < size.width) {
                drawLine(red.copy(alpha = 0.35f), Offset(x, size.height), Offset(x + size.height, 0f), 1.5.dp.toPx())
                x += 7.dp.toPx()
            }
        }
        Text("no answer", fontSize = if (tight) 9.sp else 11.5.sp, lineHeight = if (tight) 10.sp else TextUnit.Unspecified, color = red, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 6.dp))
    }
}

/** Nothing studied or planned today: a dashed block an hour after now with a + that opens Schedule. */
@Composable
private fun EmptyDay(fromH: Int, now: Int, onPlan: () -> Unit) {
    val at = ((now / 30) + 2) * 30
    val shape = RoundedCornerShape(10.dp)
    val faint = TD.Faint
    Box(
        Modifier.padding(start = 52.dp).offset(y = HOUR * ((at - fromH * 60) / 60f)).fillMaxWidth().height((HOUR - 2.dp).coerceAtLeast(80.dp)).clip(shape)
            .clickable(onClick = onPlan).testTag("today-plan"),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.matchParentSize()) {
            drawRoundRect(faint, cornerRadius = androidx.compose.ui.geometry.CornerRadius(10.dp.toPx()), style = Stroke(1.2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx()))))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Friend(Pal.PAN_TEA, Modifier.size(72.dp))
            Spacer(Modifier.width(10.dp))
            Icon(Icons.Rounded.Add, contentDescription = "Plan a block", tint = faint, modifier = Modifier.size(22.dp))
        }
    }
}

/** The sheet: "1 of 3", the desk photo big, the block and its half hour, what the photo saw, and ✕ / ✓. */
@Composable
private fun SettleSheet(
    g: DayGap, index: Int, count: Int, today: LocalDate, goingRight: Boolean, onPhoto: () -> Unit, onPart: () -> Unit = {}, onAnswer: (Boolean) -> Unit,
) {
    val top = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    Column(
        Modifier.fillMaxWidth().shadow(16.dp, top).clip(top).background(Bamboo.Card)
            .navigationBarsPadding().padding(start = 20.dp, end = 20.dp, bottom = 18.dp).testTag("today-sheet"),
    ) {
        Box(Modifier.fillMaxWidth().height(22.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.size(36.dp, 4.dp).clip(RoundedCornerShape(2.dp)).background(TD.Line))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Friend(Pal.PAN_THINK, Modifier.size(64.dp))
            Spacer(Modifier.width(8.dp))
            Text("${index + 1} of $count to settle", fontSize = 12.5.sp, color = Bamboo.InkSoft, modifier = Modifier.weight(1f).testTag("today-sheet-count"))
            if (count in 2..12) Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                repeat(count) { i -> Box(Modifier.size(6.dp).clip(CircleShape).background(if (i == index) TD.Red else TD.Line)) }
            }
        }
        Spacer(Modifier.height(10.dp))
        AnimatedContent(
            g,
            transitionSpec = {
                val d = if (goingRight) 1 else -1
                (slideInHorizontally(tween(300)) { -d * it / 3 } + fadeIn(tween(240))) togetherWith (slideOutHorizontally(tween(260)) { d * it / 2 } + fadeOut(tween(200)))
            },
            contentKey = { it.key },
            label = "settle",
        ) { gap ->
            Column {
                Row {
                    // Photos are a choice: without one the words have the whole width.
                    if (gap.photo != null) {
                        Box(Modifier.size(84.dp, 110.dp).clip(RoundedCornerShape(12.dp)).clickable(onClick = onPhoto).testTag("today-sheet-photo")) {
                            DeskPhotoImage(gap.photo, Modifier.fillMaxSize(), sample = 2)
                        }
                        Spacer(Modifier.width(14.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(gap.color))
                            Spacer(Modifier.width(6.dp))
                            Text(gap.name, fontSize = 14.sp, color = Bamboo.InkSoft, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (gap.day != today) Text(
                                "  ·  " + gap.day.format(DateTimeFormatter.ofPattern("EEE", Locale.ENGLISH)), fontSize = 13.sp, color = TD.Faint,
                            )
                        }
                        if (gap.question != null) Text(gap.question, fontSize = 18.sp, lineHeight = 24.sp, color = Bamboo.Ink, modifier = Modifier.padding(top = 4.dp).testTag("today-question"))
                        else Text("${clock(gap.from)} – ${clock(gap.to)}", fontSize = 22.sp, fontWeight = FontWeight.Light, color = Bamboo.Ink, modifier = Modifier.padding(top = 2.dp))
                        if (gap.question == null || gap.seen != null) Text(
                            when (gap.seen) {
                                true -> "no answer · you are in the photo"
                                false -> "no answer · nobody in the photo"
                                null -> "no answer"
                            },
                            fontSize = 12.5.sp, color = TD.Red,
                        )
                        Spacer(Modifier.height(10.dp))
                        Text("+${gap.coins} if you were studying", fontSize = 12.sp, color = TD.Faint)
                    }
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            WidePill(Icons.Rounded.Close, if (g.question != null) "No" else "I wasn't", TD.Red, TD.RedPale, Modifier.weight(1f).testTag("today-no")) { onAnswer(false) }
            if (g.part) WidePill(null, "Part of it", Bamboo.Ink, TD.Line, Modifier.weight(1f).testTag("today-part")) { onPart() }
            WidePill(Icons.Rounded.Check, if (g.question != null) "Yes" else "I was studying", Color.White, TD.Green, Modifier.weight(if (g.part) 1f else 1.4f).testTag("today-yes")) { onAnswer(true) }
        }
    }
}

@Composable
private fun WidePill(icon: androidx.compose.ui.graphics.vector.ImageVector?, label: String, fg: Color, bg: Color, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier.height(48.dp).clip(RoundedCornerShape(24.dp)).background(bg).clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = fg, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(label, fontSize = 15.sp, color = fg, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

// ------------------------------------------------------------------ the sample day (previews, frames, tests)

/** Wed 23 Dec at 8:10 pm: Polity, Maths and History done (two half hours unanswered), DSA still to come. */
internal fun sampleToday(): TodayDay {
    val date = LocalDate.of(2026, 12, 23)
    val zone = ZoneId.of("Asia/Kolkata")
    fun ms(m: Int) = date.atStartOfDay(zone).plusMinutes(m.toLong()).toInstant().toEpochMilli()
    fun photo(m: Int, seen: Boolean, block: String) = DeskPhotos.Photo(ms(m - 12), if (seen) "yes" else "no", block, null, null)
    val polity = Color(0xFF5B8FB9)
    val maths = Color(0xFFE0B23D)
    val history = Color(0xFFC9776B)
    val blocks = listOf(
        DayBlock("p", "Polity", polity, 540, 660, listOf(
            DayHalf("p#0", 570, "polity articles", HalfKind.HEARD), DayHalf("p#1", 600, "fundamental rights", HalfKind.HEARD),
            DayHalf("p#2", 630, "", HalfKind.GAP, photo(630, true, "p")), DayHalf("p#3", 660, "revision of article 21", HalfKind.HEARD),
        )),
        DayBlock("m", "Maths", maths, 840, 930, listOf(
            DayHalf("m#0", 870, "probability, a bit stuck", HalfKind.UNSURE), DayHalf("m#1", 900, "", HalfKind.GAP, photo(900, false, "m")),
            DayHalf("m#2", 930, "integration problems", HalfKind.HEARD),
        )),
        DayBlock("h", "History", history, 1080, 1140, listOf(DayHalf("h#0", 1110, "akbar and the mughals", HalfKind.HEARD), DayHalf("h#1", 1140, "mughal dates", HalfKind.HEARD))),
        DayBlock("d", "DSA", Color(0xFF4EA87A), 1260, 1290, emptyList(), planned = true),
    )
    val gaps = listOf(
        DayGap("p#2", "Polity", polity, date, 600, 630, photo(630, true, "p"), 5),
        DayGap("m#1", "Maths", maths, date, 870, 900, photo(900, false, "m"), 5),
    )
    return TodayDay(date, 20 * 60 + 10, blocks, gaps)
}

@Preview(widthDp = 400, heightDp = 860)
@Composable
private fun TodayContentPreview() {
    CompositionLocalProvider(LocalSamplePhotos provides true) {
        TodayContent(sampleToday(), onAnswer = { _, _ -> }, menu = { MenuButton(tint = Bamboo.Ink) })
    }
}

/** The evening questions: each one in words, with its ready answers. */
@Preview(widthDp = 400, heightDp = 860)
@Composable
private fun TodayQuestionPreview() {
    val d = sampleToday()
    TodayContent(
        d.copy(gaps = d.gaps.map { it.copy(question = "Polity, 10:00 to 10:30 am. Did you study?", part = true, photo = null) }),
        onAnswer = { _, _ -> }, menu = { MenuButton(tint = Bamboo.Ink) },
    )
}

/** Everything settled: no sheet, no red ring; the day as it went. */
@Preview(widthDp = 400, heightDp = 860)
@Composable
private fun TodaySettledPreview() {
    CompositionLocalProvider(LocalSamplePhotos provides true) {
        val d = sampleToday()
        TodayContent(
            d.copy(
                gaps = emptyList(),
                blocks = d.blocks.map { b -> b.copy(halves = b.halves.map { if (it.kind == HalfKind.GAP) it.copy(kind = if (it.key == "p#2") HalfKind.NIGHT_YES else HalfKind.NIGHT_NO) else it }) },
            ),
            onAnswer = { _, _ -> }, menu = { MenuButton(tint = Bamboo.Ink) },
        )
    }
}

/** A day with nothing yet: the hours, now, and a dashed block with + to plan one. */
@Preview(widthDp = 400, heightDp = 860)
@Composable
private fun TodayEmptyPreview() {
    TodayContent(TodayDay(LocalDate.of(2026, 12, 23), 10 * 60 + 20, emptyList(), emptyList()), onAnswer = { _, _ -> }, menu = { MenuButton(tint = Bamboo.Ink) })
}
