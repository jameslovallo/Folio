package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.data.model.ThemeMode

private val FolioLightColorScheme = lightColorScheme(
    primary = FolioTealLight,
    onPrimary = FolioOnTealLight,
    primaryContainer = FolioTealContainerLight,
    onPrimaryContainer = FolioOnTealContainerLight,
    secondary = FolioAmberLight,
    onSecondary = FolioOnAmberLight,
    secondaryContainer = FolioAmberContainerLight,
    onSecondaryContainer = FolioOnAmberContainerLight,
    tertiary = FolioPlumLight,
    onTertiary = FolioOnPlumLight,
    tertiaryContainer = FolioPlumContainerLight,
    onTertiaryContainer = FolioOnPlumContainerLight,
    background = FolioBackgroundLight,
    onBackground = FolioOnBackgroundLight,
    surface = FolioSurfaceLight,
    onSurface = FolioOnSurfaceLight,
    surfaceVariant = FolioSurfaceVariantLight,
    onSurfaceVariant = FolioOnSurfaceVariantLight,
    surfaceContainerLowest = FolioSurfaceContainerLowestLight,
    surfaceContainerLow = FolioSurfaceContainerLowLight,
    surfaceContainer = FolioSurfaceContainerLight,
    surfaceContainerHigh = FolioSurfaceContainerHighLight,
    surfaceContainerHighest = FolioSurfaceContainerHighestLight,
    outline = FolioOutlineLight,
    outlineVariant = FolioOutlineVariantLight
)

private val FolioDarkColorScheme = darkColorScheme(
    primary = FolioTealDark,
    onPrimary = FolioOnTealDark,
    primaryContainer = FolioTealContainerDark,
    onPrimaryContainer = FolioOnTealContainerDark,
    secondary = FolioAmberDark,
    onSecondary = FolioOnAmberDark,
    secondaryContainer = FolioAmberContainerDark,
    onSecondaryContainer = FolioOnAmberContainerDark,
    tertiary = FolioPlumDark,
    onTertiary = FolioOnPlumDark,
    tertiaryContainer = FolioPlumContainerDark,
    onTertiaryContainer = FolioOnPlumContainerDark,
    background = FolioBackgroundDark,
    onBackground = FolioOnBackgroundDark,
    surface = FolioSurfaceDark,
    onSurface = FolioOnSurfaceDark,
    surfaceVariant = FolioSurfaceVariantDark,
    onSurfaceVariant = FolioOnSurfaceVariantDark,
    surfaceContainerLowest = FolioSurfaceContainerLowestDark,
    surfaceContainerLow = FolioSurfaceContainerLowDark,
    surfaceContainer = FolioSurfaceContainerDark,
    surfaceContainerHigh = FolioSurfaceContainerHighDark,
    surfaceContainerHighest = FolioSurfaceContainerHighestDark,
    outline = FolioOutlineDark,
    outlineVariant = FolioOutlineVariantDark
)

val FolioShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun FolioTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> FolioDarkColorScheme
        else -> FolioLightColorScheme
    }

    val chartColors = if (darkTheme) DarkFolioChartColors else LightFolioChartColors

    CompositionLocalProvider(LocalFolioChartColors provides chartColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = FolioTypography,
            shapes = FolioShapes,
            content = content
        )
    }
}
