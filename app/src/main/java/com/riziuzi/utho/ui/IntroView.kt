package com.riziuzi.utho.ui

import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay

/**
 * The page's link to the app (see tools/intro/make_app_intro.py): it reads its settings from [params]
 * (not from the address: a file:///android_asset address with "?..." may not load), says when it's [ready],
 * and calls [done] when the story reaches its end.
 */
class IntroBridge(private val query: String, private val onReady: () -> Unit, private val onDone: () -> Unit) {
    private val main = Handler(Looper.getMainLooper())

    @JavascriptInterface
    fun params(): String = query

    @JavascriptInterface
    fun ready() {
        main.post { onReady() }
    }

    @JavascriptInterface
    fun done() {
        main.post { onDone() }
    }
}

/** The intro animation, drawn offline from the app's own files. [query]: "app=1" (whole story) or "from=..&to=.." (one part, looped). */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun IntroWeb(
    query: String,
    modifier: Modifier = Modifier,
    onReady: () -> Unit = {},
    onView: (WebView) -> Unit = {},
    onDone: () -> Unit = {},
) {
    val done by rememberUpdatedState(onDone)
    val ready by rememberUpdatedState(onReady)
    AndroidView(
        factory = { ctx ->
            WebView(ctx).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                setBackgroundColor(0xFFF6F5F1.toInt())
                isVerticalScrollBarEnabled = false
                isHorizontalScrollBarEnabled = false
                settings.allowFileAccess = true
                // Drawn in software: inside Compose the hardware-drawn page stayed blank (only the background showed).
                setLayerType(android.view.View.LAYER_TYPE_SOFTWARE, null)
                webViewClient = object : android.webkit.WebViewClient() {
                    override fun onReceivedError(v: WebView, r: android.webkit.WebResourceRequest, e: android.webkit.WebResourceError) {
                        Log.w("UthoIntro", "load error ${e.errorCode} ${e.description} ${r.url}")
                    }
                    override fun onPageFinished(v: WebView, url: String) {
                        Log.d("UthoIntro", "page finished $url ${v.width}x${v.height}")
                    }
                }
                webChromeClient = object : WebChromeClient() {
                    override fun onConsoleMessage(m: ConsoleMessage): Boolean {
                        Log.d("UthoIntro", "${m.messageLevel()} ${m.message()} (${m.sourceId()}:${m.lineNumber()})")
                        return true
                    }
                }
                addJavascriptInterface(IntroBridge(query, { ready() }, { done() }), "UthoApp")
                loadUrl("file:///android_asset/intro/index.html")
                onView(this)
            }
        },
        modifier = modifier,
        onRelease = { it.destroy() },
    )
}

/**
 * First open: Utho's mark, which slides up to show the story (so it reads as the app's own tour, not an ad).
 * The story's progress line runs along the top; Skip fades in after 5 seconds. Ends by itself at the end.
 */
@Composable
fun IntroScreen(onDone: () -> Unit) {
    val once = remember { booleanArrayOf(false) }
    val finish = {
        if (!once[0]) {
            once[0] = true
            onDone()
        }
    }
    BackHandler { finish() }
    var web by remember { mutableStateOf<WebView?>(null) }
    var pageReady by remember { mutableStateOf(false) }
    var logoGone by remember { mutableStateOf(false) }
    var showSkip by remember { mutableStateOf(false) }
    // The mark stays at least 1.2 s and until the drawing is ready (at most 4 s), then slides away.
    LaunchedEffect(Unit) {
        delay(1200)
        var waited = 0
        while (!pageReady && waited < 2800) {
            delay(100)
            waited += 100
        }
        logoGone = true
    }
    LaunchedEffect(logoGone) {
        if (!logoGone) return@LaunchedEffect
        delay(450)
        web?.evaluateJavascript("if (window.__begin) { window.__begin(); } else { window.__beginAsked = true; }", null)
        delay(5000)
        showSkip = true
    }
    val slide by animateFloatAsState(if (logoGone) 1f else 0f, tween(550), label = "logo")
    Box(Modifier.fillMaxSize().background(Color(0xFFF6F5F1))) {
        // A software-drawn view can't be larger than Android's drawing cache (about one screen): keep it inside that.
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize().statusBarsPadding()) {
            val ctx = androidx.compose.ui.platform.LocalContext.current
            val density = androidx.compose.ui.platform.LocalDensity.current
            val w = constraints.maxWidth.coerceAtLeast(1)
            val cap = (android.view.ViewConfiguration.get(ctx).scaledMaximumDrawingCacheSize / 4 / w) - 8
            val h = minOf(constraints.maxHeight, cap).coerceAtLeast(1)
            // Set up like the small clip on Today, which draws: a clipped box with the page filling it.
            Box(Modifier.fillMaxWidth().height(with(density) { h.toDp() }).clip(androidx.compose.ui.graphics.RectangleShape)) {
                IntroWeb(
                    "app=1", Modifier.fillMaxSize().testTag("introWeb"),
                    onReady = { pageReady = true }, onView = { web = it },
                ) { finish() }
            }
        }
        // Utho's mark over the drawing, then sliding up and away.
        if (slide < 1f) {
            Column(
                Modifier.fillMaxSize().graphicsLayer {
                    translationY = -size.height * slide
                    alpha = 1f - slide * 0.6f
                }.background(Color(0xFFF6F5F1)).testTag("introLogo"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            ) {
                AppMark(96.dp)
                Text("Utho", fontSize = 40.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1B1B1F))
            }
        }
        AnimatedVisibility(
            visible = showSkip, enter = fadeIn(tween(600)), exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(top = 18.dp, end = 12.dp),
        ) {
            Box(
                Modifier.height(40.dp).clip(RoundedCornerShape(20.dp)).background(Color(0x141B1B1F))
                    .clickable { finish() }.padding(horizontal = 18.dp).testTag("introSkip"),
                contentAlignment = Alignment.Center,
            ) { Text(tr("Skip", "Skip"), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color(0xFF5F5E66)) }
        }
    }
}
