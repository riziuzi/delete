package com.riziuzi.bamboo.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Landscape
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

enum class Tab(val label: String, val icon: ImageVector) {
    GROVE("Grove", Icons.Rounded.Spa),
    MOUNTAIN("Mountain", Icons.Rounded.Landscape),
    STATS("Stats", Icons.Rounded.BarChart),
    WORLD("World", Icons.Rounded.Public),
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent { BambooTheme { BambooRoot() } }
    }
}

@Composable
fun BambooRoot() {
    var tab by rememberSaveable { mutableStateOf(Tab.GROVE) }
    var running by rememberSaveable { mutableStateOf(false) }
    var night by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().background(Bamboo.IdleBottom)) {
        Box(Modifier.weight(1f)) {
            Crossfade(targetState = if (running) Tab.GROVE else tab, animationSpec = tween(220), label = "tab") { t ->
                when (t) {
                    Tab.GROVE -> GroveScreen(onRunningChange = { running = it }, onNightChange = { night = it })
                    Tab.MOUNTAIN -> MountainScreen()
                    Tab.STATS -> StatsScreen()
                    Tab.WORLD -> WorldScreen()
                }
            }
        }
        // The bar steps aside while a block runs, so the focus screen stays calm (Ch 17, chrome fade-out).
        AnimatedVisibility(
            !running,
            enter = fadeIn(tween(200)) + slideInVertically(tween(260)) { it },
            exit = fadeOut(tween(200)) + slideOutVertically(tween(200)) { it },
        ) {
            BottomBar(tab, onGreen = tab == Tab.GROVE, night = night && tab == Tab.GROVE) { tab = it }
        }
    }
}

@Composable
private fun BottomBar(selected: Tab, onGreen: Boolean, night: Boolean, onSelect: (Tab) -> Unit) {
    val bg by androidx.compose.animation.animateColorAsState(
        when { night -> Bamboo.NightBottom; onGreen -> Bamboo.IdleBottom; else -> Bamboo.Card }, tween(400), label = "bar",
    )
    Row(
        Modifier.fillMaxWidth().background(bg).navigationBarsPadding().height(64.dp).testTag("bottom-bar"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Tab.entries.forEach { t ->
            val on = t == selected
            val tint = when {
                onGreen && on -> Color.White
                onGreen -> Color.White.copy(alpha = 0.6f)
                on -> Bamboo.Emerald
                else -> Bamboo.InkSoft
            }
            Column(
                Modifier.weight(1f).clickable(
                    interactionSource = MutableInteractionSource(), indication = null,
                ) { onSelect(t) }.padding(vertical = 6.dp).testTag("tab-${t.name.lowercase()}"),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(t.icon, contentDescription = t.label, tint = tint, modifier = Modifier.size(24.dp))
                Spacer(Modifier.height(2.dp))
                Text(t.label, style = MaterialTheme.typography.labelMedium, color = tint)
            }
        }
    }
}
