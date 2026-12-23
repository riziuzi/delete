package com.riziuzi.bamboo.ui.home

import androidx.compose.ui.graphics.compositeOver
import com.riziuzi.bamboo.ui.backdrop
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.material.icons.rounded.Grass
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.WbTwilight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.riziuzi.bamboo.ui.Bamboo
import com.riziuzi.bamboo.ui.MenuButton
import com.riziuzi.bamboo.ui.lanterns.LanternDay
import com.riziuzi.bamboo.ui.lanterns.skyAt

/** The plan's times the cards' summaries need: the night's bedtime and wake-up ("10:30 PM", "6:30 AM"). */
internal data class NightTimes(val bed: String, val wake: String)

/**
 * Settings (round 7, your pick, round-6 design 2 "Three cards that open"): three calm cards say what each part of the
 * day is set to (Morning "6:30 AM · Wood pigeon · 10 push-ups", Day, Night). Tap one and it opens into its rows while
 * the others make room; tap it again to close. App and Test are two small rows at the bottom (Test light red). Search
 * waits behind the magnifier in the corner.
 */
@Composable
fun SettingsScreen() {
    val ctx = LocalContext.current
    val goTo = com.riziuzi.bamboo.ui.LocalGoTo.current
    val flow = remember { HomeSettings.state(ctx) }
    val s = flow.collectAsState().value ?: HomeSettings.now(ctx)
    val alarm = remember { com.riziuzi.bamboo.sleep.AlarmSounds.state(ctx) }.collectAsState().value ?: com.riziuzi.bamboo.sleep.AlarmSounds.now(ctx)
    val voice by remember { com.riziuzi.bamboo.voice.VoiceSettings.state(ctx) }.collectAsState()
    val dao = remember { com.riziuzi.bamboo.data.BambooDb.get(ctx).dao() }
    val plan = com.riziuzi.bamboo.ui.rememberLocal("plan", eager = true) { dao.planFlow() }?.value ?: emptyList()
    val night = plan.firstOrNull { it.blockType != com.riziuzi.bamboo.core.BlockType.FOCUS.name && !it.nap }?.let {
        NightTimes(com.riziuzi.bamboo.plan.DayPlan.label(it.startMinute), com.riziuzi.bamboo.plan.DayPlan.label(com.riziuzi.bamboo.plan.DayPlan.endMinute(it)))
    }
    // A sound tapped here plays for a few seconds; leaving Settings ends it.
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { Ambience.endTaste() } }
    // Round 15: whether the alarm may open over other apps (checked again on coming back from the phone's settings).
    val canOver = { android.os.Build.VERSION.SDK_INT < 23 || android.provider.Settings.canDrawOverlays(ctx) }
    var overOthers by remember { mutableStateOf(canOver()) }
    // Round 16: whether the battery lets Bamboo run without limits, and whether the phone force-stopped it mid-alarm.
    var batteryFree by remember { mutableStateOf(com.riziuzi.bamboo.sleep.AlarmGuard.batteryFree(ctx)) }
    var stoppedAt by remember { mutableStateOf(com.riziuzi.bamboo.sleep.AlarmGuard.forceStoppedAt(ctx)) }
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(owner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                overOthers = canOver()
                batteryFree = com.riziuzi.bamboo.sleep.AlarmGuard.batteryFree(ctx)
                stoppedAt = com.riziuzi.bamboo.sleep.AlarmGuard.forceStoppedAt(ctx)
            }
        }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    SettingsContent(
        s,
        birdName = com.riziuzi.bamboo.sleep.AlarmSounds.bird(alarm.bird).name,
        everyMorning = alarm.everyMorning,
        night = night,
        voiceLang = langLabel(voice.lang),
        onView = { HomeSettings.setDayView(ctx, it) },
        onSoundOn = { HomeSettings.setSoundOn(ctx, it); if (!it) Ambience.endTaste() },
        onSound = { HomeSettings.setSound(ctx, it); Ambience.taste(ctx, it) },
        look = com.riziuzi.bamboo.ui.AppLook.mode,
        onLook = { com.riziuzi.bamboo.ui.AppLook.set(ctx, it) },
        backdrop = com.riziuzi.bamboo.ui.Backdrop.kind,
        onBackdrop = { com.riziuzi.bamboo.ui.Backdrop.set(ctx, it) },
        menu = { MenuButton(tint = Bamboo.Ink) },
        onGo = goTo,
        pushups = com.riziuzi.bamboo.sleep.wakePushups(),
        onPushups = { com.riziuzi.bamboo.sleep.WakePushups.set(ctx, it) },
        morningPhoto = com.riziuzi.bamboo.sleep.morningPhoto(),
        onMorningPhoto = { com.riziuzi.bamboo.sleep.MorningPhoto.set(ctx, it) },
        overOthers = overOthers,
        onOverOthers = {
            runCatching {
                ctx.startActivity(
                    android.content.Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION, android.net.Uri.fromParts("package", ctx.packageName, null))
                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
        },
        // Round 14 (your note): a sound being tried stops when the Day card closes (or the focus sound is switched off).
        onDayClosed = { Ambience.endTaste() },
        batteryFree = batteryFree,
        stoppedByPhone = stoppedAt > 0L,
        onBattery = { com.riziuzi.bamboo.sleep.AlarmGuard.askBattery(ctx) },
        onAppInfo = { com.riziuzi.bamboo.sleep.AlarmGuard.seen(ctx); stoppedAt = 0L; com.riziuzi.bamboo.sleep.AlarmGuard.openAppInfo(ctx) },
        // A phone that stopped Bamboo mid-alarm: Morning opens by itself, on the fix.
        startOpen = if (stoppedAt > 0L) Part.MORNING else null,
    )
}

private fun langLabel(l: com.riziuzi.bamboo.voice.VoiceLang) = when (l) {
    com.riziuzi.bamboo.voice.VoiceLang.ENGLISH -> "English"
    com.riziuzi.bamboo.voice.VoiceLang.HINDI -> "हिंदी"
    com.riziuzi.bamboo.voice.VoiceLang.MIX -> "हिं · En"
}

/** The three parts of the day, each a card. */
private enum class Part(val label: String, val icon: ImageVector, val tone: Color) {
    MORNING("Morning", Icons.Rounded.WbTwilight, Color(0xFFE8A34A)),
    DAY("Day", Icons.Rounded.WbSunny, Color(0xFF5B8FB9)),
    NIGHT("Night", Icons.Rounded.Bedtime, Color(0xFF8A7BD1)),
}

/** One thing search can find: what it is called, words it answers to, and the card (or page) it opens. */
private class Find(val label: String, val words: String, val part: Part? = null, val tab: com.riziuzi.bamboo.ui.Tab? = null, val app: Boolean = false)

private val findable = listOf(
    Find("Alarm sound", "alarm sound birds bamboo wake morning ring", part = Part.MORNING),
    Find("Push-ups", "push ups pushups wake alarm camera", part = Part.MORNING),
    Find("Morning photo", "morning photo camera picture face selfie alarm", part = Part.MORNING),
    Find("Focus sound", "focus sound rain wind music ambience", part = Part.DAY),
    Find("Voice", "voice mic microphone language hindi english listen commands mic sound", tab = com.riziuzi.bamboo.ui.Tab.VOICE),
    Find("Check-ins", "check in checkin 30 minutes half hour", part = Part.DAY),
    Find("Night sleep", "night sleep bed bedtime wake schedule", part = Part.NIGHT),
    Find("Today", "today night check check today unanswered half hours settle", tab = com.riziuzi.bamboo.ui.Tab.NIGHT_CHECK),
    Find("Home", "home lantern arc saturn ring day view", app = true),
    Find("Look", "look night day dark light mode theme black", app = true),
    Find("Background", "background woven weave paper texture wallpaper icon logo", app = true),
    Find("Test", "test practice tools", tab = com.riziuzi.bamboo.ui.Tab.TEST),
)

@Composable
private fun SettingsContent(
    s: HomeSettings.State,
    birdName: String,
    everyMorning: Boolean,
    night: NightTimes?,
    voiceLang: String,
    onView: (HomeSettings.DayView) -> Unit,
    onSoundOn: (Boolean) -> Unit,
    onSound: (HomeSettings.Sound) -> Unit,
    look: com.riziuzi.bamboo.ui.AppLook.Mode,
    onLook: (com.riziuzi.bamboo.ui.AppLook.Mode) -> Unit,
    menu: @Composable () -> Unit,
    onGo: (com.riziuzi.bamboo.ui.Tab) -> Unit = {},
    alarm: @Composable () -> Unit = { AlarmSoundsSection() },
    startOpen: Part? = null,
    startSearch: String? = null,
    pushups: Int = com.riziuzi.bamboo.core.Rules.WAKE_PUSHUPS,
    onPushups: (Int) -> Unit = {},
    onDayClosed: () -> Unit = {},
    morningPhoto: Boolean = false,
    onMorningPhoto: (Boolean) -> Unit = {},
    overOthers: Boolean = true,
    onOverOthers: () -> Unit = {},
    backdrop: com.riziuzi.bamboo.ui.Backdrop.Kind = com.riziuzi.bamboo.ui.Backdrop.Kind.PAPER,
    onBackdrop: (com.riziuzi.bamboo.ui.Backdrop.Kind) -> Unit = {},
    batteryFree: Boolean = true,
    stoppedByPhone: Boolean = false,
    onBattery: () -> Unit = {},
    onAppInfo: () -> Unit = {},
) {
    var open by remember { mutableStateOf(startOpen) }
    val dayClosed by androidx.compose.runtime.rememberUpdatedState(onDayClosed)
    LaunchedEffect(open == Part.DAY) { if (open != Part.DAY) dayClosed() }
    var appOpen by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf(startSearch) }
    val haptic = LocalHapticFeedback.current
    val toggle = { p: Part ->
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        open = if (open == p) null else p
    }
    Column(Modifier.fillMaxSize().backdrop().statusBarsPadding().navigationBarsPadding().testTag("settings")) {
        Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            menu()
            Spacer(Modifier.width(4.dp))
            if (query == null) {
                Text("Settings", style = MaterialTheme.typography.titleLarge, color = Bamboo.Ink, modifier = Modifier.weight(1f))
                IconButton(onClick = { query = "" }, modifier = Modifier.testTag("settings-search")) {
                    Icon(Icons.Rounded.Search, contentDescription = "Search", tint = Bamboo.InkSoft)
                }
            } else {
                SearchField(query ?: "", { query = it }, Modifier.weight(1f))
                IconButton(onClick = { query = null }) { Icon(Icons.Rounded.Close, contentDescription = "Close search", tint = Bamboo.InkSoft) }
            }
        }
        val q = query?.trim()?.lowercase().orEmpty()
        if (query != null && q.isNotEmpty()) {
            // Search: only the rows that match; a tap opens their card (or their page).
            val hits = findable.filter { f -> f.label.lowercase().contains(q) || f.words.split(' ').any { it.startsWith(q) } }
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(RoundedCornerShape(18.dp)).background(Bamboo.Card).testTag("settings-results")) {
                if (hits.isEmpty()) Text("—", color = Bamboo.InkSoft, modifier = Modifier.padding(16.dp))
                hits.forEach { f ->
                    val tone = f.part?.tone ?: Bamboo.InkSoft
                    SettingRow(f.part?.icon ?: if (f.app) Icons.Rounded.Home else f.tab?.icon ?: Icons.Rounded.Search, f.label, "", tone) {
                        query = null
                        when {
                            f.tab != null -> onGo(f.tab)
                            f.app -> appOpen = true
                            else -> open = f.part
                        }
                    }
                }
            }
            return@Column
        }
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).animateContentSize(tween(380))) {
            PartCard(
                Part.MORNING,
                summary = listOfNotNull(night?.wake, if (everyMorning) "a new bird each morning" else birdName, com.riziuzi.bamboo.sleep.pushupsLabel(pushups)).joinToString(" · "),
                open = open == Part.MORNING, onToggle = { toggle(Part.MORNING) },
            ) {
                alarm()
                Spacer(Modifier.height(6.dp))
                PushupsRow(pushups, onPushups)
                MorningPhotoRow(morningPhoto, onMorningPhoto)
                if (!overOthers) OverOthersRow(onOverOthers)
                AlarmAliveRow(batteryFree, stoppedByPhone, onBattery, onAppInfo)
                SettingRow(Icons.Rounded.Schedule, "Wake-up", night?.wake ?: "—", Part.MORNING.tone) { onGo(com.riziuzi.bamboo.ui.Tab.SCHEDULE) }
            }
            Spacer(Modifier.height(10.dp))
            PartCard(
                Part.DAY,
                summary = listOf(if (s.soundOn) s.sound.label else "quiet focus", "check-in every 30 min", voiceLang).joinToString(" · "),
                open = open == Part.DAY, onToggle = { toggle(Part.DAY) },
            ) {
                Row(
                    Modifier.fillMaxWidth().clickable { onSoundOn(!s.soundOn) }.padding(horizontal = 4.dp, vertical = 6.dp).testTag("sound-on"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = Part.DAY.tone, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(12.dp))
                    Text("Focus sound", fontSize = 15.sp, color = Bamboo.Ink, modifier = Modifier.weight(1f))
                    Switch(s.soundOn, onCheckedChange = onSoundOn, colors = SwitchDefaults.colors(checkedTrackColor = Bamboo.Emerald, checkedThumbColor = Color.White))
                }
                if (s.soundOn) HomeSettings.Sound.entries.forEach { snd ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onSound(snd) }.padding(start = 36.dp, end = 4.dp, top = 8.dp, bottom = 8.dp).testTag("sound-${snd.name.lowercase()}"),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(snd.label, fontSize = 14.sp, color = Bamboo.Ink, modifier = Modifier.weight(1f))
                        if (s.sound == snd) Text("✓", color = Bamboo.Emerald, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                }
                SettingRow(Icons.Outlined.ChatBubbleOutline, "Check-ins", "30 min", Part.DAY.tone)
                SettingRow(Icons.Rounded.Mic, "Voice", voiceLang, Part.DAY.tone, tag = "settings-voice") { onGo(com.riziuzi.bamboo.ui.Tab.VOICE) }
            }
            Spacer(Modifier.height(10.dp))
            PartCard(
                Part.NIGHT,
                summary = night?.let { "bed ${it.bed} · wake ${it.wake}" } ?: "no night sleep planned",
                open = open == Part.NIGHT, onToggle = { toggle(Part.NIGHT) },
            ) {
                SettingRow(Icons.Rounded.Bedtime, "Night sleep", night?.let { "${it.bed} – ${it.wake}" } ?: "—", Part.NIGHT.tone) { onGo(com.riziuzi.bamboo.ui.Tab.SCHEDULE) }
                SettingRow(Icons.Rounded.Checklist, "Today", "", Part.NIGHT.tone) { onGo(com.riziuzi.bamboo.ui.Tab.NIGHT_CHECK) }
            }
            Spacer(Modifier.height(18.dp))
            // App and Test: two small rows at the bottom.
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Bamboo.Card)) {
                // Round 14 (your note): the Home row sits in the card like the Look row below it (16 dp in, 12 dp from
                // the right edge), so its symbol and its "Lantern arc ›" line up with Look's.
                Box(Modifier.padding(start = 12.dp, end = 8.dp, top = 2.dp)) {
                    SettingRow(Icons.Rounded.Home, "Home", s.dayView.label, Bamboo.InkSoft, tag = "settings-app") { appOpen = !appOpen }
                }
                if (appOpen) Row(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    HomeSettings.DayView.entries.forEach { v ->
                        ViewCard(v, selected = s.dayView == v, Modifier.weight(1f)) { onView(v) }
                    }
                }
                LookRow(look, onLook)
                BackdropRow(backdrop, onBackdrop)
            }
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(TestPink).clickable { onGo(com.riziuzi.bamboo.ui.Tab.TEST) }
                    .padding(horizontal = 16.dp, vertical = 12.dp).testTag("settings-test"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Science, contentDescription = null, tint = TestRed, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(12.dp))
                Text("Test", fontSize = 15.sp, color = TestRed, modifier = Modifier.weight(1f))
                Text("›", fontSize = 20.sp, color = TestRed)
            }
            Spacer(Modifier.height(30.dp))
        }
    }
}

private val TestPink get() = com.riziuzi.bamboo.ui.TestRed.Light
private val TestRed get() = com.riziuzi.bamboo.ui.TestRed.Ink

/**
 * Round 14 (your note): the push-ups that stop the alarm. Round 15 (your note: − and + were too slow): the number is
 * dragged up or down, faster the further it goes, 0 to 100. 0 is no push-ups: turning the alarm off is enough.
 */
@Composable
private fun PushupsRow(n: Int, onChange: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp).testTag("settings-pushups"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.FitnessCenter, contentDescription = null, tint = Part.MORNING.tone, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Text("Push-ups", fontSize = 15.sp, color = Bamboo.Ink, modifier = Modifier.weight(1f))
        NumberDrum(n, com.riziuzi.bamboo.sleep.WakePushups.MIN..com.riziuzi.bamboo.sleep.WakePushups.MAX, Part.MORNING.tone, onChange)
    }
}

/**
 * A number set by dragging it up (more) or down (less), like a drum: a small drag moves it one at a time, a long one
 * runs fast, with a soft tick at each number. While held, the numbers either side show faintly above and below.
 */
@Composable
internal fun NumberDrum(value: Int, range: IntRange, tone: Color, onChange: (Int) -> Unit, modifier: Modifier = Modifier, held: Boolean = false) {
    val haptic = LocalHapticFeedback.current
    val latest = androidx.compose.runtime.rememberUpdatedState(value)
    val change = androidx.compose.runtime.rememberUpdatedState(onChange)
    var holding by remember { mutableStateOf(held) }
    val k by animateFloatAsState(if (holding) 1f else 0f, tween(180), label = "drum")
    val density = androidx.compose.ui.platform.LocalDensity.current
    Box(
        // Held, the pill grows up and down past its row (into the gaps around it, nothing moves) like a drum, so the
        // numbers either side show clear of the one in the middle.
        modifier.size(66.dp, 44.dp)
            .drawBehind {
                val grow = 16.dp.toPx() * k
                drawRoundRect(
                    tone.copy(alpha = 0.14f + 0.12f * k),
                    topLeft = androidx.compose.ui.geometry.Offset(0f, -grow),
                    size = androidx.compose.ui.geometry.Size(size.width, size.height + 2f * grow),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(22.dp.toPx()),
                )
            }
            .pointerInput(range) {
                val step = with(density) { 10.dp.toPx() }
                val fast = with(density) { 110.dp.toPx() }
                var from = 0
                var dragged = 0f
                detectVerticalDragGestures(
                    onDragStart = { from = latest.value; dragged = 0f; holding = true },
                    onDragEnd = { holding = false },
                    onDragCancel = { holding = false },
                ) { c, dy ->
                    c.consume()
                    dragged -= dy
                    val d = kotlin.math.abs(dragged)
                    val steps = (d / step * (1f + d / fast)).toInt() * if (dragged < 0f) -1 else 1
                    val v = (from + steps).coerceIn(range.first, range.last)
                    if (v != latest.value) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        change.value(v)
                    }
                }
            }
            .testTag("pushups-drum"),
        contentAlignment = Alignment.Center,
    ) {
        if (k > 0.01f) {
            val off = with(density) { 27.dp.toPx() } * k
            if (value < range.last) Text("${value + 1}", fontSize = 12.sp, color = Bamboo.InkSoft.copy(alpha = 0.7f * k), modifier = Modifier.graphicsLayer { translationY = -off })
            if (value > range.first) Text("${value - 1}", fontSize = 12.sp, color = Bamboo.InkSoft.copy(alpha = 0.7f * k), modifier = Modifier.graphicsLayer { translationY = off })
        }
        Text(
            "$value", fontSize = (17 + 2 * k).sp, fontWeight = FontWeight.Medium, color = Bamboo.Ink,
            modifier = Modifier.testTag("pushups-count"),
        )
        // ⌃ ⌄: it moves up and down.
        Canvas(Modifier.matchParentSize().padding(horizontal = 9.dp)) {
            val a = (1f - k) * 0.5f
            if (a <= 0.01f) return@Canvas
            val x = size.width - 2.dp.toPx()
            val w = 3.dp.toPx()
            val c = size.height / 2f
            val col = Bamboo.InkSoft.copy(alpha = a)
            drawLine(col, androidx.compose.ui.geometry.Offset(x - w, c - 4.dp.toPx()), androidx.compose.ui.geometry.Offset(x, c - 7.dp.toPx()), 1.3f.dp.toPx())
            drawLine(col, androidx.compose.ui.geometry.Offset(x, c - 7.dp.toPx()), androidx.compose.ui.geometry.Offset(x + w, c - 4.dp.toPx()), 1.3f.dp.toPx())
            drawLine(col, androidx.compose.ui.geometry.Offset(x - w, c + 4.dp.toPx()), androidx.compose.ui.geometry.Offset(x, c + 7.dp.toPx()), 1.3f.dp.toPx())
            drawLine(col, androidx.compose.ui.geometry.Offset(x, c + 7.dp.toPx()), androidx.compose.ui.geometry.Offset(x + w, c + 4.dp.toPx()), 1.3f.dp.toPx())
        }
    }
}

/**
 * Round 15 (your note): the morning photo, off to start with. On, the alarm's camera takes one photo of you each
 * morning (kept with the day's photos); with no push-ups set, your face and a tap then turn the alarm off.
 */
@Composable
private fun MorningPhotoRow(on: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onChange(!on) }.padding(horizontal = 4.dp, vertical = 6.dp).testTag("settings-morning-photo"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.PhotoCamera, contentDescription = null, tint = Part.MORNING.tone, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Text("Morning photo", fontSize = 15.sp, color = Bamboo.Ink, modifier = Modifier.weight(1f))
        Switch(on, onCheckedChange = onChange, colors = SwitchDefaults.colors(checkedTrackColor = Bamboo.Emerald, checkedThumbColor = Color.White))
    }
}

/**
 * Round 15 (your note: after the phone kills Bamboo, the alarm should come back as the whole screen, sun and all).
 * Android only lets the alarm open its screen by itself with "Display over other apps" allowed. Shown only until it is.
 */
@Composable
private fun OverOthersRow(onAllow: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onAllow).padding(horizontal = 4.dp, vertical = 10.dp).testTag("settings-over-others"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Layers, contentDescription = null, tint = Part.MORNING.tone, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Text("Alarm over other apps", fontSize = 15.sp, color = Bamboo.Ink, modifier = Modifier.weight(1f))
        Text(
            "Allow", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Color.White,
            modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(Part.MORNING.tone).padding(horizontal = 14.dp, vertical = 6.dp),
        )
    }
}

/**
 * Round 16 (your note: cleared, the alarm went quiet and never came back). Your phone force-stops an app cleared from
 * the recent apps, and nothing can come back from that. Bamboo now stays out of the recent apps while it rings, and
 * these three things on the phone keep it alive the rest of the time: lock it in the recent apps, no battery limits,
 * and auto launch (on OnePlus inside the app's page, under Battery). Opens into the three steps; red when the phone
 * did stop Bamboo mid-alarm.
 */
@Composable
private fun AlarmAliveRow(batteryFree: Boolean, stopped: Boolean, onBattery: () -> Unit, onAppInfo: () -> Unit, startOpen: Boolean = stopped) {
    var open by remember { mutableStateOf(startOpen) }
    val red = Color(0xFFC0473F)
    Column(Modifier.fillMaxWidth().testTag("settings-alarm-alive")) {
        Row(
            Modifier.fillMaxWidth().clickable { open = !open }.padding(horizontal = 4.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Lock, contentDescription = null, tint = if (stopped) red else Part.MORNING.tone, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Alarm can't be cleared", fontSize = 15.sp, color = Bamboo.Ink)
                if (stopped) Text("Your phone stopped Bamboo while it rang", fontSize = 12.sp, color = red)
            }
            Icon(Icons.Rounded.ExpandMore, contentDescription = null, tint = Bamboo.InkSoft, modifier = Modifier.size(20.dp).rotate(if (open) 180f else 0f))
        }
        AnimatedVisibility(open, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            Column(
                Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, bottom = 10.dp)
                    .clip(RoundedCornerShape(14.dp)).background(Part.MORNING.tone.copy(alpha = 0.10f).compositeOver(Bamboo.Card)).padding(12.dp),
            ) {
                AliveStep(Icons.Rounded.Lock, "Recents › hold Bamboo › lock", done = null, action = null, onAction = {})
                AliveStep(Icons.Rounded.BatteryChargingFull, "Battery · no limits", done = batteryFree, action = "Allow", onAction = onBattery, tag = "alive-battery")
                AliveStep(Icons.Rounded.RocketLaunch, "Battery › auto launch on", done = null, action = "Open", onAction = onAppInfo, tag = "alive-launch")
            }
        }
    }
}

@Composable
private fun AliveStep(icon: ImageVector, label: String, done: Boolean?, action: String?, onAction: () -> Unit, tag: String = "") {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp).testTag(tag), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(30.dp).clip(RoundedCornerShape(15.dp)).background(Color.White.copy(alpha = 0.7f)), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = Part.MORNING.tone, modifier = Modifier.size(17.dp))
        }
        Spacer(Modifier.width(10.dp))
        Text(label, fontSize = 14.sp, color = Bamboo.Ink, modifier = Modifier.weight(1f))
        when {
            done == true -> Text("✓", fontSize = 18.sp, color = Bamboo.Emerald, modifier = Modifier.padding(end = 10.dp))
            action != null -> Text(
                action, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Color.White,
                modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(Part.MORNING.tone).clickable(onClick = onAction).padding(horizontal = 12.dp, vertical = 5.dp),
            )
        }
    }
}

/** Look: by the clock, day, or night; three symbols in bubbles, the chosen one filled. */
@Composable
private fun LookRow(look: com.riziuzi.bamboo.ui.AppLook.Mode, onLook: (com.riziuzi.bamboo.ui.AppLook.Mode) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 6.dp, bottom = 6.dp).testTag("settings-look"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Contrast, contentDescription = null, tint = Bamboo.InkSoft, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Text("Look", fontSize = 15.sp, color = Bamboo.Ink, modifier = Modifier.weight(1f))
        listOf(
            com.riziuzi.bamboo.ui.AppLook.Mode.TIME to Icons.Rounded.Schedule,
            com.riziuzi.bamboo.ui.AppLook.Mode.DAY to Icons.Rounded.WbSunny,
            com.riziuzi.bamboo.ui.AppLook.Mode.NIGHT to Icons.Rounded.DarkMode,
        ).forEach { (m, icon) ->
            val on = look == m
            Box(
                Modifier.padding(start = 8.dp).size(40.dp).clip(RoundedCornerShape(20.dp))
                    .background(if (on) Bamboo.Emerald else Bamboo.Track.copy(alpha = 0.5f))
                    .clickable { onLook(m) }.testTag("look-${m.name.lowercase()}"),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = m.name.lowercase(), tint = if (on) Color.White else Bamboo.InkSoft, modifier = Modifier.size(20.dp))
            }
        }
    }
}

/**
 * Round 15 (your note on Schedule look 7): the background of every section but the home. Paper (the default) or
 * Woven; Woven also makes logo 2 the app's icon.
 */
@Composable
private fun BackdropRow(kind: com.riziuzi.bamboo.ui.Backdrop.Kind, onPick: (com.riziuzi.bamboo.ui.Backdrop.Kind) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 6.dp, bottom = 10.dp).testTag("settings-backdrop"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Wallpaper, contentDescription = null, tint = Bamboo.InkSoft, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Text("Background", fontSize = 15.sp, color = Bamboo.Ink, modifier = Modifier.weight(1f))
        com.riziuzi.bamboo.ui.Backdrop.Kind.entries.forEach { k ->
            val on = kind == k
            Box(
                Modifier.padding(start = 8.dp).size(40.dp).clip(RoundedCornerShape(20.dp))
                    .border(if (on) 2.5.dp else 1.dp, if (on) Bamboo.Emerald else Bamboo.Track, RoundedCornerShape(20.dp))
                    .padding(if (on) 4.dp else 0.dp).clip(RoundedCornerShape(20.dp))
                    .clickable { onPick(k) }.testTag("backdrop-${k.name.lowercase()}"),
                contentAlignment = Alignment.Center,
            ) {
                if (k == com.riziuzi.bamboo.ui.Backdrop.Kind.WOVEN) com.riziuzi.bamboo.ui.WovenSwatch(Modifier.fillMaxSize())
                else Box(Modifier.fillMaxSize().background(Bamboo.Paper))
            }
        }
    }
}

/** A card for one part of the day: its symbol, name and summary; open, its rows below. */
@Composable
private fun PartCard(part: Part, summary: String, open: Boolean, onToggle: () -> Unit, rows: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(if (open) Bamboo.Card else part.tone.copy(alpha = 0.12f).compositeOver(Bamboo.Paper))
            .testTag("settings-${part.name.lowercase()}"),
    ) {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onToggle).padding(horizontal = 16.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(part.icon, contentDescription = null, tint = part.tone, modifier = Modifier.size(24.dp))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(part.label, fontSize = 17.sp, fontWeight = FontWeight.Medium, color = Bamboo.Ink)
                Text(summary, fontSize = 13.sp, color = Bamboo.InkSoft, maxLines = 1)
            }
            val turn by animateFloatAsState(if (open) 180f else 0f, tween(300), label = "chev")
            Icon(Icons.Rounded.ExpandMore, contentDescription = null, tint = Bamboo.InkSoft, modifier = Modifier.rotate(turn))
        }
        AnimatedVisibility(open, enter = expandVertically(tween(380)) + fadeIn(tween(300)), exit = shrinkVertically(tween(320)) + fadeOut(tween(200))) {
            Column(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 12.dp)) { rows() }
        }
    }
}

/** One row: a symbol, its name, its value in grey, and › when it goes somewhere. */
@Composable
private fun SettingRow(icon: ImageVector, label: String, value: String, tone: Color, tag: String? = null, onClick: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).let { if (onClick != null) it.clickable(onClick = onClick) else it }
            .padding(horizontal = 4.dp, vertical = 12.dp).let { if (tag != null) it.testTag(tag) else it },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = tone, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Text(label, fontSize = 15.sp, color = Bamboo.Ink, modifier = Modifier.weight(1f))
        if (value.isNotEmpty()) Text(value, fontSize = 14.sp, color = Bamboo.InkSoft)
        if (onClick != null) Text("  ›", fontSize = 20.sp, color = Bamboo.InkSoft)
    }
}

/** The search field that the magnifier opens. */
@Composable
private fun SearchField(value: String, onChange: (String) -> Unit, modifier: Modifier) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Row(
        modifier.height(40.dp).clip(RoundedCornerShape(20.dp)).background(Bamboo.Card).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Search, contentDescription = null, tint = Bamboo.InkSoft, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        BasicTextField(
            value, onChange, singleLine = true, textStyle = TextStyle(fontSize = 15.sp, color = Bamboo.Ink),
            cursorBrush = SolidColor(Bamboo.Emerald), modifier = Modifier.weight(1f).focusRequester(focus).testTag("settings-search-field"),
        )
    }
}

@Composable
private fun Label(text: String) {
    Text(text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Bamboo.InkSoft, modifier = Modifier.padding(top = 8.dp, bottom = 10.dp))
}

/** A small live drawing of each view to choose from. */
@Composable
private fun ViewCard(v: HomeSettings.DayView, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(
        modifier.clip(RoundedCornerShape(18.dp)).background(Bamboo.Card)
            .border(if (selected) 2.dp else 1.dp, if (selected) Bamboo.Emerald else Bamboo.Track, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick).padding(8.dp).testTag("view-${v.name.lowercase()}"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(12.dp))) {
            val (top, bottom) = skyAt(640f)
            Canvas(Modifier.fillMaxSize()) {
                drawRect(Brush.verticalGradient(listOf(top, bottom)))
                val c = androidx.compose.ui.geometry.Offset(size.width / 2f, size.height * 0.62f)
                val r = size.width * 0.26f
                if (v == HomeSettings.DayView.RING) {
                    val geo = RingGeo(c, r, size.width / 400f)
                    for (m in 0 until 1440 step 6) {
                        drawLine(Color.White.copy(alpha = 0.3f + 0.4f * ((geo.depth(m + 3f) + 1f) / 2f)), geo.at(m.toFloat()), geo.at(m + 6f), 2f)
                    }
                } else {
                    val geo = ArcGeo(size.width, size.height * 1.4f)
                    var prev = geo.atS(0f)
                    for (i in 1..40) {
                        val p = geo.atS(i / 40f)
                        drawLine(Color.White.copy(alpha = 0.7f), prev, p, 2f)
                        prev = p
                    }
                    LanternDay.sample.forEach { b ->
                        val p = geo.at(b.start.toFloat())
                        drawLine(Color.White.copy(alpha = 0.6f), p, p.copy(y = p.y + 8f), 1f)
                        drawRoundRect(b.tone, p.copy(x = p.x - 4f, y = p.y + 8f), androidx.compose.ui.geometry.Size(8f, 11f), androidx.compose.ui.geometry.CornerRadius(4f))
                    }
                }
                drawCircle(Color.White.copy(alpha = 0.1f), r, c)
                drawOval(Bamboo.Turf, c.copy(x = c.x - r * 0.45f, y = c.y + r * 0.1f), androidx.compose.ui.geometry.Size(r * 0.9f, r * 0.18f))
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(v.label, fontSize = 14.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium, color = if (selected) Bamboo.Emerald else Bamboo.Ink)
    }
}

@Composable
private fun SettingsSample(startOpen: Part? = null, startSearch: String? = null) {
    SettingsContent(
        HomeSettings.State(HomeSettings.DayView.ARC, true, HomeSettings.Sound.WIND),
        birdName = "Wood pigeon and birds", everyMorning = false, night = NightTimes("10:30 PM", "6:30 AM"), voiceLang = "English",
        onView = {}, onSoundOn = {}, onSound = {}, look = com.riziuzi.bamboo.ui.AppLook.Mode.TIME, onLook = {}, menu = {},
        alarm = { AlarmSoundsCard(com.riziuzi.bamboo.sleep.AlarmSounds.DEFAULT, null, { _, _ -> }, { _, _ -> }, {}) },
        startOpen = startOpen, startSearch = startSearch,
    )
}

@Preview(widthDp = 400, heightDp = 800)
@Composable
private fun SettingsContentPreview() = SettingsSample()

@Preview(widthDp = 400, heightDp = 900)
@Composable
private fun SettingsDayOpenPreview() = SettingsSample(startOpen = Part.DAY)

@Preview(widthDp = 400, heightDp = 900)
@Composable
private fun SettingsMorningOpenPreview() = SettingsSample(startOpen = Part.MORNING)

@Preview(widthDp = 400, heightDp = 500)
@Composable
private fun SettingsSearchPreview() = SettingsSample(startSearch = "sou")

@Preview(widthDp = 400, heightDp = 260)
@Composable
private fun PartCardPreview() {
    Box(Modifier.background(Bamboo.Paper).padding(16.dp)) {
        PartCard(Part.NIGHT, "bed 10:30 PM · wake 6:30 AM", open = true, onToggle = {}) {
            SettingRow(Icons.Rounded.Bedtime, "Night sleep", "10:30 PM – 6:30 AM", Part.NIGHT.tone) {}
        }
    }
}

@Preview(widthDp = 400, heightDp = 60)
@Composable
private fun LookRowPreview() {
    Box(Modifier.background(Bamboo.Card)) { LookRow(com.riziuzi.bamboo.ui.AppLook.Mode.TIME) {} }
}

@androidx.compose.ui.tooling.preview.Preview(widthDp = 360)
@Composable
private fun BackdropRowPreview() {
    Box(Modifier.background(Bamboo.Card)) { BackdropRow(com.riziuzi.bamboo.ui.Backdrop.Kind.WOVEN) {} }
}

@Preview(widthDp = 400, heightDp = 60)
@Composable
private fun PushupsRowPreview() {
    Box(Modifier.background(Bamboo.Card).padding(horizontal = 12.dp)) { PushupsRow(10) {} }
}

@Preview(widthDp = 120, heightDp = 104)
@Composable
private fun NumberDrumHeldPreview() {
    Box(Modifier.background(Bamboo.Card).padding(horizontal = 12.dp, vertical = 30.dp)) { NumberDrum(24, 0..100, Part.MORNING.tone, {}, held = true) }
}

@Preview(widthDp = 400, heightDp = 60)
@Composable
private fun OverOthersRowPreview() {
    Box(Modifier.background(Bamboo.Card).padding(horizontal = 12.dp)) { OverOthersRow {} }
}

@Preview(widthDp = 400, heightDp = 230)
@Composable
private fun AlarmAliveRowPreview() {
    Box(Modifier.background(Bamboo.Card).padding(horizontal = 12.dp)) { AlarmAliveRow(batteryFree = false, stopped = true, onBattery = {}, onAppInfo = {}) }
}

@Preview(widthDp = 400, heightDp = 60)
@Composable
private fun MorningPhotoRowPreview() {
    Box(Modifier.background(Bamboo.Card).padding(horizontal = 12.dp)) { MorningPhotoRow(true) {} }
}

@Preview(widthDp = 180, heightDp = 210)
@Composable
private fun ViewCardPreview() {
    ViewCard(HomeSettings.DayView.RING, selected = true) {}
}

@Preview(widthDp = 260, heightDp = 40)
@Composable
private fun LabelPreview() {
    Label("Focus sound")
}
