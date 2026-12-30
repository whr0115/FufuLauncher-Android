package com.fufu.launcher.ui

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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.fufu.launcher.data.DailyNoteInfo
import com.fufu.launcher.data.GameRole
import com.fufu.launcher.data.Preferences
import com.fufu.launcher.data.PlayTimeStore
import com.fufu.launcher.services.AccountServices
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun AccountScreen(prefs: Preferences, onRequestShizuku: () -> Unit) {
    val context = LocalContext.current
    val api = remember { AccountServices() }
    val store = remember { PlayTimeStore(context) }
    var cookieInput by remember { mutableStateOf(prefs.cookies) }
    var showLogin by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    var roles by remember { mutableStateOf<List<GameRole>>(emptyList()) }
    var note by remember { mutableStateOf<DailyNoteInfo?>(null) }
    var days by remember { mutableStateOf(store.recentDays(7)) }

    if (showLogin) {
        LoginWebView(
            onCookies = { c ->
                prefs.cookies = c
                cookieInput = c
                showLogin = false
                status = "已获取登录 Cookie（cookie_token / account_id 已保存），点击「刷新账号数据」"
            },
            onClose = { showLogin = false }
        )
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().statusBarsPadding().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("账号与统计", style = MaterialTheme.typography.headlineMedium)
            FufuCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("米游社 Cookie", style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(value = cookieInput, onValueChange = { cookieInput = it },
                        Modifier.fillMaxWidth(), singleLine = true,
                        placeholder = { Text("网页登录或手动粘贴 Cookie") })
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { showLogin = true }, Modifier.weight(1f)) { Text("网页登录") }
                        Button(onClick = {
                            prefs.cookies = cookieInput
                            status = "Cookie 已保存"
                        }, Modifier.weight(1f)) { Text("保存") }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        val hasCookie = cookieInput.isNotBlank() && cookieInput.contains("cookie_token")
                        Text(
                            if (hasCookie) "● 已保存 Cookie" else "○ 尚未登录",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (hasCookie) FufuColors.StatusOk else FufuColors.OnSurfaceSub
                        )
                        if (cookieInput.isNotBlank()) {
                            Button(onClick = {
                                cookieInput = ""
                                prefs.cookies = ""
                                status = "已清空 Cookie"
                            }) { Text("清空") }
                        }
                    }
                    if (status.isNotBlank()) Text(status, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        item {
            FufuCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("签到与便笺", style = MaterialTheme.typography.titleMedium)
                    Button(onClick = {
                        status = "请求中…"
                        kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch {
                            val rr = api.fetchRoles(cookieInput)
                            val all = rr.getOrDefault(emptyList())
                            val first = all.firstOrNull { it.gameBiz.contains("hk4e_cn") } ?: all.firstOrNull()
                            val r1 = api.communityCheckin(cookieInput)
                            val r2 = if (first != null)
                                api.gameCheckin(cookieInput, first.uid, first.region)
                            else api.gameCheckin(cookieInput)
                            val dn = if (first != null) api.dailyNote(cookieInput, first.uid, first.region).getOrNull() else null
                            val dnMsg = if (first != null && dn == null) "便笺：获取失败" else null
                            withContext(Dispatchers.Main) {
                                roles = all
                                note = dn
                                status = listOfNotNull(
                                    r1.fold({ it }, { "社区签到：${it.message}" }),
                                    r2.fold({ it }, { "游戏签到：${it.message}" }),
                                    dnMsg
                                ).joinToString("；")
                            }
                        }
                    }, Modifier.fillMaxWidth()) { Text("刷新账号数据 / 执行签到") }
                    if (roles.isNotEmpty()) {
                        roles.forEach { Text("${it.nickname} (UID ${it.uid} · ${it.region})") }
                    }
                    note?.let {
                        Text("树脂 ${it.resin}/${it.resinMax} · 委托 ${it.dailyTaskNum}/${it.dailyTaskMax} · 洞天钱币 ${it.homeCoin} · 派遣 ${it.expeditionNum}")
                    }
                }
            }
        }
        item {
            FufuCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text("本地游玩时长", style = MaterialTheme.typography.titleMedium)
                    Text("累计：${store.formatDuration(store.totalSeconds())}")
                    Spacer(Modifier.height(8.dp))
                    days.forEach { d ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(d.date, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                            Text(store.formatDuration(d.seconds), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}
