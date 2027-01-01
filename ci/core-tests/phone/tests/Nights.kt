package tests

import android.app.NotificationManager
import com.riziuzi.bamboo.phone.Quiet
import com.riziuzi.bamboo.rest.Rest
import com.riziuzi.bamboo.sleep.SleepService
import com.riziuzi.bamboo.web.Choices
import fake.Clock
import fake.Phone

/** The evening of 28 December: sleep from 9:35 pm, the alarm at 4:05 am, and the night ended by hand ("Hold to end") at 9:50 pm. */
private fun Day.ended(vararg more: com.riziuzi.bamboo.data.PlanItem) {
    phone("21:30"); plan(sleep("21:35", "04:05"), *more); Phone.unlock(); use("com.android.launcher"); go("21:50")
    yes(night != null) { "no night to end" }; SleepService.stop(app); seconds(5); yes(night == null) { "it still runs" }
}

/** The night is back: it runs, its alarm is set, and a blocked app is covered. */
private fun Day.back(alarm: String = "04:05") {
    yes(night != null) { "no night runs, next alarm ${nextAlarm()}" }; same(alarm, alarmAt())
    Phone.unlock(); val t = Clock.ms; use("com.instagram.android"); seconds(10); same(1, page("HoldActivity", t).size, "covers over Instagram")
    putDown(); go(alarm); seconds(30); yes(night?.ringing == true) { "no alarm rings" }
}
private val quiet get() = Phone.notes.currentInterruptionFilter > NotificationManager.INTERRUPTION_FILTER_ALL
private fun Day.bed(since: Long = 0) = Phone.shown.filter { it.at >= since && it.n.title == "Bedtime" }

fun nightCases() = area("Sleep") {
    // ------------------------------------------------------------ T12: sleep ended by hand, and turned on again
    case("L-40", "Ended by hand, then nothing is done: the app does not begin the night again by itself, not in the whole night") { ended(); Phone.lock(); go("04:10"); yes(night == null) { "it began again" } }
    case("L-41", "Ended by hand, then the widget is pushed to Off and back to On: the night runs again, apps are blocked, the alarm rings") {
        ended(); go("22:00"); run { Rest.off(app, Rest.nextMorning(Clock.ms)) }; seconds(20); yes(night == null); run { Rest.on(app) }; seconds(30); back()
    }
    case("L-42", "Ended by hand, then sleep is taken off for today on Home and added again: the night runs again") {
        ended(); openBamboo(); act("skip", "id" to "night"); seconds(20); act("unskip", "id" to "night"); leaveBamboo(); wait(2); back()
    }
    case("L-43", "Ended by hand, then bedtime is moved to later tonight: the night begins at the new time") {
        ended(); openBamboo(); act("time", "id" to "night", "a" to 22 * 60 + 30, "b" to 28 * 60 + 5); leaveBamboo(); go("22:29"); yes(night == null) { "too early" }; go("22:31"); back()
    }
    case("L-44", "Ended by hand, then a new wake-up time in Settings: the night runs again and rings at the new time") {
        ended(); openBamboo(); act("set", "k" to "wake", "v" to 330); leaveBamboo(); wait(2); back("05:30")
    }
    case("L-45", "The same with the pencil of Schedule, then Done") {
        ended(); openBamboo(); act("edit", "on" to 1); act("time", "id" to "night", "a" to 21 * 60 + 35, "b" to 29 * 60); act("edit", "on" to 0, "only" to "every"); leaveBamboo(); wait(2); back("05:00")
    }
    case("L-46", "Ended by hand, then the night is removed from the plan and a new one is added: the new one runs") {
        ended(); openBamboo(); act("remove", "id" to "night"); act("add", "a" to 21 * 60 + 45, "b" to 28 * 60 + 30, "kind" to "sleep"); leaveBamboo(); wait(2); back("04:30")
    }
    case("L-47", "'Stop the alarm when the app is off' is on: Off ends the night, and On brings it back with its alarm") {
        phone("21:30"); Choices.set(app, "offalarm", true); plan(sleep("21:35", "04:05")); putDown(); go("21:50"); run { Rest.off(app) }; seconds(10); yes(night == null) { "Off did not end it" }; go("22:10"); run { Rest.on(app) }; seconds(30); back()
    }
    case("L-48", "Bamboo stays open after sleep was turned on again: the night does not cover the page in the middle of a word, and begins once Bamboo is left") {
        ended(); openBamboo(); act("skip", "id" to "night"); act("unskip", "id" to "night"); wait(5); yes(night == null) { "it covered the page" }; leaveBamboo(); wait(2); back()
    }
    case("L-49", "Turned on again, and ended by hand a second time: it stays ended until it is turned on again") {
        ended(); run { Rest.off(app) }; run { Rest.on(app) }; seconds(30); yes(night != null); SleepService.stop(app); go("23:30"); yes(night == null) { "it began by itself" }; run { Rest.off(app) }; run { Rest.on(app) }; seconds(30); back()
    }
    case("L-50", "Ended by hand, then only a study block of the plan is changed: no night begins") {
        ended(study("Maths", "10:00", "11:00")); openBamboo(); act("time", "id" to "Maths", "a" to 660, "b" to 720); act("retag", "id" to "Maths", "tag" to "Polity"); leaveBamboo(); go("23:30"); yes(night == null) { "a night began" }
    }
    case("L-51", "Up early, with the push-ups done: this night is over, also when the widget goes Off and On or the times are changed") {
        phone("21:30"); plan(sleep("21:35", "04:05")); putDown(); go("03:00"); SleepService.up(app); seconds(5); SleepService.firstRep(app); SleepService.done(app); seconds(5); same("COMPLETED", db.blocks.values.last().status)
        run { Rest.off(app) }; run { Rest.on(app) }; openBamboo(); act("set", "k" to "wake", "v" to 300); leaveBamboo(); go("04:30"); yes(night == null) { "it began again after the push-ups" }; go("21:36"); same("05:00", alarmAt(), "the next night")
    }
    case("L-52", "The night that was turned on again counts once, and the evening after it begins as usual") {
        ended(); run { Rest.off(app) }; run { Rest.on(app) }; seconds(30); putDown(); go("04:06"); SleepService.firstRep(app); SleepService.done(app); seconds(5); go("06:00"); yes(night == null) { "a third one" }
        same(1, db.blocks.values.count { it.status == "COMPLETED" }, "finished nights"); go("21:36"); same("04:05", alarmAt(), "the next evening")
    }
    // ------------------------------------------------------------ T22 to T25: nights that are missing, or come when they should not
    case("L-53", "Sleep at exactly the times of the example plan (11 pm to 6:30 am), and a study block runs over bedtime: the night begins after it, with its alarm") {
        phone("21:50"); plan(study("Maths", "22:00", "23:30"), sleep("23:00", "06:30").copy(id = "starter-sleep")); go("22:20"); repeat(4) { if (running?.blockType == "FOCUS") { asked(40); say("maths") } }
        go("23:36"); yes(night != null) { "no night, running: ${running?.blockType}, next alarm ${nextAlarm()}" }; same("06:30", alarmAt())
    }
    case("L-54", "The same times, and the phone was off at 11 pm: the night begins when it is on again") { phone("21:50"); plan(sleep("23:00", "06:30").copy(id = "starter-sleep")); go("22:50"); restart(40); wait(3); yes(night != null) { "no night" }; same("06:30", alarmAt()) }
    for ((id, from, to) in listOf(Triple("L-55", "22:00", "06:00"), Triple("L-56", "01:00", "08:00"))) case(id, "The night from $from is taken out 'Only today': nothing begins when the usual plan is back at 4 am, and the next evening is as usual") {
        phone("20:00"); plan(sleep(from, to)); openBamboo(); act("edit", "on" to 1); act("remove", "id" to "night"); act("edit", "on" to 0, "only" to "today"); putDown(); go("03:59"); yes(night == null); go("09:00"); same(0, db.blocks.size, "nights until 9 am")
        go(from); wait(1); same(to, alarmAt(), "the next night")
    }
    case("L-57", "The night is only moved 'Only today': tonight at the new time, and nothing extra at 4 am") {
        phone("20:00"); plan(sleep("22:00", "06:00")); openBamboo(); act("edit", "on" to 1); act("time", "id" to "night", "a" to 23 * 60, "b" to 31 * 60); act("edit", "on" to 0, "only" to "today"); putDown(); go("22:30"); yes(night == null); go("23:01"); same("07:00", alarmAt()); go("05:00"); same("07:00", alarmAt()); same(1, db.blocks.size, "nights")
    }
    case("L-58", "'Stop the alarm when the app is off' is on, and the app is off until tomorrow: the night does not begin with its last minutes at 6 am") {
        phone("20:00"); Choices.set(app, "offalarm", true); plan(sleep("22:00", "06:45")); run { Rest.off(app, Rest.nextMorning(Clock.ms)) }; putDown(); go("07:30"); same(0, db.blocks.size, "nights"); go("22:01"); same("06:45", alarmAt(), "the next night")
    }
    case("L-59", "The same switch, but Off only for an hour over bedtime: the night begins when the hour is over") { phone("21:30"); Choices.set(app, "offalarm", true); plan(sleep("22:00", "06:00")); run { Rest.off(app, Clock.ms + 3_600_000L) }; putDown(); go("22:33"); same("06:00", alarmAt()) }
    case("L-60", "The same switch, Off until tomorrow, and On by hand at 11 pm: the night begins") { phone("21:30"); Choices.set(app, "offalarm", true); plan(sleep("22:00", "06:00")); run { Rest.off(app, Rest.nextMorning(Clock.ms)) }; go("23:00"); run { Rest.on(app) }; wait(2); same("06:00", alarmAt()) }
    val lost = { d: Day, t: Long -> d.notes(t).filter { it.title == "The alarm did not ring" } }
    case("L-61", "The phone is off from before bedtime until after the alarm: when it is on again, a note says that the alarm did not ring, and when") {
        phone("20:00"); plan(sleep("22:00", "06:00")); go("21:00"); val t = Clock.ms; restart(10.5 * 60); wait(2)
        same(1, lost(this, t).size, "notes ${notes(t)}: "); yes("6:00 am" in lost(this, t)[0].text) { lost(this, t)[0].text }; yes(Phone.noticed(lost(this, t)[0])) { "silent" }; same(0, db.blocks.size, "records written")
    }
    case("L-62", "Off over a night that was taken out for today, a night of other weekdays, or only in the daytime: nothing is said") {
        phone("20:00"); plan(sleep("22:00", "06:00")); openBamboo(); act("skip", "id" to "night"); putDown(); go("21:00"); var t = Clock.ms; restart(10.5 * 60); wait(2); same(0, lost(this, t).size, "skipped: ")
        phone("20:00", day = Day.SAT); plan(sleep("22:00", "06:00", days = 31)); go("21:00"); t = Clock.ms; restart(10.5 * 60); wait(2); same(0, lost(this, t).size, "Saturday: ")
        phone("09:00"); plan(sleep("22:00", "06:00")); go("10:00"); t = Clock.ms; restart(120); wait(2); same(0, lost(this, t).size, "daytime: ")
    }
    case("L-63", "The phone goes off in the running night and is on after the alarm: it is said once, not twice") { phone("20:00"); plan(sleep("22:00", "06:00")); putDown(); go("23:00"); val t = Clock.ms; restart(9 * 60); wait(2); same(1, lost(this, t).size, "notes ${notes(t)}: ") }
    case("L-64", "Bamboo starts again after an update, or the clock is changed, in the morning: nothing is said about the night before") {
        phone("20:00"); plan(sleep("22:00", "06:00")); putDown(); go("06:01"); SleepService.firstRep(app); SleepService.done(app); seconds(5); val t = Clock.ms; go("08:00"); restart(1); wait(2); same(0, lost(this, t).size)
    }
    // ------------------------------------------------------------ T7: the bedtime signal, in the words of 31 December
    case("L-70", "The note 5 minutes before bedtime: a soft sound, no banner, no buzz, and not on the lock screen") {
        phone("20:00"); plan(sleep("22:00", "06:00")); putDown(); go("21:56"); val n = Phone.shown.single { it.n.title == "Sleep in 5 minutes" }; same("21:55", java.time.Instant.ofEpochMilli(n.at).atZone(java.time.ZoneId.systemDefault()).toLocalTime().toString().take(5)); soft(n)
    }
    case("L-71", "A second note when bedtime begins: the same soft sound, and it says to put the phone down and when the alarm rings") {
        phone("20:00"); plan(sleep("22:00", "06:00")); putDown(); go("22:01"); val n = bed().single(); soft(n); yes("face down" in n.n.text && "6:00 am" in n.n.text) { n.n.text }
    }
    case("L-72", "The phone lies face down five minutes later: nothing more is heard, so nobody who sleeps is woken") { phone("21:50"); plan(sleep("22:00", "06:00")); putDown(); go("22:01"); val t = Clock.ms; go("05:59"); same(0, Phone.shown.count { it.at >= t && it.heard }, "sounds in the night") }
    case("L-73", "The phone is still in use five minutes later: it is said once more, although Do Not Disturb is on, and never a third time") {
        phone("21:50"); plan(sleep("22:00", "06:00")); Phone.unlock(); use("com.android.launcher"); go("23:00"); same(2, bed().size, "bedtime notes"); soft(bed()[1]); same("22:05", java.time.Instant.ofEpochMilli(bed()[1].at).atZone(java.time.ZoneId.systemDefault()).toLocalTime().toString().take(5))
    }
    case("L-74", "Put down for an hour and picked up again: bedtime is not said again") { phone("21:50"); plan(sleep("22:00", "06:00")); putDown(); go("23:10"); Phone.unlock(); use("com.android.launcher"); wait(10); same(1, bed().size, "bedtime notes") }
    case("L-75", "Do Not Disturb is on from bedtime until the alarm rings") {
        phone("21:50"); plan(sleep("22:00", "06:00")); putDown(); go("21:59"); yes(!quiet) { "on before bedtime" }; go("22:01"); yes(quiet) { "off at 22:01" }; go("05:59"); yes(quiet) { "off in the night" }; go("06:00"); seconds(5); yes(!quiet) { "still on while it rings" }
        SleepService.firstRep(app); SleepService.done(app); seconds(5); yes(!quiet)
    }
    case("L-76", "The night is ended by hand: Do Not Disturb goes off with it, and the note of bedtime goes away") { phone("21:50"); plan(sleep("22:00", "06:00")); putDown(); go("22:10"); SleepService.stop(app); seconds(5); yes(!quiet) { "still on" }; yes(Phone.notes.showing.values.none { it.title == "Bedtime" }) { "the note is still there" } }
    case("L-77", "The phone starts again in the night: Do Not Disturb is on again, without another sound") { phone("21:50"); plan(sleep("22:00", "06:00")); putDown(); go("23:30"); Phone.dndByHand = 1; restart(3); val t = Clock.ms; wait(3); yes(Quiet.on(app)) { "off after the restart" }; same(0, Phone.shown.count { it.at >= t && it.heard }, "sounds") }
    case("L-78", "'Do Not Disturb' switched off in Settings: Bamboo leaves it alone at night too, and the notes still come") { phone("21:50"); act("set", "k" to "dnd", "v" to 0); plan(sleep("22:00", "06:00")); putDown(); go("22:10"); yes(!quiet) { "it is on" }; same(1, bed().size) }
    case("L-79", "The person's own Do Not Disturb was on before bedtime: the notes come without a sound, and it is still on in the morning") {
        phone("21:50"); Phone.dndByHand = 2; plan(sleep("22:00", "06:00")); Phone.unlock(); go("22:10"); yes(bed().isNotEmpty() && bed().none { it.heard }) { "${bed()}" }; putDown(); go("06:01"); SleepService.firstRep(app); SleepService.done(app); seconds(5); yes(quiet) { "Bamboo switched it off" }
    }
    case("L-80", "Do Not Disturb of a study block and of the night do not switch each other off") {
        phone("21:50"); plan(sleep("22:00", "06:00")); putDown(); go("22:10"); Quiet.start(app); Quiet.stop(app); yes(quiet) { "the end of a study block switched the night's off" }; SleepService.stop(app); seconds(5); yes(!quiet)
    }
    case("L-81", "A nap: no bedtime note, and Do Not Disturb stays off") { phone("13:55"); plan(nap("14:00", "14:30")); putDown(); go("14:10"); yes(night?.nap == true); same(0, bed().size); yes(!quiet) { "it is on" } }
    case("L-82", "Reminders are switched off in Settings: no note before bedtime and none at bedtime") { phone("21:50"); Choices.set(app, "nplan", false); plan(sleep("22:00", "06:00")); putDown(); go("22:10"); same(0, Phone.shown.count { it.heard }, "sounds"); yes(night != null) }
    case("L-83", "With the widget on the home screen and no extra setting: both notes of bedtime come all the same") { phone("21:50"); Phone.widget = true; plan(sleep("22:00", "06:00")); putDown(); go("22:10"); same(listOf("Sleep in 5 minutes", "Bedtime"), notes().filter { Phone.noticed(it) }.map { it.title }) }
    case("L-84", "The question whether the alarm shall be later is heard, although Do Not Disturb is on") { phone("21:50"); plan(sleep("22:00", "06:00")); Phone.unlock(); go("01:30"); val n = Phone.shown.single { "delay the alarm" in it.n.title }; yes(n.heard) { "silent: ${n.n}" } }
    case("L-85", "A night begun by hand with the Sleep button: no note of bedtime, but Do Not Disturb is on") { phone("20:30"); plan(sleep("22:00", "06:00")); openBamboo(); act("sleep", "nap" to 0, "wake" to 360); putDown(); wait(2); same(0, bed().size); yes(quiet) { "off" } }
    case("L-86", "Sleep turned on again after it was ended: no second sound of bedtime") { ended(); val t = Clock.ms; run { Rest.off(app) }; run { Rest.on(app) }; wait(8); yes(night != null); same(0, bed(t).size) }
    case("L-87", "Bamboo itself is open at bedtime: both soft sounds come, five minutes before and at bedtime") { phone("21:50"); plan(sleep("22:00", "06:00")); openBamboo(); go("22:02"); same(listOf("Sleep in 5 minutes", "Bedtime"), Phone.shown.filter { it.heard }.map { it.n.title }); yes(night != null) }

    // ------------------------------------------------------------ bedtime while a block still runs: the alarm is set all the same
    /** A block without an end since 9:30 pm, and bedtime at 10 pm. */
    fun Day.studying() { phone("21:30"); plan(sleep("22:00", "06:00")); openBamboo(); act("start", "id" to "", "min" to 0); putDown(); go("22:01") }
    fun Day.block() = db.blocks.values.firstOrNull { it.blockType == "FOCUS" && it.status == "IN_PROGRESS" }
    /** Studies on until [time]: every check-in gets its answer, so the block runs all night. */
    fun Day.studyTo(time: String) { var t = java.time.LocalDateTime.of(fake.Clock.date(), java.time.LocalTime.parse(time)); if (t <= fake.Clock.dateTime()) t = t.plusDays(1); while (fake.Clock.dateTime() < t) { if (asking) { seconds(4); say("algebra") } else seconds(20) }; yes(block() != null) { "the block ended too early" } }
    fun Day.set() = com.riziuzi.bamboo.sleep.NightAlarm.at(app).takeIf { it > 0 }?.let { java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneId.systemDefault()).toLocalTime().toString().take(5) }
    case("L-90", "A block without an end runs at bedtime: the alarm of the morning is set at once, the block goes on, and no night has begun") { studying(); same("06:00", set(), "the alarm"); yes(night == null) { "a night began" }; yes(block() != null) { "the block ended" } }
    case("L-91", "The block runs until the morning: the alarm rings at its time with the push-ups, and the block is not ended by it") {
        studying(); studyTo("05:59"); go("06:01"); yes(night?.ringing == true) { "no alarm" }; val b = block(); yes(b != null) { "the block ended" }; SleepService.firstRep(app); SleepService.done(app); seconds(5); yes(night == null) { "still ringing" }; same(b?.clientEventId, block()?.clientEventId, "the block")
        go("06:45"); yes(night == null) { "it rang a second time" }
    }
    case("L-92", "The block ends in the night: the night begins with the same alarm, and it rings once") {
        studying(); studyTo("23:30"); act("stop"); wait(3); yes(night != null) { "no night" }; same("06:00", alarmAt()); same(null, com.riziuzi.bamboo.sleep.NightAlarm.ref(app)); go("06:01"); yes(night?.ringing == true) { "no alarm" }; SleepService.firstRep(app); SleepService.done(app); seconds(5); go("06:45"); yes(night == null) { "it rang a second time" }
    }
    case("L-93", "The block ends 10 minutes before the alarm: no night begins any more, and the alarm rings") { studying(); studyTo("05:50"); act("stop"); wait(3); yes(night == null) { "a night began" }; go("06:01"); yes(night?.ringing == true) { "no alarm" } }
    case("L-94", "The phone starts again while the block runs at night: the alarm is set again") { studying(); studyTo("01:00"); restart(3); wait(1); same("06:00", set(), "the alarm"); go("06:01"); yes(night?.ringing == true) { "no alarm" } }
    case("L-95", "The phone was off at the time of the alarm and comes on 10 minutes later: it rings then") { studying(); studyTo("05:55"); restart(15); seconds(20); yes(night?.ringing == true) { "no alarm" } }
    case("L-96", "The wake-up time is changed while the block still runs: the alarm follows") { studying(); openBamboo(); db.plan["night"] = sleep("22:00", "07:00"); run { com.riziuzi.bamboo.plan.DayPlan.reschedule(app) }; putDown(); studyTo("05:59"); same("07:00", set(), "the alarm"); studyTo("06:30"); yes(night == null) { "it rang at the old time" }; studyTo("06:59"); go("07:01"); yes(night?.ringing == true) { "no alarm" } }
    case("L-97", "Sleep is left out for tonight while the block still runs: no alarm") { studying(); openBamboo(); act("skip", "id" to "night"); same(null, set()); putDown(); studyTo("06:10"); yes(night == null) { "it rang" } }
    case("L-98", "A nap still runs at bedtime: the alarm of the morning is set as well") { phone("21:40"); plan(sleep("22:00", "06:00")); openBamboo(); act("sleep", "nap" to 1, "napm" to 40); leaveBamboo(); putDown(); go("22:01"); yes(night?.nap == true) { "no nap" }; same("night", com.riziuzi.bamboo.sleep.NightAlarm.ref(app)?.substringBefore("@")) }
    case("L-99", "Do Not Disturb of the study block goes off when the alarm rings") { studying(); yes(Quiet.on(app)) { "the block has none" }; studyTo("05:59"); yes(Quiet.on(app)) { "the block has none" }; go("06:01"); yes(night?.ringing == true); yes(!Quiet.on(app)) { "still on" } }
}

/** One soft sound that is really heard: no banner over the screen, no buzz, and nothing on the lock screen. */
private fun Day.soft(s: Phone.Shown) {
    val c = Phone.notes.channels[s.n.channel]!!
    yes(s.heard) { "it is not heard: ${s.n}" }; yes(c.sound != null) { "no sound" }; yes(!c.vibration) { "it buzzes" }
    yes(c.importance < NotificationManager.IMPORTANCE_HIGH) { "it pops up" }; same(-1, s.n.visibility, "shown on the lock screen (-1: never):")
}
