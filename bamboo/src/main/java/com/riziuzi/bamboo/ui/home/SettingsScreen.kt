package com.riziuzi.bamboo.ui.home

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

/** Settings (B3): the wake-up's sounds, how the home draws the day, the focus sound, and Voice (its own page). */
@Composable
fun SettingsScreen() {
    val ctx = LocalContext.current
    val goTo = com.riziuzi.bamboo.ui.LocalGoTo.current
    val flow = remember { HomeSettings.state(ctx) }
    val s = flow.collectAsState().value ?: HomeSettings.now(ctx)
    SettingsContent(
        s,
        onView = { HomeSettings.setDayView(ctx, it) },
        onSoundOn = { HomeSettings.setSoundOn(ctx, it) },
        onSound = { HomeSettings.setSound(ctx, it) },
        menu = { MenuButton(tint = Bamboo.Ink) },
        onVoice = { goTo(com.riziuzi.bamboo.ui.Tab.VOICE) },
    )
}

@Composable
private fun SettingsContent(
    s: HomeSettings.State,
    onView: (HomeSettings.DayView) -> Unit,
    onSoundOn: (Boolean) -> Unit,
    onSound: (HomeSettings.Sound) -> Unit,
    menu: @Composable () -> Unit,
    onVoice: () -> Unit = {},
    alarm: @Composable () -> Unit = { AlarmSoundsSection() },
) {
    Column(Modifier.fillMaxSize().background(Bamboo.Paper).statusBarsPadding().navigationBarsPadding().testTag("settings")) {
        Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            menu()
            Spacer(Modifier.width(4.dp))
            Text("Settings", style = MaterialTheme.typography.titleLarge, color = Bamboo.Ink)
        }
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Label("Morning · the alarm")
            alarm()
            Spacer(Modifier.height(22.dp))
            Label("Home · how your day is drawn")
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                HomeSettings.DayView.entries.forEach { v ->
                    ViewCard(v, selected = s.dayView == v, Modifier.weight(1f)) { onView(v) }
                }
            }
            Spacer(Modifier.height(22.dp))
            Label("Focus sound")
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Bamboo.Card)) {
                Row(Modifier.fillMaxWidth().clickable { onSoundOn(!s.soundOn) }.padding(horizontal = 16.dp, vertical = 12.dp).testTag("sound-on"), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Play a sound while I focus", fontSize = 15.sp, color = Bamboo.Ink)
                        Text("Also on the focus screen: tap the speaker, long-press to change", fontSize = 12.sp, color = Bamboo.InkSoft)
                    }
                    Switch(s.soundOn, onCheckedChange = onSoundOn, colors = SwitchDefaults.colors(checkedTrackColor = Bamboo.Emerald, checkedThumbColor = Color.White))
                }
                HomeSettings.Sound.entries.forEach { snd ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onSound(snd) }.padding(horizontal = 16.dp, vertical = 14.dp).testTag("sound-${snd.name.lowercase()}"),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(snd.label, fontSize = 15.sp, color = Bamboo.Ink, modifier = Modifier.weight(1f))
                        if (s.sound == snd) Text("✓", color = Bamboo.Emerald, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Spacer(Modifier.height(22.dp))
            Label("Voice")
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Bamboo.Card).clickable(onClick = onVoice)
                    .padding(horizontal = 16.dp, vertical = 14.dp).testTag("settings-voice"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Rounded.Mic, contentDescription = null, tint = Bamboo.Emerald, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text("Voice", fontSize = 15.sp, color = Bamboo.Ink)
                    Text("Language · listening · mic sound · commands", fontSize = 12.sp, color = Bamboo.InkSoft)
                }
                Text("›", fontSize = 22.sp, color = Bamboo.InkSoft)
            }
            Spacer(Modifier.height(30.dp))
        }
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

@Preview(widthDp = 400, heightDp = 800)
@Composable
private fun SettingsContentPreview() {
    SettingsContent(
        HomeSettings.State(HomeSettings.DayView.ARC, false, HomeSettings.Sound.RAIN), {}, {}, {}, menu = {},
        alarm = { AlarmSoundsCard(com.riziuzi.bamboo.sleep.AlarmSounds.DEFAULT, null, { _, _ -> }, { _, _ -> }, {}) },
    )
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
