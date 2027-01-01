package tests

import com.riziuzi.bamboo.focus.CheckIns
import com.riziuzi.bamboo.focus.Heard
import com.riziuzi.bamboo.voice.CheckInCommands
import fake.Phone

private fun Day.block(from: String = "09:00", to: String = "10:00") { phone("08:58"); plan(study("Maths", from, to)); putDown(); wait(31); asked() }
private fun Day.last() = db.sessions.values.maxByOrNull { it.completedAtUtc }

/** What was said, and what it does to the block. */
fun checkInCases() = area("Check-in answers") {
    case("C-01", "Any spoken words count at once, whatever is said, and the block goes on") {
        for (w in listOf("I solved ten questions of algebra", "yes", "done", "haan", "ho gaya", "no", "nahi padha", "I did not study", "I know history now", "no confidence motion", "nai shiksha niti", "no doubts left in algebra")) { block(); say(w); same(1, running?.completedSessions, "'$w'"); same(30, last()?.minutes, "'$w' minutes") }
    }
    for ((k, p) in listOf("maths padha" to "Maths", "polity ke notes banaye" to "Polity", "history revise kiya" to "History", "I was reading about the constitution" to "Polity", "geometry ke sawal kiye" to "Maths", "itihas padha" to "History", "bhugol padha" to "Geography").withIndex())
        case("C-04${'a' + k}", "Hindi and English mixed: '${p.first}' is filed under ${p.second}") { block(); say(p.first); same(p.second, last()?.subjectTag) }
    case("C-06", "Another subject than planned was studied: it counts, and it is filed under what was said") { block(); say("I read history instead"); same("History", last()?.subjectTag); same(1, running?.completedSessions) }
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
        block(); var a = db.act!!; run { CheckIns.written(app, a.blockId, a.sessionIndex, "polity notes") }; same("Polity", last()?.subjectTag); go("10:00"); asked(); a = db.act!!; run { CheckIns.written(app, a.blockId, a.sessionIndex, "nahi") }; same(2, runOf("Maths")?.completedSessions)
    }
    case("C-14", "The phone cannot listen (no microphone): the half hour counts, it is not the person's fault") { block(); val a = db.act!!; run { com.riziuzi.bamboo.focus.FocusEngine.onCheckIn(app, a.blockId, a.sessionIndex, Heard.Failed("mic")) }; same(1, running?.completedSessions) }
    case("C-15", "The check-in opens by itself on the dark, locked phone (their wish)") { block(); yes(page("CheckInActivity").isNotEmpty()) { "no page opened" }; yes(Phone.screenOn) { "the screen stayed dark" } }
    case("C-16", "…also while another app is in the hand") { phone("08:58"); plan(study("Maths", "09:00", "10:00")); Phone.unlock(); use("com.android.chrome"); wait(33); yes(page("CheckInActivity").isNotEmpty()) }
    case("C-17", "If the page cannot open (no 'Display over other apps', phone in the hand), a note with sound asks to tap") { phone("08:58"); Phone.overlay = false; plan(study("Maths", "09:00", "10:00")); Phone.unlock(); use("com.android.launcher"); wait(33); yes(notes().any { "What did you study" in it.title && Phone.noticed(it) }) { "${notes().map { "${it.title} ${it.channel}" }}" } }
    case("C-18", "The last block of the day had no answer: half an hour later one question asks whether it was studied; Yes gives half the coins") {
        block(); wait(12); val before = db.coins.values.sumOf { it.amount }; go("10:40"); val m = com.riziuzi.bamboo.focus.Attendance.open(app); same(1, m.size, "open questions"); act("gap", "key" to m[0].key, "ok" to 1); same(5, db.coins.values.sumOf { it.amount } - before, "coins")
    }
    case("C-19", "A cancelled check-in is not asked about in the evening") { block("09:00", "09:30"); cancelCheckIn(); go("22:00"); same(0, com.riziuzi.bamboo.focus.Attendance.open(app).size) }
    case("C-20", "'Cancel' and 'stop' said aloud are words like all others and count. 'Start over' and a closing 'done' are still understood") {
        for (w in listOf("cancel", "stop")) { block(); say(w); same(1, running?.completedSessions, "'$w'") }
        same("START_OVER null DONE", listOf("start over", "cancel", "solved maths done").joinToString(" ") { "${CheckInCommands.of(listOf(it))}" })
        for (w in listOf("I solved ten questions of maths", "I am done with the polity chapter", "I cancelled my plan and read history")) yes(CheckInCommands.of(listOf(w)) == null) { "'$w' was taken for a button" }
    }
    case("C-22", "A tap on the middle of the circle counts at once, with words and without any") {
        block(); tapCircle(); same("1 30 null", "${running?.completedSessions} ${last()?.minutes} ${last()?.heardText}"); go("10:00"); asked(); say("polity notes"); same("Polity", last()?.subjectTag); same("COMPLETED 2", "${runOf("Maths")?.status} ${runOf("Maths")?.completedSessions}")
    }
    case("C-23", "'Cancel the check-in': only this one is not counted, and the block goes on to the next one") {
        block("09:00", "10:30"); cancelCheckIn(); same(0, running?.completedSessions); yes(running != null && !asking); go("10:00"); asked(); say("maths"); go("10:30"); asked(); say("maths"); val b = runOf("Maths")!!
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
            "waits" -> { wait(5); yes(running == null) { "the next block began by itself" }; same("Continue History?", notes(end - 6 * 60_000).joinToString { it.title }, "the notifications after the stop") }
            "tapped" -> { go("07:05"); yes(goOn() != null) { "nothing to continue" }; same(55, running?.plannedMinutes); go("07:35"); asked(); say("history"); go("08:00"); asked(); say("history"); val b = runOf("History")!!; same("55 18", "${com.riziuzi.bamboo.core.Worked.keptMinutes(b)} ${db.coins.values.sumOf { it.amount } - x.coins}") }
        }
    }
}
