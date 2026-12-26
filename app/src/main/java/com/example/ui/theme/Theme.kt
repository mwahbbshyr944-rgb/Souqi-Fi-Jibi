package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

private val DalalLightColors = lightColorScheme(
    primary = NileEmerald,
    onPrimary = Color.White,
    primaryContainer = NileEmeraldContainer,
    onPrimaryContainer = OnNileEmeraldContainer,
    secondary = NubianGold,
    onSecondary = Color.White,
    secondaryContainer = NubianGoldContainer,
    onSecondaryContainer = OnNubianGoldContainer,
    tertiary = KhartoumSlate,
    onTertiary = Color.White,
    tertiaryContainer = KhartoumSlateContainer,
    onTertiaryContainer = OnKhartoumSlateContainer,
    background = SandBackground,
    onBackground = InkOnLight,
    surface = SandSurface,
    onSurface = InkOnLight,
    surfaceVariant = SandSurfaceVariant,
    onSurfaceVariant = InkMutedOnLight,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = SandSurfaceContainerLow,
    surfaceContainer = SandSurfaceVariant,
    surfaceContainerHigh = SandSurfaceContainerHigh,
    surfaceContainerHighest = Color(0xFFDFD8CA),
    outline = SandOutline,
    outlineVariant = SandOutlineVariant,
    error = StatusRejected,
    onError = Color.White,
    errorContainer = StatusRejectedBg,
    onErrorContainer = Color(0xFF601410),
)

private val DalalDarkColors = darkColorScheme(
    primary = Color(0xFF6CD6B3),
    onPrimary = Color(0xFF003828),
    primaryContainer = NileEmerald,
    onPrimaryContainer = NileEmeraldContainer,
    secondary = NubianGoldLight,
    onSecondary = Color(0xFF432C00),
    secondaryContainer = Color(0xFF624000),
    onSecondaryContainer = NubianGoldContainer,
    tertiary = Color(0xFF8CD0E5),
    onTertiary = Color(0xFF003542),
    tertiaryContainer = KhartoumSlate,
    onTertiaryContainer = KhartoumSlateContainer,
    background = NightBackground,
    onBackground = InkOnDark,
    surface = NightSurface,
    onSurface = InkOnDark,
    surfaceVariant = NightSurfaceVariant,
    onSurfaceVariant = InkMutedOnDark,
    surfaceContainerLowest = Color(0xFF0B1210),
    surfaceContainerLow = Color(0xFF131E1A),
    surfaceContainer = NightSurfaceVariant,
    surfaceContainerHigh = NightSurfaceContainerHigh,
    surfaceContainerHighest = Color(0xFF30443D),
    outline = NightOutline,
    outlineVariant = NightOutlineVariant,
    error = Color(0xFFF2B8B5),
    onError = Color(0xFF601410),
    errorContainer = Color(0xFF8C1D18),
    onErrorContainer = Color(0xFFF9DEDC),
)

val DalalShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(26.dp),
)

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DalalDarkColors else DalalLightColors

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = DalalShapes,
            content = content,
        )
    }
}
