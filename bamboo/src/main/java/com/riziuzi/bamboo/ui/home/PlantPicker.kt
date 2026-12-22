package com.riziuzi.bamboo.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.riziuzi.bamboo.ui.Bamboo
import com.riziuzi.bamboo.ui.dayNight
import com.riziuzi.bamboo.ui.CalmSheet
import com.riziuzi.bamboo.ui.plants.GrowingPlant
import com.riziuzi.bamboo.ui.plants.PlantShop
import com.riziuzi.bamboo.ui.plants.PlantSpecies

private object PickTone {
    val Sheet get() = dayNight(Color(0xFFF7FAF8), Color(0xFF0B1311))
    val Cell get() = dayNight(Color(0xFFFFFFFF), Color(0xFF13201C))
    val Chosen get() = dayNight(Color(0xFFE4F3EB), Color(0xFF12352A))
    val Locked get() = dayNight(Color(0xFFEEF2F0), Color(0xFF101A17))
    val Title get() = dayNight(Color(0xFF23302A), Color(0xFFE3ECE7))
    val Soft get() = dayNight(Color(0xFF6E7D76), Color(0xFF8FA39B))
}

/**
 * The plant sheet (C8, C9): tap the plant on the home and it slides up. My Plants (owned; the chosen one marked),
 * More Plants (locked: their price in coins, or the achievement that earns them), and a sort menu.
 * [onBuy] answers with a message to show (bought, or how many more coins are needed).
 */
@Composable
internal fun PlantPicker(
    visible: Boolean,
    shelf: PlantShop.Shelf,
    coins: Int,
    onChoose: (Int) -> Unit,
    onSort: (PlantShop.Sort) -> Unit,
    onBuy: (Int) -> Unit,
    onDismiss: () -> Unit,
    note: String? = null,
) {
    var buying by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(visible) { if (!visible) buying = null }
    val maxH = LocalConfiguration.current.screenHeightDp.dp * 0.78f
    CalmSheet(visible = visible, onDismiss = onDismiss, color = PickTone.Sheet, onBack = { if (buying != null) buying = null else onDismiss() }) {
        Column(Modifier.fillMaxWidth().heightIn(max = maxH).navigationBarsPadding().testTag("plant-sheet")) {
            Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Plants", fontSize = 19.sp, fontWeight = FontWeight.SemiBold, color = PickTone.Title, modifier = Modifier.weight(1f))
                Row(Modifier.clip(RoundedCornerShape(50)).background(Bamboo.Mint).padding(start = 8.dp, end = 10.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    CoinGlyph(16.dp)
                    Spacer(Modifier.width(5.dp))
                    Text("$coins", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = PickTone.Title)
                }
                SortButton(shelf.sort, onSort)
            }
            Column(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
                Section("My Plants")
                Grid(shelf.owned) { i ->
                    PlantCell(i, chosen = i == shelf.chosen, locked = null) { onChoose(i) }
                }
                if (shelf.locked.isNotEmpty()) {
                    Section("More Plants")
                    Grid(shelf.locked.map { it.index }) { i ->
                        val o = PlantShop.offer(i)
                        PlantCell(i, chosen = false, locked = o, marked = buying == i) { if (o.unlock == PlantShop.Unlock.COINS) buying = i }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
            // Pinned under the grid, so it shows whichever plant was tapped, however far the grid is scrolled.
            Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
                AnimatedVisibility(buying != null, enter = expandVertically(tween(200)) + fadeIn(tween(160)), exit = shrinkVertically(tween(160)) + fadeOut(tween(120))) {
                    val i = buying ?: return@AnimatedVisibility
                    val o = PlantShop.offer(i)
                    BuyRow(o.species.name, o.price, (o.price - coins).coerceAtLeast(0), onBuy = { onBuy(i); buying = null }, onCancel = { buying = null })
                }
                if (note != null) {
                    Text(note, fontSize = 13.sp, color = Bamboo.Emerald, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 8.dp).testTag("plant-note"))
                }
            }
        }
    }
}

@Composable
private fun Section(title: String) {
    Text(title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = PickTone.Soft, modifier = Modifier.padding(start = 8.dp, top = 14.dp, bottom = 8.dp))
}

@Composable
private fun Grid(items: List<Int>, cell: @Composable (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { i -> Box(Modifier.weight(1f)) { cell(i) } }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun PlantCell(index: Int, chosen: Boolean, locked: PlantShop.Offer?, marked: Boolean = false, onClick: () -> Unit) {
    val s = PlantSpecies.of(index)
    val edge = when {
        chosen -> Bamboo.Emerald
        marked -> Bamboo.Emerald.copy(alpha = 0.45f) // the one the buy row below is about
        else -> Color.Transparent
    }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
            .background(if (chosen) PickTone.Chosen else if (locked != null) PickTone.Locked else PickTone.Cell)
            .border(if (chosen || marked) 2.dp else 0.dp, edge, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick).padding(8.dp).testTag("plant-$index"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(0.95f)) {
            GrowingPlant(s, 100f, Modifier.fillMaxSize().alpha(if (locked != null) 0.38f else 1f), settled = true, idleMotion = false, touch = false)
            if (chosen) {
                Box(Modifier.align(Alignment.TopEnd).size(20.dp).clip(CircleShape).background(Bamboo.Emerald), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Check, contentDescription = "Chosen", tint = Color.White, modifier = Modifier.size(14.dp))
                }
            }
            if (locked != null) {
                Box(Modifier.align(Alignment.TopEnd).size(20.dp).clip(CircleShape).background(PickTone.Cell), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Lock, contentDescription = "Locked", tint = PickTone.Soft, modifier = Modifier.size(12.dp))
                }
            }
        }
        Text(s.name, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = PickTone.Title, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (locked != null) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
                if (locked.unlock == PlantShop.Unlock.COINS) {
                    CoinGlyph(12.dp)
                    Spacer(Modifier.width(4.dp))
                    Text("${locked.price}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = PickTone.Title)
                } else {
                    Text("First session", fontSize = 11.sp, color = PickTone.Soft)
                }
            }
        }
    }
}

@Composable
private fun BuyRow(name: String, price: Int, short: Int, onBuy: () -> Unit, onCancel: () -> Unit) {
    val canAfford = short == 0
    Row(
        Modifier.fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(18.dp)).background(PickTone.Cell)
            .padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp).testTag("plant-buy-row"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("Unlock $name?", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = PickTone.Title)
            Text(if (canAfford) "$price coins" else "$price coins · $short more to go", fontSize = 12.sp, color = PickTone.Soft)
        }
        Text("Not now", fontSize = 14.sp, color = PickTone.Soft, modifier = Modifier.clip(RoundedCornerShape(50)).clickable(onClick = onCancel).padding(horizontal = 10.dp, vertical = 8.dp))
        Box(
            Modifier.clip(RoundedCornerShape(50)).background(if (canAfford) Bamboo.Emerald else Bamboo.Emerald.copy(alpha = 0.35f))
                .clickable(enabled = canAfford, onClick = onBuy)
                .padding(horizontal = 16.dp, vertical = 9.dp).testTag("plant-buy"),
        ) {
            Text("Buy", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** The sort menu (C9): New released, New unlocked, Recently used, with a tick on the current one. */
@Composable
private fun SortButton(sort: PlantShop.Sort, onSort: (PlantShop.Sort) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Box(Modifier.size(44.dp).clip(CircleShape).clickable { open = true }.testTag("plant-sort"), contentAlignment = Alignment.Center) {
            Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = "Sort plants", tint = PickTone.Title)
        }
        DropdownMenu(open, onDismissRequest = { open = false }) {
            PlantShop.Sort.entries.forEach { s ->
                DropdownMenuItem(
                    text = { Text(s.label) },
                    trailingIcon = { if (s == sort) Icon(Icons.Rounded.Check, contentDescription = null, tint = Bamboo.Emerald) },
                    onClick = { onSort(s); open = false },
                    modifier = Modifier.testTag("sort-${s.name.lowercase()}"),
                )
            }
        }
    }
}

@Preview(widthDp = 400, heightDp = 760)
@Composable
private fun PlantPickerPreview() {
    val shelf = PlantShop.Shelf(mapOf(0 to 2L, 3 to 1L), emptyMap(), chosen = 0, sort = PlantShop.Sort.UNLOCKED)
    Box(Modifier.fillMaxSize().background(Bamboo.IdleBottom)) {
        PlantPicker(true, shelf, coins = 140, onChoose = {}, onSort = {}, onBuy = {}, onDismiss = {})
    }
}

@Preview(widthDp = 140, heightDp = 180)
@Composable
private fun PlantCellPreview() {
    Box(Modifier.background(PickTone.Sheet).padding(8.dp)) { PlantCell(1, chosen = false, locked = PlantShop.offer(1)) {} }
}

@Preview(widthDp = 400, heightDp = 90)
@Composable
private fun BuyRowPreview() {
    Box(Modifier.background(PickTone.Sheet).padding(8.dp)) { BuyRow("Moonpetal", 200, short = 60, {}, {}) }
}

@Preview(widthDp = 120, heightDp = 60)
@Composable
private fun SortButtonPreview() {
    Box(Modifier.background(PickTone.Sheet)) { SortButton(PlantShop.Sort.RECENT) {} }
}

@Preview(widthDp = 200, heightDp = 40)
@Composable
private fun SectionPreview() {
    Box(Modifier.background(PickTone.Sheet)) { Section("My Plants") }
}

@Preview(widthDp = 400, heightDp = 200)
@Composable
private fun GridPreview() {
    Box(Modifier.background(PickTone.Sheet).padding(8.dp)) { Grid(listOf(0, 3)) { PlantCell(it, it == 0, null) {} } }
}
