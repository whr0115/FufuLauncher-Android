package com.fufu.launcher.ui

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fufu.launcher.data.GamePackages
import com.fufu.launcher.data.Preferences
import com.fufu.launcher.data.PlayTimeStore
import com.fufu.launcher.services.ShizukuBridge

@Composable
fun GameScreen(prefs: Preferences, onRequestShizuku: () -> Unit) {
    val context = LocalContext.current
    val store = remember { PlayTimeStore(context) }
    var pkg by remember { mutableStateOf(prefs.selectedGamePackage) }
    var status by remember { mutableStateOf("") }
    var tracking by remember { mutableStateOf(prefs.trackingEnabled) }
    var installed by remember { mutableStateOf(setOf<String>()) }
    val authorized = ShizukuBridge.hasPermission()

    LaunchedEffect(Unit) {
        installed = GamePackages.all.map { it.packageName }.filter { p ->
            runCatching { context.packageManager.getPackageInfo(p, 0); true }.getOrDefault(false)
        }.toSet()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("游戏管理", style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(6.dp))
            FufuCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Shizuku 状态：${if (authorized) "已授权（可精确计时）" else "未授权"}")
                    if (!authorized) {
                        Text("使用 Axeron 接管时：确认「设置 → AX-权限接管」已开启，并在 Axeron「特权」页允许「芙芙启动器」（AX 隐身模式下必须手动允许）；使用 Shizuku 时在其授权页允许本应用。授权后可读取前台游戏并精确计时。",
                            style = MaterialTheme.typography.bodySmall)
                        Button(onClick = onRequestShizuku, Modifier.fillMaxWidth()) { Text("请求 Shizuku 授权") }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("启用游玩时长统计", Modifier.weight(1f))
                        Switch(checked = tracking, onCheckedChange = {
                            tracking = it; prefs.trackingEnabled = it
                        })
                    }
                    Text("累计时长：${store.formatDuration(store.totalSeconds())}",
                        style = MaterialTheme.typography.titleMedium)
                }
            }
        }
        item {
            FufuCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("启动目标", style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold)
                    GamePackages.all.forEach { entry ->
                        val selected = pkg == entry.packageName
                        Row(
                            modifier = Modifier.fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (selected) FufuColors.CardButton.copy(alpha = 0.9f)
                                    else androidx.compose.ui.graphics.Color.Transparent
                                )
                                .clickable {
                                    pkg = entry.packageName
                                    prefs.selectedGamePackage = entry.packageName
                                    status = ""
                                }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = selected, onClick = {
                                pkg = entry.packageName
                                prefs.selectedGamePackage = entry.packageName
                                status = ""
                            })
                            Column(Modifier.weight(1f)) {
                                Text(entry.label, fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface)
                                Text("${entry.description} · ${entry.packageName}",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(
                                if (entry.packageName in installed) "已安装" else "未安装",
                                fontSize = 11.sp,
                                color = if (entry.packageName in installed) FufuColors.StatusOk
                                else FufuColors.StatusBad
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = {
                            status = ShizukuBridge.launchGame(pkg)
                                .fold({ "已发送启动指令：${GamePackages.labelOf(pkg)}" }, { "启动失败：${it.message}" })
                        }, Modifier.weight(1f)) { Text("启动游戏") }
                        Button(onClick = {
                            ShizukuBridge.optimizeBackground(pkg)
                            status = "已加入后台白名单：${GamePackages.labelOf(pkg)}"
                        }, Modifier.weight(1f)) { Text("后台保活") }
                    }
                    if (status.isNotBlank()) Text(status, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}
