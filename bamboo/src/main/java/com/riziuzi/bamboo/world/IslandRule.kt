package com.riziuzi.bamboo.world

import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.sign

/**
 * One day as the island sees it. [wake], [study] and [sleep] go from 0 (missed) over 0.5 (half, or nobody knows) to
 * 1 (done). [off]: nothing was planned and nothing was done. [here]: whether the student was there at all.
 */
data class IslandDay(val wake: Double, val study: Double, val sleep: Double, val off: Boolean, val here: Double, val sessions: Int) {
    fun map(): Map<String, Any?> = mapOf("wake" to wake, "study" to study, "sleep" to sleep, "off" to if (off) 1 else 0, "here" to here, "sessions" to sessions)
}

/** How the island stands on an evening. [stage] 0 golden days, 1 ordinary days, 2 to 7 ever harder, and [why] it is so. */
data class IslandState(
    val day: Int = 0, val force: Map<String, Double> = IslandRule.FORCES.associateWith { 0.0 }, val run: Map<String, Int> = IslandRule.FORCES.associateWith { 0 },
    val off: Int = 0, val grow: Double = 0.0, val plants: Int = 0, val folk: Int = 2, val dead: Int = 0, val gone: Int = 0, val coins: Int = 0,
    val worst: Double = 0.0, val stage: Int = 1, val why: String = "wake",
    /** How much of the temple stands, from 0 to 100. It rises on good days and falls, stone by stone, in bad times. */
    val temple: Int = 0,
)

/**
 * The one equation of the island, the same as in the screens (godrule.js; IslandRuleTest holds the two together):
 * every evening each of four numbers moves by (1 - 2 x score) x push, where push is 1, and 1.5 from the third equal
 * day in a row on. 0 is an ordinary day, 16 the worst, -4 a blessing that can carry a few bad days. The biggest of the
 * four decides how the island is. The notes need it when no screen is open.
 */
object IslandRule {
    val FORCES = listOf("wake", "study", "sleep", "here")
    private val STAGE = doubleArrayOf(-99.0, -3.9, 2.0, 4.0, 7.0, 10.0, 13.0, 15.5)
    private val SHARE = doubleArrayOf(1.08, 1.0, .97, .9, .78, .62, .3, .04)
    private val LEAVE = doubleArrayOf(.3, .3, .3, .3, .3, .3, .45, .97)
    private val TAKE = doubleArrayOf(.0, .0, .0, .0, .04, .08, .15, .2)
    private val BUILD = intArrayOf(6, 4, 1, 0, -5, -8, -12, -20)

    /** After this many grown days the mountain has risen, and the people begin to build a temple on it. */
    private const val ALTAR = 107

    fun stageOf(p: Double): Int = STAGE.indexOfLast { p >= it }.coerceAtLeast(0)

    fun step(w: IslandState, t: IslandDay): IslandState {
        val off = if (t.off) w.off + 1 else 0
        val score = if (t.off) mapOf("wake" to .5, "study" to .5, "sleep" to .5, "here" to if (off < 4) .5 else .0)
        else mapOf("wake" to t.wake, "study" to t.study, "sleep" to t.sleep, "here" to t.here)
        val run = HashMap<String, Int>()
        val d = HashMap<String, Double>()
        FORCES.forEach { k ->
            val q = score.getValue(k)
            val g = sign(q - .5).toInt()
            val r = w.run.getValue(k)
            run[k] = if (g != 0 && r.compareTo(0) == g) r + g else g
            d[k] = (w.force.getValue(k) + (1 - 2 * q) * (if (abs(run.getValue(k)) >= 3) 1.5 else 1.0)).coerceIn(-4.0, 16.0)
        }
        var top = "wake"
        FORCES.forEach { k -> if (if (k == "here") d.getValue(k) > 0 && d.getValue(k) >= d.getValue(top) else d.getValue(k) > d.getValue(top)) top = k }
        val s = stageOf(d.getValue(top))
        val grow = w.grow + if (!t.off && s < 4 && t.sessions != 0) t.study else 0.0
        val built = if (BUILD[s] < 0 || (!t.off && t.sessions != 0 && grow >= ALTAR)) BUILD[s] else 0
        val temple = (w.temple + built - if (s > 1 && top == "here") 3 else 0).coerceIn(0, 100)
        // On the first day there is only the couple that came by boat, and nobody moves to a place in trouble.
        val full = maxOf(minOf(4, w.folk), Math.round((6 + 1.15 * grow + .0032 * grow * grow).let { Math.round(it) } * SHARE[s]).toInt())
        val want = if (w.day < 1 || s > 3) minOf(w.folk, full) else full
        val folk = w.folk + if (want > w.folk) maxOf(1, ceil((want - w.folk) * .22).toInt()) else -ceil((w.folk - want) * LEAVE[s]).toInt()
        val lost = maxOf(0, w.folk - folk)
        val die = if (s >= 6) Math.round(lost * .25).toInt() else 0
        val gift = if (s <= 2) Math.round(folk * (if (s == 0) .6 else if (s == 1) .4 else .2)).toInt() else if (s == 3) 0 else -Math.round(w.coins * TAKE[s]).toInt()
        return IslandState(w.day + 1, d, run, off, grow, w.plants + if (t.off) 0 else t.sessions, folk, w.dead + die, w.gone + lost - die, maxOf(0, w.coins + gift), d.getValue(top), s, top, temple)
    }

    fun play(days: List<IslandDay>): List<IslandState> {
        var w = IslandState()
        return days.map { step(w, it).also { n -> w = n } }
    }
}

/** Turns the phone's own records into the island's days, from the first finished half hour on. */
object IslandDays {
    private fun score(v: Double?): Double = when (ClimateRules.band(v)) { Band.GOOD -> 1.0; Band.BAD -> 0.0; else -> .5 }

    /**
     * One entry for each day from the first one with a finished half hour to [today]. What the phone cannot know counts
     * as neither good nor bad. The day that still runs can only help: nothing is missed before the day is over.
     */
    fun of(today: LocalDate, scores: Map<String, DayScores>, sessions: Map<LocalDate, Int>): List<IslandDay> {
        val first = sessions.filterValues { it > 0 }.keys.minOrNull() ?: return emptyList()
        val out = ArrayList<IslandDay>()
        var d = first
        while (!d.isAfter(today)) {
            val s = scores[d.toString()] ?: DayScores()
            val n = sessions[d] ?: 0
            val known = s.sun != null || s.rain != null || s.cool != null || n > 0
            val done = (s.sun ?: 0.0) > 0 || (s.rain ?: 0.0) > 0 || n > 0
            val study = s.rain ?: if (n > 0) 1.0 else .5
            out += if (d == today) IslandDay(maxOf(.5, score(s.sun)), maxOf(.5, study.takeIf { n > 0 } ?: .5), maxOf(.5, score(s.cool)), false, if (done) 1.0 else .5, n)
            else IslandDay(score(s.sun), study, score(s.cool), !known, if (done || (s.cool ?: 0.0) > 0) 1.0 else 0.0, n)
            d = d.plusDays(1)
        }
        return out
    }
}
