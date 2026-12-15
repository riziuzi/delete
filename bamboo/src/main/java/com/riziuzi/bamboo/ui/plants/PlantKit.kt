package com.riziuzi.bamboo.ui.plants

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import com.riziuzi.bamboo.ui.Motion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/*
 * The plant kit: what every species shares.
 *
 * A species is a list of parts (each one animated value with its own spring) and a drawing that reads them. Every
 * part knows, for a progress from 0 to 100, where it should be ([Grow.target]); when progress changes, each part
 * springs there on its own. A part that appears pops (low damping: it overshoots and jiggles), a part that keeps
 * growing follows smoothly, a part that goes away shrinks quickly with no bounce.
 *
 * The drawing builds its skeleton again every frame from those values (and the wind), so what is attached stays
 * attached whatever moves.
 *
 * Note: this is the one place that deliberately breaks the handbook's "no bounce" rule (Motion.kt).
 */

/** Every plant is drawn in a 400 x 520 box with its foot at the origin, [GROUND_Y] down the box; up is negative y. */
const val BOX_W = 400f
const val BOX_H = 520f
const val GROUND_Y = 482f

/** How a part arrives. */
enum class Pop { PUFF, BRANCH, SMALL, FADE, STEP }

/**
 * How one part grows with progress (0..100): absent before [unlock], pops to [from] when it arrives, then grows to
 * full over [span] more points, and goes away at [until]. Or any [curve] of progress.
 */
class Grow(
    val unlock: Float = -1f,
    val span: Float = 30f,
    val from: Float = 0.42f,
    val until: Float = Float.MAX_VALUE,
    val pop: Pop = Pop.PUFF,
    val delayMs: Long = 0L,
    /** How hard it jiggles when the plant is tapped (0 = not at all). */
    val jiggle: Float = 1.4f,
    /** A little burst of seeds when it pops out. */
    val burst: Boolean = false,
    /** How it follows progress once it is there (default: a calm spring). */
    val smooth: AnimationSpec<Float>? = null,
    val curve: ((Float) -> Float)? = null,
) {
    fun target(p: Float): Float =
        curve?.invoke(p) ?: if (p < unlock || p >= until) 0f else mix(from, 1f, clamp01((p - unlock) / span.coerceAtLeast(0.001f)))

    companion object {
        /** A switch: 0 before [at], 1 from it (for colour turns and things that fade in). */
        fun step(at: Float, pop: Pop = Pop.FADE) = Grow(unlock = at, from = 1f, span = 0.001f, pop = pop, jiggle = 0f)
    }
}

/** Collects a species' parts and hands out their indices. */
class Parts {
    val list = ArrayList<Grow>()
    fun add(g: Grow): Int {
        list += g
        return list.lastIndex
    }
    fun many(n: Int, f: (Int) -> Grow): IntArray = IntArray(n) { add(f(it)) }
}

/** One kind of plant. */
abstract class Species {
    abstract val key: String
    abstract val name: String
    abstract val parts: List<Grow>

    /** What falls when the plant is tapped. */
    open val drop: Color = Color(0xFF7CC96B)

    abstract fun DrawScope.draw(g: Growth)
}

// ---------------------------------------------------------------------------------------------------------------

internal fun mix(a: Float, b: Float, t: Float) = a + (b - a) * t
internal fun clamp01(v: Float) = v.coerceIn(0f, 1f)
internal fun smooth01(v: Float): Float = clamp01(v).let { it * it * (3 - 2 * it) }

/** A gusty breeze: a slow swell, a quicker ripple, a flutter. Roughly -1..1. */
internal fun windAt(t: Float) = sin(t * 1.25f) * 0.65f + sin(t * 2.7f + 1.3f) * 0.25f + sin(t * 5.1f + 0.4f) * 0.1f

internal fun rotate(v: Offset, deg: Float): Offset {
    val a = deg * (PI / 180.0).toFloat()
    return Offset(v.x * cos(a) - v.y * sin(a), v.x * sin(a) + v.y * cos(a))
}

internal fun dirOf(deg: Float) = Offset(cos(deg * (PI / 180.0).toFloat()), sin(deg * (PI / 180.0).toFloat()))

internal fun quad(a: Offset, c: Offset, b: Offset, t: Float): Offset {
    val v = 1 - t
    return a * (v * v) + c * (2 * v * t) + b * (t * t)
}

internal fun cubic(p0: Offset, p1: Offset, p2: Offset, p3: Offset, t: Float): Offset {
    val v = 1 - t
    return p0 * (v * v * v) + p1 * (3 * v * v * t) + p2 * (3 * v * t * t) + p3 * (t * t * t)
}

/** A closed shape along [pts] whose half-width at point i is [halfWidth] (i, share along). */
internal fun ribbon(pts: List<Offset>, halfWidth: (Int, Float) -> Float): Path {
    val n = pts.size
    val left = ArrayList<Offset>(n)
    val right = ArrayList<Offset>(n)
    for (i in 0 until n) {
        val a = pts[maxOf(0, i - 1)]
        val b = pts[minOf(n - 1, i + 1)]
        val d = (b - a).let { it / it.getDistance().coerceAtLeast(1e-3f) }
        val nrm = Offset(-d.y, d.x)
        val w = halfWidth(i, if (n > 1) i / (n - 1f) else 0f)
        left += pts[i] - nrm * w
        right += pts[i] + nrm * w
    }
    return Path().apply {
        moveTo(left[0].x, left[0].y)
        for (i in 1 until n) lineTo(left[i].x, left[i].y)
        for (i in n - 1 downTo 0) lineTo(right[i].x, right[i].y)
        close()
    }
}

/**
 * A fluffy clump of foliage: a lumpy, cloud-like outline ([clusters] bulges) edged with many small pointed leaf
 * tips, so it reads as leaves rather than a flower.
 */
internal fun fluffy(
    tips: Int, tipSize: Float, seed: Int, radius: Float = 1f, cx: Float = 0f, cy: Float = 0f,
    squash: Float = 1f, clusters: Int = 5, lumps: Float = 0.1f,
): Path {
    val r = java.util.Random(seed.toLong())
    val phase = r.nextFloat() * 6.28f
    val phase2 = r.nextFloat() * 6.28f
    fun base(a: Float): Float {
        val bulge = abs(sin(a * clusters / 2f + phase)).pow(0.6f)
        return 1f - lumps + 2f * lumps * bulge + 0.03f * sin(a * 7f + phase2)
    }
    val da = (2 * PI / tips).toFloat()
    val a0 = r.nextFloat() * da
    val ang = FloatArray(tips) { a0 + it * da + (r.nextFloat() - 0.5f) * da * 0.35f }
    val size = FloatArray(tips) { tipSize * (0.45f + r.nextFloat() * 1.1f) }
    fun pt(a: Float, rr: Float) = Offset(cx + cos(a) * rr * radius, cy + sin(a) * rr * radius * squash)
    val path = Path()
    pt(ang[0], base(ang[0]) * 0.97f).let { path.moveTo(it.x, it.y) }
    for (i in 0 until tips) {
        val j = (i + 1) % tips
        val aq = ang[j] + if (j == 0) (2 * PI).toFloat() else 0f
        val m = (ang[i] + aq) / 2f + (r.nextFloat() - 0.5f) * (aq - ang[i]) * 0.3f
        val w = aq - ang[i]
        val rv0 = base(ang[i]) * 0.97f
        val rv1 = base(aq) * 0.97f
        val rt = base(m) * (1f + size[i])
        val c1 = pt(ang[i] + w * 0.05f, rv0 + (rt - rv0) * 0.75f)
        val c2 = pt(m - w * 0.14f, rt * 0.99f)
        val tip = pt(m, rt)
        val c3 = pt(m + w * 0.14f, rt * 0.99f)
        val c4 = pt(aq - w * 0.05f, rv1 + (rt - rv1) * 0.75f)
        val end = pt(aq, rv1)
        path.cubicTo(c1.x, c1.y, c2.x, c2.y, tip.x, tip.y)
        path.cubicTo(c3.x, c3.y, c4.x, c4.y, end.x, end.y)
    }
    path.close()
    return path
}

/** A long, slightly drooping blade pointing along +x, 1 long and about 1 wide. */
internal val LANCE = Path().apply {
    moveTo(0f, 0f)
    cubicTo(0.28f, -0.5f, 0.68f, -0.34f, 1f, 0.12f)
    cubicTo(0.7f, 0.12f, 0.3f, 0.42f, 0f, 0f)
    close()
}

/** A round leaf pointing along +x, 1 long. */
internal val LEAF = Path().apply {
    moveTo(0f, 0f)
    cubicTo(0.25f, -0.48f, 0.8f, -0.48f, 1f, 0f)
    cubicTo(0.8f, 0.34f, 0.25f, 0.34f, 0f, 0f)
    close()
}

/** Draws [path] (made along +x) at [at], turned [deg], [len] long and [wid] wide; it droops toward the ground. */
internal fun DrawScope.blade(path: Path, at: Offset, deg: Float, len: Float, wid: Float, draw: DrawScope.() -> Unit = {}, color: Color? = null) {
    val droop = if (cos(deg * (PI / 180.0).toFloat()) >= 0f) 1f else -1f
    withTransform({
        translate(at.x, at.y)
        rotate(deg, pivot = Offset.Zero)
        scale(len, wid * droop, pivot = Offset.Zero)
    }) {
        if (color != null) drawPath(path, color)
        draw()
    }
}

/** Grass blades: x, height, width, back(1)/front(0). */
internal fun grassBlades(seed: Long, n: Int, spread: Float): List<FloatArray> {
    val r = java.util.Random(seed)
    return List(n) { i ->
        val back = i % 2 == 1
        floatArrayOf(-spread + i * (2 * spread / n) + (r.nextFloat() - 0.5f) * 2.5f, (if (back) 16f else 10f) + r.nextFloat() * 13f, 4.8f + r.nextFloat() * 1.8f, if (back) 1f else 0f)
    }
}

internal fun DrawScope.grass(blades: List<FloatArray>, sizes: (Int) -> Float, front: Color, back: Color, t: Float, base: Color? = front) {
    blades.forEachIndexed { i, g ->
        val s = sizes(i)
        if (s <= 0.01f) return@forEachIndexed
        val h = g[1] * s
        val bw = g[2]
        withTransform({ rotate(windAt(t + i * 0.13f) * 4f * s, pivot = Offset(g[0], 0f)) }) {
            drawRoundRect(if (g[3] > 0.5f) back else front, topLeft = Offset(g[0] - bw / 2f, -h), size = Size(bw, h + 3f), cornerRadius = CornerRadius(bw / 2f))
        }
    }
    if (base != null) {
        val w = blades.maxOf { abs(it[0]) } + 3f
        drawRoundRect(base, topLeft = Offset(-w, -5f), size = Size(2 * w, 8f), cornerRadius = CornerRadius(3f))
    }
}

// ---------------------------------------------------------------------------------------------------------------

/** One animated value and the target it is heading for. */
class PartAnim(initial: Float) {
    val anim = Animatable(initial)
    var target = initial
}

private class Petal(val born: Float, val x: Float, val y: Float, val vx: Float, val phase: Float, val spin: Float)

private val POPS = mapOf(
    Pop.PUFF to spring<Float>(dampingRatio = 0.32f, stiffness = 260f),
    Pop.BRANCH to spring<Float>(dampingRatio = 0.45f, stiffness = 380f),
    Pop.SMALL to spring<Float>(dampingRatio = 0.35f, stiffness = 420f),
    Pop.FADE to tween<Float>(800, easing = FastOutSlowInEasing),
    Pop.STEP to tween<Float>(400),
)
private val GROW = spring<Float>(dampingRatio = 0.8f, stiffness = 110f)
private val SHRINK = tween<Float>(260, easing = FastOutLinearInEasing)
private val FADE_OUT = tween<Float>(450)

/** A plant's live state: every part's spring, the tap shake, the seed bursts and falling petals. */
class PlantAnim(private val species: Species, private val scope: CoroutineScope, start: Float, settled: Boolean, private val onPop: () -> Unit) {
    val parts = species.parts.map { PartAnim(if (settled) it.target(start) else 0f) }
    val shake = Animatable(0f)
    val bursts = FloatArray(parts.size) { -10f }
    private val petals = ArrayList<Petal>()
    var clock = 0f

    /** Where the foliage was drawn last frame, so a tap drops petals from there. */
    internal val foliage = ArrayList<Offset>()
    private var pokes = 0

    fun update(p: Float) {
        species.parts.forEachIndexed { i, g -> set(i, g, g.target(p)) }
    }

    private fun set(i: Int, g: Grow, value: Float) {
        val part = parts[i]
        if (abs(value - part.target) < 1e-4f) return
        val appearing = part.target <= 0f && value > 0f
        part.target = value
        val spec = when {
            value <= 0f -> if (g.pop == Pop.FADE || g.pop == Pop.STEP) FADE_OUT else SHRINK
            appearing -> POPS.getValue(g.pop)
            else -> g.smooth ?: GROW
        }
        if (appearing && g.burst) {
            bursts[i] = clock
            onPop()
        }
        scope.launch {
            if (appearing && g.delayMs > 0) {
                delay(g.delayMs)
                if (part.target != value) return@launch
            }
            part.anim.animateTo(value, spec)
        }
    }

    /** A tap: the plant rocks, its parts jiggle, a few petals or leaves fall. */
    fun poke() {
        val dir = if (pokes++ % 2 == 0) 1f else -1f
        scope.launch { shake.animateTo(0f, spring(dampingRatio = 0.18f, stiffness = 90f), initialVelocity = 9f * dir) }
        species.parts.forEachIndexed { i, g ->
            val part = parts[i]
            if (g.jiggle > 0f && part.target > 0f) {
                scope.launch { part.anim.animateTo(part.target, spring(dampingRatio = 0.25f, stiffness = 280f), initialVelocity = g.jiggle * (1f + 0.15f * (i % 5))) }
            }
        }
        if (foliage.isEmpty()) return
        val r = java.util.Random(pokes * 7919L)
        petals.removeAll { clock - it.born > 3.2f }
        repeat(7) {
            val c = foliage[r.nextInt(foliage.size)]
            petals += Petal(clock + r.nextFloat() * 0.25f, c.x + (r.nextFloat() - 0.5f) * 50f, c.y + (r.nextFloat() - 0.3f) * 30f, (r.nextFloat() - 0.5f) * 30f + dir * 14f, r.nextFloat() * 6.28f, 90f + r.nextFloat() * 200f)
        }
        if (petals.size > 60) petals.subList(0, petals.size - 60).clear()
    }

    internal fun DrawScope.drawPetals(t: Float, color: Color) {
        for (p in petals) {
            val age = t - p.born
            if (age < 0f || age > 3.2f) continue
            val x = p.x + p.vx * age + sin(age * 2.6f + p.phase) * 10f
            val y = min(-3f, p.y + 26f * age + 20f * age * age)
            val alpha = if (age < 2.4f) 1f else 1f - (age - 2.4f) / 0.8f
            withTransform({
                translate(x, y)
                rotate(p.phase * 57f + p.spin * age, pivot = Offset.Zero)
            }) { drawOval(color.copy(alpha = alpha), topLeft = Offset(-4f, -2.2f), size = Size(8f, 4.4f)) }
        }
    }
}

/** What a species' drawing reads: its parts' values and speeds, the time, the wind, the tap shake. */
class Growth internal constructor(private val anim: PlantAnim, val t: Float) {
    fun v(i: Int): Float = anim.parts[i].anim.value
    fun vel(i: Int): Float = anim.parts[i].anim.velocity
    fun burstAge(i: Int): Float = anim.clock - anim.bursts[i]
    val shake: Float get() = anim.shake.value
    fun wind(lag: Float = 0f): Float = windAt(t - lag)

    /** Marks a spot as foliage (petals fall from there when tapped). */
    fun foliage(p: Offset) {
        anim.foliage += p
    }
}

/** A ring of seeds flying out of [center] after part [i] popped. */
internal fun DrawScope.seedBurst(g: Growth, i: Int, center: Offset, radius: Float, color: Color) {
    val age = g.burstAge(i)
    if (age !in 0f..0.6f) return
    val fade = 1f - age / 0.6f
    for (k in 0 until 8) {
        val a = k * (2 * PI / 8).toFloat() + i
        drawCircle(color.copy(alpha = fade), radius = 3f * fade + 0.5f, center = center + Offset(cos(a), sin(a)) * (radius * (0.7f + age * 1.4f)))
    }
}

internal fun lerpC(a: Color, b: Color, t: Float) = lerp(a, b, clamp01(t))

/**
 * A growing plant. [progress] is 0..100: change it however you like (a slider, a timer, a focus session) and the
 * plant grows (or shrinks) there. [settled] starts it already grown to [progress] (for previews); [idleMotion] is
 * the wind and the twinkles. Tap it to shake it, unless [touch] is off (then taps go to whatever holds it, such as
 * a cell of the plant sheet).
 */
@Composable
fun GrowingPlant(
    species: Species, progress: Float, modifier: Modifier = Modifier, settled: Boolean = false,
    idleMotion: Boolean = !Motion.calm, touch: Boolean = true,
) {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val anim = remember(species) { PlantAnim(species, scope, progress, settled) { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } }
    val latest by rememberUpdatedState(progress)
    LaunchedEffect(anim) { snapshotFlow { latest }.collect { anim.update(it) } }

    var time by remember { mutableFloatStateOf(0f) }
    if (idleMotion) {
        LaunchedEffect(Unit) {
            val start = withFrameNanos { it }
            while (true) withFrameNanos { time = (it - start) / 1e9f }
        }
    }

    val tap = if (touch) Modifier.pointerInput(anim) { detectTapGestures { anim.poke() } } else Modifier
    Canvas(modifier.testTag("growing-plant").then(tap)) {
        val sc = min(size.width / BOX_W, size.height / BOX_H)
        val originY = (size.height - BOX_H * sc) / 2f + GROUND_Y * sc
        anim.clock = time
        anim.foliage.clear()
        withTransform({
            translate(size.width / 2f, originY)
            scale(sc, sc, pivot = Offset.Zero)
        }) {
            val g = Growth(anim, time)
            with(species) { draw(g) }
            with(anim) { drawPetals(time, species.drop) }
        }
    }
}
