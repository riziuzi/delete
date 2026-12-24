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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryFull
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SignalCellular4Bar
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.riziuzi.bamboo.R
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Round 19: the notifications, designed (your note: "create all the types of notification … and let's begin designing
 * it"). Eleven looks for the same moments, drawn as the phone shows them: by day the shade pulled down at 2:55 pm with
 * the check-in, the focus block and History in 5 minutes; by night the lock screen at 10:42 pm with the night's sleep and
 * the night check. Look 0 is as the app is now; 1–5 come from UI design, 6–10 from art. Everything a look draws fits
 * an Android notification (a custom view under the usual header: pictures, text, a chronometer, a bar).
 */
internal object Nt {
    val NAMES = listOf("now", "glyphs", "live", "strip", "number", "plant", "hiroshige", "martin", "enso", "klee", "akari")
    val Maths = Color(0xFF6E7FE0)
    val History = Color(0xFFDA9440)
    val Gold = Color(0xFFF2B85C)
    val Red = Color(0xFFD0604F)
    /** The focus block: 40% done (session 2 of 4, 60% through it). */
    const val PROG = 0.4f
}

internal enum class NtM { FOCUS, CHECK, SOON, SLEEP, NIGHT }

private class NtPal(val night: Boolean) {
    val card = if (night) Color(0xFF181B1A) else Color(0xFFFDFEFD)
    val ink = if (night) Color(0xFFE8EEEB) else Color(0xFF1B2420)
    val soft = if (night) Color(0xFF97A39E) else Color(0xFF5F6B66)
    val faint = if (night) Color(0xFF2E3533) else Color(0xFFE4EAE6)
    val green = if (night) Color(0xFF3FBF8F) else Color(0xFF2E9E74)
}

private val LocalNt = staticCompositionLocalOf { NtPal(false) }
private val Cormorant = FontFamily(Font(R.font.cormorant_italic_500, FontWeight.Medium, FontStyle.Italic))

/** One phone screen of look [look]: the shade by day, the lock screen by night. */
@Composable
internal fun NotifyPhone(look: Int, night: Boolean) {
    CompositionLocalProvider(LocalNt provides NtPal(night)) {
        if (night) NtLock(look) else NtShade(look)
    }
}

// ------------------------------------------------------------------ the phone around them

@Composable
private fun NtShade(look: Int) {
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFFE2EAE4), Color(0xFFD3DDD6))))) {
        Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
            NtStatus("2:55", if (look == 2) "24m" else null, night = false)
            Spacer(Modifier.height(10.dp))
            NtTiles()
            Spacer(Modifier.height(16.dp))
            // As now, the 5-minutes-before note is off (round 3), so the shade has only two.
            val ms = if (look == 0) listOf(NtM.CHECK, NtM.FOCUS) else listOf(NtM.CHECK, NtM.FOCUS, NtM.SOON)
            ms.forEachIndexed { i, m ->
                NtCard(look, m, top = i == 0, bottom = i == ms.lastIndex)
                Spacer(Modifier.height(3.dp))
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                NtPill("Manage")
                NtPill("Clear all")
            }
        }
    }
}

@Composable
private fun NtLock(look: Int) {
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
            NtStatus("", if (look == 2) "7h48" else null, night = true)
            Spacer(Modifier.height(46.dp))
            Text(
                "10:42", fontSize = 92.sp, fontWeight = FontWeight.Light, color = Color(0xFFE9EEEC), letterSpacing = (-3).sp,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
            Text("Thu, 24 Dec", fontSize = 15.sp, color = Color(0xFFAEB9B4), modifier = Modifier.align(Alignment.CenterHorizontally))
            Spacer(Modifier.height(64.dp))
            NtCard(look, NtM.SLEEP, top = true, bottom = false)
            Spacer(Modifier.height(3.dp))
            NtCard(look, NtM.NIGHT, top = false, bottom = true)
        }
        Row(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 30.dp, vertical = 30.dp),
            horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(52.dp).clip(CircleShape).background(Color(0xFF1C201F)), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.FlashlightOn, null, tint = Color(0xFFC9D2CE), modifier = Modifier.size(22.dp))
            }
            Icon(Icons.Rounded.Lock, null, tint = Color(0xFF8E9994), modifier = Modifier.size(20.dp))
            Box(Modifier.size(52.dp).clip(CircleShape).background(Color(0xFF1C201F)), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.PhotoCamera, null, tint = Color(0xFFC9D2CE), modifier = Modifier.size(22.dp))
            }
        }
    }
}

@Composable
private fun NtStatus(time: String, chip: String?, night: Boolean) {
    val c = if (night) Color(0xFFDDE4E1) else Color(0xFF1F2925)
    Row(Modifier.fillMaxWidth().height(34.dp).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        if (time.isNotEmpty()) Text(time, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = c)
        if (chip != null) {
            // Android 16's Live Update chip: the block's time left, in the status bar.
            Spacer(Modifier.width(8.dp))
            Row(
                Modifier.clip(RoundedCornerShape(50)).background(if (night) Color(0xFF2B3F63) else Color(0xFF2E9E74)).padding(horizontal = 8.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(if (night) Icons.Rounded.Bedtime else Icons.Rounded.Timer, null, tint = Color.White, modifier = Modifier.size(12.dp))
                Spacer(Modifier.width(3.dp))
                Text(chip, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color.White)
            }
        }
        Spacer(Modifier.weight(1f))
        Icon(Icons.Rounded.Wifi, null, tint = c, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(4.dp))
        Icon(Icons.Rounded.SignalCellular4Bar, null, tint = c, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(4.dp))
        Icon(Icons.Rounded.BatteryFull, null, tint = c, modifier = Modifier.size(15.dp).rotate(90f))
    }
}

@Composable
private fun NtTiles() {
    @Composable
    fun tile(icon: ImageVector, label: String, on: Boolean, modifier: Modifier) {
        Row(
            modifier.height(60.dp).clip(RoundedCornerShape(22.dp)).background(if (on) Color(0xFF2F6B55) else Color(0xFFF1F5F2)).padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, null, tint = if (on) Color.White else Color(0xFF2A3430), modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Text(label, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = if (on) Color.White else Color(0xFF2A3430))
        }
    }
    Column {
        Row(Modifier.fillMaxWidth()) {
            tile(Icons.Rounded.Wifi, "Internet", true, Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            tile(Icons.Rounded.Bluetooth, "Bluetooth", false, Modifier.weight(1f))
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth()) {
            tile(Icons.Rounded.DoNotDisturbOn, "Do Not Disturb", false, Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            tile(Icons.Rounded.FlashlightOn, "Flashlight", false, Modifier.weight(1f))
        }
        Spacer(Modifier.height(12.dp))
        Box(Modifier.fillMaxWidth().height(40.dp).clip(RoundedCornerShape(20.dp)).background(Color(0xFFF1F5F2))) {
            Box(Modifier.fillMaxWidth(0.62f).height(40.dp).clip(RoundedCornerShape(20.dp)).background(Color(0xFF2F6B55)))
        }
    }
}

@Composable
private fun NtPill(text: String) {
    Text(
        text, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Color(0xFF26302C),
        modifier = Modifier.clip(RoundedCornerShape(50)).background(Color(0xFFF1F5F2)).padding(horizontal = 16.dp, vertical = 9.dp),
    )
}

private fun accentOf(look: Int) = when (look) {
    6 -> Color(0xFF1F4E79)
    7 -> Color(0xFFA9997F)
    8 -> Color(0xFF2B2B2B)
    9 -> Color(0xFFC2563B)
    10 -> Color(0xFFD99A3E)
    else -> Color(0xFF2E9E74)
}

/** One notification: the usual header (the app's mark, Bamboo, when) and the look's own body. */
@Composable
private fun NtCard(look: Int, m: NtM, top: Boolean, bottom: Boolean) {
    val p = LocalNt.current
    val big = 26.dp
    val small = 6.dp
    val shape = RoundedCornerShape(if (top) big else small, if (top) big else small, if (bottom) big else small, if (bottom) big else small)
    Column(Modifier.fillMaxWidth().clip(shape).background(p.card).padding(start = 16.dp, end = 14.dp, top = 12.dp, bottom = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val a = if (p.night && look == 8) Color(0xFFDADADA) else accentOf(look)
            Box(Modifier.size(20.dp).clip(CircleShape).background(a), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Spa, null, tint = if (p.night && look == 8) Color.Black else Color.White, modifier = Modifier.size(12.dp))
            }
            Spacer(Modifier.width(8.dp))
            val whenText = when (m) {
                NtM.CHECK -> "now"
                NtM.SOON -> "2:55 PM"
                NtM.NIGHT -> "10:30 PM"
                else -> null
            }
            Text("Bamboo" + (whenText?.let { " · $it" } ?: ""), fontSize = 12.sp, color = p.soft)
            Spacer(Modifier.weight(1f))
            Icon(Icons.Rounded.ExpandMore, null, tint = p.soft, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.height(8.dp))
        when (look) {
            0 -> NowBody(m)
            1 -> GlyphBody(m)
            2 -> LiveBody(m)
            3 -> StripBody(m)
            4 -> NumberBody(m)
            5 -> PlantBody(m)
            6 -> PrintBody(m)
            7 -> MartinBody(m)
            8 -> EnsoBody(m)
            9 -> KleeBody(m)
            else -> AkariBody(m)
        }
    }
}

// ------------------------------------------------------------------ small shared parts

@Composable
private fun Title(text: String, color: Color = LocalNt.current.ink, size: TextUnit = 15.sp) =
    Text(text, fontSize = size, fontWeight = FontWeight.Medium, color = color)

@Composable
private fun Line(text: String, color: Color = LocalNt.current.soft) = Text(text, fontSize = 13.sp, color = color)

@Composable
private fun Glyph(icon: ImageVector, tint: Color = LocalNt.current.ink, size: Dp = 18.dp) =
    Icon(icon, null, tint = tint, modifier = Modifier.size(size))

/** A round symbol button: ✓, ✕, the mic. */
@Composable
private fun RoundBtn(icon: ImageVector, bg: Color, fg: Color, size: Dp = 38.dp, ring: Color? = null) {
    Box(
        Modifier.size(size).clip(CircleShape).background(bg).let { if (ring != null) it.border(1.5.dp, ring, CircleShape) else it },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = fg, modifier = Modifier.size(size * 0.5f)) }
}

/** The night check's ✓ and ✕, in a look's colours. */
@Composable
private fun YesNo(yes: Color, no: Color, filled: Boolean = true) {
    val p = LocalNt.current
    Row {
        if (filled) {
            RoundBtn(Icons.Rounded.Check, yes, Color.White)
            Spacer(Modifier.width(10.dp))
            RoundBtn(Icons.Rounded.Close, no, Color.White)
        } else {
            RoundBtn(Icons.Rounded.Check, Color.Transparent, yes, ring = yes)
            Spacer(Modifier.width(10.dp))
            RoundBtn(Icons.Rounded.Close, Color.Transparent, if (p.night) p.soft else no, ring = if (p.night) p.soft else no)
        }
    }
}

@Composable
private fun Bubble(icon: ImageVector?, text: String?, tint: Color, dot: Color? = null) {
    Row(
        Modifier.height(30.dp).clip(RoundedCornerShape(50)).background(tint.copy(alpha = 0.14f)).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(icon, null, tint = tint, modifier = Modifier.size(16.dp))
        if (dot != null) Box(Modifier.padding(start = 2.dp, bottom = 10.dp).size(6.dp).clip(CircleShape).background(dot))
        if (icon != null && text != null) Spacer(Modifier.width(5.dp))
        if (text != null) Text(text, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = tint)
    }
}

/** Sessions as dots: [done] filled, the one running ringed. */
@Composable
private fun Dots(n: Int, done: Int, tint: Color, running: Boolean = true) {
    val p = LocalNt.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        repeat(n) { i ->
            Box(
                Modifier.padding(end = 5.dp).size(8.dp).clip(CircleShape)
                    .background(if (i < done) tint else Color.Transparent)
                    .border(1.5.dp, if (i < done || (running && i == done)) tint else p.faint, CircleShape),
            )
        }
    }
}

// ------------------------------------------------------------------ 0 · as now

@Composable
private fun NowBody(m: NtM) {
    val p = LocalNt.current
    when (m) {
        NtM.CHECK -> Column { Title("Check-in · 2 of 4"); Line("What did you work on?") }
        NtM.FOCUS -> Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Glyph(Icons.Rounded.Timer)
                Spacer(Modifier.width(6.dp))
                Title("24:13", size = 16.sp)
                Spacer(Modifier.width(18.dp))
                Glyph(Icons.Rounded.Mic)
                Spacer(Modifier.width(14.dp))
                Glyph(Icons.Rounded.Videocam)
                Box(Modifier.padding(start = 2.dp, bottom = 10.dp).size(6.dp).clip(CircleShape).background(p.green))
            }
            Spacer(Modifier.height(8.dp))
            Bar(0.25f, p.green, p.faint, 3.dp)
        }
        NtM.SOON -> Column { Title("History at 3:00 PM"); Line("Starts by itself in 5 minutes · 1 h 30, a check-in every 30 minutes.") }
        NtM.SLEEP -> Column {
            Title("Sleep"); Line("Phone face-down until 6:30 AM")
            Spacer(Modifier.height(8.dp))
            Text("End sleep", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = p.green)
        }
        NtM.NIGHT -> Column {
            Title("☾  ●●●"); Line("9:30–10 AM  ·  2:30–3 PM  ·  4–4:30 PM")
            Spacer(Modifier.height(8.dp))
            Row {
                listOf("✓", "✕", "☾").forEach { Text(it, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = p.green, modifier = Modifier.padding(end = 28.dp)) }
            }
        }
    }
}

@Composable
private fun Bar(k: Float, on: Color, off: Color, h: Dp) {
    Box(Modifier.fillMaxWidth().height(h).clip(RoundedCornerShape(50)).background(off)) {
        Box(Modifier.fillMaxWidth(k).height(h).clip(RoundedCornerShape(50)).background(on))
    }
}

// ------------------------------------------------------------------ 1 · glyphs (symbols in bubbles)

@Composable
private fun GlyphBody(m: NtM) {
    val p = LocalNt.current
    when (m) {
        NtM.CHECK -> Row(verticalAlignment = Alignment.CenterVertically) {
            RoundBtn(Icons.Rounded.Mic, Nt.Maths, Color.White, 46.dp)
            Spacer(Modifier.width(14.dp))
            Dots(4, 1, Nt.Maths)
            Spacer(Modifier.weight(1f))
            RoundBtn(Icons.Rounded.Keyboard, p.faint, p.ink)
        }
        NtM.FOCUS -> Row(verticalAlignment = Alignment.CenterVertically) {
            Bubble(Icons.Rounded.Timer, "24:13", Nt.Maths)
            Spacer(Modifier.width(6.dp))
            Bubble(Icons.Rounded.Mic, null, p.green)
            Spacer(Modifier.width(6.dp))
            Bubble(Icons.Rounded.Videocam, null, p.green, dot = p.green)
            Spacer(Modifier.weight(1f))
            Row {
                repeat(4) { i ->
                    Box(Modifier.padding(start = 3.dp).width(14.dp).height(6.dp).clip(RoundedCornerShape(50)).background(p.faint)) {
                        val f = when { i < 1 -> 1f; i == 1 -> 0.6f; else -> 0f }
                        Box(Modifier.fillMaxWidth(f).height(6.dp).background(Nt.Maths))
                    }
                }
            }
        }
        NtM.SOON -> Row(verticalAlignment = Alignment.CenterVertically) {
            Bubble(Icons.Rounded.PlayArrow, "5′", Nt.History)
            Spacer(Modifier.width(10.dp))
            Title("History")
            Spacer(Modifier.weight(1f))
            Bubble(null, "3:00", p.soft)
        }
        NtM.SLEEP -> Row(verticalAlignment = Alignment.CenterVertically) {
            Bubble(Icons.Rounded.Bedtime, "6:30", Color(0xFF8FA6E8))
            Spacer(Modifier.width(6.dp))
            Bubble(Icons.Rounded.FitnessCenter, "30", Color(0xFF8FA6E8))
            Spacer(Modifier.weight(1f))
            RoundBtn(Icons.Rounded.Close, p.faint, p.soft, 34.dp)
        }
        NtM.NIGHT -> Row(verticalAlignment = Alignment.CenterVertically) {
            Bubble(Icons.Rounded.NightsStay, null, Color(0xFF8FA6E8))
            Spacer(Modifier.width(8.dp))
            repeat(3) { Box(Modifier.padding(end = 6.dp).size(10.dp).clip(CircleShape).background(Nt.Red)) }
            Spacer(Modifier.weight(1f))
            YesNo(p.green, Nt.Red)
        }
    }
}

// ------------------------------------------------------------------ 2 · Android 16 Live Update (ProgressStyle)

@Composable
private fun LiveBody(m: NtM) {
    val p = LocalNt.current
    when (m) {
        NtM.CHECK -> Column {
            Title("Check-in · 2 of 4"); Line("What did you work on?")
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier.fillMaxWidth().height(42.dp).clip(RoundedCornerShape(50)).background(Nt.Maths),
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
            ) {
                Glyph(Icons.Rounded.Mic, Color.White)
                Spacer(Modifier.width(8.dp))
                Text("Speak", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Color.White)
            }
        }
        NtM.FOCUS -> Column {
            Row(verticalAlignment = Alignment.Bottom) { Title("Maths"); Spacer(Modifier.width(6.dp)); Line("24 min left") }
            Spacer(Modifier.height(12.dp))
            Segments(4, Nt.PROG, Nt.Maths, p.faint, tracker = Icons.Rounded.Spa)
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth()) { Line("2:30"); Spacer(Modifier.weight(1f)); Line("4:30") }
        }
        NtM.SOON -> Column {
            Row(verticalAlignment = Alignment.Bottom) { Title("History at 3:00"); Spacer(Modifier.width(6.dp)); Line("in 5 min") }
            Spacer(Modifier.height(12.dp))
            Segments(1, 0f, Nt.History, p.faint, tracker = Icons.Rounded.PlayArrow, wait = 0.8f)
        }
        NtM.SLEEP -> Column {
            Row(verticalAlignment = Alignment.Bottom) { Title("Night sleep"); Spacer(Modifier.width(6.dp)); Line("wake 6:30 · 30 push-ups") }
            Spacer(Modifier.height(12.dp))
            Segments(2, 0.02f, Color(0xFF7F95DD), p.faint, tracker = Icons.Rounded.Bedtime, firstShare = 0.05f)
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth()) { Line("10:40"); Spacer(Modifier.weight(1f)); Line("6:30") }
        }
        NtM.NIGHT -> Column {
            Title("3 half hours to settle"); Line("9:30–10 AM · 2:30–3 PM · 4–4:30 PM")
            Spacer(Modifier.height(8.dp))
            Row {
                listOf("✓  Worked", "✕  Didn't", "Open").forEach {
                    Text(it, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = p.green, modifier = Modifier.padding(end = 22.dp))
                }
            }
        }
    }
}

/** Android 16's ProgressStyle: a bar in [n] segments with a point at each join, and a tracker icon riding on it. */
@Composable
private fun Segments(n: Int, k: Float, on: Color, off: Color, tracker: ImageVector, wait: Float = 0f, firstShare: Float = 0f) {
    val p = LocalNt.current
    Box(Modifier.fillMaxWidth().height(22.dp)) {
        Canvas(Modifier.fillMaxSize()) {
            val y = size.height / 2
            val h = 6.dp.toPx()
            val gap = 4.dp.toPx()
            val shares = if (firstShare > 0f) listOf(firstShare, 1f - firstShare) else List(n) { 1f / n }
            var x0 = 0f
            shares.forEachIndexed { i, s ->
                val w = size.width * s - if (i < shares.lastIndex) gap else 0f
                drawRoundRect(off, Offset(x0, y - h / 2), Size(w, h), CornerRadius(h / 2))
                val doneTo = (size.width * k).coerceIn(x0, x0 + w)
                if (doneTo > x0) drawRoundRect(if (firstShare > 0f && i == 0) on.copy(alpha = 0.45f) else on, Offset(x0, y - h / 2), Size(doneTo - x0, h), CornerRadius(h / 2))
                if (wait > 0f) drawRoundRect(on.copy(alpha = 0.35f), Offset(x0, y - h / 2), Size(w * wait, h), CornerRadius(h / 2))
                x0 += w + gap
                if (i < shares.lastIndex) drawCircle(if (size.width * k >= x0 - gap) on else off, 4.dp.toPx(), Offset(x0 - gap / 2, y))
            }
        }
        val at = if (wait > 0f) wait else k
        Box(Modifier.fillMaxWidth(at.coerceIn(0.04f, 1f)).height(22.dp)) {
            Box(Modifier.align(Alignment.CenterEnd).size(22.dp).clip(CircleShape).background(on), contentAlignment = Alignment.Center) {
                Icon(tracker, null, tint = if (p.night) Color.Black else Color.White, modifier = Modifier.size(13.dp))
            }
        }
    }
}

// ------------------------------------------------------------------ 3 · lantern strip (the day's arc, small)

/** Today's lanterns along a shallow arc: [lit] done, [now] the one burning, [ring] ones waiting. */
private fun DrawScope.lanternStrip(night: Boolean, done: Int, now: Int?, ring: Set<Int> = emptySet(), next: Int? = null, moon: Boolean = false) {
    val xs = listOf(0.08f, 0.26f, 0.46f, 0.64f, 0.86f)
    val arcY = { x: Float -> size.height * (0.38f - 0.26f * sin(PI.toFloat() * x)) }
    val path = Path().apply {
        moveTo(0f, arcY(0f))
        for (i in 1..40) { val x = i / 40f; lineTo(size.width * x, arcY(x)) }
    }
    drawPath(path, if (night) Color(0xFF3A4240) else Color(0xFFCCD5D0), style = Stroke(1.5.dp.toPx()))
    val lw = 11.dp.toPx()
    val lh = 15.dp.toPx()
    xs.forEachIndexed { i, x ->
        val cx = size.width * x
        val top = arcY(x) + 6.dp.toPx()
        drawLine(if (night) Color(0xFF4A5350) else Color(0xFFB9C4BE), Offset(cx, arcY(x)), Offset(cx, top), 1.dp.toPx())
        val r = Rect(cx - lw / 2, top, cx + lw / 2, top + lh)
        val glow = i == now
        if (glow) drawCircle(Brush.radialGradient(listOf(Nt.Gold.copy(alpha = 0.55f), Color.Transparent), Offset(cx, r.center.y), lh * 1.6f), lh * 1.6f, Offset(cx, r.center.y))
        val fill = when {
            i < done -> if (night) Color(0xFF8C6A2E) else Color(0xFFF0C26A)
            glow -> Nt.Gold
            else -> Color.Transparent
        }
        drawRoundRect(fill, r.topLeft, r.size, CornerRadius(4.dp.toPx()))
        drawRoundRect(
            if (i in ring) Nt.Red else if (fill == Color.Transparent) (if (night) Color(0xFF59625F) else Color(0xFFA9B5AF)) else fill,
            r.topLeft, r.size, CornerRadius(4.dp.toPx()), style = Stroke((if (i in ring || i == next) 2.dp else 1.2.dp).toPx()),
        )
        if (i == next) drawCircle(Nt.History, lh * 0.95f, r.center, style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 5f))))
    }
    if (moon) drawCircle(Color(0xFFF3EFD8), 7.dp.toPx(), Offset(size.width * 0.97f, size.height * 0.2f))
}

@Composable
private fun StripBody(m: NtM) {
    val p = LocalNt.current
    when (m) {
        NtM.CHECK -> Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize().rotate(8f)) {
                    drawCircle(Brush.radialGradient(listOf(Nt.Gold.copy(alpha = 0.5f), Color.Transparent)), size.minDimension / 2)
                    drawLine(p.soft, Offset(size.width / 2, 0f), Offset(size.width / 2, size.height * 0.2f), 1.dp.toPx())
                    drawRoundRect(Nt.Gold, Offset(size.width * 0.3f, size.height * 0.2f), Size(size.width * 0.4f, size.height * 0.6f), CornerRadius(6.dp.toPx()))
                }
                Glyph(Icons.Rounded.Mic, Color(0xFF6A4A12), 16.dp)
            }
            Spacer(Modifier.width(12.dp))
            Dots(4, 1, Nt.Gold)
            Spacer(Modifier.weight(1f))
            RoundBtn(Icons.Rounded.Mic, Nt.Gold, Color(0xFF4A3410))
        }
        NtM.FOCUS -> Column {
            Box(Modifier.fillMaxWidth().height(52.dp)) {
                Canvas(Modifier.fillMaxSize()) { lanternStrip(p.night, done = 1, now = 1) }
                Text("24:13", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = p.ink, modifier = Modifier.padding(start = 118.dp, top = 26.dp))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Title("Maths", size = 14.sp); Spacer(Modifier.weight(1f))
                Glyph(Icons.Rounded.Mic, p.soft, 15.dp); Spacer(Modifier.width(10.dp)); Glyph(Icons.Rounded.Videocam, p.soft, 15.dp)
            }
        }
        NtM.SOON -> Column {
            Box(Modifier.fillMaxWidth().height(52.dp)) {
                Canvas(Modifier.fillMaxSize()) { lanternStrip(p.night, done = 2, now = null, next = 2) }
                Text("5′", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Nt.History, modifier = Modifier.padding(start = 196.dp, top = 6.dp))
            }
            Title("History · 3:00", size = 14.sp)
        }
        NtM.SLEEP -> Column {
            Box(Modifier.fillMaxWidth().height(52.dp)) {
                Canvas(Modifier.fillMaxSize()) { lanternStrip(true, done = 4, now = 4, moon = true) }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Glyph(Icons.Rounded.Bedtime, Color(0xFF8FA6E8), 15.dp); Spacer(Modifier.width(6.dp)); Title("6:30", size = 14.sp)
                Spacer(Modifier.width(14.dp)); Glyph(Icons.Rounded.FitnessCenter, p.soft, 15.dp); Spacer(Modifier.width(4.dp)); Line("30")
            }
        }
        NtM.NIGHT -> Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f).height(52.dp)) { Canvas(Modifier.fillMaxSize()) { lanternStrip(true, done = 5, now = null, ring = setOf(0, 2, 3)) } }
            Spacer(Modifier.width(10.dp))
            YesNo(p.green, Nt.Red)
        }
    }
}

// ------------------------------------------------------------------ 4 · one number

@Composable
private fun Big(n: String, unit: String = "", color: Color = LocalNt.current.ink) {
    Row(verticalAlignment = Alignment.Top) {
        Text(n, fontSize = 52.sp, fontWeight = FontWeight.Light, color = color, letterSpacing = (-1.5).sp, lineHeight = 54.sp)
        if (unit.isNotEmpty()) Text(unit, fontSize = 22.sp, fontWeight = FontWeight.Light, color = LocalNt.current.soft, modifier = Modifier.padding(top = 6.dp))
    }
}

@Composable
private fun NumberBody(m: NtM) {
    val p = LocalNt.current
    when (m) {
        NtM.CHECK -> Row(verticalAlignment = Alignment.CenterVertically) {
            Big("2", "/4")
            Spacer(Modifier.width(16.dp))
            Glyph(Icons.Rounded.Mic, Nt.Maths, 22.dp)
            Spacer(Modifier.weight(1f))
            RoundBtn(Icons.Rounded.Mic, Nt.Maths, Color.White, 50.dp)
        }
        NtM.FOCUS -> Row(verticalAlignment = Alignment.CenterVertically) {
            Big("24", "′")
            Spacer(Modifier.width(16.dp))
            Column {
                Title("Maths", Nt.Maths)
                Spacer(Modifier.height(6.dp))
                Dots(4, 1, Nt.Maths)
            }
            Spacer(Modifier.weight(1f))
            Column(horizontalAlignment = Alignment.End) {
                Glyph(Icons.Rounded.Mic, p.soft, 16.dp)
                Spacer(Modifier.height(8.dp))
                Glyph(Icons.Rounded.Videocam, p.soft, 16.dp)
            }
        }
        NtM.SOON -> Row(verticalAlignment = Alignment.CenterVertically) {
            Big("5", "′", Nt.History)
            Spacer(Modifier.width(16.dp))
            Column { Title("History"); Line("3:00 PM") }
        }
        NtM.SLEEP -> Row(verticalAlignment = Alignment.CenterVertically) {
            Big("6:30")
            Spacer(Modifier.width(16.dp))
            Column {
                Glyph(Icons.Rounded.Bedtime, Color(0xFF8FA6E8), 18.dp)
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) { Glyph(Icons.Rounded.FitnessCenter, p.soft, 15.dp); Spacer(Modifier.width(4.dp)); Line("30") }
            }
        }
        NtM.NIGHT -> Row(verticalAlignment = Alignment.CenterVertically) {
            Big("3")
            Spacer(Modifier.width(10.dp))
            Glyph(Icons.Rounded.NightsStay, Color(0xFF8FA6E8), 20.dp)
            Spacer(Modifier.weight(1f))
            YesNo(p.green, Nt.Red)
        }
    }
}

// ------------------------------------------------------------------ 5 · the growing plant

/** A bamboo shoot in a soft tile: [grown] sessions of stalk (a part grows), [seed] only a seed, [sleep] under a moon. */
@Composable
private fun PlantTile(grown: Float, seed: Boolean = false, sleep: Boolean = false, wave: Boolean = false, size: Dp = 56.dp) {
    val night = LocalNt.current.night || sleep
    Canvas(Modifier.size(size).clip(RoundedCornerShape(16.dp))) {
        drawRect(Brush.verticalGradient(if (night) listOf(Color(0xFF14233A), Color(0xFF0E1A16)) else listOf(Color(0xFFEAF6EE), Color(0xFFD5EEDC))))
        val ground = this.size.height * 0.82f
        drawOval(if (night) Color(0xFF2B2420) else Color(0xFF9C7A5B), Offset(this.size.width * 0.22f, ground - 4.dp.toPx()), Size(this.size.width * 0.56f, 9.dp.toPx()))
        if (sleep) drawCircle(Color(0xFFF3EFD8), 5.dp.toPx(), Offset(this.size.width * 0.78f, this.size.height * 0.22f))
        if (seed) {
            drawOval(Color(0xFFB98A5B), Offset(this.size.width * 0.44f, ground - 7.dp.toPx()), Size(7.dp.toPx(), 5.dp.toPx()))
            drawLine(Color(0xFF6CC17A), Offset(this.size.width * 0.5f, ground - 6.dp.toPx()), Offset(this.size.width * 0.53f, ground - 11.dp.toPx()), 2.dp.toPx(), StrokeCap.Round)
            return@Canvas
        }
        val seg = 9.dp.toPx()
        val x = this.size.width * 0.48f
        var y = ground - 2.dp.toPx()
        val full = grown.toInt()
        for (i in 0..full) {
            val h = seg * (if (i < full) 1f else grown - full)
            if (h <= 0.5f) break
            drawLine(if (night) Color(0xFF3F8F5A) else Color(0xFF5FA64A), Offset(x, y), Offset(x, y - h), 4.dp.toPx(), StrokeCap.Round)
            if (i < full) drawLine(if (night) Color(0xFF2E6E45) else Color(0xFF3F7F33), Offset(x - 3.dp.toPx(), y - h), Offset(x + 3.dp.toPx(), y - h), 1.5.dp.toPx())
            y -= h
        }
        val leaf = Path().apply { moveTo(x, y + 2.dp.toPx()); quadraticTo(x + 10.dp.toPx(), y - 4.dp.toPx(), x + 15.dp.toPx(), y + 1.dp.toPx()); quadraticTo(x + 8.dp.toPx(), y + 4.dp.toPx(), x, y + 2.dp.toPx()) }
        drawPath(leaf, if (night) Color(0xFF4E9E68) else Color(0xFF9BD67A))
        if (wave) for (r in 1..3) drawArc(Nt.Maths.copy(alpha = 0.9f - r * 0.22f), -40f, 80f, false, Offset(x + 2.dp.toPx() - r * 7.dp.toPx(), y - r * 7.dp.toPx()), Size(r * 14.dp.toPx(), r * 14.dp.toPx()), style = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round))
    }
}

@Composable
private fun PlantBody(m: NtM) {
    val p = LocalNt.current
    when (m) {
        NtM.CHECK -> Row(verticalAlignment = Alignment.CenterVertically) {
            PlantTile(1.6f, wave = true)
            Spacer(Modifier.width(14.dp))
            Dots(4, 1, p.green)
            Spacer(Modifier.weight(1f))
            RoundBtn(Icons.Rounded.Mic, p.green, Color.White, 44.dp)
        }
        NtM.FOCUS -> Row(verticalAlignment = Alignment.CenterVertically) {
            PlantTile(1.6f)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.Bottom) { Title("24:13", size = 18.sp); Spacer(Modifier.width(8.dp)); Line("Maths") }
                Spacer(Modifier.height(8.dp))
                Bar(Nt.PROG, p.green, p.faint, 4.dp)
            }
        }
        NtM.SOON -> Row(verticalAlignment = Alignment.CenterVertically) {
            PlantTile(0f, seed = true)
            Spacer(Modifier.width(14.dp))
            Column { Title("History"); Line("in 5′ · 3:00") }
        }
        NtM.SLEEP -> Row(verticalAlignment = Alignment.CenterVertically) {
            PlantTile(3f, sleep = true)
            Spacer(Modifier.width(14.dp))
            Column { Title("6:30", size = 18.sp); Row(verticalAlignment = Alignment.CenterVertically) { Glyph(Icons.Rounded.FitnessCenter, p.soft, 14.dp); Spacer(Modifier.width(4.dp)); Line("30") } }
        }
        NtM.NIGHT -> Row(verticalAlignment = Alignment.CenterVertically) {
            repeat(3) { Box(Modifier.padding(end = 6.dp)) { PlantTile(0f, seed = true, size = 38.dp) } }
            Spacer(Modifier.weight(1f))
            YesNo(p.green, Nt.Red)
        }
    }
}

// ------------------------------------------------------------------ 6 · Hiroshige: a print in a band

/**
 * After Hiroshige's prints: bokashi (the sky printed from one deep blue down to nothing), far hills, water, a culm of
 * bamboo, and the red cartouche that names the print, here holding the time. A boat crosses the water as the block runs.
 */
private fun DrawScope.print(sky: List<Color>, night: Boolean, boat: Float?, moon: Boolean = false, windows: Int = 0) {
    drawRect(Brush.verticalGradient(sky, endY = size.height * 0.62f))
    val hill = { y0: Float, amp: Float, c: Color ->
        val pth = Path().apply {
            moveTo(0f, size.height)
            for (i in 0..30) { val x = i / 30f; lineTo(size.width * x, size.height * y0 - amp * sin(x * 7f + y0 * 9f) - amp * 0.6f * sin(x * 17f)) }
            lineTo(size.width, size.height); close()
        }
        drawPath(pth, c)
    }
    hill(0.58f, 6.dp.toPx(), if (night) Color(0xFF26324A) else Color(0xFF9FB3B0))
    hill(0.7f, 4.dp.toPx(), if (night) Color(0xFF1B2638) else Color(0xFF6F8F7E))
    drawRect(if (night) Color(0xFF14203A) else Color(0xFF4F7FA6), Offset(0f, size.height * 0.8f), Size(size.width, size.height * 0.2f))
    for (i in 0..5) drawLine(if (night) Color(0xFF2A3B5E) else Color(0xFF86AACB), Offset(size.width * (0.1f + i * 0.15f), size.height * 0.88f), Offset(size.width * (0.16f + i * 0.15f), size.height * 0.88f), 1.dp.toPx())
    if (moon) drawCircle(Color(0xFFF3EAC8), 8.dp.toPx(), Offset(size.width * 0.62f, size.height * 0.26f))
    repeat(windows) { i ->
        val x = size.width * (0.38f + i * 0.12f)
        drawRect(Color(0xFF1B2638), Offset(x, size.height * 0.6f), Size(14.dp.toPx(), 10.dp.toPx()))
        drawRect(Nt.Red, Offset(x + 4.dp.toPx(), size.height * 0.62f), Size(5.dp.toPx(), 5.dp.toPx()))
    }
    if (boat != null) {
        val bx = size.width * (0.24f + 0.6f * boat)
        val by = size.height * 0.84f
        val hull = Path().apply { moveTo(bx - 9.dp.toPx(), by); lineTo(bx + 9.dp.toPx(), by); lineTo(bx + 6.dp.toPx(), by + 3.dp.toPx()); lineTo(bx - 6.dp.toPx(), by + 3.dp.toPx()); close() }
        drawPath(hull, Color(0xFF2B2420))
        drawLine(Color(0xFF2B2420), Offset(bx, by), Offset(bx, by - 9.dp.toPx()), 1.dp.toPx())
    }
    // A culm of bamboo at the right edge, as in the prints' framing.
    val cx = size.width * 0.93f
    drawLine(if (night) Color(0xFF2F5A3E) else Color(0xFF3E7A4E), Offset(cx, size.height), Offset(cx, 0f), 4.dp.toPx())
    for (k in 1..4) drawLine(if (night) Color(0xFF1F3F2B) else Color(0xFF2C5C39), Offset(cx - 3.dp.toPx(), size.height * k / 5f), Offset(cx + 3.dp.toPx(), size.height * k / 5f), 1.5.dp.toPx())
}

@Composable
private fun Cartouche(text: String, bg: Color = Color(0xFFC8553D)) {
    Column(
        Modifier.width(18.dp).clip(RoundedCornerShape(2.dp)).background(bg).border(1.dp, Color(0xFFF4E9D2), RoundedCornerShape(2.dp)).padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) { text.forEach { Text(it.toString(), fontSize = 11.sp, lineHeight = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFBF3E2)) } }
}

@Composable
private fun PrintBand(sky: List<Color>, night: Boolean, boat: Float?, cart: String, moon: Boolean = false, windows: Int = 0, second: (@Composable () -> Unit)? = null) {
    Box(Modifier.fillMaxWidth().height(70.dp).clip(RoundedCornerShape(10.dp))) {
        Canvas(Modifier.fillMaxSize()) { print(sky, night, boat, moon, windows) }
        Row(Modifier.padding(start = 8.dp, top = 6.dp)) {
            Cartouche(cart)
            if (second != null) { Spacer(Modifier.width(4.dp)); second() }
        }
    }
}

@Composable
private fun PrintBody(m: NtM) {
    val p = LocalNt.current
    val day = listOf(Color(0xFF1E3F66), Color(0xFF7FA3C4), Color(0xFFEDE4CC))
    val dusk = listOf(Color(0xFF283B66), Color(0xFFD9907A), Color(0xFFF1DDBB))
    val nightSky = listOf(Color(0xFF070B1A), Color(0xFF16254A), Color(0xFF2A3A63))
    when (m) {
        NtM.CHECK -> Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                PrintBand(dusk, false, 0.4f, "二") {
                    Box(Modifier.size(18.dp).clip(RoundedCornerShape(2.dp)).background(Color(0xFFE2B85C)), contentAlignment = Alignment.Center) { Glyph(Icons.Rounded.Mic, Color(0xFF5A3E12), 12.dp) }
                }
            }
            Spacer(Modifier.width(10.dp))
            RoundBtn(Icons.Rounded.Mic, Color(0xFFC8553D), Color.White, 44.dp)
        }
        NtM.FOCUS -> Column {
            PrintBand(day, false, Nt.PROG, "24′")
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Title("Maths", size = 14.sp); Spacer(Modifier.weight(1f))
                Glyph(Icons.Rounded.Mic, p.soft, 15.dp); Spacer(Modifier.width(10.dp)); Glyph(Icons.Rounded.Videocam, p.soft, 15.dp)
            }
        }
        NtM.SOON -> Column {
            PrintBand(listOf(Color(0xFF2D4F7A), Color(0xFFE7B48A), Color(0xFFF4E6C8)), false, 0f, "5′")
            Spacer(Modifier.height(6.dp))
            Title("History · 3:00", size = 14.sp)
        }
        NtM.SLEEP -> Column {
            PrintBand(nightSky, true, null, "6:30", moon = true)
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) { Glyph(Icons.Rounded.FitnessCenter, p.soft, 14.dp); Spacer(Modifier.width(4.dp)); Line("30") }
        }
        NtM.NIGHT -> Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { PrintBand(nightSky, true, null, "三", windows = 3) }
            Spacer(Modifier.width(10.dp))
            Column {
                RoundBtn(Icons.Rounded.Check, Color(0xFF3E7A4E), Color.White, 32.dp)
                Spacer(Modifier.height(6.dp))
                RoundBtn(Icons.Rounded.Close, Color(0xFFC8553D), Color.White, 32.dp)
            }
        }
    }
}

// ------------------------------------------------------------------ 7 · Agnes Martin: pale bands and a pencil line

private fun DrawScope.bands(night: Boolean) {
    val cs = if (night) listOf(Color(0xFF141617), Color(0xFF17181C), Color(0xFF16171A), Color(0xFF131515))
    else listOf(Color(0xFFF6ECE6), Color(0xFFEDF2F4), Color(0xFFF7F2E3), Color(0xFFF1EEF3))
    val n = 6
    val h = size.height / n
    for (i in 0 until n) drawRect(cs[i % cs.size], Offset(0f, i * h), Size(size.width, h))
    for (i in 1 until n) drawLine(if (night) Color(0xFF2C2F30) else Color(0xFFCFC8BF), Offset(0f, i * h), Offset(size.width, i * h), 0.6.dp.toPx())
}

/** A graphite line drawn by hand: a little unsteady, a little heavier where it starts. */
private fun DrawScope.pencil(y: Float, from: Float, to: Float, night: Boolean) {
    val c = if (night) Color(0xFFBFC4C2) else Color(0xFF55524D)
    var x = from
    val step = 3.dp.toPx()
    var i = 0
    while (x < to) {
        val x2 = (x + step).coerceAtMost(to)
        val wob = 0.6f * sin(i * 1.7f) + 0.4f * sin(i * 0.43f)
        drawLine(c.copy(alpha = 0.75f), Offset(x, y + wob), Offset(x2, y + 0.6f * sin((i + 1) * 1.7f)), (1.1f + 0.4f * cos(i * 0.9f)).dp.toPx(), StrokeCap.Round)
        x = x2; i++
    }
}

@Composable
private fun Caps(text: String) {
    val p = LocalNt.current
    Text(text, fontSize = 11.sp, letterSpacing = 2.5.sp, color = if (p.night) Color(0xFF9DA4A1) else Color(0xFF77716A))
}

@Composable
private fun MartinBody(m: NtM) {
    val p = LocalNt.current
    val night = p.night
    @Composable
    fun band(content: DrawScope.() -> Unit) = Canvas(Modifier.fillMaxWidth().height(54.dp).clip(RoundedCornerShape(4.dp))) { bands(night); content() }
    when (m) {
        NtM.CHECK -> Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    band {
                        pencil(size.height * 0.5f, size.width * 0.04f, size.width * 0.4f, night)
                        drawCircle(if (night) Color(0xFFBFC4C2) else Color(0xFF55524D), 6.dp.toPx(), Offset(size.width * 0.46f, size.height * 0.5f), style = Stroke(1.dp.toPx()))
                    }
                }
                Spacer(Modifier.width(10.dp))
                RoundBtn(Icons.Rounded.Mic, Color.Transparent, p.ink, 44.dp, ring = p.soft)
            }
            Spacer(Modifier.height(8.dp))
            Caps("TWO  OF  FOUR")
        }
        NtM.FOCUS -> Column {
            band { pencil(size.height * 0.5f, size.width * 0.04f, size.width * (0.04f + 0.92f * Nt.PROG), night) }
            Spacer(Modifier.height(8.dp))
            Caps("MATHS  ·  24")
        }
        NtM.SOON -> Column {
            band { pencil(size.height * 0.5f, size.width * 0.9f, size.width * 0.96f, night) }
            Spacer(Modifier.height(8.dp))
            Caps("HISTORY  ·  5")
        }
        NtM.SLEEP -> Column {
            band {
                pencil(size.height * 0.5f, size.width * 0.04f, size.width * 0.9f, true)
                drawCircle(Color(0xFFBFC4C2), 5.dp.toPx(), Offset(size.width * 0.94f, size.height * 0.5f), style = Stroke(1.dp.toPx()))
            }
            Spacer(Modifier.height(8.dp))
            Caps("WAKE  6:30  ·  30")
        }
        NtM.NIGHT -> Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                band {
                    repeat(3) { i ->
                        drawRect(Color(0xFFBFC4C2), Offset(size.width * (0.12f + i * 0.22f), size.height * 0.3f), Size(size.height * 0.4f, size.height * 0.4f), style = Stroke(1.dp.toPx()))
                    }
                }
            }
            Spacer(Modifier.width(10.dp))
            YesNo(Color(0xFFBFC4C2), Color(0xFFBFC4C2), filled = false)
        }
    }
}

// ------------------------------------------------------------------ 8 · ensō: the brush circle that closes

/** A brushed circle [sweep] of the way round: heavy where the brush lands, dry where it lifts. */
private fun DrawScope.enso(sweep: Float, ink: Color, start: Float = 115f, w: Float = 8.dp.toPx()) {
    val c = center
    val r = size.minDimension * 0.36f
    // The whole circle, barely there: where the brush is going.
    drawCircle(ink.copy(alpha = 0.08f), r, c, style = Stroke(w * 0.7f))
    val n = (220 * sweep).toInt().coerceAtLeast(2)
    for (i in 0..n) {
        val k = i / n.toFloat()
        val a = (start + 340f * sweep * k) * PI.toFloat() / 180f
        val width = w * (0.55f + 0.75f * sin(PI.toFloat() * (0.15f + 0.85f * k)).coerceAtLeast(0f)) * (1f - 0.35f * k)
        val wob = r * (1f + 0.025f * sin(k * 11f))
        drawCircle(ink.copy(alpha = (0.92f - 0.45f * k * k).coerceIn(0f, 1f)), width / 2, Offset(c.x + wob * cos(a), c.y + wob * sin(a)))
    }
}

@Composable
private fun EnsoBody(m: NtM) {
    val p = LocalNt.current
    val ink = if (p.night) Color(0xFFE9E6DE) else Color(0xFF1C1C1C)
    @Composable
    fun circle(sweep: Float, inside: String? = null, seal: Boolean = false, size: Dp = 58.dp) {
        Box(Modifier.size(size), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) { enso(sweep, ink) }
            if (inside != null) Text(inside, fontFamily = Cormorant, fontSize = 18.sp, color = ink)
            if (seal) Box(Modifier.align(Alignment.BottomEnd).size(16.dp).clip(RoundedCornerShape(2.dp)).background(Color(0xFFB8322A)), contentAlignment = Alignment.Center) {
                Glyph(Icons.Rounded.Mic, Color(0xFFFBEDE6), 11.dp)
            }
        }
    }
    when (m) {
        NtM.CHECK -> Row(verticalAlignment = Alignment.CenterVertically) {
            circle(0.5f, seal = true)
            Spacer(Modifier.width(14.dp))
            Text("two of four", fontFamily = Cormorant, fontSize = 20.sp, color = ink)
            Spacer(Modifier.weight(1f))
            RoundBtn(Icons.Rounded.Mic, Color(0xFFB8322A), Color.White, 42.dp)
        }
        NtM.FOCUS -> Row(verticalAlignment = Alignment.CenterVertically) {
            circle(Nt.PROG, "24")
            Spacer(Modifier.width(14.dp))
            Column {
                Text("Maths", fontFamily = Cormorant, fontSize = 22.sp, color = ink)
                Row(verticalAlignment = Alignment.CenterVertically) { Glyph(Icons.Rounded.Mic, p.soft, 14.dp); Spacer(Modifier.width(8.dp)); Glyph(Icons.Rounded.Videocam, p.soft, 14.dp) }
            }
        }
        NtM.SOON -> Row(verticalAlignment = Alignment.CenterVertically) {
            circle(0.06f, "5")
            Spacer(Modifier.width(14.dp))
            Text("History, at three", fontFamily = Cormorant, fontSize = 22.sp, color = ink)
        }
        NtM.SLEEP -> Row(verticalAlignment = Alignment.CenterVertically) {
            circle(1f)
            Spacer(Modifier.width(14.dp))
            Column {
                Text("6:30", fontFamily = Cormorant, fontSize = 26.sp, color = ink)
                Row(verticalAlignment = Alignment.CenterVertically) { Glyph(Icons.Rounded.FitnessCenter, p.soft, 14.dp); Spacer(Modifier.width(4.dp)); Line("30") }
            }
        }
        NtM.NIGHT -> Row(verticalAlignment = Alignment.CenterVertically) {
            Canvas(Modifier.width(120.dp).height(40.dp)) {
                repeat(3) { i -> drawCircle(ink.copy(alpha = 0.85f), (5f - i).dp.toPx(), Offset(size.width * (0.15f + i * 0.3f), size.height * (0.5f + 0.08f * sin(i * 2f)))) }
            }
            Spacer(Modifier.weight(1f))
            RoundBtn(Icons.Rounded.Check, Color.Transparent, ink, 40.dp, ring = ink.copy(alpha = 0.6f))
            Spacer(Modifier.width(10.dp))
            RoundBtn(Icons.Rounded.Close, Color(0xFFB8322A), Color.White, 40.dp)
        }
    }
}

// ------------------------------------------------------------------ 9 · Klee: the day as small squares

/** After Klee's "Ad Parnassum": the day's half hours as a mosaic, warm where lived, pale ahead, the now one outlined. */
private fun DrawScope.mosaic(night: Boolean, nowCol: Int, ring: Set<Int> = emptySet(), dashed: IntRange? = null) {
    val cols = 30
    val rows = 3
    val g = 1.5.dp.toPx()
    val w = (size.width - g * (cols - 1)) / cols
    val h = (size.height - g * (rows - 1)) / rows
    val warm = listOf(Color(0xFFC98A4B), Color(0xFFB65A44), Color(0xFFD7B169), Color(0xFF8E9F72), Color(0xFFC77D6A))
    val cool = if (night) listOf(Color(0xFF1B2333), Color(0xFF202A3E), Color(0xFF172030), Color(0xFF242B3A))
    else listOf(Color(0xFFEDE3D3), Color(0xFFE6DCCB), Color(0xFFF1E8DA), Color(0xFFE3DCD0))
    for (c in 0 until cols) for (r in 0 until rows) {
        val k = (c * 7 + r * 3) % 5
        val col = if (c < nowCol) (if (night) warm[k].copy(alpha = 0.55f) else warm[k]) else cool[k % cool.size]
        drawRect(col, Offset(c * (w + g), r * (h + g)), Size(w, h))
    }
    if (nowCol in 0 until cols) drawRect(if (night) Color.White else Color(0xFF2B2B2B), Offset(nowCol * (w + g) - g / 2, -g / 2), Size(w + g, size.height + g), style = Stroke(1.5.dp.toPx()))
    ring.forEach { c -> drawRect(Nt.Red, Offset(c * (w + g), 0f), Size(w, size.height), style = Stroke(2.dp.toPx())) }
    dashed?.let { d -> drawRect(Nt.History, Offset(d.first * (w + g), 0f), Size((d.last - d.first + 1) * (w + g) - g, size.height), style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 5f)))) }
}

@Composable
private fun KleeLabel(text: String) {
    Text(
        text, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Color(0xFF3A2E24),
        modifier = Modifier.clip(RoundedCornerShape(3.dp)).background(Color(0xFFF6EBD6)).padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

@Composable
private fun KleeBody(m: NtM) {
    val p = LocalNt.current
    @Composable
    fun tiles(now: Int, ring: Set<Int> = emptySet(), dashed: IntRange? = null, label: String? = null, night: Boolean = p.night) {
        Box(Modifier.fillMaxWidth().height(46.dp)) {
            Canvas(Modifier.fillMaxSize()) { mosaic(night, now, ring, dashed) }
            if (label != null) Box(Modifier.padding(start = 6.dp, top = 4.dp)) { KleeLabel(label) }
        }
    }
    when (m) {
        NtM.CHECK -> Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { tiles(11, label = "2 / 4") }
            Spacer(Modifier.width(10.dp))
            Box(Modifier.size(46.dp).clip(RoundedCornerShape(4.dp)).background(Color(0xFFB65A44)), contentAlignment = Alignment.Center) { Glyph(Icons.Rounded.Mic, Color(0xFFFBEFE0), 22.dp) }
        }
        NtM.FOCUS -> Column {
            tiles(11, label = "Maths 24′")
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) { Glyph(Icons.Rounded.Mic, p.soft, 14.dp); Spacer(Modifier.width(8.dp)); Glyph(Icons.Rounded.Videocam, p.soft, 14.dp) }
        }
        NtM.SOON -> tiles(11, dashed = 12..14, label = "History 5′")
        NtM.SLEEP -> tiles(29, label = "6:30 · 30", night = true)
        NtM.NIGHT -> Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { tiles(30, ring = setOf(7, 17, 20), night = true) }
            Spacer(Modifier.width(10.dp))
            Column {
                RoundBtn(Icons.Rounded.Check, Color(0xFF8E9F72), Color.White, 30.dp)
                Spacer(Modifier.height(4.dp))
                RoundBtn(Icons.Rounded.Close, Color(0xFFB65A44), Color.White, 30.dp)
            }
        }
    }
}

// ------------------------------------------------------------------ 10 · Noguchi's Akari: a paper lantern that fills with light

/** A paper lantern with its ribs; [light] how far up it glows (0 unlit, 1 full), [dim] for the night. */
@Composable
private fun Akari(light: Float, dim: Boolean = false, w: Dp = 40.dp, h: Dp = 58.dp, ring: Boolean = false) {
    val p = LocalNt.current
    Canvas(Modifier.width(w + 16.dp).height(h + 10.dp)) {
        val lw = w.toPx()
        val lh = h.toPx() - 6.dp.toPx()
        val x0 = (size.width - lw) / 2
        val oval = Rect(x0, 0f, x0 + lw, lh)
        val glowA = if (dim) 0.22f else 0.45f
        if (light > 0f) drawCircle(Brush.radialGradient(listOf(Nt.Gold.copy(alpha = glowA * light.coerceAtLeast(0.4f)), Color.Transparent), oval.center, lw * 1.1f), lw * 1.1f, oval.center)
        val shape = Path().apply { addOval(oval) }
        val paper = if (p.night) Color(0xFF2A2722) else Color(0xFFF7F1E3)
        drawPath(shape, paper)
        if (light > 0f) clipPath(shape) {
            val top = oval.bottom - oval.height * light
            drawRect(
                Brush.verticalGradient(listOf(Color(0xFFFFF4D6).copy(alpha = if (dim) 0.55f else 1f), Nt.Gold.copy(alpha = if (dim) 0.6f else 1f)), startY = top, endY = oval.bottom),
                Offset(oval.left, top), Size(oval.width, oval.bottom - top),
            )
        }
        clipPath(shape) {
            var y = oval.top + 5.dp.toPx()
            while (y < oval.bottom) {
                drawLine((if (p.night) Color.Black else Color(0xFF8C7A5E)).copy(alpha = 0.25f), Offset(oval.left, y), Offset(oval.right, y), 0.8.dp.toPx())
                y += 5.dp.toPx()
            }
        }
        drawPath(shape, (if (p.night) Color(0xFF6B5F4C) else Color(0xFFBCA987)), style = Stroke(1.dp.toPx()))
        // The thin wire stand.
        val sx = size.width / 2
        drawLine(p.soft, Offset(sx - 7.dp.toPx(), size.height), Offset(sx, lh), 1.dp.toPx())
        drawLine(p.soft, Offset(sx + 7.dp.toPx(), size.height), Offset(sx, lh), 1.dp.toPx())
        if (ring) drawCircle(Nt.Gold.copy(alpha = 0.8f), lw * 0.78f, oval.center, style = Stroke(1.5.dp.toPx()))
    }
}

@Composable
private fun AkariBody(m: NtM) {
    val p = LocalNt.current
    when (m) {
        NtM.CHECK -> Row(verticalAlignment = Alignment.CenterVertically) {
            Akari(0.5f, ring = true)
            Spacer(Modifier.width(10.dp))
            Dots(4, 1, Nt.Gold)
            Spacer(Modifier.weight(1f))
            RoundBtn(Icons.Rounded.Mic, Nt.Gold, Color(0xFF4A3410), 44.dp)
        }
        NtM.FOCUS -> Row(verticalAlignment = Alignment.CenterVertically) {
            Akari(Nt.PROG)
            Spacer(Modifier.width(10.dp))
            Column {
                Row(verticalAlignment = Alignment.Bottom) { Text("24′", fontSize = 30.sp, fontWeight = FontWeight.Light, color = p.ink); Spacer(Modifier.width(8.dp)); Line("Maths") }
                Row(verticalAlignment = Alignment.CenterVertically) { Glyph(Icons.Rounded.Mic, p.soft, 14.dp); Spacer(Modifier.width(8.dp)); Glyph(Icons.Rounded.Videocam, p.soft, 14.dp) }
            }
        }
        NtM.SOON -> Row(verticalAlignment = Alignment.CenterVertically) {
            Akari(0.06f)
            Spacer(Modifier.width(10.dp))
            Column { Text("5′", fontSize = 30.sp, fontWeight = FontWeight.Light, color = Nt.History); Line("History · 3:00") }
        }
        NtM.SLEEP -> Row(verticalAlignment = Alignment.CenterVertically) {
            Akari(1f, dim = true)
            Spacer(Modifier.width(10.dp))
            Column {
                Text("6:30", fontSize = 30.sp, fontWeight = FontWeight.Light, color = p.ink)
                Row(verticalAlignment = Alignment.CenterVertically) { Glyph(Icons.Rounded.FitnessCenter, p.soft, 14.dp); Spacer(Modifier.width(4.dp)); Line("30") }
            }
        }
        NtM.NIGHT -> Row(verticalAlignment = Alignment.CenterVertically) {
            repeat(3) { Akari(0f, w = 22.dp, h = 32.dp) }
            Spacer(Modifier.weight(1f))
            YesNo(p.green, Nt.Red)
        }
    }
}

/** For checking one look in the editor. */
@androidx.compose.ui.tooling.preview.Preview(widthDp = 400, heightDp = 860)
@Composable
private fun NotifyPhonePreview() = NotifyPhone(3, night = false)

internal fun ntLerp(a: Color, b: Color, k: Float) = lerp(a, b, k)
