package com.riziuzi.utho.ui

import android.content.Context
import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.automirrored.outlined.EventNote
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.ScreenLockRotation
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.unit.sp
import com.riziuzi.utho.alarm.AlarmScheduler
import com.riziuzi.utho.alarm.CheckIns
import com.riziuzi.utho.core.Gap
import com.riziuzi.utho.core.JournalWriter
import com.riziuzi.utho.core.Lang
import com.riziuzi.utho.core.Review
import com.riziuzi.utho.core.Stats
import com.riziuzi.utho.data.PhoneUse
import com.riziuzi.utho.data.Plan
import com.riziuzi.utho.data.PlanBlock
import com.riziuzi.utho.data.Prefs
import com.riziuzi.utho.data.Store
import com.riziuzi.utho.data.Summaries
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate

/** Green (counted) and amber (needs a look): the same in every accent colour. */
private data class StatusColors(val ok: Color, val okBg: Color, val warn: Color, val warnBg: Color, val off: Color, val offBg: Color)

@Composable
private fun statusColors(): StatusColors {
    val c = LocalUtho.current
    return StatusColors(c.oktext, c.okcont, c.sectext, c.seccont, c.muted, c.n2)
}

/** "9:03 AM" (or 09:03 on a 24-hour phone) for a moment in time. */
fun clockOf(ctx: Context, ms: Long): String {
    val t = Instant.ofEpochMilli(ms).atZone(Summaries.zone).toLocalTime()
    return clockText(t.hour, t.minute, DateFormat.is24HourFormat(ctx))
}

fun clockOfMin(ctx: Context, minuteOfDay: Int): String = clockText(minuteOfDay / 60 % 24, minuteOfDay % 60, DateFormat.is24HourFormat(ctx))

private fun dur(ms: Long, lang: Lang) = JournalWriter.duration(((ms + 30_000L) / 60_000L).toInt(), lang)

/** Refreshes phone-use gaps off the main thread (reading the usage list can take a moment). */
@Composable
fun RefreshPhoneUse() {
    val ctx = LocalContext.current
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { runCatching { PhoneUse.refresh(ctx) } } }
}

/** How many of the auto-tracking parts are on, for the You screen. */
fun trackingOnCount(ctx: Context): Pair<Int, Int> {
    val p = Prefs(ctx)
    val on = listOf(
        p.trackPhoneUse && PhoneUse.hasAccess(ctx), p.trackStill, p.checkInOn,
        p.planAutoStart && Plan.blocks(ctx).isNotEmpty(), p.deskCheckOn,
    )
    return on.count { it } to on.size
}

// ---------------------------------------------------------------- Auto tracking

@Composable
fun TrackingScreen(nav: Nav) {
    val ctx = LocalContext.current
    val tick = rememberTick()
    val resume = rememberResumeTick()
    val prefs = remember { Prefs(ctx) }
    val lang = LocalLang.current
    val access = remember(tick, resume) { PhoneUse.hasAccess(ctx) }
    val phone = remember(tick) { prefs.trackPhoneUse }
    val voice = remember(tick) { prefs.checkInOn }
    val planOn = remember(tick) { prefs.planAutoStart }
    val blocks = remember(tick) { Plan.blocks(ctx) }
    val battery = remember(resume) { ignoresBatteryLimits(ctx) }
    val (onCount, total) = remember(tick, resume) { trackingOnCount(ctx) }
    var askUsage by remember { mutableStateOf(false) }
    var askDesk by remember { mutableStateOf(false) }
    fun openUsage() {
        if (prefs.usageConsent) PhoneUse.openSettings(ctx) else askUsage = true
    }

    ScreenScaffold(
        title = tr("Auto tracking", "Auto tracking"), onBack = { nav.back() }, sub = tr("Pick what Utho may use", "Chunein Utho kya use kare"),
        bottom = {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 20.dp, top = 8.dp)) {
                BigButton(tr("Done · $onCount on", "Ho gaya · $onCount on"), { nav.back() }, pill = true)
            }
        },
    ) {
        BodyText(
            tr(
                "Utho counts your study time by itself. Turn on what it may use. You can change this any time. $onCount of $total on.",
                "Utho padhai ka time apne aap ginta hai. Jo use kar sakta hai woh on karein. Kabhi bhi badal sakte hain. $total mein se $onCount on.",
            ),
        )
        TrackOption(
            UIcons.lock,
            tr("Phone use", "Phone ka use"),
            tr("Phone down counts. Opening Instagram or YouTube for a minute or more isn't counted.", "Phone neeche rakha to count. Instagram ya YouTube ek minute se zyada khula to count nahi."),
            if (phone && !access) tr("Needs Usage access · tap Allow below", "Usage access chahiye · neeche Allow dabaiye")
            else tr("No camera · almost no battery", "Camera nahi · battery lagbhag nahi"),
            on = phone && access,
            warn = phone && !access,
            tag = "track-phone",
        ) {
            if (!phone || !access) {
                prefs.trackPhoneUse = true
                if (!access) openUsage()
            } else {
                prefs.trackPhoneUse = false
            }
            com.riziuzi.utho.data.Changes.bump()
        }
        val still = remember(tick) { prefs.trackStill }
        TrackOption(
            UIcons.flip,
            tr("Phone lying still", "Phone shaant pada"),
            tr("Starts by itself only when the phone lies still, face down or on a stand. Not in a pocket or a bag.", "Apne aap tabhi shuru jab phone shaant pada ho, ulta ya stand par. Jeb ya bag mein nahi."),
            tr("Motion sensor · read for a second", "Motion sensor · ek second"),
            on = still,
            tag = "track-still",
        ) { prefs.trackStill = !still }
        TrackOption(
            UIcons.mic,
            tr("Voice check-ins", "Voice check-in"),
            tr("“Kya padha?” at random times. No answer marks that time not sure.", "Beech beech mein “Kya padha?”. Jawaab nahi to woh time pakka nahi."),
            tr("Mic opens for ${prefs.listenSeconds} s only", "Mic sirf ${prefs.listenSeconds} second khulta hai"),
            on = voice,
            tag = "track-voice",
        ) {
            prefs.checkInOn = !voice
            com.riziuzi.utho.data.Changes.bump()
        }
        TrackOption(
            UIcons.cal,
            tr("Study plan", "Study plan"),
            tr("Starts the timer by itself in your study blocks when the phone goes down.", "Aapke study block mein phone neeche rakhte hi timer apne aap shuru."),
            if (blocks.isEmpty()) tr("No blocks yet · tap to add", "Abhi koi block nahi · jodne ke liye tap")
            else tr("${blocks.size} blocks set", "${blocks.size} block set"),
            on = planOn && blocks.isNotEmpty(),
            tag = "track-plan",
        ) {
            if (blocks.isEmpty()) {
                nav.go(Route.StudyPlan)
            } else {
                prefs.planAutoStart = !planOn
                AlarmScheduler.schedulePlan(ctx)
                com.riziuzi.utho.data.Changes.bump()
            }
        }
        val desk = remember(tick) { prefs.deskCheckOn }
        TrackOption(
            UIcons.camera,
            tr("Desk check with camera", "Camera se desk check"),
            tr("Phone on a stand, facing you. A few photos an hour, deleted at once.", "Phone stand par, aapki taraf. Ghante mein kuch photo, turant delete."),
            if (desk) tr("Offered when you start studying", "Padhai shuru karte waqt milega") else tr("Off unless you turn it on", "Jab tak on na karein, off"),
            on = desk,
            tag = "track-desk",
        ) {
            when {
                desk -> prefs.deskCheckOn = false
                prefs.deskConsent -> prefs.deskCheckOn = true
                else -> askDesk = true
            }
        }
        CardBox {
            Box(Modifier.testTag("openStudyPlan")) {
                NavRow(
                    tr("Study plan", "Study plan"),
                    if (blocks.isEmpty()) tr("Add blocks", "Block jodein") else JournalWriter.duration(blocks.sumOf { it.minutes }, lang),
                    { nav.go(Route.StudyPlan) },
                )
            }
        }

        if (desk) {
            UCard(tr("Desk check", "Desk check")) {
                InfoRow(tr("How often", "Kitni baar"), tr("3 to 4 times an hour", "Ghante mein 3 se 4 baar"))
                Divider()
                InfoRow(tr("Notice before each photo", "Har photo se pehle notice"), tr("5 s · always on", "5 second · hamesha"))
                Divider()
                InfoRow(tr("Photos", "Photo"), tr("Never saved", "Kabhi save nahi"))
                Divider()
                NavRow(tr("Desk checks today", "Aaj ke desk check"), null, { nav.go(Route.DeskLog) })
            }
        }

        UCard(tr("Allow on this phone", "Is phone par allow karein")) {
            AllowRow(
                tr("Usage access", "Usage access"),
                tr("See which app was open during study", "Padhai ke time kaunsa app khula tha"),
                access, "allow-usage",
            ) { openUsage() }
            Divider()
            AllowRow(
                tr("Battery: Don’t optimize", "Battery: Don’t optimize"),
                tr("So the phone doesn’t close Utho while you study", "Taaki phone padhai ke beech Utho band na kare"),
                battery, "allow-battery",
            ) { nav.go(Route.PopupSetup) }
        }
        Muted(
            tr(
                "Nothing leaves this phone. Utho only reads which app was open, and only for your study time.",
                "Kuch bhi phone se bahar nahi jaata. Utho sirf padhai ke time kaunsa app khula tha yeh dekhta hai.",
            ),
        )
        UCard(tr("One-tap start", "Ek tap mein shuru")) {
            Text(tr("Utho button in the pull-down panel", "Pull-down panel mein Utho button"), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = LocalUtho.current.ink, modifier = Modifier.padding(top = 8.dp))
            Muted(
                tr(
                    "Swipe down from the top and tap Utho to start or stop studying, even on the lock screen.",
                    "Upar se neeche swipe karke Utho dabaiye: padhai shuru ya band, lock screen par bhi.",
                ),
            )
            var tileMsg by remember { mutableStateOf<String?>(null) }
            if (android.os.Build.VERSION.SDK_INT >= 33) {
                val added = tr("The Utho tile is in Quick Settings.", "Utho tile Quick Settings mein hai.")
                val notAdded = tr("Not added. You can add it from the pencil in Quick Settings.", "Nahi juda. Quick Settings ke pencil se jod sakte hain.")
                UOutlineChip(tr("Add the Utho button", "Utho button jodein"), { StudyTileService.askToAdd(ctx) { ok -> tileMsg = if (ok) added else notAdded } }, Modifier.testTag("addTile"), icon = UIcons.plus)
            } else {
                Muted(tr("Swipe down twice, tap the pencil, and drag Utho in.", "Do baar swipe karein, pencil dabaiye, aur Utho ko kheench laaiye."))
            }
            tileMsg?.let { Muted(it) }
        }

        SectionLabel(tr("Apps that count as study", "Padhai wale apps"))
        Muted(
            tr(
                "PDF readers, Drive, Docs, Kindle, Anki, Testbook, Unacademy, PW, Drishti and similar exam apps. Other apps open for a minute or more during study aren't counted, and you can say “It was for study” in tonight's check.",
                "PDF reader, Drive, Docs, Kindle, Anki, Testbook, Unacademy, PW, Drishti jaise exam apps. Baaki koi app padhai ke beech ek minute se zyada khula to count nahi; raat ke check mein “Padhai ke liye tha” bol sakte hain.",
            ),
        )
    }

    if (askUsage) UsageConsentDialog(
        onAgree = {
            askUsage = false
            prefs.usageConsent = true
            prefs.trackPhoneUse = true
            PhoneUse.openSettings(ctx)
        },
        onCancel = { askUsage = false },
    )
    if (askDesk) DeskConsentDialog(
        onAgree = {
            askDesk = false
            prefs.deskConsent = true
            prefs.deskCheckOn = true
        },
        onCancel = { askDesk = false },
    )
}

@Composable
private fun TrackOption(
    icon: ImageVector,
    title: String,
    desc: String,
    note: String,
    on: Boolean,
    tag: String,
    warn: Boolean = false,
    onClick: () -> Unit,
) {
    val c = LocalUtho.current
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(c.surf)
            .border(if (on) 2.dp else 1.dp, if (on) c.afill else c.out, shape)
            .clickable(role = Role.Checkbox, onClick = onClick)
            .semantics { stateDescription = if (on) "on" else "off" }
            .padding(horizontal = if (on) 12.dp else 13.dp, vertical = if (on) 10.dp else 11.dp)
            .testTag(tag),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier.size(36.dp).clip(RoundedCornerShape(11.dp)).background(if (on) c.acont else c.n2),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, contentDescription = null, tint = if (on) c.atext else c.muted, modifier = Modifier.size(20.dp)) }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = c.ink)
            Text(desc, fontSize = 13.sp, lineHeight = 17.sp, color = c.muted)
            Text(note, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (warn) c.sectext else if (on) c.atext else c.muted, modifier = Modifier.padding(top = 2.dp))
        }
        Box(
            Modifier.size(24.dp).clip(RoundedCornerShape(7.dp))
                .background(if (on) c.afill else Color.Transparent)
                .then(if (on) Modifier else Modifier.border(2.dp, c.knob, RoundedCornerShape(7.dp))),
            contentAlignment = Alignment.Center,
        ) { if (on) Icon(UIcons.check, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp)) }
    }
}

@Composable
private fun InfoRow(title: String, value: String) {
    val c = LocalUtho.current
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, fontSize = 16.sp, color = c.ink, modifier = Modifier.weight(1f))
        Text(value, fontSize = 15.sp, color = c.muted)
    }
}

@Composable
private fun AllowRow(title: String, sub: String, done: Boolean, tag: String, onOpen: () -> Unit) {
    val c = LocalUtho.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(enabled = !done, onClick = onOpen).testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 16.sp, color = c.ink)
            Text(sub, fontSize = 13.sp, lineHeight = 18.sp, color = c.muted)
        }
        if (done) {
            UDone()
        } else {
            Box(Modifier.height(32.dp).clip(RoundedCornerShape(16.dp)).background(c.secfill).padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                Text(tr("Allow", "Allow"), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
        }
    }
}

// ---------------------------------------------------------------- Study plan

// The day bar runs 6 AM to 10 PM so its five labels (6, 10, 2, 6, 10) sit exactly at 0, 25, 50, 75 and 100%.
private const val DAY_FROM = 6 * 60
private const val DAY_TO = 22 * 60

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudyPlanScreen(nav: Nav) {
    val ctx = LocalContext.current
    val tick = rememberTick()
    val prefs = remember { Prefs(ctx) }
    val lang = LocalLang.current
    val blocks = remember(tick) { Plan.blocks(ctx) }
    val auto = remember(tick) { prefs.planAutoStart }
    val goal = remember(tick) { prefs.dailyGoalMin }
    // null = closed; index -1 = a new block
    var editing by remember { mutableStateOf<Pair<Int, PlanBlock>?>(null) }

    fun save(list: List<PlanBlock>) {
        Plan.save(ctx, list)
        if (list.isEmpty()) prefs.planAutoStart = false
        AlarmScheduler.schedulePlan(ctx)
        com.riziuzi.utho.data.Changes.bump()
    }

    val c = LocalUtho.current
    ScreenScaffold(
        title = tr("Study plan", "Study plan"), onBack = { nav.back() }, sub = tr("The same blocks every day", "Har din yahi block"),
        bottom = {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 20.dp, top = 8.dp)) {
                BigButton(tr("Save plan", "Plan save karein"), { nav.back() }, pill = true)
            }
        },
    ) {
        DayBar(blocks)
        UGroup(tr("Blocks", "Block")) {
            if (blocks.isEmpty()) {
                Text(
                    tr("No blocks yet. Add the times you usually study.", "Abhi koi block nahi. Jab aap aam taur par padhte hain woh time jodiye."),
                    fontSize = 14.sp, color = c.muted, modifier = Modifier.padding(16.dp),
                )
            }
            blocks.forEachIndexed { i, b ->
                URow(
                    b.subject.ifBlank { tr("Any subject", "Koi bhi subject") }, value = JournalWriter.duration(b.minutes, lang), first = i == 0, minHeight = 60.dp,
                    lead = {
                        Column(Modifier.width(86.dp)) {
                            Text(clockOfMin(ctx, b.startMin), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = c.ink)
                            Text(tr("to ", "se ") + clockOfMin(ctx, b.endMin), fontSize = 13.sp, color = c.muted)
                        }
                    },
                    onClick = { editing = i to b }, modifier = Modifier.testTag("block-$i"),
                )
            }
            Column {
                if (blocks.isNotEmpty()) Divider()
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable {
                        val start = ((blocks.lastOrNull()?.endMin ?: (9 * 60 - 30)) + 30).coerceAtMost(DAY_TO - 60)
                        editing = -1 to PlanBlock(start, (start + 60).coerceAtMost(24 * 60 - 1), prefs.subjects.firstOrNull() ?: "")
                    }.padding(horizontal = 16.dp).testTag("addBlock"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(UIcons.plus, contentDescription = null, tint = c.atext, modifier = Modifier.size(22.dp))
                    Text(tr("Add a block", "Block jodein"), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = c.atext)
                }
            }
        }
        UGroup {
            USwitchRow(
                tr("Start by itself in these blocks", "In block mein apne aap shuru"),
                tr("When the phone goes down on your desk", "Jab phone desk par neeche rakha jaaye"),
                auto && blocks.isNotEmpty(), first = true, minHeight = 64.dp, modifier = Modifier.testTag("planAutoStart"),
            ) {
                if (blocks.isNotEmpty()) {
                    prefs.planAutoStart = it
                    AlarmScheduler.schedulePlan(ctx)
                    com.riziuzi.utho.data.Changes.bump()
                }
            }
        }
        BodyText(
            tr(
                "Outside these blocks Utho never starts by itself. If it starts when you aren't studying, tap “Not studying” on the notification and nothing is counted.",
                "In block ke bahar Utho kabhi apne aap shuru nahi hota. Galat shuru ho to notification par “Nahi padh raha” dabaiye, kuch count nahi hoga.",
            ),
            Modifier.padding(horizontal = 4.dp),
        )
        if (blocks.isNotEmpty()) {
            val planned = blocks.sumOf { it.minutes }
            val enough = planned >= goal
            Row(Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(if (enough) UIcons.check else UIcons.bell, contentDescription = null, tint = if (enough) c.oktext else c.sectext, modifier = Modifier.size(20.dp))
                Text(
                    tr(
                        "${JournalWriter.duration(planned, lang)} planned · your goal is ${JournalWriter.duration(goal, lang)}",
                        "${JournalWriter.duration(planned, lang)} plan · aapka target ${JournalWriter.duration(goal, lang)}",
                    ),
                    fontSize = 15.sp, fontWeight = FontWeight.Bold, color = if (enough) c.oktext else c.sectext,
                )
            }
        }
    }

    editing?.let { (index, block) ->
        BlockDialog(
            block = block,
            isNew = index < 0,
            subjects = prefs.subjects,
            others = blocks.filterIndexed { i, _ -> i != index },
            onDismiss = { editing = null },
            onDelete = {
                save(blocks.filterIndexed { i, _ -> i != index })
                editing = null
            },
            onSave = { b ->
                val list = if (index < 0) blocks + b else blocks.mapIndexed { i, old -> if (i == index) b else old }
                val firstBlock = blocks.isEmpty()
                save(list)
                // The first block turns "start by itself" on: that is why people make a plan.
                if (firstBlock) {
                    prefs.planAutoStart = true
                    AlarmScheduler.schedulePlan(ctx)
                    com.riziuzi.utho.data.Changes.bump()
                }
                editing = null
            },
        )
    }
}

/** The day from 6 AM to 10 PM with the study blocks on it. */
@Composable
private fun DayBar(blocks: List<PlanBlock>) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val desc = if (blocks.isEmpty()) tr("Your day, no study blocks yet", "Aapka din, abhi koi block nahi")
    else tr("Your day with ${blocks.size} study blocks", "Aapka din, ${blocks.size} study block")
    Column(Modifier.fillMaxWidth().semantics { contentDescription = desc }) {
        BoxWithConstraints(Modifier.fillMaxWidth().height(28.dp).clip(RoundedCornerShape(6.dp)).background(LocalUtho.current.n2)) {
            val w = maxWidth
            val span = (DAY_TO - DAY_FROM).toFloat()
            blocks.forEach { b ->
                val s = (b.startMin.coerceIn(DAY_FROM, DAY_TO) - DAY_FROM) / span
                val e = (b.endMin.coerceIn(DAY_FROM, DAY_TO) - DAY_FROM) / span
                if (e > s) Box(Modifier.offset(x = w * s).width(w * (e - s)).height(28.dp).clip(RoundedCornerShape(6.dp)).background(LocalUtho.current.afill))
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf(6, 10, 14, 18, 22).forEach { h -> Text(clockOfMin(ctx, h * 60).replace(":00", ""), fontSize = 12.sp, color = LocalUtho.current.muted) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BlockDialog(
    block: PlanBlock,
    isNew: Boolean,
    subjects: List<String>,
    others: List<PlanBlock>,
    onDismiss: () -> Unit,
    onDelete: () -> Unit,
    onSave: (PlanBlock) -> Unit,
) {
    val ctx = LocalContext.current
    var start by remember { mutableStateOf(block.startMin) }
    var end by remember { mutableStateOf(block.endMin) }
    var subject by remember { mutableStateOf(block.subject) }
    var picking by remember { mutableStateOf<String?>(null) }
    val overlaps = others.any { it.startMin < end && start < it.endMin }
    val valid = end > start && !overlaps
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isNew) tr("New block", "Naya block") else tr("Change block", "Block badlein")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = { picking = "start" }, modifier = Modifier.weight(1f).testTag("blockStart")) {
                        Text(tr("From ", "Se ") + clockOfMin(ctx, start))
                    }
                    OutlinedButton(onClick = { picking = "end" }, modifier = Modifier.weight(1f).testTag("blockEnd")) {
                        Text(tr("To ", "Tak ") + clockOfMin(ctx, end))
                    }
                }
                Text(tr("Subject", "Subject"), fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    subjects.forEach { s -> OptionTile(s, s == subject, { subject = s }, minHeight = 40.dp) }
                }
                when {
                    end <= start -> Text(tr("The end must be after the start.", "Khatam hone ka time shuru ke baad ho."), color = MaterialTheme.colorScheme.error)
                    overlaps -> Text(tr("This overlaps another block.", "Yeh doosre block se takra raha hai."), color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(PlanBlock(start, end, subject)) }, enabled = valid, modifier = Modifier.testTag("blockSave")) {
                Text(tr("Save", "Save"))
            }
        },
        dismissButton = {
            Row {
                if (!isNew) TextButton(onClick = onDelete, modifier = Modifier.testTag("blockDelete")) { Text(tr("Delete", "Hatayein"), color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = onDismiss) { Text(tr("Cancel", "Cancel")) }
            }
        },
    )
    picking?.let { which ->
        val m = if (which == "start") start else end
        TimeDialog(m / 60, m % 60, onDismiss = { picking = null }) { h, min ->
            val v = h * 60 + min
            if (which == "start") {
                val len = (end - start).coerceAtLeast(30)
                start = v
                if (end <= start) end = (start + len).coerceAtMost(24 * 60 - 1)
            } else {
                end = if (v == 0) 24 * 60 - 1 else v
            }
            picking = null
        }
    }
}

// ---------------------------------------------------------------- Night check

@Composable
fun NightReviewScreen(nav: Nav, date: LocalDate) {
    val ctx = LocalContext.current
    val tick = rememberTick()
    val lang = LocalLang.current
    val store = remember { Store.get(ctx) }
    val prefs = remember { Prefs(ctx) }
    RefreshPhoneUse()
    val review = remember(tick, date) {
        Review.day(store.sessions, Stats.dayStart(date, Summaries.zone), Stats.dayEnd(date, Summaries.zone), System.currentTimeMillis())
    }
    val goal = remember(tick) { prefs.dailyGoalMin }
    var open by remember { mutableStateOf<Review.Row?>(null) }
    val isToday = date == LocalDate.now(Summaries.zone)
    val confirmText = lang.t2("Confirmed at night", "Raat ko confirm kiya")

    val c = LocalUtho.current
    ScreenScaffold(
        title = if (isToday) tr("Check today", "Aaj ka check") else tr("Check the day", "Din ka check"),
        onBack = { nav.back() },
        sub = date.format(dateFormatter(lang, "EEEE, d MMMM")),
        bottom = if (review.unsure.isNotEmpty()) ({
            Row(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 20.dp, top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BigButton(tr("Sab sahi", "Sab sahi"), { review.unsure.forEach { confirmUnsure(ctx, it, confirmText) } }, Modifier.weight(1f).testTag("sabSahi"), pill = true, icon = UIcons.mic)
                SecondButton(tr("Fix one", "Ek theek karein"), { open = review.unsure.first() }, Modifier.weight(1f), pill = true, accentText = true)
            }
        }) else null,
    ) {
        val st = statusColors()
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatTileSmall(dur(review.sureMs, lang), tr("Sure", "Pakka"), st.ok, Modifier.weight(1f).testTag("review-sure"))
            StatTileSmall(dur(review.unsureMs, lang), tr("Not sure", "Pakka nahi"), st.warn, Modifier.weight(1f).testTag("review-unsure"))
            StatTileSmall(dur(review.notCountedMs, lang), tr("Not counted", "Count nahi"), c.muted2, Modifier.weight(1f).testTag("review-not"))
        }
        if (review.rows.isEmpty()) {
            CardBox { Muted(tr("No study time on this day yet.", "Is din abhi koi padhai ka time nahi.")) }
        } else {
            UGroup(modifier = Modifier.testTag("reviewRows")) {
                review.rows.forEachIndexed { i, r -> ReviewRow(r, i) { open = r } }
            }
        }
        if (review.unsure.isNotEmpty()) {
            BodyText(
                tr(
                    "Say or tap “Sab sahi” to count the not-sure time too: ${dur(review.sureMs + review.unsureMs, lang)} of your ${JournalWriter.duration(goal, lang)}. Or tap a row to fix it.",
                    "“Sab sahi” boliye ya dabaiye to pakka-nahi wala time bhi count hoga: ${JournalWriter.duration(goal, lang)} mein se ${dur(review.sureMs + review.unsureMs, lang)}. Ya ek line par tap karke theek karein.",
                ),
                Modifier.padding(horizontal = 4.dp),
            )
        } else if (review.rows.isNotEmpty()) {
            BodyText(tr("Tap a row to see what Utho noticed, or to change it.", "Kisi line par tap karein: Utho ne kya dekha, ya badlein."), Modifier.padding(horizontal = 4.dp))
        }
        Text(tr("Utho keeps only these lines. Photos and sound are never saved.", "Utho sirf yeh lines rakhta hai. Photo aur awaaz kabhi save nahi hoti."), fontSize = 13.sp, color = c.muted, modifier = Modifier.padding(horizontal = 4.dp))
    }

    open?.let { r -> NoticedDialog(r, confirmText) { open = null } }
}

@Composable
private fun StatTileSmall(value: String, label: String, dot: Color, modifier: Modifier) {
    val c = LocalUtho.current
    Column(
        modifier.clip(RoundedCornerShape(14.dp)).background(c.surf)
            .border(1.dp, c.line, RoundedCornerShape(14.dp)).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(value, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = c.ink, maxLines = 1)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(dot))
            Text(label, fontSize = 13.sp, color = c.muted, maxLines = 1)
        }
    }
}

@Composable
private fun whyText(r: Review.Row): String {
    val ctx = LocalContext.current
    val range = clockOf(ctx, r.startMs) + tr(" to ", " se ") + clockOf(ctx, r.endMs)
    return when (r.kind) {
        Review.Kind.SURE -> range + if (r.source == "plan") tr(" · started by itself", " · apne aap shuru") else ""
        Review.Kind.UNSURE ->
            if (r.stopped) tr("Check-in at ${clockOf(ctx, r.endMs)} got no answer", "${clockOf(ctx, r.endMs)} ke check-in ka jawaab nahi")
            else tr("Check-in at ${clockOf(ctx, r.checkInMs ?: r.endMs)} is waiting", "${clockOf(ctx, r.checkInMs ?: r.endMs)} ka check-in baaki")
        Review.Kind.NOT_COUNTED -> gapText(r.gap) + " · " + range
    }
}

@Composable
private fun gapText(g: Gap?): String = when (g?.reason) {
    "phone" -> (g?.label ?: "").let { app ->
        if (app.isNotBlank()) tr("$app was open", "$app khula tha") else tr("Another app was open", "Doosra app khula tha")
    }
    "said-no" -> tr("You said not studying", "Aapne kaha padh nahi rahe the")
    "away" -> tr("No one at the desk", "Desk par koi nahi")
    else -> tr("Not counted", "Count nahi")
}

@Composable
private fun ReviewRow(r: Review.Row, index: Int, onClick: () -> Unit) {
    val ctx = LocalContext.current
    val lang = LocalLang.current
    val c = LocalUtho.current
    val (label, fg, bg) = when (r.kind) {
        Review.Kind.SURE -> Triple(tr("Sure", "Pakka"), c.oktext, c.okcont)
        Review.Kind.UNSURE -> Triple(tr("Not sure", "Pakka nahi"), Color.White, c.secfill)
        Review.Kind.NOT_COUNTED -> Triple(tr("Not counted", "Count nahi"), c.muted, c.n2)
    }
    Column {
        if (index > 0) Divider()
        Row(
            Modifier.fillMaxWidth().background(if (r.kind == Review.Kind.UNSURE) c.seccont else Color.Transparent)
                .heightIn(min = 54.dp).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 7.dp).testTag("reviewRow-$index"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(clockOf(ctx, r.startMs), fontSize = 13.sp, color = c.muted, modifier = Modifier.width(66.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text("${r.topic} · ${dur(r.ms, lang)}", fontSize = 15.sp, fontWeight = FontWeight.Medium, color = if (r.kind == Review.Kind.NOT_COUNTED) c.muted else c.ink)
                Text(whyText(r), fontSize = 12.sp, lineHeight = 16.sp, color = c.muted)
            }
            Box(Modifier.height(24.dp).clip(RoundedCornerShape(12.dp)).background(bg).padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
                Text(label, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = fg, maxLines = 1)
            }
        }
    }
}

/** Counts a not-sure stretch (the user said yes, or "sab sahi"). */
private fun confirmUnsure(ctx: Context, r: Review.Row, text: String) {
    val store = Store.get(ctx)
    if (r.stopped) {
        store.confirmUnanswered(r.sessionId, text)
        if (CheckIns.waiting(ctx)?.sessionId == r.sessionId) CheckIns.clearWaiting(ctx)
    } else {
        r.checkInMs?.let { store.confirmMissed(it, text) }
        CheckIns.answered(ctx)
    }
    Thread { runCatching { PhoneUse.refresh(ctx) } }.start()
}

/** Keeps a not-sure stretch out of the count (the user said no). */
private fun rejectUnsure(ctx: Context, r: Review.Row) {
    val store = Store.get(ctx)
    if (r.stopped) {
        store.rejectUnanswered(r.sessionId)
        if (CheckIns.waiting(ctx)?.sessionId == r.sessionId) CheckIns.clearWaiting(ctx)
    } else {
        store.addGap(r.sessionId, Gap(r.startMs, r.endMs, "said-no"))
        r.checkInMs?.let { store.removeCheckIn(it) }
        CheckIns.answered(ctx)
    }
}

private data class Seen(val kind: String, val title: String, val sub: String)

/** "What Utho noticed" for one line, with the choices to fix it. */
@Composable
private fun NoticedDialog(r: Review.Row, confirmText: String, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val lang = LocalLang.current
    val cs = MaterialTheme.colorScheme
    val st = statusColors()
    val store = remember { Store.get(ctx) }
    val session = remember(r) { store.sessions.firstOrNull { it.id == r.sessionId } }
    val access = remember { PhoneUse.hasAccess(ctx) }
    var apps by remember { mutableStateOf<List<Gap>?>(null) }
    LaunchedEffect(r) {
        apps = if (r.kind == Review.Kind.UNSURE && access) withContext(Dispatchers.IO) { runCatching { PhoneUse.distractions(ctx, r.startMs, r.endMs) }.getOrNull() } else null
    }
    val range = clockOf(ctx, r.startMs) + tr(" to ", " se ") + clockOf(ctx, r.endMs)

    val seen = mutableListOf<Seen>()
    when (r.kind) {
        Review.Kind.SURE -> {
            seen += if (r.source == "plan") Seen("yes", tr("Started by itself", "Apne aap shuru"), tr("The phone went down in your plan block", "Plan block mein phone neeche rakha"))
            else Seen("yes", tr("You started the timer", "Aapne timer shuru kiya"), clockOf(ctx, session?.startMs ?: r.startMs))
            val answers = session?.checkIns?.count { it.kind == com.riziuzi.utho.core.CheckInKind.SPOKEN && it.timeMs in r.startMs..r.endMs } ?: 0
            if (answers > 0) seen += Seen("yes", tr("$answers check-ins answered", "$answers check-in ka jawaab diya"), range)
            if (session?.gaps?.any { it.counted && it.startMs < r.endMs && r.startMs < it.endMs } == true) {
                seen += Seen("yes", tr("You said an app was for study", "Aapne kaha app padhai ke liye tha"), tr("That time is counted", "Woh time count hai"))
            }
        }
        Review.Kind.UNSURE -> {
            val a = apps
            seen += when {
                !access -> Seen("off", tr("Phone use", "Phone ka use"), tr("Not checked: Usage access is off", "Check nahi hua: Usage access off hai"))
                a == null -> Seen("off", tr("Phone use", "Phone ka use"), tr("Checking…", "Check ho raha hai…"))
                a.isEmpty() -> Seen("yes", tr("No other apps opened", "Koi doosra app nahi khula"), range)
                else -> Seen("no", a.joinToString(", ") { it.label.ifBlank { "?" } }, tr("Open for ", "Khula raha ") + dur(a.sumOf { it.endMs - it.startMs }, lang))
            }
            val at = if (r.stopped) r.endMs else (r.checkInMs ?: r.endMs)
            seen += Seen("no", tr("Check-in at ${clockOf(ctx, at)}", "${clockOf(ctx, at)} ka check-in"), tr("No answer", "Koi jawaab nahi"))
            seen += Seen("off", tr("Desk check", "Desk check"), tr("Off", "Off"))
        }
        Review.Kind.NOT_COUNTED -> seen += Seen("no", gapText(r.gap), range)
    }

    val c = LocalUtho.current
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onClose,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Column(Modifier.fillMaxSize().background(c.bg).systemBarsPadding()) {
            UTopBar(
                "${r.topic} · ${dur(r.ms, lang)}", onBack = onClose, close = true,
                sub = range + " · " + when (r.kind) {
                    Review.Kind.SURE -> tr("counted", "count hua")
                    Review.Kind.UNSURE -> tr("not sure", "pakka nahi")
                    Review.Kind.NOT_COUNTED -> tr("not counted", "count nahi")
                },
            )
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                BodyText(
                    when (r.kind) {
                        Review.Kind.SURE -> tr("This time is counted. Here is why.", "Yeh time count hua hai. Kyun, yeh rahi wajah.")
                        Review.Kind.UNSURE -> tr("It may have been study, but the check-in got no answer.", "Shayad padhai thi, par check-in ka jawaab nahi mila.")
                        Review.Kind.NOT_COUNTED -> tr("This time was left out.", "Yeh time count nahi hua.")
                    },
                    Modifier.padding(horizontal = 4.dp),
                )
                UGroup(tr("What Utho noticed", "Utho ne kya dekha")) {
                    seen.forEachIndexed { i, s ->
                        Column {
                            if (i > 0) Divider()
                            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                val (bg, fg, ic) = when (s.kind) {
                                    "yes" -> Triple(st.okBg, st.ok, UIcons.check)
                                    "no" -> Triple(st.warnBg, st.warn, UIcons.close)
                                    else -> Triple(st.offBg, st.off, UIcons.minus)
                                }
                                Box(Modifier.size(32.dp).clip(CircleShape).background(bg), contentAlignment = Alignment.Center) {
                                    Icon(ic, contentDescription = null, tint = fg, modifier = Modifier.size(18.dp))
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                    Text(s.title, fontSize = 16.sp, color = c.ink)
                                    Text(s.sub, fontSize = 13.sp, color = c.muted)
                                }
                            }
                        }
                    }
                }
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.surf).border(1.dp, c.line, RoundedCornerShape(16.dp)).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    when (r.kind) {
                        Review.Kind.UNSURE -> {
                            Text(tr("Were you studying ${r.topic}?", "Kya aap ${r.topic} padh rahe the?"), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = c.ink)
                            BigButton(tr("Yes, count ${dur(r.ms, lang)}", "Haan, ${dur(r.ms, lang)} count karein"), { confirmUnsure(ctx, r, confirmText); onClose() }, Modifier.testTag("noticedYes"), pill = true, height = 48.dp)
                            Box(Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(22.dp)).clickable { rejectUnsure(ctx, r); onClose() }.testTag("noticedNo"), contentAlignment = Alignment.Center) {
                                Text(tr("No, don’t count it", "Nahi, count mat karein"), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = c.muted)
                            }
                        }
                        Review.Kind.NOT_COUNTED -> {
                            val g = r.gap
                            Text(tr("Should it count?", "Count hona chahiye?"), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = c.ink)
                            if (g != null) {
                                BigButton(
                                    if (g.reason == "phone") tr("It was for study", "Padhai ke liye tha") else tr("Count it after all", "Phir bhi count karein"),
                                    {
                                        if (g.reason == "said-no") store.countSaidNo(r.sessionId, g.startMs, confirmText)
                                        else store.setGapCounted(r.sessionId, g.startMs, true)
                                        onClose()
                                    },
                                    Modifier.testTag("noticedCount"), pill = true, height = 48.dp,
                                )
                            }
                            SecondButton(tr("Keep it out", "Bahar hi rakhein"), onClose, pill = true, accentText = true, height = 48.dp)
                        }
                        Review.Kind.SURE -> {
                            Text(tr("Not right?", "Galat hai?"), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = c.ink)
                            SecondButton(
                                tr("I wasn’t studying then", "Tab padh nahi raha tha"),
                                { store.addGap(r.sessionId, Gap(r.startMs, r.endMs, "said-no")); onClose() },
                                Modifier.testTag("noticedDontCount"), pill = true, accentText = true, height = 48.dp,
                            )
                        }
                    }
                }
                Text(
                    tr("Utho keeps only these lines. Photos and sound are never saved.", "Utho sirf yeh lines rakhta hai. Photo aur awaaz kabhi save nahi hoti."),
                    fontSize = 14.sp, lineHeight = 20.sp, color = c.muted, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/** The Journal's "Check today" card: sure / not sure / not counted, and a way into the night check. */
@Composable
fun CheckDayCard(nav: Nav, date: LocalDate) {
    val ctx = LocalContext.current
    val tick = rememberTick()
    val lang = LocalLang.current
    val store = remember { Store.get(ctx) }
    val review = remember(tick, date) {
        Review.day(store.sessions, Stats.dayStart(date, Summaries.zone), Stats.dayEnd(date, Summaries.zone), System.currentTimeMillis())
    }
    if (review.rows.isEmpty()) return
    val st = statusColors()
    val needs = review.unsureMs > 0
    CardBox(
        modifier = Modifier.testTag("checkDayCard"),
        color = if (needs) st.warnBg else LocalUtho.current.surf,
        onClick = { nav.go(Route.NightReview(date.toEpochDay())) },
    ) {
        Text(
            if (needs) tr("Check today", "Aaj ka check") else tr("Counted today", "Aaj count hua"),
            color = if (needs) st.warn else LocalUtho.current.atext, fontWeight = FontWeight.Bold, fontSize = 13.sp,
        )
        Text(
            buildString {
                append(tr("Sure ", "Pakka ") + dur(review.sureMs, lang))
                if (review.unsureMs > 0) append(tr(" · not sure ", " · pakka nahi ") + dur(review.unsureMs, lang))
                if (review.notCountedMs > 0) append(tr(" · not counted ", " · count nahi ") + dur(review.notCountedMs, lang))
            },
            fontSize = 16.sp, fontWeight = FontWeight.Medium, color = LocalUtho.current.ink,
        )
        Muted(
            if (needs) tr("A check-in got no answer. Tap to say if you were studying.", "Ek check-in ka jawaab nahi mila. Tap karke bataiye padh rahe the ya nahi.")
            else tr("Tap to see each stretch and what Utho noticed.", "Har hissa aur Utho ne kya dekha, dekhne ke liye tap karein."),
        )
    }
}
