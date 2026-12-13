package com.riziuzi.utho.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioManager
import android.media.ToneGenerator
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.riziuzi.utho.alarm.AlarmScheduler
import com.riziuzi.utho.alarm.Breaks
import com.riziuzi.utho.core.CheckIn
import com.riziuzi.utho.core.CheckInKind
import com.riziuzi.utho.core.JournalWriter
import com.riziuzi.utho.core.Lang
import com.riziuzi.utho.core.Review
import com.riziuzi.utho.core.Stats
import com.riziuzi.utho.core.StudySession
import com.riziuzi.utho.core.t
import com.riziuzi.utho.data.Exams
import com.riziuzi.utho.data.Plan
import com.riziuzi.utho.data.Prefs
import com.riziuzi.utho.data.Store
import com.riziuzi.utho.data.Summaries
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit

private fun hm(min: Int, lang: Lang) = JournalWriter.duration(min, lang)

/** The face for a mood (0 great … 4 bad), as on the board. */
fun moodIcon(mood: Int): ImageVector = when (mood) {
    0 -> UIcons.faceGreat
    1 -> UIcons.faceGood
    2 -> UIcons.faceOkay
    3 -> UIcons.faceTired
    else -> UIcons.faceBad
}

/** A ring that fills clockwise from the top, like the board's conic rings. */
@Composable
fun ProgressRing(fraction: Float, size: Dp, stroke: Dp, track: Color, fill: Color, modifier: Modifier = Modifier, content: @Composable () -> Unit = {}) {
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = stroke.toPx()
            val inset = w / 2
            val arc = Size(this.size.width - w, this.size.height - w)
            drawArc(track, 0f, 360f, false, Offset(inset, inset), arc, style = Stroke(w))
            if (fraction > 0f) drawArc(fill, -90f, 360f * fraction.coerceIn(0f, 1f), false, Offset(inset, inset), arc, style = Stroke(w, cap = StrokeCap.Butt))
        }
        content()
    }
}

// ---------------------------------------------------------------- the Today tab

@Composable
fun TodayScreen(nav: Nav) {
    val ctx = LocalContext.current
    val tick = rememberTick()
    val prefs = remember { Prefs(ctx) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    RefreshPhoneUse()
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000)
            now = System.currentTimeMillis()
        }
    }
    val active = remember(tick) { Store.get(ctx).activeSession() }
    val breakUntil = remember(tick) { prefs.breakUntil }
    val away = remember(tick) { prefs.deskAwaySince }
    when {
        active != null -> StudyingView(nav, active, now)
        away >= 0 -> LeftDeskView()
        breakUntil > now -> BreakView(nav, breakUntil, now)
        else -> TodayView(nav, now)
    }
}

@Composable
private fun TodayView(nav: Nav, now: Long) {
    val ctx = LocalContext.current
    val c = LocalUtho.current
    val lang = LocalLang.current
    val tick = rememberTick()
    val prefs = remember { Prefs(ctx) }
    val today = LocalDate.now(Summaries.zone)
    val minuteKey = now / 30_000
    val summary = remember(tick, minuteKey) { Summaries.day(ctx, today, now) }
    val name = remember(tick) { prefs.name }
    val goal = remember(tick) { prefs.dailyGoalMin }
    val examDate = remember(tick) { prefs.examDate }
    val exam = Exams.byKey(remember(tick) { prefs.exam })

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(horizontal = 20.dp)) {
        Spacer(Modifier.height(24.dp))
        Text(today.format(dateFormatter(lang, "EEEE, d MMMM")), fontSize = 14.sp, color = c.muted)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (name.isBlank()) tr("Hi there", "Namaste") else tr("Hi, $name", "Namaste, $name"),
                fontSize = 28.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold, color = c.ink, modifier = Modifier.weight(1f),
            )
            val days = if (examDate >= 0) ChronoUnit.DAYS.between(today, LocalDate.ofEpochDay(examDate)).coerceAtLeast(0) else null
            val short = exam.name.substringBefore(" (").substringBefore(" CSE")
            Box(
                Modifier.clip(RoundedCornerShape(16.dp)).background(c.seccont).clickable { nav.setTab(Tab.YOU) }
                    .padding(horizontal = 12.dp, vertical = 6.dp).testTag("avatar"),
            ) {
                Text(
                    if (days != null) tr("$short · $days days", "$short · $days din") else short,
                    fontSize = 13.sp, fontWeight = FontWeight.Bold, color = c.sectext,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        QuestionsLabel(nav)
        Spacer(Modifier.height(8.dp))
        TurnedOffCard()

        // The accent card: today so far, and the one main action.
        val frac = if (goal > 0) summary.studyMinutes / goal.toFloat() else 0f
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(c.afill).padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                ProgressRing(frac, 84.dp, 9.dp, Color.White.copy(alpha = 0.22f), Color.White) {
                    Text("${(frac * 100).toInt().coerceAtMost(999)}%", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(tr("Studied today", "Aaj padhai"), fontSize = 14.sp, color = c.aonm)
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(hm(summary.studyMinutes, Lang.EN), fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        Text(" " + tr("of", "mein se") + " " + hm(goal, Lang.EN), fontSize = 16.sp, fontWeight = FontWeight.Medium, color = c.aonm, modifier = Modifier.padding(bottom = 3.dp))
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().height(60.dp).clip(RoundedCornerShape(16.dp)).background(Color.White)
                    .clickable { nav.go(Route.StartPlace(null)) }.testTag("startStudy"),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(UIcons.play, contentDescription = null, tint = c.afill, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(10.dp))
                Text(tr("Start studying", "Padhai shuru karein"), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = c.afill)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Icon(UIcons.flip, contentDescription = null, tint = c.aonm, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(tr("Then lay the phone face down", "Phir phone ulta rakh dein"), fontSize = 14.sp, color = c.aonm)
            }
        }
        Spacer(Modifier.height(16.dp))
        val ask = rememberAsk()
        TodayTip(nav, ask)
        Spacer(Modifier.height(12.dp))
        GetStartedCard(nav)
        Spacer(Modifier.height(16.dp))
        AlarmRow(nav)
        Spacer(Modifier.height(22.dp))

        // Today so far: the workout and each stretch of study.
        Text(tr("Today so far", "Aaj ab tak"), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = c.ink, modifier = Modifier.padding(bottom = 4.dp))
        val rows = remember(tick, minuteKey) { todayRows(ctx, today, now) }
        if (rows.isEmpty()) {
            Muted(tr("Nothing yet. Start studying and it shows up here.", "Abhi kuch nahi. Padhai shuru karein, yahan dikhega."), Modifier.padding(vertical = 8.dp))
        }
        rows.forEachIndexed { i, r -> TodayLine(r, first = i == 0) }
        Spacer(Modifier.height(24.dp))
    }
}

/** One line of "Today so far". */
data class TodayItem(val timeMs: Long, val title: String, val sub: String, val done: Boolean = false, val mood: Int? = null)

private fun todayRows(ctx: Context, date: LocalDate, now: Long): List<TodayItem> {
    val lang = Prefs(ctx).lang
    val out = mutableListOf<TodayItem>()
    Summaries.day(ctx, date, now).workouts.filter { it.completed }.forEach { w ->
        out += TodayItem(
            w.timeMs,
            if (w.viaAlarm) lang.t("Morning workout", "Subah ki exercise") else lang.t("Workout", "Exercise"),
            if (w.exercise.isHold) lang.t("${w.done}-second plank", "${w.done} second ka plank")
            else "${w.done} ${JournalWriter.exerciseName(w.exercise, lang)} · ${JournalWriter.seconds(w.durationSec, lang)}",
            done = true,
        )
    }
    val store = Store.get(ctx)
    val day = Review.day(store.sessions, Stats.dayStart(date, Summaries.zone), Stats.dayEnd(date, Summaries.zone), now)
    day.rows.filter { it.kind == Review.Kind.SURE }.forEach { r ->
        val s = store.sessions.firstOrNull { it.id == r.sessionId }
        val note = s?.checkIns?.filter { it.kind == CheckInKind.SPOKEN && it.text.isNotBlank() && it.timeMs in r.startMs..r.endMs + 60_000 }
        val text = note?.lastOrNull()?.text
        val mood = note?.lastOrNull { it.mood != null }?.mood
        out += TodayItem(
            r.startMs,
            r.topic + " · " + JournalWriter.duration(((r.ms + 30_000) / 60_000).toInt(), lang),
            text?.replaceFirstChar { it.uppercase() } ?: if (r.source == "plan") lang.t("Started by itself in your block", "Block mein apne aap shuru") else lang.t("Study", "Padhai"),
            mood = mood,
        )
    }
    return out.sortedBy { it.timeMs }
}

@Composable
private fun TodayLine(r: TodayItem, first: Boolean) {
    val ctx = LocalContext.current
    val c = LocalUtho.current
    val lang = LocalLang.current
    Column {
        if (!first) Box(Modifier.fillMaxWidth().height(1.dp).background(c.line))
        Row(Modifier.fillMaxWidth().padding(vertical = 11.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(clockOf(ctx, r.timeMs), fontSize = 13.sp, color = c.muted, modifier = Modifier.width(64.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(r.title, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = c.ink)
                Text(r.sub, fontSize = 13.sp, color = c.muted, maxLines = 2)
            }
            when {
                r.done -> UDone()
                r.mood != null -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(moodIcon(r.mood), contentDescription = null, tint = c.sectext, modifier = Modifier.size(20.dp))
                    Text(com.riziuzi.utho.core.Moods.label(r.mood, lang), fontSize = 13.sp, color = c.sectext)
                }
            }
        }
    }
}

/** "Alarm · 6:00 AM tomorrow / Stops after 40 push-ups". */
@Composable
private fun AlarmRow(nav: Nav) {
    val ctx = LocalContext.current
    val c = LocalUtho.current
    val tick = rememberTick()
    val prefs = remember { Prefs(ctx) }
    val next = remember(tick) { AlarmScheduler.nextWakeMs(ctx) }
    val target = remember(tick) { prefs.alarmTarget }
    val ex = remember(tick) { prefs.exercise }
    Row(
        Modifier.fillMaxWidth().height(60.dp).clip(RoundedCornerShape(16.dp)).background(c.surf).border(1.dp, c.line, RoundedCornerShape(16.dp))
            .clickable { nav.go(Route.Alarm) }.padding(horizontal = 16.dp).testTag("alarmCard"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(UIcons.alarm, contentDescription = null, tint = c.sectext, modifier = Modifier.size(22.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (next != null) {
                val date = Summaries.dateOf(next)
                val today = LocalDate.now(Summaries.zone)
                val day = when (date) {
                    today -> tr("today", "aaj")
                    today.plusDays(1) -> tr("tomorrow", "kal")
                    else -> date.format(dateFormatter(LocalLang.current, "EEEE"))
                }
                val t = Instant.ofEpochMilli(next).atZone(Summaries.zone)
                Text(tr("Alarm · ${clockText(t.hour, t.minute)} $day", "Alarm · $day ${clockText(t.hour, t.minute)}"), fontSize = 15.sp, fontWeight = FontWeight.Medium, color = c.ink)
                Text(
                    if (ex.isHold) tr("Stops after a $target-second plank", "$target second ke plank ke baad band")
                    else tr("Stops after $target ${JournalWriter.exerciseName(ex, Lang.EN)}", "$target ${JournalWriter.exerciseName(ex, Lang.HI)} ke baad band"),
                    fontSize = 13.sp, color = c.muted,
                )
            } else {
                Text(tr("Set a wake-up alarm", "Subah ka alarm lagayein"), fontSize = 15.sp, fontWeight = FontWeight.Medium, color = c.ink)
                Text(tr("It stops only after your exercise", "Exercise ke baad hi band hoga"), fontSize = 13.sp, color = c.muted)
            }
        }
        Icon(UIcons.chev, contentDescription = null, tint = c.muted, modifier = Modifier.size(20.dp))
    }
}

// ---------------------------------------------------------------- studying

@Composable
fun StudyingView(nav: Nav, session: StudySession, now: Long) {
    val ctx = LocalContext.current
    val c = LocalUtho.current
    val lang = LocalLang.current
    val tick = rememberTick()
    val prefs = remember { Prefs(ctx) }
    val store = remember { Store.get(ctx) }
    val today = LocalDate.now(Summaries.zone)
    val minuteKey = now / 30_000
    val summary = remember(tick, minuteKey) { Summaries.day(ctx, today, now) }
    val goal = remember(tick) { prefs.dailyGoalMin }
    val frac = if (goal > 0) summary.studyMinutes / goal.toFloat() else 0f
    val current = Review.lastTopic(session)
    var switchTopic by remember { mutableStateOf(false) }
    val nextCheckIn = remember(tick) { prefs.nextCheckInMs }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(24.dp))
        ProgressRing(frac, 300.dp, 16.dp, c.n3, c.afill) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    formatElapsed(now - session.startMs), fontSize = 54.sp, fontWeight = FontWeight.Bold, color = c.ink,
                    modifier = Modifier.testTag("studyTimer"),
                )
                Text(tr("this session", "is session mein"), fontSize = 15.sp, color = c.muted)
            }
        }
        Spacer(Modifier.height(18.dp))
        Row(
            Modifier.height(40.dp).clip(RoundedCornerShape(20.dp)).background(c.surf).border(1.dp, c.out, RoundedCornerShape(20.dp))
                .clickable { switchTopic = true }.padding(horizontal = 16.dp).testTag("studySubject"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(current, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = c.ink)
            Icon(UIcons.pencil, contentDescription = tr("Change subject", "Subject badlein"), tint = c.muted, modifier = Modifier.size(16.dp))
        }
        Spacer(Modifier.height(12.dp))
        if (nextCheckIn > now && prefs.checkInOn) {
            val mins = ((nextCheckIn - now) / 60_000).toInt()
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(UIcons.bell, contentDescription = null, tint = c.muted, modifier = Modifier.size(18.dp))
                Text(
                    if (mins < 1) tr("Next check-in in under a minute", "Agla check-in ek minute se kam mein")
                    else tr("Next check-in in ${hm(mins, Lang.EN)}", "Agla check-in ${hm(mins, Lang.HI)} mein"),
                    fontSize = 15.sp, color = c.muted,
                )
            }
        }
        Spacer(Modifier.height(22.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SecondButton(tr("Pause", "Rokein"), { Breaks.start(ctx, 10) }, Modifier.weight(1f).testTag("pauseStudy"), icon = UIcons.pause)
            Row(
                Modifier.weight(1f).height(56.dp).clip(RoundedCornerShape(16.dp)).background(c.ink)
                    .clickable { endStudy(ctx) }.testTag("stopStudy"),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(UIcons.stop, contentDescription = null, tint = c.bg, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(tr("Stop", "Band"), fontSize = 17.sp, fontWeight = FontWeight.Bold, color = c.bg)
            }
        }
        Spacer(Modifier.height(24.dp))
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth()) {
                Text(tr("Today", "Aaj"), fontSize = 14.sp, color = c.muted, modifier = Modifier.weight(1f))
                Text(tr("${hm(summary.studyMinutes, Lang.EN)} of ${hm(goal, Lang.EN)}", "${hm(goal, Lang.HI)} mein se ${hm(summary.studyMinutes, Lang.HI)}"), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = c.ink)
            }
            Bar(frac)
        }
        Spacer(Modifier.height(16.dp))
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            DeskCard(nav, session.id)
            val notes = session.checkIns
                .filter { it.kind == CheckInKind.MISSED || (it.kind == CheckInKind.SPOKEN && it.text.isNotBlank()) }
                .sortedByDescending { it.timeMs }
            if (notes.isNotEmpty()) {
                SectionLabel(tr("Check-ins", "Check-ins"))
                NotesList(notes, prefs.subjects, "")
            }
        }
        Spacer(Modifier.height(24.dp))
    }

    if (switchTopic) {
        SubjectDialog(prefs.subjects, { switchTopic = false }) { s ->
            switchTopic = false
            store.addCheckIn(session.id, CheckIn(System.currentTimeMillis(), "", s, CheckInKind.SWITCH))
        }
    }
}

// ---------------------------------------------------------------- a break

@Composable
private fun BreakView(nav: Nav, until: Long, now: Long) {
    val ctx = LocalContext.current
    val c = LocalUtho.current
    val prefs = remember { Prefs(ctx) }
    val left = (until - now).coerceAtLeast(0)
    val total = remember(until) { (until - prefs.breakStartedMs).coerceAtLeast(60_000L) }
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(64.dp))
        Box(Modifier.size(64.dp).clip(CircleShape).background(c.seccont), contentAlignment = Alignment.Center) {
            Icon(UIcons.pause, contentDescription = null, tint = c.sectext, modifier = Modifier.size(28.dp))
        }
        Spacer(Modifier.height(12.dp))
        val mins = ((total + 30_000) / 60_000).toInt()
        Text(tr("Break · $mins minutes", "Break · $mins minute"), fontSize = 30.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold, color = c.ink)
        Text(tr("The timer is stopped", "Timer ruka hai"), fontSize = 15.sp, color = c.muted)
        Spacer(Modifier.height(30.dp))
        Text("%d:%02d".format(left / 60_000, (left / 1000) % 60), fontSize = 80.sp, lineHeight = 88.sp, fontWeight = FontWeight.Bold, color = c.sectext)
        Text(tr("left", "baaki"), fontSize = 15.sp, color = c.muted)
        Spacer(Modifier.height(18.dp))
        Bar(1f - left / total.toFloat(), Modifier.padding(horizontal = 16.dp), color = c.sectext)
        Spacer(Modifier.height(32.dp))
        val subject = prefs.breakSubject
        val savedMin = remember(until) { Summaries.day(ctx, LocalDate.now(Summaries.zone)).byTopic.firstOrNull { it.first == subject }?.second ?: 0 }
        UGroup {
            InfoLine(UIcons.bell, tr("Utho calls you back at ${clockOf(ctx, until)} with one beep", "Utho ${clockOf(ctx, until)} par ek beep se wapas bulayega"), first = true)
            if (subject.isNotBlank() && savedMin > 0) InfoLine(UIcons.check, tr("${hm(savedMin, Lang.EN)} of $subject is saved", "$subject ke ${hm(savedMin, Lang.HI)} save hain"), tint = c.oktext)
            InfoLine(UIcons.mic, tr("Back early? Tap below", "Jaldi wapas? Neeche dabaiye"))
        }
        Spacer(Modifier.weight(1f))
        Row(Modifier.fillMaxWidth().padding(bottom = 24.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SecondButton(tr("End for today", "Aaj ke liye bas"), { Breaks.clear(ctx); com.riziuzi.utho.data.Changes.bump() }, Modifier.weight(1f))
            BigButton(tr("Back to study", "Padhai par wapas"), { Breaks.startAgain(ctx) }, Modifier.weight(1f).testTag("breakBack"))
        }
    }
}

@Composable
fun InfoLine(icon: ImageVector, text: String, first: Boolean = false, tint: Color = LocalUtho.current.atext) {
    val c = LocalUtho.current
    Column {
        if (!first) Box(Modifier.fillMaxWidth().height(1.dp).background(c.line))
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
            Text(text, fontSize = 15.sp, lineHeight = 21.sp, color = c.ink)
        }
    }
}

// ---------------------------------------------------------------- the desk check stopped the timer

@Composable
private fun LeftDeskView() {
    val ctx = LocalContext.current
    val c = LocalUtho.current
    val tick = rememberTick()
    val prefs = remember { Prefs(ctx) }
    val first = remember(tick) { prefs.deskFirstMissMs.takeIf { it > 0 } ?: prefs.deskAwaySince }
    val at = clockOf(ctx, first)
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Spacer(Modifier.height(48.dp))
        Box(Modifier.size(64.dp).clip(CircleShape).background(c.seccont).align(Alignment.CenterHorizontally), contentAlignment = Alignment.Center) {
            Icon(UIcons.camera, contentDescription = null, tint = c.sectext, modifier = Modifier.size(28.dp))
        }
        Text(
            tr("Timer stopped · you left the desk", "Timer ruka · aap desk se uthe"),
            fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold, color = c.ink, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
        )
        BodyText(
            tr(
                "No one at the desk at $at and after. Counted till $at. Sit down and it starts again at the next check, or say “wapas aa gaya”.",
                "$at aur uske baad desk par koi nahi. $at tak count. Baith jaiye, agle check par phir shuru, ya “wapas aa gaya” boliye.",
            ),
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        BigButton(tr("Resume now", "Abhi shuru"), {
            runCatching { ctx.startService(Intent(ctx, com.riziuzi.utho.camera.DeskCheckService::class.java).setAction(com.riziuzi.utho.camera.DeskCheck.ACTION_RESUME)) }
        }, Modifier.testTag("deskResume"))
        SecondButton(tr("I was studying", "Main padh raha tha"), {
            runCatching { ctx.startService(Intent(ctx, com.riziuzi.utho.camera.DeskCheckService::class.java).setAction(com.riziuzi.utho.camera.DeskCheck.ACTION_WAS_STUDYING)) }
        })
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            SmallTextButton(tr("Stop for now", "Abhi ke liye band")) {
                com.riziuzi.utho.camera.DeskCheck.stop(ctx)
                com.riziuzi.utho.data.Changes.bump()
            }
        }
    }
}

// ---------------------------------------------------------------- start: lay the phone face down

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StartFaceDownScreen(nav: Nav, firstSubject: String?) {
    val ctx = LocalContext.current
    val c = LocalUtho.current
    val prefs = remember { Prefs(ctx) }
    val subjects = remember { prefs.subjects.ifEmpty { listOf("General") } }
    val last = remember { Store.get(ctx).sessions.lastOrNull()?.subject?.takeIf { it in subjects } }
    val block = remember { Plan.blockAt(Plan.blocks(ctx), System.currentTimeMillis()) }
    var subject by remember { mutableStateOf(firstSubject ?: block?.subject?.takeIf { it in subjects } ?: last ?: subjects.first()) }
    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    var askMic by remember { mutableStateOf(false) }
    var started by remember { mutableStateOf(false) }

    fun go(beep: Boolean) {
        if (started) return
        val needMic = prefs.checkInEverySec > 0 && prefs.checkInOn &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED
        if (needMic && !prefs.micConsent) {
            askMic = true
            return
        }
        started = true
        if (needMic) micLauncher.launch(Manifest.permission.RECORD_AUDIO)
        if (beep) runCatching { ToneGenerator(AudioManager.STREAM_NOTIFICATION, 60).startTone(ToneGenerator.TONE_PROP_BEEP, 150) }
        beginStudy(ctx, subject)
        nav.reset(Route.Home())
    }
    val goNow by rememberUpdatedState { b: Boolean -> go(b) }

    // The timer starts the moment the phone lies face down (read only while this screen is open).
    DisposableEffect(Unit) {
        val sm = ctx.getSystemService(SensorManager::class.java)
        val acc = sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        var downSince = 0L
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                val faceDown = e.values[2] < -8f && kotlin.math.abs(e.values[0]) < 2.5f && kotlin.math.abs(e.values[1]) < 2.5f
                val t = System.currentTimeMillis()
                if (!faceDown) downSince = 0L
                else if (downSince == 0L) downSince = t
                else if (t - downSince > 800) goNow(true)
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
        if (sm != null && acc != null) sm.registerListener(listener, acc, SensorManager.SENSOR_DELAY_UI)
        onDispose { sm?.unregisterListener(listener) }
    }

    Column(Modifier.fillMaxSize().background(c.bg).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 16.dp, top = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(Modifier.size(44.dp).clip(CircleShape).clickable { nav.back() }.semantics { contentDescription = "Close" }, contentAlignment = Alignment.Center) {
                Icon(UIcons.close, contentDescription = null, tint = c.ink, modifier = Modifier.size(22.dp))
            }
            Text(tr("Start studying", "Padhai shuru"), fontSize = 17.sp, fontWeight = FontWeight.Bold, color = c.ink)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)) {
            Spacer(Modifier.height(14.dp))
            Row {
                Text(tr("Subject", "Subject"), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = c.ink)
                Text(
                    when {
                        block != null && block.subject.isNotBlank() -> tr(" · your ${block.subject} block", " · aapka ${block.subject} block")
                        last != null -> tr(" · same as last time", " · pichhli baar wala")
                        else -> ""
                    },
                    fontSize = 14.sp, color = c.muted,
                )
            }
            Spacer(Modifier.height(10.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                subjects.forEach { s -> UChip(s, s == subject, { subject = s }, Modifier.testTag("startSubject-$s")) }
            }
            Spacer(Modifier.height(20.dp))
            val drawing = remember(c) { UDrawings.flipPhone(c) }
            Image(rememberVectorPainter(drawing), contentDescription = tr("Lay the phone face down on the desk", "Phone ko desk par ulta rakhein"), modifier = Modifier.align(Alignment.CenterHorizontally).size(300.dp, 220.dp))
            Spacer(Modifier.height(24.dp))
            Text(tr("Lay the phone face down", "Phone ulta rakh dein"), fontSize = 28.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold, color = c.ink, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            Text(
                tr("The timer starts the moment it is down. You will hear one soft beep.", "Neeche rakhte hi timer shuru. Ek halki beep sunai degi."),
                fontSize = 16.sp, lineHeight = 24.sp, color = c.muted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(22.dp))
            UGroup {
                val every = JournalWriter.span(prefs.checkInEverySec, LocalLang.current)
                InfoLine(UIcons.bell, if (prefs.checkInOn && prefs.checkInEverySec > 0) tr("Check-ins still come every $every", "Check-in har $every aate rahenge") else tr("Check-ins are off", "Check-in off hain"), first = true)
                InfoLine(UIcons.pause, tr("Using other apps for a minute or more isn't counted", "Doosre apps ek minute se zyada chalaye to count nahi"))
            }
            Spacer(Modifier.height(16.dp))
        }
        SecondButton(
            tr("Start without flipping", "Bina palte shuru karein"), { go(false) },
            Modifier.padding(start = 24.dp, end = 24.dp, bottom = 24.dp).testTag("startNoFlip"),
        )
    }

    if (askMic) MicConsentDialog(
        listenSec = prefs.listenSeconds,
        onAgree = {
            askMic = false
            prefs.micConsent = true
            go(false)
        },
        onCancel = {
            askMic = false
            prefs.micConsent = true // asked once; Android's own question decides
            go(false)
        },
    )
}

/** Subject picker used while studying (change subject). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SubjectDialog(subjects: List<String>, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Which subject now?", "Ab kaunsa subject?"), fontWeight = FontWeight.Bold) },
        text = {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                subjects.ifEmpty { listOf("General") }.forEach { s -> UChip(s, false, { onPick(s) }) }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Cancel", "Cancel")) } },
    )
}
