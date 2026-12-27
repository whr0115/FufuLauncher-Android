package com.fufu.launcher

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.fufu.launcher.data.Preferences
import com.fufu.launcher.services.DiagnosticLog
import com.fufu.launcher.services.PlayTimeService
import com.fufu.launcher.services.ShizukuBridge
import com.fufu.launcher.ui.MainScreen
import com.fufu.launcher.ui.FufuTheme
import rikka.shizuku.Shizuku

class MainActivity : ComponentActivity() {
    private val prefs by lazy { Preferences(this) }
    private val permissionListener = Shizuku.OnRequestPermissionResultListener { _, _ ->
        // UI observes ShizukuBridge.hasPermission() on resume
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        ShizukuBridge.init(applicationContext)
        Shizuku.addRequestPermissionResultListener(permissionListener)
        DiagnosticLog.append(applicationContext, "APP", "启动 MainActivity")
        ShizukuBridge.diagnostic()
        startForegroundService(Intent(this, PlayTimeService::class.java))
        setContent {
            FufuTheme {
                MainScreen(prefs = prefs, onRequestShizuku = {
                    if (ShizukuBridge.isAvailable()) {
                        ShizukuBridge.requestPermission { }
                    }
                })
            }
        }
    }

    override fun onDestroy() {
        Shizuku.removeRequestPermissionResultListener(permissionListener)
        super.onDestroy()
    }
}
