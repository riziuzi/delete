package tests

import com.riziuzi.bamboo.plan.DayPlan
import com.riziuzi.bamboo.plan.OneDay
import com.riziuzi.bamboo.web.WebState
import fake.Clock
import fake.Phone

private fun m(t: String) = java.time.LocalTime.parse(t).let { it.hour * 60 + it.minute }

/** Adding, moving, pulling, removing, "Only today" and the days of the week: what the phone keeps of each action of the pages. */
fun planCases() = area("Schedule") {
    case("P-01", "A block is added at the time and length that were chosen") {
        phone("08:00"); plan(sleep("22:00", "06:00")); act("add", "a" to m("10:00"), "b" to m("10:45"), "tag" to "Maths", "kind" to "focus")
        val i = db.plan.values.first { it.blockType == "FOCUS" }; same("600 45 Maths", "${i.startMinute} ${i.minutes} ${i.subject}")
    }
    case("P-02", "A block of one minute, 0 to 10 minutes ahead, begins at its time: added as the first block of the day, added after an earlier one ran, and when a block that had its turn today is moved there") {
        val wrong = ArrayList<String>()
        for (ahead in listOf(0, 1, 2, 3, 5, 10)) for (way in listOf("first", "after one", "the same one moved", "a cancelled one moved", "a missed one moved")) {
            phone("15:00"); plan(sleep("23:00", "06:30"), study("old", "15:01", "15:02", "Polity")); openBamboo()
            if (way == "first") act("remove", "id" to "old")
            if (way == "a cancelled one moved") { go("15:01"); seconds(4); act("cancel"); seconds(2) }
            if (way == "a missed one moved") { act("start", "id" to "", "min" to 5) }
            go("15:20"); seconds(20); val t = m("15:20") + ahead; act("edit", "on" to 1)
            if (way == "first" || way == "after one") act("add", "a" to t, "b" to t + 1, "tag" to "Maths") else act("time", "id" to "old", "a" to t, "b" to t + 1)
            act("edit", "on" to 0, "only" to "every"); val had = db.blocks.size
            val p = state().getJSONArray("plan").let { l -> (0 until l.length()).map { l.getJSONObject(it) } }.let { l -> l.singleOrNull { it.getInt("a") == t } ?: throw Wrong("$ahead $way: $l $toasts") }
            if (ahead > 0 && (p.optInt("done") == 1 || p.optInt("skip") == 1)) wrong += "$ahead min ahead, $way: shown as done or left out"
            wait(ahead + .3); if (ahead == 0) continue
            if (db.blocks.size != had + 1 || running == null) wrong += "$ahead min ahead, $way: it did not begin"
        }
        yes(wrong.isEmpty()) { wrong.joinToString("; ") }
    }
    case("P-03", "Every length from 1 minute to 3 hours is kept to the minute, also 45 minutes") {
        phone("08:00"); for (n in listOf(1, 5, 7, 10, 15, 25, 30, 44, 45, 46, 50, 60, 75, 90, 119, 120, 150, 180)) { plan(study("x", "10:00", "11:00")); act("time", "id" to "x", "a" to 600, "b" to 600 + n); same(n, item("x").minutes, "minutes") }
    }
    case("P-04", "Moved by hand: the length stays, only the time changes") {
        phone("08:00"); plan(study("x", "10:00", "10:45")); act("time", "id" to "x", "a" to m("14:10"), "b" to m("14:55")); same("14:10-14:55", times("x"))
    }
    case("P-05", "One end is pulled: the other end and all other blocks stay where they are (their rule)") {
        phone("08:00"); plan(study("a", "09:00", "10:00"), study("b", "11:00", "12:00"), study("c", "13:00", "14:00")); act("time", "id" to "b", "a" to m("11:00"), "b" to m("12:30"))
        same("a=09:00-10:00 b=11:00-12:30 c=13:00-14:00", plans())
    }
    case("P-06", "Pulled into the next block: refused with a word, and nothing changes") {
        phone("08:00"); plan(study("a", "09:00", "10:00"), study("b", "10:30", "11:30")); act("time", "id" to "a", "a" to m("09:00"), "b" to m("11:00"))
        same("a=09:00-10:00 b=10:30-11:30", plans()); yes(toasts.any { "Not possible" in it }) { "nothing was said" }
    }
    case("P-07", "A block may touch the next one") { phone("08:00"); plan(study("a", "09:00", "10:00"), study("b", "10:30", "11:30")); act("time", "id" to "a", "a" to m("09:30"), "b" to m("10:30")); same("09:30-10:30", times("a")) }
    case("P-08", "A block over midnight: added at 23:30 for an hour, it ends at 00:30 and blocks both sides") {
        phone("08:00"); plan(study("early", "01:00", "02:00")); act("add", "a" to m("23:30"), "b" to m("23:30") + 60, "tag" to "Maths"); same(60, db.plan.values.first { it.subject == "Maths" }.minutes)
        act("add", "a" to 20, "b" to 50, "tag" to "Polity"); yes(db.plan.values.none { it.subject == "Polity" }) { "two blocks lie on each other at 00:20" }
    }
    case("P-09", "Removed, then Undo: the block is back as it was, with its subject, plant, days and break") {
        phone("08:00"); plan(study("a", "09:00", "10:00"), study("b", "10:10", "11:00", brk = 10, days = 31).copy(plant = 2)); val was = item("b"); act("remove", "id" to "b"); yes("b" !in db.plan); act("restore"); same(was, db.plan["b"])
    }
    case("P-11", "Only one night can be planned") { phone("08:00"); plan(sleep("22:00", "06:00")); act("add", "a" to m("23:00"), "b" to m("23:00") + 420, "kind" to "sleep"); same(1, db.plan.size); yes(toasts.any { "already" in it }) }
    case("P-12", "A nap is at most six hours, a night at least one and at most fourteen") {
        phone("08:00"); plan(); act("add", "a" to m("13:00"), "b" to m("13:00") + 500, "kind" to "nap"); same(360, db.plan.values.first().minutes); plan(sleep("22:00", "06:00")); act("time", "id" to "night", "a" to m("22:00"), "b" to m("22:30")); same(60, item("night").minutes)
    }
    // ------------------------------------------------------------ Only today / Every day
    case("P-20", "'Only today': today is different, and from 4 in the morning the usual plan is back") {
        phone("08:00"); plan(study("a", "09:00", "10:00"), sleep("22:00", "06:00")); act("edit", "on" to 1); act("time", "id" to "a", "a" to m("15:00"), "b" to m("16:00")); act("edit", "on" to 0, "only" to "today"); same("15:00-16:00", times("a"))
        go("15:01"); same("FOCUS", running?.blockType); go("16:30"); go("04:05"); same("09:00-10:00", times("a"), "the next day"); go("09:01"); yes(runOf("a")!!.habitDay == Day.TUE) { "it did not begin at 9" }
    }
    case("P-21", "'Every day': the change is there tomorrow too") {
        phone("08:00"); plan(study("a", "09:00", "10:00")); act("edit", "on" to 1); act("time", "id" to "a", "a" to m("15:00"), "b" to m("16:00")); act("edit", "on" to 0, "only" to "every"); go("04:05"); same("15:00-16:00", times("a"))
    }
    case("P-22", "'Only today' and a block added: it is gone tomorrow") {
        phone("08:00"); plan(study("a", "09:00", "10:00")); act("edit", "on" to 1); act("add", "a" to m("12:00"), "b" to m("13:00"), "tag" to "Maths"); act("edit", "on" to 0, "only" to "today"); same(2, db.plan.size); go("04:05"); same("a=09:00-10:00", plans())
    }
    case("P-23", "'Only today' and a block removed: it is back tomorrow") {
        phone("08:00"); plan(study("a", "09:00", "10:00"), study("b", "12:00", "13:00")); act("edit", "on" to 1); act("remove", "id" to "b"); act("edit", "on" to 0, "only" to "today"); go("12:05"); yes(running == null) { "b began all the same" }; go("04:05"); same("a=09:00-10:00 b=12:00-13:00", plans())
    }
    case("P-24", "'Only today' until 4 am: a night that begins at 1 am still belongs to today") {
        phone("20:00"); plan(sleep("22:00", "06:00")); act("edit", "on" to 1); act("time", "id" to "night", "a" to 60, "b" to m("09:00")); act("edit", "on" to 0, "only" to "today"); go("22:30"); yes(night == null) { "the usual night began" }
        go("01:01"); yes(night != null) { "no night at 1 am" }; go("09:01"); yes(night?.ringing == true) { "no alarm at 9; alarm: ${alarmAt()}" }
    }
    case("P-25", "'Only today' for the wake-up time: the day after, the alarm rings at the usual time") {
        phone("20:00"); plan(sleep("22:00", "06:00")); act("edit", "on" to 1); act("time", "id" to "night", "a" to m("22:00"), "b" to m("22:00") + 600); act("edit", "on" to 0, "only" to "today"); go("22:01"); same("08:00", alarmAt()); go("08:01"); yes(night?.ringing == true)
        com.riziuzi.bamboo.sleep.SleepService.firstRep(app); com.riziuzi.bamboo.sleep.SleepService.done(app); seconds(5); go("22:01"); same("06:00", alarmAt(), "the second night")
    }
    case("P-26", "The pencil was left open and the phone closed Bamboo: the change counts for every day, as if Done was pressed") {
        phone("08:00"); plan(study("a", "09:00", "10:00")); openBamboo(); act("edit", "on" to 1); act("time", "id" to "a", "a" to m("15:00"), "b" to m("16:00")); killed(); openBamboo(); same("15:00-16:00", times("a"))
        yes(!OneDay.editing(app)) { "Bamboo still believes that the pencil is in use" }
    }
    case("P-27", "A setting changed while today is different counts for every day and leaves today alone") {
        phone("08:00"); plan(study("a", "09:00", "10:00"), sleep("22:00", "06:00")); act("edit", "on" to 1); act("time", "id" to "a", "a" to m("15:00"), "b" to m("16:00")); act("edit", "on" to 0, "only" to "today"); act("set", "k" to "wake", "v" to "420")
        same("15:00-16:00", times("a")); go("04:05"); same("09:00-10:00", times("a")); same("22:00-07:00", times("night"))
    }
    // ------------------------------------------------------------ days of the week
    case("P-30", "A block for Monday to Friday does not begin on Saturday") { phone("08:00", Day.SAT); plan(study("a", "09:00", "10:00", days = 31)); go("09:30"); yes(running == null) { "it began" } }
    case("P-31", "…and it begins on Monday") { phone("08:00", Day.SUN); plan(study("a", "09:00", "10:00", days = 31)); go("08:00"); go("09:01"); yes(running != null) { "nothing runs on Monday" } }
    case("P-32", "Two blocks at the same hour on different days of the week are possible") {
        phone("08:00"); plan(study("a", "09:00", "10:00", days = 31), study("b", "12:00", "13:00", days = 96)); act("time", "id" to "b", "a" to m("09:00"), "b" to m("10:00")); same("09:00-10:00", times("b"), "Saturday's block")
    }
    case("P-33", "The days are changed: a session keeps the same days everywhere") {
        phone("08:00"); plan(study("a", "09:00", "10:00"), study("b", "10:00", "11:00")); act("days", "id" to "b", "v" to 31); same("31 31", "${item("a").days} ${item("b").days}")
    }
    // ------------------------------------------------------------ beginning by itself
    case("P-40", "A planned block begins at its time by itself, and its reminder came five minutes before. Added less than five minutes ahead there is no reminder, and it still begins") {
        phone("08:00"); plan(study("Maths", "09:00", "10:00")); go("08:56"); yes(notes().any { "Maths in 5 minutes" in it.title && Phone.noticed(it) }) { "${notes()}" }; go("09:00"); seconds(5); same("Maths", running?.subject)
        for (ahead in listOf(1, 2, 4)) { phone("15:00"); plan(sleep("23:00", "06:30")); openBamboo(); act("edit", "on" to 1); act("add", "a" to m("15:00") + ahead, "b" to m("15:30"), "tag" to "Maths"); act("edit", "on" to 0, "only" to "every"); wait(ahead - .2); yes(notes().none { "in 5 minutes" in it.title }) { "$ahead min ahead: ${notes()}" }; wait(.4); same("Maths", running?.subject, "$ahead min ahead:") }
    }
    case("P-41", "A skipped block does not begin today, and it does tomorrow") { phone("08:00"); plan(study("a", "09:00", "10:00")); act("skip", "id" to "a"); go("09:30"); yes(running == null); go("08:59"); go("09:01"); yes(running != null) { "it is gone for good" } }
    case("P-42", "Skipped, then taken back: it begins") { phone("08:00"); plan(study("a", "09:00", "10:00")); act("skip", "id" to "a"); act("unskip", "id" to "a"); go("09:01"); yes(running != null) }
    case("P-43", "'Make today free': the rest of today's study is skipped, the night stays") { phone("08:00"); plan(study("a", "09:00", "10:00"), study("b", "15:00", "16:00"), sleep("22:00", "06:00")); act("freeday"); go("15:30"); yes(running == null); go("22:01"); yes(night != null) { "the night is gone too" } }
    case("P-44", "Android rings the start a few minutes late: up to ten minutes the block still begins, later it does not") {
        for ((late, begins) in listOf(3 to true, 9 to true, 12 to false)) { phone("08:00"); plan(study("a", "09:00", "10:00")); val at = at(Day.MON, "09:00"); Clock.ms = at + late * 60_000L; run { DayPlan.onStart(app, "a", at) }; seconds(2); same(begins, running != null, "$late minutes late:") }
    }
    ask("P-48", "The phone was switched off at a block's time and is on again five minutes later. Does the block still begin? Decided on 31 December (T102): a note asks whether to begin, and only the studied minutes count.") {
        phone("08:00"); plan(study("a", "09:00", "10:00")); go("08:50"); restart(15); wait(2); if (running != null) "Yes, it begins at once." else "No. It begins only tomorrow, and no note says that it was missed."
    }
    case("P-45", "Two blocks that lie on each other never come from the pages, and an old plan with such a pair does not stop the other alarms") {
        phone("08:00"); plan(study("a", "09:00", "10:00"), study("b", "09:30", "10:30"), study("c", "12:00", "13:00")); go("12:01"); yes(runOf("c") != null) { "c did not begin" }
    }
    case("P-46", "The alarm for the next block is one that Android keeps exactly") { phone("08:00"); plan(study("a", "09:00", "10:00")); yes(Phone.alarms.set.values.any { it.clock && it.at == at(Day.MON, "09:00") }) { "${Phone.alarms.set.values.map { it.at to it.exact }}" } }
    case("P-47", "What the pages are told after each change: the same plan as in the phone") {
        phone("08:00"); plan(study("a", "09:00", "10:00"), sleep("22:00", "06:00")); act("time", "id" to "a", "a" to m("11:00"), "b" to m("11:45")); val p = state().getJSONArray("plan"); same(2, p.length()); val a = (0 until 2).map { p.getJSONObject(it) }.first { it.getString("id") == "a" }; same("660 705", "${a.getInt("a")} ${a.getInt("b")}")
    }
    ask("P-49", "It is 9:02 and a block from 9:00 to 10:00 is added. Does it begin now? Decided on 31 December (T102): a note asks whether to begin.") { phone("09:02"); plan(); act("add", "a" to m("09:00"), "b" to m("10:00"), "tag" to "Maths"); wait(5); if (running != null) "Yes." else "No, it begins tomorrow at 9:00. Today it can be started by hand." }
    ask("P-50", "The plan of a block is moved or made longer while it runs. What does the running block do? Decided on 31 December (T102): a running block must be stopped before it is changed.") {
        phone("08:59"); plan(study("a", "09:00", "10:00")); go("09:10"); act("time", "id" to "a", "a" to m("09:00"), "b" to m("10:30")); val r = running; "The running block keeps its ${r?.plannedMinutes} minutes; the new length counts from the next day on."
    }
    ask("P-51", "The plan of a block is removed while it runs. What does the running block do? Decided on 31 December (T102, T104): stop it first. A deleted block stays in the numbers, in grey.") { phone("08:59"); plan(study("a", "09:00", "10:00")); go("09:10"); act("remove", "id" to "a"); wait(2); if (running != null) "It runs on to its end." else "It ends." }
    case("P-52", "A day that is full from midnight to midnight: every block begins in its turn, and nothing more fits in") {
        phone("20:30"); plan(sleep("22:00", "06:00"), study("a", "06:00", "14:00"), study("b", "14:00", "22:00")); act("add", "a" to m("12:00"), "b" to m("12:05"), "tag" to "Polity"); same(3, db.plan.size); yes(toasts.any { "Not possible" in it })
    }
    case("P-53", "One block of 12 hours (the longest) asks 24 times, is complete, and brings the coins of 720 minutes") { phone("07:59"); plan(study("a", "08:00", "20:00")); putDown(); var n = 0; val end = at(Day.MON, "20:05"); while (fake.Clock.ms < end) { seconds(20); if (asking) { n++; say("maths") } }; same(24, n); same("COMPLETED", runOf("a")?.status); same(240, db.coins.values.sumOf { it.amount }, "coins") }
}
