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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.riziuzi.bamboo.ui.home.MoonGlyph
import com.riziuzi.bamboo.ui.home.PushupGlyph
import com.riziuzi.bamboo.ui.home.ZzGlyph
import com.riziuzi.bamboo.ui.plants.GrowingPlant
import com.riziuzi.bamboo.ui.plants.PlantSpecies
import kotlin.math.cos
import kotlin.math.sin

/*
 * Round 16 (your note: "when I open the app at the time of sleeping there is a cross button below, that's it. It's so
 * weird."). What that screen was: the sleep running, black so it doesn't light the room, with a moon so faint it
 * could not be seen; the ✕ was "hold to end the sleep". Ten new ways for it: the wake-up time, how long is left, the
 * pick-ups, and a way to end it that says what it does. Each is drawn twice: a night's sleep at 2:10 am, and a nap
 * at 2:20 pm.
 */

/** What the sleep screen knows: a night (bed 10:40 pm, wake 6:30) or a nap (2:10 to 2:50 pm). */
internal class Sleep(val nap: Boolean) {
    val wake = if (nap) "2:50" else "6:30"
    val wakeAmPm = if (nap) "2:50 pm" else "6:30 am"
    val now = if (nap) "2:20" else "2:10"
    val left = if (nap) "30 m" else "4 h 20 m"
    val leftShort = if (nap) "0:30" else "4:20"
    val passed = if (nap) 0.25f else 0.45f
    val pickups = if (nap) 0 else 2
    val pushups = 10
    val hours = if (nap) 1 else 8
}

private val Moonlight = Color(0xFFC8D2E6)
private val Black = Color.Black

/** 1 · Bedtime clock (Apple's Sleep Focus, Google's Bedtime): the wake-up time big and dim, how long is left, a hold to end. */
@Composable
internal fun NightClock(nap: Boolean) {
    val s = Sleep(nap)
    Page(Modifier.background(Black)) {
        Column(Modifier.fillMaxSize().padding(top = 120.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (nap) ZzGlyph(22.dp, Moonlight.copy(alpha = 0.7f)) else MoonGlyph(22.dp, Moonlight.copy(alpha = 0.7f))
            Spacer(Modifier.height(18.dp))
            T(s.wake, 92.sp, Color.White.copy(alpha = 0.62f), FontWeight.Thin, digits = true)
            T("${s.left} left", 15.sp, Moonlight.copy(alpha = 0.55f))
            Spacer(Modifier.height(26.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                PushupGlyph(30.dp, Moonlight.copy(alpha = 0.5f))
                Spacer(Modifier.width(4.dp))
                T("×${s.pushups}", 13.sp, Moonlight.copy(alpha = 0.5f))
                if (s.pickups > 0) { Spacer(Modifier.width(14.dp)); PickUpsChip(s.pickups, Moonlight.copy(alpha = 0.7f)) }
            }
        }
        HoldSun(Moonlight, Modifier.align(Alignment.BottomCenter).padding(bottom = 42.dp))
    }
}

/** 2 · The night ring (Calm, Sleep Cycle): the night as a ring from bed to the alarm; the part slept glows; hold the middle to end. */
@Composable
internal fun NightRing(nap: Boolean) {
    val s = Sleep(nap)
    Page(Modifier.background(Black)) {
        Box(Modifier.align(Alignment.Center).offset(y = (-30).dp).size(270.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val r = size.minDimension / 2f - 14.dp.toPx()
                val tl = Offset(center.x - r, center.y - r)
                val sz = Size(2 * r, 2 * r)
                drawArc(Moonlight.copy(alpha = 0.12f), -90f, 360f, false, tl, sz, style = Stroke(10.dp.toPx(), cap = StrokeCap.Round))
                drawArc(Brush.sweepGradient(listOf(Color(0xFF3B4C78), Color(0xFF8C9BD6), Color(0xFF3B4C78))), -90f, 360f * s.passed, false, tl, sz, style = Stroke(10.dp.toPx(), cap = StrokeCap.Round))
                val a = Math.toRadians((-90f + 360f * s.passed).toDouble())
                val d = Offset(cos(a).toFloat(), sin(a).toFloat())
                moon(center + d * r, 9.dp.toPx(), Color(0xFFF3EFD8), Black)
                // The alarm at the top: a small rising sun.
                sunUp(Offset(center.x, center.y - r - 1.dp.toPx()), 6.dp.toPx(), Color(0xFFF2B84B), 1.6.dp.toPx())
                // The hold: a faint inner disc.
                drawCircle(Moonlight.copy(alpha = 0.06f), r * 0.62f)
                drawCircle(Moonlight.copy(alpha = 0.18f), r * 0.62f, style = Stroke(1.dp.toPx()))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                T(s.leftShort, 50.sp, Color.White.copy(alpha = 0.8f), FontWeight.Light, digits = true)
                T("to ${s.wakeAmPm}", 13.sp, Moonlight.copy(alpha = 0.55f))
                Spacer(Modifier.height(10.dp))
                T("hold to end", 11.sp, Moonlight.copy(alpha = 0.45f))
            }
        }
        if (s.pickups > 0) PickUpsChip(s.pickups, Moonlight, Modifier.align(Alignment.TopCenter).padding(top = 30.dp))
        Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 56.dp), verticalAlignment = Alignment.CenterVertically) {
            PushupGlyph(32.dp, Moonlight.copy(alpha = 0.45f)); Spacer(Modifier.width(4.dp)); T("×${s.pushups}", 13.sp, Moonlight.copy(alpha = 0.45f))
        }
    }
}

/** 3 · The horizon (Rise, Sleep as Android): a line low on the screen and the sun under it, coming up as the alarm nears. */
@Composable
internal fun NightHorizon(nap: Boolean) {
    val s = Sleep(nap)
    Page(Modifier.background(Black)) {
        Canvas(Modifier.fillMaxSize()) {
            val y = size.height * 0.68f
            // The sky just over the line warms a little as the sun nears it.
            drawRect(Brush.verticalGradient(listOf(Black, Color(0xFF1A1420).copy(alpha = 0.4f + 0.6f * s.passed), Black), y - 220.dp.toPx(), y), Offset(0f, y - 220.dp.toPx()), Size(size.width, 220.dp.toPx()))
            drawLine(Moonlight.copy(alpha = 0.35f), Offset(30.dp.toPx(), y), Offset(size.width - 30.dp.toPx(), y), 1.2.dp.toPx())
            val depth = (1f - s.passed) * 120.dp.toPx()
            val c = Offset(size.width / 2f, y + depth + 30.dp.toPx())
            drawCircle(Brush.radialGradient(listOf(Color(0xFFF2B84B).copy(alpha = 0.35f), Color.Transparent), c, 90.dp.toPx()), 90.dp.toPx(), c)
            drawCircle(Color(0xFFF2B84B).copy(alpha = 0.85f), 26.dp.toPx(), c)
            // Under the line the sea hides it.
            drawRect(Black.copy(alpha = 0.78f), Offset(0f, y + 1.dp.toPx()), Size(size.width, size.height - y))
            val st = Seed(7)
            repeat(40) { drawCircle(Color.White.copy(alpha = 0.15f + st.f() * 0.35f), 0.6.dp.toPx() + st.f() * 0.9.dp.toPx(), Offset(st.f() * size.width, st.f() * y * 0.8f)) }
        }
        Column(Modifier.align(Alignment.TopCenter).padding(top = 150.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            T(s.wake, 64.sp, Color.White.copy(alpha = 0.7f), FontWeight.Light, digits = true)
            T("the sun comes up in ${s.left}", 14.sp, Moonlight.copy(alpha = 0.55f))
        }
        if (s.pickups > 0) PickUpsChip(s.pickups, Moonlight, Modifier.align(Alignment.TopEnd).padding(top = 16.dp, end = 18.dp))
        T("hold the sun to end", 11.sp, Moonlight.copy(alpha = 0.45f), modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 40.dp))
    }
}

/** 4 · The bamboo asleep (Forest): your plant from the home, dim in moonlight, z's drifting up; hold it to end. */
@Composable
internal fun NightPlant(nap: Boolean) {
    val s = Sleep(nap)
    Page(Modifier.background(Brush.verticalGradient(listOf(Color(0xFF05080C), Color(0xFF0B1418), Color(0xFF060A0C))))) {
        Box(Modifier.align(Alignment.Center).offset(y = 10.dp).size(260.dp)) {
            Canvas(Modifier.fillMaxSize()) {
                drawOval(Color(0xFF16242A), Offset(size.width * 0.12f, size.height * 0.84f), Size(size.width * 0.76f, size.height * 0.12f))
                drawCircle(Brush.radialGradient(listOf(Moonlight.copy(alpha = 0.10f), Color.Transparent)), size.width * 0.55f, Offset(size.width / 2f, size.height * 0.5f))
            }
            Box(Modifier.fillMaxSize().padding(start = 40.dp, end = 40.dp, top = 10.dp, bottom = 30.dp)) {
                GrowingPlant(PlantSpecies.of(PlantSpecies.JADE_BAMBOO), 70f, Modifier.fillMaxSize(), settled = true, idleMotion = false, touch = false)
            }
            Box(Modifier.fillMaxSize().background(Color(0xFF05080C).copy(alpha = 0.45f)))
            ZzGlyph(18.dp, Moonlight.copy(alpha = 0.55f), Modifier.align(Alignment.TopEnd).padding(top = 20.dp, end = 50.dp))
            ZzGlyph(12.dp, Moonlight.copy(alpha = 0.35f), Modifier.align(Alignment.TopEnd).padding(top = 2.dp, end = 32.dp))
        }
        Column(Modifier.align(Alignment.TopCenter).padding(top = 76.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            T(s.wakeAmPm, 30.sp, Color.White.copy(alpha = 0.7f), FontWeight.Light)
            T(s.left, 13.sp, Moonlight.copy(alpha = 0.5f))
        }
        Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 46.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (s.pickups > 0) { PickUpsChip(s.pickups, Moonlight); Spacer(Modifier.height(12.dp)) }
            T("hold the bamboo to wake it", 11.sp, Moonlight.copy(alpha = 0.45f))
        }
    }
}

/** 5 · The bedtime card (Android's Bedtime mode): grey and still; one card says it all, with the hold on it. */
@Composable
internal fun NightCard(nap: Boolean) {
    val s = Sleep(nap)
    Page(Modifier.background(Black)) {
        Column(Modifier.align(Alignment.Center).padding(horizontal = 26.dp).fillMaxWidth()) {
            T(s.now, 22.sp, Color.White.copy(alpha = 0.4f), FontWeight.Light, digits = true, modifier = Modifier.align(Alignment.CenterHorizontally))
            Spacer(Modifier.height(24.dp))
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(Color(0xFF15171A)).padding(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (nap) ZzGlyph(18.dp, Moonlight) else MoonGlyph(18.dp, Moonlight)
                    Spacer(Modifier.width(10.dp))
                    T(if (nap) "Nap" else "Sleep", 18.sp, Color.White.copy(alpha = 0.85f), FontWeight.Medium)
                    Spacer(Modifier.weight(1f))
                    T(s.left + " left", 13.sp, Moonlight.copy(alpha = 0.55f))
                }
                Spacer(Modifier.height(18.dp))
                Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.08f))) {
                    Box(Modifier.fillMaxWidth(s.passed).height(4.dp).background(Moonlight.copy(alpha = 0.5f)))
                }
                Spacer(Modifier.height(18.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        T("alarm ${s.wakeAmPm}", 15.sp, Color.White.copy(alpha = 0.75f))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            PushupGlyph(26.dp, Moonlight.copy(alpha = 0.5f)); T("×${s.pushups}", 12.sp, Moonlight.copy(alpha = 0.5f))
                            if (s.pickups > 0) { Spacer(Modifier.width(10.dp)); PickUpsChip(s.pickups, Moonlight.copy(alpha = 0.8f)) }
                        }
                    }
                    HoldSun(Moonlight, label = "hold", size = 50.dp, fill = 0.35f)
                }
            }
        }
    }
}

/** 6 · Hiroshi Sugimoto, Seascapes (from 1980): sea and sky meet at one line; the line slowly brightens toward the alarm. */
@Composable
internal fun NightSugimoto(nap: Boolean) {
    val s = Sleep(nap)
    Page(Modifier.background(Black)) {
        Canvas(Modifier.fillMaxSize()) {
            val y = size.height * 0.5f
            drawRect(Brush.verticalGradient(listOf(Color(0xFF050505), lerp(Color(0xFF101010), Color(0xFF1E1C1A), s.passed)), 0f, y), Offset.Zero, Size(size.width, y))
            drawRect(Brush.verticalGradient(listOf(Color(0xFF0C0C0C), Color(0xFF020202)), y, size.height), Offset(0f, y), Size(size.width, size.height - y))
            val glow = 0.10f + 0.4f * s.passed
            drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color(0xFFE9E2D0).copy(alpha = glow * 0.5f), Color.Transparent), y - 14.dp.toPx(), y + 14.dp.toPx()), Offset(0f, y - 14.dp.toPx()), Size(size.width, 28.dp.toPx()))
            drawLine(Color(0xFFE9E2D0).copy(alpha = glow), Offset(0f, y), Offset(size.width, y), 0.8.dp.toPx())
        }
        T(s.wake, 13.sp, Color(0xFFE9E2D0).copy(alpha = 0.55f), digits = true, modifier = Modifier.align(Alignment.CenterEnd).padding(end = 22.dp).offset(y = (-14).dp))
        T("hold the line to end", 10.sp, Color(0xFFE9E2D0).copy(alpha = 0.3f), modifier = Modifier.align(Alignment.Center).offset(y = 22.dp))
        if (s.pickups > 0) T("picked up ×${s.pickups}", 10.sp, Color(0xFFE9E2D0).copy(alpha = 0.35f), modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 40.dp))
    }
}

/** 7 · Whistler, Nocturne in Black and Gold: The Falling Rocket (1875): gold sparks fall, one a quarter hour; the rest wait above. */
@Composable
internal fun NightWhistler(nap: Boolean) {
    val s = Sleep(nap)
    val gold = Color(0xFFE6B655)
    Page(Modifier.background(Brush.verticalGradient(listOf(Color(0xFF0A0F14), Color(0xFF101A1C), Color(0xFF07090A))))) {
        Canvas(Modifier.fillMaxSize()) {
            val n = s.hours * 4
            val fallen = (n * s.passed).toInt()
            val st = Seed(11)
            repeat(n) { k ->
                val x = size.width * (0.18f + st.f() * 0.64f)
                val yTop = size.height * (0.1f + st.f() * 0.25f)
                val yLow = size.height * (0.6f + st.f() * 0.3f)
                if (k < fallen) {
                    drawCircle(gold.copy(alpha = 0.6f + st.f() * 0.4f), 1.6.dp.toPx() + st.f() * 1.4.dp.toPx(), Offset(x, yLow))
                    drawLine(gold.copy(alpha = 0.15f), Offset(x, yLow - 26.dp.toPx()), Offset(x, yLow - 4.dp.toPx()), 1.dp.toPx())
                } else drawCircle(gold.copy(alpha = 0.14f), 1.3.dp.toPx(), Offset(x, yTop))
            }
            // A faint bank of mist at the foot, Whistler's river.
            drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color(0xFF1C2A2C).copy(alpha = 0.5f)), size.height * 0.8f, size.height), Offset(0f, size.height * 0.8f), Size(size.width, size.height * 0.2f))
        }
        Column(Modifier.align(Alignment.TopStart).padding(start = 24.dp, top = 40.dp)) {
            T(s.wake, 28.sp, gold.copy(alpha = 0.75f), FontWeight.Light, digits = true)
            T("${s.left} · each spark a quarter hour", 11.sp, gold.copy(alpha = 0.45f))
        }
        HoldSun(gold, Modifier.align(Alignment.BottomEnd).padding(end = 22.dp, bottom = 34.dp), size = 46.dp)
        if (s.pickups > 0) PickUpsChip(s.pickups, gold, Modifier.align(Alignment.BottomStart).padding(start = 24.dp, bottom = 52.dp))
    }
}

/** 8 · Yoshitoshi, One Hundred Aspects of the Moon (1885–92): one bamboo, the moon sliding down to it; at its top, morning. */
@Composable
internal fun NightYoshitoshi(nap: Boolean) {
    val s = Sleep(nap)
    val paper = Color(0xFF0E1012)
    Page(Modifier.background(paper)) {
        Canvas(Modifier.fillMaxSize()) {
            val top = size.height * 0.36f
            val my = size.height * 0.08f + (top - size.height * 0.08f) * s.passed
            val mc = Offset(size.width * 0.62f, my + 50.dp.toPx())
            drawCircle(Brush.radialGradient(listOf(Color(0xFFEDE6CF).copy(alpha = 0.16f), Color.Transparent), mc, 120.dp.toPx()), 120.dp.toPx(), mc)
            drawCircle(Color(0xFFEDE6CF).copy(alpha = 0.85f), 44.dp.toPx(), mc)
            culm(size.width * 0.4f, top, size.height * 0.98f, 9.dp.toPx(), Color(0xFF000000), lean = 26.dp.toPx(), leaves = 6)
            // The bamboo's top: where the moon will be at the alarm.
            drawCircle(Color(0xFFEDE6CF).copy(alpha = 0.25f), 3.dp.toPx(), Offset(size.width * 0.62f, top + 50.dp.toPx()))
        }
        Column(Modifier.align(Alignment.TopStart).padding(start = 24.dp, top = 30.dp)) {
            T(s.wakeAmPm, 22.sp, Color(0xFFEDE6CF).copy(alpha = 0.75f), FontWeight.Light, serif = true)
            T(s.left, 12.sp, Color(0xFFEDE6CF).copy(alpha = 0.45f), serif = true)
        }
        T("hold the moon to end", 11.sp, Color(0xFFEDE6CF).copy(alpha = 0.35f), serif = true, modifier = Modifier.align(Alignment.BottomEnd).padding(end = 24.dp, bottom = 36.dp))
        if (s.pickups > 0) PickUpsChip(s.pickups, Color(0xFFEDE6CF), Modifier.align(Alignment.TopEnd).padding(end = 20.dp, top = 34.dp))
    }
}

/** 9 · Mark Rothko, the Seagram murals (1958): two dark fields; the lower one, the night still to sleep, shrinks. */
@Composable
internal fun NightRothko(nap: Boolean) {
    val s = Sleep(nap)
    Page(Modifier.background(Color(0xFF0C0605))) {
        Canvas(Modifier.fillMaxSize()) {
            val m = 26.dp.toPx()
            val h = size.height - 2 * m - 60.dp.toPx()
            val split = m + h * s.passed
            drawRoundRect(Color(0xFF1E0E0B), Offset(m, m), Size(size.width - 2 * m, split - m - 6.dp.toPx()), CornerRadius(14.dp.toPx()))
            drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF3A1610), Color(0xFF26100C))), Offset(m, split + 6.dp.toPx()), Size(size.width - 2 * m, m + h - split), CornerRadius(14.dp.toPx()))
            drawRoundRect(Color(0xFF0C0605).copy(alpha = 0.35f), Offset(m + 10.dp.toPx(), split + 16.dp.toPx()), Size(size.width - 2 * m - 20.dp.toPx(), m + h - split - 20.dp.toPx()), CornerRadius(10.dp.toPx()))
        }
        Column(Modifier.align(Alignment.Center).offset(y = 60.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            T(s.left, 40.sp, Color(0xFFD9A48F).copy(alpha = 0.7f), FontWeight.Light)
            T("to ${s.wakeAmPm}", 13.sp, Color(0xFFD9A48F).copy(alpha = 0.45f))
        }
        Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 28.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            if (s.pickups > 0) PickUpsChip(s.pickups, Color(0xFFD9A48F))
            T("hold to end", 11.sp, Color(0xFFD9A48F).copy(alpha = 0.45f))
        }
    }
}

/** 10 · Agnes Martin, Night Sea (1963): a fine gold grid on blue, a row an hour; the hours slept glow. */
@Composable
internal fun NightMartin(nap: Boolean) {
    val s = Sleep(nap)
    val gold = Color(0xFFD9B468)
    Page(Modifier.background(Color(0xFF0B1A2E))) {
        Canvas(Modifier.fillMaxSize().padding(horizontal = 30.dp, vertical = 90.dp)) {
            val rows = if (s.nap) 4 else s.hours
            val done = rows * s.passed
            val rh = size.height / rows
            for (r in 0..rows) drawLine(gold.copy(alpha = 0.22f), Offset(0f, r * rh), Offset(size.width, r * rh), 0.7.dp.toPx())
            val cols = 16
            for (c in 0..cols) drawLine(gold.copy(alpha = 0.10f), Offset(c * size.width / cols, 0f), Offset(c * size.width / cols, size.height), 0.5.dp.toPx())
            for (r in 0 until rows) {
                val f = (done - r).coerceIn(0f, 1f)
                if (f > 0f) drawRect(gold.copy(alpha = 0.13f), Offset(0f, r * rh), Size(size.width * f, rh))
            }
        }
        Row(Modifier.align(Alignment.TopCenter).padding(top = 40.dp), verticalAlignment = Alignment.Bottom) {
            T(s.wake, 24.sp, gold.copy(alpha = 0.8f), FontWeight.Light, digits = true)
            Spacer(Modifier.width(10.dp))
            T("${s.left} · a row an hour", 11.sp, gold.copy(alpha = 0.45f), modifier = Modifier.padding(bottom = 4.dp))
        }
        Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 26.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            if (s.pickups > 0) PickUpsChip(s.pickups, gold)
            Box(Modifier.size(34.dp).clip(RoundedCornerShape(17.dp)).border(1.dp, gold.copy(alpha = 0.5f), RoundedCornerShape(17.dp)), contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(18.dp)) { sunUp(Offset(center.x, center.y + 3.dp.toPx()), 4.dp.toPx(), gold, 1.4.dp.toPx()) }
            }
            T("hold", 11.sp, gold.copy(alpha = 0.5f))
        }
    }
}

internal val NIGHT_LOOKS: List<Pair<String, @Composable (Boolean) -> Unit>> = listOf(
    "night1" to { n -> NightClock(n) },
    "night2" to { n -> NightRing(n) },
    "night3" to { n -> NightHorizon(n) },
    "night4" to { n -> NightPlant(n) },
    "night5" to { n -> NightCard(n) },
    "night6" to { n -> NightSugimoto(n) },
    "night7" to { n -> NightWhistler(n) },
    "night8" to { n -> NightYoshitoshi(n) },
    "night9" to { n -> NightRothko(n) },
    "night10" to { n -> NightMartin(n) },
)
