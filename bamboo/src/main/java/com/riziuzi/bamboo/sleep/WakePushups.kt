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
 * counts to it, and the wake-up notes, the schedule and the sleep card show it. Round 15 (your note): 0 to 100. With 0
 * no push-ups are needed: turning the alarm off is enough (and, with the morning photo on, your face first).
 */
object WakePushups {
    const val MIN = 0
    const val MAX = 100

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

/** "no push-ups", "1 push-up", "10 push-ups". */
fun pushupsLabel(n: Int): String = when (n) { 0 -> "no push-ups"; 1 -> "1 push-up"; else -> "$n push-ups" }

/** The push-ups that stop the alarm, kept fresh while shown. */
@Composable
fun wakePushups(): Int {
    val ctx = LocalContext.current
    val s = remember(ctx) { runCatching { WakePushups.state(ctx) }.getOrNull() } ?: return Rules.WAKE_PUSHUPS
    return s.collectAsState().value ?: Rules.WAKE_PUSHUPS
}

/**
 * Round 15 (your note): the morning photo. Off to start with; on in Settings › Morning, the push-up screen takes one
 * photo of you the moment it first sees your face, and keeps it with the day's desk photos (Habit Analytics › Month,
 * and the camera bubble). With no push-ups set, your face and a tap are then what turn the alarm off.
 */
object MorningPhoto {
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("alarmsounds", Context.MODE_PRIVATE)
    private val flow = MutableStateFlow<Boolean?>(null)

    fun state(ctx: Context): StateFlow<Boolean?> {
        if (flow.value == null) flow.value = runCatching { prefs(ctx).getBoolean("morningPhoto", false) }.getOrDefault(false)
        return flow
    }

    fun on(ctx: Context): Boolean = state(ctx).value ?: false

    fun set(ctx: Context, on: Boolean) {
        prefs(ctx).edit().putBoolean("morningPhoto", on).apply()
        flow.value = on
    }
}

/** Whether the morning photo is on, kept fresh while shown. */
@Composable
fun morningPhoto(): Boolean {
    val ctx = LocalContext.current
    val s = remember(ctx) { runCatching { MorningPhoto.state(ctx) }.getOrNull() } ?: return false
    return s.collectAsState().value ?: false
}
