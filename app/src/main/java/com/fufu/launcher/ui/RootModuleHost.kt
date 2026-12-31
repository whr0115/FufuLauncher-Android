package com.fufu.launcher.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.fufu.launcher.data.Preferences
import com.fufu.launcher.services.DeviceInspector
import com.fufu.launcher.services.RootModuleInstaller
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.DecimalFormat

private enum class RootStep { ASK, WORK, RESULT }

/**
 * 首次启动 Root 检测：
 * - 检测到 Root 才弹窗询问，点「否」写标记，以后不再打扰；
 * - 点「是」自动测速镜像 → 下载 LSPosed ZIP + vovotool APK → su 静默安装 → 跳转 Root 管理器。
 */
@Composable
fun RootModuleHost(prefs: Preferences) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var step by remember { mutableStateOf<RootStep?>(null) }
    var manager by remember { mutableStateOf("") }
    var line by remember { mutableStateOf("") }
    var progress by remember { mutableStateOf(0f) }
    var resultText by remember { mutableStateOf("") }
    var zipFile by remember { mutableStateOf<File?>(null) }
    var apkFile by remember { mutableStateOf<File?>(null) }
    val fmt = remember { DecimalFormat("0.0") }

    LaunchedEffect(Unit) {
        if (prefs.rootModulePromptDone) return@LaunchedEffect
        val d = withContext(Dispatchers.IO) { DeviceInspector.probe(context) }
        if (d.rootDetected) {
            manager = d.rootManager.ifBlank { "Root" }
            step = RootStep.ASK
        } else {
            // 无 Root：本次不弹，也不写标记（以后若刷了 Root 还能提示一次）
        }
    }

    fun startInstall() {
        prefs.rootModulePromptDone = true
        step = RootStep.WORK
        resultText = ""
        scope.launch {
            val sb = StringBuilder()
            try {
                line = "正在测速下载镜像（含自建反代 gh.111240.xyz）…"
                val zip = RootModuleInstaller.downloadWithMirror(
                    context, RootModuleInstaller.LSPOSED_ZIP_URL, "LSPosed-v2.2.3-release.zip"
                ) { mirror, d, t ->
                    line = "下载 LSPosed 模块（$mirror）：${fmt.format(d / 1024.0 / 1024.0)} / ${fmt.format(t / 1024.0 / 1024.0)} MB"
                    progress = if (t > 0) (d.toFloat() / t.toFloat()) * 0.5f else 0f
                }.getOrThrow()
                zipFile = zip
                sb.appendLine("✓ 已下载 LSPosed 模块 ZIP（${fmt.format(zip.length() / 1024.0 / 1024.0)} MB）")

                line = "正在安装 LSPosed 到 $manager …"
                progress = 0.55f
                val r1 = withContext(Dispatchers.IO) { RootModuleInstaller.installModuleZip(context, zip, manager) }
                sb.appendLine(
                    r1.fold(
                        { "✓ LSPosed 模块已安装到 $manager（重启后生效）" },
                        { "✗ LSPosed 自动安装未成功：${it.message}（已复制到 Download，可在管理器里手动选）" }
                    )
                )
                RootModuleInstaller.copyToDownloads(context, zip)

                line = "正在下载 vovotool 120 帧模块…"
                progress = 0.65f
                val apk = RootModuleInstaller.downloadWithMirror(
                    context, RootModuleInstaller.VOVOTOOL_APK_URL, "vovotool-0.2-arm64.apk"
                ) { mirror, d, t ->
                    line = "下载 vovotool（$mirror）：${fmt.format(d / 1024.0 / 1024.0)} / ${fmt.format(t / 1024.0 / 1024.0)} MB"
                    progress = 0.65f + (if (t > 0) (d.toFloat() / t.toFloat()) * 0.25f else 0f)
                }.getOrThrow()
                apkFile = apk
                sb.appendLine("✓ 已下载 vovotool APK（${fmt.format(apk.length() / 1024.0 / 1024.0)} MB）")

                line = "正在安装 vovotool …"
                progress = 0.92f
                val r2 = withContext(Dispatchers.IO) { RootModuleInstaller.installVovotoolApk(context, apk) }
                sb.appendLine(
                    r2.fold(
                        { "✓ vovotool 已安装" },
                        { "✗ vovotool 自动安装未成功：${it.message}（已复制到 Download，可手动安装）" }
                    )
                )
                RootModuleInstaller.copyToDownloads(context, apk)

                sb.appendLine("下一步：重启手机 → 打开 LSPosed → 模块启用「沃沃头」→ 作用域勾选原神 → 彻底重启原神即可开 120 帧。")
                resultText = sb.toString().trimEnd()
                progress = 1f
                line = "正在跳转到 Root 管理器…"
                withContext(Dispatchers.IO) { RootModuleInstaller.openManager(context, manager) }
                step = RootStep.RESULT
            } catch (t: Throwable) {
                sb.appendLine("✗ 流程中断：${t.message ?: t.javaClass.simpleName}")
                if (zipFile != null) sb.appendLine("已下载的文件保留在应用目录与 Download，可在管理器里手动安装。")
                resultText = sb.toString().trimEnd()
                step = RootStep.RESULT
            }
        }
    }

    when (step) {
        null -> Unit
        RootStep.ASK -> AlertDialog(
            onDismissRequest = { prefs.rootModulePromptDone = true; step = null },
            title = { Text("检测到设备已 Root（$manager）") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("是否自动从测速最快的镜像源下载并安装 120 帧解锁组件？")
                    Text(
                        "将自动下载 LSPosed 模块 ZIP 与 vovotool APK，安装到 $manager 并自动跳转管理器。" +
                            "装完需重启手机，并在 LSPosed 作用域勾选原神。",
                        style = MaterialTheme.typography.bodySmall,
                        color = FufuColors.OnSurfaceSub
                    )
                }
            },
            confirmButton = { TextButton(onClick = { startInstall() }) { Text("是，自动安装") } },
            dismissButton = { TextButton(onClick = { prefs.rootModulePromptDone = true; step = null }) { Text("否") } }
        )
        RootStep.WORK -> Dialog(
            onDismissRequest = {},
            properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false)
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                shape = RoundedCornerShape(22.dp),
                color = Color(0xFFFBF8FF)
            ) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("正在准备 120 帧模块", fontWeight = FontWeight.Bold, fontSize = 17.sp,
                        color = FufuColors.Accent)
                    Text(line, fontSize = 12.sp, color = FufuColors.OnSurfaceSub)
                    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                    Text("首次下载约 8 MB，请保持网络畅通，不要关闭应用。",
                        fontSize = 11.sp, color = FufuColors.OnSurfaceSub)
                }
            }
        }
        RootStep.RESULT -> AlertDialog(
            onDismissRequest = { step = null },
            title = { Text("120 帧模块准备完成") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(resultText, fontSize = 12.sp, color = FufuColors.OnSurfaceText)
                }
            },
            confirmButton = {
                Button(onClick = {
                    RootModuleInstaller.openManager(context, manager)
                    step = null
                }) { Text("打开 Root 管理器") }
            },
            dismissButton = { OutlinedButton(onClick = { step = null }) { Text("完成") } }
        )
    }
}
