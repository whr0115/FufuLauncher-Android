package com.fufu.launcher.ui

import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fufu.launcher.data.GachaLogItem
import com.fufu.launcher.services.GachaService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun GachaScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    var items by remember { mutableStateOf<List<GachaLogItem>>(emptyList()) }
    var message by remember { mutableStateOf("") }
    var importing by remember { mutableStateOf(false) }

    // 后台静默抓取到新记录后自动展示，无需任何手动触发
    LaunchedEffect(Unit) {
        while (true) {
            items = withContext(Dispatchers.IO) { GachaService.load(context) }
            delay(2_000L)
        }
    }

    /** 后台导入：解析/合并都放到 IO 线程，界面按阶段显示「已读取 N 条」。 */
    fun importFrom(uri: Uri) {
        if (importing) return
        importing = true
        message = "正在读取文件…"
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val text = context.contentResolver.openInputStream(uri)
                        ?.use { it.readBytes().toString(Charsets.UTF_8) }
                        ?: throw IllegalStateException("无法读取所选文件")
                    mainHandler.post {
                        message = "已读取 ${(text.length / 1024).coerceAtLeast(1)} KB，正在解析…"
                    }
                    val imported = GachaService.importText(text) { n ->
                        mainHandler.post { message = "正在解析：已读取 $n 条记录…" }
                    }.getOrThrow()
                    if (imported.isEmpty()) {
                        throw IllegalStateException("没找到祈愿记录（支持 UIGF v2/v3/v4、官方记录 JSON、CSV）")
                    }
                    mainHandler.post { message = "已解析 ${imported.size} 条，正在合并去重…" }
                    val before = GachaService.load(context)
                    val merged = GachaService.merge(before, imported)
                    GachaService.save(context, merged)
                    Triple(imported.size, (merged.size - before.size).coerceAtLeast(0), merged)
                }
            }
            importing = false
            result.onSuccess { (read, added, merged) ->
                items = merged
                message = "导入完成：读取 $read 条，新增 $added 条，当前共 ${merged.size} 条"
            }.onFailure {
                message = "导入失败：${it.message ?: it.javaClass.simpleName}"
            }
        }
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
