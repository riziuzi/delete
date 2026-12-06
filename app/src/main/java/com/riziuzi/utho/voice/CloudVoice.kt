package com.riziuzi.utho.voice

import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** The DEV voice test's cloud engines, through Utho's key server (tools/keyserver). */
object CloudVoice {
    data class Result(val text: String?, val ms: Long, val error: String? = null)

    /** 16 kHz mono 16-bit PCM in a WAV file. */
    fun wav(pcm: ByteArray, rate: Int = MicCapture.RATE): ByteArray {
        val out = ByteArrayOutputStream()
        val h = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        h.put("RIFF".toByteArray()).putInt(36 + pcm.size).put("WAVE".toByteArray())
        h.put("fmt ".toByteArray()).putInt(16).putShort(1).putShort(1).putInt(rate).putInt(rate * 2).putShort(2).putShort(16)
        h.put("data".toByteArray()).putInt(pcm.size)
        out.write(h.array())
        out.write(pcm)
        return out.toByteArray()
    }

    /** Sends [pcm] to [engine] ("gemini" or "sarvam"). Blocking: call off the main thread. */
    fun transcribe(server: String, token: String, engine: String, pcm: ByteArray, lang: String): Result {
        val t0 = System.currentTimeMillis()
        return runCatching {
            val c = URL("$server/$engine?lang=$lang").openConnection() as HttpURLConnection
            c.requestMethod = "POST"
            c.connectTimeout = 10_000
            c.readTimeout = 30_000
            c.doOutput = true
            c.setRequestProperty("content-type", "audio/wav")
            c.setRequestProperty("x-utho-token", token)
            c.outputStream.use { it.write(wav(pcm)) }
            val code = c.responseCode
            val body = (if (code in 200..299) c.inputStream else c.errorStream)?.use { it.readBytes().toString(Charsets.UTF_8) } ?: ""
            val o = runCatching { org.json.JSONObject(body) }.getOrNull()
            if (code in 200..299 && o != null) Result(o.optString("text"), System.currentTimeMillis() - t0)
            else Result(null, System.currentTimeMillis() - t0, o?.optString("error")?.takeIf { it.isNotBlank() } ?: "HTTP $code")
        }.getOrElse { Result(null, System.currentTimeMillis() - t0, it.message ?: "Network error") }
    }
}
