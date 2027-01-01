package tests

import com.riziuzi.bamboo.phone.HoldActivity
import com.riziuzi.bamboo.sleep.SleepService
import com.riziuzi.bamboo.sleep.Sounds
import fake.Phone

/** Two things at the same time, and a phone that does something of its own. */
fun crossingCases() = area("Two things at once") {
    case("X-01", "A study block still runs at bedtime (a long one, or started by hand): the night begins right after it, with its alarm") {
        phone("20:50"); plan(study("late", "21:00", "22:30"), sleep("22:00", "06:00")); putDown(); go("21:30"); asked(); say("maths"); go("22:00"); asked(); say("maths"); go("22:30"); asked(); say("maths"); wait(12); yes(night != null) { "no night runs" }; same("06:00", alarmAt())
    }
    case("X-02", "A free block started by hand at 21:40 runs over bedtime: the same") { phone("21:40"); plan(sleep("22:00", "06:00")); openBamboo(); act("start", "id" to "", "min" to 30); putDown(); go("22:25"); yes(night != null) { "no night" }; same("06:00", alarmAt()) }
    case("X-03", "The alarm rings into the first block of the morning: the block begins right after the push-ups") {
        phone("20:00"); plan(sleep("22:00", "06:00"), study("early", "06:05", "06:35")); go("22:06"); putDown(); go("06:07"); yes(night?.ringing == true); SleepService.firstRep(app); seconds(20); SleepService.done(app); seconds(20); same("early", running?.planRef?.substringBefore("@"))
    }
    case("X-04", "The alarm is answered 30 minutes late: the block of that time is not begun in the middle, and no two blocks run") {
        phone("20:00"); plan(sleep("22:00", "06:00"), study("early", "06:00", "06:20"), study("next", "06:30", "07:00")); go("22:06"); putDown(); go("06:31"); wait(2); yes(db.blocks.values.count { it.status == "IN_PROGRESS" } <= 1) { "two blocks run" }; same("next", running?.planRef?.substringBefore("@"))
    }
    case("X-05", "A nap started by hand runs when a planned block begins: the block waits for no one, one of them runs, and a note says it") {
        phone("14:00"); plan(study("a", "14:15", "14:45")); openBamboo(); act("sleep", "nap" to 1, "napm" to 40); leaveBamboo(); putDown(); go("14:20"); same("SLEEP_WAKE", running?.blockType); yes(notes().any { "did not start" in it.title }) { "nothing says that the block did not start: ${notes().map { it.title }}" }
    }
    case("X-06", "A nap planned right after a study block begins when the block is over") { phone("13:20"); plan(study("a", "13:30", "14:00"), nap("14:00", "14:30")); putDown(); go("14:00"); asked(); say("maths"); wait(3); yes(night?.nap == true) { "no nap" } }
    case("X-06b", "A study block planned right after a nap begins after the push-ups of the nap") { phone("13:20"); plan(nap("13:30", "14:00"), study("a", "14:00", "14:30")); putDown(); go("14:00"); seconds(20); yes(night?.ringing == true); SleepService.firstRep(app); seconds(20); SleepService.done(app); seconds(20); same("a", running?.planRef?.substringBefore("@")) }
    case("X-07", "A block is running and the person starts sleep: refused, one after the other") { phone("20:55"); plan(study("a", "21:00", "22:00")); go("21:05"); openBamboo(); act("sleep", "nap" to 0, "wake" to 360); seconds(2); same("FOCUS", running?.blockType); same(1, db.blocks.size) }
    case("X-08", "Apps are blocked in a study block that runs into the night, and still in the night after it") { phone("21:20"); plan(study("a", "21:30", "22:00"), sleep("22:00", "06:00")); go("22:00"); asked(); say("maths"); wait(12); Phone.unlock(); val n = page("HoldActivity").size; use("com.instagram.android"); seconds(6); yes(page("HoldActivity").size > n) { "Instagram stayed open at night" } }
    // ------------------------------------------------------------ the phone
    case("X-20", "The phone restarts between two blocks: the next one begins") { phone("08:50"); plan(study("a", "09:00", "09:30"), study("b", "11:00", "11:30")); go("10:00"); restart(5); go("11:01"); same("b", running?.planRef?.substringBefore("@")) }
    case("X-21", "Bamboo was closed by the phone long ago: planned blocks and the night still begin") { phone("08:00"); plan(study("a", "09:00", "09:30"), sleep("22:00", "06:00")); killed(); go("09:01"); yes(running != null) { "no block" }; go("22:01"); yes(night != null) { "no night" } }
    case("X-22", "Restart in the evening, five minutes before bedtime: the night begins") { phone("21:50"); plan(sleep("22:00", "06:00")); go("21:55"); restart(3); go("22:01"); yes(night != null) }
    case("X-23", "The phone was off at bedtime and is on again an hour later: the night begins, so there is an alarm") { phone("21:50"); plan(sleep("22:00", "06:00")); go("21:55"); restart(65); wait(3); yes(night != null) { "no night" }; same("06:00", alarmAt()) }
    case("X-24", "Forced to stop in Android's settings: nothing begins until Bamboo is opened, then everything is set again") { phone("08:00"); plan(study("a", "09:00", "09:30"), study("b", "11:00", "11:30")); go("08:30"); killed(); Phone.kill(forced = true); go("09:05"); yes(running == null); openBamboo(); go("11:01"); yes(running != null) }
    case("X-25", "Another time zone (a trip): the blocks begin at the local hour") {
        phone("08:00"); plan(study("a", "15:00", "15:30")); fake.zone("Asia/Dubai"); com.riziuzi.bamboo.sleep.BootReceiver().onReceive(app, android.content.Intent("android.intent.action.TIMEZONE_CHANGED")); fake.Queue.idle(); go("15:01"); yes(running != null) { "it did not begin at 3 pm local time" }
    }
    case("X-26", "The clock is set forward by an hour: the plan follows") { phone("08:00"); plan(study("a", "09:30", "10:00")); fake.Clock.ms += 3_600_000L; com.riziuzi.bamboo.sleep.BootReceiver().onReceive(app, android.content.Intent("android.intent.action.TIME_SET")); fake.Queue.idle(); go("09:31"); yes(running != null) }
    case("X-27", "Exact alarms are not allowed: blocks begin all the same (Android may be late)") { phone("08:50"); Phone.exactAlarms = false; plan(study("a", "09:00", "09:30")); go("09:05"); yes(running != null) }
    case("X-28", "Notifications are off: a block still runs, asks and ends") { phone("08:50"); Phone.notesAllowed = false; plan(study("a", "09:00", "09:30")); go("09:30"); asked(); say("maths"); same("COMPLETED", runOf("a")?.status) }
    // ------------------------------------------------------------ the widget's Off
    case("X-30", "The app is switched off for the day with the widget: nothing begins, tomorrow everything does") { phone("08:00"); plan(study("a", "09:00", "09:30")); act("rest", "on" to 0); go("09:05"); yes(running == null); go("08:59"); go("09:02"); yes(running != null) { "nothing on the next day" } }
    case("X-31", "Off, and On again before the block: it begins") { phone("08:00"); plan(study("a", "09:00", "09:30")); act("rest", "on" to 0); wait(10); act("rest", "on" to 1); go("09:01"); yes(running != null) }
    case("X-32", "Off for one hour: what lies in it does not begin, what comes after does") { phone("08:30"); plan(study("a", "09:00", "09:30"), study("b", "10:00", "10:30")); act("rest", "on" to 0, "hour" to 1); go("09:05"); yes(running == null); go("10:01"); yes(running != null) { "b did not begin" } }
    ask("X-33", "The widget is slid to Off while a block runs. What happens to the block? Decided on 31 December: it ends at once, and Bamboo asks whether to go on when it is opened again in the time of the block. Part of the new block design.") { phone("08:59"); plan(study("a", "09:00", "10:00"), study("b", "12:00", "12:30")); go("09:10"); act("rest", "on" to 0); seconds(5); val r = runOf("a")!!; "It ${if (running == null) "ends at once (${r.endReason}), its ${r.partMs / 60_000} minutes are kept" else "goes on"}, without a question." }
    ask("X-34", "Which alarm does the phone show in its status bar in the afternoon, with a block at 6 pm, bedtime at 10 pm and the alarm at 6 am?") { phone("15:00"); plan(study("a", "18:00", "19:00"), sleep("22:00", "06:00")); val n = nextAlarm(); go("22:10"); "In the afternoon $n (the reminder of the block), at night ${nextAlarm()}. Blocks are set as alarm clocks too." }
    // ------------------------------------------------------------ a whole day
    case("X-40", "A whole day: alarm, push-ups, a session with a break, a nap, a late block, the night. Everything in its order, nothing twice") {
        phone("20:00"); plan(sleep("22:00", "06:00"), study("m1", "07:00", "08:00", "Maths"), study("m2", "08:10", "09:00", "Polity", brk = 10), nap("13:00", "13:30"), study("e", "20:00", "21:00", "History"))
        putDown(); go("06:01"); SleepService.firstRep(app); seconds(20); SleepService.done(app); val end = at(Day.TUE, "22:10")
        while (fake.Clock.ms < end) { seconds(10); if (asking) say("maths"); if (night?.ringing == true) { SleepService.firstRep(app); seconds(15); SleepService.done(app); seconds(2) } }
        val l = db.blocks.values.sortedBy { it.startedAtUtc }.map { "${it.planRef?.substringBefore("@")}:${it.status}" }; same(listOf("night:COMPLETED", "m1:COMPLETED", "m2:COMPLETED", "nap:COMPLETED", "e:COMPLETED", "night:IN_PROGRESS"), l); same("06:00", alarmAt())
    }
    case("X-41", "The same day seven times: seven days, and still nothing twice or lost") {
        phone("20:00"); plan(sleep("22:00", "06:00"), study("a", "09:00", "10:00", "Maths"), study("b", "15:00", "15:45", "Polity")); putDown(); val end = at(Day.MON, "20:00") + 7 * 86_400_000L
        while (fake.Clock.ms < end) { seconds(20); if (asking) say("maths"); if (night?.ringing == true) { SleepService.firstRep(app); seconds(15); SleepService.done(app); seconds(2) } }
        same("night=7 a=7 b=7", listOf("night", "a", "b").joinToString(" ") { id -> "$id=${db.blocks.values.count { it.planRef?.startsWith("$id@") == true && it.status == "COMPLETED" }}" })
    }
}
