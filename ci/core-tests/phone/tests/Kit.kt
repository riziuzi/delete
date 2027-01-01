package tests

import android.content.Intent
import com.riziuzi.bamboo.core.BlockStatus
import com.riziuzi.bamboo.data.BlockRow
import com.riziuzi.bamboo.data.PlanItem
import com.riziuzi.bamboo.focus.CheckIns
import com.riziuzi.bamboo.focus.FocusEngine
import com.riziuzi.bamboo.focus.Heard
import com.riziuzi.bamboo.plan.DayPlan
import com.riziuzi.bamboo.sleep.SleepEngine
import com.riziuzi.bamboo.text.Subjects
import com.riziuzi.bamboo.text.TopicClassifier
import com.riziuzi.bamboo.text.VoiceCommands
import com.riziuzi.bamboo.ui.CheckInActivity
import com.riziuzi.bamboo.web.WebActs
import com.riziuzi.bamboo.web.WebState
import fake.Clock
import fake.MemDb
import fake.Phone
import fake.PhoneDispatcher
import fake.Queue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/** One case: its number, its area, what has to be true, and what is done. */
class Case(val id: String, val area: String, val what: String, val run: Day.() -> Unit, val asks: (Day.() -> String)? = null)
val cases = ArrayList<Case>()

class Wrong(m: String) : AssertionError(m)

/** What a case can do: set the plan, let time pass, act as the person, and look. */
class Day {
    val app get() = Phone.app
    val db get() = MemDb.dao
    private val scope = CoroutineScope(SupervisorJob() + PhoneDispatcher)
    private val zone get() = ZoneId.systemDefault()

    // ---------------------------------------------------------------- time
    fun at(day: String, time: String): Long = LocalDateTime.of(LocalDate.parse(day), LocalTime.parse(time)).atZone(zone).toInstant().toEpochMilli()

    /** A phone with Bamboo on it, some days old, at [day] [time]. The day is a Monday unless told otherwise. */
    fun phone(time: String, day: String = MON) {
        fake.Setup.fresh()
        Phone.fresh(at(day, time))
        // The page over a blocked app lies in front until the person goes somewhere else.
        Phone.onPage = { i -> if (i.target == com.riziuzi.bamboo.phone.HoldActivity::class.java) { com.riziuzi.bamboo.phone.HoldActivity.shown = true; Phone.use("com.riziuzi.bamboo") } }
        com.riziuzi.bamboo.focus.Notifications.ensureChannels(app)
        Phone.prefs.getOrPut("plan") { android.content.MapPrefs() }.edit().putBoolean("lanterns", true).putBoolean("seeded", true).apply()
        com.riziuzi.bamboo.web.Choices.setFlag(app, "onboarded", true)
        run { Subjects.seedIfNew(app); if (db.allTags().none { it.name == "Maths" }) db.putTag(com.riziuzi.bamboo.data.TagRow("maths", "Maths", 3, archived = false, sortOrder = 20, createdAtUtc = Clock.ms)) }
    }

    /** A phone on which Bamboo was just installed: nothing is set, and Bamboo is opened for the first time. */
    fun newPhone(time: String, day: String = MON) {
        fake.Setup.fresh()
        Phone.fresh(at(day, time))
        Phone.onPage = { i -> if (i.target == com.riziuzi.bamboo.phone.HoldActivity::class.java) { com.riziuzi.bamboo.phone.HoldActivity.shown = true; Phone.use("com.riziuzi.bamboo") } }
        com.riziuzi.bamboo.focus.Notifications.ensureChannels(app)
        openBamboo()
    }

    /** Goes on to the next [time] of the day. */
    fun go(time: String) {
        var t = LocalDateTime.of(Clock.date(), LocalTime.parse(time)).atZone(zone)
        if (t.toInstant().toEpochMilli() <= Clock.ms) t = t.plusDays(1)
        Queue.runTo(t.toInstant().toEpochMilli())
    }
    fun wait(minutes: Number) = Queue.runTo(Clock.ms + (minutes.toDouble() * 60_000).toLong())
    fun seconds(s: Number) = Queue.runTo(Clock.ms + (s.toDouble() * 1000).toLong())
    val clock: String get() = Clock.time().toString().take(5)

    /** Runs something of the app and everything that follows from it at once. */
    fun <T> run(f: suspend () -> T): T {
        var r: Result<T>? = null
        scope.launch { r = runCatching { f() } }
        var n = 0
        Queue.idle()
        while (r == null && n++ < 600) seconds(.1)
        return (r ?: throw Wrong("it never came back")).getOrThrow()
    }

    // ---------------------------------------------------------------- the plan
    internal fun min(t: String) = LocalTime.parse(t).let { it.hour * 60 + it.minute }
    private fun len(a: String, b: String) = Math.floorMod(min(b) - min(a) + 1440 - 1, 1440) + 1
    fun study(id: String, from: String, to: String, subject: String? = id, brk: Int = 0, days: Int = 127) = PlanItem(id, "FOCUS", min(from), len(from, to), false, 1L, subject = subject, brk = brk, days = days)
    fun sleep(from: String, to: String, days: Int = 127) = PlanItem("night", "SLEEP_WAKE", min(from), len(from, to), false, 1L, days = days)
    fun nap(from: String, to: String) = PlanItem("nap", "SLEEP_WAKE", min(from), len(from, to), true, 1L)

    /** The plan as it lies on the phone, and its alarms set. */
    fun plan(vararg l: PlanItem) { run { db.plan.clear(); l.forEach { db.putPlanItem(it) }; DayPlan.reschedule(app) } }
    fun item(id: String) = db.plan[id] ?: throw Wrong("$id is not in the plan any more")
    internal fun hm(m: Int) = "%02d:%02d".format(Math.floorMod(m, 1440) / 60, Math.floorMod(m, 1440) % 60)
    fun times(id: String) = item(id).let { "${hm(it.startMinute)}-${hm(it.startMinute + it.minutes)}" }
    fun plans() = db.plan.values.sortedBy { it.startMinute }.joinToString(" ") { "${it.id}=${hm(it.startMinute)}-${hm(it.startMinute + it.minutes)}${if (it.brk == -1) "|alone" else if (it.brk > 0) "|brk${it.brk}" else ""}" }

    // ---------------------------------------------------------------- the person
    private var acts: WebActs? = null
    /** The app wants its pages to get the true state again (something was refused). */
    var truth = false
    val toasts = ArrayList<String>()
    private fun web() = acts ?: WebActs(app, { Phone.log("gate:$it") }, { Phone.log("open:$it") }, { s -> if ("toast" in s) toasts += s; Phone.log("js:$s") }, { truth = true }).also { acts = it }

    /** What a finger on Bamboo's pages does (the same names as in the pages). */
    fun act(name: String, vararg a: Pair<String, Any?>) {
        val o = JSONObject()
        a.forEach { (k, v) -> o.put(k, when (v) { is List<*> -> JSONArray(v.map { if (it is Map<*, *>) JSONObject(it) else it }); else -> v }) }
        run { web().act(name, o) }
    }
    fun openBamboo() {
        Phone.unlock(); com.riziuzi.bamboo.ui.shown = true; Phone.use("com.riziuzi.bamboo")
        run { FocusEngine.recover(app)?.let { com.riziuzi.bamboo.focus.FocusService.start(app) }; SleepEngine.recover(app)?.let { com.riziuzi.bamboo.sleep.SleepService.start(app) }; if (!com.riziuzi.bamboo.plan.FirstDay.due(app)) DayPlan.seedIfNew(app); DayPlan.reschedule(app); com.riziuzi.bamboo.phone.Quiet.look(app); com.riziuzi.bamboo.plan.FirstDay.next(app) }
        Queue.idle()
    }
    /** The person opens another app (and leaves the page of a blocked one, if that lay there). */
    fun use(pkg: String) { com.riziuzi.bamboo.phone.HoldActivity.shown = false; com.riziuzi.bamboo.ui.shown = false; Phone.use(pkg) }
    fun leaveBamboo(to: String = "com.android.launcher") { com.riziuzi.bamboo.ui.shown = false; Phone.use(to); Queue.idle() }
    fun putDown() { com.riziuzi.bamboo.ui.shown = false; Phone.lock(); Phone.faceDown() }
    /** The phone closes Bamboo, or ([restart]) starts again. */
    fun killed() { acts = null; com.riziuzi.bamboo.ui.shown = false; Phone.kill() }
    fun restart(minutes: Number = 1) {
        acts = null; com.riziuzi.bamboo.ui.shown = false; Phone.kill(forced = true); Phone.on = false; wait(minutes); Phone.on = true; Phone.bootAt = Clock.ms
        Phone.locked = true; Phone.screenOn = false
        com.riziuzi.bamboo.sleep.BootReceiver().onReceive(app, Intent(Intent.ACTION_BOOT_COMPLETED)); Queue.idle()
    }

    // ---------------------------------------------------------------- the check-in
    /** Is a check-in waiting for its answer now? */
    val asking get() = db.act?.awaitingVoiceReply == true
    /** Waits until the check-in asks ([minutes] at most), and a few seconds more: somebody has to pick up the phone. */
    fun asked(minutes: Int = 3) { val end = Clock.ms + minutes * 60_000L; while (!asking && Clock.ms < end) seconds(1); if (!asking) throw Wrong("no check-in asks at $clock"); seconds(4) }
    fun page(name: String, since: Long = 0) = Phone.pages.filter { it.first >= since && it.second.target?.simpleName == name }

    /** The page is open and [words] are said. The same steps as in CheckInActivity.analyse and save. */
    fun say(words: String) {
        if (!asking) throw Wrong("no check-in is open at $clock")
        val a = db.act!!
        CheckIns.shownKey = CheckIns.key(a.blockId, a.sessionIndex)
        val b = db.blocks[a.blockId]!!
        val heard = understood(words, b)
        run { FocusEngine.onCheckIn(app, a.blockId, a.sessionIndex, heard); if (command == VoiceCommands.StopForToday) db.block(a.blockId)?.takeIf { it.status == BlockStatus.IN_PROGRESS.name }?.let { FocusEngine.end(app, a.blockId, com.riziuzi.bamboo.core.EndReason.STOPPED_BY_STUDENT) } }
        seconds(2)
    }
    private var command: VoiceCommands.Command? = null
    fun understood(words: String, b: BlockRow? = null): Heard {
        val subjects = run { Subjects.list(app) }
        val written = com.riziuzi.bamboo.voice.VoiceSettings.note(app, listOf(words))
        val c = TopicClassifier(subjects)
        val chosen = Subjects.chosen(app)
        val found = c.classify("$words $written").best ?: chosen?.takeIf { it in subjects }
        command = VoiceCommands.parse("$words $written", subjects).takeIf { it == VoiceCommands.StopForToday }
        return Heard.Words(written, 3000, found, null, confirmed = false)
    }
    /** A tap on the middle of the circle before anything was said. */
    fun tapCircle() = answer(Heard.Words("", 3000, com.riziuzi.bamboo.text.Subjects.chosen(app), null, confirmed = false))
    /** "Cancel the check-in". */
    fun cancelCheckIn() = answer(Heard.Cancelled)
    private fun answer(h: Heard) { if (!asking) throw Wrong("no check-in is open at $clock"); val a = db.act!!; run { FocusEngine.onCheckIn(app, a.blockId, a.sessionIndex, h) }; seconds(2) }
    /** Nobody answers: until the block has ended. */
    fun silence() { val id = db.act!!.blockId; var n = 0; while (db.blocks[id]?.status == "IN_PROGRESS" && n++ < 120) seconds(5) }
    /** The page with the explanation is open: "Agree" ([ok] false: "Not now"), then Android's own question or switch gets [then]. */
    fun agree(what: com.riziuzi.bamboo.phone.What, ok: Boolean = true, then: Boolean = true) {
        yes(Phone.pages.lastOrNull()?.second?.let { it.target?.simpleName == "AskFirstActivity" && it.getStringExtra("what") == what.name } == true) { "the page for ${what.name} is not open" }
        if (!ok) return
        com.riziuzi.bamboo.phone.AskFirst.agree(app, what)
        val q = com.riziuzi.bamboo.phone.AskFirst.question(app, what)
        if (q != null && then) Phone.denied -= q
        com.riziuzi.bamboo.phone.AskFirst.done(app, what, q == null || then)
        Queue.idle()
    }
    /** Kuro is switched on, and his page agreed to. */
    fun kuro() { act("videos", "on" to 1); agree(com.riziuzi.bamboo.phone.What.KURO); seconds(1) }
    /** The page of the check-in takes its photo, with the same steps as CheckInActivity; [face] null: the camera gives nothing. Returns whether the camera was opened. */
    fun photo(face: String? = "yes"): Boolean {
        val a = db.act!!; val p = com.riziuzi.bamboo.desk.CheckPhoto
        if (!p.begin(app, a.blockId, a.sessionIndex)) return false
        Phone.log("camera")
        if (face == null) p.failed(a.blockId, a.sessionIndex, "test") else run { p.taken(app, a.blockId, a.sessionIndex, minOf(a.sessionEndsAtUtc, Clock.ms), face, android.graphics.Bitmap(), null) }
        return true
    }
    /** "Continue" (the notification, the widget, or Home). */
    fun goOn() = run { com.riziuzi.bamboo.focus.GoOn.go(app) }

    // ---------------------------------------------------------------- looking
    val running: BlockRow? get() = db.blocks.values.firstOrNull { it.status == "IN_PROGRESS" }
    fun runOf(id: String) = db.blocks.values.filter { (it.planRef ?: it.queueId)?.substringBefore("@") == id }.maxByOrNull { it.startedAtUtc }
    val night get() = SleepEngine.state(app)
    fun notes(since: Long = 0L) = Phone.shown.filter { it.at >= since }.map { it.n }
    fun alarmAt(): String? = night?.wakeAtUtc?.let { java.time.Instant.ofEpochMilli(it).atZone(zone).toLocalTime().toString().take(5) }
    fun nextAlarm(): String? = Phone.alarms.nextAlarmClock?.triggerTime?.let { java.time.Instant.ofEpochMilli(it).atZone(zone).toLocalTime().toString().take(5) }
    fun state() = JSONObject(com.riziuzi.bamboo.web.Json.of(run { WebState.read(app) }))

    fun yes(b: Boolean, m: () -> String = { "" }) { if (!b) throw Wrong("$clock: ${m()}") }
    fun same(want: Any?, got: Any?, m: String = "") { if (want != got) throw Wrong("$clock: $m expected <$want> but was <$got>") }
    fun note(s: String) { Phone.log("test:$s") }

    companion object { const val MON = "2026-12-28"; const val TUE = "2026-12-29"; const val WED = "2026-12-30"; const val SUN = "2027-01-03"; const val SAT = "2027-01-02" }
}

fun area(name: String, f: Group.() -> Unit) = Group(name).f()
class Group(private val name: String) { fun case(id: String, what: String, run: Day.() -> Unit) { require(cases.none { it.id == id }) { id }; cases += Case(id, name, what, run) }
    /** Not right or wrong: what happens today is written down, and it is for the owner of the app to say what it should be. */
    /**
     * A rule of build 90 that a later decision replaces ([by]). It still runs, and the list says whether the app does it the old
     * way, but it is never wrong: it must not hold back the new way. When the new way is built, a case of its own takes its place.
     */
    fun old(id: String, what: String, by: String, run: Day.() -> Unit) = ask(id, "Until now: $what Replaced: $by") { try { run(); "Still the old way." } catch (e: Wrong) { "No longer the old way." } }
    fun ask(id: String, what: String, run: Day.() -> String) { require(cases.none { it.id == id }) { id }; cases += Case(id, name, what, {}, run) }
}
