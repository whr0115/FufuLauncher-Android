package com.fufu.launcher.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fufu.launcher.data.FeedItem
import com.fufu.launcher.data.Preferences
import com.fufu.launcher.services.FeedService
import com.fufu.launcher.services.ShizukuBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun HomeScreen(prefs: Preferences) {
    val feed = FeedService()
    var items by remember { mutableStateOf<List<FeedItem>>(emptyList()) }
    var codes by remember { mutableStateOf<List<String>>(emptyList()) }
    var status by remember { mutableStateOf("正在获取官方资讯…") }

    LaunchedEffect(prefs.useOversea) {
        withContext(Dispatchers.IO) {
            val a = feed.fetchGameContent(prefs.useOversea)
            val b = feed.fetchAnnouncements(prefs.useOversea)
            val c = feed.fetchRedeemCodes(prefs.useOversea)
            items = a.getOrDefault(emptyList()) + b.getOrDefault(emptyList())
            codes = c.getOrDefault(emptyList())
            status = if (items.isEmpty()) "暂无网络或官方内容不可用（离线模式）"
            else "共 ${items.size} 条官方内容"
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("芙芙启动器", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text("Android 移植版 · 非官方", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
        }
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text(status, style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    Text("Shizuku / ADB 精确计时：${if (ShizukuBridge.hasPermission()) "已授权" else "未授权"}",
                        style = MaterialTheme.typography.bodyMedium)
                    Button(onClick = { ShizukuBridge.launchGame(prefs.selectedGamePackage) },
                        Modifier.fillMaxWidth()) {
                        Text("启动已选游戏")
                    }
                }
            }
        }
        if (codes.isNotEmpty()) {
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text("当前兑换码", style = MaterialTheme.typography.titleMedium)
                        codes.take(8).forEach { Text("• $it") }
                    }
                }
            }
        }
        items(items) { item ->
            Card(Modifier.fillMaxWidth().clickable { }) {
                Column(Modifier.padding(16.dp)) {
                    Text(item.title, style = MaterialTheme.typography.titleMedium)
                    if (item.subtitle.isNotBlank()) {
                        Text(item.subtitle, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}
