/*
 * Foreground service that verifies the game's foreground state via Shizuku
 * and records only provable UTC intervals (same principle as original Windows version).
 */
package com.fufu.launcher.services

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import com.fufu.launcher.data.Preferences
import com.fufu.launcher.data.PlayTimeStore

class PlayTimeService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var prefs: Preferences
    private lateinit var store: PlayTimeStore
    private var lastPkg: String? = null
    private var segmentStart: Long = 0L

    private val tick = object : Runnable {
        override fun run() {
            val target = prefs.selectedGamePackage
            val current = if (prefs.trackingEnabled && ShizukuBridge.hasPermission()) {
                ShizukuBridge.foregroundPackage()
            } else null
            val matches = current == target

            if (matches && lastPkg != target) {
                segmentStart = System.currentTimeMillis()
                lastPkg = target
            } else if (!matches && lastPkg == target) {
                store.addSegment(segmentStart, System.currentTimeMillis(), target)
                lastPkg = null
            }
            handler.postDelayed(this, 5_000L)
        }
    }

    override fun onCreate() {
        super.onCreate()
        prefs = Preferences(this)
        store = PlayTimeStore(this)
        val channelId = "fufu_playtime"
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(channelId, "游玩时长统计", NotificationManager.IMPORTANCE_LOW)
        )
        startForeground(1001, Notification.Builder(this, channelId)
            .setContentTitle("芙芙启动器")
            .setContentText("正在统计游戏时长")
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .build())
        handler.post(tick)
        GachaCapture.startLoop(this)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        GachaCapture.stopLoop()
        if (lastPkg != null) store.addSegment(segmentStart, System.currentTimeMillis(), lastPkg!!)
        handler.removeCallbacks(tick)
        super.onDestroy()
    }
}
