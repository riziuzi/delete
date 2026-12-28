package com.riziuzi.bamboo.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.riziuzi.bamboo.morning.Trial
import com.riziuzi.bamboo.sleep.AsleepScreen
import com.riziuzi.bamboo.sleep.LockWatch
import com.riziuzi.bamboo.sleep.Night
import com.riziuzi.bamboo.sleep.NightPart
import com.riziuzi.bamboo.sleep.TestAlarm
import com.riziuzi.bamboo.sleep.WakePushups
import kotlinx.coroutines.delay

/**
 * A whole night in under a minute: the quiet minutes, the sleep in which every pick-up is counted by the same watch as in a
 * real night, and then the tried alarm. Nothing of it is saved.
 */
class SleepTestActivity : ComponentActivity() {
    private var picks by mutableIntStateOf(0)
    private var watch: LockWatch? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        val none = android.graphics.Color.TRANSPARENT
        enableEdgeToEdge(SystemBarStyle.dark(none), SystemBarStyle.dark(none))
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) { finish(); return }
        val from = System.currentTimeMillis()
        Trial.setPicks(this, 0)
        // The alarm's own service waits from now on, so the night goes on while the phone is locked.
        TestAlarm.morning(this, QUIET_MS + SLEEP_MS)
        val hours = Trial.hours(this)
        setContent {
            BambooTheme {
                var now by remember { mutableLongStateOf(from) }
                LaunchedEffect(Unit) {
                    while (true) {
                        now = System.currentTimeMillis()
                        if (now - from >= QUIET_MS && watch == null) watch = LockWatch(applicationContext) { picks++; Trial.setPicks(applicationContext, picks) }.also { it.start() }
                        // The alarm has begun: its own page is there.
                        if (TestAlarm.state.value != null) { finish(); break }
                        delay(250)
                    }
                }
                NightTest(now - from, hours, picks, WakePushups.now(this)) { TestAlarm.cancel(this); finish() }
            }
        }
    }

    override fun onDestroy() { watch?.stop(); super.onDestroy() }

    companion object {
        const val QUIET_MS = 10_000L
        const val SLEEP_MS = 40_000L
        fun intent(ctx: Context): Intent = Intent(ctx, SleepTestActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}

/** [passed]: real milliseconds since the start. The page shows the night's own time. */
@Composable
internal fun NightTest(passed: Long, hours: Double, picks: Int, pushups: Int, onEnd: () -> Unit) {
    val quiet = passed < SleepTestActivity.QUIET_MS
    val x = if (quiet) passed.toFloat() / SleepTestActivity.QUIET_MS else ((passed - SleepTestActivity.QUIET_MS).toFloat() / SleepTestActivity.SLEEP_MS).coerceIn(0f, 1f)
    val all = if (quiet) 5 * 60_000L else (hours * 3_600_000).toLong()
    Box(Modifier.fillMaxSize()) {
        AsleepScreen(Night(if (quiet) NightPart.SOON else NightPart.ASLEEP, false, (all * (1 - x)).toLong(), if (quiet) 0f else x, "6:30 am", pushups, picks, later = false), onEnd = onEnd, onLater = {}, onPushups = {}, onShorten = {})
        TestMark(Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 14.dp))
    }
}

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun NightTestPreview() = BambooTheme { NightTest(26_000, 7.0, 1, 10) {} }
