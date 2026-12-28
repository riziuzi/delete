package com.riziuzi.bamboo.sleep

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.content.ContextCompat

/**
 * Notices when the phone is in use after the wind-down, without keeping the phone awake all night:
 *  - still in use when the wind-down ends (screen on and unlocked): the student never put it down,
 *  - the screen comes on already unlocked, or the phone is unlocked,
 *  - the proximity sensor (a "wake-up" sensor on most phones) reports covered -> uncovered (lifted, even without
 *    unlocking).
 * Each pick-up is reported once: while the screen stays on and unlocked it is the same pick-up; turning the
 * screen off ends it. Two reports are at least 30 seconds apart.
 */
class LockWatch(private val ctx: Context, private val onBreach: (why: String) -> Unit) : SensorEventListener {
    private val sm = ctx.getSystemService(SensorManager::class.java)
    private val pm = ctx.getSystemService(PowerManager::class.java)
    private val km = ctx.getSystemService(KeyguardManager::class.java)
    private val proximity: Sensor? =
        sm?.getDefaultSensor(Sensor.TYPE_PROXIMITY, true) ?: sm?.getDefaultSensor(Sensor.TYPE_PROXIMITY)
    private var coveredSince = 0L
    /** When the last pick-up was reported (none yet: null, so the first always counts, even just after a restart). */
    private var lastBreach: Long? = null
    private var armed = false

    /** A pick-up is going on: the screen is on and unlocked. */
    private var inUse = false

    /** Since when nobody uses the phone (0: somebody does, or it is not known), and the longest such time so far. */
    private var stillSince = 0L
    var longestStill = 0L
        private set

    private val screen = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_USER_PRESENT -> { moved(); report("unlocked") }
                // No lock screen (or face unlock): the screen coming on already means the phone is in use.
                Intent.ACTION_SCREEN_ON -> if (km?.isKeyguardLocked == false) { moved(); report("screen-on") }
                Intent.ACTION_SCREEN_OFF -> { inUse = false; if (stillSince == 0L) stillSince = SystemClock.elapsedRealtime() }
            }
        }
    }

    fun start() {
        if (armed) return
        armed = true
        proximity?.let { sm?.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL) }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        ContextCompat.registerReceiver(ctx, screen, filter, ContextCompat.RECEIVER_EXPORTED) // only the system sends these
        // Still using the phone when the wind-down ends: that is the first pick-up.
        if (inUseNow()) report("in-use") else stillSince = SystemClock.elapsedRealtime()
    }

    /** Somebody uses the phone again: how long did it lie there? A note that only lights the screen does not count. */
    private fun moved() {
        if (stillSince > 0) longestStill = maxOf(longestStill, SystemClock.elapsedRealtime() - stillSince)
        stillSince = 0L
    }

    fun stop() {
        if (!armed) return
        armed = false
        runCatching { sm?.unregisterListener(this) }
        runCatching { ctx.unregisterReceiver(screen) }
    }

    fun inUseNow(): Boolean = pm?.isInteractive == true && km?.isKeyguardLocked == false

    override fun onSensorChanged(event: SensorEvent) {
        val p = proximity ?: return
        val covered = event.values[0] < p.maximumRange.coerceAtMost(5f)
        val now = SystemClock.elapsedRealtime()
        if (covered) {
            if (coveredSince == 0L) coveredSince = now
        } else {
            val wasCoveredLongEnough = coveredSince != 0L && now - coveredSince >= 10_000
            coveredSince = 0L
            if (wasCoveredLongEnough) report("lifted")
        }
    }

    private fun report(why: String) {
        // Somebody answers a call: that is not reaching for the phone.
        if (AlarmLoud.calls(ctx)) return
        if (inUse && why != "lifted") return
        val now = SystemClock.elapsedRealtime()
        if (lastBreach?.let { now - it < 30_000 } == true) {
            if (why != "lifted") inUse = true
            return
        }
        lastBreach = now
        if (why != "lifted") inUse = true
        onBreach(why)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
}
