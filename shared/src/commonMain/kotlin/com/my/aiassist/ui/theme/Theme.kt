package com.my.aiassist.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

object GeminiColors {
    val Blue = Color(0xFF4285F4)
    val Purple = Color(0xFF9B72CF)
    val Rose = Color(0xFFD96570)
    val Amber = Color(0xFFF4B400)

    val SparkleGradient = Brush.linearGradient(
        colors = listOf(
            Color(0xFF4285F4),
            Color(0xFF9B72CF),
            Color(0xFFD96570)
        )
    )

    val DarkBackground = Color(0xFF131314)
    val DarkSurface = Color(0xFF1E1F20)
    val DarkSurfaceVariant = Color(0xFF282A2C)
    val DarkUserBubble = Color(0xFF282A2C)
    val DarkText = Color(0xFFE3E3E3)
    val DarkTextSecondary = Color(0xFFC4C7C5)

    val LightBackground = Color(0xFFFFFFFF)
    val LightSurface = Color(0xFFFFFFFF)
    val LightSurfaceVariant = Color(0xFFF0F4F9)
    val LightUserBubble = Color(0xFFE9EEF6)
    val LightText = Color(0xFF1F1F1F)
    val LightTextSecondary = Color(0xFF444746)
}

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFFA8C7FA),
    onPrimary = Color(0xFF062E6F),
    primaryContainer = Color(0xFF004A77),
    onPrimaryContainer = Color(0xFFC2E7FF),
    secondary = Color(0xFF7FCFFF),
    onSecondary = Color(0xFF00354E),
    secondaryContainer = Color(0xFF004D71),
    onSecondaryContainer = Color(0xFFC6E7FF),
    tertiary = Color(0xFFD0BCFF),
    background = GeminiColors.DarkBackground,
    onBackground = GeminiColors.DarkText,
    surface = GeminiColors.DarkSurface,
    onSurface = GeminiColors.DarkText,
    surfaceVariant = GeminiColors.DarkSurfaceVariant,
    onSurfaceVariant = GeminiColors.DarkTextSecondary,
    outline = Color(0xFF8E918F),
    outlineVariant = Color(0xFF444746)
)

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF0B57D0),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD3E3FD),
    onPrimaryContainer = Color(0xFF041E49),
    secondary = Color(0xFF00639B),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFC2E7FF),
    onSecondaryContainer = Color(0xFF001D32),
    tertiary = Color(0xFF65558F),
    background = GeminiColors.LightBackground,
    onBackground = GeminiColors.LightText,
    surface = GeminiColors.LightSurface,
    onSurface = GeminiColors.LightText,
    surfaceVariant = GeminiColors.LightSurfaceVariant,
    onSurfaceVariant = GeminiColors.LightTextSecondary,
    outline = Color(0xFF747775),
    outlineVariant = Color(0xFFC4C7C5)
)

@Composable
fun AIAssistTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        content = content
    )
}
