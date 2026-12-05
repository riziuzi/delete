package com.riziuzi.utho.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.core.view.WindowCompat
import com.riziuzi.utho.R
import com.riziuzi.utho.core.Lang

val LocalLang = staticCompositionLocalOf { Lang.EN }

/** The board's colours for the current theme and accent (see Palette.kt). */
val LocalUtho = staticCompositionLocalOf { Palettes.of(false, "indigo") }

/** English or Hindi text for the current app language. */
@Composable
fun tr(en: String, hi: String): String = if (LocalLang.current == Lang.HI) hi else en

/** Roboto, as on the board (the phone's own font may differ, e.g. OnePlus Sans). */
val Roboto = FontFamily(
    Font(R.font.roboto_300, FontWeight.Light),
    Font(R.font.roboto_400, FontWeight.Normal),
    Font(R.font.roboto_500, FontWeight.Medium),
    Font(R.font.roboto_700, FontWeight.Bold),
    Font(R.font.roboto_700, FontWeight.SemiBold),
)

private fun typography(): Typography {
    val base = Typography()
    fun TextStyle.r() = copy(fontFamily = Roboto)
    return Typography(
        displayLarge = base.displayLarge.r(), displayMedium = base.displayMedium.r(), displaySmall = base.displaySmall.r(),
        headlineLarge = base.headlineLarge.r(), headlineMedium = base.headlineMedium.r(), headlineSmall = base.headlineSmall.r(),
        titleLarge = base.titleLarge.r(), titleMedium = base.titleMedium.r(), titleSmall = base.titleSmall.r(),
        bodyLarge = base.bodyLarge.r(), bodyMedium = base.bodyMedium.r(), bodySmall = base.bodySmall.r(),
        labelLarge = base.labelLarge.r(), labelMedium = base.labelMedium.r(), labelSmall = base.labelSmall.r(),
    )
}

/** Accent names for the Look screen; the colours themselves come from the board palette. */
data class Accent(val key: String, val en: String, val hi: String)

object Accents {
    val all = listOf(
        Accent("indigo", "Indigo", "Indigo"),
        Accent("teal", "Teal", "Teal"),
        Accent("plum", "Plum", "Plum"),
        Accent("rose", "Rose", "Rose"),
        Accent("ocean", "Ocean", "Ocean"),
    )
    fun byKey(key: String) = all.firstOrNull { it.key == key } ?: all[0]
}

/** Material colours made from the board palette, for the few Material parts still used (dialogs, fields, pickers). */
fun colorSchemeFor(p: UthoPalette): androidx.compose.material3.ColorScheme {
    val base = if (p.dark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = p.afill, onPrimary = Color.White,
        primaryContainer = p.acont, onPrimaryContainer = if (p.dark) p.ink else p.adeep,
        secondary = p.sectext, onSecondary = Color.White,
        secondaryContainer = p.seccont, onSecondaryContainer = p.ink,
        tertiary = p.oktext, tertiaryContainer = p.okcont,
        background = p.bg, onBackground = p.ink,
        surface = p.surf, onSurface = p.ink,
        surfaceVariant = p.n2, onSurfaceVariant = p.muted,
        surfaceContainerLowest = p.surf, surfaceContainerLow = p.surf, surfaceContainer = p.surf,
        surfaceContainerHigh = p.surf, surfaceContainerHighest = p.n2,
        surfaceTint = p.afill,
        outline = p.out, outlineVariant = p.line,
        inverseSurface = p.ink, inverseOnSurface = p.bg,
    )
}

fun colorSchemeFor(dark: Boolean, accentKey: String) = colorSchemeFor(Palettes.of(dark, accentKey))

@Composable
fun UthoTheme(theme: String, lang: Lang, accent: String = "indigo", content: @Composable () -> Unit) {
    val dark = when (theme) {
        "dark" -> true
        "light" -> false
        else -> isSystemInDarkTheme()
    }
    // Status and navigation bar icons follow the app's theme, not the phone's (dark icons on a dark screen were invisible).
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            var c = view.context
            while (c is android.content.ContextWrapper && c !is android.app.Activity) c = c.baseContext
            (c as? android.app.Activity)?.window?.let { w ->
                WindowCompat.getInsetsController(w, view).apply {
                    isAppearanceLightStatusBars = !dark
                    isAppearanceLightNavigationBars = !dark
                }
            }
        }
    }
    val palette = remember(dark, accent) { Palettes.of(dark, accent) }
    val scheme = remember(palette) { colorSchemeFor(palette) }
    val type = remember { typography() }
    CompositionLocalProvider(LocalLang provides lang, LocalUtho provides palette) {
        MaterialTheme(colorScheme = scheme, typography = type) {
            // Text without its own colour follows the theme, in Roboto like the board.
            CompositionLocalProvider(LocalContentColor provides palette.ink, content = content)
        }
    }
}
