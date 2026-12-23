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
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.HourglassBottom
import androidx.compose.material.icons.rounded.Spa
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.riziuzi.bamboo.ui.Bamboo
import com.riziuzi.bamboo.ui.dayNight
import com.riziuzi.bamboo.ui.lanterns.skyAt
import com.riziuzi.bamboo.ui.plants.GrowingPlant
import com.riziuzi.bamboo.ui.plants.PlantSpecies
import kotlin.math.cos
import kotlin.math.sin

/*
 * Round 16 (your note: "we need to build the app blocking feature"). What you see when you open an app you blocked
 * while a focus block runs (here: Instagram, during Maths, 25 minutes left). Five from apps that do this (Opal,
 * one sec, Forest, Screen Time) and five from paintings. Plus where it is set up: Settings › Day › Blocked apps.
 */

private const val SUBJECT = "Maths"
private val Tone = Color(0xFF5B8FB9)
private val Pink = Color(0xFFC2457A)
private const val LEFT = "25 min"
private const val ENDS = "4:30 pm"
private const val PASSED = 0.5f

/** 1 · Opal: a calm gradient, the app greyed, the block and its time, one way back. */
@Composable
internal fun BlockCalm() {
    val top = dayNight(Color(0xFF3FB888), Color(0xFF1F4A52))
    val bottom = dayNight(Color(0xFF1E6F5C), Color(0xFF0B1E22))
    Page(Modifier.background(Brush.verticalGradient(listOf(top, bottom)))) {
        Column(Modifier.fillMaxSize().padding(horizontal = 30.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(130.dp))
            Box {
                AppIcon("I", Pink, 74.dp, grey = true)
                Box(Modifier.align(Alignment.BottomEnd).offset(8.dp, 8.dp).size(30.dp).clip(CircleShape).background(Color.White), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Spa, null, tint = Color(0xFF2BA379), modifier = Modifier.size(18.dp))
                }
            }
            Spacer(Modifier.height(28.dp))
            T("$SUBJECT is on", 28.sp, Color.White, FontWeight.Medium)
            Spacer(Modifier.height(6.dp))
            T("Instagram opens again at $ENDS", 15.sp, Color.White.copy(alpha = 0.75f))
            Spacer(Modifier.height(36.dp))
            Box(Modifier.size(150.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val r = size.minDimension / 2f - 6.dp.toPx()
                    drawCircle(Color.White.copy(alpha = 0.18f), r, style = Stroke(6.dp.toPx()))
                    drawArc(Color.White, -90f, 360f * PASSED, false, Offset(center.x - r, center.y - r), Size(2 * r, 2 * r), style = Stroke(6.dp.toPx(), cap = StrokeCap.Round))
                }
                T(LEFT, 26.sp, Color.White, FontWeight.Light)
            }
            Spacer(Modifier.weight(1f))
            Btn("Back to $SUBJECT", Color.White, Color(0xFF1E6F5C), Modifier.fillMaxWidth())
            Spacer(Modifier.height(14.dp))
            T("close Instagram", 14.sp, Color.White.copy(alpha = 0.7f))
            Spacer(Modifier.height(40.dp))
        }
    }
}

/** 2 · one sec: first a breath (the circle grows for 6 s); only then the choice, and the easy one is back. */
@Composable
internal fun BlockBreath() {
    val bg = dayNight(Color(0xFFF1F5F0), Color(0xFF0D1412))
    val ink = dayNight(Color(0xFF203029), Color(0xFFE4EFE8))
    Page(Modifier.background(bg)) {
        Column(Modifier.fillMaxSize().padding(horizontal = 30.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(90.dp))
            T("breathe in", 18.sp, ink.copy(alpha = 0.6f))
            Spacer(Modifier.height(30.dp))
            Box(Modifier.size(230.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    for (k in 3 downTo 0) drawCircle(Bamboo.Emerald.copy(alpha = 0.08f + k * 0.04f), size.minDimension / 2f * (0.55f + k * 0.15f))
                    drawCircle(Bamboo.Emerald, size.minDimension / 2f * 0.5f)
                }
                T("4", 44.sp, Color.White, FontWeight.Light)
            }
            Spacer(Modifier.height(34.dp))
            T("Still want Instagram?", 22.sp, ink, FontWeight.Medium)
            T("$SUBJECT has $LEFT to go", 14.sp, ink.copy(alpha = 0.55f))
            Spacer(Modifier.weight(1f))
            Btn("No, back to $SUBJECT", Bamboo.Emerald, Color.White, Modifier.fillMaxWidth())
            Spacer(Modifier.height(12.dp))
            Btn("Yes, 1 minute", ink.copy(alpha = 0.25f), ink.copy(alpha = 0.6f), Modifier.fillMaxWidth(), solid = false)
            Spacer(Modifier.height(36.dp))
        }
    }
}

/** 3 · Forest: the plant this block is growing, half grown, and what leaving would cost it. */
@Composable
internal fun BlockPlant() {
    val top = dayNight(Color(0xFFDDEFD6), Color(0xFF0F1D1A))
    val bottom = dayNight(Color(0xFFB9DEB0), Color(0xFF0A1412))
    val ink = dayNight(Color(0xFF1C3A2C), Color(0xFFDDEFE4))
    Page(Modifier.background(Brush.verticalGradient(listOf(top, bottom)))) {
        Column(Modifier.fillMaxSize().padding(horizontal = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(60.dp))
            T(LEFT, 54.sp, ink, FontWeight.Light)
            T("your bamboo is growing", 15.sp, ink.copy(alpha = 0.65f))
            Spacer(Modifier.height(10.dp))
            Box(Modifier.size(270.dp)) {
                Canvas(Modifier.fillMaxSize()) {
                    drawOval(dayNight(Color(0xFF86C667), Color(0xFF2E4A36)), Offset(size.width * 0.15f, size.height * 0.82f), Size(size.width * 0.7f, size.height * 0.14f))
                }
                Box(Modifier.fillMaxSize().padding(horizontal = 50.dp, vertical = 20.dp)) {
                    GrowingPlant(PlantSpecies.of(PlantSpecies.JADE_BAMBOO), 50f, Modifier.fillMaxSize(), settled = true, idleMotion = false, touch = false)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppIcon("I", Pink, 26.dp, grey = true)
                Spacer(Modifier.width(10.dp))
                T("open it now and it stops growing", 14.sp, ink.copy(alpha = 0.7f))
            }
            Spacer(Modifier.weight(1f))
            Btn("Keep growing", Color(0xFF2BA379), Color.White, Modifier.fillMaxWidth())
            Spacer(Modifier.height(40.dp))
        }
    }
}

/** 4 · The home's lantern: this block's lantern lit on the branch, burning down to its end. */
@Composable
internal fun BlockLantern() {
    val (skyTop, skyBottom) = skyAt(if (com.riziuzi.bamboo.ui.AppLook.night) 1290f else 965f)
    val ink = if (com.riziuzi.bamboo.ui.AppLook.night) Color(0xFFF3EFD8) else Color(0xFF2A2018)
    Page(Modifier.background(Brush.verticalGradient(listOf(skyTop, skyBottom)))) {
        Canvas(Modifier.fillMaxSize()) {
            val y0 = size.height * 0.16f
            val p = Path().apply { moveTo(-20f, y0 + 40.dp.toPx()); quadraticTo(size.width * 0.5f, y0 - 30.dp.toPx(), size.width + 20f, y0 + 50.dp.toPx()) }
            drawPath(p, Color(0xFF4B3A2A), style = Stroke(5.dp.toPx(), cap = StrokeCap.Round))
            val c = Offset(size.width / 2f, size.height * 0.4f)
            drawLine(Color(0xFF4B3A2A), Offset(c.x, y0 + 4.dp.toPx()), Offset(c.x, c.y - 70.dp.toPx()), 1.5.dp.toPx())
            drawCircle(Brush.radialGradient(listOf(Color(0xFFFFC56B).copy(alpha = 0.55f), Color.Transparent), c, 170.dp.toPx()), 170.dp.toPx(), c)
            drawOval(Brush.verticalGradient(listOf(Color(0xFFFF9E5A), Color(0xFFE5604A)), c.y - 70.dp.toPx(), c.y + 70.dp.toPx()), Offset(c.x - 56.dp.toPx(), c.y - 70.dp.toPx()), Size(112.dp.toPx(), 140.dp.toPx()))
            // How much of the block is left: the lit part of the lantern, from the bottom.
            drawRect(Color(0xFFFFE2A8).copy(alpha = 0.35f), Offset(c.x - 56.dp.toPx(), c.y - 70.dp.toPx()), Size(112.dp.toPx(), 140.dp.toPx() * PASSED))
            for (k in -2..2) drawLine(Color(0xFF8A3A2A).copy(alpha = 0.35f), Offset(c.x - 56.dp.toPx(), c.y + k * 24.dp.toPx()), Offset(c.x + 56.dp.toPx(), c.y + k * 24.dp.toPx()), 1.dp.toPx())
            drawRoundRect(Color(0xFF3A2A1E), Offset(c.x - 22.dp.toPx(), c.y - 78.dp.toPx()), Size(44.dp.toPx(), 10.dp.toPx()), CornerRadius(3.dp.toPx()))
            drawRoundRect(Color(0xFF3A2A1E), Offset(c.x - 22.dp.toPx(), c.y + 68.dp.toPx()), Size(44.dp.toPx(), 10.dp.toPx()), CornerRadius(3.dp.toPx()))
        }
        Column(Modifier.align(Alignment.BottomCenter).padding(horizontal = 28.dp, vertical = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            T(SUBJECT, 30.sp, ink, FontWeight.Medium)
            T("burns $LEFT more · Instagram after", 15.sp, ink.copy(alpha = 0.7f))
            Spacer(Modifier.height(30.dp))
            Btn("Back to the lantern", ink, if (com.riziuzi.bamboo.ui.AppLook.night) Color(0xFF1A1512) else Color.White, Modifier.fillMaxWidth())
        }
    }
}

/** 5 · Screen Time: a plain sheet, the app with an hourglass, until when; a minute can be bought with coins. */
@Composable
internal fun BlockLocked() {
    val bg = dayNight(Color(0xFFEEF1EE), Color(0xFF000000))
    val card = dayNight(Color.White, Color(0xFF16191B))
    val ink = dayNight(Color(0xFF1B2420), Color(0xFFE6ECE8))
    Page(Modifier.background(bg)) {
        Column(Modifier.align(Alignment.Center).padding(horizontal = 24.dp).fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(card).padding(26.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box {
                AppIcon("I", Pink, 64.dp)
                Box(Modifier.align(Alignment.BottomEnd).offset(10.dp, 10.dp).size(30.dp).clip(CircleShape).background(ink), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.HourglassBottom, null, tint = card, modifier = Modifier.size(18.dp))
                }
            }
            Spacer(Modifier.height(20.dp))
            T("Instagram is paused", 22.sp, ink, FontWeight.Medium)
            T("until $ENDS · $SUBJECT", 15.sp, ink.copy(alpha = 0.55f))
            Spacer(Modifier.height(28.dp))
            Btn("OK", Bamboo.Emerald, Color.White, Modifier.fillMaxWidth())
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                T("1 minute for", 14.sp, ink.copy(alpha = 0.6f))
                Spacer(Modifier.width(6.dp))
                Box(Modifier.size(16.dp).clip(CircleShape).background(Bamboo.Gold))
                T(" 20", 14.sp, ink.copy(alpha = 0.6f))
            }
        }
    }
}

/** 6 · Magritte, The Treachery of Images (1929): the app painted plainly, and under it what it really is. */
@Composable
internal fun BlockMagritte() {
    val bg = dayNight(Color(0xFFE9DFC8), Color(0xFF1E1A14))
    val ink = dayNight(Color(0xFF2A241A), Color(0xFFE9DFC8))
    Page(Modifier.background(bg)) {
        Column(Modifier.fillMaxSize().padding(horizontal = 34.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(150.dp))
            Box(Modifier.rotate(-4f)) { AppIcon("I", Pink, 150.dp) }
            Spacer(Modifier.height(46.dp))
            T("Ceci n'est pas une pause.", 28.sp, ink, italic = true, serif = true, align = TextAlign.Center)
            Spacer(Modifier.height(10.dp))
            T("$SUBJECT · $LEFT", 14.sp, ink.copy(alpha = 0.6f), serif = true)
            Spacer(Modifier.weight(1f))
            T("back to $SUBJECT", 16.sp, ink, serif = true, modifier = Modifier.border(1.dp, ink.copy(alpha = 0.5f), RoundedCornerShape(2.dp)).padding(horizontal = 24.dp, vertical = 12.dp))
            Spacer(Modifier.height(48.dp))
        }
    }
}

/** 7 · Ensō, the Zen circle in one stroke of ink: the circle closes as the block runs; closed, the app opens. */
@Composable
internal fun BlockEnso() {
    val paper = dayNight(Color(0xFFF3EEE3), Color(0xFF14120F))
    val ink = dayNight(Color(0xFF15120E), Color(0xFFEDE6D6))
    Page(Modifier.background(paper)) {
        Canvas(Modifier.align(Alignment.Center).offset(y = (-40).dp).size(260.dp)) {
            val r = size.minDimension / 2f - 20.dp.toPx()
            val sweep = 360f * PASSED + 20f
            val steps = 120
            for (k in 0 until steps) {
                val t = k / steps.toFloat()
                val a = Math.toRadians((-100f + sweep * t).toDouble())
                val wob = 1f + 0.03f * sin(t * 17f)
                val p = center + Offset(cos(a).toFloat(), sin(a).toFloat()) * (r * wob)
                val w = 22.dp.toPx() * (1f - t * 0.55f) * (0.8f + 0.2f * sin(t * 40f))
                drawCircle(ink.copy(alpha = 0.85f - t * 0.25f), w / 2f, p)
            }
            // Dry-brush hairs at the tail.
            val st = Seed(5)
            repeat(14) {
                val a = Math.toRadians((-100f + sweep - st.f() * 14f).toDouble())
                val rr = r + (st.f() - 0.5f) * 18.dp.toPx()
                drawCircle(ink.copy(alpha = 0.25f), 1.2.dp.toPx(), center + Offset(cos(a).toFloat(), sin(a).toFloat()) * rr)
            }
        }
        Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 60.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            T(LEFT, 26.sp, ink, FontWeight.Light, serif = true)
            T("Instagram when the circle closes", 13.sp, ink.copy(alpha = 0.55f), serif = true)
        }
    }
}

/** 8 · Hiroshige, Sudden Shower over Shin-Ōhashi Bridge (1857): wait out the rain; it is only passing. */
@Composable
internal fun BlockHiroshige() {
    val sky = dayNight(Color(0xFF8E9AA0), Color(0xFF1A2228))
    val water = dayNight(Color(0xFF4F7A86), Color(0xFF0E1D22))
    val ink = dayNight(Color(0xFF1B2226), Color(0xFFDDE6EA))
    Page(Modifier.background(Brush.verticalGradient(listOf(Color(0xFF2B3338), sky, sky)))) {
        Canvas(Modifier.fillMaxSize()) {
            val by = size.height * 0.58f
            drawRect(water, Offset(0f, by), Size(size.width, size.height - by))
            // The bridge, crossing on a slant, with its posts.
            val p = Path().apply { moveTo(-10f, by - 10.dp.toPx()); lineTo(size.width + 10f, by - 60.dp.toPx()); lineTo(size.width + 10f, by - 46.dp.toPx()); lineTo(-10f, by + 4.dp.toPx()); close() }
            drawPath(p, Color(0xFF5A4632))
            for (k in 0..9) {
                val x = k * size.width / 9f
                val y = by - 10.dp.toPx() - (50.dp.toPx() * k / 9f)
                drawLine(Color(0xFF3E2F22), Offset(x, y + 12.dp.toPx()), Offset(x, by + 70.dp.toPx()), 5.dp.toPx())
            }
            // Two walkers under one umbrella, hurrying.
            drawArc(Color(0xFF2B2B2B), 180f, 180f, true, Offset(size.width * 0.55f, by - 92.dp.toPx()), Size(44.dp.toPx(), 26.dp.toPx()))
            // The rain: long fine lines, all at one slant.
            val st = Seed(3)
            repeat(170) {
                val x = st.f() * size.width * 1.2f
                val y = st.f() * size.height
                drawLine(Color(0xFF15191C).copy(alpha = 0.35f), Offset(x, y), Offset(x - 40.dp.toPx(), y + 150.dp.toPx()), 0.8.dp.toPx())
            }
        }
        Column(Modifier.align(Alignment.TopStart).padding(start = 26.dp, top = 40.dp)) {
            T("a passing shower", 15.sp, Color.White.copy(alpha = 0.75f), serif = true)
            T(LEFT, 50.sp, Color.White, FontWeight.Light, serif = true)
            T("then Instagram · $SUBJECT till $ENDS", 13.sp, Color.White.copy(alpha = 0.7f), serif = true)
        }
        T("back under cover", 16.sp, Color(0xFF1E2A33), serif = true, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 46.dp).clip(RoundedCornerShape(24.dp)).background(Color.White.copy(alpha = 0.8f)).padding(horizontal = 26.dp, vertical = 12.dp))
    }
}

/** 9 · Yayoi Kusama, Infinity Nets (from 1959): a dot each time you reached for a blocked app today; the urges seen. */
@Composable
internal fun BlockKusama() {
    val bg = dayNight(Color(0xFFF4E04D), Color(0xFF1A1408))
    val dot = dayNight(Color(0xFF111111), Color(0xFFF4C430))
    Page(Modifier.background(bg)) {
        Canvas(Modifier.fillMaxSize()) {
            val st = Seed(9)
            val n = 14
            repeat(n) { k ->
                val r = (18 + st.f() * 26).dp.toPx() * (if (k == n - 1) 1.5f else 1f)
                drawCircle(dot.copy(alpha = if (k == n - 1) 1f else 0.85f), r, Offset(size.width * (0.1f + st.f() * 0.8f), size.height * (0.12f + st.f() * 0.5f)))
            }
            // Smaller net-dots filling the rest, faint.
            repeat(220) { drawCircle(dot.copy(alpha = 0.10f), (2 + st.f() * 3).dp.toPx(), Offset(st.f() * size.width, st.f() * size.height)) }
        }
        Column(Modifier.align(Alignment.BottomCenter).padding(horizontal = 28.dp, vertical = 40.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(dayNight(Color.White, Color(0xFF231C0C))).padding(22.dp)) {
            T("14 times today", 26.sp, dayNight(Color(0xFF111111), Color(0xFFF4C430)), FontWeight.Medium)
            T("one dot, one reach · $LEFT to go", 14.sp, dayNight(Color(0xFF444444), Color(0xFFD9CFA8)), line = 20.sp)
            Spacer(Modifier.height(16.dp))
            Btn("Back to $SUBJECT", dayNight(Color(0xFF111111), Color(0xFFF4C430)), dayNight(Color.White, Color(0xFF1A1408)), Modifier.fillMaxWidth())
        }
    }
}

/** 10 · The Rothko Chapel (1971): dark fields and nothing else; only the time left, and a quiet way back. */
@Composable
internal fun BlockRothko() {
    val bg = dayNight(Color(0xFF3B2A3E), Color(0xFF0E0910))
    Page(Modifier.background(bg)) {
        Canvas(Modifier.fillMaxSize()) {
            val m = 24.dp.toPx()
            drawRoundRect(dayNight(Color(0xFF2A1D2E), Color(0xFF17101A)), Offset(m, m * 2), Size(size.width - 2 * m, size.height * 0.5f), CornerRadius(10.dp.toPx()))
            drawRoundRect(dayNight(Color(0xFF241826), Color(0xFF130D15)), Offset(m, size.height * 0.5f + m * 3), Size(size.width - 2 * m, size.height * 0.3f), CornerRadius(10.dp.toPx()))
        }
        Column(Modifier.align(Alignment.Center).offset(y = (-60).dp), horizontalAlignment = Alignment.CenterHorizontally) {
            T(LEFT, 52.sp, Color(0xFFD8C6DC).copy(alpha = 0.85f), FontWeight.Light)
            T(SUBJECT, 14.sp, Color(0xFFD8C6DC).copy(alpha = 0.5f))
        }
        T("stay", 15.sp, Color(0xFFD8C6DC).copy(alpha = 0.8f), modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 150.dp).border(1.dp, Color(0xFFD8C6DC).copy(alpha = 0.4f), RoundedCornerShape(22.dp)).padding(horizontal = 30.dp, vertical = 10.dp))
    }
}

/** Where it's set: Settings › Day › Blocked apps: the apps, when they're blocked, and the way out. */
@Composable
internal fun BlockSetup() {
    val ink = Bamboo.Ink
    val soft = Bamboo.InkSoft
    Page(Modifier.background(Bamboo.Paper)) {
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            Row(Modifier.height(56.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Block, null, tint = Color(0xFF5B8FB9), modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(12.dp))
                T("Blocked apps", 22.sp, ink, FontWeight.Medium)
            }
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Bamboo.Card).padding(16.dp)) {
                T("When", 13.sp, soft)
                Spacer(Modifier.height(8.dp))
                listOf(Triple(Icons.Rounded.Spa, "During focus blocks", true), Triple(Icons.Rounded.Bedtime, "During sleep", true)).forEach { (ic, s, on) ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(ic, null, tint = soft, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(12.dp))
                        T(s, 15.sp, ink, modifier = Modifier.weight(1f))
                        Switch(on, {}, colors = SwitchDefaults.colors(checkedTrackColor = Bamboo.Emerald, checkedThumbColor = Color.White))
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Bamboo.Card).padding(16.dp)) {
                T("Apps", 13.sp, soft)
                Spacer(Modifier.height(10.dp))
                listOf(Triple("I", Pink, "Instagram" to true), Triple("Y", Color(0xFFD94B3B), "YouTube" to true), Triple("W", Color(0xFF3FA96B), "WhatsApp" to false), Triple("S", Color(0xFFE2B33C), "Snapchat" to true), Triple("C", Color(0xFF4A78C2), "Chrome" to false)).forEach { (l, c, p) ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                        AppIcon(l, c, 34.dp, grey = !p.second); Spacer(Modifier.width(12.dp))
                        T(p.first, 15.sp, ink, modifier = Modifier.weight(1f))
                        Box(Modifier.size(24.dp).clip(CircleShape).background(if (p.second) Bamboo.Emerald else Bamboo.Track), contentAlignment = Alignment.Center) {
                            if (p.second) T("✓", 13.sp, Color.White)
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Bamboo.Card).padding(16.dp)) {
                T("Way out", 13.sp, soft)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("none" to false, "breathe 10 s" to true, "1 min · 20 coins" to false).forEach { (s, on) ->
                        T(s, 13.sp, if (on) Color.White else ink, modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(if (on) Bamboo.Emerald else Bamboo.Track.copy(alpha = 0.6f)).padding(horizontal = 12.dp, vertical = 7.dp))
                    }
                }
            }
        }
    }
}

internal val BLOCK_LOOKS: List<Pair<String, @Composable () -> Unit>> = listOf(
    "block1" to { BlockCalm() },
    "block2" to { BlockBreath() },
    "block3" to { BlockPlant() },
    "block4" to { BlockLantern() },
    "block5" to { BlockLocked() },
    "block6" to { BlockMagritte() },
    "block7" to { BlockEnso() },
    "block8" to { BlockHiroshige() },
    "block9" to { BlockKusama() },
    "block10" to { BlockRothko() },
    "block-setup" to { BlockSetup() },
)
