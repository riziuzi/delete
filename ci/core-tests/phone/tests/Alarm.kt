package tests

import com.riziuzi.bamboo.sleep.AlarmGuard
import com.riziuzi.bamboo.sleep.SleepEngine
import com.riziuzi.bamboo.sleep.SleepService
import com.riziuzi.bamboo.sleep.Sounds
import fake.Phone

private val bird get() = Sounds.now
private fun Day.toMorning(f: Day.() -> Unit = {}) { phone("20:00"); plan(sleep("22:00", "06:00")); f(); Phone.lock(); go("22:06"); putDown() }
/** The person does all push-ups on the page. */
private fun Day.pushups() { SleepService.firstRep(app); seconds(20); SleepService.done(app); seconds(3) }
private fun Day.gates(since: Long) = page("PushupGateActivity", since).size

/** The wake-up alarm with every setting that Bamboo has for it. */
fun alarmCases() = area("Wake-up alarm") {
    case("A-01", "The alarm rings at its minute, opens its page over the lock screen, and lights the screen") { toMorning(); go("05:59"); same("off", if (bird == "alarm") "alarm" else "off"); go("06:00"); seconds(2); same("alarm", bird); yes(gates(at(Day.TUE, "06:00")) > 0) { "no page" }; yes(Phone.screenOn) }
    case("A-02", "The alarm of the phone shows in the status bar in the evening (Android's own alarm clock)") { toMorning(); same("06:00", nextAlarm()) }
    case("A-03", "The alarm is made loud: at least 70 % of the alarm volume, whatever it was, and after it the old volume is back") {
        toMorning(); Phone.audio.setStreamVolume(4, 2, 0); go("06:00"); seconds(3); yes(Phone.audio.getStreamVolume(4) >= 11) { "volume ${Phone.audio.getStreamVolume(4)} of 16" }; pushups(); wait(1); same(2, Phone.audio.getStreamVolume(4), "afterwards")
    }
    case("A-04", "A volume that is louder than 70 % is left alone") { toMorning(); Phone.audio.setStreamVolume(4, 15, 0); go("06:00"); seconds(3); same(15, Phone.audio.getStreamVolume(4)) }
    // ------------------------------------------------------------ music before
    case("A-10", "The soft music begins before the alarm, not at it, and the alarm stays at its own minute (their rule)") {
        toMorning(); val s = night!!; yes(s.softAtUtc in (s.wakeAtUtc - 60 * 60_000L)..(s.wakeAtUtc - 60_000L)) { "music at ${java.time.Instant.ofEpochMilli(s.softAtUtc)}" }; fake.Queue.runTo(s.softAtUtc + 2_000); yes(night!!.soft) { "no music" }; same("off", if (bird == "alarm") "alarm" else "off"); go("06:00"); seconds(2); same("alarm", bird)
    }
    case("A-11", "The music is switched off: only the alarm") { toMorning { act("set", "k" to "softset", "v" to "off") }; same(0L, night!!.softAtUtc); go("06:00"); seconds(2); same("alarm", bird) }
    case("A-12", "The music is switched off while the night runs: it counts at once") { toMorning(); act("set", "k" to "softset", "v" to "off"); same(0L, night!!.softAtUtc) }
    case("A-13", "A volume of the music that was set by hand stays: 1, 4 and 8") { for (v in listOf(1, 4, 8)) { toMorning { act("softvol", "v" to v) }; same(v, night!!.loud, "chosen $v") } }
    case("A-14", "'Softer' in the music: the alarm stays where it is") { toMorning(); val s = night!!; fake.Queue.runTo(s.softAtUtc + 5_000); SleepService.softer(app); seconds(1); same(s.wakeAtUtc, night!!.wakeAtUtc); go("06:00"); seconds(2); same("alarm", bird) }
    case("A-15", "'I am up' in the music: the push-ups begin at once, quietly, and the alarm does not come a second time") { toMorning(); val s = night!!; fake.Queue.runTo(s.softAtUtc + 5_000); SleepService.up(app); seconds(2); yes(night!!.ringing); same("whisper", bird); pushups(); go("06:05"); yes(night == null); same("off", bird) }
    case("A-16", "The person takes the phone while the music plays: its page opens, and nothing is counted as a pick-up") { toMorning(); val s = night!!; fake.Queue.runTo(s.softAtUtc + 60_000); val t = fake.Clock.ms; Phone.unlock(); seconds(5); yes(page("SoftWakeActivity", t).isNotEmpty()) { "no page" }; same(0, db.blocks[s.blockId]!!.lockBreachCount) }
    // ------------------------------------------------------------ push-ups
    case("A-20", "The number of push-ups from 0 to 100 is kept as chosen") { for (n in listOf(0, 1, 5, 10, 25, 50, 100)) { toMorning { act("set", "k" to "push", "v" to n) }; same(n, SleepEngine.pushups(app), "chosen $n") } }
    case("A-21", "A number out of range is brought back into it: -3 becomes 0, 250 becomes 100") { phone("20:00"); act("set", "k" to "push", "v" to -3); same(0, com.riziuzi.bamboo.sleep.WakePushups.now(app)); act("set", "k" to "push", "v" to 250); same(100, com.riziuzi.bamboo.sleep.WakePushups.now(app)) }
    case("A-22", "The number is changed in the night: it counts this morning") { toMorning(); act("set", "k" to "push", "v" to 3); same(3, SleepEngine.pushups(app)) }
    case("A-23", "The alarm falls silent with the first push-up, and the night is over after the last one") { toMorning(); go("06:00"); seconds(5); SleepService.firstRep(app); seconds(1); same("off", bird); yes(night != null); SleepService.done(app); seconds(3); yes(night == null); same("PUSHUPS_DONE", db.blocks.values.first().endReason) }
    case("A-24", "A face in the camera makes it quieter, and it grows again when the face is gone") { toMorning(); go("06:00"); seconds(5); SleepService.faceSeen(app); seconds(1); same("whisper", bird); SleepService.faceGone(app); seconds(1); same("alarm", bird) }
    case("A-25", "The photo switch is kept") { phone("20:00"); act("set", "k" to "photo", "v" to 1); yes(com.riziuzi.bamboo.sleep.MorningPhoto.on(app)); act("set", "k" to "photo", "v" to 0); yes(!com.riziuzi.bamboo.sleep.MorningPhoto.on(app)) }
    // ------------------------------------------------------------ not yet
    case("A-30", "A pause of the alarm, three times: silent, and afterwards it is at least as loud as before and goes on growing; also when a face or the bubbles had made it quieter, and when the phone closed Bamboo") {
        for (before in listOf("nothing", "a face", "bubbles", "closed by the phone")) {
            toMorning(); go("06:00"); seconds(40); val first = Sounds.heard()
            when (before) { "a face" -> SleepService.faceSeen(app); "bubbles" -> SleepService.level(app, .3f, 0); "closed by the phone" -> { val v = Sounds.heard(); killed(); seconds(45); yes(Sounds.heard() >= v) { "after the restart ${Sounds.heard()}, before it $v" } } }
            seconds(5); var last = first
            repeat(3) { n ->
                if (n == 0) SleepService.quiet(app) else SleepService.notYet(app, SleepEngine.notYet(app)); seconds(2); same("quiet", bird, before); val end = fake.Clock.ms + 8 * 60_000L; while (bird == "quiet" && fake.Clock.ms < end) seconds(1)
                same("alarm", bird, before); seconds(1); val v = Sounds.heard(); yes(v >= last - .001f) { "$before, pause ${n + 1}: $v after it, $last before" }; seconds(30); yes(Sounds.heard() >= minOf(1f, v)) { "it does not grow" }; last = Sounds.heard()
            }
            yes(last > .95f) { "$before: only $last at the end" }
        }
    }
    case("A-31", "'Not yet' gives a little less each time, and 25 minutes in all at the most") {
        toMorning(); go("06:00"); seconds(5); val l = ArrayList<Double>(); while (l.size < 40) { val m = SleepEngine.notYet(app); if (m <= 0) break; l += m; SleepService.notYet(app, m); seconds(m * 60 + 3) }
        yes(l.zipWithNext().all { (a, b) -> b <= a + 1e-9 }) { "$l" }; yes(l.sum() <= 25.01) { "${l.sum()} minutes" }; same("alarm", bird)
    }
    case("A-32", "The bubble game makes it silent for a minute; without a push-up it rings again, as loud as before and growing: three times, and after a pause in between") {
        toMorning(); go("06:00"); seconds(45); var last = Sounds.heard()
        repeat(3) { n ->
            SleepService.level(app, .5f, 0); seconds(2); yes(Sounds.heard() < last) { "round ${n + 1}: bubbles burst and it is not quieter" }
            SleepService.level(app, 0f, 60_000); seconds(2); same("silent", bird, "round ${n + 1}"); seconds(70); same("alarm", bird, "round ${n + 1}")
            val v = Sounds.heard(); yes(v >= last) { "round ${n + 1}: $v after it, $last before" }; seconds(20); yes(Sounds.heard() >= minOf(1f, v)) { "round ${n + 1}: it does not grow" }; last = Sounds.heard()
            if (n == 1) { SleepService.quiet(app); seconds(2); same("quiet", bird); val end = fake.Clock.ms + 8 * 60_000L; while (bird == "quiet" && fake.Clock.ms < end) seconds(1); seconds(1); yes(Sounds.heard() >= last - .001f) { "after the pause: ${Sounds.heard()}, $last before" } }
        }
        yes(last > .95f) { "only $last at the end" }
    }
    // ------------------------------------------------------------ getting around it
    case("A-40", "The page of the alarm is left with Home: a note counts down 15 seconds, and then the page is back (their rule)") { toMorning(); go("06:00"); seconds(5); val t = fake.Clock.ms; AlarmGuard.gateShown = false; use("com.android.launcher"); SleepService.away(app); seconds(2); yes(notes(t).any { "back in" in it.title }) { "${notes(t).map { it.title }}" }; seconds(16); yes(gates(t + 10_000) > 0) { "it did not come back" }; same("alarm", bird) }
    case("A-41", "The phone closes Bamboo while it rings: within half a minute it rings again") { toMorning(); go("06:00"); seconds(12); killed(); Sounds.now = "off"; seconds(30); same("alarm", bird) }
    case("A-42", "The phone closes Bamboo in the night: the alarm still rings") { toMorning(); go("02:00"); killed(); go("06:00"); seconds(3); same("alarm", bird) }
    case("A-43", "The phone restarts in the night: the alarm still rings, and the night is one night") { toMorning(); go("02:00"); restart(3); go("06:00"); seconds(3); same("alarm", bird); same(1, db.blocks.size) }
    case("A-44", "The phone was off at the alarm time and is on again 20 minutes later: it rings then") { toMorning(); go("05:50"); restart(30); seconds(10); same("alarm", bird) }
    case("A-45", "The phone was off until noon: it does not ring at noon, and a note says why there was no alarm") { toMorning(); go("05:50"); val t = fake.Clock.ms; restart(370); wait(1); yes(bird != "alarm") { "it rings at noon" }; yes(notes(t).isNotEmpty()) { "nothing is said" } }
    // ------------------------------------------------------------ mornings without
    case("A-50", "A single morning without an alarm: no sound, the night ends by itself, and the morning after rings") {
        toMorning { act("nights", "off" to listOf(Day.TUE)) }; go("06:01"); same("off", if (bird == "alarm") "alarm" else "off"); yes(night == null) { "the night still runs" }; go("22:01"); go("06:00"); seconds(2); same("alarm", bird, "the next morning")
    }
    case("A-51", "Never on Sundays: Sunday stays silent, Monday rings") { phone("20:00", Day.SAT); plan(sleep("22:00", "06:00")); act("nights", "week" to listOf(7)); go("22:06"); go("06:01"); yes(bird != "alarm") { "it rang on Sunday" }; go("22:01"); go("06:00"); seconds(2); same("alarm", bird, "Monday") }
    case("A-52", "Never on Sundays, except this one: it rings") { phone("20:00", Day.SAT); plan(sleep("22:00", "06:00")); act("nights", "week" to listOf(7), "ring" to listOf(Day.SUN)); go("22:06"); go("06:00"); seconds(2); same("alarm", bird) }
    case("A-53", "Away until further notice: no morning rings; back again: the next one does") { toMorning { act("nights", "open" to 1) }; go("06:01"); yes(bird != "alarm"); go("22:06"); act("nights", "open" to 0); go("06:00"); seconds(2); same("alarm", bird) }
    case("A-54", "Changed in the middle of the night: 'no alarm tomorrow' counts at once") { toMorning(); act("nights", "off" to listOf(Day.TUE)); go("06:01"); yes(bird != "alarm") { "it rang" } }
    case("A-55", "A morning without an alarm shows none in the phone's status bar") { toMorning { act("nights", "off" to listOf(Day.TUE)) }; yes(nextAlarm() != "06:00") { "the phone shows ${nextAlarm()}" } }
    // ------------------------------------------------------------ changes of the time
    case("A-60", "The wake-up time is changed in the evening before the night: the new one rings") { phone("20:00"); plan(sleep("22:00", "06:00")); act("set", "k" to "wake", "v" to 330); go("22:01"); same("05:30", alarmAt()) }
    case("A-62", "A sleep that is started by hand rings at the time chosen on its page") { phone("23:00"); plan(); openBamboo(); act("sleep", "nap" to 0, "wake" to 405); seconds(2); same("06:45", alarmAt()); go("06:45"); seconds(2); same("alarm", bird) }
    case("A-63", "A nap: 20 minutes, without music, and the alarm after it") { phone("14:00"); plan(); openBamboo(); act("sleep", "nap" to 1, "napm" to 20); seconds(2); same("14:20", alarmAt()); same(0L, night!!.softAtUtc); go("14:20"); seconds(2); same("alarm", bird) }
    // ------------------------------------------------------------ what the phone allows
    case("A-70", "'Alarms and reminders' is not allowed: Bamboo says so in the evening, and the alarm still comes") { toMorning { Phone.exactAlarms = false }; yes(notes().any { "Alarms are not allowed" in it.text }) { "${notes().map { it.text }}" }; go("06:15"); same("alarm", bird) }
    case("A-71", "Do Not Disturb with total silence: Bamboo says in the evening that the alarm makes no sound") { toMorning { Phone.dndByHand = android.app.NotificationManager.INTERRUPTION_FILTER_NONE }; yes(notes().any { "Do Not Disturb is on" in it.text }) { "${notes().map { it.text }}" } }
    case("A-72", "Notifications are off: the alarm still rings") { toMorning { Phone.notesAllowed = false }; go("06:00"); seconds(2); same("alarm", bird) }
    case("A-73", "'Display over other apps' is off: over the lock screen the page still opens") { toMorning { Phone.overlay = false }; go("06:00"); seconds(2); same("alarm", bird); yes(gates(at(Day.TUE, "06:00")) > 0) { "no page" } }
}
