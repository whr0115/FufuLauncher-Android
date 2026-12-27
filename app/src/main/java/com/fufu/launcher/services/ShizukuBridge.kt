/*
 * Shizuku / ADB shell bridge — replaces Windows process polling with
 * dumpsys foreground-app detection on Android.
 * Requires user to enable Wireless Debugging and authorize Shizuku / Axeron.
 */
package com.fufu.launcher.services

import android.content.Context
import android.content.pm.PackageManager
import moe.shizuku.server.IShizukuService
import rikka.shizuku.Shizuku
import java.io.FileInputStream

object ShizukuBridge {
    private const val REQ_CODE = 1001
    private var appContext: Context? = null

    fun init(context: Context) {
        appContext = context.applicationContext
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

    fun installedPackages(context: Context): List<String> =
        context.packageManager.getInstalledApplications(PackageManager.GET_META_DATA)
            .filter { it.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM == 0 }
            .map { it.packageName }
}
