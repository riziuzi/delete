package com.riziuzi.bamboo.ui

import android.Manifest
import android.app.AppOpsManager
import android.app.NotificationManager
import android.app.PictureInPictureParams
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.os.SystemClock
import android.provider.Settings
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.riziuzi.bamboo.sleep.AlarmGuard
import com.riziuzi.bamboo.voice.VoiceLog
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.lang.ref.WeakReference

/** A switch that lies outside Bamboo, in the phone's settings, and the way to it: what to tap there, before the switch itself. */
enum class Trip(val taps: List<String>) {
    POP_UP(listOf("Bamboo")), LOCK_SCREEN(emptyList()), NOTIFICATIONS(emptyList()), USAGE(emptyList()),
    MIC(listOf("Permissions", "Microphone")), CAMERA(listOf("Permissions", "Camera")),
    SCROLL(listOf("Installed apps", "Bamboo")), DND(listOf("Bamboo"));

    fun isOn(ctx: Context): Boolean = when (this) {
        POP_UP -> Settings.canDrawOverlays(ctx)
        LOCK_SCREEN -> Build.VERSION.SDK_INT < 34 || ctx.getSystemService(NotificationManager::class.java).canUseFullScreenIntent()
        NOTIFICATIONS -> ctx.getSystemService(NotificationManager::class.java).areNotificationsEnabled()
        @Suppress("DEPRECATION")
        USAGE -> ctx.getSystemService(AppOpsManager::class.java).checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName) == AppOpsManager.MODE_ALLOWED
        SCROLL -> com.riziuzi.bamboo.phone.Videos.counts(ctx)
        DND -> com.riziuzi.bamboo.phone.Quiet.allowed(ctx)
        MIC -> ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        CAMERA -> ctx.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    }

    fun page(ctx: Context): Intent {
        val app = Uri.fromParts("package", ctx.packageName, null)
        return when (this) {
            POP_UP -> Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, app)
            LOCK_SCREEN -> if (Build.VERSION.SDK_INT >= 34) Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, app) else details(app)
            NOTIFICATIONS -> Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
            USAGE -> Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, app)
            SCROLL -> Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            DND -> Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
            MIC, CAMERA -> details(app)
        }
    }

    private fun details(app: Uri) = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, app)
}

/**
 * The small window that floats over the phone's settings: Pan, and a finger that shows what to tap. It watches the switch
 * by itself, and brings Bamboo back as soon as it is on, so nobody has to say that they are done.
 *
 * It is a picture-in-picture window. A window drawn over other apps would need the very permission it asks for, and Android
 * hides those windows over its own settings.
 */
class FloatHelper : ComponentActivity() {
    private var trip = Trip.POP_UP
    private var left = false
    private var on by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        trip = runCatching { Trip.valueOf(intent.getStringExtra("trip").orEmpty()) }.getOrDefault(Trip.POP_UP)
        now = WeakReference(this)
        @Suppress("DEPRECATION")
        runCatching { ContextCompat.registerReceiver(this, homeKey, IntentFilter(Intent.ACTION_CLOSE_SYSTEM_DIALOGS), ContextCompat.RECEIVER_EXPORTED) }
        setContent { HelperFilm(trip.taps, on) }
        lifecycleScope.launch {
            var waited = 0
            var away = false
            while (!trip.isOn(this@FloatHelper)) {
                delay(300)
                waited += 300
                // Back in Bamboo without the switch: the window would only lie over its buttons.
                val back = AlarmGuard.covered(this@FloatHelper, anywhere = true)
                if (!back) away = true
                if (waited > 180_000 || (back && away)) { finish(); return@launch }
            }
            on = true
            delay(850)
            home()
        }
    }

    /** The Home button: the settings are gone, and the way to a switch has nothing to show on the home screen. */
    private val homeKey = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) { if (i.getStringExtra("reason") == "homekey") finish() }
    }

    override fun onResume() {
        super.onResume()
        if (left) return
        left = true
        window.decorView.post {
            val small = runCatching {
                enterPictureInPictureMode(PictureInPictureParams.Builder().setAspectRatio(Rational(4, 3)).build())
            }.getOrDefault(false)
            VoiceLog.add("helper:${trip.name}:floats=$small")
            // Some phones know the page only without the name of the app.
            val opened = runCatching { startActivity(anew(trip.page(this))) }.isSuccess ||
                runCatching { startActivity(anew(trip.page(this).setData(null))) }.isSuccess
            if (!opened || !small) finish()
        }
    }

    override fun onPictureInPictureModeChanged(small: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(small, newConfig)
        // Made large by a tap, or closed: this window is nothing by itself.
        if (!small && !isFinishing) home()
    }

    private fun home() {
        runCatching { startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_SINGLE_TOP)) }
        finish()
    }

    override fun onDestroy() {
        if (now?.get() === this) now = null
        runCatching { unregisterReceiver(homeKey) }
        super.onDestroy()
    }

    companion object {
        private var now: WeakReference<FloatHelper>? = null
        private var went = -OPENING

        /** On the way to the phone's settings, or there. Bamboo's Home is still seen for a moment while they open. */
        internal fun away(): Boolean = now?.get()?.isFinishing == false || SystemClock.elapsedRealtime() - went < OPENING

        /** Waits until the visit to the phone's settings is over: nothing of Bamboo opens by itself over them. */
        suspend fun visited() { while (away()) delay(200) }

        /** Leaves for the phone's settings with the helper on top. Without small windows on this phone, only the page opens. */
        fun go(ctx: Context, trip: Trip) {
            close()
            went = SystemClock.elapsedRealtime()
            val floats = ctx.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
            val first = if (floats) Intent(ctx, FloatHelper::class.java).putExtra("trip", trip.name) else trip.page(ctx)
            runCatching { ctx.startActivity(first.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.onFailure {
                runCatching { ctx.startActivity(Trip.MIC.page(ctx).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }
        }

        /** A fresh settings page: otherwise the one of the switch before lies under it, and Back leads there, not to Bamboo. */
        internal fun anew(settings: Intent): Intent = settings.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)

        /** A helper from before: only one is there at a time. */
        private fun close() { now?.get()?.finish(); now = null; went = -OPENING }
    }
}

/** So long a slow phone may need to open its settings. */
private const val OPENING = 3_000L

private const val STEP = 1.7f

/** Pan and the way to the switch, again and again: a finger taps each row, then it turns the switch on. */
@Composable
private fun HelperFilm(taps: List<String>, on: Boolean, still: Float? = null) {
    var t by remember { mutableFloatStateOf(still ?: 0f) }
    if (still == null) LaunchedEffect(Unit) {
        val t0 = withFrameNanos { it }
        while (true) withFrameNanos { t = (it - t0) / 1e9f }
    }
    val steps = taps.size + 1
    val at = if (on) taps.size + .9f else (t / STEP) % (steps + .35f)
    val i = at.toInt().coerceAtMost(taps.size)
    val u = (at - i).coerceIn(0f, 1f)
    val flip = if (i == taps.size) ((u - .5f) / .16f).coerceIn(0f, 1f) else 0f
    val press = if (u in .42f..(.62f)) 1f else 0f
    BoxWithConstraints(Modifier.fillMaxSize().background(lerp(Color(0xFF2BA379), Color(0xFF45C48F), if (on) 1f else 0f))) {
        // Drawn on 240 x 180, whatever size the phone gives the window; a full screen (the first moment) keeps it in the middle.
        val k = minOf(maxWidth / 240.dp, maxHeight / 180.dp)
        val x0 = (maxWidth - 240.dp * k) / 2
        val y0 = (maxHeight - 180.dp * k) / 2
        val px = with(LocalDensity.current) { (1.dp * k).toPx() }
        val fs = with(LocalDensity.current) { (17.dp * k).toSp() }
        Box(Modifier.offset(x0, y0).size(240.dp * k, 180.dp * k)) {
            Friend(if (on) Pal.PAN_CHEER else Pal.PAN_LOOK, Modifier.offset(74.dp * k, 2.dp * k).size(92.dp * k))
            Canvas(Modifier.fillMaxSize()) { row(px, i == taps.size, flip) }
            Text(
                taps.getOrNull(i) ?: "Bamboo", color = Color(0xFF1E2B26), fontSize = fs, fontWeight = FontWeight.ExtraBold, maxLines = 1,
                modifier = Modifier.offset(32.dp * k, 106.dp * k),
            )
            if (!on) Canvas(Modifier.fillMaxSize()) {
                val rest = if (i == taps.size) 191f else 150f
                val come = (u / .4f).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
                finger(px, rest + (1 - come) * 26f, 119f + (1 - come) * 40f, press)
            }
        }
    }
}

/** One row of the settings, with a small arrow, or with the switch itself. */
private fun DrawScope.row(k: Float, switch: Boolean, flip: Float) {
    drawRoundRect(Color(0x33000000), Offset(16 * k, 97 * k), Size(208 * k, 48 * k), CornerRadius(16 * k))
    drawRoundRect(Color.White, Offset(16 * k, 93 * k), Size(208 * k, 48 * k), CornerRadius(16 * k))
    if (switch) {
        drawRoundRect(lerp(Color(0xFFC6D0CB), Color(0xFF22A36F), flip), Offset(166 * k, 104 * k), Size(46 * k, 26 * k), CornerRadius(13 * k))
        drawCircle(Color.White, 10 * k, Offset((179 + 20 * flip) * k, 117 * k))
    } else {
        val p = Path().apply { moveTo(198 * k, 110 * k); lineTo(205 * k, 117 * k); lineTo(198 * k, 124 * k) }
        drawPath(p, Color(0xFF8FA39A), style = Stroke(3.4f * k, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/** The white hand, with the tip of its finger at [x], [y]. */
private fun DrawScope.finger(k: Float, x: Float, y: Float, press: Float) {
    if (press > 0f) drawCircle(Color(0x5522A36F), 22 * k, Offset(x * k, y * k))
    val z = k * (.5f - press * .03f)
    translate(x * k - 9 * z, y * k) {
        val p = Path().apply {
            moveTo(0f, 15 * z); cubicTo(0f, 3 * z, 18 * z, 3 * z, 18 * z, 15 * z); lineTo(18 * z, 45 * z); lineTo(43 * z, 51 * z)
            cubicTo(53 * z, 53.5f * z, 58 * z, 60 * z, 57 * z, 70 * z); lineTo(55 * z, 88 * z); cubicTo(54 * z, 97 * z, 48 * z, 102 * z, 39 * z, 102 * z)
            lineTo(18 * z, 102 * z); cubicTo(11 * z, 102 * z, 6 * z, 100 * z, 2 * z, 94 * z); lineTo(-15 * z, 69 * z)
            cubicTo(-19 * z, 63 * z, -17 * z, 58 * z, -13 * z, 56 * z); cubicTo(-9 * z, 54 * z, -5 * z, 55 * z, 0f, 61 * z); close()
        }
        drawPath(p, Color.White)
        drawPath(p, Color(0xFF22303A), style = Stroke(4.5f * z, join = StrokeJoin.Round))
    }
}

@Preview(widthDp = 240, heightDp = 180)
@Composable
private fun HelperFilmPreview() { HelperFilm(listOf("Bamboo"), on = false, still = STEP * 1.6f) }
