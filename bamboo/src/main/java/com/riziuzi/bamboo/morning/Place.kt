package com.riziuzi.bamboo.morning

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.riziuzi.bamboo.web.Choices
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate
import java.time.LocalTime
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.cos
import kotlin.math.hypot

/** A place, only as exact as a part of a town. */
data class Spot(val lat: Double, val lon: Double) {
    fun km(o: Spot) = hypot((lat - o.lat) * 111.2, (lon - o.lon) * 111.2 * cos(Math.toRadians((lat + o.lat) / 2)))
    fun encode() = String.format(Locale.US, "%.2f:%.2f", lat, lon)

    companion object { fun decode(s: String) = s.split(':').let { f -> runCatching { Spot(f[0].toDouble(), f[1].toDouble()) }.getOrNull() } }
}

/** Where somebody usually sleeps, and what they decided about the alarm in other places. */
object PlaceRule {
    /** The phone's rough position is a few kilometres wide, so anything nearer counts as the same place. */
    const val NEAR = 5.0
    private const val NIGHTS = 3

    /** The place of most of the last nights; null as long as three nights in one place have not been seen. */
    fun usual(nights: List<Spot>): Spot? =
        nights.takeLast(21).let { l -> l.maxByOrNull { a -> l.count { a.km(it) < NEAR } }?.takeIf { a -> l.count { a.km(it) < NEAR } >= NIGHTS } }

    /** "home", "ask", "quiet" (the alarm was paused here before) or "ring"; null when nothing is known yet. */
    fun say(now: Spot, usual: Spot?, chosen: List<Pair<Spot, Boolean>>): String? = when {
        usual == null -> null
        now.km(usual) < NEAR -> "home"
        else -> chosen.lastOrNull { now.km(it.first) < NEAR }?.let { if (it.second) "quiet" else "ring" } ?: "ask"
    }
}

/**
 * "This is not your usual room." Only when it was switched on in Settings, and only while Bamboo is open in the evening: the
 * rough place is looked up, compared with the usual one, and never sent anywhere. So no permission for the background is
 * needed.
 */
object Place {
    /** Goes up when the answer changed, so that the screens look again. */
    val changed = MutableStateFlow(0)

    fun allowed(ctx: Context) = ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
    fun on(ctx: Context) = Choices.on(ctx, "place") && allowed(ctx)
    private fun nights(ctx: Context) = Choices.text(ctx, "placenights").split(';').mapNotNull { l -> l.split(',').takeIf { it.size == 2 }?.let { f -> Spot.decode(f[1])?.let { f[0] to it } } }
    private fun chosen(ctx: Context) = Choices.text(ctx, "placechosen").split(';').mapNotNull { l -> l.split(',').takeIf { it.size == 2 }?.let { f -> Spot.decode(f[0])?.let { it to (f[1] == "1") } } }
    private fun now(ctx: Context) = Spot.decode(Choices.text(ctx, "placenow"))

    /** What this evening's place means; "" outside the evening and as long as the switch is off. */
    fun say(ctx: Context): String = if (!on(ctx) || Choices.text(ctx, "placeday") != LocalDate.now().toString()) "" else now(ctx)?.let { PlaceRule.say(it, PlaceRule.usual(nights(ctx).map { n -> n.second }), chosen(ctx)) }.orEmpty()

    /** Bamboo was opened. After seven in the evening it looks once where it is. */
    suspend fun look(ctx: Context) {
        val today = LocalDate.now().toString()
        if (!on(ctx) || LocalTime.now().hour < 19 || Choices.text(ctx, "placeday") == today) return
        val at = find(ctx) ?: return
        // Tonight counts as one of the nights only after it was compared with the others.
        Choices.setText(ctx, "placenow", at.encode()); Choices.setText(ctx, "placeday", today)
        val s = say(ctx)
        if (s == "quiet") pause(ctx)
        Choices.setText(ctx, "placenights", (nights(ctx).filter { it.first != today } + (today to at)).takeLast(21).joinToString(";") { "${it.first},${it.second.encode()}" })
        changed.value++
    }

    /** What was decided for this place; it is not asked here again. */
    suspend fun choose(ctx: Context, quiet: Boolean) {
        val at = now(ctx) ?: return
        Choices.setText(ctx, "placechosen", (chosen(ctx).filter { it.first.km(at) >= PlaceRule.NEAR } + (at to quiet)).takeLast(20).joinToString(";") { "${it.first.encode()},${if (it.second) 1 else 0}" })
        if (quiet) pause(ctx)
    }

    private suspend fun pause(ctx: Context) {
        val o = Morning.off(ctx)
        Morning.setOff(ctx, o.copy(days = o.days + LocalDate.now().plusDays(1)))
        com.riziuzi.bamboo.sleep.SleepEngine.nightsChanged(ctx)
    }

    /** The rough location of this moment, or null when it is not allowed or the phone does not know it. */
    suspend fun where(ctx: Context): Spot? = if (allowed(ctx)) find(ctx) else null

    @SuppressLint("MissingPermission")
    private suspend fun find(ctx: Context): Spot? {
        val m = ctx.getSystemService(LocationManager::class.java) ?: return null
        val p = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER, LocationManager.GPS_PROVIDER).filter { runCatching { m.isProviderEnabled(it) }.getOrDefault(false) }
        fun spot(l: Location) = Spot(l.latitude, l.longitude)
        p.mapNotNull { runCatching { m.getLastKnownLocation(it) }.getOrNull() }.maxByOrNull { it.time }?.takeIf { System.currentTimeMillis() - it.time < 2 * 3_600_000L }?.let { return spot(it) }
        val by = p.firstOrNull { it == LocationManager.NETWORK_PROVIDER } ?: return null
        if (Build.VERSION.SDK_INT < 30) return null
        return withTimeoutOrNull(12_000) {
            suspendCancellableCoroutine { c ->
                val stop = CancellationSignal()
                c.invokeOnCancellation { stop.cancel() }
                runCatching { m.getCurrentLocation(by, stop, ctx.mainExecutor) { l -> if (c.isActive) c.resume(l?.let(::spot)) } }.onFailure { if (c.isActive) c.resume(null) }
            }
        }
    }
}

/** Android's own question for the rough place, and nothing else. Refused: the switch goes back. */
class AskPlaceActivity : ComponentActivity() {
    private val ask = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (intent.getBooleanExtra(WEATHER, false)) {
            if (ok) com.riziuzi.bamboo.focus.CheckIns.scope.launch { com.riziuzi.bamboo.phone.Weather.here(applicationContext) }
        } else Choices.set(this, "place", ok)
        Place.changed.value++
        finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) ask.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
    }

    companion object {
        private const val WEATHER = "weather"

        fun intent(ctx: Context, weather: Boolean = false) = Intent(ctx, AskPlaceActivity::class.java).putExtra(WEATHER, weather).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
