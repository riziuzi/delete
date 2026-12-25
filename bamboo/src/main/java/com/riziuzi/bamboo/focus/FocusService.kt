package com.riziuzi.bamboo.focus

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.riziuzi.bamboo.core.BlockStatus
import com.riziuzi.bamboo.core.EndReason
import com.riziuzi.bamboo.data.BambooDb
import com.riziuzi.bamboo.voice.VoiceLog
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Runs for the whole focus block. It keeps the countdown in the notification and, at each 30-minute mark, opens
 * Utho's check-in pop-up ([CheckIns]), which asks "Which subject or activity did you work on?" and listens.
 * Started when the student taps Start (with the app open); it keeps Bamboo alive while the phone is locked.
 */
class FocusService : Service() {

    private val scope = MainScope()
    private var checkIn: Job? = null
    private var autoResume: Job? = null
    private var guard: Job? = null
    @Volatile private var blockId: String? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        Notifications.ensureChannels(this)
        // The closed apps and the pick-ups, for as long as the block runs.
        guard = com.riziuzi.bamboo.phone.AppGuard.watch(this, scope, sleep = false, block = { blockId }, paused = { FocusEngine.pauseState(this).value != null || blockId == null })
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!goForeground()) {
            scope.launch {
                BambooDb.get(this@FocusService).dao().runningBlockOf("FOCUS")?.let {
                    FocusEngine.end(this@FocusService, it.clientEventId, EndReason.APP_STOPPED)
                }
                stopSelf()
            }
            return START_NOT_STICKY
        }
        when (intent?.action) {
            ACTION_BOUNDARY -> {
                val blockId = intent.getStringExtra(EXTRA_BLOCK)
                val index = intent.getIntExtra(EXTRA_INDEX, -1)
                val paused = FocusEngine.pauseState(this).value?.blockId == blockId
                if (blockId != null && index >= 0 && checkIn?.isActive != true && !paused) {
                    checkIn = scope.launch { runCheckIn(blockId, index) }
                }
            }
            // "Cancel (9)" in the first seconds: the block disappears; past the grace it ends the normal way.
            ACTION_CANCEL -> scope.launch {
                checkIn?.cancel()
                CheckIns.cancel(this@FocusService)
                val block = BambooDb.get(this@FocusService).dao().runningBlockOf("FOCUS")
                if (block != null && !FocusEngine.cancel(this@FocusService, block.clientEventId)) {
                    FocusEngine.end(this@FocusService, block.clientEventId, EndReason.STOPPED_BY_STUDENT)
                        ?.let { Notifications.showResult(this@FocusService, it) }
                }
                finishService()
            }
            // Pause: the countdown and the next check-in wait; after the pause limit it carries on by itself.
            ACTION_PAUSE -> scope.launch {
                if (FocusEngine.pause(this@FocusService)) {
                    refresh()
                    autoResume?.cancel()
                    autoResume = scope.launch {
                        delay(FocusEngine.PAUSE_LIMIT_MS)
                        if (FocusEngine.resume(this@FocusService)) refresh()
                    }
                }
            }
            ACTION_REFRESH -> scope.launch { refresh() }
            ACTION_RESUME -> scope.launch {
                autoResume?.cancel()
                FocusEngine.resume(this@FocusService)
                refresh()
            }
            ACTION_STOP -> scope.launch {
                checkIn?.cancel()
                CheckIns.cancel(this@FocusService)
                val block = BambooDb.get(this@FocusService).dao().runningBlockOf("FOCUS")
                val ended = block?.let { FocusEngine.end(this@FocusService, it.clientEventId, EndReason.STOPPED_BY_STUDENT) }
                if (ended != null) Notifications.showResult(this@FocusService, ended)
                finishService()
            }
            else -> scope.launch {
                // Start, or a restart after the phone stopped the service.
                val running = FocusEngine.recover(this@FocusService)
                if (running == null) finishService() else refresh()
            }
        }
        return START_STICKY
    }

    private fun goForeground(): Boolean = try {
        val n = Notifications.focus(this, null, null, listening = false)
        // The mic belongs to the check-in pop-up on screen, not this service, so a planned block can start it from the background.
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        ServiceCompat.startForeground(this, Notifications.FOCUS_ID, n, type)
        true
    } catch (e: Exception) {
        VoiceLog.add("service:foreground-failed:${e.javaClass.simpleName}")
        false
    }

    private suspend fun refresh(listening: Boolean = false) {
        val dao = BambooDb.get(this).dao()
        val block = dao.runningBlockOf("FOCUS") ?: return
        blockId = block.clientEventId
        val pause = FocusEngine.pauseState(this).value?.takeIf { it.blockId == block.clientEventId }
        val item = com.riziuzi.bamboo.web.WebState.itemOf(block) { getSharedPreferences("ui", Context.MODE_PRIVATE).getString("slot:$it", null) }?.let { dao.planItem(it) }
        val name = item?.let(com.riziuzi.bamboo.web.WebState::name) ?: block.title?.takeIf { it.isNotBlank() } ?: com.riziuzi.bamboo.text.Subjects.chosen(this)
        Notifications.update(this, Notifications.focus(this, block, dao.active(), listening, pause, name))
        com.riziuzi.bamboo.notify.Notes.hideSoon(this)
    }

    /**
     * Opens the check-in pop-up and waits until it has decided. The pop-up saves the answer itself; if it never
     * opens (screen on another app and the banner ignored), no answer by the deadline counts as silence.
     */
    private suspend fun runCheckIn(blockId: String, index: Int) {
        val dao = BambooDb.get(this).dao()
        FocusEngine.markAsked(this, blockId, index)
        refresh(listening = true)
        val sessions = dao.block(blockId)?.targetSessions ?: 1
        CheckIns.open(this, blockId, index, sessions)
        val key = CheckIns.key(blockId, index)
        val began = System.currentTimeMillis()
        // Not allowed to open by itself: the student has to find the notification first, and gets the time for it.
        var unseenBy = began + FocusTiming.listenMs(this) + if (CheckIns.opensItself(this)) CheckIns.GRACE_MS else CheckIns.TAP_GRACE_MS
        var nudged = false
        val hardStop = began + FocusTiming.listenMs(this) + 8 * 60_000L
        while (true) {
            delay(500)
            val block = dao.block(blockId)
            val a = dao.active()
            val decided = block == null || block.status != BlockStatus.IN_PROGRESS.name ||
                a == null || a.blockId != blockId || a.sessionIndex != index
            if (decided) break
            val now = System.currentTimeMillis()
            if (!nudged && CheckIns.shownKey != key && now > began + CheckIns.NUDGE_MS) {
                nudged = true
                // It should have opened and did not (the PIN pad was up, for example): also then it has to be found first.
                unseenBy = began + FocusTiming.listenMs(this) + CheckIns.TAP_GRACE_MS
                CheckIns.nudge(this, blockId, index)
            }
            if ((CheckIns.shownKey != key && now > unseenBy) || now > hardStop) {
                VoiceLog.add("checkin:$index:unanswered")
                FocusEngine.onCheckIn(this, blockId, index, Heard.Silence)
                break
            }
        }
        CheckIns.cancel(this)
        val block = dao.block(blockId)
        if (block == null || block.status != BlockStatus.IN_PROGRESS.name) {
            if (block != null) Notifications.showResult(this, block)
            finishService()
        } else {
            refresh()
        }
    }

    private fun finishService() {
        blockId = null
        guard?.cancel()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.riziuzi.bamboo.FOCUS_START"
        const val ACTION_BOUNDARY = "com.riziuzi.bamboo.FOCUS_BOUNDARY"
        const val ACTION_STOP = "com.riziuzi.bamboo.FOCUS_STOP"
        const val ACTION_CANCEL = "com.riziuzi.bamboo.FOCUS_CANCEL"
        const val ACTION_PAUSE = "com.riziuzi.bamboo.FOCUS_PAUSE"
        const val ACTION_RESUME = "com.riziuzi.bamboo.FOCUS_RESUME"
        const val ACTION_REFRESH = "com.riziuzi.bamboo.FOCUS_REFRESH"

        /** Redraws the focus notification (the desk camera's dot changed). Only while a block runs. */
        fun refresh(ctx: Context) {
            runCatching { ctx.startService(Intent(ctx, FocusService::class.java).setAction(ACTION_REFRESH)) }
        }
        const val EXTRA_BLOCK = "block"
        const val EXTRA_INDEX = "index"

        fun start(ctx: Context) {
            ContextCompat.startForegroundService(ctx, Intent(ctx, FocusService::class.java).setAction(ACTION_START))
        }

        fun boundary(ctx: Context, blockId: String, index: Int) {
            val i = Intent(ctx, FocusService::class.java)
                .setAction(ACTION_BOUNDARY)
                .putExtra(EXTRA_BLOCK, blockId)
                .putExtra(EXTRA_INDEX, index)
            runCatching { ContextCompat.startForegroundService(ctx, i) }
                .onFailure { VoiceLog.add("service:boundary-start-failed:${it.javaClass.simpleName}") }
        }

        fun stop(ctx: Context) {
            ContextCompat.startForegroundService(ctx, Intent(ctx, FocusService::class.java).setAction(ACTION_STOP))
        }

        fun cancel(ctx: Context) {
            ContextCompat.startForegroundService(ctx, Intent(ctx, FocusService::class.java).setAction(ACTION_CANCEL))
        }

        fun pause(ctx: Context) {
            ContextCompat.startForegroundService(ctx, Intent(ctx, FocusService::class.java).setAction(ACTION_PAUSE))
        }

        fun resume(ctx: Context) {
            ContextCompat.startForegroundService(ctx, Intent(ctx, FocusService::class.java).setAction(ACTION_RESUME))
        }
    }
}
