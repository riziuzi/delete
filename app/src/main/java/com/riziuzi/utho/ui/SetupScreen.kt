package com.riziuzi.utho.ui

import com.riziuzi.utho.core.JournalWriter
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
        prefs.setupDone = true
        AlarmScheduler.scheduleWake(ctx)
        AlarmScheduler.scheduleReminders(ctx)
        onDone()
    }

    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { finish() }
    var showPrivacy by remember { mutableStateOf(false) }

    fun requestThenFinish() {
        val needed = mutableListOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= 33) needed += Manifest.permission.POST_NOTIFICATIONS
        val missing = needed.filter { ContextCompat.checkSelfPermission(ctx, it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isEmpty()) finish() else permLauncher.launch(missing.toTypedArray())
    }

    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding().navigationBarsPadding().imePadding(),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                for (i in 1..3) {
                    Box(
                        Modifier.width(28.dp).height(6.dp).clip(RoundedCornerShape(3.dp))
                            .background(if (i <= step) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline),
                    )
                }
            }
            Segmented(
                listOf(Lang.EN to "English", Lang.HI to "Hinglish"), lang,
                { l -> prefs.lang = l },
                Modifier.width(180.dp),
            )
        }

        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text("Utho", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
            when (step) {
                1 -> {
                    Text(
                        tr("Which exam are you preparing for?", "Aap kis exam ki taiyari kar rahe hain?"),
                        style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
                    )
                    OutlinedTextField(
                        value = name, onValueChange = { name = it },
                        label = { Text(tr("Your name", "Aapka naam")) }, singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("nameField"),
                    )
                    val exams = Exams.all
                    exams.chunked(2).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            row.forEach { e ->
                                OptionTile(
                                    text = e.name,
                                    selected = e.key == examKey,
                                    onClick = { examKey = e.key },
                                    modifier = Modifier.weight(1f),
                                    minHeight = 56.dp,
                                )
                            }
                            if (row.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                    Text(tr("Exam date (optional)", "Exam ki date (zaroori nahi)"), fontWeight = FontWeight.SemiBold)
                    SecondButton(
                        if (examDate >= 0) LocalDate.ofEpochDay(examDate).format(dateFormatter(lang, "d MMMM yyyy")) else tr("Pick a date", "Date chunein"),
                        { showDate = true },
                    )
                }
                2 -> {
                    Text(tr("Your subjects", "Aapke subjects"), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Muted(
                        tr(
                            "When you say what you studied, the app files it under one of these.",
                            "Aap jo padhai bataenge, app use inmein se kisi subject mein rakhega.",
                        ),
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        currentSubjects().forEach { s ->
                            InputChip(
                                selected = false,
                                onClick = {
                                    subjects = currentSubjects() - s
                                    subjectsTouched = true
                                },
                                label = { Text(s, fontSize = 15.sp) },
                                trailingIcon = { Icon(Icons.Filled.Close, contentDescription = tr("Remove", "Hatayein"), Modifier.size(18.dp)) },
                                modifier = Modifier.heightIn(min = 40.dp),
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = newSubject, onValueChange = { newSubject = it },
                            label = { Text(tr("Add a subject", "Subject jodein")) }, singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = {
                            if (newSubject.isNotBlank()) {
                                subjects = currentSubjects() + newSubject.trim()
                                subjectsTouched = true
                                newSubject = ""
                            }
                        }) { Icon(Icons.Filled.Add, contentDescription = tr("Add", "Jodein")) }
                    }
                    Box(Modifier.testTag("setupGoal")) {
                        NavRow(tr("Daily study goal", "Roz ka padhai target"), JournalWriter.duration(goalMin, lang), { pickGoal = true })
                    }
                }
                3 -> {
                    Text(tr("Morning alarm", "Subah ka alarm"), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Muted(
                        tr(
                            "It keeps ringing until the camera counts your exercise. You can change this any time.",
                            "Jab tak camera aapki exercise nahi ginta, alarm bajta rahega. Ise kabhi bhi badal sakte hain.",
                        ),
                    )
                    CardBox {
                        ToggleRow(tr("Turn on wake-up alarm", "Alarm on karein"), null, alarmOn) { alarmOn = it }
                        if (alarmOn) {
                            Divider()
                            NavRow(tr("Time", "Time"), clockText(hour, minute), { showTime = true })
                        }
                    }
                    if (alarmOn) {
                        Text(tr("To stop it, do", "Band karne ke liye karein"), fontWeight = FontWeight.SemiBold)
                        ExerciseGrid(exercise) { exercise = it }
                    }
                    // What Utho uses, said plainly before Android asks (Google Play's "prominent disclosure").
                    CardBox(modifier = Modifier.testTag("setupDisclosure")) {
                        Text(tr("What Utho uses", "Utho kya use karta hai"), fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                        Text(
                            tr(
                                "• Camera: counts your push-ups live. Frames are not saved.",
                                "• Camera: push-up live ginta hai. Kuch save nahi hota.",
                            ),
                            fontSize = 15.sp,
                        )
                        Text(
                            tr(
                                "• Microphone: hears your check-in answers (“Kya padha?”) for a few seconds. Only the text is kept; sound is never saved.",
                                "• Mic: check-in ka jawaab (“Kya padha?”) kuch second sunta hai. Sirf text rehta hai; awaaz kabhi save nahi hoti.",
                            ),
                            fontSize = 15.sp,
                        )
                        Text(
                            tr("• Notifications: the alarm, check-ins and the study timer.", "• Notification: alarm, check-in aur study timer."),
                            fontSize = 15.sp,
                        )
                        Muted(
                            tr(
                                "Everything stays on this phone. Next, Android asks for each one; you can say no and turn them on later.",
                                "Sab kuch isi phone par rehta hai. Ab Android har ek ke liye poochega; mana kar sakte hain aur baad mein on kar sakte hain.",
                            ),
                        )
                        Box(Modifier.testTag("setupPrivacy")) {
                            SmallTextButton(tr("Read the privacy policy", "Privacy policy padhein")) { showPrivacy = true }
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        Row(Modifier.fillMaxWidth().padding(20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (step > 1) SecondButton(tr("Back", "Peeche"), { step-- }, Modifier.weight(1f))
            BigButton(
                if (step < 3) tr("Continue", "Aage") else tr("Agree and finish", "Theek hai, shuru karein"),
                { if (step < 3) step++ else requestThenFinish() },
                Modifier.weight(1f),
            )
        }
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
