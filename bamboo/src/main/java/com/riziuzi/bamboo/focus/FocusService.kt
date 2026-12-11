package com.riziuzi.bamboo.focus

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.riziuzi.bamboo.core.EndReason
import com.riziuzi.bamboo.data.BambooDb
import com.riziuzi.bamboo.voice.VoiceInput
import com.riziuzi.bamboo.voice.VoiceLang
import com.riziuzi.bamboo.voice.VoiceLog
import com.riziuzi.bamboo.voice.VoiceRecognizer
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume

/**
 * Runs for the whole focus block. It keeps the countdown in the notification and, at each 30-minute mark,
 * asks aloud "Which subject or activity did you work on?" and listens for the answer without the student
 * touching the phone. It is started when the student taps Start (with the app open), which lets it keep using
 * the microphone later while the phone is locked.
 */
class FocusService : Service() {

    private val scope = MainScope()
    private var checkIn: Job? = null
    private var tts: TextToSpeech? = null
    private var ttsReady: Boolean? = null
    private var voice: VoiceInput? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        Notifications.ensureChannels(this)
        tts = TextToSpeech(this) { status ->
            ttsReady = status == TextToSpeech.SUCCESS
            if (ttsReady == true) runCatching { tts?.language = Locale("en", "IN") }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!goForeground()) {
            scope.launch {
                BambooDb.get(this@FocusService).dao().runningBlockOf("FOCUS")?.let {
                    FocusEngine.end(this@FocusService, it.clientEventId, EndReason.APP_STOPPED)
                }
                stopSelf()
            }
            return START_NOT_STICKY
        }
        when (intent?.action) {
            ACTION_BOUNDARY -> {
                val blockId = intent.getStringExtra(EXTRA_BLOCK)
                val index = intent.getIntExtra(EXTRA_INDEX, -1)
                if (blockId != null && index >= 0 && checkIn?.isActive != true) {
                    checkIn = scope.launch { runCheckIn(blockId, index) }
                }
            }
            ACTION_STOP -> scope.launch {
                checkIn?.cancel()
                voice?.destroy()
                val block = BambooDb.get(this@FocusService).dao().runningBlockOf("FOCUS")
                val ended = block?.let { FocusEngine.end(this@FocusService, it.clientEventId, EndReason.STOPPED_BY_STUDENT) }
                if (ended != null) Notifications.showResult(this@FocusService, ended)
                finishService()
            }
            else -> scope.launch {
                // Start, or a restart after the phone stopped the service.
                val running = FocusEngine.recover(this@FocusService)
                if (running == null) finishService() else refresh()
            }
        }
        return START_STICKY
    }

    private fun goForeground(): Boolean = try {
        val n = Notifications.focus(this, null, null, listening = false)
        val type = if (Build.VERSION.SDK_INT >= 30) ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE else 0
        ServiceCompat.startForeground(this, Notifications.FOCUS_ID, n, type)
        true
    } catch (e: Exception) {
        VoiceLog.add("service:foreground-failed:${e.javaClass.simpleName}")
        false
    }

    private suspend fun refresh(listening: Boolean = false) {
        val dao = BambooDb.get(this).dao()
        val block = dao.runningBlockOf("FOCUS") ?: return
        Notifications.update(this, Notifications.focus(this, block, dao.active(), listening))
    }

    private suspend fun runCheckIn(blockId: String, index: Int) {
        FocusEngine.markAsked(this, blockId, index)
        refresh(listening = true)
        speak(QUESTION)
        val heard = listen(FocusTiming.listenMs(this))
        VoiceLog.add("checkin:$index:${heard.javaClass.simpleName}")
        val outcome = FocusEngine.onCheckIn(this, blockId, index, heard)
        val block = outcome?.block ?: BambooDb.get(this).dao().block(blockId)
        if (block == null || block.status != "IN_PROGRESS") {
            if (block != null) Notifications.showResult(this, block)
            finishService()
        } else {
            refresh()
        }
    }

    /** Speaks [text] and returns when it has finished (or after 8 s if the phone has no speech voice). */
    private suspend fun speak(text: String) {
        withTimeoutOrNull(3000) { while (ttsReady == null) kotlinx.coroutines.delay(100) }
        val engine = tts
        if (ttsReady != true || engine == null) return
        withTimeoutOrNull(8000) {
            suspendCancellableCoroutine { cont ->
                engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {}
                    override fun onDone(utteranceId: String?) { if (cont.isActive) cont.resume(Unit) }
                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) { if (cont.isActive) cont.resume(Unit) }
                })
                engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "question")
            }
        }
    }

    /** Listens for up to [ms] and returns what was said, silence, or a phone problem. */
    private suspend fun listen(ms: Long): Heard = suspendCancellableCoroutine { cont ->
        val began = SystemClock.elapsedRealtime()
        var words: String? = null
        var partial: String? = null
        var failure: String? = null
        var input: VoiceInput? = null
        val timeout = Runnable { input?.stop() }
        val main = android.os.Handler(mainLooper)
        val listener = object : VoiceRecognizer.Listener {
            override fun onPartial(text: String) { partial = text }
            override fun onSegment(text: String) {
                if (words == null && text.isNotBlank()) {
                    words = text
                    main.removeCallbacks(timeout)
                    input?.stop()
                }
            }
            override fun onProblem(problem: VoiceRecognizer.Problem, code: Int) {
                if (words == null) failure = problem.name
            }
            override fun onFinished() {
                main.removeCallbacks(timeout)
                val latency = (SystemClock.elapsedRealtime() - began).toInt()
                val said = words ?: partial?.takeIf { it.isNotBlank() }
                val failed = failure
                val result = when {
                    said != null -> Heard.Words(said, latency)
                    failed != null -> Heard.Failed(failed)
                    else -> Heard.Silence
                }
                voice = null
                if (cont.isActive) cont.resume(result)
            }
        }
        val vi = VoiceInput(this, VoiceLang.MIX, listener)
        input = vi
        voice = vi
        cont.invokeOnCancellation { main.removeCallbacks(timeout); vi.destroy() }
        vi.start()
        main.postDelayed(timeout, ms)
    }

    private fun finishService() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        voice?.destroy()
        runCatching { tts?.shutdown() }
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.riziuzi.bamboo.FOCUS_START"
        const val ACTION_BOUNDARY = "com.riziuzi.bamboo.FOCUS_BOUNDARY"
        const val ACTION_STOP = "com.riziuzi.bamboo.FOCUS_STOP"
        const val EXTRA_BLOCK = "block"
        const val EXTRA_INDEX = "index"
        const val QUESTION = "Which subject or activity did you work on?"

        fun start(ctx: Context) {
            ContextCompat.startForegroundService(ctx, Intent(ctx, FocusService::class.java).setAction(ACTION_START))
        }

        fun boundary(ctx: Context, blockId: String, index: Int) {
            val i = Intent(ctx, FocusService::class.java)
                .setAction(ACTION_BOUNDARY)
                .putExtra(EXTRA_BLOCK, blockId)
                .putExtra(EXTRA_INDEX, index)
            runCatching { ContextCompat.startForegroundService(ctx, i) }
                .onFailure { VoiceLog.add("service:boundary-start-failed:${it.javaClass.simpleName}") }
        }

        fun stop(ctx: Context) {
            ContextCompat.startForegroundService(ctx, Intent(ctx, FocusService::class.java).setAction(ACTION_STOP))
        }
    }
}
