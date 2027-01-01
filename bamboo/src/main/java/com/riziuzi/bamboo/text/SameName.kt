package com.riziuzi.bamboo.text

import org.json.JSONArray
import org.json.JSONObject

/**
 * Names that mean the same subject count together: capital letters make no difference, nor an "s" at the end, and two names
 * that are alike to 90 of 100 are one. Names that differ in a number stay two. What the student joins or separates by hand
 * stands above all of this. Pure; the numbers themselves are never changed, only where they are counted.
 */
object SameName {
    const val ENOUGH = 90

    /** One subject as it is counted: [name] is the one with the most minutes, [all] every name in it with its minutes. */
    data class Group(val name: String, val all: List<Pair<String, Int>>)

    /** What the student decided: pairs of names, in small letters. */
    data class Own(val join: Set<Set<String>> = emptySet(), val apart: Set<Set<String>> = emptySet()) {
        fun text(): String = JSONObject().put("join", list(join)).put("apart", list(apart)).toString()
        private fun list(s: Set<Set<String>>) = JSONArray().apply { s.forEach { p -> put(JSONArray().apply { p.forEach { put(it) } }) } }

        companion object {
            fun of(s: String): Own = runCatching {
                val o = JSONObject(s)
                fun read(k: String) = o.optJSONArray(k)?.let { a -> (0 until a.length()).map { i -> a.getJSONArray(i).let { p -> (0 until p.length()).map { p.getString(it) }.toSet() } }.filter { it.size == 2 }.toSet() }.orEmpty()
                Own(read("join"), read("apart"))
            }.getOrDefault(Own())
        }
    }

    fun key(s: String) = s.trim().lowercase().replace(Regex("\\s+"), " ")

    /** How alike two names are, 0..100: twice the letters that stand in both in the same order, out of all letters. */
    fun like(a: String, b: String): Int {
        val x = key(a)
        val y = key(b)
        return if (x.isEmpty() && y.isEmpty()) 100 else 200 * common(x, y) / (x.length + y.length)
    }

    /** The letters of the longest piece that both hold, and of what matches to its left and right. */
    private fun common(a: String, b: String): Int {
        var best = 0; var at = 0; var bt = 0
        for (i in a.indices) for (j in b.indices) {
            var n = 0
            while (i + n < a.length && j + n < b.length && a[i + n] == b[j + n]) n++
            if (n > best) { best = n; at = i; bt = j }
        }
        return if (best == 0) 0 else best + common(a.substring(0, at), b.substring(0, bt)) + common(a.substring(at + best), b.substring(bt + best))
    }

    fun same(a: String, b: String): Boolean {
        val x = key(a)
        val y = key(b)
        if (x == y) return true
        if (x.filter(Char::isDigit) != y.filter(Char::isDigit)) return false
        return x.removeSuffix("s") == y.removeSuffix("s") || like(x, y) >= ENOUGH
    }

    fun groups(minutes: Map<String, Int>, own: Own): List<Group> {
        val names = minutes.entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key }).map { it.key }
        val sets = mutableListOf<MutableList<String>>()
        for (n in names) {
            val home = sets.firstOrNull { s -> same(s[0], n) && s.none { setOf(key(it), key(n)) in own.apart } }
            if (home != null) home += n else sets += mutableListOf(n)
        }
        for (p in own.join) {
            val two = sets.filter { s -> s.any { key(it) in p } }
            if (two.size == 2) { two[0] += two[1]; sets.removeAll { it === two[1] } }
        }
        return sets.map { s -> s.sortedWith(compareByDescending<String> { minutes.getValue(it) }.thenBy { it }).let { l -> Group(l[0], l.map { it to minutes.getValue(it) }) } }
            .sortedByDescending { g -> g.all.sumOf { it.second } }
    }

    /** The two groups of [a] and [b] count together from now on. */
    fun join(groups: List<Group>, own: Own, a: String, b: String): Own {
        fun names(n: String) = (groups.firstOrNull { g -> g.all.any { key(it.first) == key(n) } }?.all?.map { key(it.first) } ?: listOf(key(n))).toSet()
        val x = names(a)
        val y = names(b)
        if (key(a) == key(b)) return own
        return Own(own.join + setOf(setOf(key(a), key(b))), own.apart.filterNot { p -> p.any { it in x } && p.any { it in y } }.toSet())
    }

    /** [n] stands for itself from now on. */
    fun apart(groups: List<Group>, own: Own, n: String): Own {
        val k = key(n)
        val others = groups.firstOrNull { g -> g.all.any { key(it.first) == k } }?.all.orEmpty().map { key(it.first) }.filter { it != k }
        return Own(own.join.filterNot { k in it }.toSet(), own.apart + others.map { setOf(k, it) })
    }
}
