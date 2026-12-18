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

    /**
     * Round 3: the focus notification is symbols only. ⏱ and the time left (a countdown chronometer), the mic,
     * the camera with a green or red dot for what it last saw, and a thin bar for the sessions done. No buttons:
     * the block is ended from the app.
     */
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
            .setShowWhen(false)
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
        val v = android.widget.RemoteViews(ctx.packageName, R.layout.notif_focus)
        val camOn = block != null && com.riziuzi.bamboo.desk.DeskCheck.blockId(ctx) == block.clientEventId
        v.setViewVisibility(R.id.n_cam, if (camOn) android.view.View.VISIBLE else android.view.View.GONE)
        val last = if (camOn) com.riziuzi.bamboo.desk.DeskCheck.log(ctx).lastOrNull()?.result else null
        v.setViewVisibility(R.id.n_dot, if (last == null) android.view.View.GONE else android.view.View.VISIBLE)
        v.setImageViewResource(R.id.n_dot, if (last == "yes") R.drawable.n_dot_green else R.drawable.n_dot_red)
        if (block == null || active == null) {
            v.setViewVisibility(R.id.n_time, android.view.View.GONE)
            v.setViewVisibility(R.id.n_still, android.view.View.VISIBLE)
            v.setTextViewText(R.id.n_still, "···")
            v.setProgressBar(R.id.n_bar, 1000, 0, false)
            return b.setCustomContentView(v).build()
        }
        val done = (1000L * active.sessionIndex / block.targetSessions.coerceAtLeast(1)).toInt()
        v.setProgressBar(R.id.n_bar, 1000, done, false)
        if (listening) {
            val pop = PendingIntent.getActivity(
                ctx, 6, com.riziuzi.bamboo.ui.CheckInActivity.timed(ctx, block.clientEventId, active.sessionIndex),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            v.setImageViewResource(R.id.n_lead, R.drawable.ic_n_mic)
            v.setViewVisibility(R.id.n_time, android.view.View.GONE)
            v.setViewVisibility(R.id.n_still, android.view.View.VISIBLE)
            v.setTextViewText(R.id.n_still, "···")
            b.setContentIntent(pop)
        } else if (paused != null) {
            v.setImageViewResource(R.id.n_lead, R.drawable.ic_n_pause)
            v.setViewVisibility(R.id.n_time, android.view.View.GONE)
            v.setViewVisibility(R.id.n_still, android.view.View.VISIBLE)
            val left = (paused.leftMs.coerceAtLeast(0) / 1000).toInt()
            v.setTextViewText(R.id.n_still, "%d:%02d".format(left / 60, left % 60))
        } else {
            val base = android.os.SystemClock.elapsedRealtime() + (active.sessionEndsAtUtc - System.currentTimeMillis())
            v.setChronometer(R.id.n_time, base, null, true)
            if (Build.VERSION.SDK_INT >= 24) v.setChronometerCountDown(R.id.n_time, true)
        }
        return b.setCustomContentView(v).build()
    }

    fun update(ctx: Context, n: Notification) {
        ctx.getSystemService(NotificationManager::class.java).notify(FOCUS_ID, n)
    }

    private const val RESULTS_AS_NOTIFICATIONS = false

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

    /**
     * Round 3: block results are no longer notifications (only the focus one, the check-in and the night check
     * are). The result shows in the app instead, as the lantern lit, dim or red on the arc.
     */
    @Suppress("UNUSED_PARAMETER")
    fun showResult(ctx: Context, block: BlockRow) {
        if (!RESULTS_AS_NOTIFICATIONS) return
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
