package com.riziuzi.utho.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.ZoneId

/** A study plan block: [startMin]..[endMin] minutes of the day, for [subject]. Same every day (Sunday off by default is not assumed). */
data class PlanBlock(val startMin: Int, val endMin: Int, val subject: String) {
    val minutes: Int get() = (endMin - startMin).coerceAtLeast(0)
    fun contains(minuteOfDay: Int) = minuteOfDay in startMin until endMin
}

object Plan {
    fun parse(json: String): List<PlanBlock> = runCatching {
        val a = JSONArray(json)
        (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            PlanBlock(o.getInt("s"), o.getInt("e"), o.optString("t", ""))
        }.filter { it.endMin > it.startMin }.sortedBy { it.startMin }
    }.getOrDefault(emptyList())

    fun toJson(blocks: List<PlanBlock>): String = JSONArray().apply {
        blocks.sortedBy { it.startMin }.forEach { put(JSONObject().put("s", it.startMin).put("e", it.endMin).put("t", it.subject)) }
    }.toString()

    fun blocks(ctx: Context) = parse(Prefs(ctx).planJson)

    fun save(ctx: Context, blocks: List<PlanBlock>) { Prefs(ctx).planJson = toJson(blocks) }

    fun minuteOfDay(ms: Long, zone: ZoneId = Summaries.zone): Int =
        java.time.Instant.ofEpochMilli(ms).atZone(zone).let { it.hour * 60 + it.minute }

    fun blockAt(blocks: List<PlanBlock>, ms: Long, zone: ZoneId = Summaries.zone): PlanBlock? =
        minuteOfDay(ms, zone).let { m -> blocks.firstOrNull { it.contains(m) } }

    /** The next moment a block starts, strictly after [now]. */
    fun nextStartMs(blocks: List<PlanBlock>, now: Long, zone: ZoneId = Summaries.zone): Long? {
        if (blocks.isEmpty()) return null
        val today = java.time.Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        for (d in 0..1) {
            val date: LocalDate = today.plusDays(d.toLong())
            for (b in blocks) {
                val at = date.atStartOfDay(zone).plusMinutes(b.startMin.toLong()).toInstant().toEpochMilli()
                if (at > now) return at
            }
        }
        return null
    }

    /** End of the block containing [ms] that day, in ms. */
    fun blockEndMs(block: PlanBlock, ms: Long, zone: ZoneId = Summaries.zone): Long {
        val date = java.time.Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()
        return date.atStartOfDay(zone).plusMinutes(block.endMin.toLong()).toInstant().toEpochMilli()
    }
}
