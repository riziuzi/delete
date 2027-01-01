package com.riziuzi.bamboo.focus

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.riziuzi.bamboo.core.BlockStatus
import com.riziuzi.bamboo.core.BlockType
import com.riziuzi.bamboo.data.BambooDb
import com.riziuzi.bamboo.data.BlockRow
import com.riziuzi.bamboo.notify.Notes
import com.riziuzi.bamboo.plan.DayPlan
import com.riziuzi.bamboo.rest.NextWidget
import com.riziuzi.bamboo.rest.Rest
import com.riziuzi.bamboo.text.Subjects
import com.riziuzi.bamboo.ui.AppLook
import com.riziuzi.bamboo.ui.plants.PlantShop
import com.riziuzi.bamboo.voice.VoiceLog
import com.riziuzi.bamboo.web.Choices
import com.riziuzi.bamboo.web.WebState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Back to work without motivation. When a block of today broke off, or nothing at all was done until the afternoon, a
 * friend offers ten minutes of the subject that is finished most often. An hour later comes another subject, and only
 * then a word about what the student has done already. After that the day is left alone. It stands in the widget; without
 * the widget it comes as a notification.
 */
object Back {
    enum class Step { EASY, OTHER, WORDS }

    const val MINUTES = 10
    private const val CODE = 4110
    private const val AFTERNOON = 16 * 60
    private const val APART = 60
    private const val AFTER_BREAK = 20

    /** What the choice is made from; minutes after midnight. */
    data class Facts(
        val minute: Int,
        val busy: Boolean = false,
        /** When the last block of today ended before its end. */
        val broke: Int? = null,
        /** When the last half hour of today was finished. */
        val done: Int? = null,
        /** When the next planned focus block of today begins. */
        val next: Int? = null,
        /** The steps shown today, by the minute they came. */
        val shown: List<Int> = emptyList(),
        val wake: Int = 390,
        val bed: Int = 1380,
        /** Somebody has studied with Bamboo before, or missed a block of their own plan today: without either there is nothing to come back to. */
        val known: Boolean = true,
    )

    /** Whether somebody needs to be brought back at all. */
    fun needed(f: Facts): Boolean {
        if (f.busy || !f.known || f.minute < f.wake + 60 || f.minute > f.bed - 45) return false
        if (f.next != null && f.next - f.minute in 0..30) return false
        val open = f.broke != null && (f.done == null || f.done < f.broke)
        return open && f.minute >= f.broke!! + AFTER_BREAK || (f.done == null && f.minute >= AFTERNOON)
    }

    /** The step that is due now: the one that stands for up to an hour, or the next one. Null: nothing (more) today. */
    fun step(f: Facts): Step? {
        if (!needed(f)) return null
        val i = if (f.shown.isEmpty()) 0 else if (f.minute - f.shown.last() < APART) f.shown.size - 1 else f.shown.size
        return Step.entries.getOrNull(i)
    }

    /** The subjects, the one that is finished most often first. A subject counts from its second block on. */
    fun easiest(blocks: List<Triple<String, Int, Int>>): List<String> = blocks.groupBy { it.first }.filter { it.value.size > 1 }
        .map { (n, l) -> Triple(n, l.sumOf { it.second }.toFloat() / l.sumOf { it.third }.coerceAtLeast(1), l.size) }
        .sortedWith(compareByDescending<Triple<String, Float, Int>> { it.second }.thenByDescending { it.third }).map { it.first }

    /** What a friend says, for the widget, the notification and the page. [min]: all minutes studied so far. */
    data class Offer(val step: Step, val subject: String, val min: Int, val last: String?, val first: String = subject, val second: String = subject)

    private fun dayBack(d: LocalDate, today: LocalDate) = when (java.time.temporal.ChronoUnit.DAYS.between(d, today)) {
        0L -> "today"
        1L -> "yesterday"
        in 2L..6L -> "on " + d.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.ENGLISH)
        else -> "on " + d.format(java.time.format.DateTimeFormatter.ofPattern("d MMMM", java.util.Locale.ENGLISH))
    }

    /** Title and line of the notification. */
    fun words(o: Offer, broke: Int? = null): Pair<String, String> = HelpRule.of(o, broke).let { it.title to "${it.why} ${it.get}" }

    // ------------------------------------------------------------------ the phone

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences("back", Context.MODE_PRIVATE)

    private fun shown(ctx: Context): List<Int> = prefs(ctx).let { p -> if (p.getString("day", null) == LocalDate.now().toString()) p.getString("shown", "")!!.split(',').mapNotNull { it.toIntOrNull() } else emptyList() }

    private fun isFocus(b: BlockRow) = b.blockType == BlockType.FOCUS.name

    suspend fun facts(ctx: Context, now: Long = System.currentTimeMillis()): Facts {
        val dao = BambooDb.get(ctx).dao()
        val zone = ZoneId.systemDefault()
        val start = LocalDate.now(zone).atStartOfDay(zone).toInstant().toEpochMilli()
        fun minute(t: Long) = ((t - start) / 60_000L).toInt()
        val blocks = dao.blocksSince(LocalDate.now(zone).minusDays(30).toString()).first().filter(::isFocus).filter { !FocusEngine.isTest(ctx, it.clientEventId) }
        val plan = DayPlan.on(DayPlan.real(ctx, dao.plan()), LocalDate.now(zone))
        val night = plan.firstOrNull { WebState.kind(it) == "sleep" }
        val skipped = DayPlan.skippedToday(ctx, plan)
        val free = plan.filter { it.blockType == BlockType.FOCUS.name }.let { l -> l.isNotEmpty() && l.all { it.id in skipped } }
        val next = DayPlan.upcoming(ctx, plan.filter { it.blockType == BlockType.FOCUS.name && it.id !in skipped }, now)?.startUtc?.let(::minute)?.takeIf { it < 1440 }
        return Facts(
            // While the time of a block still runs, this block is offered, and not ten minutes of something ([GoOn]).
            minute(now), busy = free || GoOn.offer(ctx, now) != null || dao.runningBlock() != null || Rest.resting(ctx, now) || Loop.next(ctx) != null,
            broke = blocks.filter { it.startedAtUtc >= start && it.endedAtUtc != null && it.status != BlockStatus.COMPLETED.name && it.status != BlockStatus.MISSED.name && !com.riziuzi.bamboo.core.Worked.whole(it) }.maxOfOrNull { minute(it.endedAtUtc!!) },
            done = dao.sessionsSince(LocalDate.now(zone).minusDays(1).toString()).first().filter { it.completedAtUtc >= start }.maxOfOrNull { minute(it.completedAtUtc) },
            next = next, shown = shown(ctx), wake = night?.let(DayPlan::endMinute) ?: 390, bed = night?.startMinute?.takeIf { it > 720 } ?: 1380,
            known = blocks.any { it.completedSessions > 0 || it.endReason == com.riziuzi.bamboo.core.EndReason.STOPPED_BY_STUDENT.name } ||
                // The plan of a new phone is not the student's own, and a block that was added after its time was not missed.
                plan.any { it.blockType == BlockType.FOCUS.name && !DayPlan.untouched(it) && it.startMinute + it.minutes <= minute(now) && minute(it.createdAtUtc) < it.startMinute },
        )
    }

    /** The offer that stands now. [force]: a test, also when nothing is wrong. */
    suspend fun offer(ctx: Context, force: Step? = null): Offer? {
        val step = force ?: step(facts(ctx)) ?: return null
        val dao = BambooDb.get(ctx).dao()
        val zone = ZoneId.systemDefault()
        val blocks = dao.blocksSince(LocalDate.now(zone).minusDays(30).toString()).first().filter(::isFocus)
        val sessions = dao.sessionsSince("2000-01-01").first()
        val tag = sessions.groupBy { it.blockId }.mapValues { (_, l) -> l.firstNotNullOfOrNull { it.subjectTag } }
        val names = easiest(blocks.mapNotNull { b -> (tag[b.clientEventId] ?: b.title?.takeIf { it.isNotBlank() && it != "Focus" })?.let { Triple(it, com.riziuzi.bamboo.core.Worked.keptMinutes(b), com.riziuzi.bamboo.core.Worked.plannedMinutes(b)) } })
        val known = Subjects.list(ctx)
        val first = names.firstOrNull() ?: Subjects.chosen(ctx) ?: known.firstOrNull() ?: "Focus"
        val second = names.getOrNull(1) ?: known.firstOrNull { it != first } ?: first
        val last = sessions.maxByOrNull { it.completedAtUtc }?.let { s ->
            val d = Instant.ofEpochMilli(s.completedAtUtc).atZone(zone)
            listOfNotNull(dayBack(d.toLocalDate(), LocalDate.now(zone)), "at ${DayPlan.label(d.hour * 60 + d.minute)}").joinToString(" ")
        }
        return Offer(step, if (step == Step.OTHER) second else first, dao.blocksSince("2000-01-01").first().sumOf { if (FocusEngine.isTest(ctx, it.clientEventId)) 0 else com.riziuzi.bamboo.core.Worked.minutes(it) }, last, first, second)
    }

    /** A block broke off: in twenty minutes somebody looks whether it went on. */
    fun broke(ctx: Context, now: Long = System.currentTimeMillis()) = alarm(ctx, now + (AFTER_BREAK * 60_000L) + 5_000L)

    /** Once a day, in the afternoon, also without a broken block. */
    fun daily(ctx: Context) {
        val zone = ZoneId.systemDefault()
        val now = System.currentTimeMillis()
        val at = LocalDate.now(zone).atStartOfDay(zone).plusMinutes(AFTERNOON.toLong() + 1).let { if (it.toInstant().toEpochMilli() > now) it else it.plusDays(1) }.toInstant().toEpochMilli()
        alarm(ctx, at, CODE + 1)
    }

    private fun alarm(ctx: Context, at: Long, code: Int = CODE) {
        val p = PendingIntent.getBroadcast(ctx, code, Intent(ctx, BackReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        runCatching { ctx.getSystemService(AlarmManager::class.java).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, p) }
    }

    /** Looks whether a step is due, and shows it where the student sees it. */
    suspend fun look(ctx: Context) {
        val f = facts(ctx)
        val step = step(f) ?: run { hide(ctx); NextWidget.refresh(ctx); return }
        if (f.shown.size <= step.ordinal) {
            prefs(ctx).edit().putString("day", LocalDate.now().toString()).putString("shown", (f.shown + f.minute).joinToString(",")).apply()
            VoiceLog.add("back:$step")
            val o = offer(ctx, step)
            if (o != null && NextWidget.ids(ctx).isEmpty() && Choices.on(ctx, "nback")) Notes.back(ctx, o, f.broke)
        }
        NextWidget.refresh(ctx)
        alarm(ctx, System.currentTimeMillis() + (APART + 1) * 60_000L)
    }

    fun hide(ctx: Context) = Notes.hideBack(ctx)

    /** Starts the ten minutes. The check-in at their end asks only whether to go on or to end. Another length ends like every block. */
    suspend fun start(ctx: Context, subject: String?, minutes: Int = MINUTES): String? {
        val dao = BambooDb.get(ctx).dao()
        if (dao.runningBlock() != null) return null
        hide(ctx)
        val name = subject?.takeIf { it.isNotBlank() }
        if (name != null && name in Subjects.list(ctx)) Subjects.choose(ctx, name)
        val plant = PlantShop.now(ctx).chosen
        val run = FocusEngine.start(ctx, minutes, plant = plant, title = name, subject = name)
        if (minutes == MINUTES) prefs(ctx).edit().putString("ten", run).apply()
        PlantShop.markUsed(ctx, plant)
        FocusService.start(ctx)
        NextWidget.refresh(ctx)
        return run
    }

    /** Test: ten seconds instead of ten minutes, and nothing is counted. */
    suspend fun test(ctx: Context): Boolean {
        val run = FocusEngine.startTest(ctx, PlantShop.now(ctx).chosen, 10_000L) ?: return false
        prefs(ctx).edit().putString("ten", run).apply()
        FocusService.start(ctx)
        return true
    }

    fun isTen(ctx: Context, blockId: String?) = blockId != null && prefs(ctx).getString("ten", null) == blockId

    /** The answer at the end of the ten minutes. Going on starts half an hour of the same, with the usual check-in at its end. */
    suspend fun answer(ctx: Context, blockId: String, index: Int, on: Boolean) {
        val dao = BambooDb.get(ctx).dao()
        val b = dao.block(blockId) ?: return
        if (b.status != BlockStatus.IN_PROGRESS.name) return
        val test = FocusEngine.isTest(ctx, blockId)
        val subject = b.title?.takeIf { it in Subjects.list(ctx) } ?: Subjects.chosen(ctx)
        FocusEngine.onCheckIn(ctx, blockId, index, Heard.Words(if (on) "Ten minutes, and on" else "Ten minutes", 0, subject, confirmed = true))
        if (on && !test) { FocusEngine.start(ctx, 30, plant = b.plant, title = b.title, subject = b.subject); FocusService.start(ctx) }
        CheckIns.cancel(ctx)
    }
}

class BackReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val done = goAsync()
        CheckIns.scope.launch { try { Back.look(app) } catch (e: Exception) { VoiceLog.add("back:${e.javaClass.simpleName}") } finally { Back.daily(app); done.finish() } }
    }
}
