package tests

import com.riziuzi.bamboo.plan.Sessions
import fake.Phone

private fun m(t: String) = java.time.LocalTime.parse(t).let { it.hour * 60 + it.minute }
private fun Day.groups() = Sessions.of(db.plan.values.toList()).joinToString(" ") { it.joinToString("+") { b -> b.id } }

/** Groups of blocks: joined, taken apart, moved together, with breaks, and what silence does to them. */
fun sessionCases() = area("Sessions") {
    case("S-01", "Blocks that touch are one session") { phone("08:00"); plan(study("a", "09:00", "10:00"), study("b", "10:00", "11:00"), study("c", "12:00", "13:00")); same("a+b", groups()) }
    case("S-02", "With a break between them they stay one session") { phone("08:00"); plan(study("a", "09:00", "10:00"), study("b", "10:10", "11:00", brk = 10)); same("a+b", groups()) }
    case("S-03", "Ungroup: the blocks stay where they are and stand alone") {
        phone("08:00"); plan(study("a", "09:00", "10:00"), study("b", "10:00", "11:00"), study("c", "11:00", "12:00")); act("ungroup", "id" to "b"); same("", groups()); same("a=09:00-10:00 b=10:00-11:00|alone c=11:00-12:00|alone", plans())
    }
    case("S-04", "After Ungroup each block can be moved alone") { phone("08:00"); plan(study("a", "09:00", "10:00"), study("b", "10:00", "11:00")); act("ungroup", "id" to "a"); act("time", "id" to "b", "a" to m("14:00"), "b" to m("15:00")); same("a=09:00-10:00 b=14:00-15:00", plans()) }
    case("S-05", "Group again joins two that touch") { phone("08:00"); plan(study("a", "09:00", "10:00"), study("b", "10:00", "11:00", brk = -1)); same("", groups()); act("join", "id" to "b"); same("a+b", groups()) }
    case("S-06", "A session is moved by its name tag: all blocks and the breaks move together") {
        phone("08:00"); plan(study("a", "09:00", "10:00"), study("b", "10:10", "11:00", brk = 10), study("x", "15:00", "16:00"))
        act("lay", "l" to listOf(mapOf("id" to "a", "a" to m("12:00"), "b" to m("13:00")), mapOf("id" to "b", "a" to m("13:10"), "b" to m("14:00"), "brk" to 10))); same("a=12:00-13:00 b=13:10-14:00|brk10 x=15:00-16:00", plans()); same("a+b", groups())
    }
    case("S-07", "A session moved onto another block: all or nothing, and it says so") {
        phone("08:00"); plan(study("a", "09:00", "10:00"), study("b", "10:00", "11:00"), study("x", "15:00", "16:00")); act("lay", "l" to listOf(mapOf("id" to "a", "a" to m("14:00"), "b" to m("15:00")), mapOf("id" to "b", "a" to m("15:00"), "b" to m("16:00"))))
        same("a=09:00-10:00 b=10:00-11:00 x=15:00-16:00", plans()); yes(toasts.any { "No free time" in it })
    }
    case("S-09", "The break of a session is changed: 5, 10, 15 minutes and none") {
        phone("08:00"); plan(study("a", "09:00", "10:00"), study("b", "10:00", "11:00")); for (k in listOf(5, 10, 15, 0)) { act("lay", "l" to listOf(mapOf("id" to "a", "a" to m("09:00"), "b" to m("10:00")), mapOf("id" to "b", "a" to m("10:00") + k, "b" to m("11:00") + k, "brk" to k))); same("a+b", groups(), "break $k") }
    }
    case("S-10", "A session has a name of its own, and it stays when the session is moved") {
        phone("08:00"); plan(study("a", "09:00", "10:00"), study("b", "10:00", "11:00")); act("sname", "id" to "b", "n" to "Morning GS"); act("lay", "l" to listOf(mapOf("id" to "a", "a" to m("12:00"), "b" to m("13:00")), mapOf("id" to "b", "a" to m("13:00"), "b" to m("14:00")))); same("Morning GS", Sessions.name(Sessions.with(db.plan.values.toList(), "b")))
    }
    case("S-11", "Blocks for different days of the week are no session, also when they touch") { phone("08:00"); plan(study("a", "09:00", "10:00", days = 31), study("b", "10:00", "11:00", days = 96)); same("", groups()) }
    // ------------------------------------------------------------ running
    case("S-20", "Three blocks of a session run one after the other, each with its check-ins") {
        phone("08:50"); plan(study("Maths", "09:00", "09:30"), study("Polity", "09:30", "10:00"), study("History", "10:00", "10:30")); putDown()
        go("09:30"); asked(); say("maths done"); wait(1); same("Polity", running?.subject); go("09:59"); asked(); say("polity"); wait(1); same("History", running?.subject); go("10:29"); asked(); say("history"); wait(1); yes(running == null); same(3, db.blocks.values.count { it.status == "COMPLETED" })
    }
    old("S-21", "No answer in the first block: the block stops, and the rest of the session does not run today.", by = "decision 2 of 1 January, no answer ends only its own block, and the next one begins at its own time.") {
        phone("08:50"); plan(study("Maths", "09:00", "09:30"), study("Polity", "09:30", "10:00"), study("History", "10:00", "10:30"), study("Later", "15:00", "15:30")); putDown(); go("09:45")
        same("NO_VOICE_REPLY", runOf("Maths")?.endReason); go("10:15"); yes(runOf("Polity") == null && runOf("History") == null) { "the session went on: ${db.blocks.values.map { it.subject to it.status }}" }
    }
    case("S-22", "…a block that is not in this session runs all the same") { phone("08:50"); plan(study("Maths", "09:00", "09:30"), study("Polity", "09:30", "10:00"), study("Later", "15:00", "15:30")); putDown(); go("15:01"); same("Later", running?.subject) }
    old("S-23", "…and tomorrow the whole session runs again.", by = "decision 2 of 1 January, no answer ends only its own block, and the next one begins at its own time.") { phone("08:50"); plan(study("Maths", "09:00", "09:30"), study("Polity", "09:30", "10:00")); putDown(); go("09:45"); go("09:00"); wait(29); asked(); say("maths"); wait(1); same("Polity", running?.subject) }
    old("S-24", "What was answered before the silence stays, and the page says how much of the session it was.", by = "decision 2 of 1 January, no answer ends only its own block, and the next one begins at its own time. What was answered still stays (C-08).") {
        phone("08:50"); plan(study("Maths", "09:00", "10:00"), study("Polity", "10:00", "11:00")); putDown(); go("09:30"); asked(); say("solved questions"); go("10:15"); val b = runOf("Maths")!!; same(1, b.completedSessions); val p = Sessions.ended(app, b.clientEventId); same("1 of 4", "${p?.kept} of ${p?.all}")
    }
    old("S-25", "An honest No does not count that half hour, and the session goes on.", by = "T101, spoken words alone count the check-in, and a button takes it away.") {
        phone("08:50"); plan(study("Maths", "09:00", "09:30"), study("Polity", "09:30", "10:00")); putDown(); go("09:30"); asked(); say("no"); wait(1); same("Polity", running?.subject); same(0, runOf("Maths")?.completedSessions)
    }
    old("S-26", "A block of a session stopped by hand: the next block of the session begins at its own time.", by = "T101, stopping a block ends its session too, and a note asks whether to go on.") {
        phone("08:50"); plan(study("Maths", "09:00", "10:00"), study("Polity", "10:00", "11:00")); openBamboo(); go("09:20"); act("stop"); wait(5); yes(running == null) { "something runs" }; go("10:01"); same("Polity", running?.subject, "at its own time")
    }
    ask("S-27", "Two blocks that touch at midnight (11 pm to 12, 12 to 1 am): are they one session? Decided on 31 December: yes. Part of the new block design.") {
        phone("22:50"); plan(study("Maths", "23:00", "00:00"), study("Polity", "00:00", "01:00")); val one = groups().isNotEmpty(); putDown(); go("23:45"); go("00:10")
        if (one) "Yes." else "No, a session ends at midnight. " + if (runOf("Polity") != null) "No answer at 11:30 pm ends the first block, and the second one still begins at midnight." else ""
    }
    case("S-28", "Each block of an ungrouped pair stands for itself: silence in the first does not touch the second") {
        phone("08:50"); plan(study("Maths", "09:00", "09:30"), study("Polity", "09:30", "10:00", brk = -1)); putDown(); go("09:45"); same("Polity", (running ?: runOf("Polity"))?.subject) }
    ask("S-29", "The break between two blocks of a session: are apps blocked and is Do Not Disturb on in it? Decided on 31 December: apps are open. A warning comes later.") {
        phone("08:59"); plan(study("a", "09:00", "09:30"), study("b", "09:40", "10:10", brk = 10)); go("09:30"); asked(); say("maths"); wait(2); Phone.unlock(); use("com.instagram.android"); seconds(6)
        (if (page("HoldActivity").isEmpty()) "Apps are open" else "Apps are blocked") + (if (com.riziuzi.bamboo.phone.Quiet.on(app)) " and Do Not Disturb is on." else " and Do Not Disturb is off in the break.")
    }
    case("S-30", "The break of a session is over: the next block begins by itself and covers an app that is open") { phone("08:59"); plan(study("a", "09:00", "09:30"), study("b", "09:40", "10:10", brk = 10)); go("09:30"); asked(); say("maths"); wait(2); Phone.unlock(); use("com.instagram.android"); go("09:41"); same("b", running?.planRef?.substringBefore("@")); yes(page("HoldActivity").isNotEmpty()) { "Instagram stayed open" } }
    old("S-31", "Five blocks in a row, silence in the third: 1 and 2 stay complete, 4 and 5 do not run.", by = "decision 2 of 1 January, no answer ends only its own block, and the next one begins at its own time.") {
        phone("08:59"); plan(*(0..4).map { study("b$it", "%02d:%02d".format(9 + it / 2, it % 2 * 30), "%02d:%02d".format(9 + (it + 1) / 2, (it + 1) % 2 * 30)) }.toTypedArray()); same("b0+b1+b2+b3+b4", groups()); putDown()
        go("09:30"); asked(); say("maths"); go("09:59"); asked(); say("maths"); go("11:40"); same("COMPLETED COMPLETED MISSED null null", (0..4).joinToString(" ") { "${runOf("b$it")?.status}" })
    }
}
