package com.riziuzi.bamboo.voice

/** The few words a check-in understands as commands rather than an answer (☰ › Voice › Voice commands). */
object CheckInCommands {
    enum class Cmd { START_OVER, CANCEL, DONE }

    val SAID = listOf("start over", "cancel", "… done", "stop for today")

    private fun clean(s: String) = s.lowercase().replace(Regex("[^a-z ]"), " ").trim().replace(Regex(" +"), " ")

    /** The command in [pieces] (everything heard), or null for an answer. */
    fun of(pieces: List<String>): Cmd? {
        val all = clean(pieces.joinToString(" "))
        return when {
            all == "start over" || all == "start again" -> Cmd.START_OVER
            all == "cancel" -> Cmd.CANCEL
            all.endsWith(" done") && all.length > 5 -> Cmd.DONE
            else -> null
        }
    }

    /** [pieces] with a closing "done" taken off. */
    fun withoutDone(pieces: List<String>): List<String> {
        if (pieces.isEmpty()) return pieces
        val last = pieces.last().trimEnd().removeSuffix(".").trimEnd()
        val cut = Regex("(?i)\\s*\\bdone$").replace(last, "").trimEnd()
        return (pieces.dropLast(1) + cut).filter { it.isNotBlank() }
    }
}
