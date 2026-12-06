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
        set(v) = edit {
            putBoolean("setupDone", v)
            if (v) putInt("setupVersion", SETUP_VERSION)
        }

    /** The setup last finished on this phone. An older one (from an earlier build) runs the new setup once, pre-filled. */
    val setupVersion: Int get() = p.getInt("setupVersion", 0)

    /** The intro was seen (or skipped) once; setup then starts at the exam. */
    var introSeen: Boolean
        get() = p.getBoolean("introSeen", false)
        set(v) = edit { putBoolean("introSeen", v) }

    // ---- bedtime ----
    /** Put the phone down at bedtime: a reminder, then the alarm if the phone is still in use 5 minutes later. */
    var bedtimeOn: Boolean
        get() = p.getBoolean("bedtimeOn", true)
        set(v) = edit { putBoolean("bedtimeOn", v) }

    /** Bedtime, minute of the day. */
    var sleepMin: Int
        get() = p.getInt("sleepMin", 23 * 60)
        set(v) = edit { putInt("sleepMin", v) }

    // ---- what setup turned on (asked again only if turned off later in Android) ----
    /** Names of the [com.riziuzi.utho.ui.Need]s that were on when setup finished. */
    var grantedAtSetup: Set<String>
        get() = p.getStringSet("grantedAtSetup", emptySet()) ?: emptySet()
        set(v) = edit { putStringSet("grantedAtSetup", v) }

    /** Brand pages that can't be read back (auto-start): opened once in setup. */
    var visitedNeeds: Set<String>
        get() = p.getStringSet("visitedNeeds", emptySet()) ?: emptySet()
        set(v) = edit { putStringSet("visitedNeeds", v) }

    // ---- counting ----
    /** "later": not-sure time counts until you say no at night; "confirm": only confirmed time counts. */
    var countMode: String
        get() = p.getString("countMode", "later") ?: "later"
        set(v) = edit { putString("countMode", v) }

    /** Apps the user said count as study (package names), on top of the built-in list. */
    var studyApps: Set<String>
        get() = p.getStringSet("studyApps", emptySet()) ?: emptySet()
        set(v) = edit { putStringSet("studyApps", v) }

    /** Names for [studyApps], as JSON {"pkg": "Label"}. */
    var studyAppNames: String
        get() = p.getString("studyAppNames", "{}") ?: "{}"
        set(v) = edit { putString("studyAppNames", v) }

    /** The end of the last phone-use stretch already told about ("Back to Polity"). */
    var lastGapToldMs: Long
        get() = p.getLong("lastGapTold", 0L)
        set(v) = p.edit().putLong("lastGapTold", v).apply()

    // ---- first days ----
    var getStartedHidden: Boolean
        get() = p.getBoolean("getStartedHidden", false)
        set(v) = edit { putBoolean("getStartedHidden", v) }

    /** The night check was opened at least once (ticks "Check your day tonight"). */
    var nightCheckSeen: Boolean
        get() = p.getBoolean("nightCheckSeen", false)
        set(v) = edit { putBoolean("nightCheckSeen", v) }

    /** Tips: JSON {"id": {"done": bool, "closed": n}, "day": epochDay of the last tip shown}. */
    var tipsJson: String
        get() = p.getString("tips", "{}") ?: "{}"
        set(v) = edit { putString("tips", v) }

    /** Questions, as JSON (see Questions). */
    var questionsJson: String
        get() = p.getString("questions", "{}") ?: "{}"
        set(v) = edit { putString("questions", v) }

    /** Times the other phone place was offered (at most twice), and the day of the last offer. */
    var placeOffers: Int
        get() = p.getInt("placeOffers", 0)
        set(v) = edit { putInt("placeOffers", v) }
    var placeOfferDay: Long
        get() = p.getLong("placeOfferDay", -1L)
        set(v) = edit { putLong("placeOfferDay", v) }

    // ---- testing (DEV) ----
    /** The key server for the cloud voice test (empty = off). */
    var voiceServerUrl: String
        get() = p.getString("voiceServerUrl", "") ?: ""
        set(v) = edit { putString("voiceServerUrl", v.trim().trimEnd('/')) }

    /** The token the key server expects (DEV). */
    var voiceServerToken: String
        get() = p.getString("voiceServerToken", "") ?: ""
        set(v) = edit { putString("voiceServerToken", v.trim()) }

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

/** Raise when setup changes enough that phones set up with an older build should see it once. */
const val SETUP_VERSION = 2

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
