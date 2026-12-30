/*
 * Ported from FufuLauncher-Standalone (MIT License)
 * Copyright (c) 2025 Dev. CodeCubist
 * Copyright (c) FufuLauncher Dev Team. All rights reserved.
 * Android port: Kotlin translation of client/FufuLauncher/Constants/ApiEndpoints.cs
 */
package com.fufu.launcher.data

object ApiEndpoints {
    const val MihoyoBbsWebApi = "https://api-takumi.mihoyo.com"
    const val PassportApi = "https://passport-api.mihoyo.com"
    const val UserMihoyo = "https://user.mihoyo.com"

    const val BackgroundCnApi =
        "https://hyp-api.mihoyo.com/hyp/hyp-connect/api/getAllGameBasicInfo?launcher_id=jGHBHlcOq1&language=zh-cn&game_id=1Z8W5NHUQb"
    const val BackgroundOsApi =
        "https://sg-hyp-api.hoyoverse.com/hyp/hyp-connect/api/getAllGameBasicInfo?launcher_id=VYTpXlbWo8&game_id=gopR6Cufr3&language=zh-cn"
    const val ContentCnApi =
        "https://hyp-api.mihoyo.com/hyp/hyp-connect/api/getGameContent?launcher_id=jGHBHlcOq1&game_id=1Z8W5NHUQb&language=zh-cn"
    const val ContentOsApi =
        "https://sg-hyp-api.hoyoverse.com/hyp/hyp-connect/api/getGameContent?launcher_id=VYTpXlbWo8&game_id=gopR6Cufr3&language=zh-cn"

    const val GameAnnouncementListCnUrl =
        "https://hk4e-ann-api.mihoyo.com/common/hk4e_cn/announcement/api/getAnnList?game=hk4e&game_biz=hk4e_cn&lang=zh-cn&bundle_id=hk4e_cn&platform=pc&region=cn_gf01&level=55&uid=100000000"
    const val GameAnnouncementContentCnUrl =
        "https://hk4e-ann-api.mihoyo.com/common/hk4e_cn/announcement/api/getAnnContent?game=hk4e&game_biz=hk4e_cn&lang=zh-cn&bundle_id=hk4e_cn&platform=pc&region=cn_gf01&level=55&uid=100000000"
    const val GameAnnouncementListOsUrl =
        "https://sg-hk4e-api.hoyoverse.com/common/hk4e_global/announcement/api/getAnnList?game=hk4e&game_biz=hk4e_global&lang=zh-cn&bundle_id=hk4e_global&platform=pc&region=cn_gf01&level=55&uid=100000000"
    const val GameAnnouncementContentOsUrl =
        "https://sg-hk4e-api.hoyoverse.com/common/hk4e_global/announcement/api/getAnnContent?game=hk4e&game_biz=hk4e_global&lang=zh-cn&bundle_id=hk4e_global&platform=pc&region=cn_gf01&level=55&uid=100000000"

    // Passport QR login
    const val PassportCreateQrLoginUrl = "$PassportApi/account/ma-cn-passport/web/createQRLogin"
    const val PassportQueryQrLoginStatusUrl = "$PassportApi/account/ma-cn-passport/web/queryQRLoginStatus"
    const val PassportAppCreateQrLoginUrl = "$PassportApi/account/ma-cn-passport/app/createQRLogin"
    const val PassportAppQueryQrLoginStatusUrl = "$PassportApi/account/ma-cn-passport/app/queryQRLoginStatus"
    const val GetCookieAccountInfoBySTokenUrl = "$PassportApi/account/auth/api/getCookieAccountInfoBySToken"
    const val GetLTokenBySTokenUrl = "$PassportApi/account/auth/api/getLTokenBySToken"
    const val GetTokenByGameTokenUrl = "$MihoyoBbsWebApi/account/ma-cn-session/app/getTokenByGameToken"

    // Roles & checkin
    const val MihoyoBbsAccountInfoUrl = "$MihoyoBbsWebApi/binding/api/getUserGameRolesByCookie"
    const val MihoyoBbsUserGameRolesUrl = "$MihoyoBbsWebApi/binding/api/getUserGameRolesByCookie?game_biz=hk4e_cn"
    const val MihoyoBbsCheckinRewardsUrl = "$MihoyoBbsWebApi/event/luna/home"
    const val MihoyoBbsIsSignUrl = "$MihoyoBbsWebApi/event/luna/info"
    const val MihoyoBbsSignUrl = "$MihoyoBbsWebApi/event/luna/sign"
    /** 原神国服每日签到活动 id（luna 系列接口必填）。 */
    const val GenshinActId = "e202311201442471"
    const val BbsSignUrl = "https://bbs-api.miyoushe.com/apihub/app/api/signIn"
    const val BbsSignStatusUrl = "https://bbs-api.miyoushe.com/apihub/api/querySignInStatus?gids=2"
    const val OverseaSignHomePath = "/event/sol/home"
    const val OverseaSignInfoPath = "/event/sol/info"
    const val OverseaSignPostPath = "/event/sol/sign"

    // Daily note
    const val DailyNoteRecordApiBase = "https://api-takumi-record.mihoyo.com/game_record/app/genshin"
    const val DailyNotePath = "/api/dailyNote"
    const val DailyNoteWidgetPath = "/aapi/widget/v2?game_id=2"
    const val OverseaGameRecordApiBase = "https://sg-public-api.hoyolab.com/event/game_record/genshin/api"
    const val DailyNoteChallengePath = "/game_record/app/genshin/api/dailyNote"

    // Gacha log
    const val GenAuthKeyUrl = "$MihoyoBbsWebApi/binding/api/genAuthKey"
    const val GachaLogCnUrl = "https://public-operation-hk4e.mihoyo.com/gacha_info/api/getGachaLog"
    const val GachaLogOsUrl = "https://hk4e-api-os.hoyoverse.com/gacha_info/api/getGachaLog"
    const val DeviceFpUrl = "https://public-data-api.mihoyo.com/device-fp/api/getFp"

    // Public third-party feeds (kept from original ApiEndpoints.cs)
    const val RedeemCodesUrl = "https://cnb.cool/bettergi/genshin-redeem-code/-/git/raw/main/codes.json"
    const val RedeemCodesOsUrl = "https://hoyo-codes.seria.moe/codes?game=genshin"
    const val RoleAvgUrl = "https://api.lelaer.com/ys/getRoleAvg.php?star=all&lang=zh-Hans"
    const val WishHistoryUrl = "https://api.yshelper.com/ys/getWishHistory.php?lang=zh-Hans"
    const val PaimonTimelineUrl = "https://paimon.moe/timeline"
    const val UigfHomeUrl = "https://uigf.org/"
}
