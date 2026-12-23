package com.riziuzi.bamboo.ui

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Park
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.riziuzi.bamboo.core.Rules
import com.riziuzi.bamboo.data.BambooDb
import com.riziuzi.bamboo.desk.DeskPhotos
import com.riziuzi.bamboo.focus.Attendance
import com.riziuzi.bamboo.plan.DayPlan
import com.riziuzi.bamboo.ui.home.CoinChip
import com.riziuzi.bamboo.ui.plants.PlantShop
import com.riziuzi.bamboo.ui.plants.PlantSpecies
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId

/** The side panel's colours: a light sheet, a soft green pill under the open screen. */
internal object Drawer {
    val Surface get() = dayNight(Color(0xFFF7FAF8), Color(0xFF0B1311))
    val ActivePill get() = dayNight(Color(0xFFE4F3EB), Color(0xFF12352A))
    val ActiveText get() = dayNight(Color(0xFF257A57), Color(0xFF7FE0B0))
    val Text get() = dayNight(Color(0xFF2E3A35), Color(0xFFDCE6E1))
    val IconTone get() = dayNight(Color(0xFF687871), Color(0xFF8FA39B))
    val Divider get() = dayNight(Color(0xFFE4ECE8), Color(0xFF1C2925))
    val Footer get() = dayNight(Color(0xFF8C9B94), Color(0xFF6B7B75))
    val Group get() = dayNight(Color(0xFF9AA8A1), Color(0xFF5F6F69))
    val CardTop get() = dayNight(Color(0xFF3FB98A), Color(0xFF1F6B50))
    val CardBottom get() = dayNight(Color(0xFF25805C), Color(0xFF0F3F2E))
}

/**
 * What the side panel's rows say under their names (round 6: design 1, "grouped, with live lines"), all read
 * from the phone when the panel opens. Null or 0 means the row shows only its name.
 */
data class PanelLines(
    val plant: String = "Jade Bamboo",
    val goodDays: Int = 0,
    val nightWaiting: Int = 0,
    val heardToday: Int = 0,
    val next: String? = null,
    val focusToday: String? = null,
    val deskToday: String? = null,
)

/** Reads the panel's lines whenever [key] changes (the panel opening, or another screen). */
@Composable
fun rememberPanelLines(ctx: Context, key: Any): PanelLines {
    val lines by produceState(PanelLines(plant = plantName(ctx)), key) {
        value = withContext(Dispatchers.IO) { runCatching { readLines(ctx) }.getOrNull() } ?: value
    }
    return lines
}

private fun plantName(ctx: Context): String = PlantSpecies.of(PlantShop.now(ctx).chosen).name

private suspend fun readLines(ctx: Context): PanelLines {
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val now = System.currentTimeMillis()
    val dao = BambooDb.get(ctx).dao()
    val start = today.atStartOfDay(zone).toInstant().toEpochMilli()

    // A good day: at least one half hour of focus counted. The run ends today, or yesterday if today has none yet.
    val days = dao.daySessions(today.minusDays(120).toString(), today.toString()).map { it.habitDay }.toSet()
    var d = if (today.toString() in days) today else today.minusDays(1)
    var run = 0
    while (d.toString() in days) { run++; d = d.minusDays(1) }

    val halves = dao.daySessionCount(today.toString(), today.toString())
    val heard = dao.sessionsSince(today.toString()).first().count { it.completedAtUtc >= start && !it.heardText.isNullOrBlank() }
    val next = DayPlan.upcoming(ctx, dao.plan(), now, zone)?.let { n ->
        val tomorrow = java.time.Instant.ofEpochMilli(n.startUtc).atZone(zone).toLocalDate() != today
        "${DayPlan.title(n.item)} · ${DayPlan.label(n.item.startMinute)}" + if (tomorrow) " tomorrow" else ""
    }
    val photos = DeskPhotos.all(ctx).filter { it.timeMs >= start }
    val desk = if (photos.isEmpty()) null else "${photos.count { it.face != null } * 100 / photos.size}% at the desk"
    return PanelLines(
        plant = plantName(ctx),
        goodDays = run,
        nightWaiting = Attendance.open(ctx).size,
        heardToday = heard,
        next = next,
        focusToday = focusLine(halves * Rules.SESSION_MINUTES),
        deskToday = desk,
    )
}

/** "2 h 30 today", "30 min today", or nothing before the first half hour. */
internal fun focusLine(minutes: Int): String? = when {
    minutes <= 0 -> null
    minutes < 60 -> "$minutes min today"
    minutes % 60 == 0 -> "${minutes / 60} h today"
    else -> "${minutes / 60} h ${minutes % 60} today"
}

/** You on top (round 6, the top of design 5): your plant, the good days in a row and the coins. */
@Composable
internal fun PanelHeader(plant: String, goodDays: Int, coins: Int?, modifier: Modifier = Modifier) {
    Column(
        modifier.padding(horizontal = 12.dp).fillMaxWidth().clip(RoundedCornerShape(22.dp))
            .background(Brush.linearGradient(listOf(Drawer.CardTop, Drawer.CardBottom)))
            .padding(start = 16.dp, end = 14.dp, top = 16.dp, bottom = 14.dp)
            .testTag("panel-you"),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.22f)), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Spa, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(plant, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1)
                Text(
                    when (goodDays) {
                        0 -> "a new day"
                        1 -> "1 good day"
                        else -> "$goodDays good days in a row"
                    },
                    fontSize = 12.5.sp, color = Color.White.copy(alpha = 0.82f),
                    modifier = Modifier.testTag("panel-good-days"),
                )
            }
        }
        CoinChip(coins, Modifier.padding(top = 12.dp))
    }
}

/** A quiet group name over its rows (Today, Plan, Grow, You). */
@Composable
internal fun PanelGroup(name: String) {
    Text(
        name.uppercase(), fontSize = 11.sp, fontWeight = FontWeight.Medium, letterSpacing = 1.2.sp, color = Drawer.Group,
        modifier = Modifier.padding(start = 26.dp, top = 18.dp, bottom = 4.dp),
    )
}

/** One destination; [sub] is its live line, [badge] a red count (the Night check's waiting half hours). */
@Composable
internal fun PanelRow(
    label: String, icon: ImageVector, selected: Boolean, tag: String, sub: String? = null, badge: Int = 0,
    test: Boolean = false, onClick: () -> Unit,
) {
    Row(
        Modifier.padding(horizontal = 12.dp, vertical = 1.dp).fillMaxWidth().heightIn(min = 48.dp)
            .clip(RoundedCornerShape(50))
            // Only for testing: a light red background.
            .background(if (selected) Drawer.ActivePill else if (test) TestRed.Light else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(icon, contentDescription = null, tint = if (selected) Drawer.ActiveText else if (test) TestRed.Ink else Drawer.IconTone, modifier = Modifier.size(22.dp))
        Column(Modifier.weight(1f).padding(vertical = if (sub == null) 12.dp else 7.dp)) {
            Text(label, fontSize = 14.5.sp, fontWeight = FontWeight.Medium, color = if (selected) Drawer.ActiveText else Drawer.Text, maxLines = 1)
            if (sub != null) Text(sub, fontSize = 12.sp, color = Drawer.Footer, maxLines = 1, modifier = Modifier.testTag("$tag-sub"))
        }
        if (badge > 0) {
            Box(
                Modifier.heightIn(min = 19.dp).widthIn(min = 19.dp).clip(CircleShape).background(Color(0xFFFF7468)).padding(horizontal = 5.dp).testTag("$tag-badge"),
                contentAlignment = Alignment.Center,
            ) { Text("$badge", fontSize = 11.sp, color = Color.White, fontWeight = FontWeight.Medium) }
        }
    }
}

@Preview(widthDp = 300)
@Composable
private fun PanelHeaderPreview() {
    Column(Modifier.background(Drawer.Surface).padding(vertical = 12.dp)) {
        PanelHeader("Jade Bamboo", goodDays = 12, coins = 1240)
    }
}

@Preview(widthDp = 300, heightDp = 640)
@Composable
private fun SidePanelPreview() {
    Column(Modifier.background(Drawer.Surface).padding(vertical = 12.dp)) {
        PanelHeader("Moonpetal", goodDays = 3, coins = 480)
        PanelGroup("Today")
        PanelRow("Focus Grove", Icons.Rounded.Spa, selected = true, tag = "a", sub = focusLine(130)) {}
        PanelRow("Night check", Icons.Rounded.Bedtime, selected = false, tag = "b", badge = 2) {}
        PanelRow("Check today", Icons.Rounded.Checklist, selected = false, tag = "c", sub = "7 heard") {}
        PanelGroup("Plan")
        PanelRow("Habit Analytics", Icons.Rounded.BarChart, selected = false, tag = "d", sub = "Maths · 3:00 pm") {}
        PanelRow("Tree lab", Icons.Rounded.Park, selected = false, tag = "e", test = true) {}
    }
}
