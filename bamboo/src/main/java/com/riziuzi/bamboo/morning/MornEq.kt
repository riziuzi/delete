package com.riziuzi.bamboo.morning

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * The equation of the morning. It reads the mornings, the nights and the plan, and it decides every number of the next
 * morning, so that nobody has to set them:
 *
 *     What you need on a Monday  =  trust x your own Mondays  +  (1 - trust) x all your days
 *     trust  =  n / (n + noise / difference)
 *
 * n is how many Mondays it has seen, noise is how much two Mondays differ from each other, and difference is how much the
 * weekdays really differ. If all days are alike, the difference is zero, so the trust is zero and every day is treated the
 * same. In the first week nothing moves. After that every number moves once a week, by a small step, and only when its
 * goal is further away than chance could explain. (The same equation as js/morneq.js, where it can be tried.)
 */
object MornEq {
    /** Two equal weekdays usually differ by about two minutes; this guess counts as much as seven real mornings. */
    private const val NIGHT = 2.2
    private const val PRIOR = 7

    class Learned(val all: Double, val noise: Double, val dif: Double, val trust: List<Double>, val n: Int, val day: List<Double>, val sure: Double)

    /** [y]: for every weekday (0 Monday) the minutes from the first sound until up. Null when there is no morning yet. */
    fun learn(y: List<List<Double>>): Learned? {
        val all = y.flatten()
        if (all.isEmpty()) return null
        val m = all.average()
        val used = y.filter { it.isNotEmpty() }
        val wk = used.minOf { it.size }
        val df = used.sumOf { it.size - 1 }
        val inside = used.sumOf { d -> val a = d.average(); d.sumOf { (it - a).pow(2) } }
        val s2 = (inside + PRIOR * NIGHT * NIGHT) / (df + PRIOR)
        val between = used.sumOf { (it.average() - m).pow(2) } / max(1, used.size - 1)
        val t2 = max(0.0, between - s2 / wk)
        val trust = y.map { if (t2 < .2 || it.isEmpty()) 0.0 else it.size / (it.size + s2 / t2) }
        return Learned(m, sqrt(s2), sqrt(t2), trust, all.size, y.mapIndexed { d, l -> if (l.isEmpty()) m else trust[d] * l.average() + (1 - trust[d]) * m }, sqrt(s2 / max(1, wk)))
    }

    /** The numbers of one weekday, in minutes: how long the soft music plays before the alarm, how long the first
     * "Not yet" is, and how long the alarm takes to become loud. */
    data class X(val music: Double = 10.0, val pull: Double = 5.0, val rise: Double = 3.0)

    /** [first]: the minute of the day of the first block. After the first month the music gets half a minute shorter every
     * week, down to seven minutes, because a morning can be learned too. */
    fun goal(need: Double, first: Int, week: Int = 0): X {
        val music = need.coerceIn(5.0, 30.0)
        return X(max(min(music, SHORTEST), music - .5 * max(0, week - 4)), (need / 3).coerceIn(2.0, 8.0), ((first - 390) / 30.0).coerceIn(1.5, 5.0))
    }

    /** One small step for all seven days. [week]: how many weeks are full (nothing moves before the second one). */
    fun step(x: List<X>, l: Learned?, week: Int, first: Int): List<X> {
        if (l == null || week < 2) return x
        fun go(from: Double, to: Double, doubt: Double, most: Double) = if (abs(to - from) > doubt) from + (to - from).coerceIn(-most, most) else from
        return x.mapIndexed { d, q ->
            val g = goal(l.day[d], first, week)
            X(go(q.music, g.music, if (week > 4) .2 else l.sure * .6, 2.0), go(q.pull, g.pull, l.sure * .2, .5), go(q.rise, g.rise, .15, .5))
        }
    }

    /** The numbers of one morning. [miss]: how many hours of sleep are missing. */
    data class Tonight(val music: Int, val loud: Int, val pull: Double, val rise: Double, val push: Int, val short: Boolean, val miss: Double, val up: Int)

    /** A short night never starts the music earlier. It makes the music a step louder, and the rest gentler. */
    fun tonight(x: X, sleep: Double, usual: Double, loud: Int, push: Int): Tonight {
        val miss = max(0.0, usual - sleep)
        val up = if (miss > 3) 2 else if (miss > 1.5) 1 else 0
        val p = if (push <= FEWEST) push else max(FEWEST, (push - 1.5 * max(0.0, miss - 1)).roundToInt())
        return Tonight(x.music.roundToInt(), min(8, loud + up), (x.pull * 2).roundToInt() / 2.0, ((x.rise + miss * .5) * 2).roundToInt() / 2.0, p, miss > 1.5, miss, up)
    }

    const val SHORTEST = 7.0
    private const val FEWEST = 5
}

/**
 * How much time one "Not yet" gives. It is one fifth of what is left, in whole minutes, then in steps of five seconds. It
 * never gives more than the time before, so it cannot be used to sleep on, and all of them together end at [ROOM].
 */
object NotYet {
    const val ROOM = 25.0

    /** In minutes. [used]: what was given this morning. [last]: what the one before gave (the first time: the most it may). */
    fun next(used: Double, last: Double): Double {
        val left = ROOM - used
        if (left <= .001) return 0.0
        val w = min(last, left / 5)
        return if (w >= 1) floor(w + 1e-6) else min(left, max(5.0, floor(min(last, left / 10.5) * 12 + 1e-6) * 5) / 60)
    }

    /** What the finger asked for: the whole step, or a part of it in whole minutes. [pulled] is 0..1. */
    fun taken(used: Double, last: Double, pulled: Double): Double {
        val m = next(used, last)
        return if (m >= 1) max(1.0, (m * pulled).roundToInt().toDouble()) else m
    }

    /** "3 more minutes", "40 more seconds". */
    fun say(m: Double): String = if (m >= 1) "${m.roundToInt()} more minute${if (m.roundToInt() == 1) "" else "s"}" else "${(m * 60).roundToInt()} more seconds"
}

/**
 * The search for the loudness of the soft music, which ends by itself. Two marks close in on each other: the loudest music
 * that was missed and the quietest that was heard. Nothing outside them is tried again, so a few mornings are enough, and
 * nobody is ever asked.
 */
data class Ears(val missed: Int = 0, val heard: Int = 8) {
    val done get() = heard - missed <= 1

    /** The step to play next, 1 to 8. */
    val at get() = if (done) heard.coerceIn(1, 8) else (missed + heard) / 2

    fun learn(step: Int, wasHeard: Boolean): Ears = when {
        done || step !in (missed + 1)..heard -> this
        wasHeard -> copy(heard = step)
        step < heard -> copy(missed = step)
        else -> this
    }

    companion object {
        /** A volume set by hand: both marks lie next to each other, so the search is over. */
        fun fixed(v: Int) = v.coerceIn(1, 8).let { Ears(it - 1, it) }

        /** Heard: the phone was touched while the music played, or the person was up within two minutes of the alarm. */
        fun heard(touched: Boolean, minutesAfterAlarm: Double) = touched || minutesAfterAlarm <= 2
    }
}
