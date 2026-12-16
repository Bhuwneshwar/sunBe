package com.sunbe.voice.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

val SolarAmber = Color(0xFFFFB300)
val SolarGold = Color(0xFFFFD54F)
val DeepObsidian = Color(0xFF12100D)
val WarmCharcoal = Color(0xFF1D1914)
val WarmSurfaceVariant = Color(0xFF2B241B)
val WarmCream = Color(0xFFFFFBF2)
val WarmSand = Color(0xFFF3EBDC)
val EmeraldGuard = Color(0xFF2EBD85)
val CoralAlert = Color(0xFFFF5A5F)

private val SunBeDarkColors = darkColorScheme(
    primary = SolarAmber,
    onPrimary = Color(0xFF1C1300),
    primaryContainer = Color(0xFF4F3700),
    onPrimaryContainer = SolarGold,
    secondary = EmeraldGuard,
    onSecondary = Color(0xFF002114),
    secondaryContainer = Color(0xFF123A2A),
    onSecondaryContainer = Color(0xFFA6F4D0),
    tertiary = Color(0xFFFF8A65),
    background = DeepObsidian,
    onBackground = Color(0xFFF5EFE6),
    surface = WarmCharcoal,
    onSurface = Color(0xFFF5EFE6),
    surfaceVariant = WarmSurfaceVariant,
    onSurfaceVariant = Color(0xFFD0C4B4),
    error = CoralAlert
)

private val SunBeLightColors = lightColorScheme(
    primary = Color(0xFFC67C00),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE082),
    onPrimaryContainer = Color(0xFF2A1900),
    secondary = Color(0xFF0E8A5C),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFC8F7E3),
    onSecondaryContainer = Color(0xFF002919),
    tertiary = Color(0xFFD84315),
    background = WarmCream,
    onBackground = Color(0xFF1E1A14),
    surface = Color.White,
    onSurface = Color(0xFF1E1A14),
    surfaceVariant = WarmSand,
    onSurfaceVariant = Color(0xFF564B3C),
    error = Color(0xFFD32F2F)
)

@Composable
fun SunBeTheme(
    darkThemeMode: Int = 0,
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit
) {
    val useDark = when (darkThemeMode) {
        1 -> true
        2 -> false
        else -> isSystemInDarkTheme()
    }

    val colorScheme = if (dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val context = LocalContext.current
        if (useDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else {
        if (useDark) SunBeDarkColors else SunBeLightColors
    }

    MaterialTheme(
        colorScheme = colorScheme,
        content = content
    )
}
