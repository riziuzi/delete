@file:Suppress("UNUSED_PARAMETER", "unused")
package android.appwidget
open class AppWidgetProvider : android.content.BroadcastReceiver() { open fun onUpdate(context: android.content.Context, manager: AppWidgetManager, ids: IntArray) {}; override fun onReceive(context: android.content.Context, intent: android.content.Intent) {} }
class AppWidgetManager { fun getAppWidgetIds(c: Any?) = IntArray(0); fun updateAppWidget(i: IntArray, v: Any?) {}; fun updateAppWidget(i: Int, v: Any?) {}; companion object { @JvmStatic fun getInstance(c: Any?): AppWidgetManager? = AppWidgetManager() } }
