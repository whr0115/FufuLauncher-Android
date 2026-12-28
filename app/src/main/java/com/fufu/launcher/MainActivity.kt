package com.fufu.launcher

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.fufu.launcher.data.Preferences
import com.fufu.launcher.services.DiagnosticLog
import com.fufu.launcher.services.PlayTimeService
import com.fufu.launcher.services.ShizukuBridge
import com.fufu.launcher.ui.MainScreen
import com.fufu.launcher.ui.FufuAdaptiveRoot
import com.fufu.launcher.ui.FufuTheme
import rikka.shizuku.Shizuku

class MainActivity : ComponentActivity() {
    private val prefs by lazy { Preferences(this) }
    private var autoPermissionRequested = false
    private val permissionListener = Shizuku.OnRequestPermissionResultListener { _, _ ->
        // UI observes ShizukuBridge.hasPermission() on resume
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.navigationBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        ShizukuBridge.init(applicationContext)
        Shizuku.addRequestPermissionResultListener(permissionListener)
        DiagnosticLog.append(applicationContext, "APP", "启动 MainActivity")
        ShizukuBridge.diagnostic()
        startForegroundService(Intent(this, PlayTimeService::class.java))
        setContent {
            FufuTheme {
                // 全局自适应缩放：手机横屏整体缩小、平板放大，详见 Theme.kt 的 FufuAdaptiveRoot
                FufuAdaptiveRoot {
                    MainScreen(prefs = prefs, onRequestShizuku = {
                        if (ShizukuBridge.isAvailable()) {
                            ShizukuBridge.requestPermission { }
                        }
                    })
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Binder 已连上却未授权，通常是 Axeron 只给了「仅此一次」且进程已重启；
        // 主动拉一次授权，让用户选「始终允许」写入永久白名单。
        if (!autoPermissionRequested && ShizukuBridge.isAvailable() && !ShizukuBridge.hasPermission()) {
            autoPermissionRequested = true
            DiagnosticLog.append(applicationContext, "AUTH", "Binder 已连接但未授权，自动请求永久授权")
            ShizukuBridge.requestPermission { }
        }
    }

    override fun onDestroy() {
        Shizuku.removeRequestPermissionResultListener(permissionListener)
        super.onDestroy()
    }
}
