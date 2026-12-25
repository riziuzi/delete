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
import com.riziuzi.bamboo.ui.Pal

/** The calm, ongoing focus notification and the short result note when a block ends. */
object Notifications {
    const val FOCUS_ID = 41
    private const val CH_FOCUS = "focus"

    fun ensureChannels(ctx: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CH_FOCUS, "Focus block", NotificationManager.IMPORTANCE_LOW).apply {
                description = "The running focus block and its next voice check."
                setShowBadge(false)
            }
        )
        runCatching { nm.deleteNotificationChannel("results") }
    }

    private fun openApp(ctx: Context): PendingIntent = PendingIntent.getActivity(
        ctx, 1, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /**
     * The focus notification. Folded: the time left to the next check-in, the mic, the camera with a green or red dot
     * for what it last saw, a thin bar for the sessions done, and Kon, the lantern friend of focus, reading beside it. Opened: the same, bigger, with
     * the block's name and one line. The block is ended from the app; only a pause has a button ("Go on").
     */
    fun focus(ctx: Context, block: BlockRow?, active: ActiveRow?, listening: Boolean, paused: FocusEngine.Pause? = null, name: String? = null): Notification {
        ensureChannels(ctx)
        val b = NotificationCompat.Builder(ctx, CH_FOCUS)
            .setGroup("focus")
            .setSmallIcon(R.drawable.ic_stat_bamboo)
            .setColor(0xFF2BA379.toInt())
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openApp(ctx))
            .setShowWhen(false)
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
        val small = android.widget.RemoteViews(ctx.packageName, R.layout.notif_focus)
        val big = android.widget.RemoteViews(ctx.packageName, R.layout.notif_focus_big)
        val both = listOf(small, big)
        fun view(id: Int, on: Boolean, v: android.widget.RemoteViews) = v.setViewVisibility(id, if (on) android.view.View.VISIBLE else android.view.View.GONE)
        fun still(t: String) = both.forEach { view(R.id.n_time, false, it); view(R.id.n_still, true, it); it.setTextViewText(R.id.n_still, t) }
        val pal = if (listening) Pal.KON_LOOK else if (paused != null) Pal.KON_TEA else Pal.KON_READ
        val face = com.riziuzi.bamboo.notify.Notes.face(ctx, pal)
        both.forEach { view(R.id.n_pal, face != null, it); if (face != null) it.setImageViewBitmap(R.id.n_pal, face) }
        val camOn = block != null && com.riziuzi.bamboo.desk.DeskCheck.blockId(ctx) == block.clientEventId
        view(R.id.n_cam, camOn, small)
        val last = if (camOn) com.riziuzi.bamboo.desk.DeskCheck.log(ctx).lastOrNull()?.result else null
        view(R.id.n_dot, last != null, small)
        small.setImageViewResource(R.id.n_dot, if (last == "yes") R.drawable.n_dot_green else R.drawable.n_dot_red)
        big.setTextViewText(R.id.n_name, name ?: block?.title?.takeIf { it.isNotBlank() } ?: "Focus")
        big.setTextViewText(R.id.n_line, when { listening -> "Tap me, then say what you did."; paused != null -> "It goes on by itself in 10 minutes."; else -> "Then I ask you. No need to touch me." })
        if (block == null || active == null) {
            still("···")
            both.forEach { it.setProgressBar(R.id.n_bar, 1000, 0, false) }
            return b.setCustomContentView(small).setCustomBigContentView(big).build()
        }
        val done = (1000L * active.sessionIndex / block.targetSessions.coerceAtLeast(1)).toInt()
        both.forEach { it.setProgressBar(R.id.n_bar, 1000, done, false) }
        if (listening) {
            val pop = PendingIntent.getActivity(
                ctx, 6, com.riziuzi.bamboo.ui.CheckInActivity.timed(ctx, block.clientEventId, active.sessionIndex),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            small.setImageViewResource(R.id.n_lead, R.drawable.ic_n_mic)
            still("···")
            b.setContentIntent(pop)
        } else if (paused != null) {
            small.setImageViewResource(R.id.n_lead, R.drawable.ic_n_pause)
            val left = (paused.leftMs.coerceAtLeast(0) / 1000).toInt()
            still("%d:%02d".format(left / 60, left % 60))
            b.addAction(0, "Go on", PendingIntent.getService(ctx, 7, Intent(ctx, FocusService::class.java).setAction(FocusService.ACTION_RESUME), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
        } else {
            val base = android.os.SystemClock.elapsedRealtime() + (active.sessionEndsAtUtc - System.currentTimeMillis())
            both.forEach { it.setChronometer(R.id.n_time, base, null, true); it.setChronometerCountDown(R.id.n_time, true) }
        }
        return b.setCustomContentView(small).setCustomBigContentView(big).build()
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

    /** A block or a sleep is over: the friends' note says how ([com.riziuzi.bamboo.notify.Notes]). */
    fun showResult(ctx: Context, block: BlockRow) = com.riziuzi.bamboo.notify.Notes.ended(ctx, block)
}
