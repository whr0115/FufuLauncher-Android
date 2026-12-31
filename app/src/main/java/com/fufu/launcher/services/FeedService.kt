/*
 * Official public content feeds (no login required) and redeem codes.
 * Ported endpoint list from ApiEndpoints.cs.
 *
 * Verified response shapes (2026-12):
 * - getGameContent -> data.content.{banners[], posts[], social_media_list[]}
 *   banners[i].image.{url, link}, posts[i].{title, link, date, type}
 * - getAnnList -> data.list[] (type groups), each group.list[] holds {title, subtitle, banner, ...}
 * - codes.json -> [{title, content, time, codes: [String], valid}]
 */
package com.fufu.launcher.services

import com.fufu.launcher.data.ApiEndpoints
import com.fufu.launcher.data.FeedItem
import com.fufu.launcher.data.RedeemCodeEntry
import java.time.LocalDate
import java.time.format.DateTimeParseException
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
        val root = JSONObject(res.body?.string().orEmpty())
        val data = root.optJSONObject("data") ?: return@runCatching emptyList()
        // 真实层级：data.content，兼容直接放在 data 下的旧结构
        val content = data.optJSONObject("content") ?: data
        parseContent(content)
    }

    private fun parseContent(data: JSONObject): List<FeedItem> {
        val out = mutableListOf<FeedItem>()

        // 1) banners[]: image.url 为 Banner 图，image.link 为跳转地址
        val banners = data.optJSONArray("banners") ?: JSONArray()
        for (i in 0 until banners.length()) {
            val o = banners.optJSONObject(i) ?: continue
            val img = o.optJSONObject("image")
            val url = img?.optString("url", "") ?: o.optString("banner", o.optString("image", ""))
            val link = img?.optString("link", "") ?: o.optString("url", o.optString("link", ""))
            if (url.isBlank()) continue
            out.add(FeedItem(
                title = o.optString("title", ""),
                subtitle = o.optString("subtitle", ""),
                content = "",
                url = link,
                banner = url,
                isBanner = true
            ))
        }

        // 2) posts[]: 官方活动/资讯文章
        val posts = data.optJSONArray("posts") ?: JSONArray()
        for (i in 0 until posts.length()) {
            val o = posts.optJSONObject(i) ?: continue
            val title = o.optString("title", o.optString("name", ""))
            if (title.isBlank()) continue
            out.add(FeedItem(
                title = title,
                subtitle = o.optString("subtitle", o.optString("date", "")),
                content = "",
                url = o.optString("link", o.optString("url", "")),
                banner = o.optString("banner", o.optString("image", ""))
            ))
        }

        // 3) 兼容其它常见字段
        for (k in listOf("notices", "activities", "carousel", "news")) {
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
        val root = JSONObject(res.body?.string().orEmpty())
        val groups = root.optJSONObject("data")?.optJSONArray("list") ?: JSONArray()
        val out = mutableListOf<FeedItem>()
        for (g in 0 until groups.length()) {
            val group = groups.optJSONObject(g)
            val arr = if (group != null && group.has("list")) {
                // 真实结构：data.list[g].list[] 分组，type_label 为分组名
                group.optJSONArray("list") ?: JSONArray()
            } else groups
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val title = o.optString("title")
                if (title.isBlank()) continue
                val subtitle = listOfNotNull(
                    o.optString("tag_label", "").takeIf { it.isNotBlank() },
                    o.optString("subtitle", "").takeIf { it.isNotBlank() }
                ).joinToString(" · ")
                out.add(FeedItem(
                    title = title,
                    subtitle = subtitle,
                    content = o.optString("content"),
                    url = o.optString("url"),
                    banner = o.optString("banner", "")
                ))
            }
            // 若 data.list 本身是扁平公告数组，已处理完，不重复循环
            if (group == null || !group.has("list")) break
        }
        out
    }

    /** 过滤掉已过期的兑换码；codes.json 的 valid 为 yyyy-MM-dd 截止日期。 */
    fun fetchRedeemCodes(oversea: Boolean = false): Result<List<String>> =
        fetchRedeemCodeEntries(oversea).map { list -> list.map { it.code } }

    fun fetchRedeemCodeEntries(oversea: Boolean = false): Result<List<RedeemCodeEntry>> = runCatching {
        val url = if (oversea) ApiEndpoints.RedeemCodesOsUrl else ApiEndpoints.RedeemCodesUrl
        val req = Request.Builder().url(url).build()
        val res = client.newCall(req).execute()
        if (!res.isSuccessful) throw IllegalStateException("HTTP ${res.code}")
        val body = res.body?.string().orEmpty()
        val today = runCatching { LocalDate.now().toString() }.getOrDefault("")
        val out = mutableListOf<RedeemCodeEntry>()
        fun isExpired(valid: String): Boolean {
            val v = valid.trim()
            if (v.isBlank() || v.equals("true", true)) return false
            if (v.equals("false", true)) return true
            // 兼容 yyyy-MM-dd 与带时间的日期字符串
            val date = v.take(10)
            return if (today.isNotBlank() && date.matches(Regex("""\d{4}-\d{2}-\d{2}"""))) {
                date < today
            } else false
        }
        if (body.trimStart().startsWith("[")) {
            val arr = JSONArray(body)
            for (i in 0 until arr.length()) {
                val el = arr.opt(i)
                when (el) {
                    is JSONObject -> {
                        val valid = el.optString("valid", "")
                        if (isExpired(valid)) continue
                        val title = el.optString("title", "")
                        // 真实结构：每项的 codes 是字符串数组
                        val codesArr = el.optJSONArray("codes")
                        if (codesArr != null) {
                            for (j in 0 until codesArr.length()) {
                                val c = codesArr.optString(j)
                                if (c.isNotBlank()) out.add(RedeemCodeEntry(c, title, valid))
                            }
                        }
                        val single = el.optString("code", el.optString("redeem_code", ""))
                        if (single.isNotBlank()) out.add(RedeemCodeEntry(single, title, valid))
                    }
                    is String -> if (el.isNotBlank()) out.add(RedeemCodeEntry(el))
                }
            }
        } else {
            val obj = JSONObject(body)
            val arr = obj.optJSONArray("codes") ?: obj.optJSONArray("data") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val s = arr.optString(i)
                if (s.isNotBlank()) out.add(RedeemCodeEntry(s))
            }
        }
        out.distinctBy { it.code }
    }
}
