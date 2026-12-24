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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.riziuzi.bamboo.ui.dayNight
import com.riziuzi.bamboo.ui.home.CoinGlyph
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.sin

/*
 * Round 18 (your note on Hold to think · 4 · Petals): "more jiggling circles, like a paper drawing, still soft, but
 * not so symmetrical when breathing in; a cloud-like structure breathing in and out near the plant (keep the colour);
 * a lighter shade of green instead of pure black; and the hold: a slide in 'yes, hold', I swipe it right and hold it
 * there for the 20 seconds; then the whole screen swipes up with kinetics".
 *
 * Six clouds drawn like a pencil sketch (their outlines boil a little, eight times a second, as hand-drawn lines do),
 * each breathing on its own: a different swell, a little late after the one before, drifting its own way. The ground
 * is a soft green by day and a deep forest green at night. "Yes" is a slider: slide the knob right and keep holding it
 * at the end; the seconds count down on the knob. At 20 the whole page swipes up, with a spring, the words first and
 * the plant a beat behind, and the choice rises from below.
 */

internal const val SL_DRAG = 2.0f
internal const val SL_HOLD = 2.7f
internal const val SL_SECS = 20f
internal const val SL_UP = SL_HOLD + SL_SECS
internal const val SL_END = 27.5f

/** Where the slide-and-hold is at second [t]. */
internal class Slide(val t: Float) {
    /** The knob, 0 at the left to 1 at the right end. */
    val knob = obEase(((t - SL_DRAG) / (SL_HOLD - SL_DRAG)).coerceIn(0f, 1f))
    val u = (t - SL_HOLD).coerceIn(0f, SL_SECS)
    val holding = t >= SL_HOLD && t < SL_UP
    val held = u / SL_SECS
    val left = ceil(SL_SECS - u).toInt()
    private val c = u % 10f
    val breath = if (!holding) 0f else if (c < 4f) obEase(c / 4f) else obEase(1f - (c - 4f) / 6f)
    val inhaling = holding && c < 4f
    /** The swipe up: a spring from 0 to 1 (a little past, and back). */
    fun up(lag: Float = 0f): Float {
        val x = ((t - SL_UP - 0.25f - lag) / 1.1f).coerceIn(0f, 1f)
        return if (x <= 0f) 0f else 1f - exp(-5.5f * x) * cos(8.5f * x)
    }
    val think = ((u - 0.6f) / 1.0f).coerceIn(0f, 1f) * (1f - ((t - SL_UP) / 0.3f).coerceIn(0f, 1f))
    /** The plant screen's own words, gone once the slide starts. */
    val calm = 1f - ((t - SL_DRAG) / 0.5f).coerceIn(0f, 1f)
}

internal val SLIDE_PRESSES = listOf(Ob.Press(SL_DRAG - 0.05f, SL_UP, "knob", to = "knob-end", moveAt = SL_DRAG, moveUntil = SL_HOLD))

private val CloudA = Color(0xFF6FD0A6)
private val CloudB = Color(0xFF5AA9D6)

/** 4 · Petals, again: clouds, a green ground, slide and hold, then the swipe up. */
@Composable
internal fun HoldClouds(t: Float) {
    val m = Slide(t)
    val bg = Brush.verticalGradient(listOf(dayNight(Color(0xFFE3F2E7), Color(0xFF1B3B30)), dayNight(Color(0xFFCDE6D5), Color(0xFF12291F))))
    val ink = dayNight(Color(0xFF1C2E26), Color(0xFFE6F1EB))
    val accent = Color(0xFF2BA379)
    val H = LocalConfiguration.current.screenHeightDp.toFloat()
    FingerFrame(t, SLIDE_PRESSES) {
        Page(Modifier.background(bg)) {
            // The page that swipes away: the words first, the plant a beat behind, the buttons last.
            Column(Modifier.fillMaxSize().padding(horizontal = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.height(48.dp))
                Box(Modifier.fillMaxWidth().height(112.dp).graphicsLayer { translationY = -H.dp.toPx() * m.up() }, contentAlignment = Alignment.TopCenter) {
                    Column(Modifier.graphicsLayer { alpha = m.calm }, horizontalAlignment = Alignment.CenterHorizontally) {
                        T("25 min", 54.sp, ink, FontWeight.Light)
                        T("your bamboo is growing", 15.sp, ink.copy(alpha = 0.65f))
                    }
                    Column(Modifier.graphicsLayer { alpha = m.think; translationY = (1f - m.think) * 14.dp.toPx() }, horizontalAlignment = Alignment.CenterHorizontally) {
                        Spacer(Modifier.height(8.dp))
                        T("Is it worth your bamboo?", 24.sp, ink, FontWeight.Medium, align = TextAlign.Center, line = 30.sp)
                        Spacer(Modifier.height(10.dp))
                        T(if (m.inhaling) "breathe in" else "breathe out", 14.sp, ink.copy(alpha = 0.55f))
                    }
                }
                Box(Modifier.fillMaxWidth().height(330.dp).graphicsLayer { translationY = -H.dp.toPx() * m.up(0.08f) }, contentAlignment = Alignment.Center) {
                    Canvas(Modifier.fillMaxSize()) { clouds(m) }
                    Plant(Moment(0f), height = 150, swell = 0f)
                }
                Row(Modifier.graphicsLayer { alpha = m.calm }, verticalAlignment = Alignment.CenterVertically) {
                    AppIcon("I", Color(0xFFC2457A), 26.dp, grey = true)
                    Spacer(Modifier.width(10.dp))
                    T("open it now and it stops growing", 14.sp, ink.copy(alpha = 0.7f))
                }
                Spacer(Modifier.weight(1f))
                Column(Modifier.graphicsLayer { translationY = -H.dp.toPx() * m.up(0.16f) }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Btn("Keep growing", accent, Color.White, Modifier.fillMaxWidth().graphicsLayer { alpha = if (m.t >= SL_DRAG) 0.35f else 1f })
                    Spacer(Modifier.height(16.dp))
                    YesSlider(m, ink, accent)
                    Spacer(Modifier.height(30.dp))
                }
            }
            // The choice, rising from below with the same spring.
            val k = m.up(0.05f)
            if (k > 0f) {
                Column(
                    Modifier.fillMaxSize().graphicsLayer { translationY = H.dp.toPx() * (1f - k) }.padding(horizontal = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Spacer(Modifier.height(70.dp))
                    T("Still want Instagram?", 26.sp, ink, FontWeight.Medium)
                    Spacer(Modifier.height(8.dp))
                    T("Maths has 25 min to go", 15.sp, ink.copy(alpha = 0.6f))
                    Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                        Canvas(Modifier.size(260.dp)) { clouds(m, settle = true) }
                        Plant(Moment(0f), height = 120, swell = 0f)
                    }
                    Btn("Back to Maths", accent, Color.White, Modifier.fillMaxWidth())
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
                    Spacer(Modifier.height(44.dp))
                }
            }
        }
    }
}

/** "Yes": a knob to slide right and hold at the end; the seconds count down on it; a ✓ at the end. */
@Composable
private fun YesSlider(m: Slide, ink: Color, accent: Color) {
    val trackW = 290.dp
    val knob = 54.dp
    Box(Modifier.width(trackW).height(62.dp)) {
        Canvas(Modifier.fillMaxSize()) {
            val r = size.height / 2f
            drawRoundRect(ink.copy(alpha = 0.06f), cornerRadius = CornerRadius(r))
            // What the knob has passed, and then the 20 s filling the rest of the way.
            val pass = size.height + (size.width - size.height) * m.knob
            drawRoundRect(accent.copy(alpha = 0.16f + 0.18f * m.held), size = Size(pass, size.height), cornerRadius = CornerRadius(r))
            if (m.holding) {
                val ring = size.width - size.height
                drawRoundRect(accent.copy(alpha = 0.5f), size = Size(size.height + ring * m.held, size.height), cornerRadius = CornerRadius(r), style = Stroke(2.5.dp.toPx()))
            }
            drawRoundRect(ink.copy(alpha = 0.22f), cornerRadius = CornerRadius(r), style = Stroke(1.2.dp.toPx()))
        }
        T(
            "Yes · slide and hold 20 s", 14.sp, ink.copy(alpha = 0.7f * (1f - m.knob)),
            modifier = Modifier.align(Alignment.Center).offset(x = 22.dp),
        )
        if (m.holding) T("hold", 13.sp, ink.copy(alpha = 0.55f), modifier = Modifier.align(Alignment.CenterStart).padding(start = 24.dp))
        // Where the knob has to go (the finger's target).
        Box(Modifier.align(Alignment.CenterEnd).padding(end = 4.dp).size(knob).tgt("knob-end"))
        val x = (trackW - knob - 8.dp) * m.knob
        Box(
            Modifier.align(Alignment.CenterStart).offset(x = 4.dp + x).size(knob).clip(CircleShape).background(accent).let { if (m.t < SL_DRAG) it.tgt("knob") else it },
            contentAlignment = Alignment.Center,
        ) {
            when {
                m.t >= SL_UP -> Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(26.dp))
                m.holding -> T("${m.left}", 20.sp, Color.White, FontWeight.Medium, digits = true)
                else -> T("›", 26.sp, Color.White, FontWeight.Light)
            }
        }
    }
}

/**
 * Five clouds around the plant, drawn like a pencil sketch: each a few round puffs run together (bumpy on top, flatter
 * below), a soft fill, an outline, and a second fainter outline a little off. Each breathes in its own way: a
 * different swell, a little late after another, drifting its own way. Their outlines boil eight times a second.
 */
private fun DrawScope.clouds(m: Slide, settle: Boolean = false) {
    val d = size.minDimension
    val c = center
    val boil = floor(m.t * 8f)
    val spec = listOf(
        // x, y (of d), size (of d), swell, lag (s), drift x, drift y, flip
        floatArrayOf(-0.16f, 0.13f, 0.30f, 0.34f, 0.0f, -0.07f, 0.03f, 0f),
        floatArrayOf(0.22f, -0.17f, 0.24f, 0.50f, 0.45f, 0.06f, -0.06f, 1f),
        floatArrayOf(0.31f, 0.17f, 0.18f, 0.42f, 0.8f, 0.07f, 0.04f, 0f),
        floatArrayOf(-0.27f, -0.22f, 0.17f, 0.56f, 0.25f, -0.06f, -0.04f, 1f),
        floatArrayOf(0.0f, -0.37f, 0.13f, 0.40f, 0.6f, 0.01f, -0.07f, 0f),
    )
    spec.forEachIndexed { i, s ->
        val b = if (settle) 0.15f else breathAt(m.t - s[4])
        val col = lerp(CloudA, CloudB, i / 4f)
        val r = d * s[2] * (0.80f + s[3] * b)
        val o = c + Offset(d * (s[5] * b + s[0]), d * (s[6] * b + s[1]))
        val shape = cloud(o, r, i, boil, s[7] > 0.5f)
        drawPath(shape, col.copy(alpha = 0.30f))
        drawPath(shape, col.copy(alpha = 0.66f), style = Stroke(1.6.dp.toPx()))
        drawPath(cloud(o + Offset(1.8.dp.toPx(), -1.4.dp.toPx()), r * 1.015f, i + 7, boil + 3f, s[7] > 0.5f), col.copy(alpha = 0.28f), style = Stroke(1.dp.toPx()))
    }
}

/** The breath at [t] for the clouds (in 4 s, out 6 s, from the start of the hold), 0 outside the hold. */
private fun breathAt(t: Float): Float {
    val u = t - SL_HOLD
    if (u < 0f || u > SL_SECS) return 0f
    val c = u % 10f
    return if (c < 4f) obEase(c / 4f) else obEase(1f - (c - 4f) / 6f)
}

/** Puffs of a cloud, as (x, y, radius) of its size: a big one in the middle, smaller to the sides, a flat base. */
private val PUFFS = listOf(
    floatArrayOf(-0.62f, 0.18f, 0.34f), floatArrayOf(-0.28f, -0.12f, 0.46f), floatArrayOf(0.16f, -0.22f, 0.52f),
    floatArrayOf(0.56f, 0.04f, 0.38f), floatArrayOf(0.0f, 0.24f, 0.4f), floatArrayOf(0.78f, 0.26f, 0.22f),
)

/** One cloud: its puffs run together, each a slightly wobbly circle that changes a little with every [boil]. */
private fun cloud(c: Offset, r: Float, seed: Int, boil: Float, flip: Boolean): Path {
    var out = Path()
    PUFFS.forEachIndexed { k, pf ->
        val j = sin(boil * 1.7f + k * 2.3f + seed * 1.1f) * 0.035f
        val x = c.x + (if (flip) -pf[0] else pf[0]) * r
        val y = c.y + pf[1] * r
        val rr = pf[2] * r * (1f + j)
        val puff = Path()
        val n = 36
        for (q in 0..n) {
            val a = q / n.toFloat() * 2f * PI.toFloat()
            val w = 1f + 0.025f * sin(3f * a + boil * 0.9f + k) + 0.018f * sin(5f * a - boil * 1.3f + seed)
            val px = x + cos(a) * rr * w
            val py = y + sin(a) * rr * w
            if (q == 0) puff.moveTo(px, py) else puff.lineTo(px, py)
        }
        puff.close()
        out = if (k == 0) puff else Path().apply { op(out, puff, PathOperation.Union) }
    }
    // A flat-ish base, as clouds have.
    val base = Path().apply {
        addRoundRect(androidx.compose.ui.geometry.RoundRect(c.x - r * 0.72f, c.y + r * 0.05f, c.x + r * 0.9f, c.y + r * 0.5f, r * 0.22f, r * 0.22f))
    }
    return Path().apply { op(out, base, PathOperation.Union) }
}
