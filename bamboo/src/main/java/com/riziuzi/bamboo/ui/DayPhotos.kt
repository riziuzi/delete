package com.riziuzi.bamboo.ui

import kotlinx.coroutines.launch
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.riziuzi.bamboo.desk.DeskPhotos
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/*
 * Round 15: the Desk photos section is gone. Its photos live where you already look: the photo calendar under Habit
 * Analytics › Month, a half hour on the Day strip, and the home's camera bubble (today's photos). Nothing here deletes
 * a photo: ✕ only closes, and every photo stays on the phone.
 */

/** Previews and frames have no photo files: with this on, a missing file is drawn as a sample desk photo. */
val LocalSamplePhotos = staticCompositionLocalOf { false }

/** Small decoded photos, kept so flipping the month back and forth doesn't read them from the disk again. */
private object PhotoCache {
    val lru = LruCache<String, ImageBitmap>(240)
}

private val sheetDayFmt = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)
private val photoTimeFmt = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)

/** The half hour a photo falls in (9:07 → 9:00). */
internal fun slotOf(timeMs: Long, zone: ZoneId): LocalTime {
    val t = Instant.ofEpochMilli(timeMs).atZone(zone).toLocalTime()
    return LocalTime.of(t.hour, if (t.minute < 30) 0 else 30)
}

/** "9:00 – 9:30". */
internal fun slotLabel(start: LocalTime): String {
    fun h12(t: LocalTime) = "${if (t.hour % 12 == 0) 12 else t.hour % 12}:${t.minute.toString().padStart(2, '0')}"
    return "${h12(start)} – ${h12(start.plusMinutes(30))}"
}

/**
 * A desk photo, read off the main thread at 1/[sample] size. A photo with no file (too dark, or the camera failed)
 * shows the desk drawn quietly; [drawn] always draws a sample photo (the empty month's animation).
 */
@Composable
fun DeskPhotoImage(p: DeskPhotos.Photo, modifier: Modifier = Modifier, sample: Int = 4, drawn: Boolean = false) {
    val key = p.file?.let { "${it.path}@$sample" }
    val img by produceState(key?.let { PhotoCache.lru.get(it) }, key) {
        val f = p.file ?: return@produceState
        if (value != null) return@produceState
        value = withContext(Dispatchers.IO) {
            runCatching { BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap() }.getOrNull()
        }?.also { PhotoCache.lru.put(key!!, it) }
    }
    Box(modifier.clipToBounds()) {
        val i = img
        when {
            drawn || (p.file == null && LocalSamplePhotos.current) -> SampleDeskPhoto(p.timeMs, seen = p.result != "no")
            i != null -> Image(i, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            p.file != null -> Box(Modifier.fillMaxSize().background(Color(0xFF1C2422)))
            else -> DeskDrawing()
        }
    }
}

/** For previews, frames and the empty month: a desk photo drawn by hand, someone at the desk (or the empty chair). */
@Composable
internal fun SampleDeskPhoto(seed: Long, seen: Boolean = true) {
    val look = remember(seed) {
        val r = java.util.Random(seed * 31 + 7)
        fun pick(vararg c: Long) = Color(c[r.nextInt(c.size)])
        val wall = r.nextInt(4)
        SampleLook(
            Color(longArrayOf(0xFFD8D2C4, 0xFFCDD6D2, 0xFFD6CFC8, 0xFFC9D0D9)[wall]), Color(longArrayOf(0xFFB9B1A0, 0xFFA9B6B0, 0xFFB3A79D, 0xFFA4ADB9)[wall]),
            pick(0xFF5B6F8A, 0xFF7A5C4F, 0xFF4F6B5A, 0xFF8A8F96, 0xFF6B5B7A, 0xFF3F5566), pick(0xFFC99B7A, 0xFFA57A5C, 0xFFE0B896, 0xFF8C6248),
            pick(0xFF2A211C, 0xFF3B2A20, 0xFF1E1B1A, 0xFF4A3426), r.nextFloat(), r.nextFloat(),
        )
    }
    val skin = look.skin
    Canvas(Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        drawRect(Brush.verticalGradient(listOf(look.wallTop, look.wallFoot)))
        // Window light from one side.
        val lx = if (look.light > 0.5f) w * 0.85f else w * 0.15f
        drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.55f), Color.Transparent), Offset(lx, h * 0.12f), w * 0.8f), w * 0.8f, Offset(lx, h * 0.12f))
        val cx = w * (0.42f + look.lean * 0.16f)
        if (seen) {
            drawRoundRect(look.shirt, Offset(cx - w * 0.36f, h * 0.6f), Size(w * 0.72f, h * 0.5f), CornerRadius(w * 0.24f))
            drawRect(Color(skin.red * 0.86f, skin.green * 0.86f, skin.blue * 0.86f), Offset(cx - w * 0.065f, h * 0.48f), Size(w * 0.13f, h * 0.14f))
            drawOval(skin, Offset(cx - w * 0.15f, h * 0.27f), Size(w * 0.3f, h * 0.25f))
            drawArc(look.hair, 180f, 180f, true, Offset(cx - w * 0.16f, h * 0.245f), Size(w * 0.32f, h * 0.17f))
        } else {
            // The empty chair.
            drawRoundRect(Color(0xFF6E6A66), Offset(w * 0.3f, h * 0.52f), Size(w * 0.4f, h * 0.34f), CornerRadius(w * 0.07f))
            drawRoundRect(Color(0xFF85807B), Offset(w * 0.34f, h * 0.56f), Size(w * 0.32f, h * 0.24f), CornerRadius(w * 0.05f))
        }
        // The desk's edge, and a book on it.
        drawRect(Color(0xFF8B7B68), Offset(0f, h * 0.86f), Size(w, h * 0.14f))
        drawRect(Color(0xFFF3EFE6), Offset(w * 0.58f, h * 0.84f), Size(w * 0.3f, h * 0.05f))
    }
}

private class SampleLook(val wallTop: Color, val wallFoot: Color, val shirt: Color, val skin: Color, val hair: Color, val lean: Float, val light: Float)

/**
 * One day's desk photos, by half hour, in a sheet (round 11's pick: "Photos on the half hours"). Tap one and it comes
 * up big; swipe sideways for the next, or delete it there. [day] null = closed.
 */
@Composable
fun DayPhotosSheet(
    day: LocalDate?,
    photos: List<DeskPhotos.Photo>,
    onDismiss: () -> Unit,
    zone: ZoneId = ZoneId.systemDefault(),
    startViewer: Int = -1,
) {
    // Keep the day while the sheet slides away.
    var shown by remember { mutableStateOf(day) }
    if (day != null && day != shown) shown = day
    var viewer by remember(day) { mutableIntStateOf(startViewer) }
    val list = remember(photos) { photos.sortedBy { it.timeMs } }
    Box(Modifier.fillMaxSize()) {
        CalmSheet(day != null, onDismiss, color = Bamboo.Card) {
            val d = shown ?: return@CalmSheet
            Column(
                Modifier.fillMaxWidth().heightIn(max = 560.dp).verticalScroll(rememberScrollState())
                    .padding(start = 20.dp, end = 20.dp, bottom = 22.dp).navigationBarsPadding().testTag("day-photos"),
            ) {
                Text(d.format(sheetDayFmt), fontSize = 18.sp, color = Bamboo.Ink)
                Text(
                    if (list.isEmpty()) "No photos on this day" else "${list.size} photo${if (list.size == 1) "" else "s"}",
                    fontSize = 13.sp, color = Bamboo.InkSoft,
                )
                Spacer(Modifier.height(10.dp))
                list.groupBy { slotOf(it.timeMs, zone) }.forEach { (start, ps) ->
                    Row(Modifier.padding(vertical = 5.dp)) {
                        Text(slotLabel(start), fontSize = 12.sp, color = Bamboo.InkSoft, modifier = Modifier.width(86.dp).padding(top = 3.dp))
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            ps.forEach { p ->
                                val i = list.indexOf(p)
                                Box {
                                    DeskPhotoImage(
                                        p, Modifier.size(54.dp, 72.dp).clip(RoundedCornerShape(8.dp)).clickable { viewer = i }.testTag("day-photo"),
                                        sample = 2,
                                    )
                                    // Nobody in the photo: a small red dot.
                                    if (p.result == "no") Box(Modifier.align(Alignment.TopEnd).padding(4.dp).size(7.dp).clip(CircleShape).background(Color(0xFFFF7468)))
                                    // Round 15: the morning photo (taken by the alarm): a small warm sun.
                                    if (p.result == MORNING) Box(Modifier.align(Alignment.TopEnd).padding(4.dp).size(8.dp).clip(CircleShape).background(Color(0xFFFFC46B)))
                                }
                            }
                        }
                    }
                }
            }
        }
        AnimatedVisibility(viewer >= 0 && day != null, enter = fadeIn(tween(220)), exit = fadeOut(tween(180))) {
            PhotoViewer(list, viewer.coerceIn(0, (list.size - 1).coerceAtLeast(0)), zone, onClose = { viewer = -1 })
        }
        if (viewer >= 0 && day != null) BackHandler { viewer = -1 }
    }
}

/** Round 15: what a photo taken by the alarm (the morning photo) is kept as, among the desk photos. */
const val MORNING = "morning"

/** The photos big, one at a time: swipe sideways, ✕ closes. Its time below, and a word when nobody was there. "Delete" asks once. */
@Composable
fun PhotoViewer(all: List<DeskPhotos.Photo>, start: Int, zone: ZoneId, onClose: () -> Unit) {
    val ctx = LocalContext.current
    var gone by remember { mutableStateOf(emptySet<DeskPhotos.Photo>()) }
    var sure by remember { mutableStateOf(false) }
    val photos = all.filter { it !in gone }
    if (photos.isEmpty()) { LaunchedEffect(Unit) { onClose() }; return }
    val pager = rememberPagerState(start.coerceIn(0, photos.size - 1)) { photos.size }
    Box(
        Modifier.fillMaxSize().background(Color.Black)
            // Takes the taps so nothing behind is pressed through it (without merging what it shows into one button).
            .pointerInput(Unit) { detectTapGestures { } }
            .testTag("photo-viewer"),
    ) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Box(Modifier.fillMaxWidth().height(56.dp)) {
                Box(
                    Modifier.align(Alignment.CenterStart).padding(start = 4.dp).size(48.dp).clip(CircleShape).clickable(onClick = onClose).testTag("photo-viewer-close"),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(22.dp)) }
                Text(
                    "${pager.currentPage + 1} / ${photos.size}", fontSize = 14.sp, color = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.align(Alignment.Center).testTag("photo-viewer-count"),
                )
                Box(
                    Modifier.align(Alignment.CenterEnd).padding(end = 8.dp).height(48.dp).clip(CircleShape).clickable { sure = true }.padding(horizontal = 14.dp).testTag("photo-delete"),
                    contentAlignment = Alignment.Center,
                ) { Text("Delete", fontSize = 15.sp, color = Color.White.copy(alpha = 0.85f)) }
            }
            HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(horizontal = 10.dp), pageSpacing = 10.dp) { i ->
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    DeskPhotoImage(photos[i], Modifier.fillMaxWidth().aspectRatio(3f / 4f).clip(RoundedCornerShape(10.dp)), sample = 1)
                }
            }
            val p = photos[pager.currentPage.coerceIn(0, photos.size - 1)]
            Column(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                val note = when (p.result) { "no" -> " · nobody in the photo"; "dark" -> " · too dark to see"; MORNING -> " · morning"; else -> "" }
                Text(
                    Instant.ofEpochMilli(p.timeMs).atZone(zone).format(photoTimeFmt).lowercase(Locale.ENGLISH) + note,
                    fontSize = 13.sp, color = Color.White.copy(alpha = 0.8f),
                )
                if (photos.size in 2..14) {
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        photos.indices.forEach { k ->
                            Box(Modifier.size(5.dp).clip(CircleShape).background(Color.White.copy(alpha = if (k == pager.currentPage) 1f else 0.3f)))
                        }
                    }
                }
            }
        }
    }
    if (sure) {
        val p = photos[pager.currentPage.coerceIn(0, photos.size - 1)]
        DeleteSure("Delete this photo?", onNo = { sure = false }) {
            sure = false
            gone = gone + p
            forgetPhotos()
            com.riziuzi.bamboo.focus.CheckIns.scope.launch(Dispatchers.IO) { DeskPhotos.delete(ctx.applicationContext, p) }
        }
    }
}

/** A deleted photo is not shown from the memory of this page either. */
internal fun forgetPhotos() = PhotoCache.lru.evictAll()

/** Deleting cannot be undone, so it is asked once. Study minutes and coins do not change. */
@Composable
internal fun DeleteSure(question: String, onNo: () -> Unit, onYes: () -> Unit) {
    AlertDialog(
        onDismissRequest = onNo, containerColor = Bamboo.Card,
        title = { Text(question, fontSize = 19.sp, color = Bamboo.Ink) },
        text = { Text("Your study minutes and coins stay.", fontSize = 15.sp, color = Bamboo.InkSoft) },
        confirmButton = { TextButton(onClick = onYes, modifier = Modifier.testTag("delete-yes")) { Text("Delete", color = Color(0xFFD64B3F)) } },
        dismissButton = { TextButton(onClick = onNo, modifier = Modifier.testTag("delete-no")) { Text("Keep", color = Bamboo.Ink) } },
    )
}

@Preview
@Composable
private fun DeleteSurePreview() { DeleteSure("Delete this photo?", {}, {}) }

/** Sample photos for one day (previews and frames): [n] photos from 9 am, on the half hours. */
internal fun sampleDayPhotos(day: LocalDate, zone: ZoneId, n: Int): List<DeskPhotos.Photo> {
    val starts = listOf(9 * 60 + 4, 9 * 60 + 21, 9 * 60 + 38, 10 * 60 + 2, 10 * 60 + 33, 14 * 60 + 6, 14 * 60 + 24, 14 * 60 + 51, 16 * 60 + 12)
    return (0 until n).map { k ->
        val m = starts[k % starts.size] + (k / starts.size) * 7
        val t = day.atStartOfDay(zone).plusMinutes(m.toLong()).toInstant().toEpochMilli()
        DeskPhotos.Photo(t, if ((day.dayOfMonth + k) % 9 == 4) "no" else "yes", null, null, null)
    }
}

@Preview(widthDp = 400, heightDp = 860)
@Composable
private fun DayPhotosSheetPreview() {
    val zone = ZoneId.of("Asia/Kolkata")
    val day = LocalDate.of(2026, 12, 22)
    androidx.compose.runtime.CompositionLocalProvider(LocalSamplePhotos provides true) {
        Box(Modifier.fillMaxSize().background(Bamboo.Paper)) {
            DayPhotosSheet(day, sampleDayPhotos(day, zone, 7), onDismiss = {}, zone = zone)
        }
    }
}

@Preview(widthDp = 400, heightDp = 860)
@Composable
private fun PhotoViewerPreview() {
    val zone = ZoneId.of("Asia/Kolkata")
    androidx.compose.runtime.CompositionLocalProvider(LocalSamplePhotos provides true) {
        PhotoViewer(sampleDayPhotos(LocalDate.of(2026, 12, 22), zone, 4), start = 1, zone = zone, onClose = {})
    }
}
