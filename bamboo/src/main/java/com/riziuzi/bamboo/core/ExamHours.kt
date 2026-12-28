package com.riziuzi.bamboo.core

import kotlin.math.roundToInt

/**
 * How many hours of study each subject of an exam needs. No exam office publishes this. The numbers come from published
 * study plans, they differ a lot from one website to the next, and so the student can change every one of them.
 */
object ExamHours {
    /** One subject of a study plan: its hours (or its hours a day), and the names students give it. */
    private class Part(val hours: Float, vararg val names: String)

    /** [daily]: the hours are for one day, and the plan runs until the exam. */
    private class Plan(val daily: Boolean, vararg val parts: Part)

    // gatenotes.org, plan for four months, 705 hours
    private val GATE = Plan(false,
        Part(135f, "math", "mathematics", "discrete", "engineering math", "probability", "linear algebra", "em", "dm"), Part(90f, "operating system", "os"), Part(90f, "network", "networks", "cn"),
        Part(70f, "programming", "data structure", "data structures", "ds", "dsa", "c programming"), Part(70f, "algorithm", "algorithms", "algo", "dsa"), Part(60f, "aptitude", "ga", "verbal", "reasoning"),
        Part(45f, "digital", "digital logic", "dld"), Part(45f, "computer organization", "computer organisation", "architecture", "coa", "co"), Part(40f, "database", "databases", "dbms", "sql"),
        Part(40f, "theory of computation", "automata", "toc"), Part(20f, "compiler", "compilers", "compiler design", "cd"))
    // upsc.ai: days of about seven hours, 2,310 hours
    private val PRELIMS = Plan(false,
        Part(437f, "history", "art and culture", "culture"), Part(403f, "polity", "governance", "constitution"), Part(368f, "geography"), Part(368f, "economy", "economics"), Part(315f, "current affairs", "current", "newspaper"),
        Part(210f, "environment", "ecology"), Part(210f, "science", "science and technology", "technology"))
    // The same source for Mains: general studies 135 days, optional 90, essay 25, answer writing 35
    private val MAINS = Plan(false, Part(945f, "polity", "history", "geography", "economy", "ethics", "society", "general studies", "gs", "environment", "science", "international relations"), Part(630f, "optional"), Part(175f, "essay"), Part(245f, "answer writing"))
    // oswaalbooks.com: hours a day
    private val NEET = Plan(true, Part(2.75f, "biology", "botany", "zoology", "bio"), Part(2.5f, "physics"), Part(2.25f, "chemistry", "chem", "organic", "inorganic"))
    // sathee.iitk.ac.in: the same time for each of the three; six hours a day together
    private val JEE = Plan(true, Part(2f, "physics"), Part(2f, "chemistry", "chem", "organic", "inorganic"), Part(2f, "math", "maths", "mathematics", "calculus", "algebra"))
    // oliveboard.in: hours a day
    private val SSC = Plan(true, Part(2f, "math", "maths", "quant", "quantitative", "arithmetic"), Part(1.5f, "reasoning"), Part(1.5f, "english"), Part(1f, "general awareness", "general knowledge", "gk", "ga", "current affairs"), Part(1f, "revision", "mock", "mocks"))

    private fun plan(exam: String): Plan? {
        val n = exam.lowercase()
        fun has(vararg w: String) = w.any { Regex("\\b$it\\b").containsMatchIn(n) }
        return when {
            n.isBlank() -> null
            has("upsc", "ias", "ips", "civil") && has("mains") -> MAINS
            has("upsc", "ias", "ips", "prelims", "prelim", "civil") -> PRELIMS
            has("neet") -> NEET
            has("jee") -> JEE
            // The other papers of GATE have other subjects.
            has("gate") && !Regex("\\b(me|ee|ec|ece|ce|civil|mechanical|electrical|electronics|da)\\b").containsMatchIn(n) -> GATE
            has("ssc", "cgl") -> SSC
            else -> null
        }
    }

    private fun Part.fits(subject: String): Boolean = subject.lowercase().trim().let { s -> names.any { it == s || Regex("\\b${Regex.escape(it)}s?\\b").containsMatchIn(s) } }

    /**
     * The hours that each of [subjects] needs in the [days] of the whole preparation. Several subjects of the student that
     * belong to the same part share its hours. [mine]: what the student changed. A subject nobody knows is not in the answer.
     */
    fun need(exam: String, subjects: Collection<String>, days: Int, mine: Map<String, Int> = emptyMap()): Map<String, Int> {
        val out = LinkedHashMap<String, Float>()
        plan(exam)?.let { p ->
            for (q in p.parts) {
                val l = subjects.filter { q.fits(it) }
                l.forEach { out[it] = (out[it] ?: 0f) + q.hours * (if (p.daily) days.coerceAtLeast(1) else 1) / l.size }
            }
        }
        return subjects.mapNotNull { s -> (mine[s] ?: out[s]?.roundToInt())?.takeIf { it > 0 }?.let { s to it } }.toMap()
    }

    /** One subject on the way to the exam, in hours: done, needed, and what will be done on the day of the exam. */
    data class Way(val subject: String, val done: Float, val need: Int, val reach: Float) {
        val short get() = (need - reach).coerceAtLeast(0f)
    }

    /**
     * [done]: hours so far, [week]: hours a week lately. Going on like this, so much is done on the exam day. More than
     * needed is never counted, because more of one subject does not replace another one.
     */
    fun way(need: Map<String, Int>, done: Map<String, Float>, week: Map<String, Float>, daysLeft: Int): List<Way> = need.map { (s, n) ->
        val d = done[s] ?: 0f
        Way(s, d.coerceAtMost(n.toFloat()), n, (d + (week[s] ?: 0f) * daysLeft / 7f).coerceAtMost(n.toFloat()))
    }.sortedWith(compareByDescending<Way> { it.short }.thenByDescending { it.need })

    /** How many minutes more on each of [on] days a week bring [short] hours until the exam, in steps of five. */
    fun more(short: Float, daysLeft: Int, on: Int = 4): Int = (short * 60f / (daysLeft / 7f).coerceAtLeast(1f) / on / 5f).let { kotlin.math.ceil(it.toDouble()).toInt() * 5 }

    /** "Polity=120;Maths=90", as the student typed it. */
    fun read(s: String): Map<String, Int> = s.split(';').mapNotNull { q -> q.substringBeforeLast('=', "").takeIf { it.isNotBlank() }?.let { n -> q.substringAfterLast('=').toIntOrNull()?.let { n to it } } }.toMap()
    fun write(m: Map<String, Int>): String = m.entries.joinToString(";") { "${it.key.replace(Regex("[;=]"), " ")}=${it.value}" }
}
