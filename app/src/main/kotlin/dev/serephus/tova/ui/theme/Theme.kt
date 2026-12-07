package dev.serephus.tova.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** App-specific colours that are not part of [androidx.compose.material3.ColorScheme]. */
@Immutable
data class TovaColors(
    val headerBackground: Color,
)

private val DarkTovaColors = TovaColors(
    headerBackground = EverforestDarkBgDim,
)

private val LightTovaColors = TovaColors(
    headerBackground = EverforestLightBg1,
)

val LocalTovaColors = staticCompositionLocalOf { DarkTovaColors }

private val DarkColorScheme = darkColorScheme(
    primary = EverforestGreen,
    onPrimary = EverforestDarkBg0,
    primaryContainer = EverforestDarkBg3,
    onPrimaryContainer = EverforestDarkFg,
    secondary = EverforestAqua,
    onSecondary = EverforestDarkBg0,
    secondaryContainer = EverforestDarkBg2,
    onSecondaryContainer = EverforestDarkFg,
    tertiary = EverforestYellow,
    onTertiary = EverforestDarkBg0,
    tertiaryContainer = EverforestDarkBg2,
    onTertiaryContainer = EverforestDarkFg,
    background = EverforestDarkBg0,
    onBackground = EverforestDarkFg,
    surface = EverforestDarkBg0,
    onSurface = EverforestDarkFg,
    surfaceVariant = EverforestDarkBg1,
    onSurfaceVariant = EverforestDarkGrey2,
    surfaceTint = EverforestGreen,
    inverseSurface = EverforestDarkFg,
    inverseOnSurface = EverforestDarkBg0,
    inversePrimary = EverforestGreenLight,
    error = EverforestRed,
    onError = EverforestDarkBg0,
    errorContainer = Color(0xFF4A3437),
    onErrorContainer = EverforestRed,
    outline = EverforestDarkGrey1,
    outlineVariant = EverforestDarkBg2,
    scrim = Color.Black,
    surfaceDim = EverforestDarkBgDim,
    surfaceBright = EverforestDarkBg4,
    surfaceContainerLowest = EverforestDarkBgDim,
    surfaceContainerLow = Color(0xFF2A3237),
    surfaceContainer = EverforestDarkBg1,
    surfaceContainerHigh = EverforestDarkBg2,
    surfaceContainerHighest = EverforestDarkBg3,
)

private val LightColorScheme = lightColorScheme(
    primary = EverforestGreenLight,
    onPrimary = EverforestLightBg0,
    primaryContainer = EverforestLightBg3,
    onPrimaryContainer = EverforestLightFg,
    secondary = EverforestAquaLight,
    onSecondary = EverforestLightBg0,
    secondaryContainer = EverforestLightBg2,
    onSecondaryContainer = EverforestLightFg,
    tertiary = EverforestYellowLight,
    onTertiary = EverforestLightBg0,
    tertiaryContainer = EverforestLightBg2,
    onTertiaryContainer = EverforestLightFg,
    background = EverforestLightBg0,
    onBackground = EverforestLightFg,
    surface = EverforestLightBg0,
    onSurface = EverforestLightFg,
    surfaceVariant = EverforestLightBg1,
    onSurfaceVariant = EverforestLightGrey1,
    surfaceTint = EverforestGreenLight,
    inverseSurface = EverforestLightFg,
    inverseOnSurface = EverforestLightBg0,
    inversePrimary = EverforestGreen,
    error = EverforestRedLight,
    onError = EverforestLightBg0,
    errorContainer = Color(0xFFFADBD8),
    onErrorContainer = EverforestRedLight,
    outline = EverforestLightGrey2,
    outlineVariant = EverforestLightBg4,
    scrim = Color.Black,
    surfaceDim = EverforestLightBg3,
    surfaceBright = EverforestLightBg0,
    surfaceContainerLowest = EverforestLightBg0,
    surfaceContainerLow = Color(0xFFFAF7E8),
    surfaceContainer = EverforestLightBg1,
    surfaceContainerHigh = EverforestLightBg2,
    surfaceContainerHighest = EverforestLightBg3,
)

@Composable
fun TovaTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(
        LocalTovaColors provides if (darkTheme) DarkTovaColors else LightTovaColors,
    ) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
            typography = TovaTypography,
            content = content,
        )
    }
}
