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
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.riziuzi.bamboo.core.Rules
import com.riziuzi.bamboo.pose.Body
import com.riziuzi.bamboo.pose.Hint
import com.riziuzi.bamboo.pose.PoseFrameAnalyzer
import com.riziuzi.bamboo.pose.PushUpCounter
import com.riziuzi.bamboo.sleep.SleepEngine
import com.riziuzi.bamboo.sleep.SleepService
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

private fun hintText(h: Hint): String = when (h) {
    Hint.NOT_VISIBLE -> "Step back until the camera sees your arms"
    Hint.GET_IN_POSITION -> "Get into the push-up position"
    Hint.STRAIGHTEN_ARMS -> "Straighten your arms"
    Hint.GO_DOWN -> "Go down"
    Hint.PUSH_UP -> "Push up"
}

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
    var hint by remember { mutableStateOf(Hint.NOT_VISIBLE) }
    var depth by remember { mutableStateOf(0f) }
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

    fun onBody(b: Body?, t: Long) {
        if (done) return
        val s = counter.update(b, t)
        hint = s.hint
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

    Box(Modifier.fillMaxSize().background(Bamboo.ActiveBottom).testTag("gate")) {
        if (state == null) {
            Column(
                Modifier.fillMaxSize().padding(32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("No alarm is ringing", style = MaterialTheme.typography.titleLarge, color = Color.White)
                Spacer(Modifier.height(16.dp))
                GateButton("Open Bamboo", onClose)
            }
            return@Box
        }
        if (hasCamera) {
            CameraWithPose { b, t -> onBody(b, t) }
        }
        // Soft bamboo-green shade so the words read clearly over the camera picture.
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    listOf(Bamboo.NightTop.copy(alpha = 0.85f), Bamboo.ActiveBottom.copy(alpha = 0.25f), Bamboo.NightBottom.copy(alpha = 0.9f)),
                ),
            ),
        )
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Good morning", style = MaterialTheme.typography.headlineMedium, color = Color.White)
            Text(
                "Wake-up time ${SleepService.timeText(state.wakeAtUtc)}",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.8f),
            )
            Spacer(Modifier.weight(1f))
            if (!hasCamera) {
                Text(
                    "Bamboo counts your push-ups with the camera. Nothing is recorded or saved.",
                    style = MaterialTheme.typography.bodyLarge, color = Color.White, textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(16.dp))
                GateButton("Allow camera") { ask.launch(Manifest.permission.CAMERA) }
            } else if (done) {
                Text("Alarm off", style = MaterialTheme.typography.headlineMedium, color = Color.White)
                Spacer(Modifier.height(16.dp))
                GateButton("Open Bamboo", onClose)
            } else {
                CountRing(count, target, depth)
                Spacer(Modifier.height(14.dp))
                Text(hintText(hint), style = MaterialTheme.typography.titleMedium, color = Color.White, modifier = Modifier.testTag("gate-hint"))
                Text(
                    "${target - count} more to stop the alarm",
                    style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.8f),
                )
            }
            if (!done && count == 0 && ringing) {
                Spacer(Modifier.height(20.dp))
                if (quietLeft != null) {
                    Text(
                        "Quiet minute · ${(quietLeft + 999) / 1000} s",
                        style = MaterialTheme.typography.titleMedium, color = Color.White, modifier = Modifier.testTag("gate-quiet"),
                    )
                    Text(
                        "Get into position. The alarm rings again unless the push-ups start.",
                        style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.8f), textAlign = TextAlign.Center,
                    )
                } else {
                    Box(
                        Modifier.fillMaxWidth(0.7f).height(50.dp).clip(RoundedCornerShape(50))
                            .background(Color.White.copy(alpha = 0.14f))
                            .border(1.dp, Color.White.copy(alpha = 0.5f), RoundedCornerShape(50))
                            .clickable {
                                SleepService.quiet(ctx)
                                now = System.currentTimeMillis()
                            }
                            .testTag("gate-waking"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("I'm waking up", color = Color.White, style = MaterialTheme.typography.labelLarge)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "One quiet minute to get out of bed and set the phone down. Not a snooze: the alarm rings again after it.",
                        style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.75f), textAlign = TextAlign.Center,
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
    var closed by remember { mutableStateOf(false) }
    val closeOnce = { if (!closed) { closed = true; onClose() } }
    LaunchedEffect(done) { if (done) kotlinx.coroutines.delay(1500).also { closeOnce() } }
    // The block may also end elsewhere (from the notification, or the ring limit): close then too.
    DisposableEffect(Unit) {
        val p = ctx.getSharedPreferences("sleep", Context.MODE_PRIVATE)
        val l = android.content.SharedPreferences.OnSharedPreferenceChangeListener { sp, _ ->
            now = System.currentTimeMillis()
            if (state != null && sp.getString("blockId", null) == null) closeOnce()
        }
        p.registerOnSharedPreferenceChangeListener(l)
        onDispose { p.unregisterOnSharedPreferenceChangeListener(l) }
    }
}

@Composable
private fun GateButton(text: String, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth(0.7f).height(50.dp).clip(RoundedCornerShape(50)).background(Color.White).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = Bamboo.IdleBottom, style = MaterialTheme.typography.labelLarge)
    }
}

/** The count in the middle of a ring that fills with each push-up; the inner arc shows how deep this one is. */
@Composable
private fun CountRing(count: Int, target: Int, depth: Float) {
    val filled by animateFloatAsState(count / target.toFloat(), Motion.noBounce(), label = "reps")
    Box(Modifier.size(190.dp).testTag("gate-count"), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = 12.dp.toPx()
            val inset = w / 2
            val s = Size(size.width - w, size.height - w)
            drawArc(Color.White.copy(alpha = 0.18f), -90f, 360f, false, Offset(inset, inset), s, style = Stroke(w))
            drawArc(Bamboo.BeamLight, -90f, 360f * filled, false, Offset(inset, inset), s, style = Stroke(w, cap = StrokeCap.Round))
            val w2 = 5.dp.toPx()
            val inner = w + 10.dp.toPx()
            drawArc(
                Bamboo.Gold.copy(alpha = 0.9f), -90f, 360f * depth, false,
                Offset(inner, inner), Size(size.width - 2 * inner, size.height - 2 * inner), style = Stroke(w2, cap = StrokeCap.Round),
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("$count", style = TabularDigits.copy(fontSize = 64.sp, fontWeight = FontWeight.Light), color = Color.White)
            Text("of $target push-ups", style = MaterialTheme.typography.labelLarge, color = Color.White.copy(alpha = 0.85f))
        }
    }
}

@Composable
private fun CameraWithPose(onFrame: (Body?, Long) -> Unit) {
    val ctx = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val latest by rememberUpdatedState(onFrame)
    val controller = remember { LifecycleCameraController(ctx) }
    val previewView = remember { PreviewView(ctx).apply { scaleType = PreviewView.ScaleType.FILL_CENTER } }
    val executor = remember { Executors.newSingleThreadExecutor() }
    val analyzer = remember { PoseFrameAnalyzer(previewView) { b, _, t -> latest(b, t) } }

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
