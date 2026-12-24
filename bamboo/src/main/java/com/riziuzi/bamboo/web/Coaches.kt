package com.riziuzi.bamboo.web

import com.riziuzi.bamboo.core.Analytics
import com.riziuzi.bamboo.core.BlockStatus
import com.riziuzi.bamboo.data.BlockRow
import com.riziuzi.bamboo.phone.Touches
import com.riziuzi.bamboo.world.DayClimate
import java.time.LocalDate
import kotlin.math.roundToInt

/**
 * The seven coaches' pages, from what this phone has really measured. A coach with fewer than three days to look at
 * says so and shows nothing made up. Pure, so every page can be tested.
 */
internal object Coaches {
    private const val NEED = 3
    private val LETTER = listOf("M", "T", "W", "T", "F", "S", "S")

    private fun letter(d: LocalDate) = LETTER[d.dayOfWeek.value - 1]
    private fun card(t: String, k: String, vararg p: Pair<String, Any?>): Map<String, Any?> = mapOf("t" to t, "k" to k) + p
    private fun soon(seen: Int) = mapOf("ok" to 0, "seen" to seen.coerceIn(0, NEED))
    private fun page(big: String, sub: String, say: String?, cards: List<Map<String, Any?>>) =
        mapOf("ok" to 1, "seen" to NEED, "big" to big, "sub" to sub, "say" to listOfNotNull(say), "cards" to cards)

    fun span(m: Int): String = when { m < 60 -> "$m min"; m % 60 == 0 -> "${m / 60} h"; else -> "${m / 60} h ${(m % 60).toString().padStart(2, '0')}" }
    private fun hour(h: Int): String = when { h % 24 == 0 -> "midnight"; h == 12 -> "12 pm"; h < 12 -> "$h am"; else -> "${h - 12} pm" }
    private fun plural(n: Int, w: String) = "$n $w" + if (n == 1) "" else "s"

    fun all(i: Analytics.Input, touches: List<Touches.Touch>, countedSince: Long, apps: Map<String, Int>, sky: List<DayClimate>): Map<String, Any?> {
        val today = i.dayOf(i.now)
        val week = (6 downTo 0).map { today.minusDays(it.toLong()) }
        val month = (27 downTo 0).map { today.minusDays(it.toLong()) }
        return mapOf(
            "pan" to pan(i, week), "kon" to kon(i, month), "fuku" to fuku(i, week, month), "toki" to toki(i, week, month),
            "yuzu" to yuzu(i, month), "kuro" to kuro(i, week, touches, countedSince, apps), "poko" to poko(i, sky),
        )
    }

    private fun done(i: Analytics.Input, d: LocalDate) =
        i.focus.count { i.dayOf(it.startedAtUtc) == d && (it.status == BlockStatus.COMPLETED.name || (it.status != BlockStatus.IN_PROGRESS.name && it.completedSessions > 0)) }

    private fun pan(i: Analytics.Input, week: List<LocalDate>): Map<String, Any?> {
        val n = week.map { done(i, it) }
        if (n.sum() == 0) return soon(0)
        val good = n.count { it > 0 }
        val subj = Analytics.subjects(i, week.flatMap { i.sessionsOn(it) }).take(5)
        val say = when { good == 7 -> "Seven of seven. I am a little proud."; n.last() > 0 -> "Today counts already."; else -> "One small block is enough for today." }
        return page("$good of 7", "days with a finished block", say, listOfNotNull(
            card("Finished blocks", "cols", "v" to n, "l" to week.map(::letter), "hi" to n.indexOf(n.max()), "u" to "blocks"),
            if (subj.isEmpty()) null else card("What you worked on", "rows", "v" to subj.map { listOf(it.first, it.second) }, "f" to "span"),
        ))
    }

    private fun kon(i: Analytics.Input, month: List<LocalDate>): Map<String, Any?> {
        val by = IntArray(24)
        val days = month.count { d ->
            val ss = i.sessionsOn(d)
            ss.forEach { s -> val z = java.time.Instant.ofEpochMilli(s.completedAtUtc - i.minutes(s) * 30_000L).atZone(i.zone); by[z.hour] += i.minutes(s) }
            ss.isNotEmpty()
        }
        if (days < NEED) return soon(days)
        val best = (5..22).maxBy { by[it] + by.getOrElse(it + 1) { 0 } }
        val bins = (6..21 step 3)
        val v = bins.map { h -> ((by[h] + by[h + 1] + by[(h + 2) % 24]) / days.toFloat()).roundToInt() }
        val blocks = i.focus.filter { i.dayOf(it.startedAtUtc) in month && it.status != BlockStatus.IN_PROGRESS.name && it.plannedMinutes > 0 && it.endReason != "BLOCK_RUNNING" }
        val full = blocks.count { it.status == BlockStatus.COMPLETED.name }
        val held = blocks.groupBy { ((it.plannedMinutes + 29) / 30).coerceIn(1, 6) }.toSortedMap()
        return page("${hour(best).substringBefore(' ')} to ${hour(best + 2)}", "is when your light is strongest", "I carry the lamp. You bring the book.", listOfNotNull(
            card("Your hours", "cols", "p" to "Minutes on a day you study", "v" to v, "l" to bins.map { hour(it).replace(" am", "").replace(" pm", "") }, "hi" to v.indexOf(v.max()), "u" to "min"),
            if (blocks.isEmpty()) null else card("How they ended", "rows", "v" to listOf(listOf("Finished", full), listOf("Stopped early", blocks.size - full)), "u" to "blocks"),
            if (held.size < 2) null else card("Which length you finish", "rows", "p" to "Finished out of every ten", "v" to held.map { (k, l) -> listOf(span(k * 30), (l.count { it.status == BlockStatus.COMPLETED.name } * 10f / l.size).roundToInt()) }, "u" to "of 10",
                "hi" to held.values.map { l -> l.count { it.status == BlockStatus.COMPLETED.name } / l.size.toFloat() }.let { r -> r.indexOf(r.max()) }),
        ))
    }

    private fun night(n: Analytics.Night) = ((n.up - n.bed) * 60).roundToInt()

    private fun fuku(i: Analytics.Input, week: List<LocalDate>, month: List<LocalDate>): Map<String, Any?> {
        val all = month.mapNotNull { d -> Analytics.nightBefore(i, d)?.takeIf { night(it) >= 120 } }
        if (all.size < NEED) return soon(all.size)
        val w = week.map { d -> all.firstOrNull { it.day == d } }
        val shown = w.filterNotNull().ifEmpty { all.takeLast(7) }
        val avg = shown.map(::night).average().roundToInt()
        val long = all.filter { night(it) >= 420 }.map { n -> i.sessionsOn(n.day).sumOf { s -> i.minutes(s) } }
        val short = all.filter { night(it) < 420 }.map { n -> i.sessionsOn(n.day).sumOf { s -> i.minutes(s) } }
        val down = week.map { d -> i.sleeps.filter { i.dayOf(it.endedAtUtc!!) == d }.maxByOrNull { it.endedAtUtc!! }?.let { if (it.lockBreachCount == 0) 1 else 0 } }
        return page(span(avg), "a night, this week", if (avg < 390) "Short. I have noticed. I say nothing." else "Bed is a kind of plan.", listOfNotNull(
            card("Your nights", "nights", "v" to w.mapIndexed { k, n -> n?.let { listOf((it.bed * 60).roundToInt(), (it.up * 60).roundToInt(), letter(week[k])) } }),
            if (long.isEmpty() || short.isEmpty()) null else card("The day after", "rows", "p" to "How much you study", "v" to listOf(listOf("7 h or more", long.average().roundToInt()), listOf("Less than 7 h", short.average().roundToInt())), "f" to "span"),
            card("Phone left alone", "dots", "v" to down, "l" to week.map(::letter)),
        ))
    }

    private fun toki(i: Analytics.Input, week: List<LocalDate>, month: List<LocalDate>): Map<String, Any?> {
        fun late(d: LocalDate) = i.sleeps.filter { i.dayOf(it.endedAtUtc!!) == d && it.endReason == "PUSHUPS_DONE" }.maxByOrNull { it.endedAtUtc!! }?.wakeDelaySeconds
        val all = month.mapNotNull { d -> late(d)?.let { d to it } }
        if (all.size < NEED) return soon(all.size)
        val mid = all.map { it.second }.sorted()[all.size / 2]
        val v = week.map { d -> late(d)?.let { ((it + 30) / 60).coerceAtLeast(1) } ?: 0 }
        return page(if (mid < 60) "$mid s" else plural((mid / 60f).roundToInt(), "minute"), "from the first ring to your feet", if (mid <= 180) "Up! Up! Good!" else "We do not talk about it.", listOf(
            card("Ring to feet", "cols", "p" to "Minutes, this week", "v" to v, "l" to week.map(::letter), "hi" to v.indexOf(v.max()), "u" to "min"),
            card("Mornings with push-ups", "dots", "v" to week.map { d -> if (i.sleeps.none { b -> i.dayOf(b.endedAtUtc!!) == d }) null else if (late(d) != null) 1 else 0 }, "l" to week.map(::letter)),
        ))
    }

    /** The rest before a block, and how much of that block was finished. */
    private fun yuzu(i: Analytics.Input, month: List<LocalDate>): Map<String, Any?> {
        val pairs = mutableListOf<Triple<Int, Int, Int>>() // rest, minutes of the next block, its place in the day
        var days = 0
        month.forEach { d ->
            val l = i.focus.filter { i.dayOf(it.startedAtUtc) == d && it.endedAtUtc != null && it.endReason != "BLOCK_RUNNING" }.sortedBy { it.startedAtUtc }
            if (l.size > 1) days++
            l.forEachIndexed { k, b ->
                val rest = if (k == 0) -1 else ((b.startedAtUtc - l[k - 1].endedAtUtc!!) / 60_000L).toInt().coerceAtLeast(0)
                pairs += Triple(rest, b.completedSessions * (b.sessionMs / 60_000L).toInt(), k + 1)
            }
        }
        if (days < NEED) return soon(days)
        val names = listOf("Under 10 min" to 0..9, "10 to 30 min" to 10..30, "Up to 1 hour" to 31..60, "Longer" to 61..1440)
        val rest = names.mapNotNull { (n, r) -> pairs.filter { it.first in r }.takeIf { it.isNotEmpty() }?.let { n to it.map { p -> p.second }.average().roundToInt() } }
        val nth = (1..5).mapNotNull { k -> pairs.filter { it.third == k }.takeIf { it.size >= 2 }?.let { k to it.map { p -> p.second }.average().roundToInt() } }
        val best = rest.maxBy { it.second }
        return page(best.first.lowercase().replaceFirstChar { it.uppercase() }, "of rest works best for you", "Stop while it is still nice.", listOfNotNull(
            card("How long to rest", "rows", "p" to "Focus in the block after it", "v" to rest.map { listOf(it.first, it.second) }, "f" to "span", "hi" to rest.indexOf(best)),
            if (nth.size < 2) null else card("Block by block", "cols", "p" to "Minutes in the first, second, third of the day", "v" to nth.map { it.second }, "l" to nth.map { "${it.first}" }, "hi" to nth.indexOf(nth.maxBy { it.second }), "u" to "min"),
        ))
    }

    private fun kuro(i: Analytics.Input, week: List<LocalDate>, touches: List<Touches.Touch>, since: Long, apps: Map<String, Int>): Map<String, Any?> {
        val from = if (since == 0L) i.now else since
        fun blocks(d: LocalDate): List<BlockRow> = i.focus.filter { i.dayOf(it.startedAtUtc) == d && it.startedAtUtc >= from - 60_000L && it.endReason != "BLOCK_RUNNING" }
        val days = week.filter { blocks(it).isNotEmpty() }
        if (since == 0L || days.size < NEED) return soon(if (since == 0L) 0 else days.size)
        fun of(b: BlockRow) = Touches.between(touches, b.startedAtUtc, b.endedAtUtc ?: i.now)
        val per = week.map { d -> blocks(d).sumOf { of(it).size } }
        val total = per.sum()
        val last = days.last()
        fun min(ms: Long, d: LocalDate) = ((ms - i.startOf(d)) / 60_000L).toInt().coerceIn(0, 1439)
        val after = IntArray(4)
        days.flatMap(::blocks).forEach { b -> of(b).forEach { t -> after[(((t.at - b.startedAtUtc) / 600_000L).toInt()).coerceIn(0, 3)]++ } }
        return page("$total", if (total == 1) "time you picked up the phone" else "times you picked up the phone", if (total == 0) "Not one. I slept the whole time." else "It is warm under me. Leave it here.", listOfNotNull(
            card("The last day you studied", "day", "s" to if (blocks(last).sumOf { of(it).size } == 0) "Not one pick-up" else "Each line is a pick-up",
                "b" to blocks(last).map { listOf(min(it.startedAtUtc, last), min(it.endedAtUtc ?: i.now, last).coerceAtLeast(min(it.startedAtUtc, last) + 5), "#7E6BD0") }, "p" to blocks(last).flatMap { b -> of(b).map { min(it.at, last) } }),
            card("Pick-ups in a block", "cols", "v" to per, "l" to week.map(::letter), "hi" to per.indexOf(per.max()), "u" to "times"),
            if (total == 0) null else card("When it happens", "cols", "p" to "Minutes after the start of a block", "v" to after.toList(), "l" to listOf("0–10", "–20", "–30", "later"), "hi" to after.indexOfFirst { it == after.max() }, "u" to "times"),
            if (apps.isEmpty()) null else card("What you reached for", "rows", "v" to apps.entries.sortedByDescending { it.value }.take(5).map { listOf(it.key, it.value) }, "u" to "times"),
        ))
    }

    private fun poko(i: Analytics.Input, sky: List<DayClimate>): Map<String, Any?> {
        val seen = sky.filter { d -> d.all.any { it != com.riziuzi.bamboo.world.Weather.CALM } }.takeLast(14)
        if (seen.size < NEED) return soon(seen.size)
        val bad = seen.filter { it.disasters.isNotEmpty() }
        fun work(l: List<DayClimate>) = l.map { d -> i.sessionsOn(LocalDate.parse(d.day)).sumOf { s -> i.minutes(s) } }
        val kinds = seen.flatMap { it.all }.filter { it != com.riziuzi.bamboo.world.Weather.CALM }.groupingBy { it.label }.eachCount().entries.sortedByDescending { it.value }.take(5)
        val good = seen - bad.toSet()
        return page("${good.size} of ${seen.size}", "days of good weather", if (bad.isEmpty()) "It rained when you worked. Good rain." else "The hill is not angry. Only dry.", listOfNotNull(
            card("The island's weather", "rows", "p" to "The last ${seen.size} days", "v" to kinds.map { listOf(it.key, it.value) }, "u" to "days"),
            if (good.isEmpty() || bad.isEmpty()) null else card("What you did on them", "rows", "v" to listOf(listOf("Good days", work(good).average().roundToInt()), listOf("Hard days", work(bad).average().roundToInt())), "f" to "span"),
        ))
    }

}
