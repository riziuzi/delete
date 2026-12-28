package com.riziuzi.bamboo.ui.home

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.riziuzi.bamboo.ui.Flick
import com.riziuzi.bamboo.ui.Motion
import com.riziuzi.bamboo.ui.lanterns.LanternArt
import com.riziuzi.bamboo.ui.lanterns.LanternArt.smooth
import com.riziuzi.bamboo.ui.lanterns.LanternBlock
import com.riziuzi.bamboo.ui.lanterns.LanternDay
import com.riziuzi.bamboo.ui.lanterns.LanternKind
import com.riziuzi.bamboo.ui.lanterns.LanternPhase
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * What a lantern says when it is tapped (round 10, step 2) or, once finished, when it floats forward (step 14):
 * its name, its hours, and its check-ins as dots ([done] of [total]); [what] is what a finished block did.
 */
internal data class ArcInfo(val title: String, val hours: String, val done: Int, val total: Int, val what: String? = null)

/**
 * What the arc's moves do in the app (round 10, the lantern arc). Every move, add, skip and undo writes the day plan
 * that Schedule reads. [onMove] returns null when the new time is fine, or why not (it then springs back).
 */
internal class ArcActions(
    val info: (String) -> ArcInfo?,
    val onMove: (id: String, minute: Int) -> String?,
    val onPull: (id: String) -> Unit,
    val onSkip: (id: String) -> Unit,
    val onUndo: (id: String) -> Unit,
    val onAdd: (minute: Int) -> Unit,
    val onRed: (span: Pair<Float, Float>, yes: Boolean) -> Unit,
)

/** Where things on the arc were drawn this frame, so a touch can find them. Plain: written while drawing. */
internal class ArcHits {
    val hanging = ArrayList<Pair<String, Rect>>()
    val risen = ArrayList<Pair<String, Rect>>()
    val ghosts = ArrayList<Pair<String, Rect>>()
    val spots = HashMap<String, Rect>()
    /** Where each hanging lantern's string is tied (a point on the arc) and how long it hangs at rest, in px. */
    val anchors = HashMap<String, Pair<Offset, Float>>()
    /** Round 14: the grey lanterns (time passed, never done or skipped): they can still be pulled down to do them late. */
    val grey = HashSet<String>()
    var bulb: Offset = Offset.Unspecified

    fun clear() {
        hanging.clear(); risen.clear(); ghosts.clear(); spots.clear(); anchors.clear(); grey.clear(); bulb = Offset.Unspecified
    }
}

/** The arc's touch state (round 10): what is held, pulled, lifted, tapped or floating forward, and the phone's tilt. */
internal class ArcTouch {
    /** Held (step 3): the lantern lifted off its time, and the quarter hour it hangs at now. */
    var held by mutableStateOf<String?>(null)
    var heldMinute by mutableFloatStateOf(0f)
    /** Let go (step 4): it stays where it landed until the plan says the same. */
    val landed = mutableStateMapOf<String, Int>()
    /**
     * Pulled (step 5; round 12: any way, like a string): how far the finger has moved since it took hold, in px. The
     * string stays tied to the arc and leans to the finger; [ready] once it is stretched far enough to start
     * ([PULL_READY]), from [readyAt] (its string lights up).
     */
    var pulled by mutableStateOf<String?>(null)
    var pullAt by mutableStateOf(Offset.Zero)
    var ready by mutableStateOf(false)
    var readyAt by mutableFloatStateOf(-100f)
    /**
     * Let go far enough to start (step 5): the lantern stays where the finger left it ([launchOff]) and glides down
     * to the focus screen from there; it only eases back if the block never starts (2.5 s, e.g. a permission asked).
     */
    var launched by mutableStateOf<String?>(null)
    var launchOff by mutableStateOf(Offset.Zero)
    var launchAt by mutableFloatStateOf(-100f)
    /** Let go too early: it goes back up its string from [pullBackOff], swinging like a real one. */
    var pullBack by mutableStateOf<String?>(null)
    var pullBackOff by mutableStateOf(Offset.Zero)
    var pullBackAt by mutableFloatStateOf(-100f)
    /** Swiped up (step 11), in px while the finger is down; [flownAt] once it has gone, from [flownFrom] px up. */
    var lifted by mutableStateOf<String?>(null)
    var lift by mutableFloatStateOf(0f)
    val flownAt = mutableStateMapOf<String, Float>()
    val flownFrom = mutableStateMapOf<String, Float>()
    /** Round 13: how far to the side it was when it flew off (a flick up from a pull), in px. */
    val flownX = mutableStateMapOf<String, Float>()
    /**
     * Slid down on the sky (step 9): 0 = the arc as it is, 1 = the arc close (bigger and lower, the bubble steps
     * back). Follows the finger while it moves; [zoomGoal] is where it settles after.
     */
    var zoom by mutableFloatStateOf(0f)
    var zoomGoal by mutableStateOf<Float?>(null)
    /** Round 14: how fast it was moving when let go (zoom per second): it carries on at that speed, slowing. */
    var zoomVel by mutableFloatStateOf(0f)
    /** Tapped (step 2): it swings, and its bubble shows for a few seconds. */
    val tappedAt = mutableStateMapOf<String, Float>()
    var info by mutableStateOf<String?>(null)
    var infoAt by mutableFloatStateOf(-100f)
    /** A finished lantern tapped (step 14): it floats forward, then back. */
    var forward by mutableStateOf<String?>(null)
    var forwardAt by mutableFloatStateOf(-100f)
    /**
     * The now light dragged along the day (step 7), or the day turned on the earth's dial (round 12). Let go, it waits
     * [backHold] s, then goes back to now from [backFrom] over [backDur] s.
     */
    var scrub by mutableStateOf<Float?>(null)
    var backFrom by mutableFloatStateOf(0f)
    var backAt by mutableFloatStateOf(-100f)
    var backHold by mutableFloatStateOf(0f)
    var backDur by mutableFloatStateOf(0.45f)
    /**
     * Round 14 (your note): the arc itself is held and turned, like a dial: the day slides along under the sun, which
     * stays where it is and points at the time turned to. The earth and the plant don't move.
     */
    var turning by mutableStateOf(false)
    var turnByArc by mutableStateOf(false)
    /**
     * Round 19: let go with a flick, the arc carries on turning from [coastFrom] to [backFrom] over [coastDur] s,
     * slowing, before it rests and turns back.
     */
    var coastFrom by mutableFloatStateOf(0f)
    var coastDur by mutableFloatStateOf(0f)

    /**
     * The time the now light points at while it is dragged (or the dial turned), or going back after; null once it is
     * at [minute] again. The sky and the app's look follow it.
     */
    fun draggedMinute(minute: Float, t: Float): Float? {
        scrub?.let { return it }
        val since = t - backAt
        if (coastDur > 0f && since in 0f..coastDur) {
            val k = 1f - (1f - since / coastDur).let { it * it * it }
            return coastFrom + (backFrom - coastFrom) * k
        }
        val back = smooth(coastDur + backHold, coastDur + backHold + backDur, since)
        return if (back < 1f) backFrom + (minute - backFrom) * back else null
    }

    /** Still turning (held, carrying on, or resting before it goes back): the time chip shows. */
    fun turnShown(t: Float): Boolean = scrub != null || t - backAt < coastDur + backHold

    /**
     * How far the day on the arc is turned, in minutes, when the arc was turned (not the sun dragged): everything on
     * it is drawn that much earlier, so the time turned to sits under the sun.
     */
    fun arcShift(minute: Float, t: Float): Float =
        if (!turnByArc) 0f else (draggedMinute(minute, t) ?: minute) - minute
    /** The red piece asked about (step 8). */
    var red by mutableStateOf<Pair<Float, Float>?>(null)
    /** A short line after a move ("4:15 – 5:45 pm · in Schedule ✓"). */
    var note by mutableStateOf<String?>(null)
    var noteAt by mutableFloatStateOf(-100f)
    val hits = ArcHits()

    /** The day as the arc shows it: a held or just-landed lantern hangs at its new time. */
    fun shown(blocks: List<LanternBlock>): List<LanternBlock> {
        if (held == null && landed.isEmpty()) return blocks
        return blocks.map { b ->
            val m = if (b.id == held) heldMinute.roundToInt() else landed[b.id]
            if (m == null || m == b.start) b else b.copy(start = m, end = m + (b.end - b.start))
        }
    }

    /** Forget the landings the plan has caught up with. */
    fun settle(blocks: List<LanternBlock>) {
        if (landed.isEmpty()) return
        blocks.forEach { b -> if (landed[b.id] == b.start) landed.remove(b.id) }
    }
}

/** The tilt of the phone, -1 (left) to 1 (right), smoothed; 0 in tests. */
@Composable
internal fun rememberTilt(): MutableFloatState {
    val tilt = remember { mutableFloatStateOf(0f) }
    if (Motion.calm) return tilt
    val ctx = LocalContext.current
    DisposableEffect(Unit) {
        val sm = ctx.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = sm?.getDefaultSensor(Sensor.TYPE_GRAVITY) ?: sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        // How the phone is usually held. Only a change from it moves the lanterns, and only a little.
        var rest = Float.NaN
        val l = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                val raw = -e.values[0] / 9.8f
                if (rest.isNaN()) rest = raw
                rest += (raw - rest) * 0.04f
                val x = ((raw - rest) * 1.4f).coerceIn(-0.55f, 0.55f)
                tilt.floatValue += (x - tilt.floatValue) * 0.12f
            }

            override fun onAccuracyChanged(s: Sensor?, a: Int) {}
        }
        if (sensor != null) sm?.registerListener(l, sensor, SensorManager.SENSOR_DELAY_UI)
        onDispose { sm?.unregisterListener(l) }
    }
    return tilt
}

/** Round 19: turning faster than this (minutes of the day a second) when let go, the arc carries on. */
internal const val TURN_FLING = 400f

/** How far (px of string past its resting length, ×u) a lantern is pulled before it can start (round 12: longer). */
internal const val PULL_READY = 110f

private fun snap15(m: Float): Int = ((m / 15f).roundToInt() * 15).coerceIn(360, 1425)

/** The minute of the day at screen x on the arc. */
internal fun ArcGeo.minuteAtX(x: Float): Float {
    var lo = 0f
    var hi = 1f
    repeat(18) {
        val mid = (lo + hi) / 2f
        if (atS(mid).x < x) lo = mid else hi = mid
    }
    val s = (lo + hi) / 2f
    val m = 360f + (s - 0.04f) / 0.92f * 1080f + shift
    return if (shift == 0f) m.coerceIn(360f, 1440f) else m
}

/** Where a fling ends up: see [Motion.projected]. */
internal fun projected(velocity: Float): Float = Motion.projected(velocity)

/**
 * Round 14: slide the arc close (down) or back (up), from anywhere on the home: it follows the finger, and when let go
 * carries on at the finger's speed toward where the fling would end, slowing as it arrives.
 */
internal suspend fun androidx.compose.ui.input.pointer.AwaitPointerEventScope.slideZoom(
    touch: ArcTouch, id: androidx.compose.ui.input.pointer.PointerId, from: Offset, startMs: Long, u: Float, haptic: HapticFeedback,
    first: androidx.compose.ui.input.pointer.PointerInputChange? = null,
) {
    val z0 = touch.zoom
    val per = 150f * u
    val fl = Flick()
    fl.add(startMs, from)
    touch.zoomGoal = null
    fun follow(c: androidx.compose.ui.input.pointer.PointerInputChange) {
        fl.add(c)
        touch.zoom = (z0 + (c.position.y - from.y) / per).coerceIn(0f, 1f)
    }
    first?.let { follow(it) }
    while (true) {
        val e = awaitPointerEvent()
        val c = e.changes.firstOrNull { it.id == id } ?: break
        if (!c.pressed) {
            fl.add(c.uptimeMillis, c.previousPosition)
            break
        }
        c.consume()
        follow(c)
    }
    val v = fl.velocity().y / per
    val goal = if (touch.zoom + projected(v) > 0.5f) 1f else 0f
    if (goal != z0) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    touch.zoomVel = v
    touch.zoomGoal = goal
}

/**
 * The arc's moves (round 10): tap a lantern; hold it, then slide it along the day (a tick each quarter hour);
 * pull it straight down to start it now; swipe it up and away to skip it today; tap its dashed lantern to undo;
 * tap the empty arc to add a block there; drag the now light along the day; tap a red piece to answer it; tap a
 * finished lantern in the sky to bring it forward.
 */
internal fun Modifier.arcGestures(
    touch: ArcTouch,
    geo: () -> ArcGeo,
    blocks: () -> List<LanternBlock>,
    minute: () -> Float,
    missed: () -> List<Pair<Float, Float>>,
    time: () -> Float,
    actions: () -> ArcActions,
    haptic: HapticFeedback,
    tick: () -> Unit = {},
    turnTick: (hour: Boolean) -> Unit = {},
): Modifier = pointerInput(Unit) { arcLoop(touch, geo, blocks, minute, missed, time, actions, haptic, tick, turnTick) }

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
private suspend fun PointerInputScope.arcLoop(
    touch: ArcTouch,
    geo: () -> ArcGeo,
    blocks: () -> List<LanternBlock>,
    minute: () -> Float,
    missed: () -> List<Pair<Float, Float>>,
    time: () -> Float,
    actions: () -> ArcActions,
    haptic: HapticFeedback,
    tick: () -> Unit,
    turnTick: (hour: Boolean) -> Unit,
) {
    val slop = viewConfiguration.touchSlop
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val p = down.position
        val g = geo()
        val u = g.u
        val hits = touch.hits
        val day = blocks()
        val now = minute()
        // Round 19: while the arc is turned (held, carrying on or resting), what's on it is another hour or another day,
        // so lanterns and the empty arc only take a turn (or a look): no pulls, moves, skips or new blocks until it's back.
        val turned = touch.draggedMinute(now, time()) != null
        val hang = hits.hanging.lastOrNull { it.second.inflate(10f * u).contains(p) }?.first?.takeIf { !turned }
        val sky = hits.risen.lastOrNull { it.second.inflate(8f * u).contains(p) }?.first?.takeIf { !turned }
        val ghost = hits.ghosts.lastOrNull { it.second.inflate(10f * u).contains(p) }?.first?.takeIf { !turned }
        val onBulb = hits.bulb != Offset.Unspecified && (p - hits.bulb).getDistance() < 24f * u
        val block = hang?.let { id -> day.firstOrNull { it.id == id } }
        val later = block != null && LanternDay.phase(block, now, day).let { it == LanternPhase.LATER || it == LanternPhase.NEXT }
        // Round 14 (your note): a grey lantern (its time passed, never done) can still be pulled down to do it late.
        val revive = block != null && block.id in hits.grey && block.kind == LanternKind.FOCUS

        // Round 15 (your note): the sun on the arc only moves with the time; it can't be dragged. Holding it turns the
        // arc like anywhere else on it, and a tap on it does nothing.
        // Wait to see what the finger does: lifts (a tap), moves (a pull, a swipe), or stays (a hold).
        var moved: Offset? = null
        var movedChange: androidx.compose.ui.input.pointer.PointerInputChange? = null
        var up = false
        val holdMs = viewConfiguration.longPressTimeoutMillis.coerceAtMost(420L)
        val holdAt = android.os.SystemClock.uptimeMillis() + holdMs
        while (true) {
            val e = if (later) {
                val left = holdAt - android.os.SystemClock.uptimeMillis()
                if (left <= 0L) null else withTimeoutOrNull(left) { awaitPointerEvent() }
            } else awaitPointerEvent()
            if (e == null) break // held still: a hold
            val c = e.changes.firstOrNull { it.id == down.id }
            if (c == null || !c.pressed) { up = true; break }
            val d = c.position - p
            if (d.getDistance() > slop) { moved = d; movedChange = c; break }
        }

        if (up) {
            // A tap.
            when {
                hang != null -> {
                    touch.tappedAt[hang] = time()
                    touch.info = hang
                    touch.infoAt = time()
                    touch.forward = null
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
                ghost != null -> {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    touch.flownAt.remove(ghost)
                    touch.flownFrom.remove(ghost)
                    touch.flownX.remove(ghost)
                    actions().onUndo(ghost)
                }
                sky != null -> {
                    touch.forward = sky
                    touch.forwardAt = time()
                    touch.info = null
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
                else -> {
                    val m = g.minuteAtX(p.x)
                    val onLine = abs(g.at(m).y - p.y) < 22f * u
                    val red = missed().firstOrNull { (a, b) -> m >= a - 8f && m <= b + 8f }
                    when {
                        onLine && red != null -> {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            touch.red = red
                        }
                        onLine && m > now && !onBulb && !turned -> {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            actions().onAdd(snap15(m))
                        }
                        else -> { touch.info = null; touch.red = null }
                    }
                }
            }
            return@awaitEachGesture
        }

        // Round 19 (your note: "I am not able to drag"): a slide that began on a lantern used to do nothing (a lit, finished
        // or risen one) or tug its string sideways. Now only a lantern that can be pulled (later, or grey to do late)
        // takes a pull; a sideways slide anywhere on the arc turns it, and up or down anywhere else slides it close.
        val actionable = block != null && (later || revive)
        val sideways = moved != null && abs(moved.x) > abs(moved.y) * (if (actionable) 1.5f else 1f)

        // Slide on the sky (step 9): down brings the arc close, up takes it back; a flick carries on.
        if (moved != null && !sideways && !actionable) {
            slideZoom(touch, down.id, p, down.uptimeMillis, u, haptic, movedChange)
            return@awaitEachGesture
        }

        // Round 14 (your note): hold the arc and slide sideways: the day turns along under the sun, which stays still
        // and points at the time turned to; the sky and the look follow, with a feeble click every quarter hour. Round 19
        // (your note: it didn't turn fully): it turns round the whole clock, on past midnight into tomorrow and back past
        // 6 am, and a flick carries it on, slowing. Let go and it rests a moment, then turns back to now.
        if (moved != null && sideways) {
            down.consume()
            val perPx = 1080f / (0.92f * (g.p2.x - g.p0.x))
            val m0 = touch.draggedMinute(now, time()) ?: now
            val x0 = p.x
            var q = kotlin.math.floor(m0 / 15f).toInt()
            val fl = com.riziuzi.bamboo.ui.Flick()
            fl.add(down.uptimeMillis, p)
            movedChange?.let { fl.add(it) }
            touch.turnByArc = true
            touch.turning = true
            touch.coastDur = 0f
            touch.scrub = m0
            while (true) {
                val e = awaitPointerEvent()
                val c = e.changes.firstOrNull { it.id == down.id } ?: break
                if (!c.pressed) {
                    fl.add(c.uptimeMillis, c.previousPosition)
                    break
                }
                c.consume()
                fl.add(c)
                val m = m0 + (x0 - c.position.x) * perPx
                touch.scrub = m
                val nq = kotlin.math.floor(m / 15f).toInt()
                if (nq != q) {
                    turnTick(nq % 4 == 0)
                    q = nq
                }
            }
            val from = touch.scrub ?: now
            // Minutes a second it was turning when let go: quick, and it carries on (at most half a day more).
            val speed = -fl.velocity().x * perPx
            val to = if (abs(speed) > TURN_FLING) from + projected(speed).coerceIn(-720f, 720f) else from
            touch.coastFrom = from
            touch.backFrom = to
            touch.coastDur = if (to != from) (0.35f + abs(to - from) / 720f * 0.65f).coerceAtMost(1f) else 0f
            touch.backHold = 1.6f
            // Going back takes longer from further away (a whole day round in about 2 s).
            touch.backDur = (0.9f + abs(to - now) / 1440f * 1.3f).coerceIn(0.9f, 2.4f)
            touch.backAt = time()
            touch.turning = false
            touch.scrub = null
            return@awaitEachGesture
        }

        if (block == null || !(later || revive)) return@awaitEachGesture
        val id = block.id

        if (moved == null) {
            // Held: the lantern lets go of its time and follows the finger along the arc.
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            touch.info = null
            touch.held = id
            touch.heldMinute = block.start.toFloat()
            var last = block.start
            while (true) {
                val e = awaitPointerEvent()
                val c = e.changes.firstOrNull { it.id == down.id } ?: break
                if (!c.pressed) break
                c.consume()
                val m = snap15(g.minuteAtX(c.position.x)).coerceAtLeast(snap15(now + 7.5f))
                if (m != last) {
                    last = m
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
                touch.heldMinute = m.toFloat()
            }
            val to = touch.heldMinute.roundToInt()
            touch.held = null
            if (to != block.start) {
                val why = actions().onMove(id, to)
                if (why == null) {
                    touch.landed[id] = to
                    touch.note = "${LanternDay.label(to)} – ${LanternDay.label(to + block.end - block.start)}  ·  in Schedule ✓"
                } else touch.note = why
                touch.noteAt = time()
                touch.tappedAt[id] = time()
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
            return@awaitEachGesture
        }

        val d = moved
        if (-d.y > abs(d.x)) {
            // Swiped up and away: skipped for today; its string stays with the undo.
            touch.lifted = id
            val vt = VelocityTracker()
            vt.addPosition(down.uptimeMillis, p)
            while (true) {
                val e = awaitPointerEvent()
                val c = e.changes.firstOrNull { it.id == down.id } ?: break
                if (!c.pressed) break
                c.consume()
                c.historical.forEach { vt.addPosition(it.uptimeMillis, it.position) }
                vt.addPosition(c.uptimeMillis, c.position)
                touch.lift = (p.y - c.position.y).coerceAtLeast(0f)
            }
            // Far enough, or a quick flick: it carries on up from where the finger left it (no jump back).
            val up = -vt.calculateVelocity().y
            val at = touch.lift
            val gone = at > 44f * u || (up > 900f && at > 12f * u)
            touch.lifted = null
            touch.lift = 0f
            if (gone) {
                touch.flownFrom[id] = at
                touch.flownX.remove(id)
                touch.flownAt[id] = time()
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                actions().onSkip(id)
            }
        } else {
            // Pulled, any way (round 12): it follows the finger on its string, which stays tied to the arc and leans
            // with it. Stretched far enough below, the string lights up (a soft tick); let go there and it starts now.
            // Only a focus block starts by a pull; any lantern can still be flicked up and away after a pull.
            val canPull = block.kind == LanternKind.FOCUS
            val rest = hits.anchors[id]?.second ?: return@awaitEachGesture
            fun stretch(off: Offset): Float {
                val v = Offset(off.x, rest + off.y)
                return if (v.y <= 0f) 0f else v.getDistance() - rest
            }
            touch.pulled = id
            touch.launched = null
            touch.pullBack = null
            touch.ready = false
            val vt = VelocityTracker()
            vt.addPosition(down.uptimeMillis, p)
            while (true) {
                val e = awaitPointerEvent()
                val c = e.changes.firstOrNull { it.id == down.id } ?: break
                if (!c.pressed) break
                c.consume()
                c.historical.forEach { vt.addPosition(it.uptimeMillis, it.position) }
                vt.addPosition(c.uptimeMillis, c.position)
                touch.pullAt = c.position - p
                val r = canPull && stretch(touch.pullAt) > PULL_READY * u
                if (r && !touch.ready) {
                    touch.readyAt = time()
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    tick()
                }
                touch.ready = r
            }
            val off = touch.pullAt
            val far = touch.ready
            touch.pulled = null
            touch.pullAt = Offset.Zero
            touch.ready = false
            // Round 13 (your note): pulled a little, then flicked up (or pushed up past where it hangs): it flies off
            // from where it is, skipped for today, as a swipe up does.
            // Round 15 (your note: a grey lantern stopped taking a pull): not a grey one. Its time has passed, so a skip
            // means nothing, and a little flick on letting go used to skip it without a sign. It goes back up its string.
            val upSpeed = -vt.calculateVelocity().y
            if (!revive && ((upSpeed > 1000f && off.y < 40f * u) || off.y < -40f * u)) {
                touch.flownFrom[id] = (-off.y).coerceAtLeast(-60f * u)
                touch.flownX[id] = off.x
                touch.flownAt[id] = time()
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                actions().onSkip(id)
                return@awaitEachGesture
            }
            if (far) {
                // It stays where it was let go, and glides down from there once the block starts.
                touch.launched = id
                touch.launchOff = off
                touch.launchAt = time()
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                actions().onPull(id)
            } else if (off != Offset.Zero) {
                touch.pullBack = id
                touch.pullBackOff = off
                touch.pullBackAt = time()
            }
        }
    }
}

/**
 * Round 14: the bubble (the earth) only takes a tap ([onTap], the plant picker) and a slide up or down, which brings
 * the arc close or takes it back, like a slide on the sky. It no longer turns (your note: the earth and the plant stay
 * still; the arc is what turns).
 */
internal fun Modifier.bubbleTouch(touch: ArcTouch, u: () -> Float, onTap: () -> Unit, haptic: HapticFeedback): Modifier = pointerInput(Unit) {
    val slop = viewConfiguration.touchSlop
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val p = down.position
        while (true) {
            val e = awaitPointerEvent()
            val c = e.changes.firstOrNull { it.id == down.id } ?: return@awaitEachGesture
            if (!c.pressed) {
                c.consume()
                onTap()
                return@awaitEachGesture
            }
            val d = c.position - p
            if (d.getDistance() > slop) {
                if (abs(d.y) > abs(d.x)) {
                    c.consume()
                    slideZoom(touch, down.id, p, down.uptimeMillis, u(), haptic, c)
                }
                return@awaitEachGesture
            }
        }
    }
}

/** Round 14: the empty space round the earth slides the arc close or back too (not only the sky above it). */
internal fun Modifier.emptySlide(touch: ArcTouch, u: () -> Float, haptic: HapticFeedback): Modifier = pointerInput(Unit) {
    val slop = viewConfiguration.touchSlop
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = true)
        val p = down.position
        while (true) {
            val e = awaitPointerEvent()
            val c = e.changes.firstOrNull { it.id == down.id } ?: return@awaitEachGesture
            if (!c.pressed || c.isConsumed) return@awaitEachGesture
            val d = c.position - p
            if (d.getDistance() > slop) {
                if (abs(d.y) > abs(d.x)) {
                    c.consume()
                    slideZoom(touch, down.id, p, down.uptimeMillis, u(), haptic, c)
                }
                return@awaitEachGesture
            }
        }
    }
}

/** The dashed lantern on an empty string, with the undo curl inside: it is the undo (round 10, your pick undo 2). */
internal fun DrawScope.ghostLantern(c: Offset, u: Float, alpha: Float) {
    if (alpha <= 0.01f) return
    // Round 12 (your close): softer: thinner lines, a fainter dashed lantern, a smaller curl.
    val w = 13f * u * 0.9f
    val h = 20f * u * 0.9f
    drawOval(Color.White.copy(alpha = 0.08f * alpha), Offset(c.x - w, c.y - h), Size(2 * w, 2 * h))
    drawOval(
        Color.White.copy(alpha = 0.55f * alpha), Offset(c.x - w, c.y - h), Size(2 * w, 2 * h),
        style = Stroke(1f * u, pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.5f * u, 3.5f * u))),
    )
    val k = u * 0.9f
    val curl = Color.White.copy(alpha = 0.78f * alpha)
    drawArc(
        curl, 189f, 207f, false, Offset(c.x + k - 5.5f * k, c.y + 1.5f * k - 5.5f * k), Size(11f * k, 11f * k),
        style = Stroke(1.3f * u, cap = StrokeCap.Round),
    )
    val head = Path().apply {
        moveTo(c.x - 6.6f * k, c.y - 2.2f * k); lineTo(c.x - 5.4f * k, c.y + 2.4f * k); lineTo(c.x - 1f * k, c.y + 0.8f * k)
    }
    drawPath(head, curl, style = Stroke(1.3f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/** A quiet card (white by day, dark green by night) with up to three lines and the check-in dots. */
internal fun DrawScope.arcCard(
    measurer: TextMeasurer, at: Offset, lines: List<Pair<String, Boolean>>, dots: Pair<Int, Int>?, night: Boolean, alpha: Float, u: Float,
) {
    if (alpha <= 0.01f) return
    val ink = if (night) Color(0xFFE3ECE7) else Color(0xFF1E2B26)
    val soft = if (night) Color(0xFF8FA39B) else Color(0xFF5B6B64)
    val laid = lines.map { (s, strong) ->
        measurer.measure(s, TextStyle(fontSize = (if (strong) 14 else 12).sp, fontWeight = if (strong) FontWeight.Medium else FontWeight.Normal, color = if (strong) ink else soft))
    }
    val dotR = 3.6f * u
    val dotsH = if (dots != null && dots.second > 0) 14f * u else 0f
    val w = (laid.maxOfOrNull { it.size.width }?.toFloat() ?: 0f).coerceAtLeast(dots?.second?.let { it * 11f * u } ?: 0f) + 30f * u
    val h = laid.sumOf { it.size.height }.toFloat() + dotsH + 18f * u
    val x = (at.x - w / 2f).coerceIn(10f * u, size.width - w - 10f * u)
    val y = at.y
    drawRoundRect(Color.Black.copy(alpha = 0.10f * alpha), Offset(x, y + 3f * u), Size(w, h), CornerRadius(14f * u))
    drawRoundRect((if (night) Color(0xFF0F1A18) else Color.White).copy(alpha = 0.96f * alpha), Offset(x, y), Size(w, h), CornerRadius(14f * u))
    var yy = y + 9f * u
    laid.forEach { l ->
        drawText(l, topLeft = Offset(x + (w - l.size.width) / 2f, yy), alpha = alpha)
        yy += l.size.height
    }
    if (dots != null && dots.second > 0) {
        val n = dots.second.coerceAtMost(12)
        val x0 = x + w / 2f - (n - 1) * 5.5f * u
        for (i in 0 until n) {
            drawCircle((if (i < dots.first) Color(0xFF3FB98A) else Color(0xFFC4CCC8)).copy(alpha = alpha), dotR, Offset(x0 + i * 11f * u, yy + 7f * u))
        }
    }
}

/**
 * Over everything on the home (round 10): the tapped lantern's bubble, the time while a lantern is held, the time
 * while the now light is dragged, the line after a move, and the finished lantern's card when it floats forward.
 */
internal fun DrawScope.arcOverlay(
    touch: ArcTouch, geo: ArcGeo, measurer: TextMeasurer, blocks: List<LanternBlock>, minute: Float, t: Float, night: Boolean,
    alpha: Float, info: (String) -> ArcInfo?, bubbleTop: Float,
) {
    if (alpha <= 0.01f) return
    val u = geo.u
    // A tapped lantern's bubble, under the lantern.
    touch.info?.let { id ->
        val s = t - touch.infoAt
        val a = smooth(0f, 0.2f, s) * (1f - smooth(3.6f, 4.2f, s)) * alpha
        val spot = touch.hits.spots[id]
        val i = info(id)
        if (a > 0f && spot != null && i != null) {
            arcCard(measurer, Offset(spot.center.x, minOf(spot.bottom + 10f * u, bubbleTop - 66f * u)), listOf(i.title to true, i.hours to false), i.done to i.total, night, a, u)
        }
    }
    // The time a held lantern would start at. Round 14 (your note): softer, and out from the arc (along its outward
    // side, away from the hours and the finger), not on top of it.
    touch.held?.let {
        softChip(measurer, LanternDay.label(touch.heldMinute.roundToInt()), outFromArc(geo, touch.heldMinute, 46f * u), night, alpha, u)
    }
    // The now light, dragged (or the arc turned, and resting a moment after): the time it points at.
    touch.draggedMinute(minute, t)?.takeIf { touch.turnShown(t) }?.let { m ->
        // Round 19: turned round past midnight (or back past it), the chip says which day.
        val day = when { m >= 1440f -> " · tomorrow"; m < 0f -> " · yesterday"; else -> "" }
        softChip(measurer, LanternDay.label(m.roundToInt()) + day, outFromArc(geo, m, 40f * u), night, alpha, u)
    }
    // After a move: where it went, and that Schedule has it.
    touch.note?.let { n ->
        val s = t - touch.noteAt
        val a = smooth(0f, 0.25f, s) * (1f - smooth(2.6f, 3.2f, s)) * alpha
        if (a > 0f) chip(measurer, n, Offset(size.width / 2f, bubbleTop - 26f * u), night, a, u)
    }
    // A finished lantern, brought forward: what that block did.
    touch.forward?.let { id ->
        val s = t - touch.forwardAt
        val a = smooth(0.3f, 0.6f, s) * (1f - smooth(3.4f, 3.9f, s)) * alpha
        val i = info(id)
        if (a > 0f && i != null) {
            val lines = listOfNotNull(i.title to true, i.hours to false, i.what?.let { it to false })
            arcCard(measurer, Offset(size.width / 2f, ForwardY * size.height + 104f * u), lines, i.done to i.total, night, a, u)
        }
    }
}

/** Where a finished lantern floats to when it is brought forward (share of the screen's height). */
internal const val ForwardY = 0.17f

/** How far forward a finished lantern is at [s] seconds after its tap: out over 0.5 s, back after 3.4 s. */
internal fun forwardK(s: Float): Float = smooth(0f, 0.5f, s) * (1f - smooth(3.4f, 4.4f, s))

/** A point [d] px out from the arc at [minute], on its outer side (away from the earth). */
internal fun outFromArc(geo: ArcGeo, minute: Float, d: Float): Offset {
    val (p, tan) = LanternArt.curve(geo.p0, geo.p1, geo.p2, geo.s(minute))
    var n = Offset(tan.y, -tan.x)
    if (n.y > 0f) n = -n
    return p + n * d
}

/** Round 14: a quieter time chip: smaller, see-through, thin text, no hard edge. */
private fun DrawScope.softChip(measurer: TextMeasurer, s: String, at: Offset, night: Boolean, alpha: Float, u: Float) {
    if (alpha <= 0.01f) return
    val l = measurer.measure(s, TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Normal, color = if (night) Color(0xFFCFE7DC) else Color(0xFF2E6B54)))
    val w = l.size.width + 18f * u
    val h = 21f * u
    val x = (at.x - w / 2f).coerceIn(8f * u, size.width - w - 8f * u)
    val y = at.y.coerceAtLeast(h / 2f + 6f * u)
    drawRoundRect((if (night) Color(0xFF0F1A18) else Color.White).copy(alpha = 0.58f * alpha), Offset(x, y - h / 2f), Size(w, h), CornerRadius(h / 2f))
    drawText(l, topLeft = Offset(x + (w - l.size.width) / 2f, y - l.size.height / 2f), alpha = 0.92f * alpha)
}

private fun DrawScope.chip(measurer: TextMeasurer, s: String, at: Offset, night: Boolean, alpha: Float, u: Float) {
    if (alpha <= 0.01f) return
    val l = measurer.measure(s, TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium, color = if (night) Color(0xFF3FBF8F) else Color(0xFF34B082)))
    val w = l.size.width + 22f * u
    val h = 24f * u
    val x = (at.x - w / 2f).coerceIn(8f * u, size.width - w - 8f * u)
    drawRoundRect((if (night) Color(0xFF0F1A18) else Color.White).copy(alpha = 0.94f * alpha), Offset(x, at.y - h / 2f), Size(w, h), CornerRadius(h / 2f))
    drawText(l, topLeft = Offset(x + (w - l.size.width) / 2f, at.y - l.size.height / 2f), alpha = alpha)
}
