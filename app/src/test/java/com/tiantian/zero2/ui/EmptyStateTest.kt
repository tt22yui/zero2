package com.tiantian.zero2.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 空状态「加载中」动画的纯函数相位：波浪与省略号只在加载态出现，
 * 这里钉住它们的取值区间与关键帧位置，免得以后调参数时悄无声息地越界。
 */
class EmptyStateTest {

    @Test
    fun wave_rises_to_peak_at_30_percent_and_returns_by_end() {
        assertEquals(0f, emptyWaveRise(0f, 0), 1e-4f)
        assertEquals(1f, emptyWaveRise(0.30f, 0), 1e-4f)
        assertEquals(0f, emptyWaveRise(0.999f, 0), 1e-2f)
    }

    @Test
    fun wave_alpha_hits_peak_then_falls_to_minimum() {
        assertEquals(Tokens.EMPTY_BLOCK_WAVE_MIN, emptyWaveAlpha(0f, 0), 1e-4f)
        assertEquals(Tokens.EMPTY_BLOCK_WAVE_PEAK, emptyWaveAlpha(0.30f, 0), 1e-4f)
        assertEquals(Tokens.EMPTY_BLOCK_WAVE_FALL, emptyWaveAlpha(0.55f, 0), 1e-3f)
        assertEquals(Tokens.EMPTY_BLOCK_WAVE_MIN, emptyWaveAlpha(0.999f, 0), 1e-2f)
    }

    @Test
    fun blocks_are_staggered_and_stay_in_range() {
        // 相邻块错开 130/1500：同一时刻不会同步起伏
        assertTrue(emptyWaveAlpha(0f, 1) > Tokens.EMPTY_BLOCK_WAVE_MIN)
        assertTrue(emptyWaveRise(0.30f, 0) > emptyWaveRise(0.30f, 1))

        var t = 0f
        while (t < 1f) {
            for (i in 0 until 4) {
                val alpha = emptyWaveAlpha(t, i)
                val rise = emptyWaveRise(t, i)
                assertTrue(alpha in Tokens.EMPTY_BLOCK_WAVE_MIN..Tokens.EMPTY_BLOCK_WAVE_PEAK)
                assertTrue(rise in 0f..1f)
            }
            t += 0.01f
        }
    }

    @Test
    fun dots_blink_stays_in_range() {
        assertTrue(emptyDotAlpha(0f, 1) > emptyDotAlpha(0f, 0))
        var t = 0f
        while (t < 1f) {
            for (i in 0 until 3) {
                val alpha = emptyDotAlpha(t, i)
                assertTrue(alpha in Tokens.EMPTY_DOT_DIM_ALPHA..Tokens.EMPTY_DOT_PEAK_ALPHA)
            }
            t += 0.01f
        }
    }
}
