package com.fufu.launcher.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.fufu.launcher.R

val FufuFont = FontFamily(Font(R.font.misans_regular, FontWeight.Normal))

object FufuColors {
    val Primary = Color(0xFF7C9CFF)
    val Secondary = Color(0xFFC6A8FF)
    val BackgroundDark = Color(0xFF191522)
    val SurfaceDark = Color(0xFF251F33)
    val BackgroundLight = Color(0xFFF7F4FC)
    val SurfaceLight = Color(0xFFFFFFFF)
    val Accent = Color(0xFFFF9EC7)
}

@Composable
fun FufuTheme(dark: Boolean = true, content: @Composable () -> Unit) {
    val scheme = if (dark) darkColorScheme(
        primary = FufuColors.Primary,
        secondary = FufuColors.Secondary,
        tertiary = FufuColors.Accent,
        background = FufuColors.BackgroundDark,
        surface = FufuColors.SurfaceDark,
    ) else lightColorScheme(
        primary = FufuColors.Primary,
        secondary = FufuColors.Secondary,
        tertiary = FufuColors.Accent,
        background = FufuColors.BackgroundLight,
        surface = FufuColors.SurfaceLight,
    )
    MaterialTheme(
        colorScheme = scheme,
        typography = MaterialTheme.typography.copy(
            displayLarge = MaterialTheme.typography.displayLarge.copy(fontFamily = FufuFont),
            titleLarge = MaterialTheme.typography.titleLarge.copy(fontFamily = FufuFont),
            bodyLarge = MaterialTheme.typography.bodyLarge.copy(fontFamily = FufuFont),
            bodyMedium = MaterialTheme.typography.bodyMedium.copy(fontFamily = FufuFont),
            labelLarge = MaterialTheme.typography.labelLarge.copy(fontFamily = FufuFont),
        ),
        content = content
    )
}
