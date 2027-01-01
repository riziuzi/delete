package com.riziuzi.bamboo.rest

import android.content.Context
import com.riziuzi.bamboo.core.BlockStatus
import com.riziuzi.bamboo.core.BlockType
import com.riziuzi.bamboo.core.Worked
import com.riziuzi.bamboo.data.BambooDb
import com.riziuzi.bamboo.focus.Attendance
import com.riziuzi.bamboo.focus.FocusEngine
import com.riziuzi.bamboo.focus.GoOn
import com.riziuzi.bamboo.focus.Help
import com.riziuzi.bamboo.focus.HelpRule
import com.riziuzi.bamboo.phone.Touches
import com.riziuzi.bamboo.plan.DayPlan
import com.riziuzi.bamboo.sleep.SleepEngine
import com.riziuzi.bamboo.ui.AppLook
import com.riziuzi.bamboo.web.Choices
import com.riziuzi.bamboo.web.WebState
import kotlinx.coroutines.flow.first
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** What the right button of the widget can say, the most important thing first. */
enum class NextKind { WAKE, NIGHT, ASK, RUN, GO, SOON, SLEEP, RED, BACK, LOOK, STORY, NEXT, DONE, FOCUS, PLAN }

/** One thing: its sign, one word, how far a running thing is (0..1), the page it opens ([DO_GO], [DO_RESUME]: done at once, no page), and the first letter of its block. */
data class NextUp(val kind: NextKind, val word: String, val share: Float = 0f, val route: String, val letter: String = "") {
    companion object {
        const val DO_GO = "do:go"
        const val DO_RESUME = "do:resume"
        const val WAKE = "wake"
    }
}

/** Picks the one thing that matters now. Pure, tested in NextRuleTest. */
object NextRule {
    /** Everything it is chosen from. [minute]: now, after midnight. */
    data class Facts(
        val minute: Int,
        /** A check-in waits for its answer. */
        val asking: Boolean = false,
        /** Minutes left of the running block and its share done; null when none runs (0 minutes: a stopwatch). */
        val running: Pair<Int, Float>? = null,
        /** When the next focus block of today begins, after midnight. */
        val next: Int? = null,
        /** Questions of the day that nobody has answered yet. */
        val open: Int = 0,
        /** Something goes badly today, and it was not looked at yet. */
        val badly: Boolean = false,
        /** A story of the day is ready and was not heard. */
        val story: Boolean = false,
        /** No study block is planned at all. */
        val empty: Boolean = false,
        /** Somebody is offered a way back to work: the word, and the page it opens. */
        val back: Pair<String, String>? = null,
        /** The plan's name of the next block, so that a tap can start exactly this one. */
        val nextId: String = "",
        /** When the night of the plan begins, after midnight; null when there is none, or when the student sleeps already. */
        val bed: Int? = null,
        /** The running block is paused. */
        val paused: Boolean = false,
        /** Study time runs and nobody studies: the minutes left, and their share of the whole block. */
        val go: Pair<Int, Float>? = null,
        /** The first letter of the block that runs or can be continued. */
        val letter: String = "",
        /** The first letter of the next block. */
        val nextLetter: String = "",
        /** When the alarm of the running night rings, after midnight. */
        val night: Int? = null,
        /** The alarm rings now. */
        val ringing: Boolean = false,
        /** Every block of today is completed, and there was one. */
        val done: Boolean = false,
        /** Somebody has studied or planned with Bamboo before. */
        val known: Boolean = true,
    )

    const val SOON = 10
    const val EVENING = 20 * 60
    /** So many minutes before bedtime the widget leads to the page for the night. */
    const val BED = 30

    fun time(m: Int): String {
        val h = (m / 60 % 24).let { if (it % 12 == 0) 12 else it % 12 }
        return "$h" + (if (m % 60 == 0) "" else ":${(m % 60).toString().padStart(2, '0')}") + if (m / 60 % 24 < 12) " am" else " pm"
    }

    fun of(f: Facts): NextUp = when {
        f.ringing -> NextUp(NextKind.WAKE, "Get up", route = NextUp.WAKE)
        f.night != null -> NextUp(NextKind.NIGHT, time(f.night), route = "home")
        f.asking -> NextUp(NextKind.ASK, "Answer", route = "home")
        f.running != null && f.paused -> NextUp(NextKind.RUN, "Resume", f.running.second, NextUp.DO_RESUME, f.letter)
        f.running != null -> NextUp(NextKind.RUN, if (f.running.first > 0) "${f.running.first} min" else "Running", f.running.second, "home", f.letter)
        f.go != null -> NextUp(NextKind.GO, "Continue", f.go.second, NextUp.DO_GO, f.letter)
        f.next != null && f.next - f.minute in 0..SOON -> NextUp(NextKind.SOON, "Start", 1f - (f.next - f.minute) / SOON.toFloat(), "begin:${f.nextId}", f.nextLetter)
        f.bed != null && f.minute in (f.bed - BED)..(f.bed + 180) -> NextUp(NextKind.SLEEP, "Sleep", route = "home/evening")
        f.minute >= EVENING && f.open > 0 -> NextUp(NextKind.RED, "Answer ${f.open}", route = "today")
        f.back != null -> NextUp(NextKind.BACK, f.back.first, route = f.back.second)
        f.badly -> NextUp(NextKind.LOOK, "Phone", route = "coach/kuro")
        f.story -> NextUp(NextKind.STORY, "Story", route = "stories")
        f.next != null && f.next > f.minute -> NextUp(NextKind.NEXT, time(f.next), route = "home/next", letter = f.nextLetter)
        f.done -> NextUp(NextKind.DONE, "Done", route = "today")
        // Nothing more today, or a day without a block. Only a new student, who has planned nothing yet, is led to the plan.
        !f.empty || f.known -> NextUp(NextKind.FOCUS, "Focus", route = "home")
        else -> NextUp(NextKind.PLAN, "Plan", route = "schedule")
    }

    /** At which minute the answer can change by itself, so that the widget is drawn again then. */
    fun changesAt(f: Facts): Int = listOfNotNull(f.next?.minus(SOON), f.next?.plus(1), f.bed?.minus(BED), f.go?.let { f.minute + minOf(5, (it.first - GoOn.LEAST_MINUTES + 1).coerceAtLeast(1)) }, EVENING, 21 * 60, 24 * 60).filter { it > f.minute }.min()

    /** All of it, read from the phone. */
    suspend fun facts(ctx: Context, now: Long = System.currentTimeMillis()): Facts {
        val dao = BambooDb.get(ctx).dao()
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val minute = AppLook.nowMinute().toInt()
        val start = today.atStartOfDay(zone).toInstant().toEpochMilli()
        val active = dao.active()
        val run = dao.runningBlockOf(BlockType.FOCUS.name)
        val all = dao.plan()
        val plan = DayPlan.real(ctx, all)
        val skipped = DayPlan.skippedToday(ctx, plan, zone)
        // A block that waits after "Stop" does not begin by itself, and is not announced.
        val soon = DayPlan.announced(ctx, plan.filter { it.blockType == BlockType.FOCUS.name && it.id !in skipped }, now, zone)
        val next = soon?.startUtc?.let { ((it - start) / 60_000L).toInt() }?.takeIf { it in minute until 1440 }
        val seven = dao.blocksSince(today.minusDays(7).toString()).first().filter { it.blockType == BlockType.FOCUS.name && !FocusEngine.isTest(ctx, it.clientEventId) }
        val blocks = seven.filter { it.endedAtUtc != null && it.status != BlockStatus.MISSED.name }
        val touches = Touches.all(ctx)
        fun picks(d: LocalDate) = blocks.filter { it.habitDay == d.toString() }.takeIf { it.isNotEmpty() }?.sumOf { Touches.between(touches, it.startedAtUtc, it.endedAtUtc!!).size }
        val usual = (1L..7L).mapNotNull { picks(today.minusDays(it)) }
        val mine = picks(today) ?: 0
        val seen = runCatching { JSONObject(Choices.text(ctx, "storyseenat", "{}")).optString("evening") }.getOrDefault("")
        val offer = GoOn.offer(ctx, now, zone)
        val sleep = SleepEngine.state(ctx)
        // The blocks of today and the minutes that count in each.
        val due = DayPlan.on(plan, today).filter { it.blockType == BlockType.FOCUS.name && it.id !in skipped }
        val kept = due.associate { i -> i.id to dao.runsForPlan(DayPlan.ref(i.id, today)).sumOf { Worked.keptMinutes(it) } }
        // Run to the end, with or without a cancelled check-in: nothing of it was lost.
        val whole = due.filter { i -> dao.runsForPlan(DayPlan.ref(i.id, today)).any { Worked.whole(it) && it.plannedMinutes >= i.minutes } }.map { it.id }.toSet()
        // Its time is over, some of it was lost, and nothing was studied since.
        val last = blocks.filter { it.completedSessions > 0 }.maxOfOrNull { it.endedAtUtc ?: 0L } ?: 0L
        val lost = due.any { i ->
            val begins = start + i.startMinute * 60_000L
            val end = begins + i.minutes * 60_000L
            end <= now && i.createdAtUtc < begins && !DayPlan.untouched(i) && (kept[i.id] ?: 0) < i.minutes && last <= end + Worked.NEXT_MS && i.id !in whole
        }
        val help = if (run != null || offer != null || Rest.resting(ctx, now)) null else runCatching { Help.look(ctx, WebState.input(ctx, now)) }.getOrNull()?.m
        return Facts(
            minute, asking = active?.awaitingVoiceReply == true,
            running = run?.let { b ->
                val ms = FocusEngine.focusedMs(b, active, FocusEngine.pauseState(ctx).value, now)
                if (b.plannedMinutes <= 0) 0 to 0f else ((b.plannedMinutes - ms / 60_000L).toInt().coerceAtLeast(1) to (ms / (b.plannedMinutes * 60_000f)).coerceIn(0f, 1f))
            },
            next = next, open = Attendance.open(ctx, now).count { it.fromMs >= start },
            // Once a day: more pick-ups than on any usual day.
            badly = usual.size >= 3 && mine >= 5 && mine > usual.average() * 1.5 && Choices.text(ctx, "badseen") != today.toString(),
            story = blocks.any { it.habitDay == today.toString() && it.completedSessions > 0 } && (next == null || minute >= 21 * 60) && seen != today.toString(),
            empty = plan.none { it.blockType == BlockType.FOCUS.name }, nextId = if (next == null) "" else soon?.item?.id.orEmpty(),
            nextLetter = soon?.item?.let(DayPlan::title).orEmpty().trim().take(1).uppercase(),
            bed = if (sleep != null || dao.runningBlockOf(BlockType.SLEEP_WAKE.name) != null) null else plan.firstOrNull { it.blockType == BlockType.SLEEP_WAKE.name && !it.nap && it.id !in skipped }?.startMinute,
            back = when {
                help?.act == HelpRule.Act.TEN -> HelpRule.TEN to "ten:${help.subject}"
                help != null -> help.short to "help"
                lost && run == null && !Help.put(ctx) -> HelpRule.TEN to "ten"
                else -> null
            },
            paused = run != null && FocusEngine.pauseState(ctx).value?.blockId == run.clientEventId,
            go = offer?.let { it.minutes to (it.minutes.toFloat() / it.item.minutes).coerceIn(0f, 1f) },
            letter = (run?.let { b -> b.subject ?: b.title ?: b.planRef?.substringBefore("@")?.let { id -> all.firstOrNull { it.id == id } }?.let(DayPlan::title) } ?: offer?.let { DayPlan.title(it.item) }).orEmpty().trim().take(1).uppercase(),
            night = sleep?.takeIf { !it.off }?.let { Instant.ofEpochMilli(it.wakeAtUtc).atZone(zone).let { t -> t.hour * 60 + t.minute } }, ringing = sleep?.ringing == true,
            done = due.isNotEmpty() && due.all { (kept[it.id] ?: 0) >= it.minutes || dao.runsForPlan(DayPlan.ref(it.id, today)).any { b -> b.status == BlockStatus.COMPLETED.name } },
            known = seven.isNotEmpty() || dao.latestBlock().first() != null || all.any { it.blockType == BlockType.FOCUS.name && !DayPlan.untouched(it) },
        )
    }
}
