package com.riziuzi.bamboo.sleep

import android.app.NotificationManager
import android.content.Context
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import kotlin.math.ceil

/**
 * What else on the phone can make an alarm useless, watched once a second while it plays: the alarm volume turned down
 * (last week, or just now with the keys), and a phone call. The volume is raised to seven tenths of the most the phone
 * can do, and set back when the alarm is over. During a call [onCall] says so, and the alarm keeps to a whisper.
 */
internal class AlarmLoud(ctx: Context, private val onCall: (Boolean) -> Unit) {
    private val am: AudioManager? = ctx.getSystemService(AudioManager::class.java)
    private val nm: NotificationManager? = ctx.getSystemService(NotificationManager::class.java)
    private val prefs = ctx.getSharedPreferences("alarmvolume", Context.MODE_PRIVATE)
    private val main = Handler(Looper.getMainLooper())

    /** The alarm itself rings: turning it down with the keys does not last. The soft music before it may be turned down. */
    private var firm = false
    var inCall = false
        private set

    private val tick = object : Runnable {
        override fun run() {
            if (firm) raise()
            val c = calls(am)
            if (c != inCall) { inCall = c; onCall(c) }
            main.postDelayed(this, EVERY_MS)
        }
    }

    fun start(firm: Boolean) {
        this.firm = firm
        raise()
        main.removeCallbacks(tick)
        tick.run()
    }

    /** The alarm is over: the phone's own alarm volume comes back. */
    fun stop() {
        main.removeCallbacks(tick)
        inCall = false
        val before = prefs.getInt(BEFORE, -1)
        if (before < 0) return
        prefs.edit().remove(BEFORE).apply()
        runCatching { if (am?.getStreamVolume(AudioManager.STREAM_ALARM) != before) am?.setStreamVolume(AudioManager.STREAM_ALARM, before, 0) }
    }

    private fun raise() {
        val a = am ?: return
        runCatching {
            val now = a.getStreamVolume(AudioManager.STREAM_ALARM)
            // Written down first, so that also an alarm that was stopped by the phone gives the volume back later.
            // While "Do Not Disturb" silences everything the phone says 0; that is not the volume the student chose, and
            // no volume is heard. As soon as it ends, the next look one second later raises the volume.
            if (nm?.currentInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_NONE) return
            if (!prefs.contains(BEFORE) && !a.isStreamMute(AudioManager.STREAM_ALARM)) prefs.edit().putInt(BEFORE, now).apply()
            val low = floor(a.getStreamMaxVolume(AudioManager.STREAM_ALARM))
            if (now < low) a.setStreamVolume(AudioManager.STREAM_ALARM, low, 0)
        }
    }

    companion object {
        private const val EVERY_MS = 1_000L
        private const val BEFORE = "before"

        /** The lowest step of the alarm volume that is sure to wake somebody, on a phone with [max] steps. */
        fun floor(max: Int): Int = ceil(max * .7).toInt().coerceIn(1, max.coerceAtLeast(1))

        /** A call over the internet: a friend's call, but also an online class that may last for hours. */
        fun online(am: AudioManager?): Boolean = runCatching { am?.mode }.getOrNull() == AudioManager.MODE_IN_COMMUNICATION

        fun calls(ctx: Context): Boolean = calls(ctx.getSystemService(AudioManager::class.java))

        fun calls(am: AudioManager?): Boolean = when (runCatching { am?.mode }.getOrNull()) {
            AudioManager.MODE_IN_CALL, AudioManager.MODE_IN_COMMUNICATION, AudioManager.MODE_RINGTONE -> true
            else -> false
        }
    }
}
