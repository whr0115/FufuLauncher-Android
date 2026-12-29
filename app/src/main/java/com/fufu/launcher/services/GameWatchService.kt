/*
 * Play-time tracking watch: an AccessibilityService that only listens for window changes.
 * It reads nothing from the screen — it only needs to know whether the foreground app is
 * 《原神》 or 《云·原神》.
 *
 * Rules (per user request):
 *   1. Only count time while one of the two game packages is actually in the foreground.
 *   2. The tracking notification exists only while a segment is being counted.
 *   3. Turning the feature off (or leaving the game) cancels the notification immediately.
 */
package com.fufu.launcher.services

import android.accessibilityservice.AccessibilityService
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import com.fufu.launcher.MainActivity
import com.fufu.launcher.data.GamePackages
import com.fufu.launcher.data.PlayTimeStore
import com.fufu.launcher.data.Preferences

class GameWatchService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())
    private lateinit var prefs: Preferences
    private lateinit var store: PlayTimeStore

    /** Start time of the segment being counted; 0 means "not counting right now". */
    private var segmentStart = 0L
    private var segmentPkg: String? = null
    private var lastNotifyAt = 0L

    /** While counting, re-verify the foreground app every 5s and refresh the notification. */
    private val tick = object : Runnable {
        override fun run() {
            if (segmentStart == 0L) return
            if (!prefs.trackingEnabled) { finishSegment(); return }
            if (ShizukuBridge.hasPermission()) {
                val fg = ShizukuBridge.foregroundPackage()
                if (fg != null) {
                    if (GamePackages.isAllowed(fg)) beginSegment(fg)
                    else { finishSegment(); return }
                }
            }
            val now = System.currentTimeMillis()
            if (now - lastNotifyAt >= NOTIFY_REFRESH_MS) {
                lastNotifyAt = now
                refreshNotification()
            }
            handler.postDelayed(this, TICK_MS)
        }
    }

    /**
     * A non-game window may be a transient overlay (permission dialog, IME, system bar).
     * Re-check the real foreground via Shizuku before declaring the game left.
     */
    private val confirmExit = Runnable {
        if (segmentStart == 0L) return@Runnable
        if (ShizukuBridge.hasPermission()) {
            val fg = ShizukuBridge.foregroundPackage()
            if (fg != null && GamePackages.isAllowed(fg)) {
                beginSegment(fg)
                return@Runnable
            }
        }
        finishSegment()
    }

    override fun onCreate() {
        super.onCreate()
        prefs = Preferences(this)
        store = PlayTimeStore(this)
        ensureChannel()
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        GachaCapture.startLoop(this)
        DiagnosticLog.append(this, "TRACK", "无障碍监测已连接")
        // 服务是系统拉起的（进程可能刚被重建），状态文件由 store 自己读盘
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString().orEmpty()
        if (pkg.isEmpty()) return
        if (isTransientOverlay(pkg)) return

        if (GamePackages.isAllowed(pkg)) {
            handler.removeCallbacks(confirmExit)
            if (prefs.trackingEnabled) beginSegment(pkg)
        } else if (segmentStart != 0L) {
            handler.removeCallbacks(confirmExit)
            handler.postDelayed(confirmExit, EXIT_CONFIRM_MS)
        }
    }

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        finishSegment()
        instance = null
        DiagnosticLog.append(this, "TRACK", "无障碍监测断开")
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        finishSegment()
        if (instance === this) instance = null
        super.onDestroy()
    }

    /** Called when the user flips the tracking switch off — stop counting and drop the notification. */
    fun stopNow() {
        finishSegment()
    }

    private fun beginSegment(pkg: String) {
        if (segmentStart != 0L) {
            if (segmentPkg == pkg) return
            finishSegment()
        }
        segmentStart = System.currentTimeMillis()
        segmentPkg = pkg
        DiagnosticLog.append(this, "TRACK", "开始计时: $pkg")
        refreshNotification()
        handler.removeCallbacks(tick)
        handler.postDelayed(tick, TICK_MS)
    }

    private fun finishSegment() {
        val start = segmentStart
        val pkg = segmentPkg
        segmentStart = 0L
        segmentPkg = null
        handler.removeCallbacks(tick)
        handler.removeCallbacks(confirmExit)
        if (start != 0L && pkg != null) {
            val end = System.currentTimeMillis()
            if (end > start) {
                runCatching { store.addSegment(start, end, pkg) }
                DiagnosticLog.append(this, "TRACK", "结束计时: $pkg · ${(end - start) / 1000}s")
            }
        }
        cancelNotification()
    }

    private fun ensureChannel() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "游玩时长统计", NotificationManager.IMPORTANCE_LOW).apply {
                description = "只在《原神》/《云·原神》运行期间显示的计时通知"
                setShowBadge(false)
            }
        )
    }

    private fun canPostNotification(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun refreshNotification() {
        if (segmentStart == 0L) { cancelNotification(); return }
        if (!canPostNotification()) return
        val nm = getSystemService(NotificationManager::class.java)
        ensureChannel()
        val elapsed = ((System.currentTimeMillis() - segmentStart) / 1000).coerceAtLeast(0)
        val game = gameTitle(segmentPkg.orEmpty())
        val intent = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val pi = PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setContentTitle("正在统计《$game》游玩时长")
            .setContentText("已玩 ${formatHms(elapsed)}")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(pi)
            .build()
        runCatching { nm.notify(NOTIFICATION_ID, n) }
    }

    private fun cancelNotification() {
        runCatching {
            getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION_ID)
        }
    }

    companion object {
        const val NOTIFICATION_ID = 1001
        private const val CHANNEL_ID = "fufu_playtime"
        private const val TICK_MS = 5_000L
        private const val NOTIFY_REFRESH_MS = 15_000L
        private const val EXIT_CONFIRM_MS = 1_200L

        @Volatile
        private var instance: GameWatchService? = null

        fun componentName(context: Context): String =
            "${context.packageName}/${GameWatchService::class.java.name}"

        /** Whether the user has enabled this accessibility service in system settings. */
        fun isEnabled(context: Context): Boolean {
            val enabled = runCatching {
                Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            }.getOrNull().orEmpty()
            if (enabled.isBlank()) return false
            val expected = componentName(context)
            val short = "${context.packageName}/.services.GameWatchService"
            return enabled.split(':').any { it.equals(expected, true) || it.equals(short, true) }
        }

        /** Try to enable the service through the Shizuku shell; returns whether it took effect. */
        fun enableViaShell(context: Context): Boolean {
            if (!ShizukuBridge.hasPermission()) return false
            val cmp = componentName(context)
            val raw = ShizukuBridge.shell("settings get secure enabled_accessibility_services").trim()
            val list = if (raw.isBlank() || raw == "null") mutableListOf()
            else raw.split(':').filter { it.isNotBlank() && !it.startsWith(context.packageName + "/") }.toMutableList()
            if (list.none { it.equals(cmp, true) }) list.add(cmp)
            ShizukuBridge.shell("settings put secure enabled_accessibility_services '${list.joinToString(":")}'")
            ShizukuBridge.shell("settings put secure accessibility_enabled 1")
            val ok = isEnabled(context)
            DiagnosticLog.append(context, "TRACK", "shell 开启无障碍: ${if (ok) "成功" else "未生效"}")
            return ok
        }

        /** Stop counting immediately (feature switch turned off, or service no longer wanted). */
        fun stopNow() {
            instance?.stopNow()
        }

        private fun gameTitle(pkg: String): String = when (pkg) {
            GamePackages.GENSHIN -> "原神"
            GamePackages.CLOUD_GENSHIN -> "云·原神"
            else -> GamePackages.labelOf(pkg)
        }

        private fun formatHms(totalSeconds: Long): String {
            val h = totalSeconds / 3600
            val m = (totalSeconds % 3600) / 60
            val s = totalSeconds % 60
            return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
        }

        /** System overlays / IMEs that must not be treated as "left the game". */
        private fun isTransientOverlay(pkg: String): Boolean {
            if (pkg == "com.android.systemui" || pkg == "android") return true
            if (pkg == "com.android.permissioncontroller" || pkg == "com.lbe.security.miui") return true
            if (pkg == "com.miui.securitycenter" || pkg == "com.miui.guardprovider") return true
            val lower = pkg.lowercase()
            return lower.contains("inputmethod") || lower.contains(".input") || lower.endsWith(".ime")
        }
    }
}
