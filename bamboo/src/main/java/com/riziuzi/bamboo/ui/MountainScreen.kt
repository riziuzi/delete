package com.riziuzi.bamboo.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.riziuzi.bamboo.world.Band
import com.riziuzi.bamboo.world.Climate
import com.riziuzi.bamboo.world.ClimateEngine
import com.riziuzi.bamboo.world.ClimateRules
import com.riziuzi.bamboo.world.ClimateSeen
import com.riziuzi.bamboo.world.DayClimate
import com.riziuzi.bamboo.world.Weather
import com.riziuzi.bamboo.world.World
import com.riziuzi.bamboo.world.WorldEngine
import com.riziuzi.bamboo.world.WorldRules
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

private val dayFmt = DateTimeFormatter.ofPattern("EEE, d MMM", Locale.ENGLISH)

/**
 * The Terraced Mountain (handbook Ch 4, 5, 6 and 8), drawn in 2D for now: the student's mountain made from the
 * world's seed, one terraced plot per day climbing in a spiral towards the summit temple, under the weather the
 * student's habits made today. Tap a plot to see it close up. After days away, a card shows how the weather went
 * on each of those days.
 */
@Composable
fun MountainScreen() {
    val ctx = LocalContext.current
    val worldL = rememberLocal("world") { WorldEngine.flow(ctx) }
    val climateL = rememberLocal("climate") { ClimateEngine.flow(ctx) }
    val world = worldL?.value
    val climate = climateL?.value
    var picked by rememberSaveable { mutableStateOf<Int?>(null) }
    // The last day seen before this visit, read once per visit: after time away, the days since then are shown
    // once, at the top from the very first frame (so the list never opens below it).
    val seenAtOpen = rememberSaveable { ClimateSeen.seenThrough(ctx) ?: "" }
    var caughtUp by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { ClimateSeen.markSeen(ctx, LocalDate.now()) }

    Page("Terraced Mountain", "mountain", loaded = world != null && climate != null) {
        val w = world ?: return@Page
        val c = climate ?: return@Page
        val selected = picked?.takeIf { it in w.plots.indices } ?: w.plots.lastIndex
        val awayDays = if (caughtUp || seenAtOpen.isEmpty()) emptyList() else c.days.filter { it.day > seenAtOpen && it.day < c.today.toString() }
        // The catch-up card lives in the first item, above the mountain: if it arrives a moment after the list (its
        // days are still being worked out), it slides in at the top instead of landing above the screen.
        item(key = "mountain") {
            val kept = remember { arrayOf(emptyList<DayClimate>()) }
            if (awayDays.size >= 2) kept[0] = awayDays
            Column {
                AnimatedVisibility(
                    awayDays.size >= 2,
                    enter = fadeIn(tween(220)) + expandVertically(tween(260)),
                    exit = fadeOut(tween(160)) + shrinkVertically(tween(240)),
                ) {
                    Column {
                        CatchUpCard(kept[0]) { caughtUp = true }
                        Spacer(Modifier.height(14.dp))
                    }
                }
                MountainCard(w, c.todays, selected) { picked = it }
            }
        }
        item(key = "plot") { PlotCard(w, c, selected) }
        item(key = "weather") { WeatherCard(c) }
        item(key = "next") {
            Card {
                Label("COMING NEXT")
                Spacer(Modifier.height(6.dp))
                Text(
                    "Villagers who live by your weather, and the World Chronicle that remembers its good and hard days. " +
                        "Then the same mountain in 3D.",
                    style = MaterialTheme.typography.bodyMedium, color = Bamboo.InkSoft,
                )
            }
        }
    }
}

@Composable
private fun MountainCard(w: World, weather: DayClimate?, selected: Int, onSelect: (Int) -> Unit) {
    val haptic = LocalHapticFeedback.current
    val spots = remember(w.seed, w.capacity) { WorldRules.layout(w.seed, w.capacity) }
    val select by rememberUpdatedState(onSelect)
    val reached by rememberUpdatedState(w.plots.lastIndex)
    Card {
        Label("YOUR MOUNTAIN")
        Spacer(Modifier.height(4.dp))
        Text(
            if (w.full) "Your mountain is full" else "Day ${w.today + 1} of ${w.capacity}",
            style = MaterialTheme.typography.titleMedium, color = Bamboo.Ink, modifier = Modifier.testTag("mountain-day"),
        )
        Text(
            "${w.planted} plot${if (w.planted == 1) "" else "s"} planted · one plot for each day, climbing to the temple",
            style = MaterialTheme.typography.bodyMedium, color = Bamboo.InkSoft,
        )
        Spacer(Modifier.height(10.dp))
        Box(
            Modifier.fillMaxWidth().aspectRatio(1f / 0.78f).clip(RoundedCornerShape(16.dp))
                .background(Brush.verticalGradient(listOf(Bamboo.Selected, Bamboo.Card))),
        ) {
            Canvas(
                Modifier.fillMaxSize().testTag("mountain-canvas")
                    .semantics { contentDescription = "Your terraced mountain. Tap a plot to see it." }
                    .pointerInput(spots) {
                        detectTapGestures { tap ->
                            val g = MountainGeometry(size.width.toFloat(), size.height.toFloat())
                            MountainArt.nearest(g, spots, reached, tap, 28.dp.toPx())?.let {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                select(it)
                            }
                        }
                    },
            ) {
                val g = MountainGeometry(size.width, size.height)
                with(MountainArt) { mountain(g, spots, w.plots, w.today, selected, weather, w.seed) }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Legend(Bamboo.Gold.copy(alpha = 0.7f), "Today")
            Legend(PlantTone.of(WorldRules.GOLDEN).culm, "Golden: camera-verified")
        }
    }
}

@Composable
private fun Legend(color: androidx.compose.ui.graphics.Color, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(6.dp))
        Text(text, style = MaterialTheme.typography.labelMedium, color = Bamboo.InkSoft)
    }
}

@Composable
private fun WeatherIcon(w: Weather, size: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) { with(WeatherGlyph) { glyph(w) } }
}

/** A day's weather in a few words: its disasters, or how fair it was. */
fun summary(d: DayClimate): String = when {
    d.disasters.isNotEmpty() -> d.disasters.joinToString(", ") { it.label }
    d.all.all { it == Weather.CALM } -> "Calm"
    d.all.all { it == Weather.CALM || ClimateRules.band(score(d, it)) == Band.GOOD } -> "Fair weather"
    else -> "Mild weather"
}

private fun score(d: DayClimate, w: Weather): Double? = when (w.habit) {
    com.riziuzi.bamboo.world.Habit.SUN -> d.scores.sun
    com.riziuzi.bamboo.world.Habit.RAIN -> d.scores.rain
    com.riziuzi.bamboo.world.Habit.COOL -> d.scores.cool
    null -> null
}

/** First letter capital, the rest of the weather names in small letters ("Disease and endless sun"). */
private fun sentence(s: String) = s.lowercase(Locale.ENGLISH).replaceFirstChar { it.titlecase(Locale.ENGLISH) }

private fun plural(n: Int, one: String, many: String = one + "s") = "$n ${if (n == 1) one else many}"

/** Why the sun did what it did, in plain words. */
internal fun sunNote(d: DayClimate, today: Boolean): String {
    val f = d.scores.facts
    return when {
        d.sun == Weather.CALM -> if (today) "No wake-up alarm yet today" else "No wake-up alarm that day"
        f.wakes == 1 && f.onTime == 1 -> "Wake-up push-ups on time"
        f.wakes == 1 && f.lateMinutes > 0 -> "Push-ups done ${f.lateMinutes} min after the alarm"
        f.wakes == 1 -> "Wake-up push-ups missed"
        else -> "${f.onTime} of ${f.wakes} wake-ups on time"
    }
}

internal fun rainNote(d: DayClimate, today: Boolean): String {
    val f = d.scores.facts
    return when {
        d.rain == Weather.CALM -> if (today) "No focus block finished yet today" else "No focus block that day"
        else -> "${f.sessionsDone} of ${plural(f.sessionsTarget, "focus session")} done"
    }
}

internal fun coolNote(d: DayClimate, today: Boolean): String {
    val f = d.scores.facts
    return when {
        d.cool == Weather.CALM -> if (today) "No sleep lock ended yet today" else "No sleep lock that day"
        f.sleepsSkipped == f.nights -> "Planned sleep didn't start"
        f.pickUps == 0 && f.endedEarly == 0 -> "Phone stayed face down" + if (f.nights > 1) " · ${f.nights} sleeps" else ""
        f.pickUps == 0 -> "Sleep ended before the alarm"
        else -> "Phone picked up ${plural(f.pickUps, "time")}" + if (f.endedEarly > 0) " · ended early" else ""
    }
}

/**
 * Today's weather (handbook Ch 5): sun from this morning's wake-up push-ups, rain from today's focus sessions,
 * a cool night from the face-down sleep lock, each with what made it; then the last seven days.
 */
@Composable
private fun WeatherCard(c: Climate) {
    val today = c.todays ?: return
    Card(Modifier.testTag("weather")) {
        Label("TODAY'S WEATHER")
        Spacer(Modifier.height(4.dp))
        val head = when {
            today.disasters.isNotEmpty() -> sentence(today.disasters.joinToString(" and ") { it.label } + " on your mountain")
            today.all.all { it == Weather.CALM } -> "A calm day so far"
            else -> today.all.filter { it != Weather.CALM }.joinToString(" · ") { it.label }
        }
        Text(head, style = MaterialTheme.typography.titleMedium, color = Bamboo.Ink, modifier = Modifier.testTag("weather-headline"))
        Spacer(Modifier.height(10.dp))
        WeatherLine(today.sun, sunNote(today, true), "weather-sun")
        WeatherLine(today.rain, rainNote(today, true), "weather-rain")
        WeatherLine(today.cool, coolNote(today, true), "weather-cool")
        if (today.disasters.isNotEmpty()) {
            Spacer(Modifier.height(2.dp))
            Text(
                "Each missed day makes a disaster one step worse; each day you keep the habit eases it by one step.",
                style = MaterialTheme.typography.bodySmall, color = Bamboo.InkSoft,
            )
        }
        Spacer(Modifier.height(14.dp))
        Label("LAST 7 DAYS")
        Spacer(Modifier.height(6.dp))
        WeekStrip(c)
        Spacer(Modifier.height(6.dp))
        Text(
            "Sun from wake-up push-ups · rain from focus · cool night from the sleep lock",
            style = MaterialTheme.typography.labelSmall, color = Bamboo.InkSoft,
        )
    }
}

@Composable
private fun WeatherLine(w: Weather, note: String, tag: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp).testTag(tag), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(36.dp).clip(CircleShape).background(Bamboo.Paper), contentAlignment = Alignment.Center) {
            WeatherIcon(w, 24.dp)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(if (w == Weather.CALM) "Calm" else w.label, style = MaterialTheme.typography.titleSmall, color = if (w.disaster) Bamboo.Terracotta else Bamboo.Ink)
            Text(note, style = MaterialTheme.typography.bodySmall, color = Bamboo.InkSoft)
        }
    }
}

@Composable
private fun WeekStrip(c: Climate) {
    Row(Modifier.fillMaxWidth().testTag("weather-week"), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        for (back in 6 downTo 0) {
            val date = c.today.minusDays(back.toLong())
            val d = c.on(date.toString())
            val isToday = back == 0
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (isToday) Bamboo.Selected else Bamboo.Card).padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    if (isToday) "Today" else date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.ENGLISH),
                    style = MaterialTheme.typography.labelSmall, color = if (isToday) Bamboo.Ink else Bamboo.InkSoft, maxLines = 1,
                )
                if (d == null) {
                    repeat(3) { Box(Modifier.size(18.dp), contentAlignment = Alignment.Center) { Box(Modifier.size(4.dp).clip(CircleShape).background(Bamboo.Track)) } }
                } else {
                    d.all.forEach { WeatherIcon(it, 18.dp) }
                }
            }
        }
    }
}

/**
 * After days away (handbook Ch 10): the world moved on one day at a time while the app was closed; this shows how
 * each of those days went, oldest first.
 */
@Composable
private fun CatchUpCard(days: List<DayClimate>, onDone: () -> Unit) {
    Card(Modifier.testTag("catch-up")) {
        Label("WHILE YOU WERE AWAY")
        Spacer(Modifier.height(4.dp))
        Text(
            "${days.size} days went by",
            style = MaterialTheme.typography.titleMedium, color = Bamboo.Ink, modifier = Modifier.testTag("catch-up-title"),
        )
        Text(
            "Your mountain lived through them one day at a time. Here is the weather each day brought:",
            style = MaterialTheme.typography.bodyMedium, color = Bamboo.InkSoft,
        )
        Spacer(Modifier.height(8.dp))
        val shown = days.takeLast(7)
        if (days.size > shown.size) {
            Text("…and ${plural(days.size - shown.size, "earlier day")}", style = MaterialTheme.typography.labelMedium, color = Bamboo.InkSoft)
        }
        shown.forEach { d ->
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(LocalDate.parse(d.day).format(dayFmt), style = MaterialTheme.typography.bodySmall, color = Bamboo.Ink, modifier = Modifier.width(84.dp))
                d.all.forEach { WeatherIcon(it, 18.dp, Modifier.padding(end = 4.dp)) }
                Spacer(Modifier.width(6.dp))
                Text(
                    summary(d), style = MaterialTheme.typography.bodySmall,
                    color = if (d.disasters.isNotEmpty()) Bamboo.Terracotta else Bamboo.InkSoft, maxLines = 2,
                    modifier = Modifier.testTag("catch-up-${d.day}"),
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        val press = remember { MutableInteractionSource() }
        Box(
            Modifier.fillMaxWidth().height(44.dp).pressScale(press).clip(RoundedCornerShape(22.dp)).background(Bamboo.Mint)
                .clickable(interactionSource = press, indication = null, onClick = onDone).testTag("catch-up-done"),
            contentAlignment = Alignment.Center,
        ) {
            Text("Got it", style = MaterialTheme.typography.labelLarge, color = Bamboo.Ink)
        }
    }
}

/** One plot close up: its date, the Mother Bamboo and the shoots, what grew there, and that day's weather. */
@Composable
private fun PlotCard(w: World, c: Climate, index: Int) {
    val plot = w.plots.getOrNull(index) ?: return
    val isToday = index == w.today
    Card(Modifier.testTag("plot-detail")) {
        Label(if (isToday) "TODAY'S PLOT" else LocalDate.parse(plot.day).format(dayFmt).uppercase(Locale.ENGLISH))
        Spacer(Modifier.height(8.dp))
        Box(
            Modifier.fillMaxWidth().height(170.dp).clip(RoundedCornerShape(16.dp))
                .background(Brush.verticalGradient(listOf(Bamboo.Selected, Bamboo.Card))),
        ) {
            Canvas(Modifier.fillMaxSize().testTag("today-plot")) {
                with(GroveArt) { plot(Offset(size.width / 2, size.height * 0.74f), size.width * 0.72f, plot.plants) }
            }
        }
        Spacer(Modifier.height(10.dp))
        val shoots = plot.plants.count { !it.mother }
        val kinds = plot.plants.map { it.variety }.distinct().sorted().joinToString(", ") {
            WorldRules.VARIETY_NAMES[it].removeSuffix(" bamboo")
        }
        Text(
            when {
                plot.plants.isEmpty() && isToday -> "Your plot is waiting for its first plant. Finish a 30-minute session and the Mother Bamboo grows here."
                plot.plants.isEmpty() -> "No session that day, so this plot stayed bare."
                shoots == 0 -> "The Mother Bamboo · $kinds"
                else -> "The Mother Bamboo and $shoots baby shoot${if (shoots == 1) "" else "s"} · $kinds"
            },
            style = MaterialTheme.typography.bodyLarge, color = Bamboo.Ink,
        )
        if (plot.plants.any { it.variety == WorldRules.GOLDEN }) {
            Text("Golden bamboo grew from camera-verified sessions.", style = MaterialTheme.typography.bodyMedium, color = Bamboo.InkSoft)
        }
        c.on(plot.day)?.let { d ->
            Spacer(Modifier.height(8.dp))
            Row(Modifier.testTag("plot-weather"), verticalAlignment = Alignment.CenterVertically) {
                d.all.forEach { WeatherIcon(it, 18.dp, Modifier.padding(end = 4.dp)) }
                Spacer(Modifier.width(6.dp))
                Text(
                    (if (isToday) "So far today: " else "That day: ") + summary(d),
                    style = MaterialTheme.typography.bodyMedium, color = if (d.disasters.isNotEmpty()) Bamboo.Terracotta else Bamboo.InkSoft,
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Text("Plot ${index + 1} of ${w.capacity}", style = MaterialTheme.typography.labelMedium, color = Bamboo.InkSoft)
    }
}
