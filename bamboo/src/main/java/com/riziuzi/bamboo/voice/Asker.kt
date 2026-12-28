package com.riziuzi.bamboo.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.riziuzi.bamboo.web.Choices
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume

/**
 * Pan's voice for the check-in: the question is spoken by the phone, so nobody has to look at it. Quiet when Settings
 * says so, when the phone is on silent or vibrate (unless headphones are in), or when it has no voice of its own.
 */
class Asker(context: Context) {
    private val ctx = context.applicationContext
    private val audio = ctx.getSystemService(AudioManager::class.java)
    private var tts: TextToSpeech? = null

    fun wanted(): Boolean {
        if (!Choices.on(ctx, "aloud")) return false
        // A test answers at once and has nobody to ask.
        if (FakeVoice.script != null) return false
        val quiet = audio.ringerMode != AudioManager.RINGER_MODE_NORMAL
        val ears = runCatching {
            audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any {
                it.type in setOf(AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_USB_HEADSET, 26 /* BLE headset */)
            }
        }.getOrDefault(false)
        return !quiet || ears
    }

    /** Says [text] and returns when it is over (at most [limitMs]). False when it could not be said. */
    suspend fun say(text: String, limitMs: Long = 9_000L): Boolean {
        if (!wanted()) return false
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK).setAudioAttributes(VOICE).build()
        val ok = withTimeoutOrNull(limitMs) {
            if (!ready()) return@withTimeoutOrNull false
            audio.requestAudioFocus(request)
            speak(text)
        } ?: false
        runCatching { audio.abandonAudioFocusRequest(request) }
        if (!ok) runCatching { tts?.stop() }
        VoiceLog.add("ask:${if (ok) "said" else "silent"}")
        return ok
    }

    private suspend fun ready(): Boolean = suspendCancellableCoroutine { c ->
        val t = runCatching { TextToSpeech(ctx) { s -> if (c.isActive) c.resume(s == TextToSpeech.SUCCESS) } }.getOrNull()
        tts = t
        if (t == null && c.isActive) c.resume(false)
    }

    private suspend fun speak(text: String): Boolean {
        val t = tts ?: return false
        val hindi = VoiceSettings.now(ctx).lang == VoiceLang.HINDI
        val want = if (hindi) Locale("hi", "IN") else Locale("en", "IN")
        if (runCatching { t.setLanguage(want) }.getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED) < 0) {
            if (hindi || runCatching { t.setLanguage(Locale.ENGLISH) }.getOrDefault(-2) < 0) return false
        }
        t.setAudioAttributes(VOICE)
        // A little higher and slower than the phone's own voice: a friend asking, not a machine reading.
        t.setPitch(1.18f)
        t.setSpeechRate(0.96f)
        return suspendCancellableCoroutine { c ->
            c.invokeOnCancellation { runCatching { t.stop() } }
            t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(id: String?) {}
                override fun onStop(id: String?, interrupted: Boolean) { if (c.isActive) c.resume(false) }
                override fun onDone(id: String?) { if (c.isActive) c.resume(true) }
                @Deprecated("Deprecated in Java") override fun onError(id: String?) { if (c.isActive) c.resume(false) }
            })
            if (t.speak(text, TextToSpeech.QUEUE_FLUSH, Bundle(), "ask") != TextToSpeech.SUCCESS && c.isActive) c.resume(false)
        }
    }

    /** Skips the rest of the question. */
    fun hush() { runCatching { tts?.stop() } }

    fun stop() { runCatching { tts?.stop(); tts?.shutdown() }; tts = null }

    companion object {
        private val VOICE: AudioAttributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()

        /** The question on the screen. */
        const val SHOWN = "What did you study?"

        /** The same question read aloud, with the [name] of the block or its subject in front of it. */
        fun question(name: String, hindi: Boolean): String = when {
            name.isBlank() || name == "work" -> if (hindi) "आपने क्या पढ़ा?" else SHOWN
            hindi -> "$name. आपने क्या पढ़ा?"
            else -> "$name. $SHOWN"
        }
    }
}
