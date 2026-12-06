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
import androidx.compose.ui.semantics.selected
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

    val c = LocalUtho.current
    fun start() {
        if (stand) {
            if (prefs.deskConsent) nav.go(Route.DeskAim(subject)) else askDesk = true
        } else {
            beginStudy(ctx, subject)
            nav.reset(Route.Home())
        }
    }
    ScreenScaffold(
        title = tr("Start studying", "Padhai shuru"), onBack = { nav.back() }, close = true,
        bottom = {
            Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 24.dp, top = 8.dp)) {
                BigButton(
                    if (stand) tr("Next · aim the camera", "Aage · camera set karein") else tr("Start · $subject", "Shuru · $subject"),
                    { start() }, Modifier.testTag("placeStart"), pill = true, icon = UIcons.play,
                )
            }
        },
    ) {
        UCardLabel(
            if (block != null && block.subject.isNotBlank()) tr("Subject · your ${block.subject} block runs till ${clockOfMin(ctx, block.endMin)}", "Subject · aapka ${block.subject} block ${clockOfMin(ctx, block.endMin)} tak")
            else tr("Subject", "Subject"),
        )
        FlowRow(Modifier.padding(horizontal = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            subjects.forEach { s -> UChip(s, s == subject, { subject = s }, Modifier.testTag("startSubject-$s")) }
        }
        UCardLabel(tr("Where will the phone be?", "Phone kahan rahega?"))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PlaceCard(
                tr("Face down", "Ulta rakha"), tr("Screen on the desk", "Screen desk par"), !stand,
                Modifier.weight(1f).testTag("placeFaceDown"), faceDown = true,
            ) { stand = false }
            PlaceCard(
                tr("On a stand", "Stand par"), tr("Facing you, desk check on", "Aapki taraf, desk check on"), stand,
                Modifier.weight(1f).testTag("placeStand"), faceDown = false,
            ) { stand = true }
        }
        UGroup {
            if (stand) {
                DeskInfo(UIcons.camera, tr("A few photos an hour, checked on the phone and deleted at once", "Ghante mein kuch photo, phone par check, turant delete"), first = true)
                DeskInfo(UIcons.bell, tr("A small notice shows 5 seconds before each photo", "Har photo se 5 second pehle chhota notice"))
                DeskInfo(UIcons.lock, tr("Lock the phone. The screen stays dark", "Phone lock kar dein. Screen andheri rahegi"))
            } else {
                DeskInfo(UIcons.bell, tr("Check-ins still come every ${com.riziuzi.utho.core.JournalWriter.span(prefs.checkInSec, LocalLang.current)}", "Check-in har ${com.riziuzi.utho.core.JournalWriter.span(prefs.checkInSec, LocalLang.current)} aate rahenge"), first = true)
                DeskInfo(UIcons.pause, tr("Using other apps for a minute or more isn't counted", "Doosre apps ek minute se zyada chalaye to count nahi"))
            }
        }
        if (prefs.planAutoStart) {
            Text(
                tr("Or just put the phone down in your block. Utho starts by itself.", "Ya block mein bas phone neeche rakh dein. Utho apne aap shuru karega."),
                fontSize = 14.sp, lineHeight = 20.sp, color = c.muted, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.fillMaxWidth(),
            )
        }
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
private fun DeskInfo(icon: ImageVector, text: String, first: Boolean = false) {
    val c = LocalUtho.current
    Column {
        if (!first) Divider()
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            UIconTile(icon)
            Text(text, fontSize = 15.sp, lineHeight = 20.sp, color = c.ink)
        }
    }
}

@Composable
private fun PlaceCard(title: String, sub: String, on: Boolean, modifier: Modifier, faceDown: Boolean, onClick: () -> Unit) {
    val c = LocalUtho.current
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier.clip(shape).background(c.surf)
            .border(if (on) 2.dp else 1.dp, if (on) c.afill else c.out, shape)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics { selected = on }
            .padding(horizontal = 10.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val drawing = remember(c, faceDown) { if (faceDown) UDrawings.faceDownPhone(c) else UDrawings.standPhone(c) }
        androidx.compose.foundation.Image(androidx.compose.ui.graphics.vector.rememberVectorPainter(drawing), contentDescription = title, modifier = Modifier.size(120.dp, 84.dp))
        Text(title, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = c.ink)
        Text(sub, fontSize = 13.sp, lineHeight = 17.sp, color = c.muted, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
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

    val c = LocalUtho.current
    ScreenScaffold(
        title = tr("Point the camera at you", "Camera apni taraf karein"), onBack = { nav.back() }, close = true,
        bottom = {
            Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 24.dp, top = 8.dp)) {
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
                        }
                    },
                    Modifier.testTag("deskStart"), pill = true,
                )
            }
        },
    ) {
        Box(
            Modifier.fillMaxWidth().height(400.dp).clip(RoundedCornerShape(24.dp)).background(Color(0xFF2B2D3A)).testTag("deskPreview"),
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
                    points.values.forEach {
                        drawCircle(Color(0xFF8FA0FF), radius = 12f, center = Offset(it.x, it.y))
                        drawCircle(Color.White, radius = 8f, center = Offset(it.x, it.y))
                    }
                }
            } else {
                Text(
                    tr("Utho needs the camera for desk checks. Allow it to go on.", "Desk check ke liye camera chahiye. Aage badhne ke liye allow karein."),
                    color = Color.White, modifier = Modifier.align(Alignment.Center).padding(24.dp),
                )
            }
            Row(
                Modifier.align(Alignment.TopStart).padding(12.dp).height(30.dp).clip(RoundedCornerShape(15.dp)).background(if (seen) c.okcont else c.seccont).padding(start = 8.dp, end = 12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(if (seen) UIcons.check else UIcons.minus, contentDescription = null, tint = if (seen) c.oktext else c.sectext, modifier = Modifier.size(18.dp))
                Text(if (seen) tr("Utho can see you", "Utho aapko dekh sakta hai") else tr("Can’t see you yet", "Abhi aap nahi dikh rahe"), color = if (seen) c.oktext else c.sectext, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
            Box(
                Modifier.align(Alignment.BottomStart).padding(12.dp).height(26.dp).clip(RoundedCornerShape(13.dp)).background(Color(0x99000000)).padding(horizontal = 10.dp),
                contentAlignment = Alignment.Center,
            ) { Text(tr("Preview only · nothing is saved", "Sirf preview · kuch save nahi"), color = Color.White, fontSize = 13.sp) }
        }
        UGroup {
            CheckLine(tr("Head and shoulders in the picture", "Sir aur kandhe picture mein"), seen, first = true)
            CheckLine(tr("Phone steady on the stand", "Phone stand par tika hua"), null)
            CheckLine(tr("Some light on your face", "Chehre par thodi roshni"), null)
        }
        BodyText(
            tr(
                "Next, the screen goes dark. Utho takes a photo 3 to 4 times an hour, with a notice 5 seconds before.",
                "Phir screen andheri ho jaayegi. Utho ghante mein 3 se 4 photo leta hai, har ek se 5 second pehle notice.",
            ),
            Modifier.padding(horizontal = 4.dp),
        )
    }
}

@Composable
private fun CheckLine(text: String, ok: Boolean?, first: Boolean = false) {
    val c = LocalUtho.current
    Column {
        if (!first) Divider()
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(28.dp).clip(CircleShape).background(if (ok == true) c.okcont else c.n2), contentAlignment = Alignment.Center) {
                if (ok == true) Icon(UIcons.check, contentDescription = tr("Done", "Ho gaya"), tint = c.oktext, modifier = Modifier.size(18.dp))
                else Box(Modifier.size(8.dp).clip(CircleShape).background(c.muted))
            }
            Text(text, fontSize = 15.sp, color = c.ink)
        }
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

    val c = LocalUtho.current
    ScreenScaffold(
        title = tr("Desk checks today", "Aaj ke desk check"), onBack = { nav.back() },
        sub = if (active != null && on) tr("${active.subject} · phone on the stand", "${active.subject} · phone stand par") else null,
        bottom = if (active != null && on) ({
            Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 24.dp, top = 8.dp)) {
                SecondButton(tr("Aim the camera again", "Camera phir set karein"), { nav.go(Route.DeskAim(active.subject, reaim = true)) }, pill = true, accentText = true, height = 52.dp)
            }
        }) else null,
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LogTile("$checks", tr("checks", "check"), Modifier.weight(1f))
            LogTile("$atDesk", tr("at the desk", "desk par"), Modifier.weight(1f))
            LogTile("0", tr("photos kept", "photo rakhi"), Modifier.weight(1f))
        }
        if (entries.isEmpty()) {
            CardBox { Muted(tr("No desk checks today. Start studying with the phone on a stand to use them.", "Aaj koi desk check nahi. Phone stand par rakhkar padhai shuru karein.")) }
        } else {
            UGroup(modifier = Modifier.testTag("deskLog")) {
                entries.forEachIndexed { i, e ->
                    val (kind, title, sub) = when (e.result) {
                        "yes" -> Triple("yes", tr("At the desk", "Desk par"), tr("Photo deleted at once", "Photo turant delete"))
                        "no" -> Triple("no", tr("Nobody seen", "Koi nahi dikha"), e.note)
                        "dark" -> Triple("off", tr("Too dark to see", "Bahut andhera"), tr("Timer not changed", "Timer nahi badla"))
                        "back" -> Triple("voice", tr("Back at the desk", "Desk par wapas"), e.note)
                        "off" -> Triple("off", tr("Desk check off", "Desk check band"), e.note)
                        else -> Triple("off", tr("Couldn’t check", "Check nahi ho paya"), e.note)
                    }
                    Column {
                        if (i > 0) Divider()
                        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(clockOf(ctx, e.timeMs), fontSize = 14.sp, color = c.muted, modifier = Modifier.width(56.dp))
                            val (bg, fg, ic) = when (kind) {
                                "yes" -> Triple(c.okcont, c.oktext, UIcons.check)
                                "no" -> Triple(c.seccont, c.sectext, UIcons.close)
                                "voice" -> Triple(c.acont, c.atext, UIcons.mic)
                                else -> Triple(c.n2, c.muted, UIcons.minus)
                            }
                            Box(Modifier.size(30.dp).clip(CircleShape).background(bg), contentAlignment = Alignment.Center) {
                                Icon(ic, contentDescription = null, tint = fg, modifier = Modifier.size(18.dp))
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                Text(title, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = c.ink)
                                if (sub.isNotBlank()) Text(sub, fontSize = 13.sp, color = c.muted)
                            }
                        }
                    }
                }
            }
        }
        BodyText(
            tr(
                "Each check takes one photo, looks for a person on the phone itself, then deletes it. Only “at the desk: yes or no” is kept.",
                "Har check ek photo leta hai, phone par hi dekhta hai ki koi hai ya nahi, phir use delete karta hai. Sirf “desk par: haan ya nahi” rakha jaata hai.",
            ),
            Modifier.padding(horizontal = 4.dp),
        )
    }
}

@Composable
private fun LogTile(value: String, label: String, modifier: Modifier) {
    val c = LocalUtho.current
    Column(
        modifier.clip(RoundedCornerShape(14.dp)).background(c.surf).border(1.dp, c.line, RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(value, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = c.ink)
        Text(label, fontSize = 13.sp, color = c.muted)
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
    val c = LocalUtho.current
    UGroup(modifier = Modifier.testTag("deskCard")) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            UIconTile(UIcons.camera)
            Column(Modifier.weight(1f)) {
                Text(tr("Desk check on", "Desk check on"), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = c.ink)
                if (line.isNotBlank()) Text(line, fontSize = 13.sp, lineHeight = 18.sp, color = c.muted)
            }
            SmallTextButton(tr("Turn off", "Band karein")) {
                DeskCheck.stop(ctx)
                com.riziuzi.utho.data.Changes.bump()
            }
        }
        URow(tr("Desk checks today", "Aaj ke desk check"), onClick = { nav.go(Route.DeskLog) })
    }
}
