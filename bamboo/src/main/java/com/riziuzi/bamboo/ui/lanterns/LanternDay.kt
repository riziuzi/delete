package com.riziuzi.bamboo.ui.lanterns

import androidx.compose.ui.graphics.Color
import com.riziuzi.bamboo.core.BlockType
import com.riziuzi.bamboo.data.PlanItem
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.roundToInt

/** What a lantern stands for. A focus block is a paper lantern, a nap a lotus lantern, sleep a moon lantern. */
enum class LanternKind { FOCUS, NAP, SLEEP }

/** Where a lantern is in its day: hanging high, lowering next, lit now, or released into the sky. */
enum class LanternPhase { LATER, NEXT, NOW, DONE }

/**
 * One block of the day as a lantern. [start] and [end] are minutes after local midnight; a sleep block may run past
 * midnight ([end] above 1440). [mark] is the letter painted on the paper, like the crest on a chōchin.
 */
data class LanternBlock(
    val id: String,
    val name: String,
    val mark: String,
    val tone: Color,
    val start: Int,
    val end: Int,
    val kind: LanternKind,
    /** The plant this block grows (a place in PlantSpecies.all). */
    val plant: Int = 0,
)

/** The day's lanterns: which ones hang, which is lit, how far each has been lowered, and what has been released. */
object LanternDay {
    /** The branch runs from 6 am at its left end to midnight at its right. */
    const val DAY_START = 360
    const val DAY_END = 1440

    /** Minutes over which an upcoming lantern is lowered toward the island. */
    private const val LOWER_MINUTES = 230f

    val Saffron = Color(0xFFF2B35E)
    val Sky = Color(0xFF86C3EC)
    val Jade = Color(0xFF8FDDB9)
    val Rose = Color(0xFFF0A4B6)
    val Moon = Color(0xFFCCC3FA)
    private val Tones = listOf(Saffron, Sky, Jade, Rose)

    /** The day the mockups used: Maths, Polity, a nap, Revision, evening Maths, sleep. */
    val sample = listOf(
        LanternBlock("s-maths-am", "Maths", "M", Saffron, 420, 540, LanternKind.FOCUS),
        LanternBlock("s-polity", "Polity", "P", Sky, 600, 750, LanternKind.FOCUS),
        LanternBlock("s-nap", "Nap", "", Moon, 840, 860, LanternKind.NAP),
        LanternBlock("s-revision", "Revision", "R", Jade, 900, 1020, LanternKind.FOCUS),
        LanternBlock("s-maths-pm", "Maths", "M", Saffron, 1200, 1290, LanternKind.FOCUS),
        LanternBlock("s-sleep", "Sleep", "", Moon, 1380, 1830, LanternKind.SLEEP),
    )

    /** One paper band per 30-minute session (a nap or sleep lantern is one piece). */
    fun sessions(b: LanternBlock): Int =
        if (b.kind == LanternKind.FOCUS) max(1, ((b.end - b.start) / 30f).roundToInt()) else 1

    fun phase(b: LanternBlock, minute: Float, blocks: List<LanternBlock>): LanternPhase = when {
        minute >= b.end -> LanternPhase.DONE
        minute >= b.start -> LanternPhase.NOW
        blocks.filter { it.start > minute }.minByOrNull { it.start } == b -> LanternPhase.NEXT
        else -> LanternPhase.LATER
    }

    /** How many sessions of a block are done by [minute], counting the one under way in part. */
    fun lit(b: LanternBlock, minute: Float): Float =
        ((minute - b.start) / (b.end - b.start)).coerceIn(0f, 1f) * sessions(b)

    /** 0 = hanging high on its thread, 1 = fully lowered (lit, or about to be). */
    fun drop(b: LanternBlock, minute: Float): Float =
        if (minute >= b.start) 1f else exp(-(b.start - minute) / LOWER_MINUTES)

    /** Where on the branch (0 = left end, 1 = right end) a block's lantern hangs. */
    fun branchU(minute: Int): Float = 0.04f + (minute.coerceIn(DAY_START, DAY_END) - DAY_START) / (DAY_END - DAY_START).toFloat() * 0.92f

    /** Today's focus sessions done, as a share of all of them: the plant on the island grows with it (0..100). */
    fun grown(blocks: List<LanternBlock>, minute: Float): Float {
        val focus = blocks.filter { it.kind == LanternKind.FOCUS }
        val total = focus.sumOf { sessions(it) }
        if (total == 0) return 0f
        return focus.sumOf { lit(it, minute).toDouble() }.toFloat() / total * 100f
    }

    /**
     * 0 in the day, 1 at night. Round 14 (your note: the evening went dark too quickly): a three-hour dusk (6:30 to
     * 9:30 pm, half way at 8) and a two-and-a-half-hour dawn (4:45 to 7:15 am), each easing in and out.
     */
    fun nightness(minute: Float): Float {
        val m = ((minute % 1440f) + 1440f) % 1440f
        fun ease(x: Float) = x.coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }
        return when {
            m < 285f -> 1f
            m < 435f -> 1f - ease((m - 285f) / 150f)
            m < 1110f -> 0f
            m < 1290f -> ease((m - 1110f) / 180f)
            else -> 1f
        }
    }

    /** The planned blocks of the Schedule as lanterns, in the order they start. */
    fun fromPlan(items: List<PlanItem>): List<LanternBlock> {
        var n = 0
        return items.sortedBy { it.startMinute }.map { item ->
            val focus = item.blockType == BlockType.FOCUS.name
            val kind = when {
                focus -> LanternKind.FOCUS
                item.nap -> LanternKind.NAP
                else -> LanternKind.SLEEP
            }
            val subject = item.subject?.trim()?.takeIf { focus && it.isNotEmpty() }
            // The same subject always gets the same colour, so "Maths" in the morning and evening match.
            val tone = when {
                !focus -> Moon
                subject != null -> { n++; Tones[Math.floorMod(subject.lowercase().hashCode(), Tones.size)] }
                else -> Tones[n++ % Tones.size]
            }
            LanternBlock(
                id = item.id,
                name = subject ?: if (focus) "Focus" else if (item.nap) "Nap" else "Sleep",
                mark = if (subject != null) subject.take(1).uppercase() else if (focus) "${n}" else "",
                tone = tone,
                start = item.startMinute,
                end = item.startMinute + item.minutes,
                kind = kind,
                plant = item.plant,
            )
        }
    }

    /** "10 am", "12:30 pm". */
    fun label(minute: Int): String {
        val m = ((minute % 1440) + 1440) % 1440
        val h = m / 60
        val mm = m % 60
        val h12 = if (h % 12 == 0) 12 else h % 12
        val suffix = if (h < 12) "am" else "pm"
        return if (mm == 0) "$h12 $suffix" else "$h12:${mm.toString().padStart(2, '0')} $suffix"
    }

    private fun span(minutes: Int): String {
        val h = minutes / 60
        val m = minutes % 60
        return when {
            h == 0 -> "$m min"
            m == 0 -> "${h}h"
            else -> "${h}h ${m}m"
        }
    }

    /** The one quiet line under the island: the block you are in, or the next one. */
    fun line(blocks: List<LanternBlock>, minute: Float): String {
        val now = blocks.firstOrNull { minute >= it.start && minute < it.end }
        if (now != null) {
            val left = (now.end - minute).roundToInt().coerceAtLeast(1)
            return if (now.kind == LanternKind.FOCUS) {
                "${now.name} · ${lit(now, minute).toInt() + 1} of ${sessions(now)} · ${span(left)} left"
            } else "${now.name} · ${span(left)} left"
        }
        val next = blocks.filter { it.start > minute }.minByOrNull { it.start }
            ?: return "Every lantern is in the sky"
        return "${next.name} at ${label(next.start)} · in ${span((next.start - minute).roundToInt())}"
    }
}
