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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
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
import com.riziuzi.bamboo.focus.FocusEngine
import com.riziuzi.bamboo.focus.FocusService
import com.riziuzi.bamboo.focus.Notifications
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

private fun uiPrefs(ctx: Context) = ctx.getSharedPreferences("ui", Context.MODE_PRIVATE)

private fun neededPermissions(): Array<String> = buildList {
    add(Manifest.permission.RECORD_AUDIO)
    if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
}.toTypedArray()

private fun hasMic(ctx: Context) =
    ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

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
fun GroveScreen(onRunningChange: (Boolean) -> Unit) {
    val ctx = LocalContext.current
    val dao = remember { BambooDb.get(ctx).dao() }
    val scope = rememberCoroutineScope()

    val latest by dao.latestBlock().collectAsState(initial = null)
    val active by dao.activeFlow().collectAsState(initial = null)
    val coins by dao.coinBalance().collectAsState(initial = 0)
    val sessionsFlow = remember(latest?.clientEventId) {
        latest?.let { dao.sessionsOfFlow(it.clientEventId) } ?: flowOf(emptyList())
    }
    val sessions by sessionsFlow.collectAsState(initial = emptyList())

    val prefs = remember { uiPrefs(ctx) }
    var minutes by remember { mutableIntStateOf(Rules.snapMinutes(prefs.getInt("minutes", 60))) }
    var dismissed by remember { mutableStateOf(prefs.getString("dismissedResult", null)) }
    var showSheet by remember { mutableStateOf(false) }
    var confirmStop by remember { mutableStateOf(false) }
    var micDenied by remember { mutableStateOf(false) }
    var pendingStart by remember { mutableStateOf<Int?>(null) }

    val running = latest?.status == BlockStatus.IN_PROGRESS.name
    LaunchedEffect(running) { onRunningChange(running) }

    // Put a running block back on track when the app opens (the phone may have stopped the service).
    LaunchedEffect(Unit) { if (FocusEngine.recover(ctx) != null) FocusService.start(ctx) }

    fun begin(m: Int) {
        minutes = m
        prefs.edit().putInt("minutes", m).apply()
        scope.launch {
            FocusEngine.start(ctx, m)
            FocusService.start(ctx)
        }
    }

    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { _ ->
        val m = pendingStart
        pendingStart = null
        if (hasMic(ctx) && m != null) begin(m) else if (m != null) micDenied = true
    }

    fun requestStart(m: Int) {
        showSheet = false
        if (hasMic(ctx)) begin(m) else {
            pendingStart = m
            permissions.launch(neededPermissions())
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
    val top by animateColorAsState(if (running) Bamboo.ActiveTop else Bamboo.IdleTop, tween(400), label = "top")
    val bottom by animateColorAsState(if (running) Bamboo.ActiveBottom else Bamboo.IdleBottom, tween(400), label = "bottom")
    val beamAlpha by animateFloatAsState(if (running) 1f else 0.35f, tween(400), label = "beams")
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
        Canvas(Modifier.fillMaxSize()) { with(GroveArt) { beams(0.10f * beamAlpha * breath) } }

        Column(Modifier.fillMaxSize().statusBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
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

            if (running) {
                val b = latest!!
                val a = active
                val listening = a?.awaitingVoiceReply == true
                if (listening) {
                    ListeningNote()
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
                SubjectsRow(sessions.filter { it.blockId == b.clientEventId })
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { confirmStop = true }, modifier = Modifier.testTag("end-block")) {
                    Text("End block", color = Color.White.copy(alpha = 0.75f), style = MaterialTheme.typography.labelLarge)
                }
                Spacer(Modifier.height(24.dp))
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
                Spacer(Modifier.height(26.dp))
                Box(
                    Modifier.fillMaxWidth(0.6f).height(50.dp).clip(RoundedCornerShape(50))
                        .background(Color.White).clickable { requestStart(minutes) }.testTag("start"),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("Start focus", color = Bamboo.IdleBottom, style = MaterialTheme.typography.labelLarge.copy(fontSize = 16.sp))
                }
                Spacer(Modifier.weight(1f))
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
        TimerSheet(minutes, onDismiss = { showSheet = false }, onStart = { requestStart(it) })
    }
    if (confirmStop) {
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
    if (micDenied) {
        AlertDialog(
            onDismissRequest = { micDenied = false },
            title = { Text("Bamboo needs the microphone") },
            text = {
                Text(
                    "Every 30 minutes Bamboo asks which subject you worked on and listens for your answer, so you never " +
                        "have to touch the phone. Nothing you say is recorded or uploaded; only the subject name is kept.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    micDenied = false
                    ctx.startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", ctx.packageName, null))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }) { Text("Open settings") }
            },
            dismissButton = { TextButton(onClick = { micDenied = false }) { Text("Not now") } },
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
        Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "Bamboo",
            style = MaterialTheme.typography.titleLarge,
            color = Color.White.copy(alpha = alpha),
        )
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
private fun ListeningNote() {
    val ring by breathe(0.35f, 1f, 1400, "mic")
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.testTag("listening")) {
        Box(
            Modifier.size(52.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.12f + 0.12f * ring)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = Color.White)
        }
        Spacer(Modifier.height(10.dp))
        Text("Listening…", style = MaterialTheme.typography.titleMedium, color = Color.White)
        Text(
            "Which subject or activity did you work on?",
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.8f),
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun ResultCard(block: BlockRow, sessions: List<SessionRow>, onDone: () -> Unit) {
    val (title, text) = Notifications.resultText(block)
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
