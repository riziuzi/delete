package com.riziuzi.bamboo.ui.looks

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.riziuzi.bamboo.ui.Bamboo
import com.riziuzi.bamboo.ui.dayNight
import com.riziuzi.bamboo.ui.home.CoinGlyph
import com.riziuzi.bamboo.ui.lanterns.skyAt
import com.riziuzi.bamboo.ui.plants.GrowingPlant
import com.riziuzi.bamboo.ui.plants.PlantSpecies
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.sin

/*
 * Round 17 (your note on Blocking · 3 · Your plant: "show yes 20 seconds in a button below, which you need to hold,
 * then a breathing animation will start and a message to let you think of your decision. Give me 10 designs"; and on
 * the way out: "breathe, then choose, then 5 minutes for starting, then 5 minutes for 20 coins").
 *
 * One flow, ten looks. Instagram is opened during Maths (25 min left): the plant screen, with "Keep growing" and, under
 * it, "Yes · hold 20 s". Holding it is two slow breaths (in 4 s, out 6 s, twice) with one line to think about; let go
 * and it's back to the plant. After 20 s, the choice: back to Maths, or 5 minutes (the first 5 are free, every next
 * 5 costs 20 coins). Each look is a function of the time [t] in seconds, so it can be filmed frame by frame.
 */

internal const val HOLD_REST = 2f
internal const val HOLD_SECS = 20f
internal const val HOLD_END = 25.5f

/** Where the flow is at second [t]. */
internal class Moment(val t: Float) {
    /** Seconds held so far (0 to 20). */
    val u = (t - HOLD_REST).coerceIn(0f, HOLD_SECS)
    val holding = t >= HOLD_REST && t < HOLD_REST + HOLD_SECS
    val held = u / HOLD_SECS
    /** The choice coming in (0 to 1 over 0.6 s after the hold). */
    val chosen = ((t - HOLD_REST - HOLD_SECS) / 0.6f).coerceIn(0f, 1f)
    /** The finger coming down on the button just before the hold. */
    val touch = if (holding) 1f else ((t - (HOLD_REST - 0.5f)) / 0.5f).coerceIn(0f, 1f) * (1f - chosen)
    private val c = u % 10f
    /** The breath: 0 empty, 1 full. In for 4 s, out for 6 s. */
    val breath = if (!holding) 0f else if (c < 4f) ease(c / 4f) else ease(1f - (c - 4f) / 6f)
    val inhaling = holding && c < 4f
    val left = ceil(HOLD_SECS - u).toInt()
    /** The thinking line: comes in a second into the hold, stays until the choice. */
    val think = ((u - 0.6f) / 1.0f).coerceIn(0f, 1f) * (1f - chosen)
    /** The plant screen's own words, gone while holding. */
    val calm = 1f - ((t - HOLD_REST) / 0.5f).coerceIn(0f, 1f)
}

private fun ease(x: Float) = ((1 - cos(PI * x)) / 2).toFloat()

private val Pink = Color(0xFFC2457A)

/** How the hold is drawn: a long pill that fills, or a round button with the seconds. */
private enum class HoldKind { PILL, RING }

/**
 * The flow's frame, shared by all ten: the top words (the time left, then the thinking line and the breath), the
 * middle [scene] (the plant and the breathing picture), and the buttons. [ink] reads on the background, [accent]
 * fills the hold and the main button.
 */
@Composable
private fun HoldFlow(
    m: Moment, bg: Modifier, ink: Color, accent: Color, onAccent: Color, think: String,
    kind: HoldKind = HoldKind.PILL, sceneHeight: Int = 330, scene: @Composable BoxScope.() -> Unit,
) {
    Page(bg) {
        Column(Modifier.fillMaxSize().padding(horizontal = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(48.dp))
            Box(Modifier.fillMaxWidth().height(112.dp), contentAlignment = Alignment.TopCenter) {
                Column(Modifier.graphicsLayer { alpha = m.calm * (1f - m.chosen) }, horizontalAlignment = Alignment.CenterHorizontally) {
                    T("25 min", 54.sp, ink, FontWeight.Light)
                    T("your bamboo is growing", 15.sp, ink.copy(alpha = 0.65f))
                }
                Column(Modifier.graphicsLayer { alpha = m.think; translationY = (1f - m.think) * 14.dp.toPx() }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Spacer(Modifier.height(8.dp))
                    T(think, 24.sp, ink, FontWeight.Medium, align = TextAlign.Center, line = 30.sp)
                    Spacer(Modifier.height(10.dp))
                    T(if (m.inhaling) "breathe in" else "breathe out", 14.sp, ink.copy(alpha = 0.55f))
                }
                Column(Modifier.graphicsLayer { alpha = m.chosen }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Spacer(Modifier.height(14.dp))
                    T("Still want Instagram?", 24.sp, ink, FontWeight.Medium)
                    Spacer(Modifier.height(6.dp))
                    T("Maths has 25 min to go", 14.sp, ink.copy(alpha = 0.55f))
                }
            }
            Box(Modifier.fillMaxWidth().height(sceneHeight.dp), contentAlignment = Alignment.Center) { scene() }
            Row(Modifier.graphicsLayer { alpha = m.calm * (1f - m.chosen) }, verticalAlignment = Alignment.CenterVertically) {
                AppIcon("I", Pink, 26.dp, grey = true)
                Spacer(Modifier.width(10.dp))
                T("open it now and it stops growing", 14.sp, ink.copy(alpha = 0.7f))
            }
            Spacer(Modifier.weight(1f))
            Box(Modifier.fillMaxWidth().height(150.dp), contentAlignment = Alignment.BottomCenter) {
                // Before the choice: keep growing, and the hold under it.
                Column(Modifier.graphicsLayer { alpha = 1f - m.chosen }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Btn("Keep growing", accent, onAccent, Modifier.fillMaxWidth().graphicsLayer { alpha = if (m.holding) 0.35f else 1f })
                    Spacer(Modifier.height(16.dp))
                    if (kind == HoldKind.PILL) HoldPill(m, ink, accent) else HoldRing(m, ink, accent)
                    Spacer(Modifier.height(if (kind == HoldKind.PILL) 30.dp else 14.dp))
                }
                // After 20 s: back, or five minutes (free the first time).
                Column(Modifier.graphicsLayer { alpha = m.chosen; translationY = (1f - m.chosen) * 20.dp.toPx() }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Btn("Back to Maths", accent, onAccent, Modifier.fillMaxWidth())
                    Spacer(Modifier.height(12.dp))
                    Box(Modifier.fillMaxWidth().height(50.dp).clip(RoundedCornerShape(25.dp)).border(1.4.dp, ink.copy(alpha = 0.3f), RoundedCornerShape(25.dp)), contentAlignment = Alignment.Center) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            T("5 min", 15.sp, ink.copy(alpha = 0.8f), FontWeight.Medium)
                            Spacer(Modifier.width(8.dp))
                            T("free", 12.sp, accent, FontWeight.Medium, modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(accent.copy(alpha = 0.14f)).padding(horizontal = 8.dp, vertical = 2.dp))
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        T("then 5 min ·", 12.sp, ink.copy(alpha = 0.5f))
                        Spacer(Modifier.width(5.dp))
                        CoinGlyph(13.dp)
                        Spacer(Modifier.width(3.dp))
                        T("20", 12.sp, ink.copy(alpha = 0.5f))
                    }
                    Spacer(Modifier.height(14.dp))
                }
            }
        }
    }
}

/** "Yes · hold 20 s": a pill that fills from the left while it is held; the seconds left on it. */
@Composable
private fun HoldPill(m: Moment, ink: Color, accent: Color) {
    Box(Modifier.width(210.dp).height(44.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val r = size.height / 2f
            drawRoundRect(ink.copy(alpha = 0.05f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(r))
            if (m.held > 0f) {
                drawRoundRect(accent.copy(alpha = 0.32f), size = Size(size.height + (size.width - size.height) * m.held, size.height), cornerRadius = androidx.compose.ui.geometry.CornerRadius(r))
            }
            drawRoundRect(ink.copy(alpha = 0.28f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(r), style = Stroke(1.3.dp.toPx()))
        }
        T(if (m.holding) "${m.left} s" else "Yes · hold 20 s", 14.sp, ink.copy(alpha = 0.75f), digits = m.holding)
        Touch(m, dx = 74)
    }
}

/** A round hold: the seconds in the middle, a ring that fills, "hold" under it. */
@Composable
private fun HoldRing(m: Moment, ink: Color, accent: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(62.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val r = size.minDimension / 2f - 3.dp.toPx()
                drawCircle(ink.copy(alpha = 0.05f), r)
                drawCircle(ink.copy(alpha = 0.25f), r, style = Stroke(1.3.dp.toPx()))
                if (m.held > 0f) drawArc(accent, -90f, 360f * m.held, false, Offset(center.x - r, center.y - r), Size(2 * r, 2 * r), style = Stroke(3.5.dp.toPx(), cap = StrokeCap.Round))
            }
            T(if (m.holding) "${m.left}" else "20", 18.sp, ink.copy(alpha = 0.8f), FontWeight.Light, digits = true)
            Touch(m, dx = 22, dy = 20)
        }
        Spacer(Modifier.height(4.dp))
        T("yes · hold", 11.sp, ink.copy(alpha = 0.55f))
    }
}

/** Where the finger is: a soft disc, pressed in while held. */
@Composable
private fun BoxScope.Touch(m: Moment, dx: Int = 0, dy: Int = 0) {
    if (m.touch <= 0f) return
    Canvas(Modifier.size(46.dp).align(Alignment.Center).offset(dx.dp, dy.dp).graphicsLayer { alpha = m.touch; scaleX = 1.25f - 0.25f * m.touch; scaleY = scaleX }) {
        drawCircle(Color.White.copy(alpha = 0.28f), size.minDimension / 2f)
        drawCircle(Color.White.copy(alpha = 0.6f), size.minDimension / 2f, style = Stroke(1.5.dp.toPx()))
    }
}

/**
 * The plant this block grows (Jade bamboo, half grown, on its own mound), about [height] dp tall; it swells a little
 * with the breath. GrowingPlant leaves room above a half-grown plant to grow into, so it is drawn larger, from its foot
 * (at 79.5 % of its box), and centred.
 */
@Composable
internal fun BoxScope.Plant(m: Moment, height: Int = 210, swell: Float = 0.06f, y: Int = 0) {
    val box = height / 0.6935f
    Box(Modifier.align(Alignment.Center).offset(y = (box * 0.052f + y).dp).width((box * 0.535f).dp).height(box.dp)) {
        Box(Modifier.fillMaxSize().graphicsLayer { val s = 1.9f * (1f + swell * m.breath); scaleX = s; scaleY = s; transformOrigin = TransformOrigin(0.5f, 0.795f) }) {
            GrowingPlant(PlantSpecies.of(PlantSpecies.JADE_BAMBOO), 50f, Modifier.fillMaxSize(), settled = true, idleMotion = false, touch = false)
        }
    }
}

// ================================================================ five from apps

/** 1 · Forest, "Your plant" itself: the plant breathes with you, a soft light behind it swells and fades. */
@Composable
internal fun HoldPlant(t: Float) {
    val m = Moment(t)
    val ink = dayNight(Color(0xFF1C3A2C), Color(0xFFDDEFE4))
    HoldFlow(
        m, Modifier.background(Brush.verticalGradient(listOf(dayNight(Color(0xFFDDEFD6), Color(0xFF0F1D1A)), dayNight(Color(0xFFB9DEB0), Color(0xFF0A1412))))),
        ink, Color(0xFF2BA379), Color.White, "What did you open it for?",
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val glow = dayNight(Color(0xFFFFFFFF), Color(0xFF7FE0A8))
            drawCircle(Brush.radialGradient(listOf(glow.copy(alpha = 0.55f * m.breath), Color.Transparent), center, size.minDimension * (0.32f + 0.18f * m.breath)), size.minDimension * (0.32f + 0.18f * m.breath))
        }
        Plant(m, swell = 0.07f)
    }
}

/** 2 · one sec: a circle grows behind the plant as you breathe in and shrinks as you breathe out; a round hold. */
@Composable
internal fun HoldCircle(t: Float) {
    val m = Moment(t)
    val bg = dayNight(Color(0xFFF1F5F0), Color(0xFF0D1412))
    val ink = dayNight(Color(0xFF203029), Color(0xFFE4EFE8))
    HoldFlow(m, Modifier.background(bg), ink, Bamboo.Emerald, Color.White, "Will this help Maths?", HoldKind.RING) {
        Canvas(Modifier.fillMaxSize()) {
            val base = size.minDimension / 2f
            val r = base * (0.5f + 0.42f * m.breath)
            for (k in 3 downTo 1) drawCircle(Bamboo.Emerald.copy(alpha = 0.07f), r + k * 14.dp.toPx() * m.breath)
            drawCircle(Bamboo.Emerald.copy(alpha = 0.24f), r)
            drawCircle(Bamboo.Emerald.copy(alpha = 0.5f), r, style = Stroke(1.5.dp.toPx()))
        }
        Plant(m, height = 170, swell = 0.03f)
    }
}

/** 3 · Calm's tide: green water rises up the screen as you breathe in and sinks as you breathe out. */
@Composable
internal fun HoldTide(t: Float) {
    val m = Moment(t)
    val bg = dayNight(Color(0xFFEAF3F1), Color(0xFF071312))
    val water = dayNight(Color(0xFF7CCFB0), Color(0xFF1C5A4C))
    val ink = dayNight(Color(0xFF173A33), Color(0xFFDDF2EA))
    Box(Modifier.fillMaxSize().background(bg)) {
        Canvas(Modifier.fillMaxSize()) {
            val level = size.height * (0.86f - (0.12f + 0.36f * m.breath) * (if (m.chosen > 0f) 1f - m.chosen else 1f))
            for (layer in 0..1) {
                val p = Path()
                val amp = 8.dp.toPx() * (1f - layer * 0.4f)
                val ph = m.t * (1.1f + layer * 0.5f) + layer * 2f
                p.moveTo(0f, size.height)
                var x = 0f
                while (x <= size.width) { p.lineTo(x, level + layer * 14.dp.toPx() + amp * sin(x / size.width * 2f * PI.toFloat() * 1.4f + ph)); x += 6f }
                p.lineTo(size.width, size.height); p.close()
                drawPath(p, water.copy(alpha = if (layer == 0) 0.45f else 0.7f))
            }
        }
        HoldFlow(m, Modifier, ink, Color(0xFF1F8A6A), Color.White, "Breathe. The pull\nwill pass.") { Plant(m, swell = 0.03f) }
    }
}

/** 4 · Apple's Breathe: six petals open around the plant as you breathe in and fold as you breathe out. */
@Composable
internal fun HoldPetals(t: Float) {
    val m = Moment(t)
    val bg = dayNight(Color(0xFFF2F6F4), Color(0xFF000000))
    val ink = dayNight(Color(0xFF1E2B26), Color(0xFFE8EEEB))
    HoldFlow(m, Modifier.background(bg), ink, Color(0xFF2BA379), Color.White, "Is it worth your bamboo?", HoldKind.RING) {
        Canvas(Modifier.fillMaxSize()) {
            val o = 0.18f + 0.82f * m.breath
            val pr = size.minDimension * (0.15f + 0.07f * m.breath)
            val spin = 60f * m.breath
            for (k in 0 until 6) {
                val a = Math.toRadians((k * 60f + spin).toDouble())
                val c = center + Offset(cos(a).toFloat(), sin(a).toFloat()) * (pr * 1.05f * o)
                val col = lerp(Color(0xFF6FD0A6), Color(0xFF5AA9D6), k / 5f)
                drawCircle(col.copy(alpha = 0.38f), pr, c)
            }
        }
        Plant(m, height = 150, swell = 0.0f)
    }
}

/** 5 · The home's lantern: this block's lantern hangs over the plant and glows brighter as you breathe in. */
@Composable
internal fun HoldLantern(t: Float) {
    val m = Moment(t)
    val (top, bottom) = skyAt(if (night) 1290f else 965f)
    val ink = if (night) Color(0xFFF3EFD8) else Color(0xFF2A2018)
    HoldFlow(m, Modifier.background(Brush.verticalGradient(listOf(top, bottom))), ink, Color(0xFFE0703A), Color.White, "25 more minutes,\nthen it's yours.") {
        Canvas(Modifier.fillMaxSize()) {
            val c = Offset(size.width * 0.73f, size.height * 0.2f)
            val glow = 0.35f + 0.65f * m.breath
            drawLine(ink.copy(alpha = 0.35f), Offset(c.x, 0f), Offset(c.x, c.y - 26.dp.toPx()), 1.2.dp.toPx())
            drawCircle(Brush.radialGradient(listOf(Color(0xFFFFB25A).copy(alpha = 0.55f * glow), Color.Transparent), c, 90.dp.toPx() * (0.7f + 0.5f * m.breath)), 90.dp.toPx() * (0.7f + 0.5f * m.breath), c)
            drawOval(lerp(Color(0xFFD9502A), Color(0xFFFF9A4A), glow), Offset(c.x - 19.dp.toPx(), c.y - 25.dp.toPx()), Size(38.dp.toPx(), 50.dp.toPx()))
            for (k in -2..2) drawLine(Color(0x55000000), Offset(c.x - 19.dp.toPx(), c.y + k * 9.dp.toPx()), Offset(c.x + 19.dp.toPx(), c.y + k * 9.dp.toPx()), 0.8.dp.toPx())
            drawRect(Color(0xFF2A1A12), Offset(c.x - 9.dp.toPx(), c.y - 29.dp.toPx()), Size(18.dp.toPx(), 5.dp.toPx()))
            drawRect(Color(0xFF2A1A12), Offset(c.x - 9.dp.toPx(), c.y + 24.dp.toPx()), Size(18.dp.toPx(), 5.dp.toPx()))
        }
        Plant(m, swell = 0.04f, y = 18)
    }
}

// ================================================================ five from paintings

/** 6 · Ensō (Zen ink): one brush circle drawn round the plant through the 20 s; the ink swells with each breath. */
@Composable
internal fun HoldEnso(t: Float) {
    val m = Moment(t)
    val paper = dayNight(Color(0xFFF4EEE1), Color(0xFF14110D))
    val ink = dayNight(Color(0xFF1B1712), Color(0xFFEDE5D3))
    HoldFlow(m, Modifier.background(paper), ink, dayNight(Color(0xFF1B1712), Color(0xFFEDE5D3)), paper, "Notice the pull.\nLet it go.", HoldKind.RING) {
        Canvas(Modifier.fillMaxSize()) {
            val r = size.minDimension * 0.42f
            val sweep = 330f * (if (m.chosen > 0f) 1f else m.held)
            if (sweep > 0f) {
                val steps = (sweep / 2f).toInt().coerceAtLeast(1)
                for (k in 0 until steps) {
                    val f = k / steps.toFloat()
                    val a = Math.toRadians((-120f + sweep * f).toDouble())
                    val w = (7.dp.toPx() + 6.dp.toPx() * sin(PI.toFloat() * f) + 3.dp.toPx() * m.breath) * (if (f > 0.9f) (1f - f) * 10f else 1f)
                    drawCircle(ink.copy(alpha = 0.85f), w / 2f, center + Offset(cos(a).toFloat(), sin(a).toFloat()) * r)
                }
            }
            // The red seal, bottom right.
            drawRect(Color(0xFFB23A2A), Offset(size.width * 0.8f, size.height * 0.82f), Size(14.dp.toPx(), 14.dp.toPx()))
        }
        Plant(m, height = 180, swell = 0.03f)
    }
}

/** 7 · Hokusai's wave: a deep blue wave rises behind the plant as you breathe in and falls as you breathe out. */
@Composable
internal fun HoldWave(t: Float) {
    val m = Moment(t)
    val bg = dayNight(Color(0xFFEFE6D2), Color(0xFF0B1424))
    val prussian = Color(0xFF1F3B6E)
    val ink = dayNight(Color(0xFF1A2A44), Color(0xFFE6E9F0))
    HoldFlow(m, Modifier.background(bg), ink, prussian, Color.White, "Ride it out.") {
        Canvas(Modifier.fillMaxSize()) {
            val h = size.height * (0.18f + 0.42f * m.breath)
            val base = size.height * 0.92f
            val crest = Offset(size.width * 0.3f, base - h)
            val p = Path().apply {
                moveTo(0f, base)
                cubicTo(size.width * 0.05f, base - h * 0.4f, crest.x - 50.dp.toPx(), crest.y, crest.x, crest.y)
                cubicTo(crest.x + 40.dp.toPx(), crest.y - 6.dp.toPx(), crest.x + 50.dp.toPx(), crest.y + 26.dp.toPx(), crest.x + 28.dp.toPx(), crest.y + 30.dp.toPx())
                cubicTo(size.width * 0.6f, base - h * 0.3f, size.width * 0.8f, base - h * 0.15f, size.width, base - h * 0.2f)
                lineTo(size.width, base); close()
            }
            drawPath(p, prussian.copy(alpha = 0.9f))
            drawPath(p, Color.White.copy(alpha = 0.5f), style = Stroke(2.dp.toPx()))
            // Foam claws along the crest.
            for (k in 0 until 6) {
                val a = Math.toRadians((-160 + k * 30).toDouble())
                val c = crest + Offset(16.dp.toPx(), 12.dp.toPx())
                drawCircle(Color.White.copy(alpha = 0.85f), (if (k % 2 == 0) 3f else 4f).dp.toPx() * (0.6f + m.breath), c + Offset(cos(a).toFloat(), sin(a).toFloat()) * 22.dp.toPx())
            }
            // A small Fuji, far away, still.
            val f = Path().apply { moveTo(size.width * 0.62f, base); lineTo(size.width * 0.75f, base - 40.dp.toPx()); lineTo(size.width * 0.88f, base); close() }
            drawPath(f, prussian.copy(alpha = 0.35f))
        }
        Plant(m, height = 170, swell = 0.02f, y = -40)
    }
}

/** 8 · Rothko: two soft fields of colour; the line between them rises as you breathe in. */
@Composable
internal fun HoldRothko(t: Float) {
    val m = Moment(t)
    val upper = dayNight(Color(0xFFE9B872), Color(0xFF3A1F2B))
    val lower = dayNight(Color(0xFF3C7A5A), Color(0xFF0F2A22))
    val ink = dayNight(Color(0xFF2A1E12), Color(0xFFF1E6DA))
    Box(Modifier.fillMaxSize().background(dayNight(Color(0xFFD9A35E), Color(0xFF1C1016)))) {
        Canvas(Modifier.fillMaxSize()) {
            val line = size.height * (0.62f - 0.14f * m.breath)
            val pad = 18.dp.toPx()
            drawRoundRect(Brush.verticalGradient(listOf(upper, upper.copy(alpha = 0.7f)), 0f, line), Offset(pad, pad), Size(size.width - 2 * pad, line - pad - 6.dp.toPx()), androidx.compose.ui.geometry.CornerRadius(12.dp.toPx()))
            drawRoundRect(Brush.verticalGradient(listOf(lower.copy(alpha = 0.85f), lower), line, size.height), Offset(pad, line + 6.dp.toPx()), Size(size.width - 2 * pad, size.height - line - pad - 6.dp.toPx()), androidx.compose.ui.geometry.CornerRadius(12.dp.toPx()))
        }
        HoldFlow(m, Modifier, ink, dayNight(Color(0xFF2A1E12), Color(0xFFF1E6DA)), dayNight(Color(0xFFE9B872), Color(0xFF1C1016)), "Do you need it,\nor want it?") {
            Plant(m, swell = 0.03f)
        }
    }
}

/** 9 · Kusama: a field of dots that gathers in around the plant as you breathe in and spreads as you breathe out. */
@Composable
internal fun HoldKusama(t: Float) {
    val m = Moment(t)
    val bg = dayNight(Color(0xFFF6D33C), Color(0xFF0A0A0A))
    val dot = dayNight(Color(0xFF111111), Color(0xFFF6D33C))
    val ink = dayNight(Color(0xFF111111), Color(0xFFF6EFD2))
    Box(Modifier.fillMaxSize().background(bg)) {
        Canvas(Modifier.fillMaxSize()) {
            val s = Seed(9)
            val c = Offset(size.width / 2f, size.height * 0.42f)
            repeat(90) {
                val p = Offset(s.f() * size.width, size.height * (0.2f + s.f() * 0.52f))
                val r = (4f + s.f() * 11f).dp.toPx()
                val pull = 0.35f * m.breath
                drawCircle(dot.copy(alpha = 0.9f), r * (1f - 0.3f * m.breath), p + (c - p) * pull)
            }
            drawCircle(bg, size.minDimension * 0.33f, c)
        }
        HoldFlow(m, Modifier, ink, dayNight(Color(0xFF111111), Color(0xFFF6D33C)), bg, "One thing at a time.", HoldKind.RING) {
            Plant(m, height = 170, swell = 0.03f, y = 6)
        }
    }
}

/** 10 · Monet's water garden: rings spread over the pond from the plant's foot with every breath in. */
@Composable
internal fun HoldRipples(t: Float) {
    val m = Moment(t)
    val pond = dayNight(Color(0xFFBFD9D2), Color(0xFF0B1A1C))
    val deep = dayNight(Color(0xFF8DBDB6), Color(0xFF12302F))
    val ink = dayNight(Color(0xFF173430), Color(0xFFDCEFEA))
    HoldFlow(m, Modifier.background(Brush.verticalGradient(listOf(pond, deep))), ink, Color(0xFF2E8B7A), Color.White, "In a minute you may\nnot want it.") {
        Canvas(Modifier.fillMaxSize()) {
            val c = Offset(size.width / 2f, size.height * 0.86f)
            // Lily pads, still.
            val s = Seed(4)
            repeat(7) {
                val p = Offset(s.f() * size.width, size.height * (0.55f + s.f() * 0.4f))
                val r = (12f + s.f() * 14f).dp.toPx()
                drawOval(dayNight(Color(0xFF6E9E5E), Color(0xFF2B4A33)), Offset(p.x - r, p.y - r * 0.45f), Size(2 * r, r * 0.9f))
                if (it % 3 == 0) drawCircle(dayNight(Color(0xFFF2B8C8), Color(0xFFC98AA0)), r * 0.22f, p + Offset(r * 0.2f, -r * 0.1f))
            }
            // Rings: each breath in sends out one; older ones keep spreading and fade.
            if (m.holding || m.chosen > 0f) {
                for (k in 0..2) {
                    val age = (m.u - k * 10f).let { if (m.chosen > 0f) it + (m.t - HOLD_REST - HOLD_SECS) else it }
                    if (age < 0f) continue
                    for (j in 0..2) {
                        val a = age - j * 0.9f
                        if (a <= 0f) continue
                        val r = 14.dp.toPx() + a * 16.dp.toPx()
                        val alpha = (0.6f * (1f - a / 11f)).coerceIn(0f, 0.6f)
                        drawOval(Color.White.copy(alpha = alpha), Offset(c.x - r, c.y - r * 0.32f), Size(2 * r, r * 0.64f), style = Stroke(1.6.dp.toPx()))
                    }
                }
            }
        }
        Plant(m, swell = 0.04f)
    }
}

internal val HOLD_LOOKS: List<Pair<String, @Composable (Float) -> Unit>> = listOf(
    "hold1" to { t -> HoldPlant(t) },
    "hold2" to { t -> HoldCircle(t) },
    "hold3" to { t -> HoldTide(t) },
    "hold4" to { t -> HoldPetals(t) },
    "hold5" to { t -> HoldLantern(t) },
    "hold6" to { t -> HoldEnso(t) },
    "hold7" to { t -> HoldWave(t) },
    "hold8" to { t -> HoldRothko(t) },
    "hold9" to { t -> HoldKusama(t) },
    "hold10" to { t -> HoldRipples(t) },
)
