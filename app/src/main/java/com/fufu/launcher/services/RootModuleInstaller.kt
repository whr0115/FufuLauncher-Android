package com.fufu.launcher.services

import android.content.Context
import android.content.Intent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.withContext
import java.io.File

/**
 * 首次启动检测到 Root 后的一键 120 帧模块准备：
 *  1. 测速镜像源（含自建 gh.111240.xyz），选最快可用线路；
 *  2. 下载 LSPosed Zygisk 模块 ZIP（刷入 Magisk / KernelSU / APatch）；
 *  3. 下载 vovotool APK（LSPosed 模块，解锁原神帧率上限）；
 *  4. 通过 su 静默安装模块 ZIP 与 APK，最后自动跳转到 Root 管理器。
 */
object RootModuleInstaller {
    const val LSPOSED_ZIP_URL =
        "https://github.com/LSPosed/LSPosed/releases/download/v2.2.3/LSPosed-v2.2.3-7982-release.zip"
    const val VOVOTOOL_APK_URL =
        "https://github.com/Qi-2007/vovotool/releases/download/v0.2/vovotool-0.2-arm64.apk"

    /** 并发测速全部镜像，返回按延迟排序的可用线路。 */
    suspend fun fastestMirrors(): List<Mirror> = withContext(Dispatchers.IO) {
        ApkDownloader.MIRRORS.map { m ->
            async { ApkDownloader.probe(m, LSPOSED_ZIP_URL) }
        }.awaitAll()
            .filter { it.ok }
            .sortedBy { it.millis }
            .map { it.mirror }
    }

    /** 用最快可用线路下载指定文件；失败时按顺序尝试下一条。 */
    suspend fun downloadWithMirror(
        context: Context,
        url: String,
        fileName: String,
        onProgress: (String, Long, Long) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        val mirrors = fastestMirrors()
        if (mirrors.isEmpty()) {
            return@withContext Result.failure(IllegalStateException("所有镜像测速均失败，请检查网络"))
        }
        val out = File(ApkDownloader.targetDir(context), fileName)
        var lastErr: Throwable = IllegalStateException("下载失败")
        for (m in mirrors) {
            val r = ApkDownloader.download(context, m.urlOf(url), out) { d, t ->
                onProgress(m.name, d, t)
            }
            if (r.isSuccess) return@withContext r
            lastErr = r.exceptionOrNull() ?: lastErr
        }
        Result.failure(lastErr)
    }

    /** 执行 root shell 命令（su -c），返回 stdout + stderr。 */
    fun rootShell(command: String): String = runCatching {
        val p = Runtime.getRuntime().exec(arrayOf("su", "-c", command))
        val out = p.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        val err = p.errorStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        p.waitFor()
        (out + "\n" + err).trim()
    }.getOrDefault("")

    /** 找到 Root 管理器的实际包名（兼容 Magisk 随机包名）。 */
    fun managerPackage(context: Context, manager: String): String? {
        val candidates = when {
            manager.contains("KernelSU") -> listOf(DeviceInspector.PKG_KERNELSU, "me.weishu.kernelsu")
            manager.contains("APatch") -> listOf(DeviceInspector.PKG_APATCH, "me.bmax.apatch")
            else -> listOf(
                DeviceInspector.PKG_MAGISK, "com.topjohnwu.magisk",
                DeviceInspector.PKG_KERNELSU, DeviceInspector.PKG_APATCH
            )
        }
        candidates.forEach { pkg ->
            if (runCatching { context.packageManager.getPackageInfo(pkg, 0); true }.getOrDefault(false)) return pkg
        }
        // Magisk 随机包名：用 root shell 查实际包名
        val out = rootShell("pm list packages | grep -iE 'magisk|kernelsu|apatch' | head -5")
        return out.lineSequence().mapNotNull { line ->
            line.removePrefix("package:").trim().takeIf { it.isNotBlank() }
        }.firstOrNull()
    }

    /** 通过 su 把 ZIP 安装到对应的 Root 管理器。 */
    fun installModuleZip(context: Context, zip: File, manager: String): Result<String> {
        // 先把文件复制到 root 可读的固定位置，再调用管理器命令安装
        val remote = "/data/local/tmp/fufu_lsposed.zip"
        val cmd = buildString {
            append("cp '${zip.absolutePath}' $remote; chmod 644 $remote; ")
            append(
                when {
                    manager.contains("KernelSU") -> "ksu module install $remote"
                    manager.contains("APatch") -> "apd module install $remote"
                    else -> "magisk --install-module $remote"
                }
            )
            append("; rm -f $remote")
        }
        val out = rootShell(cmd)
        DiagnosticLog.append(context, "ROOT120", "安装模块 ZIP ($manager): ${out.take(240).replace('\n', ' ')}")
        return if (out.contains("success", ignoreCase = true) || out.contains("installed", ignoreCase = true)) {
            Result.success(out)
        } else {
            Result.failure(IllegalStateException(out.ifBlank { "模块安装命令无输出" }))
        }
    }

    /** 通过 su 安装 vovotool APK（免弹未知来源授权）。 */
    fun installVovotoolApk(context: Context, apk: File): Result<String> {
        val remote = "/data/local/tmp/fufu_vovotool.apk"
        val out = rootShell("cp '${apk.absolutePath}' $remote; chmod 644 $remote; pm install -r -d $remote; rm -f $remote")
        DiagnosticLog.append(context, "ROOT120", "安装 vovotool APK: ${out.take(240).replace('\n', ' ')}")
        return if (out.contains("Success", ignoreCase = true)) {
            Result.success(out)
        } else {
            Result.failure(IllegalStateException(out.ifBlank { "APK 安装命令无输出" }))
        }
    }

    /** 把 ZIP / APK 复制到公共 Download 目录，方便用户在管理器里手动挑。 */
    fun copyToDownloads(context: Context, file: File) {
        runCatching {
            val dl = android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS)
            if (!dl.exists()) dl.mkdirs()
            file.copyTo(File(dl, file.name), overwrite = true)
        }
    }

    /** 自动跳转到 Root 管理器（或 LSPosed 管理器）界面。 */
    fun openManager(context: Context, manager: String): Boolean {
        val pkgs = listOfNotNull(
            managerPackage(context, manager),
            DeviceInspector.PKG_LSPOSED,
            DeviceInspector.PKG_MAGISK
        ).distinct()
        for (pkg in pkgs) {
            val intent = context.packageManager.getLaunchIntentForPackage(pkg) ?: continue
            runCatching {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                return true
            }
        }
        return false
    }
}
