package com.riziuzi.bamboo.focus

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.riziuzi.bamboo.R
import com.riziuzi.bamboo.ui.CheckInActivity
import com.riziuzi.bamboo.voice.VoiceLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * Utho's check-in, used for Bamboo's 30-minute voice check: when a session ends, a pop-up opens by itself (also
 * over the lock screen, turning the screen on), plays the soft bowl sound when the mic is really listening, shows
 * the words as they are heard, and saves the subject and mood. Saying nothing ends the block (handbook Ch 2).
 */
object CheckIns {
    /** Extra time for the screen to wake and the pop-up to open before an unseen check-in counts as unanswered. */
    const val GRACE_MS = 90_000L
    private const val NOTIF_ID = 43
    private const val CHANNEL = "checkin"

    /** Writes that must finish even when the pop-up closes right after. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** "blockId#index" of the check-in whose pop-up is on screen; from then on the pop-up decides. */
    @Volatile var shownKey: String? = null

    fun key(blockId: String, index: Int) = "$blockId#$index"

    private fun ensureChannel(ctx: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        ctx.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "Voice check-ins", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Opens the check-in when a 30-minute session ends. Silent: the check-in plays its own soft sound."
                setSound(null, null)
                enableVibration(false)
            },
        )
    }

    /**
     * Shows the pop-up. Over the lock screen (or with the screen off) Android opens it from the full-screen
     * notification; while the phone is in use Android shows a banner, and the pop-up opens directly where allowed.
     */
    fun open(ctx: Context, blockId: String, index: Int, sessions: Int) {
        ensureChannel(ctx)
        val intent = CheckInActivity.timed(ctx, blockId, index)
        val pi = PendingIntent.getActivity(
            ctx, NOTIF_ID, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_bamboo)
            .setContentTitle("Check-in · session ${index + 1} of $sessions")
            .setContentText("Which subject or activity did you work on?")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setFullScreenIntent(pi, true)
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        runCatching { ctx.getSystemService(NotificationManager::class.java).notify(NOTIF_ID, n) }
        runCatching { ctx.startActivity(intent) }.onFailure { VoiceLog.add("checkin:direct-open-failed:${it.javaClass.simpleName}") }
    }

    fun cancel(ctx: Context) {
        runCatching { ctx.getSystemService(NotificationManager::class.java).cancel(NOTIF_ID) }
    }

    /** Opens the check-in that is waiting now (from the notification or the grove screen). */
    fun reopen(ctx: Context, blockId: String, index: Int) {
        runCatching { ctx.startActivity(CheckInActivity.timed(ctx, blockId, index)) }
    }
}
