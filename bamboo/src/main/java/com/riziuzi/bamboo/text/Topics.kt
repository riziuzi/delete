package com.riziuzi.bamboo.text

import android.content.Context

/**
 * Which words of an answer name something that is studied. The word list of the meaning model stands in order of
 * how common a word is, so its first [COMMON] words are everyday language ("chosen", "commitment", "tried") and no
 * topic, except the ones in [NAMES]: "force" and "river" are everyday words too, and still something to study.
 */
object Topics {
    private const val COMMON = 5200

    private val NAMES = (
        "force forces energy cell cells atom atoms river rivers light sound heat water acid acids metal metals wave waves motion speed velocity " +
            "pressure current electricity electric electrical electronics magnetic gravity mass matter molecule molecules element elements fluid density " +
            "radiation tension mechanics mechanical chemical chemistry physics biology biological math mathematics maths algebra geometry statistics " +
            "probability equation equations function functions vector vectors matrix integer fraction percentage ratio graph graphs circle triangle angle " +
            "angles area volume logic reasoning theorem theory theories integration derivative calculus blood heart brain disease diseases plant plants " +
            "animal animals species evolution gene genes genetic protein proteins virus bacteria nutrition digestion respiration breathing skin bone " +
            "bones muscle muscles nerve cancer infection tissue grammar poem poetry poems poet novel prose literature essay vocabulary english hindi " +
            "sanskrit french german spanish latin drama fiction history war wars battle battles empire emperor king kings kingdom revolution slavery " +
            "independence colonial freedom constitution constitutional amendment parliament government law laws court courts justice rights equality " +
            "election elections democracy politics political citizen citizens citizenship congress senate president governor cabinet federal emergency " +
            "treaty communist socialist economics economy economic market markets trade tax taxes taxation budget banking inflation currency " +
            "unemployment employment finance accounting commerce marketing insurance credit debt investment stock stocks geography climate weather soil " +
            "rocks ocean oceans mountain mountains earth planet planets solar star stars space universe moon forest forests desert cave caves canal " +
            "flood agriculture agricultural environment environmental pollution conservation wildlife population migration census tourism computer " +
            "computers programming code coding software hardware network networks database algorithm algorithms security java python design " +
            "engineering machine machines circuit circuits engine satellite spectrum psychology sociology philosophy ethics religion culture music " +
            "painting architecture sculpture dance society poverty education medicine surgery anatomy diagnosis nursing pharmacy drug drugs " +
            "anxiety depression pregnancy science technology nuclear atomic carbon oxygen hydrogen iron gold silver copper steel compound compounds " +
            "solution solutions reaction reactions temperature india europe africa britain roman greek medieval ancient industry transport railway " +
            "minerals mining coal crops irrigation corruption terrorism settlement aptitude analogy syllogism permutation"
        ).split(" ").toSet()

    /** Everyday words, once [load] has read the list. Empty before that: then only the words in Analytics are left out. */
    @Volatile var everyday: Set<String> = emptySet()
        private set

    fun load(ctx: Context) {
        if (everyday.isNotEmpty()) return
        runCatching { ctx.assets.open("meaning/words.txt").bufferedReader().useLines { use(it) } }
    }

    fun use(words: Sequence<String>) { everyday = words.take(COMMON).map { it.trim() }.filter { it.length >= 4 && it !in NAMES }.toSet() }

    /** A short form such as "that's" or "couldn't" is never a topic. */
    fun names(word: String): Boolean = '\'' !in word && word !in everyday
}
