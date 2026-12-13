package com.riziuzi.utho.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.riziuzi.utho.camera.PhotoTest
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val timeFmt = DateTimeFormatter.ofPattern("HH:mm:ss")

/** Settings > Lab: can Utho take a photo with the screen off and the phone locked? */
@Composable
fun PhotoTestCard() {
    val ctx = LocalContext.current
    val tick = rememberTick()
    val r = remember(tick) { PhotoTest.read(ctx) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val running = r.running && !r.stale(now)
    LaunchedEffect(running) {
        while (running) {
            now = System.currentTimeMillis()
            delay(250)
        }
    }
    val askCamera = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) PhotoTest.start(ctx)
    }

    CardBox(Modifier.testTag("photoTest")) {
        Text(tr("Screen-off photo test", "Screen band photo test"), fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        Muted(
            tr(
                "Tap Start, then press the power button to turn the screen off. After 5 seconds Utho tries to take one photo with the front camera. Then open this page again to see the result.",
                "Start dabayein, phir power button se screen band kar dein. 5 second baad Utho front camera se ek photo lene ki koshish karega. Phir yeh page dobara kholkar result dekhein.",
            ),
        )
        if (running) {
            val left = ((r.dueAt - now + 999) / 1000).coerceAtLeast(0)
            Text(
                if (left > 0) tr("Photo in $left s. Turn the screen off now.", "$left s mein photo. Ab screen band karein.")
                else tr("Taking the photo…", "Photo le raha hai…"),
                fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.testTag("photoTestCountdown"),
            )
        } else {
            BigButton(
                tr("Start test (photo in 5 s)", "Test shuru karein (5 s mein photo)"),
                onClick = {
                    if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) PhotoTest.start(ctx)
                    else askCamera.launch(Manifest.permission.CAMERA)
                },
                modifier = Modifier.testTag("photoTestStart"),
            )
        }

        if (r.stale(now)) {
            Divider()
            Text(tr("No result", "Koi result nahi"), fontSize = 17.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.error)
            Muted(
                tr(
                    "The phone closed Utho before the photo. On OnePlus: lock Utho in Recent apps and set its battery to \"Don't optimize\", then try again.",
                    "Photo se pehle phone ne Utho band kar diya. OnePlus par: Recent apps mein Utho ko lock karein aur battery mein \"Don't optimize\" chunein, phir dobara try karein.",
                ),
            )
        } else if (r.at > 0 && !running) {
            Divider()
            val at = Instant.ofEpochMilli(r.at).atZone(ZoneId.systemDefault()).format(timeFmt)
            Text(
                if (r.ok) tr("✓ Photo taken at $at", "✓ Photo aa gayi, $at par") else tr("✗ No photo at $at", "✗ Photo nahi aayi, $at par"),
                fontSize = 18.sp, fontWeight = FontWeight.Bold,
                color = if (r.ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                modifier = Modifier.testTag("photoTestResult"),
            )
            ResultLine(
                tr("Screen at that moment", "Us waqt screen"),
                if (r.screenOff) tr("Off", "Band") else tr("On", "Chalu"),
            )
            ResultLine(
                tr("Phone locked", "Phone locked"),
                if (r.locked) tr("Yes", "Haan") else tr("No", "Nahi"),
            )
            if (r.tookMs > 0) ResultLine(tr("Camera took", "Camera ne liya"), String.format("%.1f s", r.tookMs / 1000.0))
            if (r.brightness >= 0) ResultLine(tr("Photo brightness", "Photo ki roshni"), "${r.brightness} / 255")
            if (!r.screenOff) {
                Muted(tr("The screen was still on, so this doesn't answer the question yet. Try again and turn it off sooner.", "Screen abhi chalu thi, isliye yeh test poora nahi hua. Dobara karein aur screen jaldi band karein."))
            }
            if (r.ok && r.brightness in 0..7) {
                Muted(tr("The photo is almost black: the phone may have blocked the camera, or the room is dark.", "Photo lagbhag kaali hai: ya to phone ne camera rok diya, ya kamra andhera hai."))
            }
            if (r.message.isNotBlank()) Muted(r.message, Modifier.testTag("photoTestMessage"))
            val thumb = remember(r.file) { r.file?.let { PhotoTest.thumbnail(it) } }
            thumb?.let {
                Image(
                    it.asImageBitmap(), contentDescription = tr("Test photo", "Test photo"),
                    modifier = Modifier.fillMaxWidth().height(260.dp).clip(RoundedCornerShape(12.dp)),
                    contentScale = ContentScale.Crop,
                )
            }
            TextButton(onClick = { PhotoTest.clear(ctx) }, modifier = Modifier.testTag("photoTestDelete")) {
                Text(tr("Delete test photo", "Test photo delete karein"), color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold)
            }
        }
        Muted(tr("Only the latest test photo is kept, inside Utho on this phone.", "Sirf aakhri test photo rakhi jaati hai, isi phone par Utho ke andar."))
    }
}

@Composable
private fun ResultLine(label: String, value: String) {
    Row {
        Text(label, fontSize = 15.sp, modifier = Modifier.weight(1f))
        Text(value, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    }
}
