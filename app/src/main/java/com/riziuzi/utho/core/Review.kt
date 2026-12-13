package com.riziuzi.utho.core

/**
 * The night check ("Check today"): every stretch of a day's study, marked
 * sure (counted), not sure (a check-in got no answer) or not counted (phone in use, said no, away from the desk).
 */
object Review {
    enum class Kind { SURE, UNSURE, NOT_COUNTED }

    const val MIN_ROW_MS = 60_000L

    /**
     * One line of the check. [ms] is the time it stands for (gaps already taken out).
     * UNSURE lines carry either [checkInMs] (a check-in still waiting inside a running session) or
     * [stopped] = true (the stretch a session lost when a check-in got no answer). NOT_COUNTED lines carry the [gap].
     */
    data class Row(
        val kind: Kind,
        val startMs: Long,
        val endMs: Long,
        val ms: Long,
        val topic: String,
        val sessionId: Long,
        val source: String = "manual",
        val checkInMs: Long? = null,
        val stopped: Boolean = false,
        val gap: Gap? = null,
    )

    data class Day(val rows: List<Row>) {
        val sureMs: Long get() = rows.filter { it.kind == Kind.SURE }.sumOf { it.ms }
        val unsureMs: Long get() = rows.filter { it.kind == Kind.UNSURE }.sumOf { it.ms }
        val notCountedMs: Long get() = rows.filter { it.kind == Kind.NOT_COUNTED }.sumOf { it.ms }
        val unsure: List<Row> get() = rows.filter { it.kind == Kind.UNSURE }
    }

    /** The topic being studied at the end of the session's notes (what a stretch after the last one would be). */
    fun lastTopic(s: StudySession): String {
        var t = s.subject
        for (c in s.checkIns.sortedBy { it.timeMs }) {
            if (c.kind != CheckInKind.MISSED) t = c.topic ?: t
        }
        return t
    }

    fun day(sessions: List<StudySession>, from: Long, to: Long, nowMs: Long): Day {
        val rows = mutableListOf<Row>()
        for (s in sessions) {
            val end = s.endMs ?: nowMs
            val last = maxOf(end, s.unansweredMs ?: end)
            if (last <= from || s.startMs >= to) continue

            // Counted stretches, joined when they follow on with the same topic.
            val sure = mutableListOf<Row>()
            for (seg in Stats.segments(s, nowMs)) {
                val a = maxOf(seg.startMs, from)
                val b = minOf(seg.endMs, to)
                if (b <= a) continue
                val prev = sure.lastOrNull()
                if (prev != null && prev.endMs == a && prev.topic == seg.topic) {
                    sure[sure.lastIndex] = prev.copy(endMs = b, ms = prev.ms + (b - a))
                } else {
                    sure += Row(Kind.SURE, a, b, b - a, seg.topic, s.id, s.source)
                }
            }
            rows += sure

            // A check-in still waiting for its answer inside a running session.
            var topic = s.subject
            var confirmedAt = s.startMs
            for (c in s.checkIns.sortedBy { it.timeMs }) {
                val t = c.timeMs.coerceIn(s.startMs, end)
                if (c.kind == CheckInKind.MISSED) {
                    val pieces = Stats.subtractGaps(listOf(Stats.Segment(confirmedAt, t, topic)), s.gaps)
                    val ms = pieces.sumOf { (minOf(it.endMs, to) - maxOf(it.startMs, from)).coerceAtLeast(0) }
                    if (ms > 0) rows += Row(Kind.UNSURE, maxOf(confirmedAt, from), minOf(t, to), ms, topic, s.id, s.source, checkInMs = c.timeMs)
                } else {
                    topic = c.topic ?: topic
                }
                confirmedAt = maxOf(confirmedAt, t)
            }

            // The stretch a session lost when a check-in got no answer.
            val u = s.unansweredMs
            if (u != null && s.endMs != null && u > s.endMs) {
                val a = maxOf(s.endMs, from)
                val b = minOf(u, to)
                if (b > a) rows += Row(Kind.UNSURE, a, b, b - a, lastTopic(s), s.id, s.source, stopped = true)
            }

            // Not counted: phone use and away inside the session; "said no" wherever it was.
            for (g in s.gaps) {
                if (g.counted) continue
                val inside = g.reason != "said-no"
                val a = maxOf(g.startMs, from, if (inside) s.startMs else Long.MIN_VALUE)
                val b = minOf(g.endMs, to, if (inside) end else Long.MAX_VALUE)
                if (b > a) rows += Row(Kind.NOT_COUNTED, a, b, b - a, topicAt(s, g.startMs), s.id, s.source, gap = g)
            }
        }
        // Under a minute of sure or not-counted time is noise ("Polity · 0 min" right after Start).
        val shown = rows.filter { it.kind == Kind.UNSURE || it.ms >= MIN_ROW_MS }
        return Day(shown.sortedWith(compareBy({ it.startMs }, { it.kind.ordinal })))
    }

    /** The topic the session was on at [t]. */
    fun topicAt(s: StudySession, t: Long): String {
        var topic = s.subject
        for (c in s.checkIns.sortedBy { it.timeMs }) {
            if (c.timeMs > t) {
                // A note tags the time before it, so a later answer names this stretch.
                if (c.kind == CheckInKind.SPOKEN) return c.topic ?: topic
                break
            }
            if (c.kind != CheckInKind.MISSED) topic = c.topic ?: topic
        }
        return topic
    }
}
