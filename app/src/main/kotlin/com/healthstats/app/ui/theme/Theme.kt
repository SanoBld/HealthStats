package com.healthstats.app.ui.theme

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.dynamicDarkColorScheme
import com.materialkolor.PaletteStyle
import com.materialkolor.dynamiccolor.ColorSpec
import com.materialkolor.material3.dynamicColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.healthstats.app.data.local.ThemeMode

@Composable
fun isDarkFor(mode: ThemeMode): Boolean = when (mode) {
    ThemeMode.System -> isSystemInDarkTheme()
    ThemeMode.Light -> false
    ThemeMode.Dark -> true
}

/** Dark scheme with real black surfaces (saves battery on AMOLED screens). */
private fun ColorScheme.pureBlack(): ColorScheme = copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceDim = Color.Black,
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF0B0B0B),
    surfaceContainer = Color(0xFF121212),
    surfaceContainerHigh = Color(0xFF1B1B1B),
    surfaceContainerHighest = Color(0xFF242424),
)

/** Every color glides to its new value when the theme changes (light/dark, wallpaper...), with the expressive effects spring. */
@Composable
private fun animateColorScheme(target: ColorScheme, motion: MotionScheme): ColorScheme {
    val spec = motion.defaultEffectsSpec<Color>()
    @Composable
    fun a(c: Color): Color = animateColorAsState(c, animationSpec = spec, label = "scheme").value
    return target.copy(
        primary = a(target.primary), onPrimary = a(target.onPrimary),
        primaryContainer = a(target.primaryContainer), onPrimaryContainer = a(target.onPrimaryContainer),
        secondary = a(target.secondary), onSecondary = a(target.onSecondary),
        secondaryContainer = a(target.secondaryContainer), onSecondaryContainer = a(target.onSecondaryContainer),
        tertiary = a(target.tertiary), onTertiary = a(target.onTertiary),
        tertiaryContainer = a(target.tertiaryContainer), onTertiaryContainer = a(target.onTertiaryContainer),
        background = a(target.background), onBackground = a(target.onBackground),
        surface = a(target.surface), onSurface = a(target.onSurface),
        surfaceVariant = a(target.surfaceVariant), onSurfaceVariant = a(target.onSurfaceVariant),
        surfaceContainerLowest = a(target.surfaceContainerLowest), surfaceContainerLow = a(target.surfaceContainerLow),
        surfaceContainer = a(target.surfaceContainer), surfaceContainerHigh = a(target.surfaceContainerHigh),
        surfaceContainerHighest = a(target.surfaceContainerHighest),
        error = a(target.error), onError = a(target.onError),
        errorContainer = a(target.errorContainer), onErrorContainer = a(target.onErrorContainer),
        outline = a(target.outline), outlineVariant = a(target.outlineVariant),
    )
}

/** Palette styles of material-kolor, in the order of the settings list. */
private val Palettes = listOf(
    PaletteStyle.TonalSpot, PaletteStyle.Neutral, PaletteStyle.Vibrant, PaletteStyle.Expressive,
    PaletteStyle.Rainbow, PaletteStyle.FruitSalad, PaletteStyle.Monochrome, PaletteStyle.Content,
)

/** Color scheme built from one accent color. Returns null if the library fails (the app then uses its default colors). */
private fun seedScheme(seed: Color, dark: Boolean, palette: Int, contrast: Int): ColorScheme? = try {
    dynamicColorScheme(
        seedColor = seed,
        isDark = dark,
        style = Palettes[palette.coerceIn(0, Palettes.lastIndex)],
        contrastLevel = when (contrast) { 1 -> 0.5; 2 -> 1.0; else -> 0.0 },
        specVersion = ColorSpec.SpecVersion.SPEC_2025,
    )
} catch (e: Throwable) {
    null
}

@Composable
fun HealthStatsTheme(
    mode: ThemeMode,
    dynamic: Boolean,
    pureBlack: Boolean = false,
    seed: Color = Color(0xFFC00040),
    palette: Int = 0,
    contrast: Int = 0,
    content: @Composable () -> Unit,
) {
    val dark = isDarkFor(mode)
    val ctx = LocalContext.current
    val custom = remember(seed, dark, palette, contrast) { seedScheme(seed, dark, palette, contrast) }
    val base = when {
        dynamic && Build.VERSION.SDK_INT >= 31 -> if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        custom != null -> custom
        dark -> DarkColors
        else -> LightColors
    }
    val scheme = if (dark && pureBlack) base.pureBlack() else base
    val motion = remember { MotionScheme.expressive() }
    MaterialExpressiveTheme(
        colorScheme = animateColorScheme(scheme, motion),
        motionScheme = motion,
        typography = AppTypography,
        shapes = AppShapes,
        content = content,
    )
}
