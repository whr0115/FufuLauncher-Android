package com.fufu.launcher.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.draw.clip
import com.fufu.launcher.ui.glass.liquidCardSurface
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.fufu.launcher.R

val FufuFont = FontFamily(Font(R.font.misans_regular, FontWeight.Normal))

object FufuColors {
    val Primary = Color(0xFF7C9CF5)
    val Secondary = Color(0xFFB694F5)
    val Accent = Color(0xFFE86AA5)
    val CardButton = Color(0x1A5566AA)
    val BackgroundLight = Color(0xFFF3F0FA)
    val SurfaceLight = Color(0xF2FFFFFF)
    val OnSurfaceText = Color(0xFF1E1B2E)
    val OnSurfaceSub = Color(0xFF58526B)
    val StatusOk = Color(0xFF167A45)
    val StatusBad = Color(0xFFC23A5B)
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

/** 固定浅色高对比主题，卡片为浅色半透明，文字为深灰黑，保证任何背景下可读。 */
@Composable
fun FufuTheme(content: @Composable () -> Unit) {
    val scheme = lightColorScheme(
        primary = FufuColors.Primary,
        secondary = FufuColors.Secondary,
        tertiary = FufuColors.Accent,
        background = FufuColors.BackgroundLight,
        surface = FufuColors.SurfaceLight,
        onPrimary = Color.White,
        onSecondary = Color.White,
        onSurface = FufuColors.OnSurfaceText,
        onSurfaceVariant = FufuColors.OnSurfaceSub,
        onBackground = FufuColors.OnSurfaceText,
        outline = Color(0xFFB9B2C9),
    )
    MaterialTheme(colorScheme = scheme, typography = FufuTypography, content = content)
}

/** 液态玻璃卡片：API 33+ 实时折射 + 高光，兼容模式退化为高对比磨砂玻璃。 */
@Composable
fun FufuCard(
    modifier: Modifier = Modifier,
    alpha: Float = 1f,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(22.dp)
    val fallback = Modifier
        .clip(shape)
        .background(
            Brush.verticalGradient(
                listOf(
                    FufuGlass.CardWhite.copy(alpha = (alpha * 0.92f).coerceIn(0f, 1f)),
                    FufuGlass.CardWhite.copy(alpha = (alpha * 0.78f).coerceIn(0f, 1f))
                )
            )
        )
        .border(BorderStroke(1.dp, FufuGlass.CardBorder), shape)
    Box(modifier) {
        // 玻璃修饰符只挂在空 Box 上，内容作为兄弟层，避免裁剪与自引用
        Box(
            Modifier.matchParentSize().liquidCardSurface(
                shape = shape,
                fallbackBackground = fallback,
                tintAlpha = 0.10f * alpha
            )
        )
        Column(content = content)
    }
}

/** 页面背景的柔和浅色遮罩，让背景插画与浅色卡片过渡自然。 */
@Composable
fun FufuBackdrop(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.background(
            Brush.verticalGradient(
                listOf(Color(0x55FFFFFF), Color(0x99F3F0FA), Color(0xBBF3F0FA))
            )
        )
    )
}


/* ===== 自适应缩放：全横屏，手机横屏整体缩小，平板按宽度放大 =====
   手机横屏的逻辑短边只有 360dp 左右，固定 12~16sp 的字和 16dp 内边距会显得很大；
   这里按屏幕短边算一个统一的缩放系数，折进 Density 的 density 里：
   dp 与 sp 一起按比例变，布局关系不变，等于把整个界面等比缩小/放大。
   平板横屏（最小宽度 ≥ 600dp）放大到 1.0~1.3 倍，避免字太小。 */

const val FUFU_TABLET_SHORT_SIDE = 600f
const val FUFU_PHONE_SCALE_LAND = 0.62f
const val FUFU_TABLET_SCALE_MIN = 1.0f
const val FUFU_TABLET_SCALE_MAX = 1.3f

fun isFufuTablet(context: Context): Boolean =
    context.resources.configuration.smallestScreenWidthDp >= FUFU_TABLET_SHORT_SIDE

fun fufuScaleFor(shortSideDp: Float, smallestWidthDp: Float): Float {
    if (smallestWidthDp < FUFU_TABLET_SHORT_SIDE) return FUFU_PHONE_SCALE_LAND
    return (shortSideDp / 720f).coerceIn(FUFU_TABLET_SCALE_MIN, FUFU_TABLET_SCALE_MAX)
}

/** 全局自适应根容器：按屏幕短边统一缩放 dp/sp，并叠上用户系统字号（MIUI/荣耀的「字体大小」）。 */
@Composable
fun FufuAdaptiveRoot(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val config = context.resources.configuration
    val scale = fufuScaleFor(
        shortSideDp = minOf(config.screenWidthDp, config.screenHeightDp).toFloat().coerceAtLeast(1f),
        smallestWidthDp = config.smallestScreenWidthDp.toFloat()
    )
    val base = LocalDensity.current
    val userFont = config.fontScale.coerceIn(0.85f, 1.25f)
    CompositionLocalProvider(
        LocalDensity provides Density(density = base.density * scale, fontScale = userFont)
    ) {
        content()
    }
}

/** 取当前 Activity，用于退出等场景。 */
fun Context.findActivity(): Activity? {
    var c = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}
