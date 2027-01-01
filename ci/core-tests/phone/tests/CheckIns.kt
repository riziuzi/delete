package tests

import com.riziuzi.bamboo.focus.CheckIns
import com.riziuzi.bamboo.focus.Heard
import com.riziuzi.bamboo.voice.CheckInCommands
import fake.Phone

private fun Day.block(from: String = "09:00", to: String = "10:00") { phone("08:58"); plan(study("Maths", from, to)); putDown(); wait(31); asked() }
private fun Day.last() = db.sessions.values.maxByOrNull { it.completedAtUtc }

/** What was said, and what it does to the block. */
fun checkInCases() = area("Check-in answers") {
    case("C-01", "An answer about the subject counts the half hour, and the block goes on") { block(); say("I solved ten questions of algebra"); same(1, running?.completedSessions); same("Maths", last()?.subjectTag) }
    for ((k, w) in listOf("yes", "haan", "haan ji", "ho gaya", "done", "yes I did", "kar liya").withIndex()) case("C-02${'a' + k}", "'$w' alone is a yes: it counts") { block(); say(w); same(1, running?.completedSessions, "'$w'") }
    for ((k, w) in listOf("no", "nahi", "nahin", "nahi hua", "no I did not", "nothing", "kuch nahi", "nahi padha", "maine nahi padha").withIndex()) old("C-03${'a' + k}", "'$w' is an honest no: this half hour does not count, and the block goes on.", by = "T101, no key words decide any more: spoken words alone count the check-in, and buttons cancel it or stop the block.") { block(); say(w); yes(running != null) { "the block ended" }; same(0, running?.completedSessions, "'$w'") }
    for ((k, p) in listOf("maths padha" to "Maths", "polity ke notes banaye" to "Polity", "history revise kiya" to "History", "I was reading about the constitution" to "Polity", "geometry ke sawal kiye" to "Maths", "itihas padha" to "History", "bhugol padha" to "Geography").withIndex())
        case("C-04${'a' + k}", "Hindi and English mixed: '${p.first}' is filed under ${p.second}") { block(); say(p.first); same(p.second, last()?.subjectTag) }
    case("C-05", "Words that only sound like a no are not a no: 'I know history now', 'notes of polity', 'no, I did geography instead'") { for (w in listOf("I know history now", "notes of polity", "north indian history", "no I did geography instead")) { block(); say(w); same(1, running?.completedSessions, "'$w'") } }
    for ((k, w) in listOf("no confidence motion", "nai shiksha niti", "no first use policy", "no doubts left in algebra").withIndex()) case("C-21${'a' + k}", "A topic whose name begins with 'no' or 'nai' is an answer, not a no: '$w'") { block(); say(w); same(1, running?.completedSessions, "'$w'") }
    case("C-06", "Another subject than planned was studied: it counts, and it is filed under what was said") { block(); say("I read history instead"); same("History", last()?.subjectTag); same(1, running?.completedSessions) }
    case("C-07", "Something that is no subject at all ('I cooked dinner'): the answer is kept as said, the block goes on") { block(); say("I cooked dinner"); same(1, running?.completedSessions); yes("dinner" in last()?.heardText.orEmpty()) { "${last()?.heardText}" } }
    case("C-08", "Nobody answers: the block stops, and what was answered before is kept (their rule)") { block("09:00", "10:30"); say("maths"); go("10:12"); val b = runOf("Maths")!!; same("NO_VOICE_REPLY 1", "${b.endReason} ${b.completedSessions}") }
    case("C-09", "Nobody answers: the page and its note give at least a minute and a half before the block stops") { block(); val t = fake.Clock.ms; while (running != null) seconds(5); yes(fake.Clock.ms - t in 80_000..500_000) { "it stopped after ${(fake.Clock.ms - t) / 1000} seconds" } }
    case("C-10", "The answer comes a minute late, but before the block stopped: it counts") { block(); seconds(60); say("maths"); same(1, running?.completedSessions) }
    case("C-11", "An answer after the block has already stopped changes nothing") { block(); val a = db.act!!; wait(12); yes(running == null); run { com.riziuzi.bamboo.focus.FocusEngine.onCheckIn(app, a.blockId, a.sessionIndex, Heard.Words("maths", 1)) }; same(0, runOf("Maths")?.completedSessions) }
    old("C-12", "'Stop for today': the half hour counts, and then the block ends by hand.", by = "T101, no key words decide any more: spoken words alone count the check-in, and buttons cancel it or stop the block.") { block(); say("stop for today"); wait(1); yes(running == null) { "it goes on" }; same("STOPPED_BY_STUDENT", runOf("Maths")?.endReason) }
    old("C-13", "Written into the note instead of said: counts in the same way, also a No.", by = "T101, no key words decide any more: spoken words alone count the check-in, and buttons cancel it or stop the block.") {
        block(); var a = db.act!!; run { CheckIns.written(app, a.blockId, a.sessionIndex, "polity notes") }; same("Polity", last()?.subjectTag); go("10:00"); asked(); a = db.act!!; run { CheckIns.written(app, a.blockId, a.sessionIndex, "nahi") }; same(1, runOf("Maths")?.completedSessions)
    }
    case("C-14", "The phone cannot listen (no microphone): the half hour counts, it is not the person's fault") { block(); val a = db.act!!; run { com.riziuzi.bamboo.focus.FocusEngine.onCheckIn(app, a.blockId, a.sessionIndex, Heard.Failed("mic")) }; same(1, running?.completedSessions) }
    case("C-15", "The check-in opens by itself on the dark, locked phone (their wish)") { block(); yes(page("CheckInActivity").isNotEmpty()) { "no page opened" }; yes(Phone.screenOn) { "the screen stayed dark" } }
    case("C-16", "…also while another app is in the hand") { phone("08:58"); plan(study("Maths", "09:00", "10:00")); Phone.unlock(); use("com.android.chrome"); wait(33); yes(page("CheckInActivity").isNotEmpty()) }
    case("C-17", "If the page cannot open (no 'Display over other apps', phone in the hand), a note with sound asks to tap") { phone("08:58"); Phone.overlay = false; plan(study("Maths", "09:00", "10:00")); Phone.unlock(); use("com.android.launcher"); wait(33); yes(notes().any { "What did you study" in it.title && Phone.noticed(it) }) { "${notes().map { "${it.title} ${it.channel}" }}" } }
    case("C-18", "The last block of the day had no answer: half an hour later one question asks whether it was studied; Yes gives half the coins") {
        block(); wait(12); val before = db.coins.values.sumOf { it.amount }; go("10:40"); val m = com.riziuzi.bamboo.focus.Attendance.open(app); same(1, m.size, "open questions"); act("gap", "key" to m[0].key, "ok" to 1); same(5, db.coins.values.sumOf { it.amount } - before, "coins")
    }
    old("C-19", "After an honest No nobody asks about it again in the evening.", by = "T101, no key words decide any more: spoken words alone count the check-in, and buttons cancel it or stop the block.") { block("09:00", "09:30"); say("no"); go("22:00"); same(0, com.riziuzi.bamboo.focus.Attendance.open(app).size) }
    case("C-20", "The words for the page's own buttons ('start over', 'cancel', 'done') are understood; a normal sentence is none of them") {
        same("START_OVER CANCEL DONE", listOf("start over", "cancel", "solved maths done").joinToString(" ") { "${CheckInCommands.of(listOf(it))}" })
        for (w in listOf("I solved ten questions of maths", "I am done with the polity chapter", "I cancelled my plan and read history")) yes(CheckInCommands.of(listOf(w)) == null) { "'$w' was taken for a button" }
    }
}
