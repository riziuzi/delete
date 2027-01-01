package tests

import com.riziuzi.bamboo.phone.AppGuard
import com.riziuzi.bamboo.phone.What
import com.riziuzi.bamboo.plan.FirstDay
import com.riziuzi.bamboo.sleep.SleepService
import com.riziuzi.bamboo.sleep.WakePushups
import com.riziuzi.bamboo.web.Choices
import fake.Clock
import fake.Phone

/** The last of the six first screens: everything that was set is saved together. */
internal fun Day.firstDay(wake: String = "06:30", study: String = "19:00", min: Int = 60, bed: String = "23:00", exam: String = "NEET", push: Int = 5) {
    val w = min(wake); fun after(t: String) = min(t).let { if (it < w) it + 1440 else it }
    act("firstday", "wake" to w, "study" to after(study), "min" to min, "bed" to after(bed), "exam" to exam, "push" to push)
}
private fun Day.first() = state().optJSONObject("first")
private val Day.study get() = db.plan.values.first { it.blockType == "FOCUS" }

/** What a new student meets: six screens, then Home, and everything else one after the other. */
fun firstCases() = area("First minutes") {
    case("O-10", "The six screens finished at 8 am, at 6:55 pm, at 11:30 pm, and after the chosen bedtime: what begins today, and what tomorrow") {
        // finished at, study at, bedtime -> first study, the night that runs or the next alarm
        class Row(val at: String, val study: String, val bed: String, val first: String, val alarm: String)
        listOf(
            Row("08:00", "19:00", "23:00", "2026-12-28 19:00", "2026-12-29 06:30"),
            Row("18:55", "19:00", "23:00", "2026-12-28 19:00", "2026-12-29 06:30"),
            Row("23:30", "19:00", "23:45", "2026-12-29 19:00", "2026-12-29 06:30"),
            Row("23:30", "19:00", "23:00", "2026-12-29 19:00", "2026-12-29 06:30"),
            Row("00:40", "19:00", "00:30", "2026-12-28 19:00", "2026-12-28 06:30"),
        ).forEach { r ->
            newPhone(r.at); firstDay(study = r.study, bed = r.bed); putDown()
            val start = Clock.ms; var ring = 0L; var began = 0L
            while (Clock.ms < start + 26 * 3_600_000L && (ring == 0L || began == 0L)) {
                seconds(20); if (ring == 0L && night?.ringing == true) { ring = Clock.ms; SleepService.firstRep(app); seconds(15); SleepService.done(app); seconds(2) }
                if (began == 0L) running?.takeIf { it.blockType == "FOCUS" }?.let { began = it.startedAtUtc }
            }
            fun t(ms: Long) = if (ms == 0L) "never" else java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneId.systemDefault()).toLocalDateTime().toString().replace('T', ' ').take(16)
            same(listOf(r.first, r.alarm), listOf(t(began), t(ring)), "finished at ${r.at}, bed at ${r.bed}:")
        }
    }
    case("O-11", "Closed on any screen: what was set is kept and given back; before the end nothing is planned, and a second tap on the last button saves nothing twice") {
        newPhone("10:00"); same(1, first()?.optInt("on")); act("firstdraft", "d" to org.json.JSONObject().put("k", "study").put("wake", 360).put("st", 1080)); killed(); wait(5); openBamboo()
        val d = org.json.JSONObject(first()!!.getString("draft")); same(listOf("study", 360, 1080), listOf(d.getString("k"), d.getInt("wake"), d.getInt("st"))); same(0, db.plan.size, "planned before the end"); yes(!Choices.flag(app, "onboarded"))
        restart(); openBamboo(); same(1, first()?.optInt("on"), "after a restart of the phone")
        firstDay(); val before = plans(); firstDay(wake = "09:00"); same(before, plans()); same(2, db.plan.size); same(0, first()?.optInt("on")); killed(); openBamboo(); same(2, db.plan.size, "after the next opening")
    }
    case("O-15", "The names of the first subject: the exam hangs on the lantern; UPSC brings its ten subjects, no exam is called Study") {
        listOf("NEET" to ("NEET" to 1), "UPSC" to ("UPSC" to 11), "" to ("Study" to 1), "  State exam in biology and chemistry, second part " to ("State exam in biology and chemistry, sec" to 1)).forEach { (e, w) ->
            newPhone("10:00"); firstDay(exam = e); same(w, study.subject to run { db.allTags().size })
        }
        newPhone("10:00"); same("UPSC", first()!!.getJSONArray("exams").getString(0)); fake.Setup.sim = "us"; same("SAT", first()!!.getJSONArray("exams").getString(0)); fake.Setup.sim = "zz"; same("IELTS", first()!!.getJSONArray("exams").getString(0))
    }
    case("O-16", "With and without push-ups, a study time after midnight, and limits: what is saved is what stood there") {
        newPhone("10:00"); firstDay(wake = "11:00", study = "00:30", min = 90, bed = "02:30", push = 0); same("00:30 90 02:30", "${hm(study.startMinute)} ${study.minutes} ${hm(db.plan.values.first { it.blockType != "FOCUS" }.startMinute)}"); same(0, WakePushups.now(app)); same("11:00", nextWake())
        // Something impossible from outside never lies inside sleep.
        newPhone("10:00"); firstDay(study = "23:30", bed = "23:00"); same("23:30-00:30", times(study.id), "the study time that was chosen"); db.plan.values.first { it.blockType != "FOCUS" }.let { n -> same("00:30-06:30", times(n.id), "the night begins after the study, and the alarm stays") }
    }
    case("O-13", "Microphone and notifications refused: the way goes on to Home, and the first study runs and asks without them") {
        newPhone("18:00"); fake.Setup.typesOnly = true; Phone.denied += listOf("android.permission.RECORD_AUDIO", "android.permission.POST_NOTIFICATIONS"); Phone.notesAllowed = false
        act("open", "w" to "notes1"); agree(What.NOTIFICATIONS, ok = false); firstDay(); same(0, first()?.optInt("on")); openBamboo(); go("19:05"); same("FOCUS", running?.blockType); putDown(); val id = running!!.clientEventId; val t = Clock.ms
        for (time in listOf("19:30", "20:00")) { go(time); asked(); yes(page("CheckInActivity", at(Day.MON, time) - 1000).isNotEmpty()) { "the page of the check-in did not open at $time" }; say("cell biology, chapter 2") }
        same("COMPLETED 2 60", db.blocks[id]!!.let { "${it.status} ${it.completedSessions} ${it.kept}" }); same(listOf("cell biology, chapter 2"), db.sessions.values.filter { it.blockId == id }.map { it.heardText?.lowercase()?.trimEnd('.') }.distinct()); same(20, db.coins.values.sumOf { it.amount }, "coins"); yes(notes(t).isEmpty()) { "a notification although they are refused" }
    }
    case("O-14", "An update of a phone that was used before: no first screens, no cards and no lines; plan, coins and history stay") {
        phone("08:50"); plan(study("Maths", "09:00", "09:30"), sleep("22:00", "06:00")); putDown(); go("09:30"); asked(); say("maths"); go("09:35"); val before = Triple(plans(), run { db.coinsNow() }, db.blocks.size); yes(before.second > 0) { "no coins" }
        killed(); openBamboo(); same(before, Triple(plans(), run { db.coinsNow() }, db.blocks.size)); same(null, first()); yes(!FirstDay.waits(app))
        // Also a phone where the app was opened long ago but the flag is not there yet.
        phone("08:50"); Choices.setFlag(app, "onboarded", false); same(null, first())
    }
    case("O-17", "Kuro asks on Home before the first study, Toki on the first evening: a yes opens one explanation after the other, a no is kept, and each comes once") {
        newPhone("10:00"); Phone.usageAccess = false; Phone.overlay = false; Phone.notes.isNotificationPolicyAccessGranted = false; Phone.denied += "android.permission.CAMERA"; firstDay(); same("kuro", first()?.optString("card"))
        val t = Clock.ms; act("card", "k" to "kuro", "yes" to 1); same(1, page("AskFirstActivity", t).size); Phone.usageAccess = true; seconds(3); openBamboo(); same(2, page("AskFirstActivity", t).size, "after the first switch"); Phone.overlay = true; seconds(3); openBamboo(); same(3, page("AskFirstActivity", t).size); openBamboo(); same(3, page("AskFirstActivity", t).size, "after the last one")
        yes("DND" in fake.Setup.without) { "the no is not kept: ${fake.Setup.without}" }; same("", first()?.optString("card")); go("18:30"); same("camera", first()?.optString("card")); act("card", "k" to "camera", "yes" to 0); same("", first()?.optString("card")); yes("CAMERA" in fake.Setup.without)
        // The first switch refused: without it nothing can be covered, so the others are not asked for.
        newPhone("10:00"); Phone.usageAccess = false; Phone.overlay = false; firstDay(); val u = Clock.ms; act("card", "k" to "kuro", "yes" to 1); openBamboo(); same(1, page("AskFirstActivity", u).size)
        // No push-ups: the camera is never asked for.
        newPhone("10:00"); Phone.denied += "android.permission.CAMERA"; firstDay(push = 0); act("card", "k" to "kuro", "yes" to 0); go("21:00"); same("", first()?.optString("card"))
    }
    case("O-18", "Each line comes once: what was said is kept over a restart") {
        newPhone("10:00"); firstDay(); same(0, first()!!.getJSONArray("said").length()); act("met", "k" to "menu"); act("met", "k" to "pencil"); restart(); openBamboo(); same(listOf("menu", "pencil"), first()!!.getJSONArray("said").let { a -> List(a.length()) { a.getString(it) } })
    }
}
private fun Day.nextWake() = db.plan.values.first { it.blockType != "FOCUS" }.let { hm(it.startMinute + it.minutes) }
