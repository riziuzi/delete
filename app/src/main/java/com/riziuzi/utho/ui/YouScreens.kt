package com.riziuzi.utho.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.riziuzi.utho.alarm.AlarmScheduler
import com.riziuzi.utho.alarm.Bedtime
import com.riziuzi.utho.core.JournalWriter
import com.riziuzi.utho.core.Lang
import com.riziuzi.utho.core.Questions
import com.riziuzi.utho.data.Exams
import com.riziuzi.utho.data.PhoneUse
import com.riziuzi.utho.data.Plan
import com.riziuzi.utho.data.Prefs
import com.riziuzi.utho.data.Store
import com.riziuzi.utho.data.Summaries
import com.riziuzi.utho.data.VoiceLang
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

// ---------------------------------------------------------------- the You tab

/**
 * You: who you are, then each feature in one row (Android's list style: title, current value, chevron).
 * All test tools sit in one "Testing & diagnostics" row, marked DEV and hidden in a customer build.
 */
@Composable
fun ProfileScreen(nav: Nav, inTab: Boolean = false) {
    val ctx = LocalContext.current
    val tick = rememberTick()
    val lang = LocalLang.current
    val prefs = remember { Prefs(ctx) }
    val c = LocalUtho.current
    val is24 = android.text.format.DateFormat.is24HourFormat(ctx)
    val name = remember(tick) { prefs.name }
    val exam = remember(tick) { Exams.byKey(prefs.exam) }
    val examDate = remember(tick) { prefs.examDate }
    val today = LocalDate.now(Summaries.zone)
    var pickLang by remember { mutableStateOf(false) }
    val questions = remember(tick) { Questions.open(ctx).size }

    Column(Modifier.fillMaxSize().background(c.bg).statusBarsPadding()) {
        if (!inTab) UTopBar(tr("You", "Aap"), onBack = { nav.back() })
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Spacer(Modifier.height(if (inTab) 14.dp else 4.dp))
            Row(Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Avatar(name, 52.dp)
                Column(Modifier.weight(1f)) {
                    Text(name.ifBlank { tr("Your name", "Aapka naam") }, fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.Bold, color = c.ink)
                    val days = if (examDate >= 0) java.time.temporal.ChronoUnit.DAYS.between(today, LocalDate.ofEpochDay(examDate)).coerceAtLeast(0) else null
                    Text(exam.name + (if (days != null) tr(" · $days days to go", " · $days din baaki") else ""), fontSize = 14.sp, color = c.muted)
                }
                UOutlineChip(tr("Edit", "Badlein"), { nav.go(Route.ExamGoal) }, Modifier.testTag("editName"))
            }
            TurnedOffCard()

            UGroup(tr("Study", "Padhai")) {
                URow(
                    tr("Exam and goal", "Exam aur target"),
                    value = exam.name.substringBefore(" (").substringBefore(" CSE") + " · " + JournalWriter.duration(remember(tick) { prefs.dailyGoalMin }, Lang.EN),
                    first = true, onClick = { nav.go(Route.ExamGoal) }, modifier = Modifier.testTag("openExamGoal"),
                )
                val blocks = remember(tick) { Plan.blocks(ctx) }
                val auto = remember(tick) { prefs.planAutoStart }
                URow(
                    tr("Study times", "Padhai ka time"),
                    value = if (blocks.isEmpty()) tr("None", "Koi nahi") else blocks.joinToString(", ") { spanText(it.startMin, it.endMin, is24) }.let { if (it.length > 22) tr("${blocks.size} times", "${blocks.size} time") else it } + if (!auto && blocks.isNotEmpty()) tr(" · off", " · off") else "",
                    onClick = { nav.go(Route.StudyPlan) }, modifier = Modifier.testTag("openStudyPlan"),
                )
                val every = remember(tick) { prefs.checkInEverySec }
                URow(
                    tr("Check-ins", "Check-in"),
                    value = if (every > 0) tr("Every ", "Har ") + JournalWriter.span(every, lang) else tr("Off", "Off"),
                    onClick = { nav.go(Route.CheckIns) }, modifier = Modifier.testTag("openCheckIns"),
                )
                URow(
                    tr("Phone place", "Phone kahan"),
                    value = if (remember(tick) { prefs.deskCheckOn }) tr("On a stand", "Stand par") else tr("Face down", "Ulta"),
                    onClick = { nav.go(Route.Tracking) }, modifier = Modifier.testTag("openTracking"),
                )
                URow(
                    tr("Questions", "Sawaal"), onClick = { nav.go(Route.Questions) }, modifier = Modifier.testTag("openQuestions"),
                    value = if (questions == 0) tr("None", "Koi nahi") else null,
                    trailing = if (questions > 0) ({
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            UPill("$questions", Color.White, QuestionRed)
                            androidx.compose.material3.Icon(UIcons.chev, contentDescription = null, tint = c.muted, modifier = Modifier.size(20.dp))
                        }
                    }) else null,
                )
            }

            UGroup(tr("Day", "Din")) {
                val alarmOn = remember(tick) { prefs.alarmEnabled }
                val ex = remember(tick) { prefs.exercise }
                val target = remember(tick) { prefs.alarmTarget }
                URow(
                    tr("Alarm", "Alarm"),
                    value = if (alarmOn) clockText(prefs.alarmHour, prefs.alarmMinute, is24) + " · " + (if (ex.isHold) "${target}s" else "$target ${JournalWriter.exerciseName(ex, Lang.EN)}") else tr("Off", "Off"),
                    first = true, onClick = { nav.go(Route.Alarm) }, modifier = Modifier.testTag("openAlarm"),
                )
                val bedOn = remember(tick) { prefs.bedtimeOn }
                val sleep = remember(tick) { prefs.sleepMin }
                URow(
                    tr("Bedtime", "Sone ka time"),
                    value = if (bedOn) clockText(sleep / 60, sleep % 60, is24) else tr("Off", "Off"),
                    onClick = { nav.go(Route.BedtimeSettings) }, modifier = Modifier.testTag("openBedtime"),
                )
            }

            UGroup(tr("App", "App")) {
                URow(tr("Language", "Bhasha"), value = if (lang == Lang.HI) "Hinglish" else "English", first = true, onClick = { pickLang = true }, modifier = Modifier.testTag("openLanguage"))
                val theme = remember(tick) { prefs.theme }
                val accent = remember(tick) { Accents.byKey(prefs.accent) }
                URow(
                    tr("Theme", "Theme"),
                    value = (when (theme) { "dark" -> tr("Dark", "Dark"); "light" -> tr("Light", "Light"); else -> tr("System default", "Phone jaisa") }) + " · " + tr(accent.en, accent.hi),
                    onClick = { nav.go(Route.Look) }, modifier = Modifier.testTag("openLook"),
                )
                URow(tr("Intro", "Intro"), value = tr("Play", "Chalayein"), onClick = { nav.go(Route.Intro) }, modifier = Modifier.testTag("openIntro"))
                URow(tr("Data & privacy", "Data aur privacy"), onClick = { nav.go(Route.DataPrivacy) }, modifier = Modifier.testTag("openData"))
            }

            if (Release.dev) {
                UGroup {
                    URow(
                        tr("Testing & diagnostics", "Testing aur diagnostics"), first = true, onClick = { nav.go(Route.Testing) }, modifier = Modifier.testTag("openTesting"),
                        lead = { DevTag() },
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }

    if (pickLang) LanguageDialog { pickLang = false }
}

@Composable
fun LanguageDialog(onClose: () -> Unit) {
    val ctx = LocalContext.current
    val prefs = remember { Prefs(ctx) }
    val lang = LocalLang.current
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(tr("Language", "Bhasha")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(Lang.EN to "English", Lang.HI to "Hinglish").forEach { (l, label) ->
                    OptionTile(label, l == lang, {
                        prefs.lang = l
                        com.riziuzi.utho.alarm.Notifications.createChannels(ctx)
                        onClose()
                    }, Modifier.fillMaxWidth().testTag("lang-$label"))
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onClose) { Text(tr("Cancel", "Cancel")) } },
    )
}

// ---------------------------------------------------------------- Exam and goal

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExamGoalScreen(nav: Nav) {
    val ctx = LocalContext.current
    val tick = rememberTick()
    val lang = LocalLang.current
    val prefs = remember { Prefs(ctx) }
    val name = remember(tick) { prefs.name }
    val exam = remember(tick) { Exams.byKey(prefs.exam) }
    val examDate = remember(tick) { prefs.examDate }
    val subjects = remember(tick) { prefs.subjects }
    val goal = remember(tick) { prefs.dailyGoalMin }
    var editName by remember { mutableStateOf(false) }
    var pickExam by remember { mutableStateOf(false) }
    var pickDate by remember { mutableStateOf(false) }
    var editGoal by remember { mutableStateOf(false) }
    var editSubjects by remember { mutableStateOf(false) }
    ScreenScaffold(title = tr("Exam and goal", "Exam aur target"), onBack = { nav.back() }) {
        UGroup {
            URow(tr("Name", "Naam"), value = name.ifBlank { tr("Not set", "Set nahi") }, first = true, onClick = { editName = true }, modifier = Modifier.testTag("editNameRow"))
            URow(tr("Exam", "Exam"), value = exam.name, onClick = { pickExam = true })
            URow(
                tr("Exam date", "Exam ki date"),
                value = if (examDate >= 0) LocalDate.ofEpochDay(examDate).format(dateFormatter(lang, "d MMM yyyy")) else tr("Not set", "Set nahi"),
                onClick = { pickDate = true },
            )
            URow(tr("Subjects", "Subjects"), sub = subjects.joinToString(", "), onClick = { editSubjects = true }, minHeight = 60.dp)
            URow(tr("Study each day", "Roz padhai"), value = JournalWriter.duration(goal, Lang.EN), onClick = { editGoal = true })
        }
    }
    if (editName) TextDialog(tr("Your name", "Aapka naam"), name, { editName = false }) {
        prefs.name = it
        editName = false
    }
    if (editSubjects) SubjectsDialog(subjects, { prefs.subjects = it }) { editSubjects = false }
    if (pickExam) {
        AlertDialog(
            onDismissRequest = { pickExam = false },
            title = { Text(tr("Exam", "Exam")) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Exams.all.forEach { e ->
                        OptionTile(e.name, e.key == exam.key, {
                            if (e.key != exam.key) {
                                prefs.exam = e.key
                                prefs.subjects = e.subjects
                            }
                            pickExam = false
                        }, Modifier.fillMaxWidth())
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { pickExam = false }) { Text(tr("Cancel", "Cancel")) } },
        )
    }
    if (pickDate) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = if (examDate >= 0) LocalDate.ofEpochDay(examDate).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() else null,
        )
        DatePickerDialog(
            onDismissRequest = { pickDate = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { prefs.examDate = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toEpochDay() }
                    pickDate = false
                }) { Text(tr("OK", "OK")) }
            },
            dismissButton = { TextButton(onClick = { pickDate = false }) { Text(tr("Cancel", "Cancel")) } },
        ) { DatePicker(state = state) }
    }
    if (editGoal) {
        DurationDialog(
            tr("Study each day", "Roz padhai"), goal * 60, hours = true, minSec = 15 * 60, maxSec = 16 * 3600,
            note = null, onDismiss = { editGoal = false }, seconds = false,
        ) {
            prefs.dailyGoalMin = it / 60
            editGoal = false
        }
    }
}

// ---------------------------------------------------------------- Check-ins

@Composable
fun CheckInsScreen(nav: Nav) {
    val ctx = LocalContext.current
    val tick = rememberTick()
    val prefs = remember { Prefs(ctx) }
    val voice = remember(tick) { prefs.voiceLang }
    val ask = rememberAsk()
    ScreenScaffold(title = tr("Check-ins", "Check-in"), onBack = { nav.back() }) {
        UCard {
            CheckInTiming(onTurnedOn = { ask(listOf(Need.RUNTIME, Need.FULL_SCREEN, Need.OVERLAY)) })
        }
        UCardLabel(tr("I speak in", "Main bolta/bolti hoon"))
        Segmented(
            listOf(VoiceLang.MIX to tr("Both", "Dono"), VoiceLang.HINDI to tr("Hindi", "Hindi"), VoiceLang.ENGLISH to tr("English", "English")),
            voice, { prefs.voiceLang = it }, Modifier.fillMaxWidth().testTag("voiceLang"),
        )
        Muted(tr("Both = Hindi and English in one sentence.", "Dono = ek hi sentence mein Hindi aur English."), Modifier.padding(horizontal = 4.dp))
        UCard(tr("Sound", "Awaaz")) { CheckInSound() }
        UCard(tr("Voice", "Voice")) { OfflineVoice() }
    }
}

// ---------------------------------------------------------------- Phone place (and counting)

@Composable
fun PhonePlaceScreen(nav: Nav) {
    val ctx = LocalContext.current
    val tick = rememberTick()
    val resume = rememberResumeTick()
    val prefs = remember { Prefs(ctx) }
    val c = LocalUtho.current
    val stand = remember(tick) { prefs.deskCheckOn }
    val phone = remember(tick) { prefs.trackPhoneUse }
    val access = remember(tick, resume) { PhoneUse.hasAccess(ctx) }
    val still = remember(tick) { prefs.trackStill }
    val mode = remember(tick) { prefs.countMode }
    var pickMode by remember { mutableStateOf(false) }
    var showApps by remember { mutableStateOf(false) }
    val ask = rememberAsk()
    ScreenScaffold(title = tr("Phone place", "Phone kahan"), onBack = { nav.back() }) {
        UGroup(tr("While you study", "Padhte waqt")) {
            PlaceRow(tr("Face down", "Ulta"), tr("Check-ins count your time. No camera.", "Check-in se time gina jaata hai. Camera nahi."), !stand, true, "place-down") {
                prefs.deskCheckOn = false
            }
            PlaceRow(tr("On a stand", "Stand par"), tr("Also a few desk photos an hour, each deleted at once.", "Saath mein ghante mein kuch desk photo, har ek turant delete."), stand, false, "track-desk") {
                prefs.deskCheckOn = true
                prefs.deskConsent = true
                ask(listOf(Need.RUNTIME))
            }
        }
        if (stand) {
            UGroup(tr("Desk check", "Desk check")) {
                URow(tr("How often", "Kitni baar"), value = tr("3 to 4 times an hour", "Ghante mein 3 se 4 baar"), first = true)
                URow(tr("Notice before each photo", "Har photo se pehle notice"), value = tr("5 s", "5 s"))
                URow(tr("Photos", "Photo"), value = tr("Deleted at once", "Turant delete"))
                URow(tr("Desk checks today", "Aaj ke desk check"), onClick = { nav.go(Route.DeskLog) })
            }
        }
        UGroup(tr("Counting", "Ginti")) {
            USwitchRow(
                tr("Phone use", "Phone ka use"),
                if (phone && !access) tr("Needs Usage access", "Usage access chahiye") else tr("Time in other apps isn't counted", "Doosre apps ka time nahi gina jaata"),
                phone && access, first = true, modifier = Modifier.testTag("track-phone"),
            ) { on ->
                prefs.trackPhoneUse = on
                if (on) ask(listOf(Need.USAGE))
            }
            USwitchRow(
                tr("Start by itself", "Apne aap shuru"),
                tr("In your study times, when the phone lies still", "Padhai ke time mein, phone shaant rakhte hi"),
                still, modifier = Modifier.testTag("track-still"),
            ) { prefs.trackStill = it }
            URow(
                tr("Count time", "Time ginein"),
                value = if (mode == "confirm") tr("Only what I confirm", "Sirf jo main confirm karun") else tr("Count, I fix later", "Ginein, baad mein theek karun"),
                onClick = { pickMode = true }, modifier = Modifier.testTag("countMode"),
            )
            val mine = remember(tick) { prefs.studyApps.size }
            URow(
                tr("Apps that count as study", "Padhai wale apps"),
                value = tr("PDF readers, Testbook", "PDF reader, Testbook") + if (mine > 0) " +$mine" else "",
                onClick = { showApps = true },
            )
        }
        SecondButton(tr("Run the 2-minute phone test", "2 minute ka phone test"), { nav.go(Route.PhoneTest) }, Modifier.testTag("openPhoneTest"), pill = true, icon = UIcons.play, height = 52.dp)
        UGroup(tr("Quick Settings tile", "Quick Settings tile")) {
            var msg by remember { mutableStateOf<String?>(null) }
            val added = tr("Added. Swipe down from the top to find it.", "Jud gaya. Upar se neeche swipe karke dekhein.")
            val notAdded = tr("Not added. Use the pencil in Quick Settings.", "Nahi juda. Quick Settings ke pencil se jodein.")
            URow(
                tr("Utho tile", "Utho tile"), sub = msg ?: tr("Start or stop studying with one tap", "Ek tap mein padhai shuru ya band"), first = true, minHeight = 60.dp,
                onClick = { StudyTileService.askToAdd(ctx) { ok -> msg = if (ok) added else notAdded } }, modifier = Modifier.testTag("addTile"),
            )
        }
    }
    if (pickMode) {
        AlertDialog(
            onDismissRequest = { pickMode = false },
            title = { Text(tr("Count time", "Time ginein")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OptionTile(tr("Count, I fix later", "Ginein, baad mein theek karun"), mode != "confirm", { prefs.countMode = "later"; pickMode = false }, Modifier.fillMaxWidth(),
                        sub = tr("Time with an unanswered check-in counts until you say no at night", "Bina jawaab wala time ginta hai, jab tak raat ko nahi na kahein"))
                    OptionTile(tr("Only what I confirm", "Sirf jo main confirm karun"), mode == "confirm", { prefs.countMode = "confirm"; pickMode = false }, Modifier.fillMaxWidth(),
                        sub = tr("Time with an unanswered check-in counts after you say yes", "Bina jawaab wala time haan kehne ke baad ginta hai"))
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { pickMode = false }) { Text(tr("Cancel", "Cancel")) } },
        )
    }
    if (showApps) StudyAppsDialog { showApps = false }
}

@Composable
private fun PlaceRow(title: String, sub: String, on: Boolean, first: Boolean, tag: String, onPick: () -> Unit) {
    val c = LocalUtho.current
    URow(
        title, sub = sub, first = first, minHeight = 64.dp, onClick = if (on) null else onPick, modifier = Modifier.testTag(tag),
        lead = {
            Box(Modifier.size(22.dp).clip(androidx.compose.foundation.shape.CircleShape).border(2.dp, if (on) c.afill else c.knob, androidx.compose.foundation.shape.CircleShape), contentAlignment = Alignment.Center) {
                if (on) Box(Modifier.size(12.dp).clip(androidx.compose.foundation.shape.CircleShape).background(c.afill))
            }
        },
    )
}

/** Built-in study apps, and the ones the student added (tap to remove). */
@Composable
private fun StudyAppsDialog(onClose: () -> Unit) {
    val ctx = LocalContext.current
    val tick = rememberTick()
    val prefs = remember { Prefs(ctx) }
    val mine = remember(tick) { prefs.studyApps.toList() }
    val names = remember(tick) { runCatching { org.json.JSONObject(prefs.studyAppNames) }.getOrDefault(org.json.JSONObject()) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(tr("Apps that count as study", "Padhai wale apps")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Muted(tr("PDF readers, Drive, Docs, Kindle, Anki, Testbook, Unacademy, PW, Drishti and similar exam apps.", "PDF reader, Drive, Docs, Kindle, Anki, Testbook, Unacademy, PW, Drishti jaise exam apps."))
                if (mine.isNotEmpty()) {
                    Text(tr("Added by you", "Aapne jode"), fontWeight = FontWeight.Bold)
                    mine.forEach { pkg ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(names.optString(pkg, PhoneUse.label(ctx, pkg)), modifier = Modifier.weight(1f))
                            SmallTextButton(tr("Remove", "Hatayein")) { prefs.studyApps = prefs.studyApps - pkg }
                        }
                    }
                } else {
                    Muted(tr("Tap “It was for study” after using an app, and Utho offers to add it.", "App ke baad “Padhai ke liye tha” dabaiye, Utho use jodne ka poochhega."))
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text(tr("Done", "Ho gaya")) } },
    )
}

// ---------------------------------------------------------------- Bedtime

@Composable
fun BedtimeSettingsScreen(nav: Nav) {
    val ctx = LocalContext.current
    val tick = rememberTick()
    val prefs = remember { Prefs(ctx) }
    val on = remember(tick) { prefs.bedtimeOn }
    val sleep = remember(tick) { prefs.sleepMin }
    val nightOn = remember(tick) { prefs.journalReminderOn }
    val nightMin = remember(tick) { prefs.journalReminderMin }
    var pick by remember { mutableStateOf<String?>(null) }
    val ask = rememberAsk()
    ScreenScaffold(title = tr("Bedtime", "Sone ka time"), onBack = { nav.back() }) {
        UGroup {
            USwitchRow(tr("Put the phone down", "Phone rakh dein"), tr("At bedtime, then the alarm if it's still in use 5 minutes later", "Sone ke time, phir 5 minute baad bhi chala to alarm"), on, first = true, modifier = Modifier.testTag("bedSwitch")) {
                prefs.bedtimeOn = it
                Bedtime.schedule(ctx)
                com.riziuzi.utho.core.QuestionsAlarm.schedule(ctx)
                if (it) ask(listOf(Need.FULL_SCREEN, Need.OVERLAY))
            }
            if (on) URow(tr("Bedtime", "Sone ka time"), value = clockOfMin(ctx, sleep), onClick = { pick = "sleep" }, modifier = Modifier.testTag("bedTime"))
        }
        UGroup {
            USwitchRow(tr("Night check reminder", "Raat ke check ka reminder"), tr("To confirm the day's study and add your mood", "Din ki padhai confirm karne aur mood batane ke liye"), nightOn, first = true) {
                prefs.journalReminderOn = it
                AlarmScheduler.scheduleReminders(ctx)
            }
            if (nightOn) URow(tr("Time", "Time"), value = clockOfMin(ctx, nightMin), onClick = { pick = "night" })
        }
    }
    pick?.let { which ->
        val m = if (which == "sleep") sleep else nightMin
        TimeDialog(m / 60, m % 60, { pick = null }) { h, mm ->
            if (which == "sleep") {
                prefs.sleepMin = h * 60 + mm
                Bedtime.schedule(ctx)
                com.riziuzi.utho.core.QuestionsAlarm.schedule(ctx)
            } else {
                prefs.journalReminderMin = h * 60 + mm
                AlarmScheduler.scheduleReminders(ctx)
            }
            pick = null
        }
    }
}

// ---------------------------------------------------------------- Data & privacy

@Composable
fun DataPrivacyScreen(nav: Nav) {
    val ctx = LocalContext.current
    val lang = LocalLang.current
    val prefs = remember { Prefs(ctx) }
    var confirmDelete by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf<String?>(null) }
    var restoreText by remember { mutableStateOf<String?>(null) }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            val ok = runCatching { ctx.contentResolver.openOutputStream(uri)?.use { it.write(Store.get(ctx).exportJson().toByteArray()) } }.isSuccess
            msg = if (ok) lang.t2("Backup saved.", "Backup save ho gaya.") else lang.t2("Couldn't save the backup.", "Backup save nahi ho saka.")
        }
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val text = runCatching { ctx.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) } }.getOrNull()
            if (text == null || runCatching { org.json.JSONObject(text) }.isFailure) msg = lang.t2("That file isn't a Utho backup.", "Yeh file Utho ka backup nahi hai.")
            else restoreText = text
        }
    }
    ScreenScaffold(title = tr("Data & privacy", "Data aur privacy"), onBack = { nav.back() }) {
        UGroup {
            URow(tr("Back up to a file", "File mein backup"), first = true, onClick = { exporter.launch("utho-backup.json") })
            URow(tr("Restore from a file", "File se wapas laayein"), onClick = { importer.launch(arrayOf("application/json", "application/octet-stream", "text/*")) }, modifier = Modifier.testTag("restoreBackup"))
            URow(tr("Privacy policy", "Privacy policy"), onClick = { nav.go(Route.Privacy) }, modifier = Modifier.testTag("openPrivacy"))
        }
        msg?.let { Muted(it, Modifier.padding(horizontal = 4.dp)) }
        UGroup {
            URow(tr("Delete all data", "Saara data delete karein"), first = true, onClick = { confirmDelete = true }, modifier = Modifier.testTag("deleteAll"), end = RowEnd.NONE)
        }
        Muted(
            tr("Everything stays on this phone. Camera video and voice audio are never saved.", "Sab kuch isi phone par rehta hai. Camera video aur awaaz kabhi save nahi hote."),
            Modifier.padding(horizontal = 4.dp),
        )
    }
    restoreText?.let { text ->
        AlertDialog(
            onDismissRequest = { restoreText = null },
            title = { Text(tr("Restore this backup?", "Yeh backup wapas laayein?")) },
            text = { Text(tr("Your study history, journal and notes on this phone will be replaced. Settings stay as they are.", "Is phone ka padhai record, journal aur notes badal jaayenge. Settings waise hi rahengi.")) },
            confirmButton = {
                TextButton(onClick = {
                    val n = Store.get(ctx).importJson(text)
                    msg = if (n < 0) lang.t2("That file isn't a Utho backup.", "Yeh file Utho ka backup nahi hai.") else lang.t2("Restored: $n study sessions.", "Wapas aa gaya: $n study session.")
                    restoreText = null
                }, modifier = Modifier.testTag("restoreConfirm")) { Text(tr("Replace and restore", "Badlein aur laayein")) }
            },
            dismissButton = { TextButton(onClick = { restoreText = null }) { Text(tr("Cancel", "Cancel")) } },
        )
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(tr("Delete everything?", "Sab kuch delete karein?")) },
            text = { Text(tr("Study history, workouts, journal and settings will be removed from this phone. This can't be undone.", "Padhai, exercise, journal aur settings is phone se hat jaayengi. Yeh wapas nahi hoga.")) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    endStudy(ctx)
                    Store.get(ctx).clearAll()
                    prefs.clearAll()
                    com.riziuzi.utho.camera.PhotoTest.clear(ctx)
                    AlarmScheduler.rescheduleAll(ctx)
                    nav.reset(Route.Setup)
                }) { Text(tr("Delete", "Delete"), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(tr("Cancel", "Cancel")) } },
        )
    }
}

// ---------------------------------------------------------------- Testing & diagnostics (DEV)

/** Every test tool in one place. Hidden in a customer build ([Release.CUSTOMER]). */
@Composable
fun TestingScreen(nav: Nav) {
    val ctx = LocalContext.current
    val c = LocalUtho.current
    var popupSent by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }
    ScreenScaffold(title = tr("Testing & diagnostics", "Testing aur diagnostics"), onBack = { nav.back() }, actions = { DevTag() }) {
        Muted(tr("Hidden in the customer build. Each item here has a DEV label.", "Customer build mein chhupa rehta hai. Yahan har cheez par DEV label hai."), Modifier.padding(horizontal = 4.dp))
        DevLabel(tr("Permissions on this phone", "Is phone ki permissions"))
        AllowPanel(Needs.all(ctx), tr("All on", "Sab on"), {}, buttonTag = "testAllow")
        DevLabel(tr("Tests", "Tests"))
        UGroup {
            URow(
                tr("Check-in pop-up", "Check-in pop-up"), sub = if (popupSent) tr("Comes in 10 s. Lock the phone to see it on the lock screen.", "10 s mein aayega. Lock screen par dekhne ke liye phone lock karein.") else tr("Comes in 10 s, listens like a real one, saves nothing", "10 s mein aata hai, asli jaisa sunta hai, kuch save nahi"),
                first = true, minHeight = 60.dp, onClick = {
                    AlarmScheduler.scheduleTestPopup(ctx, 10_000L)
                    popupSent = true
                }, modifier = Modifier.testTag("testPopup"), lead = { DevTag() },
            )
            URow(tr("Bedtime", "Bedtime"), sub = tr("Countdown of 1 minute, then the alarm if the screen is on", "1 minute ka countdown, phir screen on ho to alarm"), minHeight = 60.dp, onClick = { Bedtime.start(ctx, 60_000L) }, lead = { DevTag() }, modifier = Modifier.testTag("testBedtime"))
            URow(tr("2-minute phone test", "2 minute ka phone test"), minHeight = 56.dp, onClick = { nav.go(Route.PhoneTest) }, lead = { DevTag() })
            URow(tr("Voice engines", "Voice engines"), sub = tr("Phone, Gemini and Sarvam side by side", "Phone, Gemini aur Sarvam saath mein"), minHeight = 60.dp, onClick = { nav.go(Route.VoiceTest) }, lead = { DevTag() }, modifier = Modifier.testTag("openVoiceTest"))
            URow(tr("What Utho has learned", "Utho ne kya seekha"), minHeight = 56.dp, onClick = { nav.go(Route.Learned) }, lead = { DevTag() })
        }
        DevLabel(tr("Reset", "Reset"))
        UGroup {
            URow(tr("Show tips again", "Tips phir dikhayein"), first = true, minHeight = 56.dp, onClick = { Tips.reset(ctx); note = "Tips reset" }, lead = { DevTag() })
            URow(tr("Add sample questions", "Sample sawaal jodein"), minHeight = 56.dp, onClick = { Questions.addSamples(ctx); note = "3 questions added" }, lead = { DevTag() })
            URow(tr("Show Get started again", "Get started phir dikhayein"), minHeight = 56.dp, onClick = { Prefs(ctx).getStartedHidden = false; Prefs(ctx).nightCheckSeen = false; note = "Get started shown" }, lead = { DevTag() })
            URow(tr("Run setup again", "Setup phir chalayein"), minHeight = 56.dp, onClick = { Prefs(ctx).introSeen = false; nav.reset(Route.Setup) }, lead = { DevTag() }, modifier = Modifier.testTag("rerunSetup"))
        }
        note?.let { Muted(it, Modifier.padding(horizontal = 4.dp)) }
        DevLabel(tr("Camera", "Camera"))
        PhotoTestCard()
        Text("Release.CUSTOMER = ${Release.CUSTOMER}", fontSize = 12.sp, color = c.muted, modifier = Modifier.padding(horizontal = 4.dp))
    }
}

@Composable
private fun DevLabel(text: String) {
    Row(Modifier.padding(start = 4.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(text, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = LocalUtho.current.muted)
        DevTag()
    }
}

// ---------------------------------------------------------------- the 2-minute phone test

/**
 * Shows that phone-use counting works on this phone: start, open any other app for over a minute, come back.
 * Utho then names the app it saw.
 */
@Composable
fun PhoneTestScreen(nav: Nav) {
    val ctx = LocalContext.current
    val c = LocalUtho.current
    val lang = LocalLang.current
    val resume = rememberResumeTick()
    var startedAt by remember { mutableLongStateOf(0L) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val access = remember(resume) { PhoneUse.hasAccess(ctx) }
    val ask = rememberAsk()
    LaunchedEffect(startedAt) {
        while (startedAt > 0) {
            now = System.currentTimeMillis()
            delay(1000)
        }
    }
    val seen = remember(resume, startedAt, now / 5000) {
        if (startedAt > 0 && access) runCatching { PhoneUse.distractions(ctx, startedAt, System.currentTimeMillis()) }.getOrDefault(emptyList()) else emptyList()
    }
    ScreenScaffold(title = tr("2-minute phone test", "2 minute ka phone test"), onBack = { nav.back() }) {
        if (!access) {
            CardBox(color = c.seccont) {
                Text(tr("Usage access is off", "Usage access off hai"), fontWeight = FontWeight.Bold, color = c.ink)
                Muted(tr("Without it Utho can't see other apps.", "Iske bina Utho doosre apps nahi dekh sakta."))
                UOutlineChip(tr("Allow", "Allow"), { ask(listOf(Need.USAGE)) })
            }
        }
        UGroup {
            listOf(
                tr("Tap Start below.", "Neeche Start dabaiye."),
                tr("Open any other app, like YouTube, for over a minute.", "Koi doosra app, jaise YouTube, ek minute se zyada kholein."),
                tr("Come back here.", "Yahan wapas aaiye."),
            ).forEachIndexed { i, s ->
                URow("${i + 1}. $s", first = i == 0, minHeight = 52.dp)
            }
        }
        when {
            startedAt == 0L -> BigButton(tr("Start", "Start"), { startedAt = System.currentTimeMillis() }, Modifier.testTag("phoneTestStart"), pill = true, enabled = access)
            seen.isNotEmpty() -> CardBox(color = c.okcont, modifier = Modifier.testTag("phoneTestOk")) {
                Text(tr("It works", "Kaam kar raha hai"), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = c.oktext)
                seen.forEach { g ->
                    Text(
                        tr("${g.label.ifBlank { "An app" }} open for ", "${g.label.ifBlank { "Ek app" }} khula raha ") + JournalWriter.seconds(((g.endMs - g.startMs) / 1000).toInt(), lang),
                        fontSize = 15.sp, color = c.ink,
                    )
                }
                Muted(tr("During study, this time isn't counted.", "Padhai ke time yeh time nahi gina jaata."))
            }
            else -> CardBox {
                val s = ((now - startedAt) / 1000).toInt()
                Text("%d:%02d".format(s / 60, s % 60), fontSize = 32.sp, fontWeight = FontWeight.Bold, color = c.ink)
                Muted(tr("Nothing seen yet. Use another app for over a minute, then come back.", "Abhi kuch nahi dikha. Doosra app ek minute se zyada chalaiye, phir wapas aaiye."))
            }
        }
    }
}
