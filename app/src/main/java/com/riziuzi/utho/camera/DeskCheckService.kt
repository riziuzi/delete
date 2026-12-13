package com.riziuzi.utho.camera

import android.app.Notification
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
import com.riziuzi.utho.alarm.AlarmScheduler
import com.riziuzi.utho.alarm.CheckIns
import com.riziuzi.utho.alarm.Notifications
import com.riziuzi.utho.core.DeskRules
import com.riziuzi.utho.core.Gap
import com.riziuzi.utho.core.Joint
import com.riziuzi.utho.core.t
import com.riziuzi.utho.data.Prefs
import com.riziuzi.utho.data.Store
import com.riziuzi.utho.ui.MainActivity
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.random.Random

/**
 * The desk check camera service. Idle between checks (no camera, no wake lock); an alarm wakes it 3 to 4 times
 * an hour. Each check: a notice, 5 seconds, the front camera on for about a second, one frame checked for a
 * person by the pose model on the phone, then the frame is dropped. Nothing is written to storage.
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
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Notifications.createChannels(this)
        val p = Prefs(this)
        // Become a foreground service once (at Start, while Utho is on screen); later commands only update it.
        // (Android requires this call after a foreground start even when there's nothing left to do.)
        if (!inForeground) {
            if (!foreground()) return START_NOT_STICKY
            inForeground = true
        }
        if (p.deskSessionId < 0) {
            runCatching { ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE) }
            stopSelf()
            return START_NOT_STICKY
        }
        when (intent?.action) {
            DeskCheck.ACTION_START -> {
                busy = false
                schedule(System.currentTimeMillis() + DeskRules.FIRST_CHECK_SEC * 1000L)
            }
            DeskCheck.ACTION_CHECK -> if (!busy) runCheck()
            DeskCheck.ACTION_RESUME -> resume(countAway = true)
            DeskCheck.ACTION_WAS_STUDYING -> resume(countAway = false)
        }
        return START_NOT_STICKY
    }

    /** Keeps the service in the foreground with the timer notification (or "you left the desk"). */
    private fun foreground(): Boolean = try {
        val type = if (Build.VERSION.SDK_INT >= 30) ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA else 0
        ServiceCompat.startForeground(this, Notifications.ID_SESSION, currentNotification(), type)
        true
    } catch (e: Exception) {
        DeskCheck.lost(this)
        stopSelf()
        false
    }

    private fun currentNotification(): Notification {
        val p = Prefs(this)
        val store = Store.get(this)
        val s = store.sessions.firstOrNull { it.id == p.deskSessionId }
        return if (p.deskAwaySince >= 0 || s == null || !s.active) leftDesk(p) else Notifications.sessionNotification(this, s)
    }

    private fun refresh() {
        if (Prefs(this).deskSessionId < 0) return
        runCatching { Notifications.post(this, Notifications.ID_SESSION, currentNotification()) }
    }

    private fun schedule(at: Long) {
        if (Prefs(this).deskSessionId < 0) return
        Prefs(this).deskNextMs = at
        AlarmScheduler.scheduleDesk(this, at)
        refresh()
    }

    // ---- one check

    private fun runCheck() {
        busy = true
        wake = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "utho:desk")
            .apply { setReferenceCounted(false); acquire(45_000) }
        val lang = Prefs(this).lang
        note(lang.t("Desk check in ${DeskCheck.NOTICE_SEC} s", "${DeskCheck.NOTICE_SEC} second mein desk check"), timeoutMs = 20_000)
        main.postDelayed({ shoot() }, DeskCheck.NOTICE_SEC * 1000L)
    }

    private fun shoot() {
        val lang = Prefs(this).lang
        note(lang.t("Checking · camera on for 1 s", "Check ho raha hai · camera 1 second"), timeoutMs = 20_000)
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
        val light = brightness(proxy)
        if (light < 18) {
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

        val p = Prefs(this)
        val lang = p.lang
        if (p.deskSessionId < 0) {
            release()
            stopSelf()
            return
        }
        val now = System.currentTimeMillis()
        val before = DeskCheck.state(p)
        val d = DeskRules.after(before, seen, now, DeskRules.gapMs(Random.nextDouble()))
        DeskCheck.saveState(p, d.state)
        com.riziuzi.utho.data.Changes.bump()
        val next = d.nextMs?.let { DeskCheck.clock(this, it) } ?: ""
        val store = Store.get(this)
        when (d.act) {
            DeskRules.Act.CARRY_ON -> {
                DeskCheck.add(this, DeskCheck.Entry(now, "yes"))
                note(lang.t("At your desk · photo deleted", "Aap desk par hain · photo delete"), timeoutMs = 8_000, ok = true)
            }
            DeskRules.Act.LOOK_AGAIN -> {
                DeskCheck.add(this, DeskCheck.Entry(now, "no", lang.t("Checked again at $next", "$next par phir check")))
                note(lang.t("Didn’t see you · checking again at $next", "Aap nahi dikhe · $next par phir check"), timeoutMs = 60_000)
            }
            DeskRules.Act.STOP_TIMER -> {
                val at = d.stopAtMs ?: now
                val sid = p.deskSessionId
                // Stop at the first miss: the time since then isn't counted.
                store.activeSession()?.takeIf { it.id == sid }?.let { s ->
                    s.checkIns.filter { it.kind == com.riziuzi.utho.core.CheckInKind.MISSED && it.timeMs >= at }.forEach { store.removeCheckIn(it.timeMs) }
                    store.endSession(s.id, maxOf(at, s.startMs))
                }
                AlarmScheduler.cancelCheckIn(this)
                AlarmScheduler.cancelDeadline(this)
                Notifications.cancel(this, Notifications.ID_CHECKIN)
                DeskCheck.add(this, DeskCheck.Entry(now, "no", lang.t("Timer stopped, counted till ${DeskCheck.clock(this, at)}", "Timer ruka, ${DeskCheck.clock(this, at)} tak count")))
                Notifications.cancel(this, Notifications.ID_DESK_NOTE)
            }
            DeskRules.Act.RESUME -> resumeAfterAway(countAway = true, seenAt = now, away = before.awaySince)
            DeskRules.Act.STILL_AWAY -> DeskCheck.add(this, DeskCheck.Entry(now, "no", lang.t("Still away", "Abhi bhi nahi")))
            DeskRules.Act.GIVE_UP -> {
                DeskCheck.add(this, DeskCheck.Entry(now, "off", lang.t("Away for an hour, desk check off", "Ek ghante se nahi, desk check band")))
                release()
                DeskCheck.stop(this)
                Notifications.cancel(this, Notifications.ID_SESSION)
                return
            }
            DeskRules.Act.NO_CHANGE -> {
                DeskCheck.add(this, DeskCheck.Entry(now, if (why == "dark") "dark" else "error", why))
                Notifications.cancel(this, Notifications.ID_DESK_NOTE)
            }
        }
        d.nextMs?.let { schedule(it) }
        release()
    }

    /** Back at the desk (seen, or "Resume now"): the timer goes on; the time away isn't counted. */
    private fun resume(countAway: Boolean) {
        val p = Prefs(this)
        if (p.deskAwaySince < 0) {
            refresh()
            return
        }
        resumeAfterAway(countAway, System.currentTimeMillis(), p.deskAwaySince)
        DeskCheck.saveState(p, DeskRules.State())
        schedule(System.currentTimeMillis() + DeskRules.gapMs(Random.nextDouble()))
    }

    private fun resumeAfterAway(countAway: Boolean, seenAt: Long, away: Long) {
        val p = Prefs(this)
        val store = Store.get(this)
        val s = store.reopenSession(p.deskSessionId)
        val lang = p.lang
        if (s == null) {
            // Another session started meanwhile: nothing to go back to.
            DeskCheck.stop(this)
            return
        }
        if (countAway && away in 1 until seenAt) store.addGap(s.id, Gap(away, seenAt, "away"))
        CheckIns.clearWaiting(this)
        AlarmScheduler.scheduleNextCheckIn(this, seenAt)
        DeskCheck.add(
            this,
            DeskCheck.Entry(
                seenAt, "back",
                if (countAway) lang.t("Timer on again; time away not counted", "Timer phir chalu; bahar ka time count nahi")
                else lang.t("You said you were studying", "Aapne kaha padh rahe the"),
            ),
        )
        note(lang.t("Welcome back · timer on again", "Wapas aaye · timer phir chalu"), timeoutMs = 8_000, ok = true)
    }

    // ---- notifications

    private fun note(text: String, timeoutMs: Long, ok: Boolean = false) {
        val n = NotificationCompat.Builder(this, Notifications.CH_SESSION)
            .setSmallIcon(if (ok) android.R.drawable.checkbox_on_background else android.R.drawable.ic_menu_camera)
            .setContentTitle(text)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setTimeoutAfter(timeoutMs)
            .build()
        Notifications.post(this, Notifications.ID_DESK_NOTE, n)
    }

    private fun leftDesk(p: Prefs): Notification {
        val lang = p.lang
        val first = p.deskFirstMissMs.takeIf { it > 0 } ?: p.deskAwaySince
        val at = DeskCheck.clock(this, first)
        val resume = PendingIntent.getService(
            this, 11, Intent(this, DeskCheckService::class.java).setAction(DeskCheck.ACTION_RESUME),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val was = PendingIntent.getService(
            this, 12, Intent(this, DeskCheckService::class.java).setAction(DeskCheck.ACTION_WAS_STUDYING),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val open = Notifications.activityPending(
            this, Notifications.ID_SESSION,
            Intent(this, MainActivity::class.java).putExtra(MainActivity.EXTRA_OPEN, MainActivity.OPEN_STUDY)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        )
        val text = lang.t(
            "No one at the desk at $at and after. Counted till $at. Sit down and it starts again at the next check.",
            "$at aur uske baad desk par koi nahi. $at tak count. Baith jaiye, agle check par phir shuru.",
        )
        return NotificationCompat.Builder(this, Notifications.CH_SESSION)
            .setSmallIcon(android.R.drawable.ic_menu_recent_history)
            .setContentTitle(lang.t("Timer stopped · you left the desk", "Timer ruka · aap desk se uthe"))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .addAction(0, lang.t("Resume now", "Abhi shuru"), resume)
            .addAction(0, lang.t("I was studying", "Main padh raha tha"), was)
            .addAction(
                0, lang.t("Stop desk check", "Desk check band"),
                PendingIntent.getBroadcast(
                    this, 16, Intent(this, com.riziuzi.utho.alarm.AlarmReceiver::class.java).setAction(AlarmScheduler.ACTION_DESK_STOP),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                ),
            )
            .setContentIntent(open)
            .setOngoing(true)
            .setSilent(true)
            .build()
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
        runCatching { ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE) }
        // The study may still be running (desk check turned off): its timer notification comes back on its own.
        Store.get(this).activeSession()?.let { Notifications.showSession(this, it) }
        super.onDestroy()
    }
}
