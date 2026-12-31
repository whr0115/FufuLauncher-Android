package com.fufu.launcher.data

data class GameRole(
    val uid: String = "",
    val nickname: String = "",
    val region: String = "",
    val gameBiz: String = "hk4e_cn",
    val level: Int = 0,
)

data class DailyNoteInfo(
    val resin: Int = 0,
    val resinMax: Int = 200,
    val dailyTaskNum: Int = 0,
    val dailyTaskMax: Int = 4,
    val homeCoin: Int = 0,
    val expeditionNum: Int = 0,
    val transformerReady: Boolean = false,
)

data class GachaLogItem(
    val uid: String,
    val gachaType: String,
    val itemId: String,
    val count: Int,
    val time: String,
    val name: String = "",
    val rarity: Int = 0,
    /** 记录唯一 id（官方 getGachaLog 与 UIGF 都有）。旧数据可能为空。 */
    val id: String = "",
)

data class FeedItem(
    val title: String,
    val subtitle: String = "",
    val content: String = "",
    val url: String = "",
    val banner: String = "",
    val isBanner: Boolean = false,
)

data class RedeemCodeEntry(
    val code: String,
    val title: String = "",
    val valid: String = "",
)

data class InstalledGame(
    val packageName: String,
    val label: String,
    val isGenshin: Boolean,
)
