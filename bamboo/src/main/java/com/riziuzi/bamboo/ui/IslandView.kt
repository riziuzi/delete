package com.riziuzi.bamboo.ui

import android.graphics.Bitmap
import android.graphics.RadialGradient
import android.graphics.Shader
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.riziuzi.bamboo.island.Island
import com.riziuzi.bamboo.island.IslandDecor
import com.riziuzi.bamboo.island.IslandFrame
import com.riziuzi.bamboo.island.IslandLook
import com.riziuzi.bamboo.island.IslandPaint
import com.riziuzi.bamboo.island.Pen
import com.riziuzi.bamboo.island.Tone
import com.riziuzi.bamboo.island.Window
import com.riziuzi.bamboo.world.Plot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalTime
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** The opening pull-back can be switched off (the emulator tests tap plots at known places). */
object IslandIntro {
    @Volatile
    var enabled = true
}

/** Test → Scenes: the island in a chosen weather and time of day. Only the picture changes, never the days. */
enum class IslandScene(val label: String, val look: IslandLook, val minute: Int, val tag: String) {
    MORNING("Good morning", IslandLook.GOOD, 8 * 60, "scene-good"),
    RAIN("Rain", IslandLook.RAIN, 13 * 60, "scene-rain"),
    FROST("Frost", IslandLook.FROST, 9 * 60, "scene-frost"),
    DROUGHT("Drought", IslandLook.DROUGHT, 14 * 60, "scene-drought"),
    HEAT("Heatwave", IslandLook.HEAT, 15 * 60, "scene-heat"),
    EVENING("Evening", IslandLook.GOOD, 18 * 60 + 40, "scene-evening"),
    NIGHT("Night", IslandLook.GOOD, 23 * 60, "scene-night"),
}

object IslandScenes {
    var current: IslandScene? by mutableStateOf(null)
}

/** Android's canvas as a [Pen], for drawing the trees, bamboo and temple into the island picture. */
private class AndroidPen(private val c: android.graphics.Canvas) : Pen {
    private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    private val path = android.graphics.Path()
    private val rect = android.graphics.RectF()

    override fun oval(cx: Float, cy: Float, rx: Float, ry: Float, argb: Int) {
        paint.style = android.graphics.Paint.Style.FILL
        paint.color = argb
        rect.set(cx - rx, cy - ry, cx + rx, cy + ry)
        c.drawOval(rect, paint)
    }

    override fun polygon(xs: FloatArray, ys: FloatArray, argb: Int) {
        path.reset()
        path.moveTo(xs[0], ys[0])
        for (i in 1 until xs.size) path.lineTo(xs[i], ys[i])
        path.close()
        paint.style = android.graphics.Paint.Style.FILL
        paint.color = argb
        c.drawPath(path, paint)
    }

    override fun line(x0: Float, y0: Float, x1: Float, y1: Float, width: Float, argb: Int) {
        paint.style = android.graphics.Paint.Style.STROKE
        paint.strokeWidth = width
        paint.strokeCap = android.graphics.Paint.Cap.ROUND
        paint.color = argb
        c.drawLine(x0, y0, x1, y1, paint)
    }

    override fun leaf(cx: Float, cy: Float, length: Float, width: Float, degrees: Float, argb: Int) {
        c.save()
        c.rotate(degrees, cx, cy)
        paint.style = android.graphics.Paint.Style.FILL
        paint.color = argb
        rect.set(cx - length / 2f, cy - width / 2f, cx + length / 2f, cy + width / 2f)
        c.drawOval(rect, paint)
        c.restore()
    }
}

/** Finished island pictures, kept so the Mountain opens at once the next time (the last three). */
internal object IslandPictures {
    private val cache = object : LinkedHashMap<String, ImageBitmap>(4, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>?): Boolean = size > 3
    }

    fun get(key: String): ImageBitmap? = synchronized(cache) { cache[key] }

    fun put(key: String, b: ImageBitmap) {
        synchronized(cache) { cache[key] = b }
    }

    private fun tone(v: Int): Tone = PlantTone.of(v).let { Tone(it.culm.toArgb(), it.shade.toArgb(), it.node.toArgb(), it.leaf.toArgb()) }

    /** The ground (painted pixel by pixel) with the trees, temple and bamboo drawn on top, for one window. */
    fun render(island: Island, look: IslandLook, plots: List<Plot>, today: Int, win: Window, w: Int, h: Int, keepGoing: () -> Boolean = { true }): ImageBitmap {
        val px = IslandPaint.paint(island, look, win, w, h, keepGoing)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        bmp.setPixels(px, 0, w, 0, 0, w, h)
        IslandDecor.draw(AndroidPen(android.graphics.Canvas(bmp)), island, look, plots, today, win, w.toFloat(), ::tone)
        return bmp.asImageBitmap()
    }

    /** Big pictures are painted one at a time, so quick pinches never pile up work (or memory). */
    private val oneAtATime = Mutex()

    /**
     * Paints a picture away from the screen's thread, one at a time; stops early if it is no longer wanted. Any
     * failure (even running out of memory) only means no new picture: the island never closes the app.
     */
    suspend fun safely(island: Island, look: IslandLook, plots: List<Plot>, today: Int, win: Window, w: Int, h: Int): ImageBitmap? =
        try {
            oneAtATime.withLock {
                withContext(Dispatchers.Default) {
                    val bmp = render(island, look, plots, today, win, w, h) { isActive }
                    ensureActive()
                    bmp
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            android.util.Log.w("Bamboo", "Island picture failed", t)
            null
        }
}

/** Where the camera looks: [zoom] 1 shows the whole island; [cx], [cy] is the world point in the middle. */
@Stable
internal class IslandCamera {
    var zoom by mutableFloatStateOf(1f)
    var cx by mutableFloatStateOf(Island.WIDTH / 2f)
    var cy by mutableFloatStateOf(400f)
    var placed = false
    var introDone = false

    fun window(fit: Window): Window = IslandFrame.window(fit, zoom, cx, cy)

    fun clamp(fit: Window) {
        val (z, x, y) = IslandFrame.clamp(fit, zoom, cx, cy, MAX_ZOOM)
        zoom = z
        cx = x
        cy = y
    }

    fun home(fit: Window) {
        zoom = 1f
        cx = fit.x0 + fit.w / 2f
        cy = fit.y0 + fit.h / 2f
    }

    companion object {
        const val MAX_ZOOM = 3f
    }
}

/**
 * How light it is at [minute] of the day: a colour the picture is multiplied by (white in the day, warm at dawn
 * and dusk, deep blue at night) and how much it is night (0 to 1).
 */
internal fun daylight(minute: Int): Pair<Color, Float> {
    val m = ((minute % 1440) + 1440) % 1440
    val night = when {
        m < 300 || m >= 1230 -> 1f
        m < 420 -> 1f - (m - 300) / 120f
        m < 1050 -> 0f
        else -> (m - 1050) / 180f
    }
    val warm = if (m in 300 until 420 || m in 1050 until 1230) (1f - abs(night - 0.5f) * 2f).coerceIn(0f, 1f) else 0f
    fun mix(a: Float, b: Float, t: Float) = a + (b - a) * t
    val wr = mix(1f, 1f, warm)
    val wg = mix(1f, 0.84f, warm)
    val wb = mix(1f, 0.70f, warm)
    val n = (night * night * (3 - 2 * night))
    return Color(mix(wr, 0.36f, n), mix(wg, 0.42f, n), mix(wb, 0.66f, n)) to night
}

private class Cloud(val x: Float, val y: Float, val scale: Float, val speed: Float, val low: Boolean)

private fun clouds(look: IslandLook): List<Cloud> = when (look) {
    IslandLook.GOOD -> listOf(Cloud(80f, -340f, 1.4f, 5f, false), Cloud(560f, -250f, 1.1f, 3.5f, false), Cloud(860f, -400f, 0.9f, 6f, false), Cloud(150f, 560f, 1.5f, 4f, true))
    IslandLook.RAIN -> listOf(
        Cloud(0f, -330f, 1.9f, 6f, false), Cloud(420f, -280f, 1.7f, 5f, false), Cloud(820f, -370f, 1.6f, 7f, false),
        Cloud(250f, 300f, 1.5f, 5f, true),
    )
    IslandLook.FROST -> listOf(Cloud(120f, -330f, 1.5f, 3f, false), Cloud(640f, -260f, 1.3f, 2.5f, false), Cloud(400f, 420f, 1.4f, 3f, true))
    IslandLook.DROUGHT -> listOf(Cloud(600f, -380f, 0.8f, 2f, false))
    IslandLook.HEAT -> emptyList()
}

private fun cloudPicture(): ImageBitmap {
    val b = Bitmap.createBitmap(240, 96, Bitmap.Config.ARGB_8888)
    val c = android.graphics.Canvas(b)
    val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    val blobs = listOf(floatArrayOf(70f, 58f, 40f), floatArrayOf(120f, 46f, 46f), floatArrayOf(170f, 58f, 38f), floatArrayOf(100f, 64f, 32f), floatArrayOf(145f, 66f, 30f))
    for (bl in blobs) {
        p.shader = RadialGradient(bl[0], bl[1], bl[2], intArrayOf(0xF2FFFFFF.toInt(), 0xC8FFFFFF.toInt(), 0x00FFFFFF), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        c.drawCircle(bl[0], bl[1], bl[2], p)
    }
    return b.asImageBitmap()
}

private fun plotSignature(plots: List<Plot>, today: Int): String = buildString {
    append(today).append('|')
    for (p in plots) {
        append(p.index).append(':')
        for (pl in p.plants) append(if (pl.mother) 'M' else 's').append(pl.variety).append('/').append(pl.species)
        append(',')
    }
}

private fun animationsOff(ctx: android.content.Context): Boolean =
    runCatching { Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }.getOrDefault(false)

/**
 * The island, full screen (the living mountain, build 30): the ground painted once into a picture and drawn
 * every frame with the time of day's light, then the sun or moon and stars, drifting clouds, rain or snow, and a
 * soft glow on today's plot. Drag to move around, pinch to zoom (the picture is painted again sharply once you
 * stop), double-tap to see the whole island again; tap a plot to see its day.
 */
@Composable
fun IslandView(
    island: Island?,
    look: IslandLook,
    plots: List<Plot>,
    today: Int,
    /** A fixed time of day in minutes (Test scenes), or null for the phone's clock. */
    minuteOfDay: Int?,
    /** The plot the opening pull-back starts from (today's). */
    focusPlot: Int?,
    /** A plot to show a little label over, with its words. */
    bubble: Pair<Int, String>?,
    onTap: (Int?) -> Unit,
    onTouch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ctx = LocalContext.current
    val density = LocalDensity.current
    var size by remember { mutableStateOf(IntSize.Zero) }
    val camera = remember { IslandCamera() }
    val scope = rememberCoroutineScope()
    // Read through the state each time, so gesture handlers set up once always see the current size.
    fun currentFit(): Window? = if (size.width > 0 && size.height > 0) IslandFrame.fit(size.width.toFloat(), size.height.toFloat()) else null
    val fit = currentFit()
    val islandNow by rememberUpdatedState(island)
    val todayNow by rememberUpdatedState(today)
    val tapNow by rememberUpdatedState(onTap)
    val touchNow by rememberUpdatedState(onTouch)
    val palette = remember(look) { IslandPaint.palette(look) }

    // The picture of the whole island at this size: from memory if it was made before, else made now (a quick
    // rough one first, then the full one). The old picture stays up until the new one is ready.
    val sig = remember(plots, today) { plotSignature(plots, today) }
    val key = if (island != null && fit != null) "${island.seed}/${island.capacity}/$look/${size.width}x${size.height}/$sig" else null
    var base by remember { mutableStateOf<Pair<String, ImageBitmap>?>(null) }
    LaunchedEffect(key) {
        if (key == null || island == null || fit == null) return@LaunchedEffect
        IslandPictures.get(key)?.let {
            base = key to it
            return@LaunchedEffect
        }
        val w = size.width
        val h = size.height
        if (base == null) {
            IslandPictures.safely(island, look, plots, today, fit, max(1, w / 3), max(1, h / 3))?.let { base = "$key#quick" to it }
        }
        val full = IslandPictures.safely(island, look, plots, today, fit, w, h) ?: return@LaunchedEffect
        IslandPictures.put(key, full)
        base = key to full
    }
    val cachedNow = if (base?.first == key) null else key?.let { IslandPictures.get(it) }
    val picture = cachedNow ?: base?.second
    // Ready (for the tests): the full picture for what is shown now is up and the opening pull-back is over.
    val ready = picture != null && (cachedNow != null || base?.first == key)

    // Zoomed in and still for a moment: paint what is on screen again at full sharpness.
    var sharp by remember { mutableStateOf<Pair<Window, ImageBitmap>?>(null) }
    LaunchedEffect(key) {
        sharp = null
        if (key == null || island == null || fit == null) return@LaunchedEffect
        val w = size.width
        val h = size.height
        snapshotFlow { Triple(camera.zoom, camera.cx, camera.cy) }.collectLatest { (z, x, y) ->
            if (z < 1.08f) {
                sharp = null
                return@collectLatest
            }
            delay(300)
            val win = IslandFrame.window(fit, z, x, y)
            val bmp = IslandPictures.safely(island, look, plots, today, win, w, h) ?: return@collectLatest
            sharp = win to bmp
        }
    }

    // The opening pull-back: start close on today's plot, then pull back to the whole island.
    var introPending by remember { mutableStateOf(false) }
    SideEffect {
        if (picture != null && island != null && fit != null && !camera.introDone) {
            camera.introDone = true
            if (IslandIntro.enabled && !animationsOff(ctx)) {
                val target = focusPlot?.let { island.plots.getOrNull(it) } ?: island.village
                camera.zoom = 2.2f
                camera.cx = target.x
                camera.cy = target.y - island.lift(target.level) - 20f
                camera.clamp(fit)
                introPending = true
            }
        }
    }
    LaunchedEffect(introPending) {
        if (!introPending || fit == null) return@LaunchedEffect
        val z0 = camera.zoom
        val x0 = camera.cx
        val y0 = camera.cy
        val hx = fit.x0 + fit.w / 2f
        val hy = fit.y0 + fit.h / 2f
        delay(150)
        Animatable(0f).animateTo(1f, tween(1200, easing = FastOutSlowInEasing)) {
            camera.zoom = z0 + (1f - z0) * value
            camera.cx = x0 + (hx - x0) * value
            camera.cy = y0 + (hy - y0) * value
            camera.clamp(fit)
        }
        introPending = false
    }

    // A clock for everything that moves (it stands still in tests, like all endless animations).
    val clock = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        val power = ctx.getSystemService(android.os.PowerManager::class.java)
        var start = -1L
        while (true) {
            withInfiniteAnimationFrameNanos { t ->
                if (start < 0) start = t
                clock.floatValue = (t - start) / 1e9f
            }
            // Battery saver: every other frame only (30 a second).
            if (power?.isPowerSaveMode == true) withInfiniteAnimationFrameNanos { }
        }
    }

    var fling by remember { mutableStateOf<Job?>(null) }
    val cloud = remember { cloudPicture() }
    val rain = remember { java.util.Random(5).let { r -> FloatArray(450) { r.nextFloat() } } }
    val stars = remember { java.util.Random(9).let { r -> FloatArray(120) { r.nextFloat() } } }

    fun panZoom(centroid: Offset, pan: Offset, zoom: Float) {
        val f = currentFit() ?: return
        val before = camera.window(f)
        val s = size.width / before.w
        val wx = before.x0 + centroid.x / s
        val wy = before.y0 + centroid.y / s
        camera.zoom = (camera.zoom * zoom).coerceIn(1f, IslandCamera.MAX_ZOOM)
        val w2 = f.w / camera.zoom
        val h2 = f.h / camera.zoom
        val s2 = size.width / w2
        camera.cx = wx - (centroid.x + pan.x) / s2 + w2 / 2f
        camera.cy = wy - (centroid.y + pan.y) / s2 + h2 / 2f
        camera.clamp(f)
    }

    fun goHome() {
        val f = currentFit() ?: return
        fling?.cancel()
        introPending = false
        val z0 = camera.zoom
        val x0 = camera.cx
        val y0 = camera.cy
        scope.launch {
            Animatable(0f).animateTo(1f, tween(400, easing = FastOutSlowInEasing)) {
                camera.zoom = z0 + (1f - z0) * value
                camera.cx = x0 + (f.x0 + f.w / 2f - x0) * value
                camera.cy = y0 + (f.y0 + f.h / 2f - y0) * value
                camera.clamp(f)
            }
        }
    }

    /** The plot under a tap (the middle of its bamboo), within a finger's width. */
    fun plotAt(p: Offset): Int? {
        val isl = islandNow ?: return null
        val f = currentFit() ?: return null
        val win = camera.window(f)
        val vw = size.width.toFloat()
        val k = IslandDecor.K * vw / win.w
        val reach = with(density) { 30.dp.toPx() }
        var best: Int? = null
        var bestD = reach
        for (i in 0..min(todayNow, isl.plots.lastIndex)) {
            val sp = isl.plots[i]
            val x = IslandFrame.sx(sp.x, win, vw)
            val y = IslandFrame.sy(isl, sp, win, vw) - 8f * k
            val d = kotlin.math.hypot(x - p.x, y - p.y)
            if (d < bestD) {
                bestD = d
                best = i
            }
        }
        return best
    }

    Box(modifier.onSizeChanged {
        size = it
        if (!camera.placed && it.width > 0 && it.height > 0) {
            camera.home(IslandFrame.fit(it.width.toFloat(), it.height.toFloat()))
            camera.placed = true
        }
    }) {
        Canvas(
            Modifier.fillMaxSize().testTag("mountain-canvas")
                .semantics { contentDescription = "Your island. Drag to move around, pinch to zoom, tap a plot to see its day." }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onDoubleTap = { goHome() },
                        onTap = { tapNow(plotAt(it)) },
                    )
                }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        touchNow()
                        fling?.cancel()
                        introPending = false
                        val slop = viewConfiguration.touchSlop
                        var zoomTotal = 1f
                        var panTotal = Offset.Zero
                        var moving = false
                        val tracker = VelocityTracker()
                        tracker.addPosition(down.uptimeMillis, down.position)
                        while (true) {
                            val event = awaitPointerEvent()
                            if (event.changes.any { it.isConsumed }) break
                            val zoom = event.calculateZoom()
                            val pan = event.calculatePan()
                            if (!moving) {
                                zoomTotal *= zoom
                                panTotal += pan
                                val spread = event.calculateCentroidSize(useCurrent = false)
                                if (abs(1f - zoomTotal) * spread > slop || panTotal.getDistance() > slop) moving = true
                            }
                            if (moving) {
                                val c = event.calculateCentroid(useCurrent = false)
                                if (c != Offset.Unspecified) panZoom(c, pan, zoom)
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                            }
                            val pressed = event.changes.filter { it.pressed }
                            if (pressed.size == 1) tracker.addPosition(pressed[0].uptimeMillis, pressed[0].position) else tracker.resetTracking()
                            if (pressed.isEmpty()) break
                        }
                        if (moving) {
                            val v = tracker.calculateVelocity()
                            val f = currentFit()
                            if (f != null) {
                                val s = size.width / camera.window(f).w
                                var vx = (-v.x / s).coerceIn(-3000f, 3000f)
                                var vy = (-v.y / s).coerceIn(-3000f, 3000f)
                                fling = scope.launch {
                                    var last = androidx.compose.runtime.withFrameNanos { it }
                                    while (abs(vx) + abs(vy) > 15f) {
                                        val now = androidx.compose.runtime.withFrameNanos { it }
                                        val dt = (now - last) / 1e9f
                                        last = now
                                        val bx = camera.cx + vx * dt
                                        val by = camera.cy + vy * dt
                                        camera.cx = bx
                                        camera.cy = by
                                        camera.clamp(f)
                                        if (camera.cx != bx) vx = 0f
                                        if (camera.cy != by) vy = 0f
                                        val decay = exp(-4f * dt)
                                        vx *= decay
                                        vy *= decay
                                    }
                                }
                            }
                        }
                    }
                },
        ) {
            val f = fit
            val pic = picture
            val minute = minuteOfDay ?: LocalTime.now().let { it.hour * 60 + it.minute }
            val (light, night) = daylight(minute)
            val tint = if (light == Color.White) null else ColorFilter.lighting(light, Color(0f, 0.01f, 0.04f * night))
            if (f == null || pic == null) {
                drawRect(Brush.verticalGradient(listOf(Color(palette.skyTop or -0x1000000), Color(palette.skyLow or -0x1000000), Color(palette.seaFar or -0x1000000), Color(palette.seaNear or -0x1000000))), colorFilter = tint)
                return@Canvas
            }
            val win = camera.window(f)
            val sv = size.width / win.w
            val sh = sharp
            if (sh != null && sh.first == win) {
                drawImage(sh.second, colorFilter = tint)
            } else {
                val picScale = pic.width / f.w
                withTransform({
                    translate(left = -(win.x0 - f.x0) * sv, top = -(win.y0 - f.y0) * sv)
                    scale(sv / picScale, sv / picScale, pivot = Offset.Zero)
                }) { drawImage(pic, colorFilter = tint) }
            }
            val t = clock.floatValue
            fun scr(x: Float, y: Float) = Offset((x - win.x0) * sv, (y - win.y0) * sv)
            // The moving layers are extras: if one ever fails, the island stays up without it.
            runCatching {
                sky(scr(770f, -190f), sv, night, t, look, stars, win)
                weather(look, t, sv, win, cloud, rain, tint, night)
            }
            // Today's plot glows softly.
            val isl = island
            if (isl != null && today in 0 until isl.capacity) {
                val sp = isl.plots[today]
                val c = Offset(IslandFrame.sx(sp.x, win, size.width.toFloat()), IslandFrame.sy(isl, sp, win, size.width.toFloat()) - 4f * IslandDecor.K * sv)
                val pulse = 0.5f + 0.5f * sin(t * 2.2f)
                val r = 15f * IslandDecor.K * sv
                drawCircle(Brush.radialGradient(listOf(Color(0xFFFFD86B).copy(alpha = 0.55f + 0.25f * pulse), Color(0x00FFD86B)), c, r), r, c)
            }
        }

        // The label over a tapped plot, kept above it while the island moves.
        if (bubble != null && island != null && fit != null) {
            val (index, words) = bubble
            val spot = island.plots.getOrNull(index)
            if (spot != null) {
                val gap = with(density) { 10.dp.roundToPx() }
                Box(
                    Modifier.fillMaxSize().layout { m, c ->
                        val p = m.measure(Constraints(maxWidth = c.maxWidth))
                        layout(c.maxWidth, c.maxHeight) {
                            val win = camera.window(fit)
                            val vw = size.width.toFloat()
                            val k = IslandDecor.K * vw / win.w
                            val x = IslandFrame.sx(spot.x, win, vw).toInt()
                            val y = (IslandFrame.sy(island, spot, win, vw) - 30f * k).toInt()
                            p.place((x - p.width / 2).coerceIn(gap, max(gap, c.maxWidth - p.width - gap)), y - p.height - gap)
                        }
                    },
                ) {
                    Text(
                        words, style = MaterialTheme.typography.labelLarge, color = Bamboo.Ink,
                        modifier = Modifier.widthIn(max = 260.dp).shadow(6.dp, RoundedCornerShape(14.dp)).clip(RoundedCornerShape(14.dp))
                            .background(Color.White.copy(alpha = 0.96f)).padding(horizontal = 12.dp, vertical = 8.dp).testTag("plot-bubble"),
                    )
                }
            }
        }
        if (ready && !introPending) Box(Modifier.size(1.dp).testTag("island-ready"))
    }
}

/** The sun by day; the moon and twinkling stars by night. */
private fun DrawScope.sky(at: Offset, sv: Float, night: Float, t: Float, look: IslandLook, stars: FloatArray, win: Window) {
    if (night < 0.75f && look != IslandLook.RAIN) {
        val a = 1f - night / 0.75f
        val glow = 150f * sv
        drawCircle(Brush.radialGradient(listOf(Color(0xFFFFF4D6).copy(alpha = 0.6f * a), Color(0x00FFF4D6)), at, glow), glow, at)
        drawCircle(Color(0xFFFFEDC2).copy(alpha = a), 30f * sv, at)
    }
    if (night > 0.3f) {
        val a = ((night - 0.3f) / 0.7f).coerceIn(0f, 1f)
        for (i in 0 until stars.size / 3) {
            val x = (stars[i * 3] * 1000f - win.x0) * sv
            val y = (-40f - stars[i * 3 + 1] * 460f - win.y0) * sv
            val tw = 0.55f + 0.45f * sin(t * (1.2f + stars[i * 3 + 2] * 2f) + i)
            drawCircle(Color.White.copy(alpha = a * tw), (1f + stars[i * 3 + 2] * 1.4f) * sv.coerceAtLeast(1f), Offset(x, y))
        }
        val r = 26f * sv
        val moon = Path().apply { addOval(Rect(at, r)) }
        val bite = Path().apply { addOval(Rect(Offset(at.x + r * 0.55f, at.y - r * 0.3f), r * 0.92f)) }
        drawPath(Path().apply { op(moon, bite, PathOperation.Difference) }, Color(0xFFF6F2DE).copy(alpha = a))
    }
}

/** Clouds drifting across (and their shadows on the land), and rain, snow, heat shimmer or dry haze. */
private fun DrawScope.weather(look: IslandLook, t: Float, sv: Float, win: Window, cloud: ImageBitmap, rain: FloatArray, tint: ColorFilter?, night: Float) {
    val grey = when (look) {
        IslandLook.RAIN -> Color(0xFFB4BCC6)
        IslandLook.FROST -> Color(0xFFE6ECF2)
        else -> Color.White
    }
    val dim = 1f - 0.55f * night
    val cloudColor = Color(grey.red * dim, grey.green * dim, grey.blue * (dim + 0.1f * night).coerceAtMost(1f))
    for (c in clouds(look)) {
        val span = 1700f
        val x = ((c.x + t * c.speed + 350f) % span + span) % span - 350f
        val w = 260f * c.scale
        val h = 104f * c.scale
        val dst = IntSize((w * sv).toInt().coerceAtLeast(1), (h * sv).toInt().coerceAtLeast(1))
        if (c.low) {
            // Its shadow on the land below.
            drawImage(
                cloud, dstOffset = IntOffset(((x + 30f - win.x0) * sv).toInt(), ((c.y + 140f - win.y0) * sv).toInt()), dstSize = dst,
                alpha = 0.16f, colorFilter = ColorFilter.tint(Color(0xFF142A1E), BlendMode.SrcIn),
            )
        }
        drawImage(
            cloud, dstOffset = IntOffset(((x - win.x0) * sv).toInt(), ((c.y - win.y0) * sv).toInt()), dstSize = dst,
            alpha = if (c.low) 0.5f else 0.95f, colorFilter = ColorFilter.tint(cloudColor, BlendMode.Modulate),
        )
    }
    val w = size.width
    val h = size.height
    val dp = density
    when (look) {
        IslandLook.RAIN -> {
            val n = rain.size / 3
            for (i in 0 until n) {
                val x0 = rain[i * 3] * w
                val y0 = rain[i * 3 + 1] * h
                val speed = 0.8f + rain[i * 3 + 2] * 0.5f
                val y = ((y0 + t * h * speed) % (h + 60f)) - 30f
                val x = (((x0 - (y - y0) * 0.22f) % w) + w) % w
                drawLine(Color.White.copy(alpha = 0.32f), Offset(x, y), Offset(x - 4f * dp, y + 16f * dp), strokeWidth = 1.2f * dp)
            }
        }
        IslandLook.FROST -> {
            val n = rain.size / 3
            for (i in 0 until n * 3 / 4) {
                val x0 = rain[i * 3] * w
                val y0 = rain[i * 3 + 1] * h
                val speed = 0.6f + rain[i * 3 + 2] * 0.8f
                val y = (y0 + t * 38f * dp * speed) % h
                val x = x0 + sin(t * 1.3f + i) * 8f * dp
                drawCircle(Color.White.copy(alpha = 0.85f), (1.3f + rain[i * 3 + 2] * 1.6f) * dp, Offset(x, y))
            }
        }
        IslandLook.HEAT -> {
            for (k in 0 until 5) {
                val y = h * (0.32f + 0.13f * k) + sin(t * 1.7f + k) * 10f * dp
                drawRect(
                    Brush.verticalGradient(listOf(Color(0x00FFB070), Color(0x1AFFB070), Color(0x00FFB070)), startY = y - 32f * dp, endY = y + 32f * dp),
                    topLeft = Offset(0f, y - 32f * dp), size = Size(w, 64f * dp),
                )
            }
        }
        IslandLook.DROUGHT -> drawRect(Color(0x14FFDCA0))
        IslandLook.GOOD -> Unit
    }
}
