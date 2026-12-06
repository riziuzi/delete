package com.riziuzi.utho.alarm

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.riziuzi.utho.core.Questions
import com.riziuzi.utho.core.t
import com.riziuzi.utho.data.PhoneUse
import com.riziuzi.utho.data.Prefs
import com.riziuzi.utho.data.Store
import com.riziuzi.utho.ui.MainActivity
import com.riziuzi.utho.ui.clockOf

/**
 * While studying, Utho looks at phone use every few minutes. When the student comes back from another app,
 * a quiet note says that time wasn't counted, with "It was for study" to count it after all.
 */
object PhoneWatch {
    const val ACTION_LOOK = "com.riziuzi.utho.PHONE_LOOK"
    const val ACTION_FOR_STUDY = "com.riziuzi.utho.FOR_STUDY"
    const val EXTRA_SESSION = "session"
    const val EXTRA_GAP = "gap"
    private const val REQ = 23
    private const val EVERY_MS = 3 * 60_000L
    /** The other app has been closed at least this long: the student is back. */
    private const val BACK_MS = 20_000L

    fun schedule(ctx: Context, now: Long = System.currentTimeMillis()) {
        val p = Prefs(ctx)
        val on = p.trackPhoneUse && PhoneUse.hasAccess(ctx) && Store.get(ctx).activeSession() != null
        AlarmScheduler.quiet(ctx, ACTION_LOOK, REQ, if (on) now + EVERY_MS else null)
    }

    fun cancel(ctx: Context) = AlarmScheduler.quiet(ctx, ACTION_LOOK, REQ, null)

    fun onAlarm(ctx: Context) {
        runCatching { look(ctx) }
        schedule(ctx)
    }

    /** Reads phone use now and tells about a stretch that just ended. */
    fun look(ctx: Context, now: Long = System.currentTimeMillis()) {
        val store = Store.get(ctx)
        val s = store.activeSession() ?: return
        PhoneUse.refresh(ctx, now)
        val p = Prefs(ctx)
        val fresh = store.sessions.firstOrNull { it.id == s.id } ?: return
        val gap = fresh.gaps.filter { it.reason == "phone" && !it.counted && it.endMs < now - BACK_MS && it.endMs > p.lastGapToldMs }
            .maxByOrNull { it.endMs } ?: return
        p.lastGapToldMs = gap.endMs
        val lang = p.lang
        val topic = com.riziuzi.utho.core.Review.topicAt(fresh, gap.startMs)
        val range = clockOf(ctx, gap.startMs) + lang.t(" to ", " se ") + clockOf(ctx, gap.endMs)
        val app = gap.label.ifBlank { lang.t("another app", "doosra app") }
        val forStudy = PendingIntent.getBroadcast(
            ctx, REQ, Intent(ctx, AlarmReceiver::class.java).setAction(ACTION_FOR_STUDY).putExtra(EXTRA_SESSION, s.id).putExtra(EXTRA_GAP, gap.startMs),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val open = Notifications.activityPending(
            ctx, Notifications.ID_BACK,
            Intent(ctx, MainActivity::class.java).putExtra(MainActivity.EXTRA_OPEN, MainActivity.OPEN_STUDY).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        val n = NotificationCompat.Builder(ctx, Notifications.CH_SESSION)
            .setSmallIcon(com.riziuzi.utho.R.drawable.ic_tile_study)
            .setContentTitle(lang.t("Back to $topic", "$topic par wapas"))
            .setContentText(lang.t("Not counted: $range, while $app was open.", "Count nahi: $range, jab $app khula tha."))
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setSilent(true)
            .setAutoCancel(true)
            .setContentIntent(open)
            .addAction(0, lang.t("It was for study", "Padhai ke liye tha"), forStudy)
            .setTimeoutAfter(30 * 60_000L)
            .build()
        Notifications.post(ctx, Notifications.ID_BACK, n)
    }

    /** "It was for study": count that stretch, and offer to always count the app. */
    fun forStudy(ctx: Context, sessionId: Long, gapStart: Long) {
        Notifications.cancel(ctx, Notifications.ID_BACK)
        if (sessionId < 0 || gapStart < 0) return
        val store = Store.get(ctx)
        val gap = store.sessions.firstOrNull { it.id == sessionId }?.gaps?.firstOrNull { it.startMs == gapStart } ?: return
        store.setGapCounted(sessionId, gapStart, true)
        Questions.offerStudyApp(ctx, gap.pkg, gap.label)
    }
}
