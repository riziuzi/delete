package com.riziuzi.bamboo.web

import com.riziuzi.bamboo.core.Analytics
import com.riziuzi.bamboo.core.BlockStatus
import com.riziuzi.bamboo.data.BlockRow
import com.riziuzi.bamboo.phone.Touches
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

    fun span(m: Int): String = when { m < 60 -> "$m min"; m % 60 == 0 -> "${m / 60} h"; else -> "${m / 60} h ${m % 60} min" }
    private fun hour(h: Int): String = when { h % 24 == 0 -> "12 am"; h == 12 -> "12 pm"; h < 12 -> "$h am"; else -> "${h - 12} pm" }
    private fun plural(n: Int, w: String) = "$n $w" + if (n == 1) "" else "s"

    fun all(i: Analytics.Input, touches: List<Touches.Touch>, countedSince: Long, apps: Map<String, Int>, plant: (Int) -> String = { "Plant $it" }): Map<String, Any?> {
        val today = i.dayOf(i.now)
        val week = (6 downTo 0).map { today.minusDays(it.toLong()) }
        val month = (27 downTo 0).map { today.minusDays(it.toLong()) }
        return mapOf(
            "pan" to pan(i, week), "kon" to kon(i, month), "fuku" to fuku(i, week, month), "toki" to toki(i, week, month),
            "yuzu" to yuzu(i, month), "kuro" to kuro(i, week, touches, countedSince, apps), "poko" to poko(i, week, month, plant),
        )
    }

    private fun done(i: Analytics.Input, d: LocalDate) =
        i.focus.count { i.dayOf(it.startedAtUtc) == d && (it.status == BlockStatus.COMPLETED.name || (it.status != BlockStatus.IN_PROGRESS.name && it.completedSessions > 0)) }

    private fun pan(i: Analytics.Input, week: List<LocalDate>): Map<String, Any?> {
        val n = week.map { done(i, it) }
        if (n.sum() == 0) return soon(0)
        val good = n.count { it > 0 }
        val subj = Analytics.subjects(week.flatMap { i.stretchesOn(it) }).take(5)
        val say = when { good == 7 -> "You studied every day. Well done."; n.last() > 0 -> "You have already studied today."; else -> "Complete one block to add today." }
        return page("$good of 7", "study days, last 7 days", say, listOfNotNull(
            card("Completed blocks per day", "cols", "v" to n, "l" to week.map(::letter), "hi" to n.indexOf(n.max()), "u" to "blocks"),
            if (subj.isEmpty()) null else card("Study time by subject", "rows", "v" to subj.map { listOf(it.first, it.second) }, "f" to "span"),
        ))
    }

    private fun kon(i: Analytics.Input, month: List<LocalDate>): Map<String, Any?> {
        val by = IntArray(24)
        val days = month.count { d ->
            val ss = i.stretchesOn(d)
            ss.forEach { s -> val z = java.time.Instant.ofEpochMilli(s.end - s.minutes * 30_000L).atZone(i.zone); by[z.hour] += s.minutes }
            ss.isNotEmpty()
        }
        if (days < NEED) return soon(days)
        val best = (5..22).maxBy { by[it] + by.getOrElse(it + 1) { 0 } }
        val bins = (6..21 step 3)
        val v = bins.map { h -> ((by[h] + by[h + 1] + by[(h + 2) % 24]) / days.toFloat()).roundToInt() }
        val blocks = i.focus.filter { i.dayOf(it.startedAtUtc) in month && it.status != BlockStatus.IN_PROGRESS.name && it.plannedMinutes > 0 && it.endReason != "BLOCK_RUNNING" }
        val held = blocks.groupBy { ((it.plannedMinutes + 29) / 30).coerceIn(1, 6) }.toSortedMap()
        return page(if (hour(best).takeLast(2) == hour(best + 2).takeLast(2)) "${hour(best).substringBefore(' ')} to ${hour(best + 2)}" else "${hour(best)} to ${hour(best + 2)}", "most productive time", "Plan your hardest subject for this time.", listOfNotNull(
            card("Study time by time of day", "cols", "p" to "Average minutes per study day", "v" to v, "l" to bins.map { hour(it) }, "hi" to v.indexOf(v.max()), "u" to "min"),
            if (blocks.isEmpty()) null else card("Completed and stopped blocks", "rows", "v" to listOf(listOf("Completed", blocks.count { it.status == BlockStatus.COMPLETED.name || com.riziuzi.bamboo.core.Worked.whole(it) }), listOf("Stopped early", blocks.count { it.status != BlockStatus.COMPLETED.name && !com.riziuzi.bamboo.core.Worked.whole(it) })), "u" to "blocks"),
            if (held.size < 2) null else card("Completion rate by block length", "rows", "v" to held.map { (k, l) -> listOf(span(k * 30), (l.count { it.status == BlockStatus.COMPLETED.name } * 100f / l.size).roundToInt()) }, "f" to "pct",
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
        val long = all.filter { night(it) >= 420 }.map { n -> i.minutesOn(n.day) }
        val short = all.filter { night(it) < 420 }.map { n -> i.minutesOn(n.day) }
        val down = week.map { d -> i.sleeps.filter { i.dayOf(it.endedAtUtc!!) == d }.maxByOrNull { it.endedAtUtc!! }?.let { if (it.lockBreachCount == 0) 1 else 0 } }
        return page(span(avg), "average sleep, last 7 days", if (avg < 390) "That is too short. Go to bed 30 minutes earlier tonight." else "You sleep enough. Keep your bedtime.", listOfNotNull(
            card("Sleep times", "nights", "v" to w.mapIndexed { k, n -> n?.let { listOf((it.bed * 60).roundToInt(), (it.up * 60).roundToInt(), letter(week[k])) } }),
            if (long.isEmpty() || short.isEmpty()) null else card("Study time by sleep length", "rows", "p" to "Average on the following day", "v" to listOf(listOf("7 h or more", long.average().roundToInt()), listOf("Less than 7 h", short.average().roundToInt())), "f" to "span"),
            card("Nights without phone use", "dots", "v" to down, "l" to week.map(::letter)),
        ))
    }

    private fun toki(i: Analytics.Input, week: List<LocalDate>, month: List<LocalDate>): Map<String, Any?> {
        fun late(d: LocalDate) = i.sleeps.filter { i.dayOf(it.endedAtUtc!!) == d && it.endReason == "PUSHUPS_DONE" }.maxByOrNull { it.endedAtUtc!! }?.wakeDelaySeconds
        val all = month.mapNotNull { d -> late(d)?.let { d to it } }
        if (all.size < NEED) return soon(all.size)
        val mid = all.map { it.second }.sorted()[all.size / 2]
        val v = week.map { d -> late(d)?.let { ((it + 30) / 60).coerceAtLeast(1) } ?: 0 }
        return page(if (mid < 60) "$mid s" else plural((mid / 60f).roundToInt(), "minute"), "usual time to wake up", if (mid <= 180) "You get up fast. Well done!" else "Get up at the first ring tomorrow.", listOf(
            card("Time to wake up, in minutes", "cols", "p" to "From the alarm to the last push-up", "v" to v, "l" to week.map(::letter), "hi" to v.indexOf(v.max()), "u" to "min"),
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
                pairs += Triple(rest, com.riziuzi.bamboo.core.Worked.minutes(b), k + 1)
            }
        }
        if (days < NEED) return soon(days)
        val names = listOf("Under 10 min" to 0..9, "10 to 30 min" to 10..30, "30 min to 1 h" to 31..60, "Over 1 h" to 61..1440)
        val rest = names.mapNotNull { (n, r) -> pairs.filter { it.first in r }.takeIf { it.isNotEmpty() }?.let { n to it.map { p -> p.second }.average().roundToInt() } }
        val nth = (1..5).mapNotNull { k -> pairs.filter { it.third == k }.takeIf { it.size >= 2 }?.let { k to it.map { p -> p.second }.average().roundToInt() } }
        val best = rest.maxBy { it.second }
        return page(best.first.lowercase().replaceFirstChar { it.uppercase() }, "best break length", "Take a break before you get tired.", listOfNotNull(
            card("Study time after a break", "rows", "p" to "Average of the next block, by break length", "v" to rest.map { listOf(it.first, it.second) }, "f" to "span", "hi" to rest.indexOf(best)),
            if (nth.size < 2) null else card("Study time per block of the day", "cols", "p" to "Average minutes of the 1st, 2nd, 3rd block", "v" to nth.map { it.second }, "l" to nth.map { "${it.first}" }, "hi" to nth.indexOf(nth.maxBy { it.second }), "u" to "min"),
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
        return page("$total", if (total == 1) "phone unlock while studying, last 7 days" else "phone unlocks while studying, last 7 days", if (total == 0) "Not one unlock. Well done." else "Put the phone in another room before your next block.", listOfNotNull(
            card("Unlocks on your last study day", "day", "s" to if (blocks(last).sumOf { of(it).size } == 0) "No unlocks" else "Each line is one unlock",
                "b" to blocks(last).map { listOf(min(it.startedAtUtc, last), min(it.endedAtUtc ?: i.now, last).coerceAtLeast(min(it.startedAtUtc, last) + 5), "#7E6BD0") }, "p" to blocks(last).flatMap { b -> of(b).map { min(it.at, last) } }),
            card("Unlocks per day", "cols", "v" to per, "l" to week.map(::letter), "hi" to per.indexOf(per.max()), "u" to "times"),
            if (total == 0) null else card("When you unlock the phone", "cols", "p" to "Minutes after the start of a block", "v" to after.toList(), "l" to listOf("0–10", "10–20", "20–30", "30+"), "hi" to after.indexOfFirst { it == after.max() }, "u" to "times"),
            if (apps.isEmpty()) null else card("Apps you opened while studying", "rows", "v" to apps.entries.sortedByDescending { it.value }.take(5).map { listOf(it.key, it.value) }, "u" to "times"),
        ))
    }

    /** What grew from the work: the plants of four weeks, and the coins of this one. The island's weather has its own page. */
    private fun poko(i: Analytics.Input, week: List<LocalDate>, month: List<LocalDate>, plant: (Int) -> String): Map<String, Any?> {
        val grown = i.focus.filter { i.dayOf(it.startedAtUtc) in month && it.completedSessions > 0 }
        val days = grown.map { i.dayOf(it.startedAtUtc) }.distinct().size
        if (days < NEED) return soon(days)
        val kinds = grown.groupingBy { plant(it.plant) }.eachCount().entries.sortedByDescending { it.value }.take(5)
        val coins = week.map { d -> i.sessionsOn(d).sumOf { it.coinsAwarded } }
        return page(plural(grown.size, "plant"), "grown in the last 4 weeks", "Each completed block grows one plant.", listOfNotNull(
            card("Plants by type", "rows", "v" to kinds.map { listOf(it.key, it.value) }, "u" to "plants"),
            if (coins.sum() == 0) null else card("Coins earned per day", "cols", "v" to coins, "l" to week.map(::letter), "hi" to coins.indexOf(coins.max()), "u" to "coins"),
        ))
    }
}
