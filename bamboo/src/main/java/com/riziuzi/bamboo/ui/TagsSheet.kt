package com.riziuzi.bamboo.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.riziuzi.bamboo.core.Ids
import com.riziuzi.bamboo.data.BambooDb
import com.riziuzi.bamboo.data.TagRow
import com.riziuzi.bamboo.text.Subjects
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The 8 calm tag colours (handbook Ch 18.6, steps 2 and 8). */
val TagColors = listOf(
    Color(0xFF4EA87A), // bamboo emerald
    Color(0xFF5B8FB9), // misty slate-blue
    Color(0xFFE29578), // warm terracotta
    Color(0xFF8E7DBE), // soft lavender
    Color(0xFFE5B254), // warm ochre
    Color(0xFF56A89E), // seafoam teal
    Color(0xFFC77D9B), // dusty rose
    Color(0xFF8C9A94), // neutral sage-gray
)

private object TagTone {
    val Sheet get() = dayNight(Color(0xFFF7FAF8), Color(0xFF0B1311))
    val Scrim = Color(0xFF0E2921).copy(alpha = 0.36f)
    val Selected get() = dayNight(Color(0xFFE6F4EC), Color(0xFF12352A))
    val Check = Color(0xFF34B082)
    val Title get() = dayNight(Color(0xFF23302A), Color(0xFFE3ECE7))
    val Pencil get() = dayNight(Color(0xFF8A9892), Color(0xFF7F918A))
    val NewCircle get() = dayNight(Color(0xFFE8F4EE), Color(0xFF0F2C21))
    val NewText get() = dayNight(Color(0xFF288F68), Color(0xFF5FD1A0))
    val Hairline get() = dayNight(Color(0xFFE6EDE9), Color(0xFF1C2925))
    val Warn get() = dayNight(Color(0xFFB5553C), Color(0xFFE0806A))
}

fun tagColor(index: Int): Color = TagColors[index.mod(TagColors.size)]

/** The grove's tag line (Ch 18.6 step 17): a small colour dot, the tag, and a chevron. */
@Composable
fun TagPill(name: String?, color: Color?, onClick: () -> Unit) {
    Row(
        Modifier.height(48.dp).clip(RoundedCornerShape(50)).clickable(onClick = onClick).padding(horizontal = 12.dp).testTag("tag-pill"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AnimatedContent(name to color, transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(180)) }, label = "tag") { (n, c) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(c ?: Color.White.copy(alpha = 0.5f)))
                Spacer(Modifier.width(6.dp))
                Text(n ?: "Choose a tag", fontSize = 13.5.sp, color = Color.White.copy(alpha = 0.9f), fontWeight = FontWeight.Medium)
            }
        }
        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = Color.White.copy(alpha = 0.8f), modifier = Modifier.size(18.dp))
    }
}

/**
 * The Tags sheet (handbook Ch 18.6): tap a tag to choose it (tap it again to clear), the pencil to rename,
 * recolour or archive it, and "+ New tag" to add one. Edits happen inline, never in a second pop-up.
 * It is drawn in Bamboo's own screen (build 13), so Back closes an open editor first and the sheet stays.
 */
@Composable
fun TagsSheet(
    visible: Boolean,
    chosen: String?,
    onChoose: (String?) -> Unit,
    onDismiss: () -> Unit,
    slots: List<SlotChoice> = emptyList(),
    pickedSlot: String? = null,
    onPickSlot: ((String?) -> Unit)? = null,
) {
    val ctx = LocalContext.current
    val dao = remember { BambooDb.get(ctx).dao() }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val tags = rememberLocal("tags", eager = true) { dao.tagsFlow() }?.value ?: emptyList()
    LaunchedEffect(Unit) { Subjects.seedIfNew(ctx) }
    // null = no editor; "" = a new tag; otherwise the id of the tag being edited.
    var editing by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(visible) { if (!visible) editing = null }
    // A new tag lands at the end of the list: scroll down to it.
    val list = rememberLazyListState()
    var added by remember { mutableStateOf(false) }
    LaunchedEffect(tags.size) {
        if (added && tags.isNotEmpty()) {
            list.animateScrollToItem((list.layoutInfo.totalItemsCount - 1).coerceAtLeast(0))
            added = false
        }
    }
    // 68% of the screen; while the keyboard is up the sheet grows upward by the keyboard's height (up to just
    // under the status bar), so the list and the Add button stay in view above the keyboard.
    val screen = LocalConfiguration.current.screenHeightDp.dp
    val keyboard = WindowInsets.ime.asPaddingValues().calculateBottomPadding()
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val maxHeight = (screen * 0.68f + keyboard).coerceAtMost(screen - statusTop - 32.dp)

    // Back steps one layer at a time (Ch 18.5 step 11): an open editor closes first, then the sheet.
    CalmSheet(
        visible = visible,
        onDismiss = onDismiss,
        color = TagTone.Sheet,
        scrim = TagTone.Scrim,
        onBack = { if (editing != null) editing = null else onDismiss() },
    ) {
        Column(Modifier.fillMaxWidth().height(maxHeight).imePadding().navigationBarsPadding().testTag("tags-sheet")) {
            Text("Tags", fontSize = 18.sp, fontWeight = FontWeight.Medium, color = TagTone.Title, modifier = Modifier.padding(start = 24.dp, bottom = 8.dp))
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth().testTag("tags-list"),
                state = list,
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                // New tag first (final home E2): a tag is kept for later; it is not a planned slot.
                item(key = "new") {
                    Column {
                        Row(
                            Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(12.dp))
                                .clickable { editing = if (editing == "") null else "" }.padding(horizontal = 14.dp).testTag("tag-new"),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.size(28.dp).clip(CircleShape).background(TagTone.NewCircle), contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.Add, contentDescription = null, tint = TagTone.NewText, modifier = Modifier.size(18.dp))
                            }
                            Spacer(Modifier.width(14.dp))
                            Text("New tag", fontSize = 15.sp, fontWeight = FontWeight.Medium, color = TagTone.NewText)
                        }
                        AnimatedVisibility(
                            editing == "",
                            enter = expandVertically(spring(Spring.DampingRatioNoBouncy)) + fadeIn(tween(180)),
                            exit = shrinkVertically(tween(160)) + fadeOut(tween(120)),
                        ) {
                            TagEditor(
                                initialName = "", initialColor = tags.size % TagColors.size, taken = tags.map { it.name.lowercase() },
                                saveLabel = "Add tag",
                                onSave = { name, color ->
                                    added = true
                                    scope.launch {
                                        dao.putTag(TagRow(Ids.new(), name, color, archived = false, sortOrder = (tags.maxOfOrNull { it.sortOrder } ?: 0) + 1, createdAtUtc = System.currentTimeMillis()))
                                    }
                                    editing = null
                                },
                                onArchive = null,
                            )
                        }
                    }
                }
                // Today's planned focus slots (E3): picking one takes its subject, plant and lantern for this session.
                if (slots.isNotEmpty() && onPickSlot != null) {
                    item(key = "slots-head") { SectionHead("Today's slots") }
                    items(slots, key = { "slot-${it.id}" }) { s ->
                        SlotRowView(s, selected = s.id == pickedSlot) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onPickSlot(if (s.id == pickedSlot) null else s.id)
                            onDismiss()
                        }
                    }
                    item(key = "tags-head") { SectionHead("Your tags") }
                }
                items(tags, key = { it.id }) { t ->
                    Column {
                        TagRowView(t, selected = t.name == chosen, onPick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onChoose(if (t.name == chosen) null else t.name)
                            onDismiss()
                        }, onEdit = { editing = if (editing == t.id) null else t.id })
                        AnimatedVisibility(
                            editing == t.id,
                            enter = expandVertically(spring(Spring.DampingRatioNoBouncy)) + fadeIn(tween(180)),
                            exit = shrinkVertically(tween(160)) + fadeOut(tween(120)),
                        ) {
                            TagEditor(
                                initialName = t.name, initialColor = t.color, taken = tags.filter { it.id != t.id }.map { it.name.lowercase() },
                                saveLabel = "Save",
                                onSave = { name, color ->
                                    scope.launch {
                                        dao.putTag(t.copy(name = name, color = color))
                                        if (name != t.name) {
                                            dao.renameSessionsTag(t.name, name)
                                            if (chosen == t.name) onChoose(name)
                                        }
                                    }
                                    editing = null
                                },
                                onArchive = {
                                    scope.launch { dao.putTag(t.copy(archived = true)) }
                                    if (chosen == t.name) onChoose(null)
                                    editing = null
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

/** A planned focus slot for today, as the tag sheet lists it. */
data class SlotChoice(val id: String, val name: String, val time: String, val plant: String, val tone: Color)

@Composable
private fun SectionHead(text: String) {
    Text(text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = TagTone.Pencil, modifier = Modifier.padding(start = 14.dp, top = 10.dp, bottom = 2.dp))
}

@Composable
private fun SlotRowView(s: SlotChoice, selected: Boolean, onPick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(12.dp))
            .background(if (selected) TagTone.Selected else Color.Transparent)
            .clickable(onClick = onPick).padding(horizontal = 14.dp).testTag("slot-${s.id}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // A tiny lantern in the slot's colour.
        Box(Modifier.size(width = 12.dp, height = 16.dp).clip(RoundedCornerShape(6.dp)).background(s.tone))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(s.name, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = TagTone.Title)
            Text("${s.time} · ${s.plant}", fontSize = 12.sp, color = TagTone.Pencil)
        }
        if (selected) Icon(Icons.Rounded.Check, contentDescription = "Chosen", tint = TagTone.Check, modifier = Modifier.size(20.dp))
    }
}

@androidx.compose.ui.tooling.preview.Preview(widthDp = 360, heightDp = 40)
@Composable
private fun SectionHeadPreview() {
    Box(Modifier.background(TagTone.Sheet)) { SectionHead("Today's slots") }
}

@androidx.compose.ui.tooling.preview.Preview(widthDp = 360, heightDp = 70)
@Composable
private fun SlotRowViewPreview() {
    Box(Modifier.background(TagTone.Sheet)) {
        SlotRowView(SlotChoice("a", "Maths", "9:00 AM · 2 h", "Jade Bamboo", Color(0xFFF2B35E)), selected = true) {}
    }
}

@Composable
private fun TagRowView(t: TagRow, selected: Boolean, onPick: () -> Unit, onEdit: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(12.dp))
            .background(if (selected) TagTone.Selected else Color.Transparent)
            .clickable(onClick = onPick).padding(start = 14.dp).testTag("tag-${t.name}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(12.dp).clip(CircleShape).background(tagColor(t.color)).border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape))
        Spacer(Modifier.width(14.dp))
        Text(t.name, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = TagTone.Title, modifier = Modifier.weight(1f))
        if (selected) Icon(Icons.Rounded.Check, contentDescription = "Chosen", tint = TagTone.Check, modifier = Modifier.size(20.dp))
        Box(
            Modifier.size(44.dp).clip(CircleShape).clickable(onClick = onEdit).testTag("tag-edit-${t.name}"),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.Edit, contentDescription = "Edit ${t.name}", tint = TagTone.Pencil, modifier = Modifier.size(18.dp))
        }
    }
}

/** Inline name field, 8 colour dots, and Save (plus Archive when editing an existing tag). Also the add sheet's + New. */
@Composable
internal fun TagEditor(
    initialName: String,
    initialColor: Int,
    taken: List<String>,
    saveLabel: String,
    onSave: (String, Int) -> Unit,
    onArchive: (() -> Unit)?,
) {
    var name by remember { mutableStateOf(initialName) }
    var color by remember { mutableIntStateOf(initialColor) }
    var saving by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(120)
        runCatching { focus.requestFocus() }
    }
    val clean = name.trim().replace(Regex("\\s+"), " ")
    val duplicate = clean.lowercase() in taken
    val ok = clean.isNotEmpty() && !duplicate && !saving
    Column(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
            value = name, onValueChange = { name = it.take(24) }, singleLine = true,
            placeholder = { Text("Tag name, e.g. Maths") },
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = TagTone.Check, cursorColor = TagTone.Check),
            modifier = Modifier.fillMaxWidth().focusRequester(focus).testTag("tag-name"),
        )
        if (duplicate) Text("That tag already exists", fontSize = 13.sp, color = TagTone.Warn)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TagColors.forEachIndexed { i, c ->
                Box(
                    Modifier.size(32.dp).clip(CircleShape)
                        .border(if (i == color) 2.dp else 0.dp, if (i == color) TagTone.Title else Color.Transparent, CircleShape)
                        .padding(4.dp).clip(CircleShape).background(c).clickable { color = i },
                )
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (onArchive != null) {
                TextButton(onClick = onArchive, modifier = Modifier.testTag("tag-archive")) {
                    Text("Archive", color = TagTone.Warn, style = MaterialTheme.typography.labelLarge)
                }
            }
            Spacer(Modifier.weight(1f))
            Box(
                Modifier.height(40.dp).clip(RoundedCornerShape(50)).background(if (ok) TagTone.Check else TagTone.Hairline)
                    .clickable(enabled = ok) {
                        saving = true
                        onSave(clean, color)
                    }.padding(horizontal = 20.dp).testTag("tag-save"),
                contentAlignment = Alignment.Center,
            ) {
                Text(saveLabel, color = if (ok) Color.White else TagTone.Pencil, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
