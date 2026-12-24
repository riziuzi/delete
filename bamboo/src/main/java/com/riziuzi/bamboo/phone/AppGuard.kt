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
 * The closed apps. While a focus block runs (and, with its own switch, while a sleep runs) the chosen apps are
 * covered by the plant ([HoldActivity]): hold it for twenty seconds, breathe, then choose. The first five minutes in a
 * block are free; more cost [PRICE] coins for five minutes. Only the name of the app in front is read, and only then.
 */
object AppGuard {
    const val PASS_MS = 5 * 60_000L
    const val PRICE = 20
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

    fun label(ctx: Context): String = apps(ctx).map { name(ctx, it) }.sorted().let { l ->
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

    fun ask(ctx: Context) {
        val page = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { ctx.startActivity(Intent(page).setData(Uri.fromParts("package", ctx.packageName, null))) }
            .onFailure { runCatching { ctx.startActivity(page) } }
    }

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
            dao.insertCoin(CoinRow(Ids.new(), -PRICE, "Five minutes of ${name(ctx, pkg)}", block, Rules.habitDay(now, ZoneId.systemDefault()).toString(), now, Rules.VERSION))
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
    private fun front(ctx: Context, from: Long, now: Long, last: String?): String? {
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
                    Intent.ACTION_USER_PRESENT -> Touches.up(app)
                    // A phone without a lock says only that its screen came on; a check-in that woke it is not a pick-up.
                    Intent.ACTION_SCREEN_ON -> if (keys?.isKeyguardLocked == false && System.currentTimeMillis() - CheckIns.openedAt > 15_000L) Touches.up(app)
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
                while (isActive) {
                    delay(700)
                    if (!Choices.on(app, if (sleep) "blocksleep" else "block") || paused() || power?.isInteractive != true || !allowed(app)) { delay(1_500); continue }
                    val now = System.currentTimeMillis()
                    last = withContext(Dispatchers.Default) { front(app, from, now, last) }
                    from = now - 5_000L
                    val until = passUntil(app)
                    if (until != 0L && now >= until) { endPass(app); Notes.passOver(app) }
                    val p = last ?: continue
                    if (p in apps(app) && !open(app, now) && !HoldActivity.shown && now - coveredAt > 1_500L) {
                        coveredAt = now
                        note(app, p)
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
        return pm.queryIntentActivities(i, 0).map { it.activityInfo.packageName }.distinct().filter { it != ctx.packageName }
            .map { it to name(ctx, it) }.sortedBy { it.second.lowercase() }
    }
}
