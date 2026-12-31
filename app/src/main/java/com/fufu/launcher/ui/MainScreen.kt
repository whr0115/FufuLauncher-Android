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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fufu.launcher.R
import com.fufu.launcher.data.Preferences
import com.fufu.launcher.services.ShizukuBridge
import com.fufu.launcher.services.UpdateChecker
import com.fufu.launcher.ui.glass.ClassicSelectionPill
import com.fufu.launcher.ui.glass.LiquidSideRail
import com.fufu.launcher.ui.glass.LocalLiquidBackdrop
import com.fufu.launcher.ui.glass.LocalLiquidGlassEnabled
import com.fufu.launcher.ui.glass.ProvideLiquidBackdrop
import com.fufu.launcher.ui.glass.asLiquidBackground

enum class Tab(val label: String, val icon: ImageVector) {
    HOME("首页", Icons.Rounded.Home),
    GAMES("游戏", Icons.Rounded.SportsEsports),
    ACCOUNT("账号", Icons.Rounded.AccountCircle),
    GACHA("祈愿", Icons.Rounded.Casino),
    TUTORIAL("教程", Icons.Rounded.Speed),
    SETTINGS("设置", Icons.Rounded.Settings),
}

/**
 * 全横屏主框架：浅粉紫渐变背景 + MonetSU 同款实时液态玻璃侧栏 + 玻璃卡片内容区。
 * 手机横屏与平板横屏统一使用这套液态玻璃效果。
 */
@Composable
fun MainScreen(prefs: Preferences, onRequestShizuku: () -> Unit) {
    var tab by remember { mutableStateOf(Tab.HOME) }
    val context = LocalContext.current
    val appVersion = remember { UpdateChecker.currentVersionName(context) }
    val genshinVersion = remember { UpdateChecker.installedGenshinVersion(context) }
    val tabs = Tab.values()

    ProvideLiquidBackdrop(enabled = !prefs.glassCompat) {
        val backdrop = LocalLiquidBackdrop.current
        val glassEnabled = LocalLiquidGlassEnabled.current
        Box(Modifier.fillMaxSize()) {
            // 采集层：只含纯背景渐变与光晕，绝不包含任何玻璃组件
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(listOf(FufuGlass.BgTop, FufuGlass.BgMid, FufuGlass.BgBottom)))
                    .background(
                        Brush.radialGradient(
                            listOf(Color(0x3AEE6FB4), Color(0x1AC86AD8), Color.Transparent),
                            radius = 1100f
                        )
                    )
                    .asLiquidBackground()
            )
            // 玻璃层：侧栏与内容卡片位于采集层之外，避免自引用渲染递归（Android 16 闪退根因）
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val contentMaxW = maxWidth.coerceAtMost(1100.dp)
                Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.Center) {
                    Row(Modifier.width(contentMaxW).fillMaxHeight()) {
                        // 液态玻璃左侧导航栏（实时折射透镜 + 按压形变，兼容模式退化）
                        LiquidSideRail(
                            backdrop = backdrop ?: return@Row,
                            enabled = glassEnabled,
                            selectedIndex = tab.ordinal,
                            onSelect = { tab = tabs[it] },
                            tabCount = tabs.size,
                            modifier = Modifier
                                .fillMaxHeight()
                                .padding(vertical = 10.dp, horizontal = 10.dp)
                                .width(104.dp)
                                .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom))
                                .padding(vertical = 8.dp, horizontal = 5.dp),
                            header = {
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
                                Spacer(Modifier.height(4.dp))
                                Image(
                                    painter = painterResource(R.drawable.icon),
                                    contentDescription = "芙芙启动器",
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                )
                                Spacer(Modifier.height(1.dp))
                                Text(
                                    "芙芙启动器",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = FufuColors.OnSurfaceText,
                                    maxLines = 1
                                )
                                Text(
                                    "v$appVersion",
                                    fontSize = 8.sp,
                                    color = FufuColors.OnSurfaceSub,
                                    maxLines = 1
                                )
                                Text(
                                    "原神 ${genshinVersion ?: "未安装"}",
                                    fontSize = 8.sp,
                                    color = FufuColors.OnSurfaceSub,
                                    maxLines = 1
                                )
                                Spacer(Modifier.height(4.dp))
                            }
                        ) { i ->
                            val t = tabs[i]
                            val selected = tab == t
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable { tab = t },
                                contentAlignment = Alignment.Center
                            ) {
                                if (!glassEnabled) ClassicSelectionPill(selected)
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
}
