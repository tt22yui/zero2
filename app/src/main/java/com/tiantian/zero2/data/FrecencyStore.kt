package com.tiantian.zero2.data

import android.content.Context

/**
 * 一条 frecency 记录（打开次数 + 排序值 + 最近打开时间）。
 *
 * 与 [com.tiantian.zero2.ui.Frecency] 的排序状态一一对应：落盘只存这三样，
 * 因为「打开一次」的时间演化在读取时由 `rank()` 按半衰期现算。
 */
data class FrecencyRecord(
    val packageName: String,
    val score: Double,
    val lastUsedMs: Long,
    val launches: Int,
)

/**
 * frecency 计数的纯文本编解码（落盘用）。
 *
 * 格式：首行版本 `v1`，其后每行 `包名|score|lastUsedMs|launches`。
 * 包名只含 `[A-Za-z0-9._]`，不会出现分隔符 `|`；解码时仍会校验字段，
 * 坏行直接跳过，不让一行脏数据把整份记录清空。纯 Kotlin，JVM 单测可直接跑。
 */
internal object FrecencyCodec {

    internal const val HEADER = "v1"

    fun encode(records: List<FrecencyRecord>): String = buildString {
        append(HEADER).append('\n')
        for (r in records) {
            if (!valid(r)) continue
            append(r.packageName).append('|')
            append(r.score).append('|')
            append(r.lastUsedMs).append('|')
            append(r.launches).append('\n')
        }
    }

    fun decode(text: String): List<FrecencyRecord> {
        val lines = text.split('\n')
        if (lines.isEmpty() || lines[0] != HEADER) return emptyList()
        val result = ArrayList<FrecencyRecord>(lines.size - 1)
        for (i in 1 until lines.size) {
            val line = lines[i]
            if (line.isEmpty()) continue
            val parts = line.split('|')
            if (parts.size != 4) continue
            val score = parts[1].toDoubleOrNull() ?: continue
            val lastUsedMs = parts[2].toLongOrNull() ?: continue
            val launches = parts[3].toIntOrNull() ?: continue
            val record = FrecencyRecord(parts[0], score, lastUsedMs, launches)
            if (valid(record)) result += record
        }
        return result
    }

    private fun valid(r: FrecencyRecord): Boolean =
        r.packageName.isNotEmpty() &&
            '|' !in r.packageName &&
            '\n' !in r.packageName &&
            '\r' !in r.packageName &&
            r.score.isFinite() &&
            r.score > 0.0 &&
            r.lastUsedMs >= 0L &&
            r.launches > 0
}

/**
 * frecency 记录的落盘存取（`zero2_prefs` 里的 `frecency` 键）。
 *
 * 计数必须跟隐藏集合一样跨重启保留：只放内存的话，进程一被杀顺序就退回拼音，
 * 「经常点的应用」和「没点过的应用」重新同分，用户会以为排序坏了。
 * 数据量是几十个包名 + 三个数字，同步读足够，不必走协程。
 */
object FrecencyStore {

    private const val FILE = "zero2_prefs"
    private const val KEY = "frecency"

    fun load(context: Context): List<FrecencyRecord> {
        val sp = context.applicationContext
            .getSharedPreferences(FILE, Context.MODE_PRIVATE)
        return FrecencyCodec.decode(sp.getString(KEY, null).orEmpty())
    }

    fun save(context: Context, records: List<FrecencyRecord>) {
        val sp = context.applicationContext
            .getSharedPreferences(FILE, Context.MODE_PRIVATE)
        sp.edit().putString(KEY, FrecencyCodec.encode(records)).apply()
    }
}
