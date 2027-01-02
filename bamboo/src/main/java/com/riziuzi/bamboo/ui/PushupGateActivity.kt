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
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import android.util.Size
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.asImageBitmap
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
import com.riziuzi.bamboo.morning.BubbleField
import com.riziuzi.bamboo.morning.BubbleGame
import com.riziuzi.bamboo.morning.Morning
import com.riziuzi.bamboo.morning.MorningText
import com.riziuzi.bamboo.morning.NotYet
import com.riziuzi.bamboo.morning.NotYetBar
import com.riziuzi.bamboo.morning.Reading
import com.riziuzi.bamboo.morning.ReadingPage
import com.riziuzi.bamboo.morning.ReadingResult
import com.riziuzi.bamboo.morning.VoicePoints
import androidx.compose.foundation.border
import androidx.compose.runtime.mutableStateListOf
import com.riziuzi.bamboo.core.Rules
import com.riziuzi.bamboo.pose.Body
import com.riziuzi.bamboo.pose.Joint
import com.riziuzi.bamboo.pose.PoseFrameAnalyzer
import com.riziuzi.bamboo.pose.Pt
import com.riziuzi.bamboo.pose.PushUpCounter
import com.riziuzi.bamboo.sleep.SleepEngine
import com.riziuzi.bamboo.sleep.SleepService
import com.riziuzi.bamboo.sleep.TestAlarm
import com.riziuzi.bamboo.sleep.AwayNote
import com.riziuzi.bamboo.sleep.MorningPhoto
import com.riziuzi.bamboo.desk.DeskPhotos
import com.riziuzi.bamboo.phone.AskFirst
import com.riziuzi.bamboo.phone.What
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import com.riziuzi.bamboo.sleep.Sounds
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
        enableEdgeToEdge(androidx.activity.SystemBarStyle.dark(android.graphics.Color.TRANSPARENT), androidx.activity.SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        // Try the alarm (side panel › Test): the whole morning now, with nothing saved. A real alarm always wins.
        val test = intent.getBooleanExtra(EXTRA_TEST, false) && SleepEngine.state(this)?.ringing != true
        // Opened as the real alarm, but nothing rings any more: there is nothing to do here.
        if (!test && SleepEngine.state(this)?.ringing != true) { finish(); return }
        night = SleepEngine.state(this)?.blockId
        // Back does not close the alarm; the push-ups do. Round 15 (your note): a test is the same now, Back no longer
        // ends it (only the push-ups, or holding the red test mark).
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                val ringing = if (test) TestAlarm.state.value != null else SleepEngine.state(this@PushupGateActivity)?.ringing == true
                if (!ringing) finish()
            }
        })
        if (!test) TestAlarm.stop(this)
        this.test = test
        // Opened from the notification because Android had not let the alarm start by itself: from here it may.
        if (!test && !SleepService.rings) SleepService.ensure(this)
        volumeControlStream = android.media.AudioManager.STREAM_ALARM
        AppLook.start(this)
        setContent {
            FollowLook()
            BambooTheme {
                Box(Modifier.fillMaxSize()) {
                    val part = intent.getStringExtra(EXTRA_ONLY)?.takeIf { test }
                    GateScreen(test = test, only = part?.takeIf { it != "game" }, bubbles = part == "game", onClose = ::finishAndOpenApp)
                    // Round 15: a test only, hold the mark to end it early (in case the camera can't see you).
                    if (test) TestMark(
                        Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(top = 14.dp, end = 16.dp)
                            .pointerInput(Unit) { detectTapGestures(onLongPress = { TestAlarm.stop(this@PushupGateActivity); finishAndOpenApp() }) },
                    )
                }
            }
        }
    }

    private var test = false

    /** The volume keys do not end an alarm; the push-ups do. Louder is always possible. */
    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        val quieter = event.keyCode == android.view.KeyEvent.KEYCODE_VOLUME_DOWN || event.keyCode == android.view.KeyEvent.KEYCODE_VOLUME_MUTE
        val s = if (test) null else SleepEngine.state(this)
        val rings = if (test) TestAlarm.state.value?.firstRep == false else s?.ringing == true && s.firstRepAtUtc == null
        return quieter && rings || super.dispatchKeyEvent(event)
    }

    /** The night this screen belongs to. */
    private var night: String? = null

    /** Back on the push-up screen: the note that popped up when it was left goes. */
    override fun onStart() {
        super.onStart()
        com.riziuzi.bamboo.sleep.AlarmGuard.gateShown = true
        if (!test) SleepService.pageOpen(this)
        AwayNote.hide(this)
    }

    /**
     * Round 14 (your note): left while it rings (home, or another app): the note pops up. Round 16: it counts down to
     * the screen's return, and the screen leaves the recent apps, so there is nothing for the phone to clear (your
     * OnePlus force-stops an app cleared from there, which nothing can bring back). It opens again by itself.
     */
    override fun onStop() {
        super.onStop()
        com.riziuzi.bamboo.sleep.AlarmGuard.gateShown = false
        if (isFinishing || isChangingConfigurations) return
        val ringing = if (test) TestAlarm.state.value != null else SleepEngine.state(this)?.ringing == true
        if (!ringing) return
        if (test) TestAlarm.away(this) else SleepService.away(this)
        com.riziuzi.bamboo.sleep.AlarmGuard.leave(this)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // The real alarm arriving while the test one is open: start again as the real one.
        if (this.intent.getBooleanExtra(EXTRA_TEST, false) && !intent.getBooleanExtra(EXTRA_TEST, false)) {
            setIntent(intent)
            recreate()
            return
        }
        // Still standing here from an earlier night: this alarm gets a fresh screen, never the old ✓.
        val s = SleepEngine.state(this)
        if (!test && s?.ringing == true && s.blockId != night) recreate()
    }

    private fun finishAndOpenApp() {
        val go = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        // The alarm closed Bamboo's other pages. A test goes back to the page where it was started.
        if (test) com.riziuzi.bamboo.morning.Trial.back(this)?.let { go.putExtra("open", "test:$it") }
        startActivity(go)
        finish()
    }

    companion object {
        const val EXTRA_TEST = "test"
        private const val EXTRA_ONLY = "only"

        /** One part of the morning by itself, with nothing saved: "read" or "push" without the alarm, "game" as a tried alarm with the bubbles. */
        fun only(ctx: Context, what: String): Intent = test(ctx).putExtra(EXTRA_ONLY, what)

        fun intent(ctx: Context): Intent = Intent(ctx, PushupGateActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NO_USER_ACTION)

        /** Try the alarm: the sun, the sounds, the camera and 3 push-ups, now; nothing saved, the real alarm untouched. */
        fun test(ctx: Context): Intent = intent(ctx).putExtra(EXTRA_TEST, true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}

private val Mint = Color(0xFF9BE8A8)

/**
 * Round 10 (the alarm's final look): it opens on the sun sitting on the horizon; the camera starts only when you tap
 * the sun, and opens out of it. While the camera sees your face the alarm drops to a whisper of birds; when your face
 * has been gone 3 seconds it comes back over a minute (a warm edge shows how loud it is). After the ten push-ups the
 * sun rises over the sea, then the app opens.
 *
 * Round 4, B: the front camera fills the screen so you see yourself; the count sits low, where the day view's digits
 * are. Round 5: only the push-ups end it (no ✕), and while the room is too dark to see you the screen turns into a
 * soft light and asks for light. Round 7 (your picks 3, 4 and 6): nothing is drawn on your arms. A soft glow sits
 * behind your head and shoulders, two faint lines show where your shoulders start and how low to go, a bar follows
 * your shoulders down, and a line around the screen's edge fills a tenth per push-up. Each push-up makes a very soft
 * click (no vibration, so the phone doesn't slide).
 */
@Composable
private fun GateScreen(test: Boolean = false, only: String? = null, bubbles: Boolean = false, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val state = remember { if (test) null else SleepEngine.state(ctx) }
    var hasCamera by remember {
        mutableStateOf(ctx.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    // Round 16: push-ups already done this morning (the screen was left and came back) still count.
    val before = remember { if (test) TestAlarm.state.value?.reps ?: 0 else state?.reps ?: 0 }
    val counter = remember { PushUpCounter(startAt = before) }
    var count by remember { mutableIntStateOf(before) }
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
    val target = remember { if (only != null) 3 else if (test) TestAlarm.pushups(ctx) else SleepEngine.pushups(ctx) }
    // What comes before the push-ups, each only for people who switched it on, and never for a nap: the bubbles, which make
    // the alarm silent, and the reading (once in a morning, even when the screen is left and comes back).
    val steps = remember {
        when {
            only == "read" -> listOf(Step.READ, Step.TOLD)
            only != null || state?.nap == true || before > 0 || state?.firstRepAtUtc != null -> emptyList()
            else -> buildList {
                if (bubbles || Morning.game(ctx)) add(Step.GAME)
                if (!bubbles && Morning.reads(ctx)) { add(Step.READ); add(Step.TOLD) }
            }.filter { it == Step.GAME || !GatePast.has(gateKey(test, state), it) }
        }
    }
    val game = Step.GAME in steps
    // The alarm is silent already (the screen was left after the bubbles): not the bubbles again, but what follows them.
    val silentBefore = remember { ((if (test) TestAlarm.state.value?.silentUntil else state?.silentUntilUtc) ?: 0L) > System.currentTimeMillis() }
    var step by remember { mutableStateOf(steps.firstOrNull { it != Step.GAME || !silentBefore } ?: Step.PUSH) }
    var rounds by remember { mutableIntStateOf(0) }
    val reads = Step.READ in steps
    var heard by remember { mutableStateOf<VoicePoints?>(null) }
    var asking by remember { mutableStateOf(false) }
    // The camera cannot be used (not allowed, broken, or held by another app): the push-ups are counted by touch.
    var refused by remember { mutableStateOf(touchesOnly(ctx)) }
    var noPicture by remember { mutableStateOf(false) }
    var pictureAt by remember { mutableLongStateOf(0L) }
    val nose = remember { com.riziuzi.bamboo.sleep.NoseCounter(before) }
    // Round 16 (your note: the photos were really bad; pick the best face, not the first). The whole time the camera is
    // on for the push-ups, the face model scores your face about four times a second ([Shot.face]: eyes open, a smile,
    // looking at the phone, still, lit), and each time it is clearly better than the best so far a real photo is taken
    // (the camera's own full picture, not the screen's). The best one is kept when it ends, with the day's photos, a
    // test's too. The camera is on anyway, so this costs next to no battery.
    val photoOn = remember { MorningPhoto.on(ctx) }
    val grab = remember { FrameGrab() }
    DisposableEffect(Unit) { onDispose { grab.release() } }
    val shot = remember { MorningShot() }
    var photoReady by remember { mutableStateOf(false) }
    var snapped by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    var snapAt by remember { mutableLongStateOf(0L) }
    fun keep(bmp: android.graphics.Bitmap) {
        snapped = bmp
        snapAt = System.currentTimeMillis()
        val at = snapAt
        Thread { DeskPhotos.save(ctx.applicationContext, at, MORNING, null, bmp, null, quality = 90) }.start()
    }
    // No push-ups and no photo: nothing to see, so the sun itself turns it off.
    val tapOff = target == 0 && !photoOn
    val photoTaken = photoOn || reads
    // One small picture of you for each push-up, kept only while this screen is open.
    val faces = remember { mutableStateListOf<androidx.compose.ui.graphics.ImageBitmap?>().apply { repeat(before) { add(null) } } }
    // Trying it out: its own small service rings (round 14: so leaving or clearing the app doesn't stop it) and keeps
    // its own quiet minute; the sleep engine, the real alarm and the saved days never hear of it.
    val tried = TestAlarm.state.collectAsState().value
    val testFirstRep = tried?.firstRep == true
    val testQuietUntil = tried?.quietUntil
    LaunchedEffect(Unit) { if (test && only == null) TestAlarm.start(ctx) }
    // The quiet minute ("I'm waking up") is kept by the sleep engine; read it twice a second.
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        if (Motion.calm) return@LaunchedEffect // tests: the change listener below refreshes it instead
        while (true) {
            now = System.currentTimeMillis()
            kotlinx.coroutines.delay(500)
        }
    }
    val live = remember(now) { if (test) null else SleepEngine.state(ctx) }
    val ringing = if (only != null) false else if (test) !done else live?.ringing == true
    val quietEnd = if (test) testQuietUntil else live?.quietUntilUtc
    val quietLeft = quietEnd?.let { it - now }?.takeIf { it > 0 }
    val quietMs = (if (test) tried?.quietMs else live?.quietMs) ?: SleepEngine.QUIET_MS
    val silentLeft = (if (test) tried?.silentUntil else live?.silentUntilUtc)?.let { it - now }?.takeIf { it > 0 }

    // What the screen tells the alarm: the service for the real one, this screen's own sounds when trying it out.
    fun toldFaceSeen() = if (test) TestAlarm.faceSeen(ctx) else SleepService.faceSeen(ctx)
    fun toldFaceGone() = if (test) TestAlarm.faceGone(ctx) else SleepService.faceGone(ctx)
    fun toldFirstRep() = if (test) TestAlarm.firstRep(ctx) else SleepService.firstRep(ctx)
    fun toldLevel(v: Float, ms: Long = BubbleField.SILENT_MS) = if (test) TestAlarm.level(ctx, v, ms) else SleepService.level(ctx, v, ms)
    fun toldDone() = if (only != null) Unit else if (test) TestAlarm.done(ctx) else SleepService.done(ctx)
    fun toldQuiet() {
        if (!test) return SleepService.quiet(ctx)
        if (testFirstRep || testQuietUntil != null) return
        TestAlarm.quiet(ctx)
    }

    // Round 10: the sun first; the camera starts at the tap (straight to it if the push-ups had already begun). "I am up",
    // touched while the soft music still played, was that tap.
    val upBefore = remember { if (test) tried?.up == true || only != null else state?.upAtUtc?.let { u -> state.ringingSinceUtc?.let { u <= it + 1_500L } } == true }
    var opened by remember { mutableStateOf(state?.firstRepAtUtc != null || before > 0 || upBefore || silentBefore) }
    var revealed by remember { mutableStateOf(opened) }
    // Your face: seen makes it whisper; gone for 3 s brings the sound back over a minute.
    var faceSeen by remember { mutableStateOf(false) }
    var faceAt by remember { mutableLongStateOf(0L) }
    var backAt by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        // Opened afresh: whatever an earlier screen told the alarm about your face no longer holds.
        if (ringing && !test) SleepService.faceGone(ctx)
    }
    LaunchedEffect(now) {
        // In the game and the reading nobody has to look at the phone all the time: a touch or the voice counts as well.
        if (faceSeen && now - faceAt > if (step == Step.PUSH) FACE_GONE_MS else LIFE_GONE_MS) {
            faceSeen = false
            backAt = now
            toldFaceGone()
        }
    }
    // After a pause the alarm is as loud as before. If the camera still sees you, that is said anew, and it whispers again.
    LaunchedEffect(quietLeft != null) { if (quietLeft == null) faceSeen = false }
    var risen by remember { mutableStateOf(false) }
    // Done: the best face of the whole session is the photo (it waits for a photo still being taken).
    LaunchedEffect(done) { if (done && photoOn && snapped == null) shot.finish(grab)?.let { keep(it) } }

    /** Somebody is awake in front of the phone: the alarm goes down to a whisper. */
    var silentAt by remember { mutableLongStateOf(0L) }
    // The bubbles have made it silent, and nobody has gone on to the push-ups yet.
    var allGone by remember { mutableStateOf(false) }
    fun life(t: Long = System.currentTimeMillis()) {
        faceAt = t
        // While somebody reads, the silent minute after the bubbles begins anew.
        if (game && ringing && (step == Step.READ || step == Step.TOLD) && t - silentAt > 5_000L) { silentAt = t; toldLevel(0f) }
        if (!faceSeen && ringing && count == 0 && !done) {
            faceSeen = true
            backAt = 0L
            toldFaceSeen()
        }
    }

    /** This part is over: the next one, and at last the push-ups (or the end, when none are asked for). */
    fun next() {
        GatePast.add(gateKey(test, state), step)
        faceAt = System.currentTimeMillis()
        step = steps.firstOrNull { it > step && !GatePast.has(gateKey(test, state), it) } ?: if (only != null) return onClose() else Step.PUSH
        if (step == Step.PUSH && tapOff) { done = true; toldDone() }
        // From here there is a full minute for the first push-up.
        else if (game && ringing) toldLevel(0f)
    }

    // No push-up came in the silent minute: the alarm rings again, and the bubbles are back.
    LaunchedEffect(now) {
        if (!game || (step == Step.GAME && !allGone) || !ringing || done || count > 0 || quietLeft != null || silentLeft != null) return@LaunchedEffect
        if (System.currentTimeMillis() - silentAt < 2_000L || System.currentTimeMillis() - faceAt < 2_000L && step != Step.PUSH) return@LaunchedEffect
        rounds++
        allGone = false
        step = Step.GAME
        if (faceSeen) { faceSeen = false; toldFaceGone() }
    }

    /** [n] push-ups are done, seen by the camera or counted by touch. */
    fun counted(n: Int, face: () -> androidx.compose.ui.graphics.ImageBitmap?) {
        if (n == count || done) return
        if (count == 0 && n > 0) toldFirstRep()
        if (n > count) { click.play(); while (faces.size < n) faces.add(if (faces.size == n - 1) face() else null) }
        count = n
        if (only != null) Unit else if (test) TestAlarm.setReps(count) else SleepEngine.setReps(ctx, count)
        if (count >= target) {
            done = true
            toldDone()
        }
    }

    fun onBody(b: Body?, view: Map<Joint, Pt>, t: Long) {
        joints = view
        pictureAt = System.currentTimeMillis()
        if (noPicture && count == 0) noPicture = false
        if (view.isNotEmpty()) lastSeenAt = t
        if (view[Joint.NOSE] != null) life(t)
        if (done || step != Step.PUSH) return
        val s = counter.update(b, t)
        depth = s.progress
        val sh = listOfNotNull(view[Joint.L_SHOULDER], view[Joint.R_SHOULDER])
        if (sh.isNotEmpty()) {
            val y = sh.map { it.y }.average().toFloat()
            if (s.progress < 0.1f) upY = if (upY.isNaN()) y else upY + (y - upY) * 0.06f
            if (s.progress > 0.9f) downY = if (downY.isNaN()) y else downY + (y - downY) * 0.12f
        }
        if (!noPicture) counted(s.count) { grab.face(view)?.asImageBitmap() }
    }

    if (state == null && !test) {
        Box(Modifier.fillMaxSize().background(Color.Black).testTag("gate"), contentAlignment = Alignment.Center) {
            RoundGlyph(onClose, Modifier.testTag("gate-open")) { Text("✓", fontSize = 26.sp, color = Color.White) }
        }
        return
    }
    val night = AppLook.night
    val activity = ctx as? android.app.Activity
    // What is asked for, one after the other: first Bamboo's own page about it, then Android's question.
    var pages by remember { mutableStateOf(emptyList<What>()) }
    fun answered(what: What, ok: Boolean) {
        if (what == What.CAMERA) { hasCamera = ok; refused = !ok }
        pages = pages - what
        asking = pages.isNotEmpty()
    }
    val askOne = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> pages.firstOrNull()?.let { answered(it, ok) } }
    /** The camera, and the microphone too when something is read aloud: asked for only now, where they are needed. */
    fun askAll(camera: Boolean = !touchesOnly(ctx)) {
        val mic = reads && ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED
        val want = listOfNotNull(What.CAMERA.takeIf { camera && !hasCamera && !(tapOff && !reads) }, What.MIC.takeIf { mic })
        if (want.isEmpty()) return
        asking = true
        pages = want
    }
    // Allowed in the phone's settings meanwhile: the camera is used at once.
    LaunchedEffect(now) {
        if (!hasCamera && ctx.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) { hasCamera = true; refused = false }
        // Allowed, but no picture arrives.
        if (hasCamera && !Motion.calm && step == Step.PUSH && revealed && !done && count == 0) {
            if (pictureAt == 0L) pictureAt = now
            if (now - pictureAt > NO_PICTURE_MS) noPicture = true
        }
    }
    LaunchedEffect(Unit) {
        if (!upBefore) return@LaunchedEffect
        // No push-ups are asked for and nothing else was chosen: "I am up" was already enough.
        if (only == null && steps.isEmpty() && tapOff) { done = true; toldDone() } else askAll()
    }
    // A long "Not yet": the screen may go dark until the alarm comes back and lights it again.
    val longQuiet = quietLeft != null && quietMs > 90_000L
    LaunchedEffect(longQuiet) {
        activity?.window?.let { w -> if (longQuiet) w.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) else w.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }
    var gameLight by remember { mutableStateOf(false) }
    val lightSky = darkSigns(night, asks = pages.isNotEmpty(), bubbles = (game && step == Step.GAME && quietLeft == null), gameLight, told = step == Step.TOLD, camera = revealed && !risen)
    LaunchedEffect(lightSky) {
        activity?.window?.let { w -> androidx.core.view.WindowCompat.getInsetsController(w, w.decorView).isAppearanceLightStatusBars = lightSky }
    }
    Box(Modifier.fillMaxSize().background(Color.Black).testTag("gate")) {
        if (hasCamera && opened && (!tapOff || reads) && step != Step.GAME) {
            CameraWithPose(
                grab, photo = photoTaken, onLight = { light = (light * 3 + it) / 4 },
                faceWanted = { photoTaken && !shot.ended },
                onFace = { sc, t -> shot.offer(sc, t, grab) { photoReady = true } },
            ) { b, v, t -> onBody(b, v, t) }
        }
        // Too dark to see you: very dark, or dim with no one seen for a moment.
        val needLight = hasCamera && revealed && !done && step == Step.PUSH && (light < DARK || (light < DIM && now - lastSeenAt > 1_500))
        LaunchedEffect(needLight) {
            // The screen itself lights your face: full brightness while it asks for light.
            activity?.window?.let { w ->
                w.attributes = w.attributes.apply {
                    screenBrightness = if (needLight) 1f else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                }
            }
        }
        // How loud the alarm is, for the warm edge: full, a whisper while it sees you, coming back over a minute.
        val loud = when {
            !ringing || quietLeft != null || silentLeft != null || count > 0 || done -> 0f
            faceSeen -> WHISPER
            backAt > 0L -> WHISPER + (1f - WHISPER) * ((now - backAt) / 60_000f).coerceIn(0f, 1f)
            else -> 1f
        }
        val waking = when {
            done || count > 0 || !ringing || game -> null
            quietLeft != null -> ((quietLeft + 999) / 1000).toInt()
            else -> 0
        }
        // With the bubbles there is no sun to touch first: they are the first thing at the alarm.
        val bubblesNow = game && step == Step.GAME && quietLeft == null
        if (step == Step.PUSH || (!revealed && !bubblesNow)) GateOverlay(
            hasCamera = hasCamera,
            byTouch = refused,
            joints = joints,
            count = count,
            target = target,
            depth = depth,
            upY = upY,
            downY = downY,
            done = done,
            onAskCamera = { askAll(true) },
            needLight = needLight,
            waking = waking,
            onWaking = {
                toldQuiet()
                now = System.currentTimeMillis()
            },
            face = faceSeen && count == 0 && !done,
            loud = loud,
            faces = faces,
        )
        if (bubblesNow) androidx.compose.runtime.key(rounds) {
            BubbleGame(
                onPop = { v -> silentAt = System.currentTimeMillis(); allGone = v <= 0f; toldLevel(v) },
                onNext = { if (!test) SleepEngine.markUp(ctx); opened = true; revealed = true; silentAt = System.currentTimeMillis(); next(); askAll() },
                next = if (steps.any { it == Step.READ && !GatePast.has(gateKey(test, state), it) }) "Read your lines" else if (tapOff) "I am up" else "Start the push-ups",
                left = silentLeft?.let { ((it + 999) / 1000).toInt() }, again = rounds > 0, onLight = { gameLight = it },
            )
            val given = (if (test) tried?.given else live?.given) ?: 0.0
            val last = (if (test) tried?.last else live?.last) ?: 5.0
            // "Not yet" stays possible until the first bubble.
            if (silentAt == 0L && rounds == 0 && NotYet.next(given, last) > 0 && (test || state?.nap == false)) NotYetBar(given, last, soft = false, onSofter = {}, onTime = { min ->
                if (test) TestAlarm.notYet(ctx, min) else SleepService.notYet(ctx, min)
                now = System.currentTimeMillis()
            }, Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(end = 14.dp, bottom = 26.dp).width(238.dp))
        }
        if (step == Step.PUSH && revealed && !risen && target > 0 && !asking && (refused && !hasCamera || noPicture)) com.riziuzi.bamboo.sleep.NosePushups(
            count, target, onTouch = { t -> life(t); if (!done) counted(nose.touch(t)) { null } },
            // Refused for good, Android shows no question any more: then the phone's settings are the way.
            onCamera = if (hasCamera) null else ({
                if (activity?.shouldShowRequestPermissionRationale(Manifest.permission.CAMERA) == true) askAll(true)
                else { com.riziuzi.bamboo.sleep.AlarmGuard.errand(); com.riziuzi.bamboo.sleep.AlarmCheck.open(ctx, com.riziuzi.bamboo.sleep.AlarmCheck.Stop.CAMERA) }
            }),
        )
        // The seconds until the alarm rings again, while no push-up is done.
        if (game && step == Step.PUSH && revealed && count == 0 && !done && silentLeft != null) Text(
            "No push-up yet. The alarm rings again in ${(silentLeft + 999) / 1000} s.", color = Color.White, fontSize = 17.sp, fontFamily = AppFont, fontWeight = FontWeight.Bold,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 60.dp, start = 40.dp, end = 40.dp).clip(RoundedCornerShape(18.dp)).background(Color.Black.copy(alpha = .45f)).padding(horizontal = 16.dp, vertical = 10.dp).testTag("rings-again"),
        )
        if (step == Step.READ && revealed && !asking) {
            val text by androidx.compose.runtime.produceState<Reading?>(null) {
                value = MorningText.of(runCatching { MorningText.facts(ctx, state?.startedAtUtc) }.getOrDefault(com.riziuzi.bamboo.morning.DayFacts(java.time.LocalDateTime.now())), state?.short == true)
            }
            text?.let { r -> ReadingPage(r, onLife = { life() }) { heard = it; next() } }
        }
        if (step == Step.TOLD) {
            val best = remember { shot.peek()?.asImageBitmap() }
            ReadingResult(best, heard, night, onNext = { life(); next() }, next = if (only != null) "Done" else if (tapOff) "Good morning" else "Start push-ups")
        }
        if (!revealed && !bubblesNow) {
            // The end of a night has "Not yet" (a nap keeps its one quiet minute).
            val long = if (test) tried != null else state?.nap == false
            val given = (if (test) tried?.given else live?.given) ?: 0.0
            val last = (if (test) tried?.last else live?.last) ?: 5.0
            var pulled by remember { mutableStateOf<Double?>(null) }
            SunOpening(
                time = clockText(now),
                date = dateText(now),
                night = night,
                waking = waking != null,
                quietLeft = quietLeft?.let { it / quietMs.toFloat() },
                say = when {
                    !long -> null
                    quietLeft != null -> if (test) "Paused for ${NotYet.say(given.coerceAtMost(last))}" else "Paused until ${clockText(quietEnd!! + 30_000L)}"
                    pulled != null -> NotYet.say(pulled!!)
                    else -> null
                },
                foot = if (!long) null else { m ->
                    if (waking != null && !opened && NotYet.next(given, last) > 0) NotYetBar(given, last, soft = false, onSofter = {}, onTime = { min ->
                        if (test) TestAlarm.notYet(ctx, min) else SleepService.notYet(ctx, min)
                        now = System.currentTimeMillis()
                    }, m, onPull = { pulled = it })
                },
                onTap = {
                    if (!test) SleepEngine.markUp(ctx)
                    if (tapOff && steps.isEmpty()) {
                        // Round 15: no push-ups set: the tap on the sun turns it off.
                        done = true
                        toldDone()
                    } else {
                        opened = true
                        askAll()
                    }
                },
                onOpened = { revealed = true },
                onWaking = {
                    toldQuiet()
                    now = System.currentTimeMillis()
                },
                still = 0f,
            )
        }
        // No push-ups set, a photo taken: one tap turns it off.
        if (target == 0 && photoOn && (photoReady || refused || noPicture) && !done && step == Step.PUSH) {
            RoundGlyph(
                { done = true; toldDone() },
                Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 48.dp).testTag("gate-off"),
                size = 84,
            ) { Text("✓", fontSize = 30.sp, color = Color.White) }
        }
        if (risen) SunRisen(night, still = 0f)
        // The photo kept: a soft flash, and it rests in the corner over the rising sun a moment.
        MorningSnap(snapped, snapAt, now)
        pages.firstOrNull()?.let { w -> androidx.compose.runtime.key(w) { AskPage(w, onYes = { askOne.launch(AskFirst.permission(w)!!) }, onNo = { answered(w, false) }) } }
    }
    var closed by remember { mutableStateOf(false) }
    val closeOnce = { if (!closed) { closed = true; onClose() } }
    // Done: the ✓, then the sun rises over the sea, then the app.
    LaunchedEffect(done) {
        if (!done) return@LaunchedEffect
        kotlinx.coroutines.delay(800)
        risen = true
        kotlinx.coroutines.delay(2_600)
        closeOnce()
    }
    // The block may also end elsewhere (from the notification, the ✕, or the ring limit): close then too.
    DisposableEffect(test) {
        if (test) return@DisposableEffect onDispose { }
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
internal fun BoxScope.GateOverlay(
    hasCamera: Boolean,
    /** The push-ups are counted by touch: no button for the camera flashes up before that page. */
    byTouch: Boolean = false,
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
    face: Boolean = false,
    loud: Float = 0f,
    faces: List<androidx.compose.ui.graphics.ImageBitmap?> = emptyList(),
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
    // Round 15 (your note: the line flicked up and down): the bar used to jump to each frame's depth. Now it rides
    // a damped spring, quick enough to keep up with a fast push-up but too heavy to shake; the two lines glide too.
    val depthShown by animateFloatAsState(depth, spring(dampingRatio = 1f, stiffness = 260f), label = "depth")
    val upShown = glide(upY)
    val downShown = glide(downY)
    FaceFrame(shown, face, depthShown, Modifier.fillMaxSize())
    SoundEdge(loud)
    BodyGlow(shown, depthShown, Modifier.fillMaxSize())
    DepthLines(shown, depthShown, upShown, downShown, Modifier.fillMaxSize())
    EdgeRing(count, target, done, Modifier.fillMaxSize())
    LightAsk(needLight)
    val wash by animateFloatAsState(if (done) 0.18f else 0f, tween(600), label = "wash")
    if (wash > 0f) Box(Modifier.fillMaxSize().background(Color(0xFFFFF0C8).copy(alpha = wash)))

    // No body seen yet: the push-up figure shows what to do.
    AnimatedVisibility(
        hasCamera && joints.isEmpty() && !done && !needLight && target > 0, Modifier.align(Alignment.Center),
        enter = fadeIn(tween(400)), exit = fadeOut(tween(300)),
    ) { PushupGlyph(110.dp, Color.White.copy(alpha = 0.7f)) }

    if (!hasCamera && !byTouch) {
        RoundGlyph(onAskCamera, Modifier.align(Alignment.Center).testTag("gate-camera"), size = 96) { CameraGlyph(Modifier.size(40.dp)) }
    }

    // The quiet minute, top centre: zZ to ask for it; while it runs a ring round zZ counts it down.
    if (waking != null) {
        ZzChip(
            onWaking, chip = Color.White.copy(alpha = 0.16f), ink = Color.White,
            left = if (waking > 0) waking * 1000f / SleepEngine.QUIET_MS else null, modifier = Modifier.align(Alignment.TopCenter),
        )
    }

    Column(
        Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(bottom = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Round 15: with no push-ups set there is nothing to count.
        if (target > 0 || done) Count(count, done) else Spacer(Modifier.height(64.dp))
        Spacer(Modifier.height(44.dp))
        Spacer(Modifier.height(64.dp))
    }
    // Only you are in the picture, with the count and one small photo of you for each push-up. Nobody else moves here.
    if (target > 0 && (done || count > 0 || joints.isNotEmpty())) {
        FacesRow(faces, target, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 34.dp, start = 26.dp, end = 26.dp).fillMaxWidth().height(34.dp))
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

/**
 * Round 10: a soft green frame finds your face (corners only), while the alarm whispers because it sees you. It goes
 * once you are down for push-ups.
 */
@Composable
private fun FaceFrame(joints: Map<Joint, Shown>, show: Boolean, depth: Float, modifier: Modifier) {
    val k by animateFloatAsState(if (show) 1f else 0f, tween(450), label = "face")
    if (k <= 0.01f) return
    Canvas(modifier) {
        val nose = joints[Joint.NOSE] ?: return@Canvas
        val f = k * nose.alpha * (1f - depth).coerceIn(0f, 1f)
        if (f <= 0.01f) return@Canvas
        val l = joints[Joint.L_SHOULDER]
        val r = joints[Joint.R_SHOULDER]
        val half = ((if (l != null && r != null) (r.at - l.at).getDistance() * 0.42f else size.width * 0.2f))
            .coerceIn(size.width * 0.12f, size.width * 0.3f) * (1f + 0.3f * (1f - k))
        val c = nose.at
        val x0 = c.x - half
        val x1 = c.x + half
        val y0 = c.y - half * 1.25f
        val y1 = c.y + half * 1.25f
        val arm = 22.dp.toPx()
        val stroke = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        listOf(Triple(x0, y0, 1f to 1f), Triple(x1, y0, -1f to 1f), Triple(x0, y1, 1f to -1f), Triple(x1, y1, -1f to -1f)).forEach { (x, y, d) ->
            val p = Path().apply { moveTo(x, y + d.second * arm); lineTo(x, y); lineTo(x + d.first * arm, y) }
            drawPath(p, Mint.copy(alpha = f), style = stroke)
        }
    }
}

/** A line's height that glides to where it should be (NaN until there is one). */
@Composable
private fun glide(y: Float): Float {
    val a = remember { androidx.compose.animation.core.Animatable(0f) }
    var started by remember { mutableStateOf(false) }
    LaunchedEffect(y) {
        if (y.isNaN()) return@LaunchedEffect
        if (!started) { a.snapTo(y); started = true } else a.animateTo(y, spring(dampingRatio = 1f, stiffness = 120f))
    }
    return if (y.isNaN() || !started) y else a.value
}

/** Round 10: while the alarm sounds the screen's edges glow warm, as loud as it is ([level] 0..1). */
@Composable
private fun SoundEdge(level: Float) {
    val k by animateFloatAsState(level, tween(900), label = "loud")
    if (k <= 0.01f) return
    Canvas(Modifier.fillMaxSize()) {
        val edge = size.minDimension * 0.12f
        val warm = Color(255, 176, 96).copy(alpha = (0.5f * k).coerceIn(0f, 1f))
        drawRect(Brush.verticalGradient(listOf(warm, Color.Transparent), startY = 0f, endY = edge))
        drawRect(Brush.verticalGradient(listOf(Color.Transparent, warm), startY = size.height - edge, endY = size.height))
        drawRect(Brush.horizontalGradient(listOf(warm, Color.Transparent), startX = 0f, endX = edge))
        drawRect(Brush.horizontalGradient(listOf(Color.Transparent, warm), startX = size.width - edge, endX = size.width))
    }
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
    val p by animateFloatAsState(if (done) 1f else if (target <= 0) 0f else count / target.toFloat(), tween(500), label = "ring")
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
 * A click for each push-up: the first few ms of a real bamboo knock. It plays as an alarm sound, so it is heard on a
 * silent phone too, and it never vibrates (a buzz would slide the phone on the floor). Round 16 (your note: "I cannot
 * hear the tik tik"): the knock itself is now about 20 dB louder (it peaked at -20 dB), and it plays at full loudness.
 */
private class RepClick(ctx: Context) {
    private val pool = SoundPool.Builder().setMaxStreams(2).setAudioAttributes(
        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
    ).build()
    private val id = pool.load(ctx.applicationContext, R.raw.rep_click, 1)

    fun play() {
        pool.play(id, 1f, 1f, 1, 0, 1f)
    }

    fun release() = pool.release()
}

/**
 * Too dark to see you: the edges of the screen glow like a soft lamp to light your face, with a sun in the middle
 * and the words "More light needed" until it can see.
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
            "More light needed", color = Color.White.copy(alpha = k), fontSize = 20.sp,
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
private fun CameraWithPose(
    grab: FrameGrab,
    photo: Boolean,
    onLight: (Int) -> Unit,
    faceWanted: () -> Boolean,
    onFace: (Float, Long) -> Unit,
    onFrame: (Body?, Map<Joint, Pt>, Long) -> Unit,
) {
    val ctx = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val latest by rememberUpdatedState(onFrame)
    val lightNow by rememberUpdatedState(onLight)
    val faceNow by rememberUpdatedState(onFace)
    val wanted by rememberUpdatedState(faceWanted)
    val controller = remember { LifecycleCameraController(ctx) }
    val previewView = remember { PreviewView(ctx).apply { scaleType = PreviewView.ScaleType.FILL_CENTER } }
    val executor = remember { Executors.newSingleThreadExecutor() }
    val analyzer = remember {
        PoseFrameAnalyzer(
            previewView, onLight = { lightNow(it) },
            faceWanted = { wanted() }, onFace = if (photo) { sc, t -> faceNow(sc, t) } else null,
        ) { b, v, t -> latest(b, v, t) }
    }

    DisposableEffect(Unit) {
        controller.cameraSelector = CameraSelector.DEFAULT_FRONT_CAMERA
        // Round 16: with the morning photo on, the camera can also take real photos (about 3 MP, no shutter sound).
        controller.setEnabledUseCases(if (photo) CameraController.IMAGE_ANALYSIS or CameraController.IMAGE_CAPTURE else CameraController.IMAGE_ANALYSIS)
        if (photo) {
            controller.imageCaptureMode = ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY
            controller.imageCaptureResolutionSelector = ResolutionSelector.Builder()
                .setResolutionStrategy(ResolutionStrategy(Size(1920, 1440), ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER))
                .build()
        }
        controller.imageAnalysisBackpressureStrategy = ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST
        controller.setImageAnalysisAnalyzer(executor, analyzer)
        previewView.controller = controller
        grab.view = previewView
        grab.controller = if (photo) controller else null
        runCatching { controller.bindToLifecycle(owner) }
        onDispose {
            grab.view = null
            grab.controller = null
            controller.clearImageAnalysisAnalyzer()
            controller.unbind()
            analyzer.close()
            executor.shutdown()
        }
    }
    AndroidView(modifier = Modifier.fillMaxSize(), factory = { previewView })
}

/**
 * Round 16: takes the morning photo. [capture] is a real photo from the camera (its full picture, turned upright and
 * mirrored the way you saw yourself, at most 1440 px); [take] is the screen's picture, only if no photo could be taken.
 * Main thread.
 */
internal class FrameGrab {
    var view: PreviewView? = null
    var controller: LifecycleCameraController? = null
    private val worker = Executors.newSingleThreadExecutor()
    private val main = android.os.Handler(android.os.Looper.getMainLooper())

    fun take(): android.graphics.Bitmap? = runCatching {
        val b = view?.bitmap ?: return null
        val w = 720
        if (b.width <= w) b else android.graphics.Bitmap.createScaledBitmap(b, w, (b.height * w / b.width.toFloat()).toInt(), true)
    }.getOrNull()

    /** A very small picture around your face, for the row of the push-ups. */
    fun face(joints: Map<Joint, Pt>): android.graphics.Bitmap? = runCatching {
        val b = view?.bitmap ?: return null
        val l = joints[Joint.L_SHOULDER]
        val r = joints[Joint.R_SHOULDER]
        val at = joints[Joint.NOSE] ?: Pt(((l?.x ?: return null) + (r?.x ?: return null)) / 2, (l.y + r.y) / 2)
        val side = (if (l != null && r != null) kotlin.math.hypot(l.x - r.x, l.y - r.y) * 1.3f else b.width * .4f).coerceIn(b.width * .2f, b.width * .9f).toInt()
        val x = (at.x - side / 2f).toInt().coerceIn(0, b.width - side)
        val y = (at.y - side / 2f).toInt().coerceIn(0, (b.height - side).coerceAtLeast(0))
        val m = android.graphics.Matrix().apply { val z = 96f / side; postScale(z, z) }
        android.graphics.Bitmap.createBitmap(b, x, y, side, side, m, true)
    }.getOrNull()

    fun capture(done: (android.graphics.Bitmap?) -> Unit) {
        val c = controller ?: return done(null)
        runCatching {
            c.takePicture(worker, object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) {
                    val bmp = runCatching { upright(image) }.getOrNull()
                    image.close()
                    main.post { done(bmp) }
                }

                override fun onError(exception: ImageCaptureException) {
                    main.post { done(null) }
                }
            })
        }.onFailure { done(null) }
    }

    /** One photo now, waiting at most 2 s. */
    suspend fun captureNow(): android.graphics.Bitmap? = kotlinx.coroutines.withTimeoutOrNull(2_000L) {
        kotlinx.coroutines.suspendCancellableCoroutine { k -> capture { if (k.isActive) k.resumeWith(Result.success(it)) } }
    }

    private fun upright(image: ImageProxy): android.graphics.Bitmap {
        val src = image.toBitmap()
        val scale = minOf(1f, 1440f / maxOf(src.width, src.height))
        val m = android.graphics.Matrix().apply {
            postRotate(image.imageInfo.rotationDegrees.toFloat())
            postScale(-scale, scale)
        }
        val out = android.graphics.Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
        if (out !== src) src.recycle()
        return out
    }

    fun release() = worker.shutdown()
}

/**
 * Round 16 (your note: "pick the best picture as per the face… across all the time the camera is open"). Watches the
 * face scores ([Shot.face]) for the whole session; each time one beats the best so far by [MARGIN] (and [GAP_MS] after
 * the last photo), a real photo is taken and becomes the best. Main thread.
 */
internal class MorningShot {
    @Volatile var ended = false
        private set
    private var best: android.graphics.Bitmap? = null
    private var bestScore = -1f
    private var busy = false
    private var lastAt = 0L

    fun offer(score: Float, t: Long, grab: FrameGrab, onPhoto: () -> Unit) {
        if (ended || busy || score < bestScore + MARGIN || t - lastAt < GAP_MS) return
        busy = true
        lastAt = t
        grab.capture { bmp ->
            busy = false
            if (bmp == null) return@capture
            if (ended) { bmp.recycle(); return@capture }
            best?.recycle()
            best = bmp
            bestScore = score
            onPhoto()
        }
    }

    /** A copy of the best photo so far, to show it while the camera goes on looking for a better one. */
    fun peek(): android.graphics.Bitmap? = best?.let { b -> runCatching { b.copy(b.config ?: android.graphics.Bitmap.Config.ARGB_8888, false) }.getOrNull() }

    /** It ended: the best photo (a photo still being taken is waited for; with none, one is taken now). */
    suspend fun finish(grab: FrameGrab): android.graphics.Bitmap? {
        ended = true
        var waited = 0
        while (busy && waited < 2_000) { kotlinx.coroutines.delay(100); waited += 100 }
        return best ?: grab.captureNow() ?: grab.take()
    }

    companion object {
        const val MARGIN = 0.04f
        const val GAP_MS = 1_200L
    }
}

/**
 * Round 15: the morning photo just taken. A soft white flash, then the photo rests in the top corner for a few
 * seconds, tilted a little like a print, and fades.
 */
@Composable
private fun BoxScope.MorningSnap(photo: android.graphics.Bitmap?, at: Long, now: Long) {
    if (photo == null) return
    val age = (now - at).coerceAtLeast(0L)
    if (age > 5_000L) return
    val flash by animateFloatAsState(if (age < 150L) 0.55f else 0f, tween(450), label = "flash")
    if (flash > 0.01f) Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = flash)))
    val shown by animateFloatAsState(if (age < 4_000L) 1f else 0f, tween(700), label = "snap")
    val img = remember(photo) { photo.asImageBitmap() }
    Box(
        Modifier.align(Alignment.TopStart).statusBarsPadding().padding(top = 56.dp, start = 18.dp)
            .graphicsLayer { alpha = shown; rotationZ = -5f; translationY = (1f - shown) * -20f }
            .size(74.dp, 98.dp).clip(RoundedCornerShape(6.dp)).background(Color.White).padding(4.dp, 4.dp, 4.dp, 12.dp)
            .testTag("gate-snap"),
    ) {
        androidx.compose.foundation.Image(img, null, Modifier.fillMaxSize().clip(RoundedCornerShape(3.dp)), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
    }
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

@Preview(widthDp = 360, heightDp = 760)
@Composable
private fun GateOverlayFacePreview() {
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF3E3530), Color(0xFF29221F), Color(0xFF151110))))) {
        GateOverlay(
            hasCamera = true, joints = sampleJoints, count = 0, target = 10, depth = 0f, upY = Float.NaN, downY = Float.NaN, done = false,
            onAskCamera = {}, needLight = false, waking = 0, onWaking = {}, face = true, loud = 0.6f,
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

/** The time and the date on the sun screen, e.g. "6:30 am" and "Wed 23 Dec". */
internal fun clockText(now: Long): String = java.text.SimpleDateFormat("h:mm a", java.util.Locale.ENGLISH).format(java.util.Date(now)).lowercase()

private fun dateText(now: Long): String = java.text.SimpleDateFormat("EEE d MMM", java.util.Locale.getDefault()).format(java.util.Date(now))

/** No face for this long and the alarm comes back; while a face is seen the warm edge sits at [WHISPER]. */
private const val FACE_GONE_MS = 3_000L

/** The camera is allowed and shows nothing for this long: the push-ups are counted by touch. */
private const val NO_PICTURE_MS = 9_000L

/** In the game and the reading: no touch, no voice and no face for this long, and the alarm comes back. */
private const val LIFE_GONE_MS = 12_000L

/** The parts of the morning after the sun, in this order. */
private enum class Step { GAME, READ, TOLD, PUSH }

/**
 * The clock and the signs at the top of the alarm's pages: dark over a light page (the morning sky, the page that explains
 * a permission, what was read), light over the camera and over the bubbles, until those have made their sky light.
 */
internal fun darkSigns(night: Boolean, asks: Boolean, bubbles: Boolean, bubblesLight: Boolean, told: Boolean, camera: Boolean): Boolean = when {
    asks -> !night
    bubbles -> bubblesLight
    told -> !night
    else -> !night && !camera
}

/** What was already done in this morning, so that a screen that was left and came back does not begin again. */
private object GatePast {
    private var key: String? = null
    private val done = HashSet<Step>()
    fun has(k: String?, s: Step) = k != null && k == key && s in done
    fun add(k: String?, s: Step) { if (k == null) return; if (k != key) { key = k; done.clear() }; done += s }
}

private fun gateKey(test: Boolean, state: SleepEngine.State?): String? = if (test) TestAlarm.state.value?.id?.let { "test$it" } else state?.blockId

/** Trying the alarm out: three push-ups end it. */

private const val WHISPER = 0.12f

/** Below this brightness (0..255) the room is too dark; below [DIM] it is too dark once no one is seen. */
private const val DARK = 28
private const val DIM = 55

/** Round 15: the morning photo just taken, resting in the corner over the camera. */
@Preview(widthDp = 360, heightDp = 300)
@Composable
private fun MorningSnapPreview() {
    // A drawn morning face in place of the camera's frame.
    val bmp = remember {
        android.graphics.Bitmap.createBitmap(120, 160, android.graphics.Bitmap.Config.ARGB_8888).apply {
            eraseColor(0xFFCBBBA8.toInt())
            val c = android.graphics.Canvas(this)
            val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
            p.color = 0xFF5A6E8C.toInt(); c.drawRoundRect(18f, 108f, 102f, 190f, 30f, 30f, p)
            p.color = 0xFFA97A5C.toInt(); c.drawRect(52f, 88f, 68f, 112f, p); c.drawCircle(60f, 70f, 24f, p)
            p.color = 0xFF3B2A22.toInt(); c.drawArc(36f, 44f, 84f, 84f, 180f, 180f, true, p)
        }
    }
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF4B4F55), Color(0xFF2F3236), Color(0xFF1D1C1B))))) {
        MorningSnap(bmp, at = 0L, now = 1_000L)
        // No push-ups set, the photo taken: the ✓ that turns it off.
        RoundGlyph({}, Modifier.align(Alignment.BottomCenter).padding(bottom = 48.dp), size = 84) { Text("✓", fontSize = 30.sp, color = Color.White) }
    }
}
