package com.riziuzi.utho.data

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Process
import android.provider.Settings
import com.riziuzi.utho.core.Gap

/**
 * Phone use during study, read afterwards from Android's own usage list (no live watching, no battery cost).
 * Another app open for a minute or more inside a session becomes a "phone" gap: that time isn't counted.
 * Needs the user to switch on Usage access for Utho once.
 */
object PhoneUse {
    private const val MIN_GAP_MS = 60_000L
    /** Two app stretches closer than this are one gap (switching between apps). */
    private const val JOIN_MS = 30_000L

    /** Apps that count as study: PDF readers and common exam-prep apps (matched by package name). */
    private val STUDY_HINTS = listOf(
        "pdf", "reader", "docs", "drive", "notes", "keep", "dictionary", "unacademy", "testbook", "byjus", "drishti",
        "visionias", "adda247", "physicswallah", "pw.live", "khanacademy", "nptel", "classplus", "doubtnut", "insightsias",
        "nextias", "vajiram", "oliveboard", "gradeup", "edurev", "anki", "quizlet", "kindle", "books",
    )

    fun hasAccess(ctx: Context): Boolean {
        val ops = ctx.getSystemService(AppOpsManager::class.java) ?: return false
        val mode = if (Build.VERSION.SDK_INT >= 29) {
            ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName)
        } else {
            @Suppress("DEPRECATION")
            ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName)
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun openSettings(ctx: Context) {
        val withPkg = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, Uri.parse("package:${ctx.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { ctx.startActivity(withPkg) }.onFailure {
            runCatching { ctx.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
    }

    private fun homePackages(ctx: Context): Set<String> {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        return ctx.packageManager.queryIntentActivities(home, 0).map { it.activityInfo.packageName }.toSet()
    }

    fun isStudyApp(pkg: String): Boolean = STUDY_HINTS.any { pkg.lowercase().contains(it) }

    @Suppress("DEPRECATION")
    fun label(ctx: Context, pkg: String): String = runCatching {
        val pm = ctx.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    }.getOrDefault(pkg)

    /** Stretches between [from] and [to] when an app other than Utho, the home screen or a study app was open. */
    fun distractions(ctx: Context, from: Long, to: Long): List<Gap> {
        if (to <= from || !hasAccess(ctx)) return emptyList()
        val usm = ctx.getSystemService(UsageStatsManager::class.java) ?: return emptyList()
        val ignore = homePackages(ctx) + setOf(ctx.packageName, "com.android.systemui", "android")
        val events = runCatching { usm.queryEvents(from - 10 * 60_000L, to) }.getOrNull() ?: return emptyList()
        val raw = mutableListOf<Triple<Long, Long, String>>()
        var openPkg: String? = null
        var openAt = 0L
        fun close(at: Long) {
            val p = openPkg ?: return
            if (at > openAt) raw += Triple(openAt, at, p)
            openPkg = null
        }
        val e = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(e)
            val t = e.timeStamp
            when (e.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> {
                    if (openPkg != e.packageName) { close(t); openPkg = e.packageName; openAt = t }
                }
                UsageEvents.Event.ACTIVITY_PAUSED, UsageEvents.Event.ACTIVITY_STOPPED -> if (openPkg == e.packageName) close(t)
                UsageEvents.Event.SCREEN_NON_INTERACTIVE, UsageEvents.Event.KEYGUARD_SHOWN -> close(t)
            }
        }
        close(to)
        val mine = Prefs(ctx).studyApps
        val apps = raw.filter { (_, _, p) -> p !in ignore && !isStudyApp(p) && p !in mine }
            .map { (s, e2, p) -> Triple(maxOf(s, from), minOf(e2, to), p) }
            .filter { it.second > it.first }
            .sortedBy { it.first }
        // Join stretches close together; name the gap after the app used longest in it.
        val out = mutableListOf<Gap>()
        var cs = -1L; var ce = -1L
        val perApp = mutableMapOf<String, Long>()
        fun flush() {
            if (cs >= 0 && ce - cs >= MIN_GAP_MS) {
                val top = perApp.maxByOrNull { it.value }?.key ?: ""
                out += Gap(cs, ce, "phone", label(ctx, top), pkg = top)
            }
            perApp.clear(); cs = -1; ce = -1
        }
        for ((s, e2, p) in apps) {
            if (cs >= 0 && s - ce > JOIN_MS) flush()
            if (cs < 0) cs = s
            ce = maxOf(ce, e2)
            perApp[p] = (perApp[p] ?: 0L) + (e2 - s)
        }
        flush()
        return out
    }

    /** Re-reads phone use for today's sessions (and the one running) and stores it as gaps. Cheap; safe to call often. */
    fun refresh(ctx: Context, now: Long = System.currentTimeMillis()) {
        if (!Prefs(ctx).trackPhoneUse || !hasAccess(ctx)) return
        val store = Store.get(ctx)
        val dayStart = now - 36 * 3600_000L
        store.sessions.filter { (it.endMs ?: now) > dayStart }.forEach { s ->
            store.setGaps(s.id, "phone", distractions(ctx, s.startMs, s.endMs ?: now))
        }
    }
}
