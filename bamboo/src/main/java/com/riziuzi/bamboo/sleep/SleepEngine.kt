package com.riziuzi.bamboo.sleep

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.os.Build
import com.riziuzi.bamboo.core.BlockStatus
import com.riziuzi.bamboo.core.BlockType
import com.riziuzi.bamboo.core.EndReason
import com.riziuzi.bamboo.core.Ids
import com.riziuzi.bamboo.core.Rules
import com.riziuzi.bamboo.data.AlarmRow
import com.riziuzi.bamboo.data.BambooDb
import com.riziuzi.bamboo.data.BlockRow
import com.riziuzi.bamboo.data.Letters
import com.riziuzi.bamboo.ui.PushupGateActivity
import java.time.ZoneId

/** Test hooks (debug builds only): a short wind-down so the emulator tour runs in seconds. */
object SleepTiming {
    @Volatile var windDownMsOverride: Long? = null

    fun windDownMs(ctx: Context): Long {
        val debuggable = (ctx.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        return windDownMsOverride?.takeIf { debuggable } ?: (Rules.WIND_DOWN_MINUTES * 60_000L)
    }
}

/**
 * The sleep-wake block (handbook Ch 2 and 3): a 5-minute wind-down, then the phone stays face-down until the
 * wake-up time, then an alarm that only stops after 10 push-ups on camera. Night sleep and naps work the same.
 * The working state (wind-down end, wake time, ringing) is kept on the phone only; the block row is synced.
 */
object SleepEngine {
    private const val WAKE_CODE = 4200

    /** "I'm waking up": one quiet minute to get out of bed and set the phone down for the push-ups. */
    const val QUIET_MS = 60_000L

    /** The running timer can be dragged down to this, so the alarm can be tried in a few seconds. */
    const val MIN_LEFT_MS = 5_000L

    data class State(
        val blockId: String,
        val startedAtUtc: Long,
        val windDownEndsAtUtc: Long,
        val wakeAtUtc: Long,
        val nap: Boolean,
        val ringingSinceUtc: Long?,
        val firstRepAtUtc: Long?,
        val quietUntilUtc: Long?,
        /** Push-ups done so far this morning, kept when the push-up screen is left and opened again. */
        val reps: Int = 0,
    ) {
        fun windingDown(now: Long) = now < windDownEndsAtUtc
        val ringing get() = ringingSinceUtc != null
        fun quiet(now: Long) = quietUntilUtc != null && now < quietUntilUtc
    }

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("sleep", Context.MODE_PRIVATE)

    fun state(ctx: Context): State? {
        val p = prefs(ctx)
        val id = p.getString("blockId", null) ?: return null
        return State(
            blockId = id,
            startedAtUtc = p.getLong("startedAt", 0),
            windDownEndsAtUtc = p.getLong("windDownEnds", 0),
            wakeAtUtc = p.getLong("wakeAt", 0),
            nap = p.getBoolean("nap", false),
            ringingSinceUtc = p.getLong("ringingSince", 0).takeIf { it > 0 },
            firstRepAtUtc = p.getLong("firstRep", 0).takeIf { it > 0 },
            quietUntilUtc = p.getLong("quietUntil", 0).takeIf { it > 0 },
            reps = p.getInt("reps", 0),
        )
    }

    private fun clearState(ctx: Context) = prefs(ctx).edit().clear().apply()

    /** Starts a sleep block now that ends with the alarm at [wakeAtUtc]. Returns the block id. */
    suspend fun start(ctx: Context, wakeAtUtc: Long, nap: Boolean, queueId: String? = null): String {
        val dao = BambooDb.get(ctx).dao()
        dao.runningBlockOf(BlockType.SLEEP_WAKE.name)?.let { return it.clientEventId }
        val now = System.currentTimeMillis()
        val zone = ZoneId.systemDefault()
        val block = BlockRow(
            clientEventId = Ids.new(),
            queueId = queueId,
            blockType = BlockType.SLEEP_WAKE.name,
            habitDay = Rules.habitDay(now, zone).toString(),
            slotBucket = Rules.slotAt(now, zone).name,
            plannedMinutes = ((wakeAtUtc - now) / 60_000L).toInt(),
            targetSessions = 1,
            completedSessions = 0,
            status = BlockStatus.IN_PROGRESS.name,
            endReason = null,
            startedAtUtc = now,
            endedAtUtc = null,
            timezone = zone.id,
            sessionMs = wakeAtUtc - now,
            wakeDelaySeconds = null,
            lockBreachCount = 0,
            schemaVersion = Rules.SCHEMA_VERSION,
            ruleVersion = Rules.VERSION,
            planRef = queueId,
        )
        dao.insertBlock(block)
        dao.enqueue(Letters.blockStarted(block, now))
        prefs(ctx).edit()
            .putString("blockId", block.clientEventId)
            .putLong("startedAt", now)
            .putLong("windDownEnds", now + SleepTiming.windDownMs(ctx))
            .putLong("wakeAt", wakeAtUtc)
            .putBoolean("nap", nap)
            .apply()
        scheduleWake(ctx, wakeAtUtc, block.clientEventId)
        return block.clientEventId
    }

    /** The phone was picked up or turned over after the wind-down: counted once per pick-up. */
    suspend fun breach(ctx: Context): Int? {
        val s = state(ctx) ?: return null
        val now = System.currentTimeMillis()
        if (s.windingDown(now) || s.ringing) return null
        val dao = BambooDb.get(ctx).dao()
        val b = dao.block(s.blockId) ?: return null
        if (b.status != BlockStatus.IN_PROGRESS.name) return null
        val updated = b.copy(lockBreachCount = b.lockBreachCount + 1)
        dao.updateBlock(updated)
        return updated.lockBreachCount
    }

    /**
     * The student dragged the running timer down to [leftMs] from now. During the wind-down it ends sooner;
     * after it, the alarm rings sooner. It can only be shortened, and never below [MIN_LEFT_MS].
     */
    suspend fun shorten(ctx: Context, leftMs: Long): State? {
        val s = state(ctx) ?: return null
        if (s.ringing) return s
        val now = System.currentTimeMillis()
        val left = leftMs.coerceAtLeast(MIN_LEFT_MS)
        if (s.windingDown(now)) {
            val at = (now + left).coerceAtMost(s.windDownEndsAtUtc)
            prefs(ctx).edit().putLong("windDownEnds", at).apply()
        } else {
            val at = (now + left).coerceAtMost(s.wakeAtUtc)
            if (at == s.wakeAtUtc) return s
            prefs(ctx).edit().putLong("wakeAt", at).apply()
            val dao = BambooDb.get(ctx).dao()
            dao.block(s.blockId)?.takeIf { it.status == BlockStatus.IN_PROGRESS.name }?.let { b ->
                dao.updateBlock(b.copy(plannedMinutes = ((at - b.startedAtUtc) / 60_000L).toInt(), sessionMs = at - b.startedAtUtc))
            }
            scheduleWake(ctx, at, s.blockId)
        }
        return state(ctx)
    }

    /** Starts the quiet minute; returns when it ends. */
    fun startQuiet(ctx: Context): Long {
        val until = System.currentTimeMillis() + QUIET_MS
        prefs(ctx).edit().putLong("quietUntil", until).apply()
        return until
    }

    fun endQuiet(ctx: Context) {
        prefs(ctx).edit().remove("quietUntil").apply()
    }

    fun markRinging(ctx: Context) {
        if (state(ctx)?.ringing == true) return
        prefs(ctx).edit().putLong("ringingSince", System.currentTimeMillis()).apply()
    }

    fun setReps(ctx: Context, n: Int) {
        if (state(ctx) == null) return
        prefs(ctx).edit().putInt("reps", n).apply()
    }

    fun markFirstRep(ctx: Context) {
        if (state(ctx)?.firstRepAtUtc != null) return
        prefs(ctx).edit().putLong("firstRep", System.currentTimeMillis()).apply()
    }

    /** All push-ups done: the block is complete; the wake delay is from the planned time to now. */
    suspend fun complete(ctx: Context): BlockRow? = finish(ctx, EndReason.PUSHUPS_DONE)

    /** Stopped before the push-ups (by the student, or the alarm went unanswered). */
    suspend fun end(ctx: Context, reason: EndReason): BlockRow? = finish(ctx, reason)

    private suspend fun finish(ctx: Context, reason: EndReason): BlockRow? {
        val s = state(ctx) ?: return null
        val dao = BambooDb.get(ctx).dao()
        val b = dao.block(s.blockId)
        cancelWake(ctx)
        clearState(ctx)
        if (b == null || b.status != BlockStatus.IN_PROGRESS.name) return null
        val now = System.currentTimeMillis()
        val done = reason == EndReason.PUSHUPS_DONE
        val ended = b.copy(
            completedSessions = if (done) 1 else 0,
            status = if (done) BlockStatus.COMPLETED.name else BlockStatus.MISSED.name,
            endReason = reason.name,
            endedAtUtc = now,
            wakeDelaySeconds = if (done || reason == EndReason.ALARM_TIMEOUT) ((now - s.wakeAtUtc) / 1000).toInt().coerceAtLeast(0) else null,
        )
        dao.updateBlock(ended)
        dao.enqueue(Letters.blockEnded(ended, now))
        runCatching { com.riziuzi.bamboo.rest.RestWidget.refresh(ctx) }
        return ended
    }

    /** After a restart of the phone or the app: set the wake-up alarm again. Returns the state if still running. */
    suspend fun recover(ctx: Context): State? {
        val s = state(ctx) ?: return null
        val b = BambooDb.get(ctx).dao().block(s.blockId)
        if (b == null || b.status != BlockStatus.IN_PROGRESS.name) {
            clearState(ctx); return null
        }
        if (!s.ringing) scheduleWake(ctx, maxOf(s.wakeAtUtc, System.currentTimeMillis() + 2_000), s.blockId)
        return s
    }

    private fun wakeIntent(ctx: Context): PendingIntent = PendingIntent.getBroadcast(
        ctx, WAKE_CODE, Intent(ctx, WakeReceiver::class.java).setAction(WakeReceiver.ACTION),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    suspend fun scheduleWake(ctx: Context, atUtc: Long, blockId: String) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        val show = PendingIntent.getActivity(
            ctx, WAKE_CODE + 1, Intent(ctx, PushupGateActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) {
            am.setAlarmClock(AlarmManager.AlarmClockInfo(atUtc, show), wakeIntent(ctx))
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atUtc, wakeIntent(ctx))
        }
        BambooDb.get(ctx).dao().putAlarm(AlarmRow(WAKE_CODE, blockId, null, atUtc, "wake"))
    }

    private suspend fun cancelWake(ctx: Context) {
        ctx.getSystemService(AlarmManager::class.java).cancel(wakeIntent(ctx))
        BambooDb.get(ctx).dao().dropAlarm(WAKE_CODE)
    }
}
