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
 * "The sting of bamboo" (handbook Ch 3): no siren. The wake-up starts with soft wind in the leaves and a single
 * hollow bamboo knock every 13 seconds, then tightens to a double knock every 2 seconds with light vibration.
 * It stops the moment the first push-up begins. During sleep only one sharp snap plays if the phone is picked up.
 * "I'm waking up" gives one quiet minute: only a feeble bamboo crackle that grows, then the alarm rings again
 * from where it was (so it never works as a snooze).
 */
class Sounds(private val ctx: Context) {
    private val attrs = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()
    private val pool = SoundPool.Builder().setMaxStreams(3).setAudioAttributes(attrs).build()
    private val knock = pool.load(ctx, R.raw.bamboo_knock, 1)
    private val snap = pool.load(ctx, R.raw.bamboo_snap, 1)
    private val crackle = pool.load(ctx, R.raw.bamboo_crackle, 1)
    private var wind: MediaPlayer? = null
    private val main = Handler(Looper.getMainLooper())
    private var startedAt = 0L
    private var running = false

    /** How far the alarm had got when the quiet minute began, so it rings again from there. */
    private var pausedElapsed = 0L
    private var quietFrom = 0L
    private var quietMs = 0L
    private var quiet = false

    @Suppress("DEPRECATION")
    private val vibrator: Vibrator? = ctx.getSystemService(Vibrator::class.java)

    private val tick = object : Runnable {
        override fun run() {
            if (!running) return
            val elapsed = SystemClock.elapsedRealtime() - startedAt
            when {
                elapsed < 60_000 -> {
                    pool.play(knock, 0.55f, 0.55f, 1, 0, 1f)
                    main.postDelayed(this, 13_000)
                }
                elapsed < 150_000 -> {
                    pool.play(knock, 0.8f, 0.8f, 1, 0, 1f)
                    main.postDelayed(this, 6_000)
                }
                else -> {
                    pool.play(knock, 1f, 1f, 1, 0, 1f)
                    main.postDelayed({ if (running) pool.play(knock, 1f, 1f, 1, 0, 1.06f) }, 180)
                    vibrator?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 60, 120, 60), -1))
                    main.postDelayed(this, 2_000)
                }
            }
        }
    }

    fun startWake() {
        if (running) return
        running = true
        startedAt = SystemClock.elapsedRealtime()
        startWind()
        // Give SoundPool a moment to load the knock the first time.
        main.postDelayed(tick, 1200)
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

    private val crackleTick = object : Runnable {
        override fun run() {
            if (!quiet) return
            val f = ((SystemClock.elapsedRealtime() - quietFrom).toFloat() / quietMs).coerceIn(0f, 1f)
            // Barely there at first, slowly louder and closer together: every 4 s at the start, every second at the end.
            val volume = 0.05f + 0.45f * f * f
            pool.play(crackle, volume, volume, 1, 0, 0.94f + 0.12f * Math.random().toFloat())
            main.postDelayed(this, (4_000 - 3_000 * f).toLong())
        }
    }

    /**
     * "I'm waking up": the knocks, wind and vibration stop; only the crackle plays for [ms] (one minute), and
     * then [onOver] runs (the alarm rings again). The first push-up ends everything through [stopWake].
     */
    fun quietMinute(ms: Long, onOver: () -> Unit) {
        if (running) pausedElapsed = SystemClock.elapsedRealtime() - startedAt
        running = false
        main.removeCallbacksAndMessages(null)
        wind?.run { runCatching { stop() }; release() }
        wind = null
        vibrator?.cancel()
        quiet = true
        quietFrom = SystemClock.elapsedRealtime()
        quietMs = ms.coerceAtLeast(1_000)
        main.postDelayed(crackleTick, 300)
        main.postDelayed({
            if (quiet) {
                quiet = false
                main.removeCallbacks(crackleTick)
                onOver()
            }
        }, quietMs)
    }

    /** After the quiet minute: ring again from where the alarm had got to. */
    fun resumeWake() {
        quiet = false
        main.removeCallbacksAndMessages(null)
        running = true
        startedAt = SystemClock.elapsedRealtime() - pausedElapsed
        startWind()
        main.post(tick)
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
}
