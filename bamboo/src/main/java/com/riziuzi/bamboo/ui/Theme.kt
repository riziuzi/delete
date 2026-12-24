package com.riziuzi.bamboo.ui

import android.content.Context
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.riziuzi.bamboo.R
import com.riziuzi.bamboo.ui.lanterns.LanternDay
import kotlinx.coroutines.delay

/**
 * Day or night look for the whole app. Day is the app as it has always been; night is AMOLED black with dark green
 * cards. Settings › Look picks it: by the clock (the default: night from 7:45 pm to 5:45 am, the middle of dusk and
 * dawn on the home's sky), always day, or always night. The phone's own dark mode is not followed.
 *
 * The look is a number, [k]: 0 is day, 1 is night. It eases over 0.6 s when it turns, and while the sun is dragged
 * along the home's arc it follows the time the sun points at ([preview]), so the whole app dusks and dawns with it.
 */
object AppLook {
    var k by mutableFloatStateOf(0f)

    /** The night look is on (more than half way there). Setting it jumps straight to that look. */
    var night: Boolean
        get() = k >= 0.5f
        set(v) {
            k = if (v) 1f else 0f
        }

    enum class Mode { TIME, DAY, NIGHT }

    var mode by mutableStateOf(Mode.TIME)
        private set

    /** The look of the time the home's sun is dragged to (0..1); null while it is not dragged. Used by the clock mode. */
    var preview by mutableStateOf<Float?>(null)

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("ui", Context.MODE_PRIVATE)

    /** Before an activity's first frame: the saved mode and the look it gives now, so nothing flashes. */
    fun start(ctx: Context) {
        mode = runCatching { Mode.valueOf(prefs(ctx).getString("look", null) ?: "") }.getOrDefault(Mode.TIME)
        k = goal(mode, nightAt(nowMinute()))
    }

    /** A new mode; [FollowLook] eases the look to it. */
    fun set(ctx: Context, m: Mode) {
        prefs(ctx).edit().putString("look", m.name).apply()
        mode = m
    }

    fun goal(m: Mode, clockNight: Boolean): Float = when (m) {
        Mode.TIME -> if (clockNight) 1f else 0f
        Mode.DAY -> 0f
        Mode.NIGHT -> 1f
    }

    /** By the clock: night once the home's sky is more than half way into the night (tests keep the day). */
    fun nightAt(minute: Float): Boolean = !Motion.calm && LanternDay.nightness(minute) >= 0.5f

    /** For the dragged sun: the look eases across dusk and dawn instead of flipping (nightness already eases). */
    fun lookAt(minute: Float): Float = LanternDay.nightness(minute)

    fun nowMinute(): Float {
        val t = java.time.LocalTime.now()
        return t.hour * 60f + t.minute + t.second / 60f
    }
}

/**
 * In each activity's content: keeps [AppLook.k] in step with the mode and the clock (read every 20 s), and with the
 * home's dragged sun while there is one.
 */
@Composable
fun FollowLook() {
    var minute by remember { mutableFloatStateOf(AppLook.nowMinute()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(20_000)
            minute = AppLook.nowMinute()
        }
    }
    val goal = AppLook.goal(AppLook.mode, AppLook.nightAt(minute))
    val dragged by remember { derivedStateOf { AppLook.preview != null && AppLook.mode == AppLook.Mode.TIME } }
    LaunchedEffect(goal, dragged) {
        if (dragged) {
            snapshotFlow { AppLook.preview }.collect { p -> if (p != null) AppLook.k = p }
        } else if (AppLook.k != goal) {
            animate(AppLook.k, goal, animationSpec = tween(600)) { v, _ -> AppLook.k = v }
        }
    }
}

/** [day] in the day look, [night] in the night look: for a screen's own colours that are not in [Bamboo]. */
fun dayNight(day: Color, night: Color): Color = mix(day, night)

/** [day] and [night] mixed by the look ([AppLook.k]): exactly one of them, except while the look turns. */
private fun mix(day: Color, night: Color): Color {
    val k = AppLook.k
    return if (k <= 0f) day else if (k >= 1f) night else lerp(day, night, k)
}

/** One colour for the day look and one for the night look; reading it follows [AppLook.night]. */
private class Two(val day: Color, val night: Color) {
    val now: Color get() = mix(day, night)
}

private val paper = Two(Color(0xFFF4F7F2), Color(0xFF000000))
private val card = Two(Color(0xFFFFFFFF), Color(0xFF0F1A18))
private val ink = Two(Color(0xFF1E2B26), Color(0xFFE3ECE7))
private val inkSoft = Two(Color(0xFF5B6B64), Color(0xFF8FA39B))
private val track = Two(Color(0xFFD4DBD7), Color(0xFF24332F))
private val selected = Two(Color(0xFFE7F6EE), Color(0xFF12352A))
private val mint = Two(Color(0xFFE6F4EC), Color(0xFF0E2A21))
private val emerald = Two(Color(0xFF34B082), Color(0xFF3FBF8F))
private val terracotta = Two(Color(0xFFB84A42), Color(0xFFE0675C))

/** Colours from the handbook's UI chapter (Ch 17): calm emerald and sage, warm soil, soft light. */
object Bamboo {
    val Emerald: Color get() = emerald.now
    val IdleTop = Color(0xFF3FB888)
    val IdleBottom = Color(0xFF2BA379)
    val ActiveTop = Color(0xFF288469)
    val ActiveBottom = Color(0xFF1E6F5C)
    val NightTop = Color(0xFF1F4A52)
    val NightBottom = Color(0xFF14323A)
    val Moon = Color(0xFFF3EFD8)
    val Turf = Color(0xFF86C667)
    val TurfDark = Color(0xFF6BAE4E)
    val Soil = Color(0xFF7D5E48)
    val SoilDark = Color(0xFF594132)
    val Rim = Color(0xFFE9F8E6)
    val Beam = Color(0xFFB8E986)
    val BeamLight = Color(0xFFE2F7C3)
    val Spot = Color(0xFFA8E079)
    val Culm = Color(0xFF5FA64A)
    val CulmNode = Color(0xFF3F7F33)
    val Leaf = Color(0xFF9BD67A)
    val Ink: Color get() = ink.now
    val InkSoft: Color get() = inkSoft.now
    val Paper: Color get() = paper.now
    val Card: Color get() = card.now
    val Selected: Color get() = selected.now
    val Mint: Color get() = mint.now
    val Track: Color get() = track.now
    val Gold = Color(0xFFE5B84B)
    val Terracotta: Color get() = terracotta.now
}

/** One hand for the whole app: the same round letters as in the drawn screens. */
val AppFont = FontFamily(
    Font(R.font.nunito_300, FontWeight.Light),
    Font(R.font.nunito_500, FontWeight.Normal),
    Font(R.font.nunito_700, FontWeight.Medium),
    Font(R.font.nunito_800, FontWeight.SemiBold),
    Font(R.font.nunito_800, FontWeight.Bold),
)

/** Digits that all have the same width, so a running clock never jitters (Ch 17, step 13). */
val TabularDigits = TextStyle(fontFamily = AppFont, fontFeatureSettings = "tnum")

private val type = Typography(
    displayLarge = TextStyle(fontFamily = AppFont, fontWeight = FontWeight.Light, fontSize = 46.sp, fontFeatureSettings = "tnum"),
    headlineMedium = TextStyle(fontFamily = AppFont, fontWeight = FontWeight.Medium, fontSize = 24.sp),
    titleLarge = TextStyle(fontFamily = AppFont, fontWeight = FontWeight.Medium, fontSize = 20.sp),
    titleMedium = TextStyle(fontFamily = AppFont, fontWeight = FontWeight.Medium, fontSize = 16.sp),
    bodyLarge = TextStyle(fontFamily = AppFont, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontFamily = AppFont, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp),
    labelLarge = TextStyle(fontFamily = AppFont, fontWeight = FontWeight.Medium, fontSize = 15.sp),
    labelMedium = TextStyle(fontFamily = AppFont, fontWeight = FontWeight.Medium, fontSize = 12.sp),
)

@Composable
fun BambooTheme(content: @Composable () -> Unit) {
    val scheme = if (AppLook.night) {
        darkColorScheme(
            primary = Bamboo.Emerald,
            onPrimary = Color.White,
            background = Bamboo.Paper,
            surface = Bamboo.Card,
            onSurface = Bamboo.Ink,
            onBackground = Bamboo.Ink,
            onSurfaceVariant = Bamboo.InkSoft,
            surfaceVariant = Bamboo.Card,
            outline = Color(0xFF5F6F69),
            outlineVariant = Bamboo.Track,
            secondaryContainer = Bamboo.Selected,
            onSecondaryContainer = Bamboo.Ink,
            surfaceContainerLowest = Color(0xFF000000),
            surfaceContainerLow = Color(0xFF0B1311),
            surfaceContainer = Color(0xFF0F1A18),
            surfaceContainerHigh = Color(0xFF15221F),
            surfaceContainerHighest = Color(0xFF1E2B27),
            surfaceBright = Color(0xFF22302C),
            surfaceDim = Color(0xFF000000),
        )
    } else {
        lightColorScheme(
            primary = Bamboo.Emerald,
            onPrimary = Color.White,
            background = Bamboo.Paper,
            surface = Bamboo.Card,
            onSurface = Bamboo.Ink,
            onBackground = Bamboo.Ink,
            secondaryContainer = Bamboo.Selected,
            surfaceContainerHighest = Color(0xFFE1E8E4),
            outline = Color(0xFF93A39C),
        )
    }
    MaterialTheme(
        colorScheme = scheme,
        typography = type,
        content = content,
    )
}
