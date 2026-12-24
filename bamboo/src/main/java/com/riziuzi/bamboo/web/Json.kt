package com.riziuzi.bamboo.web

/** Writes maps, lists, numbers and words as JSON (plain Kotlin, so the state of the screens can be tested without Android). */
internal object Json {
    fun of(v: Any?): String = StringBuilder().also { put(it, v) }.toString()

    private fun put(o: StringBuilder, v: Any?) {
        when (v) {
            null -> o.append("null")
            is Boolean -> o.append(if (v) "1" else "0")
            is Float -> num(o, v.toDouble())
            is Double -> num(o, v)
            is Number -> o.append(v.toString())
            is Map<*, *> -> {
                o.append('{')
                var first = true
                v.forEach { (k, x) -> if (!first) o.append(','); first = false; text(o, k.toString()); o.append(':'); put(o, x) }
                o.append('}')
            }
            is Iterable<*> -> {
                o.append('[')
                var first = true
                v.forEach { x -> if (!first) o.append(','); first = false; put(o, x) }
                o.append(']')
            }
            else -> text(o, v.toString())
        }
    }

    private fun num(o: StringBuilder, d: Double) {
        if (d.isNaN() || d.isInfinite()) { o.append('0'); return }
        val r = Math.round(d * 1000) / 1000.0
        if (r == Math.floor(r)) o.append(r.toLong()) else o.append(r)
    }

    private fun text(o: StringBuilder, s: String) {
        o.append('"')
        s.forEach { c ->
            when {
                c == '"' -> o.append("\\\"")
                c == '\\' -> o.append("\\\\")
                c == '<' || c < ' ' || c == '\u2028' || c == '\u2029' -> o.append("\\u%04x".format(c.code))
                else -> o.append(c)
            }
        }
        o.append('"')
    }
}
