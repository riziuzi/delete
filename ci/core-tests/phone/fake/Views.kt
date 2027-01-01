@file:Suppress("UNUSED_PARAMETER", "unused", "FunctionName")
package android.view
open class View(c: Any?) { companion object { const val VISIBLE = 0; const val GONE = 8; const val INVISIBLE = 4 } }
object Gravity { const val TOP = 1; const val START = 2 }
class WindowManager { class LayoutParams(a: Int, b: Int, c: Int, d: Int, e: Int) { var gravity = 0; companion object { const val TYPE_PHONE = 1; const val TYPE_APPLICATION_OVERLAY = 2; const val FLAG_NOT_FOCUSABLE = 1; const val FLAG_NOT_TOUCHABLE = 2 } }
    fun addView(v: View, l: LayoutParams) {}; fun removeView(v: View) {} }
