package com.riziuzi.bamboo.ui.looks

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.riziuzi.bamboo.ui.Bamboo
import com.riziuzi.bamboo.ui.lanterns.skyAt
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/*
 * Round 15 · the empty Schedule, more creative: ten backdrops for the ghost day you liked (round 14), each in the
 * home's sky as it is at that minute, with grain or paper in it. 1 – 5 from app designers (5 is your a5, made real),
 * 6 – 10 from artists. Test-only until one is closed; TodayLooksFrames films each at dawn, noon, dusk and night.
 */

/** The four moments each design is filmed at: 6:20 am, 12:30 pm, 5:55 pm, 10 pm. */
internal val SCHEDULE_TIMES = listOf(380f, 750f, 1075f, 1320f)

// ------------------------------------------------------------------ texture

private val noise: ImageBitmap by lazy {
    val n = 192
    val r = java.util.Random(3)
    val px = IntArray(n * n) { val v = 70 + r.nextInt(116); android.graphics.Color.argb(255, v, v, v) }
    android.graphics.Bitmap.createBitmap(px, n, n, android.graphics.Bitmap.Config.ARGB_8888).asImageBitmap()
}

/** Film grain over everything drawn so far. */
private fun DrawScope.grain(alpha: Float) =
    drawRect(ShaderBrush(ImageShader(noise, TileMode.Repeated, TileMode.Repeated)), alpha = alpha, blendMode = BlendMode.Overlay)

/** Paper fibres: short soft curls scattered over the page. */
private fun DrawScope.fibres(color: Color, n: Int, seed: Int, maxA: Float = 0.12f) {
    val r = java.util.Random(seed.toLong())
    repeat(n) {
        val x = r.nextFloat() * size.width
        val y = r.nextFloat() * size.height
        val len = (6 + r.nextFloat() * 22).dp.toPx()
        val a = r.nextFloat() * 2f * PI.toFloat()
        val p = Path().apply {
            moveTo(x, y)
            quadraticTo(x + cos(a + 0.6f) * len * 0.5f, y + sin(a + 0.6f) * len * 0.5f, x + cos(a) * len, y + sin(a) * len)
        }
        drawPath(p, color.copy(alpha = 0.03f + r.nextFloat() * maxA), style = Stroke(0.5.dp.toPx() + r.nextFloat() * 0.6.dp.toPx(), cap = StrokeCap.Round))
    }
}

private fun mix(a: Color, b: Color, t: Float) = lerp(a, b, t.coerceIn(0f, 1f))
private fun Color.darker(k: Float) = Color(red * (1 - k), green * (1 - k), blue * (1 - k), alpha)
private fun paper() = Bamboo.Paper

// ------------------------------------------------------------------ the ghost day (round 14, option 1), on any light

private val ROW_MIN = listOf(7 * 60, 14 * 60, 22 * 60 + 30)
private val ROW_TIME = listOf("7:00 AM", "2:00 PM", "10:30 PM")

/** How the ghost day sits on a backdrop: where its rows go, which are on a dark ground, and what each design adds. */
private class GhostLook(
    val top: Dp = 150.dp,
    val gap: Dp = 190.dp,
    val rowStart: Dp = 106.dp,
    val rowEnd: Dp = 24.dp,
    val dark: (Int) -> Boolean,
    val headerDark: Boolean,
    /** The time labels and nodes sit on the page, which can differ from the rows' own ground (design 1's windows). */
    val labelDark: ((Int) -> Boolean)? = null,
    val rail: Boolean = true,
    val rowBack: (@Composable BoxScope.(Int) -> Unit)? = null,
    val dashed: Boolean = true,
    val node: (@Composable (Int, Boolean) -> Unit)? = null,
    val fab: Color? = null,
)

private fun GhostLook.rowY(i: Int) = top + gap * i
private val ROW_H = listOf(96.dp, 60.dp, 60.dp)

/** Where minute [m] sits down the page, between the rows (so now stays true to them). */
private fun GhostLook.yOf(m: Float): Dp {
    val ys = listOf(top - 50.dp, rowY(0), rowY(1), rowY(2), rowY(2) + 70.dp)
    val ms = listOf(360f, ROW_MIN[0].toFloat(), ROW_MIN[1].toFloat(), ROW_MIN[2].toFloat(), 1440f)
    for (k in 0 until ms.size - 1) if (m <= ms[k + 1]) {
        val t = ((m - ms[k]) / (ms[k + 1] - ms[k])).coerceIn(0f, 1f)
        return ys[k] + (ys[k + 1] - ys[k]) * t
    }
    return ys.last()
}

@Composable
private fun Ghost(g: GhostLook, m: Float) {
    val inkOf = { d: Boolean -> if (d) Color.White else Color(0xFF1E2B26) }
    Box(Modifier.fillMaxSize()) {
        // ☰ Schedule
        Row(Modifier.height(64.dp).padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Menu, null, tint = inkOf(g.headerDark), modifier = Modifier.size(22.dp)) }
            Text("Schedule", fontSize = 19.sp, fontWeight = FontWeight.Medium, color = inkOf(g.headerDark))
        }
        if (g.rail) Box(Modifier.offset(x = 85.dp, y = g.top - 40.dp).width(2.dp).height(g.gap * 2 + 140.dp).drawBehind {
            drawRect(Brush.verticalGradient(listOf(inkOf(g.dark(0)).copy(alpha = 0.0f), inkOf(g.dark(0)).copy(alpha = 0.22f), inkOf(g.dark(2)).copy(alpha = 0.22f), inkOf(g.dark(2)).copy(alpha = 0f))))
        })
        ROW_MIN.indices.forEach { i ->
            val d = g.dark(i)
            val ink = inkOf(d)
            val y = g.rowY(i)
            val ld = g.labelDark?.invoke(i) ?: d
            val labelInk = inkOf(ld)
            Text(ROW_TIME[i], fontSize = 10.5.sp, color = labelInk.copy(alpha = if (ld) 0.7f else 0.5f), modifier = Modifier.offset(x = 14.dp, y = y - 7.dp))
            Box(Modifier.offset(x = 76.dp, y = y - 10.dp).size(20.dp), contentAlignment = Alignment.Center) {
                val node = g.node
                if (node != null) node(i, ld) else Canvas(Modifier.size(18.dp)) {
                    drawCircle(labelInk.copy(alpha = if (ld) 0.55f else 0.3f), style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 5f))))
                }
            }
            BoxWithConstraints(Modifier.fillMaxWidth().padding(start = g.rowStart, end = g.rowEnd).offset(y = y - 24.dp).height(ROW_H[i])) {
                Box(Modifier.fillMaxSize().clip(RoundedCornerShape(16.dp))) { g.rowBack?.invoke(this, i) }
                if (g.dashed) Canvas(Modifier.fillMaxSize()) {
                    drawRoundRect(ink.copy(alpha = if (d) 0.5f else 0.26f), cornerRadius = CornerRadius(16.dp.toPx()), style = Stroke(1.3.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 9f))))
                }
                RowGlyph(i, ink.copy(alpha = if (d) 0.75f else 0.45f), Modifier.offset(x = 14.dp, y = 16.dp))
                val bar = ink.copy(alpha = if (d) 0.28f else 0.11f)
                Column(Modifier.offset(x = 40.dp, y = 18.dp)) {
                    Box(Modifier.size(96.dp, 8.dp).clip(RoundedCornerShape(4.dp)).background(bar))
                    Spacer(Modifier.height(8.dp))
                    Box(Modifier.size(60.dp, 7.dp).clip(RoundedCornerShape(4.dp)).background(bar))
                    if (i == 0) {
                        Spacer(Modifier.height(16.dp)); Box(Modifier.size(150.dp, 7.dp).clip(RoundedCornerShape(4.dp)).background(bar))
                        Spacer(Modifier.height(8.dp)); Box(Modifier.size(110.dp, 7.dp).clip(RoundedCornerShape(4.dp)).background(bar))
                    }
                }
            }
        }
        // Now.
        val yn = g.yOf(m)
        val nowDark = g.dark(if (m < 600) 0 else if (m < 1200) 1 else 2)
        val nowCol = if (nowDark) Color(0xFFFF9A8E) else Color(0xFFE0675C)
        Row(Modifier.offset(x = 72.dp, y = yn - 4.dp).fillMaxWidth().padding(end = 24.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.offset(x = 10.dp).size(8.dp).clip(CircleShape).background(nowCol))
            Box(Modifier.offset(x = 10.dp).weight(1f).height(1.2.dp).background(nowCol.copy(alpha = 0.8f)))
        }
        // +
        val fab = g.fab ?: if (g.dark(2)) Color.White else Color(0xFF34B082)
        Box(
            Modifier.align(Alignment.BottomEnd).padding(end = 22.dp, bottom = 26.dp).size(58.dp).clip(CircleShape).background(fab),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Rounded.Add, null, tint = if (fab.luminance() > 0.6f) Color(0xFF1F6E55) else Color.White, modifier = Modifier.size(28.dp)) }
    }
}

/** A sprout for waking, a crescent for the nap and the night. */
@Composable
private fun RowGlyph(i: Int, ink: Color, modifier: Modifier) = Canvas(modifier.size(18.dp)) {
    val u = size.width / 18f
    if (i == 0) {
        drawLine(ink, Offset(9 * u, 17 * u), Offset(9 * u, 7 * u), 1.6f * u, StrokeCap.Round)
        drawPath(Path().apply { moveTo(9 * u, 10 * u); cubicTo(6 * u, 4 * u, 1 * u, 5 * u, 1 * u, 7 * u); cubicTo(4 * u, 11 * u, 7 * u, 11 * u, 9 * u, 10 * u) }, ink)
        drawPath(Path().apply { moveTo(9 * u, 7 * u); cubicTo(12 * u, 1 * u, 17 * u, 1 * u, 17 * u, 3 * u); cubicTo(14 * u, 7 * u, 11 * u, 8 * u, 9 * u, 7 * u) }, ink)
    } else {
        val r = if (i == 1) 5.5f * u else 7f * u
        val disc = Path().apply { addOval(Rect(Offset(9 * u, 9 * u), r)) }
        val bite = Path().apply { addOval(Rect(Offset(9 * u + r * 0.55f, 9 * u - r * 0.45f), r)) }
        drawPath(Path().apply { op(disc, bite, androidx.compose.ui.graphics.PathOperation.Difference) }, ink)
    }
}

/** A design: its name and how it draws at minute m (the sky is the home's at that minute). */
internal class SchedLook(val key: String, val draw: @Composable (Float) -> Unit)

private fun night(m: Float) = com.riziuzi.bamboo.ui.lanterns.LanternDay.nightness(m)

@Composable
private fun Page(content: @Composable BoxScope.() -> Unit) = Box(Modifier.fillMaxSize().background(paper()), content = content)

// ================================================================== 1 · windows into the day

/**
 * The page is frosted rice paper over the home. Each ghost row is a clear window cut through it, and each window shows
 * the home's sky at that row's own hour (morning with the sun low, afternoon with it high, night with stars), so you
 * see the light of each part of the day before it is planned.
 */
@Composable
private fun SWindows(m: Float) = Page {
    val (t, b) = skyAt(m)
    val n = night(m)
    Canvas(Modifier.fillMaxSize()) {
        drawRect(Brush.verticalGradient(listOf(mix(paper(), t, 0.3f), mix(paper(), b, 0.3f))))
        grain(0.22f)
        fibres(if (n > 0.5f) Color.White else Color(0xFF6B5E4A), 340, 11)
    }
    Ghost(GhostLook(dark = { n > 0.5f }, headerDark = n > 0.5f, dashed = false, rowBack = { i ->
        val (rt, rb) = skyAt(ROW_MIN[i].toFloat())
        Canvas(Modifier.fillMaxSize()) {
            drawRect(Brush.verticalGradient(listOf(rt, rb)))
            when (i) {
                0 -> drawCircle(Brush.radialGradient(listOf(Color(0xFFFFF1C9), Color(0x00FFF1C9)), Offset(size.width * 0.86f, size.height * 0.95f), 48.dp.toPx()), 48.dp.toPx(), Offset(size.width * 0.86f, size.height * 0.95f))
                1 -> drawCircle(Color(0xFFFFF6DA).copy(alpha = 0.9f), 9.dp.toPx(), Offset(size.width * 0.84f, size.height * 0.3f))
                else -> listOf(0.62f to 0.3f, 0.78f to 0.62f, 0.9f to 0.25f, 0.7f to 0.8f).forEach { (x, y) -> drawCircle(Color.White.copy(alpha = 0.8f), 1.3.dp.toPx(), Offset(size.width * x, size.height * y)) }
            }
            drawRoundRect(Color.White.copy(alpha = 0.55f), cornerRadius = CornerRadius(16.dp.toPx()), style = Stroke(1.dp.toPx()))
        }
    }, labelDark = { n > 0.5f }).let { g -> GhostLook(dark = { i -> i == 2 || (i == 1 && n > 0.5f) }, headerDark = g.headerDark, labelDark = g.labelDark, dashed = false, rowBack = g.rowBack) }, m)
}

// ================================================================== 2 · the arc laid down the page

/**
 * The home's lantern branch, turned to run down the page as the day line: a bamboo stalk with its joints. Empty paper
 * lanterns hang from it at the three ghost times, waiting for a block. A small sun (or the moon) climbs the stalk to
 * the hour. Behind it, the home's sky, soft, with grain.
 */
@Composable
private fun SBranch(m: Float) = Page {
    val (t, b) = skyAt(m)
    val n = night(m)
    val dark = n > 0.5f
    val ink = if (dark) Color.White else Color(0xFF2B3A33)
    Canvas(Modifier.fillMaxSize()) {
        drawRect(Brush.verticalGradient(listOf(mix(paper(), t, if (dark) 0.85f else 0.45f), mix(paper(), b, if (dark) 0.85f else 0.45f))))
        grain(0.28f)
        // The stalk: a slightly bending line with joints, from the top to the foot.
        val x0 = 86.dp.toPx()
        val p = Path().apply { moveTo(x0 - 4.dp.toPx(), 90.dp.toPx()); cubicTo(x0 + 6.dp.toPx(), size.height * 0.35f, x0 - 6.dp.toPx(), size.height * 0.65f, x0 + 3.dp.toPx(), size.height - 60.dp.toPx()) }
        drawPath(p, ink.copy(alpha = 0.32f), style = Stroke(5.dp.toPx(), cap = StrokeCap.Round))
        listOf(0.2f, 0.37f, 0.55f, 0.73f, 0.88f).forEach { k -> val y = size.height * k; drawLine(ink.copy(alpha = 0.35f), Offset(x0 - 6.dp.toPx(), y), Offset(x0 + 6.dp.toPx(), y), 2.dp.toPx(), StrokeCap.Round) }
        // A leaf or two.
        drawPath(Path().apply { moveTo(x0, size.height * 0.2f); quadraticTo(x0 + 30.dp.toPx(), size.height * 0.16f, x0 + 52.dp.toPx(), size.height * 0.17f); quadraticTo(x0 + 26.dp.toPx(), size.height * 0.21f, x0, size.height * 0.2f) }, ink.copy(alpha = 0.22f))
    }
    Ghost(GhostLook(dark = { dark }, headerDark = dark, rail = false, node = { i, d ->
        Canvas(Modifier.size(20.dp)) {
            val c = if (d) Color.White else Color(0xFF2B3A33)
            drawLine(c.copy(alpha = 0.45f), Offset(size.width / 2, -14.dp.toPx()), Offset(size.width / 2, 0f), 1.dp.toPx())
            drawOval(c.copy(alpha = 0.6f), Offset(1.dp.toPx(), 0f), Size(18.dp.toPx(), 22.dp.toPx()), style = Stroke(1.3.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 4f))))
        }
    }), m)
    // The sun (or moon) on the stalk at the hour.
    val g = GhostLook(dark = { dark }, headerDark = dark)
    Box(Modifier.offset(x = 74.dp, y = g.yOf(m) - 12.dp).size(24.dp)) {
        Canvas(Modifier.fillMaxSize()) {
            if (!dark) {
                drawCircle(Brush.radialGradient(listOf(Color(0xFFFFE9A8), Color(0x00FFE9A8))), size.width * 1.1f)
                drawCircle(Color(0xFFFFD66B), size.width * 0.32f)
            } else {
                drawCircle(Color(0xFFF3EFD8), size.width * 0.34f)
                drawCircle(mix(paper(), t, 0.85f), size.width * 0.3f, Offset(size.width * 0.66f, size.height * 0.38f))
            }
        }
    }
}

// ================================================================== 3 · light through shoji

/**
 * The page is a shoji screen: rice paper with its fibres, lit from behind by the home's sky of the hour, and the
 * lattice's shadow falling across it. Morning light comes in warm from the side; at night the paper glows teal.
 */
@Composable
private fun SShoji(m: Float) = Page {
    val (t, b) = skyAt(m)
    val n = night(m)
    val dark = n > 0.5f
    Canvas(Modifier.fillMaxSize()) {
        val glow = mix(t, Color.White, if (dark) 0.05f else 0.35f)
        drawRect(Brush.verticalGradient(listOf(mix(paper(), glow, if (dark) 0.8f else 0.5f), mix(paper(), b, if (dark) 0.85f else 0.4f))))
        drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = if (dark) 0.08f else 0.45f), Color.Transparent), Offset(size.width * 0.15f, size.height * 0.1f), size.width), size.width, Offset(size.width * 0.15f, size.height * 0.1f))
        fibres(if (dark) Color.White else Color(0xFF7A6A52), 900, 21, 0.14f)
        grain(0.2f)
        // The lattice's shadow, soft and a little skewed by the light.
        val wood = (if (dark) Color.Black else Color(0xFF5A4630)).copy(alpha = if (dark) 0.35f else 0.14f)
        val cols = listOf(0.34f, 0.67f)
        cols.forEach { k -> val x = size.width * k; drawRect(wood, Offset(x, 0f), Size(5.dp.toPx(), size.height)) }
        var y = 120.dp.toPx()
        while (y < size.height) { drawRect(wood, Offset(0f, y), Size(size.width, 4.dp.toPx())); y += 118.dp.toPx() }
        drawRect(wood.copy(alpha = wood.alpha * 1.6f), style = Stroke(16.dp.toPx()))
    }
    Ghost(GhostLook(dark = { dark }, headerDark = dark, rowBack = { Box(Modifier.fillMaxSize().background((if (dark) Color.White else Color.White).copy(alpha = if (dark) 0.06f else 0.32f))) }), m)
}

// ================================================================== 4 · the horizon of now

/**
 * The page is the day from 6 am at the top to midnight at the foot. Above now, it is the sky as it is now (with grain);
 * below now, the plain paper of the hours still to come, where the ghost rows wait. The sun (or moon) sits on the line.
 * As the day goes, the sky comes down the page.
 */
@Composable
private fun SHorizon(m: Float) = Page {
    val (t, b) = skyAt(m)
    val n = night(m)
    val g0 = GhostLook(dark = { false }, headerDark = false)
    val yn = g0.yOf(m)
    val skyDark = t.luminance() < 0.35f
    val rowsDark = { i: Int -> g0.rowY(i) + ROW_H[i] - 24.dp < yn && skyDark }
    Canvas(Modifier.fillMaxSize()) {
        val h = yn.toPx()
        drawRect(Brush.verticalGradient(listOf(t, b), endY = h), size = Size(size.width, h))
        clipRect(bottom = h) { grain(0.3f) }
        drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.55f), Color.Transparent), startY = h - 26.dp.toPx(), endY = h), Offset(0f, h - 26.dp.toPx()), Size(size.width, 26.dp.toPx()))
        clipRect(top = h) { fibres(Color(0xFF7A6A52), 200, 7, 0.08f); grain(0.12f) }
        // The sun or moon, half set on the line.
        val sx = size.width * 0.8f
        clipRect(bottom = h) {
            if (n < 0.5f) { drawCircle(Brush.radialGradient(listOf(Color(0x66FFF1C9), Color.Transparent), Offset(sx, h), 70.dp.toPx()), 70.dp.toPx(), Offset(sx, h)); drawCircle(Color(0xFFFFE08A), 20.dp.toPx(), Offset(sx, h)) }
            else drawCircle(Color(0xFFF3EFD8), 16.dp.toPx(), Offset(sx, h - 8.dp.toPx()))
        }
        drawLine(Color.White.copy(alpha = 0.8f), Offset(0f, h), Offset(size.width, h), 1.dp.toPx())
    }
    Ghost(GhostLook(dark = rowsDark, headerDark = skyDark && yn > 40.dp), m)
}

// ================================================================== 5 · the home behind frosted paper (your a5)

/**
 * Your a5, drawn for real: the home itself (its sky, the branch, the lanterns' glow and the bubble) sits softly behind a
 * sheet of frosted paper with fibres in it, so the schedule is the home seen through rice paper. It follows the home's
 * sky through the day.
 */
@Composable
private fun SFrosted(m: Float) = Page {
    val (t, b) = skyAt(m)
    val n = night(m)
    val dark = n > 0.5f
    Canvas(Modifier.fillMaxSize()) {
        drawRect(Brush.verticalGradient(listOf(t, b)))
        // The branch and four lanterns' glow, soft as if far behind glass.
        val arc = Path().apply { moveTo(-20f, size.height * 0.24f); quadraticTo(size.width / 2, size.height * 0.1f, size.width + 20f, size.height * 0.24f) }
        drawPath(arc, Color.White.copy(alpha = 0.28f), style = Stroke(14.dp.toPx(), cap = StrokeCap.Round))
        listOf(0.18f to Color(0xFFFFE3A8), 0.4f to Color(0xFFF3E7C9), 0.62f to Color(0xFFD9ECF2), 0.84f to Color(0xFFFFD6A0)).forEach { (k, c) ->
            val x = size.width * k
            val y = size.height * (0.24f - 0.14f * sin(k * PI.toFloat())) + 40.dp.toPx()
            drawCircle(Brush.radialGradient(listOf(c.copy(alpha = 0.85f), c.copy(alpha = 0f)), Offset(x, y), 46.dp.toPx()), 46.dp.toPx(), Offset(x, y))
        }
        // The bubble and its plant.
        val bc = Offset(size.width / 2, size.height * 0.6f)
        drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.05f), Color.Transparent), bc, size.width * 0.42f), size.width * 0.42f, bc)
        drawOval(Brush.radialGradient(listOf(Color(0xFF2E8B57).copy(alpha = 0.5f), Color.Transparent), bc, 80.dp.toPx()), Offset(bc.x - 40.dp.toPx(), bc.y - 90.dp.toPx()), Size(80.dp.toPx(), 150.dp.toPx()))
        drawOval(Brush.radialGradient(listOf(Color(0xFF7A4A3A).copy(alpha = 0.55f), Color.Transparent), Offset(bc.x, bc.y + 70.dp.toPx()), 60.dp.toPx()), Offset(bc.x - 60.dp.toPx(), bc.y + 45.dp.toPx()), Size(120.dp.toPx(), 50.dp.toPx()))
        // The frosted sheet.
        drawRect((if (dark) Color(0xFF0B1513) else paper()).copy(alpha = if (dark) 0.42f else 0.55f))
        fibres(if (dark) Color.White else Color(0xFF6B5E4A), 520, 5)
        grain(0.24f)
    }
    Ghost(GhostLook(dark = { dark }, headerDark = dark), m)
}

// ================================================================== 6 · James Turrell, a skyspace

/**
 * After James Turrell's skyspaces (Twilight Epiphany, Roden Crater): a quiet matte room with one opening cut in its
 * ceiling, and through it nothing but the sky of the hour, flat and pure, edge sharp as a knife. The day waits below.
 */
@Composable
private fun STurrell(m: Float) = Page {
    val (t, b) = skyAt(m)
    val n = night(m)
    val dark = n > 0.5f
    val room = if (dark) Color(0xFF15191A) else mix(paper(), Color(0xFFBFB8AA), 0.35f)
    Canvas(Modifier.fillMaxSize()) {
        drawRect(room)
        grain(0.16f)
        val r = Rect(30.dp.toPx(), 82.dp.toPx(), size.width - 30.dp.toPx(), 322.dp.toPx())
        // The light the opening throws on the room around it.
        drawRoundRect(Brush.radialGradient(listOf(t.copy(alpha = 0.35f), Color.Transparent), r.center, r.width * 0.85f), Offset(0f, 30.dp.toPx()), Size(size.width, 380.dp.toPx()))
        clipPath(Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(r, CornerRadius(22.dp.toPx()))) }) {
            drawRect(Brush.verticalGradient(listOf(t, mix(t, b, 0.5f)), startY = r.top, endY = r.bottom), r.topLeft, r.size)
        }
        drawRoundRect(Color.White.copy(alpha = if (dark) 0.25f else 0.7f), r.topLeft, r.size, CornerRadius(22.dp.toPx()), style = Stroke(1.dp.toPx()))
    }
    Ghost(GhostLook(top = 400.dp, gap = 140.dp, dark = { dark }, headerDark = dark), m)
}

// ================================================================== 7 · Anni Albers, woven

/**
 * After Anni Albers's weavings (Six Prayers, 1966; her Black Mountain work): the page woven, the weft dyed in the home's
 * sky hour by hour, 6 am at the top to night at the foot, the warp undyed. The hour you're in is woven brighter. The
 * ghost rows are patches left undyed, waiting for their colour.
 */
@Composable
private fun SAlbers(m: Float) = Page {
    val n = night(m)
    val dark = n > 0.5f
    val g = GhostLook(dark = { dark }, headerDark = dark)
    Canvas(Modifier.fillMaxSize()) {
        val th = 5.dp.toPx()
        val step = 8.dp.toPx()
        val warpW = 2.6.dp.toPx()
        val warp = if (dark) Color(0xFF3A403D) else Color(0xFFF4EEE2)
        val rnd = java.util.Random(4)
        var y = 0f
        var row = 0
        val yNow = g.yOf(m).toPx()
        while (y < size.height) {
            val minute = 360f + (y / size.height) * 1080f
            val near = kotlin.math.abs(y - yNow) < 30.dp.toPx()
            val dye = skyAt(minute).first
            var c = if (near) dye else mix(dye, if (dark) Color(0xFF0E1614) else paper(), 0.4f)
            c = if (rnd.nextBoolean()) mix(c, Color.White, rnd.nextFloat() * 0.07f) else c.darker(rnd.nextFloat() * 0.06f)
            drawRect(c, Offset(0f, y), Size(size.width, th))
            // The thread's round: a light line along its top, a shade under it.
            drawLine(Color.White.copy(alpha = 0.16f), Offset(0f, y + th * 0.3f), Offset(size.width, y + th * 0.3f), 1f)
            drawLine(Color.Black.copy(alpha = 0.12f), Offset(0f, y + th - 0.5f), Offset(size.width, y + th - 0.5f), 1f)
            // The undyed warp coming over the weft, every other place, shifting each row.
            var x = if (row % 2 == 0) 0f else step / 2
            while (x < size.width) {
                drawRoundRect(warp.copy(alpha = 0.62f), Offset(x, y - 0.5f), Size(warpW, th + 1f), CornerRadius(warpW / 2))
                x += step
            }
            y += th; row++
        }
        grain(0.16f)
    }
    Ghost(GhostLook(dark = { dark }, headerDark = dark, rowBack = {
        Canvas(Modifier.fillMaxSize()) {
            drawRect(if (dark) Color(0xFF1C2321) else Color(0xFFF6F1E6))
            var y = 0f; var row = 0
            val th = 5.dp.toPx(); val step = 8.dp.toPx()
            while (y < size.height) {
                drawLine(Color.Black.copy(alpha = 0.07f), Offset(0f, y + th - 0.5f), Offset(size.width, y + th - 0.5f), 1f)
                var x = if (row % 2 == 0) 0f else step / 2
                while (x < size.width) { drawLine(Color.Black.copy(alpha = 0.06f), Offset(x, y), Offset(x, y + th), 1f); x += step }
                y += th; row++
            }
        }
    }), m)
}

// ================================================================== 8 · Etel Adnan, a sun and a mountain

/**
 * After Etel Adnan's small paintings of Mount Tamalpais: a flat block of the hour's sky, the mountain in one colour, and
 * the sun as a round, sure disc where it stands now (the moon at night), laid on with a palette knife. The day's rows
 * sit on the paper below.
 */
@Composable
private fun SAdnan(m: Float) = Page {
    val (t, b) = skyAt(m)
    val n = night(m)
    val dark = n > 0.5f
    Canvas(Modifier.fillMaxSize()) {
        val horizon = 300.dp.toPx()
        drawRect(mix(t, Color.White, if (dark) 0f else 0.1f), size = Size(size.width, horizon))
        knife(t, Rect(0f, 0f, size.width, horizon), 31)
        // The sun along its day, or the moon.
        val k = ((m - 360f) / 1080f).coerceIn(0f, 1f)
        val sun = Offset(size.width * (0.15f + 0.7f * k), horizon - 112.dp.toPx() - sin(k * PI.toFloat()) * 110.dp.toPx())
        drawCircle(if (dark) Color(0xFFF1EBD0) else Color(0xFFF26B3A), if (dark) 22.dp.toPx() else 30.dp.toPx(), sun)
        // The mountain.
        val mount = Path().apply {
            moveTo(0f, horizon); lineTo(0f, horizon - 60.dp.toPx())
            cubicTo(size.width * 0.25f, horizon - 120.dp.toPx(), size.width * 0.42f, horizon - 150.dp.toPx(), size.width * 0.55f, horizon - 118.dp.toPx())
            cubicTo(size.width * 0.7f, horizon - 85.dp.toPx(), size.width * 0.85f, horizon - 95.dp.toPx(), size.width, horizon - 70.dp.toPx())
            lineTo(size.width, horizon); close()
        }
        val mc = b.darker(if (dark) 0.25f else 0.35f)
        drawPath(mount, mc)
        clipPath(mount) { knife(mc, Rect(0f, horizon - 160.dp.toPx(), size.width, horizon), 32) }
        // The paper below, knifed thin.
        drawRect(if (dark) Color(0xFF111816) else mix(paper(), Color(0xFFEDE3D0), 0.5f), Offset(0f, horizon), Size(size.width, size.height - horizon))
        grain(0.2f)
    }
    Ghost(GhostLook(top = 380.dp, gap = 150.dp, dark = { dark }, headerDark = t.luminance() < 0.35f), m)
}

/** Palette-knife strokes: short flat slabs, a shade lighter or darker than [c]. */
private fun DrawScope.knife(c: Color, r: Rect, seed: Int) {
    val rnd = java.util.Random(seed.toLong())
    repeat(140) {
        val w = (18 + rnd.nextFloat() * 50).dp.toPx()
        val h = (3 + rnd.nextFloat() * 6).dp.toPx()
        val x = r.left + rnd.nextFloat() * (r.width - w * 0.5f)
        val y = r.top + rnd.nextFloat() * r.height
        val tone = if (rnd.nextBoolean()) mix(c, Color.White, 0.08f + rnd.nextFloat() * 0.08f) else c.darker(0.04f + rnd.nextFloat() * 0.06f)
        drawRoundRect(tone.copy(alpha = 0.55f), Offset(x, y), Size(w, h), CornerRadius(h / 2))
    }
}

// ================================================================== 9 · Hiroshi Senju, a waterfall

/**
 * After Hiroshi Senju's waterfalls (his night falls glow on deep blue): one fall of pale water down the right of the
 * page, the ground the home's sky deepened, mist where it lands. The water carries the light of the hour. The day's
 * rows wait on the left, on the dark ground.
 */
@Composable
private fun SSenju(m: Float) = Page {
    val (t, b) = skyAt(m)
    val n = night(m)
    val ground = b.darker(if (n > 0.5f) 0.35f else 0.45f)
    Canvas(Modifier.fillMaxSize()) {
        drawRect(Brush.verticalGradient(listOf(t.darker(0.4f), ground)))
        val x0 = size.width * 0.66f
        val x1 = size.width * 0.93f
        val water = mix(t, Color.White, 0.75f)
        val rnd = java.util.Random(9)
        repeat(220) {
            val x = x0 + rnd.nextFloat() * (x1 - x0)
            val y0 = rnd.nextFloat() * size.height * 0.2f
            val a = 0.08f + rnd.nextFloat() * 0.35f
            drawLine(water.copy(alpha = a), Offset(x, y0), Offset(x + (rnd.nextFloat() - 0.5f) * 6f, size.height), (0.6f + rnd.nextFloat() * 2.4f).dp.toPx())
        }
        drawRect(Brush.horizontalGradient(listOf(Color.Transparent, water.copy(alpha = 0.25f), water.copy(alpha = 0.4f), water.copy(alpha = 0.25f), Color.Transparent), startX = x0 - 20.dp.toPx(), endX = x1 + 20.dp.toPx()))
        // Mist at the foot.
        drawOval(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.55f), Color.Transparent), Offset((x0 + x1) / 2, size.height), 170.dp.toPx()), Offset(x0 - 120.dp.toPx(), size.height - 120.dp.toPx()), Size(x1 - x0 + 240.dp.toPx(), 240.dp.toPx()))
        grain(0.26f)
    }
    Ghost(GhostLook(rowEnd = 150.dp, dark = { true }, headerDark = true, fab = Color.White.copy(alpha = 0.92f)), m)
}

// ================================================================== 10 · Georgia O'Keeffe, sky above clouds

/**
 * After Georgia O'Keeffe's Sky Above Clouds (1965): seen from above, a floor of soft clouds runs off to a thin band of
 * the hour's sky at the top. Each ghost row rides on its own cloud.
 */
@Composable
private fun SOKeeffe(m: Float) = Page {
    val (t, b) = skyAt(m)
    val n = night(m)
    val dark = n > 0.5f
    val air = mix(t, if (dark) Color(0xFF0E1A22) else Color(0xFFDDEBF0), 0.45f)
    val cloud = if (dark) Color(0xFF9FB0B8) else mix(Color.White, b, 0.12f)
    Canvas(Modifier.fillMaxSize()) {
        val hz = 120.dp.toPx()
        drawRect(Brush.verticalGradient(listOf(t, mix(t, Color.White, 0.5f)), endY = hz), size = Size(size.width, hz))
        drawRect(air, Offset(0f, hz), Size(size.width, size.height - hz))
        val rnd = java.util.Random(17)
        val blush = mix(cloud, Color(0xFFF2C9B8), if (dark) 0.08f else 0.35f)
        var y = hz + 3.dp.toPx()
        while (y < size.height + 40f) {
            val depth = ((y - hz) / (size.height - hz)).coerceIn(0f, 1f)
            val scale = 0.12f + depth * depth * 1.25f + depth * 0.2f
            val cw = 90.dp.toPx() * scale
            var x = -rnd.nextFloat() * cw * 1.5f
            while (x < size.width) {
                // A flat soft oval, as she painted them: never quite the same width, a blush along its foot.
                val w = cw * (0.6f + rnd.nextFloat() * 1.0f)
                val h = w * (0.28f + rnd.nextFloat() * 0.12f)
                val yy = y + (rnd.nextFloat() - 0.5f) * h * 0.5f
                drawOval(blush, Offset(x, yy + h * 0.1f), Size(w, h))
                drawOval(cloud, Offset(x + w * 0.02f, yy), Size(w * 0.96f, h * 0.9f))
                x += w + cw * (0.25f + rnd.nextFloat() * 0.9f)
            }
            y += cw * 0.36f + (2 + depth * 10).dp.toPx()
        }
        grain(0.18f)
    }
    Ghost(GhostLook(dark = { dark }, headerDark = t.luminance() < 0.35f, rowBack = {
        Box(Modifier.fillMaxSize().background(cloud.copy(alpha = 0.92f), RoundedCornerShape(30.dp)))
    }), m)
}

/** The ten, by name. */
internal val SCHEDULE_DESIGNS: List<SchedLook> = listOf(
    SchedLook("sched-1-windows") { SWindows(it) },
    SchedLook("sched-2-branch") { SBranch(it) },
    SchedLook("sched-3-shoji") { SShoji(it) },
    SchedLook("sched-4-horizon") { SHorizon(it) },
    SchedLook("sched-5-frosted") { SFrosted(it) },
    SchedLook("sched-6-turrell") { STurrell(it) },
    SchedLook("sched-7-albers") { SAlbers(it) },
    SchedLook("sched-8-adnan") { SAdnan(it) },
    SchedLook("sched-9-senju") { SSenju(it) },
    SchedLook("sched-10-okeeffe") { SOKeeffe(it) },
)
