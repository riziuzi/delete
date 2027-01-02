package com.riziuzi.bamboo.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Landscape
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Park
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Timelapse
import androidx.compose.material.icons.rounded.WbTwilight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

/** The side panel's destinations (handbook Ch 18.7, step 10), named as the handbook names them. */
enum class Tab(val label: String, val icon: ImageVector) {
    GROVE("Home", Icons.Rounded.Spa),
    /** Round 15: the night note's way in; it opens [CHECK_TODAY] (the Night check is part of Today now). */
    NIGHT_CHECK("Today", Icons.Rounded.Checklist),
    /** Round 15 (your close): Today, Check today and Night check as one screen (the calendar day, settled in a sheet). */
    CHECK_TODAY("Today", Icons.Rounded.Checklist),
    /** The week of skies, one per day of check-ins (opened from Check today, not listed in the side panel). */
    SKIES("Skies", Icons.Rounded.AutoAwesome),
    MOUNTAIN("Terraced Mountain", Icons.Rounded.Landscape),
    STATS("Habit Analytics", Icons.Rounded.BarChart),
    WORLD("World & coins", Icons.Rounded.Public),
    SCHEDULE("Schedule", Icons.Rounded.CalendarMonth),
    /** Voice settings: language, packs, mic test, writing, commands, mic sound, timing. Opened from Settings. */
    VOICE("Voice", Icons.Rounded.Mic),
    /** How the home draws the day (lantern arc or Saturn ring), and the focus sound. */
    SETTINGS("Settings", Icons.Rounded.Settings),
    /** A practice copy for trying out future days (listed under the tools at the bottom of the side panel). */
    TEST("Test", Icons.Rounded.Science),
    /** The growing tree, to try out its motion (listed under the tools). */
    TREE_LAB("Tree lab", Icons.Rounded.Park),
    /** The home screen's look with the new plant species growing on a practice timer (listed under the tools). */
    TEST_HOME("Test home", Icons.Rounded.Home),
    /** Creativity: the day's schedule as lanterns over the island (listed under the tools). */
    LANTERN_SKY("Lantern sky", Icons.Rounded.AutoAwesome),
}

/** Opens the side panel; each screen's top-left menu button calls it. */
val LocalOpenMenu = staticCompositionLocalOf<() -> Unit> { {} }

/** Switches to another screen (for example from the grove's next-block line to the Schedule). */
val LocalGoTo = staticCompositionLocalOf<(Tab) -> Unit> { {} }

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // The volume buttons change what the sounds of the pages follow. The alarm and the start of a block have the alarm volume.
        volumeControlStream = android.media.AudioManager.STREAM_MUSIC
        if (savedInstanceState == null && com.riziuzi.bamboo.core.CrashLog.shouldTell(this) && !com.riziuzi.bamboo.web.Choices.store(this)) {
            android.widget.Toast.makeText(this, "Bamboo closed by itself last time. What happened is in Test.", android.widget.Toast.LENGTH_LONG).show()
        }
        // Built again after Android had closed it: the page that was asked for then is not asked for again.
        if (savedInstanceState != null) intent?.removeExtra("open")
        AppLook.start(this)
        Backdrop.start(this)
        setContent { FollowLook(); BambooTheme { AppRoot() } }
    }

    private var toldStop = 0L

    override fun onStart() {
        super.onStart()
        shown = true
        // Round 16: was Bamboo force-stopped while an alarm rang? (Settings › Morning then shows the fix.)
        com.riziuzi.bamboo.sleep.AlarmGuard.checkLastExit(this)
        com.riziuzi.bamboo.sleep.AlarmGuard.forceStoppedAt(this).takeIf { it > 0L && it != toldStop }?.let {
            toldStop = it
            android.widget.Toast.makeText(this, "Your phone closed the alarm. See Settings › Morning.", android.widget.Toast.LENGTH_LONG).show()
        }
        // Opened while the alarm should be ringing, after the phone stopped Bamboo: it rings again.
        if (com.riziuzi.bamboo.sleep.SleepEngine.state(this)?.ringing == true) com.riziuzi.bamboo.sleep.SleepService.ensure(this)
    }

    /**
     * Leaving Bamboo: the launcher icon is matched to the background (logo 2 with Woven), out of the way. Round 16:
     * while a sleep runs or an alarm rings, Bamboo also leaves the recent apps, so it can't be cleared (and so
     * force-stopped, on phones like yours) by accident in the night.
     */
    override fun onStop() {
        super.onStop()
        shown = false
        // Changing the icon closes the window it was started from, so not while another page of Bamboo is open.
        if (!com.riziuzi.bamboo.sleep.AlarmGuard.covered(this, anywhere = true)) AppIcon.match(this, Backdrop.woven)
        com.riziuzi.bamboo.sleep.AlarmGuard.leave(this)
    }

    /** Bamboo was already open: a notification asking for a screen (the night check) switches to it. */
    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.getStringExtra("open")?.let { OpenRequest.tab.value = it }
    }
}

/** Whether Bamboo itself is on the screen (then a block's end is shown there, not in a notification). */
@Volatile internal var shown = false

/** A screen asked for while Bamboo is open (by name of its [Tab]). */
object OpenRequest {
    val tab = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
}

/**
 * No bottom menu, as in Forest: the screen is only the grove and the study. Everything else is in a side panel
 * that slides in from the left when the ☰ button is tapped (or the left edge is swiped), over a 42% scrim.
 */
@Composable
fun BambooRoot() {
    val ctx = LocalContext.current
    val haptic = LocalHapticFeedback.current
    // A screen to open straight away can be named when Bamboo is started (the emulator checks open the Mountain).
    val startTab = remember {
        (ctx as? android.app.Activity)?.intent?.getStringExtra("open")?.let { n -> Tab.entries.firstOrNull { it.name == n } }
    }
    var tab by rememberSaveable { mutableStateOf(startTab ?: Tab.GROVE) }
    val asked by OpenRequest.tab.collectAsState()
    LaunchedEffect(asked) {
        val n = asked ?: return@LaunchedEffect
        Tab.entries.firstOrNull { it.name == n }?.let { tab = it }
        OpenRequest.tab.value = null
    }
    // Started from last time's look, so a reopened Bamboo shows the right screen and colours from the first frame.
    val lastLook = remember { savedLook(ctx) }
    var running by rememberSaveable { mutableStateOf(lastLook == Look.FOCUS || lastLook == Look.SLEEP) }
    var night by rememberSaveable { mutableStateOf(lastLook == Look.NIGHT || lastLook == Look.SLEEP) }
    // The side panel stays open or closed across a reopen (Ch 18.8 step 24).
    var panelOpen by rememberSaveable { mutableStateOf(false) }
    val panel = remember { Animatable(if (panelOpen) 1f else 0f) } // 0 closed, 1 open
    val panelShown by remember { derivedStateOf { panel.value > 0f } }
    val scope = rememberCoroutineScope()
    var lastTap by remember { mutableLongStateOf(0L) }
    var reviewGate by rememberSaveable { mutableStateOf(false) }
    var overlay by remember { mutableStateOf(false) }

    fun open() {
        val now = System.currentTimeMillis()
        if (now - lastTap < 250) return // no double triggers (step 30)
        lastTap = now
        panelOpen = true
        scope.launch { panel.animateTo(1f, Motion.noBounce()) }
    }
    fun close() {
        panelOpen = false
        // From wherever it is now, also mid-slide (Ch 18.8 step 23).
        scope.launch { panel.animateTo(0f, tween(220, easing = FastOutLinearInEasing)) }
    }

    // Back steps one layer at a time (Ch 18.5 step 11): a screen from the side panel goes back to the grove.
    // Composed before the screens, so a sheet or gate open on top of it is closed first.
    if (!running && tab != Tab.GROVE && !reviewGate) BackHandler {
        // Pages opened from another page go back to it; the rest go back to the grove.
        tab = when (tab) {
            Tab.VOICE -> Tab.SETTINGS
            Tab.SKIES -> Tab.CHECK_TODAY
            else -> Tab.GROVE
        }
    }

    // Status bar icons: light over the green grove and the gate, dark over the light panel and pages (step 8).
    val view = LocalView.current
    val darkIcons = !AppLook.night && !reviewGate && (panel.targetValue > 0.5f || (!running && tab != Tab.GROVE && tab != Tab.TREE_LAB && tab != Tab.TEST_HOME && tab != Tab.LANTERN_SKY && tab != Tab.SKIES))
    LaunchedEffect(darkIcons) {
        val window = (view.context as? android.app.Activity)?.window ?: return@LaunchedEffect
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = darkIcons
            isAppearanceLightNavigationBars = darkIcons
        }
    }
    val build = remember {
        runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName?.substringAfterLast('.') }.getOrNull()
    }

    val background by animateColorAsState(if (night) Bamboo.NightBottom else Bamboo.IdleBottom, tween(400), label = "root")
    BoxWithConstraints(Modifier.fillMaxSize().background(background)) {
        val width = min(300.dp, maxWidth * 0.8f)
        val widthPx = with(LocalDensity.current) { width.toPx() }

        CompositionLocalProvider(LocalOpenMenu provides { open() }, LocalGoTo provides { t -> tab = t }) {
            Crossfade(targetState = if (running) Tab.GROVE else tab, animationSpec = tween(200), label = "screen") { t ->
                when (t) {
                    Tab.GROVE -> GroveScreen(onRunningChange = { running = it }, onNightChange = { night = it }, onOverlayChange = { overlay = it })
                    Tab.MOUNTAIN -> MountainScreen()
                    Tab.STATS -> com.riziuzi.bamboo.ui.analytics.AnalyticsScreen()
                    Tab.WORLD -> WorldScreen()
                    Tab.SCHEDULE -> ScheduleScreen()
                    Tab.SETTINGS -> com.riziuzi.bamboo.ui.home.SettingsScreen()
                    Tab.NIGHT_CHECK, Tab.CHECK_TODAY -> TodayScreen()
                    Tab.SKIES -> com.riziuzi.bamboo.ui.checkin.SkiesScreen()
                    Tab.VOICE -> com.riziuzi.bamboo.ui.home.VoiceScreen(onBack = { tab = Tab.SETTINGS })
                    Tab.TEST -> TestScreen()
                    Tab.TREE_LAB -> TreeLabScreen()
                    Tab.TEST_HOME -> TestHomeScreen()
                    Tab.LANTERN_SKY -> com.riziuzi.bamboo.ui.lanterns.LanternSkyScreen()
                }
            }
        }

        // Screens that are only for testing carry a light red "test" mark.
        if (!running && tab in TEST_TABS) TestMark(Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 10.dp))

        // "Permissions" from the side panel: the same gate, to look at and change what Bamboo can use.
        ReviewGateOverlay(reviewGate) { reviewGate = false }

        // Left-edge swipe opens the panel (24 dp bezel, below the top bar so the ☰ button stays tappable).
        if (!running && !reviewGate && !(overlay && tab == Tab.GROVE)) {
            Box(
                Modifier.padding(top = 120.dp).width(24.dp).fillMaxHeight().pointerInput(widthPx) {
                    // Round 14: a flick carries on: quick and short still opens it all the way, slowing as it arrives.
                    val fl = Flick()
                    detectHorizontalDragGestures(
                        onDragStart = { fl.reset() },
                        onDragEnd = {
                            val v = fl.velocity().x / widthPx
                            panelOpen = panel.value + Motion.projected(v) > 0.5f
                            scope.launch { panel.animateTo(if (panelOpen) 1f else 0f, Motion.glide(), initialVelocity = v) }
                        },
                    ) { change, dx ->
                        change.consume()
                        fl.add(change)
                        scope.launch { panel.snapTo((panel.value + dx / widthPx).coerceIn(0f, 1f)) }
                    }
                }.testTag("menu-edge"),
            )
        }

        if (panelShown) {
            Box(
                // The scrim's shade is drawn from the slide position directly, so sliding redraws without recomposing.
                Modifier.fillMaxSize().drawBehind { drawRect(Color.Black, alpha = 0.42f * panel.value) }
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { close() }
                    .semantics { contentDescription = "Close navigation menu" }
                    .testTag("menu-scrim"),
            )
            Column(
                Modifier.width(width).fillMaxHeight()
                    .graphicsLayer { translationX = -widthPx * (1f - panel.value) }
                    .shadow(8.dp)
                    .background(Drawer.Surface)
                    .pointerInput(widthPx) {
                        val fl = Flick()
                        detectHorizontalDragGestures(
                            onDragStart = { fl.reset() },
                            onDragEnd = {
                                val v = fl.velocity().x / widthPx
                                panelOpen = panel.value + Motion.projected(v) > 0.5f
                                scope.launch { panel.animateTo(if (panelOpen) 1f else 0f, Motion.glide(), initialVelocity = v) }
                            },
                        ) { change, dx ->
                            change.consume()
                            fl.add(change)
                            scope.launch { panel.snapTo((panel.value + dx / widthPx).coerceIn(0f, 1f)) }
                        }
                    }
                    .statusBarsPadding().navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .testTag("menu-panel"),
            ) {
                // You on top: your plant, the good days in a row and the coins (round 6).
                val coins = rememberLocal("coins", eager = true) { com.riziuzi.bamboo.data.BambooDb.get(ctx).dao().coinBalance() }?.value
                val lines = rememberPanelLines(ctx, panelShown to tab)
                Spacer(Modifier.height(12.dp))
                PanelHeader(lines.plant, lines.goodDays, coins)
                // Under Terraced Mountain: its tier and plots, read from the phone (Ch 18.7 step 42).
                val world = rememberLocal("world") { com.riziuzi.bamboo.world.WorldEngine.flow(ctx) }?.value
                val mountainSub = world?.let { "Tier ${it.islandTier} · ${it.planted} plot${if (it.planted == 1) "" else "s"}" }
                fun go(t: Tab) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    tab = t
                    close()
                }
                @Composable
                fun row(t: Tab, sub: String? = null, badge: Int = 0) =
                    PanelRow(t.label, t.icon, selected = t == tab || (t == Tab.CHECK_TODAY && tab == Tab.NIGHT_CHECK), tag = "nav-${t.name.lowercase()}", sub = sub, badge = badge) { go(t) }
                // Grouped, with live lines (round 6, design 1).
                PanelGroup("Today")
                row(Tab.GROVE)
                row(Tab.CHECK_TODAY, if (lines.heardToday > 0) "${lines.heardToday} heard" else null, badge = lines.nightWaiting)
                PanelGroup("Plan")
                row(Tab.SCHEDULE, lines.next?.let { "next $it" })
                row(Tab.STATS, lines.focusToday)
                PanelGroup("Grow")
                // The line's space is kept from the start, so the panel never shifts when it arrives (Ch 18.5 step 17).
                row(Tab.MOUNTAIN, mountainSub ?: " ")
                row(Tab.WORLD)
                PanelGroup("You")
                row(Tab.SETTINGS)
                PanelRow("Permissions", Icons.Rounded.Lock, selected = false, tag = "nav-permissions") {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    close()
                    reviewGate = true
                }
                // Only for testing, folded together at the bottom in light red.
                PanelGroup("Test")
                PanelRow("Try the check-in", Icons.Rounded.Mic, selected = false, tag = "nav-try-checkin", test = true) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    close()
                    ctx.startActivity(CheckInActivity.test(ctx))
                }
                // Try the alarm: the whole morning now (sun, sounds, camera, 3 push-ups); nothing saved.
                PanelRow("Try the alarm", Icons.Rounded.WbTwilight, selected = false, tag = "nav-try-alarm", sub = "The whole morning, now", test = true) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    close()
                    ctx.startActivity(PushupGateActivity.test(ctx))
                }
                // A 1-minute session: a real block from the dive to the check-in and the result; it never counts.
                PanelRow("A 1-minute session", Icons.Rounded.Timelapse, selected = false, tag = "nav-minute", sub = "Start to finish in a minute", test = true) {
                    go(Tab.GROVE)
                    scope.launch {
                        val plant = com.riziuzi.bamboo.ui.plants.PlantShop.now(ctx).chosen
                        if (com.riziuzi.bamboo.focus.FocusEngine.startTest(ctx, plant) != null) com.riziuzi.bamboo.focus.FocusService.start(ctx)
                    }
                }
                PanelRow(Tab.TREE_LAB.label, Tab.TREE_LAB.icon, selected = tab == Tab.TREE_LAB, tag = "nav-tree-lab", test = true) { go(Tab.TREE_LAB) }
                PanelRow(Tab.TEST_HOME.label, Tab.TEST_HOME.icon, selected = tab == Tab.TEST_HOME, tag = "nav-test-home", sub = "New plants on the home screen", test = true) { go(Tab.TEST_HOME) }
                PanelRow(Tab.LANTERN_SKY.label, Tab.LANTERN_SKY.icon, selected = tab == Tab.LANTERN_SKY, tag = "nav-lantern-sky", sub = "Creativity · your day as lanterns", test = true) { go(Tab.LANTERN_SKY) }
                // Test: the practice copy for trying out future days (its line says when it is on).
                PanelRow(
                    Tab.TEST.label, Tab.TEST.icon, selected = tab == Tab.TEST, tag = "nav-test",
                    sub = if (com.riziuzi.bamboo.sandbox.Sandbox.isOn(ctx)) "On · practice copy" else null, test = true,
                ) { go(Tab.TEST) }
                Spacer(Modifier.height(40.dp))
                Text(
                    "Bamboo Sanctuary" + (build?.let { " • build $it" } ?: ""),
                    fontSize = 12.sp, color = Drawer.Footer,
                    modifier = Modifier.padding(start = 24.dp, bottom = 20.dp),
                )
            }
        }
        // The open panel is the top layer: Back closes it first. (Composed when it opens, so it is the newest.)
        if (panel.targetValue > 0f) BackHandler { close() }
    }
}

@Composable
private fun ReviewGateOverlay(visible: Boolean, onClose: () -> Unit) {
    androidx.compose.animation.AnimatedVisibility(
        visible,
        enter = androidx.compose.animation.slideInHorizontally(tween(300)) { it } + androidx.compose.animation.fadeIn(tween(200)),
        exit = androidx.compose.animation.slideOutHorizontally(tween(260)) { it } + androidx.compose.animation.fadeOut(tween(200)),
    ) {
        PermissionGate(GatePurpose.REVIEW, onReady = {}, onQuit = onClose)
    }
}

/** The tabs that are only for testing (light red in the side panel, with a "test" mark on the screen). */
val TEST_TABS = setOf(Tab.TEST, Tab.TREE_LAB, Tab.TEST_HOME, Tab.LANTERN_SKY)

/** Light red: the colour of everything that is only for testing. */
object TestRed {
    val Light get() = dayNight(Color(0xFFFFE4E1), Color(0xFF3A1714))
    val Ink get() = dayNight(Color(0xFFB3392E), Color(0xFFFF9A8E))
}

/** A small light red "test" pill for screens and pop-ups that are only for testing. */
@Composable
fun TestMark(modifier: Modifier = Modifier) {
    Box(
        modifier.clip(RoundedCornerShape(50)).background(TestRed.Light).padding(horizontal = 10.dp, vertical = 3.dp).testTag("test-mark"),
        contentAlignment = Alignment.Center,
    ) { Text("test", fontSize = 11.sp, fontWeight = FontWeight.Medium, color = TestRed.Ink) }
}

@Preview
@Composable
private fun TestMarkPreview() {
    TestMark()
}

/** The ☰ button at the top-left of every screen (48 dp target). */
@Composable
fun MenuButton(tint: Color, enabled: Boolean = true) {
    val open = LocalOpenMenu.current
    Box(
        Modifier.size(48.dp).clip(CircleShape).clickable(enabled = enabled, onClick = open)
            .semantics { contentDescription = "Open navigation menu" }.testTag("menu"),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Rounded.Menu, contentDescription = null, tint = tint, modifier = Modifier.size(24.dp))
    }
}
