package com.riziuzi.bamboo.phone

import android.Manifest
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import com.riziuzi.bamboo.focus.CheckIns
import com.riziuzi.bamboo.web.Choices
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.coroutines.resume

/**
 * The steps of every day, from the step counter inside the phone. The counter only knows its steps since the phone was
 * switched on, so it is read once an hour and the difference goes to the day. Nobody is asked before they tap "Count my steps".
 */
object Steps {
    private const val KEY = "steps"
    private const val LAST = "stepslast"
    private const val DAYS = 14
    private const val AGAIN = 60_000L
    val changed = MutableStateFlow(0)

    /** What was read last: the number of the counter, and when. */
    data class Seen(val count: Long, val at: Long)

    private fun sensor(ctx: Context): Sensor? = ctx.getSystemService(SensorManager::class.java)?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)

    fun can(ctx: Context) = sensor(ctx) != null
    fun allowed(ctx: Context) = Build.VERSION.SDK_INT < 29 || ctx.checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED
    fun on(ctx: Context) = Choices.on(ctx, KEY) && allowed(ctx) && can(ctx)

    fun all(ctx: Context): Map<LocalDate, Int> = read(Choices.text(ctx, KEY))
    fun read(s: String): Map<LocalDate, Int> = s.split(';').mapNotNull { q -> runCatching { LocalDate.parse(q.substringBefore('=')) to q.substringAfter('=').toInt() }.getOrNull() }.toMap()
    fun write(m: Map<LocalDate, Int>): String = m.entries.sortedBy { it.key }.takeLast(DAYS).joinToString(";") { "${it.key}=${it.value}" }

    /**
     * Adds what was walked between two readings. After a restart of the phone the counter begins at zero again. When midnight
     * lies between them, each day gets its part of the time.
     */
    fun add(days: Map<LocalDate, Int>, last: Seen?, now: Seen, zone: ZoneId): Map<LocalDate, Int> {
        if (last == null || now.at <= last.at) return days
        val n = (if (now.count >= last.count) now.count - last.count else now.count).toInt()
        if (n <= 0) return days
        val out = days.toMutableMap()
        val from = Instant.ofEpochMilli(last.at).atZone(zone).toLocalDate()
        val to = Instant.ofEpochMilli(now.at).atZone(zone).toLocalDate()
        var left = n
        var d = from
        while (d < to) {
            val end = d.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
            val begin = maxOf(last.at, d.atStartOfDay(zone).toInstant().toEpochMilli())
            val part = (n * (end - begin).toDouble() / (now.at - last.at)).toInt()
            out[d] = (out[d] ?: 0) + part
            left -= part
            d = d.plusDays(1)
        }
        out[to] = (out[to] ?: 0) + left
        return out
    }

    /** Reads the counter, at most once a minute. */
    fun refresh(ctx: Context) {
        val app = ctx.applicationContext
        if (!on(app) || System.currentTimeMillis() - Choices.time(app, KEY) < AGAIN) return
        Choices.setTime(app, KEY, System.currentTimeMillis())
        CheckIns.scope.launch { take(app) }
    }

    private suspend fun take(app: Context) {
        val c = count(app) ?: return
        val now = Seen(c, System.currentTimeMillis())
        val last = Choices.text(app, LAST).split('|').mapNotNull { it.toLongOrNull() }.takeIf { it.size == 2 }?.let { Seen(it[0], it[1]) }
        val days = add(all(app), last, now, ZoneId.systemDefault())
        Choices.setText(app, KEY, write(days))
        Choices.setText(app, LAST, "${now.count}|${now.at}")
        changed.value++
    }

    private suspend fun count(app: Context): Long? = withTimeoutOrNull(4_000) {
        suspendCancellableCoroutine { go ->
            val m = app.getSystemService(SensorManager::class.java)
            val l = object : SensorEventListener {
                override fun onSensorChanged(e: SensorEvent) { m.unregisterListener(this); if (go.isActive) go.resume(e.values[0].toLong()) }
                override fun onAccuracyChanged(s: Sensor?, a: Int) = Unit
            }
            go.invokeOnCancellation { m.unregisterListener(l) }
            if (!m.registerListener(l, sensor(app), SensorManager.SENSOR_DELAY_NORMAL) && go.isActive) go.resume(null)
        }
    }

    /** Once an hour, without waking the phone for it. */
    fun hourly(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        val p = PendingIntent.getBroadcast(ctx, 4631, Intent(ctx, Hour::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        if (on(ctx)) am.setInexactRepeating(AlarmManager.RTC, System.currentTimeMillis() + AlarmManager.INTERVAL_HOUR, AlarmManager.INTERVAL_HOUR, p) else am.cancel(p)
    }

    /** "Count my steps" on Yuzu's page and in Settings. */
    fun set(ctx: Context, on: Boolean) {
        if (on && !allowed(ctx)) { ctx.startActivity(Intent(ctx, AskStepsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return }
        Choices.set(ctx, KEY, on)
        // The steps before this moment belong to nobody.
        Choices.setText(ctx, LAST, ""); Choices.setTime(ctx, KEY, 0L)
        hourly(ctx); refresh(ctx); changed.value++
    }

    class Hour : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (!on(context)) return
            val pending = goAsync()
            CheckIns.scope.launch { try { take(context.applicationContext) } finally { pending.finish() } }
        }
    }
}

/** Android's own question about the step counter, and nothing around it. */
class AskStepsActivity : ComponentActivity() {
    private val ask = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) Steps.set(applicationContext, true) else Steps.changed.value++
        finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) { if (Build.VERSION.SDK_INT >= 29) ask.launch(Manifest.permission.ACTIVITY_RECOGNITION) else finish() }
    }
}
