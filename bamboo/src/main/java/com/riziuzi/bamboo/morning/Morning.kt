package com.riziuzi.bamboo.morning

import android.content.Context
import com.riziuzi.bamboo.core.BlockType
import com.riziuzi.bamboo.data.BambooDb
import com.riziuzi.bamboo.sleep.WakePushups
import com.riziuzi.bamboo.web.Choices
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** One morning as it was. [up]: minutes from the first sound until up. [quiet]: how many minutes "Not yet" gave. */
data class Past(val day: LocalDate, val up: Double, val loud: Int, val heard: Boolean, val quiet: Double, val sleep: Double)

/** What the mornings have taught so far. [since]: the day from which the running week counts. */
data class Learning(val week: Int = 0, val since: LocalDate? = null, val x: List<MornEq.X> = List(7) { MornEq.X() }, val ears: Ears = Ears())

/** Everything one night needs to know about its end. */
data class Night(
    /** When the soft music begins (0: none). */
    val softAt: Long, val loud: Int, val rise: Double, val pull: Double, val push: Int,
    /** After a short night there is less to read. */
    val short: Boolean,
    /** The person is away on that morning: nothing rings. */
    val off: Boolean,
)

/** The pure part: what follows from the mornings that were kept. */
object Mornings {
    const val KEEP = 150

    fun encode(l: List<Past>) = l.takeLast(KEEP).joinToString("\n") { "${it.day},${it.up},${it.loud},${if (it.heard) 1 else 0},${it.quiet},${it.sleep}" }

    fun decode(s: String): List<Past> = s.split('\n').mapNotNull { l ->
        val f = l.split(',')
        runCatching { Past(LocalDate.parse(f[0]), f[1].toDouble(), f[2].toInt(), f[3] == "1", f[4].toDouble(), f[5].toDouble()) }.getOrNull()
    }

    fun encode(l: Learning) = listOf(l.week, l.since ?: "", l.ears.missed, l.ears.heard, l.x.joinToString(";") { "${it.music}:${it.pull}:${it.rise}" }).joinToString(",")

    fun learning(s: String): Learning = runCatching {
        val f = s.split(',')
        Learning(
            f[0].toInt(), f[1].takeIf { it.isNotEmpty() }?.let(LocalDate::parse),
            f[4].split(';').map { q -> q.split(':').map(String::toDouble).let { MornEq.X(it[0], it[1], it[2]) } }.also { require(it.size == 7) }, Ears(f[2].toInt(), f[3].toInt()),
        )
    }.getOrDefault(Learning())

    /** It is only asked when the music played, nobody touched the phone meanwhile, and the answer still changes the loudness. */
    fun asks(e: Ears, p: Past, touched: Boolean) = p.loud > 0 && !touched && !e.done && p.loud in (e.missed + 1)..e.heard

    /** The minutes until up, sorted by weekday; the newest twelve of each, because a life changes. */
    fun byDay(l: List<Past>): List<List<Double>> = List(7) { d -> l.filter { it.day.dayOfWeek.value - 1 == d }.takeLast(12).map { it.up } }

    /**
     * All days of the pauses: those kept from before, those of the pause that is set, an open one up to tomorrow, and the free
     * weekdays since the day on which they were chosen ([weekFrom]).
     */
    fun away(past: String, off: String, openFrom: String, today: LocalDate, weekFrom: String = ""): Set<LocalDate> {
        fun days(s: String) = s.split(',').mapNotNull { runCatching { LocalDate.parse(it) }.getOrNull() }
        val open = if (!off.startsWith("open")) emptyList() else {
            val from = days(openFrom).firstOrNull() ?: today
            generateSequence(maxOf(from, today.minusDays(KEEP.toLong()))) { it.plusDays(1) }.takeWhile { it <= today.plusDays(1) }.toList()
        }
        val o = NightsOff.decode(off, LocalDate.MIN)
        val week = if (o.week.isEmpty()) emptyList() else generateSequence(maxOf(days(weekFrom).firstOrNull() ?: today, today.minusDays(KEEP.toLong()))) { it.plusDays(1) }.takeWhile { it <= today.plusDays(1) }
            .filter { it.dayOfWeek in o.week && it !in o.ring }.toList()
        return (days(past) + days(off) + open + week).toSet()
    }

    /** The hours this person usually sleeps, from the last two weeks (null: not known yet). */
    fun usual(l: List<Past>): Double? = l.takeLast(14).map { it.sleep }.filter { it > 2 }.takeIf { it.size >= 3 }?.average()

    /** A new morning: the ears learn at once, the numbers only when a week is full, and a week without mornings does not count. */
    fun after(l: Learning, all: List<Past>, new: Past, first: Int): Learning {
        val since = l.since ?: new.day
        val ears = l.ears.learn(new.loud, new.heard)
        if (ChronoUnit.DAYS.between(since, new.day) < 6 || all.none { it.day >= since && it.day < new.day }) return l.copy(since = since, ears = ears)
        val week = l.week + 1
        return Learning(week, new.day.plusDays(1), MornEq.step(l.x, MornEq.learn(byDay(all)), week, first), ears)
    }
}

/**
 * The mornings without an alarm: weekdays on which it never rings, single days, or all of them until the person is back.
 * [ring]: single mornings on which it rings although their weekday is free.
 */
data class NightsOff(val days: Set<LocalDate> = emptySet(), val open: Boolean = false, val week: Set<DayOfWeek> = emptySet(), val ring: Set<LocalDate> = emptySet()) {
    fun silent(day: LocalDate) = open || day in days || (day.dayOfWeek in week && day !in ring)

    /** The first morning after the pause that rings again (null: open, there is no pause, or it never rings). [from]: the next morning. */
    fun back(from: LocalDate): LocalDate? {
        if (open || !any(from)) return null
        val first = generateSequence(from) { it.plusDays(1) }.take(400).firstOrNull(::silent) ?: return null
        return generateSequence(first) { it.plusDays(1) }.take(400).firstOrNull { !silent(it) }
    }

    fun any(from: LocalDate) = open || week.isNotEmpty() || days.any { it >= from }
    fun encode() = (listOfNotNull("open".takeIf { open }) + week.sorted().map { "w${it.value}" } + ring.sorted().map { "r$it" } + days.sorted().map { "$it" }).joinToString(",")

    companion object {
        fun decode(s: String, today: LocalDate): NightsOff {
            val l = s.split(',')
            fun dates(l: List<String>) = l.mapNotNull { runCatching { LocalDate.parse(it) }.getOrNull() }.filter { it >= today }.toSet()
            return NightsOff(dates(l), s.startsWith("open"), l.mapNotNull { q -> q.takeIf { it.length == 2 && it[0] == 'w' }?.get(1)?.digitToIntOrNull()?.takeIf { it in 1..7 }?.let(DayOfWeek::of) }.toSet(), dates(l.filter { it.startsWith("r") }.map { it.drop(1) }))
        }
    }
}

/** The mornings of this phone: what was, what was learned from it, and what the next one is like. Nothing leaves the phone. */
object Morning {
    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences("morning", Context.MODE_PRIVATE)

    fun all(ctx: Context): List<Past> = Mornings.decode(prefs(ctx).getString("all", "")!!)
    fun learning(ctx: Context): Learning = Mornings.learning(prefs(ctx).getString("learned", "")!!)

    // ---------------------------------------------------------------- days without an alarm

    fun off(ctx: Context): NightsOff = NightsOff.decode(prefs(ctx).getString("off", "")!!, LocalDate.now())

    /** A new pause. The days that already passed without an alarm are kept, so that nobody counts them as missed. */
    fun setOff(ctx: Context, o: NightsOff, today: LocalDate = LocalDate.now()) {
        val past = away(ctx, today).filter { it < today }.sorted().takeLast(Mornings.KEEP)
        val from = if (o.open) (if (off(ctx).open) prefs(ctx).getString("openfrom", "")!! else "").ifEmpty { today.toString() } else ""
        // The weekdays count from now on; the free days that passed are kept by their date.
        val week = if (o.week.isEmpty()) "" else today.toString()
        prefs(ctx).edit().putString("off", o.encode()).putString("offpast", past.joinToString(",")).putString("openfrom", from).putString("weekfrom", week).apply()
    }

    /** Every day without an alarm, the past ones too. */
    fun away(ctx: Context, today: LocalDate = LocalDate.now()): Set<LocalDate> =
        Mornings.away(prefs(ctx).getString("offpast", "")!!, prefs(ctx).getString("off", "")!!, prefs(ctx).getString("openfrom", "")!!, today, prefs(ctx).getString("weekfrom", "")!!)

    // ---------------------------------------------------------------- what the person chose

    /** The soft music before the alarm, and which recordings it is made of. */
    fun softOn(ctx: Context) = Choices.on(ctx, "soft")
    fun softSet(ctx: Context) = SoftSet.of(Choices.text(ctx, "softset"))

    /** The volume of the pre-alarm music, 1 to 8, as it is now. [own]: set by hand, so nothing changes it any more. */
    fun volume(ctx: Context) = learning(ctx).ears.at
    fun ownVolume(ctx: Context) = prefs(ctx).getString("earsauto", "")!!.isNotEmpty()

    /** Sets the volume by hand. 0 gives it back to the app, which goes on from what it had found before. */
    fun setVolume(ctx: Context, v: Int) {
        val l = learning(ctx)
        val auto = prefs(ctx).getString("earsauto", "")!!
        val old = auto.split(',').takeIf { it.size == 2 }?.let { Ears(it[0].toInt(), it[1].toInt()) } ?: l.ears
        val e = prefs(ctx).edit().putString("hear", "")
        if (v <= 0) e.putString("earsauto", "").putString("learned", Mornings.encode(l.copy(ears = old)))
        else e.putString("earsauto", "${old.missed},${old.heard}").putString("learned", Mornings.encode(l.copy(ears = Ears.fixed(v))))
        e.apply()
    }

    /** Lines are read aloud before the push-ups. Off until somebody switches it on; the texts of older versions count as on. */
    fun reads(ctx: Context) = Choices.text(ctx, "readtext").let { it.isNotEmpty() && it != "off" }
    fun game(ctx: Context) = Choices.on(ctx, "game")

    /** The minute of the day at which the first block of the plan begins. */
    suspend fun first(ctx: Context, wake: Int): Int =
        com.riziuzi.bamboo.plan.DayPlan.real(ctx, BambooDb.get(ctx).dao().plan()).filter { it.blockType == BlockType.FOCUS.name && it.runsOn(java.time.LocalDate.now()) && it.startMinute >= wake }.minOfOrNull { it.startMinute } ?: (wake + 120)

    /** The end of the night that runs from [startedAt] to [wakeAt]. A nap keeps the alarm exactly as it always was. */
    fun night(ctx: Context, startedAt: Long, wakeAt: Long, nap: Boolean): Night {
        val push = WakePushups.now(ctx)
        val at = Instant.ofEpochMilli(wakeAt).atZone(ZoneId.systemDefault())
        if (nap) return Night(0, 0, 3.0, 0.0, push, false, false)
        val l = learning(ctx)
        val sleep = (wakeAt - startedAt) / 3_600_000.0
        val t = MornEq.tonight(l.x[at.dayOfWeek.value - 1], sleep, Mornings.usual(all(ctx)) ?: sleep, l.ears.at, push)
        val soft = wakeAt - t.music * 60_000L
        // Less than an hour of sleep before the music makes no sense. A volume set by hand stays as it is, also after a short night.
        return Night(if (softOn(ctx) && soft - startedAt > 3_600_000L) soft else 0, if (ownVolume(ctx)) l.ears.at else t.loud, t.rise, t.pull, t.push, t.short, off(ctx).silent(at.toLocalDate()))
    }

    /** The person is up: the morning is kept, and the numbers learn from it. [touched]: the phone was in the hand while the music played, so it was surely heard. */
    fun log(ctx: Context, p: Past, first: Int, touched: Boolean = true) {
        val l = (all(ctx).filter { it.day != p.day } + p).takeLast(Mornings.KEEP)
        val was = learning(ctx)
        val ask = if (Mornings.asks(was.ears, p, touched)) "${p.day},${was.ears.missed},${was.ears.heard}" else ""
        prefs(ctx).edit().putString("all", Mornings.encode(l)).putString("learned", Mornings.encode(Mornings.after(was, l, p, first))).putString("hear", ask).apply()
    }

    /** "Did you hear the soft music?" waits for an answer: only on the same day, and only while the loudness is not found yet. */
    fun asks(ctx: Context, today: LocalDate = LocalDate.now()) = prefs(ctx).getString("hear", "")!!.startsWith("$today,")

    /** The answer. It takes the place of what the app had guessed. */
    fun heard(ctx: Context, yes: Boolean) {
        val f = prefs(ctx).getString("hear", "")!!.split(',').takeIf { it.size == 3 } ?: return
        val l = all(ctx).map { if (it.day.toString() == f[0]) it.copy(heard = yes) else it }
        val p = l.firstOrNull { it.day.toString() == f[0] }
        val e = prefs(ctx).edit().putString("hear", "")
        if (p != null) e.putString("all", Mornings.encode(l)).putString("learned", Mornings.encode(learning(ctx).copy(ears = Ears(f[1].toInt(), f[2].toInt()).learn(p.loud, yes))))
        e.apply()
    }
}
