package com.riziuzi.bamboo.ui

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.riziuzi.bamboo.core.BlockStatus
import com.riziuzi.bamboo.core.BlockType
import com.riziuzi.bamboo.core.Rules
import com.riziuzi.bamboo.data.BambooDb
import com.riziuzi.bamboo.data.BlockRow
import com.riziuzi.bamboo.data.SessionRow
import com.riziuzi.bamboo.desk.DeskCheck
import com.riziuzi.bamboo.desk.DeskPhotos
import com.riziuzi.bamboo.focus.Attendance
import com.riziuzi.bamboo.focus.CheckIns
import com.riziuzi.bamboo.focus.FocusEngine
import com.riziuzi.bamboo.focus.FocusService
import com.riziuzi.bamboo.focus.FocusTiming
import com.riziuzi.bamboo.focus.Notifications
import com.riziuzi.bamboo.plan.DayPlan
import com.riziuzi.bamboo.sleep.SleepEngine
import com.riziuzi.bamboo.sleep.SleepService
import com.riziuzi.bamboo.text.Subjects
import com.riziuzi.bamboo.ui.home.Ambience
import com.riziuzi.bamboo.ui.home.CamMark
import com.riziuzi.bamboo.ui.home.CheckBubbles
import com.riziuzi.bamboo.ui.home.SessionDots
import com.riziuzi.bamboo.ui.home.CoinChip
import com.riziuzi.bamboo.ui.home.FocusClock
import com.riziuzi.bamboo.ui.home.GiveUpDialog
import com.riziuzi.bamboo.ui.home.GraceCancel
import com.riziuzi.bamboo.ui.home.HomeSettings
import com.riziuzi.bamboo.ui.home.HomeStage
import com.riziuzi.bamboo.ui.home.PlantPicker
import com.riziuzi.bamboo.ui.home.ResultView
import com.riziuzi.bamboo.ui.home.SoundButton
import com.riziuzi.bamboo.ui.home.StartPill
import com.riziuzi.bamboo.ui.home.StopPause
import com.riziuzi.bamboo.ui.home.TagLine
import com.riziuzi.bamboo.ui.home.TimerDial
import com.riziuzi.bamboo.ui.home.TapeDial
import com.riziuzi.bamboo.ui.home.SleepSymbols
import androidx.compose.runtime.key
import androidx.compose.foundation.layout.offset
import androidx.compose.material.icons.rounded.PhoneAndroid
import com.riziuzi.bamboo.ui.home.TitleField
import com.riziuzi.bamboo.ui.lanterns.LanternArt.smooth
import com.riziuzi.bamboo.ui.lanterns.LanternDay
import com.riziuzi.bamboo.ui.lanterns.minuteOf
import com.riziuzi.bamboo.ui.plants.PlantShop
import com.riziuzi.bamboo.ui.plants.PlantSpecies
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

private fun uiPrefs(ctx: Context) = ctx.getSharedPreferences("ui", Context.MODE_PRIVATE)

/** "1:59:42" or "24:13". */
fun clock(ms: Long): String {
    val s = (ms.coerceAtLeast(0) + 999) / 1000
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%02d:%02d".format(m, sec)
}

/** A count-up time ("04:13"), rounded down (a stopwatch never shows a second it hasn't reached). */
private fun elapsed(ms: Long): String = clock((ms.coerceAtLeast(0) / 1000) * 1000 - 999)

/** How the grove looks: idle (sunlit), night (sleep chosen), focus (dived into the land) or sleeping. */
enum class Look { IDLE, NIGHT, FOCUS, SLEEP }

/**
 * The look the grove had last time. A reopened Bamboo starts in these colours before the database has answered,
 * so it never flashes the idle grove over a running block (handbook Ch 18.8).
 */
fun savedLook(ctx: Context): Look =
    runCatching { Look.valueOf(uiPrefs(ctx).getString("homeLook", null) ?: Look.IDLE.name) }.getOrDefault(Look.IDLE)

/** What the lower half of the grove shows. WAIT = nothing yet (only before the very first read). */
private enum class Part { WAIT, IDLE, FOCUS, SLEEP }

private val PendingSleepSaver = Saver<MutableState<SleepPlan?>, List<Int>>(
    save = { s -> s.value?.let { listOf(if (it.nap) 1 else 0, it.wakeMinuteOfDay, it.napMinutes) } },
    restore = { l -> mutableStateOf<SleepPlan?>(SleepPlan(l[0] == 1, l[1], l[2])) },
)

/**
 * The home (final home, creativity/final-home/REQUIREMENTS.md): the day as a lantern arc (or a Saturn ring) over
 * the island with the chosen plant; a timer to slide and one Start button. Starting dives into the land, where only
 * the plant (and a scheduled block's lantern) stays, with the timer, Stop and Pause.
 */
@Composable
fun GroveScreen(
    onRunningChange: (Boolean) -> Unit,
    onNightChange: (Boolean) -> Unit = {},
    onOverlayChange: (Boolean) -> Unit = {},
) {
    val ctx = LocalContext.current
    val dao = remember { BambooDb.get(ctx).dao() }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current

    // Local-first (Ch 18.5): what the phone's database said last is on screen in the first frame.
    val latestL = rememberLocal("latestBlock", eager = true) { dao.latestBlock() }
    val activeL = rememberLocal("active", eager = true) { dao.activeFlow() }
    val coinsL = rememberLocal("coins", eager = true) { dao.coinBalance() }
    val planItems = rememberLocal("plan", eager = true) { dao.planFlow() }?.value ?: emptyList()
    val tagsL = rememberLocal("tags", eager = true) { dao.tagsFlow() }
    val loaded = latestL != null && activeL != null
    val latest = latestL?.value
    val active = activeL?.value
    val sessionsOf = latest?.clientEventId
    val sessions = rememberLocal("sessions:$sessionsOf") {
        if (sessionsOf == null) flowOf(emptyList()) else dao.sessionsOfFlow(sessionsOf)
    }?.value ?: emptyList()
    val shelf = remember { PlantShop.state(ctx) }.collectAsState().value ?: PlantShop.now(ctx)
    val settings = remember { HomeSettings.state(ctx) }.collectAsState().value ?: HomeSettings.now(ctx)
    val pause = remember { FocusEngine.pauseState(ctx) }.collectAsState().value

    val prefs = remember { uiPrefs(ctx) }
    var minutes by rememberSaveable { mutableIntStateOf(prefs.getInt("minutes", 60).let { if (it <= 0) 0 else Rules.snapMinutes(it) }) }
    var title by rememberSaveable { mutableStateOf(prefs.getString("title", "") ?: "") }
    // A planned slot of today picked from the tag sheet for the next session started by hand (E3).
    var slotId by rememberSaveable { mutableStateOf(prefs.getString("slot", null)) }
    /** The lantern just pulled down off the arc to start (until its block has its slot written). */
    var pulledSlot by remember { mutableStateOf<String?>(null) }
    var dismissed by remember { mutableStateOf(prefs.getString("dismissedResult", null)) }
    var cancelledAt by remember { mutableLongStateOf(prefs.getLong("cancelledAt", 0L)) }
    // The one-minute test block whose result was just closed: hidden at once, then removed (FocusEngine.discardTest).
    var testGone by remember { mutableStateOf<String?>(null) }
    var showSheet by rememberSaveable { mutableStateOf(false) }
    var showSleepSheet by rememberSaveable { mutableStateOf(false) }
    var showPlants by rememberSaveable { mutableStateOf(false) }
    var plantNote by remember { mutableStateOf<String?>(null) }
    var achievement by remember { mutableStateOf<String?>(null) }
    var mode by rememberSaveable { mutableStateOf(prefs.getString("mode", BlockType.FOCUS.name) ?: BlockType.FOCUS.name) }
    var plan by remember {
        mutableStateOf(SleepPlan(prefs.getBoolean("nap", false), prefs.getInt("wakeMinute", 6 * 60 + 30), prefs.getInt("napMinutes", 30)))
    }
    var endSheet by rememberSaveable { mutableStateOf(false) }
    var pendingStart by rememberSaveable { mutableStateOf<Int?>(null) }
    var pendingSleep by rememberSaveable(saver = PendingSleepSaver) { mutableStateOf<SleepPlan?>(null) }
    // The permission gate (Ch 18.2) opens before a block when something it needs is off.
    var gate by rememberSaveable { mutableStateOf<GatePurpose?>(null) }
    // Tags (Ch 18.6): the tag picked here is the check-in's guess when an answer names no subject.
    val tags = tagsL?.value
    var chosenTag by remember { mutableStateOf(Subjects.chosen(ctx)) }
    var showTags by rememberSaveable { mutableStateOf(false) }
    // Today's desk photos, opened from the camera bubble while a block runs (round 15: the Desk section went).
    var showPhotos by rememberSaveable { mutableStateOf(false) }
    var deskWanted by remember { mutableStateOf(DeskCheck.wanted(ctx)) }
    val chosenRow = tags?.firstOrNull { it.name == chosenTag }
    // A quiet 2-second note at the top ("Cancelled · nothing was counted").
    var pill by remember { mutableStateOf<String?>(null) }

    // ----- what the grove shows -----
    val dbRunning = latest?.status == BlockStatus.IN_PROGRESS.name
    val lastLook = remember { savedLook(ctx) }
    val look = when {
        // Before the very first read (a cold start): last time's look, so a running block is not shown as idle.
        !loaded -> if (lastLook == Look.FOCUS || lastLook == Look.SLEEP) lastLook else if (mode == BlockType.SLEEP_WAKE.name) Look.NIGHT else Look.IDLE
        dbRunning && latest?.blockType == BlockType.SLEEP_WAKE.name -> Look.SLEEP
        dbRunning -> Look.FOCUS
        mode == BlockType.SLEEP_WAKE.name -> Look.NIGHT
        else -> Look.IDLE
    }
    LaunchedEffect(look, loaded) { if (loaded) prefs.edit().putString("homeLook", look.name).apply() }
    val running = look == Look.FOCUS || look == Look.SLEEP
    val night = look == Look.NIGHT || look == Look.SLEEP
    LaunchedEffect(running) {
        onRunningChange(running)
        if (!running) endSheet = false // the block ended by itself while the dialog was open
    }
    LaunchedEffect(night) { onNightChange(night) }
    // A sheet or the gate is over the grove: the side panel's edge swipe steps aside so it can't catch their taps.
    val overlay = showTags || gate != null || showPlants || showPhotos
    LaunchedEffect(overlay) { onOverlayChange(overlay) }

    // The running block, kept for the moment its controls fade out after it ends.
    val runningBlock = latest?.takeIf { dbRunning }
    var lastRunning by remember { mutableStateOf(runningBlock) }
    var lastActive by remember { mutableStateOf(active) }
    SideEffect {
        if (runningBlock != null) lastRunning = runningBlock
        if (active != null) lastActive = active
    }

    // Put a running block back on track when the app opens (the phone may have stopped the service).
    LaunchedEffect(Unit) {
        if (FocusEngine.recover(ctx) != null) FocusService.start(ctx)
        if (SleepEngine.recover(ctx) != null) SleepService.start(ctx)
        // Day 1 gets the starter plan (Ch 1); the next planned block's alarms are set again.
        DayPlan.seedIfNew(ctx)
        DayPlan.reschedule(ctx)
        // Round 14 (plan A): runs pulled off the arc before the database knew their planned copy learn it now.
        DayPlan.linkOldRuns(ctx, prefs)
        Subjects.seedIfNew(ctx)
    }

    // ----- the day -----
    val lanterns = remember(planItems) { LanternDay.fromPlan(planItems) }
    val focusSlots = remember(planItems) { planItems.filter { it.blockType == BlockType.FOCUS.name }.sortedBy { it.startMinute } }
    val slot = slotId?.let { id -> focusSlots.firstOrNull { it.id == id } }

    fun beginSleep(p: SleepPlan) {
        plan = p
        prefs.edit().putBoolean("nap", p.nap).putInt("wakeMinute", p.wakeMinuteOfDay).putInt("napMinutes", p.napMinutes).apply()
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        scope.launch {
            SleepEngine.start(ctx, p.wakeAt(System.currentTimeMillis()), p.nap)
            SleepService.start(ctx)
        }
    }

    fun requestSleep(p: SleepPlan) {
        if (gateReady(ctx, GatePurpose.SLEEP)) beginSleep(p) else {
            pendingSleep = p
            gate = GatePurpose.SLEEP
        }
    }

    // Start focus (Ch 18.3): a firm haptic and a soft chime at the tap; the view dives into the land (G1–G3).
    // One block grows one plant: the picked slot's, or the one chosen in the plant sheet (C10).
    fun begin(m: Int, desk: Boolean = DeskCheck.wanted(ctx), picked: com.riziuzi.bamboo.data.PlanItem? = slot) {
        minutes = m
        prefs.edit().putInt("minutes", m).apply()
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        UiSounds.start(ctx)
        val s = picked
        val plant = s?.plant ?: shelf.chosen
        val name = title.trim().ifEmpty { s?.let { DayPlan.title(it) } ?: "" }.ifEmpty { null }
        slotId = null
        prefs.edit().remove("slot").apply()
        scope.launch {
            // Round 14 (plan A): the run says which planned copy it was for, early, on time or late.
            val id = FocusEngine.start(ctx, m, plant = plant, title = name, planRef = s?.let { DayPlan.ref(it.id) })
            if (s != null) {
                prefs.edit().putString("slot:$id", s.id).apply()
                DayPlan.takeByHand(ctx, s)
            }
            PlantShop.markUsed(ctx, plant)
            FocusService.start(ctx)
            // The desk camera has to start now, while Bamboo is on screen (Android's rule for the camera).
            if (desk) DeskCheck.start(ctx, id)
        }
    }

    var lastStartTap by remember { mutableLongStateOf(0L) }
    fun requestStart(m: Int, picked: com.riziuzi.bamboo.data.PlanItem? = slot) {
        val t = SystemClock.uptimeMillis()
        if (t - lastStartTap < 250) return // a quick double tap starts once (step 31)
        lastStartTap = t
        val purpose = if (DeskCheck.wanted(ctx)) GatePurpose.FOCUS_DESK else GatePurpose.FOCUS
        if (gateReady(ctx, purpose)) begin(m, picked = picked) else {
            pendingStart = m
            gate = purpose
        }
    }

    // "Cancel (9)": in the first seconds the block is removed as if it never started (Ch 18.3 step 23).
    fun cancelInGrace() {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        UiSounds.cancel(ctx)
        val t = System.currentTimeMillis()
        cancelledAt = t
        prefs.edit().putLong("cancelledAt", t).apply()
        // A planned block started early and cancelled at once is given back: it still starts at its own time today.
        val gaveBack = (runningBlock ?: lastRunning)?.let { b -> prefs.getString("slot:${b.clientEventId}", null) }
        FocusService.cancel(ctx)
        if (gaveBack != null) {
            DayPlan.untake(ctx, gaveBack)
            pulledSlot = null
            scope.launch { DayPlan.reschedule(ctx) }
        }
        pill = "Cancelled · nothing was counted"
    }

    // The clock: every second while a block runs, every 15 s for the arc's bulb otherwise; it rests in the
    // background (Ch 18.3 step 49).
    val visible = rememberStarted()
    val tick by produceState(System.currentTimeMillis(), running, visible) {
        if (!visible) return@produceState
        while (true) {
            value = System.currentTimeMillis()
            if (Motion.calm) break
            delay(if (running) 1000 else 15_000)
        }
    }
    // Tests stop the ticker (calm mode); then the time is read whenever the screen redraws.
    val now = if (Motion.calm) System.currentTimeMillis() else tick

    // ----- the result of a block that just ended -----
    val ended = latest?.takeIf {
        loaded && it.status != BlockStatus.IN_PROGRESS.name && it.clientEventId != dismissed && it.clientEventId != testGone &&
            (it.endedAtUtc ?: 0L) > maxOf(System.currentTimeMillis() - 12 * 3_600_000L, cancelledAt)
    }
    val focusResult = ended?.takeIf { it.blockType == BlockType.FOCUS.name }
    fun dismissResult(e: BlockRow) {
        if (FocusEngine.isTest(ctx, e.clientEventId)) {
            // A test leaves nothing behind; the result closed is the last of it.
            testGone = e.clientEventId
            achievement = null
            scope.launch { FocusEngine.discardTest(ctx) }
            return
        }
        dismissed = e.clientEventId
        prefs.edit().putString("dismissedResult", e.clientEventId).apply()
        achievement = null
    }
    // The first finished study session earns the Fiddlehead Fern (C5).
    LaunchedEffect(focusResult?.clientEventId) {
        if (focusResult != null && !FocusEngine.isTest(ctx, focusResult.clientEventId) && PlantShop.checkFirstSession(ctx)) achievement = "New plant · ${PlantSpecies.of(PlantSpecies.FIDDLEHEAD_FERN).name}"
    }

    // ----- the dive (G1–G5): 1.1 s in, 0.9 s back out; a reopened app starts where it was -----
    val diveTarget = if (look == Look.FOCUS || focusResult != null) 1f else 0f
    val dive = remember { Animatable(diveTarget) }
    LaunchedEffect(diveTarget) {
        if (dive.value != diveTarget) dive.animateTo(diveTarget, tween(if (diveTarget > 0.5f) 1100 else 900, easing = LinearEasing))
    }
    val nightLook by animateFloatAsState(if (night) 1f else 0f, tween(420), label = "night")

    val shownBlock = runningBlock ?: lastRunning
    // The block the land shows: the running one, or the one whose result is up, or (fading out) the last one.
    val landBlock = (if (look == Look.FOCUS) shownBlock else focusResult ?: lastRunning)?.takeIf { it.blockType == BlockType.FOCUS.name }
    // Read every time (not remembered): a block pulled off the arc gets its slot written a moment after it starts,
    // and the lantern that was pulled is the one that glides down even in that moment.
    val linkedSlot = landBlock?.let { b ->
        (b.planRef ?: b.queueId)?.substringBefore("@") ?: prefs.getString("slot:${b.clientEventId}", null)
            ?: pulledSlot?.takeIf { b.startedAtUtc > System.currentTimeMillis() - 60_000L }
    }
    val focusLantern = linkedSlot?.let { id -> lanterns.firstOrNull { it.id == id } }
    val a = active ?: lastActive
    val part = when {
        !loaded -> Part.WAIT
        look == Look.SLEEP -> Part.SLEEP
        look == Look.FOCUS -> Part.FOCUS
        else -> Part.IDLE
    }

    // The plant on the stage.
    val showLand = dive.value > 0.001f && landBlock != null && (look == Look.FOCUS || focusResult != null || dive.targetValue < 0.5f)
    val species = PlantSpecies.of(
        when {
            showLand && (look == Look.FOCUS || focusResult != null) -> landBlock!!.plant
            else -> slot?.plant ?: shelf.chosen
        },
    )
    val completed = focusResult?.status == BlockStatus.COMPLETED.name
    val progress = when {
        look == Look.FOCUS && landBlock != null -> FocusEngine.growth(landBlock, a, pause, now)
        focusResult != null -> if (completed) 100f else Rules.growth(
            focusResult.plannedMinutes, (focusResult.endedAtUtc ?: focusResult.startedAtUtc) - focusResult.startedAtUtc, focusResult.sessionMs,
        )
        else -> 100f
    }

    // The focus sound (F5): only while a focus block runs and is not paused.
    val paused = pause != null && pause.blockId == landBlock?.clientEventId
    LaunchedEffect(look == Look.FOCUS && !paused && settings.soundOn, settings.sound) {
        if (look == Look.FOCUS && !paused && settings.soundOn) Ambience.play(ctx, settings.sound) else Ambience.stop()
    }

    val chrome = 1f - smooth(0f, 0.25f, dive.value)
    val forest = smooth(0.55f, 1f, dive.value)
    val tagName = slot?.let { DayPlan.title(it) } ?: if (tags != null) chosenRow?.name else chosenTag
    // Unanswered check-ins today: red on the arc (read again as blocks end and every quarter hour).
    var redVersion by remember { mutableIntStateOf(0) }
    val missedToday = remember(latest?.status, now / 900_000L, redVersion) { Attendance.redToday(ctx, now) }

    // ----- round 10: the lantern arc's moves write the day plan that Schedule reads -----
    var skipVersion by remember { mutableIntStateOf(0) }
    val skippedToday = remember(planItems, skipVersion, now / 3_600_000L) { DayPlan.skippedToday(ctx, planItems) }
    var addAt by remember { mutableStateOf<Int?>(null) }
    val habitDay = remember(now / 3_600_000L) { Rules.habitDay(now, java.time.ZoneId.systemDefault()).toString() }
    val todayBlocks = rememberLocal("blocksOn:$habitDay") { dao.blocksOn(habitDay) }?.value ?: emptyList()
    fun runOf(id: String): BlockRow? = todayBlocks.lastOrNull { b ->
        (b.planRef ?: b.queueId)?.substringBefore("@") == id || prefs.getString("slot:${b.clientEventId}", null) == id
    }
    // Round 12 (your close): a block removed from the plan today after it was done keeps its lantern in today's sky.
    val goneDone = remember(planItems, todayBlocks) {
        DayPlan.goneToday(ctx).filter { g -> planItems.none { it.id == g.id } && runOf(g.id)?.let { it.status != BlockStatus.MISSED.name } == true }
    }
    // What the arc shows is what happened: a focus block started early (pulled down, or from the tag sheet) hangs and
    // lights at the time it really ran, and rises when it really ended, not at its planned time.
    val shownLanterns = remember(lanterns, goneDone, todayBlocks, now / 60_000L) {
        (if (goneDone.isEmpty()) lanterns else lanterns + LanternDay.fromPlan(goneDone)).map { l ->
            if (l.kind != com.riziuzi.bamboo.ui.lanterns.LanternKind.FOCUS) return@map l
            val run = runOf(l.id)?.takeIf { it.status != BlockStatus.MISSED.name } ?: return@map l
            val s = minuteOf(run.startedAtUtc).toInt()
            val e = run.endedAtUtc?.let { minuteOf(it).toInt() } ?: (s + (l.end - l.start))
            if (s < 360) l else l.copy(start = s, end = maxOf(e, s + 1))
        }
    }
    // Round 12 (your close): a block whose time has passed and was never done (phone off, Rest, or just not started)
    // doesn't rise as if it had been: it stays on its string, grey and unlit, until midnight.
    // Round 13 (your note): nor does it light and fill during its own time when nothing started (the app wasn't there
    // at 9, so the 9 o'clock block never began): two minutes in with no run, it is grey too, until it is pulled down.
    // A run that ended with nothing in it (stopped before a single check-in) counts as not done.
    val notDone = remember(shownLanterns, todayBlocks, skippedToday, now / 60_000L) {
        val m = minuteOf(now)
        shownLanterns.filter { l ->
            if (l.id in skippedToday) return@filter false
            val run = runOf(l.id)?.takeIf { it.status != BlockStatus.MISSED.name }
            val did = run != null && (run.status == BlockStatus.IN_PROGRESS.name || run.status == BlockStatus.COMPLETED.name || run.completedSessions > 0)
            when {
                m >= l.end -> !did
                m >= l.start + 2 -> run == null
                else -> false
            }
        }.map { it.id }.toSet()
    }
    fun arcInfo(id: String): com.riziuzi.bamboo.ui.home.ArcInfo? {
        val item = planItems.firstOrNull { it.id == id } ?: return null
        val focus = item.blockType == BlockType.FOCUS.name
        val run = runOf(id)
        val total = if (focus) run?.targetSessions ?: Rules.sessionsFor(item.minutes, Rules.GAP) else 0
        val done = run?.completedSessions ?: 0
        val what = when {
            run != null -> {
                val mins = (((run.endedAtUtc ?: now) - run.startedAtUtc) / 60_000L).toInt().coerceAtLeast(0)
                if (focus) "${lengthLabel(mins)} · $done of $total check-ins" else lengthLabel(mins)
            }
            id in skippedToday -> "Skipped today"
            id in notDone -> "Not done"
            else -> null
        }
        return com.riziuzi.bamboo.ui.home.ArcInfo(DayPlan.title(item), "${DayPlan.label(item.startMinute)} – ${DayPlan.label(DayPlan.endMinute(item))}", done, total, what)
    }
    fun arcMove(id: String, m: Int): String? {
        val item = planItems.firstOrNull { it.id == id } ?: return "Not in the plan"
        val moved = item.copy(startMinute = m)
        DayPlan.overlap(planItems, moved)?.let { return "Overlaps ${DayPlan.title(it).lowercase()} ${DayPlan.label(it.startMinute)}" }
        scope.launch {
            dao.putPlanItem(moved)
            DayPlan.reschedule(ctx)
        }
        return null
    }
    fun arcPull(id: String) {
        val item = planItems.firstOrNull { it.id == id && it.blockType == BlockType.FOCUS.name } ?: return
        if (part != Part.IDLE || mode != BlockType.FOCUS.name) return
        // Round 15: a grey lantern that had been skipped (its time passed) is pulled down to do it late: not skipped now.
        if (id in skippedToday) { DayPlan.unskip(ctx, item); skipVersion++ }
        slotId = id
        pulledSlot = id
        prefs.edit().putString("slot", id).apply()
        requestStart(item.minutes, picked = item)
    }
    fun arcSkip(id: String, skip: Boolean) {
        val item = planItems.firstOrNull { it.id == id } ?: return
        if (skip) DayPlan.skipToday(ctx, item) else DayPlan.unskip(ctx, item)
        skipVersion++
        scope.launch { DayPlan.reschedule(ctx) }
    }
    fun arcRed(span: Pair<Float, Float>, yes: Boolean) {
        val day = java.time.LocalDate.now().atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        val keys = Attendance.all(ctx).filter { m ->
            m.answer == null && (m.fromMs - day) / 60_000f < span.second + 1f && (m.toMs - day) / 60_000f > span.first - 1f
        }.map { it.key }
        scope.launch {
            keys.forEach { Attendance.answer(ctx, it, yes) }
            redVersion++
        }
    }
    val arcActions = com.riziuzi.bamboo.ui.home.ArcActions(
        info = { arcInfo(it) },
        onMove = { id, m -> arcMove(id, m) },
        onPull = { arcPull(it) },
        onSkip = { arcSkip(it, true) },
        onUndo = { arcSkip(it, false) },
        onAdd = { addAt = it },
        onRed = { span, yes -> arcRed(span, yes) },
    )
    val tagTone = slot?.let { s -> lanterns.firstOrNull { it.id == s.id }?.tone } ?: chosenRow?.let { tagColor(it.color) }
    // The arc's touch state, kept here so the controls under the bubble can sink with it when the arc comes close.
    val arcTouch = remember { com.riziuzi.bamboo.ui.home.ArcTouch() }
    var groveH by remember { mutableIntStateOf(0) }

    Box(Modifier.fillMaxSize().onSizeChanged { groveH = it.height }.testTag("grove")) {
        HomeStage(
            minute = minuteOf(now),
            blocks = shownLanterns,
            ring = settings.dayView == HomeSettings.DayView.RING,
            dive = dive.value,
            nightLook = nightLook,
            species = species,
            progress = progress,
            withered = focusResult != null && !completed,
            focus = focusLantern?.takeIf { showLand },
            focusLit = (landBlock?.completedSessions ?: 0).toFloat(),
            onPlantTap = if (part == Part.IDLE && mode == BlockType.FOCUS.name) ({ showPlants = true }) else null,
            missed = missedToday,
            actions = arcActions.takeIf { part == Part.IDLE },
            skipped = skippedToday,
            touch = arcTouch,
            notDone = notDone,
        )
        addAt?.let { m -> PlanSheet(null, planItems, onDismiss = { addAt = null }, startAt = m) }

        // ----- idle: top bar and the timer (they fade first when a block starts, G1) -----
        if (chrome > 0.01f && part != Part.SLEEP && part != Part.WAIT) {
            val interactive = part == Part.IDLE
            Box(Modifier.fillMaxSize().alpha(chrome)) {
                IdleTopBar(
                    tagName = tagName, tagColor = tagTone, onTags = if (interactive) ({ showTags = true }) else null,
                    title = title, onTitle = { title = it; prefs.edit().putString("title", it).apply() },
                    coins = coinsL?.value, showTag = mode == BlockType.FOCUS.name,
                    menu = { MenuButton(tint = Color.White, enabled = interactive) },
                    badge = { TestBadge(Modifier.padding(top = 14.dp, end = 8.dp)) },
                    modifier = Modifier.align(Alignment.TopCenter),
                )
                IdleBottom(
                    mode = mode,
                    onMode = {
                        mode = it
                        prefs.edit().putString("mode", it).apply()
                    },
                    plan = plan,
                    now = now,
                    minutes = minutes,
                    onMinutes = {
                        minutes = it
                        prefs.edit().putInt("minutes", it).apply()
                    },
                    onTimerTap = { showSheet = true },
                    onPlan = { p ->
                        plan = p
                        prefs.edit().putBoolean("nap", p.nap).putInt("wakeMinute", p.wakeMinuteOfDay).putInt("napMinutes", p.napMinutes).apply()
                    },
                    onStartFocus = { if (interactive) requestStart(minutes) },
                    onStartSleep = { if (interactive) requestSleep(plan) },
                    // Round 12 (your note): with the arc close the bubble sinks to half, and these go down with it.
                    modifier = Modifier.align(Alignment.BottomCenter).graphicsLayer { translationY = arcTouch.zoom * 0.44f * groveH }
                        .navigationBarsPadding().padding(bottom = 14.dp),
                )
            }
        }
        if (part == Part.WAIT) SlowNote(true, Modifier.align(Alignment.Center))

        // ----- focus: the land, the timer, Stop and Pause (F1–F12) -----
        val hud = landBlock?.takeIf { focusResult == null }
        if (forest > 0.01f && hud != null) {
            val stopwatch = hud.plannedMinutes <= 0
            val listening = a?.awaitingVoiceReply == true && look == Look.FOCUS
            val sessionEnd = a?.sessionEndsAtUtc ?: (hud.startedAtUtc + hud.sessionMs)
            val shown = FocusEngine.shownMs(hud, a, pause, now)
            FocusHud(
                alpha = forest,
                tagName = Subjects.chosen(ctx) ?: chosenTag,
                tagColor = chosenRow?.let { tagColor(it.color) },
                title = hud.title,
                sessions = hud.targetSessions,
                sessionsDone = hud.completedSessions,
                stopwatch = stopwatch,
                time = if (stopwatch) elapsed(shown) else clock(shown),
                voiceDue = run {
                    val index = a?.sessionIndex ?: hud.completedSessions
                    val len = Rules.sessionLengthMs(hud.plannedMinutes, index, hud.sessionMs, Rules.GAP).coerceAtLeast(1L)
                    val left = if (paused) pause?.leftMs ?: len else sessionEnd - now
                    (1f - left.toFloat() / len).coerceIn(0f, 1f)
                },
                cam = if (DeskCheck.blockId(ctx) != hud.clientEventId) null else when (DeskCheck.log(ctx).lastOrNull()?.result) {
                    "yes" -> CamMark.SEEN
                    "no" -> CamMark.MISSED
                    else -> CamMark.WAITING
                },
                pausedLeft = if (paused) clock(FocusEngine.PAUSE_LIMIT_MS - (now - (pause?.pausedAtUtc ?: now))) else null,
                listening = listening,
                onListen = { a?.let { CheckIns.reopen(ctx, it.blockId, it.sessionIndex) } },
                graceLeft = if (hud.queueId == null && look == Look.FOCUS) FocusEngine.graceLeftSeconds(hud.startedAtUtc, now, FocusTiming.graceMs(ctx)) else 0,
                paused = paused,
                soundOn = settings.soundOn,
                onCancel = { cancelInGrace() },
                onStop = { endSheet = true },
                onPause = {
                    if (listening) pill = "Answer the check-in first" else {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        FocusService.pause(ctx)
                    }
                },
                onResume = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    FocusService.resume(ctx)
                },
                onSound = {
                    val on = !settings.soundOn
                    HomeSettings.setSoundOn(ctx, on)
                    pill = when {
                        !on -> "Sound off"
                        HomeSettings.Sound.entries.size > 1 -> "Playing: ${settings.sound.label} · long-press to change"
                        else -> "Playing: ${settings.sound.label}"
                    }
                },
                onSoundChange = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    pill = "Playing: ${HomeSettings.nextSound(ctx).label}"
                },
                onCamera = { showPhotos = true },
            )
        }

        // ----- sleep running: the night grove with its own controls -----
        if (part == Part.SLEEP) {
            // No top bar while it runs; press and hold the ✕ to end it (no question: holding is the question).
            shownBlock?.let { b ->
                SleepNight(b, now, onEnd = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    SleepService.stop(ctx)
                })
            }
        }

        // ----- the result over the land (F10, F11) -----
        if (focusResult != null) {
            val focusedMs = (focusResult.endedAtUtc ?: focusResult.startedAtUtc) - focusResult.startedAtUtc
            ResultView(
                grown = completed,
                plantName = PlantSpecies.of(focusResult.plant).name,
                focused = lengthLabel((focusedMs / 60_000L).toInt().coerceAtLeast(0)).let { if (focusedMs < 60_000L) "${focusedMs / 1000} s" else it },
                coins = sessions.filter { it.blockId == focusResult.clientEventId }.sumOf { it.coinsAwarded },
                achievement = achievement,
                onDone = { dismissResult(focusResult) },
                modifier = Modifier.alpha(forest),
            )
            BackHandler { dismissResult(focusResult) }
        }
        val sleepResult = ended?.takeIf { it.blockType != BlockType.FOCUS.name }
        AnimatedVisibility(sleepResult != null, enter = fadeIn(tween(240)), exit = fadeOut(tween(200))) {
            val e = sleepResult ?: return@AnimatedVisibility
            SleepResultCard(e) { dismissResult(e) }
        }
        if (sleepResult != null) BackHandler { dismissResult(sleepResult) }

        val todayPhotos by produceState(emptyList<DeskPhotos.Photo>(), showPhotos) {
            if (!showPhotos) return@produceState
            val zone = java.time.ZoneId.systemDefault()
            val start = java.time.LocalDate.now(zone).atStartOfDay(zone).toInstant().toEpochMilli()
            value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { DeskPhotos.all(ctx).filter { it.timeMs >= start } }
        }
        DayPhotosSheet(if (showPhotos) java.time.LocalDate.now() else null, todayPhotos, onDismiss = { showPhotos = false })

        CalmPill(pill, onGone = { pill = null }, Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 64.dp))
        // The one-minute test (side panel › Test): a small test mark while it runs and while its result is up.
        val testShown = landBlock?.clientEventId?.takeIf { dive.value > 0.5f && FocusEngine.isTest(ctx, it) }
        if (testShown != null) TestMark(Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(top = 14.dp, end = 16.dp))

        // Stop asks first (F9). Sleep gets the same small question.
        val endBlock = shownBlock
        val sleeping = look == Look.SLEEP
        val done = endBlock?.completedSessions ?: 0
        val watch = endBlock?.plannedMinutes?.let { it <= 0 } == true
        GiveUpDialog(
            visible = endSheet && running,
            title = when {
                sleeping -> "End sleep now?"
                watch && done >= 1 -> "End the stopwatch?"
                else -> "Stop this block?"
            },
            body = when {
                sleeping -> "The alarm is turned off. No push-ups today."
                watch && done >= 1 -> "Your plant is grown. Your $done finished check-in${if (done == 1) "" else "s"} count."
                watch -> "A stopwatch plant needs ${Rules.STOPWATCH_GROW_MINUTES} minutes to grow. Its plant dries up."
                done == 0 -> "Its plant dries up."
                else -> "Its plant dries up. Your $done finished check-in${if (done == 1) "" else "s"} still count."
            },
            keep = if (sleeping) "Keep sleeping" else "No",
            end = when {
                sleeping -> "End sleep"
                watch && done >= 1 -> "End"
                else -> "Give up"
            },
            onKeep = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                endSheet = false
            },
            onEnd = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                endSheet = false
                if (sleeping) SleepService.stop(ctx) else FocusService.stop(ctx)
            },
        )
    }

    if (showSheet) {
        TimerSheet(
            minutes, onDismiss = { showSheet = false },
            onStart = {
                minutes = it
                requestStart(it)
            },
            desk = deskWanted,
            onDesk = {
                deskWanted = it
                DeskCheck.setWanted(ctx, it)
            },
        )
    }
    TagsSheet(
        visible = showTags,
        chosen = if (tags != null) chosenRow?.name else chosenTag,
        onChoose = { name ->
            Subjects.choose(ctx, name)
            chosenTag = name
            slotId = null
            prefs.edit().remove("slot").apply()
        },
        onDismiss = { showTags = false },
        slots = focusSlots.map { s ->
            SlotChoice(
                id = s.id, name = DayPlan.title(s), time = "${DayPlan.label(s.startMinute)} · ${lengthLabel(s.minutes)}",
                plant = PlantSpecies.of(s.plant).name, tone = lanterns.firstOrNull { it.id == s.id }?.tone ?: Bamboo.Emerald,
            )
        },
        pickedSlot = slotId,
        onPickSlot = { id ->
            slotId = id
            prefs.edit().putString("slot", id).apply()
            val s = focusSlots.firstOrNull { it.id == id } ?: return@TagsSheet
            s.subject?.let {
                Subjects.choose(ctx, it)
                chosenTag = it
            }
            minutes = Rules.snapMinutes(s.minutes)
        },
    )
    PlantPicker(
        visible = showPlants,
        shelf = shelf,
        coins = coinsL?.value ?: 0,
        onChoose = {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            PlantShop.choose(ctx, it)
            slotId = null
            prefs.edit().remove("slot").apply()
            showPlants = false
        },
        onSort = { PlantShop.setSort(ctx, it) },
        onBuy = { i ->
            scope.launch {
                plantNote = when (val r = PlantShop.buy(ctx, i)) {
                    PlantShop.Bought.Done -> "${PlantSpecies.of(i).name} is yours"
                    is PlantShop.Bought.Short -> "You need ${r.missing} more coins"
                    PlantShop.Bought.NotForSale -> null
                }
            }
        },
        onDismiss = {
            showPlants = false
            plantNote = null
        },
        note = plantNote,
    )
    AnimatedVisibility(
        gate != null,
        enter = slideInHorizontally(tween(300)) { it } + fadeIn(tween(200)),
        exit = slideOutHorizontally(tween(260)) { it } + fadeOut(tween(200)),
    ) {
        val purpose = gate ?: GatePurpose.REVIEW
        PermissionGate(
            purpose,
            onReady = {
                gate = null
                pendingStart?.let { begin(it) }
                pendingSleep?.let { beginSleep(it) }
                pendingStart = null
                pendingSleep = null
            },
            onQuit = {
                gate = null
                pendingStart = null
                pendingSleep = null
            },
            onWithoutDesk = {
                gate = null
                pendingStart?.let { begin(it, desk = false) }
                pendingStart = null
                pill = "Desk camera off for this block"
            },
        )
    }
    // The dialog is the top layer while it is open: Back closes it and the block keeps going.
    if (endSheet && running) BackHandler { endSheet = false }
}

/** The idle top bar (D1, D2): the menu, the tag and the session title at the top left, the coins at the right. */
@Composable
internal fun IdleTopBar(
    tagName: String?,
    tagColor: Color?,
    onTags: (() -> Unit)?,
    title: String,
    onTitle: (String) -> Unit,
    coins: Int?,
    showTag: Boolean,
    menu: @Composable () -> Unit,
    badge: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier.fillMaxWidth().statusBarsPadding().padding(start = 4.dp, end = 14.dp, top = 4.dp), verticalAlignment = Alignment.Top) {
        menu()
        Column(Modifier.weight(1f).padding(top = 6.dp)) {
            if (showTag) {
                TagLine(tagName, tagColor, onTags ?: {})
                TitleField(title, onTitle)
            }
        }
        badge()
        CoinChip(coins, Modifier.padding(top = 10.dp))
    }
}

/** A nap's lengths on the sleep dial: 5 minutes to 2 hours. */
internal val NapSteps: List<Int> = (5..120 step 5).toList()

/** "7 h 50 m" (or "20 m"): a short length for the sleep tab's symbol row. */
internal fun shortLength(minutes: Int): String = if (minutes < 60) "$minutes m" else "${minutes / 60} h ${"%02d".format(minutes % 60)} m"

/**
 * The idle controls at the bottom (D5–D10, round 3): the timer dial and Start, or on the sleep tab ☾ / zZ, the
 * wake-up time (or nap length) on the same kind of dial, its length and the ×10 push-ups as symbols, and Start;
 * then a small Focus · Sleep switch.
 */
@Composable
internal fun IdleBottom(
    mode: String,
    onMode: (String) -> Unit,
    plan: SleepPlan,
    now: Long,
    minutes: Int,
    onMinutes: (Int) -> Unit,
    onTimerTap: () -> Unit,
    onPlan: (SleepPlan) -> Unit,
    onStartFocus: () -> Unit,
    onStartSleep: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        if (mode == BlockType.SLEEP_WAKE.name) {
            NightNapSwitch(plan.nap) { onPlan(plan.copy(nap = it)) }
            val startPill: @Composable (Float) -> Unit = { show ->
                Spacer(Modifier.height(8.dp))
                StartPill(if (plan.nap) "Start nap" else "Start sleep", Bamboo.NightBottom, Modifier.alpha(1f - 0.55f * show).testTag("start-sleep"), onStartSleep)
            }
            key(plan.nap) {
                if (plan.nap) {
                    val i = NapSteps.indexOf(NapSteps.minBy { kotlin.math.abs(it - plan.napMinutes) })
                    TapeDial(
                        count = NapSteps.size, index = i,
                        onIndex = { onPlan(plan.copy(napMinutes = NapSteps[it])) },
                        text = { "%02d:00".format(NapSteps[it]) },
                        tall = { NapSteps[it] % 30 == 0 },
                        digitsTag = "wake-time",
                        modifier = Modifier.fillMaxWidth(),
                        rest = { SleepSymbols(true, shortLength(plan.napMinutes), com.riziuzi.bamboo.sleep.wakePushups()) },
                        below = startPill,
                    )
                } else {
                    val wakeAt = plan.wakeAt(now)
                    TapeDial(
                        count = 24 * 12, index = (plan.wakeMinuteOfDay / 5) % (24 * 12), wrap = true,
                        onIndex = { onPlan(plan.copy(wakeMinuteOfDay = it * 5)) },
                        text = { val m = it * 5; "${(m / 60 + 11) % 12 + 1}:${"%02d".format(m % 60)}" },
                        suffix = { if (it * 5 < 720) "AM" else "PM" },
                        tall = { (it * 5) % 60 == 0 },
                        digitsTag = "wake-time",
                        modifier = Modifier.fillMaxWidth(),
                        rest = { SleepSymbols(false, shortLength(((wakeAt - now) / 60_000L).toInt().coerceAtLeast(0)), com.riziuzi.bamboo.sleep.wakePushups()) },
                        below = startPill,
                    )
                }
            }
        } else {
            TimerDial(minutes, onMinutes, onTimerTap, Modifier.fillMaxWidth()) { show ->
                Spacer(Modifier.height(8.dp))
                StartPill(
                    if (minutes <= 0) "Start stopwatch" else "Start focus", Bamboo.IdleBottom,
                    Modifier.alpha(1f - 0.55f * show).testTag("start"), onStartFocus,
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        Box(Modifier.alpha(0.9f)) {
            Segmented(listOf("Focus", "Sleep"), if (mode == BlockType.SLEEP_WAKE.name) 1 else 0, light = false) {
                onMode(if (it == 1) BlockType.SLEEP_WAKE.name else BlockType.FOCUS.name)
            }
        }
    }
}

/**
 * The focus screen's few things (F1–F8), in symbols more than words: tag and title with the sessions as dots, the
 * sound, the time with the checks that are on as small bubbles, then Cancel or Stop and Pause.
 */
@Composable
internal fun BoxScope.FocusHud(
    alpha: Float,
    tagName: String?,
    tagColor: Color?,
    title: String?,
    sessions: Int,
    sessionsDone: Int,
    stopwatch: Boolean,
    time: String,
    voiceDue: Float,
    cam: CamMark?,
    pausedLeft: String?,
    listening: Boolean,
    onListen: () -> Unit,
    graceLeft: Int,
    paused: Boolean,
    soundOn: Boolean,
    onCancel: () -> Unit,
    onStop: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onSound: () -> Unit,
    onSoundChange: () -> Unit,
    onCamera: (() -> Unit)? = null,
) {
    Box(Modifier.fillMaxSize().alpha(alpha)) {
        Row(Modifier.align(Alignment.TopCenter).fillMaxWidth().statusBarsPadding().padding(start = 14.dp, end = 16.dp, top = 10.dp), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                TagLine(tagName ?: "Focus", tagColor, onClick = null)
                if (!title.isNullOrBlank()) {
                    Text(title, fontSize = 13.sp, color = Color.White.copy(alpha = 0.85f), modifier = Modifier.padding(start = 6.dp).testTag("focus-title"))
                }
                SessionDots(sessions, sessionsDone, stopwatch, Modifier.padding(start = 8.dp, top = 6.dp))
            }
            SoundButton(soundOn, onSound, onSoundChange)
        }
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(bottom = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (listening) ListeningNote(onListen) else {
                FocusClock(time, paused, Modifier.fillMaxWidth())
                Spacer(Modifier.height(6.dp))
                CheckBubbles(voiceDue, cam, pausedLeft, onCamera = onCamera)
            }
            Spacer(Modifier.height(22.dp))
            Box(Modifier.height(80.dp), contentAlignment = Alignment.TopCenter) {
                Crossfade(graceLeft > 0, animationSpec = tween(200), label = "grace") { inGrace ->
                    if (inGrace) Box(Modifier.padding(top = 4.dp)) { GraceCancel(graceLeft, onCancel) }
                    else StopPause(paused, onStop, onPause, onResume)
                }
            }
        }
    }
}

/** ☾ night or zZ nap: two small round choices above the sleep dial. */
@Composable
internal fun NightNapSwitch(nap: Boolean, onNap: (Boolean) -> Unit) {
    Row(Modifier.padding(bottom = 2.dp).testTag("night-nap"), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        listOf(false, true).forEach { isNap ->
            val on = nap == isNap
            val col = if (on) Color.White else Color.White.copy(alpha = 0.45f)
            Box(
                Modifier.size(32.dp).clip(CircleShape).background(Color.White.copy(alpha = if (on) 0.16f else 0f))
                    .clickable { onNap(isNap) }.testTag(if (isNap) "seg-nap" else "seg-night-sleep"),
                contentAlignment = Alignment.Center,
            ) {
                if (isNap) com.riziuzi.bamboo.ui.home.ZzGlyph(17.dp, col) else com.riziuzi.bamboo.ui.home.MoonGlyph(17.dp, col)
            }
        }
    }
}

@Composable
private fun Pill(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(
        modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.16f))
            .border(1.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(50))
            .clickable(onClick = onClick).padding(start = 16.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, color = Color.White, style = MaterialTheme.typography.labelLarge)
        Spacer(Modifier.width(4.dp))
        Icon(Icons.Rounded.ExpandMore, contentDescription = "Change", tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun ListeningNote(onOpen: () -> Unit) {
    val ring by breathe(0.35f, 1f, 1400, "mic")
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clip(RoundedCornerShape(20.dp)).clickable(onClick = onOpen).padding(12.dp).testTag("listening"),
    ) {
        Box(
            Modifier.size(52.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.12f + 0.12f * ring)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = Color.White)
        }
        Spacer(Modifier.height(10.dp))
        Text("Check-in time", style = MaterialTheme.typography.titleMedium, color = Color.White)
        Text(
            "Which subject or activity did you work on? Tap to answer.",
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.8f),
            textAlign = TextAlign.Center,
        )
    }
}

/** A finished sleep: the result card as before (focus blocks end on the land instead). */
@Composable
private fun SleepResultCard(block: BlockRow, onDone: () -> Unit) {
    val (title, text) = Notifications.resultText(block)
    // The shade takes every tap while the card is up, so nothing underneath can be pressed by mistake (Ch 18.5 step 19).
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.fillMaxWidth(0.86f).clip(RoundedCornerShape(24.dp)).background(Bamboo.Card).padding(24.dp).testTag("result"),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.size(150.dp, 130.dp)) {
                Canvas(Modifier.size(56.dp).align(Alignment.TopEnd)) {
                    with(GroveArt) { moon(center, size.minDimension * 0.32f, 1f) }
                }
                Friend(if (block.status == BlockStatus.COMPLETED.name) Pal.FUKU_TEA else Pal.FUKU_SLEEP, Modifier.size(124.dp).align(Alignment.BottomCenter))
            }
            Spacer(Modifier.height(12.dp))
            Text(title, style = MaterialTheme.typography.titleLarge, color = Bamboo.Ink, textAlign = TextAlign.Center)
            Spacer(Modifier.height(6.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium, color = Bamboo.InkSoft, textAlign = TextAlign.Center)
            Spacer(Modifier.height(18.dp))
            val src = remember { MutableInteractionSource() }
            Box(
                Modifier.fillMaxWidth().height(48.dp).pressScale(src).clip(RoundedCornerShape(50)).background(Bamboo.Emerald)
                    .clickable(interactionSource = src, indication = LocalIndication.current, onClick = onDone).testTag("result-done"),
                contentAlignment = Alignment.Center,
            ) {
                Text("Done", color = Color.White, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

/** The white pill for the push-up gate while sleep rings. */
@Composable
private fun BigButton(text: String, textColor: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    Box(
        modifier.fillMaxWidth(0.6f).height(50.dp).pressScale(src)
            .shadow(4.dp, RoundedCornerShape(50), ambientColor = Color.Black.copy(alpha = 0.10f), spotColor = Color.Black.copy(alpha = 0.10f))
            .clip(RoundedCornerShape(50)).background(Color.White)
            .clickable(interactionSource = src, indication = LocalIndication.current, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = textColor, style = MaterialTheme.typography.labelLarge.copy(fontSize = 16.sp))
    }
}

/** "22 h 50 min" for long waits (so it doesn't look like a clock time), "04:35" under an hour. */
private fun leftLabel(ms: Long): String = if (ms >= 3_600_000L) lengthLabel((ms / 60_000L).toInt()) else clock(ms)

internal fun shortenSleep(ctx: android.content.Context, leftMs: Long) {
    CheckIns.scope.launch {
        SleepEngine.shorten(ctx.applicationContext, leftMs)
        SleepService.shortened(ctx.applicationContext)
    }
}

/** Dragging the running timer left shortens it; snapped to 5 s under a minute, 15 s under 10 min, then minutes. */
internal fun shortenedTo(base: Long, dx: Float, width: Float): Long {
    val min = SleepEngine.MIN_LEFT_MS
    if (dx >= 0f || base <= min) return base
    val f = (-dx / (width * 0.7f)).coerceIn(0f, 1f)
    val raw = base - ((base - min) * f).toLong()
    val step = when {
        raw < 60_000L -> 5_000L
        raw < 600_000L -> 15_000L
        raw < 3_600_000L -> 60_000L
        else -> 5 * 60_000L
    }
    return ((raw / step) * step).coerceIn(min, base)
}

/**
 * The running sleep timer (wind-down, or time to the alarm): drag it to the left to make it shorter, down to
 * 5 seconds, so the next step can be tried at once. It never gets longer.
 */
@Composable
internal fun DragToShorten(
    leftMs: Long,
    tag: String,
    onCommit: (Long) -> Unit,
    content: @Composable (shown: Long, dragging: Boolean) -> Unit,
) {
    val left by rememberUpdatedState(leftMs)
    val commit by rememberUpdatedState(onCommit)
    var dragging by remember { mutableStateOf(false) }
    var base by remember { mutableLongStateOf(0L) }
    var dx by remember { mutableFloatStateOf(0f) }
    var preview by remember { mutableLongStateOf(0L) }
    val haptic = LocalHapticFeedback.current
    val widthPx = with(LocalDensity.current) { LocalConfiguration.current.screenWidthDp.dp.toPx() }
    Column(
        Modifier.fillMaxWidth().pointerInput(widthPx) {
            detectHorizontalDragGestures(
                onDragStart = {
                    dragging = true
                    base = left
                    dx = 0f
                    preview = base
                },
                onDragEnd = {
                    dragging = false
                    if (preview < base) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        commit(preview)
                    }
                },
                onDragCancel = { dragging = false },
            ) { change, d ->
                change.consume()
                dx += d
                preview = shortenedTo(base, dx, widthPx)
            }
        }.padding(vertical = 8.dp).testTag(tag),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        content(if (dragging) preview else leftMs, dragging)
    }
}

/**
 * The sleep block while it runs (round 3, "during the night"): the wind-down as a countdown with the phone tipping
 * face down under it; then a black screen with only a faint moon drifting (it saves the screen); at the alarm, the
 * push-up figure, which opens the push-up gate. Press and hold the ✕ to end it. No words.
 */
@Composable
private fun BoxScope.SleepNight(block: BlockRow, tick: Long, onEnd: () -> Unit) {
    val ctx = LocalContext.current
    // Tests stop the one-second ticker (calm mode); then the time is read whenever the screen redraws.
    val now = if (Motion.calm) System.currentTimeMillis() else tick
    val s = SleepEngine.state(ctx) ?: return
    val asleep = !s.ringing && !s.windingDown(now)
    if (asleep) {
        // Round 16's night ring (brighter): black around it, and it drifts a few dp over 40 s so no pixel stays lit.
        val drift = if (Motion.calm) 0f else breathe(-1f, 1f, 40_000, "ring-drift").value
        val glow = if (Motion.calm) 1f else breathe(0.7f, 1f, 7_800, "ring-glow").value
        Box(Modifier.fillMaxSize().background(Color.Black).testTag("sleep-dark")) {
            Box(Modifier.align(Alignment.Center).offset(x = (drift * 8).dp, y = (-24).dp)) {
                // The time can still be made shorter (for trying the alarm) by sliding the ring to the left.
                DragToShorten(s.wakeAtUtc - now, "sleep-wake-at", onCommit = { left -> shortenSleep(ctx, left) }) { shown, _ ->
                    com.riziuzi.bamboo.ui.home.NightRing(
                        passed = com.riziuzi.bamboo.ui.home.ringPassed(s.windDownEndsAtUtc, s.wakeAtUtc, shown),
                        leftMs = shown,
                        wakeLabel = clockTime(now + shown).lowercase(),
                        onEnd = onEnd,
                        glow = glow,
                    )
                }
            }
            if (block.lockBreachCount > 0) PickUps(block.lockBreachCount, Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 18.dp))
            // Still awake: the alarm can ring later on this one morning.
            if (!s.nap && !s.soft) Text(
                "Wake me later", color = com.riziuzi.bamboo.ui.home.NightMoonlight.copy(alpha = 0.75f), fontFamily = AppFont, fontWeight = FontWeight.Bold, fontSize = 17.sp,
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 104.dp).clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.10f)).clickable { ctx.startActivity(com.riziuzi.bamboo.sleep.LaterActivity.intent(ctx)) }.padding(horizontal = 20.dp, vertical = 12.dp).testTag("wake-later"),
            )
            val reps = com.riziuzi.bamboo.sleep.wakePushups()
            if (reps > 0) Row(
                Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 44.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val tint = com.riziuzi.bamboo.ui.home.NightMoonlight.copy(alpha = 0.7f)
                com.riziuzi.bamboo.ui.home.PushupGlyph(32.dp, tint)
                Spacer(Modifier.width(4.dp))
                Text("×$reps", style = TabularDigits.copy(fontSize = 14.sp), color = tint)
            }
        }
        return
    }
    Column(
        Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(bottom = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (s.ringing) {
            Box(
                Modifier.size(120.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.14f))
                    .clickable { ctx.startActivity(PushupGateActivity.intent(ctx).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    .testTag("open-gate"),
                contentAlignment = Alignment.Center,
            ) { com.riziuzi.bamboo.ui.home.PushupGlyph(84.dp) }
            Spacer(Modifier.height(10.dp))
            Text("×${com.riziuzi.bamboo.sleep.wakePushups()}", style = TabularDigits.copy(fontSize = 18.sp), color = Color.White.copy(alpha = 0.85f))
            Spacer(Modifier.height(64.dp))
        } else {
            DragToShorten(s.windDownEndsAtUtc - now, "wind-down", onCommit = { left -> shortenSleep(ctx, left) }) { shown, _ ->
                Text(clock(shown), style = TabularDigits.copy(fontSize = 58.sp, fontWeight = FontWeight.Light), color = Color.White)
            }
            Friend(Pal.FUKU_SLEEP, Modifier.size(120.dp))
            com.riziuzi.bamboo.ui.home.PhoneDownGlyph(46.dp)
            if (block.lockBreachCount > 0) PickUps(block.lockBreachCount)
            Spacer(Modifier.height(8.dp))
            com.riziuzi.bamboo.ui.home.HoldToEnd(onEnd)
        }
    }
}

/** How often the phone was picked up in the night: a small phone and ×n, in moonlight. */
@Composable
private fun PickUps(n: Int, modifier: Modifier = Modifier) {
    Row(
        modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.12f)).padding(horizontal = 12.dp, vertical = 6.dp).testTag("pickups"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.PhoneAndroid, contentDescription = "Picked up", tint = Bamboo.Moon, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(4.dp))
        Text("×$n", style = MaterialTheme.typography.labelMedium, color = Bamboo.Moon)
    }
}

// ---------------------------------------------------------------- previews

@Preview(widthDp = 400, heightDp = 120)
@Composable
private fun IdleTopBarPreview() {
    Box(Modifier.background(Bamboo.IdleTop)) {
        IdleTopBar("Maths", Color(0xFF5B8FB9), {}, "", {}, 1240, showTag = true, menu = {}, badge = {})
    }
}

@Preview(widthDp = 400, heightDp = 300)
@Composable
private fun IdleBottomPreview() {
    Box(Modifier.background(Bamboo.IdleBottom)) {
        IdleBottom(BlockType.FOCUS.name, {}, SleepPlan(false, 390, 30), 0L, 25, {}, {}, {}, {}, {})
    }
}

@Preview(widthDp = 400, heightDp = 300)
@Composable
private fun IdleBottomSleepPreview() {
    Box(Modifier.background(Bamboo.NightBottom)) {
        IdleBottom(BlockType.SLEEP_WAKE.name, {}, SleepPlan(false, 390, 30), 0L, 25, {}, {}, {}, {}, {})
    }
}

@Preview(widthDp = 400, heightDp = 860)
@Composable
private fun FocusHudPreview() {
    Box(Modifier.fillMaxSize().background(com.riziuzi.bamboo.ui.home.HomeArt.ForestBottom)) {
        FocusHud(
            1f, "Maths", Color(0xFF5B8FB9), "Integration practice", sessions = 2, sessionsDone = 1, stopwatch = false, time = "52:10",
            voiceDue = 0.25f, cam = CamMark.SEEN, pausedLeft = null,
            listening = false, onListen = {}, graceLeft = 0, paused = false, soundOn = true,
            onCancel = {}, onStop = {}, onPause = {}, onResume = {}, onSound = {}, onSoundChange = {},
        )
    }
}

@Preview(widthDp = 400, heightDp = 400)
@Composable
private fun SleepResultCardPreview() {
    SleepResultCard(
        BlockRow(
            clientEventId = "p", queueId = null, blockType = BlockType.SLEEP_WAKE.name, habitDay = "2026-12-15", slotBucket = "NIGHT",
            plannedMinutes = 480, targetSessions = 1, completedSessions = 1, status = BlockStatus.COMPLETED.name, endReason = "PUSHUPS_DONE",
            startedAtUtc = 0L, endedAtUtc = 1L, timezone = "UTC", sessionMs = 1L, schemaVersion = 1, ruleVersion = 2,
        ),
    ) {}
}

@Preview(widthDp = 200, heightDp = 60)
@Composable
private fun PillPreview() {
    Box(Modifier.background(Bamboo.NightBottom).padding(8.dp)) { Pill("Night · wake 6:30 AM") {} }
}
