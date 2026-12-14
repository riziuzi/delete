package com.riziuzi.bamboo.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.riziuzi.bamboo.ui.plants.BOX_H
import com.riziuzi.bamboo.ui.plants.BOX_W
import com.riziuzi.bamboo.ui.plants.GROUND_Y
import com.riziuzi.bamboo.ui.plants.GrowingPlant
import com.riziuzi.bamboo.ui.plants.PlantSpecies
import com.riziuzi.bamboo.ui.plants.Species
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.min
import kotlin.math.roundToInt

/** The practice lengths, in seconds: short ones to watch a whole growth, and the real 25-minute block. */
private val Lengths = listOf(15, 60, 5 * 60, 25 * 60)

private enum class TestState { IDLE, RUNNING, DONE, GAVE_UP }

/**
 * Test home: the home screen's look (the green grove, its beams, the floating island) with the new plants on it.
 * A practice timer grows the plant from seed to full over the session, as a focus block will; giving up makes it
 * wilt back. Nothing here touches the real blocks, coins or island: it is only for seeing how the plants behave.
 * "All together" puts the five species on one island, all growing with the same timer. [clock] is for the PC renders.
 */
@Composable
fun TestHomeScreen(clock: () -> Long = System::currentTimeMillis) {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val openMenu = LocalOpenMenu.current

    var picked by rememberSaveable { mutableIntStateOf(0) } // a species, or -1 for all together
    var lengthS by rememberSaveable { mutableIntStateOf(60) }
    var state by rememberSaveable { mutableStateOf(TestState.IDLE) }
    var startedAt by rememberSaveable { mutableLongStateOf(0L) }
    var saved by rememberSaveable { mutableFloatStateOf(0f) }
    var grown by rememberSaveable { mutableIntStateOf(0) }
    var pill by remember { mutableStateOf<String?>(null) }
    val progress = remember { Animatable(saved) }

    val running = state == TestState.RUNNING
    val now by androidx.compose.runtime.produceState(clock(), running) {
        while (running) {
            value = clock()
            delay(100)
        }
    }
    val lengthMs = lengthS * 1000L
    val leftMs = if (running) (startedAt + lengthMs - now).coerceAtLeast(0L) else lengthMs

    // While running, the growth follows the clock (also after the screen is turned or reopened).
    LaunchedEffect(running, now) {
        if (!running) return@LaunchedEffect
        val p = ((now - startedAt).toFloat() / lengthMs * 100f).coerceIn(0f, 100f)
        progress.snapTo(p)
        saved = p
        if (p >= 100f) {
            state = TestState.DONE
            grown++
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            pill = "Fully grown · practice, nothing was saved"
        }
    }

    fun start() {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        scope.launch {
            progress.animateTo(0f, tween(300))
            saved = 0f
            startedAt = clock()
            state = TestState.RUNNING
        }
    }
    fun giveUp() {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        state = TestState.GAVE_UP
        pill = "Gave up · the plant wilted"
        scope.launch {
            progress.animateTo(0f, tween(1400, easing = FastOutSlowInEasing))
            saved = 0f
        }
    }
    fun again() {
        state = TestState.IDLE
        scope.launch {
            progress.animateTo(0f, tween(500))
            saved = 0f
        }
    }

    val top by animateColorAsState(if (running) Bamboo.ActiveTop else Bamboo.IdleTop, tween(420), label = "top")
    val bottom by animateColorAsState(if (running) Bamboo.ActiveBottom else Bamboo.IdleBottom, tween(420), label = "bottom")
    val breath by breathe(0.75f, 1.15f, 8000, "test-beams")
    val float by breathe(-3f, 3f, 3600, "test-float")

    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(top, bottom))).testTag("test-home")) {
        Canvas(Modifier.fillMaxSize()) { with(GroveArt) { beams(0.10f * (if (running) 0.7f else 0.35f) * breath) } }

        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = openMenu, enabled = !running) {
                    Icon(Icons.Rounded.Menu, contentDescription = "Open menu", tint = Color.White.copy(alpha = if (running) 0.4f else 1f))
                }
                Text("Test home", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.weight(1f))
                Chip("Practice", on = false, small = true) {}
                Spacer(Modifier.size(12.dp))
            }

            // Species: one at a time, or all five on one island.
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Chip("All together", on = picked == -1, tag = "test-species-all") { if (!running) picked = -1 }
                PlantSpecies.all.forEachIndexed { i, s ->
                    Chip(s.name, on = picked == i, tag = "test-species-${s.key}") { if (!running) picked = i }
                }
            }

            Box(Modifier.weight(1f).fillMaxWidth().offset(y = float.dp)) {
                if (picked >= 0) OnePlant(PlantSpecies.of(picked), progress.value, running) else Garden(progress.value, running)
            }

            TestControls(
                state = state,
                lengthS = lengthS,
                leftMs = leftMs,
                percent = progress.value.roundToInt(),
                name = if (picked >= 0) PlantSpecies.of(picked).name else "all five",
                grown = grown,
                onLength = { lengthS = it },
                onStart = { start() },
                onGiveUp = { giveUp() },
                onAgain = { again() },
            )
        }

        CalmPill(pill, onGone = { pill = null }, Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 104.dp))
    }
}

private const val PlantShare = 0.8f

/** One plant on the home's floating island, its foot on the turf. */
@Composable
private fun OnePlant(species: Species, progress: Float, running: Boolean) {
    // The plant has the top 80% of the area; the island's soil hangs into the rest, clear of the controls.
    Box(Modifier.fillMaxSize()) {
        val glow by androidx.compose.animation.core.animateFloatAsState(if (running) 0.55f else 0.2f, tween(500), label = "glow")
        Canvas(Modifier.fillMaxSize()) {
            // The same fit as GrowingPlant, so the island's turf is exactly under the plant's foot.
            val h = size.height * PlantShare
            val sc = min(size.width / BOX_W, h / BOX_H)
            val ground = Offset(size.width / 2f, (h - BOX_H * sc) / 2f + GROUND_Y * sc)
            floatingIsland(ground, 120f * sc, glow)
        }
        GrowingPlant(species, progress, Modifier.fillMaxWidth().fillMaxHeight(PlantShare))
    }
}

/**
 * Where each species stands in the garden: centre x and ground y (fractions of the area) and its box width (a
 * fraction of the garden's unit, the smaller of the width and the height). Listed back to front.
 */
private class Spot(val species: Int, val x: Float, val y: Float, val w: Float)

private val GardenSpots = listOf(
    Spot(0, 0.54f, 0.65f, 0.66f), // Jade Bamboo, the tallest, at the back in the middle
    Spot(1, 0.24f, 0.69f, 0.54f), // Emerald Puff
    Spot(2, 0.82f, 0.72f, 0.44f), // Moonpetal
    Spot(3, 0.30f, 0.86f, 0.42f), // Fiddlehead Fern
    Spot(4, 0.68f, 0.87f, 0.44f), // Lantern Lily
)

/** All five species on one wide island, back to front, growing together. Tap a plant to shake it. */
@Composable
private fun Garden(progress: Float, running: Boolean) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val w = maxWidth
        val h = maxHeight
        val unit = if (w < h) w else h
        val glow by androidx.compose.animation.core.animateFloatAsState(if (running) 0.55f else 0.2f, tween(500), label = "glow")
        Canvas(Modifier.fillMaxSize()) { wideIsland(Offset(size.width / 2f, size.height * 0.76f), size.width * 0.47f, size.height * 0.14f, glow) }
        for (s in GardenSpots) {
            val bw: Dp = unit * s.w
            val bh: Dp = bw * (BOX_H / BOX_W)
            // The box is placed so its plant's foot lands on (x, y).
            Box(
                Modifier.offset(x = w * s.x - bw / 2, y = h * s.y - bh * (GROUND_Y / BOX_H))
                    .size(bw, bh),
            ) { GrowingPlant(PlantSpecies.of(s.species), progress, Modifier.fillMaxSize()) }
        }
    }
}

/** The home's floating island (turf on warm soil) with a soft glow, its turf centred on [ground]. */
private fun DrawScope.floatingIsland(ground: Offset, halfW: Float, glow: Float) {
    with(GroveArt) { spotlight(Offset(ground.x, ground.y + halfW * 0.1f), halfW * 1.6f, glow) }
    val r = halfW * 2f / 1.25f
    with(GroveArt) { island(Offset(ground.x, ground.y - r * 0.18f), r) }
}

/** A wide island for the garden: an oval of turf over a deep soil bowl, centred at [c]. */
private fun DrawScope.wideIsland(c: Offset, rx: Float, ry: Float, glow: Float) {
    with(GroveArt) { spotlight(Offset(c.x, c.y + ry * 0.2f), rx * 1.3f, glow) }
    val soil = Path().apply {
        moveTo(c.x - rx, c.y)
        cubicTo(c.x - rx * 0.9f, c.y + ry * 0.9f, c.x - rx * 0.2f, c.y + ry * 1.2f, c.x, c.y + ry * 1.25f)
        cubicTo(c.x + rx * 0.2f, c.y + ry * 1.2f, c.x + rx * 0.9f, c.y + ry * 0.9f, c.x + rx, c.y)
        close()
    }
    drawPath(soil, Brush.verticalGradient(listOf(Bamboo.Soil, Bamboo.SoilDark), startY = c.y, endY = c.y + ry * 1.25f))
    drawOval(
        Brush.verticalGradient(listOf(Bamboo.Turf, Bamboo.TurfDark), startY = c.y - ry, endY = c.y + ry),
        topLeft = Offset(c.x - rx, c.y - ry), size = Size(rx * 2, ry * 2),
    )
    drawOval(Color.White.copy(alpha = 0.08f), topLeft = Offset(c.x - rx * 0.8f, c.y - ry * 0.9f), size = Size(rx * 1.2f, ry * 0.8f))
}

@Composable
private fun TestControls(
    state: TestState,
    lengthS: Int,
    leftMs: Long,
    percent: Int,
    name: String,
    grown: Int,
    onLength: (Int) -> Unit,
    onStart: () -> Unit,
    onGiveUp: () -> Unit,
    onAgain: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().heightIn(min = 190.dp).padding(horizontal = 24.dp, vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        when (state) {
            TestState.RUNNING -> {
                Text(clock(leftMs + 999), color = Color.White, fontSize = 52.sp, fontWeight = FontWeight.Bold, modifier = Modifier.testTag("test-clock"))
                Text("Growing $name · $percent%", color = Color.White.copy(alpha = 0.8f), fontSize = 15.sp)
                Spacer(Modifier.height(18.dp))
                HomeButton("Give up", filled = false, tag = "test-give-up", onClick = onGiveUp)
            }
            TestState.DONE, TestState.GAVE_UP -> {
                Text(if (state == TestState.DONE) "Fully grown" else "It wilted", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                Text(
                    if (state == TestState.DONE) "Tap the plant to shake it · grown in practice: $grown" else "Giving up shrinks the plant back to a seed.",
                    color = Color.White.copy(alpha = 0.8f), fontSize = 14.sp,
                )
                Spacer(Modifier.height(18.dp))
                HomeButton("Plant again", filled = true, tag = "test-again", onClick = onAgain)
            }
            TestState.IDLE -> {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Lengths.forEach { s -> Chip(if (s < 60) "${s}s" else "${s / 60} min", on = s == lengthS, tag = "test-length-$s") { onLength(s) } }
                }
                Spacer(Modifier.height(10.dp))
                Text("A practice block: the plant grows from seed to full over it.", color = Color.White.copy(alpha = 0.8f), fontSize = 13.sp)
                Spacer(Modifier.height(16.dp))
                HomeButton("Plant & start", filled = true, tag = "test-start", onClick = onStart)
            }
        }
    }
}

@Composable
private fun Chip(text: String, on: Boolean, tag: String? = null, small: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(50)).background(if (on) Color.White else Color.White.copy(alpha = 0.16f))
            .clickable(onClick = onClick)
            .padding(horizontal = if (small) 10.dp else 14.dp, vertical = if (small) 5.dp else 8.dp)
            .let { if (tag != null) it.testTag(tag) else it },
    ) {
        Text(
            text, color = if (on) Bamboo.ActiveBottom else Color.White,
            fontSize = if (small) 12.sp else 14.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
        )
    }
}

@Composable
private fun HomeButton(text: String, filled: Boolean, tag: String, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth(0.72f).height(56.dp).clip(RoundedCornerShape(28.dp))
            .background(if (filled) Color.White else Color.White.copy(alpha = 0.16f))
            .clickable(onClick = onClick).testTag(tag),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = if (filled) Bamboo.ActiveBottom else Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
    }
}

@Preview(widthDp = 360, heightDp = 760)
@Composable
private fun TestHomeScreenPreview() {
    TestHomeScreen()
}

@Preview(widthDp = 360, heightDp = 480)
@Composable
private fun GardenPreview() {
    Box(Modifier.size(360.dp, 480.dp).background(Brush.verticalGradient(listOf(Bamboo.IdleTop, Bamboo.IdleBottom)))) {
        Garden(progress = 100f, running = false)
    }
}
