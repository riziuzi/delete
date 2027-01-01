@file:Suppress("UNUSED_PARAMETER", "unused")
package android.widget
class RemoteViews(p: String, l: Int) { fun setTextViewText(i: Int, s: CharSequence?) {}; fun setViewVisibility(i: Int, v: Int) {}; fun setProgressBar(i: Int, a: Int, b: Int, c: Boolean) {}; fun setImageViewBitmap(i: Int, b: Any?) {}; fun setImageViewResource(i: Int, r: Int) {}; fun setOnClickPendingIntent(i: Int, p: Any?) {}
    fun setChronometer(i: Int, b: Long, f: String?, r: Boolean) {}; fun setChronometerCountDown(i: Int, b: Boolean) {}; fun setInt(i: Int, m: String, v: Int) {}; fun setTextColor(i: Int, c: Int) {}; fun setFloat(i: Int, m: String, v: Float) {}; fun setBoolean(i: Int, m: String, v: Boolean) {}; fun setContentDescription(i: Int, s: CharSequence?) {}
    companion object { const val EXTRA_CHECKED = "checked" } }
class Toast { fun show() {}; companion object { const val LENGTH_LONG = 1; @JvmStatic fun makeText(c: Any?, s: CharSequence, i: Int) = Toast() } }
