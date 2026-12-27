package com.fufu.launcher.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import com.fufu.launcher.data.Preferences

enum class Tab(val label: String, val icon: ImageVector) {
    HOME("首页", Icons.Rounded.Home),
    GAMES("游戏", Icons.Rounded.SportsEsports),
    ACCOUNT("账号", Icons.Rounded.AccountCircle),
    GACHA("祈愿", Icons.Rounded.Casino),
    SETTINGS("设置", Icons.Rounded.Settings),
}

@Composable
fun MainScreen(prefs: Preferences, onRequestShizuku: () -> Unit) {
    var tab by remember { mutableStateOf(Tab.HOME) }
    Scaffold(
        bottomBar = {
            NavigationBar {
                Tab.values().forEach { t ->
                    NavigationBarItem(
                        selected = tab == t,
                        onClick = { tab = t },
                        icon = { Icon(t.icon, contentDescription = t.label) },
                        label = { Text(t.label) }
                    )
                }
            }
        }
    ) { padding ->
        androidx.compose.foundation.layout.Box(Modifier.padding(padding)) {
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
