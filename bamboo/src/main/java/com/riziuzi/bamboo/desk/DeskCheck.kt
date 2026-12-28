package com.riziuzi.bamboo.desk

import android.Manifest
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Test hooks (debug builds): faster checks, and a fixed answer instead of the camera. */
object DeskTiming {
    @Volatile var firstCheckMsOverride: Long? = null
    @Volatile var gapMsOverride: Long? = null
    @Volatile var noticeMsOverride: Long? = null
    /** true / false: skip the camera and use this answer; null: use the camera. */
    @Volatile var fakeSeen: Boolean? = null
}

/**
 * The optional desk-camera check (handbook Ch 2 and 8), taken from Utho. With the phone on a stand facing the
 * student, Bamboo takes a photo 3 to 4 times an hour and looks for a face on the phone itself. The photo is kept in
 * Bamboo's private folder for a week ([DeskPhotos]) so the student can look back at it. A notice shows 5 seconds
 * before each photo. A 30-minute session counts as camera-verified when the student was seen in it and never
 * missed twice in a row. The voice check-in still decides the block.
 *
 * It runs as a camera foreground service, which Android only allows to start while Bamboo is on screen (the Start
 * button), so a block that starts by itself from the Schedule runs without it.
 */
object DeskCheck {
    const val ACTION_START = "com.riziuzi.bamboo.desk.START"
    const val ACTION_CHECK = "com.riziuzi.bamboo.desk.CHECK"
    private const val ALARM_CODE = 4400
    const val NOTICE_MS = 5_000L

    data class Entry(val timeMs: Long, val result: String)

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("desk", Context.MODE_PRIVATE)

    /** The student's choice on the focus sheet: use the desk camera for focus blocks started by hand. */
    fun wanted(ctx: Context) = prefs(ctx).getBoolean("wanted", false)
    fun setWanted(ctx: Context, on: Boolean) = prefs(ctx).edit().putBoolean("wanted", on).apply()

    fun hasCamera(ctx: Context) =
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

    /** The block the desk check is watching, or null when it is off. */
    fun blockId(ctx: Context): String? = prefs(ctx).getString("block", null)

    /** Whether the desk check ran during [blockId] (for the result card). */
    fun wasOn(ctx: Context, blockId: String) = prefs(ctx).getString("lastBlock", null) == blockId

    fun nextMs(ctx: Context) = prefs(ctx).getLong("next", 0)

    fun state(ctx: Context) = prefs(ctx).let { DeskRules.State(it.getInt("misses", 0), it.getLong("firstMiss", -1), it.getLong("away", -1)) }

    fun saveState(ctx: Context, s: DeskRules.State) {
        prefs(ctx).edit().putInt("misses", s.misses).putLong("firstMiss", s.firstMissMs).putLong("away", s.awaySince).apply()
    }

    /** Starts desk checks for a focus block that just began. Call only while Bamboo is on screen. [firstMs]: a test's first photo comes sooner. */
    fun start(ctx: Context, blockId: String, firstMs: Long? = null): Boolean {
        if (!hasCamera(ctx)) return false
        prefs(ctx).edit().putString("block", blockId).putString("lastBlock", blockId)
            .putInt("seen", 0).putBoolean("broken", false).putLong("next", 0).putString("log", "[]").apply()
        saveState(ctx, DeskRules.State())
        return runCatching {
            ContextCompat.startForegroundService(ctx, Intent(ctx, DeskCheckService::class.java).setAction(ACTION_START).putExtra("first", firstMs ?: 0L))
        }.isSuccess.also { if (!it) stop(ctx) }
    }

    /** Stops desk checks (the block ended, or the phone closed the service). */
    fun stop(ctx: Context) {
        if (blockId(ctx) == null) return
        prefs(ctx).edit().remove("block").putLong("next", 0).apply()
        saveState(ctx, DeskRules.State())
        schedule(ctx, null)
        runCatching { ctx.stopService(Intent(ctx, DeskCheckService::class.java)) }
    }

    /**
     * The break of a loop: no photo is taken, but the service stays, because Android does not let the camera start again
     * by itself. [goOn] takes it into the next round.
     */
    fun rest(ctx: Context, blockId: String) {
        if (blockId(ctx) == blockId) schedule(ctx, null)
    }

    /** The next round of a loop has begun: the resting camera looks after it now. */
    fun goOn(ctx: Context, blockId: String) {
        if (blockId(ctx) == null) return
        if (!start(ctx, blockId)) stop(ctx)
    }

    /** Stops the desk check if it belongs to [blockId]. */
    fun stopFor(ctx: Context, blockId: String) {
        if (blockId(ctx) == blockId) stop(ctx)
    }

    fun schedule(ctx: Context, atUtc: Long?) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        val pi = PendingIntent.getBroadcast(
            ctx, ALARM_CODE, Intent(ctx, DeskReceiver::class.java).setAction(ACTION_CHECK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        am.cancel(pi)
        prefs(ctx).edit().putLong("next", atUtc ?: 0).apply()
        if (atUtc == null) return
        if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atUtc, pi)
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atUtc, pi)
        }
    }

    /** One check's answer, for the session now running: [seen] true / false / null (couldn't tell). */
    fun note(ctx: Context, seen: Boolean?, act: DeskRules.Act) {
        val p = prefs(ctx)
        val e = p.edit()
        if (seen == true) e.putInt("seen", p.getInt("seen", 0) + 1)
        // Missed twice in a row (or still away): this session is not camera-verified.
        if (act == DeskRules.Act.AWAY || act == DeskRules.Act.STILL_AWAY || act == DeskRules.Act.GIVE_UP) e.putBoolean("broken", true)
        e.apply()
    }

    /**
     * The session that just ended: camera-verified if the desk check is on for [blockId], the student was seen in
     * it and never missed twice in a row. The counts start again for the next session.
     */
    fun sessionVerdict(ctx: Context, blockId: String): Boolean {
        val p = prefs(ctx)
        if (p.getString("block", null) != blockId) return false
        val ok = p.getInt("seen", 0) > 0 && !p.getBoolean("broken", false)
        // Still away when the session ends: the next one starts unverified too, until the student is seen.
        p.edit().putInt("seen", 0).putBoolean("broken", state(ctx).away).apply()
        return ok
    }

    /** The alarm for the next check went off: hand it to the running service. */
    fun onAlarm(ctx: Context) {
        if (blockId(ctx) == null) return
        runCatching { ctx.startService(Intent(ctx, DeskCheckService::class.java).setAction(ACTION_CHECK)) }
            .onFailure { stop(ctx) }
    }

    private val timeFmt = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)
    fun clock(ms: Long): String = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(timeFmt).lowercase()

    /** The desk notification's line: "Seen at 10:19 AM · next around 10:31 AM". */
    fun line(ctx: Context, blockId: String): String? {
        if (blockId(ctx) != blockId) return null
        val last = log(ctx).lastOrNull()
        val next = nextMs(ctx).takeIf { it > System.currentTimeMillis() }?.let { " · next around ${clock(it)}" } ?: ""
        return when (last?.result) {
            null -> "Desk camera on · first check in a minute"
            "yes" -> "Seen at ${clock(last.timeMs)}$next"
            "no" -> "No face at ${clock(last.timeMs)}$next"
            "dark" -> "Too dark to see at ${clock(last.timeMs)}$next"
            else -> "Desk check couldn't run at ${clock(last.timeMs)}$next"
        }
    }

    // ---- the log: only "at the desk, yes or no" and when ----

    fun log(ctx: Context): List<Entry> = runCatching {
        val a = JSONArray(prefs(ctx).getString("log", "[]"))
        (0 until a.length()).map { i -> a.getJSONObject(i).let { Entry(it.getLong("t"), it.getString("r")) } }
    }.getOrDefault(emptyList())

    fun add(ctx: Context, e: Entry) {
        val list = (log(ctx) + e).takeLast(60)
        prefs(ctx).edit().putString("log", JSONArray().apply { list.forEach { put(JSONObject().put("t", it.timeMs).put("r", it.result)) } }.toString()).apply()
    }
}

/** The desk check's alarm. */
class DeskReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == DeskCheck.ACTION_CHECK) DeskCheck.onAlarm(context)
    }
}
