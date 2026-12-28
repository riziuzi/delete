package com.riziuzi.bamboo.morning

import android.content.Context
import com.riziuzi.bamboo.core.BlockStatus
import com.riziuzi.bamboo.core.BlockType
import com.riziuzi.bamboo.core.Rules
import com.riziuzi.bamboo.data.BambooDb
import com.riziuzi.bamboo.focus.Help
import com.riziuzi.bamboo.focus.HelpRule
import com.riziuzi.bamboo.web.Choices
import com.riziuzi.bamboo.web.WebState
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

/** One text to read aloud. Every line says "I", because it is your own voice that you hear. */
class Reading(val name: String, val from: String, val music: String, val lines: List<String>) {
    val words get() = lines.sumOf { wordsOf(it).size }
}

fun wordsOf(line: String) = line.split(' ').filter { it.isNotBlank() }

/** How long a word takes to say, in milliseconds. The words light up with the voice at about this speed. */
fun wordMs(w: String): Long = 105L + w.count { it.isLetterOrDigit() } * 52L + if (w.last() in ".,!?") 90 else 0

/**
 * What the phone knows about the evening, the day before, the day that begins, and the last two weeks. Whatever is
 * missing is left out.
 */
data class DayFacts(
    val now: LocalDateTime, val phoneAway: LocalDateTime? = null, val blocks: Int = 0, val subject: String? = null, val start: Int? = null,
    /** What went wrong most often in the last two weeks (null: nothing in particular). */
    val found: HelpRule.Found? = null,
    /** On how many days in a row, up to yesterday, at least one half hour was finished. */
    val row: Int = 0,
    /** Days until the exam, and its name. */
    val exam: Int? = null, val examName: String = "",
)

/**
 * The text for the morning: motivational lines in the first person, chosen by what the student did in the last two weeks.
 * What goes well is named first, so that it goes on, and then one thing is made better. Nothing is written by a machine:
 * they are our own sentences with places for real facts, and one thought of somebody who lived long ago.
 */
object MorningText {
    private val COUNT = listOf("no", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "eleven", "twelve")
    private val PLACE = listOf("", "first", "second", "third", "fourth", "fifth", "sixth", "seventh", "eighth", "ninth", "tenth", "eleventh", "twelfth")
    private fun word(n: Int) = COUNT.getOrElse(n) { "$n" }
    private fun clock(minute: Int) = String.format(Locale.ENGLISH, "%d:%02d", (minute / 60 % 12).let { if (it == 0) 12 else it }, minute % 60)
    private fun name(d: DayOfWeek) = d.getDisplayName(TextStyle.FULL, Locale.ENGLISH)

    /** A thought and the person it comes from. Each was looked up in the book itself, and only the "I" was put into it. */
    private class Thought(val who: String, val line: String)

    private val AURELIUS = Thought("Marcus Aurelius", "I get up, because I am rising to the work of a human being.")
    private val SENECA_TIME = Thought("Seneca", "Nothing is mine, except my time.")
    private val SENECA_LATER = Thought("Seneca", "While I put things off, life goes by.")
    private val EPICTETUS_SLOW = Thought("Epictetus", "Nothing great is made suddenly.")
    private val EPICTETUS_HABIT = Thought("Epictetus", "A habit gets stronger each time I do it.")
    private val VIVEKANANDA = Thought("Swami Vivekananda", "I take up one idea, and I make that one idea my life.")

    /** For one kind of trouble: the sentence with the student's own numbers, sentences that help, and thoughts that fit. */
    private class Part(val own: (HelpRule.Found) -> String, val help: List<String>, val thoughts: List<Thought>)

    private val PARTS = mapOf(
        "late" to Part(
            { "I often start about ${it.number} minutes late. Today I start on time." },
            listOf("I do not wait until I feel ready. I start, and then I feel ready.", "The first minute is the hardest one, and it is only a minute.", "When the block begins, I am already at my table.", "I start before I can think of a reason not to."),
            listOf(AURELIUS, SENECA_LATER),
        ),
        "early" to Part(
            { "I often stop after about ${it.number} minutes. Today I stay until the end." },
            listOf("When it gets hard, I stay for ten more minutes.", "I do one more question before I stand up.", "It gets easier again after the hard part.", "What I finish today stays with me."),
            listOf(EPICTETUS_SLOW, EPICTETUS_HABIT),
        ),
        "avoid" to Part(
            { "I have put off ${it.subject} for two weeks. Today I open it." },
            listOf("I do not have to like it. I only have to begin.", "The first page is enough for the beginning.", "What I put off feels bigger every day, and what I begin gets smaller.", "I can be bad at it today, and better next week."),
            listOf(SENECA_LATER, EPICTETUS_HABIT),
        ),
        "phone" to Part(
            { "On ${word(it.times)} of the last days, videos took the time I had planned for work." },
            listOf("Today my phone lies on the table with the screen down.", "The videos will still be there tonight. This morning will not.", "I decide what gets my attention.", "One video is never only one video, so I do not begin."),
            listOf(SENECA_TIME, SENECA_LATER),
        ),
        "night" to Part(
            { "After short nights I often miss the morning. Tonight I go to bed on time." },
            listOf("Today I do less, and I do it well.", "Sleep is part of my work.", "I begin with something easy, and then I go on.", "I am kind to myself today, and I still begin."),
            listOf(EPICTETUS_SLOW, AURELIUS),
        ),
        "much" to Part(
            { "I planned more than I can do. Today I do the most important things first." },
            listOf("Three things that are done are worth more than ten that are planned.", "I do one thing, and then the next one.", "I do not have to do everything today.", "A small plan that I keep makes me stronger."),
            listOf(VIVEKANANDA, EPICTETUS_SLOW),
        ),
        "back" to Part(
            { "I was away for ${word(it.number)} days, and today I am back." },
            listOf("I do not have to make up for anything. I only have to begin.", "What I learned before is still there.", "One small block today is enough.", "Coming back is hard, and I am doing it."),
            listOf(EPICTETUS_HABIT, AURELIUS),
        ),
        "unseen" to Part(
            { "The last days were hard, and I am still here." },
            listOf("I do not need a perfect day. I need one good hour.", "After the first hour I will feel better about today.", "A bad week does not decide my year.", "I begin with the thing I can do."),
            listOf(AURELIUS, EPICTETUS_SLOW),
        ),
    )

    /** Nothing is wrong: then it is about going on. */
    private val GOOD = Part(
        { "" },
        listOf("I do not need a perfect day. I need one good hour, and then the next one.", "What I do every day becomes easy.", "When it gets hard, I stay for ten more minutes.", "I am getting better, even on days when I do not feel it."),
        listOf(EPICTETUS_HABIT, VIVEKANANDA, SENECA_TIME, AURELIUS),
    )

    /** What went well, so that it goes on. An empty day before is never held against anybody. */
    private fun good(f: DayFacts): String? = when {
        f.row in 3 until PLACE.size - 1 -> "I have studied on ${word(f.row)} days in a row. Today is the ${PLACE[f.row + 1]}."
        f.row >= 3 -> "I have studied on ${word(f.row)} days in a row, and today I go on."
        f.blocks > 0 -> "Yesterday I finished ${word(f.blocks)} block${if (f.blocks == 1) "" else "s"}, and I can do that again."
        f.found?.k == "back" -> null
        else -> "Yesterday is over, and today is a new day."
    }

    /** [short]: after a short night only four lines. The sentences change from day to day. */
    fun of(f: DayFacts, short: Boolean = false): Reading {
        val part = f.found?.let { PARTS[it.k] } ?: GOOD
        val day = f.now.toLocalDate().toEpochDay().toInt()
        val help = List(2) { part.help[Math.floorMod(day * 2 + it, part.help.size)] }
        val thought = part.thoughts[Math.floorMod(day, part.thoughts.size)]
        val up = "It is ${clock(f.now.hour * 60 + f.now.minute)} on a ${name(f.now.dayOfWeek)}, and I am ${if (f.now.hour in 4..11) "up" else "here"}."
        val away = f.phoneAway?.let { "Last night I put the phone away at ${clock(it.hour * 60 + it.minute)}." }
        val own = f.found?.let(part.own)?.ifEmpty { null }
        val exam = f.exam?.takeIf { it in 1..200 }?.let { d -> "${f.examName.ifBlank { "My exam" }} is ${if (d == 1) "tomorrow" else "in $d days"}, and I use this one." }
        val start = f.subject?.let { s -> "Today I start with $s${f.start?.let { " at ${clock(it)}" } ?: ""}." }
        val end = "I am ready. I begin now."
        return if (short) Reading("Your lines", "Four short lines, because the night was short", MUSIC, listOf(up, own ?: help[0], start ?: help[1], end))
        else Reading("Your lines", "With a thought by ${thought.who}", MUSIC, listOfNotNull(up, away.takeIf { f.found?.k == "phone" || f.found == null }, good(f), own, help[0], help[1], thought.line, exam, start, end))
    }

    private const val MUSIC = "r-soft.ogg"

    /** Days in a row on which something was finished, counted back from yesterday. A day without a plan does not break it. */
    fun row(days: List<HelpRule.Day>, today: LocalDate): Int = days.filter { it.date < today }.sortedByDescending { it.date }.takeWhile { it.got > 0 }.size

    /** The facts of this morning, from the phone's own days. [sleptFrom]: when the night's block began. */
    suspend fun facts(ctx: Context, sleptFrom: Long?, now: Long = System.currentTimeMillis()): DayFacts {
        val zone = ZoneId.systemDefault()
        val at = Instant.ofEpochMilli(now).atZone(zone).toLocalDateTime()
        val dao = BambooDb.get(ctx).dao()
        val today = Rules.habitDay(now, zone)
        val before = today.minusDays(1).toString()
        val blocks = dao.blocksBetween(before, before).count { it.blockType == BlockType.FOCUS.name && it.status == BlockStatus.COMPLETED.name }
        val minute = at.hour * 60 + at.minute
        val next = com.riziuzi.bamboo.plan.DayPlan.real(ctx, dao.plan()).filter { it.blockType == BlockType.FOCUS.name && it.runsOn(java.time.LocalDate.now()) && it.startMinute >= minute }.minByOrNull { it.startMinute }
        val away = sleptFrom?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDateTime() }?.takeIf { it.hour >= 18 || it.hour < 4 }
        val days = runCatching { Help.days(ctx, WebState.input(ctx, now), today) }.getOrDefault(emptyList())
        val exam = runCatching { LocalDate.parse(Choices.text(ctx, "exam")) }.getOrNull()?.let { ChronoUnit.DAYS.between(at.toLocalDate(), it).toInt() }
        return DayFacts(
            at, away, blocks, next?.subject?.takeIf { it.isNotBlank() }, next?.startMinute,
            HelpRule.read(days, today), row(days, today), exam, Choices.text(ctx, "examname"),
        )
    }
}
