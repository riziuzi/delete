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
import com.riziuzi.bamboo.voice.VoiceSettings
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
        enableEdgeToEdge(androidx.activity.SystemBarStyle.dark(android.graphics.Color.TRANSPARENT), androidx.activity.SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        // Black from the first frame (no light flash on a dark lock screen); the content rises out of it.
        window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(android.graphics.Color.BLACK))
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        CheckIns.cancel(this)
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
                Box(Modifier.fillMaxSize()) {
                    CheckInScreen(test, blockId, index) { finish() }
                    // Try the check-in is only for testing: a light red "test" mark at the top.
                    if (test && !intent.getBooleanExtra(EXTRA_FIRST, false)) TestMark(Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 10.dp))
                }
            }
        }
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

private enum class Stage { CHECKING, LISTENING, TYPING, RESULT, COUNTED, STOPPED }

/** What Pan does: asks, listens, writes it down, is glad, or takes an honest no. */
internal enum class Ear(val pal: Pal) { ASKING(Pal.PAN_WAVE), LISTENING(Pal.PAN_LOOK), WRITING(Pal.PAN_READ), GLAD(Pal.PAN_CHEER), NO(Pal.PAN_LOVE), GONE(Pal.PAN_TEA) }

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
    // Pan asks aloud before the mic opens: what is asked, and whether the honest answer was no.
    var about by remember { mutableStateOf(chosenTag ?: "work") }
    var asking by remember { mutableStateOf(false) }
    var saidNo by remember { mutableStateOf(false) }
    val asker = remember { com.riziuzi.bamboo.voice.Asker(app) }
    DisposableEffect(Unit) { onDispose { asker.stop() } }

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
        val item = com.riziuzi.bamboo.web.WebState.itemOf(b) { app.getSharedPreferences("ui", android.content.Context.MODE_PRIVATE).getString("slot:$it", null) }?.let { dao.planItem(it) }
        about = item?.let(com.riziuzi.bamboo.web.WebState::name)?.takeIf { it != "Focus" } ?: b.title?.takeIf { it.isNotBlank() && !FocusEngine.isTest(app, b.clientEventId) } ?: chosenTag ?: "work"
        CheckIns.shownKey = key
        askedAt = System.currentTimeMillis()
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
        val plain = com.riziuzi.bamboo.text.YesNo.of(original) ?: com.riziuzi.bamboo.text.YesNo.of(written)
        saidNo = plain == com.riziuzi.bamboo.text.YesNo.Said.NO && command == null
        // A plain yes is about what was planned.
        if (plain == com.riziuzi.bamboo.text.YesNo.Said.YES) text = about
        mood = Moods.detect(written) ?: Moods.detect(original)
        closeIn = 3
        // The done moment (2 s), then the fade (0.9 s), then it saves and closes.
        closeAt = System.currentTimeMillis() + DONE_MS + FADE_MS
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
        val heard = if (saidNo) Heard.No else answer
        CheckIns.scope.launch {
            FocusEngine.onCheckIn(app, blockId, index, heard)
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
        var heard = (raw + listOf(partial)).filter { it.isNotBlank() }
        // Voice commands (☰ › Voice): "start over" listens again, "cancel" turns to typing, a closing "done" is dropped.
        when (if (VoiceSettings.now(ctx).commands) com.riziuzi.bamboo.voice.CheckInCommands.of(heard) else null) {
            com.riziuzi.bamboo.voice.CheckInCommands.Cmd.START_OVER -> {
                raw.clear(); partial = ""; problem = null; ready = false; typeHint = null; stopping = false
                stage = Stage.LISTENING
                round++
                return
            }
            com.riziuzi.bamboo.voice.CheckInCommands.Cmd.CANCEL -> {
                typed = ""
                stage = Stage.TYPING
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
        // The question first, out loud, and only then the mic (so it never hears itself).
        if (round == 0) {
            asking = true
            val said = asker.say(com.riziuzi.bamboo.voice.Asker.question(about, VoiceSettings.now(ctx).lang == com.riziuzi.bamboo.voice.VoiceLang.HINDI))
            // Not said aloud: the question still stands on the screen for a moment.
            if (!said && !Motion.calm) delay(1_400)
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
                    if (typed.isNotBlank()) analyse(typed, VoiceSettings.note(ctx, listOf(typed))) else noAnswer()
                }
            }
            else -> {}
        }
    }

    // ----- look (round 3, "Starry swirl"): a painted night sky rising out of black; "I worked on …" and the words as
    // they are heard; only a keyboard and a cross. Done: a new star is born, the sky slows, and after 2 s it fades. -----
    val live = (raw + listOf(partial)).filter { it.isNotBlank() }.joinToString(" ") { if (VoiceSettings.now(ctx).hinglishWriting) Hinglish.convert(it) else it }
    val shown = when (stage) {
        Stage.LISTENING -> live
        Stage.RESULT -> text
        else -> ""
    }
    CheckInSky(
        stage = stage,
        ear = when {
            stage == Stage.RESULT -> if (saidNo) Ear.NO else Ear.GLAD
            stage == Stage.STOPPED || stage == Stage.COUNTED -> Ear.GONE
            asking -> Ear.ASKING
            live.isNotBlank() -> Ear.WRITING
            else -> Ear.LISTENING
        },
        question = if (asking && stage == Stage.LISTENING) com.riziuzi.bamboo.voice.Asker.shown(about) else null,
        words = shown,
        level = if (stage == Stage.LISTENING && ready) level else 0f,
        doneAt = if (stage == Stage.RESULT) closeAt - DONE_MS - FADE_MS else 0L,
        typed = typed,
        onTyped = { typed = it },
        note = when (stage) {
            Stage.STOPPED -> if (test) "I heard nothing." else "I heard nothing, so I stopped."
            Stage.COUNTED -> "The phone could not listen. It still counts."
            Stage.RESULT -> if (saidNo) "Thank you for telling me." else null
            Stage.TYPING -> typeHint
            Stage.LISTENING -> problem
            else -> null
        },
        onKeyboard = {
            recognizer.destroy()
            closeMic()
            val heard = (raw + listOf(partial)).filter { it.isNotBlank() }
            typed = if (heard.isEmpty()) "" else VoiceSettings.note(ctx, heard)
            stage = Stage.TYPING
        },
        onSpeak = { listenAgain() },
        onNext = { if (typed.isNotBlank()) analyse(typed, VoiceSettings.note(ctx, listOf(typed))) },
        onCross = {
            when (stage) {
                // While Pan still asks, the cross only skips the question.
                Stage.LISTENING -> if (asking) asker.hush() else stopListening()
                Stage.TYPING -> if (test) onDone() else noAnswer()
                Stage.RESULT -> { touched = true; save() }
                else -> onDone()
            }
        },
    )
}

/** The done moment shows for 2 s, then the sky fades to black (the lock screen) in 0.9 s. */
private const val DONE_MS = 2000L
private const val FADE_MS = 900L

private val Cormorant = androidx.compose.ui.text.font.FontFamily(
    androidx.compose.ui.text.font.Font(com.riziuzi.bamboo.R.font.cormorant_italic_500, FontWeight.Medium, androidx.compose.ui.text.font.FontStyle.Italic),
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CheckInSky(
    stage: Stage,
    ear: Ear,
    question: String?,
    words: String,
    level: Float,
    doneAt: Long,
    typed: String,
    onTyped: (String) -> Unit,
    note: String?,
    onKeyboard: () -> Unit,
    onSpeak: () -> Unit,
    onNext: () -> Unit,
    onCross: () -> Unit,
) {
    val sky = remember { com.riziuzi.bamboo.ui.checkin.StarrySky(1) }
    val ss = remember { com.riziuzi.bamboo.ui.checkin.SkyState() }
    var frame by remember { mutableLongStateOf(0L) }
    val lvNow by androidx.compose.runtime.rememberUpdatedState(level)
    val earNow by androidx.compose.runtime.rememberUpdatedState(ear)
    val stageNow by androidx.compose.runtime.rememberUpdatedState(stage)
    val doneNow by androidx.compose.runtime.rememberUpdatedState(doneAt)
    // Rising out of black (the pop-up often opens over a dark lock screen).
    val rise = remember { Animatable(if (Motion.calm) 1f else 0f) }
    LaunchedEffect(Unit) { rise.animateTo(1f, tween(1400, easing = LinearOutSlowInEasing)) }
    LaunchedEffect(Unit) {
        if (Motion.calm) return@LaunchedEffect
        var last = -1L
        var lastRing = -10f
        val rnd = java.util.Random()
        while (true) {
            androidx.compose.runtime.withFrameNanos { n ->
                val dt = if (last < 0) 0f else ((n - last) / 1e9f).coerceIn(0f, 0.05f)
                last = n
                val raw = lvNow.coerceIn(0f, 1f)
                ss.lv += (raw - ss.lv) * (1f - kotlin.math.exp(-dt * 7f))
                // Loud speech sends faint gold rings out of the swirl.
                if (raw > 0.62f && ss.t - lastRing > 0.38f) {
                    ss.rings += com.riziuzi.bamboo.ui.checkin.SkyRing(ss.t, raw, rnd.nextFloat() * 6.283f, rnd.nextInt(1_000_000).toLong())
                    lastRing = ss.t
                }
                if (stageNow == Stage.RESULT && doneNow > 0L) {
                    val since = (System.currentTimeMillis() - doneNow) / 1000f
                    ss.done = com.riziuzi.bamboo.ui.checkin.StarrySky.easeOutK(since / 1.2f)
                    // An honest no gets no star.
                    if (earNow == Ear.NO) { ss.step(dt); frame = n; return@withFrameNanos }
                    val b = ss.born ?: com.riziuzi.bamboo.ui.checkin.BornStar(
                        com.riziuzi.bamboo.ui.checkin.StarrySky.BORN_X, com.riziuzi.bamboo.ui.checkin.StarrySky.BORN_Y, 0f,
                    ).also { ss.born = it }
                    b.k = 1.15f * com.riziuzi.bamboo.ui.checkin.StarrySky.easeOutK(since / 0.9f)
                }
                ss.step(dt)
                frame = n
            }
        }
    }
    val doneMs = if (stage == Stage.RESULT && doneAt > 0L) (System.currentTimeMillis() - doneAt).also { frame } else 0L
    val fadeOut = ((doneMs - DONE_MS).toFloat() / FADE_MS).coerceIn(0f, 1f)
    val lift = if (stage == Stage.RESULT) com.riziuzi.bamboo.ui.checkin.StarrySky.easeOutK(doneMs / 1200f) * 6f else 0f
    val chromeA = when (stage) {
        Stage.RESULT -> 1f - com.riziuzi.bamboo.ui.checkin.StarrySky.easeOutK(doneMs / 1200f)
        Stage.CHECKING -> 0f
        else -> 1f
    }

    androidx.compose.foundation.layout.BoxWithConstraints(
        Modifier.fillMaxSize().background(Color.Black).imePadding().testTag("checkin"),
    ) {
        val u = maxWidth.value / 300f
        val density = androidx.compose.ui.platform.LocalDensity.current
        fun usp(v: Float) = with(density) { (v * u).dp.toSp() }
        val shade = androidx.compose.ui.graphics.Shadow(Color.Black.copy(alpha = 0.9f), Offset.Zero, 14f * u * density.density)
        if (stage != Stage.CHECKING) {
            Canvas(Modifier.fillMaxSize().graphicsLayer { alpha = rise.value * (if (stage == Stage.TYPING) 0.55f else 1f) }) {
                frame
                sky.draw(this, ss)
            }
        }
        // "I worked on …" and the words, each rising softly into place. While the keyboard is up they move above it.
        val wordsTop = ((394 - 14.5f - lift) * u).dp.let { if (stage == Stage.TYPING) minOf(it, (maxHeight - (200 * u).dp).coerceAtLeast(40.dp)) else it }
        Column(
            Modifier.fillMaxWidth().padding(top = wordsTop).graphicsLayer { alpha = rise.value },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (question != null) {
                Text(
                    question, fontFamily = Cormorant, fontSize = usp(25f), lineHeight = usp(30f), color = Color(0xFFF4EDDB), textAlign = TextAlign.Center,
                    style = androidx.compose.ui.text.TextStyle(shadow = shade), modifier = Modifier.width((250 * u).dp).testTag("checkin-question"),
                )
            } else if (stage != Stage.CHECKING && ear != Ear.NO && stage != Stage.STOPPED && stage != Stage.COUNTED) {
                Text(
                    if (words.isNotBlank()) "I worked on" else "I worked on …",
                    fontSize = usp(14.5f), fontWeight = FontWeight.Light, color = Color(0xFFB0C0DE).copy(alpha = 0.85f),
                    style = androidx.compose.ui.text.TextStyle(shadow = shade), modifier = Modifier.testTag("checkin-prompt"),
                )
            }
            Spacer(Modifier.height((10 * u).dp))
            if (stage == Stage.TYPING) {
                val focus = remember { FocusRequester() }
                androidx.compose.foundation.text.BasicTextField(
                    value = typed, onValueChange = onTyped,
                    textStyle = androidx.compose.ui.text.TextStyle(fontFamily = Cormorant, fontSize = usp(25f), color = Color(0xFFF4EDDB), textAlign = TextAlign.Center, lineHeight = usp(30f)),
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(Color(0xFFF4EDDB)),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Done),
                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { onNext() }),
                    modifier = Modifier.width((238 * u).dp).focusRequester(focus).testTag("checkin-type"),
                )
                LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
            } else {
                val list = words.split(' ').filter { it.isNotBlank() }
                FlowRow(
                    Modifier.width((250 * u).dp).testTag(if (stage == Stage.RESULT) "checkin-text" else "checkin-live"),
                    horizontalArrangement = Arrangement.spacedBy((6 * u).dp, Alignment.CenterHorizontally),
                ) {
                    list.forEachIndexed { i, w ->
                        key(i) {
                            val k = remember { Animatable(if (Motion.calm) 1f else 0f) }
                            LaunchedEffect(Unit) { k.animateTo(1f, tween(550, easing = LinearOutSlowInEasing)) }
                            Text(
                                w, fontFamily = Cormorant, fontSize = usp(25f), lineHeight = usp(30f), color = Color(0xFFF4EDDB),
                                style = androidx.compose.ui.text.TextStyle(shadow = shade),
                                modifier = Modifier.graphicsLayer { alpha = k.value; translationY = (1f - k.value) * 6f * u * density.density },
                            )
                        }
                    }
                }
            }
            note?.let {
                Spacer(Modifier.height((14 * u).dp))
                Text(it, fontFamily = Cormorant, fontSize = usp(16f), color = Bamboo.Moon.copy(alpha = 0.85f), textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 32.dp).testTag("checkin-note"))
            }
        }
        // Pan sits on the dark hill and listens with you (behind the keyboard while you type).
        if (stage != Stage.CHECKING && stage != Stage.TYPING) {
            Canvas(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height((92 * u).dp).graphicsLayer { alpha = rise.value }) {
                val p = androidx.compose.ui.graphics.Path().apply {
                    moveTo(0f, size.height); lineTo(0f, size.height * 0.62f)
                    cubicTo(size.width * 0.28f, size.height * 0.08f, size.width * 0.72f, size.height * 0.08f, size.width, size.height * 0.62f); lineTo(size.width, size.height); close()
                }
                drawPath(p, androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xFF0C1D33), Color(0xFF050B16))))
            }
            Friend(ear.pal, Modifier.align(Alignment.BottomCenter).padding(bottom = (62 * u).dp).size((104 * u).dp).graphicsLayer { alpha = rise.value; translationY = (1f - rise.value) * 60f * density.density }.testTag("checkin-friend"))
        }
        // Only a keyboard (or the mic, while typing) at the left, the voice as three gold dots, and a cross.
        Row(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(bottom = ((40 - 24) * u).dp, start = (34 * u).dp, end = (34 * u).dp)
                .graphicsLayer { alpha = chromeA * rise.value },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val left = when (stage) { Stage.LISTENING -> onKeyboard; Stage.TYPING -> onSpeak; else -> null }
            Box(Modifier.size(48.dp).clip(CircleShape).then(if (left != null) Modifier.clickable(onClick = left) else Modifier).testTag(if (stage == Stage.TYPING) "checkin-speak" else "checkin-type-instead"), contentAlignment = Alignment.Center) {
                if (stage == Stage.TYPING) Icon(Icons.Rounded.Mic, contentDescription = "Speak", tint = Color(0xFFCDD6EA).copy(alpha = 0.6f), modifier = Modifier.size(22.dp))
                else if (left != null) KeyboardGlyph()
            }
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                if (stage == Stage.TYPING) {
                    Box(Modifier.size(48.dp).clip(CircleShape).clickable(enabled = typed.isNotBlank(), onClick = onNext).testTag("checkin-next"), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Check, contentDescription = "Done", tint = Color(0xFFE6D39A).copy(alpha = if (typed.isNotBlank()) 0.9f else 0.3f), modifier = Modifier.size(24.dp))
                    }
                } else VoiceDots(if (stage == Stage.LISTENING) level else 0f)
            }
            Box(Modifier.size(48.dp).clip(CircleShape).clickable(onClick = onCross).testTag("checkin-done"), contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(14.dp)) {
                    val c = Color(0xFFCDD6EA).copy(alpha = 0.6f)
                    drawLine(c, Offset.Zero, Offset(size.width, size.height), 1.5.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
                    drawLine(c, Offset(size.width, 0f), Offset(0f, size.height), 1.5.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
                }
            }
        }
        // Back to the lock screen: the sky fades to black.
        if (fadeOut > 0f) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = fadeOut)))
    }
}

@Preview(widthDp = 390, heightDp = 860)
@Composable
private fun CheckInSkyPreview() {
    BambooTheme { CheckInSky(Stage.LISTENING, Ear.ASKING, "Did you do your Polity?", "", 0f, 0L, "", {}, null, {}, {}, {}, {}) }
}

/** Three gold dots that swell with the voice. */
@Composable
private fun VoiceDots(level: Float) {
    val lv by androidx.compose.animation.core.animateFloatAsState(level.coerceIn(0f, 1f), tween(120), label = "lv")
    Canvas(Modifier.size(40.dp, 20.dp).testTag("checkin-voice")) {
        val c = Color(0xFFE6D39A).copy(alpha = 0.55f)
        for (i in -1..1) {
            val r = (1.9f + 2.1f * lv * (1f - kotlin.math.abs(i) * 0.3f)).dp.toPx()
            drawCircle(c, r, Offset(center.x + i * 9.dp.toPx(), center.y))
        }
    }
}

/** A thin outlined keyboard. */
@Composable
private fun KeyboardGlyph() {
    Canvas(Modifier.size(28.dp, 18.dp)) {
        val c = Color(0xFFCDD6EA).copy(alpha = 0.6f)
        val w = 1.4.dp.toPx()
        drawRoundRect(c, Offset(w, w), androidx.compose.ui.geometry.Size(size.width - 2 * w, size.height - 2 * w), androidx.compose.ui.geometry.CornerRadius(3.dp.toPx()), style = androidx.compose.ui.graphics.drawscope.Stroke(w))
        for (r in 0 until 2) for (i in 0 until 4) {
            val x = size.width * (0.2f + i * 0.2f)
            val y = size.height * (0.38f + r * 0.28f)
            drawLine(c, Offset(x, y), Offset(x + 0.8.dp.toPx(), y), w, cap = androidx.compose.ui.graphics.StrokeCap.Round)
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
