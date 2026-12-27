/*
 * Official public content feeds (no login required) and redeem codes.
 * Ported endpoint list from ApiEndpoints.cs.
 */
package com.fufu.launcher.services

import com.fufu.launcher.data.ApiEndpoints
import com.fufu.launcher.data.FeedItem
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class FeedService(private val client: OkHttpClient = OkHttpClient.Builder()
    .callTimeout(12, TimeUnit.SECONDS).build()) {

    fun fetchGameContent(oversea: Boolean = false): Result<List<FeedItem>> = runCatching {
        val url = if (oversea) ApiEndpoints.ContentOsApi else ApiEndpoints.ContentCnApi
        val req = Request.Builder().url(url).header("User-Agent", "okhttp/4.12.0").build()
        val res = client.newCall(req).execute()
        if (!res.isSuccessful) throw IllegalStateException("HTTP ${res.code}")
        val data = JSONObject(res.body?.string().orEmpty()).optJSONObject("data")
            ?: return@runCatching emptyList()
        parseContent(data)
    }

    private fun parseContent(data: JSONObject): List<FeedItem> {
        val out = mutableListOf<FeedItem>()
        val keys = listOf("banners", "posts", "notices", "activities", "carousel", "news")
        for (k in keys) {
            val arr = data.optJSONArray(k) ?: continue
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val title = o.optString("title", o.optString("name", ""))
                if (title.isBlank()) continue
                out.add(FeedItem(
                    title = title,
                    subtitle = o.optString("subtitle", o.optString("desc", "")),
                    content = o.optString("content", ""),
                    url = o.optString("url", o.optString("link", "")),
                    banner = o.optString("banner", o.optString("image", o.optString("img", "")))
                ))
            }
        }
        if (out.isEmpty()) {
            // hyp-connect content structure: data.content_list / data.article_list
            val nested = data.optJSONObject("content_list") ?: data.optJSONObject("article_list")
            if (nested != null) {
                for (key in nested.keys()) {
                    val arr = nested.optJSONArray(key) ?: continue
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        out.add(FeedItem(
                            title = o.optString("title", o.optString("name", "")),
                            subtitle = o.optString("sub_title", ""),
                            url = o.optString("url", ""),
                            banner = o.optString("img", o.optString("banner", ""))
                        ))
                    }
                }
            }
        }
        return out
    }

    fun fetchAnnouncements(oversea: Boolean = false): Result<List<FeedItem>> = runCatching {
        val url = if (oversea) ApiEndpoints.GameAnnouncementListOsUrl else ApiEndpoints.GameAnnouncementListCnUrl
        val req = Request.Builder().url(url).build()
        val res = client.newCall(req).execute()
        if (!res.isSuccessful) throw IllegalStateException("HTTP ${res.code}")
        val arr = JSONObject(res.body?.string().orEmpty()).optJSONObject("data")?.optJSONArray("list")
            ?: JSONArray()
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            FeedItem(
                title = o.optString("title"),
                subtitle = o.optString("subtitle"),
                content = o.optString("content"),
                url = o.optString("url")
            )
        }.filter { it.title.isNotBlank() }
    }

    fun fetchRedeemCodes(oversea: Boolean = false): Result<List<String>> = runCatching {
        val url = if (oversea) ApiEndpoints.RedeemCodesOsUrl else ApiEndpoints.RedeemCodesUrl
        val req = Request.Builder().url(url).build()
        val res = client.newCall(req).execute()
        if (!res.isSuccessful) throw IllegalStateException("HTTP ${res.code}")
        val body = res.body?.string().orEmpty()
        val out = mutableListOf<String>()
        if (body.trimStart().startsWith("[")) {
            val arr = JSONArray(body)
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val code = o.optString("code", o.optString("redeem_code", ""))
                if (code.isNotBlank()) out.add(code)
            }
        } else {
            val obj = JSONObject(body)
            val arr = obj.optJSONArray("codes") ?: obj.optJSONArray("data") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val s = arr.optString(i)
                if (s.isNotBlank()) out.add(s)
            }
        }
        out
    }
}
