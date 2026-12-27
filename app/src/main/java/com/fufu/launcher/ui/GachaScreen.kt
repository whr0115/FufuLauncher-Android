package com.fufu.launcher.ui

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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fufu.launcher.data.GachaLogItem
import com.fufu.launcher.services.GachaService
import kotlinx.coroutines.delay

@Composable
fun GachaScreen() {
    val context = LocalContext.current
    var items by remember { mutableStateOf<List<GachaLogItem>>(emptyList()) }
    var message by remember { mutableStateOf("") }

    // 后台静默抓取到新记录后自动展示，无需任何手动触发
    LaunchedEffect(Unit) {
        while (true) {
            items = GachaService.load(context)
            delay(2_000L)
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val text = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)
                ?.use { it.readText() }.orEmpty()
            val imported = GachaService.importText(text).getOrThrow()
            val merged = GachaService.merge(GachaService.load(context), imported)
            GachaService.save(context, merged)
            items = merged
            message = "已导入 ${imported.size} 条，当前共 ${merged.size} 条"
        }.onFailure { message = "导入失败：${it.message}" }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("祈愿分析", style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.weight(1f))
                Button(onClick = { picker.launch("*/*") }) {
                    Text("上传记录")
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
                        Text("也可以点右上角「上传记录」导入 UIGF JSON / CSV。",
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
