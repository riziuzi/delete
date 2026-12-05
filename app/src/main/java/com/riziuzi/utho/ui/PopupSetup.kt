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

/** How many phone switches still need turning on (the number on the You tab). */
fun setupIssueCount(ctx: Context): Int = listOf(
    notificationsAllowed(ctx),
    !needsFullScreenPermission(ctx),
    canOpenOverApps(ctx),
    ignoresBatteryLimits(ctx),
).count { !it }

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

/**
 * Make the check-in pop-up open by itself: a list of the phone switches it needs, each with a tick when on
 * (where Android lets us check) and a button to the right settings page, plus a test.
 */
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

@Composable
fun PopupSetupScreen(nav: Nav) {
    val ctx = LocalContext.current
    val c = LocalUtho.current
    val refresh = rememberResumeTick()
    val mic = remember(refresh) { ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED }
    val notifications = remember(refresh) { notificationsAllowed(ctx) }
    val fullScreen = remember(refresh) { !needsFullScreenPermission(ctx) }
    val overApps = remember(refresh) { canOpenOverApps(ctx) }
    val battery = remember(refresh) { ignoresBatteryLimits(ctx) }
    val fixes = remember(refresh) { setupIssueCount(ctx) }
    var testing by remember { mutableStateOf(false) }
    var tileMsg by remember { mutableStateOf<String?>(null) }
    var micAsked by remember { mutableIntStateOf(0) }
    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { micAsked++ }
    val added = tr("Added. Pull down the panel to find it.", "Jud gaya. Panel neeche kheenchkar dekhein.")
    val notAdded = tr("Not added. You can add it from the panel's edit (pencil) button.", "Nahi juda. Panel ke edit (pencil) button se jod sakte hain.")

    ScreenScaffold(
        title = tr("Phone setup", "Phone setup"), onBack = { nav.back() },
        sub = when (fixes) {
            0 -> tr("All set", "Sab ready")
            1 -> tr("1 thing to fix", "1 cheez theek karni hai")
            else -> tr("$fixes things to fix", "$fixes cheezein theek karni hain")
        },
    ) {
        Text(
            tr(
                "Utho works on the lock screen only when these are on. Fix opens the right Android page; come back and it turns green.",
                "Utho lock screen par tabhi chalta hai jab yeh on hon. Fix dabane se sahi Android page khulta hai; wapas aaiye, hara ho jaayega.",
            ),
            fontSize = 15.sp, lineHeight = 22.sp, color = c.body, modifier = Modifier.padding(horizontal = 4.dp),
        )
        UGroup {
            SetupRow(mic, UIcons.mic, tr("Microphone", "Microphone"), tr("To hear your check-in answers", "Check-in ke jawaab sunne ke liye"), "setup-mic", first = true) {
                if (micAsked == 0) micLauncher.launch(android.Manifest.permission.RECORD_AUDIO) else open(ctx, appDetails(ctx))
            }
            SetupRow(notifications, UIcons.bell, tr("Notifications", "Notifications"), tr("To show study time and missed check-ins", "Padhai ka time aur missed check-in dikhane ke liye"), "setup-notifications") {
                open(ctx, Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName), appDetails(ctx))
            }
            SetupRow(true, UIcons.alarm, tr("Alarms", "Alarms"), tr("To wake you and to ask on time", "Uthane aur time par poochhne ke liye"), "setup-alarms") {}
            if (Build.VERSION.SDK_INT >= 34) {
                SetupRow(fullScreen, UIcons.lock, tr("Show on the lock screen", "Lock screen par dikhe"), tr("So a check-in opens without unlocking", "Taaki check-in bina unlock kiye khule"), "setup-fullscreen") {
                    openFullScreenSettings(ctx)
                }
            }
            SetupRow(overApps, UIcons.flip, tr("Appear on top", "Upar dikhe"), tr("Opens by itself while you're using the phone", "Phone chalate waqt bhi apne aap khule"), "setup-overlay") {
                open(ctx, Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${ctx.packageName}")), appDetails(ctx))
            }
            // Android 13+ blocks this switch for apps installed from a downloaded APK ("App was denied access")
            // until "Allow restricted settings" is turned on in the app's info page.
            if (!overApps && Build.VERSION.SDK_INT >= 33) Box(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp)) { RestrictedHelp { open(ctx, appDetails(ctx)) } }
            // Google Play doesn't allow the one-tap "Allow" pop-up for this, so Utho opens the list instead.
            SetupRow(
                battery, UIcons.leaf, tr("Battery saver", "Battery saver"),
                tr(
                    "So Android does not stop Utho while you study. In the list pick “All apps”, tap Utho, choose “Don’t optimize”.",
                    "Taaki padhai ke beech Android Utho band na kare. List mein “All apps” chunein, Utho dabaiye, “Don’t optimize” chunein.",
                ),
                "setup-battery",
            ) { open(ctx, Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS), appDetails(ctx)) }
            if (isXiaomi) {
                SetupRow(
                    null, UIcons.lock, tr("Xiaomi: two more switches", "Xiaomi: do aur switch"),
                    tr(
                        "In \"Other permissions\" turn on \"Show on lock screen\" and \"Display pop-up windows while running in the background\".",
                        "\"Other permissions\" mein \"Show on lock screen\" aur \"Display pop-up windows while running in the background\" on karein.",
                    ),
                    "setup-xiaomi",
                ) { openXiaomiPermissions(ctx) }
            }
            if (Build.VERSION.SDK_INT >= 33) {
                URow(
                    tr("Utho button in the pull-down panel", "Pull-down panel mein Utho button"),
                    sub = tileMsg ?: tr("Start or stop with one tap", "Ek tap se shuru ya band"), minHeight = 68.dp,
                    lead = { UIconTile(UIcons.sun, size = 40.dp) },
                    onClick = { StudyTileService.askToAdd(ctx) { ok -> tileMsg = if (ok) added else notAdded } },
                    modifier = Modifier.testTag("setup-tile"),
                    trailing = {
                        Box(Modifier.height(32.dp).clip(RoundedCornerShape(16.dp)).border(1.dp, c.afill, RoundedCornerShape(16.dp)).padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                            Text(tr("Add", "Jodein"), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = c.atext)
                        }
                    },
                )
            }
        }
        CardBox {
            Text(tr("Test it", "Test karein"), fontWeight = FontWeight.Bold, fontSize = 16.sp, color = c.ink)
            Text(
                if (testing) tr("Coming in 10 seconds. Lock the phone now to see it on the lock screen.", "10 second mein aayega. Abhi phone lock karein, lock screen par dikhega.")
                else tr("The check-in comes in 10 seconds and listens, like a real one. Nothing is saved.", "Check-in 10 second mein aayega aur sunega, asli jaisa. Kuch save nahi hoga."),
                fontSize = 14.sp, lineHeight = 20.sp, color = c.muted,
            )
            SecondButton(tr("Test the check-in", "Check-in test karein"), {
                AlarmScheduler.scheduleTestPopup(ctx, 10_000L)
                testing = true
            }, Modifier.testTag("testPopup"), icon = UIcons.bell)
        }
    }
}

/** One switch: a green tick when on, an amber Fix when off. [on] = null when the phone can't tell us. */
@Composable
private fun SetupRow(on: Boolean?, icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, sub: String, tag: String, first: Boolean = false, onOpen: () -> Unit) {
    val c = LocalUtho.current
    URow(
        title, sub = sub, first = first, minHeight = 68.dp,
        lead = { UIconTile(icon, size = 40.dp) },
        onClick = if (on == true) null else onOpen,
        modifier = Modifier.testTag(tag),
        trailing = {
            if (on == true) {
                UDone()
            } else {
                Box(Modifier.height(32.dp).clip(RoundedCornerShape(16.dp)).background(c.secfill).padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                    Text(if (on == null) tr("Open", "Kholein") else tr("Fix", "Theek karein"), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
            }
        },
    )
}

/** Steps from Google's help page (support.google.com/android/?p=restricted_settings), with a button to the app's info page. */
@Composable
private fun RestrictedHelp(openAppInfo: () -> Unit) {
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
