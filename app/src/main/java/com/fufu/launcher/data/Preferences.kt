package com.fufu.launcher.data

import android.content.Context

class Preferences(context: Context) {
    private val sp = context.getSharedPreferences("fufu_launcher", Context.MODE_PRIVATE)

    var serverBaseUrl: String
        get() = sp.getString("server_base_url", "http://127.0.0.1:8765") ?: "http://127.0.0.1:8765"
        set(value) = sp.edit().putString("server_base_url", value).apply()

    var useOversea: Boolean
        get() = sp.getBoolean("use_oversea", false)
        set(value) = sp.edit().putBoolean("use_oversea", value).apply()

    var darkTheme: Boolean
        get() = sp.getBoolean("dark_theme", true)
        set(value) = sp.edit().putBoolean("dark_theme", value).apply()

    var selectedGamePackage: String
        get() = sp.getString("game_package", "com.mihoyo.hyperion") ?: "com.mihoyo.hyperion"
        set(value) = sp.edit().putString("game_package", value).apply()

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

    var agreed: Boolean
        get() = sp.getBoolean("agreed", false)
        set(value) = sp.edit().putBoolean("agreed", value).apply()
}
