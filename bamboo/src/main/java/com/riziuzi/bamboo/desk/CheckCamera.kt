package com.riziuzi.bamboo.desk

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.RectF
import android.os.SystemClock
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.Executors
import kotlin.coroutines.resume

/** One frame of the front camera for [CheckPhoto]. It works only as long as the page that asks for it is on the screen. */
object CheckCamera {
    /** Test hook (debug builds): a picture in place of the camera. */
    @Volatile var fake: (() -> Shot?)? = null

    /** [light]: how bright the picture is, 0 to 255. */
    class Shot(val photo: Bitmap, val light: Int)

    private const val SETTLE_MS = 900L
    private const val LONGEST_MS = 8_000L
    private const val DARK = 18

    /** Null: no camera, or it gave no picture. It is closed again in every case. Call it on the main thread. */
    suspend fun shoot(ctx: Context, owner: LifecycleOwner): Shot? {
        fake?.let { return it() }
        val app = ctx.applicationContext
        val worker = Executors.newSingleThreadExecutor()
        var provider: ProcessCameraProvider? = null
        val use = ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
        return try {
            withTimeoutOrNull(LONGEST_MS) {
                val p = suspendCancellableCoroutine { go ->
                    val f = ProcessCameraProvider.getInstance(app)
                    f.addListener({ if (go.isActive) go.resume(runCatching { f.get() }.getOrNull()) }, ContextCompat.getMainExecutor(app))
                }
                if (p == null || !p.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)) return@withTimeoutOrNull null
                provider = p
                val shot = CompletableDeferred<Shot?>()
                var from = 0L
                use.setAnalyzer(worker) { frame ->
                    val now = SystemClock.elapsedRealtime()
                    if (from == 0L) from = now
                    // The first frames are still too dark or too bright.
                    if (!shot.isCompleted && now - from >= SETTLE_MS) shot.complete(runCatching { Shot(upright(frame), brightness(frame)) }.getOrNull())
                    frame.close()
                }
                p.bindToLifecycle(owner, CameraSelector.DEFAULT_FRONT_CAMERA, use)
                shot.await()
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            com.riziuzi.bamboo.voice.VoiceLog.add("photo:camera:${e.javaClass.simpleName}")
            null
        } finally {
            runCatching { use.clearAnalyzer(); provider?.unbind(use) }
            worker.shutdown()
        }
    }

    /** Looks for a face, on the phone: "yes" with the place of it, "no", or "dark". Null when it could not be examined. */
    suspend fun examine(s: Shot): Pair<String, RectF?>? {
        if (s.light < DARK) return "dark" to null
        val detector = FaceDetection.getClient(FaceDetectorOptions.Builder().setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE).setMinFaceSize(0.08f).build())
        return try {
            withContext(Dispatchers.Default) {
                suspendCancellableCoroutine { go ->
                    detector.process(InputImage.fromBitmap(s.photo, 0))
                        .addOnSuccessListener { l ->
                            val w = s.photo.width.toFloat()
                            val h = s.photo.height.toFloat()
                            val b = l.maxByOrNull { it.boundingBox.width() }?.boundingBox?.let { RectF(it.left / w, it.top / h, it.right / w, it.bottom / h) }
                            if (go.isActive) go.resume((if (b != null) "yes" else "no") to b)
                        }
                        .addOnFailureListener { if (go.isActive) go.resume(null) }
                }
            }
        } finally {
            detector.close()
        }
    }

    /** The frame as a small upright picture (at most 640 px), mirrored as in a mirror. */
    private fun upright(frame: ImageProxy): Bitmap {
        val raw = frame.toBitmap()
        val scale = 640f / maxOf(raw.width, raw.height).coerceAtLeast(1)
        val m = Matrix().apply {
            if (scale < 1f) postScale(scale, scale)
            postRotate(frame.imageInfo.rotationDegrees.toFloat())
            postScale(-1f, 1f)
        }
        return Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true).also { if (it !== raw) raw.recycle() }
    }

    /** The average brightness, from a sample of the pixels. */
    private fun brightness(frame: ImageProxy): Int = runCatching {
        val plane = frame.planes[0]
        var sum = 0L
        var n = 0
        for (y in 0 until frame.height step 16) for (x in 0 until frame.width step 16) { sum += plane.buffer.get(y * plane.rowStride + x).toInt() and 0xFF; n++ }
        if (n == 0) 128 else (sum / n).toInt()
    }.getOrDefault(128)
}
