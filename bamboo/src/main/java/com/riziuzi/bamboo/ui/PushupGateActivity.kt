package com.riziuzi.bamboo.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.riziuzi.bamboo.R
import com.riziuzi.bamboo.core.Rules
import com.riziuzi.bamboo.pose.Body
import com.riziuzi.bamboo.pose.Joint
import com.riziuzi.bamboo.pose.PoseFrameAnalyzer
import com.riziuzi.bamboo.pose.Pt
import com.riziuzi.bamboo.pose.PushUpCounter
import com.riziuzi.bamboo.sleep.SleepEngine
import com.riziuzi.bamboo.sleep.SleepService
import com.riziuzi.bamboo.ui.home.PushupGlyph
import com.riziuzi.bamboo.ui.home.ZzGlyph
import java.util.concurrent.Executors

/**
 * The Camera Push-up Gate (handbook Ch 2): opens over the lock screen at the wake-up time. The phone counts
 * push-ups from the camera by itself (nothing is saved or sent). The knocking stops at the first push-up, and
 * the alarm ends after 10.
 */
class PushupGateActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        // Back does not close the alarm; the push-ups do.
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (SleepEngine.state(this@PushupGateActivity)?.ringing != true) finish()
            }
        })
        setContent { BambooTheme { GateScreen(onClose = { finishAndOpenApp() }) } }
    }

    private fun finishAndOpenApp() {
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
        finish()
    }

    companion object {
        fun intent(ctx: Context): Intent = Intent(ctx, PushupGateActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NO_USER_ACTION)
    }
}

private val Mint = Color(0xFF9BE8A8)

/**
 * Round 4, B: the front camera fills the screen so you see yourself; the count sits low, where the day view's digits
 * are. Round 5: only the push-ups end it (no ✕), and while the room is too dark to see you the screen turns into a
 * soft light and asks for light. Round 7 (your picks 3, 4 and 6): nothing is drawn on your arms. A soft glow sits
 * behind your head and shoulders, two faint lines show where your shoulders start and how low to go, a bar follows
 * your shoulders down, and a line around the screen's edge fills a tenth per push-up. Each push-up makes a very soft
 * click (no vibration, so the phone doesn't slide).
 */
@Composable
private fun GateScreen(onClose: () -> Unit) {
    val ctx = LocalContext.current
    val state = remember { SleepEngine.state(ctx) }
    var hasCamera by remember {
        mutableStateOf(ctx.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { hasCamera = it }
    val counter = remember { PushUpCounter() }
    var count by remember { mutableIntStateOf(0) }
    var depth by remember { mutableFloatStateOf(0f) }
    var joints by remember { mutableStateOf<Map<Joint, Pt>>(emptyMap()) }
    var light by remember { mutableIntStateOf(128) }
    // Where the shoulders are at the top of a push-up and at the bottom (screen y), learned as you go.
    var upY by remember { mutableFloatStateOf(Float.NaN) }
    var downY by remember { mutableFloatStateOf(Float.NaN) }
    val click = remember { RepClick(ctx) }
    DisposableEffect(Unit) { onDispose { click.release() } }
    var lastSeenAt by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var done by remember { mutableStateOf(false) }
    val target = Rules.WAKE_PUSHUPS
    // The quiet minute ("I'm waking up") is kept by the sleep engine; read it twice a second.
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        if (Motion.calm) return@LaunchedEffect // tests: the change listener below refreshes it instead
        while (true) {
            now = System.currentTimeMillis()
            kotlinx.coroutines.delay(500)
        }
    }
    val live = remember(now) { SleepEngine.state(ctx) }
    val ringing = live?.ringing == true
    val quietLeft = live?.quietUntilUtc?.let { it - now }?.takeIf { it > 0 }

    fun onBody(b: Body?, view: Map<Joint, Pt>, t: Long) {
        joints = view
        if (view.isNotEmpty()) lastSeenAt = t
        if (done) return
        val s = counter.update(b, t)
        depth = s.progress
        val sh = listOfNotNull(view[Joint.L_SHOULDER], view[Joint.R_SHOULDER])
        if (sh.isNotEmpty()) {
            val y = sh.map { it.y }.average().toFloat()
            if (s.progress < 0.1f) upY = if (upY.isNaN()) y else upY + (y - upY) * 0.2f
            if (s.progress > 0.9f) downY = if (downY.isNaN()) y else downY + (y - downY) * 0.3f
        }
        if (s.count != count) {
            if (count == 0 && s.count > 0) SleepService.firstRep(ctx)
            if (s.count > count) click.play()
            count = s.count
            if (count >= target) {
                done = true
                SleepService.done(ctx)
            }
        }
    }

    if (state == null) {
        Box(Modifier.fillMaxSize().background(Color.Black).testTag("gate"), contentAlignment = Alignment.Center) {
            RoundGlyph(onClose, Modifier.testTag("gate-open")) { Text("✓", fontSize = 26.sp, color = Color.White) }
        }
        return
    }
    Box(Modifier.fillMaxSize().background(Color.Black).testTag("gate")) {
        if (hasCamera) CameraWithPose(onLight = { light = (light * 3 + it) / 4 }) { b, v, t -> onBody(b, v, t) }
        // Too dark to see you: very dark, or dim with no one seen for a moment.
        val needLight = hasCamera && !done && (light < DARK || (light < DIM && now - lastSeenAt > 1_500))
        val activity = ctx as? android.app.Activity
        LaunchedEffect(needLight) {
            // The screen itself lights your face: full brightness while it asks for light.
            activity?.window?.let { w ->
                w.attributes = w.attributes.apply {
                    screenBrightness = if (needLight) 1f else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                }
            }
        }
        GateOverlay(
            hasCamera = hasCamera,
            joints = joints,
            count = count,
            target = target,
            depth = depth,
            upY = upY,
            downY = downY,
            done = done,
            onAskCamera = { ask.launch(Manifest.permission.CAMERA) },
            needLight = needLight,
            waking = when {
                done || count > 0 || !ringing -> null
                quietLeft != null -> ((quietLeft + 999) / 1000).toInt()
                else -> 0
            },
            onWaking = {
                SleepService.quiet(ctx)
                now = System.currentTimeMillis()
            },
        )
    }
    var closed by remember { mutableStateOf(false) }
    val closeOnce = { if (!closed) { closed = true; onClose() } }
    LaunchedEffect(done) { if (done) kotlinx.coroutines.delay(1500).also { closeOnce() } }
    // The block may also end elsewhere (from the notification, the ✕, or the ring limit): close then too.
    DisposableEffect(Unit) {
        val p = ctx.getSharedPreferences("sleep", Context.MODE_PRIVATE)
        val l = android.content.SharedPreferences.OnSharedPreferenceChangeListener { sp, _ ->
            now = System.currentTimeMillis()
            if (sp.getString("blockId", null) == null) closeOnce()
        }
        p.registerOnSharedPreferenceChangeListener(l)
        onDispose { p.unregisterOnSharedPreferenceChangeListener(l) }
    }
}

/**
 * Everything drawn over the camera. [upY] and [downY] are where the shoulders are at the top and the bottom of a
 * push-up (NaN until seen). [waking] is null when the quiet minute can't be asked for, 0 when it can, and the seconds
 * left while it runs.
 */
@Composable
private fun BoxScope.GateOverlay(
    hasCamera: Boolean,
    joints: Map<Joint, Pt>,
    count: Int,
    target: Int,
    depth: Float,
    upY: Float,
    downY: Float,
    done: Boolean,
    onAskCamera: () -> Unit,
    needLight: Boolean,
    waking: Int?,
    onWaking: () -> Unit,
) {
    // Dark at the top and the bottom only, so the middle of the picture stays clear.
    Box(
        Modifier.fillMaxSize().background(
            Brush.verticalGradient(
                0f to Color.Black.copy(alpha = 0.35f), 0.25f to Color.Transparent,
                0.68f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.6f),
            ),
        ),
    )
    val shown = rememberSmooth(joints)
    BodyGlow(shown, depth, Modifier.fillMaxSize())
    DepthLines(shown, depth, upY, downY, Modifier.fillMaxSize())
    EdgeRing(count, target, done, Modifier.fillMaxSize())
    LightAsk(needLight)
    val wash by animateFloatAsState(if (done) 0.18f else 0f, tween(600), label = "wash")
    if (wash > 0f) Box(Modifier.fillMaxSize().background(Color(0xFFFFF0C8).copy(alpha = wash)))

    // No body seen yet: the push-up figure shows what to do.
    AnimatedVisibility(
        hasCamera && joints.isEmpty() && !done && !needLight, Modifier.align(Alignment.Center),
        enter = fadeIn(tween(400)), exit = fadeOut(tween(300)),
    ) { PushupGlyph(110.dp, Color.White.copy(alpha = 0.7f)) }

    if (!hasCamera) {
        RoundGlyph(onAskCamera, Modifier.align(Alignment.Center).testTag("gate-camera"), size = 96) { CameraGlyph(Modifier.size(40.dp)) }
    }

    // The quiet minute, top centre: zZ to ask for it, then its seconds.
    if (waking != null) {
        Box(Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 20.dp)) {
            if (waking > 0) {
                Text("$waking", style = TabularDigits.copy(fontSize = 22.sp, fontWeight = FontWeight.Light), color = Color.White.copy(alpha = 0.85f), modifier = Modifier.testTag("gate-quiet"))
            } else {
                RoundGlyph(onWaking, Modifier.testTag("gate-waking"), size = 52) { ZzGlyph(24.dp, Color.White) }
            }
        }
    }

    Column(
        Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(bottom = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Count(count, done)
        Spacer(Modifier.height(44.dp))
        Spacer(Modifier.height(64.dp))
    }
}

/** A joint as drawn: where it is shown now and how visible (it fades in and out instead of blinking). */
private class Shown(val at: Offset, val alpha: Float)

/**
 * The dots follow the tracked joints smoothly. Small shakes move them slowly (so they settle) and big moves fast (so
 * they keep up); a joint that drops out for a frame fades instead of blinking. Only the drawing is smoothed: the
 * push-up counter reads the raw joints.
 */
@Composable
private fun rememberSmooth(target: Map<Joint, Pt>): Map<Joint, Shown> {
    if (Motion.calm) return target.mapValues { Shown(Offset(it.value.x, it.value.y), 1f) }
    val shown = remember { mutableStateMapOf<Joint, Shown>() }
    val latest by rememberUpdatedState(target)
    LaunchedEffect(Unit) {
        var last = 0L
        while (true) withFrameNanos { n ->
            val dt = if (last == 0L) 0.016f else ((n - last) / 1e9f).coerceIn(0f, 0.05f)
            last = n
            val goals = latest
            (goals.keys + shown.keys).forEach { j ->
                val cur = shown[j]
                val g = goals[j]
                if (g == null) {
                    val a = (cur?.alpha ?: 0f) - dt / 0.35f
                    if (a <= 0.02f || cur == null) shown.remove(j) else shown[j] = Shown(cur.at, a)
                } else {
                    val goal = Offset(g.x, g.y)
                    if (cur == null) {
                        shown[j] = Shown(goal, 0f)
                    } else {
                        val d = goal - cur.at
                        // Slow when the move is a shake of a few pixels, quick when it is a real move.
                        val rate = 3.5f + (d.getDistance() / 18f).coerceAtMost(14f)
                        val k = 1f - kotlin.math.exp(-dt * rate)
                        shown[j] = Shown(cur.at + d * k, (cur.alpha + dt / 0.25f).coerceAtMost(1f))
                    }
                }
            }
        }
    }
    return shown
}

/** Round 7, 6: a soft light behind your head and shoulders that breathes with you, brighter at the bottom. */
@Composable
private fun BodyGlow(joints: Map<Joint, Shown>, depth: Float, modifier: Modifier) {
    Canvas(modifier) {
        val l = joints[Joint.L_SHOULDER] ?: return@Canvas
        val r = joints[Joint.R_SHOULDER] ?: return@Canvas
        val mid = (l.at + r.at) / 2f
        val width = (r.at - l.at).getDistance().coerceAtLeast(60.dp.toPx())
        val head = joints[Joint.NOSE]?.at ?: (mid - Offset(0f, width * 0.6f))
        val c = Offset(mid.x, (mid.y + head.y) / 2f)
        val radius = width * 1.7f
        val a = (0.28f + 0.22f * depth) * minOf(l.alpha, r.alpha)
        drawCircle(
            Brush.radialGradient(listOf(Mint.copy(alpha = a), Mint.copy(alpha = 0f)), center = c, radius = radius),
            radius, c, blendMode = BlendMode.Screen,
        )
    }
}

/**
 * Round 7, 4: two faint lines across the screen, where your shoulders start and how low to go, and one bright bar
 * that follows your shoulders between them. When you are low enough the low line lights. The bar follows the depth the
 * counter reads, so it touches the low line exactly when the push-up counts; the lines sit where your shoulders were.
 */
@Composable
private fun DepthLines(joints: Map<Joint, Shown>, depth: Float, upY: Float, downY: Float, modifier: Modifier) {
    Canvas(modifier) {
        val l = joints[Joint.L_SHOULDER] ?: return@Canvas
        val r = joints[Joint.R_SHOULDER] ?: return@Canvas
        if (upY.isNaN()) return@Canvas
        val a = minOf(l.alpha, r.alpha)
        val arm = listOfNotNull(
            joints[Joint.L_ELBOW]?.let { (it.at - l.at).getDistance() },
            joints[Joint.R_ELBOW]?.let { (it.at - r.at).getDistance() },
        ).average().toFloat().takeIf { !it.isNaN() } ?: 80.dp.toPx()
        // Until a first bottom is seen, the low line is a guess: about half an upper arm below the start.
        val low = if (downY.isNaN()) upY + arm * 0.5f else downY
        val edge = 14.dp.toPx()
        val dash = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 5.dp.toPx()))
        val reached = depth > 0.92f
        drawLine(Color.White.copy(alpha = 0.35f * a), Offset(edge, upY), Offset(size.width - edge, upY), 1.dp.toPx(), pathEffect = dash)
        if (reached) {
            drawLine(Mint.copy(alpha = 0.35f * a), Offset(edge, low), Offset(size.width - edge, low), 7.dp.toPx(), StrokeCap.Round)
            drawLine(Mint.copy(alpha = a), Offset(edge, low), Offset(size.width - edge, low), 2.dp.toPx(), StrokeCap.Round)
        } else {
            drawLine(Color.White.copy(alpha = 0.35f * a), Offset(edge, low), Offset(size.width - edge, low), 1.dp.toPx(), pathEffect = dash)
        }
        val y = upY + (low - upY) * depth
        drawLine(Color.White.copy(alpha = a), Offset(l.at.x, y), Offset(r.at.x, y), 3.dp.toPx(), StrokeCap.Round)
    }
}

/** Round 7, 3: the screen's own edge counts. A thin line runs around it from the top, a tenth per push-up. */
@Composable
private fun EdgeRing(count: Int, target: Int, done: Boolean, modifier: Modifier) {
    val p by animateFloatAsState(if (done) 1f else count / target.toFloat(), tween(500), label = "ring")
    Canvas(modifier) {
        val i = 7.dp.toPx()
        val r = 28.dp.toPx()
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w / 2, i)
            lineTo(w - i - r, i)
            arcTo(androidx.compose.ui.geometry.Rect(w - i - 2 * r, i, w - i, i + 2 * r), -90f, 90f, false)
            lineTo(w - i, h - i - r)
            arcTo(androidx.compose.ui.geometry.Rect(w - i - 2 * r, h - i - 2 * r, w - i, h - i), 0f, 90f, false)
            lineTo(i + r, h - i)
            arcTo(androidx.compose.ui.geometry.Rect(i, h - i - 2 * r, i + 2 * r, h - i), 90f, 90f, false)
            lineTo(i, i + r)
            arcTo(androidx.compose.ui.geometry.Rect(i, i, i + 2 * r, i + 2 * r), 180f, 90f, false)
            lineTo(w / 2, i)
        }
        val stroke = Stroke(2.2.dp.toPx(), cap = StrokeCap.Round)
        drawPath(path, Color.White.copy(alpha = 0.16f), style = stroke)
        if (p > 0f) {
            val m = PathMeasure().apply { setPath(path, false) }
            val part = Path()
            m.getSegment(0f, m.length * p, part, true)
            drawPath(part, Color.White, style = stroke)
        }
    }
}

/**
 * A very soft click for each push-up: the first few ms of a real bamboo knock, very quiet. It plays as an alarm
 * sound, so it is heard on a silent phone too, and it never vibrates (a buzz would slide the phone on the floor).
 */
private class RepClick(ctx: Context) {
    private val pool = SoundPool.Builder().setMaxStreams(2).setAudioAttributes(
        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
    ).build()
    private val id = pool.load(ctx.applicationContext, R.raw.rep_click, 1)

    fun play() {
        pool.play(id, VOLUME, VOLUME, 1, 0, 1f)
    }

    fun release() = pool.release()

    private companion object {
        const val VOLUME = 0.5f
    }
}

/**
 * Too dark to see you: the edges of the screen glow like a soft lamp to light your face, with a sun in the middle
 * and the words "Bring the light" until it can see.
 */
@Composable
private fun BoxScope.LightAsk(show: Boolean) {
    val k by animateFloatAsState(if (show) 1f else 0f, tween(500), label = "light")
    if (k <= 0.01f) return
    Canvas(Modifier.fillMaxSize()) {
        val edge = size.minDimension * 0.16f
        val glow = Color(0xFFFFF4E0)
        drawRect(Brush.verticalGradient(listOf(glow.copy(alpha = 0.95f * k), Color.Transparent), startY = 0f, endY = edge))
        drawRect(Brush.verticalGradient(listOf(Color.Transparent, glow.copy(alpha = 0.95f * k)), startY = size.height - edge, endY = size.height))
        drawRect(Brush.horizontalGradient(listOf(glow.copy(alpha = 0.95f * k), Color.Transparent), startX = 0f, endX = edge))
        drawRect(Brush.horizontalGradient(listOf(Color.Transparent, glow.copy(alpha = 0.95f * k)), startX = size.width - edge, endX = size.width))
    }
    Column(Modifier.align(Alignment.Center).testTag("gate-light"), horizontalAlignment = Alignment.CenterHorizontally) {
        SunGlyph(Modifier.size(64.dp), k)
        Spacer(Modifier.height(14.dp))
        Text(
            "Bring the light", color = Color.White.copy(alpha = k), fontSize = 20.sp,
            fontWeight = FontWeight.Light, fontStyle = FontStyle.Italic,
        )
    }
}

/** A small sun: a disc and eight short rays. */
@Composable
private fun SunGlyph(modifier: Modifier, alpha: Float = 1f) {
    Canvas(modifier) {
        val c = center
        val r = size.minDimension * 0.2f
        val col = Color(0xFFFFE3A3).copy(alpha = alpha)
        drawCircle(col, r, c)
        for (i in 0 until 8) {
            val a = i * Math.PI / 4
            val dx = kotlin.math.cos(a).toFloat()
            val dy = kotlin.math.sin(a).toFloat()
            drawLine(col, Offset(c.x + dx * r * 1.5f, c.y + dy * r * 1.5f), Offset(c.x + dx * r * 2.15f, c.y + dy * r * 2.15f), 2.2.dp.toPx(), StrokeCap.Round)
        }
    }
}

/** The count, and a ✓ when all are done. (Round 7: the screen's edge counts too, so the ten dots went.) */
@Composable
private fun Count(count: Int, done: Boolean) {
    val tick by animateFloatAsState(if (done) 1f else 0f, tween(700), label = "tick")
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.testTag("gate-count")) {
        Box(Modifier.height(64.dp), contentAlignment = Alignment.Center) {
            if (!done) {
                Text("$count", style = TabularDigits.copy(fontSize = 56.sp, fontWeight = FontWeight.Light), color = Color.White)
            } else {
                Canvas(Modifier.size(46.dp, 38.dp)) {
                    val p = Path().apply {
                        moveTo(size.width * 0.06f, size.height * 0.55f)
                        lineTo(size.width * 0.38f, size.height * 0.86f)
                        lineTo(size.width * 0.94f, size.height * 0.12f)
                    }
                    drawPath(p, Color.White.copy(alpha = tick), style = Stroke(4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
            }
        }
    }
}

@Composable
private fun RoundGlyph(onClick: () -> Unit, modifier: Modifier = Modifier, size: Int = 72, content: @Composable () -> Unit) {
    Box(
        modifier.size(size.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.16f)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** A camera, drawn in lines. */
@Composable
private fun CameraGlyph(modifier: Modifier) {
    Canvas(modifier) {
        val s = size.minDimension
        val w = 2.dp.toPx()
        drawRoundRect(
            Color.White, topLeft = Offset(s * 0.08f, s * 0.28f), size = androidx.compose.ui.geometry.Size(s * 0.84f, s * 0.58f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(s * 0.12f), style = Stroke(w),
        )
        drawLine(Color.White, Offset(s * 0.34f, s * 0.28f), Offset(s * 0.42f, s * 0.16f), w, StrokeCap.Round)
        drawLine(Color.White, Offset(s * 0.42f, s * 0.16f), Offset(s * 0.58f, s * 0.16f), w, StrokeCap.Round)
        drawLine(Color.White, Offset(s * 0.58f, s * 0.16f), Offset(s * 0.66f, s * 0.28f), w, StrokeCap.Round)
        drawCircle(Color.White, s * 0.15f, Offset(s * 0.5f, s * 0.57f), style = Stroke(w))
    }
}

@Composable
private fun CameraWithPose(onLight: (Int) -> Unit, onFrame: (Body?, Map<Joint, Pt>, Long) -> Unit) {
    val ctx = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val latest by rememberUpdatedState(onFrame)
    val lightNow by rememberUpdatedState(onLight)
    val controller = remember { LifecycleCameraController(ctx) }
    val previewView = remember { PreviewView(ctx).apply { scaleType = PreviewView.ScaleType.FILL_CENTER } }
    val executor = remember { Executors.newSingleThreadExecutor() }
    val analyzer = remember { PoseFrameAnalyzer(previewView, onLight = { lightNow(it) }) { b, v, t -> latest(b, v, t) } }

    DisposableEffect(Unit) {
        controller.cameraSelector = CameraSelector.DEFAULT_FRONT_CAMERA
        controller.setEnabledUseCases(CameraController.IMAGE_ANALYSIS)
        controller.imageAnalysisBackpressureStrategy = ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST
        controller.setImageAnalysisAnalyzer(executor, analyzer)
        previewView.controller = controller
        runCatching { controller.bindToLifecycle(owner) }
        onDispose {
            controller.clearImageAnalysisAnalyzer()
            controller.unbind()
            analyzer.close()
            executor.shutdown()
        }
    }
    AndroidView(modifier = Modifier.fillMaxSize(), factory = { previewView })
}

private val sampleJoints = mapOf(
    Joint.NOSE to Pt(540f, 820f),
    Joint.L_SHOULDER to Pt(400f, 1000f), Joint.R_SHOULDER to Pt(680f, 1000f),
    Joint.L_ELBOW to Pt(300f, 1180f), Joint.R_ELBOW to Pt(780f, 1180f),
    Joint.L_WRIST to Pt(330f, 1380f), Joint.R_WRIST to Pt(750f, 1380f),
)

@Preview(widthDp = 360, heightDp = 760)
@Composable
private fun GateOverlayPreview() {
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF4B4F55), Color(0xFF2F3236), Color(0xFF1D1C1B))))) {
        GateOverlay(
            hasCamera = true, joints = sampleJoints, count = 4, target = 10, depth = 0.5f, upY = 1000f, downY = 1090f, done = false,
            onAskCamera = {}, needLight = false, waking = 0, onWaking = {},
        )
    }
}

@Preview(widthDp = 360, heightDp = 760)
@Composable
private fun GateOverlayNoCameraPreview() {
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        GateOverlay(
            hasCamera = false, joints = emptyMap(), count = 0, target = 10, depth = 0f, upY = Float.NaN, downY = Float.NaN, done = false,
            onAskCamera = {}, needLight = false, waking = 42, onWaking = {},
        )
    }
}

@Preview(widthDp = 360, heightDp = 760)
@Composable
private fun GateOverlayLowPreview() {
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF4B4F55), Color(0xFF2F3236), Color(0xFF1D1C1B))))) {
        GateOverlay(
            hasCamera = true, joints = sampleJoints.mapValues { Pt(it.value.x, it.value.y + 90f) }, count = 7, target = 10, depth = 1f,
            upY = 1000f, downY = 1090f, done = false, onAskCamera = {}, needLight = false, waking = null, onWaking = {},
        )
    }
}

@Preview
@Composable
private fun CountPreview() {
    Box(Modifier.background(Color.Black).padding(16.dp)) { Count(7, false) }
}

@Preview
@Composable
private fun CameraGlyphPreview() {
    Box(Modifier.background(Color.Black).padding(16.dp)) { CameraGlyph(Modifier.size(40.dp)) }
}

@Preview(widthDp = 360, heightDp = 760)
@Composable
private fun GateOverlayDarkPreview() {
    Box(Modifier.fillMaxSize().background(Color(0xFF0B0B0C))) {
        GateOverlay(
            hasCamera = true, joints = emptyMap(), count = 0, target = 10, depth = 0f, upY = Float.NaN, downY = Float.NaN, done = false,
            onAskCamera = {}, needLight = true, waking = null, onWaking = {},
        )
    }
}

@Preview
@Composable
private fun SunGlyphPreview() {
    Box(Modifier.background(Color.Black).padding(16.dp)) { SunGlyph(Modifier.size(64.dp)) }
}

/** Below this brightness (0..255) the room is too dark; below [DIM] it is too dark once no one is seen. */
private const val DARK = 28
private const val DIM = 55
