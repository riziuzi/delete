package com.riziuzi.bamboo.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.InfiniteRepeatableSpec
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember

/**
 * Motion rules from the handbook (Ch 17): no bounce anywhere, gentle breathing loops.
 * Loops are switched off while automated tests run (a test can never wait for an endless animation to finish).
 */
object Motion {
    /** Set by the tests that film a page. */
    @Volatile internal var forced: Boolean? = null

    val calm: Boolean get() = forced ?: tested

    private val tested: Boolean by lazy {
        runCatching { Class.forName("androidx.test.platform.app.InstrumentationRegistry"); true }.getOrDefault(false)
    }

    fun <T> noBounce(): SpringSpec<T> = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)

    private val sine = androidx.compose.animation.core.CubicBezierEasing(0.37f, 0f, 0.63f, 1f)

    fun breathing(periodMs: Int): InfiniteRepeatableSpec<Float> =
        infiniteRepeatable(tween(periodMs / 2, easing = sine), RepeatMode.Reverse)

    val standard = FastOutSlowInEasing

    /**
     * Where a fling ends (Apple's projection, "Designing Fluid Interfaces", WWDC 2018): the distance it would glide at
     * the normal scroll deceleration (0.998 per ms), so a quick flick goes all the way even from half way.
     */
    fun projected(velocity: Float, decel: Float = 0.998f): Float = velocity / 1000f * decel / (1f - decel)

    /** Round 14: carries on at the finger's speed and slows as it arrives, without a bounce (pass the speed in). */
    fun <T> glide(): SpringSpec<T> = spring(dampingRatio = 1f, stiffness = 260f)
}

/** A value that breathes between [from] and [to] over [periodMs]; fixed at the middle during tests. */
@Composable
fun breathe(from: Float, to: Float, periodMs: Int, label: String): State<Float> {
    if (Motion.calm) return remember { mutableFloatStateOf((from + to) / 2f) }
    val t = rememberInfiniteTransition(label = label)
    return t.animateFloat(from, to, Motion.breathing(periodMs), label = label)
}

/**
 * The finger's speed as it lets go (px/s): the average over its last [window] ms, so a short quick flick of two moves
 * counts in full, and a finger that stopped before lifting has none.
 */
class Flick(private val window: Long = 80L) {
    private val ts = ArrayDeque<Long>()
    private val ps = ArrayDeque<androidx.compose.ui.geometry.Offset>()

    fun add(time: Long, p: androidx.compose.ui.geometry.Offset) {
        ts.addLast(time); ps.addLast(p)
        while (ts.size > 2 && time - ts.first() > 200L) { ts.removeFirst(); ps.removeFirst() }
    }

    @OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
    fun add(c: androidx.compose.ui.input.pointer.PointerInputChange) {
        c.historical.forEach { add(it.uptimeMillis, it.position) }
        add(c.uptimeMillis, c.position)
    }

    fun reset() { ts.clear(); ps.clear() }

    fun velocity(): androidx.compose.ui.geometry.Offset {
        if (ts.size < 2) return androidx.compose.ui.geometry.Offset.Zero
        val tn = ts.last()
        var i = ts.size - 1
        while (i > 0 && tn - ts[i - 1] <= window) i--
        val dt = (tn - ts[i]).toFloat()
        if (dt <= 0f) return androidx.compose.ui.geometry.Offset.Zero
        return (ps.last() - ps[i]) * (1000f / dt)
    }
}
