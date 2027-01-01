package com.tiantian.zero2.data

import org.junit.Assert.assertEquals
import org.junit.Test

/** 图标解码档位：按屏幕物理宽度覆盖「160 设计 px × 焦点 1.14」，不再写死 192。 */
class IconSizingTest {

    @Test
    fun common_tv_widths_pick_the_smallest_sufficient_tier() {
        // 1080p：160 × 1.14 = 182.4 → 192
        assertEquals(192, InstalledApps.iconSizeForScreenWidthPx(1920))
        // 2K：160 × (2560/1920) × 1.14 = 243.2 → 256
        assertEquals(256, InstalledApps.iconSizeForScreenWidthPx(2560))
        // 4K：160 × 2 × 1.14 = 364.8 → 384
        assertEquals(384, InstalledApps.iconSizeForScreenWidthPx(3840))
        // 5K：160 × (5120/1920) × 1.14 = 486.4 → 512
        assertEquals(512, InstalledApps.iconSizeForScreenWidthPx(5120))
    }

    @Test
    fun bounds_are_clamped_to_192_and_512() {
        assertEquals(192, InstalledApps.iconSizeForScreenWidthPx(720))
        assertEquals(192, InstalledApps.iconSizeForScreenWidthPx(0))
        assertEquals(192, InstalledApps.iconSizeForScreenWidthPx(-100))
        assertEquals(512, InstalledApps.iconSizeForScreenWidthPx(7680))
    }

    @Test
    fun tier_boundaries_do_not_jump_early() {
        // 刚好超出 192 的临界值（1920 × 192 / 182.4 ≈ 2021）
        assertEquals(192, InstalledApps.iconSizeForScreenWidthPx(2021))
        assertEquals(256, InstalledApps.iconSizeForScreenWidthPx(2022))
        // 刚好超出 256 的临界值（256 / 0.095 ≈ 2694.7）
        assertEquals(256, InstalledApps.iconSizeForScreenWidthPx(2694))
        assertEquals(384, InstalledApps.iconSizeForScreenWidthPx(2695))
        // 刚好超出 384 的临界值（1920 × 384 / 182.4 ≈ 4042）
        assertEquals(384, InstalledApps.iconSizeForScreenWidthPx(4042))
        assertEquals(512, InstalledApps.iconSizeForScreenWidthPx(4043))
    }
}
