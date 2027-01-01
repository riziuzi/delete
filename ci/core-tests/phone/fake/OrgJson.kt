package org.json

class JSONException(m: String) : Exception(m)

private class Reader(val s: String) {
    var i = 0
    fun ws() { while (i < s.length && s[i].isWhitespace()) i++ }
    fun bad(m: String): Nothing = throw JSONException("$m at $i of $s")
    fun value(): Any? {
        ws(); if (i >= s.length) bad("End")
        return when (s[i]) {
            '{' -> { i++; val o = JSONObject(); ws(); if (s[i] == '}') { i++; return o }
                while (true) { ws(); val k = value() as? String ?: bad("Key"); ws(); if (s[i++] != ':') bad(":"); o.put0(k, value()); ws(); when (s[i++]) { ',' -> {} '}' -> return o; else -> bad("}") } }
                @Suppress("UNREACHABLE_CODE") o }
            '[' -> { i++; val a = JSONArray(); ws(); if (s[i] == ']') { i++; return a }
                while (true) { a.put(value()); ws(); when (s[i++]) { ',' -> {} ']' -> return a; else -> bad("]") } }
                @Suppress("UNREACHABLE_CODE") a }
            '"' -> { i++; val b = StringBuilder()
                while (true) { val c = s[i++]; if (c == '"') break
                    if (c == '\\') when (val e = s[i++]) { 'n' -> b.append('\n'); 't' -> b.append('\t'); 'r' -> b.append('\r'); 'b' -> b.append('\b'); 'f' -> b.append('\u000c'); 'u' -> { b.append(s.substring(i, i + 4).toInt(16).toChar()); i += 4 }; else -> b.append(e) } else b.append(c) }
                b.toString() }
            else -> { val f = i; while (i < s.length && s[i] !in ",]}: \n\r\t") i++
                when (val w = s.substring(f, i)) { "null" -> JSONObject.NULL; "true" -> true; "false" -> false
                    else -> w.toIntOrNull() ?: w.toLongOrNull() ?: w.toDoubleOrNull() ?: bad("Word $w") } }
        }
    }
}

private fun num(v: Any?): Number? = when (v) { is Number -> v; is String -> v.toDoubleOrNull(); else -> null }
private fun str(v: Any?): String = when (v) {
    null, JSONObject.NULL -> "null"
    is String -> JSONObject.quote(v)
    is Double -> if (v == Math.rint(v) && Math.abs(v) < 1e15) v.toLong().toString() else v.toString()
    is Float -> str(v.toDouble())
    is Map<*, *> -> JSONObject(v).toString()
    is Collection<*> -> JSONArray(v).toString()
    else -> v.toString()
}

class JSONObject() {
    private val m = LinkedHashMap<String, Any?>()
    constructor(s: String) : this() { val o = Reader(s).value() as? JSONObject ?: throw JSONException("Not an object: $s"); m.putAll(o.m) }
    constructor(map: Map<*, *>) : this() { map.forEach { (k, v) -> m["$k"] = v } }
    internal fun put0(k: String, v: Any?) { m[k] = v }
    fun put(k: String, v: Any?): JSONObject { if (v == null) m.remove(k) else m[k] = v; return this }
    fun has(k: String) = k in m
    fun isNull(k: String) = m[k] == null || m[k] === NULL
    fun remove(k: String): Any? = m.remove(k)
    fun length() = m.size
    fun keys(): Iterator<String> = m.keys.toList().iterator()
    fun opt(k: String): Any? = m[k]
    fun get(k: String): Any = m[k] ?: throw JSONException("No value for $k")
    fun getString(k: String): String = get(k).toString()
    fun getInt(k: String): Int = num(get(k))?.toInt() ?: throw JSONException("$k is no number")
    fun getLong(k: String): Long = num(get(k))?.toLong() ?: throw JSONException("$k is no number")
    fun getDouble(k: String): Double = num(get(k))?.toDouble() ?: throw JSONException("$k is no number")
    fun getBoolean(k: String): Boolean = optBool(get(k)) ?: throw JSONException("$k is no yes or no")
    fun getJSONArray(k: String) = get(k) as? JSONArray ?: throw JSONException("$k is no list")
    fun getJSONObject(k: String) = get(k) as? JSONObject ?: throw JSONException("$k is no object")
    fun optString(k: String, d: String = ""): String = m[k]?.toString() ?: d
    fun optInt(k: String, d: Int = 0): Int = num(m[k])?.toInt() ?: d
    fun optLong(k: String, d: Long = 0L): Long = num(m[k])?.toLong() ?: d
    fun optDouble(k: String, d: Double = Double.NaN): Double = num(m[k])?.toDouble() ?: d
    private fun optBool(v: Any?): Boolean? = when (v) { is Boolean -> v; is String -> v.lowercase().toBooleanStrictOrNull(); else -> null }
    fun optBoolean(k: String, d: Boolean = false): Boolean = optBool(m[k]) ?: d
    fun optJSONArray(k: String) = m[k] as? JSONArray
    fun optJSONObject(k: String) = m[k] as? JSONObject
    override fun toString() = m.entries.joinToString(",", "{", "}") { quote(it.key) + ":" + str(it.value) }

    companion object {
        @JvmField val NULL: Any = object { override fun toString() = "null" }
        fun quote(s: String?): String = buildString {
            append('"'); s.orEmpty().forEach { c -> when { c == '"' -> append("\\\""); c == '\\' -> append("\\\\"); c == '\n' -> append("\\n"); c == '\r' -> append("\\r"); c == '\t' -> append("\\t"); c < ' ' -> append("\\u%04x".format(c.code)); else -> append(c) } }; append('"')
        }
    }
}

class JSONArray() {
    private val l = ArrayList<Any?>()
    constructor(s: String?) : this() { val a = Reader(s ?: throw NullPointerException()).value() as? JSONArray ?: throw JSONException("Not a list: $s"); l.addAll(a.l) }
    constructor(c: Collection<*>) : this() { l.addAll(c) }
    fun put(v: Any?): JSONArray { l.add(v); return this }
    fun length() = l.size
    fun opt(i: Int): Any? = l.getOrNull(i)
    fun get(i: Int): Any = l.getOrNull(i) ?: throw JSONException("No value at $i")
    fun getString(i: Int) = get(i).toString()
    fun getInt(i: Int) = num(get(i))!!.toInt()
    fun getLong(i: Int) = num(get(i))!!.toLong()
    fun getDouble(i: Int) = num(get(i))!!.toDouble()
    fun getJSONObject(i: Int) = get(i) as? JSONObject ?: throw JSONException("No object at $i")
    fun getJSONArray(i: Int) = get(i) as? JSONArray ?: throw JSONException("No list at $i")
    fun optString(i: Int, d: String = "") = l.getOrNull(i)?.toString() ?: d
    fun optInt(i: Int, d: Int = 0) = num(l.getOrNull(i))?.toInt() ?: d
    fun optJSONObject(i: Int) = l.getOrNull(i) as? JSONObject
    override fun toString() = l.joinToString(",", "[", "]") { str(it) }
}
