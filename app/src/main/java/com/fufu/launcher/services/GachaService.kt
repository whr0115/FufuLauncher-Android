/*
 * Local gacha import, persistence & statistics.
 * 支持 UIGF v4.x（{info, hk4e: [{uid, list}]}）、UIGF v2/v3（顶层 list）、
 * 官方 getGachaLog 返回（{data:{list}}）、裸数组与 CSV。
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

    /**
     * 解析导入文本。onProgress 回调「目前已读到的条数」，供界面显示导入进度。
     */
    fun importText(
        text: String,
        defaultUid: String = "",
        onProgress: ((Int) -> Unit)? = null,
    ): Result<List<GachaLogItem>> = runCatching {
        val trimmed = text.trim()
        require(trimmed.isNotEmpty()) { "文件内容为空" }
        if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
            parseJson(trimmed, defaultUid, onProgress)
        } else {
            parseCsv(trimmed, defaultUid)
        }
    }

    private fun parseJson(text: String, defaultUid: String, onProgress: ((Int) -> Unit)?): List<GachaLogItem> {
        val out = mutableListOf<GachaLogItem>()
        if (text.startsWith("[")) {
            appendArray(JSONArray(text), defaultUid, out, onProgress)
            return out
        }
        val obj = JSONObject(text)

        // UIGF v4：游戏数据放在 hk4e 数组里（每个 uid 一项），v2/v3 是顶层 list
        val hk4e = obj.optJSONArray("hk4e")
        if (hk4e != null) {
            for (i in 0 until hk4e.length()) {
                val acct = hk4e.optJSONObject(i) ?: continue
                val uid = acct.optString("uid", defaultUid).ifBlank { defaultUid }
                val list = acct.optJSONArray("list") ?: continue
                appendArray(list, uid, out, onProgress)
            }
            if (out.isNotEmpty()) return out
        }

        val dataList = obj.optJSONObject("data")?.optJSONArray("list")
        val arr = dataList
            ?: obj.optJSONArray("list")
            ?: obj.optJSONArray("gacha_list")
            ?: obj.optJSONArray("items")
        if (arr != null) appendArray(arr, defaultUid, out, onProgress)
        return out
    }

    private fun appendArray(
        arr: JSONArray,
        uid: String,
        out: MutableList<GachaLogItem>,
        onProgress: ((Int) -> Unit)?,
    ) {
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            out.add(
                GachaLogItem(
                    uid = o.optString("uid", uid).ifBlank { uid },
                    gachaType = o.optString("gacha_type", o.optString("gachaType", "100")).ifBlank { "100" },
                    itemId = o.optString("item_id", o.optString("itemId", "")),
                    count = o.optInt("count", 1),
                    time = o.optString("time", ""),
                    name = o.optString("name", o.optString("item_name", "")),
                    rarity = o.optInt("rank_type", o.optInt("rarity", 0)),
                    id = o.optString("id", o.optString("record_id", "")),
                )
            )
            if (onProgress != null && (i + 1) % 50 == 0) onProgress(out.size)
        }
        onProgress?.invoke(out.size)
    }

    private fun parseCsv(text: String, defaultUid: String): List<GachaLogItem> {
        val lines = text.lineSequence().filter { it.isNotBlank() }.toList()
        if (lines.isEmpty()) return emptyList()
        val header = lines.first().split(',').map { it.trim().lowercase() }
        val idx = { key: String -> header.indexOfFirst { it == key || it.contains(key) } }
        val iId = header.indexOfFirst { it == "id" || it == "record_id" }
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
                rarity = c.getOrNull(iRank)?.trim()?.toIntOrNull() ?: 0,
                id = if (iId >= 0) c.getOrNull(iId)?.trim().orEmpty() else "",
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
                put("id", it.id)
            })
        }
        runCatching {
            val f = File(context.filesDir, STORE_FILE)
            f.writeText(arr.toString(), Charsets.UTF_8)
        }
    }

    /**
     * 去重合并：
     * - 有记录 id 的按 id 去重（十连里同一种三星在同一秒出现多次也不会被误合并）；
     * - 旧版本存下的记录没有 id，按「卡池+时间+物品+名称+星级」计数匹配，避免升级后整份重复。
     */
    fun merge(existing: List<GachaLogItem>, incoming: List<GachaLogItem>): List<GachaLogItem> {
        val out = mutableListOf<GachaLogItem>()
        val ids = HashSet<String>()
        val legacy = HashMap<String, Int>()

        fun fp(it: GachaLogItem) = "${it.gachaType}|${it.time}|${it.itemId}|${it.name}|${it.rarity}"

        for (it in existing) {
            if (it.id.isNotBlank()) {
                if (ids.add(it.id)) out.add(it)
            } else {
                legacy[fp(it)] = (legacy[fp(it)] ?: 0) + 1
                out.add(it)
            }
        }
        for (it in incoming) {
            val key = fp(it)
            val left = legacy[key] ?: 0
            if (left > 0) {
                // 与旧记录指纹相同：视为同一条，消耗一个配额
                legacy[key] = left - 1
                if (it.id.isNotBlank()) ids.add(it.id)
                continue
            }
            if (it.id.isNotBlank() && !ids.add(it.id)) continue
            out.add(it)
        }
        return out.sortedWith(compareBy({ it.time }, { it.id }))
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
