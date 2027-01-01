@file:Suppress("UNUSED_PARAMETER", "unused")
package fake
object Setup { var sim = "in"; val without = HashSet<String>(); val gateMissing = HashSet<com.riziuzi.bamboo.ui.GatePurpose>(); var typesOnly = false; fun fresh() { gateMissing.clear(); typesOnly = false; without.clear(); sim = "in" } }
