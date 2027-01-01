package com.riziuzi.bamboo.core

import com.riziuzi.bamboo.text.Topics
import com.riziuzi.bamboo.data.BlockRow
import com.riziuzi.bamboo.data.PlanItem
import com.riziuzi.bamboo.data.SessionRow
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.roundToInt
import java.time.ZoneId
import java.time.temporal.IsoFields
import java.time.temporal.TemporalAdjusters

/**
 * Habit Analytics (round 8 plan, closed in round 10): the numbers behind the Day, Week and Month tabs and the
 * Sunday highlights. Pure functions over the rows the app already keeps; the screens only draw what comes back.
 *
 * What was studied comes from [Worked]: each kept check-in with its own length, and the minutes before the student stopped.
 * A night's sleep is a SLEEP_WAKE block: in bed at startedAtUtc, up at endedAtUtc (the last push-up).
 */
object Analytics {

    /** A piece of work that counts, ending at [end]. */
    class Stretch(val end: Long, val minutes: Int, val subject: String?)

    /** One unanswered (or answered No) check-in, from the Night check's list. */
    data class Miss(val fromMs: Long, val toMs: Long, val yes: Boolean)

    /** Everything the tabs read, gathered once. */
    class Input(
        val blocks: List<BlockRow>,
        val sessions: List<SessionRow>,
        val misses: List<Miss>,
        val plan: List<PlanItem>,
        val zone: ZoneId,
        val now: Long,
        /** Which names of subjects count together. In [sessions], [blocks] and [plan] each has the name of its group already. */
        val names: List<com.riziuzi.bamboo.text.SameName.Group> = emptyList(),
    ) {
        internal val byId = blocks.associateBy { it.clientEventId }
        internal val focus = blocks.filter { it.blockType == BlockType.FOCUS.name }
        internal val sleeps = blocks.filter { it.blockType == BlockType.SLEEP_WAKE.name && it.endedAtUtc != null }

        /** A check-in's minutes: the last one of a block can be shorter. 30 if the block is gone. */
        internal fun minutes(s: SessionRow): Int = Worked.minutes(byId[s.blockId], s)

        /** Everything that was studied: the kept check-ins, and the minutes before a student stopped a block. */
        internal val stretches: List<Stretch> by lazy {
            val by = sessions.groupBy { it.blockId }
            sessions.map { Stretch(it.completedAtUtc, minutes(it), it.subjectTag) } + focus.mapNotNull { b ->
                val m = Worked.partMinutes(b)
                if (m <= 0) return@mapNotNull null
                val subject = by[b.clientEventId]?.maxByOrNull { it.sessionIndex }?.subjectTag ?: b.subject ?: (b.planRef ?: b.queueId)?.substringBefore("@")?.let { id -> plan.firstOrNull { it.id == id }?.subject }
                Stretch(b.endedAtUtc!!, m, subject)
            }
        }
        internal fun stretchesOn(d: LocalDate) = stretches.filter { dayOf(it.end - 60_000L) == d }

        /** The minutes studied on [d]. */
        fun minutesOn(d: LocalDate): Int = stretchesOn(d).sumOf { it.minutes }

        internal fun dayOf(ms: Long): LocalDate = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()
        internal fun startOf(d: LocalDate): Long = d.atStartOfDay(zone).toInstant().toEpochMilli()
        internal fun sessionsOn(d: LocalDate) = sessions.filter { dayOf(it.completedAtUtc - 60_000L) == d }
    }

    // ------------------------------------------------------------------ the pieces several tabs share

    /** How a half hour of the day went. */
    enum class Cell { EMPTY, PLANNED, NOT, STUDIED, NO_ANSWER }

    /** ✓ answered, ? said something with no subject, ○ no answer (red in the Night check). */
    data class Answers(val yes: Int, val unsure: Int, val missed: Int) {
        val total get() = yes + unsure + missed
    }

    /** One night: to bed and up as hours after the evening's midnight-minus-24 (22.5 = 10:30 pm, 30.5 = 6:30 am). */
    data class Night(val day: LocalDate, val bed: Float, val up: Float, val bedMs: Long, val upMs: Long, val wakeMinutes: Int?)

    /** The half hours the day strip covers: 6 am to midnight. */
    const val STRIP_FROM = 6 * 60
    const val STRIP_TO = 24 * 60

    /** Words too common to say anything about what was studied (English and Hindi in Latin letters). */
    private val STOP = setOf(
        "the", "and", "for", "with", "that", "this", "was", "were", "are", "you", "your", "have", "has", "had", "but",
        "not", "just", "from", "into", "about", "then", "than", "them", "they", "there", "here", "what", "when", "which",
        "will", "would", "could", "should", "been", "being", "its", "it's", "i'm", "did", "does", "doing", "done", "some",
        "more", "very", "also", "only", "still", "now", "all", "any", "one", "two", "out", "off", "our", "got", "get",
        "yes", "yeah", "okay", "ok", "hmm", "umm", "like", "really", "studying", "study", "studied", "reading", "read",
        "doing", "chapter", "page", "pages", "today", "minute", "minutes", "min", "mins", "hour", "hours", "half", "second", "seconds",
        "three", "four", "five", "six", "seven", "eight", "nine", "ten", "eleven", "twelve", "fifteen", "twenty", "thirty", "forty", "fifty", "sixty",
        "first", "last", "next", "finished", "finish", "complete", "completed", "complete", "started", "start", "stop", "stopped", "session", "block",
        "going", "good", "fine", "well", "little", "much", "many", "about", "through", "after", "before", "again", "same", "topic", "subject", "work",
        "revised", "revising", "solved", "solving", "practised", "practiced", "practising", "memorised", "memorized", "exercise", "exercises", "doubts", "syllabus", "lectures", "halfway",
        "working", "worked", "learn", "learning", "learned", "revise", "revision", "practice", "question", "questions", "test", "testing", "hello",
        "please", "thank", "thanks", "bamboo", "mic", "voice", "check", "right", "left", "yep", "nope", "sure", "know", "think", "thing", "things",
        "something", "nothing", "everything", "because", "while", "over", "under", "ghanta", "ghante", "aadha", "minat", "teen", "char", "paanch",
        "chhe", "saat", "aath", "nau", "das", "pandrah", "bees", "tees", "haan", "accha", "theek", "thoda", "bahut", "phir", "aaj", "kal", "ab",
        "ek", "do", "jo", "yeh", "woh", "tak", "liya", "diya", "kiya", "karna", "karta", "karti", "hua", "hui", "hue", "raho", "rahe",
        "today", "night", "aur", "hai", "hain", "tha", "thi", "kar", "raha", "rahi",
        "main", "mein", "maine", "kya", "nahi", "nahin", "bhi", "toh", "abhi", "kuch", "wala", "wali", "padh", "padha",
        "padhai", "ho", "gaya", "gayi", "the", "ki", "ka", "ke", "ko", "se", "par", "pe",
    )

    fun answers(sessions: List<SessionRow>, misses: List<Miss>): Answers {
        // A half hour that nobody was asked about is no answer, and no missed one either.
        val asked = sessions.filter { it.heardText != null || it.responseLatencyMs != null }
        val yes = asked.count { !it.subjectTag.isNullOrBlank() || it.heardText?.startsWith("✓") == true }
        val unsure = asked.size - yes
        return Answers(yes, unsure, misses.count { !it.yes })
    }

    /** Minutes per subject, most first; sessions with no subject are left out. */
    fun subjects(work: List<Stretch>): List<Pair<String, Int>> =
        work.filter { !it.subject.isNullOrBlank() }.groupBy { it.subject!! }
            .map { (k, v) -> k to v.sumOf { it.minutes } }.sortedByDescending { it.second }

    /** The words heard most at check-ins, each with how often and the subject it was said under most. */
    data class Word(val word: String, val count: Int, val subject: String?)

    fun words(sessions: List<SessionRow>, top: Int = 10): List<Word> {
        val seen = HashMap<String, Int>()
        val subj = HashMap<String, HashMap<String, Int>>()
        sessions.forEach { s ->
            val text = s.heardText ?: return@forEach
            if (text.startsWith("✓")) return@forEach
            text.lowercase().replace('’', '\'').split(Regex("[^\\p{L}']+")).map { it.trim('\'') }
                // Its own subject is known already: only what was said about it is worth showing.
                .filter { it.length >= 4 && it !in STOP && Topics.names(it) && s.subjectTag?.lowercase()?.contains(it) != true }.distinct().forEach { w ->
                    seen[w] = (seen[w] ?: 0) + 1
                    s.subjectTag?.let { t -> subj.getOrPut(w) { HashMap() }.merge(t, 1, Int::plus) }
                }
        }
        return seen.entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key }).take(top)
            .map { Word(it.key, it.value, subj[it.key]?.maxByOrNull { e -> e.value }?.key) }
    }

    /** The night that ended on the morning of [d]: the longest sleep that ended that day, so an afternoon nap never hides it. */
    fun nightBefore(i: Input, d: LocalDate): Night? =
        i.sleeps.filter { i.dayOf(it.endedAtUtc!!) == d }.maxByOrNull { it.endedAtUtc!! - it.startedAtUtc }?.let { night(i, it, d) }

    private fun night(i: Input, b: BlockRow, morning: LocalDate): Night {
        val base = i.startOf(morning) - 24 * 3_600_000L
        fun h(ms: Long) = ((ms - base) / 3_600_000.0).toFloat()
        return Night(morning, h(b.startedAtUtc), h(b.endedAtUtc!!), b.startedAtUtc, b.endedAtUtc, b.wakeDelaySeconds?.let { it / 60 })
    }

    // ------------------------------------------------------------------ Day

    class Day(
        val date: LocalDate,
        val focusMinutes: Int,
        /** Share of sessions the desk camera saw a face in; null with no sessions. */
        val deskShare: Float?,
        val blocks: Int,
        val checkIns: Int,
        val strip: List<Cell>,
        val subjects: List<Pair<String, Int>>,
        val words: List<Word>,
        val answers: Answers,
        val lastNight: Night?,
    ) {
        val empty get() = focusMinutes == 0 && blocks == 0
    }

    fun day(i: Input, d: LocalDate): Day {
        val ss = i.sessionsOn(d)
        val start = i.startOf(d)
        val misses = i.misses.filter { i.dayOf(it.fromMs) == d }
        val blocks = i.focus.filter { i.dayOf(it.startedAtUtc) == d }
        return Day(
            date = d,
            focusMinutes = i.minutesOn(d),
            deskShare = if (ss.isEmpty()) null else ss.count { it.cameraVerified }.toFloat() / ss.size,
            blocks = blocks.size,
            checkIns = ss.size,
            strip = strip(i, d, start, blocks, misses),
            subjects = subjects(i.stretchesOn(d)),
            words = words(ss),
            answers = answers(ss, misses),
            lastNight = nightBefore(i, d),
        )
    }

    private fun strip(i: Input, d: LocalDate, start: Long, blocks: List<BlockRow>, misses: List<Miss>): List<Cell> {
        val nowMin = if (i.dayOf(i.now) == d) ((i.now - start) / 60_000L).toInt() else if (i.now < start) -1 else 24 * 60
        fun min(ms: Long) = ((ms - start) / 60_000L).toInt()
        val studied = i.stretchesOn(d).map { s -> min(s.end).let { (it - s.minutes) to it } }
        val red = misses.filter { !it.yes }.map { min(it.fromMs) to min(it.toMs) }
        val inBlock = blocks.map { b -> min(b.startedAtUtc) to min(b.endedAtUtc ?: i.now) }
        val planned = i.plan.filter { it.blockType == BlockType.FOCUS.name && it.runsOn(d) }.map { it.startMinute to it.startMinute + it.minutes }
        fun overlap(a: Int, b: Int, r: Pair<Int, Int>) = (minOf(b, r.second) - maxOf(a, r.first)).coerceAtLeast(0)
        return (STRIP_FROM until STRIP_TO step 30).map { a ->
            val b = a + 30
            when {
                studied.sumOf { overlap(a, b, it) } >= 10 -> Cell.STUDIED
                red.any { overlap(a, b, it) >= 10 } -> Cell.NO_ANSWER
                a < nowMin && (inBlock.any { overlap(a, b, it) >= 15 } || planned.any { overlap(a, b, it) >= 15 }) -> Cell.NOT
                a >= nowMin && planned.any { overlap(a, b, it) >= 15 } -> Cell.PLANNED
                else -> Cell.EMPTY
            }
        }
    }

    // ------------------------------------------------------------------ Week

    class Week(
        /** The Monday the week starts on. */
        val start: LocalDate,
        val minutes: List<Int>,
        val lastMinutes: List<Int>,
        /** Focus minutes in each hour of each day, 6 am to midnight: [day][hour - 6]. */
        val hours: List<List<Int>>,
        /** The best two hours (start hour) and the weakest planned hour, or null with too little to say. */
        val best: Int?,
        val weakest: Int?,
        val subjects: List<Pair<String, Int>>,
        val nights: List<Night?>,
        val answers: Answers,
        val deskShare: Float?,
        val words: List<Word>,
    ) {
        val total get() = minutes.sum()
        val lastTotal get() = lastMinutes.sum()
        val empty get() = total == 0
        val days: List<LocalDate> get() = (0..6).map { start.plusDays(it.toLong()) }
    }

    fun mondayOf(d: LocalDate): LocalDate = d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    fun week(i: Input, anyDay: LocalDate): Week {
        val mon = mondayOf(anyDay)
        val days = (0..6).map { mon.plusDays(it.toLong()) }
        val ss = days.flatMap { i.sessionsOn(it) }
        val hours = days.map { d -> hourMinutes(i, d) }
        val misses = i.misses.filter { i.dayOf(it.fromMs) in days }
        val (best, weakest) = bestAndWeakest(i, days)
        return Week(
            start = mon,
            minutes = days.map { i.minutesOn(it) },
            lastMinutes = days.map { i.minutesOn(it.minusWeeks(1)) },
            hours = hours,
            best = best,
            weakest = weakest,
            subjects = subjects(days.flatMap { i.stretchesOn(it) }),
            nights = days.map { nightBefore(i, it) },
            answers = answers(ss, misses),
            deskShare = if (ss.isEmpty()) null else ss.count { it.cameraVerified }.toFloat() / ss.size,
            words = words(ss, 6),
        )
    }

    /** Focus minutes in each hour from 6 am to midnight on [d]. */
    fun hourMinutes(i: Input, d: LocalDate): List<Int> {
        val start = i.startOf(d)
        val out = IntArray(18)
        i.stretchesOn(d).forEach { s ->
            val end = ((s.end - start) / 60_000L).toInt()
            for (m in (end - s.minutes) until end) {
                val h = m / 60 - 6
                if (h in 0 until 18) out[h]++
            }
        }
        return out.toList()
    }

    // ------------------------------------------------------------------ Month

    class Month(
        val month: YearMonth,
        /** Focus minutes on each day of the month (index 0 = the 1st); -1 for days still to come. */
        val days: List<Int>,
        /**
         * Weeks that touch the month and have begun: ISO week number and hours focused a day. Round 15 (your note: the
         * month looked wrong): only the week's days in this month and up to today count, and it is a day's average, so
         * the week under way and a week cut by the month's edge compare fairly with whole ones.
         */
        val weeks: List<Pair<Int, Float>>,
        /** The days of each of those weeks that count (in the month, up to today): first and last. */
        val weekSpans: List<Pair<LocalDate, LocalDate>> = emptyList(),
        /** Minutes per subject a day in each of those weeks (over the same days). */
        val subjectsByWeek: List<Map<String, Int>>,
        /** Average time to bed in each week, as in [Night.bed]; null for a week with no nights. */
        val bedByWeek: List<Float?>,
        val words: List<Word>,
        /** Minutes from the alarm to the last push-up, morning by morning. */
        val mornings: List<Int>,
    ) {
        val total get() = days.filter { it > 0 }.sum()
        val empty get() = total == 0
    }

    fun month(i: Input, ym: YearMonth): Month {
        val today = i.dayOf(i.now)
        val dates = (1..ym.lengthOfMonth()).map { ym.atDay(it) }
        // Weeks that have begun: a week still to come would pull the lines down to nothing.
        val mondays = dates.map { mondayOf(it) }.distinct().filter { !it.isAfter(today) }
        val ss = dates.flatMap { i.sessionsOn(it) }
        // Each week's days that count: in this month, and not after today.
        val spans = mondays.map { mon -> (0..6).map { mon.plusDays(it.toLong()) }.filter { YearMonth.from(it) == ym && !it.isAfter(today) } }
        val subjectsByWeek = spans.map { days ->
            days.flatMap { i.stretchesOn(it) }.filter { !it.subject.isNullOrBlank() }.groupBy { it.subject!! }
                .mapValues { (_, v) -> (v.sumOf { it.minutes } / days.size.coerceAtLeast(1).toFloat()).roundToInt() }
        }
        return Month(
            month = ym,
            days = dates.map { d -> if (d.isAfter(today)) -1 else i.minutesOn(d) },
            weeks = mondays.zip(spans).map { (mon, days) ->
                mon.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR) to days.sumOf { i.minutesOn(it) } / 60f / days.size.coerceAtLeast(1)
            },
            weekSpans = spans.map { it.first() to it.last() },
            subjectsByWeek = subjectsByWeek,
            bedByWeek = mondays.map { mon ->
                val beds = (0..6).mapNotNull { nightBefore(i, mon.plusDays(it.toLong()))?.bed }
                if (beds.isEmpty()) null else beds.average().toFloat()
            },
            words = words(ss),
            mornings = dates.mapNotNull { d -> nightBefore(i, d)?.wakeMinutes },
        )
    }

    // ------------------------------------------------------------------ Highlights

    /**
     * The highlight cards: how much against the span before, the best hours, the words, and one gentle suggestion.
     * On Sunday evening they cover the week; on the 1st, the month just gone.
     */
    class Highlights(
        val month: Boolean,
        val days: List<LocalDate>,
        val minutes: List<Int>,
        val lastMinutes: List<Int>,
        val best: Int?,
        val weakest: Int?,
        val bestDeskShare: Float?,
        val words: List<Word>,
        /** "Move Maths to 9?": the subject planned in the weakest hour, if the plan names one. */
        val suggestSubject: String?,
    ) {
        val total get() = minutes.sum()
        val lastTotal get() = lastMinutes.sum()
    }

    /** The highlights for [now]'s span, or null if nothing was focused in it. */
    fun highlights(i: Input, now: Long = i.now): Highlights? {
        val t = i.dayOf(now)
        return if (t.dayOfMonth == 1 && t.dayOfWeek != DayOfWeek.SUNDAY) monthHighlights(i, YearMonth.from(t).minusMonths(1))
        else weekHighlights(i, mondayOf(t))
    }

    /** Round 15: the story of the week that starts on [monday] (null if nothing was focused in it). */
    fun weekHighlights(i: Input, monday: LocalDate): Highlights? {
        val days = (0..6).map { monday.plusDays(it.toLong()) }
        return build(i, false, days, days.map { it.minusWeeks(1) })
    }

    /** Round 15: the story of the month [ym] (null if nothing was focused in it). */
    fun monthHighlights(i: Input, ym: YearMonth): Highlights? {
        val prev = ym.minusMonths(1)
        return build(i, true, (1..ym.lengthOfMonth()).map { ym.atDay(it) }, (1..prev.lengthOfMonth()).map { prev.atDay(it) })
    }

    /** Round 15: when the story of the week starting [monday] comes: its Sunday at 6 pm. */
    fun weekStoryAt(monday: LocalDate, zone: ZoneId): Long = monday.plusDays(6).atTime(18, 0).atZone(zone).toInstant().toEpochMilli()

    /** Round 15: when the story of the month [ym] comes: the 1st of the next month, first thing. */
    fun monthStoryAt(ym: YearMonth, zone: ZoneId): Long = ym.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()

    /** The key a week's story is remembered by once played (as [highlightsKey] gives it). */
    fun weekKey(monday: LocalDate): String = monday.toString()

    /** The key a month's story is remembered by once played (as [highlightsKey] gives it on the 1st after it). */
    fun monthKey(ym: YearMonth): String = "m" + ym.plusMonths(1)

    private fun build(i: Input, month: Boolean, days: List<LocalDate>, before: List<LocalDate>): Highlights? {
        val minutes = days.map { i.minutesOn(it) }
        if (minutes.sum() == 0) return null
        val (best, weakest) = bestAndWeakest(i, days)
        val ss = days.flatMap { i.sessionsOn(it) }
        val atBest = best?.let { b -> ss.filter { hourOf(i, it) in b..b + 1 } }.orEmpty()
        val plannedThere = weakest?.let { h ->
            i.plan.firstOrNull { it.blockType == BlockType.FOCUS.name && h * 60 in it.startMinute until it.startMinute + it.minutes }
        }
        return Highlights(
            month = month,
            days = days,
            minutes = minutes,
            lastMinutes = before.map { i.minutesOn(it) },
            best = best,
            weakest = weakest,
            bestDeskShare = if (atBest.isEmpty()) null else atBest.count { it.cameraVerified }.toFloat() / atBest.size,
            words = words(ss, 8),
            suggestSubject = plannedThere?.subject?.takeIf { it.isNotBlank() },
        )
    }

    /** The best two hours (their first hour) and the weakest planned hour over [days], or nulls with under an hour. */
    fun bestAndWeakest(i: Input, days: List<LocalDate>): Pair<Int?, Int?> {
        val each = days.map { hourMinutes(i, it) }
        val perHour = (0 until 18).map { h -> each.sumOf { it[h] } }
        if (perHour.sum() < 60) return null to null
        // Two hours with the most focus; on a tie, the pair whose first hour holds more.
        val best = (0 until 17).maxWithOrNull(compareBy<Int> { perHour[it] + perHour[it + 1] }.thenBy { perHour[it] })!! + 6
        val planned = i.plan.filter { it.blockType == BlockType.FOCUS.name }
            .flatMap { p -> (p.startMinute / 60 until (p.startMinute + p.minutes + 59) / 60).toList() }.filter { it in 6..23 }.distinct()
        return best to planned.filter { it != best && it != best + 1 }.minByOrNull { perHour[it - 6] }
    }

    private fun hourOf(i: Input, s: SessionRow): Int =
        Instant.ofEpochMilli(s.completedAtUtc - i.minutes(s) * 60_000L).atZone(i.zone).hour

    /** Whether highlights are due: Sunday from 6 pm (the week), or the 1st of the month (the month gone). */
    fun highlightsDue(now: Long, zone: ZoneId): Boolean {
        val t = Instant.ofEpochMilli(now).atZone(zone)
        return (t.dayOfWeek == DayOfWeek.SUNDAY && t.hour >= 18) || t.dayOfMonth == 1
    }

    /** The key a played set is remembered by, so it plays once: the week's Monday, or "m" and the month. */
    fun highlightsKey(now: Long, zone: ZoneId): String {
        val t = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        return if (t.dayOfMonth == 1 && t.dayOfWeek != DayOfWeek.SUNDAY) "m" + YearMonth.from(t) else mondayOf(t).toString()
    }
}
