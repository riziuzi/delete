package com.riziuzi.bamboo.focus

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.riziuzi.bamboo.R
import com.riziuzi.bamboo.core.BlockStatus
import com.riziuzi.bamboo.core.Rules
import com.riziuzi.bamboo.data.ActiveRow
import com.riziuzi.bamboo.data.BlockRow
import com.riziuzi.bamboo.ui.MainActivity

/** The calm, ongoing focus notification and the short result note when a block ends. */
object Notifications {
    const val FOCUS_ID = 41
    private const val RESULT_ID = 42
    private const val CH_FOCUS = "focus"
    private const val CH_RESULT = "results"

    fun ensureChannels(ctx: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CH_FOCUS, "Focus block", NotificationManager.IMPORTANCE_LOW).apply {
                description = "The running focus block and its next voice check."
                setShowBadge(false)
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_RESULT, "Block results", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "How a focus block ended."
            }
        )
    }

    private fun openApp(ctx: Context): PendingIntent = PendingIntent.getActivity(
        ctx, 1, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun stopAction(ctx: Context): PendingIntent = PendingIntent.getService(
        ctx, 2, Intent(ctx, FocusService::class.java).setAction(FocusService.ACTION_STOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    fun focus(ctx: Context, block: BlockRow?, active: ActiveRow?, listening: Boolean, paused: FocusEngine.Pause? = null): Notification {
        ensureChannels(ctx)
        val b = NotificationCompat.Builder(ctx, CH_FOCUS)
            .setSmallIcon(R.drawable.ic_stat_bamboo)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openApp(ctx))
        if (block == null || active == null) {
            return b.setContentTitle("Focus block").setContentText("Getting ready…").build()
        }
        val session = active.sessionIndex + 1
        val title = "Session $session of ${block.targetSessions}"
        if (listening) {
            val pop = PendingIntent.getActivity(
                ctx, 6, com.riziuzi.bamboo.ui.CheckInActivity.timed(ctx, block.clientEventId, active.sessionIndex),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            b.setContentTitle(title).setContentText("Check-in: tap to answer which subject you worked on").setContentIntent(pop)
        } else if (paused != null) {
            b.setContentTitle("Paused · $title").setContentText("Carries on by itself in ${FocusEngine.PAUSE_LIMIT_MS / 60_000} minutes").setShowWhen(false)
        } else {
            b.setContentTitle(title)
                .setContentText("Voice check when this session ends")
                .setWhen(active.sessionEndsAtUtc)
                .setUsesChronometer(true)
                .setShowWhen(true)
            if (Build.VERSION.SDK_INT >= 24) b.setChronometerCountDown(true)
        }
        b.addAction(0, "End block", stopAction(ctx))
        return b.build()
    }

    fun update(ctx: Context, n: Notification) {
        ctx.getSystemService(NotificationManager::class.java).notify(FOCUS_ID, n)
    }

    fun resultText(block: BlockRow): Pair<String, String> {
        if (block.blockType == "SLEEP_WAKE") {
            val breaches = block.lockBreachCount
            val picked = if (breaches == 0) "The phone stayed down all night." else "The phone was picked up $breaches time${if (breaches == 1) "" else "s"}."
            return when (block.endReason) {
                "PUSHUPS_DONE" -> "Good morning" to "Up ${delayText(block.wakeDelaySeconds ?: 0)} after the alarm. $picked"
                "ALARM_TIMEOUT" -> "The alarm went unanswered" to "It rang for ${Rules.RING_LIMIT_MINUTES} minutes without the push-ups."
                "BLOCK_RUNNING" -> "Planned sleep skipped" to "Another block was still running at its time."
                else -> "Sleep ended early" to "The wake-up alarm was cancelled. $picked"
            }
        }
        val done = block.completedSessions
        val target = block.targetSessions
        val coins = done * Rules.COINS_PER_SESSION
        if (block.endReason == "BLOCK_RUNNING") return "Planned focus skipped" to "Another block was still running at its time."
        val title = when (block.status) {
            BlockStatus.COMPLETED.name -> "Block complete · $done of $target sessions"
            BlockStatus.PARTIAL.name -> "Block stopped at $done of $target sessions"
            else -> "Block stopped before the first check"
        }
        val text = when (block.endReason) {
            "NO_VOICE_REPLY" -> "No answer came at the voice check. +$coins coins for the sessions done."
            "STOPPED_BY_STUDENT" -> "You ended the block. +$coins coins for the sessions done."
            "APP_STOPPED" -> "The phone stopped Bamboo before a check. +$coins coins for the sessions done."
            else -> "Well done. +$coins coins."
        }
        return title to text
    }

    fun delayText(seconds: Int): String = when {
        seconds < 60 -> "$seconds s"
        seconds < 3600 -> "${seconds / 60} min ${seconds % 60} s"
        else -> "${seconds / 3600} h ${(seconds % 3600) / 60} min"
    }

    fun showResult(ctx: Context, block: BlockRow) {
        ensureChannels(ctx)
        val (title, text) = resultText(block)
        val n = NotificationCompat.Builder(ctx, CH_RESULT)
            .setSmallIcon(R.drawable.ic_stat_bamboo)
            .setContentTitle(title)
            .setContentText(text)
            .setAutoCancel(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openApp(ctx))
            .build()
        runCatching { ctx.getSystemService(NotificationManager::class.java).notify(RESULT_ID, n) }
    }
}
