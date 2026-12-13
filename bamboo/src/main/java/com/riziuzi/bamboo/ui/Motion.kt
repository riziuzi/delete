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
    val calm: Boolean by lazy {
        runCatching { Class.forName("androidx.test.platform.app.InstrumentationRegistry"); true }.getOrDefault(false)
    }

    fun <T> noBounce(): SpringSpec<T> = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)

    private val sine = androidx.compose.animation.core.CubicBezierEasing(0.37f, 0f, 0.63f, 1f)

    fun breathing(periodMs: Int): InfiniteRepeatableSpec<Float> =
        infiniteRepeatable(tween(periodMs / 2, easing = sine), RepeatMode.Reverse)

    val standard = FastOutSlowInEasing
}

/** A value that breathes between [from] and [to] over [periodMs]; fixed at the middle during tests. */
@Composable
fun breathe(from: Float, to: Float, periodMs: Int, label: String): State<Float> {
    if (Motion.calm) return remember { mutableFloatStateOf((from + to) / 2f) }
    val t = rememberInfiniteTransition(label = label)
    return t.animateFloat(from, to, Motion.breathing(periodMs), label = label)
}
