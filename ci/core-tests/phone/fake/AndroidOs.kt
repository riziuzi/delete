@file:Suppress("UNUSED_PARAMETER", "unused")
package android.os

import fake.Clock
import fake.Phone
import fake.Queue

object Build { object VERSION { const val SDK_INT = 34 }; object VERSION_CODES { const val O = 26; const val S = 31; const val TIRAMISU = 33; const val UPSIDE_DOWN_CAKE = 34 }
    const val FINGERPRINT = "fake"; const val MANUFACTURER = "OnePlus"; const val BRAND = "OnePlus"; const val MODEL = "fake" }
interface IBinder
open class Bundle { private val m = HashMap<String, Any?>(); fun getString(k: String) = m[k] as? String; fun putString(k: String, v: String?) { m[k] = v }; fun getCharSequence(k: String) = m[k] as? CharSequence; fun getBoolean(k: String, d: Boolean = false) = d }
class Looper { companion object { private val main = Looper(); @JvmStatic fun getMainLooper() = main; @JvmStatic fun myLooper() = main } }
class Handler(l: Looper = Looper.getMainLooper()) {
    private val jobs = ArrayList<Pair<Runnable, Queue.Job>>()
    fun post(r: Runnable) = postDelayed(r, 0)
    fun postDelayed(r: Runnable, ms: Long): Boolean { lateinit var j: Queue.Job; j = Queue.post(Clock.ms + ms) { jobs.removeAll { it.second === j }; r.run() }; jobs += r to j; return true }
    fun removeCallbacks(r: Runnable) { jobs.filter { it.first === r }.forEach { it.second.off = true }; jobs.removeAll { it.first === r } }
    fun removeCallbacksAndMessages(o: Any?) { jobs.forEach { it.second.off = true }; jobs.clear() }
}
object SystemClock { @JvmStatic fun elapsedRealtime() = Clock.ms - fake.Phone.bootAt; @JvmStatic fun uptimeMillis() = Clock.ms - fake.Phone.bootAt }
object Process { @JvmStatic fun myUid() = 1; @JvmStatic fun myPid() = 1 }
class PowerManager {
    val isInteractive get() = Phone.screenOn
    fun isIgnoringBatteryOptimizations(p: String) = Phone.batteryFree
    val isPowerSaveMode get() = Phone.powerSave
    inner class WakeLock { val isHeld = false; fun setReferenceCounted(b: Boolean) {}; fun acquire(ms: Long) { Phone.log("wakelock") }; fun acquire() {}; fun release() {} }
    fun newWakeLock(f: Int, t: String) = WakeLock()
    companion object { const val PARTIAL_WAKE_LOCK = 1; const val SCREEN_BRIGHT_WAKE_LOCK = 2; const val ACQUIRE_CAUSES_WAKEUP = 4 }
}
class UserManager { val isUserUnlocked get() = Phone.unlockedOnce }
class BatteryManager { fun getIntProperty(p: Int) = Phone.battery; val isCharging get() = Phone.charging
    companion object { const val BATTERY_PROPERTY_CAPACITY = 4; const val EXTRA_LEVEL = "level"; const val EXTRA_SCALE = "scale"; const val EXTRA_PLUGGED = "plugged"; const val EXTRA_STATUS = "status"; const val BATTERY_STATUS_CHARGING = 2; const val BATTERY_STATUS_FULL = 5 } }
class CancellationSignal { fun cancel() {} }
class VibrationEffect { companion object { const val DEFAULT_AMPLITUDE = -1; fun createOneShot(ms: Long, a: Int) = VibrationEffect() } }
open class Vibrator { fun vibrate(o: Any?) { Phone.log("buzz") }; fun hasVibrator() = true }
