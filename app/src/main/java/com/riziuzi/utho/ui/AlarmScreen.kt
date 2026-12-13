package com.riziuzi.utho.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.riziuzi.utho.alarm.AlarmScheduler
import kotlinx.coroutines.launch
import com.riziuzi.utho.core.Level
import com.riziuzi.utho.data.Prefs

@Composable
fun AlarmScreen(nav: Nav) {
    val ctx = LocalContext.current
    val tick = rememberTick()
    val prefs = remember { Prefs(ctx) }
    val enabled = remember(tick) { prefs.alarmEnabled }
    val hour = remember(tick) { prefs.alarmHour }
    val minute = remember(tick) { prefs.alarmMinute }
    val days = remember(tick) { prefs.alarmDays }
    val exercise = remember(tick) { prefs.exercise }
    val target = remember(tick) { prefs.alarmTarget }
    val level = remember(tick) { prefs.level }
    val awake = remember(tick) { prefs.awakeCheck }
    var showTime by remember { mutableStateOf(false) }

    fun reschedule() = AlarmScheduler.scheduleWake(ctx)
    val ask = rememberAsk()

    val c = LocalUtho.current
    val next = remember(tick) { AlarmScheduler.nextWakeMs(ctx) }
    ScreenScaffold(
        title = tr("Morning alarm", "Subah ka alarm"),
        onBack = { nav.back() },
        actions = {
            Box(
                Modifier.toggleable(enabled, role = Role.Switch) {
                    prefs.alarmEnabled = it
                    reschedule()
                    if (it) ask(listOf(Need.RUNTIME, Need.FULL_SCREEN, Need.OVERLAY))
                }.semantics { contentDescription = "alarmSwitch" },
            ) { USwitch(enabled) }
        },
        bottom = {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 24.dp, top = 8.dp)) {
                BigButton(tr("Save", "Save"), { nav.back() }, Modifier.testTag("alarmSave"))
            }
        },
    ) {
        // Time, days and when it rings next.
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(c.surf).border(1.dp, c.line, RoundedCornerShape(18.dp))
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            val is24 = android.text.format.DateFormat.is24HourFormat(ctx)
            Row(Modifier.clickable { showTime = true }.testTag("alarmTime"), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val h12 = if (is24) hour else ((hour + 11) % 12 + 1)
                Text("%d:%02d".format(h12, minute), fontSize = 56.sp, lineHeight = 60.sp, fontWeight = FontWeight.Bold, color = c.ink)
                if (!is24) Text(if (hour < 12) "AM" else "PM", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = c.ink, modifier = Modifier.padding(bottom = 8.dp))
                Text(tr("Change", "Badlein"), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = c.atext, modifier = Modifier.padding(bottom = 10.dp))
            }
            val names = listOf("M", "T", "W", "T", "F", "S", "S")
            val full = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                names.forEachIndexed { i, n ->
                    val on = days and (1 shl i) != 0
                    Box(
                        Modifier.size(40.dp).clip(CircleShape)
                            .background(if (on) c.afill else c.surf)
                            .then(if (on) Modifier else Modifier.border(1.dp, c.out, CircleShape))
                            .toggleable(on, role = Role.Checkbox) {
                                prefs.alarmDays = days xor (1 shl i)
                                reschedule()
                            }
                            .semantics { contentDescription = full[i] },
                        contentAlignment = Alignment.Center,
                    ) { Text(n, fontSize = 14.sp, color = if (on) Color.White else c.muted, fontWeight = FontWeight.Bold) }
                }
            }
            val offDays = full.indices.filter { days and (1 shl it) == 0 }
            val ringsIn = next?.let {
                val m = ((it - System.currentTimeMillis()) / 60_000).coerceAtLeast(0)
                tr("Rings in ${m / 60} h ${m % 60} m", "${m / 60} h ${m % 60} m mein bajega")
            }
            Text(
                when {
                    !enabled -> tr("The alarm is off", "Alarm off hai")
                    days == 0 -> (ringsIn ?: "") + tr(" · once", " · ek baar")
                    offDays.isEmpty() -> (ringsIn ?: "") + tr(" · every day", " · har din")
                    else -> (ringsIn ?: "") + tr(" · not on ", " · ") + offDays.joinToString(", ") { full[it] } + tr("", " ko nahi")
                },
                fontSize = 14.sp, color = c.muted,
            )
        }

        UCardLabel(tr("To stop it, do", "Band karne ke liye karein"))
        Segmented(
            com.riziuzi.utho.core.Exercise.entries.map { it to exerciseShort(it) }, exercise,
            { e ->
                prefs.exercise = e
                prefs.alarmTarget = if (e.isHold) 60 else 40
            },
            Modifier.fillMaxWidth(), height = 48.dp, fontSize = 14,
        )
        Row(
            Modifier.fillMaxWidth().height(64.dp).clip(RoundedCornerShape(16.dp)).background(c.surf).border(1.dp, c.line, RoundedCornerShape(16.dp))
                .padding(start = 18.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(if (exercise.isHold) tr("Seconds", "Second") else tr("How many", "Kitne"), fontSize = 16.sp, color = c.ink, modifier = Modifier.weight(1f))
            val step = if (exercise.isHold) 15 else 5
            Stepper(
                "$target",
                { prefs.alarmTarget = (target - step).coerceAtLeast(step) },
                { prefs.alarmTarget = (target + step).coerceAtMost(if (exercise.isHold) 600 else 200) },
            )
        }
        if (!exercise.isHold) {
            UCardLabel(tr("How deep each rep", "Har rep kitna gehra"))
            Segmented(
                listOf(Level.EASY to tr("Half", "Aadha"), Level.NORMAL to tr("Normal", "Normal"), Level.STRICT to tr("Full", "Poora")),
                level, { prefs.level = it }, Modifier.fillMaxWidth(), height = 48.dp, fontSize = 15,
            )
            Text(
                when (level) {
                    Level.EASY -> tr("Half: a small dip is enough. Good for the first week.", "Aadha: thoda sa jhukna kaafi hai. Pehle hafte ke liye accha.")
                    Level.NORMAL -> tr("Normal: bend to about a right angle. Half is a small dip. Full means all the way down.", "Normal: lagbhag 90 degree tak jhukein. Aadha matlab thoda, Poora matlab poora neeche.")
                    Level.STRICT -> tr("Full: all the way down every time. Only full reps count.", "Poora: har baar poora neeche. Sirf poore rep ginenge.")
                },
                fontSize = 14.sp, lineHeight = 21.sp, color = c.body, modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
        UGroup {
            USwitchRow(
                tr("“Still awake?” check", "“Jaag rahe ho?” check"),
                tr("Asks again 5 minutes after, rings unless you tap", "5 minute baad poochhega, tap nahi kiya to phir bajega"),
                awake, first = true, minHeight = 60.dp,
            ) { prefs.awakeCheck = it }
        }
        UCardLabel(tr("Advanced", "Advanced"))
        UCard { AlarmAdvanced() }
        SecondButton(tr("Try it now", "Abhi try karein"), {
            ctx.startActivity(WorkoutActivity.workoutIntent(ctx, exercise, target, level, record = false))
        }, Modifier.testTag("tryNow"), icon = UIcons.camera, height = 52.dp)
    }

    if (showTime) {
        TimeDialog(hour, minute, { showTime = false }) { h, m ->
            prefs.alarmHour = h
            prefs.alarmMinute = m
            if (!prefs.alarmEnabled) prefs.alarmEnabled = true
            reschedule()
            showTime = false
        }
    }
}

/** Beep with each rep, and the emergency stop (hold to stop when the camera can't see you). */
@Composable
private fun AlarmAdvanced() {
    val ctx = LocalContext.current
    val prefs = remember { Prefs(ctx) }
    val tick = rememberTick()
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var beep by remember { androidx.compose.runtime.mutableFloatStateOf(prefs.beepVolume.toFloat()) }
    val emergency = remember(tick) { prefs.emergencySec }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
        Text(tr("Beep with each rep", "Har rep par beep"), fontSize = 16.sp, modifier = Modifier.weight(1f))
        Muted(if (beep < 1f) tr("Off", "Off") else "${beep.toInt()}%")
    }
    androidx.compose.material3.Slider(
        value = beep, onValueChange = { beep = it }, valueRange = 0f..100f,
        onValueChangeFinished = {
            prefs.beepVolume = beep.toInt()
            scope.launch {
                val b = com.riziuzi.utho.alarm.Beeper(beep.toInt())
                b.beep()
                kotlinx.coroutines.delay(400)
                b.release()
            }
        },
    )
    Divider()
    Text(tr("Emergency stop: hold for", "Emergency stop: itni der dabayein"), fontSize = 16.sp, modifier = Modifier.padding(top = 6.dp))
    Segmented(listOf(10 to "10 s", 20 to "20 s", 30 to "30 s", 60 to "60 s"), emergency, { prefs.emergencySec = it }, Modifier.fillMaxWidth().padding(bottom = 10.dp))
}
