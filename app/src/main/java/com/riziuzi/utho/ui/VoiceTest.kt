package com.riziuzi.utho.ui

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.riziuzi.utho.data.Prefs
import com.riziuzi.utho.data.VoiceLang
import com.riziuzi.utho.voice.CloudVoice
import com.riziuzi.utho.voice.MicCapture
import com.riziuzi.utho.voice.VoiceInput
import com.riziuzi.utho.voice.VoiceRecognizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

private const val CLIP_SEC = 6

/** Records [CLIP_SEC] seconds from the mic. Call off the main thread, with the mic allowed. */
@SuppressLint("MissingPermission")
private fun recordClip(): ByteArray? = runCatching {
    val rate = MicCapture.RATE
    val min = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
    val r = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min, rate))
    val out = ByteArrayOutputStream()
    val buf = ByteArray(rate / 5)
    r.startRecording()
    val end = System.currentTimeMillis() + CLIP_SEC * 1000L
    while (System.currentTimeMillis() < end) {
        val n = r.read(buf, 0, buf.size)
        if (n > 0) out.write(buf, 0, n)
    }
    r.stop()
    r.release()
    out.toByteArray()
}.getOrNull()

/** DEV: one recording, heard by the phone's own engine, Gemini and Sarvam, side by side. */
@Composable
fun VoiceTestScreen(nav: Nav) {
    val ctx = LocalContext.current
    val c = LocalUtho.current
    val prefs = remember { Prefs(ctx) }
    val scope = rememberCoroutineScope()
    val ask = rememberAsk()
    var server by remember { mutableStateOf(prefs.voiceServerUrl) }
    var token by remember { mutableStateOf(prefs.voiceServerToken) }
    var busy by remember { mutableStateOf<String?>(null) }
    val results = remember { mutableStateMapOf<String, String>() }
    val times = remember { mutableStateMapOf<String, String>() }

    fun phoneEngine(pcm: ByteArray, done: () -> Unit) {
        val segs = mutableListOf<String>()
        var partial = ""
        MicCapture.testPcm = pcm
        MicCapture.testNoMic = true
        val t0 = System.currentTimeMillis()
        lateinit var input: VoiceInput
        input = VoiceInput(ctx, prefs.voiceLang, object : VoiceRecognizer.Listener {
            override fun onPartial(text: String) { partial = text }
            override fun onSegment(text: String) {
                segs += text
                partial = ""
            }
            override fun onProblem(problem: VoiceRecognizer.Problem, code: Int) {
                results["phone"] = "Problem: $problem ($code)"
            }
            override fun onFinished() {
                MicCapture.testPcm = null
                MicCapture.testNoMic = false
                val text = (segs + partial).filter { it.isNotBlank() }.joinToString(" ")
                if (text.isNotBlank() || results["phone"] == null) results["phone"] = text.ifBlank { "(nothing heard)" }
                times["phone"] = "%.1f s".format((System.currentTimeMillis() - t0) / 1000f) + " · " + input.engine.name.lowercase()
                runCatching { input.destroy() }
                done()
            }
        })
        input.start()
        scope.launch {
            delay(CLIP_SEC * 1000L + 2500L)
            runCatching { input.stop() }
        }
    }

    fun run() {
        if (!Needs.granted(ctx, android.Manifest.permission.RECORD_AUDIO)) {
            ask(listOf(Need.RUNTIME))
            return
        }
        results.clear()
        times.clear()
        scope.launch {
            busy = tr0(prefs, "Recording… speak now", "Record ho raha hai… boliye")
            val pcm = withContext(Dispatchers.IO) { recordClip() }
            if (pcm == null) {
                busy = null
                results["phone"] = "The mic couldn't be opened"
                return@launch
            }
            busy = tr0(prefs, "Listening to the clip…", "Clip sun rahe hain…")
            val lang = if (prefs.voiceLang == VoiceLang.ENGLISH) "en-IN" else "hi-IN"
            if (server.isNotBlank()) {
                for (e in listOf("gemini", "sarvam")) {
                    launch {
                        results[e] = "…"
                        val r = withContext(Dispatchers.IO) { CloudVoice.transcribe(server, token, e, pcm, lang) }
                        results[e] = r.text?.ifBlank { "(nothing heard)" } ?: ("Error: " + r.error)
                        times[e] = "%.1f s".format(r.ms / 1000f)
                    }
                }
            }
            phoneEngine(pcm) { busy = null }
        }
    }

    ScreenScaffold(title = tr("Voice engines", "Voice engines"), onBack = { nav.back() }, actions = { DevTag() }) {
        Muted(tr("Records $CLIP_SEC seconds once, then the same clip goes to each engine.", "Ek baar $CLIP_SEC second record, phir wahi clip har engine ko."), Modifier.padding(horizontal = 4.dp))
        BigButton(busy ?: tr("Record and compare", "Record karke milayein"), { if (busy == null) run() }, Modifier.testTag("voiceTestRun"), pill = true, icon = UIcons.mic, enabled = busy == null)
        listOf(
            "phone" to tr("Phone (on this device)", "Phone (isi device par)"),
            "gemini" to "Gemini",
            "sarvam" to "Sarvam",
        ).forEach { (key, label) ->
            CardBox(Modifier.testTag("engine-$key")) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(label, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = c.ink, modifier = Modifier.weight(1f))
                    times[key]?.let { Muted(it) }
                }
                val r = results[key]
                when {
                    r != null -> Text(r, fontSize = 15.sp, lineHeight = 22.sp, color = c.body)
                    key != "phone" && server.isBlank() -> Muted(tr("Off · add the key server below", "Off · neeche key server jodein"))
                    else -> Muted(tr("Waiting", "Intezaar"))
                }
            }
        }
        UCardLabel(tr("Key server", "Key server"))
        OutlinedTextField(
            value = server, onValueChange = { server = it; prefs.voiceServerUrl = it }, singleLine = true, shape = RoundedCornerShape(14.dp),
            placeholder = { Text("https://utho-voice.example.workers.dev", color = c.muted) }, modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = token, onValueChange = { token = it; prefs.voiceServerToken = it }, singleLine = true, shape = RoundedCornerShape(14.dp),
            placeholder = { Text(tr("App token", "App token"), color = c.muted) }, modifier = Modifier.fillMaxWidth(),
        )
        Muted(tr("The keys stay on the server (tools/keyserver). Empty = cloud engines off.", "Keys server par rehti hain (tools/keyserver). Khaali = cloud engines off."), Modifier.padding(horizontal = 4.dp))
    }
}

private fun tr0(p: Prefs, en: String, hi: String) = if (p.lang == com.riziuzi.utho.core.Lang.HI) hi else en
