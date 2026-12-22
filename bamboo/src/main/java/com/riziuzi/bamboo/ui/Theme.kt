package com.riziuzi.bamboo.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.riziuzi.bamboo.R

/**
 * Day or night look for the whole app. Day is the app as it has always been; night is AMOLED black with dark green
 * cards. Only the night-look renders switch it for now (round 9 shows every screen both ways before it ships).
 */
object AppLook {
    var night by mutableStateOf(false)
}

/** [day] in the day look, [night] in the night look: for a screen's own colours that are not in [Bamboo]. */
fun dayNight(day: Color, night: Color): Color = if (AppLook.night) night else day

/** One colour for the day look and one for the night look; reading it follows [AppLook.night]. */
private class Two(val day: Color, val night: Color) {
    val now: Color get() = if (AppLook.night) night else day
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

val Roboto = FontFamily(
    Font(R.font.roboto_300, FontWeight.Light),
    Font(R.font.roboto_400, FontWeight.Normal),
    Font(R.font.roboto_500, FontWeight.Medium),
    Font(R.font.roboto_700, FontWeight.Bold),
)

/** Digits that all have the same width, so a running clock never jitters (Ch 17, step 13). */
val TabularDigits = TextStyle(fontFamily = Roboto, fontFeatureSettings = "tnum")

private val type = Typography(
    displayLarge = TextStyle(fontFamily = Roboto, fontWeight = FontWeight.Light, fontSize = 46.sp, fontFeatureSettings = "tnum"),
    headlineMedium = TextStyle(fontFamily = Roboto, fontWeight = FontWeight.Medium, fontSize = 24.sp),
    titleLarge = TextStyle(fontFamily = Roboto, fontWeight = FontWeight.Medium, fontSize = 20.sp),
    titleMedium = TextStyle(fontFamily = Roboto, fontWeight = FontWeight.Medium, fontSize = 16.sp),
    bodyLarge = TextStyle(fontFamily = Roboto, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontFamily = Roboto, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp),
    labelLarge = TextStyle(fontFamily = Roboto, fontWeight = FontWeight.Medium, fontSize = 15.sp),
    labelMedium = TextStyle(fontFamily = Roboto, fontWeight = FontWeight.Medium, fontSize = 12.sp),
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
        )
    }
    MaterialTheme(
        colorScheme = scheme,
        typography = type,
        content = content,
    )
}
