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
import java.util.Locale

object GachaService {
    private const val STORE_FILE = "gacha_records.json"

    /** 导入进度：阶段名 + 细化说明 + 累计条数 + 当前阶段完成度（0~1）。 */
    data class ImportStep(
        val stage: String,
        val detail: String = "",
        val records: Int = 0,
        val fraction: Float? = null,
    )

    data class PoolStat(
        val total: Int,
        val fiveStars: Int,
        val avgPulls: Double,
        val maxPity: Int,
    )

    /** 不受支持格式的统一后缀，界面据此提供「上报反馈」。 */
    const val UNSUPPORTED_HINT = "该格式暂不支持，请点击下方「上报反馈」把这份文件发给我们适配。"

    /**
     * 解析导入文本。onProgress 按阶段回调（读取到第几条、读到哪个时间段），供界面细化展示。
     */
    fun importText(
        text: String,
        defaultUid: String = "",
        onProgress: ((ImportStep) -> Unit)? = null,
    ): Result<List<GachaLogItem>> = runCatching {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) throw IllegalArgumentException("文件内容为空，请确认选对了文件")
        if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
            onProgress?.invoke(ImportStep("识别格式", "JSON 文件，正在解析结构（${kb(text.length)}）", 0, null))
            val list = try {
                parseJson(trimmed, defaultUid, onProgress)
            } catch (e: Exception) {
                throw IllegalArgumentException("JSON 解析失败：${e.message ?: e.javaClass.simpleName}。$UNSUPPORTED_HINT")
            }
            if (list.isEmpty()) throw IllegalArgumentException("未识别到祈愿记录（支持 UIGF v2/v3/v4、官方 getGachaLog JSON、CSV）。$UNSUPPORTED_HINT")
            list
        } else {
            onProgress?.invoke(ImportStep("识别格式", "CSV 表格文件，正在逐行解析（${kb(text.length)}）", 0, null))
            val list = parseCsv(trimmed, defaultUid, onProgress)
            if (list.isEmpty()) throw IllegalArgumentException("CSV 表头或列格式不受支持。$UNSUPPORTED_HINT")
            list
        }
    }

    private fun kb(chars: Int): String =
        if (chars >= 1024 * 1024) String.format(Locale.US, "%.1f MB", chars / 1048576.0)
        else String.format(Locale.US, "%.0f KB", chars / 1024.0)

    private fun parseJson(text: String, defaultUid: String, onProgress: ((ImportStep) -> Unit)?): List<GachaLogItem> {
        val out = mutableListOf<GachaLogItem>()
        if (text.startsWith("[")) {
            val arr = JSONArray(text)
            appendArray(arr, defaultUid, out, onProgress, "记录数组")
            return out
        }
        val obj = JSONObject(text)

        // UIGF v4：游戏数据放在 hk4e 数组里（每个 uid 一项），v2/v3 是顶层 list
        val hk4e = obj.optJSONArray("hk4e")
        if (hk4e != null) {
            val accountCount = hk4e.length()
            onProgress?.invoke(ImportStep("解析 UIGF v4", "识别到 UIGF v4 格式，共 $accountCount 个账号", 0, 0f))
            for (i in 0 until accountCount) {
                val acct = hk4e.optJSONObject(i) ?: continue
                val uid = acct.optString("uid", defaultUid).ifBlank { defaultUid }
                val list = acct.optJSONArray("list") ?: continue
                onProgress?.invoke(
                    ImportStep(
                        "解析 UIGF v4",
                        "第 ${i + 1} / $accountCount 个账号 · UID ${uid.ifBlank { "未知" }} · 该账号共 ${list.length()} 条",
                        out.size,
                        i.toFloat() / accountCount.coerceAtLeast(1)
                    )
                )
                appendArray(list, uid, out, onProgress, "UID ${uid.ifBlank { "未知" }}", (i.toFloat()) / accountCount.coerceAtLeast(1), 1f / accountCount.coerceAtLeast(1))
            }
            if (out.isNotEmpty()) return out
            onProgress?.invoke(ImportStep("解析 UIGF v4", "hk4e 中没有可用的记录列表，继续尝试其他结构…", out.size, null))
        }

        val dataList = obj.optJSONObject("data")?.optJSONArray("list")
        val arr = dataList
            ?: obj.optJSONArray("list")
            ?: obj.optJSONArray("gacha_list")
            ?: obj.optJSONArray("items")
        if (arr != null) {
            val label = if (dataList != null) "官方 getGachaLog 记录" else "记录列表"
            appendArray(arr, defaultUid, out, onProgress, label)
        }
        return out
    }

    private fun appendArray(
        arr: JSONArray,
        uid: String,
        out: MutableList<GachaLogItem>,
        onProgress: ((ImportStep) -> Unit)?,
        label: String,
        fractionBase: Float = 0f,
        fractionSpan: Float = 1f,
    ) {
        val total = arr.length()
        var latest = ""
        onProgress?.invoke(ImportStep("逐条读取", "$label：0 / $total 条", out.size, fractionBase))
        for (i in 0 until total) {
            val o = arr.optJSONObject(i) ?: continue
            val time = o.optString("time", "")
            if (time > latest) latest = time
            out.add(
                GachaLogItem(
                    uid = o.optString("uid", uid).ifBlank { uid },
                    gachaType = o.optString("gacha_type", o.optString("gachaType", "100")).ifBlank { "100" },
                    itemId = o.optString("item_id", o.optString("itemId", "")),
                    count = o.optInt("count", 1),
                    time = time,
                    name = o.optString("name", o.optString("item_name", "")),
                    rarity = o.optInt("rank_type", o.optInt("rarity", 0)),
                    id = o.optString("id", o.optString("record_id", "")),
                )
            )
            if (onProgress != null && ((i + 1) % 50 == 0 || i + 1 == total)) {
                val tail = if (latest.isNotBlank()) "，读到 ${latest.take(16)}" else ""
                onProgress(
                    ImportStep(
                        "逐条读取",
                        "$label：${i + 1} / $total 条$tail",
                        out.size,
                        fractionBase + fractionSpan * (i + 1).toFloat() / total.coerceAtLeast(1)
                    )
                )
            }
        }
    }

    private fun parseCsv(text: String, defaultUid: String, onProgress: ((ImportStep) -> Unit)?): List<GachaLogItem> {
        val lines = text.lineSequence().filter { it.isNotBlank() }.toList()
        if (lines.isEmpty()) return emptyList()
        val header = lines.first().split(',').map { it.trim().lowercase() }
        val idx = { key: String -> header.indexOfFirst { it == key || it.contains(key) } }
        val iId = header.indexOfFirst { it == "id" || it == "record_id" }
        val iType = idx("gacha_type").takeIf { it >= 0 } ?: 0
        val iName = idx("name").takeIf { it >= 0 } ?: 1
        val iRank = idx("rank_type").takeIf { it >= 0 } ?: idx("rarity").takeIf { it >= 0 } ?: 2
        val iTime = idx("time").takeIf { it >= 0 } ?: -1
        val data = lines.drop(1)
        val total = data.size
        onProgress?.invoke(ImportStep("逐行读取", "CSV 共 $total 行数据", 0, 0f))
        val out = ArrayList<GachaLogItem>(total)
        data.forEachIndexed { index, line ->
            val c = line.split(',')
            if (c.size > maxOf(iType, iName, iRank)) {
                out.add(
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
                )
            }
            if (onProgress != null && ((index + 1) % 200 == 0 || index + 1 == total)) {
                onProgress(
                    ImportStep(
                        "逐行读取",
                        "已读 ${index + 1} / $total 行（有效 ${out.size} 条）",
                        out.size,
                        (index + 1).toFloat() / total.coerceAtLeast(1)
                    )
                )
            }
        }
        return out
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
