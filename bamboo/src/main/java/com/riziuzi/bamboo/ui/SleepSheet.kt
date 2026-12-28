package com.riziuzi.bamboo.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.riziuzi.bamboo.core.Rules
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** A sleep plan: night sleep until a wake-up time, or a short nap. */
data class SleepPlan(val nap: Boolean, val wakeMinuteOfDay: Int, val napMinutes: Int) {
    /** The next wake-up moment for this plan, at least 30 minutes from [now]. */
    fun wakeAt(now: Long, zone: ZoneId = ZoneId.systemDefault()): Long {
        if (nap) return now + napMinutes * 60_000L
        val t = Instant.ofEpochMilli(now).atZone(zone)
        var wake = t.toLocalDate().atStartOfDay(zone).plusMinutes(wakeMinuteOfDay.toLong())
        while (wake.toInstant().toEpochMilli() < now + 30 * 60_000L) wake = wake.plusDays(1)
        return wake.toInstant().toEpochMilli()
    }
}

private val timeFmt = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)
private val shortFmt = DateTimeFormatter.ofPattern("h:mm", Locale.ENGLISH)

fun minuteOfDayLabel(m: Int): String = java.time.LocalTime.of((m / 60) % 24, m % 60).format(timeFmt).lowercase()

fun clockTime(utc: Long): String = Instant.ofEpochMilli(utc).atZone(ZoneId.systemDefault()).format(timeFmt).lowercase()

/** "7 h 45 min" between now and [utc]. */
fun untilLabel(now: Long, utc: Long): String = lengthLabel(((utc - now) / 60_000L).toInt().coerceAtLeast(0))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SleepSheet(initial: SleepPlan, onDismiss: () -> Unit, onStart: (SleepPlan) -> Unit) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var started by remember { mutableStateOf(false) }
    var nap by remember { mutableStateOf(initial.nap) }
    var wakeMinute by remember { mutableIntStateOf(initial.wakeMinuteOfDay) }
    var napMinutes by remember { mutableIntStateOf(initial.napMinutes) }
    val now = remember { System.currentTimeMillis() }
    val plan = SleepPlan(nap, wakeMinute, napMinutes)
    val wakeAt = plan.wakeAt(now)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = state,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = Bamboo.Card,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp).navigationBarsPadding().testTag("sleep-sheet"),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Segmented(listOf("Night sleep", "Nap"), if (nap) 1 else 0) { nap = it == 1 }
            Spacer(Modifier.height(16.dp))
            Text(
                if (nap) lengthLabel(napMinutes) else clockTime(wakeAt),
                style = TabularDigits.copy(fontSize = 34.sp, fontWeight = FontWeight.Light),
                color = Bamboo.Ink,
                modifier = Modifier.testTag("sleep-readout"),
            )
            Text(
                if (nap) "Wake at ${clockTime(wakeAt)} with ${com.riziuzi.bamboo.sleep.pushupsLabel(com.riziuzi.bamboo.sleep.wakePushups())}"
                else "${untilLabel(now, wakeAt)} from now · wake with ${com.riziuzi.bamboo.sleep.pushupsLabel(com.riziuzi.bamboo.sleep.wakePushups())}",
                style = MaterialTheme.typography.bodyMedium, color = Bamboo.InkSoft,
            )
            Spacer(Modifier.height(18.dp))
            if (nap) {
                StepRuler((15..120 step 15).toList(), napMinutes, { lengthLabel(it).replace(" min", "m").replace(" h", "h") }, { napMinutes = it }, minorTicks = 0)
            } else {
                // Wake-up times in quarter hours, labelled like a clock.
                val times = (0 until 24 * 60 step 15).toList()
                StepRuler(times, wakeMinute, { m -> java.time.LocalTime.of(m / 60, m % 60).format(shortFmt) + if (m < 720) "a" else "p" }, { wakeMinute = it }, minorTicks = 0)
            }
            Spacer(Modifier.height(10.dp))
            Text(
                "First ${Rules.WIND_DOWN_MINUTES} minutes are for winding down. Then keep the phone face-down; " +
                    "Bamboo stays silent unless it is picked up.",
                style = MaterialTheme.typography.bodyMedium, color = Bamboo.InkSoft,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            Spacer(Modifier.height(18.dp))
            Button(
                onClick = {
                    if (started) return@Button
                    started = true
                    onStart(plan)
                    scope.launch { state.hide() }.invokeOnCompletion { onDismiss() }
                },
                modifier = Modifier.fillMaxWidth(0.7f).height(50.dp).testTag("sleep-start"),
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(containerColor = Bamboo.NightBottom, contentColor = Color.White),
            ) {
                Text(if (nap) "Start nap" else "Start sleep", style = MaterialTheme.typography.labelLarge)
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

/** Two or more choices in a soft rounded track (handbook Ch 17: calm, no harsh edges). */
@Composable
fun Segmented(options: List<String>, selected: Int, light: Boolean = true, onSelect: (Int) -> Unit) {
    val track = if (light) Bamboo.Mint else Color.White.copy(alpha = 0.14f)
    Row(Modifier.clip(RoundedCornerShape(50)).background(track).padding(4.dp)) {
        options.forEachIndexed { i, label ->
            val on = i == selected
            val bg = when {
                on && light -> Bamboo.Card
                on -> Color.White.copy(alpha = 0.92f)
                else -> Color.Transparent
            }
            val fg = when {
                on -> if (light) Bamboo.Ink else Bamboo.IdleBottom
                light -> Bamboo.InkSoft
                else -> Color.White.copy(alpha = 0.85f)
            }
            Box(
                Modifier.clip(RoundedCornerShape(50)).background(bg).clickable { onSelect(i) }
                    .padding(horizontal = 18.dp, vertical = 8.dp).testTag("seg-${label.lowercase().replace(' ', '-')}"),
                contentAlignment = Alignment.Center,
            ) {
                Text(label, color = fg, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
