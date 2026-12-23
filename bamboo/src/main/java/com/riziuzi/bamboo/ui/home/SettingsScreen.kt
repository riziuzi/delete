package com.riziuzi.bamboo.ui.home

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
        menu = { MenuButton(tint = Bamboo.Ink) },
        onGo = goTo,
        pushups = com.riziuzi.bamboo.sleep.wakePushups(),
        onPushups = { com.riziuzi.bamboo.sleep.WakePushups.set(ctx, it) },
        // Round 14 (your note): a sound being tried stops when the Day card closes (or the focus sound is switched off).
        onDayClosed = { Ambience.endTaste() },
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
    Find("Focus sound", "focus sound rain wind music ambience", part = Part.DAY),
    Find("Voice", "voice mic microphone language hindi english listen commands mic sound", tab = com.riziuzi.bamboo.ui.Tab.VOICE),
    Find("Check-ins", "check in checkin 30 minutes half hour", part = Part.DAY),
    Find("Night sleep", "night sleep bed bedtime wake schedule", part = Part.NIGHT),
    Find("Night check", "night check unanswered half hours", tab = com.riziuzi.bamboo.ui.Tab.NIGHT_CHECK),
    Find("Home", "home lantern arc saturn ring day view", app = true),
    Find("Look", "look night day dark light mode theme black", app = true),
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
    Column(Modifier.fillMaxSize().background(Bamboo.Paper).statusBarsPadding().navigationBarsPadding().testTag("settings")) {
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
                summary = listOfNotNull(night?.wake, if (everyMorning) "a new bird each morning" else birdName, "$pushups push-ups").joinToString(" · "),
                open = open == Part.MORNING, onToggle = { toggle(Part.MORNING) },
            ) {
                alarm()
                Spacer(Modifier.height(6.dp))
                PushupsRow(pushups, onPushups)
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
                SettingRow(Icons.Rounded.Checklist, "Night check", "", Part.NIGHT.tone) { onGo(com.riziuzi.bamboo.ui.Tab.NIGHT_CHECK) }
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

/** Round 14 (your note): the push-ups that stop the alarm, set with − and + (1 to 50). */
@Composable
private fun PushupsRow(n: Int, onChange: (Int) -> Unit) {
    val haptic = LocalHapticFeedback.current
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp).testTag("settings-pushups"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.FitnessCenter, contentDescription = null, tint = Part.MORNING.tone, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Text("Push-ups", fontSize = 15.sp, color = Bamboo.Ink, modifier = Modifier.weight(1f))
        @Composable
        fun step(label: String, tag: String, to: Int, enabled: Boolean) {
            Box(
                Modifier.size(36.dp).clip(RoundedCornerShape(18.dp)).background(Part.MORNING.tone.copy(alpha = if (enabled) 0.16f else 0.06f))
                    .clickable(enabled = enabled) { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); onChange(to) }
                    .testTag(tag),
                contentAlignment = Alignment.Center,
            ) {
                Text(label, fontSize = 18.sp, color = if (enabled) Bamboo.Ink else Bamboo.InkSoft.copy(alpha = 0.4f))
            }
        }
        step("−", "pushups-less", n - 1, n > com.riziuzi.bamboo.sleep.WakePushups.MIN)
        Text("$n", fontSize = 16.sp, fontWeight = FontWeight.Medium, color = Bamboo.Ink, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.width(40.dp).testTag("pushups-count"))
        step("+", "pushups-more", n + 1, n < com.riziuzi.bamboo.sleep.WakePushups.MAX)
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

/** A card for one part of the day: its symbol, name and summary; open, its rows below. */
@Composable
private fun PartCard(part: Part, summary: String, open: Boolean, onToggle: () -> Unit, rows: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(if (open) Bamboo.Card else part.tone.copy(alpha = 0.12f))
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

@Preview(widthDp = 400, heightDp = 60)
@Composable
private fun PushupsRowPreview() {
    Box(Modifier.background(Bamboo.Card).padding(horizontal = 12.dp)) { PushupsRow(10) {} }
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
