@file:Suppress("UNUSED_PARAMETER", "unused")
package androidx.compose.runtime
@Target(AnnotationTarget.FUNCTION, AnnotationTarget.TYPE) annotation class Composable
fun <T> remember(vararg k: Any?, f: () -> T): T = f()
class St<T>(val value: T)
fun <T> kotlinx.coroutines.flow.StateFlow<T>.collectAsState() = St(value)
