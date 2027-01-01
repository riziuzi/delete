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
import com.riziuzi.bamboo.sleep.AlarmLoud
import com.riziuzi.bamboo.voice.VoiceLog
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Runs for the whole focus block. It keeps the countdown in the notification and, at each check-in, opens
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
            // Kon holds the clock while the desk is empty. The camera asks again every eight minutes; without it the pause ends.
            ACTION_HOLD -> scope.launch {
                if (FocusEngine.pause(this@FocusService)) {
                    FocusEngine.keepPause(this@FocusService)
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
                // A stopwatch asks once more, about the minutes since its last check-in.
                val last = block?.let { FocusEngine.closing(this@FocusService, it.clientEventId) }
                if (last != null) { checkIn = scope.launch { runCheckIn(block.clientEventId, last) }; return@launch }
                val ended = block?.let { FocusEngine.end(this@FocusService, it.clientEventId, EndReason.STOPPED_BY_STUDENT) }
                if (ended != null) Notifications.showResult(this@FocusService, ended)
                finishService()
            }
            else -> scope.launch {
                // Start, or a restart after the phone stopped the service.
                val running = FocusEngine.recover(this@FocusService)
                if (running == null) { finishService(); return@launch }
                refresh()
                // The phone closed the app, or started again, in the middle of a check-in: it is asked once more.
                val a = BambooDb.get(this@FocusService).dao().active()
                if (a != null && a.awaitingVoiceReply && a.blockId == running && checkIn?.isActive != true && CheckIns.shownKey != CheckIns.key(running, a.sessionIndex)) {
                    checkIn = scope.launch { runCheckIn(running, a.sessionIndex) }
                }
            }
        }
        return START_STICKY
    }

    private fun goForeground(): Boolean = try {
        val n = Notifications.focus(this, null, null, listening = false)
        // The mic belongs to the check-in pop-up on screen, not this service, so a planned block can start it from the background.
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        ServiceCompat.startForeground(this, Notifications.FOCUS_ID, n, type)
        com.riziuzi.bamboo.phone.KuroWatch.look()
        true
    } catch (e: Exception) {
        VoiceLog.add("service:foreground-failed:${e.javaClass.simpleName}")
        false
    }

    private suspend fun refresh(listening: Boolean = false, call: Boolean = false) {
        val dao = BambooDb.get(this).dao()
        val block = dao.runningBlockOf("FOCUS") ?: return
        blockId = block.clientEventId
        val pause = FocusEngine.pauseState(this).value?.takeIf { it.blockId == block.clientEventId }
        // Kuro's part of the block: Do Not Disturb while the clock runs, and not in a pause.
        com.riziuzi.bamboo.phone.Quiet.let { if (pause == null && com.riziuzi.bamboo.sleep.SleepEngine.state(this)?.ringing != true) {
            // The sound of the beginning is heard first.
            val wait = BeginSound.left()
            if (wait <= 0L) it.start(this) else scope.launch { delay(wait + 100L); refresh() }
        } else it.stop(this) }
        val item = com.riziuzi.bamboo.web.WebState.itemOf(block) { getSharedPreferences("ui", Context.MODE_PRIVATE).getString("slot:$it", null) }?.let { dao.planItem(it) }
        val name = item?.let(com.riziuzi.bamboo.web.WebState::name) ?: block.title?.takeIf { it.isNotBlank() } ?: com.riziuzi.bamboo.text.Subjects.chosen(this)
        Notifications.update(this, Notifications.focus(this, block, dao.active(), listening, pause, name, call))
        com.riziuzi.bamboo.notify.Notes.hideSoon(this)
    }

    /**
     * Opens the check-in pop-up and waits until it has decided. The pop-up saves the answer itself; if it never
     * opens (screen on another app and the banner ignored), no answer by the deadline counts as silence.
     */
    private suspend fun runCheckIn(blockId: String, index: Int) {
        val dao = BambooDb.get(this).dao()
        if (!asks(this, dao.block(blockId))) {
            FocusEngine.onCheckIn(this, blockId, index, Heard.Unasked)
            settle(dao.block(blockId))
            return
        }
        FocusEngine.markAsked(this, blockId, index)
        val key = CheckIns.key(blockId, index)
        CheckIns.later = null
        CheckIns.typed = null
        do {
            if (!afterCall(blockId, index)) CheckIns.typed = key
        } while (waits(blockId, index) && askOnce(blockId, index, key))
        CheckIns.later = null
        CheckIns.typed = null
        CheckIns.cancel(this)
        settle(dao.block(blockId))
    }

    /** Whether the block still waits for the answer to this check-in. */
    private suspend fun waits(blockId: String, index: Int): Boolean {
        val dao = BambooDb.get(this).dao()
        val a = dao.active()
        return dao.block(blockId)?.status == BlockStatus.IN_PROGRESS.name && a != null && a.blockId == blockId && a.sessionIndex == index
    }

    /**
     * A phone call holds the microphone, and nobody can answer two at once: the question waits for the end of the call.
     * False: the call goes on for too long ([CALL_MS], an online class [ONLINE_MS]), and the answer is typed.
     */
    private suspend fun afterCall(blockId: String, index: Int): Boolean {
        val am = getSystemService(android.media.AudioManager::class.java)
        if (!AlarmLoud.calls(am)) return true
        VoiceLog.add("checkin:$index:call")
        refresh(call = true)
        val from = android.os.SystemClock.elapsedRealtime()
        var marked = from
        while (AlarmLoud.calls(am)) {
            delay(1000)
            if (!waits(blockId, index)) return true
            val now = android.os.SystemClock.elapsedRealtime()
            if (now - from > if (AlarmLoud.online(am)) ONLINE_MS else CALL_MS) { FocusEngine.markAsked(this, blockId, index); return false }
            // The time to answer has not begun yet.
            if (now - marked > 60_000L) { marked = now; FocusEngine.markAsked(this, blockId, index) }
        }
        delay(3000)
        FocusEngine.markAsked(this, blockId, index)
        return true
    }

    /** Opens the page and waits until it has decided. True: a call came in between, so it has to be asked again. */
    private suspend fun askOnce(blockId: String, index: Int, key: String): Boolean {
        val dao = BambooDb.get(this).dao()
        val am = getSystemService(android.media.AudioManager::class.java)
        refresh(listening = true)
        val sessions = dao.block(blockId)?.targetSessions ?: 1
        CheckIns.open(this, blockId, index, sessions)
        val began = System.currentTimeMillis()
        // Not allowed to open by itself: the student has to find the notification first, and gets the time for it.
        var unseenBy = began + FocusTiming.listenMs(this) + if (CheckIns.opensItself(this)) CheckIns.GRACE_MS else CheckIns.TAP_GRACE_MS
        var nudged = false
        val hardStop = began + FocusTiming.listenMs(this) + 8 * 60_000L
        while (true) {
            delay(500)
            if (!waits(blockId, index)) return false
            // The page went away for a call, or a call began before anybody saw the page.
            if (CheckIns.later == key || (CheckIns.typed != key && CheckIns.shownKey != key && AlarmLoud.calls(am))) {
                CheckIns.later = null
                CheckIns.shownKey = null
                CheckIns.cancel(this)
                return true
            }
            val now = System.currentTimeMillis()
            if (!nudged && CheckIns.shownKey != key && now > began + CheckIns.NUDGE_MS) {
                nudged = true
                // It should have opened and did not (the PIN pad was up, for example): also then it has to be found first.
                unseenBy = began + FocusTiming.listenMs(this) + CheckIns.TAP_GRACE_MS
                CheckIns.nudge(this, blockId, index)
            }
            if ((CheckIns.shownKey != key && now > unseenBy) || now > hardStop) {
                VoiceLog.add("checkin:$index:unanswered")
                // Nobody saw it because of a call that went on and on: that is no missed answer.
                FocusEngine.onCheckIn(this, blockId, index, if (CheckIns.typed == key) Heard.Failed("CALL") else Heard.Silence)
                return false
            }
        }
    }

    /** After a check-in: the block goes on, the next one of the plan begins, the loop has its break, or it is all over. */
    private suspend fun settle(block: com.riziuzi.bamboo.data.BlockRow?) {
        if (block != null && block.status == BlockStatus.IN_PROGRESS.name) { refresh(); return }
        if (com.riziuzi.bamboo.plan.DayPlan.goWaiting(this, block)) { com.riziuzi.bamboo.plan.DayPlan.reschedule(this); refresh(); return }
        // "Go on" after ten minutes has begun the next block already: this service belongs to it now.
        if (BambooDb.get(this).dao().runningBlockOf("FOCUS") != null) { refresh(); return }
        val next = block?.let { Loop.after(this, it) }
        if (next != null && next.atUtc <= System.currentTimeMillis()) { Loop.go(this); return }
        if (block != null && next == null) Notifications.showResult(this, block)
        finishService()
    }

    private fun finishService() {
        blockId = null
        com.riziuzi.bamboo.phone.Quiet.stop(this)
        guard?.cancel()
        // The plan goes on from here: a night that waited for this block begins now, with its alarm.
        val app = applicationContext
        CheckIns.scope.launch { runCatching { com.riziuzi.bamboo.plan.DayPlan.reschedule(app) } }
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
        com.riziuzi.bamboo.phone.KuroWatch.look()
    }

    override fun onDestroy() {
        com.riziuzi.bamboo.phone.Quiet.stop(this)
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        /** A block that somebody began freely: no plan and no friend stands behind it. */
        private fun free(ctx: Context, b: com.riziuzi.bamboo.data.BlockRow) =
            b.planRef == null && b.queueId == null && ctx.getSharedPreferences("ui", Context.MODE_PRIVATE).getString("slot:${b.clientEventId}", null) == null

        /** Whether this block asks with the voice: a planned one unless that is off in Settings, a free one only if it was chosen. */
        fun asks(ctx: Context, b: com.riziuzi.bamboo.data.BlockRow?): Boolean = b == null ||
            com.riziuzi.bamboo.web.Choices.on(ctx, if (free(ctx, b)) "voicefree" else "voicecheck") || Back.isTen(ctx, b.clientEventId) || FocusEngine.isTest(ctx, b.clientEventId)

        /** How long a check-in waits for the end of a phone call, and of a call over the internet. */
        const val CALL_MS = 20 * 60_000L
        const val ONLINE_MS = 5 * 60_000L

        const val ACTION_START = "com.riziuzi.bamboo.FOCUS_START"
        const val ACTION_BOUNDARY = "com.riziuzi.bamboo.FOCUS_BOUNDARY"
        const val ACTION_STOP = "com.riziuzi.bamboo.FOCUS_STOP"
        const val ACTION_CANCEL = "com.riziuzi.bamboo.FOCUS_CANCEL"
        const val ACTION_PAUSE = "com.riziuzi.bamboo.FOCUS_PAUSE"
        const val ACTION_HOLD = "com.riziuzi.bamboo.FOCUS_HOLD"
        const val ACTION_RESUME = "com.riziuzi.bamboo.FOCUS_RESUME"
        const val ACTION_REFRESH = "com.riziuzi.bamboo.FOCUS_REFRESH"

        /** Redraws the focus notification (the desk camera's dot changed). Only while a block runs. */
        fun hold(ctx: Context) {
            runCatching { ContextCompat.startForegroundService(ctx, Intent(ctx, FocusService::class.java).setAction(ACTION_HOLD)) }
        }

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
