@file:Suppress("UNUSED_PARAMETER", "unused")
package com.riziuzi.bamboo.ui.home
import android.content.Context
object HomeSettings {
    enum class DayView(val label: String) { ARC("Lantern arc"), RING("Saturn ring") }
    enum class Sound(val label: String) { WIND("Wind in the trees"), RAIN("Soft rain") }
    data class State(val dayView: DayView, val soundOn: Boolean, val sound: Sound)
    private var s = State(DayView.ARC, false, Sound.WIND)
    fun now(c: Context) = s
    fun setDayView(c: Context, v: DayView) { s = s.copy(dayView = v) }
    fun setSoundOn(c: Context, b: Boolean) { s = s.copy(soundOn = b) }
    fun setSound(c: Context, v: Sound) { s = s.copy(sound = v) }
}
object Ambience { fun taste(c: Context, s: HomeSettings.Sound) {}; fun endTaste() {} }
