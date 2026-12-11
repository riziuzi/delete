package com.riziuzi.bamboo.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.riziuzi.bamboo.core.BlockStatus
import com.riziuzi.bamboo.data.BambooDb
import com.riziuzi.bamboo.data.BlockRow
import com.riziuzi.bamboo.data.SessionRow
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/**
 * A screen opened from the side panel. Its data is read local-first: shown in the first frame when Bamboo has
 * read it before, otherwise a moment later (a small note appears only if that takes longer than 0.4 s).
 */
@Composable
private fun Page(title: String, tag: String, loaded: Boolean, content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit) {
    Column(Modifier.fillMaxSize().background(Bamboo.Paper).statusBarsPadding().navigationBarsPadding().testTag(tag)) {
        // Top bar: the side-panel button at top-left (handbook Ch 18.7), then the page name.
        Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            MenuButton(tint = Bamboo.Ink)
            Spacer(Modifier.width(4.dp))
            Text(title, style = MaterialTheme.typography.titleLarge, color = Bamboo.Ink)
        }
        Box(Modifier.fillMaxSize()) {
            androidx.compose.animation.AnimatedVisibility(
                loaded,
                enter = androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(200)),
                exit = androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(120)),
            ) {
                LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    content = content,
                )
            }
            SlowNote(!loaded, Modifier.align(Alignment.TopCenter).padding(top = 8.dp), dark = true)
        }
    }
}

@Composable
private fun Card(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Bamboo.Card).padding(18.dp),
        content = content,
    )
}

@Composable
private fun Label(text: String) = Text(text, style = MaterialTheme.typography.labelMedium, color = Bamboo.InkSoft)

private fun today() = LocalDate.now()

private fun hm(minutes: Int): String = when {
    minutes < 60 -> "$minutes min"
    minutes % 60 == 0 -> "${minutes / 60} h"
    else -> "${minutes / 60} h ${minutes % 60} min"
}

private fun statusWord(b: BlockRow) = if (b.blockType == "SLEEP_WAKE") when (b.endReason) {
    "PUSHUPS_DONE" -> "Sleep · woke with push-ups"
    "ALARM_TIMEOUT" -> "Sleep · alarm unanswered"
    "BLOCK_RUNNING" -> "Sleep · skipped, another block was running"
    null -> "Sleep · running"
    else -> "Sleep · ended early"
} else if (b.endReason == "BLOCK_RUNNING") "Skipped · another block was running" else when (b.status) {
    BlockStatus.COMPLETED.name -> "Complete"
    BlockStatus.PARTIAL.name -> "Stopped early"
    BlockStatus.MISSED.name -> "No session done"
    else -> "Running"
}

// ---------------- Stats ----------------

@Composable
fun StatsScreen() {
    val ctx = LocalContext.current
    val dao = remember { BambooDb.get(ctx).dao() }
    val from = remember { today().minusDays(6).toString() }
    val blocksL = rememberLocal("blocksSince:$from") { dao.blocksSince(from) }
    val sessionsL = rememberLocal("sessionsSince:$from") { dao.sessionsSince(from) }
    val blocks = blocksL?.value ?: emptyList()
    val sessions = sessionsL?.value ?: emptyList()
    val todayStr = today().toString()
    val todayBlocks = blocks.filter { it.habitDay == todayStr }
    val todayIds = todayBlocks.map { it.clientEventId }.toSet()
    val todaySessions = sessions.filter { it.blockId in todayIds }

    Page("Habit Analytics", "stats", loaded = blocksL != null && sessionsL != null) {
        item {
            Card {
                Label("TODAY")
                Spacer(Modifier.height(6.dp))
                Text(
                    hm(todaySessions.size * 30),
                    style = TabularDigits.copy(fontSize = 34.sp, fontWeight = FontWeight.Light),
                    color = Bamboo.Ink,
                    modifier = Modifier.testTag("today-minutes"),
                )
                Text("focused", style = MaterialTheme.typography.bodyMedium, color = Bamboo.InkSoft)
                Spacer(Modifier.height(14.dp))
                Row {
                    Stat("${todaySessions.size}", "sessions", Modifier.weight(1f))
                    Stat("${todayBlocks.count { it.status == BlockStatus.COMPLETED.name }}", "blocks complete", Modifier.weight(1f))
                    Stat("${todayBlocks.count { it.status == BlockStatus.PARTIAL.name || it.status == BlockStatus.MISSED.name }}", "stopped early", Modifier.weight(1f))
                }
            }
        }
        item { WeekCard(blocks, sessions) }
        val subjects = todaySessions.mapNotNull { it.subjectTag }.groupingBy { it }.eachCount().toList().sortedByDescending { it.second }
        if (subjects.isNotEmpty()) item {
            Card {
                Label("SUBJECTS TODAY")
                Spacer(Modifier.height(10.dp))
                subjects.forEach { (name, n) ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(name, style = MaterialTheme.typography.bodyLarge, color = Bamboo.Ink)
                        Spacer(Modifier.weight(1f))
                        Text(hm(n * 30), style = TabularDigits.copy(fontSize = 15.sp), color = Bamboo.InkSoft)
                    }
                }
            }
        }
        if (blocks.isNotEmpty()) item {
            Card {
                Label("RECENT BLOCKS")
                Spacer(Modifier.height(8.dp))
                blocks.sortedByDescending { it.startedAtUtc }.take(8).forEach { b ->
                    BlockLine(b, sessions.filter { it.blockId == b.clientEventId })
                }
            }
        } else item {
            Card {
                Text("No focus blocks yet this week.", style = MaterialTheme.typography.bodyLarge, color = Bamboo.Ink)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Start a block on the Grove tab. Each finished 30-minute session shows up here.",
                    style = MaterialTheme.typography.bodyMedium, color = Bamboo.InkSoft,
                )
            }
        }
    }
}

@Composable
private fun Stat(value: String, label: String, modifier: Modifier) {
    Column(modifier) {
        Text(value, style = TabularDigits.copy(fontSize = 22.sp, fontWeight = FontWeight.Medium), color = Bamboo.Ink)
        Text(label, style = MaterialTheme.typography.labelMedium, color = Bamboo.InkSoft)
    }
}

@Composable
private fun BlockLine(b: BlockRow, sessions: List<SessionRow>) {
    val time = Instant.ofEpochMilli(b.startedAtUtc).atZone(ZoneId.of(b.timezone))
    val day = if (b.habitDay == today().toString()) "Today" else time.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("$day · ${time.format(DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH))}", style = MaterialTheme.typography.labelLarge, color = Bamboo.Ink)
            val subjects = sessions.mapNotNull { it.subjectTag }.distinct().joinToString(", ")
            Text(
                statusWord(b) + if (subjects.isNotEmpty()) " · $subjects" else "",
                style = MaterialTheme.typography.bodyMedium, color = Bamboo.InkSoft,
            )
        }
        Text(
            if (b.blockType == "SLEEP_WAKE") (b.wakeDelaySeconds?.let { "+${it / 60} min" } ?: "—") else "${b.completedSessions}/${b.targetSessions}",
            style = TabularDigits.copy(fontSize = 16.sp, fontWeight = FontWeight.Medium),
            color = if (b.status == BlockStatus.COMPLETED.name) Bamboo.Emerald else Bamboo.InkSoft,
        )
    }
}

@Composable
private fun WeekCard(blocks: List<BlockRow>, sessions: List<SessionRow>) {
    val days = (6 downTo 0).map { today().minusDays(it.toLong()) }
    val byBlock = blocks.associateBy { it.clientEventId }
    val perDay = days.map { d -> sessions.count { byBlock[it.blockId]?.habitDay == d.toString() } }
    val max = (perDay.maxOrNull() ?: 0).coerceAtLeast(4)
    Card {
        Label("LAST 7 DAYS · SESSIONS")
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth().height(120.dp).testTag("week-chart"), verticalAlignment = Alignment.Bottom) {
            days.forEachIndexed { i, d ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(if (perDay[i] > 0) "${perDay[i]}" else "", style = MaterialTheme.typography.labelMedium, color = Bamboo.InkSoft)
                    Spacer(Modifier.height(4.dp))
                    Canvas(Modifier.width(18.dp).height(80.dp)) {
                        val h = size.height * perDay[i] / max
                        drawRoundRect(Bamboo.Mint, Offset.Zero, size, CornerRadius(8f))
                        if (h > 0) drawRoundRect(
                            if (i == days.lastIndex) Bamboo.Emerald else Bamboo.Emerald.copy(alpha = 0.55f),
                            Offset(0f, size.height - h), Size(size.width, h), CornerRadius(8f),
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        d.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.ENGLISH),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (i == days.lastIndex) Bamboo.Ink else Bamboo.InkSoft,
                    )
                }
            }
        }
    }
}

// ---------------- Mountain ----------------

@Composable
fun MountainScreen() {
    val ctx = LocalContext.current
    val dao = remember { BambooDb.get(ctx).dao() }
    val from = remember { today().minusDays(6).toString() }
    val blocksL = rememberLocal("blocksSince:$from") { dao.blocksSince(from) }
    val blocks = blocksL?.value ?: emptyList()
    val days = (6 downTo 0).map { today().minusDays(it.toLong()) }
    val perDay = days.map { d -> blocks.filter { it.habitDay == d.toString() }.sumOf { it.completedSessions } }

    Page("Terraced Mountain", "mountain", loaded = blocksL != null) {
        item {
            Card {
                Label("TODAY'S PLOT")
                Spacer(Modifier.height(6.dp))
                Text(
                    if (perDay.last() == 0) "Your plot is waiting for its first plant."
                    else "${perDay.last()} plant${if (perDay.last() == 1) "" else "s"} grew today.",
                    style = MaterialTheme.typography.bodyLarge, color = Bamboo.Ink,
                )
                Spacer(Modifier.height(8.dp))
                Box(
                    Modifier.fillMaxWidth().height(170.dp).clip(RoundedCornerShape(16.dp))
                        .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Bamboo.Selected, Bamboo.Card))),
                ) {
                    Canvas(Modifier.fillMaxSize().testTag("today-plot")) {
                        with(GroveArt) { plot(Offset(size.width / 2, size.height * 0.74f), size.width * 0.72f, perDay.last()) }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    "Each finished 30-minute session plants one bamboo. The first one each day is the tall Mother Bamboo.",
                    style = MaterialTheme.typography.bodyMedium, color = Bamboo.InkSoft,
                )
            }
        }
        item {
            Card {
                Label("THIS WEEK'S TERRACES")
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    days.forEachIndexed { i, d ->
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Canvas(Modifier.fillMaxWidth().height(64.dp)) {
                                with(GroveArt) { plot(Offset(size.width / 2, size.height * 0.78f), size.width * 0.92f, perDay[i]) }
                            }
                            Text(
                                d.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.ENGLISH),
                                style = MaterialTheme.typography.labelMedium,
                                color = if (i == days.lastIndex) Bamboo.Ink else Bamboo.InkSoft,
                            )
                        }
                    }
                }
            }
        }
        item {
            Card {
                Label("COMING NEXT")
                Spacer(Modifier.height(6.dp))
                Text(
                    "The spiral mountain, villagers, weather and the Chronicle are built in phase 2. Your plots from now on " +
                        "will move onto the mountain when it arrives.",
                    style = MaterialTheme.typography.bodyMedium, color = Bamboo.InkSoft,
                )
            }
        }
    }
}

// ---------------- World ----------------

@Composable
fun WorldScreen() {
    val ctx = LocalContext.current
    val dao = remember { BambooDb.get(ctx).dao() }
    val coinsL = rememberLocal("coins", eager = true) { dao.coinBalance() }
    val recentL = rememberLocal("recentCoins:20") { dao.recentCoins(20) }
    val coins = coinsL?.value ?: 0
    val recent = recentL?.value ?: emptyList()

    Page("World & coins", "world", loaded = coinsL != null && recentL != null) {
        item {
            Card {
                Label("COINS")
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(22.dp).clip(CircleShape).background(Bamboo.Gold))
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "$coins",
                        style = TabularDigits.copy(fontSize = 34.sp, fontWeight = FontWeight.Light),
                        color = Bamboo.Ink,
                        modifier = Modifier.testTag("world-coins"),
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "Earned from finished focus sessions (10 each). You will spend them on island upgrades and new worlds.",
                    style = MaterialTheme.typography.bodyMedium, color = Bamboo.InkSoft,
                )
            }
        }
        if (recent.isNotEmpty()) item {
            Card {
                Label("COIN HISTORY")
                Spacer(Modifier.height(8.dp))
                recent.forEach { c ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(c.reason, style = MaterialTheme.typography.bodyMedium, color = Bamboo.Ink, modifier = Modifier.weight(1f))
                        Text(
                            (if (c.amount >= 0) "+" else "") + c.amount,
                            style = TabularDigits.copy(fontSize = 15.sp, fontWeight = FontWeight.Medium),
                            color = if (c.amount >= 0) Bamboo.Emerald else Bamboo.Terracotta,
                        )
                    }
                }
            }
        }
    }
}
