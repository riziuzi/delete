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
 */
class Sounds(private val ctx: Context) {
    private val attrs = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()
    private val pool = SoundPool.Builder().setMaxStreams(3).setAudioAttributes(attrs).build()
    private val knock = pool.load(ctx, R.raw.bamboo_knock, 1)
    private val snap = pool.load(ctx, R.raw.bamboo_snap, 1)
    private var wind: MediaPlayer? = null
    private val main = Handler(Looper.getMainLooper())
    private var startedAt = 0L
    private var running = false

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
        // Give SoundPool a moment to load the knock the first time.
        main.postDelayed(tick, 1200)
    }

    /** First push-up started: silence at once. */
    fun stopWake() {
        running = false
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
