package com.riziuzi.bamboo.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import com.riziuzi.bamboo.R

/**
 * Utho's two soft check-in sounds, used the same way: one when the mic actually starts listening, one when it
 * stops. Played as an alarm-type sound so they still play while media is muted (see [AudioGuard]), at a gentle
 * level. Round 7: five real recordings (CC0) to choose from; water drops are the default.
 */
object Earcons {
    const val DEFAULT = "water"
    private const val VOLUME = 0.45f

    private fun res(key: String, open: Boolean): Int? = when (key) {
        "water" -> if (open) R.raw.snd_water_open else R.raw.snd_water_close
        "bird" -> if (open) R.raw.snd_bird_open else R.raw.snd_bird_close
        "wood" -> if (open) R.raw.snd_wood_open else R.raw.snd_wood_close
        "flute" -> if (open) R.raw.snd_flute_open else R.raw.snd_flute_close
        "bowl" -> if (open) R.raw.snd_bowl_open else R.raw.snd_bowl_close
        else -> null
    }

    /** Plays the open or close sound of [key]; [then] runs when it has finished (or right away if silent). */
    fun play(ctx: Context, open: Boolean, key: String = DEFAULT, then: (() -> Unit)? = null) {
        val id = res(key, open)
        if (id == null) {
            then?.invoke()
            return
        }
        VoiceLog.add(if (open) "earcon:open" else "earcon:close")
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val am = ctx.getSystemService(AudioManager::class.java)
        val mp = runCatching { MediaPlayer.create(ctx.applicationContext, id, attrs, am.generateAudioSessionId()) }.getOrNull()
        if (mp == null) {
            then?.invoke()
            return
        }
        mp.setVolume(VOLUME, VOLUME)
        mp.setOnCompletionListener {
            it.release()
            then?.invoke()
        }
        runCatching { mp.start() }.onFailure {
            mp.release()
            then?.invoke()
        }
    }
}
