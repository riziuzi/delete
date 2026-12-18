package com.riziuzi.bamboo.ui

import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.riziuzi.bamboo.R
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.riziuzi.bamboo.data.BambooDb
import com.riziuzi.bamboo.focus.Attendance
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private object C {
    val Bg = Color(0xFFF4F5F2)
    val Ink = Color(0xFF1D2A24)
    val Said = Color(0xFF23302B)
    val Soft = Color(0xFF6A7A73)
    val None = Color(0xFF9AA6A1)
}

/** How a check-in is marked on Check today. */
enum class TodayMark(val icon: String, val bg: Color, val fg: Color, val dot: Color) {
    OK("✓", Color(0xFFE4F5EC), Color(0xFF2F9E73), Color(0xFF2F9E73)),
    UNSURE("?", Color(0xFFFFF2CC), Color(0xFFA77A14), Color(0xFFE0B23D)),
    OFF("–", Color(0xFFECEEED), Color(0xFF8A9792), Color(0xFFB8C0BC)),
}

/** One check-in of today: its time, what it heard ("" for no answer) and its mark. */
data class TodayItem(val key: String, val time: String, val said: String, val mark: TodayMark)

/** The marks the student set on Check today, kept on the phone. */
object TodayMarkStore {
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("check_today", Context.MODE_PRIVATE)
    fun get(ctx: Context, key: String): TodayMark? = prefs(ctx).getString(key, null)?.let { n -> TodayMark.entries.firstOrNull { it.name == n } }
    fun set(ctx: Context, key: String, m: TodayMark) = prefs(ctx).edit().putString(key, m.name).apply()
}

/** The heard words: Roboto Flex cut at slant -8, width 104, optical size 14, weight 340. */
private val SaidFont = FontFamily(Font(R.font.roboto_flex_slant, FontWeight.Normal))

private val hm = DateTimeFormatter.ofPattern("h:mm", Locale.ENGLISH)
private val dayFmt = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)

/**
 * Check today (round 3, from Utho): every check-in today with the words it heard. Tap the dot to switch between
 * counted, not sure and not counted.
 */
@Composable
fun CheckTodayScreen() {
    val ctx = LocalContext.current
    val goTo = LocalGoTo.current
    val zone = ZoneId.systemDefault()
    val today = remember { LocalDate.now(zone) }
    val sessions by remember { BambooDb.get(ctx).dao().sessionsSince(today.toString()) }.collectAsState(emptyList())
    val set = remember { mutableStateMapOf<String, TodayMark>() }
    val items = remember(sessions, set.toMap()) {
        val start = today.atStartOfDay(zone).toInstant().toEpochMilli()
        val heard = sessions.filter { it.completedAtUtc >= start }.map { s ->
            val key = "${s.blockId}#${s.sessionIndex}"
            val said = s.heardText.orEmpty()
            val auto = when {
                said.isBlank() -> TodayMark.OFF
                s.subjectTag != null -> TodayMark.OK
                else -> TodayMark.UNSURE
            }
            s.completedAtUtc to TodayItem(key, Instant.ofEpochMilli(s.completedAtUtc).atZone(zone).format(hm), said, set[key] ?: TodayMarkStore.get(ctx, key) ?: auto)
        }
        val missed = Attendance.all(ctx).filter { it.answer != "yes" && it.toMs >= start }.map { m ->
            m.toMs to TodayItem(m.key, Instant.ofEpochMilli(m.toMs).atZone(zone).format(hm), "", set[m.key] ?: TodayMarkStore.get(ctx, m.key) ?: TodayMark.OFF)
        }
        (heard + missed).sortedBy { it.first }.map { it.second }
    }
    CheckTodayContent(
        day = today.format(dayFmt),
        items = items,
        onMark = { key, m -> TodayMarkStore.set(ctx, key, m); set[key] = m },
        menu = { MenuButton(tint = Bamboo.Ink) },
        onSkies = { goTo(Tab.SKIES) },
    )
}

@Composable
private fun CheckTodayContent(day: String, items: List<TodayItem>, onMark: (String, TodayMark) -> Unit, menu: @Composable () -> Unit, onSkies: () -> Unit = {}) {
    Column(Modifier.fillMaxSize().background(C.Bg).statusBarsPadding().navigationBarsPadding().testTag("check-today")) {
        Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            menu()
            Spacer(Modifier.width(4.dp))
            Text("Check today", style = MaterialTheme.typography.titleLarge, color = C.Ink, modifier = Modifier.weight(1f))
            // The week of skies.
            Box(Modifier.size(48.dp).clip(CircleShape).clickable(onClick = onSkies).testTag("today-skies"), contentAlignment = Alignment.Center) {
                Text("✦", fontSize = 18.sp, color = Color(0xFF2B4F9E))
            }
        }
        Text(day, fontSize = 12.sp, color = C.Soft, modifier = Modifier.padding(start = 18.dp, bottom = 2.dp))
        Column(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            if (items.isEmpty()) {
                Text("–", fontSize = 22.sp, color = C.None, modifier = Modifier.fillMaxWidth().padding(top = 40.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
            items.forEach { TodayRow(it, onMark) }
            Row(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 24.dp), horizontalArrangement = Arrangement.Center) {
                TodayMark.entries.forEach { m ->
                    Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(9.dp).clip(CircleShape).background(m.dot))
                        Spacer(Modifier.width(5.dp))
                        Text(m.icon, fontSize = 12.sp, color = C.Soft)
                    }
                }
            }
        }
    }
}

@Composable
private fun TodayRow(item: TodayItem, onMark: (String, TodayMark) -> Unit) {
    Row(
        Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color.White)
            .padding(horizontal = 14.dp, vertical = 12.dp).testTag("today-row"),
        verticalAlignment = Alignment.Top,
    ) {
        Text(item.time, fontSize = 12.sp, color = C.Soft, modifier = Modifier.width(40.dp).padding(top = 3.dp))
        Spacer(Modifier.width(8.dp))
        Box(Modifier.weight(1f)) {
            if (item.said.isBlank()) Text("–", fontSize = 14.sp, color = C.None)
            // Round 4: Roboto Flex, a little wider and slanted: the app's own letters, with a voice of their own.
            else Text(item.said, fontSize = 15.sp, fontFamily = SaidFont, lineHeight = 20.sp, color = C.Said)
        }
        Spacer(Modifier.width(10.dp))
        val bg by animateColorAsState(item.mark.bg, tween(300), label = "mark")
        Box(
            Modifier.size(28.dp).clip(CircleShape).background(bg)
                .clickable { onMark(item.key, TodayMark.entries[(item.mark.ordinal + 1) % TodayMark.entries.size]) }.testTag("today-mark"),
            contentAlignment = Alignment.Center,
        ) {
            AnimatedContent(item.mark, transitionSpec = { (fadeIn(tween(200)) + scaleIn(initialScale = 0.6f)) togetherWith fadeOut(tween(120)) }, label = "icon") { m ->
                Text(m.icon, fontSize = 13.sp, color = m.fg)
            }
        }
    }
}

@Preview(widthDp = 380, heightDp = 640)
@Composable
private fun CheckTodayContentPreview() {
    CheckTodayContent(
        day = "Fri 18 Dec",
        items = listOf(
            TodayItem("a", "9:30", "The polity chapter, preamble and the fundamental rights.", TodayMark.OK),
            TodayItem("b", "10:30", "", TodayMark.OFF),
            TodayItem("c", "11:30", "Integration by parts, ten questions from the book.", TodayMark.UNSURE),
            TodayItem("d", "4:00", "Dynamic programming and two leetcode problems.", TodayMark.OK),
        ),
        onMark = { _, _ -> },
        menu = {},
    )
}

@Preview
@Composable
private fun TodayRowPreview() {
    Box(Modifier.background(C.Bg).padding(vertical = 8.dp)) { TodayRow(TodayItem("a", "2:30", "History notes on the Mauryan empire.", TodayMark.OK)) { _, _ -> } }
}
