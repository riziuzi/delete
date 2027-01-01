@file:Suppress("UNUSED_PARAMETER", "unused", "MemberVisibilityCanBePrivate")
package com.riziuzi.bamboo.sleep

import android.content.Context
import android.content.Intent
import fake.Phone
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** The alarm's sounds: what would be heard is written down ("sound:alarm", "sound:whisper", "sound:quiet", "sound:off"). */
class Sounds(ctx: Context) {
    var joinMs = 30_000L
    private val main = android.os.Handler()
    companion object { var now = "off"; fun set(s: String) { if (now != s) { now = s; Phone.log("sound:$s") } } }
    private var hushed = false
    fun startWake() { set(if (hushed) "whisper" else "alarm") }
    fun hush() { hushed = true; if (now == "alarm") set("whisper") }
    fun unhush() { hushed = false; if (now == "whisper") set("alarm") }
    fun dim(v: Float) { if (v <= 0f) set("silent") else if (now == "silent") set("alarm") }
    fun call(on: Boolean) { Phone.log("sound:call:$on") }
    fun quietMinute(ms: Long, over: () -> Unit) { main.removeCallbacksAndMessages(null); set("quiet"); main.postDelayed({ over() }, ms.coerceAtLeast(1_000)) }
    fun resumeWake() { main.removeCallbacksAndMessages(null); set("alarm") }
    fun stopWake() { main.removeCallbacksAndMessages(null); hushed = false; set("off") }
    fun release() { stopWake() }
}

object TestAlarm {
    data class State(val soft: Boolean = false)
    internal val flow = MutableStateFlow<State?>(null)
    val state: StateFlow<State?> get() = flow
    fun pushups(c: Context) = 3
    fun stop(c: Context) { flow.value = null }
    fun morning(c: Context, inMs: Long = 0) { Phone.log("test:morning") }
    internal fun restart(c: Context) {}
}
object LockedWake {
    const val LATE_MS = 60 * 60_000L
    var at = 0L
    fun keep(c: Context, t: Long) { at = t }
    fun clear(c: Context) { at = 0L }
    fun at(c: Context) = at
    fun rang(c: Context) = false
    fun handOver(c: Context) {}
    fun unlocked(c: Context) = Phone.unlockedOnce
}
class LaterActivity : android.app.Activity() { companion object { fun intent(c: Context, test: Boolean = false) = Intent(c, LaterActivity::class.java).putExtra("test", test) } }
