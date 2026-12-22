package com.riziuzi.bamboo.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FlutterDash
import androidx.compose.material.icons.rounded.Grass
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.riziuzi.bamboo.sleep.AlarmPreview
import com.riziuzi.bamboo.sleep.AlarmSounds
import com.riziuzi.bamboo.ui.Bamboo

/** One list of the picker: its symbol, and its sounds as (key, name). */
private data class Layer(val id: String, val icon: ImageVector, val sounds: List<Pair<String, String>>)

private val layers = listOf(
    Layer("bird", Icons.Rounded.FlutterDash, AlarmSounds.birds.map { it.key to it.name }),
    Layer("bamboo", Icons.Rounded.Grass, AlarmSounds.bamboos.map { it.key to it.name }),
    Layer("bed", Icons.Rounded.Waves, AlarmSounds.beds.map { it.key to it.name }),
)

/** The wake-up's sounds in Settings (round 6): birds, bamboos and the sound under them; ▶ to listen, ★ to choose. */
@Composable
fun AlarmSoundsSection() {
    val ctx = LocalContext.current
    val s = remember { AlarmSounds.state(ctx) }.collectAsState().value ?: AlarmSounds.now(ctx)
    val playing by AlarmPreview.playing.collectAsState()
    DisposableEffect(Unit) { onDispose { AlarmPreview.stop() } }
    AlarmSoundsCard(
        s, playing,
        onPlay = { layer, key ->
            when (layer) {
                "bird" -> AlarmPreview.loop(ctx, AlarmSounds.bird(key))
                "bed" -> AlarmPreview.loop(ctx, AlarmSounds.bed(key))
                else -> AlarmPreview.bamboo(ctx, AlarmSounds.bamboo(key))
            }
        },
        onStar = { layer, key ->
            AlarmSounds.set(ctx) {
                when (layer) {
                    "bird" -> it.copy(bird = key)
                    "bed" -> it.copy(bed = key)
                    else -> it.copy(bamboo = key)
                }
            }
        },
        onEveryMorning = { on -> AlarmSounds.set(ctx) { it.copy(everyMorning = on) } },
    )
}

@Composable
internal fun AlarmSoundsCard(
    s: AlarmSounds.State,
    playing: String?,
    onPlay: (layer: String, key: String) -> Unit,
    onStar: (layer: String, key: String) -> Unit,
    onEveryMorning: (Boolean) -> Unit,
    startOpen: String? = null,
) {
    var open by rememberSaveable { mutableStateOf(startOpen) }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Bamboo.Card).testTag("alarm-sounds")) {
        layers.forEach { layer ->
            val starred = when (layer.id) { "bird" -> s.bird; "bed" -> s.bed; else -> s.bamboo }
            val name = layer.sounds.firstOrNull { it.first == starred }?.second ?: ""
            val isOpen = open == layer.id
            Row(
                Modifier.fillMaxWidth().clickable { open = if (isOpen) null else layer.id }
                    .padding(start = 16.dp, end = 10.dp, top = 8.dp, bottom = 8.dp).testTag("alarm-${layer.id}"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(layer.icon, contentDescription = null, tint = Bamboo.Emerald, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(14.dp))
                Text(name, fontSize = 15.sp, color = Bamboo.Ink, maxLines = 1, modifier = Modifier.weight(1f))
                PlayButton(playing == starred) { onPlay(layer.id, starred) }
                Icon(if (isOpen) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, contentDescription = null, tint = Bamboo.InkSoft, modifier = Modifier.padding(start = 4.dp).size(22.dp))
            }
            AnimatedVisibility(isOpen, enter = expandVertically(), exit = shrinkVertically()) {
                Column(Modifier.padding(start = 30.dp, bottom = 6.dp)) {
                    layer.sounds.forEach { (key, label) ->
                        Row(
                            Modifier.fillMaxWidth().clickable { onStar(layer.id, key) }.padding(start = 6.dp, end = 10.dp, top = 2.dp, bottom = 2.dp)
                                .testTag("alarm-${layer.id}-$key"),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            PlayButton(playing == key) { onPlay(layer.id, key) }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                label, fontSize = 14.sp, maxLines = 1, modifier = Modifier.weight(1f),
                                color = if (key == starred) Bamboo.Emerald else Bamboo.Ink,
                                fontWeight = if (key == starred) FontWeight.SemiBold else FontWeight.Normal,
                            )
                            Icon(
                                if (key == starred) Icons.Rounded.Star else Icons.Rounded.StarBorder, contentDescription = null,
                                tint = if (key == starred) Color(0xFFF2B43C) else Bamboo.Track, modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }
            }
        }
        // A different one of each every morning (from the ones listed), or always the starred ones.
        Row(
            Modifier.fillMaxWidth().clickable { onEveryMorning(!s.everyMorning) }.padding(start = 16.dp, end = 14.dp, top = 4.dp, bottom = 8.dp)
                .testTag("alarm-every-morning"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("A different one each morning", fontSize = 14.sp, color = Bamboo.InkSoft, modifier = Modifier.weight(1f))
            Switch(s.everyMorning, onCheckedChange = onEveryMorning, colors = SwitchDefaults.colors(checkedTrackColor = Bamboo.Emerald, checkedThumbColor = Color.White))
        }
    }
}

/** ▶ to listen; ■ while it plays. */
@Composable
private fun PlayButton(playing: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(40.dp).clip(CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(30.dp).clip(CircleShape).background(if (playing) Bamboo.Emerald else Bamboo.Emerald.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (playing) Icons.Rounded.Stop else Icons.Rounded.PlayArrow, contentDescription = if (playing) "Stop" else "Listen",
                tint = if (playing) Color.White else Bamboo.Emerald, modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Preview(widthDp = 380, heightDp = 640)
@Composable
private fun AlarmSoundsCardPreview() {
    Box(Modifier.background(Bamboo.Paper).padding(16.dp)) {
        AlarmSoundsCard(AlarmSounds.DEFAULT, playing = "koel", onPlay = { _, _ -> }, onStar = { _, _ -> }, onEveryMorning = {}, startOpen = "bird")
    }
}

@Preview(widthDp = 380, heightDp = 260)
@Composable
private fun AlarmSoundsCardClosedPreview() {
    Box(Modifier.background(Bamboo.Paper).padding(16.dp)) {
        AlarmSoundsCard(AlarmSounds.DEFAULT.copy(everyMorning = true), playing = null, onPlay = { _, _ -> }, onStar = { _, _ -> }, onEveryMorning = {})
    }
}

@Preview(widthDp = 60, heightDp = 60)
@Composable
private fun PlayButtonPreview() {
    Row { PlayButton(false) {}; PlayButton(true) {} }
}
