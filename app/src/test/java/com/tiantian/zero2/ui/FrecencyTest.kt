package com.tiantian.zero2.ui

import com.tiantian.zero2.data.AppEntry
import com.tiantian.zero2.data.FrecencyRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** frecency：计分、衰减、落盘回调与冷启动恢复后的排序。 */
class FrecencyTest {

    private fun entry(pkg: String, label: String) = AppEntry(
        packageName = pkg,
        label = label,
        icon = null,
        accent = 0,
        launchIntent = null,
    )

    @Test
    fun first_launch_scores_one() {
        val f = Frecency()
        f.record("com.a", now = 1_000L)
        assertEquals(1, f.launches("com.a"))
        assertEquals(1.0, f.rank("com.a", now = 1_000L), 1e-9)
        assertEquals(0, f.launches("com.never"))
        assertEquals(0.0, f.rank("com.never", now = 1_000L), 0.0)
    }

    @Test
    fun repeat_launch_decays_then_adds_one() {
        val f = Frecency()
        val t0 = 1_000_000L
        f.record("com.a", t0)
        // 隔一个半衰期再打开：旧分 1.0 衰减为 0.5，再 +1 → 1.5
        f.record("com.a", t0 + Frecency.HALF_LIFE_MS)
        assertEquals(2, f.launches("com.a"))
        assertEquals(1.5, f.rank("com.a", now = t0 + Frecency.HALF_LIFE_MS), 1e-6)
        // 再隔一个半衰期不打开：1.5 衰减为 0.75
        assertEquals(0.75, f.rank("com.a", now = t0 + 2 * Frecency.HALF_LIFE_MS), 1e-6)
    }

    @Test
    fun callback_snapshot_restores_counts_after_restart() {
        val saved = ArrayList<List<FrecencyRecord>>()
        val f = Frecency(onChanged = { saved.add(it) })
        f.record("com.a", 1_000L)
        f.record("com.b", 2_000L)
        f.record("com.a", 3_000L)
        assertTrue(saved.isNotEmpty())

        // 模拟进程重启：只用最后一次落盘的快照重建
        val restored = Frecency(initial = saved.last())
        assertEquals(2, restored.launches("com.a"))
        assertEquals(1, restored.launches("com.b"))
        assertEquals(f.rank("com.a", 4_000L), restored.rank("com.a", 4_000L), 1e-9)
        assertEquals(f.rank("com.b", 4_000L), restored.rank("com.b", 4_000L), 1e-9)
    }

    @Test
    fun used_app_sorts_before_unused_then_by_pinyin() {
        val f = Frecency()
        f.record("zilizili.tv", 1_000L)
        val ordered = f.order(
            listOf(
                entry("com.dianhua", "电话"),
                entry("com.youjian", "电子邮件"),
                entry("zilizili.tv", "嗞哩嗞哩"),
            ),
            now = 1_000L,
        )
        assertEquals(listOf("zilizili.tv", "com.dianhua", "com.youjian"), ordered.map { it.packageName })
    }

    @Test
    fun dirty_initial_records_are_ignored() {
        val f = Frecency(
            initial = listOf(
                FrecencyRecord("com.bad", Double.NaN, 1L, 1),
                FrecencyRecord("com.neg", -2.0, 1L, 1),
                FrecencyRecord("com.zero", 1.0, 1L, 0),
                FrecencyRecord("com.ok", 2.0, 1L, 1),
            ),
        )
        assertEquals(0, f.launches("com.bad"))
        assertEquals(0, f.launches("com.neg"))
        assertEquals(0, f.launches("com.zero"))
        assertEquals(1, f.launches("com.ok"))
    }
}
