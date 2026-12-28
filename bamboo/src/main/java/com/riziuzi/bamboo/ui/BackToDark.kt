package com.riziuzi.bamboo.ui

import android.app.Activity
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.tooling.preview.Preview
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.riziuzi.bamboo.voice.VoiceLog

/**
 * The end of a page that woke a locked phone (your note of 28 Dec: after the check-in the lock screen stood there, lit).
 * An app cannot switch the screen off. So the page stays, completely black and at the lowest brightness, until the phone
 * switches its screen off by itself, and only then it closes. A touch closes it at once.
 */
object BackToDark {
    /** The screen was off when the page was opened. */
    @Volatile var wasOff = false

    /** Whether the page has to end in the dark: the lock screen lies behind it, or, without a lock, the screen was off. */
    fun due(a: Activity): Boolean {
        val k = a.getSystemService(KeyguardManager::class.java) ?: return false
        return k.isKeyguardLocked || (wasOff && !k.isKeyguardSecure)
    }

    /**
     * No clock, no notification icons and no buttons on a page that opens in the middle of work, from its first picture on
     * (28 Dec 2026: the bar stood at the top of the black page). A swipe from the edge still brings them for a moment.
     * [all]: the line at the bottom too. Not while a keyboard may open: Android would bring both edges back with it.
     * [black]: the page is black. When the microphone opens, Android shows the bar for a moment, for its green sign, and no app
     * can prevent it. Black icons on the black page leave only that sign to be seen.
     */
    fun bare(a: Activity, all: Boolean = false, black: Boolean = all) {
        if (android.os.Build.VERSION.SDK_INT >= 28) a.window.attributes = a.window.attributes.apply { layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES }
        runCatching {
            WindowCompat.getInsetsController(a.window, a.window.decorView).apply {
                systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                if (black) { isAppearanceLightStatusBars = true; if (all) isAppearanceLightNavigationBars = true }
                hide(if (all) WindowInsetsCompat.Type.systemBars() else WindowInsetsCompat.Type.statusBars())
            }
        }
    }

    /** From now on the phone may switch its screen off, and the page closes when it does. */
    fun begin(a: ComponentActivity) {
        VoiceLog.add("page:dark")
        a.setTurnScreenOn(false)
        a.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        a.window.attributes = a.window.attributes.apply { screenBrightness = 0f }
        bare(a, all = true)
        val off = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) { a.finish() }
        }
        ContextCompat.registerReceiver(a, off, IntentFilter(Intent.ACTION_SCREEN_OFF), ContextCompat.RECEIVER_EXPORTED)
        a.lifecycle.addObserver(androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_DESTROY) runCatching { a.unregisterReceiver(off) } })
    }
}

/** Nothing but black. */
@Composable
internal fun DarkPage(onTouch: () -> Unit) {
    Box(Modifier.fillMaxSize().background(Color.Black).testTag("dark").pointerInput(Unit) { detectTapGestures { onTouch() } })
}

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun DarkPagePreview() = DarkPage {}
