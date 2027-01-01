@file:Suppress("UNUSED_PARAMETER", "unused")
package android.net

class Uri private constructor(private val s: String) {
    override fun toString() = s
    class Builder { private val b = StringBuilder(); fun scheme(s: String?) = apply { b.append("$s://") }; fun authority(s: String?) = apply { b.append(s) }; fun appendPath(s: String?) = apply { b.append("/$s") }; fun build() = Uri(b.toString()) }
    companion object { @JvmStatic fun parse(s: String) = Uri(s); @JvmStatic fun fromParts(a: String, b: String, c: String?) = Uri("$a:$b"); @JvmStatic fun encode(s: String) = s }
}
