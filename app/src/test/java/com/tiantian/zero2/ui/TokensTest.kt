package com.tiantian.zero2.ui

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * 尺寸换算的可执行证据：[Tokens.forScreenWidthDp] 的每一条对外承诺。
 *
 * 背景为什么要专门测这个：换算系数从「写死 1.5」改成「屏宽 dp ÷ 1920」时，
 * 唯一的验收标准是 **1080p @ 240dpi 下与旧版逐 token 等价**——屏幕上不能有一像素的变化。
 * 这条等价性是纯算术，可以用断言钉死，不该只靠一次人工目视。
 *
 * 三个命题：
 * 1. 240dpi/1080p（1280dp）下，每个 token 都等于「设计 px ÷ 1.5」，误差 < 0.5dp；
 * 2. 换算与 dpi 无关、只与屏宽 dp 有关，所以**屏宽占比恒定**（一屏能看几个不变）；
 * 3. 屏宽越界 / 无人 provide 时退回兜底值，不崩、不出 0 或 NaN 这类荒谬尺寸。
 */
class TokensTest {

    /** 旧版（写死密度）的换算：设计 px ÷ 1.5 = dp，等价于 1080p @ 240dpi */
    private val oldPxPerDp = 1.5f

    /** 240dpi 下 1dp = 1.5px，屏幕宽 1920px → 1280dp */
    private val screenWidthDpAt240Dpi = 1280

    /** 一个 token 的名字 + 取当前值 + 原型里的设计像素 */
    private data class Token(val name: String, val value: Float, val designPx: Float)

    private fun tokensOf(t: Tokens): List<Token> = listOf(
        Token("cellWidth", t.cellWidth.value, 272f),
        Token("cellHeight", t.cellHeight.value, 300f),
        Token("cellCorner", t.cellCorner.value, 24f),
        Token("iconSize", t.iconSize.value, 176f),
        Token("iconCorner", t.iconCorner.value, 34f),
        Token("iconShadow", t.iconShadow.value, 10f),
        Token("rowPadding", t.rowPadding.value, 120f),
        Token("rowOffsetY", t.rowOffsetY.value, 60f),
        Token("nameMarginTop", t.nameMarginTop.value, 20f),
        Token("nameFontSize", t.nameFontSize.value, 32f),
        Token("nameMaxWidth", t.nameMaxWidth.value, 236f),
        Token("focusBorder", t.focusBorder.value, 3f),
        Token("focusCyanRing", t.focusCyanRing.value, 3f),
        Token("edgeWidth", t.edgeWidth.value, 150f),
        Token("clockFontSize", t.clockFontSize.value, 92f),
        Token("clockDateFontSize", t.clockDateFontSize.value, 24f),
        Token("clockStart", t.clockStart.value, 120f),
        Token("footerBottom", t.footerBottom.value, 62f),
        Token("clockDateSpacing", t.clockDateSpacing.value, 12f),
        Token("clockFontSpacing", t.clockFontSpacing.value, 2f),
        Token("watermarkFontSize", t.watermarkFontSize.value, 20f),
        Token("watermarkRight", t.watermarkRight.value, 112f),
        Token("batteryIconWidth", t.batteryIconWidth.value, 58f),
        Token("batteryIconHeight", t.batteryIconHeight.value, 30f),
        Token("batteryStroke", t.batteryStroke.value, 3f),
        Token("batteryFontSize", t.batteryFontSize.value, 30f),
        Token("batteryFontSpacing", t.batteryFontSpacing.value, 1f),
        Token("batteryTextGap", t.batteryTextGap.value, 12f),
        Token("batteryGap", t.batteryGap.value, 28f),
        Token("brandFontSize", t.brandFontSize.value, 21f),
        Token("brandLetterSpacing", t.brandLetterSpacing.value, 5f),
        Token("brandStart", t.brandStart.value, 120f),
        Token("brandTop", t.brandTop.value, 44f),
        Token("brandDotGap", t.brandDotGap.value, 6f),
        Token("menuChipBorder", t.menuChipBorder.value, 1.5f),
        Token("hintFontSize", t.hintFontSize.value, 26f),
        Token("hintPaddingH", t.hintPaddingH.value, 34f),
        Token("hintPaddingV", t.hintPaddingV.value, 16f),
        Token("hintBottom", t.hintBottom.value, 150f),
    )

    /* ------------------------------------------- 1. 系数本身 */

    @Test
    fun `dpPerDesignPx is screenWidthDp over 1920`() {
        assertEquals(1280f / 1920f, Tokens.forScreenWidthDp(1280).dpPerDesignPx, 1e-6f)
        assertEquals(1.0f, Tokens.forScreenWidthDp(1920).dpPerDesignPx, 1e-6f)
        assertEquals(0.5f, Tokens.forScreenWidthDp(960).dpPerDesignPx, 1e-6f)
        // 720p @ 240dpi = 960dp/1.5 ... 1280x720px @ 240dpi → 853dp，顺手盖一个非整数比
        assertEquals(853f / 1920f, Tokens.forScreenWidthDp(853).dpPerDesignPx, 1e-6f)
    }

    /* ------------------------------------------- 2. 与旧版逐 token 等价（1080p @ 240dpi） */

    @Test
    fun `tokens at 1280dp equal the old fixed-density conversion`() {
        val tokens = Tokens.forScreenWidthDp(screenWidthDpAt240Dpi)
        for (token in tokensOf(tokens)) {
            val expectedDp = token.designPx / oldPxPerDp
            assertEquals(
                "${token.name}: 应与旧版 ÷1.5 等价（旧 ${expectedDp}dp，实际 ${token.value}dp）",
                expectedDp,
                token.value,
                0.5f,
            )
        }
    }

    @Test
    fun `tokens at 1280dp round-trip to integer design pixels on a 240dpi screen`() {
        val tokens = Tokens.forScreenWidthDp(screenWidthDpAt240Dpi)
        for (token in tokensOf(tokens)) {
            val actualPx = token.value * oldPxPerDp
            assertEquals(
                "${token.name}: 折算回 240dpi 的物理像素应仍是设计值",
                token.designPx,
                actualPx,
                0.5f,
            )
        }
    }

    /* ------------------------------------------- 3. 屏宽占比恒定（与 dpi 无关） */

    @Test
    fun `cell width keeps the same share of screen width across densities`() {
        // 1080p 在 240dpi 是 1280dp、在 320dpi 是 960dp；两种密度下格子占屏宽的比例必须一样，
        // 否则「一屏能看几个」就随盒子型号变了 —— 这是按屏宽换算的全部意义。
        val at240 = Tokens.forScreenWidthDp(1280)
        val at320 = Tokens.forScreenWidthDp(960)

        val share240 = at240.cellWidth.value / 1280f
        val share320 = at320.cellWidth.value / 960f
        assertEquals(share240, share320, 1e-6f)
        assertEquals(272f / 1920f, share240, 1e-6f)

        // 系数小的那份尺寸也小（单调），不是被谁夹住
        assertTrue(at320.cellWidth.value < at240.cellWidth.value)
        assertNotEquals(at240.cellWidth.value, at320.cellWidth.value)
    }

    @Test
    fun `all tokens scale linearly with the coefficient`() {
        val base = Tokens.forScreenWidthDp(1920) // 系数 1.0，dp 值就等于设计 px
        val half = Tokens.forScreenWidthDp(960) // 系数 0.5
        val baseTokens = tokensOf(base)
        val halfTokens = tokensOf(half)
        for (i in baseTokens.indices) {
            assertEquals(
                "${baseTokens[i].name}: 系数减半后 dp 也应减半",
                baseTokens[i].value / 2f,
                halfTokens[i].value,
                1e-4f,
            )
        }
    }

    /* ------------------------------------------- 4. 越界与兜底 */

    @Test
    fun `out of range screen widths fall back to 1280dp`() {
        val fallback = Tokens.FALLBACK_SCREEN_WIDTH_DP
        assertEquals(1280, fallback)
        val expected = Tokens.forScreenWidthDp(fallback)
        for (width in listOf(-1, 0, 1, 319, 3841, 10_000, Int.MAX_VALUE, Int.MIN_VALUE)) {
            assertEquals(
                "屏宽 $width 越界时应退回兜底值",
                expected.dpPerDesignPx,
                Tokens.forScreenWidthDp(width).dpPerDesignPx,
                0f,
            )
        }
    }

    @Test
    fun `boundary widths are inside the accepted range`() {
        // 320 与 3840 是闭区间的两端，必须被接受（落回兜底就会跳一下）
        assertEquals(320f / 1920f, Tokens.forScreenWidthDp(320).dpPerDesignPx, 1e-6f)
        assertEquals(3840f / 1920f, Tokens.forScreenWidthDp(3840).dpPerDesignPx, 1e-6f)
        assertNotEquals(
            Tokens.forScreenWidthDp(319).dpPerDesignPx,
            Tokens.forScreenWidthDp(320).dpPerDesignPx,
        )
    }

    @Test
    fun `no provider path gives the same tokens as 1280dp`() {
        // LocalTokens 的默认值（Preview / 无人 provide）走的就是这句，不能崩、也不能是荒谬尺寸
        val fromDefault = Tokens.forScreenWidthDp(Tokens.FALLBACK_SCREEN_WIDTH_DP)
        val fromExplicit = Tokens.forScreenWidthDp(1280)
        assertEquals(fromExplicit.dpPerDesignPx, fromDefault.dpPerDesignPx, 0f)
        assertEquals(176f / oldPxPerDp, fromDefault.iconSize.value, 0.5f)
        assertEquals(272f / oldPxPerDp, fromDefault.cellWidth.value, 0.5f)
    }

    @Test
    fun `extreme widths still produce positive finite sizes`() {
        for (width in listOf(320, 3840)) {
            val tokens = Tokens.forScreenWidthDp(width)
            for (token in tokensOf(tokens)) {
                assertTrue("$width / ${token.name} 应为正数，实际 ${token.value}", token.value > 0f)
                assertTrue("$width / ${token.name} 不能是 NaN", !token.value.isNaN())
                assertTrue("$width / ${token.name} 不能是无穷", token.value.isFinite())
            }
        }
    }

    /* ------------------------------------------- 5. 尺寸类型没被搞混 */

    @Test
    fun `fonts are TextUnit and geometry is Dp`() {
        val tokens = Tokens.forScreenWidthDp(1280)
        val dps: List<Dp> = listOf(
            tokens.cellWidth, tokens.cellHeight, tokens.iconSize, tokens.rowPadding,
            tokens.nameMaxWidth, tokens.clockStart, tokens.edgeWidth, tokens.hintBottom,
            tokens.batteryIconWidth, tokens.batteryIconHeight, tokens.batteryGap,
        )
        val sps: List<TextUnit> = listOf(
            tokens.nameFontSize, tokens.clockFontSize, tokens.clockDateFontSize,
            tokens.watermarkFontSize, tokens.hintFontSize, tokens.batteryFontSize,
        )
        assertTrue(dps.all { it.value > 0f })
        assertTrue(sps.all { it.value > 0f })
        // 名字 32 号字在 1280dp 下是 21.33sp；若有人把 sp 写成 dp，字号会跟系统字号设置脱钩
        assertEquals(32f / oldPxPerDp, tokens.nameFontSize.value, 0.5f)
        assertTrue(abs(tokens.nameFontSize.value - tokens.nameMarginTop.value) > 1f)
    }
}
