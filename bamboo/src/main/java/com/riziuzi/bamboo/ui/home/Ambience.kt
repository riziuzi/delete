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

    /**
     * Round 10: ten soft real recordings (Freesound, CC0) in place of the code-made rain that hissed. The wind is the
     * round-7 pick with the hiss taken out; it is the default.
     */
    enum class Sound(val label: String, val res: Int) {
        WIND("Wind in the trees", R.raw.focus_wind_soft),
        YURT("Rain on a cloth roof", R.raw.focus_yurt_rain),
        WINDOW("Rain through a window", R.raw.focus_window_rain),
        RAIN("Soft rain", R.raw.focus_soft_rain),
        GLASS("Rain on glass", R.raw.focus_greenhouse),
        LAKE("Small waves on a lake", R.raw.focus_lake),
        BROOK("A small brook", R.raw.focus_brook),
        FAR_WATER("Water in the distance", R.raw.focus_far_water),
        FOREST("A quiet forest", R.raw.focus_forest),
        CRICKETS("Crickets at night", R.raw.focus_crickets),
    }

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
            // A new key: the old "sound" held RAIN only because it was the one choice, so everyone starts on the wind.
            sound = runCatching { Sound.valueOf(p.getString("focusSound", null) ?: "") }.getOrDefault(Sound.WIND),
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
        prefs(ctx).edit().putString("focusSound", s.name).apply()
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

    private val main = android.os.Handler(android.os.Looper.getMainLooper())
    private val tasteEnd = Runnable { if (tasting) stop() }
    private var tasting = false

    private fun res(s: HomeSettings.Sound) = s.res

    /**
     * A tap on a sound in Settings: it plays so you can hear it. During a focus block it simply becomes the sound;
     * otherwise it plays for a few seconds and stops.
     */
    fun taste(ctx: Context, s: HomeSettings.Sound) {
        val focus = player != null && !tasting
        play(ctx, s)
        main.removeCallbacks(tasteEnd)
        if (!focus) {
            tasting = true
            main.postDelayed(tasteEnd, TASTE_MS)
        }
    }

    /** Leaving Settings ends a taste at once (a focus block's sound keeps playing). */
    fun endTaste() {
        main.removeCallbacks(tasteEnd)
        if (tasting) stop()
    }

    fun play(ctx: Context, s: HomeSettings.Sound) {
        if (playing == s && player != null) { tasting = false; return }
        stop()
        val attrs = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
        val am = ctx.getSystemService(android.media.AudioManager::class.java)
        val mp = runCatching { MediaPlayer.create(ctx.applicationContext, res(s), attrs, am.generateAudioSessionId()) }.getOrNull() ?: return
        mp.isLooping = true
        // The recordings are already soft (about -32 dB, against -18 for the old rain), so they play a little louder.
        mp.setVolume(VOLUME, VOLUME)
        runCatching { mp.start() }.onFailure { mp.release(); return }
        player = mp
        playing = s
    }

    fun stop() {
        main.removeCallbacks(tasteEnd)
        tasting = false
        player?.let { runCatching { it.stop() }; it.release() }
        player = null
        playing = null
    }

    private const val TASTE_MS = 6000L
    private const val VOLUME = 0.6f
}
