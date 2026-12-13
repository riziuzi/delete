package com.riziuzi.utho.alarm

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.riziuzi.utho.core.t
import com.riziuzi.utho.data.Plan
import com.riziuzi.utho.data.PlanBlock
import com.riziuzi.utho.data.Prefs
import com.riziuzi.utho.data.Store
import com.riziuzi.utho.ui.MainActivity
import com.riziuzi.utho.ui.beginStudy
import com.riziuzi.utho.ui.endStudy
import java.time.Instant
import java.time.format.DateTimeFormatter

/**
 * Study plan: inside a block, the timer starts by itself once the phone is put down (screen off).
 * If the phone is in use when the block starts, Utho looks again every 2 minutes until the block ends.
 * No sensors and nothing running in between: one alarm at a time.
 */
object AutoStart {
    private const val RECHECK_MS = 2 * 60_000L

    /** [done] is called when finished (the motion reading takes a moment); the receiver waits for it. */
    fun onAlarm(ctx: Context, now: Long = System.currentTimeMillis(), done: () -> Unit = {}) {
        val prefs = Prefs(ctx)
        if (!prefs.planAutoStart) return done()
        val block = Plan.blockAt(Plan.blocks(ctx), now)
        val store = Store.get(ctx)
        if (block == null || store.activeSession() != null || now < prefs.planSkipUntil || !prefs.setupDone) {
            AlarmScheduler.schedulePlan(ctx)
            return done()
        }
        fun lookAgain() {
            val end = Plan.blockEndMs(block, now)
            if (now + RECHECK_MS < end) AlarmScheduler.schedulePlan(ctx, now + RECHECK_MS) else AlarmScheduler.schedulePlan(ctx)
        }
        val screenOn = ctx.getSystemService(PowerManager::class.java)?.isInteractive == true
        if (screenOn) {
            lookAgain()
            return done()
        }
        if (!prefs.trackStill) {
            start(ctx, block, now)
            AlarmScheduler.schedulePlan(ctx)
            return done()
        }
        // Screen off: is the phone lying still (face down or on a stand), not in a pocket or a bag?
        com.riziuzi.utho.data.Motion.sample(ctx) { r ->
            runCatching {
                if (!r.ok || r.still) {
                    start(ctx, block, now, faceDown = r.ok && r.faceDown)
                    AlarmScheduler.schedulePlan(ctx)
                } else {
                    lookAgain()
                }
            }
            done()
        }
    }

    private fun start(ctx: Context, block: PlanBlock, now: Long, faceDown: Boolean = false) {
        val subject = block.subject.ifBlank { com.riziuzi.utho.data.Store.get(ctx).sessions.lastOrNull()?.subject ?: Prefs(ctx).subjects.firstOrNull() ?: "Study" }
        beginStudy(ctx, subject)
        val s = Store.get(ctx).activeSession() ?: return
        Store.get(ctx).setSessionSource(s.id, "plan")
        val lang = Prefs(ctx).lang
        val fmt = DateTimeFormatter.ofPattern("h:mm")
        fun clock(min: Int) = java.time.LocalTime.of(min / 60, min % 60).format(fmt)
        val at = Instant.ofEpochMilli(now).atZone(com.riziuzi.utho.data.Summaries.zone).toLocalTime().format(fmt)
        val undo = PendingIntent.getBroadcast(
            ctx, 9, Intent(ctx, AlarmReceiver::class.java).setAction(AlarmScheduler.ACTION_PLAN_UNDO),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val change = Notifications.activityPending(
            ctx, Notifications.ID_AUTOSTART,
            Intent(ctx, MainActivity::class.java).putExtra(MainActivity.EXTRA_OPEN, MainActivity.OPEN_STUDY)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        )
        val text = lang.t(
            (if (faceDown) "The phone went face down at $at" else "The phone went still on your desk at $at") +
                ", inside your $subject block (${clock(block.startMin)} to ${clock(block.endMin)}).",
            (if (faceDown) "Phone $at par ulta rakha gaya" else "Phone $at par desk par ruk gaya") +
                ", aapke $subject block (${clock(block.startMin)} se ${clock(block.endMin)}) mein.",
        )
        val n = NotificationCompat.Builder(ctx, Notifications.CH_SESSION)
            .setSmallIcon(android.R.drawable.ic_menu_recent_history)
            .setContentTitle(lang.t("Started $subject by itself", "$subject apne aap shuru"))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .addAction(0, lang.t("Not studying", "Nahi padh raha"), undo)
            .addAction(0, lang.t("Change subject", "Subject badlein"), change)
            .setContentIntent(change)
            .setAutoCancel(true)
            .setSilent(true)
            .build()
        Notifications.post(ctx, Notifications.ID_AUTOSTART, n)
    }

    /** "Not studying": remove the session it started and don't try again in this block. */
    fun undo(ctx: Context, now: Long = System.currentTimeMillis()) {
        val store = Store.get(ctx)
        val s = store.activeSession()
        if (s != null && s.source == "plan") {
            endStudy(ctx)
            store.deleteSession(s.id)
        }
        Plan.blockAt(Plan.blocks(ctx), now)?.let { Prefs(ctx).planSkipUntil = Plan.blockEndMs(it, now) }
        Notifications.cancel(ctx, Notifications.ID_AUTOSTART)
        AlarmScheduler.schedulePlan(ctx)
    }
}
