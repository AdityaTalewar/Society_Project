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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private val LightColorScheme = lightColorScheme(
    primary = EmeraldDeep,
    onPrimary = Color.White,
    primaryContainer = EmeraldSoft,
    onPrimaryContainer = EmeraldDeep,
    secondary = SaffronGold,
    onSecondary = Color.White,
    secondaryContainer = SaffronSoft,
    onSecondaryContainer = SaffronDarkContainer,
    tertiary = EmeraldVibrant,
    onTertiary = Color.White,
    background = AlabasterBg,
    onBackground = SlateInk,
    surface = PureSurface,
    onSurface = SlateInk,
    surfaceVariant = MintSurfaceVariant,
    onSurfaceVariant = SlateMuted,
    outline = OutlineMist,
    error = StatusOverdue,
    onError = Color.White,
    errorContainer = StatusOverdueBg,
    onErrorContainer = StatusOverdue
)

private val DarkColorScheme = darkColorScheme(
    primary = MintAccent,
    onPrimary = ObsidianSurface,
    primaryContainer = EmeraldDarkContainer,
    onPrimaryContainer = EmeraldSoft,
    secondary = SaffronWarm,
    onSecondary = ObsidianSurface,
    secondaryContainer = SaffronDarkContainer,
    onSecondaryContainer = SaffronSoft,
    tertiary = EmeraldVibrant,
    onTertiary = Color.White,
    background = ObsidianSurface,
    onBackground = FrostText,
    surface = ObsidianCard,
    onSurface = FrostText,
    surfaceVariant = ObsidianElevated,
    onSurfaceVariant = FrostMuted,
    outline = Color(0xFF2B413D),
    error = Color(0xFFF87171),
    onError = ObsidianSurface,
    errorContainer = Color(0xFF5B1B1B),
    onErrorContainer = Color(0xFFFEE2E2)
)

val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun SocietyPayTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        shapes = AppShapes,
        content = content
    )
}
