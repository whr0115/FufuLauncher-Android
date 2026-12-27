/*
 * Ported from FufuLauncher-Standalone (MIT License)
 * Services/Account, Services/Checkin, Services/MiHoYo/DailyNote
 */
package com.fufu.launcher.services

import com.fufu.launcher.data.ApiEndpoints
import com.fufu.launcher.data.BbsSigner
import com.fufu.launcher.data.DailyNoteInfo
import com.fufu.launcher.data.GameRole
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class AccountServices(private val client: OkHttpClient = OkHttpClient.Builder()
    .callTimeout(15, TimeUnit.SECONDS).build()) {

    private fun get(url: String, cookies: String, salt: String = BbsSigner.SALT_CN_X4,
                    referer: String = "https://webstatic.mihoyo.com/"): Result<JSONObject> = runCatching {
        val req = BbsSigner.build(url, cookies = cookies, salt = salt, referer = referer)
        val res = client.newCall(req).execute()
        if (!res.isSuccessful) throw IllegalStateException("HTTP ${res.code}")
        val body = res.body?.string().orEmpty()
        val json = JSONObject(body)
        if (json.optInt("retcode", 0) != 0) {
            throw IllegalStateException("接口返回 ${json.optInt("retcode")}: ${json.optString("message")}")
        }
        json
    }

    private fun post(url: String, cookies: String, body: String,
                     salt: String = BbsSigner.SALT_CN_X4): Result<JSONObject> = runCatching {
        val req = BbsSigner.build(url, cookies = cookies, body = body, salt = salt)
        val res = client.newCall(req).execute()
        if (!res.isSuccessful) throw IllegalStateException("HTTP ${res.code}")
        val json = JSONObject(res.body?.string().orEmpty())
        if (json.optInt("retcode", 0) != 0) {
            throw IllegalStateException("接口返回 ${json.optInt("retcode")}: ${json.optString("message")}")
        }
        json
    }

    fun fetchRoles(cookies: String): Result<List<GameRole>> = runCatching {
        val root = get(ApiEndpoints.MihoyoBbsUserGameRolesUrl, cookies).getOrThrow()
        val list = root.optJSONObject("data")?.optJSONArray("list") ?: return@runCatching emptyList()
        (0 until list.length()).mapNotNull { i ->
            val o = list.optJSONObject(i) ?: return@mapNotNull null
            GameRole(
                uid = o.optString("game_uid", o.optString("uid")),
                nickname = o.optString("nickname"),
                region = o.optString("region"),
                gameBiz = o.optString("game_biz", "hk4e_cn"),
                level = o.optInt("level")
            )
        }
    }

    /** Community sign-in (miyoushe /apihub/app/api/signIn). */
    fun communityCheckin(cookies: String): Result<String> = runCatching {
        val status = get(ApiEndpoints.BbsSignStatusUrl, cookies,
            referer = "https://www.miyoushe.com/ys/home/26").getOrThrow()
        val isSigned = status.optJSONObject("data")?.optBoolean("is_sign", false) == true
        if (isSigned) return@runCatching "今日已签到"
        post(ApiEndpoints.BbsSignUrl, cookies, """{"gids":2}""").getOrThrow()
        "社区签到成功"
    }

    /** Genshin game sign-in (/event/luna/sign). */
    fun gameCheckin(cookies: String): Result<String> = runCatching {
        val home = get(ApiEndpoints.MihoyoBbsCheckinRewardsUrl, cookies).getOrThrow()
        val data = home.optJSONObject("data") ?: throw IllegalStateException("签到活动未开放")
        val actId = data.optString("act_id", "e202102251931481")
        val info = get("${ApiEndpoints.MihoyoBbsIsSignUrl}?lang=zh-cn&act_id=$actId", cookies).getOrThrow()
        if (info.optJSONObject("data")?.optBoolean("is_sign") == true) return@runCatching "游戏今日已签到"
        val body = JSONObject().put("act_id", actId).put("region", "cn_gf01").put("uid", "").toString()
        post(ApiEndpoints.MihoyoBbsSignUrl, cookies, body).getOrThrow()
        "游戏签到成功"
    }

    /** Daily note (resin / commissions / expeditions). */
    fun dailyNote(cookies: String, uid: String, region: String): Result<DailyNoteInfo> = runCatching {
        val url = "${ApiEndpoints.DailyNoteRecordApiBase}${ApiEndpoints.DailyNotePath}" +
            "?role_id=$uid&server=$region"
        val root = get(url, cookies, salt = BbsSigner.SALT_CN_X4,
            referer = "https://webstatic.mihoyo.com/app/community-game-records/").getOrThrow()
        val d = root.optJSONObject("data") ?: throw IllegalStateException("便笺数据为空")
        DailyNoteInfo(
            resin = d.optInt("current_resin"),
            dailyTaskNum = d.optInt("completed_task_count"),
            dailyTaskMax = d.optInt("total_task_count", 4),
            homeCoin = d.optInt("current_home_coin"),
            expeditionNum = d.optJSONArray("expeditions")?.length() ?: 0,
            transformerReady = d.optJSONObject("transformer")?.optBoolean("obtained", false) == true &&
                d.optJSONObject("transformer")?.optInt("recovery_time", 0) == 0
        )
    }
}
