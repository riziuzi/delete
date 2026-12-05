package com.riziuzi.utho.alarm

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.riziuzi.utho.core.Review
import com.riziuzi.utho.core.t
import com.riziuzi.utho.data.Motion
import com.riziuzi.utho.data.Prefs
import com.riziuzi.utho.data.Store
import com.riziuzi.utho.data.Summaries
import com.riziuzi.utho.ui.beginStudy
import com.riziuzi.utho.ui.clockOf
import com.riziuzi.utho.ui.endStudy
import java.time.LocalDate

/** "Break 10 minute" said in a check-in: the timer stops now and Utho reminds you when the break is over. */
object Breaks {
    private const val REQ_OVER = 13
    private const val REQ_START = 14

    fun start(ctx: Context, minutes: Int, now: Long = System.currentTimeMillis()) {
        val store = Store.get(ctx)
        val s = store.activeSession() ?: return
        val subject = Review.lastTopic(s)
        endStudy(ctx)
        val p = Prefs(ctx)
        val until = now + minutes * 60_000L
        p.breakSubject = subject
        p.breakStartedMs = now
        p.breakUntil = until
        AlarmScheduler.quiet(ctx, AlarmScheduler.ACTION_BREAK_OVER, REQ_OVER, until)
        val lang = p.lang
        show(
            ctx,
            lang.t("Break till ${clockOf(ctx, until)}", "${clockOf(ctx, until)} tak break"),
            lang.t("The timer is stopped. Utho will remind you to start $subject again.", "Timer ruka hai. Utho $subject phir shuru karne ki yaad dilayega."),
            lang.t("Start now", "Abhi shuru"),
            silent = true,
        )
    }

    fun over(ctx: Context) {
        val p = Prefs(ctx)
        if (p.breakUntil <= 0 || Store.get(ctx).activeSession() != null) return clear(ctx)
        val lang = p.lang
        show(
            ctx,
            lang.t("Break over", "Break khatam"),
            lang.t("Start ${p.breakSubject} again?", "${p.breakSubject} phir shuru karein?"),
            lang.t("Start ${p.breakSubject}", "${p.breakSubject} shuru"),
            silent = false,
        )
    }

    fun startAgain(ctx: Context) {
        val p = Prefs(ctx)
        val subject = p.breakSubject.ifBlank { p.subjects.firstOrNull() ?: "General" }
        clear(ctx)
        if (Store.get(ctx).activeSession() == null) beginStudy(ctx, subject)
    }

    fun clear(ctx: Context) {
        val p = Prefs(ctx)
        p.breakUntil = 0
        AlarmScheduler.quiet(ctx, AlarmScheduler.ACTION_BREAK_OVER, REQ_OVER, null)
        Notifications.cancel(ctx, Notifications.ID_BREAK)
    }

    private fun show(ctx: Context, title: String, text: String, action: String, silent: Boolean) {
        val start = PendingIntent.getBroadcast(
            ctx, REQ_START, Intent(ctx, AlarmReceiver::class.java).setAction(AlarmScheduler.ACTION_BREAK_START),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(ctx, if (silent) Notifications.CH_SESSION else Notifications.CH_REMIND)
            .setSmallIcon(android.R.drawable.ic_menu_recent_history)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .addAction(0, action, start)
            .setSilent(silent)
            .setAutoCancel(true)
            .build()
        Notifications.post(ctx, Notifications.ID_BREAK, n)
    }
}

/**
 * A tip, at most once a day: a few minutes into study the phone lies face up (screen off, still).
 * Face down, a lit-up notification can't pull you away, and Utho can tell the phone is resting on the desk.
 */
object FaceUpTip {
    private const val REQ = 15
    const val AFTER_MS = 3 * 60_000L

    fun schedule(ctx: Context, startMs: Long) = AlarmScheduler.quiet(ctx, AlarmScheduler.ACTION_FACE_CHECK, REQ, startMs + AFTER_MS)

    fun cancel(ctx: Context) = AlarmScheduler.quiet(ctx, AlarmScheduler.ACTION_FACE_CHECK, REQ, null)

    fun onAlarm(ctx: Context, done: () -> Unit) {
        val p = Prefs(ctx)
        val s = Store.get(ctx).activeSession()
        val today = LocalDate.now(Summaries.zone).toEpochDay()
        val screenOff = ctx.getSystemService(PowerManager::class.java)?.isInteractive == false
        if (s == null || s.source == "stand" || p.deskSessionId == s.id || p.faceTipDay == today || !screenOff || !p.trackStill) return done()
        Motion.sample(ctx) { r ->
            runCatching {
                if (r.ok && r.still && r.faceUp) {
                    p.faceTipDay = today
                    val lang = p.lang
                    val text = lang.t(
                        "Turn it face down: notifications can't pull you away, and Utho knows the phone is resting on your desk.",
                        "Ulta rakh dein: notification dhyan nahi bhatkayenge, aur Utho ko pata rahega phone desk par rakha hai.",
                    )
                    val n = NotificationCompat.Builder(ctx, Notifications.CH_SESSION)
                        .setSmallIcon(android.R.drawable.ic_menu_rotate)
                        .setContentTitle(lang.t("Phone is face up", "Phone seedha pada hai"))
                        .setContentText(text)
                        .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                        .setSilent(true)
                        .setAutoCancel(true)
                        .setTimeoutAfter(10 * 60_000L)
                        .build()
                    Notifications.post(ctx, Notifications.ID_FACE_TIP, n)
                }
            }
            done()
        }
    }
}
