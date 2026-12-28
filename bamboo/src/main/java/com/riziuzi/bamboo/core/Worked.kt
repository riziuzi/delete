package com.riziuzi.bamboo.core

import com.riziuzi.bamboo.data.BlockRow

/**
 * The minutes somebody really studied. A kept check-in counts with its own length (a block of 10 minutes is 10, not 30).
 * A block that the student stops counts up to that minute. After an unanswered check-in nothing but the kept ones counts.
 */
object Worked {
    private const val MIN = 60_000L

    /** The next block begins a moment after the check-in of the one before it: up to this long it is still one sitting. */
    const val NEXT_MS = 3 * MIN

    /** How long the check-in piece [index] of [b] is, in minutes. */
    fun pieceMinutes(b: BlockRow, index: Int): Int = (Rules.sessionLengthMs(b.plannedMinutes, index, b.sessionMs) / MIN).toInt().coerceIn(1, 60)

    /** The minutes of the kept check-ins of [b]. */
    fun keptMinutes(b: BlockRow): Int = (0 until b.completedSessions).sumOf { pieceMinutes(b, it) }

    /** The minutes after the last check-in, when the student stopped the block; 0 for every other ending. */
    fun partMinutes(b: BlockRow): Int {
        val end = b.endedAtUtc ?: return 0
        if (b.blockType != BlockType.FOCUS.name || b.endReason != EndReason.STOPPED_BY_STUDENT.name) return 0
        // Older blocks did not keep it: what is left between the kept check-ins and the end, never more than one piece.
        val ms = if (b.partMs >= 0) b.partMs else (end - b.startedAtUtc - (0 until b.completedSessions).sumOf { Rules.sessionLengthMs(b.plannedMinutes, it, b.sessionMs) })
            .coerceIn(0L, Rules.sessionLengthMs(b.plannedMinutes, b.completedSessions, b.sessionMs))
        return (ms / MIN).toInt()
    }

    fun minutes(b: BlockRow): Int = keptMinutes(b) + partMinutes(b)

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
