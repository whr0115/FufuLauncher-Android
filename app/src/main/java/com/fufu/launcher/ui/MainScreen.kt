package com.fufu.launcher.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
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
    SETTINGS("设置", Icons.Rounded.Settings),
}

/** 横屏主框架：全屏官方背景图 + 半透明遮罩 + 左侧 NavigationView 风格侧边栏。 */
@Composable
fun MainScreen(prefs: Preferences, onRequestShizuku: () -> Unit) {
    var tab by remember { mutableStateOf(Tab.HOME) }

    Box(Modifier.fillMaxSize()) {
        Image(
            painter = painterResource(R.drawable.bg),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop
        )
        FufuBackdrop(Modifier.fillMaxSize())

        Row(Modifier.fillMaxSize()) {
            // 左侧导航栏（对应原版 NavigationView PaneDisplayMode="Left"）
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(112.dp)
                    .background(FufuColors.SurfaceLight)
                    .padding(vertical = 14.dp, horizontal = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Image(
                    painter = painterResource(R.drawable.icon),
                    contentDescription = "芙芙启动器",
                    modifier = Modifier.size(46.dp).clip(RoundedCornerShape(12.dp))
                )
                Spacer(Modifier.height(4.dp))
                Text("芙芙启动器", fontSize = 11.sp, fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.height(18.dp))
                Tab.values().forEach { t ->
                    val selected = tab == t
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(62.dp)
                            .padding(vertical = 3.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (selected) FufuColors.CardButton.copy(alpha = 0.9f)
                                else Color.Transparent
                            )
                            .clickable { tab = t },
                        contentAlignment = Alignment.Center
                    ) {
                        if (selected) {
                            Box(
                                Modifier.align(Alignment.CenterStart)
                                    .width(3.dp).height(28.dp)
                                    .background(FufuColors.Accent, RoundedCornerShape(2.dp))
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(t.icon, contentDescription = t.label,
                                tint = if (selected) FufuColors.Accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(22.dp))
                            Spacer(Modifier.height(3.dp))
                            Text(t.label, fontSize = 11.sp,
                                color = if (selected) MaterialTheme.colorScheme.onSurface
                                else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                Spacer(Modifier.weight(1f))
                Text("非官方\nAndroid", fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 12.sp)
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
                    Text(tab.label, style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                    Box(
                        modifier = Modifier.clip(RoundedCornerShape(20.dp))
                            .background(FufuColors.SurfaceLight)
                            .clickable { tab = Tab.SETTINGS }
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        val ok = ShizukuBridge.hasPermission()
                        Text(
                            text = if (ok) "● ADB / Shizuku 已连接" else "○ ADB / Shizuku 未授权（点此诊断）",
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
                        Tab.SETTINGS -> SettingsScreen(prefs, onRequestShizuku)
                    }
                }
            }
        }
    }
}
