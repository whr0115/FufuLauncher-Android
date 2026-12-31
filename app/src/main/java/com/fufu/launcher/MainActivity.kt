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
import com.fufu.launcher.ui.DisclosureScreen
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
        // 已同意过免责声明的老用户直接启动后台服务；首次启动要等公告页点「我同意」后才启动
        if (prefs.agreed) startAfterConsent()
        setContent {
            FufuTheme {
                FufuAdaptiveRoot {
                    var agreed by remember { mutableStateOf(prefs.agreed) }
                    if (!agreed) {
                        // 首次启动：先看完整免责声明，同意后才进行任何检测与授权
                        DisclosureScreen(
                            onAgree = {
                                prefs.agreed = true
                                agreed = true
                                startAfterConsent()
                            },
                            onExit = { finishAffinity() }
                        )
                    } else {
                        // 同意后：先组件自检 → 完成后再更新检查与 Root 120 帧模块引导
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
    }

    /** 同意免责声明后才启动：祈愿后台监听、ADB 诊断、通知权限申请。 */
    private fun startAfterConsent() {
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
