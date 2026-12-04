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

    ScreenScaffold(title = tr("Look", "Look"), onBack = { nav.back() }) {
        SectionLabel(tr("Theme", "Theme"))
        Segmented(
            listOf("light" to tr("Light", "Light"), "dark" to tr("Dark", "Dark"), "system" to tr("Like the phone", "Phone jaisa")),
            theme, { prefs.theme = it }, Modifier.fillMaxWidth().testTag("themeSetting"),
        )
        Muted(tr("Dark is easier on the eyes at night and saves battery on most phone screens.", "Dark raat mein aankhon ke liye aasaan hai aur zyaadatar phone screen par battery bachata hai."))

        SectionLabel(tr("Accent colour", "Accent rang"))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Accents.all.forEach { a ->
                val on = a.key == accent
                val fill = if (dark) a.dark else a.light
                val name = tr(a.en, a.hi)
                Column(
                    Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(role = Role.RadioButton) { prefs.accent = a.key }
                        .semantics { contentDescription = name; selected = on }
                        .padding(horizontal = 4.dp, vertical = 6.dp)
                        .testTag("accent-${a.key}"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        Modifier
                            .size(56.dp)
                            .then(if (on) Modifier.border(3.dp, MaterialTheme.colorScheme.onBackground, CircleShape) else Modifier)
                            .padding(if (on) 5.dp else 4.dp)
                            .clip(CircleShape)
                            .background(fill),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (on) Icon(Icons.Filled.Check, contentDescription = null, tint = if (dark) a.onDark else androidx.compose.ui.graphics.Color.White)
                    }
                    Text(name, fontSize = 13.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
                        color = if (on) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        SectionLabel(tr("Preview", "Preview"))
        CardBox(color = MaterialTheme.colorScheme.primaryContainer) {
            Text(tr("Study time today", "Aaj ki padhai"), color = MaterialTheme.colorScheme.onPrimaryContainer, fontWeight = FontWeight.SemiBold)
            LinearProgressIndicator(progress = { 0.36f }, modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)))
            Button(onClick = {}, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp), shape = RoundedCornerShape(16.dp)) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null)
                Text(" " + tr("Start studying", "Padhai shuru karein"), fontWeight = FontWeight.SemiBold)
            }
        }
        CardBox {
            var sw by remember { mutableStateOf(true) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = true, onClick = {}, label = { Text("Polity") })
                FilterChip(selected = false, onClick = {}, label = { Text("Economy") })
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tr("A switch that is on", "Chalu switch"), Modifier.weight(1f))
                Switch(checked = sw, onCheckedChange = { sw = it })
            }
            Text(tr("Links and highlights look like this", "Links aur highlights aise dikhte hain"), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
        }
        Muted(
            tr("Amber and green keep their meaning in every colour: amber needs a look, green is done.",
               "Har rang mein amber aur green ka matlab wahi rehta hai: amber par dhyaan dein, green ho gaya."),
            Modifier.padding(bottom = 24.dp),
        )
    }
}
