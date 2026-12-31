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
import com.fufu.launcher.data.Preferences
import com.fufu.launcher.services.DiagnosticLog
import com.fufu.launcher.services.GachaCapture
import com.fufu.launcher.services.ShizukuBridge
import com.fufu.launcher.ui.FufuAdaptiveRoot
import com.fufu.launcher.ui.FufuTheme
import com.fufu.launcher.ui.MainScreen
import com.fufu.launcher.ui.PhoneMainScreen
import com.fufu.launcher.ui.RootModuleHost
import com.fufu.launcher.ui.UpdateHost
import rikka.shizuku.Shizuku

class MainActivity : ComponentActivity() {
    private val prefs by lazy { Preferences(this) }
    private var autoPermissionRequested = false
    private val permissionListener = Shizuku.OnRequestPermissionResultListener { _, _ ->
        // UI observes ShizukuBridge.hasPermission() on resume
    }

    /** 方向完全跟随设备物理方向：手机/平板横着拿就横屏，竖着拿就竖屏。 */
    private fun applyOrientation() {
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        WindowCompat.setDecorFitsSystemWindows(window, false)
        applyOrientation()
        WindowInsetsControllerCompat(window, window.decorView).apply {
            show(WindowInsetsCompat.Type.systemBars())
        }
        ShizukuBridge.init(applicationContext)
        Shizuku.addRequestPermissionResultListener(permissionListener)
        DiagnosticLog.append(applicationContext, "APP", "启动 MainActivity")
        ShizukuBridge.diagnostic()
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
                FufuAdaptiveRoot {
                    // 启动自检：更新检查 + 首次启动 Root 120 帧模块引导
                    UpdateHost(prefs)
                    RootModuleHost(prefs)
                    val portrait = resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT
                    if (portrait) {
                        PhoneMainScreen(prefs = prefs, onRequestShizuku = ::requestShizuku)
                    } else {
                        MainScreen(prefs = prefs, onRequestShizuku = ::requestShizuku)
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
