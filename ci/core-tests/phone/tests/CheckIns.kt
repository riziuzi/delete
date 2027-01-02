package tests

import com.riziuzi.bamboo.focus.Attendance
import com.riziuzi.bamboo.focus.CheckIns
import com.riziuzi.bamboo.focus.Evening
import com.riziuzi.bamboo.focus.Heard
import fake.Phone

private fun Day.block(from: String = "09:00", to: String = "10:00") { phone("08:58"); plan(study("Maths", from, to)); putDown(); wait(31); asked() }
private fun Day.button2() = run { com.riziuzi.bamboo.rest.NextRule.of(com.riziuzi.bamboo.rest.NextRule.facts(app)) }.word
private fun Day.last() = db.sessions.values.maxByOrNull { it.completedAtUtc }

/** What was said, and what it does to the block. */
fun checkInCases() = area("Check-in answers") {
    case("C-01", "Any spoken words count at once, whatever is said, and the block goes on") {
        for (w in listOf("I solved ten questions of algebra", "yes", "done", "haan", "ho gaya", "no", "nahi padha", "I did not study", "I know history now", "no confidence motion", "nai shiksha niti", "no doubts left in algebra")) { block(); say(w); same(1, running?.completedSessions, "'$w'"); same(30, last()?.minutes, "'$w' minutes") }
    }
    for ((k, p) in listOf("maths padha" to "Maths", "polity ke notes banaye" to "Polity", "history revise kiya" to "History", "I was reading about the constitution" to "Polity", "geometry ke sawal kiye" to "Maths", "itihas padha" to "History", "bhugol padha" to "Geography").withIndex())
        case("C-04${'a' + k}", "Hindi and English mixed: '${p.first}' names ${p.second}, and the half hour still belongs to the subject of the block") { block(); say(p.first); same("Maths", last()?.subjectTag) }
    case("C-06", "Another subject than that of the block is named: the time belongs to the block's subject everywhere, and the words are kept as said") {
        block(); say("I read history instead"); same("Maths", last()?.subjectTag); same(1, running?.completedSessions); yes("history" in last()?.heardText.orEmpty()) { "${last()?.heardText}" }; go("10:00"); asked(); say("polity")
        same(listOf("Maths"), db.sessions.values.map { it.subjectTag }.distinct()); same("Maths", state().getJSONObject("result").getString("n"))
    }
    case("C-07", "Something that is no subject at all ('I cooked dinner'): the answer is kept as said, the block goes on") { block(); say("I cooked dinner"); same(1, running?.completedSessions); yes("dinner" in last()?.heardText.orEmpty()) { "${last()?.heardText}" } }
    case("C-08", "Nobody answers: only this block ends, what was answered before is kept, and the next block of the session begins at its own time") {
        phone("08:58"); plan(study("Maths", "09:00", "10:30"), study("Polity", "10:30", "11:00")); putDown(); wait(31); asked(); say("maths"); go("10:12"); val b = runOf("Maths")!!; same("NO_VOICE_REPLY 1 30", "${b.endReason} ${b.completedSessions} ${com.riziuzi.bamboo.core.Worked.keptMinutes(b)}"); go("10:31"); same("Polity", running?.subject)
    }
    case("C-09", "Nobody answers: the page and its note give at least a minute and a half before the block stops") { block(); val t = fake.Clock.ms; while (running != null) seconds(5); yes(fake.Clock.ms - t in 80_000..500_000) { "it stopped after ${(fake.Clock.ms - t) / 1000} seconds" } }
    case("C-10", "The answer comes a minute late, but before the block stopped: it counts") { block(); seconds(60); say("maths"); same(1, running?.completedSessions) }
    case("C-11", "An answer after the block has already stopped changes nothing") { block(); val a = db.act!!; wait(12); yes(running == null); run { com.riziuzi.bamboo.focus.FocusEngine.onCheckIn(app, a.blockId, a.sessionIndex, Heard.Words("maths", 1)) }; same(0, runOf("Maths")?.completedSessions) }
    case("C-12", "'Stop the block' ends the block and its session, and one notification without a sound asks whether to continue") {
        phone("08:58"); plan(study("Maths", "09:00", "10:30"), study("Polity", "10:30", "11:00")); putDown(); wait(31); asked(); act("stop"); wait(1); same("STOPPED_BY_STUDENT 0", "${runOf("Maths")?.endReason} ${runOf("Maths")?.completedSessions}")
        same(1, notes().count { it.title.startsWith("Continue Maths") }, "notes: ${notes().map { it.title }}"); go("10:31"); yes(running == null) { "${running?.subject} began by itself" }
    }
    case("C-13", "Written into the notification instead of said: counts in the same way, whatever is written") {
        block(); var a = db.act!!; run { CheckIns.written(app, a.blockId, a.sessionIndex, "polity notes") }; same("Maths", last()?.subjectTag); go("10:00"); asked(); a = db.act!!; run { CheckIns.written(app, a.blockId, a.sessionIndex, "nahi") }; same(2, runOf("Maths")?.completedSessions)
    }
    case("C-14", "The phone cannot listen (no microphone): the half hour counts, it is not the person's fault") { block(); val a = db.act!!; run { com.riziuzi.bamboo.focus.FocusEngine.onCheckIn(app, a.blockId, a.sessionIndex, Heard.Failed("mic")) }; same(1, running?.completedSessions) }
    case("C-15", "The check-in opens by itself on the dark, locked phone (their wish)") { block(); yes(page("CheckInActivity").isNotEmpty()) { "no page opened" }; yes(Phone.screenOn) { "the screen stayed dark" } }
    case("C-16", "…also while another app is in the hand") { phone("08:58"); plan(study("Maths", "09:00", "10:00")); Phone.unlock(); use("com.android.chrome"); wait(33); yes(page("CheckInActivity").isNotEmpty()) }
    case("C-17", "If the page cannot open (no 'Display over other apps', phone in the hand), a note with sound asks to tap") { phone("08:58"); Phone.overlay = false; plan(study("Maths", "09:00", "10:00")); Phone.unlock(); use("com.android.launcher"); wait(33); yes(notes().any { "What did you study" in it.title && Phone.noticed(it) }) { "${notes().map { "${it.title} ${it.channel}" }}" } }
    case("C-18", "Evening questions: every unclear time is asked about once, in one notification and one place; the red mark goes when it is answered; Yes gives half the coins, Part of it half of that") {
        phone("08:58"); plan(study("Maths", "09:00", "10:00"), study("Polity", "11:00", "12:00"), study("Essay", "13:00", "14:00"), study("Art", "15:00", "15:30"), study("Chess", "16:00", "16:30"), study("Late", "18:00", "19:00"), sleep("22:00", "06:00"))
        act("skip", "id" to "Chess"); putDown(); go("09:31"); asked(); silence()                            // nobody answered
        go("11:31"); asked(); say("polity"); go("11:50"); act("stop")                                       // stopped after 20 minutes
        go("13:25"); restart(10); wait(1)                                                                   // the phone was off at the check-in
        go("14:58"); act("rest", "on" to 0); go("15:32"); act("rest", "on" to 1)                            // Off: it never began
        go("18:31"); asked(); say("late"); go("19:00"); asked(); say("late"); val since = fake.Clock.ms
        go("19:28"); same(0, notes(since).count { "about today" in it.title }, "asked too early"); go("19:33")
        val asks = notes(since).filter { "about today" in it.title }; same(listOf("4 questions about today"), asks.map { it.title })
        same(listOf("" to "Maths, 9:00 to 9:30 am. Did you study?", "stop" to "You stopped at 11:50 am. Did the last 20 minutes count?", "off" to "Bamboo was off at 1:30 pm. Did you study?", "gone" to "Art at 3:00 pm did not run. Did you study without Bamboo?"),
            Attendance.open(app).sortedBy { it.fromMs }.map { it.kind to Evening.question(it, it.name.ifBlank { "Maths" }) })
        go("21:30"); same(1, notes(since).count { "about today" in it.title }, "asked twice")
        val open = Attendance.open(app).sortedBy { it.fromMs }
        fun coins() = db.coins.values.sumOf { it.amount }
        fun red() = state().getJSONArray("gaps").length()
        same(4, red(), "red marks"); var c = coins()
        run { Attendance.answer(app, open[0].key, yes = true, part = true) }; same(3, coins() - c, "part of half an hour"); same(15, db.sessions.values.single { it.blockId == open[0].blockId }.minutes); c = coins()
        run { Attendance.answer(app, open[1].key, true) }; same(4, coins() - c, "20 minutes"); same("PARTIAL 50", db.blocks.values.single { it.clientEventId == open[1].blockId }.let { "${it.status} ${it.kept}" }); c = coins()
        run { Attendance.answer(app, open[2].key, false) }; same(0, coins() - c, "No")
        run { Attendance.answer(app, open[3].key, true); Attendance.answer(app, open[3].key, true) }; same(5, coins() - c, "without Bamboo"); same("COMPLETED 30", runOf("Art")!!.let { "${it.status} ${it.kept}" })
        same(0, Attendance.open(app).size); same(1, red(), "only the No stays, as answered"); same("1", state().getJSONArray("gaps").getJSONObject(0).get("no").toString())
        // A cancelled check-in, a stop after three minutes and a day without anything are no questions.
        phone("08:58"); plan(study("Maths", "09:00", "10:00")); go("09:31"); asked(); cancelCheckIn(); go("09:33"); act("stop"); go("22:00"); same(0, Attendance.open(app).size); same(0, notes().count { "about today" in it.title })
    }
    case("C-18a", "All five kinds of evening question on one evening, answered with Yes, with Part of it, and with No: each is asked once, and minutes, coins and the red marks are right") {
        // Kind, minutes and coins of a Yes, and of Part of it (only where a check-in was due).
        val want = listOf("late" to listOf(20, 4, 20, 4), "" to listOf(30, 5, 15, 3), "stop" to listOf(20, 4, 20, 4), "off" to listOf(30, 5, 15, 3), "gone" to listOf(30, 5, 30, 5))
        for (answer in listOf("yes", "part", "no")) for (photos in listOf(false, true)) {
            phone("06:50"); plan(study("Bio", "07:00", "08:00"), study("Maths", "09:00", "09:30"), study("Polity", "11:00", "12:00"), study("Essay", "13:00", "14:00"), study("Art", "15:00", "15:30"), sleep("22:00", "06:00"))
            if (photos) { act("set", "k" to "cam", "v" to 1); agree(com.riziuzi.bamboo.phone.What.PHOTO) }
            fun ans(w: String) { if (photos) photo(); say(w) }
            putDown(); go("06:55"); restart(25); wait(.2); if (running == null) goOn(); yes(running != null) { "the late block did not begin" }; while (running != null) { seconds(10); if (asking) ans("bio") }   // began late
            go("09:30"); asked(); if (photos) photo(); silence()                                            // nobody answered
            go("11:30"); asked(); ans("polity"); go("11:50"); act("stop")                                   // stopped after 20 minutes
            go("13:25"); restart(10); wait(1)                                                               // the phone was off at the check-in
            go("14:58"); act("rest", "on" to 0); go("15:32"); act("rest", "on" to 1); val t = fake.Clock.ms // Off: it never began
            go("21:50"); same(listOf("5 questions about today"), notes(t).map { it.title }.filter { "about today" in it }, "$answer, photos=$photos"); val red = state().getJSONArray("gaps").length(); same(5, red, "red marks")
            val open = Attendance.open(app).sortedBy { it.fromMs }; same(want.map { it.first }, open.map { it.kind })
            for ((i, m) in open.withIndex()) {
                val w = want[i].second; val part = answer == "part" && Evening.part(m.kind); val c = db.coins.values.sumOf { it.amount }; val k = db.blocks.values.sumOf { maxOf(0, it.kept) }
                repeat(2) { run { Attendance.answer(app, m.key, answer != "no", part) } }
                val (min, coin) = if (answer == "no") 0 to 0 else if (part) w[2] to w[3] else w[0] to w[1]
                same("$min $coin", "${db.blocks.values.sumOf { maxOf(0, it.kept) } - k} ${db.coins.values.sumOf { it.amount } - c}", "$answer, '${m.kind}': minutes and coins")
                same(i < 4, Phone.notes.showing.containsKey(7000), "the evening message after answer ${i + 1} of 5")
            }
            same(0, Attendance.open(app).size); same(if (answer == "no") 5 else 0, state().getJSONArray("gaps").length(), "$answer: red marks that stay, all answered"); val t2 = fake.Clock.ms; go("23:55"); yes(notes(t2).none { "about today" in it.title }) { "asked again" }
        }
    }
    case("C-25", "Nobody is asked about a skipped block, a free day, days away, a deleted or a moved block, 'Not today', a test block, or the days before the update. A last block that ends at 00:30 is asked about once, for the day before") {
        fun Day.questions(t: Long) = notes(t).count { "about today" in it.title }
        for ((how, f) in listOf<Pair<String, Day.() -> Unit>>(
            "skipped" to { act("skip", "id" to "Art"); go("16:00") },
            "a free day" to { act("freeday"); go("16:00") },
            "away" to { act("nights", "open" to 1); go("14:50"); restart(60) },
            "away, and the check-in is silent" to { act("nights", "open" to 1); putDown(); go("15:30"); asked(); silence() },
            "deleted" to { go("14:50"); restart(60); act("remove", "id" to "Art") },
            "moved" to { go("14:50"); act("time", "id" to "Art", "a" to 1080, "b" to 1110); putDown(); go("18:30"); asked(); say("art") },
            "moved after its time" to { go("14:50"); restart(60); act("time", "id" to "Art", "a" to 1080, "b" to 1110); go("18:30"); asked(); say("art") },
            "Not today" to { go("14:50"); restart(15); wait(1); com.riziuzi.bamboo.focus.GoOnTap().onReceive(app, android.content.Intent(app, com.riziuzi.bamboo.focus.GoOnTap::class.java).setAction("com.riziuzi.bamboo.NOT_TODAY")) },
            "a test block" to { act("skip", "id" to "Art"); act("test", "w" to "block"); wait(20) },
        )) { phone("13:00"); plan(study("Art", "15:00", "15:30"), sleep("22:00", "06:00")); val t = fake.Clock.ms; f(); go("21:55"); same("0 0", "${questions(t)} ${Attendance.open(app).size}", how) }
        // Three days on an older build: one block ran, one was silent and answered with No, one never began. Then the update.
        phone("10:00"); plan(study("Art", "15:00", "15:30"), sleep("22:00", "06:00")); val t = fake.Clock.ms; val d = 86_400_000L
        db.blocks["old"] = com.riziuzi.bamboo.data.BlockRow("old", "Art@2026-12-27", "FOCUS", "2026-12-27", "AFTERNOON", 30, 1, 0, "MISSED", "NO_VOICE_REPLY", at(Day.MON, "15:00") - d, at(Day.MON, "15:32") - d, "Asia/Kolkata", 1_800_000L, schemaVersion = 1, ruleVersion = 1)
        killed(); openBamboo(); putDown(); go("15:30"); asked(); say("art"); go("21:55"); same("0 0", "${questions(t)} ${Attendance.open(app).size}", "the days before the update")
        // The last block ends after midnight.
        phone("22:00"); plan(study("Art", "23:30", "00:30")); go("23:00"); restart(100); val t3 = fake.Clock.ms; go("03:00"); same(1, questions(t3), "ends at 00:30"); val m = Attendance.open(app).single(); same("gone ${Day.MON}", "${m.kind} ${java.time.Instant.ofEpochMilli(m.fromMs).atZone(java.time.ZoneId.systemDefault()).toLocalDate()}")
        run { Attendance.answer(app, m.key, true) }; same("${Day.MON} 60", db.blocks.values.single { it.planRef == "Art@${Day.MON}" && it.status == "COMPLETED" }.let { "${it.habitDay} ${it.kept}" }, "counts for the day before"); val t4 = fake.Clock.ms; go("21:00"); same(0, questions(t4), "asked again")
    }
    case("C-18b", "A block that began 20 minutes late asks about the time before; one that began 4 minutes late does not") {
        for ((off, want) in listOf(20 to 1, 4 to 0)) {
            phone("16:58"); plan(study("Maths", "17:00", "18:00"), sleep("23:00", "06:00")); putDown(); restart(off + 2); wait(1); if (running == null) goOn(); yes(running != null) { "it did not begin" }; while (running != null) { seconds(20); if (asking) say("maths") }
            go("22:00"); val q = Attendance.open(app).map { Evening.question(it, "Maths") }; same(want, q.size, q.toString()); if (want == 1) { yes(Regex("Maths began at 5:2\\d pm. Did you study before that\\?").matches(q[0])) { q[0] }; val c = db.coins.values.sumOf { it.amount }; run { Attendance.answer(app, Attendance.open(app)[0].key, true) }; yes(db.coins.values.sumOf { it.amount } - c in 1..5) { "coins" } }
        }
    }
    case("C-19", "A cancelled check-in is not asked about in the evening") { block("09:00", "09:30"); cancelCheckIn(); go("22:00"); same(0, com.riziuzi.bamboo.focus.Attendance.open(app).size) }
    case("C-20", "No words are a command: 'cancel', 'stop', 'start over', 'done' and 'stop for today' count like all others, and the block goes on") {
        for (w in listOf("cancel", "stop", "start over", "solved maths done", "stop for today", "aaj ke liye bas")) { block(); say(w); same("1 IN_PROGRESS", "${running?.completedSessions} ${running?.status}", "'$w'") }
    }
    case("C-24", "A cancelled check-in never makes a block 'stopped': first, middle or last one cancelled, no message, widget, story or statistic says so, nobody offers ten minutes, and the button goes to the next block") {
        for (widget in listOf(false, true)) for (n in 0..3) {
            val how = "check-in ${n + 1}, widget=$widget"; phone("08:58"); Phone.widget = widget
            // Four weeks of study before it, so that the numbers of the friends are shown.
            for (d in 1L..12L) { val t = at(Day.MON, "09:00") - d * 86_400_000L; db.blocks["old$d"] = com.riziuzi.bamboo.data.BlockRow("old$d", null, "FOCUS", java.time.LocalDate.parse(Day.MON).minusDays(d).toString(), "MORNING", 60, 2, 2, "COMPLETED", "ALL_SESSIONS_DONE", t, t + 3_600_000L, "Asia/Kolkata", 1_800_000L, schemaVersion = 1, ruleVersion = 1); for (i in 0..1) db.sessions["old$d" to i] = com.riziuzi.bamboo.data.SessionRow("old$d", i, "Maths", "maths", false, null, coinsAwarded = 10, completedAtUtc = t + (i + 1) * 1_800_000L, schemaVersion = 1, ruleVersion = 1, minutes = 30) }
            plan(study("Maths", "09:00", "11:00"), study("Polity", "15:00", "16:00")); putDown()
            for (i in 0..3) { asked(32); if (i == n) cancelCheckIn() else say("maths") }
            same("ALL_SESSIONS_DONE 3 90", runOf("Maths")!!.let { "${it.endReason} ${it.completedSessions} ${it.kept}" }, how); yes(Math.abs(runOf("Maths")!!.endedAtUtc!! - at(Day.MON, "11:00")) < 30_000L) { "$how: it did not run to its end" }
            fun said(s: String) = Regex("stopped|Stopped|10 minutes|Just 10|Continue Maths|Start Maths").find(s)?.value
            while (clock < "14:45") {
                wait(5); said(button2())?.let { throw Wrong("$clock $how: the button says $it") }
                notes().firstNotNullOfOrNull { said(it.title + " " + it.text) }?.let { w -> throw Wrong("$clock $how: a message says '$w': ${notes().map { it.title + " / " + it.text }}") }
                val s = state(); val st = s.getJSONObject("story").getJSONObject("last"); yes(st.get("broke").toString() in setOf("0", "false")) { "$how: the story says it was stopped" }; yes(s.isNull("help") || said(s.get("help").toString()) == null) { "$how: ${s.get("help")}" }
                val rows = s.getJSONObject("coach").getJSONObject("kon").toString(); yes("[\"Stopped early\",0]" in rows) { "$how: ${Regex(".{40}Stopped early.{6}").find(rows)?.value ?: rows.take(300)}" }
            }
            same("3 pm", button2(), how); val r = com.riziuzi.bamboo.focus.Notifications.resultText(runOf("Maths")!!); yes(said(r.first + r.second) == null) { "$how: $r" }
        }
    }
    case("C-22", "A tap on the middle of the circle counts at once, with words and without any") {
        block(); tapCircle(); same("1 30 null", "${running?.completedSessions} ${last()?.minutes} ${last()?.heardText}"); go("10:00"); asked(); say("polity notes"); same("Maths", last()?.subjectTag); same("COMPLETED 2", "${runOf("Maths")?.status} ${runOf("Maths")?.completedSessions}")
    }
    case("C-23", "'Cancel the check-in': only this one is not counted, the block goes on to the next one, and the widget says 'Answer' only while a check-in waits") {
        val w = com.riziuzi.bamboo.rest.NextWidget
        block("09:00", "10:30"); same(true, w.answer, "the widget while it asks"); cancelCheckIn(); same(false, w.answer, "after Cancel"); same(0, running?.completedSessions); yes(running != null && !asking)
        go("10:00"); asked(); same(true, w.answer); say("maths"); same(false, w.answer, "after an answer"); go("10:30"); asked(); same(true, w.answer); say("maths"); same(false, w.answer, "after the last answer"); val b = runOf("Maths")!!
        same("PARTIAL 2 60", "${b.status} ${b.completedSessions} ${com.riziuzi.bamboo.core.Worked.keptMinutes(b)}"); same(20, db.coins.values.sumOf { it.amount }, "coins")
    }
}

private class Ex(val id: String, val what: String, val from: String, val to: String, val every: Int, val events: String, val confirmed: String, val minutes: Int, val coins: Int, val next: String = "")

/** 28 examples of a block and what happens in it: which check-ins count, for how many minutes, for how many coins. */
fun exampleCases() = area("Examples of blocks") {
    val l = listOf(
        Ex("N-01", "Everything is answered", "05:00", "07:00", 30, "", "05:30/30 06:00/30 06:30/30 07:00/30", 120, 40, "begins"),
        Ex("N-02", "The third one is cancelled, and the block goes on", "05:00", "07:00", 30, "06:30=cancel", "05:30/30 06:00/30 07:00/30", 90, 30),
        Ex("N-03", "The owner's example: two done, the third cancelled, then stopped, and continued at 6:45", "05:00", "07:00", 30, "06:30=cancel 06:32=stop 06:45=continue", "05:30/30 06:00/30 07:00/15", 75, 25),
        Ex("N-04", "Stopped at 6:20, and not continued", "05:00", "07:00", 30, "06:20=stop", "05:30/30 06:00/30", 60, 20, "waits"),
        Ex("N-05", "Stopped at 6:20, continued at 6:30", "05:00", "07:00", 30, "06:20=stop 06:30=continue", "05:30/30 06:00/30 07:00/30", 90, 30),
        Ex("N-06", "Begun only at 6:30, in the last quarter", "05:00", "07:00", 30, "06:30=begin", "07:00/30", 30, 10),
        Ex("N-07", "No answer at 5:30, continued at 6:10", "05:00", "07:00", 30, "05:30=no 06:10=continue", "06:40/30 07:00/20", 50, 17),
        Ex("N-08", "Begun only at 6:20, with 40 minutes left", "05:00", "07:00", 30, "06:20=begin", "07:00/40", 40, 13),
        Ex("N-09", "The last one is cancelled", "05:00", "07:00", 30, "07:00=cancel", "05:30/30 06:00/30 06:30/30", 90, 30),
        Ex("N-10", "All four are cancelled", "05:00", "07:00", 30, "05:30=cancel 06:00=cancel 06:30=cancel 07:00=cancel", "", 0, 0),
        Ex("N-11", "Stopped at 6:20, and the notification is tapped at 7:05, in the time of the next block", "05:00", "07:00", 30, "06:20=stop", "05:30/30 06:00/30", 60, 20, "tapped"),
        Ex("N-12", "The first one is cancelled, the rest is answered", "05:00", "07:00", 30, "05:30=cancel", "06:00/30 06:30/30 07:00/30", 90, 30),
        Ex("N-13", "Two in a row are cancelled", "05:00", "07:00", 30, "06:00=cancel 06:30=cancel", "05:30/30 07:00/30", 60, 20),
        Ex("N-14", "Nobody answers the third one: only this block ends", "05:00", "07:00", 30, "06:30=no", "05:30/30 06:00/30", 60, 20, "begins"),
        Ex("N-15", "Nobody answers the last one", "05:00", "07:00", 30, "07:00=no", "05:30/30 06:00/30 06:30/30", 90, 30, "begins"),
        Ex("N-16", "Nobody answers at 5:30, and nothing is continued", "05:00", "07:00", 30, "05:30=no", "", 0, 0, "begins"),
        Ex("N-17", "Cancelled at 5:30, nobody answers at 6:00, continued at 6:15", "05:00", "07:00", 30, "05:30=cancel 06:00=no 06:15=continue", "06:45/30 07:00/15", 45, 15),
        Ex("N-18", "Stopped and continued twice", "05:00", "07:00", 30, "05:40=stop 05:45=continue 06:20=stop 06:30=continue", "05:30/30 06:15/30 07:00/30", 90, 30),
        Ex("N-19", "Continued in the last minute: one minute is one minute, and not half an hour", "05:00", "07:00", 30, "06:10=stop 06:59=continue", "05:30/30 06:00/30 07:00/1", 61, 20),
        Ex("N-20", "Stopped in the minute after an answer", "05:00", "07:00", 30, "06:01=stop", "05:30/30 06:00/30", 60, 20),
        Ex("N-21", "Words are said, and nothing is tapped or cancelled", "05:00", "07:00", 30, "", "05:30/30 06:00/30 06:30/30 07:00/30", 120, 40),
        Ex("N-22", "The circle is tapped, and nothing is said", "05:00", "07:00", 30, "", "05:30/30 06:00/30 06:30/30 07:00/30", 120, 40),
        Ex("N-23", "A block over midnight, the check-in at midnight is cancelled", "23:00", "01:00", 30, "00:00=cancel", "23:30/30 00:30/30 01:00/30", 90, 30),
        Ex("N-24", "A block over midnight, nobody answers at 11:30 pm", "23:00", "01:00", 30, "23:30=no", "", 0, 0, "begins"),
        Ex("N-25", "Every 15 minutes: one of four is cancelled", "05:00", "06:00", 15, "05:30=cancel", "05:15/15 05:45/15 06:00/15", 45, 15),
        Ex("N-26", "Stopped by hand in the first block of a session", "05:00", "07:00", 30, "05:45=stop", "05:30/30", 30, 10, "waits"),
        Ex("N-27", "A block of 35 minutes", "05:00", "05:35", 30, "", "05:35/35", 35, 12),
        Ex("N-28", "A block of 35 minutes, and its only check-in is cancelled", "05:00", "05:35", 30, "05:35=cancel", "", 0, 0),
    )
    for (x in l) case(x.id, x.what) {
        val day = if (x.from == "23:00") Day.MON to Day.TUE else Day.MON to Day.MON
        val events = x.events.split(" ").filter { it.isNotEmpty() }.associate { it.substringBefore("=") to it.substringAfter("=") }.toMutableMap()
        val late = events.entries.firstOrNull { it.value == "begin" }?.key
        val h = java.time.LocalTime.parse(x.to)
        phone(late?.let { java.time.LocalTime.parse(it).minusMinutes(1).toString() } ?: java.time.LocalTime.parse(x.from).minusMinutes(2).toString())
        act("set", "k" to "gap", "v" to x.every); plan(study("Maths", x.from, x.to), study("History", x.to, h.plusHours(1).toString())); putDown()
        val end = at(day.second, x.to)
        while (fake.Clock.ms < end || (running?.planRef?.startsWith("Maths@") == true)) {
            seconds(1); val e = events[clock]
            if (e == "stop") { events.remove(clock); act("stop"); seconds(2) }
            if (e == "continue" || e == "begin") { events.remove(clock); if (end - fake.Clock.ms >= 10 * 60_000) goOn() ?: throw Wrong("$clock: nothing to continue") else act("start", "id" to "Maths", "min" to ((end - fake.Clock.ms + 59_000) / 60_000).toInt()) }
            if (asking && db.blocks[db.act!!.blockId]?.planRef?.startsWith("Maths@") == true) when (e) { "cancel" -> cancelCheckIn(); "no" -> silence(); else -> if (x.id == "N-22") tapCircle() else say(if (x.id == "N-21") "I did not study" else "algebra") }
        }
        val runs = db.blocks.values.filter { it.planRef?.startsWith("Maths@") == true }.map { it.clientEventId }
        val zone = java.time.ZoneId.systemDefault()
        same(x.confirmed, db.sessions.values.filter { it.blockId in runs }.sortedBy { it.completedAtUtc }.joinToString(" ") { "${java.time.Instant.ofEpochMilli(it.completedAtUtc).atZone(zone).toLocalTime().toString().take(5)}/${it.minutes}" }, "check-ins that count")
        same(x.minutes, db.blocks.values.filter { it.clientEventId in runs }.sumOf { com.riziuzi.bamboo.core.Worked.keptMinutes(it) }, "minutes"); same(x.coins, db.coins.values.sumOf { it.amount }, "coins")
        when (x.next) {
            "begins" -> { wait(1); same("History", running?.subject, "the next block") }
            "waits" -> { wait(5); yes(running == null) { "the next block began by itself" }; same("Start History now?", notes(end - 6 * 60_000).joinToString { it.title }, "the notifications after the stop") }
            "tapped" -> { go("07:05"); yes(goOn() != null) { "nothing to continue" }; same(55, running?.plannedMinutes); go("07:35"); asked(); say("history"); go("08:00"); asked(); say("history"); val b = runOf("History")!!; same("55 18", "${com.riziuzi.bamboo.core.Worked.keptMinutes(b)} ${db.coins.values.sumOf { it.amount } - x.coins}") }
        }
    }
}
