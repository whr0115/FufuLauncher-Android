package com.fufu.launcher.services

import android.content.Context
import android.os.Build
import com.fufu.launcher.data.GamePackages
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/** 启动器自身的新版本（versionCode 大于本机才返回）。 */
data class LauncherUpdate(
    val versionCode: Int,
    val versionName: String,
    val url: String,
    val notes: List<String>,
    /** GitHub Release 的 APK 直链，供镜像站拼接后应用内下载。 */
    val apkUrl: String = "",
    val apkSizeMb: Double = 37.0
)

/** 《原神》有新版本（latest 大于已安装版本才返回）。 */
data class GenshinUpdate(
    val latest: String,
    val installed: String,
    val url: String
)

data class UpdateResult(
    val launcher: LauncherUpdate? = null,
    val genshin: GenshinUpdate? = null,
    val error: String? = null
)

/**
 * 检查更新：请求 https://fufu.111240.xyz/app-update.json（GitHub Pages 上的静态清单）。
 * 该文件由仓库根目录的 app-update.json 部署而来，发布新版本时更新；
 * GitHub Actions（.github/workflows/app-update.yml）每天回填一次原神版本号。
 */
object UpdateChecker {
    const val MANIFEST_URL = "https://fufu.111240.xyz/app-update.json"
    const val DOWNLOAD_PAGE = "https://fufu.111240.xyz/#download"

    private val http = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .callTimeout(8, TimeUnit.SECONDS)
        .build()

    private val semver = Regex("""(\d+)\.(\d+)\.(\d+)""")

    fun currentVersionCode(context: Context): Int = runCatching {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode.toInt()
        else @Suppress("DEPRECATION") info.versionCode
    }.getOrDefault(0)

    fun currentVersionName(context: Context): String = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
    }.getOrDefault("")

    /** 已安装的原神版本号（只取 x.y.z 段；未安装 / 读不到返回 null）。 */
    fun installedGenshinVersion(context: Context): String? = runCatching {
        val raw = context.packageManager.getPackageInfo(GamePackages.GENSHIN, 0).versionName ?: return null
        semver.find(raw)?.value
    }.getOrNull()

    private fun parts(v: String): List<Int>? =
        Regex("""^(\d+)\.(\d+)\.(\d+)""").find(v.trim())?.groupValues?.drop(1)?.mapNotNull { it.toIntOrNull() }
            ?.takeIf { it.size == 3 }

    /** latest 是否比 installed 新（按 x.y.z 逐段比较）。 */
    fun isNewer(latest: String, installed: String): Boolean {
        val a = parts(latest) ?: return false
        val b = parts(installed) ?: return false
        for (i in 0 until 3) {
            if (a[i] != b[i]) return a[i] > b[i]
        }
        return false
    }

    suspend fun check(context: Context): UpdateResult = withContext(Dispatchers.IO) {
        val manifest: JSONObject = try {
            fetchManifest()
        } catch (t: Throwable) {
            return@withContext UpdateResult(error = t.message ?: "网络错误")
        }

        // 1) 启动器新版本：比较 versionCode
        val curCode = currentVersionCode(context)
        val launcher = manifest.optJSONObject("launcher")?.let { j ->
            val code = j.optInt("versionCode", 0)
            if (code > curCode) {
                val arr = j.optJSONArray("notes")
                val verName = j.optString("versionName", "").ifBlank { "v$code" }
                val apkUrl = j.optString("apkUrl", "").ifBlank {
                    // 清单未写直链时按本仓库的 Release 命名规则推导
                    val tag = "v$verName"
                    val shortName = verName.removeSuffix("-android")
                    "https://github.com/whr0115/FufuLauncher-Android/releases/download/$tag/FufuLauncher-Android-v$shortName.apk"
                }
                LauncherUpdate(
                    versionCode = code,
                    versionName = verName,
                    url = j.optString("url", "").ifBlank { DOWNLOAD_PAGE },
                    notes = if (arr == null) emptyList() else (0 until arr.length()).map { arr.optString(it) },
                    apkUrl = apkUrl,
                    apkSizeMb = j.optDouble("apkSizeMb", 37.0)
                )
            } else null
        }

        // 2) 《原神》新版本：比较 x.y.z
        val genshin = manifest.optJSONObject("genshin")?.let { j ->
            val latest = j.optString("version", "").trim()
            val installed = installedGenshinVersion(context)
            if (latest.isNotBlank() && installed != null && isNewer(latest, installed)) {
                GenshinUpdate(
                    latest = latest,
                    installed = installed,
                    url = j.optString("url", "").ifBlank { DOWNLOAD_PAGE }
                )
            } else null
        }

        UpdateResult(launcher = launcher, genshin = genshin)
    }

    private fun fetchManifest(): JSONObject {
        // GitHub Pages 的 cache-control 是 max-age=600，加时间戳绕过 10 分钟 CDN 缓存
        val req = Request.Builder()
            .url("$MANIFEST_URL?t=${System.currentTimeMillis()}")
            .header("User-Agent", "FufuLauncher-Android")
            .header("Cache-Control", "no-cache")
            .build()
        http.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code}")
            val body = resp.body?.string().orEmpty()
            if (body.isBlank()) throw IllegalStateException("空响应")
            return JSONObject(body)
        }
    }
}
