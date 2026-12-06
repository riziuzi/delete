package com.riziuzi.utho.alarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.compose.ui.graphics.toArgb
import androidx.core.app.NotificationCompat
import com.riziuzi.utho.core.StudySession
import com.riziuzi.utho.core.t
import com.riziuzi.utho.data.Prefs
import com.riziuzi.utho.ui.MainActivity

object Notifications {
    const val CH_ALARM = "alarm"
    /** Silent: the pop-up makes its own single sound when the mic opens. */
    const val CH_CHECKIN = "checkin_quiet"
    const val CH_REMIND = "reminders"
    const val CH_SESSION = "session"

    const val ID_ALARM = 42
    const val ID_CHECKIN = 43
    const val ID_AWAKE = 44
    const val ID_SESSION = 45
    const val ID_STUDY = 46
    const val ID_JOURNAL = 47
    const val ID_MISSED = 48
    const val ID_PHOTO_TEST = 49
    const val ID_PHOTO_TEST_RESULT = 50
    const val ID_AUTOSTART = 51
    const val ID_DESK_NOTE = 52
    const val ID_BREAK = 53
    const val ID_FACE_TIP = 54
    const val ID_BEDTIME = 55
    const val ID_BEDTIME_RING = 56
    const val ID_BACK = 57
    const val ID_QUESTIONS = 58

    /** No sound, no vibration, no pop-up, not on the lock screen: questions at the end of the day. */
    const val CH_QUIET = "quiet"

    fun createChannels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        val lang = Prefs(ctx).lang
        nm.createNotificationChannel(
            NotificationChannel(CH_ALARM, lang.t("Wake-up alarm", "Subah ka alarm"), NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(null, null) // the alarm sound is played by AlarmService
            },
        )
        nm.deleteNotificationChannel("checkin") // older, noisy version of the channel
        nm.createNotificationChannel(
            NotificationChannel(CH_CHECKIN, lang.t("Study check-ins", "Padhai check-in"), NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(null, null)
                enableVibration(false)
            },
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_REMIND, lang.t("Reminders", "Reminders"), NotificationManager.IMPORTANCE_DEFAULT),
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_SESSION, lang.t("Study timer", "Padhai timer"), NotificationManager.IMPORTANCE_LOW),
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_QUIET, lang.t("Questions", "Sawaal"), NotificationManager.IMPORTANCE_LOW).apply {
                setSound(null, null)
                enableVibration(false)
                lockscreenVisibility = Notification.VISIBILITY_SECRET
                setShowBadge(true)
            },
        )
    }

    fun activityPending(ctx: Context, req: Int, intent: Intent): PendingIntent =
        PendingIntent.getActivity(ctx, req, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    /** A notification that opens [intent] full screen (also over the lock screen). */
    fun fullScreen(
        ctx: Context, id: Int, channel: String, title: String, text: String, intent: Intent, category: String,
        ongoing: Boolean = false,
    ): Notification {
        val pi = activityPending(ctx, id, intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
        return NotificationCompat.Builder(ctx, channel)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(title)
            .setContentText(text)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(category)
            .setFullScreenIntent(pi, true)
            .setContentIntent(pi)
            .setOngoing(ongoing)
            .setAutoCancel(!ongoing)
            .build()
    }

    fun post(ctx: Context, id: Int, n: Notification) {
        runCatching { ctx.getSystemService(NotificationManager::class.java).notify(id, n) }
    }

    fun cancel(ctx: Context, id: Int) {
        ctx.getSystemService(NotificationManager::class.java).cancel(id)
    }

    fun simple(ctx: Context, id: Int, title: String, text: String, open: Intent) {
        val n = NotificationCompat.Builder(ctx, CH_REMIND)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(activityPending(ctx, id, open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)))
            .setAutoCancel(true)
            .build()
        post(ctx, id, n)
    }

    /**
     * Nothing was said at a check-in, so study stopped. Shown on the lock screen with two ways to answer it:
     * Speak (opens the pop-up, which listens until Done) and Type (write the answer right in the notification).
     * Either one continues the study session. Silent, and gone by itself once it's too late to continue.
     */
    fun showRevive(ctx: Context, s: StudySession, checkInMs: Long, stoppedAt: Long, untilMs: Long) {
        val lang = Prefs(ctx).lang
        val zone = com.riziuzi.utho.data.Summaries.zone
        val at = com.riziuzi.utho.core.JournalWriter.clock(checkInMs, zone, lang)
        val stop = com.riziuzi.utho.core.JournalWriter.clock(stoppedAt, zone, lang)
        val speak = activityPending(ctx, ID_MISSED, com.riziuzi.utho.ui.CheckInActivity.reviveIntent(ctx).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        val input = androidx.core.app.RemoteInput.Builder(ReviveReceiver.KEY_TEXT)
            .setLabel(lang.t("What did you study? How's your mood?", "Kya padha? Mood kaisa hai?"))
            .build()
        val typePi = PendingIntent.getBroadcast(
            ctx, ID_MISSED, Intent(ctx, ReviveReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
        )
        val type = NotificationCompat.Action.Builder(android.R.drawable.ic_menu_edit, lang.t("Type", "Type karein"), typePi)
            .addRemoteInput(input)
            .setAllowGeneratedReplies(false)
            .build()
        val n = NotificationCompat.Builder(ctx, CH_CHECKIN)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(lang.t("Study paused at $stop", "Padhai $stop par ruki"))
            .setContentText(
                lang.t(
                    "Nothing was said at the $at check-in. Answer to keep studying.",
                    "$at ke check-in par kuch nahi bola. Jawaab dein to padhai chalti rahegi.",
                ),
            )
            .setStyle(
                NotificationCompat.BigTextStyle().bigText(
                    lang.t(
                        "Nothing was said at the $at check-in, so the timer stopped at $stop. Speak or type what you studied to keep going: this interval counts too.",
                        "$at ke check-in par kuch nahi bola, isliye timer $stop par ruka. Bolkar ya likhkar bataiye kya padha, padhai chalti rahegi aur yeh samay bhi gina jaayega.",
                    ),
                ),
            )
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(speak)
            .addAction(android.R.drawable.ic_btn_speak_now, lang.t("Speak", "Bolein"), speak)
            .addAction(type)
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
            .setTimeoutAfter((untilMs - System.currentTimeMillis()).coerceAtLeast(60_000L))
            .build()
        post(ctx, ID_MISSED, n)
    }

    /** After an answer typed in the notification: what was saved (the inline reply needs this to finish). */
    fun showReviveDone(ctx: Context, title: String, text: String) {
        val n = NotificationCompat.Builder(ctx, CH_CHECKIN)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(title)
            .setContentText(text)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
            .setTimeoutAfter(6000)
            .build()
        post(ctx, ID_MISSED, n)
    }

    /** Ongoing "Studying · Polity 1:20:05" notification while a session runs. */
    fun showSession(ctx: Context, s: StudySession) {
        post(ctx, ID_SESSION, sessionNotification(ctx, s))
    }

    /** The study timer notification; with the desk check on it also says when the last and next checks are. */
    fun sessionNotification(ctx: Context, s: StudySession, deskLine: String? = null): Notification {
        val lang = Prefs(ctx).lang
        val open = Intent(ctx, MainActivity::class.java).putExtra(MainActivity.EXTRA_OPEN, MainActivity.OPEN_STUDY)
        val line = deskLine ?: com.riziuzi.utho.camera.DeskCheck.line(ctx, s.id)
        // As on the board: "Studying · Polity", the running time, today's bar, then Pause and Stop.
        val p = Prefs(ctx)
        val today = com.riziuzi.utho.data.Summaries.day(ctx, java.time.LocalDate.now(com.riziuzi.utho.data.Summaries.zone))
        val goal = p.dailyGoalMin.coerceAtLeast(1)
        val next = p.nextCheckInMs.takeIf { it > System.currentTimeMillis() && p.checkInEverySec > 0 }
        val summary = lang.t(
            "${com.riziuzi.utho.core.JournalWriter.duration(today.studyMinutes, com.riziuzi.utho.core.Lang.EN)} of ${com.riziuzi.utho.core.JournalWriter.duration(goal, com.riziuzi.utho.core.Lang.EN)} today",
            "Aaj ${com.riziuzi.utho.core.JournalWriter.duration(goal, com.riziuzi.utho.core.Lang.HI)} mein se ${com.riziuzi.utho.core.JournalWriter.duration(today.studyMinutes, com.riziuzi.utho.core.Lang.HI)}",
        ) + (next?.let { lang.t(" · next check-in ", " · agla check-in ") + com.riziuzi.utho.ui.clockOf(ctx, it) } ?: "")
        val accent = com.riziuzi.utho.ui.Palettes.of(false, p.accent).afill
        fun action(code: Int, act: String) = android.app.PendingIntent.getBroadcast(
            ctx, code, Intent(ctx, AlarmReceiver::class.java).setAction(act),
            android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val b = NotificationCompat.Builder(ctx, CH_SESSION)
            .setSmallIcon(com.riziuzi.utho.R.drawable.ic_tile_study)
            .setColor(accent.toArgb())
            .setContentTitle(lang.t("Studying", "Padhai") + " · " + com.riziuzi.utho.core.Review.lastTopic(s))
            .setContentText(summary)
            .setProgress(goal, today.studyMinutes.coerceAtMost(goal), false)
            .setWhen(s.startMs)
            .setUsesChronometer(true)
            .setShowWhen(true)
            .setOngoing(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
            .setContentIntent(activityPending(ctx, ID_SESSION, open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)))
            .addAction(0, lang.t("Pause", "Rokein"), action(17, AlarmScheduler.ACTION_PAUSE))
            .addAction(0, lang.t("Stop", "Band"), action(18, AlarmScheduler.ACTION_STOP_STUDY))
        if (line != null) {
            b.setStyle(NotificationCompat.BigTextStyle().bigText(summary + "\n" + line))
            // The desk check can always be stopped from here, without opening Utho.
            b.addAction(0, lang.t("Stop desk check", "Desk check band"), action(16, AlarmScheduler.ACTION_DESK_STOP))
        }
        return b.build()
    }
}
