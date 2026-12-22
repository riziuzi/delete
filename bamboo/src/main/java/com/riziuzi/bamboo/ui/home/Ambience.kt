package com.riziuzi.bamboo.ui.home

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import com.riziuzi.bamboo.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * The home's settings (B3, F5): how the day is drawn (the lantern arc or the Saturn ring), and the focus sound
 * (off by default). Kept in the "ui" preferences and shared as a flow, so the home follows a change at once.
 */
object HomeSettings {
    enum class DayView(val label: String) { ARC("Lantern arc"), RING("Saturn ring") }

    /** Round 7: "Bamboo wind" was taken out; a wind from the round-7 sounds page joins once one is picked. */
    enum class Sound(val label: String) { RAIN("Soft rain") }

    data class State(val dayView: DayView, val soundOn: Boolean, val sound: Sound)

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("ui", Context.MODE_PRIVATE)
    private val flow = MutableStateFlow<State?>(null)

    fun state(ctx: Context): StateFlow<State?> {
        if (flow.value == null) flow.value = read(ctx)
        return flow
    }

    fun now(ctx: Context): State = state(ctx).value ?: read(ctx)

    private fun read(ctx: Context): State {
        val p = prefs(ctx)
        return State(
            dayView = runCatching { DayView.valueOf(p.getString("dayView", null) ?: "") }.getOrDefault(DayView.ARC),
            soundOn = p.getBoolean("soundOn", false),
            sound = runCatching { Sound.valueOf(p.getString("sound", null) ?: "") }.getOrDefault(Sound.RAIN),
        )
    }

    fun setDayView(ctx: Context, v: DayView) {
        prefs(ctx).edit().putString("dayView", v.name).apply()
        flow.value = now(ctx).copy(dayView = v)
    }

    fun setSoundOn(ctx: Context, on: Boolean) {
        prefs(ctx).edit().putBoolean("soundOn", on).apply()
        flow.value = now(ctx).copy(soundOn = on)
    }

    fun setSound(ctx: Context, s: Sound) {
        prefs(ctx).edit().putString("sound", s.name).apply()
        flow.value = now(ctx).copy(sound = s)
    }

    /** Long-press on the sound button: the next sound, and it plays. */
    fun nextSound(ctx: Context): Sound {
        val all = Sound.entries
        val next = all[(now(ctx).sound.ordinal + 1) % all.size]
        setSound(ctx, next)
        setSoundOn(ctx, true)
        return next
    }
}

/** A quiet loop under a focus block. One player at a time; it fades in. */
object Ambience {
    private var player: MediaPlayer? = null
    private var playing: HomeSettings.Sound? = null

    private fun res(s: HomeSettings.Sound) = when (s) {
        HomeSettings.Sound.RAIN -> R.raw.focus_rain
    }

    fun play(ctx: Context, s: HomeSettings.Sound) {
        if (playing == s && player != null) return
        stop()
        val attrs = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
        val am = ctx.getSystemService(android.media.AudioManager::class.java)
        val mp = runCatching { MediaPlayer.create(ctx.applicationContext, res(s), attrs, am.generateAudioSessionId()) }.getOrNull() ?: return
        mp.isLooping = true
        mp.setVolume(0.45f, 0.45f)
        runCatching { mp.start() }.onFailure { mp.release(); return }
        player = mp
        playing = s
    }

    fun stop() {
        player?.let { runCatching { it.stop() }; it.release() }
        player = null
        playing = null
    }
}
