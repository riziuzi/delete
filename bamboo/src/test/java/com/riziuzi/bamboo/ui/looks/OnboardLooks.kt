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
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.riziuzi.bamboo.ui.Bamboo
import com.riziuzi.bamboo.ui.dayNight
import com.riziuzi.bamboo.ui.home.MoonGlyph
import com.riziuzi.bamboo.ui.home.PushupGlyph
import com.riziuzi.bamboo.ui.lanterns.skyAt
import com.riziuzi.bamboo.ui.plants.GrowingPlant
import com.riziuzi.bamboo.ui.plants.PlantSpecies
import kotlin.math.cos
import kotlin.math.sin

/*
 * Round 16 (your note: "we need to work on intro and onboarding in depth"). The first time Bamboo opens: five steps,
 * the same five in every option so they can be compared: what Bamboo is; your day (wake and bed, which makes the
 * starter plan); your first block; your mornings (push-ups 0 to 100, the photo); and what Bamboo needs from the phone
 * to work with the app closed (notes, alarms, over other apps, camera, no battery limits, locked in the recent apps).
 * Five options from apps that onboard well, five from paintings.
 */

internal const val OB_STEPS = 5

private val ObTitle = listOf("Bamboo", "Your day", "Your first block", "Mornings", "Let Bamboo work")
private val ObLine = listOf(
    "Study in blocks. Your bamboo grows with every one.",
    "When do you wake, and when do you sleep?",
    "What do you study first?",
    "How many push-ups turn the alarm off?",
    "So the alarm rings and blocks run, even with Bamboo closed.",
)

private class Perm(val icon: ImageVector, val name: String, val done: Boolean)

private val Perms = listOf(
    Perm(Icons.Rounded.Notifications, "Notes", true),
    Perm(Icons.Rounded.Alarm, "Alarms on time", true),
    Perm(Icons.Rounded.Layers, "Over other apps", false),
    Perm(Icons.Rounded.PhotoCamera, "Camera for push-ups", false),
    Perm(Icons.Rounded.BatteryChargingFull, "Battery · no limits", false),
    Perm(Icons.Rounded.Lock, "Locked in recent apps", false),
)

// ------------------------------------------------------------------ the five steps' insides, coloured by each look

@Composable
private fun WelcomeTrio(ink: Color, accent: Color) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.Bottom) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Canvas(Modifier.size(46.dp)) { lanternGlyph(center, size.minDimension * 0.42f, accent) }
            T("blocks", 12.sp, ink.copy(alpha = 0.7f))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(56.dp)) { GrowingPlant(PlantSpecies.of(PlantSpecies.JADE_BAMBOO), 80f, Modifier.fillMaxSize(), settled = true, idleMotion = false, touch = false) }
            T("grows", 12.sp, ink.copy(alpha = 0.7f))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            PushupGlyph(52.dp, ink.copy(alpha = 0.85f))
            T("wake", 12.sp, ink.copy(alpha = 0.7f))
        }
    }
}

private fun DrawScope.lanternGlyph(c: Offset, r: Float, color: Color) {
    drawLine(color.copy(alpha = 0.6f), Offset(c.x, c.y - r * 1.3f), Offset(c.x, c.y - r), 1.5.dp.toPx())
    drawOval(color, Offset(c.x - r * 0.75f, c.y - r), Size(r * 1.5f, r * 2f))
    drawLine(Color.White.copy(alpha = 0.35f), Offset(c.x - r * 0.7f, c.y), Offset(c.x + r * 0.7f, c.y), 1.dp.toPx())
}

@Composable
private fun DayTimes(ink: Color, accent: Color, card: Color) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        TimeRow("wake", "6:30", true, ink, accent, card)
        TimeRow("sleep", "10:30", false, ink, accent, card)
        T("8 h of sleep · a plan is made from this", 12.sp, ink.copy(alpha = 0.55f), modifier = Modifier.align(Alignment.CenterHorizontally))
    }
}

@Composable
private fun TimeRow(what: String, time: String, sun: Boolean, ink: Color, accent: Color, card: Color) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(card).padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        if (sun) Canvas(Modifier.size(22.dp)) { sunUp(Offset(center.x, center.y + 4.dp.toPx()), 6.dp.toPx(), accent, 1.8.dp.toPx()) }
        else MoonGlyph(20.dp, accent)
        Spacer(Modifier.width(12.dp))
        T(what, 15.sp, ink.copy(alpha = 0.7f), modifier = Modifier.weight(1f))
        T("‹", 20.sp, ink.copy(alpha = 0.35f))
        T(time, 26.sp, ink, FontWeight.Light, digits = true, modifier = Modifier.padding(horizontal = 12.dp))
        T("›", 20.sp, ink.copy(alpha = 0.35f))
    }
}

@Composable
private fun SubjectChips(ink: Color, accent: Color, card: Color) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        listOf(listOf("Maths", "Physics", "Chemistry"), listOf("English", "History", "+")).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { s ->
                    val on = s == "Maths"
                    T(s, 15.sp, if (on) Color.White else ink, modifier = Modifier.clip(RoundedCornerShape(20.dp)).background(if (on) accent else card).padding(horizontal = 16.dp, vertical = 9.dp))
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            T("at", 14.sp, ink.copy(alpha = 0.6f)); T("9:00", 18.sp, ink, digits = true)
            T("for", 14.sp, ink.copy(alpha = 0.6f)); T("50 min", 18.sp, ink)
        }
    }
}

@Composable
private fun PushupCount(ink: Color, accent: Color, card: Color) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PushupGlyph(70.dp, ink.copy(alpha = 0.85f))
            Spacer(Modifier.width(14.dp))
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                T("11", 16.sp, ink.copy(alpha = 0.25f), digits = true)
                T("10", 54.sp, ink, FontWeight.Light, digits = true)
                T("9", 16.sp, ink.copy(alpha = 0.25f), digits = true)
            }
        }
        T("drag up or down · 0 means only a tap", 12.sp, ink.copy(alpha = 0.5f))
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(card).padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.PhotoCamera, null, tint = accent, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(12.dp))
            T("a morning photo", 15.sp, ink, modifier = Modifier.weight(1f))
            Switch(false, {}, colors = SwitchDefaults.colors(checkedTrackColor = accent))
        }
    }
}

@Composable
private fun PermList(ink: Color, accent: Color, card: Color, gap: Dp = 6.dp) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(card).padding(horizontal = 14.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(gap)) {
        Perms.forEach { p ->
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(p.icon, null, tint = accent, modifier = Modifier.size(19.dp))
                Spacer(Modifier.width(12.dp))
                T(p.name, 14.5.sp, ink, modifier = Modifier.weight(1f))
                if (p.done) T("✓", 17.sp, accent)
                else T(if (p.icon == Icons.Rounded.Lock) "how" else "allow", 13.sp, Color.White, FontWeight.Medium, modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(accent).padding(horizontal = 12.dp, vertical = 4.dp))
            }
        }
    }
}

@Composable
private fun StepBody(step: Int, ink: Color, accent: Color, card: Color) {
    when (step) {
        0 -> WelcomeTrio(ink, accent)
        1 -> DayTimes(ink, accent, card)
        2 -> SubjectChips(ink, accent, card)
        3 -> PushupCount(ink, accent, card)
        else -> PermList(ink, accent, card)
    }
}

// ------------------------------------------------------------------ the five from apps

/** 1 · Headspace and Calm: a soft picture on top, one line, one button, the dots. */
@Composable
internal fun ObCards(step: Int) {
    val bg = Bamboo.Paper
    val ink = Bamboo.Ink
    val blob = listOf(Color(0xFF9FD8B9), Color(0xFFF6C27A), Color(0xFF9DBCE8), Color(0xFFF2A98F), Color(0xFFB9A7E0))[step]
    Page(Modifier.background(bg)) {
        Column(Modifier.fillMaxSize().padding(horizontal = 26.dp)) {
            Box(Modifier.fillMaxWidth().height(330.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(260.dp)) {
                    val p = Path().apply {
                        val n = 9
                        for (k in 0..n) {
                            val a = k * 2 * Math.PI / n
                            val r = size.minDimension / 2f * (0.82f + 0.1f * sin(k * 2.3f))
                            val pt = center + Offset(cos(a).toFloat(), sin(a).toFloat()) * r
                            if (k == 0) moveTo(pt.x, pt.y) else lineTo(pt.x, pt.y)
                        }
                        close()
                    }
                    drawPath(p, blob.copy(alpha = if (night) 0.35f else 0.55f))
                }
                when (step) {
                    0 -> Box(Modifier.size(170.dp)) { GrowingPlant(PlantSpecies.of(PlantSpecies.JADE_BAMBOO), 90f, Modifier.fillMaxSize(), settled = true, idleMotion = false, touch = false) }
                    1 -> Canvas(Modifier.size(180.dp)) {
                        drawArc(ink.copy(alpha = 0.3f), 180f, 180f, false, Offset(10f, size.height * 0.3f), Size(size.width - 20f, size.height), style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
                        drawCircle(Color(0xFFF2B84B), 16.dp.toPx(), Offset(size.width * 0.22f, size.height * 0.5f))
                        moon(Offset(size.width * 0.8f, size.height * 0.48f), 13.dp.toPx(), Color(0xFFF3EFD8), blob)
                    }
                    2 -> Canvas(Modifier.size(150.dp)) { lanternGlyph(center, size.minDimension * 0.36f, Color(0xFFE5604A)) }
                    3 -> PushupGlyph(150.dp, ink.copy(alpha = 0.85f))
                    else -> Canvas(Modifier.size(130.dp)) {
                        val p = Path().apply { moveTo(center.x, 8f); lineTo(size.width - 14f, size.height * 0.25f); quadraticTo(size.width - 14f, size.height * 0.8f, center.x, size.height - 6f); quadraticTo(14f, size.height * 0.8f, 14f, size.height * 0.25f); close() }
                        drawPath(p, Color.White)
                        drawPath(p, ink.copy(alpha = 0.5f), style = Stroke(3.dp.toPx()))
                        drawLine(Bamboo.Emerald, Offset(center.x - 22.dp.toPx(), center.y), Offset(center.x - 4.dp.toPx(), center.y + 18.dp.toPx()), 6.dp.toPx(), cap = StrokeCap.Round)
                        drawLine(Bamboo.Emerald, Offset(center.x - 4.dp.toPx(), center.y + 18.dp.toPx()), Offset(center.x + 26.dp.toPx(), center.y - 18.dp.toPx()), 6.dp.toPx(), cap = StrokeCap.Round)
                    }
                }
            }
            T(ObTitle[step], 30.sp, ink, FontWeight.Medium)
            Spacer(Modifier.height(6.dp))
            T(ObLine[step], 16.sp, Bamboo.InkSoft, line = 22.sp)
            Spacer(Modifier.height(18.dp))
            if (step in 1..4) StepBody(step, ink, Bamboo.Emerald, Bamboo.Card)
            Spacer(Modifier.weight(1f))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Dots(OB_STEPS, step, Bamboo.Emerald, Bamboo.Track)
                Spacer(Modifier.weight(1f))
                Btn(if (step == 4) "Start" else "Next", Bamboo.Emerald, Color.White)
            }
            Spacer(Modifier.height(30.dp))
        }
    }
}

/** 2 · Duolingo and Finch: a sprout asks one thing at a time; your answers stay above as bubbles. */
@Composable
internal fun ObChat(step: Int) {
    val bg = dayNight(Color(0xFFF4F8F1), Color(0xFF0E1513))
    val ink = Bamboo.Ink
    val me = Bamboo.Emerald
    val asked = listOf(
        "Hi, I'm your bamboo. I grow while you study.",
        "When do you wake up?",
        "What will you study first?",
        "In the morning I ring until you do push-ups. How many?",
        "Last thing: let me ring even when I'm closed.",
    )
    val answers = listOf("Hi!", "6:30, sleep at 10:30", "Maths, 9:00, 50 min", "10", "")
    Page(Modifier.background(bg)) {
        Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
            Spacer(Modifier.height(16.dp))
            Box(Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)).background(Bamboo.Track)) {
                Box(Modifier.fillMaxWidth((step + 1) / OB_STEPS.toFloat()).fillMaxHeight().background(me))
            }
            Spacer(Modifier.height(18.dp))
            for (k in maxOf(0, step - 1)..step) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Box(Modifier.size(42.dp).clip(CircleShape).background(dayNight(Color(0xFFDCEFD8), Color(0xFF1C2E28)))) {
                        GrowingPlant(PlantSpecies.of(PlantSpecies.JADE_BAMBOO), 30f + k * 12f, Modifier.fillMaxSize().padding(4.dp), settled = true, idleMotion = false, touch = false)
                    }
                    Spacer(Modifier.width(8.dp))
                    T(asked[k], 16.sp, ink, line = 22.sp, modifier = Modifier.clip(RoundedCornerShape(18.dp, 18.dp, 18.dp, 4.dp)).background(Bamboo.Card).padding(horizontal = 14.dp, vertical = 10.dp))
                }
                Spacer(Modifier.height(10.dp))
                if (k < step && answers[k].isNotEmpty()) {
                    T(answers[k], 16.sp, Color.White, modifier = Modifier.align(Alignment.End).clip(RoundedCornerShape(18.dp, 18.dp, 4.dp, 18.dp)).background(me).padding(horizontal = 14.dp, vertical = 10.dp))
                    Spacer(Modifier.height(14.dp))
                }
            }
            Spacer(Modifier.weight(1f))
            if (step == 0) Btn("Hi!", me, Color.White, Modifier.fillMaxWidth())
            else StepBody(step, ink, me, Bamboo.Card)
            Spacer(Modifier.height(28.dp))
        }
    }
}

/** 3 · Structured: your day draws itself on a line as you answer; the question sits beside it. */
@Composable
internal fun ObTimeline(step: Int) {
    val ink = Bamboo.Ink
    val items = listOf(
        Triple("6:30", "wake", Color(0xFFF2B84B)),
        Triple("9:00", "Maths · 50 min", Color(0xFF5B8FB9)),
        Triple("10:30", "sleep", Color(0xFF6C6FC9)),
    )
    val shown = when (step) { 0 -> 0; 1 -> 2; 2 -> 3; else -> 3 }
    Page(Modifier.background(Bamboo.Paper)) {
        Row(Modifier.fillMaxSize().padding(start = 16.dp, end = 18.dp, top = 20.dp)) {
            Column(Modifier.width(92.dp).fillMaxHeight()) {
                T("today", 12.sp, Bamboo.InkSoft)
                Spacer(Modifier.height(10.dp))
                Box(Modifier.fillMaxHeight(0.8f).fillMaxWidth()) {
                    Box(Modifier.padding(start = 9.dp).width(2.dp).fillMaxHeight().background(Bamboo.Track))
                    val order = listOf(0, 2, 1)
                    val tops = listOf(0.dp, 120.dp, 360.dp)
                    items.forEachIndexed { k, (t, name, c) ->
                        val visible = order.indexOf(k) < shown
                        if (visible) Column(Modifier.offset(y = tops[k])) {
                            Box(Modifier.size(20.dp).clip(CircleShape).background(c))
                            T(t, 13.sp, ink, FontWeight.Medium, digits = true)
                            T(name, 11.sp, Bamboo.InkSoft)
                        } else Box(Modifier.offset(x = 4.dp, y = tops[k]).size(12.dp).clip(CircleShape).border(1.5.dp, Bamboo.Track, CircleShape))
                    }
                }
            }
            Column(Modifier.weight(1f).padding(top = 40.dp)) {
                T("step ${step + 1} of $OB_STEPS", 12.sp, Bamboo.Emerald, FontWeight.Medium)
                T(ObTitle[step], 28.sp, ink, FontWeight.Medium)
                Spacer(Modifier.height(4.dp))
                T(ObLine[step], 15.sp, Bamboo.InkSoft, line = 21.sp)
                Spacer(Modifier.height(24.dp))
                StepBody(step, ink, Bamboo.Emerald, Bamboo.Card)
                Spacer(Modifier.weight(1f))
                Btn(if (step == 4) "Start my day" else "Next", Bamboo.Emerald, Color.White, Modifier.fillMaxWidth())
                Spacer(Modifier.height(30.dp))
            }
        }
    }
}

/** 4 · Fabulous: a deck; each step is the card on top, the next ones peeking behind it. */
@Composable
internal fun ObDeck(step: Int) {
    val bg = dayNight(Color(0xFF2F6F60), Color(0xFF0B1F1B))
    val tints = listOf(Color(0xFFFFF4E0), Color(0xFFE7F1FF), Color(0xFFFFEAE4), Color(0xFFEFFAE8), Color(0xFFF1ECFF))
    Page(Modifier.background(bg)) {
        T("${step + 1} / $OB_STEPS", 13.sp, Color.White.copy(alpha = 0.7f), modifier = Modifier.align(Alignment.TopCenter).padding(top = 14.dp))
        for (k in 2 downTo 1) {
            if (step + k < OB_STEPS) Box(
                Modifier.align(Alignment.Center).offset(y = (-k * 14).dp).padding(horizontal = (22 + k * 12).dp).fillMaxWidth().height(560.dp)
                    .rotate(if (k == 1) 3f else -4f).clip(RoundedCornerShape(30.dp)).background(tints[(step + k) % 5].copy(alpha = 0.55f)),
            )
        }
        val cardInk = Color(0xFF1C2622)
        Column(
            Modifier.align(Alignment.Center).padding(horizontal = 22.dp).fillMaxWidth().height(580.dp).clip(RoundedCornerShape(30.dp))
                .background(if (night) lerp(tints[step], Color(0xFF1A2420), 0.86f) else tints[step]).padding(24.dp),
        ) {
            val ink = if (night) Color(0xFFE6EFEA) else cardInk
            T(ObTitle[step], 30.sp, ink, FontWeight.Medium)
            T(ObLine[step], 15.sp, ink.copy(alpha = 0.6f), line = 21.sp)
            Spacer(Modifier.height(26.dp))
            StepBody(step, ink, Color(0xFF2BA379), if (night) Color.White.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.75f))
            Spacer(Modifier.weight(1f))
            Row(verticalAlignment = Alignment.CenterVertically) {
                T("swipe for next", 13.sp, ink.copy(alpha = 0.45f))
                Spacer(Modifier.weight(1f))
                Box(Modifier.size(54.dp).clip(CircleShape).background(Color(0xFF2BA379)), contentAlignment = Alignment.Center) { T("→", 22.sp, Color.White) }
            }
        }
    }
}

/** 5 · Things and Notion: you land on the home at once; a sheet ticks off the set-up, the step open in it. */
@Composable
internal fun ObChecklist(step: Int) {
    val minute = if (night) 1290f else 600f
    val (top, bottom) = skyAt(minute)
    Page(Modifier.background(Brush.verticalGradient(listOf(top, bottom)))) {
        Canvas(Modifier.fillMaxWidth().height(360.dp)) {
            val p = Path().apply { moveTo(-20f, size.height * 0.32f); quadraticTo(size.width / 2f, size.height * 0.08f, size.width + 20f, size.height * 0.36f) }
            drawPath(p, Color(0xFF4B3A2A).copy(alpha = 0.7f), style = Stroke(4.dp.toPx(), cap = StrokeCap.Round))
            listOf(0.22f, 0.5f, 0.78f).forEachIndexed { k, f ->
                val x = size.width * f
                val y = size.height * (0.26f - 0.08f * sin(f * Math.PI.toFloat())) + 40.dp.toPx()
                drawLine(Color(0xFF4B3A2A).copy(alpha = 0.6f), Offset(x, y - 34.dp.toPx()), Offset(x, y - 18.dp.toPx()), 1.dp.toPx())
                lanternGlyph(Offset(x, y), 16.dp.toPx(), listOf(Color(0xFFF2B84B), Color(0xFF5B8FB9), Color(0xFF6C6FC9))[k].copy(alpha = if (k == 1 && step < 2) 0.25f else 0.9f))
            }
        }
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(560.dp).clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(Bamboo.Paper).padding(horizontal = 18.dp, vertical = 14.dp),
        ) {
            Box(Modifier.align(Alignment.CenterHorizontally).size(36.dp, 4.dp).clip(RoundedCornerShape(2.dp)).background(Bamboo.InkSoft.copy(alpha = 0.3f)))
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                T("Set up Bamboo", 20.sp, Bamboo.Ink, FontWeight.Medium, modifier = Modifier.weight(1f))
                T("$step of $OB_STEPS", 13.sp, Bamboo.Emerald, FontWeight.Medium)
            }
            Spacer(Modifier.height(10.dp))
            ObTitle.forEachIndexed { k, t ->
                val done = k < step
                val open = k == step
                Column(Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(16.dp)).background(if (open) Bamboo.Card else Color.Transparent).padding(horizontal = 12.dp, vertical = 9.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(22.dp).clip(CircleShape).background(if (done) Bamboo.Emerald else Color.Transparent).border(1.5.dp, if (done) Bamboo.Emerald else Bamboo.Track, CircleShape), contentAlignment = Alignment.Center) {
                            if (done) T("✓", 12.sp, Color.White)
                        }
                        Spacer(Modifier.width(12.dp))
                        T(if (k == 0) "What Bamboo is" else t, 15.sp, if (done) Bamboo.InkSoft else Bamboo.Ink, if (open) FontWeight.Medium else FontWeight.Normal)
                    }
                    if (open) {
                        Spacer(Modifier.height(10.dp))
                        T(ObLine[k], 13.sp, Bamboo.InkSoft)
                        Spacer(Modifier.height(10.dp))
                        StepBody(k, Bamboo.Ink, Bamboo.Emerald, Bamboo.Paper)
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------------ the five from paintings

/** 6 · Hokusai, Thirty-six Views of Mount Fuji (1830–32): one mountain, a new view each step; the title in a cartouche. */
@Composable
internal fun ObHokusai(step: Int) {
    val prussian = Color(0xFF1F3A5F)
    val paper = dayNight(Color(0xFFEFE6D2), Color(0xFF1B2433))
    val sky = listOf(
        listOf(Color(0xFFE8DCC0), Color(0xFFD9C9A5)),
        listOf(Color(0xFF7FA6C9), Color(0xFFF0C9A0)),
        listOf(Color(0xFFDCE6E0), Color(0xFFB8CFC4)),
        listOf(Color(0xFFE7D9B8), Color(0xFFCDB98F)),
        listOf(Color(0xFF26324A), Color(0xFF3E4C66)),
    )[step].map { if (night) lerp(it, Color(0xFF0B1220), 0.7f) else it }
    Page(Modifier.background(paper)) {
        Canvas(Modifier.fillMaxWidth().height(if (step == 4) 400.dp else 470.dp).padding(14.dp)) {
            drawRect(Brush.verticalGradient(sky), Offset.Zero, size)
            val base = size.height * 0.78f
            val fujiW = size.width * (if (step == 0) 0.32f else 0.62f)
            val fx = size.width * (if (step == 0) 0.62f else 0.5f)
            val peak = base - fujiW * 0.42f
            val fuji = Path().apply { moveTo(fx - fujiW / 2f, base); lineTo(fx - fujiW * 0.07f, peak); lineTo(fx + fujiW * 0.07f, peak); lineTo(fx + fujiW / 2f, base); close() }
            drawPath(fuji, if (step == 1) Color(0xFFB8442E) else prussian.copy(alpha = 0.9f))
            val cap = Path().apply { moveTo(fx - fujiW * 0.2f, peak + fujiW * 0.12f); lineTo(fx - fujiW * 0.07f, peak); lineTo(fx + fujiW * 0.07f, peak); lineTo(fx + fujiW * 0.2f, peak + fujiW * 0.12f); lineTo(fx + fujiW * 0.1f, peak + fujiW * 0.09f); lineTo(fx, peak + fujiW * 0.13f); lineTo(fx - fujiW * 0.1f, peak + fujiW * 0.09f); close() }
            drawPath(cap, Color(0xFFF7F4EA))
            when (step) {
                0 -> { // The Great Wave: a claw of water over everything.
                    val w = Path().apply {
                        moveTo(0f, size.height); lineTo(0f, base - 10f)
                        cubicTo(size.width * 0.1f, base - 160.dp.toPx(), size.width * 0.45f, base - 250.dp.toPx(), size.width * 0.5f, base - 120.dp.toPx())
                        cubicTo(size.width * 0.42f, base - 170.dp.toPx(), size.width * 0.3f, base - 100.dp.toPx(), size.width * 0.38f, base)
                        lineTo(size.width, base + 20f); lineTo(size.width, size.height); close()
                    }
                    drawPath(w, prussian)
                    val st = Seed(2)
                    repeat(30) { drawCircle(Color(0xFFF7F4EA), (2 + st.f() * 4).dp.toPx(), Offset(size.width * (0.2f + st.f() * 0.32f), base - (80 + st.f() * 170).dp.toPx())) }
                }
                1 -> drawRect(Color(0xFF2E4A3A), Offset(0f, base), Size(size.width, size.height - base))
                2 -> { // Through a bamboo grove.
                    drawRect(Color(0xFF6C8A5A), Offset(0f, base), Size(size.width, size.height - base))
                    for (k in 0..6) culm(size.width * (0.04f + k * 0.16f), 0f, size.height, 7.dp.toPx(), Color(0xFF2F4A2A).copy(alpha = 0.9f), lean = (k - 3) * 3.dp.toPx(), leaves = 3)
                }
                3 -> { // A climber on the path, the mountain ahead.
                    val path = Path().apply { moveTo(0f, size.height); quadraticTo(size.width * 0.3f, base, size.width * 0.9f, base - 10f); lineTo(size.width, size.height); close() }
                    drawPath(path, Color(0xFF8A6A42))
                    pushupMan(Offset(size.width * 0.32f, base + 30.dp.toPx()), 40.dp.toPx(), Color(0xFF1B1B1B))
                }
                else -> { // Night sea, boats with lanterns: each thing Bamboo needs is a boat lit.
                    drawRect(prussian, Offset(0f, base), Size(size.width, size.height - base))
                    for (k in 0 until 6) {
                        val x = size.width * (0.1f + k * 0.15f)
                        val y = base + (12 + (k % 2) * 22).dp.toPx()
                        drawArc(Color(0xFF0B1220), 0f, 180f, true, Offset(x - 16.dp.toPx(), y - 6.dp.toPx()), Size(32.dp.toPx(), 14.dp.toPx()))
                        if (k < 2) drawCircle(Color(0xFFF2B84B), 4.dp.toPx(), Offset(x, y - 10.dp.toPx()))
                        else drawCircle(Color(0xFFF2B84B).copy(alpha = 0.2f), 3.dp.toPx(), Offset(x, y - 10.dp.toPx()))
                    }
                }
            }
        }
        // The cartouche, top right, as on the prints.
        Column(Modifier.align(Alignment.TopEnd).padding(top = 28.dp, end = 30.dp).width(110.dp).background(Color(0xFFF3E9C9)).border(1.dp, Color(0xFF3B2E1E), RoundedCornerShape(0.dp)).padding(8.dp)) {
            T("view ${step + 1}", 10.sp, Color(0xFF8A3A2A), serif = true)
            T(ObTitle[step], 15.sp, Color(0xFF1B1B1B), FontWeight.Medium, serif = true)
        }
        Column(Modifier.align(Alignment.BottomCenter).padding(horizontal = 22.dp, vertical = 26.dp).fillMaxWidth()) {
            val ink = dayNight(Color(0xFF1B1B1B), Color(0xFFEFE6D2))
            T(ObLine[step], 15.sp, ink, serif = true, line = 21.sp)
            Spacer(Modifier.height(12.dp))
            if (step in 1..4) StepBody(step, ink, Color(0xFFB8442E), dayNight(Color(0xFFF7F0DE), Color(0xFF263044)))
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                repeat(OB_STEPS) { k -> Canvas(Modifier.size(18.dp)) { drawPath(Path().apply { moveTo(center.x, 3f); lineTo(size.width - 2f, size.height - 3f); lineTo(2f, size.height - 3f); close() }, if (k <= step) prussian else prussian.copy(alpha = 0.2f)) }; Spacer(Modifier.width(4.dp)) }
                Spacer(Modifier.weight(1f))
                Btn(if (step == 4) "Begin" else "Next view", Color(0xFFB8442E), Color.White)
            }
        }
    }
}

private fun DrawScope.pushupMan(at: Offset, s: Float, color: Color) {
    val w = s * 0.12f
    drawCircle(color, s * 0.14f, at + Offset(-s * 0.9f, -s * 0.42f))
    drawLine(color, at + Offset(-s * 0.75f, -s * 0.35f), at + Offset(s * 0.7f, -s * 0.05f), w, cap = StrokeCap.Round)
    drawLine(color, at + Offset(-s * 0.6f, -s * 0.32f), at + Offset(-s * 0.6f, 0f), w * 0.8f, cap = StrokeCap.Round)
}

/** 7 · Matisse, Jazz (1947): each step a cut-paper panel in one bold colour, the shapes snipped free-hand. */
@Composable
internal fun ObMatisse(step: Int) {
    val panels = listOf(Color(0xFF1F4FA8), Color(0xFFF2B84B), Color(0xFFD9452F), Color(0xFF2BA379), Color(0xFF1B1B1B))
    val shapes = listOf(Color(0xFFF7F1E3), Color(0xFF1F4FA8), Color(0xFFF2B84B), Color(0xFFF7F1E3), Color(0xFFF2B84B))
    val bg = dayNight(Color(0xFFF7F1E3), Color(0xFF16130F))
    Page(Modifier.background(bg)) {
        Box(Modifier.padding(16.dp).fillMaxWidth().height(if (step == 4) 300.dp else 380.dp).clip(RoundedCornerShape(4.dp)).background(panels[step])) {
            Canvas(Modifier.fillMaxSize()) {
                val c = shapes[step]
                when (step) {
                    0 -> { // A seaweed frond, cut out.
                        for (k in 0..5) {
                            val y = size.height * (0.15f + k * 0.13f)
                            drawPath(Path().apply { moveTo(size.width * 0.5f, y); cubicTo(size.width * 0.75f, y - 30f, size.width * 0.85f, y + 30f, size.width * 0.62f, y + 50f); close() }, c)
                            drawPath(Path().apply { moveTo(size.width * 0.5f, y + 20f); cubicTo(size.width * 0.25f, y - 10f, size.width * 0.15f, y + 50f, size.width * 0.38f, y + 70f); close() }, c)
                        }
                        drawRect(c, Offset(size.width * 0.49f, size.height * 0.12f), Size(8.dp.toPx(), size.height * 0.8f))
                    }
                    1 -> { drawCircle(c, size.width * 0.18f, Offset(size.width * 0.3f, size.height * 0.4f)); star(Offset(size.width * 0.72f, size.height * 0.5f), size.width * 0.14f, Color(0xFFF7F1E3)) }
                    2 -> { for (k in 0..4) star(Offset(size.width * (0.15f + k * 0.18f), size.height * (0.3f + (k % 2) * 0.3f)), 22.dp.toPx(), c) }
                    3 -> { // Icarus, falling, with a red heart: the figure for the push-ups.
                        drawOval(c, Offset(size.width * 0.38f, size.height * 0.2f), Size(size.width * 0.24f, size.height * 0.55f))
                        drawCircle(c, size.width * 0.07f, Offset(size.width * 0.5f, size.height * 0.15f))
                        drawCircle(Color(0xFFD9452F), size.width * 0.04f, Offset(size.width * 0.52f, size.height * 0.4f))
                        for (k in 0..5) star(Offset(size.width * (0.1f + (k % 3) * 0.4f), size.height * (0.3f + (k / 3) * 0.4f)), 14.dp.toPx(), Color(0xFFF2B84B))
                    }
                    else -> { for (k in 0 until 6) drawCircle(if (k < 2) c else c.copy(alpha = 0.3f), 18.dp.toPx(), Offset(size.width * (0.2f + (k % 3) * 0.3f), size.height * (0.32f + (k / 3) * 0.36f))) }
                }
            }
            T(ObTitle[step], 32.sp, Color(0xFFF7F1E3), FontWeight.Bold, serif = true, modifier = Modifier.align(Alignment.BottomStart).padding(16.dp))
        }
        Column(Modifier.align(Alignment.BottomCenter).padding(horizontal = 22.dp, vertical = 26.dp).fillMaxWidth()) {
            val ink = dayNight(Color(0xFF1B1B1B), Color(0xFFF7F1E3))
            T(ObLine[step], 16.sp, ink, line = 22.sp)
            Spacer(Modifier.height(12.dp))
            if (step in 1..4) StepBody(step, ink, panels[step].let { if (step == 4) Color(0xFF1F4FA8) else it }, dayNight(Color.White, Color(0xFF24201A)))
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                repeat(OB_STEPS) { k -> Box(Modifier.padding(end = 6.dp).size(14.dp).rotate(k * 17f).background(if (k <= step) panels[k] else ink.copy(alpha = 0.15f))) }
                Spacer(Modifier.weight(1f))
                Btn("→", ink, bg)
            }
        }
    }
}

private fun DrawScope.star(c: Offset, r: Float, color: Color) {
    val p = Path()
    for (k in 0 until 10) {
        val a = -Math.PI / 2 + k * Math.PI / 5
        val rr = if (k % 2 == 0) r else r * 0.45f
        val pt = c + Offset(cos(a).toFloat(), sin(a).toFloat()) * rr * (1f + 0.08f * sin(k * 3.1f))
        if (k == 0) p.moveTo(pt.x, pt.y) else p.lineTo(pt.x, pt.y)
    }
    p.close()
    drawPath(p, color)
}

/** 8 · Zheng Banqiao's bamboo in ink (Qing, 18th century): one painting, a few strokes more each step; a red seal. */
@Composable
internal fun ObInk(step: Int) {
    val paper = dayNight(Color(0xFFF2EBDC), Color(0xFF15130F))
    val ink = dayNight(Color(0xFF1A1714), Color(0xFFE9E1CF))
    Page(Modifier.background(paper)) {
        Canvas(Modifier.fillMaxWidth().height(if (step == 4) 400.dp else 470.dp)) {
            val stalks = listOf(0.3f to 10f, 0.55f to -6f, 0.72f to 14f, 0.42f to -12f, 0.85f to 4f)
            for (k in 0..step) {
                val (f, lean) = stalks[k]
                culm(size.width * f, size.height * (0.06f + k * 0.05f), size.height * 0.98f, (8 - k).dp.toPx(), ink.copy(alpha = 0.92f - k * 0.13f), lean = lean.dp.toPx(), leaves = 3 + k)
            }
            // The seal, red, low on the right.
            drawRoundRect(Color(0xFFB8342A), Offset(size.width * 0.82f, size.height * 0.78f), Size(34.dp.toPx(), 34.dp.toPx()), CornerRadius(3.dp.toPx()))
        }
        T("${step + 1}", 16.sp, Color(0xFFF2EBDC), FontWeight.Bold, serif = true, modifier = Modifier.align(Alignment.TopEnd).padding(top = if (step == 4) 318.dp else 372.dp, end = 50.dp))
        Column(Modifier.align(Alignment.BottomCenter).padding(horizontal = 24.dp, vertical = 26.dp).fillMaxWidth()) {
            T(ObTitle[step], 28.sp, ink, serif = true)
            T(ObLine[step], 15.sp, ink.copy(alpha = 0.65f), serif = true, line = 21.sp)
            Spacer(Modifier.height(14.dp))
            if (step in 1..4) StepBody(step, ink, Color(0xFFB8342A), ink.copy(alpha = 0.06f))
            Spacer(Modifier.height(10.dp))
            T(if (step == 4) "begin" else "one more stroke →", 16.sp, ink, serif = true, modifier = Modifier.align(Alignment.End).border(1.dp, ink.copy(alpha = 0.4f), RoundedCornerShape(2.dp)).padding(horizontal = 18.dp, vertical = 10.dp))
        }
    }
}

/** 9 · Paul Klee, Harmony of the Squares (1923): a grid of soft squares that fills with colour, step by step. */
@Composable
internal fun ObKlee(step: Int) {
    val tones = listOf(Color(0xFFE9B872), Color(0xFFD9785A), Color(0xFF8FA87A), Color(0xFF6D8CB0), Color(0xFFB57FA0), Color(0xFFE6D3A3), Color(0xFF7A9C9A))
    Page(Modifier.background(dayNight(Color(0xFFEFE7D8), Color(0xFF14120F)))) {
        Canvas(Modifier.fillMaxSize()) {
            val n = 7
            val cell = size.width / n
            val rows = (size.height / cell).toInt() + 1
            val st = Seed(4)
            for (r in 0 until rows) for (c in 0 until n) {
                val filled = st.f() < 0.12f + step * 0.17f
                val tone = tones[(st.f() * tones.size).toInt()]
                val col = if (filled) tone.copy(alpha = if (night) 0.45f else 0.8f) else tone.copy(alpha = 0.10f)
                drawRect(col, Offset(c * cell + 1.5f, r * cell + 1.5f), Size(cell - 3f, cell - 3f))
            }
        }
        Column(Modifier.align(Alignment.Center).padding(horizontal = 22.dp).fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(Bamboo.Paper.copy(alpha = 0.96f)).padding(22.dp)) {
            T(ObTitle[step], 28.sp, Bamboo.Ink, FontWeight.Medium)
            T(ObLine[step], 15.sp, Bamboo.InkSoft, line = 21.sp)
            Spacer(Modifier.height(18.dp))
            if (step in 1..4) StepBody(step, Bamboo.Ink, Color(0xFF6D8CB0), Bamboo.Card) else WelcomeTrio(Bamboo.Ink, Color(0xFFD9785A))
            Spacer(Modifier.height(18.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                T("${step + 1} of $OB_STEPS · the squares fill as you go", 12.sp, Bamboo.InkSoft, modifier = Modifier.weight(1f))
                Btn("Next", Color(0xFF6D8CB0), Color.White)
            }
        }
    }
}

/** 10 · Hiroshige, Fireworks at Ryōgoku (1858): a dark river night; each step lights one more firework over the bridge. */
@Composable
internal fun ObFireworks(step: Int) {
    val skyTop = dayNight(Color(0xFF2E3B5C), Color(0xFF050A16))
    val skyLow = dayNight(Color(0xFF5E4A63), Color(0xFF16233A))
    Page(Modifier.background(Brush.verticalGradient(listOf(skyTop, skyLow)))) {
        Canvas(Modifier.fillMaxWidth().height(if (step == 4) 380.dp else 440.dp)) {
            val by = size.height * 0.86f
            drawRect(dayNight(Color(0xFF2A3A55), Color(0xFF070D18)), Offset(0f, by), Size(size.width, size.height - by))
            val bridge = Path().apply { moveTo(0f, by - 6.dp.toPx()); quadraticTo(size.width / 2f, by - 40.dp.toPx(), size.width, by - 6.dp.toPx()) }
            drawPath(bridge, Color(0xFF0B0F18), style = Stroke(6.dp.toPx()))
            for (k in 0..10) { val x = k * size.width / 10f; drawLine(Color(0xFF0B0F18), Offset(x, by - 8.dp.toPx() - 30.dp.toPx() * sin(Math.PI.toFloat() * k / 10f)), Offset(x, by + 20.dp.toPx()), 3.dp.toPx()) }
            val spots = listOf(Offset(0.5f, 0.28f), Offset(0.25f, 0.4f), Offset(0.75f, 0.36f), Offset(0.38f, 0.18f), Offset(0.66f, 0.15f))
            for (k in 0..step) {
                val c = Offset(size.width * spots[k].x, size.height * spots[k].y)
                val col = listOf(Color(0xFFF2D27A), Color(0xFFF2A07A), Color(0xFFBFE3F2), Color(0xFFF2D27A), Color(0xFFE6B3F2))[k]
                val r = (40 + k * 6).dp.toPx()
                for (a in 0 until 24) {
                    val ang = a * Math.PI * 2 / 24
                    val d = Offset(cos(ang).toFloat(), sin(ang).toFloat())
                    drawLine(col.copy(alpha = 0.8f), c + d * (r * 0.3f), c + d * r, 1.4.dp.toPx(), cap = StrokeCap.Round)
                    drawCircle(col, 1.8.dp.toPx(), c + d * r)
                }
                drawLine(col.copy(alpha = 0.25f), c, Offset(c.x, by - 30.dp.toPx()), 1.dp.toPx())
            }
        }
        Column(Modifier.align(Alignment.BottomCenter).padding(horizontal = 22.dp, vertical = 26.dp).fillMaxWidth()) {
            val ink = Color(0xFFF4EEDD)
            T(ObTitle[step], 28.sp, ink, serif = true)
            T(ObLine[step], 15.sp, ink.copy(alpha = 0.7f), serif = true, line = 21.sp)
            Spacer(Modifier.height(14.dp))
            if (step in 1..4) StepBody(step, ink, Color(0xFFE0954F), Color.White.copy(alpha = 0.08f))
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                T("${step + 1} of $OB_STEPS lit", 12.sp, ink.copy(alpha = 0.6f), modifier = Modifier.weight(1f))
                Btn(if (step == 4) "Light it" else "Next", Color(0xFFE0954F), Color(0xFF1A1208))
            }
        }
    }
}

internal val ONBOARD_LOOKS: List<Pair<String, @Composable (Int) -> Unit>> = listOf(
    "ob1" to { s -> ObCards(s) },
    "ob2" to { s -> ObChat(s) },
    "ob3" to { s -> ObTimeline(s) },
    "ob4" to { s -> ObDeck(s) },
    "ob5" to { s -> ObChecklist(s) },
    "ob6" to { s -> ObHokusai(s) },
    "ob7" to { s -> ObMatisse(s) },
    "ob8" to { s -> ObInk(s) },
    "ob9" to { s -> ObKlee(s) },
    "ob10" to { s -> ObFireworks(s) },
)
