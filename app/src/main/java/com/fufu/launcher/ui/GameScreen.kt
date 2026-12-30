package com.fufu.launcher.ui

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.runtime.DisposableEffect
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.fufu.launcher.services.GameWatchService
import com.fufu.launcher.services.ShizukuBridge

@Composable
fun GameScreen(prefs: Preferences, onRequestShizuku: () -> Unit) {
    val context = LocalContext.current
    val store = remember { PlayTimeStore(context) }
    var pkg by remember { mutableStateOf(prefs.selectedGamePackage) }
    var status by remember { mutableStateOf("") }
    var tracking by remember { mutableStateOf(prefs.trackingEnabled) }
    var installed by remember { mutableStateOf(setOf<String>()) }
    var accessOn by remember { mutableStateOf(GameWatchService.isEnabled(context)) }
    var accessMsg by remember { mutableStateOf("") }
    // 订阅 Binder 状态：打开游戏回来掉线时这里能及时刷新
    ShizukuBridge.statusVersion.intValue
    val authorized = ShizukuBridge.hasPermission()

    // 从系统无障碍设置返回时刷新状态
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) accessOn = GameWatchService.isEnabled(context)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(Unit) {
        installed = GamePackages.all.map { it.packageName }.filter { p ->
            runCatching { context.packageManager.getPackageInfo(p, 0); true }.getOrDefault(false)
        }.toSet()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().statusBarsPadding().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("游戏管理", style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(6.dp))
            FufuCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("启用游玩时长统计", Modifier.weight(1f))
                        Switch(checked = tracking, onCheckedChange = {
                            tracking = it
                            prefs.trackingEnabled = it
                            if (!it) GameWatchService.stopNow()
                        })
                    }
                    Text("只在《原神》/《云·原神》位于前台时计时，并只在计时期间显示通知；没有计时或关掉开关时通知会立即撤掉。",
                        style = MaterialTheme.typography.bodySmall)
                    Text(
                        "前台监测：${if (accessOn) "已开启" else "未开启"}" +
                            (if (accessOn) "" else "（无法识别是否在游戏中，不会计时）"),
                        color = if (accessOn) FufuColors.StatusOk else FufuColors.StatusBad
                    )
                    if (!accessOn) {
                        Text("点「去开启无障碍」，在系统无障碍页的「已下载的应用」里找到「芙芙启动器」打开开关；已授权 Shizuku 时可直接「一键开启」。",
                            style = MaterialTheme.typography.bodySmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = {
                                runCatching {
                                    context.startActivity(
                                        Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    )
                                }
                            }, modifier = Modifier.weight(1f)) { Text("去开启无障碍") }
                            if (authorized) {
                                Button(onClick = {
                                    val ok = GameWatchService.enableViaShell(context)
                                    accessOn = GameWatchService.isEnabled(context)
                                    accessMsg = if (ok) "已通过 Shizuku 开启无障碍监测" else "自动开启未生效，请手动去无障碍设置里开启"
                                }, modifier = Modifier.weight(1f)) { Text("Shizuku 一键开启") }
                            }
                        }
                        if (accessMsg.isNotBlank()) Text(accessMsg, style = MaterialTheme.typography.bodySmall)
                    }
                    Text("Shizuku 状态：${if (authorized) "已授权" else "未授权"}")
                    if (!authorized) {
                        Text("使用 Axeron 接管时：确认「设置 → AX-权限接管」已开启，并在 Axeron「特权」页允许「芙芙启动器」（AX 隐身模式下必须手动允许）；使用 Shizuku 时在其授权页允许本应用。授权后可用 Shizuku 一键开启无障碍、启动游戏，并复核计时期间的前台应用。",
                            style = MaterialTheme.typography.bodySmall)
                        Button(onClick = onRequestShizuku, Modifier.fillMaxWidth()) { Text("请求 Shizuku 授权") }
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
                            // 手机竖屏：先切横屏主机模式，进入横屏后由 PhoneLandscapeHost 自动拉起游戏；
                            // 平板横屏：保持原来的直接启动。
                            if (context.resources.configuration.smallestScreenWidthDp < FUFU_TABLET_SHORT_SIDE &&
                                context.resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_PORTRAIT
                            ) {
                                enterPhoneLandscapeHost(context, prefs)
                            } else {
                                status = ShizukuBridge.launchGame(pkg)
                                    .fold({ "已发送启动指令：${GamePackages.labelOf(pkg)}" }, { "启动失败：${it.message}" })
                            }
                        }, Modifier.weight(1f)) { Text("启动游戏") }
                        Button(onClick = {
                            status = if (ShizukuBridge.keepAlive(context, listOf(pkg))) {
                                "已把本应用、Shizuku 与该游戏加入后台白名单"
                            } else {
                                "未授权，无法设置后台白名单"
                            }
                        }, Modifier.weight(1f)) { Text("后台保活") }
                    }
                    if (status.isNotBlank()) Text(status, style = MaterialTheme.typography.bodySmall)
                    Text("提示：打开《原神》后若顶部显示「ADB 已断开」，通常是系统清理了 Shizuku。请把 Shizuku 与芙芙启动器的省电策略设为「无限制」，并在最近任务里锁定；「启动游戏」时会自动执行一次后台保活。",
                        style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}
