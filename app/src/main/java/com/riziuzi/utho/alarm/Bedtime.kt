package com.riziuzi.utho.alarm

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.riziuzi.utho.core.AlarmTime
import com.riziuzi.utho.core.t
import com.riziuzi.utho.data.Prefs
import com.riziuzi.utho.ui.BedtimeActivity
import java.time.ZonedDateTime

/**
 * Bedtime: at the set time a "Put the phone down" screen counts down 5 minutes. If the phone is still in use
 * then, the alarm rings until the phone lies face down.
 */
object Bedtime {
    const val ACTION_BEDTIME = "com.riziuzi.utho.BEDTIME"
    const val ACTION_BEDTIME_CHECK = "com.riziuzi.utho.BEDTIME_CHECK"
    const val GRACE_MS = 5 * 60_000L
    private const val REQ = 21
    private const val REQ_CHECK = 22

    /** When the last "put the phone down" countdown ends (for the countdown screen). */
    fun checkAt(ctx: Context): Long = ctx.getSharedPreferences("utho", Context.MODE_PRIVATE).getLong("bedCheckAt", 0L)

    private fun setCheckAt(ctx: Context, at: Long) =
        ctx.getSharedPreferences("utho", Context.MODE_PRIVATE).edit().putLong("bedCheckAt", at).apply()

    fun nextMs(ctx: Context): Long? {
        val p = Prefs(ctx)
        if (!p.bedtimeOn || !p.setupDone) return null
        return AlarmTime.next(ZonedDateTime.now(), p.sleepMin / 60, p.sleepMin % 60, 0).toInstant().toEpochMilli()
    }

    fun schedule(ctx: Context) {
        AlarmScheduler.quiet(ctx, ACTION_BEDTIME, REQ, nextMs(ctx))
    }

    /** Bedtime now: the countdown screen, and a look at the phone in 5 minutes ([graceMs] shorter in a test). */
    fun start(ctx: Context, graceMs: Long = GRACE_MS) {
        val lang = Prefs(ctx).lang
        val at = System.currentTimeMillis() + graceMs
        setCheckAt(ctx, at)
        AlarmScheduler.quiet(ctx, ACTION_BEDTIME_CHECK, REQ_CHECK, at)
        val n = Notifications.fullScreen(
            ctx, Notifications.ID_BEDTIME, Notifications.CH_ALARM,
            lang.t("Bedtime · put the phone down", "Sone ka time · phone rakh dein"),
            lang.t("The alarm rings if the phone is still in use in 5 minutes", "5 minute baad bhi phone chala to alarm bajega"),
            BedtimeActivity.intent(ctx, ring = false), NotificationCompat.CATEGORY_REMINDER,
        )
        Notifications.post(ctx, Notifications.ID_BEDTIME, n)
        // While the phone is in use Android shows only a banner; open the screen where allowed.
        if (ctx.getSystemService(PowerManager::class.java)?.isInteractive == true) {
            runCatching { ctx.startActivity(BedtimeActivity.intent(ctx, ring = false).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
    }

    fun onAlarm(ctx: Context) {
        schedule(ctx)
        start(ctx)
    }

    /** 5 minutes later: still using the phone? Then ring until it lies face down. */
    fun onCheck(ctx: Context) {
        Notifications.cancel(ctx, Notifications.ID_BEDTIME)
        val inUse = ctx.getSystemService(PowerManager::class.java)?.isInteractive == true
        if (inUse) runCatching { ContextCompat.startForegroundService(ctx, Intent(ctx, BedtimeService::class.java)) }
    }

    fun cancelCheck(ctx: Context) {
        AlarmScheduler.quiet(ctx, ACTION_BEDTIME_CHECK, REQ_CHECK, null)
        setCheckAt(ctx, 0L)
        Notifications.cancel(ctx, Notifications.ID_BEDTIME)
    }

    fun stopRinging(ctx: Context) = ctx.stopService(Intent(ctx, BedtimeService::class.java))
}

/** Rings until the phone lies face down (or for 15 minutes at most). A phone already face down stays silent. */
class BedtimeService : Service() {
    private var player: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var sensors: SensorManager? = null
    private var listener: SensorEventListener? = null
    private val main = Handler(Looper.getMainLooper())
    private var startedAt = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Notifications.createChannels(this)
        val lang = Prefs(this).lang
        val n = Notifications.fullScreen(
            this, Notifications.ID_BEDTIME_RING, Notifications.CH_ALARM,
            lang.t("Bedtime", "Sone ka time"),
            lang.t("Lay the phone face down to stop the alarm", "Alarm band karne ke liye phone ulta rakhein"),
            BedtimeActivity.intent(this, ring = true), NotificationCompat.CATEGORY_ALARM, ongoing = true,
        )
        ServiceCompat.startForeground(this, Notifications.ID_BEDTIME_RING, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        if (startedAt == 0L) {
            startedAt = System.currentTimeMillis()
            watchFace()
            // A short look first: a phone already lying face down means the student put it away.
            main.postDelayed({
                if (player == null && !stopped) {
                    ring()
                    runCatching { startActivity(BedtimeActivity.intent(this, ring = true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                }
            }, 2_000L)
            main.postDelayed({ stopSelf() }, 15 * 60_000L)
        }
        return START_NOT_STICKY
    }

    private var stopped = false
    private var downSince = 0L

    private fun watchFace() {
        val sm = getSystemService(SensorManager::class.java) ?: return
        val acc = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return
        val l = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                val faceDown = e.values[2] < -8f && kotlin.math.abs(e.values[0]) < 2.5f && kotlin.math.abs(e.values[1]) < 2.5f
                val now = System.currentTimeMillis()
                if (!faceDown) downSince = 0L
                else if (downSince == 0L) downSince = now
                else if (now - downSince > 1_200L && !stopped) {
                    stopped = true
                    stopSelf()
                }
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
        sm.registerListener(l, acc, SensorManager.SENSOR_DELAY_UI)
        sensors = sm
        listener = l
    }

    private fun ring() {
        runCatching {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM) ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            player = MediaPlayer().apply {
                setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                setDataSource(this@BedtimeService, uri)
                isLooping = true
                prepare()
                start()
            }
        }
        @Suppress("DEPRECATION")
        vibrator = getSystemService(Vibrator::class.java)?.also { it.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 700, 700), 0)) }
    }

    override fun onDestroy() {
        stopped = true
        main.removeCallbacksAndMessages(null)
        listener?.let { sensors?.unregisterListener(it) }
        player?.run {
            runCatching { stop() }
            release()
        }
        player = null
        vibrator?.cancel()
        sendBroadcast(Intent(BedtimeActivity.ACTION_STOPPED).setPackage(packageName))
        super.onDestroy()
    }
}
