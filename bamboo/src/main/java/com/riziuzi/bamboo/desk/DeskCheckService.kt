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
import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.RectF
import androidx.camera.core.CameraSelector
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
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.riziuzi.bamboo.R
import com.riziuzi.bamboo.ui.MainActivity
import com.riziuzi.bamboo.voice.VoiceLog
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.random.Random

/**
 * Utho's desk check camera service, in Bamboo. Idle between checks (no camera, no wake lock); an alarm wakes it
 * 3 to 4 times an hour. Each check: a notice, 5 seconds, the front camera on for about a second, one frame
 * checked for a face by the face model on the phone. The photo is kept in Bamboo's private folder for a week
 * ([DeskPhotos]) so the student can see each one; nothing leaves the phone.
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
        FaceDetection.getClient(
            FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
                .setMinFaceSize(0.08f)
                .build(),
        )
    }
    private var front = true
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
            // The camera service must show something while it runs; it sits folded at the bottom, no icon, no
            // text, since the focus notification already shows the camera and its dot.
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CHANNEL_MIN, "Desk camera (quiet)", NotificationManager.IMPORTANCE_MIN).apply {
                    setSound(null, null)
                    setShowBadge(false)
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
                schedule(System.currentTimeMillis() + (intent.getLongExtra("first", 0L).takeIf { it > 0 } ?: DeskTiming.firstCheckMsOverride ?: DeskRules.FIRST_CHECK_SEC * 1000L))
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
        val v = android.widget.RemoteViews(packageName, R.layout.notif_focus)
        v.setViewVisibility(R.id.n_lead, android.view.View.GONE)
        v.setViewVisibility(R.id.n_time, android.view.View.GONE)
        v.setViewVisibility(R.id.n_mic, android.view.View.GONE)
        v.setViewVisibility(R.id.n_bar, android.view.View.GONE)
        v.setViewVisibility(R.id.n_pal, android.view.View.GONE)
        v.setViewVisibility(R.id.n_still, android.view.View.VISIBLE)
        v.setTextViewText(R.id.n_still, "Four looks an hour")
        v.setViewVisibility(R.id.n_dot, android.view.View.GONE)
        return NotificationCompat.Builder(this, CHANNEL_MIN).setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setSmallIcon(R.drawable.ic_stat_bamboo)
            .setCustomContentView(v)
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setShowWhen(false)
            .setContentIntent(open)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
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
                front = p.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)
                val selector = if (front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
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

    private fun analyze(proxy: ImageProxy) {
        // Let exposure settle for a moment; then one frame is enough.
        if (taken || SystemClock.elapsedRealtime() - boundAt < 900) {
            proxy.close()
            return
        }
        taken = true
        val light = brightness(proxy)
        val photo = runCatching { upright(proxy) }.getOrNull()
        proxy.close()
        if (photo == null) {
            main.post { done(null, "no frame") }
            return
        }
        if (light < 18) {
            main.post { done(null, "dark", photo) }
            return
        }
        detector.process(InputImage.fromBitmap(photo, 0))
            .addOnSuccessListener { faces ->
                val box = faces.maxByOrNull { it.boundingBox.width() }?.boundingBox?.let {
                    RectF(it.left / photo.width.toFloat(), it.top / photo.height.toFloat(), it.right / photo.width.toFloat(), it.bottom / photo.height.toFloat())
                }
                main.post { done(box != null, "", photo, box) }
            }
            .addOnFailureListener { main.post { done(null, "model", photo) } }
    }

    /** The frame as a small upright picture (at most 640 px), mirrored like a selfie for the front camera. */
    private fun upright(proxy: ImageProxy): Bitmap {
        val raw = proxy.toBitmap()
        val scale = 640f / maxOf(raw.width, raw.height).coerceAtLeast(1)
        val m = Matrix().apply {
            if (scale < 1f) postScale(scale, scale)
            postRotate(proxy.imageInfo.rotationDegrees.toFloat())
            if (front) postScale(-1f, 1f)
        }
        return Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true).also { if (it !== raw) raw.recycle() }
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

    /** The check is over: [seen] true/false, or null when it couldn't tell ([why]). */
    private fun done(seen: Boolean?, why: String, photo: Bitmap? = null, face: RectF? = null) {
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
        com.riziuzi.bamboo.focus.FocusService.refresh(this)
        val block = DeskCheck.blockId(this)
        val app = applicationContext
        Thread { DeskPhotos.save(app, now, result, block, photo, face) }.start()
        if (!com.riziuzi.bamboo.focus.FocusEngine.isTest(app, block)) com.riziuzi.bamboo.focus.WhyBroke.desk(app, d.act, block)
        val next = d.nextMs?.let { DeskCheck.clock(it) } ?: ""
        when (d.act) {
            DeskRules.Act.CARRY_ON, DeskRules.Act.RESUME -> note("At your desk", timeoutMs = 8_000)
            DeskRules.Act.LOOK_AGAIN -> note("No face seen · again at $next", timeoutMs = 60_000)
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
        // Round 3: what the camera saw shows as the green or red dot on the camera bubble and in the focus
        // notification, not as notes of its own.
        if (!NOTES) return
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

    private val NOTES = false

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
        private const val CHANNEL_MIN = "desk_min"
        private const val ONGOING_ID = 44
        private const val NOTE_ID = 45
    }
}
