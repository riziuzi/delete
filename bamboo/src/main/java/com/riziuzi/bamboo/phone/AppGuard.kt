package com.riziuzi.bamboo.phone

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.riziuzi.bamboo.core.Ids
import com.riziuzi.bamboo.core.Rules
import com.riziuzi.bamboo.data.BambooDb
import com.riziuzi.bamboo.data.CoinRow
import com.riziuzi.bamboo.focus.CheckIns
import com.riziuzi.bamboo.notify.Notes
import com.riziuzi.bamboo.sleep.AlarmLoud
import com.riziuzi.bamboo.voice.VoiceLog
import com.riziuzi.bamboo.web.Choices
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.ZoneId

/**
 * The closed apps. While a focus block runs (and, with its own switch, while a sleep runs) every app is closed, except
 * the ones that a phone cannot do without ([never]) and the ones the student allows. Somebody can also choose single
 * apps instead. A closed app is covered by the plant ([HoldActivity]): hold it for twenty seconds, breathe, then choose. The first five minutes in a
 * block are free; more cost [PRICE] coins for five minutes. Only the name of the app in front is read, and only then.
 */
object AppGuard {
    const val PASS_MS = 5 * 60_000L
    const val PRICE = 20
    private const val STORE = "com.android.vending"
    val STARTERS = listOf("com.instagram.android", "com.google.android.youtube", "com.snapchat.android")

    private val NAMES = mapOf(
        "com.instagram.android" to "Instagram", "com.google.android.youtube" to "YouTube", "com.snapchat.android" to "Snapchat",
    )

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences("appguard", Context.MODE_PRIVATE)

    // ---------------------------------------------------------------- which apps

    fun apps(ctx: Context): Set<String> = prefs(ctx).getStringSet("apps", null) ?: STARTERS.toSet()
    fun setApps(ctx: Context, s: Set<String>) = prefs(ctx).edit().putStringSet("apps", s.toSet()).apply()

    fun name(ctx: Context, pkg: String): String = runCatching {
        ctx.packageManager.getApplicationLabel(ctx.packageManager.getApplicationInfo(pkg, 0)).toString()
    }.getOrNull() ?: NAMES[pkg] ?: pkg.substringAfterLast('.').replaceFirstChar { it.uppercase() }

    /** Every app is closed (from the start), or only the chosen ones. */
    fun every(ctx: Context) = Choices.on(ctx, "blockall")
    fun setEvery(ctx: Context, on: Boolean) = Choices.set(ctx, "blockall", on)

    /** With every app closed: the ones that stay open. */
    fun free(ctx: Context): Set<String> = prefs(ctx).getStringSet("free", null).orEmpty()
    fun setFree(ctx: Context, s: Set<String>) = prefs(ctx).edit().putStringSet("free", s.toSet()).apply()

    @Volatile private var open: Set<String> = emptySet()
    @Volatile private var openAt = 0L

    /** Always open: calls, contacts, the clock, the camera, the calculator, the phone's settings, the home screen and Bamboo itself. */
    fun never(ctx: Context): Set<String> {
        val now = android.os.SystemClock.elapsedRealtime()
        if (openAt != 0L && now - openAt < 10 * 60_000L) return open
        val pm = ctx.packageManager
        fun who(i: Intent) = runCatching { pm.queryIntentActivities(i, PackageManager.MATCH_DEFAULT_ONLY).map { it.activityInfo.packageName } }.getOrDefault(emptyList())
        fun first(i: Intent) = listOfNotNull(runCatching { pm.resolveActivity(i, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName }.getOrNull())
        open = buildSet {
            add(ctx.packageName); add("com.riziuzi.utho"); add("android"); add("com.android.systemui"); add("com.android.settings"); add("com.android.emergency")
            addAll(who(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)))
            runCatching { ctx.getSystemService(android.telecom.TelecomManager::class.java)?.defaultDialerPackage }.getOrNull()?.let(::add)
            addAll(first(Intent(Intent.ACTION_DIAL, Uri.parse("tel:"))))
            addAll(first(Intent(Intent.ACTION_VIEW, android.provider.ContactsContract.Contacts.CONTENT_URI)))
            addAll(first(Intent(Settings.ACTION_SETTINGS)))
            addAll(first(Intent(android.provider.AlarmClock.ACTION_SHOW_ALARMS)))
            addAll(first(Intent(android.provider.MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)))
            addAll(first(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALCULATOR)))
        }
        openAt = now
        return open
    }

    /** Only what has an icon can be opened by hand; everything else belongs to the phone itself. */
    private fun icon(ctx: Context, pkg: String) = runCatching { ctx.packageManager.getLaunchIntentForPackage(pkg) != null }.getOrDefault(false)

    /** Whether [pkg] is closed while a block runs. */
    fun blocked(ctx: Context, pkg: String): Boolean = if (every(ctx)) pkg !in free(ctx) && pkg !in never(ctx) && icon(ctx, pkg) else pkg in apps(ctx) && pkg != ctx.packageName

    /** For the row in Settings: "All apps", "All apps except 2", or the names of the chosen ones. */
    fun label(ctx: Context): String = if (every(ctx)) free(ctx).count { icon(ctx, it) }.let { if (it == 0) "All apps" else "All apps except $it" } else chosen(ctx)

    /** Only apps that are on this phone; the ones Bamboo suggests may not be. */
    private fun chosen(ctx: Context): String = apps(ctx).filter { runCatching { ctx.packageManager.getApplicationInfo(it, 0) }.isSuccess }.map { name(ctx, it) }.sorted().let { l ->
        when { l.isEmpty() -> "None"; l.size <= 3 -> l.joinToString(", "); else -> "${l.size} apps" }
    }

    // ---------------------------------------------------------------- permission to see the app in front

    fun allowed(ctx: Context): Boolean = runCatching {
        val ops = ctx.getSystemService(AppOpsManager::class.java)
        @Suppress("DEPRECATION")
        val m = if (Build.VERSION.SDK_INT >= 29) ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName)
        else ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName)
        m == AppOpsManager.MODE_ALLOWED
    }.getOrDefault(false)

    fun ask(ctx: Context) = com.riziuzi.bamboo.ui.FloatHelper.go(ctx, com.riziuzi.bamboo.ui.Trip.USAGE)

    // ---------------------------------------------------------------- the way out

    /** The five minutes that run now, and for which app ("" with none). */
    fun passUntil(ctx: Context): Long = prefs(ctx).getLong("until", 0L)
    fun passApp(ctx: Context): String = prefs(ctx).getString("passApp", "").orEmpty()
    fun open(ctx: Context, now: Long = System.currentTimeMillis()) = now < passUntil(ctx)

    /** The first five minutes of a block are free, once. */
    fun freeLeft(ctx: Context, block: String?): Boolean = block == null || prefs(ctx).getString("freeUsed", null) != block

    /** Gives five minutes in [pkg]: free the first time in [block], then for [PRICE] coins. False: not enough coins. */
    suspend fun pass(ctx: Context, pkg: String, block: String?, now: Long = System.currentTimeMillis()): Boolean {
        val dao = BambooDb.get(ctx).dao()
        val free = freeLeft(ctx, block)
        if (!free) {
            if (dao.coinsNow() < PRICE) return false
            dao.insertCoin(CoinRow(Ids.new(), -PRICE, "5 minutes of ${name(ctx, pkg)}", block, Rules.habitDay(now, ZoneId.systemDefault()).toString(), now, Rules.VERSION))
        }
        prefs(ctx).edit().putLong("until", now + PASS_MS).putString("passApp", pkg).apply { if (free) putString("freeUsed", block) }.apply()
        VoiceLog.add("guard:pass:${if (free) "free" else "paid"}")
        Notes.pass(ctx, name(ctx, pkg), now + PASS_MS)
        return true
    }

    fun endPass(ctx: Context) = prefs(ctx).edit().putLong("until", 0L).putString("passApp", "").apply()

    // ---------------------------------------------------------------- what was reached for (Kuro's page)

    fun decode(s: String?): Map<String, Int> = s.orEmpty().split('\n').mapNotNull { l -> l.split('\t').takeIf { it.size == 2 }?.let { it[0] to (it[1].toIntOrNull() ?: 0) } }.toMap()

    fun reached(ctx: Context): Map<String, Int> = decode(prefs(ctx).getString("reached", null))

    fun note(ctx: Context, pkg: String) {
        val m = reached(ctx).toMutableMap()
        val n = name(ctx, pkg)
        m[n] = (m[n] ?: 0) + 1
        prefs(ctx).edit().putString("reached", m.entries.joinToString("\n") { "${it.key}\t${it.value}" }).apply()
    }

    // ---------------------------------------------------------------- the watch

    /** The app in front now, from the last minutes' events ([last] when nothing changed). */
    internal fun front(ctx: Context, from: Long, now: Long, last: String?): String? {
        val m = ctx.getSystemService(UsageStatsManager::class.java) ?: return last
        val ev = runCatching { m.queryEvents(from, now) }.getOrNull() ?: return last
        var f = last
        val e = UsageEvents.Event()
        while (ev.hasNextEvent()) {
            ev.getNextEvent(e)
            @Suppress("DEPRECATION")
            if (e.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND) f = e.packageName
        }
        return f
    }

    /** For how many minutes between [from] and [to] one of the chosen apps was in front. Android keeps this for some days only. */
    fun minutesIn(ctx: Context, from: Long, to: Long): Int {
        val m = ctx.getSystemService(UsageStatsManager::class.java) ?: return 0
        val ev = runCatching { m.queryEvents(from, to) }.getOrNull() ?: return 0
        val mine = apps(ctx)
        var since = 0L
        var sum = 0L
        val e = UsageEvents.Event()
        while (ev.hasNextEvent()) {
            ev.getNextEvent(e)
            @Suppress("DEPRECATION")
            when (e.eventType) {
                UsageEvents.Event.MOVE_TO_FOREGROUND -> { if (since > 0L) sum += e.timeStamp - since; since = if (e.packageName in mine) e.timeStamp else 0L }
                UsageEvents.Event.MOVE_TO_BACKGROUND -> if (since > 0L && e.packageName in mine) { sum += e.timeStamp - since; since = 0L }
            }
        }
        if (since > 0L) sum += to - since
        return (sum / 60_000L).toInt()
    }

    /**
     * Whether another app showed a message between [from] and [now]. The phone writes this down as event 12, which has a
     * number but no public name; which app it was is not kept.
     */
    private fun called(ctx: Context, from: Long, now: Long): Boolean {
        if (!allowed(ctx)) return false
        val ev = runCatching { ctx.getSystemService(UsageStatsManager::class.java)?.queryEvents(from, now) }.getOrNull() ?: return false
        val e = UsageEvents.Event()
        while (ev.hasNextEvent()) { ev.getNextEvent(e); if (e.eventType == 12 && Traces.real(e.packageName ?: continue)) return true }
        return false
    }

    /**
     * Runs beside a block ([sleep]: a sleep). Counts pick-ups (focus only), and covers a chosen app when it comes to
     * the front. Rests while the screen is off. [paused]: while a block is paused nothing is covered.
     */
    fun watch(ctx: Context, scope: CoroutineScope, sleep: Boolean, block: () -> String?, paused: () -> Boolean = { false }): Job {
        val app = ctx.applicationContext
        val power = app.getSystemService(PowerManager::class.java)
        val keys = app.getSystemService(android.app.KeyguardManager::class.java)
        val rec = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                if (sleep) return
                when (i.action) {
                    // Answering a call is not reaching for the phone.
                    Intent.ACTION_USER_PRESENT -> if (!AlarmLoud.calls(app)) {
                        Touches.up(app)
                        scope.launch(Dispatchers.Default) { val now = System.currentTimeMillis(); if (called(app, now - 15_000L, now)) block()?.let { Traces.pull(app, it) } }
                    }
                    // A phone without a lock says only that its screen came on; a check-in that woke it is not a pick-up.
                    Intent.ACTION_SCREEN_ON -> if (keys?.isKeyguardLocked == false && System.currentTimeMillis() - CheckIns.openedAt > 15_000L && !AlarmLoud.calls(app)) Touches.up(app)
                    Intent.ACTION_SCREEN_OFF -> Touches.down(app)
                }
            }
        }
        ContextCompat.registerReceiver(app, rec, IntentFilter().apply {
            addAction(Intent.ACTION_USER_PRESENT); addAction(Intent.ACTION_SCREEN_ON); addAction(Intent.ACTION_SCREEN_OFF)
        }, ContextCompat.RECEIVER_EXPORTED)
        if (!sleep) Touches.begin(app)
        return scope.launch {
            try {
                var last: String? = null
                var from = System.currentTimeMillis() - 60 * 60_000L
                var coveredAt = 0L
                var real: String? = null
                var came: String? = null
                var shownLast: String? = null
                while (isActive) {
                    delay(700)
                    val covers = Choices.on(app, if (sleep) "blocksleep" else "block")
                    if ((!covers && sleep) || paused() || power?.isInteractive != true || !allowed(app)) { delay(1_500); continue }
                    val now = System.currentTimeMillis()
                    last = withContext(Dispatchers.Default) { front(app, from, now, last) }
                    from = now - 5_000L
                    val until = passUntil(app)
                    if (until != 0L && now >= until) { endPass(app); Notes.passOver(app) }
                    val p = last ?: continue
                    if (p != shownLast) { came = shownLast; shownLast = p }
                    // Which app followed which, by name: Kon needs the same way out four times before he says a word.
                    if (!sleep) block()?.let { Traces.step(app, it, p) }
                    if (!sleep && Traces.real(p) && p != real) {
                        val before = real
                        real = p
                        // Kon stands in this door for a week, for one breath each time somebody slides through it.
                        if (com.riziuzi.bamboo.focus.WhyBroke.door(app, before, p) && !HoldActivity.shown) {
                            VoiceLog.add("guard:door")
                            runCatching { com.riziuzi.bamboo.sleep.ScreenPop.open(app, HoldActivity.door(app, p, before, block())) }
                            continue
                        }
                    }
                    // A call can come through a blocked app too: it may be answered.
                    if (!covers || AlarmLoud.calls(app)) { delay(1_500); continue }
                    // Google's own window for a payment, opened out of Bamboo, is no app that was reached for.
                    if (p == STORE && came == app.packageName) continue
                    if (blocked(app, p) && !open(app, now) && !HoldActivity.shown && now - coveredAt > 1_500L) {
                        coveredAt = now
                        note(app, p)
                        Videos.change(app) { it.copy(asked = it.asked + 1) }
                        VoiceLog.add("guard:covered")
                        runCatching { com.riziuzi.bamboo.sleep.ScreenPop.open(app, HoldActivity.intent(app, p, block())) }
                            .onFailure { VoiceLog.add("guard:cover-failed:${it.javaClass.simpleName}") }
                    }
                }
            } finally {
                runCatching { app.unregisterReceiver(rec) }
                if (!sleep) Touches.down(app)
                Notes.passOver(app)
                endPass(app)
            }
        }
    }

    /** Apps with an icon in the launcher, for the list to choose from. */
    fun installed(ctx: Context): List<Pair<String, String>> {
        val pm: PackageManager = ctx.packageManager
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val keep = never(ctx)
        return pm.queryIntentActivities(i, 0).map { it.activityInfo.packageName }.distinct().filter { it !in keep }
            .map { it to name(ctx, it) }.sortedBy { it.second.lowercase() }
    }
}
