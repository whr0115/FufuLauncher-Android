/*
 * Ported from FufuLauncher-Standalone (MIT License)
 * Data format compatible with game_play_time.json (daily totals + UTC segments)
 */
package com.fufu.launcher.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

data class PlaySegment(val startUtc: Long, val endUtc: Long, val packageName: String)
data class DayTotal(val date: String, val seconds: Long)

class PlayTimeStore(context: Context) {
    private val lock = ReentrantLock()
    private val file = File(context.filesDir, "game_play_time.json")
    private var days = mutableMapOf<String, Long>()
    private var segments = mutableListOf<PlaySegment>()

    init { load() }

    private fun load() {
        lock.withLock {
            if (!file.exists()) return@withLock
            runCatching {
                val root = JSONObject(file.readText(Charsets.UTF_8))
                val d = root.optJSONObject("dailySeconds") ?: JSONObject()
                days = d.keys().asSequence().associateWith { d.getLong(it) }.toMutableMap()
                val arr = root.optJSONArray("segments") ?: JSONArray()
                segments = (0 until arr.length()).mapNotNull { i ->
                    val o = arr.optJSONObject(i) ?: return@mapNotNull null
                    PlaySegment(
                        o.optLong("startUtc"), o.optLong("endUtc"),
                        o.optString("packageName", "")
                    )
                }.toMutableList()
            }
        }
    }

    private fun saveLocked() {
        val root = JSONObject()
        val d = JSONObject()
        days.forEach { (k, v) -> d.put(k, v) }
        root.put("dailySeconds", d)
        val arr = JSONArray()
        // Keep recent segments only to bound file size
        segments.takeLast(500).forEach { s ->
            arr.put(JSONObject().put("startUtc", s.startUtc).put("endUtc", s.endUtc)
                .put("packageName", s.packageName))
        }
        root.put("segments", arr)
        val tmp = File(file.parentFile, "game_play_time.json.tmp")
        tmp.writeText(root.toString(2), Charsets.UTF_8)
        if (!tmp.renameTo(file)) {
            file.writeText(root.toString(2), Charsets.UTF_8)
        }
    }

    /** Record a verified foreground interval; overlapping intervals are merged by day. */
    fun addSegment(startUtc: Long, endUtc: Long, packageName: String) {
        if (endUtc <= startUtc) return
        lock.withLock {
            val zone = ZoneId.systemDefault()
            var cursor = startUtc
            while (cursor < endUtc) {
                val day = Instant.ofEpochMilli(cursor).atZone(zone).toLocalDate()
                val dayEnd = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
                val sliceEnd = minOf(endUtc, dayEnd)
                days[day.toString()] = (days[day.toString()] ?: 0L) + (sliceEnd - cursor) / 1000
                cursor = sliceEnd
            }
            segments.add(PlaySegment(startUtc, endUtc, packageName))
            if (segments.size > 1000) segments = segments.takeLast(500).toMutableList()
            saveLocked()
        }
    }

    fun totalSeconds(): Long = lock.withLock { days.values.sum() }

    fun recentDays(limit: Int = 30): List<DayTotal> = lock.withLock {
        val today = LocalDate.now()
        (0 until limit).map { offset ->
            val d = today.minusDays(offset.toLong()).toString()
            DayTotal(d, days[d] ?: 0L)
        }.reversed()
    }

    fun formatDuration(seconds: Long): String {
        val h = seconds / 3600
        val m = (seconds % 3600) / 60
        return "${h}小时${m}分"
    }
}
