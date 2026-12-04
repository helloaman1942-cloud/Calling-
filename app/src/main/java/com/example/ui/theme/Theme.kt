package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

enum class AppThemeMode(val label: String) {
    SYSTEM("System"),
    DARK("Obsidian Dark"),
    LIGHT("Titanium Light")
}

@Immutable
data class VivaSemanticColors(
    val connected: Color,
    val warning: Color,
    val danger: Color,
    val signalAccent: Color,
    val bezelBorder: Color,
    val cardGradientStart: Color,
    val cardGradientEnd: Color,
    val isDark: Boolean
)

val LocalVivaColors = staticCompositionLocalOf {
    VivaSemanticColors(
        connected = EmeraldSignal,
        warning = AmberWarn,
        danger = CrimsonAlert,
        signalAccent = CyanElectric,
        bezelBorder = ObsidianOutline,
        cardGradientStart = ObsidianSurfaceVariant,
        cardGradientEnd = ObsidianSurface,
        isDark = true
    )
}

private val DarkColorScheme = darkColorScheme(
    primary = CyanElectric,
    onPrimary = Color(0xFF001F29),
    primaryContainer = Color(0xFF003B4D),
    onPrimaryContainer = Color(0xFFB3F4FF),
    secondary = EmeraldSignal,
    onSecondary = Color(0xFF002114),
    secondaryContainer = Color(0xFF083D28),
    onSecondaryContainer = Color(0xFFA7F9D2),
    tertiary = AmberWarn,
    onTertiary = Color(0xFF2B1700),
    error = CrimsonAlert,
    onError = Color(0xFF330007),
    errorContainer = Color(0xFF4C0D17),
    onErrorContainer = Color(0xFFFFD9DC),
    background = ObsidianBg,
    onBackground = ObsidianTextPrimary,
    surface = ObsidianSurface,
    onSurface = ObsidianTextPrimary,
    surfaceVariant = ObsidianSurfaceVariant,
    onSurfaceVariant = ObsidianTextSecondary,
    outline = ObsidianOutline,
    outlineVariant = Color(0xFF1E2838)
)

private val LightColorScheme = lightColorScheme(
    primary = CyanCobalt,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD6E9FF),
    onPrimaryContainer = Color(0xFF00254D),
    secondary = EmeraldDeep,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD0F5E4),
    onSecondaryContainer = Color(0xFF002817),
    tertiary = AmberDeep,
    onTertiary = Color.White,
    error = CrimsonDeep,
    onError = Color.White,
    errorContainer = Color(0xFFFFE2E5),
    onErrorContainer = Color(0xFF41000A),
    background = TitaniumBg,
    onBackground = TitaniumTextPrimary,
    surface = TitaniumSurface,
    onSurface = TitaniumTextPrimary,
    surfaceVariant = TitaniumSurfaceVariant,
    onSurfaceVariant = TitaniumTextSecondary,
    outline = TitaniumOutline,
    outlineVariant = Color(0xFFDDE5F0)
)

val VivaShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(36.dp)
)

@Composable
fun VivaBluetoothTheme(
    themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val useDark = when (themeMode) {
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
        AppThemeMode.DARK -> true
        AppThemeMode.LIGHT -> false
    }

    val colorScheme = if (useDark) DarkColorScheme else LightColorScheme
    val semanticColors = if (useDark) {
        VivaSemanticColors(
            connected = EmeraldSignal,
            warning = AmberWarn,
            danger = CrimsonAlert,
            signalAccent = CyanElectric,
            bezelBorder = ObsidianOutline,
            cardGradientStart = Color(0xFF152033),
            cardGradientEnd = Color(0xFF0B1019),
            isDark = true
        )
    } else {
        VivaSemanticColors(
            connected = EmeraldDeep,
            warning = AmberDeep,
            danger = CrimsonDeep,
            signalAccent = CyanCobalt,
            bezelBorder = TitaniumOutline,
            cardGradientStart = Color(0xFFFFFFFF),
            cardGradientEnd = Color(0xFFEAF0F8),
            isDark = false
        )
    }

    CompositionLocalProvider(LocalVivaColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = VivaTypography,
            shapes = VivaShapes,
            content = content
        )
    }
}
