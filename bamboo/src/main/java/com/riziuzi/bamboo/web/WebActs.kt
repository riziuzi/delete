package com.riziuzi.bamboo.web

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import com.riziuzi.bamboo.core.BlockType
import com.riziuzi.bamboo.core.Ids
import com.riziuzi.bamboo.data.BambooDb
import com.riziuzi.bamboo.data.PlanItem
import com.riziuzi.bamboo.desk.DeskCheck
import com.riziuzi.bamboo.focus.Attendance
import com.riziuzi.bamboo.focus.CheckIns
import com.riziuzi.bamboo.focus.FocusEngine
import com.riziuzi.bamboo.focus.FocusService
import com.riziuzi.bamboo.notify.Notes
import com.riziuzi.bamboo.phone.AppGuard
import com.riziuzi.bamboo.phone.HoldActivity
import com.riziuzi.bamboo.plan.DayPlan
import com.riziuzi.bamboo.sleep.MorningPhoto
import com.riziuzi.bamboo.sleep.SleepEngine
import com.riziuzi.bamboo.sleep.SleepService
import com.riziuzi.bamboo.sleep.WakePushups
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
import com.riziuzi.bamboo.world.ClimateSeen
import org.json.JSONObject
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

    suspend fun act(name: String, a: JSONObject) {
        when (name) {
            "start" -> start(a.optString("id"), a.optInt("min", 60))
            "cancel" -> cancel()
            "pause" -> FocusService.pause(ctx)
            "resume" -> FocusService.resume(ctx)
            "stop" -> FocusService.stop(ctx)
            "dismiss" -> dismiss(a.getString("id"))
            "sleep" -> sleep(SleepPlan(a.optInt("nap") == 1 || a.optBoolean("nap"), a.optInt("wake", 390), a.optInt("napm", 30)))
            "move" -> dao.planItem(a.getString("id"))?.let { put(it.copy(startMinute = Math.floorMod(a.getInt("a"), 1440))) }
            "resize" -> dao.planItem(a.getString("id"))?.let { i ->
                val b = a.getInt("b")
                val m = if (b > i.startMinute) b - i.startMinute else b + 1440 - i.startMinute
                put(i.copy(minutes = m.coerceIn(if (i.blockType == BlockType.FOCUS.name) 15 else 10, 14 * 60)))
            }
            // Moved, or pulled at one of its edges: begin and end together, so that the phone never sees half a change.
            "time" -> dao.planItem(a.getString("id"))?.let { put(WebState.moved(it, a.getInt("a"), a.getInt("b"))) }
            "skip" -> dao.planItem(a.getString("id"))?.let { DayPlan.skipToday(ctx, it); DayPlan.reschedule(ctx) }
            "unskip" -> dao.planItem(a.getString("id"))?.let { DayPlan.unskip(ctx, it); DayPlan.reschedule(ctx) }
            "add" -> { add(a.getInt("a"), a.getInt("b"), a.optString("tag"), a.optString("kind", "focus")); ready(asked = true) }
            "remove" -> remove(a.getString("id"))
            "restore" -> restore()
            "gap" -> Attendance.answer(ctx, a.getString("key"), a.optInt("ok") == 1)
            "answer" -> dao.active()?.takeIf { it.awaitingVoiceReply }?.let { CheckIns.reopen(ctx, it.blockId, it.sessionIndex) }
            "past" -> reply("APP.S.analytics&&APP.S.analytics.D.past", WebState.past(ctx, a.getString("v"), a.optInt("off")))
            "plot" -> reply("APP.S.world&&APP.S.world.D.plot", WebState.plot(ctx, a.getInt("i")))
            "worldseen" -> ClimateSeen.markSeen(ctx, LocalDate.now())
            "sort" -> PlantShop.Sort.entries.firstOrNull { it.name == a.optString("v") }?.let { PlantShop.setSort(ctx, it) }
            "buy" -> PlantShop.buy(ctx, a.getInt("i"))
            "plant" -> PlantShop.choose(ctx, a.getInt("i"))
            "tag" -> Subjects.choose(ctx, a.optString("n").ifBlank { null })
            "title" -> ui.edit().putString("title", a.optString("t").take(60)).apply()
            "snd" -> sound(a.optString("key"), a.optInt("taste") == 1)
            "set" -> set(a.getString("k"), a.opt("v")?.toString().orEmpty())
            "storyseen" -> Choices.setFlag(ctx, "storyseen", true)
            "onboarded" -> { Choices.setFlag(ctx, "onboarded", true); if (Choices.time(ctx, "onboarded") == 0L) Choices.setTime(ctx, "onboarded", System.currentTimeMillis()); Notes.daily(ctx) }
            "firstplan" -> firstPlan(a.getInt("a"))
            "note" -> Choices.setText(ctx, a.getString("k"), a.optString("v"))
            "bar" -> com.riziuzi.bamboo.ui.FrontBar.dark = a.optInt("dark") == 1
            "pro" -> Choices.setFlag(ctx, "pro", a.optInt("on") == 1)
            "best" -> best()
            "open" -> open(a.getString("w"), a.optString("id"))
            "test" -> test(a.getString("w"))
        }
    }

    // ---------------------------------------------------------------- focus and sleep

    private suspend fun start(id: String, min: Int) {
        val t = System.currentTimeMillis()
        if (t - lastStart < 700) return
        lastStart = t
        val purpose = if (DeskCheck.wanted(ctx)) GatePurpose.FOCUS_DESK else GatePurpose.FOCUS
        if (gateReady(ctx, purpose)) begin(id, min) else over(Over.Gate(purpose, Over.Then.Focus(id, min)))
    }

    /** Starts now. [id]: a planned block pulled down early, or late ("": a free one, or a stopwatch with [min] 0). */
    suspend fun begin(id: String, min: Int, desk: Boolean = DeskCheck.wanted(ctx)) {
        if (dao.runningBlock() != null) return
        val s = id.takeIf { it.isNotEmpty() }?.let { dao.planItem(it) }?.takeIf { it.blockType == BlockType.FOCUS.name }
        val m = min.coerceAtLeast(0)
        if (s == null) ui.edit().putInt("minutes", m).apply()
        UiSounds.start(ctx)
        val plant = s?.plant ?: PlantShop.now(ctx).chosen
        val title = ui.getString("title", "")!!.trim().ifEmpty { s?.let { DayPlan.title(it) } ?: "" }.ifEmpty { null }
        if (s != null) {
            DayPlan.unskip(ctx, s)
            s.subject?.let { Subjects.choose(ctx, it) }
        }
        val run = FocusEngine.start(ctx, m, plant = plant, title = title, planRef = s?.let { DayPlan.ref(it.id) })
        if (s != null) {
            ui.edit().putString("slot:$run", s.id).apply()
            DayPlan.takeByHand(ctx, s)
            DayPlan.reschedule(ctx)
        }
        ui.edit().putString("title", "").apply()
        PlantShop.markUsed(ctx, plant)
        FocusService.start(ctx)
        // The desk camera has to start now, while Bamboo is on screen (Android's rule for the camera).
        if (desk) DeskCheck.start(ctx, run)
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
        // The planned night was started by hand: it doesn't start a second time at its hour.
        if (!p.nap) dao.plan().firstOrNull { WebState.kind(it) == "sleep" }?.let {
            val away = Math.floorMod(it.startMinute - AppLook.nowMinute().toInt(), 1440)
            if (away in 1..180) { DayPlan.takeByHand(ctx, it); DayPlan.reschedule(ctx) }
        }
    }

    // ---------------------------------------------------------------- the plan

    /** Hands an answer to one of the screens. */
    private fun reply(to: String, v: Any?) = js("$to(${Json.of(v)})")

    private fun say(words: String) = js("APP.toast(${Json.of(words)},1)")

    /** Saves a changed block. One that would lie on another is refused: the screens say which, and show the day as it is. */
    private suspend fun put(i: PlanItem): Boolean {
        DayPlan.overlap(dao.plan(), i)?.let { o ->
            say("${WebState.name(o)} is there, from ${DayPlan.label(o.startMinute).lowercase()}")
            truth()
            return false
        }
        dao.putPlanItem(i)
        DayPlan.reschedule(ctx)
        return true
    }

    /**
     * A planned block starts from an alarm, when nobody is there to ask. So what it needs is asked before: when a block
     * is added, and when Bamboo is opened with one planned (then once a day at most, [asked] is false).
     */
    suspend fun ready(asked: Boolean) {
        if (!Choices.flag(ctx, "onboarded") || dao.runningBlock() != null) return
        val plan = dao.plan()
        val need = when {
            plan.any { it.blockType == BlockType.FOCUS.name } && !gateReady(ctx, GatePurpose.PLANNED) -> GatePurpose.PLANNED
            plan.any { WebState.kind(it) == "sleep" } && !gateReady(ctx, GatePurpose.SLEEP) -> GatePurpose.SLEEP
            else -> return
        }
        val today = LocalDate.now().toString()
        if (!asked && Choices.text(ctx, "gateday") == today) return
        Choices.setText(ctx, "gateday", today)
        over(Over.Gate(need, Over.Then.Look))
    }

    private suspend fun add(a: Int, b: Int, tag: String, kind: String = "focus") {
        val at = Math.floorMod(a, 1440)
        val now = System.currentTimeMillis()
        put(
            when (kind) {
                "nap" -> PlanItem(Ids.new(), BlockType.SLEEP_WAKE.name, at, (b - a).coerceIn(10, 180), true, now)
                "sleep" -> {
                    if (dao.plan().any { WebState.kind(it) == "sleep" }) { say("The night is already there"); truth(); return }
                    PlanItem(Ids.new(), BlockType.SLEEP_WAKE.name, at, (b - a).coerceIn(60, 14 * 60), false, now)
                }
                else -> PlanItem(
                    Ids.new(), BlockType.FOCUS.name, at, (b - a).coerceIn(15, 12 * 60), false, now,
                    subject = tag.takeIf { it.isNotBlank() && it != "Focus" }, plant = PlantShop.randomOwned(PlantShop.now(ctx).ownedAt.keys, System.nanoTime()),
                )
            },
        )
    }

    private var removed: PlanItem? = null

    private suspend fun remove(id: String) {
        val i = dao.planItem(id) ?: return
        removed = i
        DayPlan.keepGoneToday(ctx, i)
        dao.dropPlanItem(id)
        DayPlan.reschedule(ctx)
    }

    private suspend fun restore() {
        removed?.let { put(it) }
        removed = null
    }

    /** The first block of a new student, at the hour they gave. A plan somebody made is never touched. */
    private suspend fun firstPlan(at: Int) {
        val l = dao.plan().filter { it.blockType == BlockType.FOCUS.name }
        val starter = l.firstOrNull { it.id == "starter-focus" }
        when {
            starter != null && l.size == 1 -> put(starter.copy(startMinute = Math.floorMod(at, 1440), minutes = 60))
            l.isEmpty() -> add(at, at + 60, Subjects.chosen(ctx).orEmpty())
        }
    }

    /** Kon's button: a block of an hour at the best hour, or the nearest free one. */
    private suspend fun best() {
        val i = WebState.input(ctx)
        val by = IntArray(24)
        i.sessions.forEach { s -> by[java.time.Instant.ofEpochMilli(s.completedAtUtc - 900_000L).atZone(i.zone).hour] += 30 }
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
            "cam" -> DeskCheck.setWanted(ctx, on)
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
            "aloud", "block", "blocksleep", "nplan", "nend", "nworld", "nday", "pan" -> { Choices.set(ctx, k, on); if (k == "nworld" || k == "nday") Notes.daily(ctx) }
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
            "overlay" -> com.riziuzi.bamboo.ui.FloatHelper.go(ctx, com.riziuzi.bamboo.ui.Trip.POP_UP)
            "usage" -> AppGuard.ask(ctx)
            "checkin" -> ctx.startActivity(CheckInActivity.test(ctx).putExtra(CheckInActivity.EXTRA_FIRST, true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            else -> go(w)
        }
        VoiceLog.add("web:open:$w")
    }

    private suspend fun test(w: String) {
        when (w) {
            "checkin" -> ctx.startActivity(CheckInActivity.test(ctx).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            "alarm" -> ctx.startActivity(PushupGateActivity.test(ctx).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            "minute" -> if (FocusEngine.startTest(ctx, PlantShop.now(ctx).chosen) != null) { FocusService.start(ctx); js("APP.go('home')") }
            "block" -> ctx.startActivity(HoldActivity.test(ctx).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            "notes" -> Notes.all(ctx)
            "onboarding" -> js("APP.go('hello')")
            "story" -> js("APP.go('home','first')")
            else -> go(w)
        }
    }
}
