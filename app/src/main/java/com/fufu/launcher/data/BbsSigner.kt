/*
 * Ported from FufuLauncher-Standalone (MIT License)
 * DynamicSecretProvider.cs / HeaderSalts.cs / BbsRequestBuilder.cs
 */
package com.fufu.launcher.data

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.security.MessageDigest
import kotlin.random.Random

object BbsSigner {
    const val SALT_CN_X4 = "xV8v4Qu54lUKrEYFZkJhB8cuOh9Asafs"
    const val SALT_CN_X6 = "t0qEgfub6cvueAPgR5m9aQWWVciEer7v"
    const val SALT_WEB = "G1ktdwFL4IyGkHuuWSmz0wUe9Db9scyK"

    const val UA_BBS =
        "Mozilla/5.0 (Linux; Android 12; Unspecified Device) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Version/4.0 Chrome/103.0.5060.129 Mobile Safari/537.36 miHoYoBBS/2.93.1"
    const val UA_OKHTTP = "okhttp/4.9.3"

    private val chars = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789"

    /** 旧式签名 DS1：t,r,md5(t&r&query&body&salt)，用于 luna 游戏签到 / 便笺等接口。 */
    fun ds(query: String = "", body: String = "", salt: String = SALT_CN_X4): String {
        val t = System.currentTimeMillis() / 1000
        val r = buildString { repeat(6) { append(chars[Random.nextInt(chars.length)]) } }
        val md5 = md5("$t&$r&$query&$body&$salt")
        return "$t,$r,$md5"
    }

    /**
     * 新版签名 DS2：t,r,md5(salt&t&r&b=body&q=query)。
     * 米游社社区接口（bbs-api.miyoushe.com/apihub/...）必用，salt 用 SALT_CN_X6，
     * 否则服务端直接返回 -10001 invalid request。
     * body 必须与实际发送的字符串完全一致；query 必须按 key 升序拼接。
     */
    fun ds2(query: String = "", body: String = "", salt: String = SALT_CN_X6): String {
        val t = System.currentTimeMillis() / 1000
        val r = buildString { repeat(6) { append(chars[Random.nextInt(chars.length)]) } }
        val md5 = md5("salt=$salt&t=$t&r=$r&b=$body&q=$query")
        return "$t,$r,$md5"
    }

    fun md5(input: String): String {
        val bytes = MessageDigest.getInstance("MD5").digest(input.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun sortedQuery(url: String): String {
        val q = url.substringAfter('?', "").substringBefore('#')
        if (q.isBlank()) return ""
        return q.split('&')
            .filter { it.isNotBlank() }
            .sortedBy { it.substringBefore('=') }
            .joinToString("&")
    }

    fun build(
        url: String,
        cookies: String = "",
        body: String = "",
        salt: String = SALT_CN_X4,
        userAgent: String = UA_BBS,
        referer: String = "https://webstatic.mihoyo.com/",
        extraHeaders: Map<String, String> = emptyMap(),
        useDs2: Boolean = false,
    ): Request {
        val query = sortedQuery(url)
        val dsValue = if (useDs2) ds2(query, body, salt) else ds(query, body, salt)
        val builder = Request.Builder().url(url)
            .header("DS", dsValue)
            .header("User-Agent", userAgent)
            .header("Referer", referer)
            .header("x-rpc-app_version", "2.93.1")
            .header("x-rpc-client_type", "2")
            .header("x-rpc-language", "zh-cn")
        if (cookies.isNotBlank()) builder.header("Cookie", cookies)
        extraHeaders.forEach { (k, v) -> builder.header(k, v) }
        if (body.isNotBlank()) {
            builder.post(body.toRequestBody("application/json; charset=utf-8".toMediaType()))
        }
        return builder.build()
    }
}
