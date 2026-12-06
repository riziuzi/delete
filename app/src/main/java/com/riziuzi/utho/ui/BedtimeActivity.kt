package com.riziuzi.utho.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.riziuzi.utho.alarm.Bedtime
import com.riziuzi.utho.data.Prefs
import kotlinx.coroutines.delay

/** "Put the phone down" (a 5-minute countdown), or, when the phone was still in use, the alarm until it lies face down. */
class BedtimeActivity : ComponentActivity() {
    private val stopped = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) = finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val ring = intent.getBooleanExtra(EXTRA_RING, false)
        if (ring) ContextCompat.registerReceiver(this, stopped, IntentFilter(ACTION_STOPPED), ContextCompat.RECEIVER_NOT_EXPORTED)
        val prefs = Prefs(this)
        setContent {
            UthoTheme("dark", prefs.lang, prefs.accent) {
                BedtimeScreen(ring) { finish() }
            }
        }
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(stopped) }
        super.onDestroy()
    }

    companion object {
        const val EXTRA_RING = "ring"
        const val ACTION_STOPPED = "com.riziuzi.utho.BEDTIME_STOPPED"
        fun intent(ctx: Context, ring: Boolean): Intent = Intent(ctx, BedtimeActivity::class.java).putExtra(EXTRA_RING, ring)
    }
}

@Composable
private fun BedtimeScreen(ring: Boolean, close: () -> Unit) {
    val ctx = LocalContext.current
    val c = LocalUtho.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(500)
            now = System.currentTimeMillis()
        }
    }
    val checkAt = remember { Bedtime.checkAt(ctx) }
    Column(
        Modifier.fillMaxSize().background(c.bg).statusBarsPadding().navigationBarsPadding().padding(horizontal = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.weight(1f))
        Box(Modifier.size(84.dp).clip(CircleShape).background(if (ring) c.secfill else c.acont), contentAlignment = Alignment.Center) {
            Icon(if (ring) UIcons.alarm else UIcons.moon, contentDescription = null, tint = if (ring) Color.White else c.atext, modifier = Modifier.size(40.dp))
        }
        Spacer(Modifier.height(22.dp))
        Text(
            if (ring) tr("Still on the phone", "Phone abhi bhi chal raha hai") else tr("Bedtime", "Sone ka time"),
            fontSize = 30.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold, color = c.ink, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(10.dp))
        if (ring) {
            Text(
                tr("Lay the phone face down to stop the alarm.", "Alarm band karne ke liye phone ulta rakhein."),
                fontSize = 18.sp, lineHeight = 26.sp, color = c.body, textAlign = TextAlign.Center,
            )
        } else {
            val left = (checkAt - now).coerceAtLeast(0)
            Text("%d:%02d".format(left / 60_000, (left / 1000) % 60), fontSize = 64.sp, lineHeight = 70.sp, fontWeight = FontWeight.Bold, color = c.atext, modifier = Modifier.testTag("bedCountdown"))
            Text(
                tr("Put the phone down. If it's still in use then, the alarm rings.", "Phone rakh dein. Tab tak chalta raha to alarm bajega."),
                fontSize = 17.sp, lineHeight = 25.sp, color = c.body, textAlign = TextAlign.Center,
            )
        }
        Spacer(Modifier.weight(1f))
        if (ring) {
            HoldToStop(tr("Hold 10 s to stop", "Band karne ke liye 10 s dabayein")) {
                Bedtime.stopRinging(ctx)
                close()
            }
        } else {
            BigButton(tr("Good night", "Shubh ratri"), close, Modifier.testTag("bedGoodNight"), pill = true)
        }
        Spacer(Modifier.height(24.dp))
    }
}

/** A button that works only when held down, for an emergency stop. */
@Composable
private fun HoldToStop(label: String, onDone: () -> Unit) {
    val c = LocalUtho.current
    var held by remember { mutableFloatStateOf(0f) }
    var holding by remember { mutableLongStateOf(0L) }
    LaunchedEffect(holding) {
        if (holding == 0L) {
            held = 0f
            return@LaunchedEffect
        }
        while (true) {
            held = ((System.currentTimeMillis() - holding) / 10_000f).coerceAtMost(1f)
            if (held >= 1f) {
                onDone()
                break
            }
            delay(100)
        }
    }
    Box(
        Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(28.dp)).background(c.n2)
            .pointerInput(Unit) {
                detectTapGestures(onPress = {
                    holding = System.currentTimeMillis()
                    tryAwaitRelease()
                    holding = 0L
                })
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(Modifier.fillMaxWidth(held).height(56.dp).background(c.secfill.copy(alpha = 0.5f)))
        Text(label, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = c.ink, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
    }
}
