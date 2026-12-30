package com.fufu.launcher.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.fufu.launcher.data.Preferences
import com.fufu.launcher.services.ApkDownloader
import com.fufu.launcher.services.DiagnosticLog
import com.fufu.launcher.services.GenshinUpdate
import com.fufu.launcher.services.LauncherUpdate
import com.fufu.launcher.services.Mirror
import com.fufu.launcher.services.MirrorProbe
import com.fufu.launcher.services.ShizukuBridge
import com.fufu.launcher.services.UpdateChecker
import com.fufu.launcher.services.UpdateResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.DecimalFormat

fun openWebUrl(context: Context, url: String) {
    runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}

/**
 * 应用启动后自动检查更新（访问 fufu.111240.xyz/app-update.json）：
 * - 每次启动都检查，失败静默不打扰；
 * - 同一个启动器版本 / 同一个原神版本只弹一次。
 */
@Composable
fun UpdateHost(prefs: Preferences) {
    val context = LocalContext.current
    var pending by remember { mutableStateOf<UpdateResult?>(null) }

    LaunchedEffect(Unit) {
        val r = UpdateChecker.check(context)
        prefs.lastUpdateCheckAt = System.currentTimeMillis()
        if (r.error != null) return@LaunchedEffect
        val lp = r.launcher?.takeIf { it.versionCode > prefs.lastPromptedLauncherCode }
        val gp = r.genshin?.takeIf { it.latest != prefs.lastPromptedGenshinVersion }
        if (lp != null || gp != null) {
            lp?.let { prefs.lastPromptedLauncherCode = it.versionCode }
            gp?.let { prefs.lastPromptedGenshinVersion = it.latest }
            pending = UpdateResult(launcher = lp, genshin = gp)
        }
    }

    pending?.let { r ->
        UpdateFlow(
            launcher = r.launcher,
            genshin = r.genshin,
            onDismiss = { pending = null }
        )
    }
}

/** 更新流程总入口：提示弹窗 → 镜像选择 → 应用内下载 → 应用内安装。 */
@Composable
fun UpdateFlow(
    launcher: LauncherUpdate?,
    genshin: GenshinUpdate?,
    onDismiss: () -> Unit
) {
    var showMirrorPicker by remember { mutableStateOf(false) }
    val context = LocalContext.current

    if (launcher == null && genshin == null) return

    if (!showMirrorPicker) {
        UpdateDialog(
            launcher = launcher,
            genshin = genshin,
            onDismiss = onDismiss,
            onDownload = {
                if (launcher != null) showMirrorPicker = true
                else openWebUrl(context, genshin?.url ?: UpdateChecker.DOWNLOAD_PAGE)
            }
        )
    } else if (launcher != null) {
        MirrorDownloadDialog(
            update = launcher,
            onDismiss = onDismiss
        )
    }
}

/** 更新提示弹窗：启动器更新走应用内镜像下载，《原神》更新仍前往下载页。 */
@Composable
fun UpdateDialog(
    launcher: LauncherUpdate?,
    genshin: GenshinUpdate?,
    onDismiss: () -> Unit,
    onDownload: () -> Unit
) {
    if (launcher == null && genshin == null) return
    val title = when {
        launcher != null -> "发现新版本 ${launcher.versionName}"
        genshin != null -> "《原神》有新版本 ${genshin.latest}"
        else -> "发现更新"
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (launcher != null) {
                    launcher.notes.forEach { line ->
                        Text("· $line", style = MaterialTheme.typography.bodySmall)
                    }
                    Text(
                        "点击「立即更新」选择下载线路，在应用内直接下载并安装，无需跳转网页。",
                        style = MaterialTheme.typography.bodySmall,
                        color = FufuColors.Accent
                    )
                }
                if (genshin != null) {
                    if (launcher != null) Spacer(Modifier.height(4.dp))
                    Text(
                        "《原神》已发布 ${genshin.latest}（本机已装 ${genshin.installed}），请前往下载 / 更新。",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDownload) { Text(if (launcher != null) "立即更新" else "去下载") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("稍后") } }
    )
}

private enum class Step { PICK, DOWNLOADING, DONE }

/** 镜像选择 + 应用内下载 + 安装。 */
@Composable
fun MirrorDownloadDialog(update: LauncherUpdate, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val apkUrl = update.apkUrl
    var step by remember { mutableStateOf(Step.PICK) }
    var selected by remember { mutableStateOf<Mirror?>(null) }
    val probes = remember { mutableStateListOf<MirrorProbe>() }
    var probing by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0f) }
    var downloaded by remember { mutableStateOf(0L) }
    var total by remember { mutableStateOf(0L) }
    var error by remember { mutableStateOf("") }
    var apkFile by remember { mutableStateOf<File?>(null) }
    var installMsg by remember { mutableStateOf("") }
    val fmt = remember { DecimalFormat("0.0") }

    fun runProbe() {
        if (probing) return
        probing = true
        error = ""
        probes.clear()
        scope.launch {
            ApkDownloader.MIRRORS.forEach { m ->
                launch {
                    val p = ApkDownloader.probe(m, apkUrl)
                    probes.add(p)
                }
            }
            probing = false
        }
    }

    LaunchedEffect(Unit) { runProbe() }

    fun startDownload(mirror: Mirror) {
        selected = mirror
        step = Step.DOWNLOADING
        error = ""
        progress = 0f
        downloaded = 0L
        total = 0L
        scope.launch {
            val out = ApkDownloader.targetFile(context, update.versionName)
            ApkDownloader.cleanOld(context, out)
            val r = ApkDownloader.download(context, mirror.urlOf(apkUrl), out) { d, t ->
                downloaded = d
                total = t
                progress = if (t > 0) d.toFloat() / t.toFloat() else 0f
            }
            r.onSuccess {
                ApkDownloader.cleanOld(context, it)
                apkFile = it
                step = Step.DONE
                DiagnosticLog.append(context, "UPDATE", "下载完成: ${mirror.name} -> ${it.name} (${it.length()} 字节)")
            }.onFailure { t ->
                error = "下载失败（${mirror.name}）：${t.message ?: t.javaClass.simpleName}。请换一条线路重试。"
                step = Step.PICK
                DiagnosticLog.append(context, "UPDATE", "下载失败: ${mirror.name} -> ${t.message}")
            }
        }
    }

    fun doInstall() {
        val file = apkFile ?: return
        installMsg = ""
        scope.launch {
            if (ShizukuBridge.hasPermission()) {
                val r = withContext(Dispatchers.IO) { ApkDownloader.installWithShizuku(context, file) }
                r.onSuccess {
                    installMsg = "已通过 Shizuku / ADB 安装完成"
                }.onFailure { t ->
                    installMsg = "Shizuku 安装未成功（${t.message}），请改用下方系统安装"
                }
            } else {
                installMsg = if (ApkDownloader.canRequestInstall(context)) {
                    "已调用系统安装器"
                } else {
                    "请先授予「安装未知应用」权限，再点系统安装"
                }
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            shape = RoundedCornerShape(24.dp),
            color = Color(0xFFFBF8FF),
            border = BorderStroke(1.dp, Color(0x226B5AA8))
        ) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    when (step) {
                        Step.PICK -> "选择下载线路"
                        Step.DOWNLOADING -> "正在下载 ${update.versionName}"
                        Step.DONE -> "下载完成"
                    },
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    color = FufuColors.Accent
                )
                Text(
                    "目标版本 ${update.versionName} · 约 ${fmt.format(update.apkSizeMb)} MB · 应用内下载后直接安装",
                    fontSize = 12.sp,
                    color = FufuColors.OnSurfaceSub
                )

                when (step) {
                    Step.PICK -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("已测速 ${probes.size}/${ApkDownloader.MIRRORS.size} 条线路",
                                fontSize = 12.sp, color = FufuColors.OnSurfaceSub, modifier = Modifier.weight(1f))
                            TextButton(onClick = { runProbe() }) { Text(if (probing) "测速中…" else "重新测速") }
                        }
                        if (error.isNotBlank()) {
                            Text(error, fontSize = 12.sp, color = FufuColors.StatusBad)
                        }
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .height(340.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ApkDownloader.MIRRORS.forEach { mirror ->
                                val p = probes.firstOrNull { it.mirror.name == mirror.name }
                                val badge = when {
                                    p == null -> "测速中"
                                    !p.ok -> p.detail
                                    else -> "${p.millis} ms"
                                }
                                val badgeColor = when {
                                    p == null -> FufuColors.OnSurfaceSub
                                    p.ok -> FufuColors.StatusOk
                                    else -> FufuColors.StatusBad
                                }
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(enabled = p?.ok != false) { startDownload(mirror) },
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (mirror.name.contains("自建")) Color(0xFFFCEBF5) else Color.White,
                                    border = BorderStroke(1.dp, Color(0x226B5AA8))
                                ) {
                                    Row(
                                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(Modifier.weight(1f)) {
                                            Text(mirror.name, fontSize = 14.sp, fontWeight = FontWeight.Medium,
                                                color = FufuColors.OnSurfaceText)
                                            Text(mirror.note, fontSize = 11.sp, color = FufuColors.OnSurfaceSub)
                                        }
                                        Text(badge, fontSize = 12.sp, color = badgeColor)
                                    }
                                }
                            }
                        }
                        TextButton(onClick = onDismiss, Modifier.fillMaxWidth()) { Text("取消") }
                    }

                    Step.DOWNLOADING -> {
                        val mb = fmt.format(downloaded / 1024.0 / 1024.0)
                        val totalMb = if (total > 0) fmt.format(total / 1024.0 / 1024.0) else "?"
                        Text("已下载 $mb / $totalMb MB（${(progress * 100).toInt()}%）", fontSize = 13.sp)
                        LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                        Text("线路：${selected?.name ?: ""}", fontSize = 12.sp, color = FufuColors.OnSurfaceSub)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { step = Step.PICK }, Modifier.weight(1f)) { Text("换线路") }
                            TextButton(onClick = onDismiss, Modifier.weight(1f)) { Text("后台/取消") }
                        }
                    }

                    Step.DONE -> {
                        Text("文件已保存到应用目录，可直接安装。", fontSize = 13.sp)
                        Text(
                            "安装方式：优先使用 Shizuku / ADB 静默安装（无需授权）；未授权时申请「安装未知应用」权限并调用系统安装器。",
                            fontSize = 12.sp, color = FufuColors.OnSurfaceSub
                        )
                        if (installMsg.isNotBlank()) {
                            Text(installMsg, fontSize = 12.sp, color = FufuColors.Accent)
                        }
                        Button(onClick = { doInstall() }, Modifier.fillMaxWidth()) { Text("立即安装") }
                        if (!ApkDownloader.canRequestInstall(context) || installMsg.contains("系统安装")) {
                            OutlinedButton(
                                onClick = {
                                    installMsg = "已打开「安装未知应用」设置，授予后返回点「系统安装」"
                                    ApkDownloader.openUnknownSourceSettings(context)
                                },
                                Modifier.fillMaxWidth()
                            ) { Text("申请「安装未知应用」权限") }
                            Button(
                                onClick = {
                                    val f = apkFile
                                    if (f != null) {
                                        val r = ApkDownloader.installWithSystem(context, f)
                                        installMsg = r.fold({ "已调用系统安装器" }, { "调用失败：${it.message}" })
                                    }
                                },
                                Modifier.fillMaxWidth()
                            ) { Text("系统安装") }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = onDismiss, Modifier.weight(1f)) { Text("关闭") }
                            TextButton(onClick = { step = Step.PICK }, Modifier.weight(1f)) { Text("重新选线路") }
                        }
                    }
                }
            }
        }
    }
}
