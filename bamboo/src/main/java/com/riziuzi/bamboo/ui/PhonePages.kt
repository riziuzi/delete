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

/** Which apps are closed while you work: all of them, less the ones that are switched off here, or only the chosen ones. The exceptions come first. */
@Composable
internal fun AppsPage(onBack: () -> Unit) {
    val ctx = LocalContext.current
    var every by remember { mutableStateOf(AppGuard.every(ctx)) }
    var free by remember { mutableStateOf(AppGuard.free(ctx)) }
    var chosen by remember { mutableStateOf(AppGuard.apps(ctx)) }
    val first = remember(every) { if (every) free else chosen }
    val all by produceState<List<Pair<String, String>>?>(null, first) {
        value = withContext(Dispatchers.Default) { AppGuard.installed(ctx).sortedBy { if (it.first in first) 0 else 1 } }
    }
    // Both are needed: to see which app is open, and to cover it.
    fun missing() = if (!AppGuard.allowed(ctx)) Trip.USAGE else if (!Trip.POP_UP.isOn(ctx)) Trip.POP_UP else null
    var need by remember { mutableStateOf(missing()) }
    val visible = rememberStarted()
    LaunchedEffect(visible) { if (visible) need = missing() }
    AppsList(
        all, if (every) all.orEmpty().map { it.first }.toSet() - free else chosen, every, need, onBack, onAllow = { need?.let { com.riziuzi.bamboo.phone.AskFirst.go(ctx, if (it == Trip.USAGE) com.riziuzi.bamboo.phone.What.USAGE else com.riziuzi.bamboo.phone.What.POP_UP) } },
        onEvery = { every = it; AppGuard.setEvery(ctx, it) },
        icon = { pkg -> runCatching { ctx.packageManager.getApplicationIcon(pkg).toBitmap(96, 96).asImageBitmap() }.getOrNull() },
    ) { pkg, on ->
        if (every) { free = if (on) free - pkg else free + pkg; AppGuard.setFree(ctx, free) }
        else { chosen = if (on) chosen + pkg else chosen - pkg; AppGuard.setApps(ctx, chosen) }
    }
}

@Composable
private fun AppsList(
    all: List<Pair<String, String>>?, chosen: Set<String>, every: Boolean, need: Trip?, onBack: () -> Unit, onAllow: () -> Unit, onEvery: (Boolean) -> Unit,
    icon: (String) -> ImageBitmap?, onPick: (String, Boolean) -> Unit,
) {
    Column(Modifier.fillMaxSize().backdrop().statusBarsPadding()) {
        PageTop("Blocked apps", onBack)
        val n = all?.count { it.first in chosen } ?: chosen.size
        val open = if (every) (all?.size ?: 0) - n else 0
        FriendSays(
            if (n == 0) Pal.KURO_SHOCK else Pal.KURO_LIE,
            if (every) (if (open <= 0) "All apps are blocked while you study." else "All apps except $open are blocked while you study.")
            else if (n == 0) "Choose the apps to block while you study." else if (n == 1) "1 app is blocked while you study." else "$n apps are blocked while you study.",
        )
        Spacer(Modifier.height(10.dp))
        if (need != null) Row(
            Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Bamboo.Selected).clickable(onClick = onAllow).padding(16.dp).testTag("apps-allow"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Lock, null, tint = Bamboo.Emerald, modifier = Modifier.size(24.dp))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(if (need == Trip.USAGE) "Permission needed: usage access" else "Permission needed: display over other apps", fontSize = 16.sp, color = Bamboo.Ink, fontWeight = FontWeight.Medium)
                Text(if (need == Trip.USAGE) "Shows Bamboo which app is open, to block the apps you choose. This stays on your phone." else "Lets Bamboo cover a blocked app with its own page.", fontSize = 14.sp, lineHeight = 18.sp, color = Bamboo.InkSoft)
            }
            Text("Allow", fontSize = 16.sp, color = Bamboo.Emerald, fontWeight = FontWeight.Bold)
        }
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Bamboo.Card).clickable { onEvery(!every) }.padding(horizontal = 16.dp, vertical = 12.dp).testTag("apps-all"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Block all apps", fontSize = 17.sp, color = Bamboo.Ink, fontWeight = FontWeight.Bold)
                Text("Phone, contacts, clock, camera, calculator and phone settings stay open.", fontSize = 14.sp, lineHeight = 18.sp, color = Bamboo.InkSoft)
            }
            Spacer(Modifier.width(12.dp))
            Switch(every, onEvery, colors = switchLook())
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
                        colors = switchLook(),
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

@Composable
private fun switchLook() = SwitchDefaults.colors(checkedTrackColor = Bamboo.Emerald, checkedThumbColor = Color.White, uncheckedTrackColor = Bamboo.Track, uncheckedThumbColor = Color.White, uncheckedBorderColor = Bamboo.Track)

/** What wakes you: the birds, the bamboo and the sound under them. */
@Composable
internal fun SoundsPage(onBack: () -> Unit) {
    PageFrame("Alarm sound", onBack) {
        FriendSays(Pal.TOKI_WHISTLE, "Tap a sound to hear it.")
        Spacer(Modifier.height(16.dp))
        Box(Modifier.padding(horizontal = 16.dp)) { AlarmSoundsSection() }
    }
}

/** Keeping the alarm alive on phones that close apps by themselves. */
/** The privacy policy, as Google Play asks for it inside the app. The page on the internet is made from the same text. */
@Composable
internal fun PrivacyPage(onBack: () -> Unit) {
    val ctx = LocalContext.current
    // The weather and Google's online voice are not part of the build for the Play Store, so their lines are left out there.
    val store = com.riziuzi.bamboo.web.Choices.store(ctx)
    PrivacyText(remember { runCatching { ctx.assets.open("privacy.txt").bufferedReader().readLines() }.getOrDefault(emptyList()).filter { !store || "Weather on Home" !in it && "Google voice" !in it } }, onBack)
}

@Composable
private fun PrivacyText(lines: List<String>, onBack: () -> Unit) = PageFrame("Privacy policy", onBack) {
    Column(Modifier.padding(horizontal = 20.dp).testTag("privacy")) {
        lines.filter { it.isNotBlank() }.forEach { l ->
            if (l.startsWith("# ")) Text(l.drop(2), fontSize = 19.sp, lineHeight = 24.sp, color = Bamboo.Ink, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 20.dp, bottom = 6.dp))
            else Text(l, fontSize = 16.sp, lineHeight = 23.sp, color = Bamboo.Ink, modifier = Modifier.padding(bottom = 8.dp))
        }
    }
}

@androidx.compose.ui.tooling.preview.Preview(widthDp = 390)
@Composable
private fun PrivacyTextPreview() = BambooTheme { PrivacyText(listOf("Bamboo is an alarm clock and study timer.", "# Camera", "The camera counts your push-ups.")) {} }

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
    PageFrame("Alarm reliability", onBack) {
        FriendSays(if (stopped || !batteryFree) Pal.TOKI_STRICT else Pal.TOKI_JOYFUL, if (stopped) "The phone closed the app during the last alarm." else if (batteryFree) "The alarm is allowed to run all night." else "The phone may close the app at night.")
        Spacer(Modifier.height(16.dp))
        GuardRow(Icons.Rounded.BatteryFull, "Allow running in the background", if (batteryFree) "Done" else "Allow", batteryFree, onBattery)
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
private fun FriendSaysPreview() { BambooTheme { FriendSays(Pal.KURO_LIE, "3 apps are blocked while you study.") } }

@Preview(widthDp = 390, heightDp = 700)
@Composable
private fun AppsListPreview() {
    BambooTheme { AppsList(listOf("a" to "Instagram", "b" to "YouTube", "c" to "Calculator"), setOf("a", "b"), true, Trip.USAGE, {}, {}, {}, { null }) { _, _ -> } }
}

@Preview(widthDp = 390, heightDp = 600)
@Composable
private fun GuardRowsPreview() { BambooTheme { GuardRows(false, false, {}, {}) {} } }

@Preview
@Composable
private fun GuardRowPreview() { BambooTheme { GuardRow(Icons.Rounded.BatteryFull, "Allow running in the background", "Allow", false) {} } }

@Preview
@Composable
private fun PageTopPreview() { BambooTheme { PageTop("Blocked apps") {} } }
