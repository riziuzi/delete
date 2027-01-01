package com.riziuzi.bamboo.ui

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.animation.core.animate
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.Job
import androidx.compose.runtime.Stable
import androidx.compose.ui.composed
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.riziuzi.bamboo.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/** A value read from the phone's database. [value] can itself be null (for example "no block yet"). */
class Loaded<out T>(val value: T)

/**
 * Local-first reading (handbook Ch 18.5 and 18.8). Each screen's data comes from the phone's own database and is
 * kept in memory while the app is alive, so a screen opened again shows its data in the first frame instead of an
 * empty screen that fills a moment later (no flicker, no spinner).
 *
 * The grove's own data is kept fresh all the time ([eager]), so reopening Bamboo never shows an old state, such as
 * a block that has already ended. Other screens keep their last value and refresh it as they open.
 */
object LocalFirst {
    @Volatile private var scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val flows = ConcurrentHashMap<String, StateFlow<Loaded<Any?>?>>()

    /** Forgets every kept read (Test mode switched the database); screens built after this read afresh. */
    fun reset() {
        scope.cancel()
        flows.clear()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    }

    /**
     * Tests only: the next reads start afresh, and the old ones are left alone, not cancelled (cancelling them makes
     * Room touch a database the test before already closed).
     */
    @androidx.annotation.VisibleForTesting
    internal fun forget() {
        flows.clear()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    }

    @Suppress("UNCHECKED_CAST")
    fun <T> state(key: String, eager: Boolean, read: () -> Flow<T>): StateFlow<Loaded<T>?> =
        flows.getOrPut(key) {
            val started = if (eager) SharingStarted.Eagerly else SharingStarted.WhileSubscribed(5_000)
            read().map { Loaded(it as Any?) }.stateIn(scope, started, null)
        } as StateFlow<Loaded<T>?>
}

/** Reads [key] local-first; null only before the very first read since the app started. */
@Composable
fun <T> rememberLocal(key: String, eager: Boolean = false, read: () -> Flow<T>): Loaded<T>? {
    val flow = remember(key) { LocalFirst.state(key, eager, read) }
    return flow.collectAsState().value
}

/**
 * A small calm note at the top (handbook Ch 18.5 step 4), shown only if reading takes longer than 0.4 seconds,
 * never a full-screen spinner.
 */
@Composable
fun SlowNote(waiting: Boolean, modifier: Modifier = Modifier, dark: Boolean = false) {
    var late by remember { mutableStateOf(false) }
    LaunchedEffect(waiting) {
        late = false
        if (waiting) {
            delay(400)
            late = true
        }
    }
    AnimatedVisibility(waiting && late, modifier = modifier, enter = fadeIn(tween(200)), exit = fadeOut(tween(200))) {
        Text(
            "Opening Bamboo…",
            style = MaterialTheme.typography.labelMedium,
            color = if (dark) Color(0xFF2B6E53) else Color.White,
            modifier = Modifier.shadow(2.dp, RoundedCornerShape(50), ambientColor = Color.Black.copy(alpha = 0.06f), spotColor = Color.Black.copy(alpha = 0.06f))
                .clip(RoundedCornerShape(50))
                .background(if (dark) Color(0xFFEBF5F0) else Color.White.copy(alpha = 0.18f))
                .padding(horizontal = 14.dp, vertical = 6.dp)
                .testTag("slow-note"),
        )
    }
}

/**
 * A quiet status pill that goes away by itself after 2 seconds (handbook Ch 18.3 step 8), for example
 * "Cancelled · nothing was counted". [onGone] clears it.
 */
@Composable
fun CalmPill(text: String?, onGone: () -> Unit, modifier: Modifier = Modifier) {
    var shown by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(text) {
        if (text != null) {
            shown = text
            delay(2_000)
            onGone()
        }
    }
    AnimatedVisibility(
        text != null, modifier = modifier,
        enter = fadeIn(tween(200)) + slideInVertically(tween(220)) { -it / 2 },
        exit = fadeOut(tween(220)) + slideOutVertically(tween(220)) { -it / 2 },
    ) {
        Text(
            shown.orEmpty(),
            style = MaterialTheme.typography.labelLarge,
            color = Color(0xFF2B6E53),
            modifier = Modifier.shadow(2.dp, RoundedCornerShape(50), ambientColor = Color.Black.copy(alpha = 0.06f), spotColor = Color.Black.copy(alpha = 0.06f))
                .clip(RoundedCornerShape(50)).background(Color(0xFFEBF5F0))
                .padding(horizontal = 16.dp, vertical = 8.dp).testTag("calm-pill"),
        )
    }
}

/** Shrinks a button a little while it is held (0.97, handbook Ch 18.3 step 37). Pass the same [source] to clickable. */
@Composable
fun Modifier.pressScale(source: MutableInteractionSource, pressed: Float = 0.97f): Modifier {
    val down by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (down) pressed else 1f, tween(120), label = "press")
    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * Runs [then] with true each time the page is in front again, and with false when it is no longer seen. A page that lets the
 * page behind it shine through (the explanations before Android's questions) only pauses Bamboo and never hides it, so "seen
 * again" alone is not enough (1 Jan 2027: the first screens stood still after the question about notifications).
 */
@Composable
fun OnSeen(vararg keys: Any?, then: suspend (Boolean) -> Unit) {
    val owner = LocalLifecycleOwner.current
    val now by androidx.compose.runtime.rememberUpdatedState(then)
    androidx.compose.runtime.LaunchedEffect(owner, *keys) {
        owner.lifecycle.currentStateFlow.collectLatest {
            if (it == Lifecycle.State.RESUMED) now(true) else if (!it.isAtLeast(Lifecycle.State.STARTED)) now(false)
        }
    }
}

/** True while the screen is visible; timers that only update the screen stop when Bamboo is in the background. */
@Composable
fun rememberStarted(): Boolean {
    val owner = LocalLifecycleOwner.current
    var started by remember { mutableStateOf(owner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) }
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, _ -> started = owner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    return started
}

/**
 * Small interface sounds from Utho's sound set (handbook Ch 18.3 steps 41, 43, 44): a soft chime when a block
 * starts and a soft drop when it is cancelled. They follow the phone's silent and Do Not Disturb modes.
 */
object UiSounds {
    /** The soft singing bowl (round 3's pick): a low beating pair under a little room. Its level is in the file. */
    fun start(ctx: Context) = play(ctx, R.raw.snd_start_bowl, 1f)
    fun cancel(ctx: Context) = play(ctx, R.raw.snd_drop_close, 0.3f)

    private var pool: android.media.SoundPool? = null
    private var tickId = 0

    /** A very soft click for each mark of a dial (a few ms of filtered noise); the buzz is the view's haptic. */
    fun tick(ctx: Context, volume: Float = 1f) {
        if (runCatching { quiet(ctx) }.getOrDefault(true)) return
        val p = pool ?: android.media.SoundPool.Builder().setMaxStreams(2).setAudioAttributes(
            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
        ).build().also {
            pool = it
            tickId = it.load(ctx.applicationContext, R.raw.tick_soft, 1)
        }
        p.play(tickId, volume, volume, 1, 0, 1f)
    }

    private fun quiet(ctx: Context): Boolean {
        val am = ctx.getSystemService(AudioManager::class.java)
        return am.ringerMode != AudioManager.RINGER_MODE_NORMAL || com.riziuzi.bamboo.phone.Quiet.silent(ctx)
    }

    private fun play(ctx: Context, id: Int, volume: Float) {
        if (runCatching { quiet(ctx) }.getOrDefault(true)) return
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val am = ctx.getSystemService(AudioManager::class.java)
        val mp = runCatching { MediaPlayer.create(ctx.applicationContext, id, attrs, am.generateAudioSessionId()) }.getOrNull() ?: return
        mp.setVolume(volume, volume)
        mp.setOnCompletionListener { it.release() }
        runCatching { mp.start() }.onFailure { mp.release() }
    }
}

/**
 * A bottom sheet drawn inside Bamboo's own screen, not in a separate window, so Back closes one layer at a time
 * (an editor open inside it first, then the sheet; handbook Ch 18.5 step 11). It rises over a soft shade; a tap
 * on the shade or dragging the handle down closes it. [onBack] is what Back does (by default it closes).
 */
/**
 * Round 14 (your note): a sheet that comes down from anywhere on it, not only its handle, with a flick that carries on:
 * let go quickly half way and it still goes all the way, slowing as it arrives; let go slowly and it settles back.
 * A list inside scrolls first; at its top, the rest of the pull brings the sheet down.
 */
@Stable
class SheetDrag internal constructor(private val scope: CoroutineScope, private val minClose: Float, private val onClose: () -> Unit) {
    /** How far the sheet has come down (px). */
    var off by mutableFloatStateOf(0f)
        internal set
    internal var height by mutableFloatStateOf(0f)
    private var glide: Job? = null

    /** 0 open … 1 all the way down. */
    val down: Float get() = (off / height.coerceAtLeast(1f)).coerceIn(0f, 1f)

    fun reset() { glide?.cancel(); off = 0f }

    internal fun by(dy: Float) { glide?.cancel(); off = (off + dy).coerceAtLeast(0f) }

    internal fun settle(v: Float) {
        glide?.cancel()
        val h = height.coerceAtLeast(1f)
        val close = v > -300f && off + Motion.projected(v) > minOf(h * 0.5f, minClose)
        glide = scope.launch {
            animate(off, if (close) h else 0f, initialVelocity = v, animationSpec = Motion.glide()) { x, _ -> off = x.coerceAtLeast(0f) }
            if (close) onClose()
        }
    }

    internal val connection = object : NestedScrollConnection {
        // Once the sheet has come down a little, a scroll back up lifts the sheet before it scrolls the list.
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            if (available.y < 0f && off > 0f) {
                val take = maxOf(available.y, -off)
                by(take)
                return Offset(0f, take)
            }
            return Offset.Zero
        }

        // A list already at its top hands the rest of a pull down to the sheet.
        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            if (available.y > 0f && source == NestedScrollSource.UserInput) {
                by(available.y)
                return Offset(0f, available.y)
            }
            return Offset.Zero
        }

        override suspend fun onPreFling(available: Velocity): Velocity {
            if (off > 0f) { settle(available.y); return available }
            return Velocity.Zero
        }
    }
}

@Composable
fun rememberSheetDrag(onClose: () -> Unit): SheetDrag {
    val close by rememberUpdatedState(onClose)
    val scope = rememberCoroutineScope()
    val minClose = with(LocalDensity.current) { 120.dp.toPx() }
    return remember(scope, minClose) { SheetDrag(scope, minClose) { close() } }
}

/** Moves the sheet with [d] (put it before the sheet's clip and background). */
fun Modifier.sheetFollows(d: SheetDrag): Modifier = onSizeChanged { d.height = it.height.toFloat() }.graphicsLayer { translationY = d.off }

/** Lets the whole sheet be pulled down and flicked (put it after the sheet's background). */
fun Modifier.sheetDrag(d: SheetDrag): Modifier = composed {
    nestedScroll(d.connection).draggable(
        rememberDraggableState { dy -> d.by(dy) },
        Orientation.Vertical,
        onDragStopped = { v -> d.settle(v) },
    )
}

@Composable
fun CalmSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    color: Color = Color(0xFFF7FAF8),
    scrim: Color = Color(0xFF0E2921).copy(alpha = 0.36f),
    onBack: () -> Unit = onDismiss,
    content: @Composable ColumnScope.() -> Unit,
) {
    val dismiss by rememberUpdatedState(onDismiss)
    val sheet = rememberSheetDrag { dismiss() }
    LaunchedEffect(visible) { if (visible) sheet.reset() }
    Box(Modifier.fillMaxSize()) {
        AnimatedVisibility(visible, enter = fadeIn(tween(220)), exit = fadeOut(tween(200))) {
            Box(
                Modifier.fillMaxSize()
                    // The shade lifts as the sheet comes down.
                    .drawBehind { drawRect(scrim, alpha = scrim.alpha * (1f - sheet.down)) }
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { dismiss() }
                    .testTag("sheet-scrim"),
            )
        }
        AnimatedVisibility(
            visible,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically(tween(280, easing = FastOutSlowInEasing)) { it },
            exit = slideOutVertically(tween(220, easing = FastOutLinearInEasing)) { it },
        ) {
            Column(
                Modifier.fillMaxWidth()
                    .sheetFollows(sheet)
                    .shadow(8.dp, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp), ambientColor = Color.Black.copy(alpha = 0.08f), spotColor = Color.Black.copy(alpha = 0.08f))
                    .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(color)
                    .sheetDrag(sheet)
                    // The sheet takes its own taps, so nothing behind it can be pressed through it.
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                    .testTag("sheet"),
            ) {
                Box(Modifier.fillMaxWidth().height(28.dp).testTag("sheet-handle"), contentAlignment = Alignment.Center) {
                    Box(Modifier.width(36.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color(0xFFC9D8D0)))
                }
                content()
            }
        }
        // Composed when the sheet opens, so it is the newest Back handler: the sheet is the top layer.
        if (visible) BackHandler { onBack() }
    }
}
