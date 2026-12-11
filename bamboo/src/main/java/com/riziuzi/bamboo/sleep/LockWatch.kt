package com.riziuzi.bamboo.sleep

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import androidx.core.content.ContextCompat

/**
 * Notices when the face-down phone is picked up, without keeping the phone awake all night:
 *  - the proximity sensor (a "wake-up" sensor on most phones) reports covered -> uncovered, and
 *  - Android reports the phone being unlocked.
 * Each pick-up is reported once; the phone must lie covered again for 10 seconds before the next one counts.
 */
class LockWatch(private val ctx: Context, private val onBreach: () -> Unit) : SensorEventListener {
    private val sm = ctx.getSystemService(SensorManager::class.java)
    private val proximity: Sensor? =
        sm?.getDefaultSensor(Sensor.TYPE_PROXIMITY, true) ?: sm?.getDefaultSensor(Sensor.TYPE_PROXIMITY)
    private var coveredSince = 0L
    private var lastBreach = 0L
    private var armed = false

    private val unlock = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_USER_PRESENT) report()
        }
    }

    fun start() {
        if (armed) return
        armed = true
        proximity?.let { sm?.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL) }
        ContextCompat.registerReceiver(ctx, unlock, IntentFilter(Intent.ACTION_USER_PRESENT), ContextCompat.RECEIVER_EXPORTED) // only the system sends this one
    }

    fun stop() {
        if (!armed) return
        armed = false
        runCatching { sm?.unregisterListener(this) }
        runCatching { ctx.unregisterReceiver(unlock) }
    }

    override fun onSensorChanged(event: SensorEvent) {
        val p = proximity ?: return
        val covered = event.values[0] < p.maximumRange.coerceAtMost(5f)
        val now = SystemClock.elapsedRealtime()
        if (covered) {
            if (coveredSince == 0L) coveredSince = now
        } else {
            val wasCoveredLongEnough = coveredSince != 0L && now - coveredSince >= 10_000
            coveredSince = 0L
            if (wasCoveredLongEnough) report()
        }
    }

    private fun report() {
        val now = SystemClock.elapsedRealtime()
        if (now - lastBreach < 30_000) return
        lastBreach = now
        onBreach()
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
}
