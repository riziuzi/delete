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
import com.riziuzi.bamboo.core.LateRule
import com.riziuzi.bamboo.core.Rules
import com.riziuzi.bamboo.focus.Notifications
import com.riziuzi.bamboo.morning.Morning
import com.riziuzi.bamboo.morning.SoftMusic
import com.riziuzi.bamboo.morning.SoftWakeActivity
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

    /** The soft music before the alarm, and during the quiet time that "Not yet" gives. */
    private var soft: SoftMusic? = null

    /** This service is ringing now (a fresh one after the phone stopped Bamboo is not, until [ring]). */
    private var ringingNow = false

    /** Round 16: the push-up screen was left [RingWatch.BACK_MS] ago and is still not back: it opens again. */
    private val popBack = Runnable {
        if (SleepEngine.state(this)?.ringing != true || AlarmGuard.gateShown) return@Runnable
        AwayNote.show(this, test = false)
        openGate()
    }

    /** The volume of the phone, and phone calls, while something plays here. */
    private var loud: AlarmLoud? = null

    /** The push-up screen shall open as soon as the phone call is over. */
    private var openLater = false

    private fun onCall(now: Boolean) {
        sounds?.call(now)
        soft?.call = now
        if (!now && openLater) { openLater = false; if (SleepEngine.state(this)?.ringing == true) openGate() }
    }

    /** Opens the push-up screen by itself, but never over a phone call. */
    private fun openGate() {
        if (loud?.inCall == true) { openLater = true; return }
        ScreenPop.open(this, PushupGateActivity.intent(this))
    }

    private val armLock = Runnable { arm() }

    /** Do Not Disturb for the night, a moment after bedtime was said, so that its soft sound is heard to the end. */
    private val quietNight = Runnable { if (SleepEngine.state(this)?.let { !it.nap && !it.ringing } == true) com.riziuzi.bamboo.phone.Quiet.start(this, night = true) }

    /** Little of the night is left, and the phone is still in use ([LateRule]). */
    private val stillAwake = Runnable { askLater() }
    /** The bubbles made the alarm silent, and no push-up came: it rings again, and the game is back on the screen. */
    private val silentOver = Runnable {
        val s = SleepEngine.state(this) ?: return@Runnable
        SleepEngine.silent(this, null)
        if (!s.ringing || s.firstRepAtUtc != null) return@Runnable
        sounds?.dim(1f)
        openGate()
    }
    private val ringLimit = Runnable {
        scope.launch {
            val b = SleepEngine.end(this@SleepService, EndReason.ALARM_TIMEOUT)
            b?.let { Notifications.showResult(this@SleepService, it) }
            runCatching { com.riziuzi.bamboo.plan.DayPlan.goWaiting(this@SleepService, b) }
            finishService()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel(this)
        sounds = Sounds(this)
        ringWatch = RingWatch(this, test = false)
        loud = AlarmLoud(this, ::onCall)
        // The closed apps stay closed in the night too (its own switch in Settings), but not once the alarm rings.
        com.riziuzi.bamboo.phone.AppGuard.watch(this, scope, sleep = true, block = { SleepEngine.state(this)?.blockId }, paused = { SleepEngine.state(this)?.ringing != false })
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val s = SleepEngine.state(this)
        // At the end the note must not open the push-up screen once more: on a locked phone it came back empty, with only a ✓.
        val ends = intent?.action == ACTION_DONE || intent?.action == ACTION_STOP
        if (!goForeground(s, ringing = intent?.action == ACTION_WAKE || s?.ringing == true, opens = !ends)) {
            stopSelf(); return START_NOT_STICKY
        }
        if (s == null) {
            finishService(); return START_NOT_STICKY
        }
        when (intent?.action) {
            // Away for these days: the night ends without a sound. Already up before the alarm: nothing begins anew.
            ACTION_WAKE -> if (s.off) sleptIn() else if (!ringingNow || s.upAtUtc == null) ring()
            ACTION_SOFT -> softStart()
            ACTION_SOFTER -> if (s.soft) { SleepEngine.heard(this); softer() }
            ACTION_UP -> up()
            ACTION_NOT_YET -> notYet(intent.getDoubleExtra(EXTRA_MINUTES, 1.0))
            ACTION_FIRST_REP -> {
                SleepEngine.markFirstRep(this)
                SleepEngine.endQuiet(this)
                main.removeCallbacks(silentOver)
                SleepEngine.silent(this, null)
                sounds?.stopWake()
                soft?.stop(800)
                update(ringing = true)
            }
            ACTION_QUIET -> quietMinute()
            // Round 10: the push-up screen sees your face (a whisper of birds) or has lost it for 3 s (back over a minute).
            ACTION_FACE_SEEN -> if (s.ringing && s.firstRepAtUtc == null) sounds?.hush()
            ACTION_FACE_GONE -> sounds?.unhush()
            // The bubbles: a part of the alarm is left, or none for the next minute.
            ACTION_LEVEL -> if (s.ringing && s.firstRepAtUtc == null) level(intent.getFloatExtra(EXTRA_LEVEL, 1f), intent.getLongExtra(EXTRA_MS, 0L))
            // Round 14: the push-up screen was left while it rings. Round 15: a note of its own pops up, every time.
            // Round 16: and it says when it comes back, and comes back then by itself.
            ACTION_AWAY -> if (s.ringing) leftGate()
            // The app opened while the alarm should ring, after the phone stopped Bamboo: it rings again.
            ACTION_ENSURE -> if (s.ringing && !ringingNow) ring()
            // The alarm rings later on this one morning: the note says the new time.
            ACTION_LATER -> update(ringing = s.ringing)
            ACTION_SHORTEN -> if (!s.ringing) {
                // The timer was dragged down: re-time the end of the wind-down (the alarm itself is re-set by the engine).
                if (s.windingDown(System.currentTimeMillis())) {
                    main.removeCallbacks(armLock)
                    main.postDelayed(armLock, (s.windDownEndsAtUtc - System.currentTimeMillis()).coerceAtLeast(0))
                }
                if (s.softAtUtc == 0L) soft?.stop()
                update(ringing = false)
            }
            ACTION_DONE -> scope.launch {
                val b = SleepEngine.complete(this@SleepService)
                b?.let { Notifications.showResult(this@SleepService, it) }
                // A block of the plan whose time came during the push-ups begins now.
                runCatching { com.riziuzi.bamboo.plan.DayPlan.goWaiting(this@SleepService, b) }
                finishService()
            }
            ACTION_STOP -> scope.launch {
                val before = SleepEngine.state(this@SleepService)
                SleepEngine.end(this@SleepService, EndReason.STOPPED_BY_STUDENT)?.let { Notifications.showResult(this@SleepService, it) }
                // The night ended early, and its alarm with it: said at once, with the way back.
                if (before != null && !before.nap && !before.off && !before.ringing && before.wakeAtUtc > System.currentTimeMillis() + 5 * 60_000L) com.riziuzi.bamboo.notify.Notes.noAlarm(this@SleepService, before.wakeAtUtc)
                finishService()
            }
            else -> {
                if (s.ringing) ring()
                else {
                    main.removeCallbacks(armLock)
                    main.postDelayed(armLock, (s.windDownEndsAtUtc - System.currentTimeMillis()).coerceAtLeast(0))
                    com.riziuzi.bamboo.notify.Notes.hideNoAlarm(this)
                    main.removeCallbacks(quietNight)
                    main.postDelayed(quietNight, QUIET_NIGHT_MS)
                    // Started again in the middle of the music: it goes on where it was.
                    if (s.softAtUtc in 1..System.currentTimeMillis()) softStart()
                }
            }
        }
        return START_STICKY
    }

    private fun arm() {
        // Round 16 (your note: a weird sound in the night when the phone is picked up): a pick-up used to play a sharp
        // bamboo snap at alarm loudness, with a buzz. Now it is only counted, in silence (you see it in the morning).
        val w = watch ?: LockWatch(this) { why ->
            // While the soft music plays, taking the phone means waking up: the page opens, and nothing is counted.
            if (SleepEngine.state(this)?.soft == true) { SleepEngine.heard(this); ScreenPop.open(this, SoftWakeActivity.intent(this)); return@LockWatch }
            VoiceLog.add("sleep:pickup:$why")
            scope.launch { SleepEngine.breach(this@SleepService) }
            if (why != "lifted") askLater()
        }.also { watch = it }
        w.start()
        askLater()
        // Bedtime once more, for somebody who has not put the phone down. Not twice, and not beside the question about the alarm.
        if (SleepEngine.bed(this)) {
            SleepEngine.markBed(this, false)
            if (w.inUseNow() && SleepEngine.state(this)?.asked == false) com.riziuzi.bamboo.notify.Notes.bed(this)
        }
        update(ringing = false)
    }

    /**
     * The student is still awake, and only little sleep is left before the alarm: one note asks whether it should ring
     * later on this morning. Not for a nap, not twice, and not for somebody who has slept and only looks at the time.
     */
    private fun askLater() {
        main.removeCallbacks(stillAwake)
        val s = SleepEngine.state(this) ?: return
        val w = watch ?: return
        if (s.nap || s.off || s.ringing || s.soft || s.slept || s.asked) return
        if (w.longestStill >= LateRule.SLEPT_MS) { SleepEngine.markSlept(this); return }
        val now = System.currentTimeMillis()
        val at = LateRule.askAt(s.wakeAtUtc, s.planned)
        if (now < at) { main.postDelayed(stillAwake, at - now + 1_000); return }
        if (!w.inUseNow() || !LateRule.due(now, s.wakeAtUtc, s.planned, s.slept, s.asked)) return
        SleepEngine.markAsked(this)
        com.riziuzi.bamboo.notify.Notes.late(this, now, s.wakeAtUtc)
    }

    // ---------------------------------------------------------------- the soft music before the alarm

    private fun softStart() {
        val s = SleepEngine.state(this) ?: return
        if (s.ringing || s.off || s.softAtUtc == 0L || s.wakeAtUtc <= System.currentTimeMillis()) return
        TestAlarm.stop(this)
        val from = SleepEngine.markSoft(this)
        if (soft?.playing == true) return
        VoiceLog.add("sleep:soft:${s.loud}")
        loud?.start(firm = false)
        play(s) { val e = SleepEngine.state(this)?.wakeAtUtc ?: s.wakeAtUtc; (System.currentTimeMillis() - from).toDouble() / (e - from).coerceAtLeast(1) }
        update(ringing = false)
    }

    private fun play(s: SleepEngine.State, where: () -> Double) {
        soft?.release()
        soft = SoftMusic(this, Morning.softSet(this), s.loud).also { m -> m.call = loud?.inCall == true; repeat(s.calmer) { m.softer() }; m.start(where) }
    }

    /** "Not yet" while the music plays: it gets softer, and the alarm stays where it is. */
    private fun softer() {
        SleepEngine.calmer(this, soft?.softer() ?: return)
        update(ringing = false)
    }

    /** "I am up" before the alarm: the push-ups begin now, with only a whisper of birds, which grows if nobody comes. */
    private fun up() {
        val s = SleepEngine.state(this) ?: return
        SleepEngine.heard(this)
        SleepEngine.markUp(this)
        if (s.ringing) return
        sounds?.hush()
        ring()
    }

    /**
     * "Not yet" at the alarm: a quiet time that is a little shorter each time ([NotYet]). The soft music comes back in it
     * and grows again, and at its end the alarm goes on from where it was. The limit of the ringing moves with it.
     */
    private fun notYet(minutes: Double) {
        val s = SleepEngine.state(this) ?: return
        val now = System.currentTimeMillis()
        if (!s.ringing || s.firstRepAtUtc != null || s.quiet(now)) return
        val m = minutes.coerceIn(0.0, SleepEngine.notYet(this))
        if (m <= 0) return
        val ms = (m * 60_000).toLong()
        SleepEngine.startQuiet(this, ms)
        VoiceLog.add("sleep:not-yet:${m}")
        sounds?.quietMinute(ms) { quietOver() }
        if (ms > 90_000L) play(s) { .5 + .5 * (System.currentTimeMillis() - now) / ms }
        main.removeCallbacks(ringLimit)
        main.postDelayed(ringLimit, ms + Rules.RING_LIMIT_MINUTES * 60_000L)
        update(ringing = true)
    }

    private fun sleptIn() {
        scope.launch { SleepEngine.sleptIn(this@SleepService); finishService() }
    }

    private fun ring() {
        soft?.stop(4_000)
        loud?.start(firm = true)
        // The real alarm always wins over one being tried.
        TestAlarm.stop(this)
        com.riziuzi.bamboo.notify.Notes.hideLate(this)
        main.removeCallbacks(stillAwake)
        main.removeCallbacks(armLock)
        watch?.stop()
        SleepEngine.markRinging(this)
        ringingNow = true
        // Off lasts until the morning alarm, also when that was moved.
        com.riziuzi.bamboo.focus.CheckIns.scope.launch { if (SleepEngine.state(this@SleepService)?.nap == false) com.riziuzi.bamboo.rest.Rest.rang(applicationContext) }
        rings = true
        AlarmGuard.ringing(this, true)
        update(ringing = true)
        // Round 15: if the phone kills Bamboo while it rings, this brings it back within half a minute.
        ringWatch?.start()
        val s = SleepEngine.state(this)
        val now = System.currentTimeMillis()
        sounds?.joinMs = ((s?.rise ?: 3.0) * 10_000).toLong()
        // The pauses do not count: in them it did not grow.
        sounds?.rungMs = (now - (s?.ringingSinceUtc ?: now) - ((s?.given ?: 0.0) * 60_000).toLong()).coerceAtLeast(0L)
        // Started again (the phone had stopped Bamboo) in the silent minute after the bubbles: that minute ends first.
        s?.silentUntilUtc?.let { u -> if (u > now) { sounds?.dim(0f); main.removeCallbacks(silentOver); main.postDelayed(silentOver, u - now) } else SleepEngine.silent(this, null) }
        if (s?.firstRepAtUtc == null) {
            // Restarted in the middle of a quiet minute: finish that minute first.
            if (s != null && s.quiet(now)) sounds?.quietMinute(s.quietUntilUtc!! - now) { quietOver() } else sounds?.startWake()
        }
        // Twenty minutes in all, also when the phone stopped Bamboo in between and it had to begin again.
        val until = (s?.ringingSinceUtc ?: now) + ((s?.given ?: 0.0) * 60_000).toLong() + Rules.RING_LIMIT_MINUTES * 60_000L
        main.removeCallbacks(ringLimit)
        main.postDelayed(ringLimit, (until - now).coerceAtLeast(5_000L))
        // While the phone is in use Android shows only a banner; open the push-up screen directly where allowed.
        openGate()
    }

    /** How much of the alarm is left, 1 to 0. At 0 it stays silent for [ms], and then it rings again. */
    private fun level(v: Float, ms: Long) {
        main.removeCallbacks(silentOver)
        SleepEngine.silent(this, if (v <= 0f) System.currentTimeMillis() + ms else null)
        sounds?.dim(v)
        if (v <= 0f) main.postDelayed(silentOver, ms)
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
        soft?.stop(4_000)
        sounds?.resumeWake()
        update(ringing = true)
        openGate()
    }

    private fun goForeground(s: SleepEngine.State?, ringing: Boolean, opens: Boolean = true): Boolean = try {
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        ServiceCompat.startForeground(this, NOTIF_ID, notification(this, s, ringing, opens), type)
        com.riziuzi.bamboo.phone.KuroWatch.look()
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
        val at = maxOf(ringWatch?.soon() ?: (System.currentTimeMillis() + RingWatch.BACK_MS), AlarmGuard.errandUntil)
        AwayNote.show(this, test = false, backAt = at)
        main.removeCallbacks(popBack)
        main.postDelayed(popBack, (at - System.currentTimeMillis()).coerceAtLeast(0L))
    }

    private fun finishService() {
        ringingNow = false
        rings = false
        AlarmGuard.ringing(this, false)
        loud?.stop()
        main.removeCallbacksAndMessages(null)
        watch?.stop()
        ringWatch?.stop()
        AwayNote.hide(this)
        sounds?.stopWake()
        soft?.release()
        val app = applicationContext
        com.riziuzi.bamboo.focus.CheckIns.scope.launch { runCatching { com.riziuzi.bamboo.plan.DayPlan.reschedule(app) } }
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
        com.riziuzi.bamboo.phone.KuroWatch.look()
    }

    /** Cleared from the recent apps while it rings: it keeps ringing, the note says when it comes back, and it does. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        // The music page closes itself when the alarm begins: that is not somebody clearing Bamboo.
        if (SleepEngine.state(this)?.ringing == true && !com.riziuzi.bamboo.morning.SoftWakeActivity.root(rootIntent)) leftGate()
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        rings = false
        main.removeCallbacksAndMessages(null)
        watch?.stop()
        soft?.release()
        sounds?.release()
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val NOTIF_ID = 51
        private const val QUIET_NIGHT_MS = 5_000L

        /** The page of the alarm or of the soft music has opened: its banner goes away, the note stays in the drawer. */
        fun pageOpen(ctx: Context) {
            val s = SleepEngine.state(ctx)?.takeIf { it.ringing || it.soft } ?: return
            runCatching { ctx.getSystemService(NotificationManager::class.java).notify(NOTIF_ID, notification(ctx, s, s.ringing)) }
        }

        /** The alarm rings from this service now (it does not after the phone stopped Bamboo, until it is started again). */
        @Volatile var rings = false
            private set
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
        const val ACTION_SOFT = "com.riziuzi.bamboo.SLEEP_SOFT"
        const val ACTION_SOFTER = "com.riziuzi.bamboo.SLEEP_SOFTER"
        const val ACTION_UP = "com.riziuzi.bamboo.SLEEP_UP"
        const val ACTION_NOT_YET = "com.riziuzi.bamboo.SLEEP_NOT_YET"
        const val ACTION_LATER = "com.riziuzi.bamboo.SLEEP_LATER"
        const val ACTION_LEVEL = "com.riziuzi.bamboo.SLEEP_LEVEL"
        private const val EXTRA_MINUTES = "minutes"
        private const val EXTRA_LEVEL = "level"
        private const val EXTRA_MS = "ms"

        private fun send(ctx: Context, action: String) {
            runCatching { ContextCompat.startForegroundService(ctx, Intent(ctx, SleepService::class.java).setAction(action)) }
                .onFailure {
                    VoiceLog.add("sleep:start-failed:$action:${it.javaClass.simpleName}")
                    // Android did not let the alarm start by itself: its notification opens the push-up screen, and that rings.
                    if (action == ACTION_WAKE && SleepEngine.state(ctx)?.off == false) { SleepEngine.markRinging(ctx); AwayNote.show(ctx, test = false) }
                }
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
        fun soft(ctx: Context) = send(ctx, ACTION_SOFT)
        fun softer(ctx: Context) = send(ctx, ACTION_SOFTER)
        fun up(ctx: Context) = send(ctx, ACTION_UP)
        fun later(ctx: Context) = send(ctx, ACTION_LATER)
        fun level(ctx: Context, v: Float, ms: Long) {
            runCatching { ContextCompat.startForegroundService(ctx, Intent(ctx, SleepService::class.java).setAction(ACTION_LEVEL).putExtra(EXTRA_LEVEL, v).putExtra(EXTRA_MS, ms)) }
        }
        fun notYet(ctx: Context, minutes: Double) {
            runCatching { ContextCompat.startForegroundService(ctx, Intent(ctx, SleepService::class.java).setAction(ACTION_NOT_YET).putExtra(EXTRA_MINUTES, minutes)) }
        }

        fun ensureChannel(ctx: Context) {
            if (Build.VERSION.SDK_INT < 26) return
            val nm = ctx.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(
                NotificationChannel(CH_SLEEP, "Sleep", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "Silent. Shown while a sleep block runs."
                    setShowBadge(false)
                    setSound(null, null)
                },
            )
            nm.createNotificationChannel(
                NotificationChannel(CH_WAKE, "Wake-up alarm", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Opens the push-ups at the alarm time."
                    setSound(null, null) // the bamboo knocks are played by the app itself
                },
            )
        }

        /** "6:30 am", the same everywhere in the app. */
        fun timeText(utc: Long): String = java.text.SimpleDateFormat("h:mm a", java.util.Locale.ENGLISH).format(Date(utc)).lowercase()

        private fun notification(ctx: Context, s: SleepEngine.State?, ringing: Boolean, opens: Boolean = true): Notification {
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
                // The push-up screen is open: a banner would only lie over its upper buttons. The note waits in the drawer.
                val shown = AlarmGuard.gateShown
                return NotificationCompat.Builder(ctx, if (shown) CH_SLEEP else CH_WAKE).setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
                    .setSmallIcon(R.drawable.ic_stat_bamboo)
                    .setContentTitle(if (!quiet) "Good morning!" else if ((s?.quietMs ?: 0) > SleepEngine.QUIET_MS) "Paused until ${timeText(s!!.quietUntilUtc!!)}" else "Paused for 1 minute")
                    .setContentText(if (quiet) "Then the alarm rings again." else AwayNote.stopLine(ctx, test = false))
                    .let { b -> with(com.riziuzi.bamboo.notify.Notes) { b.setColor(0xFFF2994A.toInt()).dressed(ctx, if (quiet) com.riziuzi.bamboo.ui.Pal.TOKI_STRICT else com.riziuzi.bamboo.ui.Pal.TOKI_WHISTLE, R.drawable.n_morning, if (quiet) "Then the alarm rings again." else AwayNote.stopLine(ctx, test = false)) } }
                    .setCategory(NotificationCompat.CATEGORY_ALARM)
                    .setPriority(if (shown) NotificationCompat.PRIORITY_LOW else NotificationCompat.PRIORITY_MAX)
                    .setOngoing(true)
                    .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                    .setContentIntent(gate)
                    .apply { if (opens && !shown) setFullScreenIntent(gate, true) }
                    .build()
            }
            val now = System.currentTimeMillis()
            // The soft music plays: its page waits behind the lock screen, and the two answers are on the note too.
            if (s?.soft == true) {
                fun act(code: Int, action: String) = PendingIntent.getService(ctx, code, Intent(ctx, SleepService::class.java).setAction(action), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                val page = PendingIntent.getActivity(ctx, 6, SoftWakeActivity.intent(ctx), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                val line = "Alarm: ${timeText(s.wakeAtUtc)}"
                val shown = AlarmGuard.softShown
                return NotificationCompat.Builder(ctx, if (shown) CH_SLEEP else CH_WAKE).setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
                    .setSmallIcon(R.drawable.ic_stat_bamboo)
                    .setContentTitle("Pre-alarm music").setContentText(line)
                    .let { b -> with(com.riziuzi.bamboo.notify.Notes) { b.setColor(0xFFF2994A.toInt()).dressed(ctx, com.riziuzi.bamboo.ui.Pal.TOKI_WHISTLE, R.drawable.n_morning, line) } }
                    .setCategory(NotificationCompat.CATEGORY_ALARM).setPriority(if (shown) NotificationCompat.PRIORITY_LOW else NotificationCompat.PRIORITY_MAX)
                    .setOngoing(true).setOnlyAlertOnce(true).setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                    .setContentIntent(page).apply { if (!shown) setFullScreenIntent(page, true) }
                    .addAction(0, "I am up", act(7, ACTION_UP)).addAction(0, "Softer", act(8, ACTION_SOFTER))
                    .build()
            }
            val winding = s?.windingDown(now) == true
            val text = when {
                s == null -> "Getting ready…"
                s.off -> "No alarm this morning."
                winding -> "Place the phone face down."
                else -> AlarmCheck.first(ctx, s.wakeAtUtc)?.let { "${it.title}. ${it.text}" } ?: "The alarm is set. Leave the phone face down."
            }
            return NotificationCompat.Builder(ctx, CH_SLEEP).setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
                .setSmallIcon(R.drawable.ic_stat_bamboo)
                .setContentTitle(if (s == null) "Sleep" else (if (s.nap) "Nap until " else "Asleep until ") + timeText(s.wakeAtUtc))
                .setContentText(text)
                .let { b -> with(com.riziuzi.bamboo.notify.Notes) { b.setColor(0xFF6A6AE0.toInt()).dressed(ctx, if (winding) com.riziuzi.bamboo.ui.Pal.FUKU_TEA else com.riziuzi.bamboo.ui.Pal.FUKU_SLEEP, R.drawable.n_sleep, text) } }
                .setOngoing(true)
                .setSilent(true)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                // No button that ends the sleep: one touch in the dark would have taken the alarm away. The page ends it, held.
                .setContentIntent(open)
                .build()
        }
    }
}
