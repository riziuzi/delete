package com.riziuzi.bamboo.ui.looks

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.riziuzi.bamboo.ui.dayNight
import com.riziuzi.bamboo.ui.home.MoonGlyph
import com.riziuzi.bamboo.ui.lanterns.skyAt
import kotlin.math.abs
import kotlin.math.sin

/*
 * Round 18: the ten onboarding looks with Pan (see ObKit for the script). Five from apps that onboard well (here), five
 * from paintings and crafts (ObArt). Each is a function of the time t, filmed by Round18Frames.
 */

internal val OB_LOOKS: List<Pair<String, @Composable (Float) -> Unit>> = listOf(
    "ob1" to { t -> ObAsks(t) },
    "ob2" to { t -> ObChat(t) },
    "ob3" to { t -> ObDayLine(t) },
    "ob4" to { t -> ObRoom(t) },
    "ob5" to { t -> ObStraightIn(t) },
    "ob6" to { t -> ObKamishibai(t) },
    "ob7" to { t -> ObLanterns(t) },
    "ob8" to { t -> ObYoshida(t) },
    "ob9" to { t -> ObSilhouette(t) },
    "ob10" to { t -> ObInk(t) },
)

internal val Emerald = Color(0xFF2BA379)

internal fun lerpF(a: Float, b: Float, f: Float) = a + (b - a) * f

/** Steps with a lot to fill in, where Pan steps back a little. */
internal fun heavy(s: Int) = s in listOf(2, 4, 5)

/** 0 to 1: how "heavy" the screen is now, eased across the step change. */
internal fun heaviness(m: ObM): Float {
    val now = if (heavy(m.step)) 1f else 0f
    val before = if (heavy(m.step - 1)) 1f else 0f
    return lerpF(before, now, if (m.step == 0) 1f else obEase(m.trans))
}

// ================================================================ five from apps

/**
 * 1 · Pan asks (Duolingo, Finch): Pan big at the top, the question in a bubble from Pan, one piece below it and one
 * button. A leaf line shows how far you are.
 */
@Composable
internal fun ObAsks(t: Float) {
    val m = ObM(t)
    val st = ObStyle(
        ink = dayNight(Color(0xFF1D2B25), Color(0xFFE6EFEA)), accent = Emerald,
        card = dayNight(Color(0xFFFFFFFF), Color(0xFF17221E)),
    )
    val bg = Brush.verticalGradient(listOf(dayNight(Color(0xFFF4F8F3), Color(0xFF0D1513)), dayNight(Color(0xFFE6F0E5), Color(0xFF0A110F))))
    ObFrame(m) {
        Page(Modifier.background(bg)) {
            val panH = lerpF(250f, 180f, heaviness(m))
            Column(Modifier.fillMaxSize().padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.height(14.dp))
                LeafProgress(m, st, Modifier.graphicsLayer { alpha = if (m.step in 1..6) 1f else if (m.step == 7) 1f - m.trans else 0f })
                Box(Modifier.fillMaxWidth().height(panH.dp), contentAlignment = Alignment.Center) {
                    Pan(m, (panH * 1.3f).dp, Modifier.offset(y = 14.dp))
                }
                Box(Modifier.fillMaxWidth().height(132.dp)) {
                    Swap(m, Modifier.fillMaxSize(), dx = 30.dp) { s ->
                        Bubble(st.card, Modifier.align(Alignment.TopCenter)) { ObTitle(m, st, s, size = 22) }
                    }
                }
                Box(Modifier.fillMaxWidth().weight(1f)) {
                    Swap(m, Modifier.fillMaxSize()) { s -> ObBody(m, s, st, Modifier.fillMaxSize()) }
                }
                Box(Modifier.fillMaxWidth().height(54.dp)) {
                    Swap(m, Modifier.fillMaxSize(), dx = 0.dp) { s -> ObGo(m, s, st) }
                }
                Spacer(Modifier.height(30.dp))
            }
            Confetti(m)
        }
    }
}

// ---------------------------------------------------------------- 2 · chat

private class Msg(val at: Float, val pan: Boolean, val text: String, val kind: Int = 0)

/** What Pan says and what you answer, as they come (kind 1: your bamboo; 2: tomorrow). */
private val CHAT = listOf(
    Msg(0.4f, true, "Hi, I'm Pan!"),
    Msg(1.5f, true, "I'll help you study, sleep and wake up."),
    Msg(5.15f, false, "Hi, Pan"),
    Msg(5.7f, true, "Every block you study grows your bamboo. Hold to grow one."),
    Msg(9.7f, false, "", 1),
    Msg(10.3f, true, "Your first bamboo! Real blocks grow it for 25 to 50 minutes."),
    Msg(12.6f, true, "When do you wake up, and sleep?"),
    Msg(17.2f, false, "6:30 am · 10:30 pm"),
    Msg(17.6f, true, "So I can wake you at 6:30, may I set alarms?"),
    Msg(19.45f, false, "Alarms on"),
    Msg(21.2f, true, "What do you study first?"),
    Msg(23.5f, false, "Maths · 9:00 · 50 min"),
    Msg(27.2f, true, "How many push-ups turn the alarm off?"),
    Msg(30.2f, false, "15 push-ups"),
    Msg(30.6f, true, "I count them with the camera. Nothing leaves your phone."),
    Msg(32.85f, false, "Camera on"),
    Msg(35.0f, true, "Let me work when Bamboo is closed. One tap each."),
    Msg(39.5f, false, "All set"),
    Msg(42.0f, true, "Three days with me? Hold my paw to promise."),
    Msg(45.5f, false, "Promised!"),
    Msg(46.1f, true, "", 2),
    Msg(49.2f, true, "See you at 10:30 pm. Wind-down starts then."),
)

/**
 * 2 · Chat with Pan (Finch, messages): the onboarding is a conversation. Pan's lines on the left, your answers on the
 * right, kept as they go up; the piece to answer with sits in a tray at the bottom. Pan, big in the corner, acts out
 * each line.
 */
@Composable
internal fun ObChat(t: Float) {
    val m = ObM(t)
    val st = ObStyle(
        ink = dayNight(Color(0xFF1B2722), Color(0xFFE7EFEB)), accent = Emerald,
        card = dayNight(Color(0xFFF1F5F2), Color(0xFF1C2723)),
    )
    val bg = dayNight(Color(0xFFE4ECE6), Color(0xFF0A100E))
    val tray = dayNight(Color(0xFFFFFFFF), Color(0xFF131B18))
    ObFrame(m) {
        Page(Modifier.background(bg)) {
            Column(Modifier.fillMaxSize()) {
                // The header: Pan acting out its line, its name, "typing" just before it speaks.
                Row(Modifier.fillMaxWidth().height(96.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(92.dp), contentAlignment = Alignment.Center) { Pan(m, 190.dp, Modifier.offset(y = 6.dp)) }
                    Spacer(Modifier.width(6.dp))
                    Column {
                        T("Pan", 19.sp, st.ink, FontWeight.Medium)
                        val typing = CHAT.any { it.pan && t > it.at - 0.7f && t < it.at }
                        T(if (typing) "typing…" else "here with you", 13.sp, if (typing) Emerald else st.soft)
                    }
                }
                // The thread: newest at the bottom, older lines going up and out.
                Box(Modifier.fillMaxWidth().weight(1f).clipToBounds()) {
                    Column(
                        Modifier.align(Alignment.BottomCenter).fillMaxWidth().wrapContentHeight(unbounded = true, align = Alignment.Bottom).padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CHAT.filter { t >= it.at }.forEach { msg ->
                            val k = obOut((t - msg.at) / 0.35f)
                            Box(
                                Modifier.fillMaxWidth().graphicsLayer { alpha = k; translationY = (1f - k) * 18.dp.toPx(); scaleX = 0.94f + 0.06f * k; scaleY = scaleX; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(if (msg.pan) 0f else 1f, 1f) },
                                contentAlignment = if (msg.pan) Alignment.CenterStart else Alignment.CenterEnd,
                            ) { ChatBubble(m, msg, st) }
                        }
                    }
                }
                // The tray with the piece to answer with.
                val trayH = when (m.step) { 0 -> 96f; 1 -> 180f; 2 -> 340f; 3 -> 200f; 4 -> 330f; 5 -> 330f; 6 -> 210f; else -> 0f }
                val prevH = when (m.step - 1) { 0 -> 96f; 1 -> 180f; 2 -> 340f; 3 -> 200f; 4 -> 330f; 5 -> 330f; 6 -> 210f; else -> 96f }
                val h = lerpF(prevH, trayH, if (m.step == 0) 1f else obEase(m.trans))
                Box(Modifier.fillMaxWidth().height(h.dp).clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(tray)) {
                    Swap(m, Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 16.dp), dx = 0.dp) { s ->
                        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                            when (s) {
                                1 -> { TryHold(m, st); Spacer(Modifier.height(12.dp)) }
                                2 -> { Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) { TimeWheel(m.wake, st, "wake", true); TimeWheel(m.sleep, st, "sleep", false) }; Spacer(Modifier.height(10.dp)); AlarmCard(m, st); Spacer(Modifier.height(12.dp)) }
                                3 -> { SubjectBody(m, st); Spacer(Modifier.height(12.dp)) }
                                4 -> { CountDial(m, st); Spacer(Modifier.height(10.dp)); CameraCard(m, st); Spacer(Modifier.height(12.dp)) }
                                5 -> { PermList(m, st); Spacer(Modifier.height(12.dp)) }
                                6 -> { PawHold(m, st); Spacer(Modifier.height(12.dp)) }
                            }
                            if (s in 0..6 && s != 2 && s != 4 && s != 5 && s != 3) ObGo(m, s, st)
                            else if (s in 2..5) ObGo(m, s, st, label = "Send")
                        }
                    }
                }
            }
            Confetti(m)
        }
    }
}

@Composable
private fun ChatBubble(m: ObM, msg: Msg, st: ObStyle) {
    val shape = if (msg.pan) RoundedCornerShape(20.dp, 20.dp, 20.dp, 6.dp) else RoundedCornerShape(20.dp, 20.dp, 6.dp, 20.dp)
    val bg = if (msg.pan) dayNight(Color(0xFFFFFFFF), Color(0xFF1C2723)) else Emerald
    val ink = if (msg.pan) st.ink else Color.White
    Box(Modifier.widthIn(max = 290.dp).clip(shape).background(bg).padding(horizontal = 16.dp, vertical = 11.dp)) {
        when (msg.kind) {
            1 -> Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(44.dp, 56.dp)) { TryPlant(ObM(12f), 44.dp, Modifier.align(Alignment.BottomCenter).offset(y = 12.dp)) }
                Spacer(Modifier.width(8.dp))
                T("grown", 15.sp, ink)
            }
            2 -> Tomorrow(m, ObStyle(st.ink, Emerald, card = Color.Transparent))
            else -> T(msg.text, 16.sp, ink, line = 21.sp)
        }
    }
}

// ---------------------------------------------------------------- 3 · your day draws itself

/** Where Pan stands on the day line (minutes), by time. */
private fun dayLinePan(m: ObM): Float {
    val keys = listOf(
        0f to 720f, 12.6f to 720f, 13.3f to 420f, 15.1f to 420f, 16.2f to 1380f,
        21.0f to 1380f, 21.9f to 540f, 27.0f to 540f, 27.9f to 390f, 34.8f to 390f, 35.7f to 760f,
        49.0f to 760f, 49.9f to 1350f,
    )
    // While the wheels turn, Pan follows them.
    if (m.t in 13.3f..15.1f) return m.wake
    if (m.t in 16.2f..21.0f) return m.sleep
    for (i in 0 until keys.size - 1) {
        val (a, va) = keys[i]; val (b, vb) = keys[i + 1]
        if (m.t in a..b) return lerpF(va, vb, obEase((m.t - a) / (b - a)))
    }
    return keys.last().second
}

/**
 * 3 · Your day draws itself (structured planners): at the top, your day as a strip of sky from 5 am to after
 * midnight. Your answers pin themselves on it (wake, the first block, the push-ups, sleep) and Pan walks along it to
 * each one. Below it, one question at a time.
 */
@Composable
internal fun ObDayLine(t: Float) {
    val m = ObM(t)
    val st = ObStyle(
        ink = dayNight(Color(0xFF1E2A26), Color(0xFFE5EEEA)), accent = Emerald,
        card = dayNight(Color(0xFFFFFFFF), Color(0xFF18221F)),
    )
    val bg = dayNight(Color(0xFFF5F7F4), Color(0xFF0C1211))
    ObFrame(m) {
        Page(Modifier.background(bg)) {
            val w = LocalConfiguration.current.screenWidthDp.toFloat()
            val stripH = lerpF(250f, 205f, heaviness(m))
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxWidth().height(stripH.dp)) {
                    DayStrip(m, st, Modifier.fillMaxSize())
                    val x = dayX(dayLinePan(m), w - 40f) + 20f
                    val moving = abs(dayLinePan(ObM(t + 0.05f)) - dayLinePan(m)) > 2f
                    val hop = if (moving) abs(sin(t * 12f)) * 8f else 0f
                    Pan(m, 200.dp, Modifier.align(Alignment.BottomStart).offset(x = (x - 100f).dp, y = (40f - hop).dp - 30.dp))
                }
                Column(Modifier.fillMaxWidth().weight(1f).padding(horizontal = 24.dp)) {
                    Spacer(Modifier.height(18.dp))
                    Box(Modifier.fillMaxWidth().height(92.dp)) {
                        Swap(m, Modifier.fillMaxSize(), dx = 40.dp) { s -> ObTitle(m, st, s, size = 25, align = TextAlign.Start) }
                    }
                    Box(Modifier.fillMaxWidth().weight(1f)) {
                        Swap(m, Modifier.fillMaxSize()) { s -> ObBody(m, s, st, Modifier.fillMaxSize()) }
                    }
                    Box(Modifier.fillMaxWidth().height(54.dp)) { Swap(m, Modifier.fillMaxSize(), dx = 0.dp) { s -> ObGo(m, s, st) } }
                    Spacer(Modifier.height(30.dp))
                }
            }
            Confetti(m)
        }
    }
}

private const val DAY_FROM = 300f
private const val DAY_TO = 1500f
private fun dayX(min: Float, w: Float) = (min - DAY_FROM) / (DAY_TO - DAY_FROM) * w

/** The day strip: the sky through the day, the ground line, and the pins your answers put on it. */
@Composable
private fun DayStrip(m: ObM, st: ObStyle, modifier: Modifier) {
    Box(modifier) {
        Canvas(Modifier.fillMaxSize()) {
            val pad = 20.dp.toPx()
            val w = size.width - 2 * pad
            val ground = size.height - 34.dp.toPx()
            // The sky through the day, soft, fading into the page at the bottom.
            val n = 24
            val stops = (0..n).map { i -> val (top, bottom) = skyAt(DAY_FROM + (DAY_TO - DAY_FROM) * i / n); lerpC(top, bottom, 0.5f).copy(alpha = 0.6f) }
            drawRoundRect(Brush.horizontalGradient(stops, pad, pad + w), Offset(pad, 8.dp.toPx()), Size(w, ground - 8.dp.toPx()), CornerRadius(22.dp.toPx()))

            drawLine(st.ink.copy(alpha = 0.25f), Offset(pad, ground), Offset(pad + w, ground), 2.dp.toPx(), cap = StrokeCap.Round)
            // Hour ticks every 3 h.
            var h = 360f
            while (h <= 1440f) { val x = pad + dayX(h, w); drawLine(st.ink.copy(alpha = 0.18f), Offset(x, ground), Offset(x, ground + 6.dp.toPx()), 1.dp.toPx()); h += 180f }
            // The day so far: from wake to sleep, once both are there.
            if (m.t > 13.6f) {
                val a = pad + dayX(m.wake, w)
                val b = pad + dayX(if (m.t > 15.8f) m.sleep else m.wake + (1380f - m.wake) * 0f, w)
                if (b > a) drawLine(st.accent.copy(alpha = 0.55f), Offset(a, ground), Offset(b, ground), 4.dp.toPx(), cap = StrokeCap.Round)
            }
            // The first block, as a block on the line.
            if (m.maths) {
                val a = pad + dayX(540f, w); val b = pad + dayX(590f, w)
                drawRoundRect(st.accent.copy(alpha = m.mathsIn), Offset(a, ground - 9.dp.toPx()), Size(b - a, 18.dp.toPx()), CornerRadius(5.dp.toPx()))
            }
        }
        // Pins with words under the line.
        BoxPin(m, if (m.t > 13.4f) 1f else 0f, m.wake, "wake ${clock(m.wake, false)}" + if (m.t > 30.0f) " · 15 push-ups" else "", st)
        BoxPin(m, if (m.t > 15.6f) 1f else 0f, m.sleep, "sleep ${clock(m.sleep, false)}", st)
        BoxPin(m, m.mathsIn, 565f, "Maths", st, up = true)
    }
}

@Composable
private fun BoxScope.BoxPin(m: ObM, a: Float, min: Float, s: String, st: ObStyle, up: Boolean = false) {
    if (a <= 0f) return
    val w = LocalConfiguration.current.screenWidthDp.toFloat() - 40f
    val x = 20f + dayX(min, w)
    T(
        s, 12.sp, st.ink.copy(alpha = 0.75f * a), digits = true,
        modifier = Modifier.align(Alignment.BottomStart).offset(x = (x - 30f).coerceIn(4f, w - 50f).dp, y = if (up) (-40).dp else (-8).dp),
    )
}

// ---------------------------------------------------------------- 4 · Pan's room

/** The time the room's window shows: the morning, then your wake and sleep as you set them, then the evening. */
internal fun roomMinute(m: ObM): Float {
    val keys = listOf(0f to 480f, 5.3f to 600f, 12.3f to 600f, 13.0f to 420f, 15.2f to 390f, 16.6f to 1350f, 20.9f to 1350f, 21.8f to 1980f, 26.9f to 1980f, 27.8f to 1830f, 34.7f to 1830f, 35.6f to 2550f, 41.7f to 2550f, 42.6f to 2670f, 49.0f to 2670f, 49.9f to 2790f)
    if (m.t in 13.6f..15.0f) return m.wake
    if (m.t in 16.6f..20.9f) return m.sleep
    for (i in 0 until keys.size - 1) {
        val (a, va) = keys[i]; val (b, vb) = keys[i + 1]
        if (m.t in a..b) return lerpF(va, vb, obEase((m.t - a) / (b - a)))
    }
    return keys.last().second
}

/**
 * 4 · Pan's room (Headspace, Calm scenes): Pan lives in a little room at the top. Its window follows your answers
 * (the dawn at your wake, the night at your sleep) and the room fills with what you chose: the bamboo you grew, an
 * alarm clock, a desk, a mat for the push-ups, a lantern. One sheet under it asks.
 */
@Composable
internal fun ObRoom(t: Float) {
    val m = ObM(t)
    val st = ObStyle(
        ink = dayNight(Color(0xFF2A241D), Color(0xFFEDE6DC)), accent = Color(0xFFE0703A),
        card = dayNight(Color(0xFFF6F0E8), Color(0xFF221D19)),
    )
    val bg = dayNight(Color(0xFFFFFBF6), Color(0xFF110F0D))
    ObFrame(m) {
        Page(Modifier.background(bg)) {
            val roomH = lerpF(370f, 236f, heaviness(m))
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.padding(horizontal = 14.dp).fillMaxWidth().height(roomH.dp).clip(RoundedCornerShape(32.dp))) {
                    Room(m, Modifier.fillMaxSize())
                    if (m.step == 1) TryPlant(m, 120.dp, Modifier.align(Alignment.BottomEnd).offset(x = (-34).dp, y = 30.dp))
                    else if (m.t > 9.6f) TryPlant(ObM(12f), 120.dp, Modifier.align(Alignment.BottomEnd).offset(x = (-34).dp, y = 30.dp))
                    Pan(m, (roomH * 0.86f).dp, Modifier.align(Alignment.BottomCenter).offset(x = (-30).dp, y = (roomH * 0.11f).dp))
                }
                Column(Modifier.fillMaxWidth().weight(1f).padding(horizontal = 24.dp)) {
                    Spacer(Modifier.height(18.dp))
                    Box(Modifier.fillMaxWidth().height(86.dp)) { Swap(m, Modifier.fillMaxSize(), dx = 30.dp) { s -> ObTitle(m, st, s, size = 24) } }
                    Box(Modifier.fillMaxWidth().weight(1f)) { Swap(m, Modifier.fillMaxSize()) { s -> ObBody(m, s, st, Modifier.fillMaxSize(), plant = false) } }
                    Box(Modifier.fillMaxWidth().height(54.dp)) { Swap(m, Modifier.fillMaxSize(), dx = 0.dp) { s -> ObGo(m, s, st) } }
                    Spacer(Modifier.height(28.dp))
                }
            }
            Confetti(m)
        }
    }
}

@Composable
private fun Room(m: ObM, modifier: Modifier) {
    val min = roomMinute(m)
    Canvas(modifier) {
        val (skyTop, skyBottom) = skyAt(min)
        val nightK = nightness(min)
        val wall = lerpC(dayNight(Color(0xFFF3E3CF), Color(0xFF2A2430)), Color(0xFF1E1B2A), nightK * 0.7f)
        drawRect(wall)
        val floorY = size.height * 0.74f
        drawRect(lerpC(Color(0xFFC79A6B), Color(0xFF4A3828), nightK * 0.8f), Offset(0f, floorY), Size(size.width, size.height - floorY))
        for (k in 1..5) drawLine(Color.Black.copy(alpha = 0.06f), Offset(0f, floorY + k * 12.dp.toPx()), Offset(size.width, floorY + k * 12.dp.toPx()), 1.dp.toPx())
        // The round window.
        val wc = Offset(size.width * 0.24f, size.height * 0.33f)
        val wr = size.height * 0.19f
        drawCircle(lerpC(Color(0xFF8C6A4A), Color(0xFF3E2F24), nightK), wr + 7.dp.toPx(), wc)
        drawCircle(Brush.verticalGradient(listOf(skyTop, skyBottom), wc.y - wr, wc.y + wr), wr, wc)
        val dayF = ((min % 1440f) - 360f) / (1140f - 360f)
        if (nightK < 0.6f && dayF in 0f..1f) drawCircle(Color(0xFFFFE9A8), wr * 0.24f, Offset(wc.x - wr * 0.5f + wr * dayF, wc.y + wr * 0.45f - wr * 0.8f * sin(Math.PI.toFloat() * dayF)))
        if (nightK > 0.4f) moon(Offset(wc.x + wr * 0.3f, wc.y - wr * 0.3f), wr * 0.2f, Color(0xFFF3EFD8).copy(alpha = nightK), skyTop)
        drawLine(lerpC(Color(0xFF8C6A4A), Color(0xFF3E2F24), nightK), Offset(wc.x - wr, wc.y), Offset(wc.x + wr, wc.y), 3.dp.toPx())
        drawLine(lerpC(Color(0xFF8C6A4A), Color(0xFF3E2F24), nightK), Offset(wc.x, wc.y - wr), Offset(wc.x, wc.y + wr), 3.dp.toPx())
        // Props, each from its step on.
        val shelfY = size.height * 0.30f
        drawRoundRect(Color(0xFF8C6A4A).copy(alpha = 0.8f), Offset(size.width * 0.62f, shelfY), Size(size.width * 0.3f, 6.dp.toPx()), CornerRadius(3f))
        if (m.t > 19.3f) alarmClock(Offset(size.width * 0.70f, shelfY), 15.dp.toPx(), m.t)
        if (m.maths) {
            val a = m.mathsIn
            drawRoundRect(Color(0xFF4F7FB0).copy(alpha = a), Offset(size.width * 0.80f, shelfY - 26.dp.toPx()), Size(9.dp.toPx(), 26.dp.toPx()), CornerRadius(2f))
            drawRoundRect(Color(0xFFE0675C).copy(alpha = a), Offset(size.width * 0.84f, shelfY - 22.dp.toPx()), Size(8.dp.toPx(), 22.dp.toPx()), CornerRadius(2f))
            drawRoundRect(Color(0xFFE5B84B).copy(alpha = a), Offset(size.width * 0.875f, shelfY - 24.dp.toPx()), Size(8.dp.toPx(), 24.dp.toPx()), CornerRadius(2f))
        }
        if (m.t > 30.0f) {
            val a = m.p(30.0f, 30.5f)
            drawRoundRect(Color(0xFF3FB98A).copy(alpha = 0.7f * a), Offset(size.width * 0.16f, floorY + size.height * 0.12f), Size(size.width * 0.5f, size.height * 0.07f), CornerRadius(8.dp.toPx()))
        }
        if (m.perms > 0) {
            val c = Offset(size.width * 0.53f, size.height * 0.14f)
            val glow = 0.4f + 0.15f * m.perms
            drawLine(Color.Black.copy(alpha = 0.3f), Offset(c.x, 0f), Offset(c.x, c.y - 14.dp.toPx()), 1.dp.toPx())
            drawCircle(Brush.radialGradient(listOf(Color(0xFFFFB25A).copy(alpha = glow), Color.Transparent), c, 60.dp.toPx()), 60.dp.toPx(), c)
            drawOval(Color(0xFFE0703A), Offset(c.x - 11.dp.toPx(), c.y - 14.dp.toPx()), Size(22.dp.toPx(), 28.dp.toPx()))
        }
        // The night's dark over everything.
        drawRect(Color(0xFF0A0F25).copy(alpha = 0.22f * nightK))
    }
}

/** 0 by day, 1 at night, eased through dusk and dawn. */
internal fun nightness(min: Float): Float {
    val d = ((min % 1440f) + 1440f) % 1440f
    return when {
        d < 330f -> 1f
        d < 420f -> 1f - (d - 330f) / 90f
        d < 1110f -> 0f
        d < 1230f -> (d - 1110f) / 120f
        else -> 1f
    }
}

private fun DrawScope.alarmClock(base: Offset, r: Float, t: Float) {
    val c = Offset(base.x, base.y - r)
    val ring = if (t in 19.3f..20.4f) sin(t * 60f) * 0.12f else 0f
    rotate(ring * 57f, c) {
        drawCircle(Color(0xFFE0675C), r, c)
        drawCircle(Color(0xFFFFF6EA), r * 0.78f, c)
        drawLine(Color(0xFF2A241D), c, c + Offset(0f, -r * 0.55f), 1.6.dp.toPx(), cap = StrokeCap.Round)
        drawLine(Color(0xFF2A241D), c, c + Offset(r * 0.4f, 0f), 1.6.dp.toPx(), cap = StrokeCap.Round)
        drawCircle(Color(0xFFE0675C), r * 0.32f, c + Offset(-r * 0.7f, -r * 0.8f))
        drawCircle(Color(0xFFE0675C), r * 0.32f, c + Offset(r * 0.7f, -r * 0.8f))
    }
}


// ---------------------------------------------------------------- 5 · straight in

/**
 * 5 · Straight in (Things, Notion, Forest): no wall of questions. You land on your home at once, Pan on its hill, and
 * a sheet with the set-up as a checklist (six steps, ticked as you go) rises over it; when it's done the sheet goes
 * and the bamboo you grew is planted next to Pan.
 */
@Composable
internal fun ObStraightIn(t: Float) {
    val m = ObM(t)
    val st = ObStyle(
        ink = dayNight(Color(0xFF1E2A26), Color(0xFFE5EEEA)), accent = Emerald,
        card = dayNight(Color(0xFFF1F5F2), Color(0xFF1D2824)),
    )
    val sheetBg = dayNight(Color(0xFFFFFFFF), Color(0xFF121A17))
    ObFrame(m) {
        Box(Modifier.fillMaxSize()) {
            Home(m, Modifier.fillMaxSize())
            // The sheet: up after "Hi, Pan", down after "Start".
            val up = obOut(m.p(5.2f, 5.9f)) * (1f - obOut(m.p(48.8f, 49.5f)))
            val sheetH = lerpF(560f, 650f, heaviness(m))
            // Pan: on the home's hill, then peeking over the sheet's edge, then back on the hill.
            val conf = LocalConfiguration.current
            val H = conf.screenHeightDp.toFloat()
            val panY = lerpF(H * 0.50f, H - sheetH - 34f, up)
            val panX = lerpF(0f, 108f, up)
            Pan(m, lerpF(300f, 190f, up).dp, Modifier.align(Alignment.TopCenter).offset(x = panX.dp, y = (panY - lerpF(150f, 95f, up)).dp))
            // Pan's bubble on the home.
            val homeWords = 1f - up
            if (homeWords > 0.01f) {
                Column(Modifier.align(Alignment.TopCenter).padding(top = 120.dp).graphicsLayer { alpha = homeWords }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Bubble(dayNight(Color(0xFFFFFFFF), Color(0xFF1A2420)), tailUp = false) { ObTitle(m, st, if (m.step >= 7) 7 else 0, size = 22) }
                }
                if (m.step == 0) ObGo(m, 0, st, Modifier.align(Alignment.BottomCenter).padding(horizontal = 24.dp).padding(bottom = 36.dp))
            }
            if (up > 0f) {
                Column(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(sheetH.dp)
                        .graphicsLayer { translationY = (1f - up) * sheetH.dp.toPx() }
                        .clip(RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)).background(sheetBg)
                        .padding(horizontal = 22.dp),
                ) {
                    Spacer(Modifier.height(18.dp))
                    Checklist(m, st)
                    Spacer(Modifier.height(16.dp))
                    Box(Modifier.fillMaxWidth().height(80.dp)) { Swap(m, Modifier.fillMaxSize(), dx = 30.dp) { s -> ObTitle(m, st, s.coerceIn(1, 6), size = 22, align = TextAlign.Start) } }
                    Box(Modifier.fillMaxWidth().weight(1f)) { Swap(m, Modifier.fillMaxSize()) { s -> ObBody(m, s.coerceIn(1, 6), st, Modifier.fillMaxSize()) } }
                    Box(Modifier.fillMaxWidth().height(54.dp)) { Swap(m, Modifier.fillMaxSize(), dx = 0.dp) { s -> ObGo(m, s.coerceIn(1, 6), st) } }
                    Spacer(Modifier.height(28.dp))
                }
            }
            Confetti(m)
        }
    }
}

/** The set-up's six steps as ticks, the one you're on ringed. */
@Composable
private fun Checklist(m: ObM, st: ObStyle) {
    val names = listOf("Try", "Day", "Block", "Mornings", "Phone", "Promise")
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        names.forEachIndexed { i, s ->
            val k = i + 1
            val done = m.step > k || (k == 6 && m.promised)
            val now = m.step == k
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier.size(30.dp).clip(CircleShape).background(if (done) st.accent else if (now) st.accent.copy(alpha = 0.16f) else st.card),
                    contentAlignment = Alignment.Center,
                ) {
                    if (done) Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(18.dp))
                    else T("$k", 13.sp, if (now) st.accent else st.soft, FontWeight.Medium)
                }
                Spacer(Modifier.height(4.dp))
                T(s, 11.sp, if (now) st.ink else st.soft)
            }
        }
    }
}

/** The home under the sheet: the sky at 7 pm, far hills, the grove's culms, Pan's hill, the bamboo you grew. */
@Composable
private fun Home(m: ObM, modifier: Modifier) {
    val night = com.riziuzi.bamboo.ui.AppLook.night
    Box(modifier) {
        Canvas(Modifier.fillMaxSize()) {
            val (top, bottom) = if (night) skyAt(1290f) else Color(0xFFBFE0EE) to Color(0xFFF2F1DC)
            drawRect(Brush.verticalGradient(listOf(top, bottom), 0f, size.height * 0.7f))
            if (!night) drawCircle(Brush.radialGradient(listOf(Color(0xFFFFF4C8), Color.Transparent), Offset(size.width * 0.78f, size.height * 0.16f), 120.dp.toPx()), 120.dp.toPx(), Offset(size.width * 0.78f, size.height * 0.16f))
            val hill = if (night) Color(0xFF16302A) else Color(0xFF8CC79A)
            val far = if (night) Color(0xFF1E3B40) else Color(0xFFC3E2C6)
            val p1 = Path().apply { moveTo(0f, size.height * 0.62f); quadraticTo(size.width * 0.3f, size.height * 0.52f, size.width * 0.62f, size.height * 0.6f); quadraticTo(size.width * 0.85f, size.height * 0.55f, size.width, size.height * 0.58f); lineTo(size.width, size.height); lineTo(0f, size.height); close() }
            drawPath(p1, far)
            val p2 = Path().apply { moveTo(0f, size.height * 0.72f); quadraticTo(size.width * 0.5f, size.height * 0.6f, size.width, size.height * 0.7f); lineTo(size.width, size.height); lineTo(0f, size.height); close() }
            drawPath(p2, hill)
            val c = if (night) Color(0xFF0E1F1B) else Color(0xFF4F9A62)
            culm(size.width * 0.08f, size.height * 0.3f, size.height * 0.74f, 7.dp.toPx(), c, lean = 10f)
            culm(size.width * 0.92f, size.height * 0.26f, size.height * 0.72f, 8.dp.toPx(), c, lean = -14f)
            if (night) { val s = Seed(3); repeat(40) { drawCircle(Color.White.copy(alpha = 0.3f + 0.5f * s.f()), 1.2f + s.f() * 1.6f, Offset(s.f() * size.width, s.f() * size.height * 0.45f)) } }
        }
        // The bamboo you grew, planted beside Pan once grown.
        if (m.t > 10.0f) TryPlant(ObM(12f), 110.dp, Modifier.align(Alignment.TopCenter).offset(x = (-110).dp, y = 330.dp).graphicsLayer { alpha = m.p(10f, 10.6f) })
    }
}

