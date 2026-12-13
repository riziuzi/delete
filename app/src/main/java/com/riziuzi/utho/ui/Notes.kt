package com.riziuzi.utho.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.riziuzi.utho.core.CheckIn
import com.riziuzi.utho.core.CheckInKind
import com.riziuzi.utho.core.JournalWriter
import com.riziuzi.utho.core.Moods
import com.riziuzi.utho.data.Store
import com.riziuzi.utho.data.Summaries
import java.time.Instant

private val TimeCol = 74.dp
private val MoodCol = 96.dp

/** A small rounded label. */
@Composable
fun Pill(text: String, container: Color, content: Color, modifier: Modifier = Modifier) {
    Text(
        text, color = content, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
        modifier = modifier.clip(RoundedCornerShape(10.dp)).background(container).padding(horizontal = 10.dp, vertical = 3.dp),
    )
}

/**
 * One note as a card, like the board: time, subject and mood on top, what was said below.
 * Tap it to fix the subject or mood. A missed check-in shows "Missed" and opens the answer screen.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NoteRow(c: CheckIn, subjects: List<String>, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val lang = LocalLang.current
    val u = LocalUtho.current
    var open by remember(c.timeMs) { mutableStateOf(false) }
    val missed = c.kind == CheckInKind.MISSED
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(u.surf).border(1.dp, u.line, RoundedCornerShape(16.dp))
            .clickable { if (missed) ctx.startActivity(CheckInActivity.answerIntent(ctx, c.timeMs)) else open = !open }
            .padding(horizontal = 16.dp, vertical = 12.dp).testTag("note-${c.timeMs}"),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(JournalWriter.clock(c.timeMs, Summaries.zone, com.riziuzi.utho.core.Lang.EN), fontSize = 13.sp, color = u.muted)
            when {
                missed -> Pill(tr("Missed", "Missed"), u.seccont, u.sectext)
                c.topic != null -> Pill(c.topic, u.acont, u.adeep)
                else -> Text(tr("Subject not set", "Subject set nahi"), fontSize = 13.sp, color = u.muted)
            }
            Box(Modifier.weight(1f))
            if (missed) {
                Text(tr("Answer", "Jawaab dein"), color = u.atext, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Icon(UIcons.chev, contentDescription = null, tint = u.muted, modifier = Modifier.size(18.dp))
            } else if (c.mood != null) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(moodIcon(c.mood), contentDescription = null, tint = u.sectext, modifier = Modifier.size(18.dp))
                    Text(Moods.label(c.mood, lang), fontSize = 13.sp, color = u.sectext)
                }
            }
        }
        if (missed) {
            Text(tr("No answer at this check-in. Answer to count the time.", "Is check-in ka jawaab nahi. Time count karne ke liye jawaab dein."), fontSize = 15.sp, lineHeight = 21.sp, color = u.body)
        } else if (c.text.isNotBlank()) {
            Text(c.text.replaceFirstChar { it.uppercase() }, fontSize = 15.sp, lineHeight = 21.sp, color = u.ink, modifier = if (open) Modifier.testTag("noteText") else Modifier)
        }
        if (open && !missed) {
            val store = Store.get(ctx)
            Text(tr("Subject · tap to change", "Subject · badalne ke liye tap karein"), fontSize = 13.sp, color = u.muted, modifier = Modifier.padding(top = 4.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                subjects.forEach { s ->
                    UChip(s, s == c.topic, {
                        if (s != c.topic) {
                            store.updateCheckIn(c.timeMs) { it.copy(topic = s, corrected = true) }
                            if (c.text.isNotBlank()) {
                                c.topic?.let { old -> store.unlearn(old, c.text) }
                                store.learn(s, c.text, strong = true)
                            }
                        }
                    })
                }
            }
            Text(tr("Mood · tap to change", "Mood · badalne ke liye tap karein"), fontSize = 13.sp, color = u.muted)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                (0..4).forEach { m ->
                    UChip(Moods.label(m, lang), m == c.mood, {
                        val newMood = if (c.mood == m) null else m
                        store.updateCheckIn(c.timeMs) { it.copy(mood = newMood) }
                        if (newMood != null) store.setDayMood(Instant.ofEpochMilli(c.timeMs).atZone(Summaries.zone).toLocalDate(), newMood)
                    })
                }
            }
        }
    }
}

/** The notes as cards, or a hint when there are none. */
@Composable
fun NotesList(notes: List<CheckIn>, subjects: List<String>, empty: String) {
    Column(Modifier.fillMaxWidth().testTag("notesList"), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (notes.isEmpty()) {
            if (empty.isNotBlank()) Muted(empty)
        } else {
            notes.forEach { c -> NoteRow(c, subjects) }
        }
    }
}
