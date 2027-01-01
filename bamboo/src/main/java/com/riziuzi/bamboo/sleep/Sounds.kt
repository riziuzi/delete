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
 * light vibration from the fourth. It stops the moment the first push-up begins. Silent all night (round 16: a pick-up
 * no longer plays a snap). "I'm waking up" gives one silent minute; after it everything comes back
 * already bigger and keeps growing (so it never works as a snooze).
 *
 * Round 10 (your picks): while the camera sees your face the bamboos stop and the birds drop to a whisper; when your
 * face has been gone for 3 seconds everything comes back, soft at first, and reaches full in a minute. The grove keeps
 * growing underneath the whole time, so looking at the phone never works as a snooze either.
 */
class Sounds(private val ctx: Context) {
    private val attrs = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()
    /** Another bamboo joins after this long: every 30 seconds, or slower after a short night (the equation decides). */
    private val g = AlarmGrowth { SystemClock.elapsedRealtime() }
    var joinMs by g::joinMs

    /** How long this alarm has rung already, if the phone had closed Bamboo in between: it goes on from there. */
    var rungMs = 0L

    private val pool = SoundPool.Builder().setMaxStreams(12).setAudioAttributes(attrs).build()

    /** This morning's sounds, read when the alarm starts. */
    private var choice: AlarmSounds.Choice = AlarmSounds.forMorning(ctx)
    private var shots: List<Int> = emptyList()
    private var shotTurn = 0
    private var bed: MediaPlayer? = null
    private var birds: MediaPlayer? = null
    private val main = Handler(Looper.getMainLooper())
    private val running get() = g.running
    private var quiet = false

    private fun moved() {
        main.removeCallbacks(ramp)
        if (running) main.post(ramp)
    }

    /** Every bubble that bursts takes a part of the alarm away. Back to 1 it takes a few seconds, so that nobody is frightened. */
    fun dim(to: Float) {
        if (to == g.dimTo) return
        g.dim(to)
        if (g.dimTo < .5f) vibrator?.cancel()
        moved()
    }

    /**
     * A phone call is going on: only a whisper is left, and a buzz every few seconds, until it is over. A call that never
     * ends (some apps leave the phone in that state) does not keep an alarm quiet for longer than [CALL_MS].
     */
    private var callAt = 0L
    fun call(on: Boolean) {
        if (on == (callAt > 0L)) return
        callAt = if (on) SystemClock.elapsedRealtime() else 0L
        main.removeCallbacks(callBuzz)
        if (running) { updateLevels(); if (on) main.post(callBuzz) }
    }

    private fun called(): Float = if (callAt > 0L && SystemClock.elapsedRealtime() - callAt < CALL_MS) CALL_LEVEL else 1f

    private val callBuzz: Runnable = object : Runnable {
        override fun run() {
            if (!running || called() == 1f) return
            buzz(longArrayOf(0, 260, 140, 260))
            main.postDelayed(this, 4_000L)
        }
    }

    /** As an alarm: Android leaves out other vibrations when touches shall not vibrate. */
    private fun buzz(pattern: LongArray) { runCatching { @Suppress("DEPRECATION") vibrator?.vibrate(VibrationEffect.createWaveform(pattern, -1), attrs) } }

    /** Moves the levels along while the loudness changes. */
    private val ramp: Runnable = object : Runnable {
        override fun run() {
            if (!running) return
            updateLevels()
            if (g.loudMoves || g.dimMoves) main.postDelayed(this, if (g.dimMoves) 60 else 200)
        }
    }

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

    private val starters = grove.indices.map { i -> Runnable { knockLoop(i) } }

    private fun knockLoop(i: Int) {
        if (!running) return
        val n = g.voices(grove.size)
        val kind = choice.bamboo
        val loud = g.loud() * g.dimmed() * called()
        // While your face is seen (or only just gone) the bamboos are silent; then they come back with the rest.
        if (i < n && shots.isNotEmpty() && loud > 0.2f) {
            val b = grove[i]
            // Louder as the grove grows; each bamboo a touch different every time, like wood in wind.
            val level = (0.45f + 0.08f * n).coerceAtMost(1f) * (0.85f + 0.15f * Math.random().toFloat()) * loud
            val left = level * (1f - b.pan.coerceAtLeast(0f))
            val right = level * (1f + b.pan.coerceAtMost(0f))
            val id = shots[shotTurn++ % shots.size]
            val rate = (b.rate * kind.rate * (0.98f + 0.04f * Math.random().toFloat())).coerceIn(0.5f, 2f)
            pool.play(id, left, right, 1, 0, rate)
            if (i == 0 && n >= 4 && loud > 0.9f && g.dimTo > .9f) buzz(longArrayOf(0, 60, 120, 60))
        }
        updateLevels()
        val jitter = 0.85 + 0.3 * Math.random()
        main.postDelayed(starters[i], (grove[i].everyMs * kind.gap * jitter).toLong())
    }

    /**
     * The birds grow from soft to full over the first two minutes; the sound under them stays low. While your face
     * is seen only a whisper of birds is left.
     */
    private fun updateLevels() {
        val v = g.birds() * called()
        val bedV = BED_LEVEL * g.loud() * g.dimmed() * called()
        runCatching { birds?.setVolume(v, v) }
        runCatching { bed?.setVolume(bedV, bedV) }
    }

    /** The camera sees your face: the bamboos stop and the birds drop to a whisper. */
    fun hush() {
        if (g.hushed) return
        g.hush(HUSH_MS)
        vibrator?.cancel()
        moved()
    }

    /** Your face has been gone a while: everything comes back, soft at first, full in a minute. */
    fun unhush() {
        if (!g.hushed) return
        g.unhush(RETURN_MS)
        moved()
    }

    fun startWake() {
        if (running) return
        g.start(rungMs)
        loadMorning()
        startLoops()
        // Give SoundPool a moment to load the bamboos the first time; they start a little apart.
        grove.indices.forEach { i -> main.postDelayed(starters[i], 1_200L + i * 700L) }
        if (callAt > 0L) main.post(callBuzz)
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
        bed = loopPlayer(choice.bed.res, BED_LEVEL * g.loud())
        birds = loopPlayer(choice.bird.res, 0.22f)
        updateLevels()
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
        g.pause(rungMs)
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
        g.resume()
        loadMorning()
        startLoops()
        grove.indices.forEach { i -> main.postDelayed(starters[i], i * 350L) }
        if (callAt > 0L) main.post(callBuzz)
    }

    /** First push-up started: silence at once. */
    fun stopWake() {
        g.stop()
        quiet = false
        main.removeCallbacksAndMessages(null)
        stopLoops()
        vibrator?.cancel()
    }

    fun release() {
        stopWake()
        pool.release()
    }

    private companion object {
        /** The sound under it stays quiet. */
        const val BED_LEVEL = 0.45f

        /** During a phone call: this much of the alarm, and for this long at the most. */
        const val CALL_LEVEL = .15f
        const val CALL_MS = 15 * 60_000L

        /** How fast it drops to the whisper when your face is seen, and how slowly it comes back. */
        const val HUSH_MS = 1_200L
        const val RETURN_MS = 60_000L
    }
}
