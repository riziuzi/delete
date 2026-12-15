package com.riziuzi.bamboo.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.riziuzi.bamboo.core.BlockType
import com.riziuzi.bamboo.core.Ids
import com.riziuzi.bamboo.core.Rules
import com.riziuzi.bamboo.data.BambooDb
import com.riziuzi.bamboo.data.PlanItem
import com.riziuzi.bamboo.plan.DayPlan
import kotlinx.coroutines.launch

private val SleepTone = Color(0xFF1F4A52)
private val Warn = Color(0xFFB5553C)

/** "9:00 AM – 11:00 AM · 4 check-ins", or for sleep "11:00 PM – wake 6:30 AM". */
private fun span(item: PlanItem): String {
    val from = DayPlan.label(item.startMinute)
    val to = DayPlan.label(DayPlan.endMinute(item))
    return if (item.blockType == BlockType.FOCUS.name) {
        val n = Rules.sessionsFor(item.minutes)
        "$from – $to · $n check-in${if (n == 1) "" else "s"} · ${com.riziuzi.bamboo.ui.plants.PlantSpecies.of(item.plant).name}"
    } else {
        "$from – wake $to with ${Rules.WAKE_PUSHUPS} push-ups"
    }
}

/**
 * The day planner (handbook Ch 1 and 2): focus blocks and sleep or nap blocks anywhere in the day, in any order.
 * The plan repeats every day; each block starts by itself at its time, with a quiet note 5 minutes before.
 */
@Composable
fun ScheduleScreen() {
    val ctx = LocalContext.current
    val dao = remember { BambooDb.get(ctx).dao() }
    val itemsL = rememberLocal("plan", eager = true) { dao.planFlow() }
    val items = itemsL?.value ?: emptyList()
    var editing by remember { mutableStateOf<PlanItem?>(null) }
    var adding by remember { mutableStateOf(false) }
    val now = remember(items) { System.currentTimeMillis() }
    val next = DayPlan.next(items, now)

    Column(Modifier.fillMaxSize().background(Bamboo.Paper).statusBarsPadding().navigationBarsPadding().testTag("schedule")) {
        Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            MenuButton(tint = Bamboo.Ink)
            Spacer(Modifier.width(4.dp))
            Text("Schedule", style = MaterialTheme.typography.titleLarge, color = Bamboo.Ink, modifier = Modifier.weight(1f))
            TestBadge(Modifier.padding(end = 16.dp))
        }
        SlowNote(itemsL == null, Modifier.align(Alignment.CenterHorizontally), dark = true)
        if (itemsL == null) {
            Spacer(Modifier.weight(1f))
        } else LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Bamboo.Mint).padding(18.dp).testTag("schedule-next"),
                ) {
                    Text("NEXT", style = MaterialTheme.typography.labelMedium, color = Bamboo.InkSoft)
                    Spacer(Modifier.height(4.dp))
                    if (next == null) {
                        Text("Nothing planned yet", style = MaterialTheme.typography.titleMedium, color = Bamboo.Ink)
                    } else {
                        Text(
                            "${DayPlan.title(next.item)} at ${clockTime(next.startUtc)} ${DayPlan.dayWord(next.startUtc, now)}",
                            style = MaterialTheme.typography.titleMedium, color = Bamboo.Ink,
                        )
                        Text("Starts by itself in ${untilLabel(now, next.startUtc)}", style = MaterialTheme.typography.bodyMedium, color = Bamboo.InkSoft)
                    }
                }
            }
            item {
                Text(
                    "Your day · it repeats every day",
                    style = MaterialTheme.typography.labelLarge, color = Bamboo.InkSoft,
                    modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
                )
            }
            if (items.isEmpty()) {
                item {
                    Text(
                        "Add a focus block or a sleep block. Each one starts by itself at its time.",
                        style = MaterialTheme.typography.bodyMedium, color = Bamboo.InkSoft,
                    )
                }
            }
            items(items, key = { it.id }) { item ->
                PlanRow(item) { editing = item }
            }
            item {
                Spacer(Modifier.height(4.dp))
                Text(
                    "A quiet note comes ${DayPlan.REMIND_MINUTES} minutes before each block. If another block is still running at that time, the planned one is skipped.",
                    style = MaterialTheme.typography.bodySmall, color = Bamboo.InkSoft,
                )
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp), horizontalArrangement = Arrangement.Center) {
            Button(
                onClick = { adding = true },
                modifier = Modifier.fillMaxWidth(0.7f).height(50.dp).testTag("plan-add"),
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(containerColor = Bamboo.Emerald, contentColor = Color.White),
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("Add a block", style = MaterialTheme.typography.labelLarge)
            }
        }
    }

    if (adding || editing != null) {
        PlanSheet(
            existing = editing,
            items = items,
            onDismiss = { adding = false; editing = null },
        )
    }
}

/** One planned block on the timeline: the start time on the left, the block as a card on the right. */
@Composable
private fun PlanRow(item: PlanItem, onClick: () -> Unit) {
    val focus = item.blockType == BlockType.FOCUS.name
    val tone = if (focus) Bamboo.Emerald else SleepTone
    Row(Modifier.fillMaxWidth().heightIn(min = 76.dp), verticalAlignment = Alignment.Top) {
        Column(Modifier.width(72.dp).padding(top = 14.dp)) {
            Text(DayPlan.label(item.startMinute), style = TabularDigits.copy(fontSize = 13.sp, fontWeight = FontWeight.Medium), color = Bamboo.Ink)
        }
        Row(
            Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(Bamboo.Card).clickable(onClick = onClick)
                .testTag("plan-${item.id}"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.width(6.dp).height(76.dp).background(tone))
            Box(Modifier.padding(start = 14.dp).size(34.dp).clip(CircleShape).background(tone.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
                Icon(if (focus) Icons.Rounded.Spa else Icons.Rounded.Bedtime, contentDescription = null, tint = tone, modifier = Modifier.size(18.dp))
            }
            Column(Modifier.padding(horizontal = 12.dp, vertical = 12.dp)) {
                Text(
                    "${DayPlan.title(item)} · ${lengthLabel(item.minutes)}",
                    style = MaterialTheme.typography.titleMedium, color = Bamboo.Ink,
                )
                Text(span(item), style = MaterialTheme.typography.bodySmall, color = Bamboo.InkSoft)
            }
        }
    }
}

private enum class Kind(val label: String) { FOCUS("Focus"), NIGHT("Night sleep"), NAP("Nap") }

/** Add or change a planned block: kind, start time, and length (focus, nap) or wake-up time (night sleep). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlanSheet(existing: PlanItem?, items: List<PlanItem>, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val dao = remember { BambooDb.get(ctx).dao() }
    val scope = rememberCoroutineScope()
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val startKind = when {
        existing == null || existing.blockType == BlockType.FOCUS.name -> Kind.FOCUS
        existing.nap -> Kind.NAP
        else -> Kind.NIGHT
    }
    var kind by remember { mutableStateOf(startKind) }
    // A new block starts at the next quarter hour.
    val defaultStart = remember {
        val t = java.time.LocalTime.now()
        ((t.hour * 60 + t.minute) / 15 + 1) * 15 % (24 * 60)
    }
    var start by remember { mutableIntStateOf(existing?.startMinute ?: defaultStart) }
    var focusMinutes by remember { mutableIntStateOf(if (existing?.blockType == BlockType.FOCUS.name) existing.minutes else 60) }
    var napMinutes by remember { mutableIntStateOf(if (existing?.nap == true) existing.minutes else 30) }
    var wake by remember {
        mutableIntStateOf(if (existing != null && existing.blockType != BlockType.FOCUS.name && !existing.nap) DayPlan.endMinute(existing) else 6 * 60 + 30)
    }
    val minutes = when (kind) {
        Kind.FOCUS -> focusMinutes
        Kind.NAP -> napMinutes
        Kind.NIGHT -> ((wake - start) + 24 * 60) % (24 * 60)
    }
    // Each study block has a subject (one of the tags) and grows one plant, given at random from the owned ones
    // (final home C3); the shuffle gives another.
    val tags = rememberLocal("tags", eager = true) { dao.tagsFlow() }?.value ?: emptyList()
    var subject by remember { mutableStateOf(existing?.subject) }
    val owned = remember { com.riziuzi.bamboo.ui.plants.PlantShop.now(ctx).ownedAt.keys.toList() }
    var plant by remember {
        mutableIntStateOf(existing?.takeIf { it.blockType == BlockType.FOCUS.name }?.plant ?: com.riziuzi.bamboo.ui.plants.PlantShop.randomOwned(owned, System.nanoTime()))
    }
    val candidate = PlanItem(
        id = existing?.id ?: "new",
        blockType = if (kind == Kind.FOCUS) BlockType.FOCUS.name else BlockType.SLEEP_WAKE.name,
        startMinute = start,
        minutes = minutes,
        nap = kind == Kind.NAP,
        createdAtUtc = existing?.createdAtUtc ?: System.currentTimeMillis(),
        subject = if (kind == Kind.FOCUS) subject else null,
        plant = if (kind == Kind.FOCUS) plant else 0,
    )
    val clash = DayPlan.overlap(items, candidate)
    val tooShort = kind == Kind.NIGHT && minutes < 60
    val ok = clash == null && !tooShort

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = state,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = Bamboo.Card,
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).navigationBarsPadding().testTag("plan-sheet"),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Segmented(Kind.entries.map { it.label }, kind.ordinal) { kind = Kind.entries[it] }
            Spacer(Modifier.height(16.dp))
            Text("Starts at", style = MaterialTheme.typography.labelLarge, color = Bamboo.InkSoft)
            Text(DayPlan.label(start), style = TabularDigits.copy(fontSize = 30.sp, fontWeight = FontWeight.Light), color = Bamboo.Ink, modifier = Modifier.testTag("plan-start"))
            TimeRuler(start) { start = it }
            Spacer(Modifier.height(10.dp))
            when (kind) {
                Kind.FOCUS -> {
                    Text("Length", style = MaterialTheme.typography.labelLarge, color = Bamboo.InkSoft)
                    Text(lengthLabel(focusMinutes), style = TabularDigits.copy(fontSize = 26.sp, fontWeight = FontWeight.Light), color = Bamboo.Ink)
                    Text(sessionsLabel(focusMinutes), style = MaterialTheme.typography.bodySmall, color = Bamboo.InkSoft)
                    LengthRuler(focusMinutes) { focusMinutes = it }
                    Spacer(Modifier.height(6.dp))
                    SubjectChips(tags.map { it.name to tagColor(it.color) }, subject) { subject = it }
                    Spacer(Modifier.height(8.dp))
                    PlantLine(plant, canShuffle = owned.size > 1) {
                        var next = plant
                        var seed = System.nanoTime()
                        while (next == plant && owned.size > 1) next = com.riziuzi.bamboo.ui.plants.PlantShop.randomOwned(owned, seed++)
                        plant = next
                    }
                }
                Kind.NAP -> {
                    Text("Length", style = MaterialTheme.typography.labelLarge, color = Bamboo.InkSoft)
                    Text(lengthLabel(napMinutes), style = TabularDigits.copy(fontSize = 26.sp, fontWeight = FontWeight.Light), color = Bamboo.Ink)
                    Text("Wake at ${DayPlan.label((start + napMinutes) % (24 * 60))} with ${Rules.WAKE_PUSHUPS} push-ups", style = MaterialTheme.typography.bodySmall, color = Bamboo.InkSoft)
                    StepRuler((15..120 step 15).toList(), napMinutes, { lengthLabel(it).replace(" min", "m").replace(" h", "h") }, { napMinutes = it }, minorTicks = 0)
                }
                Kind.NIGHT -> {
                    Text("Wake up at", style = MaterialTheme.typography.labelLarge, color = Bamboo.InkSoft)
                    Text(DayPlan.label(wake), style = TabularDigits.copy(fontSize = 26.sp, fontWeight = FontWeight.Light), color = Bamboo.Ink)
                    Text("${lengthLabel(minutes)} of sleep · wake with ${Rules.WAKE_PUSHUPS} push-ups", style = MaterialTheme.typography.bodySmall, color = Bamboo.InkSoft)
                    TimeRuler(wake) { wake = it }
                }
            }
            Spacer(Modifier.height(8.dp))
            val problem = when {
                clash != null -> "Overlaps ${DayPlan.title(clash).lowercase()} ${DayPlan.label(clash.startMinute)} – ${DayPlan.label(DayPlan.endMinute(clash))}"
                tooShort -> "Night sleep needs at least 1 hour"
                else -> null
            }
            Text(
                problem ?: "Starts by itself every day at ${DayPlan.label(start)}",
                style = MaterialTheme.typography.bodyMedium, color = if (problem != null) Warn else Bamboo.InkSoft,
                textAlign = TextAlign.Center, modifier = Modifier.testTag("plan-problem"),
            )
            Spacer(Modifier.height(14.dp))
            Button(
                onClick = {
                    if (!ok) return@Button
                    val save = candidate.copy(id = existing?.id ?: Ids.new())
                    scope.launch {
                        dao.putPlanItem(save)
                        DayPlan.reschedule(ctx)
                    }
                    onDismiss()
                },
                enabled = ok,
                modifier = Modifier.fillMaxWidth(0.7f).height(50.dp).testTag("plan-save"),
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (kind == Kind.FOCUS) Bamboo.Emerald else SleepTone,
                    contentColor = Color.White,
                ),
            ) {
                Text(if (existing == null) "Add to my day" else "Save", style = MaterialTheme.typography.labelLarge)
            }
            if (existing != null) {
                TextButton(
                    onClick = {
                        scope.launch {
                            dao.dropPlanItem(existing.id)
                            DayPlan.reschedule(ctx)
                        }
                        onDismiss()
                    },
                    modifier = Modifier.testTag("plan-delete"),
                ) {
                    Text("Remove from my day", color = Warn, style = MaterialTheme.typography.labelLarge)
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

/** The block's subject: one chip per tag (tap again for none). */
@Composable
private fun SubjectChips(tags: List<Pair<String, Color>>, chosen: String?, onChoose: (String?) -> Unit) {
    if (tags.isEmpty()) return
    Text("Subject", style = MaterialTheme.typography.labelLarge, color = Bamboo.InkSoft)
    Spacer(Modifier.height(6.dp))
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        tags.forEach { (name, color) ->
            val on = name == chosen
            Row(
                Modifier.clip(RoundedCornerShape(50)).background(if (on) Bamboo.Selected else Bamboo.Paper)
                    .border(1.dp, if (on) Bamboo.Emerald else Bamboo.Track, RoundedCornerShape(50))
                    .clickable { onChoose(if (on) null else name) }.padding(horizontal = 12.dp, vertical = 7.dp)
                    .testTag("plan-subject-$name"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(color))
                Spacer(Modifier.width(6.dp))
                Text(name, style = MaterialTheme.typography.labelLarge, color = Bamboo.Ink)
            }
        }
    }
}

/** The plant the block will grow, with a shuffle for another owned one. */
@Composable
private fun PlantLine(plant: Int, canShuffle: Boolean, onShuffle: () -> Unit) {
    val s = com.riziuzi.bamboo.ui.plants.PlantSpecies.of(plant)
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Bamboo.Paper).padding(horizontal = 10.dp, vertical = 6.dp).testTag("plan-plant"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(44.dp)) {
            com.riziuzi.bamboo.ui.plants.GrowingPlant(s, 100f, Modifier.fillMaxSize(), settled = true, idleMotion = false, touch = false)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text("Grows", style = MaterialTheme.typography.labelMedium, color = Bamboo.InkSoft)
            Text(s.name, style = MaterialTheme.typography.titleSmall, color = Bamboo.Ink)
        }
        if (canShuffle) {
            TextButton(onClick = onShuffle, modifier = Modifier.testTag("plan-plant-shuffle")) {
                Text("Shuffle", color = Bamboo.Emerald, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@androidx.compose.ui.tooling.preview.Preview(widthDp = 360, heightDp = 80)
@Composable
private fun SubjectChipsPreview() {
    Column(Modifier.background(Bamboo.Card).padding(8.dp)) {
        SubjectChips(listOf("Maths" to Color(0xFF5B8FB9), "Polity" to Color(0xFFE29578)), "Maths") {}
    }
}

@androidx.compose.ui.tooling.preview.Preview(widthDp = 360, heightDp = 70)
@Composable
private fun PlantLinePreview() {
    Box(Modifier.background(Bamboo.Card).padding(8.dp)) { PlantLine(0, canShuffle = true) {} }
}

/** Times of day in quarter hours, labelled like a clock ("9:00a"). */
@Composable
private fun TimeRuler(value: Int, onChange: (Int) -> Unit) {
    val times = remember { (0 until 24 * 60 step 15).toList() }
    StepRuler(
        times, (value / 15) * 15,
        { m -> java.time.LocalTime.of(m / 60, m % 60).format(java.time.format.DateTimeFormatter.ofPattern("h:mm", java.util.Locale.ENGLISH)) + if (m < 720) "a" else "p" },
        onChange, minorTicks = 0,
    )
}
