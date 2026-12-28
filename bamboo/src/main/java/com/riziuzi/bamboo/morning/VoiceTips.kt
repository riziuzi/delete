package com.riziuzi.bamboo.morning

/** What is said on the last page: first what was good, then the one thing that helps most next time. */
object VoiceTips {
    fun good(v: VoicePoints): String = when (listOf("loud" to v.loud, "steady" to v.steady, "flow" to v.flow, "ends" to v.ends).maxBy { it.second }.first) {
        "loud" -> "Your voice filled the room."
        "steady" -> "You kept every sentence strong until the last word."
        "flow" -> "You read it in one breath, without stopping."
        else -> "Your sentences ended like a decision, not like a question."
    }

    fun next(v: VoicePoints): String {
        val low = listOf("loud" to v.loud, "steady" to v.steady, "flow" to v.flow, "pace" to v.pace, "ends" to v.ends).minBy { it.second }
        if (low.second > .82f) return "Do it like this again tomorrow."
        return when (low.first) {
            "loud" -> "Tomorrow, say it so loud that somebody at the door can hear it."
            "steady" -> "You got quieter at the end of the lines. Tomorrow, keep the last word as strong as the first."
            "flow" -> "You stopped inside the lines. Tomorrow, take a breath first, and then read the whole line."
            "pace" -> if (v.wordsPerMinute > 150) "You were quick. Tomorrow, give every line a little more time." else "You were very slow. Tomorrow, read it as if you told it to a friend."
            else -> "Some lines went up at the end and sounded like a question. Tomorrow, let your voice fall."
        }
    }
}
