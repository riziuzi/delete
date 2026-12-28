package com.riziuzi.bamboo.phone

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.riziuzi.bamboo.ui.AppFont
import com.riziuzi.bamboo.ui.BambooTheme
import kotlin.math.abs
import kotlin.math.sin

/** Settings › Test: endless pictures to swipe through, with the real Kuro on top. Nothing here is written down. */
class VideoTestActivity : ComponentActivity() {
    private var allowed by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            BambooTheme {
                VideoTest(allowed, ask = { com.riziuzi.bamboo.ui.FloatHelper.go(this, com.riziuzi.bamboo.ui.Trip.POP_UP) }, start = { KuroOverlay.practice(this, it) }, swiped = { KuroOverlay.count(this, forTest = true) }, close = { finish() })
            }
        }
    }

    override fun onResume() {
        super.onResume()
        allowed = Settings.canDrawOverlays(this)
        if (allowed && !KuroOverlay.showing()) KuroOverlay.practice(this, 0)
    }

    override fun onPause() { KuroOverlay.leave(); super.onPause() }

    companion object { fun intent(ctx: Context): Intent = Intent(ctx, VideoTestActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
}

private val SKIES = listOf(0xFFF7B267 to 0xFFE4572E, 0xFF7FC8F8 to 0xFF58B368, 0xFF35275E to 0xFFFFB865, 0xFFF9D9E5 to 0xFFF3A7C0, 0xFF0F4C75 to 0xFF64C2D8)

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun VideoTest(allowed: Boolean, ask: () -> Unit, start: (Int) -> Unit, swiped: () -> Unit, close: () -> Unit) {
    val pages = rememberPagerState { 10_000 }
    var t by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) { val t0 = withFrameNanos { it }; while (true) withFrameNanos { t = (it - t0) / 1e9f } }
    LaunchedEffect(Unit) {
        var was = 0
        androidx.compose.runtime.snapshotFlow { pages.currentPage }.collect { repeat(it - was) { swiped() }; was = it }
    }
    Box(Modifier.fillMaxSize()) {
        // A short push is enough for the next picture, as in the apps with short videos.
        VerticalPager(pages, Modifier.fillMaxSize(), flingBehavior = PagerDefaults.flingBehavior(pages, snapPositionalThreshold = .12f)) { i ->
            val (a, b) = SKIES[i % SKIES.size]
            Canvas(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(a), Color(b))))) {
                val u = (t * 1.05f + i * .3f) % 1f
                val y = size.height * .74f - sin(u * 3.1416f) * size.height * (.24f + i % 3 * .05f)
                drawCircle(Color(0x33000000), size.width * .1f * (1.2f - abs(sin(u * 3.1416f)) * .5f), Offset(size.width / 2, size.height * .77f))
                drawCircle(Color.White, size.width * .1f, Offset(size.width / 2, y))
            }
        }
        Row(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 18.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            if (!allowed) Red("Allow showing it over other apps", ask)
            else for (n in listOf(8, 18, 28, 38)) Red("After $n videos") { start(n) }
            Red("Close", close)
        }
    }
}

@Composable
private fun Red(text: String, tap: () -> Unit) {
    Box(Modifier.clip(RoundedCornerShape(14.dp)).background(Color(0xFFFCE4E1)).clickable(onClick = tap).padding(horizontal = 13.dp, vertical = 12.dp)) {
        Text(text, color = Color(0xFF8E2E25), fontFamily = AppFont, fontWeight = FontWeight.Bold, fontSize = 15.sp)
    }
}

@Preview(widthDp = 390, heightDp = 780)
@Composable
private fun VideoTestPreview() { BambooTheme { VideoTest(true, {}, {}, {}, {}) } }

@Preview
@Composable
private fun RedPreview() { BambooTheme { Red("At 38") {} } }
