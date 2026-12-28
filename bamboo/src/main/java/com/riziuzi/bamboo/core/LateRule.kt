package com.riziuzi.bamboo.core

/**
 * Somebody is still awake, and little of the night is left. Then Bamboo asks once whether the alarm should ring later on
 * this one morning. The alarm never moves by itself: the student chooses the time, and the next day is as always.
 */
object LateRule {
    /** Lay the phone still for this long, the student has slept, and picking it up again means nothing. */
    const val SLEPT_MS = 60 * 60_000L

    /** An ordinary night, when the plan has none. */
    const val NIGHT = 450

    /** So many minutes later is the most that can be chosen. */
    const val MOST = 6 * 60
    const val STEP = 15
    private const val MIN = 60_000L

    /** Minutes of sleep that are left. */
    fun left(now: Long, wake: Long): Int = ((wake - now) / MIN).toInt()

    /** With so little sleep left it asks: an hour and a half less than planned, and never while six hours are left. */
    fun line(planned: Int): Int = minOf(360, planned - 90).coerceAtLeast(60)

    fun askAt(wake: Long, planned: Int): Long = wake - line(planned) * MIN

    fun due(now: Long, wake: Long, planned: Int, slept: Boolean, asked: Boolean): Boolean =
        !slept && !asked && left(now, wake) in 20..line(planned)

    /** A time that is offered: after so many full hours of sleep. */
    data class Offer(val hours: Int, val at: Long)

    private fun up(t: Long): Long { val s = STEP * MIN; return (t + s - 1) / s * s }

    /** The times after five, six, seven and eight hours of sleep, as far as they are later than the alarm. */
    fun offers(now: Long, wake: Long): List<Offer> = (5..8).map { Offer(it, up(now + it * 60 * MIN)) }.filter { it.at - wake in STEP * MIN..MOST * MIN }

    /** What the page shows first: six hours of sleep if that is possible, or the next best. */
    fun first(now: Long, wake: Long): Long = offers(now, wake).let { l -> l.firstOrNull { it.hours >= 6 } ?: l.lastOrNull() }?.at ?: (wake + 30 * MIN)

    /** One step earlier or later, never before the alarm that was set. */
    fun step(at: Long, by: Int, wake: Long): Long = (up(at) + by * STEP * MIN).coerceIn(wake, wake + MOST * MIN)

    /** "5 h 45 min" or "6 h". */
    fun span(minutes: Int): String = if (minutes < 60) "$minutes min" else "${minutes / 60} h" + if (minutes % 60 == 0) "" else " ${minutes % 60} min"
}
