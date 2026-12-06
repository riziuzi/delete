package com.riziuzi.utho.ui

import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView

/** The page calls window.UthoApp.done() when the story reaches its end (see tools/intro/make_app_intro.py). */
class IntroBridge(private val onDone: () -> Unit) {
    private val main = Handler(Looper.getMainLooper())

    @JavascriptInterface
    fun done() {
        main.post { onDone() }
    }
}

/** The intro animation, drawn offline from the app's own files. [query]: "app=1" (whole story) or "from=..&to=.." (one part, looped). */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun IntroWeb(query: String, modifier: Modifier = Modifier, onDone: () -> Unit = {}) {
    val done by rememberUpdatedState(onDone)
    AndroidView(
        factory = { ctx ->
            WebView(ctx).apply {
                settings.javaScriptEnabled = true
                setBackgroundColor(0xFFF6F5F1.toInt())
                isVerticalScrollBarEnabled = false
                isHorizontalScrollBarEnabled = false
                addJavascriptInterface(IntroBridge { done() }, "UthoApp")
                loadUrl("file:///android_asset/intro/index.html?$query")
            }
        },
        modifier = modifier,
        onRelease = { it.destroy() },
    )
}

/** The first-open story, with Skip. Ends by itself when the story reaches the setup sheet. */
@Composable
fun IntroScreen(onDone: () -> Unit) {
    val once = androidx.compose.runtime.remember { booleanArrayOf(false) }
    val finish = {
        if (!once[0]) {
            once[0] = true
            onDone()
        }
    }
    BackHandler { finish() }
    Box(Modifier.fillMaxSize().background(Color(0xFFF6F5F1))) {
        IntroWeb("app=1", Modifier.fillMaxSize().statusBarsPadding()) { finish() }
        Box(
            Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(top = 10.dp, end = 12.dp)
                .height(40.dp).clip(RoundedCornerShape(20.dp)).background(Color(0x141B1B1F))
                .clickable { finish() }.padding(horizontal = 18.dp).testTag("introSkip"),
            contentAlignment = Alignment.Center,
        ) { Text(tr("Skip", "Skip"), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color(0xFF5F5E66)) }
    }
}
