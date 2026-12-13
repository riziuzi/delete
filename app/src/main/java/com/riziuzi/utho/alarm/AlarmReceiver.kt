package com.riziuzi.utho.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.riziuzi.utho.core.CheckIn
import com.riziuzi.utho.core.CheckInKind
import com.riziuzi.utho.core.JournalWriter
import com.riziuzi.utho.core.t
import com.riziuzi.utho.data.Prefs
import com.riziuzi.utho.data.Store
import com.riziuzi.utho.data.Summaries
import com.riziuzi.utho.ui.AwakeCheckActivity
import com.riziuzi.utho.ui.CheckInActivity
import com.riziuzi.utho.ui.MainActivity
import java.time.LocalDate

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val prefs = Prefs(ctx)
        val lang = prefs.lang
        when (intent.action) {
            AlarmScheduler.ACTION_WAKE -> {
                // Queue the next one first, so the repeat survives whatever happens next.
                AlarmScheduler.scheduleWake(ctx)
                ContextCompat.startForegroundService(ctx, Intent(ctx, AlarmService::class.java))
            }
            AlarmScheduler.ACTION_AWAKE_CHECK -> {
                val n = Notifications.fullScreen(
                    ctx, Notifications.ID_AWAKE, Notifications.CH_ALARM,
                    lang.t("Still awake?", "Jaag rahe ho?"),
                    lang.t("Tap to confirm, or the alarm rings again", "Tap karein, warna alarm phir bajega"),
                    Intent(ctx, AwakeCheckActivity::class.java), NotificationCompat.CATEGORY_ALARM,
                )
                Notifications.post(ctx, Notifications.ID_AWAKE, n)
            }
            AlarmScheduler.ACTION_CHECK_IN -> {
                com.riziuzi.utho.data.PhoneUse.refresh(ctx)
                CheckIns.start(ctx)
            }
            AlarmScheduler.ACTION_PLAN -> {
                // The motion reading takes a moment: keep the receiver alive until it's done.
                val pending = goAsync()
                AutoStart.onAlarm(ctx) { runCatching { pending.finish() } }
            }
            AlarmScheduler.ACTION_DESK -> com.riziuzi.utho.camera.DeskCheck.onAlarm(ctx)
            AlarmScheduler.ACTION_DESK_STOP -> {
                com.riziuzi.utho.camera.DeskCheck.add(
                    ctx, com.riziuzi.utho.camera.DeskCheck.Entry(System.currentTimeMillis(), "off", Prefs(ctx).lang.t("Stopped from the notification", "Notification se band kiya")),
                )
                com.riziuzi.utho.camera.DeskCheck.stop(ctx)
            }
            AlarmScheduler.ACTION_BREAK_OVER -> Breaks.over(ctx)
            AlarmScheduler.ACTION_PAUSE -> Breaks.start(ctx, 10)
            AlarmScheduler.ACTION_STOP_STUDY -> {
                com.riziuzi.utho.ui.endStudy(ctx)
                com.riziuzi.utho.data.Changes.bump()
            }
            AlarmScheduler.ACTION_BREAK_START -> Breaks.startAgain(ctx)
            AlarmScheduler.ACTION_FACE_CHECK -> {
                val pending = goAsync()
                FaceUpTip.onAlarm(ctx) { runCatching { pending.finish() } }
            }
            AlarmScheduler.ACTION_PLAN_UNDO -> AutoStart.undo(ctx)
            Bedtime.ACTION_BEDTIME -> Bedtime.onAlarm(ctx)
            Bedtime.ACTION_BEDTIME_CHECK -> Bedtime.onCheck(ctx)
            PhoneWatch.ACTION_LOOK -> PhoneWatch.onAlarm(ctx)
            PhoneWatch.ACTION_FOR_STUDY -> PhoneWatch.forStudy(ctx, intent.getLongExtra(PhoneWatch.EXTRA_SESSION, -1L), intent.getLongExtra(PhoneWatch.EXTRA_GAP, -1L))
            com.riziuzi.utho.core.QuestionsAlarm.ACTION -> com.riziuzi.utho.core.QuestionsAlarm.onAlarm(ctx)
            // The pop-up never opened (or was never answered): stop studying, no entry for this interval.
            AlarmScheduler.ACTION_CHECK_IN_DEADLINE -> CheckIns.noAnswer(ctx, intent.getLongExtra(AlarmScheduler.EXTRA_TIME, -1L))
            AlarmScheduler.ACTION_TEST_POPUP -> CheckIns.open(
                ctx, CheckInActivity.testIntent(ctx),
                lang.t("Test check-in", "Test check-in"), lang.t("This is how the pop-up will look", "Pop-up aisa dikhega"),
            )
            AlarmScheduler.ACTION_STUDY_REMINDER -> {
                AlarmScheduler.scheduleReminders(ctx)
                val today = LocalDate.now(Summaries.zone)
                val studied = Summaries.day(ctx, today).studyMinutes
                if (Store.get(ctx).activeSession() == null && studied == 0 && prefs.setupDone) {
                    Notifications.simple(
                        ctx, Notifications.ID_STUDY,
                        lang.t("Time to study", "Padhai ka time"),
                        lang.t("Tap to start today's first session", "Aaj ka pehla session shuru karein"),
                        Intent(ctx, MainActivity::class.java),
                    )
                }
            }
            AlarmScheduler.ACTION_JOURNAL_REMINDER -> {
                AlarmScheduler.scheduleReminders(ctx)
                val today = LocalDate.now(Summaries.zone)
                com.riziuzi.utho.data.PhoneUse.refresh(ctx)
                val review = com.riziuzi.utho.core.Review.day(
                    Store.get(ctx).sessions,
                    com.riziuzi.utho.core.Stats.dayStart(today, Summaries.zone),
                    com.riziuzi.utho.core.Stats.dayEnd(today, Summaries.zone),
                    System.currentTimeMillis(),
                )
                fun d(ms: Long) = com.riziuzi.utho.core.JournalWriter.duration(((ms + 30_000L) / 60_000L).toInt(), lang)
                if (review.unsureMs > 0 && prefs.setupDone) {
                    // Some time is "not sure": the night check comes first.
                    Notifications.simple(
                        ctx, Notifications.ID_JOURNAL,
                        lang.t("Check today", "Aaj ka check"),
                        lang.t(
                            "Sure ${d(review.sureMs)}, not sure ${d(review.unsureMs)}. Tap to say if you were studying.",
                            "Pakka ${d(review.sureMs)}, pakka nahi ${d(review.unsureMs)}. Tap karke bataiye padh rahe the ya nahi.",
                        ),
                        Intent(ctx, MainActivity::class.java).putExtra(MainActivity.EXTRA_OPEN, MainActivity.OPEN_REVIEW),
                    )
                } else if (Store.get(ctx).note(today).mood == null && prefs.setupDone) {
                    Notifications.simple(
                        ctx, Notifications.ID_JOURNAL,
                        lang.t("Your journal is ready", "Aapka journal taiyaar hai"),
                        lang.t("Add how today went in one tap", "Ek tap mein bataiye aaj kaisa raha"),
                        Intent(ctx, MainActivity::class.java).putExtra(MainActivity.EXTRA_OPEN, MainActivity.OPEN_JOURNAL),
                    )
                }
            }
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            AlarmScheduler.rescheduleAll(ctx)
            Store.get(ctx).activeSession()?.let { Notifications.showSession(ctx, it) }
        }
    }
}
