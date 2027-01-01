package com.riziuzi.bamboo.focus

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.riziuzi.bamboo.core.BlockType
import com.riziuzi.bamboo.core.EndReason
import com.riziuzi.bamboo.data.BambooDb
import com.riziuzi.bamboo.data.BlockRow
import com.riziuzi.bamboo.data.PlanItem
import com.riziuzi.bamboo.notify.Notes
import com.riziuzi.bamboo.plan.DayPlan
import com.riziuzi.bamboo.plan.Sessions
import com.riziuzi.bamboo.rest.Rest
import com.riziuzi.bamboo.sleep.SleepEngine
import com.riziuzi.bamboo.voice.VoiceLog
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Continue: the time of a planned block runs and nobody studies, because it was missed, stopped, or never began. One tap
 * studies on, always up to the planned end. The minutes that are left get check-ins like a new block of that length.
 *
 * When a block is stopped by hand, the blocks after it in its session wait as well: they do not begin by themselves, and a
 * notification asks. Continuing with one of them lets the others begin at their own times again.
 */
object GoOn {
    /** With less time left than this, nothing is offered. */
    const val LEAST_MINUTES = 10

    /** What can be continued: [item] on its day ([ref]) until [endUtc]. */
    data class Offer(val item: PlanItem, val ref: String, val startUtc: Long, val endUtc: Long, val minutes: Int)

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences("plan", Context.MODE_PRIVATE)

    /** The study block whose time it is now, if it can be continued; null while anything runs or the plan rests. */
    suspend fun offer(ctx: Context, now: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault()): Offer? {
        val dao = BambooDb.get(ctx).dao()
        if (dao.runningBlock() != null || SleepEngine.state(ctx) != null || Rest.resting(ctx, now)) return null
        return at(ctx, now, zone)?.takeIf { it.minutes >= LEAST_MINUTES }
    }

    /** The planned study block whose time [now] is, not finished and not left out; also one that began before midnight. */
    private suspend fun at(ctx: Context, now: Long, zone: ZoneId, skipped: Boolean = false): Offer? {
        val dao = BambooDb.get(ctx).dao()
        val p = prefs(ctx)
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        for (item in DayPlan.real(ctx, dao.plan())) {
            if (item.blockType != BlockType.FOCUS.name) continue
            for (day in listOf(today, today.minusDays(1))) {
                val start = day.atStartOfDay(zone).plusMinutes(item.startMinute.toLong()).toInstant().toEpochMilli()
                val end = start + item.minutes * 60_000L
                if (!DayPlan.runsOn(item, day) || now < start || now >= end) continue
                val ref = DayPlan.ref(item.id, day)
                if ((!skipped && p.getBoolean("skip:$ref", false)) || dao.runsForPlan(ref).any { it.endReason == EndReason.ALL_SESSIONS_DONE.name }) continue
                return Offer(item, ref, start, end, Math.round((end - now) / 60_000.0).toInt())
            }
        }
        return null
    }

    /** The same for one block that is started by hand in Bamboo, also in its last minutes. Null: its time does not run. */
    suspend fun left(ctx: Context, id: String, now: Long = System.currentTimeMillis()): Offer? = at(ctx, now, ZoneId.systemDefault(), skipped = true)?.takeIf { it.item.id == id && it.minutes >= 1 }

    /** Studies on with the block whose time it is, until its planned end. Null if nothing can be continued any more. */
    suspend fun go(ctx: Context, now: Long = System.currentTimeMillis()): String? {
        val o = offer(ctx, now) ?: return null
        VoiceLog.add("continue:${o.item.id}:${o.minutes}")
        release(ctx, o.ref)
        o.item.subject?.let { com.riziuzi.bamboo.text.Subjects.choose(ctx, it) }
        val dao = BambooDb.get(ctx).dao()
        // It never began by itself (the phone was off): the day still knows how long it was planned.
        if (dao.planned(o.ref) == null) dao.putPlanned(DayPlan.planned(ctx, o.item, o.ref, o.startUtc, now))
        val run = FocusEngine.start(ctx, o.minutes, plant = o.item.plant, title = null, planRef = o.ref, subject = o.item.subject, gap = Gap.of(ctx, o.item))
        com.riziuzi.bamboo.ui.plants.PlantShop.markUsed(ctx, o.item.plant)
        Notes.hideEnd(ctx)
        BeginSound.play(ctx)
        FocusService.start(ctx)
        DayPlan.reschedule(ctx)
        return run
    }

    // ------------------------------------------------------------ after "Stop"

    private fun hold(ref: String) = "hold:$ref"
    private fun from(ref: String) = "holdat:$ref"

    /**
     * [item] waits for the student on the day of [ref], because the block before it in its session was stopped by hand. A
     * block that got another time since then, or stands alone, is a plan of its own again and begins by itself.
     */
    fun holds(ctx: Context, item: PlanItem, ref: String): Boolean =
        prefs(ctx).let { it.getBoolean(hold(ref), false) && it.getInt(from(ref), item.startMinute) == item.startMinute } && item.brk != Sessions.ALONE

    /** The blocks of the session of [id] are taken apart: each of them stands for itself from now on. */
    suspend fun apart(ctx: Context, id: String) = release(ctx, DayPlan.ref(id))

    /** The session of [ref] goes on: its blocks begin by themselves again. */
    suspend fun release(ctx: Context, ref: String) {
        val day = ref.substringAfter("@")
        val e = prefs(ctx).edit()
        session(ctx, ref.substringBefore("@"), day).forEach { (_, r) -> e.remove(hold(r)).remove(from(r)) }
        e.apply()
    }

    /** The blocks of the session that [id] is in, each with its day: after midnight it is the next one. */
    private suspend fun session(ctx: Context, id: String, day: String): List<Pair<PlanItem, String>> {
        val d = runCatching { LocalDate.parse(day) }.getOrNull() ?: return emptyList()
        return Sessions.days(Sessions.with(BambooDb.get(ctx).dao().plan(), id), id).map { (item, shift) -> item to DayPlan.ref(item.id, d.plusDays(shift.toLong())) }
    }

    /** [block] was stopped by hand: the rest of its session waits, and a notification asks whether to continue. */
    suspend fun stopped(ctx: Context, block: BlockRow) {
        val ref = block.planRef ?: block.queueId ?: return
        val e = prefs(ctx).edit()
        session(ctx, ref.substringBefore("@"), ref.substringAfter("@")).dropWhile { it.second != ref }.drop(1).forEach { (i, r) -> e.putBoolean(hold(r), true).putInt(from(r), i.startMinute) }
        e.apply()
    }

    /** One notification: the block whose time it is now. Without a sound after a stop by hand. False: there is nothing to continue. */
    suspend fun ask(ctx: Context): Boolean {
        val o = offer(ctx) ?: return false
        val last = BambooDb.get(ctx).dao().runsForPlan(o.ref).lastOrNull()
        prefs(ctx).edit().putString("goask", key(o, last)).apply()
        Notes.goOn(ctx, DayPlan.title(o.item), o.endUtc, last?.endReason)
        return true
    }

    /** One missed time: this block at these hours, after this run. Another stop, or another time for the block, is a new one. */
    private fun key(o: Offer, last: BlockRow?) = "${o.ref}|${o.item.startMinute}|${o.item.minutes}|${last?.clientEventId.orEmpty()}"

    /** On was tapped: Continue stands right there, so the notification waits. */
    fun turnedOn(ctx: Context, now: Long = System.currentTimeMillis()) = prefs(ctx).edit().putLong("goon", now).apply()

    /**
     * Looks whether study time runs while nobody studies: after silence, when the phone was off at the start, when the block
     * was added or moved into the present. Then one notification asks, once for each such time. With the widget, and after
     * On, the button asks first, and the notification comes only if nobody has tapped it for ten minutes.
     */
    suspend fun watch(ctx: Context, now: Long = System.currentTimeMillis()) {
        val p = prefs(ctx)
        val am = ctx.getSystemService(android.app.AlarmManager::class.java)
        am.cancel(GoOnTap.tap(ctx, GoOnTap.LOOK, LOOK_CODE))
        // While the plan is being changed nothing is asked about it: the change may not be finished.
        if (com.riziuzi.bamboo.plan.OneDay.editing(ctx)) return
        val o = offer(ctx, now)
        if (o == null) { if (p.getString("goask", "") != "") { p.edit().remove("goask").remove("gokey").apply(); Notes.hideGoOn(ctx) }; return }
        val k = key(o, BambooDb.get(ctx).dao().runsForPlan(o.ref).lastOrNull())
        if (p.getString("goask", "") == k) return
        if (p.getString("gokey", "") != k) p.edit().putString("gokey", k).putLong("gosince", now).apply()
        val on = p.getLong("goon", 0L)
        val due = if (Notes.inWidget(ctx)) maxOf(p.getLong("gosince", now), on) + WAIT_MS else if (now - on < WAIT_MS) on + WAIT_MS else now
        if (now >= due) { ask(ctx); return }
        runCatching { am.setAndAllowWhileIdle(android.app.AlarmManager.RTC_WAKEUP, due + 500L, GoOnTap.tap(ctx, GoOnTap.LOOK, LOOK_CODE)) }
    }

    private const val WAIT_MS = 10 * 60_000L
    private const val LOOK_CODE = 6313
}

/** The buttons of that notification, and the smart button of the widget. */
class GoOnTap : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val done = goAsync()
        CheckIns.scope.launch {
            try {
                when (intent.action) {
                    GO -> if (GoOn.go(app) == null) { Notes.hideEnd(app); com.riziuzi.bamboo.rest.NextWidget.refresh(app) }
                    RESUME -> FocusService.resume(app)
                    LOOK -> GoOn.watch(app)
                    NOT_TODAY -> {
                        GoOn.offer(app)?.let { o -> DayPlan.skipOn(app, o.item, LocalDate.parse(o.ref.substringAfter("@"))) }
                        Notes.hideEnd(app)
                        DayPlan.reschedule(app)
                    }
                }
            } finally { done.finish() }
        }
    }

    companion object {
        const val GO = "com.riziuzi.bamboo.GO_ON"
        const val NOT_TODAY = "com.riziuzi.bamboo.NOT_TODAY"
        const val RESUME = "com.riziuzi.bamboo.GO_RESUME"
        const val LOOK = "com.riziuzi.bamboo.GO_LOOK"

        fun tap(ctx: Context, action: String, code: Int): android.app.PendingIntent =
            android.app.PendingIntent.getBroadcast(ctx, code, Intent(ctx, GoOnTap::class.java).setAction(action), android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE)
    }
}
