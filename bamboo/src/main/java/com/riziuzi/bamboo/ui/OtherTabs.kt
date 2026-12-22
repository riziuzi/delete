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
internal fun Page(title: String, tag: String, loaded: Boolean, content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit) {
    Column(Modifier.fillMaxSize().background(Bamboo.Paper).statusBarsPadding().navigationBarsPadding().testTag(tag)) {
        // Top bar: the side-panel button at top-left (handbook Ch 18.7), then the page name.
        Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            MenuButton(tint = Bamboo.Ink)
            Spacer(Modifier.width(4.dp))
            Text(title, style = MaterialTheme.typography.titleLarge, color = Bamboo.Ink, modifier = Modifier.weight(1f))
            TestBadge(Modifier.padding(end = 16.dp))
        }
        Box(Modifier.fillMaxSize()) {
            androidx.compose.animation.AnimatedVisibility(
                loaded,
                enter = androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(200)),
                exit = androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(120)),
            ) {
                LazyColumn(
                    Modifier.fillMaxSize().testTag("$tag-list"),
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
internal fun Card(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Bamboo.Card).padding(18.dp),
        content = content,
    )
}

@Composable
internal fun Label(text: String) = Text(text, style = MaterialTheme.typography.labelMedium, color = Bamboo.InkSoft)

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
