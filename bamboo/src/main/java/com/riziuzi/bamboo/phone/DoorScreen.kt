package com.riziuzi.bamboo.phone

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.riziuzi.bamboo.ui.AppFont
import com.riziuzi.bamboo.ui.BambooTheme
import com.riziuzi.bamboo.ui.Friend
import com.riziuzi.bamboo.ui.Pal
import com.riziuzi.bamboo.ui.dayNight
import kotlin.math.PI
import kotlin.math.cos

/** One breath: in for four seconds, out for six. */
internal object OneBreath {
    const val IN = 4f
    const val OUT = 6f
    const val ALL = IN + OUT
    private fun ease(x: Float) = ((1 - cos(PI * x.coerceIn(0f, 1f))) / 2).toFloat()

    /** How wide the light is after [t] seconds, 0..1. */
    fun at(t: Float) = if (t < IN) ease(t / IN) else ease(1f - (t - IN) / OUT)
}

/**
 * Ten seconds between two apps. A soft light behind Kuro grows and shrinks once, like one slow breath, and only then can you go on to
 * [app]. Back to [work] is possible at any time. [still]: for pictures, the second at which it stands.
 */
@Composable
internal fun DoorScreen(work: String, app: String, from: String, onBack: () -> Unit, still: Float? = null, onGo: () -> Unit) {
    var t by remember { mutableFloatStateOf(still ?: 0f) }
    val haptic = LocalHapticFeedback.current
    if (still == null) LaunchedEffect(Unit) {
        val t0 = withFrameNanos { it }
        var out = false
        while (t < OneBreath.ALL) withFrameNanos {
            t = (it - t0) / 1e9f
            if (!out && t >= OneBreath.IN) { out = true; haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
        }
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    }
    val b = OneBreath.at(t)
    val open = ((t - OneBreath.ALL + .5f) / .5f).coerceIn(0f, 1f)
    val ink = dayNight(Color(0xFF252B45), Color(0xFFE9ECF8))
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(dayNight(Color(0xFFE6E9F5), Color(0xFF10131F)), dayNight(Color(0xFFB9C1DE), Color(0xFF06070D))))).testTag("door")) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(54.dp))
            Words("Do you still want to open $app?", 27, ink)
            Spacer(Modifier.height(8.dp))
            Words(if (open > 0f) "Decide now." else "Decide in ${kotlin.math.ceil(OneBreath.ALL - t).toInt()} s. Breathe slowly until then.", 19, ink.copy(alpha = .75f), FontWeight.SemiBold)
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val r = size.minDimension * (.22f + .3f * b)
                    val at = Offset(size.width / 2, size.height / 2)
                    drawCircle(Brush.radialGradient(listOf(Color(0xFFFFE08A).copy(alpha = .70f), Color(0xFF9AA5D8).copy(alpha = .30f), Color.Transparent), at, r * 1.25f), r * 1.25f, at)
                }
                Friend(Pal.KURO_LIE, Modifier.size(270.dp))
            }
            Box(Modifier.fillMaxWidth().height(60.dp).clip(RoundedCornerShape(20.dp)).background(Color(0xFF4F5A86)).clickable(onClick = onBack).testTag("door-back"), contentAlignment = Alignment.Center) { Words("Back to $work", 20, Color.White) }
            Spacer(Modifier.height(10.dp))
            Box(Modifier.fillMaxWidth().height(54.dp).alpha(open).clickable(enabled = open >= 1f, onClick = onGo).testTag("door-go"), contentAlignment = Alignment.Center) { Words("Open $app", 18, ink.copy(alpha = .8f)) }
            Spacer(Modifier.height(18.dp))
        }
    }
}

@Composable
private fun Words(s: String, size: Int, color: Color, weight: FontWeight = FontWeight.ExtraBold) =
    Text(s, color = color, fontSize = size.sp, lineHeight = (size * 1.22f).sp, fontWeight = weight, fontFamily = AppFont, textAlign = TextAlign.Center)

@Preview(widthDp = 400, heightDp = 860)
@Composable
private fun DoorScreenPreview() = BambooTheme { DoorScreen("Polity", "Videos", "Browser", {}, still = 3.4f) {} }

@Preview(widthDp = 400, heightDp = 860)
@Composable
private fun DoorScreenOpenPreview() = BambooTheme { DoorScreen("Polity", "Videos", "Browser", {}, still = 10f) {} }
