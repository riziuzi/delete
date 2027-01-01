package com.riziuzi.bamboo.plan

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.riziuzi.bamboo.data.BambooDb
import com.riziuzi.bamboo.data.PlanItem

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * A change of the plan that counts only for today. After "Done" the student says "Only today" or "Every day". For
 * "Only today" the plan as it was is kept here; at four in the morning it takes its place again. Until then every
 * question about tomorrow ([DayPlan.upcoming]) is answered from the kept plan.
 */
object OneDay {
    /** The day ends at this hour, so that an evening that runs past midnight still belongs to today. */
    const val TURN_HOUR = 4L
    private const val TURN_CODE = 4303

    /** [plan]: how the other days look. [here]: the ids of the blocks in today's changed plan. */
    data class Kept(val day: LocalDate, val plan: List<PlanItem>, val here: Set<String>)

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("oneday", Context.MODE_PRIVATE)

    fun dayOf(ms: Long, zone: ZoneId = ZoneId.systemDefault()): LocalDate = Instant.ofEpochMilli(ms).atZone(zone).minusHours(TURN_HOUR).toLocalDate()

    /** When [day] is over and the kept plan comes back. */
    fun turnAt(day: LocalDate, zone: ZoneId = ZoneId.systemDefault()): Long = day.plusDays(1).atTime(TURN_HOUR.toInt(), 0).atZone(zone).toInstant().toEpochMilli()

    /**
     * Something is changed for every day while another change counts only for today: [kept] gets what is different
     * between [before] and [after], and nothing else. If the new block lies where a kept one was, that one goes where
     * it stands today.
     */
    fun merge(kept: List<PlanItem>, before: List<PlanItem>, after: List<PlanItem>): List<PlanItem> {
        val was = before.associateBy { it.id }
        val now = after.associateBy { it.id }
        val changed = after.filter { was[it.id] != it }.associateBy { it.id }
        val gone = was.keys - now.keys
        val old = kept.filter { it.id !in gone && it.id !in changed }
        return changed.values + old.mapNotNull { o -> if (DayPlan.overlap(changed.values.toList(), o) == null) o else now[o.id] }
    }

    /** What the next start of each block is: today's blocks until [end], from then on those of the kept plan. */
    fun starts(today: List<PlanItem>, later: List<PlanItem>, now: Long, end: Long, start: (PlanItem, Long) -> Long): List<DayPlan.Next> =
        today.map { DayPlan.Next(it, start(it, now)) }.filter { it.startUtc < end } + later.map { DayPlan.Next(it, start(it, maxOf(now, end - 1))) }

    /** One block in each line; the subject comes last, because it may hold any sign. Lines of build 88 begin with "v2"; "v3" has the distance of its check-ins too. */
    fun write(l: List<PlanItem>): String = l.joinToString("\n") {
        listOf("v3", it.id, it.blockType, it.startMinute, it.minutes, it.nap, it.createdAtUtc, it.plant, it.days, it.brk, it.gap, it.sname.orEmpty().replace('\n', ' ').replace('|', '/'), it.subject.orEmpty().replace('\n', ' ')).joinToString("|")
    }

    fun read(s: String): List<PlanItem> = s.split("\n").mapNotNull { line ->
        if (line.startsWith("v3|")) {
            val f = line.split("|", limit = 13)
            if (f.size < 13) return@mapNotNull null
            return@mapNotNull runCatching {
                PlanItem(f[1], f[2], f[3].toInt(), f[4].toInt(), f[5].toBoolean(), f[6].toLong(), f[12].ifEmpty { null }, f[7].toInt(), f[8].toInt(), f[9].toInt(), f[11].ifEmpty { null }, f[10].toInt())
            }.getOrNull()
        }
        if (line.startsWith("v2|")) {
            val f = line.split("|", limit = 12)
            if (f.size < 12) return@mapNotNull null
            return@mapNotNull runCatching {
                PlanItem(f[1], f[2], f[3].toInt(), f[4].toInt(), f[5].toBoolean(), f[6].toLong(), f[11].ifEmpty { null }, f[7].toInt(), f[8].toInt(), f[9].toInt(), f[10].ifEmpty { null })
            }.getOrNull()
        }
        val f = line.split("|", limit = 8)
        if (f.size < 8) return@mapNotNull null
        runCatching { PlanItem(f[0], f[1], f[2].toInt(), f[3].toInt(), f[4].toBoolean(), f[5].toLong(), f[7].ifEmpty { null }, f[6].toInt()) }.getOrNull()
    }

    /** The kept plan, if a change counts only for today. */
    fun kept(ctx: Context, now: Long = System.currentTimeMillis()): Kept? {
        val p = prefs(ctx)
        val day = p.getString("day", null)?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return null
        return Kept(day, read(p.getString("plan", "")!!), p.getStringSet("here", emptySet()).orEmpty()).takeIf { day == dayOf(now) }
    }

    /** The kept blocks that a caller who looks only at [items] would want to see from tomorrow on. */
    fun later(k: Kept, items: List<PlanItem>): List<PlanItem> {
        val ids = items.map { it.id }.toSet()
        val kinds = items.map { it.blockType to it.nap }.toSet()
        return k.plan.filter { it.id in ids || (it.id !in k.here && (it.blockType to it.nap) in kinds) }
    }

    private fun save(ctx: Context, day: LocalDate, plan: List<PlanItem>, now: List<PlanItem>) {
        if (plan.toSet() == now.toSet()) { prefs(ctx).edit().remove("day").remove("plan").remove("here").apply(); return }
        prefs(ctx).edit().putString("day", day.toString()).putString("plan", write(plan)).putStringSet("here", now.map { it.id }.toSet()).apply()
    }

    /** The pencil is in the hand now. After the phone has closed Bamboo it is not, also if Done was never touched. */
    @Volatile private var inHand = false

    fun editing(ctx: Context): Boolean = inHand && prefs(ctx).contains("before")

    /** The pencil was touched. A change that was never finished (Bamboo was closed) counts for every day. */
    suspend fun begin(ctx: Context) {
        if (prefs(ctx).contains("before")) finish(ctx, only = false)
        inHand = true
        prefs(ctx).edit().putString("before", write(BambooDb.get(ctx).dao().plan())).apply()
    }

    suspend fun finish(ctx: Context, only: Boolean) {
        inHand = false
        val before = prefs(ctx).getString("before", null)?.let(::read) ?: return
        prefs(ctx).edit().remove("before").apply()
        val after = BambooDb.get(ctx).dao().plan()
        val today = dayOf(System.currentTimeMillis())
        val k = kept(ctx)
        // The days of the week are always a change for every week, also when the times are only for today.
        if (only) save(ctx, today, (k?.plan ?: before).map { b -> after.firstOrNull { it.id == b.id }?.let { b.copy(days = it.days) } ?: b }, after) else if (k != null) save(ctx, today, merge(k.plan, before, after), after)
        DayPlan.reschedule(ctx)
    }

    /** A change from somewhere else (Settings, a friend's button) counts for every day, also while today is different. */
    suspend fun <T> always(ctx: Context, change: suspend () -> T): T {
        if (editing(ctx) || kept(ctx) == null) return change()
        val dao = BambooDb.get(ctx).dao()
        val before = dao.plan()
        val r = change()
        val after = dao.plan()
        kept(ctx)?.let { if (before != after) save(ctx, it.day, merge(it.plan, before, after), after) }
        return r
    }

    /** The day is over: the plan of the other days is back. */
    suspend fun turn(ctx: Context, now: Long = System.currentTimeMillis()) {
        val p = prefs(ctx)
        val day = p.getString("day", null)?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return
        if (!dayOf(now).isAfter(day)) return
        val plan = read(p.getString("plan", "")!!)
        val here = p.getStringSet("here", emptySet()).orEmpty()
        p.edit().remove("day").remove("plan").remove("here").apply()
        if (plan.isEmpty()) return
        val dao = BambooDb.get(ctx).dao()
        val ids = plan.map { it.id }.toSet()
        dao.plan().filter { it.id !in ids }.forEach { dao.dropPlanItem(it.id) }
        plan.forEach { dao.putPlanItem(it) }
        // A night taken out "only today" belongs to the evening that is over: it must not begin now, with what is left of it.
        plan.filter { it.id !in here && it.blockType == com.riziuzi.bamboo.core.BlockType.SLEEP_WAKE.name && !it.nap }
            .forEach { DayPlan.skipOn(ctx, it, if (it.startMinute >= TURN_HOUR * 60) day else day.plusDays(1)) }
    }

    /** Wakes the phone's plan at four in the morning, if today is different from the other days. */
    fun alarm(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        val pi = PendingIntent.getBroadcast(ctx, TURN_CODE, Intent(ctx, PlanReceiver::class.java).setAction(PlanReceiver.ACTION_TURN), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        am.cancel(pi)
        kept(ctx)?.let { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, turnAt(it.day) + 30_000L, pi) }
    }
}
