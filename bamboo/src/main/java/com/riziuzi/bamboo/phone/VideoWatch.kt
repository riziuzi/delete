package com.riziuzi.bamboo.phone

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import com.riziuzi.bamboo.voice.VoiceLog

/**
 * Notices that one short video moves on to the next. It hears only the scrolling inside the apps named in
 * res/xml/video_watch.xml, looks at the name of the list that moved, and reads no text and no picture.
 */
class VideoWatch : AccessibilityService() {
    private val swipes = SwipeCounter()

    override fun onServiceConnected() { super.onServiceConnected(); VoiceLog.add("videos:service-on"); live = this }

    override fun onAccessibilityEvent(e: AccessibilityEvent) {
        if (!Videos.wanted(this) || Videos.minutesOnly(this) || Videos.quietToday(this)) { KuroOverlay.leave(); return }
        val pkg = e.packageName?.toString() ?: return
        if (e.eventType != AccessibilityEvent.TYPE_VIEW_SCROLLED) return
        val id = runCatching { e.source?.viewIdResourceName }.getOrNull()
        if (!Videos.isVideoList(pkg, id, e.fromIndex, e.toIndex)) return
        val more = swipes.on("$pkg/$id", e.fromIndex, e.eventTime)
        KuroOverlay.seen(this, pkg)
        if (more) KuroOverlay.count(this)
    }

    /** The app in front right now, so that Kuro leaves together with the videos. */
    fun front(): String? = runCatching { rootInActiveWindow?.packageName?.toString() }.getOrNull()

    override fun onInterrupt() {}

    override fun onUnbind(intent: android.content.Intent?): Boolean { live = null; KuroOverlay.leave(); return super.onUnbind(intent) }

    companion object { @Volatile var live: VideoWatch? = null; private set }
}
