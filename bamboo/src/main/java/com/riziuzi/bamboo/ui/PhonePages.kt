package com.riziuzi.bamboo.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BatteryFull
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.riziuzi.bamboo.phone.AppGuard
import com.riziuzi.bamboo.sleep.AlarmGuard
import com.riziuzi.bamboo.ui.home.AlarmSoundsSection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A friend at the top of a page, with one short line. */
@Composable
internal fun FriendSays(pal: Pal, line: String, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
        Friend(pal, Modifier.size(104.dp))
        Spacer(Modifier.width(10.dp))
        Box(Modifier.clip(RoundedCornerShape(topStart = 6.dp, topEnd = 22.dp, bottomEnd = 22.dp, bottomStart = 22.dp)).background(Bamboo.Card).padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text(line, fontSize = 16.sp, lineHeight = 21.sp, color = Bamboo.Ink, fontWeight = FontWeight.Medium)
        }
    }
}

/** Which apps Kuro lies on while you work. The chosen ones come first. */
@Composable
internal fun AppsPage(onBack: () -> Unit) {
    val ctx = LocalContext.current
    var chosen by remember { mutableStateOf(AppGuard.apps(ctx)) }
    val first = remember { chosen }
    val all by produceState<List<Pair<String, String>>?>(null) {
        value = withContext(Dispatchers.Default) { AppGuard.installed(ctx).sortedBy { if (it.first in first) 0 else 1 } }
    }
    var allowed by remember { mutableStateOf(AppGuard.allowed(ctx)) }
    val visible = rememberStarted()
    LaunchedEffect(visible) { if (visible) allowed = AppGuard.allowed(ctx) }
    AppsList(
        all, chosen, allowed, onBack, onAllow = { AppGuard.ask(ctx) },
        icon = { pkg -> runCatching { ctx.packageManager.getApplicationIcon(pkg).toBitmap(96, 96).asImageBitmap() }.getOrNull() },
    ) { pkg, on -> chosen = if (on) chosen + pkg else chosen - pkg; AppGuard.setApps(ctx, chosen) }
}

@Composable
private fun AppsList(
    all: List<Pair<String, String>>?, chosen: Set<String>, allowed: Boolean, onBack: () -> Unit, onAllow: () -> Unit,
    icon: (String) -> ImageBitmap?, onPick: (String, Boolean) -> Unit,
) {
    Column(Modifier.fillMaxSize().backdrop().statusBarsPadding()) {
        PageTop("Closed apps", onBack)
        val n = all?.count { it.first in chosen } ?: chosen.size
        FriendSays(if (n == 0) Pal.KURO_SHOCK else Pal.KURO_LIE, if (n == 0) "Nothing to lie on?" else if (n == 1) "I lie on this one while you work." else "I lie on these $n while you work.")
        Spacer(Modifier.height(10.dp))
        if (!allowed) Row(
            Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Bamboo.Selected).clickable(onClick = onAllow).padding(16.dp).testTag("apps-allow"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Lock, null, tint = Bamboo.Emerald, modifier = Modifier.size(24.dp))
            Spacer(Modifier.width(14.dp))
            Text("Let me see which app is open", fontSize = 16.sp, color = Bamboo.Ink, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            Text("Allow", fontSize = 16.sp, color = Bamboo.Emerald, fontWeight = FontWeight.Bold)
        }
        LazyColumn(Modifier.weight(1f)) {
            items(all.orEmpty(), key = { it.first }) { (pkg, name) ->
                val on = pkg in chosen
                Row(
                    Modifier.fillMaxWidth().clickable { onPick(pkg, !on) }.padding(horizontal = 20.dp, vertical = 8.dp).testTag("app-$pkg"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val im by produceState<ImageBitmap?>(null, pkg) { value = withContext(Dispatchers.Default) { icon(pkg) } }
                    Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(Bamboo.Track)) { im?.let { Image(it, null, Modifier.fillMaxSize()) } }
                    Spacer(Modifier.width(16.dp))
                    Text(name, fontSize = 17.sp, color = Bamboo.Ink, maxLines = 1, modifier = Modifier.weight(1f))
                    Switch(
                        on, { onPick(pkg, it) },
                        colors = SwitchDefaults.colors(checkedTrackColor = Bamboo.Emerald, checkedThumbColor = Color.White, uncheckedTrackColor = Bamboo.Track, uncheckedThumbColor = Color.White, uncheckedBorderColor = Bamboo.Track),
                    )
                }
            }
        }
        Box(
            Modifier.navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp).fillMaxWidth().height(56.dp).clip(RoundedCornerShape(20.dp)).background(Bamboo.Emerald).clickable(onClick = onBack).testTag("apps-done"),
            contentAlignment = Alignment.Center,
        ) { Text("Done", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White) }
    }
}

/** What wakes you: the birds, the bamboo and the sound under them. */
@Composable
internal fun SoundsPage(onBack: () -> Unit) {
    PageFrame("What wakes you", onBack) {
        FriendSays(Pal.TOKI_WHISTLE, "Listen first. Then choose one.")
        Spacer(Modifier.height(16.dp))
        Box(Modifier.padding(horizontal = 16.dp)) { AlarmSoundsSection() }
    }
}

/** Keeping the alarm alive on phones that close apps by themselves. */
@Composable
internal fun GuardPage(onBack: () -> Unit) {
    val ctx = LocalContext.current
    var free by remember { mutableStateOf(AlarmGuard.batteryFree(ctx)) }
    val stopped = remember { AlarmGuard.forceStoppedAt(ctx) > 0L }
    val visible = rememberStarted()
    LaunchedEffect(visible) { if (visible) free = AlarmGuard.batteryFree(ctx) }
    GuardRows(free, stopped, onBack, onBattery = { AlarmGuard.askBattery(ctx) }) { AlarmGuard.seen(ctx); AlarmGuard.openAppInfo(ctx) }
}

@Composable
private fun GuardRows(batteryFree: Boolean, stopped: Boolean, onBack: () -> Unit, onBattery: () -> Unit, onInfo: () -> Unit) {
    PageFrame("Keep me awake", onBack) {
        FriendSays(if (stopped || !batteryFree) Pal.TOKI_STRICT else Pal.TOKI_JOYFUL, if (stopped) "Your phone closed me while I rang." else if (batteryFree) "I can ring all night." else "Your phone may close me at night.")
        Spacer(Modifier.height(16.dp))
        GuardRow(Icons.Rounded.BatteryFull, "Let me run in the background", if (batteryFree) "Done" else "Allow", batteryFree, onBattery)
        GuardRow(Icons.Rounded.RocketLaunch, "Turn on “Auto launch” for Bamboo", "Open", false, onInfo)
        GuardRow(Icons.Rounded.Lock, "In your recent apps, hold Bamboo and tap “Lock”", "", false, null)
    }
}

@Composable
private fun GuardRow(icon: ImageVector, text: String, act: String, done: Boolean, onClick: (() -> Unit)?) {
    Row(
        Modifier.padding(horizontal = 16.dp, vertical = 5.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Bamboo.Card)
            .let { if (onClick != null && !done) it.clickable(onClick = onClick) else it }.heightIn(min = 68.dp).padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = Bamboo.Emerald, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(16.dp))
        Text(text, fontSize = 16.5.sp, lineHeight = 21.sp, color = Bamboo.Ink, modifier = Modifier.weight(1f))
        if (act.isNotEmpty()) Text(act, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = if (done) Bamboo.InkSoft else Bamboo.Emerald, modifier = Modifier.padding(start = 10.dp))
    }
}

@Composable
internal fun PageTop(title: String, onBack: () -> Unit) {
    Row(Modifier.padding(start = 6.dp, top = 6.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack, modifier = Modifier.testTag("page-back")) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = Bamboo.Ink) }
        Text(title, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = Bamboo.Ink)
    }
}

@Preview
@Composable
private fun FriendSaysPreview() { BambooTheme { FriendSays(Pal.KURO_LIE, "I lie on these 3 while you work.") } }

@Preview(widthDp = 390, heightDp = 700)
@Composable
private fun AppsListPreview() {
    BambooTheme { AppsList(listOf("a" to "Instagram", "b" to "YouTube", "c" to "Calculator"), setOf("a", "b"), false, {}, {}, { null }) { _, _ -> } }
}

@Preview(widthDp = 390, heightDp = 600)
@Composable
private fun GuardRowsPreview() { BambooTheme { GuardRows(false, false, {}, {}) {} } }

@Preview
@Composable
private fun GuardRowPreview() { BambooTheme { GuardRow(Icons.Rounded.BatteryFull, "Let me run in the background", "Allow", false) {} } }

@Preview
@Composable
private fun PageTopPreview() { BambooTheme { PageTop("Closed apps") {} } }
