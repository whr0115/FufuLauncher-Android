package com.fufu.launcher.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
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
                        Text("国际服内容", Modifier.weight(1f))
                        Switch(checked = oversea, onCheckedChange = { oversea = it; prefs.useOversea = it })
                    }
                }
            }
        }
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
                    Button(onClick = { restartApp(context) }, Modifier.fillMaxWidth()) {
                        Text("重启本应用（重新连接 ADB）")
                    }
                }
            }
        }
        item {
            FufuCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("检查更新", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "当前版本 ${UpdateChecker.currentVersionName(context)}（versionCode ${UpdateChecker.currentVersionCode(context)}）",
                        fontSize = 12.sp, color = FufuColors.OnSurfaceText
                    )
                    Text("通过 fufu.111240.xyz 检查启动器与《原神》是否有新版本。",
                        style = MaterialTheme.typography.bodySmall)
                    if (updateMsg.isNotBlank()) {
                        Text(updateMsg, fontSize = 12.sp, color = FufuColors.StatusOk)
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

    updateDialog?.let { r ->
        UpdateDialog(
            launcher = r.launcher,
            genshin = r.genshin,
            onDismiss = { updateDialog = null },
            onDownload = {
                updateDialog = null
                openWebUrl(context, r.launcher?.url ?: r.genshin?.url ?: UpdateChecker.DOWNLOAD_PAGE)
            }
        )
    }
}
