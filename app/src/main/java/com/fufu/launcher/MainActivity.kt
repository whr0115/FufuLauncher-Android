package com.fufu.launcher

import android.Manifest
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.fufu.launcher.data.GamePackages
import com.fufu.launcher.data.Preferences
import com.fufu.launcher.services.DiagnosticLog
import com.fufu.launcher.services.GachaCapture
import com.fufu.launcher.services.ShizukuBridge
import com.fufu.launcher.ui.FufuAdaptiveRoot
import com.fufu.launcher.ui.FufuTheme
import com.fufu.launcher.ui.MainScreen
import com.fufu.launcher.ui.PhoneLandscapeHost
import com.fufu.launcher.ui.PhoneMainScreen
import com.fufu.launcher.ui.UpdateHost
import rikka.shizuku.Shizuku

class MainActivity : ComponentActivity() {
    private val prefs by lazy { Preferences(this) }
    private var autoPermissionRequested = false
    private val permissionListener = Shizuku.OnRequestPermissionResultListener { _, _ ->
        // UI observes ShizukuBridge.hasPermission() on resume
    }

    /** 手机（smallestWidth < 600dp）还是平板。 */
    private fun isTablet(): Boolean =
        resources.configuration.smallestScreenWidthDp >= 600

    /**
     * 方向策略：
     *  - 平板：始终横屏（保持原有体验）；
     *  - 手机：默认竖屏（新手机版式），只有点了「启动游戏」后才切横屏进入游戏。
     *    这个「横屏主机状态」记在 prefs.phoneLandscapeHost，从原神返回后可以取消横屏回到竖屏。
     */
    private fun applyOrientation() {
        requestedOrientation = if (isTablet()) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else if (prefs.phoneLandscapeHost) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        WindowCompat.setDecorFitsSystemWindows(window, false)
        applyOrientation()
        WindowInsetsControllerCompat(window, window.decorView).apply {
            // 平板横屏保持沉浸（隐藏导航栏）；手机竖屏显示状态栏和手势条，避免内容顶到刘海
            if (isTablet()) {
                hide(WindowInsetsCompat.Type.navigationBars())
                systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            } else {
                show(WindowInsetsCompat.Type.systemBars())
            }
        }
        ShizukuBridge.init(applicationContext)
        Shizuku.addRequestPermissionResultListener(permissionListener)
        DiagnosticLog.append(applicationContext, "APP", "启动 MainActivity")
        ShizukuBridge.diagnostic()
        // 游玩时长统计改由无障碍事件驱动（GameWatchService）：不在游戏内就完全不计时、不弹通知。
        // 这里只在应用启动时挂上祈愿历史的静默监听（原先前台服务的职责）。
        GachaCapture.startLoop(applicationContext)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !prefs.notificationAsked &&
            prefs.trackingEnabled &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            prefs.notificationAsked = true
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 2001)
        }
        setContent {
            FufuTheme {
                // 全局自适应缩放：手机竖屏按 1.0 原尺寸（不再缩小），平板放大，详见 Theme.kt
                FufuAdaptiveRoot {
                    // 启动即自动检查更新（手机竖屏 / 横屏主机 / 平板都覆盖）
                    UpdateHost(prefs)
                    val landscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
                    when {
                        // 平板：原来的横屏左侧导航版式
                        isTablet() -> MainScreen(prefs = prefs, onRequestShizuku = ::requestShizuku)
                        // 手机竖屏：新的竖屏版式（底部液态玻璃导航栏）
                        !landscape -> PhoneMainScreen(prefs = prefs, onRequestShizuku = ::requestShizuku)
                        // 手机横屏：横屏主机模式（点启动后进入）
                        else -> PhoneLandscapeHost(prefs = prefs, onExit = {
                            prefs.phoneLandscapeHost = false
                            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                        })
                    }
                }
            }
        }
    }

    private fun requestShizuku() {
        if (ShizukuBridge.isAvailable()) {
            ShizukuBridge.requestPermission { }
        }
    }

    override fun onResume() {
        super.onResume()
        applyOrientation()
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
