package com.riziuzi.bamboo.phone

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.view.accessibility.AccessibilityManager
import com.riziuzi.bamboo.web.Choices
import java.time.LocalDate

/**
 * Tells one video from the next, from nothing but the scrolling of the list they lie in. A swipe is a short burst of
 * scroll events; when the list says which item is in front, only a step to a later item counts, so a video that was
 * pulled a little and let go again is not counted twice. Pure, tested in VideosTest.
 */
class SwipeCounter {
    private var list = ""
    private var item = -1
    private var heard = 0L
    private var counted = 0L

    /** One scroll event of [list] at [t]; [index]: the item in front, -1 when the list does not say. True: one video more. */
    fun on(list: String, index: Int, t: Long): Boolean {
        val same = list == this.list
        val quiet = !same || t - heard > BURST
        this.list = list
        heard = t
        val next = if (index < 0) quiet else {
            val first = !same || item < 0
            (if (first) index > 0 else index > item).also { item = if (first) index else maxOf(item, index).takeIf { index >= item } ?: index }
        }
        if (!next || t - counted < GAP) return false
        counted = t
        return true
    }

    companion object {
        /** So long without an event, and the next one belongs to a new swipe. */
        const val BURST = 350L
        const val GAP = 400L
    }
}

/** The short videos of a day: how many, how long, and how often Kuro was obeyed. Only numbers are kept, never which video. */
object Videos {
    /** The apps with short videos, and the name of the list in which one video follows another. */
    val APPS: Map<String, List<String>> = mapOf(
        "com.instagram.android" to listOf("clips_viewer_view_pager", "clips_viewer"),
        "com.google.android.youtube" to listOf("reel_recycler", "reel_player_page_container"),
        "com.zhiliaoapp.musically" to listOf("viewpager", "view_pager"),
        "com.ss.android.ugc.trill" to listOf("viewpager", "view_pager"),
        "com.facebook.katana" to listOf("reels", "fb_shorts", "video_home"),
        "com.snapchat.android" to listOf("spotlight"),
    )

    /** [id]: the name of the scrolled list. A list without a name counts only when one item fills it. */
    fun isVideoList(pkg: String, id: String?, from: Int, to: Int): Boolean {
        val names = APPS[pkg] ?: return false
        val own = id?.substringAfterLast('/').orEmpty()
        return if (own.isNotEmpty()) names.any { own.contains(it) } else from >= 0 && from == to
    }

    /** [asked]: how often a friend stood in the way (Kuro at forty, a closed app); [stopped]: how often that was enough. */
    data class Day(val n: Int = 0, val ms: Long = 0L, val stopped: Int = 0, val asked: Int = 0)

    fun decode(s: String): Map<LocalDate, Day> = s.split(';').mapNotNull { l ->
        val f = l.split(',')
        runCatching { LocalDate.parse(f[0]) to Day(f[1].toInt(), f[2].toLong(), f[3].toInt(), f.getOrNull(4)?.toInt() ?: 0) }.getOrNull()
    }.toMap()

    fun encode(m: Map<LocalDate, Day>): String = m.toSortedMap().entries.toList().takeLast(60).joinToString(";") { (d, v) -> "$d,${v.n},${v.ms},${v.stopped},${v.asked}" }

    fun all(ctx: Context): Map<LocalDate, Day> = decode(Choices.text(ctx, "videodays"))

    @Synchronized fun change(ctx: Context, today: LocalDate = LocalDate.now(), f: (Day) -> Day) {
        val m = all(ctx)
        Choices.setText(ctx, "videodays", encode(m + (today to f(m[today] ?: Day()))))
    }

    /** How long one video held somebody: the time to the next swipe, but nobody watches one for five minutes. */
    fun watched(gap: Long): Long = gap.coerceIn(0L, 90_000L)

    /** Minutes won back yesterday against the days before it; null with less than four of those. */
    fun won(m: Map<LocalDate, Day>, today: LocalDate): Pair<Int, Float>? {
        val y = today.minusDays(1)
        val before = (2L..8L).mapNotNull { m[today.minusDays(it)]?.ms }
        if (before.size < 4) return null
        val usual = before.average()
        val mine = (m[y] ?: Day()).ms
        val min = ((usual - mine) / 60_000).toInt()
        return if (min < 5) null else min to (min / (usual / 60_000)).toFloat().coerceIn(.05f, 1f)
    }

    // ---------------------------------------------------------------- what is switched on

    /** Kuro was asked to sit on the videos (he never does it by himself). */
    fun wanted(ctx: Context) = Choices.on(ctx, "videos")

    /** Since when Kuro really works on this phone: switched on, allowed to draw, and able to count. 0 while he is off. */
    fun activeSince(ctx: Context): Long {
        val on = wanted(ctx) && android.provider.Settings.canDrawOverlays(ctx) && (counts(ctx) || AppGuard.allowed(ctx))
        val t = Choices.time(ctx, "kurosince")
        if (on == (t > 0L)) return t
        // Somebody who had him before this version: the first day with a record counts.
        val from = if (!on) 0L else all(ctx).keys.minOrNull()?.atStartOfDay(java.time.ZoneId.systemDefault())?.toInstant()?.toEpochMilli()?.takeIf { t == 0L && !Choices.flag(ctx, "kuroonce") } ?: System.currentTimeMillis()
        if (on) Choices.setFlag(ctx, "kuroonce", true)
        Choices.setTime(ctx, "kurosince", from)
        return from
    }

    /** Whether this build can count single videos at all (the one that is handed out as a link cannot, see src/videos). */
    fun canCount(ctx: Context): Boolean = runCatching { ctx.packageManager.getServiceInfo(android.content.ComponentName(ctx, VideoWatch::class.java), 0) != null }.getOrDefault(false)

    /** Only the minutes: as long as the permission to count is not given, or when somebody chose it on Kuro's page. */
    fun minutesOnly(ctx: Context) = Choices.flag(ctx, "videominutes") || !canCount(ctx) || !counts(ctx)

    /** Android's accessibility switch for Bamboo is on. */
    fun counts(ctx: Context): Boolean = runCatching {
        ctx.getSystemService(AccessibilityManager::class.java).getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK).any { it.resolveInfo.serviceInfo.packageName == ctx.packageName }
    }.getOrDefault(false)

    fun quietToday(ctx: Context) = Choices.text(ctx, "videosquiet") == LocalDate.now().toString()

    /** The first of these apps that is on the phone. */
    fun app(ctx: Context): String? = APPS.keys.firstOrNull { ctx.packageManager.getLaunchIntentForPackage(it) != null }
}

/** Which apps followed each other while a block ran: their names and nothing else, for the last forty blocks. */
object Traces {
    /** What is not a place somebody goes to: the phone's own surfaces. */
    private val NOT = listOf("launcher", "systemui", "permissioncontroller", "inputmethod", "packageinstaller", "com.riziuzi.bamboo")

    fun real(pkg: String) = NOT.none { pkg.contains(it) } && pkg != "android"

    fun decode(s: String): LinkedHashMap<String, List<String>> = LinkedHashMap<String, List<String>>().apply {
        s.split('\n').forEach { l -> l.split('\t').takeIf { it.size == 2 }?.let { put(it[0], it[1].split(',').filter(String::isNotBlank)) } }
    }

    fun encode(m: Map<String, List<String>>) = m.entries.toList().takeLast(40).joinToString("\n") { "${it.key}\t${it.value.joinToString(",")}" }

    fun all(ctx: Context): Map<String, List<String>> = decode(Choices.text(ctx, "traces"))

    @Synchronized fun step(ctx: Context, block: String, pkg: String) {
        if (!real(pkg)) return
        val m = decode(Choices.text(ctx, "traces"))
        val l = m[block].orEmpty()
        if (l.lastOrNull() == pkg || l.size >= 12) return
        m[block] = l + pkg
        Choices.setText(ctx, "traces", encode(m))
    }

    /** The blocks in which a message had just come when the phone was unlocked. */
    fun pulls(ctx: Context): Set<String> = Choices.text(ctx, "pulls").split(',').filter(String::isNotBlank).toSet()

    @Synchronized fun pull(ctx: Context, block: String) {
        val l = Choices.text(ctx, "pulls").split(',').filter(String::isNotBlank)
        if (block !in l) Choices.setText(ctx, "pulls", (l + block).takeLast(40).joinToString(","))
    }

    /** The same way out, seen in at least four [broken] blocks: the first app, and the one it ended in. */
    fun door(chains: Map<String, List<String>>, broken: Set<String>): Pair<String, String>? =
        chains.filterKeys { it in broken }.values.filter { it.isNotEmpty() }.groupingBy { it.first() to it.last() }.eachCount().filterValues { it >= TIMES }.maxByOrNull { it.value }?.key

    const val TIMES = 4
}
