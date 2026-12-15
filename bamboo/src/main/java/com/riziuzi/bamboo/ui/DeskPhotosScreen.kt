package com.riziuzi.bamboo.ui

import android.graphics.BitmapFactory
import android.graphics.RectF
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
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

/** The desk photos of the last week, read from the phone; the bin clears them all. */
@Composable
fun DeskPhotosScreen(onClose: () -> Unit) {
    val ctx = LocalContext.current
    var version by remember { mutableStateOf(0) }
    val photos by produceState(emptyList<DeskPhotos.Photo>(), version) { value = withContext(Dispatchers.IO) { DeskPhotos.all(ctx) } }
    DeskPhotosView(photos, onClose = onClose, onClear = {
        DeskPhotos.clear(ctx)
        version++
    })
}

/**
 * Every desk photo, newest first, grouped by day: the picture, its time, a dot (green = face found, red = no face,
 * grey = too dark or failed) and the face's outline where it was found. Black around them, for AMOLED screens.
 */
@Composable
fun DeskPhotosView(photos: List<DeskPhotos.Photo>, onClose: () -> Unit, onClear: () -> Unit, zone: ZoneId = ZoneId.systemDefault()) {
    var open by remember { mutableStateOf<DeskPhotos.Photo?>(null) }
    var asking by remember { mutableStateOf(false) }
    BackHandler { if (open != null) open = null else onClose() }
    val today = LocalDate.now(zone)
    val byDay = photos.groupBy { Instant.ofEpochMilli(it.timeMs).atZone(zone).toLocalDate() }

    Box(Modifier.fillMaxSize().background(PhotoTone.Ground).testTag("desk-photos")) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(48.dp).clip(CircleShape).clickable(onClick = onClose), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", tint = PhotoTone.Text, modifier = Modifier.size(22.dp))
                }
                Icon(Icons.Rounded.PhotoCamera, contentDescription = null, tint = PhotoTone.Faint, modifier = Modifier.size(18.dp))
                Spacer(Modifier.weight(1f))
                if (photos.isNotEmpty()) {
                    Box(
                        Modifier.size(48.dp).clip(CircleShape).clickable { if (asking) { asking = false; onClear() } else asking = true }
                            .testTag("desk-photos-clear"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Rounded.DeleteOutline, contentDescription = if (asking) "Tap again to delete all" else "Delete all",
                            tint = if (asking) PhotoTone.Missed else PhotoTone.Faint, modifier = Modifier.size(22.dp),
                        )
                    }
                }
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
                            Text(label, fontSize = 12.sp, color = PhotoTone.Faint, modifier = Modifier.padding(top = 14.dp, bottom = 2.dp))
                        }
                        items(list, key = { it.timeMs }) { p -> PhotoCell(p, zone) { open = p } }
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

@Composable
private fun PhotoCell(p: DeskPhotos.Photo, zone: ZoneId, onClick: () -> Unit) {
    Column(Modifier.clickable(onClick = onClick).testTag("desk-photo")) {
        PhotoFrame(p, Modifier.fillMaxWidth().aspectRatio(3f / 4f), corner = 10.dp, sample = 3)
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
    DeskPhotosView(photos, onClose = {}, onClear = {})
}
