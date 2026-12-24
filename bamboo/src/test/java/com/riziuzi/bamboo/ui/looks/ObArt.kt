package com.riziuzi.bamboo.ui.looks

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.riziuzi.bamboo.ui.dayNight
import com.riziuzi.bamboo.ui.lanterns.skyAt
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/*
 * Round 18: the five onboarding looks from paintings and crafts (the script is ObKit's, the same as the five from apps).
 */

/** Under a picture that ends [top] dp down: the title, the step's piece and its button. */
@Composable
private fun BoxScope.Below(m: ObM, st: ObStyle, top: Float, go: ObStyle = st, title: ObStyle = st, titleH: Int = 88, titleSize: Int = 24, plant: Boolean = true) {
    Column(Modifier.fillMaxSize().padding(top = top.dp).padding(horizontal = 24.dp)) {
        Box(Modifier.fillMaxWidth().height(titleH.dp)) { Swap(m, Modifier.fillMaxSize(), dx = 30.dp) { s -> ObTitle(m, title, s, size = titleSize) } }
        Box(Modifier.fillMaxWidth().weight(1f)) { Swap(m, Modifier.fillMaxSize()) { s -> ObBody(m, s, st, Modifier.fillMaxSize(), plant = plant) } }
        Box(Modifier.fillMaxWidth().height(54.dp)) { Swap(m, Modifier.fillMaxSize(), dx = 0.dp) { s -> ObGo(m, s, go) } }
        Spacer(Modifier.height(30.dp))
    }
}

// ================================================================ 6 · kamishibai

/**
 * 6 · Kamishibai, the paper theatre (Japan, 1930s street storytellers): a little wooden stage, its doors open, and a
 * painted card for each step. Pan sits on the stage's roof and tells it; a step ends the way kamishibai do, the card
 * pulled out sideways to show the next.
 */
@Composable
internal fun ObKamishibai(t: Float) {
    val m = ObM(t)
    val st = ObStyle(
        ink = dayNight(Color(0xFF2B2119), Color(0xFFF1E6D6)), accent = Color(0xFFC2402F),
        card = dayNight(Color(0xFFFFF8EC), Color(0xFF2A211B)), serif = true,
    )
    val bg = Brush.verticalGradient(listOf(dayNight(Color(0xFFF0E5D3), Color(0xFF1A1410)), dayNight(Color(0xFFE2D2B9), Color(0xFF0F0B08))))
    ObFrame(m) {
        Page(Modifier.background(bg)) {
            val stageH = lerpF(270f, 210f, heaviness(m))
            val stageTop = 92f
            Box(Modifier.fillMaxSize()) {
                Box(Modifier.align(Alignment.TopCenter).padding(top = stageTop.dp).width(340.dp).height(stageH.dp)) {
                    Stage(m, Modifier.fillMaxSize())
                }
                // Pan on the stage's roof, to the right.
                Pan(m, 180.dp, Modifier.align(Alignment.TopCenter).offset(x = 104.dp, y = (stageTop - 136f).dp))
                Below(m, st, stageTop + stageH + 18f, titleH = 0, plant = true)
            }
            Confetti(m)
        }
    }
}

@Composable
private fun Stage(m: ObM, modifier: Modifier) {
    val night = com.riziuzi.bamboo.ui.AppLook.night
    val wood = if (night) Color(0xFF5A3A22) else Color(0xFF8A5A34)
    val woodDark = if (night) Color(0xFF3A2414) else Color(0xFF5E3B20)
    Box(modifier) {
        Canvas(Modifier.fillMaxSize()) {
            // The doors, open to the sides.
            val dw = 26.dp.toPx()
            listOf(-1f, 1f).forEach { side ->
                val x = if (side < 0) 0f else size.width
                val p = Path().apply {
                    moveTo(x, 10.dp.toPx()); lineTo(x + side * -dw, 0f); lineTo(x + side * -dw, size.height); lineTo(x, size.height - 10.dp.toPx()); close()
                }
                drawPath(p, woodDark)
            }
            drawRoundRect(wood, Offset(dw, 0f), Size(size.width - 2 * dw, size.height), CornerRadius(10.dp.toPx()))
            drawRoundRect(woodDark, Offset(dw + 6.dp.toPx(), 6.dp.toPx()), Size(size.width - 2 * dw - 12.dp.toPx(), size.height - 12.dp.toPx()), CornerRadius(6.dp.toPx()))
        }
        // The card window.
        Box(Modifier.fillMaxSize().padding(horizontal = 38.dp, vertical = 14.dp).clip(RoundedCornerShape(4.dp))) {
            KCard(m, m.step, Modifier.fillMaxSize())
            if (m.trans < 1f && m.step > 0) {
                val k = obEase(m.trans)
                KCard(m, m.step - 1, Modifier.fillMaxSize().graphicsLayer { translationX = k * size.width * 1.05f })
            }
        }
    }
}

/** A painted card: flat colours, a picture for the step, its words at the top. */
@Composable
private fun KCard(m: ObM, s: Int, modifier: Modifier) {
    val ink = Color(0xFF2B2119)
    Box(modifier) {
        Canvas(Modifier.fillMaxSize()) { kArt(s, m) }
        Column(Modifier.fillMaxWidth().padding(top = 12.dp, start = 12.dp, end = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            val dark = s in listOf(5, 7)
            T(obSay(m, s), 21.sp, if (dark) Color(0xFFF6EBD9) else ink, FontWeight.Medium, align = TextAlign.Center, serif = true, line = 25.sp)
            Spacer(Modifier.height(4.dp))
            T(obSub(m, s), 13.sp, (if (dark) Color(0xFFF6EBD9) else ink).copy(alpha = 0.7f), align = TextAlign.Center)
        }
    }
}

private fun DrawScope.kArt(s: Int, m: ObM) {
    val w = size.width; val h = size.height
    val paper = Color(0xFFF7EEDD)
    when (s) {
        0 -> {
            drawRect(paper)
            drawCircle(Color(0xFFD9452B), h * 0.24f, Offset(w * 0.68f, h * 0.7f))
            hills(Color(0xFF7FA66A), h * 0.78f); hills(Color(0xFF4D7A52), h * 0.88f, 1.7f)
        }
        1 -> {
            drawRect(Color(0xFFEAF1DA))
            hills(Color(0xFF9CC27F), h * 0.86f)
            culm(w * 0.5f, h * (0.85f - 0.4f * m.grow.coerceAtLeast(if (m.step > 1) 1f else 0f)), h * 0.86f, 6.dp.toPx(), Color(0xFF3F7F33), leaves = 3)
        }
        2 -> {
            drawRect(paper)
            drawRect(Color(0xFFF4C48E), Offset(0f, h * 0.42f), Size(w / 2f, h * 0.58f))
            drawRect(Color(0xFF2F3B6B), Offset(w / 2f, h * 0.42f), Size(w / 2f, h * 0.58f))
            drawCircle(Color(0xFFE8663A), h * 0.12f, Offset(w * 0.25f, h * 0.72f))
            moon(Offset(w * 0.75f, h * 0.68f), h * 0.11f, Color(0xFFF3EFD8), Color(0xFF2F3B6B))
            val st = Seed(5); repeat(10) { drawCircle(Color.White.copy(alpha = 0.7f), 1.6f, Offset(w * (0.52f + st.f() * 0.46f), h * (0.47f + st.f() * 0.3f))) }
            hills(Color(0xFF6B5A4A).copy(alpha = 0.8f), h * 0.9f)
        }
        3 -> {
            drawRect(Color(0xFFF2E6D2))
            drawRect(Color(0xFF8A5A34), Offset(w * 0.18f, h * 0.74f), Size(w * 0.64f, 7.dp.toPx()))
            drawRect(Color(0xFF8A5A34), Offset(w * 0.22f, h * 0.74f), Size(5.dp.toPx(), h * 0.26f))
            drawRect(Color(0xFF8A5A34), Offset(w * 0.76f, h * 0.74f), Size(5.dp.toPx(), h * 0.26f))
            drawRoundRect(Color(0xFF4F7FB0), Offset(w * 0.34f, h * 0.64f), Size(w * 0.22f, h * 0.1f), CornerRadius(3f))
            drawRoundRect(Color(0xFFFFFFFF), Offset(w * 0.36f, h * 0.645f), Size(w * 0.18f, h * 0.025f), CornerRadius(2f))
            drawLine(Color(0xFF2B2119), Offset(w * 0.66f, h * 0.74f), Offset(w * 0.66f, h * 0.56f), 2.dp.toPx())
            drawArc(Color(0xFFE5B84B), 180f, 180f, true, Offset(w * 0.6f, h * 0.5f), Size(w * 0.12f, h * 0.12f))
        }
        4 -> {
            drawRect(Brush.verticalGradient(listOf(Color(0xFFF7C99A), Color(0xFFF3A575))))
            drawCircle(Color(0xFFFFE9A8), h * 0.13f, Offset(w * 0.5f, h * 0.76f))
            hills(Color(0xFF8C6A4A), h * 0.84f)
            drawRoundRect(Color(0xFF3FB98A), Offset(w * 0.25f, h * 0.88f), Size(w * 0.5f, h * 0.06f), CornerRadius(6f))
        }
        5 -> {
            drawRect(Color(0xFF26305A))
            val st = Seed(9); repeat(20) { drawCircle(Color.White.copy(alpha = 0.6f), 1.5f, Offset(st.f() * w, st.f() * h * 0.6f)) }
            drawRect(Color(0xFF151A33), Offset(w * 0.3f, h * 0.62f), Size(w * 0.4f, h * 0.38f))
            val roof = Path().apply { moveTo(w * 0.24f, h * 0.64f); lineTo(w * 0.5f, h * 0.48f); lineTo(w * 0.76f, h * 0.64f); close() }
            drawPath(roof, Color(0xFF151A33))
            listOf(0.38f, 0.56f).forEachIndexed { i, x -> drawRect(Color(0xFFFFC46B).copy(alpha = if (m.perms > i * 2) 1f else 0.25f), Offset(w * x, h * 0.72f), Size(w * 0.07f, h * 0.08f)) }
        }
        6 -> {
            drawRect(paper)
            drawCircle(Color(0xFFC2402F), h * 0.25f, Offset(w * 0.5f, h * 0.68f))
            val c = Offset(w * 0.5f, h * 0.7f); val u = h * 0.06f
            drawOval(paper, Offset(c.x - u * 1.05f, c.y - u * 0.1f), Size(u * 2.1f, u * 1.7f))
            listOf(-1.15f to -0.95f, 0f to -1.45f, 1.15f to -0.95f).forEach { (dx, dy) -> drawCircle(paper, u * 0.48f, c + Offset(dx * u, dy * u)) }
        }
        else -> {
            drawRect(Color(0xFF1C2448))
            val st = Seed(11); repeat(30) { drawCircle(Color.White.copy(alpha = 0.3f + 0.5f * st.f()), 1.4f, Offset(st.f() * w, st.f() * h)) }
            moon(Offset(w * 0.5f, h * 0.68f), h * 0.14f, Color(0xFFF3EFD8), Color(0xFF1C2448))
        }
    }
}

private fun DrawScope.hills(c: Color, y: Float, k: Float = 1f) {
    val p = Path().apply {
        moveTo(0f, y); quadraticTo(size.width * 0.25f * k, y - size.height * 0.16f, size.width * 0.5f, y - size.height * 0.03f)
        quadraticTo(size.width * 0.78f, y - size.height * 0.18f, size.width, y - size.height * 0.05f); lineTo(size.width, size.height); lineTo(0f, size.height); close()
    }
    drawPath(p, c)
}

// ================================================================ 7 · Sargent's lanterns

private val LANTERN_AT = listOf(
    0.07f to 130f, 0.93f to 110f, 0.13f to 214f, 0.87f to 196f, 0.05f to 300f, 0.95f to 282f,
    0.15f to 380f, 0.85f to 362f, 0.07f to 456f, 0.93f to 440f, 0.27f to 20f, 0.73f to 14f,
)

/**
 * 7 · Lanterns at dusk, after John Singer Sargent's Carnation, Lily, Lily, Rose (1885–86): a garden at the blue hour,
 * lilies and carnations, and a paper lantern that lights for every answer you give (twelve by the end).
 */
@Composable
internal fun ObLanterns(t: Float) {
    val m = ObM(t)
    val cream = Color(0xFFF6EBD9)
    val st = ObStyle(ink = cream, accent = Color(0xFFE8964A), onAccent = Color(0xFF2A1A10), card = Color(0xFF0E1A14).copy(alpha = 0.62f), serif = true)
    ObFrame(m) {
        Box(Modifier.fillMaxSize()) {
            Canvas(Modifier.fillMaxSize()) { garden(m) }
            Page(Modifier) {
                val panH = lerpF(240f, 170f, heaviness(m))
                Column(Modifier.fillMaxSize().padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Spacer(Modifier.height(26.dp))
                    Box(Modifier.fillMaxWidth().height(86.dp)) { Swap(m, Modifier.fillMaxSize(), dx = 30.dp) { s -> ObTitle(m, st, s, size = 25) } }
                    Box(Modifier.fillMaxWidth().height(panH.dp), contentAlignment = Alignment.Center) { Pan(m, (panH * 1.3f).dp, Modifier.offset(y = 10.dp)) }
                    Box(Modifier.fillMaxWidth().weight(1f)) { Swap(m, Modifier.fillMaxSize()) { s -> ObBody(m, s, st, Modifier.fillMaxSize()) } }
                    Box(Modifier.fillMaxWidth().height(54.dp)) { Swap(m, Modifier.fillMaxSize(), dx = 0.dp) { s -> ObGo(m, s, st) } }
                    Spacer(Modifier.height(30.dp))
                }
            }
            Confetti(m)
        }
    }
}

private fun DrawScope.garden(m: ObM) {
    val night = com.riziuzi.bamboo.ui.AppLook.night
    val top = if (night) Color(0xFF1A2B33) else Color(0xFF5E7F7A)
    val mid = if (night) Color(0xFF14231C) else Color(0xFF41604B)
    val low = if (night) Color(0xFF09120D) else Color(0xFF233A2A)
    drawRect(Brush.verticalGradient(listOf(top, mid, low)))
    // Leaves: soft dark dabs all over the lower half.
    val s = Seed(21)
    repeat(160) {
        val x = s.f() * size.width
        val y = size.height * (0.45f + 0.55f * s.f())
        val r = (4f + s.f() * 10f).dp.toPx()
        drawOval(lerpC(mid, Color(0xFF0B1A10), 0.3f + 0.5f * s.f()).copy(alpha = 0.55f), Offset(x - r, y - r * 0.4f), Size(r * 2f, r * 0.8f))
    }
    // Lilies (white trumpets) and carnations (pink dabs) along the bottom.
    repeat(18) {
        val x = s.f() * size.width
        val y = size.height * (0.84f + 0.15f * s.f())
        val r = (4f + s.f() * 4f).dp.toPx()
        drawLine(Color(0xFF2E4A30), Offset(x, y), Offset(x + 3f, y + 50.dp.toPx()), 1.5.dp.toPx())
        if (it % 3 == 0) drawCircle(Color(0xFFE98FA0).copy(alpha = 0.75f), r * 0.7f, Offset(x, y))
        else {
            val p = Path().apply { moveTo(x, y + r); lineTo(x - r, y - r * 0.6f); quadraticTo(x, y - r * 0.2f, x + r, y - r * 0.6f); close() }
            drawPath(p, Color(0xFFF4F1E6).copy(alpha = 0.5f))
        }
    }
    // The lanterns, one per answer.
    LANTERN_AT.forEachIndexed { i, (fx, y) ->
        val lit = m.answered > i
        val since = if (lit) 1f else 0f
        val pop = if (lit) obBack(((m.t - answerTime(i)) / 0.5f).coerceIn(0f, 1f)) else 0f
        val sway = sin(m.t * 1.3f + i) * 3.dp.toPx()
        val c = Offset(size.width * fx + sway, (y + 40f).dp.toPx())
        val r = (11f + (i % 3) * 2f).dp.toPx()
        drawLine(Color.Black.copy(alpha = 0.25f), Offset(c.x - sway, 0f), Offset(c.x, c.y - r), 0.8.dp.toPx())
        if (since > 0f) drawCircle(Brush.radialGradient(listOf(Color(0xFFFFB25A).copy(alpha = 0.45f * pop), Color.Transparent), c, r * 4.5f), r * 4.5f, c)
        val body = if (lit) lerpC(Color(0xFFE6A15A), Color(0xFFFFD8A0), 0.5f + 0.2f * sin(m.t * 3f + i)) else Color(0xFFB8A58C).copy(alpha = 0.16f)
        drawOval(body, Offset(c.x - r, c.y - r * 1.15f), Size(r * 2f, r * 2.3f))
        for (k in -1..1) drawLine(Color(0x33000000), Offset(c.x - r * 0.95f, c.y + k * r * 0.55f), Offset(c.x + r * 0.95f, c.y + k * r * 0.55f), 0.7.dp.toPx())
    }
}

private val ANSWER_T = listOf(9.6f, 15.0f, 17.0f, 19.3f, 23.3f, 30.0f, 32.7f, 36.3f, 37.3f, 38.3f, 39.3f, 45.4f)
private fun answerTime(i: Int) = ANSWER_T.getOrElse(i) { 99f }

// ================================================================ 8 · Yoshida's same view

/**
 * 8 · The same view at every hour, after Hiroshi Yoshida's Sailboats (1926), printed six times from morning to night:
 * one bay, its two boats and Pan on the rock, in the colours of the hour your answers are about.
 */
@Composable
internal fun ObYoshida(t: Float) {
    val m = ObM(t)
    val st = ObStyle(
        ink = dayNight(Color(0xFF26303A), Color(0xFFE6E9EE)), accent = Color(0xFF3B6EA5),
        card = dayNight(Color(0xFFFFFFFF), Color(0xFF1D222A)), serif = true,
    )
    val paper = dayNight(Color(0xFFF4EFE5), Color(0xFF121418))
    ObFrame(m) {
        Box(Modifier.fillMaxSize().background(paper)) {
            val viewH = lerpF(410f, 290f, heaviness(m))
            Box(Modifier.fillMaxWidth().height(viewH.dp)) {
                Canvas(Modifier.fillMaxSize()) { bay(roomMinute(m), m.t) }
                Pan(m, (viewH * 0.62f).dp, Modifier.align(Alignment.BottomStart).offset(x = 6.dp, y = (viewH * 0.13f).dp))
            }
            Below(m, st, viewH + 14f, titleSize = 24)
            Confetti(m)
        }
    }
}

/** A shin-hanga sky: peach at dawn, pale blue by day, orange at dusk, deep blue at night. */
private fun yoshidaSky(min: Float): Pair<Color, Color> {
    val d = ((min % 1440f) + 1440f) % 1440f
    val keys = listOf(
        0f to (Color(0xFF0E1630) to Color(0xFF26355E)), 330f to (Color(0xFF1B2448) to Color(0xFF3E4A78)),
        390f to (Color(0xFF8FA6C8) to Color(0xFFF5C3A0)), 480f to (Color(0xFF9CC3E0) to Color(0xFFF1E3C8)),
        720f to (Color(0xFF7FB4DE) to Color(0xFFDDEBF2)), 1050f to (Color(0xFF8FB0D2) to Color(0xFFF4D9B0)),
        1140f to (Color(0xFF5B6F9E) to Color(0xFFF0A070)), 1230f to (Color(0xFF1E2A52) to Color(0xFF4B4E80)),
        1440f to (Color(0xFF0E1630) to Color(0xFF26355E)),
    )
    for (i in 0 until keys.size - 1) {
        val (a, ca) = keys[i]; val (b, cb) = keys[i + 1]
        if (d in a..b) { val f = (d - a) / (b - a); return lerpC(ca.first, cb.first, f) to lerpC(ca.second, cb.second, f) }
    }
    return keys.last().second
}

private fun DrawScope.bay(min: Float, t: Float) {
    val (top, bottom) = yoshidaSky(min)
    val nightK = nightness(min)
    drawRect(Brush.verticalGradient(listOf(top, bottom), 0f, size.height * 0.62f), size = Size(size.width, size.height * 0.62f))
    // The sun or the moon, and its path on the water.
    val d = ((min % 1440f) + 1440f) % 1440f
    val dayF = (d - 360f) / (1140f - 360f)
    val horizon = size.height * 0.62f
    val body = if (nightK < 0.5f && dayF in 0f..1f) Offset(size.width * (0.15f + 0.7f * dayF), horizon - size.height * 0.5f * sin(PI.toFloat() * dayF) - 10f) else Offset(size.width * 0.72f, size.height * 0.2f)
    if (nightK < 0.5f) drawCircle(Color(0xFFFFE9B8), 16.dp.toPx(), body) else moon(body, 13.dp.toPx(), Color(0xFFF3EFD8), top)
    if (nightK > 0.3f) { val s = Seed(4); repeat(36) { drawCircle(Color.White.copy(alpha = nightK * (0.3f + 0.5f * s.f())), 1.3f, Offset(s.f() * size.width, s.f() * horizon * 0.8f)) } }
    // Far and near mountains, flat, in the hour's colours.
    val far = lerpC(bottom, Color(0xFF3D4D6E), 0.45f)
    val near = lerpC(bottom, Color(0xFF1F2A40), 0.7f)
    val p1 = Path().apply { moveTo(0f, horizon); lineTo(size.width * 0.18f, horizon - size.height * 0.16f); lineTo(size.width * 0.3f, horizon - size.height * 0.1f); lineTo(size.width * 0.46f, horizon - size.height * 0.24f); lineTo(size.width * 0.62f, horizon - size.height * 0.08f); lineTo(size.width, horizon - size.height * 0.12f); lineTo(size.width, horizon); close() }
    drawPath(p1, far)
    val p2 = Path().apply { moveTo(size.width * 0.55f, horizon); lineTo(size.width * 0.78f, horizon - size.height * 0.1f); lineTo(size.width, horizon - size.height * 0.05f); lineTo(size.width, horizon); close() }
    drawPath(p2, near)
    // The sea, with light streaks.
    drawRect(Brush.verticalGradient(listOf(lerpC(bottom, Color(0xFF2B4A6B), 0.4f), lerpC(top, Color(0xFF0F2238), 0.6f)), horizon, size.height), Offset(0f, horizon), Size(size.width, size.height - horizon))
    val s = Seed(8)
    repeat(40) {
        val y = horizon + (size.height - horizon) * s.f()
        val x = s.f() * size.width
        val near2 = kotlin.math.abs(x - body.x) < size.width * 0.12f
        drawLine(Color.White.copy(alpha = if (near2) 0.45f else 0.12f), Offset(x, y), Offset(x + (10f + 30f * s.f()).dp.toPx(), y), 1.4.dp.toPx(), cap = StrokeCap.Round)
    }
    // Two sailboats drifting.
    listOf(0.3f to 0.72f, 0.62f to 0.78f).forEachIndexed { i, (x0, y0) ->
        val x = size.width * (((x0 + t * 0.006f * (i + 1)) % 1.1f))
        val y = size.height * y0
        val sail = lerpC(Color(0xFFFFF3DC), Color(0xFF8A8FA8), nightK * 0.7f)
        val hull = lerpC(Color(0xFF3A2A20), Color(0xFF0E1018), nightK)
        drawPath(Path().apply { moveTo(x, y - 46.dp.toPx() * (1f - i * 0.2f)); lineTo(x, y); lineTo(x + 26.dp.toPx() * (1f - i * 0.2f), y); close() }, sail)
        drawPath(Path().apply { moveTo(x - 2.dp.toPx(), y - 38.dp.toPx() * (1f - i * 0.2f)); lineTo(x - 2.dp.toPx(), y); lineTo(x - 18.dp.toPx() * (1f - i * 0.2f), y); close() }, sail.copy(alpha = 0.85f))
        drawRoundRect(hull, Offset(x - 22.dp.toPx() * (1f - i * 0.2f), y), Size(52.dp.toPx() * (1f - i * 0.2f), 6.dp.toPx()), CornerRadius(3f))
    }
    // The rock Pan sits on.
    val rock = lerpC(Color(0xFF3E3A36), Color(0xFF0B0C10), nightK * 0.8f)
    drawPath(Path().apply { moveTo(0f, size.height * 0.86f); quadraticTo(size.width * 0.18f, size.height * 0.8f, size.width * 0.42f, size.height * 0.9f); lineTo(size.width * 0.46f, size.height); lineTo(0f, size.height); close() }, rock)
}

// ================================================================ 9 · Reiniger's silhouettes

private val TINTS = listOf(
    Color(0xFFF0B25A), Color(0xFFB7CF73), Color(0xFFE79A7C), Color(0xFF66B8AC),
    Color(0xFFF2A27B), Color(0xFFA493D6), Color(0xFFEAC56B), Color(0xFF6C7BC0),
)

/**
 * 9 · Cut-paper silhouettes, after Lotte Reiniger's The Adventures of Prince Achmed (1926): black lacy bamboo against
 * a coloured light that changes with every step, Pan on a black hill in the middle like a lit puppet.
 */
@Composable
internal fun ObSilhouette(t: Float) {
    val m = ObM(t)
    val night = com.riziuzi.bamboo.ui.AppLook.night
    val k = if (m.step == 0) 1f else obEase(m.trans)
    val tint0 = TINTS[(m.step - 1).coerceAtLeast(0)]
    val tint = lerpC(tint0, TINTS[m.step], k).let { if (night) lerpC(it, Color.Black, 0.5f) else it }
    val cream = Color(0xFFF6EBD9)
    val body = ObStyle(ink = cream, accent = lerpC(tint, Color.White, 0.25f).let { if (night) lerpC(it, Color.White, 0.4f) else it }, onAccent = Color(0xFF111111), card = Color(0xFF111111).copy(alpha = 0.9f))
    val go = ObStyle(ink = cream, accent = Color(0xFF111111), onAccent = cream, card = Color.Black)
    val title = ObStyle(ink = if (night) cream else Color(0xFF151515), accent = Color.Black, card = Color.Black, serif = true)
    ObFrame(m) {
        Box(Modifier.fillMaxSize()) {
            Canvas(Modifier.fillMaxSize()) {
                drawRect(Brush.radialGradient(listOf(lerpC(tint, Color.White, 0.35f), tint, lerpC(tint, Color.Black, 0.35f)), Offset(size.width / 2f, size.height * 0.3f), size.height * 0.75f))
                val shift = sin(m.step * 1.7f) * 8.dp.toPx() * (1f - k * 0.2f)
                culm(size.width * 0.03f + shift, size.height * 0.17f, size.height * 1.02f, 10.dp.toPx(), Color.Black, lean = 8f, leaves = 6)
                culm(size.width * 0.11f - shift, size.height * 0.3f, size.height * 1.02f, 6.dp.toPx(), Color.Black, lean = -4f, leaves = 4)
                culm(size.width * 0.97f - shift, size.height * 0.15f, size.height * 1.02f, 11.dp.toPx(), Color.Black, lean = -8f, leaves = 6)
                culm(size.width * 0.89f + shift, size.height * 0.32f, size.height * 1.02f, 6.dp.toPx(), Color.Black, lean = 4f, leaves = 4)
            }
            Page(Modifier) {
                val panH = lerpF(250f, 176f, heaviness(m))
                Column(Modifier.fillMaxSize().padding(horizontal = 30.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Spacer(Modifier.height(30.dp))
                    Box(Modifier.fillMaxWidth().height(86.dp)) { Swap(m, Modifier.fillMaxSize(), dx = 0.dp) { s -> ObTitle(m, title, s, size = 25) } }
                    Box(Modifier.fillMaxWidth().height(panH.dp), contentAlignment = Alignment.BottomCenter) {
                        Canvas(Modifier.width(250.dp).height(40.dp)) {
                            val p = Path().apply { moveTo(0f, size.height); quadraticTo(size.width / 2f, -size.height * 0.6f, size.width, size.height); close() }
                            drawPath(p, Color.Black)
                        }
                        Pan(m, (panH * 1.25f).dp, Modifier.offset(y = (panH * 0.12f).dp))
                    }
                    Spacer(Modifier.height(10.dp))
                    Box(Modifier.fillMaxWidth().weight(1f)) { Swap(m, Modifier.fillMaxSize(), dx = 0.dp) { s -> ObBody(m, s, body, Modifier.fillMaxSize()) } }
                    Box(Modifier.fillMaxWidth().height(54.dp)) { Swap(m, Modifier.fillMaxSize(), dx = 0.dp) { s -> ObGo(m, s, go) } }
                    Spacer(Modifier.height(30.dp))
                }
            }
            Confetti(m)
        }
    }
}

// ================================================================ 10 · ink bamboo

private class Stalk(val x: Float, val len: Float, val w: Float, val ink: Float, val lean: Float)

private val STALKS = listOf(
    Stalk(0.86f, 0.62f, 9f, 0.9f, -10f), Stalk(0.10f, 0.52f, 7f, 0.55f, 14f), Stalk(0.74f, 0.44f, 6f, 0.4f, 8f),
    Stalk(0.96f, 0.74f, 10f, 0.75f, -18f), Stalk(0.22f, 0.36f, 5f, 0.3f, -6f), Stalk(0.66f, 0.3f, 5f, 0.25f, -4f),
    Stalk(0.03f, 0.7f, 9f, 0.85f, 10f), Stalk(0.34f, 0.26f, 4f, 0.22f, 6f),
)

/**
 * 10 · Ink bamboo, after Zheng Banqiao (18th century): rice paper, and one more bamboo brushed in for every step, so
 * the grove is your progress. A red seal carries the step; Pan sits at the foot of it.
 */
@Composable
internal fun ObInk(t: Float) {
    val m = ObM(t)
    val night = com.riziuzi.bamboo.ui.AppLook.night
    val paper = if (night) Color(0xFF15140F) else Color(0xFFF3EEE2)
    val inkC = if (night) Color(0xFFDAD3C4) else Color(0xFF1C1B18)
    val vermilion = Color(0xFFC2402F)
    val st = ObStyle(ink = inkC, accent = vermilion, card = if (night) Color(0xFF221F18) else Color(0xFFFBF8F1), serif = true)
    ObFrame(m) {
        Box(Modifier.fillMaxSize().background(paper)) {
            Canvas(Modifier.fillMaxSize()) {
                val fib = Seed(31)
                repeat(70) { drawLine(inkC.copy(alpha = 0.035f), Offset(fib.f() * size.width, fib.f() * size.height), Offset(fib.f() * size.width, fib.f() * size.height), 0.8f) }
                STALKS.forEachIndexed { i, s ->
                    val start = Ob.STEP_AT.getOrElse(i) { 99f }
                    val k = obOut((m.t - start) / 1.1f)
                    if (k > 0f) inkStalk(s, k, inkC, m.t)
                }
            }
            Page(Modifier) {
                // The red seal with the step.
                Box(Modifier.padding(start = 22.dp, top = 14.dp).size(40.dp).clip(RoundedCornerShape(5.dp)).background(vermilion), contentAlignment = Alignment.Center) {
                    T("${m.step + 1}", 20.sp, Color(0xFFFBF3E8), FontWeight.Medium, serif = true)
                }
                val panH = lerpF(240f, 170f, heaviness(m))
                Column(Modifier.fillMaxSize().padding(horizontal = 26.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Spacer(Modifier.height(60.dp))
                    Box(Modifier.fillMaxWidth().height(84.dp)) { Swap(m, Modifier.fillMaxSize(), dx = 0.dp) { s -> ObTitle(m, st, s, size = 25) } }
                    Box(Modifier.fillMaxWidth().height(panH.dp), contentAlignment = Alignment.Center) { Pan(m, (panH * 1.3f).dp, Modifier.offset(y = 12.dp)) }
                    Box(Modifier.fillMaxWidth().weight(1f)) { Swap(m, Modifier.fillMaxSize(), dx = 0.dp) { s -> ObBody(m, s, st, Modifier.fillMaxSize()) } }
                    Box(Modifier.fillMaxWidth().height(54.dp)) { Swap(m, Modifier.fillMaxSize(), dx = 0.dp) { s -> ObGo(m, s, st) } }
                    Spacer(Modifier.height(30.dp))
                }
            }
            Confetti(m)
        }
    }
}

/** One brushed bamboo, drawn up from the bottom to [k] of its length, its leaves coming in at the end. */
private fun DrawScope.inkStalk(s: Stalk, k: Float, ink: Color, t: Float) {
    val bottom = size.height + 10f
    val top = size.height * (1f - s.len)
    val segs = 6
    val segH = (bottom - top) / segs
    val reach = bottom - (bottom - top) * k
    val w = s.w.dp.toPx()
    val c = ink.copy(alpha = s.ink)
    for (j in 0 until segs) {
        val y0 = bottom - j * segH
        val y1 = y0 - segH + w * 0.5f
        if (y0 < reach) break
        val yy1 = maxOf(y1, reach)
        val x0 = size.width * s.x + s.lean * (bottom - y0) / (bottom - top)
        val x1 = size.width * s.x + s.lean * (bottom - yy1) / (bottom - top)
        drawLine(c, Offset(x0, y0), Offset(x1, yy1), w * (1f - j * 0.07f), cap = StrokeCap.Butt)
        if (yy1 == y1) drawLine(c.copy(alpha = s.ink * 0.9f), Offset(x1 - w * 0.8f, y1 + 2f), Offset(x1 + w * 0.8f, y1 - 2f), w * 0.35f, cap = StrokeCap.Round)
    }
    // Leaves: tapered brush strokes in clusters near the top, once the stalk is mostly drawn.
    val lk = ((k - 0.65f) / 0.35f).coerceIn(0f, 1f)
    if (lk <= 0f) return
    val seed = Seed((s.x * 1000).toLong())
    repeat(3) { cl ->
        val y = top + segH * (0.6f + cl * 0.9f)
        val x = size.width * s.x + s.lean * (bottom - y) / (bottom - top)
        repeat(4) { j ->
            val dir = if ((j + cl) % 2 == 0) 1f else -1f
            val ang = (-30f + j * 22f + seed.f() * 12f + sin(t * 0.8f + j) * 2f) * dir
            val len = (24f + seed.f() * 22f).dp.toPx() * lk * (0.6f + s.ink * 0.5f)
            val a = Math.toRadians(ang.toDouble() + if (dir < 0) 180.0 else 0.0)
            val tip = Offset(x + cos(a).toFloat() * len, y + sin(a).toFloat() * len * 0.5f + len * 0.35f)
            val mid = Offset((x + tip.x) / 2f, (y + tip.y) / 2f)
            val n = Offset(-(tip.y - y), tip.x - x).let { it / (it.getDistance().coerceAtLeast(1f)) } * (len * 0.12f)
            val p = Path().apply { moveTo(x, y); quadraticTo(mid.x + n.x, mid.y + n.y, tip.x, tip.y); quadraticTo(mid.x - n.x * 0.4f, mid.y - n.y * 0.4f, x, y); close() }
            drawPath(p, ink.copy(alpha = s.ink * (0.75f + 0.25f * seed.f())))
        }
    }
}
