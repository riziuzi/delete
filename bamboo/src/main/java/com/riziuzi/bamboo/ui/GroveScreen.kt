package com.riziuzi.bamboo.ui

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.riziuzi.bamboo.core.BlockStatus
import com.riziuzi.bamboo.core.BlockType
import com.riziuzi.bamboo.core.Rules
import com.riziuzi.bamboo.data.ActiveRow
import com.riziuzi.bamboo.data.BambooDb
import com.riziuzi.bamboo.data.BlockRow
import com.riziuzi.bamboo.data.SessionRow
import com.riziuzi.bamboo.desk.DeskCheck
import com.riziuzi.bamboo.focus.CheckIns
import com.riziuzi.bamboo.focus.FocusEngine
import com.riziuzi.bamboo.focus.FocusService
import com.riziuzi.bamboo.focus.FocusTiming
import com.riziuzi.bamboo.focus.Notifications
import com.riziuzi.bamboo.sleep.SleepEngine
import com.riziuzi.bamboo.sleep.SleepService
import com.riziuzi.bamboo.text.Subjects
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

private fun uiPrefs(ctx: Context) = ctx.getSharedPreferences("ui", Context.MODE_PRIVATE)

/** "1:59:42" or "24:13". */
fun clock(ms: Long): String {
    val s = (ms.coerceAtLeast(0) + 999) / 1000
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%02d:%02d".format(m, sec)
}

/** How the grove looks: idle (sunlit), night (sleep chosen), focus (forest-teal) or sleeping. */
enum class Look { IDLE, NIGHT, FOCUS, SLEEP }

/**
 * The look the grove had last time. A reopened Bamboo starts in these colours before the database has answered,
 * so it never flashes the idle grove over a running block (handbook Ch 18.8).
 */
fun savedLook(ctx: Context): Look =
    runCatching { Look.valueOf(uiPrefs(ctx).getString("look", null) ?: Look.IDLE.name) }.getOrDefault(Look.IDLE)

/** What the lower half of the grove shows. WAIT = nothing yet (only before the very first read). */
private enum class Part { WAIT, IDLE, FOCUS, SLEEP }

private val PendingSleepSaver = Saver<MutableState<SleepPlan?>, List<Int>>(
    save = { s -> s.value?.let { listOf(if (it.nap) 1 else 0, it.wakeMinuteOfDay, it.napMinutes) } },
    restore = { l -> mutableStateOf<SleepPlan?>(SleepPlan(l[0] == 1, l[1], l[2])) },
)

/** Mint sheet and calm ink (handbook Ch 18.3 step 1, Ch 18.5 step 4). */
private object SheetTone {
    val Mint = Color(0xFFE8F4EE)
    val Handle = Color(0xFFC9D8D0)
    val Ink = Color(0xFF23302A)
}

/** The home screen: the floating grove, the length, and one Start button (Ch 1, Ch 17 and Ch 18.3). */
@Composable
fun GroveScreen(
    onRunningChange: (Boolean) -> Unit,
    onNightChange: (Boolean) -> Unit = {},
    onOverlayChange: (Boolean) -> Unit = {},
) {
    val ctx = LocalContext.current
    val dao = remember { BambooDb.get(ctx).dao() }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val goTo = LocalGoTo.current

    // Local-first (Ch 18.5): what the phone's database said last is on screen in the first frame.
    val latestL = rememberLocal("latestBlock", eager = true) { dao.latestBlock() }
    val activeL = rememberLocal("active", eager = true) { dao.activeFlow() }
    val coinsL = rememberLocal("coins", eager = true) { dao.coinBalance() }
    val planItems = rememberLocal("plan", eager = true) { dao.planFlow() }?.value ?: emptyList()
    val tagsL = rememberLocal("tags", eager = true) { dao.tagsFlow() }
    val loaded = latestL != null && activeL != null
    val latest = latestL?.value
    val active = activeL?.value
    val sessionsOf = latest?.clientEventId
    val sessions = rememberLocal("sessions:$sessionsOf") {
        if (sessionsOf == null) flowOf(emptyList()) else dao.sessionsOfFlow(sessionsOf)
    }?.value ?: emptyList()

    val prefs = remember { uiPrefs(ctx) }
    var minutes by rememberSaveable { mutableIntStateOf(Rules.snapMinutes(prefs.getInt("minutes", 60))) }
    var dismissed by remember { mutableStateOf(prefs.getString("dismissedResult", null)) }
    var cancelledAt by remember { mutableLongStateOf(prefs.getLong("cancelledAt", 0L)) }
    var showSheet by rememberSaveable { mutableStateOf(false) }
    var showSleepSheet by rememberSaveable { mutableStateOf(false) }
    var mode by rememberSaveable { mutableStateOf(prefs.getString("mode", BlockType.FOCUS.name) ?: BlockType.FOCUS.name) }
    var plan by remember {
        mutableStateOf(SleepPlan(prefs.getBoolean("nap", false), prefs.getInt("wakeMinute", 6 * 60 + 30), prefs.getInt("napMinutes", 30)))
    }
    // The calm end sheet (replaces Android's plain dialog, Ch 18.3).
    var endSheet by rememberSaveable { mutableStateOf(false) }
    var pendingStart by rememberSaveable { mutableStateOf<Int?>(null) }
    var pendingSleep by rememberSaveable(saver = PendingSleepSaver) { mutableStateOf<SleepPlan?>(null) }
    // The permission gate (Ch 18.2) opens before a block when something it needs is off.
    var gate by rememberSaveable { mutableStateOf<GatePurpose?>(null) }
    // Tags (Ch 18.6): the tag picked here is the check-in's guess when an answer names no subject.
    val tags = tagsL?.value
    var chosenTag by remember { mutableStateOf(Subjects.chosen(ctx)) }
    var showTags by rememberSaveable { mutableStateOf(false) }
    var deskWanted by remember { mutableStateOf(DeskCheck.wanted(ctx)) }
    val chosenRow = tags?.firstOrNull { it.name == chosenTag }
    // A quiet 2-second note at the top ("Cancelled · nothing was counted").
    var pill by remember { mutableStateOf<String?>(null) }

    // ----- what the grove shows -----
    val dbRunning = latest?.status == BlockStatus.IN_PROGRESS.name
    val lastLook = remember { savedLook(ctx) }
    val look = when {
        // Before the very first read (a cold start): last time's look, so a running block is not shown as idle.
        !loaded -> if (lastLook == Look.FOCUS || lastLook == Look.SLEEP) lastLook else if (mode == BlockType.SLEEP_WAKE.name) Look.NIGHT else Look.IDLE
        dbRunning && latest?.blockType == BlockType.SLEEP_WAKE.name -> Look.SLEEP
        dbRunning -> Look.FOCUS
        mode == BlockType.SLEEP_WAKE.name -> Look.NIGHT
        else -> Look.IDLE
    }
    LaunchedEffect(look, loaded) { if (loaded) prefs.edit().putString("look", look.name).apply() }
    val running = look == Look.FOCUS || look == Look.SLEEP
    val night = look == Look.NIGHT || look == Look.SLEEP
    LaunchedEffect(running) {
        onRunningChange(running)
        if (!running) endSheet = false // the block ended by itself while the sheet was open
    }
    LaunchedEffect(night) { onNightChange(night) }
    // A sheet or the gate is over the grove: the side panel's edge swipe steps aside so it can't catch their taps.
    val overlay = showTags || gate != null
    LaunchedEffect(overlay) { onOverlayChange(overlay) }

    // The running block, kept for the moment its controls fade out after it ends.
    val runningBlock = latest?.takeIf { dbRunning }
    var lastRunning by remember { mutableStateOf(runningBlock) }
    var lastActive by remember { mutableStateOf(active) }
    SideEffect {
        if (runningBlock != null) lastRunning = runningBlock
        if (active != null) lastActive = active
    }

    // Put a running block back on track when the app opens (the phone may have stopped the service).
    LaunchedEffect(Unit) {
        if (FocusEngine.recover(ctx) != null) FocusService.start(ctx)
        if (SleepEngine.recover(ctx) != null) SleepService.start(ctx)
        // Day 1 gets the starter plan (Ch 1); the next planned block's alarms are set again.
        com.riziuzi.bamboo.plan.DayPlan.seedIfNew(ctx)
        com.riziuzi.bamboo.plan.DayPlan.reschedule(ctx)
        Subjects.seedIfNew(ctx)
    }

    fun beginSleep(p: SleepPlan) {
        plan = p
        prefs.edit().putBoolean("nap", p.nap).putInt("wakeMinute", p.wakeMinuteOfDay).putInt("napMinutes", p.napMinutes).apply()
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        scope.launch {
            SleepEngine.start(ctx, p.wakeAt(System.currentTimeMillis()), p.nap)
            SleepService.start(ctx)
        }
    }

    fun requestSleep(p: SleepPlan) {
        if (gateReady(ctx, GatePurpose.SLEEP)) beginSleep(p) else {
            pendingSleep = p
            gate = GatePurpose.SLEEP
        }
    }

    // Start focus (Ch 18.3): a firm haptic and a soft chime at the moment of the tap; the grove deepens to
    // forest-teal while the controls change over.
    fun begin(m: Int, desk: Boolean = DeskCheck.wanted(ctx)) {
        minutes = m
        prefs.edit().putInt("minutes", m).apply()
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        UiSounds.start(ctx)
        scope.launch {
            val id = FocusEngine.start(ctx, m)
            FocusService.start(ctx)
            // The desk camera has to start now, while Bamboo is on screen (Android's rule for the camera).
            if (desk) DeskCheck.start(ctx, id)
        }
    }

    var lastStartTap by remember { mutableLongStateOf(0L) }
    fun requestStart(m: Int) {
        val t = SystemClock.uptimeMillis()
        if (t - lastStartTap < 250) return // a quick double tap starts once (step 31)
        lastStartTap = t
        val purpose = if (DeskCheck.wanted(ctx)) GatePurpose.FOCUS_DESK else GatePurpose.FOCUS
        if (gateReady(ctx, purpose)) begin(m) else {
            pendingStart = m
            gate = purpose
        }
    }

    // "Cancel (9)": in the first seconds the block is removed as if it never started (Ch 18.3 step 23).
    fun cancelInGrace() {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        UiSounds.cancel(ctx)
        val t = System.currentTimeMillis()
        cancelledAt = t
        prefs.edit().putLong("cancelledAt", t).apply()
        FocusService.cancel(ctx)
        pill = "Cancelled · nothing was counted"
    }

    // One-second ticker for the running countdown; it rests while Bamboo is in the background (Ch 18.3 step 49).
    val visible = rememberStarted()
    val tick by produceState(System.currentTimeMillis(), running, visible) {
        if (!running || !visible) return@produceState
        while (true) {
            value = System.currentTimeMillis()
            if (Motion.calm) break
            delay(1000)
        }
    }
    // Tests stop the ticker (calm mode); then the time is read whenever the screen redraws.
    val now = if (Motion.calm) System.currentTimeMillis() else tick

    // ----- look -----
    val top by animateColorAsState(
        when (look) { Look.NIGHT, Look.SLEEP -> Bamboo.NightTop; Look.FOCUS -> Bamboo.ActiveTop; Look.IDLE -> Bamboo.IdleTop }, tween(420), label = "top",
    )
    val bottom by animateColorAsState(
        when (look) { Look.NIGHT, Look.SLEEP -> Bamboo.NightBottom; Look.FOCUS -> Bamboo.ActiveBottom; Look.IDLE -> Bamboo.IdleBottom }, tween(420), label = "bottom",
    )
    val beamAlpha by animateFloatAsState(if (night) 0f else if (running) 0.7f else 0.35f, tween(420), label = "beams")
    val moonAlpha by animateFloatAsState(if (night) 1f else 0f, tween(420), label = "moon")
    val bubbleAlpha by animateFloatAsState(if (running) 0f else 1f, tween(360), label = "bubble")
    // The sprout's ground light blooms a little as focus begins, then settles (Ch 18.3 step 34).
    val spot by animateFloatAsState(
        if (running) 0.55f else 0f,
        if (running) keyframes { durationMillis = 720; 0.61f at 360 } else tween(340),
        label = "spot",
    )
    val growScale by animateFloatAsState(if (running) 1.18f else 1f, Motion.noBounce(), label = "grow")
    val breath by breathe(0.75f, 1.15f, 8000, "beam-breath")
    val float by breathe(-4f, 4f, 3600, "float")
    val sway by breathe(-1.2f, 1.2f, 5200, "sway")

    val shownBlock = runningBlock ?: lastRunning
    val shownSessions = if (running) shownBlock?.completedSessions ?: 0 else sessionsToday(latest, sessions)
    val part = when {
        !loaded -> Part.WAIT
        look == Look.SLEEP -> Part.SLEEP
        look == Look.FOCUS -> Part.FOCUS
        else -> Part.IDLE
    }

    Box(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(top, bottom))).testTag("grove"),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            with(GroveArt) {
                beams(0.10f * beamAlpha * breath)
                moon(Offset(size.width * 0.8f, size.height * 0.2f), size.width * 0.045f, moonAlpha)
            }
        }

        BoxWithConstraints(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            // The island stays where it is while the controls under it change; it glides lower (towards the
            // middle of the screen) while a block runs (Ch 18.3 step 13). The gaps never squeeze the controls.
            val islandSize = maxWidth * 0.62f
            val room = maxHeight - 56.dp - islandSize - 28.dp
            val idleGap = (maxHeight * 0.07f).coerceAtMost((room - 500.dp).coerceAtLeast(0.dp))
            val runGap = (maxHeight * 0.19f).coerceAtMost((room - 270.dp).coerceAtLeast(0.dp))
            val gap by animateDpAsState(if (running) runGap else idleGap, tween(420, easing = FastOutSlowInEasing), label = "gap")

            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                TopRow(coins = coinsL?.value, faded = running)
                Spacer(Modifier.height(gap))

                Box(Modifier.size(islandSize).offset(y = float.dp), contentAlignment = Alignment.Center) {
                    Canvas(Modifier.fillMaxSize().testTag("island")) {
                        val c = Offset(size.width / 2, size.height / 2)
                        val r = size.minDimension / 2
                        with(GroveArt) {
                            spotlight(Offset(c.x, c.y + r * 0.36f), r * 1.1f, spot)
                            bubble(c, r, bubbleAlpha)
                            val base = island(c, r * 0.82f * growScale)
                            grove(base, r * 0.82f * growScale, shownSessions.coerceAtLeast(1), sway)
                        }
                    }
                }

                Spacer(Modifier.height(28.dp))

                // The controls change over softly: the old ones fade, the new ones rise a little into place.
                AnimatedContent(
                    targetState = part,
                    transitionSpec = {
                        (fadeIn(tween(260, delayMillis = 100)) + slideInVertically(tween(320, delayMillis = 60, easing = FastOutSlowInEasing)) { it / 12 })
                            .togetherWith(fadeOut(tween(160)))
                    },
                    label = "controls",
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                ) { p ->
                    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                        when (p) {
                            Part.WAIT -> SlowNote(true)
                            Part.SLEEP -> {
                                val b = shownBlock
                                if (b != null) SleepRunning(b, now, onEnd = { endSheet = true }) else Spacer(Modifier.weight(1f))
                            }
                            Part.FOCUS -> {
                                val b = shownBlock
                                if (b != null) {
                                    FocusRunning(
                                        b, active ?: lastActive, sessions.filter { it.blockId == b.clientEventId }, now,
                                        graceLeft = if (b.queueId == null) FocusEngine.graceLeftSeconds(b.startedAtUtc, now, FocusTiming.graceMs(ctx)) else 0,
                                        onCancel = { cancelInGrace() },
                                        onEnd = { endSheet = true },
                                    )
                                } else {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                            Part.IDLE -> IdleControls(
                                mode = mode,
                                onMode = {
                                    mode = it
                                    prefs.edit().putString("mode", it).apply()
                                },
                                plan = plan,
                                minutes = minutes,
                                tagName = if (tags != null) chosenRow?.name else chosenTag,
                                tagColor = chosenRow?.let { tagColor(it.color) },
                                planItems = planItems,
                                onLength = { showSheet = true },
                                onSleepPlan = { showSleepSheet = true },
                                onTags = { showTags = true },
                                onStartFocus = { requestStart(minutes) },
                                onStartSleep = { requestSleep(plan) },
                                onNext = { goTo(Tab.SCHEDULE) },
                            )
                        }
                    }
                }
            }
        }

        CalmPill(pill, onGone = { pill = null }, Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 60.dp))

        EndSheet(
            visible = endSheet && running,
            sleeping = look == Look.SLEEP,
            block = shownBlock,
            onKeep = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                endSheet = false
            },
            onEnd = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                endSheet = false
                if (look == Look.SLEEP) SleepService.stop(ctx) else FocusService.stop(ctx)
            },
        )

        val ended = latest?.takeIf {
            loaded && it.status != BlockStatus.IN_PROGRESS.name && it.clientEventId != dismissed &&
                (it.endedAtUtc ?: 0L) > maxOf(System.currentTimeMillis() - 12 * 3_600_000L, cancelledAt)
        }
        fun dismissResult(e: BlockRow) {
            dismissed = e.clientEventId
            prefs.edit().putString("dismissedResult", e.clientEventId).apply()
        }
        AnimatedVisibility(ended != null, enter = fadeIn(tween(240)), exit = fadeOut(tween(200))) {
            val e = ended ?: return@AnimatedVisibility
            ResultCard(e, sessions.filter { it.blockId == e.clientEventId }) { dismissResult(e) }
        }
        // Back on the result = Done (one layer at a time, Ch 18.5 step 11).
        if (ended != null) BackHandler { dismissResult(ended) }
    }

    if (showSheet) {
        TimerSheet(
            minutes, onDismiss = { showSheet = false }, onStart = { requestStart(it) },
            desk = deskWanted,
            onDesk = {
                deskWanted = it
                DeskCheck.setWanted(ctx, it)
            },
        )
    }
    if (showSleepSheet) {
        SleepSheet(plan, onDismiss = { showSleepSheet = false }, onStart = { requestSleep(it) })
    }
    TagsSheet(
        visible = showTags,
        chosen = if (tags != null) chosenRow?.name else chosenTag,
        onChoose = { name ->
            Subjects.choose(ctx, name)
            chosenTag = name
        },
        onDismiss = { showTags = false },
    )
    AnimatedVisibility(
        gate != null,
        enter = slideInHorizontally(tween(300)) { it } + fadeIn(tween(200)),
        exit = slideOutHorizontally(tween(260)) { it } + fadeOut(tween(200)),
    ) {
        val purpose = gate ?: GatePurpose.REVIEW
        PermissionGate(
            purpose,
            onReady = {
                gate = null
                pendingStart?.let { begin(it) }
                pendingSleep?.let { beginSleep(it) }
                pendingStart = null
                pendingSleep = null
            },
            onQuit = {
                gate = null
                pendingStart = null
                pendingSleep = null
            },
            onWithoutDesk = {
                gate = null
                pendingStart?.let { begin(it, desk = false) }
                pendingStart = null
                pill = "Desk camera off for this block"
            },
        )
    }
    // The end sheet is the top layer while it is open: Back closes it and the block keeps going.
    if (endSheet && running) BackHandler { endSheet = false }
}

/** Sessions done today across blocks, for the idle grove (the island shows today's growth). */
private fun sessionsToday(latest: BlockRow?, sessions: List<SessionRow>): Int {
    if (latest == null) return 1
    return if (latest.habitDay == java.time.LocalDate.now().toString()) latest.completedSessions else 1
}

@Composable
private fun TopRow(coins: Int?, faded: Boolean) {
    val alpha by animateFloatAsState(if (faded) 0.55f else 1f, tween(200), label = "chrome")
    Row(
        Modifier.fillMaxWidth().height(56.dp).padding(start = 4.dp, end = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The side-panel button (handbook Ch 18.7). It steps aside while a block runs, so focus stays calm.
        AnimatedVisibility(!faded, enter = fadeIn(tween(200)), exit = fadeOut(tween(200))) {
            MenuButton(tint = Color.White)
        }
        TestBadge(Modifier.padding(start = 4.dp))
        Spacer(Modifier.weight(1f))
        Row(
            Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.16f * alpha))
                .padding(horizontal = 12.dp, vertical = 6.dp).testTag("coins"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(14.dp).clip(CircleShape).background(Bamboo.Gold))
            Spacer(Modifier.width(6.dp))
            Text(coins?.toString() ?: "", style = TabularDigits.copy(fontSize = 15.sp, fontWeight = FontWeight.Medium), color = Color.White.copy(alpha = alpha))
        }
    }
}

/** The idle grove's controls: Focus or Sleep, the length or wake-up time, the tag, and one Start button. */
@Composable
private fun ColumnScope.IdleControls(
    mode: String,
    onMode: (String) -> Unit,
    plan: SleepPlan,
    minutes: Int,
    tagName: String?,
    tagColor: Color?,
    planItems: List<com.riziuzi.bamboo.data.PlanItem>,
    onLength: () -> Unit,
    onSleepPlan: () -> Unit,
    onTags: () -> Unit,
    onStartFocus: () -> Unit,
    onStartSleep: () -> Unit,
    onNext: () -> Unit,
) {
    Segmented(listOf("Focus", "Sleep"), if (mode == BlockType.SLEEP_WAKE.name) 1 else 0, light = false) {
        onMode(if (it == 1) BlockType.SLEEP_WAKE.name else BlockType.FOCUS.name)
    }
    Spacer(Modifier.height(18.dp))
    if (mode == BlockType.SLEEP_WAKE.name) {
        val wakeAt = plan.wakeAt(System.currentTimeMillis())
        Text(clockTime(wakeAt), style = MaterialTheme.typography.displayLarge, color = Color.White, modifier = Modifier.testTag("wake-time"))
        Text(
            if (plan.nap) "${lengthLabel(plan.napMinutes)} nap · wake with ${Rules.WAKE_PUSHUPS} push-ups"
            else "${untilLabel(System.currentTimeMillis(), wakeAt)} of sleep · wake with ${Rules.WAKE_PUSHUPS} push-ups",
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.75f),
        )
        Spacer(Modifier.height(20.dp))
        Pill(
            text = if (plan.nap) "Nap · ${lengthLabel(plan.napMinutes)}" else "Night · wake ${clockTime(wakeAt)}",
            modifier = Modifier.testTag("sleep-pill"),
            onClick = onSleepPlan,
        )
        Spacer(Modifier.height(26.dp))
        BigButton(if (plan.nap) "Start nap" else "Start sleep", Bamboo.NightBottom, Modifier.testTag("start-sleep"), onStartSleep)
    } else {
        Text(clock(minutes * 60_000L), style = MaterialTheme.typography.displayLarge, color = Color.White, modifier = Modifier.testTag("planned-length"))
        Text(sessionsLabel(minutes), style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.75f))
        Spacer(Modifier.height(20.dp))
        Pill(text = lengthLabel(minutes), modifier = Modifier.testTag("length-pill"), onClick = onLength)
        Spacer(Modifier.height(4.dp))
        TagPill(tagName, tagColor, onTags)
        Spacer(Modifier.height(10.dp))
        BigButton("Start focus", Bamboo.IdleBottom, Modifier.testTag("start"), onStartFocus)
    }
    NextBlockLine(planItems, onNext)
    Spacer(Modifier.weight(1f))
    FactCard(Modifier.padding(horizontal = 20.dp, vertical = 12.dp))
}

/** A focus block while it runs: time to the voice check, the sessions, and Cancel (first seconds) or End block. */
@Composable
private fun ColumnScope.FocusRunning(
    b: BlockRow,
    a: ActiveRow?,
    sessions: List<SessionRow>,
    now: Long,
    graceLeft: Int,
    onCancel: () -> Unit,
    onEnd: () -> Unit,
) {
    val ctx = LocalContext.current
    val listening = a?.awaitingVoiceReply == true
    if (listening) {
        ListeningNote { a?.let { CheckIns.reopen(ctx, it.blockId, it.sessionIndex) } }
    } else {
        Text(
            clock((a?.sessionEndsAtUtc ?: (b.startedAtUtc + b.sessionMs)) - now),
            style = TabularDigits.copy(fontSize = 38.sp, fontWeight = FontWeight.Light),
            color = Color.White,
            modifier = Modifier.testTag("countdown"),
        )
        Text("until the voice check", style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.72f))
    }
    Spacer(Modifier.height(18.dp))
    SessionDots(done = b.completedSessions, total = b.targetSessions, current = a?.sessionIndex ?: b.completedSessions)
    Spacer(Modifier.height(10.dp))
    Text(
        "Session ${(a?.sessionIndex ?: b.completedSessions) + 1} of ${b.targetSessions}",
        style = MaterialTheme.typography.labelLarge,
        color = Color.White.copy(alpha = 0.85f),
        modifier = Modifier.testTag("session-label"),
    )
    // The desk camera line (Utho's): last check, photo deleted, next around.
    DeskCheck.line(ctx, b.clientEventId)?.let {
        Spacer(Modifier.height(6.dp))
        Text(
            it, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.72f),
            textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 24.dp).testTag("desk-line"),
        )
    }
    SubjectsRow(sessions)
    Spacer(Modifier.weight(1f))
    Crossfade(graceLeft > 0, animationSpec = tween(200), label = "grace") { inGrace ->
        if (inGrace) {
            GraceCancel(graceLeft, onCancel)
        } else {
            TextButton(onClick = onEnd, modifier = Modifier.height(48.dp).testTag("end-block")) {
                Text("End block", color = Color.White.copy(alpha = 0.75f), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
    Spacer(Modifier.height(24.dp))
}

/**
 * "Cancel (9)" under a block that just started (Ch 18.3 steps 6, 18, 20, 39): soft white, not alarming red; digits
 * of equal width so the count never jitters; a faint highlight while pressed; only a full tap inside counts.
 */
@Composable
private fun GraceCancel(left: Int, onCancel: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    Box(
        Modifier.height(48.dp).clip(RoundedCornerShape(50))
            .background(Color.White.copy(alpha = if (pressed) 0.08f else 0f))
            .clickable(interactionSource = src, indication = null, onClick = onCancel)
            .padding(horizontal = 22.dp).testTag("cancel-grace"),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            "Cancel ($left)",
            style = TabularDigits.copy(fontSize = 15.sp, fontWeight = FontWeight.Medium),
            color = Color.White.copy(alpha = 0.78f),
        )
    }
}

/**
 * The calm end sheet (replaces Android's plain dialog, Ch 18.3): it rises from the bottom over a soft 34% shade.
 * Keep going is the big button; ending is the quieter choice under it. Back or a tap on the shade keeps going.
 */
@Composable
private fun BoxScope.EndSheet(visible: Boolean, sleeping: Boolean, block: BlockRow?, onKeep: () -> Unit, onEnd: () -> Unit) {
    AnimatedVisibility(visible, enter = fadeIn(tween(220)), exit = fadeOut(tween(220))) {
        Box(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.34f))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onKeep)
                .testTag("end-scrim"),
        )
    }
    AnimatedVisibility(
        visible,
        modifier = Modifier.align(Alignment.BottomCenter),
        enter = slideInVertically(tween(260, easing = FastOutSlowInEasing)) { it },
        exit = slideOutVertically(tween(220, easing = FastOutLinearInEasing)) { it },
    ) {
        val done = block?.completedSessions ?: 0
        val total = block?.targetSessions ?: 0
        Column(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(SheetTone.Mint)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                .navigationBarsPadding().padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = 16.dp)
                .testTag("end-sheet"),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.width(36.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(SheetTone.Handle))
            Spacer(Modifier.height(18.dp))
            Text(
                if (sleeping) "End sleep now?" else "End this block?",
                style = MaterialTheme.typography.titleLarge, color = SheetTone.Ink,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                when {
                    sleeping -> "The wake-up alarm is turned off and this sleep ends without the push-ups."
                    done == 0 -> "No session has finished yet, so nothing from this block will count."
                    else -> "Your $done finished session${if (done == 1) "" else "s"} (of $total) count. The one you are in now won't."
                },
                style = MaterialTheme.typography.bodyMedium, color = Bamboo.InkSoft, textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(22.dp))
            val src = remember { MutableInteractionSource() }
            Box(
                Modifier.fillMaxWidth().height(50.dp).pressScale(src)
                    .shadow(4.dp, RoundedCornerShape(50), ambientColor = Color.Black.copy(alpha = 0.10f), spotColor = Color.Black.copy(alpha = 0.10f))
                    .clip(RoundedCornerShape(50)).background(if (sleeping) Bamboo.NightBottom else Bamboo.Emerald)
                    .clickable(interactionSource = src, indication = LocalIndication.current, onClick = onKeep)
                    .testTag("keep-going"),
                contentAlignment = Alignment.Center,
            ) {
                Text(if (sleeping) "Keep sleeping" else "Keep going", color = Color.White, style = MaterialTheme.typography.labelLarge.copy(fontSize = 16.sp))
            }
            Spacer(Modifier.height(6.dp))
            TextButton(onClick = onEnd, modifier = Modifier.height(48.dp).testTag("confirm-end")) {
                Text(if (sleeping) "End sleep" else "End block", color = Bamboo.Terracotta, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun Pill(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(
        modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.16f))
            .border(1.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(50))
            .clickable(onClick = onClick).padding(start = 16.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, color = Color.White, style = MaterialTheme.typography.labelLarge)
        Spacer(Modifier.width(4.dp))
        Icon(Icons.Rounded.ExpandMore, contentDescription = "Change length", tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(18.dp))
    }
}

/** The block's sessions as dots: done ones lit, the current one brighter. Still, never pulsing (Ch 18.8 step 3). */
@Composable
private fun SessionDots(done: Int, total: Int, current: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.testTag("session-dots")) {
        for (i in 0 until total) {
            val color = when {
                i < done -> Bamboo.BeamLight
                i == current -> Color.White.copy(alpha = 0.9f)
                else -> Color.White.copy(alpha = 0.22f)
            }
            Box(Modifier.size(if (i == current) 12.dp else 10.dp).clip(CircleShape).background(color))
        }
    }
}

@Composable
private fun SubjectsRow(sessions: List<SessionRow>) {
    val names = sessions.mapNotNull { it.subjectTag }
    if (names.isEmpty()) return
    Spacer(Modifier.height(14.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        names.takeLast(4).forEach {
            Text(
                it,
                color = Color.White,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.14f)).padding(horizontal = 10.dp, vertical = 5.dp),
            )
        }
    }
}

@Composable
private fun ListeningNote(onOpen: () -> Unit) {
    val ring by breathe(0.35f, 1f, 1400, "mic")
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clip(RoundedCornerShape(20.dp)).clickable(onClick = onOpen).padding(12.dp).testTag("listening"),
    ) {
        Box(
            Modifier.size(52.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.12f + 0.12f * ring)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = Color.White)
        }
        Spacer(Modifier.height(10.dp))
        Text("Check-in time", style = MaterialTheme.typography.titleMedium, color = Color.White)
        Text(
            "Which subject or activity did you work on? Tap to answer.",
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.8f),
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun ResultCard(block: BlockRow, sessions: List<SessionRow>, onDone: () -> Unit) {
    val (title, base) = Notifications.resultText(block)
    val ctx = LocalContext.current
    val text = if (com.riziuzi.bamboo.desk.DeskCheck.wasOn(ctx, block.clientEventId) && sessions.isNotEmpty()) {
        "$base\nCamera-verified: ${sessions.count { it.cameraVerified }} of ${sessions.size} sessions."
    } else {
        base
    }
    // The shade takes every tap while the card is up, so nothing underneath can be pressed by mistake (Ch 18.5 step 19).
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.fillMaxWidth(0.86f).clip(RoundedCornerShape(24.dp)).background(Bamboo.Card).padding(24.dp).testTag("result"),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.size(120.dp)) {
                Canvas(Modifier.fillMaxSize()) {
                    val r = size.minDimension / 2
                    with(GroveArt) {
                        val base = island(Offset(r, r), r * 0.9f)
                        grove(base, r * 0.9f, block.completedSessions.coerceAtLeast(1), 0f)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(title, style = MaterialTheme.typography.titleLarge, color = Bamboo.Ink, textAlign = TextAlign.Center)
            Spacer(Modifier.height(6.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium, color = Bamboo.InkSoft, textAlign = TextAlign.Center)
            if (sessions.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                sessions.forEach { s ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Session ${s.sessionIndex + 1}", style = MaterialTheme.typography.bodyMedium, color = Bamboo.InkSoft)
                        Spacer(Modifier.weight(1f))
                        Text(s.subjectTag ?: "—", style = MaterialTheme.typography.labelLarge, color = Bamboo.Ink)
                        Spacer(Modifier.width(10.dp))
                        Text("+${s.coinsAwarded}", style = TabularDigits.copy(fontSize = 14.sp), color = Bamboo.Emerald)
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
            val src = remember { MutableInteractionSource() }
            Box(
                Modifier.fillMaxWidth().height(48.dp).pressScale(src).clip(RoundedCornerShape(50)).background(Bamboo.Emerald)
                    .clickable(interactionSource = src, indication = LocalIndication.current, onClick = onDone).testTag("result-done"),
                contentAlignment = Alignment.Center,
            ) {
                Text("Done", color = Color.White, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

/** The white Start pill: a soft wide shadow, and it gives a little under the thumb (Ch 18.3 steps 3, 37, 40). */
@Composable
private fun BigButton(text: String, textColor: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    Box(
        modifier.fillMaxWidth(0.6f).height(50.dp).pressScale(src)
            .shadow(4.dp, RoundedCornerShape(50), ambientColor = Color.Black.copy(alpha = 0.10f), spotColor = Color.Black.copy(alpha = 0.10f))
            .clip(RoundedCornerShape(50)).background(Color.White)
            .clickable(interactionSource = src, indication = LocalIndication.current, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = textColor, style = MaterialTheme.typography.labelLarge.copy(fontSize = 16.sp))
    }
}

/** "22 h 50 min" for long waits (so it doesn't look like a clock time), "04:35" under an hour. */
private fun leftLabel(ms: Long): String = if (ms >= 3_600_000L) lengthLabel((ms / 60_000L).toInt()) else clock(ms)

/** "Next: Focus at 9:00 AM today" under the Start button; opens the Schedule. */
@Composable
private fun NextBlockLine(items: List<com.riziuzi.bamboo.data.PlanItem>, onOpen: () -> Unit) {
    val now = remember(items) { System.currentTimeMillis() }
    val next = com.riziuzi.bamboo.plan.DayPlan.next(items, now) ?: return
    Spacer(Modifier.height(18.dp))
    Text(
        "Next: ${com.riziuzi.bamboo.plan.DayPlan.title(next.item)} at ${clockTime(next.startUtc)} " +
            com.riziuzi.bamboo.plan.DayPlan.dayWord(next.startUtc, now),
        style = MaterialTheme.typography.labelLarge,
        color = Color.White.copy(alpha = 0.85f),
        modifier = Modifier.clip(RoundedCornerShape(50)).clickable(onClick = onOpen)
            .padding(horizontal = 14.dp, vertical = 8.dp).testTag("next-block"),
    )
}

private fun shortenSleep(ctx: android.content.Context, leftMs: Long) {
    CheckIns.scope.launch {
        SleepEngine.shorten(ctx.applicationContext, leftMs)
        SleepService.shortened(ctx.applicationContext)
    }
}

/** Dragging the running timer left shortens it; snapped to 5 s under a minute, 15 s under 10 min, then minutes. */
internal fun shortenedTo(base: Long, dx: Float, width: Float): Long {
    val min = SleepEngine.MIN_LEFT_MS
    if (dx >= 0f || base <= min) return base
    val f = (-dx / (width * 0.7f)).coerceIn(0f, 1f)
    val raw = base - ((base - min) * f).toLong()
    val step = when {
        raw < 60_000L -> 5_000L
        raw < 600_000L -> 15_000L
        raw < 3_600_000L -> 60_000L
        else -> 5 * 60_000L
    }
    return ((raw / step) * step).coerceIn(min, base)
}

/**
 * The running sleep timer (wind-down, or time to the alarm): drag it to the left to make it shorter, down to
 * 5 seconds, so the next step can be tried at once. It never gets longer.
 */
@Composable
private fun DragToShorten(
    leftMs: Long,
    tag: String,
    onCommit: (Long) -> Unit,
    content: @Composable (shown: Long, dragging: Boolean) -> Unit,
) {
    val left by rememberUpdatedState(leftMs)
    val commit by rememberUpdatedState(onCommit)
    var dragging by remember { mutableStateOf(false) }
    var base by remember { mutableLongStateOf(0L) }
    var dx by remember { mutableFloatStateOf(0f) }
    var preview by remember { mutableLongStateOf(0L) }
    val haptic = LocalHapticFeedback.current
    val widthPx = with(LocalDensity.current) { LocalConfiguration.current.screenWidthDp.dp.toPx() }
    Column(
        Modifier.fillMaxWidth().pointerInput(widthPx) {
            detectHorizontalDragGestures(
                onDragStart = {
                    dragging = true
                    base = left
                    dx = 0f
                    preview = base
                },
                onDragEnd = {
                    dragging = false
                    if (preview < base) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        commit(preview)
                    }
                },
                onDragCancel = { dragging = false },
            ) { change, d ->
                change.consume()
                dx += d
                preview = shortenedTo(base, dx, widthPx)
            }
        }.padding(vertical = 8.dp).testTag(tag),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        content(if (dragging) preview else leftMs, dragging)
        Spacer(Modifier.height(10.dp))
        // A small handle under the time, so it is clear it can be dragged.
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("‹", color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.titleMedium)
            Box(Modifier.width(44.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = if (dragging) 0.9f else 0.45f)))
        }
        Text("Drag left to shorten", style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.6f))
    }
}

/** The sleep block while it runs: wind-down countdown, then the wake time; pick-ups are shown gently. */
@Composable
private fun androidx.compose.foundation.layout.ColumnScope.SleepRunning(block: BlockRow, tick: Long, onEnd: () -> Unit) {
    val ctx = LocalContext.current
    // Tests stop the one-second ticker (calm mode); then the time is read whenever the screen redraws.
    val now = if (Motion.calm) System.currentTimeMillis() else tick
    val s = SleepEngine.state(ctx)
    if (s == null) {
        Spacer(Modifier.weight(1f)); return
    }
    when {
        s.ringing -> {
            Text("Time to wake up", style = MaterialTheme.typography.headlineMedium, color = Color.White)
            Spacer(Modifier.height(16.dp))
            BigButton("Do the push-ups", Bamboo.NightBottom, Modifier.testTag("open-gate")) {
                ctx.startActivity(PushupGateActivity.intent(ctx).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
        s.windingDown(now) -> DragToShorten(s.windDownEndsAtUtc - now, "wind-down", onCommit = { left -> shortenSleep(ctx, left) }) { shown, dragging ->
            Text(
                clock(shown),
                style = TabularDigits.copy(fontSize = 38.sp, fontWeight = FontWeight.Light),
                color = Color.White,
            )
            Text(
                if (dragging) "Let go to set it" else "to wind down, then put the phone face-down",
                style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.75f),
            )
        }
        else -> DragToShorten(s.wakeAtUtc - now, "sleep-wake-at", onCommit = { left -> shortenSleep(ctx, left) }) { shown, dragging ->
            Text(
                clockTime(now + shown),
                style = TabularDigits.copy(fontSize = 38.sp, fontWeight = FontWeight.Light),
                color = Color.White,
            )
            Text(
                if (dragging) "Alarm in ${leftLabel(shown)} · let go to set it" else "Phone face-down until then · alarm in ${leftLabel(shown)}",
                style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.75f),
            )
        }
    }
    Spacer(Modifier.height(14.dp))
    Text(
        (if (s.nap) "Nap" else "Sleep") + " · wake with ${Rules.WAKE_PUSHUPS} push-ups",
        style = MaterialTheme.typography.labelLarge,
        color = Color.White.copy(alpha = 0.85f),
    )
    if (block.lockBreachCount > 0) {
        Spacer(Modifier.height(10.dp))
        Text(
            "Phone picked up ${block.lockBreachCount} time${if (block.lockBreachCount == 1) "" else "s"}",
            style = MaterialTheme.typography.labelMedium,
            color = Bamboo.Moon,
            modifier = Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.12f)).padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
    Spacer(Modifier.weight(1f))
    TextButton(onClick = onEnd, modifier = Modifier.testTag("end-block")) {
        Text("End sleep", color = Color.White.copy(alpha = 0.75f), style = MaterialTheme.typography.labelLarge)
    }
    Spacer(Modifier.height(24.dp))
}
