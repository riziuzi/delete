package com.riziuzi.bamboo.ui.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.riziuzi.bamboo.ui.AppLook
import com.riziuzi.bamboo.ui.Bamboo
import com.riziuzi.bamboo.ui.GroveArt
import com.riziuzi.bamboo.ui.Motion
import com.riziuzi.bamboo.ui.home.HomeArt.clouds
import com.riziuzi.bamboo.ui.home.HomeArt.forestFloor
import com.riziuzi.bamboo.ui.home.HomeArt.islandToLand
import com.riziuzi.bamboo.ui.home.HomeArt.motes
import com.riziuzi.bamboo.ui.lanterns.LanternArt.smooth
import com.riziuzi.bamboo.ui.lanterns.LanternBlock
import com.riziuzi.bamboo.ui.lanterns.LanternDay
import com.riziuzi.bamboo.ui.lanterns.LanternPhase
import com.riziuzi.bamboo.ui.lanterns.skyAt
import com.riziuzi.bamboo.ui.plants.BOX_H
import com.riziuzi.bamboo.ui.plants.BOX_W
import com.riziuzi.bamboo.ui.plants.GROUND_Y
import com.riziuzi.bamboo.ui.plants.GrowingPlant
import com.riziuzi.bamboo.ui.plants.PlantSpecies
import com.riziuzi.bamboo.ui.plants.Species
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Where everything on the home stands for a given [dive] (0 = the island in its bubble, 1 = dived into the land).
 * The sub-curves follow the measured transition (requirements G1–G3): chrome fades over the first quarter, the zoom
 * runs through the middle, the forest and the light come in over the last half.
 */
internal class StageGeo(val w: Float, val h: Float, dive: Float, zoom: Float = 0f) {
    val u = w / 400f
    /** G1: top bar, arc and buttons. */
    val chrome = 1f - smooth(0f, 0.25f, dive)
    /** G2: the dive itself. */
    val z = smooth(0.25f, 0.73f, dive)
    /** G3: forest, light, clouds, focus controls. */
    val f = smooth(0.55f, 1f, dive)

    val r = min(0.30f * w, 0.165f * h)
    /** Round 12 (your note): while the arc is close the bubble sinks until about half of it shows, like a planet. */
    val idleC = Offset(w / 2f, (0.52f + 0.44f * zoom) * h)
    val islandR = 0.62f * r
    private val idleTurf = Offset(w / 2f, idleC.y + 0.33f * r)
    private val focusTurf = Offset(w / 2f, 0.62f * h)
    val turf = Offset(w / 2f, idleTurf.y + (focusTurf.y - idleTurf.y) * z)
    /** The bubble grows past the edges around the island as the view dives in, and fades. */
    val bubbleScale = 1f + 2.2f * z
    val bubbleC = Offset(idleC.x, turf.y + (idleC.y - idleTurf.y) * bubbleScale)
    val bubbleAlpha = 1f - smooth(0.25f, 0.62f, dive)
    val plantW = 1.0f * r + (0.56f * w - 1.0f * r) * z
    val landW = 0.86f * w
    val plantScale = plantW / BOX_W
    val plantLeft = turf.x - plantW / 2f
    val plantTop = turf.y - GROUND_Y * plantScale

    /** The focus lantern hangs from the top of the screen above the plant. */
    val focusLanternTop = Offset(w / 2f, 0.12f * h)
    val focusLanternK = 0.8f
}

/**
 * The home's stage (final home): the sky of the hour with the lantern arc (or the Saturn ring), the island with the
 * chosen plant in its glass bubble; and, as [dive] goes to 1, the dive into the land: the forest, drifting clouds,
 * light falling on the ground, and for a scheduled block its lantern hanging over the plant. Pure (no database), so it
 * can be previewed and rendered in tests.
 */
@Composable
internal fun HomeStage(
    minute: Float,
    blocks: List<LanternBlock>,
    ring: Boolean,
    dive: Float,
    nightLook: Float,
    species: Species,
    progress: Float,
    modifier: Modifier = Modifier,
    withered: Boolean = false,
    focus: LanternBlock? = null,
    focusLit: Float = 0f,
    onPlantTap: (() -> Unit)? = null,
    /** Today's unanswered check-ins, as (from, to) minutes after midnight: shown red on the arc or ring. */
    missed: List<Pair<Float, Float>> = emptyList(),
    /** Round 10: the arc's moves (tap, hold and slide, pull, swipe off, undo, add); null keeps the arc still. */
    actions: ArcActions? = null,
    /** Today's skipped blocks: their strings hang empty, with the dashed lantern that undoes it. */
    skipped: Set<String> = emptySet(),
    /** The arc's touch state (kept here; tests and previews may pass one to show a moment). */
    touch: ArcTouch = remember { ArcTouch() },
    /** Round 12: today's blocks whose time passed undone: they stay on their string, grey and unlit. */
    notDone: Set<String> = emptySet(),
) {
    val time = remember { mutableFloatStateOf(0f) }
    val latestMinuteForLook = rememberUpdatedState(minute)
    if (!Motion.calm) {
        LaunchedEffect(Unit) {
            val start = withFrameNanos { it }
            while (true) withFrameNanos { time.floatValue = (it - start) / 1e9f }
        }
    }
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val ctx = androidx.compose.ui.platform.LocalContext.current
    // Round 12: the feeble click of the earth's dial (each quarter hour; a buzz on the hour) and of a string pulled
    // far enough to start. Never in tests.
    val softTick: (Float) -> Unit = remember(ctx) { { v -> if (!Motion.calm) runCatching { com.riziuzi.bamboo.ui.UiSounds.tick(ctx, v) } } }
    val dialTick: (Boolean) -> Unit = remember(softTick, haptic) {
        { hour ->
            softTick(0.3f)
            if (hour) haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
        }
    }
    val tilt = rememberTilt()
    val arcLive = actions != null && !ring
    // The arc slid close (step 9) settles where the finger left it heading; a block starting takes it back.
    LaunchedEffect(touch.zoomGoal) {
        val goal = touch.zoomGoal ?: return@LaunchedEffect
        androidx.compose.animation.core.animate(touch.zoom, goal, animationSpec = androidx.compose.animation.core.tween(380)) { v, _ -> touch.zoom = v }
        touch.zoomGoal = null
    }
    LaunchedEffect(arcLive, dive > 0.001f) { if ((!arcLive || dive > 0.001f) && touch.zoom > 0f) touch.zoomGoal = 0f }
    val zoom = if (arcLive) touch.zoom else 0f
    // The sun dragged along the day takes the app's look with it (Settings › Look › by the clock), and back again.
    val sunDragged by remember { derivedStateOf { touch.scrub != null } }
    LaunchedEffect(arcLive, sunDragged, touch.backAt) {
        if (Motion.calm) return@LaunchedEffect
        while (true) {
            val m = if (arcLive) touch.draggedMinute(latestMinuteForLook.value, time.floatValue) else null
            AppLook.preview = m?.let { AppLook.lookAt(it) }
            if (m == null) break
            withFrameNanos { }
        }
    }
    DisposableEffect(Unit) { onDispose { AppLook.preview = null } }
    LaunchedEffect(blocks) { touch.settle(blocks) }
    val latestBlocks by rememberUpdatedState(blocks)
    val latestMinute by rememberUpdatedState(minute)
    val latestMissed by rememberUpdatedState(missed)
    val latestActions by rememberUpdatedState(actions)
    val arcLabels = remember(measurer, density) {
        ArcHours.map { measurer.measure(LanternDay.label(it).replace(" ", " "), TextStyle(fontSize = 9.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.2.sp)) }
    }
    val ringLabels = remember(measurer, density) {
        RingHours.map { measurer.measure(LanternDay.label(it).replace(" ", " "), TextStyle(fontSize = 9.sp, fontWeight = FontWeight.Medium)) }
    }
    val marks = remember(blocks, measurer, density) {
        blocks.associate { b ->
            b.id to (if (b.mark.isEmpty()) null else measurer.measure(b.mark, TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 15.sp)))
        }
    }

    // Lighting and releasing are moments, noticed when a block's phase changes while the home is open.
    val phases = blocks.map { LanternDay.phase(it, minute, blocks) }
    val seen = remember(blocks) { HashMap<String, LanternPhase>() }
    val releasedAt = remember(blocks) { mutableStateMapOf<String, Float>() }
    val litAt = remember(blocks) { mutableStateMapOf<String, Float>() }
    LaunchedEffect(phases) {
        val now = time.floatValue
        blocks.forEachIndexed { i, b ->
            val p = phases[i]
            val before = seen[b.id]
            if (before != null && before != p) {
                if (p == LanternPhase.DONE) releasedAt[b.id] = now else releasedAt.remove(b.id)
                if (p == LanternPhase.NOW) litAt[b.id] = now
            }
            seen[b.id] = p
        }
    }
    // The focus lantern lights the moment the focus screen is reached.
    val focusLitAt = remember(focus?.id) { mutableFloatStateOf(-100f) }
    LaunchedEffect(focus?.id, dive >= 0.99f) { if (dive >= 0.99f && focus != null) focusLitAt.floatValue = time.floatValue }

    BoxWithConstraints(modifier.fillMaxSize()) {
        val wPx = constraints.maxWidth.toFloat()
        val hPx = constraints.maxHeight.toFloat()
        val geo = StageGeo(wPx, hPx, dive, zoom)
        // The app's night look keeps the home in its night forest all day, under a sky that fades to black.
        val appNight = AppLook.night
        // The sky is the sky of the time the sun points at: now, or where it is dragged along the arc (and the app's
        // look goes with it, AppLook.preview). Read while drawing, so a drag only redraws.
        fun skyMinute(t: Float): Float = (if (arcLive) touch.draggedMinute(minute, t) else null) ?: minute
        fun nightAt(t: Float): Float = maxOf(LanternDay.nightness(skyMinute(t)), nightLook).let { it + (1f - it) * AppLook.k }

        Canvas(Modifier.fillMaxSize().testTag("home-stage")) {
            val t = time.floatValue
            val skyM = skyMinute(t)
            val night = nightAt(t)
            val look = AppLook.k
            val (skyTop, skyBottom) = skyAt(skyM).let { (a, b) -> lerp(a, Bamboo.NightTop, nightLook) to lerp(b, Bamboo.NightBottom, nightLook) }
                .let { (a, b) -> if (look <= 0f) a to b else lerp(a, DeepSkyTop, look) to lerp(b, DeepSkyBottom, look) }
            drawRect(Brush.verticalGradient(listOf(skyTop, skyBottom)))
            with(GroveArt) { beams(0.05f * (1f - night) * (1f - geo.f)) }
            if (night > 0.01f) stars(t, night * (1f - geo.f), geo.u)
            // The sky's clouds belong to the island; in the forest only their shadows are left on the floor.
            clouds(t, 0.10f * (1f - 0.55f * night) * (1f - geo.f), size.height * 0.10f, size.height * 0.30f)
            forestFloor(t, geo.f, night, geo.turf)

            // The day: ring behind the island, or the arc.
            val arcAlpha = geo.chrome
            var spot: LanternSpot? = null
            if (ring) {
                saturnRing(RingGeo(geo.idleC, geo.r, geo.u, minute), blocks, minute, t, arcAlpha, front = false, ringLabels, night, missed)
            } else {
                spot = dayArc(
                    ArcGeo(size.width, size.height, zoom), touch.shown(blocks), minute, t, night, arcAlpha, geo.idleC, geo.r,
                    arcLabels, marks, releasedAt, litAt, skip = focus?.id?.takeIf { dive > 0.001f },
                    touch = if (arcLive) touch else null, tilt = if (arcLive) tilt.floatValue else 0f, skipped = skipped,
                    notDone = notDone,
                )
                missedOnArc(ArcGeo(size.width, size.height, zoom), missed, arcAlpha)
            }

            with(GroveArt) { bubble(geo.bubbleC, geo.r * geo.bubbleScale, geo.bubbleAlpha) }
            val glowLevel = if (focus != null) 1.15f else 1f
            // Round 13: turned like a dial, the earth turns under the finger (the plant with it, below).
            val earthTurn = if (arcLive) touch.earthTurn(minute, t) else 0f
            rotate(earthTurn, pivot = geo.idleC) {
                islandToLand(geo.turf, geo.islandR, geo.landW, geo.z, glowLevel, night)
            }
            motes(t, geo.f, night, geo.turf)

            // The scheduled block's lantern leaves the arc (or ring) and glides down to hang over the land.
            if (focus != null && dive > 0.001f) {
                val from = spot ?: RingGeo(geo.idleC, geo.r, geo.u, minute).at(focus.start.toFloat()).let { LanternSpot(it, 0.3f, it.y - 6f * geo.u) }
                val k = geo.z
                val top = Offset(from.top.x + (geo.focusLanternTop.x - from.top.x) * k, from.top.y + (geo.focusLanternTop.y - from.top.y) * k)
                val sc = from.k + (geo.focusLanternK - from.k) * k
                val threadFrom = from.thread + (0f - from.thread) * k
                focusLantern(
                    focus, top, sc, focusLit, 0.35f + 0.65f * geo.f, t, geo.u, night, marks[focus.id], threadFrom,
                    since(focusLitAt.floatValue.takeIf { it > -50f }, t),
                )
            }
        }

        val dp = with(density) { 1.dp.toPx() }
        GrowingPlant(
            species, progress,
            Modifier.offset { IntOffset(geo.plantLeft.roundToInt(), geo.plantTop.roundToInt()) }
                .size((BOX_W * geo.plantScale / dp).dp, (BOX_H * geo.plantScale / dp).dp)
                .graphicsLayer {
                    // Round 13: the plant turns with the earth, round the bubble's middle.
                    val turn = if (arcLive) touch.earthTurn(minute, time.floatValue) else 0f
                    rotationZ = turn
                    if (turn != 0f) {
                        transformOrigin = TransformOrigin(
                            (geo.idleC.x - geo.plantLeft) / (BOX_W * geo.plantScale),
                            (geo.idleC.y - geo.plantTop) / (BOX_H * geo.plantScale),
                        )
                    }
                }
                .withered(withered),
        )

        if (ring) {
            Canvas(Modifier.fillMaxSize()) {
                saturnRing(RingGeo(geo.idleC, geo.r, geo.u, minute), blocks, minute, time.floatValue, geo.chrome, front = true, ringLabels, nightAt(time.floatValue), missed)
            }
        }

        // Round 10: the arc's moves, over the sky down to the bubble; and what they show, over everything.
        if (arcLive && dive < 0.01f) {
            Box(
                Modifier.fillMaxWidth().height(((geo.idleC.y - geo.r * 0.92f) / dp).dp).testTag("arc-touch").arcGestures(
                    touch, geo = { ArcGeo(wPx, hPx, touch.zoom) }, blocks = { latestBlocks }, minute = { latestMinute }, missed = { latestMissed },
                    time = { time.floatValue }, actions = { latestActions!! }, haptic = haptic, tick = { softTick(0.5f) },
                ),
            )
        }
        if (arcLive && geo.chrome > 0.01f) {
            Canvas(Modifier.fillMaxSize()) {
                // Round 12: the earth turned like a dial: its marks turn with the day, under the still warm dot.
                val tt = time.floatValue
                val turned = touch.draggedMinute(minute, tt) ?: minute
                dialMarks(geo.idleC, geo.r, (turned - minute) / 1440f * 360f, touch.dialShown(tt) * geo.chrome, geo.u)
                arcOverlay(
                    touch, ArcGeo(size.width, size.height, zoom), measurer, blocks, minute, time.floatValue, appNight || nightAt(time.floatValue) > 0.5f, geo.chrome,
                    info = { id -> latestActions?.info?.invoke(id) }, bubbleTop = geo.idleC.y - geo.r,
                )
            }
        }

        // A red piece tapped (round 10, step 8): ✓ or ✕ right there; ✓ counts it after all and the red goes.
        val red = touch.red
        if (red != null && arcLive && dive < 0.01f) {
            val at = ArcGeo(wPx, hPx, zoom).at(red.second)
            Row(
                Modifier.offset { IntOffset((at.x - 46f * dp).roundToInt().coerceIn(0, (wPx - 92f * dp).roundToInt()), (at.y + 12f * dp).roundToInt()) }
                    .testTag("arc-red"),
            ) {
                listOf(true, false).forEach { yes ->
                    Box(
                        Modifier.padding(horizontal = 3.dp).size(40.dp).clip(CircleShape)
                            .background(if (appNight) Color(0xFF0F1A18) else Color.White)
                            .clickable {
                                latestActions?.onRed?.invoke(red, yes)
                                touch.red = null
                            }
                            .testTag(if (yes) "arc-red-yes" else "arc-red-no"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(if (yes) "✓" else "✕", color = if (yes) Color(0xFF34B082) else Color(0xFFB84A42), fontSize = 18.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }

        // Tap the plant to choose the next one (C8): the bubble is the target while idle. Round 12: slide sideways on
        // it and the earth turns like a dial, the day with it (the arc's sun, the sky and the app's look).
        val dialOn = arcLive && dive < 0.01f
        if ((onPlantTap != null || dialOn) && dive < 0.01f) {
            val d = geo.r * 2f / dp
            val latestTap by rememberUpdatedState(onPlantTap)
            val r = geo.r
            Box(
                Modifier.offset { IntOffset((geo.idleC.x - geo.r).roundToInt(), (geo.idleC.y - geo.r).roundToInt()) }
                    .size(d.dp, d.dp)
                    .then(
                        if (dialOn) Modifier.earthDial(
                            touch, radius = { r }, minute = { latestMinute }, time = { time.floatValue },
                            onTap = { latestTap?.invoke() }, tick = dialTick,
                        ) else Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { latestTap?.invoke() },
                    )
                    .testTag("plant-tap"),
            )
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.stars(t: Float, night: Float, u: Float) {
    val calm = if (Motion.calm) 0f else 1f
    for (i in 0 until 46) {
        val x = ((i * 0.6180339f) % 1f) * size.width
        val y = ((i * 0.3819f + i * i * 0.0137f) % 1f) * size.height * 0.5f + size.height * 0.06f
        val tw = 0.65f + 0.35f * sin(t * (0.6f + (i % 5) * 0.21f) + i) * calm
        drawCircle(Color.White.copy(alpha = night * tw * (0.25f + 0.45f * ((i * 7) % 10) / 10f)), (0.5f + (i % 3) * 0.35f) * u, Offset(x, y))
    }
    with(GroveArt) { moon(Offset(size.width * 0.86f, size.height * 0.17f), size.width * 0.03f, night * 0.85f) }
}

// ---------------------------------------------------------------- previews

@Preview(widthDp = 400, heightDp = 860)
@Composable
private fun HomeStagePreview() {
    HomeStage(680f, LanternDay.sample, ring = false, dive = 0f, nightLook = 0f, species = PlantSpecies.of(0), progress = 100f)
}

@Preview(widthDp = 400, heightDp = 860)
@Composable
private fun HomeStageRingPreview() {
    HomeStage(980f, LanternDay.sample, ring = true, dive = 0f, nightLook = 0f, species = PlantSpecies.of(3), progress = 100f)
}

@Preview(widthDp = 400, heightDp = 860)
@Composable
private fun HomeStageFocusPreview() {
    HomeStage(
        680f, LanternDay.sample, ring = false, dive = 1f, nightLook = 0f, species = PlantSpecies.of(0), progress = 45f,
        focus = LanternDay.sample[1], focusLit = 2f,
    )
}

/** The night look's sky: deep teal at the top, black by the forest (AMOLED). */
private val DeepSkyTop = Color(0xFF0C2629)
private val DeepSkyBottom = Color(0xFF020A0B)
