package tests

import com.riziuzi.bamboo.focus.FocusEngine
import com.riziuzi.bamboo.focus.FocusService
import com.riziuzi.bamboo.focus.Loop
import fake.Phone

private fun Day.coins() = db.coins.values.sumOf { it.amount }

/** A study block that runs: its clock, pause, end, coins, and what happens when the phone closes Bamboo. */
fun studyCases() = area("Study block") {
    /** Runs one block of [min] minutes with its own distance ([gap], 0 = the setting), answers everything, and tells at which minutes it asked. */
    fun Day.asks(min: Int, gap: Int): List<Int> {
        phone("09:00"); plan(study("a", "09:01", "12:01").copy(minutes = min, gap = gap)); putDown(); val at = ArrayList<Int>(); val t0 = at(Day.MON, "09:01")
        while (fake.Clock.ms < t0 + (min + 3) * 60_000L) { seconds(5); if (asking) { at += ((fake.Clock.ms - t0) / 60_000L).toInt(); say("maths") } }
        val b = runOf("a")!!; same("COMPLETED $min", "${b.status} ${com.riziuzi.bamboo.core.Worked.keptMinutes(b)}", "$min minutes"); same(Math.round(min / 3.0).toInt(), coins(), "$min minutes, coins"); return at
    }
    case("F-01", "When a block asks, by its length, with a check-in every 30 minutes: up to 40 minutes once at the end, then every 30 minutes and at the end. All its minutes count") {
        for ((min, times) in listOf(10 to "10", 15 to "15", 20 to "20", 25 to "25", 29 to "29", 30 to "30", 31 to "31", 35 to "35", 40 to "40", 45 to "30 45", 50 to "30 50", 55 to "30 55", 60 to "30 60", 65 to "30 60 65", 75 to "30 60 75", 90 to "30 60 90", 120 to "30 60 90 120", 180 to "30 60 90 120 150 180"))
            same(times, asks(min, 0).joinToString(" "), "$min minutes asks at")
    }
    case("F-14", "When a block asks that has a distance of its own") {
        for ((x, times) in listOf((60 to 15) to "15 30 45 60", (60 to 20) to "20 40 60", (60 to 25) to "25 50 60", (90 to 15) to "15 30 45 60 75 90", (90 to 20) to "20 40 60 80 90", (90 to 25) to "25 50 75 90", (120 to 20) to "20 40 60 80 100 120", (120 to 45) to "45 90 120", (180 to 60) to "60 120 180"))
            same(times, asks(x.first, x.second).joinToString(" "), "${x.first} minutes, every ${x.second}, asks at")
    }
    case("F-03", "Cancelled in the first nine seconds: as if it never began") { phone("09:00"); plan(); openBamboo(); act("start", "id" to "", "min" to 30); seconds(5); act("cancel"); seconds(2); same(0, db.blocks.size) }
    case("F-04", "A planned block begun early by hand and cancelled at once: it begins later at its own time") {
        phone("09:00"); plan(study("a", "09:30", "10:00")); openBamboo(); act("start", "id" to "a", "min" to 30); seconds(4); act("cancel"); seconds(2); yes(running == null); go("09:31"); yes(running != null) { "it did not begin at 9:30" }
    }
    case("F-05", "A planned block begun early by hand does not begin a second time at its hour") { phone("09:00"); plan(study("a", "09:40", "10:10")); openBamboo(); act("start", "id" to "a", "min" to 30); go("09:30"); asked(); say("a"); go("09:45"); yes(running == null) { "it runs again" } }
    case("F-06", "Pause: clock and check-in wait, and the end moves by the same time") {
        phone("09:00"); plan(study("a", "09:01", "09:31")); go("09:11"); act("pause"); wait(7); yes(FocusEngine.pauseState(app).value != null); act("resume"); go("09:35"); yes(!asking) { "asked too early" }; go("09:38"); asked(); say("maths"); same("COMPLETED", runOf("a")?.status)
    }
    case("F-07", "A pause ends by itself after ten minutes") { phone("09:00"); plan(study("a", "09:01", "09:31")); go("09:11"); act("pause"); wait(11); yes(FocusEngine.pauseState(app).value == null) { "still paused" }; go("09:41"); asked() }
    case("F-08", "Stopped by hand after 20 minutes, before the first check-in: no minute is confirmed, and no coins are given") {
        phone("09:00"); plan(study("a", "09:01", "10:01")); go("09:21"); act("stop"); seconds(3); val b = runOf("a")!!; same("STOPPED_BY_STUDENT 0", "${b.endReason} ${com.riziuzi.bamboo.core.Worked.keptMinutes(b)}"); same(0, coins())
    }
    case("F-09", "A stopwatch asks at the chosen distance, and a last time when it is stopped: all its minutes count") {
        phone("09:00"); plan(); openBamboo(); act("set", "k" to "voicefree", "v" to "1"); act("set", "k" to "gap", "v" to 20); act("start", "id" to "", "min" to 0); go("09:20"); asked(); say("maths"); go("09:40"); asked(); say("maths"); go("09:50"); act("stop"); seconds(3)
        yes(asking) { "no last check-in" }; say("maths"); val b = db.blocks.values.first(); same("COMPLETED 50", "${b.status} ${com.riziuzi.bamboo.core.Worked.keptMinutes(b)}"); same(17, coins(), "coins")
    }
    case("F-10", "Free blocks do not ask with the voice unless that was chosen (their setting)") { phone("09:00"); plan(); openBamboo(); act("start", "id" to "", "min" to 30); putDown(); go("09:32"); val b = db.blocks.values.first(); same("COMPLETED", b.status); same(null, db.sessions.values.firstOrNull()?.heardText) }
    case("F-11", "Voice check-in switched off for planned blocks: nothing is asked, and it counts with half the coins") { phone("09:00"); plan(study("a", "09:01", "09:31")); act("set", "k" to "voicecheck", "v" to "0"); go("09:33"); same("COMPLETED", runOf("a")?.status); same(5, coins()) }
    case("F-12", "Planned blocks one after the other: the next one waits for the last check-in of the one before, at most ten minutes") {
        phone("08:50"); plan(study("a", "09:00", "09:30"), study("b", "09:30", "10:00")); putDown(); go("09:30"); asked(); seconds(20); say("maths"); wait(1); same("b", running?.subject)
    }
    case("F-13", "A planned block whose time comes while a free block runs: the free one goes on, and a note says that the planned one did not start") {
        phone("09:00"); plan(study("a", "09:30", "10:00")); openBamboo(); act("start", "id" to "", "min" to 90); leaveBamboo(); go("09:35"); same(90, running?.plannedMinutes); yes(notes().any { "did not start" in it.title }) { "no note: ${notes().map { it.title }}" }
    }
    // ------------------------------------------------------------ loop
    case("F-20", "The loop: after a free block and its break the next round begins by itself") {
        phone("09:00"); plan(); openBamboo(); act("set", "k" to "loop", "v" to "1"); act("set", "k" to "loopbreak", "v" to "5"); act("start", "id" to "", "min" to 25); putDown(); go("09:27"); yes(running == null); go("09:31"); yes(running != null) { "no second round" }
    }
    case("F-21", "A planned block has the right of way: the loop's round before it is shortened or left out") {
        phone("09:00"); plan(study("a", "10:00", "10:30")); openBamboo(); act("set", "k" to "loop", "v" to "1"); act("start", "id" to "", "min" to 25); putDown(); go("10:01"); same("a", running?.subject)
    }
    case("F-22", "The loop is ended by hand in the break: no more rounds") { phone("09:00"); plan(); openBamboo(); act("set", "k" to "loop", "v" to "1"); act("start", "id" to "", "min" to 25); go("09:27"); act("loopstop"); go("09:40"); yes(running == null) { "a round began" } }
    // ------------------------------------------------------------ the phone closes Bamboo
    case("F-30", "The phone closes Bamboo in the middle of a block: the check-in still comes at its time") { phone("09:00"); plan(study("a", "09:01", "09:31")); go("09:15"); killed(); go("09:31"); asked(); say("maths"); same("COMPLETED", runOf("a")?.status) }
    case("F-31", "The phone restarts in a block and is on again after two minutes: the block goes on") { phone("09:00"); plan(study("a", "09:01", "09:31")); go("09:15"); restart(2); go("09:31"); asked(); say("maths"); same("COMPLETED", runOf("a")?.status) }
    case("F-32", "The phone was off over the end of a half hour: the block ends as 'Android closed the app', what was answered before stays") {
        phone("09:00"); plan(study("a", "09:01", "10:31")); go("09:31"); asked(); say("maths"); go("09:50"); restart(20); wait(1); val b = runOf("a")!!; same("APP_STOPPED 1", "${b.endReason} ${b.completedSessions}")
    }
    case("F-33", "A paused block is still paused after the phone closed Bamboo, and goes on") { phone("09:00"); plan(study("a", "09:01", "09:31")); go("09:11"); act("pause"); wait(1); killed(); wait(1); openBamboo(); yes(FocusEngine.pauseState(app).value != null) { "the pause is lost" }; act("resume"); wait(20); asked() }
    // ------------------------------------------------------------ "10 minutes" after a broken block
    case("F-40", "After a block that broke in its second half hour, a way back is offered 20 minutes later (their rule: gentle, no blame)") { phone("09:00"); plan(study("Maths", "09:01", "10:31")); go("09:31"); asked(); say("maths"); go("09:50"); act("stop"); go("10:12"); yes(notes(at(Day.MON, "09:51")).isNotEmpty()) { "no note" } }
    ask("F-42", "A block is stopped before its first check-in. Is a way back offered 20 minutes later too? Decided on 31 December: yes. Part of the new block design.") { phone("09:00"); plan(study("Maths", "09:01", "10:31")); go("09:15"); act("stop"); val t = fake.Clock.ms + 1000; go("10:00"); if (notes(t).isNotEmpty()) "Yes." else "No. Such a block counts as missed, not as broken, so an offer comes only from 4 pm on." }
    case("F-41", "Test block of one minute: no coins, nothing in the history afterwards (their rule)") {
        phone("09:00"); plan(); openBamboo(); run { FocusEngine.startTest(app, 0) }; FocusService.start(app); wait(1); asked(); say("maths"); val id = FocusEngine.testBlock(app)!!; same(0, coins()); act("dismiss", "id" to id); same(0, db.blocks.size)
    }
}
