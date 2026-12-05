package com.riziuzi.utho.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.isSystemInDarkTheme
import com.riziuzi.utho.data.Prefs

/** You › Look: light or dark, and one of five accent colours. Changes apply at once. */
@Composable
fun LookScreen(nav: Nav) {
    val ctx = LocalContext.current
    val tick = rememberTick()
    val prefs = remember { Prefs(ctx) }
    val theme = remember(tick) { prefs.theme }
    val accent = remember(tick) { prefs.accent }
    val dark = when (theme) { "dark" -> true; "light" -> false; else -> isSystemInDarkTheme() }

    val c = LocalUtho.current
    ScreenScaffold(title = tr("Look", "Look"), onBack = { nav.back() }) {
        UCardLabel(tr("Theme", "Theme"))
        Segmented(
            listOf("light" to tr("Light", "Light"), "dark" to tr("Dark", "Dark"), "system" to tr("Like the phone", "Phone jaisa")),
            theme, { prefs.theme = it }, Modifier.fillMaxWidth().testTag("themeSetting"),
        )
        Text(
            tr("Dark is easier on the eyes at night and saves battery on most phone screens.", "Dark raat mein aankhon ke liye aasaan hai aur zyaadatar phone screen par battery bachata hai."),
            fontSize = 14.sp, lineHeight = 20.sp, color = c.muted, modifier = Modifier.padding(horizontal = 4.dp),
        )

        UCardLabel(tr("Accent colour", "Accent rang"))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Accents.all.forEach { a ->
                val on = a.key == accent
                val fill = Palettes.of(dark, a.key).afill
                val name = tr(a.en, a.hi)
                Column(
                    Modifier.weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(role = Role.RadioButton) { prefs.accent = a.key }
                        .semantics { contentDescription = name; selected = on }
                        .padding(vertical = 6.dp)
                        .testTag("accent-${a.key}"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        Modifier.size(58.dp)
                            .then(if (on) Modifier.border(2.dp, c.ink, CircleShape) else Modifier)
                            .padding(5.dp)
                            .clip(CircleShape)
                            .background(fill),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (on) Icon(UIcons.check, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
                    }
                    Text(name, fontSize = 13.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, color = if (on) c.ink else c.muted)
                }
            }
        }

        UCardLabel(tr("Preview", "Preview"))
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(c.afill).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(tr("Today", "Aaj"), fontSize = 14.sp, color = c.aonm)
            Text(tr("2 h 10 m of 6 h", "6 h mein se 2 h 10 m"), fontSize = 26.sp, lineHeight = 30.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Bar(0.36f, color = Color.White, track = Color.White.copy(alpha = 0.25f))
            Row(
                Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(24.dp)).background(c.surf),
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(UIcons.play, contentDescription = null, tint = c.atext, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(tr("Start studying", "Padhai shuru karein"), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = c.atext)
            }
        }
        CardBox(padding = 14.dp) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                UChip("Polity", true, {})
                UChip("Economy", false, {})
                Row(
                    Modifier.height(36.dp).clip(RoundedCornerShape(18.dp)).background(c.afill).padding(start = 8.dp, end = 12.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(UIcons.sun, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                    Text("1:18", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
            }
            var sw by remember { mutableStateOf(true) }
            Row(Modifier.toggleable(sw, role = Role.Switch) { sw = it }, verticalAlignment = Alignment.CenterVertically) {
                Text(tr("A switch that is on", "Chalu switch"), fontSize = 15.sp, color = c.ink, modifier = Modifier.weight(1f))
                USwitch(sw)
            }
            Text(tr("See what was counted ›", "Dekhein kya count hua ›"), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = c.atext)
        }
        Text(
            tr("Amber and green keep their meaning in every colour: amber needs a look, green is done.",
               "Har rang mein amber aur green ka matlab wahi rehta hai: amber par dhyaan dein, green ho gaya."),
            fontSize = 13.sp, lineHeight = 19.sp, color = c.muted, modifier = Modifier.padding(start = 4.dp, end = 4.dp, bottom = 24.dp),
        )
    }
}
