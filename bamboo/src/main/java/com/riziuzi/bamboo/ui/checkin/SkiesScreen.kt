package com.riziuzi.bamboo.ui.checkin

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.riziuzi.bamboo.R
import com.riziuzi.bamboo.data.BambooDb
import com.riziuzi.bamboo.ui.MenuButton
import com.riziuzi.bamboo.ui.Motion
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val Serif = FontFamily(Font(R.font.cormorant_italic_500, FontWeight.Medium, FontStyle.Italic))
private val dayFmt = DateTimeFormatter.ofPattern("EEE", Locale.ENGLISH)

/** One day of the week of skies: its name, a few words heard that day, and how many check-ins it had. */
data class SkyDay(val epochDay: Long, val name: String, val said: String, val count: Int)

/**
 * Your week of skies (round 3): each day's check-ins leave a sky, its swirl drawn from the day; a star for the day
 * when it had a check-in. Seven make the week. Opened from Check today.
 */
@Composable
fun SkiesScreen() {
    val ctx = LocalContext.current
    val zone = ZoneId.systemDefault()
    val today = remember { LocalDate.now(zone) }
    val from = today.minusDays(6)
    val sessions by remember { BambooDb.get(ctx).dao().sessionsSince(from.toString()) }.collectAsState(emptyList())
    val days = remember(sessions) {
        (0L..6L).map { i ->
            val d = from.plusDays(i)
            val of = sessions.filter { Instant.ofEpochMilli(it.completedAtUtc).atZone(zone).toLocalDate() == d }
            val said = of.mapNotNull { it.heardText?.takeIf { t -> t.isNotBlank() } }.firstOrNull().orEmpty()
                .split(" ").take(3).joinToString(" ").trimEnd('.', ',')
            SkyDay(d.toEpochDay(), d.format(dayFmt), said, of.size)
        }
    }
    SkiesContent(days, live = !Motion.calm, menu = { MenuButton(tint = Color(0xFFDDE5E1)) })
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SkiesContent(days: List<SkyDay>, live: Boolean, menu: @Composable () -> Unit) {
    var clock by remember { mutableFloatStateOf(0f) }
    if (live) LaunchedEffect(Unit) {
        var last = 0L
        while (true) withFrameNanos { n ->
            if (last != 0L) clock += ((n - last) / 1e9f).coerceAtMost(0.05f)
            last = n
        }
    }
    Column(Modifier.fillMaxSize().background(Color.Black).statusBarsPadding().navigationBarsPadding().testTag("skies")) {
        Box(Modifier.padding(4.dp)) { menu() }
        FlowRow(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            days.forEachIndexed { i, d -> SkyTile(d, i, clock) }
        }
    }
}

@Composable
private fun SkyTile(d: SkyDay, i: Int, clock: Float) {
    val sky = remember(d.epochDay) { StarrySky((d.epochDay % 9973).toInt() + 3, jitter = 46f, strokes = 220) }
    val state = remember(d.epochDay, d.count) {
        SkyState().apply {
            flow = i * 7f
            if (d.count > 0) born = BornStar(60f + i * 28f, 250f + (i % 3) * 30f, 1.1f)
        }
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(108.dp)) {
        Canvas(Modifier.size(108.dp, 232.dp).clip(RoundedCornerShape(16.dp)).border(1.dp, Color(0xFF1A2230), RoundedCornerShape(16.dp))) {
            state.t = clock + i * 3f
            state.flow = i * 7f + clock * 0.22f
            sky.draw(this, state)
            if (d.count == 0) drawRect(Color.Black.copy(alpha = 0.45f))
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(d.name, fontSize = 12.sp, color = Color(0xFF9AA6B5))
            if (d.count > 1) Text("  ✦${d.count}", fontSize = 11.sp, color = Color(0xFFF2D77D))
        }
        if (d.said.isNotEmpty()) Text(
            d.said, fontFamily = Serif, fontSize = 13.sp, color = Color(0xFF6E7A8C), maxLines = 1, overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

@Preview(widthDp = 380, heightDp = 820)
@Composable
private fun SkiesContentPreview() {
    val names = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
    val said = listOf("polity, preamble", "graphs, BFS", "", "dynamic programming", "essay draft", "mock test", "revision")
    SkiesContent(names.indices.map { SkyDay(20_440L + it, names[it], said[it], if (said[it].isEmpty()) 0 else it % 3 + 1) }, live = false, menu = {})
}

@Preview
@Composable
private fun SkyTilePreview() {
    Box(Modifier.background(Color.Black).padding(8.dp)) { SkyTile(SkyDay(20_444L, "Fri", "essay draft", 2), 4, 3f) }
}
