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
import androidx.compose.foundation.layout.displayCutoutPadding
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
import androidx.compose.runtime.key
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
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
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.riziuzi.bamboo.core.BlockStatus
import com.riziuzi.bamboo.core.EndReason
import com.riziuzi.bamboo.data.BambooDb
import com.riziuzi.bamboo.desk.CheckCamera
import com.riziuzi.bamboo.desk.CheckPhoto
import com.riziuzi.bamboo.focus.CheckIns
import com.riziuzi.bamboo.focus.DayProgress
import com.riziuzi.bamboo.focus.FocusEngine
import com.riziuzi.bamboo.focus.FocusTiming
import com.riziuzi.bamboo.focus.Heard
import com.riziuzi.bamboo.sleep.AlarmLoud
import com.riziuzi.bamboo.text.Hinglish
import com.riziuzi.bamboo.text.MeaningModel
import com.riziuzi.bamboo.text.Moods
import com.riziuzi.bamboo.text.Subjects
import com.riziuzi.bamboo.text.TopicClassifier
import com.riziuzi.bamboo.text.VoiceCommands
import com.riziuzi.bamboo.ui.checkin.CheckInPage
import com.riziuzi.bamboo.ui.checkin.DONE_MS
import com.riziuzi.bamboo.ui.checkin.FADE_MS
import com.riziuzi.bamboo.ui.checkin.CheckInStage as Stage
import com.riziuzi.bamboo.voice.AudioGuard
import com.riziuzi.bamboo.voice.Earcons
import com.riziuzi.bamboo.voice.VoiceInput
import com.riziuzi.bamboo.voice.VoiceLang
import com.riziuzi.bamboo.voice.VoiceSettings
import com.riziuzi.bamboo.voice.VoiceLog
import com.riziuzi.bamboo.voice.VoiceRecognizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Utho's check-in pop-up, in Bamboo's colours. Ways in:
 *  - TIMED: the time of a check-in has come. The pop-up opens by itself (also over the lock screen), plays the soft bowl
 *    when the mic is really listening and shows the words as they are heard. Any words count, and so does a tap on the
 *    circle, with or without words. "Cancel the check-in" leaves out only this one, "Stop the block" ends the block.
 *    No reaction at all: the block stops here.
 *  - TEST: the same pop-up from the side panel, to try it any time; nothing is saved.
 */
class CheckInActivity : ComponentActivity() {
    private var shownKey: String? = null
    private var dark by mutableStateOf(false)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // The same pop-up asked for twice (full-screen notification and direct start): keep the open one.
        if (keyOf(intent) == shownKey) return
        setIntent(intent)
        recreate()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(androidx.activity.SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT), androidx.activity.SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        // Black from the first frame (no light flash on a dark lock screen); the content rises out of it.
        window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(android.graphics.Color.BLACK))
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        BackToDark.bare(this, black = true)
        CheckIns.cancel(this)
        CheckIns.pageAt = System.currentTimeMillis()
        AudioGuard.recover(this)
        MeaningModel.preload(this)
        shownKey = keyOf(intent)
        val test = intent.getBooleanExtra(EXTRA_TEST, false)
        val blockId = intent.getStringExtra(EXTRA_BLOCK)
        val index = intent.getIntExtra(EXTRA_INDEX, -1)
        AppLook.start(this)
        setContent {
            FollowLook()
            BambooTheme {
                if (dark) DarkPage { finish() } else Box(Modifier.fillMaxSize()) {
                    CheckInScreen(test, blockId, index, first = intent.getBooleanExtra(EXTRA_FIRST, false)) { leave() }
                    // Try the check-in is only for testing: a light red "test" mark at the top.
                    if (test && !intent.getBooleanExtra(EXTRA_FIRST, false)) TestMark(Modifier.align(Alignment.TopStart).displayCutoutPadding().padding(start = 14.dp, top = 20.dp))
                }
            }
        }
    }

    /** On a phone that was locked the screen goes dark again: the lock screen would only pull somebody out of their work. */
    private fun leave() {
        if (dark || isFinishing) return
        if (BackToDark.due(this)) { dark = true; BackToDark.begin(this) } else finish()
    }

    private fun keyOf(i: Intent): String =
        if (i.getBooleanExtra(EXTRA_TEST, false)) "test" else "${i.getStringExtra(EXTRA_BLOCK)}#${i.getIntExtra(EXTRA_INDEX, -1)}"

    companion object {
        const val EXTRA_BLOCK = "block"
        const val EXTRA_INDEX = "index"
        const val EXTRA_TEST = "test"

        /** The first one, in the first minutes of the app: it is the real thing to the student, not a test. */
        const val EXTRA_FIRST = "first"

        /** The check-in for session [index] of [blockId]. */
        fun timed(ctx: Context, blockId: String, index: Int): Intent = Intent(ctx, CheckInActivity::class.java)
            .putExtra(EXTRA_BLOCK, blockId).putExtra(EXTRA_INDEX, index)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)

        /** Try the check-in: listens like a real one but saves nothing. */
        fun test(ctx: Context): Intent = Intent(ctx, CheckInActivity::class.java).putExtra(EXTRA_TEST, true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    }
}

private fun problemText(p: VoiceRecognizer.Problem): String = when (p) {
    VoiceRecognizer.Problem.NO_RECOGNIZER -> "Speech recognition is missing. Install or update the Google app."
    VoiceRecognizer.Problem.NO_PERMISSION -> "Microphone permission is needed."
    VoiceRecognizer.Problem.LANGUAGE_MISSING -> "The Hindi voice pack is not installed."
    VoiceRecognizer.Problem.NETWORK_NEEDED -> "Offline voice is not installed. Connect to the internet once to download it."
    VoiceRecognizer.Problem.OTHER -> "Not understood. Try again."
    VoiceRecognizer.Problem.SILENT_MISSING -> "Voice input is not available. Please type."
    VoiceRecognizer.Problem.NO_MIC -> "Another app is using the microphone. Please type."
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CheckInScreen(test: Boolean, blockId: String?, index: Int, first: Boolean, onDone: () -> Unit) {
    val ctx = LocalContext.current
    val app = ctx.applicationContext
    val listenSeconds = (FocusTiming.listenMs(ctx) / 1000).toInt().coerceAtLeast(3)
    // The student's tags (Tags sheet); the starting list until they are loaded.
    var subjects by remember { mutableStateOf(Subjects.DEFAULT) }
    val chosenTag = remember { Subjects.chosen(ctx) }
    val key = blockId?.let { CheckIns.key(it, index) }

    var stage by remember { mutableStateOf(if (test) Stage.LISTENING else Stage.CHECKING) }
    var resolved by remember { mutableStateOf(false) }
    var round by remember { mutableIntStateOf(0) }
    var ready by remember { mutableStateOf(false) }
    var secondsLeft by remember { mutableIntStateOf(listenSeconds) }
    val raw = remember { mutableStateListOf<String>() }
    var partial by remember { mutableStateOf("") }
    var level by remember { mutableFloatStateOf(0f) }
    var lastSpeech by remember { mutableLongStateOf(0L) }
    var lastLoud by remember { mutableLongStateOf(0L) }
    var progress by remember { mutableStateOf<DayProgress?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }
    var micFailed by remember { mutableStateOf<String?>(null) }
    var typed by remember { mutableStateOf("") }
    var typeHint by remember { mutableStateOf<String?>(null) }
    var stopping by remember { mutableStateOf(false) }
    var askedAt by remember { mutableLongStateOf(System.currentTimeMillis()) }
    /** The time of this check-in, also when its page opened later. */
    var dueAt by remember { mutableLongStateOf(askedAt) }

    var text by remember { mutableStateOf("") }
    var guessed by remember { mutableStateOf<String?>(null) }
    var topic by remember { mutableStateOf<String?>(null) }
    var mood by remember { mutableStateOf<Int?>(null) }
    var command by remember { mutableStateOf<VoiceCommands.Command?>(null) }
    var closeAt by remember { mutableLongStateOf(0L) }
    var saved by remember { mutableStateOf(false) }
    var touched by remember { mutableStateOf(false) }
    // With "Ask me aloud" on it asks before the mic opens.
    var about by remember { mutableStateOf(chosenTag ?: "work") }
    var asking by remember { mutableStateOf(false) }
    val asker = remember { com.riziuzi.bamboo.voice.Asker(app) }
    DisposableEffect(Unit) { onDispose { asker.stop() } }

    var micOk by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
    }
    var micOpen by remember { mutableStateOf(false) }
    var askPage by remember { mutableStateOf(false) }
    // The one photo of this check-in. Nothing waits for it, except the closing page, and that one second at most.
    var taking by remember { mutableStateOf(false) }
    val closing = rememberCoroutineScope()
    fun done() {
        if (!taking) onDone() else closing.launch { withTimeoutOrNull(1_000L) { while (taking) delay(50) }; onDone() }
    }
    var classifier by remember { mutableStateOf<TopicClassifier?>(null) }
    LaunchedEffect(Unit) {
        subjects = withContext(Dispatchers.Default) { Subjects.list(app) }
        classifier = withContext(Dispatchers.Default) { Subjects.classifier(app) }
    }

    // A timed check-in only opens for the session that is waiting now (it may already be answered or over).
    LaunchedEffect(Unit) {
        if (test) {
            // A test shows today's own plan; the session, and a day without a plan, are examples.
            val p = DayProgress.read(app, null, 0, about)
            progress = when {
                first -> p
                p.planned == 0 -> DayProgress.EXAMPLE
                else -> p.copy(session = DayProgress.EXAMPLE.session?.copy(name = p.rows.first().name))
            }
            return@LaunchedEffect
        }
        val dao = BambooDb.get(app).dao()
        val b = blockId?.let { dao.block(it) }
        val a = dao.active()
        if (b == null || b.status != BlockStatus.IN_PROGRESS.name || a == null || a.blockId != blockId || a.sessionIndex != index) {
            resolved = true
            onDone()
            return@LaunchedEffect
        }
        val item = com.riziuzi.bamboo.web.WebState.itemOf(b) { app.getSharedPreferences("ui", android.content.Context.MODE_PRIVATE).getString("slot:$it", null) }?.let { dao.planItem(it) }
        about = item?.let(com.riziuzi.bamboo.web.WebState::name)?.takeIf { it != "Focus" } ?: b.title?.takeIf { it.isNotBlank() && !FocusEngine.isTest(app, b.clientEventId) } ?: chosenTag ?: "work"
        CheckIns.shownKey = key
        progress = runCatching { DayProgress.read(app, blockId, index, about) }.getOrNull()
        askedAt = System.currentTimeMillis()
        dueAt = minOf(a.sessionEndsAtUtc, askedAt)
        stage = Stage.LISTENING
    }

    fun closeMic() {
        if (micOpen) {
            micOpen = false
            Earcons.play(ctx, open = false, key = VoiceSettings.earcon(ctx))
        }
    }

    /** Hinglish text, subject and mood from what was said or typed. */
    fun analyse(original: String, written: String) {
        text = written
        val c = classifier ?: TopicClassifier(subjects)
        // What was said decides; when it names no subject, the tag picked on the grove is the guess.
        val found = c.classify("$original $written").best ?: chosenTag?.takeIf { it in subjects }
        command = if (test || !VoiceSettings.now(ctx).commands) null else VoiceCommands.parse("$original $written", subjects).takeIf { it == VoiceCommands.StopForToday }
        guessed = found
        topic = found
        mood = Moods.detect(written) ?: Moods.detect(original)
        // The done moment (2 s), then the fade (0.9 s), then it saves and closes.
        closeAt = System.currentTimeMillis() + DONE_MS + FADE_MS
        stage = Stage.RESULT
    }

    /** A tap on the circle without any words: it counts, and the chosen subject is the guess. */
    fun countTap() {
        text = ""
        command = null
        guessed = chosenTag?.takeIf { it in subjects }
        topic = guessed
        mood = null
        closeAt = System.currentTimeMillis() + DONE_MS + FADE_MS
        stage = Stage.RESULT
    }

    fun save() {
        if (saved) return
        saved = true
        resolved = true
        if (test || blockId == null) {
            done()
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
            withContext(Dispatchers.Main) { done() }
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
            return
        }
        val failed = micFailed
        stage = if (failed != null) Stage.COUNTED else Stage.STOPPED
        CheckIns.scope.launch {
            FocusEngine.onCheckIn(app, blockId, index, if (failed != null) Heard.Failed(failed) else Heard.Silence)
        }
    }

    fun afterListening() {
        closeMic()
        var heard = (raw + listOf(partial)).filter { it.isNotBlank() }
        // Voice commands (☰ › Voice): "start over" listens again, a closing "done" is dropped.
        when (if (VoiceSettings.now(ctx).commands) com.riziuzi.bamboo.voice.CheckInCommands.of(heard) else null) {
            com.riziuzi.bamboo.voice.CheckInCommands.Cmd.START_OVER -> {
                raw.clear(); partial = ""; problem = null; ready = false; typeHint = null; stopping = false; secondsLeft = listenSeconds
                stage = Stage.LISTENING
                round++
                return
            }
            com.riziuzi.bamboo.voice.CheckInCommands.Cmd.DONE -> heard = com.riziuzi.bamboo.voice.CheckInCommands.withoutDone(heard)
            null -> {}
        }
        when {
            heard.isNotEmpty() -> analyse(heard.joinToString(" "), VoiceSettings.note(ctx, heard))
            micFailed != null -> {
                typeHint = problem
                stage = Stage.TYPING
            }
            else -> noAnswer()
        }
    }

    val recognizer = remember {
        VoiceInput(ctx, VoiceSettings.lang(ctx), object : VoiceRecognizer.Listener {
            override fun onListening() {
                ready = true
                if (!micOpen) {
                    micOpen = true
                    Earcons.play(ctx, open = true, key = VoiceSettings.earcon(ctx))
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
                if (v > 0.2f) lastLoud = System.currentTimeMillis()
            }
            private fun setProblem(v: String, name: String) {
                problem = v
                micFailed = name
            }
            private fun toTyping() {
                if (stage != Stage.LISTENING) return
                closeMic()
                val heard = (raw + listOf(partial)).filter { it.isNotBlank() }
                typed = if (heard.isEmpty()) "" else VoiceSettings.note(ctx, heard)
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

    /** A tap on the middle of the circle: the check-in counts at once, with the words that are there, or without any. */
    fun count() {
        if (stage != Stage.LISTENING && stage != Stage.TYPING) return
        val listening = stage == Stage.LISTENING
        val heard = (if (listening) raw + listOf(partial) else listOf(typed)).filter { it.isNotBlank() }
        val said = if (listening) com.riziuzi.bamboo.voice.CheckInCommands.withoutDone(heard).ifEmpty { heard } else heard
        // The stage changes first: the microphone that closes must not be taken for silence.
        if (said.isEmpty()) countTap() else analyse(said.joinToString(" "), VoiceSettings.note(ctx, said))
        asker.hush()
        if (listening) recognizer.cancel()
        closeMic()
    }

    /** "Cancel the check-in" and "Stop the block": [end] is what the page shows, and [tell] does it. */
    fun leave(end: Stage, tell: suspend () -> Unit) {
        if (resolved || (stage != Stage.LISTENING && stage != Stage.TYPING)) return
        val listening = stage == Stage.LISTENING
        resolved = true
        closeAt = System.currentTimeMillis() + DONE_MS + FADE_MS
        stage = end
        asker.hush()
        if (listening) recognizer.cancel()
        closeMic()
        if (!test && blockId != null) CheckIns.scope.launch { tell() }
    }

    fun listenAgain() {
        raw.clear()
        partial = ""
        problem = null
        ready = false
        typeHint = null
        stopping = false
        secondsLeft = listenSeconds
        stage = Stage.LISTENING
        round++
    }

    val askMic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        micOk = ok
        if (ok) listenAgain() else {
            goWithout(ctx, setOf(com.riziuzi.bamboo.phone.What.MIC.name))
            problem = "Microphone permission is off. Please type."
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

    /** A phone call: the page makes room and comes back after it, or asks for typing when the call goes on for too long. */
    fun madeRoom(): Boolean {
        if (test || key == null || !AlarmLoud.calls(app)) return false
        when {
            raw.isNotEmpty() || partial.isNotBlank() -> stopListening()
            CheckIns.typed == key -> {
                closeMic()
                problem = "The phone is in a call. Please type."
                micFailed = "CALL"
                typeHint = problem
                stage = Stage.TYPING
            }
            else -> { resolved = true; CheckIns.later = key; onDone() }
        }
        return true
    }

    // "Photo at check-ins": one photo as soon as the page asks. The camera is open only while this page is.
    val asks = stage != Stage.CHECKING && !test && blockId != null
    LaunchedEffect(asks) {
        if (!asks || blockId == null || resolved || AlarmLoud.calls(app) || !CheckPhoto.begin(app, blockId, index)) return@LaunchedEffect
        var shot: CheckCamera.Shot? = null
        taking = true
        try {
            shot = CheckCamera.shoot(ctx, owner)
            // Long enough to be seen.
            if (shot != null) delay(400)
        } finally {
            taking = false
            val s = shot
            if (s == null) CheckPhoto.failed(blockId, index, "no picture") else CheckIns.scope.launch {
                val seen = runCatching { CheckCamera.examine(s) }.getOrNull()
                if (seen == null) CheckPhoto.failed(blockId, index, "not examined") else CheckPhoto.taken(app, blockId, index, dueAt, seen.first, s.photo, seen.second)
            }
        }
    }

    // One listening round: wait for the mic to open, then listen until a pause after speech or the time is up. Somebody who
    // is still speaking when the time is up is not cut off: the sentence may be finished, for ten more seconds at most.
    LaunchedEffect(round, stage == Stage.LISTENING) {
        if (stage != Stage.LISTENING || madeRoom()) return@LaunchedEffect
        if (!micOk) {
            if (test) askPage = true else {
                // Chose to type: that is no fault, and nothing has to be said about it.
                if (!typesOnly(ctx)) {
                    problem = "Microphone permission is off. Open Bamboo to allow it."
                    micFailed = "NO_PERMISSION"
                    typeHint = problem
                }
                stage = Stage.TYPING
            }
            return@LaunchedEffect
        }
        // The mic opens at once. Only with "Ask me aloud" on (Settings) comes the question first, and then the mic, so
        // that it never hears itself.
        if (round == 0 && asker.wanted()) {
            asking = true
            asker.say(com.riziuzi.bamboo.voice.Asker.question(about, VoiceSettings.now(ctx).lang == com.riziuzi.bamboo.voice.VoiceLang.HINDI))
            asking = false
            if (stage != Stage.LISTENING) return@LaunchedEffect
        }
        recognizer.sessionMs = (listenSeconds + 10) * 1000L
        recognizer.start()
        val readyBy = System.currentTimeMillis() + 5000
        while (!ready && problem == null && System.currentTimeMillis() < readyBy) delay(100)
        val from = System.currentTimeMillis()
        while (stage == Stage.LISTENING) {
            delay(200)
            if (madeRoom()) return@LaunchedEffect
            val elapsed = ((System.currentTimeMillis() - from) / 1000).toInt()
            secondsLeft = (listenSeconds - elapsed).coerceAtLeast(0)
            val t = System.currentTimeMillis()
            val paused = raw.isNotEmpty() && partial.isBlank() && t - lastSpeech > 2500
            val over = t - from - listenSeconds * 1000L
            val speaking = t - lastSpeech < 1500 || (t - lastLoud < 800 && over < 2000)
            if (paused || over >= 10_000 || (over >= 0 && !speaking)) break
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
                    delay(200)
                }
                save()
            }
            Stage.CANCELLED, Stage.ENDED -> {
                delay((closeAt - System.currentTimeMillis()).coerceAtLeast(0L))
                done()
            }
            Stage.STOPPED, Stage.COUNTED -> {
                delay(6_000)
                done()
            }
            Stage.TYPING -> if (!test) {
                // A timed pop-up left open does not keep the screen on forever.
                delay(90_000)
                if (stage == Stage.TYPING) {
                    if (typed.isNotBlank()) analyse(typed, VoiceSettings.note(ctx, listOf(typed))) else noAnswer()
                }
            }
            else -> {}
        }
    }

    // ----- look (28 Dec 2026): one moving picture (today, this session, the voice, the seconds) and the words, nothing else. -----
    val live = (raw + listOf(partial)).filter { it.isNotBlank() }.joinToString(" ") { if (VoiceSettings.now(ctx).hinglishWriting) Hinglish.convert(it) else it }
    val words = when (stage) {
        Stage.LISTENING -> live
        Stage.RESULT -> text
        else -> ""
    }
    CheckInPage(
        stage = stage,
        progress = progress,
        words = words,
        note = when (stage) {
            Stage.STOPPED -> "Block stopped"
            Stage.COUNTED -> "The microphone was not available."
            Stage.TYPING -> typeHint
            Stage.LISTENING -> problem
            else -> null
        },
        open = ready && !asking && problem == null,
        level = level,
        seconds = secondsLeft,
        doneAt = if (stage == Stage.RESULT || stage == Stage.CANCELLED || stage == Stage.ENDED) closeAt - DONE_MS - FADE_MS else 0L,
        typed = typed,
        onTyped = { typed = it },
        onType = {
            recognizer.destroy()
            closeMic()
            val heard = (raw + listOf(partial)).filter { it.isNotBlank() }
            typed = if (heard.isEmpty()) "" else VoiceSettings.note(ctx, heard)
            stage = Stage.TYPING
        },
        onSpeak = { listenAgain() },
        onCount = { count() },
        onCancel = { leave(Stage.CANCELLED) { FocusEngine.onCheckIn(app, blockId!!, index, Heard.Cancelled) } },
        onStop = { leave(Stage.ENDED) { com.riziuzi.bamboo.focus.FocusService.stop(app) } },
        onClose = {
            when (stage) {
                // While it still asks aloud, going back only skips the question.
                Stage.LISTENING -> if (asking) asker.hush() else if (test && live.isBlank()) onDone() else stopListening()
                Stage.TYPING -> if (test) onDone() else noAnswer()
                Stage.RESULT -> { touched = true; save() }
                else -> done()
            }
        },
        photo = taking,
    )
    if (askPage) AskPage(com.riziuzi.bamboo.phone.What.MIC, onYes = { askPage = false; askMic.launch(Manifest.permission.RECORD_AUDIO) }, onNo = { askPage = false; stage = Stage.TYPING })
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
