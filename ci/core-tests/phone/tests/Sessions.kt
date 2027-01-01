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
    case("S-33", "A block waits for a silent check-in, a pause or the push-ups: up to 90 seconds it has its full length, later it ends at its planned end, after an hour it does not begin by itself, and the block after it is on time") {
        // How long the 60 minutes from 10 to 11 wait, and what is left of them: minutes, and the minutes of its check-ins.
        val table = listOf(89 to Pair(60, listOf(30, 60)), 91 to Pair(58, listOf(30, 58)), 8 * 60 to Pair(52, listOf(30, 52)), 25 * 60 to Pair(35, listOf(35)), 59 * 60 to Pair(1, listOf(1)), 61 * 60 to null)
        for (why in listOf("pause", "push-ups", "silence")) for ((late, want) in table) {
            val how = "$why, $late seconds"; val ten = at(if (why == "push-ups") Day.TUE else Day.MON, "10:00")
            val next = study("Polity", "11:00", "11:30")
            when (why) {
                "pause" -> {
                    phone("09:20"); plan(study("History", "09:30", "10:00"), study("Maths", "10:00", "11:00"), next); openBamboo(); go("09:40")
                    var left = late; while (left > 0) { val n = minOf(left, 500); act("pause"); seconds(n); act("resume"); seconds(1); left -= n }
                    leaveBamboo(); while (!asking) seconds(.5); say("history")
                }
                "push-ups" -> {
                    phone("20:00"); plan(sleep("23:00", "10:00"), study("Maths", "10:00", "11:00"), next); go("23:06"); putDown(); go("10:00"); seconds(2)
                    // The alarm rings 20 minutes, and longer only by its pauses: nobody can come from the push-ups an hour later.
                    if (late > 30 * 60) continue
                    if (late > 15 * 60) repeat(3) { com.riziuzi.bamboo.sleep.SleepService.notYet(app, com.riziuzi.bamboo.sleep.SleepEngine.notYet(app)); seconds(2); while (com.riziuzi.bamboo.sleep.SleepEngine.state(app)?.quiet(fake.Clock.ms) == true) seconds(1) }
                    com.riziuzi.bamboo.sleep.SleepService.firstRep(app)
                    while (fake.Clock.ms < ten + late * 1000L - 700) seconds(.5); com.riziuzi.bamboo.sleep.SleepService.done(app); seconds(3)
                }
                // Nobody answers: the block before it ends by itself, and the one that waits begins. It cannot last longer than the silence.
                else -> { if (late != 89) continue; phone("09:20"); plan(study("History", "09:30", "10:00"), study("Maths", "10:00", "11:00"), next); putDown(); go("10:00"); asked(); silence(); seconds(3) }
            }
            val b = running
            if (want == null) { yes(b?.planRef?.startsWith("Maths@") != true) { "$how: it began by itself" } }
            else {
                yes(b?.planRef?.startsWith("Maths@") == true) { "$how: ${b?.planRef} runs" }
                val begun = ((b!!.startedAtUtc - ten) / 1000).toInt(); if (why != "silence") yes(begun in late - 2..late + 12) { "$how: it began after $begun seconds" }
                val (minutes, asks) = if (why != "silence") want else ((3600 - begun + 30) / 60).let { m -> if (begun <= 90) Pair(60, listOf(30, 60)) else Pair(m, listOf(30, m)) }
                same(minutes, b.plannedMinutes, "$how:"); val at = ArrayList<Int>()
                while (running?.clientEventId == b.clientEventId) { if (asking) { at += ((fake.Clock.ms - b.startedAtUtc) / 60_000.0).toInt(); seconds(5); say("maths") } else seconds(1) }
                same(asks, at, "$how: the check-ins"); val done = db.blocks[b.clientEventId]!!; same("COMPLETED", done.status, how)
                if (minutes == 1) same(0, db.sessions.values.filter { it.blockId == b.clientEventId }.sumOf { it.coinsAwarded }, "$how: coins")
            }
            go("11:02"); same("Polity", running?.planRef?.substringBefore("@"), "$how: the next block"); yes(running!!.startedAtUtc - ten in 3_600_000L..3_600_000L + 105_000L) { "$how: the next block began at ${java.util.Date(running!!.startedAtUtc)}" }
        }
    }
    case("S-34", "The first of three blocks is stopped by hand: until a tap nothing says that the next two begin by themselves; after Continue everything says it again, and both begin") {
        fun Day.holds() = state().getJSONArray("plan").let { l -> (0 until l.length()).map { l.getJSONObject(it) } }.filter { it.optInt("hold") == 1 }.joinToString(" ") { it.getString("id") }
        fun Day.button() = run { com.riziuzi.bamboo.rest.NextRule.of(com.riziuzi.bamboo.rest.NextRule.facts(app)) }
        for (widget in listOf(false, true)) {
            phone("08:50"); Phone.widget = widget; plan(study("Maths", "09:00", "10:00"), study("Polity", "10:00", "11:00"), study("History", "11:00", "12:00")); openBamboo(); go("09:05"); same("", holds()); yes("Polity" in state().getJSONObject("panel").getString("next"))
            go("09:20"); act("stop"); val t = fake.Clock.ms; seconds(3); same("Polity History", holds(), "widget=$widget:"); leaveBamboo()
            while (clock < "09:54") { val next = state().getJSONObject("panel").getString("next"); yes("Polity" !in next && "History" !in next) { "the menu says '$next'" }; same("Continue", button().word.takeIf { clock < "09:49" } ?: "Continue", "the button"); wait(5) }
            go("09:58"); yes(button().word != "Start") { "the button says Start" }; yes(notes(t).none { it.title.startsWith("Polity") }) { "a reminder: ${notes(t).map { it.title }}" }
            go("10:02"); yes(running == null) { "it began by itself" }; go("10:58"); yes(notes(t).none { it.title.startsWith("History") || it.title.startsWith("Polity") }) { "a reminder: ${notes(t).map { it.title }}" }
            // The same morning, and Continue at 9:40.
            phone("08:50"); Phone.widget = widget; plan(study("Maths", "09:00", "10:00"), study("Polity", "10:00", "11:00"), study("History", "11:00", "12:00")); openBamboo(); go("09:20"); act("stop"); go("09:40"); goOn(); seconds(2); same("", holds(), "after Continue:"); yes("Polity" in state().getJSONObject("panel").getString("next"))
            leaveBamboo(); for (n in listOf("Maths", "Polity", "History")) { same(n, running?.subject, "after Continue at $clock:"); val id = running!!.clientEventId; while (running?.clientEventId == id) { seconds(5); if (asking) say(n.lowercase()) } }
            same("COMPLETED COMPLETED", listOf("Polity", "History").joinToString(" ") { "${runOf(it)?.status}" })
        }
    }
    case("S-35", "A block that waits after a stop: moved or taken out of its session it begins by itself, started by hand it takes the rest along, and Off and On ask once") {
        fun Day.stopped() { phone("08:50"); plan(study("Maths", "09:00", "10:00"), study("Polity", "10:00", "11:00"), study("History", "11:00", "12:00")); openBamboo(); go("09:20"); act("stop"); wait(2); leaveBamboo() }
        fun Day.runs() = running?.planRef?.substringBefore("@")
        fun Day.questions(since: Long, name: String) = notes(since).count { it.title == "Start $name now?" || it.title == "Continue $name?" }
        for (only in listOf("today", "every")) {
            stopped(); act("edit", "on" to 1); act("time", "id" to "Polity", "a" to m("18:00"), "b" to m("19:00")); act("edit", "on" to 0, "only" to only); go("10:03"); yes(running == null) { "moved: ${runs()} at $clock" }; go("11:02"); yes(running == null) { "moved: the block that still waits began" }
            val t = fake.Clock.ms; go("17:56"); yes(notes(t).any { it.title.startsWith("Polity") }) { "moved ($only): no reminder before it: ${notes(t).map { it.title }}" }; go("18:01"); same("Polity", runs(), "moved ($only):")
        }
        stopped(); act("ungroup", "id" to "Polity"); go("10:01"); same("Polity", runs(), "taken out:"); go("10:30"); asked(); say("polity"); go("10:59"); asked(); say("polity"); go("11:01"); same("History", runs(), "taken out, the next one:")
        for (t in listOf("09:40", "10:05")) { stopped(); go(t); act("start", "id" to "Polity", "min" to 60); seconds(2); same("Polity", runs(), "by hand at $t:"); while (running != null) { seconds(5); if (asking) say("polity") }; go("11:01"); same("History", runs(), "the rest after a start by hand at $t:") }
        stopped(); go("09:30"); act("rest", "on" to 0); go("10:05"); var t = fake.Clock.ms; act("rest", "on" to 1); go("10:45"); yes(running == null) { "Off and On: it began by itself" }; same(1, questions(t, "Polity"), "Off before its time, On in it:")
        stopped(); go("10:03"); same(1, questions(0, "Polity"), "at its time:"); act("rest", "on" to 0); wait(5); t = fake.Clock.ms; act("rest", "on" to 1); go("10:45"); yes(running == null); same(1, questions(t, "Polity"), "Off and On in its time:"); goOn(); seconds(2); same(1, db.blocks.values.count { it.status == "IN_PROGRESS" }, "runs after one tap:"); go("11:01"); while (runs() != "History" && clock < "11:04") { if (asking) say("polity"); seconds(5) }; same("History", runs(), "after Off, On and Continue:")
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
