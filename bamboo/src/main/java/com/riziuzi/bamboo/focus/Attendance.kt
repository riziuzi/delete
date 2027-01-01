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
import com.riziuzi.bamboo.core.BlockStatus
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
 * Check-ins that went unanswered (silence ended the block), kept as a red mark on the day. Round 3: they are asked
 * about once, in one night notification half an hour after the day's last block (☾ and a dot per miss, ✓ ✕ and
 * open). ✓ counts the session after all, for half its coins; ✕ leaves the red mark. A question that goes unanswered
 * is never asked again and stays red; the Night check screen still lists it.
 */
object Attendance {
    /** The night question comes this long after the day's last block ends. */
    const val AFTER_LAST_MS = 30 * 60_000L
    private const val ALARM_CODE = 4500
    private const val CHANNEL = "attendance"
    private const val NOTE_ID = 7000
    const val ACTION_ASK = "com.riziuzi.bamboo.ATTENDANCE_ASK"
    const val ACTION_YES = "com.riziuzi.bamboo.ATTENDANCE_YES"
    const val ACTION_NO = "com.riziuzi.bamboo.ATTENDANCE_NO"
    const val EXTRA_KEY = "key"
    const val EXTRA_KEYS = "keys"

    /**
     * One unanswered check-in: session [index] of [blockId], from [fromMs] to [toMs]; [answer] yes / no / null;
     * [asked] once the night notification has shown it. [kind]: what was unclear ([Evening]); [name]: the block's, when none ran.
     */
    data class Miss(
        val blockId: String, val index: Int, val fromMs: Long, val toMs: Long, val answer: String?, val asked: Boolean = false,
        val kind: String = Evening.CHECK, val name: String = "",
    ) {
        val key get() = "$blockId#$index"
    }

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("attendance", Context.MODE_PRIVATE)

    fun all(ctx: Context): List<Miss> = runCatching {
        val a = JSONArray(prefs(ctx).getString("list", "[]"))
        (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            Miss(o.getString("b"), o.getInt("i"), o.getLong("f"), o.getLong("t"), o.optString("a").ifEmpty { null }, o.optBoolean("k", false), o.optString("w"), o.optString("n"))
        }
    }.getOrDefault(emptyList())

    private fun write(ctx: Context, list: List<Miss>) {
        val keep = list.filter { it.toMs > System.currentTimeMillis() - 14 * 24 * 3_600_000L }.takeLast(200)
        val a = JSONArray()
        keep.forEach { m ->
            a.put(JSONObject().put("b", m.blockId).put("i", m.index).put("f", m.fromMs).put("t", m.toMs).put("k", m.asked).put("w", m.kind).put("n", m.name).apply { m.answer?.let { put("a", it) } })
        }
        prefs(ctx).edit().putString("list", a.toString()).apply()
    }

    /** The misses still waiting for an answer in the last week, newest first (the Night check screen). */
    fun open(ctx: Context, now: Long = System.currentTimeMillis()): List<Miss> =
        all(ctx).filter { it.answer == null && it.toMs > now - 7 * 24 * 3_600_000L }.sortedByDescending { it.toMs }

    /** Red marks for the day of [now]: unanswered or answered No, as (from, to) minutes after local midnight. */
    fun redToday(ctx: Context, now: Long, zone: ZoneId = ZoneId.systemDefault()): List<Pair<Float, Float>> {
        val day = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val start = day.atStartOfDay(zone).toInstant().toEpochMilli()
        return all(ctx).filter { it.answer != "yes" && it.toMs >= start && it.fromMs < start + 86_400_000L }
            .map { ((it.fromMs - start) / 60_000f).coerceAtLeast(0f) to ((it.toMs - start) / 60_000f).coerceAtMost(1440f) }
    }

    /** Silence ended session [index] of [blockId]: keep the mark and set the night question. */
    fun miss(ctx: Context, blockId: String, index: Int, fromMs: Long, toMs: Long) = unclear(ctx, blockId, index, fromMs, toMs, Evening.CHECK)

    /** Something that Bamboo cannot judge ([kind]): the mark is kept until the question about it is answered. */
    fun unclear(ctx: Context, blockId: String, index: Int, fromMs: Long, toMs: Long, kind: String, name: String = "") {
        synchronized(this) {
            val list = all(ctx)
            if (list.any { it.blockId == blockId && it.index == index }) return
            // While the student is away the mark is there, already answered.
            val away = Evening.on && Evening.away(ctx)
            write(ctx, list + Miss(blockId, index, fromMs, toMs, if (away) "no" else null, asked = away, kind = kind, name = name))
        }
        schedule(ctx)
    }

    /** A cancelled check-in: the mark is there, already answered. */
    fun cancelled(ctx: Context, blockId: String, index: Int, fromMs: Long, toMs: Long) = synchronized(this) {
        val list = all(ctx)
        if (list.none { it.blockId == blockId && it.index == index }) write(ctx, list + Miss(blockId, index, fromMs, toMs, "no", asked = true))
    }

    /** A block ended at [atMs] (any way): the night question waits until half an hour after the last one. */
    fun blockEnded(ctx: Context, atMs: Long) {
        prefs(ctx).edit().putLong("lastEnd", atMs).apply()
        schedule(ctx)
    }

    /** When the night question comes for a miss that ended at [toMs], with the day's last block ending at [lastEndMs]. */
    fun askAt(toMs: Long, lastEndMs: Long): Long = maxOf(toMs, lastEndMs) + AFTER_LAST_MS

    /** Sets the alarm for the night question (the latest miss not yet asked about, and the last block, decide). */
    fun schedule(ctx: Context) {
        ctx.getSystemService(AlarmManager::class.java).cancel(alarm(ctx))
        val now = System.currentTimeMillis()
        val waiting = all(ctx).filter { it.answer == null && !it.asked }
        // Also without an open question: in the evening Bamboo looks for blocks that never began.
        if (waiting.isEmpty()) { if (Evening.on) planEnd(ctx).takeIf { it + AFTER_LAST_MS > now }?.let { set(ctx, it + AFTER_LAST_MS) }; return }
        set(ctx, maxOf(askAt(waiting.maxOf { it.toMs }, dayEnd(ctx, now)), now + 5_000L))
    }

    private fun planEnd(ctx: Context) = if (Evening.on) prefs(ctx).getLong("planEnd", 0) else 0L

    /** The end of the day's last block: of those that ran, and (for the evening questions) of those still planned today. */
    private fun dayEnd(ctx: Context, now: Long, zone: ZoneId = ZoneId.systemDefault()): Long {
        fun day(ms: Long) = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()
        return maxOf(prefs(ctx).getLong("lastEnd", 0), planEnd(ctx).takeIf { day(it) == day(now) } ?: 0L)
    }

    /** The plan has changed: the evening questions come after its last study block: yesterday's, if it ended after midnight, today's, or else tomorrow's. */
    suspend fun planned(ctx: Context, now: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault()) {
        if (!Evening.on) return
        val day = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val end = (-1L..1L).firstNotNullOfOrNull { d -> Evening.lastEnd(ctx, day.plusDays(d), zone)?.takeIf { it + AFTER_LAST_MS > now } } ?: 0L
        prefs(ctx).edit().putLong("planEnd", end).apply()
        schedule(ctx)
    }

    private fun alarm(ctx: Context) = PendingIntent.getBroadcast(
        ctx, ALARM_CODE, Intent(ctx, AttendanceReceiver::class.java).setAction(ACTION_ASK), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun set(ctx: Context, at: Long) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        val pi = alarm(ctx)
        if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
    }

    private val hm = DateTimeFormatter.ofPattern("h:mm", Locale.ENGLISH)
    private val hma = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)

    /** "3:00 – 3:30 pm". */
    fun span(m: Miss, zone: ZoneId = ZoneId.systemDefault()): String {
        val a = Instant.ofEpochMilli(m.fromMs).atZone(zone)
        val b = Instant.ofEpochMilli(m.toMs).atZone(zone)
        return "${(if (a.hour < 12 == b.hour < 12) a.format(hm) else a.format(hma)).lowercase(Locale.ENGLISH)} – ${b.format(hma).lowercase(Locale.ENGLISH)}"
    }

    private fun ensureChannel(ctx: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        ctx.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "Night check", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Once a night: check-ins without an answer."
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            },
        )
    }

    /** The intent that opens Bamboo on the Night check screen. */
    fun openNight(ctx: Context): Intent = Intent(ctx, com.riziuzi.bamboo.ui.MainActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        .putExtra("open", "NIGHT_CHECK")

    /** The alarm went off: one night notification for every miss not yet asked about. Each is asked only once. */
    suspend fun ask(ctx: Context) {
        ensureChannel(ctx)
        val now = System.currentTimeMillis()
        // Somebody sleeps: a question makes a sound, so it waits until half an hour after the alarm.
        com.riziuzi.bamboo.sleep.SleepEngine.state(ctx)?.let { return set(ctx, maxOf(it.wakeAtUtc, now) + AFTER_LAST_MS) }
        runCatching { Evening.gather(ctx, now) }
        val due = synchronized(this) {
            val list = all(ctx)
            val due = list.filter { it.answer == null && !it.asked && askAt(it.toMs, dayEnd(ctx, now)) <= now + 60_000L }
            if (due.isEmpty()) return schedule(ctx)
            val keys = due.map { it.key }.toSet()
            write(ctx, list.map { if (it.key in keys) it.copy(asked = true) else it })
            due.sortedBy { it.fromMs }
        }
        // The evening question switched off in Settings: the red marks wait in Today instead.
        if (!com.riziuzi.bamboo.web.Choices.on(ctx, "nday")) return schedule(ctx)
        val keys = due.joinToString(",") { it.key }
        fun act(action: String, code: Int) = PendingIntent.getBroadcast(
            ctx, NOTE_ID + code,
            Intent(ctx, AttendanceReceiver::class.java).setAction(action).putExtra(EXTRA_KEYS, keys),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val open = PendingIntent.getActivity(ctx, NOTE_ID + 3, openNight(ctx), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val single = due.singleOrNull()
        val n = if (Evening.on) {
            // One question is answered right here. More than one are answered one by one on the page Today.
            val text = if (single != null) Evening.question(single, nameOf(ctx, single)) else due.joinToString("  ·  ") { span(it) }
            note(ctx, text, if (single != null) "One question about today" else "${due.size} questions about today").setContentIntent(open).apply {
                if (single != null) addAction(0, "Yes", act(ACTION_YES, 1)).addAction(0, "No", act(ACTION_NO, 2)) else addAction(0, "Answer", open)
            }.build()
        } else note(ctx, due.joinToString("  ·  ") { span(it) }).setContentIntent(open)
            .addAction(0, "Yes, I was", act(ACTION_YES, 1))
            .addAction(0, "No", act(ACTION_NO, 2))
            .addAction(0, "Review", open)
            .build()
        runCatching { ctx.getSystemService(NotificationManager::class.java).notify(NOTE_ID, n) }
        schedule(ctx)
    }

    private suspend fun nameOf(ctx: Context, m: Miss): String =
        m.name.ifBlank { BambooDb.get(ctx).dao().block(m.blockId)?.let { b -> b.title?.ifBlank { null } ?: b.subject } ?: "Study" }

    private fun note(ctx: Context, spans: String, title: String = "Were you studying at this time?") = with(com.riziuzi.bamboo.notify.Notes) {
        NotificationCompat.Builder(ctx, CHANNEL).setSmallIcon(R.drawable.ic_stat_bamboo).setColor(0xFF2BA379.toInt())
            .setContentTitle(title).setContentText(spans).dressed(ctx, com.riziuzi.bamboo.ui.Pal.KON_THINK, R.drawable.n_ask, spans)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC).setCategory(NotificationCompat.CATEGORY_REMINDER).setAutoCancel(true)
    }

    /** The night question as it looks, for Test › All notifications. */
    fun sample(ctx: Context): android.app.Notification {
        ensureChannel(ctx)
        return note(ctx, "3:00 – 3:30 pm  ·  5:30 – 6:00 pm").setContentIntent(PendingIntent.getActivity(ctx, NOTE_ID + 4, openNight(ctx), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)).build()
    }

    /** The night notification's ✓ or ✕: the same answer for every miss it showed. */
    suspend fun answerAll(ctx: Context, keys: List<String>, yes: Boolean) {
        keys.forEach { answer(ctx, it, yes) }
        runCatching { ctx.getSystemService(NotificationManager::class.java).cancel(NOTE_ID) }
    }

    /**
     * The student answered for [key]. ✓ counts the session after all, for half its coins, and the block's tally
     * and status (which can turn a stopped block into a partial or complete one). ✕ keeps the red mark.
     * Returns the coins given (0 for ✕ or when it was already answered). [part]: only half of the time was studied.
     */
    suspend fun answer(ctx: Context, key: String, yes: Boolean, part: Boolean = false): Int {
        val m = synchronized(this) {
            val list = all(ctx)
            val m = list.firstOrNull { it.key == key && it.answer == null } ?: return 0
            write(ctx, list.map { if (it.key == key) it.copy(answer = if (yes) "yes" else "no") else it })
            // Everything the evening message asked about is answered: the message goes too.
            if (list.none { it.key != key && it.asked && it.answer == null }) runCatching { ctx.getSystemService(NotificationManager::class.java).cancel(NOTE_ID) }
            m
        }
        VoiceLog.add("attendance:${m.key}:${if (part) "part" else if (yes) "yes" else "no"}")
        if (!yes) return 0
        val dao = BambooDb.get(ctx).dao()
        val block = (if (m.kind == Evening.GONE || m.kind == Evening.LATE) Evening.write(ctx, m) else dao.block(m.blockId)) ?: return 0
        if (block.clientEventId == m.blockId && dao.sessionsOf(m.blockId).any { it.sessionIndex == m.index }) return 0
        val now = System.currentTimeMillis()
        val whole = Math.round((m.toMs - m.fromMs).toDouble() / 60_000.0).toInt().coerceAtLeast(1)
        val minutes = if (part) (whole / 2).coerceAtLeast(1) else whole
        val coins = halfCoins(minutes)
        val done = block.completedSessions + 1
        // A piece that was not studied in full does not complete the block.
        val short = (part || m.kind == Evening.STOP) && done >= block.targetSessions && (block.kept < 0 || block.kept + minutes < block.plannedMinutes)
        val updated = block.copy(completedSessions = done, kept = if (block.kept >= 0) block.kept + minutes else block.kept, status = if (short) BlockStatus.PARTIAL.name else Rules.finalStatus(done, block.targetSessions).name)
        val session = SessionRow(
            blockId = block.clientEventId, sessionIndex = if (block.clientEventId == m.blockId) m.index else 0, subjectTag = if (block.clientEventId == m.blockId) null else block.subject, heardText = "✓ at night",
            responseLatencyMs = null, cameraVerified = false, mood = null, subjectConfirmed = false, coinsAwarded = coins,
            completedAtUtc = now, schemaVersion = Rules.SCHEMA_VERSION, ruleVersion = Rules.VERSION, minutes = minutes, half = true,
        )
        val coin = CoinRow(
            id = Ids.new(), amount = coins, reason = "Focus session ${m.index + 1} · ✓ at night",
            refId = m.key, habitDay = block.habitDay, createdAtUtc = now, ruleVersion = Rules.VERSION,
        )
        dao.recordSession(session, coin, updated, listOf(Letters.sessionCompleted(session, now)))
        return coins
    }

    /** ✓ at night gives half the coins of these minutes (rounded up). */
    fun halfCoins(minutes: Int): Int = (Rules.coinsFor(minutes) + 1) / 2
}

/** The night alarm, and the ✓ / ✕ buttons on its notification. */
class AttendanceReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Attendance.ACTION_ASK -> {
                val pending = goAsync()
                CheckIns.scope.launch { try { Attendance.ask(context.applicationContext) } finally { pending.finish() } }
            }
            Attendance.ACTION_YES, Attendance.ACTION_NO -> {
                val keys = intent.getStringExtra(Attendance.EXTRA_KEYS)?.split(',')?.filter { it.isNotBlank() }
                    ?: listOfNotNull(intent.getStringExtra(Attendance.EXTRA_KEY))
                if (keys.isEmpty()) return
                val pending = goAsync()
                CheckIns.scope.launch {
                    try {
                        Attendance.answerAll(context.applicationContext, keys, intent.action == Attendance.ACTION_YES)
                    } finally {
                        pending.finish()
                    }
                }
            }
        }
    }
}
