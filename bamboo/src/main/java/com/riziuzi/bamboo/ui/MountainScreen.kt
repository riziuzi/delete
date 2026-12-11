package com.riziuzi.bamboo.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.unit.dp
import com.riziuzi.bamboo.world.World
import com.riziuzi.bamboo.world.WorldEngine
import com.riziuzi.bamboo.world.WorldRules
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val dayFmt = DateTimeFormatter.ofPattern("EEE, d MMM", Locale.ENGLISH)

/**
 * The Terraced Mountain (handbook Ch 4, 6 and 8), drawn in 2D for now: the student's mountain made from the
 * world's seed, one terraced plot per day climbing in a spiral towards the summit temple. Tap a plot to see it
 * close up.
 */
@Composable
fun MountainScreen() {
    val ctx = LocalContext.current
    val worldL = rememberLocal("world") { WorldEngine.flow(ctx) }
    val world = worldL?.value
    var picked by rememberSaveable { mutableStateOf<Int?>(null) }

    Page("Terraced Mountain", "mountain", loaded = world != null) {
        val w = world ?: return@Page
        val selected = picked?.takeIf { it in w.plots.indices } ?: w.plots.lastIndex
        item { MountainCard(w, selected) { picked = it } }
        item { PlotCard(w, selected) }
        item {
            Card {
                Label("COMING NEXT")
                Spacer(Modifier.height(6.dp))
                Text(
                    "Weather from your habits, the catch-up after time away, villagers and the World Chronicle come next. " +
                        "Then the same mountain in 3D.",
                    style = MaterialTheme.typography.bodyMedium, color = Bamboo.InkSoft,
                )
            }
        }
    }
}

@Composable
private fun MountainCard(w: World, selected: Int, onSelect: (Int) -> Unit) {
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
                with(MountainArt) { mountain(g, spots, w.plots, w.today, selected) }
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

/** One plot close up: its date, the Mother Bamboo and the shoots, and what grew there. */
@Composable
private fun PlotCard(w: World, index: Int) {
    val plot = w.plots.getOrNull(index) ?: return
    val isToday = index == w.today
    Card(Modifier.testTag("plot-detail")) {
        Label(if (isToday) "TODAY'S PLOT" else LocalDate.parse(plot.day).format(dayFmt).uppercase(Locale.ENGLISH))
        Spacer(Modifier.height(8.dp))
        Box(
            Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(16.dp))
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
        Spacer(Modifier.height(4.dp))
        Text("Plot ${index + 1} of ${w.capacity}", style = MaterialTheme.typography.labelMedium, color = Bamboo.InkSoft)
    }
}
