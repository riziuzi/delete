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
    private suspend fun at(ctx: Context, now: Long, zone: ZoneId): Offer? {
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
                if (p.getBoolean("skip:$ref", false) || dao.runsForPlan(ref).any { it.endReason == EndReason.ALL_SESSIONS_DONE.name }) continue
                return Offer(item, ref, start, end, Math.round((end - now) / 60_000.0).toInt())
            }
        }
        return null
    }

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
        FocusService.start(ctx)
        DayPlan.reschedule(ctx)
        return run
    }

    // ------------------------------------------------------------ after "Stop"

    private fun hold(ref: String) = "hold:$ref"

    /** The block waits for the student, because the block before it in its session was stopped by hand. */
    fun holds(ctx: Context, ref: String): Boolean = prefs(ctx).getBoolean(hold(ref), false)

    /** The session of [ref] goes on: its blocks begin by themselves again. */
    suspend fun release(ctx: Context, ref: String) {
        val day = ref.substringAfter("@")
        val e = prefs(ctx).edit()
        session(ctx, ref.substringBefore("@"), day).forEach { (_, r) -> e.remove(hold(r)) }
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
        session(ctx, ref.substringBefore("@"), ref.substringAfter("@")).dropWhile { it.second != ref }.drop(1).forEach { (_, r) -> e.putBoolean(hold(r), true) }
        e.apply()
    }

    /** One notification, without a sound: the block whose time it is now. False: there is nothing to continue. */
    suspend fun ask(ctx: Context): Boolean {
        val o = offer(ctx) ?: return false
        Notes.goOn(ctx, DayPlan.title(o.item), o.endUtc)
        return true
    }
}

/** The buttons of that notification. */
class GoOnTap : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val done = goAsync()
        CheckIns.scope.launch {
            try {
                when (intent.action) {
                    GO -> if (GoOn.go(app) == null) Notes.hideEnd(app)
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
    }
}
