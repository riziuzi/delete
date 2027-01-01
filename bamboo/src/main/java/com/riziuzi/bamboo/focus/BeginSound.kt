package com.riziuzi.bamboo.focus

import android.content.Context
import android.media.AudioManager
import android.os.VibrationEffect
import android.os.Vibrator
import com.riziuzi.bamboo.core.BlockType
import com.riziuzi.bamboo.core.Worked
import com.riziuzi.bamboo.data.BambooDb
import com.riziuzi.bamboo.phone.Quiet
import com.riziuzi.bamboo.sleep.AlarmLoud
import com.riziuzi.bamboo.ui.UiSounds
import com.riziuzi.bamboo.voice.VoiceLog
import com.riziuzi.bamboo.web.Choices
import kotlinx.coroutines.flow.first
import java.time.LocalDate

/**
 * One short, soft sound when a study block begins, by the plan or by hand. On a silent phone one short buzz in its place.
 * Nothing in a call, and nothing while the student has switched on Do Not Disturb. A block that follows another one
 * without a break begins without it: a check-in was answered a moment before.
 */
object BeginSound {
    /** The switch in Settings: on from the start. */
    const val KEY = "startsound"

    /** Bamboo's own Do Not Disturb waits for the end of the sound. */
    const val LASTS_MS = 3_500L
    @Volatile private var until = 0L

    /** So long the sound still plays. */
    fun left(now: Long = System.currentTimeMillis()): Long = (until - now).takeIf { it in 0..LASTS_MS } ?: 0L

    /** What is heard: "sound", "buzz" or nothing. Pure, so that each case can be tested. */
    fun kind(on: Boolean, ringer: Int, call: Boolean, silent: Boolean, follows: Boolean): String? = when {
        !on || call || silent || follows -> null
        ringer == AudioManager.RINGER_MODE_NORMAL -> "sound"
        else -> "buzz"
    }

    /** Right before the block starts its service, which switches Do Not Disturb on. */
    suspend fun play(ctx: Context, now: Long = System.currentTimeMillis()) {
        val am = ctx.getSystemService(AudioManager::class.java)
        val follows = BambooDb.get(ctx).dao().blocksSince(LocalDate.now().minusDays(1).toString()).first()
            .any { it.blockType == BlockType.FOCUS.name && !FocusEngine.isTest(ctx, it.clientEventId) && it.endReason == "ALL_SESSIONS_DONE" && now - (it.endedAtUtc ?: 0L) in 0..Worked.NEXT_MS }
        val k = runCatching { kind(Choices.on(ctx, KEY), am.ringerMode, AlarmLoud.calls(am), Quiet.silent(ctx), follows) }.getOrNull() ?: return
        VoiceLog.add("begin:$k")
        if (k == "sound") { until = now + LASTS_MS; UiSounds.start(ctx) }
        else runCatching { ctx.getSystemService(Vibrator::class.java).vibrate(VibrationEffect.createOneShot(180L, VibrationEffect.DEFAULT_AMPLITUDE)) }
    }
}
