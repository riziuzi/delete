package com.riziuzi.utho.ui

import com.riziuzi.utho.core.JournalWriter
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.riziuzi.utho.alarm.AlarmScheduler
import com.riziuzi.utho.core.Exercise
import com.riziuzi.utho.core.Lang
import com.riziuzi.utho.data.Exams
import com.riziuzi.utho.data.Prefs
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Dates use English month and day names in both English and Hinglish. */
@Suppress("UNUSED_PARAMETER")
fun dateFormatter(lang: Lang, pattern: String): DateTimeFormatter = DateTimeFormatter.ofPattern(pattern, Locale.ENGLISH)

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun SetupScreen(onDone: () -> Unit) {
    val ctx = LocalContext.current
    val prefs = remember { Prefs(ctx) }
    val lang = LocalLang.current
    var step by remember { mutableIntStateOf(1) }

    var name by remember { mutableStateOf(prefs.name) }
    var examKey by remember { mutableStateOf(prefs.exam) }
    var examDate by remember { mutableLongStateOf(prefs.examDate) }
    var subjects by remember { mutableStateOf(prefs.subjects) }
    var subjectsTouched by remember { mutableStateOf(prefs.subjects.isNotEmpty()) }
    var goalMin by remember { mutableIntStateOf(prefs.dailyGoalMin) }
    var pickGoal by remember { mutableStateOf(false) }
    var alarmOn by remember { mutableStateOf(true) }
    var hour by remember { mutableIntStateOf(prefs.alarmHour) }
    var minute by remember { mutableIntStateOf(prefs.alarmMinute) }
    var exercise by remember { mutableStateOf(prefs.exercise) }
    var days by remember { mutableIntStateOf(prefs.alarmDays) }
    var editSubjects by remember { mutableStateOf(false) }
    var tryCheckIn by remember { mutableStateOf(false) }
    var showDate by remember { mutableStateOf(false) }
    var showTime by remember { mutableStateOf(false) }
    var newSubject by remember { mutableStateOf("") }

    fun defaultSubjects(): List<String> {
        val e = Exams.byKey(examKey)
        return e.subjects
    }

    fun currentSubjects(): List<String> = if (subjectsTouched) subjects else defaultSubjects()

    fun finish() {
        prefs.name = name
        prefs.exam = examKey
        prefs.examDate = examDate
        prefs.subjects = currentSubjects()
        prefs.dailyGoalMin = goalMin
        prefs.alarmEnabled = alarmOn
        prefs.alarmHour = hour
        prefs.alarmMinute = minute
        prefs.exercise = exercise
        prefs.alarmTarget = if (exercise.isHold) 60 else 40
        prefs.alarmDays = days
        prefs.setupDone = true
        AlarmScheduler.scheduleWake(ctx)
        AlarmScheduler.scheduleReminders(ctx)
        onDone()
    }

    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        finish()
        if (tryCheckIn) runCatching { ctx.startActivity(CheckInActivity.testIntent(ctx)) }
    }
    var showPrivacy by remember { mutableStateOf(false) }

    fun requestThenFinish() {
        val needed = mutableListOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= 33) needed += Manifest.permission.POST_NOTIFICATIONS
        val missing = needed.filter { ContextCompat.checkSelfPermission(ctx, it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isEmpty()) {
            finish()
            if (tryCheckIn) runCatching { ctx.startActivity(CheckInActivity.testIntent(ctx)) }
        } else {
            permLauncher.launch(missing.toTypedArray())
        }
    }

    val c = LocalUtho.current
    Column(Modifier.fillMaxSize().background(c.bg).statusBarsPadding().navigationBarsPadding().imePadding()) {
        // Three dashes for the steps; the language switch on the first step, "Step n of 3" after.
        Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 22.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                for (i in 1..3) Box(Modifier.size(28.dp, 6.dp).clip(RoundedCornerShape(3.dp)).background(if (i <= step) c.afill else c.out))
            }
            if (step == 1) {
                Segmented(listOf(Lang.EN to "English", Lang.HI to "Hinglish"), lang, { l -> prefs.lang = l }, Modifier.width(170.dp), height = 36.dp, fontSize = 13)
            } else {
                Text(tr("Step $step of 3", "Step $step / 3"), fontSize = 13.sp, color = c.muted)
            }
        }

        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Spacer(Modifier.height(18.dp))
            val (title, sub) = when (step) {
                1 -> tr("Let's set up Utho", "Chaliye Utho set karein") to tr("Three quick steps. You can change all of it later in You.", "Teen chhote step. Sab kuch baad mein You mein badal sakte hain.")
                2 -> tr("Your day", "Aapka din") to tr("How long you want to study, and when Utho should wake you.", "Kitna padhna hai, aur Utho aapko kab uthaye.")
                else -> tr("Try your first check-in", "Pehla check-in try karein") to tr("While you study, Utho asks what you studied. You just answer out loud.", "Padhai ke beech Utho poochhta hai kya padha. Aap bas bol kar jawaab dein.")
            }
            Text(title, fontSize = 30.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold, color = c.ink)
            Text(sub, fontSize = 16.sp, lineHeight = 24.sp, color = c.muted)
            Spacer(Modifier.height(10.dp))
            when (step) {
                1 -> {
                    FieldLabel(tr("Your name", "Aapka naam"))
                    OutlinedTextField(
                        value = name, onValueChange = { name = it }, singleLine = true, shape = RoundedCornerShape(14.dp),
                        textStyle = androidx.compose.ui.text.TextStyle(fontSize = 17.sp, color = c.ink),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("nameField"),
                    )
                    Spacer(Modifier.height(8.dp))
                    FieldLabel(tr("Preparing for", "Kiski taiyari"))
                    Exams.all.chunked(2).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            row.forEach { e ->
                                OptionTile(text = e.name, selected = e.key == examKey, onClick = { examKey = e.key }, modifier = Modifier.weight(1f), minHeight = 60.dp)
                            }
                            if (row.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    FieldLabel(tr("Exam date", "Exam ki date"))
                    Row(
                        Modifier.fillMaxWidth().height(64.dp).clip(RoundedCornerShape(14.dp)).background(c.surf).border(1.dp, c.out, RoundedCornerShape(14.dp))
                            .clickable { showDate = true }.padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(UIcons.cal, contentDescription = null, tint = c.atext, modifier = Modifier.size(22.dp))
                        Column(Modifier.weight(1f)) {
                            if (examDate >= 0) {
                                val d = LocalDate.ofEpochDay(examDate)
                                val left = java.time.temporal.ChronoUnit.DAYS.between(LocalDate.now(), d).coerceAtLeast(0)
                                Text(d.format(dateFormatter(lang, "EEE, d MMM yyyy")), fontSize = 17.sp, color = c.ink)
                                Text(tr("$left days left", "$left din baaki"), fontSize = 13.sp, color = c.muted)
                            } else {
                                Text(tr("Pick a date", "Date chunein"), fontSize = 17.sp, color = c.ink)
                                Text(tr("Optional", "Zaroori nahi"), fontSize = 13.sp, color = c.muted)
                            }
                        }
                        Text(tr("Change", "Badlein"), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = c.atext)
                    }
                    Spacer(Modifier.height(4.dp))
                    UGroup {
                        URow(
                            tr("Subjects", "Subjects"), sub = currentSubjects().take(4).joinToString(", ") + if (currentSubjects().size > 4) " +${currentSubjects().size - 4}" else "",
                            first = true, onClick = { editSubjects = true }, modifier = Modifier.testTag("setupSubjects"),
                        )
                    }
                }
                2 -> {
                    // Study each day: a stepper and three quick picks.
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(c.surf).border(1.dp, c.line, RoundedCornerShape(18.dp)).padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(tr("Study each day", "Roz padhai"), fontSize = 17.sp, fontWeight = FontWeight.Bold, color = c.ink, modifier = Modifier.weight(1f).testTag("setupGoal"))
                            RoundStep(UIcons.minus, "Less") { goalMin = (goalMin - 30).coerceAtLeast(30) }
                            Text(JournalWriter.duration(goalMin, Lang.EN), fontSize = 26.sp, fontWeight = FontWeight.Bold, color = c.atext, modifier = Modifier.padding(horizontal = 10.dp).widthIn(min = 44.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                            RoundStep(UIcons.plus, "More") { goalMin = (goalMin + 30).coerceAtMost(16 * 60) }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(Triple(tr("Working", "Job ke saath"), 240, false), Triple(tr("Full-time", "Full-time"), 480, false), Triple(tr("My own", "Apna"), -1, true)).forEach { (label, min, own) ->
                                val on = if (own) goalMin != 240 && goalMin != 480 else goalMin == min
                                Column(
                                    Modifier.weight(1f).height(56.dp).clip(RoundedCornerShape(14.dp)).background(if (on) c.acont else c.surf)
                                        .border(if (on) 2.dp else 1.dp, if (on) c.afill else c.out, RoundedCornerShape(14.dp))
                                        .clickable { if (own) pickGoal = true else goalMin = min },
                                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(1.dp, Alignment.CenterVertically),
                                ) {
                                    Text(label, fontSize = 13.sp, color = c.muted)
                                    Text(if (own) JournalWriter.duration(goalMin, Lang.EN) else "${min / 60} h", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = c.ink)
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    // Wake me up at: switch, time, days, and what stops it.
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(c.surf).border(1.dp, c.line, RoundedCornerShape(18.dp)).padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Row(Modifier.toggleable(alarmOn, role = androidx.compose.ui.semantics.Role.Switch) { alarmOn = it }, verticalAlignment = Alignment.CenterVertically) {
                            Text(tr("Wake me up at", "Mujhe uthayein"), fontSize = 17.sp, fontWeight = FontWeight.Bold, color = c.ink, modifier = Modifier.weight(1f))
                            USwitch(alarmOn)
                        }
                        if (alarmOn) {
                            val is24 = android.text.format.DateFormat.is24HourFormat(ctx)
                            Row(Modifier.clickable { showTime = true }, verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("%d:%02d".format(if (is24) hour else (hour + 11) % 12 + 1, minute), fontSize = 44.sp, lineHeight = 48.sp, fontWeight = FontWeight.Bold, color = c.ink)
                                if (!is24) Text(if (hour < 12) "AM" else "PM", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = c.ink, modifier = Modifier.padding(bottom = 6.dp))
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                listOf("M", "T", "W", "T", "F", "S", "S").forEachIndexed { i, n ->
                                    val on = days and (1 shl i) != 0
                                    Box(
                                        Modifier.size(38.dp).clip(CircleShape).background(if (on) c.afill else c.surf)
                                            .then(if (on) Modifier else Modifier.border(1.dp, c.out, CircleShape))
                                            .clickable { days = days xor (1 shl i) },
                                        contentAlignment = Alignment.Center,
                                    ) { Text(n, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = if (on) androidx.compose.ui.graphics.Color.White else c.muted) }
                                }
                            }
                            Segmented(Exercise.entries.map { it to exerciseShort(it) }, exercise, { exercise = it }, Modifier.fillMaxWidth(), height = 40.dp, fontSize = 13)
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(UIcons.camera, contentDescription = null, tint = c.muted, modifier = Modifier.size(18.dp))
                                Text(
                                    if (exercise.isHold) tr("Stops after a 60-second plank in front of the camera", "Camera ke saamne 60 second ke plank ke baad band")
                                    else tr("Stops after 40 ${JournalWriter.exerciseName(exercise, Lang.EN)} in front of the camera", "Camera ke saamne 40 ${JournalWriter.exerciseName(exercise, Lang.HI)} ke baad band"),
                                    fontSize = 14.sp, lineHeight = 20.sp, color = c.muted,
                                )
                            }
                        }
                    }
                }
                3 -> {
                    // The mic, as on the board.
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Column(
                            Modifier.size(200.dp).clip(CircleShape).background(c.acont),
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
                        ) {
                            Box(Modifier.size(84.dp).clip(CircleShape).background(c.afill), contentAlignment = Alignment.Center) {
                                Icon(UIcons.mic, contentDescription = null, tint = androidx.compose.ui.graphics.Color.White, modifier = Modifier.size(36.dp))
                            }
                            Row(Modifier.height(30.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                listOf(8 to 0.35f, 14 to 0.5f, 24 to 0.8f, 18 to 0.7f, 30 to 1f, 20 to 0.8f, 12 to 0.55f, 16 to 0.6f, 8 to 0.35f).forEach { (h, o) ->
                                    Box(Modifier.size(6.dp, h.dp).clip(RoundedCornerShape(3.dp)).background(c.afill.copy(alpha = o)))
                                }
                            }
                        }
                    }
                    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(tr("Say something like", "Kuch aisa boliye"), fontSize = 14.sp, color = c.muted)
                        Text(tr("“Polity, Articles 14 to 18”", "“Polity, Article 14 se 18”"), fontSize = 20.sp, lineHeight = 28.sp, fontWeight = FontWeight.Medium, color = c.ink)
                    }
                    // What Utho uses, said plainly before Android asks (Google Play's "prominent disclosure").
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.surf).border(1.dp, c.line, RoundedCornerShape(16.dp))
                            .padding(horizontal = 16.dp, vertical = 14.dp).testTag("setupDisclosure"),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(tr("What Utho uses", "Utho kya use karta hai"), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = c.ink)
                        UseLine(UIcons.mic, tr("Microphone: hears your check-in answers for a few seconds. Only the text is kept; sound is never saved, and no Google sounds play.", "Mic: check-in ka jawaab kuch second sunta hai. Sirf text rehta hai; awaaz kabhi save nahi hoti, Google ki awaaz nahi bajti."))
                        UseLine(UIcons.camera, tr("Camera: counts your push-ups live. Frames are not saved.", "Camera: push-up live ginta hai. Kuch save nahi hota."))
                        UseLine(UIcons.bell, tr("Notifications: the alarm, check-ins and the study timer.", "Notification: alarm, check-in aur study timer."))
                        Text(
                            tr("Everything stays on this phone. Next, Android asks for each one; you can say no and turn them on later.", "Sab kuch isi phone par rehta hai. Ab Android har ek ke liye poochega; mana kar sakte hain aur baad mein on kar sakte hain."),
                            fontSize = 13.sp, lineHeight = 19.sp, color = c.muted,
                        )
                        Box(Modifier.testTag("setupPrivacy")) {
                            SmallTextButton(tr("Read the privacy policy", "Privacy policy padhein")) { showPrivacy = true }
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        if (step < 3) {
            Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 24.dp, top = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (step > 1) SecondButton(tr("Back", "Peeche"), { step-- }, Modifier.weight(1f))
                BigButton(tr("Next", "Aage"), { step++ }, Modifier.weight(2f).testTag("setupNext"))
            }
        } else {
            Column(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 20.dp, top = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                BigButton(tr("Allow and try a check-in", "Allow karein aur try karein"), {
                    tryCheckIn = true
                    requestThenFinish()
                }, Modifier.testTag("setupTry"))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { SmallTextButton(tr("Back", "Peeche")) { step-- } }
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { SmallTextButton(tr("Agree and finish", "Theek hai, shuru karein")) { requestThenFinish() } }
                }
            }
        }
    }

    if (editSubjects) {
        SubjectsDialog(currentSubjects(), {
            subjects = it
            subjectsTouched = true
        }) { editSubjects = false }
    }

    if (showPrivacy) {
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { showPrivacy = false },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                PrivacyScreen { showPrivacy = false }
            }
        }
    }

    if (pickGoal) {
        DurationDialog(
            tr("Daily study goal", "Roz ka padhai target"), goalMin * 60, hours = true, minSec = 15 * 60, maxSec = 16 * 3600,
            note = null, onDismiss = { pickGoal = false }, seconds = false,
        ) {
            goalMin = it / 60
            pickGoal = false
        }
    }
    if (showDate) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = if (examDate >= 0) LocalDate.ofEpochDay(examDate).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() else null,
        )
        DatePickerDialog(
            onDismissRequest = { showDate = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { examDate = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toEpochDay() }
                    showDate = false
                }) { Text(tr("OK", "OK")) }
            },
            dismissButton = { TextButton(onClick = { showDate = false }) { Text(tr("Cancel", "Cancel")) } },
        ) { DatePicker(state = state) }
    }
    if (showTime) {
        TimeDialog(hour, minute, { showTime = false }) { h, m ->
            hour = h
            minute = m
            showTime = false
        }
    }
}

@Composable
private fun FieldLabel(text: String) {
    Text(text, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = LocalUtho.current.ink)
}

@Composable
private fun UseLine(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    val c = LocalUtho.current
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(icon, contentDescription = null, tint = c.atext, modifier = Modifier.size(22.dp))
        Text(text, fontSize = 14.sp, lineHeight = 21.sp, color = c.body)
    }
}

@Composable
private fun RoundStep(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    val c = LocalUtho.current
    Box(
        Modifier.size(40.dp).clip(CircleShape).background(c.surf).border(1.dp, c.out, CircleShape)
            .clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = null, tint = c.ink, modifier = Modifier.size(20.dp)) }
}

@Composable
fun Stepper(value: String, onMinus: () -> Unit, onPlus: () -> Unit) {
    val c = LocalUtho.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        listOf(false, true).forEach { plus ->
            if (plus) Text(value, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = c.ink, modifier = Modifier.widthIn(min = 44.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            Box(
                Modifier.size(44.dp).clip(CircleShape).background(c.surf).border(1.dp, c.out, CircleShape)
                    .clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = if (plus) onPlus else onMinus)
                    .semantics { contentDescription = if (plus) "More" else "Fewer" },
                contentAlignment = Alignment.Center,
            ) { Icon(if (plus) UIcons.plus else UIcons.minus, contentDescription = null, tint = c.ink, modifier = Modifier.size(22.dp)) }
        }
    }
}

/** Short exercise names for the board's segmented picker. */
@Composable
fun exerciseShort(e: Exercise): String = when (e) {
    Exercise.PUSHUP -> tr("Push-ups", "Push-ups")
    Exercise.SQUAT -> tr("Squats", "Squats")
    Exercise.JUMPING_JACK -> tr("Jacks", "Jacks")
    Exercise.PLANK -> tr("Plank", "Plank")
}

@Composable
fun exerciseLabel(e: Exercise): String = when (e) {
    Exercise.PUSHUP -> tr("Push-ups", "Push-ups")
    Exercise.SQUAT -> tr("Squats", "Squats")
    Exercise.JUMPING_JACK -> tr("Jumping jacks", "Jumping jacks")
    Exercise.PLANK -> tr("Plank", "Plank")
}

@Composable
fun ExerciseGrid(selected: Exercise, onPick: (Exercise) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Exercise.entries.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { e ->
                    OptionTile(
                        text = exerciseLabel(e),
                        sub = if (e.isHold) tr("Hold for a set time", "Set time tak ruke rahein") else tr("Camera counts reps", "Camera ginta hai"),
                        selected = e == selected,
                        onClick = { onPick(e) },
                        modifier = Modifier.weight(1f),
                        minHeight = 64.dp,
                    )
                }
            }
        }
    }
}
