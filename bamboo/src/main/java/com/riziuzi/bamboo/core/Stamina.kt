package com.riziuzi.bamboo.core

import kotlin.math.roundToInt

/** How long the papers of an exam are, in minutes. [day] is everything that is written on one day. */
class Papers(val name: String, val one: Int, val day: Int)

/**
 * Study stamina: how long somebody can study in one day before they get tired, and how it grows until the exam.
 *
 * - One day: the minutes of all blocks before the first block that is at least a quarter shorter than the average of the blocks before it.
 * - Now: the average of the three best days of the last two weeks.
 * - Target: the papers that are written on one day of the exam.
 * - This week: now + (target - now) / weeks that are left (without the last two), at most 30 minutes more, in steps of 5 minutes.
 */
object Stamina {
    /** From the brochures: GATE 2027 (IIT Madras), the plan of the UPSC examination, JEE, NEET, CAT and SSC CGL. */
    fun papers(exam: String): Papers? {
        val n = exam.lowercase()
        fun has(vararg w: String) = w.any { Regex("\\b$it\\b").containsMatchIn(n) }
        return when {
            n.isBlank() -> null
            has("upsc", "ias", "ips", "civil") && has("mains") -> Papers("UPSC Mains", 180, 360)
            has("upsc", "ias", "ips", "prelims", "prelim", "civil") -> Papers("UPSC Prelims", 120, 240)
            has("jee") && has("advanced", "adv") -> Papers("JEE Advanced", 180, 360)
            has("jee") -> Papers("JEE Main", 180, 180)
            has("neet") -> Papers("NEET", 180, 180)
            has("gate") -> Papers("GATE", 180, 180)
            has("cat") -> Papers("CAT", 120, 120)
            has("ssc", "cgl") -> Papers("SSC CGL Tier 1", 60, 60)
            else -> null
        }
    }

    /** The minutes of one day before the first clearly shorter block. A day without such a block counts as a whole. */
    fun ofDay(blocks: List<Int>): Int {
        var sum = 0
        blocks.forEachIndexed { k, m ->
            if (k >= 1 && m < sum / k.toFloat() * .75f) return sum
            sum += m
        }
        return sum
    }

    /** The average of the three best days. Null before the third day, because one good day says nothing. */
    fun now(days: List<List<Int>>): Int? {
        val v = days.map(::ofDay).filter { it > 0 }.sortedDescending()
        return if (v.size < 3) null else v.take(3).average().roundToInt()
    }

    /** How many minutes more this week. 0 when the target is reached. */
    fun step(now: Int, target: Int, daysLeft: Int): Int {
        if (now >= target) return 0
        val weeks = (daysLeft / 7f - 2f).coerceAtLeast(1f)
        return (((target - now) / weeks / 5f).roundToInt() * 5).coerceIn(5, 30).coerceAtMost(target - now)
    }

    /** The goal of this week. It stays the same when the goal of last week was reached on fewer than four days. */
    fun goal(now: Int, target: Int, daysLeft: Int): Int = now + step(now, target, daysLeft)
}
