package com.riziuzi.utho.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.riziuzi.utho.camera.DeskCheck
import com.riziuzi.utho.camera.PoseFrameAnalyzer
import com.riziuzi.utho.core.Joint
import com.riziuzi.utho.core.Pt
import com.riziuzi.utho.data.Plan
import com.riziuzi.utho.data.Prefs
import com.riziuzi.utho.data.Store
import com.riziuzi.utho.data.Summaries
import java.time.LocalDate
import java.util.concurrent.Executors

// ---------------------------------------------------------------- Start: face down or on a stand

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StartPlaceScreen(nav: Nav, firstSubject: String?) {
    val ctx = LocalContext.current
    val prefs = remember { Prefs(ctx) }
    val subjects = remember { prefs.subjects.ifEmpty { listOf("General") } }
    val block = remember { Plan.blockAt(Plan.blocks(ctx), System.currentTimeMillis()) }
    var subject by remember { mutableStateOf(firstSubject ?: block?.subject?.takeIf { it in subjects } ?: subjects.first()) }
    var stand by remember { mutableStateOf(true) }
    var askDesk by remember { mutableStateOf(false) }

    ScreenScaffold(title = tr("Start studying", "Padhai shuru"), onBack = { nav.back() }) {
        Muted(
            if (block != null) tr("Subject · your ${block.subject} block runs till ${clockOfMin(ctx, block.endMin)}", "Subject · aapka ${block.subject} block ${clockOfMin(ctx, block.endMin)} tak")
            else tr("Subject", "Subject"),
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            subjects.forEach { s -> OptionTile(s, s == subject, { subject = s }, minHeight = 44.dp, modifier = Modifier.testTag("startSubject-$s")) }
        }
        Text(tr("Where will the phone be?", "Phone kahan rahega?"), fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PlaceCard(
                tr("Face down", "Ulta rakha"), tr("Screen on the desk", "Screen desk par"), !stand,
                Modifier.weight(1f).testTag("placeFaceDown"), faceDown = true,
            ) { stand = false }
            PlaceCard(
                tr("On a stand", "Stand par"), tr("Facing you, desk check on", "Aapki taraf, desk check on"), stand,
                Modifier.weight(1f).testTag("placeStand"), faceDown = false,
            ) { stand = true }
        }
        if (stand) {
            CardBox {
                InfoLine(Icons.Outlined.CameraAlt, tr("A few photos an hour, checked on the phone and deleted at once", "Ghante mein kuch photo, phone par check, turant delete"))
                Divider()
                InfoLine(Icons.Outlined.NotificationsActive, tr("A small notice shows 5 seconds before each photo", "Har photo se 5 second pehle chhota notice"))
                Divider()
                InfoLine(Icons.Outlined.Lock, tr("Lock the phone. The screen stays dark", "Phone lock kar dein. Screen andheri rahegi"))
            }
        } else {
            Muted(tr("Voice check-ins keep the count honest. Lift the phone and use other apps, and that time isn't counted.", "Voice check-in se count sahi rehta hai. Phone uthakar doosre app chalaye to woh time count nahi hoga."))
        }
        if (prefs.planAutoStart && !stand) {
            Muted(tr("Or just put the phone down in your block. Utho starts by itself.", "Ya block mein bas phone neeche rakh dein. Utho apne aap shuru karega."))
        }
        BigButton(
            if (stand) tr("Next · aim the camera", "Aage · camera set karein") else tr("Start · $subject", "Shuru · $subject"),
            {
                if (stand) {
                    if (prefs.deskConsent) nav.go(Route.DeskAim(subject)) else askDesk = true
                } else {
                    beginStudy(ctx, subject)
                    nav.reset(Route.Home())
                    nav.reset(Route.Home())
                }
            },
            Modifier.testTag("placeStart"),
        )
    }
    if (askDesk) DeskConsentDialog(
        onAgree = {
            askDesk = false
            prefs.deskConsent = true
            nav.go(Route.DeskAim(subject))
        },
        onCancel = { askDesk = false },
    )
}

@Composable
private fun InfoLine(icon: ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.heightIn(min = 44.dp)) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Text(text, fontSize = 15.sp, lineHeight = 20.sp)
    }
}

@Composable
private fun PlaceCard(title: String, sub: String, on: Boolean, modifier: Modifier, faceDown: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier.clip(shape).background(if (on) cs.primaryContainer else cs.surface)
            .border(if (on) 2.dp else 1.dp, if (on) cs.primary else cs.outlineVariant, shape)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        val desk = cs.outline
        val phone = if (on) cs.primary else cs.onSurfaceVariant
        Canvas(Modifier.width(110.dp).height(70.dp).semantics { contentDescription = title }) {
            val w = size.width
            val h = size.height
            drawRoundRect(desk, topLeft = Offset(0f, h * 0.84f), size = Size(w, h * 0.12f))
            if (faceDown) {
                drawRoundRect(phone, topLeft = Offset(w * 0.2f, h * 0.68f), size = Size(w * 0.6f, h * 0.14f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(8f))
            } else {
                drawLine(desk, Offset(w * 0.42f, h * 0.84f), Offset(w * 0.56f, h * 0.5f), strokeWidth = 8f, cap = StrokeCap.Round)
                rotate(-12f, pivot = Offset(w * 0.5f, h * 0.45f)) {
                    drawRoundRect(phone, topLeft = Offset(w * 0.38f, h * 0.06f), size = Size(w * 0.26f, h * 0.7f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(8f))
                }
            }
        }
        Text(title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        Text(sub, fontSize = 13.sp, color = cs.onSurfaceVariant, lineHeight = 17.sp)
    }
}

// ---------------------------------------------------------------- Aim the camera

@Composable
fun DeskAimScreen(nav: Nav, subject: String, reaim: Boolean) {
    val ctx = LocalContext.current
    val owner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    LaunchedEffect(Unit) { if (!granted) launcher.launch(Manifest.permission.CAMERA) }
    var points by remember { mutableStateOf<Map<Joint, Pt>>(emptyMap()) }
    var seenAt by remember { mutableLongStateOf(0L) }
    val seen = System.currentTimeMillis() - seenAt < 1500
    val cs = MaterialTheme.colorScheme

    ScreenScaffold(title = tr("Point the camera at you", "Camera apni taraf karein"), onBack = { nav.back() }) {
        Box(
            Modifier.fillMaxWidth().height(380.dp).clip(RoundedCornerShape(20.dp)).background(Color(0xFF2B2D3A)).testTag("deskPreview"),
        ) {
            if (granted) {
                AimCamera(owner) { body, pts ->
                    points = pts
                    val person = body != null && (body.has(Joint.NOSE) && (body.has(Joint.L_SHOULDER) || body.has(Joint.R_SHOULDER)) ||
                        body.has(Joint.L_SHOULDER, Joint.R_SHOULDER))
                    if (person) seenAt = System.currentTimeMillis()
                }
                Canvas(Modifier.fillMaxSize()) {
                    fun bone(a: Joint, b: Joint) {
                        val p1 = points[a] ?: return
                        val p2 = points[b] ?: return
                        drawLine(Color(0xFF8FA0FF), Offset(p1.x, p1.y), Offset(p2.x, p2.y), strokeWidth = 8f, cap = StrokeCap.Round)
                    }
                    (PoseFrameAnalyzer.BODY_BONES + PoseFrameAnalyzer.ARM_BONES).forEach { (a, b) -> bone(a, b) }
                    points.values.forEach { drawCircle(Color.White, radius = 9f, center = Offset(it.x, it.y)) }
                }
            } else {
                Text(
                    tr("Utho needs the camera for desk checks. Allow it to go on.", "Desk check ke liye camera chahiye. Aage badhne ke liye allow karein."),
                    color = Color.White, modifier = Modifier.align(Alignment.Center).padding(24.dp),
                )
            }
            Column(Modifier.align(Alignment.BottomCenter).padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                val st = if (seen) Color(0xFF85D49C) else Color(0xFFF2B36B)
                Row(
                    Modifier.clip(RoundedCornerShape(50)).background(Color(0xCC16181F)).padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(if (seen) Icons.Filled.Check else Icons.Filled.Remove, contentDescription = null, tint = st, modifier = Modifier.size(18.dp))
                    Text(if (seen) tr("Utho can see you", "Utho aapko dekh sakta hai") else tr("Can’t see you yet", "Abhi aap nahi dikh rahe"), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
                Text(tr("Preview only · nothing is saved", "Sirf preview · kuch save nahi"), color = Color(0xFFC9CDF2), fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
            }
        }
        CardBox {
            CheckLine(tr("Head and shoulders in the picture", "Sir aur kandhe picture mein"), seen)
            Divider()
            CheckLine(tr("Phone steady on the stand", "Phone stand par tika hua"), null)
            Divider()
            CheckLine(tr("Some light on your face", "Chehre par thodi roshni"), null)
        }
        Muted(
            tr(
                "Next, the screen goes dark. Utho takes a photo 3 to 4 times an hour, with a notice 5 seconds before.",
                "Phir screen andheri ho jaayegi. Utho ghante mein 3 se 4 photo leta hai, har ek se 5 second pehle notice.",
            ),
        )
        BigButton(
            if (reaim) tr("Done", "Ho gaya") else if (seen) tr("Looks good, start", "Theek hai, shuru karein") else tr("Start anyway", "Phir bhi shuru karein"),
            {
                if (reaim) {
                    nav.back()
                } else {
                    beginStudy(ctx, subject)
                    val s = Store.get(ctx).activeSession()
                    if (s != null && granted) {
                        Store.get(ctx).setSessionSource(s.id, "stand")
                        DeskCheck.start(ctx, s.id)
                    }
                    nav.reset(Route.Home())
                    nav.reset(Route.Home())
                }
            },
            Modifier.testTag("deskStart"),
        )
    }
}

@Composable
private fun CheckLine(text: String, ok: Boolean?) {
    val st = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.heightIn(min = 44.dp)) {
        Box(
            Modifier.size(26.dp).clip(CircleShape).background(if (ok == true) Color(0xFFE4F2E7) else st.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            if (ok == true) Icon(Icons.Filled.Check, contentDescription = tr("Done", "Ho gaya"), tint = Color(0xFF1E6B34), modifier = Modifier.size(16.dp))
            else Box(Modifier.size(8.dp).clip(CircleShape).background(st.onSurfaceVariant))
        }
        Text(text, fontSize = 15.sp)
    }
}

@Composable
private fun AimCamera(owner: androidx.lifecycle.LifecycleOwner, onFrame: (com.riziuzi.utho.core.Body?, Map<Joint, Pt>) -> Unit) {
    val ctx = LocalContext.current
    val latest by rememberUpdatedState(onFrame)
    val controller = remember { LifecycleCameraController(ctx) }
    val previewView = remember { PreviewView(ctx) }
    val executor = remember { Executors.newSingleThreadExecutor() }
    val analyzer = remember { PoseFrameAnalyzer(previewView) { b, p, _ -> latest(b, p) } }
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

// ---------------------------------------------------------------- Desk checks today

@Composable
fun DeskLogScreen(nav: Nav) {
    val ctx = LocalContext.current
    val tick = rememberTick()
    val today = LocalDate.now(Summaries.zone)
    val entries = remember(tick) { DeskCheck.on(ctx, today).filter { it.result != "start" } }
    val active = remember(tick) { Store.get(ctx).activeSession() }
    val on = remember(tick) { DeskCheck.isOn(ctx) }
    val cs = MaterialTheme.colorScheme
    val checks = entries.count { it.result in setOf("yes", "no", "dark") }
    val atDesk = entries.count { it.result == "yes" }

    ScreenScaffold(title = tr("Desk checks today", "Aaj ke desk check"), onBack = { nav.back() }) {
        if (active != null && on) Muted(tr("${active.subject} · phone on the stand", "${active.subject} · phone stand par"))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LogTile("$checks", tr("checks", "check"), Modifier.weight(1f))
            LogTile("$atDesk", tr("at the desk", "desk par"), Modifier.weight(1f))
            LogTile("0", tr("photos kept", "photo rakhi"), Modifier.weight(1f))
        }
        if (entries.isEmpty()) {
            CardBox { Muted(tr("No desk checks today. Start studying with the phone on a stand to use them.", "Aaj koi desk check nahi. Phone stand par rakhkar padhai shuru karein.")) }
        } else {
            CardBox(modifier = Modifier.testTag("deskLog")) {
                entries.forEachIndexed { i, e ->
                    if (i > 0) Divider()
                    val (kind, title, sub) = when (e.result) {
                        "yes" -> Triple("yes", tr("At the desk", "Desk par"), tr("Photo deleted at once", "Photo turant delete"))
                        "no" -> Triple("no", tr("Nobody seen", "Koi nahi dikha"), e.note)
                        "dark" -> Triple("off", tr("Too dark to see", "Bahut andhera"), tr("Timer not changed", "Timer nahi badla"))
                        "back" -> Triple("voice", tr("Back at the desk", "Desk par wapas"), e.note)
                        "off" -> Triple("off", tr("Desk check off", "Desk check band"), e.note)
                        else -> Triple("off", tr("Couldn’t check", "Check nahi ho paya"), e.note)
                    }
                    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(clockOf(ctx, e.timeMs), fontSize = 13.sp, color = cs.onSurfaceVariant, modifier = Modifier.width(62.dp))
                        val (bg, fg, ic) = when (kind) {
                            "yes" -> Triple(Color(0xFFE4F2E7), Color(0xFF1E6B34), Icons.Filled.Check)
                            "no" -> Triple(cs.secondaryContainer, cs.secondary, Icons.Filled.Close)
                            "voice" -> Triple(cs.primaryContainer, cs.primary, Icons.Filled.Check)
                            else -> Triple(cs.surfaceVariant, cs.onSurfaceVariant, Icons.Filled.Remove)
                        }
                        Box(Modifier.size(28.dp).clip(CircleShape).background(bg), contentAlignment = Alignment.Center) {
                            Icon(ic, contentDescription = null, tint = fg, modifier = Modifier.size(16.dp))
                        }
                        Column(Modifier.weight(1f)) {
                            Text(title, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                            if (sub.isNotBlank()) Text(sub, fontSize = 13.sp, color = cs.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        Muted(
            tr(
                "Each check takes one photo, looks for a person on the phone itself, then deletes it. Only “at the desk: yes or no” is kept.",
                "Har check ek photo leta hai, phone par hi dekhta hai ki koi hai ya nahi, phir use delete karta hai. Sirf “desk par: haan ya nahi” rakha jaata hai.",
            ),
        )
        if (active != null && on) {
            SecondButton(tr("Aim the camera again", "Camera phir set karein"), { nav.go(Route.DeskAim(active.subject, reaim = true)) })
        }
    }
}

@Composable
private fun LogTile(value: String, label: String, modifier: Modifier) {
    val cs = MaterialTheme.colorScheme
    Column(
        modifier.clip(RoundedCornerShape(14.dp)).background(cs.surface).border(1.dp, cs.outlineVariant, RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Text(value, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text(label, fontSize = 13.sp, color = cs.onSurfaceVariant)
    }
}

/** On the study screen while desk checks run: the last and next check, and a way to turn them off. */
@Composable
fun DeskCard(nav: Nav, sessionId: Long) {
    val ctx = LocalContext.current
    val tick = rememberTick()
    val on = remember(tick) { Prefs(ctx).deskSessionId == sessionId }
    if (!on) return
    var line by remember { mutableStateOf(DeskCheck.line(ctx, sessionId) ?: "") }
    LaunchedEffect(tick) {
        while (true) {
            line = DeskCheck.line(ctx, sessionId) ?: ""
            kotlinx.coroutines.delay(5_000)
        }
    }
    CardBox(modifier = Modifier.testTag("deskCard")) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(Icons.Outlined.CameraAlt, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text(tr("Desk check on", "Desk check on"), fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            SmallTextButton(tr("Turn off", "Band karein")) {
                DeskCheck.stop(ctx)
                com.riziuzi.utho.data.Changes.bump()
            }
        }
        Muted(line)
        NavRow(tr("Desk checks today", "Aaj ke desk check"), null, { nav.go(Route.DeskLog) })
    }
}
