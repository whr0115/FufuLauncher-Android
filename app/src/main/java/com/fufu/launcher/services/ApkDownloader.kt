package com.fufu.launcher.services

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

/** 一条 GitHub 下载线路：prefix + 原始 GitHub 链接。prefix 为空表示官方直链。 */
data class Mirror(
    val name: String,
    val prefix: String,
    val note: String
) {
    fun urlOf(apkUrl: String): String = if (prefix.isBlank()) apkUrl else prefix + apkUrl
}

/** 测速结果：null 表示不可用。 */
data class MirrorProbe(
    val mirror: Mirror,
    val ok: Boolean,
    val millis: Long,
    val detail: String
)

/**
 * 应用内更新：下载启动器 APK 并安装。
 *
 * - 线路：GitHub Release 直链 + 若干镜像站（均为实测可下载 Release 资产的公共反代）；
 * - 下载：OkHttp 流式写盘，带进度回调，校验 ZIP 魔数与体积；
 * - 安装：优先用 Shizuku / ADB 的 `pm install`（免「安装未知应用」授权），
 *   不可用时回落到系统安装器（需要用户授予「安装未知应用」权限）。
 */
object ApkDownloader {

    /**
     * 镜像站列表。顺序即推荐顺序：自建反代排第一。
     * 这些前缀只用于拼接 `https://github.com/...` 原始链接。
     */
    val MIRRORS: List<Mirror> = listOf(
        Mirror("芙芙自建反代", "https://gh.111240.xyz/", "自建 · 首选"),
        Mirror("gh.2i.gs", "https://gh.2i.gs/", "实测可满速"),
        Mirror("ghproxy.net", "https://ghproxy.net/", "老牌镜像"),
        Mirror("gh-proxy.com", "https://gh-proxy.com/", "备用"),
        Mirror("gh.noki.icu", "https://gh.noki.icu/", "备用"),
        Mirror("gh.sixyin.com", "https://gh.sixyin.com/", "备用"),
        Mirror("gh.monlor.com", "https://gh.monlor.com/", "备用"),
        Mirror("ghproxy.053000.xyz", "https://ghproxy.053000.xyz/", "备用"),
        Mirror("ghproxy.hydroroll.team", "https://ghproxy.hydroroll.team/", "备用"),
        Mirror("GitHub 官方直链", "", "不走镜像"),
    )

    private val http = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .callTimeout(0, TimeUnit.MILLISECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val probeHttp = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .callTimeout(8, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    /** 下载目录：应用外部 files 目录，Shizuku 的 shell 与系统安装器都能读到。 */
    fun targetDir(context: Context): File {
        val dir = File(context.getExternalFilesDir(null) ?: context.filesDir, "update")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun targetFile(context: Context, versionName: String): File {
        val safe = versionName.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "new" }
        return File(targetDir(context), "FufuLauncher-Android-$safe.apk")
    }

    /** 清理旧版本残留的安装包。 */
    fun cleanOld(context: Context, keep: File?) {
        runCatching {
            targetDir(context).listFiles()?.forEach { f ->
                if (f.isFile && f.name.endsWith(".apk") && f.absolutePath != keep?.absolutePath) f.delete()
            }
        }
    }

    /** 探测一条线路是否真的能取到 APK 字节（Range 0-1023），返回耗时。 */
    suspend fun probe(mirror: Mirror, apkUrl: String): MirrorProbe = withContext(Dispatchers.IO) {
        val url = mirror.urlOf(apkUrl)
        val start = System.currentTimeMillis()
        try {
            val req = Request.Builder()
                .url(url)
                .header("Range", "bytes=0-1023")
                .header("User-Agent", "FufuLauncher-Android")
                .build()
            probeHttp.newCall(req).execute().use { resp ->
                val code = resp.code
                if (code !in 200..299) {
                    return@withContext MirrorProbe(mirror, false, 0, "HTTP $code")
                }
                val buf = ByteArray(4)
                val stream = resp.body?.byteStream()
                val read = stream?.read(buf) ?: -1
                val isZip = read == 4 && buf[0] == 0x50.toByte() && buf[1] == 0x4B.toByte()
                val cost = System.currentTimeMillis() - start
                if (!isZip) {
                    MirrorProbe(mirror, false, cost, "返回的不是 APK")
                } else {
                    MirrorProbe(mirror, true, cost, "可用")
                }
            }
        } catch (t: Throwable) {
            MirrorProbe(mirror, false, System.currentTimeMillis() - start, t.javaClass.simpleName)
        }
    }

    /**
     * 下载 APK 到本地。onProgress(已下载字节, 总字节)。
     * 返回失败时由调用方提示用户换一条线路重试。
     */
    suspend fun download(
        context: Context,
        url: String,
        outFile: File,
        onProgress: (Long, Long) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        val tmp = File(outFile.parentFile, outFile.name + ".part")
        try {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "FufuLauncher-Android")
                .build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("HTTP ${resp.code}"))
                }
                val body = resp.body ?: return@withContext Result.failure(IllegalStateException("空响应"))
                val total = body.contentLength()
                var done = 0L
                body.byteStream().use { input ->
                    tmp.outputStream().use { output ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            output.write(buf, 0, n)
                            done += n
                            onProgress(done, total)
                        }
                        output.flush()
                    }
                }
            }
            // 校验：必须是 ZIP（APK）且体积合理
            val magic = ByteArray(4)
            tmp.inputStream().use { it.read(magic) }
            val isZip = magic.size == 4 && magic[0] == 0x50.toByte() && magic[1] == 0x4B.toByte()
            if (!isZip) {
                tmp.delete()
                return@withContext Result.failure(IllegalStateException("下载到的不是 APK（可能镜像返回了网页）"))
            }
            if (tmp.length() < 512 * 1024) {
                tmp.delete()
                return@withContext Result.failure(IllegalStateException("文件过小（${tmp.length()} 字节），疑似下载不完整"))
            }
            if (outFile.exists()) outFile.delete()
            if (!tmp.renameTo(outFile)) {
                tmp.copyTo(outFile, overwrite = true)
                tmp.delete()
            }
            Result.success(outFile)
        } catch (t: Throwable) {
            runCatching { tmp.delete() }
            Result.failure(t)
        }
    }

    /** 是否已获得「安装未知应用」权限（Android 8+ 才有意义）。 */
    fun canRequestInstall(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching { context.packageManager.canRequestPackageInstalls() }.getOrDefault(false)
        } else true

    /** 跳到系统「安装未知应用」授权页。 */
    fun openUnknownSourceSettings(context: Context) {
        runCatching {
            val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
            } else {
                Intent(android.provider.Settings.ACTION_SECURITY_SETTINGS)
            }
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }

    /**
     * 用 Shizuku / ADB 静默安装（shell 权限，不需要「安装未知应用」授权）。
     * 先复制到 /data/local/tmp 再安装，规避 shell 读不到应用外部目录的情况。
     */
    fun installWithShizuku(context: Context, apk: File): Result<String> {
        if (!ShizukuBridge.hasPermission()) {
            return Result.failure(IllegalStateException("Shizuku / ADB 未授权"))
        }
        val remote = "/data/local/tmp/fufu_launcher_update.apk"
        val cmd = buildString {
            append("cp '${apk.absolutePath}' $remote 2>/dev/null || ")
            append("cat '${apk.absolutePath}' > $remote 2>/dev/null; ")
            append("chmod 644 $remote; ")
            append("pm install -r -d $remote; ")
            append("rm -f $remote")
        }
        val out = ShizukuBridge.shell(cmd).trim()
        DiagnosticLog.append(context, "UPDATE", "Shizuku 安装: ${out.take(200).replace('\n', ' ')}")
        val ok = out.contains("Success", ignoreCase = true)
        return if (ok) Result.success(out) else Result.failure(IllegalStateException(out.ifBlank { "安装命令无输出" }))
    }

    /** 用系统安装器安装（需要「安装未知应用」权限）。 */
    fun installWithSystem(context: Context, apk: File): Result<Unit> = runCatching {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apk)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
