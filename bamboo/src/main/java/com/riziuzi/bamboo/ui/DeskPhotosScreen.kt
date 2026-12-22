package com.riziuzi.bamboo.ui

import android.graphics.BitmapFactory
import android.graphics.RectF
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.riziuzi.bamboo.desk.DeskPhotos
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private object PhotoTone {
    val Ground = Color(0xFF000000)
    val Cell = Color(0xFF101614)
    val Text = Color(0xFFB7C4BE)
    val Faint = Color(0xFF6A7772)
    val Seen = Color(0xFF9BE8A8)
    val Missed = Color(0xFFFF7468)
    val Unsure = Color(0xFF8A9590)
}

private val hourFmt = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)
private val dayFmt = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)

private fun dotOf(result: String) = when (result) {
    "yes" -> PhotoTone.Seen
    "no" -> PhotoTone.Missed
    else -> PhotoTone.Unsure
}

/** Every desk photo, read from the phone. They stay until you select them and delete them. */
@Composable
fun DeskPhotosScreen(onClose: () -> Unit) {
    val ctx = LocalContext.current
    var version by remember { mutableStateOf(0) }
    val photos by produceState(emptyList<DeskPhotos.Photo>(), version) { value = withContext(Dispatchers.IO) { DeskPhotos.all(ctx) } }
    DeskPhotosView(photos, onClose = onClose, onDelete = { times ->
        DeskPhotos.delete(ctx, times)
        version++
    })
}

/**
 * Every desk photo, newest first, grouped by day: the picture, its time, a dot (green = face found, red = no face,
 * grey = too dark or failed) and the face's outline where it was found. Black around them, for AMOLED screens.
 * Round 7: nothing is deleted by itself. Long-press a photo to select it (tap more, or a day's name for the whole
 * day), then the bin, twice, deletes the selected ones. A faint line says the photos stay on this phone and go to the
 * cloud only if you sync.
 */
@Composable
fun DeskPhotosView(
    photos: List<DeskPhotos.Photo>,
    onClose: () -> Unit,
    onDelete: (Set<Long>) -> Unit,
    zone: ZoneId = ZoneId.systemDefault(),
    startSelected: Set<Long> = emptySet(),
) {
    var open by remember { mutableStateOf<DeskPhotos.Photo?>(null) }
    var asking by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(startSelected) }
    val selecting = selected.isNotEmpty()
    val toggle = { t: Long -> selected = if (t in selected) selected - t else selected + t; asking = false }
    BackHandler {
        when {
            open != null -> open = null
            selecting -> { selected = emptySet(); asking = false }
            else -> onClose()
        }
    }
    val today = LocalDate.now(zone)
    val byDay = photos.groupBy { Instant.ofEpochMilli(it.timeMs).atZone(zone).toLocalDate() }

    Box(Modifier.fillMaxSize().background(PhotoTone.Ground).testTag("desk-photos")) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                if (selecting) {
                    Box(Modifier.size(48.dp).clip(CircleShape).clickable { selected = emptySet(); asking = false }, contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Close, contentDescription = "Stop selecting", tint = PhotoTone.Text, modifier = Modifier.size(22.dp))
                    }
                    Text("${selected.size}", fontSize = 18.sp, color = PhotoTone.Text, modifier = Modifier.testTag("desk-photos-count"))
                    Spacer(Modifier.weight(1f))
                    // Select all, or none when all are selected.
                    Box(
                        Modifier.size(48.dp).clip(CircleShape).clickable {
                            selected = if (selected.size == photos.size) emptySet() else photos.map { it.timeMs }.toSet()
                            asking = false
                        },
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Rounded.SelectAll, contentDescription = "Select all", tint = PhotoTone.Faint, modifier = Modifier.size(22.dp)) }
                    Box(
                        Modifier.size(48.dp).clip(CircleShape).clickable {
                            if (asking) { asking = false; onDelete(selected); selected = emptySet() } else asking = true
                        }.testTag("desk-photos-delete"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Rounded.DeleteOutline, contentDescription = if (asking) "Tap again to delete" else "Delete",
                            tint = if (asking) PhotoTone.Missed else PhotoTone.Text, modifier = Modifier.size(22.dp),
                        )
                    }
                } else {
                    Box(Modifier.size(48.dp).clip(CircleShape).clickable(onClick = onClose), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", tint = PhotoTone.Text, modifier = Modifier.size(22.dp))
                    }
                    Icon(Icons.Rounded.PhotoCamera, contentDescription = null, tint = PhotoTone.Faint, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.weight(1f))
                }
            }
            // Where the photos are: on this phone, and in the cloud only if you sync.
            Row(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 4.dp).testTag("desk-photos-cloud"), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.CloudOff, contentDescription = null, tint = PhotoTone.Faint, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(6.dp))
                Text("Photos are saved on the cloud server only if you sync them", fontSize = 11.sp, color = PhotoTone.Faint)
            }
            if (photos.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.PhotoCamera, contentDescription = "No desk photos yet", tint = PhotoTone.Cell, modifier = Modifier.size(56.dp))
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.navigationBarsPadding(),
                ) {
                    byDay.forEach { (day, list) ->
                        item(span = { GridItemSpan(maxLineSpan) }, key = "day-$day") {
                            val label = when (day) {
                                today -> "Today"
                                today.minusDays(1) -> "Yesterday"
                                else -> day.format(dayFmt)
                            }
                            // While selecting, the day's name selects (or unselects) that whole day.
                            val times = list.map { it.timeMs }.toSet()
                            Text(
                                label, fontSize = 12.sp, color = if (selecting && selected.containsAll(times)) PhotoTone.Seen else PhotoTone.Faint,
                                modifier = Modifier.clickable(enabled = selecting) {
                                    selected = if (selected.containsAll(times)) selected - times else selected + times
                                    asking = false
                                }.padding(top = 14.dp, bottom = 2.dp),
                            )
                        }
                        items(list, key = { it.timeMs }) { p ->
                            PhotoCell(
                                p, zone, picked = p.timeMs in selected, selecting = selecting,
                                onClick = { if (selecting) toggle(p.timeMs) else open = p },
                                onLongClick = { toggle(p.timeMs) },
                            )
                        }
                    }
                }
            }
        }

        AnimatedVisibility(open != null, enter = fadeIn(tween(220)), exit = fadeOut(tween(180))) {
            val p = open ?: return@AnimatedVisibility
            Box(Modifier.fillMaxSize().background(PhotoTone.Ground).clickable { open = null }.testTag("desk-photo-full"), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    PhotoFrame(p, Modifier.fillMaxWidth().aspectRatio(3f / 4f), corner = 0.dp, sample = 1)
                    Spacer(Modifier.height(16.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(dotOf(p.result)))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            Instant.ofEpochMilli(p.timeMs).atZone(zone).let { "${it.toLocalDate().format(dayFmt)} · ${it.format(hourFmt)}" },
                            fontSize = 14.sp, color = PhotoTone.Text, fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }
        }
    }
}

/** One photo in the grid. Selected, it shrinks a little behind a green ring with a ✓; while selecting, the others show an empty ring. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PhotoCell(p: DeskPhotos.Photo, zone: ZoneId, picked: Boolean, selecting: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    val inset by animateDpAsState(if (picked) 6.dp else 0.dp, tween(180), label = "pick")
    Column(Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick).testTag("desk-photo")) {
        Box(Modifier.fillMaxWidth().aspectRatio(3f / 4f)) {
            PhotoFrame(p, Modifier.fillMaxSize().padding(inset), corner = 10.dp, sample = 3)
            if (selecting) {
                Box(
                    Modifier.align(Alignment.TopEnd).padding(6.dp).size(20.dp).clip(CircleShape)
                        .background(if (picked) PhotoTone.Seen else Color.Black.copy(alpha = 0.35f))
                        .border(1.5.dp, if (picked) PhotoTone.Seen else Color.White.copy(alpha = 0.8f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) { if (picked) Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.Black, modifier = Modifier.size(14.dp)) }
            }
        }
        Row(Modifier.padding(top = 5.dp, start = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(6.dp).clip(CircleShape).background(dotOf(p.result)))
            Spacer(Modifier.width(6.dp))
            Text(Instant.ofEpochMilli(p.timeMs).atZone(zone).format(hourFmt), fontSize = 11.sp, color = PhotoTone.Text)
        }
    }
}

/** The photo (decoded off the main thread), with the face's outline drawn over it. */
@Composable
private fun PhotoFrame(p: DeskPhotos.Photo, modifier: Modifier, corner: androidx.compose.ui.unit.Dp, sample: Int) {
    val img by produceState<ImageBitmap?>(null, p.file, sample) {
        val f: File = p.file ?: return@produceState
        value = withContext(Dispatchers.IO) {
            runCatching { BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap() }.getOrNull()
        }
    }
    Box(modifier.clip(RoundedCornerShape(corner)).background(PhotoTone.Cell)) {
        img?.let { Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
        val face = p.face
        if (face != null) {
            Canvas(Modifier.fillMaxSize()) {
                val sw = 1.5.dp.toPx()
                drawRoundRect(
                    PhotoTone.Seen.copy(alpha = 0.9f),
                    topLeft = Offset(face.left * size.width, face.top * size.height),
                    size = Size(face.width() * size.width, face.height() * size.height),
                    cornerRadius = CornerRadius(6.dp.toPx()),
                    style = Stroke(sw),
                )
            }
        }
    }
}

@Preview(widthDp = 360, heightDp = 640)
@Composable
private fun DeskPhotosViewPreview() {
    val now = 1_765_800_000_000L
    val photos = listOf(
        DeskPhotos.Photo(now, "yes", "b1", null, RectF(0.3f, 0.25f, 0.62f, 0.5f)),
        DeskPhotos.Photo(now - 900_000, "no", "b1", null, null),
        DeskPhotos.Photo(now - 1_800_000, "yes", "b1", null, RectF(0.35f, 0.3f, 0.6f, 0.52f)),
        DeskPhotos.Photo(now - 86_400_000, "dark", "b0", null, null),
    )
    DeskPhotosView(photos, onClose = {}, onDelete = {})
}

@Preview(widthDp = 360, heightDp = 640)
@Composable
private fun DeskPhotosSelectingPreview() {
    val now = 1_765_800_000_000L
    val photos = listOf(
        DeskPhotos.Photo(now, "yes", "b1", null, RectF(0.3f, 0.25f, 0.62f, 0.5f)),
        DeskPhotos.Photo(now - 900_000, "no", "b1", null, null),
        DeskPhotos.Photo(now - 1_800_000, "yes", "b1", null, null),
    )
    DeskPhotosView(photos, onClose = {}, onDelete = {}, startSelected = setOf(now, now - 900_000))
}
