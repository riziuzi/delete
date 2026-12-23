package com.riziuzi.bamboo.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.riziuzi.bamboo.island.IslandGen
import com.riziuzi.bamboo.island.IslandLook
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.min

private val dayFmt = DateTimeFormatter.ofPattern("EEE, d MMM", Locale.ENGLISH)

/** How the island looks from a day's weather: a disaster colours it most; gentle rain makes it lush. */
fun lookOf(d: DayClimate?): IslandLook {
    if (d == null) return IslandLook.GOOD
    val all = d.all
    return when {
        all.any { it == Weather.FROST || it == Weather.HARD_FROST || it == Weather.DEEP_FREEZE } -> IslandLook.FROST
        all.any { it == Weather.DROUGHT || it == Weather.FAMINE || it == Weather.DISEASE } -> IslandLook.DROUGHT
        all.any { it == Weather.ENDLESS_SUN || it == Weather.HEATWAVE || it == Weather.SEVERE_HEAT } -> IslandLook.HEAT
        d.rain == Weather.RAIN -> IslandLook.RAIN
        else -> IslandLook.GOOD
    }
}

/** The one sentence the island says when it opens: words, never numbers. */
internal fun islandLine(d: DayClimate?, look: IslandLook, night: Boolean): String = when {
    night -> "The island is asleep."
    look == IslandLook.FROST -> "A frost on the island this morning."
    look == IslandLook.DROUGHT -> "Dry days. The fields are thirsty."
    look == IslandLook.HEAT -> "A heatwave over the island."
    look == IslandLook.RAIN -> "It rained well today."
    d?.sun == Weather.SUNNY -> "Good morning. A bright day on the island."
    else -> "A quiet day on the island."
}

/** What the little label over a tapped plot says: its day and what grew there. */
private fun bubbleText(w: World, i: Int): String {
    val plot = w.plots.getOrNull(i) ?: return ""
    val date = if (i == w.today) "Today" else LocalDate.parse(plot.day).format(dayFmt)
    val shoots = plot.plants.count { !it.mother }
    val what = when {
        plot.plants.isEmpty() && i == w.today -> "waiting for today's first session"
        plot.plants.isEmpty() -> "no session that day"
        shoots == 0 -> "the Mother Bamboo"
        else -> "the Mother Bamboo and $shoots shoot${if (shoots == 1) "" else "s"}"
    }
    val golden = if (plot.plants.any { it.variety == WorldRules.GOLDEN }) " · golden" else ""
    return "$date · $what$golden"
}

/**
 * The Mountain (the living mountain, handbook Ch 4, 5 and 6): the student's island fills the whole screen, made
 * from the world's seed, with one plot of bamboo for each day climbing the terraces towards the summit temple,
 * under the weather the student's habits made today. No numbers on it: a menu button, the TEST tag in Test mode,
 * and one short sentence that fades. The numbers (the day, the plot, the weather and the last seven days, and the
 * days missed while away) wait in a Details sheet pulled up from the bottom.
 */
@Composable
fun MountainScreen() {
    val ctx = LocalContext.current
    val worldL = rememberLocal("world") { WorldEngine.flow(ctx) }
    val climateL = rememberLocal("climate") { ClimateEngine.flow(ctx) }
    val world = worldL?.value
    val climate = climateL?.value
    var picked by rememberSaveable { mutableStateOf<Int?>(null) }
    var bubble by remember { mutableStateOf<Int?>(null) }
    var details by rememberSaveable { mutableStateOf(false) }
    // The last day seen before this visit, read once per visit: the days since then are offered once.
    val seenAtOpen = rememberSaveable { ClimateSeen.seenThrough(ctx) ?: "" }
    var caughtUp by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { ClimateSeen.markSeen(ctx, LocalDate.now()) }

    val scene = IslandScenes.current
    val todays = climate?.todays
    val look = scene?.look ?: lookOf(todays)
    val seed = world?.seed
    val capacity = world?.capacity
    val island by produceState(if (seed != null && capacity != null) IslandGen.cached(seed, capacity) else null, seed, capacity) {
        if (seed == null || capacity == null) return@produceState
        value = try {
            withContext(Dispatchers.Default) { IslandGen.get(seed, capacity) }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (t: Throwable) {
            android.util.Log.w("Bamboo", "Island could not be made", t)
            null
        }
    }
    val awayDays = if (caughtUp || seenAtOpen.isEmpty() || climate == null) emptyList() else climate.days.filter { it.day > seenAtOpen && it.day < climate.today.toString() }

    // The top buttons fade to half after a few seconds without a touch.
    var touches by remember { mutableIntStateOf(0) }
    var idle by remember { mutableStateOf(false) }
    LaunchedEffect(touches) {
        idle = false
        delay(3_000)
        idle = true
    }
    val topAlpha by animateFloatAsState(if (idle) 0.5f else 1f, tween(400), label = "top")
    var lineShown by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        delay(4_500)
        lineShown = false
    }
    val minute = scene?.minute ?: java.time.LocalTime.now().let { it.hour * 60 + it.minute }
    val line = when {
        awayDays.size >= 2 -> "You were away for a while. Tap to see how the days went."
        lineShown && scene == IslandScene.MORNING -> "Good morning. A bright day on the island."
        lineShown && scene == IslandScene.EVENING -> "Evening light on the island."
        lineShown && climate != null -> islandLine(todays, look, daylight(minute).second > 0.6f)
        else -> null
    }

    Box(Modifier.fillMaxSize().background(Bamboo.Paper).testTag("mountain")) {
        IslandView(
            island = island,
            look = look,
            // Test mode shows every built species side by side (each day a different one), to see them together.
            plots = (world?.plots ?: emptyList()).let { if (com.riziuzi.bamboo.sandbox.Sandbox.isOn(ctx)) com.riziuzi.bamboo.island.PlantMinis.mixed(it) else it },
            today = world?.today ?: 0,
            minuteOfDay = scene?.minute,
            focusPlot = world?.let { min(it.today, it.capacity - 1) },
            bubble = world?.let { w -> bubble?.let { it to bubbleText(w, it) } },
            onTap = { i ->
                if (i != null) picked = i
                bubble = i
            },
            onTouch = { touches++ },
            modifier = Modifier.fillMaxSize(),
        )
        // Bubbles fade by themselves.
        LaunchedEffect(bubble) {
            if (bubble != null) {
                delay(4_000)
                bubble = null
            }
        }

        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 6.dp).graphicsLayer { alpha = topAlpha },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.clip(CircleShape).background(dayNight(Color.White, Color(0xFF0F1A18)).copy(alpha = 0.6f))) { MenuButton(tint = Bamboo.Ink) }
            Spacer(Modifier.weight(1f))
            if (scene != null) {
                Row(
                    Modifier.clip(RoundedCornerShape(50)).background(dayNight(Color.White, Color(0xFF0F1A18)).copy(alpha = 0.85f))
                        .clickable { IslandScenes.current = null }.padding(horizontal = 12.dp, vertical = 6.dp).testTag("scene-chip"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Scene: ${scene.label}", style = MaterialTheme.typography.labelLarge, color = Bamboo.Ink)
                    Spacer(Modifier.width(6.dp))
                    Text("✕", style = MaterialTheme.typography.labelLarge, color = Bamboo.InkSoft)
                }
                Spacer(Modifier.weight(1f))
            }
            TestBadge(Modifier.padding(end = 8.dp))
        }

        Column(
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 10.dp, start = 24.dp, end = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            AnimatedVisibility(line != null, enter = fadeIn(tween(300)), exit = fadeOut(tween(600))) {
                val shown = remember { arrayOf("") }
                if (line != null) shown[0] = line
                Text(
                    shown[0], style = MaterialTheme.typography.bodyLarge, color = Bamboo.Ink,
                    modifier = Modifier.clip(RoundedCornerShape(24.dp)).background(dayNight(Color.White, Color(0xFF0F1A18)).copy(alpha = 0.82f))
                        .clickable { details = true }.padding(horizontal = 18.dp, vertical = 10.dp).testTag("island-line"),
                )
            }
            Spacer(Modifier.height(10.dp))
            DetailsHandle { details = true }
        }

        DetailsSheet(details, onClose = { details = false }) {
            val w = world ?: return@DetailsSheet
            val c = climate ?: return@DetailsSheet
            val selected = picked?.takeIf { it in w.plots.indices } ?: w.plots.lastIndex
            if (awayDays.size >= 2) item(key = "catch-up") { CatchUpCard(awayDays) { caughtUp = true } }
            item(key = "mountain") { SummaryCard(w) }
            item(key = "plot") { PlotCard(w, c, selected) }
            item(key = "weather") { WeatherCard(c) }
            item(key = "next") {
                Card {
                    Label("COMING NEXT")
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "The island starts moving: waves, the river, clouds and birds. Then the people who live by your day, " +
                            "and the World Chronicle that remembers its good and hard days.",
                        style = MaterialTheme.typography.bodyMedium, color = Bamboo.InkSoft,
                    )
                }
            }
        }
    }
}

/** The small pull tab at the bottom: tap it or pull it up to open the Details sheet. */
@Composable
private fun DetailsHandle(onOpen: () -> Unit) {
    val open by rememberUpdatedState(onOpen)
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(dayNight(Color.White, Color(0xFF0F1A18)).copy(alpha = 0.7f))
            .clickable { open() }
            .pointerInput(Unit) { detectVerticalDragGestures { _, dy -> if (dy < -6f) open() } }
            .padding(horizontal = 14.dp, vertical = 6.dp)
            .semantics { contentDescription = "Open details" }
            .testTag("details-handle"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = null, tint = Bamboo.Ink, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(4.dp))
        Text("Details", style = MaterialTheme.typography.labelMedium, color = Bamboo.Ink)
    }
}

/** The numbers, out of the way: a sheet that slides up over the island and closes with Back, a tap above it or a pull down. */
@Composable
private fun BoxScope.DetailsSheet(open: Boolean, onClose: () -> Unit, content: LazyListScope.() -> Unit) {
    val close by rememberUpdatedState(onClose)
    // Round 14: pulled down from anywhere on it, and a flick carries on (as the plant picker).
    val sheet = rememberSheetDrag { close() }
    LaunchedEffect(open) { if (open) sheet.reset() }
    AnimatedVisibility(open, enter = fadeIn(tween(220)), exit = fadeOut(tween(220))) {
        Box(
            Modifier.fillMaxSize().drawBehind { drawRect(Color.Black, alpha = 0.3f * (1f - sheet.down)) }
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { close() }
                .testTag("details-scrim"),
        )
    }
    AnimatedVisibility(
        open,
        modifier = Modifier.align(Alignment.BottomCenter),
        enter = slideInVertically(tween(320)) { it } + fadeIn(tween(200)),
        exit = slideOutVertically(tween(260)) { it } + fadeOut(tween(200)),
    ) {
        Column(
            Modifier.fillMaxWidth().fillMaxHeight(0.86f).sheetFollows(sheet).clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                .background(Bamboo.Paper).sheetDrag(sheet).testTag("details"),
        ) {
            Box(Modifier.fillMaxWidth().height(28.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.width(40.dp).height(4.dp).clip(CircleShape).background(Bamboo.Track))
            }
            LazyColumn(
                Modifier.fillMaxSize().testTag("mountain-list"),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 0.dp, bottom = 28.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                content = content,
            )
        }
    }
    if (open) BackHandler { close() }
}

/** The mountain in numbers: which day of the world it is and how many plots are planted. */
@Composable
private fun SummaryCard(w: World) {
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

@androidx.compose.ui.tooling.preview.Preview(widthDp = 200, heightDp = 80)
@Composable
private fun DetailsHandlePreview() {
    Box(Modifier.background(Color(0xFF2E5FA8)).padding(16.dp)) { DetailsHandle {} }
}
