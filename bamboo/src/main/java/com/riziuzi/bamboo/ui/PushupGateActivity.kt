package com.riziuzi.bamboo.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.riziuzi.bamboo.core.Rules
import com.riziuzi.bamboo.pose.Body
import com.riziuzi.bamboo.pose.Joint
import com.riziuzi.bamboo.pose.PoseFrameAnalyzer
import com.riziuzi.bamboo.pose.Pt
import com.riziuzi.bamboo.pose.PushUpCounter
import com.riziuzi.bamboo.sleep.SleepEngine
import com.riziuzi.bamboo.sleep.SleepService
import com.riziuzi.bamboo.ui.home.HoldToEnd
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
 * Round 4, B: the front camera fills the screen so you see yourself. Dots on the shoulders, elbows and wrists show
 * what it tracks; the count and ten dots sit low, where the day view's digits are. Hold ✕ to end. No words.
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
        if (done) return
        val s = counter.update(b, t)
        depth = s.progress
        if (s.count != count) {
            if (count == 0 && s.count > 0) SleepService.firstRep(ctx)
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
        if (hasCamera) CameraWithPose { b, v, t -> onBody(b, v, t) }
        GateOverlay(
            hasCamera = hasCamera,
            joints = joints,
            count = count,
            target = target,
            depth = depth,
            done = done,
            onAskCamera = { ask.launch(Manifest.permission.CAMERA) },
            onEnd = { SleepService.stop(ctx) },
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
 * Everything drawn over the camera. [waking] is null when the quiet minute can't be asked for, 0 when it can,
 * and the seconds left while it runs.
 */
@Composable
private fun BoxScope.GateOverlay(
    hasCamera: Boolean,
    joints: Map<Joint, Pt>,
    count: Int,
    target: Int,
    depth: Float,
    done: Boolean,
    onAskCamera: () -> Unit,
    onEnd: () -> Unit,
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
    Skeleton(joints, Modifier.fillMaxSize())
    val wash by animateFloatAsState(if (done) 0.18f else 0f, tween(600), label = "wash")
    if (wash > 0f) Box(Modifier.fillMaxSize().background(Color(0xFFFFF0C8).copy(alpha = wash)))

    // No body seen yet: the push-up figure shows what to do.
    AnimatedVisibility(
        hasCamera && joints.isEmpty() && !done, Modifier.align(Alignment.Center),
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
        Count(count, target, depth, done)
        Spacer(Modifier.height(44.dp))
        if (!done) HoldToEnd(onEnd, alpha = 0.85f) else Spacer(Modifier.height(64.dp))
    }
}

/** The lines and dots of what the camera tracks: shoulders, elbows, wrists, and a point for the head. */
@Composable
private fun Skeleton(joints: Map<Joint, Pt>, modifier: Modifier) {
    Canvas(modifier) {
        if (joints.isEmpty()) return@Canvas
        fun at(j: Joint) = joints[j]?.let { Offset(it.x, it.y) }
        val line = Color.White.copy(alpha = 0.55f)
        val w = 1.6.dp.toPx()
        listOf(
            Joint.L_SHOULDER to Joint.R_SHOULDER,
            Joint.L_SHOULDER to Joint.L_ELBOW, Joint.L_ELBOW to Joint.L_WRIST,
            Joint.R_SHOULDER to Joint.R_ELBOW, Joint.R_ELBOW to Joint.R_WRIST,
        ).forEach { (a, b) ->
            val p = at(a); val q = at(b)
            if (p != null && q != null) drawLine(line, p, q, w, StrokeCap.Round)
        }
        val r = 4.dp.toPx()
        listOf(Joint.L_SHOULDER, Joint.R_SHOULDER, Joint.L_ELBOW, Joint.R_ELBOW, Joint.L_WRIST, Joint.R_WRIST).forEach { j ->
            val p = at(j) ?: return@forEach
            drawCircle(Mint, r, p)
            drawCircle(Color.Black.copy(alpha = 0.35f), r, p, style = Stroke(1.dp.toPx()))
        }
        at(Joint.NOSE)?.let { drawCircle(Color.White.copy(alpha = 0.9f), 3.dp.toPx(), it) }
    }
}

/** The count, and ten dots that light one by one; the next dot grows as you go down. A ✓ when all are done. */
@Composable
private fun Count(count: Int, target: Int, depth: Float, done: Boolean) {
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
        Spacer(Modifier.height(6.dp))
        Canvas(Modifier.size((target * 13).dp, 10.dp)) {
            val gap = size.width / target
            for (i in 0 until target) {
                val c = Offset(gap * (i + 0.5f), size.height / 2)
                when {
                    i < count -> drawCircle(Color.White, 2.8.dp.toPx(), c)
                    i == count && !done -> drawCircle(Color.White.copy(alpha = 0.3f + 0.5f * depth), (2.2f + 1.2f * depth).dp.toPx(), c)
                    else -> drawCircle(Color.White.copy(alpha = 0.3f), 2.2.dp.toPx(), c)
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
private fun CameraWithPose(onFrame: (Body?, Map<Joint, Pt>, Long) -> Unit) {
    val ctx = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val latest by rememberUpdatedState(onFrame)
    val controller = remember { LifecycleCameraController(ctx) }
    val previewView = remember { PreviewView(ctx).apply { scaleType = PreviewView.ScaleType.FILL_CENTER } }
    val executor = remember { Executors.newSingleThreadExecutor() }
    val analyzer = remember { PoseFrameAnalyzer(previewView) { b, v, t -> latest(b, v, t) } }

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
            hasCamera = true, joints = sampleJoints, count = 4, target = 10, depth = 0.5f, done = false,
            onAskCamera = {}, onEnd = {}, waking = 0, onWaking = {},
        )
    }
}

@Preview(widthDp = 360, heightDp = 760)
@Composable
private fun GateOverlayNoCameraPreview() {
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        GateOverlay(
            hasCamera = false, joints = emptyMap(), count = 0, target = 10, depth = 0f, done = false,
            onAskCamera = {}, onEnd = {}, waking = 42, onWaking = {},
        )
    }
}

@Preview
@Composable
private fun CountPreview() {
    Box(Modifier.background(Color.Black).padding(16.dp)) { Count(7, 10, 0.6f, false) }
}

@Preview
@Composable
private fun CameraGlyphPreview() {
    Box(Modifier.background(Color.Black).padding(16.dp)) { CameraGlyph(Modifier.size(40.dp)) }
}
