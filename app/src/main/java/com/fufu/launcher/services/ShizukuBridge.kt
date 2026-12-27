/*
 * Shizuku / ADB shell bridge — replaces Windows process polling with
 * dumpsys foreground-app detection on Android.
 * Requires user to enable Wireless Debugging and authorize Shizuku on device.
 */
package com.fufu.launcher.services

import android.content.Context
import android.content.pm.PackageManager
import moe.shizuku.server.IShizukuService
import rikka.shizuku.Shizuku
import java.io.FileInputStream

object ShizukuBridge {
    private const val REQ_CODE = 1001

    fun isAvailable(): Boolean = runCatching { Shizuku.getBinder() != null }.getOrDefault(false)

    fun hasPermission(): Boolean =
        isAvailable() && runCatching {
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)

    fun requestPermission(onResult: (Boolean) -> Unit) {
        val listener = Shizuku.OnRequestPermissionResultListener { code, grantResult ->
            if (code == REQ_CODE) {
                onResult(grantResult == PackageManager.PERMISSION_GRANTED)
            }
        }
        Shizuku.addRequestPermissionResultListener(listener)
        runCatching { Shizuku.requestPermission(REQ_CODE) }.onFailure { onResult(false) }
    }

    /** Diagnostic string shown in Settings to distinguish Axeron/Shizuku connection state. */
    fun diagnostic(): String {
        if (!isAvailable()) {
            return "未连接：未收到 ADB 服务 binder（检查 Axeron「AX-权限接管」与「特权」授权）"
        }
        return runCatching {
            "已连接 · 版本 ${Shizuku.getVersion()} · uid ${Shizuku.getUid()} · ${
                if (hasPermission()) "已授权" else "待授权"
            }"
        }.getOrDefault("已连接 · 状态读取失败")
    }

    fun shell(command: String): String {
        if (!hasPermission()) return ""
        val binder = Shizuku.getBinder() ?: return ""
        val service = IShizukuService.Stub.asInterface(binder)
        val process = service.newProcess(arrayOf("sh", "-c", command), null, null)
        return try {
            FileInputStream(process.inputStream.fileDescriptor)
                .bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            runCatching { process.destroy() }
        }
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
