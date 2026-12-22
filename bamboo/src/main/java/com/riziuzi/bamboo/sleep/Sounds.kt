package com.riziuzi.bamboo.sleep

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.SoundPool
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import com.riziuzi.bamboo.R

/**
 * "The sting of bamboo" (handbook Ch 3), round 5: no siren. The wake-up starts with soft wind in the leaves and one
 * hollow bamboo knocking; every 30 seconds another bamboo joins, each with its own pitch, side and rhythm, until a
 * whole grove is knocking (seven), with light vibration from the fourth. It stops the moment the first push-up
 * begins. During sleep only one sharp snap plays if the phone is picked up. "I'm waking up" gives one silent
 * minute; after it the grove comes back already bigger and keeps growing (so it never works as a snooze).
 */
class Sounds(private val ctx: Context) {
    private val attrs = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()
    private val pool = SoundPool.Builder().setMaxStreams(9).setAudioAttributes(attrs).build()
    private val knock = pool.load(ctx, R.raw.bamboo_knock, 1)
    private val snap = pool.load(ctx, R.raw.bamboo_snap, 1)
    private var wind: MediaPlayer? = null
    private val main = Handler(Looper.getMainLooper())
    private var startedAt = 0L
    private var running = false

    /** How far the alarm had got when the quiet minute began, so it rings again from there (or later). */
    private var pausedElapsed = 0L
    private var quiet = false

    @Suppress("DEPRECATION")
    private val vibrator: Vibrator? = ctx.getSystemService(Vibrator::class.java)

    /** One bamboo of the grove: its pitch, where it stands (-1 left .. 1 right) and how often it knocks. */
    private class Bamboo(val rate: Float, val pan: Float, val everyMs: Long)

    private val grove = listOf(
        Bamboo(1.00f, 0.0f, 7_000),
        Bamboo(0.84f, -0.6f, 5_300),
        Bamboo(1.19f, 0.6f, 4_300),
        Bamboo(0.74f, -0.3f, 3_700),
        Bamboo(1.33f, 0.8f, 3_100),
        Bamboo(0.92f, -0.85f, 2_600),
        Bamboo(1.08f, 0.35f, 2_200),
    )

    /** How many bamboos are knocking [elapsed] ms into the alarm: one more every 30 s. */
    private fun voices(elapsed: Long) = (1 + elapsed / JOIN_MS).toInt().coerceIn(1, grove.size)

    private val starters = grove.indices.map { i -> Runnable { knockLoop(i) } }

    private fun knockLoop(i: Int) {
        if (!running) return
        val elapsed = SystemClock.elapsedRealtime() - startedAt
        val n = voices(elapsed)
        if (i < n) {
            val b = grove[i]
            // Louder as the grove grows; each bamboo a touch different every time, like wood in wind.
            val level = (0.45f + 0.08f * n).coerceAtMost(1f) * (0.85f + 0.15f * Math.random().toFloat())
            val left = level * (1f - b.pan.coerceAtLeast(0f))
            val right = level * (1f + b.pan.coerceAtMost(0f))
            pool.play(knock, left, right, 1, 0, b.rate * (0.98f + 0.04f * Math.random().toFloat()))
            if (i == 0 && n >= 4) vibrator?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 60, 120, 60), -1))
        }
        val jitter = 0.85 + 0.3 * Math.random()
        main.postDelayed(starters[i], (grove[i].everyMs * jitter).toLong())
    }

    fun startWake() {
        if (running) return
        running = true
        startedAt = SystemClock.elapsedRealtime()
        startWind()
        // Give SoundPool a moment to load the knock the first time; the bamboos start a little apart.
        grove.indices.forEach { i -> main.postDelayed(starters[i], 1_200L + i * 700L) }
    }

    private fun startWind() {
        wind?.run { runCatching { stop() }; release() }
        wind = runCatching {
            MediaPlayer().apply {
                setAudioAttributes(attrs)
                val fd = ctx.resources.openRawResourceFd(R.raw.bamboo_wind)
                setDataSource(fd.fileDescriptor, fd.startOffset, fd.length)
                fd.close()
                isLooping = true
                setVolume(0.35f, 0.35f)
                prepare()
                start()
            }
        }.getOrNull()
    }

    /**
     * "I'm waking up": the knocks, wind and vibration stop and the minute is silent; then [onOver] runs (the alarm
     * rings again). The first push-up ends everything through [stopWake].
     */
    fun quietMinute(ms: Long, onOver: () -> Unit) {
        if (running) pausedElapsed = SystemClock.elapsedRealtime() - startedAt
        running = false
        main.removeCallbacksAndMessages(null)
        wind?.run { runCatching { stop() }; release() }
        wind = null
        vibrator?.cancel()
        quiet = true
        main.postDelayed({
            if (quiet) {
                quiet = false
                onOver()
            }
        }, ms.coerceAtLeast(1_000))
    }

    /** After the quiet minute: the grove comes back bigger than it was (at least four bamboos) and keeps growing. */
    fun resumeWake() {
        quiet = false
        main.removeCallbacksAndMessages(null)
        running = true
        startedAt = SystemClock.elapsedRealtime() - maxOf(pausedElapsed, RESUME_AT_MS)
        startWind()
        grove.indices.forEach { i -> main.postDelayed(starters[i], i * 350L) }
    }

    /** First push-up started: silence at once. */
    fun stopWake() {
        running = false
        quiet = false
        main.removeCallbacksAndMessages(null)
        wind?.run { runCatching { stop() }; release() }
        wind = null
        vibrator?.cancel()
    }

    fun snap() {
        pool.play(snap, 1f, 1f, 2, 0, 1f)
        vibrator?.vibrate(VibrationEffect.createOneShot(180, VibrationEffect.DEFAULT_AMPLITUDE))
    }

    fun release() {
        stopWake()
        pool.release()
    }

    private companion object {
        /** Another bamboo joins every 30 seconds. */
        const val JOIN_MS = 30_000L

        /** After the quiet minute the alarm is at least this far in (four bamboos). */
        const val RESUME_AT_MS = 3 * JOIN_MS
    }
}
