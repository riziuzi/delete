package com.riziuzi.utho.camera

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.riziuzi.utho.alarm.AlarmScheduler
import com.riziuzi.utho.alarm.Notifications
import com.riziuzi.utho.core.DeskRules
import com.riziuzi.utho.core.t
import com.riziuzi.utho.data.Prefs
import com.riziuzi.utho.data.Summaries
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate

/**
 * Desk check: with the phone on a stand facing you, Utho takes a photo 3 to 4 times an hour, looks for a person
 * on the phone itself and throws the photo away at once (it is never written to storage). Only
 * "at the desk: yes or no" is kept. A notice shows 5 seconds before each photo.
 *
 * It runs as a camera foreground service, which Android only allows to start while Utho is on screen
 * (the Start button). After that it works with the screen off and the phone locked.
 */
object DeskCheck {
    const val ACTION_START = "com.riziuzi.utho.desk.START"
    const val ACTION_CHECK = "com.riziuzi.utho.desk.CHECK"
    const val ACTION_RESUME = "com.riziuzi.utho.desk.RESUME"
    const val ACTION_WAS_STUDYING = "com.riziuzi.utho.desk.WAS_STUDYING"
    const val NOTICE_SEC = 5

    /** One check. [result]: "yes", "no", "dark", "error", "back" (timer went on again), "off" (stopped). */
    data class Entry(val timeMs: Long, val result: String, val note: String = "")

    fun isOn(ctx: Context) = Prefs(ctx).deskSessionId >= 0

    fun state(p: Prefs) = DeskRules.State(p.deskMisses, p.deskFirstMissMs, p.deskAwaySince)

    fun saveState(p: Prefs, s: DeskRules.State) {
        p.deskMisses = s.misses
        p.deskFirstMissMs = s.firstMissMs
        p.deskAwaySince = s.awaySince
    }

    /** Starts desk checks for the session that just began. Call only while Utho is on screen. */
    fun start(ctx: Context, sessionId: Long): Boolean {
        val p = Prefs(ctx)
        p.deskSessionId = sessionId
        saveState(p, DeskRules.State())
        add(ctx, Entry(System.currentTimeMillis(), "start"))
        return runCatching {
            ContextCompat.startForegroundService(ctx, Intent(ctx, DeskCheckService::class.java).setAction(ACTION_START))
        }.isSuccess.also { if (!it) stop(ctx) }
    }

    /** Stops desk checks (study stopped, or the desk check was turned off). */
    fun stop(ctx: Context) {
        val p = Prefs(ctx)
        if (p.deskSessionId < 0) return
        p.deskSessionId = -1
        saveState(p, DeskRules.State())
        p.deskNextMs = 0
        AlarmScheduler.scheduleDesk(ctx, null)
        Notifications.cancel(ctx, Notifications.ID_DESK_NOTE)
        runCatching { ctx.stopService(Intent(ctx, DeskCheckService::class.java)) }
    }

    /** The alarm for the next check went off: hand it to the running service. */
    fun onAlarm(ctx: Context) {
        if (!isOn(ctx)) return
        runCatching { ctx.startService(Intent(ctx, DeskCheckService::class.java).setAction(ACTION_CHECK)) }
            .onFailure { lost(ctx) }
    }

    /** The phone closed the service (Android or the battery saver): say so and tidy up. */
    fun lost(ctx: Context) {
        val lang = Prefs(ctx).lang
        add(ctx, Entry(System.currentTimeMillis(), "off", lang.t("The phone closed the desk check", "Phone ne desk check band kar diya")))
        stop(ctx)
        Notifications.simple(
            ctx, Notifications.ID_DESK_NOTE,
            lang.t("Desk check stopped", "Desk check ruk gaya"),
            lang.t(
                "The phone closed it to save battery. Open Utho and start again; set Battery to “Don’t optimize” so it stays on.",
                "Phone ne battery bachane ke liye band kiya. Utho kholkar phir shuru karein; Battery ko “Don’t optimize” karein.",
            ),
            Intent(ctx, com.riziuzi.utho.ui.MainActivity::class.java),
        )
    }

    /** The line under the timer: "Desk check 10:19 · photo deleted · next around 10:31". */
    fun line(ctx: Context, sessionId: Long): String? {
        val p = Prefs(ctx)
        if (p.deskSessionId != sessionId) return null
        val lang = p.lang
        val last = log(ctx).lastOrNull { it.result == "yes" || it.result == "no" || it.result == "dark" }
        val next = p.deskNextMs.takeIf { it > System.currentTimeMillis() }?.let { clock(ctx, it) }
        val nextPart = next?.let { lang.t(" · next around $it", " · agla lagbhag $it") } ?: ""
        return when (last?.result) {
            null -> lang.t("Desk check on · first one in a minute", "Desk check on · pehla ek minute mein")
            "yes" -> lang.t("Desk check ${clock(ctx, last.timeMs)} · photo deleted", "Desk check ${clock(ctx, last.timeMs)} · photo delete") + nextPart
            "no" -> lang.t("Didn’t see you at ${clock(ctx, last.timeMs)}", "${clock(ctx, last.timeMs)} par aap nahi dikhe") + nextPart
            else -> lang.t("Too dark to see at ${clock(ctx, last.timeMs)}", "${clock(ctx, last.timeMs)} par andhera tha") + nextPart
        }
    }

    fun clock(ctx: Context, ms: Long): String = com.riziuzi.utho.ui.clockOf(ctx, ms)

    // ---- the log: only "at the desk, yes or no" and when ----

    fun log(ctx: Context): List<Entry> = runCatching {
        val a = JSONArray(Prefs(ctx).deskLogJson)
        (0 until a.length()).map { i -> a.getJSONObject(i).let { Entry(it.getLong("t"), it.getString("r"), it.optString("n", "")) } }
    }.getOrDefault(emptyList())

    fun add(ctx: Context, e: Entry) {
        val keepFrom = System.currentTimeMillis() - 7 * 24 * 3600_000L
        val list = (log(ctx) + e).filter { it.timeMs >= keepFrom }.takeLast(400)
        Prefs(ctx).deskLogJson = JSONArray().apply {
            list.forEach { put(JSONObject().put("t", it.timeMs).put("r", it.result).put("n", it.note)) }
        }.toString()
    }

    fun on(ctx: Context, date: LocalDate): List<Entry> = log(ctx).filter {
        Instant.ofEpochMilli(it.timeMs).atZone(Summaries.zone).toLocalDate() == date
    }
}
