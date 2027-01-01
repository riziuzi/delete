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
    case("S-20", "Three blocks of a session, silence in the first: it ends, the second and the third begin at their own times, a later block too, and tomorrow all run again") {
        phone("08:50"); plan(study("Maths", "09:00", "09:30"), study("Polity", "09:30", "10:00"), study("History", "10:00", "10:30"), study("Later", "15:00", "15:30")); same("Maths+Polity+History", groups()); putDown()
        go("09:30"); asked(); silence(); wait(1); same("NO_VOICE_REPLY Polity", "${runOf("Maths")?.endReason} ${running?.subject}"); go("10:00"); asked(); say("polity"); wait(1); same("History", running?.subject); go("10:29"); asked(); say("history"); wait(1)
        same("MISSED COMPLETED COMPLETED", listOf("Maths", "Polity", "History").joinToString(" ") { "${runOf(it)?.status}" }); go("15:01"); same("Later", running?.subject); go("15:30"); asked(); say("x"); go("09:01"); same("Maths", running?.subject, "tomorrow")
    }
    ask("S-26", "A block of a session is stopped by hand. Do the later blocks of the session begin by themselves at their own times? (Not decided yet.)") {
        phone("08:50"); plan(study("Maths", "09:00", "10:00"), study("Polity", "10:00", "11:00")); openBamboo(); go("09:20"); act("stop"); wait(5); yes(running == null) { "something runs" }; yes(notes().any { it.title.startsWith("Continue Maths") }) { "${notes().map { it.title }}" }; go("10:02")
        if (running != null) "Yes." else "No, a notification asks: ${notes().lastOrNull()?.title}"
    }
    case("S-32", "Two blocks that touch at midnight are one session: one name, check-ins and coins for both, and the second one begins at midnight") {
        phone("22:50"); plan(study("Maths", "23:00", "00:00"), study("Polity", "00:00", "01:00")); same("Maths+Polity", groups()); act("sname", "id" to "Polity", "n" to "Late GS"); same("Late GS", Sessions.name(Sessions.with(db.plan.values.toList(), "Maths"))); putDown()
        go("23:30"); asked(); say("maths"); go("23:59"); asked(); say("maths"); wait(1); same("Polity", running?.subject); go("00:30"); asked(); say("polity"); go("01:00"); asked(); say("polity")
        same("COMPLETED COMPLETED 40", "${runOf("Maths")?.status} ${runOf("Polity")?.status} ${db.coins.values.sumOf { it.amount }}")
    }
    ask("S-29", "The break between two blocks of a session: are apps blocked and is Do Not Disturb on in it? Decided on 31 December: apps are open. A warning comes later.") {
        phone("08:59"); plan(study("a", "09:00", "09:30"), study("b", "09:40", "10:10", brk = 10)); go("09:30"); asked(); say("maths"); wait(2); Phone.unlock(); use("com.instagram.android"); seconds(6)
        (if (page("HoldActivity").isEmpty()) "Apps are open" else "Apps are blocked") + (if (com.riziuzi.bamboo.phone.Quiet.on(app)) " and Do Not Disturb is on." else " and Do Not Disturb is off in the break.")
    }
    case("S-30", "The break of a session is over: the next block begins by itself and covers an app that is open") { phone("08:59"); plan(study("a", "09:00", "09:30"), study("b", "09:40", "10:10", brk = 10)); go("09:30"); asked(); say("maths"); wait(2); Phone.unlock(); use("com.instagram.android"); go("09:41"); same("b", running?.planRef?.substringBefore("@")); yes(page("HoldActivity").isNotEmpty()) { "Instagram stayed open" } }
}
