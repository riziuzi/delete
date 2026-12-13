package com.riziuzi.utho.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.riziuzi.utho.core.JournalWriter
import com.riziuzi.utho.core.Lang
import com.riziuzi.utho.core.Stats
import com.riziuzi.utho.data.Prefs
import com.riziuzi.utho.data.Store
import com.riziuzi.utho.data.Summaries
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

/** The board's five shades: none, under 2 h, under 4 h, under 6 h, 6 h or more. */
@Composable
private fun shadeOf(min: Int?): Color {
    val c = LocalUtho.current
    return when {
        min == null -> Color.Transparent
        min <= 0 -> c.n2
        min < 120 -> c.h1
        min < 240 -> c.h2
        min < 360 -> c.h3
        else -> c.afill
    }
}

private fun hmShort(m: Int): String = if (m % 60 == 0) "${m / 60}h" else if (m < 60) "${m}m" else "${m / 60}h ${m % 60}m"

@Composable
fun ProgressScreen(nav: Nav) {
    val ctx = LocalContext.current
    val tick = rememberTick()
    val lang = LocalLang.current
    val c = LocalUtho.current
    val prefs = remember { Prefs(ctx) }
    var monthView by rememberSaveable { mutableStateOf(false) }
    var month by remember { mutableStateOf(YearMonth.now(Summaries.zone)) }
    val today = LocalDate.now(Summaries.zone)
    val weekStart = today.with(DayOfWeek.MONDAY)

    val perDay = remember(tick) { Summaries.minutesPerDay(ctx) }
    val workoutDays = remember(tick) { Store.get(ctx).workouts.filter { it.done > 0 }.map { Summaries.dateOf(it.timeMs) }.toSet() }
    val active = remember(tick) { Summaries.activeDays(ctx) }
    val week = remember(tick) { Summaries.week(ctx, weekStart) }
    val byTopic = remember(tick) { Summaries.weekByTopic(ctx, weekStart) }
    val streak = remember(tick) { Stats.streak(active, today) }
    val restLeft = remember(tick) { Stats.restDaysLeft(active, today) }
    val exercise = remember(tick) { prefs.exercise }
    val target = remember(tick) { prefs.alarmTarget }
    val best = remember(tick) { Stats.bestSeconds(Store.get(ctx).workouts, exercise, target) }
    val daysSoFar = today.dayOfWeek.value

    Column(
        Modifier.fillMaxSize().background(c.bg).statusBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(tr("Progress", "Progress"), fontSize = 28.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold, color = c.ink, modifier = Modifier.weight(1f))
            Segmented(
                listOf(false to tr("Week", "Hafta"), true to tr("Month", "Mahina")), monthView, { monthView = it },
                Modifier.width(150.dp), height = 36.dp, fontSize = 13,
            )
        }
        ProgressTip()

        Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Tile(tr("This week", "Is hafte"), hmShort(week.studyMinutes), tr("Mon to today", "Som se aaj tak"), Modifier.weight(1f).fillMaxHeight())
            Tile(tr("Daily average", "Roz ka average"), hmShort(week.studyMinutes / daysSoFar), tr("this week", "is hafte"), Modifier.weight(1f).fillMaxHeight())
            Tile(tr("Streak", "Streak"), tr("$streak days", "$streak din"), tr("in a row", "lagatar"), Modifier.weight(1f).fillMaxHeight())
        }

        if (!monthView) {
            val from = weekStart.minusWeeks(4)
            val to = weekStart.plusDays(6)
            CardBox(padding = 14.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("Last 5 weeks", "Pichhle 5 hafte"), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = c.ink, modifier = Modifier.weight(1f))
                    Text(from.format(dateFormatter(lang, "d MMM")) + " – " + to.format(dateFormatter(lang, "d MMM")), fontSize = 13.sp, color = c.muted)
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    DayHeads()
                    (0L until 5L).forEach { w ->
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            (0L until 7L).forEach { i ->
                                val d = from.plusWeeks(w).plusDays(i)
                                val future = d.isAfter(today)
                                val shape = RoundedCornerShape(8.dp)
                                Box(
                                    Modifier.weight(1f).height(34.dp)
                                        .then(if (d == today) Modifier.border(2.dp, c.ink, shape) else if (future) Modifier.border(1.dp, c.out, shape) else Modifier)
                                        .padding(if (d == today) 2.dp else 0.dp)
                                        .clip(shape).background(shadeOf(if (future) null else perDay[d] ?: 0))
                                        .clickable(enabled = !future) { nav.go(Route.Journal(d.toEpochDay())) }
                                        .semantics { contentDescription = d.format(dateFormatter(lang, "d MMMM")) + ": " + JournalWriter.duration(perDay[d] ?: 0, Lang.EN) },
                                )
                            }
                        }
                    }
                }
                Legend()
            }
        } else {
            CardBox(padding = 14.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(40.dp).clip(CircleShape).clickable { month = month.minusMonths(1) }.semantics { contentDescription = "Previous month" }, contentAlignment = Alignment.Center) {
                        Icon(UIcons.back, contentDescription = null, tint = c.ink, modifier = Modifier.size(22.dp))
                    }
                    Text(
                        month.atDay(1).format(dateFormatter(lang, "MMMM yyyy")),
                        fontWeight = FontWeight.Bold, fontSize = 15.sp, color = c.ink, modifier = Modifier.weight(1f), textAlign = TextAlign.Center,
                    )
                    val canNext = month.isBefore(YearMonth.from(today))
                    Box(Modifier.size(40.dp).clip(CircleShape).clickable(enabled = canNext) { month = month.plusMonths(1) }.semantics { contentDescription = "Next month" }, contentAlignment = Alignment.Center) {
                        Icon(UIcons.chev, contentDescription = null, tint = if (canNext) c.ink else c.out, modifier = Modifier.size(22.dp))
                    }
                }
                MonthGrid(month, today, perDay, workoutDays) { d -> nav.go(Route.Journal(d.toEpochDay())) }
                Legend()
                Text(tr("Tap a day to open its journal · dot = workout", "Journal ke liye din par tap karein · dot = workout"), fontSize = 12.sp, color = c.muted)
            }
        }

        CardBox(padding = 14.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tr("By subject · this week", "Subject ke hisaab se · is hafte"), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = c.ink, modifier = Modifier.weight(1f))
                Text(tr("$restLeft rest days left", "$restLeft rest din baaki"), fontSize = 12.sp, color = c.muted)
            }
            if (byTopic.isEmpty()) Muted(tr("Start a study session to see this.", "Yeh dekhne ke liye padhai shuru karein."))
            val max = byTopic.maxOfOrNull { it.second } ?: 1
            byTopic.take(8).forEach { (t, m) ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(t, fontSize = 14.sp, color = c.ink, modifier = Modifier.width(96.dp), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    Bar(m / max.toFloat(), Modifier.weight(1f))
                    Text(JournalWriter.duration(m, Lang.EN), fontSize = 13.sp, color = c.muted, modifier = Modifier.width(78.dp), textAlign = TextAlign.End, maxLines = 1)
                }
            }
        }

        CardBox(color = c.seccont) {
            Text(JournalWriter.week(week, lang), fontSize = 15.sp, lineHeight = 22.sp, color = c.ink)
            if (best != null) {
                Text(
                    if (exercise.isHold) tr("Longest plank: $best s", "Sabse lamba plank: $best second")
                    else tr(
                        "Best $target ${JournalWriter.exerciseName(exercise, Lang.EN)}: ${JournalWriter.seconds(best, Lang.EN)}",
                        "$target ${JournalWriter.exerciseName(exercise, Lang.HI)} ka best time: ${JournalWriter.seconds(best, Lang.HI)}",
                    ),
                    fontSize = 15.sp, fontWeight = FontWeight.Bold, color = c.sectext,
                )
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun DayHeads() {
    val c = LocalUtho.current
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf("M", "T", "W", "T", "F", "S", "S").forEach {
            Text(it, fontSize = 12.sp, color = c.muted, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun Legend() {
    val c = LocalUtho.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
        Text(tr("None", "Kuch nahi"), fontSize = 12.sp, color = c.muted, modifier = Modifier.padding(end = 3.dp))
        listOf(0, 60, 180, 300, 400).forEach { m -> Box(Modifier.size(14.dp).clip(RoundedCornerShape(4.dp)).background(shadeOf(m))) }
        Text(tr("6 h+", "6 ghante+"), fontSize = 12.sp, color = c.muted, modifier = Modifier.padding(start = 3.dp))
    }
}

@Composable
private fun Tile(label: String, value: String, sub: String, modifier: Modifier) {
    CardBox(modifier, padding = 12.dp) {
        val c = LocalUtho.current
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, fontSize = 12.sp, color = c.muted, maxLines = 1)
            Text(value, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = c.ink, maxLines = 1)
            Text(sub, fontSize = 12.sp, color = c.muted, maxLines = 1)
        }
    }
}

@Composable
private fun MonthGrid(month: YearMonth, today: LocalDate, perDay: Map<LocalDate, Int>, workoutDays: Set<LocalDate>, onDay: (LocalDate) -> Unit) {
    val c = LocalUtho.current
    val first = month.atDay(1)
    val blanks = first.dayOfWeek.value - 1
    val cells: List<LocalDate?> = List(blanks) { null } + (1..month.lengthOfMonth()).map { month.atDay(it) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        DayHeads()
        cells.chunked(7).forEach { week ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (i in 0 until 7) {
                    val d = week.getOrNull(i)
                    if (d == null) {
                        Spacer(Modifier.weight(1f).height(38.dp))
                        continue
                    }
                    val future = d.isAfter(today)
                    val m = perDay[d] ?: 0
                    val shape = RoundedCornerShape(8.dp)
                    val dark = !future && m >= 240
                    val fg = if (dark) Color.White else if (future) c.muted2 else c.ink
                    Column(
                        Modifier.weight(1f).height(38.dp)
                            .then(if (d == today) Modifier.border(2.dp, c.ink, shape) else if (future) Modifier.border(1.dp, c.out, shape) else Modifier)
                            .clip(shape).background(shadeOf(if (future) null else m))
                            .clickable(enabled = !future) { onDay(d) }
                            .testTag("day-${d.dayOfMonth}"),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text("${d.dayOfMonth}", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = fg)
                        if (d in workoutDays) Box(Modifier.size(4.dp).clip(CircleShape).background(fg))
                    }
                }
            }
        }
    }
}
