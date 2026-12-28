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
import com.riziuzi.bamboo.morning.MornEq
import com.riziuzi.bamboo.morning.Morning
import com.riziuzi.bamboo.morning.NotYet
import com.riziuzi.bamboo.morning.SoftMusic
import com.riziuzi.bamboo.morning.SoftWakeActivity
import com.riziuzi.bamboo.morning.Trial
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
    private var soft: SoftMusic? = null

    /** The tried morning's alarm time has come. */
    private val softOver = Runnable { if (TestAlarm.flow.value?.soft == true) { ring(); openGate() } }
    private val limit = Runnable { end() }

    /** As in the real alarm: silent after the bubbles, and no push-up came. */
    private val silentOver = Runnable {
        val s = TestAlarm.flow.value ?: return@Runnable
        TestAlarm.flow.value = s.copy(silentUntil = null)
        if (s.firstRep) return@Runnable
        sounds?.dim(1f)
        openGate()
    }

    /** Round 16: the push-up screen was left and is still not back: it opens again by itself. */
    private val popBack = Runnable {
        if (TestAlarm.flow.value == null || AlarmGuard.gateShown) return@Runnable
        AwayNote.show(this, test = true)
        openGate()
    }

    /** As in the real alarm: the volume of the phone, and phone calls. */
    private var loud: AlarmLoud? = null
    private var openLater = false

    private fun onCall(now: Boolean) {
        sounds?.call(now)
        soft?.call = now
        if (!now && openLater) { openLater = false; if (TestAlarm.flow.value != null) openGate() }
    }

    private fun openGate() {
        if (loud?.inCall == true) { openLater = true; return }
        ScreenPop.open(this, PushupGateActivity.test(this))
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        SleepService.ensureChannel(this)
        sounds = Sounds(this)
        watch = RingWatch(this, test = true)
        loud = AlarmLoud(this, ::onCall)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        if (action == ACTION_STOP) { end(); return START_NOT_STICKY }
        if (!foreground()) { stopSelf(); return START_NOT_STICKY }
        val s = TestAlarm.flow.value
        when (action) {
            ACTION_START -> if (s == null) ring()
            // The whole morning in seconds: the soft music first, then the alarm, and minutes that last two seconds.
            // With "in" it waits first, so that the phone can be locked and laid down.
            ACTION_MORNING -> { quietAll(); awake(); main.postDelayed({ softStart() }, intent.getLongExtra("in", 0L)) }
            ACTION_DONE -> { learned(); end() }
            ACTION_SOFTER -> soft?.let { TestAlarm.flow.value = s?.copy(calmer = it.softer()) }
            ACTION_UP -> if (s != null) {
                TestAlarm.flow.value = s.copy(up = true, upAt = s.upAt ?: System.currentTimeMillis())
                if (s.soft) { sounds?.hush(); ring(up = true); ScreenPop.open(this, PushupGateActivity.test(this)) }
            }
            ACTION_NOT_YET -> if (s != null && !s.firstRep && s.quietUntil == null) {
                val m = intent.getDoubleExtra("minutes", 1.0).coerceIn(0.0, NotYet.next(s.given, s.last))
                if (m > 0) {
                    val now = System.currentTimeMillis()
                    val ms = (m * TestAlarm.MINUTE_MS).toLong().coerceAtLeast(1_500)
                    TestAlarm.flow.value = s.copy(quietUntil = now + ms, quietMs = ms, given = s.given + m, last = m)
                    play(s.calmer) { .5 + .5 * (System.currentTimeMillis() - now) / ms }
                    sounds?.quietMinute(ms) {
                        soft?.stop(1_500)
                        val q = TestAlarm.flow.value ?: return@quietMinute
                        TestAlarm.flow.value = q.copy(quietUntil = null)
                        if (!q.firstRep) sounds?.resumeWake()
                    }
                }
            }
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
            ACTION_LEVEL -> if (s != null && !s.firstRep) {
                val v = intent.getFloatExtra("level", 1f)
                val ms = intent.getLongExtra("ms", 0L)
                main.removeCallbacks(silentOver)
                TestAlarm.flow.value = s.copy(silentUntil = if (v <= 0f) System.currentTimeMillis() + ms else null)
                sounds?.dim(v)
                if (v <= 0f) main.postDelayed(silentOver, ms)
            }
            ACTION_FIRST_REP -> if (s != null) {
                main.removeCallbacks(silentOver)
                TestAlarm.flow.value = s.copy(firstRep = true, quietUntil = null, silentUntil = null, upAt = s.upAt ?: System.currentTimeMillis())
                sounds?.stopWake()
                soft?.stop(800)
            }
            ACTION_QUIET -> if (s != null && !s.firstRep && s.quietUntil == null) {
                TestAlarm.flow.value = s.copy(quietUntil = System.currentTimeMillis() + SleepEngine.QUIET_MS, quietMs = SleepEngine.QUIET_MS)
                sounds?.quietMinute(SleepEngine.QUIET_MS) {
                    val now = TestAlarm.flow.value ?: return@quietMinute
                    TestAlarm.flow.value = now.copy(quietUntil = null)
                    if (!now.firstRep) sounds?.resumeWake()
                }
            }
        }
        return START_STICKY
    }

    private fun play(calmer: Int, where: () -> Double) {
        soft?.release()
        soft = SoftMusic(this, Morning.softSet(this), TestAlarm.flow.value?.plan?.loud ?: Trial.next(this).loud).also { m -> m.call = loud?.inCall == true; repeat(calmer) { m.softer() }; m.start(where) }
    }

    /** The real alarm is set with Android. A test only counts, and a locked phone would stop counting. */
    private var held: android.os.PowerManager.WakeLock? = null
    private fun awake() {
        held = held ?: getSystemService(android.os.PowerManager::class.java).newWakeLock(android.os.PowerManager.PARTIAL_WAKE_LOCK, "bamboo:test").apply { setReferenceCounted(false) }
        held?.acquire(6 * 60_000L)
    }

    private fun quietAll() {
        main.removeCallbacksAndMessages(null)
        sounds?.stopWake()
        soft?.release()
        TestAlarm.flow.value = null
    }

    private fun softStart() {
        val from = System.currentTimeMillis()
        val plan = Trial.next(this)
        val ms = plan.music * TestAlarm.MINUTE_MS
        TestAlarm.flow.value = TestAlarm.State(softFrom = from, alarmAt = from + ms, soft = plan.music > 0, plan = plan, last = plan.pull)
        // Without the pre-alarm music the alarm itself is the first sound.
        if (plan.music == 0) { ring(); openGate(); return }
        loud?.start(firm = false)
        play(0) { (System.currentTimeMillis() - from).toDouble() / ms }
        main.postDelayed(softOver, ms)
        ScreenPop.open(this, SoftWakeActivity.intent(this, test = true))
    }

    private fun ring(up: Boolean = false) {
        main.removeCallbacks(softOver)
        soft?.stop(3_000)
        val before = TestAlarm.flow.value
        TestAlarm.flow.value = TestAlarm.State(
            morning = before?.plan != null, up = up, plan = before?.plan, softFrom = before?.softFrom ?: 0, alarmAt = before?.alarmAt ?: 0,
            calmer = before?.calmer ?: 0, given = before?.given ?: 0.0, last = before?.last ?: 5.0, upAt = before?.upAt,
        )
        before?.plan?.let { sounds?.joinMs = (it.rise * TestAlarm.MINUTE_MS).toLong() }
        AlarmGuard.ringing(this, true)
        loud?.start(firm = true)
        sounds?.startWake()
        watch?.start()
        main.removeCallbacks(limit)
        main.postDelayed(limit, Rules.RING_LIMIT_MINUTES * 60_000L)
    }

    /** Cleared from the recent apps: it keeps ringing, the note says when it comes back, and it does. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        if (TestAlarm.flow.value != null && !com.riziuzi.bamboo.morning.SoftWakeActivity.root(rootIntent)) leftGate()
        super.onTaskRemoved(rootIntent)
    }

    /**
     * Round 16 (your notes): left or cleared, a note says at once "back in 15 s" and counts down; then the push-up
     * screen opens again by itself, with the sun. Killed meanwhile, the ring watch's alarm brings it back then.
     */
    private fun leftGate() {
        // While the soft music plays nothing has to come back: the alarm opens its own screen.
        if (TestAlarm.flow.value?.soft == true) return
        val at = maxOf(watch?.soon() ?: (System.currentTimeMillis() + RingWatch.BACK_MS), AlarmGuard.errandUntil)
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

    /** The push-ups are done: the tried morning is added to the test's own learning. */
    private fun learned() {
        val s = TestAlarm.flow.value ?: return
        val plan = s.plan ?: return
        val up = s.upAt ?: System.currentTimeMillis()
        fun minutes(ms: Long) = ms.toDouble() / TestAlarm.MINUTE_MS
        // As in a real morning without the music: ten minutes are added, so that the numbers stay comparable.
        Trial.done(this, plan, minutes(up - s.softFrom) + if (plan.music == 0) MornEq.X().music else 0.0, minutes(up - s.alarmAt), s.calmer > 0 || s.given > 0 || up < s.alarmAt, s.given)
    }

    private fun end() {
        AlarmGuard.ringing(this, false)
        loud?.stop()
        main.removeCallbacksAndMessages(null)
        watch?.stop()
        sounds?.stopWake()
        soft?.release()
        AwayNote.hide(this)
        TestAlarm.flow.value = null
        runCatching { ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE) }
        stopSelf()
    }

    override fun onDestroy() {
        main.removeCallbacksAndMessages(null)
        soft?.release()
        sounds?.release()
        TestAlarm.flow.value = null
        held?.release()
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
        const val ACTION_MORNING = "com.riziuzi.bamboo.TEST_MORNING"
        const val ACTION_SOFTER = "com.riziuzi.bamboo.TEST_SOFTER"
        const val ACTION_UP = "com.riziuzi.bamboo.TEST_UP"
        const val ACTION_NOT_YET = "com.riziuzi.bamboo.TEST_NOT_YET"
        const val ACTION_LEVEL = "com.riziuzi.bamboo.TEST_LEVEL"
        const val ACTION_DONE = "com.riziuzi.bamboo.TEST_DONE"

        /** The service's own quiet note, there while it rings; the one that pops up when you leave is [AwayNote]. */
        internal fun note(ctx: Context): Notification {
            val gate = PendingIntent.getActivity(
                ctx, 41, PushupGateActivity.test(ctx),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            return NotificationCompat.Builder(ctx, "sleep").setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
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
    /** A test asks for 3 push-ups, or for all of them if that is chosen on the Test page; none when Settings asks for none. */
    fun pushups(ctx: Context): Int = Trial.push(ctx)

    /** [reps]: push-ups done so far, kept when the push-up screen is left and opened again. */
    data class State(
        val firstRep: Boolean = false, val quietUntil: Long? = null, val reps: Int = 0,
        /** The soft music of a tried morning plays, from [softFrom] to [alarmAt]. */
        val soft: Boolean = false, val softFrom: Long = 0, val alarmAt: Long = 0, val calmer: Int = 0,
        /** The whole morning is tried (with the game and the reading), and "I am up" was touched before the alarm. */
        val morning: Boolean = false, val up: Boolean = false,
        val given: Double = 0.0, val last: Double = 5.0, val quietMs: Long = SleepEngine.QUIET_MS,
        /** Silent until then, because of the bubbles. */
        val silentUntil: Long? = null,
        /** The tried morning's numbers, and when the person was up. */
        val plan: Trial.Plan? = null, val upAt: Long? = null,
        /** One number for each try, so that the screen knows what was already done in it. */
        val id: Long = System.nanoTime(),
    )

    /** One minute of a tried morning lasts two seconds. */
    const val MINUTE_MS = 2_000L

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
    fun morning(ctx: Context, inMs: Long = 0) {
        runCatching { ContextCompat.startForegroundService(ctx, Intent(ctx, TestAlarmService::class.java).setAction(TestAlarmService.ACTION_MORNING).putExtra("in", inMs)) }
    }

    /** The push-ups are done: the test learns from this morning, and ends. */
    fun done(ctx: Context) {
        if (flow.value == null) return
        runCatching { ContextCompat.startForegroundService(ctx, Intent(ctx, TestAlarmService::class.java).setAction(TestAlarmService.ACTION_DONE)) }
    }
    fun softer(ctx: Context) = send(ctx, TestAlarmService.ACTION_SOFTER)
    fun up(ctx: Context) = send(ctx, TestAlarmService.ACTION_UP)
    fun level(ctx: Context, v: Float, ms: Long) {
        runCatching { ContextCompat.startForegroundService(ctx, Intent(ctx, TestAlarmService::class.java).setAction(TestAlarmService.ACTION_LEVEL).putExtra("level", v).putExtra("ms", ms)) }
    }
    fun notYet(ctx: Context, minutes: Double) {
        runCatching { ContextCompat.startForegroundService(ctx, Intent(ctx, TestAlarmService::class.java).setAction(TestAlarmService.ACTION_NOT_YET).putExtra("minutes", minutes)) }
    }

    /** Also a test that still waits for its beginning. */
    fun cancel(ctx: Context) {
        runCatching { ctx.startService(Intent(ctx, TestAlarmService::class.java).setAction(TestAlarmService.ACTION_STOP)) }
        flow.value = null
    }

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
