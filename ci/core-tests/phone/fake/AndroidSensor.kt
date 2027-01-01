@file:Suppress("UNUSED_PARAMETER", "unused")
package android.hardware

import fake.Phone

class Sensor(val type: Int) { val maximumRange = 5f; companion object { const val TYPE_PROXIMITY = 8; const val TYPE_ACCELEROMETER = 1; const val TYPE_STEP_COUNTER = 19 } }
class SensorEvent(val values: FloatArray, val sensor: Sensor) { val timestamp = 0L }
interface SensorEventListener { fun onSensorChanged(event: SensorEvent); fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) }
class SensorManager {
    fun getDefaultSensor(t: Int, wake: Boolean = false): Sensor? = if (t == Sensor.TYPE_PROXIMITY && Phone.proximity) Sensor(t) else null
    fun registerListener(l: SensorEventListener, s: Sensor, d: Int): Boolean { Phone.sensors += l; return true }
    fun unregisterListener(l: SensorEventListener) { Phone.sensors -= l }
    companion object { const val SENSOR_DELAY_NORMAL = 3 }
}
