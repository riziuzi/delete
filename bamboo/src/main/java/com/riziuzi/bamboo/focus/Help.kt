package com.riziuzi.bamboo.focus

import android.content.Context
import com.riziuzi.bamboo.core.Analytics
import com.riziuzi.bamboo.core.BlockStatus
import com.riziuzi.bamboo.core.BlockType
import com.riziuzi.bamboo.core.EndReason
import com.riziuzi.bamboo.core.Rules
import com.riziuzi.bamboo.core.Worked
import com.riziuzi.bamboo.data.BambooDb
import com.riziuzi.bamboo.data.DayChange
import com.riziuzi.bamboo.data.PlanItem
import com.riziuzi.bamboo.phone.AppGuard
import com.riziuzi.bamboo.plan.DayPlan
import com.riziuzi.bamboo.rest.Rest
import com.riziuzi.bamboo.web.Choices
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.ConcurrentHashMap

/**
 * Why somebody does not get to work, read from the last two weeks, and the one message that follows from it. Every
 * message says three things, each in one short sentence: the reason, the next step, and the benefit.
 * Nothing here reads the phone; [Help] does.
 */
object HelpRule {
    /** One planned block. [n], [got]: half hours planned and finished. [delay]: minutes until the student really began (null: never). [ran]: how long it held. [video]: minutes in a video app around its start. [whole]: it ran to its end, and what is missing was cancelled by the student at a check-in. */
    data class Block(val subject: String, val at: Int, val n: Int, val got: Int, val delay: Int?, val ran: Int = 0, val video: Int = 0, val whole: Boolean = false)

    /** One day that had a plan. [night]: hours slept before it, if the phone knows. */
    data class Day(val date: LocalDate, val night: Float?, val blocks: List<Block>) {
        val got get() = blocks.sumOf { it.got }
        val n get() = blocks.sumOf { it.n }
        val begun get() = blocks.any { it.got > 0 || it.delay != null }
    }

    /**
     * What was found. [times] of [of]: how often it happened. [number]: minutes late, the minute at which blocks stop,
     * the half hours of a good day, or the days away. [usual]: the hours of an ordinary night.
     */
    data class Found(val k: String, val times: Int, val of: Int, val number: Int = 0, val subject: String? = null, val usual: Float = 0f)

    /** A block of today that is not finished. */
    data class Open(val id: String, val subject: String, val at: Int, val minutes: Int, val begun: Boolean = false) {
        val end get() = at + minutes
        val halves get() = Worked.halves(minutes).coerceAtLeast(1)
    }

    /** The day as it stands. Minutes after midnight. */
    data class Now(
        val minute: Int,
        /** Today's blocks that are still to do, in their order. */
        val open: List<Open> = emptyList(),
        /** Half hours finished today, and all minutes studied so far. */
        val done: Int = 0,
        val ever: Int = 0,
        /** Hours slept last night. */
        val night: Float? = null,
        /** The subject that is finished most often. */
        val easy: String = "Focus",
        /** Something runs, everything is switched off, or the message was put away for today. */
        val busy: Boolean = false,
        val wake: Int = 390,
        val bed: Int = 1380,
        /** The video apps that stay closed during a block, by name ("" when they do not). */
        val closed: String = "",
        /** What the student answered to "What stopped you?" today. */
        val answer: String = "",
        /** Moves a block by so many minutes, if nothing is in the way there. */
        val room: (Open, Int) -> Boolean = { _, _ -> true },
    )

    /** What its button does. */
    enum class Act { START, TEN, MOVE, LESS, NAP, FREE, ASK }

    data class Message(
        val k: String, val who: String,
        /** What to do, in a few words. */
        val title: String,
        val why: String, val what: String, val get: String, val button: String,
        /** The one or two words on the widget. */
        val short: String,
        val act: Act, val subject: String = "", val id: String = "", val minutes: Int = 0, val ids: List<String> = emptyList(),
    )

    const val DAYS = 14
    private const val LATE = 15

    // ------------------------------------------------------------------ what it is

    private fun median(l: List<Int>) = if (l.isEmpty()) 0 else l.sorted()[l.size / 2]
    private fun five(m: Int) = (m + 2) / 5 * 5

    /** [days]: days with a plan, oldest first, without today. */
    fun read(days: List<Day>, today: LocalDate): Found? {
        if (days.isEmpty()) return null
        val all = days.flatMap { it.blocks }
        // Away: the last days in a row on which nothing was begun, after days on which something was.
        val gone = days.takeLastWhile { !it.begun }
        if (gone.size >= 3 && days.any { it.begun } && !gone.last().date.isBefore(today.minusDays(1))) return Found("back", gone.size, gone.size, gone.size)
        val short = shortNight(days)
        val by = all.groupBy { it.subject }
        fun rate(l: List<Block>) = if (l.isEmpty()) 0f else l.count { it.delay != null }.toFloat() / l.size
        val avoided = by.filter { (s, l) -> l.size >= 4 && rate(l) < 1 / 3f && rate(all.filter { it.subject != s }) > .5f }.keys
        val usual = good(days)
        class Lost(val k: String, val day: Day, val b: Block)
        val lost = days.flatMap { d ->
            d.blocks.filter { it.got < it.n && !it.whole }.map { b ->
                Lost(
                    when {
                        d.night != null && d.night < short && b.at < 780 && b.got == 0 -> "night"
                        b.video > 10 -> "phone"
                        // Several subjects are never begun, and the day was as full as a good day before they came: the plan is too long.
                        avoided.size > 1 && b.delay == null && usual > 0 && d.n > usual * 1.5 && d.blocks.filter { it.at < b.at }.sumOf { it.n } >= usual -> "much"
                        b.subject in avoided && b.delay == null -> "avoid"
                        b.delay != null && b.delay > LATE -> "late"
                        b.delay != null -> "early"
                        usual > 0 && d.n > usual * 1.5 -> "much"
                        else -> "unseen"
                    }, d, b,
                )
            }
        }
        val halves = lost.sumOf { it.b.n - it.b.got }
        val top = lost.filter { it.k != "unseen" }.groupBy { it.k }.maxByOrNull { (_, l) -> l.sumOf { it.b.n - it.b.got } }
        val recent = days.takeLast(4).map { it.date }.toSet()
        if (top != null && days.size >= 7) {
            val l = top.value
            val sum = l.sumOf { it.b.n - it.b.got }
            if (sum >= 4 && l.map { it.day }.distinct().size >= 3 && sum >= halves * .4 && l.any { it.day.date in recent }) return when (top.key) {
                "late" -> Found("late", l.size, all.count { it.delay != null }, five(median(l.map { it.b.delay!! })), l.groupingBy { it.b.subject }.eachCount().maxByOrNull { it.value }!!.key)
                "early" -> Found("early", l.size, all.count { it.delay != null }, median(l.map { it.b.ran }))
                "avoid" -> l.groupBy { it.b.subject }.maxByOrNull { it.value.size }!!.key.let { s -> Found("avoid", by.getValue(s).count { it.delay != null }, by.getValue(s).size, subject = s) }
                "phone" -> Found("phone", l.map { it.day }.distinct().size, days.size, l.sumOf { it.b.video })
                "night" -> Found("night", l.map { it.day }.distinct().size, days.count { it.night != null && it.night < short }, usual = short)
                else -> Found("much", days.count { it.n > usual * 1.5 }, days.size, usual)
            }
        }
        // Nothing explains it, but it clearly goes badly: then somebody has to ask.
        val last = days.takeLast(3)
        val n = last.sumOf { it.n }
        return if (last.size == 3 && n >= 6 && last.sumOf { it.got } < n * .4) Found("unseen", last.sumOf { it.got }, n) else null
    }

    /** Shorter than this is a short night for this student. */
    fun shortNight(days: List<Day>): Float = days.mapNotNull { it.night }.let { l -> if (l.isEmpty()) 6f else minOf(6f, l.average().toFloat() - 1f) }

    /** The half hours of a good day: what three of four days with work do not pass. */
    fun good(days: List<Day>): Int = days.map { it.got }.filter { it > 0 }.sorted().let { l -> if (l.isEmpty()) 0 else l[(l.size * 3 / 4).coerceAtMost(l.size - 1)] }

    // ------------------------------------------------------------------ what it says

    /** The word on the widget for the small start. */
    const val TEN = "Just 10"

    fun clock(m: Int): String { val t = Math.floorMod(m, 1440); val h = t / 60; val x = if (h % 12 == 0) 12 else h % 12; return (if (t % 60 == 0) "$x" else "$x:${(t % 60).toString().padStart(2, '0')}") + if (h < 12) " am" else " pm" }
    private fun span(m: Int) = com.riziuzi.bamboo.web.Coaches.span(m)
    private fun times(n: Int) = if (n == 1) "1 time" else "$n times"
    private fun blocks(n: Int) = if (n == 1) "1 block" else "$n blocks"

    private const val ASKS = "After 10 minutes you decide whether to continue."

    private fun ten(k: String, who: String, s: String, why: String, get: String, title: String = "10 minutes of $s", what: String = "Start $s for 10 minutes. $ASKS") =
        Message(k, who, title, why, what, get, "Start 10 minutes", TEN, Act.TEN, s, minutes = 10)

    private fun nap(why: String, next: Open?) = Message(
        "night", "fuku", "Sleep for 20 minutes first", why, "Lie down now. An alarm wakes you after 20 minutes.",
        next?.let { "You will be more alert, and ${it.subject} still fits into today." } ?: "You will be more alert for the rest of the day.", "Sleep 20 minutes", "Sleep 20", Act.NAP, minutes = 20,
    )

    /** Leaves so many half hours in the day and takes the other blocks out, for today only. Null when there is nothing to take out. */
    private fun less(keep: Int, n: Now, k: String, who: String, why: String): Message? {
        val ahead = n.open.filter { !it.begun && it.end > n.minute }
        var sum = n.done
        val stay = ahead.takeWhile { o -> (sum < keep).also { sum += o.halves } }.ifEmpty { ahead.take(1) }
        val out = ahead - stay.toSet()
        if (out.isEmpty()) return null
        val names = stay.map { it.subject }.distinct().let { if (it.size > 2) blocks(stay.size) else it.joinToString(" and ") }
        return Message(
            k, who, "Do only $names today", why, "Remove ${blocks(out.size)} from today. The plan for tomorrow stays the same.",
            "You can complete everything that remains today.", "Remove ${blocks(out.size)}", "Less today", Act.LESS, ids = out.map { it.id },
        )
    }

    fun message(f: Found?, n: Now): Message? {
        if (f == null || n.busy || n.minute < n.wake || n.minute > n.bed - 45) return null
        val next = n.open.firstOrNull { !it.begun && it.end > n.minute }
        val late = n.open.firstOrNull { !it.begun && it.at + LATE <= n.minute && it.end - n.minute >= 15 }
        val s = (late ?: next)?.subject ?: n.easy
        return when (f.k) {
            "back" -> ten("back", "pan", s, "No study recorded for ${f.number} days.", if (n.ever > 0) "Your ${span(n.ever)} of study so far still count." else "A short block makes the next one easier.",
                what = "Start $s for 10 minutes. You do not have to repeat missed blocks.")
            "late" -> {
                val why = "In the last 2 weeks, ${f.times} of ${f.of} blocks started about ${f.number} minutes late."
                if (late != null) {
                    val until = n.open.firstOrNull { it.at >= late.end }?.at ?: 1440
                    val m = minOf(late.minutes, (until - n.minute) / 30 * 30).coerceAtLeast(15)
                    Message("late", "kon", "Start ${late.subject} now", why, "Planned for ${clock(late.at)}. Start now and finish at ${clock(n.minute + m)}.",
                        if (m >= late.minutes) "You still complete the full block." else "You still complete ${span(m)} of ${span(late.minutes)}.", "Start ${late.subject}", "Start now", Act.START, late.subject, late.id, m)
                } else {
                    val by = (f.number + 7) / 15 * 15
                    n.open.firstOrNull { !it.begun && it.subject == f.subject && it.at > n.minute && by > 0 && n.room(it, by) }?.let { o ->
                        Message("late", "kon", "Move ${o.subject} to ${clock(o.at + by)}", why, "Start ${o.subject} at ${clock(o.at + by)} every day instead of ${clock(o.at)}.",
                            "Your plan then matches the time you really start.", "Move to ${clock(o.at + by)}", "Move it", Act.MOVE, o.subject, o.id, by)
                    }
                }
            }
            "early" -> Message("early", "yuzu", "15 minutes of $s", "In the last 2 weeks, ${f.times} of ${f.of} blocks stopped early, most after about ${f.number} minutes.",
                "Start $s for 15 minutes, then take a break.", "A completed block counts in full, and its plant grows completely.", "Start 15 minutes", "15 min", Act.START, s, "", 15)
            "much" -> less(f.number, n, "much", "kon", "Planned today: ${span(n.open.sumOf { it.minutes } + n.done * Rules.SESSION_MINUTES)}. Completed on a good day: about ${span(f.number * Rules.SESSION_MINUTES)}.")
            "avoid" -> f.subject!!.let { a -> ten("avoid", "kon", a, "$a was planned ${times(f.of)} and started ${if (f.times == 0) "0 times" else times(f.times)} in the last 2 weeks.", "Starting is the hardest part of a subject.") }
            "phone" -> ten("phone", "kuro", s, "On ${f.times} of the last ${f.of} days, a video app was open when a block should have started.", "You are already studying before videos take your attention.",
                what = phone(n, s))
            "night" -> n.night?.takeIf { it < f.usual && n.minute < 900 }?.let { nap("You slept ${span(Math.round(it * 60))}. After short nights you often miss morning blocks.", next) }
            "unseen" -> answered(n, next, s) ?: Message("unseen", "pan", "What stopped you?", "In the last 3 days, you completed ${f.times} of ${f.of} planned half hours.",
                "Choose the answer that fits best.", "You get one next step that fits your answer.", "Answer", "1 question", Act.ASK)
            else -> null
        }
    }

    /** The four answers to "What stopped you?", and the task that belongs to each. */
    val ANSWERS = listOf("tired" to "I was too tired", "begin" to "I did not know where to start", "other" to "I had other tasks", "phone" to "I was on my phone")

    private fun answered(n: Now, next: Open?, s: String): Message? = when (n.answer) {
        "tired" -> if (n.minute < 1020) nap("Your answer: too tired.", next)
        else Message("unseen", "fuku", "Stop for today", "Your answer: too tired.", "Remove the rest of today and go to bed by ${clock(n.bed)}.",
            "A full night helps you more than another tired hour.", "Take today off", "Sleep", Act.FREE)
        "begin" -> ten("unseen", "kon", s, "Your answer: no clear starting point.", "After the first page, the next step is clear.", what = "Open $s where you stopped and do only the first page. $ASKS")
        "other" -> less(n.done + 1, n, "unseen", "kon", "Your answer: other tasks.") ?: ten("unseen", "kon", s, "Your answer: other tasks.", "10 minutes fit into a full day.")
        "phone" -> ten("unseen", "kuro", s, "Your answer: on the phone.", "Once you have started, it is easier to continue.", what = phone(n, s))
        else -> null
    }

    private fun phone(n: Now, s: String) = if (n.closed.isEmpty()) "Put the phone face down and start $s for 10 minutes." else "Start $s for 10 minutes. ${n.closed} stay blocked until the end."

    /** The same three sentences for a day that broke off, or on which nothing was begun ([Back]). [broke]: when the last block stopped. */
    fun of(o: Back.Offer, broke: Int?): Message = when (o.step) {
        Back.Step.EASY -> ten("today", "kon", o.subject, broke?.let { "Your last block stopped early at ${clock(it)}." } ?: "No study recorded today.", "Today still counts as a study day.")
        Back.Step.OTHER -> ten("today", "kon", o.subject, "${o.first} was not started.", "Another subject can be easier to start.")
        Back.Step.WORDS -> ten("today", "pan", o.subject, if (o.min > 0) "Study time so far: ${span(o.min)}.${o.last?.let { " Last block: $it." } ?: ""}" else "No study recorded today.",
            "Today still counts as a study day.", title = "10 minutes of any subject", what = "Start any subject for 10 minutes. After that, no more reminders today.")
    }

    /** The last seven days for the picture: planned and finished half hours, and a small number above that belongs to the reason. */
    fun week(days: List<Day>, k: String): List<List<Any>> = days.takeLast(7).map { d ->
        val top = when (k) {
            "late" -> d.blocks.mapNotNull { it.delay }.filter { it > LATE }.maxOrNull()?.let { "+$it" }
            "early" -> d.blocks.filter { it.delay != null && it.got < it.n && !it.whole }.map { it.ran }.maxOrNull()?.let { "$it" }
            "night" -> d.night?.let { "${it.toInt()}:${Math.round((it - it.toInt()) * 60).coerceAtMost(59).toString().padStart(2, '0')}" }
            "phone" -> d.blocks.sumOf { it.video }.takeIf { it > 0 }?.let { "$it" }
            else -> null
        }
        listOf("MTWTFSS"[d.date.dayOfWeek.value - 1].toString(), d.n, d.got, top.orEmpty())
    }

    /** What the small numbers above the days mean. */
    fun unit(k: String) = when (k) { "late" -> "minutes late"; "early" -> "minutes until the stop"; "night" -> "hours of sleep"; "phone" -> "minutes of videos"; else -> "" }
}

/** The message on this phone: gathered, shown in the side menu and on the widget, and done with one tap. */
object Help {
    private const val NO = "helpno"
    private const val ANSWER = "helpanswer"
    /** Settings › Test: shows one message, whatever the day is like. */
    const val TEST = "helptest"

    class Shown(val m: HelpRule.Message, val week: List<List<Any>>, val unit: String)

    private val videos = ConcurrentHashMap<String, Int>()

    /** The last days that had a plan, oldest first, without today. What was taken out of a day is not asked for. */
    suspend fun days(ctx: Context, i: Analytics.Input, today: LocalDate): List<HelpRule.Day> {
        val dao = BambooDb.get(ctx).dao()
        val from = today.minusDays(HelpRule.DAYS.toLong())
        val out = dao.dayChangesBetween(from.toString(), today.toString()).filter { it.kind == DayChange.SKIP }.map { it.planRef }.toSet()
        val names = i.plan.associate { it.id to DayPlan.title(it) }
        val runs = i.blocks.filter { it.blockType == BlockType.FOCUS.name }.flatMap { b -> listOfNotNull(b.planRef, b.queueId).distinct().map { it to b } }.groupBy({ it.first }, { it.second })
        val allowed = AppGuard.allowed(ctx)
        // The plan of a new phone says nothing about the student until they have studied in it.
        val used = i.blocks.filter { it.completedSessions > 0 }.mapNotNull { (it.planRef ?: it.queueId)?.substringBefore("@") }.toSet()
        // Read from the store: the calculation itself no longer sees the example.
        val foreign = dao.plan().filter { DayPlan.untouched(it) && it.id !in used }.map { it.id }.toSet()
        return dao.plannedBetween(from.toString(), today.minusDays(1).toString()).filter { it.blockType == BlockType.FOCUS.name && it.id !in out && it.id.substringBefore("@") !in foreign }.groupBy { it.habitDay }.toSortedMap().map { (day, l) ->
            val d = LocalDate.parse(day)
            val start = d.atStartOfDay(i.zone).toInstant().toEpochMilli()
            HelpRule.Day(d, Analytics.nightBefore(i, d)?.let { it.up - it.bed }?.takeIf { it >= 1f }, l.sortedBy { it.plannedStartUtc }.map { p ->
                val mine = runs[p.id].orEmpty().sortedBy { it.startedAtUtc }
                // A planned block starts by itself: it was begun when something of it was finished, or when a hand stopped it.
                val real = mine.firstOrNull { it.completedSessions > 0 || it.endReason == EndReason.STOPPED_BY_STUDENT.name }
                val halves = Worked.halves(((p.plannedEndUtc - p.plannedStartUtc) / 60_000L).toInt()).coerceAtLeast(1)
                val got = mine.sumOf { Worked.halves(it) }.coerceAtMost(halves)
                val video = if (got >= halves || !allowed) 0 else videos.getOrPut(p.id) { AppGuard.minutesIn(ctx, p.plannedStartUtc - 10 * 60_000L, minOf(p.plannedStartUtc + 40 * 60_000L, i.now)) }
                HelpRule.Block(
                    names[p.id.substringBefore("@")] ?: mine.firstNotNullOfOrNull { it.title } ?: "Focus", ((p.plannedStartUtc - start) / 60_000L).toInt(), halves, got,
                    real?.let { ((it.startedAtUtc - p.plannedStartUtc) / 60_000L).toInt().coerceAtLeast(0) }, real?.let { (((it.endedAtUtc ?: i.now) - it.startedAtUtc) / 60_000L).toInt() } ?: 0, video,
                    whole = mine.any { Worked.whole(it) && it.plannedMinutes >= ((p.plannedEndUtc - p.plannedStartUtc) / 60_000L).toInt() },
                )
            })
        }.filter { it.blocks.isNotEmpty() }
    }

    private fun today(ctx: Context, key: String): String? = Choices.text(ctx, key).split('|').takeIf { it.size == 2 && it[0] == LocalDate.now().toString() }?.get(1)
    private fun note(ctx: Context, key: String, v: String) = Choices.setText(ctx, key, "${LocalDate.now()}|$v")

    suspend fun now(ctx: Context, i: Analytics.Input, today: LocalDate): HelpRule.Now {
        val dao = BambooDb.get(ctx).dao()
        val start = today.atStartOfDay(i.zone).toInstant().toEpochMilli()
        val skipped = DayPlan.skippedToday(ctx, i.plan)
        val focus = i.plan.filter { it.blockType == BlockType.FOCUS.name && it.runsOn(today) }
        val mine = i.blocks.filter { it.blockType == BlockType.FOCUS.name && it.habitDay == today.toString() }
        val done = mine.filter { it.status == BlockStatus.COMPLETED.name }.mapNotNull { (it.planRef ?: it.queueId)?.substringBefore("@") }.toSet()
        val begun = mine.filter { it.completedSessions > 0 }.mapNotNull { (it.planRef ?: it.queueId)?.substringBefore("@") }.toSet()
        val night = i.plan.firstOrNull { it.blockType != BlockType.FOCUS.name && !it.nap }
        val o = Back.offer(ctx, Back.Step.EASY)
        return HelpRule.Now(
            ((i.now - start) / 60_000L).toInt(), focus.filter { it.id !in skipped && it.id !in done }.sortedBy { it.startMinute }.map { HelpRule.Open(it.id, DayPlan.title(it), it.startMinute, it.minutes, it.id in begun) },
            done = mine.sumOf { Worked.halves(it) }, ever = o?.min ?: 0, night = Analytics.nightBefore(i, today)?.let { it.up - it.bed }?.takeIf { it >= 1f }, easy = o?.subject ?: "Focus",
            busy = dao.runningBlock() != null || Rest.resting(ctx, i.now) || Loop.next(ctx) != null,
            wake = night?.let(DayPlan::endMinute) ?: 390, bed = night?.startMinute?.takeIf { it > 720 } ?: 1380,
            closed = if (Choices.on(ctx, "block") && AppGuard.allowed(ctx) && (AppGuard.every(ctx) || AppGuard.apps(ctx).isNotEmpty())) AppGuard.label(ctx) else "", answer = today(ctx, ANSWER).orEmpty(),
            room = { b, by -> i.plan.firstOrNull { it.id == b.id }?.let { p -> DayPlan.overlap(i.plan, p.copy(startMinute = p.startMinute + by)) == null } == true },
        )
    }

    /** The message that stands now, or nothing. One that was done or put away does not come back on the same day. */
    suspend fun look(ctx: Context, i: Analytics.Input, today: LocalDate = LocalDate.now()): Shown? {
        test(ctx)?.let { return it }
        val put = today(ctx, NO)
        if (put == "no") return null
        val n = now(ctx, i, today)
        if (n.busy) return null
        val days = days(ctx, i, today)
        // One of these a day. The offer after a block that broke off has its own measure ([Back]).
        if (put == null) HelpRule.message(HelpRule.read(days, today), n)?.let { return Shown(it, HelpRule.week(days, it.k), HelpRule.unit(it.k)) }
        return Back.offer(ctx)?.let { Shown(HelpRule.of(it, Back.facts(ctx).broke), HelpRule.week(days, "today"), "") }
    }

    /** "Not today" was tapped today. */
    fun put(ctx: Context): Boolean = today(ctx, NO) == "no"

    /** "Not today": nothing more until tomorrow. */
    fun away(ctx: Context) { if (isTest(ctx)) Choices.setText(ctx, TEST, "") else note(ctx, NO, "no") }

    /** Its task was begun. */
    fun done(ctx: Context) { if (isTest(ctx)) Choices.setText(ctx, TEST, "") else note(ctx, NO, "done") }
    fun answer(ctx: Context, a: String) = note(ctx, ANSWER, a)

    /** An invented student for each message, so that every one can be looked at. */
    fun test(ctx: Context, k: String) { Choices.setText(ctx, TEST, k); Choices.setTime(ctx, TEST, System.currentTimeMillis()); note(ctx, ANSWER, "") }

    private fun test(ctx: Context): Shown? {
        val k = Choices.text(ctx, TEST)
        if (k.isEmpty() || System.currentTimeMillis() - Choices.time(ctx, TEST) > 10 * 60_000L) return null
        return sample(k, today(ctx, ANSWER).orEmpty())
    }

    fun isTest(ctx: Context) = test(ctx) != null

    fun sample(k: String, answer: String = ""): Shown? {
        val mon = LocalDate.of(2026, 12, 14)
        val sleep = listOf(7.2f, 6.9f, 4.7f, 7.4f, 5.1f, 7.1f, 4.8f)
        val days = (0..6).map { d ->
            val hit = d in listOf(1, 2, 4, 6)
            HelpRule.Day(mon.plusDays(d.toLong()), sleep[d], List(3) { b ->
                when {
                    k == "back" -> if (d > 2) HelpRule.Block("Maths", 540, 2, 0, null) else HelpRule.Block("Maths", 540, 2, 2, 0, 60)
                    k == "unseen" -> HelpRule.Block("Maths", 540, 1, if (d < 4 || (d == 5 && b < 2)) 1 else 0, if (d < 4) 0 else null, 30)
                    hit && b == 0 -> HelpRule.Block(if (k == "avoid") "Essay" else "Maths", 540, 3, if (k == "late" || k == "early") 1 else 0, when (k) { "late" -> 30 + d * 3; "early" -> 2; else -> null }, if (k == "early") 16 + d else 0, if (k == "phone") 14 + d * 6 else 0)
                    else -> HelpRule.Block("Polity", 660, 2, if (k == "much" && b == 2) 0 else 2, 2, 60)
                }
            })
        }
        val f = when (k) {
            "late" -> HelpRule.Found("late", 4, 14, 35, "Maths"); "early" -> HelpRule.Found("early", 5, 14, 17); "much" -> HelpRule.Found("much", 5, 7, 3); "avoid" -> HelpRule.Found("avoid", 1, 5, subject = "Essay")
            "phone" -> HelpRule.Found("phone", 4, 7, 110); "night" -> HelpRule.Found("night", 3, 3, usual = 6f); "back" -> HelpRule.Found("back", 4, 4, 4); "unseen" -> HelpRule.Found("unseen", 2, 9); else -> return null
        }
        val open = if (k == "much") listOf("Maths" to 660, "Polity" to 780, "History" to 900, "Essay" to 990, "Maths" to 1080).mapIndexed { x, (s, at) -> HelpRule.Open("t$x", s, at, 60) }
        else listOf(HelpRule.Open("t0", "Maths", 540, 90), HelpRule.Open("t1", "Polity", 660, 60), HelpRule.Open("t2", "History", 930, 60))
        return HelpRule.message(f, HelpRule.Now(if (k == "much") 600 else 580, open, ever = 1290, night = 4.7f, easy = "Polity", closed = "Instagram and YouTube", answer = answer))?.let { Shown(it, HelpRule.week(days, k), HelpRule.unit(k)) }
    }

    val KINDS = listOf("late", "early", "much", "avoid", "phone", "night", "back", "unseen")
}
