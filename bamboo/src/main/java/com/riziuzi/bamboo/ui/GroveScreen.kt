package com.riziuzi.bamboo.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.riziuzi.bamboo.core.Rules
import com.riziuzi.bamboo.data.BambooDb
import com.riziuzi.bamboo.data.BlockRow
import com.riziuzi.bamboo.data.SessionRow
import com.riziuzi.bamboo.focus.CheckIns
import com.riziuzi.bamboo.focus.FocusEngine
import com.riziuzi.bamboo.focus.FocusService
import com.riziuzi.bamboo.focus.Notifications
import com.riziuzi.bamboo.sleep.SleepEngine
import com.riziuzi.bamboo.sleep.SleepService
import com.riziuzi.bamboo.core.BlockType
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

/** The home screen: the floating grove, the length, and one Start button (Ch 1 and Ch 17). */
@Composable
fun GroveScreen(onRunningChange: (Boolean) -> Unit, onNightChange: (Boolean) -> Unit = {}) {
    val ctx = LocalContext.current
    val dao = remember { BambooDb.get(ctx).dao() }
    val scope = rememberCoroutineScope()

    val latest by dao.latestBlock().collectAsState(initial = null)
    val active by dao.activeFlow().collectAsState(initial = null)
    val coins by dao.coinBalance().collectAsState(initial = 0)
    val planItems by dao.planFlow().collectAsState(initial = emptyList())
    val goTo = LocalGoTo.current
    val sessionsFlow = remember(latest?.clientEventId) {
        latest?.let { dao.sessionsOfFlow(it.clientEventId) } ?: flowOf(emptyList())
    }
    val sessions by sessionsFlow.collectAsState(initial = emptyList())

    val prefs = remember { uiPrefs(ctx) }
    var minutes by remember { mutableIntStateOf(Rules.snapMinutes(prefs.getInt("minutes", 60))) }
    var dismissed by remember { mutableStateOf(prefs.getString("dismissedResult", null)) }
    var showSheet by remember { mutableStateOf(false) }
    var showSleepSheet by remember { mutableStateOf(false) }
    var mode by remember { mutableStateOf(prefs.getString("mode", BlockType.FOCUS.name) ?: BlockType.FOCUS.name) }
    var plan by remember {
        mutableStateOf(SleepPlan(prefs.getBoolean("nap", false), prefs.getInt("wakeMinute", 6 * 60 + 30), prefs.getInt("napMinutes", 30)))
    }
    var confirmStop by remember { mutableStateOf(false) }
    var pendingStart by remember { mutableStateOf<Int?>(null) }
    // The permission gate (Ch 18.2) opens before a block when something it needs is off.
    var gate by remember { mutableStateOf<GatePurpose?>(null) }
    // Tags (Ch 18.6): the tag picked here is the check-in's guess when an answer names no subject.
    val tags by dao.tagsFlow().collectAsState(initial = emptyList())
    var chosenTag by remember { mutableStateOf(com.riziuzi.bamboo.text.Subjects.chosen(ctx)) }
    var showTags by remember { mutableStateOf(false) }
    var deskWanted by remember { mutableStateOf(com.riziuzi.bamboo.desk.DeskCheck.wanted(ctx)) }
    val chosenRow = tags.firstOrNull { it.name == chosenTag }

    val running = latest?.status == BlockStatus.IN_PROGRESS.name
    val sleeping = running && latest?.blockType == BlockType.SLEEP_WAKE.name
    val night = sleeping || (!running && mode == BlockType.SLEEP_WAKE.name)
    LaunchedEffect(running) { onRunningChange(running) }
    LaunchedEffect(night) { onNightChange(night) }

    // Put a running block back on track when the app opens (the phone may have stopped the service).
    LaunchedEffect(Unit) {
        if (FocusEngine.recover(ctx) != null) FocusService.start(ctx)
        if (SleepEngine.recover(ctx) != null) SleepService.start(ctx)
        // Day 1 gets the starter plan (Ch 1); the next planned block's alarms are set again.
        com.riziuzi.bamboo.plan.DayPlan.seedIfNew(ctx)
        com.riziuzi.bamboo.plan.DayPlan.reschedule(ctx)
        com.riziuzi.bamboo.text.Subjects.seedIfNew(ctx)
    }

    fun beginSleep(p: SleepPlan) {
        plan = p
        prefs.edit().putBoolean("nap", p.nap).putInt("wakeMinute", p.wakeMinuteOfDay).putInt("napMinutes", p.napMinutes).apply()
        scope.launch {
            SleepEngine.start(ctx, p.wakeAt(System.currentTimeMillis()), p.nap)
            SleepService.start(ctx)
        }
    }

    var pendingSleep by remember { mutableStateOf<SleepPlan?>(null) }

    fun requestSleep(p: SleepPlan) {
        showSleepSheet = false
        if (gateReady(ctx, GatePurpose.SLEEP)) beginSleep(p) else {
            pendingSleep = p
            gate = GatePurpose.SLEEP
        }
    }

    fun begin(m: Int) {
        minutes = m
        prefs.edit().putInt("minutes", m).apply()
        scope.launch {
            val id = FocusEngine.start(ctx, m)
            FocusService.start(ctx)
            // The desk camera has to start now, while Bamboo is on screen (Android's rule for the camera).
            if (com.riziuzi.bamboo.desk.DeskCheck.wanted(ctx)) com.riziuzi.bamboo.desk.DeskCheck.start(ctx, id)
        }
    }

    fun requestStart(m: Int) {
        showSheet = false
        val purpose = if (com.riziuzi.bamboo.desk.DeskCheck.wanted(ctx)) GatePurpose.FOCUS_DESK else GatePurpose.FOCUS
        if (gateReady(ctx, purpose)) begin(m) else {
            pendingStart = m
            gate = purpose
        }
    }

    val now by produceState(System.currentTimeMillis(), running) {
        if (!running) return@produceState
        while (true) {
            value = System.currentTimeMillis()
            if (Motion.calm) break
            delay(1000)
        }
    }

    // ----- look -----
    val top by animateColorAsState(
        when { night -> Bamboo.NightTop; running -> Bamboo.ActiveTop; else -> Bamboo.IdleTop }, tween(400), label = "top",
    )
    val bottom by animateColorAsState(
        when { night -> Bamboo.NightBottom; running -> Bamboo.ActiveBottom; else -> Bamboo.IdleBottom }, tween(400), label = "bottom",
    )
    val beamAlpha by animateFloatAsState(if (night) 0f else if (running) 0.7f else 0.35f, tween(400), label = "beams")
    val moonAlpha by animateFloatAsState(if (night) 1f else 0f, tween(400), label = "moon")
    val bubbleAlpha by animateFloatAsState(if (running) 0f else 1f, tween(360), label = "bubble")
    val spot by animateFloatAsState(if (running) 0.55f else 0f, tween(400), label = "spot")
    val growScale by animateFloatAsState(if (running) 1.18f else 1f, Motion.noBounce(), label = "grow")
    val breath by breathe(0.75f, 1.15f, 8000, "beam-breath")
    val float by breathe(-4f, 4f, 3600, "float")
    val sway by breathe(-1.2f, 1.2f, 5200, "sway")

    val shownSessions = if (running) latest?.completedSessions ?: 0 else sessionsToday(latest, sessions)

    Box(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(top, bottom))).testTag("grove"),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            with(GroveArt) {
                beams(0.10f * beamAlpha * breath)
                moon(Offset(size.width * 0.8f, size.height * 0.2f), size.width * 0.045f, moonAlpha)
            }
        }

        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
            TopRow(coins = coins, faded = running)
            Spacer(Modifier.weight(0.8f))

            Box(
                Modifier.fillMaxWidth(0.62f).aspectRatio(1f).offset(y = float.dp),
                contentAlignment = Alignment.Center,
            ) {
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

            if (sleeping) {
                SleepRunning(latest!!, now, onEnd = { confirmStop = true })
            } else if (running) {
                val b = latest!!
                val a = active
                val listening = a?.awaitingVoiceReply == true
                if (listening) {
                    ListeningNote { a?.let { com.riziuzi.bamboo.focus.CheckIns.reopen(ctx, it.blockId, it.sessionIndex) } }
                } else {
                    Text(
                        clock((a?.sessionEndsAtUtc ?: now) - now),
                        style = TabularDigits.copy(fontSize = 38.sp, fontWeight = FontWeight.Light),
                        color = Color.White,
                        modifier = Modifier.testTag("countdown"),
                    )
                    Text(
                        "until the voice check",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.72f),
                    )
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
                com.riziuzi.bamboo.desk.DeskCheck.line(ctx, b.clientEventId)?.let {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        it, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.72f),
                        textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 24.dp).testTag("desk-line"),
                    )
                }
                SubjectsRow(sessions.filter { it.blockId == b.clientEventId })
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { confirmStop = true }, modifier = Modifier.testTag("end-block")) {
                    Text("End block", color = Color.White.copy(alpha = 0.75f), style = MaterialTheme.typography.labelLarge)
                }
                Spacer(Modifier.height(24.dp))
            } else {
                Segmented(
                    listOf("Focus", "Sleep"),
                    if (mode == BlockType.SLEEP_WAKE.name) 1 else 0,
                    light = false,
                ) {
                    mode = if (it == 1) BlockType.SLEEP_WAKE.name else BlockType.FOCUS.name
                    prefs.edit().putString("mode", mode).apply()
                }
                Spacer(Modifier.height(18.dp))
                if (mode == BlockType.SLEEP_WAKE.name) {
                    val wakeAt = plan.wakeAt(System.currentTimeMillis())
                    Text(
                        clockTime(wakeAt),
                        style = MaterialTheme.typography.displayLarge,
                        color = Color.White,
                        modifier = Modifier.testTag("wake-time"),
                    )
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
                        onClick = { showSleepSheet = true },
                    )
                    Spacer(Modifier.height(26.dp))
                    BigButton(if (plan.nap) "Start nap" else "Start sleep", Bamboo.NightBottom, Modifier.testTag("start-sleep")) {
                        requestSleep(plan)
                    }
                } else {
                    Text(
                        clock(minutes * 60_000L),
                        style = MaterialTheme.typography.displayLarge,
                        color = Color.White,
                        modifier = Modifier.testTag("planned-length"),
                    )
                    Text(
                        sessionsLabel(minutes),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.75f),
                    )
                    Spacer(Modifier.height(20.dp))
                    Pill(
                        text = lengthLabel(minutes),
                        modifier = Modifier.testTag("length-pill"),
                        onClick = { showSheet = true },
                    )
                    Spacer(Modifier.height(4.dp))
                    TagPill(chosenRow?.name, chosenRow?.let { tagColor(it.color) }) { showTags = true }
                    Spacer(Modifier.height(10.dp))
                    BigButton("Start focus", Bamboo.IdleBottom, Modifier.testTag("start")) { requestStart(minutes) }
                }
                NextBlockLine(planItems) { goTo(Tab.SCHEDULE) }
                Spacer(Modifier.weight(1f))
                FactCard(Modifier.padding(horizontal = 20.dp, vertical = 12.dp))
            }
        }

        val ended = latest?.takeIf {
            it.status != BlockStatus.IN_PROGRESS.name && it.clientEventId != dismissed &&
                (it.endedAtUtc ?: 0L) > System.currentTimeMillis() - 12 * 3_600_000L
        }
        AnimatedVisibility(ended != null, enter = fadeIn(tween(240)), exit = fadeOut(tween(200))) {
            val e = ended ?: return@AnimatedVisibility
            ResultCard(e, sessions.filter { it.blockId == e.clientEventId }) {
                dismissed = e.clientEventId
                prefs.edit().putString("dismissedResult", e.clientEventId).apply()
            }
        }
    }

    if (showSheet) {
        TimerSheet(
            minutes, onDismiss = { showSheet = false }, onStart = { requestStart(it) },
            desk = deskWanted,
            onDesk = {
                deskWanted = it
                com.riziuzi.bamboo.desk.DeskCheck.setWanted(ctx, it)
            },
        )
    }
    if (showSleepSheet) {
        SleepSheet(plan, onDismiss = { showSleepSheet = false }, onStart = { requestSleep(it) })
    }
    if (confirmStop && sleeping) {
        AlertDialog(
            onDismissRequest = { confirmStop = false },
            title = { Text("End sleep now?") },
            text = { Text("The wake-up alarm will be cancelled and this sleep block ends without the push-ups.") },
            confirmButton = {
                TextButton(onClick = { confirmStop = false; SleepService.stop(ctx) }, modifier = Modifier.testTag("confirm-end")) {
                    Text("End sleep", color = Bamboo.Terracotta)
                }
            },
            dismissButton = { TextButton(onClick = { confirmStop = false }) { Text("Keep sleeping") } },
        )
    }
    if (confirmStop && !sleeping) {
        val b = latest
        AlertDialog(
            onDismissRequest = { confirmStop = false },
            title = { Text("End this block now?") },
            text = {
                Text(
                    "The sessions you have finished count (${b?.completedSessions ?: 0} of ${b?.targetSessions ?: 0}). " +
                        "The session you are in now will not count.",
                )
            },
            confirmButton = {
                TextButton(onClick = { confirmStop = false; FocusService.stop(ctx) }, modifier = Modifier.testTag("confirm-end")) {
                    Text("End block", color = Bamboo.Terracotta)
                }
            },
            dismissButton = { TextButton(onClick = { confirmStop = false }) { Text("Keep going") } },
        )
    }
    if (showTags) {
        TagsSheet(
            chosen = chosenRow?.name,
            onChoose = { name ->
                com.riziuzi.bamboo.text.Subjects.choose(ctx, name)
                chosenTag = name
            },
            onDismiss = { showTags = false },
        )
    }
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
        )
    }
}

/** Sessions done today across blocks, for the idle grove (the island shows today's growth). */
private fun sessionsToday(latest: BlockRow?, sessions: List<SessionRow>): Int {
    if (latest == null) return 1
    return if (latest.habitDay == java.time.LocalDate.now().toString()) latest.completedSessions else 1
}

@Composable
private fun TopRow(coins: Int, faded: Boolean) {
    val alpha by animateFloatAsState(if (faded) 0.55f else 1f, tween(200), label = "chrome")
    Row(
        Modifier.fillMaxWidth().height(56.dp).padding(start = 4.dp, end = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The side-panel button (handbook Ch 18.7). It steps aside while a block runs, so focus stays calm.
        AnimatedVisibility(!faded, enter = fadeIn(tween(200)), exit = fadeOut(tween(200))) {
            MenuButton(tint = Color.White)
        }
        Spacer(Modifier.weight(1f))
        Row(
            Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.16f * alpha))
                .padding(horizontal = 12.dp, vertical = 6.dp).testTag("coins"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(14.dp).clip(CircleShape).background(Bamboo.Gold))
            Spacer(Modifier.width(6.dp))
            Text("$coins", style = TabularDigits.copy(fontSize = 15.sp, fontWeight = FontWeight.Medium), color = Color.White.copy(alpha = alpha))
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

@Composable
private fun SessionDots(done: Int, total: Int, current: Int) {
    val pulse by breathe(0.45f, 1f, 1600, "dot")
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.testTag("session-dots")) {
        for (i in 0 until total) {
            val color = when {
                i < done -> Bamboo.BeamLight
                i == current -> Color.White.copy(alpha = pulse)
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
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)).clickable(enabled = false) {},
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
            Box(
                Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(50)).background(Bamboo.Emerald)
                    .clickable(onClick = onDone).testTag("result-done"),
                contentAlignment = Alignment.Center,
            ) {
                Text("Done", color = Color.White, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun BigButton(text: String, textColor: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.fillMaxWidth(0.6f).height(50.dp).clip(RoundedCornerShape(50)).background(Color.White).clickable(onClick = onClick),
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
