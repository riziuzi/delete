package com.riziuzi.bamboo.sleep

import android.app.Notification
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
import com.riziuzi.bamboo.core.Rules
import com.riziuzi.bamboo.ui.PushupGateActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Round 14 (your note: the tried alarm stopped when the app was cleared): Try the alarm now rings from a service, as
 * the real alarm does. Round 15 (your note: it still stopped, and no note came up): leave the push-up screen (Home,
 * Back, another app) and a note pops up, every time; clear Bamboo and it keeps ringing, and if the phone kills Bamboo
 * anyway a [RingWatch] starts it again within half a minute. Only the push-ups end it (or, for a test only, holding
 * the red "test" mark). Nothing is saved, and the real alarm always wins.
 */
class TestAlarmService : Service() {
    private val main = Handler(Looper.getMainLooper())
    private var sounds: Sounds? = null
    private var watch: RingWatch? = null
    private val limit = Runnable { end() }

    /** Round 16: the push-up screen was left and is still not back: it opens again by itself. */
    private val popBack = Runnable {
        if (TestAlarm.flow.value == null || AlarmGuard.gateShown) return@Runnable
        AwayNote.show(this, test = true)
        ScreenPop.open(this, PushupGateActivity.test(this))
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        SleepService.ensureChannel(this)
        sounds = Sounds(this)
        watch = RingWatch(this, test = true)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        if (action == ACTION_STOP) { end(); return START_NOT_STICKY }
        if (!foreground()) { stopSelf(); return START_NOT_STICKY }
        val s = TestAlarm.flow.value
        when (action) {
            ACTION_START -> if (s == null) ring()
            // Started again after the phone killed Bamboo (by the ring watch, or by Android itself with no action):
            // ring again, and bring the note (and with it the push-up screen) back.
            ACTION_RESTART, null -> if (s == null) {
                ring()
                AwayNote.show(this, test = true)
                ScreenPop.open(this, PushupGateActivity.test(this))
            }
            ACTION_AWAY -> if (s != null) leftGate()
            ACTION_FACE_SEEN -> if (s != null && !s.firstRep) sounds?.hush()
            ACTION_FACE_GONE -> sounds?.unhush()
            ACTION_FIRST_REP -> if (s != null) {
                TestAlarm.flow.value = s.copy(firstRep = true, quietUntil = null)
                sounds?.stopWake()
            }
            ACTION_QUIET -> if (s != null && !s.firstRep && s.quietUntil == null) {
                TestAlarm.flow.value = s.copy(quietUntil = System.currentTimeMillis() + SleepEngine.QUIET_MS)
                sounds?.quietMinute(SleepEngine.QUIET_MS) {
                    val now = TestAlarm.flow.value ?: return@quietMinute
                    TestAlarm.flow.value = now.copy(quietUntil = null)
                    if (!now.firstRep) sounds?.resumeWake()
                }
            }
        }
        return START_STICKY
    }

    private fun ring() {
        TestAlarm.flow.value = TestAlarm.State()
        AlarmGuard.ringing(this, true)
        sounds?.startWake()
        watch?.start()
        main.removeCallbacks(limit)
        main.postDelayed(limit, Rules.RING_LIMIT_MINUTES * 60_000L)
    }

    /** Cleared from the recent apps: it keeps ringing, the note says when it comes back, and it does. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        if (TestAlarm.flow.value != null) leftGate()
        super.onTaskRemoved(rootIntent)
    }

    /**
     * Round 16 (your notes): left or cleared, a note says at once "back in 15 s" and counts down; then the push-up
     * screen opens again by itself, with the sun. Killed meanwhile, the ring watch's alarm brings it back then.
     */
    private fun leftGate() {
        val at = watch?.soon() ?: (System.currentTimeMillis() + RingWatch.BACK_MS)
        AwayNote.show(this, test = true, backAt = at)
        main.removeCallbacks(popBack)
        main.postDelayed(popBack, (at - System.currentTimeMillis()).coerceAtLeast(0L))
    }

    private fun foreground(): Boolean = try {
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        ServiceCompat.startForeground(this, NOTIF_ID, note(this), type)
        true
    } catch (e: Exception) {
        false
    }

    private fun end() {
        AlarmGuard.ringing(this, false)
        main.removeCallbacksAndMessages(null)
        watch?.stop()
        sounds?.stopWake()
        AwayNote.hide(this)
        TestAlarm.flow.value = null
        runCatching { ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE) }
        stopSelf()
    }

    override fun onDestroy() {
        main.removeCallbacksAndMessages(null)
        sounds?.release()
        TestAlarm.flow.value = null
        super.onDestroy()
    }

    companion object {
        const val NOTIF_ID = 4120
        const val ACTION_START = "com.riziuzi.bamboo.TEST_ALARM_START"
        const val ACTION_RESTART = "com.riziuzi.bamboo.TEST_ALARM_RESTART"
        const val ACTION_AWAY = "com.riziuzi.bamboo.TEST_ALARM_AWAY"
        const val ACTION_FACE_SEEN = "com.riziuzi.bamboo.TEST_ALARM_FACE_SEEN"
        const val ACTION_FACE_GONE = "com.riziuzi.bamboo.TEST_ALARM_FACE_GONE"
        const val ACTION_FIRST_REP = "com.riziuzi.bamboo.TEST_ALARM_FIRST_REP"
        const val ACTION_QUIET = "com.riziuzi.bamboo.TEST_ALARM_QUIET"
        const val ACTION_STOP = "com.riziuzi.bamboo.TEST_ALARM_STOP"

        /** The service's own quiet note, there while it rings; the one that pops up when you leave is [AwayNote]. */
        internal fun note(ctx: Context): Notification {
            val gate = PendingIntent.getActivity(
                ctx, 41, PushupGateActivity.test(ctx),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            return NotificationCompat.Builder(ctx, "sleep")
                .setSmallIcon(R.drawable.ic_stat_bamboo)
                .setContentTitle("Test alarm")
                .setContentText(AwayNote.stopLine(ctx, test = true))
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setSilent(true)
                .setOngoing(true)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setContentIntent(gate)
                .build()
        }
    }
}

/** The tried alarm's state while it rings (kept by [TestAlarmService]); null when it isn't ringing. */
object TestAlarm {
    /** A test asks for 3 push-ups; none when Settings asks for none, so that morning can be tried too. */
    fun pushups(ctx: Context): Int = if (WakePushups.now(ctx) == 0) 0 else 3

    /** [reps]: push-ups done so far, kept when the push-up screen is left and opened again. */
    data class State(val firstRep: Boolean = false, val quietUntil: Long? = null, val reps: Int = 0)

    internal val flow = MutableStateFlow<State?>(null)
    val state: StateFlow<State?> get() = flow

    private fun send(ctx: Context, action: String) {
        runCatching { ContextCompat.startForegroundService(ctx, Intent(ctx, TestAlarmService::class.java).setAction(action)) }
    }

    fun start(ctx: Context) = send(ctx, TestAlarmService.ACTION_START)
    fun faceSeen(ctx: Context) = send(ctx, TestAlarmService.ACTION_FACE_SEEN)
    fun faceGone(ctx: Context) = send(ctx, TestAlarmService.ACTION_FACE_GONE)
    fun firstRep(ctx: Context) = send(ctx, TestAlarmService.ACTION_FIRST_REP)
    fun quiet(ctx: Context) = send(ctx, TestAlarmService.ACTION_QUIET)

    /** The ring watch went off: Bamboo had been killed while a test rang. */
    internal fun restart(ctx: Context) = send(ctx, TestAlarmService.ACTION_RESTART)

    /** The push-up screen left while it rings: the note pops up, counting down to its return. */
    fun away(ctx: Context) {
        if (flow.value != null) send(ctx, TestAlarmService.ACTION_AWAY)
    }

    fun setReps(n: Int) {
        flow.value?.let { if (it.reps != n) flow.value = it.copy(reps = n) }
    }

    fun stop(ctx: Context) {
        if (flow.value == null) return
        runCatching { ctx.startService(Intent(ctx, TestAlarmService::class.java).setAction(TestAlarmService.ACTION_STOP)) }
        flow.value = null
    }
}
