@file:Suppress("UNUSED_PARAMETER", "unused")
package android.app.usage

import fake.Phone

class UsageEvents(private val l: List<Event>) {
    class Event { var eventType = 0; var packageName: String? = null; var timeStamp = 0L; companion object { const val MOVE_TO_FOREGROUND = 1; const val MOVE_TO_BACKGROUND = 2 } }
    private var i = 0
    fun hasNextEvent() = i < l.size
    fun getNextEvent(e: Event): Boolean { val x = l[i++]; e.eventType = x.eventType; e.packageName = x.packageName; e.timeStamp = x.timeStamp; return true }
}
class UsageStatsManager { fun queryEvents(a: Long, b: Long) = UsageEvents(Phone.usage.filter { it.timeStamp in a..b }) }
