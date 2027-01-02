package com.riziuzi.bamboo.phone

import android.app.AlarmManager
import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.riziuzi.bamboo.R
import com.riziuzi.bamboo.core.BlockType
import com.riziuzi.bamboo.data.BambooDb
import com.riziuzi.bamboo.focus.Notifications
import com.riziuzi.bamboo.sleep.SleepEngine
import com.riziuzi.bamboo.sleep.SleepService
import com.riziuzi.bamboo.ui.MainActivity
import com.riziuzi.bamboo.voice.VoiceLog
import com.riziuzi.bamboo.web.Choices
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate
import java.time.ZoneId

/** The minutes of one visit to a video app, second by second. Only what is really looked at counts: a dark or locked screen does not. */
object KuroSit {
    /** After "Four more minutes" Kuro is as large as four minutes before. */
    const val MORE = 4
    private const val STEP = 3_000L
    private var ms = 0L
    private var back = 0
    private var last = 0L

    fun begin() { ms = 0L; back = 0; last = 0L }

    /** One look at [now]; [counts]: the app is in front and the screen is lit and unlocked. */
    fun look(ctx: Context, now: Long, counts: Boolean) {
        val d = if (counts && last > 0L) (now - last).coerceIn(0L, STEP) else 0L
        last = if (counts) now else 0L
        if (d == 0L) return
        ms += d
        Videos.change(ctx) { it.copy(ms = it.ms + d) }
    }

    val minutes: Int get() = (ms / 60_000L).toInt()

    /** The same size in videos: four minutes are about ten of them. */
    val size: Int get() = ((minutes - back) * 2.5f).toInt().coerceAtLeast(0)

    /** What the closing page says: the minutes of this visit, or the number of videos. [size] is only how large Kuro is. */
    fun told(inMinutes: Boolean, videos: Int) = if (inMinutes) "$minutes min" else "$videos"

    fun more() { back += MORE }
}

/**
 * Notices that one of the video apps ([Videos.APPS]) was opened, and brings Kuro there. It runs only after Kuro was switched on and its page was agreed
 * to, and rests while the screen is dark, during a study block and at night. Its quiet notification
 * can stop it. It is a service of its own, so a build can leave it out (-Pkuro=false).
 */
class KuroWatch : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val poke = Channel<Unit>(Channel.CONFLATED)
    private var job: Job? = null
    private var held = 0
    private val screen = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) { poke.trySend(Unit) }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        live = this
        ContextCompat.registerReceiver(this, screen, IntentFilter().apply { addAction(Intent.ACTION_USER_PRESENT); addAction(Intent.ACTION_SCREEN_ON); addAction(Intent.ACTION_SCREEN_OFF) }, ContextCompat.RECEIVER_EXPORTED)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (held == 0) own()
        if (intent?.action == STOP) { Choices.set(this, "videos", false); KuroOverlay.leave(); VoiceLog.add("kuro:stopped") }
        if (!due(this)) { end(); return START_NOT_STICKY }
        if (job?.isActive != true) job = scope.launch { watch() }
        return START_STICKY
    }

    private suspend fun watch() {
        val power = getSystemService(PowerManager::class.java)
        val keys = getSystemService(KeyguardManager::class.java)
        var front: String? = null
        var from = System.currentTimeMillis() - 60 * 60_000L
        var asked = 0L
        var rests = false
        /** True: something changed (the screen, a block, the switch). */
        suspend fun rest(ms: Long) { if (withTimeoutOrNull(ms) { poke.receive() } != null) asked = 0L }
        while (scope.isActive) {
            val now = System.currentTimeMillis()
            if (now - asked >= 10_000L) {
                asked = now
                if (!due(this)) { KuroOverlay.leave(); end(); return }
                val r = BambooDb.get(this).dao().runningBlockOf(BlockType.FOCUS.name) != null || SleepEngine.state(this) != null
                if (r && !rests) KuroOverlay.leave()
                rests = r
                if (r) share() else if (held != ID) own()
            }
            if (rests) { rest(10_000L); continue }
            if (power?.isInteractive != true || keys?.isKeyguardLocked == true) { rest(5 * 60_000L); continue }
            front = withContext(Dispatchers.Default) { AppGuard.front(this@KuroWatch, from, now, front) }
            from = now - 5_000L
            val app = front?.takeIf { it in Videos.APPS }
            if (app != null && !KuroOverlay.showing() && now - dismissed > 4_000L) KuroOverlay.sitMinutes(this, app)
            rest(1_000L)
        }
    }

    private fun hold(id: Int, n: Notification) {
        runCatching { ServiceCompat.startForeground(this, id, n, if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0) }
            .onSuccess { held = id }.onFailure { VoiceLog.add("kuro:no-foreground:${it.javaClass.simpleName}") }
    }

    private fun own() = hold(ID, note(this))

    /** Beside a block or a night Android still wants a notification for this service. It joins the one that is there, so only one is seen. */
    private fun share() {
        val n = getSystemService(NotificationManager::class.java).activeNotifications.firstOrNull { it.id == Notifications.FOCUS_ID || it.id == SleepService.NOTIF_ID } ?: return
        if (held != n.id) hold(n.id, n.notification)
    }

    private fun end() {
        job?.cancel(); job = null
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(screen) }
        scope.cancel()
        if (live === this) live = null
        super.onDestroy()
    }

    /** Midnight after "Stop counting for today". */
    class Again : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = ensure(context)
    }

    companion object {
        const val ID = 72
        private const val CHANNEL = "kuro"
        private const val STOP = "com.riziuzi.bamboo.phone.KURO_STOP"
        private const val CODE = 4720
        private var live: KuroWatch? = null

        /** When Kuro was obeyed last: Bamboo needs a moment to come to the front. */
        @Volatile private var dismissed = 0L
        fun obeyed() { dismissed = System.currentTimeMillis() }

        /** Whether this build has the watcher at all. */
        fun can(ctx: Context): Boolean = runCatching { ctx.packageManager.getServiceInfo(ComponentName(ctx, KuroWatch::class.java), 0) != null }.getOrDefault(false)

        /** Kuro is on, its page was agreed to, and he may look and sit on top. A build that counts single videos does not need it. */
        fun due(ctx: Context): Boolean = Videos.wanted(ctx) && AskFirst.agreed(ctx, What.KURO) && !Videos.quietToday(ctx) &&
            Settings.canDrawOverlays(ctx) && AppGuard.allowed(ctx) && !Videos.counts(ctx)

        /** Starts it if it should run and does not; it also comes back after a restart, an update, and when the phone closed Bamboo. */
        fun ensure(ctx: Context) {
            if (live != null) { look(); return }
            if (!due(ctx) || !can(ctx)) return
            runCatching { ContextCompat.startForegroundService(ctx, Intent(ctx, KuroWatch::class.java)) }.onFailure { VoiceLog.add("kuro:not-started:${it.javaClass.simpleName}") }
        }

        /** A block or a night began or ended, or a switch was changed: it looks at once. */
        fun look() { live?.poke?.trySend(Unit) }

        /** "Stop counting for today": until midnight. */
        fun quiet(ctx: Context) {
            Choices.setText(ctx, "videosquiet", LocalDate.now().toString())
            KuroOverlay.leave()
            look()
            val at = LocalDate.now().plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
            runCatching { ctx.getSystemService(AlarmManager::class.java).setExact(AlarmManager.RTC, at, PendingIntent.getBroadcast(ctx, CODE, Intent(ctx, Again::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)) }
        }

        private fun note(ctx: Context): Notification {
            val nm = ctx.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Kuro", NotificationManager.IMPORTANCE_LOW).apply { description = "Shows that Kuro is on."; setShowBadge(false) })
            return NotificationCompat.Builder(ctx, CHANNEL).setSmallIcon(R.drawable.ic_stat_bamboo).setContentTitle("Kuro is on").setContentText("Kuro comes when you open a video app.")
                .setSilent(true).setOngoing(true).setShowWhen(false)
                .setContentIntent(PendingIntent.getActivity(ctx, CODE + 1, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra("open", "coach/kuro"), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
                .addAction(0, "Stop", PendingIntent.getService(ctx, CODE + 2, Intent(ctx, KuroWatch::class.java).setAction(STOP), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
                .build()
        }
    }
}
