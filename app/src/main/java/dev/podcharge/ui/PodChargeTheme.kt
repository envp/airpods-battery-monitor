package dev.podcharge.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private val LightColors = lightColorScheme(
    primary = Color(0xFF214D45),
    onPrimary = Color.White,
    secondaryContainer = Color(0xFFE0ECE6),
    onSecondaryContainer = Color(0xFF20362C),
    background = Color(0xFFF8F9FB),
    onBackground = Color(0xFF17191E),
    surface = Color(0xFFF8F9FB),
    onSurface = Color(0xFF17191E),
    onSurfaceVariant = Color(0xFF606671),
    surfaceVariant = Color(0xFFE5EBF3),
    surfaceContainer = Color(0xFFF0F2F6),
    surfaceContainerHigh = Color(0xFFE9EDF0),
    outlineVariant = Color(0xFFCBD0D9),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFBBEBDC),
    onPrimary = Color(0xFF112620),
    secondaryContainer = Color(0xFF283B33),
    onSecondaryContainer = Color(0xFFD1EDDF),
    background = Color(0xFF121417),
    onBackground = Color(0xFFF5F6F9),
    surface = Color(0xFF121417),
    onSurface = Color(0xFFF5F6F9),
    onSurfaceVariant = Color(0xFFA5AAB6),
    surfaceVariant = Color(0xFF323945),
    surfaceContainer = Color(0xFF1B1E23),
    surfaceContainerHigh = Color(0xFF22272C),
    outlineVariant = Color(0xFF444C54),
)

private val PodChargeShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

/** A supplied color scheme takes precedence over wallpaper colors and the built-in palette. */
@Composable
fun PodChargeTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    colorScheme: ColorScheme? = null,
    typography: Typography = MaterialTheme.typography,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val colors = colorScheme ?: when {
        dynamicColor -> remember(context, darkTheme) {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColors
        else -> LightColors
    }
    MaterialTheme(colorScheme = colors, typography = typography, shapes = PodChargeShapes, content = content)
}
