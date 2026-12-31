package com.fufu.launcher.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fufu.launcher.data.GachaLogItem
import com.fufu.launcher.services.GachaService
import com.fufu.launcher.services.UpdateChecker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.Locale

private fun copyText(context: Context, text: String) {
    runCatching {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("芙芙启动器导入错误", text))
    }
}

private fun formatMb(bytes: Long): String =
    if (bytes >= 1024 * 1024) String.format(Locale.US, "%.1f MB", bytes / 1048576.0)
    else String.format(Locale.US, "%.0f KB", bytes / 1024.0)

/** 分块读取所选文件并持续回报字节进度，避免大文件看起来像卡死。 */
private fun readTextWithProgress(context: Context, uri: Uri, onProgress: (Long, Long?) -> Unit): String {
    val resolver = context.contentResolver
    val total: Long? = runCatching {
        resolver.openAssetFileDescriptor(uri, "r")?.use { fd -> fd.length.takeIf { it > 0 } }
    }.getOrNull() ?: runCatching {
        resolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst() && !c.isNull(0)) c.getLong(0).takeIf { it > 0 } else null
        }
    }.getOrNull()

    val out = ByteArrayOutputStream()
    val input = resolver.openInputStream(uri) ?: throw IllegalStateException("无法读取所选文件")
    input.use { inp ->
        val buf = ByteArray(64 * 1024)
        var read = 0L
        var lastReport = 0L
        while (true) {
            val n = inp.read(buf)
            if (n < 0) break
            out.write(buf, 0, n)
            read += n
            val now = System.currentTimeMillis()
            if (now - lastReport >= 160) {
                lastReport = now
                onProgress(read, total)
            }
        }
        onProgress(read, total)
    }
    return out.toString("UTF-8")
}

@Composable
fun GachaScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val uriHandler = LocalUriHandler.current
    var items by remember { mutableStateOf<List<GachaLogItem>>(emptyList()) }
    var message by remember { mutableStateOf("") }
    var importing by remember { mutableStateOf(false) }
    var step by remember { mutableStateOf<GachaService.ImportStep?>(null) }
    var errorText by remember { mutableStateOf("") }
    var elapsed by remember { mutableStateOf(0) }

    // 后台静默抓取到新记录后自动展示，无需任何手动触发
    LaunchedEffect(Unit) {
        while (true) {
            items = withContext(Dispatchers.IO) { GachaService.load(context) }
            delay(2_000L)
        }
    }

    // 导入过程中显示已用时，方便判断大文件读到哪一步
    LaunchedEffect(importing) {
        if (importing) {
            val t0 = System.currentTimeMillis()
            while (true) {
                elapsed = ((System.currentTimeMillis() - t0) / 1000).toInt()
                delay(500L)
            }
        } else {
            elapsed = 0
        }
    }

    /** 后台导入：分阶段显示「读取文件 → 识别格式 → 逐条读取 → 合并去重 → 保存」的细化进度。 */
    fun importFrom(uri: Uri) {
        if (importing) return
        importing = true
        errorText = ""
        message = ""
        step = GachaService.ImportStep("读取文件", "正在打开文件…", 0, null)
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val text = readTextWithProgress(context, uri) { read, total ->
                        val detail = if (total != null && total > 0) {
                            val pct = (read * 100 / total).toInt().coerceIn(0, 100)
                            "已读 ${formatMb(read)} / ${formatMb(total)}（$pct%）"
                        } else {
                            "已读 ${formatMb(read)}"
                        }
                        val frac = if (total != null && total > 0) (read.toFloat() / total).coerceIn(0f, 1f) else null
                        mainHandler.post { step = GachaService.ImportStep("读取文件", detail, 0, frac) }
                    }
                    mainHandler.post {
                        step = GachaService.ImportStep(
                            "识别格式",
                            "文件 ${formatMb(text.length.toLong())}，正在判断 JSON / CSV 结构…",
                            0, 0f
                        )
                    }
                    val imported = GachaService.importText(text) { s ->
                        mainHandler.post { step = s }
                    }.getOrThrow()
                    mainHandler.post {
                        step = GachaService.ImportStep(
                            "合并去重",
                            "已读取 ${imported.size} 条，正在与本机记录比对…",
                            imported.size, null
                        )
                    }
                    val before = GachaService.load(context)
                    val merged = GachaService.merge(before, imported)
                    mainHandler.post {
                        step = GachaService.ImportStep(
                            "保存",
                            "正在写入本机存储（合并后共 ${merged.size} 条）…",
                            merged.size, 1f
                        )
                    }
                    GachaService.save(context, merged)
                    Triple(imported.size, (merged.size - before.size).coerceAtLeast(0), merged)
                }
            }
            importing = false
            result.onSuccess { (read, added, merged) ->
                items = merged
                step = null
                message = "导入完成：读取 $read 条，新增 $added 条，当前共 ${merged.size} 条"
            }.onFailure {
                step = null
                errorText = it.message ?: "${it.javaClass.simpleName}：导入失败"
            }
        }
    }

    /** 反馈：带上版本、机型与具体错误信息，直达 GitHub Issues。 */
    fun feedbackUrl(err: String): String {
        val body = buildString {
            appendLine("**应用版本**：v${UpdateChecker.currentVersionName(context)}")
            appendLine("**设备**：${Build.MANUFACTURER} ${Build.MODEL} / Android ${Build.VERSION.RELEASE}（API ${Build.VERSION.SDK_INT}）")
            appendLine()
            appendLine("**导入提示**：")
            appendLine(err)
            appendLine()
            appendLine("（请把导入失败的那份 JSON 文件直接拖到这里）")
        }
        return "https://github.com/whr0115/FufuLauncher-Android/issues/new?title=" +
            Uri.encode("抽卡记录导入失败 / 格式不支持") + "&body=" + Uri.encode(body)
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) importFrom(uri)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().statusBarsPadding().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("祈愿分析", style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.weight(1f))
                Button(onClick = { picker.launch("*/*") }, enabled = !importing) {
                    Text(if (importing) "导入中…" else "导入记录")
                }
            }
            if (message.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(message, style = MaterialTheme.typography.bodySmall)
            }
        }

        if (importing) {
            item {
                val s = step
                FufuCard(Modifier.fillMaxWidth()) {
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                s?.stage ?: "准备导入",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                modifier = Modifier.weight(1f)
                            )
                            Text("已用时 $elapsed 秒", fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (!s?.detail.isNullOrBlank()) {
                            Text(s?.detail.orEmpty(), fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        val frac = s?.fraction
                        if (frac != null) {
                            LinearProgressIndicator(
                                progress = { frac.coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                        val records = s?.records ?: 0
                        if (records > 0) {
                            Text("已累计解析 $records 条记录", fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        if (errorText.isNotBlank()) {
            item {
                FufuCard(Modifier.fillMaxWidth()) {
                    Column(
                        Modifier.fillMaxWidth().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("导入失败", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = FufuColors.StatusBad)
                        Text(errorText, fontSize = 13.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(onClick = { copyText(context, errorText) }) {
                                Text("复制错误信息")
                            }
                            Button(onClick = {
                                runCatching { uriHandler.openUri(feedbackUrl(errorText)) }
                            }) {
                                Text("上报反馈", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        if (items.isEmpty()) {
            item {
                FufuCard(Modifier.fillMaxWidth()) {
                    Column(
                        Modifier.fillMaxWidth().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("请打开程序", style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold, color = FufuColors.Accent)
                        Text("打开原神或云·原神，进入「祈愿 → 历史记录」后返回，记录会自动截取并分析。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("也可以点右上角「导入记录」导入 UIGF JSON / CSV（含 UIGF v4 / 星历导出）。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        } else {
            item {
                val stat = GachaService.analyze(items)
                FufuCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("总览", style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold)
                        Text("总抽数 ${stat.total} · 五星 ${stat.fiveStars} · 平均 ${"%.1f".format(stat.avgPulls)} 抽 · 最高保底 ${stat.maxPity}")
                    }
                }
            }
            items(GachaService.poolNames().toList()) { (type, name) ->
                val stat = GachaService.analyze(items, type)
                if (stat.total > 0) {
                    FufuCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(name, style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold)
                            Text("${stat.total} 抽 · 五星 ${stat.fiveStars} · 平均 ${"%.1f".format(stat.avgPulls)} 抽 · 最高保底 ${stat.maxPity}",
                                fontSize = 13.sp)
                        }
                    }
                }
            }
            item {
                Text("最近记录", style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold)
            }
            items(items.takeLast(20).asReversed()) { it ->
                FufuCard(Modifier.fillMaxWidth()) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("${it.rarity}★  ${it.name.ifBlank { "未知物品" }}",
                            modifier = Modifier.weight(1f), fontSize = 13.sp,
                            color = if (it.rarity >= 5) FufuColors.Accent
                            else MaterialTheme.colorScheme.onSurface,
                            fontWeight = if (it.rarity >= 5) FontWeight.Bold else FontWeight.Normal)
                        Text("${GachaService.poolNames()[it.gachaType] ?: it.gachaType}  ${it.time.take(16)}",
                            fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}
