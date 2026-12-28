package com.riziuzi.bamboo.sleep

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.riziuzi.bamboo.ui.AppFont
import com.riziuzi.bamboo.ui.BambooTheme
import com.riziuzi.bamboo.ui.TabularDigits

/** Push-ups counted without a camera: the phone lies on the floor, and the nose touches it at the bottom of each one. */
internal class NoseCounter(private val startAt: Int = 0) {
    private var last = -GAP_MS
    var count = startAt
        private set

    /** A touch at [t]. Nobody does two push-ups in less than [GAP_MS]. */
    fun touch(t: Long): Int {
        if (t - last >= GAP_MS) { last = t; count++ }
        return count
    }

    companion object { const val GAP_MS = 1_100L }
}

/**
 * The alarm must have an end also when the camera does not open: it is broken, another app holds it, or it was not
 * allowed. Then the same push-ups are counted by touch. [onCamera]: the way to allow the camera, if that is the reason.
 */
@Composable
internal fun NosePushups(count: Int, target: Int, onTouch: (Long) -> Unit, onCamera: (() -> Unit)?) {
    val touched by rememberUpdatedState(onTouch)
    var at by remember { mutableLongStateOf(0L) }
    val part by animateFloatAsState(count / target.coerceAtLeast(1).toFloat(), tween(400), label = "nose")
    Column(
        Modifier.fillMaxSize().background(Color(0xFF0B1626)).statusBarsPadding().navigationBarsPadding().padding(horizontal = 24.dp).testTag("nose-push"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(34.dp))
        Text("Push-ups without the camera", color = Color.White, fontSize = 24.sp, lineHeight = 30.sp, fontFamily = AppFont, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(
            "Place the phone on the floor below your face. Touch the circle with your nose at each push-up.",
            color = Color(0xFFC8D2E6), fontSize = 18.sp, lineHeight = 24.sp, fontFamily = AppFont, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
        )
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            Box(
                Modifier.size(280.dp).testTag("nose-circle").pointerInput(Unit) {
                    awaitEachGesture { awaitFirstDown(); at = System.currentTimeMillis(); touched(at) }
                },
                contentAlignment = Alignment.Center,
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    val w = 14.dp.toPx()
                    val r = size.minDimension / 2 - w
                    drawCircle(Color(0xFFFFD65A).copy(alpha = .14f), r)
                    drawCircle(Color.White.copy(alpha = .14f), r, style = Stroke(w))
                    drawArc(Color(0xFFFFD65A), -90f, 360f * part.coerceIn(0f, 1f), false, Offset(center.x - r, center.y - r), androidx.compose.ui.geometry.Size(r * 2, r * 2), style = Stroke(w, cap = StrokeCap.Round))
                }
                Text("$count", color = Color.White, style = TabularDigits.copy(fontSize = 96.sp, fontWeight = FontWeight.ExtraBold, fontFamily = AppFont))
            }
        }
        Text("Target: $target", color = Color(0xFFC8D2E6), fontSize = 18.sp, fontFamily = AppFont, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(18.dp))
        if (onCamera != null && count == 0) Box(
            Modifier.height(56.dp).clip(RoundedCornerShape(20.dp)).background(Color.White.copy(alpha = .13f)).clickable(onClick = onCamera).padding(horizontal = 26.dp).testTag("nose-camera"),
            contentAlignment = Alignment.Center,
        ) { Text("Use the camera", color = Color.White, fontSize = 18.sp, fontFamily = AppFont, fontWeight = FontWeight.ExtraBold) }
        else Spacer(Modifier.height(56.dp))
        Spacer(Modifier.height(24.dp))
    }
}

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun NosePushupsPreview() = BambooTheme { NosePushups(4, 10, {}, {}) }
