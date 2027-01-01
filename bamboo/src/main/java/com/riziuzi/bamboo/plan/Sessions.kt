package com.riziuzi.bamboo.plan

import com.riziuzi.bamboo.core.BlockType
import com.riziuzi.bamboo.data.PlanItem

/**
 * Focus blocks that follow each other without a gap form a session. It is called like its first block, or gets a name of
 * its own. Between the blocks there can be a short break, the same everywhere in the session ([PlanItem.brk]). A session can
 * go on after midnight. Each block stands for itself when a check-in stays without an answer; only a block that is stopped by
 * hand lets the rest of its session wait ([com.riziuzi.bamboo.focus.GoOn]).
 */
object Sessions {
    /** A block that stands alone, also right after another one ("Ungroup"). */
    const val ALONE = -1

    /** The longest break between two blocks of a session. */
    const val MAX_BREAK = 180

    private fun focus(plan: List<PlanItem>) = plan.filter { it.blockType == BlockType.FOCUS.name }.sortedBy { it.startMinute }

    /** Whether [b] belongs to the session that [a] is in. */
    fun follows(a: PlanItem, b: PlanItem): Boolean {
        val at = a.startMinute + a.minutes + b.brk
        return b.brk >= 0 && a.id != b.id && b.startMinute == at % DAY && b.days == if (at >= DAY) dayAfter(a.days) else a.days
    }

    private const val DAY = 1440

    /** The same days of the week, each one day later: Monday to Friday becomes Tuesday to Saturday. */
    fun dayAfter(days: Int): Int = (days shl 1 or (days shr 6)) and 127

    /** The sessions of the plan, two blocks or more each. One that goes on after midnight begins with its evening block. */
    fun of(plan: List<PlanItem>): List<List<PlanItem>> {
        val l = focus(plan)
        val first = l.indices.firstOrNull { !follows(l[(it + l.size - 1) % l.size], l[it]) } ?: 0
        val out = mutableListOf<MutableList<PlanItem>>()
        (l.drop(first) + l.take(first)).forEach { b -> val last = out.lastOrNull()?.last(); if (last != null && follows(last, b)) out.last() += b else out += mutableListOf(b) }
        return out.filter { it.size > 1 }
    }

    /** Each block of [session] with the days it is away from the day of [id]: after midnight it is the next day. */
    fun days(session: List<PlanItem>, id: String): List<Pair<PlanItem, Int>> {
        var day = 0
        val l = session.mapIndexed { k, b -> if (k > 0 && b.startMinute < session[k - 1].startMinute) day++; b to day }
        val own = l.firstOrNull { it.first.id == id }?.second ?: 0
        return l.map { (b, d) -> b to d - own }
    }

    /** The session the block [id] is in, or only the block itself. */
    fun with(plan: List<PlanItem>, id: String): List<PlanItem> = of(plan).firstOrNull { l -> l.any { it.id == id } } ?: plan.filter { it.id == id }

    fun name(session: List<PlanItem>): String = session.first().let { it.sname?.takeIf { n -> n.isNotBlank() } ?: DayPlan.title(it) }

    /** After a change: a break that no longer fits, and an "alone" that has a gap anyway, are forgotten. */
    fun tidy(plan: List<PlanItem>): List<PlanItem> {
        val l = focus(plan)
        val fixed = l.mapIndexed { k, b ->
            val before = l[(k + l.size - 1) % l.size]
            val gap = if (l.size < 2) -1 else Math.floorMod(b.startMinute - (before.startMinute + before.minutes), DAY)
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
}
