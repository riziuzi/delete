package com.riziuzi.bamboo.focus

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.riziuzi.bamboo.R
import com.riziuzi.bamboo.core.Ids
import com.riziuzi.bamboo.core.Rules
import com.riziuzi.bamboo.data.BambooDb
import com.riziuzi.bamboo.data.CoinRow
import com.riziuzi.bamboo.data.Letters
import com.riziuzi.bamboo.data.SessionRow
import com.riziuzi.bamboo.voice.VoiceLog
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Check-ins that went unanswered (silence ended the block), kept as a red mark on the day, and asked about once in
 * the evening: "3:00 – 3:30 pm · Did you really study?" with Yes and No. Yes counts the session after all (its
 * coins and its place in the block); No leaves the red mark. Unanswered questions stay red.
 */
object Attendance {
    /** The evening question comes at 9 pm (or half an hour after a miss later than that). */
    const val ASK_MINUTE = 21 * 60
    private const val ALARM_CODE = 4500
    private const val CHANNEL = "attendance"
    private const val NOTE_BASE = 7000
    const val ACTION_ASK = "com.riziuzi.bamboo.ATTENDANCE_ASK"
    const val ACTION_YES = "com.riziuzi.bamboo.ATTENDANCE_YES"
    const val ACTION_NO = "com.riziuzi.bamboo.ATTENDANCE_NO"
    const val EXTRA_KEY = "key"

    /** One unanswered check-in: session [index] of [blockId], from [fromMs] to [toMs]; [answer] yes / no / null. */
    data class Miss(val blockId: String, val index: Int, val fromMs: Long, val toMs: Long, val answer: String?) {
        val key get() = "$blockId#$index"
    }

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("attendance", Context.MODE_PRIVATE)

    fun all(ctx: Context): List<Miss> = runCatching {
        val a = JSONArray(prefs(ctx).getString("list", "[]"))
        (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            Miss(o.getString("b"), o.getInt("i"), o.getLong("f"), o.getLong("t"), o.optString("a").ifEmpty { null })
        }
    }.getOrDefault(emptyList())

    private fun write(ctx: Context, list: List<Miss>) {
        val keep = list.filter { it.toMs > System.currentTimeMillis() - 14 * 24 * 3_600_000L }.takeLast(200)
        val a = JSONArray()
        keep.forEach { m ->
            a.put(JSONObject().put("b", m.blockId).put("i", m.index).put("f", m.fromMs).put("t", m.toMs).apply { m.answer?.let { put("a", it) } })
        }
        prefs(ctx).edit().putString("list", a.toString()).apply()
    }

    /** Red marks for the day of [now]: unanswered or answered No, as (from, to) minutes after local midnight. */
    fun redToday(ctx: Context, now: Long, zone: ZoneId = ZoneId.systemDefault()): List<Pair<Float, Float>> {
        val day = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val start = day.atStartOfDay(zone).toInstant().toEpochMilli()
        return all(ctx).filter { it.answer != "yes" && it.toMs >= start && it.fromMs < start + 86_400_000L }
            .map { ((it.fromMs - start) / 60_000f).coerceAtLeast(0f) to ((it.toMs - start) / 60_000f).coerceAtMost(1440f) }
    }

    /** Silence ended session [index] of [blockId]: keep the mark and set the evening question. */
    fun miss(ctx: Context, blockId: String, index: Int, fromMs: Long, toMs: Long) {
        synchronized(this) {
            val list = all(ctx)
            if (list.any { it.blockId == blockId && it.index == index }) return
            write(ctx, list + Miss(blockId, index, fromMs, toMs, null))
        }
        schedule(ctx)
    }

    /** When the evening question should come for a miss that ended at [toMs]. */
    fun askAt(toMs: Long, zone: ZoneId = ZoneId.systemDefault()): Long {
        val day = Instant.ofEpochMilli(toMs).atZone(zone).toLocalDate()
        val nine = day.atStartOfDay(zone).plusMinutes(ASK_MINUTE.toLong()).toInstant().toEpochMilli()
        return maxOf(nine, toMs + 30 * 60_000L)
    }

    /** Sets the alarm for the next evening question (the earliest unanswered miss decides). */
    fun schedule(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        val pi = PendingIntent.getBroadcast(
            ctx, ALARM_CODE, Intent(ctx, AttendanceReceiver::class.java).setAction(ACTION_ASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        am.cancel(pi)
        val open = all(ctx).filter { it.answer == null }
        if (open.isEmpty()) return
        val at = maxOf(open.minOf { askAt(it.toMs) }, System.currentTimeMillis() + 5_000L)
        if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
    }

    private val hm = DateTimeFormatter.ofPattern("h:mm", Locale.ENGLISH)
    private val hma = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)

    /** "3:00 – 3:30 pm". */
    fun span(m: Miss, zone: ZoneId = ZoneId.systemDefault()): String {
        val a = Instant.ofEpochMilli(m.fromMs).atZone(zone)
        val b = Instant.ofEpochMilli(m.toMs).atZone(zone)
        return "${a.format(hm)} – ${b.format(hma).lowercase(Locale.ENGLISH)}"
    }

    private fun ensureChannel(ctx: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        ctx.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "Evening attendance", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Once in the evening: did you really study in a session whose check-in went unanswered?"
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            },
        )
    }

    private fun noteId(m: Miss) = NOTE_BASE + (m.key.hashCode() and 0x3FF)

    /** The alarm went off: one small question per unanswered check-in whose time has come. */
    fun ask(ctx: Context) {
        ensureChannel(ctx)
        val now = System.currentTimeMillis()
        val due = all(ctx).filter { it.answer == null && askAt(it.toMs) <= now + 60_000L }
        due.forEach { m ->
            fun act(action: String) = PendingIntent.getBroadcast(
                ctx, noteId(m) * 2 + if (action == ACTION_YES) 1 else 0,
                Intent(ctx, AttendanceReceiver::class.java).setAction(action).putExtra(EXTRA_KEY, m.key),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val n = NotificationCompat.Builder(ctx, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat_bamboo)
                .setContentTitle(span(m))
                .setContentText("Did you really study?")
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setGroup(CHANNEL)
                .setAutoCancel(false)
                .addAction(0, "Yes", act(ACTION_YES))
                .addAction(0, "No", act(ACTION_NO))
                .build()
            runCatching { ctx.getSystemService(NotificationManager::class.java).notify(noteId(m), n) }
        }
        schedule(ctx)
    }

    /**
     * The student answered for [key]. Yes counts the session after all: its coins, and the block's tally and status
     * (which can turn a stopped block into a partial or complete one). No keeps the red mark.
     */
    suspend fun answer(ctx: Context, key: String, yes: Boolean) {
        val m = synchronized(this) {
            val list = all(ctx)
            val m = list.firstOrNull { it.key == key && it.answer == null } ?: return
            write(ctx, list.map { if (it.key == key) it.copy(answer = if (yes) "yes" else "no") else it })
            m
        }
        runCatching { ctx.getSystemService(NotificationManager::class.java).cancel(noteId(m)) }
        VoiceLog.add("attendance:${m.key}:${if (yes) "yes" else "no"}")
        if (!yes) return
        val dao = BambooDb.get(ctx).dao()
        val block = dao.block(m.blockId) ?: return
        if (dao.sessionsOf(m.blockId).any { it.sessionIndex == m.index }) return
        val now = System.currentTimeMillis()
        val minutes = Math.round((m.toMs - m.fromMs).toDouble() / 60_000.0).toInt().coerceAtLeast(1)
        val coins = Rules.coinsForSession(minutes = minutes)
        val done = block.completedSessions + 1
        val updated = block.copy(completedSessions = done, status = Rules.finalStatus(done, block.targetSessions).name)
        val session = SessionRow(
            blockId = m.blockId, sessionIndex = m.index, subjectTag = null, heardText = "Yes, in the evening",
            responseLatencyMs = null, cameraVerified = false, mood = null, subjectConfirmed = false, coinsAwarded = coins,
            completedAtUtc = now, schemaVersion = Rules.SCHEMA_VERSION, ruleVersion = Rules.VERSION,
        )
        val coin = CoinRow(
            id = Ids.new(), amount = coins, reason = "Focus session ${m.index + 1} · said yes in the evening",
            refId = m.key, habitDay = block.habitDay, createdAtUtc = now, ruleVersion = Rules.VERSION,
        )
        dao.recordSession(session, coin, updated, listOf(Letters.sessionCompleted(session, now)))
    }
}

/** The evening alarm, and the Yes / No buttons on its notifications. */
class AttendanceReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Attendance.ACTION_ASK -> Attendance.ask(context)
            Attendance.ACTION_YES, Attendance.ACTION_NO -> {
                val key = intent.getStringExtra(Attendance.EXTRA_KEY) ?: return
                val pending = goAsync()
                CheckIns.scope.launch {
                    try {
                        Attendance.answer(context.applicationContext, key, intent.action == Attendance.ACTION_YES)
                    } finally {
                        pending.finish()
                    }
                }
            }
        }
    }
}
