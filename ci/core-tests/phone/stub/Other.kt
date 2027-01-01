@file:Suppress("UNUSED_PARAMETER", "unused")
package fake
object Setup { val gateMissing = HashSet<com.riziuzi.bamboo.ui.GatePurpose>(); var typesOnly = false; fun fresh() { gateMissing.clear(); typesOnly = false } }
