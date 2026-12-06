package com.riziuzi.utho.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.riziuzi.utho.alarm.AlarmScheduler
import com.riziuzi.utho.alarm.Bedtime
import com.riziuzi.utho.core.CheckIn
import com.riziuzi.utho.core.Exercise
import com.riziuzi.utho.core.JournalWriter
import com.riziuzi.utho.core.Lang
import com.riziuzi.utho.data.Exams
import com.riziuzi.utho.data.Plan
import com.riziuzi.utho.data.PlanBlock
import com.riziuzi.utho.data.Prefs
import com.riziuzi.utho.data.Store
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Dates use English month and day names in both English and Hinglish. */
@Suppress("UNUSED_PARAMETER")
fun dateFormatter(lang: Lang, pattern: String): DateTimeFormatter = DateTimeFormatter.ofPattern(pattern, Locale.ENGLISH)

private enum class Step { INTRO, EXAM, DAY, ALLOW, TRY, READY }

/** Usual study times offered in setup; each becomes a study plan block. */
private data class Slot(val start: Int, val end: Int)

private val SLOTS = listOf(Slot(5 * 60, 8 * 60), Slot(9 * 60, 12 * 60), Slot(14 * 60, 17 * 60), Slot(18 * 60, 21 * 60), Slot(21 * 60, 23 * 60))

/** "5–8 AM", "9 AM–12 PM"; "05:00–08:00" on a 24-hour phone. */
fun spanText(startMin: Int, endMin: Int, is24: Boolean): String {
    if (is24) return "%02d:%02d–%02d:%02d".format(startMin / 60, startMin % 60, endMin / 60 % 24, endMin % 60)
    fun h(m: Int) = (m / 60 % 12).let { if (it == 0) 12 else it }.toString() + if (m % 60 != 0) ":%02d".format(m % 60) else ""
    fun ap(m: Int) = if (m / 60 % 24 < 12) "AM" else "PM"
    return if (ap(startMin) == ap(endMin)) "${h(startMin)}–${h(endMin)} ${ap(endMin)}" else "${h(startMin)} ${ap(startMin)}–${h(endMin)} ${ap(endMin)}"
}

/**
 * One-time setup, about two minutes: the intro (skippable), the exam, the day on one screen, one "Allow all",
 * one try of a check-in, and "Everything is ready". Nothing is asked again after this, except for a feature
 * the student turns on later or a switch she turns off in Android.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun SetupScreen(onDone: () -> Unit) {
    val ctx = LocalContext.current
    val prefs = remember { Prefs(ctx) }
    val lang = LocalLang.current
    val c = LocalUtho.current
    val is24 = android.text.format.DateFormat.is24HourFormat(ctx)
    var step by rememberSaveable { mutableStateOf(if (prefs.introSeen) Step.EXAM else Step.INTRO) }

    // ---- what the student picks (pre-filled from an earlier setup)
    var name by rememberSaveable { mutableStateOf(prefs.name) }
    var examKey by rememberSaveable { mutableStateOf(prefs.exam) }
    var examDate by rememberSaveable { mutableLongStateOf(prefs.examDate) }
    var goalMin by rememberSaveable { mutableIntStateOf(prefs.dailyGoalMin) }
    val oldBlocks = remember { Plan.blocks(ctx) }
    var slots by rememberSaveable {
        mutableStateOf(
            if (!prefs.setupDone && oldBlocks.isEmpty()) listOf(1, 3)
            else SLOTS.indices.filter { i -> oldBlocks.any { it.startMin == SLOTS[i].start && it.endMin == SLOTS[i].end } },
        )
    }
    var alarmOn by rememberSaveable { mutableStateOf(if (prefs.setupDone) prefs.alarmEnabled else true) }
    var hour by rememberSaveable { mutableIntStateOf(prefs.alarmHour) }
    var minute by rememberSaveable { mutableIntStateOf(prefs.alarmMinute) }
    var exercise by rememberSaveable { mutableStateOf(prefs.exercise) }
    var bedOn by rememberSaveable { mutableStateOf(prefs.bedtimeOn) }
    var sleepMin by rememberSaveable { mutableIntStateOf(prefs.sleepMin) }
    var stand by rememberSaveable { mutableStateOf(prefs.deskCheckOn) }
    var showDate by remember { mutableStateOf(false) }
    var pickTime by remember { mutableStateOf<String?>(null) }
    var showPrivacy by remember { mutableStateOf(false) }
    var tryFrom by rememberSaveable { mutableLongStateOf(0L) }

    fun saveExam() {
        prefs.name = name
        if (prefs.exam != examKey || prefs.subjects.isEmpty()) prefs.subjects = Exams.byKey(examKey).subjects
        prefs.exam = examKey
        prefs.examDate = examDate
    }

    fun saveDay() {
        prefs.dailyGoalMin = goalMin
        val kept = oldBlocks.filter { b -> SLOTS.none { it.start == b.startMin && it.end == b.endMin } }
        val picked = slots.sorted().map { SLOTS[it] }.map { PlanBlock(it.start, it.end, "") }
        Plan.save(ctx, (kept + picked).sortedBy { it.startMin })
        prefs.planAutoStart = (kept + picked).isNotEmpty()
        prefs.alarmEnabled = alarmOn
        prefs.alarmHour = hour
        prefs.alarmMinute = minute
        if (prefs.exercise != exercise) {
            prefs.exercise = exercise
            prefs.alarmTarget = if (exercise.isHold) 60 else 40
        }
        prefs.bedtimeOn = bedOn
        prefs.sleepMin = sleepMin
        prefs.deskCheckOn = stand
        if (stand) prefs.deskConsent = true
        prefs.checkInOn = true
        prefs.trackPhoneUse = true
        prefs.trackStill = true
    }

    fun finish() {
        prefs.micConsent = true
        prefs.usageConsent = true
        prefs.introSeen = true
        Needs.rememberGranted(ctx)
        prefs.setupDone = true
        AlarmScheduler.scheduleWake(ctx)
        AlarmScheduler.scheduleReminders(ctx)
        AlarmScheduler.schedulePlan(ctx)
        Bedtime.schedule(ctx)
        onDone()
    }

    if (step == Step.INTRO) {
        IntroScreen {
            prefs.introSeen = true
            step = Step.EXAM
        }
        return
    }

    BackHandler(enabled = step != Step.EXAM && step != Step.READY) {
        step = when (step) {
            Step.DAY -> Step.EXAM
            Step.ALLOW -> Step.DAY
            Step.TRY -> Step.ALLOW
            else -> step
        }
    }

    val noteLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { step = Step.READY }
    // What "Allow all" walks through; worked out once the day's choices are saved.
    val needs = remember(step == Step.ALLOW) { Needs.all(ctx) }
    val allow = rememberAllow(needs)

    Column(Modifier.fillMaxSize().background(c.bg).statusBarsPadding().navigationBarsPadding().imePadding()) {
        // Four dashes for the steps; the language switch on the first one.
        if (step != Step.READY) {
            val n = when (step) { Step.EXAM -> 1; Step.DAY -> 2; Step.ALLOW -> 3; else -> 4 }
            Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 16.dp, top = 18.dp).heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    for (i in 1..4) Box(Modifier.size(28.dp, 6.dp).clip(RoundedCornerShape(3.dp)).background(if (i <= n) c.afill else c.out))
                    Spacer(Modifier.width(6.dp))
                    Text(tr("$n of 4", "$n / 4"), fontSize = 13.sp, color = c.muted)
                }
                when (step) {
                    Step.EXAM -> Segmented(listOf(Lang.EN to "English", Lang.HI to "Hinglish"), lang, { l -> prefs.lang = l }, Modifier.width(170.dp), height = 36.dp, fontSize = 13)
                    Step.TRY -> SmallTextButton(tr("Skip", "Skip")) { step = Step.READY }
                    else -> {}
                }
            }
        }

        Column(
            // Each step starts at its top.
            Modifier.weight(1f).verticalScroll(remember(step) { androidx.compose.foundation.ScrollState(0) }).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Spacer(Modifier.height(10.dp))
            when (step) {
                Step.EXAM -> {
                    Title(tr("What are you preparing for?", "Kis exam ki taiyari?"), tr("Utho sets your subjects from this.", "Isi se Utho aapke subjects set karta hai."))
                    Exams.all.chunked(2).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            row.forEach { e ->
                                OptionTile(text = e.name, selected = e.key == examKey, onClick = { examKey = e.key }, modifier = Modifier.weight(1f), minHeight = 54.dp)
                            }
                            if (row.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth().height(64.dp).clip(RoundedCornerShape(14.dp)).background(c.surf).border(1.dp, c.out, RoundedCornerShape(14.dp))
                            .clickable { showDate = true }.padding(horizontal = 16.dp).testTag("setupDate"),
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
                                Text(tr("Exam date", "Exam ki date"), fontSize = 17.sp, color = c.ink)
                                Text(tr("Optional", "Zaroori nahi"), fontSize = 13.sp, color = c.muted)
                            }
                        }
                        Text(if (examDate >= 0) tr("Change", "Badlein") else tr("Add", "Jodein"), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = c.atext)
                    }
                    Text(tr("What should Utho call you?", "Utho aapko kya bulaye?"), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = c.ink, modifier = Modifier.padding(top = 4.dp))
                    OutlinedTextField(
                        value = name, onValueChange = { name = it }, singleLine = true, shape = RoundedCornerShape(14.dp),
                        placeholder = { Text(tr("Your name (optional)", "Aapka naam (zaroori nahi)"), color = c.muted) },
                        textStyle = androidx.compose.ui.text.TextStyle(fontSize = 17.sp, color = c.ink),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("nameField"),
                    )
                }

                Step.DAY -> {
                    Title(tr("Your day", "Aapka din"), tr("Change anything, or just tap Next.", "Kuch bhi badlein, ya bas Next dabaiye."))
                    DayCard(tr("Study each day", "Roz padhai")) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(JournalWriter.duration(goalMin, Lang.EN), fontSize = 28.sp, fontWeight = FontWeight.Bold, color = c.atext, modifier = Modifier.weight(1f).testTag("setupGoal"))
                            Stepper("", { goalMin = (goalMin - 30).coerceAtLeast(30) }, { goalMin = (goalMin + 30).coerceAtMost(16 * 60) })
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(Triple(tr("With a job", "Job ke saath"), 240, "goal4"), Triple(tr("Most days", "Zyaadatar"), 360, "goal6"), Triple(tr("Full-time", "Full-time"), 480, "goal8")).forEach { (label, m, tag) ->
                                val on = goalMin == m
                                Column(
                                    Modifier.weight(1f).height(54.dp).clip(RoundedCornerShape(14.dp)).background(if (on) c.acont else c.surf)
                                        .border(if (on) 2.dp else 1.dp, if (on) c.afill else c.out, RoundedCornerShape(14.dp))
                                        .clickable { goalMin = m }.testTag(tag),
                                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(1.dp, Alignment.CenterVertically),
                                ) {
                                    Text(label, fontSize = 12.sp, color = c.muted, maxLines = 1)
                                    Text("${m / 60} h", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = c.ink)
                                }
                            }
                        }
                    }
                    DayCard(tr("Usual study times", "Aam taur par padhai ka time")) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            SLOTS.forEachIndexed { i, s ->
                                UChip(spanText(s.start, s.end, is24), i in slots, { slots = if (i in slots) slots - i else slots + i }, Modifier.testTag("slot-$i"))
                            }
                        }
                        Muted(tr("In these hours the timer starts by itself when the phone lies still.", "In ghanton mein phone shaant rakhte hi timer apne aap shuru."))
                    }
                    DayCard(tr("Wake-up alarm", "Subah ka alarm"), on = alarmOn, onSwitch = { alarmOn = it }, tag = "setupAlarm") {
                        if (alarmOn) {
                            BigTime(hour, minute, is24) { pickTime = "alarm" }
                            Segmented(Exercise.entries.map { it to exerciseShort(it) }, exercise, { exercise = it }, Modifier.fillMaxWidth(), height = 40.dp, fontSize = 13)
                            Muted(
                                if (exercise.isHold) tr("Stops after a 60-second plank in front of the camera. No snooze.", "Camera ke saamne 60 second plank ke baad band. Snooze nahi.")
                                else tr("Stops after 40 ${JournalWriter.exerciseName(exercise, Lang.EN)} in front of the camera. No snooze.", "Camera ke saamne 40 ${JournalWriter.exerciseName(exercise, Lang.HI)} ke baad band. Snooze nahi."),
                            )
                        }
                    }
                    DayCard(tr("Bedtime", "Sone ka time"), on = bedOn, onSwitch = { bedOn = it }, tag = "setupBedtime") {
                        if (bedOn) {
                            BigTime(sleepMin / 60, sleepMin % 60, is24) { pickTime = "sleep" }
                            Muted(tr("Put the phone down. If it's still in use 5 minutes later, the alarm rings until it lies face down.", "Phone rakh dein. 5 minute baad bhi chal raha ho to alarm bajega, jab tak phone ulta na rakhein."))
                        }
                    }
                    DayCard(tr("While you study, the phone is", "Padhte waqt phone")) {
                        Segmented(listOf(false to tr("Face down", "Ulta"), true to tr("On a stand", "Stand par")), stand, { stand = it }, Modifier.fillMaxWidth().testTag("setupPlace"), height = 44.dp, fontSize = 15)
                        Muted(
                            if (stand) tr("Facing you. A few photos an hour check you're at the desk; each is deleted at once.", "Aapki taraf. Ghante mein kuch photo dekhti hain aap desk par hain; har photo turant delete.")
                            else tr("Face down on the desk. Utho listens for check-ins and counts the time.", "Desk par ulta. Utho check-in sunta hai aur time ginta hai."),
                        )
                    }
                }

                Step.ALLOW -> {
                    Title(
                        tr("Allow what Utho needs", "Utho ko jo chahiye, allow karein"),
                        tr("One tap. Android opens a few pages: turn Utho on in each and come back. Asked only now, once.", "Ek tap. Android kuch page kholega: har page par Utho on karke wapas aaiye. Sirf abhi, ek baar."),
                    )
                    AllowRows(allow)
                    Text(
                        tr("Everything stays on this phone.", "Sab kuch isi phone par rehta hai."),
                        fontSize = 13.sp, color = c.muted, modifier = Modifier.padding(horizontal = 4.dp),
                    )
                    Box(Modifier.testTag("setupPrivacy")) { SmallTextButton(tr("Privacy policy", "Privacy policy")) { showPrivacy = true } }
                }

                Step.TRY -> {
                    Title(tr("Tell Utho what you studied today", "Utho ko bataiye aaj kya padha"), tr("Say it like you'd tell a friend. Hindi, English or both.", "Jaise dost ko batate hain. Hindi, English ya dono."))
                    Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                        Column(
                            Modifier.size(190.dp).clip(CircleShape).background(c.acont),
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
                        ) {
                            Box(Modifier.size(84.dp).clip(CircleShape).background(c.afill), contentAlignment = Alignment.Center) {
                                Icon(UIcons.mic, contentDescription = null, tint = Color.White, modifier = Modifier.size(36.dp))
                            }
                        }
                    }
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(tr("For example", "Jaise"), fontSize = 14.sp, color = c.muted)
                        Text(
                            tr("“Polity, Articles 14 to 18. Mood is good.”", "“Polity padhi, Article 14 se 18. Mood accha hai.”"),
                            fontSize = 19.sp, lineHeight = 27.sp, fontWeight = FontWeight.Medium, color = c.ink, textAlign = TextAlign.Center,
                        )
                    }
                }

                Step.READY -> {
                    Spacer(Modifier.height(16.dp))
                    val note = remember(step) { setupNote(ctx, tryFrom) }
                    if (note != null) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            UDone(32.dp)
                            Text(tr("Saved in your Journal", "Journal mein save ho gaya"), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = c.ink)
                        }
                        CardBox {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(clockOf(ctx, note.timeMs), fontSize = 13.sp, color = c.muted)
                                if (note.topic != null) UPill(note.topic, c.atext, c.acont)
                                note.mood?.let { m -> UPill(com.riziuzi.utho.core.Moods.label(m, lang), c.sectext, c.seccont) }
                            }
                            Text(note.text.replaceFirstChar { it.uppercase() }, fontSize = 16.sp, lineHeight = 23.sp, color = c.ink)
                        }
                        Muted(tr("That was a check-in. While you study, Utho asks this by itself.", "Yeh check-in tha. Padhai ke time Utho yeh apne aap poochhega."))
                        Spacer(Modifier.height(4.dp))
                    }
                    Text(tr("Everything is ready", "Sab kuch ready hai"), fontSize = 30.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold, color = c.ink)
                    UGroup {
                        val ex = prefs.exercise
                        ReadyRow(
                            tr("Wake-up alarm", "Subah ka alarm"),
                            if (prefs.alarmEnabled) clockText(prefs.alarmHour, prefs.alarmMinute, is24) + " · " +
                                (if (ex.isHold) tr("${prefs.alarmTarget}-second plank", "${prefs.alarmTarget} second plank") else "${prefs.alarmTarget} ${JournalWriter.exerciseName(ex, lang)}")
                            else tr("Off", "Off"),
                            on = prefs.alarmEnabled, first = true,
                        )
                        ReadyRow(tr("Check-ins", "Check-in"), tr("About every ${JournalWriter.span(prefs.checkInSec, lang)} while you study", "Padhai ke time lagbhag har ${JournalWriter.span(prefs.checkInSec, lang)}"))
                        val blocks = Plan.blocks(ctx)
                        ReadyRow(
                            tr("Study times", "Padhai ka time"),
                            if (blocks.isEmpty()) tr("Start by hand", "Haath se shuru") else blocks.joinToString(", ") { spanText(it.startMin, it.endMin, is24) },
                            on = blocks.isNotEmpty(),
                        )
                        ReadyRow(
                            tr("Bedtime", "Sone ka time"),
                            if (prefs.bedtimeOn) clockText(prefs.sleepMin / 60, prefs.sleepMin % 60, is24) + tr(" · phone down", " · phone neeche") else tr("Off", "Off"),
                            on = prefs.bedtimeOn,
                        )
                        ReadyRow(tr("Phone while studying", "Padhte waqt phone"), if (prefs.deskCheckOn) tr("On a stand", "Stand par") else tr("Face down", "Ulta"))
                    }
                    Muted(tr("Change any of it later in You.", "Yeh sab baad mein You mein badal sakte hain."))
                }

                Step.INTRO -> {}
            }
            Spacer(Modifier.height(8.dp))
        }

        // The buttons at the bottom.
        Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 20.dp, top = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            when (step) {
                Step.EXAM -> BigButton(tr("Next", "Aage"), {
                    saveExam()
                    step = Step.DAY
                }, Modifier.testTag("setupNext"), pill = true)
                Step.DAY -> Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    SecondButton(tr("Back", "Peeche"), { step = Step.EXAM }, Modifier.weight(1f), pill = true)
                    BigButton(tr("Next", "Aage"), {
                        saveDay()
                        step = Step.ALLOW
                    }, Modifier.weight(2f).testTag("setupNext"), pill = true)
                }
                Step.ALLOW -> Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    SecondButton(tr("Back", "Peeche"), { step = Step.DAY }, Modifier.weight(1f), pill = true)
                    Box(Modifier.weight(2f)) {
                        AllowButton(allow, tr("Next", "Aage"), {
                            step = Step.TRY
                            tryFrom = System.currentTimeMillis()
                        }, buttonTag = "allowAll")
                    }
                }
                Step.TRY -> {
                    BigButton(tr("Tap and speak", "Tap karke boliye"), { noteLauncher.launch(com.riziuzi.utho.ui.CheckInActivity.noteIntent(ctx)) }, Modifier.testTag("setupSpeak"), pill = true, icon = UIcons.mic)
                    SecondButton(tr("Type instead", "Type karein"), { noteLauncher.launch(com.riziuzi.utho.ui.CheckInActivity.noteIntent(ctx, type = true)) }, Modifier.testTag("setupType"), pill = true, icon = UIcons.keyboard)
                }
                Step.READY -> BigButton(tr("Start my first day", "Pehla din shuru karein"), { finish() }, Modifier.testTag("setupFinish"), pill = true)
                Step.INTRO -> {}
            }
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
    pickTime?.let { which ->
        val (h, m) = if (which == "alarm") hour to minute else sleepMin / 60 to sleepMin % 60
        TimeDialog(h, m, { pickTime = null }) { nh, nm ->
            if (which == "alarm") {
                hour = nh
                minute = nm
            } else {
                sleepMin = nh * 60 + nm
            }
            pickTime = null
        }
    }
}

/** The note saved while trying a check-in in setup, if any. */
private fun setupNote(ctx: android.content.Context, fromMs: Long): CheckIn? {
    if (fromMs <= 0) return null
    val store = Store.get(ctx)
    val all = store.freeNotes + store.sessions.flatMap { it.checkIns }
    return all.filter { it.timeMs >= fromMs && it.text.isNotBlank() }.maxByOrNull { it.timeMs }
}

@Composable
private fun Title(title: String, sub: String) {
    val c = LocalUtho.current
    Text(title, fontSize = 28.sp, lineHeight = 35.sp, fontWeight = FontWeight.Bold, color = c.ink)
    Text(sub, fontSize = 15.sp, lineHeight = 22.sp, color = c.muted)
    Spacer(Modifier.height(2.dp))
}

/** A setup card: a bold title (with a switch when [on] is given) and its content. */
@Composable
private fun DayCard(title: String, on: Boolean? = null, onSwitch: (Boolean) -> Unit = {}, tag: String? = null, content: @Composable ColumnScope.() -> Unit) {
    val c = LocalUtho.current
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(c.surf).border(1.dp, c.line, RoundedCornerShape(18.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (on != null) {
            Row(
                Modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = onSwitch).then(if (tag != null) Modifier.testTag(tag) else Modifier),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(title, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = c.ink, modifier = Modifier.weight(1f))
                USwitch(on)
            }
        } else {
            Text(title, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = c.ink)
        }
        content()
    }
}

@Composable
private fun BigTime(hour: Int, minute: Int, is24: Boolean, onClick: () -> Unit) {
    val c = LocalUtho.current
    Row(
        Modifier.clickable(onClick = onClick).semantics { contentDescription = "time" },
        verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text("%d:%02d".format(if (is24) hour else (hour + 11) % 12 + 1, minute), fontSize = 40.sp, lineHeight = 44.sp, fontWeight = FontWeight.Bold, color = c.ink)
        if (!is24) Text(if (hour < 12) "AM" else "PM", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = c.ink, modifier = Modifier.padding(bottom = 5.dp))
        Text(tr("Change", "Badlein"), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = c.atext, modifier = Modifier.padding(bottom = 8.dp, start = 6.dp))
    }
}

@Composable
private fun ReadyRow(title: String, value: String, on: Boolean = true, first: Boolean = false) {
    URow(title, sub = value, first = first, minHeight = 60.dp, trailing = { if (on) UDone() else UPill(tr("Off", "Off"), LocalUtho.current.muted, LocalUtho.current.n2) })
}

@Composable
fun Stepper(value: String, onMinus: () -> Unit, onPlus: () -> Unit) {
    val c = LocalUtho.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        listOf(false, true).forEach { plus ->
            if (plus && value.isNotEmpty()) Text(value, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = c.ink, modifier = Modifier.widthIn(min = 44.dp), textAlign = TextAlign.Center)
            Box(
                Modifier.size(44.dp).clip(CircleShape).background(c.surf).border(1.dp, c.out, CircleShape)
                    .clickable(role = Role.Button, onClick = if (plus) onPlus else onMinus)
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
