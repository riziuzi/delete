package com.riziuzi.bamboo.core

import com.riziuzi.bamboo.data.BlockRow

/**
 * The minutes somebody really studied: the counted check-ins, each with its own length (a block of 10 minutes is 10, not
 * 30). Minutes after the last check-in do not count. (Until rule version 3 a block stopped by hand counted up to that minute.)
 */
object Worked {
    private const val MIN = 60_000L

    /** The next block begins a moment after the check-in of the one before it: up to this long it is still one sitting. */
    const val NEXT_MS = 3 * MIN

    /** How long the check-in piece [index] of [b] is, in minutes. */
    fun pieceMinutes(b: BlockRow, index: Int): Int = (pieceMs(b, index) / MIN).toInt().coerceAtLeast(1)

    /** The last piece of a stopwatch that was stopped is as long as it ran ([BlockRow.partMs]). */
    fun pieceMs(b: BlockRow, index: Int): Long =
        if (b.plannedMinutes <= 0 && b.gap > 0 && b.partMs >= 0 && index == b.targetSessions - 1) b.partMs else Rules.sessionLengthMs(b.plannedMinutes, index, b.sessionMs, b.gap)

    /** The time studied in [b] when the check-in piece [index] is over (pauses not counted). */
    fun untilMs(b: BlockRow, index: Int): Long = if (index < 0) 0L else Rules.focusedUntil(b.plannedMinutes, index, b.sessionMs, b.gap)

    /** The minutes that one check-in of [b] counts for. */
    fun minutes(b: BlockRow?, s: com.riziuzi.bamboo.data.SessionRow): Int = if (s.minutes > 0) s.minutes else b?.let { pieceMinutes(it, s.sessionIndex) } ?: 30

    /** The minutes of the counted check-ins of [b]. */
    fun keptMinutes(b: BlockRow): Int = if (b.kept >= 0) b.kept else (0 until b.completedSessions).sumOf { pieceMinutes(b, it) }

    /** The minutes [b] was planned for; a stopwatch: what it counted. */
    fun plannedMinutes(b: BlockRow): Int = if (b.plannedMinutes <= 0) keptMinutes(b) else (Rules.plannedMs(b.plannedMinutes, b.sessionMs) / MIN).toInt().coerceAtLeast(1)

    /** It ran to its end. Some of its check-ins may have been cancelled, but nobody stopped it. */
    fun whole(b: BlockRow): Boolean = b.endReason == EndReason.ALL_SESSIONS_DONE.name

    /** Until rule version 3: the minutes after the last check-in, when the student stopped the block; 0 for every other ending. */
    fun partMinutes(b: BlockRow): Int {
        if (b.ruleVersion >= 4) return 0
        val end = b.endedAtUtc ?: return 0
        if (b.blockType != BlockType.FOCUS.name || b.endReason != EndReason.STOPPED_BY_STUDENT.name) return 0
        // Older blocks did not keep it: what is left between the kept check-ins and the end, never more than one piece.
        val ms = if (b.partMs >= 0) b.partMs else (end - b.startedAtUtc - (0 until b.completedSessions).sumOf { pieceMs(b, it) }).coerceIn(0L, pieceMs(b, b.completedSessions))
        return (ms / MIN).toInt()
    }

    fun minutes(b: BlockRow): Int = keptMinutes(b) + partMinutes(b)

    /** [minutes] in half hours, the measure of the island and of the advice: at least one for any counted minute. */
    fun halves(minutes: Int): Int = if (minutes <= 0) 0 else Math.round(minutes / 30.0).toInt().coerceAtLeast(1)

    /** The counted half hours of [b]. An older block has exactly its check-ins. */
    fun halves(b: BlockRow): Int = if (b.kept < 0) b.completedSessions else halves(b.kept)

    /** One time at the desk without a gap: blocks that follow each other directly are one, whether they form a session or not. */
    class Sitting(val blocks: List<BlockRow>) {
        val minutes: Int get() = blocks.sumOf { Worked.minutes(it) }
        val from: Long get() = blocks.first().startedAtUtc
    }

    /** The sittings in [blocks]. The next block belongs to the same sitting if the one before it was finished and it began at once. */
    fun sittings(blocks: List<BlockRow>): List<Sitting> {
        val out = mutableListOf<MutableList<BlockRow>>()
        blocks.filter { it.blockType == BlockType.FOCUS.name && it.endedAtUtc != null && it.endReason != EndReason.BLOCK_RUNNING.name && minutes(it) > 0 }.sortedBy { it.startedAtUtc }.forEach { b ->
            val last = out.lastOrNull()?.last()
            if (last != null && last.status == BlockStatus.COMPLETED.name && b.startedAtUtc - last.endedAtUtc!! in -MIN..NEXT_MS) out.last() += b else out += mutableListOf(b)
        }
        return out.map(::Sitting)
    }

    /** The longest time in one sitting, in minutes. */
    fun longest(blocks: List<BlockRow>): Int = sittings(blocks).maxOfOrNull { it.minutes } ?: 0
}
