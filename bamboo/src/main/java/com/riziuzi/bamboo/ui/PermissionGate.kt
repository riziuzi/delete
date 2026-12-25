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
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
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
import kotlinx.coroutines.delay

/** Why the gate is open: before a focus block, before a sleep block, to look at the settings (side panel),
 * or for the blocks that start by themselves (asked before the first one comes, not at it). */
enum class GatePurpose { FOCUS, FOCUS_DESK, SLEEP, REVIEW, PLANNED }

/** One thing Bamboo needs from Android. */
private enum class Need(val title: String, val why: String, val icon: ImageVector, val tag: String) {
    MIC("Microphone", "Hears which subject you studied at each 30-minute check-in. Nothing is recorded or uploaded.", Icons.Rounded.Mic, "need-mic"),
    CAMERA("Camera", "Counts your wake-up push-ups, and checks for your face at the desk. Desk photos stay on this phone for a week; nothing is uploaded.", Icons.Rounded.PhotoCamera, "need-camera"),
    NOTIFICATIONS("Notifications", "Shows the block timer, the check-in and the note before a planned block.", Icons.Rounded.Notifications, "need-notifications"),
    LOCK_SCREEN("Open over the lock screen", "Lets the check-in and the wake-up alarm open by themselves on a locked phone.", Icons.Rounded.Lock, "need-lock-screen"),
    POP_UP("Open by itself", "Lets the check-in open on its own, also over the lock screen. On OnePlus this is 'Display over other apps'.", Icons.Rounded.Layers, "need-pop-up"),
    BATTERY("Unrestricted battery", "Stops the phone's battery saver (strict on OnePlus) from closing Bamboo during a block.", Icons.Rounded.BatteryChargingFull, "need-battery"),
}

private fun has(ctx: Context, n: Need): Boolean = when (n) {
    Need.MIC -> ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    Need.CAMERA -> ctx.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    Need.NOTIFICATIONS -> ctx.getSystemService(NotificationManager::class.java).areNotificationsEnabled()
    Need.LOCK_SCREEN -> if (Build.VERSION.SDK_INT >= 34) ctx.getSystemService(NotificationManager::class.java).canUseFullScreenIntent() else true
    Need.POP_UP -> Settings.canDrawOverlays(ctx)
    Need.BATTERY -> ctx.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(ctx.packageName)
}

/** What must be on before each kind of block can start. The battery card is recommended, never required. */
private fun required(purpose: GatePurpose): Set<Need> = when (purpose) {
    GatePurpose.FOCUS, GatePurpose.PLANNED -> setOf(Need.MIC, Need.NOTIFICATIONS, Need.LOCK_SCREEN, Need.POP_UP)
    GatePurpose.FOCUS_DESK -> setOf(Need.MIC, Need.CAMERA, Need.NOTIFICATIONS, Need.LOCK_SCREEN, Need.POP_UP)
    GatePurpose.SLEEP -> setOf(Need.CAMERA, Need.NOTIFICATIONS, Need.LOCK_SCREEN)
    GatePurpose.REVIEW -> emptySet()
}

/** True when a block of this kind can start without opening the gate. */
fun gateReady(ctx: Context, purpose: GatePurpose): Boolean = required(purpose).all { has(ctx, it) }

/** How many of the permissions are still off. */
fun gateMissing(ctx: Context): Int = Need.entries.count { !has(ctx, it) }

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
    val prefs = remember { ctx.getSharedPreferences("gate", Context.MODE_PRIVATE) }
    var granted by remember { mutableStateOf(Need.entries.filter { has(ctx, it) }.toSet()) }
    var askedLeave by remember { mutableStateOf(false) }
    var lastBack by remember { mutableLongStateOf(0L) }
    val needs = required(purpose)
    val missing = needs - granted
    val ready = purpose != GatePurpose.REVIEW && missing.isEmpty()

    fun refresh() {
        val now = Need.entries.filter { has(ctx, it) }.toSet()
        if ((now - granted).isNotEmpty()) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        granted = now
    }

    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { refresh() }

    // Coming back from Android's settings: flip the switches at once (step 27).
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) { FloatHelper.close(); refresh() } }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }

    // Everything needed is on: show the ready state for a moment, then start the block (step 40).
    LaunchedEffect(ready) {
        if (ready) {
            delay(700)
            onReady()
        }
    }

    fun request(n: Need) {
        if (n in granted) return
        val runtime = when (n) {
            Need.MIC -> Manifest.permission.RECORD_AUDIO
            Need.CAMERA -> Manifest.permission.CAMERA
            Need.NOTIFICATIONS -> if (Build.VERSION.SDK_INT >= 33) Manifest.permission.POST_NOTIFICATIONS else null
            else -> null
        }
        if (runtime != null) {
            // After one "Don't allow", Android stops showing its question: open the app's settings instead.
            val askedBefore = prefs.getBoolean(runtime, false)
            val activity = ctx as? android.app.Activity
            val canAsk = !askedBefore || activity?.shouldShowRequestPermissionRationale(runtime) == true
            prefs.edit().putBoolean(runtime, true).apply()
            if (canAsk) ask.launch(runtime) else FloatHelper.go(ctx, when (n) { Need.MIC -> Trip.MIC; Need.CAMERA -> Trip.CAMERA; else -> Trip.NOTIFICATIONS })
            return
        }
        when (n) {
            Need.NOTIFICATIONS -> FloatHelper.go(ctx, Trip.NOTIFICATIONS)
            Need.LOCK_SCREEN -> FloatHelper.go(ctx, Trip.LOCK_SCREEN)
            Need.POP_UP -> FloatHelper.go(ctx, Trip.POP_UP)
            Need.BATTERY -> open(ctx, Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.fromParts("package", ctx.packageName, null)))
            else -> {}
        }
    }

    fun leave() {
        val now = System.currentTimeMillis()
        if (now - lastBack < 300) return // no stacked dialogs (step 31)
        lastBack = now
        if (purpose == GatePurpose.REVIEW || missing.isEmpty()) onQuit() else askedLeave = true
    }
    BackHandler(enabled = !askedLeave) { leave() }

    val firstMissing = Need.entries.firstOrNull { it in needs && it !in granted } ?: Need.entries.firstOrNull { it !in granted }
    val friends = remember { com.riziuzi.bamboo.web.Choices.friends(ctx) }
    // What is asked for comes first, so that nobody has to look for it; the order stays while the page is open.
    val first = remember { if (purpose == GatePurpose.PLANNED) (needs - granted).toSet() else emptySet() }
    val shown = (if (Build.VERSION.SDK_INT >= 34) Need.entries else Need.entries - Need.LOCK_SCREEN).sortedByDescending { it in first }

    BoxWithConstraints(Modifier.fillMaxSize().background(GateTone.Body).testTag("gate")) {
        val headerHeight = maxHeight * 0.30f
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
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
                    Crossfade(ready, animationSpec = tween(300), label = "medallion") { done ->
                        if (friends) Friend(if (done) Pal.PAN_CHEER else Pal.PAN_LOOK, Modifier.size(150.dp)) else Medallion(done)
                    }
                    Satellite(Icons.Rounded.Mic, -86f, -34f, 3200)
                    Satellite(Icons.Rounded.PhotoCamera, 84f, -36f, 3600)
                    Satellite(Icons.Rounded.Notifications, 112f, 10f, 4000)
                    Satellite(Icons.Rounded.BatteryChargingFull, 82f, 52f, 3400)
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
            Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 24.dp)) {
                Text(
                    when {
                        ready -> "All set"
                        purpose == GatePurpose.FOCUS || purpose == GatePurpose.FOCUS_DESK -> "Before your focus block"
                        purpose == GatePurpose.SLEEP -> "Before you sleep"
                        purpose == GatePurpose.PLANNED -> "Before your planned blocks"
                        else -> "Set up Bamboo"
                    },
                    fontSize = 22.sp, fontWeight = FontWeight.Bold, color = GateTone.Title,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    when (purpose) {
                        GatePurpose.FOCUS -> "Bamboo runs your block by itself, also on a locked phone. Turn these on once; tap a card to open its setting."
                        GatePurpose.FOCUS_DESK -> "Bamboo runs your block by itself, and the desk camera needs the camera. Turn these on once; tap a card to open its setting."
                        GatePurpose.PLANNED -> "Your blocks start by themselves. For the check-in to open and listen by itself too, turn these on once; tap a card to open its setting."
                        GatePurpose.SLEEP -> "Bamboo watches your sleep and wakes you with push-ups. Turn these on once; tap a card to open its setting."
                        GatePurpose.REVIEW -> "What Bamboo can use on this phone. Tap a card that is off to turn it on."
                    },
                    fontSize = 13.5.sp, lineHeight = 19.sp, color = GateTone.Text,
                )
            }
            Spacer(Modifier.height(16.dp))
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                shown.forEach { n ->
                    NeedCard(
                        n, on = n in granted, needed = n in needs, next = n == firstMissing && n !in granted,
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
                    if (ready) (if (purpose == GatePurpose.PLANNED) "Everything is on." else "Starting…") else if (purpose == GatePurpose.PLANNED) "${missing.size} left" else "${missing.size} left before the block can start",
                    fontSize = 13.5.sp, color = GateTone.Text, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().testTag("gate-left"),
                )
                // The desk camera is optional (Ch 18.3 step 10): if only the camera is missing, the block can
                // still start now, without the desk check.
                if (purpose == GatePurpose.FOCUS_DESK && missing == setOf(Need.CAMERA) && onWithoutDesk != null) {
                    Spacer(Modifier.height(10.dp))
                    Box(
                        Modifier.fillMaxWidth().padding(horizontal = 24.dp).height(48.dp).clip(RoundedCornerShape(50))
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onWithoutDesk()
                            }.testTag("gate-without-desk"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("Start without the desk camera", color = GateTone.On, fontSize = 14.5.sp, fontWeight = FontWeight.Medium)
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
                        val names = missing.joinToString(" and ") { it.title.lowercase() }
                        Text(
                            if (purpose == GatePurpose.PLANNED) "Leave with ${missing.joinToString(" and ") { "\"${it.title}\"" }} still off? Your blocks still start, but the check-in can't open by itself. You would have to tap its notification in time."
                            else "Leave without $names? The block won't start, and the rest of Bamboo still works.",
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
                            ) { Text("Quit", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
                        }
                    }
                }
            }
        }
    }
}

/** One permission: icon, title, why it is needed, and a switch that shows whether it is on. */
@Composable
private fun NeedCard(n: Need, on: Boolean, needed: Boolean, next: Boolean, onClick: () -> Unit) {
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
            Text(n.why, fontSize = 12.5.sp, lineHeight = 17.sp, color = GateTone.CardText)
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
