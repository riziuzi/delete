package com.riziuzi.bamboo.sleep

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.riziuzi.bamboo.core.Rules
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Round 14 (your note): how many push-ups stop the alarm, set in Settings › Morning (10 to start with). The gate
 * counts to it, and the wake-up notes, the schedule and the sleep card show it.
 */
object WakePushups {
    const val MIN = 1
    const val MAX = 50

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("alarmsounds", Context.MODE_PRIVATE)
    private val flow = MutableStateFlow<Int?>(null)

    fun state(ctx: Context): StateFlow<Int?> {
        if (flow.value == null) flow.value = read(ctx)
        return flow
    }

    fun now(ctx: Context): Int = state(ctx).value ?: read(ctx)

    private fun read(ctx: Context): Int =
        runCatching { prefs(ctx).getInt("pushups", Rules.WAKE_PUSHUPS) }.getOrDefault(Rules.WAKE_PUSHUPS).coerceIn(MIN, MAX)

    fun set(ctx: Context, n: Int) {
        val v = n.coerceIn(MIN, MAX)
        prefs(ctx).edit().putInt("pushups", v).apply()
        flow.value = v
    }
}

/** The push-ups that stop the alarm, kept fresh while shown. */
@Composable
fun wakePushups(): Int {
    val ctx = LocalContext.current
    val s = remember(ctx) { runCatching { WakePushups.state(ctx) }.getOrNull() } ?: return Rules.WAKE_PUSHUPS
    return s.collectAsState().value ?: Rules.WAKE_PUSHUPS
}
