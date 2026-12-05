package com.riziuzi.utho.data

import android.content.Context
import android.content.SharedPreferences
import com.riziuzi.utho.core.Exercise
import com.riziuzi.utho.core.Lang
import com.riziuzi.utho.core.Level
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray

/** Bumped on every saved change so screens recompute. */
object Changes {
    val tick = MutableStateFlow(0)
    fun bump() {
        tick.value = tick.value + 1
    }
}

enum class VoiceLang { MIX, HINDI, ENGLISH }

/** Settings and profile, stored on the phone. */
class Prefs(context: Context) {
    private val p: SharedPreferences =
        context.applicationContext.getSharedPreferences("utho", Context.MODE_PRIVATE)

    private fun edit(block: SharedPreferences.Editor.() -> Unit) {
        p.edit().apply(block).apply()
        Changes.bump()
    }

    // ---- profile ----
    var setupDone: Boolean
        get() = p.getBoolean("setupDone", false)
        set(v) = edit { putBoolean("setupDone", v) }

    var name: String
        get() = p.getString("name", "") ?: ""
        set(v) = edit { putString("name", v.trim()) }

    /** One of [Exams.keys]. */
    var exam: String
        get() = p.getString("exam", "UPSC") ?: "UPSC"
        set(v) = edit { putString("exam", v) }

    /** Epoch day of the exam, or -1. */
    var examDate: Long
        get() = p.getLong("examDate", -1L)
        set(v) = edit { putLong("examDate", v) }

    var dailyGoalMin: Int
        get() = p.getInt("dailyGoalMin", 360)
        set(v) = edit { putInt("dailyGoalMin", v) }

    var subjects: List<String>
        get() {
            val raw = p.getString("subjects", null) ?: return emptyList()
            return runCatching {
                val a = JSONArray(raw)
                (0 until a.length()).map { a.getString(it) }
            }.getOrDefault(emptyList())
        }
        set(v) = edit { putString("subjects", JSONArray(v.map { it.trim() }.filter { it.isNotEmpty() }.distinct()).toString()) }

    var lang: Lang
        get() = if (p.getString("lang", "en") == "hi") Lang.HI else Lang.EN
        set(v) = edit { putString("lang", if (v == Lang.HI) "hi" else "en") }

    /** "system", "light" or "dark". */
    var theme: String
        get() = p.getString("theme", "system") ?: "system"
        set(v) = edit { putString("theme", v) }

    // ---- auto tracking ----
    /** Count phone use (another app open) during study as not studying. Needs Usage access. */
    var trackPhoneUse: Boolean
        get() = p.getBoolean("trackPhoneUse", true)
        set(v) = edit { putBoolean("trackPhoneUse", v) }

    /** Study plan blocks, as JSON: [{"s":420,"e":510,"t":"Economy"}, ...] (minutes of the day). */
    var planJson: String
        get() = p.getString("plan", "[]") ?: "[]"
        set(v) = edit { putString("plan", v) }

    /** After "Not studying", don't auto-start again before this time (end of that block). */
    var planSkipUntil: Long
        get() = p.getLong("planSkipUntil", 0L)
        set(v) = edit { putLong("planSkipUntil", v) }

    /** Start the timer by itself inside a plan block once the phone is put down. */
    var planAutoStart: Boolean
        get() = p.getBoolean("planAutoStart", false)
        set(v) = edit { putBoolean("planAutoStart", v) }

    /** Auto-start only when the phone lies still (face down or on a stand), read from the motion sensor for a second. */
    var trackStill: Boolean
        get() = p.getBoolean("trackStill", true)
        set(v) = edit { putBoolean("trackStill", v) }

    /** Offer the desk check (phone on a stand, a few photos an hour) when starting study. */
    var deskCheckOn: Boolean
        get() = p.getBoolean("deskCheckOn", false)
        set(v) = edit { putBoolean("deskCheckOn", v) }

    // Desk check state while it runs (written by the desk check service; no screen refresh needed).
    var deskSessionId: Long
        get() = p.getLong("deskSession", -1L)
        set(v) = p.edit().putLong("deskSession", v).apply()
    var deskMisses: Int
        get() = p.getInt("deskMisses", 0)
        set(v) = p.edit().putInt("deskMisses", v).apply()
    var deskFirstMissMs: Long
        get() = p.getLong("deskFirstMiss", -1L)
        set(v) = p.edit().putLong("deskFirstMiss", v).apply()
    var deskAwaySince: Long
        get() = p.getLong("deskAway", -1L)
        set(v) = edit { putLong("deskAway", v) }
    var deskNextMs: Long
        get() = p.getLong("deskNext", 0L)
        set(v) = p.edit().putLong("deskNext", v).apply()
    /** Desk checks of the last days, as JSON: [{"t":..,"r":"yes","n":".."}]. */
    var deskLogJson: String
        get() = p.getString("deskLog", "[]") ?: "[]"
        set(v) = edit { putString("deskLog", v) }

    // The user has read and agreed to what each of these uses (Google Play's "prominent disclosure").
    var deskConsent: Boolean
        get() = p.getBoolean("deskConsent", false)
        set(v) = edit { putBoolean("deskConsent", v) }
    var usageConsent: Boolean
        get() = p.getBoolean("usageConsent", false)
        set(v) = edit { putBoolean("usageConsent", v) }
    var micConsent: Boolean
        get() = p.getBoolean("micConsent", false)
        set(v) = edit { putBoolean("micConsent", v) }

    /** A break said in a check-in ("break 10 minute"): the subject to go back to, and when it ends. */
    var breakSubject: String
        get() = p.getString("breakSubject", "") ?: ""
        set(v) = p.edit().putString("breakSubject", v).apply()
    var breakUntil: Long
        get() = p.getLong("breakUntil", 0L)
        set(v) = edit { putLong("breakUntil", v) }
    /** When the break started, for the break screen's bar. */
    var breakStartedMs: Long
        get() = p.getLong("breakStarted", 0L)
        set(v) = p.edit().putLong("breakStarted", v).apply()

    /** The day (epoch day) the "put the phone face down" tip was last shown: once a day at most. */
    var faceTipDay: Long
        get() = p.getLong("faceTipDay", -1L)
        set(v) = p.edit().putLong("faceTipDay", v).apply()

    /** One of Accents.keys: "indigo", "teal", "plum", "rose", "ocean". */
    var accent: String
        get() = p.getString("accent", "indigo") ?: "indigo"
        set(v) = edit { putString("accent", v) }

    // ---- wake-up alarm ----
    var alarmEnabled: Boolean
        get() = p.getBoolean("alarmEnabled", false)
        set(v) = edit { putBoolean("alarmEnabled", v) }

    var alarmHour: Int
        get() = p.getInt("alarmHour", 6)
        set(v) = edit { putInt("alarmHour", v) }

    var alarmMinute: Int
        get() = p.getInt("alarmMinute", 0)
        set(v) = edit { putInt("alarmMinute", v) }

    /** Bit 0 = Monday ... bit 6 = Sunday. Default Monday-Saturday. */
    var alarmDays: Int
        get() = p.getInt("alarmDays", 0b0111111)
        set(v) = edit { putInt("alarmDays", v) }

    var exercise: Exercise
        get() = runCatching { Exercise.valueOf(p.getString("exercise", "PUSHUP")!!) }.getOrDefault(Exercise.PUSHUP)
        set(v) = edit { putString("exercise", v.name) }

    /** Reps, or seconds for a plank. */
    var alarmTarget: Int
        get() = p.getInt("alarmTarget", 40)
        set(v) = edit { putInt("alarmTarget", v) }

    var level: Level
        get() = runCatching { Level.valueOf(p.getString("level", "EASY")!!) }.getOrDefault(Level.EASY)
        set(v) = edit { putString("level", v.name) }

    var awakeCheck: Boolean
        get() = p.getBoolean("awakeCheck", false)
        set(v) = edit { putBoolean("awakeCheck", v) }

    var emergencySec: Int
        get() = p.getInt("emergencySec", 20)
        set(v) = edit { putInt("emergencySec", v) }

    var beepVolume: Int
        get() = p.getInt("beepVolume", 80)
        set(v) = edit { putInt("beepVolume", v) }

    // ---- study ----
    /** Minutes between voice check-ins while studying. 0 = off. */
    /** Sound when a voice note's mic opens and closes (see Earcons): bowl, chime, drop, pad or off. */
    var checkInSound: String
        get() = p.getString("checkInSound", com.riziuzi.utho.voice.Earcons.DEFAULT) ?: com.riziuzi.utho.voice.Earcons.DEFAULT
        set(v) = edit { putString("checkInSound", v) }

    /** How long the timed check-in pop-up listens, in seconds. */
    var listenSeconds: Int
        get() = p.getInt("listenSeconds", 15)
        set(v) = edit { putInt("listenSeconds", v) }

    /** Check-ins while studying on or off (the chosen interval is kept when off). */
    var checkInOn: Boolean
        get() = p.getBoolean("checkInOn", p.getInt("checkInMin", 30) > 0)
        set(v) = edit { putBoolean("checkInOn", v) }

    /** Time between check-ins, in seconds, as set on the hour/minute/second dial. */
    var checkInSec: Int
        get() = p.getInt("checkInSec", p.getInt("checkInMin", 30).let { if (it > 0) it * 60 else 30 * 60 })
        set(v) = edit { putInt("checkInSec", v) }

    /** Seconds between check-ins, or 0 when check-ins are off. */
    val checkInEverySec: Int get() = if (checkInOn) checkInSec else 0

    var nextCheckInMs: Long
        get() = p.getLong("nextCheckInMs", -1L)
        set(v) = edit { putLong("nextCheckInMs", v) }

    var voiceLang: VoiceLang
        get() = runCatching { VoiceLang.valueOf(p.getString("voiceLang", "MIX")!!) }.getOrDefault(VoiceLang.MIX)
        set(v) = edit { putString("voiceLang", v.name) }

    /**
     * Use the phone's regular (Google) voice when no silent engine is on the phone. It opens the mic itself
     * and plays its own sounds, so it's off unless the user turns it on.
     */
    var googleVoice: Boolean
        get() = p.getBoolean("googleVoice", false)
        set(v) = edit { putBoolean("googleVoice", v) }

    // ---- a check-in that got no answer, which can still be answered from its notification ----
    /** The stopped session, or -1 when nothing is waiting. */
    var reviveSession: Long
        get() = p.getLong("reviveSession", -1L)
        set(v) = edit { putLong("reviveSession", v) }

    /** When the unanswered check-in was. */
    var reviveTime: Long
        get() = p.getLong("reviveTime", -1L)
        set(v) = edit { putLong("reviveTime", v) }

    /** Until when an answer still continues that study session. */
    var reviveUntil: Long
        get() = p.getLong("reviveUntil", -1L)
        set(v) = edit { putLong("reviveUntil", v) }

    var studyReminderOn: Boolean
        get() = p.getBoolean("studyReminderOn", true)
        set(v) = edit { putBoolean("studyReminderOn", v) }

    /** Minute of the day. */
    var studyReminderMin: Int
        get() = p.getInt("studyReminderMin", 9 * 60)
        set(v) = edit { putInt("studyReminderMin", v) }

    var journalReminderOn: Boolean
        get() = p.getBoolean("journalReminderOn", true)
        set(v) = edit { putBoolean("journalReminderOn", v) }

    var journalReminderMin: Int
        get() = p.getInt("journalReminderMin", 22 * 60)
        set(v) = edit { putInt("journalReminderMin", v) }

    fun clearAll() = edit { clear() }
}

/** Exams shown at setup, with their starting subjects. */
object Exams {
    data class Exam(val key: String, val name: String, val subjects: List<String>)

    val all = listOf(
        Exam("UPSC", "UPSC CSE", listOf("Polity", "History", "Geography", "Economy", "Environment", "Science & Tech", "Ethics", "Essay", "CSAT", "Current affairs")),
        Exam("PSC", "State PSC", listOf("Polity", "History", "Geography", "Economy", "State GK", "Current affairs", "CSAT")),
        Exam("SSC", "SSC (CGL, CHSL)", listOf("Maths", "Reasoning", "English", "General awareness")),
        Exam("BANK", "Banking (IBPS, SBI)", listOf("Quant", "Reasoning", "English", "Banking awareness", "Current affairs")),
        Exam("RRB", "Railways (RRB)", listOf("Maths", "Reasoning", "General science", "General awareness")),
        Exam("DEF", "Defence (NDA, CDS)", listOf("Maths", "English", "General knowledge")),
        Exam("NEET", "NEET", listOf("Physics", "Chemistry", "Biology")),
        Exam("JEE", "JEE", listOf("Physics", "Chemistry", "Maths")),
        Exam("TET", "Teaching (CTET, TET)", listOf("Child development", "Maths", "EVS", "Language")),
        Exam("OTHER", "Other", listOf("Reading", "Practice", "Revision")),
    )

    fun byKey(key: String) = all.firstOrNull { it.key == key } ?: all.first()
}
