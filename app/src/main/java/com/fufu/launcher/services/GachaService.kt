/*
 * Local gacha import, persistence & statistics (UIGF JSON / CSV / silent authkey fetch).
 */
package com.fufu.launcher.services

import android.content.Context
import com.fufu.launcher.data.GachaLogItem
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

object GachaService {
    private const val STORE_FILE = "gacha_records.json"

    data class PoolStat(
        val total: Int,
        val fiveStars: Int,
        val avgPulls: Double,
        val maxPity: Int,
    )

    fun importText(text: String, defaultUid: String = ""): Result<List<GachaLogItem>> = runCatching {
        val trimmed = text.trim()
        if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
            parseJson(trimmed, defaultUid)
        } else {
            parseCsv(trimmed, defaultUid)
        }
    }

    private fun parseJson(text: String, defaultUid: String): List<GachaLogItem> {
        val root = if (text.startsWith("[")) JSONArray(text) else {
            val obj = JSONObject(text)
            obj.optJSONArray("list") ?: obj.optJSONArray("gacha_list")
                ?: obj.optJSONArray("items") ?: JSONArray()
        }
        val result = mutableListOf<GachaLogItem>()
        for (i in 0 until root.length()) {
            val o = root.optJSONObject(i) ?: continue
            result.add(GachaLogItem(
                uid = o.optString("uid", defaultUid),
                gachaType = o.optString("gacha_type", o.optString("gachaType", "100")),
                itemId = o.optString("item_id", o.optString("itemId", "")),
                count = o.optInt("count", 1),
                time = o.optString("time", ""),
                name = o.optString("name", ""),
                rarity = o.optInt("rank_type", o.optInt("rarity", 0))
            ))
        }
        return result
    }

    private fun parseCsv(text: String, defaultUid: String): List<GachaLogItem> {
        val lines = text.lineSequence().filter { it.isNotBlank() }.toList()
        if (lines.isEmpty()) return emptyList()
        val header = lines.first().split(',').map { it.trim().lowercase() }
        val idx = { key: String -> header.indexOfFirst { it == key || it.contains(key) } }
        val iType = idx("gacha_type").takeIf { it >= 0 } ?: 0
        val iName = idx("name").takeIf { it >= 0 } ?: 1
        val iRank = idx("rank_type").takeIf { it >= 0 } ?: idx("rarity").takeIf { it >= 0 } ?: 2
        val iTime = idx("time").takeIf { it >= 0 } ?: -1
        return lines.drop(1).mapNotNull { line ->
            val c = line.split(',')
            if (c.size <= maxOf(iType, iName, iRank)) return@mapNotNull null
            GachaLogItem(
                uid = defaultUid,
                gachaType = c.getOrNull(iType)?.trim() ?: "100",
                itemId = "",
                count = 1,
                time = if (iTime >= 0) c.getOrNull(iTime).orEmpty() else "",
                name = c.getOrNull(iName)?.trim() ?: "",
                rarity = c.getOrNull(iRank)?.trim()?.toIntOrNull() ?: 0
            )
        }
    }

    fun load(context: Context): List<GachaLogItem> {
        val f = File(context.filesDir, STORE_FILE)
        if (!f.exists()) return emptyList()
        return runCatching {
            importText(f.readText(Charsets.UTF_8)).getOrDefault(emptyList())
        }.getOrDefault(emptyList())
    }

    @Synchronized
    fun save(context: Context, items: List<GachaLogItem>) {
        val arr = JSONArray()
        for (it in items) {
            arr.put(JSONObject().apply {
                put("uid", it.uid)
                put("gacha_type", it.gachaType)
                put("item_id", it.itemId)
                put("count", it.count)
                put("time", it.time)
                put("name", it.name)
                put("rank_type", it.rarity)
            })
        }
        runCatching {
            val f = File(context.filesDir, STORE_FILE)
            f.writeText(arr.toString(), Charsets.UTF_8)
        }
    }

    /** 去重合并：优先按 item_id + time，缺失 item_id 时按卡池 + 时间 + 名称兜底。 */
    fun merge(existing: List<GachaLogItem>, incoming: List<GachaLogItem>): List<GachaLogItem> {
        val seen = HashSet<String>()
        val out = mutableListOf<GachaLogItem>()
        for (it in (existing + incoming)) {
            val key = if (it.itemId.isNotBlank()) "id:${it.itemId}|${it.time}"
            else "n:${it.gachaType}|${it.time}|${it.name}|${it.rarity}"
            if (seen.add(key)) out.add(it)
        }
        return out.sortedBy { it.time }
    }

    fun analyze(items: List<GachaLogItem>, gachaType: String? = null): PoolStat {
        val pool = if (gachaType == null) items else items.filter { it.gachaType == gachaType }
        val sorted = pool.sortedBy { it.time }
        val five = sorted.count { it.rarity >= 5 }
        var pity = 0
        var maxPity = 0
        for (item in sorted) {
            pity++
            if (item.rarity >= 5) {
                maxPity = maxOf(maxPity, pity)
                pity = 0
            }
        }
        val avg = if (five > 0) sorted.size.toDouble() / five else 0.0
        return PoolStat(sorted.size, five, avg, maxPity)
    }

    fun poolNames(): Map<String, String> = mapOf(
        "100" to "角色活动祈愿", "200" to "武器活动祈愿", "301" to "常驻祈愿",
        "302" to "新手祈愿", "400" to "集录祈愿", "500" to "其他祈愿"
    )
}
