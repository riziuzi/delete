package com.riziuzi.bamboo.focus

import android.content.Context
import com.riziuzi.bamboo.core.BlockStatus
import com.riziuzi.bamboo.core.BlockType
import com.riziuzi.bamboo.core.EndReason
import com.riziuzi.bamboo.core.Worked
import com.riziuzi.bamboo.data.BambooDb
import com.riziuzi.bamboo.data.BlockRow
import com.riziuzi.bamboo.data.PlanItem
import com.riziuzi.bamboo.plan.DayPlan
import com.riziuzi.bamboo.plan.Sessions
import com.riziuzi.bamboo.web.WebState
import java.time.LocalDate

/**
 * What the check-in shows about the work (28 Dec 2026): how much of today's plan is done, in total and for each subject,
 * and how much of the running session. The half hour that has just ended is [pending]: it is in the numbers,
 * and the picture fills it only when the answer is saved.
 */
data class DayProgress(val rows: List<Row>, val session: Part?, val pending: Int = 0) {
    /** One subject of today: the minutes that are done, of those that are planned. [now]: the check-in is about it. */
    data class Row(val name: String, val done: Int, val planned: Int, val now: Boolean = false)

    /** The running session. [pieces]: the lengths of its half hours, or of its blocks. [planned] 0: a stopwatch, no end is planned. */
    data class Part(val name: String, val done: Int, val planned: Int, val pieces: List<Int> = emptyList())

    val done: Int get() = rows.sumOf { it.done }
    val planned: Int get() = rows.sumOf { it.planned }

    companion object {
        /** Rounded; 100 only when everything is done. */
        fun percent(done: Int, planned: Int): Int = when {
            planned <= 0 -> 0
            done >= planned -> 100
            else -> Math.round(done * 100f / planned).coerceIn(0, 99)
        }

        /** Shown by the test button while nothing is planned yet. */
        val EXAMPLE = DayProgress(
            listOf(Row("Polity", 60, 90, true), Row("History", 60, 60), Row("Economy", 0, 90), Row("Essay", 0, 60)),
            Part("Polity", 60, 90, listOf(30, 30, 30)), 30,
        )

        /**
         * [items]: today's focus blocks of the plan. [blocks]: everything that ran today. [running]: the block the check-in is
         * about, and [index] its half hour that has just ended. [test]: it is only a test and stays out of today.
         */
        fun of(items: List<PlanItem>, blocks: List<BlockRow>, running: BlockRow?, index: Int, test: Boolean, freeName: String, slot: (String) -> String? = { null }): DayProgress {
            val pending = running?.let { Worked.pieceMinutes(it, index) } ?: 0
            fun kept(b: BlockRow) = if (b.clientEventId == running?.clientEventId) Worked.keptMinutes(b) + pending else Worked.minutes(b)
            fun nameOf(b: BlockRow) = b.title?.takeIf { it.isNotBlank() } ?: b.subject?.takeIf { it.isNotBlank() } ?: freeName
            val ran = blocks.filter { it.blockType == BlockType.FOCUS.name && it.status != BlockStatus.MISSED.name && it.endReason != EndReason.BLOCK_RUNNING.name }.sortedBy { it.startedAtUtc }
            val by = ran.groupBy { WebState.itemOf(it, slot)?.takeIf { id -> items.any { i -> i.id == id } } }
            val here = running?.let { WebState.itemOf(it, slot) }

            val lines = items.sortedBy { it.startMinute }.map { i -> Row(DayPlan.title(i), by[i.id].orEmpty().sumOf(::kept).coerceAtMost(i.minutes), i.minutes, !test && i.id == here) } +
                // Not in the plan: what was done counts, and the one that runs now counts with its whole length.
                by[null].orEmpty().map { b ->
                    val now = b.clientEventId == running?.clientEventId
                    val done = kept(b)
                    Row(nameOf(b), done, if (now && b.plannedMinutes > 0) maxOf(done, b.plannedMinutes) else done, now)
                }.filter { it.planned > 0 }
            val rows = lines.groupBy { it.name.trim().lowercase() }.values.map { l -> Row(l.first().name.trim(), l.sumOf { it.done }, l.sumOf { it.planned }, l.any { it.now }) }

            val part = running?.let { b ->
                val own = items.firstOrNull { it.id == here }
                val group = own?.let { Sessions.with(items, it.id) }.orEmpty()
                if (group.size > 1) Part(Sessions.name(group), group.sumOf { i -> by[i.id].orEmpty().sumOf(::kept).coerceAtMost(i.minutes) }, group.sumOf { it.minutes }, group.map { it.minutes })
                else if (b.plannedMinutes <= 0) Part(own?.let(DayPlan::title) ?: nameOf(b), kept(b), 0)
                else (0 until b.targetSessions).map { Worked.pieceMinutes(b, it) }.let { p -> Part(own?.let(DayPlan::title) ?: nameOf(b), kept(b).coerceAtMost(p.sum()), p.sum(), p) }
            }
            return DayProgress(rows, part, pending)
        }

        suspend fun read(ctx: Context, blockId: String?, index: Int, freeName: String): DayProgress {
            val dao = BambooDb.get(ctx).dao()
            val running = blockId?.let { dao.block(it) }
            val day = running?.habitDay?.let(LocalDate::parse) ?: LocalDate.now()
            val ui = ctx.getSharedPreferences("ui", Context.MODE_PRIVATE)
            val slot = { id: String -> ui.getString("slot:$id", null) }
            val test = FocusEngine.isTest(ctx, blockId)
            val blocks = dao.blocksBetween(day.toString(), day.toString()).filter { !FocusEngine.isTest(ctx, it.clientEventId) }
            val ran = blocks.mapNotNull { WebState.itemOf(it, slot) }.toSet()
            val plan = dao.plan()
            // Skipped for today is no longer planned for today, unless it ran anyway. Taken off the plan, but done, still counts.
            val skipped = DayPlan.skippedToday(ctx, plan)
            val today = DayPlan.real(ctx, plan).filter { it.blockType == BlockType.FOCUS.name && ((it.runsOn(day) && it.id !in skipped) || it.id in ran) }
            val gone = DayPlan.goneToday(ctx).filter { g -> g.blockType == BlockType.FOCUS.name && g.id in ran && today.none { it.id == g.id } }
            return of(today + gone, blocks, running, index, test, freeName, slot)
        }
    }
}
