package com.riziuzi.bamboo.ui

import android.app.Activity
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Landscape
import androidx.compose.material.icons.rounded.Park
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import com.riziuzi.bamboo.core.BlockStatus
import com.riziuzi.bamboo.core.BlockType
import com.riziuzi.bamboo.data.BambooDb
import com.riziuzi.bamboo.focus.FocusEngine
import com.riziuzi.bamboo.focus.FocusService
import com.riziuzi.bamboo.notify.Notes
import com.riziuzi.bamboo.plan.DayPlan
import com.riziuzi.bamboo.sleep.SleepEngine
import com.riziuzi.bamboo.sleep.SleepService
import com.riziuzi.bamboo.text.Subjects
import com.riziuzi.bamboo.ui.home.Ambience
import com.riziuzi.bamboo.ui.home.HomeSettings
import com.riziuzi.bamboo.web.Choices
import com.riziuzi.bamboo.web.Over
import com.riziuzi.bamboo.web.WebFront
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** The home from before the new screens. Nobody can open it any more; only the old emulator tour still walks it. */
object OldHome {
    @Volatile var only = false
}

/** Whether the screen on show is light at the top, so that the phone's own signs there must be dark. */
object FrontBar {
    var dark by mutableStateOf(false)
}

/** The phone's own pages that open over the screens, by the name the screens ask for them with. */
private enum class PageOf { TODAY, STORIES, PHOTOS, VOICE, SOUNDS, APPS, GUARD, PRIVACY, SANDBOX, SKIES }

/**
 * Bamboo: one set of screens ([WebFront]) that stays alive underneath, and the phone's own pages over it (Today, the
 * stories, voice, the permission gate, a running sleep). Back always goes one step: a page, then a screen, then out.
 */
@Composable
fun AppRoot() {
    if (OldHome.only) { BambooRoot(); return }
    val ctx = LocalContext.current
    val activity = ctx as? Activity
    val scope = rememberCoroutineScope()
    val dao = remember { BambooDb.get(ctx).dao() }
    var page by rememberSaveable { mutableStateOf<PageOf?>(null) }
    var over by remember { mutableStateOf<Over?>(null) }
    var made by remember { mutableIntStateOf(0) }
    // A screen asked for before the page was ready ("coach/kuro", "world").
    var wish by remember { mutableStateOf(activity?.intent?.getStringExtra("open")?.also { activity.intent.removeExtra("open") }) }
    // The page on top was opened from the widget or a notification: Back closes the app again.
    var outside by remember { mutableStateOf(false) }
    fun leavePage() { page = null; if (outside) { outside = false; activity?.moveTaskToBack(true) } }

    val front = remember(made) {
        val own = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        WebFront(
            ctx, own, over = { over = it },
            go = { w ->
                page = when (w) {
                    "today" -> PageOf.TODAY; "stories" -> PageOf.STORIES; "photos" -> PageOf.PHOTOS; "voice" -> PageOf.VOICE
                    "alarmsounds" -> PageOf.SOUNDS; "apps" -> PageOf.APPS; "alarmguard" -> PageOf.GUARD; "privacy" -> PageOf.PRIVACY
                    "sandbox" -> PageOf.SANDBOX
                    else -> page
                }
            },
        ) to own
    }
    val web = front.first
    DisposableEffect(front) {
        web.onGone = { made++ }
        activity?.let { com.riziuzi.bamboo.web.OldWeb.tell(it, web.view.settings.userAgentString) }
        onDispose { front.second.cancel(); web.destroy() }
    }

    // The first minutes ask for this list and go on when it closes, by the arrow, Done or the phone's own Back.
    fun closeApps() { page = null; web.js("APP.S.hello&&APP.S.hello.resumed('apps')") }

    fun follow(w: String) {
        outside = false
        when {
            w == "NIGHT_CHECK" || w == "CHECK_TODAY" || w == "today" -> { outside = true; page = PageOf.TODAY }
            w == "gate_plan" -> { page = null; over = Over.Gate(GatePurpose.PLANNED, Over.Then.Look) }
            w == "gate_sleep" -> { page = null; over = Over.Gate(GatePurpose.SLEEP, Over.Then.Look) }
            w == "STATS" -> { outside = true; page = PageOf.STORIES }
            // From the widget or a note: ten minutes begin at once, and Android asks where the widget may go.
            w == "ten" -> { page = null; web.js("APP.go('home')"); scope.launch { web.acts.ten() } }
            w.startsWith("ten:") -> { page = null; web.js("APP.go('home')"); scope.launch { web.acts.ten(w.removePrefix("ten:").ifBlank { null }) } }
            // From the widget, just before a planned block: this block starts at once.
            w.startsWith("begin:") -> { page = null; web.js("APP.go('home')"); scope.launch { web.acts.now(w.removePrefix("begin:")) } }
            w == "widget" -> { page = null; if (!com.riziuzi.bamboo.rest.NextWidget.offer(ctx)) web.js("APP.toast&&APP.toast('Hold your home screen and choose Widgets',1)") }
            w == "SCHEDULE" -> { page = null; web.js("APP.open('schedule')") }
            // The reminder before the first payment: what is paid, and the way to cancel.
            w == "pro" -> { page = null; web.js("APP.open('pay','mine')") }
            // The widget said "Look" once today; now it was looked at.
            w == "coach/kuro" -> { Choices.setText(ctx, "badseen", java.time.LocalDate.now().toString()); runCatching { com.riziuzi.bamboo.rest.NextWidget.refresh(ctx) }; page = null; web.js("APP.open('coach','kuro')") }
            // A test is over: the page where it was started, with Home behind it.
            w.startsWith("test:") -> { page = null; val (k, st) = w.removePrefix("test:").let { it.substringBefore('/') to it.substringAfter('/', "") }; web.js(if (st.isEmpty()) "APP.go('$k')" else "APP.go('$k','$st')") }
            w.contains('/') -> { page = null; web.js("APP.open('${w.substringBefore('/')}','${w.substringAfter('/')}')") }
            w in setOf("videos", "world", "home", "schedule", "analytics", "house", "settings", "stories", "help", "mornings") -> { page = null; web.js("APP.open('$w')") }
        }
    }
    val asked by OpenRequest.tab.collectAsState()
    LaunchedEffect(asked) { asked?.let { if (web.ready) follow(it) else wish = it; OpenRequest.tab.value = null } }

    // The block that runs: a sleep has its own dark screen, a focus block is the home itself.
    val latest = rememberLocal("latestBlock", eager = true) { dao.latestBlock() }?.value
    val running = latest?.takeIf { it.status == BlockStatus.IN_PROGRESS.name }
    val asleep = running?.blockType == BlockType.SLEEP_WAKE.name
    val focusing = running?.blockType == BlockType.FOCUS.name
    // A page that was left open in the evening does not stand there after the alarm either: the morning begins on Home.
    LaunchedEffect(running?.clientEventId) { if (focusing || asleep) page = null }

    LaunchedEffect(Unit) {
        if (FocusEngine.recover(ctx) != null) FocusService.start(ctx)
        if (SleepEngine.recover(ctx) != null) SleepService.start(ctx)
        // A new phone begins with the six first screens: nothing is planned before the last of them (plan/FirstDay.kt).
        val first = com.riziuzi.bamboo.plan.FirstDay.due(ctx)
        if (!first && !Choices.flag(ctx, "onboarded")) { Choices.setFlag(ctx, "onboarded", true); Choices.setFlag(ctx, "storyseen", true); Choices.setTime(ctx, "onboarded", System.currentTimeMillis()) }
        if (!first) DayPlan.seedIfNew(ctx)
        DayPlan.reschedule(ctx)
        DayPlan.linkOldRuns(ctx, ctx.getSharedPreferences("ui", android.content.Context.MODE_PRIVATE))
        Subjects.seedIfNew(ctx)
        Notes.daily(ctx)
        com.riziuzi.bamboo.pay.Pro.refresh(ctx)
        com.riziuzi.bamboo.pay.Pro.remind(ctx)
        com.riziuzi.bamboo.focus.Back.daily(ctx)
        com.riziuzi.bamboo.focus.Loop.recover(ctx)
        web.push()
        lastFreeze(ctx)
    }

    // The focus sound: only while a focus block runs and is not paused.
    val sound = remember { HomeSettings.state(ctx) }.collectAsState().value ?: HomeSettings.now(ctx)
    val paused = remember { FocusEngine.pauseState(ctx) }.collectAsState().value?.blockId == running?.clientEventId
    val playing = focusing && !paused && sound.soundOn
    LaunchedEffect(playing, sound.sound) { if (playing) Ambience.play(ctx, sound.sound) else Ambience.stop() }

    // Shown and hidden with the app: hidden, the screens rest (no drawing, no timers).
    OnSeen(web) { seen ->
        if (seen) { web.view.onResume(); web.shown(); if (over == null && page == null) { if (com.riziuzi.bamboo.plan.FirstDay.came(ctx)) kotlinx.coroutines.delay(700); FloatHelper.visited(); if (!com.riziuzi.bamboo.plan.FirstDay.next(ctx)) web.acts.ready(asked = false) } } else { web.hidden(); web.view.onPause() }
    }
    val covered = page != null || asleep
    LaunchedEffect(covered, web) {
        web.view.importantForAccessibility = if (covered) android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS else android.view.View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
        if (!covered) web.shown() else web.hidden()
    }

    // The bars: light signs over the green, dark ones over the phone's light pages.
    val view = LocalView.current
    val dark = !AppLook.night && !asleep && if (over is Over.Gate) true else if (page == null) FrontBar.dark else page !in setOf(PageOf.STORIES, PageOf.SKIES)
    val darkTop = dark && !(over is Over.Gate && GateBar.green)
    LaunchedEffect(dark, darkTop) {
        val w = activity?.window ?: return@LaunchedEffect
        WindowCompat.getInsetsController(w, view).apply { isAppearanceLightStatusBars = darkTop; isAppearanceLightNavigationBars = dark }
    }

    val density = LocalDensity.current
    val barTop = WindowInsets.statusBars.getTop(density)
    val barBottom = WindowInsets.navigationBars.getBottom(density)
    // Three buttons at the bottom take their own room; the thin gesture line lies over the picture.
    val buttons = with(density) { barBottom.toDp() } > 32.dp
    LaunchedEffect(barTop, web) { web.top = with(density) { barTop.toDp().value.toInt() }; web.push() }

    var lastBack by remember { mutableStateOf(0L) }
    BackHandler {
        when {
            asleep -> activity?.moveTaskToBack(true)
            page == PageOf.APPS -> closeApps()
            page == PageOf.SKIES -> page = PageOf.TODAY
            page != null -> leavePage()
            else -> web.view.evaluateJavascript("(window.APP&&APP.phoneBack())?1:0") { r ->
                val now = System.currentTimeMillis()
                if (r != "1" && now - lastBack > 400) activity?.moveTaskToBack(true)
                lastBack = now
            }
        }
    }

    Box(Modifier.fillMaxSize().background(if (AppLook.night) androidx.compose.ui.graphics.Color.Black else androidx.compose.ui.graphics.Color(0xFF0C2B24))) {
        androidx.compose.runtime.key(made) {
            AndroidView(
                factory = {
                    web.onReady = { wish?.let(::follow); wish = null }
                    web.follow()
                    web.load()
                    (web.view.parent as? ViewGroup)?.removeView(web.view)
                    web.view
                },
                modifier = Modifier.fillMaxSize().then(if (buttons) Modifier.navigationBarsPadding() else Modifier).testTag("front"),
            )
        }

        CompositionLocalProvider(
            LocalOpenMenu provides { page = null; outside = false; web.js("APP.menu()") },
            LocalGoTo provides { t -> page = when (t) {
                Tab.VOICE -> PageOf.VOICE; Tab.CHECK_TODAY, Tab.NIGHT_CHECK -> PageOf.TODAY; Tab.SKIES -> PageOf.SKIES
                Tab.STATS -> PageOf.STORIES
                Tab.SETTINGS -> { web.js("APP.open('settings')"); null }
                Tab.MOUNTAIN, Tab.WORLD -> { web.js("APP.open('world')"); null }
                Tab.SCHEDULE -> { web.js("APP.go('schedule')"); null }
                else -> null
            } },
        ) {
            Crossfade(page, animationSpec = tween(220), label = "page") { p ->
                if (p != null) Box(Modifier.fillMaxSize().keepsTouches()) { when (p) {
                    PageOf.TODAY -> TodayScreen()
                    PageOf.STORIES -> com.riziuzi.bamboo.ui.analytics.AnalyticsScreen(startStory = true) { leavePage() }
                    PageOf.PHOTOS -> com.riziuzi.bamboo.ui.analytics.AnalyticsScreen(startTab = 2, startPhotos = true)
                    PageOf.VOICE -> com.riziuzi.bamboo.ui.home.VoiceScreen(onBack = { page = null })
                    PageOf.SOUNDS -> SoundsPage { page = null }
                    PageOf.APPS -> AppsPage { closeApps() }
                    PageOf.GUARD -> GuardPage { page = null }
                    PageOf.PRIVACY -> PrivacyPage { page = null }
                    PageOf.SANDBOX -> TestScreen()
                    PageOf.SKIES -> com.riziuzi.bamboo.ui.checkin.SkiesScreen()
                } }
            }
        }

        // Asleep: a dark page of its own over everything.
        var night by remember { mutableStateOf<com.riziuzi.bamboo.data.BlockRow?>(null) }
        if (asleep) night = running
        AnimatedVisibility(asleep, enter = fadeIn(tween(700)), exit = fadeOut(tween(500))) {
            Box(Modifier.fillMaxSize().keepsTouches().background(androidx.compose.ui.graphics.Color.Black)) { night?.let { com.riziuzi.bamboo.sleep.AsleepPage(it) } }
        }

        // Sheets and the gate, over everything.
        when (val o = over) {
            is Over.Plan -> {
                val items by produceState<List<com.riziuzi.bamboo.data.PlanItem>?>(null, o) { value = dao.plan() }
                items?.let { l ->
                    val i = l.firstOrNull { it.id == o.id }
                    if (i == null) LaunchedEffect(o) { over = null } else PlanSheet(i, l, onDismiss = { over = null })
                }
            }
            else -> {}
        }
        TagsSheet(
            visible = over == Over.Tags, chosen = remember(over) { Subjects.chosen(ctx) },
            onChoose = { Subjects.choose(ctx, it); over = null; web.push() }, onDismiss = { over = null; web.push() },
        )
        var shownGate by remember { mutableStateOf<Over.Gate?>(null) }
        (over as? Over.Gate)?.let { if (shownGate !== it) shownGate = it }
        AnimatedVisibility(over is Over.Gate, enter = slideInHorizontally(tween(300)) { it } + fadeIn(tween(200)), exit = slideOutHorizontally(tween(260)) { it } + fadeOut(tween(200))) {
            shownGate?.let { g ->
                fun done(ok: Boolean) {
                    if (over == null) return
                    over = null
                    when (val t = g.then) {
                        is Over.Then.Focus -> if (ok) scope.launch { web.acts.begin(t.id, t.min) }
                        Over.Then.Ten -> if (ok) scope.launch { web.acts.ten() }
                        is Over.Then.Sleep -> if (ok) scope.launch { web.acts.beginSleep(t.plan) }
                        Over.Then.Onboarding -> web.js("APP.S.hello&&APP.S.hello.resumed('gate')")
                        Over.Then.Look -> {}
                    }
                    web.push()
                }
                Box(Modifier.fillMaxSize().keepsTouches()) { PermissionGate(g.purpose, onReady = { done(true) }, onQuit = { done(false) }, onWithoutDesk = if (g.purpose == GatePurpose.FOCUS_DESK) ({ done(true) }) else null) }
            }
        }
    }
}

/** For a page that lies over another one: a finger on a free spot stays here and never presses what is behind it. */
internal fun Modifier.keepsTouches(): Modifier = pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }

/** Debug builds only: if the phone closed Bamboo because it did not answer, writes down what it was doing then. */
private fun lastFreeze(ctx: android.content.Context) {
    if (android.os.Build.VERSION.SDK_INT < 30 || ctx.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE == 0) return
    runCatching {
        val exit = ctx.getSystemService(android.app.ActivityManager::class.java).getHistoricalProcessExitReasons(null, 0, 6)
            .firstOrNull { it.reason == android.app.ApplicationExitInfo.REASON_ANR } ?: return
        val lines = exit.traceInputStream?.bufferedReader()?.useLines { l -> l.dropWhile { !it.startsWith("\"main\"") }.take(45).toList() }.orEmpty()
        lines.forEach { android.util.Log.w("BambooFreeze", it) }
    }
}

/** A page of the phone's own: its name on top, a way back, and room for the thumb at the bottom. */
@Composable
internal fun PageFrame(title: String, onBack: () -> Unit, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().backdrop().statusBarsPadding()) {
        PageTop(title, onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 24.dp)) {
            Spacer(Modifier.height(8.dp))
            content()
        }
    }
}

@Preview
@Composable
private fun PageFramePreview() { BambooTheme { PageFrame("A page", {}) { Text("What it holds", Modifier.padding(20.dp), color = Bamboo.Ink) } } }
