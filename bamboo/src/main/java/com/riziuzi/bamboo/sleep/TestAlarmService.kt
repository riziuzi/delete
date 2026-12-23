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
 * the real alarm does. Leave the push-up screen and it keeps ringing, and a silent "do the push-ups" note pops up;
 * clear Bamboo from the recent apps and it still rings (if the phone kills it anyway, it starts again by itself). Only
 * the push-ups, or Back on the test screen, end it. Nothing is saved, and the real alarm always wins.
 */
class TestAlarmService : Service() {
    private val main = Handler(Looper.getMainLooper())
    private var sounds: Sounds? = null
    private val limit = Runnable { end() }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        SleepService.ensureChannel(this)
        sounds = Sounds(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        if (action == ACTION_STOP) { end(); return START_NOT_STICKY }
        if (!foreground(away = action == ACTION_AWAY)) { stopSelf(); return START_NOT_STICKY }
        val s = TestAlarm.flow.value
        when (action) {
            // Started from the screen, or (no action) again by Android after it had to stop the app.
            ACTION_START, null -> if (s == null) {
                TestAlarm.flow.value = TestAlarm.State()
                sounds?.startWake()
                main.removeCallbacks(limit)
                main.postDelayed(limit, Rules.RING_LIMIT_MINUTES * 60_000L)
            }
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

    /** Cleared from the recent apps: it keeps ringing, and the note comes up so the way back is one tap. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        if (TestAlarm.flow.value != null) foreground(away = true)
        super.onTaskRemoved(rootIntent)
    }

    private fun foreground(away: Boolean): Boolean = try {
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        ServiceCompat.startForeground(this, NOTIF_ID, note(this, away), type)
        true
    } catch (e: Exception) {
        false
    }

    private fun end() {
        main.removeCallbacksAndMessages(null)
        sounds?.stopWake()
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
        const val ACTION_AWAY = "com.riziuzi.bamboo.TEST_ALARM_AWAY"
        const val ACTION_FACE_SEEN = "com.riziuzi.bamboo.TEST_ALARM_FACE_SEEN"
        const val ACTION_FACE_GONE = "com.riziuzi.bamboo.TEST_ALARM_FACE_GONE"
        const val ACTION_FIRST_REP = "com.riziuzi.bamboo.TEST_ALARM_FIRST_REP"
        const val ACTION_QUIET = "com.riziuzi.bamboo.TEST_ALARM_QUIET"
        const val ACTION_STOP = "com.riziuzi.bamboo.TEST_ALARM_STOP"

        /**
         * The note: quiet (low) while the push-up screen is open; on the alarm channel once you leave it, so it pops
         * up. Either way it makes no sound of its own (the bamboo is already ringing).
         */
        internal fun note(ctx: Context, away: Boolean): Notification {
            val gate = PendingIntent.getActivity(
                ctx, 41, PushupGateActivity.test(ctx),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            return NotificationCompat.Builder(ctx, if (away) "wake" else "sleep")
                .setSmallIcon(R.drawable.ic_stat_bamboo)
                .setContentTitle("Test alarm")
                .setContentText("Do ${TestAlarm.PUSHUPS} push-ups to stop it")
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setPriority(if (away) NotificationCompat.PRIORITY_MAX else NotificationCompat.PRIORITY_LOW)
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
    const val PUSHUPS = 3

    data class State(val firstRep: Boolean = false, val quietUntil: Long? = null)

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

    /** The push-up screen left while it rings: the note pops up. */
    fun away(ctx: Context) {
        if (flow.value == null) return
        runCatching { ctx.getSystemService(NotificationManager::class.java).notify(TestAlarmService.NOTIF_ID, TestAlarmService.note(ctx, away = true)) }
    }

    fun stop(ctx: Context) {
        if (flow.value == null) return
        runCatching { ctx.startService(Intent(ctx, TestAlarmService::class.java).setAction(TestAlarmService.ACTION_STOP)) }
        flow.value = null
    }
}
