package tests

import com.riziuzi.bamboo.focus.FocusEngine
import com.riziuzi.bamboo.rest.Rest
import com.riziuzi.bamboo.sleep.SleepEngine
import com.riziuzi.bamboo.sleep.SleepService
import com.riziuzi.bamboo.web.Choices
import fake.Clock
import fake.Phone

/** Did anything the person could notice (sound, buzz, or a page) ask to put the phone down, between two moments? */
private fun Day.warned(from: Long, to: Long = Clock.ms): Boolean =
    Phone.shown.any { it.at in from..to && Phone.noticed(it.n) && (it.n.title + it.n.text).let { s -> "phone" in s.lowercase() || "sleep" in s.lowercase() } } ||
        Phone.pages.any { it.first in from..to && it.second.target?.simpleName !in setOf("CheckInActivity", "PushupGateActivity", "HoldActivity") }

fun sleepCases() = area("Sleep") {
    case("L-01", "A planned night begins at its time by itself, with its alarm, and rings in the morning") {
        phone("20:00"); plan(sleep("22:00", "06:00")); putDown(); go("22:01")
        yes(night != null) { "no night runs" }; same("06:00", alarmAt())
        go("06:01"); yes(night?.ringing == true) { "it does not ring" }
    }
    case("L-02", "Five minutes before bedtime a note says so, and it can be heard or felt") {
        phone("20:00"); plan(sleep("22:00", "06:00")); putDown(); go("21:56")
        val n = notes().firstOrNull { "Sleep in 5 minutes" in it.title } ?: throw Wrong("no note at 21:55. Shown: ${notes()}")
        yes(Phone.noticed(n)) { "the note is silent: $n" }
    }
    case("L-03", "The first five minutes of a night are for putting the phone down: nothing is counted yet") {
        phone("21:50"); plan(sleep("22:00", "06:00")); Phone.unlock(); go("22:03")
        same(0, running!!.lockBreachCount, "pick-ups")
    }
    case("L-04", "After these five minutes each pick-up is counted, without any sound (their choice of round 16)") {
        phone("21:50"); plan(sleep("22:00", "06:00")); putDown(); go("22:30")
        Phone.unlock(); seconds(40); Phone.lock(); go("23:30"); Phone.unlock(); seconds(40); Phone.lock()
        same(2, running!!.lockBreachCount, "pick-ups")
        yes(Phone.said("sound:").isEmpty()) { "a sound was played: ${Phone.said("sound:")}" }
    }
    // ------------------------------------------------------------ 28 Dec 2026, 10:04 pm: "why is there no warning or sound"
    case("L-10", "Bedtime comes while the phone is in the hand (home screen, Bamboo, or any app that is not blocked): something asks to put it down") {
        phone("21:00"); plan(sleep("21:35", "04:05")); Phone.unlock(); use("com.android.launcher"); go("21:35"); val t = Clock.ms; go("22:05")
        yes(night != null) { "no night runs" }
        yes(warned(t)) { "the night began at 21:35 and until 22:05 there was only: ${notes(t).map { it.toString() }}" }
    }
    case("L-11", "The phone stays in the hand after the five quiet minutes: it is said once more") {
        phone("21:00"); plan(sleep("21:35", "04:05")); Phone.unlock(); use("com.android.launcher"); go("21:41"); val t = Clock.ms - 60_000; go("22:05")
        yes(warned(t)) { "nothing after 21:40, while pick-ups counted: ${running?.lockBreachCount}" }
    }
    case("L-12", "The reminder before bedtime also comes while Bamboo itself is open") {
        phone("21:00"); plan(sleep("21:35", "04:05")); openBamboo(); go("21:34")
        yes(notes().any { "Sleep in" in it.title }) { "Bamboo was open at 21:30, and the reminder did not come at all" }
    }
    case("L-13", "The reminder before bedtime also comes when the widget is on the home screen") {
        phone("21:00"); Phone.widget = true; Choices.set(app, "nboth", true); plan(sleep("21:35", "04:05")); putDown(); go("21:34")
        yes(notes().any { "Sleep in" in it.title }) { "with 'Also when you use the widget' on, no reminder came" }
    }
    case("L-14", "The pencil of Schedule stays open over bedtime: the night begins all the same, with its alarm") {
        phone("21:00"); plan(sleep("21:35", "04:05")); openBamboo(); act("edit", "on" to 1); go("22:05")
        yes(night != null) { "22:05, the pencil still open: no night runs, and no alarm is set for 04:05 (next alarm: ${nextAlarm()})" }
    }
    case("L-15", "Bedtime is moved with the pencil to a time that has just passed, and the pencil is left open: the night begins") {
        phone("21:40"); plan(sleep("23:00", "05:30")); openBamboo(); act("edit", "on" to 1)
        act("time", "id" to "night", "a" to 21 * 60 + 35, "b" to 28 * 60 + 5); leaveBamboo(); go("22:30")
        yes(night != null) { "no night runs, next alarm ${nextAlarm()}" }
    }
    case("L-16", "The pencil is open and the phone closes Bamboo: the night still begins, and the alarm still rings") {
        phone("21:40"); plan(sleep("23:00", "05:30")); openBamboo(); act("edit", "on" to 1)
        act("time", "id" to "night", "a" to 21 * 60 + 35, "b" to 28 * 60 + 5); killed(); Phone.lock(); go("04:06")
        yes(night?.ringing == true) { "04:06: it does not ring. Night: $night" }
    }
    case("L-17", "Bedtime is moved with the pencil to a time that has passed, then Done: the night begins within a few minutes after Bamboo is left") {
        phone("21:40"); plan(sleep("23:00", "05:30")); openBamboo(); act("edit", "on" to 1)
        act("time", "id" to "night", "a" to 21 * 60 + 35, "b" to 28 * 60 + 5); act("edit", "on" to 0, "only" to "every"); leaveBamboo(); wait(5)
        yes(night != null) { "no night runs" }; same("04:05", alarmAt())
    }
    case("L-18", "The same, but Bamboo stays open: the night does not cover the page in the middle of a word, and it begins once Bamboo is left") {
        phone("21:40"); plan(sleep("23:00", "05:30")); openBamboo(); act("time", "id" to "night", "a" to 21 * 60 + 25, "b" to 28 * 60 + 5); go("22:20")
        yes(night == null) { "it covered the page" }; leaveBamboo(); wait(3)
        yes(night != null) { "Bamboo was left at 22:20 and no night runs at $clock" }
    }
    case("L-19", "A night that begins late says so with something to hear or feel") {
        phone("21:40"); plan(sleep("23:00", "05:30")); openBamboo(); act("time", "id" to "night", "a" to 21 * 60 + 25, "b" to 28 * 60 + 5); leaveBamboo(); val t = Clock.ms; go("22:20")
        yes(night != null) { "no night" }; yes(warned(t)) { "it began at ${Phone.said("Asleep until").firstOrNull()} without any sign: ${notes(t).map { it.toString() }}" }
    }
    // ------------------------------------------------------------ the rest of the night
    case("L-20", "Good night by hand, two hours early: the planned night does not begin a second time") {
        phone("20:30"); plan(sleep("22:00", "06:00")); openBamboo(); act("sleep", "nap" to 0, "wake" to 360); same("06:00", alarmAt()); putDown(); go("22:10")
        same(1, db.blocks.size, "nights"); go("06:01"); yes(night?.ringing == true) { "no alarm" }
    }
    case("L-21", "Ended by hand in the night: a note says that the alarm is off, with the way back, and the way back works") {
        phone("21:50"); plan(sleep("22:00", "06:00")); putDown(); go("22:30"); val t = Clock.ms; SleepService.stop(app); seconds(5)
        yes(night == null) { "still asleep" }
        val n = notes(t).firstOrNull { "alarm" in (it.title + it.text).lowercase() } ?: throw Wrong("nothing says that the alarm is gone: ${notes(t)}")
        yes(Phone.noticed(n)) { "silent: $n" }; n.actions.firstOrNull { it.second != null }?.second?.send() ?: throw Wrong("no button on $n"); seconds(5)
        same("06:00", alarmAt(), "after the button")
    }
    case("L-22", "Ended by hand in the night: it does not begin again by itself") {
        phone("21:50"); plan(sleep("22:00", "06:00")); putDown(); go("22:30"); SleepService.stop(app); go("23:30"); yes(night == null) { "it began again" }
    }
    case("L-23", "Still awake with little of the night left: one note asks whether the alarm shall be later, once") {
        phone("21:50"); plan(sleep("22:00", "06:00")); Phone.unlock(); go("01:30")
        same(1, notes().count { "delay the alarm" in it.title }, "notes ${notes()}: ")
    }
    case("L-24", "Somebody who slept for an hour and only looks at the time is not asked") {
        phone("21:50"); plan(sleep("22:00", "06:00")); putDown(); go("02:00"); Phone.unlock(); seconds(30); Phone.lock(); go("03:00"); Phone.unlock(); seconds(30)
        yes(notes().none { "delay the alarm" in it.title }) { "it asked: ${notes()}" }
    }
    case("L-25", "The alarm is moved two hours later for this morning only; the block that would lie in it is skipped today; tomorrow all is as before") {
        phone("21:50"); plan(sleep("22:00", "06:00"), study("Maths", "06:30", "07:30")); putDown(); go("01:30")
        run { SleepEngine.later(app, night!!.wakeAtUtc + 2 * 3_600_000L) }; SleepService.later(app); seconds(2); same("08:00", alarmAt())
        go("06:35"); yes(running?.blockType == "SLEEP_WAKE") { "Maths began" }; go("08:01"); yes(night?.ringing == true) { "no alarm at 8" }
        SleepService.firstRep(app); SleepService.done(app); seconds(5); go("22:01"); same("06:00", alarmAt(), "the next night")
    }
    case("L-26", "The battery will not last until the alarm: the note of the night says so") {
        phone("21:30"); Phone.battery = 3; plan(sleep("21:35", "04:05")); putDown(); go("21:45")
        val s = notes().joinToString { it.title + " " + it.text }.lowercase(); yes("charg" in s || "battery" in s) { "3 % at bedtime, and the notes say only: $s" }
    }
    case("L-27", "The battery warning can be noticed (at 3 % the alarm will never ring)") {
        phone("21:30"); Phone.battery = 3; plan(sleep("21:35", "04:05")); putDown(); go("21:45")
        yes(Phone.shown.any { ("charg" in it.n.toString().lowercase() || "battery" in it.n.toString().lowercase()) && Phone.noticed(it.n) }) { "only silent notes: ${notes()}" }
    }
    case("L-28", "A nap ends with the alarm, and the plan goes on") {
        phone("13:55"); plan(nap("14:00", "14:30"), sleep("22:00", "06:00")); putDown(); go("14:31"); yes(night?.ringing == true) { "no alarm" }
        SleepService.firstRep(app); SleepService.done(app); seconds(5); yes(night == null); go("22:01"); same("06:00", alarmAt())
    }
    case("L-29", "An alarm nobody answers stops after twenty minutes, and the night counts as not finished (today's rule; A1 of the review is still open)") {
        phone("21:50"); plan(sleep("22:00", "06:00")); putDown(); go("06:19"); yes(night?.ringing == true) { "it stopped too early" }; go("06:22"); yes(night == null) { "it rings for ever" }
        same("ALARM_TIMEOUT", db.blocks.values.last().endReason)
    }
    case("L-30", "Up with the push-ups: the night is finished, and the next night begins in the evening") {
        phone("21:50"); plan(sleep("22:00", "06:00")); putDown(); go("06:01"); SleepService.firstRep(app); SleepService.done(app); seconds(5)
        same("COMPLETED", db.blocks.values.last().status); go("22:01"); yes(night != null) { "no second night" }
    }
    case("L-31", "Past midnight: a night from 1 am to 8 am belongs to the right morning") {
        phone("22:00"); plan(sleep("01:00", "08:00")); putDown(); go("01:01"); yes(night != null) { "no night at 1 am" }; same("08:00", alarmAt()); go("08:01"); yes(night?.ringing == true)
    }
    case("L-32", "A night only on weekdays: on Saturday evening nothing begins") {
        phone("20:00", day = Day.SAT); plan(sleep("22:00", "06:00", days = 31)); putDown(); go("22:30"); yes(night == null) { "it began on a Saturday" }
    }
    case("L-33", "Blocked apps stay blocked in the night, and are open again when the alarm rings") {
        phone("21:50"); plan(sleep("22:00", "06:00")); putDown(); go("22:30"); Phone.unlock(); use("com.instagram.android"); seconds(10)
        same(1, page("HoldActivity").size, "covers"); go("06:00"); val t = Clock.ms; seconds(5); use("com.android.launcher"); seconds(10); same(0, page("HoldActivity", t).size, "covers while it rings")
    }
    case("L-34", "'Block apps at night' switched off: nothing is covered") {
        phone("21:50"); Choices.set(app, "blocksleep", false); plan(sleep("22:00", "06:00")); putDown(); go("22:30"); Phone.unlock(); use("com.instagram.android"); seconds(10); same(0, page("HoldActivity").size)
    }
    case("L-35", "The app is switched off with the widget: the night keeps its alarm (their setting: 'Stop the alarm when the app is off' is off)") {
        phone("20:00"); plan(sleep("22:00", "06:00")); run { Rest.on(app); Rest.off(app, Rest.nextMorning(Clock.ms)) }; putDown(); go("06:01"); yes(night?.ringing == true) { "no alarm: ${Rest.resting(app)}" }
    }
    case("L-36", "The app is off and 'Stop the alarm when the app is off' is on: no alarm") {
        phone("20:00"); Choices.set(app, "offalarm", true); plan(sleep("22:00", "06:00")); run { Rest.off(app, Rest.nextMorning(Clock.ms)) }; putDown(); go("06:01"); yes(night?.ringing != true) { "it rings" }
    }
    case("L-37", "A new phone: before the last of the first screens nothing rings and nothing starts; from then on the plan is real, also with exactly the times of the old example") {
        newPhone("18:00"); same(0, db.plan.size); putDown(); go("23:30"); yes(night == null && running == null && nextAlarm() == null) { "something began" }
        for ((w, s, b) in listOf(Triple("06:30", "09:00", "22:30"), Triple("07:00", "19:00", "23:00"))) { newPhone("18:00"); firstDay(wake = w, study = s, bed = b); same(false, Phone.prefs["plan"]?.getBoolean("example", false)); putDown(); go(w); seconds(5); yes(night?.ringing == true) { "no alarm at $w" } }
    }
}
