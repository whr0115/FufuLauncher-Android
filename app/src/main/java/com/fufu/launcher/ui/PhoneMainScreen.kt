package com.fufu.launcher.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fufu.launcher.data.Preferences
import com.fufu.launcher.services.ShizukuBridge

/**
 * 手机竖屏版「液态玻璃」配色与组件。
 *
 * 参考三月七小助手的手机版式：浅粉紫柔和背景、大圆角卡片、状态胶囊；
 * 底栏按需求改成液态玻璃（半透明渐变 + 高光描边 + 顶部光线 + 投影），
 * 内容从底栏下方透出，不遮挡也不生硬。
 */
object FufuGlass {
    /** 主背景：浅粉紫渐变（参考三月七小助手的手机版） */
    val BgTop = Color(0xFFF8F1FC)
    val BgMid = Color(0xFFF4EDFB)
    val BgBottom = Color(0xFFEDE6FA)

    /** 主按钮：粉紫渐变 */
    val AccentStart = Color(0xFFEE6FB4)
    val AccentEnd = Color(0xFFC86AD8)

    /** 卡片：高不透明白底 + 淡紫描边，保证文字高对比 */
    val CardWhite = Color(0xF7FFFFFF)
    val CardBorder = Color(0x1F6B5AA8)
    val SoftText = Color(0xFF6B6483)
    val SoftLavender = Color(0xFFF1EAFC)
    val SoftPink = Color(0xFFFBEAF4)

    /** 液态玻璃底栏 */
    val BarTop = Color(0xD9FFFFFF)
    val BarBottom = Color(0xB8FFFFFF)
    val BarBorder = Color(0x66FFFFFF)
    val BarShadow = Color(0x29665A8F)

    /** 底部安全区（手势条）高度：给可滚内容多留一点，避免最后一张卡片被底栏压住 */
    val BottomBarHeight = 62.dp
    val BottomSafeSpace = 82.dp
}

/** 手机竖屏主框架：内容区 + 底部液态玻璃导航栏。 */
@Composable
fun PhoneMainScreen(prefs: Preferences, onRequestShizuku: () -> Unit) {
    var tab by remember { mutableStateOf(Tab.HOME) }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(FufuGlass.BgTop, FufuGlass.BgMid, FufuGlass.BgBottom)))
    ) {
        Column(Modifier.fillMaxSize()) {
            // 页面内容（首页自带顶栏；其余页面自带标题）
            Column(Modifier.fillMaxWidth().weight(1f)) {
                Box(Modifier.fillMaxWidth().weight(1f).padding(bottom = 10.dp)) {
                    when (tab) {
                        Tab.HOME -> PhoneHomeScreen(prefs)
                        Tab.GAMES -> GameScreen(prefs, onRequestShizuku)
                        Tab.ACCOUNT -> AccountScreen(prefs, onRequestShizuku)
                        Tab.GACHA -> GachaScreen()
                        Tab.TUTORIAL -> TutorialScreen()
                        Tab.SETTINGS -> SettingsScreen(prefs, onRequestShizuku)
                    }
                }
            }
            // 底部液态玻璃导航栏
            GlassBottomBar(tab) { tab = it }
        }
    }
}

/** 液态玻璃底栏：半透明磨砂白渐变 + 顶部高光渐变线 + 圆角悬浮 + 选中键胶囊高亮。 */
@Composable
private fun GlassBottomBar(tab: Tab, onSelect: (Tab) -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(FufuGlass.BottomBarHeight)
                .shadow(18.dp, RoundedCornerShape(24.dp), clip = false, ambientColor = FufuGlass.BarShadow,
                    spotColor = FufuGlass.BarShadow)
                .clip(RoundedCornerShape(24.dp))
                .background(
                    Brush.verticalGradient(listOf(FufuGlass.BarTop, FufuGlass.BarBottom))
                )
                .border(1.dp, FufuGlass.BarBorder, RoundedCornerShape(24.dp))
        ) {
            // 顶部高光光线（液态玻璃的「边缘反光」）
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(
                        Brush.horizontalGradient(
                            listOf(Color(0x00FFFFFF), Color(0xCCFFFFFF), Color(0x00FFFFFF))
                        )
                    )
            )
            Row(
                modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Tab.values().forEach { t ->
                    val selected = tab == t
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize()
                            .clip(RoundedCornerShape(18.dp))
                            .clickable { onSelect(t) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        // 选中项：粉色柔光胶囊
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    if (selected) Brush.verticalGradient(
                                        listOf(Color(0x33EE6FB4), Color(0x1FC86AD8))
                                    ) else Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent))
                                )
                                .padding(horizontal = 14.dp, vertical = 5.dp)
                        ) {
                            Icon(
                                t.icon,
                                contentDescription = t.label,
                                tint = if (selected) FufuGlass.AccentStart else FufuGlass.SoftText,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                        Spacer(Modifier.height(1.dp))
                        Text(
                            t.label,
                            fontSize = 10.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            color = if (selected) FufuGlass.AccentStart else FufuGlass.SoftText
                        )
                    }
                }
            }
        }
    }
}

/** 手机竖屏的液态玻璃卡片：浅白底 + 大圆角 + 细描边，文字保持高对比。 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    color: Color = FufuGlass.CardWhite,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .background(
                Brush.verticalGradient(listOf(color.copy(alpha = 0.92f), color.copy(alpha = 0.78f)))
            )
            .border(BorderStroke(1.dp, FufuGlass.CardBorder), RoundedCornerShape(22.dp)),
        content = content
    )
}

/** 手机竖屏页面顶部统一的标题行（带四角安全留白）。 */
@Composable
fun PhonePageHeader(title: String, subtitle: String, trailing: (@Composable () -> Unit)? = null) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.ExtraBold,
                color = FufuColors.OnSurfaceText
            )
            if (subtitle.isNotBlank()) {
                Text(subtitle, fontSize = 11.sp, color = FufuGlass.SoftText)
            }
        }
        if (trailing != null) trailing()
    }
}

/** 状态胶囊（首页顶部展示 ADB / 授权状态）。 */
@Composable
fun StatusPill(text: String, ok: Boolean) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (ok) Color(0xFFE4F5EC) else Color(0xFFFBE6EE))
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(7.dp)
                .clip(RoundedCornerShape(50))
                .background(if (ok) FufuColors.StatusOk else FufuColors.StatusBad)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = if (ok) FufuColors.StatusOk else FufuColors.StatusBad
        )
    }
}
