package dev.dotboard.settings

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val NothingRed = Color(0xFFD71921)

private val DarkScheme = darkColorScheme(
    primary = Color(0xFFF2F2F2),
    onPrimary = Color(0xFF111111),
    primaryContainer = Color(0xFF2A2A2D),
    onPrimaryContainer = Color(0xFFF2F2F2),
    secondary = Color(0xFFBDBDBD),
    tertiary = NothingRed,
    background = Color(0xFF0B0B0C),
    onBackground = Color(0xFFF2F2F2),
    surface = Color(0xFF0B0B0C),
    onSurface = Color(0xFFF2F2F2),
    surfaceContainer = Color(0xFF161618),
    surfaceContainerHigh = Color(0xFF1E1E21),
    surfaceContainerHighest = Color(0xFF2A2A2D),
    onSurfaceVariant = Color(0xFFA0A0A6),
    outline = Color(0xFF4A4A4F),
    outlineVariant = Color(0xFF2C2C30),
)

private val LightScheme = lightColorScheme(
    primary = Color(0xFF111111),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE6E6E8),
    onPrimaryContainer = Color(0xFF111111),
    secondary = Color(0xFF4A4A4F),
    tertiary = NothingRed,
    background = Color(0xFFF4F4F5),
    onBackground = Color(0xFF111111),
    surface = Color(0xFFF4F4F5),
    onSurface = Color(0xFF111111),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFFFFFFF),
    surfaceContainerHighest = Color(0xFFE6E6E8),
    onSurfaceVariant = Color(0xFF5E5E63),
    outline = Color(0xFFB4B4B9),
    outlineVariant = Color(0xFFDDDDE0),
)

@OptIn(ExperimentalTextApi::class)
@Composable
fun dotFontFamily(): FontFamily {
    val assets = LocalContext.current.assets
    return FontFamily(
        Font(
            path = "fonts/doto.ttf",
            assetManager = assets,
            weight = FontWeight.Black,
            variationSettings = FontVariation.Settings(FontVariation.weight(900), FontVariation.Setting("ROND", 100f)),
        ),
    )
}

@Composable
fun DotboardAppTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val base = Typography()
    MaterialTheme(
        colorScheme = if (dark) DarkScheme else LightScheme,
        typography = base.copy(
            labelLarge = base.labelLarge.merge(TextStyle(letterSpacing = 0.6.sp)),
        ),
        content = content,
    )
}
