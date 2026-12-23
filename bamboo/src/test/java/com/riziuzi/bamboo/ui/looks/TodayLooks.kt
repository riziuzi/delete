package com.riziuzi.bamboo.ui.looks

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.riziuzi.bamboo.R
import com.riziuzi.bamboo.ui.Bamboo
import com.riziuzi.bamboo.ui.SampleDeskPhoto
import com.riziuzi.bamboo.ui.dayNight

/*
 * Round 15 · "Today" (Check today and Night check as one screen), drawn for real: five ways that grow out of the four
 * you liked (1 the line through the day, 6 the calendar day, 7 the receipt, 10 the strip and its sheet). Test-only
 * until one is picked: the frames in TodayLooksFrames film each in the day and night look.
 */

// ------------------------------------------------------------------ the sample day: Wed 23 Dec, 8:10 pm

internal enum class HK { HEARD, UNSURE, GAP, PLANNED }

/** One half hour: the check-in's minute (its end), what it heard, how it went; a gap's desk photo saw someone or not. */
internal data class Half(val at: Int, val said: String, val kind: HK, val seen: Boolean = true) {
    val coins get() = when (kind) { HK.HEARD, HK.UNSURE -> 10; else -> 0 }
}

internal data class Blk(val name: String, val color: Color, val from: Int, val to: Int, val halves: List<Half>)

internal const val NOW = 20 * 60 + 10
internal val DAY = listOf(
    Blk("Polity", Color(0xFF5B8FB9), 540, 660, listOf(
        Half(570, "polity articles", HK.HEARD), Half(600, "fundamental rights", HK.HEARD),
        Half(630, "", HK.GAP, seen = true), Half(660, "revision of article 21", HK.HEARD),
    )),
    Blk("Maths", Color(0xFFE0B23D), 840, 930, listOf(
        Half(870, "probability, a bit stuck", HK.UNSURE), Half(900, "", HK.GAP, seen = false), Half(930, "integration problems", HK.HEARD),
    )),
    Blk("History", Color(0xFFC9776B), 1080, 1140, listOf(Half(1110, "akbar and the mughals", HK.HEARD), Half(1140, "mughal dates", HK.HEARD))),
    Blk("DSA", Color(0xFF4EA87A), 1260, 1290, listOf(Half(1290, "", HK.PLANNED))),
)
private val ALL = DAY.flatMap { b -> b.halves.map { b to it } }
private val GAPS = ALL.filter { it.second.kind == HK.GAP }
private val COUNTED = ALL.count { it.second.coins > 0 }
private val TOTAL = ALL.sumOf { it.second.coins }

/** The strip's half hours, 6 am to 10 pm. */
private const val STRIP_FROM = 360
private const val STRIP_CELLS = 32
private fun cellKind(i: Int): HK? {
    val end = STRIP_FROM + 30 * (i + 1)
    return ALL.firstOrNull { it.second.at == end }?.second?.kind
}

private fun clock(m: Int, ampm: Boolean = false): String {
    val h = (m / 60) % 24
    val s = "${if (h % 12 == 0) 12 else h % 12}:${(m % 60).toString().padStart(2, '0')}"
    return if (ampm) s + if (h < 12) " am" else " pm" else s
}
private fun hourWord(m: Int) = "${if ((m / 60) % 12 == 0) 12 else (m / 60) % 12}"

// ------------------------------------------------------------------ colours, letters and small parts

private object TL {
    val Line get() = dayNight(Color(0xFFE3E8E5), Color(0xFF1B2622))
    val Faint get() = dayNight(Color(0xFF9AA6A1), Color(0xFF5F6F69))
    val Green get() = dayNight(Color(0xFF34B082), Color(0xFF5FD1A0))
    val GreenPale get() = dayNight(Color(0xFFE4F5EC), Color(0xFF0F2C21))
    val Amber get() = dayNight(Color(0xFFE2A43A), Color(0xFFE9C25E))
    val AmberPale get() = dayNight(Color(0xFFFFF2CC), Color(0xFF2E2610))
    val Red get() = dayNight(Color(0xFFE0675C), Color(0xFFFF7468))
    val RedPale get() = dayNight(Color(0xFFFDECEB), Color(0xFF2A1513))
    val Track get() = dayNight(Color(0xFFE1E7E3), Color(0xFF1A2622))
    val Gold = Color(0xFFE5B84B)
    val Receipt get() = dayNight(Color(0xFFFFFDF6), Color(0xFF141C1A))
    val ReceiptInk get() = dayNight(Color(0xFF2B2A27), Color(0xFFD9DED8))
}

/** The heard words, in the app's own slanted Roboto Flex. */
private val Said = FontFamily(Font(R.font.roboto_flex_slant, FontWeight.Normal))
private val Mono = FontFamily.Monospace

@Composable
private fun T(s: String, size: TextUnit = 14.sp, color: Color = Bamboo.Ink, weight: FontWeight = FontWeight.Normal, family: FontFamily? = null, modifier: Modifier = Modifier, align: TextAlign? = null, spacing: TextUnit = TextUnit.Unspecified) =
    Text(s, fontSize = size, color = color, fontWeight = weight, fontFamily = family, modifier = modifier, textAlign = align, letterSpacing = spacing, maxLines = 1, overflow = TextOverflow.Ellipsis)

/** The top: ☰, "Today", the date, and a red ring with how many half hours wait to be settled. */
@Composable
private fun Top(date: String = "Wed 23 Dec", gaps: Int = GAPS.size) {
    Row(Modifier.fillMaxWidth().height(64.dp).padding(start = 4.dp, end = 18.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Menu, null, tint = Bamboo.Ink, modifier = Modifier.size(22.dp)) }
        Column(Modifier.weight(1f)) {
            T("Today", 22.sp, weight = FontWeight.Medium)
            T(date, 12.5.sp, Bamboo.InkSoft)
        }
        if (gaps > 0) Box(Modifier.size(30.dp).border(2.dp, TL.Red, CircleShape), contentAlignment = Alignment.Center) { T("$gaps", 13.sp, TL.Red, FontWeight.Medium) }
    }
}

@Composable
private fun Photo(seen: Boolean, seed: Long, w: Dp, h: Dp, corner: Dp = 8.dp) =
    Box(Modifier.size(w, h).clip(RoundedCornerShape(corner))) { SampleDeskPhoto(seed, seen) }

/** ✕ and ✓ for a half hour with no answer. */
@Composable
private fun Settle(size: Dp = 36.dp, words: Boolean = false) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Pill(Icons.Rounded.Close, if (words) "I wasn't" else null, TL.Red, TL.RedPale, size)
        Pill(Icons.Rounded.Check, if (words) "I was studying" else null, TL.Green, TL.GreenPale, size)
    }
}

@Composable
private fun Pill(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String?, fg: Color, bg: Color, size: Dp) {
    Row(
        Modifier.height(size).clip(RoundedCornerShape(size / 2)).background(bg).padding(horizontal = if (label != null) 14.dp else 0.dp).let { if (label == null) it.width(size) else it },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        Icon(icon, null, tint = fg, modifier = Modifier.size(size * 0.5f))
        if (label != null) { Spacer(Modifier.width(6.dp)); T(label, 14.sp, fg, FontWeight.Medium) }
    }
}

@Composable
private fun Coin(size: Dp = 14.dp) = Canvas(Modifier.size(size)) {
    drawCircle(TL.Gold)
    drawCircle(Color.Black.copy(alpha = 0.16f), radius = this.size.minDimension * 0.33f, style = Stroke(this.size.minDimension * 0.09f))
}

/** A node on the day's line: ✓ filled green, ? amber, a red ring for no answer, a dashed ring for what's planned. */
@Composable
private fun Node(kind: HK, size: Dp = 14.dp) = Canvas(Modifier.size(size)) {
    val r = this.size.minDimension / 2f
    when (kind) {
        HK.HEARD -> {
            drawCircle(TL.Green)
            val p = androidx.compose.ui.graphics.Path().apply { moveTo(r * 0.55f, r * 1.02f); lineTo(r * 0.88f, r * 1.34f); lineTo(r * 1.45f, r * 0.7f) }
            drawPath(p, Color.White, style = Stroke(r * 0.26f, cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
        }
        HK.UNSURE -> { drawCircle(TL.Amber); drawCircle(Color.White, r * 0.18f, Offset(r, r * 1.45f)); drawLine(Color.White, Offset(r, r * 0.55f), Offset(r, r * 1.05f), r * 0.24f, androidx.compose.ui.graphics.StrokeCap.Round) }
        HK.GAP -> drawCircle(TL.Red, r - r * 0.16f, style = Stroke(r * 0.32f))
        HK.PLANNED -> drawCircle(TL.Faint, r - 1.5f, style = Stroke(2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 4f))))
    }
}

/** The day's half hours as a strip (round 14's Habit Analytics strip), with a now tick and hours under it. */
@Composable
private fun Strip(height: Dp = 22.dp, selected: Int = -1, labels: Boolean = true) {
    val green = TL.Green; val amber = TL.Amber; val red = TL.Red; val track = TL.Track; val faint = TL.Faint; val ink = Bamboo.Ink
    Column {
        Canvas(Modifier.fillMaxWidth().height(height)) {
            val gap = 2.dp.toPx()
            val w = (size.width - gap * (STRIP_CELLS - 1)) / STRIP_CELLS
            val cr = CornerRadius(3.dp.toPx())
            for (i in 0 until STRIP_CELLS) {
                val tl = Offset(i * (w + gap), 0f)
                val sz = Size(w, size.height)
                when (cellKind(i)) {
                    HK.HEARD -> drawRoundRect(green, tl, sz, cr)
                    HK.UNSURE -> drawRoundRect(amber, tl, sz, cr)
                    HK.GAP -> {
                        drawRoundRect(red.copy(alpha = 0.14f), tl, sz, cr)
                        drawRoundRect(red, tl + Offset(1f, 1f), Size(w - 2f, size.height - 2f), cr, style = Stroke(2.dp.toPx()))
                    }
                    HK.PLANNED -> drawRoundRect(faint, tl, sz, cr, style = Stroke(1.2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 4f))))
                    null -> {
                        val inBlock = DAY.any { b -> STRIP_FROM + 30 * i >= b.from && STRIP_FROM + 30 * i < b.to }
                        drawRoundRect(if (inBlock) track else track.copy(alpha = 0.45f), tl, sz, cr)
                    }
                }
                if (i == selected) drawRoundRect(ink, tl - Offset(2f, 2f), Size(w + 4f, size.height + 4f), cr, style = Stroke(1.5.dp.toPx()))
            }
            val nx = (NOW - STRIP_FROM) / 30f * (w + gap)
            drawLine(red, Offset(nx, -3.dp.toPx()), Offset(nx, size.height + 3.dp.toPx()), 2.dp.toPx())
        }
        if (labels) Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            listOf(6, 9, 12, 3, 6, 9).forEach { T("$it", 10.5.sp, TL.Faint, modifier = Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun Screen(content: @Composable BoxScope.() -> Unit) = Box(Modifier.fillMaxSize().background(Bamboo.Paper), content = content)

// ================================================================== 1 · the line, with the day on top (1 + 10)

/**
 * The day's strip sits on top: the whole day at a glance, red rings where a check-in went unanswered. Under it, one line
 * runs through the day (design 1): your words beside each ✓, the coins at the right. A gap opens right on the line with
 * its desk photo and ✕ ✓; tap a square on the strip and the line scrolls there.
 */
@Composable
internal fun TodayLine() = Screen {
    Column(Modifier.fillMaxSize()) {
        Top()
        Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Bamboo.Card).padding(14.dp)) {
            Strip(height = 24.dp, selected = 8)
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Coin(15.dp); Spacer(Modifier.width(6.dp)); T("$TOTAL", 15.sp, weight = FontWeight.Medium)
                T("  ·  $COUNTED of ${COUNTED + GAPS.size} half hours", 13.sp, Bamboo.InkSoft)
            }
        }
        Spacer(Modifier.height(14.dp))
        Box(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp)) {
            // The line, behind the nodes.
            Box(Modifier.padding(start = 57.dp, top = 30.dp).width(2.dp).height(620.dp).background(TL.Line))
            Column {
                DAY.forEachIndexed { bi, b ->
                    if (bi > 0) Row(Modifier.height(22.dp), verticalAlignment = Alignment.CenterVertically) {
                        Spacer(Modifier.width(78.dp)); T("${(b.from - DAY[bi - 1].to) / 60} h free", 11.sp, TL.Faint)
                    }
                    Row(Modifier.height(30.dp), verticalAlignment = Alignment.CenterVertically) {
                        T(clock(b.from), 11.sp, TL.Faint, modifier = Modifier.width(44.dp), align = TextAlign.End)
                        Spacer(Modifier.width(8.dp))
                        Box(Modifier.size(14.dp).clip(RoundedCornerShape(4.dp)).background(b.color))
                        Spacer(Modifier.width(12.dp))
                        T(b.name, 14.sp, weight = FontWeight.Medium)
                        T("  ${hourWord(b.from)} – ${hourWord(b.to)}${if (b.to % 60 != 0) ":30" else ""}", 12.sp, Bamboo.InkSoft)
                    }
                    b.halves.forEach { h ->
                        when (h.kind) {
                            HK.GAP -> Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                T(clock(h.at), 11.sp, TL.Red, modifier = Modifier.width(44.dp), align = TextAlign.End)
                                Spacer(Modifier.width(7.dp)); Node(HK.GAP, 16.dp); Spacer(Modifier.width(12.dp))
                                Row(
                                    Modifier.weight(1f).shadow(2.dp, RoundedCornerShape(14.dp)).clip(RoundedCornerShape(14.dp)).background(Bamboo.Card).padding(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Photo(h.seen, h.at.toLong(), 46.dp, 60.dp)
                                    Spacer(Modifier.width(10.dp))
                                    Column(Modifier.weight(1f)) {
                                        T("no answer", 13.sp, TL.Red, FontWeight.Medium)
                                        T(if (h.seen) "you were at the desk" else "no one at the desk", 11.5.sp, Bamboo.InkSoft)
                                    }
                                    Settle(34.dp)
                                }
                            }
                            HK.PLANNED -> Row(Modifier.height(28.dp), verticalAlignment = Alignment.CenterVertically) {
                                T(clock(b.from), 11.sp, TL.Faint, modifier = Modifier.width(44.dp), align = TextAlign.End)
                                Spacer(Modifier.width(8.dp)); Node(HK.PLANNED); Spacer(Modifier.width(12.dp))
                                T("in 50 min", 13.sp, TL.Faint)
                            }
                            else -> Row(Modifier.height(30.dp), verticalAlignment = Alignment.CenterVertically) {
                                T(clock(h.at), 11.sp, Bamboo.InkSoft, modifier = Modifier.width(44.dp), align = TextAlign.End)
                                Spacer(Modifier.width(8.dp)); Node(h.kind); Spacer(Modifier.width(12.dp))
                                T("“${h.said}”", 15.sp, family = Said, modifier = Modifier.weight(1f))
                                T("+${h.coins}", 11.5.sp, TL.Faint)
                            }
                        }
                    }
                    if (bi == 2) Row(Modifier.height(26.dp), verticalAlignment = Alignment.CenterVertically) {
                        T(clock(NOW), 11.sp, TL.Red, FontWeight.Medium, modifier = Modifier.width(44.dp), align = TextAlign.End)
                        Spacer(Modifier.width(10.dp)); Box(Modifier.size(10.dp).clip(CircleShape).background(TL.Red)); Spacer(Modifier.width(14.dp))
                        Box(Modifier.weight(1f).height(1.5.dp).background(TL.Red.copy(alpha = 0.5f)))
                    }
                }
            }
        }
    }
}

// ================================================================== 2 · the calendar day, settled in a sheet (6 + 10)

private val HOUR = 40.dp
private const val GRID_FROM = 9 * 60

/**
 * The day as a calendar (design 6): each block a soft column in its colour, its half hours inside with a ✓ and your
 * words, an unanswered one striped red with its photo. The sheet from design 10 sits at the bottom with the first one to
 * settle: the photo big, and two plain answers.
 */
@Composable
internal fun TodayCalendar() = Screen {
    Column(Modifier.fillMaxSize()) {
        Top()
        Box(Modifier.fillMaxWidth().padding(start = 8.dp, end = 16.dp, top = 6.dp)) {
            val hours = (GRID_FROM / 60)..21
            hours.forEach { h ->
                Row(Modifier.offset(y = HOUR * (h - GRID_FROM / 60)), verticalAlignment = Alignment.Top) {
                    T(hourWord(h * 60) + if (h == 12) " pm" else "", 10.5.sp, TL.Faint, modifier = Modifier.width(40.dp).offset(y = (-7).dp), align = TextAlign.End)
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.weight(1f).height(1.dp).background(TL.Line))
                }
            }
            DAY.forEach { b -> CalBlock(b) }
            // Now.
            Row(Modifier.offset(y = HOUR * ((NOW - GRID_FROM) / 60f) - 5.dp), verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.width(42.dp)); Box(Modifier.size(10.dp).clip(CircleShape).background(TL.Red))
                Box(Modifier.weight(1f).height(2.dp).background(TL.Red))
            }
        }
    }
    // The sheet: the first half hour to settle.
    val (b, h) = GAPS.first()
    Column(
        Modifier.align(Alignment.BottomCenter).fillMaxWidth().shadow(16.dp, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
            .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(Bamboo.Card).padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
    ) {
        Box(Modifier.fillMaxWidth().height(24.dp), contentAlignment = Alignment.Center) { Box(Modifier.size(36.dp, 4.dp).clip(RoundedCornerShape(2.dp)).background(TL.Line)) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            T("1 of ${GAPS.size} to settle", 12.5.sp, Bamboo.InkSoft, modifier = Modifier.weight(1f))
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) { GAPS.forEachIndexed { i, _ -> Box(Modifier.size(6.dp).clip(CircleShape).background(if (i == 0) TL.Red else TL.Line)) } }
        }
        Spacer(Modifier.height(10.dp))
        Row {
            Photo(h.seen, h.at.toLong(), 84.dp, 110.dp, 12.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(b.color)); Spacer(Modifier.width(6.dp)); T(b.name, 14.sp, Bamboo.InkSoft) }
                T("${clock(h.at - 30)} – ${clock(h.at)}", 22.sp, weight = FontWeight.Light, modifier = Modifier.padding(top = 2.dp))
                T("no answer · you were at the desk", 12.5.sp, TL.Red)
                Spacer(Modifier.height(10.dp))
                T("+5 if you were studying", 12.sp, TL.Faint)
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.weight(1f)) { WidePill(Icons.Rounded.Close, "I wasn't", TL.Red, TL.RedPale) }
            Box(Modifier.weight(1.4f)) { WidePill(Icons.Rounded.Check, "I was studying", Color.White, TL.Green) }
        }
    }
}

@Composable
private fun WidePill(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, fg: Color, bg: Color) {
    Row(Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(24.dp)).background(bg), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
        Icon(icon, null, tint = fg, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)); T(label, 15.sp, fg, FontWeight.Medium)
    }
}

@Composable
private fun CalBlock(b: Blk) {
    val top = HOUR * ((b.from - GRID_FROM) / 60f)
    val tall = HOUR * ((b.to - b.from) / 60f)
    val planned = b.halves.all { it.kind == HK.PLANNED }
    Box(
        Modifier.padding(start = 52.dp).offset(y = top + 1.dp).fillMaxWidth().height(tall - 2.dp).clip(RoundedCornerShape(10.dp))
            .background(if (planned) Color.Transparent else b.color.copy(alpha = 0.16f))
            .let { if (planned) it.border(1.2.dp, b.color.copy(alpha = 0.7f), RoundedCornerShape(10.dp)) else it },
    ) {
        Box(Modifier.width(4.dp).fillMaxHeight().background(b.color))
        Column(Modifier.padding(start = 10.dp, end = 6.dp)) {
            if (planned) {
                Row(Modifier.height(tall - 2.dp), verticalAlignment = Alignment.CenterVertically) { T(b.name, 12.sp, b.color, FontWeight.Medium); T("  in 50 min", 11.sp, TL.Faint) }
                return@Column
            }
            b.halves.forEach { h ->
                Row(Modifier.height(HOUR / 2).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    when (h.kind) {
                        HK.GAP -> {
                            Hatch(Modifier.weight(1f).height(HOUR / 2 - 4.dp))
                            Spacer(Modifier.width(6.dp))
                            Photo(h.seen, h.at.toLong(), 14.dp, 18.dp, 3.dp)
                        }
                        else -> {
                            Node(h.kind, 11.dp); Spacer(Modifier.width(6.dp))
                            T(h.said, 12.5.sp, family = Said, modifier = Modifier.weight(1f))
                            T(clock(h.at), 10.sp, TL.Faint)
                        }
                    }
                }
            }
        }
    }
}

/** An unanswered half hour inside a block: red stripes, with "no answer" over them. */
@Composable
private fun Hatch(modifier: Modifier) {
    val red = TL.Red
    Box(modifier.clip(RoundedCornerShape(5.dp)), contentAlignment = Alignment.CenterStart) {
        Canvas(Modifier.matchParentSize()) {
            drawRect(red.copy(alpha = 0.1f))
            var x = -size.height
            while (x < size.width) { drawLine(red.copy(alpha = 0.35f), Offset(x, size.height), Offset(x + size.height, 0f), 1.5.dp.toPx()); x += 7.dp.toPx() }
        }
        T("no answer", 11.5.sp, red, FontWeight.Medium, modifier = Modifier.padding(start = 6.dp))
    }
}

// ================================================================== 3 · a receipt, and the day's barcode (7 + 10 + 1)

private val zigzag = GenericShape { size, _ ->
    val t = 8f
    val n = (size.width / (t * 2)).toInt().coerceAtLeast(1)
    val step = size.width / n
    moveTo(0f, t)
    for (i in 0 until n) { lineTo(i * step + step / 2, 0f); lineTo((i + 1) * step, t) }
    lineTo(size.width, size.height - t)
    for (i in n - 1 downTo 0) { lineTo(i * step + step / 2, size.height); lineTo(i * step, size.height - t) }
    close()
}

/**
 * The day printed as a receipt (design 7): a line per half hour with your words and the coins, a dotted leader between
 * them. A half hour with no answer prints its photo and ✕ ✓ right there (design 1's line runs down the left as its
 * dots). At the foot, the total and the day's barcode: the strip of design 10, one bar per half hour.
 */
@Composable
internal fun TodayReceipt() = Screen {
    Column(Modifier.fillMaxSize()) {
        Top()
        Box(
            Modifier.padding(horizontal = 22.dp).fillMaxWidth().shadow(6.dp, zigzag).clip(zigzag).background(TL.Receipt)
                .padding(start = 18.dp, end = 18.dp, top = 22.dp, bottom = 24.dp),
        ) {
            val ink = TL.ReceiptInk
            Column {
                T("BAMBOO", 15.sp, ink, FontWeight.Bold, Mono, Modifier.fillMaxWidth(), TextAlign.Center, 4.sp)
                T("WED 23 DEC · 8:10 PM", 11.sp, ink.copy(alpha = 0.6f), family = Mono, modifier = Modifier.fillMaxWidth(), align = TextAlign.Center)
                Dashes(ink)
                DAY.filter { b -> b.halves.none { it.kind == HK.PLANNED } }.forEach { b ->
                    Row(Modifier.padding(top = 6.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(8.dp).background(b.color)); Spacer(Modifier.width(6.dp))
                        T("${b.name.uppercase()}  ${clock(b.from)}–${clock(b.to)}", 11.sp, ink, FontWeight.Bold, Mono)
                    }
                    b.halves.forEach { h ->
                        if (h.kind == HK.GAP) Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                            T(clock(h.at).padStart(5), 12.sp, TL.Red, family = Mono, modifier = Modifier.width(48.dp))
                            Photo(h.seen, h.at.toLong(), 26.dp, 34.dp, 3.dp)
                            Spacer(Modifier.width(8.dp))
                            T("no answer", 12.sp, TL.Red, family = Mono, modifier = Modifier.weight(1f))
                            Settle(28.dp)
                        } else Row(Modifier.height(22.dp), verticalAlignment = Alignment.CenterVertically) {
                            T(clock(h.at).padStart(5), 12.sp, ink.copy(alpha = 0.7f), family = Mono, modifier = Modifier.width(48.dp))
                            T(h.said + if (h.kind == HK.UNSURE) " ?" else "", 12.sp, ink, family = Mono)
                            Leader(ink, Modifier.weight(1f))
                            T("${h.coins}", 12.sp, ink, family = Mono)
                        }
                    }
                }
                Dashes(ink)
                Row(Modifier.height(20.dp), verticalAlignment = Alignment.CenterVertically) {
                    T("COUNTED  $COUNTED × 10", 11.5.sp, ink.copy(alpha = 0.7f), family = Mono); Leader(ink, Modifier.weight(1f)); T("$TOTAL", 11.5.sp, ink, family = Mono)
                }
                Row(Modifier.height(20.dp), verticalAlignment = Alignment.CenterVertically) {
                    T("TO SETTLE  ${GAPS.size} × 5", 11.5.sp, TL.Red, family = Mono); Leader(ink, Modifier.weight(1f)); T("+${GAPS.size * 5}?", 11.5.sp, TL.Red, family = Mono)
                }
                Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    T("TODAY", 18.sp, ink, FontWeight.Bold, Mono, Modifier.weight(1f), spacing = 2.sp)
                    Coin(18.dp); Spacer(Modifier.width(6.dp)); T("$TOTAL", 20.sp, ink, FontWeight.Bold, Mono)
                }
                Spacer(Modifier.height(12.dp))
                Barcode(ink)
                Row(Modifier.fillMaxWidth().padding(top = 3.dp)) {
                    T("6 AM", 9.5.sp, ink.copy(alpha = 0.55f), family = Mono, modifier = Modifier.weight(1f))
                    T("10 PM", 9.5.sp, ink.copy(alpha = 0.55f), family = Mono)
                }
            }
        }
    }
}

@Composable
private fun Dashes(ink: Color) = Canvas(Modifier.fillMaxWidth().padding(vertical = 8.dp).height(1.dp)) {
    drawLine(ink.copy(alpha = 0.45f), Offset(0f, 0f), Offset(size.width, 0f), 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 5f)))
}

@Composable
private fun Leader(ink: Color, modifier: Modifier) = Canvas(modifier.padding(horizontal = 6.dp).height(10.dp)) {
    drawLine(ink.copy(alpha = 0.35f), Offset(0f, size.height * 0.75f), Offset(size.width, size.height * 0.75f), 1.2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(2f, 4f)))
}

/** The day's half hours as a barcode: tall dark bars studied, amber unsure, red with a notch unanswered, thin the rest. */
@Composable
private fun Barcode(ink: Color) {
    val amber = TL.Amber; val red = TL.Red
    Canvas(Modifier.fillMaxWidth().height(46.dp)) {
        val w = size.width / STRIP_CELLS
        for (i in 0 until STRIP_CELLS) {
            val x = i * w
            when (cellKind(i)) {
                HK.HEARD -> drawRect(ink, Offset(x + w * 0.12f, 0f), Size(w * 0.76f, size.height))
                HK.UNSURE -> drawRect(amber, Offset(x + w * 0.12f, 0f), Size(w * 0.76f, size.height))
                HK.GAP -> { drawRect(red, Offset(x + w * 0.12f, 0f), Size(w * 0.76f, size.height * 0.42f)); drawRect(red, Offset(x + w * 0.12f, size.height * 0.58f), Size(w * 0.76f, size.height * 0.42f)) }
                HK.PLANNED -> drawRect(ink.copy(alpha = 0.4f), Offset(x + w * 0.2f, 0f), Size(w * 0.6f, size.height), style = Stroke(1f))
                null -> drawRect(ink.copy(alpha = 0.55f), Offset(x + w * 0.42f, 0f), Size(w * 0.16f, size.height))
            }
        }
    }
}

// ================================================================== 4 · a card per block, each a small receipt (6 + 7 + 1 + 10)

/**
 * The total on top, big, with the day's strip under it. Then a card per block in its colour (design 6's blocks), its
 * half hours as receipt lines (design 7) with your words and coins, and its own small strip in the corner. A half hour
 * with no answer turns its line pale red, with the photo and ✕ ✓. The next block waits at the end, dashed.
 */
@Composable
internal fun TodayCards() = Screen {
    Column(Modifier.fillMaxSize()) {
        Top()
        Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.Bottom) {
            Coin(22.dp); Spacer(Modifier.width(8.dp))
            T("$TOTAL", 40.sp, weight = FontWeight.Light, modifier = Modifier.offset(y = 6.dp))
            Spacer(Modifier.width(10.dp))
            T("$COUNTED of ${COUNTED + GAPS.size} half hours · ${GAPS.size} to settle", 13.sp, Bamboo.InkSoft, modifier = Modifier.padding(bottom = 4.dp))
        }
        Spacer(Modifier.height(10.dp))
        Box(Modifier.padding(horizontal = 20.dp)) { Strip(height = 14.dp, labels = false) }
        Spacer(Modifier.height(14.dp))
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            DAY.forEach { b -> BlockCard(b) }
        }
    }
}

@Composable
private fun BlockCard(b: Blk) {
    val planned = b.halves.all { it.kind == HK.PLANNED }
    if (planned) {
        Row(
            Modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(16.dp)).border(1.2.dp, TL.Faint.copy(alpha = 0.6f), RoundedCornerShape(16.dp)).padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(b.color)); Spacer(Modifier.width(8.dp))
            T(b.name, 14.sp, weight = FontWeight.Medium); T("  ${clock(b.from)} pm", 13.sp, Bamboo.InkSoft, modifier = Modifier.weight(1f)); T("in 50 min", 12.5.sp, TL.Faint)
        }
        return
    }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Bamboo.Card)) {
        Row(Modifier.fillMaxWidth().background(b.color.copy(alpha = 0.14f)).padding(horizontal = 14.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(b.color)); Spacer(Modifier.width(8.dp))
            T(b.name, 14.sp, weight = FontWeight.Medium); T("  ${clock(b.from)} – ${clock(b.to)}", 12.sp, Bamboo.InkSoft, modifier = Modifier.weight(1f))
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                b.halves.forEach { h ->
                    Box(Modifier.size(9.dp, 14.dp).clip(RoundedCornerShape(2.dp)).let {
                        when (h.kind) { HK.GAP -> it.border(1.5.dp, TL.Red, RoundedCornerShape(2.dp)); HK.UNSURE -> it.background(TL.Amber); else -> it.background(TL.Green) }
                    })
                }
            }
        }
        b.halves.forEach { h ->
            if (h.kind == HK.GAP) Row(Modifier.fillMaxWidth().background(TL.RedPale).padding(horizontal = 14.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                T(clock(h.at), 12.sp, TL.Red, modifier = Modifier.width(40.dp))
                Photo(h.seen, h.at.toLong(), 34.dp, 44.dp, 6.dp)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) { T("no answer", 13.sp, TL.Red, FontWeight.Medium); T(if (h.seen) "at the desk" else "no one there", 11.5.sp, Bamboo.InkSoft) }
                Settle(32.dp)
            } else Row(Modifier.fillMaxWidth().height(32.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                T(clock(h.at), 12.sp, Bamboo.InkSoft, modifier = Modifier.width(40.dp))
                T(h.said, 14.5.sp, family = Said)
                if (h.kind == HK.UNSURE) T("  ?", 13.sp, TL.Amber, FontWeight.Medium)
                Leader(TL.Faint, Modifier.weight(1f))
                T("+${h.coins}", 12.sp, Bamboo.InkSoft)
            }
        }
        Spacer(Modifier.height(4.dp))
    }
}

// ================================================================== 5 · the calendar day, the line through it (6 + 1)

/**
 * A calendar where only the studied hours take room (design 6): each block's rows sit on a tint of its colour, an hour
 * label at each block's start, and the free hours fold into a thin break that says how long. One line runs down through
 * all of it (design 1), thick in the block's colour while it ran, with a node at every check-in. A gap opens into a card
 * across the row. Now is a red line in the folded evening.
 */
@Composable
internal fun TodayFolded() = Screen {
    Column(Modifier.fillMaxSize()) {
        Top()
        Column(Modifier.padding(horizontal = 14.dp)) {
            DAY.forEachIndexed { bi, b ->
                if (bi > 0) Fold((b.from - DAY[bi - 1].to), now = bi == 3)
                val planned = b.halves.all { it.kind == HK.PLANNED }
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (planned) Color.Transparent else b.color.copy(alpha = 0.10f))
                    .let { if (planned) it.border(1.2.dp, TL.Faint.copy(alpha = 0.5f), RoundedCornerShape(14.dp)) else it }) {
                    FoldRow(b.color, thick = !planned, label = { T(clock(b.from), 11.sp, Bamboo.InkSoft, FontWeight.Medium) }, node = {
                        Box(Modifier.size(12.dp).clip(RoundedCornerShape(3.dp)).background(b.color))
                    }) {
                        T(b.name, 14.sp, weight = FontWeight.Medium); T(if (planned) "  in 50 min" else "  ${clock(b.from)} – ${clock(b.to)}", 12.sp, Bamboo.InkSoft)
                    }
                    if (!planned) b.halves.forEach { h ->
                        if (h.kind == HK.GAP) FoldRow(b.color, thick = true, height = 78.dp, label = { T(clock(h.at), 11.sp, TL.Red) }, node = { Node(HK.GAP, 16.dp) }) {
                            Row(
                                Modifier.weight(1f).padding(end = 10.dp).clip(RoundedCornerShape(12.dp)).background(Bamboo.Card).padding(7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Photo(h.seen, h.at.toLong(), 44.dp, 58.dp, 7.dp); Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) { T("no answer", 13.sp, TL.Red, FontWeight.Medium); T("+5 if you studied", 11.5.sp, Bamboo.InkSoft) }
                                Settle(32.dp)
                            }
                        } else FoldRow(b.color, thick = true, label = { T(clock(h.at), 11.sp, TL.Faint) }, node = { Node(h.kind, 13.dp) }) {
                            T(h.said, 15.sp, family = Said, modifier = Modifier.weight(1f)); T("+${h.coins}", 11.5.sp, TL.Faint, modifier = Modifier.padding(end = 12.dp))
                        }
                    }
                }
            }
        }
    }
}

/** A row of the folded calendar: the hour label, the line (thick in the block's colour) with its node, and what's said. */
@Composable
private fun FoldRow(color: Color, thick: Boolean, height: Dp = 34.dp, label: @Composable () -> Unit, node: @Composable () -> Unit, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth().height(height), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(48.dp).padding(end = 6.dp), contentAlignment = Alignment.CenterEnd) { label() }
        Box(Modifier.width(22.dp).fillMaxHeight(), contentAlignment = Alignment.Center) {
            Box(Modifier.width(if (thick) 4.dp else 2.dp).fillMaxHeight().background(if (thick) color.copy(alpha = 0.75f) else TL.Line))
            node()
        }
        Spacer(Modifier.width(10.dp))
        content()
    }
}

/** The free time between blocks, folded: a wavy break in the line and how long it was. */
@Composable
private fun Fold(minutes: Int, now: Boolean) {
    val line = TL.Line; val red = TL.Red
    Row(Modifier.fillMaxWidth().height(if (now) 40.dp else 30.dp), verticalAlignment = Alignment.CenterVertically) {
        Spacer(Modifier.width(48.dp))
        Canvas(Modifier.width(22.dp).fillMaxHeight()) {
            val cx = size.width / 2
            val p = androidx.compose.ui.graphics.Path().apply {
                moveTo(cx, 0f)
                var y = 0f
                var s = 1
                while (y < size.height) { quadraticTo(cx + 5f * s, y + 5f, cx, y + 10f); y += 10f; s = -s }
            }
            drawPath(p, line, style = Stroke(2f))
        }
        Spacer(Modifier.width(10.dp))
        T("${minutes / 60} h${if (minutes % 60 != 0) " ${minutes % 60} min" else ""} free", 11.5.sp, TL.Faint)
        if (now) {
            Spacer(Modifier.width(10.dp))
            Box(Modifier.clip(RoundedCornerShape(8.dp)).background(red).padding(horizontal = 6.dp, vertical = 1.dp)) { T(clock(NOW), 11.sp, Color.White, FontWeight.Medium) }
            Box(Modifier.weight(1f).height(1.5.dp).background(red.copy(alpha = 0.5f)))
        }
    }
}

/** Each design by name, for the frames. */
internal val TODAY_LOOKS: List<Pair<String, @Composable () -> Unit>> = listOf(
    "today-1-line" to { TodayLine() },
    "today-2-calendar" to { TodayCalendar() },
    "today-3-receipt" to { TodayReceipt() },
    "today-4-cards" to { TodayCards() },
    "today-5-folded" to { TodayFolded() },
)
