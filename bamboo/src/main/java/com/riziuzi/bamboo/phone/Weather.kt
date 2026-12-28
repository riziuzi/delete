package com.riziuzi.bamboo.phone

import android.content.Context
import com.riziuzi.bamboo.focus.CheckIns
import com.riziuzi.bamboo.morning.Place
import com.riziuzi.bamboo.web.Choices
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import kotlin.math.roundToInt

/**
 * The weather outside, drawn softly behind Home. Only for a person who switched it on in Settings, with the phone's rough
 * location or with a town they typed. Nothing is sent before that, and then only the place, rounded to about ten
 * kilometres, or the town's name once. Open-Meteo answers
 * (CC BY 4.0, free for apps that earn nothing; an app with a price needs its paid plan).
 */
object Weather {
    /** What one answer says: rain, snow, fog, wind, sun, or nothing worth drawing. */
    data class Now(val kind: String?, val at: Long)

    /** Changes when a new answer or a new town came, so the screens read it again. */
    val changed = MutableStateFlow(0)

    private const val FRESH = 60 * 60_000L
    /** An old answer says nothing about now. */
    private const val STALE = 3 * 60 * 60_000L

    /** The town as it is shown in Settings; empty: no weather. */
    fun town(ctx: Context): String = Choices.text(ctx, "wxtown")

    /** The weather follows the phone's rough location instead of a typed town. */
    const val HERE = "Where you are"

    fun now(ctx: Context, t: Long = System.currentTimeMillis()): String? =
        if (town(ctx).isEmpty() || t - Choices.time(ctx, "wx") > STALE) null else Choices.text(ctx, "wx").ifEmpty { null }

    /** The WMO code and the wind in km/h, as one of five kinds. A storm is only rain here: no lightning, no alarm. */
    fun kind(code: Int, wind: Double): String? = when (code) {
        in 71..77, 85, 86 -> "snow"
        in 51..67, in 80..82, in 95..99 -> "rain"
        45, 48 -> "fog"
        else -> if (wind >= 30) "wind" else if (code <= 1) "sun" else null
    }

    /** Rounded so that it names a region, not a street. */
    fun rough(x: Double): String = String.format(Locale.US, "%.1f", (x * 10).roundToInt() / 10.0)

    fun place(json: String): Triple<String, String, String>? {
        val r = JSONObject(json).optJSONArray("results")?.optJSONObject(0) ?: return null
        val name = listOf(r.optString("name"), r.optString("country")).filter { it.isNotBlank() }.joinToString(", ")
        return Triple(name, rough(r.getDouble("latitude")), rough(r.getDouble("longitude")))
    }

    fun read(json: String): String? = JSONObject(json).getJSONObject("current").let { kind(it.getInt("weather_code"), it.optDouble("wind_speed_10m", 0.0)) }

    /** The rough location of the phone is used from now on. The permission was given before. */
    suspend fun here(ctx: Context, said: (String) -> Unit = {}) {
        val at = Place.where(ctx)
        if (at == null) { said("Location is not available. Turn on Location, or enter your town."); changed.value++; return }
        Choices.setText(ctx, "wxtown", HERE); Choices.setText(ctx, "wxat", "${rough(at.lat)};${rough(at.lon)}"); Choices.setTime(ctx, "wx", 0L)
        changed.value++
        refresh(ctx)
    }

    /** The town typed in Settings; empty switches the weather off and forgets the place. [said]: a word for the person. */
    fun choose(ctx: Context, typed: String, said: (String) -> Unit) {
        val q = typed.trim().take(60)
        if (q.isEmpty()) { listOf("wxtown", "wxat", "wx").forEach { Choices.setText(ctx, it, "") }; changed.value++; return }
        CheckIns.scope.launch {
            val p = runCatching { place(get("https://geocoding-api.open-meteo.com/v1/search?count=1&language=en&name=" + URLEncoder.encode(q, "UTF-8"))) }
            val hit = p.getOrNull()
            if (hit == null) { said(if (p.isFailure) "No internet connection" else "Town not found"); changed.value++; return@launch }
            Choices.setText(ctx, "wxtown", hit.first); Choices.setText(ctx, "wxat", "${hit.second};${hit.third}"); Choices.setTime(ctx, "wx", 0L)
            changed.value++
            refresh(ctx)
        }
    }

    /** Asked when Bamboo is opened, at most once an hour. Without internet the sky simply stays clear. */
    fun refresh(ctx: Context) {
        if (Choices.text(ctx, "wxat").isEmpty() || System.currentTimeMillis() - Choices.time(ctx, "wx") < FRESH) return
        CheckIns.scope.launch {
            // Somebody who travels gets the weather of the new place.
            if (town(ctx) == HERE && Place.allowed(ctx)) Place.where(ctx)?.let { Choices.setText(ctx, "wxat", "${rough(it.lat)};${rough(it.lon)}") }
            val at = Choices.text(ctx, "wxat").split(';').takeIf { it.size == 2 } ?: return@launch
            val r = runCatching { read(get("https://api.open-meteo.com/v1/forecast?latitude=${at[0]}&longitude=${at[1]}&current=weather_code,wind_speed_10m")) }
            if (r.isSuccess) { Choices.setText(ctx, "wx", r.getOrNull().orEmpty()); Choices.setTime(ctx, "wx", System.currentTimeMillis()); changed.value++ }
        }
    }

    private fun get(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 8_000; c.readTimeout = 8_000
            check(c.responseCode == 200) { "answer ${c.responseCode}" }
            return c.inputStream.bufferedReader().use { it.readText().take(200_000) }
        } finally { c.disconnect() }
    }
}
