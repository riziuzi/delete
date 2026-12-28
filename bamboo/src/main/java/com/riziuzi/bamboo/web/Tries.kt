package com.riziuzi.bamboo.web

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import com.riziuzi.bamboo.focus.Attendance
import com.riziuzi.bamboo.focus.CheckIns
import com.riziuzi.bamboo.focus.FocusEngine
import com.riziuzi.bamboo.morning.Morning
import com.riziuzi.bamboo.morning.Trial
import com.riziuzi.bamboo.phone.AppGuard
import com.riziuzi.bamboo.phone.Quiet
import com.riziuzi.bamboo.rest.Rest
import com.riziuzi.bamboo.phone.Steps
import com.riziuzi.bamboo.phone.Touches
import com.riziuzi.bamboo.phone.Videos
import com.riziuzi.bamboo.phone.Weather
import com.riziuzi.bamboo.sleep.WakePushups
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * What stands behind the Test page (28 Dec 2026: "a dedicated button for testing core functionalities"): tests that begin a
 * little later, so that the phone can be locked first, and what each coach has recorded at this moment. Not in the store build.
 */
object Tries {
    const val SOON_MS = 10_000L
    private const val DND_MS = 20_000L
    private const val WHAT = "what"

    /** In ten seconds, also when the phone is locked by then. */
    fun later(ctx: Context, what: String, inMs: Long = SOON_MS) {
        val pi = PendingIntent.getBroadcast(ctx, 7700, Intent(ctx, TryReceiver::class.java).putExtra(WHAT, what), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val am = ctx.getSystemService(AlarmManager::class.java)
        val at = System.currentTimeMillis() + inMs
        if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi) else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
    }

    internal fun run(ctx: Context, intent: Intent) { if (intent.getStringExtra(WHAT) == "checkin") CheckIns.openTest(ctx) }

    /** Do Not Disturb for twenty seconds, as in a study block. False: Android does not allow it yet. */
    fun quiet(ctx: Context): Boolean {
        if (!Quiet.allowed(ctx)) return false
        Quiet.start(ctx)
        CheckIns.scope.launch { delay(DND_MS); if (FocusEngine.running(ctx) == null) Quiet.stop(ctx) }
        return true
    }

    /** The next alarm of the test beside the last one. */
    fun trial(ctx: Context): Map<String, Any?> {
        fun of(p: Trial.Plan) = mapOf("music" to p.music, "loud" to p.loud, "rise" to p.rise, "pull" to p.pull, "push" to p.push)
        val l = Trial.last(ctx)
        return mapOf(
            "next" to of(Trial.next(ctx)), "last" to l?.let { of(it.before) }, "ask" to if (l?.ask == true) 1 else 0, "answer" to l?.answer?.let { if (it) 1 else 0 },
            "up" to l?.past?.up, "hours" to Trial.hours(ctx), "all" to if (Choices.text(ctx, "trialfull") == "1") 1 else 0, "picks" to Trial.picks(ctx),
        )
    }

    private fun yes(b: Boolean) = if (b) "Allowed" else "Not allowed"
    private fun hours(h: Double) = (h * 60).toInt().let { "${it / 60} h ${it % 60} min" }

    /** What each coach has recorded, as it is now: [label, value]. */
    fun live(ctx: Context, today: LocalDate, blocks: Int, minutes: Int, studyDays: Int, coins: Int, plants: Int, touches: Int): Map<String, List<List<String>>> {
        val m = Morning.all(ctx)
        val v = Videos.all(ctx)[today]
        val reached = AppGuard.reached(ctx).entries.sortedByDescending { it.value }.take(3)
        return mapOf(
            "pan" to listOf(
                listOf("Study days this week", "$studyDays of 7"), listOf("Study today", hours(minutes / 60.0)),
                listOf("Reminders", if (Rest.resting(ctx)) "Off" + (Rest.until(ctx).takeIf { it != Rest.UNTIL_ON }?.let { " until " + com.riziuzi.bamboo.sleep.SleepService.timeText(it).lowercase() } ?: "") else "On"),
            ),
            "kon" to listOf(listOf("Completed blocks today", "$blocks"), listOf("Study today", hours(minutes / 60.0)), listOf("Unanswered check-ins", "${Attendance.open(ctx).size}")),
            "fuku" to listOf(listOf("Nights recorded", "${m.size}"), listOf("Last night", m.lastOrNull()?.let { hours(it.sleep) } ?: "No data")),
            "toki" to listOf(listOf("Mornings recorded", "${m.size}"), listOf("Last time from first sound to up", m.lastOrNull()?.let { "${it.up.toInt()} min" } ?: "No data"), listOf("Pre-alarm music volume", "${Morning.volume(ctx)} of 8"), listOf("Push-ups", "${WakePushups.now(ctx)}")),
            "yuzu" to listOf(listOf("Step counter", if (!Steps.can(ctx)) "Not on this phone" else if (Steps.on(ctx)) "On" else "Off"), listOf("Steps today", if (Steps.on(ctx)) "${Steps.all(ctx)[today] ?: 0}" else "No data")),
            "kuro" to listOf(
                listOf("App usage access", yes(AppGuard.allowed(ctx))), listOf("Do Not Disturb access", yes(Quiet.allowed(ctx))), listOf("Do Not Disturb now", if (Quiet.on(ctx)) "On" else "Off"),
                listOf("Blocked apps", if (Choices.on(ctx, "block")) AppGuard.label(ctx) else "Off"), listOf("Short videos today", if (Videos.wanted(ctx)) "${v?.n ?: 0}, ${(v?.ms ?: 0L) / 60_000L} min" else "Off"), listOf("Phone pick-ups in blocks today", "$touches"),
            ) + reached.map { listOf("Blocked: ${it.key}", "${it.value}") },
            "poko" to listOf(listOf("Coins", "$coins"), listOf("Plants", "$plants"), listOf("Weather", Weather.now(ctx, System.currentTimeMillis()) ?: "Off")),
        )
    }
}

class TryReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = Tries.run(context.applicationContext, intent)
}
