package com.fufu.launcher.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SportsEsports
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fufu.launcher.R
import com.fufu.launcher.data.Preferences
import com.fufu.launcher.services.ShizukuBridge

enum class Tab(val label: String, val icon: ImageVector) {
    HOME("首页", Icons.Rounded.Home),
    GAMES("游戏", Icons.Rounded.SportsEsports),
    ACCOUNT("账号", Icons.Rounded.AccountCircle),
    GACHA("祈愿", Icons.Rounded.Casino),
    TUTORIAL("教程", Icons.Rounded.Speed),
    SETTINGS("设置", Icons.Rounded.Settings),
}

/**
 * 横屏主框架：浅粉紫渐变背景 + 液态玻璃悬浮左侧导航栏 + 玻璃卡片内容区。
 * 手机横屏与平板横屏统一使用这套液态玻璃效果。
 */
@Composable
fun MainScreen(prefs: Preferences, onRequestShizuku: () -> Unit) {
    var tab by remember { mutableStateOf(Tab.HOME) }

    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(FufuGlass.BgTop, FufuGlass.BgMid, FufuGlass.BgBottom)))
    ) {
        // 柔和光晕，让液态玻璃的透感更明显
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        listOf(Color(0x3AEE6FB4), Color(0x1AC86AD8), Color.Transparent),
                        radius = 1100f
                    )
                )
        )

        BoxWithConstraints(Modifier.fillMaxSize()) {
            val contentMaxW = maxWidth.coerceAtMost(1100.dp)
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.Center) {
                Row(Modifier.width(contentMaxW).fillMaxHeight()) {
                    // 液态玻璃左侧导航栏
                    Column(
                        modifier = Modifier
                            .fillMaxHeight()
                            .padding(vertical = 10.dp, horizontal = 10.dp)
                            .width(104.dp)
                            .shadow(
                                18.dp, RoundedCornerShape(24.dp), clip = false,
                                ambientColor = FufuGlass.BarShadow, spotColor = FufuGlass.BarShadow
                            )
                            .clip(RoundedCornerShape(24.dp))
                            .background(Brush.verticalGradient(listOf(FufuGlass.BarTop, FufuGlass.BarBottom)))
                            .border(1.dp, FufuGlass.BarBorder, RoundedCornerShape(24.dp))
                            .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom))
                            .padding(vertical = 8.dp, horizontal = 5.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // 顶部高光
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
                        Image(
                            painter = painterResource(R.drawable.icon),
                            contentDescription = "芙芙启动器",
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            "芙芙启动器",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = FufuColors.OnSurfaceText
                        )
                        Spacer(Modifier.height(6.dp))
                        Tab.values().forEach { t ->
                            val selected = tab == t
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                                    .heightIn(min = 44.dp)
                                    .padding(vertical = 2.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(
                                        if (selected) Brush.verticalGradient(
                                            listOf(Color(0x33EE6FB4), Color(0x1FC86AD8))
                                        ) else Brush.verticalGradient(
                                            listOf(Color.Transparent, Color.Transparent)
                                        )
                                    )
                                    .clickable { tab = t },
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(
                                        t.icon, contentDescription = t.label,
                                        tint = if (selected) FufuColors.Accent else FufuColors.OnSurfaceSub,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        t.label, fontSize = 10.sp,
                                        color = if (selected) FufuColors.OnSurfaceText else FufuColors.OnSurfaceSub
                                    )
                                }
                            }
                        }
                    }

                    // 右侧内容区
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(start = 12.dp, top = 12.dp, end = 16.dp, bottom = 8.dp)
                    ) {
                        Row(
                            Modifier.fillMaxWidth().height(34.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                tab.label,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = FufuColors.OnSurfaceText
                            )
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(Brush.verticalGradient(listOf(FufuGlass.BarTop, FufuGlass.BarBottom)))
                                    .border(1.dp, FufuGlass.BarBorder, RoundedCornerShape(20.dp))
                                    .clickable { tab = Tab.SETTINGS }
                                    .padding(horizontal = 12.dp, vertical = 4.dp)
                            ) {
                                ShizukuBridge.statusVersion.intValue
                                val ok = ShizukuBridge.hasPermission()
                                val available = ShizukuBridge.isAvailable()
                                Text(
                                    text = when {
                                        ok -> "● ADB 已连接"
                                        available -> "○ ADB 未授权 · 点此授权"
                                        else -> "○ ADB 已断开 · 点此查看"
                                    },
                                    fontSize = 11.sp,
                                    color = if (ok) FufuColors.StatusOk else FufuColors.StatusBad
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Box(Modifier.fillMaxSize().weight(1f)) {
                            when (tab) {
                                Tab.HOME -> HomeScreen(prefs)
                                Tab.GAMES -> GameScreen(prefs, onRequestShizuku)
                                Tab.ACCOUNT -> AccountScreen(prefs, onRequestShizuku)
                                Tab.GACHA -> GachaScreen()
                                Tab.TUTORIAL -> TutorialScreen()
                                Tab.SETTINGS -> SettingsScreen(prefs, onRequestShizuku)
                            }
                        }
                    }
                }
            }
        }
    }
}
