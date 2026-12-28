package com.riziuzi.bamboo.ui.lanterns

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.riziuzi.bamboo.data.BambooDb
import com.riziuzi.bamboo.ui.Bamboo
import com.riziuzi.bamboo.ui.CalmPill
import com.riziuzi.bamboo.ui.GroveArt
import com.riziuzi.bamboo.ui.LocalOpenMenu
import com.riziuzi.bamboo.ui.Motion
import com.riziuzi.bamboo.ui.lanterns.LanternArt.branch
import com.riziuzi.bamboo.ui.lanterns.LanternArt.glow
import com.riziuzi.bamboo.ui.lanterns.LanternArt.ignite
import com.riziuzi.bamboo.ui.lanterns.LanternArt.lightCone
import com.riziuzi.bamboo.ui.lanterns.LanternArt.lotusLantern
import com.riziuzi.bamboo.ui.lanterns.LanternArt.moonLantern
import com.riziuzi.bamboo.ui.lanterns.LanternArt.paperLantern
import com.riziuzi.bamboo.ui.lanterns.LanternArt.smooth
import com.riziuzi.bamboo.ui.lanterns.LanternArt.sparkle
import com.riziuzi.bamboo.ui.lanterns.LanternArt.thrownStars
import com.riziuzi.bamboo.ui.plants.BOX_H
import com.riziuzi.bamboo.ui.plants.BOX_W
import com.riziuzi.bamboo.ui.plants.GROUND_Y
import com.riziuzi.bamboo.ui.plants.GrowingPlant
import com.riziuzi.bamboo.ui.plants.PlantSpecies
import com.riziuzi.bamboo.ui.rememberLocal
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Minutes of the day that pass per second while "Play the day" runs (6 am to midnight in a minute). */
private const val PLAY_SPEED = 18f

/** Seconds a released lantern takes to rise from the branch to its place in the sky. */
private const val RISE_S = 7.5f

private const val PlantShare = 0.8f

/** Minutes after local midnight (with the seconds as a fraction) for an epoch time. */
internal fun minuteOf(ms: Long): Float {
    val t = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault())
    return t.hour * 60f + t.minute + t.second / 60f
}

/** Epoch ms for today at [minute] (local), for previews and renders. */
internal fun todayAt(minute: Int): Long =
    LocalDate.now().atStartOfDay(ZoneId.systemDefault()).plusMinutes(minute.toLong()).toInstant().toEpochMilli()

/**
 * Lantern sky (creativity, round 3): the day's schedule as lanterns hanging from a bamboo branch over the island.
 * The branch is the day, 6 am at its left end and midnight at its right. A block's lantern is lowered as its time
 * comes near, lights up when it starts (one paper band per 30-minute session, glowing from the bottom as they
 * finish), and when it ends it unties from the branch and rises as a sky lantern; by night the sky holds every
 * block you did today. Uses the Schedule's plan if there is one ("My plan"), otherwise a sample day.
 */
@Composable
fun LanternSkyScreen(clock: () -> Long = System::currentTimeMillis) {
    val ctx = LocalContext.current
    val dao = remember { BambooDb.get(ctx).dao() }
    val plan = rememberLocal("plan", eager = true) { dao.planFlow() }?.value ?: emptyList()
    // Your own plan by default (the sample day only when there is no plan yet).
    var usePlan by rememberSaveable { mutableStateOf(true) }
    val blocks = remember(plan, usePlan) { if (usePlan && plan.isNotEmpty()) LanternDay.fromPlan(plan) else LanternDay.sample }
    LanternSky(blocks, clock, hasPlan = plan.isNotEmpty(), usePlan = usePlan, onUsePlan = { usePlan = it })
}

/** Where things are this frame, so taps can find a lantern. Plain (not state): written while drawing. */
private class HitBoxes { val boxes = ArrayList<Pair<LanternBlock, Rect>>() }

@Composable
internal fun LanternSky(
    blocks: List<LanternBlock>,
    clock: () -> Long,
    hasPlan: Boolean = false,
    usePlan: Boolean = false,
    onUsePlan: (Boolean) -> Unit = {},
    startLive: Boolean = true,
) {
    val openMenu = LocalOpenMenu.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()

    // Animation time (seconds), read only while drawing so the frame redraws without recomposing.
    val time = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        val start = withFrameNanos { it }
        while (true) withFrameNanos { time.floatValue = (it - start) / 1e9f }
    }

    var live by rememberSaveable { mutableStateOf(startLive) }
    var playing by remember { mutableStateOf(false) }
    val liveMinute by produceState(minuteOf(clock())) {
        while (true) {
            value = minuteOf(clock())
            delay(1000)
        }
    }
    var demoMinute by rememberSaveable { mutableFloatStateOf(minuteOf(clock()).coerceIn(LanternDay.DAY_START.toFloat(), 1439.9f)) }
    LaunchedEffect(playing) {
        if (!playing) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (playing) withFrameNanos { now ->
            val dt = (now - last) / 1e9f
            last = now
            val next = demoMinute + dt * PLAY_SPEED
            if (next >= 1439.9f) { demoMinute = 1439.9f; playing = false } else demoMinute = next
        }
    }
    val minute = if (live) liveMinute else demoMinute

    // Lighting and releasing are moments: they are noticed when a block's phase changes while you watch.
    val phases = blocks.map { LanternDay.phase(it, minute, blocks) }
    val seen = remember(blocks) { HashMap<String, LanternPhase>() }
    val releasedAt = remember(blocks) { mutableStateMapOf<String, Float>() }
    val litAt = remember(blocks) { mutableStateMapOf<String, Float>() }
    val tappedAt = remember(blocks) { mutableStateMapOf<String, Float>() }
    LaunchedEffect(phases) {
        val now = time.floatValue
        blocks.forEachIndexed { i, b ->
            val p = phases[i]
            val before = seen[b.id]
            if (before != null && before != p) {
                if (p == LanternPhase.DONE) {
                    releasedAt[b.id] = now
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                } else releasedAt.remove(b.id)
                if (p == LanternPhase.NOW) litAt[b.id] = now
            }
            seen[b.id] = p
        }
    }

    var pill by remember { mutableStateOf<String?>(null) }
    var stage by remember { mutableStateOf(Rect.Zero) }
    var origin by remember { mutableStateOf(Offset.Zero) }
    val hits = remember { HitBoxes() }
    val night = LanternDay.nightness(minute)

    val marks = remember(blocks, density) {
        blocks.associate { b ->
            b.id to (if (b.mark.isEmpty()) null else measurer.measure(b.mark, TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 15.sp)))
        }
    }
    val tags = remember(blocks, density) {
        blocks.associate { b -> b.id to measurer.measure(LanternDay.label(b.start), TextStyle(fontSize = 8.sp, fontWeight = FontWeight.Medium)) }
    }

    Box(Modifier.fillMaxSize().testTag("lantern-sky").semantics { contentDescription = "Today's lanterns. " + LanternDay.line(blocks, minute) }) {
        Canvas(Modifier.fillMaxSize()) { sky(minute, night, time.floatValue) }

        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = openMenu) { Icon(Icons.Rounded.Menu, contentDescription = "Open menu", tint = Color.White) }
                Text("Lantern sky", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.weight(1f))
                if (hasPlan) {
                    SmallChip(if (usePlan) "My plan" else "Sample day", on = false, tag = "lantern-plan") { onUsePlan(!usePlan) }
                    Spacer(Modifier.width(12.dp))
                }
            }

            Box(Modifier.weight(1f).fillMaxWidth().onGloballyPositioned { stage = it.boundsInRoot() }.testTag("lantern-stage")) {
                val glowLevel = if (blocks.any { minute >= it.start && minute < it.end && it.kind == LanternKind.FOCUS }) 0.5f else 0.22f
                Canvas(Modifier.fillMaxSize()) {
                    val h = size.height * PlantShare
                    val sc = min(size.width / BOX_W, h / BOX_H)
                    val ground = Offset(size.width / 2f, (h - BOX_H * sc) / 2f + GROUND_Y * sc)
                    val halfW = 120f * sc
                    with(GroveArt) { spotlight(Offset(ground.x, ground.y + halfW * 0.1f), halfW * 1.6f, glowLevel) }
                    val r = halfW * 2f / 1.25f
                    with(GroveArt) { island(Offset(ground.x, ground.y - r * 0.18f), r) }
                }
                GrowingPlant(PlantSpecies.of(0), LanternDay.grown(blocks, minute), Modifier.fillMaxWidth().fillMaxHeight(PlantShare))
                // Taps find the lantern under the finger (drawn in the layer above, which takes no touches).
                Box(
                    Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { p ->
                        val at = Offset(p.x + stage.left - origin.x, p.y + stage.top - origin.y)
                        val hit = hits.boxes.lastOrNull { it.second.inflate(12f).contains(at) }?.first
                        if (hit != null) {
                            tappedAt[hit.id] = time.floatValue
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            pill = detail(hit, minute, blocks)
                        }
                    } },
                )
            }

            Controls(
                line = LanternDay.line(blocks, minute),
                minute = minute,
                live = live,
                playing = playing,
                onScrub = { live = false; playing = false; demoMinute = it },
                onPlay = {
                    if (live) { live = false; demoMinute = liveMinute.coerceIn(LanternDay.DAY_START.toFloat(), 1439.9f) }
                    if (!playing && demoMinute >= 1439f) demoMinute = LanternDay.DAY_START.toFloat()
                    playing = !playing
                },
                onLive = { live = true; playing = false },
            )
        }

        Canvas(Modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInRoot() }) {
            if (stage.width <= 0f) return@Canvas
            val local = Rect(stage.left - origin.x, stage.top - origin.y, stage.right - origin.x, stage.bottom - origin.y)
            lanterns(
                blocks = blocks, minute = minute, t = time.floatValue, stage = local, night = night,
                releasedAt = releasedAt, litAt = litAt, tappedAt = tappedAt, marks = marks, tags = tags, hits = hits,
            )
        }

        CalmPill(pill, onGone = { pill = null }, Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 60.dp))
    }
}

private fun detail(b: LanternBlock, minute: Float, blocks: List<LanternBlock>): String {
    val span = "${LanternDay.label(b.start)} – ${LanternDay.label(b.end)}"
    return when (LanternDay.phase(b, minute, blocks)) {
        LanternPhase.DONE -> "${b.name} · $span · in the sky"
        LanternPhase.NOW -> if (b.kind == LanternKind.FOCUS) "${b.name} · ${LanternDay.lit(b, minute).toInt()} of ${LanternDay.sessions(b)} half hours done" else "${b.name} · until ${LanternDay.label(b.end)}"
        else -> "${b.name} · $span" + if (b.kind == LanternKind.FOCUS) " · ${LanternDay.sessions(b)} half hours" else ""
    }
}

// ---------------------------------------------------------------- sky

private val DawnTop = lerp(Bamboo.IdleTop, Color(0xFFFFC7A0), 0.38f)
private val DawnBottom = lerp(Bamboo.IdleBottom, Color(0xFFFFE2B5), 0.18f)
private val GoldTop = lerp(Bamboo.IdleTop, Color(0xFFFFB061), 0.42f)
private val GoldBottom = lerp(Bamboo.IdleBottom, Color(0xFFFF9D66), 0.2f)
private val DuskTop = lerp(Bamboo.NightTop, Color(0xFF8A78B8), 0.45f)
private val DuskBottom = lerp(Bamboo.NightBottom, Color(0xFF5B4E7A), 0.3f)
private val RoseTop = lerp(GoldTop, DuskTop, 0.45f)
private val RoseBottom = lerp(GoldBottom, DuskBottom, 0.4f)

/**
 * Round 14 (your note: the evening went dark too quickly): the sky through the day, with more steps and a longer
 * evening: warm from 4 pm, gold at 6:30, rose at 7:20, dusk at 8:10, deep blue at 9, night by 10; dawn from 4:30 am.
 */
private val SkyKeys = listOf(
    Triple(0f, Bamboo.NightTop, Bamboo.NightBottom),
    Triple(270f, Bamboo.NightTop, Bamboo.NightBottom),
    Triple(330f, lerp(Bamboo.NightTop, DuskTop, 0.55f), lerp(Bamboo.NightBottom, DuskBottom, 0.55f)),
    Triple(390f, DawnTop, DawnBottom),
    Triple(450f, lerp(DawnTop, Bamboo.IdleTop, 0.6f), lerp(DawnBottom, Bamboo.IdleBottom, 0.6f)),
    Triple(540f, Bamboo.IdleTop, Bamboo.IdleBottom),
    Triple(960f, Bamboo.IdleTop, Bamboo.IdleBottom),
    Triple(1050f, lerp(Bamboo.IdleTop, GoldTop, 0.5f), lerp(Bamboo.IdleBottom, GoldBottom, 0.5f)),
    Triple(1110f, GoldTop, GoldBottom),
    Triple(1160f, RoseTop, RoseBottom),
    Triple(1210f, DuskTop, DuskBottom),
    Triple(1260f, lerp(DuskTop, Bamboo.NightTop, 0.55f), lerp(DuskBottom, Bamboo.NightBottom, 0.55f)),
    Triple(1320f, Bamboo.NightTop, Bamboo.NightBottom),
    Triple(1440f, Bamboo.NightTop, Bamboo.NightBottom),
)

/** The sky's two colours for each minute of the day: straight between the keys, then softened over 50 minutes, so
 *  no shade arrives with a jump or waits at a key. */
private val SkyTable: FloatArray by lazy {
    val n = 1440
    val raw = FloatArray(n * 6)
    for (m in 0 until n) {
        val i = SkyKeys.indexOfLast { it.first <= m }.coerceIn(0, SkyKeys.size - 2)
        val (m0, t0, b0) = SkyKeys[i]
        val (m1, t1, b1) = SkyKeys[i + 1]
        val f = ((m - m0) / (m1 - m0)).coerceIn(0f, 1f)
        val t = lerp(t0, t1, f)
        val b = lerp(b0, b1, f)
        raw[m * 6] = t.red; raw[m * 6 + 1] = t.green; raw[m * 6 + 2] = t.blue
        raw[m * 6 + 3] = b.red; raw[m * 6 + 4] = b.green; raw[m * 6 + 5] = b.blue
    }
    val w = 25
    val out = FloatArray(n * 6)
    for (m in 0 until n) for (c in 0 until 6) {
        var sum = 0f
        for (d in -w..w) sum += raw[((m + d + n) % n) * 6 + c]
        out[m * 6 + c] = sum / (2 * w + 1)
    }
    out
}

internal fun skyAt(minute: Float): Pair<Color, Color> {
    val m = ((minute % 1440f) + 1440f) % 1440f
    val i = m.toInt().coerceIn(0, 1439)
    val j = (i + 1) % 1440
    val f = m - i
    val k = SkyTable
    fun at(c: Int) = k[i * 6 + c] + (k[j * 6 + c] - k[i * 6 + c]) * f
    return Color(at(0), at(1), at(2)) to Color(at(3), at(4), at(5))
}

private fun DrawScope.sky(minute: Float, night: Float, t: Float) {
    val (top, bottom) = skyAt(minute)
    drawRect(Brush.verticalGradient(listOf(top, bottom)))
    with(GroveArt) { beams(0.04f * (1f - night)) }
    if (night > 0.01f) {
        for (i in 0 until 70) {
            val x = ((i * 0.6180339f) % 1f) * size.width
            val y = ((i * 0.3819f + i * i * 0.0137f) % 1f) * size.height * 0.62f + size.height * 0.04f
            val tw = 0.55f + 0.45f * sin(t * (0.6f + (i % 5) * 0.21f) + i)
            drawCircle(Color.White.copy(alpha = night * tw * (0.35f + 0.5f * ((i * 7) % 10) / 10f)), (0.6f + (i % 3) * 0.45f) * size.width / 400f, Offset(x, y))
        }
        with(GroveArt) { moon(Offset(size.width * 0.84f, size.height * 0.1f), size.width * 0.035f, night * 0.9f) }
    }
}

// ---------------------------------------------------------------- lanterns

private fun windAt(t: Float) = 0.6f * sin(0.31f * t) + 0.3f * sin(0.73f * t + 1f) + 0.1f * sin(1.9f * t + 2f)

private class Hang(val b: LanternBlock, val pivot: Offset, val w: Float, val h: Float, val n: Int)

private fun DrawScope.lanterns(
    blocks: List<LanternBlock>, minute: Float, t: Float, stage: Rect, night: Float,
    releasedAt: Map<String, Float>, litAt: Map<String, Float>, tappedAt: Map<String, Float>,
    marks: Map<String, TextLayoutResult?>, tags: Map<String, TextLayoutResult>, hits: HitBoxes,
) {
    val u = size.width / 400f
    val calm = if (Motion.calm) 0.3f else 1f
    hits.boxes.clear()

    // The island, as laid out in the stage (same fit as the plant).
    val ph = stage.height * PlantShare
    val sc = min(stage.width / BOX_W, ph / BOX_H)
    val ground = Offset(stage.left + stage.width / 2f, stage.top + (ph - BOX_H * sc) / 2f + GROUND_Y * sc)
    val island = ground.x to 120f * sc

    // Dusk settles on the island and plant (the lanterns stay bright).
    if (night > 0.01f) drawRect(Bamboo.NightBottom.copy(alpha = 0.42f * night), Offset(stage.left, stage.top), Size(stage.width, stage.height))

    val p0 = Offset(-8f * u, stage.top + stage.height * 0.10f)
    val p1 = Offset(size.width / 2f, stage.top - stage.height * 0.06f + sin(t * 0.4f) * 1.2f * u * calm)
    val p2 = Offset(size.width + 8f * u, stage.top + stage.height * 0.09f)
    val lowest = stage.top + stage.height * 0.40f

    // Where each lantern hangs on the branch, nudged apart when two blocks are close in time.
    val minDu = 30f * u / (size.width * 1.04f)
    var lastU = -1f
    val hangs = blocks.sortedBy { it.start }.map { b ->
        val bu = max(LanternDay.branchU(b.start), lastU + minDu)
        lastU = bu
        val n = LanternDay.sessions(b)
        val (w, h) = when (b.kind) {
            LanternKind.FOCUS -> 34f * u to (24f + 8f * n) * u
            LanternKind.NAP -> 26f * u to 26f * u
            LanternKind.SLEEP -> 34f * u to 34f * u
        }
        Hang(b, LanternArt.curve(p0, p1, p2, bu.coerceAtMost(0.97f)).first, w, h, n)
    }

    val index = blocks.withIndex().associate { it.value.id to it.index }
    fun rest(b: LanternBlock): Offset {
        val i = index[b.id] ?: 0
        // Around the plant and under the arch: the sides and the gaps either side of the crown, lower by night.
        val xs = floatArrayOf(0.10f, 0.29f, 0.90f, 0.71f, 0.08f, 0.92f)
        val dayY = floatArrayOf(0.17f, 0.05f, 0.21f, 0.06f, 0.33f, 0.36f)
        val nightY = floatArrayOf(0.22f, 0.11f, 0.29f, 0.13f, 0.42f, 0.45f)
        val x = size.width * (xs[i % 6] + (i / 6) * 0.07f) + sin(t * 0.13f + i * 2.1f) * 6f * u * calm
        val y = stage.top + stage.height * (dayY[i % 6] * (1f - night) + nightY[i % 6] * night) +
            sin(t * 0.09f + i * 1.3f) * 4f * u * calm
        return Offset(x, y)
    }

    // Where a hanging lantern's top is, and its swing (degrees) about the branch.
    fun hangTop(hg: Hang, drop: Float) = Offset(hg.pivot.x, hg.pivot.y + 18f * u + (lowest - hg.pivot.y - 18f * u) * drop)
    fun swing(hg: Hang, len: Float, i: Int): Float {
        val omega = 2f * PI.toFloat() / (2.6f + len / (140f * u))
        var a = (1.8f * sin(omega * t + i * 1.7f) + windAt(t) * 1.4f) * calm
        tappedAt[hg.b.id]?.let { s0 -> val s = t - s0; if (s in 0f..6f) a += 11f * exp(-s / 1.4f) * sin(s * 5f) }
        return a
    }

    // Sky lanterns: everything released, drawn behind the branch once they are well on their way.
    val rising = ArrayList<() -> Unit>()
    hangs.forEachIndexed { i, hg ->
        val b = hg.b
        if (LanternDay.phase(b, minute, blocks) != LanternPhase.DONE) return@forEachIndexed
        // Released before you looked: already resting (kept finite, since sin() of a huge number is NaN).
        val s = releasedAt[b.id]?.let { (t - it).coerceAtMost(1000f) } ?: 1000f
        if (s < 0.9f) return@forEachIndexed // still untying: drawn with the hanging ones
        val start = hangTop(hg, 1f)
        val end = rest(b)
        val k = smooth(0.9f, RISE_S, s)
        val ctrl = Offset(start.x + (if (end.x > start.x) 40f else -40f) * u, start.y - 150f * u)
        val a = 1f - k
        val pos = Offset(
            a * a * start.x + 2 * a * k * ctrl.x + k * k * end.x + sin(s * 1.7f) * 7f * u * (1f - k) * calm,
            a * a * start.y + 2 * a * k * ctrl.y + k * k * end.y,
        )
        val sz = 1f - (1f - (0.48f + 0.06f * night)) * k
        val m = smooth(0.5f, 2.4f, s)
        // It leaves bright (still carrying the release flare) and calms to a resting glow as it settles.
        val restGlow = 0.62f + 0.33f * night
        val glow = restGlow + (1.25f - restGlow) * (1f - smooth(1.2f, RISE_S, s))
        val draw = {
            // A thin trail of embers under the flame while it climbs.
            if (k < 0.85f) for (e in 0 until 7) {
                val age = ((s * 1.6f + e / 7f) % 1f)
                val ep = Offset(pos.x + sin(e * 2.3f + s * 3f) * 4f * u, pos.y + hg.h * sz * (1.05f + age * 0.9f))
                drawCircle(LanternArt.Ember.copy(alpha = 0.7f * (1f - age) * (1f - k / 0.85f)), (1.4f - age) * u * sz.coerceAtLeast(0.6f), ep)
            }
            rotate(4f * sin(s * 2.1f) * (1f - k) * calm + windAt(t) * 0.6f * calm, pivot = pos) {
                translate(pos.x, pos.y) {
                    scale(sz, pivot = Offset.Zero) {
                        if (b.kind == LanternKind.FOCUS) {
                            paperLantern(b, hg.w, hg.h, hg.n, 0f, glow, m, 0f, 1f - smooth(0.9f, 1.6f, s), t, u, night, marks[b.id], null, 0f)
                        } else {
                            val f = smooth(0.9f, 2.2f, s)
                            if (f < 1f) {
                                if (b.kind == LanternKind.NAP) lotusLantern(b, hg.w, 0.8f, t, u, 1f - f) else moonLantern(b, hg.w, 0.8f, t, u, 1f - f, night)
                            }
                            if (f > 0f) translate(0f, -4f * u) {
                                paperLantern(b, 28f * u, 38f * u, 1, 0f, glow * f, 1f, 0f, 0f, t, u, night, null, null, 0f)
                            }
                        }
                    }
                }
            }
            hits.boxes += b to Rect(pos.x - hg.w * sz, pos.y, pos.x + hg.w * sz, pos.y + hg.h * sz * 1.2f)
        }
        if (k < 0.45f) rising += draw else draw()
    }

    branch(p0, p1, p2, u, t, night)

    hangs.forEachIndexed { i, hg ->
        val b = hg.b
        val phase = LanternDay.phase(b, minute, blocks)
        val sRel = if (phase == LanternPhase.DONE) releasedAt[b.id]?.let { t - it } ?: return@forEachIndexed else -1f
        if (phase == LanternPhase.DONE && sRel >= 0.9f) return@forEachIndexed
        val drop = LanternDay.drop(b, minute)
        val top = hangTop(hg, drop)
        val len = top.y - hg.pivot.y
        val angle = swing(hg, len, i) + if (sRel >= 0f) 3f * sin(sRel * 9f) * (1f - sRel / 0.9f) else 0f
        val litS = litAt[b.id]?.let { t - it } ?: 99f
        val now = phase == LanternPhase.NOW || phase == LanternPhase.DONE
        val glowLevel = when {
            sRel >= 0f -> 1f + 0.35f * sin(PI.toFloat() * (sRel / 0.9f))
            now -> smooth(0f, 0.5f, litS) * (1f + 0.3f * sin(PI.toFloat() * (litS / 1.4f).coerceIn(0f, 1f)))
            phase == LanternPhase.NEXT -> 0.12f + 0.12f * night
            else -> 0.04f * night
        }
        val lit = if (now) LanternDay.lit(b, minute) else 0f

        rotate(angle, pivot = hg.pivot) {
            // The thread: taut while hanging; slack as the knot loosens before it lets go.
            val slack = if (sRel >= 0f) sRel / 0.9f else 0f
            val thread = Path().apply {
                moveTo(hg.pivot.x, hg.pivot.y)
                quadraticTo(hg.pivot.x + 6f * u * slack, (hg.pivot.y + top.y) / 2f, hg.pivot.x, top.y - 3f * u)
            }
            drawPath(thread, Color.White.copy(alpha = 0.55f + 0.2f * night), style = Stroke(0.9f * u))
            drawCircle(LanternArt.Lacquer.copy(alpha = 0.7f), 1.6f * u, hg.pivot)

            if (now && b.kind == LanternKind.FOCUS) lightCone(Offset(hg.pivot.x, top.y + hg.h), hg.w, ground.y, min(glowLevel, 1f))
            translate(hg.pivot.x, top.y) {
                when (b.kind) {
                    LanternKind.FOCUS -> paperLantern(
                        b, hg.w, hg.h, hg.n, lit, glowLevel, smooth(0.5f, 2.4f, sRel), smooth(0f, 0.6f, sRel),
                        1f, t, u, night, marks[b.id], tags[b.id], angle,
                    )
                    LanternKind.NAP -> lotusLantern(b, hg.w, glowLevel, t, u, 1f)
                    LanternKind.SLEEP -> moonLantern(b, hg.w, glowLevel, t, u, 1f, night)
                }
            }
        }
        // Rotated centre, for the light it throws and for taps.
        val a = angle * PI.toFloat() / 180f
        val cy = top.y + hg.h / 2f - hg.pivot.y
        val c = Offset(hg.pivot.x - sin(a) * cy, hg.pivot.y + cos(a) * cy)
        if (now && sRel < 0f) {
            thrownStars(c, hg.w, hg.h, ground.y, island, t, u, min(glowLevel, 1f) * calm)
            ignite(c, hg.h, litS, u)
        }
        hits.boxes += b to Rect(c.x - hg.w / 2f, c.y - hg.h / 2f, c.x + hg.w / 2f, c.y + hg.h / 2f + 14f * u)
    }

    rising.forEach { it() }

    // Fireflies by night, floating spores by day.
    for (i in 0 until 14) {
        val x = island.first + sin(t * (0.21f + i * 0.013f) + i * 1.7f) * island.second * 1.5f
        val y = ground.y - stage.height * (0.08f + 0.3f * ((sin(t * (0.13f + i * 0.01f) + i * 2.3f) + 1f) / 2f))
        val tw = (0.5f + 0.5f * sin(t * (1.3f + i * 0.17f) + i)) * calm
        if (night > 0.02f) {
            glow(Offset(x, y), 7f * u, Color(0xFFF7F0A0).copy(alpha = 0.4f * night * tw))
            drawCircle(Color(0xFFFFFBD6).copy(alpha = 0.9f * night * tw), 1.3f * u, Offset(x, y))
        }
        if (night < 0.98f && i % 2 == 0) {
            drawCircle(Color.White.copy(alpha = 0.35f * (1f - night) * (0.4f + 0.6f * tw)), 1.1f * u, Offset(x * 0.9f + 20f * u, y - stage.height * 0.12f))
        }
    }
}

// ---------------------------------------------------------------- controls

@Composable
private fun Controls(
    line: String, minute: Float, live: Boolean, playing: Boolean,
    onScrub: (Float) -> Unit, onPlay: () -> Unit, onLive: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.16f)).padding(horizontal = 16.dp, vertical = 7.dp)) {
            Text(line, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.testTag("lantern-line"))
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Box(
                Modifier.size(44.dp).clip(CircleShape).background(Color.White).clickable(onClick = onPlay).testTag("lantern-play"),
                contentAlignment = Alignment.Center,
            ) {
                Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, contentDescription = if (playing) "Pause the day" else "Play the day", tint = Bamboo.ActiveBottom)
            }
            Spacer(Modifier.width(12.dp))
            Slider(
                value = minute.coerceIn(LanternDay.DAY_START.toFloat(), 1440f),
                onValueChange = onScrub,
                valueRange = LanternDay.DAY_START.toFloat()..1440f,
                colors = SliderDefaults.colors(
                    thumbColor = Color.White, activeTrackColor = Color.White.copy(alpha = 0.85f), inactiveTrackColor = Color.White.copy(alpha = 0.25f),
                ),
                modifier = Modifier.weight(1f).testTag("lantern-slider"),
            )
            Spacer(Modifier.width(10.dp))
            Text(LanternDay.label(minute.toInt()), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(62.dp))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SmallChip(if (live) "● Live" else "Back to now", on = live, tag = "lantern-live", onClick = onLive)
            SmallChip(if (playing) "Playing the day" else "Play the day", on = playing, tag = "lantern-play-chip", onClick = onPlay)
        }
    }
}

@Composable
private fun SmallChip(text: String, on: Boolean, tag: String, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(50)).background(if (on) Color.White else Color.White.copy(alpha = 0.16f))
            .clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 6.dp).testTag(tag),
    ) {
        Text(text, color = if (on) Bamboo.ActiveBottom else Color.White, fontSize = 12.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium)
    }
}

@Preview(widthDp = 400, heightDp = 860)
@Composable
private fun LanternSkyPreview() {
    LanternSky(LanternDay.sample, clock = { todayAt(680) })
}

@Preview(widthDp = 400, heightDp = 860)
@Composable
private fun LanternSkyNightPreview() {
    LanternSky(LanternDay.sample, clock = { todayAt(1360) })
}

@Preview(widthDp = 400, heightDp = 200)
@Composable
private fun ControlsPreview() {
    Box(Modifier.background(Bamboo.IdleBottom)) {
        Controls("Polity · 3 of 5 · 1h 10m left", 680f, live = true, playing = false, onScrub = {}, onPlay = {}, onLive = {})
    }
}

@Preview(widthDp = 120, heightDp = 160)
@Composable
private fun SmallChipPreview() {
    Box(Modifier.background(Bamboo.IdleBottom).padding(12.dp)) { SmallChip("● Live", on = true, tag = "x") {} }
}
