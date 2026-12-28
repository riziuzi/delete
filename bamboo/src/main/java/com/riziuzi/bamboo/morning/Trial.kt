package com.riziuzi.bamboo.morning

import android.content.Context
import com.riziuzi.bamboo.sleep.WakePushups
import com.riziuzi.bamboo.web.Choices
import java.time.LocalDate

/**
 * The tried alarm learns as the real one does, with the same rules, from a copy of what the real mornings have taught.
 * So a test shows what the next alarm makes of an answer. The real mornings never hear of it.
 */
object Trial {
    /** One end of a night as the alarm has it. [music]: minutes before the alarm (0: no pre-alarm music). */
    data class Plan(val music: Int, val loud: Int, val rise: Double, val pull: Double, val push: Int)

    /** What the last tried morning was like. [ask]: the question about the music still waits. */
    data class Last(val past: Past, val before: Plan, val ask: Boolean, val answer: Boolean?)

    const val HOURS = 7.0

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences("trial", Context.MODE_PRIVATE)
    private fun text(ctx: Context, k: String) = prefs(ctx).getString(k, null).orEmpty()

    fun learning(ctx: Context): Learning {
        val l = text(ctx, "learned").let { if (it.isEmpty()) Morning.learning(ctx) else Mornings.learning(it) }
        // A volume chosen by hand in Settings holds here too.
        return if (Morning.ownVolume(ctx)) l.copy(ears = Morning.learning(ctx).ears) else l
    }

    fun all(ctx: Context): List<Past> = text(ctx, "all").let { if (it.isEmpty()) Morning.all(ctx) else Mornings.decode(it) }

    /** The day of the next tried morning: each one is a day later, so that a week can become full. */
    fun day(ctx: Context): LocalDate = all(ctx).lastOrNull()?.day?.plusDays(1)?.takeIf { text(ctx, "all").isNotEmpty() } ?: LocalDate.now()

    fun hours(ctx: Context): Double = prefs(ctx).getFloat("hours", HOURS.toFloat()).toDouble()
    /** How often the phone was picked up in the tried night. */
    /** The page of the app where the test was started ("tests/alarm"). An alarm closes Bamboo's other pages, so it is opened again afterwards. */
    fun back(ctx: Context): String? = text(ctx, "back").takeIf { it.isNotEmpty() }
    fun setBack(ctx: Context, page: String) =
        prefs(ctx).edit().putString("back", page.takeIf { PAGE.matches(it) && !it.startsWith("home") }.orEmpty()).apply()
    private val PAGE = Regex("[a-z]+(/[a-z0-9-]+)?")

    fun picks(ctx: Context): Int = prefs(ctx).getInt("picks", -1)
    fun setPicks(ctx: Context, n: Int) = prefs(ctx).edit().putInt("picks", n).apply()

    fun setHours(ctx: Context, h: Double) = prefs(ctx).edit().putFloat("hours", h.coerceIn(3.0, 10.0).toFloat()).apply()

    /** The next tried alarm, from the settings and from what was learned so far. */
    fun next(ctx: Context): Plan {
        val l = learning(ctx)
        val h = hours(ctx)
        val t = MornEq.tonight(l.x[day(ctx).dayOfWeek.value - 1], h, Mornings.usual(all(ctx)) ?: h, l.ears.at, WakePushups.now(ctx))
        return Plan(if (Morning.softOn(ctx)) t.music else 0, if (Morning.ownVolume(ctx)) l.ears.at else t.loud, t.rise, t.pull, t.push)
    }

    /** The tried morning is over. [up]: minutes from the first sound until up, [late]: minutes from the alarm until up. */
    fun done(ctx: Context, plan: Plan, up: Double, late: Double, touched: Boolean, given: Double, first: Int = 540) {
        val was = learning(ctx)
        val p = Past(day(ctx), up.coerceIn(0.0, 90.0), if (plan.music == 0) 0 else plan.loud, Ears.heard(touched, late), given, hours(ctx))
        val l = (all(ctx).filter { it.day != p.day } + p).takeLast(Mornings.KEEP)
        val ask = Mornings.asks(was.ears, p, touched)
        prefs(ctx).edit().putString("all", Mornings.encode(l)).putString("learned", Mornings.encode(Mornings.after(was, l, p, first)))
            .putString("plan", listOf(plan.music, plan.loud, plan.rise, plan.pull, plan.push).joinToString(","))
            .putString("hear", if (ask) "${was.ears.missed},${was.ears.heard}" else "").putString("answer", "").putLong("at", System.currentTimeMillis()).apply()
    }

    /** "Did you hear the pre-alarm music?" The answer takes the place of the guess, as in a real morning. */
    fun heard(ctx: Context, yes: Boolean) {
        val f = text(ctx, "hear").split(',').mapNotNull { it.toIntOrNull() }.takeIf { it.size == 2 } ?: return
        val l = all(ctx)
        val p = l.lastOrNull() ?: return
        prefs(ctx).edit().putString("hear", "").putString("answer", if (yes) "1" else "0")
            .putString("all", Mornings.encode(l.dropLast(1) + p.copy(heard = yes)))
            .putString("learned", Mornings.encode(learning(ctx).copy(ears = Ears(f[0], f[1]).learn(p.loud, yes)))).apply()
    }

    fun last(ctx: Context): Last? {
        val p = all(ctx).lastOrNull() ?: return null
        val f = text(ctx, "plan").split(',').takeIf { it.size == 5 } ?: return null
        return runCatching { Last(p, Plan(f[0].toInt(), f[1].toInt(), f[2].toDouble(), f[3].toDouble(), f[4].toInt()), text(ctx, "hear").isNotEmpty(), text(ctx, "answer").takeIf { it.isNotEmpty() }?.let { it == "1" }) }.getOrNull()
    }

    fun at(ctx: Context) = prefs(ctx).getLong("at", 0L)

    /** Seven more mornings like the last one: the numbers move only once a week. */
    fun week(ctx: Context, first: Int = 540) {
        val p = all(ctx).lastOrNull() ?: return
        val before = next(ctx)
        var l = learning(ctx)
        var a = all(ctx)
        repeat(7) {
            val n = p.copy(day = a.last().day.plusDays(1), loud = if (p.loud == 0) 0 else l.ears.at)
            a = (a + n).takeLast(Mornings.KEEP)
            l = Mornings.after(l, a, n, first)
        }
        prefs(ctx).edit().putString("all", Mornings.encode(a)).putString("learned", Mornings.encode(l)).putString("hear", "").putString("answer", "")
            .putString("plan", listOf(before.music, before.loud, before.rise, before.pull, before.push).joinToString(",")).apply()
    }

    /** Back to what the real mornings have taught. */
    fun reset(ctx: Context) = prefs(ctx).edit().clear().apply()

    /** A test asks for three push-ups, or for all of them. */
    fun push(ctx: Context): Int = WakePushups.now(ctx).let { if (it == 0) 0 else if (Choices.text(ctx, "trialfull") == "1") next(ctx).push else minOf(3, it) }
}
