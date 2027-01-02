package com.riziuzi.bamboo.phone

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.riziuzi.bamboo.core.BlockType
import com.riziuzi.bamboo.core.Rules
import com.riziuzi.bamboo.data.BambooDb
import com.riziuzi.bamboo.focus.FocusEngine
import com.riziuzi.bamboo.plan.FirstDay
import com.riziuzi.bamboo.sleep.SleepEngine
import com.riziuzi.bamboo.sleep.SleepService
import com.riziuzi.bamboo.ui.AppLook
import com.riziuzi.bamboo.ui.BambooTheme
import com.riziuzi.bamboo.ui.FollowLook
import com.riziuzi.bamboo.ui.Friend
import com.riziuzi.bamboo.ui.Pal
import com.riziuzi.bamboo.ui.AppFont
import com.riziuzi.bamboo.ui.dayNight
import com.riziuzi.bamboo.ui.home.CoinGlyph
import com.riziuzi.bamboo.ui.plants.GrowingPlant
import com.riziuzi.bamboo.ui.plants.PlantSpecies
import com.riziuzi.bamboo.voice.VoiceLog
import com.riziuzi.bamboo.web.Choices
import com.riziuzi.bamboo.web.WebState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

/**
 * What covers a closed app (your close of "Hold to think": Your plant, with the slide and the thought clouds). Slide
 * the knob to the right and keep holding for 10 seconds while six clouds breathe; let go and you are back at the
 * plant. At the end the page flies up and the choice rises: back to the book, or five minutes.
 */
class HoldActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppLook.start(this)
        val none = android.graphics.Color.TRANSPARENT
        val bars = if (AppLook.night) androidx.activity.SystemBarStyle.dark(none) else androidx.activity.SystemBarStyle.light(none, none)
        enableEdgeToEdge(bars, bars)
        draw()
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); setIntent(intent); draw() }

    private fun draw() {
        val pkg = intent.getStringExtra(PKG) ?: AppGuard.STARTERS[0]
        val block = intent.getStringExtra(BLOCK)
        val test = intent.getBooleanExtra(TEST, false)
        val from = intent.getStringExtra(DOOR)
        setContent {
            FollowLook()
            BambooTheme {
                val scope = rememberCoroutineScope()
                val name = remember(pkg) { AppGuard.name(this, pkg) }
                val icon = remember(pkg) { runCatching { packageManager.getApplicationIcon(pkg).toBitmap(96, 96).asImageBitmap() }.getOrNull() }
                val what by produceState<HoldWhat?>(null, pkg, block) { 
                    // The time goes on while the page is open, and the page closes with the block.
                    while (true) { value = read(block, test) ?: run { finishAndRemoveTask(); return@produceState }; if (test) break; delay(2_000) }
                }
                BackHandler { away() }
                if (from != null) {
                    what?.let { w -> DoorScreen(w.name, name, remember(from) { AppGuard.name(this, from) }, onBack = { VoiceLog.add("guard:door-back"); away() }) { finishAndRemoveTask() } }
                    return@BambooTheme
                }
                what?.let { w ->
                    HoldScreen(w, name, icon, onBack = { VoiceLog.add("guard:back"); if (!test) Videos.change(this) { it.copy(stopped = it.stopped + 1) }; away() }) {
                        scope.launch {
                            if (!test && !AppGuard.pass(this@HoldActivity, pkg, block)) return@launch
                            finishAndRemoveTask()
                        }
                    }
                }
            }
        }
    }

    private suspend fun read(block: String?, test: Boolean): HoldWhat? {
        val dao = BambooDb.get(this).dao()
        val now = System.currentTimeMillis()
        val coins = dao.coinsNow()
        val free = test || AppGuard.freeLeft(this, block)
        val run = dao.runningBlock()
        if (run == null) return if (test && intent.getBooleanExtra(NIGHT, false)) HoldWhat("sleep", "6:30 am", "Alarm", 2, 100f, free, coins, true) else if (test) HoldWhat("Maths", "25 min", "left", 0, 62f, free, coins, false) else null
        if (run.blockType != BlockType.FOCUS.name) {
            val s = SleepEngine.state(this)
            return HoldWhat("sleep", s?.let { SleepService.timeText(it.wakeAtUtc) } ?: "Asleep", "Alarm", 2, 100f, free, coins, true)
        }
        val ms = FocusEngine.focusedMs(run, dao.active(), FocusEngine.pauseState(this).value, now)
        val id = WebState.itemOf(run) { getSharedPreferences("ui", Context.MODE_PRIVATE).getString("slot:$it", null) }
        val name = id?.let { dao.planItem(it) }?.let(WebState::name) ?: run.title?.takeIf { it.isNotBlank() } ?: com.riziuzi.bamboo.text.Subjects.chosen(this) ?: "Focus"
        val timed = run.plannedMinutes > 0
        val min = if (timed) ceil((run.plannedMinutes * 60_000.0 - ms) / 60_000.0).toInt().coerceAtLeast(1) else (ms / 60_000L).toInt()
        return HoldWhat(name, span(min), if (timed) "left" else "completed", run.plant, Rules.growth(run.plannedMinutes, ms, run.sessionMs).toFloat(), free, coins, false, hello(test))
    }

    /** Not back into the closed app: to the phone's home screen (a test: back to Bamboo). */
    private var hello: Boolean? = null
    private fun hello(test: Boolean): Boolean = hello ?: (!test && FirstDay.came(this) && !Choices.flag(this, "metkuro")).also { hello = it; if (it) Choices.setFlag(this, "metkuro", true) }

    private fun away() {
        val to = if (intent.getBooleanExtra(TEST, false)) Intent(this, com.riziuzi.bamboo.ui.MainActivity::class.java) else Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        runCatching { startActivity(to.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        finishAndRemoveTask()
    }

    override fun onStart() { super.onStart(); shown = true }

    override fun onStop() {
        super.onStop()
        shown = false
        // Left some other way (the home button, the recent apps): the next look at the app starts from the beginning.
        if (!isFinishing && !isChangingConfigurations) finishAndRemoveTask()
    }

    companion object {
        private const val PKG = "pkg"
        private const val BLOCK = "block"
        private const val TEST = "test"
        private const val DOOR = "door"
        private const val NIGHT = "night"

        /** On the screen now, so nothing needs to be covered again. */
        @Volatile var shown = false

        fun intent(ctx: Context, pkg: String, block: String?): Intent = Intent(ctx, HoldActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NO_ANIMATION).putExtra(PKG, pkg).putExtra(BLOCK, block)

        /** Kuro for one breath, between app [from] and app [pkg]. */
        fun door(ctx: Context, pkg: String, from: String?, block: String?, test: Boolean = false): Intent = intent(ctx, pkg, block).putExtra(DOOR, from ?: "").putExtra(TEST, test)

        fun test(ctx: Context, night: Boolean = false): Intent = intent(ctx, AppGuard.STARTERS[0], null).putExtra(TEST, true).putExtra(NIGHT, night)

        fun span(min: Int) = if (min < 60) "$min min" else if (min % 60 == 0) "${min / 60} h" else "${min / 60} h ${min % 60} min"
    }
}

/** How high each plant reaches in its box as a seed, young and grown, from the top (0) to the ground. */
private val TOPS = listOf(floatArrayOf(.82f, .51f, .06f), floatArrayOf(.85f, .63f, .22f), floatArrayOf(.79f, .67f, .40f), floatArrayOf(.89f, .52f, .52f), floatArrayOf(.89f, .64f, .41f), floatArrayOf(.85f, .63f, .22f))

/** The middle of what is drawn of [plant], grown to [g] percent, in its box. */
private fun middle(plant: Int, g: Float): Float {
    val t = TOPS[plant.coerceIn(0, TOPS.lastIndex)]
    val top = when { g < 15f -> t[0]; g < 30f -> t[0] + (t[1] - t[0]) * (g - 15f) / 15f; g < 50f -> t[1]; g < 75f -> t[1] + (t[2] - t[1]) * (g - 50f) / 25f; else -> t[2] }
    return (top + .95f) / 2f
}

/** What runs while the app is closed: [name] and [time], the plant that grows, and whether five minutes are free. */
internal data class HoldWhat(val name: String, val time: String, val line: String, val plant: Int, val grown: Float, val free: Boolean, val coins: Int, val sleep: Boolean, /** The first closed app of a new student: Kuro says who he is. */ val hello: Boolean = false)

private const val HOLD_S = HoldRule.SECONDS
private val CloudA = Color(0xFF6FD0A6)
private val CloudB = Color(0xFF5AA9D6)
private val Accent = Color(0xFF2BA379)
private fun ease(x: Float) = ((1 - cos(PI * x.coerceIn(0f, 1f))) / 2).toFloat()

/** The breath at [u] seconds of holding: in for 4 s, out for 6 s. */
private fun breathAt(u: Float): Float { val c = u % 10f; return if (u <= 0f) 0f else if (c < 4f) ease(c / 4f) else ease(1f - (c - 4f) / 6f) }

/** [startHeld], [startDone]: for the preview and the tests, a hold already under way or over. */
@Composable
internal fun HoldScreen(w: HoldWhat, app: String, icon: ImageBitmap?, startHeld: Float = 0f, startDone: Boolean = false, onBack: () -> Unit, onFive: () -> Unit) {
    // Beside Kuro is little room: a long name of an app is shortened there.
    val short = if (app.length > 20) app.take(19).trimEnd() + "…" else app
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val knob = remember { Animatable(if (startHeld > 0f) 1f else 0f) }
    var finger by remember { mutableStateOf(startHeld > 0f) }
    val rule = remember { HoldRule().apply { if (startHeld > 0f) { drag(1f); hold(startHeld) } } }
    var held by remember { mutableFloatStateOf(startHeld) }
    var time by remember { mutableFloatStateOf(0f) }
    var done by remember { mutableStateOf(startDone) }
    val up = remember { Animatable(if (startDone) 1f else 0f) }
    val holding = finger && knob.value > 0.97f && !done

    LaunchedEffect(Unit) { val t0 = withFrameNanos { it }; while (true) withFrameNanos { time = (it - t0) / 1e9f } }
    LaunchedEffect(holding) {
        if (!holding) return@LaunchedEffect
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        var last = withFrameNanos { it }
        var phase = -1
        while (held < HOLD_S) {
            withFrameNanos { n -> rule.hold((n - last) / 1e9f); held = rule.held; last = n }
            val p = (held / 10f).toInt() * 2 + if (held % 10f < 4f) 0 else 1
            if (p != phase) { phase = p; haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
        }
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        done = true
    }
    // The page flies up with a spring, a little past its place and back.
    LaunchedEffect(done) { if (done && up.value < 1f) up.animateTo(1f, spring(dampingRatio = 0.72f, stiffness = 90f)) }

    fun letGo() {
        finger = false
        if (!done) { rule.letGo(); held = 0f; scope.launch { knob.animateTo(0f, spring(dampingRatio = 0.8f, stiffness = 260f)) } }
    }

    val bg = Brush.verticalGradient(listOf(dayNight(Color(0xFFE3F2E7), Color(0xFF1B3B30)), dayNight(Color(0xFFCDE6D5), Color(0xFF12291F))))
    val ink = dayNight(Color(0xFF1C2E26), Color(0xFFE6F1EB))
    val calm = 1f - (knob.value * 2f).coerceIn(0f, 1f)
    val think = if (done) 1f else ((held - 0.4f) / 1f).coerceIn(0f, 1f)
    val breath = breathAt(held)

    BoxWithConstraints(Modifier.fillMaxSize().background(bg).testTag("hold")) {
        val H = with(LocalDensity.current) { maxHeight.toPx() } * 1.05f
        val tall = maxHeight > 700.dp
        if (up.value < 0.999f) Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(if (tall) 40.dp else 18.dp))
            Box(Modifier.fillMaxWidth().height(if (tall) 172.dp else 138.dp).graphicsLayer { translationY = -H * up.value }, contentAlignment = Alignment.TopCenter) {
                Column(Modifier.graphicsLayer { alpha = calm }, horizontalAlignment = Alignment.CenterHorizontally) {
                    T(w.time, 52, ink, FontWeight.Light)
                    T(if (w.sleep) w.line else "${w.line} in ${w.name}", 16, ink.copy(alpha = 0.7f))
                }
                Column(Modifier.graphicsLayer { alpha = think * (1f - up.value.coerceIn(0f, 1f)); translationY = (1f - think) * 14.dp.toPx() }, horizontalAlignment = Alignment.CenterHorizontally) {
                    T(if (w.sleep) "Is it worth your morning?" else "Is it worth your plant?", 22, ink, FontWeight.Medium)
                    T("${ceil(HOLD_S - held).toInt().coerceAtLeast(1)}", if (tall) 84 else 60, ink, FontWeight.Light, Modifier.testTag("hold-left"))
                    T(if (held % 10f < 4f) "breathe in" else "breathe out", 16, ink.copy(alpha = 0.6f))
                }
            }
            Box(Modifier.fillMaxWidth().weight(1f).graphicsLayer { translationY = -H * up.value * 1.08f }, contentAlignment = Alignment.Center) {
                // At rest only the plant; around a small sprout the clouds would look like the crown of another tree.
                Canvas(Modifier.fillMaxWidth().height(330.dp).graphicsLayer { alpha = knob.value.coerceIn(0f, 1f) }) { clouds(breath, time) }
                // A plant stands on the ground of its box. Here it is lifted, so that its own middle is the middle of the cloud.
                GrowingPlant(PlantSpecies.of(w.plant), w.grown, Modifier.offset(y = 170.dp * (.5f - middle(w.plant, w.grown))).size(170.dp), settled = true, touch = false)
                Friend(if (w.sleep) Pal.FUKU_SLEEP else Pal.KURO_LIE, Modifier.align(Alignment.BottomEnd).size(116.dp))
                Row(Modifier.align(Alignment.BottomStart).padding(bottom = 30.dp).width(180.dp).graphicsLayer { alpha = calm }, verticalAlignment = Alignment.CenterVertically) {
                    if (icon != null) Image(icon, null, Modifier.size(34.dp).clip(RoundedCornerShape(9.dp)), alpha = 0.75f, colorFilter = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) }))
                    Spacer(Modifier.width(10.dp))
                    T(if (w.hello) "I am Kuro. This app waits." else if (w.sleep) "$short is blocked until the alarm." else "$short is blocked until this block ends.", 15, ink.copy(alpha = 0.8f), align = TextAlign.Start)
                }
            }
            Column(Modifier.graphicsLayer { translationY = -H * up.value * 1.16f }, horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.height(14.dp))
                Btn(if (w.sleep) "Back to sleep" else "Continue the block", Accent, Color.White, Modifier.graphicsLayer { alpha = 0.35f + 0.65f * calm }.testTag("hold-back"), onBack)
                Spacer(Modifier.height(16.dp))
                YesSlider(
                    knob.value, held, holding || done, done, ink,
                    onDrag = { dx -> if (!done) { rule.drag(dx); held = rule.held; scope.launch { knob.snapTo(rule.at) } } },
                    onDown = { finger = true }, onUp = ::letGo,
                )
                Spacer(Modifier.height(if (tall) 30.dp else 14.dp))
            }
        }
        // The choice, rising from below with the same spring.
        if (up.value > 0f) {
            val enough = w.free || w.coins >= AppGuard.PRICE
            Column(
                Modifier.fillMaxSize().graphicsLayer { translationY = H * (1f - up.value) }.statusBarsPadding().navigationBarsPadding().padding(horizontal = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.height(if (tall) 56.dp else 24.dp))
                T("Open $app?", 27, ink, FontWeight.Medium)
                Spacer(Modifier.height(8.dp))
                T(if (w.sleep) "Alarm: ${w.time}" else "${w.name}: ${w.time} ${w.line}", 16, ink.copy(alpha = 0.65f))
                Spacer(Modifier.height(4.dp))
                T("All blocked apps open for 5 minutes.", 16, ink.copy(alpha = 0.65f))
                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    GrowingPlant(PlantSpecies.of(w.plant), w.grown, Modifier.size(150.dp), settled = true, touch = false)
                    Friend(if (w.sleep) Pal.FUKU_TEA else Pal.KURO_LIE, Modifier.align(Alignment.BottomEnd).size(116.dp))
                }
                Spacer(Modifier.height(14.dp))
                Btn(if (w.sleep) "Back to sleep" else if (w.name == "Focus") "Continue the block" else "Back to ${w.name}", Accent, Color.White, Modifier.testTag("hold-return"), onBack)
                Spacer(Modifier.height(12.dp))
                Row(
                    Modifier.fillMaxWidth().height(54.dp).clip(RoundedCornerShape(27.dp)).border(1.4.dp, ink.copy(alpha = if (enough) 0.35f else 0.15f), RoundedCornerShape(27.dp))
                        .clickable(enabled = enough && up.value > 0.9f, onClick = onFive).testTag("hold-five"),
                    horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
                ) {
                    T("Open for 5 minutes", 17, ink.copy(alpha = if (enough) 0.85f else 0.4f), FontWeight.Medium)
                    Spacer(Modifier.width(10.dp))
                    if (w.free) T("free", 14, Accent, FontWeight.Medium, Modifier.clip(RoundedCornerShape(10.dp)).background(Accent.copy(alpha = 0.16f)).padding(horizontal = 9.dp, vertical = 2.dp))
                    else { CoinGlyph(17.dp); Spacer(Modifier.width(4.dp)); T("${AppGuard.PRICE}", 16, ink.copy(alpha = if (enough) 0.85f else 0.4f), FontWeight.Medium) }
                }
                Spacer(Modifier.height(10.dp))
                Box(Modifier.height(20.dp)) { T(if (w.free) "Next time: ${AppGuard.PRICE} coins" else "Your coins: ${w.coins}", 14, ink.copy(alpha = 0.6f)) }
                Spacer(Modifier.height(if (tall) 30.dp else 12.dp))
            }
        }
    }
}

@Composable
private fun T(s: String, size: Int, color: Color, weight: FontWeight = FontWeight.Normal, modifier: Modifier = Modifier, align: TextAlign = TextAlign.Center, lines: Int = Int.MAX_VALUE) =
    Text(s, modifier, color = color, fontSize = size.sp, lineHeight = (size * 1.25f).sp, fontWeight = weight, fontFamily = AppFont, textAlign = align, maxLines = lines, overflow = TextOverflow.Ellipsis)

@Composable
private fun Btn(s: String, bg: Color, ink: Color, modifier: Modifier, onClick: () -> Unit) {
    Box(modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(28.dp)).background(bg).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        T(s, 18, ink, FontWeight.Medium, Modifier.padding(horizontal = 16.dp), lines = 1)
    }
}

/** "Yes": a knob to slide right and hold at the end; a ring goes round the slider while it is held. [onDrag] gets parts of the way. */
@Composable
private fun YesSlider(at: Float, held: Float, holding: Boolean, done: Boolean, ink: Color, onDrag: (Float) -> Unit, onDown: () -> Unit, onUp: () -> Unit) {
    val knob = 54.dp
    BoxWithConstraints(Modifier.fillMaxWidth().height(62.dp)) {
        val way = maxWidth - knob - 8.dp
        val wayPx = with(LocalDensity.current) { way.toPx() }
        // The finger is measured on the slider, which stands still; on the moving knob a part of its way would be lost.
        val grip by rememberUpdatedState { x: Float -> x / wayPx <= at + (knob + 20.dp) / way }
        Canvas(Modifier.fillMaxSize()) {
            val r = size.height / 2f
            drawRoundRect(ink.copy(alpha = 0.06f), cornerRadius = CornerRadius(r))
            drawRoundRect(Accent.copy(alpha = 0.16f + 0.18f * held / HOLD_S), size = Size(size.height + (size.width - size.height) * at, size.height), cornerRadius = CornerRadius(r))
            drawRoundRect(ink.copy(alpha = 0.22f), cornerRadius = CornerRadius(r), style = Stroke(1.2.dp.toPx()))
            if (held > 0f) {
                // Once round the slider, from the middle of its upper edge, like a clock.
                val w = size.width
                val h = size.height
                val round = Path().apply {
                    moveTo(w / 2f, 0f); lineTo(w - r, 0f); arcTo(Rect(w - h, 0f, w, h), -90f, 180f, false); lineTo(r, h); arcTo(Rect(0f, 0f, h, h), 90f, 180f, false); lineTo(w / 2f, 0f)
                }
                val m = PathMeasure().apply { setPath(round, false) }
                val part = Path().also { m.getSegment(0f, m.length * (held / HOLD_S).coerceAtMost(1f), it, true) }
                drawPath(part, Accent, style = Stroke(4.dp.toPx(), cap = StrokeCap.Round))
            }
        }
        T("Slide and hold to open", 16, ink.copy(alpha = 0.75f * (1f - at)), modifier = Modifier.align(Alignment.Center).offset(x = 22.dp))
        if (holding) T("Keep holding", 15, ink.copy(alpha = 0.65f), modifier = Modifier.align(Alignment.CenterStart).padding(start = 24.dp))
        Box(
            Modifier.align(Alignment.CenterStart).offset(x = 4.dp + way * at).size(knob).clip(CircleShape).background(Accent).testTag("hold-knob"),
            contentAlignment = Alignment.Center,
        ) {
            when {
                done -> Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(26.dp))
                else -> T("›", 28, Color.White, FontWeight.Light)
            }
        }
        Box(
            Modifier.fillMaxSize().pointerInput(wayPx) {
                var mine = false
                detectHorizontalDragGestures(onDragStart = { mine = grip(it.x); if (mine) onDown() }, onDragEnd = { if (mine) onUp() }, onDragCancel = { if (mine) onUp() }) { c, dx -> if (mine) { c.consume(); onDrag(dx / wayPx) } }
            },
        )
    }
}

/**
 * Six thought clouds round the plant. Breathing in they grow out from the middle and turn a little; breathing out they
 * fold back in over one another. Drawn like a pencil sketch: the outline changes a little eight times a second.
 */
private fun DrawScope.clouds(b: Float, t: Float) {
    val d = size.minDimension
    val boil = floor(t * 8f)
    val open = 0.18f + 0.82f * b
    val r = d * (0.16f + 0.075f * b)
    for (k in 0 until 6) {
        val a = Math.toRadians((k * 60f + 60f * b - 90f).toDouble())
        val o = center + Offset(cos(a).toFloat(), sin(a).toFloat()) * (r * 1.2f * open)
        val col = lerp(CloudA, CloudB, k / 5f)
        val shape = thought(o, r, k, boil)
        drawPath(shape, col.copy(alpha = 0.32f))
        drawPath(shape, col.copy(alpha = 0.62f), style = Stroke(1.4.dp.toPx()))
        drawPath(thought(o + Offset(1.6.dp.toPx(), -1.2.dp.toPx()), r * 1.012f, k, boil + 3f), col.copy(alpha = 0.24f), style = Stroke(0.9.dp.toPx()))
    }
}

/** A thought cloud: a round middle with seven to nine puffs all the way round, each its own size, never quite even. */
private fun thought(c: Offset, r: Float, seed: Int, boil: Float): Path {
    val rnd = java.util.Random(seed * 7919L + 13L)
    var out = puff(c, r * 0.64f, boil, seed, 99)
    val n = 7 + rnd.nextInt(3)
    val a0 = rnd.nextFloat() * 2f * PI.toFloat()
    for (k in 0 until n) {
        val a = a0 + k * 2f * PI.toFloat() / n + (rnd.nextFloat() - 0.5f) * 0.45f
        val dist = r * (0.54f + rnd.nextFloat() * 0.12f)
        val pr = r * (0.28f + rnd.nextFloat() * 0.16f)
        out = Path().apply { op(out, puff(c + Offset(cos(a) * dist, sin(a) * dist), pr, boil, seed, k), PathOperation.Union) }
    }
    return out
}

private fun puff(c: Offset, r: Float, boil: Float, seed: Int, k: Int): Path {
    val rr = r * (1f + sin(boil * 1.7f + k * 2.3f + seed * 1.1f) * 0.035f)
    val path = Path()
    val n = 28
    for (q in 0..n) {
        val a = q / n.toFloat() * 2f * PI.toFloat()
        val w = 1f + 0.025f * sin(3f * a + boil * 0.9f + k) + 0.018f * sin(5f * a - boil * 1.3f + seed)
        val x = c.x + cos(a) * rr * w
        val y = c.y + sin(a) * rr * w
        if (q == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    return path
}

private val sampleWhat = HoldWhat("Maths", "25 min", "to go", 0, 62f, true, 240, false)

@Preview(widthDp = 411, heightDp = 891)
@Composable
private fun HoldScreenPreview() { BambooTheme { HoldScreen(sampleWhat, "Instagram", null, onBack = {}) {} } }

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun HoldScreenHelloPreview() { BambooTheme { HoldScreen(sampleWhat.copy(hello = true), "Instagram", null, onBack = {}) {} } }

@Preview(widthDp = 411, heightDp = 891)
@Composable
private fun HoldScreenHeldPreview() { BambooTheme { HoldScreen(sampleWhat, "Instagram", null, startHeld = 3.5f, onBack = {}) {} } }

@Preview(widthDp = 411, heightDp = 891)
@Composable
private fun HoldScreenChoicePreview() { BambooTheme { HoldScreen(sampleWhat, "Instagram", null, startDone = true, onBack = {}) {} } }
