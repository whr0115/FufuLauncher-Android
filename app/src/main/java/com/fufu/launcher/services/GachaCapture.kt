/*
 * Silent wish-history capture via ADB logcat.
 * When the user opens the in-game wish history, the game itself prints a short-lived
 * read-only authkey URL into logcat. This listener picks up that URL, pages through
 * the official getGachaLog endpoint, deduplicates and stores records locally.
 * No UI prompt, no notification, no game file access or injection.
 */
package com.fufu.launcher.services

import android.content.Context
import com.fufu.launcher.data.GachaLogItem
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

object GachaCapture {
    private const val ENDPOINT = "https://public-operation-hk4e.mihoyo.com/gacha_info/api/getGachaLog"
    private const val POOLS = "100,200,301,302,400,500"
    private val LINK_RE = Regex("""https://[^\s"'<>\[\]]+authkey=[^\s"'<>\[\]]+""")

    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    @Volatile
    private var running = false
    private var worker: Thread? = null
    private var succeededAuthkey = ""
    private var lastAttemptLink = ""
    private var lastFailedAt = 0L
    @Volatile
    private var loggedNoAuth = false

    fun startLoop(context: Context) {
        if (running) return
        running = true
        val app = context.applicationContext
        DiagnosticLog.append(app, "GACHA", "已启动祈愿历史静默监听")
        worker = Thread({
            while (running) {
                runCatching { once(app) }
                    .onFailure {
                        DiagnosticLog.append(app, "GACHA", "静默同步异常: ${it.javaClass.simpleName} ${it.message}")
                    }
                Thread.sleep(5_000L)
            }
        }, "fufu-gacha-capture").apply {
            isDaemon = true
            start()
        }
    }

    fun stopLoop() {
        running = false
        worker?.interrupt()
        worker = null
    }

    /** Binder 掉线时调用：下次轮询会记录一次「静默同步暂停」，方便从诊断日志看到掉线时间。 */
    fun markDisconnected(@Suppress("UNUSED_PARAMETER") context: Context) {
        loggedNoAuth = false
    }

    private fun once(context: Context) {
        if (!ShizukuBridge.hasPermission()) {
            // Shizuku 掉线（打开原神后被系统清理等）时明确记一笔，便于排查「接不住」
            if (!loggedNoAuth) {
                loggedNoAuth = true
                DiagnosticLog.append(context, "GACHA", "静默同步暂停：Shizuku 未授权或连接已断开")
            }
            return
        }
        loggedNoAuth = false
        val log = ShizukuBridge.shell("logcat -d -m 400 -e authkey=")
            .ifBlank { ShizukuBridge.shell("logcat -d -m 80 -e OnGetWebViewPageFinish") }
        val link = findLink(log) ?: return
        val authkey = queryParam(link, "authkey")
        if (authkey.isBlank()) return
        if (authkey == succeededAuthkey) return
        if (link == lastAttemptLink && System.currentTimeMillis() - lastFailedAt < 60_000L) return
        lastAttemptLink = link

        val gameBiz = queryParam(link, "game_biz")
        if (!gameBiz.startsWith("hk4e")) {
            DiagnosticLog.append(context, "GACHA", "忽略非原神日志链接（game_biz=${gameBiz.ifBlank { "未知" }}）")
            lastFailedAt = System.currentTimeMillis()
            return
        }

        val items = fetchAll(link, gameBiz, authkey)
        if (items.isEmpty()) {
            lastFailedAt = System.currentTimeMillis()
            return
        }
        val merged = GachaService.merge(GachaService.load(context), items)
        GachaService.save(context, merged)
        succeededAuthkey = authkey
        DiagnosticLog.append(context, "GACHA", "静默同步完成：$gameBiz · 共 ${merged.size} 条（已去重）")
    }

    internal fun findLink(log: String): String? {
        if (log.isBlank()) return null
        var best: String? = null
        for (m in LINK_RE.findAll(log)) {
            val s = m.value.trimEnd(')', ',', '.', ';', ']', '}')
            if (best == null || s.length > best!!.length) best = s
        }
        return best
    }

    private fun queryParam(url: String, key: String): String {
        val clean = url.replace("\\u0026", "&")
        return Regex("""[?&]${Regex.escape(key)}=([^&#\s]*)""").find(clean)?.groupValues?.get(1).orEmpty()
    }

    private fun fetchAll(link: String, gameBiz: String, authkey: String): List<GachaLogItem> {
        val authkeyVer = queryParam(link, "authkey_ver").ifBlank { "1" }
        val signType = queryParam(link, "sign_type").ifBlank { "2" }
        val lang = queryParam(link, "lang").ifBlank { "zh-cn" }
        val region = queryParam(link, "region").ifBlank { "cn_gf01" }
        val out = mutableListOf<GachaLogItem>()
        val seen = HashSet<String>()
        var uid = ""

        for (type in POOLS.split(',')) {
            var endId = "0"
            for (page in 1..250) {
                val url = "$ENDPOINT?authkey=$authkey&authkey_ver=$authkeyVer&sign_type=$signType" +
                    "&lang=$lang&game_biz=$gameBiz&region=$region" +
                    "&gacha_type=$type&page=$page&size=20&end_id=$endId"
                val body = http(newGet(url)) ?: return emptyList()
                val root = runCatching { JSONObject(body) }.getOrNull() ?: return emptyList()
                val ret = root.optInt("retcode", -999)
                if (ret != 0) return emptyList()
                val list = root.optJSONObject("data")?.optJSONArray("list") ?: break
                if (list.length() == 0) break
                var lastId = ""
                for (i in 0 until list.length()) {
                    val r = list.optJSONObject(i) ?: continue
                    val id = r.optString("id", "")
                    lastId = id
                    if (id.isBlank() || !seen.add(id)) continue
                    if (uid.isBlank()) uid = r.optString("uid", "")
                    out.add(GachaLogItem(
                        uid = uid,
                        gachaType = r.optString("gacha_type", type),
                        itemId = r.optString("item_id", ""),
                        count = 1,
                        time = r.optString("time", ""),
                        name = r.optString("name", r.optString("item_name", "")),
                        rarity = r.optInt("rank_type", r.optInt("rarity", 0)),
                        id = r.optString("id", "")
                    ))
                }
                if (lastId.isBlank() || lastId == endId || list.length() < 20) break
                endId = lastId
                Thread.sleep(200)
            }
            Thread.sleep(250)
        }
        return out
    }

    private fun newGet(url: String): Request = Request.Builder()
        .url(url)
        .header("User-Agent", "Mozilla/5.0 (Linux; Android 12) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36")
        .get()
        .build()

    private fun http(request: Request): String? = runCatching {
        http.newCall(request).execute().use { res ->
            if (!res.isSuccessful) return null
            res.body?.string()
        }
    }.getOrNull()
}
