package com.riziuzi.bamboo.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.riziuzi.bamboo.data.BambooDb
import com.riziuzi.bamboo.sandbox.Habits
import com.riziuzi.bamboo.sandbox.Made
import com.riziuzi.bamboo.sandbox.Pattern
import com.riziuzi.bamboo.sandbox.Preset
import com.riziuzi.bamboo.sandbox.Sandbox
import com.riziuzi.bamboo.world.WorldEngine
import kotlinx.coroutines.launch

/** The orange of Test mode: the TEST tag on every screen while the practice copy is in use. */
private val TestOrange = Color(0xFFE8842C)

private fun Context.activity(): Activity? = generateSequence(this) { (it as? ContextWrapper)?.baseContext }.filterIsInstance<Activity>().firstOrNull()

/** The small orange TEST tag shown at the top of every screen while Test mode is on. Tap it to open Test. */
@Composable
fun TestBadge(modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    if (!remember { Sandbox.isOn(ctx) }) return
    val goTo = LocalGoTo.current
    Box(
        modifier.clip(RoundedCornerShape(50)).background(TestOrange).clickable { goTo(Tab.TEST) }
            .padding(horizontal = 10.dp, vertical = 4.dp).testTag("test-badge"),
    ) {
        Text("TEST", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = Color.White)
    }
}

private fun count(n: Int, one: String) = "$n $one${if (n == 1) "" else "s"}"

private fun summary(m: Made, days: Int): String =
    if (m.blocks.isEmpty()) "${count(days, "day")}, phone off"
    else "${count(days, "day")} · ${count(m.sessions.size, "session")} · ${m.coins.sumOf { it.amount }} coins"

/**
 * Test (side panel): a practice copy of the app for trying out the future. Switch it on, choose how the days go
 * with a few sliders, move time forward or add today's sessions and last night's sleep by hand, then look at the
 * Mountain, Habit Analytics and coins. The real data is never changed.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TestScreen() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val on = remember { Sandbox.isOn(ctx) }
    val hasCopy = remember { Sandbox.hasCopy(ctx) }
    val goTo = LocalGoTo.current
    var habits by remember { mutableStateOf(Sandbox.habits(ctx)) }
    var historyDays by rememberSaveable { mutableIntStateOf(30) }
    var wake by rememberSaveable { mutableStateOf(Sandbox.Wake.ON_TIME) }
    var pickUps by rememberSaveable { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }
    // Why a switch could not happen (stays on screen until the next try).
    var problem by remember { mutableStateOf<String?>(null) }
    val view = androidx.compose.ui.platform.LocalView.current
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    var crash by remember { mutableStateOf(com.riziuzi.bamboo.core.CrashLog.read(ctx)) }

    /** Runs [work] and shows its result; big steps ([exclusive]) run one at a time, small additions never wait. */
    fun act(exclusive: Boolean = true, work: suspend () -> String?) {
        if (exclusive && busy) return
        if (exclusive) busy = true
        scope.launch {
            try {
                note = work()
            } catch (e: Exception) {
                note = "That didn't work: ${e.message ?: e.javaClass.simpleName}"
            } finally {
                if (exclusive) busy = false
            }
        }
    }

    fun switchTo(work: suspend () -> Unit) {
        if (busy) return
        busy = true
        problem = null
        scope.launch {
            try {
                val blocked = Sandbox.blockedReason(ctx)
                if (blocked != null) {
                    problem = blocked
                } else {
                    work()
                    // The whole screen is built again on the other database (Android allows this only on the main thread).
                    (ctx.activity() ?: view.context.activity())?.let { a -> a.runOnUiThread { a.recreate() } }
                }
            } catch (e: Exception) {
                problem = "That didn't work: ${e.message ?: e.javaClass.simpleName}"
            } finally {
                busy = false
            }
        }
    }

    fun set(h: Habits) {
        habits = h
        Sandbox.saveHabits(ctx, h)
    }

    Box(Modifier.fillMaxSize()) {
        Page("Test", "test", loaded = true) {
            // If Bamboo closed by itself, why: first on the page, to copy and send.
            crash?.let { text ->
                item(key = "crash") {
                    Card(Modifier.testTag("test-crash")) {
                        Label("LAST TIME BAMBOO CLOSED BY ITSELF")
                        Spacer(Modifier.height(4.dp))
                        Text("Copy this and send it to Claude", style = MaterialTheme.typography.titleMedium, color = Bamboo.Ink)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text.lines().take(9).joinToString("\n"),
                            style = MaterialTheme.typography.bodySmall, color = Bamboo.InkSoft, maxLines = 9,
                        )
                        Spacer(Modifier.height(10.dp))
                        Action("Copy the details", "test-crash-copy", primary = true, enabled = true) {
                            clipboard.setText(androidx.compose.ui.text.AnnotatedString(text))
                            note = "Copied. Paste it in the chat."
                        }
                        Spacer(Modifier.height(8.dp))
                        Action("Clear", "test-crash-clear", primary = false, enabled = true) {
                            com.riziuzi.bamboo.core.CrashLog.clear(ctx)
                            crash = null
                        }
                    }
                }
            }
            item(key = "mode") {
                Card(Modifier.testTag("test-mode")) {
                    Label("TEST MODE")
                    Spacer(Modifier.height(4.dp))
                    Text(
                        if (on) "Test mode is on" else "Test mode is off",
                        style = MaterialTheme.typography.titleMedium, color = Bamboo.Ink, modifier = Modifier.testTag("test-mode-title"),
                    )
                    Text(
                        if (on) "You are using a practice copy. Everything you do here stays here; your real data is safe and unchanged."
                        else "Try out future days in a practice copy, then look at the Mountain, Habit Analytics and coins. Your real data is never changed.",
                        style = MaterialTheme.typography.bodyMedium, color = Bamboo.InkSoft,
                    )
                    Spacer(Modifier.height(12.dp))
                    if (problem != null) {
                        Text(problem!!, style = MaterialTheme.typography.bodyMedium, color = Bamboo.Terracotta, modifier = Modifier.padding(bottom = 10.dp).testTag("test-problem"))
                    }
                    if (on) {
                        Action("Back to my real data", "test-leave", primary = true, enabled = !busy) { switchTo { Sandbox.leave(ctx) } }
                    } else {
                        if (hasCopy) {
                            Action("Continue the test copy", "test-resume", primary = true, enabled = !busy) { switchTo { Sandbox.resume(ctx) } }
                            Spacer(Modifier.height(8.dp))
                        }
                        Action("New test copy: empty mountain", "test-new-empty", primary = !hasCopy, enabled = !busy) { switchTo { Sandbox.startEmpty(ctx) } }
                        Spacer(Modifier.height(8.dp))
                        Action("New test copy: copy of my real data", "test-new-copy", primary = false, enabled = !busy) { switchTo { Sandbox.startFromReal(ctx) } }
                        if (hasCopy) {
                            Spacer(Modifier.height(6.dp))
                            Text("A new test copy replaces the old one.", style = MaterialTheme.typography.bodySmall, color = Bamboo.InkSoft)
                        }
                    }
                }
            }
            // Scenes: the island in any weather or time of day, at a tap. Only the picture changes, so this works
            // with Test mode on or off.
            item(key = "scenes") {
                Card(Modifier.testTag("test-scenes")) {
                    Label("SCENES")
                    Spacer(Modifier.height(4.dp))
                    Text("See the island in any weather", style = MaterialTheme.typography.titleMedium, color = Bamboo.Ink)
                    Text(
                        "Tap one to open the Mountain in it. Only the picture changes; your days stay as they are.",
                        style = MaterialTheme.typography.bodyMedium, color = Bamboo.InkSoft,
                    )
                    Spacer(Modifier.height(10.dp))
                    val current = IslandScenes.current
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Choice("Today's real weather", current == null, "scene-live") {
                            IslandScenes.current = null
                            goTo(Tab.MOUNTAIN)
                        }
                        IslandScene.entries.forEach { s ->
                            Choice(s.label, current == s, s.tag) {
                                IslandScenes.current = s
                                goTo(Tab.MOUNTAIN)
                            }
                        }
                    }
                }
            }
            // Round 14 (your note): Habit Analytics with three months of sample days, to see how progress looks. Nothing
            // is saved; the flask on Habit Analytics turns it off (or on) too.
            item(key = "analytics-sample") {
                Card(Modifier.testTag("test-analytics")) {
                    Label("HABIT ANALYTICS")
                    Spacer(Modifier.height(4.dp))
                    Text("See it with three months of days", style = MaterialTheme.typography.titleMedium, color = Bamboo.Ink)
                    Text(
                        "Sample days that get better month by month. Only the picture changes; your days stay as they are.",
                        style = MaterialTheme.typography.bodyMedium, color = Bamboo.InkSoft,
                    )
                    Spacer(Modifier.height(10.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        val sample = com.riziuzi.bamboo.ui.analytics.AnalyticsSample.on
                        val first = com.riziuzi.bamboo.ui.analytics.AnalyticsSample.firstDay
                        Choice("Sample days", sample && !first, "analytics-sample-on") {
                            com.riziuzi.bamboo.ui.analytics.AnalyticsSample.on = true
                            com.riziuzi.bamboo.ui.analytics.AnalyticsSample.firstDay = false
                            goTo(Tab.STATS)
                        }
                        Choice("First day", first, "analytics-first-day") {
                            com.riziuzi.bamboo.ui.analytics.AnalyticsSample.firstDay = true
                            goTo(Tab.STATS)
                        }
                        Choice("My days", !sample && !first, "analytics-sample-off") {
                            com.riziuzi.bamboo.ui.analytics.AnalyticsSample.on = false
                            com.riziuzi.bamboo.ui.analytics.AnalyticsSample.firstDay = false
                            goTo(Tab.STATS)
                        }
                    }
                }
            }
            if (!on) return@Page

            item(key = "look") {
                val dao = remember { BambooDb.get(ctx).dao() }
                val world = rememberLocal("world") { WorldEngine.flow(ctx) }?.value
                val coins = rememberLocal("coins", eager = true) { dao.coinBalance() }?.value
                val sessions = rememberLocal("sessionCount") { dao.sessionCount() }?.value
                Card(Modifier.testTag("test-look")) {
                    Label("IN THE TEST COPY")
                    Spacer(Modifier.height(4.dp))
                    Text(
                        world?.let { if (it.full) "The mountain is full" else "Day ${it.today + 1} of ${it.capacity}" } ?: " ",
                        style = MaterialTheme.typography.titleMedium, color = Bamboo.Ink, modifier = Modifier.testTag("test-day"),
                    )
                    Text(
                        "${count(sessions ?: 0, "session")} · ${coins ?: 0} coins · ${count(world?.planted ?: 0, "plot")} planted",
                        style = MaterialTheme.typography.bodyMedium, color = Bamboo.InkSoft, modifier = Modifier.testTag("test-totals"),
                    )
                    Spacer(Modifier.height(10.dp))
                    Text("Look at", style = MaterialTheme.typography.labelLarge, color = Bamboo.Ink)
                    Spacer(Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Choice("Grove", false, "look-grove") { goTo(Tab.GROVE) }
                        Choice("Mountain", false, "look-mountain") { goTo(Tab.MOUNTAIN) }
                        Choice("Analytics", false, "look-stats") { goTo(Tab.STATS) }
                        Choice("Coins", false, "look-world") { goTo(Tab.WORLD) }
                    }
                }
            }

            item(key = "habits") {
                Card(Modifier.testTag("test-habits")) {
                    Label("HOW THE DAYS GO")
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "These settings make the days when you move time forward or start over.",
                        style = MaterialTheme.typography.bodyMedium, color = Bamboo.InkSoft,
                    )
                    Spacer(Modifier.height(10.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Preset.entries.forEach { p ->
                            val same = habits.copy(pattern = Pattern.STEADY, phoneOff = false) == p.habits
                            Choice(p.label, same, "preset-${p.name.lowercase()}") { set(p.habits) }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Percent("Wake-up push-ups on time", habits.wakeOnTime, "of days", "slider-wake") { set(habits.copy(wakeOnTime = it)) }
                    Percent("All focus sessions done", habits.focusKept, "of days", "slider-focus") { set(habits.copy(focusKept = it)) }
                    Percent("Phone face down all night", habits.nightKept, "of nights", "slider-night") { set(habits.copy(nightKept = it)) }
                    Percent("Camera-verified sessions", habits.cameraShare, "of sessions", "slider-camera") { set(habits.copy(cameraShare = it)) }
                    Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Focus planned each day", style = MaterialTheme.typography.bodyMedium, color = Bamboo.Ink, modifier = Modifier.weight(1f))
                        val hours = habits.focusSessions / 2.0
                        Text(
                            (if (hours % 1.0 == 0.0) "${hours.toInt()}" else "$hours") + " h",
                            style = MaterialTheme.typography.labelLarge, color = Bamboo.Emerald,
                        )
                    }
                    Slider(
                        value = habits.focusSessions.toFloat(), onValueChange = { set(habits.copy(focusSessions = Math.round(it).coerceIn(1, 8))) },
                        valueRange = 1f..8f, steps = 6, colors = sliderColors(), modifier = Modifier.testTag("slider-hours"),
                    )
                    Spacer(Modifier.height(6.dp))
                    Text("Pattern", style = MaterialTheme.typography.bodyMedium, color = Bamboo.Ink)
                    Spacer(Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Pattern.entries.forEach { p ->
                            Choice(p.label, habits.pattern == p, "pattern-${p.name.lowercase()}") { set(habits.copy(pattern = p)) }
                        }
                    }
                    Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Phone off", style = MaterialTheme.typography.bodyMedium, color = Bamboo.Ink)
                            Text("Nothing is recorded on those days", style = MaterialTheme.typography.bodySmall, color = Bamboo.InkSoft)
                        }
                        Switch(
                            checked = habits.phoneOff, onCheckedChange = { set(habits.copy(phoneOff = it)) },
                            colors = SwitchDefaults.colors(checkedTrackColor = Bamboo.Emerald), modifier = Modifier.testTag("switch-phone-off"),
                        )
                    }
                }
            }

            item(key = "time") {
                Card(Modifier.testTag("test-time")) {
                    Label("MOVE TIME")
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Today becomes the past, and the days in between follow the settings above.",
                        style = MaterialTheme.typography.bodyMedium, color = Bamboo.InkSoft,
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(1 to "+1 day", 7 to "+1 week", 30 to "+1 month").forEach { (n, label) ->
                            Action(label, "move-$n", primary = n == 1, enabled = !busy, modifier = Modifier.weight(1f)) {
                                act {
                                    Sandbox.blockedReason(ctx) ?: ("+" + summary(Sandbox.moveForward(ctx, n, habits), n))
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Text("Start over", style = MaterialTheme.typography.labelLarge, color = Bamboo.Ink)
                    Text(
                        "A new history that ends today, made with the settings above. It replaces what is in the test copy.",
                        style = MaterialTheme.typography.bodySmall, color = Bamboo.InkSoft,
                    )
                    Spacer(Modifier.height(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(7 to "1 week", 30 to "1 month", 60 to "2 months", 105 to "Full mountain", 120 to "4 months").forEach { (n, label) ->
                            Choice(label, historyDays == n, "history-$n") { historyDays = n }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Action("Make a new history ($historyDays days)", "make-history", primary = false, enabled = !busy) {
                        act {
                            Sandbox.blockedReason(ctx) ?: ("New history: " + summary(Sandbox.makeHistory(ctx, historyDays, habits), historyDays - 1))
                        }
                    }
                }
            }

            item(key = "today") {
                Card(Modifier.testTag("test-today")) {
                    Label("ADD TO TODAY")
                    Spacer(Modifier.height(8.dp))
                    Text("Focus", style = MaterialTheme.typography.labelLarge, color = Bamboo.Ink)
                    Spacer(Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Choice("+ Session done", false, "add-session") { act(exclusive = false) { Sandbox.addSession(ctx, camera = false); "Added a finished session" } }
                        Choice("+ Camera-verified session", false, "add-camera-session") { act(exclusive = false) { Sandbox.addSession(ctx, camera = true); "Added a camera-verified session" } }
                        Choice("+ Missed block", false, "add-missed-block") { act(exclusive = false) { Sandbox.addMissedBlock(ctx); "Added a block with no session done" } }
                    }
                    Spacer(Modifier.height(14.dp))
                    Text("Last night", style = MaterialTheme.typography.labelLarge, color = Bamboo.Ink)
                    Spacer(Modifier.height(6.dp))
                    Text("Wake-up push-ups", style = MaterialTheme.typography.bodySmall, color = Bamboo.InkSoft)
                    Spacer(Modifier.height(4.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Sandbox.Wake.entries.forEach { w -> Choice(w.label, wake == w, "wake-${w.name.lowercase()}") { wake = w } }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("Phone picked up during the night", style = MaterialTheme.typography.bodySmall, color = Bamboo.InkSoft)
                    Spacer(Modifier.height(4.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0 to "Never", 1 to "Once", 2 to "Twice", 4 to "4 times").forEach { (n, label) ->
                            Choice(label, pickUps == n, "pickups-$n") { pickUps = n }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Action("Add last night", "add-night", primary = false, enabled = true) {
                        act(exclusive = false) { Sandbox.addNight(ctx, wake, pickUps); "Added last night" }
                    }
                }
            }
        }
        CalmPill(note, onGone = { note = null }, modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 60.dp, start = 24.dp, end = 24.dp))
    }
}

@Composable
private fun sliderColors() = SliderDefaults.colors(
    thumbColor = Bamboo.Emerald, activeTrackColor = Bamboo.Emerald, inactiveTrackColor = Bamboo.Track,
    activeTickColor = Color.White.copy(alpha = 0.6f), inactiveTickColor = Bamboo.InkSoft.copy(alpha = 0.3f),
)

/** A 0–100% setting in steps of 10. */
@Composable
private fun Percent(label: String, value: Int, of: String, tag: String, onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = Bamboo.Ink, modifier = Modifier.weight(1f))
        Text("$value% $of", style = MaterialTheme.typography.labelLarge, color = Bamboo.Emerald, modifier = Modifier.testTag("$tag-value"))
    }
    Slider(
        value = value.toFloat(), onValueChange = { onChange((Math.round(it / 10f) * 10).coerceIn(0, 100)) },
        valueRange = 0f..100f, steps = 9, colors = sliderColors(), modifier = Modifier.testTag(tag),
    )
}

/** A wide rounded button: filled green when [primary], else outlined. */
@Composable
private fun Action(text: String, tag: String, primary: Boolean, enabled: Boolean, modifier: Modifier = Modifier.fillMaxWidth(), onClick: () -> Unit) {
    val press = remember { MutableInteractionSource() }
    Box(
        modifier.height(46.dp).pressScale(press).clip(RoundedCornerShape(23.dp))
            .background(if (primary) Bamboo.Emerald else Bamboo.Card)
            .border(1.dp, if (primary) Bamboo.Emerald else Bamboo.Track, RoundedCornerShape(23.dp))
            .clickable(interactionSource = press, indication = null, enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp).testTag(tag),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text, style = MaterialTheme.typography.labelLarge,
            color = (if (primary) Color.White else Bamboo.Ink).copy(alpha = if (enabled) 1f else 0.5f), maxLines = 1,
        )
    }
}

/** A small rounded choice; filled when [selected]. */
@Composable
private fun Choice(text: String, selected: Boolean, tag: String, onClick: () -> Unit) {
    val press = remember { MutableInteractionSource() }
    Box(
        Modifier.height(36.dp).pressScale(press).clip(RoundedCornerShape(18.dp))
            .background(if (selected) Bamboo.Selected else Bamboo.Card)
            .border(1.dp, if (selected) Bamboo.Emerald else Bamboo.Track, RoundedCornerShape(18.dp))
            .clickable(interactionSource = press, indication = null, onClick = onClick)
            .padding(horizontal = 14.dp).testTag(tag),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = if (selected) Bamboo.Emerald else Bamboo.Ink)
    }
}
