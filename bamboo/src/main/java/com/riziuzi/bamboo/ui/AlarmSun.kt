package com.riziuzi.bamboo.ui

import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.em
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.riziuzi.bamboo.ui.home.ZzGlyph
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin

/**
 * The colours of the alarm's sea and sun (round 10, your pick "Sun on the horizon", after Sugimoto's seascapes: sky,
 * sea and one line), in the day look and the night look. [bright0]..[bright2] are the sky once the day has begun.
 */
internal class SeaLook(
    val night: Boolean,
    val sky0: Color, val sky1: Color,
    val hz0: Color, val hzWarm: Color,
    val sea0: Color, val sea1: Color,
    val line: Color,
    val ink: Color, val ink2: Color,
    val core: Color, val edge: Color,
    val glow: Color, val rip: Color,
    val chip: Color, val chipInk: Color,
    val bright0: Color, val bright1: Color, val bright2: Color,
) {
    companion object {
        private val dayInk = Color(0xFF24312B)
        private val nightInk = Color(0xFFEDE5D7)
        val Day = SeaLook(
            false, Color(0xFFABC2CD), Color(0xFFD2DBD9), Color(236, 220, 198), Color(252, 225, 184),
            Color(0xFF8DA3A8), Color(0xFF5B737A), Color.White, dayInk, dayInk.copy(alpha = 0.6f),
            Color(0xFFFFE9AE), Color(0xFFF5B456), Color(255, 212, 140), Color.White, dayInk.copy(alpha = 0.08f), dayInk,
            Color(0xFF9EC3DA), Color(0xFFD6E4E6), Color(0xFFFBE6C4),
        )
        val Night = SeaLook(
            true, Color(0xFF000000), Color(0xFF05070A), Color(40, 28, 22), Color(104, 64, 38),
            Color(0xFF0A0B0C), Color(0xFF000000), Color(255, 214, 170), nightInk, nightInk.copy(alpha = 0.6f),
            Color(0xFFFFDDA0), Color(0xFFEEA457), Color(255, 170, 90), Color(255, 190, 130), Color.White.copy(alpha = 0.12f), nightInk,
            Color(0xFF03060A), Color(0xFF151A20), Color(0xFF5E3E2A),
        )

        fun of(night: Boolean) = if (night) Night else Day
    }
}

private const val TAU = (PI * 2).toFloat()
private fun seg(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f)
private fun bell(u: Float) = if (u <= 0f || u >= 1f) 0f else sin(PI.toFloat() * u)
private fun easeOut(t: Float) = 1f - (1f - t).pow(3)
private fun easeIO(t: Float) = if (t < 0.5f) 2f * t * t else 1f - (-2f * t + 2f).pow(2) / 2f
private fun mixF(a: Float, b: Float, k: Float) = a + (b - a) * k
private fun Color.a(x: Float) = copy(alpha = (alpha * x).coerceIn(0f, 1f))

/** The screen in the drawing's units: 400 wide and 860 high, the horizon at 600. */
private class Geo(val w: Float, val h: Float) {
    val u = w / 400f
    val v = h / 860f
    val hz = 600f * v
    val cx = w / 2f
}

/** The first knock, and one every [EVERY] seconds after it; five knocks raise the sun to its full height. */
private const val FIRST = 0.3f
private const val EVERY = 1.3f
private fun knockAt(i: Int) = FIRST + i * EVERY

/** After this many seconds a hand shows where to tap; it taps twice, rests, and again. */
private const val HINT = 4f
private const val HINT_CYCLE = 2.6f

/** After the tap: the sun rises to the middle, then the camera opens out of it. */
private const val RISE_FROM = 0.25f
private const val RISE_TO = 1.05f
private const val REVEAL_TO = 2.2f

/** Where the sun stands at [t] s: how far it has risen with the knocks, its hop, squash and glow. */
private class Ringing(val lv: Float, val hop: Float, val sx: Float, val sy: Float, val halo: Float, val last: Int)

private fun ringing(t: Float): Ringing {
    var lv = 0f
    for (i in 0 until 5) lv += easeOut(seg(t, knockAt(i), knockAt(i) + 0.9f))
    val n = floor((t - FIRST) / EVERY).toInt()
    var hop = 0f
    var sx = 1f
    var sy = 1f
    if (n >= 1) {
        val k = knockAt(n)
        val u = (t - k) / 0.5f
        if (u in 0f..1f) {
            hop = bell(u); sy = 1f + 0.05f * bell(u); sx = 1f - 0.03f * bell(u)
        }
        val l = (t - k - 0.5f) / 0.24f
        if (l in 0f..1f) {
            sx = 1f + 0.09f * bell(l); sy = 1f - 0.09f * bell(l)
        }
    }
    val since = if (n >= 0) t - knockAt(n) else 9f
    val halo = 0.55f + 0.35f * exp(-since * 2.6f) + 0.06f * sin(t * 2.2f)
    return Ringing(lv, hop, sx, sy, halo, n)
}

/** The push-up figure in the sun breathes up and down. */
private fun bob(t: Float) = 0.55f * (sin(t * TAU / 1.6f) + 1f) / 2f

/** Seconds since this was first shown, frame by frame; held at [still] in tests and previews. */
@Composable
private fun rememberClock(still: Float): MutableFloatState {
    val clock = remember { mutableFloatStateOf(still) }
    LaunchedEffect(Unit) {
        if (Motion.calm) return@LaunchedEffect
        var first = 0L
        while (true) withFrameNanos { n ->
            if (first == 0L) first = n - (still * 1e9f).toLong()
            clock.floatValue = (n - first) / 1e9f
        }
    }
    return clock
}

/** Sky, sea and one line: the horizon warms with [warm]; [bright] is the sky once the day has begun. */
private fun DrawScope.seascape(p: SeaLook, g: Geo, t: Float, warm: Float, bright: Boolean = false) {
    val top0 = if (bright) p.bright0 else p.sky0
    val top1 = if (bright) p.bright1 else p.sky1
    val hzCol = if (bright) p.bright2 else lerp(p.hz0, p.hzWarm, warm.coerceIn(0f, 1f))
    drawRect(Brush.verticalGradient(0f to top0, 0.55f to top1, 1f to hzCol, startY = 0f, endY = g.hz), size = Size(g.w, g.hz))
    val haze = 100f * g.v
    drawRect(
        Brush.verticalGradient(listOf(Color(255, 240, 220, 0), Color(255, 236, 210).a(if (p.night) 0.08f else 0.4f)), startY = g.hz - haze, endY = g.hz),
        topLeft = Offset(0f, g.hz - haze), size = Size(g.w, haze),
    )
    drawRect(Brush.verticalGradient(listOf(p.sea0, p.sea1), startY = g.hz, endY = g.h), topLeft = Offset(0f, g.hz), size = Size(g.w, g.h - g.hz))
    for (i in 0 until 36) {
        val y = g.hz + (3f + i.toFloat().pow(1.5f) * 1.12f) * g.v
        if (y > g.h) break
        drawRect(
            p.line.a((if (p.night) 0.04f else 0.11f) * (1f - i / 42f)),
            Offset(0f, y + sin(t * 0.7f + i * 1.3f) * 0.8f * g.v), Size(g.w, (if (i < 8) 1f else 1.6f) * g.v),
        )
    }
    drawRect(
        if (p.night) Color(255, 200, 150).a(0.12f) else Color.White.a(0.45f),
        Offset(0f, g.hz - 0.5f * g.v), Size(g.w, g.v.coerceAtLeast(1f)),
    )
}

/** Rings across the water, one from each of [times], for 2.4 s. */
private fun DrawScope.ripples(p: SeaLook, g: Geo, t: Float, times: List<Float>, k: Float) {
    if (k <= 0f) return
    clipRect(0f, g.hz + g.v, g.w, g.h) {
        for (t0 in times) {
            val a = (t - t0) / 2.4f
            if (a < 0f || a > 1f) continue
            val rx = (46f + a * 240f) * g.u
            val ry = rx * 0.13f
            val cy = g.hz + (12f + a * 30f) * g.v
            drawOval(
                p.rip.a((if (p.night) 0.55f else 0.8f) * (1f - a).pow(1.6f) * k),
                Offset(g.cx - rx, cy - ry), Size(2 * rx, 2 * ry), style = Stroke(1.9f * (1f - a * 0.5f) * g.u),
            )
        }
    }
}

/** The big time of the alarm pages: "6:30" large, and " am" behind it a third as high. */
internal fun bigTime(time: String): AnnotatedString = buildAnnotatedString {
    append(time.substringBefore(' '))
    if (' ' in time) withStyle(SpanStyle(fontSize = 0.32f.em, fontWeight = FontWeight.Medium)) { append(" " + time.substringAfter(' ')) }
}

/** Rings of light that leave the sun, one from each of [times], for 1.1 s. */
private fun DrawScope.airRings(p: SeaLook, c: Offset, r: Float, u: Float, t: Float, times: List<Float>) {
    for (t0 in times) {
        val a = (t - t0) / 1.1f
        if (a < 0f || a > 1f) continue
        drawCircle(p.glow.a(0.7f * (1f - a)), r + (6f + a * 50f) * u, c, style = Stroke((2.2f * (1f - a) + 0.6f) * u))
    }
}

/**
 * The sun: its glow, its path of light on the water, and the disc with the push-up figure in it ([fig]) or a ✓
 * ([check]). Below the horizon it is hidden unless [free].
 */
private fun DrawScope.sun(
    p: SeaLook, g: Geo, t: Float, c: Offset, r: Float, halo: Float,
    sx: Float = 1f, sy: Float = 1f, fig: Float = 1f, check: Float = 0f, free: Boolean = false,
) {
    val glowA = 0.6f * halo
    drawRect(
        Brush.radialGradient(
            0f to p.glow.a(glowA), 0.114f to p.glow.a(glowA), 0.424f to p.glow.a(0.2f * halo), 1f to p.glow.a(0f),
            center = c, radius = r * 4.4f,
        ),
    )
    for (i in 0 until 20) {
        val yy = g.hz + (6f + i * 12.5f) * g.v
        if (yy > g.h - 20f * g.v) break
        val ww = r * 1.6f * (1f - i / 22f) * (0.72f + 0.28f * sin(t * 1.7f + i * 2.1f))
        val a = ((if (p.night) 0.34f else 0.6f) * halo + 0.06f) * (1f - i / 20f)
        drawRoundRect(
            p.glow.a(a), Offset(c.x - ww / 2f + sin(t * 1.1f + i * 1.7f) * 4f * g.u, yy), Size(ww, 2.8f * g.v),
            CornerRadius(1.4f * g.v),
        )
    }
    val disc: DrawScope.() -> Unit = {
        withTransform({ translate(c.x, c.y); scale(sx, sy, pivot = Offset.Zero) }) {
            drawCircle(Brush.radialGradient(0f to p.core, 1f to p.edge, center = Offset(-r * 0.28f, -r * 0.34f), radius = r * 1.3f), r, Offset.Zero)
            drawCircle(Color.White.a(0.35f), r - 0.6f * g.u, Offset.Zero, style = Stroke(1.2f * g.u))
            if (fig > 0f) figure(3f * g.u, r * 0.32f, r * 0.8f, bob(t), Color.White.a(fig))
            if (check > 0f) {
                val tick = Path().apply {
                    moveTo(-r * 0.36f, r * 0.02f); lineTo(-r * 0.1f, r * 0.28f); lineTo(r * 0.4f, -r * 0.26f)
                }
                drawPath(tick, Color.White.a(check), style = Stroke(r * 0.12f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
    }
    if (free) disc() else clipRect(0f, 0f, g.w, g.hz) { disc() }
}

/**
 * The push-up figure in the sun, drawn bolder than the small glyph so it reads inside the disc: a plank from the feet
 * to the shoulders and the arm bending at [k] (0 up, 1 down), on its own line, baseline at [y].
 */
private fun DrawScope.figure(x: Float, y: Float, s: Float, k: Float, color: Color) {
    drawLine(color.a(0.45f), Offset(x - s * 0.8f, y), Offset(x + s * 0.8f, y), s * 0.06f, cap = StrokeCap.Round)
    val hand = Offset(x - s * 0.42f, y)
    val foot = Offset(x + s * 0.72f, y - s * 0.02f)
    val sh = Offset(x - s * 0.42f + k * s * 0.05f, y - mixF(0.44f, 0.15f, k) * s)
    val head = Offset(sh.x - s * 0.17f, sh.y - s * 0.05f)
    val elbow = Offset(mixF(hand.x, sh.x, 0.5f) + k * s * 0.17f, mixF(hand.y, sh.y, 0.5f) - k * s * 0.02f)
    val w = s * 0.13f
    drawLine(color, sh, foot, w, cap = StrokeCap.Round)
    val arm = Path().apply { moveTo(hand.x, hand.y); lineTo(elbow.x, elbow.y); lineTo(sh.x, sh.y) }
    drawPath(arm, color, style = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawCircle(color, s * 0.13f, head)
}

/** A pointing hand with its fingertip at [tip], pressing down by [press]. */
private fun DrawScope.hand(tip: Offset, u: Float, alpha: Float, press: Float) {
    if (alpha <= 0f) return
    val k = (1f - 0.07f * press) * u
    withTransform({
        translate(tip.x, tip.y + press * 5f * u)
        rotate(-0.32f * 180f / PI.toFloat(), pivot = Offset.Zero)
        scale(k, k, pivot = Offset.Zero)
    }) {
        val finger = Path().apply { addRoundRect(RoundRect(-7.5f, 0f, 7.5f, 48f, CornerRadius(7.5f))) }
        val palm = Path().apply {
            addRoundRect(RoundRect(-10f, 32f, 34f, 82f, CornerRadius(10f), CornerRadius(14f), CornerRadius(18f), CornerRadius(20f)))
        }
        // A soft shadow under it, then the hand.
        withTransform({ translate(0f, 4f) }) {
            drawPath(finger, Color.Black.a(0.16f * alpha))
            drawPath(palm, Color.Black.a(0.16f * alpha))
        }
        val skin = Color.White.a(0.95f * alpha)
        drawPath(finger, skin)
        drawPath(palm, skin)
        rotate(-0.5f * 180f / PI.toFloat(), pivot = Offset(-12f, 56f)) {
            drawOval(skin, Offset(-19.5f, 40f), Size(15f, 32f))
        }
        val crease = Color(40, 50, 45).a(0.16f * alpha)
        listOf(8f to 42f, 17f to 44f, 26f to 48f).forEach { (x, y) -> drawLine(crease, Offset(x, y), Offset(x, y + 13f), 1.2f) }
    }
}

/** A ring that opens out where the hand tapped. */
private fun DrawScope.tapRing(c: Offset, u: Float, k: Float) {
    if (k <= 0f || k >= 1f) return
    drawCircle(Color.White.a(0.85f * (1f - k)), (12f + k * 40f) * u, c, style = Stroke(2.5f * u))
}

/**
 * The first thing the alarm shows (round 10): the sun sits on the horizon with the push-up figure in it and the time
 * above. At every knock it hops, lands with a little squash and sends a ring across the water; after a few seconds
 * a hand shows where to tap. Tap the sun: it rises to the middle and the camera opens out of it ([onTap] at once, so
 * the camera can start; [onOpened] when the camera fills the screen). During the quiet minute ([quietLeft], the part
 * of it still to go) the sun sinks back to the line and rests, and a ring round zZ counts the minute down.
 * [waking] false hides zZ. At the end of a night [foot] stands in the place of zZ, at the bottom beside Toki ("Not yet"),
 * and [say] is what the line under the clock says instead of the date. [still] and [tappedAt] hold the moment shown in tests and previews.
 */
@Composable
internal fun SunOpening(
    time: String,
    date: String,
    night: Boolean,
    waking: Boolean,
    quietLeft: Float?,
    onTap: () -> Unit,
    onOpened: () -> Unit,
    onWaking: () -> Unit,
    still: Float = 5f,
    tappedAt: Float = -1f,
    say: String? = null,
    foot: (@Composable (Modifier) -> Unit)? = null,
) {
    val p = SeaLook.of(night)
    val clock = rememberClock(still)
    val tapAt = remember { mutableFloatStateOf(tappedAt) }
    val quietK by animateFloatAsState(if (quietLeft != null) 1f else 0f, tween(900), label = "quiet")
    val measurer = rememberTextMeasurer()
    val opened by rememberUpdatedState(onOpened)
    val tapped by rememberUpdatedState(onTap)
    LaunchedEffect(Unit) {
        if (Motion.calm) return@LaunchedEffect
        while (true) {
            withFrameNanos { }
            val at = tapAt.floatValue
            if (at >= 0f && clock.floatValue > at + REVEAL_TO) { opened(); break }
        }
    }
    val revealed = { val at = tapAt.floatValue; if (at < 0f) 0f else easeIO(seg(clock.floatValue, at + RISE_TO, at + REVEAL_TO)) }
    // Where the sun is now, for the tap.
    val sunNow = remember { floatArrayOf(0f, 0f, 0f) }
    Box(Modifier.fillMaxSize().testTag("alarm-sun")) {
        Canvas(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures { at ->
                        if (tapAt.floatValue >= 0f) return@detectTapGestures
                        val d = hypot(at.x - sunNow[0], at.y - sunNow[1])
                        // Generous: anywhere on or near the sun.
                        if (d < sunNow[2] * 2.6f) {
                            tapAt.floatValue = clock.floatValue
                            tapped()
                        }
                    }
                },
        ) {
            val t = clock.floatValue
            val g = Geo(size.width, size.height)
            val tap = tapAt.floatValue
            val tapped = tap >= 0f
            val q = quietK
            // The camera opens out of the sun: everything here is drawn around a growing hole.
            val k = revealed()
            val holeAt = Offset(g.cx, 430f * g.v)
            val far = hypot(g.cx, max(430f * g.v, g.h - 430f * g.v)) * 1.04f
            val hole = Path().apply { if (k > 0f) addOval(androidx.compose.ui.geometry.Rect(holeAt, mixF(62f * g.u, far, k))) }
            clipPath(hole, ClipOp.Difference) {
            val s = ringing(if (tapped) minOf(t, tap) else t)
            val calmSun = 1f - q
            val baseY = g.hz - (16f + s.lv * 9f * calmSun + s.hop * 20f * calmSun) * g.v
            val up = if (tapped) easeIO(seg(t, tap + RISE_FROM, tap + RISE_TO)) else 0f
            val press = if (tapped) bell(seg(t, tap, tap + 0.35f)) else 0f
            val c = Offset(g.cx, mixF(baseY, 430f * g.v, up))
            val r = mixF(48f, 62f, up) * g.u * (1f - 0.08f * press)
            sunNow[0] = c.x; sunNow[1] = c.y; sunNow[2] = r

            seascape(p, g, t, (s.lv / 5f) * calmSun + up * 0.3f)
            // Rings on the water from the last few knocks and landings (none after the tap or while quiet).
            val knocks = ArrayList<Float>(6)
            for (i in max(0, s.last - 2)..s.last) {
                knocks += knockAt(i)
                if (i >= 1 && knockAt(i) + 0.5f <= t) knocks += knockAt(i) + 0.5f
            }
            ripples(p, g, t, knocks, calmSun)
            val air = ArrayList<Float>(4)
            if (s.last >= 1 && q < 0.5f) air += knockAt(s.last)
            if (tapped) { air += tap; air += tap + 0.15f }
            airRings(p, c, r, g.u, t, air)
            sun(p, g, t, c, r, s.halo * (1f - 0.35f * q) + up * 0.5f, sx = mixF(s.sx, 1f, q), sy = mixF(s.sy, 1f, q))

            // The time and the date, fading as the sun rises.
            val clockA = 1f - (if (tapped) seg(t, tap + RISE_FROM, tap + RISE_FROM + 0.55f) else 0f)
            if (clockA > 0f) {
                val dy = -up * 30f * g.v
                val big = measurer.measure(bigTime(time), TabularDigits.copy(fontSize = (104f * g.u).toSp(), fontWeight = FontWeight.Light, color = p.ink))
                drawText(big, topLeft = Offset(g.cx - big.size.width / 2f, 262f * g.v + dy - big.firstBaseline), alpha = clockA)
                val small = measurer.measure(say ?: date, if (say == null) TextStyle(fontFamily = AppFont, fontSize = (17f * g.u).toSp(), color = p.ink2) else TextStyle(fontFamily = AppFont, fontWeight = FontWeight.Bold, fontSize = (22f * g.u).toSp(), color = p.ink))
                drawText(small, topLeft = Offset(g.cx - small.size.width / 2f, 300f * g.v + dy - small.firstBaseline), alpha = clockA)
            }

            // The hand: after a few seconds, while nothing has been tapped and it isn't the quiet minute.
            if (!tapped || t < tap + 0.45f) {
                val handA = seg(t, HINT, HINT + 0.4f) * (1f - q) * (if (tapped) 1f - seg(t, tap + 0.1f, tap + 0.45f) else 1f)
                if (handA > 0f) {
                    val come = easeOut(seg(t, HINT, HINT + 0.5f))
                    val target = Offset(c.x + 14f * g.u, c.y + 10f * g.v)
                    var pr = 0f
                    if (t >= HINT + 0.6f && !tapped) {
                        val cyc = (t - HINT - 0.6f) % HINT_CYCLE
                        listOf(0f, 0.7f).forEach { k ->
                            pr = max(pr, bell(seg(cyc, k, k + 0.28f)))
                            tapRing(target, g.u, seg(cyc, k + 0.1f, k + 0.8f))
                        }
                    }
                    if (tapped) pr = max(pr, press)
                    hand(Offset(target.x + (1f - come) * 70f * g.u, target.y + (1f - come) * 130f * g.v), g.u, handA, pr)
                }
            }

            }
            if (k > 0f) {
                val rad = mixF(62f * g.u, far, k)
                drawCircle(p.glow.a(0.25f * (1f - k)), rad + 6f * g.u, holeAt, style = Stroke(22f * (1f - k) * g.u + 2f))
                drawCircle(p.glow.a(0.85f * (1f - k)), rad, holeAt, style = Stroke(6f * (1f - k) * g.u + 1.5f))
            }
        }
        // Toki whistles on the shore, in the same corner as over the camera, and leaves for the quiet minute.
        if (quietK < 0.99f) {
            Friend(
                Pal.TOKI_WHISTLE,
                Modifier.align(Alignment.BottomStart).navigationBarsPadding().padding(start = 14.dp, bottom = 16.dp).size(116.dp)
                    .graphicsLayer { alpha = 1f - quietK },
            )
        }
        if (foot != null) {
            if (quietK < 0.5f) foot(Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(bottom = 6.dp).fillMaxWidth(0.62f).padding(end = 14.dp).graphicsLayer { alpha = (1f - quietK * 2f) * (1f - seg(revealed(), 0f, 0.4f)) })
        } else if (waking) {
            ZzChip(
                onWaking, chip = p.chip, ink = p.chipInk, left = quietLeft,
                modifier = Modifier.align(Alignment.TopCenter).graphicsLayer { alpha = 1f - seg(revealed(), 0.6f, 1f) },
            )
        }
    }
}

/**
 * zZ, top centre (the quiet minute): tap it for one silent minute. While the minute runs, a ring round it counts
 * down ([left] is the part still to go); it stays in the same place on every alarm screen.
 */
@Composable
internal fun ZzChip(onClick: () -> Unit, chip: Color, ink: Color, left: Float?, modifier: Modifier = Modifier) {
    Box(modifier.statusBarsPadding().padding(top = 20.dp).size(64.dp), contentAlignment = Alignment.Center) {
        if (left != null) {
            Canvas(Modifier.size(64.dp).testTag("gate-quiet")) {
                drawArc(ink, -90f, 360f * left.coerceIn(0f, 1f), false, style = Stroke(2.4.dp.toPx(), cap = StrokeCap.Round))
            }
        }
        Box(
            Modifier.size(52.dp).clip(CircleShape).background(chip).clickable(enabled = left == null, onClick = onClick).testTag("gate-waking"),
            contentAlignment = Alignment.Center,
        ) { ZzGlyph(24.dp, ink) }
    }
}

/**
 * The end (round 10): when the ring closes the screen floods with morning light and the sun rises over the sea with
 * a ✓. [still] holds the moment shown in tests and previews.
 */
@Composable
internal fun SunRisen(night: Boolean, still: Float = 3f) {
    val p = SeaLook.of(night)
    val clock = rememberClock(still)
    Canvas(Modifier.fillMaxSize().testTag("alarm-risen").graphicsLayer { alpha = easeIO(seg(clock.floatValue, 0f, 1.4f)) }) {
        val t = clock.floatValue
        val g = Geo(size.width, size.height)
        seascape(p, g, t, 1f, bright = true)
        val y = mixF(g.hz - 30f * g.v, 330f * g.v, easeOut(seg(t, 0f, 2f)))
        val r = 56f * g.u
        sun(p, g, t, Offset(g.cx, y), r, 1.1f, fig = 0f, check = seg(t, 1.1f, 1.7f), free = true)
        airRings(p, Offset(g.cx, y), r, g.u, t, listOf(1.4f, 1.75f))
        val flash = bell(seg(t, 0f, 0.9f))
        if (flash > 0f) drawRect(Color(255, 236, 200).a(0.45f * flash))
    }
}

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun SunOpeningPreview() {
    SunOpening("6:30 am", "Wed 23 Dec", night = false, waking = true, quietLeft = null, onTap = {}, onOpened = {}, onWaking = {}, still = 4.85f)
}

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun SunOpeningNightPreview() {
    SunOpening("6:30 am", "Wed 23 Dec", night = true, waking = true, quietLeft = null, onTap = {}, onOpened = {}, onWaking = {}, still = 4.85f)
}

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun SunOpeningQuietPreview() {
    SunOpening("6:31 am", "Wed 23 Dec", night = false, waking = true, quietLeft = 0.6f, onTap = {}, onOpened = {}, onWaking = {}, still = 2f)
}

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun SunOpeningRevealPreview() {
    Box(Modifier.fillMaxSize().background(Color(0xFF29221F))) {
        SunOpening("6:30 am", "Wed 23 Dec", night = false, waking = true, quietLeft = null, onTap = {}, onOpened = {}, onWaking = {}, still = 7.6f, tappedAt = 6f)
    }
}

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun SunRisenPreview() {
    SunRisen(night = false)
}

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun SunRisenNightPreview() {
    SunRisen(night = true)
}
