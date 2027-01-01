package com.riziuzi.bamboo.ui.analytics

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.drawText
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.riziuzi.bamboo.core.Analytics
import com.riziuzi.bamboo.core.Stories
import com.riziuzi.bamboo.core.Stories.Cadence
import com.riziuzi.bamboo.core.Stories.Card
import com.riziuzi.bamboo.desk.DeskPhotos
import com.riziuzi.bamboo.ui.AppLook
import com.riziuzi.bamboo.ui.Bamboo
import com.riziuzi.bamboo.ui.DeskPhotoImage
import com.riziuzi.bamboo.ui.LocalSamplePhotos
import com.riziuzi.bamboo.ui.MORNING
import com.riziuzi.bamboo.ui.TabularDigits
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle as JTextStyle
import java.util.Locale

/*
 * Round 15 (your notes): every story behind one button at the very top of Habit Analytics, where the three bars
 * were. Round 16 (your note: no list in between): tap it and the cards play at once, as one reel ([Stories.reel]):
 * the stories that have just come, the biggest first, then a card for each one still to come, saying when.
 */

private fun month(d: LocalDate, style: JTextStyle = JTextStyle.SHORT) = d.month.getDisplayName(style, Locale.ENGLISH)

/** What the stories need to know about the photos: days with a desk photo, and the morning photo's time each day. */
internal fun storyPhotos(photos: Map<LocalDate, List<DeskPhotos.Photo>>, zone: ZoneId, sample: Boolean): Stories.Photos {
    val desk = photos.filterValues { ps -> ps.any { it.result != MORNING && (it.file != null || sample) } }.keys
    val mornings = photos.mapNotNull { (d, ps) ->
        ps.filter { it.result == MORNING }.minByOrNull { it.timeMs }?.let { p ->
            val t = Instant.ofEpochMilli(p.timeMs).atZone(zone)
            d to t.hour * 60 + t.minute
        }
    }.toMap()
    return Stories.Photos(desk, mornings)
}

/** What a story covers, on top of its pages: "Tuesday, 22 December", "Week, 14 – 20 Dec", "December 2026", "2026". */
internal fun storyTitle(s: Stories.Story): String = when (s.cadence) {
    Cadence.DAY -> "${s.from.dayOfWeek.getDisplayName(JTextStyle.FULL, Locale.ENGLISH)}, ${s.from.dayOfMonth} ${month(s.from, JTextStyle.FULL)}"
    Cadence.WEEK -> "Week, ${spanLabel(s)}"
    Cadence.MONTH -> "${month(s.from, JTextStyle.FULL)} ${s.from.year}"
    Cadence.YEAR -> "${s.from.year}"
}

/** Two hours of the day: "3 – 5 pm", "11 am – 1 pm". */
internal fun hourSpan(a: Int, b: Int): String {
    fun half(h: Int) = if (h % 24 < 12) "am" else "pm"
    return if (half(a) == half(b)) "${hourWord(a)} – ${hourWord(b)} ${half(b)}" else "${hourWord(a)} ${half(a)} – ${hourWord(b)} ${half(b)}"
}
private fun hourOne(h: Int) = "${hourWord(h)} ${if (h % 24 < 12) "am" else "pm"}"
private fun clockOf(m: Int) = "${hourWord(m / 60)}:${(m % 60).toString().padStart(2, '0')} ${if (m / 60 % 24 < 12) "am" else "pm"}"

/** The span a story covers, in words: "Tue 22 Dec", "14 – 20 Dec", "December", "2026". */
internal fun spanLabel(s: Stories.Story): String = when (s.cadence) {
    Cadence.DAY -> "${s.from.dayOfWeek.getDisplayName(JTextStyle.SHORT, Locale.ENGLISH)} ${s.from.dayOfMonth} ${month(s.from)}"
    Cadence.WEEK -> if (s.from.month == s.to.month) "${s.from.dayOfMonth} – ${s.to.dayOfMonth} ${month(s.to)}"
    else "${s.from.dayOfMonth} ${month(s.from)} – ${s.to.dayOfMonth} ${month(s.to)}"
    Cadence.MONTH -> month(s.from, JTextStyle.FULL)
    Cadence.YEAR -> "${s.from.year}"
}

/** The four story colours (the same as the cards'): green, blue, warm brown, teal. */
private fun palette(k: Int, night: Boolean): Pair<Color, Color> = when (k) {
    0 -> if (night) Color(0xFF1F5A45) to Color(0xFF0B2A20) else Color(0xFF3FB98A) to Color(0xFF25805C)
    1 -> if (night) Color(0xFF1D3550) to Color(0xFF0A1626) else Color(0xFF4F7FB0) to Color(0xFF2B4F7E)
    2 -> if (night) Color(0xFF4A2A25) to Color(0xFF1F100D) else Color(0xFFA86A5E) to Color(0xFF6E3B33)
    else -> if (night) Color(0xFF123C43) to Color(0xFF04171C) else Color(0xFF5AB4A6) to Color(0xFF2F7F73)
}

// ------------------------------------------------------------------ the button at the top

/** The stories button where the three bars were. Green with a ring when a story you haven't seen has come. */
@Composable
internal fun StoriesButton(fresh: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val night = AppLook.night
    val (top, bottom) = palette(0, night)
    val shape = RoundedCornerShape(20.dp)
    Row(
        modifier.height(38.dp).clip(shape)
            .background(if (fresh) Brush.linearGradient(listOf(top, bottom)) else SolidColor(Bamboo.Card))
            .let { if (fresh) it else it.border(1.dp, Bamboo.InkSoft.copy(alpha = 0.22f), shape) }
            .clickable(onClick = onClick).padding(start = 5.dp, end = 14.dp).testTag("stats-stories"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(28.dp).clip(CircleShape).background(if (fresh) Color.White.copy(alpha = 0.24f) else Bamboo.Emerald.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Text("▶", fontSize = 11.sp, color = if (fresh) Color.White else Bamboo.Emerald, modifier = Modifier.padding(start = 2.dp))
        }
        Spacer(Modifier.width(8.dp))
        Text("Stories", fontSize = 15.sp, fontWeight = FontWeight.Medium, color = if (fresh) Color.White else Bamboo.Ink)
    }
}

// ------------------------------------------------------------------ the player

private fun paletteOf(c: Card): Int = when (c) {
    is Card.Tonight, is Card.WeekTotal, is Card.MonthTotal, is Card.Grew, is Card.YearTotal, is Card.ThenNow -> 0
    is Card.Best, is Card.Came, is Card.BestWeek, is Card.EveryDay, is Card.FirstLast -> 1
    is Card.Words, is Card.Photos, is Card.BestMonth -> 2
    is Card.Change, is Card.Subjects, is Card.Mornings -> 3
    is Card.Coming -> 3
}

/**
 * The stories as one reel, card after card: five seconds each. Round 17 (your note): the bars on top are every card
 * of the reel, one line for all the stories, not one story's. Tap the
 * right of the screen for the next card (past a story's last, the next story), the left for the one before, hold to
 * pause, slide down to leave. [still] (frames) stops on that card of story [stillStory].
 */
@Composable
internal fun StoryPlayer(
    reel: List<Stories.Story>,
    photos: Map<LocalDate, List<DeskPhotos.Photo>>,
    color: (String?) -> Color,
    now: Long = System.currentTimeMillis(),
    zone: ZoneId = ZoneId.systemDefault(),
    still: Int = -1,
    stillStory: Int = 0,
    onSeen: (Stories.Story) -> Unit = {},
    onSchedule: () -> Unit,
    onDone: () -> Unit,
) {
    val night = AppLook.night
    var si by remember { mutableIntStateOf(if (still >= 0) stillStory.coerceIn(0, reel.lastIndex) else 0) }
    val story = reel[si]
    val cards = story.cards
    var at by remember { mutableIntStateOf(if (still >= 0) still.coerceAtMost(reel[si].cards.lastIndex) else 0) }
    var paused by remember { mutableStateOf(false) }
    val progress = remember { Animatable(if (still >= 0) 0.5f else 0f) }
    var shown by remember { mutableStateOf(-1 to -1) }
    fun next() {
        when {
            at < cards.lastIndex -> at++
            si < reel.lastIndex -> { onSeen(story); si++; at = 0 }
            else -> { onSeen(story); onDone() }
        }
    }
    fun back() {
        when {
            at > 0 -> at--
            si > 0 -> { si--; at = reel[si].cards.lastIndex }
        }
    }
    LaunchedEffect(si, at, paused) {
        if (still >= 0) return@LaunchedEffect
        if (shown != si to at) { progress.snapTo(0f); shown = si to at }
        if (paused) return@LaunchedEffect
        progress.animateTo(1f, tween(((1f - progress.value) * STORY_CARD_MS).toInt().coerceAtLeast(1), easing = LinearEasing))
        next()
    }
    val card = cards[at]
    val (top, bottom) = palette(paletteOf(card), night)
    BoxWithConstraints(
        Modifier.fillMaxSize().background(Brush.linearGradient(listOf(top, bottom))).testTag("stats-story")
            .pointerInput(cards.size) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    var dy = 0f
                    val held = withTimeoutOrNull(STORY_HOLD_MS) {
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
                        down.position.x > size.width / 3f -> next()
                        else -> back()
                    }
                }
            },
    ) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 20.dp)) {
            Spacer(Modifier.height(12.dp))
            val total = reel.sumOf { it.cards.size }
            val here = (0 until si).sumOf { reel[it].cards.size } + at
            Row(horizontalArrangement = Arrangement.spacedBy(if (total > 12) 3.dp else 4.dp), modifier = Modifier.testTag("story-bars")) {
                (0 until total).forEach { k ->
                    Box(Modifier.weight(1f).height(3.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.3f)).testTag("story-bar")) {
                        // Read while drawing only: read any earlier, the whole page would be built again in every frame.
                        Canvas(Modifier.fillMaxSize()) {
                            val f = when { k < here -> 1f; k == here -> progress.value; else -> 0f }
                            if (f > 0f) drawRect(Color.White, size = Size(size.width * f, size.height))
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                storyTitle(story),
                fontSize = 14.sp, color = Color.White.copy(alpha = 0.78f),
                modifier = Modifier.testTag("story-span"),
            )
            Spacer(Modifier.weight(0.6f))
            // Every page comes in from below, softly.
            val enter = remember(si, at) { Animatable(if (still >= 0) 1f else 0f) }
            LaunchedEffect(enter) { enter.animateTo(1f, tween(420, easing = androidx.compose.animation.core.FastOutSlowInEasing)) }
            Column(Modifier.fillMaxWidth().graphicsLayer { alpha = enter.value; translationY = (1f - enter.value) * 28.dp.toPx() }.testTag("story-card-${card.javaClass.simpleName}")) { CardBody(card, story, photos, color, onSchedule, now, zone) }
            // A friend under the card, in whatever room it leaves.
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val room = minOf(maxHeight - 12.dp, 150.dp)
                val pal = friendOf(card)
                if (pal != null && room >= 90.dp) com.riziuzi.bamboo.ui.Friend(pal, Modifier.align(Alignment.BottomEnd).size(room))
            }
            Text("⌄", fontSize = 22.sp, color = Color.White.copy(alpha = 0.6f), modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 14.dp))
        }
    }
}

/** Who stands under a card: the one whose work it is. */
private fun friendOf(card: Card): com.riziuzi.bamboo.ui.Pal? = when (card) {
    is Card.Best, is Card.BestWeek, is Card.BestMonth -> com.riziuzi.bamboo.ui.Pal.KON_LEAD
    is Card.Mornings -> com.riziuzi.bamboo.ui.Pal.TOKI_JOYFUL
    is Card.Words, is Card.FirstLast -> com.riziuzi.bamboo.ui.Pal.PAN_READ
    is Card.Change -> com.riziuzi.bamboo.ui.Pal.PAN_THINK
    is Card.Subjects -> com.riziuzi.bamboo.ui.Pal.YUZU_TEA
    is Card.Photos, is Card.EveryDay -> com.riziuzi.bamboo.ui.Pal.PAN_LOVE
    is Card.Coming -> com.riziuzi.bamboo.ui.Pal.PAN_TEA
    is Card.Tonight -> if (card.minutes > 0) com.riziuzi.bamboo.ui.Pal.PAN_CHEER else com.riziuzi.bamboo.ui.Pal.PAN_LOOK
    is Card.Grew, is Card.ThenNow -> com.riziuzi.bamboo.ui.Pal.PAN_LOVE
    is Card.WeekTotal, is Card.MonthTotal, is Card.YearTotal, is Card.Came -> com.riziuzi.bamboo.ui.Pal.PAN_CHEER
}

private const val STORY_CARD_MS = 5000
private const val STORY_HOLD_MS = 350L

private val White = Color.White
private val Dim = Color.White.copy(alpha = 0.78f)

@Composable private fun Label(s: String) = Text(s, fontSize = 16.sp, color = Dim)
@Composable private fun Big(s: String) = Text(s, style = TabularDigits.copy(fontSize = 54.sp, fontWeight = FontWeight.Light), color = White)
@Composable private fun Mid(s: String) = Text(s, fontSize = 30.sp, color = White, lineHeight = 36.sp)
@Composable private fun Small(s: String) = Text(s, fontSize = 15.sp, color = Dim, lineHeight = 20.sp)

private fun hours(min: Int) = if (min >= 600) "${min / 60} h" else hm(min)

@Composable
private fun ColumnScope.CardBody(
    card: Card, story: Stories.Story, photos: Map<LocalDate, List<DeskPhotos.Photo>>, color: (String?) -> Color, onSchedule: () -> Unit,
    now: Long, zone: ZoneId,
) {
    val month = story.cadence == Cadence.MONTH
    when (card) {
        is Card.Coming -> NothingYet(onSchedule)
        is Card.Tonight -> {
            val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
            Label(when (story.from) { today -> "Study time today"; today.minusDays(1) -> "Study time yesterday"; else -> "Study time" })
            Big(hm(card.minutes))
            Spacer(Modifier.height(22.dp))
            HalfHours(card.strip)
            Spacer(Modifier.height(16.dp))
            if (card.coins > 0) Small("Coins earned: ${card.coins}")
            if (card.missed > 0) Small("Unanswered check-ins: ${card.missed}")
        }
        is Card.WeekTotal -> {
            Label("Study time this week")
            Big(hm(card.minutes.sum()))
            val diff = card.minutes.sum() - card.last.sum()
            // Without any study in the week before there is nothing to compare with.
            if (card.last.sum() > 0) Small(if (diff >= 0) "▲ ${hm(diff)} more than last week" else "▼ ${hm(-diff)} less than last week")
            Spacer(Modifier.height(28.dp))
            Bars(card.minutes, card.last, DAY_LETTERS, today = -1, onDark = true, height = 150.dp)
        }
        is Card.Best -> {
            Label("Most productive time")
            Mid(hourSpan(card.best, card.best + 2))
            card.weakest?.let { Spacer(Modifier.height(24.dp)); Label("Least productive time"); Mid(hourSpan(it, it + 1)) }
            card.deskShare?.takeIf { it > 0f }?.let { Spacer(Modifier.height(24.dp)); Small("In the check-in photo: ${(it * 100).toInt()}%") }
        }
        is Card.Words -> {
            Label("Topics named most often")
            Spacer(Modifier.height(14.dp))
            Words(card.words, color, onDark = true)
        }
        is Card.Change -> {
            Label(if (card.month) "Recommendation for next month" else "Recommendation for next week")
            Spacer(Modifier.height(8.dp))
            Text("You study least from ${hourSpan(card.weakest, card.weakest + 1)}.", fontSize = 24.sp, color = White, lineHeight = 30.sp)
            Spacer(Modifier.height(22.dp))
            Row(
                Modifier.clip(RoundedCornerShape(22.dp)).background(Color.White.copy(alpha = 0.18f)).clickable(onClick = onSchedule)
                    .padding(horizontal = 16.dp, vertical = 11.dp).testTag("story-schedule"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("▦", fontSize = 16.sp, color = White)
                Spacer(Modifier.width(10.dp))
                Text((card.subject?.let { "Move $it" } ?: "Move this block") + (card.best?.let { " to ${hourOne(it)}" } ?: ""), fontSize = 16.sp, color = White)
            }
        }
        is Card.Came -> {
            Label("Days studied")
            Big("${card.on.count { it }} of ${card.on.size}")
            Spacer(Modifier.height(20.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                card.on.forEachIndexed { k, on ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Canvas(Modifier.size(34.dp)) {
                            if (on) drawCircle(White, size.minDimension / 2f)
                            else drawCircle(White.copy(alpha = 0.5f), size.minDimension / 2f - 1.dp.toPx(), style = androidx.compose.ui.graphics.drawscope.Stroke(1.6f.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))))
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(DAY_LETTERS[k % 7], fontSize = 13.sp, color = Dim)
                    }
                }
            }
            if (card.run > 1) { Spacer(Modifier.height(20.dp)); Small("Current streak: ${card.run} days") }
        }
        is Card.Subjects -> {
            Label("Study time by subject")
            Mid(card.rows.first().first)
            Spacer(Modifier.height(22.dp))
            val most = card.rows.first().second.coerceAtLeast(1)
            card.rows.forEach { (name, m) ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(name, fontSize = 16.sp, color = White, modifier = Modifier.weight(1f))
                    Text(hours(m), style = TabularDigits.copy(fontSize = 15.sp), color = Dim)
                }
                Spacer(Modifier.height(6.dp))
                Box(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)).background(White.copy(alpha = 0.22f))) {
                    Box(Modifier.fillMaxWidth(m / most.toFloat()).fillMaxSize().clip(RoundedCornerShape(5.dp)).background(White))
                }
                Spacer(Modifier.height(14.dp))
            }
        }
        is Card.Photos -> {
            Label("Your check-in photos")
            Spacer(Modifier.height(16.dp))
            val cols = if (card.cadence == Cadence.YEAR) 4 else 7
            val days: List<LocalDate?> = when (card.cadence) {
                Cadence.WEEK -> (0..6).map { story.from.plusDays(it.toLong()) }
                Cadence.MONTH -> (1..story.from.lengthOfMonth()).map { story.from.withDayOfMonth(it) }
                else -> card.days
            }
            PhotoGrid(days, cols, photos, label = { d ->
                when (card.cadence) { Cadence.WEEK -> DAY_LETTERS[d.dayOfWeek.value - 1]; Cadence.YEAR -> month(d); else -> null }
            })
        }
        is Card.MonthTotal -> {
            Label("Study time in ${month(card.month.atDay(1), JTextStyle.FULL)}")
            Big(hours(card.minutes.sum()))
            val diff = card.minutes.sum() - card.lastTotal
            val prev = month(card.month.minusMonths(1).atDay(1), JTextStyle.FULL)
            if (card.lastTotal > 0) Small(if (diff >= 0) "▲ ${hours(diff)} more than in $prev" else "▼ ${hours(-diff)} less than in $prev")
            Spacer(Modifier.height(20.dp))
            MonthHeat(card)
        }
        is Card.BestWeek -> {
            Label("Best week")
            val (a, b) = card.spans[card.best]
            Mid(if (a == b) "${a.dayOfMonth} ${month(a)}" else "${a.dayOfMonth} – ${b.dayOfMonth} ${month(b)}")
            Spacer(Modifier.height(18.dp))
            WeekPoints(card)
            Spacer(Modifier.height(12.dp))
            Small("Average per day: %.1f h".format(card.perDay[card.best]))
        }
        is Card.Grew -> {
            Label("Blocks completed")
            Big("${card.joints}")
            Spacer(Modifier.height(16.dp))
            Culms(listOf(card.joints + card.before.coerceAtMost(4)), highlight = card.joints, Modifier.fillMaxWidth().height(220.dp))
        }
        is Card.Mornings -> {
            Label("Usual wake-up time")
            val mid = card.minutes.sorted()[card.minutes.size / 2]
            Mid(clockOf(mid))
            Spacer(Modifier.height(16.dp))
            PhotoGrid(card.days.takeLast(12), 4, photos, morning = true, label = { d ->
                val k = card.days.indexOf(d); clockOf(card.minutes[k])
            })
        }
        is Card.YearTotal -> {
            Label("Study time in ${card.year}")
            Big("${card.months.sum() / 60} h")
            Spacer(Modifier.height(22.dp))
            Bars(card.months, emptyList(), listOf("J", "F", "M", "A", "M", "J", "J", "A", "S", "O", "N", "D"), today = -1, onDark = true, height = 140.dp)
            Spacer(Modifier.height(14.dp))
            Small("Average per day: ${hm(card.months.sum() / 365)}")
        }
        is Card.EveryDay -> {
            Label("Days studied in ${card.year}")
            Mid("${card.minutes.count { it > 0 }} of ${card.minutes.size}")
            Spacer(Modifier.height(18.dp))
            YearGrid(card)
        }
        is Card.BestMonth -> {
            Label("Best month")
            Mid("${month(card.month.atDay(1), JTextStyle.FULL)}, ${hours(card.minutes)}")
            if (card.run > 0 && card.runFrom != null && card.runTo != null) {
                Spacer(Modifier.height(30.dp))
                Label("Longest streak")
                Mid("${card.run} day${if (card.run == 1) "" else "s"}")
                Small("${card.runFrom.dayOfMonth} ${month(card.runFrom)} – ${card.runTo.dayOfMonth} ${month(card.runTo)}")
            }
        }
        is Card.FirstLast -> {
            Label("First answer of the year")
            Text("“${card.first}”", fontSize = 24.sp, color = White, lineHeight = 30.sp)
            Spacer(Modifier.height(28.dp))
            Label("Last answer of the year")
            Text("“${card.last}”", fontSize = 24.sp, color = White, lineHeight = 30.sp)
        }
        is Card.ThenNow -> {
            Label("Blocks completed")
            Mid("January and December")
            Spacer(Modifier.height(16.dp))
            Culms(listOf(card.then, card.now), highlight = -1, Modifier.fillMaxWidth().height(240.dp))
            Row(Modifier.fillMaxWidth()) {
                Text("${card.then} blocks", fontSize = 13.sp, color = Dim, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                Text("${card.now} blocks", fontSize = 13.sp, color = Dim, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
            }
        }
    }
}

/** The day's half hours, 6 am to midnight, twelve to a row: filled studied, dashed red-ish unanswered. */
@Composable
private fun HalfHours(strip: List<Analytics.Cell>) {
    Canvas(Modifier.fillMaxWidth().aspectRatio(12f / 3.2f)) {
        val gap = 5.dp.toPx()
        val s = (size.width - gap * 11) / 12f
        strip.forEachIndexed { k, c ->
            val o = Offset((k % 12) * (s + gap), (k / 12) * (s + gap))
            val r = CornerRadius(s * 0.22f)
            when (c) {
                Analytics.Cell.STUDIED -> drawRoundRect(White, o, Size(s, s), r)
                Analytics.Cell.NO_ANSWER -> drawRoundRect(White.copy(alpha = 0.55f), o, Size(s, s), r, style = androidx.compose.ui.graphics.drawscope.Stroke(1.6f.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx()))))
                Analytics.Cell.NOT -> drawRoundRect(White.copy(alpha = 0.28f), o, Size(s, s), r)
                else -> drawRoundRect(White.copy(alpha = 0.1f), o, Size(s, s), r)
            }
        }
    }
}

/** The month as a calendar, each day as light as it was full. */
@Composable
private fun MonthHeat(card: Card.MonthTotal) {
    val first = card.month.atDay(1).dayOfWeek.value - 1
    val rows = (first + card.minutes.size + 6) / 7
    val most = card.minutes.maxOrNull()?.coerceAtLeast(1) ?: 1
    Canvas(Modifier.fillMaxWidth().aspectRatio(7f / (rows * 0.8f))) {
        val gap = 6.dp.toPx()
        val w = (size.width - gap * 6) / 7f
        val h = (size.height - gap * (rows - 1)) / rows
        card.minutes.forEachIndexed { d, m ->
            val k = first + d
            val a = if (m == 0) 0.16f else 0.35f + 0.65f * m / most
            drawRoundRect(White.copy(alpha = a), Offset((k % 7) * (w + gap), (k / 7) * (h + gap)), Size(w, h), CornerRadius(6.dp.toPx()))
        }
    }
}

/** Hours a day in each week, the best one big. */
@Composable
private fun WeekPoints(card: Card.BestWeek) {
    val tm = androidx.compose.ui.text.rememberTextMeasurer()
    Canvas(Modifier.fillMaxWidth().height(150.dp)) {
        val n = card.perDay.size
        val most = card.perDay.maxOrNull()?.coerceAtLeast(0.1f) ?: 1f
        val xs = (0 until n).map { if (n == 1) size.width / 2f else 24.dp.toPx() + it * (size.width - 48.dp.toPx()) / (n - 1) }
        val ys = card.perDay.map { 30.dp.toPx() + (1f - it / most) * (size.height - 70.dp.toPx()) }
        for (k in 1 until n) drawLine(White.copy(alpha = 0.75f), Offset(xs[k - 1], ys[k - 1]), Offset(xs[k], ys[k]), 3.dp.toPx(), StrokeCap.Round)
        for (k in 0 until n) {
            drawCircle(White, if (k == card.best) 9.dp.toPx() else 5.dp.toPx(), Offset(xs[k], ys[k]))
            val t = tm.measure("%.1f h".format(card.perDay[k]), androidx.compose.ui.text.TextStyle(fontSize = 13.sp, color = White.copy(alpha = if (k == card.best) 1f else 0.7f)))
            drawText(t, topLeft = Offset(xs[k] - t.size.width / 2f, ys[k] - 16.dp.toPx() - t.size.height))
            val (a, b) = card.spans[k]
            val l = tm.measure(if (a == b) "${a.dayOfMonth}" else "${a.dayOfMonth}–${b.dayOfMonth}", androidx.compose.ui.text.TextStyle(fontSize = 12.sp, color = White.copy(alpha = 0.7f)))
            drawText(l, topLeft = Offset(xs[k] - l.size.width / 2f, size.height - l.size.height))
        }
    }
}

/** Every day of the year: a column a week, as light as the day was full. */
@Composable
private fun YearGrid(card: Card.EveryDay) {
    val first = LocalDate.of(card.year, 1, 1).dayOfWeek.value - 1
    val cols = (first + card.minutes.size + 6) / 7
    val most = card.minutes.maxOrNull()?.coerceAtLeast(1) ?: 1
    Canvas(Modifier.fillMaxWidth().aspectRatio(cols / 7f)) {
        val step = size.width / cols
        val s = step * 0.8f
        card.minutes.forEachIndexed { d, m ->
            val k = first + d
            val a = if (m == 0) 0.14f else 0.3f + 0.7f * m / most
            drawRoundRect(White.copy(alpha = a), Offset((k / 7) * step, (k % 7) * step), Size(s, s), CornerRadius(s * 0.2f))
        }
    }
}

/** Bamboo culms side by side, a joint for each block; [highlight] new joints at the top glow. */
@Composable
private fun Culms(joints: List<Int>, highlight: Int, modifier: Modifier) {
    Canvas(modifier) {
        val n = joints.size
        val most = joints.maxOrNull()?.coerceAtLeast(1) ?: 1
        val ground = size.height - 4.dp.toPx()
        drawLine(White.copy(alpha = 0.4f), Offset(0f, ground), Offset(size.width, ground), 2.dp.toPx())
        joints.forEachIndexed { k, j ->
            val x = size.width * (k + 0.5f) / n
            val shown = j.coerceAtMost(16)
            val seg = (ground - 12.dp.toPx()) / maxOf(most.coerceAtMost(16), 4)
            val topY = ground - shown * seg
            drawLine(White, Offset(x, ground), Offset(x, topY), 9.dp.toPx(), StrokeCap.Round)
            for (s in 1..shown) {
                val y = ground - s * seg
                val fresh = highlight > 0 && s > shown - highlight
                drawLine(if (fresh) Color(0xFFFFE2A6) else White.copy(alpha = 0.55f), Offset(x - 8.dp.toPx(), y), Offset(x + 8.dp.toPx(), y), 2.5f.dp.toPx(), StrokeCap.Round)
                if (s % 2 == 0) {
                    val side = if (s % 4 == 0) 1f else -1f
                    val p = androidx.compose.ui.graphics.Path().apply {
                        moveTo(x, y)
                        quadraticTo(x + side * 30.dp.toPx(), y - 12.dp.toPx(), x + side * 46.dp.toPx(), y - 4.dp.toPx())
                    }
                    drawPath(p, White, style = androidx.compose.ui.graphics.drawscope.Stroke(4.dp.toPx(), cap = StrokeCap.Round))
                }
            }
        }
    }
}

/** Photos in a grid, one a day (the middle one of the day, a morning's for [morning]); a faint square without one. */
@Composable
private fun PhotoGrid(days: List<LocalDate?>, cols: Int, photos: Map<LocalDate, List<DeskPhotos.Photo>>, morning: Boolean = false, label: (LocalDate) -> String?) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        days.chunked(cols).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { d ->
                    val p = d?.let { day ->
                        val ps = photos[day].orEmpty().filter { if (morning) it.result == MORNING else it.result != MORNING }
                        ps.filter { it.result == "yes" || morning }.let { if (it.isEmpty()) ps else it }.sortedBy { it.timeMs }.let { it.getOrNull(it.size / 2) }
                    }
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.fillMaxWidth().aspectRatio(0.8f).clip(RoundedCornerShape(6.dp)).background(White.copy(alpha = 0.12f))) {
                            if (p != null) DeskPhotoImage(p, Modifier.fillMaxSize(), sample = 8)
                        }
                        d?.let { label(it) }?.let { Text(it, fontSize = 11.sp, color = Dim, modifier = Modifier.padding(top = 3.dp)) }
                    }
                }
                repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** Nothing was studied yet: what brings the first summary, and the way to the plan. */
@Composable
private fun NothingYet(onSchedule: () -> Unit) {
    Mid("No study recorded yet")
    Spacer(Modifier.height(10.dp))
    Small("Complete one block to see your first summary.")
    Spacer(Modifier.height(24.dp))
    Text(
        "Plan a block", fontSize = 17.sp, fontWeight = FontWeight.Medium, color = White,
        modifier = Modifier.clip(RoundedCornerShape(22.dp)).background(Color.White.copy(alpha = 0.18f)).clickable(onClick = onSchedule)
            .padding(horizontal = 20.dp, vertical = 13.dp).testTag("story-plan"),
    )
}

@Preview(widthDp = 400, heightDp = 300)
@Composable
private fun NothingYetPreview() = Column(Modifier.background(Color(0xFF123C43)).padding(20.dp)) { NothingYet {} }

// ------------------------------------------------------------------ previews and frames

private val previewNow = java.time.LocalDateTime.of(2026, 12, 23, 20, 30)

/** A story from the sample days for previews and frames, with sample photos (morning ones too). */
internal fun sampleStory(c: Cadence, nowAt: java.time.LocalDateTime = previewNow): Triple<Stories.Story, Map<LocalDate, List<DeskPhotos.Photo>>, Analytics.Input> {
    // Two years, so last year's story has all of its months.
    val i = sampleAnalytics(nowAt, days = 760, grow = true)
    val photos = samplePhotos(i).mapValues { (d, ps) ->
        if (d.dayOfMonth % 3 == 0) ps else ps + DeskPhotos.Photo(d.atStartOfDay(i.zone).plusMinutes(6L * 60 + 28 + d.dayOfMonth % 9).toInstant().toEpochMilli(), MORNING, null, null, null)
    }
    val info = storyPhotos(photos, i.zone, sample = true)
    val today = nowAt.toLocalDate()
    val st = when (c) {
        Cadence.DAY -> Stories.day(i, today.minusDays(1))
        Cadence.WEEK -> Stories.week(i, Analytics.mondayOf(today).minusWeeks(1), info)
        Cadence.MONTH -> Stories.month(i, java.time.YearMonth.from(today).minusMonths(1), info)
        Cadence.YEAR -> Stories.year(i, today.year - 1, info)
    }
    return Triple(st, photos, i)
}

/** One card of a sample story, for the frames ([k] past the end shows the last). */
@Composable
internal fun StoryFrame(c: Cadence, k: Int) {
    val (st, photos, i) = remember(c) { sampleStory(c) }
    CompositionLocalProvider(LocalSamplePhotos provides true) {
        StoryPlayer(listOf(st), photos, { fallback(it) }, now = i.now, zone = i.zone, still = k, onSchedule = {}) {}
    }
}

/** Round 16: what the Stories button plays: card [k] of story [story] of the reel; [newUser] has done nothing yet. */
@Composable
internal fun StoriesReelFrame(newUser: Boolean = false, story: Int = 0, k: Int = 0, nowAt: java.time.LocalDateTime = previewNow) {
    val i = remember(newUser, nowAt) {
        val s = sampleAnalytics(nowAt, days = if (newUser) 0 else 760, grow = true)
        if (newUser) Analytics.Input(emptyList(), emptyList(), emptyList(), s.plan, s.zone, s.now) else s
    }
    val photos = remember(i) { samplePhotos(i) }
    val reel = remember(i) { Stories.reel(i, storyPhotos(photos, i.zone, true)) }
    CompositionLocalProvider(LocalSamplePhotos provides true) {
        StoryPlayer(reel, photos, { fallback(it) }, now = i.now, zone = i.zone, still = k, stillStory = story, onSchedule = {}) {}
    }
}

@Preview(widthDp = 400, heightDp = 860)
@Composable
private fun StoriesReelPreview() = StoriesReelFrame()

@Preview(widthDp = 400, heightDp = 860)
@Composable
private fun StoriesReelNewPreview() = StoriesReelFrame(newUser = true)

@Preview(widthDp = 400, heightDp = 860)
@Composable
private fun StoryDayPreview() = StoryFrame(Cadence.DAY, 0)

@Preview(widthDp = 400, heightDp = 860)
@Composable
private fun StoryWeekCamePreview() = StoryFrame(Cadence.WEEK, 4)

@Preview(widthDp = 400, heightDp = 860)
@Composable
private fun StoryMonthTotalPreview() = StoryFrame(Cadence.MONTH, 0)

@Preview(widthDp = 400, heightDp = 860)
@Composable
private fun StoryYearTotalPreview() = StoryFrame(Cadence.YEAR, 0)

@Preview(widthDp = 400, heightDp = 80)
@Composable
private fun StoriesButtonPreview() {
    Row(Modifier.background(Bamboo.Paper).padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        StoriesButton(true, {})
        StoriesButton(false, {})
    }
}
