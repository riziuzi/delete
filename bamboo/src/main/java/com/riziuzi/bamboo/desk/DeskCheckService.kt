package com.riziuzi.bamboo.desk

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.pose.Pose
import com.google.mlkit.vision.pose.PoseDetection
import com.google.mlkit.vision.pose.PoseLandmark
import com.google.mlkit.vision.pose.defaults.PoseDetectorOptions
import com.riziuzi.bamboo.R
import com.riziuzi.bamboo.pose.Joint
import com.riziuzi.bamboo.ui.MainActivity
import com.riziuzi.bamboo.voice.VoiceLog
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.random.Random

/**
 * Utho's desk check camera service, in Bamboo. Idle between checks (no camera, no wake lock); an alarm wakes it
 * 3 to 4 times an hour. Each check: a notice, 5 seconds, the front camera on for about a second, one frame
 * checked for a person by the pose model on the phone, then the frame is dropped. Nothing is written to storage.
 */
class DeskCheckService : Service(), LifecycleOwner {
    private val registry = LifecycleRegistry(this)
    override val lifecycle: Lifecycle get() = registry

    private val main = Handler(Looper.getMainLooper())
    private var wake: PowerManager.WakeLock? = null
    private var provider: ProcessCameraProvider? = null
    private var analysis: ImageAnalysis? = null
    private var executor: ExecutorService? = null
    private val detector by lazy {
        PoseDetection.getClient(PoseDetectorOptions.Builder().setDetectorMode(PoseDetectorOptions.SINGLE_IMAGE_MODE).build())
    }
    private var busy = false
    private var inForeground = false
    private var boundAt = 0L
    @Volatile private var taken = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        registry.currentState = Lifecycle.State.CREATED
        if (Build.VERSION.SDK_INT >= 26) {
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CHANNEL, "Desk camera check", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "Shows when the desk check is on and a notice 5 seconds before each photo."
                    setSound(null, null)
                },
            )
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Become a foreground service once (at Start, while Bamboo is on screen); later commands only update it.
        if (!inForeground) {
            if (!foreground()) return START_NOT_STICKY
            inForeground = true
        }
        if (DeskCheck.blockId(this) == null) {
            runCatching { ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE) }
            stopSelf()
            return START_NOT_STICKY
        }
        when (intent?.action) {
            DeskCheck.ACTION_START -> {
                busy = false
                schedule(System.currentTimeMillis() + (DeskTiming.firstCheckMsOverride ?: DeskRules.FIRST_CHECK_SEC * 1000L))
            }
            DeskCheck.ACTION_CHECK -> if (!busy) runCheck()
        }
        return START_NOT_STICKY
    }

    private fun foreground(): Boolean = try {
        val type = if (Build.VERSION.SDK_INT >= 30) ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA else 0
        ServiceCompat.startForeground(this, ONGOING_ID, ongoing(), type)
        true
    } catch (e: Exception) {
        VoiceLog.add("desk:foreground-failed:${e.javaClass.simpleName}")
        DeskCheck.stop(this)
        stopSelf()
        false
    }

    private fun ongoing(): Notification {
        val open = PendingIntent.getActivity(
            this, ONGOING_ID, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val id = DeskCheck.blockId(this)
        val text = id?.let { DeskCheck.line(this, it) } ?: "Desk camera on"
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_bamboo)
            .setContentTitle("Desk camera check")
            .setContentText(text)
            .setContentIntent(open)
            .setOngoing(true)
            .setSilent(true)
            .build()
    }

    private fun refresh() {
        if (DeskCheck.blockId(this) == null) return
        runCatching { getSystemService(NotificationManager::class.java).notify(ONGOING_ID, ongoing()) }
    }

    private fun schedule(at: Long) {
        if (DeskCheck.blockId(this) == null) return
        DeskCheck.schedule(this, at)
        refresh()
    }

    // ---- one check

    private fun runCheck() {
        busy = true
        wake = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "bamboo:desk")
            .apply { setReferenceCounted(false); acquire(45_000) }
        val notice = DeskTiming.noticeMsOverride ?: DeskCheck.NOTICE_MS
        note("Desk check in ${notice / 1000} s", timeoutMs = 20_000)
        main.postDelayed({ shoot() }, notice)
    }

    private fun shoot() {
        DeskTiming.fakeSeen?.let { fake ->
            done(fake, "")
            return
        }
        note("Checking · camera on for 1 s", timeoutMs = 20_000)
        main.postDelayed({ done(null, "timeout") }, 15_000)
        taken = false
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            if (!busy) return@addListener
            try {
                val p = future.get()
                provider = p
                val selector = if (p.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
                val ex = Executors.newSingleThreadExecutor().also { executor = it }
                val a = ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
                a.setAnalyzer(ex) { proxy -> analyze(proxy) }
                analysis = a
                registry.currentState = Lifecycle.State.RESUMED
                boundAt = SystemClock.elapsedRealtime()
                p.bindToLifecycle(this, selector, a)
            } catch (e: Exception) {
                done(null, "camera: ${e.javaClass.simpleName}")
            }
        }, ContextCompat.getMainExecutor(this))
    }

    @OptIn(ExperimentalGetImage::class)
    private fun analyze(proxy: ImageProxy) {
        // Let exposure settle for a moment; then one frame is enough.
        if (taken || SystemClock.elapsedRealtime() - boundAt < 900) {
            proxy.close()
            return
        }
        taken = true
        val media = proxy.image
        if (media == null) {
            proxy.close()
            main.post { done(null, "no frame") }
            return
        }
        if (brightness(proxy) < 18) {
            proxy.close()
            main.post { done(null, "dark") }
            return
        }
        val input = InputImage.fromMediaImage(media, proxy.imageInfo.rotationDegrees)
        detector.process(input)
            .addOnSuccessListener { pose -> main.post { done(isPerson(pose), "") } }
            .addOnFailureListener { main.post { done(null, "model") } }
            .addOnCompleteListener { proxy.close() }
    }

    /** Average brightness of the frame (0 to 255), from a sample of its pixels. */
    private fun brightness(proxy: ImageProxy): Int = runCatching {
        val plane = proxy.planes[0]
        val buf = plane.buffer
        val stride = plane.rowStride
        var sum = 0L
        var n = 0
        var y = 0
        while (y < proxy.height) {
            var x = 0
            while (x < proxy.width) {
                sum += buf.get(y * stride + x).toInt() and 0xFF
                n++
                x += 16
            }
            y += 16
        }
        if (n == 0) 128 else (sum / n).toInt()
    }.getOrDefault(128)

    private fun isPerson(pose: Pose): Boolean {
        val map = mapOf(
            Joint.NOSE to PoseLandmark.NOSE,
            Joint.L_SHOULDER to PoseLandmark.LEFT_SHOULDER,
            Joint.R_SHOULDER to PoseLandmark.RIGHT_SHOULDER,
        )
        val lik = map.mapValues { (_, type) -> pose.getPoseLandmark(type)?.inFrameLikelihood ?: 0f }
        return DeskRules.isPerson(lik)
    }

    /** The check is over: [seen] true/false, or null when it couldn't tell ([why]). */
    private fun done(seen: Boolean?, why: String) {
        if (!busy) return
        busy = false
        main.removeCallbacksAndMessages(null)
        runCatching { analysis?.let { provider?.unbind(it) } }
        analysis = null
        executor?.shutdown()
        executor = null
        runCatching { registry.currentState = Lifecycle.State.CREATED }

        if (DeskCheck.blockId(this) == null) {
            release()
            stopSelf()
            return
        }
        val now = System.currentTimeMillis()
        val gap = DeskTiming.gapMsOverride ?: DeskRules.gapMs(Random.nextDouble())
        val quick = DeskTiming.gapMsOverride
        val d = DeskRules.after(DeskCheck.state(this), seen, now, gap, recheckMs = quick ?: DeskRules.RECHECK_MIN * 60_000L, awayMs = quick ?: DeskRules.AWAY_CHECK_MIN * 60_000L)
        DeskCheck.saveState(this, d.state)
        DeskCheck.note(this, seen, d.act)
        VoiceLog.add("desk:${seen ?: why}:${d.act}")
        val result = when (seen) {
            true -> "yes"
            false -> "no"
            null -> if (why == "dark") "dark" else "error"
        }
        DeskCheck.add(this, DeskCheck.Entry(now, result))
        val next = d.nextMs?.let { DeskCheck.clock(it) } ?: ""
        when (d.act) {
            DeskRules.Act.CARRY_ON, DeskRules.Act.RESUME -> note("At your desk · photo deleted", timeoutMs = 8_000)
            DeskRules.Act.LOOK_AGAIN -> note("Didn't see you · checking again at $next", timeoutMs = 60_000)
            DeskRules.Act.AWAY, DeskRules.Act.STILL_AWAY -> note("Not at the desk · this session won't be camera-verified", timeoutMs = 60_000)
            DeskRules.Act.GIVE_UP -> {
                note("Away for an hour · desk camera turned off", timeoutMs = 60_000)
                release()
                DeskCheck.stop(this)
                return
            }
            DeskRules.Act.NO_CHANGE -> cancelNote()
        }
        d.nextMs?.let { schedule(it) }
        release()
    }

    // ---- notifications

    private fun note(text: String, timeoutMs: Long) {
        val n = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_bamboo)
            .setContentTitle(text)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setTimeoutAfter(timeoutMs)
            .build()
        runCatching { getSystemService(NotificationManager::class.java).notify(NOTE_ID, n) }
    }

    private fun cancelNote() {
        runCatching { getSystemService(NotificationManager::class.java).cancel(NOTE_ID) }
    }

    private fun release() {
        wake?.let { if (it.isHeld) it.release() }
        wake = null
    }

    override fun onDestroy() {
        main.removeCallbacksAndMessages(null)
        runCatching { analysis?.let { provider?.unbind(it) } }
        executor?.shutdown()
        runCatching { detector.close() }
        runCatching { registry.currentState = Lifecycle.State.DESTROYED }
        release()
        cancelNote()
        runCatching { ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE) }
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "desk"
        private const val ONGOING_ID = 44
        private const val NOTE_ID = 45
    }
}
