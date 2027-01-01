package com.riziuzi.bamboo.plan

import android.Manifest
import android.content.Context
import android.provider.Settings
import android.telephony.TelephonyManager
import com.riziuzi.bamboo.core.BlockType
import com.riziuzi.bamboo.core.Ids
import com.riziuzi.bamboo.core.Rules
import com.riziuzi.bamboo.data.BambooDb
import com.riziuzi.bamboo.data.PlanItem
import com.riziuzi.bamboo.phone.AppGuard
import com.riziuzi.bamboo.phone.AskFirst
import com.riziuzi.bamboo.phone.Quiet
import com.riziuzi.bamboo.phone.What
import com.riziuzi.bamboo.sleep.WakePushups
import com.riziuzi.bamboo.text.Subjects
import com.riziuzi.bamboo.ui.goWithout
import com.riziuzi.bamboo.ui.plants.PlantShop
import com.riziuzi.bamboo.web.Choices
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

/**
 * The first minutes of a new student: six screens (js/ob.js) in which they set when they get up, study and sleep. Until the
 * last one is done nothing is planned, so nothing rings and nothing starts. Then all three times are saved together, as the
 * student's own plan. What was set on the way is kept, so that a closed app goes on at the same screen.
 */
object FirstDay {
    private const val DRAFT = "firstdraft"
    private const val STATE = "firstday"
    private const val DONE = "done"
    private const val STEPS = "firststeps"
    private const val ASKED = "firstasked"

    /** A phone on which Bamboo was never used. An update finds the plan of before, and shows nothing of this. */
    fun due(ctx: Context): Boolean = !Choices.flag(ctx, "onboarded") &&
        ctx.getSharedPreferences("plan", Context.MODE_PRIVATE).let { !it.contains("seeded") && !it.contains("lanterns") && !it.contains("goneDay") }

    /** Whoever came this way meets the rest of Bamboo piece by piece. Older phones are left as they are. */
    fun came(ctx: Context): Boolean = Choices.text(ctx, STATE) == DONE

    fun keep(ctx: Context, draft: String) { if (due(ctx) && draft.length < 1_000) Choices.setText(ctx, DRAFT, draft) }

    /** The three times of the last screen. [bed] and [study] count from midnight of the first day and may lie after 1440. */
    suspend fun save(ctx: Context, wake: Int, study: Int, minutes: Int, bed: Int, exam: String, pushups: Int): Boolean {
        if (!due(ctx)) return false
        val now = System.currentTimeMillis()
        val dao = BambooDb.get(ctx).dao()
        val name = exam.trim().take(40)
        Subjects.first(ctx, name)
        WakePushups.set(ctx, pushups)
        val length = minutes.coerceIn(Rules.MIN_FOCUS_MINUTES, Rules.MAX_FOCUS_MINUTES)
        // The same limits as on the screens: study lies between getting up and going to bed.
        val from = study.coerceIn(wake, wake + 1440 - 60 - length)
        val to = bed.coerceIn(from + length, wake + 1440 - 60)
        dao.putPlanItem(PlanItem(Ids.new(), BlockType.SLEEP_WAKE.name, Math.floorMod(to, 1440), (wake + 1440 - to).coerceIn(60, 14 * 60), false, now))
        dao.putPlanItem(
            PlanItem(
                Ids.new(), BlockType.FOCUS.name, Math.floorMod(from, 1440), length, false, now,
                subject = name.ifEmpty { NO_EXAM }, plant = PlantShop.randomOwned(PlantShop.now(ctx).ownedAt.keys, now),
            ),
        )
        ctx.getSharedPreferences("plan", Context.MODE_PRIVATE).edit().putBoolean("seeded", true).putBoolean("lanterns", true).putBoolean("example", false).apply()
        Choices.setText(ctx, STATE, DONE)
        Choices.setText(ctx, DRAFT, "")
        Choices.setTime(ctx, "onboarded", now)
        Choices.setFlag(ctx, "onboarded", true)
        DayPlan.reschedule(ctx)
        return true
    }

    /** The subject of somebody without an exam. */
    private const val NO_EXAM = "Study"

    // ---------------------------------------------------------------- what comes after it, one thing at a time

    /** The question that Home asks next: Kuro before the first study time, the camera on the first evening. Each is asked once. */
    fun card(ctx: Context, plan: List<PlanItem>, now: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault()): String {
        if (!came(ctx)) return ""
        if (!Choices.flag(ctx, "cardkuro") && Choices.on(ctx, "block") && plan.any { it.blockType == BlockType.FOCUS.name } && !(AppGuard.allowed(ctx) && Settings.canDrawOverlays(ctx))) return "kuro"
        val bed = plan.firstOrNull { it.blockType == BlockType.SLEEP_WAKE.name && !it.nap } ?: return ""
        val t = Instant.ofEpochMilli(now).atZone(zone).toLocalTime().let { it.hour * 60 + it.minute }
        val left = Math.floorMod(bed.startMinute - t, 1440)
        return if (!Choices.flag(ctx, "cardcamera") && left <= EVENING && WakePushups.now(ctx) > 0 && !AskFirst.has(ctx, Manifest.permission.CAMERA)) "camera" else ""
    }
    private const val EVENING = 5 * 60

    /** The two questions come first. Only then, or after three days, the list of permissions opens by itself as on other phones. */
    fun waits(ctx: Context, now: Long = System.currentTimeMillis()): Boolean =
        came(ctx) && !(Choices.flag(ctx, "cardkuro") && Choices.flag(ctx, "cardcamera")) && now - Choices.time(ctx, "onboarded") < 3 * 86_400_000L

    /** The answer to a card. After a yes come the explanations, one after the other; a no is kept and not asked again. */
    fun answer(ctx: Context, card: String, yes: Boolean) {
        if (card != "kuro" && card != "camera") return
        Choices.setFlag(ctx, "card$card", true)
        val what = if (card == "kuro") listOf(What.USAGE, What.POP_UP, What.DND) else listOf(What.CAMERA)
        if (yes) { Choices.setText(ctx, STEPS, what.joinToString(",") { it.name }); next(ctx) } else goWithout(ctx, if (card == "kuro") setOf("USAGE", "DND") else setOf("CAMERA"))
    }

    /** Back in Bamboo after one explanation: the next one that is still needed. True: a page opens. */
    fun next(ctx: Context): Boolean {
        val l = Choices.text(ctx, STEPS).split(',').mapNotNull { n -> What.entries.firstOrNull { it.name == n } }
        // The one before this was a no: it is kept, like a no on the page of permissions.
        What.entries.firstOrNull { it.name == Choices.text(ctx, ASKED) }?.let { w -> Choices.setText(ctx, ASKED, ""); if (!granted(ctx, w)) goWithout(ctx, setOf(w.name)) }
        if (l.isEmpty()) return false
        // Without seeing the app in front nothing can be covered: the other two are not asked for then.
        if (l.first() == What.POP_UP && !AppGuard.allowed(ctx)) { Choices.setText(ctx, STEPS, ""); return false }
        val w = l.firstOrNull { !granted(ctx, it) }
        Choices.setText(ctx, STEPS, if (w == null) "" else l.drop(l.indexOf(w) + 1).joinToString(",") { it.name })
        if (w == null) return false
        Choices.setText(ctx, ASKED, w.name)
        AskFirst.go(ctx, w)
        return true
    }

    private fun granted(ctx: Context, w: What): Boolean = when (w) {
        What.USAGE -> AppGuard.allowed(ctx)
        What.POP_UP -> Settings.canDrawOverlays(ctx)
        What.DND -> Quiet.allowed(ctx) || !Quiet.wanted(ctx)
        else -> AskFirst.permission(w)?.let { AskFirst.has(ctx, it) } ?: true
    }

    // ---------------------------------------------------------------- for the screens

    /** What the pages need to know. Null on a phone that never saw the first minutes. */
    fun map(ctx: Context, plan: List<PlanItem>, now: Long): Map<String, Any?>? {
        val on = due(ctx)
        if (!on && !came(ctx)) return null
        return mapOf(
            "on" to if (on) 1 else 0, "draft" to if (on) Choices.text(ctx, DRAFT) else "", "card" to if (on) "" else card(ctx, plan, now),
            "said" to listOf("menu", "else", "pencil", "yuzu").filter { Choices.flag(ctx, "met$it") },
        )
    }

    /** The exams to pick from, for the country of the SIM card or of the phone. */
    fun exams(ctx: Context): List<String> {
        val sim = runCatching { ctx.getSystemService(TelephonyManager::class.java)?.simCountryIso }.getOrNull().orEmpty()
        return EXAMS[sim.ifEmpty { Locale.getDefault().country }.uppercase()] ?: OTHER
    }

    private val OTHER = listOf("IELTS", "TOEFL", "SAT", "GRE", "GMAT", "CFA", "ACCA")
    private val EXAMS = mapOf(
        "IN" to listOf("UPSC", "NEET", "JEE", "SSC", "CAT", "GATE", "CA", "CFA", "CUET"),
        "US" to listOf("SAT", "ACT", "MCAT", "LSAT", "GRE", "GMAT", "CPA", "CFA", "USMLE", "Bar exam"),
        "GB" to listOf("GCSE", "A levels", "UCAT", "LNAT", "ACCA", "CFA", "SQE"),
        "PK" to listOf("CSS", "MDCAT", "ECAT", "CA", "ACCA", "IELTS"),
        "BD" to listOf("BCS", "HSC", "SSC", "IELTS", "ACCA"),
        "NG" to listOf("JAMB", "WAEC", "NECO", "ICAN", "ACCA"),
        "PH" to listOf("UPCAT", "CPA", "Nursing board", "Bar exam", "Civil service"),
        "ID" to listOf("UTBK", "CPNS", "IELTS", "TOEFL"),
        "DE" to listOf("Abitur", "TMS", "Staatsexamen", "TestDaF", "GMAT", "CFA"),
        "FR" to listOf("Brevet", "Baccalauréat", "Concours", "TOEFL", "GMAT"),
        "BR" to listOf("ENEM", "FUVEST", "OAB", "Concurso"),
        "CN" to listOf("Gaokao", "Kaoyan", "CET-6", "Guokao", "IELTS"),
        "JP" to listOf("Kyotsu test", "TOEIC", "JLPT", "EIKEN"),
        "KR" to listOf("Suneung", "TOEIC", "TOPIK", "PSAT"),
        "AU" to listOf("ATAR", "GAMSAT", "UCAT", "CPA", "CFA"),
        "CA" to listOf("MCAT", "LSAT", "GMAT", "CPA", "CFA", "IELTS"),
    )
}
