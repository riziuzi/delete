package fake

import kotlinx.coroutines.flow.MutableStateFlow
import java.io.File
import java.lang.reflect.Field
import java.lang.reflect.Modifier

/** What the app holds in its memory. When the phone closes the app, all of it is gone: here it is set back to how it was at the first start. */
object Memory {
    private class Kept(val f: Field, val owner: Any?, val v: Any?)
    private var kept: List<Kept>? = null

    fun start() {
        if (kept != null) return
        val dir = File(Memory::class.java.protectionDomain.codeSource.location.toURI())
        val l = ArrayList<Kept>()
        dir.resolve("com/riziuzi/bamboo").walk().filter { it.extension == "class" }.forEach { file ->
            val name = file.relativeTo(dir).path.removeSuffix(".class").replace(File.separatorChar, '.')
            val c = runCatching { Class.forName(name) }.getOrNull() ?: return@forEach
            fun take(k: Class<*>, on: Any?) = k.declaredFields.forEach { f ->
                if (on == null && !Modifier.isStatic(f.modifiers) || on != null && Modifier.isStatic(f.modifiers) || f.name == "INSTANCE" || f.name.startsWith("$")) return@forEach
                f.isAccessible = true
                val v = f.get(on)
                if (!Modifier.isFinal(f.modifiers)) l += Kept(f, on, v)
                else if (v is MutableStateFlow<*>) l += Kept(f, on, v.value)
                else if (v is MutableCollection<*> || v is MutableMap<*, *>) l += Kept(f, on, if ((v as? Collection<*>)?.isEmpty() ?: (v as Map<*, *>).isEmpty()) CLEAR else return@forEach)
            }
            take(c, null)
        }
        kept = l
    }
    private val CLEAR = Any()

    /** For a case that tests a part of the app which is still switched off: it is switched on again in the new memory. */
    var then: () -> Unit = {}

    fun forget() {
        kept?.forEach { k ->
            runCatching {
                when {
                    k.v === CLEAR -> when (val v = k.f.get(k.owner)) { is MutableCollection<*> -> v.clear(); is MutableMap<*, *> -> v.clear() }
                    Modifier.isFinal(k.f.modifiers) -> @Suppress("UNCHECKED_CAST") { (k.f.get(k.owner) as MutableStateFlow<Any?>).value = k.v }
                    else -> k.f.set(k.owner, k.v)
                }
            }
        }
        then()
    }
}
