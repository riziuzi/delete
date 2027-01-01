package com.riziuzi.bamboo.web

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import com.riziuzi.bamboo.core.BlockType
import com.riziuzi.bamboo.core.Ids
import com.riziuzi.bamboo.core.Rules
import com.riziuzi.bamboo.data.BambooDb
import com.riziuzi.bamboo.data.PlanItem
import com.riziuzi.bamboo.desk.CheckPhoto
import com.riziuzi.bamboo.phone.AskFirst
import com.riziuzi.bamboo.phone.KuroWatch
import com.riziuzi.bamboo.phone.What
import com.riziuzi.bamboo.focus.Attendance
import com.riziuzi.bamboo.focus.CheckIns
import com.riziuzi.bamboo.focus.FocusEngine
import com.riziuzi.bamboo.focus.FocusService
import com.riziuzi.bamboo.focus.BeginSound
import com.riziuzi.bamboo.focus.Gap
import com.riziuzi.bamboo.focus.GoOn
import com.riziuzi.bamboo.focus.Help
import com.riziuzi.bamboo.focus.HelpRule
import com.riziuzi.bamboo.focus.WhyBroke
import com.riziuzi.bamboo.morning.Morning
import com.riziuzi.bamboo.morning.NightsOff
import com.riziuzi.bamboo.morning.Place
import com.riziuzi.bamboo.morning.SoftSet
import com.riziuzi.bamboo.morning.SoftTaste
import com.riziuzi.bamboo.morning.Trial
import com.riziuzi.bamboo.notify.Notes
import com.riziuzi.bamboo.phone.KuroOverlay
import com.riziuzi.bamboo.phone.VideoTestActivity
import com.riziuzi.bamboo.phone.Videos
import com.riziuzi.bamboo.rest.NextWidget
import com.riziuzi.bamboo.rest.OnActivity
import com.riziuzi.bamboo.rest.Rest
import com.riziuzi.bamboo.phone.AppGuard
import com.riziuzi.bamboo.phone.HoldActivity
import com.riziuzi.bamboo.plan.DayPlan
import com.riziuzi.bamboo.plan.FirstDay
import com.riziuzi.bamboo.plan.OneDay
import com.riziuzi.bamboo.plan.Sessions
import com.riziuzi.bamboo.sleep.AlarmPreview
import com.riziuzi.bamboo.sleep.AlarmSounds
import com.riziuzi.bamboo.sleep.MorningPhoto
import com.riziuzi.bamboo.sleep.SleepEngine
import com.riziuzi.bamboo.sleep.SleepService
import com.riziuzi.bamboo.sleep.TestAlarm
import com.riziuzi.bamboo.sleep.WakePushups
import com.riziuzi.bamboo.text.SameName
import com.riziuzi.bamboo.text.Subjects
import com.riziuzi.bamboo.ui.AppLook
import com.riziuzi.bamboo.ui.Backdrop
import com.riziuzi.bamboo.ui.CheckInActivity
import com.riziuzi.bamboo.ui.GatePurpose
import com.riziuzi.bamboo.ui.PushupGateActivity
import com.riziuzi.bamboo.ui.SleepPlan
import com.riziuzi.bamboo.ui.UiSounds
import com.riziuzi.bamboo.ui.gateReady
import com.riziuzi.bamboo.ui.home.Ambience
import com.riziuzi.bamboo.ui.home.HomeSettings
import com.riziuzi.bamboo.ui.plants.PlantShop
import com.riziuzi.bamboo.voice.VoiceLog
import com.riziuzi.bamboo.world.Book
import com.riziuzi.bamboo.world.ClimateSeen
import org.json.JSONObject
import kotlinx.coroutines.flow.first
import java.time.LocalDate

/** A page of the phone's own that the screens can ask for, drawn over them. */
sealed interface Over {
    data object Tags : Over
    data class Plan(val id: String) : Over
    data class Gate(val purpose: GatePurpose, val then: Then) : Over
    /** What the gate was opened for. */
    sealed interface Then {
        data class Focus(val id: String, val min: Int) : Then
        data class Sleep(val plan: SleepPlan) : Then
        /** The ten minutes to come back with ([com.riziuzi.bamboo.focus.Back]). */
        data object Ten : Then
        data object Onboarding : Then
        data object Look : Then
    }
}

/** What the screens do: every action they send lands here and changes the phone's own data. */
internal class WebActs(
    private val ctx: Context,
    /** Shows a page of the phone's own. */
    private val over: (Over) -> Unit,
    /** Opens one of the older screens, by name. */
    private val go: (String) -> Unit,
    /** Runs a line in the screens (for example APP.go). */
    private val js: (String) -> Unit,
    /** Sends the true state again, also when it did not change (the screens had moved something that was refused). */
    private val truth: () -> Unit = {},
    private val sounds: Sfx? = null,
) {
    private val dao get() = BambooDb.get(ctx).dao()
    private val ui = ctx.getSharedPreferences("ui", Context.MODE_PRIVATE)
    private var lastStart = 0L

    /** What changes the plan: outside the pencil of Schedule it counts for every day, also while today is different. */
    private val planned = setOf("move", "resize", "time", "lay", "days", "ungroup", "join", "sname", "retag", "replant", "add", "remove", "restore", "comeback", "set", "best", "firstplan")

    suspend fun act(name: String, arg: JSONObject) {
        val a = named(arg)
        if (name !in planned) return did(name, a)
        locked(name, a)?.let { say(it); truth(); return }
        val was = night()
        OneDay.always(ctx) { did(name, a) }
        // A night that was ended by hand has a new time, or is back in the plan: the sleep is turned on again.
        if (night().let { it != null && it != was }) { DayPlan.nightAgain(ctx); DayPlan.reschedule(ctx) }
    }

    /**
     * What runs cannot be changed, moved or deleted: first it is stopped. The distance of its check-ins may be, because it
     * counts from the next block on. Null: nothing that runs is touched.
     */
    private suspend fun locked(name: String, a: JSONObject): String? {
        val b = dao.runningBlock() ?: return null
        val sleep = b.blockType == BlockType.SLEEP_WAKE.name
        val id = WebState.itemOf(b) { ui.getString("slot:$it", null) } ?: if (sleep && SleepEngine.state(ctx)?.nap == false) night()?.first else null
        val i = id?.let { dao.planItem(it) } ?: return null
        val touched = when (name) {
            "move", "resize", "time", "retag", "replant", "days" -> a.optString("id") == i.id
            "remove" -> a.optJSONArray("ids")?.let { l -> (0 until l.length()).any { l.getString(it) == i.id } } ?: (a.optString("id") == i.id)
            "lay" -> a.getJSONArray("l").let { l -> (0 until l.length()).map { l.getJSONObject(it) }.any { o -> o.getString("id") == i.id && WebState.moved(i, o.getInt("a"), o.getInt("b")).let { it.startMinute != i.startMinute || it.minutes != i.minutes } } }
            "set" -> sleep && !i.nap && a.getString("k") in setOf("bed", "wake")
            else -> false
        }
        return if (!touched) null else if (!sleep) "Stop the block first" else if (i.nap) "End the nap first" else "End the sleep first"
    }

    /** The night of the plan: which one, when it begins, and how long it is. */
    private suspend fun night() = dao.plan().firstOrNull { it.blockType == BlockType.SLEEP_WAKE.name && !it.nap }?.let { Triple(it.id, it.startMinute, it.minutes) }

    private suspend fun did(name: String, a: JSONObject) {
        when (name) {
            // Schedule: the pencil, and Done with its answer ("today" or "every").
            "edit" -> { if (a.optInt("on") == 1) OneDay.begin(ctx) else OneDay.finish(ctx, a.optString("only") == "today"); truth() }
            "start" -> { own = a.optInt("own") == 1; start(a.optString("id"), a.optInt("min", 60)) }
            "cancel" -> cancel()
            "pause" -> FocusService.pause(ctx)
            "resume" -> FocusService.resume(ctx)
            "stop" -> FocusService.stop(ctx)
            "dismiss" -> dismiss(a.getString("id"))
            "ten" -> ten(a.optString("n").ifBlank { null })
            // The message with its task: the answer to its question, "Not today", or its button.
            "help" -> { if (a.has("a")) Help.answer(ctx, a.getString("a")) else if (a.optInt("no") == 1) Help.away(ctx) else if (a.optInt("go") == 1) help(); NextWidget.refresh(ctx); truth() }
            // The loop's break: the next round now, or none any more.
            "loopgo" -> com.riziuzi.bamboo.focus.Loop.go(ctx)
            "loopstop" -> com.riziuzi.bamboo.focus.Loop.stop(ctx)
            "sleep" -> sleep(SleepPlan(a.optInt("nap") == 1 || a.optBoolean("nap"), a.optInt("wake", 390), a.optInt("napm", 30)))
            "move" -> dao.planItem(a.getString("id"))?.let { put(it.copy(startMinute = Math.floorMod(a.getInt("a"), 1440))) }
            "resize" -> dao.planItem(a.getString("id"))?.let { i ->
                val b = a.getInt("b")
                val m = if (b > i.startMinute) b - i.startMinute else b + 1440 - i.startMinute
                put(i.copy(minutes = m.coerceIn(if (i.blockType == BlockType.FOCUS.name) 15 else 10, 14 * 60)))
            }
            // Moved, or pulled at one of its edges: begin and end together, so that the phone never sees half a change.
            "time" -> dao.planItem(a.getString("id"))?.let { put(WebState.moved(it, a.getInt("a"), a.getInt("b"))) }
            // Several blocks at once: a session was moved, its break changed, or what lay in the way made room.
            "lay" -> lay(a.getJSONArray("l"))
            // The days of the week a block runs on. A session has the same evenings everywhere: after midnight it is the next day.
            "days" -> {
                val id = a.getString("id")
                fun turn(v: Int, by: Int) = (1..Math.floorMod(by, 7)).fold(v) { d, _ -> Sessions.dayAfter(d) }
                Sessions.days(Sessions.with(dao.plan(), id), id).forEach { (i, by) -> dao.putPlanItem(i.copy(days = turn(a.getInt("v") and 127, by))) }
                settled()
            }
            // The distance of this block's check-ins. 0: as chosen in Settings.
            "every" -> dao.planItem(a.getString("id"))?.let { dao.putPlanItem(it.copy(gap = a.getInt("v").takeIf { v -> v in Rules.GAPS } ?: 0)); settled() }
            "ungroup" -> { com.riziuzi.bamboo.focus.GoOn.apart(ctx, a.getString("id")); Sessions.with(dao.plan(), a.getString("id")).drop(1).forEach { dao.putPlanItem(it.copy(brk = Sessions.ALONE)) }; settled() }
            "join" -> { dao.planItem(a.getString("id"))?.let { dao.putPlanItem(it.copy(brk = 0)) }; settled() }
            "sname" -> { Sessions.with(dao.plan(), a.getString("id")).firstOrNull()?.let { dao.putPlanItem(it.copy(sname = a.optString("n").trim().take(40).ifBlank { null })) }; settled() }
            // The block sheet: another subject, or another plant on it.
            "retag" -> dao.planItem(a.getString("id"))?.let { i -> if (a.optInt("new") == 1) subject(a.optString("tag")); put(i.copy(subject = spelled(a.optString("tag")).takeIf { it.isNotBlank() && it != "Focus" })) }
            // Habit Analytics: two names count together, or one of them stands for itself again.
            "namejoin", "nameapart" -> {
                val g = WebState.input(ctx).names
                val own = WebState.ownNames(ctx)
                Choices.setText(ctx, "names", (if (name == "namejoin") SameName.join(g, own, a.getString("a"), a.getString("b")) else SameName.apart(g, own, a.getString("n"))).text()); truth()
            }
            "replant" -> dao.planItem(a.getString("id"))?.let { i -> a.getInt("i").takeIf { it in PlantShop.now(ctx).ownedAt.keys }?.let { put(i.copy(plant = it)) } }
            "skip" -> dao.planItem(a.getString("id"))?.let { DayPlan.skipToday(ctx, it); DayPlan.reschedule(ctx) }
            // "Make today free": what is left of today's work is skipped, once. The night and tomorrow stay as they are.
            "freeday" -> { freeToday(); truth() }
            "unskip" -> dao.planItem(a.getString("id"))?.let { DayPlan.unskip(ctx, it); if (it.blockType == BlockType.SLEEP_WAKE.name && !it.nap) DayPlan.nightAgain(ctx); DayPlan.reschedule(ctx) }
            "add" -> { if (a.optInt("new") == 1) subject(a.optString("tag")); add(a.getInt("a"), a.getInt("b"), spelled(a.optString("tag")), a.optString("kind", "focus")); ready(asked = true) }
            "remove" -> remove(a.optJSONArray("ids")?.let { l -> List(l.length()) { l.getString(it) } } ?: listOf(a.getString("id")))
            "restore" -> restore()
            "comeback" -> DayPlan.goneToday(ctx).firstOrNull { it.id == a.getString("id") }?.let { put(it.copy(createdAtUtc = System.currentTimeMillis())) }
            "gap" -> Attendance.answer(ctx, a.getString("key"), a.optInt("ok") == 1)
            "answer" -> dao.active()?.takeIf { it.awaitingVoiceReply }?.let { CheckIns.reopen(ctx, it.blockId, it.sessionIndex) }
            "past" -> reply("APP.S.analytics&&APP.S.analytics.D.past", WebState.past(ctx, a.getString("v"), a.optInt("off")))
            "plot" -> reply("APP.S.world&&APP.S.world.D.plot", WebState.plot(ctx, a.getInt("i")))
            "worldseen" -> ClimateSeen.markSeen(ctx, LocalDate.now())
            "sort" -> PlantShop.Sort.entries.firstOrNull { it.name == a.optString("v") }?.let { PlantShop.setSort(ctx, it) }
            "buy" -> PlantShop.buy(ctx, a.getInt("i"))
            "plant" -> PlantShop.choose(ctx, a.getInt("i"))
            "tag" -> { val n = a.optString("n").ifBlank { null }; if (n != null && a.optInt("new") == 1) subject(n); Subjects.choose(ctx, n); WhyBroke.chosen(ctx, n) }
            // The mornings without an alarm: single days, or all of them until the person is back.
            "nights" -> {
                fun list(k: String) = a.optJSONArray(k)?.let { d -> List(d.length()) { d.getString(it) } }.orEmpty()
                fun days(k: String) = list(k).mapNotNull { runCatching { LocalDate.parse(it) }.getOrNull() }.toSet()
                val week = list("week").mapNotNull { it.toIntOrNull()?.takeIf { n -> n in 1..7 }?.let(java.time.DayOfWeek::of) }.toSet()
                Morning.setOff(ctx, NightsOff(days("off"), a.optInt("open") == 1, week, days("ring")))
                SleepEngine.nightsChanged(ctx)
                NextWidget.refresh(ctx)
            }
            "place" -> Place.choose(ctx, a.optInt("quiet") == 1)
            // "Did you hear the soft music?"
            "heard" -> Morning.heard(ctx, a.optInt("v") == 1)
            "why" -> if (a.optInt("seen") == 1) WhyBroke.seen(ctx) else WhyBroke.stop(ctx)
            "title" -> ui.edit().putString("title", a.optString("t").take(60)).apply()
            "snd" -> sound(a.optString("key"), a.optInt("taste") == 1)
            "set" -> set(a.getString("k"), a.opt("v")?.toString().orEmpty())
            "storyseen" -> Choices.setFlag(ctx, "storyseen", true)
            // The first minutes: what was set so far, and at the end all three times together.
            "firstdraft" -> FirstDay.keep(ctx, a.getJSONObject("d").toString())
            "firstday" -> if (FirstDay.save(ctx, a.getInt("wake"), a.getInt("study"), a.getInt("min"), a.getInt("bed"), a.optString("exam"), a.getInt("push"))) { settled(); Notes.daily(ctx) }
            "card" -> FirstDay.answer(ctx, a.getString("k"), a.optInt("yes") == 1)
            "met" -> Choices.setFlag(ctx, "met" + a.getString("k"), true)
            "note" -> Choices.setText(ctx, a.getString("k"), a.optString("v"))
            "bar" -> com.riziuzi.bamboo.ui.FrontBar.dark = a.optInt("dark") == 1
            // Bamboo Pro: free as a preview, unless the app came from the Play Store. There Google's window opens.
            "pro" -> if (!com.riziuzi.bamboo.pay.Pro.sells(ctx)) Choices.setFlag(ctx, "pro", a.optInt("on") == 1)
            "prices" -> { com.riziuzi.bamboo.pay.Pro.fresh(); com.riziuzi.bamboo.pay.Pro.refresh(ctx) }
            "subscribe" -> (ctx as? android.app.Activity)?.let { com.riziuzi.bamboo.pay.Pro.buy(it, if (a.optString("plan") == "month") com.riziuzi.bamboo.pay.Pro.MONTH else com.riziuzi.bamboo.pay.Pro.YEAR) }
            "managepro" -> com.riziuzi.bamboo.pay.Pro.manage(ctx)
            "best" -> best()
            "book" -> { val t = Book.refresh(ctx, now = true); js("APP.S.world&&APP.S.world.book&&APP.S.world.book(${Json.of(t)})") }
            // The widget is offered once, after the first finished block; the button in Settings can offer it again.
            "widget" -> { Choices.setFlag(ctx, "widgetasked", true); if (!ctx.getSystemService(android.app.NotificationManager::class.java).areNotificationsEnabled()) Choices.setFlag(ctx, "mutesaid", true); if (a.optInt("no") != 1 && !NextWidget.offer(ctx)) js("APP.toast&&APP.toast('Touch and hold the home screen, then choose Widgets')") }
            // Kuro on the short videos: her page asks for each step, and nothing starts by itself.
            "videos" -> {
                if (a.has("on")) {
                    val on = a.optInt("on") == 1
                    Choices.set(ctx, "videos", on)
                    if (!on) KuroOverlay.leave()
                    // That he comes by himself is a page of its own. "Not now": he comes only from his own page.
                    else if (a.optInt("go") != 1 && KuroWatch.can(ctx) && !AskFirst.agreed(ctx, What.KURO)) AskFirst.go(ctx, What.KURO)
                    KuroWatch.ensure(ctx)
                }
                if (a.has("min")) Choices.setFlag(ctx, "videominutes", a.optInt("min") == 1)
                if (a.optInt("go") == 1) {
                    Choices.set(ctx, "videos", true); Choices.setText(ctx, "videosquiet", ""); KuroWatch.ensure(ctx)
                    val p = Videos.app(ctx)
                    if (p == null) ctx.startActivity(VideoTestActivity.intent(ctx)) else { ctx.startActivity(ctx.packageManager.getLaunchIntentForPackage(p)); if (Videos.minutesOnly(ctx)) KuroOverlay.sitMinutes(ctx, p) }
                }
            }
            "rest" -> if (a.optInt("on") == 1) Rest.on(ctx) else Rest.off(ctx, if (a.optInt("hour") == 1) t0() + 3_600_000L else Rest.morning(ctx))
            "open" -> open(a.getString("w"), a.optString("id"))
            // The pre-alarm music: its volume (0: the app finds it again by itself), and a short listen.
            "softvol" -> { val v = a.optInt("v"); Morning.setVolume(ctx, v); if (v > 0) SoftTaste.play(ctx, Morning.softSet(ctx), v); SleepEngine.nightsChanged(ctx) }
            "softplay" -> if (a.optInt("on") == 1) SoftTaste.play(ctx, Morning.softSet(ctx), Morning.volume(ctx)) else SoftTaste.stop()
            // The three sounds of the alarm: chosen, and played for a few seconds.
            "alarmsnd" -> { val k = a.optString("key"); AlarmSounds.set(ctx) { s -> when (a.optString("t")) { "bird" -> s.copy(bird = k); "bamboo" -> s.copy(bamboo = k); "bed" -> s.copy(bed = k); "every" -> s.copy(everyMorning = k == "1"); else -> s } } }
            "alarmplay" -> { val k = a.optString("key"); AlarmPreview.stop(); when (a.optString("t")) { "bird" -> AlarmPreview.loop(ctx, AlarmSounds.bird(k)); "bamboo" -> AlarmPreview.bamboo(ctx, AlarmSounds.bamboo(k)); "bed" -> AlarmPreview.loop(ctx, AlarmSounds.bed(k)) } }
            // An arrow on a page that was opened from the widget: back to where the person came from.
            "leave" -> (ctx as? android.app.Activity)?.moveTaskToBack(true)
            "test" -> { Trial.setBack(ctx, a.optString("at")); test(a.getString("w")) }
            "trial" -> trial(a.getString("k"), a.optDouble("v", 0.0))
        }
    }

    // ---------------------------------------------------------------- focus and sleep

    private fun t0() = System.currentTimeMillis()

    /** The planned block [id], started now with its own length. Gone from the plan meanwhile: nothing starts. */
    suspend fun now(id: String) { dao.planItem(id)?.takeIf { it.blockType == BlockType.FOCUS.name }?.let { start(it.id, it.minutes) } }

    private suspend fun start(id: String, min: Int) {
        val t = System.currentTimeMillis()
        if (t - lastStart < 700) return
        lastStart = t
        // A free block asks with the voice only if that was chosen beside its time; without it, no microphone is needed.
        val free = id.isEmpty() || dao.planItem(id)?.blockType != BlockType.FOCUS.name
        val asks = Choices.on(ctx, if (free) "voicefree" else "voicecheck")
        val purpose = if (!asks) GatePurpose.QUIET else if (CheckPhoto.wanted(ctx)) GatePurpose.FOCUS_DESK else GatePurpose.FOCUS
        if (gateReady(ctx, purpose)) begin(id, min) else over(Over.Gate(purpose, Over.Then.Focus(id, min)))
    }

    /** The length was set by hand for a block whose time runs: then it is not cut to the planned end. */
    private var own = false

    /** Starts now. [id]: a planned block pulled down early, or late ("": a free one, or a stopwatch with [min] 0). */
    suspend fun begin(id: String, min: Int) {
        if (dao.runningBlock() != null) return
        val s = id.takeIf { it.isNotEmpty() }?.let { dao.planItem(it) }?.takeIf { it.blockType == BlockType.FOCUS.name }
        // Its time runs already: it ends at its planned end, and only what is really studied counts.
        val left = s?.let { GoOn.left(ctx, it.id) }
        val byHand = own.also { own = false }
        val m = left?.minutes?.takeIf { !byHand } ?: min.coerceAtLeast(0)
        left?.let { if (dao.planned(it.ref) == null) dao.putPlanned(DayPlan.planned(ctx, it.item, it.ref, it.startUtc, t0())) }
        if (s == null) ui.edit().putInt("minutes", m).apply()
        BeginSound.play(ctx)
        val plant = s?.plant ?: PlantShop.now(ctx).chosen
        val title = ui.getString("title", "")!!.trim().ifEmpty { s?.let { DayPlan.title(it) } ?: "" }.ifEmpty { null }
        if (s != null) {
            DayPlan.unskip(ctx, s)
            s.subject?.let { Subjects.choose(ctx, it) }
        }
        val run = FocusEngine.start(ctx, m, plant = plant, title = title, planRef = left?.ref ?: s?.let { DayPlan.ref(it.id) }, subject = if (s != null) s.subject else Subjects.chosen(ctx),
            gap = s?.let { Gap.of(ctx, it) } ?: Gap.now(ctx))
        // The rest of its session goes on with it, also when it is started before its time.
        s?.let { GoOn.release(ctx, left?.ref ?: DayPlan.ref(it.id)) }
        Notes.hideGoOn(ctx)
        if (s != null) {
            ui.edit().putString("slot:$run", s.id).apply()
            DayPlan.takeByHand(ctx, s)
            DayPlan.reschedule(ctx)
        }
        ui.edit().putString("title", "").apply()
        PlantShop.markUsed(ctx, plant)
        FocusService.start(ctx)
        com.riziuzi.bamboo.focus.Loop.begin(ctx, run)
    }

    /** Does what the message's button says. */
    private suspend fun help() {
        val m = Help.look(ctx, WebState.input(ctx))?.m ?: return
        if (Help.isTest(ctx)) { Help.done(ctx); say("Test only. Your data has not changed.", ok = true); return }
        when (m.act) {
            HelpRule.Act.START -> if (m.id.isNotEmpty()) start(m.id, m.minutes) else ten(m.subject, m.minutes)
            HelpRule.Act.TEN -> ten(m.subject)
            HelpRule.Act.MOVE -> OneDay.always(ctx) { dao.planItem(m.id)?.let { i -> if (put(WebState.moved(i, i.startMinute + m.minutes, i.startMinute + m.minutes + i.minutes))) say("${m.subject} now starts at ${HelpRule.clock(i.startMinute + m.minutes)} every day.", ok = true) } }
            HelpRule.Act.LESS -> { m.ids.forEach { id -> dao.planItem(id)?.let { DayPlan.skipToday(ctx, it) } }; DayPlan.reschedule(ctx); say("Changed for today only.", ok = true) }
            HelpRule.Act.FREE -> { freeToday(); say("All remaining blocks today are cancelled.", ok = true) }
            HelpRule.Act.NAP -> sleep(SleepPlan(true, 390, m.minutes))
            HelpRule.Act.ASK -> return
        }
        Help.done(ctx)
    }

    private var tenFor: String? = null
    private var tenLong = com.riziuzi.bamboo.focus.Back.MINUTES

    /** Ten minutes of the subject that is offered now: one tap, wherever it came from. */
    suspend fun ten(asked: String? = null, minutes: Int = if (tenFor != null) tenLong else com.riziuzi.bamboo.focus.Back.MINUTES) {
        if (dao.runningBlock() != null) return
        tenLong = minutes
        val subject = asked ?: tenFor
        // Permissions may be asked first; the subject waits here meanwhile.
        tenFor = if (gateReady(ctx, GatePurpose.TEN)) null else subject
        if (!gateReady(ctx, GatePurpose.TEN)) { over(Over.Gate(GatePurpose.TEN, Over.Then.Ten)); return }
        val b = if (subject == null) com.riziuzi.bamboo.focus.Back.offer(ctx) ?: com.riziuzi.bamboo.focus.Back.offer(ctx, com.riziuzi.bamboo.focus.Back.Step.EASY) else null
        com.riziuzi.bamboo.focus.Loop.stop(ctx)
        BeginSound.play(ctx)
        com.riziuzi.bamboo.focus.Back.start(ctx, subject ?: b?.subject, minutes)
    }

    /** In the first seconds: as if it never started, and a planned block is given back to its own time. */
    private suspend fun cancel() {
        UiSounds.cancel(ctx)
        ui.edit().putLong("cancelledAt", System.currentTimeMillis()).apply()
        val gaveBack = dao.runningBlockOf(BlockType.FOCUS.name)?.let { WebState.itemOf(it) { id -> ui.getString("slot:$id", null) } }
        FocusService.cancel(ctx)
        if (gaveBack != null) { DayPlan.untake(ctx, gaveBack); DayPlan.reschedule(ctx) }
    }

    private suspend fun dismiss(id: String) {
        if (FocusEngine.isTest(ctx, id)) { FocusEngine.discardTest(ctx); return }
        ui.edit().putString("dismissedResult", id).apply()
        Notes.hideEnd(ctx)
    }

    private suspend fun sleep(p: SleepPlan) {
        if (gateReady(ctx, GatePurpose.SLEEP)) beginSleep(p) else over(Over.Gate(GatePurpose.SLEEP, Over.Then.Sleep(p)))
    }

    suspend fun beginSleep(p: SleepPlan) {
        if (dao.runningBlock() != null) return
        ui.edit().putBoolean("nap", p.nap).putInt("wakeMinute", p.wakeMinuteOfDay).putInt("napMinutes", p.napMinutes).apply()
        SleepEngine.start(ctx, p.wakeAt(System.currentTimeMillis()), p.nap)
        SleepService.start(ctx)
        // So late that only little sleep is left: at once the question whether the alarm should ring later today.
        SleepEngine.state(ctx)?.let { s ->
            if (!s.nap && !s.off && com.riziuzi.bamboo.core.LateRule.due(System.currentTimeMillis(), s.wakeAtUtc, s.planned, s.slept, s.asked)) ctx.startActivity(com.riziuzi.bamboo.sleep.LaterActivity.intent(ctx))
        }
        // The planned night was started by hand: it doesn't start a second time at its hour.
        if (!p.nap) dao.plan().firstOrNull { WebState.kind(it) == "sleep" }?.let {
            val away = Math.floorMod(it.startMinute - AppLook.nowMinute().toInt(), 1440)
            if (away in 1..180) { DayPlan.takeByHand(ctx, it); DayPlan.reschedule(ctx) }
        }
    }

    // ---------------------------------------------------------------- the plan

    /** Hands an answer to one of the screens. */
    private fun reply(to: String, v: Any?) = js("$to(${Json.of(v)})")

    private fun say(words: String, ok: Boolean = false) = js("APP.toast(${Json.of(words)}${if (ok) "" else ",1"})")

    /** Saves a changed block. One that would lie on another is refused: the screens say which, and show the day as it is. */
    private suspend fun put(i: PlanItem): Boolean {
        DayPlan.overlap(dao.plan(), i)?.let { o ->
            say("Not possible: ${WebState.name(o)} starts at ${DayPlan.label(o.startMinute)}")
            truth()
            return false
        }
        keep(i)
        settled()
        return true
    }

    /** Blocks that went on as new ones after they were moved ([DayPlan.anew]): the page may still know them by their old id. */
    private val newIds = HashMap<String, String>()

    private suspend fun keep(i: PlanItem) {
        val was = dao.planItem(i.id)
        val n = if (was == null) i else DayPlan.anew(ctx, was, i)
        if (was != null && n.id != was.id) {
            // What was done today stays in today's sky and in the numbers.
            if (dao.runForPlan(DayPlan.ref(was.id))?.let(WebState::didIt) == true) DayPlan.keepGoneToday(ctx, was)
            dao.dropPlanItem(was.id)
            newIds[was.id] = n.id
        }
        dao.putPlanItem(n)
    }

    private suspend fun named(a: JSONObject): JSONObject {
        if (newIds.isEmpty()) return a
        // With "Only today" the old block is back in the morning: then its own id counts again.
        val here = dao.plan().map { it.id }.toSet()
        fun now(id: String): String { var i = id; while (i !in here) i = newIds[i] ?: return id; return i }
        if (a.has("id")) a.put("id", now(a.optString("id")))
        a.optJSONArray("ids")?.let { l -> a.put("ids", org.json.JSONArray(List(l.length()) { now(l.getString(it)) })) }
        a.optJSONArray("l")?.let { l -> for (i in 0 until l.length()) l.optJSONObject(i)?.let { o -> if (o.has("id")) o.put("id", now(o.getString("id"))) } }
        return a
    }

    /** After a change of the plan: breaks that no longer fit are forgotten, and the next alarm is set. */
    /** A subject the student typed in the block sheet: it is one of their subjects from now on. */
    private suspend fun subject(n: String) {
        val name = n.trim().take(40).ifBlank { return }
        val all = dao.allTags()
        val old = all.firstOrNull { it.name.equals(name, true) }
        if (old != null) { if (old.archived) dao.putTag(old.copy(archived = false)) } else {
            val used = all.filter { !it.archived }.groupingBy { it.color }.eachCount()
            dao.putTag(com.riziuzi.bamboo.data.TagRow(Ids.new(), name, (0 until 8).minByOrNull { used[it] ?: 0 } ?: 0, archived = false, sortOrder = (all.maxOfOrNull { it.sortOrder } ?: 0) + 1, createdAtUtc = System.currentTimeMillis()))
        }
    }

    /** A name that the list has already, in other capitals, is written as it stands there. */
    private suspend fun spelled(n: String): String = n.trim().let { t -> dao.allTags().firstOrNull { it.name.equals(t, true) }?.name ?: t }

    private suspend fun settled() {
        val plan = dao.plan()
        Sessions.tidy(plan).filter { it !in plan }.forEach { dao.putPlanItem(it) }
        DayPlan.reschedule(ctx)
    }

    /** [l]: {id, a, b, brk}. Everything moves together, or nothing if two blocks would lie on each other. */
    private suspend fun lay(l: org.json.JSONArray) {
        val plan = dao.plan()
        val by = plan.associateBy { it.id }
        val new = (0 until l.length()).map { l.getJSONObject(it) }.mapNotNull { o ->
            by[o.getString("id")]?.let { i -> WebState.moved(i, o.getInt("a"), o.getInt("b")).let { m -> if (o.has("brk")) m.copy(brk = o.getInt("brk").coerceIn(Sessions.ALONE, Sessions.MAX_BREAK)) else m } }
        }.associateBy { it.id }
        val all = plan.map { new[it.id] ?: it }
        if (all.any { DayPlan.overlap(all, it) != null }) { say("No free time for this change"); truth(); return }
        new.values.forEach { keep(it) }
        settled()
    }

    /**
     * A planned block starts from an alarm, when nobody is there to ask. So what it needs is asked before: when a block
     * is added, and when Bamboo is opened with one planned (then once a day at most, [asked] is false).
     */
    suspend fun ready(asked: Boolean) {
        if (!Choices.flag(ctx, "onboarded") || dao.runningBlock() != null) return
        if (FirstDay.waits(ctx)) return
        val plan = DayPlan.real(ctx, dao.plan())
        val need = when {
            plan.any { it.blockType == BlockType.FOCUS.name } && !gateReady(ctx, GatePurpose.PLANNED) -> GatePurpose.PLANNED
            plan.any { WebState.kind(it) == "sleep" } && !gateReady(ctx, GatePurpose.SLEEP) -> GatePurpose.SLEEP
            else -> return
        }
        val today = LocalDate.now().toString()
        if (!asked && Choices.text(ctx, "gateday") == today) return
        // Just up: Home shows the result of the night now. The permissions are asked later in the day.
        if (!asked && dao.blocksSince(LocalDate.now().minusDays(1).toString()).first().any { it.blockType == BlockType.SLEEP_WAKE.name && (it.endedAtUtc ?: 0L) > System.currentTimeMillis() - 3_600_000L }) return
        Choices.setText(ctx, "gateday", today)
        over(Over.Gate(need, Over.Then.Look))
    }

    private suspend fun add(a: Int, b: Int, tag: String, kind: String = "focus") {
        val at = Math.floorMod(a, 1440)
        val now = System.currentTimeMillis()
        put(
            when (kind) {
                "nap" -> PlanItem(Ids.new(), BlockType.SLEEP_WAKE.name, at, (b - a).coerceIn(1, WebState.MAX_NAP), true, now)
                "sleep" -> {
                    if (dao.plan().any { WebState.kind(it) == "sleep" }) { say("Sleep is already planned"); truth(); return }
                    PlanItem(Ids.new(), BlockType.SLEEP_WAKE.name, at, (b - a).coerceIn(60, 14 * 60), false, now)
                }
                else -> PlanItem(
                    Ids.new(), BlockType.FOCUS.name, at, (b - a).coerceIn(Rules.MIN_FOCUS_MINUTES, Rules.MAX_FOCUS_MINUTES), false, now,
                    subject = tag.takeIf { it.isNotBlank() && it != "Focus" }, plant = PlantShop.randomOwned(PlantShop.now(ctx).ownedAt.keys, System.nanoTime()),
                )
            },
        )
    }

    private suspend fun freeToday() {
        val now = AppLook.nowMinute().toInt()
        DayPlan.on(dao.plan()).filter { it.blockType == BlockType.FOCUS.name && it.startMinute + it.minutes > now }.forEach { DayPlan.skipToday(ctx, it) }
        DayPlan.reschedule(ctx)
    }

    /** What went into the bin last: one block, or a whole session. Undo brings all of it back. */
    private var removed: List<PlanItem> = emptyList()

    private suspend fun remove(ids: List<String>) {
        val l = ids.mapNotNull { dao.planItem(it) }
        if (l.isEmpty()) return
        removed = l
        l.forEach { DayPlan.keepGoneToday(ctx, it); dao.dropPlanItem(it.id) }
        settled()
    }

    private suspend fun restore() {
        val l = removed
        removed = emptyList()
        if (l.size < 2) { l.forEach { put(it) }; return }
        val plan = dao.plan()
        if (l.any { DayPlan.overlap(plan, it) != null }) { say("No free time for this change"); truth(); return }
        l.forEach { dao.putPlanItem(it) }
        settled()
    }

    /** Kon's button: a block of an hour at the best hour, or the nearest free one. */
    private suspend fun best() {
        val i = WebState.input(ctx)
        val by = IntArray(24)
        i.stretches.forEach { s -> by[java.time.Instant.ofEpochMilli(s.end - s.minutes * 30_000L).atZone(i.zone).hour] += s.minutes }
        val h = (5..22).maxBy { by[it] + by.getOrElse(it + 1) { 0 } }
        val plan = dao.plan()
        val free = (0..12).flatMap { listOf(h * 60 + it * 30, h * 60 - it * 30) }.firstOrNull { m ->
            m in 300..1320 && DayPlan.overlap(plan, PlanItem("new", BlockType.FOCUS.name, m, 60, false, 0L)) == null
        } ?: return
        add(free, free + 60, Subjects.chosen(ctx).orEmpty())
    }

    // ---------------------------------------------------------------- settings

    private fun sound(key: String, taste: Boolean) {
        if (key == "off") { Ambience.endTaste(); HomeSettings.setSoundOn(ctx, false); return }
        val s = HomeSettings.Sound.entries.firstOrNull { it.name == key } ?: return
        HomeSettings.setSound(ctx, s)
        HomeSettings.setSoundOn(ctx, true)
        if (taste) Ambience.taste(ctx, s)
    }

    private suspend fun set(k: String, v: String) {
        val on = v == "1" || v == "true"
        when (k) {
            "push" -> WakePushups.set(ctx, v.toFloatOrNull()?.toInt() ?: return)
            "photo" -> MorningPhoto.set(ctx, on)
            // On only after its page was read and agreed to, also where the camera was allowed before.
            "cam" -> if (on) AskFirst.go(ctx, What.PHOTO) else CheckPhoto.setWanted(ctx, false)
            "loop" -> com.riziuzi.bamboo.focus.Loop.setOn(ctx, on)
            "loopbreak" -> com.riziuzi.bamboo.focus.Loop.setBreak(ctx, v.toIntOrNull() ?: return)
            "look" -> AppLook.Mode.entries.firstOrNull { it.name.equals(v, true) }?.let { AppLook.set(ctx, it) }
            "bg" -> Backdrop.Kind.entries.firstOrNull { it.name == v }?.let { Backdrop.set(ctx, it) }
            "weave" -> Choices.setText(ctx, "weave", v)
            "bed", "wake" -> {
                val i = dao.plan().firstOrNull { WebState.kind(it) == "sleep" } ?: return
                val m = Math.floorMod(v.toFloatOrNull()?.toInt() ?: return, 1440)
                val bed = if (k == "bed") m else i.startMinute
                val wake = if (k == "wake") m else DayPlan.endMinute(i)
                val len = Math.floorMod(wake - bed, 1440)
                if (len in 60..14 * 60) put(i.copy(startMinute = bed, minutes = len))
            }
            "home" -> HomeSettings.DayView.entries.firstOrNull { it.name == v }?.let { HomeSettings.setDayView(ctx, it) }
            "sfx" -> { Choices.set(ctx, k, on); sounds?.asked() }
            "exam" -> {
                // The day of the exam, and since when the way to it is counted.
                val d = runCatching { LocalDate.parse(v) }.getOrNull()
                if (d == null || Choices.text(ctx, "exam") != v) Choices.setText(ctx, "examfrom", if (d == null) "" else LocalDate.now().toString())
                Choices.setText(ctx, "exam", d?.toString().orEmpty())
            }
            "softset" -> { Choices.set(ctx, "soft", v != "off"); if (v != "off") { Choices.setText(ctx, "softset", v); SoftTaste.play(ctx, SoftSet.of(v), Morning.volume(ctx)) } else SoftTaste.stop(); SleepEngine.nightsChanged(ctx) }
            "place" -> if (on && !(Place.allowed(ctx) && AskFirst.agreed(ctx, What.PLACE))) AskFirst.go(ctx, What.PLACE) else { Choices.set(ctx, "place", on); if (on) { Choices.setText(ctx, "placeday", ""); Place.look(ctx) } }
            "readtext" -> Choices.setText(ctx, "readtext", if (on) "on" else "off")
            "weather" -> { val said = { t: String -> js("APP.toast&&APP.toast('$t',1)") }; if (v != "here") com.riziuzi.bamboo.phone.Weather.choose(ctx, v, said) else if (Place.allowed(ctx) && AskFirst.agreed(ctx, What.WEATHER)) com.riziuzi.bamboo.phone.Weather.here(ctx, said) else AskFirst.go(ctx, What.WEATHER) }
            "examname" -> Choices.setText(ctx, "examname", v.take(24))
            "steps" -> com.riziuzi.bamboo.phone.Steps.set(ctx, on)
            // Also in the middle of a block: the phone follows at once.
            "dnd" -> { Choices.set(ctx, k, on); val s = SleepEngine.state(ctx); if (!on) { com.riziuzi.bamboo.phone.Quiet.stop(ctx); com.riziuzi.bamboo.phone.Quiet.stop(ctx, night = true) } else if (dao.runningBlockOf(BlockType.FOCUS.name) != null) FocusService.refresh(ctx) else if (s != null && !s.nap && !s.ringing) com.riziuzi.bamboo.phone.Quiet.start(ctx, night = true) }
            "examneed" -> { val m = com.riziuzi.bamboo.core.ExamHours; val n = v.substringBeforeLast('=').trim(); v.substringAfterLast('=').trim().toIntOrNull()?.let { h -> Choices.setText(ctx, "examneed", m.write(m.read(Choices.text(ctx, "examneed")) + (n to h.coerceIn(0, 3000)))) } }
            "gap" -> Choices.setInt(ctx, Gap.KEY, Gap.fit(v.toFloatOrNull()?.toInt() ?: Rules.GAP))
            "tests", "game", "offalarm", "aloud", "block", "blockall", "blocksleep", "startsound", "nplan", "nend", "nworld", "nday", "nback", "nboth", "voicecheck", "voicefree", "pan" -> { Choices.set(ctx, k, on); if (k == "nworld" || k == "nday") Notes.daily(ctx) }
        }
    }

    // ---------------------------------------------------------------- pages and tests

    private fun open(w: String, id: String) {
        when (w) {
            "tags" -> over(Over.Tags)
            "block" -> over(Over.Plan(id))
            "gate" -> over(Over.Gate(GatePurpose.FOCUS, Over.Then.Onboarding))
            "gate_plan" -> over(Over.Gate(GatePurpose.PLANNED, Over.Then.Look))
            "gate_sleep" -> over(Over.Gate(GatePurpose.SLEEP, Over.Then.Look))
            "perms" -> over(Over.Gate(GatePurpose.REVIEW, Over.Then.Look))
            "scroll" -> com.riziuzi.bamboo.ui.FloatHelper.go(ctx, com.riziuzi.bamboo.ui.Trip.SCROLL)
            "overlay" -> AskFirst.go(ctx, What.POP_UP)
            "usage" -> AppGuard.ask(ctx)
            "dnd" -> AskFirst.go(ctx, What.DND)
            "kurousage" -> AskFirst.go(ctx, What.KURO)
            // The first screens: an alarm needs its notification. Where nothing has to be asked, the way goes on at once.
            "notes1" -> if (AskFirst.question(ctx, What.NOTIFICATIONS) == null) js("APP.S.hello&&APP.S.hello.resumed()") else AskFirst.go(ctx, What.NOTIFICATIONS)
            "checkin" -> ctx.startActivity(CheckInActivity.test(ctx).putExtra(CheckInActivity.EXTRA_FIRST, true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            else -> go(w)
        }
        VoiceLog.add("web:open:$w")
    }

    /** The Test page's own settings, and the answer to its question about the music. The real mornings are not touched. */
    private suspend fun trial(k: String, v: Double) {
        when (k) {
            "heard" -> Trial.heard(ctx, v == 1.0)
            "week" -> Trial.week(ctx)
            "reset" -> Trial.reset(ctx)
            "hours" -> Trial.setHours(ctx, Trial.hours(ctx) + v)
            "full" -> Choices.setText(ctx, "trialfull", if (v == 1.0) "1" else "")
            "look" -> com.riziuzi.bamboo.phone.Steps.refresh(ctx)
        }
        truth()
    }

    /** A block of [ms] that earns nothing and is removed with its result. */
    private suspend fun testBlock(ms: Long, photo: Boolean = false): String? {
        if (photo && !CheckPhoto.hasCamera(ctx)) { say("Allow the camera first."); return null }
        val id = FocusEngine.startTest(ctx, PlantShop.now(ctx).chosen, ms) ?: run { say("Another block is running."); return null }
        if (photo) CheckPhoto.test(ctx, id)
        FocusService.start(ctx); js("APP.go('home')")
        return id
    }

    private suspend fun test(w: String) {
        if (w.startsWith("minute/")) { testBlock((w.substringAfter('/').toLongOrNull() ?: 60L).coerceIn(10L, 600L) * 1000); return }
        if (w.startsWith("note/")) return Notes.one(ctx, w.substringAfter('/'))
        when (w) {
            // First locked, then opened by the phone itself, as at a real alarm and a real check-in.
            "morning10" -> { TestAlarm.morning(ctx, Tries.SOON_MS); say("Lock the phone now. The test starts in 10 seconds.", ok = true) }
            "check10" -> { Tries.later(ctx, "checkin"); say("Lock the phone now. The check-in opens in 10 seconds.", ok = true) }
            "night" -> ctx.startActivity(com.riziuzi.bamboo.ui.SleepTestActivity.intent(ctx))
            // A check-in of its own after a quarter of a minute, with its photo. Both are deleted afterwards.
            "desk" -> testBlock(15_000L, photo = true)
            "dnd" -> if (Tries.quiet(ctx)) { say("Do Not Disturb is on for 20 seconds.", ok = true); truth() } else AskFirst.go(ctx, What.DND)
            "blocknight" -> ctx.startActivity(HoldActivity.test(ctx, night = true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            "steps" -> { com.riziuzi.bamboo.phone.Steps.refresh(ctx); kotlinx.coroutines.delay(1_500); truth(); say(com.riziuzi.bamboo.phone.Steps.all(ctx)[java.time.LocalDate.now()]?.let { "$it steps today." } ?: "No steps recorded today. Turn on the step counter.", ok = true) }
            "checkin" -> ctx.startActivity(CheckInActivity.test(ctx).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            "alarm" -> ctx.startActivity(PushupGateActivity.test(ctx).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            // The whole morning in seconds, and each part of it alone. None of them keeps anything.
            "morning" -> TestAlarm.morning(ctx)
            "game", "read", "push" -> ctx.startActivity(PushupGateActivity.only(ctx, w).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            // As if it were half past one, and the phone were still in use. It changes no alarm.
            "later" -> ctx.startActivity(com.riziuzi.bamboo.sleep.LaterActivity.intent(ctx, test = true))
            "door" -> ctx.startActivity(HoldActivity.door(ctx, AppGuard.STARTERS[0], "Chrome", null, test = true))
            "minute" -> testBlock(60_000L)
            "block" -> ctx.startActivity(HoldActivity.test(ctx).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            "notes" -> Notes.all(ctx)
            "videos" -> ctx.startActivity(VideoTestActivity.intent(ctx))
            "widget" -> ctx.startActivity(OnActivity.intent(ctx))
            // The break of real blocks goes on undisturbed.
            "loop" -> if (com.riziuzi.bamboo.focus.Loop.next(ctx)?.test == false) say("A break between two blocks is running.") else testBlock(15_000L)?.let { com.riziuzi.bamboo.focus.Loop.begin(ctx, it, test = true) }
            "ten" -> if (com.riziuzi.bamboo.focus.Back.test(ctx)) js("APP.go('home')") else say("Another block is running.")
            "onboarding" -> js("APP.go('hello')")
            // One of the messages, with an invented student behind it.
            "help/late", "help/early", "help/much", "help/avoid", "help/phone", "help/night", "help/back", "help/unseen" -> { Help.test(ctx, w.substringAfter('/')); NextWidget.refresh(ctx); truth(); js("setTimeout(function(){APP.go('help')},350)") }
            "story" -> js("APP.go('home','first')")
            else -> go(w)
        }
    }
}
