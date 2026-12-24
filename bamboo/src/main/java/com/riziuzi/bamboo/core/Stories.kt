package com.riziuzi.bamboo.core

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.Year
import java.time.YearMonth

/**
 * Round 15 (your picks on the stories page): the four stories and the cards each one plays.
 *
 * - Day, at bedtime: one card, tonight (the hours, the half hours, the coins).
 * - Week, Sunday at 6 pm: the week against the last, your best hours, what you said most, one change to try, the days
 *   you came, where the hours went, and a photo a day.
 * - Month, on the 1st: the month with its calendar, best hours, words and one change, your best week, where the hours
 *   went, how much your bamboo grew, your mornings (with Morning photo on), and the month at the desk.
 * - Year, on 1 January: the year month by month, every day of it, your best month and longest run, where the hours
 *   went, a photo a month, your first and last words, and your bamboo then and now.
 *
 * A card with nothing to say (no photos, no words, under an hour of focus for the best hours) is left out.
 */
object Stories {
    enum class Cadence { DAY, WEEK, MONTH, YEAR }

    sealed interface Card {
        /** The day: its minutes, its half hours (6 am to midnight), the coins and the half hours left unanswered. */
        data class Tonight(val minutes: Int, val strip: List<Analytics.Cell>, val coins: Int, val missed: Int) : Card
        /** The week, day by day, against the week before. */
        data class WeekTotal(val minutes: List<Int>, val last: List<Int>) : Card
        /** The best two hours (their first hour), the weakest planned hour, and how often the desk saw you at the best. */
        data class Best(val best: Int, val weakest: Int?, val deskShare: Float?) : Card
        data class Words(val words: List<Analytics.Word>) : Card
        data class Change(val weakest: Int, val best: Int?, val subject: String?, val month: Boolean) : Card
        /** Which days of the week had focus, and the run of days in a row up to its end. */
        data class Came(val on: List<Boolean>, val run: Int) : Card
        /** Minutes by subject, most first. */
        data class Subjects(val rows: List<Pair<String, Int>>, val cadence: Cadence) : Card
        /** One desk photo a day (the screen picks it); [days] are the days that have one. */
        data class Photos(val days: List<LocalDate>, val cadence: Cadence) : Card
        /** The month, day by day, against the month before. */
        data class MonthTotal(val month: YearMonth, val minutes: List<Int>, val lastTotal: Int) : Card
        /** Hours a day in each week of the month, and the best of them. */
        data class BestWeek(val spans: List<Pair<LocalDate, LocalDate>>, val perDay: List<Float>, val best: Int) : Card
        /** Joints the bamboo grew: one for each focus block finished in full, and how many it had before. */
        data class Grew(val joints: Int, val before: Int) : Card
        /** The mornings with a morning photo, and the time each was taken (minutes after midnight). */
        data class Mornings(val days: List<LocalDate>, val minutes: List<Int>) : Card
        data class YearTotal(val year: Int, val months: List<Int>) : Card
        /** Minutes on every day of the year. */
        data class EveryDay(val year: Int, val minutes: List<Int>) : Card
        data class BestMonth(val month: YearMonth, val minutes: Int, val run: Int, val runFrom: LocalDate?, val runTo: LocalDate?) : Card
        /** The first and the last thing you said in the year. */
        data class FirstLast(val first: String, val last: String) : Card
        /** Joints by the end of January, and by the end of the year. */
        data class ThenNow(val then: Int, val now: Int) : Card
        /** Round 16: a story still to come, and when ([Story.readyAt]): the day's after today, the week's on Sunday. */
        data class Coming(val cadence: Cadence) : Card
        /** Round 17: the first day's welcome, before the cards still to come. */
        data object Welcome : Card
    }

    class Story(
        val cadence: Cadence,
        val key: String,
        val from: LocalDate,
        val to: LocalDate,
        /** When it comes (the end of its span); it plays from then on. */
        val readyAt: Long,
        val cards: List<Card>,
    ) {
        val empty get() = cards.isEmpty()
    }

    /** What the photos are, for the cards that show them: days with a desk photo, and morning photos by day. */
    class Photos(val deskDays: Set<LocalDate> = emptySet(), val mornings: Map<LocalDate, Int> = emptyMap())

    /** Bedtime from the plan, in minutes after midnight (10 pm without a night block). */
    fun bedMinute(i: Analytics.Input): Int =
        i.plan.firstOrNull { it.blockType != BlockType.FOCUS.name && !it.nap }?.startMinute ?: (22 * 60)

    fun dayReadyAt(i: Analytics.Input, d: LocalDate): Long {
        val bed = bedMinute(i)
        // A bedtime after midnight belongs to the night after.
        val on = if (bed < 12 * 60) d.plusDays(1) else d
        return on.atStartOfDay(i.zone).plusMinutes(bed.toLong()).toInstant().toEpochMilli()
    }

    fun weekReadyAt(i: Analytics.Input, monday: LocalDate) = Analytics.weekStoryAt(monday, i.zone)
    fun monthReadyAt(i: Analytics.Input, ym: YearMonth) = Analytics.monthStoryAt(ym, i.zone)
    fun yearReadyAt(i: Analytics.Input, y: Int) = LocalDate.of(y + 1, 1, 1).atStartOfDay(i.zone).toInstant().toEpochMilli()

    fun dayKey(d: LocalDate) = "d$d"
    fun yearKey(y: Int) = "y$y"

    private fun minutesOn(i: Analytics.Input, d: LocalDate) = i.sessionsOn(d).sumOf { i.minutes(it) }

    // ------------------------------------------------------------------ the four stories

    fun day(i: Analytics.Input, d: LocalDate): Story {
        val day = Analytics.day(i, d)
        val ss = i.sessionsOn(d)
        val cards = if (day.focusMinutes == 0) emptyList() else listOf(
            Card.Tonight(day.focusMinutes, day.strip, ss.sumOf { it.coinsAwarded }, day.strip.count { it == Analytics.Cell.NO_ANSWER }),
        )
        return Story(Cadence.DAY, dayKey(d), d, d, dayReadyAt(i, d), cards)
    }

    fun week(i: Analytics.Input, monday: LocalDate, photos: Photos = Photos()): Story {
        val days = (0..6).map { monday.plusDays(it.toLong()) }
        val h = Analytics.weekHighlights(i, monday)
        val cards = ArrayList<Card>()
        if (h != null) {
            cards += Card.WeekTotal(h.minutes, h.lastMinutes)
            h.best?.let { cards += Card.Best(it, h.weakest, h.bestDeskShare) }
            if (h.words.isNotEmpty()) cards += Card.Words(h.words)
            h.weakest?.let { cards += Card.Change(it, h.best, h.suggestSubject, month = false) }
            cards += Card.Came(days.map { minutesOn(i, it) > 0 }, runEnding(i, days.last()))
            subjects(i, days).takeIf { it.isNotEmpty() }?.let { cards += Card.Subjects(it, Cadence.WEEK) }
            days.filter { it in photos.deskDays }.takeIf { it.isNotEmpty() }?.let { cards += Card.Photos(it, Cadence.WEEK) }
        }
        return Story(Cadence.WEEK, Analytics.weekKey(monday), days.first(), days.last(), weekReadyAt(i, monday), cards)
    }

    fun month(i: Analytics.Input, ym: YearMonth, photos: Photos = Photos()): Story {
        val days = (1..ym.lengthOfMonth()).map { ym.atDay(it) }
        val h = Analytics.monthHighlights(i, ym)
        val cards = ArrayList<Card>()
        if (h != null) {
            cards += Card.MonthTotal(ym, h.minutes, h.lastTotal)
            h.best?.let { cards += Card.Best(it, h.weakest, h.bestDeskShare) }
            if (h.words.isNotEmpty()) cards += Card.Words(h.words)
            h.weakest?.let { cards += Card.Change(it, h.best, h.suggestSubject, month = true) }
            bestWeek(i, ym)?.let { cards += it }
            subjects(i, days).takeIf { it.isNotEmpty() }?.let { cards += Card.Subjects(it, Cadence.MONTH) }
            cards += Card.Grew(joints(i, days.first(), days.last()), joints(i, null, days.first().minusDays(1)))
            days.filter { it in photos.mornings }.takeIf { it.isNotEmpty() }?.let { m -> cards += Card.Mornings(m, m.map { photos.mornings.getValue(it) }) }
            days.filter { it in photos.deskDays }.takeIf { it.isNotEmpty() }?.let { cards += Card.Photos(it, Cadence.MONTH) }
        }
        return Story(Cadence.MONTH, Analytics.monthKey(ym), days.first(), days.last(), monthReadyAt(i, ym), cards)
    }

    fun year(i: Analytics.Input, y: Int, photos: Photos = Photos()): Story {
        val first = LocalDate.of(y, 1, 1)
        val days = (0 until Year.of(y).length()).map { first.plusDays(it.toLong()) }
        val each = days.map { minutesOn(i, it) }
        val cards = ArrayList<Card>()
        if (each.sum() > 0) {
            val months = (1..12).map { m -> days.indices.filter { days[it].monthValue == m }.sumOf { each[it] } }
            cards += Card.YearTotal(y, months)
            cards += Card.EveryDay(y, each)
            val bm = months.indices.maxBy { months[it] }
            val (run, from, to) = longestRun(days, each)
            cards += Card.BestMonth(YearMonth.of(y, bm + 1), months[bm], run, from, to)
            subjects(i, days).takeIf { it.isNotEmpty() }?.let { cards += Card.Subjects(it, Cadence.YEAR) }
            (1..12).filter { m -> photos.deskDays.any { it.year == y && it.monthValue == m } }.takeIf { it.isNotEmpty() }?.let { ms ->
                cards += Card.Photos(ms.mapNotNull { m -> photos.deskDays.filter { it.year == y && it.monthValue == m }.minOrNull() }, Cadence.YEAR)
            }
            val said = i.sessions.filter { i.dayOf(it.completedAtUtc - 60_000L).year == y && !it.heardText.isNullOrBlank() }.sortedBy { it.completedAtUtc }
            if (said.size >= 2) cards += Card.FirstLast(said.first().heardText!!.trim(), said.last().heardText!!.trim())
            cards += Card.ThenNow(joints(i, null, LocalDate.of(y, 1, 31)), joints(i, null, days.last()))
        }
        return Story(Cadence.YEAR, yearKey(y), first, days.last(), yearReadyAt(i, y), cards)
    }

    // ------------------------------------------------------------------ which to show

    /** For each cadence: the latest story that has come (with something in it), and the next one to come. */
    class Shelf(val ready: Story?, val next: Story)

    fun shelf(i: Analytics.Input, c: Cadence, photos: Photos = Photos()): Shelf {
        val today = i.dayOf(i.now)
        fun build(n: Int): Story = when (c) {
            Cadence.DAY -> day(i, today.minusDays(n.toLong()))
            Cadence.WEEK -> week(i, Analytics.mondayOf(today).minusWeeks(n.toLong()), photos)
            Cadence.MONTH -> month(i, YearMonth.from(today).minusMonths(n.toLong()), photos)
            Cadence.YEAR -> year(i, today.year - n, photos)
        }
        val current = build(0)
        val next = if (current.readyAt > i.now) current else build(-1)
        val ready = (0..1).asSequence().map { build(it) }.firstOrNull { it.readyAt <= i.now && !it.empty }
        return Shelf(ready, next)
    }

    /** The story that plays by itself the first time Habit Analytics opens once it has come: the year on 1 January,
     * the month on the 1st, the week from Sunday 6 pm. (The day's never plays by itself.) */
    fun due(i: Analytics.Input, photos: Photos = Photos()): Story? {
        val t = java.time.Instant.ofEpochMilli(i.now).atZone(i.zone)
        val d = t.toLocalDate()
        return when {
            d.dayOfYear == 1 -> year(i, d.year - 1, photos)
            d.dayOfMonth == 1 -> month(i, YearMonth.from(d).minusMonths(1), photos)
            d.dayOfWeek == DayOfWeek.SUNDAY && t.hour >= 18 -> week(i, Analytics.mondayOf(d), photos)
            else -> null
        }?.takeIf { !it.empty }
    }

    // ------------------------------------------------------------------ round 16: one reel

    /** A month's or the year's story still to come shows only this close to it ("not until they are very close"). */
    const val CLOSE_DAYS = 3

    /**
     * Round 16 (your note: tap Stories and the cards play at once, no list in between). Everything, as one reel: the
     * stories that have just come, the biggest first (the year, then the month, the week, the day), then one card for
     * each story still to come that isn't already in it: the day's (after today), the week's (Sunday, in so many days),
     * and the month's and the year's only when they are [CLOSE_DAYS] away. With nothing done yet the reel starts on
     * "your day's story comes tonight". A story counts as just come for its own time: the day's until the next, the
     * week's for a week, the month's for 10 days, the year's for January. Round 17: on [firstDay] (the day Bamboo was
     * installed) a welcome story plays first.
     */
    fun reel(i: Analytics.Input, photos: Photos = Photos(), firstDay: LocalDate? = null): List<Story> {
        val shelves = Cadence.entries.associateWith { shelf(i, it, photos) }
        val fresh = mapOf(Cadence.DAY to 2L, Cadence.WEEK to 7L, Cadence.MONTH to 10L, Cadence.YEAR to 31L)
        val ready = listOf(Cadence.YEAR, Cadence.MONTH, Cadence.WEEK, Cadence.DAY).mapNotNull { c ->
            shelves.getValue(c).ready?.takeIf { i.now - it.readyAt <= fresh.getValue(c) * 86_400_000L }
        }
        val today = i.dayOf(i.now)
        val coming = Cadence.entries.filter { c -> ready.none { it.cadence == c } }.mapNotNull { c ->
            val n = shelves.getValue(c).next
            val days = java.time.temporal.ChronoUnit.DAYS.between(today, i.dayOf(n.readyAt))
            if ((c == Cadence.MONTH || c == Cadence.YEAR) && days > CLOSE_DAYS) null
            else Story(c, "coming-${n.key}", n.from, n.to, n.readyAt, listOf(Card.Coming(c)))
        }
        // Round 17 (your note): on the first day the reel starts with one welcome story.
        val welcome = if (firstDay != null && firstDay == today) listOf(welcome(i, today)) else emptyList()
        return welcome + ready + coming
    }

    /** The first day's welcome story ([WELCOME_KEY]); it counts as come at the start of that day. */
    fun welcome(i: Analytics.Input, day: LocalDate) =
        Story(Cadence.DAY, WELCOME_KEY, day, day, day.atStartOfDay(i.zone).toInstant().toEpochMilli(), listOf(Card.Welcome))

    const val WELCOME_KEY = "welcome"

    // ------------------------------------------------------------------ pieces

    private fun subjects(i: Analytics.Input, days: List<LocalDate>): List<Pair<String, Int>> {
        val set = days.toSet()
        return Analytics.subjects(i, i.sessions.filter { i.dayOf(it.completedAtUtc - 60_000L) in set }).take(4)
    }

    /** Days in a row with focus, ending on [end] (or the day before, if [end] had none yet). */
    fun runEnding(i: Analytics.Input, end: LocalDate): Int {
        var d = if (minutesOn(i, end) > 0) end else end.minusDays(1)
        var n = 0
        while (minutesOn(i, d) > 0 && n < 4000) { n++; d = d.minusDays(1) }
        return n
    }

    private fun longestRun(days: List<LocalDate>, each: List<Int>): Triple<Int, LocalDate?, LocalDate?> {
        var best = 0; var bestEnd = -1; var cur = 0
        each.forEachIndexed { k, m -> cur = if (m > 0) cur + 1 else 0; if (cur > best) { best = cur; bestEnd = k } }
        return if (best == 0) Triple(0, null, null) else Triple(best, days[bestEnd - best + 1], days[bestEnd])
    }

    /** Focus blocks finished in full between [from] (null: ever) and [to]. */
    fun joints(i: Analytics.Input, from: LocalDate?, to: LocalDate): Int =
        i.focus.count { b -> b.status == BlockStatus.COMPLETED.name && i.dayOf(b.startedAtUtc).let { (from == null || it >= from) && it <= to } }

    private fun bestWeek(i: Analytics.Input, ym: YearMonth): Card.BestWeek? {
        val m = Analytics.month(i, ym)
        if (m.weekSpans.isEmpty()) return null
        val per = m.weeks.map { it.second }
        if (per.all { it <= 0f }) return null
        return Card.BestWeek(m.weekSpans, per, per.indices.maxBy { per[it] })
    }
}
