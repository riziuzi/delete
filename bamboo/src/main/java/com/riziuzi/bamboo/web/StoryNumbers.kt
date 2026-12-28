package com.riziuzi.bamboo.web

import com.riziuzi.bamboo.core.Analytics
import com.riziuzi.bamboo.core.BlockStatus
import com.riziuzi.bamboo.core.ExamHours
import com.riziuzi.bamboo.core.Stamina
import com.riziuzi.bamboo.core.Worked
import com.riziuzi.bamboo.data.BlockRow
import com.riziuzi.bamboo.phone.Touches
import java.time.LocalDate
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * The numbers the friends tell their stories with. Everything comes from what this phone has measured; what it could
 * not measure is left out of the map, and then nobody tells that story. The words are written by the screens.
 */
internal object StoryNumbers {
    /** What the records do not hold: pick-ups, photos, the exam, and the free time a day of rest gave. */
    class Extra(
        val touches: List<Touches.Touch> = emptyList(),
        /** When this phone began to count pick-ups (0: not yet). */
        val since: Long = 0L,
        val photos: Int = 0,
        val examName: String = "",
        val exam: LocalDate? = null,
        val examFrom: LocalDate? = null,
        /** The subjects the student still has. */
        val subjects: Set<String> = emptySet(),
        val coinsNow: Int = 0,
        /** The way out of a block that was seen most often: the first app, and the one it ended in. */
        val door: Pair<String, String>? = null,
        /** The short videos Kuro counted, by day. */
        val videos: Map<LocalDate, com.riziuzi.bamboo.phone.Videos.Day> = emptyMap(),
        /** The hours each subject needs for the exam, and the hours done since the first day. */
        val need: Map<String, Int> = emptyMap(),
        val ever: Map<String, Float> = emptyMap(),
        /** The steps of every day; empty when nobody asked to count them. */
        val steps: Map<LocalDate, Int> = emptyMap(),
    )

    private const val MIN = 60_000L
    private val LETTER = listOf("M", "T", "W", "T", "F", "S", "S")

    internal fun ran(b: BlockRow): Int = (((b.endedAtUtc ?: b.startedAtUtc) - b.startedAtUtc) / MIN).toInt().coerceAtLeast(0)

    /** The minutes somebody really worked in [b]. */
    fun worked(b: BlockRow): Int = Worked.minutes(b)

    private fun Analytics.Input.ended(d: LocalDate): List<BlockRow> = focus.filter {
        dayOf(it.startedAtUtc) == d && it.endedAtUtc != null && it.endReason != "BLOCK_RUNNING" && it.status != BlockStatus.MISSED.name && it.status != BlockStatus.IN_PROGRESS.name
    }.sortedBy { it.startedAtUtc }

    private fun finished(b: BlockRow) = b.status == BlockStatus.COMPLETED.name || b.completedSessions > 0
    private fun Analytics.Input.light(d: LocalDate) = ended(d).any(::finished)

    /** Broken off by the student, or by silence at a check-in. What Android stopped is nobody's fault and does not count. */
    private fun broke(b: BlockRow) = b.status != BlockStatus.COMPLETED.name && (b.endReason == "STOPPED_BY_STUDENT" || b.endReason == "NO_VOICE_REPLY")

    private fun date(d: LocalDate) = "${d.dayOfMonth} ${d.month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)}"
    private fun span(m: Int) = Coaches.span(m)
    private fun hour12(v: Int) = if (v % 12 == 0) 12 else v % 12
    private fun half(v: Int) = if (v % 24 < 12) "am" else "pm"
    private fun hours2(a: Int, b: Int) = if (half(a) == half(b)) "${hour12(a)} to ${hour12(b)} ${half(b)}" else "${hour12(a)} ${half(a)} to ${hour12(b)} ${half(b)}"
    private fun List<Int>.mean() = if (isEmpty()) 0 else average().roundToInt()

    // ------------------------------------------------------------------ pieces that both parts read

    class Stairs(val before: List<Int>, val after: Int, val rest: Int)

    /** The break that helped the most today: the block after it held longer than the one before it. */
    fun stairs(i: Analytics.Input, d: LocalDate): Stairs? {
        val l = i.ended(d).filter { worked(it) >= 5 }
        return (1 until l.size).mapNotNull { j ->
            val rest = ((l[j].startedAtUtc - l[j - 1].endedAtUtc!!) / MIN).toInt()
            val gain = worked(l[j]) - worked(l[j - 1])
            if (rest in 5..180 && gain >= 5) gain to Stairs(l.take(j).map(::worked), worked(l[j]), rest) else null
        }.maxByOrNull { it.first }?.second
    }

    class Hard(val shown: List<Int>, val from: Int, val to: Int, val at: Int, val count: Int)

    /** The minute at which blocks break off: ten minutes in which at least four of them ended, and half of all. */
    fun hard(i: Analytics.Input, today: LocalDate): Hard? {
        val all = i.focus.filter { broke(it) && it.endedAtUtc != null && !i.dayOf(it.startedAtUtc).isBefore(today.minusDays(27)) }.sortedBy { it.startedAtUtc }.map(::ran).filter { it in 3..120 }
        val a = (0..110 step 5).maxByOrNull { f -> all.count { it in f..f + 10 } * 1000 - f } ?: return null
        val inside = all.filter { it in a..a + 10 }
        if (inside.size < 4 || inside.size * 2 < all.size) return null
        val out = (all - inside.toSet()).takeLast(1)
        val mid = inside.sorted()[inside.size / 2]
        return Hard(out + inside.sortedByDescending { abs(it - (a + 5)) }.takeLast(5 - out.size), a, a + 10, mid, inside.size)
    }

    /** The two hours in which the most work was done, over four weeks. Null before the third day. */
    fun bestHours(i: Analytics.Input, today: LocalDate): Int? {
        val by = IntArray(25)
        var days = 0
        for (k in 0L..27L) {
            val ss = i.stretchesOn(today.minusDays(k))
            if (ss.isNotEmpty()) days++
            ss.forEach { s -> by[java.time.Instant.ofEpochMilli(s.end - s.minutes * 30_000L).atZone(i.zone).hour] += s.minutes }
        }
        return if (days < 3) null else (5..22).maxBy { by[it] + by[it + 1] }
    }

    private fun night(n: Analytics.Night) = ((n.up - n.bed) * 60).roundToInt()

    /** How much was studied after nights of about the same length. Only lengths that were seen on two days or more. */
    fun afterSleep(i: Analytics.Input, today: LocalDate): List<Pair<String, Int>> {
        val days = (0L..27L).mapNotNull { k -> val d = today.minusDays(k); Analytics.nightBefore(i, d)?.let(::night)?.takeIf { it >= 120 }?.let { it to d } }.filter { it.second != today }
        return listOf("7 h +" to 420..1440, "6 h" to 360..419, "under 6" to 120..359)
            .mapNotNull { (n, r) -> days.filter { it.first in r }.takeIf { it.size >= 2 }?.let { l -> n to l.map { i.minutesOn(it.second) }.mean() } }
    }

    /** Blocks on days with an early rise (up within three minutes of the first ring), and on the others. */
    fun atOnce(i: Analytics.Input, today: LocalDate): Pair<Float, Float>? {
        val m = (1L..42L).mapNotNull { k ->
            val d = today.minusDays(k)
            i.sleeps.filter { i.dayOf(it.endedAtUtc!!) == d && it.endReason == "PUSHUPS_DONE" }.maxByOrNull { it.endedAtUtc!! }?.wakeDelaySeconds?.let { it to i.ended(d).count(::finished) }
        }
        val (a, b) = m.partition { it.first <= 180 }
        return if (a.size < 3 || b.size < 3) null else a.map { it.second }.average().toFloat() to b.map { it.second }.average().toFloat()
    }

    class Forget(val name: String, val days: Int, val at: List<Float>, val labels: List<String>)

    /** The subject that was left alone for the longest time (three days to six weeks), with the days it was studied on. */
    fun forget(i: Analytics.Input, today: LocalDate, subjects: Set<String>): Forget? {
        val by = HashMap<String, MutableSet<LocalDate>>()
        i.sessions.forEach { s -> s.subjectTag?.takeIf { it in subjects }?.let { by.getOrPut(it) { mutableSetOf() } += i.dayOf(s.completedAtUtc - MIN) } }
        val (n, dates) = by.entries.map { it.key to it.value.sorted() }.filter { ChronoUnit.DAYS.between(it.second.last(), today) in 3..42 }.minByOrNull { it.second.last() } ?: return null
        // Days that follow each other are one time, not two.
        val times = dates.filterIndexed { k, d -> k == 0 || dates[k - 1] != d.minusDays(1) }.takeLast(3)
        val all = ChronoUnit.DAYS.between(times.first(), today).toFloat()
        return Forget(n, ChronoUnit.DAYS.between(dates.last(), today).toInt(), times.map { ChronoUnit.DAYS.between(it, today).let { d -> 1f - d / all } }, times.map(::date))
    }

    /** The days on which somebody came back after at least one empty day, and how small that first block was. */
    private fun comebacks(i: Analytics.Input, today: LocalDate, art: (BlockRow) -> String): List<List<Any>> {
        val lit = (0L..56L).map { today.minusDays(it) }.filter { i.light(it) }.toSortedSet()
        return lit.filter { d -> d.minusDays(1) !in lit && d != lit.first() }.map { d -> i.ended(d).first(::finished).let { listOf(date(d), worked(it), art(it)) } }.takeLast(3)
    }

    /** Pick-ups inside the blocks of [d]; null when none was counted that day. */
    fun picks(i: Analytics.Input, x: Extra, d: LocalDate): Int? {
        if (x.since == 0L) return null
        val l = i.ended(d).filter { it.startedAtUtc >= x.since - MIN }
        return if (l.isEmpty()) null else l.sumOf { b -> Touches.between(x.touches, b.startedAtUtc, b.endedAtUtc!!).size }
    }

    // ------------------------------------------------------------------ the stories

    fun story(i: Analytics.Input, x: Extra, art: (BlockRow) -> String, name: (BlockRow) -> String): Map<String, Any?> {
        val today = i.dayOf(i.now)
        val week = (6L downTo 0L).map { today.minusDays(it) }
        // Blocks without a gap between them are one session, the same as in "Longest study session today".
        val shown = Worked.sittings(i.ended(today)).filter { it.minutes >= 5 }.sortedByDescending { it.minutes }.take(7).sortedBy { it.from }
        val last = i.focus.filter { it.endedAtUtc != null && it.endReason != "BLOCK_RUNNING" && it.status != BlockStatus.IN_PROGRESS.name && it.status != BlockStatus.MISSED.name }.maxByOrNull { it.endedAtUtc!! }
        val hard = hard(i, today)
        val up = atOnce(i, today)
        return buildMap {
            put("day", shown.map { mapOf("m" to it.minutes, "art" to art(it.blocks.first()), "n" to name(it.blocks.first())) })
            Worked.longest(i.ended(today.minusDays(1))).takeIf { it >= 5 }?.let { put("long", it) }
            put("picks", mapOf("t" to picks(i, x, today), "y" to picks(i, x, today.minusDays(1))))
            stairs(i, today)?.let { put("stairs", mapOf("b" to it.before, "a" to it.after, "r" to it.rest)) }
            put("week", week.map { d -> val b = i.ended(d).filter(::finished).maxByOrNull(::worked); mapOf("l" to LETTER[d.dayOfWeek.value - 1], "on" to if (b == null) 0 else 1, "p" to b?.plant) })
            if (last != null) put("last", mapOf("id" to last.clientEventId, "n" to name(last), "min" to worked(last), "of" to last.plannedMinutes, "end" to last.endedAtUtc, "ok" to finished(last), "broke" to (broke(last) && worked(last) >= 3)))
            hard?.let { put("hard", mapOf("m" to it.shown, "a" to it.from, "b" to it.to, "at" to it.at, "n" to it.count, "max" to if (maxOf(it.to, it.shown.max()) <= 60) 60 else 120)) }
            // The seven days up to yesterday: a dark one at the end means that yesterday was empty.
            put("before", (7L downTo 1L).map { if (i.light(today.minusDays(it))) 1 else 0 })
            put("came", comebacks(i, today, art))
            bestHours(i, today)?.let { put("best", mapOf("a" to it, "b" to it + 2)) }
            put("sleep", afterSleep(i, today).map { listOf(it.first, it.second, span(it.second)) })
            up?.let { (a, b) -> if ((a - b).roundToInt() >= 1) put("up", (a - b).roundToInt().coerceAtMost(3)) }
            forget(i, today, x.subjects)?.let { put("forget", mapOf("n" to it.name, "days" to it.days, "t" to it.at, "l" to it.labels)) }
            exam(x, today)?.let { (days, k) -> put("exam", mapOf("n" to x.examName, "days" to days, "k" to k, "date" to x.exam.toString(), "reach" to way(i, x, today)?.let { l -> listOf(share(l), share(way(i, x, today, 15f)!!), (l.sumOf { it.done.toDouble() } / l.sumOf { it.need } * 100).roundToInt()) })) }
            x.door?.let { put("door", listOf(it.first, it.second)) }
        }
    }

    /** Days that are left, and the share of the way that lies behind. Null without a date, and on the day after. */
    fun exam(x: Extra, today: LocalDate): Pair<Int, Float>? {
        val to = x.exam ?: return null
        val left = ChronoUnit.DAYS.between(today, to).toInt()
        if (left < 0) return null
        val all = ChronoUnit.DAYS.between(x.examFrom ?: today, to).coerceAtLeast(1)
        return left to (1f - left / all.toFloat()).coerceIn(0f, 1f)
    }

    /**
     * What every subject will have on the day of the exam, if the student goes on like in the last four weeks. [more]: minutes
     * a day on top, for the subjects that need them most. Null without an exam, without known hours, and in the first week.
     */
    private fun way(i: Analytics.Input, x: Extra, today: LocalDate, more: Float = 0f): List<ExamHours.Way>? {
        val left = exam(x, today)?.first?.takeIf { it > 0 } ?: return null
        if (x.need.isEmpty()) return null
        val from = i.sessions.minOfOrNull { it.completedAtUtc }?.let { i.dayOf(it) } ?: return null
        val days = (ChronoUnit.DAYS.between(from, today).toInt() + 1).coerceAtMost(28)
        if (days < 7) return null
        val start = today.minusDays(days - 1L)
        val week = i.sessions.filter { it.subjectTag != null && !i.dayOf(it.completedAtUtc).isBefore(start) }.groupingBy { it.subjectTag!!.trim() }.eachCount().mapValues { (_, n) -> n / 2f / days * 7f }
        val l = ExamHours.way(x.need, x.ever, week, left)
        if (more <= 0f) return l
        var rest = more / 60f * left
        return l.map { w -> val add = minOf(rest, w.short); rest -= add; w.copy(reach = w.reach + add) }
    }
    private fun share(l: List<ExamHours.Way>): Int = (l.sumOf { it.reach.toDouble() } / l.sumOf { it.need } * 100).roundToInt().coerceIn(0, 100)

    // ------------------------------------------------------------------ the numbers behind "More from"

    private fun card(n: String, vararg p: Pair<String, Any?>, q: String? = null, h: String? = null): Map<String, Any?> = buildMap { put("n", n); put("p", mapOf(*p)); q?.let { put("q", it) }; h?.let { put("h", it) } }

    /** A paper of most big exams takes three hours. */
    private const val PAPER = 180
    private fun hours(m: Int): Float = (m / 6f).roundToInt() / 10f

    /** Up to four subjects of the plan, the biggest first: name, hours done, hours planned. */
    fun bySubject(plans: List<com.riziuzi.bamboo.data.PlanItem>, done: List<Analytics.Stretch>): List<List<Any>> =
        plans.filter { !it.subject.isNullOrBlank() }.groupBy { it.subject!!.trim() }.mapValues { (_, l) -> l.sumOf { it.minutes } }.entries.sortedByDescending { it.value }.take(4)
            .map { (n, m) -> listOf(n, hours(done.filter { it.subject?.trim().equals(n, ignoreCase = true) }.sumOf { it.minutes }), hours(m)) }

    /** "friend-number" to what its card shows. The pictures are those of kpi.js. */
    fun kpi(i: Analytics.Input, x: Extra): Map<String, Map<String, Any?>> {
        val today = i.dayOf(i.now)
        val week = (6L downTo 0L).map { today.minusDays(it) }
        val letters = week.map { LETTER[it.dayOfWeek.value - 1] }
        val month = (27L downTo 0L).map { today.minusDays(it) }
        val out = LinkedHashMap<String, Map<String, Any?>>()

        // Kon: the work itself
        val lastDay = month.lastOrNull { d -> Worked.longest(i.ended(d)) >= 5 }
        lastDay?.let { d ->
            val v = Worked.sittings(i.ended(d)).map { it.minutes }.filter { it >= 5 }.takeLast(7)
            out["kon-stop"] = card(span(v.max()), "k" to "path", "v" to v, "hi" to v.indexOf(v.max()), q = if (d == today) "Longest study session today" else "Longest study session on ${date(d)}")
        }
        bestHours(i, today)?.let { out["kon-hours"] = card(hours2(it, it + 2), "k" to "clock", "a" to it % 12, "b" to it % 12 + 2) }
        val past = (1L..7L).map { today.minusDays(it) }
        val plans = past.flatMap { d -> i.plan.filter { it.blockType == com.riziuzi.bamboo.core.BlockType.FOCUS.name && it.runsOn(d) && !com.riziuzi.bamboo.plan.DayPlan.untouched(it) && it.createdAtUtc <= i.startOf(d) + it.startMinute * MIN } }
        val planned = plans.sumOf { it.minutes }
        val did = past.sumOf { d -> i.ended(d).sumOf(::worked) }
        if (planned >= 60 && did in 1..planned) out["kon-honest"] = card("${(did / 60f).roundToInt()} of ${(planned / 60f).roundToInt()} h", "k" to "subj", "v" to listOf(listOf("All", hours(did), hours(planned))) + bySubject(plans, past.flatMap { i.stretchesOn(it) }), q = "Planned study hours completed, last 7 days")
        exam(x, today)?.let { (days, k) -> out["kon-exam"] = card(if (days == 1) "1 day" else "$days days", "k" to "ring", "p" to k, "l" to "pct", q = if (x.examName.isBlank()) "Time until your exam" else "Time until ${x.examName}", h = "Ring: preparation time already used.") }
        way(i, x, today)?.let { l ->
            val left = exam(x, today)!!.first
            val worst = l.first().takeIf { it.short >= 1f }
            val first = l.filter { it.short < 1f && it.done < it.need }.maxByOrNull { it.need }
            fun row(n: String, a: Float, b: Float, c: Float) = listOf(n, a.roundToInt(), b.roundToInt(), c.roundToInt())
            val all = row("All", l.sumOf { it.done.toDouble() }.toFloat(), l.sumOf { it.need }.toFloat(), l.sumOf { it.reach.toDouble() }.toFloat())
            out["kon-exam"] = card("${all[3]} of ${all[2]} h", "k" to "subj", "f" to 1, "v" to listOf(all) + l.take(4).map { row(it.subject, it.done, it.need.toFloat(), it.reach) }, q = "Projected study hours by exam day",
                h = listOfNotNull(
                    if (worst != null) "${worst.subject}: ${worst.short.roundToInt()} h short. Add ${ExamHours.more(worst.short, left)} min on 4 days a week." else "All subjects reach their hours.",
                    "Dark: completed. Light: projected from the last 4 weeks.").joinToString(" "))
        }
        val since = x.subjects.mapNotNull { s -> i.sessions.filter { it.subjectTag == s }.maxOfOrNull { it.completedAtUtc }?.let { s to ChronoUnit.DAYS.between(i.dayOf(it), today).toInt() } }.sortedByDescending { it.second }.take(3)
        if (since.size >= 2 && since[0].second >= 2) out["kon-away"] = card(since[0].first, "k" to "rows", "v" to since.map { listOf(it.first, it.second) }, q = "Not studied for ${since[0].second} days")
        val lens = month.flatMap { i.ended(it) }.map(::worked).filter { it >= 5 }
        if (lens.size >= 5) {
            val edge = listOf(15, 30, 60, 90, 120, 999)
            val v = edge.mapIndexed { k, e -> lens.count { it <= e && it > (edge.getOrNull(k - 1) ?: 0) } }
            val hi = v.indexOf(v.max())
            // The lengths as bars. Close to an exam the goal is three hours in one piece, and the bar shows the way to it.
            val typical = lens.sorted()[lens.size / 2]
            val paper = Stamina.papers(x.examName)?.one ?: PAPER
            if (x.exam != null && typical < paper && ChronoUnit.DAYS.between(today, x.exam) in 0..60) out["kon-last"] = card(span(typical), "k" to "goal", "v" to typical, "g" to paper, "l" to span(typical), "r" to span(paper), h = "One exam paper takes ${span(paper)}. Increase your session length every week.")
            else out["kon-last"] = card(if (hi == 5) "over 2 h" else span(edge[hi]), "k" to "bars", "v" to v, "hi" to hi, "l" to listOf("15", "30", "1h", "90", "2h", "+"))
        }

        // Fuku: the nights
        val nights = week.mapNotNull { Analytics.nightBefore(i, it) }.filter { night(it) >= 120 }
        if (nights.size >= 3) {
            val v = nights.map { n -> listOf(((n.bed - 20f) / 16f).coerceIn(0f, .95f), ((n.up - 20f) / 16f).coerceIn(.05f, 1f)) }
            out["fuku-sleep"] = card(span(nights.map(::night).mean()), "k" to "nights", "v" to v, "hi" to v.lastIndex)
            val bed = nights.map { (it.bed * 60).roundToInt() }
            out["fuku-moves"] = card(span(bed.max() - bed.min()), "k" to "line", "v" to bed)
            i.plan.firstOrNull { it.blockType != com.riziuzi.bamboo.core.BlockType.FOCUS.name && !it.nap }?.minutes?.let { want ->
                val short = nights.sumOf { (want - night(it)).coerceAtLeast(0) }
                if (short >= 30) out["fuku-debt"] = card(span(short), "k" to "ring", "p" to (1f - short / (want * nights.size).toFloat()).coerceIn(.05f, .98f), "l" to "moon", q = "Missed sleep, last ${nights.size} nights")
            }
        }
        val sleeps = week.mapNotNull { d -> i.sleeps.filter { i.dayOf(it.endedAtUtc!!) == d }.maxByOrNull { it.endedAtUtc!! - it.startedAtUtc } }
        if (sleeps.size >= 3) { val off = sleeps.indices.filter { sleeps[it].lockBreachCount == 0 }; out["fuku-phone"] = card("${off.size} of ${sleeps.size}", "k" to "phones", "n" to sleeps.size, "off" to off) }
        afterSleep(i, today).let { l -> if (l.size >= 2 && l.first().second > l.last().second) out["fuku-after"] = card(span(l.first().second), "k" to "pair", "a" to l.first().second, "b" to l.last().second, "la" to l.first().first, "lb" to l.last().first, q = "Average study time after long sleep", h = "After short sleep: ${span(l.last().second)}.") }

        // Toki: the mornings
        val ups = month.mapNotNull { d -> i.sleeps.filter { i.dayOf(it.endedAtUtc!!) == d && it.endReason == "PUSHUPS_DONE" }.maxByOrNull { it.endedAtUtc!! }?.wakeDelaySeconds }.takeLast(7)
        if (ups.size >= 3) {
            val mid = ups.sorted()[ups.size / 2]
            out["toki-up"] = card(if (mid < 60) "$mid sec" else "${(mid / 60f).roundToInt()} min", "k" to "line", "v" to ups)
            out["toki-time"] = card("${ups.count { it <= 300 }} of ${ups.size}", "k" to "suns", "v" to ups.map { if (it <= 300) 1 else 0 })
        }
        atOnce(i, today)?.let { (a, b) -> val n = (a - b).roundToInt(); if (n >= 1) out["toki-brings"] = card(if (n == 1) "+1 block" else "+$n blocks", "k" to "pair", "a" to a, "b" to b, "la" to "on time", "lb" to "late") }
        if (x.photos > 0) out["toki-photo"] = card("${x.photos}", "k" to "sky")

        // Yuzu: the breaks
        (month.reversed().firstNotNullOfOrNull { stairs(i, it) })?.let { s -> val v = (s.before + s.after).takeLast(5); out["yuzu-gives"] = card("+${s.after - s.before.last()} min", "k" to "bars", "v" to v, "hi" to v.lastIndex, "l" to v.indices.map { "${it + 1}" }) }
        val pairs = month.flatMap { d -> i.ended(d).let { l -> (1 until l.size).map { j -> ((l[j].startedAtUtc - l[j - 1].endedAtUtc!!) / MIN).toInt() to worked(l[j]) } } }.filter { it.first >= 0 }
        val rest = listOf("under 10 min" to 0..9, "10 to 30 min" to 10..30, "30 to 60 min" to 31..60, "over an hour" to 61..1440).map { (n, r) -> n to pairs.filter { it.first in r }.map { it.second } }
        if (rest.count { it.second.size >= 2 } >= 2) { val v = rest.map { if (it.second.size >= 2) it.second.mean() else 0 }; val hi = v.indexOf(v.max()); out["yuzu-long"] = card(rest[hi].first, "k" to "bars", "v" to v, "hi" to hi, "l" to listOf("5", "20", "45", "60+")) }
        val nth = (0..6).map { k -> month.mapNotNull { d -> i.ended(d).filter { worked(it) >= 5 }.getOrNull(k)?.let(::worked) } }.takeWhile { it.size >= 2 }.map { it.mean() }
        if (nth.size >= 3) { val fall = (1 until nth.size).firstOrNull { nth[it] < nth[it - 1] * .75f }; if (fall != null) out["yuzu-tired"] = card(if (fall == 1) "1 block" else "$fall blocks", "k" to "line", "v" to nth, "hi" to fall - 1) }
        // Study stamina: how long a day can be, and what this week should add for the exam.
        fun stamina(back: Long) = Stamina.now((13L downTo 0L).map { k -> i.ended(today.minusDays(k + back)).map(::worked).filter { it >= 5 } })
        stamina(0)?.let { s ->
            val was = stamina(14)?.let { "Two weeks ago: ${span(it)}." }
            val left = x.exam?.let { ChronoUnit.DAYS.between(today, it).toInt() }?.takeIf { it >= 0 }
            val p = Stamina.papers(x.examName)
            out["yuzu-stamina"] = if (left != null && p != null && s < p.day) {
                val g = Stamina.goal(s, p.day, left)
                card(span(s), "k" to "goal", "v" to s, "m" to g, "g" to p.day, "l" to span(s), "ml" to "this week ${span(g)}", "r" to span(p.day), h = "Goal this week: ${span(g)}. On exam day (${p.name}) you write for ${span(p.day)}.")
            } else card(span(s), "k" to "bars", "v" to (3L downTo 0L).map { stamina(it * 7) ?: 0 }, "hi" to 3, "l" to listOf("-3", "-2", "-1", "now"), h = listOfNotNull("Study time per day before you get tired.", was).joinToString(" "))
        }
        val lit = month.filter { i.light(it) }.toSet()
        val (after, not) = month.drop(1).filter { it in lit && it != today }.partition { it.minusDays(1) !in lit }
        fun count(l: List<LocalDate>) = l.map { d -> i.ended(d).count(::finished) }.average().toFloat()
        if (after.size >= 2 && not.size >= 2 && (count(after) - count(not)).roundToInt() >= 1) { val n = (count(after) - count(not)).roundToInt(); out["yuzu-free"] = card(if (n == 1) "+1 block" else "+$n blocks", "k" to "pair", "a" to count(after), "b" to count(not), "la" to "after", "lb" to "other") }

        // Yuzu: the steps
        x.steps[today]?.let { n -> val v = week.map { d -> x.steps[d] ?: 0 }; out["yuzu-steps"] = card("%,d".format(Locale.ENGLISH, n), "k" to "steps", "v" to v, "hi" to v.lastIndex, "l" to letters, q = "Steps today",
            h = listOfNotNull(x.steps[today.minusDays(1)]?.let { "Yesterday: %,d.".format(Locale.ENGLISH, it) }).joinToString(" ")) }

        // Kuro: the phone
        val picks = week.map { picks(i, x, it) }
        if (picks.any { it != null }) { val n = picks.last() ?: picks.last { it != null }!!; out["kuro-reach"] = card("$n", "k" to "bars", "v" to picks.map { it ?: 0 }, "hi" to picks.indexOfLast { it != null }, "l" to letters, q = if (picks.last() != null) "Phone unlocks while studying today" else "Phone unlocks when you last studied") }
        hard(i, today)?.let { out["kuro-minute"] = card("${it.at} min", "k" to "strip", "v" to it.shown, "a" to it.from, "b" to it.to) }
        x.door?.let { out["kuro-door"] = card(it.first, "k" to "chain", "a" to it.first, "b" to it.second, q = "App opened most often before ${it.second}") }

        x.videos[today]?.takeIf { it.n > 0 }?.let { val v = week.map { d -> x.videos[d]?.n ?: 0 }; out["kuro-scroll"] = card("${it.n}", "k" to "bars", "v" to v, "hi" to v.lastIndex, "l" to letters, q = "Short videos watched today") }
        x.videos[today]?.takeIf { it.asked > 0 }?.let { out["kuro-left"] = card("${it.stopped} of ${it.asked}", "k" to "phones", "n" to it.asked.coerceAtMost(14), "off" to (0 until it.stopped.coerceAtMost(14)).toList(), q = "Videos closed after a reminder") }
        com.riziuzi.bamboo.phone.Videos.won(x.videos, today)?.let { (m, p) -> out["kuro-won"] = card(span(m), "k" to "ring", "p" to p, "l" to "coin", "gold" to 1, q = "Less video time yesterday than your weekly average", h = "Compared with the week before.") }

        // Poko: what grows
        val coins = week.map { d -> i.sessionsOn(d).sumOf { it.coinsAwarded } }
        if (coins.any { it > 0 }) out["poko-coins"] = card("%,d".format(Locale.ENGLISH, x.coinsNow), "k" to "coins", "v" to coins, "l" to week.map { LETTER[it.dayOfWeek.value - 1] })

        // Pan: still on the way
        val lights = week.map { if (it in lit) 1 else 0 }
        if (lights.any { it == 1 }) out["pan-light"] = card("${lights.sum()} of 7", "k" to "lan", "v" to lights)
        val all = (0L..70L).map { today.minusDays(it) }.filter { i.light(it) }.sorted()
        val gaps = all.zipWithNext { a, b -> ChronoUnit.DAYS.between(a, b).toInt() - 1 to b }.filter { it.first in 1..30 }.takeLast(3)
        if (gaps.isNotEmpty()) { val n = gaps.last().first; out["pan-again"] = card(if (n == 1) "1 day" else "$n days", "k" to "bars", "v" to gaps.map { it.first }, "hi" to gaps.lastIndex, "l" to gaps.map { date(it.second) }, q = "Days without study before your last restart") }
        val monday = Analytics.mondayOf(today)
        val weeks = (4L downTo 0L).map { w -> val m = monday.minusWeeks(w); m to (0L..6L).sumOf { i.minutesOn(m.plusDays(it)) } }.dropWhile { it.second == 0 }
        if (weeks.size >= 2) { val v = weeks.map { it.second }; val hi = v.indexOf(v.max()); out["pan-best"] = card(span(v.max()), "k" to "bars", "v" to v, "hi" to hi, "l" to weeks.map { "${it.first.dayOfMonth}" }, q = "Best week so far, from ${date(weeks[hi].first)}") }

        // Everybody
        val w7 = week.map { i.minutesOn(it) }
        if (w7.sum() > 0) out["all-week"] = card(span(w7.sum()), "k" to "bars", "v" to w7, "hi" to w7.indexOf(w7.max()), "l" to letters, q = "Study time in the last 7 days")
        val before = (13L downTo 7L).sumOf { i.minutesOn(today.minusDays(it + 21)) }
        if (before > 0 && w7.sum() > before) out["all-month"] = card("+${span(w7.sum() - before)}", "k" to "pair", "a" to before, "b" to w7.sum(), "la" to "month ago", "lb" to "now", "hb" to 1)
        return out
    }
}
