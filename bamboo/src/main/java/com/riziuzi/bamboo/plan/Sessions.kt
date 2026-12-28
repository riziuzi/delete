package com.riziuzi.bamboo.plan

import android.content.Context
import com.riziuzi.bamboo.core.BlockType
import com.riziuzi.bamboo.core.Rules
import com.riziuzi.bamboo.data.BambooDb
import com.riziuzi.bamboo.data.BlockRow
import com.riziuzi.bamboo.data.PlanItem

/**
 * Focus blocks that follow each other without a gap form a session. It is called like its first block, or gets a name of
 * its own. Between the blocks there can be a short break, the same everywhere in the session ([PlanItem.brk]). When a
 * check-in stays without an answer, the rest of the session stops for the day.
 */
object Sessions {
    /** A block that stands alone, also right after another one ("Ungroup"). */
    const val ALONE = -1

    /** The longest break between two blocks of a session. */
    const val MAX_BREAK = 180

    private fun focus(plan: List<PlanItem>) = plan.filter { it.blockType == BlockType.FOCUS.name }.sortedBy { it.startMinute }

    /** Whether [b] belongs to the session that [a] is in. */
    fun follows(a: PlanItem, b: PlanItem): Boolean = b.brk >= 0 && a.days == b.days && b.startMinute == a.startMinute + a.minutes + b.brk

    /** The sessions of the plan, two blocks or more each. */
    fun of(plan: List<PlanItem>): List<List<PlanItem>> {
        val out = mutableListOf<MutableList<PlanItem>>()
        focus(plan).forEach { b -> val last = out.lastOrNull()?.last(); if (last != null && follows(last, b)) out.last() += b else out += mutableListOf(b) }
        return out.filter { it.size > 1 }
    }

    /** The session the block [id] is in, or only the block itself. */
    fun with(plan: List<PlanItem>, id: String): List<PlanItem> = of(plan).firstOrNull { l -> l.any { it.id == id } } ?: plan.filter { it.id == id }

    fun name(session: List<PlanItem>): String = session.first().let { it.sname?.takeIf { n -> n.isNotBlank() } ?: DayPlan.title(it) }

    /** After a change: a break that no longer fits, and an "alone" that has a gap anyway, are forgotten. */
    fun tidy(plan: List<PlanItem>): List<PlanItem> {
        val l = focus(plan)
        val fixed = l.mapIndexed { k, b ->
            val gap = if (k == 0) -1 else b.startMinute - (l[k - 1].startMinute + l[k - 1].minutes)
            when {
                b.brk > 0 && gap != b.brk -> b.copy(brk = 0)
                b.brk < 0 && gap != 0 -> b.copy(brk = 0)
                else -> b
            }
        }.associateBy { it.id }
        val all = plan.map { fixed[it.id] ?: it }
        val named = of(all).map { it.first().id }.toSet()
        return all.map { if (it.sname != null && it.id !in named) it.copy(sname = null) else it }
    }

    /** What is done of a session: kept check-ins, and all of them. */
    data class Part(val name: String, val kept: Int, val all: Int)

    /** The check-ins of [session] on one day. [runs]: what ran for each block that day. */
    fun part(session: List<PlanItem>, runs: (String) -> BlockRow?): Part =
        Part(name(session), session.sumOf { runs(it.id)?.completedSessions ?: 0 }, session.sumOf { runs(it.id)?.targetSessions ?: Rules.sessionsFor(it.minutes) })

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("sessions", Context.MODE_PRIVATE)

    /**
     * Nobody answered in [block]: the blocks after it in its session do not run today. What was kept before stays, and is
     * remembered for the page that says how it ended.
     */
    suspend fun silent(ctx: Context, block: BlockRow) {
        val dao = BambooDb.get(ctx).dao()
        val id = (block.planRef ?: block.queueId)?.substringBefore("@") ?: return
        val plan = dao.plan()
        val session = with(plan, id)
        if (session.size < 2) return
        val today = dao.blocksBetween(block.habitDay, block.habitDay)
        val p = part(session) { item -> if (item == id) block else today.filter { (it.planRef ?: it.queueId)?.substringBefore("@") == item }.maxByOrNull { it.completedSessions } }
        session.dropWhile { it.id != id }.drop(1).forEach { DayPlan.skipToday(ctx, it) }
        prefs(ctx).edit().putString("ended", listOf(block.clientEventId, p.kept, p.all, p.name).joinToString("|")).apply()
        DayPlan.reschedule(ctx)
    }

    /** How the session ended that [block] stopped, if it did. */
    fun ended(ctx: Context, block: String): Part? = prefs(ctx).getString("ended", null)?.split("|", limit = 4)?.takeIf { it.size == 4 && it[0] == block }
        ?.let { f -> Part(f[3], f[1].toIntOrNull() ?: return null, f[2].toIntOrNull() ?: return null) }
}
