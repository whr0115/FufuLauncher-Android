package com.fufu.launcher.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fufu.launcher.data.Preferences
import com.fufu.launcher.services.DiagnosticLog
import com.fufu.launcher.services.ShizukuBridge
import com.fufu.launcher.services.UpdateChecker
import com.fufu.launcher.services.UpdateResult
import kotlinx.coroutines.launch

private fun copyText(context: Context, text: String) {
    runCatching {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("芙芙启动器诊断", text))
    }
}

private fun restartApp(context: Context) {
    runCatching {
        val intent = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return
        context.startActivity(Intent.makeRestartActivityTask(intent.component))
        Runtime.getRuntime().exit(0)
    }
}

@Composable
fun SettingsScreen(prefs: Preferences, onRequestShizuku: () -> Unit) {
    val context = LocalContext.current
    var oversea by remember { mutableStateOf(prefs.useOversea) }
    var glassCompat by remember { mutableStateOf(prefs.glassCompat) }
    var showNotices by remember { mutableStateOf(false) }
    var showLog by remember { mutableStateOf(false) }
    var diag by remember { mutableStateOf(ShizukuBridge.diagnostic()) }
    var logText by remember { mutableStateOf("") }
    var hint by remember { mutableStateOf("") }
    var updateMsg by remember { mutableStateOf("") }
    var updateChecking by remember { mutableStateOf(false) }
    var updateDialog by remember { mutableStateOf<UpdateResult?>(null) }
    val updateScope = rememberCoroutineScope()
    val notices = remember {
        runCatching {
            context.resources.openRawResource(com.fufu.launcher.R.raw.notices)
                .bufferedReader(Charsets.UTF_8).use { it.readText() }
        }.getOrDefault("许可声明读取失败")
    }
    val appVersion = remember { UpdateChecker.currentVersionName(context) }
    val appCode = remember { UpdateChecker.currentVersionCode(context) }
    val genshinVersion = remember { UpdateChecker.installedGenshinVersion(context) }

    if (showLog) {
        Column(Modifier.fillMaxSize().padding(14.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { showLog = false }) { Text("返回设置") }
                Button(onClick = { copyText(context, logText); hint = "已复制日志" }) { Text("复制日志") }
                Button(onClick = {
                    DiagnosticLog.clear(context)
                    logText = DiagnosticLog.read(context)
                    hint = "已清空"
                }) { Text("清空日志") }
            }
            Spacer(Modifier.height(6.dp))
            Text(hint, fontSize = 12.sp, color = FufuColors.StatusOk)
            Spacer(Modifier.height(6.dp))
            LazyColumn(Modifier.fillMaxSize().weight(1f)) {
                items(logText.split("\n").ifEmpty { listOf("（暂无日志）") }) { line ->
                    Text(line, fontSize = 12.sp, color = FufuColors.OnSurfaceText)
                }
            }
        }
        return
    }

    if (showNotices) {
        LazyColumn(Modifier.fillMaxSize().statusBarsPadding().padding(16.dp)) {
            item {
                Button(onClick = { showNotices = false }) { Text("返回设置") }
                Spacer(Modifier.height(12.dp))
                Text(notices, style = MaterialTheme.typography.bodySmall)
            }
        }
        return
    }

    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Text("设置", style = MaterialTheme.typography.headlineMedium) }

        // 1) 检查更新置顶：一眼看到当前版本与检查入口
        item {
            FufuCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("检查更新", style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold, color = FufuColors.Accent)
                    Text(
                        "启动器版本：$appVersion（versionCode $appCode）\n" +
                            "原神版本：${genshinVersion ?: "未检测到本机安装"}",
                        fontSize = 14.sp, color = FufuColors.OnSurfaceText
                    )
                    Text("通过 fufu.111240.xyz 检查启动器与《原神》是否有新版本。",
                        style = MaterialTheme.typography.bodySmall)
                    if (updateMsg.isNotBlank()) {
                        Text(updateMsg, fontSize = 13.sp, color = FufuColors.StatusOk)
                    }
                    Button(
                        onClick = {
                            if (!updateChecking) {
                                updateChecking = true
                                updateMsg = "正在检查…"
                                updateScope.launch {
                                    val r = UpdateChecker.check(context)
                                    updateChecking = false
                                    prefs.lastUpdateCheckAt = System.currentTimeMillis()
                                    updateMsg = when {
                                        r.error != null -> "检查失败：${r.error}"
                                        r.launcher == null && r.genshin == null -> "已是最新版本"
                                        else -> "发现新版本：" + listOfNotNull(
                                            r.launcher?.let { "启动器 ${it.versionName}" },
                                            r.genshin?.let { "《原神》${it.latest}" }
                                        ).joinToString("、")
                                    }
                                    if (r.launcher != null || r.genshin != null) updateDialog = r
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(if (updateChecking) "检查中…" else "检查更新") }
                }
            }
        }

        // 2) 长免责声明置顶显眼展示，大字排版
        item {
            FufuCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        "免责声明与使用须知",
                        fontSize = 20.sp,
                        lineHeight = 26.sp,
                        fontWeight = FontWeight.Bold,
                        color = FufuColors.Accent
                    )
                    Text(
                        "本应用是第三方非官方工具，与米哈游及《原神》官方没有任何隶属、合作或授权关系。\n\n" +
                            "本应用不会、也不引导用户进行以下行为：添加个人账户或输入账号密码、登录他人账号、" +
                            "解包或修改游戏安装包、破解或绕过官方付费内容、使用外挂或任何影响游戏平衡的功能。" +
                            "本应用不收集、不上传用户的游戏账号信息，游玩时长、偏好设置等数据只保存在本机。\n\n" +
                            "本应用的部分功能需要用户自行开启系统权限或借助第三方工具才能使用，包括但不限于：" +
                            "Root、Bootloader 解锁、Magisk / KernelSU / LSPosed 等框架与帧率模块、无障碍服务、" +
                            "Shizuku / Axeron / 无线 ADB 授权、米游社网页登录（仅在你主动登录时）。" +
                            "是否开启、是否继续使用，完全由你自己自愿决定，本应用不做任何强制。\n\n" +
                            "请充分了解这些操作可能带来的风险：解锁 Bootloader 或获取 Root 可能导致设备保修失效、" +
                            "数据被清空、系统无法正常更新，部分应用（含游戏）可能无法通过安全检测；" +
                            "第三方模块与第三方下载镜像由第三方维护，本应用无法保证其内容的安全性与完整性；" +
                            "使用帧率解锁等修改可能违反游戏用户协议，存在账号被警告、封禁的风险。" +
                            "以上后果均由使用者自行承担，本应用及开发者不承担任何责任。\n\n" +
                            "如果你不认同以上内容，请立即停止使用并卸载本应用。",
                        fontSize = 15.sp,
                        lineHeight = 23.sp,
                        color = FufuColors.OnSurfaceText
                    )
                }
            }
        }

        // 3) 外观 / 兼容模式
        item {
            FufuCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("液态玻璃兼容模式", style = MaterialTheme.typography.titleMedium)
                            Text("若底栏/侧栏或卡片出现闪黑、灰边时开启，退回经典磨砂玻璃。",
                                style = MaterialTheme.typography.bodySmall)
                        }
                        Switch(checked = glassCompat, onCheckedChange = {
                            glassCompat = it
                            prefs.glassCompat = it
                        })
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("国际服内容", Modifier.weight(1f))
                        Switch(checked = oversea, onCheckedChange = { oversea = it; prefs.useOversea = it })
                    }
                }
            }
        }

        // 4) ADB / Shizuku / Axeron 诊断
        item {
            FufuCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("ADB / Shizuku / Axeron 诊断", style = MaterialTheme.typography.titleMedium)
                    Text(diag, fontSize = 12.sp, color = FufuColors.OnSurfaceText)
                    Text("Axeron 用户：授权弹窗请点「始终允许」，不要点「仅此一次」——后者在应用重启后就会失效，正是「Binder 已连接但仍未授权」的原因。也可在 Axeron「特权」页将本应用设为允许（隐身模式下必须手动允许）。",
                        style = MaterialTheme.typography.bodySmall)
                    if (hint.isNotBlank()) Text(hint, fontSize = 12.sp, color = FufuColors.StatusOk)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = {
                            diag = ShizukuBridge.diagnostic()
                            hint = "已重新检测"
                        }, Modifier.weight(1f)) { Text("刷新诊断") }
                        Button(onClick = {
                            onRequestShizuku()
                            hint = "已发出授权请求，请在弹窗选「始终允许」后点「刷新诊断」"
                        }, Modifier.weight(1f)) { Text("请求授权") }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = {
                            copyText(context, DiagnosticLog.report(context))
                            hint = "已复制诊断报告"
                        }, Modifier.weight(1f)) { Text("复制诊断报告") }
                        Button(onClick = {
                            logText = DiagnosticLog.read(context)
                            showLog = true
                        }, Modifier.weight(1f)) { Text("查看日志") }
                    }
                    Text("防掉线：打开《原神》后若顶部变成「ADB 已断开」，多为系统清理了 Shizuku。把 Shizuku 与芙芙启动器的省电策略设为「无限制」并在最近任务里锁定；也可点下面「后台保活」把它们加入系统白名单（授权后可用，启动游戏时也会自动执行）。",
                        style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = {
                            hint = if (ShizukuBridge.keepAlive(context)) "已把本应用与 Shizuku 加入后台白名单"
                            else "未授权，无法设置后台白名单"
                        }, Modifier.weight(1f)) { Text("后台保活") }
                        Button(onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(
                                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                        Uri.fromParts("package", context.packageName, null)
                                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            }
                        }, Modifier.weight(1f)) { Text("系统应用设置") }
                    }
                    Button(onClick = { restartApp(context) }, Modifier.fillMaxWidth()) {
                        Text("重启本应用（重新连接 ADB）")
                    }
                }
            }
        }

        // 5) 关于与许可（保留入口）
        item {
            FufuCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("关于与许可", style = MaterialTheme.typography.titleMedium)
                    Text("移植自 FufuLauncher-Standalone（MIT），与原开发团队及米哈游无隶属关系。",
                        fontSize = 13.sp, color = FufuColors.OnSurfaceText)
                    Button(onClick = { showNotices = true }, Modifier.fillMaxWidth()) {
                        Text("查看开源许可声明")
                    }
                }
            }
        }
    }

    updateDialog?.let { r ->
        UpdateFlow(
            launcher = r.launcher,
            genshin = r.genshin,
            onDismiss = { updateDialog = null }
        )
    }
}
