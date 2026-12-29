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

    var agreed: Boolean
        get() = sp.getBoolean("agreed", false)
        set(value) = sp.edit().putBoolean("agreed", value).apply()
}
