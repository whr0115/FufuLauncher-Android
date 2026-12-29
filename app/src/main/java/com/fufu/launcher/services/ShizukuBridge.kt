/*
 * Shizuku / ADB shell bridge — replaces Windows process polling with
 * dumpsys foreground-app detection on Android.
 * Requires user to enable Wireless Debugging and authorize Shizuku / Axeron.
 */
package com.fufu.launcher.services

import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.runtime.mutableIntStateOf
import moe.shizuku.server.IShizukuService
import rikka.shizuku.Shizuku
import java.io.FileInputStream

object ShizukuBridge {
    private const val REQ_CODE = 1001
    private var appContext: Context? = null
    private var listenersRegistered = false

    /** Compose 可观察的状态版本号：Binder 断开 / 恢复时自增，界面据此刷新连接状态。 */
    val statusVersion = mutableIntStateOf(0)

    fun init(context: Context) {
        appContext = context.applicationContext
        registerBinderListeners()
    }

    /** 监听 Binder 掉线/恢复（打开游戏后被系统清理是常见原因），并写入诊断日志。 */
    private fun registerBinderListeners() {
        if (listenersRegistered) return
        listenersRegistered = true
        runCatching {
            Shizuku.addBinderDeadListener {
                statusVersion.intValue++
                appContext?.let { c ->
                    DiagnosticLog.append(c, "AUTH", "ADB / Shizuku 连接断开（Binder 丢失）")
                    GachaCapture.markDisconnected(c)
                }
            }
        }
        runCatching {
            Shizuku.addBinderReceivedListener {
                statusVersion.intValue++
                appContext?.let { c -> DiagnosticLog.append(c, "AUTH", "ADB / Shizuku 连接恢复（Binder 已就绪）") }
            }
        }
    }

    fun isAvailable(): Boolean = runCatching { Shizuku.getBinder() != null }.getOrDefault(false)

    fun hasPermission(): Boolean =
        isAvailable() && runCatching {
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)

    fun requestPermission(onResult: (Boolean) -> Unit) {
        val listener = Shizuku.OnRequestPermissionResultListener { code, grantResult ->
            if (code == REQ_CODE) {
                val granted = grantResult == PackageManager.PERMISSION_GRANTED
                appContext?.let { DiagnosticLog.append(it, "AUTH", "授权回调: ${if (granted) "已允许" else "被拒绝 ($grantResult)"}") }
                onResult(granted)
            }
        }
        Shizuku.addRequestPermissionResultListener(listener)
        runCatching { Shizuku.requestPermission(REQ_CODE) }
            .onFailure {
                appContext?.let { c -> DiagnosticLog.append(c, "AUTH", "请求授权异常: ${it.javaClass.simpleName} ${it.message}") }
                onResult(false)
            }
    }

    /** 详细诊断字符串，同时写入应用内日志。 */
    fun diagnostic(): String {
        val binder = runCatching { Shizuku.getBinder() }.getOrNull()
        val sb = StringBuilder()
        if (binder == null) {
            sb.appendLine("Binder: 未收到（Axeron / Shizuku 尚未把 ADB 服务推送给本应用）")
            sb.append("处理：在 Axeron「特权」允许本应用后，点下方「重启本应用」让新进程重新接收 binder")
        } else {
            val version = runCatching { Shizuku.getVersion() }.getOrDefault(-1)
            val uid = runCatching { Shizuku.getUid() }.getOrDefault(-1)
            val perm = runCatching { Shizuku.checkSelfPermission() }.getOrDefault(-1)
            sb.appendLine("Binder: 已连接 · 版本 $version · 服务 uid $uid")
            sb.appendLine("授权检查: ${if (perm == PackageManager.PERMISSION_GRANTED) "已授权" else "未授权 ($perm)"}")
            val idOut = runCatching { shell("id") }.getOrDefault("")
            sb.append("Shell 试探: ${idOut.trim().ifBlank { "无法执行（权限未生效，请重启本应用或重新授权）" }}")
        }
        val result = sb.toString().trimEnd()
        appContext?.let { DiagnosticLog.append(it, "DIAG", result.replace("\n", " | ")) }
        return result
    }

    fun shell(command: String): String {
        if (!hasPermission()) {
            appContext?.let { DiagnosticLog.append(it, "SHELL", "跳过（未授权）: ${command.take(80)}") }
            return ""
        }
        val binder = Shizuku.getBinder() ?: return ""
        val service = IShizukuService.Stub.asInterface(binder)
        return runCatching {
            val process = service.newProcess(arrayOf("sh", "-c", command), null, null)
            try {
                FileInputStream(process.inputStream.fileDescriptor)
                    .bufferedReader(Charsets.UTF_8).use { it.readText() }
            } finally {
                runCatching { process.destroy() }
            }
        }.onFailure {
            appContext?.let { c -> DiagnosticLog.append(c, "SHELL", "执行失败: ${it.javaClass.simpleName} ${it.message}") }
        }.getOrDefault("")
    }

    /** Read currently resumed app package from dumpsys (already verified foreground). */
    fun foregroundPackage(): String? {
        val out = shell("dumpsys activity activities | grep -E 'mResumedActivity|topResumedActivity' | head -2")
        val line = out.lineSequence().firstOrNull { it.contains("mResumedActivity") || it.contains("topResumedActivity") }
            ?: shell("dumpsys window | grep mCurrentFocus | head -1").lineSequence().firstOrNull()
            ?: return null
        val regex = Regex("([a-zA-Z0-9_.-]+)/[a-zA-Z0-9_.$]+")
        return regex.find(line)?.groupValues?.get(1)?.takeIf { it.contains('.') && !it.startsWith("com.android") }
    }

    fun launchGame(packageName: String): Result<Unit> = runCatching {
        // 拉起游戏前先把自己、Shizuku 和游戏加入系统后台白名单，降低打开原神后被清理导致掉线的概率
        appContext?.let { keepAlive(it, listOf(packageName)) }
        val cmd = "monkey -p $packageName -c android.intent.category.LAUNCHER 1"
        val out = shell(cmd)
        appContext?.let { DiagnosticLog.append(it, "LAUNCH", "$packageName -> ${out.trim().take(160).replace('\n', ' ')}") }
        if (out.contains("Events injected: 1") || out.contains("** Monkey aborted due to error.\\nEvents injected: 1")) {
            return@runCatching
        }
        if (out.isBlank()) throw IllegalStateException("Shizuku 未授权，无法通过 ADB 拉起游戏")
    }

    fun optimizeBackground(packageName: String) {
        shell("cmd appops set $packageName RUN_IN_BACKGROUND allow")
        shell("dumpsys deviceidle whitelist +$packageName")
    }

    /**
     * 后台保活：把本应用、Shizuku / Axeron 以及（可选的）游戏包加入系统白名单。
     * 系统清理后台是「打开原神后 ADB 掉线」的最主要原因，这里尽力从系统侧降低被杀概率。
     */
    fun keepAlive(context: Context, extra: List<String> = emptyList()): Boolean {
        if (!hasPermission()) return false
        val candidates = (listOf(
            context.packageName,
            "moe.shizuku.privileged.api",
            "moe.shizuku.manager",
            "com.axeron.manager",
        ) + extra).distinct()
        val installed = candidates.filter { pkg ->
            runCatching { context.packageManager.getPackageInfo(pkg, 0); true }.getOrDefault(false)
        }
        val sb = StringBuilder()
        for (p in installed) {
            sb.append("cmd appops set $p RUN_IN_BACKGROUND allow ; ")
            sb.append("cmd appops set $p RUN_ANY_IN_BACKGROUND allow ; ")
            sb.append("dumpsys deviceidle whitelist +$p ; ")
            sb.append("am set-standby-bucket $p active ; ")
        }
        val out = shell(sb.toString())
        DiagnosticLog.append(context, "KEEP", "后台保活: ${installed.joinToString(",")} -> ${out.trim().take(80).replace('\n', ' ')}")
        return installed.isNotEmpty()
    }

    fun installedPackages(context: Context): List<String> =
        context.packageManager.getInstalledApplications(PackageManager.GET_META_DATA)
            .filter { it.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM == 0 }
            .map { it.packageName }
}
