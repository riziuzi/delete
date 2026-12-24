package com.riziuzi.bamboo.ui.looks

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import com.riziuzi.bamboo.ui.Backdrop
import kotlin.math.cos
import kotlin.math.sin

/**
 * Round 19: grounds for Schedule and Today when the background is not Woven (your note: "it is looking very dull with
 * the white background. Can you find a good background, or good UI?"). Five from UI design, five from art; each is a
 * page drawn behind the real screens, and the card a closed stop sits on. "paper" is the app as it is now.
 */
internal object Grounds {
    val ALL: List<Pair<String, Backdrop.Trial?>> = listOf(
        "paper" to null,
        // ---- UI
        "grouped" to Backdrop.Trial(Color.White, Color(0xFF121816)) { night ->
            drawRect(if (night) Color.Black else Color(0xFFE9EDE8))
        },
        "daysky" to Backdrop.Trial(Color.White.copy(alpha = 0.6f), Color.White.copy(alpha = 0.05f)) { night ->
            drawRect(
                Brush.verticalGradient(
                    if (night) listOf(Color(0xFF0D1428), Color(0xFF070B16), Color(0xFF000000))
                    else listOf(Color(0xFFFFEBD9), Color(0xFFF4F6EC), Color(0xFFE2ECF6)),
                ),
            )
        },
        "dots" to Backdrop.Trial(null, null) { night ->
            drawRect(if (night) Color.Black else Color(0xFFF7F8F4))
            val step = 18.dp.toPx()
            val c = if (night) Color(0xFF1E2724) else Color(0xFFD3DAD4)
            var y = step / 2
            while (y < size.height) {
                var x = step / 2
                while (x < size.width) { drawCircle(c, 1.1.dp.toPx(), Offset(x, y)); x += step }
                y += step
            }
        },
        "mesh" to Backdrop.Trial(Color.White.copy(alpha = 0.62f), Color.White.copy(alpha = 0.06f)) { night ->
            drawRect(if (night) Color.Black else Color(0xFFF4F6F2))
            val blobs = if (night) listOf(Color(0xFF0F3324), Color(0xFF33200F), Color(0xFF1D1A3A))
            else listOf(Color(0xFFC6EED6), Color(0xFFFFDCC4), Color(0xFFDCDAFA))
            val at = listOf(Offset(0.1f, 0.12f), Offset(0.95f, 0.48f), Offset(0.2f, 0.92f))
            blobs.forEachIndexed { i, c ->
                val o = Offset(size.width * at[i].x, size.height * at[i].y)
                val r = size.width * 0.95f
                drawCircle(Brush.radialGradient(listOf(c, c.copy(alpha = 0f)), o, r), r, o)
            }
        },
        "tonal" to Backdrop.Trial(Color.White, Color(0xFF0F1A18)) { night ->
            drawRect(if (night) Color.Black else Color(0xFFF5F7F3))
            val h = 210.dp.toPx()
            drawRect(
                Brush.verticalGradient(
                    if (night) listOf(Color(0xFF10342A), Color(0xFF071A14), Color.Black) else listOf(Color(0xFFCFEBDB), Color(0xFFE2F2E8), Color(0xFFF5F7F3)),
                    endY = h,
                ),
                size = Size(size.width, h),
            )
        },
        // ---- art
        "washi" to Backdrop.Trial(Color(0xFFFFFDF6).copy(alpha = 0.55f), Color.White.copy(alpha = 0.04f)) { night -> washi(night) },
        "martin" to Backdrop.Trial(null, null) { night -> martinBands(night) },
        "bokashi" to Backdrop.Trial(Color(0xFFFFFDF6).copy(alpha = 0.5f), Color.White.copy(alpha = 0.04f)) { night -> bokashi(night) },
        "rothko" to Backdrop.Trial(Color.White.copy(alpha = 0.45f), Color.White.copy(alpha = 0.05f)) { night -> rothko(night) },
        "komorebi" to Backdrop.Trial(null, null) { night -> komorebi(night) },
    )
}

/** Handmade kōzo paper: warm, with its fibres; by night indigo-dyed (aizome). */
private fun DrawScope.washi(night: Boolean) {
    drawRect(if (night) Color(0xFF0B111C) else Color(0xFFF6F1E5))
    val r = java.util.Random(7)
    val fibre = if (night) Color(0xFF22314A) else Color(0xFFCDBF9F)
    repeat(520) {
        val x = r.nextFloat() * size.width
        val y = r.nextFloat() * size.height
        val len = (6 + r.nextFloat() * (if (r.nextInt(9) == 0) 70 else 22)).dp.toPx()
        val a = r.nextFloat() * 6.283f
        val bend = (r.nextFloat() - 0.5f) * len * 0.5f
        val p = Path().apply {
            moveTo(x, y)
            quadraticTo(x + cos(a) * len / 2 - sin(a) * bend, y + sin(a) * len / 2 + cos(a) * bend, x + cos(a) * len, y + sin(a) * len)
        }
        drawPath(p, fibre.copy(alpha = 0.12f + r.nextFloat() * 0.22f), style = Stroke((0.4f + r.nextFloat() * 0.7f).dp.toPx(), cap = StrokeCap.Round))
    }
    repeat(900) {
        drawCircle(fibre.copy(alpha = 0.08f + r.nextFloat() * 0.1f), (0.4f + r.nextFloat()).dp.toPx(), Offset(r.nextFloat() * size.width, r.nextFloat() * size.height))
    }
}

/** After Agnes Martin: bands of the palest colours, ruled by hand in pencil. */
private fun DrawScope.martinBands(night: Boolean) {
    val cs = if (night) listOf(Color(0xFF0E0F11), Color(0xFF101215), Color(0xFF0F1010), Color(0xFF111013))
    else listOf(Color(0xFFF8EBE7), Color(0xFFEBF1F4), Color(0xFFF8F3E4), Color(0xFFF2EFF4))
    val h = 54.dp.toPx()
    var y = 0f
    var i = 0
    while (y < size.height) {
        drawRect(cs[i % cs.size], Offset(0f, y), Size(size.width, h))
        y += h; i++
        // The pencil line: a little unsteady, never quite even.
        val pc = (if (night) Color(0xFF2A2D30) else Color(0xFFCBC3B8))
        var x = 0f
        var k = 0
        while (x < size.width) {
            val x2 = x + 4.dp.toPx()
            drawLine(pc, Offset(x, y + 0.5f * sin(k * 0.7f + i)), Offset(x2, y + 0.5f * sin((k + 1) * 0.7f + i)), (0.5f + 0.25f * sin(k * 0.31f)).dp.toPx())
            x = x2; k++
        }
    }
}

/** Hiroshige's bokashi: the sky printed from one blue down into the paper, and water rising faintly from below. */
private fun DrawScope.bokashi(night: Boolean) {
    val paper = if (night) Color.Black else Color(0xFFF4EFE1)
    drawRect(paper)
    val top = 260.dp.toPx()
    drawRect(
        Brush.verticalGradient(
            if (night) listOf(Color(0xFF14254A), Color(0xFF0A1226), Color.Black) else listOf(Color(0xFF8FB0D2), Color(0xFFC9D8E3), paper),
            endY = top,
        ),
        size = Size(size.width, top),
    )
    val low = 160.dp.toPx()
    drawRect(
        Brush.verticalGradient(
            if (night) listOf(Color.Black, Color(0xFF07101F)) else listOf(paper, Color(0xFFD3E0E6)),
            startY = size.height - low, endY = size.height,
        ),
        Offset(0f, size.height - low), Size(size.width, low),
    )
}

/** After Rothko: soft-edged fields for the morning, the afternoon and the evening, floating on a ground. */
private fun DrawScope.rothko(night: Boolean) {
    drawRect(if (night) Color.Black else Color(0xFFF3EEE7))
    val fields = if (night) listOf(Color(0xFF1C1010), Color(0xFF160F1C), Color(0xFF0A1020))
    else listOf(Color(0xFFF9E6C2), Color(0xFFF6D8CC), Color(0xFFD9E1EE))
    val m = 14.dp.toPx()
    val gap = 18.dp.toPx()
    val h = (size.height - 2 * m - 2 * gap) / 3
    fields.forEachIndexed { i, c ->
        val y = m + i * (h + gap)
        // A soft edge: the field drawn a few times, each a little smaller and stronger.
        for (k in 0 until 6) {
            val inset = k * 3.dp.toPx()
            drawRoundRect(c.copy(alpha = 0.2f + 0.13f * k), Offset(m + inset, y + inset), Size(size.width - 2 * (m + inset), h - 2 * inset), androidx.compose.ui.geometry.CornerRadius(10.dp.toPx()))
        }
    }
}

/** Komorebi: sun through a bamboo grove, the leaves' shadows falling softly across the page; by night, the moon's. */
private fun DrawScope.komorebi(night: Boolean) {
    drawRect(if (night) Color.Black else Color(0xFFF5F7F1))
    if (!night) {
        // Warm light from the top right.
        drawCircle(Brush.radialGradient(listOf(Color(0xFFFFF3D6), Color(0x00FFF3D6)), Offset(size.width, 0f), size.width * 1.1f), size.width * 1.1f, Offset(size.width, 0f))
    } else {
        drawCircle(Brush.radialGradient(listOf(Color(0xFF15202A), Color(0x0015202A)), Offset(size.width, 0f), size.width * 1.2f), size.width * 1.2f, Offset(size.width, 0f))
    }
    val r = java.util.Random(11)
    val shade = if (night) Color(0xFF000000) else Color(0xFF2E5A3A)
    // Three slanting culms' worth of leaves, from the top right, thinning out down the page.
    repeat(46) {
        val cx = size.width * (0.45f + r.nextFloat() * 0.65f)
        val cy = size.height * (r.nextFloat() * r.nextFloat() * 0.9f)
        val len = (34 + r.nextFloat() * 40).dp.toPx()
        val wid = len * 0.16f
        val ang = 110f + r.nextFloat() * 70f
        rotate(ang, Offset(cx, cy)) {
            for (k in 0 until 5) {
                val grow = 1f + k * 0.12f
                val leaf = Path().apply {
                    moveTo(cx - len / 2 * grow, cy)
                    quadraticTo(cx, cy - wid * grow, cx + len / 2 * grow, cy)
                    quadraticTo(cx, cy + wid * grow, cx - len / 2 * grow, cy)
                }
                drawPath(leaf, if (night) Color.Black.copy(alpha = 0.3f) else shade.copy(alpha = 0.022f))
            }
        }
    }
    // Dapples of light between them.
    repeat(if (night) 10 else 18) {
        val o = Offset(size.width * (0.3f + r.nextFloat() * 0.7f), size.height * r.nextFloat() * 0.7f)
        val rad = (6 + r.nextFloat() * 14).dp.toPx()
        drawCircle(Brush.radialGradient(listOf((if (night) Color(0xFF2B3A48) else Color.White).copy(alpha = 0.55f), Color.Transparent), o, rad), rad, o)
    }
}
