package com.riziuzi.bamboo.ui.analytics

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import com.riziuzi.bamboo.desk.DeskPhotos
import com.riziuzi.bamboo.ui.DayPhotosSheet
import com.riziuzi.bamboo.ui.DeskPhotoImage
import com.riziuzi.bamboo.ui.LocalSamplePhotos
import com.riziuzi.bamboo.ui.PhotoViewer
import com.riziuzi.bamboo.ui.SampleDeskPhoto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.rounded.Science
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.riziuzi.bamboo.core.Analytics
import com.riziuzi.bamboo.core.BlockStatus
import com.riziuzi.bamboo.core.BlockType
import com.riziuzi.bamboo.data.BambooDb
import com.riziuzi.bamboo.data.BlockRow
import com.riziuzi.bamboo.data.PlanItem
import com.riziuzi.bamboo.data.SessionRow
import com.riziuzi.bamboo.focus.Attendance
import com.riziuzi.bamboo.ui.AppLook
import com.riziuzi.bamboo.ui.Bamboo
import com.riziuzi.bamboo.ui.LocalGoTo
import com.riziuzi.bamboo.ui.MenuButton
import com.riziuzi.bamboo.ui.Roboto
import com.riziuzi.bamboo.ui.Tab
import com.riziuzi.bamboo.ui.TabularDigits
import com.riziuzi.bamboo.ui.dayNight
import com.riziuzi.bamboo.ui.rememberLocal
import com.riziuzi.bamboo.ui.tagColor
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle as JTextStyle
import java.util.Locale

/**
 * Habit Analytics (round 8 plan, closed in round 10): Day · Week · Month, each answering how much, when and on what;
 * on Sunday evening (and on the 1st, for the month) a few highlight cards play once before the page. Replaces the
 * old Stats page. Round 15: the desk photos live here now (the Desk section went): the camera on The month flips
 * the days over to their photos, and a half hour on the Day strip opens its photos.
 */
@Composable
fun AnalyticsScreen() {
    val ctx = LocalContext.current
    val goTo = LocalGoTo.current
    // Round 14 (your note: "how will I check it"): Test › Habit Analytics, or the light red flask here, shows three
    // months of sample days so you can see how progress looks. Nothing is saved; your own days stay as they are.
    if (AnalyticsSample.on) {
        val sample = remember { sampleAnalytics(java.time.LocalDateTime.now(), days = 95, zone = ZoneId.systemDefault(), grow = true) }
        val photos = remember(sample) { samplePhotos(sample) }
        CompositionLocalProvider(LocalSamplePhotos provides true) {
            AnalyticsContent(
                sample, sampleColors, menu = { MenuButton(tint = Bamboo.Ink) }, onGo = goTo,
                sample = true, onSample = { AnalyticsSample.on = it }, photos = photos,
            )
        }
        return
    }
    val dao = remember { BambooDb.get(ctx).dao() }
    val zone = remember { ZoneId.systemDefault() }
    // Three months back, so the Month tab can step back and the week before a month's first week is there.
    val from = remember { LocalDate.now().minusMonths(3).withDayOfMonth(1).minusDays(7).toString() }
    val blocks = rememberLocal("blocksSince:$from") { dao.blocksSince(from) }
    val sessions = rememberLocal("sessionsSince:$from") { dao.sessionsSince(from) }
    val plan = rememberLocal("plan", eager = true) { dao.planFlow() }
    val tags = rememberLocal("tags") { dao.tagsFlow() }
    val input = remember(blocks?.value, sessions?.value, plan?.value) {
        if (blocks == null || sessions == null) null else Analytics.Input(
            blocks.value, sessions.value,
            Attendance.all(ctx).map { Analytics.Miss(it.fromMs, it.toMs, it.answer == "yes") },
            plan?.value ?: emptyList(), zone, System.currentTimeMillis(),
        )
    }
    val colors = remember(tags?.value) { tags?.value?.associate { it.name to tagColor(it.color) } ?: emptyMap() }
    val prefs = remember { ctx.getSharedPreferences("ui", android.content.Context.MODE_PRIVATE) }
    // Every desk photo, by day (read once each time the page opens; nothing here ever deletes one).
    val photos by produceState(emptyMap<LocalDate, List<DeskPhotos.Photo>>()) {
        value = withContext(Dispatchers.IO) { DeskPhotos.all(ctx).groupBy { Instant.ofEpochMilli(it.timeMs).atZone(zone).toLocalDate() } }
    }
    AnalyticsContent(
        input, colors, photos = photos,
        menu = { MenuButton(tint = Bamboo.Ink) },
        onGo = goTo,
        storySeen = { key -> prefs.getString("storySeen", null) == key },
        onStorySeen = { key -> prefs.edit().putString("storySeen", key).apply() },
        sample = false, onSample = { AnalyticsSample.on = it },
    )
}

/** Test only: Habit Analytics shows sample days instead of yours while this is on (until Bamboo closes). */
object AnalyticsSample {
    var on by mutableStateOf(false)
}

/** Test only (light red): the flask that turns the sample days on, and off again. */
@Composable
private fun SampleChip(on: Boolean, onToggle: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.height(32.dp).clip(RoundedCornerShape(16.dp)).background(com.riziuzi.bamboo.ui.TestRed.Light.copy(alpha = if (on) 1f else 0.7f))
            .clickable { onToggle(!on) }.padding(horizontal = 10.dp).testTag("analytics-sample"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Science, contentDescription = if (on) "Show my days" else "Show sample days", tint = com.riziuzi.bamboo.ui.TestRed.Ink, modifier = Modifier.size(16.dp))
        if (on) {
            Spacer(Modifier.width(6.dp))
            Text("sample  ×", fontSize = 12.sp, color = com.riziuzi.bamboo.ui.TestRed.Ink)
        }
    }
}

/** The highlights to show now: this span's when they are due, otherwise last Sunday's (the ▶ chip, all week). */
private fun storyFor(i: Analytics.Input): Pair<String, Analytics.Highlights>? {
    val now = i.now
    val at = if (Analytics.highlightsDue(now, i.zone)) now else {
        val t = Instant.ofEpochMilli(now).atZone(i.zone)
        t.toLocalDate().with(java.time.temporal.TemporalAdjusters.previous(DayOfWeek.SUNDAY)).atTime(19, 0).atZone(i.zone).toInstant().toEpochMilli()
    }
    val h = Analytics.highlights(i, at) ?: return null
    return Analytics.highlightsKey(at, i.zone) to h
}

@Composable
internal fun AnalyticsContent(
    input: Analytics.Input?,
    colors: Map<String, Color>,
    menu: @Composable () -> Unit,
    onGo: (Tab) -> Unit = {},
    storySeen: (String) -> Boolean = { true },
    onStorySeen: (String) -> Unit = {},
    startTab: Int = 0,
    startStory: Boolean = false,
    storyStill: Int = -1,
    startScroll: Int = 0,
    sample: Boolean? = null,
    onSample: (Boolean) -> Unit = {},
    photos: Map<LocalDate, List<DeskPhotos.Photo>> = emptyMap(),
    startPhotos: Boolean = false,
    startSheet: LocalDate? = null,
    emptyStill: Int = -1,
) {
    val today = input?.let { Instant.ofEpochMilli(it.now).atZone(it.zone).toLocalDate() } ?: LocalDate.now()
    val zone = input?.zone ?: ZoneId.systemDefault()
    // The photo calendar: the camera on The month, the day's photos in a sheet, a half hour's photos big.
    var photosOn by remember { mutableStateOf(startPhotos) }
    var sheetDay by remember { mutableStateOf(startSheet) }
    var lastSheetDay by remember { mutableStateOf(startSheet) }
    if (sheetDay != null) lastSheetDay = sheetDay
    var viewer by remember { mutableStateOf<List<DeskPhotos.Photo>?>(null) }
    var tab by remember { mutableIntStateOf(startTab) }
    var day by remember { mutableStateOf(today) }
    var month by remember { mutableStateOf(YearMonth.from(today)) }
    val story = remember(input) { input?.let { storyFor(it) } }
    var playing by remember { mutableStateOf(startStory) }
    // The first open after Sunday 6 pm (or on the 1st) plays the cards once, then settles on Week.
    LaunchedEffect(story?.first) {
        val s = story ?: return@LaunchedEffect
        if (input != null && Analytics.highlightsDue(input.now, input.zone) && !storySeen(s.first)) { playing = true; tab = 1 }
    }
    val subjectColor = { name: String? -> name?.let { colors[it] } ?: fallback(name) }

    Box(Modifier.fillMaxSize().background(Bamboo.Paper).testTag("stats")) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Box(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp)) {
                Box(Modifier.align(Alignment.CenterStart)) { menu() }
                Icon(Icons.Rounded.BarChart, contentDescription = "Habit Analytics", tint = Bamboo.InkSoft, modifier = Modifier.align(Alignment.Center).size(22.dp))
                if (sample != null) SampleChip(sample, onSample, Modifier.align(Alignment.CenterEnd).padding(end = 12.dp))
            }
            Switch3(tab) { tab = it }
            if (input == null) return@Column
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState(startScroll)).padding(horizontal = 16.dp).padding(top = 10.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when (tab) {
                    0 -> {
                        Stepper(dayLabel(day, today), canNext = day.isBefore(today), onPrev = { day = day.minusDays(1) }, onNext = { day = day.plusDays(1) })
                        DayTab(remember(input, day) { Analytics.day(input, day) }, day == today, subjectColor, onSlot = { k ->
                            // A half hour on the strip: its desk photos, big.
                            val from = day.atStartOfDay(zone).plusMinutes((Analytics.STRIP_FROM + 30 * k).toLong()).toInstant().toEpochMilli()
                            val ps = photos[day].orEmpty().filter { it.timeMs >= from && it.timeMs < from + 1_800_000L }.sortedBy { it.timeMs }
                            if (ps.isNotEmpty()) viewer = ps
                        }) { onGo(Tab.NIGHT_CHECK) }
                    }
                    1 -> {
                        if (story != null) PlayChip(story.second.month) { playing = true }
                        WeekTab(remember(input, day) { Analytics.week(input, day) }, today, subjectColor, onDay = { day = it; tab = 0 }) { onGo(Tab.NIGHT_CHECK) }
                    }
                    else -> {
                        Stepper(
                            month.month.getDisplayName(JTextStyle.FULL, Locale.ENGLISH) + if (month.year != today.year) " ${month.year}" else "",
                            canNext = month.isBefore(YearMonth.from(today)), onPrev = { month = month.minusMonths(1) }, onNext = { month = month.plusMonths(1) },
                        )
                        MonthTab(
                            remember(input, month) { Analytics.month(input, month) }, today, subjectColor, photos, photosOn, emptyStill,
                            onPhotos = { photosOn = it }, onPhotoDay = { sheetDay = it },
                        ) { day = it; tab = 0 }
                    }
                }
            }
        }
        DayPhotosSheet(sheetDay, lastSheetDay?.let { photos[it] }.orEmpty(), onDismiss = { sheetDay = null }, zone = zone)
        AnimatedVisibility(viewer != null, enter = fadeIn(tween(220)), exit = fadeOut(tween(180))) {
            viewer?.let { PhotoViewer(it, 0, zone) { viewer = null } }
        }
        if (viewer != null) BackHandler { viewer = null }
        AnimatedVisibility(playing && story != null, enter = fadeIn(tween(250)), exit = fadeOut(tween(250))) {
            story?.let { (key, h) ->
                Story(h, subjectColor, still = storyStill, onSchedule = { playing = false; onStorySeen(key); onGo(Tab.SCHEDULE) }) {
                    playing = false
                    onStorySeen(key)
                    tab = 1
                }
            }
        }
    }
}

// ------------------------------------------------------------------ colours and words

private object A {
    val Red get() = dayNight(Color(0xFFE0675C), Color(0xFFFF7468))
    val Gold get() = dayNight(Color(0xFFE5B84B), Color(0xFFE9C25E))
    val Sleep = Color(0xFF8A7BD1)
    val Faint get() = dayNight(Color(0xFFE3E8E5), Color(0xFF1B2622))
    val Soft get() = dayNight(Color(0xFF9AA8A2), Color(0xFF5C6E67))
    /** The camera button's ground when the photos are hidden. */
    val Tab get() = dayNight(Color(0xFFE7ECE8), Color(0xFF1B2925))
}

private val SUBJECT_FALLBACK = listOf(Color(0xFF5B8FB9), Color(0xFFE0B23D), Color(0xFFC9776B), Color(0xFF2F9E73), Color(0xFF8A7BD1), Color(0xFFD9895B))
private fun fallback(name: String?) = if (name == null) A.Soft else SUBJECT_FALLBACK[name.hashCode().mod(SUBJECT_FALLBACK.size)]

/** "2 h 10" */
private fun hm(min: Int) = "${min / 60} h ${(min % 60).toString().padStart(2, '0')}"

/** 22.5 → "10:30 pm"; past 24 wraps to the morning. */
private fun clock(h: Float): String {
    val m = ((h * 60).toInt()).mod(24 * 60)
    val hh = m / 60
    return "${if (hh % 12 == 0) 12 else hh % 12}:${(m % 60).toString().padStart(2, '0')} ${if (hh < 12) "am" else "pm"}"
}

private fun hourWord(h: Int) = "${if (h % 12 == 0) 12 else h % 12}"

private val dayFmt = DateTimeFormatter.ofPattern("EEE, d MMM", Locale.ENGLISH)
private fun dayLabel(d: LocalDate, today: LocalDate) = d.format(dayFmt)

// ------------------------------------------------------------------ frame pieces

/** Day · Week · Month. */
@Composable
private fun Switch3(on: Int, onPick: (Int) -> Unit) {
    Row(
        Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(44.dp).clip(RoundedCornerShape(22.dp)).background(Bamboo.Track.copy(alpha = 0.55f)).padding(4.dp),
    ) {
        listOf("Day", "Week", "Month").forEachIndexed { i, t ->
            Box(
                Modifier.weight(1f).fillMaxSize().clip(RoundedCornerShape(18.dp)).background(if (on == i) Bamboo.Card else Color.Transparent)
                    .clickable { onPick(i) }.testTag("stats-${t.lowercase()}"),
                contentAlignment = Alignment.Center,
            ) {
                Text(t, fontSize = 15.sp, fontWeight = if (on == i) FontWeight.Medium else FontWeight.Normal, color = if (on == i) Bamboo.Ink else Bamboo.InkSoft)
            }
        }
    }
}

@Composable
private fun Stepper(label: String, canNext: Boolean, onPrev: () -> Unit, onNext: () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        Text("‹", fontSize = 22.sp, color = Bamboo.InkSoft, modifier = Modifier.clip(CircleShape).clickable(onClick = onPrev).padding(horizontal = 14.dp).testTag("stats-prev"))
        Text(label, fontSize = 14.sp, color = Bamboo.Ink, modifier = Modifier.testTag("stats-when"))
        Text(
            "›", fontSize = 22.sp, color = if (canNext) Bamboo.InkSoft else Bamboo.InkSoft.copy(alpha = 0.25f),
            modifier = Modifier.clip(CircleShape).clickable(enabled = canNext, onClick = onNext).padding(horizontal = 14.dp).testTag("stats-next"),
        )
    }
}

@Composable
private fun PlayChip(month: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(16.dp)).background(Bamboo.Mint).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 7.dp).testTag("stats-play"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("▶", fontSize = 12.sp, color = Bamboo.Emerald)
        Spacer(Modifier.width(6.dp))
        Text(if (month) "last month" else "this week", fontSize = 13.sp, color = Bamboo.Emerald)
    }
}

/** A card: its symbol and name in grey, then what it shows. */
@Composable
private fun ACard(glyph: String, title: String, tag: String, action: (@Composable () -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Bamboo.Card).testTag(tag)) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(glyph, fontSize = 13.sp, color = Bamboo.InkSoft)
                Spacer(Modifier.width(8.dp))
                Text(title, fontSize = 14.sp, color = Bamboo.InkSoft)
            }
            Spacer(Modifier.height(12.dp))
            content()
        }
        // A button in the card's top corner (The month's camera).
        if (action != null) Box(Modifier.align(Alignment.TopEnd).padding(top = 8.dp, end = 10.dp)) { action() }
    }
}

@Composable
private fun Small(text: String, color: Color = Bamboo.InkSoft, modifier: Modifier = Modifier) =
    Text(text, fontSize = 12.5.sp, color = color, modifier = modifier)

// ------------------------------------------------------------------ Day

@Composable
private fun DayTab(d: Analytics.Day, isToday: Boolean, color: (String?) -> Color, onSlot: (Int) -> Unit = {}, onNightCheck: () -> Unit) {
    ACard("◔", if (isToday) "Today" else d.date.dayOfWeek.getDisplayName(JTextStyle.FULL, Locale.ENGLISH), "stats-today") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Ring(d.deskShare, 88.dp, sprout = d.empty)
            Spacer(Modifier.width(18.dp))
            Column {
                Text(hm(d.focusMinutes), style = TabularDigits.copy(fontSize = 34.sp, fontWeight = FontWeight.Light), color = Bamboo.Ink, modifier = Modifier.testTag("today-minutes"))
                Small("focused" + (d.deskShare?.let { " · at the desk ${(it * 100).toInt()}%" } ?: ""))
                Spacer(Modifier.height(6.dp))
                Small(if (d.empty) "▶ your first block fills this" else "${d.blocks} blocks · ${d.checkIns} check-ins")
            }
        }
    }
    ACard("▦", "The day, half hour by half hour", "stats-strip") {
        Strip(d.strip, onSlot)
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Key(Bamboo.Emerald, "studied"); Key(Bamboo.Track, "not"); Key(A.Red, "no answer"); Key(null, "planned")
        }
    }
    ACard("▤", "Subjects", "stats-subjects") { Subjects(d.subjects, color) }
    ACard("❝", "You said", "stats-words") { Words(d.words, color) }
    ACard("✓", "Check-in answers", "stats-answers") { AnswerBar(d.answers, onNightCheck) }
    ACard("☾", "Last night", "stats-night") {
        SleepBands(listOf(d.lastNight), listOf(""))
        Spacer(Modifier.height(8.dp))
        Small(d.lastNight?.let { n -> "${clock(n.bed)} → ${clock(n.up)}" + (n.wakeMinutes?.let { " · up in $it min" } ?: "") } ?: "☾ after the first night")
    }
}

/** The ring: how much of the time the desk camera saw you. Empty, a sprout waits in it. */
@Composable
private fun Ring(share: Float?, size: androidx.compose.ui.unit.Dp, sprout: Boolean = false) {
    val track = Bamboo.Track
    val em = Bamboo.Emerald
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = this.size.width * 0.11f
            val r = Size(this.size.width - w, this.size.height - w)
            val tl = Offset(w / 2, w / 2)
            drawArc(track, 0f, 360f, false, tl, r, style = Stroke(w))
            if (share != null && share > 0f) drawArc(em, -90f, 360f * share, false, tl, r, style = Stroke(w, cap = StrokeCap.Round))
        }
        when {
            sprout -> Text("🌱", fontSize = 24.sp)
            share != null -> Text("${(share * 100).toInt()}%", style = TabularDigits.copy(fontSize = 18.sp), color = Bamboo.Ink)
            else -> Text("○", fontSize = 18.sp, color = Bamboo.InkSoft)
        }
    }
}

@Composable
private fun Strip(cells: List<Analytics.Cell>, onSlot: (Int) -> Unit = {}) {
    val em = Bamboo.Emerald
    val track = Bamboo.Track
    val red = A.Red
    val faint = A.Faint
    val soft = A.Soft
    Canvas(
        Modifier.fillMaxWidth().height(18.dp).testTag("stats-strip-cells").pointerInput(cells.size) {
            // Tap a half hour: its desk photos open (if it has any).
            detectTapGestures { p -> onSlot((p.x / size.width * cells.size).toInt().coerceIn(0, cells.size - 1)) }
        },
    ) {
        val gap = 2.dp.toPx()
        val w = (size.width - gap * (cells.size - 1)) / cells.size
        val cr = CornerRadius(2.dp.toPx())
        cells.forEachIndexed { k, c ->
            val tl = Offset(k * (w + gap), 0f)
            val sz = Size(w, size.height)
            when (c) {
                Analytics.Cell.STUDIED -> drawRoundRect(em, tl, sz, cr)
                Analytics.Cell.NOT -> drawRoundRect(track, tl, sz, cr)
                Analytics.Cell.NO_ANSWER -> drawRoundRect(red, tl, sz, cr)
                Analytics.Cell.PLANNED -> drawRoundRect(em, tl, sz, cr, style = Stroke(1.2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(3f, 3f))))
                Analytics.Cell.EMPTY -> drawRoundRect(faint, tl, sz, cr, style = Stroke(1.dp.toPx()))
            }
        }
        // A tick every three hours.
        for (k in 0..cells.size step 6) drawLine(soft, Offset(k * (w + gap) - gap / 2, size.height + 1f), Offset(k * (w + gap) - gap / 2, size.height + 4f), 1f)
    }
    Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        listOf(6, 9, 12, 15, 18, 21).forEach { h -> Small(hourWord(h), A.Soft, Modifier.weight(1f)) }
    }
}

@Composable
private fun Key(fill: Color?, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(9.dp).clip(RoundedCornerShape(2.dp)).let {
                if (fill != null) it.background(fill) else it.border(1.dp, Bamboo.InkSoft, RoundedCornerShape(2.dp))
            },
        )
        Spacer(Modifier.width(4.dp))
        Small(label, if (fill == A.Red) A.Red else Bamboo.InkSoft)
    }
}

@Composable
private fun Subjects(rows: List<Pair<String, Int>>, color: (String?) -> Color) {
    if (rows.isEmpty()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(A.Faint))
            Spacer(Modifier.width(10.dp))
            Box(Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(3.dp)).background(A.Faint))
            Spacer(Modifier.width(10.dp))
            Small("○")
        }
        return
    }
    val max = rows.maxOf { it.second }.coerceAtLeast(1)
    rows.take(6).forEach { (name, m) ->
        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(color(name)))
            Spacer(Modifier.width(10.dp))
            Text(name, fontSize = 14.sp, color = Bamboo.Ink, maxLines = 1, modifier = Modifier.width(84.dp))
            Box(Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(3.dp)).background(Bamboo.Track)) {
                Box(Modifier.fillMaxWidth(m.toFloat() / max).fillMaxSize().clip(RoundedCornerShape(3.dp)).background(color(name)))
            }
            Spacer(Modifier.width(12.dp))
            Text(hm(m), style = TabularDigits.copy(fontSize = 13.sp), color = Bamboo.InkSoft)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Words(words: List<Analytics.Word>, color: (String?) -> Color, onDark: Boolean = false) {
    if (words.isEmpty()) {
        Small("❝ after a check-in", A.Soft)
        return
    }
    val max = words.maxOf { it.count }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        words.forEach { w ->
            val k = if (max <= 1) 0.5f else (w.count - 1f) / (max - 1f)
            Text(
                w.word, fontSize = (12 + 10 * k).sp, fontFamily = Roboto,
                color = if (onDark) Color.White.copy(alpha = 0.7f + 0.3f * k) else if (w.subject != null) color(w.subject) else Bamboo.InkSoft,
            )
        }
    }
}

@Composable
private fun AnswerBar(a: Analytics.Answers, onNightCheck: () -> Unit) {
    val em = Bamboo.Emerald
    val gold = A.Gold
    val red = A.Red
    val faint = A.Faint
    Canvas(Modifier.fillMaxWidth().height(12.dp)) {
        val cr = CornerRadius(size.height / 2)
        if (a.total == 0) { drawRoundRect(faint, cornerRadius = cr); return@Canvas }
        var x = 0f
        listOf(a.yes to em, a.unsure to gold, a.missed to red).forEach { (n, c) ->
            val w = size.width * n / a.total
            if (w > 0) drawRect(c, Offset(x, 0f), Size(w, size.height))
            x += w
        }
    }
    Spacer(Modifier.height(8.dp))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Small("✓ ${a.yes}", modifier = Modifier.weight(1f))
        Small("? ${a.unsure}", modifier = Modifier.weight(1f))
        Small("○ ${a.missed} → ☾✓", if (a.missed > 0) A.Red else Bamboo.InkSoft, Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onNightCheck).padding(4.dp).testTag("stats-to-night"))
    }
}

/** Nights as bars on a 9 pm to 8 am line, one row each. */
@Composable
private fun SleepBands(nights: List<Analytics.Night?>, labels: List<String>) {
    val tm = rememberTextMeasurer()
    val soft = A.Soft
    val faint = A.Faint
    val row = 14.dp
    Canvas(Modifier.fillMaxWidth().height(row * nights.size + 18.dp)) {
        val left = 16.dp.toPx()
        val from = 21f
        val to = 32f
        fun x(h: Float) = left + (h - from) / (to - from) * (size.width - left)
        val rh = row.toPx()
        nights.forEachIndexed { k, n ->
            val y = k * rh + rh / 2
            if (labels[k].isNotEmpty()) drawText(tm, labels[k], Offset(0f, y - 7.sp.toPx()), TextStyle(fontSize = 10.sp, color = soft))
            if (n == null) drawLine(faint, Offset(x(23f), y), Offset(x(30.5f), y), 6.dp.toPx(), StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 8f)))
            else drawLine(A.Sleep, Offset(x(n.bed.coerceIn(from, to)), y), Offset(x(n.up.coerceIn(from, to)), y), 7.dp.toPx(), StrokeCap.Round)
        }
        listOf(22f to "10 pm", 24f to "12", 26f to "2", 28f to "4", 30f to "6 am").forEach { (h, t) ->
            val r = tm.measure(t, TextStyle(fontSize = 10.sp))
            drawText(r, soft, Offset(x(h) - r.size.width / 2, size.height - r.size.height))
        }
    }
}

// ------------------------------------------------------------------ Week

private val DAY_LETTERS = listOf("M", "T", "W", "T", "F", "S", "S")

@Composable
private fun WeekTab(w: Analytics.Week, today: LocalDate, color: (String?) -> Color, onDay: (LocalDate) -> Unit, onNightCheck: () -> Unit) {
    ACard("▥", if (w.days.contains(today)) "This week" else "Week of ${w.start.format(DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH))}", "stats-week") {
        Text(hm(w.total), style = TabularDigits.copy(fontSize = 34.sp, fontWeight = FontWeight.Light), color = Bamboo.Ink)
        // Mid-week, against last week up to the same day.
        val upTo = w.days.indexOf(today)
        val last = if (upTo >= 0) w.lastMinutes.take(upTo + 1).sum() else w.lastTotal
        val diff = w.total - last
        Small(
            when {
                last == 0 && w.total == 0 -> "○ this week"
                diff >= 0 -> "▲ ${hm(diff)} on last week"
                else -> "▼ ${hm(-diff)} under last week"
            },
            if (diff >= 0) Bamboo.Emerald else A.Red,
        )
        Spacer(Modifier.height(12.dp))
        Bars(w.minutes, w.lastMinutes, DAY_LETTERS, today = w.days.indexOf(today), onTap = { onDay(w.days[it]) })
        Spacer(Modifier.height(6.dp))
        Small("┆ last week")
    }
    ACard("▦", "Hours of the week", "stats-hours") {
        HourGrid(w.hours, w.best, w.weakest)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            w.best?.let { Small("▢ best ${hourWord(it)} – ${hourWord(it + 2)}", Bamboo.Emerald) }
            w.weakest?.let { Small("┆ weakest ${hourWord(it)} – ${hourWord(it + 1)}", A.Red) }
            if (w.best == null) Small("▢ fills as you focus", A.Soft)
        }
    }
    ACard("▤", "Subjects", "stats-week-subjects") { Subjects(w.subjects, color) }
    ACard("☾", "Sleep", "stats-sleep") {
        SleepBands(w.nights, DAY_LETTERS)
        val ns = w.nights.filterNotNull()
        Spacer(Modifier.height(6.dp))
        Small(if (ns.isEmpty()) "☾ after the first night" else "to bed ~${clock(ns.map { it.bed }.average().toFloat())} · up ~${clock(ns.map { it.up }.average().toFloat())}")
    }
    ACard("✓", "Check-in answers", "stats-week-answers") { AnswerBar(w.answers, onNightCheck) }
}

/** This span's bars, with the span before as dashed outlines behind; a tap opens that day. */
@Composable
private fun Bars(v: List<Int>, ghost: List<Int>, labels: List<String>, today: Int, onTap: ((Int) -> Unit)? = null, onDark: Boolean = false, height: androidx.compose.ui.unit.Dp = 96.dp) {
    val em = if (onDark) Color.White else Bamboo.Emerald
    val line = if (onDark) Color.White.copy(alpha = 0.45f) else A.Soft
    val tm = rememberTextMeasurer()
    val max = (v + ghost).maxOrNull()?.coerceAtLeast(30) ?: 30
    Canvas(
        Modifier.fillMaxWidth().height(height).testTag("week-chart").let { m ->
            if (onTap == null) m else m.pointerInput(v.size) { detectTapGestures { p -> onTap((p.x / size.width * v.size).toInt().coerceIn(0, v.size - 1)) } }
        },
    ) {
        val labelH = 16.dp.toPx()
        val h = size.height - labelH
        val slot = size.width / v.size
        val bw = (slot * 0.56f).coerceAtMost(26.dp.toPx())
        val cr = CornerRadius(4.dp.toPx())
        v.forEachIndexed { k, m ->
            val cx = k * slot + slot / 2
            val g = ghost.getOrElse(k) { 0 }
            if (g > 0) {
                val gh = h * g / max
                drawRoundRect(line, Offset(cx - bw / 2, h - gh), Size(bw, gh), cr, style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 4f))))
            }
            if (m > 0) {
                val bh = (h * m / max).coerceAtLeast(3.dp.toPx())
                drawRoundRect(em.copy(alpha = if (today >= 0 && k > today) 0.4f else 1f), Offset(cx - bw / 2 + 2f, h - bh), Size(bw - 4f, bh), cr)
            }
            if (labels.isNotEmpty()) {
                val r = tm.measure(labels[k], TextStyle(fontSize = 11.sp, fontWeight = if (k == today) FontWeight.Bold else FontWeight.Normal))
                drawText(r, if (onDark) Color.White.copy(alpha = 0.8f) else line, Offset(cx - r.size.width / 2, size.height - r.size.height))
            }
        }
    }
}

/** Seven rows of eighteen hours (6 am to midnight), greener for more focus; the best two hours boxed. */
@Composable
private fun HourGrid(hours: List<List<Int>>, best: Int?, weakest: Int?) {
    val em = Bamboo.Emerald
    val faint = A.Faint
    val soft = A.Soft
    val red = A.Red
    val tm = rememberTextMeasurer()
    Canvas(Modifier.fillMaxWidth().height(140.dp)) {
        val left = 14.dp.toPx()
        val bottom = 16.dp.toPx()
        val cw = (size.width - left) / 18
        val ch = (size.height - bottom) / 7
        val gap = 2.dp.toPx()
        hours.forEachIndexed { d, row ->
            drawText(tm, DAY_LETTERS[d], Offset(0f, d * ch + ch / 2 - 6.sp.toPx()), TextStyle(fontSize = 9.sp, color = soft))
            row.forEachIndexed { h, m ->
                val tl = Offset(left + h * cw + gap / 2, d * ch + gap / 2)
                val sz = Size(cw - gap, ch - gap)
                drawRoundRect(faint, tl, sz, CornerRadius(2.dp.toPx()))
                if (m > 0) drawRoundRect(em.copy(alpha = 0.25f + 0.75f * (m / 60f).coerceAtMost(1f)), tl, sz, CornerRadius(2.dp.toPx()))
            }
        }
        best?.let { b ->
            drawRoundRect(em, Offset(left + (b - 6) * cw - 1f, -1f), Size(cw * 2 + 2f, ch * 7 + 2f), CornerRadius(3.dp.toPx()), style = Stroke(2.dp.toPx()))
        }
        weakest?.let { wk ->
            drawRoundRect(red, Offset(left + (wk - 6) * cw, 0f), Size(cw, ch * 7), CornerRadius(3.dp.toPx()), style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 4f))))
        }
        listOf(6, 9, 12, 15, 18, 21).forEach { h ->
            val r = tm.measure(hourWord(h), TextStyle(fontSize = 10.sp))
            drawText(r, soft, Offset(left + (h - 6) * cw, size.height - r.size.height))
        }
    }
}

// ------------------------------------------------------------------ Month

@Composable
private fun MonthTab(
    m: Analytics.Month,
    today: LocalDate,
    color: (String?) -> Color,
    photos: Map<LocalDate, List<DeskPhotos.Photo>> = emptyMap(),
    photosOn: Boolean = false,
    emptyStill: Int = -1,
    onPhotos: (Boolean) -> Unit = {},
    onPhotoDay: (LocalDate) -> Unit = {},
    onDay: (LocalDate) -> Unit,
) {
    val monthPhotos = remember(photos, m.month) { photos.filterKeys { YearMonth.from(it) == m.month } }
    val count = monthPhotos.values.sumOf { it.size }
    ACard("▦", "The month", "stats-month", action = { CameraToggle(photosOn) { onPhotos(!photosOn) } }) {
        Calendar(m, today, monthPhotos, photosOn, emptyStill) { date -> if (photosOn) onPhotoDay(date) else onDay(date) }
        Spacer(Modifier.height(6.dp))
        when {
            photosOn && count == 0 -> Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.PhotoCamera, contentDescription = null, tint = Bamboo.InkSoft, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(6.dp))
                Small("a photo every 12 – 20 minutes while you focus")
            }
            photosOn -> Small("$count photo${if (count == 1) "" else "s"} this month")
            else -> Small(if (m.empty) "${m.days.count { it >= 0 }} days so far" else "${hm(m.total)} this month")
        }
    }
    ACard("⌇", "Week over week", "stats-weeks") {
        Line(m.weeks.map { it.second }, Bamboo.Emerald)
        Spacer(Modifier.height(4.dp))
        Small("wk " + m.weeks.joinToString("  ") { "${it.first}" } + " · " + "%.0f h".format(Locale.ENGLISH, m.weeks.lastOrNull()?.second ?: 0f))
    }
    ACard("▤", "Subjects over the weeks", "stats-month-subjects") {
        Stacked(m.subjectsByWeek, m.weeks.map { "wk ${it.first}" }, color)
    }
    ACard("☾", "Sleep times", "stats-month-sleep") {
        val beds = m.bedByWeek
        Line(beds.map { it ?: Float.NaN }, A.Sleep, invert = true)
        Spacer(Modifier.height(4.dp))
        val known = beds.filterNotNull()
        Small(
            when {
                known.size >= 2 -> {
                    val d = ((known.first() - known.last()) * 60).toInt()
                    "to bed, week by week: " + if (d >= 0) "earlier by $d min" else "later by ${-d} min"
                }
                known.size == 1 -> "to bed ~${clock(known[0])}"
                else -> "☾ after the first night"
            },
        )
    }
    ACard("❝", "Words of the month", "stats-month-words") { Words(m.words, color) }
    ACard("☀", "Mornings: alarm to the last push-up", "stats-mornings") {
        Line(m.mornings.map { it.toFloat() }, A.Gold)
        Spacer(Modifier.height(4.dp))
        Small(if (m.mornings.size >= 2) "${m.mornings.first()} min → ${m.mornings.last()} min" else if (m.mornings.size == 1) "${m.mornings[0]} min" else "☀ after the first alarm")
    }
}

/** The camera on The month: green while the days show their photos. */
@Composable
private fun CameraToggle(on: Boolean, onClick: () -> Unit) {
    val ground by animateColorAsState(if (on) Bamboo.Emerald else A.Tab, tween(300), label = "camera")
    val tint by animateColorAsState(if (on) Color.White else Bamboo.InkSoft, tween(300), label = "camera-tint")
    Box(Modifier.requiredSize(34.dp).clip(CircleShape).background(ground).clickable(onClick = onClick).testTag("month-photos"), contentAlignment = Alignment.Center) {
        Icon(Icons.Rounded.PhotoCamera, contentDescription = if (on) "Show the month" else "Show the photos", tint = tint, modifier = Modifier.size(18.dp))
    }
}

private val SoftOut = CubicBezierEasing(0.3f, 0.7f, 0.2f, 1f)

/** The empty month's little film: how many days have a photo yet, which one is flying in, and the camera's flash. */
private class EmptyFill {
    var filled by mutableIntStateOf(0)
    var flying by mutableIntStateOf(-1)
    val t = Animatable(0f)
    val flash = Animatable(0f)
    suspend fun reset() { filled = 0; flying = -1; t.snapTo(0f); flash.snapTo(0f) }
}

/** Where the calendar and each day sit, for the photo that flies into its day. */
private class CellSpots {
    var box: LayoutCoordinates? = null
    val cells = HashMap<Int, LayoutCoordinates>()
}

private const val EMPTY_DAYS = 8

/** The drawn photos the empty month fills its first days with (1 to 4 a day). */
private fun emptyPhotos(k: Int) = (0 until 1 + ((k + 1) * 5) % 4).map { j -> DeskPhotos.Photo((k + 1) * 13L + j * 5, "yes", null, null, null) }

/**
 * The month as squares (round 11's photo calendar, closed in round 15). Photos off: shaded by the minutes studied, as
 * before. Photos on: the rows grow and each day that has photos flips over, corner to corner, to show them (two share
 * the square, four make a grid, a number says how many). A month with no photos yet plays what it will keep: a flash,
 * and a photo flies into each of its first days.
 */
@Composable
private fun Calendar(
    m: Analytics.Month,
    today: LocalDate,
    photos: Map<LocalDate, List<DeskPhotos.Photo>>,
    photosOn: Boolean,
    emptyStill: Int,
    onDay: (LocalDate) -> Unit,
) {
    val first = m.month.atDay(1).dayOfWeek.value - 1
    val max = m.days.maxOrNull()?.coerceAtLeast(60) ?: 60
    val rows = (first + m.days.size + 6) / 7
    val cellH by animateDpAsState(if (photosOn) 58.dp else 34.dp, tween(450, easing = SoftOut), label = "cal-h")
    val empty = photosOn && photos.isEmpty()
    val fill = remember { EmptyFill() }
    LaunchedEffect(empty, emptyStill) {
        fill.reset()
        if (!empty) return@LaunchedEffect
        if (emptyStill >= 0) { fill.filled = emptyStill; fill.flying = emptyStill; fill.t.snapTo(0.62f); return@LaunchedEffect }
        delay(600)
        while (true) {
            for (k in 0 until EMPTY_DAYS) {
                fill.flying = k
                fill.t.snapTo(0f)
                launch { fill.flash.snapTo(0.6f); fill.flash.animateTo(0f, tween(380)) }
                fill.t.animateTo(1f, tween(900, easing = SoftOut))
                fill.flying = -1
                fill.filled = k + 1
                delay(600)
            }
            delay(1400)
            fill.filled = 0
        }
    }
    val spots = remember { CellSpots() }
    Box(Modifier.fillMaxWidth().onPlaced { spots.box = it }) {
        Column(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth()) { DAY_LETTERS.forEach { Small(it, A.Soft, Modifier.weight(1f).padding(start = 4.dp)) } }
            Spacer(Modifier.height(4.dp))
            for (r in 0 until rows) {
                Row(Modifier.fillMaxWidth()) {
                    for (c in 0 until 7) {
                        val k = r * 7 + c - first
                        Box(Modifier.weight(1f).height(cellH).padding(2.dp)) {
                            if (k in m.days.indices) {
                                val v = m.days[k]
                                val date = m.month.atDay(k + 1)
                                val dayPhotos = photos[date].orEmpty()
                                DayCell(
                                    day = k + 1, v = v, max = max, isToday = date == today,
                                    flipped = if (empty) k < fill.filled else photosOn && dayPhotos.isNotEmpty(),
                                    delayMs = if (empty) 0 else (r + c) * 45,
                                    outlined = empty,
                                    back = if (empty) remember(k) { emptyPhotos(k) } else dayPhotos,
                                    drawn = empty,
                                    onClick = if (v >= 0) ({ onDay(date) }) else null,
                                    modifier = Modifier.onPlaced { spots.cells[k] = it },
                                )
                            }
                        }
                    }
                }
            }
        }
        if (empty) {
            // The camera's flash, then the photo flying from the middle into its day.
            Box(Modifier.matchParentSize().graphicsLayer { alpha = fill.flash.value }.background(Color.White))
            val k = fill.flying
            if (k >= 0) FlyingPhoto(spots, k) { fill.t.value }
        }
    }
}

/** One day: the shaded square, or (flipped over) its photos. */
@Composable
private fun DayCell(
    day: Int, v: Int, max: Int, isToday: Boolean, flipped: Boolean, delayMs: Int, outlined: Boolean,
    back: List<DeskPhotos.Photo>, drawn: Boolean, onClick: (() -> Unit)?, modifier: Modifier,
) {
    val angle by animateFloatAsState(if (flipped) 180f else 0f, tween(550, delayMillis = delayMs, easing = SoftOut), label = "flip")
    val density = LocalDensity.current.density
    val shape = RoundedCornerShape(6.dp)
    Box(
        modifier.fillMaxSize().graphicsLayer { rotationY = angle; cameraDistance = 14f * density }
            .let { if (onClick != null) it.clickable(onClick = onClick) else it }.testTag("cal-$day"),
    ) {
        if (angle <= 90f) {
            val fill = when {
                outlined || v < 0 -> Color.Transparent
                v == 0 -> A.Faint
                else -> Bamboo.Emerald.copy(alpha = 0.25f + 0.75f * v / max)
            }
            Box(
                Modifier.fillMaxSize().clip(shape).background(fill)
                    .let { if (outlined) it.border(1.dp, A.Faint, shape) else if (isToday) it.border(1.5.dp, Bamboo.Ink, shape) else it },
                contentAlignment = Alignment.Center,
            ) {
                Text("$day", fontSize = 11.sp, color = if (outlined || v < 0) A.Soft else if (v > max * 0.6f) Color.White else Bamboo.InkSoft)
            }
        } else {
            Box(Modifier.fillMaxSize().graphicsLayer { rotationY = 180f }) { PhotoFace(day, back, drawn) }
        }
    }
}

/** A day's photos in its square: one fills it, two or three share it, four or more make a grid; a number says how many. */
@Composable
private fun PhotoFace(day: Int, photos: List<DeskPhotos.Photo>, drawn: Boolean) {
    val n = photos.size
    val pick = remember(photos) {
        val s = photos.sortedBy { it.timeMs }
        when {
            s.size <= 1 -> s
            s.size <= 3 -> listOf(s.first(), s.last())
            else -> (0 until 4).map { s[it * (s.size - 1) / 3] }
        }
    }
    Box(Modifier.fillMaxSize().clip(RoundedCornerShape(6.dp)).background(Color(0xFF222222))) {
        when (pick.size) {
            0 -> {}
            1 -> DeskPhotoImage(pick[0], Modifier.fillMaxSize(), sample = 4, drawn = drawn)
            2 -> Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                pick.forEach { DeskPhotoImage(it, Modifier.fillMaxWidth().weight(1f), sample = 4, drawn = drawn) }
            }
            else -> Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                pick.chunked(2).forEach { row ->
                    Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(1.dp)) {
                        row.forEach { DeskPhotoImage(it, Modifier.fillMaxHeight().weight(1f), sample = 4, drawn = drawn) }
                    }
                }
            }
        }
        Text(
            "$day", fontSize = 9.5.sp, color = Color.White,
            style = TextStyle(shadow = Shadow(Color.Black.copy(alpha = 0.7f), Offset(0f, 1f), 3f)),
            modifier = Modifier.align(Alignment.TopStart).padding(start = 3.dp, top = 1.dp),
        )
        if (n > 1) Text(
            "$n", fontSize = 9.sp, color = Color.White,
            modifier = Modifier.align(Alignment.BottomEnd).padding(2.dp).clip(RoundedCornerShape(6.dp)).background(Color.Black.copy(alpha = 0.55f)).padding(horizontal = 4.dp),
        )
    }
}

private fun mixF(a: Float, b: Float, t: Float) = a + (b - a) * t

/** The empty month's photo: it rises in the middle of the calendar, then flies down into day [k] and becomes it. */
@Composable
private fun FlyingPhoto(spots: CellSpots, k: Int, t: () -> Float) {
    val density = LocalDensity.current
    val wPx = with(density) { 60.dp.toPx() }
    val hPx = with(density) { 80.dp.toPx() }
    Box(
        Modifier.size(60.dp, 80.dp).graphicsLayer {
            val box = spots.box
            val c = spots.cells[k]
            if (box == null || c == null || !box.isAttached || !c.isAttached) { alpha = 0f; return@graphicsLayer }
            val p = box.localPositionOf(c, Offset.Zero)
            val tx = p.x + c.size.width / 2f
            val ty = p.y + c.size.height / 2f
            val sx = box.size.width / 2f
            val sy = box.size.height * 0.62f
            val v = t()
            transformOrigin = TransformOrigin.Center
            shadowElevation = 6.dp.toPx()
            shape = RoundedCornerShape(6.dp)
            clip = true
            if (v < 0.25f) {
                val u = v / 0.25f
                alpha = u
                translationX = sx - wPx / 2f
                translationY = sy + (1f - u) * hPx * 0.25f - hPx / 2f
                scaleX = 1.2f; scaleY = 1.2f
            } else {
                val u = (v - 0.25f) / 0.75f
                alpha = 1f
                translationX = mixF(sx, tx, u) - wPx / 2f
                translationY = mixF(sy, ty, u) - hPx / 2f
                scaleX = mixF(1.2f, c.size.width / wPx, u)
                scaleY = mixF(1.2f, c.size.height / hPx, u)
            }
        },
    ) { SampleDeskPhoto((k + 1) * 13L) }
}

/** A small line with dots; NaN leaves a gap. [invert] puts smaller numbers higher (earlier to bed is better). */
@Composable
private fun Line(pts: List<Float>, color: Color, invert: Boolean = false) {
    val faint = A.Faint
    Canvas(Modifier.fillMaxWidth().height(52.dp)) {
        val real = pts.filter { !it.isNaN() }
        if (real.isEmpty()) {
            drawLine(faint, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 2.dp.toPx(), StrokeCap.Round, PathEffect.dashPathEffect(floatArrayOf(6f, 8f)))
            return@Canvas
        }
        val mx = real.max()
        val mn = real.min()
        val pad = 6.dp.toPx()
        fun at(k: Int, v: Float): Offset {
            val x = if (pts.size == 1) size.width / 2 else pad + k * (size.width - 2 * pad) / (pts.size - 1)
            val t = if (mx == mn) 0.5f else (v - mn) / (mx - mn)
            val y = pad + (if (invert) t else 1 - t) * (size.height - 2 * pad)
            return Offset(x, y)
        }
        val path = Path()
        var started = false
        pts.forEachIndexed { k, v ->
            if (v.isNaN()) { started = false; return@forEachIndexed }
            val p = at(k, v)
            if (!started) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
            started = true
        }
        drawPath(path, color, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        pts.forEachIndexed { k, v -> if (!v.isNaN()) drawCircle(color, 3.dp.toPx(), at(k, v)) }
    }
}

/** Each week's subjects stacked in their colours. */
@Composable
private fun Stacked(weeks: List<Map<String, Int>>, labels: List<String>, color: (String?) -> Color) {
    val tm = rememberTextMeasurer()
    val soft = A.Soft
    val faint = A.Faint
    val all = weeks.flatMap { it.keys }.distinct()
    val colors = all.associateWith { color(it) }
    Canvas(Modifier.fillMaxWidth().height(96.dp)) {
        val labelH = 16.dp.toPx()
        val h = size.height - labelH
        val max = weeks.maxOfOrNull { it.values.sum() }?.coerceAtLeast(60) ?: 60
        val slot = size.width / weeks.size.coerceAtLeast(1)
        val bw = slot * 0.5f
        weeks.forEachIndexed { k, w ->
            val x = k * slot + (slot - bw) / 2
            var y = h
            if (w.isEmpty()) drawRoundRect(faint, Offset(x, h - 4.dp.toPx()), Size(bw, 4.dp.toPx()), CornerRadius(2.dp.toPx()))
            all.forEach { s ->
                val m = w[s] ?: return@forEach
                val sh = h * m / max
                y -= sh
                drawRect(colors[s]!!, Offset(x, y), Size(bw, sh))
            }
            val r = tm.measure(labels[k], TextStyle(fontSize = 10.sp))
            drawText(r, soft, Offset(x + bw / 2 - r.size.width / 2, size.height - r.size.height))
        }
    }
    if (all.isNotEmpty()) {
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            all.take(5).forEach { s ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(7.dp).clip(CircleShape).background(colors[s]!!))
                    Spacer(Modifier.width(4.dp))
                    Small(s)
                }
            }
        }
    }
}

// ------------------------------------------------------------------ Highlights

/**
 * The highlight cards, one at a time like a story: tap the right side for the next, the left to go back, hold to
 * pause, swipe down to skip. Each plays for five seconds; after the last it settles on Week.
 */
@Composable
private fun Story(h: Analytics.Highlights, color: (String?) -> Color, still: Int = -1, onSchedule: () -> Unit, onDone: () -> Unit) {
    val night = AppLook.night
    val cards = buildList {
        add(0)
        if (h.best != null) add(1)
        if (h.words.isNotEmpty()) add(2)
        if (h.weakest != null) add(3)
    }
    var at by remember { mutableIntStateOf(if (still >= 0) still.coerceAtMost(cards.lastIndex) else 0) }
    var paused by remember { mutableStateOf(false) }
    val progress = remember { Animatable(if (still >= 0) 0.5f else 0f) }
    var shown by remember { mutableIntStateOf(-1) }
    LaunchedEffect(at, paused) {
        if (still >= 0) return@LaunchedEffect
        // A new card starts from empty; a pause keeps where it was.
        if (shown != at) { progress.snapTo(0f); shown = at }
        if (paused) return@LaunchedEffect
        progress.animateTo(1f, tween(((1f - progress.value) * CARD_MS).toInt().coerceAtLeast(1), easing = LinearEasing))
        if (at < cards.lastIndex) at++ else onDone()
    }
    val (top, bottom) = when (cards[at]) {
        0 -> if (night) Color(0xFF1F5A45) to Color(0xFF0B2A20) else Color(0xFF3FB98A) to Color(0xFF25805C)
        1 -> if (night) Color(0xFF1D3550) to Color(0xFF0A1626) else Color(0xFF4F7FB0) to Color(0xFF2B4F7E)
        2 -> if (night) Color(0xFF4A2A25) to Color(0xFF1F100D) else Color(0xFFA86A5E) to Color(0xFF6E3B33)
        else -> if (night) Color(0xFF123C43) to Color(0xFF04171C) else Color(0xFF5AB4A6) to Color(0xFF2F7F73)
    }
    BoxWithConstraints(
        Modifier.fillMaxSize().background(Brush.linearGradient(listOf(top, bottom))).testTag("stats-story")
            .pointerInput(cards.size) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    var dy = 0f
                    val held = withTimeoutOrNull(HOLD_MS) {
                        while (true) {
                            val e = awaitPointerEvent()
                            val c = e.changes.first()
                            dy = c.position.y - down.position.y
                            if (!c.pressed) break
                        }
                    } == null
                    if (held) {
                        paused = true
                        while (true) { val e = awaitPointerEvent(); val c = e.changes.first(); dy = c.position.y - down.position.y; if (!c.pressed) break }
                        paused = false
                    }
                    when {
                        dy > 120f -> onDone()
                        held -> Unit
                        down.position.x > size.width / 3f -> if (at < cards.lastIndex) { at++ } else onDone()
                        else -> if (at > 0) at--
                    }
                }
            },
    ) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 20.dp)) {
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                cards.indices.forEach { k ->
                    Box(Modifier.weight(1f).height(3.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.3f))) {
                        val f = when { k < at -> 1f; k == at -> progress.value; else -> 0f }
                        Box(Modifier.fillMaxWidth(f).fillMaxSize().background(Color.White))
                    }
                }
            }
            Spacer(Modifier.weight(0.6f))
            val white = Color.White
            val dim = Color.White.copy(alpha = 0.78f)
            when (cards[at]) {
                0 -> {
                    Text(if (h.month) h.days.first().month.getDisplayName(JTextStyle.FULL, Locale.ENGLISH).lowercase() else "this week", fontSize = 16.sp, color = dim)
                    Text(hm(h.total), style = TabularDigits.copy(fontSize = 54.sp, fontWeight = FontWeight.Light), color = white)
                    val diff = h.total - h.lastTotal
                    Text(if (diff >= 0) "▲ ${hm(diff)}" else "▼ ${hm(-diff)}", fontSize = 16.sp, color = dim)
                    Spacer(Modifier.height(28.dp))
                    Bars(h.minutes, h.lastMinutes, if (h.month) emptyList() else DAY_LETTERS, today = -1, onDark = true, height = 150.dp)
                }
                1 -> {
                    Text("your best hours", fontSize = 16.sp, color = dim)
                    Text("${hourWord(h.best!!)} – ${hourWord(h.best + 2)}", style = TabularDigits.copy(fontSize = 54.sp, fontWeight = FontWeight.Light), color = white)
                    h.bestDeskShare?.let { Text("at the desk ${(it * 100).toInt()}%", fontSize = 16.sp, color = dim) }
                    h.weakest?.let { Spacer(Modifier.height(18.dp)); Text("weakest: ${hourWord(it)} – ${hourWord(it + 1)}", fontSize = 15.sp, color = dim) }
                }
                2 -> {
                    Text("you said most", fontSize = 16.sp, color = dim)
                    Spacer(Modifier.height(14.dp))
                    Words(h.words, color, onDark = true)
                }
                else -> {
                    Text(if (h.month) "for next month" else "for next week", fontSize = 16.sp, color = dim)
                    Spacer(Modifier.height(8.dp))
                    Text("${hourWord(h.weakest!!)} – ${hourWord(h.weakest + 1)} was your weakest hour", fontSize = 24.sp, color = white, lineHeight = 30.sp)
                    Spacer(Modifier.height(22.dp))
                    Row(
                        Modifier.clip(RoundedCornerShape(22.dp)).background(Color.White.copy(alpha = 0.18f)).clickable(onClick = onSchedule)
                            .padding(horizontal = 16.dp, vertical = 11.dp).testTag("story-schedule"),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("▦", fontSize = 16.sp, color = white)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            (h.suggestSubject?.let { "move $it" } ?: "move it") + (h.best?.let { " to ${hourWord(it)}?" } ?: "?"),
                            fontSize = 16.sp, color = white,
                        )
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            Text("⌄", fontSize = 22.sp, color = Color.White.copy(alpha = 0.6f), modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 14.dp))
        }
    }
}

private const val CARD_MS = 5000
private const val HOLD_MS = 350L

// ------------------------------------------------------------------ previews and sample data

/** A believable fortnight for previews and frames: Polity, Maths and History blocks, misses, and nights. */
internal fun sampleAnalytics(
    nowAt: java.time.LocalDateTime = java.time.LocalDateTime.of(2026, 12, 22, 19, 0),
    days: Int = 20,
    zone: ZoneId = ZoneId.of("Asia/Kolkata"),
    grow: Boolean = false,
): Analytics.Input {
    fun ms(d: LocalDate, h: Int, m: Int = 0) = d.atTime(h, m).atZone(zone).toInstant().toEpochMilli()
    val today = nowAt.toLocalDate()
    val blocks = ArrayList<BlockRow>()
    val sessions = ArrayList<SessionRow>()
    val misses = ArrayList<Analytics.Miss>()
    val said = mapOf(
        "Polity" to listOf("polity articles", "polity revision", "articles of the constitution", "fundamental rights revision"),
        "Maths" to listOf("probability", "integration problems", "probability questions"),
        "History" to listOf("akbar and the mughals", "mughals dates", "akbar notes"),
    )
    for (back in 0..days) {
        val d = today.minusDays(back.toLong())
        if (back % 7 == 5) continue // one quiet day a week
        val plan = listOf(Triple(9, 4, "Polity"), Triple(14, 2, "Maths"), Triple(19, 2, "History"))
        plan.forEachIndexed { pi, (h, n, subj) ->
            if (back == 0 && h >= 19) return@forEachIndexed
            val id = "b$back-$pi"
            // With [grow], the further back, the more was missed, so the months show the progress.
            val slack = if (grow) (back / 20).coerceAtMost(3) else 0
            val missed = (if ((back + pi) % 4 == 3) 1 else 0) + (if ((back * 7 + pi * 3) % 5 < slack) 1 else 0)
            val done = (n - missed).coerceAtLeast(if (grow && back > 70 && (back + pi) % 3 == 0) 0 else 1)
            val start = ms(d, h, if (pi == 1) 0 else 5 * (back % 3))
            blocks += BlockRow(id, null, BlockType.FOCUS.name, d.toString(), "MORNING", n * 30, n, done,
                when (done) { n -> BlockStatus.COMPLETED.name; 0 -> BlockStatus.MISSED.name; else -> BlockStatus.PARTIAL.name }, null, start, start + n * 1_800_000L, zone.id, 1_800_000L, schemaVersion = 1, ruleVersion = 1)
            repeat(done) { k ->
                val text = said.getValue(subj)[(back + k) % said.getValue(subj).size]
                sessions += SessionRow(id, k, if ((back + k) % 9 == 4) null else subj, text, cameraVerified = (back + k) % 6 != 2, responseLatencyMs = null,
                    coinsAwarded = 10, completedAtUtc = start + (k + 1) * 1_800_000L, schemaVersion = 1, ruleVersion = 1)
            }
            if (done < n) misses += Analytics.Miss(start + done * 1_800_000L, start + n * 1_800_000L, yes = false)
        }
        val bed = ms(d.minusDays(1), 23, (back * 7) % 50)
        val up = ms(d, 6, 30 + back % 4)
        blocks += BlockRow("s$back", null, BlockType.SLEEP_WAKE.name, d.minusDays(1).toString(), "NIGHT", 450, 1, 1, BlockStatus.COMPLETED.name,
            "PUSHUPS_DONE", bed, up, zone.id, up - bed, wakeDelaySeconds = 60 * (3 + back % 6), schemaVersion = 1, ruleVersion = 1)
    }
    val plan = listOf(
        PlanItem("p1", BlockType.FOCUS.name, 9 * 60, 120, false, 0, "Polity"),
        PlanItem("p2", BlockType.FOCUS.name, 14 * 60, 60, false, 0, "Maths"),
        PlanItem("p3", BlockType.FOCUS.name, 19 * 60, 60, false, 0, "History"),
    )
    return Analytics.Input(blocks, sessions, misses, plan, zone, nowAt.atZone(zone).toInstant().toEpochMilli())
}

/** Photos for the sample days: one every 12 to 20 minutes through each focus block that was studied. */
internal fun samplePhotos(i: Analytics.Input): Map<LocalDate, List<DeskPhotos.Photo>> {
    val out = ArrayList<DeskPhotos.Photo>()
    i.blocks.filter { it.blockType == BlockType.FOCUS.name && it.completedSessions > 0 }.forEach { b ->
        var t = b.startedAtUtc + 60_000L
        val end = b.startedAtUtc + b.completedSessions * 1_800_000L
        var k = 0
        while (t < end && t <= i.now) {
            out += DeskPhotos.Photo(t, if ((b.clientEventId.hashCode() + k).mod(9) == 4) "no" else "yes", b.clientEventId, null, null)
            t += (12 + (k * 5 + (b.startedAtUtc / 60_000L).toInt()).mod(9)) * 60_000L
            k++
        }
    }
    return out.groupBy { Instant.ofEpochMilli(it.timeMs).atZone(i.zone).toLocalDate() }
}

internal val sampleColors = mapOf("Polity" to Color(0xFF5B8FB9), "Maths" to Color(0xFFE0B23D), "History" to Color(0xFFC9776B))

@Preview(widthDp = 220, heightDp = 60)
@Composable
private fun SampleChipPreview() {
    Row(Modifier.background(Bamboo.Paper).padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        SampleChip(false, {})
        SampleChip(true, {})
    }
}

@Preview(widthDp = 400, heightDp = 1300)
@Composable
private fun AnalyticsDayPreview() = AnalyticsContent(sampleAnalytics(), sampleColors, menu = {})

@Preview(widthDp = 400, heightDp = 1300)
@Composable
private fun AnalyticsWeekPreview() = AnalyticsContent(sampleAnalytics(), sampleColors, menu = {}, startTab = 1)

@Preview(widthDp = 400, heightDp = 1300)
@Composable
private fun AnalyticsMonthPreview() = AnalyticsContent(sampleAnalytics(), sampleColors, menu = {}, startTab = 2)

/** Round 15: the photo calendar, its photos showing. */
@Preview(widthDp = 400, heightDp = 860)
@Composable
private fun AnalyticsMonthPhotosPreview() {
    val i = sampleAnalytics()
    CompositionLocalProvider(LocalSamplePhotos provides true) {
        AnalyticsContent(i, sampleColors, menu = {}, startTab = 2, photos = samplePhotos(i), startPhotos = true)
    }
}

/** A day of the photo calendar opened: its photos on the half hours. */
@Preview(widthDp = 400, heightDp = 860)
@Composable
private fun AnalyticsMonthSheetPreview() {
    val i = sampleAnalytics()
    CompositionLocalProvider(LocalSamplePhotos provides true) {
        AnalyticsContent(i, sampleColors, menu = {}, startTab = 2, photos = samplePhotos(i), startPhotos = true, startSheet = LocalDate.of(2026, 12, 21))
    }
}

/** No photos yet: the month plays what it will keep (held still on its sixth day). */
@Preview(widthDp = 400, heightDp = 860)
@Composable
private fun AnalyticsMonthPhotosEmptyPreview() =
    AnalyticsContent(sampleAnalytics(), sampleColors, menu = {}, startTab = 2, startPhotos = true, emptyStill = 5)

/** The lower half of each tab (frames show one screen at a time). */
@Preview(widthDp = 400, heightDp = 860)
@Composable
private fun AnalyticsDayLowerPreview() = AnalyticsContent(sampleAnalytics(), sampleColors, menu = {}, startScroll = 100_000)

@Preview(widthDp = 400, heightDp = 860)
@Composable
private fun AnalyticsWeekLowerPreview() = AnalyticsContent(sampleAnalytics(), sampleColors, menu = {}, startTab = 1, startScroll = 100_000)

@Preview(widthDp = 400, heightDp = 860)
@Composable
private fun AnalyticsMonthLowerPreview() = AnalyticsContent(sampleAnalytics(), sampleColors, menu = {}, startTab = 2, startScroll = 100_000)

@Preview(widthDp = 400, heightDp = 900)
@Composable
private fun AnalyticsEmptyPreview() =
    AnalyticsContent(Analytics.Input(emptyList(), emptyList(), emptyList(), emptyList(), ZoneId.of("Asia/Kolkata"), 1797961992127L), emptyMap(), menu = {})

@Preview(widthDp = 400, heightDp = 860)
@Composable
private fun AnalyticsStoryPreview() =
    AnalyticsContent(sampleAnalytics(java.time.LocalDateTime.of(2026, 12, 27, 19, 0)), sampleColors, menu = {}, startTab = 1, startStory = true, storyStill = 0)

@Preview(widthDp = 400, heightDp = 860)
@Composable
private fun AnalyticsStorySuggestPreview() =
    AnalyticsContent(sampleAnalytics(java.time.LocalDateTime.of(2026, 12, 27, 19, 0)), sampleColors, menu = {}, startTab = 1, startStory = true, storyStill = 3)

@Preview(widthDp = 400, heightDp = 200)
@Composable
private fun RingPreview() {
    Row(Modifier.background(Bamboo.Card).padding(16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Ring(0.86f, 88.dp); Ring(null, 88.dp); Ring(null, 88.dp, sprout = true)
    }
}
