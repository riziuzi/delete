package com.riziuzi.bamboo.web

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.ApplicationInfo
import android.net.Uri
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.webkit.WebViewAssetLoader
import com.riziuzi.bamboo.data.BambooDb
import com.riziuzi.bamboo.focus.FocusEngine
import com.riziuzi.bamboo.morning.Place
import com.riziuzi.bamboo.phone.Weather
import com.riziuzi.bamboo.sleep.WakePushups
import com.riziuzi.bamboo.ui.AppLook
import com.riziuzi.bamboo.ui.Backdrop
import com.riziuzi.bamboo.ui.home.HomeSettings
import com.riziuzi.bamboo.ui.plants.PlantShop
import com.riziuzi.bamboo.voice.VoiceLog
import com.riziuzi.bamboo.world.Book
import com.riziuzi.bamboo.world.ClimateEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * The app's screens (home, schedule, the island, Habit Analytics, the coaches, settings, the first minutes) are drawn
 * by one web view from files inside the app; nothing is loaded from the internet. This holds it: the phone's state
 * goes in ([push]), the student's actions come out ([WebActs]).
 */
internal class WebFront(private val ctx: Context, private val scope: CoroutineScope, over: (Over) -> Unit, go: (String) -> Unit) {
    companion object { const val HOST = "appassets.androidplatform.net" }

    private val sounds = Sfx(ctx)
    val acts = WebActs(ctx, over, go, ::js, truth = { last = null; push() }, sounds = sounds)

    /** The status bar's height in dp: the screens keep their buttons below it. */
    @Volatile var top = 24

    /** The page has drawn itself and can be spoken to. */
    var ready = false
        private set
    private var last: String? = null
    private val asked = Channel<Boolean>(Channel.CONFLATED)
    var onGone: () -> Unit = {}
    var onReady: () -> Unit = {}

    private inner class Droid {
        /** The first state, asked for while the page loads (on the web view's own thread). */
        @JavascriptInterface fun state(): String = runBlocking {
            runCatching { text() }.onFailure { VoiceLog.add("web:state-failed:${it.javaClass.simpleName}:${it.message}") }.getOrDefault("{}").also { last = null }
        }

        @JavascriptInterface fun act(name: String, args: String) {
            scope.launch(Dispatchers.Main) {
                runCatching { acts.act(name, JSONObject(args.ifBlank { "{}" })) }
                    .onFailure { VoiceLog.add("web:act-failed:$name:${it.javaClass.simpleName}:${it.message}") }
                push()
            }
        }

        @JavascriptInterface fun sfx(k: String, v: Float, r: Float) = sounds.play(k, v, r)

        /** May anything sound right now? The island asks this for its own sounds. */
        @JavascriptInterface fun hushed(): Int = if (sounds.hushed()) 1 else 0

        /** "Have a code?" on the page of the coaches: 1 if it was right. */
        @JavascriptInterface fun code(typed: String): Int = if (com.riziuzi.bamboo.pay.Pro.redeem(ctx, typed.take(60))) 1 else 0

        /** The newest book of thoughts the phone has fetched, or nothing. */
        @JavascriptInterface fun book(): String = Book.text(ctx)
    }

    private suspend fun text(): String = withContext(Dispatchers.Default) { Json.of(WebState.read(ctx) + ("top" to top)) }

    @SuppressLint("SetJavaScriptEnabled")
    val view: WebView = WebView(ctx).apply {
        // Without a full height of its own, the page's 100% and 100vh are zero and nothing is drawn.
        layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        val assets = WebViewAssetLoader.Builder().addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(ctx)).build()
        setBackgroundColor(if (AppLook.night) 0xFF050A0C.toInt() else 0xFFBFE6EE.toInt())
        overScrollMode = WebView.OVER_SCROLL_NEVER
        isVerticalScrollBarEnabled = false
        isHorizontalScrollBarEnabled = false
        isLongClickable = false
        setOnLongClickListener { true }
        settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            // The screens have their own large type; the phone's font size would push it out of its places.
            textZoom = 100
            mediaPlaybackRequiresUserGesture = false
        }
        if (ctx.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) WebView.setWebContentsDebuggingEnabled(true)
        webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(v: WebView, r: WebResourceRequest): WebResourceResponse? =
                if (r.url.host == HOST) assets.shouldInterceptRequest(r.url) else WebResourceResponse("text/plain", "utf-8", null)

            override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest) = r.url.host != HOST

            override fun onPageFinished(v: WebView, url: String?) {
                ready = true
                statusBar()
                onReady()
                push()
            }

            override fun onRenderProcessGone(v: WebView, d: RenderProcessGoneDetail): Boolean {
                VoiceLog.add("web:renderer-gone:crash=${d.didCrash()}")
                ready = false
                onGone()
                return true
            }
        }
        webChromeClient = object : WebChromeClient() {
            override fun onConsoleMessage(m: ConsoleMessage): Boolean {
                if (m.messageLevel() == ConsoleMessage.MessageLevel.ERROR) VoiceLog.add("web:error:${m.message().take(160)}:${m.lineNumber()}")
                return super.onConsoleMessage(m)
            }
        }
        addJavascriptInterface(Droid(), "Droid")
    }

    fun load() = view.loadUrl(Uri.Builder().scheme("https").authority(HOST).path("/assets/web/index.html").build().toString())

    fun js(line: String) { view.post { if (ready) view.evaluateJavascript("try{$line}catch(e){console.error('js',e.stack||e)}", null) } }

    /** Asks for the state to be sent (many asks in a moment send it once). */
    fun push() { asked.trySend(true) }

    /** Follows the phone's data for as long as [scope] lives. */
    fun follow() {
        val dao = BambooDb.get(ctx).dao()
        val all: List<Flow<Any?>> = listOf(
            dao.planFlow(), dao.tagsFlow(), dao.latestBlock(), dao.activeFlow(), dao.coinBalance(), dao.sessionCount(),
            FocusEngine.pauseState(ctx), PlantShop.state(ctx), HomeSettings.state(ctx), WakePushups.state(ctx), Weather.changed, Place.changed, com.riziuzi.bamboo.phone.Steps.changed,
            com.riziuzi.bamboo.pay.Pro.changed,
        )
        merge(*all.map { f -> f.map { } }.toTypedArray()).onEach { push() }.launchIn(scope)
        scope.launch { ClimateEngine.flow(ctx).collect { WebState.climate = it; push() } }
        androidx.compose.runtime.snapshotFlow { Triple(AppLook.night, AppLook.mode, Backdrop.kind) }.onEach { push() }.launchIn(scope)
        scope.launch { while (true) { delay(30_000); push() } }
        scope.launch {
            for (x in asked) {
                delay(40)
                if (!ready) continue
                val t = runCatching { text() }.onFailure { VoiceLog.add("web:push-failed:${it.javaClass.simpleName}:${it.message}") }.getOrNull() ?: continue
                if (t == last) continue
                last = t
                view.evaluateJavascript("window.BB&&BB.push($t)", null)
            }
        }
    }

    fun shown() { push(); com.riziuzi.bamboo.phone.KuroWatch.ensure(ctx); com.riziuzi.bamboo.phone.Quiet.look(ctx); Weather.refresh(ctx); com.riziuzi.bamboo.phone.Steps.refresh(ctx); scope.launch { Book.refresh(ctx) }; scope.launch { Place.look(ctx) }; statusBar(); js("window.BB&&BB.shown()") }

    /** The height of the status bar (or the camera hole), so that nothing to tap lies under it: the film's Skip, the short words. */
    private fun statusBar() = view.post {
        val top = ViewCompat.getRootWindowInsets(view)
            ?.getInsets(WindowInsetsCompat.Type.statusBars() or WindowInsetsCompat.Type.displayCutout())?.top ?: return@post
        js("document.documentElement.style.setProperty('--sb','${top / view.resources.displayMetrics.density}px')")
    }

    /** The app went away, or a page of the phone's own lies on top: the island falls silent. */
    fun hidden() = js("window.GODSOUND_STOP&&GODSOUND_STOP()")

    fun destroy() {
        ready = false
        sounds.release()
        (view.parent as? ViewGroup)?.removeView(view)
        view.destroy()
    }
}
