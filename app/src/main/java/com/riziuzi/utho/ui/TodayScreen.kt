package com.riziuzi.utho.ui

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.riziuzi.utho.alarm.AlarmScheduler
import com.riziuzi.utho.alarm.Notifications
import com.riziuzi.utho.core.JournalWriter
import com.riziuzi.utho.core.Lang
import com.riziuzi.utho.data.Exams
import com.riziuzi.utho.data.Prefs
import com.riziuzi.utho.data.Store
import com.riziuzi.utho.data.Summaries
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Starts a study session: saves it, shows the timer notification, plans the first voice check-in. */
fun beginStudy(ctx: Context, subject: String) {
    // Desk checks belong to one session (a stopped one may still be looking for you): a new start ends them.
    com.riziuzi.utho.camera.DeskCheck.stop(ctx)
    val s = Store.get(ctx).startSession(subject)
    // A "Study stopped" notice from before is out of date now, and so is answering it.
    Notifications.cancel(ctx, Notifications.ID_STUDY)
    com.riziuzi.utho.alarm.CheckIns.clearWaiting(ctx)
    Notifications.showSession(ctx, s)
    AlarmScheduler.scheduleNextCheckIn(ctx, s.startMs)
    com.riziuzi.utho.alarm.Breaks.clear(ctx)
    com.riziuzi.utho.alarm.FaceUpTip.schedule(ctx, s.startMs)
    com.riziuzi.utho.alarm.PhoneWatch.schedule(ctx, s.startMs)
}

fun endStudy(ctx: Context) {
    com.riziuzi.utho.data.PhoneUse.refresh(ctx)
    val store = Store.get(ctx)
    store.activeSession()?.let { s ->
        // You stopped it yourself, so you were there: a check-in still waiting is simply dropped.
        s.checkIns.filter { it.kind == com.riziuzi.utho.core.CheckInKind.MISSED }.forEach { store.removeCheckIn(it.timeMs) }
        store.endSession(s.id)
    }
    com.riziuzi.utho.camera.DeskCheck.stop(ctx)
    com.riziuzi.utho.alarm.FaceUpTip.cancel(ctx)
    com.riziuzi.utho.alarm.PhoneWatch.cancel(ctx)
    AlarmScheduler.cancelCheckIn(ctx)
    AlarmScheduler.cancelDeadline(ctx)
    Notifications.cancel(ctx, Notifications.ID_SESSION)
    Notifications.cancel(ctx, Notifications.ID_CHECKIN)
    Notifications.cancel(ctx, Notifications.ID_AUTOSTART)
}

fun needsFullScreenPermission(ctx: Context): Boolean =
    Build.VERSION.SDK_INT >= 34 && !ctx.getSystemService(NotificationManager::class.java).canUseFullScreenIntent()

fun openFullScreenSettings(ctx: Context) {
    if (Build.VERSION.SDK_INT >= 34) {
        runCatching {
            ctx.startActivity(
                Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:${ctx.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }
}

fun formatElapsed(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d:%02d".format(total / 3600, (total / 60) % 60, total % 60)
}

