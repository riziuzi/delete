package com.riziuzi.bamboo.text

/**
 * "Did you do this half hour?": an honest yes or no, in English, Hindi and the mix. Anything that says what was done
 * is an answer of its own ("no, I did chemistry instead" is work), and "not finished yet" is work too; only a plain
 * no ("no", "nahi", "I was on my phone") says that the half hour did not happen.
 */
object YesNo {
    enum class Said { YES, NO }

    private val YES = setOf("yes", "yeah", "yep", "yup", "ya", "haan", "han", "haa", "haanji", "ji", "hmm", "sure", "done", "ok", "okay", "हाँ", "हां", "जी")
    private val YES_PHRASES = listOf("yes i did", "i did", "ho gaya", "ho gya", "kar liya", "kar lia", "haan ji", "ji haan", "of course", "हो गया", "कर लिया")
    private val NO = setOf("no", "nope", "nah", "nahi", "nahin", "nai", "na", "नहीं", "ना")
    private val NOT_DONE = listOf(
        "i did not", "i didn't", "i didnt", "didn't do", "didnt do", "did not do", "didn't study", "did not study", "didnt study", "didn't work", "did not work", "haven't done", "havent done",
        "wasn't studying", "was not studying", "wasn't working", "was not working", "not really", "nothing", "kuch nahi", "kuch nahin", "nahi kiya", "nahin kiya", "nahi padha", "nahin padha",
        "nahi hua", "nahin hua", "nahi ho paya", "nahi kar paya", "nahi kar payi", "kiya nahi", "padha nahi", "hua nahi", "नहीं किया", "नहीं पढ़ा", "नहीं हुआ", "कुछ नहीं",
    )
    private val AWAY = listOf("on my phone", "phone chala", "so gaya", "so gayi", "fell asleep", "i slept", "was sleeping", "time waste", "wasted", "distracted", "scrolling")
    private val WORKED = Regex("\\b(did|studied|read|revised|solved|finished|completed|wrote|learned|learnt|practised|practiced|worked|padha|padhi|padhai|kiya|likha|solve|revise|chapter|questions?|lecture|notes)\\b|पढ़ा|किया|लिखा")
    private val PARTLY = listOf("not finished", "not complete", "not completed", "didn't finish", "did not finish", "didnt finish", "haven't finished", "pura nahi", "poora nahi", "khatam nahi", "half")

    /** Whether [text] is a plain yes or a plain no; null when it is an answer with something in it. */
    fun of(text: String): Said? {
        val t = " " + text.lowercase().replace('’', '\'').replace(Regex("[^\\p{L}\\p{M}\\p{N}' ]"), " ").replace(Regex("\\s+"), " ").trim()
            .replace(Regex("\\bkuch (bhi )?(nahin?)\\b"), "$2").replace(Regex("कुछ (भी )?नहीं"), "नहीं") + " "
        val w = t.trim().split(' ').filter { it.isNotEmpty() }
        if (w.isEmpty()) return null
        if (PARTLY.any { t.contains(" $it") }) return null
        val denied = NOT_DONE.any { t.contains(" $it ") }
        // What is left once the "didn't" part is out: does it still say some work was done?
        var rest = t
        NOT_DONE.sortedByDescending { it.length }.forEach { rest = rest.replace(" $it ", " ") }
        val worked = WORKED.containsMatchIn(rest)
        if ((denied || w[0] in NO || (w.last() in NO && w.size <= 3)) && !worked) return Said.NO
        if (AWAY.any { t.contains(" $it") } && !worked) return Said.NO
        if (w.size <= 4 && (w.all { it in YES } || (w[0] in YES && w.size <= 2 && w.drop(1).all { it in YES }) || YES_PHRASES.any { t.trim() == it || (w[0] in YES && t.trim() == "${w[0]} $it") })) return Said.YES
        return null
    }
}
