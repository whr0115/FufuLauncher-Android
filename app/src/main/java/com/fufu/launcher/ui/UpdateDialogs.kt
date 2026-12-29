package com.fufu.launcher.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.fufu.launcher.data.Preferences
import com.fufu.launcher.services.GenshinUpdate
import com.fufu.launcher.services.LauncherUpdate
import com.fufu.launcher.services.UpdateChecker
import com.fufu.launcher.services.UpdateResult

private const val AUTO_CHECK_INTERVAL_MS = 24L * 60 * 60 * 1000

fun openWebUrl(context: Context, url: String) {
    runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}

/**
 * 应用启动后自动检查更新（访问 fufu.111240.xyz/app-update.json）：
 * - 24 小时内只检查一次；
 * - 同一个启动器版本 / 同一个原神版本只弹一次；
 * - 网络失败静默忽略，不打扰。
 */
@Composable
fun UpdateHost(prefs: Preferences) {
    val context = LocalContext.current
    var pending by remember { mutableStateOf<UpdateResult?>(null) }

    LaunchedEffect(Unit) {
        val now = System.currentTimeMillis()
        if (now - prefs.lastUpdateCheckAt < AUTO_CHECK_INTERVAL_MS) return@LaunchedEffect
        prefs.lastUpdateCheckAt = now
        val r = UpdateChecker.check(context)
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
        UpdateDialog(
            launcher = r.launcher,
            genshin = r.genshin,
            onDismiss = { pending = null },
            onDownload = {
                pending = null
                openWebUrl(context, r.launcher?.url ?: r.genshin?.url ?: UpdateChecker.DOWNLOAD_PAGE)
            }
        )
    }
}

/** 更新提示弹窗：启动器新版本与《原神》新版本可同时显示在同一个弹窗里。 */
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
                    Text("点击「去下载」打开 fufu.111240.xyz 下载页。",
                        style = MaterialTheme.typography.bodySmall)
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
        confirmButton = { TextButton(onClick = onDownload) { Text("去下载") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("稍后") } }
    )
}
