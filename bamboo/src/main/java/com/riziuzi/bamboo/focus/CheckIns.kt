package com.riziuzi.bamboo.focus

import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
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

    /**
     * A new channel id: Android keeps an old channel's settings for good, so a phone that once had "checkin" at a
     * lower importance (or hidden on the lock screen) would never show the check-in there again.
     */
    private const val CHANNEL = "checkin_lock"
    private const val OLD_CHANNEL = "checkin"

    /** Writes that must finish even when the pop-up closes right after. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** "blockId#index" of the check-in whose pop-up is on screen; from then on the pop-up decides. */
    @Volatile var shownKey: String? = null

    /** When a check-in last woke the phone (that is not a pick-up). */
    @Volatile var openedAt = 0L

    fun key(blockId: String, index: Int) = "$blockId#$index"

    private fun ensureChannel(ctx: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        runCatching { nm.deleteNotificationChannel(OLD_CHANNEL) }
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Voice check-ins", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Opens the check-in when a 30-minute session ends, also on the lock screen. Silent: the check-in plays its own soft sound."
                setSound(null, null)
                enableVibration(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setBypassDnd(true)
            },
        )
    }

    /** Turns the screen on for a few seconds, so the pop-up opens over the lock screen instead of a dark banner. */
    @Suppress("DEPRECATION")
    private fun wakeScreen(ctx: Context) {
        runCatching {
            ctx.getSystemService(PowerManager::class.java)
                .newWakeLock(PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP, "bamboo:checkin")
                .apply { setReferenceCounted(false); acquire(10_000) }
        }.onFailure { VoiceLog.add("checkin:wake-failed:${it.javaClass.simpleName}") }
    }

    /** What the phone allows right now, for the voice log: locked, full-screen allowed, may open over other apps. */
    private fun state(ctx: Context): String {
        val locked = ctx.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true
        val fsi = if (Build.VERSION.SDK_INT >= 34) ctx.getSystemService(NotificationManager::class.java).canUseFullScreenIntent() else true
        val overlay = Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(ctx)
        return "locked=$locked fsi=$fsi overlay=$overlay"
    }

    /**
     * Shows the pop-up. Over the lock screen (or with the screen off) Android opens it from the full-screen
     * notification; while the phone is in use Android shows a banner, and the pop-up opens directly where allowed.
     */
    fun open(ctx: Context, blockId: String, index: Int, sessions: Int) {
        openedAt = System.currentTimeMillis()
        ensureChannel(ctx)
        VoiceLog.add("checkin:open ${state(ctx)}")
        wakeScreen(ctx)
        val intent = CheckInActivity.timed(ctx, blockId, index)
        val pi = PendingIntent.getActivity(
            ctx, NOTIF_ID, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = note(ctx)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setFullScreenIntent(pi, true)
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        runCatching { ctx.getSystemService(NotificationManager::class.java).notify(NOTIF_ID, n) }
        runCatching { ctx.startActivity(intent) }.onFailure { VoiceLog.add("checkin:direct-open-failed:${it.javaClass.simpleName}") }
    }

    private fun note(ctx: Context) = with(com.riziuzi.bamboo.notify.Notes) {
        NotificationCompat.Builder(ctx, CHANNEL).setSmallIcon(R.drawable.ic_stat_bamboo).setColor(0xFF2BA379.toInt())
            .setContentTitle("What did you do?").setContentText("Say it. I am listening.")
            .dressed(ctx, com.riziuzi.bamboo.ui.Pal.PAN_LOOK, null, "Say it. I am listening.")
    }

    /** The check-in's note as it looks, for Test › All notifications. */
    fun sample(ctx: Context): Notification { ensureChannel(ctx); return note(ctx).setAutoCancel(true).build() }

    fun cancel(ctx: Context) {
        runCatching { ctx.getSystemService(NotificationManager::class.java).cancel(NOTIF_ID) }
    }

    /** Opens the check-in that is waiting now (from the notification or the grove screen). */
    fun reopen(ctx: Context, blockId: String, index: Int) {
        runCatching { ctx.startActivity(CheckInActivity.timed(ctx, blockId, index)) }
    }
}
