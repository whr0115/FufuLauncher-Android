package com.fufu.launcher.data

import android.content.Context

class Preferences(context: Context) {
    private val sp = context.getSharedPreferences("fufu_launcher", Context.MODE_PRIVATE)

    var useOversea: Boolean
        get() = sp.getBoolean("use_oversea", false)
        set(value) = sp.edit().putBoolean("use_oversea", value).apply()

    var selectedGamePackage: String
        get() = GamePackages.normalize(sp.getString("game_package", GamePackages.GENSHIN))
        set(value) {
            if (GamePackages.isAllowed(value)) sp.edit().putString("game_package", value).apply()
        }

    var cookies: String
        get() = sp.getString("cookies", "") ?: ""
        set(value) = sp.edit().putString("cookies", value).apply()

    var stoken: String
        get() = sp.getString("stoken", "") ?: ""
        set(value) = sp.edit().putString("stoken", value).apply()

    var ltoken: String
        get() = sp.getString("ltoken", "") ?: ""
        set(value) = sp.edit().putString("ltoken", value).apply()

    var trackingEnabled: Boolean
        get() = sp.getBoolean("tracking_enabled", true)
        set(value) = sp.edit().putBoolean("tracking_enabled", value).apply()

    var notificationAsked: Boolean
        get() = sp.getBoolean("notif_asked", false)
        set(value) = sp.edit().putBoolean("notif_asked", value).apply()

    // 更新检查：上次检查时间、已提示过的启动器版本 / 原神版本（同一版本只弹一次）
    var lastUpdateCheckAt: Long
        get() = sp.getLong("last_update_check_at", 0L)
        set(value) = sp.edit().putLong("last_update_check_at", value).apply()

    var lastPromptedLauncherCode: Int
        get() = sp.getInt("last_prompted_launcher_code", 0)
        set(value) = sp.edit().putInt("last_prompted_launcher_code", value).apply()

    var lastPromptedGenshinVersion: String
        get() = sp.getString("last_prompted_genshin_version", "") ?: ""
        set(value) = sp.edit().putString("last_prompted_genshin_version", value).apply()

    var agreed: Boolean
        get() = sp.getBoolean("agreed", false)
        set(value) = sp.edit().putBoolean("agreed", value).apply()

    /** 首次启动是否已询问过「检测到 Root，是否自动安装 120 帧模块」。 */
    var rootModulePromptDone: Boolean
        get() = sp.getBoolean("root_module_prompt_done", false)
        set(value) = sp.edit().putBoolean("root_module_prompt_done", value).apply()

    /** 液态玻璃兼容模式：个别机型折射出现闪黑/灰边时开启，退回经典磨砂玻璃。 */
    var glassCompat: Boolean
        get() = sp.getBoolean("glass_compat", false)
        set(value) = sp.edit().putBoolean("glass_compat", value).apply()

    /** 首次启动组件自检页是否已完成（完成后才进入更新检查与 Root 检测）。 */
    var bootComponentsDone: Boolean
        get() = sp.getBoolean("boot_components_done", false)
        set(value) = sp.edit().putBoolean("boot_components_done", value).apply()
}
