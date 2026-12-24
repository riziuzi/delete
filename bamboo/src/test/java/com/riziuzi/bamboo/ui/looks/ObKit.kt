package com.riziuzi.bamboo.ui.looks

import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.riziuzi.bamboo.ui.home.MoonGlyph
import com.riziuzi.bamboo.ui.plants.GrowingPlant
import com.riziuzi.bamboo.ui.plants.PlantSpecies
import java.io.File
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt

/*
 * Round 18 (your note: "let's use Pan first and see how we can make a really good onboarding"). One onboarding, the
 * same script in all ten looks so they can be compared, played by a finger as a film:
 *
 *  0 Hi       Pan waves; tap Pan and it giggles; "Hi, Pan".
 *  1 Try      value before any question: hold, and your first bamboo grows; Pan cheers.
 *  2 Your day wake and sleep on two wheels (made with defaults, so Next always works); Pan falls asleep at the sleep
 *             time; then, in context, "so I can wake you at 6:30": alarms.
 *  3 Block    your first subject; Pan thinks.
 *  4 Mornings push-ups to turn the alarm off (drag the number); Pan does them; then, in context, the camera.
 *  5 Let me work  the rest of what Bamboo needs with the app closed, one tap each; Pan asks.
 *  6 Promise  a small, finite promise (three days, not forever): hold Pan's paw; Pan cheers; tomorrow, summed up.
 *  7 Done     "see you at 10:30 pm", Pan waves.
 *
 * Everything is a function of the time t in seconds. Pan is the real Blender render (the clips from round 17), read
 * from the studio folder (PAN_DIR), so this is filmed on the PC only.
 */

internal object Ob {
    const val END = 52.2f
    /** When each step starts (the one before fades out over the next 0.6 s). */
    val STEP_AT = floatArrayOf(0f, 5.3f, 12.3f, 20.9f, 26.9f, 34.7f, 41.7f, 49.0f)
    const val STEPS = 8

    /**
     * A finger on [target] from [at] to [until]; [dy] drags it (−1 up, +1 down) by [DRAG] while it is down, or [to]
     * drags it onto another target between [moveAt] and [moveUntil].
     */
    class Press(
        val at: Float, val until: Float, val target: String, val dy: Float = 0f,
        val to: String? = null, val moveAt: Float = at, val moveUntil: Float = until,
    )

    val DRAG = 64.dp

    val PRESSES = listOf(
        Press(3.3f, 3.5f, "pan"),
        Press(4.9f, 5.1f, "go0"),
        Press(7.0f, 9.6f, "hold"),
        Press(11.9f, 12.1f, "go1"),
        Press(13.6f, 15.0f, "wake", 1f),
        Press(15.8f, 17.0f, "sleep", 1f),
        Press(19.2f, 19.4f, "allow-alarm"),
        Press(20.5f, 20.7f, "go2"),
        Press(23.2f, 23.4f, "maths"),
        Press(26.5f, 26.7f, "go3"),
        Press(28.6f, 30.0f, "count", -1f),
        Press(32.6f, 32.8f, "allow-camera"),
        Press(34.3f, 34.5f, "go4"),
        Press(36.2f, 36.4f, "perm0"),
        Press(37.2f, 37.4f, "perm1"),
        Press(38.2f, 38.4f, "perm2"),
        Press(39.2f, 39.4f, "perm3"),
        Press(41.3f, 41.5f, "go5"),
        Press(43.4f, 45.4f, "paw"),
        Press(48.6f, 48.8f, "go6"),
    )

    /** Pan's moments: when each clip starts; between them Pan rests (the idle loop). */
    val PAN = listOf(
        0.5f to "hello", 3.35f to "tap", 9.6f to "cheer", 16.4f to "sleep", 21.5f to "think",
        30.1f to "pushups", 35.3f to "ask", 39.5f to "tap", 45.5f to "cheer", 49.4f to "hello",
    )
    val LEN = mapOf("idle" to 96, "hello" to 79, "sleep" to 127, "think" to 81, "pushups" to 105, "ask" to 71, "cheer" to 81, "tap" to 41)
}

internal fun obEase(x: Float) = ((1 - cos(PI * x.coerceIn(0f, 1f))) / 2).toFloat()
internal fun obOut(x: Float): Float { val u = 1f - x.coerceIn(0f, 1f); return 1f - u * u * u }
/** Overshoots a little and settles (for pops). */
internal fun obBack(x: Float): Float { val c = 1.70158f; val u = x.coerceIn(0f, 1f) - 1f; return 1f + (c + 1f) * u * u * u + c * u * u }

/** Where the onboarding is at second [t]. */
internal class ObM(val t: Float) {
    val step = Ob.STEP_AT.indexOfLast { t >= it }.coerceAtLeast(0)
    val local = t - Ob.STEP_AT[step]
    /** The step coming in: 0 to 1 over 0.6 s. */
    val trans = if (step == 0) 1f else (local / 0.6f).coerceIn(0f, 1f)
    fun p(a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f)
    /** How far a step has come in (1 once it is fully in, and for steps before it). */
    fun inOf(s: Int) = when { s < step -> 1f; s > step -> 0f; else -> obOut(trans) }

    // 1 · try
    val grow = p(7.0f, 9.6f)
    val grown = t >= 9.6f
    // 2 · your day (minutes after midnight, drawn smoothly)
    val wake = 420f - 30f * obEase(p(13.6f, 15.0f))
    val sleep = 1380f - 30f * obEase(p(15.8f, 17.0f))
    val alarmAsk = p(17.3f, 17.8f)
    val alarm = t >= 19.3f
    // 3 · the first block
    val maths = t >= 23.3f
    val mathsIn = p(23.3f, 23.8f)
    // 4 · mornings
    val pushups = 10f + 5f * obEase(p(28.6f, 30.0f))
    val camAsk = p(30.5f, 31.0f)
    val camera = t >= 32.7f
    // 5 · let me work
    val perms = listOf(36.3f, 37.3f, 38.3f, 39.3f).count { t >= it }
    fun permAt(k: Int) = p(36.3f + k, 36.6f + k)
    // 6 · the promise
    val promise = p(43.4f, 45.4f)
    val promised = t >= 45.4f
    val promisedIn = p(45.4f, 46.0f)
    /** Pan coming in at the very start (0 to 1, overshooting). */
    val panPop = obBack(p(0.05f, 0.5f))

    /** Pan's clip and frame now. */
    fun pan(): Pair<String, Int> {
        var lastEnd = 0f
        for ((at, clip) in Ob.PAN) {
            val len = Ob.LEN.getValue(clip)
            val end = at + len / 30f
            if (t < at) break
            if (t < end) return clip to ((t - at) * 30f).toInt().coerceIn(0, len - 1)
            lastEnd = end
        }
        return "idle" to (((t - lastEnd) * 30f).toInt() % Ob.LEN.getValue("idle"))
    }

    /** The finger's press on [target] right now (down), if any. */
    fun pressing(target: String) = Ob.PRESSES.any { it.target == target && t >= it.at && t <= it.until + 0.05f }

    /** The answers so far, in the order they were given: how many lanterns, stalks or ticks a look shows. */
    val answered = listOf(9.6f, 15.0f, 17.0f, 19.3f, 23.3f, 30.0f, 32.7f, 36.3f, 37.3f, 38.3f, 39.3f, 45.4f).count { t >= it }
}

// ------------------------------------------------------------------ words

internal fun clock(min: Float, suffix: Boolean = true): String {
    val m = ((min.roundToInt() % 1440) + 1440) % 1440
    val h = m / 60
    val s = "${if (h % 12 == 0) 12 else h % 12}:${(m % 60).toString().padStart(2, '0')}"
    return if (suffix) s + if (h < 12) " am" else " pm" else s
}

internal fun obSay(m: ObM, s: Int = m.step) = when (s) {
    0 -> "Hi, I'm Pan"
    1 -> if (m.grown) "Your first bamboo!" else "Every block you study grows your bamboo"
    2 -> "When do you wake up, and sleep?"
    3 -> "What do you study first?"
    4 -> "Push-ups to turn the alarm off?"
    5 -> "Let me work when Bamboo is closed"
    6 -> if (m.promised) "Promise made!" else "Three days with me?"
    else -> "See you at 10:30 pm"
}

internal fun obSub(m: ObM, s: Int = m.step) = when (s) {
    0 -> "I'll help you study, sleep and wake up."
    1 -> if (m.grown) "Real blocks grow it for 25 to 50 minutes." else "Hold to grow one."
    2 -> "I'll make your day from this."
    3 -> "Your first block. Change it any time."
    4 -> "Drag the number."
    5 -> "One tap each."
    6 -> if (m.promised) "Here's tomorrow." else "Hold my paw to promise."
    else -> "Wind-down starts then."
}

internal fun obGo(s: Int) = when (s) { 0 -> "Hi, Pan"; 6 -> "Start"; else -> "Next" }

// ------------------------------------------------------------------ the finger and its targets

internal val LocalTargets = compositionLocalOf<SnapshotStateMap<String, Rect>> { mutableStateMapOf() }

/** Registers this element as the finger's [name] target. */
@Composable
internal fun Modifier.tgt(name: String): Modifier {
    val map = LocalTargets.current
    return this.onGloballyPositioned { map[name] = it.boundsInRoot() }
}

/** The film's frame: the look, with the finger over it. */
@Composable
internal fun ObFrame(m: ObM, content: @Composable () -> Unit) = FingerFrame(m.t, Ob.PRESSES, content)

/** Any film's frame: [content] with a finger playing [presses] over it at second [t]. */
@Composable
internal fun FingerFrame(t: Float, presses: List<Ob.Press>, content: @Composable () -> Unit) {
    val targets = remember { mutableStateMapOf<String, Rect>() }
    CompositionLocalProvider(LocalTargets provides targets) {
        Box(Modifier.fillMaxSize()) {
            content()
            Finger(t, presses, targets)
        }
    }
}

@Composable
private fun Finger(t: Float, ps: List<Ob.Press>, targets: Map<String, Rect>) {
    val drag = with(LocalDensity.current) { Ob.DRAG.toPx() }
    fun start(p: Ob.Press) = targets[p.target]?.center
    fun end(p: Ob.Press) = p.to?.let { targets[it]?.center } ?: start(p)?.let { it + Offset(0f, p.dy * drag) }
    var pos: Offset? = null
    var alpha = 0f
    var down = 0f
    for (i in ps.indices) {
        val p = ps[i]
        val q = ps.getOrNull(i - 1)
        val chained = q != null && p.at - q.until < 1.4f
        val from = if (chained) q!!.until else p.at - 0.7f
        if (t < from) break
        if (t <= p.at) {
            val s = start(p) ?: continue
            if (chained) {
                val a = end(q!!) ?: s
                pos = lerpO(a, s, obEase((t - (p.at - 0.55f)) / 0.5f))
                alpha = 1f
            } else {
                val k = obOut((t - from) / 0.5f)
                pos = s + Offset(14f, 22f) * (1f - k)
                alpha = k
            }
            down = ((t - (p.at - 0.08f)) / 0.08f).coerceIn(0f, 1f)
        } else if (t <= p.until) {
            val s = start(p) ?: continue
            if (p.to != null) {
                val e = end(p) ?: s
                pos = lerpO(s, e, obEase((t - p.moveAt) / (p.moveUntil - p.moveAt)))
            } else {
                val f = ((t - p.at) / (p.until - p.at)).coerceIn(0f, 1f)
                pos = s + Offset(0f, p.dy * drag * obEase(f))
            }
            alpha = 1f
            down = 1f
        } else {
            val next = ps.getOrNull(i + 1)
            val e = end(p) ?: continue
            val k = ((t - p.until) / 0.35f).coerceIn(0f, 1f)
            pos = e
            down = 1f - (k * 3f).coerceAtMost(1f)
            alpha = if (next != null && next.at - p.until < 1.4f) 1f else 1f - k
        }
    }
    val at = pos ?: return
    if (alpha <= 0.01f) return
    Canvas(Modifier.fillMaxSize()) {
        val r = 21.dp.toPx() * (1f - 0.14f * down)
        if (down > 0f) drawCircle(Color(0xFF8A8F8C).copy(alpha = 0.22f * down * alpha), r * (1.3f + 0.45f * down), at)
        drawCircle(Color(0xFF000000).copy(alpha = 0.16f * alpha), r + 1.dp.toPx(), at + Offset(0f, 2.dp.toPx()))
        drawCircle(Color(0xFF6F7672).copy(alpha = (0.42f + 0.18f * down) * alpha), r, at)
        drawCircle(Color.White.copy(alpha = 0.95f * alpha), r, at, style = Stroke(2.dp.toPx()))
    }
}

private fun lerpO(a: Offset, b: Offset, f: Float) = Offset(a.x + (b.x - a.x) * f, a.y + (b.y - a.y) * f)

// ------------------------------------------------------------------ Pan

/** Pan's frames on disk: the round 17 Blender renders, 420 px, transparent. */
internal object PanClips {
    private val dir = File(System.getenv("PAN_DIR") ?: "C:/Users/rishi/BambooStudio/mascots/pan/clips420")
    private val cache = object : LinkedHashMap<String, ImageBitmap>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>?) = size > 40
    }

    /** Each clip's frames in order (they are numbered along the whole timeline, so not from 0). */
    private val files = HashMap<String, List<File>>()

    fun frame(clip: String, k: Int): ImageBitmap? {
        val key = "$clip/$k"
        cache[key]?.let { return it }
        val list = files.getOrPut(clip) { File(dir, clip).listFiles { f -> f.name.endsWith(".png") }?.sortedBy { it.name } ?: emptyList() }
        val f = list.getOrNull(k.coerceIn(0, (list.size - 1).coerceAtLeast(0))) ?: return null
        val b = BitmapFactory.decodeFile(f.path)?.asImageBitmap() ?: return null
        cache[key] = b
        return b
    }
}

/**
 * Pan, as rendered: [size] is the whole render's square (Pan's body is about 45 % of it, the moments' effects use the
 * rest), so place the box by its centre. [pop] scales Pan in from its feet.
 */
@Composable
internal fun Pan(m: ObM, size: Dp, modifier: Modifier = Modifier, pop: Boolean = true) {
    val (clip, k) = m.pan()
    val img = PanClips.frame(clip, k)
    val s = if (pop) m.panPop else 1f
    Box(modifier.requiredSize(size).graphicsLayer { scaleX = s; scaleY = s; transformOrigin = TransformOrigin(0.5f, 0.72f) }) {
        if (img != null) Image(img, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit, filterQuality = FilterQuality.High)
        else Canvas(Modifier.fillMaxSize()) { drawCircle(Color.White, this.size.minDimension * 0.22f) }
    }
}

// ------------------------------------------------------------------ how a look colours the pieces

internal class ObStyle(
    val ink: Color,
    val accent: Color,
    val onAccent: Color = Color.White,
    /** Behind the pieces (wheels, chips, cards). */
    val card: Color,
    val serif: Boolean = false,
) {
    val soft get() = ink.copy(alpha = 0.62f)
    val faint get() = ink.copy(alpha = 0.14f)
}

@Composable
internal fun ObTitle(m: ObM, st: ObStyle, s: Int = m.step, size: Int = 27, align: TextAlign = TextAlign.Center, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = if (align == TextAlign.Start) Alignment.Start else Alignment.CenterHorizontally) {
        T(obSay(m, s), size.sp, st.ink, FontWeight.Medium, align = align, serif = st.serif, line = (size * 1.18f).sp)
        Spacer(Modifier.height(8.dp))
        T(obSub(m, s), 15.sp, st.soft, align = align, line = 20.sp)
    }
}

/** The step's main button ("Hi, Pan", "Next", "Start"); faded until the step is answered where that is needed. */
@Composable
internal fun ObGo(m: ObM, s: Int, st: ObStyle, modifier: Modifier = Modifier, label: String = obGo(s)) {
    if (s >= 7) return
    val ready = when (s) { 1 -> m.grown; 6 -> m.promised; else -> true }
    val pressed = m.pressing("go$s")
    Box(
        modifier.fillMaxWidth().height(54.dp).graphicsLayer { val k = if (pressed) 0.96f else 1f; scaleX = k; scaleY = k; alpha = if (ready) 1f else 0.38f }
            .clip(RoundedCornerShape(27.dp)).background(st.accent).tgt("go$s"),
        contentAlignment = Alignment.Center,
    ) { T(label, 16.sp, st.onAccent, FontWeight.Medium) }
}

// ------------------------------------------------------------------ the steps' pieces

/** 1 · The bamboo that grows while you hold (drawn from its foot, [height] dp tall when grown). */
@Composable
internal fun TryPlant(m: ObM, height: Dp = 190.dp, modifier: Modifier = Modifier) {
    val box = height.value / 0.6935f
    Box(modifier.width((box * 0.535f).dp).height(box.dp)) {
        Box(Modifier.fillMaxSize().graphicsLayer { val s = 1.9f; scaleX = s; scaleY = s; transformOrigin = TransformOrigin(0.5f, 0.795f) }) {
            GrowingPlant(PlantSpecies.of(PlantSpecies.JADE_BAMBOO), 3f + 42f * m.grow, Modifier.fillMaxSize(), settled = false, idleMotion = false, touch = false)
        }
    }
}

/** 1 · The hold: a round pad with a leaf, a ring that fills while it is held. */
@Composable
internal fun TryHold(m: ObM, st: ObStyle, modifier: Modifier = Modifier) {
    val down = m.pressing("hold")
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(84.dp).graphicsLayer { val k = if (down) 0.94f else 1f; scaleX = k; scaleY = k }.tgt("hold"), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val r = size.minDimension / 2f - 4.dp.toPx()
                drawCircle(st.accent.copy(alpha = if (m.grown) 0.9f else 0.14f), r)
                drawCircle(st.accent.copy(alpha = 0.45f), r, style = Stroke(1.5.dp.toPx()))
                if (m.grow > 0f && !m.grown) drawArc(st.accent, -90f, 360f * m.grow, false, Offset(center.x - r, center.y - r), Size(2 * r, 2 * r), style = Stroke(4.dp.toPx(), cap = StrokeCap.Round))
            }
            if (m.grown) Icon(Icons.Rounded.Check, null, tint = st.onAccent, modifier = Modifier.size(34.dp))
            else LeafGlyph(st.accent, Modifier.size(30.dp))
        }
        Spacer(Modifier.height(8.dp))
        T(if (m.grown) "grown" else if (m.grow > 0f) "keep holding" else "hold", 13.sp, st.soft)
    }
}

@Composable
internal fun LeafGlyph(color: Color, modifier: Modifier) {
    Canvas(modifier) {
        val w = size.width; val h = size.height
        val p = androidx.compose.ui.graphics.Path().apply {
            moveTo(w * 0.2f, h * 0.85f)
            cubicTo(w * 0.15f, h * 0.35f, w * 0.55f, h * 0.1f, w * 0.88f, h * 0.12f)
            cubicTo(w * 0.9f, h * 0.5f, w * 0.6f, h * 0.88f, w * 0.2f, h * 0.85f)
            close()
        }
        drawPath(p, color)
        drawLine(color.copy(alpha = 0.6f), Offset(w * 0.12f, h * 0.95f), Offset(w * 0.62f, h * 0.42f), 1.6.dp.toPx(), cap = StrokeCap.Round)
    }
}

/** A time wheel: the times 5 minutes apart rolling past the middle, the chosen one big. */
@Composable
internal fun TimeWheel(value: Float, st: ObStyle, tag: String, sun: Boolean, modifier: Modifier = Modifier) {
    val row = 34.dp
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (sun) Canvas(Modifier.size(20.dp)) { sunUp(Offset(center.x, center.y + 4.dp.toPx()), 5.5.dp.toPx(), st.accent, 1.7.dp.toPx()) }
            else MoonGlyph(17.dp, st.accent)
            Spacer(Modifier.width(6.dp))
            T(if (sun) "wake" else "sleep", 14.sp, st.soft)
        }
        Spacer(Modifier.height(8.dp))
        Box(
            Modifier.width(150.dp).height(row * 5).clip(RoundedCornerShape(22.dp)).background(st.card).tgt(tag),
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.fillMaxWidth().height(row + 6.dp).padding(horizontal = 8.dp).clip(RoundedCornerShape(14.dp)).background(st.accent.copy(alpha = 0.13f)))
            val base = floor(value / 5f) * 5f
            val frac = (value - base) / 5f
            Box(Modifier.fillMaxSize().clipToBounds()) {
                for (k in -3..3) {
                    val y = (k - frac)
                    val d = kotlin.math.abs(y)
                    if (d > 2.6f) continue
                    val big = (1f - d).coerceIn(0f, 1f)
                    T(
                        clock(base + k * 5f, suffix = false), (18 + 10 * big).sp, st.ink.copy(alpha = (0.95f - d * 0.33f).coerceIn(0.08f, 1f)),
                        if (big > 0.5f) FontWeight.Normal else FontWeight.Light, digits = true,
                        modifier = Modifier.align(Alignment.Center).offset(y = row * y),
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        T(if (((value.roundToInt() % 1440) / 60) < 12) "am" else "pm", 12.sp, st.soft)
    }
}

/** A permission asked in context: what it is, why (in Pan's words), and Allow, which turns to a tick. */
@Composable
internal fun AllowCard(icon: ImageVector, name: String, why: String, on: Boolean, tag: String, st: ObStyle, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(st.card).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(38.dp).clip(CircleShape).background(st.accent.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = st.accent, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            T(name, 15.sp, st.ink, FontWeight.Medium)
            T(why, 12.sp, st.soft, line = 16.sp)
        }
        Spacer(Modifier.width(8.dp))
        AllowPill(on, tag, st)
    }
}

@Composable
internal fun AllowPill(on: Boolean, tag: String, st: ObStyle) {
    Box(
        Modifier.height(34.dp).width(76.dp).clip(RoundedCornerShape(17.dp))
            .background(if (on) st.accent.copy(alpha = 0.16f) else st.accent).tgt(tag),
        contentAlignment = Alignment.Center,
    ) {
        if (on) Icon(Icons.Rounded.Check, null, tint = st.accent, modifier = Modifier.size(20.dp))
        else T("Allow", 14.sp, st.onAccent, FontWeight.Medium)
    }
}

/** 2 · Wake and sleep, side by side; under them the night's length; then the alarm, asked for in context. */
@Composable
internal fun DayBody(m: ObM, st: ObStyle, modifier: Modifier = Modifier, cardBelow: Boolean = true) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            TimeWheel(m.wake, st, "wake", sun = true)
            TimeWheel(m.sleep, st, "sleep", sun = false)
        }
        Spacer(Modifier.height(10.dp))
        val h = ((m.wake + 1440f - m.sleep) / 60f)
        T("${if (h % 1f < 0.25f) "${h.toInt()}" else "%.1f".format(h)} h of sleep", 14.sp, st.soft)
        if (cardBelow) {
            Spacer(Modifier.height(14.dp))
            AlarmCard(m, st)
        }
    }
}

@Composable
internal fun AlarmCard(m: ObM, st: ObStyle, modifier: Modifier = Modifier) {
    AllowCard(
        Icons.Rounded.Alarm, "Alarms on time", "So I can wake you at ${clock(m.wake)}.", m.alarm, "allow-alarm", st,
        modifier.graphicsLayer { alpha = m.alarmAsk; translationY = (1f - obOut(m.alarmAsk)) * 30.dp.toPx() },
    )
}

private val SUBJECTS = listOf(listOf("Maths", "Physics", "Chemistry"), listOf("Biology", "History", "+"))

/** 3 · The first subject; its time and length (defaults) come in once it is picked. */
@Composable
internal fun SubjectBody(m: ObM, st: ObStyle, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        SUBJECTS.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 4.dp)) {
                row.forEach { s ->
                    val on = s == "Maths" && m.maths
                    val pressed = s == "Maths" && m.pressing("maths")
                    Box(
                        Modifier.graphicsLayer { val k = if (pressed) 0.94f else 1f; scaleX = k; scaleY = k }
                            .clip(RoundedCornerShape(22.dp)).background(if (on) st.accent else st.card)
                            .let { if (s == "Maths") it.tgt("maths") else it }
                            .padding(horizontal = if (s == "+") 18.dp else 17.dp, vertical = 11.dp),
                    ) { T(s, 16.sp, if (on) st.onAccent else st.ink) }
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        Row(
            Modifier.graphicsLayer { alpha = m.mathsIn; translationY = (1f - obOut(m.mathsIn)) * 12.dp.toPx() }
                .clip(RoundedCornerShape(18.dp)).background(st.card).padding(horizontal = 18.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            T("Maths", 15.sp, st.ink, FontWeight.Medium)
            T("  ·  ", 15.sp, st.soft)
            T("9:00 am", 15.sp, st.ink, digits = true)
            T("  ·  ", 15.sp, st.soft)
            T("50 min", 15.sp, st.ink)
        }
    }
}

/** 4 · The push-ups: a number you drag (up for more), neighbours faint above and below. */
@Composable
internal fun CountDial(m: ObM, st: ObStyle, modifier: Modifier = Modifier) {
    val v = m.pushups
    val base = floor(v)
    val frac = v - base
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.width(132.dp).height(150.dp).clip(RoundedCornerShape(24.dp)).background(st.card).tgt("count"), contentAlignment = Alignment.Center) {
            Box(Modifier.fillMaxSize().clipToBounds()) {
                for (k in -2..3) {
                    val y = (k - frac)
                    val d = kotlin.math.abs(y)
                    if (d > 1.9f) continue
                    val big = (1f - d).coerceIn(0f, 1f)
                    T(
                        "${(base + k).toInt()}", (22 + 30 * big).sp, st.ink.copy(alpha = (1f - d * 0.5f).coerceIn(0.1f, 1f)), FontWeight.Light, digits = true,
                        modifier = Modifier.align(Alignment.Center).offset(y = (-50).dp * y),
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        T("push-ups  ↕", 13.sp, st.soft)
    }
}

@Composable
internal fun CameraCard(m: ObM, st: ObStyle, modifier: Modifier = Modifier) {
    AllowCard(
        Icons.Rounded.PhotoCamera, "Camera", "I count them with it. Nothing leaves your phone.", m.camera, "allow-camera", st,
        modifier.graphicsLayer { alpha = m.camAsk; translationY = (1f - obOut(m.camAsk)) * 30.dp.toPx() },
    )
}

/** The morning photo: off unless you turn it on (your note), so it sits here, off. */
@Composable
internal fun MorningPhotoRow(m: ObM, st: ObStyle, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().graphicsLayer { alpha = m.camAsk }.padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        T("Morning photo", 14.sp, st.soft, modifier = Modifier.weight(1f))
        Box(Modifier.width(44.dp).height(26.dp).clip(RoundedCornerShape(13.dp)).background(st.faint)) {
            Box(Modifier.padding(3.dp).size(20.dp).clip(CircleShape).background(st.card))
        }
    }
}

@Composable
internal fun PushBody(m: ObM, st: ObStyle, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        CountDial(m, st)
        Spacer(Modifier.height(16.dp))
        CameraCard(m, st)
        Spacer(Modifier.height(10.dp))
        MorningPhotoRow(m, st)
    }
}

private class Need(val icon: ImageVector, val name: String, val why: String)

private val NEEDS = listOf(
    Need(Icons.Rounded.Notifications, "Notes", "when a block starts and ends"),
    Need(Icons.Rounded.Layers, "Over other apps", "the alarm, even on your lock screen"),
    Need(Icons.Rounded.BatteryChargingFull, "Battery · no limits", "so your phone never stops me"),
    Need(Icons.Rounded.Lock, "Keep me in recents", "lock Bamboo in your recent apps"),
)

/** 5 · The rest of what Bamboo needs with the app closed, one tap each. */
@Composable
internal fun PermList(m: ObM, st: ObStyle, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(st.card).padding(vertical = 6.dp)) {
        NEEDS.forEachIndexed { k, n ->
            val on = m.perms > k
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                val pop = obBack(m.permAt(k))
                Box(Modifier.size(36.dp).graphicsLayer { val s = if (on) 0.9f + 0.1f * pop else 1f; scaleX = s; scaleY = s }.clip(CircleShape).background(st.accent.copy(alpha = if (on) 0.9f else 0.13f)), contentAlignment = Alignment.Center) {
                    Icon(n.icon, null, tint = if (on) st.onAccent else st.accent, modifier = Modifier.size(19.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    T(n.name, 15.sp, st.ink, FontWeight.Medium)
                    T(n.why, 12.sp, st.soft)
                }
                AllowPill(on, "perm$k", st)
            }
        }
    }
}

/** 6 · Pan's paw to hold: a ring fills over two seconds. */
@Composable
internal fun PawHold(m: ObM, st: ObStyle, modifier: Modifier = Modifier) {
    val down = m.pressing("paw")
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(96.dp).graphicsLayer { val k = if (down) 0.94f else 1f; scaleX = k; scaleY = k }.tgt("paw"), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val r = size.minDimension / 2f - 4.dp.toPx()
                drawCircle(if (m.promised) st.accent else st.card, r)
                drawCircle(st.accent.copy(alpha = 0.5f), r, style = Stroke(1.5.dp.toPx()))
                if (m.promise > 0f && !m.promised) drawArc(st.accent, -90f, 360f * m.promise, false, Offset(center.x - r, center.y - r), Size(2 * r, 2 * r), style = Stroke(4.5.dp.toPx(), cap = StrokeCap.Round))
                // A paw: one pad and three toes.
                val ink = if (m.promised) st.onAccent else Color(0xFF2B2B2B)
                val u = r / 3.2f
                drawOval(ink, Offset(center.x - u * 1.05f, center.y - u * 0.1f), Size(u * 2.1f, u * 1.7f))
                listOf(-1.15f to -0.95f, 0f to -1.45f, 1.15f to -0.95f).forEach { (dx, dy) -> drawCircle(ink, u * 0.48f, center + Offset(dx * u, dy * u)) }
            }
        }
        Spacer(Modifier.height(8.dp))
        T(if (m.promised) "promised" else "hold", 13.sp, st.soft)
    }
}

/** 6 · Tomorrow, from your answers. */
@Composable
internal fun Tomorrow(m: ObM, st: ObStyle, modifier: Modifier = Modifier) {
    Column(
        modifier.graphicsLayer { alpha = m.promisedIn; translationY = (1f - obOut(m.promisedIn)) * 16.dp.toPx() }
            .clip(RoundedCornerShape(20.dp)).background(st.card).padding(horizontal = 18.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        T("tomorrow", 12.sp, st.soft)
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Canvas(Modifier.size(18.dp)) { sunUp(Offset(center.x, center.y + 3.dp.toPx()), 5.dp.toPx(), st.accent, 1.6.dp.toPx()) }
                Spacer(Modifier.width(5.dp)); T("6:30", 15.sp, st.ink, digits = true)
            }
            T("15 push-ups", 15.sp, st.ink)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            T("Maths  9:00", 15.sp, st.ink)
            Row(verticalAlignment = Alignment.CenterVertically) { MoonGlyph(14.dp, st.accent); Spacer(Modifier.width(5.dp)); T("10:30", 15.sp, st.ink, digits = true) }
        }
    }
}

@Composable
internal fun PromiseBody(m: ObM, st: ObStyle, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        PawHold(m, st)
        Spacer(Modifier.height(18.dp))
        Tomorrow(m, st)
    }
}

/** The pieces of step [s], under its title, for the looks that stack them. */
@Composable
internal fun ObBody(m: ObM, s: Int, st: ObStyle, modifier: Modifier = Modifier, plant: Boolean = true) {
    Box(modifier, contentAlignment = Alignment.Center) {
        when (s) {
            1 -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (plant) { TryPlant(m, 175.dp); Spacer(Modifier.height(2.dp)) }
                TryHold(m, st)
            }
            2 -> DayBody(m, st)
            3 -> SubjectBody(m, st)
            4 -> PushBody(m, st)
            5 -> PermList(m, st)
            6 -> PromiseBody(m, st)
            else -> {}
        }
    }
}

/** Draws step [s] and the one before it while it slides out: [content] gets the step and how far in it is (−1 to 1). */
@Composable
internal fun BoxScope.Swap(m: ObM, modifier: Modifier = Modifier, dx: Dp = 60.dp, content: @Composable BoxScope.(Int) -> Unit) {
    Box(modifier) {
        if (m.trans < 1f && m.step > 0) {
            val k = obOut(m.trans)
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = 1f - k; translationX = -dx.toPx() * k }) { content(m.step - 1) }
        }
        val k = obOut(m.trans)
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = k; translationX = dx.toPx() * (1f - k) }) { content(m.step) }
    }
}

/** A thin progress line with a leaf at its end. */
@Composable
internal fun LeafProgress(m: ObM, st: ObStyle, modifier: Modifier = Modifier) {
    val f = (m.step - 1 + m.trans).coerceIn(0f, 6f) / 6f
    Canvas(modifier.fillMaxWidth().height(14.dp)) {
        val y = size.height / 2f
        drawLine(st.faint, Offset(0f, y), Offset(size.width, y), 4.dp.toPx(), cap = StrokeCap.Round)
        if (f > 0f) drawLine(st.accent, Offset(0f, y), Offset(size.width * f, y), 4.dp.toPx(), cap = StrokeCap.Round)
        drawCircle(st.accent, 5.dp.toPx(), Offset(size.width * f, y))
    }
}

/** Confetti over the promise (falls for two seconds after it). */
@Composable
internal fun Confetti(m: ObM, modifier: Modifier = Modifier) {
    val k = m.p(45.4f, 48.0f)
    if (k <= 0f || k >= 1f) return
    Canvas(modifier.fillMaxSize()) {
        val s = Seed(7)
        val cols = listOf(Color(0xFF3FB98A), Color(0xFFE5B84B), Color(0xFFE0675C), Color(0xFF5AA9D6), Color(0xFFF2F2F2))
        repeat(60) { i ->
            val x0 = s.f() * size.width
            val v = 0.6f + s.f() * 0.8f
            val y = -20f + (size.height * 0.9f) * k * v + 40f * s.f()
            val x = x0 + kotlin.math.sin(k * 9f + i) * 18f
            val c = cols[i % cols.size].copy(alpha = (1f - k) * 1.4f.coerceAtMost(1f))
            drawRoundRect(c, Offset(x, y), Size(7.dp.toPx(), 11.dp.toPx() * (0.5f + 0.5f * kotlin.math.abs(kotlin.math.cos(k * 12f + i)))), CornerRadius(2f))
        }
    }
}

@Composable
internal fun Bubble(color: Color, modifier: Modifier = Modifier, tailUp: Boolean = true, content: @Composable () -> Unit) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        if (tailUp) Canvas(Modifier.size(22.dp, 10.dp)) {
            val p = androidx.compose.ui.graphics.Path().apply { moveTo(0f, size.height); lineTo(size.width / 2f, 0f); lineTo(size.width, size.height); close() }
            drawPath(p, color)
        }
        Box(Modifier.clip(RoundedCornerShape(24.dp)).background(color).padding(horizontal = 22.dp, vertical = 16.dp)) { content() }
    }
}

internal fun lerpC(a: Color, b: Color, f: Float) = lerp(a, b, f.coerceIn(0f, 1f))
