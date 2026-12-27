/*
 * Fixed launch target whitelist: only Genshin Impact CN main client and Cloud Genshin.
 */
package com.fufu.launcher.data

object GamePackages {
    const val GENSHIN = "com.miHoYo.Yuanshen"
    const val CLOUD_GENSHIN = "com.miHoYo.cloudgames.ys"

    data class Entry(val packageName: String, val label: String, val description: String)

    val all: List<Entry> = listOf(
        Entry(GENSHIN, "原神本体", "国服官服客户端"),
        Entry(CLOUD_GENSHIN, "云·原神", "官方云游戏客户端")
    )

    fun isAllowed(pkg: String): Boolean = pkg == GENSHIN || pkg == CLOUD_GENSHIN

    fun labelOf(pkg: String): String = all.firstOrNull { it.packageName == pkg }?.label ?: pkg

    fun normalize(pkg: String?): String = pkg?.takeIf(::isAllowed) ?: GENSHIN
}
