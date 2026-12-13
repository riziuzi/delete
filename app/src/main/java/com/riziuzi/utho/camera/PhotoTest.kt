package com.riziuzi.utho.camera

import android.app.KeyguardManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import androidx.camera.core.CameraSelector
import androidx.camera.core.CameraState
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import com.riziuzi.utho.alarm.Notifications
import com.riziuzi.utho.core.t
import com.riziuzi.utho.data.Changes
import com.riziuzi.utho.data.Prefs
import com.riziuzi.utho.ui.MainActivity
import java.io.File

/**
 * Lab test: can Utho take a photo while the screen is off and the phone is locked?
 *
 * Tapping Start (while Utho is on screen) starts [PhotoTestService], a camera foreground service.
 * After [DELAY_SEC] seconds it opens the front camera, takes one photo and records whether the screen
 * was off and the phone locked at that moment. Only the latest test photo is kept, inside Utho's own
 * storage; "Delete test photos" removes it.
 */
object PhotoTest {
    const val DELAY_SEC = 5
    const val EXTRA_DELAY = "delaySec"
    private const val PREFS = "utho_photo_test"

    data class Result(
        val running: Boolean,
        val dueAt: Long,
        /** When the last test finished (0 = never run). */
        val at: Long,
        val ok: Boolean,
        val screenOff: Boolean,
        val locked: Boolean,
        /** Average brightness of the photo, 0 (black) to 255; -1 = no photo. */
        val brightness: Int,
        val message: String,
        val file: String?,
        /** Time from "take the photo now" to the photo being saved (or failing). */
        val tookMs: Long,
    ) {
        /** Still marked running long after the photo was due: Utho was closed before it finished. */
        fun stale(now: Long = System.currentTimeMillis()) = running && now > dueAt + 40_000
    }

    private fun p(ctx: Context) = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun dir(ctx: Context): File = File(ctx.filesDir, "photo-test").apply { mkdirs() }

    fun read(ctx: Context): Result {
        val s = p(ctx)
        return Result(
            running = s.getBoolean("running", false),
            dueAt = s.getLong("dueAt", 0),
            at = s.getLong("at", 0),
            ok = s.getBoolean("ok", false),
            screenOff = s.getBoolean("screenOff", false),
            locked = s.getBoolean("locked", false),
            brightness = s.getInt("brightness", -1),
            message = s.getString("message", "") ?: "",
            file = s.getString("file", null)?.takeIf { File(it).exists() },
            tookMs = s.getLong("tookMs", 0),
        )
    }

    /** Must be called while Utho is on screen: Android only lets a camera service start from a visible app. */
    fun start(ctx: Context, delaySec: Int = DELAY_SEC) {
        val due = System.currentTimeMillis() + delaySec * 1000L
        p(ctx).edit().putBoolean("running", true).putLong("dueAt", due).apply()
        Changes.bump()
        try {
            ContextCompat.startForegroundService(ctx, Intent(ctx, PhotoTestService::class.java).putExtra(EXTRA_DELAY, delaySec))
        } catch (e: Exception) {
            save(ctx, ok = false, screenOff = false, locked = false, brightness = -1,
                message = "Android didn't start the test: ${e.javaClass.simpleName} ${e.message.orEmpty()}", file = null, tookMs = 0)
        }
    }

    internal fun save(
        ctx: Context, ok: Boolean, screenOff: Boolean, locked: Boolean, brightness: Int,
        message: String, file: String?, tookMs: Long,
    ) {
        // Keep only the newest test photo.
        dir(ctx).listFiles()?.filter { it.path != file }?.forEach { it.delete() }
        p(ctx).edit()
            .putBoolean("running", false)
            .putLong("at", System.currentTimeMillis())
            .putBoolean("ok", ok)
            .putBoolean("screenOff", screenOff)
            .putBoolean("locked", locked)
            .putInt("brightness", brightness)
            .putString("message", message)
            .putString("file", file)
            .putLong("tookMs", tookMs)
            .apply()
        Changes.bump()
    }

    fun clear(ctx: Context) {
        dir(ctx).listFiles()?.forEach { it.delete() }
        p(ctx).edit().clear().apply()
        Changes.bump()
    }

    /** A small, upright copy of the photo for the result card. */
    fun thumbnail(path: String, maxSide: Int = 720): Bitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        val bmp = BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        val degrees = when (ExifInterface(path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (degrees == 0f) bmp
        else Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(degrees) }, true)
    }.getOrNull()

    /** Average brightness 0..255, to tell a real photo from an all-black frame. */
    fun brightness(path: String): Int = runCatching {
        val bmp = BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = 16 }) ?: return -1
        val px = IntArray(bmp.width * bmp.height)
        bmp.getPixels(px, 0, bmp.width, 0, 0, bmp.width, bmp.height)
        var sum = 0L
        for (c in px) {
            val r = (c shr 16) and 0xff
            val g = (c shr 8) and 0xff
            val b = c and 0xff
            sum += (r * 299 + g * 587 + b * 114) / 1000
        }
        (sum / px.size.coerceAtLeast(1)).toInt()
    }.getOrDefault(-1)
}

/** Waits, takes one photo with no screen and no preview, records the outcome, then stops. */
class PhotoTestService : Service(), LifecycleOwner {
    private val registry = LifecycleRegistry(this)
    override val lifecycle: Lifecycle get() = registry

    private val main = Handler(Looper.getMainLooper())
    private var wake: PowerManager.WakeLock? = null
    private var provider: ProcessCameraProvider? = null
    private var capture: ImageCapture? = null
    private var started = false
    private var finished = false
    private var shotStart = 0L
    private var cameraError: String? = null
    private var screenOffAtShot = false
    private var lockedAtShot = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        registry.currentState = Lifecycle.State.CREATED
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (started) return START_NOT_STICKY
        started = true
        Notifications.createChannels(this)
        val delay = intent?.getIntExtra(PhotoTest.EXTRA_DELAY, PhotoTest.DELAY_SEC) ?: PhotoTest.DELAY_SEC
        val lang = Prefs(this).lang
        val n = NotificationCompat.Builder(this, Notifications.CH_SESSION)
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .setContentTitle(lang.t("Photo test: photo in $delay seconds", "Photo test: $delay second mein photo"))
            .setContentText(lang.t("Turn the screen off now.", "Ab screen band kar dein."))
            .setOngoing(true)
            .setSilent(true)
            .build()
        try {
            val type = if (Build.VERSION.SDK_INT >= 30) ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA else 0
            ServiceCompat.startForeground(this, Notifications.ID_PHOTO_TEST, n, type)
        } catch (e: Exception) {
            finish(false, "Android didn't allow the camera service: ${e.javaClass.simpleName} ${e.message.orEmpty()}", null)
            return START_NOT_STICKY
        }
        // Keeps the processor awake for these few seconds even after the screen goes off.
        wake = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "utho:phototest")
            .apply {
                setReferenceCounted(false)
                acquire(60_000)
            }
        main.postDelayed({ shoot() }, delay * 1000L)
        return START_NOT_STICKY
    }

    private fun shoot() {
        if (finished) return
        screenOffAtShot = !getSystemService(PowerManager::class.java).isInteractive
        lockedAtShot = getSystemService(KeyguardManager::class.java).isKeyguardLocked
        shotStart = SystemClock.elapsedRealtime()
        main.postDelayed({
            finish(false, "The camera didn't answer within 15 seconds" + (cameraError?.let { " ($it)" } ?: ""), null)
        }, 15_000)
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            if (finished) return@addListener
            try {
                val p = future.get()
                provider = p
                val selector =
                    if (p.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)) CameraSelector.DEFAULT_FRONT_CAMERA
                    else CameraSelector.DEFAULT_BACK_CAMERA
                val ic = ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY).build()
                capture = ic
                registry.currentState = Lifecycle.State.RESUMED
                val camera = p.bindToLifecycle(this, selector, ic)
                camera.cameraInfo.cameraState.observe(this) { st ->
                    st.error?.let { cameraError = errorName(it.code) }
                }
                // No preview warms the camera up, so give auto-exposure a moment before the photo.
                main.postDelayed({ take(ic) }, 800)
            } catch (e: Exception) {
                finish(false, "Couldn't open the camera: ${e.javaClass.simpleName} ${e.message.orEmpty()}", null)
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun take(ic: ImageCapture) {
        if (finished) return
        val file = File(PhotoTest.dir(this), "test-${System.currentTimeMillis()}.jpg")
        ic.takePicture(
            ImageCapture.OutputFileOptions.Builder(file).build(),
            ContextCompat.getMainExecutor(this),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(output: ImageCapture.OutputFileResults) = finish(true, "", file)
                override fun onError(e: ImageCaptureException) {
                    file.delete()
                    finish(false, "Photo failed: ${e.message ?: "error ${e.imageCaptureError}"}" + (cameraError?.let { " ($it)" } ?: ""), null)
                }
            },
        )
    }

    private fun errorName(code: Int) = when (code) {
        CameraState.ERROR_CAMERA_DISABLED -> "camera blocked by the phone"
        CameraState.ERROR_CAMERA_IN_USE -> "camera in use by another app"
        CameraState.ERROR_MAX_CAMERAS_IN_USE -> "too many cameras open"
        CameraState.ERROR_DO_NOT_DISTURB_MODE_ENABLED -> "blocked by Do Not Disturb"
        CameraState.ERROR_CAMERA_FATAL_ERROR -> "camera crashed"
        CameraState.ERROR_STREAM_CONFIG -> "camera setup failed"
        else -> "camera error $code"
    }

    private fun finish(ok: Boolean, message: String, file: File?) {
        if (finished) return
        finished = true
        main.removeCallbacksAndMessages(null)
        val took = if (shotStart > 0) SystemClock.elapsedRealtime() - shotStart else 0
        val brightness = file?.let { PhotoTest.brightness(it.path) } ?: -1
        runCatching { capture?.let { provider?.unbind(it) } }
        runCatching { registry.currentState = Lifecycle.State.DESTROYED }
        PhotoTest.save(this, ok, screenOffAtShot, lockedAtShot, brightness, message, file?.path, took)

        val lang = Prefs(this).lang
        val screen = if (screenOffAtShot) lang.t("screen was off", "screen band thi") else lang.t("screen was on", "screen chalu thi")
        val lock = if (lockedAtShot) lang.t("phone locked", "phone locked") else lang.t("phone unlocked", "phone unlocked")
        val open = Notifications.activityPending(
            this, Notifications.ID_PHOTO_TEST_RESULT,
            Intent(this, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_OPEN, MainActivity.OPEN_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        )
        val result = NotificationCompat.Builder(this, Notifications.CH_SESSION)
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .setContentTitle(if (ok) lang.t("Photo test: photo taken", "Photo test: photo aa gayi") else lang.t("Photo test: no photo", "Photo test: photo nahi aayi"))
            .setContentText(if (ok) "$screen · $lock" else message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(if (ok) "$screen · $lock" else "$screen · $lock\n$message"))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setSilent(true)
            .build()
        runCatching { ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE) }
        Notifications.post(this, Notifications.ID_PHOTO_TEST_RESULT, result)
        wake?.let { if (it.isHeld) it.release() }
        stopSelf()
    }

    override fun onDestroy() {
        main.removeCallbacksAndMessages(null)
        if (!finished) runCatching { capture?.let { provider?.unbind(it) } }
        runCatching { registry.currentState = Lifecycle.State.DESTROYED }
        wake?.let { if (it.isHeld) it.release() }
        super.onDestroy()
    }
}
