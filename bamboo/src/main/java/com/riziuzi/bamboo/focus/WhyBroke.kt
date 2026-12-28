package com.riziuzi.bamboo.focus

import android.content.Context
import com.riziuzi.bamboo.core.Analytics
import com.riziuzi.bamboo.core.BlockStatus
import com.riziuzi.bamboo.core.BlockType
import com.riziuzi.bamboo.core.EndReason
import com.riziuzi.bamboo.desk.DeskPhotos
import com.riziuzi.bamboo.desk.DeskRules
import com.riziuzi.bamboo.phone.AppGuard
import com.riziuzi.bamboo.phone.Touches
import com.riziuzi.bamboo.phone.Traces
import com.riziuzi.bamboo.text.Subjects
import com.riziuzi.bamboo.web.Choices
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * One block that broke off, as the phone saw it. [minutes]: how long it held (-1: nobody knows). [chain]: the apps that
 * followed each other in it. [pulled]: a message had just come when the phone was unlocked. [touched]: it was unlocked
 * at all. [empty]: the desk camera saw nobody at the end.
 */
data class Broke(val subject: String, val minutes: Int, val chain: List<String> = emptyList(), val pulled: Boolean = false, val touched: Boolean = true, val empty: Boolean = false)

/**
 * What Kon found. [k]: "door" (from app [a] into app [b]), "msg" (a message pulled), "tired" (the strength ends after
 * [m] to [to] minutes), "begin" (subject [a] never really started) or "room" (somebody came in). [n]: how often.
 */
data class Why(val k: String, val n: Int, val a: String = "", val b: String = "", val m: Int = 0, val to: Int = 0, val from: LocalDate? = null, val seen: Boolean = false) {
    fun active(today: LocalDate) = from != null && ChronoUnit.DAYS.between(from, today) in 0 until WhyRule.DAYS

    /** How long blocks are for this week (0: this finding does not change the length). */
    val length get() = when (k) { "tired" -> (m / 5 * 5).coerceAtLeast(15); "begin" -> 10; else -> 0 }

    fun encode() = listOf(k, n, a, b, m, to, from ?: "", if (seen) 1 else 0).joinToString("|")

    companion object {
        fun decode(s: String): Why? = s.split('|').let { f ->
            runCatching { Why(f[0], f[1].toInt(), f[2], f[3], f[4].toInt(), f[5].toInt(), f[6].takeIf { it.isNotEmpty() }?.let(LocalDate::parse), f[7] == "1") }.getOrNull()?.takeIf { it.k.isNotEmpty() }
        }
    }
}

/** Why blocks break off, from traces only. Nothing is said before the same thing was seen four times in the last ten. */
object WhyRule {
    const val TIMES = 4
    const val DAYS = 7
    private const val LAST = 10

    /** [l]: oldest first. [covered]: apps that are closed in a block anyway, so nothing is left to do about them. */
    fun of(l: List<Broke>, covered: Set<String> = emptySet()): Why? {
        val last = l.takeLast(LAST)
        last.count { it.empty && !it.touched }.let { if (it >= TIMES) return Why("room", it) }
        last.filter { it.chain.size >= 2 && it.chain.first() != it.chain.last() && it.chain.last() !in covered }.groupingBy { it.chain.first() to it.chain.last() }.eachCount()
            .maxByOrNull { it.value }?.let { (w, n) -> if (n >= TIMES) return Why("door", n, w.first, w.second) }
        last.count { it.pulled }.let { if (it >= TIMES) return Why("msg", it) }
        last.filter { it.minutes in 0..4 }.groupingBy { it.subject }.eachCount().maxByOrNull { it.value }?.let { (s, n) -> if (n >= TIMES) return Why("begin", n, s) }
        val m = last.map { it.minutes }.filter { it >= 15 }.sorted()
        val at = m.indices.maxByOrNull { i -> m.count { it in m[i]..m[i] + 5 } } ?: return null
        val group = m.filter { it in m[at]..m[at] + 5 }
        return if (group.size >= TIMES) Why("tired", group.size, m = group.first(), to = maxOf(group.last(), group.first() + 1)) else null
    }
}

/** What Kon found on this phone, and the one thing that he changes for a week because of it. */
object WhyBroke {
    private const val KEY = "why"
    private const val AFTER = "whyafter"

    /** What Kon found last; [Why.active] says whether its week still runs. */
    fun last(ctx: Context): Why? = Why.decode(Choices.text(ctx, KEY))
    fun active(ctx: Context, today: LocalDate = LocalDate.now()): Why? = last(ctx)?.takeIf { it.active(today) }

    fun seen(ctx: Context) { last(ctx)?.let { Choices.setText(ctx, KEY, it.copy(seen = true).encode()) } }

    /** "Not this week": the change ends at once, and the same thing has to be seen four times again. */
    fun stop(ctx: Context) = Choices.setText(ctx, KEY, "")

    /** The blocks that broke off after the last finding, oldest first. */
    private fun broken(ctx: Context, i: Analytics.Input, titleOf: (com.riziuzi.bamboo.data.BlockRow) -> String): List<Broke> {
        val after = Choices.time(ctx, AFTER)
        val month = i.now - 28 * 86_400_000L
        val blocks = i.blocks.filter {
            it.blockType == BlockType.FOCUS.name && (it.status == BlockStatus.MISSED.name || it.status == BlockStatus.PARTIAL.name) && it.endedAtUtc != null &&
                it.startedAtUtc > maxOf(after, month) && (it.endReason == EndReason.STOPPED_BY_STUDENT.name || it.endReason == EndReason.NO_VOICE_REPLY.name)
        }.sortedBy { it.startedAtUtc }.takeLast(10)
        if (blocks.size < WhyRule.TIMES) return emptyList()
        val chains = Traces.all(ctx)
        val pulls = Traces.pulls(ctx)
        val touches = Touches.all(ctx)
        val desk = runCatching { DeskPhotos.all(ctx) }.getOrDefault(emptyList()).filter { it.blockId != null }.groupBy { it.blockId }
        return blocks.map { b ->
            val end = b.endedAtUtc!!
            val hand = Touches.between(touches, b.startedAtUtc, end)
            // Nobody answered: when the person left is only known when the phone was in the hand.
            val left = if (b.endReason == EndReason.STOPPED_BY_STUDENT.name) end else hand.firstOrNull()?.at
            val looks = desk[b.clientEventId].orEmpty().filter { it.result == "yes" || it.result == "no" }.sortedBy { it.timeMs }.takeLast(2)
            Broke(titleOf(b), left?.let { ((it - b.startedAtUtc) / 60_000L).toInt() } ?: -1, chains[b.clientEventId].orEmpty(), b.clientEventId in pulls, hand.isNotEmpty(), looks.size == 2 && looks.all { it.result == "no" })
        }
    }

    /** Looks once more. A new finding begins its week today, and its one change is made. */
    fun look(ctx: Context, i: Analytics.Input, today: LocalDate, titleOf: (com.riziuzi.bamboo.data.BlockRow) -> String): Why? {
        active(ctx, today)?.let { return it }
        val l = broken(ctx, i, titleOf)
        val covered = if (Choices.on(ctx, "block")) l.mapNotNull { it.chain.lastOrNull() }.filter { AppGuard.blocked(ctx, it) }.toSet() else emptySet()
        val w = WhyRule.of(l, covered)?.copy(from = today) ?: return null
        Choices.setText(ctx, KEY, w.encode())
        Choices.setTime(ctx, AFTER, i.now)
        if (w.k == "tired" || (w.k == "begin" && Subjects.chosen(ctx) == w.a)) length(ctx, w)
        return w
    }

    private fun length(ctx: Context, w: Why) = ctx.getSharedPreferences("ui", Context.MODE_PRIVATE).edit().putInt("minutes", w.length).apply()

    /** A subject was chosen on Home: the one that never got started begins small. */
    fun chosen(ctx: Context, subject: String?) { active(ctx)?.takeIf { it.k == "begin" && it.a == subject }?.let { length(ctx, it) } }

    /** App [to] came to the front straight after [from], in a block: is this the door that Kon stands in? */
    fun door(ctx: Context, from: String?, to: String): Boolean = active(ctx)?.let { it.k == "door" && it.a == from && it.b == to } == true

    /** Somebody was called away from the desk: the clock waits, and it goes on when they sit down again. */
    fun desk(ctx: Context, act: DeskRules.Act, block: String?) {
        val held = Choices.text(ctx, "whyhold")
        val pause = FocusEngine.pauseState(ctx).value
        when (act) {
            DeskRules.Act.AWAY -> if (block != null && pause == null && active(ctx)?.k == "room") { Choices.setText(ctx, "whyhold", block); FocusService.hold(ctx) }
            DeskRules.Act.STILL_AWAY -> if (pause != null && pause.blockId == held) FocusService.hold(ctx)
            // Back at the desk, or away for so long that the camera gave up: the clock goes on, and the next question decides.
            DeskRules.Act.RESUME, DeskRules.Act.GIVE_UP -> { if (pause != null && pause.blockId == held) FocusService.resume(ctx); Choices.setText(ctx, "whyhold", "") }
            else -> {}
        }
    }
}
