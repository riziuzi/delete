package com.riziuzi.bamboo.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.riziuzi.bamboo.core.BlockStatus
import com.riziuzi.bamboo.core.EndReason
import com.riziuzi.bamboo.data.BambooDb
import com.riziuzi.bamboo.focus.CheckIns
import com.riziuzi.bamboo.focus.FocusEngine
import com.riziuzi.bamboo.focus.FocusTiming
import com.riziuzi.bamboo.focus.Heard
import com.riziuzi.bamboo.text.Hinglish
import com.riziuzi.bamboo.text.MeaningModel
import com.riziuzi.bamboo.text.Moods
import com.riziuzi.bamboo.text.Subjects
import com.riziuzi.bamboo.text.TopicClassifier
import com.riziuzi.bamboo.text.VoiceCommands
import com.riziuzi.bamboo.voice.AudioGuard
import com.riziuzi.bamboo.voice.Earcons
import com.riziuzi.bamboo.voice.VoiceInput
import com.riziuzi.bamboo.voice.VoiceLang
import com.riziuzi.bamboo.voice.VoiceLog
import com.riziuzi.bamboo.voice.VoiceRecognizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Utho's check-in pop-up, in Bamboo's colours. Ways in:
 *  - TIMED: a 30-minute session ended. The pop-up opens by itself (also over the lock screen), plays the soft bowl
 *    when the mic is really listening and shows the words as they are heard. Something said: saved (subject and
 *    mood found automatically, tap to fix) and the block goes on. Nothing said: the block stops here (Ch 2).
 *  - TEST: the same pop-up from the side panel, to try it any time; nothing is saved.
 */
class CheckInActivity : ComponentActivity() {
    private var shownKey: String? = null

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // The same pop-up asked for twice (full-screen notification and direct start): keep the open one.
        if (keyOf(intent) == shownKey) return
        setIntent(intent)
        recreate()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        CheckIns.cancel(this)
        AudioGuard.recover(this)
        MeaningModel.preload(this)
        shownKey = keyOf(intent)
        val test = intent.getBooleanExtra(EXTRA_TEST, false)
        val blockId = intent.getStringExtra(EXTRA_BLOCK)
        val index = intent.getIntExtra(EXTRA_INDEX, -1)
        setContent { BambooTheme { CheckInScreen(test, blockId, index) { finish() } } }
    }

    private fun keyOf(i: Intent): String =
        if (i.getBooleanExtra(EXTRA_TEST, false)) "test" else "${i.getStringExtra(EXTRA_BLOCK)}#${i.getIntExtra(EXTRA_INDEX, -1)}"

    companion object {
        const val EXTRA_BLOCK = "block"
        const val EXTRA_INDEX = "index"
        const val EXTRA_TEST = "test"

        /** The check-in for session [index] of [blockId]. */
        fun timed(ctx: Context, blockId: String, index: Int): Intent = Intent(ctx, CheckInActivity::class.java)
            .putExtra(EXTRA_BLOCK, blockId).putExtra(EXTRA_INDEX, index)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)

        /** Try the check-in: listens like a real one but saves nothing. */
        fun test(ctx: Context): Intent = Intent(ctx, CheckInActivity::class.java).putExtra(EXTRA_TEST, true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    }
}

private enum class Stage { CHECKING, LISTENING, TYPING, RESULT, COUNTED, STOPPED }

private fun problemText(p: VoiceRecognizer.Problem): String = when (p) {
    VoiceRecognizer.Problem.NO_RECOGNIZER -> "This phone has no speech recogniser. Install or update the Google app, then try again."
    VoiceRecognizer.Problem.NO_PERMISSION -> "Microphone permission is needed."
    VoiceRecognizer.Problem.LANGUAGE_MISSING -> "The Hindi voice pack isn't on this phone yet."
    VoiceRecognizer.Problem.NETWORK_NEEDED -> "Offline voice isn't ready. Turn on internet once so the phone can get it."
    VoiceRecognizer.Problem.OTHER -> "Couldn't hear that. Try again."
    VoiceRecognizer.Problem.SILENT_MISSING -> "Silent voice isn't ready on this phone yet. Type for now."
    VoiceRecognizer.Problem.NO_MIC -> "The microphone is busy (another app may be using it). Type for now."
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CheckInScreen(test: Boolean, blockId: String?, index: Int, onDone: () -> Unit) {
    val ctx = LocalContext.current
    val app = ctx.applicationContext
    val listenSeconds = (FocusTiming.listenMs(ctx) / 1000).toInt().coerceAtLeast(3)
    // The student's tags (Tags sheet); the starting list until they are loaded.
    var subjects by remember { mutableStateOf(Subjects.DEFAULT) }
    val chosenTag = remember { Subjects.chosen(ctx) }
    val key = blockId?.let { CheckIns.key(it, index) }

    var stage by remember { mutableStateOf(if (test) Stage.LISTENING else Stage.CHECKING) }
    var sessions by remember { mutableIntStateOf(0) }
    var resolved by remember { mutableStateOf(false) }
    var round by remember { mutableIntStateOf(0) }
    var ready by remember { mutableStateOf(false) }
    var secondsLeft by remember { mutableIntStateOf(listenSeconds) }
    val raw = remember { mutableStateListOf<String>() }
    var partial by remember { mutableStateOf("") }
    var level by remember { mutableFloatStateOf(0f) }
    var lastSpeech by remember { mutableLongStateOf(0L) }
    var problem by remember { mutableStateOf<String?>(null) }
    var micFailed by remember { mutableStateOf<String?>(null) }
    var typed by remember { mutableStateOf("") }
    var typeHint by remember { mutableStateOf<String?>(null) }
    var stopping by remember { mutableStateOf(false) }
    var askedAt by remember { mutableLongStateOf(System.currentTimeMillis()) }

    var text by remember { mutableStateOf("") }
    var guessed by remember { mutableStateOf<String?>(null) }
    var topic by remember { mutableStateOf<String?>(null) }
    var mood by remember { mutableStateOf<Int?>(null) }
    var command by remember { mutableStateOf<VoiceCommands.Command?>(null) }
    var closeIn by remember { mutableIntStateOf(3) }
    var closeAt by remember { mutableLongStateOf(0L) }
    var saved by remember { mutableStateOf(false) }
    var touched by remember { mutableStateOf(false) }
    var fixing by remember { mutableStateOf<String?>(null) }
    var endedText by remember { mutableStateOf("") }

    var micOk by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
    }
    var micOpen by remember { mutableStateOf(false) }
    var classifier by remember { mutableStateOf<TopicClassifier?>(null) }
    LaunchedEffect(Unit) {
        subjects = withContext(Dispatchers.Default) { Subjects.list(app) }
        classifier = withContext(Dispatchers.Default) { Subjects.classifier(app) }
    }

    // A timed check-in only opens for the session that is waiting now (it may already be answered or over).
    LaunchedEffect(Unit) {
        if (test) return@LaunchedEffect
        val dao = BambooDb.get(app).dao()
        val b = blockId?.let { dao.block(it) }
        val a = dao.active()
        if (b == null || b.status != BlockStatus.IN_PROGRESS.name || a == null || a.blockId != blockId || a.sessionIndex != index) {
            resolved = true
            onDone()
            return@LaunchedEffect
        }
        sessions = b.targetSessions
        CheckIns.shownKey = key
        askedAt = System.currentTimeMillis()
        stage = Stage.LISTENING
    }

    fun closeMic() {
        if (micOpen) {
            micOpen = false
            Earcons.play(ctx, open = false)
        }
    }

    /** Hinglish text, subject and mood from what was said or typed. */
    fun analyse(original: String, written: String) {
        text = written
        val c = classifier ?: TopicClassifier(subjects)
        // What was said decides; when it names no subject, the tag picked on the grove is the guess.
        val found = c.classify("$original $written").best ?: chosenTag?.takeIf { it in subjects }
        command = if (test) null else VoiceCommands.parse("$original $written", subjects).takeIf { it == VoiceCommands.StopForToday }
        guessed = found
        topic = found
        mood = Moods.detect(written) ?: Moods.detect(original)
        closeIn = 3
        closeAt = System.currentTimeMillis() + 3000
        stage = Stage.RESULT
    }

    fun save() {
        if (saved) return
        saved = true
        resolved = true
        if (test || blockId == null) {
            onDone()
            return
        }
        val answer = Heard.Words(
            text = text,
            latencyMs = (System.currentTimeMillis() - askedAt).toInt(),
            subject = topic,
            mood = mood,
            confirmed = touched || topic != guessed,
        )
        val stopNow = command == VoiceCommands.StopForToday
        CheckIns.scope.launch {
            FocusEngine.onCheckIn(app, blockId, index, answer)
            if (stopNow) BambooDb.get(app).dao().block(blockId)?.takeIf { it.status == BlockStatus.IN_PROGRESS.name }?.let {
                FocusEngine.end(app, blockId, EndReason.STOPPED_BY_STUDENT)
            }
            withContext(Dispatchers.Main) { onDone() }
        }
    }

    /**
     * Nothing came: the block stops here (handbook Ch 2). If the phone itself could not listen and nothing was
     * typed, that is not the student's fault and the session still counts (build-5 rule).
     */
    fun noAnswer() {
        if (resolved) return
        resolved = true
        if (test || blockId == null) {
            stage = Stage.STOPPED
            endedText = "Nothing was heard. In a real check-in the block would stop here."
            return
        }
        val failed = micFailed
        stage = if (failed != null) Stage.COUNTED else Stage.STOPPED
        CheckIns.scope.launch {
            val out = FocusEngine.onCheckIn(app, blockId, index, if (failed != null) Heard.Failed(failed) else Heard.Silence)
            val b = out?.block
            if (failed == null && b != null) {
                withContext(Dispatchers.Main) {
                    endedText = "Nothing was said, so the block stopped at ${b.completedSessions} of ${b.targetSessions} sessions."
                }
            }
        }
    }

    fun afterListening() {
        closeMic()
        val heard = (raw + listOf(partial)).filter { it.isNotBlank() }
        when {
            heard.isNotEmpty() -> analyse(heard.joinToString(" "), Hinglish.note(heard))
            micFailed != null -> {
                typeHint = problem
                stage = Stage.TYPING
            }
            else -> noAnswer()
        }
    }

    val recognizer = remember {
        VoiceInput(ctx, VoiceLang.MIX, object : VoiceRecognizer.Listener {
            override fun onListening() {
                ready = true
                if (!micOpen) {
                    micOpen = true
                    Earcons.play(ctx, open = true)
                }
            }
            override fun onPartial(text: String) {
                partial = text
                lastSpeech = System.currentTimeMillis()
            }
            override fun onSegment(text: String) {
                raw += text
                partial = ""
                lastSpeech = System.currentTimeMillis()
            }
            override fun onLevel(level: Float) {
                setLevel(level)
            }
            override fun onProblem(problem: VoiceRecognizer.Problem, code: Int) {
                VoiceLog.add("checkin:problem:${problem.name}:$code")
                setProblem(problemText(problem), problem.name)
                // No voice right now: typing is the way to answer.
                if (problem == VoiceRecognizer.Problem.SILENT_MISSING || problem == VoiceRecognizer.Problem.NO_MIC) toTyping()
            }
            override fun onFinished() {
                if (stage == Stage.LISTENING && (problem == null || stopping)) afterListening()
            }

            private fun setLevel(v: Float) {
                level = v
            }
            private fun setProblem(v: String, name: String) {
                problem = v
                micFailed = name
            }
            private fun toTyping() {
                if (stage != Stage.LISTENING) return
                closeMic()
                val heard = (raw + listOf(partial)).filter { it.isNotBlank() }
                typed = if (heard.isEmpty()) "" else Hinglish.note(heard)
                typeHint = problem
                stage = Stage.TYPING
            }
        })
    }

    fun stopListening() {
        stopping = true
        // Keep what's already on screen and cut the mic now.
        if (micOk && problem == null) recognizer.cancel() else afterListening()
    }

    fun listenAgain() {
        raw.clear()
        partial = ""
        problem = null
        ready = false
        typeHint = null
        stopping = false
        stage = Stage.LISTENING
        round++
    }

    val askMic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        micOk = ok
        if (ok) listenAgain() else {
            problem = "Microphone permission is off. You can type instead."
            typeHint = problem
            stage = Stage.TYPING
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            val changing = (ctx as? android.app.Activity)?.isChangingConfigurations == true
            // A timed pop-up closed (back, swipe away) before it was answered counts as no answer.
            if (!test && !resolved && !changing && blockId != null && stage != Stage.CHECKING) {
                val failed = micFailed
                CheckIns.scope.launch {
                    FocusEngine.onCheckIn(app, blockId, index, if (failed != null) Heard.Failed(failed) else Heard.Silence)
                }
            }
            recognizer.destroy()
            if (micOpen) closeMic()
        }
    }

    // Leaving the test pop-up (Home, another app) stops listening and keeps what was said.
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e ->
            val changing = (ctx as? android.app.Activity)?.isChangingConfigurations == true
            if (e == Lifecycle.Event.ON_STOP && !changing && test && stage == Stage.LISTENING) stopListening()
        }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }

    // One listening round: wait for the mic to open, then listen until a pause after speech or the time is up.
    LaunchedEffect(round, stage == Stage.LISTENING) {
        if (stage != Stage.LISTENING) return@LaunchedEffect
        if (!micOk) {
            if (test) askMic.launch(Manifest.permission.RECORD_AUDIO) else {
                problem = "Microphone permission is off. Open Bamboo once and allow the microphone."
                micFailed = "NO_PERMISSION"
                typeHint = problem
                stage = Stage.TYPING
            }
            return@LaunchedEffect
        }
        recognizer.sessionMs = (listenSeconds + 10) * 1000L
        recognizer.start()
        val readyBy = System.currentTimeMillis() + 5000
        while (!ready && problem == null && System.currentTimeMillis() < readyBy) delay(100)
        val from = System.currentTimeMillis()
        while (stage == Stage.LISTENING) {
            delay(200)
            val elapsed = ((System.currentTimeMillis() - from) / 1000).toInt()
            secondsLeft = (listenSeconds - elapsed).coerceAtLeast(0)
            val paused = raw.isNotEmpty() && partial.isBlank() && System.currentTimeMillis() - lastSpeech > 2500
            if (secondsLeft == 0 || paused) break
        }
        if (stage == Stage.LISTENING) stopListening()
    }

    // The result saves and closes by itself; a stopped or counted screen closes after a while.
    LaunchedEffect(stage) {
        when (stage) {
            Stage.RESULT -> {
                while (!saved) {
                    val left = closeAt - System.currentTimeMillis()
                    if (left <= 0) break
                    closeIn = ((left + 999) / 1000).toInt()
                    delay(200)
                }
                save()
            }
            Stage.STOPPED, Stage.COUNTED -> {
                delay(if (stage == Stage.COUNTED) 6_000 else 15_000)
                onDone()
            }
            Stage.TYPING -> if (!test) {
                // A timed pop-up left open does not keep the screen on forever.
                delay(90_000)
                if (stage == Stage.TYPING) {
                    if (typed.isNotBlank()) analyse(typed, Hinglish.note(listOf(typed))) else noAnswer()
                }
            }
            else -> {}
        }
    }

    // ----- look: the active grove's green, white words, a listening ring -----
    Box(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Bamboo.ActiveTop, Bamboo.ActiveBottom)))
            .statusBarsPadding().navigationBarsPadding().imePadding().testTag("checkin"),
    ) {
        Column(
            Modifier.fillMaxSize().widthIn(max = 520.dp).align(Alignment.TopCenter).padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Spacer(Modifier.height(20.dp))
                if (stage == Stage.LISTENING || stage == Stage.TYPING) {
                    Chip(
                        when {
                            test -> "Try the check-in · nothing is saved"
                            sessions > 0 -> "Check-in · session ${index + 1} of $sessions"
                            else -> "Check-in"
                        },
                    )
                    Text(
                        "Which subject or activity did you work on?",
                        fontSize = 27.sp, lineHeight = 35.sp, fontWeight = FontWeight.Bold, color = Color.White, textAlign = TextAlign.Center,
                    )
                    Text("e.g. “Polity, fundamental rights. Feeling good.”", fontSize = 14.sp, color = Color.White.copy(alpha = 0.72f), textAlign = TextAlign.Center)
                }
                when (stage) {
                    Stage.CHECKING -> {}
                    Stage.LISTENING -> {
                        Spacer(Modifier.height(4.dp))
                        val label = if (!ready && problem == null) "…" else "$secondsLeft s left"
                        ListenRing(secondsLeft / listenSeconds.toFloat(), if (ready) level else 0f, label)
                        val live = (raw + listOf(partial)).filter { it.isNotBlank() }.joinToString(" ") { Hinglish.convert(it) }
                        Text(
                            if (live.isNotBlank()) "“$live”" else when {
                                problem != null -> "The mic didn't start"
                                ready -> "Listening… speak now"
                                else -> "Getting the mic ready…"
                            },
                            fontSize = 19.sp, lineHeight = 28.sp, color = if (live.isNotBlank()) Color.White else Color.White.copy(alpha = 0.72f),
                            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp).testTag("checkin-live"),
                        )
                        problem?.let { Text(it, color = Bamboo.Moon, textAlign = TextAlign.Center, fontSize = 14.sp) }
                        if (!test) {
                            Column(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = 0.12f))
                                    .border(1.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(16.dp)).padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text("You can also say", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                Text("“aaj ke liye bas” to end the block after this session", fontSize = 14.sp, color = Color.White.copy(alpha = 0.85f))
                            }
                            Text("Say nothing and the block stops here.", fontSize = 14.sp, color = Color.White.copy(alpha = 0.72f), textAlign = TextAlign.Center)
                        }
                    }
                    Stage.TYPING -> {
                        typeHint?.let { Text(it, fontSize = 14.sp, color = Bamboo.Moon, textAlign = TextAlign.Center) }
                        val focus = remember { FocusRequester() }
                        OutlinedTextField(
                            value = typed, onValueChange = { typed = it }, minLines = 3,
                            shape = RoundedCornerShape(16.dp),
                            placeholder = { Text("e.g. Polity, fundamental rights. Feeling good.", color = Color.White.copy(alpha = 0.6f)) },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                                focusedBorderColor = Color.White, unfocusedBorderColor = Color.White.copy(alpha = 0.5f),
                                cursorColor = Color.White,
                            ),
                            modifier = Modifier.fillMaxWidth().focusRequester(focus).testTag("checkin-type"),
                        )
                        LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
                        if (!test) Text("Cancel and the block stops here.", fontSize = 14.sp, color = Color.White.copy(alpha = 0.72f))
                        LinkButton("Cancel") { if (test) onDone() else noAnswer() }
                    }
                    Stage.RESULT -> {
                        Spacer(Modifier.height(24.dp))
                        Badge(Icons.Rounded.Check, Bamboo.BeamLight)
                        Text(
                            if (test) "Heard you" else topic?.let { "$it, saved" } ?: "Saved",
                            fontSize = 30.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold, color = Color.White, textAlign = TextAlign.Center,
                        )
                        Text("“$text”", fontSize = 17.sp, lineHeight = 26.sp, color = Color.White.copy(alpha = 0.9f), textAlign = TextAlign.Center, modifier = Modifier.testTag("checkin-text"))
                        if (command == VoiceCommands.StopForToday) {
                            Text(
                                "Ending the block after this session.",
                                fontSize = 15.sp, fontWeight = FontWeight.Medium, color = Bamboo.Ink,
                                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Bamboo.Mint).padding(14.dp).testTag("checkin-command"),
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            ResultTile("Subject", topic ?: "not selected", topic != null, fixing == "subject", Modifier.weight(1f), "checkin-subject") {
                                fixing = if (fixing == "subject") null else "subject"
                                touched = true
                                closeAt = System.currentTimeMillis() + 6000
                            }
                            ResultTile("Mood", mood?.let { Moods.label(it) } ?: "not said", mood != null, fixing == "mood", Modifier.weight(1f), "checkin-mood") {
                                fixing = if (fixing == "mood") null else "mood"
                                touched = true
                                closeAt = System.currentTimeMillis() + 6000
                            }
                        }
                        Text("Wrong? Tap one to change it.", fontSize = 14.sp, color = Color.White.copy(alpha = 0.72f))
                        if (fixing == "subject") {
                            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                subjects.forEach { s ->
                                    Pick(s, s == topic) {
                                        topic = if (topic == s) null else s
                                        touched = true
                                        closeAt = System.currentTimeMillis() + 4000
                                    }
                                }
                            }
                        }
                        if (fixing == "mood") {
                            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                (0..4).forEach { m ->
                                    Pick(Moods.label(m), m == mood) {
                                        mood = if (mood == m) null else m
                                        touched = true
                                        closeAt = System.currentTimeMillis() + 4000
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.2f))) {
                            Box(Modifier.fillMaxWidth(1f - (closeIn / 6f).coerceIn(0f, 1f)).height(4.dp).background(Color.White))
                        }
                        Text(
                            if (test) "Closing in $closeIn s" else "Back to focus in $closeIn s · the screen turns off by itself",
                            fontSize = 13.sp, color = Color.White.copy(alpha = 0.72f), textAlign = TextAlign.Center,
                        )
                    }
                    Stage.COUNTED -> {
                        Spacer(Modifier.height(40.dp))
                        Badge(Icons.Rounded.Check, Bamboo.BeamLight)
                        Text("Session counted", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.testTag("checkin-counted"))
                        Text(
                            "The phone couldn't listen this time, which isn't your fault, so this session still counts.",
                            fontSize = 16.sp, lineHeight = 24.sp, color = Color.White.copy(alpha = 0.9f), textAlign = TextAlign.Center,
                        )
                    }
                    Stage.STOPPED -> {
                        Spacer(Modifier.height(40.dp))
                        Badge(Icons.Rounded.Pause, Bamboo.Moon)
                        Text(
                            if (test) "Nothing heard" else "Block stopped",
                            fontSize = 30.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.testTag("checkin-stopped"),
                        )
                        Text(
                            endedText.ifBlank { "Nothing was said at this check-in." },
                            fontSize = 16.sp, lineHeight = 24.sp, color = Color.White.copy(alpha = 0.9f), textAlign = TextAlign.Center,
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
            // The buttons sit at the bottom, like Utho's.
            Column(Modifier.fillMaxWidth().padding(bottom = 24.dp, top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                when (stage) {
                    Stage.LISTENING -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        // Typing works everywhere, also when you can't talk (library) or the mic fails.
                        PopButton("Type", Icons.Rounded.Keyboard, filled = false, modifier = Modifier.weight(1f).testTag("checkin-type-instead")) {
                            recognizer.destroy()
                            closeMic()
                            val heard = (raw + listOf(partial)).filter { it.isNotBlank() }
                            typed = if (heard.isEmpty()) "" else Hinglish.note(heard)
                            stage = Stage.TYPING
                        }
                        PopButton("Done", null, filled = true, modifier = Modifier.weight(2f).testTag("checkin-done")) { stopListening() }
                    }
                    Stage.TYPING -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        PopButton("Speak", Icons.Rounded.Mic, filled = false, modifier = Modifier.weight(1f).testTag("checkin-speak")) { listenAgain() }
                        PopButton("Next", null, filled = true, enabled = typed.isNotBlank(), modifier = Modifier.weight(2f).testTag("checkin-next")) {
                            if (typed.isNotBlank()) analyse(typed, Hinglish.note(listOf(typed)))
                        }
                    }
                    Stage.RESULT -> PopButton(if (test) "Close ($closeIn)" else "Done", null, filled = true, modifier = Modifier.fillMaxWidth().testTag("checkin-save")) {
                        touched = true
                        save()
                    }
                    Stage.STOPPED, Stage.COUNTED -> PopButton("Close", null, filled = true, modifier = Modifier.fillMaxWidth().testTag("checkin-close")) { onDone() }
                    Stage.CHECKING -> {}
                }
            }
        }
    }
}

@Composable
private fun Chip(text: String) {
    Row(
        Modifier.height(34.dp).clip(RoundedCornerShape(17.dp)).background(Color.White.copy(alpha = 0.14f))
            .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(17.dp)).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(Icons.Rounded.Mic, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
        Text(text, fontSize = 14.sp, color = Color.White)
    }
}

@Composable
private fun Badge(icon: ImageVector, tint: Color) {
    Box(Modifier.size(64.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(32.dp))
    }
}

@Composable
private fun ResultTile(label: String, value: String, known: Boolean, open: Boolean, modifier: Modifier, tag: String, onClick: () -> Unit) {
    Column(
        modifier.height(96.dp).clip(RoundedCornerShape(20.dp)).background(if (open) Bamboo.Mint else Bamboo.Card)
            .border(if (open) 2.dp else 0.dp, if (open) Bamboo.Emerald else Color.Transparent, RoundedCornerShape(20.dp))
            .clickable(onClick = onClick).padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
    ) {
        Text(label, fontSize = 13.sp, color = Bamboo.InkSoft)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                value, fontSize = if (value.length > 9) 17.sp else 21.sp, fontWeight = FontWeight.Bold,
                color = if (known) Bamboo.Ink else Bamboo.InkSoft, maxLines = 1, modifier = Modifier.weight(1f, fill = false).testTag(tag),
            )
            Icon(Icons.Rounded.Edit, contentDescription = null, tint = Bamboo.InkSoft, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
private fun Pick(text: String, on: Boolean, onClick: () -> Unit) {
    Text(
        text,
        fontSize = 14.sp,
        color = if (on) Bamboo.Ink else Color.White,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(if (on) Color.White else Color.White.copy(alpha = 0.14f))
            .border(1.dp, Color.White.copy(alpha = if (on) 1f else 0.3f), RoundedCornerShape(50))
            .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp),
    )
}

@Composable
private fun PopButton(text: String, icon: ImageVector?, filled: Boolean, modifier: Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Row(
        modifier.height(54.dp).clip(RoundedCornerShape(50))
            .background(if (filled) Color.White.copy(alpha = if (enabled) 1f else 0.4f) else Color.White.copy(alpha = 0.14f))
            .border(if (filled) 0.dp else 1.dp, Color.White.copy(alpha = 0.3f), RoundedCornerShape(50))
            .clickable(enabled = enabled, onClick = onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = if (filled) Bamboo.ActiveBottom else Color.White, modifier = Modifier.size(20.dp))
            Spacer(Modifier.size(8.dp))
        }
        Text(text, color = if (filled) Bamboo.ActiveBottom else Color.White, style = MaterialTheme.typography.labelLarge.copy(fontSize = 16.sp))
    }
}

@Composable
private fun LinkButton(text: String, onClick: () -> Unit) {
    Text(
        text, color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.labelLarge,
        modifier = Modifier.clip(RoundedCornerShape(50)).clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
    )
}

/** Utho's listening ring: time left around the edge, the mic in the middle, and bars that move with your voice. */
@Composable
private fun ListenRing(fraction: Float, level: Float, label: String) {
    Box(Modifier.size(230.dp).testTag("checkin-ring"), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = 12.dp.toPx()
            val inset = w / 2
            val s = Size(size.width - w, size.height - w)
            drawArc(Color.White.copy(alpha = 0.18f), -90f, 360f, false, Offset(inset, inset), s, style = Stroke(w))
            drawArc(Bamboo.BeamLight, -90f, 360f * fraction.coerceIn(0f, 1f), false, Offset(inset, inset), s, style = Stroke(w, cap = StrokeCap.Round))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(68.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Mic, contentDescription = null, tint = Color.White, modifier = Modifier.size(32.dp))
            }
            Row(Modifier.height(34.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf(10 to 0.4f, 18 to 0.6f, 30 to 0.9f, 22 to 0.8f, 34 to 1f, 26 to 0.85f, 14 to 0.6f, 20 to 0.7f, 10 to 0.4f).forEach { (h, o) ->
                    val scaled = (6 + (h - 6) * (0.15f + 0.85f * level.coerceIn(0f, 1f))).dp
                    Box(Modifier.size(6.dp, scaled).clip(RoundedCornerShape(3.dp)).background(Color.White.copy(alpha = o)))
                }
            }
            Text(label, fontSize = 14.sp, color = Color.White.copy(alpha = 0.8f))
        }
    }
}
