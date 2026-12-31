package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.unit.dp

private val AppShapes = Shapes(
    extraSmall = androidx.compose.foundation.shape.RoundedCornerShape(8.dp),
    small = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
    medium = androidx.compose.foundation.shape.RoundedCornerShape(18.dp),
    large = androidx.compose.foundation.shape.RoundedCornerShape(22.dp),
    extraLarge = androidx.compose.foundation.shape.RoundedCornerShape(28.dp)
)

private val DarkColorScheme = darkColorScheme(
    primary = BrandPrimaryDark,
    onPrimary = Color(0xFF25163F),
    primaryContainer = Color(0xFF49336E),
    onPrimaryContainer = Color(0xFFF0E5FF),
    secondary = Color(0xFFFFA2B5),
    onSecondary = Color(0xFF3A1524),
    secondaryContainer = Color(0xFF603143),
    onSecondaryContainer = Color(0xFFFFE0E7),
    tertiary = BrandEmeraldDark,
    onTertiary = Color(0xFF082E25),
    tertiaryContainer = Color(0xFF1B5144),
    onTertiaryContainer = Color(0xFFCDF6E9),
    background = DarkBackground,
    onBackground = DarkOnBackground,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    outline = DarkOutline,
    outlineVariant = DarkSurfaceBorder,
    error = Color(0xFFFFB4C1),
    onError = Color(0xFF561D2A),
    errorContainer = Color(0xFF713042),
    onErrorContainer = Color(0xFFFFD9E0)
)

private val LightColorScheme = lightColorScheme(
    primary = BrandPrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE8DDFB),
    onPrimaryContainer = Color(0xFF321B55),
    secondary = Color(0xFFCA5C78),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFE0E8),
    onSecondaryContainer = Color(0xFF511C2D),
    tertiary = BrandEmerald,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFD4F2E9),
    onTertiaryContainer = Color(0xFF123E33),
    background = LightBackground,
    onBackground = LightOnBackground,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    outline = LightOutline,
    outlineVariant = LightSurfaceBorder,
    error = BrandCrimson,
    onError = Color.White,
    errorContainer = Color(0xFFFFE1E7),
    onErrorContainer = Color(0xFF641F32)
)

@Composable
fun StrictBlockerTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    accent: String = "plum",
    content: @Composable () -> Unit
) {
    val base = if (darkTheme) DarkColorScheme else LightColorScheme
    val palette = when (accent) {
        "rose" -> if (darkTheme) {
            listOf(Color(0xFFFFA2B5), Color(0xFF643343), Color(0xFFFFDCE5), Color(0xFFFFA2B5))
        } else {
            listOf(Color(0xFFB93F68), Color(0xFFFFDCE5), Color(0xFF5B1730), Color(0xFFCA5C78))
        }
        "amber" -> if (darkTheme) {
            listOf(Color(0xFFFFC36E), Color(0xFF60401F), Color(0xFFFFE5BE), Color(0xFFFFC36E))
        } else {
            listOf(Color(0xFF8A5415), Color(0xFFFFE5BE), Color(0xFF4D2D0B), Color(0xFFB77832))
        }
        "ocean" -> if (darkTheme) {
            listOf(Color(0xFF91CCFF), Color(0xFF244A68), Color(0xFFD8EEFF), Color(0xFF91CCFF))
        } else {
            listOf(Color(0xFF24669C), Color(0xFFD8EEFF), Color(0xFF143D60), Color(0xFF3987BE))
        }
        else -> if (darkTheme) {
            listOf(Color(0xFFD0B9FF), Color(0xFF49336E), Color(0xFFF0E5FF), Color(0xFFD0B9FF))
        } else {
            listOf(Color(0xFF7651C8), Color(0xFFE8DDFB), Color(0xFF321B55), Color(0xFFCA5C78))
        }
    }
    val scheme = base.copy(
        primary = palette[0],
        onPrimary = if (darkTheme) Color(0xFF25163F) else Color.White,
        primaryContainer = palette[1],
        onPrimaryContainer = palette[2],
        secondary = palette[3]
    )
    MaterialTheme(
        colorScheme = scheme,
        typography = Typography,
        shapes = AppShapes,
        content = content
    )
}

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) = StrictBlockerTheme(darkTheme = darkTheme, dynamicColor = dynamicColor, content = content)
