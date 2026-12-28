package com.riziuzi.bamboo.sleep

import android.app.AlarmManager
import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.UserManager
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.riziuzi.bamboo.R
import com.riziuzi.bamboo.core.Rules
import com.riziuzi.bamboo.morning.dawn
import com.riziuzi.bamboo.ui.AppFont
import com.riziuzi.bamboo.ui.Friend
import com.riziuzi.bamboo.ui.Pal
import com.riziuzi.bamboo.ui.TabularDigits
import com.riziuzi.bamboo.ui.bigTime
import com.riziuzi.bamboo.ui.clockText

/**
 * The alarm of a phone that restarted in the night (an update of the phone, or switched off and on). Until the PIN is
 * typed for the first time Android opens no app and shows no app its data, so the alarm of that morning did not ring. The
 * time of the alarm is therefore also kept in the one place that is readable then. Everything here runs in a process of
 * its own (":boot"), rings with the same sounds, and hands over to [SleepService] as soon as the phone is unlocked.
 */
object LockedWake {
    private const val CODE = 4230
    private const val AT = "at"
    private const val RANG = "rang"

    /** An alarm that is later than this does not ring any more: twenty minutes of ringing and the longest "Not yet". */
    const val LATE_MS = (Rules.RING_LIMIT_MINUTES + 40) * 60_000L

    internal fun store(ctx: Context): Context = ctx.createDeviceProtectedStorageContext()
    private fun prefs(ctx: Context) = store(ctx).getSharedPreferences("lockedwake", Context.MODE_PRIVATE)

    /** The PIN was typed since the phone started (or there is none): the app and its data are there. */
    fun unlocked(ctx: Context): Boolean = runCatching { ctx.getSystemService(UserManager::class.java).isUserUnlocked }.getOrDefault(true)

    /** Is this the small process that only knows this alarm? */
    fun ownProcess(): Boolean = Build.VERSION.SDK_INT >= 28 && android.app.Application.getProcessName().endsWith(":boot")

    /** The alarm of this night, and its sounds. */
    fun keep(ctx: Context, atUtc: Long) {
        runCatching {
            prefs(ctx).edit().putLong(AT, atUtc).remove(RANG).apply()
            AlarmSounds.copy(ctx, store(ctx))
        }
    }

    fun clear(ctx: Context) { runCatching { prefs(ctx).edit().clear().apply() } }
    fun at(ctx: Context): Long = runCatching { prefs(ctx).getLong(AT, 0L) }.getOrDefault(0L)

    /** It rang behind the lock, and nobody came. */
    fun rang(ctx: Context): Boolean = runCatching { prefs(ctx).getBoolean(RANG, false) }.getOrDefault(false)
    internal fun markRang(ctx: Context) { prefs(ctx).edit().putBoolean(RANG, true).apply() }

    /** When to ring after a restart at [now]: at its time, at once if that has just passed, or not at all (null). */
    internal fun due(atUtc: Long, now: Long): Long? = when {
        atUtc <= 0L || now - atUtc > LATE_MS -> null
        else -> maxOf(atUtc, now + 3_000L)
    }

    private fun ring(ctx: Context): PendingIntent = PendingIntent.getBroadcast(
        ctx, CODE, Intent(ctx, LockedWakeReceiver::class.java).setAction(LockedWakeReceiver.ACTION_RING), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    internal fun schedule(ctx: Context) {
        val at = due(at(ctx), System.currentTimeMillis()) ?: return
        clockAlarm(ctx, at, ring(ctx))
    }

    /** The phone is unlocked: from here the app's own alarm rings, and this one is not needed any more. */
    fun handOver(ctx: Context) {
        runCatching { ctx.getSystemService(AlarmManager::class.java).cancel(ring(ctx)) }
        runCatching { ctx.stopService(Intent(ctx, LockedWakeService::class.java)) }
    }

    /** An alarm of the phone's clock kind: only such a one may start a service at any time. */
    internal fun clockAlarm(ctx: Context, at: Long, what: PendingIntent) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        val show = PendingIntent.getActivity(ctx, CODE + 1, Intent(ctx, LockedWakeActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        runCatching {
            if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) am.setAlarmClock(AlarmManager.AlarmClockInfo(at, show), what)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, what)
        }
    }

    /** The alarm of the app itself, now. */
    internal fun wakeApp(ctx: Context) = clockAlarm(
        ctx, System.currentTimeMillis() + 300L,
        PendingIntent.getBroadcast(ctx, CODE + 2, Intent(ctx, WakeReceiver::class.java).setAction(WakeReceiver.ACTION), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE),
    )
}

/** The phone has started and is still locked: the alarm of this night is set again. Later it rings here. */
class LockedWakeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_LOCKED_BOOT_COMPLETED -> if (!LockedWake.unlocked(context)) LockedWake.schedule(context)
            ACTION_RING -> if (LockedWake.unlocked(context)) LockedWake.wakeApp(context)
            else runCatching { ContextCompat.startForegroundService(context, Intent(context, LockedWakeService::class.java)) }
        }
    }

    companion object { const val ACTION_RING = "com.riziuzi.bamboo.LOCKED_RING" }
}

/** Rings while the phone still waits for its first PIN, for as long as every alarm rings at the most. */
class LockedWakeService : Service() {
    private val main = Handler(Looper.getMainLooper())
    private var sounds: Sounds? = null
    private var loud: AlarmLoud? = null
    private var over = false

    private val unlock = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (over) return
            over = true
            LockedWake.wakeApp(this@LockedWakeService)
            // The app begins to ring in a moment; until then it goes on here.
            main.postDelayed({ stopSelf() }, 1_800L)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val fine = runCatching {
            SleepService.ensureChannel(this)
            ServiceCompat.startForeground(this, 52, note(), if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0)
        }.isSuccess
        if (!fine) { stopSelf(); return START_NOT_STICKY }
        if (sounds != null) return START_STICKY
        val store = LockedWake.store(this)
        val s = Sounds(store).also { sounds = it }
        loud = AlarmLoud(store) { c -> s.call(c) }.also { it.start(firm = true) }
        s.startWake()
        ContextCompat.registerReceiver(this, unlock, IntentFilter(Intent.ACTION_USER_UNLOCKED), ContextCompat.RECEIVER_NOT_EXPORTED)
        main.postDelayed({ LockedWake.markRang(this); stopSelf() }, Rules.RING_LIMIT_MINUTES * 60_000L)
        return START_STICKY
    }

    /** Shown at once: otherwise Android waits ten seconds with it, and the page of the alarm waits with the note. */
    private fun note(): Notification {
        val page = PendingIntent.getActivity(this, 53, LockedWakeActivity.intent(this), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, "wake").setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE).setSmallIcon(R.drawable.ic_stat_bamboo).setColor(0xFFF2994A.toInt())
            .setContentTitle("Good morning!").setContentText("Unlock the phone to stop the alarm.")
            .setCategory(NotificationCompat.CATEGORY_ALARM).setPriority(NotificationCompat.PRIORITY_MAX).setOngoing(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC).setContentIntent(page).setFullScreenIntent(page, true).build()
    }

    override fun onDestroy() {
        main.removeCallbacksAndMessages(null)
        if (sounds != null) runCatching { unregisterReceiver(unlock) }
        loud?.stop()
        sounds?.release()
        runCatching { getSystemService(NotificationManager::class.java).cancel(52) }
        super.onDestroy()
    }
}

/** The page of that alarm. It knows nothing but the time: the push-ups follow when the phone is unlocked. */
class LockedWakeActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        val none = android.graphics.Color.TRANSPARENT
        enableEdgeToEdge(androidx.activity.SystemBarStyle.dark(none), androidx.activity.SystemBarStyle.dark(none))
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true) }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (LockedWake.unlocked(this)) { finishAndRemoveTask(); return }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) { override fun handleOnBackPressed() {} })
        setContent {
            var now by remember { mutableStateOf(System.currentTimeMillis()) }
            LaunchedEffect(Unit) {
                while (true) {
                    now = System.currentTimeMillis()
                    if (LockedWake.unlocked(this@LockedWakeActivity)) { finishAndRemoveTask(); break }
                    kotlinx.coroutines.delay(500)
                }
            }
            LockedWakeScreen(clockText(now)) { getSystemService(KeyguardManager::class.java).requestDismissKeyguard(this, null) }
        }
    }

    /** The volume keys do not end an alarm. */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean =
        event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN || event.keyCode == KeyEvent.KEYCODE_VOLUME_MUTE || super.dispatchKeyEvent(event)

    companion object {
        fun intent(ctx: Context): Intent = Intent(ctx, LockedWakeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NO_USER_ACTION)
    }
}

@Composable
internal fun LockedWakeScreen(clock: String, onUnlock: () -> Unit) {
    // Nothing here may ask for a setting: they cannot be read before the first PIN.
    CompositionLocalProvider(LocalInspectionMode provides true) {
        Box(Modifier.fillMaxSize().background(Color(0xFF2B4374)).testTag("locked-wake")) {
            Canvas(Modifier.fillMaxSize()) { scale(size.width / 400f, size.height / 860f, androidx.compose.ui.geometry.Offset.Zero) { dawn(.62f, 0f) } }
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.height(64.dp))
                Text(bigTime(clock), color = Color.White, style = TabularDigits.copy(fontSize = 84.sp, fontWeight = FontWeight.Bold))
                Spacer(Modifier.height(6.dp))
                Text("Unlock the phone, then start the push-ups.", color = Color.White, fontSize = 20.sp, lineHeight = 26.sp, fontFamily = AppFont, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                Spacer(Modifier.weight(1f))
                Friend(Pal.TOKI_WHISTLE, Modifier.size(210.dp))
                Spacer(Modifier.height(40.dp))
                Box(
                    Modifier.fillMaxWidth().height(62.dp).clip(RoundedCornerShape(22.dp)).background(Color(0xFFFFD65A)).clickable(onClick = onUnlock).testTag("locked-unlock"),
                    contentAlignment = Alignment.Center,
                ) { Text("Unlock", color = Color(0xFF4A3204), fontSize = 20.sp, fontFamily = AppFont, fontWeight = FontWeight.ExtraBold) }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun LockedWakeScreenPreview() = LockedWakeScreen("6:30 am") {}
