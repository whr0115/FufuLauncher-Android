package com.fufu.launcher

import android.Manifest
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.fufu.launcher.data.Preferences
import com.fufu.launcher.services.DiagnosticLog
import com.fufu.launcher.services.GachaCapture
import com.fufu.launcher.services.ShizukuBridge
import com.fufu.launcher.ui.BootComponentsHost
import com.fufu.launcher.ui.FufuAdaptiveRoot
import com.fufu.launcher.ui.FufuTheme
import com.fufu.launcher.ui.MainScreen
import com.fufu.launcher.ui.RootModuleHost
import com.fufu.launcher.ui.UpdateHost
import rikka.shizuku.Shizuku

class MainActivity : ComponentActivity() {
    private val prefs by lazy { Preferences(this) }
    private var autoPermissionRequested = false
    private val permissionListener = Shizuku.OnRequestPermissionResultListener { _, _ ->
        // UI observes ShizukuBridge.hasPermission() on resume
    }

    /** 全横屏：手机与平板一律横屏显示，不再提供竖屏布局。 */
    private fun applyOrientation() {
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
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
                    // 首次启动：先组件自检 → 完成后再更新检查与 Root 120 帧模块引导
                    var bootDone by remember { mutableStateOf(prefs.bootComponentsDone) }
                    BootComponentsHost(prefs, onRequestShizuku = ::requestShizuku) { bootDone = true }
                    if (bootDone) {
                        UpdateHost(prefs)
                        RootModuleHost(prefs)
                    }
                    MainScreen(prefs = prefs, onRequestShizuku = ::requestShizuku)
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
