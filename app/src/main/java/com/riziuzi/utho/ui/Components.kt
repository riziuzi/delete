package com.riziuzi.utho.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.HorizontalDivider
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.text.format.DateFormat

val CardShape = RoundedCornerShape(16.dp)

// ---------------------------------------------------------------- the board's building blocks

/** The board's top bar: a back (or close) button, the title in 22 bold, an optional line under it. */
@Composable
fun UTopBar(title: String, onBack: (() -> Unit)?, sub: String? = null, close: Boolean = false, actions: @Composable RowScope.() -> Unit = {}) {
    val c = LocalUtho.current
    Row(
        Modifier.fillMaxWidth().padding(start = 8.dp, end = 16.dp, top = 16.dp).heightIn(min = 44.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (onBack != null) {
            Box(
                Modifier.size(44.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onBack)
                    .semantics { contentDescription = if (close) "Close" else "Back" },
                contentAlignment = Alignment.Center,
            ) { Icon(if (close) UIcons.close else UIcons.back, contentDescription = null, tint = c.ink, modifier = Modifier.size(if (close) 22.dp else 24.dp)) }
        } else {
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold, color = c.ink)
            if (sub != null) Text(sub, fontSize = 14.sp, color = c.muted)
        }
        actions()
    }
}

/** A screen with the board's top bar and scrolling content. */
@Composable
fun ScreenScaffold(
    title: String,
    onBack: (() -> Unit)?,
    actions: @Composable RowScope.() -> Unit = {},
    bottom: (@Composable () -> Unit)? = null,
    sub: String? = null,
    close: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = LocalUtho.current
    Column(Modifier.fillMaxSize().background(c.bg).statusBarsPadding()) {
        UTopBar(title, onBack, sub, close, actions)
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
        if (bottom != null) Box(Modifier.navigationBarsPadding()) { bottom() }
    }
}

/** A white card with the board's thin border and 16 corners. */
@Composable
fun CardBox(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    color: Color = LocalUtho.current.surf,
    padding: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = LocalUtho.current
    val base = modifier.fillMaxWidth().clip(CardShape)
    Column(
        (if (onClick != null) base.clickable(onClick = onClick) else base)
            .background(color)
            .border(1.dp, c.line, CardShape)
            .padding(padding),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content,
    )
}

/** The board's list group: an optional label, then rows in one card with lines between them. */
@Composable
fun UGroup(label: String? = null, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val c = LocalUtho.current
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (label != null) Text(label, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = c.muted, modifier = Modifier.padding(start = 4.dp))
        Column(
            Modifier.fillMaxWidth().clip(CardShape).background(c.surf).border(1.dp, c.line, CardShape),
            content = content,
        )
    }
}

/** What sits at the right of a board list row. */
enum class RowEnd { CHEVRON, NONE }

/** The board's list row (inside a UGroup): title, an optional line under it, a value and a chevron or anything else. */
@Composable
fun URow(
    title: String,
    sub: String? = null,
    value: String? = null,
    first: Boolean = false,
    minHeight: Dp = 52.dp,
    onClick: (() -> Unit)? = null,
    lead: (@Composable () -> Unit)? = null,
    end: RowEnd = RowEnd.CHEVRON,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    val c = LocalUtho.current
    Column(modifier.fillMaxWidth()) {
        if (!first) Box(Modifier.fillMaxWidth().height(1.dp).background(c.line))
        Row(
            Modifier.fillMaxWidth().heightIn(min = minHeight)
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            lead?.invoke()
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(title, fontSize = 16.sp, color = c.ink)
                if (sub != null) Text(sub, fontSize = 13.sp, lineHeight = 18.sp, color = c.muted)
            }
            if (value != null) Text(value, fontSize = 15.sp, color = c.muted, maxLines = 1)
            trailing?.invoke()
            if (end == RowEnd.CHEVRON && trailing == null && onClick != null) Icon(UIcons.chev, contentDescription = null, tint = c.muted, modifier = Modifier.size(20.dp))
        }
    }
}

/** The board's switch row. */
@Composable
fun USwitchRow(title: String, sub: String?, checked: Boolean, first: Boolean = false, minHeight: Dp = 56.dp, modifier: Modifier = Modifier, onChange: (Boolean) -> Unit) {
    val c = LocalUtho.current
    Column(modifier.fillMaxWidth()) {
        if (!first) Box(Modifier.fillMaxWidth().height(1.dp).background(c.line))
        Row(
            Modifier.fillMaxWidth().heightIn(min = minHeight)
                .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(title, fontSize = 16.sp, color = c.ink)
                if (sub != null) Text(sub, fontSize = 13.sp, lineHeight = 18.sp, color = c.muted)
            }
            USwitch(checked)
        }
    }
}

/** The board's switch track: 52 by 32, accent when on, grey outline when off. */
@Composable
fun USwitch(on: Boolean, modifier: Modifier = Modifier) {
    val c = LocalUtho.current
    Box(
        modifier.size(52.dp, 32.dp).clip(RoundedCornerShape(16.dp))
            .background(if (on) c.afill else c.line)
            .then(if (on) Modifier else Modifier.border(2.dp, c.knob, RoundedCornerShape(16.dp))),
    ) {
        if (on) Box(Modifier.align(Alignment.CenterEnd).padding(end = 4.dp).size(24.dp).clip(CircleShape).background(Color.White))
        else Box(Modifier.align(Alignment.CenterStart).padding(start = 6.dp).size(16.dp).clip(CircleShape).background(c.knob))
    }
}

/** A small rounded square with an icon, as in the board's option and setup lists. */
@Composable
fun UIconTile(icon: ImageVector, on: Boolean = true, size: Dp = 36.dp, iconSize: Dp = 20.dp) {
    val c = LocalUtho.current
    Box(
        Modifier.size(size).clip(RoundedCornerShape(size * 0.3f)).background(if (on) c.acont else c.n2),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = null, tint = if (on) c.atext else c.muted, modifier = Modifier.size(iconSize)) }
}

/** The green done mark (28 circle with a tick). */
@Composable
fun UDone(size: Dp = 28.dp) {
    val c = LocalUtho.current
    Box(Modifier.size(size).clip(CircleShape).background(c.okcont), contentAlignment = Alignment.Center) {
        Icon(UIcons.check, contentDescription = null, tint = c.oktext, modifier = Modifier.size(size * 0.7f))
    }
}

/** A short coloured label (Sure, Not sure, 2 to fix). */
@Composable
fun UPill(text: String, fg: Color, bg: Color, height: Dp = 24.dp, fontSize: Int = 12) {
    Box(
        Modifier.height(height).clip(RoundedCornerShape(height / 2)).background(bg).padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = fg, fontSize = fontSize.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
}

/** The board's subject chip: 40 high, filled accent when picked. */
@Composable
fun UChip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = LocalUtho.current
    Box(
        modifier.height(40.dp).clip(RoundedCornerShape(20.dp))
            .background(if (selected) c.afill else c.surf)
            .then(if (selected) Modifier else Modifier.border(1.dp, c.out, RoundedCornerShape(20.dp)))
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics { this.selected = selected }
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, fontSize = 15.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium, color = if (selected) Color.White else c.ink, maxLines = 1)
    }
}

/** Utho's mark: the rising sun in an accent square. */
@Composable
fun AppMark(size: Dp = 22.dp) {
    val c = LocalUtho.current
    Box(Modifier.size(size).clip(RoundedCornerShape(size * 0.32f)).background(c.afill), contentAlignment = Alignment.Center) {
        Icon(UIcons.sun, contentDescription = null, tint = Color.White, modifier = Modifier.size(size * 0.72f))
    }
}

@Composable
fun SectionLabel(text: String) {
    Text(
        text,
        fontSize = 13.sp,
        fontWeight = FontWeight.Bold,
        color = LocalUtho.current.muted,
        modifier = Modifier.padding(start = 4.dp, top = 6.dp),
    )
}

@Composable
fun Muted(text: String, modifier: Modifier = Modifier, textAlign: androidx.compose.ui.text.style.TextAlign? = null) {
    Text(text, fontSize = 14.sp, lineHeight = 20.sp, color = LocalUtho.current.muted, modifier = modifier, textAlign = textAlign)
}

/** A paragraph in the board's body colour (15/22). */
@Composable
fun BodyText(text: String, modifier: Modifier = Modifier, textAlign: androidx.compose.ui.text.style.TextAlign? = null) {
    Text(text, fontSize = 15.sp, lineHeight = 22.sp, color = LocalUtho.current.body, modifier = modifier, textAlign = textAlign)
}

/** The board's main button: accent, white bold text, 56 high (pill on the newer screens). */
@Composable
fun BigButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    pill: Boolean = false,
    icon: ImageVector? = null,
    height: Dp = 56.dp,
) {
    val c = LocalUtho.current
    val shape = RoundedCornerShape(if (pill) height / 2 else 16.dp)
    Row(
        modifier.fillMaxWidth().height(height).clip(shape)
            .background(if (enabled) c.afill else c.n3)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = if (enabled) Color.White else c.muted, maxLines = 1)
    }
}

/** The board's second button: white, thin outline, 500 weight. */
@Composable
fun SecondButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    pill: Boolean = false,
    accentText: Boolean = false,
    icon: ImageVector? = null,
    height: Dp = 56.dp,
) {
    val c = LocalUtho.current
    val shape = RoundedCornerShape(if (pill) height / 2 else 16.dp)
    Row(
        modifier.fillMaxWidth().height(height).clip(shape).background(c.surf)
            .border(1.dp, if (accentText && pill) c.atext else c.out, shape)
            .clickable(role = Role.Button, onClick = onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = if (accentText) c.atext else c.ink, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text, fontSize = if (pill) 16.sp else 17.sp,
            fontWeight = if (accentText) FontWeight.Bold else FontWeight.Medium,
            color = if (accentText) c.atext else c.ink, maxLines = 1,
        )
    }
}

/** One-of-several picker in the board's style: a grey track with a white pill on the picked one. */
@Composable
fun <T> Segmented(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier, height: Dp = 44.dp, fontSize: Int = 14) {
    val c = LocalUtho.current
    Row(
        modifier.height(height).clip(RoundedCornerShape(height / 2)).background(c.n2).padding(3.dp),
    ) {
        options.forEach { (value, label) ->
            val on = value == selected
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .then(if (on) Modifier.shadow(1.dp, RoundedCornerShape(height / 2)) else Modifier)
                    .clip(RoundedCornerShape(height / 2))
                    .background(if (on) c.surf else Color.Transparent)
                    .clickable(role = Role.RadioButton) { onSelect(value) }
                    .semantics { this.selected = on }
                    .padding(horizontal = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    fontSize = fontSize.sp,
                    fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
                    color = if (on) c.ink else c.muted,
                    maxLines = 1,
                )
            }
        }
    }
}

/** A tappable option tile (exam, preset): accent border and tint when picked, a tick on the right. */
@Composable
fun OptionTile(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    sub: String? = null,
    minHeight: Dp = 52.dp,
) {
    val c = LocalUtho.current
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier
            .heightIn(min = minHeight)
            .clip(shape)
            .background(if (selected) c.acont else c.surf)
            .border(if (selected) 2.dp else 1.dp, if (selected) c.afill else c.out, shape)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics { this.selected = selected }
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f, fill = false)) {
            Text(text, fontSize = 16.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium, color = c.ink)
            if (sub != null) Text(sub, fontSize = 13.sp, color = c.muted)
        }
        if (selected) {
            Spacer(Modifier.width(8.dp))
            Icon(UIcons.check, contentDescription = null, tint = c.atext, modifier = Modifier.size(20.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Chips(items: List<String>, selected: String?, onClick: (String) -> Unit, modifier: Modifier = Modifier) {
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.forEach { UChip(it, it == selected, { onClick(it) }) }
    }
}

@Composable
fun ToggleRow(title: String, subtitle: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    val c = LocalUtho.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).toggleable(value = checked, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 16.sp, color = c.ink)
            if (subtitle != null) Text(subtitle, fontSize = 13.sp, lineHeight = 18.sp, color = c.muted)
        }
        USwitch(checked)
    }
}

@Composable
fun NavRow(title: String, value: String?, onClick: () -> Unit, icon: ImageVector? = null) {
    val c = LocalUtho.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (icon != null) Icon(icon, contentDescription = null, tint = c.muted, modifier = Modifier.size(22.dp))
        Text(title, fontSize = 16.sp, color = c.ink, modifier = Modifier.weight(1f))
        if (value != null) Text(value, fontSize = 15.sp, color = c.muted, maxLines = 1)
        Icon(UIcons.chev, contentDescription = null, tint = c.muted, modifier = Modifier.size(20.dp))
    }
}

@Composable
fun Divider() = Box(Modifier.fillMaxWidth().height(1.dp).background(LocalUtho.current.line))

@Composable
fun Bar(fraction: Float, modifier: Modifier = Modifier, height: Dp = 8.dp, color: Color = LocalUtho.current.afill, track: Color = LocalUtho.current.n3) {
    Box(modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(height / 2)).background(track)) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(fraction.coerceIn(0f, 1f)).clip(RoundedCornerShape(height / 2)).background(color))
    }
}

@Composable
fun Avatar(name: String, size: Dp, modifier: Modifier = Modifier) {
    val c = LocalUtho.current
    Box(
        modifier.size(size).clip(CircleShape).background(c.acont),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            name.trim().firstOrNull()?.uppercase() ?: "U",
            color = c.atext,
            fontSize = (size.value * 0.42f).sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeDialog(hour: Int, minute: Int, onDismiss: () -> Unit, onPick: (Int, Int) -> Unit) {
    val ctx = LocalContext.current
    val state = rememberTimePickerState(hour, minute, DateFormat.is24HourFormat(ctx))
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = { onPick(state.hour, state.minute) }) { Text(tr("OK", "OK")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Cancel", "Cancel")) } },
        text = { TimePicker(state = state) },
    )
}

fun clockText(hour: Int, minute: Int, is24: Boolean): String =
    if (is24) "%02d:%02d".format(hour, minute)
    else "%d:%02d %s".format(if (hour % 12 == 0) 12 else hour % 12, minute, if (hour < 12) "AM" else "PM")

@Composable
fun clockText(hour: Int, minute: Int): String = clockText(hour, minute, DateFormat.is24HourFormat(LocalContext.current))

@Composable
fun ButtonsRow(content: @Composable RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), content = content)
}

@Composable
fun SmallTextButton(text: String, onClick: () -> Unit) {
    TextButton(onClick = onClick, colors = ButtonDefaults.textButtonColors(contentColor = LocalUtho.current.atext)) { Text(text, fontWeight = FontWeight.Bold) }
}

/** The board's small outlined button with accent text (Edit, Speak a note, Change). */
@Composable
fun UOutlineChip(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null) {
    val c = LocalUtho.current
    Row(
        modifier.height(40.dp).clip(RoundedCornerShape(20.dp)).background(c.surf).border(1.dp, c.out, RoundedCornerShape(20.dp))
            .clickable(role = Role.Button, onClick = onClick).padding(start = if (icon != null) 10.dp else 16.dp, end = if (icon != null) 14.dp else 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (icon != null) Icon(icon, contentDescription = null, tint = c.atext, modifier = Modifier.size(22.dp))
        Text(text, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = c.atext)
    }
}

/** The board's settings group for mixed content: a label, then one card with rows and lines between them. */
@Composable
fun UCard(label: String? = null, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val c = LocalUtho.current
    Column(modifier.fillMaxWidth().padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (label != null) Text(label, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = c.muted, modifier = Modifier.padding(start = 4.dp))
        Column(
            Modifier.fillMaxWidth().clip(CardShape).background(c.surf).border(1.dp, c.line, CardShape).padding(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            content = content,
        )
    }
}

/** A group label on its own (13 bold muted), as above the board's segmented pickers. */
@Composable
fun UCardLabel(text: String) {
    Text(text, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = LocalUtho.current.muted, modifier = Modifier.padding(start = 4.dp, top = 6.dp))
}
