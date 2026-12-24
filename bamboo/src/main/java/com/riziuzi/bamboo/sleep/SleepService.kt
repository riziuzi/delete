package com.riziuzi.bamboo.sleep

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.riziuzi.bamboo.R
import com.riziuzi.bamboo.core.EndReason
import com.riziuzi.bamboo.core.Rules
import com.riziuzi.bamboo.focus.Notifications
import com.riziuzi.bamboo.ui.MainActivity
import com.riziuzi.bamboo.ui.PushupGateActivity
import com.riziuzi.bamboo.voice.VoiceLog
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

/**
 * Runs through a sleep-wake block: waits out the wind-down, watches for the phone being picked up, and at the
 * wake-up time rings softly and opens the push-up screen. Silent all night unless the phone is picked up.
 */
class SleepService : Service() {
    private val scope = MainScope()
    private val main = Handler(Looper.getMainLooper())
    private var sounds: Sounds? = null
    private var watch: LockWatch? = null
    private var ringWatch: RingWatch? = null

    /** This service is ringing now (a fresh one after the phone stopped Bamboo is not, until [ring]). */
    private var ringingNow = false

    /** Round 16: the push-up screen was left [RingWatch.BACK_MS] ago and is still not back: it opens again. */
    private val popBack = Runnable {
        if (SleepEngine.state(this)?.ringing != true || AlarmGuard.gateShown) return@Runnable
        AwayNote.show(this, test = false)
        ScreenPop.open(this, PushupGateActivity.intent(this))
    }

    private val armLock = Runnable { arm() }
    private val ringLimit = Runnable {
        scope.launch {
            SleepEngine.end(this@SleepService, EndReason.ALARM_TIMEOUT)?.let { Notifications.showResult(this@SleepService, it) }
            finishService()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel(this)
        sounds = Sounds(this)
        ringWatch = RingWatch(this, test = false)
        // The closed apps stay closed in the night too (its own switch in Settings), but not once the alarm rings.
        com.riziuzi.bamboo.phone.AppGuard.watch(this, scope, sleep = true, block = { SleepEngine.state(this)?.blockId }, paused = { SleepEngine.state(this)?.ringing != false })
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val s = SleepEngine.state(this)
        if (!goForeground(s, ringing = intent?.action == ACTION_WAKE || s?.ringing == true)) {
            stopSelf(); return START_NOT_STICKY
        }
        if (s == null) {
            finishService(); return START_NOT_STICKY
        }
        when (intent?.action) {
            ACTION_WAKE -> ring()
            ACTION_FIRST_REP -> {
                SleepEngine.markFirstRep(this)
                SleepEngine.endQuiet(this)
                sounds?.stopWake()
                update(ringing = true)
            }
            ACTION_QUIET -> quietMinute()
            // Round 10: the push-up screen sees your face (a whisper of birds) or has lost it for 3 s (back over a minute).
            ACTION_FACE_SEEN -> if (s.ringing && s.firstRepAtUtc == null) sounds?.hush()
            ACTION_FACE_GONE -> sounds?.unhush()
            // Round 14: the push-up screen was left while it rings. Round 15: a note of its own pops up, every time.
            // Round 16: and it says when it comes back, and comes back then by itself.
            ACTION_AWAY -> if (s.ringing) leftGate()
            // The app opened while the alarm should ring, after the phone stopped Bamboo: it rings again.
            ACTION_ENSURE -> if (s.ringing && !ringingNow) ring()
            ACTION_SHORTEN -> if (!s.ringing) {
                // The timer was dragged down: re-time the end of the wind-down (the alarm itself is re-set by the engine).
                if (s.windingDown(System.currentTimeMillis())) {
                    main.removeCallbacks(armLock)
                    main.postDelayed(armLock, (s.windDownEndsAtUtc - System.currentTimeMillis()).coerceAtLeast(0))
                }
                update(ringing = false)
            }
            ACTION_DONE -> scope.launch {
                SleepEngine.complete(this@SleepService)?.let { Notifications.showResult(this@SleepService, it) }
                finishService()
            }
            ACTION_STOP -> scope.launch {
                SleepEngine.end(this@SleepService, EndReason.STOPPED_BY_STUDENT)?.let { Notifications.showResult(this@SleepService, it) }
                finishService()
            }
            else -> {
                if (s.ringing) ring()
                else {
                    main.removeCallbacks(armLock)
                    main.postDelayed(armLock, (s.windDownEndsAtUtc - System.currentTimeMillis()).coerceAtLeast(0))
                }
            }
        }
        return START_STICKY
    }

    private fun arm() {
        // Round 16 (your note: a weird sound in the night when the phone is picked up): a pick-up used to play a sharp
        // bamboo snap at alarm loudness, with a buzz. Now it is only counted, in silence (you see it in the morning).
        val w = watch ?: LockWatch(this) { why ->
            VoiceLog.add("sleep:pickup:$why")
            scope.launch { SleepEngine.breach(this@SleepService) }
        }.also { watch = it }
        w.start()
        update(ringing = false)
    }

    private fun ring() {
        // The real alarm always wins over one being tried.
        TestAlarm.stop(this)
        main.removeCallbacks(armLock)
        watch?.stop()
        val first = SleepEngine.state(this)?.ringing != true
        SleepEngine.markRinging(this)
        ringingNow = true
        AlarmGuard.ringing(this, true)
        update(ringing = true)
        // Round 15: if the phone kills Bamboo while it rings, this brings it back within half a minute.
        ringWatch?.start()
        val s = SleepEngine.state(this)
        val now = System.currentTimeMillis()
        if (s?.firstRepAtUtc == null) {
            // Restarted in the middle of a quiet minute: finish that minute first.
            if (s != null && s.quiet(now)) sounds?.quietMinute(s.quietUntilUtc!! - now) { quietOver() } else sounds?.startWake()
        }
        if (first) {
            main.removeCallbacks(ringLimit)
            main.postDelayed(ringLimit, Rules.RING_LIMIT_MINUTES * 60_000L)
        }
        // While the phone is in use Android shows only a banner; open the push-up screen directly where allowed.
        ScreenPop.open(this, PushupGateActivity.intent(this))
    }

    /** "I'm waking up": one silent minute, then the alarm rings again, bigger. Not a snooze. */
    private fun quietMinute() {
        val s = SleepEngine.state(this) ?: return
        val now = System.currentTimeMillis()
        if (!s.ringing || s.firstRepAtUtc != null || s.quiet(now)) return
        SleepEngine.startQuiet(this)
        VoiceLog.add("sleep:quiet-minute")
        sounds?.quietMinute(SleepEngine.QUIET_MS) { quietOver() }
        update(ringing = true)
    }

    private fun quietOver() {
        SleepEngine.endQuiet(this)
        val s = SleepEngine.state(this) ?: return
        if (!s.ringing || s.firstRepAtUtc != null) return
        sounds?.resumeWake()
        update(ringing = true)
        ScreenPop.open(this, PushupGateActivity.intent(this))
    }

    private fun goForeground(s: SleepEngine.State?, ringing: Boolean): Boolean = try {
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        ServiceCompat.startForeground(this, NOTIF_ID, notification(this, s, ringing), type)
        true
    } catch (e: Exception) {
        VoiceLog.add("sleep:foreground-failed:${e.javaClass.simpleName}")
        false
    }

    private fun update(ringing: Boolean) {
        runCatching {
            getSystemService(NotificationManager::class.java).notify(NOTIF_ID, notification(this, SleepEngine.state(this), ringing))
        }
    }

    /**
     * Round 16 (your notes: leave it or clear it and a note should say at once when it comes back, and then it should
     * come back with the sun and the push-ups). The note counts down [RingWatch.BACK_MS]; then the push-up screen
     * opens again by itself. Killed meanwhile, the ring watch's alarm (moved to the same time) brings it back.
     */
    private fun leftGate() {
        val at = ringWatch?.soon() ?: (System.currentTimeMillis() + RingWatch.BACK_MS)
        AwayNote.show(this, test = false, backAt = at)
        main.removeCallbacks(popBack)
        main.postDelayed(popBack, (at - System.currentTimeMillis()).coerceAtLeast(0L))
    }

    private fun finishService() {
        ringingNow = false
        AlarmGuard.ringing(this, false)
        main.removeCallbacksAndMessages(null)
        watch?.stop()
        ringWatch?.stop()
        AwayNote.hide(this)
        sounds?.stopWake()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    /** Cleared from the recent apps while it rings: it keeps ringing, the note says when it comes back, and it does. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        if (SleepEngine.state(this)?.ringing == true) leftGate()
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        main.removeCallbacksAndMessages(null)
        watch?.stop()
        sounds?.release()
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val NOTIF_ID = 51
        private const val CH_SLEEP = "sleep"
        private const val CH_WAKE = "wake"
        const val ACTION_START = "com.riziuzi.bamboo.SLEEP_START"
        const val ACTION_WAKE = "com.riziuzi.bamboo.SLEEP_WAKE"
        const val ACTION_FIRST_REP = "com.riziuzi.bamboo.SLEEP_FIRST_REP"
        const val ACTION_DONE = "com.riziuzi.bamboo.SLEEP_DONE"
        const val ACTION_STOP = "com.riziuzi.bamboo.SLEEP_STOP"
        const val ACTION_QUIET = "com.riziuzi.bamboo.SLEEP_QUIET"
        const val ACTION_SHORTEN = "com.riziuzi.bamboo.SLEEP_SHORTEN"
        const val ACTION_FACE_SEEN = "com.riziuzi.bamboo.SLEEP_FACE_SEEN"
        const val ACTION_FACE_GONE = "com.riziuzi.bamboo.SLEEP_FACE_GONE"
        const val ACTION_AWAY = "com.riziuzi.bamboo.SLEEP_AWAY"
        const val ACTION_ENSURE = "com.riziuzi.bamboo.SLEEP_ENSURE"

        private fun send(ctx: Context, action: String) {
            runCatching { ContextCompat.startForegroundService(ctx, Intent(ctx, SleepService::class.java).setAction(action)) }
                .onFailure { VoiceLog.add("sleep:start-failed:$action:${it.javaClass.simpleName}") }
        }

        fun start(ctx: Context) = send(ctx, ACTION_START)
        fun wake(ctx: Context) = send(ctx, ACTION_WAKE)
        fun firstRep(ctx: Context) = send(ctx, ACTION_FIRST_REP)
        fun done(ctx: Context) = send(ctx, ACTION_DONE)
        fun stop(ctx: Context) = send(ctx, ACTION_STOP)
        fun quiet(ctx: Context) = send(ctx, ACTION_QUIET)
        fun shortened(ctx: Context) = send(ctx, ACTION_SHORTEN)
        fun faceSeen(ctx: Context) = send(ctx, ACTION_FACE_SEEN)
        fun faceGone(ctx: Context) = send(ctx, ACTION_FACE_GONE)
        fun away(ctx: Context) = send(ctx, ACTION_AWAY)
        fun ensure(ctx: Context) = send(ctx, ACTION_ENSURE)

        fun ensureChannel(ctx: Context) {
            if (Build.VERSION.SDK_INT < 26) return
            val nm = ctx.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(
                NotificationChannel(CH_SLEEP, "Sleep block", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "Shown quietly while a sleep block runs."
                    setShowBadge(false)
                    setSound(null, null)
                },
            )
            nm.createNotificationChannel(
                NotificationChannel(CH_WAKE, "Wake-up alarm", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Opens the push-up screen at the wake-up time."
                    setSound(null, null) // the bamboo knocks are played by the app itself
                },
            )
        }

        fun timeText(utc: Long): String = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(utc))

        private fun notification(ctx: Context, s: SleepEngine.State?, ringing: Boolean): Notification {
            ensureChannel(ctx)
            val open = PendingIntent.getActivity(
                ctx, 3, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            if (ringing) {
                val gate = PendingIntent.getActivity(
                    ctx, 4, PushupGateActivity.intent(ctx),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                val quiet = s?.quiet(System.currentTimeMillis()) == true
                return NotificationCompat.Builder(ctx, CH_WAKE)
                    .setSmallIcon(R.drawable.ic_stat_bamboo)
                    .setContentTitle(if (quiet) "One quiet minute" else "Good morning!")
                    .setContentText(if (quiet) "Then I ring again, unless you start." else AwayNote.stopLine(ctx, test = false))
                    .let { b -> with(com.riziuzi.bamboo.notify.Notes) { b.setColor(0xFFF2994A.toInt()).dressed(ctx, if (quiet) com.riziuzi.bamboo.ui.Pal.TOKI_STRICT else com.riziuzi.bamboo.ui.Pal.TOKI_WHISTLE, R.drawable.n_morning, if (quiet) "Then I ring again, unless you start." else AwayNote.stopLine(ctx, test = false)) } }
                    .setCategory(NotificationCompat.CATEGORY_ALARM)
                    .setPriority(NotificationCompat.PRIORITY_MAX)
                    .setOngoing(true)
                    .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                    .setContentIntent(gate)
                    .setFullScreenIntent(gate, true)
                    .build()
            }
            val now = System.currentTimeMillis()
            val winding = s?.windingDown(now) == true
            val text = when {
                s == null -> "Getting ready…"
                winding -> "Slowly down. Then lay me face down."
                else -> "Leave me face down. I wake you."
            }
            val stop = PendingIntent.getService(
                ctx, 5, Intent(ctx, SleepService::class.java).setAction(ACTION_STOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            return NotificationCompat.Builder(ctx, CH_SLEEP)
                .setSmallIcon(R.drawable.ic_stat_bamboo)
                .setContentTitle(if (s == null) "Sleep" else (if (s.nap) "Nap until " else "Asleep until ") + timeText(s.wakeAtUtc))
                .setContentText(text)
                .let { b -> with(com.riziuzi.bamboo.notify.Notes) { b.setColor(0xFF6A6AE0.toInt()).dressed(ctx, if (winding) com.riziuzi.bamboo.ui.Pal.FUKU_TEA else com.riziuzi.bamboo.ui.Pal.FUKU_SLEEP, R.drawable.n_sleep, text) } }
                .setOngoing(true)
                .setSilent(true)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setContentIntent(open)
                .addAction(0, "End sleep", stop)
                .build()
        }
    }
}
