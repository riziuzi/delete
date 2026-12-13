package com.riziuzi.bamboo.text

/**
 * Things you can say in a check-in besides what you studied:
 * "break 10 minute" / "das minute ka break", "aaj ke liye bas", "subject badlo History", "wapas aa gaya".
 */
object VoiceCommands {
    sealed interface Command
    data class Break(val minutes: Int) : Command
    data object StopForToday : Command
    data class Switch(val subject: String) : Command
    data object Back : Command

    private val STOP = listOf(
        "aaj ke liye bas", "bas aaj ke liye", "aaj ke liye itna", "aaj ka khatam", "aaj ke liye khatam", "aaj bas itna",
        "done for today", "that's it for today", "thats it for today", "enough for today", "stop for today",
        "padhai band karo", "padhai khatam", "stop studying", "end the session",
    )
    private val BACK = listOf("wapas aa gaya", "wapas aa gayi", "vapas aa gaya", "vapas aa gayi", "main wapas", "i'm back", "i am back", "im back", "back to study")
    private val SWITCH = listOf("subject badlo", "subject badal", "subject change", "change subject", "change to", "switch to", "padhunga", "padhungi", "padhenge", "shuru karta", "shuru karti", "shuru karenge")
    private val BREAK_WORDS = listOf("break", "brake", "aaram", "rest")

    private val NUMBERS = mapOf(
        "ek" to 1, "do" to 2, "teen" to 3, "char" to 4, "chaar" to 4, "paanch" to 5, "panch" to 5, "chhe" to 6, "saat" to 7,
        "aath" to 8, "nau" to 9, "das" to 10, "dus" to 10, "pandrah" to 15, "pandra" to 15, "bees" to 20, "pachees" to 25,
        "tees" to 30, "chalis" to 40, "chaalis" to 40, "pachas" to 50,
        "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5, "ten" to 10, "fifteen" to 15, "twenty" to 20,
        "twenty five" to 25, "thirty" to 30, "forty" to 40, "forty five" to 45,
    )

    fun parse(text: String, subjects: List<String>): Command? {
        val t = " " + text.lowercase().replace(Regex("[^a-z0-9' ]"), " ").replace(Regex("\\s+"), " ").trim() + " "
        if (STOP.any { t.contains(" $it ") || t.contains(" $it") && t.trimEnd().endsWith(it) }) return StopForToday
        val hasBreak = BREAK_WORDS.any { Regex("\\b$it\\b").containsMatchIn(t) } && !t.contains("break even") && !t.contains("breakeven")
        if (hasBreak) return Break(minutes(t) ?: 10)
        if (BACK.any { t.contains(it) }) return Back
        if (SWITCH.any { t.contains(it) }) {
            // The subject named last is the one to switch to.
            val found = subjects.mapNotNull { s ->
                val i = t.lastIndexOf(" " + s.lowercase() + " ")
                if (i >= 0) i to s else null
            }.maxByOrNull { it.first }
            if (found != null) return Switch(found.second)
        }
        return null
    }

    /** "10 minute", "das minute", "half an hour", "aadha ghanta", "1 hour", "ek ghanta". */
    fun minutes(t: String): Int? {
        Regex("(\\d+)\\s*(min|mins|minute|minutes|minat|mint)\\b").find(t)?.let { return it.groupValues[1].toInt().coerceIn(1, 180) }
        Regex("(\\d+)\\s*(ghanta|ghante|hour|hours|hr|hrs)\\b").find(t)?.let { return (it.groupValues[1].toInt() * 60).coerceIn(1, 180) }
        if (t.contains("aadha ghanta") || t.contains("adha ghanta") || t.contains("half an hour") || t.contains("half hour")) return 30
        if (t.contains("dedh ghanta")) return 90
        // Number words, longest first so "forty five" wins over "five".
        for ((w, n) in NUMBERS.entries.sortedByDescending { it.key.length }) {
            if (Regex("\\b$w\\s+(min|mins|minute|minutes|minat|mint)\\b").containsMatchIn(t)) return n
            if (Regex("\\b$w\\s+(ghanta|ghante|hour|hours)\\b").containsMatchIn(t)) return (n * 60).coerceAtMost(180)
        }
        if (t.contains("an hour") || t.contains("ek ghanta")) return 60
        return null
    }
}
