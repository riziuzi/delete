package com.riziuzi.utho.ui

import android.Manifest
import android.content.ComponentName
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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.riziuzi.utho.data.PhoneUse
import com.riziuzi.utho.data.Prefs

/** One thing Android must allow for the features that are on. Asked together, once, in setup. */
enum class Need { RUNTIME, FULL_SCREEN, OVERLAY, BATTERY, USAGE, AUTOSTART, UNUSED }

object Needs {
    private val oplusFamily: Boolean get() = Build.MANUFACTURER.lowercase() in setOf("oneplus", "oppo", "realme")

    /** The Android permissions asked in one window: notifications, and the mic and camera when a feature uses them. */
    fun runtime(ctx: Context): List<String> {
        val p = Prefs(ctx)
        val out = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= 33) out += Manifest.permission.POST_NOTIFICATIONS
        if (p.checkInOn) out += Manifest.permission.RECORD_AUDIO
        if (p.alarmEnabled || p.deskCheckOn) out += Manifest.permission.CAMERA
        return out
    }

    fun granted(ctx: Context, perm: String) = ContextCompat.checkSelfPermission(ctx, perm) == PackageManager.PERMISSION_GRANTED

    /** The phone maker's own "start by itself" page, where the phone has one. */
    fun autoStartIntent(ctx: Context): Intent? {
        val pages = listOf(
            "com.miui.securitycenter" to "com.miui.permcenter.autostart.AutoStartManagementActivity",
            "com.oplus.safecenter" to "com.oplus.safecenter.permission.startup.StartupAppListActivity",
            "com.coloros.safecenter" to "com.coloros.safecenter.permission.startup.StartupAppListActivity",
            "com.coloros.safecenter" to "com.coloros.safecenter.startupapp.StartupAppListActivity",
            "com.oneplus.security" to "com.oneplus.security.chainlaunch.view.ChainLaunchAppListActivity",
            "com.vivo.permissionmanager" to "com.vivo.permissionmanager.activity.BgStartUpManagerActivity",
            "com.iqoo.secure" to "com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity",
            "com.huawei.systemmanager" to "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity",
            "com.asus.mobilemanager" to "com.asus.mobilemanager.autostart.AutoStartActivity",
        )
        val pm = ctx.packageManager
        for ((pkg, cls) in pages) {
            val i = Intent().setComponent(ComponentName(pkg, cls))
            val info = runCatching { pm.resolveActivity(i, 0) }.getOrNull() ?: continue
            if (info.activityInfo?.exported == true) return i
        }
        // OnePlus, OPPO and realme keep "Allow auto-launch" on the app's battery page.
        return if (oplusFamily) appDetails(ctx) else null
    }

    fun appDetails(ctx: Context) = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}"))

    /** Whether [n] matters with the features that are on now. */
    fun applies(ctx: Context, n: Need): Boolean {
        val p = Prefs(ctx)
        return when (n) {
            Need.RUNTIME -> runtime(ctx).isNotEmpty()
            Need.FULL_SCREEN -> Build.VERSION.SDK_INT >= 34 && (p.alarmEnabled || p.checkInOn || p.bedtimeOn)
            Need.OVERLAY -> p.checkInOn || p.alarmEnabled || p.bedtimeOn
            Need.BATTERY -> true
            Need.USAGE -> p.trackPhoneUse
            Need.AUTOSTART -> autoStartIntent(ctx) != null
            Need.UNUSED -> Build.VERSION.SDK_INT >= 30
        }
    }

    /** On, off, or null when Android can't tell us (the maker's auto-start page). */
    fun isOk(ctx: Context, n: Need): Boolean? = when (n) {
        Need.RUNTIME -> runtime(ctx).all { granted(ctx, it) }
        Need.FULL_SCREEN -> !needsFullScreenPermission(ctx)
        Need.OVERLAY -> canOpenOverApps(ctx)
        Need.BATTERY -> ignoresBatteryLimits(ctx)
        Need.USAGE -> PhoneUse.hasAccess(ctx)
        Need.AUTOSTART -> null
        Need.UNUSED -> if (Build.VERSION.SDK_INT >= 30) runCatching {
            @Suppress("DEPRECATION")
            ctx.packageManager.isAutoRevokeWhitelisted
        }.getOrDefault(false) else true
    }

    /** Shown as done: on, or (where Android can't tell) opened once. */
    fun shownOk(ctx: Context, n: Need, visited: Set<String>): Boolean = isOk(ctx, n) ?: (n.name in visited)

    /** Everything that applies now, in the order setup asks for it. */
    fun all(ctx: Context): List<Need> = Need.entries.filter { applies(ctx, it) }

    /**
     * Things that were on when setup finished and are off now (turned off in Android settings since).
     * Only these are asked about after setup.
     */
    fun turnedOff(ctx: Context): List<Need> {
        val p = Prefs(ctx)
        if (!p.setupDone) return emptyList()
        val had = p.grantedAtSetup
        return all(ctx).filter { it.name in had && isOk(ctx, it) == false }
    }

    /** Remember what is on now, at the end of setup. */
    fun rememberGranted(ctx: Context) {
        val p = Prefs(ctx)
        p.grantedAtSetup = all(ctx).filter { shownOk(ctx, it, p.visitedNeeds) }.map { it.name }.toSet()
    }

    /** Opens Android's page for [n]. False if the phone has no such page. */
    fun open(ctx: Context, n: Need): Boolean {
        val pkgUri = Uri.parse("package:${ctx.packageName}")
        val tries: List<Intent> = when (n) {
            Need.RUNTIME -> listOf(appDetails(ctx))
            Need.FULL_SCREEN -> if (Build.VERSION.SDK_INT >= 34) listOf(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, pkgUri), appDetails(ctx)) else emptyList()
            Need.OVERLAY -> listOf(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, pkgUri), appDetails(ctx))
            Need.BATTERY -> listOf(
                Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, pkgUri),
                Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
            )
            Need.USAGE -> listOf(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, pkgUri), Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
            Need.AUTOSTART -> listOfNotNull(autoStartIntent(ctx))
            Need.UNUSED -> if (Build.VERSION.SDK_INT >= 30) {
                listOf(Intent(Intent.ACTION_AUTO_REVOKE_PERMISSIONS, Uri.fromParts("package", ctx.packageName, null)), appDetails(ctx))
            } else {
                emptyList()
            }
        }
        for (i in tries) {
            if (runCatching { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess) return true
        }
        return false
    }
}

@Composable
fun needIcon(n: Need): ImageVector = when (n) {
    Need.RUNTIME -> UIcons.bell
    Need.FULL_SCREEN -> UIcons.lock
    Need.OVERLAY -> UIcons.flip
    Need.BATTERY -> UIcons.battery
    Need.USAGE -> UIcons.progress
    Need.AUTOSTART -> UIcons.play
    Need.UNUSED -> UIcons.check
}

/** Android's own name for each switch, so the student finds the same words on the page that opens. */
@Composable
fun needTitle(n: Need): String {
    val ctx = LocalContext.current
    return when (n) {
        Need.RUNTIME -> {
            val r = Needs.runtime(ctx)
            listOfNotNull(
                if (Manifest.permission.POST_NOTIFICATIONS in r) tr("Notifications", "Notifications") else null,
                if (Manifest.permission.RECORD_AUDIO in r) tr("Microphone", "Microphone") else null,
                if (Manifest.permission.CAMERA in r) tr("Camera", "Camera") else null,
            ).joinToString(", ")
        }
        Need.FULL_SCREEN -> tr("Full-screen notifications", "Full-screen notifications")
        Need.OVERLAY -> tr("Display over other apps", "Display over other apps")
        Need.BATTERY -> tr("Unrestricted battery use", "Unrestricted battery use")
        Need.USAGE -> tr("Usage access", "Usage access")
        Need.AUTOSTART -> tr("Auto-launch", "Auto-launch")
        Need.UNUSED -> tr("Pause app activity if unused: Off", "Pause app activity if unused: Off")
    }
}

@Composable
fun needWhy(n: Need): String = when (n) {
    Need.RUNTIME -> tr(
        "Alarm, check-ins and the push-up count. Sound and video are never saved.",
        "Alarm, check-in aur push-up ginti. Awaaz aur video kabhi save nahi hote.",
    )
    Need.FULL_SCREEN -> tr("The alarm and check-ins show on the lock screen", "Alarm aur check-in lock screen par dikhte hain")
    Need.OVERLAY -> tr("A check-in opens even while you use another app", "Doosra app chalate waqt bhi check-in khulta hai")
    Need.BATTERY -> tr("Android doesn't stop Utho while you study", "Padhai ke beech Android Utho ko band nahi karta")
    Need.USAGE -> tr("Time in other apps isn't counted as study. Only app names, only during study.", "Doosre apps ka time padhai mein nahi gina jaata. Sirf app ka naam, sirf padhai ke time.")
    Need.AUTOSTART -> tr("Turn Utho on, so alarms ring after a restart", "Utho ko on karein, taaki restart ke baad bhi alarm baje")
    Need.UNUSED -> tr("So Android never removes Utho's permissions", "Taaki Android Utho ki permissions kabhi na hataye")
}

/** The state of one "Allow all" walk through Android's windows (see [rememberAllow]). */
class AllowState(val needs: List<Need>) {
    var ok by mutableStateOf<Map<Need, Boolean>>(emptyMap())
    var queue by mutableStateOf(listOf<Need>())
    var step by mutableIntStateOf(-1)
    var walked by mutableStateOf(false)
    internal var start: () -> Unit = {}
    internal var openOne: (Need) -> Unit = {}
    val allOk: Boolean get() = needs.all { ok[it] == true }
    val running: Boolean get() = step >= 0
}

/**
 * Sets up the walk: "Allow all" opens each switch that is still off, one after another (Android's permission
 * window, then each settings page); coming back moves on to the next. Rows can also be opened one by one.
 */
@Composable
fun rememberAllow(needs: List<Need>): AllowState {
    val ctx = LocalContext.current
    val prefs = remember { Prefs(ctx) }
    val st = remember(needs) { AllowState(needs) }
    val resume = rememberResumeTick()
    var visited by remember { mutableStateOf(prefs.visitedNeeds) }
    var tick by remember { mutableIntStateOf(0) }
    var waiting by remember { mutableStateOf<Need?>(null) }
    LaunchedEffect(st, resume, visited, tick) { st.ok = needs.associateWith { Needs.shownOk(ctx, it, visited) } }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        tick++
        if (st.step >= 0) st.step++
    }
    fun markVisited(n: Need) {
        if (n == Need.AUTOSTART) {
            visited = visited + n.name
            prefs.visitedNeeds = visited
        }
    }
    LaunchedEffect(st.step) {
        val step = st.step
        if (step < 0) return@LaunchedEffect
        if (step >= st.queue.size) {
            st.step = -1
            st.walked = true
            tick++
            return@LaunchedEffect
        }
        val n = st.queue[step]
        if (Needs.shownOk(ctx, n, visited)) {
            st.step = step + 1
            return@LaunchedEffect
        }
        if (n == Need.RUNTIME) {
            val missing = Needs.runtime(ctx).filter { !Needs.granted(ctx, it) }
            if (missing.isEmpty()) st.step = step + 1 else permLauncher.launch(missing.toTypedArray())
        } else if (Needs.open(ctx, n)) {
            waiting = n
        } else {
            st.step = step + 1
        }
    }
    // Back from Android's page: on to the next one.
    LaunchedEffect(resume) {
        val w = waiting ?: return@LaunchedEffect
        waiting = null
        markVisited(w)
        tick++
        if (st.step >= 0) st.step++
    }
    st.start = {
        if (st.step < 0) {
            st.queue = needs.filter { st.ok[it] != true }
            st.step = 0
        }
    }
    st.openOne = { n ->
        if (n == Need.RUNTIME) {
            val missing = Needs.runtime(ctx).filter { !Needs.granted(ctx, it) }
            // Asked before and refused: only the app's page can change it now.
            if (missing.isNotEmpty() && st.walked) Needs.open(ctx, Need.RUNTIME) else if (missing.isNotEmpty()) permLauncher.launch(missing.toTypedArray())
        } else if (Needs.open(ctx, n)) {
            waiting = n
        }
    }
    return st
}

/** One row per switch, with a tick when it's on. */
@Composable
fun AllowRows(st: AllowState) {
    val ctx = LocalContext.current
    val c = LocalUtho.current
    UGroup {
        st.needs.forEachIndexed { i, n ->
            val on = st.ok[n] == true
            val current = st.running && st.queue.getOrNull(st.step) == n
            URow(
                needTitle(n), sub = needWhy(n), first = i == 0, minHeight = 64.dp,
                lead = { UIconTile(needIcon(n), on = on, size = 40.dp) },
                onClick = if (on || st.running) null else ({ st.openOne(n) }),
                modifier = Modifier.testTag("need-" + n.name.lowercase()),
                trailing = {
                    when {
                        on -> UDone()
                        current -> CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp, color = c.atext)
                        st.walked -> Box(
                            Modifier.height(32.dp).clip(RoundedCornerShape(16.dp)).background(c.secfill).padding(horizontal = 14.dp),
                            contentAlignment = Alignment.Center,
                        ) { Text(tr("Allow", "Allow"), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White) }
                        else -> Box(Modifier.size(24.dp).clip(CircleShape).border(2.dp, c.out, CircleShape))
                    }
                },
            )
            // Android 13+ locks "Display over other apps" for apps installed from a downloaded file.
            if (n == Need.OVERLAY && st.walked && !on && Build.VERSION.SDK_INT >= 33) {
                Box(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp)) { RestrictedHelp { Needs.open(ctx, Need.RUNTIME) } }
            }
        }
    }
}

/** "Allow all" until the walk is done (or all are on), then [doneLabel]. */
@Composable
fun AllowButton(st: AllowState, doneLabel: String, onDone: () -> Unit, buttonTag: String = "allowAll") {
    if (!st.allOk && !st.walked) {
        BigButton(
            if (st.running) tr("Allowing…", "Allow ho raha hai…") else tr("Allow all", "Sab allow karein"),
            { st.start() }, Modifier.testTag(buttonTag), pill = true,
        )
    } else {
        BigButton(doneLabel, onDone, Modifier.testTag(buttonTag + "Done"), pill = true)
    }
}

/** Rows and button together (a feature turned on later, Testing & diagnostics). */
@Composable
fun AllowPanel(needs: List<Need>, doneLabel: String, onDone: () -> Unit, buttonTag: String = "allowAll") {
    val st = rememberAllow(needs)
    AllowRows(st)
    Column(Modifier.fillMaxWidth().padding(top = 4.dp)) { AllowButton(st, doneLabel, onDone, buttonTag) }
}
