package com.riziuzi.utho.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.riziuzi.utho.alarm.AlarmScheduler
import com.riziuzi.utho.alarm.AlarmService
import com.riziuzi.utho.alarm.CheckIns
import com.riziuzi.utho.alarm.Beeper
import com.riziuzi.utho.voice.AudioGuard
import com.riziuzi.utho.voice.Earcons
import android.os.Handler
import android.os.Looper
import com.riziuzi.utho.alarm.Notifications
import com.riziuzi.utho.core.CheckIn
import com.riziuzi.utho.core.CheckInKind
import com.riziuzi.utho.core.Hinglish
import com.riziuzi.utho.core.JournalWriter
import com.riziuzi.utho.core.Moods
import com.riziuzi.utho.core.StudySession
import com.riziuzi.utho.data.Prefs
import com.riziuzi.utho.data.Store
import com.riziuzi.utho.data.Summaries
import com.riziuzi.utho.voice.VoiceInput
import com.riziuzi.utho.voice.VoiceRecognizer
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.delay
import java.time.Instant

/**
 * Voice (or typed) study notes. Ways in:
 *  - TIMED: when a study interval ends the pop-up opens by itself (also over the lock screen) and listens for the
 *    time set in Settings. Something said: it's saved (subject and mood if found) and the study timer goes on.
 *    Nothing said: the study timer stops at your last answer and this interval leaves no entry (see [CheckIns]).
 *  - TEST: the same pop-up from Settings, to check it appears; saves nothing.
 *  - NOTE: Speak / Type from the home screen or journal. The mic stays on until Done.
 *  - ANSWER: an older missed check-in from the journal; the answer fills it in.
 * The text is written in Hinglish; subject and mood are picked automatically and can be fixed with a tap.
 */
class CheckInActivity : ComponentActivity() {
    private var shownMode: Mode? = null
    private var shownTime = -1L

    /**
     * The pop-up is single-top, so a new request (Speak, a missed-check-in notification) arrives here while one is
     * open. It replaces the open one, except that a timed pop-up never interrupts a note you're in the middle of:
     * that check-in stays missed and its notification lets you answer it after.
     */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        val newMode = Mode.entries.firstOrNull { it.name == intent.getStringExtra(EXTRA_MODE) } ?: Mode.TIMED
        val time = intent.getLongExtra(EXTRA_TIME, -1L)
        // The same pop-up asked for twice (full-screen notification and direct start): keep the open one.
        if (newMode == shownMode && time == shownTime) return
        // Never interrupt a note you're in the middle of; that check-in's own deadline decides it.
        if (newMode == Mode.TIMED && shownMode != null && shownMode != Mode.TIMED) return
        setIntent(intent)
        recreate()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        Notifications.cancel(this, Notifications.ID_CHECKIN)
        val store = Store.get(this)
        val session = store.activeSession()
        val now = System.currentTimeMillis()
        var mode = Mode.entries.firstOrNull { it.name == intent.getStringExtra(EXTRA_MODE) } ?: Mode.TIMED
        val timeExtra = intent.getLongExtra(EXTRA_TIME, -1L)
        var target = timeExtra.takeIf { it > 0 }?.let { store.findCheckIn(it) }
        if (target != null && target.kind != CheckInKind.MISSED) target = null // already answered
        if (mode == Mode.TIMED) {
            // Already answered, or study already stopped for it, or no study running: nothing to ask.
            if (session == null || (timeExtra > 0 && target == null)) {
                finish()
                return
            }
            if (target == null) target = CheckIn(now, "", null, CheckInKind.MISSED).also { store.addCheckIn(session.id, it) }
            // The pop-up is up, so it decides; the backup deadline is only for when it never shows.
            AlarmScheduler.cancelDeadline(this)
        }
        if (mode == Mode.ANSWER && target == null) mode = Mode.NOTE
        // Answering the check-in that stopped study (from its notification): too late now means a plain note.
        val waiting = if (mode == Mode.REVIVE) CheckIns.waiting(this) else null
        if (mode == Mode.REVIVE && waiting == null) mode = Mode.NOTE
        // Answering it here: its notification steps aside (and comes back if this closes without an answer).
        if (mode == Mode.REVIVE) Notifications.cancel(this, Notifications.ID_MISSED)
        AudioGuard.recover(this)
        com.riziuzi.utho.data.MeaningModel.preload(this)
        shownMode = mode
        shownTime = timeExtra
        val typeFirst = intent.getBooleanExtra(EXTRA_TYPE, false)
        val prefs = Prefs(this)
        setContent {
            UthoTheme(prefs.theme, prefs.lang, prefs.accent) {
                CheckInScreen(mode, session, target, waiting, typeFirst, prefs.checkInSec, prefs.listenSeconds) { finish() }
            }
        }
    }

    enum class Mode { TIMED, TEST, NOTE, ANSWER, REVIVE }

    companion object {
        const val EXTRA_MODE = "mode"
        const val EXTRA_TIME = "time"
        const val EXTRA_TYPE = "type"

        /** Tests only (debug builds): text to treat as heard, since an emulator can't hear. */
        const val EXTRA_FAKE_HEARD = "fakeHeard"

        /** Speak (or type) a note now: home screen, journal, study screen. */
        fun noteIntent(ctx: Context, type: Boolean = false): Intent =
            Intent(ctx, CheckInActivity::class.java).putExtra(EXTRA_MODE, Mode.NOTE.name).putExtra(EXTRA_TYPE, type)

        /** The timed pop-up for the check-in saved at [timeMs]. */
        fun timedIntent(ctx: Context, timeMs: Long): Intent =
            Intent(ctx, CheckInActivity::class.java).putExtra(EXTRA_MODE, Mode.TIMED.name).putExtra(EXTRA_TIME, timeMs)

        /** Settings › test the pop-up: listens like a real check-in but saves nothing. */
        fun testIntent(ctx: Context): Intent = Intent(ctx, CheckInActivity::class.java).putExtra(EXTRA_MODE, Mode.TEST.name)

        /** Answer the check-in that stopped study (its notification's Speak), which continues the session. */
        fun reviveIntent(ctx: Context, type: Boolean = false): Intent =
            Intent(ctx, CheckInActivity::class.java).putExtra(EXTRA_MODE, Mode.REVIVE.name).putExtra(EXTRA_TYPE, type)

        /** Answer the missed check-in saved at [timeMs]. */
        fun answerIntent(ctx: Context, timeMs: Long, type: Boolean = false): Intent =
            Intent(ctx, CheckInActivity::class.java).putExtra(EXTRA_MODE, Mode.ANSWER.name).putExtra(EXTRA_TIME, timeMs).putExtra(EXTRA_TYPE, type)
    }
}

private enum class Stage { LISTENING, TYPING, RESULT, STOPPED }

/** A note you start yourself listens until you tap Done (with a 30-minute safety stop). */
private const val NOTE_MAX_MS = 30 * 60_000L


@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CheckInScreen(
    mode: CheckInActivity.Mode,
    session: StudySession?,
    target: CheckIn?,
    /** REVIVE: the check-in that stopped study. */
    waiting: CheckIns.Waiting?,
    typeFirst: Boolean,
    /** Seconds between timed check-ins. */
    interval: Int,
    listenSeconds: Int,
    onDone: () -> Unit,
) {
    val ctx = LocalContext.current
    val lang = LocalLang.current
    val prefs = remember { Prefs(ctx) }
    val store = remember { Store.get(ctx) }
    val timed = mode == CheckInActivity.Mode.TIMED
    val test = mode == CheckInActivity.Mode.TEST
    // Answering the check-in that stopped study (from the notification, or Speak / Type on "Study stopped").
    var reviving by remember { mutableStateOf(mode == CheckInActivity.Mode.REVIVE) }
    var reviveTarget by remember { mutableStateOf(waiting) }
    // Timed and test pop-ups listen by themselves for the set time and close by themselves (not when answering later).
    fun isAuto() = (timed || test) && !reviving
    val auto = isAuto()
    val fakeHeard = remember {
        val debuggable = (ctx.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
        (ctx as? android.app.Activity)?.intent?.getStringExtra(CheckInActivity.EXTRA_FAKE_HEARD)?.takeIf { debuggable }
    }
    var resolved by remember { mutableStateOf(false) }
    var stoppedAt by remember { mutableLongStateOf(0L) }
    val subjects = remember { prefs.subjects.ifEmpty { listOfNotNull(session?.subject) } }
    val startedAt = remember { target?.timeMs ?: waiting?.timeMs ?: System.currentTimeMillis() }

    var stage by remember { mutableStateOf(if (typeFirst) Stage.TYPING else Stage.LISTENING) }
    var round by remember { mutableIntStateOf(0) }
    var ready by remember { mutableStateOf(false) }
    var secondsLeft by remember { mutableIntStateOf(listenSeconds) }
    var elapsedSec by remember { mutableIntStateOf(0) }
    val raw = remember { mutableStateListOf<String>() }
    var partial by remember { mutableStateOf("") }
    var level by remember { mutableFloatStateOf(0f) }
    var lastSpeech by remember { mutableLongStateOf(0L) }
    var problem by remember { mutableStateOf<String?>(null) }
    var typed by remember { mutableStateOf("") }
    var typeHint by remember { mutableStateOf<String?>(null) }
    var stopping by remember { mutableStateOf(false) }

    var text by remember { mutableStateOf("") }
    var guessedTopic by remember { mutableStateOf<String?>(null) }
    var topic by remember { mutableStateOf<String?>(null) }
    var mood by remember { mutableStateOf<Int?>(null) }
    var closeIn by remember { mutableIntStateOf(5) }
    var closeAt by remember { mutableLongStateOf(0L) }
    var saved by remember { mutableStateOf(false) }
    var touched by remember { mutableStateOf(false) }
    // Said besides the note: "break 10 minute", "aaj ke liye bas", "subject badlo History", "wapas aa gaya".
    var command by remember { mutableStateOf<com.riziuzi.utho.core.VoiceCommands.Command?>(null) }

    val micOk = remember { ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED }
    // One soft sound when the mic really opens, one when it closes. Utho opens the mic itself, so the
    // phone's speech service has no sound to play (and media stays muted around it anyway: VoiceInput).
    val sound = remember { prefs.checkInSound }
    var micOpen by remember { mutableStateOf(false) }

    fun closeMic() {
        if (micOpen) {
            micOpen = false
            Earcons.play(ctx, sound, open = false)
        }
    }

    fun save() {
        if (saved) return
        saved = true
        resolved = true
        if (test) {
            onDone()
            return
        }
        val chosen = topic
        val corrected = chosen != guessedTopic
        val c = CheckIn(startedAt, text, chosen, CheckInKind.SPOKEN, corrected = corrected, mood = mood)
        when {
            // Study goes on from where it stopped, and this interval counts.
            reviving -> CheckIns.revive(ctx, c)
            target != null -> {
                store.updateCheckIn(target.timeMs) { c }
                // An answer to the check-in waiting now (pop-up or journal) keeps study going.
                if (timed || session?.checkIns?.any { it.timeMs == target.timeMs } == true) CheckIns.answered(ctx)
            }
            session != null && timed -> store.addCheckIn(session.id, c)
            session != null -> store.addCheckIn(session.id, c.copy(timeMs = System.currentTimeMillis()))
            else -> store.addFreeNote(c)
        }
        mood?.let { store.setDayMood(Instant.ofEpochMilli(startedAt).atZone(Summaries.zone).toLocalDate(), it) }
        applyCommand(ctx, command)
        // The word list grows from notes you confirmed: a fix counts double, a plain Save once.
        // A timed pop-up that saved itself without a tap teaches nothing (it may have guessed wrong).
        if (chosen != null && text.isNotBlank() && command == null) {
            if (corrected) store.learn(chosen, text, strong = true) else if (!isAuto() || touched) store.learn(chosen, text, strong = false)
        }
        onDone()
    }

    /** Hinglish text, subject and mood from what was said or typed. */
    fun analyse(original: String, written: String) {
        text = written
        val found = Summaries.classifier(ctx).classify("$original $written").best
        command = if (test) null else com.riziuzi.utho.core.VoiceCommands.parse("$original $written", subjects)
        // "Subject badlo History": the time so far was the subject before; History starts now.
        val before = if (command is com.riziuzi.utho.core.VoiceCommands.Switch) session?.let { com.riziuzi.utho.core.Review.lastTopic(it) } else null
        guessedTopic = before ?: found
        topic = before ?: found
        mood = Moods.detect(written) ?: Moods.detect(original)
        closeIn = 3
        closeAt = System.currentTimeMillis() + 3000
        stage = Stage.RESULT
    }

    /** Nothing was said: the study timer stops at your last answer and this interval leaves no entry. */
    fun noAnswer() {
        if (stage == Stage.STOPPED || reviving) return
        resolved = true
        stage = Stage.STOPPED
        if (timed && target != null) stoppedAt = CheckIns.noAnswer(ctx, target.timeMs) ?: 0L
    }

    fun afterListening() {
        closeMic()
        val heard = (raw + listOf(partial)).filter { it.isNotBlank() }
        when {
            heard.isNotEmpty() -> analyse(heard.joinToString(" "), Hinglish.note(heard))
            isAuto() -> noAnswer()
            else -> {
                typeHint = problem ?: lang.t2("Didn't catch anything. Type it, or tap Speak to try again.", "Kuch sunai nahi diya. Type karein, ya Bolein dabakar phir try karein.")
                stage = Stage.TYPING
            }
        }
    }

    val recognizer = remember {
        VoiceInput(ctx, prefs.voiceLang, object : VoiceRecognizer.Listener {
            override fun onListening() {
                setReady()
                if (!micOpen) {
                    micOpen = true
                    Earcons.play(ctx, sound, open = true)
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
            override fun onLevel(level: Float) = setLevel(level)
            override fun onProblem(problem: VoiceRecognizer.Problem, code: Int) {
                setProblem(problemText(problem, lang))
                // No voice right now: typing is the way to answer (a timed pop-up still waits for it).
                if (problem == VoiceRecognizer.Problem.SILENT_MISSING || problem == VoiceRecognizer.Problem.NO_MIC) toTyping()
            }
            override fun onFinished() {
                // After a problem the message stays up; the timer (timed) or Done (note) moves on.
                if (stage == Stage.LISTENING && (problem == null || stopping)) afterListening()
            }

            private fun setReady() {
                ready = true
            }
            private fun toTyping() {
                if (stage != Stage.LISTENING) return
                closeMic()
                val heard = (raw + listOf(partial)).filter { it.isNotBlank() }
                typed = if (heard.isEmpty()) "" else Hinglish.note(heard)
                typeHint = problem
                stage = Stage.TYPING
            }
            private fun setLevel(v: Float) {
                level = v
            }
            private fun setProblem(v: String) {
                problem = v
            }
        })
    }

    fun stopListening() {
        stopping = true
        // Keep what's already on screen and cut the mic now (no extra "stop" beep, no wait).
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

    DisposableEffect(Unit) {
        onDispose {
            val changing = (ctx as? android.app.Activity)?.isChangingConfigurations == true
            // A timed pop-up closed (back, swipe away) before it was answered counts as no answer.
            if (timed && !resolved && !reviving && !changing && target != null) CheckIns.noAnswer(ctx, target.timeMs)
            // Closed without answering the check-in that stopped study: its notification stays to answer later.
            if (reviving && !resolved && !changing) CheckIns.showWaiting(ctx)
            recognizer.destroy()
            if (micOpen) closeMic()
        }
    }

    // A note you started yourself stops listening when you leave the screen (Home, another app), keeping what was said.
    val owner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e ->
            val changing = (ctx as? android.app.Activity)?.isChangingConfigurations == true
            if (e == Lifecycle.Event.ON_STOP && !changing && !isAuto() && stage == Stage.LISTENING) stopListening()
        }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }

    // One listening round: wait for the mic to open, then 15 s (timed) or until Done (note, max 3 min).
    LaunchedEffect(round, stage == Stage.LISTENING) {
        if (stage != Stage.LISTENING) return@LaunchedEffect
        val autoNow = isAuto()
        if (micOk) {
            // One session for the whole note.
            recognizer.sessionMs = if (autoNow) (listenSeconds + 10) * 1000L else NOTE_MAX_MS
            recognizer.start()
        } else {
            problem = lang.t2("Microphone permission is off. Open Utho once and allow the microphone.", "Mic ki permission band hai. Utho kholkar mic allow karein.")
            typeHint = problem
            stage = Stage.TYPING
            return@LaunchedEffect
        }
        val readyBy = System.currentTimeMillis() + 5000
        while (!ready && problem == null && System.currentTimeMillis() < readyBy) delay(100)
        if (fakeHeard != null) {
            raw += fakeHeard
            lastSpeech = System.currentTimeMillis() - 3000
        }
        val from = System.currentTimeMillis()
        while (stage == Stage.LISTENING) {
            delay(200)
            val elapsed = System.currentTimeMillis() - from
            elapsedSec = (elapsed / 1000).toInt()
            if (autoNow) {
                secondsLeft = (listenSeconds - elapsedSec).coerceAtLeast(0)
                val paused = raw.isNotEmpty() && partial.isBlank() && System.currentTimeMillis() - lastSpeech > 2500
                if (secondsLeft == 0 || paused) break
            } else if (elapsed > NOTE_MAX_MS) {
                break
            }
        }
        if (stage == Stage.LISTENING) stopListening()
    }

    // Timed result: save and close by itself (counts wall time). Notes wait for Save.
    LaunchedEffect(stage) {
        when (stage) {
            Stage.RESULT -> if (isAuto()) {
                while (!saved) {
                    val left = closeAt - System.currentTimeMillis()
                    if (left <= 0) break
                    closeIn = ((left + 999) / 1000).toInt()
                    delay(200)
                }
                save()
            }
            Stage.STOPPED -> {
                val until = System.currentTimeMillis() + 15_000
                while (System.currentTimeMillis() < until) delay(200)
                onDone()
            }
            else -> {}
        }
    }

    val question = when {
        reviving && reviveTarget != null && interval > 0 -> {
            val t = reviveTarget!!.timeMs
            val a = JournalWriter.clock(t - interval * 1000L, Summaries.zone, lang)
            val b = JournalWriter.clock(t, Summaries.zone, lang)
            tr("What did you study from $a to $b?", "$a se $b tak kya padha?")
        }
        mode == CheckInActivity.Mode.ANSWER && target != null && interval > 0 -> {
            val a = JournalWriter.clock(target.timeMs - interval * 1000L, Summaries.zone, lang)
            val b = JournalWriter.clock(target.timeMs, Summaries.zone, lang)
            tr("What did you study from $a to $b?", "$a se $b tak kya padha?")
        }
        auto && interval > 0 -> {
            val span = JournalWriter.span(interval, lang)
            tr("What did you study in the last $span? How's your mood?", "Pichhle $span mein kya padha? Mood kaisa hai?")
        }
        else -> tr("What did you study? How's your mood?", "Kya padha? Mood kaisa hai?")
    }

    // The board's check-in: a ring with the mic, what you said, and the two buttons at the bottom.
    val c = LocalUtho.current
    var fixing by remember { mutableStateOf<String?>(null) }
    val subjectNow = remember { session?.let { com.riziuzi.utho.core.Review.lastTopic(it) } }
    Box(
        Modifier.fillMaxSize().background(c.bg).statusBarsPadding().navigationBarsPadding().imePadding(),
    ) { Column(
        Modifier.fillMaxSize().widthIn(max = 520.dp).align(Alignment.TopCenter).padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
        Spacer(Modifier.height(20.dp))
        when (stage) {
            Stage.LISTENING, Stage.TYPING -> {
                Row(
                    Modifier.height(36.dp).clip(RoundedCornerShape(18.dp)).background(c.surf).border(1.dp, c.line, RoundedCornerShape(18.dp)).padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(if (timed || test) UIcons.bell else UIcons.mic, contentDescription = null, tint = c.atext, modifier = Modifier.size(20.dp))
                    Text(
                        when {
                            test -> tr("Test check-in · nothing is saved", "Test check-in · kuch save nahi hoga")
                            reviving -> tr("Answer to keep studying", "Jawaab dein, padhai chalti rahegi")
                            mode == CheckInActivity.Mode.ANSWER -> tr("Missed check-in", "Missed check-in")
                            timed -> tr("Check-in", "Check-in")
                            else -> tr("Study note", "Study note")
                        },
                        fontSize = 14.sp, color = c.body,
                    )
                }
                Text(question, fontSize = 28.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold, color = c.ink, textAlign = TextAlign.Center)
                val sub = when {
                    timed && interval > 0 && subjectNow != null -> JournalWriter.clock(startedAt, Summaries.zone, lang) + " · " +
                        tr("after ${JournalWriter.span(interval, lang)} of $subjectNow", "$subjectNow ke ${JournalWriter.span(interval, lang)} baad")
                    else -> tr("e.g. “Polity, fundamental rights. Feeling good.”", "jaise: “Polity ke fundamental rights padhe, mood accha hai”")
                }
                Text(sub, fontSize = 14.sp, color = c.muted, textAlign = TextAlign.Center)
            }
            else -> {}
        }
        when (stage) {
            Stage.LISTENING -> {
                Spacer(Modifier.height(4.dp))
                val label = when {
                    !ready && problem == null -> "…"
                    auto -> tr("$secondsLeft s left", "$secondsLeft second baaki")
                    else -> "%d:%02d".format(elapsedSec / 60, elapsedSec % 60)
                }
                Ring(if (auto) secondsLeft / listenSeconds.toFloat() else 1f, if (ready) level else 0f, label)
                val live = (raw + listOf(partial)).filter { it.isNotBlank() }.joinToString(" ") { Hinglish.convert(it) }
                Text(
                    if (live.isNotBlank()) "“$live”" else when {
                        problem != null -> tr("The mic didn't start", "Mic shuru nahi hua")
                        ready -> tr("Listening… speak now", "Sun rahe hain… ab bolein")
                        else -> tr("Getting the mic ready…", "Mic ready ho raha hai…")
                    },
                    fontSize = 19.sp, lineHeight = 28.sp, color = if (live.isNotBlank()) c.ink else c.muted,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp).testTag("checkInLive"),
                )
                problem?.let { Text(it, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center) }
                if (timed && !test) {
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.surf).border(1.dp, c.line, RoundedCornerShape(16.dp)).padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(tr("You can also say", "Yeh bhi bol sakte hain"), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = c.ink)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            val other = subjects.firstOrNull { it != subjectNow } ?: "History"
                            listOf("“break 10 minute”", "“aaj ke liye bas”", "“subject badlo $other”").forEach { s ->
                                Box(Modifier.height(34.dp).clip(RoundedCornerShape(17.dp)).background(c.acont).padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                                    Text(s, fontSize = 14.sp, color = c.adeep)
                                }
                            }
                        }
                    }
                }
                if (auto && !test) {
                    Muted(tr("Say nothing and study stops here.", "Kuch nahi bolenge to padhai yahin ruk jaayegi."), textAlign = TextAlign.Center)
                }
            }

            Stage.TYPING -> {
                typeHint?.let { Muted(it, textAlign = TextAlign.Center) }
                val focus = remember { FocusRequester() }
                OutlinedTextField(
                    value = typed, onValueChange = { typed = it }, minLines = 3,
                    shape = RoundedCornerShape(16.dp),
                    placeholder = {
                        Text(
                            tr("e.g. Polity, fundamental rights. Feeling good.", "jaise: Polity ke fundamental rights padhe, mood accha hai"),
                            color = c.muted,
                        )
                    },
                    modifier = Modifier.fillMaxWidth().focusRequester(focus).testTag("checkInType"),
                )
                LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
                if (timed && !reviving) {
                    Muted(tr("Cancel and study stops here.", "Cancel karne par padhai yahin ruk jaayegi."), textAlign = TextAlign.Center)
                    SmallTextButton(tr("Cancel", "Cancel")) { noAnswer() }
                } else {
                    SmallTextButton(tr("Cancel", "Cancel")) { onDone() }
                }
                // A timed pop-up left open with nothing typed doesn't keep the screen on forever.
                if (timed && !reviving) {
                    LaunchedEffect(typed) {
                        delay(90_000)
                        if (stage == Stage.TYPING) {
                            if (typed.isNotBlank()) analyse(typed, Hinglish.note(listOf(typed))) else noAnswer()
                        }
                    }
                }
            }

            Stage.RESULT -> {
                Spacer(Modifier.height(28.dp))
                Box(Modifier.size(64.dp).clip(CircleShape).background(c.okcont), contentAlignment = Alignment.Center) {
                    Icon(UIcons.check, contentDescription = null, tint = c.oktext, modifier = Modifier.size(32.dp))
                }
                Text(
                    if (test) tr("Heard you", "Sun liya") else topic?.let { tr("$it, saved", "$it, save hua") } ?: tr("Saved", "Save hua"),
                    fontSize = 30.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold, color = c.ink, textAlign = TextAlign.Center,
                )
                Text("“$text”", fontSize = 17.sp, lineHeight = 26.sp, color = c.body, textAlign = TextAlign.Center, modifier = Modifier.testTag("checkInText"))
                command?.let { cmd ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.acont).padding(horizontal = 16.dp, vertical = 14.dp).testTag("checkInCommand"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            when (cmd) {
                                is com.riziuzi.utho.core.VoiceCommands.Break -> UIcons.pause
                                com.riziuzi.utho.core.VoiceCommands.StopForToday -> UIcons.stop
                                else -> UIcons.play
                            },
                            contentDescription = null, tint = c.atext, modifier = Modifier.size(20.dp),
                        )
                        Text(
                            when (cmd) {
                                is com.riziuzi.utho.core.VoiceCommands.Break -> tr("Break for ${cmd.minutes} min after this. Utho will remind you.", "Iske baad ${cmd.minutes} minute ka break. Utho yaad dilayega.")
                                com.riziuzi.utho.core.VoiceCommands.StopForToday -> tr("Stopping for today after this.", "Iske baad aaj ke liye band.")
                                is com.riziuzi.utho.core.VoiceCommands.Switch -> tr("Switching to ${cmd.subject} from now.", "Ab se ${cmd.subject}.")
                                com.riziuzi.utho.core.VoiceCommands.Back -> tr("Welcome back. The timer goes on.", "Wapas aaye. Timer chalu.")
                            },
                            fontSize = 15.sp, fontWeight = FontWeight.Medium, color = c.adeep,
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ResultTile(tr("Subject", "Subject"), topic ?: tr("not selected", "select nahi hua"), null, c.ink, fixing == "subject", Modifier.weight(1f), "checkInSubject") {
                        fixing = if (fixing == "subject") null else "subject"
                        touched = true
                        closeAt = System.currentTimeMillis() + 6000
                    }
                    ResultTile(tr("Mood", "Mood"), mood?.let { Moods.label(it, lang) } ?: tr("not said", "nahi bataya"), mood?.let { moodIcon(it) }, if (mood != null) c.sectext else c.muted, fixing == "mood", Modifier.weight(1f), "checkInMood") {
                        fixing = if (fixing == "mood") null else "mood"
                        touched = true
                        closeAt = System.currentTimeMillis() + 6000
                    }
                }
                Text(tr("Wrong? Tap one to change it.", "Galat hai? Badalne ke liye tap karein."), fontSize = 14.sp, color = c.muted, textAlign = TextAlign.Center)
                if (fixing == "subject") {
                    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        subjects.forEach { s ->
                            UChip(s, s == topic, {
                                topic = if (topic == s) null else s
                                touched = true
                                closeAt = System.currentTimeMillis() + 4000
                            })
                        }
                    }
                }
                if (fixing == "mood") {
                    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        (0..4).forEach { m ->
                            UChip(Moods.label(m, lang), m == mood, {
                                mood = if (mood == m) null else m
                                touched = true
                                closeAt = System.currentTimeMillis() + 4000
                            })
                        }
                    }
                }
                if (auto) {
                    Spacer(Modifier.height(12.dp))
                    Bar(1f - (closeIn / 5f).coerceIn(0f, 1f), height = 4.dp)
                    Text(
                        if (test) tr("Closing in $closeIn s", "$closeIn second mein band")
                        else tr("Back to study in $closeIn s · the screen turns off by itself", "$closeIn second mein padhai par wapas · screen apne aap band hogi"),
                        fontSize = 13.sp, color = c.muted, textAlign = TextAlign.Center,
                    )
                }
            }

            Stage.STOPPED -> {
                Spacer(Modifier.height(28.dp))
                Box(Modifier.size(64.dp).clip(CircleShape).background(c.seccont), contentAlignment = Alignment.Center) {
                    Icon(UIcons.pause, contentDescription = null, tint = c.sectext, modifier = Modifier.size(28.dp))
                }
                Text(
                    if (test) tr("Nothing heard", "Kuch sunai nahi diya") else tr("Study stopped", "Padhai ruk gayi"),
                    fontSize = 30.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold, color = c.ink, modifier = Modifier.testTag("checkInStopped"),
                )
                Text(
                    when {
                        test -> tr("In a real check-in the study timer would stop here.", "Asli check-in mein padhai ka timer yahin ruk jaata.")
                        stoppedAt > 0 -> tr(
                            "Nothing was said, so the timer stopped at ${JournalWriter.clock(stoppedAt, Summaries.zone, lang)}. Answer now, or later from the notification, and study goes on.",
                            "Kuch nahi bola, isliye timer ${JournalWriter.clock(stoppedAt, Summaries.zone, lang)} par ruka. Abhi ya baad mein notification se jawaab dein, padhai chalti rahegi.",
                        )
                        else -> tr("Nothing was said.", "Kuch nahi bola.")
                    },
                    fontSize = 16.sp, lineHeight = 24.sp, color = c.body, textAlign = TextAlign.Center,
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        }
        // The buttons sit at the bottom, like on the board.
        Column(Modifier.fillMaxWidth().padding(bottom = 24.dp, top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            when (stage) {
                Stage.LISTENING -> {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        // Typing works everywhere, also when you can't talk (library) or the mic fails.
                        SecondButton(tr("Type", "Type"), {
                            recognizer.destroy()
                            closeMic()
                            val heard = (raw + listOf(partial)).filter { it.isNotBlank() }
                            typed = if (heard.isEmpty()) "" else Hinglish.note(heard)
                            stage = Stage.TYPING
                        }, Modifier.weight(1f).testTag("checkInTypeInstead"), icon = UIcons.keyboard)
                        BigButton(tr("Done", "Ho gaya"), { stopListening() }, Modifier.weight(2f).testTag("checkInDone"))
                    }
                    if (!auto) SmallTextButton(tr("Cancel", "Cancel")) {
                        recognizer.destroy()
                        closeMic()
                        onDone()
                    }
                }
                Stage.TYPING -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    SecondButton(tr("Speak", "Bolein"), { listenAgain() }, Modifier.weight(1f).testTag("typingSpeak"), icon = UIcons.mic)
                    BigButton(tr("Next", "Aage"), {
                        if (typed.isNotBlank()) analyse(typed, Hinglish.note(listOf(typed)))
                    }, Modifier.weight(2f).testTag("checkInNext"), enabled = typed.isNotBlank())
                }
                Stage.RESULT -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (!auto) SecondButton(tr("Speak again", "Phir bolein"), { listenAgain() }, Modifier.weight(1f))
                    BigButton(
                        when {
                            test -> tr("Close ($closeIn)", "Band ($closeIn)")
                            auto -> tr("Done", "Ho gaya")
                            else -> tr("Save", "Save")
                        },
                        {
                            touched = true
                            save()
                        },
                        Modifier.weight(1f).testTag("checkInSave"),
                    )
                }
                Stage.STOPPED -> {
                    val w = remember(stage) { if (timed) CheckIns.waiting(ctx) else null }
                    if (w != null) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            SecondButton(tr("Type", "Type"), {
                                reviveTarget = w
                                reviving = true
                                resolved = false
                                Notifications.cancel(ctx, Notifications.ID_MISSED)
                                typed = ""
                                typeHint = null
                                stage = Stage.TYPING
                            }, Modifier.weight(1f).testTag("reviveType"), icon = UIcons.keyboard)
                            BigButton(tr("Speak", "Bolein"), {
                                reviveTarget = w
                                reviving = true
                                resolved = false
                                Notifications.cancel(ctx, Notifications.ID_MISSED)
                                listenAgain()
                            }, Modifier.weight(1f).testTag("reviveSpeak"), icon = UIcons.mic)
                        }
                    }
                    if (timed) SmallTextButton(tr("Close", "Band karein")) { onDone() }
                }
            }
        }
    } }
}

@Composable
private fun ResultTile(label: String, value: String, icon: androidx.compose.ui.graphics.vector.ImageVector?, color: androidx.compose.ui.graphics.Color, open: Boolean, modifier: Modifier, tag: String, onClick: () -> Unit) {
    val c = LocalUtho.current
    Column(
        modifier.height(104.dp).clip(RoundedCornerShape(20.dp)).background(if (open) c.acont else c.surf)
            .border(if (open) 2.dp else 1.dp, if (open) c.afill else c.out, RoundedCornerShape(20.dp))
            .clickable(onClick = onClick).padding(horizontal = 18.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
    ) {
        Text(label, fontSize = 13.sp, color = c.muted)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (icon != null) Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(26.dp))
            Text(value, fontSize = if (value.length > 9) 17.sp else 22.sp, fontWeight = FontWeight.Bold, color = color, maxLines = 1, modifier = Modifier.weight(1f, fill = false).testTag(tag))
            if (icon == null) Icon(UIcons.pencil, contentDescription = null, tint = c.muted, modifier = Modifier.size(18.dp))
        }
    }
}

/** The board's listening ring: progress around the edge, the mic in the middle and bars that move with your voice. */
@Composable
private fun Ring(fraction: Float, level: Float, label: String) {
    val c = LocalUtho.current
    ProgressRing(fraction, 240.dp, 14.dp, c.n3, c.afill) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.size(72.dp).clip(CircleShape).background(c.acont), contentAlignment = Alignment.Center) {
                Icon(UIcons.mic, contentDescription = null, tint = c.afill, modifier = Modifier.size(32.dp))
            }
            Row(Modifier.height(36.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf(10 to 0.4f, 18 to 0.6f, 30 to 0.9f, 22 to 0.8f, 36 to 1f, 26 to 0.85f, 14 to 0.6f, 20 to 0.7f, 10 to 0.4f).forEach { (h, o) ->
                    val scaled = (6 + (h - 6) * (0.15f + 0.85f * level.coerceIn(0f, 1f))).dp
                    Box(Modifier.size(6.dp, scaled).clip(RoundedCornerShape(3.dp)).background(c.afill.copy(alpha = o)))
                }
            }
            Text(label, fontSize = 14.sp, color = c.muted)
        }
    }
}

/** A big number in a ring (the "Still awake?" screen). */
@Composable
private fun CountRing(fraction: Float, label: String) {
    val c = LocalUtho.current
    ProgressRing(fraction, 200.dp, 14.dp, c.n3, c.afill) {
        Text(label, fontSize = 56.sp, fontWeight = FontWeight.Bold, color = c.ink)
    }
}

/** "Still awake?" A minute to tap, or the alarm rings again. */
class AwakeCheckActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        Notifications.cancel(this, Notifications.ID_AWAKE)
        val prefs = Prefs(this)
        setContent {
            UthoTheme(prefs.theme, prefs.lang, prefs.accent) {
                AwakeScreen(prefs.beepVolume, onAwake = { finish() }, onTimeout = {
                    ContextCompat.startForegroundService(this, Intent(this, AlarmService::class.java))
                    finish()
                })
            }
        }
    }
}

@Composable
private fun AwakeScreen(beepVolume: Int, onAwake: () -> Unit, onTimeout: () -> Unit) {
    var left by remember { mutableIntStateOf(60) }
    var answered by remember { mutableStateOf(false) }
    val beeper = remember { Beeper(beepVolume.coerceAtLeast(40)) }
    DisposableEffect(Unit) { onDispose { beeper.release() } }
    LaunchedEffect(Unit) {
        while (left > 0 && !answered) {
            if (left % 5 == 0) beeper.chime()
            delay(1000)
            left--
        }
        if (!answered) onTimeout()
    }
    Column(
        Modifier.fillMaxSize().background(LocalUtho.current.bg).statusBarsPadding().navigationBarsPadding().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
    ) {
        Text(tr("Still awake?", "Jaag rahe ho?"), fontSize = 30.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold, color = LocalUtho.current.ink)
        CountRing(left / 60f, "$left")
        Muted(tr("If you don't tap, the alarm rings again.", "Tap nahi kiya to alarm phir bajega."))
        BigButton(tr("I'm awake", "Main jaag gaya"), {
            answered = true
            onAwake()
        }, Modifier.testTag("imAwake"))
    }
}


/** Does what was said besides the note, after the note itself is saved. */
internal fun applyCommand(ctx: Context, cmd: com.riziuzi.utho.core.VoiceCommands.Command?) {
    val store = Store.get(ctx)
    when (cmd) {
        null -> {}
        is com.riziuzi.utho.core.VoiceCommands.Break -> com.riziuzi.utho.alarm.Breaks.start(ctx, cmd.minutes)
        com.riziuzi.utho.core.VoiceCommands.StopForToday -> if (store.activeSession() != null) endStudy(ctx)
        is com.riziuzi.utho.core.VoiceCommands.Switch -> store.activeSession()?.let {
            store.addCheckIn(it.id, CheckIn(System.currentTimeMillis() + 1, "", cmd.subject, CheckInKind.SWITCH))
        }
        com.riziuzi.utho.core.VoiceCommands.Back -> if (Prefs(ctx).deskAwaySince >= 0) {
            runCatching {
                ctx.startService(Intent(ctx, com.riziuzi.utho.camera.DeskCheckService::class.java).setAction(com.riziuzi.utho.camera.DeskCheck.ACTION_RESUME))
            }
        }
    }
}
