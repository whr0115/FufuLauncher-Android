package com.fufu.launcher.services

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.view.Display
import android.view.WindowManager
import java.io.File

/** 品牌 Bootloader 解锁支持度。 */
enum class UnlockSupport(val label: String) {
    SUPPORTED("官方支持解锁"),
    PARTIAL("部分机型支持"),
    UNSUPPORTED("官方不支持"),
    UNKNOWN("未知")
}

data class DeviceCheck(
    val brandLabel: String,
    val model: String,
    val androidRelease: String,
    val sdkInt: Int,
    val romTag: String,
    val soc: String,
    val ramGb: Double,
    val screen: String,
    val arm64: Boolean,
    val currentHz: Float,
    val maxHz: Float,
    val rootDetected: Boolean,
    val rootManager: String,
    val bootloader: String,
    val hasLsposed: Boolean,
    val hasVovotool: Boolean,
    val genshinCn: Boolean,
    val genshinGlobal: Boolean,
    val hyperOs: Boolean,
    val unlockSupport: UnlockSupport,
    val unlockNote: String,
    val isXiaomi: Boolean
)

object DeviceInspector {
    private val ROOT_PATHS = listOf(
        "/system/bin/su", "/system/xbin/su", "/sbin/su", "/su/bin/su",
        "/data/adb/magisk", "/data/adb/ksu", "/data/adb/ap"
    )
    const val PKG_MAGISK = "com.topjohnwu.magisk"
    const val PKG_KERNELSU = "me.weishu.kernelsu"
    const val PKG_APATCH = "me.bmax.apatch"
    const val PKG_LSPOSED = "org.lsposed.manager"
    const val PKG_VOVOTOOL = "com.qi.vovotool"
    const val PKG_GENSHIN_CN = "com.miHoYo.Yuanshen"
    const val PKG_GENSHIN_GLOBAL = "com.miHoYo.GenshinImpact"

    fun probe(context: Context): DeviceCheck {
        val display = displayOf(context)
        val modes = runCatching {
            display?.supportedModes?.map { it.refreshRate }?.distinct()?.sorted() ?: emptyList()
        }.getOrDefault(emptyList())
        val currentHz = runCatching { display?.refreshRate ?: 0f }.getOrDefault(0f)
        val maxHz = modes.maxOrNull() ?: currentHz

        val dm = context.resources.displayMetrics
        val (support, note, xiaomi) = unlockInfo()
        val magisk = installed(context, PKG_MAGISK)
        val kernelsu = installed(context, PKG_KERNELSU)
        val apatch = installed(context, PKG_APATCH)
        val su = ROOT_PATHS.any { runCatching { File(it).exists() }.getOrDefault(false) } ||
            execOut("which su").isNotBlank()
        val rootManager = when {
            magisk -> "Magisk"
            kernelsu -> "KernelSU"
            apatch -> "APatch"
            else -> ""
        }

        val soc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            listOf(Build.SOC_MANUFACTURER, Build.SOC_MODEL)
                .filter { it.isNotBlank() }.joinToString(" ")
        } else {
            Build.HARDWARE
        }

        val ram = runCatching {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val mi = ActivityManager.MemoryInfo()
            am.getMemoryInfo(mi)
            mi.totalMem.toDouble() / (1024.0 * 1024.0 * 1024.0)
        }.getOrDefault(0.0)

        val hyper = getprop("ro.mi.os.version.name")
        val miui = getprop("ro.miui.ui.version.name")
        val romTag = when {
            hyper.isNotBlank() -> "HyperOS $hyper"
            miui.isNotBlank() -> "MIUI $miui"
            else -> ""
        }

        return DeviceCheck(
            brandLabel = Build.MANUFACTURER.ifBlank { Build.BRAND }.replaceFirstChar { it.uppercase() },
            model = Build.MODEL,
            androidRelease = Build.VERSION.RELEASE,
            sdkInt = Build.VERSION.SDK_INT,
            romTag = romTag,
            soc = soc,
            ramGb = (ram * 10).toInt() / 10.0,
            screen = "${dm.widthPixels}×${dm.heightPixels}",
            arm64 = Build.SUPPORTED_ABIS.any { it == "arm64-v8a" },
            currentHz = currentHz,
            maxHz = maxHz,
            rootDetected = su || rootManager.isNotBlank(),
            rootManager = rootManager,
            bootloader = bootloaderState(),
            hasLsposed = installed(context, PKG_LSPOSED),
            hasVovotool = installed(context, PKG_VOVOTOOL),
            genshinCn = installed(context, PKG_GENSHIN_CN),
            genshinGlobal = installed(context, PKG_GENSHIN_GLOBAL),
            hyperOs = hyper.isNotBlank(),
            unlockSupport = support,
            unlockNote = note,
            isXiaomi = xiaomi
        )
    }

    private fun displayOf(context: Context): Display? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            context.display
        } else {
            @Suppress("DEPRECATION")
            (context.getSystemService(Context.WINDOW_SERVICE) as WindowManager).defaultDisplay
        }
    }.getOrNull()

    private fun installed(context: Context, pkg: String): Boolean = runCatching {
        context.packageManager.getPackageInfo(pkg, 0)
        true
    }.getOrDefault(false)

    private fun execOut(command: String): String = runCatching {
        val p = Runtime.getRuntime().exec(arrayOf("sh", "-c", command))
        val out = p.inputStream.bufferedReader().use { it.readText() }.trim()
        p.waitFor()
        out
    }.getOrDefault("")

    private fun getprop(name: String): String = execOut("getprop $name")

    private fun bootloaderState(): String {
        val locked = getprop("ro.boot.flash.locked")
        val verified = getprop("ro.boot.verifiedbootstate")
        return when {
            locked == "0" || verified == "orange" -> "已解锁"
            locked == "1" || verified == "green" -> "已锁定"
            verified == "yellow" -> "已锁定（自定义密钥）"
            else -> "未知"
        }
    }

    private fun unlockInfo(): Triple<UnlockSupport, String, Boolean> {
        val key = "${Build.MANUFACTURER} ${Build.BRAND}".lowercase()
        return when {
            listOf("xiaomi", "redmi", "poco").any { key.contains(it) } -> Triple(
                UnlockSupport.SUPPORTED,
                "小米 / Redmi：用官方 Mi Unlock 工具，绑定小米账号后等 168 小时", true
            )
            key.contains("oneplus") -> Triple(
                UnlockSupport.SUPPORTED, "一加：支持官方 fastboot flashing unlock，无需等待", false
            )
            key.contains("google") -> Triple(
                UnlockSupport.SUPPORTED, "Pixel：支持官方 fastboot flashing unlock", false
            )
            listOf("honor", "huawei").any { key.contains(it) } -> Triple(
                UnlockSupport.UNSUPPORTED, "荣耀 / 华为 2018 年后已关闭解锁码申请，无法解锁 Bootloader", false
            )
            listOf("vivo", "iqoo").any { key.contains(it) } -> Triple(
                UnlockSupport.UNSUPPORTED, "vivo / iQOO 官方不支持解锁 Bootloader", false
            )
            key.contains("oppo") || key.contains("realme") -> Triple(
                UnlockSupport.PARTIAL, "OPPO / 真我 国行不支持，部分海外机型支持", false
            )
            key.contains("samsung") -> Triple(
                UnlockSupport.PARTIAL, "三星仅部分国际版机型支持 OEM 解锁", false
            )
            else -> Triple(
                UnlockSupport.UNKNOWN, "未收录的品牌，请先确认官方是否支持解锁 Bootloader", false
            )
        }
    }
}
