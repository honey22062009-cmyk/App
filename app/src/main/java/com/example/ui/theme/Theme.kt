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
    onPrimary = Color(0xFF182018),
    primaryContainer = Color(0xFF344431),
    onPrimaryContainer = Color(0xFFE1EBD4),
    secondary = Color(0xFFD5B99A),
    onSecondary = Color(0xFF302316),
    secondaryContainer = Color(0xFF51402D),
    onSecondaryContainer = Color(0xFFF1E2CE),
    tertiary = BrandEmeraldDark,
    onTertiary = Color(0xFF102318),
    tertiaryContainer = Color(0xFF284735),
    onTertiaryContainer = Color(0xFFD7EBDD),
    background = DarkBackground,
    onBackground = DarkOnBackground,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    outline = DarkOutline,
    outlineVariant = DarkSurfaceBorder,
    error = Color(0xFFFFB4A8),
    onError = Color(0xFF3E1712),
    errorContainer = Color(0xFF633028),
    onErrorContainer = Color(0xFFFFDAD3)
)

private val LightColorScheme = lightColorScheme(
    primary = BrandPrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE7D3),
    onPrimaryContainer = Color(0xFF1D321D),
    secondary = Color(0xFF8D6545),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFF0E0CD),
    onSecondaryContainer = Color(0xFF352313),
    tertiary = BrandEmerald,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFD8E9DC),
    onTertiaryContainer = Color(0xFF183A27),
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
    errorContainer = Color(0xFFF8DED8),
    onErrorContainer = Color(0xFF542019)
)

@Composable
fun StrictBlockerTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    accent: String = "moss",
    content: @Composable () -> Unit
) {
    val base = if (darkTheme) DarkColorScheme else LightColorScheme
    // Legacy saved names map to their closest natural palette, so existing installs migrate cleanly.
    val palette = when (accent) {
        "clay", "rose" -> if (darkTheme) {
            listOf(Color(0xFFE0A486), Color(0xFF684435), Color(0xFFFFE4D5), Color(0xFFD5B99A))
        } else {
            listOf(Color(0xFF985A3F), Color(0xFFF1DCCE), Color(0xFF442719), Color(0xFFB98255))
        }
        "sand", "amber" -> if (darkTheme) {
            listOf(Color(0xFFD8C39B), Color(0xFF5C4B31), Color(0xFFF6E8C8), Color(0xFFBFA77B))
        } else {
            listOf(Color(0xFF80663D), Color(0xFFF0E5CC), Color(0xFF392B17), Color(0xFFB18B55))
        }
        "slate", "ocean" -> if (darkTheme) {
            listOf(Color(0xFFA6BDB2), Color(0xFF344B43), Color(0xFFE1EEE7), Color(0xFF91A99E))
        } else {
            listOf(Color(0xFF4F7164), Color(0xFFDCE8E0), Color(0xFF203B30), Color(0xFF6D8C7E))
        }
        else -> if (darkTheme) {
            listOf(Color(0xFFB8C99A), Color(0xFF344431), Color(0xFFE1EBD4), Color(0xFFA8C8AF))
        } else {
            listOf(Color(0xFF536B4D), Color(0xFFDCE7D3), Color(0xFF1D321D), Color(0xFF587C68))
        }
    }
    val scheme = base.copy(
        primary = palette[0],
        onPrimary = if (darkTheme) Color(0xFF182018) else Color.White,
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
