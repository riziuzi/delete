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
 * "The sting of bamboo" (handbook Ch 3), round 6: no siren, only real recordings. The wake-up starts with the
 * quiet sound you chose under it, birds that grow louder, and one bamboo of the kind you chose; every 30 seconds
 * another bamboo joins, each with its own pitch, side and rhythm, until a whole grove is sounding (seven), with
 * light vibration from the fourth. It stops the moment the first push-up begins. During sleep only one sharp snap
 * plays if the phone is picked up. "I'm waking up" gives one silent minute; after it everything comes back
 * already bigger and keeps growing (so it never works as a snooze).
 */
class Sounds(private val ctx: Context) {
    private val attrs = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()
    private val pool = SoundPool.Builder().setMaxStreams(12).setAudioAttributes(attrs).build()
    private val snap = pool.load(ctx, R.raw.bamboo_snap, 1)

    /** This morning's sounds, read when the alarm starts. */
    private var choice: AlarmSounds.Choice = AlarmSounds.forMorning(ctx)
    private var shots: List<Int> = emptyList()
    private var shotTurn = 0
    private var bed: MediaPlayer? = null
    private var birds: MediaPlayer? = null
    private val main = Handler(Looper.getMainLooper())
    private var startedAt = 0L
    private var running = false

    /** How far the alarm had got when the quiet minute began, so it rings again from there (or later). */
    private var pausedElapsed = 0L
    private var quiet = false

    @Suppress("DEPRECATION")
    private val vibrator: Vibrator? = ctx.getSystemService(Vibrator::class.java)

    /** One bamboo of the grove: its pitch, where it stands (-1 left .. 1 right) and how often it sounds. */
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

    /** How many bamboos are sounding [elapsed] ms into the alarm: one more every 30 s. */
    private fun voices(elapsed: Long) = (1 + elapsed / JOIN_MS).toInt().coerceIn(1, grove.size)

    private val starters = grove.indices.map { i -> Runnable { knockLoop(i) } }

    private fun knockLoop(i: Int) {
        if (!running) return
        val elapsed = SystemClock.elapsedRealtime() - startedAt
        val n = voices(elapsed)
        val kind = choice.bamboo
        if (i < n && shots.isNotEmpty()) {
            val b = grove[i]
            // Louder as the grove grows; each bamboo a touch different every time, like wood in wind.
            val level = (0.45f + 0.08f * n).coerceAtMost(1f) * (0.85f + 0.15f * Math.random().toFloat())
            val left = level * (1f - b.pan.coerceAtLeast(0f))
            val right = level * (1f + b.pan.coerceAtMost(0f))
            val id = shots[shotTurn++ % shots.size]
            val rate = (b.rate * kind.rate * (0.98f + 0.04f * Math.random().toFloat())).coerceIn(0.5f, 2f)
            pool.play(id, left, right, 1, 0, rate)
            // The shishi-odoshi's tube falls back on the stone: a softer second knock.
            if (kind.rebound) main.postDelayed({ if (running) pool.play(id, left * 0.4f, right * 0.4f, 1, 0, (rate * 1.12f).coerceAtMost(2f)) }, 170)
            if (i == 0 && n >= 4) vibrator?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 60, 120, 60), -1))
        }
        updateLevels(elapsed)
        val jitter = 0.85 + 0.3 * Math.random()
        main.postDelayed(starters[i], (grove[i].everyMs * kind.gap * jitter).toLong())
    }

    /** The birds grow from soft to full over the first three minutes; the sound under them stays low. */
    private fun updateLevels(elapsed: Long) {
        val t = (elapsed / BIRDS_FULL_MS.toFloat()).coerceIn(0f, 1f)
        val v = 0.22f + 0.78f * t
        runCatching { birds?.setVolume(v, v) }
    }

    fun startWake() {
        if (running) return
        running = true
        startedAt = SystemClock.elapsedRealtime()
        loadMorning()
        startLoops()
        // Give SoundPool a moment to load the bamboos the first time; they start a little apart.
        grove.indices.forEach { i -> main.postDelayed(starters[i], 1_200L + i * 700L) }
    }

    /** Reads this morning's choice and loads its bamboo sounds (once per morning). */
    private fun loadMorning() {
        val next = AlarmSounds.forMorning(ctx)
        if (shots.isNotEmpty() && next == choice) return
        shots.forEach { pool.unload(it) }
        choice = next
        shots = choice.bamboo.shots.map { pool.load(ctx, it, 1) }
    }

    private fun loopPlayer(res: Int, volume: Float): MediaPlayer? = runCatching {
        MediaPlayer().apply {
            setAudioAttributes(attrs)
            val fd = ctx.resources.openRawResourceFd(res)
            setDataSource(fd.fileDescriptor, fd.startOffset, fd.length)
            fd.close()
            isLooping = true
            setVolume(volume, volume)
            prepare()
            start()
        }
    }.getOrNull()

    private fun startLoops() {
        stopLoops()
        bed = loopPlayer(choice.bed.res, BED_LEVEL)
        birds = loopPlayer(choice.bird.res, 0.22f)
        updateLevels(SystemClock.elapsedRealtime() - startedAt)
    }

    private fun stopLoops() {
        bed?.run { runCatching { stop() }; release() }
        bed = null
        birds?.run { runCatching { stop() }; release() }
        birds = null
    }

    /**
     * "I'm waking up": the bamboos, birds, the sound under them and the vibration stop and the minute is silent;
     * then [onOver] runs (the alarm rings again). The first push-up ends everything through [stopWake].
     */
    fun quietMinute(ms: Long, onOver: () -> Unit) {
        if (running) pausedElapsed = SystemClock.elapsedRealtime() - startedAt
        running = false
        main.removeCallbacksAndMessages(null)
        stopLoops()
        vibrator?.cancel()
        quiet = true
        main.postDelayed({
            if (quiet) {
                quiet = false
                onOver()
            }
        }, ms.coerceAtLeast(1_000))
    }

    /** After the quiet minute: everything comes back bigger than it was (at least four bamboos) and keeps growing. */
    fun resumeWake() {
        quiet = false
        main.removeCallbacksAndMessages(null)
        running = true
        startedAt = SystemClock.elapsedRealtime() - maxOf(pausedElapsed, RESUME_AT_MS)
        loadMorning()
        startLoops()
        grove.indices.forEach { i -> main.postDelayed(starters[i], i * 350L) }
    }

    /** First push-up started: silence at once. */
    fun stopWake() {
        running = false
        quiet = false
        main.removeCallbacksAndMessages(null)
        stopLoops()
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

        /** The birds reach full level three minutes in. */
        const val BIRDS_FULL_MS = 180_000L

        /** The sound under it stays quiet. */
        const val BED_LEVEL = 0.45f
    }
}
