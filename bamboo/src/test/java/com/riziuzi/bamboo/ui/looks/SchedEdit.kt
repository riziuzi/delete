package com.riziuzi.bamboo.ui.looks

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.riziuzi.bamboo.ui.Bamboo
import com.riziuzi.bamboo.ui.dayNight
import com.riziuzi.bamboo.ui.home.MoonGlyph
import com.riziuzi.bamboo.ui.lanterns.skyAt

/*
 * Round 18 (your note on Schedule · aligned · 1 · Windows: "there should not be the fixed afternoon or morning, the
 * user can hold it and delete it and create new blocks too; these should be representing blocks, editable blocks").
 *
 * No parts of the day any more: every block is its own window, onto the sky at its time, as tall as it is long. Free
 * time between blocks is a dashed slot with a +. Hold a window and it lifts; drag it onto the bin to remove it. Tap a
 * slot and a new window opens there; pick what and how long. Empty, the starter plan and a full day are the same page.
 */

private class Win(val key: String, val name: String, val start: Int, val end: Int, val tone: Color, val sleep: Boolean = false)

private val FULL = listOf(
    Win("polity", "Polity", 540, 660, Color(0xFF3FB888)),
    Win("maths", "Maths", 690, 780, Color(0xFF5B8FB9)),
    Win("history", "History", 900, 990, Color(0xFFE08A68)),
    Win("dsa", "DSA", 1080, 1140, Color(0xFF8E7CC3)),
    Win("sleep", "Night sleep", 1380, 1830, Color(0xFF2A5560), sleep = true),
)
private val STARTER = listOf(Win("focus", "Focus", 540, 660, Color(0xFF3FB888)), Win("sleep", "Night sleep", 1380, 1830, Color(0xFF2A5560), sleep = true))
private val NEW = Win("physics", "Physics", 750, 810, Color(0xFFE5B84B))

internal const val SE_END = 12.5f

internal val SE_PRESSES = listOf(
    Ob.Press(1.2f, 3.1f, "maths", to = "bin", moveAt = 1.9f, moveUntil = 2.9f),
    Ob.Press(5.6f, 5.8f, "slot-660"),
    Ob.Press(7.0f, 7.2f, "chip-physics"),
    Ob.Press(7.8f, 8.0f, "len-60"),
    Ob.Press(8.6f, 8.8f, "add"),
)

private fun p(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f)

/** A window's height for its length (sleep a fixed tall one). */
private fun winH(w: Win): Float = if (w.sleep) 92f else (52f + (w.end - w.start) / 60f * 22f).coerceIn(60f, 100f)

/** The schedule as a film ([t] seconds) or a still ([state] 0 empty, 1 starter, 2 full). */
@Composable
internal fun SchedEditFilm(t: Float) = SchedEdit(t, 2)

@Composable
internal fun SchedEditStill(state: Int) = SchedEdit(0f, state, still = true)

@Composable
private fun SchedEdit(t: Float, state: Int, still: Boolean = false) {
    val ink = Bamboo.Ink
    val bg = dayNight(Color(0xFFEFF4EF), Color(0xFF050807))
    // The film: Maths lifts at 1.7 s, is dragged to the bin, gone at 3.5 s; a new window opens at 5.8 s, filled at 8.8 s.
    val lift = if (still) 0f else p(t, 1.6f, 1.8f)
    val gone = !still && t >= 3.1f
    val collapse = if (still) 0f else obEase(p(t, 1.9f, 2.5f))
    val opening = if (still) 0f else obOut(p(t, 5.8f, 6.4f))
    val named = !still && t >= 8.7f
    val sheet = if (still) 0f else obOut(p(t, 6.0f, 6.5f)) * (1f - obOut(p(t, 8.8f, 9.3f)))
    val wins = when (state) { 0 -> emptyList(); 1 -> STARTER; else -> FULL }
    FingerFrame(t, if (still) emptyList() else SE_PRESSES) {
        Page(Modifier.background(bg)) {
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Menu, null, tint = ink, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.width(20.dp))
                    T("Schedule", 22.sp, ink)
                }
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (wins.isEmpty()) {
                        Slot(600, 1380, ink, big = true)
                        Spacer(Modifier.height(4.dp))
                        T("Tap + for your first block. Hold a window to move or remove it.", 13.sp, ink.copy(alpha = 0.5f), modifier = Modifier.padding(start = 52.dp))
                    }
                    var prevEnd = 360
                    wins.forEach { w ->
                        val isMaths = w.key == "maths" && !still
                        // Once dragged away, Maths and the slot before it are gone; the free time runs on from Polity.
                        if (isMaths && collapse >= 1f) return@forEach
                        val from = prevEnd
                        if (w.start - from >= 30) {
                            if (!still && from == 660 && w.key == "history" && t >= 5.8f) {
                                // The slot that was tapped: a short slot, the new window, the rest.
                                Slot(660, NEW.start, ink)
                                NewWindow(NEW, opening, named, ink)
                                Slot(NEW.end, w.start, ink, grow = opening)
                            } else Slot(from, w.start, ink, grow = if (isMaths) 1f - collapse else 1f)
                        }
                        if (isMaths) {
                            // While it is dragged away, its place closes up.
                            Box(Modifier.fillMaxWidth().height(((winH(w) + 8f) * (1f - collapse) - 8f).coerceAtLeast(0f).dp)) {
                                if (lift <= 0f) WinRow(w, ink, Modifier.tgt("maths"))
                            }
                            prevEnd = w.end
                            return@forEach
                        }
                        WinRow(w, ink, Modifier.graphicsLayer { alpha = if (lift > 0f && !gone) 1f - 0.35f * lift else 1f })
                        prevEnd = w.end
                    }
                }
            }
            // The lifted window, following the finger to the bin.
            if (!still && lift > 0f && t < 3.6f) DraggedMaths(t, ink)
            // The bin, while a window is held.
            val bin = if (still) 0f else obBack(p(t, 1.7f, 2.0f)) * (1f - p(t, 3.5f, 3.9f))
            if (bin > 0f) {
                val over = p(t, 2.6f, 2.9f) * (1f - p(t, 3.3f, 3.6f))
                Box(
                    Modifier.align(Alignment.BottomCenter).padding(bottom = 40.dp).size(64.dp).graphicsLayer { val s = bin * (1f + 0.22f * over); scaleX = s; scaleY = s }
                        .clip(CircleShape).background(lerp(dayNight(Color(0xFFDDE4DF), Color(0xFF26302C)), Color(0xFFE0675C), over)).tgt("bin"),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.Delete, null, tint = lerp(ink.copy(alpha = 0.7f), Color.White, over), modifier = Modifier.size(28.dp)) }
            }
            // The new block's sheet.
            if (sheet > 0f) NewSheet(t, sheet, ink)
        }
    }
}

/** A block's window: the sky at its time, its name and span, a dot of its colour. */
@Composable
private fun WinRow(w: Win, ink: Color, modifier: Modifier = Modifier) {
    val (top, bottom) = skyAt(((w.start + w.end) / 2f) % 1440f)
    val dark = lerp(top, bottom, 0.5f).luminance() < 0.4f
    val wink = if (dark) Color.White else Color(0xFF1E2B26)
    Row(modifier.fillMaxWidth().height(winH(w).dp)) {
        Column(Modifier.width(52.dp).padding(top = 6.dp)) { T(schedHm(w.start), 11.sp, ink.copy(alpha = 0.55f)) }
        Row(
            Modifier.weight(1f).fillMaxSize().clip(RoundedCornerShape(18.dp)).background(Brush.verticalGradient(listOf(top, bottom)))
                .border(1.dp, Color.White.copy(alpha = 0.5f), RoundedCornerShape(18.dp)).padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(w.tone))
            Spacer(Modifier.width(10.dp))
            T(w.name, 16.sp, wink, FontWeight.Medium, modifier = Modifier.weight(1f))
            if (w.sleep) { MoonGlyph(14.dp, wink.copy(alpha = 0.8f)); Spacer(Modifier.width(6.dp)) }
            T("${schedHm(w.start)} – ${schedHm(w.end, true)}", 12.sp, wink.copy(alpha = 0.7f))
        }
    }
}

/** Free time: a dashed window with a +, and how long it is. */
@Composable
private fun Slot(from: Int, to: Int, ink: Color, big: Boolean = false, grow: Float = 1f) {
    val h = (if (big) 120f else 40f) * grow
    if (h <= 0.5f) return
    val mins = to - from
    Row(Modifier.fillMaxWidth().height(h.dp).graphicsLayer { alpha = grow }) {
        Spacer(Modifier.width(52.dp))
        Box(Modifier.weight(1f).fillMaxSize().tgt("slot-$from"), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                drawRoundRect(
                    ink.copy(alpha = 0.28f), cornerRadius = CornerRadius(14.dp.toPx()),
                    style = Stroke(1.3.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(7.dp.toPx(), 5.dp.toPx()))),
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Add, null, tint = ink.copy(alpha = 0.5f), modifier = Modifier.size(if (big) 26.dp else 18.dp))
                if (!big) {
                    Spacer(Modifier.width(6.dp))
                    T(if (mins >= 60) "${mins / 60} h${if (mins % 60 != 0) " ${mins % 60}" else ""} free" else "$mins min free", 12.sp, ink.copy(alpha = 0.45f))
                }
            }
        }
    }
}

/** The window that opens in a tapped slot: shutters part to show its sky; its name comes once picked. */
@Composable
private fun NewWindow(w: Win, open: Float, named: Boolean, ink: Color) {
    val h = winH(w) * open
    if (h <= 0.5f) return
    Box(Modifier.fillMaxWidth().height(h.dp)) {
        if (named) WinRow(w, ink)
        else {
            val (top, bottom) = skyAt(((w.start + w.end) / 2f) % 1440f)
            Row(Modifier.fillMaxSize()) {
                Column(Modifier.width(52.dp).padding(top = 6.dp)) { T(schedHm(w.start), 11.sp, ink.copy(alpha = 0.55f * open)) }
                Box(Modifier.weight(1f).fillMaxSize().clip(RoundedCornerShape(18.dp)).background(Brush.verticalGradient(listOf(top, bottom)))) {
                    // The shutters, sliding apart.
                    val shut = dayNight(Color(0xFFDCE5DF), Color(0xFF1E2824))
                    Row(Modifier.fillMaxSize()) {
                        Box(Modifier.fillMaxSize().weight(1f).graphicsLayer { translationX = -size.width * open }.background(shut))
                        Box(Modifier.fillMaxSize().weight(1f).graphicsLayer { translationX = size.width * open }.background(shut))
                    }
                    T("?", 18.sp, Color(0xFF1E2B26).copy(alpha = 0.5f * open), modifier = Modifier.align(Alignment.Center))
                }
            }
        }
    }
}

/** Maths, lifted, on its way to the bin under the finger. */
@Composable
private fun androidx.compose.foundation.layout.BoxScope.DraggedMaths(t: Float, ink: Color) {
    val w = FULL[1]
    // From its place (third row, under Polity) down to the bin.
    val move = obEase(p(t, 1.9f, 2.9f))
    val drop = obEase(p(t, 3.1f, 3.5f))
    val startY = 56f + 40f + 8f + winH(FULL[0]) + 8f + 40f + 8f
    val endY = 860f - 28f - 40f - 32f - winH(w) / 2f
    val y = lerpF(startY, endY, move)
    val x = lerpF(0f, 0f, move)
    Box(
        Modifier.align(Alignment.TopStart).padding(horizontal = 16.dp).offset(x = x.dp, y = y.dp)
            .graphicsLayer { val s = (1.04f) * (1f - 0.85f * drop); scaleX = s; scaleY = s; alpha = 1f - drop; rotationZ = -2f * move }
            .shadow((10 * (1f - drop)).dp, RoundedCornerShape(18.dp)),
    ) { WinRow(w, ink) }
}

/** The new block's sheet: what, and how long. */
@Composable
private fun androidx.compose.foundation.layout.BoxScope.NewSheet(t: Float, k: Float, ink: Color) {
    val card = dayNight(Color.White, Color(0xFF141C19))
    val chip = dayNight(Color(0xFFEFF3F0), Color(0xFF1F2A26))
    val green = Color(0xFF2BA379)
    Column(
        Modifier.align(Alignment.BottomCenter).fillMaxWidth().graphicsLayer { translationY = (1f - k) * 340.dp.toPx() }
            .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(card).padding(22.dp),
    ) {
        T("New block · 12:30 pm", 18.sp, ink, FontWeight.Medium)
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Maths", "Physics", "Chemistry", "+").forEach { s ->
                val on = s == "Physics" && t >= 7.1f
                Box(Modifier.clip(RoundedCornerShape(20.dp)).background(if (on) green else chip).let { if (s == "Physics") it.tgt("chip-physics") else it }.padding(horizontal = 15.dp, vertical = 10.dp)) {
                    T(s, 15.sp, if (on) Color.White else ink)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(30 to "30 min", 60 to "1 h", 90 to "1 h 30").forEach { (n, s) ->
                val on = (n == 60 && t >= 7.9f) || (n == 30 && t < 7.9f)
                Box(Modifier.clip(RoundedCornerShape(20.dp)).background(if (on) green.copy(alpha = 0.16f) else chip).let { if (n == 60) it.tgt("len-60") else it }.padding(horizontal = 15.dp, vertical = 10.dp)) {
                    T(s, 15.sp, if (on) green else ink)
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        Box(Modifier.fillMaxWidth().height(50.dp).clip(RoundedCornerShape(25.dp)).background(green).tgt("add"), contentAlignment = Alignment.Center) {
            T("Add", 16.sp, Color.White, FontWeight.Medium)
        }
        Spacer(Modifier.height(18.dp))
    }
}
