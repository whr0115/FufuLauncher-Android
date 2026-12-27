package com.fufu.launcher.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.fufu.launcher.data.GachaLogItem
import com.fufu.launcher.services.GachaService

@Composable
fun GachaScreen() {
    val context = LocalContext.current
    var items by remember { mutableStateOf<List<GachaLogItem>>(emptyList()) }
    var message by remember { mutableStateOf("支持导入 UIGF JSON 或祈愿记录 CSV，全部在本地统计") }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val text = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)
                ?.use { it.readText() }.orEmpty()
            items = GachaService.importText(text).getOrThrow()
            message = "已导入 ${items.size} 条祈愿记录"
        }.onFailure { message = "导入失败：${it.message}" }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("祈愿分析", style = MaterialTheme.typography.headlineMedium)
            Button(onClick = { picker.launch("*/*") }, Modifier.fillMaxWidth()) {
                Text("导入 UIGF JSON / CSV")
            }
            Text(message, style = MaterialTheme.typography.bodySmall)
        }
        item {
            val stat = GachaService.analyze(items)
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("总览", style = MaterialTheme.typography.titleMedium)
                    Text("总抽数 ${stat.total} · 五星 ${stat.fiveStars} · 平均 ${"%.1f".format(stat.avgPulls)} 抽 · 最高保底 ${stat.maxPity}")
                }
            }
        }
        items(GachaService.poolNames().toList()) { (type, name) ->
            val stat = GachaService.analyze(items, type)
            if (stat.total > 0) {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text(name, style = MaterialTheme.typography.titleMedium)
                        Text("${stat.total} 抽 · 五星 ${stat.fiveStars} · 平均 ${"%.1f".format(stat.avgPulls)} 抽 · 最高保底 ${stat.maxPity}")
                    }
                }
            }
        }
    }
}
