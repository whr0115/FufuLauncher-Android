package com.fufu.launcher.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.fufu.launcher.data.GamePackages
import com.fufu.launcher.data.Preferences
import com.fufu.launcher.services.ShizukuBridge
import com.fufu.launcher.services.UpdateChecker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 内核 5.x / 6.x 临时 Root 中文详细教程（已验证可访问）。 */
const val TEMP_ROOT_TUTORIAL_URL = "https://andgeek.jizhiku.net/archives/4107"

/** 「月虹」提权助手官方站点（已验证可访问）。 */
const val YUEHONG_URL = "https://www.yuehongtiquan.com/"

private const val DOWNLOAD_PAGE_URL = "https://fufu.111240.xyz/#download"

private data class BootComponent(
    val title: String,
    val desc: String,
    val status: String,
    val ready: Boolean,
    val actionLabel: String? = null,
    val action: () -> Unit = {}
)

private fun openUrl(context: Context, url: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
}

private fun installed(context: Context, pkg: String): Boolean = runCatching {
    context.packageManager.getPackageInfo(pkg, 0)
    true
}.getOrDefault(false)

private fun shellOut(command: String): String = runCatching {
    val p = Runtime.getRuntime().exec(arrayOf("sh", "-c", command))
    p.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }.trim()
}.getOrDefault("")

/** 优先走 ADB/Shizuku 读内核；无授权时用普通 shell 的 uname -r 兜底。 */
internal fun readKernelRelease(): String {
    val fromAdb = ShizukuBridge.shell("uname -r")
    return fromAdb.trim().ifBlank { shellOut("uname -r") }
}

internal fun supportsTempRoot(kernel: String): Boolean {
    val major = Regex("""^(\d+)\.""").find(kernel.trim())?.groupValues?.get(1)?.toIntOrNull()
    return major == 5 || major == 6
}

private fun detectComponents(
    context: Context,
    onRequestShizuku: () -> Unit
): Pair<List<BootComponent>, String> {
    val appVersion = UpdateChecker.currentVersionName(context)
    val appReady = appVersion.isNotBlank()
    val launcher = BootComponent(
        title = "芙芙启动器本体",
        desc = "当然是打开游戏用的啦",
        status = if (appReady) "已安装 v$appVersion" else "未检测到",
        ready = appReady
    )

    val hasGenshin = installed(context, GamePackages.GENSHIN)
    val hasGlobal = installed(context, "com.miHoYo.GenshinImpact")
    val hasCloud = installed(context, GamePackages.CLOUD_GENSHIN)
    val games = buildList {
        if (hasGenshin) add("原神国服")
        if (hasGlobal) add("原神国际服")
        if (hasCloud) add("云·原神")
    }
    val game = BootComponent(
        title = "原神 / 云原神",
        desc = "你猜是干嘛用的嘛",
        status = if (games.isNotEmpty()) "已安装：${games.joinToString("、")}" else "未安装（可点右侧去下载）",
        ready = games.isNotEmpty(),
        actionLabel = if (games.isEmpty()) "去下载" else null,
        action = { openUrl(context, DOWNLOAD_PAGE_URL) }
    )

    val adbAvailable = ShizukuBridge.isAvailable()
    val adbGranted = ShizukuBridge.hasPermission()
    val shizuku = BootComponent(
        title = "Shizuku / Axeron（root 管理器）",
        desc = "我们需要更高的权限以便统计时长 & 120 帧的启用",
        status = when {
            adbGranted -> "已授权 · ADB 可用"
            adbAvailable -> "待授权 · 点右侧授权"
            else -> "未连接 · 需开启无线调试"
        },
        ready = adbGranted,
        actionLabel = if (adbGranted) null else "去授权",
        action = onRequestShizuku
    )

    val javaOut = if (adbGranted) ShizukuBridge.shell("id") else shellOut("id")
    val javaReady = javaOut.contains("uid=")
    val java = BootComponent(
        title = "Java",
        desc = "让 adb/root 能直接调用操作系统的底层功能",
        status = when {
            javaReady && adbGranted -> "已就绪（ADB 底层调用可用）"
            javaReady -> "已就绪（Java 层调用可用）"
            else -> "检测失败"
        },
        ready = javaReady
    )

    val kernel = readKernelRelease()
    return listOf(launcher, game, shizuku, java) to kernel
}

/**
 * 首次启动组件自检页：先于更新检查与 Root 检测展示。
 * 4 项真实检测（下方 3 个空位清空），点「同意并安装」后写标记并进入下一阶段。
 */
@Composable
fun BootComponentsHost(
    prefs: Preferences,
    onRequestShizuku: () -> Unit,
    onDone: () -> Unit
) {
    val context = LocalContext.current
    var visible by remember { mutableStateOf(!prefs.bootComponentsDone) }
    var items by remember { mutableStateOf<List<BootComponent>>(emptyList()) }
    var kernel by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(true) }
    val scope = rememberCoroutineScope()

    suspend fun refresh() = withContext(Dispatchers.IO) {
        val (list, k) = detectComponents(context, onRequestShizuku)
        items = list
        kernel = k
        busy = false
    }

    LaunchedEffect(Unit) {
        if (visible) refresh()
    }

    if (!visible) return

    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false
        )
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(FufuGlass.BgTop, FufuGlass.BgMid, FufuGlass.BgBottom)
                    )
                )
                .padding(horizontal = 28.dp, vertical = 24.dp)
        ) {
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                // 左侧：组件清单（仅 4 项，底部 3 个空位清空）
                Column(
                    Modifier
                        .weight(0.68f)
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color(0xF5FFFFFF), Color(0xEBFFFFFF))
                            ),
                            RoundedCornerShape(22.dp)
                        )
                        .border(1.dp, FufuGlass.CardBorder, RoundedCornerShape(22.dp))
                        .padding(18.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        "启动器组件自检",
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = FufuColors.Accent
                    )
                    if (busy) {
                        Text("正在检测本机组件…", fontSize = 13.sp, color = FufuColors.OnSurfaceSub)
                    }
                    items.forEach { c ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .background(
                                    Color(0xB8FFFFFF),
                                    RoundedCornerShape(14.dp)
                                )
                                .border(1.dp, FufuGlass.CardBorder, RoundedCornerShape(14.dp))
                                .padding(horizontal = 14.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                if (c.ready) Icons.Rounded.CheckCircle else Icons.Rounded.Folder,
                                contentDescription = null,
                                tint = if (c.ready) FufuColors.StatusOk else FufuColors.OnSurfaceSub,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(c.title, fontWeight = FontWeight.Bold, fontSize = 13.sp,
                                    color = FufuColors.OnSurfaceText)
                                Text(c.desc, fontSize = 11.sp, color = FufuColors.OnSurfaceSub)
                                Text(c.status, fontSize = 10.sp,
                                    color = if (c.ready) FufuColors.StatusOk else FufuColors.OnSurfaceSub)
                            }
                            if (c.actionLabel != null) {
                                Spacer(Modifier.width(8.dp))
                                OutlinedButton(
                                    onClick = c.action,
                                    modifier = Modifier.height(32.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                ) { Text(c.actionLabel, fontSize = 11.sp) }
                            }
                        }
                    }

                    // 内核 5 系 / 6 系：临时 Root 中文教程 + 月虹入口
                    if (!busy && supportsTempRoot(kernel)) {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color(0x33EE6FB4), Color(0x22C86AD8))
                                    ),
                                    RoundedCornerShape(14.dp)
                                )
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.WarningAmber, contentDescription = null,
                                    tint = FufuColors.Accent, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "检测到内核 $kernel · 支持临时 Root（免解 BL，重启失效）",
                                    fontWeight = FontWeight.Bold, fontSize = 12.sp,
                                    color = FufuColors.OnSurfaceText
                                )
                            }
                            Text(
                                "仅供自有或已授权设备调试使用，操作前请备份数据。",
                                fontSize = 10.sp, color = FufuColors.OnSurfaceSub
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { openUrl(context, TEMP_ROOT_TUTORIAL_URL) }) {
                                    Text("临时 Root 中文教程", fontSize = 11.sp)
                                }
                                Button(onClick = { openUrl(context, YUEHONG_URL) }) {
                                    Text("月虹", fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }

                // 右侧：说明 + 「同意并安装」
                Column(
                    Modifier
                        .weight(0.32f)
                        .fillMaxSize(),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            "启动器需要确认这些内容，才能够确保 fu fu 能够正常启动。这些内容已经包含在应用中，或需要授权后才能正常使用。点击下方按钮，开始检测并完成初始化。",
                            fontSize = 14.sp,
                            lineHeight = 22.sp,
                            color = FufuColors.OnSurfaceText
                        )
                        Text(
                            "完成后将自动检测 Root 权限与 120 帧组件。",
                            fontSize = 12.sp,
                            color = FufuColors.OnSurfaceSub
                        )
                    }
                    Column(
                        Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                prefs.bootComponentsDone = true
                                visible = false
                                onDone()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF8E4164),
                                contentColor = Color.White
                            )
                        ) { Text("同意并安装", fontWeight = FontWeight.Bold, fontSize = 15.sp) }
                        OutlinedButton(
                            onClick = {
                                busy = true
                                scope.launch { refresh() }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("重新检测", fontSize = 12.sp) }
                    }
                }
            }
        }
    }
}
