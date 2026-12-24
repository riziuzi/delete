package com.riziuzi.bamboo.phone

import android.content.Context

/**
 * Every time the phone was picked up (unlocked) while a focus block ran, and how long it stayed in the hand. Kept on
 * this phone only, for the last weeks. Kuro's page, the end of a block and "untouched today" are read from here.
 */
object Touches {
    /** One pick-up: from [at] to [until] (0 while the phone is still in the hand). */
    data class Touch(val at: Long, val until: Long)

    private const val KEEP = 1500
    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences("touches", Context.MODE_PRIVATE)

    fun decode(s: String?): List<Touch> = s.orEmpty().split(';').mapNotNull { p ->
        val f = p.split(',')
        val a = f.getOrNull(0)?.toLongOrNull() ?: return@mapNotNull null
        Touch(a, f.getOrNull(1)?.toLongOrNull() ?: 0L)
    }

    fun encode(l: List<Touch>): String = l.takeLast(KEEP).joinToString(";") { "${it.at},${it.until}" }

    fun all(ctx: Context): List<Touch> = decode(prefs(ctx).getString("all", null))

    private fun write(ctx: Context, l: List<Touch>) = prefs(ctx).edit().putString("all", encode(l)).apply()

    /** The phone was unlocked. A second report within three seconds is the same pick-up. */
    @Synchronized fun up(ctx: Context, now: Long = System.currentTimeMillis()) {
        val l = all(ctx)
        if (l.lastOrNull()?.let { it.until == 0L || now - it.at < 3_000L } == true) return
        write(ctx, l + Touch(now, 0L))
    }

    /** The screen went off (or the block ended): the pick-up that was open is over. */
    @Synchronized fun down(ctx: Context, now: Long = System.currentTimeMillis()) {
        val l = all(ctx)
        val last = l.lastOrNull()?.takeIf { it.until == 0L } ?: return
        write(ctx, l.dropLast(1) + last.copy(until = maxOf(now, last.at)))
    }

    /** The day this phone began to count (0: not yet). */
    fun since(ctx: Context): Long = prefs(ctx).getLong("since", 0L)

    fun begin(ctx: Context, now: Long = System.currentTimeMillis()) {
        if (since(ctx) == 0L) prefs(ctx).edit().putLong("since", now).apply()
    }

    fun between(l: List<Touch>, from: Long, to: Long): List<Touch> = l.filter { it.at in from..to }

    /** How long the phone was in the hand between [from] and [to]. */
    fun held(l: List<Touch>, from: Long, to: Long): Long =
        l.sumOf { t -> (minOf(if (t.until == 0L) to else t.until, to) - maxOf(t.at, from)).coerceAtLeast(0L) }
}
