package com.riziuzi.utho.ui

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.border
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.riziuzi.utho.alarm.AlarmScheduler

/** Xiaomi / Redmi / POCO phones have their own extra switches for apps that pop up by themselves. */
val isXiaomi: Boolean get() = Build.MANUFACTURER.lowercase() in setOf("xiaomi", "redmi", "poco")

fun canOpenOverApps(ctx: Context): Boolean = Settings.canDrawOverlays(ctx)

fun ignoresBatteryLimits(ctx: Context): Boolean =
    ctx.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(ctx.packageName)

/** Everything Android itself lets us check for the check-in pop-up to open on its own. */
fun notificationsAllowed(ctx: Context): Boolean = androidx.core.app.NotificationManagerCompat.from(ctx).areNotificationsEnabled()

/** Switches that were on after setup and were turned off in Android since (the number on the You tab). */
fun setupIssueCount(ctx: Context): Int = Needs.turnedOff(ctx).size

fun popupReady(ctx: Context): Boolean = notificationsAllowed(ctx) && !needsFullScreenPermission(ctx) && canOpenOverApps(ctx)

private fun open(ctx: Context, intent: Intent, fallback: Intent? = null) {
    runCatching { ctx.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.onFailure {
        fallback?.let { f -> runCatching { ctx.startActivity(f.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
    }
}

private fun appDetails(ctx: Context) = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}"))

/** Xiaomi's "Other permissions" page for this app (Show on lock screen, pop-up windows in background). */
fun openXiaomiPermissions(ctx: Context) = open(
    ctx,
    Intent("miui.intent.action.APP_PERM_EDITOR")
        .setClassName("com.miui.securitycenter", "com.miui.permcenter.permissions.PermissionsEditorActivity")
        .putExtra("extra_pkgname", ctx.packageName),
    appDetails(ctx),
)

/** Changes every time the screen comes back (e.g. from a settings page), so switches are looked at again. */
@Composable
fun rememberResumeTick(): Int {
    var refresh by remember { mutableIntStateOf(0) }
    val owner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) refresh++ }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    return refresh
}

/** Steps from Google's help page (support.google.com/android/?p=restricted_settings), with a button to the app's info page. */
@Composable
fun RestrictedHelp(openAppInfo: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(LocalUtho.current.n2)
            .padding(12.dp).testTag("restrictedHelp"),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            tr("Says \"App was denied access\"?", "\"App was denied access\" aa raha hai?"),
            fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
        )
        Muted(
            tr(
                "Android locks this switch for apps installed from a downloaded file. To unlock it:",
                "Download ki hui file se install hui apps ke liye Android yeh switch lock kar deta hai. Kholne ke liye:",
            ),
        )
        listOf(
            tr("Tap Open app info below.", "Neeche Open app info dabayein."),
            tr("Tap ⋮ (top right) › Allow restricted settings, and confirm with your screen lock.",
                "⋮ (upar daayein) › Allow restricted settings dabayein, aur screen lock se confirm karein."),
            tr("Come back here and tap Allow on Appear on top.", "Yahan wapas aakar Upar dikhe par Allow dabayein."),
        ).forEachIndexed { i, step ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${i + 1}.", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = cs.primary)
                Text(step, fontSize = 13.sp, color = cs.onSurfaceVariant)
            }
        }
        Muted(
            tr(
                "The ⋮ option shows up only after Android has said no once.",
                "⋮ wala option tabhi dikhta hai jab Android ek baar mana kar chuka ho.",
            ),
        )
        SmallTextButton(tr("Open app info", "App info kholein")) { openAppInfo() }
    }
}
