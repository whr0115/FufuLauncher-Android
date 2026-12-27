package com.fufu.launcher.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.fufu.launcher.data.Preferences
import com.fufu.launcher.services.ShizukuBridge

@Composable
fun SettingsScreen(prefs: Preferences, onRequestShizuku: () -> Unit) {
    val context = LocalContext.current
    var dark by remember { mutableStateOf(prefs.darkTheme) }
    var oversea by remember { mutableStateOf(prefs.useOversea) }
    var server by remember { mutableStateOf(prefs.serverBaseUrl) }
    var showNotices by remember { mutableStateOf(false) }
    val notices = remember {
        runCatching {
            context.resources.openRawResource(com.fufu.launcher.R.raw.notices)
                .bufferedReader(Charsets.UTF_8).use { it.readText() }
        }.getOrDefault("许可声明读取失败")
    }

    if (showNotices) {
        LazyColumn(Modifier.fillMaxSize().padding(16.dp)) {
            item {
                Button(onClick = { showNotices = false }) { Text("返回设置") }
                Spacer(Modifier.height(12.dp))
                Text(notices, style = MaterialTheme.typography.bodySmall)
            }
        }
        return
    }

    LazyColumn(
        Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Text("设置", style = MaterialTheme.typography.headlineMedium) }
        item {
            FufuCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("深色主题", Modifier.weight(1f))
                        Switch(checked = dark, onCheckedChange = { dark = it; prefs.darkTheme = it })
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("国际服内容", Modifier.weight(1f))
                        Switch(checked = oversea, onCheckedChange = { oversea = it; prefs.useOversea = it })
                    }
                    OutlinedTextField(value = server, onValueChange = { server = it; prefs.serverBaseUrl = it },
                        Modifier.fillMaxWidth(), singleLine = true, label = { Text("自托管服务地址") })
                }
            }
        }
        item {
            FufuCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Shizuku / Axeron / 无线 ADB", style = MaterialTheme.typography.titleMedium)
                    Text("状态：${ShizukuBridge.diagnostic()}")
                    Text("Axeron 用户：确认「AX-权限接管」已开，并在「特权」中允许本应用（隐身模式下需手动允许）。更换签名后需重新授权。",
                        style = MaterialTheme.typography.bodySmall)
                    Button(onClick = onRequestShizuku, Modifier.fillMaxWidth()) { Text("请求授权 / 重新授权") }
                }
            }
        }
        item {
            FufuCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text("关于与许可", style = MaterialTheme.typography.titleMedium)
                    Text("移植自 FufuLauncher-Standalone（MIT），与原开发团队及米哈游无隶属关系。",
                        style = MaterialTheme.typography.bodySmall)
                    Button(onClick = { showNotices = true }, Modifier.fillMaxWidth()) { Text("查看开源许可声明") }
                }
            }
        }
    }
}
