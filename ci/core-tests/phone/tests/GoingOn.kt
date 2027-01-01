package tests

import com.riziuzi.bamboo.phone.AppGuard
import com.riziuzi.bamboo.plan.DayPlan
import com.riziuzi.bamboo.rest.NextRule
import com.riziuzi.bamboo.rest.Rest
import com.riziuzi.bamboo.sleep.SleepService
import fake.Clock
import fake.Phone
import org.json.JSONObject

private fun m(t: String) = t.split(":").let { it[0].toInt() * 60 + it[1].toInt() }
private fun Day.button() = run { NextRule.of(NextRule.facts(app)) }
private fun Day.offered(): String = state().let { if (it.has("goon") && !it.isNull("goon")) it.getJSONObject("goon").let { g -> "${g.getString("n")} ${g.getInt("m")}" } else "nothing" }
private fun Day.asks(since: Long = 0L) = notes(since).filter { it.title.startsWith("Continue ") || it.title.startsWith("Start ") }.map { it.title }

/** Study time that runs without the student: Continue, the smart button, Off and On, the sound of the beginning, and what cannot be changed. */
fun goingOnCases() = area("Continue, smart button, Off") {
    case("F-40", "A planned block that was missed, stopped or cut off can be continued until its planned end, from 10 minutes before it not any more") {
        for ((how, f) in listOf<Pair<String, Day.() -> Unit>>(
            "no answer" to { go("09:31"); asked(); silence() }, "stopped before the first check-in" to { go("09:20"); act("stop") }, "stopped after one" to { go("09:31"); asked(); say("maths"); go("09:40"); act("stop") },
            "the phone was off" to { go("09:20"); restart(25); wait(1) },
        )) {
            phone("08:59"); plan(study("Maths", "09:01", "10:31")); f(); yes(running == null) { "$how: still runs" }
            yes(asks().any { it == "Continue Maths?" }) { "$how: ${asks()}" }; yes(offered().startsWith("Maths ")) { "$how: ${offered()}" }; same("Continue", button().word, how)
            go("10:10"); same("Maths 21", offered(), how); goOn(); seconds(1); same(21, running?.plannedMinutes, how); go("10:31"); asked(); say("maths"); seconds(5); yes(running == null) { "$how: longer than planned" }; same("Just 10", button().word, "$how: the button after the continued block")
        }
        for ((t, yes) in listOf("10:21" to true, "10:22" to false)) { phone("08:59"); plan(study("Maths", "09:01", "10:31")); go("09:20"); act("stop"); go(t); same(yes, offered() != "nothing", t); same(yes, goOn() != null, "$t, the tap itself:") }
    }
    case("P-44", "A block whose time already runs is offered by a notification, whatever the reason: late alarm, phone off at the start, added after it, moved into the present, a late morning") {
        for ((late, begins) in listOf(3 to true, 9 to true, 12 to false)) { phone("08:00"); plan(study("a", "09:00", "10:00")); val at = at(Day.MON, "09:00"); Clock.ms = at + late * 60_000L; run { DayPlan.onStart(app, "a", at) }; seconds(2); same(begins, running != null, "$late minutes late:"); if (!begins) yes(offered() == "a 48") { "12 minutes late: ${offered()}" } }
        for ((how, f) in listOf<Pair<String, Day.() -> Unit>>(
            "phone off" to { phone("08:00"); plan(study("Maths", "09:00", "10:00")); go("08:50"); restart(25); wait(1) },
            "added" to { phone("09:15"); plan(); act("add", "a" to m("09:00"), "b" to m("10:00"), "tag" to "Maths"); seconds(3) },
            "moved" to { phone("09:15"); plan(study("Maths", "15:00", "16:00")); act("time", "id" to "Maths", "a" to m("09:00"), "b" to m("10:00")); seconds(3) },
            "moved with the pencil" to { phone("09:15"); plan(study("Maths", "15:00", "16:00")); act("edit", "on" to 1); act("time", "id" to "Maths", "a" to m("09:00"), "b" to m("10:00")); seconds(3); same(0, asks().size, "asked before the change was finished"); act("edit", "on" to 0, "only" to "today"); seconds(3) },
            "late morning" to { phone("20:00"); plan(sleep("22:00", "06:00"), study("Maths", "06:00", "08:00")); go("22:06"); putDown(); go("07:25"); yes(night == null) { "the alarm still rings" } },
        )) {
            f(); yes(running == null) { "$how: it began in the middle" }; same(listOf("Start Maths now?"), asks(), how)
            goOn(); seconds(1); same("FOCUS", running?.blockType, how); val end = running!!.let { it.startedAtUtc + it.plannedMinutes * 60_000L }; yes(Math.abs(end - (if (how == "late morning") at(Day.TUE, "08:00") else at(Day.MON, "10:00"))) < 90_000L) { "$how: ends at ${java.util.Date(end)}" }
            yes(db.blocks.values.count { it.status == "IN_PROGRESS" } == 1) { "$how: two run" }
        }
        // Up to one hour after its time it begins by itself after the push-ups, and still ends at its planned end.
        phone("20:00"); plan(sleep("22:00", "06:00"), study("Maths", "06:00", "07:00")); go("22:06"); putDown(); go("06:16"); SleepService.firstRep(app); seconds(20); SleepService.done(app); seconds(20); same("FOCUS", running?.blockType); yes(running!!.plannedMinutes in 43..44) { "${running!!.plannedMinutes} minutes" }
        // "Not today" is an answer: nobody is asked twice.
        phone("09:15"); plan(); act("add", "a" to m("09:00"), "b" to m("10:00"), "tag" to "Maths"); seconds(3); com.riziuzi.bamboo.focus.GoOnTap().onReceive(app, android.content.Intent(app, com.riziuzi.bamboo.focus.GoOnTap::class.java).setAction("com.riziuzi.bamboo.NOT_TODAY")); val t = Clock.ms + 1; go("09:40"); same(0, asks(t).size); same("nothing", offered())
    }
    case("P-48", "With the widget the button asks first: the notification comes only when nobody has tapped it for ten minutes, and only once") {
        phone("08:59"); Phone.widget = true; plan(study("Maths", "09:01", "10:31")); go("09:31"); asked(); silence(); val t = Clock.ms; same("Continue", button().word); wait(8); same(0, asks().size); wait(3); same(listOf("Continue Maths?"), asks()); wait(20); same(1, asks(t).size)
    }
    case("B-30", "The smart button says the one right word in every situation") {
        fun Day.says(w: String, route: String? = null) { val b = button(); same(w, b.word); if (route != null) same(route, b.route, w) }
        phone("08:50"); plan(study("Maths", "09:00", "10:00"), study("Polity", "10:10", "11:00", brk = 10), study("Essay", "16:00", "17:00"), sleep("22:00", "06:00"))
        says("Start"); go("09:10"); says("50 min", "home"); act("pause"); says("Resume", "do:resume"); act("resume"); go("09:31"); asked(); says("Answer"); say("maths"); while (running != null) { seconds(5); if (asking) say("maths") }
        // The break of the session.
        says("Start"); go("10:12"); says("48 min"); act("stop"); seconds(2); says("Continue", "do:go")
        go("11:02"); says("Just 10"); go("14:00"); says("Just 10")
        act("skip", "id" to "Essay"); go("21:40"); says("Sleep", "home/evening"); go("22:05"); says("6 am"); putDown(); go("06:00"); seconds(3); says("Get up", "wake")
        // A time that comes later stands ready on Home; a full day is done.
        phone("08:00"); plan(study("Maths", "10:00", "10:30")); says("10 am", "home/next"); go("10:30"); asked(); say("maths"); seconds(3); says("Story", "stories"); act("note", "k" to "storyseenat", "v" to "{\"evening\":\"${Day.MON}\"}"); says("Done", "today")
        // Only somebody who has never planned anything is led to the plan.
        phone("08:00"); plan(); says("Plan", "schedule")
        phone("08:00"); plan(study("Maths", "08:01", "08:31")); go("08:31"); asked(); say("maths"); seconds(2); act("remove", "id" to "Maths"); wait(61); says("Story", "stories"); act("note", "k" to "storyseenat", "v" to "{\"evening\":\"${Day.MON}\"}"); says("Focus", "home")
    }
    case("X-30", "Off during a block ends it at once and keeps what was answered; On in its time offers to continue. Off before a block: nothing begins that day, and the next day everything does") {
        phone("08:59"); plan(study("Maths", "09:00", "11:00")); go("09:30"); asked(); say("maths"); go("09:40"); act("rest", "on" to 0); seconds(3); yes(running == null) { "it runs on" }; same(1, runOf("Maths")!!.completedSessions)
        same("nothing", offered(), "while off"); go("09:50"); act("rest", "on" to 1); seconds(3); yes(running == null) { "On began a block by itself" }; same("Maths 70", offered()); same("Continue", button().word); wait(11); same(listOf("Continue Maths?"), asks())
        // A check-in waits: Off is no way around it.
        phone("08:59"); plan(study("Maths", "09:00", "11:00")); go("09:30"); asked(); act("rest", "on" to 0); seconds(3); same("NO_VOICE_REPLY", runOf("Maths")!!.endReason)
        phone("08:00"); plan(study("a", "09:00", "09:30")); act("rest", "on" to 0); go("09:05"); yes(running == null); go("08:59"); go("09:02"); yes(running != null) { "nothing on the next day" }
        // Until the morning alarm, not until 6 am: the block right after an early alarm begins.
        phone("20:00"); plan(sleep("21:00", "04:05"), study("early", "04:15", "05:00")); act("rest", "on" to 0); go("21:05"); putDown(); go("04:05"); seconds(3); yes(!Rest.resting(app)) { "still off after the alarm" }; SleepService.firstRep(app); seconds(20); SleepService.done(app); go("04:16"); same("early", running?.planRef?.substringBefore("@"))
    }
    case("X-31", "Off and On do the same with the widget and without it") {
        val ends = listOf(true, false).map { w ->
            val l = ArrayList<Any?>(); phone("08:00"); Phone.widget = w; plan(study("a", "09:00", "10:00"), study("b", "12:00", "12:30")); act("rest", "on" to 0); l += Rest.resting(app); wait(10); act("rest", "on" to 1); l += Rest.resting(app); go("09:01"); l += running != null
            act("rest", "on" to 0); seconds(3); l += running == null; l += runOf("a")!!.endReason; wait(5); act("rest", "on" to 1); seconds(2); l += offered(); l += running == null; goOn(); seconds(1); l += running?.plannedMinutes; go("12:01"); l += running?.planRef; l.toString()
        }
        same(ends[0], ends[1]); yes("a 54" in ends[0]) { ends[0] }
    }
    case("F-15", "One soft sound when a block begins, before Do Not Disturb; a silent phone buzzes once; in a call, with the student's own Do Not Disturb, with the switch off and right after another block nothing") {
        fun heard(since: Long = 0L) = Phone.diary.filter { it.at >= since && (it.what.startsWith("bowl") || it.what == "buzz") }.map { it.what }
        fun Day.begins(f: Day.() -> Unit): List<String> { phone("08:58"); f(); plan(study("a", "09:00", "10:00")); go("09:01"); yes(running != null); return heard() }
        same(listOf("bowl:dnd=false"), begins {}, "loud:"); yes(Phone.notes.currentInterruptionFilter != 1) { "Do Not Disturb did not come after it" }
        same(listOf("buzz"), begins { Phone.audio.ringerMode = 0 }, "silent:"); same(listOf("buzz"), begins { Phone.audio.ringerMode = 1 }, "vibrate:")
        same(emptyList<String>(), begins { Phone.audio.mode = android.media.AudioManager.MODE_IN_CALL }, "call:"); same(emptyList<String>(), begins { Phone.dndByHand = 2 }, "own Do Not Disturb:"); same(emptyList<String>(), begins { act("set", "k" to "startsound", "v" to 0) }, "switch off:")
        // By hand, by Continue, and the second block of a session without a break.
        phone("08:58"); plan(); openBamboo(); act("start", "id" to "", "min" to 30); seconds(2); same(1, heard().size, "by hand:")
        phone("08:58"); plan(study("a", "09:00", "09:30"), study("b", "09:30", "10:00"), study("c", "10:10", "10:40", brk = 10)); go("09:30"); asked(); say("maths"); val t = Clock.ms; go("09:35"); same("b", running?.planRef?.substringBefore("@")); same(0, heard(t).size, "without a break:"); go("10:00"); asked(); say("maths"); go("10:11"); same(1, heard(t).size, "after a break:"); act("stop"); val u = Clock.ms; goOn(); seconds(1); same(1, heard(u).size, "continue:")
    }
    case("F-16", "A block that runs cannot be changed, moved or deleted, and neither can a night: Bamboo says to stop it first. The distance of the check-ins can") {
        val changes = listOf<Pair<String, Array<Pair<String, Any?>>>>("time" to arrayOf("id" to "a", "a" to m("09:00"), "b" to m("10:30")), "move" to arrayOf("id" to "a", "a" to m("13:00")), "retag" to arrayOf("id" to "a", "tag" to "Polity"), "remove" to arrayOf("id" to "a"), "remove" to arrayOf("ids" to listOf("a", "b")))
        for ((n, a) in changes) { phone("08:59"); plan(study("a", "09:00", "10:00"), study("b", "12:00", "13:00")); go("09:10"); truth = false; act(n, *a); same("a=09:00-10:00 b=12:00-13:00", plans(), n); same("a", item("a").subject, n); yes(toasts.any { "Stop the block first" in it } && truth) { "$n: $toasts" }; yes(running != null); act("stop"); seconds(2); act(n, *a); yes(plans() != "a=09:00-10:00 b=12:00-13:00" || item("a").subject != "a") { "$n: refused after the stop too" } }
        // Another block may be changed, and the running one keeps its place when a neighbour is moved.
        phone("08:59"); plan(study("a", "09:00", "10:00"), study("b", "12:00", "13:00")); go("09:10"); act("time", "id" to "b", "a" to m("14:00"), "b" to m("15:00")); same("14:00-15:00", times("b"))
    }
    case("A-64", "A new wake-up time while the night runs is refused, in Settings and in the plan; after the night was ended it is taken, and the night begins again with the new alarm") {
        for ((n, a) in listOf("set" to arrayOf<Pair<String, Any?>>("k" to "wake", "v" to 330), "time" to arrayOf("id" to "night", "a" to m("22:00"), "b" to m("05:30") + 1440))) {
            phone("21:50"); plan(sleep("22:00", "06:00")); go("22:30"); yes(night != null); act(n, *a); same("06:00", alarmAt(), n); same("22:00-06:00", times("night"), n); yes(toasts.any { "End the sleep first" in it }) { "$n: $toasts" }
            SleepService.stop(app); seconds(3); yes(night == null) { "$n: the night was not ended" }; act(n, *a); wait(2); same("05:30", alarmAt(), n); putDown(); go("05:30"); seconds(3); yes(night?.ringing == true) { "$n: no alarm at the new time" }
        }
    }
    case("K-01", "Names that mean the same count together and can be separated again; different numbers stay apart; a deleted block stays, in grey") {
        phone("08:59"); fun hour(id: String, n: String, a: String, b: String) = study(id, a, b, n)
        plan(hour("a", "Maths", "09:00", "10:00"), hour("b", "maths", "10:10", "10:40"), hour("c", "Math", "11:00", "11:30"), hour("d", "Essay 1", "12:00", "12:30"), hour("e", "Essay 2", "13:00", "13:30"))
        val end = at(Day.MON, "13:40"); while (Clock.ms < end) { seconds(10); if (asking) tapCircle() }
        // "maths" is written as the list has it from the first answer on; "Math" is a name of its own that counts with it.
        fun subj(): Map<String, JSONObject> = state().getJSONObject("an").let { an -> val sb = an.getJSONObject("day").getJSONArray("sb"); val l = an.getJSONArray("subj"); (0 until l.length()).associate { i -> l.getJSONArray(i).let { it.getString(0) to JSONObject().put("min", Math.round(sb.getDouble(i) * 60)).put("gone", it.getInt(2)).put("all", it.getJSONArray(3).length()) } } }
        same(setOf("Maths", "Essay 1", "Essay 2"), subj().keys); same(2, subj()["Maths"]!!.getInt("all")); same(0, subj()["Maths"]!!.getInt("gone")); same(120, subj()["Maths"]!!.getInt("min"), "joined, minutes:")
        act("nameapart", "n" to "Math"); same(setOf("Maths", "Math", "Essay 1", "Essay 2"), subj().keys); same("90 30", "${subj()["Maths"]!!.getInt("min")} ${subj()["Math"]!!.getInt("min")}", "separated, minutes:"); act("namejoin", "a" to "Maths", "b" to "Math"); same(2, subj()["Maths"]!!.getInt("all")); act("namejoin", "a" to "Essay 1", "b" to "Essay 2"); same(2, subj().size)
        act("remove", "ids" to listOf("a", "b", "c")); same(120, subj()["Maths"]!!.getInt("min"), "joined, the blocks deleted:"); act("nameapart", "n" to "Math"); same("90 30", "${subj()["Maths"]!!.getInt("min")} ${subj()["Math"]!!.getInt("min")}", "separated, the blocks deleted:"); act("namejoin", "a" to "Maths", "b" to "Math"); same(1, subj()["Maths"]!!.getInt("gone")); same(0, subj().values.sumOf { it.getInt("gone") } - 1)
    }
}
