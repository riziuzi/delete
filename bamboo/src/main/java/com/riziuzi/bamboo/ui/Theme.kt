package com.riziuzi.bamboo.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.riziuzi.bamboo.R

/** Colours from the handbook's UI chapter (Ch 17): calm emerald and sage, warm soil, soft light. */
object Bamboo {
    val Emerald = Color(0xFF34B082)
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
    val Ink = Color(0xFF1E2B26)
    val InkSoft = Color(0xFF5B6B64)
    val Paper = Color(0xFFF4F7F2)
    val Card = Color(0xFFFFFFFF)
    val Selected = Color(0xFFE7F6EE)
    val Mint = Color(0xFFE6F4EC)
    val Track = Color(0xFFD4DBD7)
    val Gold = Color(0xFFE5B84B)
    val Terracotta = Color(0xFFB84A42)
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
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Bamboo.Emerald,
            onPrimary = Color.White,
            background = Bamboo.Paper,
            surface = Bamboo.Card,
            onSurface = Bamboo.Ink,
            onBackground = Bamboo.Ink,
            secondaryContainer = Bamboo.Selected,
        ),
        typography = type,
        content = content,
    )
}
