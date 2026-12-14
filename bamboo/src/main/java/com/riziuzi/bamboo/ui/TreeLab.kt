package com.riziuzi.bamboo.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.riziuzi.bamboo.ui.plants.GrowingPlant
import com.riziuzi.bamboo.ui.plants.PlantSpecies
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val LabAccent = Color(0xFF3FD17A)

/** Tree lab: every built species with a slider, a Grow button and tap-to-shake, for trying out their motion. */
@Composable
fun TreeLabScreen() {
    val scope = rememberCoroutineScope()
    val progress = remember { Animatable(0f) }
    var picked by rememberSaveable { mutableIntStateOf(0) }
    val species = PlantSpecies.of(picked)
    val openMenu = LocalOpenMenu.current
    Column(
        Modifier.fillMaxSize().background(Brush.verticalGradient(PlantSpecies.sky(species)))
            .statusBarsPadding().navigationBarsPadding(),
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = openMenu) { Icon(Icons.Rounded.Menu, contentDescription = "Open menu", tint = Color.White) }
            Text("Tree lab", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PlantSpecies.all.forEachIndexed { i, s ->
                val on = i == picked
                Box(
                    Modifier.clip(RoundedCornerShape(50)).background(if (on) Color.White else Color.White.copy(alpha = 0.14f))
                        .clickable { picked = i }.padding(horizontal = 14.dp, vertical = 8.dp).testTag("species-${s.key}"),
                ) { Text(s.name, color = if (on) Color(0xFF1E2A24) else Color.White, fontSize = 14.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium) }
            }
        }
        GrowingPlant(species, progress.value, Modifier.weight(1f).fillMaxWidth())
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp)) {
            Row(Modifier.fillMaxWidth()) {
                Text("Growth", color = Color(0xFFE2EAE5), fontSize = 15.sp)
                Spacer(Modifier.weight(1f))
                Text("${progress.value.roundToInt()}%", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
            Slider(
                value = progress.value,
                onValueChange = { v -> scope.launch { progress.snapTo(v) } },
                valueRange = 0f..100f,
                colors = SliderDefaults.colors(thumbColor = LabAccent, activeTrackColor = LabAccent, inactiveTrackColor = Color.White.copy(alpha = 0.25f)),
                modifier = Modifier.testTag("tree-slider"),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    onClick = {
                        scope.launch {
                            progress.snapTo(0f)
                            delay(400)
                            progress.animateTo(100f, tween(7000, easing = LinearEasing))
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = LabAccent, contentColor = Color(0xFF0F2A1A)),
                    modifier = Modifier.height(48.dp).testTag("tree-grow"),
                ) { Text("Grow 0 → 100", fontWeight = FontWeight.Bold) }
                OutlinedButton(onClick = { scope.launch { progress.snapTo(0f) } }, modifier = Modifier.height(48.dp)) {
                    Text("Reset", color = Color.White)
                }
            }
            Spacer(Modifier.height(10.dp))
            Text("Tap the plant to shake it.", color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp)
        }
    }
}

@Preview(widthDp = 360, heightDp = 480)
@Composable
private fun GrowingPlantPreview() {
    Box(Modifier.size(360.dp, 480.dp).background(Brush.verticalGradient(PlantSpecies.sky(PlantSpecies.EMERALD_PUFF)))) {
        GrowingPlant(PlantSpecies.EMERALD_PUFF, progress = 80f, modifier = Modifier.fillMaxSize(), settled = true, idleMotion = false)
    }
}

@Preview(widthDp = 360, heightDp = 720)
@Composable
private fun TreeLabScreenPreview() {
    TreeLabScreen()
}
