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
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Checklist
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
    GROVE("Focus Grove", Icons.Rounded.Spa),
    /** The half hours whose check-in went unanswered, to answer ✓ or ✕ (round 3). */
    NIGHT_CHECK("Night check", Icons.Rounded.Bedtime),
    /** Every check-in today with the words it heard (round 3, from Utho). */
    CHECK_TODAY("Check today", Icons.Rounded.Checklist),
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
    /** The desk camera's photos of the last week, each with its time and whether a face was found. */
    DESK_PHOTOS("Desk photos", Icons.Rounded.PhotoCamera),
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

private object Drawer {
    val Surface = Color(0xFFF7FAF8)
    val ActivePill = Color(0xFFE4F3EB)
    val ActiveText = Color(0xFF257A57)
    val Text = Color(0xFF2E3A35)
    val IconTone = Color(0xFF687871)
    val Divider = Color(0xFFE4ECE8)
    val Footer = Color(0xFF8C9B94)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null && com.riziuzi.bamboo.core.CrashLog.shouldTell(this)) {
            android.widget.Toast.makeText(this, "Bamboo closed by itself last time. What happened is in Test.", android.widget.Toast.LENGTH_LONG).show()
        }
        setContent { BambooTheme { BambooRoot() } }
    }

    /** Bamboo was already open: a notification asking for a screen (the night check) switches to it. */
    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.getStringExtra("open")?.let { OpenRequest.tab.value = it }
    }
}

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
    val darkIcons = !reviewGate && (panel.targetValue > 0.5f || (!running && tab != Tab.GROVE && tab != Tab.TREE_LAB && tab != Tab.TEST_HOME && tab != Tab.LANTERN_SKY && tab != Tab.DESK_PHOTOS && tab != Tab.NIGHT_CHECK && tab != Tab.SKIES))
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
                    Tab.STATS -> StatsScreen()
                    Tab.WORLD -> WorldScreen()
                    Tab.SCHEDULE -> ScheduleScreen()
                    Tab.SETTINGS -> com.riziuzi.bamboo.ui.home.SettingsScreen()
                    Tab.NIGHT_CHECK -> NightCheckScreen(onClose = { tab = Tab.GROVE })
                    Tab.CHECK_TODAY -> CheckTodayScreen()
                    Tab.SKIES -> com.riziuzi.bamboo.ui.checkin.SkiesScreen()
                    Tab.VOICE -> com.riziuzi.bamboo.ui.home.VoiceScreen(onBack = { tab = Tab.SETTINGS })
                    Tab.DESK_PHOTOS -> DeskPhotosScreen(onClose = { tab = Tab.GROVE })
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
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            panelOpen = panel.value > 0.35f
                            scope.launch { if (panelOpen) panel.animateTo(1f, Motion.noBounce()) else panel.animateTo(0f, tween(220)) }
                        },
                    ) { change, dx ->
                        change.consume()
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
                        detectHorizontalDragGestures(
                            onDragEnd = {
                                panelOpen = panel.value >= 0.7f
                                scope.launch { if (!panelOpen) panel.animateTo(0f, tween(220)) else panel.animateTo(1f, Motion.noBounce()) }
                            },
                        ) { change, dx ->
                            change.consume()
                            scope.launch { panel.snapTo((panel.value + dx / widthPx).coerceIn(0f, 1f)) }
                        }
                    }
                    .statusBarsPadding().navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .testTag("menu-panel"),
            ) {
                Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 16.dp, top = 20.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(36.dp).clip(CircleShape).background(Drawer.ActivePill), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Spa, contentDescription = null, tint = Drawer.ActiveText, modifier = Modifier.size(20.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("Bamboo", style = MaterialTheme.typography.titleLarge, color = Drawer.Text)
                        Text("Study · sleep · grow", style = MaterialTheme.typography.bodyMedium, color = Drawer.IconTone)
                    }
                }
                // Under Terraced Mountain: its tier and plots, read from the phone (Ch 18.7 step 42).
                val world = rememberLocal("world") { com.riziuzi.bamboo.world.WorldEngine.flow(ctx) }?.value
                val mountainSub = world?.let { "Tier ${it.islandTier} · ${it.planted} plot${if (it.planted == 1) "" else "s"}" }
                // The Night check's red count: the half hours still waiting for ✓ or ✕.
                val nightCount = remember(panelShown, tab) { com.riziuzi.bamboo.focus.Attendance.open(ctx).size }
                Tab.entries.filter { it !in TEST_TABS && it != Tab.SKIES && it != Tab.VOICE }.forEach { t ->
                    PanelRow(
                        t.label, t.icon, selected = t == tab, tag = "nav-${t.name.lowercase()}",
                        // The line's space is kept from the start, so the panel never shifts when it arrives (Ch 18.5 step 17).
                        sub = if (t == Tab.MOUNTAIN) mountainSub ?: " " else null,
                        badge = if (t == Tab.NIGHT_CHECK) nightCount else 0,
                    ) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        tab = t
                        close()
                    }
                }
                Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth().height(1.dp).background(Drawer.Divider))
                PanelRow("Try the check-in", Icons.Rounded.Mic, selected = false, tag = "nav-try-checkin", test = true) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    close()
                    ctx.startActivity(CheckInActivity.test(ctx))
                }
                PanelRow(Tab.TREE_LAB.label, Tab.TREE_LAB.icon, selected = tab == Tab.TREE_LAB, tag = "nav-tree-lab", test = true) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    tab = Tab.TREE_LAB
                    close()
                }
                PanelRow(Tab.TEST_HOME.label, Tab.TEST_HOME.icon, selected = tab == Tab.TEST_HOME, tag = "nav-test-home", sub = "New plants on the home screen", test = true) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    tab = Tab.TEST_HOME
                    close()
                }
                PanelRow(Tab.LANTERN_SKY.label, Tab.LANTERN_SKY.icon, selected = tab == Tab.LANTERN_SKY, tag = "nav-lantern-sky", sub = "Creativity · your day as lanterns", test = true) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    tab = Tab.LANTERN_SKY
                    close()
                }
                PanelRow("Permissions", Icons.Rounded.Lock, selected = false, tag = "nav-permissions") {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    close()
                    reviewGate = true
                }
                // Test: the practice copy for trying out future days (its line says when it is on).
                PanelRow(
                    Tab.TEST.label, Tab.TEST.icon, selected = tab == Tab.TEST, tag = "nav-test",
                    sub = if (com.riziuzi.bamboo.sandbox.Sandbox.isOn(ctx)) "On · practice copy" else null, test = true,
                ) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    tab = Tab.TEST
                    close()
                }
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

@Composable
private fun PanelRow(
    label: String, icon: ImageVector, selected: Boolean, tag: String, sub: String? = null, badge: Int = 0,
    test: Boolean = false, onClick: () -> Unit,
) {
    Row(
        Modifier.padding(horizontal = 12.dp, vertical = 2.dp).fillMaxWidth().heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            // Only for testing: a light red background.
            .background(if (selected) Drawer.ActivePill else if (test) TestRed.Light else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(icon, contentDescription = null, tint = if (selected) Drawer.ActiveText else Drawer.IconTone, modifier = Modifier.size(22.dp))
        Column(Modifier.padding(vertical = if (sub == null) 12.dp else 8.dp)) {
            Text(label, fontSize = 14.5.sp, fontWeight = FontWeight.Medium, color = if (selected) Drawer.ActiveText else Drawer.Text)
            if (sub != null) Text(sub, fontSize = 12.sp, color = Drawer.Footer, modifier = Modifier.testTag("$tag-sub"))
        }
        if (badge > 0) {
            Spacer(Modifier.weight(1f))
            Box(
                Modifier.heightIn(min = 19.dp).widthIn(min = 19.dp).clip(CircleShape).background(Color(0xFFFF7468)).padding(horizontal = 5.dp).testTag("$tag-badge"),
                contentAlignment = Alignment.Center,
            ) { Text("$badge", fontSize = 11.sp, color = Color.White, fontWeight = FontWeight.Medium) }
        }
    }
}

/** The tabs that are only for testing (light red in the side panel, with a "test" mark on the screen). */
val TEST_TABS = setOf(Tab.TEST, Tab.TREE_LAB, Tab.TEST_HOME, Tab.LANTERN_SKY)

/** Light red: the colour of everything that is only for testing. */
object TestRed {
    val Light = Color(0xFFFFE4E1)
    val Ink = Color(0xFFB3392E)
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

@Preview(widthDp = 300)
@Composable
private fun PanelRowTestPreview() {
    Column(Modifier.background(Drawer.Surface)) {
        PanelRow("Habit Analytics", Icons.Rounded.BarChart, selected = false, tag = "a") {}
        PanelRow("Tree lab", Icons.Rounded.Park, selected = false, tag = "b", test = true) {}
    }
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
