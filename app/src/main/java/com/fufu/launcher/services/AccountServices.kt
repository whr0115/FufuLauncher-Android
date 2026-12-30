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
                    referer: String = "https://webstatic.mihoyo.com/",
                    extraHeaders: Map<String, String> = emptyMap()): Result<JSONObject> = runCatching {
        val req = BbsSigner.build(url, cookies = cookies, salt = salt, referer = referer,
            extraHeaders = extraHeaders)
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
                     salt: String = BbsSigner.SALT_CN_X4,
                     extraHeaders: Map<String, String> = emptyMap()): Result<JSONObject> = runCatching {
        val req = BbsSigner.build(url, cookies = cookies, body = body, salt = salt,
            extraHeaders = extraHeaders)
        val res = client.newCall(req).execute()
        if (!res.isSuccessful) throw IllegalStateException("HTTP ${res.code}")
        val json = JSONObject(res.body?.string().orEmpty())
        if (json.optInt("retcode", 0) != 0) {
            throw IllegalStateException("接口返回 ${json.optInt("retcode")}: ${json.optString("message")}")
        }
        json
    }

    /** 米游社社区接口（bbs-api.miyoushe.com）：必须走 DS2 + SALT_CN_X6，否则 -10001 invalid request。 */
    private val bbsHeaders = mapOf("X-Requested-With" to "com.mihoyo.hyperion")

    private fun bbsGet(url: String, cookies: String): Result<JSONObject> = runCatching {
        val req = BbsSigner.build(url, cookies = cookies, salt = BbsSigner.SALT_CN_X6,
            referer = "https://app.mihoyo.com", extraHeaders = bbsHeaders, useDs2 = true)
        val res = client.newCall(req).execute()
        if (!res.isSuccessful) throw IllegalStateException("HTTP ${res.code}")
        val json = JSONObject(res.body?.string().orEmpty())
        if (json.optInt("retcode", 0) != 0) {
            throw IllegalStateException("接口返回 ${json.optInt("retcode")}: ${json.optString("message")}")
        }
        json
    }

    private fun bbsPost(url: String, cookies: String, body: String): Result<JSONObject> = runCatching {
        val req = BbsSigner.build(url, cookies = cookies, body = body, salt = BbsSigner.SALT_CN_X6,
            referer = "https://app.mihoyo.com", extraHeaders = bbsHeaders, useDs2 = true)
        val res = client.newCall(req).execute()
        if (!res.isSuccessful) throw IllegalStateException("HTTP ${res.code}")
        val json = JSONObject(res.body?.string().orEmpty())
        val rc = json.optInt("retcode", 0)
        if (rc != 0 && rc != -5003) {
            throw IllegalStateException("接口返回 $rc: ${json.optString("message")}")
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
        val status = bbsGet(ApiEndpoints.BbsSignStatusUrl, cookies)
        val isSigned = status.getOrNull()?.optJSONObject("data")?.optBoolean("is_sign", false) == true
        if (isSigned) return@runCatching "今日已签到"
        val r = bbsPost(ApiEndpoints.BbsSignUrl, cookies, """{"gids":2}""")
        r.fold(
            { "社区签到成功" },
            { e ->
                val msg = e.message.orEmpty()
                if (msg.contains("已签到") || msg.contains("-5003")) "今日已签到"
                else throw e
            }
        )
    }

    /**
     * Genshin game sign-in (/event/luna/sign).
     * 注意：luna 系列接口必须带 act_id + lang 查询参数与 x-rpc-signgame 头，
     * 请求体必须带真实 uid，否则返回 -400005 参数错误 / -500001。
     */
    fun gameCheckin(cookies: String, uid: String = "", region: String = "cn_gf01"): Result<String> = runCatching {
        var targetUid = uid
        var targetRegion = region.ifBlank { "cn_gf01" }
        if (targetUid.isBlank()) {
            val roles = fetchRoles(cookies).getOrThrow()
            val r = roles.firstOrNull { it.gameBiz.contains("hk4e_cn") } ?: roles.firstOrNull()
                ?: throw IllegalStateException("未获取到原神角色，请先在米游社绑定角色")
            targetUid = r.uid
            targetRegion = r.region.ifBlank { "cn_gf01" }
        }
        val actId = ApiEndpoints.GenshinActId
        val query = "act_id=$actId&lang=zh-cn"
        val signGame = mapOf("x-rpc-signgame" to "hk4e")

        // 活动信息（失败不影响签到，仅用于预热）
        runCatching { get("${ApiEndpoints.MihoyoBbsCheckinRewardsUrl}?$query", cookies,
            extraHeaders = signGame) }

        val info = get(
            "${ApiEndpoints.MihoyoBbsIsSignUrl}?act_id=$actId&lang=zh-cn&region=$targetRegion&uid=$targetUid",
            cookies, extraHeaders = signGame
        ).getOrThrow()
        if (info.optJSONObject("data")?.optBoolean("is_sign") == true) return@runCatching "游戏今日已签到"

        val body = JSONObject()
            .put("act_id", actId)
            .put("region", targetRegion)
            .put("uid", targetUid)
            .toString()
        post("${ApiEndpoints.MihoyoBbsSignUrl}?$query", cookies, body, extraHeaders = signGame)
            .fold(
                { "游戏签到成功" },
                { e ->
                    val msg = e.message.orEmpty()
                    if (msg.contains("已签到") || msg.contains("-5003")) "游戏今日已签到"
                    else throw e
                }
            )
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
