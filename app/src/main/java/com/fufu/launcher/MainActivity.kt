package com.fufu.launcher

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.fufu.launcher.data.Preferences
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
        Shizuku.addRequestPermissionResultListener(permissionListener)
        startForegroundService(Intent(this, PlayTimeService::class.java))
        setContent {
            FufuTheme(dark = prefs.darkTheme) {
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
