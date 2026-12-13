package com.riziuzi.utho.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.riziuzi.utho.core.CheckInKind
import com.riziuzi.utho.core.JournalWriter
import com.riziuzi.utho.core.Lang
import com.riziuzi.utho.core.Moods
import com.riziuzi.utho.data.Prefs
import com.riziuzi.utho.data.Store
import com.riziuzi.utho.data.Summaries
import com.riziuzi.utho.voice.VoiceRecognizer
import java.time.DayOfWeek
import java.time.LocalDate

/**
 * The board's Journal: a week strip to pick the day, "How was today?" faces, the day in a few lines, then
 * each note as a card. In the tab a round Start button floats above the bottom bar.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun JournalScreen(nav: Nav, date: LocalDate, inTab: Boolean = false) {
    val ctx = LocalContext.current
    val tick = rememberTick()
    val appLang = LocalLang.current
    val c = LocalUtho.current
    val store = remember { Store.get(ctx) }
    val prefs = remember { Prefs(ctx) }
    var viewLang by remember { mutableStateOf(appLang) }
    var shown by remember(date) { mutableStateOf(date) }
    val today = LocalDate.now(Summaries.zone)
    val summary = remember(tick, shown) { Summaries.day(ctx, shown) }
    val notes = remember(tick, shown) { Summaries.notes(ctx, shown) }
    val subjects = remember(tick) { prefs.subjects }
    val saved = remember(tick, shown) { store.note(shown) }
    val isToday = shown == today
    val perDay = remember(tick) { Summaries.minutesPerDay(ctx) }

    Box(Modifier.fillMaxSize().background(c.bg)) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            if (inTab) {
                Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("Journal", "Journal"), fontSize = 28.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold, color = c.ink, modifier = Modifier.weight(1f))
                    UOutlineChip(tr("Speak a note", "Note bolein"), { ctx.startActivity(CheckInActivity.noteIntent(ctx)) }, Modifier.testTag("speakNote"), icon = UIcons.mic)
                }
            } else {
                UTopBar(shown.format(dateFormatter(appLang, "EEEE, d MMMM")), onBack = { nav.back() })
            }
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                RefreshPhoneUse()
                Spacer(Modifier.height(2.dp))
                // ---- the week: tap a day to read it
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val monday = shown.with(DayOfWeek.MONDAY)
                    (0L..6L).forEach { i ->
                        val d = monday.plusDays(i)
                        val on = d == shown
                        val future = d.isAfter(today)
                        Column(
                            Modifier.weight(1f).height(62.dp).clip(RoundedCornerShape(14.dp))
                                .background(if (on) c.afill else if (future) Color.Transparent else c.surf)
                                .clickable(enabled = !future) { shown = d }
                                .testTag("jday-${d.dayOfMonth}"),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
                        ) {
                            val fg = if (on) Color.White else if (future) c.muted2 else c.ink
                            Text(d.dayOfWeek.getDisplayName(java.time.format.TextStyle.NARROW, java.util.Locale.ENGLISH), fontSize = 12.sp, color = fg)
                            Text("${d.dayOfMonth}", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = fg)
                            if (!on && !future && (perDay[d] ?: 0) > 0) Box(Modifier.size(5.dp).clip(CircleShape).background(c.afill))
                        }
                    }
                }

                // ---- the day's mood: picked from what you said, or tap one
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.surf).border(1.dp, c.line, RoundedCornerShape(16.dp))
                        .padding(horizontal = 10.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        if (isToday) tr("How was today?", "Aaj kaisa raha?") else tr("How was this day?", "Yeh din kaisa raha?"),
                        fontSize = 14.sp, fontWeight = FontWeight.Bold, color = c.ink, modifier = Modifier.padding(start = 6.dp),
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        (0..4).forEach { i ->
                            val on = saved.mood == i
                            val fg = if (on) c.sectext else c.muted
                            Column(
                                Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                                    .background(if (on) c.seccont else Color.Transparent)
                                    .border(1.dp, if (on) c.secborder else Color.Transparent, RoundedCornerShape(12.dp))
                                    .clickable { store.setNote(shown, store.note(shown).copy(mood = if (saved.mood == i) null else i)) }
                                    .padding(vertical = 8.dp).testTag("mood-$i"),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(moodIcon(i), contentDescription = null, tint = fg, modifier = Modifier.size(28.dp))
                                Text(Moods.label(i, appLang), fontSize = 12.sp, color = fg, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
                            }
                        }
                    }
                }

                // ---- the day in a few lines (notes are listed below, so they're left out here)
                val overview = JournalWriter.write(summary.copy(checkIns = emptyList(), checkInsAsked = 0), Summaries.zone, viewLang)
                Column(Modifier.fillMaxWidth().testTag("daySummary"), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(shown.format(dateFormatter(appLang, "EEEE, d MMMM")), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = c.ink, modifier = Modifier.weight(1f))
                        Segmented(listOf(Lang.EN to "EN", Lang.HI to "Hinglish"), viewLang, { viewLang = it }, Modifier.width(140.dp).testTag("journalLang"), height = 32.dp, fontSize = 12)
                    }
                    Text(overview.joinToString(" "), fontSize = 15.sp, lineHeight = 22.sp, color = c.body)
                }

                // ---- sure / not sure / not counted, and the way into the night check
                CheckDayCard(nav, shown)

                // ---- notes
                val missed = notes.count { it.kind == CheckInKind.MISSED }
                NotesList(
                    notes, subjects,
                    if (isToday) tr("No notes yet. Tap “Speak a note” and say what you studied.", "Abhi koi note nahi. “Note bolein” dabakar bataiye kya padha.")
                    else tr("No notes on this day.", "Is din koi note nahi."),
                )
                if (missed > 0) {
                    Muted(tr("Missed check-ins don't count as study time until you answer them.", "Missed check-in ka jawaab dene tak woh time padhai mein count nahi hota."))
                }
                if (isToday) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (!inTab) UOutlineChip(tr("Speak a note", "Note bolein"), { ctx.startActivity(CheckInActivity.noteIntent(ctx)) }, Modifier.testTag("micButton"), icon = UIcons.mic)
                        UOutlineChip(tr("Type a note", "Note likhein"), { ctx.startActivity(CheckInActivity.noteIntent(ctx, type = true)) }, Modifier.testTag("typeButton"), icon = UIcons.keyboard)
                    }
                }
                if (saved.note.isNotBlank()) {
                    CardBox { Text(tr("Note: ", "Note: ") + saved.note, fontSize = 15.sp, color = c.ink) }
                }
                if (shown.dayOfWeek == DayOfWeek.SUNDAY) {
                    val week = remember(tick, shown) { Summaries.week(ctx, shown.with(DayOfWeek.MONDAY)) }
                    CardBox(color = c.seccont) {
                        Text(viewLang.t2("Week summary", "Hafte ka summary"), fontWeight = FontWeight.Bold, color = c.ink)
                        Text(JournalWriter.week(week, viewLang), fontSize = 15.sp, lineHeight = 22.sp, color = c.body)
                    }
                }
                Spacer(Modifier.height(if (inTab) 92.dp else 24.dp))
            }
        }
        if (inTab) StartFab(nav, Modifier.align(Alignment.BottomEnd).padding(16.dp))
    }
}

/** The board's round Start button: opens the start screen, or Today if study is already running. */
@Composable
fun StartFab(nav: Nav, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val c = LocalUtho.current
    Box(
        modifier.shadow(10.dp, CircleShape, ambientColor = c.afill, spotColor = c.afill).size(60.dp).clip(CircleShape).background(c.afill)
            .clickable {
                if (Store.get(ctx).activeSession() != null) nav.setTab(Tab.TODAY) else nav.go(Route.StartPlace(null))
            }
            .semantics { contentDescription = "Start studying" }.testTag("startFab"),
        contentAlignment = Alignment.Center,
    ) {
        Icon(UIcons.play, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp))
    }
}

fun Lang.t2(en: String, hi: String) = if (this == Lang.HI) hi else en

fun problemText(p: VoiceRecognizer.Problem, lang: Lang): String = when (p) {
    VoiceRecognizer.Problem.NO_RECOGNIZER -> lang.t2(
        "This phone has no speech recogniser. Install or update the Google app, then try again.",
        "Is phone mein voice pehchaanne wala system nahi hai. Google app install/update karein.",
    )
    VoiceRecognizer.Problem.NO_PERMISSION -> lang.t2("Microphone permission is needed.", "Mic ki permission chahiye.")
    VoiceRecognizer.Problem.LANGUAGE_MISSING -> lang.t2(
        "The Hindi voice pack isn't on this phone yet. Download it in Settings › Voice.",
        "Hindi voice pack abhi phone mein nahi hai. Settings › Voice se download karein.",
    )
    VoiceRecognizer.Problem.NETWORK_NEEDED -> lang.t2(
        "Offline voice isn't ready. Download the Hindi pack in Settings › Voice, or turn on internet once.",
        "Offline voice ready nahi hai. Settings › Voice se Hindi pack download karein, ya ek baar internet on karein.",
    )
    VoiceRecognizer.Problem.OTHER -> lang.t2("Couldn't hear that. Try again.", "Sunai nahi diya. Phir se try karein.")
    VoiceRecognizer.Problem.SILENT_MISSING -> lang.t2(
        "Silent voice isn't ready on this phone yet. Type for now, and download it once in Settings › Voice.",
        "Silent voice abhi phone mein ready nahi hai. Abhi type karein, aur Settings › Voice se ek baar download karein.",
    )
    VoiceRecognizer.Problem.NO_MIC -> lang.t2(
        "The microphone is busy (another app may be using it). Type for now.",
        "Mic abhi busy hai (shayad koi aur app use kar raha hai). Abhi type karein.",
    )
}
