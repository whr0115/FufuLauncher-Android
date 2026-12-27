package com.fufu.launcher.services

import android.content.Context
import android.os.Build
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 应用内可见的诊断日志：同时写 logcat 与本地文件，方便无电脑时直接查看/复制。 */
object DiagnosticLog {
    private const val TAG = "FufuDiag"
    private const val FILE = "fufu_diag.log"
    private const val MAX_LINES = 300
    private val fmt = SimpleDateFormat("MM-dd HH:mm:ss", Locale.CHINA)

    private fun logFile(context: Context) = File(context.filesDir, FILE)

    @Synchronized
    fun append(context: Context, tag: String, msg: String) {
        val line = "${fmt.format(Date())} [$tag] $msg"
        runCatching { Log.i(TAG, line) }
        runCatching {
            val f = logFile(context)
            val lines = (if (f.exists()) f.readLines(Charsets.UTF_8) else emptyList()).toMutableList()
            lines.add(line)
            while (lines.size > MAX_LINES) lines.removeAt(0)
            f.writeText(lines.joinToString("\n"), Charsets.UTF_8)
        }
    }

    @Synchronized
    fun read(context: Context): String = runCatching {
        logFile(context).readText(Charsets.UTF_8)
    }.getOrDefault("（暂无日志）")

    @Synchronized
    fun clear(context: Context) {
        runCatching { logFile(context).writeText("", Charsets.UTF_8) }
    }

    /** 完整诊断报告：环境 + ADB 连接状态 + 最近日志，可一键复制发回排查。 */
    fun report(context: Context): String {
        val pkg = context.packageName
        val ver = runCatching {
            val pi = context.packageManager.getPackageInfo(pkg, 0)
            "${pi.versionName} (${pi.versionCode})"
        }.getOrDefault("未知")
        val head = buildString {
            appendLine("=== 芙芙启动器诊断报告 ===")
            appendLine("时间: ${fmt.format(Date())}")
            appendLine("版本: $ver  包名: $pkg")
            appendLine("设备: ${Build.MANUFACTURER} ${Build.MODEL} / Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine("=== ADB / Shizuku 连接 ===")
            appendLine(ShizukuBridge.diagnostic())
            appendLine("=== 最近日志 ===")
        }
        return head + read(context)
    }
}
