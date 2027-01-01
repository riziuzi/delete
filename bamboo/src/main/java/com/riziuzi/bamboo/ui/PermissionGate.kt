package com.riziuzi.bamboo.ui

import android.Manifest
import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.riziuzi.bamboo.phone.AskFirst
import com.riziuzi.bamboo.phone.What
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Why the gate is open: before a focus block, before a sleep block, to look at the settings (side panel),
 * or for the blocks that start by themselves (asked before the first one comes, not at it). */
enum class GatePurpose { FOCUS, QUIET, FOCUS_DESK, SLEEP, REVIEW, PLANNED, TEN }

/** One thing Bamboo needs from Android. */
private enum class Need(val title: String, val why: String, val icon: ImageVector, val tag: String) {
    MIC("Microphone", "For voice check-ins. They open and listen by themselves at their time. Bamboo keeps only the text.", Icons.Rounded.Mic, "need-mic"),
    CAMERA("Camera", "Counts your push-ups. Takes the morning photo and the photo at check-ins, if you switch them on. Photos stay on this phone.", Icons.Rounded.PhotoCamera, "need-camera"),
    NOTIFICATIONS("Notifications", "Shows the timer, check-ins and reminders.", Icons.Rounded.Notifications, "need-notifications"),
    LOCK_SCREEN("Open over the lock screen", "Opens the alarm and check-ins on a locked phone.", Icons.Rounded.Lock, "need-lock-screen"),
    POP_UP("Open by itself", "Opens check-ins automatically. Android calls it “Display over other apps”.", Icons.Rounded.Layers, "need-pop-up"),
    DND("Do Not Disturb", "Silences notifications during study blocks and at night. Alarms still ring.", Icons.Rounded.DoNotDisturbOn, "need-dnd"),
    USAGE("App usage access", "Shows Bamboo which app is open, to block it during study blocks and to show what pulls you away.", Icons.Rounded.Block, "need-usage"),
    BATTERY("Unrestricted battery", "Prevents the phone from closing Bamboo during a block.", Icons.Rounded.BatteryChargingFull, "need-battery"),
}

/** The cards that have to do with what is about to start; the review shows all of them. */
private fun cards(ctx: Context, purpose: GatePurpose): List<Need> {
    val kuro = guards(ctx)
    val not = setOf(Need.DND, Need.USAGE).filterNot { it in kuro || purpose == GatePurpose.REVIEW || purpose == GatePurpose.SLEEP } + when (purpose) {
        GatePurpose.QUIET -> setOf(Need.CAMERA, Need.MIC, Need.POP_UP, Need.LOCK_SCREEN) - kuro
        GatePurpose.FOCUS -> setOf(Need.CAMERA)
        GatePurpose.PLANNED -> (if (Need.CAMERA in required(ctx, purpose)) emptySet() else setOf(Need.CAMERA)) + if (com.riziuzi.bamboo.web.Choices.on(ctx, "voicecheck")) emptySet() else setOf(Need.MIC)
        GatePurpose.TEN -> setOf(Need.CAMERA, Need.MIC)
        // At night only the blocked apps need something, and only if they are switched on for the night.
        GatePurpose.SLEEP -> setOf(Need.DND) + (if (com.riziuzi.bamboo.web.Choices.on(ctx, "blocksleep")) emptySet() else setOf(Need.USAGE)) + (if (com.riziuzi.bamboo.morning.Morning.reads(ctx)) emptySet() else setOf(Need.MIC)) + if (Need.CAMERA in required(ctx, purpose)) emptySet() else setOf(Need.CAMERA)
        GatePurpose.FOCUS_DESK, GatePurpose.REVIEW -> emptySet()
    }
    return Need.entries.filter { it !in not && (it != Need.LOCK_SCREEN || Build.VERSION.SDK_INT >= 34) }
}

/** The reason on the card, true for what is about to start. */
private fun why(n: Need, purpose: GatePurpose): String = when {
    n == Need.CAMERA && (purpose == GatePurpose.FOCUS_DESK || purpose == GatePurpose.PLANNED) -> "Takes one photo at each check-in, to show whether you are at your desk. Photos stay on this phone. You can switch this off in Settings."
    n == Need.NOTIFICATIONS && purpose == GatePurpose.SLEEP -> "The alarm runs in a notification. Without it, Android does not open the alarm on a locked phone."
    n == Need.BATTERY && purpose == GatePurpose.SLEEP -> "Prevents the phone from closing Bamboo before the alarm."
    n == Need.USAGE && purpose == GatePurpose.SLEEP -> "Shows Bamboo which app is open, to block it at night."
    n == Need.POP_UP && purpose == GatePurpose.QUIET -> "Covers a blocked app. Android calls it “Display over other apps”."
    n == Need.MIC && purpose == GatePurpose.SLEEP -> "Listens while you read aloud in the morning. Bamboo does not keep the sound."
    n == Need.POP_UP && purpose == GatePurpose.SLEEP -> "Opens the alarm automatically. Android calls it “Display over other apps”."
    else -> n.why
}

private fun has(ctx: Context, n: Need): Boolean = when (n) {
    Need.MIC -> ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    Need.CAMERA -> ctx.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    Need.NOTIFICATIONS -> ctx.getSystemService(NotificationManager::class.java).areNotificationsEnabled()
    Need.LOCK_SCREEN -> if (Build.VERSION.SDK_INT >= 34) ctx.getSystemService(NotificationManager::class.java).canUseFullScreenIntent() else true
    Need.POP_UP -> Settings.canDrawOverlays(ctx)
    Need.DND -> com.riziuzi.bamboo.phone.Quiet.allowed(ctx)
    Need.USAGE -> com.riziuzi.bamboo.phone.AppGuard.allowed(ctx)
    Need.BATTERY -> ctx.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(ctx.packageName)
}

/** What Kuro needs in every study block: to switch on Do Not Disturb, and to see and cover a blocked app. Nothing, where both are off in Settings. */
private fun guards(ctx: Context): Set<Need> = buildSet {
    if (com.riziuzi.bamboo.phone.Quiet.wanted(ctx)) add(Need.DND)
    if (com.riziuzi.bamboo.web.Choices.on(ctx, "block")) { add(Need.USAGE); add(Need.POP_UP) }
}

/** What must be on before each kind of block can start. The battery card is recommended, never required. */
private fun required(ctx: Context, purpose: GatePurpose): Set<Need> = when (purpose) {
    // The caller knows that this block asks with the voice; a planned one does unless that is off in Settings.
    GatePurpose.FOCUS -> setOf(Need.MIC, Need.NOTIFICATIONS, Need.LOCK_SCREEN, Need.POP_UP) + guards(ctx)
    GatePurpose.PLANNED -> asks(ctx) + guards(ctx) + if (com.riziuzi.bamboo.web.Choices.on(ctx, "voicecheck") && com.riziuzi.bamboo.desk.CheckPhoto.wanted(ctx)) setOf(Need.CAMERA) else emptySet()
    // A free block without check-ins shows its timer, and that is all.
    GatePurpose.QUIET -> setOf(Need.NOTIFICATIONS) + guards(ctx)
    GatePurpose.FOCUS_DESK -> setOf(Need.MIC, Need.NOTIFICATIONS, Need.LOCK_SCREEN, Need.POP_UP, Need.CAMERA) + guards(ctx)
    // It asks with two buttons, so it needs no microphone.
    GatePurpose.TEN -> setOf(Need.NOTIFICATIONS, Need.LOCK_SCREEN, Need.POP_UP) + guards(ctx)
    // Without push-ups and without the morning photo, the alarm uses no camera.
    GatePurpose.SLEEP -> if (com.riziuzi.bamboo.sleep.SleepEngine.pushups(ctx) > 0 || com.riziuzi.bamboo.sleep.MorningPhoto.on(ctx)) setOf(Need.CAMERA, Need.NOTIFICATIONS, Need.LOCK_SCREEN)
    else setOf(Need.NOTIFICATIONS, Need.LOCK_SCREEN)
    GatePurpose.REVIEW -> emptySet()
}

/**
 * What a block or an alarm can also do without. Whoever says no here goes on all the same, and is not asked again:
 * check-ins are then typed and opened from their notification, push-ups are counted by touch, and Kuro leaves the phone as it is.
 * Only the alarm needs its notification: without it Android would not open it on a locked phone.
 */
private fun optional(purpose: GatePurpose): Set<Need> = when (purpose) {
    GatePurpose.SLEEP -> setOf(Need.CAMERA)
    GatePurpose.TEN -> setOf(Need.NOTIFICATIONS, Need.LOCK_SCREEN, Need.POP_UP, Need.DND, Need.USAGE)
    GatePurpose.FOCUS, GatePurpose.FOCUS_DESK -> setOf(Need.NOTIFICATIONS, Need.MIC, Need.LOCK_SCREEN, Need.POP_UP, Need.DND, Need.USAGE)
    GatePurpose.PLANNED -> setOf(Need.NOTIFICATIONS, Need.MIC, Need.CAMERA, Need.LOCK_SCREEN, Need.POP_UP, Need.DND, Need.USAGE)
    GatePurpose.QUIET -> setOf(Need.NOTIFICATIONS, Need.POP_UP, Need.DND, Need.USAGE)
    GatePurpose.REVIEW -> emptySet()
}

private const val WITHOUT = "without"

/** How a no is remembered. The camera has two: push-ups by touch, and check-ins without a photo. */
private fun key(n: Need, purpose: GatePurpose) = if (n == Need.CAMERA && purpose != GatePurpose.SLEEP) "PHOTO" else n.name
private fun gatePrefs(ctx: Context) = ctx.getSharedPreferences("gate", Context.MODE_PRIVATE)
private fun without(ctx: Context): Set<String> = gatePrefs(ctx).getStringSet(WITHOUT, emptySet()).orEmpty()

/** A no that was said on a card of Home, kept like a no on the page itself. [needs]: names of [Need]. */
internal fun goWithout(ctx: Context, needs: Set<String>) { gatePrefs(ctx).edit().putStringSet(WITHOUT, without(ctx) + needs).apply() }

/** The student went on without the microphone: check-ins are typed from now on. */
internal fun typesOnly(ctx: Context): Boolean = Need.MIC.name in without(ctx)

/** The student set the alarm without the camera: push-ups are counted by touch, and nobody is asked again at the alarm. */
internal fun touchesOnly(ctx: Context): Boolean = Need.CAMERA.name in without(ctx) && !has(ctx, Need.CAMERA)

/** [required], less what the student decided to do without. */
private fun wanted(ctx: Context, purpose: GatePurpose): Set<Need> {
    val no = without(ctx)
    return required(ctx, purpose).filterNot { it in optional(purpose) && key(it, purpose) in no && !has(ctx, it) }.toSet()
}

/** What is different without [missing], in one line under the button. */
private fun instead(missing: Set<Need>, purpose: GatePurpose): String = listOfNotNull(
    "You won’t see the timer outside Bamboo.".takeIf { Need.NOTIFICATIONS in missing },
    "You type your check-ins.".takeIf { Need.MIC in missing },
    "Check-ins work without a photo.".takeIf { Need.CAMERA in missing && purpose != GatePurpose.SLEEP },
    "You count your push-ups by touching the screen.".takeIf { Need.CAMERA in missing && purpose == GatePurpose.SLEEP },
    (if (Need.NOTIFICATIONS in missing) "You open check-ins in Bamboo." else "You open check-ins from the notification.").takeIf { (Need.POP_UP in missing && purpose != GatePurpose.QUIET) || Need.LOCK_SCREEN in missing },
    "Apps are not blocked.".takeIf { Need.USAGE in missing || (Need.POP_UP in missing && purpose == GatePurpose.QUIET) },
    "Notifications are not silenced.".takeIf { Need.DND in missing },
).joinToString(" ")

private fun names(missing: Set<Need>, purpose: GatePurpose): String = missing.sorted().map { if (it == Need.USAGE || (it == Need.POP_UP && purpose == GatePurpose.QUIET)) "app blocking" else if (it == Need.POP_UP || it == Need.LOCK_SCREEN) "automatic check-ins" else if (it == Need.DND) it.title else it.title.lowercase() }.distinct().let { l ->
    if (l.size < 2) l.joinToString("") else l.dropLast(1).joinToString(", ") + " and " + l.last()
}

/** What the voice check-in needs; with it switched off on Home, nothing has to listen or to open by itself. */
private fun asks(ctx: Context): Set<Need> =
    if (com.riziuzi.bamboo.web.Choices.on(ctx, "voicecheck")) setOf(Need.MIC, Need.NOTIFICATIONS, Need.LOCK_SCREEN, Need.POP_UP) else setOf(Need.NOTIFICATIONS)

/** True when a block of this kind can start without opening the gate. */
fun gateReady(ctx: Context, purpose: GatePurpose): Boolean = wanted(ctx, purpose).all { has(ctx, it) }

/** How many of the permissions are still off. */
fun gateMissing(ctx: Context): Int = Need.entries.count { !has(ctx, it) }

/** The line above the button once only recommended items are left. */
internal fun recommended(open: List<String>): String = if (open.size == 1) "Recommended: ${open[0].replaceFirstChar { it.lowercase() }}" else "${open.size} more are recommended"

/** What lies under the clock on the page of permissions: its green picture, or, scrolled down, the light page. */
internal object GateBar { var green by mutableStateOf(true) }

private object GateTone {
    val HeaderTop get() = dayNight(Color(0xFF1F6A57), Color(0xFF0E2A24))
    val HeaderBottom get() = dayNight(Color(0xFF2A8268), Color(0xFF123A30))
    val Glow get() = dayNight(Color(0xFF389B7C), Color(0xFF1F5A48))
    val Body get() = dayNight(Color(0xFFF7FAF8), Color(0xFF000000))
    val Card get() = dayNight(Color.White, Color(0xFF101614))
    val CardLine get() = dayNight(Color(0xFFE6ECE8), Color(0xFF1E2A26))
    val Title get() = dayNight(Color(0xFF1E2623), Color(0xFFEDF3F0))
    val Text get() = dayNight(Color(0xFF5A6661), Color(0xFF9DABA5))
    val CardTitle get() = dayNight(Color(0xFF1F2724), Color(0xFFE4ECE8))
    val CardText get() = dayNight(Color(0xFF6D7974), Color(0xFF8E9C96))
    val On = Color(0xFF34B082)
    val Off get() = dayNight(Color(0xFFD4DBD7), Color(0xFF2E3935))
    val Satellite = Color(0xFF3F8E75)
    val SatelliteRing = Color(0xFF8CC7B0)
    val Close = Color(0xFF133D32).copy(alpha = 0.65f)
    val ModalText get() = dayNight(Color(0xFF4A534F), Color(0xFFD5DDD9))
    val Quit = Color(0xFF72BD39)
    val Cancel get() = dayNight(Color(0xFFE3E6E5), Color(0xFF26302C))
}

private fun appSettings(ctx: Context) = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", ctx.packageName, null))

/** Opens [primary], or the app's own settings page if this phone has no such screen (Ch 18.2 step 49). */
private fun open(ctx: Context, primary: Intent) {
    try {
        ctx.startActivity(primary.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
        runCatching { ctx.startActivity(appSettings(ctx).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    } catch (_: SecurityException) {
        runCatching { ctx.startActivity(appSettings(ctx).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
}

/**
 * The permission gate (handbook Ch 18.2): the sprout inside a protective dome with what it needs around it, and
 * one card per permission. Tapping a card asks Android (or opens the right settings page); every switch is
 * checked again when you come back. Before a block, it starts the block by itself once all needed ones are on.
 * Closing it with something missing asks first; quitting never blocks the rest of the app.
 */
@Composable
fun PermissionGate(purpose: GatePurpose, onReady: () -> Unit, onQuit: () -> Unit, onWithoutDesk: (() -> Unit)? = null) {
    val ctx = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val prefs = remember { gatePrefs(ctx) }
    val scroll = rememberScrollState()
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var granted by remember { mutableStateOf(Need.entries.filter { has(ctx, it) }.toSet()) }
    var askedLeave by remember { mutableStateOf(false) }
    var lastBack by remember { mutableLongStateOf(0L) }
    val needs = remember(purpose) { wanted(ctx, purpose) }
    val missing = needs - granted
    val shown = remember(purpose) { val first = needs - granted; cards(ctx, purpose).sortedByDescending { it in first } }
    // What is needed is on: the block can start. Everything on the page is on: the page goes on by itself.
    val ready = purpose != GatePurpose.REVIEW && missing.isEmpty()
    val open = shown.filterNot { it in granted }
    val complete = ready && open.isEmpty()
    val wasComplete = remember { complete }

    fun refresh() {
        val now = Need.entries.filter { has(ctx, it) }.toSet()
        if ((now - granted).isNotEmpty()) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        granted = now
        // Allowed after all: if it is switched off again one day, Bamboo may ask again.
        val no = without(ctx)
        val got = now.map { it.name }.toSet() + if (Need.CAMERA in now) setOf("PHOTO") else emptySet()
        if (no.any { it in got }) prefs.edit().putStringSet(WITHOUT, no - got).apply()
        // After a "no", the button that goes on without it comes into view.
        if (AskFirst.refused != null) { AskFirst.refused = null; scope.launch { delay(150); scroll.animateScrollTo(scroll.maxValue) } }
    }

    // Coming back from Android's settings: flip the switches at once (step 27).
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) refresh() }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }

    // Every item is on: show it for a moment, then start the block (step 40). While one is still off, even one that is
    // only recommended (the battery), the page stays until the student allows it or presses the button.
    LaunchedEffect(complete) {
        if (complete && !wasComplete) {
            delay(700)
            onReady()
        }
    }

    fun request(n: Need) {
        if (n in granted) return
        // What it is for stands on a page of its own, and Android asks only after "Agree" there.
        AskFirst.go(ctx, when (n) {
            Need.MIC -> What.MIC
            Need.CAMERA -> if (purpose == GatePurpose.FOCUS_DESK || purpose == GatePurpose.PLANNED) What.PHOTO else What.CAMERA
            Need.NOTIFICATIONS -> What.NOTIFICATIONS
            Need.LOCK_SCREEN -> What.LOCK_SCREEN
            Need.POP_UP -> What.POP_UP
            Need.DND -> What.DND
            Need.USAGE -> What.USAGE
            Need.BATTERY -> return com.riziuzi.bamboo.sleep.AlarmGuard.askBattery(ctx).let { }
        })
    }

    fun leave() {
        val now = System.currentTimeMillis()
        if (now - lastBack < 300) return // no stacked dialogs (step 31)
        lastBack = now
        if (purpose == GatePurpose.REVIEW || missing.isEmpty()) onQuit() else askedLeave = true
    }
    BackHandler(enabled = !askedLeave) { leave() }

    val firstMissing = Need.entries.firstOrNull { it in needs && it !in granted && it !in optional(purpose) }
        ?: Need.entries.firstOrNull { it in needs && it !in granted } ?: Need.entries.firstOrNull { it !in granted }
    val friends = remember { com.riziuzi.bamboo.web.Choices.friends(ctx) }
    // Everything that is left can be done without: a button offers to go on. The photo at check-ins has its own way out.
    val free = optional(purpose) + if (purpose == GatePurpose.FOCUS_DESK && onWithoutDesk != null) setOf(Need.CAMERA) else emptySet()
    val canSkip = missing.isNotEmpty() && free.containsAll(missing)

    BoxWithConstraints(Modifier.fillMaxSize().background(GateTone.Body).testTag("gate")) {
        val headerHeight = maxHeight * 0.25f // the way on without a permission stays in view below the cards
        val underClock = with(LocalDensity.current) { headerHeight.toPx() } - WindowInsets.statusBars.getTop(LocalDensity.current)
        LaunchedEffect(underClock) { snapshotFlow { scroll.value < underClock }.collect { GateBar.green = it } }
        Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
            // Header: emerald backdrop, the sprout medallion and four floating badges.
            Box(
                Modifier.fillMaxWidth().height(headerHeight)
                    .background(Brush.verticalGradient(listOf(GateTone.HeaderTop, GateTone.HeaderBottom))),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    drawCircle(
                        Brush.radialGradient(listOf(GateTone.Glow.copy(alpha = 0.35f), Color.Transparent), center = center.copy(y = center.y + 12.dp.toPx()), radius = 130.dp.toPx()),
                        radius = 130.dp.toPx(), center = center.copy(y = center.y + 12.dp.toPx()),
                    )
                }
                Box(Modifier.statusBarsPadding().padding(top = 18.dp), contentAlignment = Alignment.Center) {
                    Crossfade(complete, animationSpec = tween(300), label = "medallion") { done ->
                        if (friends) Friend(if (done) Pal.PAN_CHEER else Pal.PAN_LOOK, Modifier.size(150.dp)) else Medallion(done)
                    }
                    // Around Pan only what this page asks for.
                    val at = listOf(-86f to -34f, 84f to -36f, 112f to 10f, 82f to 52f, -112f to 16f, -84f to 56f)
                    shown.take(at.size).forEachIndexed { i, n -> Satellite(n.icon, at[i].first, at[i].second, 3200 + i * 160) }
                }
                Box(
                    Modifier.align(Alignment.TopStart).statusBarsPadding().padding(8.dp).size(48.dp).clip(CircleShape)
                        .clickable { leave() }.semantics { contentDescription = "Close" }.testTag("gate-close"),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(Modifier.size(32.dp).clip(CircleShape).background(GateTone.Close), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Close, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                    }
                }
            }
            Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 18.dp)) {
                Text(
                    when {
                        complete -> "All set"
                        purpose == GatePurpose.FOCUS || purpose == GatePurpose.QUIET || purpose == GatePurpose.FOCUS_DESK || purpose == GatePurpose.TEN -> "Before your focus block"
                        purpose == GatePurpose.SLEEP -> "Before your alarm"
                        purpose == GatePurpose.PLANNED -> "Before your planned blocks"
                        else -> "Set up Bamboo"
                    },
                    fontSize = 22.sp, fontWeight = FontWeight.Bold, color = GateTone.Title,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    when (purpose) {
                        GatePurpose.TEN -> "Needed for the question after 10 minutes. Tap an item to allow it."
                        GatePurpose.QUIET -> if (Need.USAGE in needs || Need.DND in needs) "Needed for the timer, app blocking and Do Not Disturb. Tap an item to allow it." else "Needed to show the timer. Tap an item to allow it."
                        GatePurpose.FOCUS -> "Needed for the check-ins of your block. Tap an item to allow it."
                        GatePurpose.FOCUS_DESK -> "Needed for your check-ins and their photo. Tap an item to allow it."
                        GatePurpose.PLANNED -> "Needed for automatic check-ins. Tap an item to allow it."
                        GatePurpose.SLEEP -> "Needed for the alarm and the push-ups. Tap an item to allow it."
                        GatePurpose.REVIEW -> "Tap an item to allow it."
                    },
                    fontSize = 13.5.sp, lineHeight = 19.sp, color = GateTone.Text,
                )
            }
            Spacer(Modifier.height(16.dp))
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                shown.forEach { n ->
                    NeedCard(
                        n, on = n in granted, needed = n in needs && n !in free, next = n == firstMissing && n !in granted,
                        why = why(n, purpose),
                    ) { request(n) }
                }
            }
            Spacer(Modifier.height(20.dp))
            if (purpose == GatePurpose.REVIEW) {
                Box(
                    Modifier.padding(horizontal = 24.dp).fillMaxWidth().height(50.dp).clip(RoundedCornerShape(50))
                        .background(GateTone.On).clickable { onQuit() }.testTag("gate-done"),
                    contentAlignment = Alignment.Center,
                ) { Text("Done", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Medium) }
            } else {
                Text(
                    when {
                        complete -> if (purpose == GatePurpose.PLANNED || wasComplete) "All permissions allowed" else "Starting…"
                        ready -> recommended(open.map { it.title })
                        canSkip -> instead(missing, purpose).ifEmpty { "${missing.size} left" }
                        else -> "${missing.count { it !in free }} still needed"
                    },
                    fontSize = 13.5.sp, color = GateTone.Text, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).testTag("gate-left"),
                )
                if (ready && (!complete || wasComplete)) {
                    Spacer(Modifier.height(10.dp))
                    GateButton(if (purpose == GatePurpose.PLANNED) "Continue" else "Start") {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onReady()
                    }
                }
                // The photo is optional (Ch 18.3 step 10), and so are the voice, the notification and the pages that open
                // by themselves: whatever is missing from these, the block can still start now.
                if (canSkip) {
                    Spacer(Modifier.height(10.dp))
                    Box(
                        Modifier.fillMaxWidth().padding(horizontal = 24.dp).height(48.dp).clip(RoundedCornerShape(50))
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                val no = missing.intersect(optional(purpose))
                                if (no.isNotEmpty()) prefs.edit().putStringSet(WITHOUT, without(ctx) + no.map { key(it, purpose) }).apply()
                                if (purpose == GatePurpose.FOCUS_DESK && Need.CAMERA in missing) onWithoutDesk?.invoke() else onReady()
                            }.testTag("gate-without"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("${if (purpose == GatePurpose.PLANNED) "Continue" else "Start"} without ${names(missing, purpose)}", color = GateTone.On, fontSize = 14.5.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
            Spacer(Modifier.navigationBarsPadding())
        }

        // "Leave setup?" (Ch 18.2 steps 9, 17, 18, 24).
        AnimatedVisibility(askedLeave, enter = fadeIn(tween(180)), exit = fadeOut(tween(150))) {
            Box(
                Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { askedLeave = false },
                contentAlignment = Alignment.Center,
            ) {
                AnimatedVisibility(askedLeave, enter = scaleIn(initialScale = 0.92f) + fadeIn(tween(200)), exit = scaleOut(targetScale = 0.94f) + fadeOut(tween(150))) {
                    Column(
                        Modifier.fillMaxWidth(0.82f).widthIn(max = 320.dp).shadow(12.dp, RoundedCornerShape(16.dp))
                            .clip(RoundedCornerShape(16.dp)).background(GateTone.Card)
                            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                            .padding(horizontal = 20.dp, vertical = 24.dp).testTag("gate-leave"),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            when (purpose) {
                                GatePurpose.PLANNED -> "Leave without ${names(missing, purpose)}? Your blocks start all the same. ${instead(missing, purpose)}"
                                GatePurpose.SLEEP -> "Leave this page? The alarm is not set yet."
                                else -> "Leave this page? The block has not started yet."
                            },
                            fontSize = 14.sp, lineHeight = 20.sp, color = GateTone.ModalText, textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(20.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Box(
                                Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(8.dp)).background(GateTone.Cancel)
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        askedLeave = false
                                    }.testTag("gate-cancel"),
                                contentAlignment = Alignment.Center,
                            ) { Text("Cancel", color = GateTone.ModalText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
                            Box(
                                Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(8.dp)).background(GateTone.Quit)
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        askedLeave = false
                                        onQuit()
                                    }.testTag("gate-quit"),
                                contentAlignment = Alignment.Center,
                            ) { Text("Leave", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
                        }
                    }
                }
            }
        }
    }
}

/** The button that starts the block, or goes on, once everything that is needed is on. */
@Composable
private fun GateButton(words: String, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().padding(horizontal = 24.dp).height(52.dp).clip(RoundedCornerShape(50)).background(GateTone.On)
            .clickable(role = Role.Button, onClick = onClick).testTag("gate-go"),
        contentAlignment = Alignment.Center,
    ) { Text(words, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
}

/** One permission: icon, title, why it is needed, and a switch that shows whether it is on. */
@Composable
private fun NeedCard(n: Need, on: Boolean, needed: Boolean, next: Boolean, why: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 72.dp).wrapContentHeight()
            .shadow(3.dp, RoundedCornerShape(12.dp), ambientColor = Color.Black.copy(alpha = 0.05f), spotColor = Color.Black.copy(alpha = 0.05f))
            .clip(RoundedCornerShape(12.dp)).background(GateTone.Card)
            .border(if (next) 1.5.dp else 1.dp, if (next) GateTone.On else GateTone.CardLine, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .semantics(mergeDescendants = true) {
                role = Role.Switch
                stateDescription = if (on) "On" else "Off"
            }
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag(n.tag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(n.title, fontSize = 14.5.sp, fontWeight = FontWeight.Medium, color = GateTone.CardTitle)
                if (needed && !on) {
                    Spacer(Modifier.size(8.dp))
                    Text(
                        "Needed", fontSize = 11.sp, color = GateTone.On, fontWeight = FontWeight.Medium,
                        modifier = Modifier.clip(RoundedCornerShape(50)).background(GateTone.On.copy(alpha = 0.1f)).padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
            }
            Spacer(Modifier.height(2.dp))
            Text(why, fontSize = 12.5.sp, lineHeight = 17.sp, color = GateTone.CardText)
        }
        Switch(
            checked = on, onCheckedChange = { if (!on) onClick() },
            colors = SwitchDefaults.colors(
                checkedTrackColor = GateTone.On, checkedThumbColor = Color.White, checkedBorderColor = GateTone.On,
                uncheckedTrackColor = GateTone.Off, uncheckedThumbColor = Color.White, uncheckedBorderColor = GateTone.Off,
            ),
        )
    }
}

/** The sprout in its dome: cream rings, a soil mound and two leaves; a check once everything is on. */
@Composable
private fun Medallion(done: Boolean) {
    val sway by breathe(-1f, 1f, 4200, "gate-sway")
    Canvas(Modifier.size(120.dp)) {
        val c = center
        val r = 54.dp.toPx()
        drawCircle(Color(0xFFE8E3B8).copy(alpha = 0.35f), radius = r + 6.dp.toPx(), center = c)
        drawCircle(Color(0xFFF5F7DC), radius = r, center = c)
        drawCircle(Color(0xFFE8E3B8), radius = r, center = c, style = Stroke(2.dp.toPx()))
        if (done) {
            val p = Path().apply {
                moveTo(c.x - r * 0.38f, c.y + r * 0.02f)
                lineTo(c.x - r * 0.08f, c.y + r * 0.3f)
                lineTo(c.x + r * 0.42f, c.y - r * 0.28f)
            }
            drawPath(p, GateTone.On, style = Stroke(7.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
            return@Canvas
        }
        // Soil dome.
        val soil = Path().apply {
            moveTo(c.x - r * 0.62f, c.y + r * 0.42f)
            quadraticTo(c.x, c.y + r * 0.02f, c.x + r * 0.62f, c.y + r * 0.42f)
            close()
        }
        drawPath(soil, Color(0xFF73553E))
        // Stem and two leaves, gently swaying.
        rotate(sway, pivot = Offset(c.x, c.y + r * 0.2f)) {
            drawLine(Color(0xFF5CA332), Offset(c.x, c.y + r * 0.2f), Offset(c.x, c.y - r * 0.32f), strokeWidth = 4.dp.toPx())
            val left = Path().apply {
                moveTo(c.x, c.y - r * 0.18f)
                quadraticTo(c.x - r * 0.52f, c.y - r * 0.5f, c.x - r * 0.12f, c.y - r * 0.62f)
                quadraticTo(c.x - r * 0.06f, c.y - r * 0.36f, c.x, c.y - r * 0.18f)
            }
            drawPath(left, Color(0xFF75BD43))
            val right = Path().apply {
                moveTo(c.x, c.y - r * 0.3f)
                quadraticTo(c.x + r * 0.5f, c.y - r * 0.68f, c.x + r * 0.16f, c.y - r * 0.78f)
                quadraticTo(c.x + r * 0.04f, c.y - r * 0.52f, c.x, c.y - r * 0.3f)
            }
            drawPath(right, Color(0xFF5CA332))
        }
    }
}

/** One floating badge around the medallion (Ch 18.2 steps 4, 12, 26). */
@Composable
private fun Satellite(icon: ImageVector, x: Float, y: Float, period: Int) {
    val float by breathe(-2.5f, 2.5f, period, "sat-$period")
    Box(
        Modifier.offset(x.dp, y.dp).graphicsLayer { translationY = float * density }
            .shadow(2.dp, CircleShape, ambientColor = Color(0xFF124737).copy(alpha = 0.22f), spotColor = Color(0xFF124737).copy(alpha = 0.22f))
            .size(40.dp).clip(CircleShape).background(GateTone.Satellite).border(1.5.dp, GateTone.SatelliteRing, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
    }
}

@androidx.compose.ui.tooling.preview.Preview
@Composable
private fun GateButtonPreview() {
    Column(Modifier.background(GateTone.Body).padding(vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(recommended(listOf("Unrestricted battery")), fontSize = 13.5.sp, color = GateTone.Text, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        GateButton("Continue") {}
    }
}

@androidx.compose.ui.tooling.preview.Preview
@Composable
private fun NeedCardPreview() {
    Column(Modifier.background(GateTone.Body).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        NeedCard(Need.NOTIFICATIONS, on = false, needed = true, next = true, why = why(Need.NOTIFICATIONS, GatePurpose.SLEEP)) {}
        NeedCard(Need.CAMERA, on = true, needed = false, next = false, why = why(Need.CAMERA, GatePurpose.SLEEP)) {}
    }
}
