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
import com.riziuzi.bamboo.core.LateRule
import com.riziuzi.bamboo.core.Rules
import com.riziuzi.bamboo.data.AlarmRow
import com.riziuzi.bamboo.data.BambooDb
import com.riziuzi.bamboo.data.BlockRow
import com.riziuzi.bamboo.data.Letters
import com.riziuzi.bamboo.morning.Ears
import com.riziuzi.bamboo.morning.Morning
import com.riziuzi.bamboo.morning.MornEq
import com.riziuzi.bamboo.morning.NotYet
import com.riziuzi.bamboo.morning.Past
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
    private const val SOFT_CODE = 4210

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
        /** The soft music before the alarm: when it begins (0: none), how loud (1 to 8), and since when it plays. */
        val softAtUtc: Long = 0,
        val loud: Int = 4,
        val softSinceUtc: Long? = null,
        /** How often "Not yet" made the music softer. */
        val calmer: Int = 0,
        /** In how many minutes the alarm becomes loud (3, as it always was, until the mornings taught something else). */
        val rise: Double = 3.0,
        /** The most that the first "Not yet" gives, in minutes. */
        val pull: Double = 5.0,
        /** The push-ups of this morning: the number that was chosen, or fewer after a short night. */
        val push: Int = -1,
        val short: Boolean = false,
        /** The person is away: nothing rings on this morning. */
        val off: Boolean = false,
        /** Minutes that "Not yet" gave so far, the last of them, and how long the quiet time is that runs now. */
        val given: Double = 0.0,
        val lastGiven: Double = 0.0,
        val quietMs: Long = QUIET_MS,
        /** "I am up" was touched. */
        val upAtUtc: Long? = null,
        /** How long the plan's night is, in minutes: from it follows when little sleep is left ([LateRule]). */
        val planned: Int = LateRule.NIGHT,
        /** The student has slept already, or was asked about a later alarm: then nobody asks (again). */
        val slept: Boolean = false,
        val asked: Boolean = false,
        /** The bubbles made the alarm silent until then; without a push-up it rings again. */
        val silentUntilUtc: Long? = null,
    ) {
        /** What the next "Not yet" may give at the most, before the room for it is counted. */
        val last get() = if (lastGiven > 0) lastGiven else pull

        /** The music plays now, and the alarm has not begun. */
        val soft get() = softSinceUtc != null && ringingSinceUtc == null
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
            softAtUtc = p.getLong("softAt", 0),
            loud = p.getInt("loud", 4),
            softSinceUtc = p.getLong("softSince", 0).takeIf { it > 0 },
            calmer = p.getInt("calmer", 0),
            rise = p.getFloat("rise", 3f).toDouble(),
            pull = p.getFloat("pull", 5f).toDouble().coerceAtLeast(1.0),
            push = p.getInt("push", -1),
            short = p.getBoolean("short", false),
            off = p.getBoolean("off", false),
            given = p.getFloat("given", 0f).toDouble(),
            lastGiven = p.getFloat("lastGiven", 0f).toDouble(),
            quietMs = p.getLong("quietMs", QUIET_MS),
            upAtUtc = p.getLong("upAt", 0).takeIf { it > 0 },
            planned = p.getInt("planned", LateRule.NIGHT),
            slept = p.getBoolean("slept", false),
            asked = p.getBoolean("asked", false),
            silentUntilUtc = p.getLong("silentUntil", 0).takeIf { it > 0 },
        )
    }

    private fun clearState(ctx: Context) {
        prefs(ctx).edit().clear().apply()
        com.riziuzi.bamboo.phone.Quiet.stop(ctx, night = true)
        com.riziuzi.bamboo.notify.Notes.hideBed(ctx)
    }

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
            .putInt("planned", dao.plan().firstOrNull { it.blockType == BlockType.SLEEP_WAKE.name && !it.nap }?.minutes ?: LateRule.NIGHT)
            .apply()
        plan(ctx, now, wakeAtUtc, nap)
        if (!nap) NightAlarm.clear(ctx)
        // Its time is here already ([NightAlarm.ring]): then the caller lets it ring.
        if (wakeAtUtc > now) scheduleWake(ctx, wakeAtUtc, block.clientEventId)
        return block.clientEventId
    }

    /** What the mornings taught: when the music begins, how loud it is, and how many push-ups this morning asks for. */
    private fun plan(ctx: Context, startedAt: Long, wakeAtUtc: Long, nap: Boolean) {
        val n = runCatching { Morning.night(ctx, startedAt, wakeAtUtc, nap) }.getOrNull() ?: return
        prefs(ctx).edit()
            .putLong("softAt", if (n.off) 0 else n.softAt).putInt("loud", n.loud).putFloat("rise", n.rise.toFloat()).putFloat("pull", n.pull.toFloat())
            .putInt("push", n.push).putInt("pushChosen", WakePushups.now(ctx)).putBoolean("short", n.short).putBoolean("off", n.off)
            .apply()
    }

    /** The pause was changed while a night runs: the alarm of this night follows at once. */
    suspend fun nightsChanged(ctx: Context) {
        val s = state(ctx)
        if (s == null || s.nap) com.riziuzi.bamboo.plan.DayPlan.nightAlarm(ctx)
        if (s == null || s.ringing || s.soft) return
        plan(ctx, s.startedAtUtc, s.wakeAtUtc, s.nap)
        scheduleWake(ctx, s.wakeAtUtc, s.blockId)
    }

    /** How many push-ups end this alarm. A number changed in Settings during the night counts at once. */
    fun pushups(ctx: Context): Int {
        val now = WakePushups.now(ctx)
        val p = prefs(ctx)
        return p.getInt("push", -1).takeIf { it >= 0 && p.getInt("pushChosen", now) == now } ?: now
    }

    /** The most that the next "Not yet" may give, in minutes (0: no time is left). */
    fun notYet(ctx: Context): Double = state(ctx)?.let { NotYet.next(it.given, it.last) } ?: 0.0

    /** The phone was picked up or turned over after the wind-down: counted once per pick-up. */
    suspend fun breach(ctx: Context): Int? {
        val s = state(ctx) ?: return null
        val now = System.currentTimeMillis()
        if (s.windingDown(now) || s.ringing || s.soft) return null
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
            // The timer was pulled down past the music: then there is no music, only the alarm.
            prefs(ctx).edit().putLong("wakeAt", at).putLong("softAt", if (s.softAtUtc > 0 && at - s.softAtUtc > 60_000L) s.softAtUtc else 0).apply()
            val dao = BambooDb.get(ctx).dao()
            dao.block(s.blockId)?.takeIf { it.status == BlockStatus.IN_PROGRESS.name }?.let { b ->
                dao.updateBlock(b.copy(plannedMinutes = ((at - b.startedAtUtc) / 60_000L).toInt(), sessionMs = at - b.startedAtUtc))
            }
            scheduleWake(ctx, at, s.blockId)
        }
        return state(ctx)
    }

    /** The student has slept in this night ([slept]), or was asked about a later alarm. */
    fun markSlept(ctx: Context) = prefs(ctx).edit().putBoolean("slept", true).apply()
    /** Bedtime was said ([com.riziuzi.bamboo.notify.Notes.bed]), and is said once more if the phone is still in use when the wind-down ends. */
    fun markBed(ctx: Context, oncemore: Boolean) = prefs(ctx).edit().putBoolean("bed", oncemore).apply()
    fun bed(ctx: Context) = prefs(ctx).getBoolean("bed", false)
    fun markAsked(ctx: Context) = prefs(ctx).edit().putBoolean("asked", true).apply()

    /**
     * Still awake late in the night, the student chose a later alarm for this one morning. The plan stays as it is. The
     * music and the push-ups follow from the sleep that is really left, and what the plan has before the new time is
     * left out on that day, because nobody can study while asleep. Returns the names of what is left out.
     */
    suspend fun later(ctx: Context, wakeAtUtc: Long): List<String> {
        val s = state(ctx) ?: return emptyList()
        if (s.ringing || s.soft || s.nap || wakeAtUtc <= s.wakeAtUtc) return emptyList()
        val now = System.currentTimeMillis()
        prefs(ctx).edit().putLong("wakeAt", wakeAtUtc).putBoolean("asked", true).apply()
        plan(ctx, now, wakeAtUtc, nap = false)
        val dao = BambooDb.get(ctx).dao()
        dao.block(s.blockId)?.takeIf { it.status == BlockStatus.IN_PROGRESS.name }?.let { b ->
            dao.updateBlock(b.copy(plannedMinutes = ((wakeAtUtc - b.startedAtUtc) / 60_000L).toInt(), sessionMs = wakeAtUtc - b.startedAtUtc))
        }
        scheduleWake(ctx, wakeAtUtc, s.blockId)
        val out = missed(ctx, now, wakeAtUtc)
        val day = java.time.Instant.ofEpochMilli(wakeAtUtc).atZone(ZoneId.systemDefault()).toLocalDate()
        out.forEach { com.riziuzi.bamboo.plan.DayPlan.skipOn(ctx, it, day) }
        com.riziuzi.bamboo.plan.DayPlan.reschedule(ctx)
        return out.map { com.riziuzi.bamboo.plan.DayPlan.title(it) }
    }

    /** The study blocks that would begin before [wakeAtUtc]. */
    suspend fun missed(ctx: Context, now: Long, wakeAtUtc: Long): List<com.riziuzi.bamboo.data.PlanItem> =
        com.riziuzi.bamboo.plan.DayPlan.real(ctx, BambooDb.get(ctx).dao().plan()).filter { it.blockType == BlockType.FOCUS.name && com.riziuzi.bamboo.plan.DayPlan.nextStart(it, now) < wakeAtUtc }.sortedBy { it.startMinute }

    /** Starts the quiet minute, or the longer quiet time that "Not yet" asked for ([ms]); returns when it ends. */
    fun startQuiet(ctx: Context, ms: Long = QUIET_MS): Long {
        val until = System.currentTimeMillis() + ms
        val s = state(ctx)
        prefs(ctx).edit().putLong("quietUntil", until).putLong("quietMs", ms)
            .putFloat("given", ((s?.given ?: 0.0) + ms / 60_000.0).toFloat()).putFloat("lastGiven", (ms / 60_000.0).toFloat()).apply()
        return until
    }

    /** The soft music begins (or goes on after a restart). Returns since when it plays. */
    fun markSoft(ctx: Context): Long = state(ctx)?.softSinceUtc ?: System.currentTimeMillis().also { prefs(ctx).edit().putLong("softSince", it).apply() }

    fun calmer(ctx: Context, n: Int) = prefs(ctx).edit().putInt("calmer", n).apply()

    /** The phone was touched while the music played: it was heard. */
    fun heard(ctx: Context) = prefs(ctx).edit().putBoolean("heard", true).apply()

    /** "I am up", during the music or at the alarm. */
    fun markUp(ctx: Context) {
        if (state(ctx)?.upAtUtc != null) return
        prefs(ctx).edit().putLong("upAt", System.currentTimeMillis()).apply()
    }

    /** The bubbles: silent until [until] (null: the alarm rings). */
    fun silent(ctx: Context, until: Long?) = prefs(ctx).edit().putLong("silentUntil", until ?: 0).apply()

    fun endQuiet(ctx: Context) {
        prefs(ctx).edit().remove("quietUntil").apply()
    }

    fun markRinging(ctx: Context) {
        if (state(ctx)?.ringing == true) return
        prefs(ctx).edit().putLong("ringingSince", System.currentTimeMillis()).apply()
        com.riziuzi.bamboo.phone.Quiet.stop(ctx, night = true)
        // A study block that still runs has its own, which would keep the page of the alarm from opening.
        com.riziuzi.bamboo.phone.Quiet.stop(ctx)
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

    /** A morning without an alarm: the night simply ends, and nobody got up late. */
    suspend fun sleptIn(ctx: Context): BlockRow? = finish(ctx, EndReason.ALL_SESSIONS_DONE)

    /** Stopped before the push-ups (by the student, or the alarm went unanswered). */
    suspend fun end(ctx: Context, reason: EndReason): BlockRow? = finish(ctx, reason)

    private fun lately(ctx: Context) = ctx.getSharedPreferences("lately", Context.MODE_PRIVATE)

    /** The block of the last sleep that was a nap: a short night is not called one. */
    fun lastNap(ctx: Context): String? = lately(ctx).getString("nap", null)

    private suspend fun finish(ctx: Context, reason: EndReason): BlockRow? {
        val s = state(ctx) ?: return null
        val dao = BambooDb.get(ctx).dao()
        val b = dao.block(s.blockId)
        val touched = prefs(ctx).getBoolean("heard", false)
        cancelWake(ctx)
        clearState(ctx)
        if (s.nap) lately(ctx).edit().putString("nap", s.blockId).apply()
        if (!s.nap) com.riziuzi.bamboo.plan.DayPlan.nightOver(ctx, byHand = reason == EndReason.STOPPED_BY_STUDENT && !s.ringing && System.currentTimeMillis() < s.wakeAtUtc)
        if (b == null || b.status != BlockStatus.IN_PROGRESS.name) return null
        val now = System.currentTimeMillis()
        val done = reason == EndReason.PUSHUPS_DONE || reason == EndReason.ALL_SESSIONS_DONE
        // An alarm after a night that never began ([NightAlarm]) teaches nothing about getting up.
        if (reason == EndReason.PUSHUPS_DONE && !s.nap && s.startedAtUtc < s.wakeAtUtc) runCatching { learn(ctx, s, now, touched) }
        val ended = b.copy(
            completedSessions = if (done) 1 else 0,
            status = if (done) BlockStatus.COMPLETED.name else BlockStatus.MISSED.name,
            endReason = reason.name,
            endedAtUtc = now,
            wakeDelaySeconds = if (reason == EndReason.PUSHUPS_DONE || reason == EndReason.ALARM_TIMEOUT) ((now - s.wakeAtUtc) / 1000).toInt().coerceAtLeast(0) else null,
        )
        dao.updateBlock(ended)
        dao.enqueue(Letters.blockEnded(ended, now))
        runCatching { com.riziuzi.bamboo.rest.RestWidget.refresh(ctx) }
        return ended
    }

    /** The morning is kept, so that the next ones fit better: how long it took from the first sound, and what was heard. */
    private suspend fun learn(ctx: Context, s: State, now: Long, touched: Boolean) {
        val zone = ZoneId.systemDefault()
        val up = minOf(s.upAtUtc ?: now, s.firstRepAtUtc ?: now)
        val from = s.softSinceUtc ?: s.wakeAtUtc
        val at = java.time.Instant.ofEpochMilli(s.wakeAtUtc).atZone(zone)
        // Without the music the morning would have been ten minutes longer: the numbers stay comparable.
        val minutes = (up - from) / 60_000.0 + if (s.softSinceUtc == null) MornEq.X().music else 0.0
        val step = if (s.softSinceUtc == null) 0 else s.loud
        Morning.log(ctx, Past(at.toLocalDate(), minutes.coerceIn(0.0, 90.0), step, Ears.heard(touched, (up - s.wakeAtUtc) / 60_000.0), s.given, (s.wakeAtUtc - s.startedAtUtc) / 3_600_000.0), Morning.first(ctx, at.hour * 60 + at.minute), touched)
    }

    /** After a restart of the phone or the app: set the wake-up alarm again. Returns the state if still running. */
    suspend fun recover(ctx: Context): State? {
        val s = state(ctx) ?: run { closeLost(ctx); return null }
        val b = BambooDb.get(ctx).dao().block(s.blockId)
        if (b == null || b.status != BlockStatus.IN_PROGRESS.name) {
            clearState(ctx); LockedWake.clear(ctx); return null
        }
        // The phone was off for a long time after the alarm: nobody wants to be woken up at noon. The night ends here.
        if (System.currentTimeMillis() - s.wakeAtUtc - (s.given * 60_000).toLong() > LockedWake.LATE_MS) {
            if (s.ringing || LockedWake.rang(ctx)) finish(ctx, EndReason.ALARM_TIMEOUT)
            else { cancelWake(ctx); clearState(ctx); closeLost(ctx); if (!s.nap && !s.off) com.riziuzi.bamboo.notify.Notes.phoneOff(ctx, s.wakeAtUtc) }
            return null
        }
        if (!s.ringing) scheduleWake(ctx, maxOf(s.wakeAtUtc, System.currentTimeMillis() + 2_000), s.blockId)
        return s
    }

    /**
     * A night that only half ended (the phone went off in that very moment): its row still runs, and nothing else knows
     * of it. Then the app stood on a page without a clock and without a way out. The row is closed here; past its
     * wake-up time the night counts, because it was not the person who stopped it.
     */
    private suspend fun closeLost(ctx: Context) {
        val dao = BambooDb.get(ctx).dao()
        val b = dao.runningBlockOf(BlockType.SLEEP_WAKE.name) ?: return
        val now = System.currentTimeMillis()
        if (now - b.startedAtUtc in 0L..10_000L) return // just starting: its row is written a moment before the rest
        val wake = b.startedAtUtc + b.sessionMs
        val slept = now >= wake
        val ended = b.copy(
            completedSessions = if (slept) 1 else 0,
            status = if (slept) BlockStatus.COMPLETED.name else BlockStatus.MISSED.name,
            endReason = EndReason.APP_STOPPED.name,
            endedAtUtc = minOf(now, wake).coerceAtLeast(b.startedAtUtc),
        )
        dao.updateBlock(ended)
        dao.enqueue(Letters.blockEnded(ended, now))
    }

    private fun softIntent(ctx: Context): PendingIntent = PendingIntent.getBroadcast(
        ctx, SOFT_CODE, Intent(ctx, WakeReceiver::class.java).setAction(WakeReceiver.ACTION_SOFT),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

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
        val s = state(ctx)
        // Kept once more where it can be read before the first PIN after a restart.
        if (s?.off == true) LockedWake.clear(ctx) else LockedWake.keep(ctx, atUtc)
        am.cancel(softIntent(ctx))
        if (s != null && s.softAtUtc > System.currentTimeMillis() && s.softAtUtc < atUtc) runCatching {
            if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, s.softAtUtc, softIntent(ctx))
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, s.softAtUtc, softIntent(ctx))
        }
        // A morning without an alarm: the night still ends at its time, but the phone shows no alarm for it.
        if (s?.off == true) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atUtc, wakeIntent(ctx))
        else if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) {
            am.setAlarmClock(AlarmManager.AlarmClockInfo(atUtc, show), wakeIntent(ctx))
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atUtc, wakeIntent(ctx))
        }
        BambooDb.get(ctx).dao().putAlarm(AlarmRow(WAKE_CODE, blockId, null, atUtc, "wake"))
    }

    private suspend fun cancelWake(ctx: Context) {
        ctx.getSystemService(AlarmManager::class.java).apply { cancel(wakeIntent(ctx)); cancel(softIntent(ctx)) }
        LockedWake.clear(ctx)
        BambooDb.get(ctx).dao().dropAlarm(WAKE_CODE)
    }
}
