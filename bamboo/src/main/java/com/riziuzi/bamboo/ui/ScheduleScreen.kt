package com.riziuzi.bamboo.ui

import androidx.compose.ui.graphics.compositeOver
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.riziuzi.bamboo.core.BlockType
import com.riziuzi.bamboo.core.Ids
import com.riziuzi.bamboo.core.Rules
import com.riziuzi.bamboo.data.BambooDb
import com.riziuzi.bamboo.data.PlanItem
import com.riziuzi.bamboo.plan.DayPlan
import kotlinx.coroutines.launch

private val SleepTone = Color(0xFF1F4A52)
private val Warn = Color(0xFFB5553C)

/** How the day is shown: the line (home), every block opened (the calendar), or the 24-hour dial. */
private enum class DayMode { LINE, CAL, DIAL }

/**
 * The day planner (handbook Ch 1 and 2): focus blocks and sleep or nap blocks anywhere in the day, in any order.
 * The plan repeats every day; each block starts by itself at its time, with a quiet note 5 minutes before.
 *
 * Round 7 (your pick, round-6 design 5, "The line opens into the calendar"): the line is home. Tap a stop and only
 * that block opens to its real length; tap it again to change it. Double-tap and every stop opens: the calendar.
 * Pinch for the 24-hour dial; spread to come back.
 */
@Composable
fun ScheduleScreen() {
    val ctx = LocalContext.current
    val dao = remember { BambooDb.get(ctx).dao() }
    val scope = rememberCoroutineScope()
    val itemsL = rememberLocal("plan", eager = true) { dao.planFlow() }
    val items = itemsL?.value ?: emptyList()
    val tags = rememberLocal("tags", eager = true) { dao.tagsFlow() }?.value ?: emptyList()
    var editing by remember { mutableStateOf<PlanItem?>(null) }
    var adding by remember { mutableStateOf(false) }
    var addAt by remember { mutableStateOf<Int?>(null) }
    val now = remember(items) { System.currentTimeMillis() }
    val minute = Backdrop.minute()
    // Round 15: nothing planned shows the windows into the day (look 1); otherwise the page is paper or the weave.
    val empty = itemsL != null && items.isEmpty()

    Box(Modifier.fillMaxSize().let { if (empty) it.windowsPage(minute) else it.backdrop() }) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().testTag("schedule")) {
            Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                MenuButton(tint = Bamboo.Ink)
                Spacer(Modifier.width(4.dp))
                Text("Schedule", style = MaterialTheme.typography.titleLarge, color = Bamboo.Ink, modifier = Modifier.weight(1f))
                TestBadge(Modifier.padding(end = 16.dp))
            }
            SlowNote(itemsL == null, Modifier.align(Alignment.CenterHorizontally), dark = true)
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (itemsL != null) {
                    DayPlanView(
                        items = items,
                        colors = tags.associate { it.name to tagColor(it.color) },
                        nowMinute = minute.toInt(),
                        next = DayPlan.announced(ctx, items, now)?.let { n -> n.item to "${clockTime(n.startUtc)} ${DayPlan.dayWord(n.startUtc, now)}".trim() },
                        onEdit = { editing = it },
                        onAdd = { at -> addAt = at; adding = true },
                        // Round 19 (your note): a block held and moved to a new time; refused if it would overlap one.
                        onMove = { item, m ->
                            val moved = item.copy(startMinute = m)
                            if (DayPlan.overlap(items, moved) != null) false else {
                                scope.launch {
                                    dao.putPlanItem(moved)
                                    DayPlan.reschedule(ctx)
                                }
                                true
                            }
                        },
                    )
                }
                // Add a block: one round + at the bottom right.
                Box(
                    Modifier.align(Alignment.BottomEnd).padding(20.dp).size(56.dp).clip(CircleShape).background(Bamboo.Emerald)
                        .clickable { adding = true }.testTag("plan-add"),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.Add, contentDescription = "Add a block", tint = Color.White, modifier = Modifier.size(26.dp)) }
            }
        }
    }

    if (adding || editing != null) {
        PlanSheet(
            existing = editing,
            items = items,
            onDismiss = { adding = false; editing = null; addAt = null },
            startAt = addAt,
        )
    }
}

/** A block's colour: its subject's tag colour for focus (green without one), night blue for sleep, softer for a nap. */
private fun toneOf(item: PlanItem, colors: Map<String, Color>): Color = when {
    item.blockType == BlockType.FOCUS.name -> item.subject?.let { colors[it] } ?: Bamboo.Emerald
    item.nap -> Color(0xFF5E8C94)
    else -> SleepTone
}

/** Two fingers: [onPinch] gets the zoom once it is clearly in (below 1) or out (above 1). Read before scrolling sees it. */
private fun Modifier.pinchToFold(onPinch: (Float) -> Unit): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        var zoom = 1f
        var fired = false
        while (true) {
            val e = awaitPointerEvent(PointerEventPass.Initial)
            if (e.changes.none { it.pressed }) break
            if (e.changes.count { it.pressed } >= 2) {
                zoom *= e.calculateZoom()
                e.changes.forEach { if (it.positionChanged()) it.consume() }
                if (!fired && (zoom < 0.8f || zoom > 1.25f)) {
                    fired = true
                    onPinch(zoom)
                }
            }
        }
    }
}

/**
 * The day in three shapes. [next] is the next block and when it starts ("2:10 PM today"), for the dial's middle.
 * The line and the calendar are one list: the calendar is every stop opened, with the gaps between blocks to scale.
 */
@Composable
private fun DayPlanView(
    items: List<PlanItem>,
    colors: Map<String, Color>,
    nowMinute: Int,
    next: Pair<PlanItem, String>?,
    onEdit: (PlanItem) -> Unit,
    onAdd: (Int?) -> Unit,
    startMode: DayMode = DayMode.LINE,
    startOpen: String? = null,
    onMove: (PlanItem, Int) -> Boolean = { _, _ -> false },
) {
    val haptic = LocalHapticFeedback.current
    var mode by remember { mutableStateOf(startMode) }
    var open by remember { mutableStateOf(startOpen) }
    val toggleAll = {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        mode = if (mode == DayMode.CAL) DayMode.LINE else DayMode.CAL
        open = null
    }
    Box(
        Modifier.fillMaxSize()
            .pinchToFold { z ->
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                mode = when {
                    z < 1f -> DayMode.DIAL
                    mode == DayMode.DIAL -> DayMode.LINE
                    else -> DayMode.CAL
                }
            }
            .pointerInput(Unit) { detectTapGestures(onDoubleTap = { if (mode == DayMode.DIAL) mode = DayMode.LINE else toggleAll() }) },
    ) {
        AnimatedContent(
            targetState = mode == DayMode.DIAL,
            transitionSpec = {
                (fadeIn(tween(320)) + scaleIn(tween(380), initialScale = if (targetState) 1.25f else 0.8f)) togetherWith
                    (fadeOut(tween(220)) + scaleOut(tween(300), targetScale = if (targetState) 0.8f else 1.25f))
            },
            label = "day-mode",
        ) { dial ->
            if (dial) {
                DayDial(items, colors, nowMinute, next, Modifier.fillMaxSize().testTag("schedule-dial"))
            } else if (items.isEmpty()) {
                WindowsDay(nowMinute.toFloat()) { at -> onAdd(at) }
            } else {
                DayLine(
                    items, colors, nowMinute, all = mode == DayMode.CAL, open = open,
                    onTap = { item ->
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        if (mode == DayMode.CAL || open == item.id) onEdit(item) else open = item.id
                    },
                    onDoubleTap = toggleAll,
                    onMove = onMove,
                )
            }
        }
    }
}

/** dp per minute for an opened block, and its smallest and largest height. */
private const val OPEN_DP_PER_MIN = 0.9f
private val OPEN_MIN = 64.dp
private val OPEN_MAX = 220.dp
private val STOP = 56.dp

/** The line with a stop per block. [all]: every stop is open and the gaps between them are to scale. */
@Composable
private fun DayLine(
    items: List<PlanItem>,
    colors: Map<String, Color>,
    nowMinute: Int,
    all: Boolean,
    open: String?,
    onTap: (PlanItem) -> Unit,
    onDoubleTap: () -> Unit,
    onMove: (PlanItem, Int) -> Boolean = { _, _ -> false },
) {
    val scroll = rememberScrollState()
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val padTop = with(density) { 8.dp.toPx() }
    val cardH = with(density) { STOP.toPx() }
    val pad = with(density) { 6.dp.toPx() }
    val minGap = cardH + 2f * pad + with(density) { 20.dp.toPx() }
    val maxGap = with(density) { 230.dp.toPx() }
    val perMin = with(density) { 0.5.dp.toPx() }
    val padBottom = with(density) { 96.dp.toPx() }
    // Each stop's top and bottom down the list, for finding the one under a finger and starting a move from there.
    val lineAt = remember { HashMap<String, Pair<Float, Float>>() }
    var moving by remember { mutableStateOf<Moving?>(null) }
    // A move just let go: shown at its new time until the plan has it (or for 3 s).
    var landed by remember { mutableStateOf<Pair<String, Int>?>(null) }
    LaunchedEffect(landed) { if (landed != null) { kotlinx.coroutines.delay(3000L); landed = null } }
    val shown = landed?.let { (id, m) ->
        if (items.any { it.id == id && it.startMinute == m }) items
        else items.map { if (it.id == id) it.copy(startMinute = m) else it }.sortedBy { it.startMinute }
    } ?: items
    val shownNow by rememberUpdatedState(shown)
    val moveNow by rememberUpdatedState(onMove)

    Box(
        Modifier.fillMaxSize().holdToMove(
            hit = { y ->
                val cy = y + scroll.value - padTop
                if (moving != null) null else lineAt.entries.firstOrNull { (id, r) -> cy in r.first..r.second && shownNow.any { it.id == id } }?.key
            },
            onLift = { id, y, h ->
                val item = shownNow.firstOrNull { it.id == id }
                if (item != null) {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    val others = shownNow.filter { it.id != id }
                    val layout = dragLayout(others, cardH) { free -> (free * perMin).coerceIn(minGap, maxGap) }
                    val drag = ScheduleDrag(item.startMinute, item.minutes, layout, cardH, pad, spillOf(others))
                    val cy = y + scroll.value - padTop
                    val lineTop = lineAt[id]?.first ?: cy
                    // The day spreads out around the held card, which stays under the finger: the moving page is
                    // scrolled (with room added above or below if it needs it) so its card is where the finger holds it.
                    val onScreen = lineTop + padTop - scroll.value
                    val inset = (onScreen - padTop - drag.top).coerceAtLeast(0f)
                    val to = (inset + padTop + drag.top - onScreen).roundToInt().coerceAtLeast(0)
                    val tall = inset + padTop + layout.bottom + padBottom
                    val extra = (to + h - tall).coerceAtLeast(0f)
                    val d = to - scroll.value - inset
                    drag.grab(lineTop + d)
                    moving = Moving(
                        item, drag, grab = cy - lineTop, from = lineAt.mapValues { it.value.first + d }, fromTop = lineTop + d,
                        scroll = androidx.compose.foundation.ScrollState(to), inset = inset, extra = extra,
                    )
                }
            },
            onDrag = { y, h ->
                moving?.let { m ->
                    // Near the top or bottom, the list scrolls on by itself.
                    val edge = with(density) { 64.dp.toPx() }
                    val speed = with(density) { 9.dp.toPx() }
                    val d = when {
                        y < edge -> -speed * (1f - y / edge).coerceIn(0f, 1f)
                        y > h - edge -> speed * ((y - (h - edge)) / edge).coerceIn(0f, 1f)
                        else -> 0f
                    }
                    if (d != 0f) m.scroll.dispatchRawDelta(d)
                    val before = m.drag.crossings
                    m.drag.move(y + m.scroll.value - padTop - m.inset - m.grab)
                    m.read()
                    if (m.drag.crossings != before) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
            },
            onDrop = {
                moving?.let { m ->
                    moving = null
                    val to = m.drag.minute
                    if (m.drag.fits && to != m.item.startMinute && moveNow(m.item, to)) {
                        landed = m.item.id to to
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                }
            },
        ),
    ) {
        val m = moving
        if (m != null) {
            MovingDay(m, shown, colors, nowMinute)
        } else {
            val nowAfter = shown.indexOfLast { it.startMinute <= nowMinute } // -1: now is before the first block
            Column(
                Modifier.fillMaxSize().verticalScroll(scroll).padding(start = 16.dp, end = 20.dp, top = 8.dp, bottom = 96.dp)
                    .testTag("schedule-line"),
            ) {
                if (nowAfter == -1) NowMark()
                shown.forEachIndexed { i, item ->
                    val isOpen = all || open == item.id
                    val tone = toneOf(item, colors)
                    val end = item.startMinute + item.minutes
                    val live = nowMinute in item.startMinute until end || nowMinute + 24 * 60 in item.startMinute until end
                    Stop(
                        item, tone, isOpen, live, onTap = { onTap(item) }, onDoubleTap = onDoubleTap,
                        modifier = Modifier.onGloballyPositioned { lc ->
                            val y = lc.positionInParent().y
                            lineAt[item.id] = y to y + lc.size.height
                        },
                    )
                    if (i == nowAfter && !live) NowMark()
                    if (i < shown.lastIndex) {
                        // The gap to the next block: to scale in the calendar, one step on the line.
                        val gapMin = (shown[i + 1].startMinute - end).coerceAtLeast(0)
                        val gap by animateDpAsState(
                            if (all) (gapMin * 0.45f).dp.coerceIn(10.dp, 120.dp) else 10.dp,
                            tween(420), label = "gap",
                        )
                        LineSegment(gap)
                    }
                }
            }
        }
    }
}

/** A block being moved (round 19): the move itself, the finger's hold on the card, and where things were before. */
private class Moving(
    val item: PlanItem,
    val drag: ScheduleDrag,
    val grab: Float,
    val from: Map<String, Float>,
    val fromTop: Float,
    val scroll: androidx.compose.foundation.ScrollState,
    val inset: Float,
    val extra: Float,
) {
    var top by mutableFloatStateOf(drag.top)
    var minute by mutableIntStateOf(item.startMinute)
    var fits by mutableStateOf(true)
    var pressing by mutableStateOf<String?>(null)
    var press by mutableFloatStateOf(0f)
    var crossings by mutableIntStateOf(0)

    fun read() {
        top = drag.top
        minute = drag.minute
        fits = drag.fits
        pressing = drag.pressing
        press = drag.press
        crossings = drag.crossings
    }
}

/**
 * The day while a block is moved (round 19): the others spread out with their free time between them, and the held
 * card on top, a little bigger, following the finger with a spring (so a crossing is a quick jump that wobbles). The
 * block it's pushed against squashes a little; the one it crosses gets a kick and jiggles back.
 */
@Composable
private fun MovingDay(m: Moving, items: List<PlanItem>, colors: Map<String, Color>, nowMinute: Int) {
    val density = LocalDensity.current
    val layout = m.drag.layout
    val cardH = with(density) { STOP.toPx() }
    Column(
        Modifier.fillMaxSize().verticalScroll(m.scroll).padding(start = 16.dp, end = 20.dp, top = 8.dp, bottom = 96.dp)
            .testTag("schedule-moving"),
    ) {
        Spacer(Modifier.height(with(density) { m.inset.toDp() }))
        Box(Modifier.fillMaxWidth().height(with(density) { layout.bottom.toDp() })) {
            Box(Modifier.padding(start = 77.dp).width(2.dp).fillMaxHeight().background(Bamboo.Track))
            // The free time, said quietly in each gap.
            layout.gaps.forEach { (t, b, free) ->
                if (free >= 15) {
                    Text(
                        "${lengthLabel(free)} free", style = MaterialTheme.typography.labelSmall, color = Bamboo.InkSoft.copy(alpha = 0.7f),
                        modifier = Modifier.offset { IntOffset(with(density) { 96.dp.roundToPx() }, ((t + b) / 2f - with(density) { 8.dp.toPx() }).roundToInt()) },
                    )
                }
            }
            layout.cards.forEach { c ->
                val item = items.firstOrNull { it.id == c.id } ?: return@forEach
                androidx.compose.runtime.key(c.id) {
                    val y = remember { Animatable(m.from[c.id] ?: c.top) }
                    LaunchedEffect(Unit) { y.animateTo(c.top, spring(dampingRatio = 0.8f, stiffness = 380f)) }
                    val pressed by animateFloatAsState(if (m.pressing == c.id) m.press else 0f, spring(dampingRatio = 0.6f, stiffness = 900f), label = "press")
                    val jig = remember { Animatable(0f) }
                    LaunchedEffect(m.crossings) {
                        if (m.crossings > 0 && m.drag.crossed == c.id) {
                            jig.snapTo((if (m.drag.crossedDown) -0.24f else 0.24f) * cardH)
                            jig.animateTo(0f, spring(dampingRatio = 0.28f, stiffness = 520f))
                        }
                    }
                    val end = item.startMinute + item.minutes
                    val live = nowMinute in item.startMinute until end || nowMinute + 24 * 60 in item.startMinute until end
                    Box(
                        Modifier.offset { IntOffset(0, y.value.roundToInt()) }.graphicsLayer {
                            translationY = pressed * 0.4f + jig.value
                            scaleY = 1f - kotlin.math.abs(pressed) / cardH * 0.22f
                            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, if (pressed > 0f) 1f else 0f)
                        },
                    ) { Stop(item, toneOf(item, colors), false, live, onTap = {}, onDoubleTap = {}) }
                }
            }
            // The held block, on top.
            val y = remember { Animatable(m.fromTop) }
            LaunchedEffect(m.top) { y.animateTo(m.top, spring(dampingRatio = 0.55f, stiffness = 1100f)) }
            val lift by animateFloatAsState(1f, spring(dampingRatio = 0.5f, stiffness = 600f), label = "lift")
            Box(
                Modifier.offset { IntOffset(0, y.value.roundToInt()) }.graphicsLayer {
                    scaleX = 1f + 0.035f * lift
                    scaleY = 1f + 0.035f * lift
                    alpha = if (m.fits) 1f else 0.55f
                }
                    // Picked up: a solid card with a shadow, so it floats over the block it is pushed against.
                    .shadow(10.dp, RoundedCornerShape(18.dp), ambientColor = Color.Black.copy(alpha = 0.25f), spotColor = Color.Black.copy(alpha = 0.3f))
                    .background(blockFill(toneOf(m.item, colors), 0.10f), RoundedCornerShape(18.dp))
                    .testTag("schedule-moving-card"),
            ) {
                Stop(m.item.copy(startMinute = m.minute), toneOf(m.item, colors), false, false, onTap = {}, onDoubleTap = {})
                if (!m.fits) {
                    Text(
                        "no room", style = MaterialTheme.typography.labelSmall, color = Color(0xFFB84A42),
                        modifier = Modifier.align(Alignment.CenterEnd).padding(end = 14.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(with(density) { m.extra.toDp() }))
    }
}

/** The vertical line on its own, between two stops. */
@Composable
private fun LineSegment(height: androidx.compose.ui.unit.Dp) {
    Row(Modifier.height(height)) {
        Box(Modifier.width(64.dp))
        Box(Modifier.padding(start = 13.dp).width(2.dp).fillMaxHeight().background(Bamboo.Track))
    }
}

/** Now, on the line: a small coral dot. */
@Composable
private fun NowMark() {
    Row(Modifier.height(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(64.dp))
        Box(Modifier.padding(start = 8.dp).size(12.dp).clip(CircleShape).background(NowTone))
        Box(Modifier.padding(start = 8.dp).weight(1f).height(1.5.dp).background(NowTone.copy(alpha = 0.5f)))
    }
}

private val NowTone = Color(0xFFFF7468)

/**
 * One stop: its time on the left, a dot on the line, the name and span. Opened, the stop grows into a block as tall
 * as the block is long, like a piece of the calendar, with its check-ins and plant.
 */
@Composable
private fun Stop(item: PlanItem, tone: Color, isOpen: Boolean, live: Boolean, onTap: () -> Unit, onDoubleTap: () -> Unit, modifier: Modifier = Modifier) {
    val focus = item.blockType == BlockType.FOCUS.name
    val openH = (item.minutes * OPEN_DP_PER_MIN).dp.coerceIn(OPEN_MIN, OPEN_MAX)
    val h by animateDpAsState(if (isOpen) openH else STOP, tween(420), label = "stop")
    val k by animateFloatAsState(if (isOpen) 1f else 0f, tween(420), label = "open")
    val openNow by androidx.compose.runtime.rememberUpdatedState(isOpen)
    val tapNow by androidx.compose.runtime.rememberUpdatedState(onTap)
    val doubleNow by androidx.compose.runtime.rememberUpdatedState(onDoubleTap)
    Row(
        modifier.fillMaxWidth().height(h)
            .pointerInput(item.id) { instantTaps({ openNow }, { tapNow() }, { doubleNow() }) }
            .testTag("plan-${item.id}"),
    ) {
        Text(
            DayPlan.label(item.startMinute), style = TabularDigits.copy(fontSize = 12.sp, fontWeight = FontWeight.Medium),
            color = Bamboo.InkSoft, modifier = Modifier.width(64.dp).padding(top = 18.dp),
        )
        Box(Modifier.fillMaxHeight().width(28.dp)) {
            Box(Modifier.align(Alignment.TopCenter).width(2.dp).fillMaxHeight().background(Bamboo.Track))
            // The dot: a ring while the block is running now.
            Box(
                Modifier.align(Alignment.TopCenter).padding(top = 16.dp).size(20.dp).clip(CircleShape)
                    .background(if (live) Bamboo.Paper else tone)
                    .border(if (live) 3.dp else 0.dp, tone, CircleShape),
            )
        }
        Box(
            Modifier.padding(start = 8.dp).weight(1f).fillMaxHeight().padding(vertical = 4.dp)
                .clip(RoundedCornerShape(14.dp))
                // Round 16: on Woven a closed stop sits on a card too, and an open one is twice as strong.
                .background(androidx.compose.ui.graphics.lerp(restFill(), blockFill(tone, 0.16f), k))
                .let { if (Backdrop.woven) it.border(1.dp, tone.copy(alpha = 0.35f + 0.3f * k), RoundedCornerShape(14.dp)) else it },
        ) {
            Box(Modifier.width(3.dp).fillMaxHeight().background(tone.copy(alpha = k)))
            Column(Modifier.padding(start = 12.dp, end = 10.dp, top = 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        if (focus) Icons.Rounded.Spa else Icons.Rounded.Bedtime, contentDescription = null, tint = tone,
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        item.subject?.takeIf { focus } ?: DayPlan.title(item),
                        style = MaterialTheme.typography.titleMedium, color = Bamboo.Ink, maxLines = 1,
                    )
                }
                Text(
                    "${DayPlan.label(item.startMinute)} – ${DayPlan.label(DayPlan.endMinute(item))} · ${lengthLabel(item.minutes)}",
                    style = MaterialTheme.typography.bodySmall, color = Bamboo.InkSoft, maxLines = 1,
                )
                if (k > 0.5f) {
                    Spacer(Modifier.height(6.dp))
                    Row(Modifier.alpha((k - 0.5f) * 2f), verticalAlignment = Alignment.CenterVertically) {
                        if (focus) {
                            // One small dot per check-in, and the plant it grows.
                            repeat(Rules.sessionsFor(item.minutes, Rules.GAP)) {
                                Box(Modifier.padding(end = 4.dp).size(6.dp).clip(CircleShape).background(tone.copy(alpha = 0.7f)))
                            }
                            Spacer(Modifier.width(6.dp))
                            Box(Modifier.size(26.dp)) {
                                com.riziuzi.bamboo.ui.plants.GrowingPlant(
                                    com.riziuzi.bamboo.ui.plants.PlantSpecies.of(item.plant), 100f, Modifier.fillMaxSize(),
                                    settled = true, idleMotion = false, touch = false,
                                )
                            }
                        } else {
                            Text("${com.riziuzi.bamboo.sleep.wakePushups()} ↑", style = MaterialTheme.typography.labelMedium, color = tone)
                        }
                    }
                }
            }
        }
    }
}

/**
 * A tap answers at once (no wait to see if a second tap follows). A closed stop opens on the first tap, and a quick
 * second tap still opens the calendar; an open stop goes straight to its editor.
 */
private suspend fun androidx.compose.ui.input.pointer.PointerInputScope.instantTaps(isOpen: () -> Boolean, onTap: () -> Unit, onDoubleTap: () -> Unit) {
    awaitEachGesture {
        awaitFirstDown()
        val wasOpen = isOpen()
        val up = waitForUpOrCancellation() ?: return@awaitEachGesture
        up.consume()
        onTap()
        if (wasOpen) return@awaitEachGesture
        val second = withTimeoutOrNull(viewConfiguration.doubleTapTimeoutMillis) { awaitFirstDown() } ?: return@awaitEachGesture
        val up2 = waitForUpOrCancellation() ?: return@awaitEachGesture
        second.consume(); up2.consume()
        onDoubleTap()
    }
}

/** The whole day as a 24-hour dial: midnight on top, each block an arc in its colour, now a dot, the next block in the middle. */
@Composable
private fun DayDial(items: List<PlanItem>, colors: Map<String, Color>, nowMinute: Int, next: Pair<PlanItem, String>?, modifier: Modifier) {
    val track = Bamboo.Track
    val soft = Bamboo.InkSoft
    val measurer = rememberTextMeasurer()
    val small = MaterialTheme.typography.labelSmall.copy(color = soft)
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val r = size.minDimension * 0.34f
            val c = center
            val w = 14.dp.toPx()
            val box = androidx.compose.ui.geometry.Rect(c.x - r, c.y - r, c.x + r, c.y + r)
            drawCircle(track, r, c, style = Stroke(w + 4.dp.toPx()))
            items.forEach { item ->
                drawArc(
                    toneOf(item, colors), item.startMinute / 1440f * 360f - 90f, (item.minutes / 1440f * 360f).coerceAtLeast(2f), false,
                    box.topLeft, box.size, style = Stroke(w, cap = StrokeCap.Round),
                )
            }
            listOf(0 to "12a", 360 to "6a", 720 to "12p", 1080 to "6p").forEach { (m, t) ->
                val a = Math.toRadians(m / 1440.0 * 360 - 90)
                val p = Offset(c.x + (r + 26.dp.toPx()) * kotlin.math.cos(a).toFloat(), c.y + (r + 26.dp.toPx()) * kotlin.math.sin(a).toFloat())
                val l = measurer.measure(t, small)
                drawText(l, topLeft = Offset(p.x - l.size.width / 2f, p.y - l.size.height / 2f))
            }
            val a = Math.toRadians(nowMinute / 1440.0 * 360 - 90)
            val p = Offset(c.x + r * kotlin.math.cos(a).toFloat(), c.y + r * kotlin.math.sin(a).toFloat())
            drawCircle(Color.White, 8.dp.toPx(), p)
            drawCircle(NowTone, 6.dp.toPx(), p)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (next != null) {
                Text(next.second, style = TabularDigits.copy(fontSize = 22.sp, fontWeight = FontWeight.Light), color = Bamboo.Ink)
                Text(next.first.subject ?: DayPlan.title(next.first), style = MaterialTheme.typography.bodySmall, color = Bamboo.InkSoft)
            } else {
                Icon(Icons.Rounded.Add, contentDescription = null, tint = Bamboo.InkSoft, modifier = Modifier.size(22.dp))
            }
        }
    }
}

private val previewPlan = listOf(
    PlanItem("p1", BlockType.FOCUS.name, 8 * 60, 90, false, 0L, subject = "Polity", plant = 0),
    PlanItem("p2", BlockType.FOCUS.name, 10 * 60, 60, false, 0L, subject = "Maths", plant = 1),
    PlanItem("p3", BlockType.SLEEP_WAKE.name, 14 * 60, 30, true, 0L),
    PlanItem("p4", BlockType.FOCUS.name, 15 * 60, 90, false, 0L, subject = null, plant = 2),
    PlanItem("p5", BlockType.SLEEP_WAKE.name, 22 * 60 + 30, 480, false, 0L),
)
private val previewColors = mapOf("Polity" to Color(0xFF5B8FB9), "Maths" to Color(0xFFE0B23D))

@androidx.compose.ui.tooling.preview.Preview(widthDp = 360, heightDp = 640)
@Composable
private fun DayPlanViewPreview() {
    Box(Modifier.background(Bamboo.Paper)) {
        DayPlanView(previewPlan, previewColors, 14 * 60 + 10, previewPlan[3] to "3:00 PM today", {}, {}, startOpen = "p1")
    }
}

@androidx.compose.ui.tooling.preview.Preview(widthDp = 360, heightDp = 900)
@Composable
private fun DayPlanViewCalendarPreview() {
    Box(Modifier.background(Bamboo.Paper)) {
        DayPlanView(previewPlan, previewColors, 14 * 60 + 10, previewPlan[3] to "3:00 PM today", {}, {}, startMode = DayMode.CAL)
    }
}

@androidx.compose.ui.tooling.preview.Preview(widthDp = 360, heightDp = 640)
@Composable
private fun DayDialPreview() {
    Box(Modifier.background(Bamboo.Paper)) {
        DayDial(previewPlan, previewColors, 14 * 60 + 10, previewPlan[3] to "3:00 PM today", Modifier.fillMaxSize())
    }
}

private enum class Kind(val label: String) { FOCUS("Focus"), NIGHT("Night sleep"), NAP("Nap") }

/** Add or change a planned block: kind, start time, and length (focus, nap) or wake-up time (night sleep). */
@OptIn(ExperimentalMaterial3Api::class)
/** Adds a block to the day plan, or changes [existing]; [startAt] sets a new block's start (the arc's tap, round 10). */
@Composable
internal fun PlanSheet(existing: PlanItem?, items: List<PlanItem>, onDismiss: () -> Unit, startAt: Int? = null) {
    val ctx = LocalContext.current
    val dao = remember { BambooDb.get(ctx).dao() }
    val scope = rememberCoroutineScope()
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val startKind = when {
        existing == null || existing.blockType == BlockType.FOCUS.name -> Kind.FOCUS
        existing.nap -> Kind.NAP
        else -> Kind.NIGHT
    }
    var kind by remember { mutableStateOf(startKind) }
    // A new block starts at the next quarter hour.
    val defaultStart = remember {
        val t = java.time.LocalTime.now()
        ((t.hour * 60 + t.minute) / 15 + 1) * 15 % (24 * 60)
    }
    var start by remember { mutableIntStateOf(existing?.startMinute ?: startAt ?: defaultStart) }
    var focusMinutes by remember { mutableIntStateOf(if (existing?.blockType == BlockType.FOCUS.name) existing.minutes else 60) }
    var napMinutes by remember { mutableIntStateOf(if (existing?.nap == true) existing.minutes else 30) }
    var wake by remember {
        mutableIntStateOf(if (existing != null && existing.blockType != BlockType.FOCUS.name && !existing.nap) DayPlan.endMinute(existing) else 6 * 60 + 30)
    }
    val minutes = when (kind) {
        Kind.FOCUS -> focusMinutes
        Kind.NAP -> napMinutes
        Kind.NIGHT -> ((wake - start) + 24 * 60) % (24 * 60)
    }
    // Each study block has a subject (one of the tags) and grows one plant, given at random from the owned ones
    // (final home C3); the shuffle gives another.
    val tags = rememberLocal("tags", eager = true) { dao.tagsFlow() }?.value ?: emptyList()
    var subject by remember { mutableStateOf(existing?.subject) }
    val owned = remember { com.riziuzi.bamboo.ui.plants.PlantShop.now(ctx).ownedAt.keys.toList() }
    var plant by remember {
        mutableIntStateOf(existing?.takeIf { it.blockType == BlockType.FOCUS.name }?.plant ?: com.riziuzi.bamboo.ui.plants.PlantShop.randomOwned(owned, System.nanoTime()))
    }
    val candidate = PlanItem(
        id = existing?.id ?: "new",
        blockType = if (kind == Kind.FOCUS) BlockType.FOCUS.name else BlockType.SLEEP_WAKE.name,
        startMinute = start,
        minutes = minutes,
        nap = kind == Kind.NAP,
        createdAtUtc = existing?.createdAtUtc ?: System.currentTimeMillis(),
        subject = if (kind == Kind.FOCUS) subject else null,
        plant = if (kind == Kind.FOCUS) plant else 0,
    )
    val clash = DayPlan.overlap(items, candidate)
    val tooShort = kind == Kind.NIGHT && minutes < 60
    val ok = clash == null && !tooShort

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = state,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = Bamboo.Card,
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).navigationBarsPadding().testTag("plan-sheet"),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Segmented(Kind.entries.map { it.label }, kind.ordinal) { kind = Kind.entries[it] }
            Spacer(Modifier.height(16.dp))
            Text("Starts at", style = MaterialTheme.typography.labelLarge, color = Bamboo.InkSoft)
            Text(DayPlan.label(start), style = TabularDigits.copy(fontSize = 30.sp, fontWeight = FontWeight.Light), color = Bamboo.Ink, modifier = Modifier.testTag("plan-start"))
            TimeRuler(start) { start = it }
            Spacer(Modifier.height(10.dp))
            when (kind) {
                Kind.FOCUS -> {
                    Text("Length", style = MaterialTheme.typography.labelLarge, color = Bamboo.InkSoft)
                    Text(lengthLabel(focusMinutes), style = TabularDigits.copy(fontSize = 26.sp, fontWeight = FontWeight.Light), color = Bamboo.Ink)
                    Text(sessionsLabel(focusMinutes), style = MaterialTheme.typography.bodySmall, color = Bamboo.InkSoft)
                    LengthRuler(focusMinutes) { focusMinutes = it }
                    Spacer(Modifier.height(6.dp))
                    SubjectChips(
                        tags.map { it.name to tagColor(it.color) }, subject, onChoose = { subject = it },
                        // Round 12 (your close): a new subject right here, from the arc's add and from Schedule.
                        onNew = { name, color ->
                            subject = name
                            scope.launch {
                                dao.putTag(
                                    com.riziuzi.bamboo.data.TagRow(
                                        Ids.new(), name, color, archived = false, sortOrder = (tags.maxOfOrNull { it.sortOrder } ?: 0) + 1,
                                        createdAtUtc = System.currentTimeMillis(),
                                    ),
                                )
                            }
                        },
                    )
                    Spacer(Modifier.height(8.dp))
                    PlantLine(plant, canShuffle = owned.size > 1) {
                        var next = plant
                        var seed = System.nanoTime()
                        while (next == plant && owned.size > 1) next = com.riziuzi.bamboo.ui.plants.PlantShop.randomOwned(owned, seed++)
                        plant = next
                    }
                }
                Kind.NAP -> {
                    Text("Length", style = MaterialTheme.typography.labelLarge, color = Bamboo.InkSoft)
                    Text(lengthLabel(napMinutes), style = TabularDigits.copy(fontSize = 26.sp, fontWeight = FontWeight.Light), color = Bamboo.Ink)
                    Text("Wake at ${DayPlan.label((start + napMinutes) % (24 * 60))} with ${com.riziuzi.bamboo.sleep.pushupsLabel(com.riziuzi.bamboo.sleep.wakePushups())}", style = MaterialTheme.typography.bodySmall, color = Bamboo.InkSoft)
                    StepRuler((15..120 step 15).toList(), napMinutes, { lengthLabel(it).replace(" min", "m").replace(" h", "h") }, { napMinutes = it }, minorTicks = 0)
                }
                Kind.NIGHT -> {
                    Text("Wake up at", style = MaterialTheme.typography.labelLarge, color = Bamboo.InkSoft)
                    Text(DayPlan.label(wake), style = TabularDigits.copy(fontSize = 26.sp, fontWeight = FontWeight.Light), color = Bamboo.Ink)
                    Text("${lengthLabel(minutes)} of sleep · wake with ${com.riziuzi.bamboo.sleep.pushupsLabel(com.riziuzi.bamboo.sleep.wakePushups())}", style = MaterialTheme.typography.bodySmall, color = Bamboo.InkSoft)
                    TimeRuler(wake) { wake = it }
                }
            }
            Spacer(Modifier.height(8.dp))
            val problem = when {
                clash != null -> "Overlaps ${DayPlan.title(clash).lowercase()} ${DayPlan.label(clash.startMinute)} – ${DayPlan.label(DayPlan.endMinute(clash))}"
                tooShort -> "Night sleep needs at least 1 hour"
                else -> null
            }
            Text(
                problem ?: "Starts by itself every day at ${DayPlan.label(start)}",
                style = MaterialTheme.typography.bodyMedium, color = if (problem != null) Warn else Bamboo.InkSoft,
                textAlign = TextAlign.Center, modifier = Modifier.testTag("plan-problem"),
            )
            Spacer(Modifier.height(14.dp))
            Button(
                onClick = {
                    if (!ok) return@Button
                    val save = candidate.copy(id = existing?.id ?: Ids.new())
                    scope.launch {
                        dao.putPlanItem(save)
                        DayPlan.reschedule(ctx)
                    }
                    onDismiss()
                },
                enabled = ok,
                modifier = Modifier.fillMaxWidth(0.7f).height(50.dp).testTag("plan-save"),
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (kind == Kind.FOCUS) Bamboo.Emerald else SleepTone,
                    contentColor = Color.White,
                ),
            ) {
                Text(if (existing == null) "Add to my day" else "Save", style = MaterialTheme.typography.labelLarge)
            }
            if (existing != null) {
                TextButton(
                    onClick = {
                        DayPlan.keepGoneToday(ctx, existing)
                        scope.launch {
                            dao.dropPlanItem(existing.id)
                            DayPlan.reschedule(ctx)
                        }
                        onDismiss()
                    },
                    modifier = Modifier.testTag("plan-delete"),
                ) {
                    Text("Remove from my day", color = Warn, style = MaterialTheme.typography.labelLarge)
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

/**
 * The block's subject: one chip per tag (tap again for none). Round 12: "+ New" comes first; tapped, a name and a
 * colour open right here, and ✓ saves the subject everywhere and picks it ([onNew]).
 */
@Composable
private fun SubjectChips(
    tags: List<Pair<String, Color>>, chosen: String?, onChoose: (String?) -> Unit,
    onNew: ((String, Int) -> Unit)? = null, startAdding: Boolean = false,
) {
    if (tags.isEmpty() && onNew == null) return
    var adding by remember { mutableStateOf(startAdding) }
    Text("Subject", style = MaterialTheme.typography.labelLarge, color = Bamboo.InkSoft)
    Spacer(Modifier.height(6.dp))
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (onNew != null) {
            Box(
                Modifier.clip(RoundedCornerShape(50))
                    .background(if (adding) Bamboo.Selected else Color.Transparent)
                    .drawBehind {
                        drawRoundRect(
                            Bamboo.Emerald, cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2f),
                            style = androidx.compose.ui.graphics.drawscope.Stroke(
                                1.dp.toPx(), pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())),
                            ),
                        )
                    }
                    .clickable { adding = !adding }.padding(horizontal = 12.dp, vertical = 7.dp)
                    .testTag("plan-subject-new"),
            ) {
                Text("+ New", style = MaterialTheme.typography.labelLarge, color = Bamboo.Emerald)
            }
        }
        tags.forEach { (name, color) ->
            val on = name == chosen
            Row(
                Modifier.clip(RoundedCornerShape(50)).background(if (on) Bamboo.Selected else Bamboo.Paper)
                    .border(1.dp, if (on) Bamboo.Emerald else Bamboo.Track, RoundedCornerShape(50))
                    .clickable { onChoose(if (on) null else name) }.padding(horizontal = 12.dp, vertical = 7.dp)
                    .testTag("plan-subject-$name"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(color))
                Spacer(Modifier.width(6.dp))
                Text(name, style = MaterialTheme.typography.labelLarge, color = Bamboo.Ink)
            }
        }
    }
    if (adding && onNew != null) {
        TagEditor(
            initialName = "", initialColor = tags.size % TagColors.size, taken = tags.map { it.first.lowercase() },
            saveLabel = "✓",
            onSave = { name, color ->
                onNew(name, color)
                adding = false
            },
            onArchive = null,
        )
    }
}

/** The plant the block will grow, with a shuffle for another owned one. */
@Composable
private fun PlantLine(plant: Int, canShuffle: Boolean, onShuffle: () -> Unit) {
    val s = com.riziuzi.bamboo.ui.plants.PlantSpecies.of(plant)
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Bamboo.Paper).padding(horizontal = 10.dp, vertical = 6.dp).testTag("plan-plant"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(44.dp)) {
            com.riziuzi.bamboo.ui.plants.GrowingPlant(s, 100f, Modifier.fillMaxSize(), settled = true, idleMotion = false, touch = false)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text("Grows", style = MaterialTheme.typography.labelMedium, color = Bamboo.InkSoft)
            Text(s.name, style = MaterialTheme.typography.titleSmall, color = Bamboo.Ink)
        }
        if (canShuffle) {
            TextButton(onClick = onShuffle, modifier = Modifier.testTag("plan-plant-shuffle")) {
                Text("Shuffle", color = Bamboo.Emerald, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@androidx.compose.ui.tooling.preview.Preview(widthDp = 360, heightDp = 80)
@Composable
private fun SubjectChipsPreview() {
    Column(Modifier.background(Bamboo.Card).padding(8.dp)) {
        SubjectChips(listOf("Maths" to Color(0xFF5B8FB9), "Polity" to Color(0xFFE29578)), "Maths", onChoose = {}, onNew = { _, _ -> })
    }
}

@androidx.compose.ui.tooling.preview.Preview(widthDp = 360, heightDp = 200)
@Composable
private fun SubjectChipsNewPreview() {
    Column(Modifier.background(Bamboo.Card).padding(8.dp)) {
        SubjectChips(listOf("Maths" to Color(0xFF5B8FB9), "Polity" to Color(0xFFE29578)), "Maths", onChoose = {}, onNew = { _, _ -> }, startAdding = true)
    }
}

@androidx.compose.ui.tooling.preview.Preview(widthDp = 360, heightDp = 70)
@Composable
private fun PlantLinePreview() {
    Box(Modifier.background(Bamboo.Card).padding(8.dp)) { PlantLine(0, canShuffle = true) {} }
}

/** Times of day in quarter hours, labelled like a clock ("9:00a"). */
@Composable
private fun TimeRuler(value: Int, onChange: (Int) -> Unit) {
    val times = remember { (0 until 24 * 60 step 15).toList() }
    StepRuler(
        times, (value / 15) * 15,
        { m -> java.time.LocalTime.of(m / 60, m % 60).format(java.time.format.DateTimeFormatter.ofPattern("h:mm", java.util.Locale.ENGLISH)) + if (m < 720) "a" else "p" },
        onChange, minorTicks = 0,
    )
}

/** A block held and pushed against History: the day spread out with its free time, Maths on top. */
@androidx.compose.ui.tooling.preview.Preview(widthDp = 390, heightDp = 844)
@Composable
private fun MovingDayPreview() {
    val day = listOf(
        PlanItem("polity", BlockType.FOCUS.name, 540, 120, false, 0L, subject = "Polity"),
        PlanItem("maths", BlockType.FOCUS.name, 690, 90, false, 0L, subject = "Maths"),
        PlanItem("history", BlockType.FOCUS.name, 900, 90, false, 0L, subject = "History"),
        PlanItem("sleep", BlockType.SLEEP_WAKE.name, 1380, 450, false, 0L),
    )
    val density = LocalDensity.current
    val cardH = with(density) { STOP.toPx() }
    val pad = with(density) { 6.dp.toPx() }
    val others = day.filter { it.id != "maths" }
    val layout = dragLayout(others, cardH) { free -> (free * with(density) { 0.5.dp.toPx() }).coerceIn(cardH + 2 * pad + 40f, 460f) }
    val drag = ScheduleDrag(690, 90, layout, cardH, pad, spillOf(others)).also { it.grab(it.top); it.move(it.top + 200f) }
    val m = Moving(day[1], drag, 0f, layout.cards.associate { it.id to it.top }, drag.top, androidx.compose.foundation.ScrollState(0), 0f, 0f)
    m.read()
    BambooTheme { Box(Modifier.fillMaxSize().background(Bamboo.Paper)) { MovingDay(m, day, emptyMap(), 600) } }
}
