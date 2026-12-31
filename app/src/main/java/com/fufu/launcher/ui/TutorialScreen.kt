package com.fufu.launcher.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fufu.launcher.services.DeviceCheck
import com.fufu.launcher.services.DeviceInspector
import com.fufu.launcher.services.UnlockSupport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

private data class MirrorItem(val name: String, val prefix: String, val note: String)

private val MIRRORS = listOf(
    MirrorItem("芙芙自建反代", "https://gh.111240.xyz/", "自建 · 首选"),
    MirrorItem("EdgeOne 加速", "https://edgeone.gh-proxy.org/", "备选"),
    MirrorItem("GH Proxy", "https://gh-proxy.org/", "备选"),
    MirrorItem("GH Proxy.com", "https://gh-proxy.com/", "备选"),
    MirrorItem("GHProxy.net", "https://ghproxy.net/", "备选"),
    MirrorItem("GH Fast", "https://ghfast.top/", "时好时坏")
)

private const val PROBE_URL =
    "https://github.com/Qi-2007/vovotool/releases/download/v0.2/vovotool-0.2-arm64.apk"

private data class ModuleItem(
    val name: String,
    val desc: String,
    val page: String,
    val direct: String?
)

private val MODULES = listOf(
    ModuleItem(
        "Magisk", "Root 管理器，修补 boot.img 后刷入（当前 v31.1）",
        "https://github.com/topjohnwu/Magisk/releases",
        "https://github.com/topjohnwu/Magisk/releases/download/v31.1/Magisk-v31.1.apk"
    ),
    ModuleItem(
        "LSPosed", "Zygisk 版加载框架，帧率模块的运行环境（当前 v2.2.3）",
        "https://github.com/LSPosed/LSPosed/releases",
        "https://github.com/LSPosed/LSPosed/releases/download/v2.2.3/LSPosed-v2.2.3-7982-release.zip"
    ),
    ModuleItem(
        "沃沃头 vovotool（推荐）", "原神专用，解锁帧率上限 30/45/60/90/120/144/165（当前 v0.2，适配游戏 7.3.0）",
        "https://github.com/Qi-2007/vovotool/releases",
        "https://github.com/Qi-2007/vovotool/releases/download/v0.2/vovotool-0.2-arm64.apk"
    ),
    ModuleItem(
        "UnityFPSUnlocker", "通用 Unity IL2CPP 游戏帧率解锁（当前 5.0.4）",
        "https://github.com/hexstr/UnityFPSUnlocker/releases",
        "https://github.com/hexstr/UnityFPSUnlocker/releases/download/5.0.4/app-debug.apk"
    ),
    ModuleItem(
        "iUnlocker GLTool", "GPU / 机型伪装，备选方案，对原神不一定有效",
        "https://magisk.yssn.tech/zh/modules/iunlockergl",
        null
    )
)

/** 测一条 GitHub 加速线路的延迟（只读前 1KB，不算完整下载）。 */
private object MirrorBench {
    private val client = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .callTimeout(12, TimeUnit.SECONDS)
        .retryOnConnectionFailure(false)
        .build()

    fun measure(prefix: String): Long? {
        val start = System.nanoTime()
        return runCatching {
            val req = Request.Builder()
                .url(prefix + PROBE_URL)
                .header("Range", "bytes=0-1023")
                .header("User-Agent", "FufuLauncher")
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) (System.nanoTime() - start) / 1_000_000 else null
            }
        }.getOrNull()
    }
}

private fun openUrl(context: Context, url: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
}

private fun copyTextToClipboard(context: Context, text: String) {
    runCatching {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("FufuLauncher", text))
    }
}

private fun fmtHz(hz: Float): String = if (hz <= 0f) "未知" else "${java.lang.Math.round(hz)}Hz"

private fun verdict(d: DeviceCheck): String = when {
    d.maxHz < 120f ->
        "结论：屏幕最高 ${fmtHz(d.maxHz)}，未达到 120Hz —— 强开 120 帧提升不了观感，只会增加耗电，不建议折腾。"
    d.unlockSupport == UnlockSupport.UNSUPPORTED ->
        "结论：屏幕满足 120Hz，但当前品牌（${d.brandLabel}）无法解锁 Bootloader，Root 路线走不通。"
    d.rootDetected && d.hasLsposed && d.hasVovotool ->
        "结论：已 Root 且装好 LSPosed 与沃沃头 → 在沃沃头里把「解锁帧率上限」设为 120，再彻底重启原神即可。"
    d.rootDetected && d.hasLsposed ->
        "结论：已 Root 并装好 LSPosed，只差安装沃沃头（或 UnityFPSUnlocker）模块。"
    d.rootDetected ->
        "结论：已检测到 Root，继续装 LSPosed → 帧率模块。"
    d.unlockSupport == UnlockSupport.SUPPORTED ->
        "结论：屏幕与品牌都满足，可以从下面的品牌解锁步骤开始。"
    else ->
        "结论：屏幕满足 120Hz，但当前品牌解锁支持为「${d.unlockSupport.label}」，请先确认能否解锁 Bootloader。"
}

private fun brandSteps(d: DeviceCheck): List<String> {
    val name = "${d.brandLabel} ${d.model}".lowercase()
    return when {
        d.isXiaomi || name.contains("xiaomi") || name.contains("redmi") || name.contains("poco") -> listOf(
            "1. 设置 → 关于手机 → 连点「版本号」7 次，打开开发者选项。",
            "2. 开发者选项里打开「USB 调试」和「OEM 解锁」，并登录小米账号。",
            "3. 在电脑下载小米官方的 Mi Unlock（小米解锁工具），登录同一个小米账号。",
            "4. 手机关机，按住「音量下 + 电源」进 Fastboot（屏幕出现 FASTBOOT / 兔子图标），连电脑。",
            "5. 工具里按提示绑定设备；绑定后通常要等 168 小时（7 天），期间不要退出账号。",
            "6. 时间到后回到同一台电脑点「解锁」。手机会清空数据并重启，出现 unlocked 标志即成功。"
        )
        name.contains("oneplus") || name.contains("google") || name.contains("pixel") -> listOf(
            "1. 设置 → 关于手机 → 连点「版本号」7 次，打开开发者选项。",
            "2. 打开「USB 调试」和「OEM 解锁」。",
            "3. 手机关机，按住「音量下 + 电源」进 Fastboot，连电脑。",
            "4. 在电脑命令行执行：fastboot flashing unlock",
            "5. 按手机屏幕提示确认（会清空数据）。不同机型命令略有差异，以官方说明为准。"
        )
        name.contains("honor") || name.contains("huawei") -> listOf(
            "荣耀 / 华为 2018 年后关闭了解锁码申请，官方渠道无法解锁 Bootloader。",
            "这条 Root 路线在你的设备上走不通，只能等官方开放高帧率，或换一台可解锁的手机。"
        )
        name.contains("vivo") || name.contains("iqoo") -> listOf(
            "vivo / iQOO 官方不支持解锁 Bootloader，Root 路线走不通。"
        )
        name.contains("oppo") || name.contains("realme") -> listOf(
            "OPPO / 真我 国行机型不支持解锁 Bootloader；部分海外版机型支持 fastboot flashing unlock。",
            "国内用户基本走不通这条路线。"
        )
        name.contains("samsung") -> listOf(
            "三星仅部分国际版机型支持 OEM 解锁（开发者选项 → OEM 解锁，再进 Download 模式刷入）。国行机型一般不行。"
        )
        else -> listOf(
            "未收录的品牌：先到官网确认是否支持 Bootloader 解锁，并确认能找到当前系统版本的官方刷机包。"
        )
    }
}

@Composable
fun TutorialScreen() {
    val context = LocalContext.current
    var check by remember { mutableStateOf<DeviceCheck?>(null) }
    var kernel by remember { mutableStateOf("") }
    var probing by remember { mutableStateOf(true) }
    var results by remember { mutableStateOf<Map<String, Long?>>(emptyMap()) }
    var testing by remember { mutableStateOf(false) }
    var hint by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    suspend fun probeOnce() {
        probing = true
        check = withContext(Dispatchers.IO) { DeviceInspector.probe(context) }
        kernel = withContext(Dispatchers.IO) { readKernelRelease() }
        probing = false
    }

    LaunchedEffect(Unit) { probeOnce() }

    val bestPrefix = remember(results) {
        results.entries.filter { it.value != null }
            .minByOrNull { it.value ?: Long.MAX_VALUE }?.key
            ?: MIRRORS.first().prefix
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().statusBarsPadding().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("120 帧解锁教程", style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text("不修改游戏安装包、不动官方签名：用 Root + 模块把原神的帧率上限从 60 提到 120。" +
                "下面会自动读取本机信息，并按你的手机品牌给出对应步骤。",
                style = MaterialTheme.typography.bodySmall)
        }

        item {
            SelfCheckCard(check, probing) {
                scope.launch { probeOnce() }
            }
        }

        check?.let { d ->
            item { BrandUnlockCard(d) }
        }

        item { TempRootCard(kernel) }

        item { CommonStepsCard() }

        item {
            ModulesCard(bestPrefix, onCopied = { hint = it })
            if (hint.isNotBlank()) {
                Text(hint, fontSize = 12.sp, color = FufuColors.StatusOk,
                    modifier = Modifier.padding(top = 4.dp))
            }
        }

        item {
            MirrorsCard(results, testing) {
                if (!testing) {
                    testing = true
                    results = emptyMap()
                    scope.launch {
                        val measured = MIRRORS.map { m ->
                            async(Dispatchers.IO) { m.prefix to MirrorBench.measure(m.prefix) }
                        }.awaitAll().toMap()
                        results = measured
                        testing = false
                    }
                }
            }
        }

        item { FaqCard() }
        item { RiskCard() }
    }
}

@Composable
private fun CheckLine(label: String, value: String, status: Boolean?, suffix: String? = null) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.width(96.dp), fontSize = 12.sp, color = FufuColors.OnSurfaceSub)
        Text(value, Modifier.weight(1f), fontSize = 12.sp, color = FufuColors.OnSurfaceText)
        if (suffix != null) {
            Text(suffix, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                color = if (status == true) FufuColors.StatusOk else FufuColors.StatusBad)
        }
    }
}

@Composable
private fun SelfCheckCard(check: DeviceCheck?, probing: Boolean, onRefresh: () -> Unit) {
    FufuCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("本机自检", style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Button(onClick = onRefresh, enabled = !probing) {
                    Text(if (probing) "检测中…" else "重新检测")
                }
            }
            if (check == null) {
                Text("正在读取设备信息…", style = MaterialTheme.typography.bodySmall)
                return@Column
            }
            val hzOk = check.maxHz >= 120f
            CheckLine(
                "屏幕刷新率",
                "当前 ${fmtHz(check.currentHz)} / 最高 ${fmtHz(check.maxHz)}",
                hzOk,
                if (hzOk) "满足 ≥120Hz" else "不足 120Hz"
            )
            CheckLine("处理器 / 内存", "${check.soc.ifBlank { "未知" }} · ${check.ramGb}GB · ${check.screen}", null)
            CheckLine(
                "系统",
                "Android ${check.androidRelease}（API ${check.sdkInt}）" +
                    if (check.romTag.isNotBlank()) " · ${check.romTag}" else "",
                null
            )
            CheckLine("架构", if (check.arm64) "arm64-v8a（可装 vovotool）" else "非 arm64（vovotool 只支持 arm64）", check.arm64)
            CheckLine(
                "Root",
                if (check.rootDetected) "检测到 Root" + (if (check.rootManager.isNotBlank()) "（${check.rootManager}）" else "")
                else "未检测到 Root",
                check.rootDetected
            )
            CheckLine(
                "Bootloader",
                check.bootloader,
                if (check.bootloader == "已解锁") true else if (check.bootloader == "已锁定") false else null
            )
            CheckLine("LSPosed", if (check.hasLsposed) "已安装" else "未安装", check.hasLsposed)
            CheckLine("沃沃头", if (check.hasVovotool) "已安装" else "未安装", check.hasVovotool)
            CheckLine(
                "原神",
                when {
                    check.genshinCn && check.genshinGlobal -> "国服、国际服均已安装"
                    check.genshinCn -> "已安装（国服）"
                    check.genshinGlobal -> "已安装（国际服）"
                    else -> "未检测到原神"
                },
                if (check.genshinCn || check.genshinGlobal) true else false
            )
            CheckLine("品牌解锁", check.unlockSupport.label, null)
            Text(check.unlockNote, fontSize = 11.sp, color = FufuColors.OnSurfaceSub)
            Spacer(Modifier.height(2.dp))
            Text(verdict(check), fontSize = 12.sp, fontWeight = FontWeight.Bold,
                color = FufuColors.OnSurfaceText)
            val config = LocalConfiguration.current
            val tablet = config.smallestScreenWidthDp >= FUFU_TABLET_SHORT_SIDE
            CheckLine("适配模式", if (tablet) "平板布局（已按屏幕宽度放大）" else "手机布局（已缩小适配）", null)
            Text("说明：检测不到 Root 不一定表示没 Root（Magisk 开了隐藏 / 随机包名时可能读不到）；" +
                "若系统设置里有 120Hz 档位但这里最高值没到 120，请先到「设置 → 显示 → 屏幕刷新率」切到最高档再点重新检测。",
                fontSize = 11.sp, color = FufuColors.OnSurfaceSub)
        }
    }
}

@Composable
private fun BrandUnlockCard(d: DeviceCheck) {
    FufuCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                "第一步：解锁 Bootloader（当前品牌：${d.brandLabel}）",
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold
            )
            brandSteps(d).forEach { line ->
                Text(line, fontSize = 12.sp)
            }
            Text("解锁 Bootloader 会清空手机全部数据，请先备份。解锁后首次开机要重新走初始化，原神需重新下载资源。",
                fontSize = 11.sp, color = FufuColors.StatusBad)
        }
    }
}

@Composable
private fun StepBlock(title: String, lines: List<String>) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        lines.forEach { Text(it, fontSize = 12.sp) }
    }
}

@Composable
private fun CommonStepsCard() {
    FufuCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("完整流程", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text("解锁 Bootloader → 刷 Magisk 拿 Root → 装 LSPosed → 装帧率模块 → 游戏里开 120 帧。全程约 1~2 小时（不含解锁等待的 168 小时）。准备：一台 Windows 电脑、原装数据线、电量 60% 以上、先备份数据。",
                fontSize = 12.sp, color = FufuColors.OnSurfaceSub)

            StepBlock(
                "第二步：刷 Magisk 拿 Root",
                listOf(
                    "1. 记录当前系统版本号（设置 → 关于手机）。",
                    "2. 下载同版本的官方卡刷包 / 线刷包，解压出 boot.img（Android 13 及以上部分机型是 init_boot.img）。版本必须一致，刷错会开不了机。",
                    "3. 安装 Magisk（下载见下方「模块与工具下载」，当前 v31.1）。",
                    "4. 把 boot.img 传到手机，打开 Magisk → 安装 → 选择并修补一个文件 → 选中它；Download 目录会生成 magisk_patched-xxxxx.img。",
                    "5. 手机进 Fastboot 连电脑，执行：fastboot flash boot magisk_patched-xxxxx.img，再 fastboot reboot（若是 init_boot.img 就把 boot 改成 init_boot）。",
                    "6. 重启后打开 Magisk，显示「已安装 Magisk 版本 xx」即成功。系统更新会覆盖 boot、Root 会掉，按上述步骤重新修补刷入即可。"
                )
            )

            StepBlock(
                "第三步：安装 LSPosed",
                listOf(
                    "1. Magisk → 设置 → 开启 Zygisk → 重启。",
                    "2. 下载 LSPosed（Zygisk 版）ZIP（见下方下载，当前 v2.2.3）。",
                    "3. Magisk → 模块 → 从本地安装，刷入 LSPosed 的 ZIP，重启。",
                    "4. 桌面出现「LSPosed 管理器」，能打开看到模块页面就算装好。"
                )
            )

            StepBlock(
                "第四步：安装帧率模块（三选一，推荐 A）",
                listOf(
                    "A. 沃沃头 vovotool（推荐，原神专用）：帧率上限可选 30/45/60/90/120/144/165。",
                    "① 安装 vovotool 的 APK；② 打开 LSPosed 管理器 → 模块 → 启用「沃沃头」→ 作用域勾选原神（国服 com.miHoYo.Yuanshen / 国际服 com.miHoYo.GenshinImpact）；",
                    "③ 先打开一次 vovotool，首页选国服或国际服，让设置同步到框架；④ 「管理 → 画面」→ 开启「自定义图形设置」→「解锁帧率上限」选 120 → 点「保存图形设置」；",
                    "⑤ 彻底退出原神（杀进程）再重新启动，不能只切后台。",
                    "注意：模块和游戏版本绑定（当前适配 7.3.0），游戏大版本更新后要等模块更新再用。",
                    "B. UnityFPSUnlocker（通用 Unity IL2CPP 模块）：下载后在 Magisk 刷 Zygisk 版 ZIP 或装它的 LSPosed APK（二选一，别同时装）；",
                    "创建 /data/local/tmp/TargetList.json：{\"global\":{\"delay\":10,\"mod_opcode\":false,\"fps\":0,\"scale\":1.0},\"custom\":{\"com.miHoYo.Yuanshen\":{\"fps\":120,\"mod_opcode\":true,\"delay\":15}}}",
                    "再执行 chmod 755 /data/local/tmp/TargetList.json，重启手机后启动原神。mod_opcode=true 用于防止游戏把帧率锁回 60；若闪退改回 false 再试。",
                    "C. iUnlocker GLTool（机型 / GPU 伪装，备选）：伪装 GPU、屏幕刷新率、机型等信息让游戏以为是旗舰机；对原神不一定有效，需实测。"
                )
            )

            StepBlock(
                "第五步：验证是否真的 120 帧",
                listOf(
                    "1. 进游戏，打开设置 → 图像，确认帧率选项或实际帧率。",
                    "2. 电脑终端执行：adb shell dumpsys gfxinfo com.miHoYo.Yuanshen framestats",
                    "3. 或用系统自带的游戏工具箱 / 帧率悬浮窗查看。",
                    "4. 如果一直显示 60：检查作用域、检查有没有彻底重启游戏。"
                )
            )
        }
    }
}

@Composable
private fun ModulesCard(bestPrefix: String, onCopied: (String) -> Unit) {
    val context = LocalContext.current
    FufuCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("模块与工具下载", style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold)
            Text("都是第三方开源项目：只认准对应 GitHub 仓库的 Release，不要用来路不明的网盘文件。官方打不开就用镜像下载（镜像前缀 + 原始 GitHub 链接）。",
                fontSize = 11.sp, color = FufuColors.OnSurfaceSub)
            MODULES.forEach { m ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(m.name, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Text(m.desc, fontSize = 11.sp, color = FufuColors.OnSurfaceSub)
                    }
                    TextButton(onClick = { openUrl(context, m.page) }) { Text("GitHub") }
                    if (m.direct != null) {
                        TextButton(onClick = {
                            openUrl(context, bestPrefix + m.direct)
                            onCopied("已用镜像打开下载：$bestPrefix${m.direct}")
                        }) { Text("镜像下载") }
                        TextButton(onClick = {
                            copyTextToClipboard(context, bestPrefix + m.direct)
                            onCopied("已复制下载链接")
                        }) { Text("复制") }
                    }
                }
            }
            Text("镜像下载当前使用：$bestPrefix（可在下方「镜像源」里测速换更快的一条）",
                fontSize = 11.sp, color = FufuColors.OnSurfaceSub)
        }
    }
}

@Composable
private fun MirrorsCard(
    results: Map<String, Long?>,
    testing: Boolean,
    onTest: () -> Unit
) {
    FufuCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("GitHub 镜像源（国内加速）", style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Button(onClick = onTest, enabled = !testing) {
                    Text(if (testing) "测速中…" else "测速")
                }
            }
            Text("用法：镜像地址 = 加速前缀 + 原始 GitHub 链接。例如：https://edgeone.gh-proxy.org/https://github.com/Qi-2007/vovotool/releases/download/v0.2/vovotool-0.2-arm64.apk\n" +
                "点「测速」实测每条线路的延迟，成功且延迟最低的就是当前最快的；某条失败就换下一条。",
                fontSize = 11.sp, color = FufuColors.OnSurfaceSub)
            MIRRORS.forEach { m ->
                val ms = results[m.prefix]
                val status = when {
                    testing -> "测试中…"
                    results.isEmpty() -> "未测"
                    ms == null -> "不可用"
                    else -> "$ms ms"
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("${m.name}（${m.note}）", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text(m.prefix, fontSize = 11.sp, color = FufuColors.OnSurfaceSub)
                    }
                    Text(
                        status,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = when {
                            testing || results.isEmpty() -> FufuColors.OnSurfaceSub
                            ms == null -> FufuColors.StatusBad
                            else -> FufuColors.StatusOk
                        }
                    )
                }
            }
            Text("第三方加速线路无法保证文件未被修改，在意完整性请使用 GitHub 官方直连。排在最前的 gh.111240.xyz 是本站自建反代，其余为公共线路：EdgeOne（edgeone.gh-proxy.org）与 gh-proxy.org 多数网络下较稳，ghfast.top 时好时坏。",
                fontSize = 11.sp, color = FufuColors.OnSurfaceSub)
        }
    }
}

@Composable
private fun FaqCard() {
    FufuCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("常见问题", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            listOf(
                "LSPosed 模块列表里找不到原神 → 作用域没勾，或包名不对（国服 com.miHoYo.Yuanshen）。",
                "保存后没变化 → 没杀进程重启游戏，只切了后台。",
                "游戏闪退 → 模块与游戏版本不匹配；先禁用全部模块看原版能否启动，再逐个排查。",
                "帧率掉回 60 → 方案 B 把 mod_opcode 改 true；方案 A 确认已点「保存图形设置」。",
                "提示环境异常 / 登录异常 → 触发了 Root 检测：在 Magisk 里开启隐藏（随机包名 / DenyList / Shamiko），把游戏加入隐藏。",
                "手机发烫、掉帧 → 正常，120 帧压力很大；可降分辨率、改开 90 帧、加散热。",
                "系统更新后 Root 没了 → 升级覆盖了 boot，按第二步重新修补刷入。",
                "坑：已用 LSPosed 注入原神（方案 A/B）时，不要把原神加进 Zygisk 的 DenyList，否则 Zygisk 不给它注入，模块失效。"
            ).forEach { Text(it, fontSize = 12.sp) }
        }
    }
}

@Composable
private fun RiskCard() {
    FufuCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("风险提示（请务必读）", style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold)
            listOf(
                "解锁 Bootloader 会清空手机全部数据，部分品牌解锁后可能影响保修。",
                "120 帧会让手机更热、更耗电，长期高温会加速电池老化。",
                "使用第三方模块修改游戏属于非官方行为，存在被游戏风控、警告或封号的风险，后果自负。",
                "刷机有变砖风险，请严格按系统版本对应的镜像操作。"
            ).forEach { Text(it, fontSize = 12.sp) }
        }
    }
}

/** 内核 5 系 / 6 系临时 Root 中文详细教程与「月虹」官方入口。 */
@Composable
private fun TempRootCard(kernel: String) {
    val context = LocalContext.current
    val supported = supportsTempRoot(kernel)
    FufuCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "临时 Root 与「月虹」",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = FufuColors.Accent
            )
            Text(
                if (supported) {
                    "ADB 读取内核：$kernel —— 内核 5 系 / 6 系，支持免解 BL 的临时 Root（重启即失效）。"
                } else {
                    "当前内核：${kernel.ifBlank { "未读取到" }}。内核 5 系 / 6 系设备可尝试免解 BL 的临时 Root。"
                },
                fontSize = 12.sp,
                color = FufuColors.OnSurfaceText
            )
            if (supported) {
                Button(onClick = { openUrl(context, TEMP_ROOT_TUTORIAL_URL) }) {
                    Text("临时 Root 中文教程", fontSize = 12.sp)
                }
            }
            OutlinedButton(onClick = { openUrl(context, YUEHONG_URL) }) {
                Text("月虹（提权助手官方站点）", fontSize = 12.sp)
            }
            Text(
                "仅供自有或已获授权设备调试使用，操作前请备份数据；临时权限重启后自动回收。",
                fontSize = 11.sp,
                color = FufuColors.OnSurfaceSub
            )
        }
    }
}
