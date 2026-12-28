package com.riziuzi.bamboo.morning

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder

/** Opens the microphone and gives every 20 milliseconds to [stats]. The sound itself is never kept. */
class VoiceMeter {
    @Volatile var stats = VoiceStats()
        private set
    /** 0..1, for the small ring on the screen. */
    @Volatile var level = 0f
        private set
    @Volatile var failed = false
        private set
    @Volatile private var run = false
    private var thread: Thread? = null

    /** Tests: sound to use instead of the microphone. */
    var fake: ShortArray? = null

    fun fresh() { stats = VoiceStats() }

    @SuppressLint("MissingPermission") // the screen asks first
    fun start() {
        if (run) return
        run = true
        failed = false
        thread = Thread({ if (fake != null) pretend(fake!!) else listen() }, "voice").apply { isDaemon = true; start() }
    }

    @SuppressLint("MissingPermission")
    private fun listen() {
        val f = VoiceStats.FRAME
        val rec = try {
            val min = AudioRecord.getMinBufferSize(VoiceStats.RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, VoiceStats.RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min, f * 2 * 10))
                .also { require(it.state == AudioRecord.STATE_INITIALIZED); it.startRecording() }
        } catch (_: Exception) {
            failed = true
            run = false
            return
        }
        try {
            val s = ShortArray(f)
            while (run) {
                var n = 0
                while (n < f && run) {
                    val k = rec.read(s, n, f - n)
                    if (k <= 0) { failed = true; return }
                    n += k
                }
                if (n == f) hear(s)
            }
        } finally {
            runCatching { rec.stop() }
            rec.release()
        }
    }

    private fun pretend(all: ShortArray) {
        val f = VoiceStats.FRAME
        var at = 0
        var next = System.nanoTime()
        val s = ShortArray(f)
        while (run) {
            next += 20_000_000
            ((next - System.nanoTime()) / 1_000_000).let { if (it > 0) Thread.sleep(it) }
            for (i in 0 until f) s[i] = all[(at + i) % all.size]
            at += f
            hear(s)
        }
    }

    private val two = ShortArray(VoiceStats.FRAME * 2)
    private fun hear(s: ShortArray) {
        System.arraycopy(two, s.size, two, 0, s.size)
        System.arraycopy(s, 0, two, s.size, s.size)
        val db = VoiceStats.db(s, s.size)
        val st = stats
        st.add(db, if (st.speaking) VoiceStats.pitch(two) else 0f)
        val l = if (st.counting) ((db - st.floor - 4) / 28).coerceIn(0f, 1f) else 0f
        level += (l - level) * if (l > level) .5f else .12f
    }

    fun stop() {
        run = false
        thread?.let { runCatching { it.join(400) } }
        thread = null
        level = 0f
    }
}
