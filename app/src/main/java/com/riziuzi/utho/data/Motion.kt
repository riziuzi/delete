package com.riziuzi.utho.data

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.HandlerThread
import com.riziuzi.utho.core.MotionRules

/**
 * Reads the motion sensor for a moment (about 1.5 s) and says if the phone lies still, face down or up.
 * Only read at the moments Utho needs it (a plan block starting); nothing runs in between.
 */
object Motion {
    fun sample(ctx: Context, ms: Long = 1500, done: (MotionRules.Reading) -> Unit) {
        val sm = ctx.getSystemService(SensorManager::class.java)
        val acc = sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (sm == null || acc == null) {
            done(MotionRules.Reading(still = true, faceDown = false, faceUp = false, ok = false))
            return
        }
        val samples = mutableListOf<FloatArray>()
        val thread = HandlerThread("utho-motion").apply { start() }
        val h = Handler(thread.looper)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                samples += e.values.copyOf(3)
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
        sm.registerListener(listener, acc, SensorManager.SENSOR_DELAY_GAME, h)
        h.postDelayed({
            sm.unregisterListener(listener)
            val r = MotionRules.evaluate(samples.toList())
            thread.quitSafely()
            done(r)
        }, ms)
    }
}
