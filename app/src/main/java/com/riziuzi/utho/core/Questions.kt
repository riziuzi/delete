package com.riziuzi.utho.core

import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.riziuzi.utho.alarm.AlarmScheduler
import com.riziuzi.utho.alarm.Notifications
import com.riziuzi.utho.data.Exams
import com.riziuzi.utho.data.Prefs
import com.riziuzi.utho.data.Store
import com.riziuzi.utho.data.Summaries
import com.riziuzi.utho.ui.MainActivity
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.ZonedDateTime

/**
 * A yes/no question Utho asks to fit itself to the student: add a subject, count an app as study, move the
 * study reminder, ask less often. "No" means never again.
 * [type]: "subject" (arg = name), "app" (arg = package, label = app name), "remind" (arg = minute of the day,
 * label = usual start minute), "every" (arg = seconds between check-ins).
 */
data class Question(val id: String, val type: String, val arg: String, val label: String, val day: Long, val state: String = "open")

data class QState(val list: List<Question> = emptyList(), val never: Set<String> = emptySet(), val expired: Map<String, Long> = emptyMap()) {
    val open: List<Question> get() = list.filter { it.state == "open" }
}

/** The rules, kept apart from Android so they can be tested. */
object QuestionRules {
    const val MAX_NEW_PER_DAY = 3
    const val EXPIRE_DAYS = 7
    /** An unanswered question that expired may come back after this many days. */
    const val RETRY_DAYS = 30

    /** Expires old open questions and adds new [candidates] (at most [MAX_NEW_PER_DAY] made today). */
    fun merge(s: QState, candidates: List<Question>, today: Long): QState {
        val expiredNow = s.list.filter { it.state == "open" && today - it.day >= EXPIRE_DAYS }
        var list = s.list.filter { it !in expiredNow }
        val expired = s.expired + expiredNow.associate { it.id to today }
        var madeToday = list.count { it.day == today }
        for (q in candidates) {
            if (madeToday >= MAX_NEW_PER_DAY) break
            if (list.any { it.id == q.id } || q.id in s.never) continue
            val gone = expired[q.id]
            if (gone != null && today - gone < RETRY_DAYS) continue
            list = list + q.copy(day = today, state = "open")
            madeToday++
        }
        // Answered questions are kept only a while (to know what was made today).
        list = list.filter { it.state == "open" || today - it.day < EXPIRE_DAYS }
        return QState(list, s.never, expired.filterValues { today - it < RETRY_DAYS })
    }

    fun answer(s: QState, id: String, yes: Boolean): QState = QState(
        s.list.map { if (it.id == id) it.copy(state = if (yes) "yes" else "no") else it },
        if (yes) s.never else s.never + id,
        s.expired,
    )

    /** Subject names said in [texts] on at least two different days that aren't one of [subjects]. */
    fun newSubjects(texts: List<Pair<Long, String>>, subjects: List<String>, known: List<String>): List<String> {
        val have = subjects.map { it.lowercase() }.toSet()
        return known.filter { it.lowercase() !in have }.filter { name ->
            val re = Regex("(^|[^a-z])" + Regex.escape(name.lowercase()) + "($|[^a-z])")
            texts.filter { re.containsMatchIn(it.second.lowercase()) }.map { it.first }.distinct().size >= 2
        }
    }

    /** A reminder time 15 minutes before the usual start, when the reminder is an hour or more too early. */
    fun betterReminder(firstStarts: List<Int>, reminderMin: Int): Int? {
        if (firstStarts.size < 4) return null
        val usual = firstStarts.sorted()[firstStarts.size / 2]
        if (usual - reminderMin < 60) return null
        return ((usual - 15) / 15) * 15
    }

    /** Ask every 45 minutes when nearly every check-in gets an answer and they come more often than that. */
    fun lessOften(asked: Int, answered: Int, everySec: Int): Int? =
        if (asked >= 12 && answered * 10 >= asked * 9 && everySec < 45 * 60) 45 * 60 else null
}

/** Questions stored on the phone, and the Android side: what to ask, the answers, the quiet notification. */
object Questions {
    private val EXTRA_SUBJECTS = listOf(
        "Sociology", "Anthropology", "Public Administration", "PSIR", "Philosophy", "Psychology", "Mathematics",
        "Physics", "Chemistry", "Biology", "Botany", "Zoology", "Accountancy", "Statistics", "Computer", "Agriculture",
        "Commerce", "Law", "Medical Science", "Literature", "Answer writing", "Revision", "Current affairs", "Ethics",
    )

    fun known(): List<String> = (Exams.all.flatMap { it.subjects } + EXTRA_SUBJECTS).distinctBy { it.lowercase() }

    fun read(ctx: Context): QState = runCatching {
        val o = JSONObject(Prefs(ctx).questionsJson)
        val list = (o.optJSONArray("q") ?: JSONArray()).let { a ->
            (0 until a.length()).map { i ->
                val q = a.getJSONObject(i)
                Question(q.getString("id"), q.getString("t"), q.optString("a"), q.optString("l"), q.getLong("d"), q.optString("s", "open"))
            }
        }
        val never = (o.optJSONArray("never") ?: JSONArray()).let { a -> (0 until a.length()).map { a.getString(it) }.toSet() }
        val exp = o.optJSONObject("exp")
        val expired = exp?.keys()?.asSequence()?.associateWith { exp.getLong(it) } ?: emptyMap()
        QState(list, never, expired)
    }.getOrDefault(QState())

    private fun write(ctx: Context, s: QState) {
        val o = JSONObject()
        o.put("q", JSONArray().apply {
            s.list.forEach { put(JSONObject().put("id", it.id).put("t", it.type).put("a", it.arg).put("l", it.label).put("d", it.day).put("s", it.state)) }
        })
        o.put("never", JSONArray(s.never.toList()))
        o.put("exp", JSONObject().apply { s.expired.forEach { (k, v) -> put(k, v) } })
        Prefs(ctx).questionsJson = o.toString()
    }

    private fun today(): Long = LocalDate.now(Summaries.zone).toEpochDay()

    fun open(ctx: Context): List<Question> = read(ctx).open

    /** Looks at the last week and adds what's worth asking (at most 3 new a day). */
    fun refresh(ctx: Context) {
        val p = Prefs(ctx)
        if (!p.setupDone) return
        val store = Store.get(ctx)
        val now = System.currentTimeMillis()
        val weekAgo = now - 7 * 24 * 3600_000L
        val out = mutableListOf<Question>()
        // Subjects said in check-ins that aren't in the list.
        val texts = (store.freeNotes + store.sessions.flatMap { it.checkIns })
            .filter { it.timeMs > weekAgo && it.text.isNotBlank() }
            .map { Summaries.dateOf(it.timeMs).toEpochDay() to it.text }
        QuestionRules.newSubjects(texts, p.subjects, known()).forEach { out += Question("subject:$it", "subject", it, "", 0) }
        // The study reminder comes long before the usual start.
        if (p.studyReminderOn) {
            val firsts = store.sessions.filter { it.startMs > weekAgo }.groupBy { Summaries.dateOf(it.startMs) }
                .map { (_, s) -> com.riziuzi.utho.data.Plan.minuteOfDay(s.minOf { it.startMs }) }
            QuestionRules.betterReminder(firsts, p.studyReminderMin)?.let { m ->
                val usual = firsts.sorted()[firsts.size / 2]
                out += Question("remind:$m", "remind", "$m", "$usual", 0)
            }
        }
        // Nearly every check-in answered: fewer interruptions.
        if (p.checkInOn) {
            val asked = store.sessions.filter { it.startMs > weekAgo }.flatMap { it.checkIns }.filter { it.kind != CheckInKind.SWITCH }
            QuestionRules.lessOften(asked.size, asked.count { it.kind == CheckInKind.SPOKEN && it.text.isNotBlank() }, p.checkInSec)?.let { s ->
                out += Question("every:$s", "every", "$s", "", 0)
            }
        }
        write(ctx, QuestionRules.merge(read(ctx), out, today()))
    }

    /** After "It was for study": ask once whether the app should always count. */
    fun offerStudyApp(ctx: Context, pkg: String, label: String) {
        if (pkg.isBlank() || pkg in Prefs(ctx).studyApps) return
        write(ctx, QuestionRules.merge(read(ctx), listOf(Question("app:$pkg", "app", pkg, label, 0)), today()))
    }

    fun answer(ctx: Context, q: Question, yes: Boolean) {
        val p = Prefs(ctx)
        if (yes) {
            when (q.type) {
            "subject" -> p.subjects = p.subjects + q.arg
            "app" -> {
                p.studyApps = p.studyApps + q.arg
                p.studyAppNames = runCatching { JSONObject(p.studyAppNames) }.getOrDefault(JSONObject()).put(q.arg, q.label).toString()
                Thread { runCatching { com.riziuzi.utho.data.PhoneUse.refresh(ctx) } }.start()
            }
            "remind" -> {
                p.studyReminderMin = q.arg.toIntOrNull() ?: p.studyReminderMin
                p.studyReminderOn = true
                AlarmScheduler.scheduleReminders(ctx)
            }
            "every" -> {
                p.checkInSec = q.arg.toIntOrNull() ?: p.checkInSec
                AlarmScheduler.scheduleNextCheckIn(ctx)
            }
            }
        }
        write(ctx, QuestionRules.answer(read(ctx), q.id, yes))
        if (open(ctx).isEmpty()) Notifications.cancel(ctx, Notifications.ID_QUESTIONS)
    }

    /** For testing: one question of each kind now. */
    fun addSamples(ctx: Context) {
        val t = today()
        val s = read(ctx)
        val extra = listOf(
            Question("subject:Sociology", "subject", "Sociology", "", t),
            Question("app:com.google.android.youtube", "app", "com.google.android.youtube", "YouTube", t),
            Question("every:2700", "every", "2700", "", t),
        ).filter { q -> s.list.none { it.id == q.id } }
        write(ctx, QState(s.list + extra, s.never - extra.map { it.id }.toSet(), s.expired))
    }
}

/** Once a day near the end of the day: a silent notification when questions are waiting. Never during study. */
object QuestionsAlarm {
    const val ACTION = "com.riziuzi.utho.QUESTIONS"
    private const val REQ = 24
    private const val REQ_RETRY = 25

    /** 30 minutes before bedtime, or 9:30 PM. */
    private fun atMin(p: Prefs): Int = if (p.bedtimeOn) (p.sleepMin - 30).coerceIn(18 * 60, 23 * 60) else 21 * 60 + 30

    fun schedule(ctx: Context) {
        val p = Prefs(ctx)
        if (!p.setupDone) return
        val m = atMin(p)
        val at = AlarmTime.next(ZonedDateTime.now(), m / 60, m % 60, 0).toInstant().toEpochMilli()
        AlarmScheduler.quiet(ctx, ACTION, REQ, at)
    }

    fun onAlarm(ctx: Context) {
        schedule(ctx)
        runCatching { Questions.refresh(ctx) }
        val open = Questions.open(ctx)
        if (open.isEmpty()) return
        if (Store.get(ctx).activeSession() != null) {
            AlarmScheduler.quiet(ctx, ACTION, REQ_RETRY, System.currentTimeMillis() + 30 * 60_000L)
            return
        }
        val lang = Prefs(ctx).lang
        val open1 = Intent(ctx, MainActivity::class.java).putExtra(MainActivity.EXTRA_OPEN, MainActivity.OPEN_QUESTIONS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val n = NotificationCompat.Builder(ctx, Notifications.CH_QUIET)
            .setSmallIcon(com.riziuzi.utho.R.drawable.ic_tile_study)
            .setContentTitle(if (open.size == 1) lang.t("1 quick question", "1 chhota sawaal") else lang.t("${open.size} quick questions", "${open.size} chhote sawaal"))
            .setContentText(lang.t("Answer with Yes or No", "Haan ya Nahi mein jawaab dein"))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setSilent(true)
            .setVisibility(NotificationCompat.VISIBILITY_SECRET)
            .setContentIntent(Notifications.activityPending(ctx, Notifications.ID_QUESTIONS, open1))
            .setAutoCancel(true)
            .build()
        Notifications.post(ctx, Notifications.ID_QUESTIONS, n)
    }
}
