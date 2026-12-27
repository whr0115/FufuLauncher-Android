package com.fufu.launcher.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fufu.launcher.R

val FufuFont = FontFamily(Font(R.font.misans_regular, FontWeight.Normal))

object FufuColors {
    val Primary = Color(0xFF8FAEFF)
    val Secondary = Color(0xFFC9ACFF)
    val Accent = Color(0xFFFF9EC7)
    val BackgroundDark = Color(0xFF101016)
    val SurfaceDark = Color(0xD9101010)      // 原版 CustomPanelBackgroundBrush
    val SurfaceGlass = Color(0x99101014)
    val CardButton = Color(0x1AFFFFFF)       // 原版 CardButtonBackgroundBrush
    val GlassBorder = Color(0x33FFFFFF)
    val BackgroundLight = Color(0xFFF3F0FA)
    val SurfaceLight = Color(0xE6FFFFFF)
}

private val FufuTypography = Typography(
    displayLarge = androidx.compose.ui.text.TextStyle(fontFamily = FufuFont),
    displayMedium = androidx.compose.ui.text.TextStyle(fontFamily = FufuFont),
    displaySmall = androidx.compose.ui.text.TextStyle(fontFamily = FufuFont),
    headlineLarge = androidx.compose.ui.text.TextStyle(fontFamily = FufuFont),
    headlineMedium = androidx.compose.ui.text.TextStyle(fontFamily = FufuFont),
    headlineSmall = androidx.compose.ui.text.TextStyle(fontFamily = FufuFont),
    titleLarge = androidx.compose.ui.text.TextStyle(fontFamily = FufuFont),
    titleMedium = androidx.compose.ui.text.TextStyle(fontFamily = FufuFont),
    titleSmall = androidx.compose.ui.text.TextStyle(fontFamily = FufuFont),
    bodyLarge = androidx.compose.ui.text.TextStyle(fontFamily = FufuFont),
    bodyMedium = androidx.compose.ui.text.TextStyle(fontFamily = FufuFont),
    bodySmall = androidx.compose.ui.text.TextStyle(fontFamily = FufuFont),
    labelLarge = androidx.compose.ui.text.TextStyle(fontFamily = FufuFont),
    labelMedium = androidx.compose.ui.text.TextStyle(fontFamily = FufuFont),
    labelSmall = androidx.compose.ui.text.TextStyle(fontFamily = FufuFont),
)

@Composable
fun FufuTheme(dark: Boolean = true, content: @Composable () -> Unit) {
    val scheme = if (dark) darkColorScheme(
        primary = FufuColors.Primary,
        secondary = FufuColors.Secondary,
        tertiary = FufuColors.Accent,
        background = FufuColors.BackgroundDark,
        surface = FufuColors.SurfaceDark,
        onPrimary = Color(0xFF101016),
        onSurface = Color(0xFFF5F2FF),
        onSurfaceVariant = Color(0xFFC8C3D6),
    ) else lightColorScheme(
        primary = FufuColors.Primary,
        secondary = FufuColors.Secondary,
        tertiary = FufuColors.Accent,
        background = FufuColors.BackgroundLight,
        surface = FufuColors.SurfaceLight,
    )
    MaterialTheme(colorScheme = scheme, typography = FufuTypography, content = content)
}

/** 原版 Acrylic 风格半透明卡片：黑色半透底 + 1dp 白色描边 + 圆角。 */
@Composable
fun FufuCard(
    modifier: Modifier = Modifier,
    dark: Boolean = true,
    alpha: Float = 1f,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (dark) FufuColors.SurfaceGlass.copy(alpha = alpha)
            else Color(0xE6FFFFFF).copy(alpha = alpha)
        ),
        border = BorderStroke(1.dp, if (dark) FufuColors.GlassBorder else Color(0x22000000)),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        content = content
    )
}

/** 用于页面顶层背景的柔和渐变遮罩。 */
@Composable
fun FufuBackdrop(modifier: Modifier = Modifier, dark: Boolean = true) {
    Box(
        modifier = modifier.background(
            if (dark) Brush.verticalGradient(
                listOf(Color(0x660A0A12), Color(0xB30A0A12), Color(0xE60A0A12))
            ) else Brush.verticalGradient(
                listOf(Color(0x33FFFFFF), Color(0x99F3F0FA))
            )
        )
    )
}
