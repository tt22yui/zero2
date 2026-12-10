package com.tiantian.zero2.ui

import com.tiantian.zero2.data.AppEntry
import java.text.Collator
import java.util.Locale

/**
 * 应用排序：frecency（frequency + recency），指数衰减。
 *
 * 公式（与原型 `prototype/v1-row.html` 完全一致）：
 * - 打开一次：`score = 衰减到当下的值 + 1`，只做一次读改写，不需要按次存历史
 * - 排序值：`rank = score × 0.5 ^ (距上次使用 / 半衰期)`，半衰期 14 天
 *
 * 这一版**不做持久化**（见 README「已知限制」），进程被杀就归零。
 * 接口按最终形态留好：只要把 [records] 换成一个 store，就能接 SharedPreferences。
 *
 * 重要：排序只影响图标的先后，**不影响背景**。背景在 [BackdropArt.stopsOf] 里
 * 已按色相重排过，跟这里的顺序无关。
 */
class Frecency(private val halfLifeMs: Long = HALF_LIFE_MS) {

    private class Record(
        var score: Double,
        var lastUsedMs: Long,
        var launches: Int,
    )

    private val records = HashMap<String, Record>()

    /** 记录一次打开。时间点用 [now] 便于测试注入。 */
    fun record(packageName: String, now: Long = System.currentTimeMillis()) {
        val existing = records[packageName]
        if (existing == null) {
            records[packageName] = Record(score = 1.0, lastUsedMs = now, launches = 1)
            return
        }
        // 先衰减到当下再 +1，这样「很久没打开」不会因为历史高分永远霸榜
        existing.score = rank(packageName, now) + 1.0
        existing.lastUsedMs = now
        existing.launches += 1
    }

    /** 当前的排序值；从未打开过的是 0 */
    fun rank(packageName: String, now: Long = System.currentTimeMillis()): Double {
        val record = records[packageName] ?: return 0.0
        val elapsed = (now - record.lastUsedMs).coerceAtLeast(0L)
        val factor = Math.pow(0.5, elapsed.toDouble() / halfLifeMs.toDouble())
        return record.score * factor
    }

    /** 打开次数，仅用于排查（后续做排序明细面板时会用到） */
    fun launches(packageName: String): Int = records[packageName]?.launches ?: 0

    /**
     * 排序：rank 降序；同分按显示名（中文按拼音 Collator），再同按包名。
     * 三条兜底保证同样的数据每次排出同样的顺序，遥控器不会「点错」。
     */
    fun order(entries: List<AppEntry>, now: Long = System.currentTimeMillis()): List<AppEntry> {
        val collator = Collator.getInstance(Locale.CHINA)
        return entries.sortedWith(
            compareByDescending<AppEntry> { rank(it.packageName, now) }
                .thenComparator { a, b -> collator.compare(a.label, b.label) }
                .thenBy { it.packageName },
        )
    }

    companion object {
        /** 半衰期：14 天。电视这种「长期就那几个应用」的场景，14~21 天比较合适 */
        const val HALF_LIFE_MS = 14L * 24L * 60L * 60L * 1000L
    }
}
