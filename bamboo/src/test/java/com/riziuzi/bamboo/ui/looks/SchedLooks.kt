package com.riziuzi.bamboo.ui.looks

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.riziuzi.bamboo.ui.Bamboo
import com.riziuzi.bamboo.ui.dayNight
import com.riziuzi.bamboo.ui.lanterns.skyAt
import kotlin.math.cos
import kotlin.math.sin

/*
 * Round 17 (your note on round 16's Schedule: "empty vs starter and full are different UI completely. I want to align
 * them, make a design which makes them equal"). Ten designs; each draws the same page for all three: nothing planned,
 * the starter plan a new student gets (Focus 9–11 and Night sleep), and a full day. The day is always cut into the
 * same four parts (morning, afternoon, evening, night, the windows you picked); blocks fill their part, and a part
 * with nothing in it keeps its window, so an empty day and a full one are the same page with more or less in it.
 * Now is 12:30 pm.
 */

internal class SchedBlk(val name: String, val start: Int, val end: Int, val tone: Color, val sleep: Boolean = false)

/** A part of the day: its name, from–to (minutes; night runs past midnight), and the hour its window shows. */
internal class SchedPart(val name: String, val from: Int, val to: Int, val sky: Int)

internal val PARTS = listOf(
    SchedPart("Morning", 360, 720, 8 * 60),
    SchedPart("Afternoon", 720, 1020, 14 * 60),
    SchedPart("Evening", 1020, 1320, 19 * 60 + 10),
    SchedPart("Night", 1320, 1800, 23 * 60 + 30),
)

private val Green = Color(0xFF3FB888)
private val Blue = Color(0xFF5B8FB9)
private val Teal = Color(0xFF5E8A93)
private val Coral = Color(0xFFE08A68)
private val Violet = Color(0xFF8E7CC3)
private val SleepTone = Color(0xFF2A5560)
internal const val SCHED_NOW = 12 * 60 + 30

/** What is planned in state [s]: 0 nothing, 1 the starter plan, 2 a full day. */
internal fun blocksOf(s: Int): List<SchedBlk> = when (s) {
    0 -> emptyList()
    1 -> listOf(SchedBlk("Focus", 540, 660, Green), SchedBlk("Night sleep", 1380, 1830, SleepTone, sleep = true))
    else -> listOf(
        SchedBlk("Polity", 540, 660, Green), SchedBlk("Maths", 690, 780, Blue), SchedBlk("Nap", 840, 870, Teal, sleep = true),
        SchedBlk("History", 900, 990, Coral), SchedBlk("DSA", 1080, 1140, Violet), SchedBlk("Night sleep", 1380, 1830, SleepTone, sleep = true),
    )
}

internal fun partOf(b: SchedBlk) = PARTS.indexOfFirst { b.start in it.from until it.to }.coerceAtLeast(0)

/** "9:00", with am/pm when asked. */
internal fun schedHm(m: Int, ampm: Boolean = false): String {
    val mm = ((m % 1440) + 1440) % 1440
    val h = mm / 60
    val h12 = if (h % 12 == 0) 12 else h % 12
    return "%d:%02d".format(h12, mm % 60) + if (ampm) (if (h < 12) " am" else " pm") else ""
}

internal fun schedSpan(b: SchedBlk) = "${schedHm(b.start)} – ${schedHm(b.end, true)}"

/** The page's top: ☰ Schedule. */
@Composable
private fun SchedTop(ink: Color) {
    Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.Menu, null, tint = ink, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(20.dp))
        T("Schedule", 22.sp, ink)
    }
}

/** The round + at the bottom right. */
@Composable
private fun BoxScope.Fab(color: Color = Bamboo.Emerald) {
    Box(Modifier.align(Alignment.BottomEnd).padding(20.dp).size(56.dp).clip(CircleShape).background(color), contentAlignment = Alignment.Center) {
        Icon(Icons.Rounded.Add, null, tint = Color.White, modifier = Modifier.size(26.dp))
    }
}

/** The part's glyph: a sprout (morning), a high sun (afternoon), a low sun (evening), a crescent (night). */
private fun DrawScope.partGlyph(i: Int, c: Offset, r: Float, ink: Color) {
    when (i) {
        0 -> {
            drawLine(ink, c + Offset(0f, r), c + Offset(0f, -r * 0.2f), r * 0.18f, StrokeCap.Round)
            drawPath(Path().apply { moveTo(c.x, c.y); cubicTo(c.x - r * 0.4f, c.y - r * 0.9f, c.x - r, c.y - r * 0.7f, c.x - r, c.y - r * 0.5f); cubicTo(c.x - r * 0.6f, c.y, c.x - r * 0.2f, c.y + r * 0.05f, c.x, c.y) }, ink)
            drawPath(Path().apply { moveTo(c.x, c.y - r * 0.2f); cubicTo(c.x + r * 0.4f, c.y - r * 1.1f, c.x + r, c.y - r, c.x + r, c.y - r * 0.75f); cubicTo(c.x + r * 0.6f, c.y - r * 0.25f, c.x + r * 0.2f, c.y - r * 0.15f, c.x, c.y - r * 0.2f) }, ink)
        }
        1 -> {
            drawCircle(ink, r * 0.45f, c)
            for (k in 0 until 8) {
                val a = k * Math.PI / 4
                val d = Offset(cos(a).toFloat(), sin(a).toFloat())
                drawLine(ink, c + d * (r * 0.68f), c + d * (r * 0.95f), r * 0.14f, StrokeCap.Round)
            }
        }
        2 -> {
            drawLine(ink, c + Offset(-r, r * 0.35f), c + Offset(r, r * 0.35f), r * 0.14f, StrokeCap.Round)
            drawArc(ink, 180f, 180f, true, Offset(c.x - r * 0.55f, c.y - r * 0.2f), Size(r * 1.1f, r * 1.1f))
        }
        else -> {
            val disc = Path().apply { addOval(Rect(c, r * 0.8f)) }
            val bite = Path().apply { addOval(Rect(c + Offset(r * 0.45f, -r * 0.35f), r * 0.8f)) }
            drawPath(Path().apply { op(disc, bite, PathOperation.Difference) }, ink)
        }
    }
}

@Composable
private fun PartGlyph(i: Int, ink: Color, size: Dp = 16.dp, modifier: Modifier = Modifier) =
    Canvas(modifier.size(size)) { partGlyph(i, center, this.size.minDimension / 2f, ink) }

/** A block's own glyph: a crescent for sleep, a sprout for a study block. */
@Composable
private fun BlkGlyph(b: SchedBlk, ink: Color, size: Dp = 14.dp) = PartGlyph(if (b.sleep) 3 else 0, ink, size)

/** The sky at a part's hour, the home's colours. */
private fun skyOf(p: SchedPart): Pair<Color, Color> = skyAt(p.sky.toFloat())

private val nowCol get() = dayNight(Color(0xFFE0675C), Color(0xFFFF9A8E))

// ================================================================ five from apps

/** 1 · The windows hold the blocks (your look, kept): every part is a window onto its sky; blocks sit in it as frosted rows. */
@Composable
internal fun SchedWindows(s: Int) {
    val ink = Bamboo.Ink
    val blocks = blocksOf(s)
    Page(Modifier.background(dayNight(Color(0xFFEFF4EF), Color.Black))) {
        Column(Modifier.fillMaxSize()) {
            SchedTop(ink)
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                PARTS.forEachIndexed { i, p ->
                    val inPart = blocks.filter { partOf(it) == i }
                    val (t, b) = skyOf(p)
                    val dark = lerp(t, b, 0.5f).luminance() < 0.4f
                    val wink = if (dark) Color.White else Color(0xFF1E2B26)
                    Row {
                        Column(Modifier.width(52.dp).padding(top = 14.dp)) {
                            T(schedHm(p.from), 11.sp, ink.copy(alpha = 0.55f))
                            if (i == 1) Box(Modifier.padding(top = 18.dp).size(8.dp).clip(CircleShape).background(nowCol))
                        }
                        Column(
                            Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(Brush.verticalGradient(listOf(t, b)))
                                .border(1.dp, Color.White.copy(alpha = 0.5f), RoundedCornerShape(18.dp)).padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                PartGlyph(i, wink.copy(alpha = 0.8f))
                                Spacer(Modifier.width(8.dp))
                                T(p.name, 13.sp, wink.copy(alpha = 0.8f), FontWeight.Medium)
                            }
                            if (inPart.isEmpty()) {
                                Row(Modifier.fillMaxWidth().height(40.dp).clip(RoundedCornerShape(12.dp)).border(1.2.dp, wink.copy(alpha = 0.35f), RoundedCornerShape(12.dp)), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                                    T("+", 20.sp, wink.copy(alpha = 0.6f), FontWeight.Light)
                                }
                            }
                            inPart.forEach { bk ->
                                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = if (dark) 0.16f else 0.62f)).padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.size(10.dp).clip(CircleShape).background(bk.tone))
                                    Spacer(Modifier.width(10.dp))
                                    T(bk.name, 15.sp, wink, FontWeight.Medium, modifier = Modifier.weight(1f))
                                    T(schedSpan(bk), 12.sp, wink.copy(alpha = 0.65f))
                                }
                            }
                        }
                    }
                }
            }
        }
        Fab()
    }
}

/** 2 · Structured's ribbon: one line down the day at true scale; blocks are pills on it, and every free stretch shows its sky. */
@Composable
internal fun SchedRibbon(s: Int) {
    val ink = Bamboo.Ink
    val blocks = blocksOf(s)
    Page(Modifier.background(dayNight(Color(0xFFF4F7F2), Color.Black))) {
        Column(Modifier.fillMaxSize()) {
            SchedTop(ink)
            Box(Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, bottom = 90.dp)) {
                Canvas(Modifier.fillMaxSize()) {
                    val x = 74.dp.toPx()
                    val top = 8.dp.toPx(); val bottom = size.height - 8.dp.toPx()
                    fun y(m: Int) = top + (bottom - top) * ((m - 360).coerceIn(0, 1470)) / 1470f
                    // The ribbon is the sky of the whole day; planned time covers it.
                    val stops = listOf(360, 600, 840, 1080, 1260, 1440, 1830)
                    for (k in 0 until stops.size - 1) {
                        val (a, _) = skyAt(stops[k].toFloat()); val (b, _) = skyAt(stops[k + 1].toFloat())
                        drawRect(Brush.verticalGradient(listOf(a, b), y(stops[k]), y(stops[k + 1])), Offset(x - 9.dp.toPx(), y(stops[k])), Size(18.dp.toPx(), y(stops[k + 1]) - y(stops[k])))
                    }
                    blocks.forEach { b ->
                        drawRoundRect(b.tone, Offset(x - 15.dp.toPx(), y(b.start)), Size(30.dp.toPx(), (y(b.end) - y(b.start)).coerceAtLeast(14.dp.toPx())), CornerRadius(15.dp.toPx()))
                    }
                    val yn = y(SCHED_NOW)
                    drawLine(nowCol, Offset(x - 24.dp.toPx(), yn), Offset(size.width, yn), 1.4.dp.toPx())
                    drawCircle(nowCol, 4.dp.toPx(), Offset(x - 24.dp.toPx(), yn))
                }
                // Hours, the parts' names, and each block's words beside its pill.
                val h = 860 - 28 - 56 - 90 - 16
                fun yd(m: Int) = (8 + (h - 16) * ((m - 360).coerceIn(0, 1470)) / 1470f).dp
                PARTS.forEachIndexed { i, p ->
                    T(schedHm(p.from, true), 10.sp, ink.copy(alpha = 0.5f), modifier = Modifier.offset(y = yd(p.from) - 6.dp))
                    val free = blocks.none { partOf(it) == i }
                    if (free) Row(Modifier.offset(x = 104.dp, y = yd((p.from + p.to.coerceAtMost(1440)) / 2) - 18.dp).clip(RoundedCornerShape(14.dp)).border(1.dp, ink.copy(alpha = 0.18f), RoundedCornerShape(14.dp)).padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        PartGlyph(i, ink.copy(alpha = 0.5f)); Spacer(Modifier.width(8.dp)); T("${p.name} is free", 13.sp, ink.copy(alpha = 0.55f)); Spacer(Modifier.width(10.dp)); T("+", 16.sp, Bamboo.Emerald)
                    }
                }
                blocks.forEach { b ->
                    Row(Modifier.offset(x = 104.dp, y = yd(b.start) - 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        BlkGlyph(b, b.tone); Spacer(Modifier.width(6.dp)); T(b.name, 15.sp, ink, FontWeight.Medium)
                        Spacer(Modifier.width(8.dp)); T(schedSpan(b), 11.sp, ink.copy(alpha = 0.55f))
                    }
                }
            }
        }
        Fab()
    }
}

/** 3 · Things' sections: four cards, one per part, the same height always; rows of blocks, or one "add" row in the part's tint. */
@Composable
internal fun SchedSections(s: Int) {
    val ink = Bamboo.Ink
    val blocks = blocksOf(s)
    Page(Modifier.background(dayNight(Color(0xFFEEF2EE), Color.Black))) {
        Column(Modifier.fillMaxSize()) {
            SchedTop(ink)
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                PARTS.forEachIndexed { i, p ->
                    val inPart = blocks.filter { partOf(it) == i }
                    val (t, _) = skyOf(p)
                    Column(Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(20.dp)).background(dayNight(Color.White, Color(0xFF0B110F))).padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(28.dp).clip(CircleShape).background(t), contentAlignment = Alignment.Center) { PartGlyph(i, if (t.luminance() < 0.4f) Color.White else Color(0xFF1E2B26), 15.dp) }
                            Spacer(Modifier.width(10.dp))
                            T(p.name, 16.sp, ink, FontWeight.Medium, modifier = Modifier.weight(1f))
                            T("${schedHm(p.from)}–${schedHm(p.to)}", 12.sp, ink.copy(alpha = 0.45f))
                        }
                        Spacer(Modifier.height(10.dp))
                        if (inPart.isEmpty()) {
                            Row(Modifier.fillMaxWidth().height(38.dp).clip(RoundedCornerShape(12.dp)).background(t.copy(alpha = 0.18f)).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                T("+", 18.sp, ink.copy(alpha = 0.55f)); Spacer(Modifier.width(10.dp)); T("Free", 14.sp, ink.copy(alpha = 0.55f))
                            }
                        }
                        inPart.take(2).forEach { b ->
                            Row(Modifier.fillMaxWidth().height(38.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.width(4.dp).height(26.dp).clip(RoundedCornerShape(2.dp)).background(b.tone))
                                Spacer(Modifier.width(10.dp))
                                T(b.name, 15.sp, ink, modifier = Modifier.weight(1f))
                                T(schedSpan(b), 12.sp, ink.copy(alpha = 0.55f))
                            }
                        }
                    }
                }
            }
        }
        Fab()
    }
}

/** 4 · The dial over the list (Tiimo, sleep apps): the 24 hours as a ring of the four skies; blocks are arcs on it. */
@Composable
internal fun SchedDial(s: Int) {
    val ink = Bamboo.Ink
    val blocks = blocksOf(s)
    Page(Modifier.background(dayNight(Color(0xFFF4F7F2), Color.Black))) {
        Column(Modifier.fillMaxSize()) {
            SchedTop(ink)
            Box(Modifier.fillMaxWidth().height(290.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(260.dp)) {
                    val r = size.minDimension / 2f - 22.dp.toPx()
                    val tl = Offset(center.x - r, center.y - r); val sz = Size(2 * r, 2 * r)
                    fun ang(m: Int) = (m % 1440) / 1440f * 360f - 90f
                    PARTS.forEach { p ->
                        val (t, b) = skyOf(p)
                        drawArc(lerp(t, b, 0.4f).copy(alpha = 0.55f), ang(p.from) + 1f, (p.to - p.from) / 1440f * 360f - 2f, false, tl, sz, style = Stroke(16.dp.toPx(), cap = StrokeCap.Butt))
                    }
                    blocks.forEach { b ->
                        drawArc(b.tone, ang(b.start), (b.end - b.start) / 1440f * 360f, false, tl, sz, style = Stroke(26.dp.toPx(), cap = StrokeCap.Round))
                    }
                    val a = Math.toRadians(ang(SCHED_NOW).toDouble())
                    val d = Offset(cos(a).toFloat(), sin(a).toFloat())
                    drawLine(nowCol, center + d * (r - 24.dp.toPx()), center + d * (r + 24.dp.toPx()), 2.dp.toPx(), StrokeCap.Round)
                    PARTS.forEachIndexed { i, p ->
                        val m = (p.from + p.to) / 2
                        val aa = Math.toRadians(ang(m).toDouble())
                        partGlyph(i, center + Offset(cos(aa).toFloat(), sin(aa).toFloat()) * (r - 38.dp.toPx()), 7.dp.toPx(), ink.copy(alpha = 0.45f))
                    }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    T(schedHm(SCHED_NOW), 30.sp, ink, FontWeight.Light, digits = true)
                    T(if (blocks.isEmpty()) "a free day" else "${blocks.size} blocks", 12.sp, ink.copy(alpha = 0.5f))
                }
            }
            Column(Modifier.padding(horizontal = 20.dp)) {
                PARTS.forEachIndexed { i, p ->
                    val inPart = blocks.filter { partOf(it) == i }
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.Top) {
                        PartGlyph(i, ink.copy(alpha = 0.5f), 16.dp, Modifier.padding(top = 2.dp))
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            if (inPart.isEmpty()) T("${p.name} · free  +", 14.sp, ink.copy(alpha = 0.4f))
                            inPart.forEach { b -> Row { T(b.name, 15.sp, ink, modifier = Modifier.weight(1f)); T(schedSpan(b), 12.sp, ink.copy(alpha = 0.55f)) } }
                        }
                    }
                }
            }
        }
        Fab()
    }
}

/** 5 · Cards in the day's sky: the page is the sky from morning (top) to night (bottom); blocks float as cards at their part; a free part shows a dashed card. */
@Composable
internal fun SchedSky(s: Int) {
    val blocks = blocksOf(s)
    val skies = PARTS.map { skyOf(it) }
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(skies[0].first, skies[1].first, skies[2].second, skies[3].second)))) {
        if (night) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)))
        Page(Modifier) {
            Column(Modifier.fillMaxSize()) {
                SchedTop(Color.White)
                Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 4.dp), verticalArrangement = Arrangement.SpaceEvenly) {
                    PARTS.forEachIndexed { i, p ->
                        val inPart = blocks.filter { partOf(it) == i }
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) { PartGlyph(i, Color.White.copy(alpha = 0.85f), 14.dp); Spacer(Modifier.width(6.dp)); T(p.name, 12.sp, Color.White.copy(alpha = 0.85f)) }
                            if (inPart.isEmpty()) Box(Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(14.dp)).border(1.3.dp, Color.White.copy(alpha = 0.55f), RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) { T("+", 20.sp, Color.White.copy(alpha = 0.8f), FontWeight.Light) }
                            inPart.forEach { b ->
                                Row(Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(14.dp)).background(dayNight(Color.White.copy(alpha = 0.9f), Color(0xE6101816))).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.size(10.dp).clip(CircleShape).background(b.tone)); Spacer(Modifier.width(10.dp))
                                    T(b.name, 15.sp, Bamboo.Ink, FontWeight.Medium, modifier = Modifier.weight(1f)); T(schedSpan(b), 12.sp, Bamboo.InkSoft)
                                }
                            }
                        }
                    }
                }
            }
        }
        Fab()
    }
}

// ================================================================ five from paintings

/** 6 · Mondrian: the day as one grid, four rows for the parts; blocks fill cells with colour, free cells stay white. */
@Composable
internal fun SchedMondrian(s: Int) {
    val blocks = blocksOf(s)
    val line = dayNight(Color(0xFF111111), Color(0xFFE8E4DA))
    val blank = dayNight(Color(0xFFF7F3E8), Color(0xFF0E0E0E))
    val ink = dayNight(Color(0xFF111111), Color(0xFFF2EEE4))
    Page(Modifier.background(blank)) {
        Column(Modifier.fillMaxSize()) {
            SchedTop(ink)
            Column(Modifier.fillMaxWidth().weight(1f).padding(start = 16.dp, end = 16.dp, bottom = 96.dp).border(5.dp, line)) {
                PARTS.forEachIndexed { i, p ->
                    val inPart = blocks.filter { partOf(it) == i }
                    Row(Modifier.fillMaxWidth().weight(1f)) {
                        Box(Modifier.width(64.dp).fillMaxHeight().border(2.5.dp, line).padding(8.dp)) {
                            Column { PartGlyph(i, ink.copy(alpha = 0.8f), 16.dp); Spacer(Modifier.height(6.dp)); T(schedHm(p.from), 11.sp, ink.copy(alpha = 0.7f)) }
                        }
                        if (inPart.isEmpty()) Box(Modifier.weight(1f).fillMaxHeight().border(2.5.dp, line), contentAlignment = Alignment.Center) { T("+", 22.sp, ink.copy(alpha = 0.35f), FontWeight.Light) }
                        inPart.forEachIndexed { k, b ->
                            val w = (b.end - b.start).coerceAtLeast(60).toFloat()
                            Box(Modifier.weight(w).fillMaxHeight().border(2.5.dp, line).background(b.tone).padding(8.dp)) {
                                Column(Modifier.align(Alignment.BottomStart)) { T(b.name, 14.sp, Color.White, FontWeight.Bold); T(schedHm(b.start), 11.sp, Color.White.copy(alpha = 0.85f)) }
                            }
                        }
                        if (inPart.isNotEmpty() && inPart.size < 2) Box(Modifier.weight(80f).fillMaxHeight().border(2.5.dp, line))
                    }
                }
            }
        }
        Fab(Color(0xFFD7262E))
    }
}

/** 7 · Agnes Martin: pale pencil lines, one per hour, on a soft ground; a block tints its hours and writes its name in pencil. */
@Composable
internal fun SchedMartin(s: Int) {
    val blocks = blocksOf(s)
    val ground = dayNight(Color(0xFFF3EEE6), Color(0xFF0D0C0B))
    val pencil = dayNight(Color(0xFF8C8478), Color(0xFF6E685F))
    val ink = dayNight(Color(0xFF4A453E), Color(0xFFD9D3C8))
    Page(Modifier.background(ground)) {
        Column(Modifier.fillMaxSize()) {
            SchedTop(ink)
            Box(Modifier.fillMaxSize().padding(start = 22.dp, end = 22.dp, bottom = 90.dp)) {
                val hours = 6..24
                val n = hours.count()
                Canvas(Modifier.fillMaxSize()) {
                    val step = size.height / n
                    fun y(m: Int) = (m.coerceAtMost(1440) - 360) / 60f * step
                    blocks.forEach { b -> drawRect(b.tone.copy(alpha = 0.22f), Offset(40.dp.toPx(), y(b.start)), Size(size.width - 40.dp.toPx(), (y(b.end.coerceAtMost(1440)) - y(b.start)).coerceAtLeast(step * 0.5f))) }
                    for (k in 0..n) drawLine(pencil.copy(alpha = if ((k + 6) % 6 == 0) 0.5f else 0.22f), Offset(40.dp.toPx(), k * step), Offset(size.width, k * step), 0.8.dp.toPx())
                    val yn = y(SCHED_NOW)
                    drawLine(nowCol.copy(alpha = 0.8f), Offset(32.dp.toPx(), yn), Offset(size.width, yn), 1.dp.toPx())
                }
                val stepDp = (860 - 28 - 56 - 90) / n.toFloat()
                PARTS.forEachIndexed { i, p ->
                    Column(Modifier.offset(y = ((p.from - 360) / 60f * stepDp).dp + 4.dp)) { PartGlyph(i, ink.copy(alpha = 0.55f), 13.dp); T(schedHm(p.from), 9.sp, ink.copy(alpha = 0.5f)) }
                    if (blocks.none { partOf(it) == i } && p.from < 1440) T("free", 12.sp, ink.copy(alpha = 0.35f), modifier = Modifier.offset(x = 52.dp, y = ((p.from + 90 - 360) / 60f * stepDp).dp), italic = true, serif = true)
                }
                blocks.forEach { b ->
                    Row(Modifier.offset(x = 52.dp, y = ((b.start - 360) / 60f * stepDp).dp + 3.dp), verticalAlignment = Alignment.CenterVertically) {
                        T(b.name, 15.sp, ink, serif = true, italic = true); Spacer(Modifier.width(10.dp)); T(schedSpan(b), 11.sp, ink.copy(alpha = 0.6f))
                    }
                }
            }
        }
        Fab(dayNight(Color(0xFF8C8478), Color(0xFF6E685F)))
    }
}

/** 8 · Hiroshige's Tōkaidō: the day is a road winding down the page; blocks are stations along it; a free part is a rest stop. */
@Composable
internal fun SchedRoad(s: Int) {
    val blocks = blocksOf(s)
    val paper = dayNight(Color(0xFFF1E9D8), Color(0xFF0E0D0B))
    val ink = dayNight(Color(0xFF2B2418), Color(0xFFEDE3CF))
    val road = dayNight(Color(0xFFD8C7A2), Color(0xFF3A3326))
    Page(Modifier.background(paper)) {
        Column(Modifier.fillMaxSize()) {
            SchedTop(ink)
            Box(Modifier.fillMaxSize().padding(bottom = 90.dp)) {
                val stops = PARTS.indices.flatMap { i -> blocks.filter { partOf(it) == i }.map { it as Any }.ifEmpty { listOf(i) } }
                Canvas(Modifier.fillMaxSize()) {
                    val p = Path()
                    val n = stops.size
                    p.moveTo(size.width * 0.5f, 0f)
                    for (k in 0 until n) {
                        val y = size.height * (k + 0.5f) / n
                        val x = size.width * (if (k % 2 == 0) 0.3f else 0.7f)
                        val py = size.height * (k) / n
                        p.cubicTo(size.width * (if (k % 2 == 0) 0.7f else 0.3f), py, x, y - size.height * 0.25f / n, x, y)
                    }
                    p.lineTo(size.width * 0.5f, size.height)
                    drawPath(p, road, style = Stroke(22.dp.toPx(), cap = StrokeCap.Round))
                    drawPath(p, ink.copy(alpha = 0.25f), style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f))))
                    // Distant hills.
                    for (k in 0..2) {
                        val hy = size.height * (0.15f + k * 0.33f)
                        drawPath(Path().apply { moveTo(size.width * 0.75f, hy); quadraticTo(size.width * 0.88f, hy - 40.dp.toPx(), size.width, hy - 8.dp.toPx()); lineTo(size.width, hy); close() }, ink.copy(alpha = 0.07f))
                    }
                }
                val h = 860 - 28 - 56 - 90
                stops.forEachIndexed { k, st ->
                    val y = (h * (k + 0.5f) / stops.size).dp
                    val left = k % 2 == 0
                    Row(Modifier.fillMaxWidth().offset(y = y - 20.dp).padding(horizontal = 18.dp), horizontalArrangement = if (left) Arrangement.Start else Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                        if (st is SchedBlk) {
                            Box(Modifier.size(34.dp).clip(RoundedCornerShape(6.dp)).background(st.tone), contentAlignment = Alignment.Center) { BlkGlyph(st, Color.White) }
                            Spacer(Modifier.width(10.dp))
                            Column { T(st.name, 15.sp, ink, FontWeight.Medium); T(schedSpan(st), 11.sp, ink.copy(alpha = 0.6f)) }
                        } else {
                            val i = st as Int
                            Box(Modifier.size(34.dp).clip(RoundedCornerShape(6.dp)).border(1.4.dp, ink.copy(alpha = 0.35f), RoundedCornerShape(6.dp)), contentAlignment = Alignment.Center) { PartGlyph(i, ink.copy(alpha = 0.5f)) }
                            Spacer(Modifier.width(10.dp))
                            Column { T(PARTS[i].name, 14.sp, ink.copy(alpha = 0.55f)); T("a rest stop  +", 11.sp, ink.copy(alpha = 0.4f)) }
                        }
                    }
                }
            }
        }
        Fab(Color(0xFFB23A2A))
    }
}

/** 9 · The Genji scroll (emaki): four scenes, one per part, divided by gold clouds; each scene shows its hour's sky and its blocks. */
@Composable
internal fun SchedScroll(s: Int) {
    val blocks = blocksOf(s)
    val gold = Color(0xFFD9B15C)
    val ink = dayNight(Color(0xFF2B2418), Color(0xFFEDE3CF))
    Page(Modifier.background(dayNight(Color(0xFFF3EAD6), Color(0xFF0B0A08)))) {
        Column(Modifier.fillMaxSize()) {
            SchedTop(ink)
            Column(Modifier.fillMaxWidth().weight(1f).padding(start = 14.dp, end = 14.dp, bottom = 92.dp)) {
                PARTS.forEachIndexed { i, p ->
                    val inPart = blocks.filter { partOf(it) == i }
                    val (t, b) = skyOf(p)
                    Box(Modifier.fillMaxWidth().weight(1f)) {
                        Canvas(Modifier.fillMaxSize()) {
                            drawRect(Brush.verticalGradient(listOf(t, b)))
                            if (night) drawRect(Color.Black.copy(alpha = 0.25f))
                            // Gold clouds along the top and bottom edges: rounded lobes.
                            for (edge in 0..1) {
                                val y0 = if (edge == 0) 0f else size.height
                                val s0 = Seed((i * 2 + edge).toLong())
                                var x = -10f
                                while (x < size.width + 20f) {
                                    val r = (10f + s0.f() * 14f).dp.toPx()
                                    drawCircle(gold, r, Offset(x, y0 + (if (edge == 0) 1 else -1) * r * 0.35f))
                                    x += r * 1.3f
                                }
                            }
                        }
                        Column(Modifier.align(Alignment.CenterStart).padding(horizontal = 16.dp)) {
                            val dark = lerp(t, b, 0.5f).luminance() < 0.4f || night
                            val w = if (dark) Color.White else Color(0xFF2B2418)
                            Row(verticalAlignment = Alignment.CenterVertically) { PartGlyph(i, w.copy(alpha = 0.8f), 14.dp); Spacer(Modifier.width(6.dp)); T(p.name, 12.sp, w.copy(alpha = 0.8f)) }
                            Spacer(Modifier.height(4.dp))
                            if (inPart.isEmpty()) T("free  +", 15.sp, w.copy(alpha = 0.6f), serif = true, italic = true)
                            inPart.forEach { bk -> Row(verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(8.dp).clip(CircleShape).background(bk.tone)); Spacer(Modifier.width(8.dp)); T(bk.name, 15.sp, w, FontWeight.Medium, serif = true); Spacer(Modifier.width(8.dp)); T(schedSpan(bk), 11.sp, w.copy(alpha = 0.7f)) } }
                        }
                    }
                }
            }
        }
        Fab(Color(0xFFB8862E))
    }
}

/** 10 · Rothko: each part of the day is a soft field of its sky's colour; blocks are lighter bands floating in it. */
@Composable
internal fun SchedRothko(s: Int) {
    val blocks = blocksOf(s)
    Page(Modifier.background(dayNight(Color(0xFF2A2422), Color(0xFF080707)))) {
        Column(Modifier.fillMaxSize()) {
            SchedTop(Color(0xFFF1E6DA))
            Column(Modifier.fillMaxWidth().weight(1f).padding(start = 16.dp, end = 16.dp, bottom = 92.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                PARTS.forEachIndexed { i, p ->
                    val inPart = blocks.filter { partOf(it) == i }
                    val (t, b) = skyOf(p)
                    val field = lerp(t, b, 0.5f).let { if (night) lerp(it, Color.Black, 0.35f) else it }
                    Box(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(10.dp)).background(Brush.verticalGradient(listOf(field.copy(alpha = 0.85f), field, field.copy(alpha = 0.9f))))) {
                        val w = if (field.luminance() < 0.4f) Color.White else Color(0xFF2A2018)
                        Row(Modifier.align(Alignment.TopStart).padding(10.dp), verticalAlignment = Alignment.CenterVertically) { PartGlyph(i, w.copy(alpha = 0.7f), 13.dp); Spacer(Modifier.width(6.dp)); T(p.name, 11.sp, w.copy(alpha = 0.7f)) }
                        Column(Modifier.align(Alignment.Center).fillMaxWidth().padding(horizontal = 18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (inPart.isEmpty()) Box(Modifier.fillMaxWidth().height(30.dp).clip(RoundedCornerShape(15.dp)).background(Color.White.copy(alpha = 0.10f)), contentAlignment = Alignment.Center) { T("+", 18.sp, w.copy(alpha = 0.6f), FontWeight.Light) }
                            inPart.forEach { bk ->
                                Row(Modifier.fillMaxWidth().height(30.dp).clip(RoundedCornerShape(15.dp)).background(lerp(field, Color.White, 0.35f).copy(alpha = 0.75f)).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.size(8.dp).clip(CircleShape).background(bk.tone)); Spacer(Modifier.width(8.dp))
                                    T(bk.name, 14.sp, Color(0xFF1E1A16), FontWeight.Medium, modifier = Modifier.weight(1f)); T(schedSpan(bk), 11.sp, Color(0xFF1E1A16).copy(alpha = 0.6f))
                                }
                            }
                        }
                    }
                }
            }
        }
        Fab(Color(0xFFC8553D))
    }
}

internal val SCHED_LOOKS: List<Pair<String, @Composable (Int) -> Unit>> = listOf(
    "sched1" to { s -> SchedWindows(s) },
    "sched2" to { s -> SchedRibbon(s) },
    "sched3" to { s -> SchedSections(s) },
    "sched4" to { s -> SchedDial(s) },
    "sched5" to { s -> SchedSky(s) },
    "sched6" to { s -> SchedMondrian(s) },
    "sched7" to { s -> SchedMartin(s) },
    "sched8" to { s -> SchedRoad(s) },
    "sched9" to { s -> SchedScroll(s) },
    "sched10" to { s -> SchedRothko(s) },
)
